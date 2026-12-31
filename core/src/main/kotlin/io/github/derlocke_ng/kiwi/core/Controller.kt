package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonPrimitive
import java.util.Base64

/**
 * The fleet as a joining phone first sees it: where it is, its CA, the store's id and whether
 * its keys are combined ([combined]: post-quantum, kiwi-server 2.338.0; a key of the other kind is refused).
 */
data class Fleet(val url: String, val caPem: String, val store: String, val combined: Boolean = false)

/**
 * This phone as a controller of a network. Nothing here is secret. Right after a first run
 * from the phone, until the first machine's page moves onto the VPN, [url] is that machine's
 * address and [pin] the SHA-256 of its own certificate (base64url); then the control node's.
 */
data class Membership(
    val url: String,
    val name: String,
    val store: String,
    val caPem: String,
    val pin: String? = null,
    /**
     * Where the control page moves when the first machine is set up (its `moves_to`), while [pin] holds; after that the
     * page's new address, said at a login and not answering yet ([PageAddress]).
     */
    val next: String? = null,
) {
    val pinBytes: ByteArray? get() = pin?.let { runCatching { java.util.Base64.getUrlDecoder().decode(it) }.getOrNull() }
}

/** A join sent: the [membership], whether it [waits] for a yes, and this phone's key's [fingerprint] to compare. */
data class Joined(val membership: Membership, val waits: Boolean, val fingerprint: String)

/** What a person called the network, and the control node's full name to stand under it. */
data class NetworkName(val name: String, val node: String)

/** `GET /api/control/where`: the control node's own [lan] addresses; the network's [name], null while it has none. */
data class ControlWhere(val lan: List<String>, val name: NetworkName?)

object Controller {
    /**
     * The first half of joining: fetch the fleet's CA and check it against the invite. Nothing
     * of this phone is sent. The connection is not trusted yet; the invite's code decides.
     */
    fun fleetOf(invite: Invite, lookup: Lookup = Lookup()): Fleet {
        // nothing is asked with an invite whose mark could be forged
        if (invite.tooOld) throw KiwiException(Problem.OldInvite)
        val answer = ControlApi(invite.url, caPem = null, lookup = lookup).call("GET", "/api/ca")
        val ca = answer.text("ca")
        val store = answer.text("store")
        if (answer.status != 200 || ca.isNullOrEmpty() || store.isNullOrEmpty()) {
            throw KiwiException(Problem.NotAControlNode)
        }
        if (!invite.isFrom(ca)) throw KiwiException(Problem.WrongFleet)
        return Fleet(invite.url, ca, store, (answer.json["pq"] as? JsonPrimitive)?.content == "true")
    }

    /**
     * The second half: send the public key with the invite's code, over a connection checked
     * against the fleet's CA. Returns the membership, with the name the control node gave
     * (a taken name gets a number).
     */
    fun join(invite: Invite, fleet: Fleet, name: String, key: AgeKey, lookup: Lookup = Lookup()): Membership = ask(invite, fleet, name, key, lookup).membership

    /**
     * Join, and say whether the new controller [Joined.waits] for a yes from a device that is in (kiwi-server 953):
     * then it reads nothing until it is allowed ([hold]). A control node that names another key than this one is not
     * taken at its word.
     */
    fun ask(invite: Invite, fleet: Fleet, name: String, key: AgeKey, lookup: Lookup = Lookup()): Joined {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val answer = ControlApi(fleet.url, fleet.caPem, lookup = lookup)
            // "kiwi-app": Controllers on the page says what each controller is (kiwi-server 576); older ones ignore it
            // never sent twice by the client: a second one would be refused, the code used by the first
            .call("POST", "/api/join", jsonOf("code" to invite.code, "name" to name, "key" to key.public, "client" to "kiwi-app"), once = true)
        val got = answer.text("name")
        // a key of the other kind than the store's is said in words ("refused" alone says nothing)
        if (answer.status != 200 || got.isNullOrEmpty()) {
            throw KiwiException(Problem.InviteRefused, said = answer.text("error")?.takeIf { it != "refused" })
        }
        val me = Membership(fleet.url, got, fleet.store, fleet.caPem)
        val mine = Fingerprint.of(key.public)
        if (answer.json.flag("waits")) {
            if (answer.text("fingerprint") != mine) throw KiwiException(Problem.OtherKey)
            return Joined(me, true, mine)
        }
        return Joined(me, false, mine)
    }

    /**
     * Where the join of [membership] stands, asked as a login is ([challenge]'s question): [ours] is this phone's
     * fingerprint, so a request of the same name with another key is [Hold.Other]. Busy (429): it waits still.
     */
    fun hold(membership: Membership, ours: String, lookup: Lookup = Lookup()): Hold {
        val answer = try {
            ControlApi(membership.url, membership.caPem, lookup = lookup, pin = membership.pinBytes)
                // asked again in seconds anyway: one question whose connection broke is not waited for a minute
                .call("POST", "/api/controller/hello", jsonOf("name" to membership.name), readSeconds = 10)
        } catch (e: KiwiException) {
            // only its closed store says whose the join is: it waits still
            if (e.problem == Problem.StoreClosed) return Hold.Waits
            throw e
        }
        val said = answer.text("error")
        return when {
            answer.status == 200 -> Hold.Allowed
            answer.status == 403 && said == "waits" -> if (answer.text("fingerprint") == ours) Hold.Waits else Hold.Other
            answer.status == 403 && said == "refused" -> Hold.Refused
            answer.status == 404 && said == "unknown" -> Hold.Gone
            answer.status == 429 -> Hold.Waits
            else -> throw if (said == null) KiwiException(Problem.BadAnswer) else KiwiException(Problem.Refused, said = said)
        }
    }

    /**
     * Where the control node is also reached (kiwi-server 711): its static LAN addresses, for when the VPN's path
     * fails at home; empty where it has none (DHCP), null where the control node does not say (older). With it the
     * network's name, where a person gave it one (kiwi-server 2.454).
     */
    fun where(api: ControlApi): ControlWhere? {
        val answer = api.call("GET", "/api/control/where")
        return when (answer.status) {
            200 -> answer.json.let { j ->
                fun line(key: String, most: Int) = j.text(key).orEmpty().filterNot { it.isISOControl() || it in "\u2028\u2029" }.trim().take(most)
                val name = line("network", 40)
                ControlWhere(j.texts("lan"), if (name.isEmpty()) null else NetworkName(name, line("node", 253)))
            }
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> null
        }
    }

    /**
     * The control node's answer to hello for [name], its challenge in it. Too many logins at once (429, kiwi-server 2.410): asked again after the
     * time it says. Only its own 404 `unknown` means that it does not know this phone; anything else says nothing of it.
     */
    private fun challenge(api: ControlApi, name: String): Answer {
        var tries = 0
        while (true) {
            val answer = api.call("POST", "/api/controller/hello", kotlinx.serialization.json.JsonObject(jsonOf("name" to name) + CAN))
            val said = answer.text("error")
            when {
                answer.status == 200 -> return answer
                answer.status == 404 && said == "unknown" -> throw KiwiException(Problem.UnknownController)
                // joined, and no device that is in has said yes yet (kiwi-server 953): its fingerprint said with it
                answer.status == 403 && said == "waits" -> throw KiwiException(Problem.JoinWaits, said = answer.text("fingerprint")?.takeIf { Fingerprint.looks(it) })
                // a device that is in refused the join, or nobody answered it (kiwi-server's join_state)
                answer.status == 403 && said == "refused" -> throw KiwiException(Problem.JoinRefused)
                answer.status != 429 -> throw if (said == null) KiwiException(Problem.BadAnswer) else KiwiException(Problem.Refused, said = said)
                ++tries > BUSY_TRIES -> throw KiwiException(Problem.Refused, said = said)
            }
            Thread.sleep((answer.retryAfter ?: 2L).coerceIn(1L, 10L) * 1000)
        }
    }

    private const val BUSY_TRIES = 3

    /** What this Kiwi can do for a control node whose store is closed ([StoreTap]): counted as a way back in, so said only where it is true. */
    private val CAN = mapOf("can" to kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("store-open"))))

    /** Log in: open the control node's challenge with this phone's key. The token in it is the pass. */
    fun login(membership: Membership, key: AgeKey, lookup: Lookup = Lookup(), at: String? = null): ControlApi {
        val api = ControlApi(membership.url, membership.caPem, lookup = lookup, pin = membership.pinBytes)
        if (at != null) api.at(at)
        val hello = challenge(api, membership.name)
        val challenge = hello.text("challenge") ?: throw KiwiException(Problem.BadAnswer)
        // the page's address by the network's settings (kiwi-server 2.433): a new one is followed ([PageAddress])
        api.page = hello.text("page")
        val blob = try {
            Base64.getDecoder().decode(challenge)
        } catch (e: IllegalArgumentException) {
            throw KiwiException(Problem.BadAnswer, e)
        }
        // (anything that does not look like one is no answer to a login)
        api.token = key.open(blob).decodeToString().trim().takeIf(TOKEN::matches) ?: throw KiwiException(Problem.BadAnswer)
        // a token that ends while the key is open: a new one the same way, where the control node is now
        api.renew = { login(membership, key, lookup, api.base).also { api.at(it.base); api.page = it.page }.token }
        return api
    }

    /** A token as kiwi-server writes one: base64 for addresses, no other sign. */
    private val TOKEN = Regex("[A-Za-z0-9_-]{8,2048}")
}
