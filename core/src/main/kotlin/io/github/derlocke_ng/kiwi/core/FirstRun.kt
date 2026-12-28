package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Base64

/**
 * A first machine waiting for its first run (kiwi-server's starter): where its page is, and the
 * SHA-256 of its own certificate when its screen's QR code gave it (`https://ADDR/#fp=<base64url>`).
 */
class Starter(val url: String, val pin: ByteArray?) {
    override fun toString(): String = "Starter($url${if (pin != null) ", pinned" else ""})"

    /** As its QR code says it ([parse] reads it back): kept while Android may end Kiwi during the first run. */
    fun code(): String = url + (pin?.let { "#fp=" + Base64.getUrlEncoder().withoutPadding().encodeToString(it) } ?: "")

    companion object {
        /** The QR code on its screen, or an address typed (kiwi.local, 192.168.1.30). */
        fun parse(text: String): Starter {
            val t = text.trim()
            val url = t.substringBefore('#').let { if (it.contains("://")) it else "https://$it" }.trimEnd('/')
            if (!url.startsWith("https://") || url.length <= 8 || url.any { it.isWhitespace() }) throw KiwiException(Problem.NotAStarter)
            val fp = t.substringAfter('#', "").split('&').firstOrNull { it.startsWith("fp=") }?.removePrefix("fp=")
            val pin = fp?.let {
                try {
                    Base64.getUrlDecoder().decode(it)
                } catch (e: IllegalArgumentException) {
                    throw KiwiException(Problem.NotAStarter, e)
                }
            }
            if (pin != null && pin.size != 32) throw KiwiException(Problem.NotAStarter)
            return Starter(url, pin)
        }
    }
}

/** One question of the first run, as kiwi-server's setup.questions has it. */
data class Question(
    val id: String,
    val label: String,
    val help: String,
    /** text (none given), choice, lookup, machines, apps */
    val type: String,
    val default: JsonElement,
    val options: List<Choice>,
    val advanced: Boolean,
    val required: Boolean,
    val secret: Boolean,
    /** When it is asked: `x == 'y'` or `x in a,b,c`; empty: always. */
    val whenText: String,
    /** A machines list: the fields of each machine. */
    val fields: List<Question> = emptyList(),
    /** An apps list: the question whose preset says where its ticks start. */
    val preset: String = "",
    /** A lookup (a server at a hoster): the question that names the hoster. */
    val lookup: String = "master_where",
) {
    /** Whether it is asked with these [answers] (what is not answered counts as its default). */
    fun asked(answers: Map<String, String>): Boolean = When.holds(whenText, answers)

    /** Its default as text; empty where it has none (a JSON null is a primitive too, its content the word "null"). */
    val defaultText: String get() = (default as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty()

    override fun toString(): String = "Question($id)"
}


/** One step of the first run: its title, what it says first, its questions. */
data class SetupStep(val id: String, val title: String, val intro: String, val notes: List<String>, val questions: List<Question>)

/** What a first machine asks: its steps, whether its setup code is open, and what it found of itself. */
data class SetupForm(
    val steps: List<SetupStep>,
    val locked: Long?,
    val starter: Boolean,
    val thisMachine: String?,
    val apps: AppCatalogue = AppCatalogue(),
    /** The defaults taken from this phone ([knowing]), to say which. */
    val fromPhone: List<String> = emptyList(),
)

/**
 * What the first run made, or a restore brought back: the recovery key (shown once; empty where a restored network keeps
 * its own), a token for this phone, the network; or what went wrong after. [controller]: the name this phone has there,
 * where the machine says it.
 */
class Made(
    val recoveryKey: String,
    val token: String?,
    val domain: String?,
    val controlUrl: String?,
    val ca: String?,
    val error: String,
    val restored: Boolean = false,
    val controller: String? = null,
) {
    override fun toString(): String = "Made($domain)"
}

/** The conditions of kiwi-server's questions: `x == 'y'`, `x != 'y'`, `x in a,b,c`. */
object When {
    fun holds(text: String, answers: Map<String, String>): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return true
        Regex("""^(\w+)\s*(==|!=)\s*'([^']*)'$""").find(t)?.let { m ->
            val (key, op, value) = m.destructured
            return (answers[key].orEmpty() == value) == (op == "==")
        }
        Regex("""^(\w+)\s+(not in|in)\s+(.+)$""").find(t)?.let { m ->
            val (key, op, list) = m.destructured
            val inside = answers[key].orEmpty() in list.split(',').map { it.trim() }
            return inside == (op == "in")
        }
        // a condition not understood: asked, so nothing that may be needed is left out
        return true
    }
}

/**
 * The first run of a network from the phone (kiwi-server's `/api/setup`): the questions, and the
 * network made with this phone as its first controller. Nothing needs a login: only the first
 * machine's setup code, from its screen, opens it.
 */
object FirstRun {
    // apps=1: Kiwi draws the app picker (an older Kiwi would show it as a text field)
    fun read(api: ControlApi): SetupForm = formOf(answered(api.call("GET", "/api/setup?apps=1")))

    /** The questions as `GET /api/setup` gives them. */
    fun formOf(j: JsonObject): SetupForm {
        val state = j["code_state"]
        val locked = (state as? JsonObject)?.let { (it["locked_until"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() }
        return SetupForm(
            steps = j.objects("steps").map { s ->
                SetupStep(s.text("id").orEmpty(), s.text("step").orEmpty(), s.text("intro").orEmpty(), s.texts("notes"), s.objects("questions").map(::question))
            },
            locked = locked,
            starter = j.flag("starter"),
            // the machine it runs on, as "papaya · 192.168.1.30"
            thisMachine = (j["this_machine"] as? JsonObject)?.let { m -> listOfNotNull(m.text("name"), m.text("address")).filter { it.isNotEmpty() }.joinToString(" · ") },
            apps = AppCatalogue.of(j),
        )
    }

    /**
     * Whether [code] is the setup code on the machine's screen, asked before the questions (`POST /api/setup/code`):
     * true, or [SetupRefused] with why. Null where the machine has no such question (an older starter): the code is
     * then checked with the answers, as the network is made.
     */
    fun codeOk(api: ControlApi, code: String): Boolean? {
        val answer = api.call("POST", "/api/setup/code", JsonObject(mapOf("code" to JsonPrimitive(code.trim()))))
        if (answer.status == 400) {
            val said = answer.text("error").orEmpty()
            val why = ((answer.json["wrong"] as? JsonObject)?.get("code") as? JsonPrimitive)?.content ?: said
            throw SetupRefused(said, mapOf("code" to why))
        }
        if (answer.status in setOf(404, 405)) return null
        answered(answer)
        return true
    }

    private fun question(q: JsonObject): Question = Question(
        id = q.text("id").orEmpty(),
        label = q.text("label").orEmpty(),
        help = q.text("help").orEmpty(),
        type = q.text("type") ?: "text",
        default = q["default"] ?: JsonNull,
        options = q.objects("options").map { Choice(it.text("value").orEmpty(), it.text("label").orEmpty(), (it.text("help") ?: it.text("sub")).orEmpty()) },
        advanced = q.flag("advanced"),
        required = q.flag("required"),
        secret = q.flag("secret"),
        whenText = q.text("when").orEmpty(),
        fields = q.objects("fields").map(::question),
        preset = q.text("preset").orEmpty(),
        lookup = q.text("lookup")?.takeIf { it.isNotEmpty() } ?: "master_where",
    )

    /**
     * Make the network: [answers] as the questions' ids have them (a machines list as JSON),
     * [password] for the control page, this phone as the first controller under [name] with [key]
     * (of the kind the answers chose for the secret store). The recovery key comes back once.
     */
    fun make(api: ControlApi, code: String, answers: Map<String, String>, password: String, name: String, key: AgeKey, hoster: String? = null, apps: Map<String, List<String>> = emptyMap()): Made {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val body = JsonObject(
            mapOf(
                "code" to JsonPrimitive(code.trim()),
                // an apps list goes as a list, and only where its ticks are the owner's own
                "answers" to JsonObject(answers.mapValues { JsonPrimitive(it.value) } + apps.mapValues { (_, v) -> JsonArray(v.map { JsonPrimitive(it) }) }),
                "password" to JsonPrimitive(password),
                "controller" to JsonObject(mapOf("name" to JsonPrimitive(name), "key" to JsonPrimitive(key.public))),
            ) + (hoster?.takeIf { it.isNotEmpty() }?.let { mapOf("hoster" to JsonPrimitive(it)) } ?: emptyMap()),
        )
        // making the network takes a while (its keys, its CA, a server picked at a hoster)
        val answer = api.call("POST", "/api/setup", body, readSeconds = 300)
        if (answer.status == 400) throw SetupRefused(answer.text("error").orEmpty(), (answer.json["wrong"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() }.orEmpty())
        val j = answered(answer)
        val recovery = j.text("recovery_key")?.takeIf { it.isNotEmpty() } ?: throw KiwiException(Problem.BadAnswer)
        return madeOf(j, recovery)
    }

    private fun madeOf(j: JsonObject, recovery: String, restored: Boolean = false): Made {
        val network = j["network"] as? JsonObject
        return Made(
            recoveryKey = recovery,
            token = j.text("token")?.takeIf { it.isNotEmpty() },
            domain = network?.text("domain"),
            controlUrl = network?.text("control_url"),
            ca = network?.text("ca"),
            error = j.text("error").orEmpty(),
            restored = restored,
            controller = j.text("controller")?.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * The network back from its [backup] on this first machine (`POST /api/setup/restore`), opened with [opens]: the
     * recovery key, or an older one's backup passphrase. This phone becomes a controller of it under [name] with [key],
     * which has to be of the kind the network's keys are. [unsigned]: opened without a signature, once the owner said so.
     * Refused ([RestoreRefused]): nothing was brought back.
     */
    fun restore(api: ControlApi, code: String, backup: NetworkBackup, opens: String, password: String, name: String, key: AgeKey, unsigned: Boolean = false): Made {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val answer = api.upload(
            "/api/setup/restore",
            listOf(
                "code" to code.trim(),
                "recovery" to if (backup.older) opens.trim() else Recovery.tidy(opens),
                "password" to password,
                "again" to password,
                "unsigned" to if (unsigned) "1" else "",
                "controller_name" to name,
                "controller_key" to key.public,
            ),
            "copy", backup.name, backup.bytes,
        )
        if (answer.status in setOf(400, 408, 413, 429)) {
            // (five wrong setup codes are told as at the first run: by what is wrong, not by a reason)
            val reason = answer.text("reason") ?: if ((answer.json["wrong"] as? JsonObject)?.containsKey("code") == true) "code" else ""
            throw RestoreRefused(answer.text("error").orEmpty(), reason)
        }
        val j = answered(answer)
        return madeOf(j, (j["recovery_key"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty(), restored = true)
    }

    /** Sign in at the hoster for the master: where to sign in and the code to type there. */
    fun hoster(api: ControlApi, code: String, hoster: String): HosterSignIn = signIn(answered(api.call("POST", "/api/setup/hoster", JsonObject(mapOf("code" to JsonPrimitive(code.trim()), "hoster" to JsonPrimitive(hoster))))))

    /** How the sign-in at the hoster stands, with the account's servers once listed. */
    /** How that sign-in goes; [handle] stays the one asked with, as the answer does not say it again. */
    fun hosterState(api: ControlApi, handle: String): HosterSignIn {
        if (!Regex("[A-Za-z0-9_-]{1,80}").matches(handle)) throw KiwiException(Problem.BadAnswer)
        return signIn(answered(api.call("GET", "/api/setup/hoster/$handle"))).copy(handle = handle)
    }

    private fun signIn(j: JsonObject) = HosterSignIn(
        handle = j.text("handle").orEmpty(),
        state = j.text("state").orEmpty(),
        url = j.text("url").orEmpty(),
        userCode = j.text("user_code").orEmpty(),
        error = j.text("error").orEmpty(),
        servers = j.objects("servers").map { HosterServer(it.text("id").orEmpty(), it.text("name").orEmpty(), it.text("address").orEmpty()) },
    )

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        // the first run is done, or the machine is being taken into a network
        409 -> throw KiwiException(Problem.SetUpAlready, said = answer.text("error"))
        429 -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}

/** A sign-in at the hoster (netcup), as the first machine follows it. */
data class HosterSignIn(val handle: String, val state: String, val url: String, val userCode: String, val error: String, val servers: List<HosterServer>)

data class HosterServer(val id: String, val name: String, val address: String)

/** A network backup chosen on this phone: its file name and what is in it. */
class NetworkBackup(val name: String, val bytes: ByteArray) {
    /** Of the older kind: its backup passphrase opens it, no recovery key (openssl's own mark at its start). */
    val older: Boolean get() = bytes.size > 8 && bytes.copyOf(8).decodeToString() == "Salted__"

    override fun toString(): String = "NetworkBackup($name, ${bytes.size})"

    companion object {
        /** The most kiwi-server takes: a real one is a few hundred KB. */
        const val MOST = 64 * 1024 * 1024
    }
}

/** The network was not brought back: kiwi-server's own [reason] (`code`, `unsigned-copy`, `controller-name`...), empty for any other. */
class RestoreRefused(said: String, val reason: String) : TurnedDown(said)

/** The answers were refused: what is wrong with each, by question id (`code` for the setup code). */
class SetupRefused(said: String, val wrong: Map<String, String>) : TurnedDown(said)
