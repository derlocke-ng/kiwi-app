package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One field of the control page's Add a machine form (kiwi-server 577), as the page has it:
 * [type] text, password, choice, check, apps, sign-in (the hoster's), server (one of its servers).
 */
data class FormField(
    val name: String,
    val label: String,
    val type: String,
    val help: String,
    val required: Boolean,
    val default: String,
    val choices: List<Choice>,
    val placeholder: String,
    val suggestions: List<String>,
    val advanced: Boolean,
    /** What a hosting provider is signed in with, where it has no page for it: typed, sent once and kept nowhere here. */
    val keys: List<HosterKey> = emptyList(),
    /** What a switch's ⓘ says (Use empty disk, kiwi-server 2.459.0); the other fields have it as their [help] where they have none. */
    val info: String = "",
) {
    override fun toString(): String = "FormField($name)"
}

/** One thing a hosting provider asks for (an API key, its secret, a customer number). */
data class HosterKey(val key: String, val title: String, val secret: Boolean, val help: String) {
    companion object {
        fun of(list: List<JsonObject>): List<HosterKey> = list.mapNotNull { k ->
            // (what does not say that it is no secret is one)
            k.text("key")?.takeIf { it.isNotEmpty() }?.let { HosterKey(it, k.text("title").orEmpty().ifEmpty { it }, (k["secret"] as? JsonPrimitive)?.content != "false", k.text("help").orEmpty()) }
        }

        /** The body of a sign-in: the keys typed, or none where the provider has a page. */
        fun body(typed: Map<String, String>): Map<String, kotlinx.serialization.json.JsonElement> =
            if (typed.isEmpty()) emptyMap() else mapOf("keys" to JsonObject(typed.mapValues { JsonPrimitive(it.value.trim()) }))
    }
}

/** A way a kind of machine comes in (from a stick, already running, at netcup…), with its form. */
data class AddWay(val way: String, val title: String, val text: String, val fields: List<FormField>, val form: String = "")

/** A kind of machine (at home, rented, a board, a router…) and its ways. */
data class AddMachineKind(val kind: String, val title: String, val text: String, val ways: List<AddWay>)

/** What Add a machine offers now, and the hosters it knows. */
data class AddMachineForm(
    val kinds: List<AddMachineKind>, val providers: List<Hoster>, val apps: AppCatalogue = AppCatalogue(),
    /** A running machine taken over may end with the question for its SSH host key ([AdoptKey]); an older control node never asks. */
    val asksKey: Boolean = false,
)

/** A hoster kiwi-server installs at (netcup): [loginKept] when it is signed in already. */
data class Hoster(val provider: String, val name: String, val loginKept: Boolean)

/** What adding gave: a machine and its first job and next step, a desktop's enrolment code, a router's job. */
class AddedMachine(val kind: String, val name: String, val job: String?, val next: SetupCard?, val joinCode: String) {
    override fun toString(): String = "AddedMachine($kind $name)"
}

/** A machine's or desktop's install media: none, being made, ready (its size, kind iso or img, file name, sum). */
data class MediaInfo(val state: String, val size: Long?, val kind: String, val file: String, val sha256: String)

/** The form was refused: what is wrong with each field. */
class FormRefused(said: String, val wrong: Map<String, String>) : TurnedDown(said)

object Provision {
    fun form(api: ControlApi): AddMachineForm {
        val j = answered(api.call("GET", "/api/machines/add"))
        // the picker's apps, by category: for an apps field that names none itself (the page's picker)
        val catalogue = AppCatalogue.of(j)
        val apps = catalogue.groups.flatMap { it.apps }
        fun withApps(f: FormField) = if (f.type == "apps" && f.choices.isEmpty()) f.copy(choices = apps) else f
        return AddMachineForm(
            kinds = j.objects("kinds").mapNotNull { k ->
                val kind = k.text("kind")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                AddMachineKind(
                    kind, k.text("title").orEmpty(), k.text("text").orEmpty(),
                    k.objects("ways").mapNotNull { w ->
                        val way = w.text("way")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        AddWay(way, w.text("title").orEmpty(), w.text("text").orEmpty(), w.objects("fields").mapNotNull(::field).map(::withApps), w.text("form").orEmpty())
                    },
                )
            },
            providers = j.objects("providers").mapNotNull { p ->
                p.text("provider")?.takeIf { it.isNotEmpty() }?.let { Hoster(it, p.text("name").orEmpty().ifEmpty { it }, p.flag("login_kept")) }
            },
            apps = catalogue,
            asksKey = j.flag("fingerprint"),
        )
    }

    private fun field(f: JsonObject): FormField? {
        val name = f.text("name")?.takeIf { it.isNotEmpty() } ?: return null
        val choices = (f["choices"] as? JsonArray).orEmpty().mapNotNull { c ->
            when (c) {
                is JsonObject -> c.text("value")?.let { Choice(it, c.text("label").orEmpty().ifEmpty { it }, (c.text("help") ?: c.text("sub")).orEmpty()) }
                is JsonPrimitive -> Choice(c.content, c.content)
                else -> null
            }
        }
        val default = when (val d = f["default"]) {
            is JsonPrimitive -> d.content.takeUnless { d is kotlinx.serialization.json.JsonNull }.orEmpty()
            is JsonArray -> d.mapNotNull { (it as? JsonPrimitive)?.content }.joinToString(",")
            else -> ""
        }
        val check = f.text("type") == "check"
        return FormField(
            name = name,
            label = f.text("label").orEmpty().ifEmpty { name },
            type = f.text("type") ?: "text",
            help = f.text("help").orEmpty().ifEmpty { if (check) "" else f.text("info").orEmpty() },
            info = if (check) f.text("info").orEmpty() else "",
            required = f.flag("required"),
            default = default,
            choices = choices,
            placeholder = f.text("placeholder").orEmpty(),
            suggestions = f.texts("suggestions"),
            advanced = f.flag("advanced"),
            keys = HosterKey.of(f.objects("keys")),
        )
    }

    /** Add it: [fields] as the form's names have them (apps as a list); a password goes only in this body. */
    fun add(api: ControlApi, kind: String, way: String, fields: Map<String, String>, apps: Map<String, List<String>> = emptyMap(), checks: Map<String, Boolean> = emptyMap()): AddedMachine {
        val body = JsonObject(
            mapOf("kind" to JsonPrimitive(kind), "way" to JsonPrimitive(way)) +
                fields.mapValues { JsonPrimitive(it.value) } +
                apps.mapValues { (_, v) -> JsonArray(v.map { JsonPrimitive(it) }) } +
                // a check is true or false, as the page's form takes it
                checks.mapValues { JsonPrimitive(it.value) },
        )
        return added(api.call("POST", "/api/machines/add", body))
    }

    /**
     * Send a way's form where the page sends it: a starter stick taken in, a machine that runs
     * already adopted (its password once, only to its job), a router, or added.
     */
    fun submit(api: ControlApi, kind: String, way: AddWay, fields: Map<String, String>, apps: Map<String, List<String>> = emptyMap(), checks: Map<String, Boolean> = emptyMap()): AddedMachine = when (way.form) {
        "stick" -> added(
            api.call(
                "POST", "/api/machines/take-in",
                JsonObject(fields.mapValues { JsonPrimitive(it.value) } + apps.mapValues { (_, v) -> JsonArray(v.map { JsonPrimitive(it) }) } + checks.mapValues { JsonPrimitive(it.value) }),
            ),
        )
        "debian" -> added(
            api.call(
                "POST", "/api/machines/adopt",
                JsonObject(
                    (fields + mapOf("kind" to (if (kind == "board") "board" else "home"))).mapValues { JsonPrimitive(it.value) } +
                        apps.mapValues { (_, v) -> JsonArray(v.map { JsonPrimitive(it) }) } + checks.mapValues { JsonPrimitive(it.value) },
                ),
            ),
        )
        "router" -> added(api.call("POST", "/api/routers", JsonObject(fields.mapValues { JsonPrimitive(it.value) } + checks.mapValues { JsonPrimitive(it.value) })))
        else -> add(api, kind, way.way, fields, apps, checks)
    }

    private fun added(answer: Answer): AddedMachine {
        if (answer.status == 400) {
            throw FormRefused(answer.text("error").orEmpty(), (answer.json["wrong"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() }.orEmpty())
        }
        if (answer.status == 409) throw KiwiException(Problem.Refused, said = answer.text("error"))
        val j = answered(answer)
        return AddedMachine(
            kind = j.text("kind").orEmpty(),
            name = j.text("name") ?: j.text("machine").orEmpty(),
            job = j.text("job")?.takeIf { it.isNotEmpty() },
            next = (j["next"] as? JsonObject)?.let { Steps.card(it) },
            joinCode = j.text("join_code").orEmpty(),
        )
    }

    /** Sign in at a hoster for a running network: where to sign in, the code to type there. */
    fun hosterLogin(api: ControlApi, provider: String, keys: Map<String, String> = emptyMap()): HosterSignIn {
        if (!isControllerName(provider)) throw KiwiException(Problem.BadName)
        return signIn(answered(api.call("POST", "/api/hosters/$provider/login", JsonObject(HosterKey.body(keys)), once = true)))
    }

    /** How that sign-in goes. The answer does not say its [handle] again: it stays the one asked with, for the next look and for the machine. */
    fun hosterState(api: ControlApi, provider: String, handle: String): HosterSignIn {
        if (!isControllerName(provider) || !Regex("[A-Za-z0-9_-]{1,80}").matches(handle)) throw KiwiException(Problem.BadAnswer)
        return signIn(answered(api.call("GET", "/api/hosters/$provider/login/$handle"))).copy(handle = handle)
    }

    private fun signIn(j: JsonObject) = HosterSignIn(
        handle = j.text("handle").orEmpty(),
        state = j.text("state").orEmpty(),
        url = j.text("url").orEmpty(),
        userCode = j.text("user_code").orEmpty(),
        error = j.text("error").orEmpty(),
        servers = j.objects("servers").map { HosterServer(it.text("id").orEmpty(), it.text("name").orEmpty(), it.text("address").orEmpty()) },
    )

    /** Where a machine's or a desktop's install media is. */
    fun mediaPath(name: String, desktop: Boolean): String {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        return if (desktop) "/api/desktops/$name/media" else "/api/machines/$name/media"
    }

    fun media(api: ControlApi, name: String, desktop: Boolean = false): MediaInfo {
        val answer = api.call("GET", mediaPath(name, desktop) + "?info=1")
        if (answer.status == 404 && answer.text("error") == null) throw KiwiException(Problem.OldControlNode)
        val j = answered(answer)
        return MediaInfo(
            state = j.text("state").orEmpty().ifEmpty { "none" },
            size = (j["size"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong(),
            kind = j.text("kind").orEmpty(),
            file = j.text("file").orEmpty().substringAfterLast('/'),
            sha256 = j.text("sha256").orEmpty().lowercase(),
        )
    }

    /** Make the install media, or drop it (it takes room on the control node). Returns the job, if one runs. */
    fun mediaDo(api: ControlApi, name: String, make: Boolean, desktop: Boolean = false): String? {
        val j = answered(api.call("POST", mediaPath(name, desktop), JsonObject(mapOf("what" to JsonPrimitive(if (make) "make" else "drop")))))
        return j.text("job")?.takeIf { it.isNotEmpty() }
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        409 -> throw KiwiException(Problem.MediaBuilding, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
