package io.github.derlocke_ng.kiwi.unlock

import io.github.derlocke_ng.kiwi.KeystoreSealer
import io.github.derlocke_ng.kiwi.SealBroken
import io.github.derlocke_ng.kiwi.Sealer
import io.github.derlocke_ng.kiwi.core.KeptKit
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.SshKey
import io.github.derlocke_ng.kiwi.core.replaceWith
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Base64

/**
 * What this phone keeps to open a waiting machine itself (kiwi-server's docs/design/unlock-kit.md): the unlock
 * kit as the age file it came as (only the controller key, behind Kiwi's lock, opens it) with the names of its
 * machines, and the phone's own SSH key, sealed by a key of the Android Keystore. Nothing of it rests in plain
 * text: what the SSH key can do is run `unlock` on a boot system, with a password only the kit holds.
 */
class KitStore(dir: File, private val sealer: Sealer = KeystoreSealer("kiwi-unlock-ssh")) {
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
        kitFile.replaceWith(j.toString().toByteArray())
    }

    /**
     * This phone's SSH key for the boot systems as it is kept; null where there is none, or none that could ever be
     * read again. [Problem.KeptUnread]: not now. The boot systems let in this one only, and another reaches them
     * only through the control node: nothing is made here.
     */
    @Synchronized
    fun kept(): SshKey? = try {
        if (keyFile.isFile) SshKey.of(sealer.open(keyFile.readBytes())) else null
    } catch (e: SealBroken) {
        null
    } catch (e: Exception) {
        throw KiwiException(Problem.KeptUnread, e)
    }

    /** The same, or a new one, kept from now on: while the control node is there to take it ([kept] otherwise). */
    @Synchronized
    fun sshKey(): SshKey {
        kept()?.let { return it }
        val made = SshKey.new()
        keyFile.replaceWith(sealer.seal(made.seed))
        return made
    }

    /** Leaving the network: the kit and the key go. */
    fun forget() {
        kitFile.delete()
        keyFile.delete()
        sealer.forget()
    }
}
