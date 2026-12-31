package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One choice of what is added: its kind (phone, pc; desktop, managed, vpn), its name and one line. */
data class AddKind(val kind: String, val title: String, val text: String)

/** A group a new device may go into: what it may reach, in the Access rules' words; [admin]: it opens the admin pages (only such may manage); [unknown]: the control node cannot say that now. */
data class AddGroup(val name: String, val says: String, val admin: Boolean, val default: Boolean, val unknown: Boolean = false)

/**
 * Whose a new device is, as the page's form asks it (kiwi-server 2.453): one of [choices] (value, name) where there are accounts, else a name
 * typed after [pattern], with those named before as [suggestions]. [required]: it has to be chosen.
 */
data class PersonField(
    val label: String, val help: String, val required: Boolean, val default: String, val choices: List<Pair<String, String>>,
    val suggestions: List<String> = emptyList(), private val pattern: String = "",
    /** What a new account is asked: its name, its display name, a controller's role; empty where none can be made from here (kiwi-server 2.454). */
    val account: List<AccountField> = emptyList(),
) {
    /** What is asked beside [value]: nothing, or a new account's fields, those of a [controller] only for one. */
    fun beside(value: String, controller: Boolean): List<AccountField> = if (value == NEW) account.filter { controller || !it.ofController } else emptyList()

    fun fits(value: String): Boolean = when {
        choices.isNotEmpty() -> choices.any { it.first == value } && (value.isNotEmpty() || !required)
        value.isEmpty() -> !required
        else -> pattern.isEmpty() || runCatching { Regex(pattern).matches(value) }.getOrDefault(true)
    }

    companion object {
        /** The choice *New account…*: outside every name. */
        const val NEW = "+"

        /** The one field of [list]; null where nobody is asked, and for a kind of field this Kiwi does not know. */
        internal fun of(list: List<JsonObject>): PersonField? {
            val f = list.firstOrNull { it.text("name") == "person" } ?: return null
            val type = f.text("type")
            val account = AccountField.of(list)
            // (without the fields that go with it a new account could not be asked for)
            val choices = f.objects("choices").mapNotNull { c -> c.text("value")?.let { it to c.text("label").orEmpty().ifEmpty { it } } }.filter { it.first != NEW || account.isNotEmpty() }
            if (type != "text" && (type != "choice" || choices.isEmpty())) return null
            return PersonField(
                f.text("label").orEmpty(), f.text("help").orEmpty(), f.flag("required"), f.text("default").orEmpty(), if (type == "choice") choices else emptyList(),
                f.texts("suggestions"), f.text("pattern").orEmpty(), if (choices.any { it.first == NEW }) account else emptyList(),
            )
        }
    }
}

/** One field of a new account, as the control node asks it: `new_account` (its name), `display`, `role` (one of [choices]). */
data class AccountField(
    val name: String, val label: String, val help: String, val hint: String, val required: Boolean, val choices: List<Pair<String, String>> = emptyList(),
    private val pattern: String = "",
    /** Asked only for a controller (`when`: new_controller). */
    val ofController: Boolean = false,
) {
    fun fits(value: String): Boolean = when {
        value.isBlank() -> !required
        choices.isNotEmpty() -> choices.any { it.first == value }
        else -> pattern.isEmpty() || runCatching { Regex(pattern).matches(value) }.getOrDefault(true)
    }

    companion object {
        const val NAME = "new_account"
        const val DISPLAY = "display"
        const val ROLE = "role"

        /** All it asks, or none: a field this Kiwi cannot draw though it is required would end in a refusal. */
        internal fun of(list: List<JsonObject>): List<AccountField> {
            val asked = list.filter { it.text("when").orEmpty().startsWith("new_") }
            if (asked.none { it.text("name") == NAME } || asked.any { it.flag("required") && it.text("name") !in setOf(NAME, ROLE) }) return emptyList()
            return asked.filter { it.text("name") in setOf(NAME, DISPLAY, ROLE) }.map { f ->
                AccountField(
                    f.text("name").orEmpty(), f.text("label").orEmpty(), f.text("help").orEmpty(), f.text("placeholder").orEmpty(), f.flag("required"),
                    f.objects("choices").mapNotNull { c -> c.text("value")?.let { it to c.text("label").orEmpty().ifEmpty { it } } }, f.text("pattern").orEmpty(),
                    ofController = f.text("when") == "new_controller",
                )
            }
        }
    }
}

/** The account was made, the device was not: [person] is its name, [resetLink] what sets its password, given this once. */
class AccountMade(said: String, val person: String, val resetLink: String) : TurnedDown(said)

/** What Add offers (kiwi-server 563): the kinds, a PC's ways, the groups; [vpn]: the network has a master; [device], [controller]: whose it is. */
data class AddChoices(
    val kinds: List<AddKind>, val pcWays: List<AddKind>, val groups: List<AddGroup>, val defaultGroup: String, val vpn: Boolean,
    val device: PersonField? = null, val controller: PersonField? = null,
) {
    // (without a master there is no VPN and no group: a phone is a controller then or nothing at all, a desktop joins without a place on it)
    /** The ways a PC can come in: without a VPN none with only its config. */
    val ways: List<AddKind> get() = if (vpn) pcWays else pcWays.filter { it.kind != "vpn" }

    /** The same, with [person] among those a device can belong to: an account made a moment ago. */
    fun with(person: String): AddChoices {
        fun PersonField.and() = if (choices.isEmpty() || choices.any { it.first == person }) this else copy(choices = choices.filter { it.first != PersonField.NEW } + (person to person) + choices.filter { it.first == PersonField.NEW })
        return copy(device = device?.and(), controller = controller?.and())
    }

    /** The groups a controller may stand in; one of which it is not known whether it opens the admin pages is offered too: the control node refuses it with its reason. */
    val controllerGroups: List<AddGroup> get() = groups.filter { it.admin || it.unknown }

    /** Whether a new device of [kind] can be a controller: a managed desktop is run by the network and manages nothing; a network without groups refuses none. */
    fun mayManage(kind: String): Boolean = kind != "managed" && (groups.isEmpty() || controllerGroups.isNotEmpty())

    /** Whether it can be nothing else: a phone where there is no VPN to put it on. */
    fun mustManage(kind: String): Boolean = kind == "phone" && !vpn

    /** The group of a controller's own phone: one that opens the control page (`devices` where it does), else none. */
    val ownGroup: String get() = groups.filter { it.admin }.map { it.name }.let { open -> open.firstOrNull { it == "devices" } ?: open.firstOrNull() }.orEmpty()
}

/**
 * What Add gave, shown once: a phone's one code ([link], [until]), a device's VPN config ([config];
 * its QR code needs none when the config has the device's own key), a desktop's enrolment code
 * ([joinCode]), a controller invite for Kiwi Server ([invite]).
 */
class Added(
    val link: String, val until: Long?, val config: String, val joinCode: String, val invite: String, val ownKey: Boolean,
    /** A master that was not told of the new device, in the control node's words (kiwi-server 2.444); "" where all were. */
    val said: String = "",
    /** A new account made with it: its name, and the link that sets its password or a passkey. */
    val person: String = "", val resetLink: String = "",
) {
    override fun toString(): String = "Added(…)"
}

/** An invite that is out: for whom, by whom, until when; [phone]: a phone's code with its one-time VPN. Never its code. */
data class InviteOut(val id: String, val forWhom: String, val by: String, val made: Long?, val expires: Long?, val phone: Boolean)

/** One Add for whatever comes into the network, as the control page has it (`/api/add`, `/api/invites`). */
object Add {
    fun choices(api: ControlApi): AddChoices = choicesOf(answered(api.call("GET", "/api/add")))

    /** The control node's answer to `/api/add` read. */
    fun choicesOf(j: JsonObject): AddChoices {
        fun kinds(key: String) = j.objects(key).mapNotNull { k -> k.text("kind")?.takeIf { it.isNotEmpty() }?.let { AddKind(it, k.text("title").orEmpty(), k.text("text").orEmpty()) } }
        return AddChoices(
            kinds = kinds("kinds"),
            pcWays = kinds("pc_ways"),
            groups = j.objects("groups").mapNotNull { g ->
                g.text("name")?.takeIf { it.isNotEmpty() }?.let { AddGroup(it, g.text("says").orEmpty(), g.flag("admin"), g.flag("default"), g["admin"] is kotlinx.serialization.json.JsonNull) }
            },
            defaultGroup = j.text("default_group").orEmpty(),
            vpn = j.flag("vpn"),
            device = PersonField.of((j["person"] as? JsonObject)?.objects("device").orEmpty()),
            controller = PersonField.of((j["person"] as? JsonObject)?.objects("controller").orEmpty()),
        )
    }

    /** Add it: [kind] phone, desktop, managed or vpn; [manage] for a controller; [everything] through the VPN (the app's default); [person]: whose it is, null where nobody was asked; [vpn]: the network has one; [account]: a new account's fields, sent instead of a person. */
    fun add(api: ControlApi, kind: String, name: String, group: String, manage: Boolean, everything: Boolean = true, person: String? = null, vpn: Boolean = true, account: Map<String, String> = emptyMap()): Added {
        if (kind !in setOf("phone", "desktop", "managed", "vpn")) throw KiwiException(Problem.BadAnswer)
        if (!isDeviceName(name) || name.endsWith("-join")) throw KiwiException(Problem.BadName)
        val body = JsonObject(
            mapOf(
                "kind" to JsonPrimitive(kind),
                "name" to JsonPrimitive(name),
                "group" to JsonPrimitive(group),
                "manage" to JsonPrimitive(manage),
            ) + (
                // a phone's traffic is Kiwi's to choose, a computer's own VPN is asked; a desktop's is the control node's default
                if (kind == "phone" || kind == "vpn") mapOf("traffic" to JsonPrimitive(if (everything) "everything" else "network")) else emptyMap()
            ) + (if (vpn) emptyMap() else mapOf("vpn" to JsonPrimitive(false))) + (
                if (person == PersonField.NEW) account.filterValues { it.isNotBlank() }.mapValues { JsonPrimitive(it.value.trim()) }
                else if (person != null) mapOf("person" to JsonPrimitive(person)) else emptyMap()
            ),
        )
        // (an account takes the control node 10 to 15 s, and its reset link comes this once)
        val answer = api.call("POST", "/api/add", body, readSeconds = if (person == PersonField.NEW) NEW_ACCOUNT_S else null)
        val made = answer.text("person").orEmpty()
        if (answer.status != 200 && made.isNotEmpty() && answer.text("reset_link") != null) throw AccountMade(answer.text("error").orEmpty(), made, linkOf(answer.text("reset_link")))
        // (the account is made first: none made, and it is the account's name that is taken, or not allowed)
        if (answer.status == 409 && person == PersonField.NEW) throw KiwiException(Problem.Refused, said = answer.text("error"))
        if (answer.status == 409) throw KiwiException(Problem.DeviceExists, said = answer.text("error"))
        val j = answered(answer)
        return Added(
            link = j.text("link").orEmpty(),
            until = (j["until"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong(),
            config = j.text("config").orEmpty(),
            joinCode = j.text("join_code").orEmpty(),
            invite = j.text("invite").orEmpty(),
            ownKey = j.text("config")?.isNotEmpty() == true && j.text("qr").isNullOrEmpty(),
            said = j.text("said").orEmpty(),
            person = made, resetLink = linkOf(j.text("reset_link")),
        )
    }

    private const val NEW_ACCOUNT_S = 180L

    /** (an address and nothing else: it is shown, copied and opened) */
    private fun linkOf(text: String?): String = text?.takeIf { it.startsWith("https://") && it.none { c -> c.isWhitespace() } }.orEmpty()

    fun invites(api: ControlApi): List<InviteOut> = answered(api.call("GET", "/api/invites")).objects("invites").mapNotNull { i ->
        val id = i.text("id")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        InviteOut(id, i.text("for").orEmpty(), i.text("by").orEmpty(), i.seconds("made"), i.seconds("expires"), i.flag("phone"))
    }

    /** Withdraw an invite that is out: it no longer works. Returns those still out. */
    fun withdraw(api: ControlApi, id: String): List<InviteOut> {
        if (!Regex("[A-Za-z0-9_-]{1,64}").matches(id)) throw KiwiException(Problem.BadAnswer)
        answered(api.call("DELETE", "/api/invites/$id"))
        return invites(api)
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}

/** A time in seconds since 1970, as a number or a text of one. */
private fun JsonObject.seconds(key: String): Long? = (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong()
