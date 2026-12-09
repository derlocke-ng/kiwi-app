package io.github.derlocke_ng.kiwi.core

import java.security.MessageDigest
import java.security.SecureRandom

/** How a rekey ended, as the control node says: done (who joins again), failed or cancelled (nothing changed), or not known yet. */
sealed class RekeyEnd {
    data class Done(val dropped: List<String>) : RekeyEnd()

    data class NotDone(val said: String) : RekeyEnd()

    data object NotKnown : RekeyEnd()
}

/**
 * The secret store rekeyed to hybrid keys from this phone (`POST /api/store/move`, as the
 * desktop app does it): the phone makes its new key and the new recovery key; the control node
 * gets the public halves, the control page password and the copy key, never the recovery key
 * itself (`/api/store/move`: kiwi-server 2.338 and later; 2.339's `/rekey` is the same). The request has an id the phone notes first: an answer that does not come is asked
 * for by it, and decided only on the control node's word.
 */
object Rekey {
    /** A new id for a rekey: 32 hex digits. */
    fun newId(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    /** The key that signs the network's copies, from the recovery key (kiwi-server's `copy_key_from`). */
    fun copyKey(recovery: String): String = MessageDigest.getInstance("SHA-256")
        .digest("kiwi-server copy key 1\u0000".toByteArray() + recovery.trim().uppercase().toByteArray())
        .joinToString("") { "%02x".format(it) }

    /** The last 8 characters of the recovery key, as the owner types them back. */
    fun typedRight(recovery: String, typed: String): Boolean =
        typed.filterNot { it.isWhitespace() }.uppercase() == recovery.trim().takeLast(8).uppercase()

    /**
     * Ask for it. [key] is the phone's new hybrid key, [recovery] the new recovery key. A refusal
     * (a wrong password, busy, a key of the wrong kind) is [RekeyEnd.NotDone]: nothing changed. No
     * answer at all is [RekeyEnd.NotKnown]: ask [state] with the same id.
     */
    fun ask(api: ControlApi, id: String, password: String, key: AgeKey, recovery: AgeKey): RekeyEnd {
        require(key.combined && recovery.combined)
        val answer = try {
            api.call(
                "POST", "/api/store/move",
                jsonOf("id" to id, "password" to password, "key" to key.public, "recovery" to recovery.public, "copy_key" to copyKey(recovery.secret)),
                // the control node waits up to 15 seconds for a running job, then rekeys: as the desktop app, 120
                readSeconds = 120,
                once = true,
            )
        } catch (e: KiwiException) {
            if (e.problem == Problem.LoggedOut) throw e
            return RekeyEnd.NotKnown
        }
        return when (answer.status) {
            200 -> RekeyEnd.Done(answer.json.texts("dropped"))
            401 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else RekeyEnd.NotDone(answer.text("error").orEmpty())
            // asked before (a request that went through, sent again), or busy: only its id tells how it ended
            409 -> RekeyEnd.NotKnown
            in 400..499 -> RekeyEnd.NotDone(answer.text("error").orEmpty())
            else -> RekeyEnd.NotKnown
        }
    }

    /**
     * How the rekey [id] ended. An id the control node does not know is answered from its store
     * (is [newPublic] one of its keys?), else given up for good there, so that a late request
     * changes nothing.
     */
    fun state(api: ControlApi, id: String, newPublic: String): RekeyEnd {
        if (!Regex("[0-9a-f]{32}").matches(id)) throw KiwiException(Problem.BadAnswer)
        val answer = try {
            api.call("GET", "/api/store/move/$id").let {
                if (it.status == 404) api.call("POST", "/api/store/move/$id/cancel", jsonOf("key" to newPublic)) else it
            }
        } catch (e: KiwiException) {
            if (e.problem == Problem.LoggedOut) throw e
            return RekeyEnd.NotKnown
        }
        if (answer.status == 401) throw KiwiException(Problem.LoggedOut)
        if (answer.status != 200) return RekeyEnd.NotKnown
        return when (answer.text("state")) {
            "done" -> RekeyEnd.Done(answer.json.texts("dropped"))
            "failed", "cancelled" -> RekeyEnd.NotDone(answer.text("error").orEmpty())
            else -> RekeyEnd.NotKnown
        }
    }
}
