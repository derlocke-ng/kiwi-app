package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A credential reset as whoever asks sees it. [state]: none, waiting or ready; [can]: ask, confirm, stop, finish; [left] in seconds. */
data class ResetSeen(
    val state: String,
    val can: Set<String>,
    /** The secret store is closed: asking and finishing take this phone's own key, which opens it (there is no password to open it with). */
    val closed: Boolean,
    val hours: Int,
    val by: String = "",
    val person: String = "",
    val at: Long = 0,
    val left: Long = 0,
    val confirmed: String = "",
    val mine: Boolean = false,
    /** Both are new already, and the control node's disk failed in the last step. */
    val begun: Boolean = false,
    /** Why nothing can be asked, in one word: `no-password` (the admins log in with accounts); "" else, and from a kiwi-server before 2.452. */
    val why: String = "",
    /** The request before this one: when it was asked for, where it ended with both set anew; 0 else. */
    val done: Long = 0,
)

/**
 * The network password and the recovery key are both lost, and this phone is an admin's controller (kiwi-server, `docs/control-reference.md`;
 * `/api/credential-reset`). It asks; for a day everybody who manages the network is told and can stop it, or a second admin confirms. Then this
 * phone, and no other, sets both anew: the recovery key is made here, and only its public half and its copy key are sent.
 *
 * With the secret store closed nobody has a password to open it: the control node then takes the phone's own secret key for the one step
 * (kiwi-server's `docs/design/controllers.md`, "Closed store"). It is sent only after the control node said `closed`, only here, and once
 * for a person's one tap: nothing repeats it, neither a wait nor a lost answer.
 */
object CredentialReset {
    /** How it stands; null: a control node from before it. */
    fun read(api: ControlApi): ResetSeen? {
        val answer = api.call("GET", "/api/credential-reset")
        return when (answer.status) {
            200 -> of(answer.json)
            401 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> null
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** [own]: this phone's key, sent only where the store is closed. */
    fun ask(api: ControlApi, own: AgeKey): ResetSeen = seen(post(api, "", JsonObject(emptyMap()), own))

    /** [seen]: the request that was shown, and no other that came in its place. */
    fun confirm(api: ControlApi, seen: ResetSeen): ResetSeen = seen(post(api, "/confirm", which(seen)))

    fun stop(api: ControlApi, seen: ResetSeen): ResetSeen = seen(post(api, "/stop", which(seen)))

    private fun which(seen: ResetSeen) = JsonObject(mapOf("by" to JsonPrimitive(seen.by), "at" to JsonPrimitive(seen.at)))

    private fun post(api: ControlApi, what: String, body: JsonObject, own: AgeKey? = null): Answer {
        try {
            return api.call("POST", "/api/credential-reset$what", body, readSeconds = 120, once = true)
        } catch (e: KiwiException) {
            if (own == null || e.problem != Problem.StoreClosed) throw e
        }
        val answer = api.call("POST", "/api/credential-reset$what", JsonObject(body + ("key" to JsonPrimitive(own.secret))), readSeconds = 120, single = true)
        // (its token ran out in between: no ended login, and nothing was done)
        if (answer.status == 401) throw KiwiException(Problem.NoAnswer)
        return answer
    }

    private fun seen(answer: Answer): ResetSeen {
        return when (answer.status) {
            200 -> of(answer.json)
            401 -> throw KiwiException(Problem.LoggedOut)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** Both set anew: [password], and [recovery] as made on this phone. How it ended, in [Recovery]'s words: `Both`: they are new, and [Recovery.End.Both.said] says what failed. [own]: as in [ask]. [asked]: when this reset was asked for. */
    fun finish(api: ControlApi, password: String, recovery: AgeKey, own: AgeKey, asked: Long, pause: (Long) -> Unit = Thread::sleep): Recovery.End {
        require(password.trim().length >= Recovery.PASSWORD_LEAST)
        val answer = try {
            post(api, "/finish", jsonOf("password" to password, "recovery" to recovery.public, "copy_key" to Rekey.copyKey(recovery.secret)), own)
        } catch (e: KiwiException) {
            if (e.problem != Problem.NoAnswer) throw e
            return ended(api, asked, pause)
        }
        return when (answer.status) {
            200 -> Recovery.End.Done
            401 -> throw KiwiException(Problem.LoggedOut)
            in 400..499 -> if (answer.json.flag("begun")) Recovery.End.Both(answer.text("error").orEmpty()) else Recovery.End.NotDone(answer.text("error").orEmpty())
            // a job runs there: said before anything is done
            503 -> if (answer.json.flag("busy")) Recovery.End.NotDone(answer.text("error").orEmpty()) else ended(api, asked, pause)
            else -> ended(api, asked, pause)
        }
    }

    /**
     * The answer was lost, not what was done: how it ended is asked, and nothing is sent again. The control node waits some seconds for a
     * running job before it does anything, and says that the reset still stands meanwhile: asked every five seconds for half a minute. After
     * that nobody knows, and the new recovery key is to be kept, as it may count in a moment.
     */
    private fun ended(api: ControlApi, asked: Long, pause: (Long) -> Unit): Recovery.End {
        for (again in 0..ASKED_AGAIN) {
            if (again > 0) pause(5_000)
            val now = try {
                read(api) ?: return Recovery.End.NotKnown
            } catch (e: KiwiException) {
                // (it may start anew right now; a login that ended is not asked with again)
                if (e.problem == Problem.NoAnswer) continue
                return Recovery.End.NotKnown
            }
            if (now.begun) return Recovery.End.Both("")
            if (asked != 0L && now.done == asked) return Recovery.End.Done
            // stopped meanwhile, or another one's: no later look says more
            if (now.state != "ready") return Recovery.End.NotKnown
        }
        return Recovery.End.NotKnown
    }

    private const val ASKED_AGAIN = 6

    internal fun of(json: JsonObject): ResetSeen {
        fun number(key: String) = (json[key] as? JsonPrimitive)?.longOrNull ?: 0L
        val state = json.text("state").orEmpty()
        if (state !in setOf("none", "waiting", "ready")) throw KiwiException(Problem.BadAnswer)
        val last = json["last"] as? JsonObject
        val done = if (last?.text("how") == "done") (last["asked"] as? JsonPrimitive)?.longOrNull ?: 0L else 0L
        return ResetSeen(
            state, json.texts("can").toSet(), json.flag("closed"), number("hours").toInt(), json.text("by").orEmpty(), json.text("person").orEmpty(),
            number("at"), number("left"), json.text("confirmed").orEmpty(), json.flag("mine"), json.flag("begun"), json.text("why").orEmpty(), done,
        )
    }
}
