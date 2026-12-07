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
    fun read(): VpnKept? = try {
        if (!file.isFile) {
            null
        } else {
            val sealed = file.readBytes()
            val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV)) }
            VpnKept.parse(cipher.doFinal(sealed, IV, sealed.size - IV).decodeToString())
        }
    } catch (e: Exception) {
        // sealed by a key that is gone (the app's data from another phone): there is no VPN here
        null
    }

    fun write(kept: VpnKept) {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(kept.json().toByteArray())
        val next = File(file.parentFile, file.name + ".new")
        next.writeBytes(sealed)
        if (!next.renameTo(file)) {
            file.delete()
            next.renameTo(file)
        }
    }

    fun forget() {
        file.delete()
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
