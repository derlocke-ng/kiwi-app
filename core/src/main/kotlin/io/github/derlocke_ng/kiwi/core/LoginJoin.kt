package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A phone joins by its person's login (kiwi-server 665, its design JOIN-BY-LOGIN): no invite and no code. Kiwi makes its key and
 * asks, the person logs in on the network's own page, and that login says whose phone it is. Where it is not enough (no second
 * factor) somebody has to say yes. Only for a network whose CA this phone trusts already: a login typed into a page nobody
 * checked would be worse than any code.
 */
object LoginJoin {
    /**
     * A request that waits. [id]: long and random, known to this phone only: who may say yes is told to nobody without it. [page]:
     * where the person logs in, in Kiwi's own web view.
     */
    class Asked internal constructor(val membership: Membership, val id: String, val fingerprint: String) {
        val page: String get() = membership.url.trimEnd('/') + "/join/" + id

        override fun toString(): String = "Asked(${membership.name})"
    }

    enum class State {
        /** Nobody has logged in yet. */
        Login,

        /** The person logs in on another device, and lets this phone in there ([elsewhere]). */
        Elsewhere,

        /** Logged in, and somebody has to say yes: [Stands.by]. */
        Yes,

        /** The secret store is closed, so no account can log in. It goes on once it is open. */
        Closed,

        /** Refused: [Stands.reason]. */
        Refused,

        /** The fifteen minutes are over. */
        Over,

        /** It is in: it logs in with its key, as every time from here on. */
        In,
    }

    enum class Reason { NoRole, NotAllowed, Blocked }

    /** [by]: the person's own devices that can say yes, by their names; [admin], [recovery]: another admin, the recovery key. [until]: seconds since 1970, 0 where it is not said. */
    data class Stands(
        val state: State, val by: List<String> = emptyList(), val admin: Boolean = false, val recovery: Boolean = false,
        val reason: Reason? = null, val until: Long = 0,
        /** The name it gets: another one than asked where that is taken. Known only after the login. */
        val name: String? = null,
        /** A device of the same person that has the asked name: this very phone from before, as a rule. Never put out without their word. */
        val yours: Yours? = null,
        /** Logged in with a second factor that the control node knows too briefly (kiwi-server 2.457): that is why it waits for a yes. */
        val newFactor: Boolean = false,
    )

    /** [last]: when it last came, in seconds since 1970; 0: never. */
    data class Yours(val name: String, val last: Long)

    /** Ask to join as [name] with [key], whose kind is the store's. [Problem.OldControlNode] where it takes a code only. */
    fun ask(fleet: Fleet, name: String, key: AgeKey, lookup: Lookup = Lookup()): Asked {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val answer = ControlApi(fleet.url, fleet.caPem, lookup = lookup).call(
            "POST", "/api/join",
            JsonObject(jsonOf("name" to name, "key" to key.public, "client" to "kiwi-app") + ("login" to JsonPrimitive(true))), once = true,
        )
        val said = answer.text("error")
        // (one from before looks for a code and says no more than that it has none)
        if (answer.status == 403 && (said == null || said == "refused")) throw KiwiException(Problem.OldControlNode)
        if (answer.status != 200) throw KiwiException(Problem.Refused, said = said)
        val got = answer.text("name")
        val id = answer.text("login")?.let { PAGE.matchEntire(it) }?.groupValues?.get(1)
        if (got.isNullOrEmpty() || id == null) throw KiwiException(Problem.OldControlNode)
        val mine = Fingerprint.of(key.public)
        // another key waits under this name: whoever compares would compare the wrong one
        if (answer.text("fingerprint") != mine) throw KiwiException(Problem.OtherKey)
        return Asked(Membership(fleet.url, got, fleet.store, fleet.caPem), id, mine)
    }

    /** Where it stands. Busy (429): as before, so null. */
    fun look(asked: Asked, lookup: Lookup = Lookup()): Stands? {
        val answer = api(asked, lookup).call("POST", "/api/controller/hello", jsonOf("name" to asked.membership.name, "join" to asked.id), readSeconds = 10)
        val said = answer.text("error")
        val told = answer.json["join"] as? JsonObject
        val name = told?.text("name")?.takeIf { isControllerName(it) }
        val yours = (told?.get("yours") as? JsonObject)?.let { y ->
            y.text("name")?.takeIf { isControllerName(it) }?.let { Yours(it, (y["last"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0) }
        }
        return when {
            answer.status == 200 -> Stands(State.In, name = name, yours = yours)
            answer.status == 429 -> null
            // the request went with a restart of the control node, or its time ran out
            answer.status == 404 && said == "unknown" -> Stands(State.Over)
            answer.status == 403 && (said == "waits" || said == "refused") -> {
                if (answer.text("fingerprint").let { it != null && it != asked.fingerprint }) throw KiwiException(Problem.OtherKey)
                val join = answer.json["join"] as? JsonObject
                val by = (join?.get("by") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                Stands(
                    when (join?.text("state")) {
                        "yes" -> State.Yes
                        "elsewhere" -> State.Elsewhere
                        "closed" -> State.Closed
                        "refused" -> State.Refused
                        "over" -> State.Over
                        else -> if (said == "refused") State.Refused else State.Login
                    },
                    by.filter { it != "admin" && it != "recovery" }, "admin" in by, "recovery" in by,
                    when (join?.text("reason")) {
                        "no-role" -> Reason.NoRole
                        "account-blocked" -> Reason.Blocked
                        "not-allowed" -> Reason.NotAllowed
                        else -> if (said == "refused") Reason.NotAllowed else null
                    },
                    (join?.get("until") as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0, name, yours,
                    newFactor = join?.text("state") == "yes" && join.text("reason") == "new-factor",
                )
            }
            else -> throw if (said == null) KiwiException(Problem.BadAnswer) else KiwiException(Problem.Refused, said = said)
        }
    }

    /** The recovery key is the yes; the login still says who it is. Refused: the control node's own words. */
    fun recovery(asked: Asked, key: String, lookup: Lookup = Lookup()) {
        val answer = api(asked, lookup).call("POST", "/api/join/${asked.id}/recovery", jsonOf("recovery" to Recovery.tidy(key)), readSeconds = 60, once = true)
        if (answer.status !in 200..299) throw KiwiException(Problem.Refused, said = answer.text("error"))
    }

    /**
     * The login does not work in here (a passkey, say): from now on this phone stands under Controllers for whoever is logged in
     * there. Not before: nobody is shown a phone that did not ask for it.
     */
    fun elsewhere(asked: Asked, lookup: Lookup = Lookup()) {
        val answer = api(asked, lookup).call("POST", "/api/join/${asked.id}/elsewhere", JsonObject(emptyMap()), readSeconds = 10)
        if (answer.status !in 200..299) throw KiwiException(Problem.Refused, said = answer.text("error"))
    }

    /** A request of before, by its [id] alone: Kiwi ended in the middle of it, and three of them keep everybody here out for 15 minutes. */
    fun giveUp(network: Fleet, id: String, lookup: Lookup = Lookup()) {
        if (!Regex("[A-Za-z0-9_-]{16,200}").matches(id)) return
        runCatching { ControlApi(network.url, network.caPem, lookup = lookup).call("POST", "/api/join/$id/cancel", JsonObject(emptyMap()), readSeconds = 10, once = true) }
    }

    /**
     * Given up: the request ends at once, so the next one is not one too many. True: the phone had been let in just before, which a
     * cancel does not undo; its [key] opens the network, and thrown away it would leave a device there that is nobody's.
     */
    fun cancel(asked: Asked, key: AgeKey, lookup: Lookup = Lookup()): Boolean {
        runCatching { api(asked, lookup).call("POST", "/api/join/${asked.id}/cancel", JsonObject(emptyMap()), readSeconds = 10, once = true) }
        return runCatching { Controller.login(asked.membership, key, lookup) }.isSuccess
    }

    private fun api(asked: Asked, lookup: Lookup) = ControlApi(asked.membership.url, asked.membership.caPem, lookup = lookup)

    private val PAGE = Regex("/join/([A-Za-z0-9_-]{16,200})")
}
