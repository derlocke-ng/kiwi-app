package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** A person with an account of the network, and the groups that matter on the Accounts page. */
data class Person(val name: String, val display: String, val admin: Boolean, val computers: Boolean, val games: Boolean, val jabber: Boolean)

/** An invite code, without the code itself (shown once, when made): its last letters, for whom, how often used, until when. */
data class InviteCode(val hint: String, val note: String, val used: Int, val uses: Int, val until: Long?, val live: Boolean)

/** Someone who asked for an account at the sign-up page and waits. [at] in seconds since 1970. */
data class Request(val hint: String, val name: String, val why: String, val at: Long?)

/**
 * One part of the network and what it keeps of a person: [found] true (and [what]), false
 * (nothing), or null where it cannot tell (then [what] says so); [error] it did not answer.
 * [why] it is not ticked by itself: "retention" (a legal duty to keep), "own" (only the same
 * name), "orgs" (they own organisations alone).
 */
data class EraseRow(
    val key: String,
    val label: String,
    val machine: String,
    val part: String,
    val what: String,
    val found: Boolean?,
    val error: Boolean,
    val why: String,
    val tick: Boolean,
) {
    /** Whether it can be ticked: it keeps something, and it is no the accounts themselves (they go last, always). */
    val choosable: Boolean get() = found == true && part != "accounts"
}

/** Where a person has data, as Erase everywhere lists it: each part, how long backups keep it, the parts that did not answer. */
/** [backupsAt]: the backup server whose retention [backups] is, where it is set (kiwi-server 1254); "" not said. */
data class ErasePlan(
    val name: String,
    val rows: List<EraseRow>,
    val backups: String,
    val failing: List<String>,
    val anything: Boolean,
    val error: String?,
    val backupsAt: String = "",
)

/** Jabber's own sign-up, where the network has one: who waits for an address, its invite codes. */
data class JabberView(val waiting: List<Request>, val invites: List<InviteCode>)

/** The Accounts page: whether the network has accounts at all, the people, the codes, who waits; Jabber's, where there is. */
data class AccountsView(
    val available: Boolean,
    val people: List<Person>,
    val invites: List<InviteCode>,
    val waiting: List<Request>,
    val error: String?,
    val jabber: JabberView? = null,
)

/** Something the control node shows this once: a code, a link. Never kept by the app. [warning]: what went wrong beside it, in its words. */
class ShownOnce(val title: String, val value: String, val text: String, val note: String, val warning: String = "") {
    override fun toString(): String = "ShownOnce($title)"
}

/**
 * The network's accounts, as the Accounts page has them (`/api/accounts`, kiwi-server 2.213.0
 * and newer). The control node and the accounts machine do the work: the app asks.
 */
object Accounts {
    fun read(api: ControlApi): AccountsView {
        val j = answered(api.call("GET", "/api/accounts"))
        return AccountsView(
            available = (j["available"] as? JsonPrimitive)?.content == "true",
            people = j.objects("people").mapNotNull { p ->
                val name = p.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                Person(name, p.text("display").orEmpty().ifEmpty { name }, p.flag("admin"), p.flag("computers"), p.flag("games"), p.flag("jabber"))
            },
            invites = codes(j),
            waiting = waiting(j),
            error = j.text("error"),
            jabber = (j["jabber"] as? JsonObject)?.let { JabberView(waiting(it), codes(it)) },
        )
    }

    private fun codes(j: JsonObject) = j.objects("invites").map { i ->
        InviteCode(i.text("hint").orEmpty(), i.text("note").orEmpty(), i.int("used"), i.int("uses"), i.time("until"), i.flag("live"))
    }

    private fun waiting(j: JsonObject) = j.objects("waiting").mapNotNull { r ->
        val hint = r.text("hint")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        Request(hint, r.text("name").orEmpty(), r.text("why").orEmpty(), r.time("at"))
    }

    /**
     * A new invite code for [note] (for whom), for [uses] accounts, good for [days]: shown this
     * once. With [jabber], one of Jabber's own sign-up, and so for the three below.
     */
    fun invite(api: ControlApi, note: String, uses: Int, days: Int, jabber: Boolean = false): ShownOnce? =
        act(api, op("invite", jabber), note = note, uses = uses.coerceIn(1, 50), days = days.coerceIn(1, 90))

    fun accept(api: ControlApi, hint: String, jabber: Boolean = false) = act(api, op("accept", jabber), hint = hint)

    fun deny(api: ControlApi, hint: String, jabber: Boolean = false) = act(api, op("deny", jabber), hint = hint)

    /** Withdraw an invite code: it makes no account any more. */
    fun withdraw(api: ControlApi, hint: String, jabber: Boolean = false) = act(api, op("revoke", jabber), hint = hint)

    private fun op(what: String, jabber: Boolean) = if (jabber) "jabber-$what" else what

    /** A new account: the link that sets its password, shown this once. */
    fun create(api: ControlApi, name: String): ShownOnce? = act(api, "create", name = name)

    /** A new password link for an account, shown this once. */
    fun link(api: ControlApi, name: String): ShownOnce? = act(api, "link", name = name)

    fun delete(api: ControlApi, name: String) = act(api, "delete", name = name)

    /** Where [name] has data: every part is asked, which takes a while. Posted, so the name is in no address. */
    fun where(api: ControlApi, name: String): ErasePlan {
        if (!isAccountName(name)) throw KiwiException(Problem.BadName)
        val j = answered(api.call("POST", "/api/accounts/where", JsonObject(mapOf("name" to JsonPrimitive(name)))))
        return ErasePlan(
            name = j.text("name").orEmpty(),
            rows = j.objects("rows").mapNotNull { r ->
                val key = r.text("key")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                EraseRow(
                    key = key,
                    label = r.text("label").orEmpty().ifEmpty { key },
                    machine = r.text("machine").orEmpty(),
                    part = r.text("part").orEmpty(),
                    what = r.text("what").orEmpty(),
                    found = (r["found"] as? JsonPrimitive)?.takeIf { !it.isString && it.content != "null" }?.content?.toBooleanStrictOrNull(),
                    error = r["error"].let { it != null && it.toString() !in setOf("null", "false", "\"\"") },
                    why = r.text("why").orEmpty(),
                    tick = r.flag("tick"),
                )
            },
            backups = (j["backups"] as? JsonObject)?.text("text").orEmpty(),
            failing = j.texts("failing"),
            anything = j.flag("anything"),
            error = j.text("error"),
            backupsAt = (j["backups"] as? JsonObject)?.text("at")?.takeIf { isDeviceName(it) }.orEmpty(),
        )
    }

    /** Erase [name] in the [parts] (their keys), then the account, as a job. Cannot be undone. */
    fun erase(api: ControlApi, name: String, parts: List<String>): String {
        if (!isAccountName(name)) throw KiwiException(Problem.BadName)
        val body = JsonObject(mapOf("op" to JsonPrimitive("erase"), "name" to JsonPrimitive(name), "parts" to JsonArray(parts.map { JsonPrimitive(it) })))
        return answered(api.call("POST", "/api/accounts", body)).text("job")?.takeIf { Jobs.isJobId(it) } ?: throw KiwiException(Problem.BadAnswer)
    }

    /** In a group or out of it: [group] is `admins`, `computers` or `games`. */
    fun member(api: ControlApi, group: String, name: String, on: Boolean) = act(api, group, name = name, note = if (on) "on" else "off")

    private fun act(api: ControlApi, op: String, name: String = "", hint: String = "", note: String = "", uses: Int = 1, days: Int = 14): ShownOnce? {
        if (name.isNotEmpty() && !isAccountName(name)) throw KiwiException(Problem.BadName)
        val body = JsonObject(
            mapOf(
                "op" to JsonPrimitive(op), "name" to JsonPrimitive(name), "hint" to JsonPrimitive(hint),
                "note" to JsonPrimitive(note), "uses" to JsonPrimitive(uses), "days" to JsonPrimitive(days),
            ),
        )
        val shown = answered(api.call("POST", "/api/accounts", body))["shown"] as? JsonObject ?: return null
        val value = shown.text("value")?.takeIf { it.isNotEmpty() } ?: return null
        return ShownOnce(shown.text("title").orEmpty(), value, shown.text("text").orEmpty(), shown.text("note").orEmpty(), shown.text("warning").orEmpty())
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> throw KiwiException(Problem.OldControlNode)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }


    private fun JsonObject.int(key: String): Int = (this[key] as? JsonPrimitive)?.intOrNull ?: 0

    private fun JsonObject.time(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong()
}

/** An account's name as the accounts machine takes it. */
fun isAccountName(name: String): Boolean = Regex("[a-z0-9][a-z0-9._-]{0,63}").matches(name)
