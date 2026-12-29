package io.github.derlocke_ng.kiwi.lock

import javax.crypto.spec.GCMParameterSpec
import javax.crypto.KeyGenerator
import java.security.SecureRandom
import java.io.File
import io.github.derlocke_ng.kiwi.core.Phone
import io.github.derlocke_ng.kiwi.core.Lookup
import io.github.derlocke_ng.kiwi.core.LockTries
import android.provider.Settings
import android.os.SystemClock
import android.content.pm.PackageManager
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
import io.github.derlocke_ng.kiwi.core.TriesFile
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
 * - the owner is to be asked: whatever else the lock that asks throws. Some Keystores throw an exception of their own where
 *   nobody was asked yet (an IllegalBlockSizeException, for one), so nothing unknown is ever called gone;
 * - not now: the password's key asks nobody, so a Keystore that fails there may answer the next time.
 */
internal fun vaultProblem(lock: Lock, e: Throwable, old: Boolean = false): Problem {
    val chain = generateSequence(e) { it.cause.takeIf { c -> c !== it } }.take(8).toList()
    return when {
        chain.any { it is KeyPermanentlyInvalidatedException } -> Problem.KeyLost
        chain.any { it is javax.crypto.BadPaddingException } && chain.none { it is android.security.keystore.UserNotAuthenticatedException } -> Problem.KeyLost
        // newer phones say so of a finger's key that was made void; the password beside it goes on, and makes it a new one
        // (an [old] one stands alone: it is called gone only where it surely is)
        lock == Lock.Biometric && !old && chain.any { it is java.security.UnrecoverableKeyException } -> Problem.KeyLost
        // (a key that cannot be got at all: asking the owner again and again would change nothing)
        lock == Lock.Password || chain.any { it is java.security.UnrecoverableKeyException } -> Problem.KeptUnread
        else -> Problem.Locked
    }
}

/**
 * Keys in the Android Keystore, a new one for everything that is wrapped. What comes back names it: `K2`, eight hex digits,
 * then what was sealed. So nothing wrapped before is touched until [clean].
 * - [Lock.Password]: AES-256-GCM, at any time (the password itself is checked by the app); in the phone's own security chip
 *   where it has one that really opens again what it sealed.
 * - [Lock.ScreenLock]: RSA, for [UNLOCKED_SECONDS] after the screen lock or a fingerprint or face.
 * - [Lock.Biometric]: RSA, each opening released by a strong fingerprint or face ([ready]), and never again once another
 *   one is added to the phone.
 *
 * RSA for those that ask: its public half wraps without asking anybody.
 */
class KeystoreVault(private val context: Context) : Vault {
    override fun can(lock: Lock): Boolean = when (lock) {
        Lock.Password -> true
        Lock.ScreenLock -> context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        Lock.Biometric -> BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    override fun wrap(lock: Lock, plain: ByteArray): ByteArray = try {
        if (lock == Lock.Password) (if (chip()) underKey(plain, true) else null) ?: underKey(plain, false)!! else {
            val id = newId()
            val alias = alias(lock, id)
            newPair(lock, alias)
            // as a plain public key: so the cipher is not the Keystore's, which would ask the owner
            val public = keystore().getCertificate(alias).publicKey
            val key = KeyFactory.getInstance(public.algorithm).generatePublic(X509EncodedKeySpec(public.encoded))
            named(id, Cipher.getInstance(RSA).run { init(Cipher.ENCRYPT_MODE, key, OAEP); doFinal(plain) })
        }
    } catch (e: GeneralSecurityException) {
        throw KiwiException(cannot(lock), e)
    } catch (e: ProviderException) {
        // how some Keystores refuse to make a key the phone cannot guard
        throw KiwiException(cannot(lock), e)
    }

    /**
     * [plain] under a new AES key, opened once more before anybody relies on it. In the [chip]: null where that fails, as some
     * phones make a key there that never opens anything again.
     */
    private fun underKey(plain: ByteArray, chip: Boolean): ByteArray? {
        val id = newId()
        val alias = alias(Lock.Password, id)
        try {
            val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .apply { if (chip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setIsStrongBoxBacked(true) }
                .build()
            val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run { init(spec); generateKey() }
            val cipher = Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, key) }
            val box = named(id, cipher.iv + cipher.doFinal(plain))
            if (open(Lock.Password, box, null).contentEquals(plain)) return box
            throw ProviderException("a key that does not open what it sealed")
        } catch (e: Exception) {
            runCatching { keystore().deleteEntry(alias) }
            if (chip) return null
            throw e
        }
    }

    private fun chip(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)

    // (a key that a Kiwi before this made opens for a while after the finger, and cannot even be made ready before it)
    override fun ready(lock: Lock, wrapped: ByteArray): Cipher? = if (lock != Lock.Biometric || wrapped.size == OLD) null else looking(lock, wrapped) { rsa(lock, wrapped) }

    override fun open(lock: Lock, wrapped: ByteArray, released: Cipher?): ByteArray = try {
        opened(lock, wrapped, released)
    } catch (e: KiwiException) {
        // the owner's finger was taken, and the key is shut all the same: some phones say no more than that where another
        // finger was added since (Android 16, 27 Dec 2026), and would say it for ever
        if (released != null && e.problem == Problem.Locked) throw KiwiException(Problem.KeyLost, e)
        throw e
    }

    private fun opened(lock: Lock, wrapped: ByteArray, released: Cipher?): ByteArray = looking(lock, wrapped) {
        val (_, body) = parts(lock, wrapped)
        if (lock == Lock.Password && wrapped.size != OLD) {
            val key = keystore().getKey(aliasOf(lock, wrapped), null) ?: throw KiwiException(Problem.KeyLost)
            Cipher.getInstance(AES).run {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, body, 0, IV))
                doFinal(body, IV, body.size - IV)
            }
        } else {
            (released ?: rsa(lock, wrapped)).doFinal(body)
        }
    }

    /** What opens [wrapped] by the private half of its key. */
    private fun rsa(lock: Lock, wrapped: ByteArray): Cipher {
        val key = keystore().getKey(aliasOf(lock, wrapped), null) as? PrivateKey ?: throw KiwiException(Problem.KeyLost)
        return Cipher.getInstance(RSA).apply { init(Cipher.DECRYPT_MODE, key, OAEP) }
    }

    private fun <T> looking(lock: Lock, wrapped: ByteArray, open: () -> T): T = try {
        open()
    } catch (e: KiwiException) {
        throw e
    } catch (e: Exception) {
        throw KiwiException(vaultProblem(lock, e, wrapped.size == OLD), e)
    }

    override fun clean(kept: Collection<Pair<Lock, ByteArray>>) {
        runCatching {
            // (each by its own lock: what an older Kiwi wrapped says no name, and must not keep the other locks' old keys)
            val stay = kept.map { (lock, box) -> aliasOf(lock, box) }.toSet()
            val store = keystore()
            store.aliases().toList().filter { alias -> Lock.entries.any { alias.startsWith(alias(it, "")) } && alias !in stay }.forEach { runCatching { store.deleteEntry(it) } }
        }
    }

    private fun cannot(lock: Lock) = when (lock) {
        Lock.Password -> Problem.KeptUnread
        Lock.Biometric -> Problem.NoBiometric
        Lock.ScreenLock -> Problem.NoScreenLock
    }

    private fun named(id: String, body: ByteArray) = (MARK + id).toByteArray() + body

    /** The key's name and what it sealed; what a Kiwi before this wrapped has no name, and one key for each lock. */
    private fun parts(lock: Lock, box: ByteArray): Pair<String, ByteArray> =
        if (box.size == OLD) alias(lock, "") to box else alias(lock, box.copyOfRange(MARK.length, NAMED).decodeToString()) to box.copyOfRange(NAMED, box.size)

    private fun aliasOf(lock: Lock, box: ByteArray) = if (box.size < NAMED) "" else parts(lock, box).first

    private fun alias(lock: Lock, id: String) = "kiwi-" + lock.name.lowercase() + if (id.isEmpty()) "" else "-$id"

    private fun newId() = ByteArray(4).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private fun keystore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun newPair(lock: Lock, alias: String) {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(2048)
            .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
            .setUserAuthenticationRequired(true)
            // a finger added ends the fingerprint's key; the screen lock's PIN opens the other as before
            .setInvalidatedByBiometricEnrollment(lock == Lock.Biometric)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (lock == Lock.Biometric) {
                        setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    } else {
                        setUserAuthenticationParameters(UNLOCKED_SECONDS, KeyProperties.AUTH_DEVICE_CREDENTIAL or KeyProperties.AUTH_BIOMETRIC_STRONG)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    setUserAuthenticationValidityDurationSeconds(if (lock == Lock.Biometric) -1 else UNLOCKED_SECONDS)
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
        const val MARK = "K2"
        const val NAMED = 10

        /** What RSA of 2048 bits makes: all that a Kiwi before this wrapped, without a name. */
        const val OLD = 256

        /** Kiwi opens it right after the owner's yes, which it asks for every time; long enough for a slow phone and two keys. */
        const val UNLOCKED_SECONDS = 12
        const val IV = 12
        const val AES = "AES/GCM/NoPadding"
        const val RSA = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"

        // SHA-1 inside MGF1 is what the Keystore does on every Android version; say so on both sides
        val OAEP = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
    }
}

/** This phone as a controller, with Kiwi's lock as the phone keeps it: its keys, its wrong tries, its starts. */
internal fun phoneOf(context: Context, vault: Vault = KeystoreVault(context), lookup: Lookup = Lookup()): Phone {
    val starts = { runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0) }.getOrDefault(0) }
    val tries = LockTries(
        TriesFile(File(context.filesDir, "tries.json")),
        object : LockTries.Clock {
            override fun running() = SystemClock.elapsedRealtime()
            override fun boot() = starts()
        },
    )
    return Phone(File(context.filesDir, "controller.json"), vault, lookup, tries, starts)
}
