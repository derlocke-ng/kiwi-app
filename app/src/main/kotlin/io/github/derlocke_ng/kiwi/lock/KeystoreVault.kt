package io.github.derlocke_ng.kiwi.lock

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Vault
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

/**
 * What it means that the Keystore did not open [lock]:
 * - gone for good: it says so itself (the screen lock removed, a fingerprint added), or what was wrapped is not what this
 *   key wrapped;
 * - the owner is to be asked: whatever else a lock that asks throws. Some Keystores throw an exception of their own where
 *   nobody was asked yet (an IllegalBlockSizeException, for one), so nothing unknown is ever called gone;
 * - not now: the password's key asks nobody, so a Keystore that fails there may answer the next time.
 */
internal fun vaultProblem(lock: Lock, e: Throwable): Problem {
    val chain = generateSequence(e) { it.cause.takeIf { c -> c !== it } }.take(8).toList()
    return when {
        chain.any { it is KeyPermanentlyInvalidatedException } -> Problem.KeyLost
        e is javax.crypto.BadPaddingException && chain.none { it is android.security.keystore.UserNotAuthenticatedException } -> Problem.KeyLost
        lock == Lock.Password -> Problem.KeptUnread
        else -> Problem.Locked
    }
}

/**
 * The key of [lock] is still shut though its owner was [asked] a moment ago and said yes. For a fingerprint or face that
 * is for good: the Keystore bound the key to those there were when it was made, and one was added since. It says only
 * "not authenticated" to that (tried on Android 16, 27 Dec 2026), and would say so for ever.
 */
internal fun afterAsking(lock: Lock, problem: Problem, asked: Boolean): Problem =
    if (asked && lock == Lock.Biometric && problem == Problem.Locked) Problem.KeyLost else problem

/**
 * An RSA key in the Android Keystore for every lock. Wrapping uses the public half and asks
 * nothing; opening uses the private half, which never leaves the Keystore:
 * - [Lock.Password]: at any time (the password itself is checked by the app);
 * - [Lock.ScreenLock]: for [UNLOCKED_SECONDS] after the screen lock or a fingerprint or face;
 * - [Lock.Biometric]: for [UNLOCKED_SECONDS] after a fingerprint or face, and never again once
 *   another fingerprint or face is added to the phone.
 */
class KeystoreVault(private val context: Context) : Vault {
    override fun can(lock: Lock): Boolean = when (lock) {
        Lock.Password -> true
        Lock.ScreenLock -> context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        // before Android 11 a key cannot be told to open for a fingerprint but not for the PIN
        Lock.Biometric -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    override fun wrap(lock: Lock, plain: ByteArray): ByteArray = seal(lock, plain, fresh = true)

    override fun wrapBeside(lock: Lock, plain: ByteArray): ByteArray = seal(lock, plain, fresh = false)

    private fun seal(lock: Lock, plain: ByteArray, fresh: Boolean): ByteArray = try {
        val store = keystore()
        // a new key for the locks the phone can make void: an old one may be void already (not
        // beside a key wrapped already, which would then no longer open)
        if (!store.containsAlias(alias(lock)) || (fresh && lock != Lock.Password)) newKey(lock)
        // as a plain public key: so the cipher is not the Keystore's, which would ask the owner
        val public = store.getCertificate(alias(lock)).publicKey
        val key = KeyFactory.getInstance(public.algorithm).generatePublic(X509EncodedKeySpec(public.encoded))
        Cipher.getInstance(TRANSFORMATION).run {
            init(Cipher.ENCRYPT_MODE, key, OAEP)
            doFinal(plain)
        }
    } catch (e: GeneralSecurityException) {
        throw KiwiException(cannot(lock), e)
    } catch (e: ProviderException) {
        // how some Keystores refuse to make a key the phone cannot guard
        throw KiwiException(cannot(lock), e)
    }

    override fun open(lock: Lock, wrapped: ByteArray): ByteArray {
        val key = try {
            keystore().getKey(alias(lock), null) as? PrivateKey
        } catch (e: Exception) {
            throw KiwiException(vaultProblem(lock, e), e)
        } ?: throw KiwiException(Problem.KeyLost)
        return try {
            Cipher.getInstance(TRANSFORMATION).run {
                init(Cipher.DECRYPT_MODE, key, OAEP)
                doFinal(wrapped)
            }
        } catch (e: GeneralSecurityException) {
            throw KiwiException(vaultProblem(lock, e), e)
        } catch (e: ProviderException) {
            throw KiwiException(vaultProblem(lock, e), e)
        }
    }

    override fun forget(lock: Lock) {
        try {
            keystore().deleteEntry(alias(lock))
        } catch (e: GeneralSecurityException) {
            // nothing to delete
        }
    }

    private fun cannot(lock: Lock) = if (lock == Lock.Biometric) Problem.NoBiometric else Problem.NoScreenLock

    private fun alias(lock: Lock) = "kiwi-" + lock.name.lowercase()

    private fun keystore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun newKey(lock: Lock) {
        val spec = KeyGenParameterSpec.Builder(alias(lock), KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(2048)
            .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
            .apply {
                when {
                    lock == Lock.Password -> Unit
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                        setUserAuthenticationRequired(true)
                        setUserAuthenticationParameters(
                            UNLOCKED_SECONDS,
                            if (lock == Lock.Biometric) {
                                KeyProperties.AUTH_BIOMETRIC_STRONG
                            } else {
                                KeyProperties.AUTH_DEVICE_CREDENTIAL or KeyProperties.AUTH_BIOMETRIC_STRONG
                            },
                        )
                    }
                    lock == Lock.ScreenLock -> {
                        setUserAuthenticationRequired(true)
                        @Suppress("DEPRECATION")
                        setUserAuthenticationValidityDurationSeconds(UNLOCKED_SECONDS)
                    }
                    else -> throw KiwiException(Problem.NoBiometric)
                }
            }
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE).run {
            initialize(spec)
            generateKeyPair()
        }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val UNLOCKED_SECONDS = 15
        const val TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"

        // SHA-1 inside MGF1 is what the Keystore does on every Android version; say so on both sides
        val OAEP = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
    }
}
