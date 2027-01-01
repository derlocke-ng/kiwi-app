package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * A machine whose disk waits to be unlocked, and since when (seconds since 1970): one wait. [pc]: a PC or laptop with Kiwi
 * Agent (kiwi-server's `waiting_pcs`), which has its own page; [away]: it is not at home.
 */
data class Wait(val name: String, val since: Long, val pc: Boolean = false, val away: Boolean = false) {
    /** Who waits: a laptop may have a machine's name. */
    val who: String get() = if (pc) "pc:$name" else name

    /** This wait, apart from an earlier or a later one of the same machine. */
    val key: String get() = "$who@$since"
}

/**
 * One look with the watch token: the machines waiting, and for this phone's VPN device the masters whose
 * WireGuard key is being rotated ([next]; null where the control node did not say: older, or no such device).
 */
data class Watched(
    val waiting: List<Wait>,
    val next: List<NextKey>?,
    val down: List<Down> = emptyList(),
    val alerts: List<Alert>? = null,
    val joining: List<JoinWait>? = null,
    /** Back from a restart nobody planned, unlocked without a person (kiwi-server 2.439); null from an older one. */
    val restarted: List<Restart>? = null,
)

/** A machine back from a restart nobody planned, its disk opened by [how] (`tang`, `tpm`; "" not known), [at] when it started. */
data class Restart(val host: String, val at: Long, val how: String) {
    /** This restart, apart from another of the same machine. */
    val key: String get() = "$host@$at"
}

/**
 * The machines waiting for unlock, asked while Kiwi is locked (the owner, 18 Dec 2026). The controller key rests
 * behind Kiwi's lock, so a login gets a watch token (`POST /api/watch`) that reads only `GET /api/watch`: which
 * machines wait, nothing else. It is kept apart from the key, as the VPN's config, and the control node withdraws it
 * with the controller.
 */
object Watch {
    /** A watch token for this controller; null from a control node that has none (older). */
    fun token(api: ControlApi): String? {
        val answer = api.call("POST", "/api/watch", JsonObject(emptyMap()))
        return when (answer.status) {
            200 -> answer.text("token")?.takeIf { it.isNotBlank() } ?: throw KiwiException(Problem.BadAnswer)
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> null
        }
    }

    /**
     * The machines waiting now and, with [device] (this phone's VPN, kiwi-server 2.404), its `vpn_next` as
     * `GET /api/devices/{name}` gives it, so a master's key rotation is followed while Kiwi is closed. Null when
     * the token is no longer taken (withdrawn).
     */
    fun look(api: ControlApi, device: String = ""): Watched? {
        val path = if (device.isNotEmpty() && isDeviceName(device)) "/api/watch?device=$device" else "/api/watch"
        val answer = api.call("GET", path)
        return when (answer.status) {
            200 -> Watched(
                waitingOf(answer.json),
                // left out: not said (older, no such device); null: none announced
                if (device.isEmpty() || "vpn_next" !in answer.json) {
                    null
                } else {
                    Wire.nextOf(
                        (answer.json["vpn_next"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                            .map { Triple(it.text("address"), it.text("old"), it.text("new")) },
                    )
                },
                Down.of(answer.json).orEmpty(),
                Alert.of(answer.json),
                // new controllers that wait for a yes (kiwi-server 953): left out by an older one
                if ("joining" in answer.json) Joins.of(answer.json, "joining") else null,
                if ("restarted" in answer.json) restartsOf(answer.json) else null,
            )
            401, 403, 404 -> null
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** `restarted` of the watch's answer: a host that is no name, or a time that is none, is left out. */
    fun restartsOf(json: JsonObject): List<Restart> = (json["restarted"] as? JsonArray).orEmpty().mapNotNull { r ->
        val o = r as? JsonObject ?: return@mapNotNull null
        val host = o.text("host")?.takeIf { isDeviceName(it) } ?: return@mapNotNull null
        val at = (o["at"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong()?.takeIf { it > 0 } ?: return@mapNotNull null
        Restart(host, at, o.text("how")?.takeIf { Regex("[a-z0-9-]{1,20}").matches(it) }.orEmpty())
    }.take(50)

    /** Of the restarts [now], those not told yet ([told] by [Restart.key]), and what counts as told from now on. */
    fun restartNews(now: List<Restart>, told: Set<String>): Pair<List<Restart>, Set<String>> =
        now.filter { it.key !in told } to now.map { it.key }.toSet()

    /** The lists `waiting` and, from a control node that has it, `waiting_pcs` of [json], as the look and the stream of changes give them. */
    fun waitingOf(json: JsonObject): List<Wait> = waits(json["waiting"], pc = false) + waits(json["waiting_pcs"], pc = true)

    private fun waits(list: kotlinx.serialization.json.JsonElement?, pc: Boolean) = (list as? JsonArray).orEmpty().mapNotNull { w ->
        val o = w as? JsonObject ?: return@mapNotNull null
        val name = o.text("name")?.takeIf { isDeviceName(it) } ?: return@mapNotNull null
        val since = (o["since"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toLong() ?: 0L
        Wait(name, since, pc, away = pc && (o["away"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true)
    }

    /**
     * Of the machines [seen] waiting by their own boot systems while the control node is silent, those not told yet:
     * neither this way nor by the control node before it went. And what is told from now on.
     */
    fun newsByItself(seen: List<String>, told: Set<String>): Pair<List<String>, Set<String>> =
        seen.filter { name -> told.none { it.substringBefore('@') == name } } to told + seen.filter { name -> told.none { it.substringBefore('@') == name } }.map { "$it@boot" }

    /**
     * Of the machines waiting [now], those not told of yet, given what was told before ([told], by [Wait.key]);
     * and what is told from now on: only waits that go on, so a machine that waits again is told again.
     */
    fun news(now: List<Wait>, told: Set<String>): Pair<List<Wait>, Set<String>> =
        now.filter { it.key !in told } to now.map { it.key }.toSet()
}
