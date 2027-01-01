package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * One question to a backup: where ([path], a machine's `backups/open` or `backups/ls`) and what ([q], the control node's own
 * JSON, sent back as it came). It names a person's folders: kept in memory only, and never part of a log's line.
 */
class BackupAsk(val path: String, val q: String) {
    override fun equals(other: Any?) = other is BackupAsk && other.path == path && other.same == same
    override fun hashCode() = path.hashCode() * 31 + same.hashCode()
    override fun toString() = "BackupAsk"

    /** Two questions are one whatever the order of their fields. */
    private val same: JsonElement? by lazy { runCatching { Json.parseToJsonElement(q) }.getOrNull() }
}

/**
 * Looking into a backup and taking files out (kiwi-server's Open a backup, its `openbackup.py`): the machine it is of need not
 * run. The control node asks the backup server and answers with a place whose part `files` is the folder; a question and a
 * download go as the page sends them, a form with the field `q`. What comes out of a backup goes where the person chose, and nowhere else.
 */
object OpenBackup {
    private const val MACHINE = "[a-z0-9][a-z0-9-]{0,62}"
    private val LOOK = Regex("/api/machines/$MACHINE/backups/(open|ls)")
    private val GET = Regex("/api/machines/$MACHINE/backups/download")

    /** A backup server reads its list, or a folder of a hundred thousand files: minutes, and the person can cancel. */
    private const val READ_SECONDS = 600L

    /** The question a button of the page is, or null for any other form; [q]: the row's own, where the button has none. */
    fun askOf(act: Act.Send, q: JsonObject? = null): BackupAsk? =
        if (!LOOK.matches(act.path)) null else BackupAsk(act.path, q?.toString() ?: act.fields.lastOrNull { it.first == "q" }?.second ?: "{}")

    fun getsFiles(act: Act?): Boolean = act is Act.Send && GET.matches(act.path)

    /** What the backup says; why it says nothing is [KiwiException.words], the control node's own. [begun] gets what ends the wait. Blocks. */
    fun look(api: ControlApi, ask: BackupAsk, begun: (cancel: () -> Unit) -> Unit = {}): PlaceAnswer {
        if (!LOOK.matches(ask.path)) throw KiwiException(Problem.BadAnswer)
        val answer = api.form(ask.path, listOf("q" to ask.q), READ_SECONDS, begun)
        val said = answer.text("error")?.takeIf { it.isNotEmpty() }
        return when {
            answer.status == 401 || answer.status == 403 && said == null -> throw KiwiException(Problem.LoggedOut)
            // the store closed meanwhile: a browser is sent to the lock screen
            answer.status in 300..399 -> throw KiwiException(Problem.StoreClosed)
            said != null -> throw KiwiException(Problem.Refused, said = said)
            answer.status in 200..299 -> Places.of(answer.json)?.takeIf { it.place != null } ?: throw KiwiException(Problem.BadAnswer)
            else -> throw KiwiException(Problem.Refused)
        }
    }

    /** The question of a download: the folder [here] and what is ticked in it, each pick as the page's row gives it (`pick`, as JSON). */
    fun download(here: JsonObject, picks: Collection<String>): String =
        JsonObject(here + ("names" to JsonArray(picks.map { Json.parseToJsonElement(it) }))).toString()

    /**
     * The files asked for with [q] into [open]'s stream: one as it is, more or a folder as one ZIP. [open] gets its name and
     * its length. Nothing is resumed: what breaks off is [Problem.BrokeOff], and whoever keeps the file deletes it. Blocks.
     */
    fun fetch(
        api: ControlApi, path: String, q: String, open: (name: String, length: Long) -> java.io.OutputStream,
        onProgress: (done: Long, total: Long) -> Unit, begun: (cancel: () -> Unit) -> Unit = {},
    ) {
        if (!GET.matches(path)) throw KiwiException(Problem.BadAnswer)
        api.formFile(path, listOf("q" to q), READ_SECONDS, { name, length -> open(fileName(name), length) }, onProgress, begun)
    }

    /**
     * The name [said] of a file of somebody's, as it may stand in Downloads: in any script, but no folder, nothing hidden, no
     * sign that turns the writing around or ends a line, and short enough for every file system (200 bytes) with its ending kept.
     */
    fun fileName(said: String): String {
        val clean = said.map { c -> if (c.isISOControl() || c in "/\\:*?\"<>|" || Character.getType(c) == Character.FORMAT.toInt()) '_' else c }.joinToString("")
            .trim().trimStart('.').trimEnd('.', ' ')
        if (clean.isEmpty()) return "backup"
        val end = clean.substringAfterLast('.', "").takeIf { it.length in 1..10 && it.length < clean.length - 1 }?.let { ".$it" }.orEmpty()
        var stem = clean.removeSuffix(end)
        while ((stem + end).toByteArray().size > 200) stem = stem.substring(0, stem.offsetByCodePoints(stem.length, -1))
        return stem.trimEnd() + end
    }

    /** The name in a `Content-Disposition`: the one in UTF-8 first. */
    internal fun nameIn(disposition: String): String? {
        Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(disposition)?.groupValues?.get(1)?.let { coded ->
            // ('+' is itself here, as in no form)
            runCatching { java.net.URLDecoder.decode(coded.trim().replace("+", "%2B"), "UTF-8") }.getOrNull()?.let { return it }
        }
        return Regex("filename=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(disposition)?.groupValues?.get(1)
    }
}
