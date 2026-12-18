package io.github.derlocke_ng.kiwi

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals what rests in a file of the app's, and opens it again. */
interface Sealer {
    fun seal(plain: ByteArray): ByteArray

    /** [SealBroken] where it can never be opened again; any other exception: not now, another time it may be. */
    fun open(sealed: ByteArray): ByteArray

    /** The key goes: what was sealed stays closed for good. */
    fun forget()
}

/** What was sealed cannot be opened any more: its key is gone, or the file is not what was sealed. */
class SealBroken(cause: Throwable? = null) : Exception("sealed by a key that is gone", cause)

/**
 * With a key of the Android Keystore under [alias], which never leaves the phone and which no lock of the owner's
 * guards. Opening never makes a key: one made where the old one did not answer would close everything for good.
 */
class KeystoreSealer(private val alias: String) : Sealer {
    override fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key() ?: newKey()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun open(sealed: ByteArray): ByteArray {
        if (sealed.size <= IV) throw SealBroken()
        val key = key() ?: throw SealBroken()
        try {
            val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, IV)) }
            return cipher.doFinal(sealed, IV, sealed.size - IV)
        } catch (e: AEADBadTagException) {
            throw SealBroken(e)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw SealBroken(e)
        }
    }

    override fun forget() {
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(alias) }
    }

    /** The key, or null where there is none; a Keystore that does not answer throws. */
    private fun key(): SecretKey? = KeyStore.getInstance(STORE).apply { load(null) }.getKey(alias, null) as? SecretKey

    private fun newKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val AES_GCM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}

/** [bytes] in this file, on the disk before they replace the old ones, in one step: a cut never leaves neither. */
internal fun java.io.File.replaceWith(bytes: ByteArray) {
    val next = java.io.File(parentFile, "$name.new")
    java.io.FileOutputStream(next).use { out ->
        out.write(bytes)
        out.fd.sync()
    }
    java.nio.file.Files.move(next.toPath(), toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
}
