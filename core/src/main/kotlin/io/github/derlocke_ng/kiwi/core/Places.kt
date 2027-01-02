package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A place of the control page, as kiwi-server's `ui.py` says it (kiwi-server 632): the page's own
 * description of what it shows, in its words and order, which Kiwi draws as the page does. [place]
 * stays the JSON it came as ({key, title, sub, back, hero, tabs, tab, menu, parts}): the page adds
 * to it, and Kiwi draws what it knows and leaves out the rest. [acts] says what each `do` and `go`
 * is on the page, where the control node says it; [said] is the page's line after an action.
 */
data class PlaceAnswer(
    val place: JsonObject?,
    val said: String,
    val here: String,
    val acts: Map<String, Act?>?,
    /** What the control node shows once (an invite code, a QR code): never part of [place], never kept. */
    val once: List<OnceShown> = emptyList(),
    /** Why something asked for was not done (an order a machine's agent refused): said once, in red, as the page's banner. */
    val error: String = "",
)

/** A code shown once (`shown_once`, kiwi-server 639), and whether it is shown as a QR code. */
class OnceShown(val shown: ShownOnce, val qr: Boolean)

/**
 * A switch in a question, as the page has it ({name, label, off}): Restart now (Reinstall), Unlock it too (Reboot, Power on). The form
 * carries [name]=1 when it is on; one that is [off] stands on, and the form carries it when a person turned it off.
 */
data class AskSwitch(val name: String, val label: String, val off: Boolean = false) {
    val startsOn: Boolean get() = off

    fun sent(on: Boolean): List<Pair<String, String>> = if (on != off) listOf(name to "1") else emptyList()

    companion object {
        fun of(e: JsonElement?): AskSwitch? {
            val o = e as? JsonObject ?: return null
            fun word(k: String) = (o[k] as? JsonPrimitive)?.content.orEmpty()
            val (name, label) = word("name") to word("label")
            return if (name.isEmpty() || label.isEmpty()) null else AskSwitch(name, label, word("off") == "true")
        }
    }
}

/** What a `do` is on the page: a place to open, a form to send (asked first where [confirm] says), text to copy. */
sealed interface Act {
    data class Open(val to: String) : Act

    /** A file of the control node ([path]): saved where the owner says, never shown as a place. */
    data class Download(val path: String) : Act
    data class Send(
        val path: String, val fields: List<Pair<String, String>>, val confirm: String = "", val get: Boolean = false,
        /** The word on the question's button, and a switch in it, where the page says them (kiwi-server 2.462). */
        val verb: String = "", val switch: AskSwitch? = null,
    ) : Act {
        /** The form of a drop-down that acts at once, with the value chosen where its fields say `%s` (kiwi-server 1228). */
        fun filled(value: String) = copy(fields = fields.map { (k, v) -> k to if (v == "%s") value else v })
    }
    data class Copy(val text: String) : Act

    /**
     * A big file (a board's image, a backup) fetched into the phone's Downloads (kiwi-server's download act): from [path]
     * with the token, resumed where it stopped, checked by [sha256] at the end. [name]: the file's name there.
     */
    data class Fetch(val path: String, val name: String, val size: Long, val sha256: String) : Act
}

/** What sending a form led to: a job to follow, another place, or the page's words of what went wrong. */
sealed interface Sent {
    data class Job(val id: String) : Sent

    /** The next place, [to], and the control node's one sentence of what was done ([said]; kiwi-server 1067, empty from an older one). */
    data class Place(val to: String, val said: String = "") : Sent
    data class Said(val text: String, val bad: Boolean) : Sent {
        /** The key of the area the answer is, where it is one and no page beneath it: Accounts in answer to a form of a page of its own (no redirect there). */
        var area: String = ""
            internal set

        /** One short sentence of what was done: it goes by at the foot. What went wrong, or is longer, stays on the place. */
        val passing: Boolean get() = !bad && text.isNotEmpty() && text.length <= 120 && '\n' !in text
    }

    /** The page stayed and shows something once (a new invite code): [once] for Kiwi's dialog. */
    class Shown(val once: List<OnceShown>, val said: String, /** [said] is why the rest was not done: an account made, its controller's invite not. */ val bad: Boolean = false) : Sent
}

object Places {
    /** The network backup as a file, made at that moment. */
    const val NETWORK_BACKUP = "/backups/network.tar"

    /** A path of the control page Kiwi may ask: its own, never another host's or a scheme. */
    fun pathOk(path: String): Boolean =
        path.startsWith("/") && !path.startsWith("//") && '\\' !in path && path.length <= 512 && path.none { it.isISOControl() }

    /**
     * How the lists of the place [path] are looked at by [address], where that is the same page (Show 50 more, a search, a table's
     * filter): its `q-LIST`, `n-LIST` and `q`, one that [path] has and [address] has not as empty. Null: another page.
     */
    fun looks(path: String, address: String): String? {
        if ('#' in address || !pathOk(address)) return null
        val (here, there) = listOf(path, address).map { it.substringBefore('#') }
        fun of(x: String, look: Boolean) = x.substringAfter('?', "").split('&').filter { it.isNotEmpty() && LOOK.matches(it.substringBefore('=')) == look }.sorted()
        if (here.substringBefore('?') != there.substringBefore('?') || of(here, false) != of(there, false)) return null
        val asked = of(there, true)
        val gone = of(here, true).map { it.substringBefore('=') + "=" }.filter { g -> asked.none { it.startsWith(g) } }
        return (asked + gone).sorted().joinToString("&")
    }

    private val LOOK = Regex("q|[qn]-[a-z0-9-]{1,80}")

    /**
     * A place of the page (`/devices`, `/hosts/quince?tab=services`): null where the page has none for that path (406). [looks] (of
     * [looks], "" for a place just opened): its long lists as the page shows them, 50 rows, a search, Show 50 more (kiwi-server's
     * backlog 396); null: every row.
     */
    fun read(api: ControlApi, path: String, looks: String? = null): PlaceAnswer? {
        // (`/access#tor`: the spot on the page is Kiwi's to scroll to, never asked)
        val at = path.substringBefore('#')
        val asked = if (looks == null) at else {
            val new = looks.split('&').filter { it.isNotEmpty() }
            val own = at.substringAfter('?', "").split('&').filter { o -> o.isNotEmpty() && new.none { it.substringBefore('=') == o.substringBefore('=') } }
            at.substringBefore('?') + "?" + (own + new.filter { !it.endsWith("=") } + "lists=1").joinToString("&")
        }
        if (!pathOk(path) || !pathOk(asked)) throw KiwiException(Problem.BadAnswer)
        val answer = api.call("GET", asked)
        return when (answer.status) {
            200 -> of(answer.json) ?: throw KiwiException(Problem.OldControlNode)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            // a control node from before places: its page sends a token it does not take to its login
            in 300..399 -> throw KiwiException(Problem.OldControlNode)
            406 -> null
            404 -> throw KiwiException(Problem.Refused, said = answer.text("error") ?: answer.text("detail"))
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** The answer of a place as JSON; null where it is none (the page's HTML, an older control node). */
    fun of(json: JsonObject): PlaceAnswer? {
        val once = (json["shown_once"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { o ->
            val code = o.str("code").ifEmpty { return@mapNotNull null }
            OnceShown(ShownOnce(o.str("title"), code, o.str("text"), o.str("note"), o.str("warning")), o.str("qr").isNotEmpty())
        }
        val place = (json["place"] as? JsonObject)?.takeIf { it["parts"] is JsonArray }
        // an answer that is no place carries only what is shown once (a device's config, a LUKS password)
        if (place == null && once.isEmpty()) return null
        val acts = (json["acts"] as? JsonObject)?.mapValues { (_, v) -> actOf(v) }
        return PlaceAnswer(place, json.str("said"), json.str("here"), acts, once, json.str("error"))
    }

    /** What a `do` is, asked of the control node (`POST /api/act`); null where the page has no way for it. */
    fun act(api: ControlApi, doing: String, here: String): Act? {
        val answer = api.call("POST", "/api/act", JsonObject(mapOf("do" to JsonPrimitive(doing), "here" to JsonPrimitive(here))))
        return when (answer.status) {
            in 200..299 -> actOf(answer.json)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404 -> null
            405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** {href} or {post, fields, confirm} or {get} or {copy}, as page_act says it; anything else (or a foreign link): none. */
    fun actOf(e: JsonElement?): Act? {
        val o = e as? JsonObject ?: return null
        o.str("download").takeIf { it.isNotEmpty() }?.let { path ->
            if (!pathOk(path)) return null
            val sum = o.str("sha256").lowercase().takeIf { Regex("[0-9a-f]{64}").matches(it) }.orEmpty()
            return Act.Fetch(path, fileName(o.str("name"), path), o.str("size").toLongOrNull()?.coerceAtLeast(0) ?: 0, sum)
        }
        o.str("href").takeIf { it.isNotEmpty() }?.let { to ->
            // said by its type (kiwi-server 2.411); an older control node's network backup is known by its path
            if (pathOk(to) && (o.str("type") == "download" || to == NETWORK_BACKUP)) return Act.Download(to)
            return if (pathOk(to) || to.startsWith("https://")) Act.Open(to) else null
        }
        o.str("copy").takeIf { o.containsKey("copy") }?.let { return Act.Copy(it) }
        val fields = (o["fields"] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.let { k to it.content } }.orEmpty()
        o.str("post").takeIf { it.isNotEmpty() }?.let { return if (pathOk(it)) Act.Send(it, fields, o.str("confirm"), verb = o.str("verb"), switch = AskSwitch.of(o["switch"])) else null }
        o.str("get").takeIf { it.isNotEmpty() }?.let { return if (pathOk(it)) Act.Send(it, fields, get = true) else null }
        return null
    }

    /**
     * A form sent where the page sends it, with what was typed: its answer, a redirect to a job
     * (`/jobs/ID`) or to the next place, or the page's words where it stayed (an error).
     */
    fun send(api: ControlApi, path: String, fields: List<Pair<String, String>>): Sent {
        if (!pathOk(path)) throw KiwiException(Problem.BadAnswer)
        val answer = api.form(path, fields)
        SwitchWaits.of(answer)?.let { throw it }
        val to = answer.location?.let { loc -> loc.substringAfter("://", "").let { if (it.isEmpty()) loc else "/" + it.substringAfter('/', "") } }
        return when {
            answer.status in 300..399 && to != null -> {
                val job = Regex("^/jobs/([A-Za-z0-9._-]{1,80})$").find(to.substringBefore('?'))?.groupValues?.get(1)
                when {
                    job != null -> Sent.Job(job)
                    pathOk(to) -> withoutAnswer(to).let { Sent.Place(it, if (it == to) "" else saidAt(api, to)) }
                    else -> Sent.Said("", false)
                }
            }
            answer.status == 401 || answer.status == 403 && answer.text("error") == null -> throw KiwiException(Problem.LoggedOut)
            // given once and nowhere else (a new account's reset link): shown whatever else went wrong
            !answer.text("error").isNullOrEmpty() && !of(answer.json)?.once.isNullOrEmpty() -> Sent.Shown(of(answer.json)!!.once, answer.text("error").orEmpty(), bad = true)
            // the place again with why nothing was done (Back up now without a machine): no "Done"
            answer.status in 200..299 && !answer.text("error").isNullOrEmpty() -> Sent.Said(answer.text("error").orEmpty(), true)
            answer.status in 200..299 -> of(answer.json)?.let { if (it.once.isNotEmpty()) Sent.Shown(it.once, it.said) else Sent.Said(it.said, false).apply { area = it.place?.takeIf { p -> p["back"] !is JsonObject }?.str("key").orEmpty() } }
                ?: Sent.Said(answer.text("said").orEmpty(), false)
            else -> Sent.Said(answer.text("error") ?: of(answer.json)?.said.orEmpty(), true)
        }
    }

    /** The address without the token of its one sentence (`answer=`): the same place, read again and again. */
    /** A file's name as it may stand in Downloads: no folder, nothing hidden, no odd signs; else the path's last part. */
    fun fileName(name: String, path: String): String {
        fun ok(n: String) = n.takeIf { Regex("[A-Za-z0-9][A-Za-z0-9._+()-]{0,119}").matches(it) && ".." !in it }
        return ok(name) ?: ok(path.substringBefore('?').substringAfterLast('/')) ?: "kiwi-download"
    }

    fun withoutAnswer(to: String): String = Regex("([?&])answer=[^&#]*(&?)").replace(to) { if (it.groupValues[2].isEmpty()) "" else it.groupValues[1] }

    /** What was done, in the control node's words: said to the first who reads the address with its token, a place or not. */
    private fun saidAt(api: ControlApi, to: String): String = try {
        api.call("GET", to.substringBefore('#')).text("said").orEmpty()
    } catch (_: KiwiException) {
        // the form is done: only its sentence got lost
        ""
    }

    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty()
}
