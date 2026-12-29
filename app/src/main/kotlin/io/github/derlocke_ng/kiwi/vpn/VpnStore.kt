package io.github.derlocke_ng.kiwi.vpn

import io.github.derlocke_ng.kiwi.KeystoreSealer
import io.github.derlocke_ng.kiwi.SealBroken
import io.github.derlocke_ng.kiwi.Sealer
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.VpnKept
import io.github.derlocke_ng.kiwi.core.replaceWith
import java.io.File

/**
 * The phone's VPN as it rests in [file], sealed with a key of the Android Keystore that never
 * leaves the phone. No lock of the owner's guards it: the VPN has to come up by itself after a
 * restart, before anyone unlocked anything, and it is what leads to the control node at all.
 */
class VpnStore(private val file: File, private val sealer: Sealer = KeystoreSealer("kiwi-vpn")) {
    /** Whether a config is kept that could not be read now (the Keystore said no for a moment): it is not written over. */
    @Volatile
    var unreadable: Boolean = false
        private set

    /** The VPN kept, or null: there is none, it can never be opened again, or it cannot be read now ([unreadable]). */
    fun read(): VpnKept? {
        val read = try {
            if (file.isFile) VpnKept.parse(unseal(file)) else return null.also { unreadable = false }
        } catch (e: SealBroken) {
            // its key is gone for good: nothing is lost by writing over it
            return null.also { unreadable = false }
        } catch (e: Exception) {
            null
        }
        // opened but not understood (a newer Kiwi reads stricter) counts too: the phone's key is in it
        unreadable = read == null
        return read
    }

    fun write(kept: VpnKept) {
        if (unreadable) throw KiwiException(Problem.KeptUnread)
        seal(file, kept.json())
    }

    /**
     * A key the phone made for its place on the VPN, kept from before it is sent until the config
     * it is for is taken: a lost answer must not lose it, or the place could never be used.
     */
    private val pending = File(file.parentFile, file.name.substringBefore('.') + "-key.bin")

    /** The key and the device it is for, or null where there is none. [Problem.KeptUnread]: not now, and no other is made. */
    fun readPending(): Pair<String, String>? = try {
        if (!pending.isFile) null else unseal(pending).split('\n', limit = 2).let { it[0] to it[1] }
    } catch (e: SealBroken) {
        null
    } catch (e: Exception) {
        throw KiwiException(Problem.KeptUnread, e)
    }

    fun writePending(name: String, key: String) = seal(pending, "$name\n$key")

    fun clearPending() {
        pending.delete()
    }

    private fun seal(to: File, text: String) = to.replaceWith(sealer.seal(text.toByteArray()))

    private fun unseal(from: File): String = sealer.open(from.readBytes()).decodeToString()

    fun forget() {
        unreadable = false
        file.delete()
        pending.delete()
        sealer.forget()
    }
}
