package io.github.derlocke_ng.kiwi.vpn

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.derlocke_ng.kiwi.core.VpnKept
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The phone's VPN as it rests in [file], sealed with a key of the Android Keystore that never
 * leaves the phone. No lock of the owner's guards it: the VPN has to come up by itself after a
 * restart, before anyone unlocked anything, and it is what leads to the control node at all.
 */
class VpnStore(private val file: File) {
    /** Whether a config is kept that could not be read now (the Keystore said no for a moment): it is not written over. */
    var unreadable: Boolean = false
        private set

    fun read(): VpnKept? = try {
        if (!file.isFile) {
            null
        } else {
            val sealed = file.readBytes()
            val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV)) }
            // opened but not read (a newer Kiwi reads stricter): the phone's key is in it, so never written over
            VpnKept.parse(cipher.doFinal(sealed, IV, sealed.size - IV).decodeToString()) ?: throw IllegalStateException("unreadable")
        }
    } catch (e: Exception) {
        // sealed by a key that is gone, or the Keystore did not answer: nothing to use now, and nothing to write over
        unreadable = file.isFile
        null
    }

    fun write(kept: VpnKept) {
        if (unreadable) throw IllegalStateException("the kept VPN could not be read: start Kiwi again, or take the VPN off this phone")
        seal(file, kept.json())
    }

    /**
     * A key the phone made for its place on the VPN, kept from before it is sent until the config
     * it is for is taken: a lost answer must not lose it, or the place could never be used.
     */
    private val pending = File(file.parentFile, file.name.substringBefore('.') + "-key.bin")

    fun readPending(): Pair<String, String>? = try {
        if (!pending.isFile) null else unseal(pending).split('\n', limit = 2).let { it[0] to it[1] }
    } catch (e: Exception) {
        null
    }

    fun writePending(name: String, key: String) = seal(pending, "$name\n$key")

    fun clearPending() {
        pending.delete()
    }

    private fun seal(to: File, text: String) {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(text.toByteArray())
        val next = File(to.parentFile, to.name + ".new")
        // on the disk before it replaces the old one, in one step: a cut never leaves neither
        java.io.FileOutputStream(next).use { out ->
            out.write(sealed)
            out.fd.sync()
        }
        java.nio.file.Files.move(next.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

    private fun unseal(from: File): String {
        val sealed = from.readBytes()
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV)) }
        return cipher.doFinal(sealed, IV, sealed.size - IV).decodeToString()
    }

    fun forget() {
        unreadable = false
        file.delete()
        pending.delete()
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "kiwi-vpn"
        const val AES_GCM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
