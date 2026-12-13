package io.github.derlocke_ng.kiwi.unlock

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.derlocke_ng.kiwi.core.KeptKit
import io.github.derlocke_ng.kiwi.core.SshKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * What this phone keeps to open a waiting machine itself (kiwi-server's docs/design/unlock-kit.md): the unlock
 * kit as the age file it came as (only the controller key, behind Kiwi's lock, opens it) with the names of its
 * machines, and the phone's own SSH key, sealed by a key of the Android Keystore. Nothing of it rests in plain
 * text: what the SSH key can do is run `unlock` on a boot system, with a password only the kit holds.
 */
class KitStore(dir: File) {
    private val kitFile = File(dir, "unlock-kit.json")
    private val keyFile = File(dir, "unlock-ssh.bin")

    /** The kit kept and the machines in it (by name: nothing secret), or null. */
    fun read(): Pair<KeptKit, List<String>>? = try {
        if (!kitFile.isFile) {
            null
        } else {
            val j = JSONObject(kitFile.readText())
            val names = j.optJSONArray("names") ?: JSONArray()
            KeptKit(Base64.getDecoder().decode(j.getString("kit")), j.getString("sum"), j.getString("for")) to
                (0 until names.length()).map { names.getString(it) }
        }
    } catch (e: Exception) {
        null
    }

    fun write(kit: KeptKit, names: List<String>) {
        val j = JSONObject()
            .put("kit", Base64.getEncoder().encodeToString(kit.blob))
            .put("sum", kit.sum)
            .put("for", kit.forKey)
            .put("names", JSONArray(names))
        replace(kitFile, j.toString().toByteArray())
    }

    /** This phone's SSH key for the boot systems: the one kept, else a new one, kept from now on. */
    @Synchronized
    fun sshKey(): SshKey {
        runCatching {
            if (keyFile.isFile) return SshKey.of(unseal(keyFile.readBytes()))
        }
        val made = SshKey.new()
        replace(keyFile, seal(made.seed))
        return made
    }

    /** Leaving the network: the kit and the key go. */
    fun forget() {
        kitFile.delete()
        keyFile.delete()
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun replace(to: File, bytes: ByteArray) {
        val next = File(to.parentFile, to.name + ".new")
        java.io.FileOutputStream(next).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        java.nio.file.Files.move(next.toPath(), to.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

    private fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun unseal(sealed: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV)) }
        return cipher.doFinal(sealed, IV, sealed.size - IV)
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
        const val ALIAS = "kiwi-unlock-ssh"
        const val AES_GCM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
