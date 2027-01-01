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
    /** What each hoster is signed in with, by its name; none where it has a page for that. */
    val keys: Map<String, List<HosterKey>> = emptyMap(),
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
    /** Which of this phone's two keys the network took, where both were offered ([PhoneKeys]). */
    val key: AgeKey? = null,
) {
    internal fun with(key: AgeKey) = Made(recoveryKey, token, domain, controlUrl, ca, error, restored, controller, key)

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
     * The setup code as the machine's screen shows it, however it was typed: groups of four with a hyphen, in small letters. Two
     * groups, or three (kiwi-server 2.459.0 and newer, which takes it in any form; one before takes only this one).
     */
    fun codeAsShown(typed: String): String {
        val bare = typed.lowercase().filterNot { it.isWhitespace() || it in ".-" }
        return if (bare.length == 8 || bare.length == 12) bare.chunked(4).joinToString("-") else typed.trim().lowercase()
    }

    /**
     * Whether [code] is the setup code on the machine's screen, asked before the questions (`POST /api/setup/code`):
     * true, or [SetupRefused] with why. Null where the machine has no such question (an older starter): the code is
     * then checked with the answers, as the network is made.
     */
    fun codeOk(api: ControlApi, code: String): Boolean? {
        val answer = api.call("POST", "/api/setup/code", JsonObject(mapOf("code" to JsonPrimitive(codeAsShown(code)))))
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
        keys = (q["keys"] as? JsonObject).orEmpty().mapValues { (_, v) -> HosterKey.of((v as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }) },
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
                "code" to JsonPrimitive(codeAsShown(code)),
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
     * Refused ([RestoreRefused]): nothing was brought back. [other]: this phone's key of the other kind, of which a
     * newer kiwi-server takes the one that fits ([Made.key]); an older one refuses [key] with `controller-key`.
     */
    fun restore(api: ControlApi, code: String, backup: NetworkBackup, opens: String, password: String, name: String, key: AgeKey, unsigned: Boolean = false, other: AgeKey? = null): Made {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val answer = api.upload(
            "/api/setup/restore",
            listOf(
                "code" to codeAsShown(code),
                "recovery" to if (backup.older) opens.trim() else Recovery.tidy(opens),
                "password" to password,
                "again" to password,
                "unsigned" to if (unsigned) "1" else "",
                "controller_name" to name,
                "controller_key" to key.public,
            ) + listOfNotNull(other?.let { "controller_key_pq" to it.public }),
            "copy", backup.name, backup.bytes,
        )
        return broughtBack(answer).with(if (other != null && answer.text("controller_key") == other.public) other else key)
    }

    /** What a restore answered: the network back, or [RestoreRefused] with why not. */
    private fun broughtBack(answer: Answer): Made {
        if (answer.status in setOf(400, 408, 413, 415, 429)) {
            // (an older starter tells five wrong setup codes as at the first run: by what is wrong, not by a reason)
            val reason = answer.text("reason") ?: if ((answer.json["wrong"] as? JsonObject)?.containsKey("code") == true) "code" else ""
            throw RestoreRefused(answer.text("error").orEmpty(), reason, answer.json.texts("fingerprints"))
        }
        val j = answered(answer)
        return madeOf(j, (j["recovery_key"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty(), restored = true)
    }

    /**
     * The network back from where its backup is ([from]: another machine of it, or its offsite storage), which this first
     * machine fetches itself; no file of it is on the phone. Else as [restore]. One request, open to the end: over SFTP
     * more than ten minutes. An SFTP server whose host key nobody confirmed yet is refused with `offsite-confirm` and its
     * [RestoreRefused.fingerprints]; until then nothing secret is sent along. No answer ([Problem.NoAnswer]) says nothing
     * of how it ended: the machine goes on, and [cameBack] asks. Both of this phone's [keys] are offered, as only the backup
     * knows the kind the network's are of, and a second fetch would take as long again: [Made.key] is the one taken. A
     * backup without a signature is not opened this way (`unsigned-copy`): with its file in hand [restore] can.
     */
    fun restoreFrom(api: ControlApi, code: String, from: BackupAt, recovery: String, name: String, keys: PhoneKeys): Made {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val me = arrayOf("controller_name" to name, "controller_key" to keys.classic.public, "controller_key_pq" to keys.combined.public)
        val answer = when (from) {
            is BackupAt.Machine -> api.call(
                "POST", "/api/setup/fetch",
                jsonOf("code" to codeAsShown(code), "machine" to from.address.trim(), "recovery" to Recovery.tidy(recovery), *listOfNotNull(from.password.ifEmpty { null }?.let { "password" to it }).toTypedArray(), *me),
                readSeconds = FETCH_SECONDS,
            )
            is BackupAt.Offsite -> api.call(
                "POST", "/api/setup/offsite",
                if (from.unconfirmed) {
                    jsonOf("code" to codeAsShown(code), "url" to from.url.trim())
                } else {
                    jsonOf(
                        "code" to codeAsShown(code), "url" to from.url.trim(), "user" to from.user.trim(), "offsite_password" to from.password,
                        "recovery" to Recovery.tidy(recovery), "password" to from.newPassword, "again" to from.newPassword,
                        "fingerprint" to from.fingerprint.trim(), *me,
                    )
                },
                readSeconds = FETCH_SECONDS,
            )
        }
        return broughtBack(answer).with(if (answer.text("controller_key") == keys.combined.public) keys.combined else keys.classic)
    }

    /**
     * How a restore ended whose answer never came: null while the machine still has no network (it goes on, or it failed:
     * the machine cannot tell the two apart), else the network, this phone logged in under [name] with the one of its [keys] that is of the network's kind.
     * A network that does not know this phone is not the one asked for: the login's own problem.
     */
    fun cameBack(api: ControlApi, starter: Starter, name: String, keys: PhoneKeys): Made? {
        val answer = api.call("GET", "/api/setup")
        if (answer.status == 200) return null
        if (answer.status != 409) answered(answer)
        val said = answered(api.call("GET", "/api/ca"))
        val ca = said.text("ca")?.takeIf { it.isNotEmpty() } ?: throw KiwiException(Problem.BadAnswer)
        val key = if (said.flag("pq")) keys.combined else keys.classic
        val pin = starter.pin?.let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val login = Controller.login(Membership(starter.url, name, "", ca, pin), key)
        return Made("", login.token, null, login.page, ca, "", restored = true, controller = name, key = key)
    }

    /** The longest a machine takes to fetch a backup and bring the network back (SFTP asks for its files one after the other). */
    private const val FETCH_SECONDS = 900L

    /** Sign in at the hoster for the master: where to sign in and the code to type there. */
    fun hoster(api: ControlApi, code: String, hoster: String, keys: Map<String, String> = emptyMap()): HosterSignIn =
        signIn(answered(api.call("POST", "/api/setup/hoster", JsonObject(mapOf("code" to JsonPrimitive(codeAsShown(code)), "hoster" to JsonPrimitive(hoster)) + HosterKey.body(keys)), once = true)))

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
class RestoreRefused(
    said: String,
    val reason: String,
    /** `offsite-confirm`: the SFTP server's host keys as it shows them now (`SHA256:… (ED25519)`), to compare with its provider's. */
    val fingerprints: List<String> = emptyList(),
) : TurnedDown(said)

/** A new key of each kind for this phone, while nobody can say yet which kind the network's are. Both are kept until one is taken. */
class PhoneKeys(val classic: AgeKey = AgeKey.new(), val combined: AgeKey = AgeKey.new(true)) {
    override fun toString(): String = "PhoneKeys"
}

/** Where a lost network's backup is, when no file of it is on this phone. */
sealed interface BackupAt {
    /** Another machine of the network at [address] (`203.0.113.40`, `203.0.113.40:2222`); [password]: the network's as it was last, which stays; empty where its admins log in with accounts. */
    class Machine(val address: String, val password: String) : BackupAt

    /** The offsite storage (`https://…` for WebDAV, `sftp://host:port/path`) with its login; the network gets [newPassword]. */
    class Offsite(val url: String, val user: String, val password: String, val newPassword: String, val fingerprint: String = "") : BackupAt {
        /** An SFTP server whose host key a person has yet to compare. */
        val unconfirmed: Boolean get() = url.trim().startsWith("sftp:", ignoreCase = true) && fingerprint.isBlank()
    }
}

/** The answers were refused: what is wrong with each, by question id (`code` for the setup code). */
class SetupRefused(said: String, val wrong: Map<String, String>) : TurnedDown(said)
