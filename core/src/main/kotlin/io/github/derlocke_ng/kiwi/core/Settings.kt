package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** A choice of a field: what is stored, what it is called, and a line on it. */
data class Choice(val value: String, val label: String, val help: String = "")

/** A button beside a setting: [label], the page's [style] ("flat", "suggested"), and what it does. */
data class FieldButton(val label: String, val style: String, val act: Act)

/**
 * A setting as the control page's form has it (kiwi-server's form.py). [value] is what is set
 * here, as text; null where nothing is, and then [inherited] counts. A secret says only
 * whether it is [set]. A module list is in [modules] and [inheritedModules].
 */
data class Field(
    val name: String,
    val type: String,
    val label: String,
    val help: String,
    val placeholder: String,
    val choices: List<Choice>,
    val value: String?,
    val inherited: String?,
    val secret: Boolean,
    val set: Boolean,
    val more: Boolean,
    val modules: List<String>? = null,
    val inheritedModules: List<String>? = null,
    /** The field's own buttons, as the settings place has them (kiwi-server 1279: Data disks' "Disks it has…"). */
    val buttons: List<FieldButton> = emptyList(),
    /** A nested block as the page's form has it, YAML, and taken back so (kiwi-server after 2.447). */
    val yaml: Boolean = false,
) {
    /** What counts now: what is set here, or what is inherited. */
    val shown: String get() = value ?: inherited.orEmpty()

    /** A field the app can change: everything but a nested block of an older control node, which gives it as JSON only. */
    val editable: Boolean get() = type != "object" || yaml

    /** Whether it is many lines of text. */
    val multiline: Boolean get() = type in setOf("lines", "map", "text", "object")
}

/**
 * A group of settings, as the page shows it: the everyday ones first, [advanced] tucked away.
 * A module's own group names it ([module]); while the module is not on ([off]) the page hides it.
 */
data class Group(
    val id: String,
    val title: String,
    val help: String,
    val advanced: Boolean,
    val fields: List<Field>,
    val module: String = "",
    val off: Boolean = false,
)

/** The settings of one machine ([host]) or, with null, of every machine; [layout]: as the page lays them out, null from an older control node. */
data class SettingsForm(val host: String?, val groups: List<Group>, val layout: SettingsLayout? = null)

/** What saving said: how many settings were written, the job that applies them, and what was wrong (then nothing was saved). */
/** [said]: what brings it to the machines, in the page's words ("The machines take it within a minute"); "" from an older control node. */
data class Saved(val saved: Int, val job: String?, val error: String?, val wrong: Map<String, String>, val said: String = "")

/** A field changed in the app: text, yes or no, a module list; or a secret cleared. */
sealed interface Change {
    data class Text(val text: String) : Change
    data class Yes(val on: Boolean) : Change
    data class Modules(val names: List<String>) : Change
    data object Clear : Change
}

/**
 * The control page's settings, read and saved through `/api/settings` (kiwi-server 2.213.0 and
 * newer). The control node checks every value and writes only what changed: the app only shows
 * the form and hands over what the owner typed.
 */
object Settings {
    /** [section]: the one asked for (a link of the page), which the page names as it is now. */
    fun read(api: ControlApi, host: String?, section: String? = null): SettingsForm {
        if (host != null && !isControllerName(host)) throw KiwiException(Problem.BadName)
        val form = of(answered(api.call("GET", "/api/settings" + (host?.let { "?host=$it" } ?: ""))))
        // the page's layout (kiwi-server 2.4xx): where it cannot be read, Kiwi's own as before
        val layout = try {
            SettingsPages.of(Places.read(api, SettingsPages.path(host, section))?.place)
        } catch (e: KiwiException) {
            if (e.problem == Problem.LoggedOut) throw e
            null
        }
        return form.copy(layout = layout)
    }

    /** The form as `/api/settings` gives it. */
    fun of(j: JsonObject): SettingsForm {
        return SettingsForm(
            host = j.text("host"),
            groups = j.objects("groups").map { g ->
                Group(
                    id = g.text("id").orEmpty(),
                    title = g.text("title").orEmpty(),
                    help = g.text("help").orEmpty(),
                    advanced = g.flag("advanced"),
                    fields = g.objects("fields").mapNotNull { field(it) },
                    module = g.text("module").orEmpty(),
                    off = g.flag("off"),
                )
            }.filter { it.fields.isNotEmpty() },
        )
    }

    /** Save [changes] (by field name); with [apply], the control node applies them as a job. */
    fun save(api: ControlApi, host: String?, changes: Map<String, Change>, apply: Boolean): Saved {
        val values = changes.filterValues { it != Change.Clear }.mapValues { (_, c) ->
            when (c) {
                is Change.Text -> JsonPrimitive(c.text)
                is Change.Yes -> JsonPrimitive(c.on)
                is Change.Modules -> JsonArray(c.names.map { JsonPrimitive(it) })
                Change.Clear -> JsonNull
            }
        }
        val body = JsonObject(
            mapOf(
                "host" to (host?.let { JsonPrimitive(it) } ?: JsonNull),
                "values" to JsonObject(values),
                "clear" to JsonArray(changes.filterValues { it == Change.Clear }.keys.map { JsonPrimitive(it) }),
                "apply" to JsonPrimitive(apply),
            ),
        )
        val answer = api.call("POST", "/api/settings", body)
        if (answer.status == 400) {
            val wrong = (answer.json["wrong"] as? JsonObject).orEmpty().mapValues { (_, v) -> (v as? JsonPrimitive)?.content.orEmpty() }
            return Saved(0, null, answer.text("error"), wrong.ifEmpty { mapOf("" to answer.text("error").orEmpty()) })
        }
        val j = answered(answer)
        // the names of what was saved; a number from an older control node
        val saved = when (val s = j["saved"]) {
            is JsonArray -> s.size
            is JsonPrimitive -> s.content.toIntOrNull() ?: 0
            else -> 0
        }
        return Saved(saved, j.text("job")?.takeIf { Jobs.isJobId(it) }, j.text("error"), emptyMap(), j.text("said").orEmpty())
    }

    private fun field(f: JsonObject): Field? {
        val name = f.text("name")?.takeIf { it.isNotEmpty() } ?: return null
        val type = f.text("type").orEmpty()
        val modules = type == "modules"
        // a nested block with its text: that is what is shown and sent; what is not set stays null, not ""
        val yaml = type == "object" && f.text("text") != null
        fun shown(key: String, text: String) = if (yaml) f.text(text)?.takeIf { it.isNotEmpty() || f[key] !is JsonNull && f[key] != null } else textOf(type, f[key])
        return Field(
            name = name,
            type = type,
            // `group`: a heading of its own within the section, said before the label as the page does ("Secret store: Tang servers")
            label = listOfNotNull(f.text("group")?.takeIf { it.isNotEmpty() }, f.text("label").orEmpty().ifEmpty { name }).joinToString(": "),
            help = f.text("help").orEmpty(),
            placeholder = f.text("placeholder").orEmpty(),
            choices = f.objects("options").mapNotNull { o -> o.text("value")?.let { Choice(it, o.text("label").orEmpty().ifEmpty { it }, o.text("help").orEmpty()) } },
            value = if (modules) null else shown("value", "text"),
            inherited = if (modules) null else shown("inherited", "inherited_text"),
            secret = f.flag("secret"),
            set = f.flag("set"),
            more = f.flag("more"),
            modules = if (modules) (f["value"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } else null,
            inheritedModules = if (modules) (f["inherited"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } else null,
            buttons = f.objects("buttons").mapNotNull(::button),
            yaml = yaml,
        )
    }

    /**
     * A field's button with its act, the same rule as a place's acts: none (null, a role that may not) is left out, and
     * so is one Kiwi's settings have no way for (only a place, a file and a copy are taken here).
     */
    private fun button(b: JsonObject): FieldButton? {
        val label = b.text("label")?.takeIf { it.isNotEmpty() } ?: return null
        val act = Places.actOf(b["act"]) ?: return null
        if (act !is Act.Open && act !is Act.Download && act !is Act.Copy) return null
        return FieldButton(label, b.text("style").orEmpty(), act)
    }

    /** A value as text, as the page's form writes it (form.to_text): null where nothing is. */
    internal fun textOf(type: String, value: JsonElement?): String? = when (value) {
        null, JsonNull -> null
        is JsonPrimitive -> when {
            type == "bool" -> value.booleanOrNull?.let { if (it) "yes" else "no" } ?: value.content
            else -> value.content
        }
        is JsonArray -> value.joinToString(if (type == "lines") "\n" else " ") { (it as? JsonPrimitive)?.content ?: it.toString() }
        is JsonObject -> if (type == "map") value.entries.joinToString("\n") { (k, v) -> "$k=" + ((v as? JsonPrimitive)?.content ?: v.toString()) } else value.toString()
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        405 -> throw KiwiException(Problem.OldControlNode)
        404 -> throw if (answer.text("error") == null) KiwiException(Problem.OldControlNode) else KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }

}
