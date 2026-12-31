package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the Devices page shows of a device: its address, group, the master it connects to and
 * that master's site, whether only the network goes through it, its address on each master,
 * whether it made its own key. Never a key or a config.
 */
data class DeviceRow(
    val name: String,
    val address: String,
    val group: String,
    val master: String,
    val site: String,
    val split: Boolean,
    val places: List<Pair<String, String>>,
    val ownKey: Boolean,
)

/** The phones and laptops on the VPN, the groups a new one may go into, and the page's rows of them (kiwi-server 0.2 and newer; else empty). */
data class DeviceList(val devices: List<String>, val groups: List<String>, val defaultGroup: String, val rows: List<DeviceRow> = emptyList())

/**
 * A device as the control node hands it to the app that carries its VPN: its config (with its
 * key), whether only the network goes through it, and a sum that changes with the config.
 */
/** A master as `POST /api/devices` answers (kiwi-server 543): [ready] false, it was off or slow; null, not known. */
data class MasterReady(val name: String, val ready: Boolean?)

/** A device just made: its config, and what each master said of its key. */
/** [said]: a master that was not told of the new device, in the control node's words (kiwi-server 2.444); "" where all were. */
data class DeviceAdded(val config: String, val masters: List<MasterReady>?, val said: String = "")

class DeviceInfo(val name: String, val config: String, val split: Boolean, val sum: String, val next: List<NextKey> = emptyList(), val one: OneAddress? = null) {
    override fun toString(): String = "DeviceInfo($name, sum $sum)"
}

/** A device's name as the control node takes it. */
fun isDeviceName(name: String): Boolean = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?").matches(name)

/**
 * The devices on the VPN, asked of the control node with the controller's token
 * (`/api/devices`, kiwi-server 2.213.0 and newer). The control node and the masters do the
 * work: the app only asks.
 */
object Devices {
    fun list(api: ControlApi): DeviceList {
        val json = answered(api.call("GET", "/api/devices"))
        val rows = json.objects("rows").mapNotNull { r ->
            val name = r.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            DeviceRow(
                name = name,
                address = r.text("address").orEmpty(),
                group = r.text("group").orEmpty(),
                master = r.text("master").orEmpty(),
                site = r.text("site").orEmpty(),
                split = r.flag("split"),
                places = r.objects("places").mapNotNull { p -> p.text("master")?.let { it to p.text("address").orEmpty() } },
                ownKey = r.flag("own_key"),
            )
        }
        return DeviceList(json.texts("devices"), json.texts("groups"), json.text("default_group").orEmpty(), rows)
    }

    /**
     * Put a new device on the VPN and get its WireGuard config, with its key. [split]: only the
     * network goes through it, not everything.
     */
    fun add(api: ControlApi, name: String, group: String = "", split: Boolean = true, publicKey: String? = null): String =
        added(api, name, group, split, publicKey).config

    /** As [add], with what each master said of the new key (kiwi-server 543); null from an older control node. */
    fun added(api: ControlApi, name: String, group: String = "", split: Boolean = true, publicKey: String? = null): DeviceAdded {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        // with the phone's own public key the control node makes no private key; an older one ignores it and makes one
        val body = JsonObject(
            mapOf("name" to JsonPrimitive(name), "group" to JsonPrimitive(group), "split" to JsonPrimitive(split)) +
                (publicKey?.let { mapOf("public_key" to JsonPrimitive(it)) } ?: emptyMap()),
        )
        val answer = api.call("POST", "/api/devices", body)
        if (answer.status == 409) throw KiwiException(Problem.DeviceExists, said = answer.text("error"))
        val json = answered(answer)
        val config = json.text("config")?.takeIf { it.isNotBlank() } ?: throw KiwiException(Problem.BadAnswer)
        return DeviceAdded(config, mastersOf(json), json.text("said").orEmpty())
    }

    /** `masters` in the config's order: whether each loaded the new key on its running VPN server; null where not known. */
    fun mastersOf(json: JsonObject): List<MasterReady>? = (json["masters"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { m ->
        val o = m as? JsonObject ?: return@mapNotNull null
        MasterReady(o.text("name").orEmpty(), (o["ready"] as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toBooleanStrictOrNull())
    }

    /**
     * Whether a join stays on its one-time place before it takes its own: the master it leaves through ([exit], the
     * config's order) has not said it loaded the new key. Without the field (an older control node): as before, no.
     */
    fun waitsFor(masters: List<MasterReady>?, exit: Int): Boolean = !masters.isNullOrEmpty() && masters.getOrNull(exit)?.ready != true

    /**
     * A device's config as the control node has it now (`GET /api/devices/<name>`): to take a
     * place that is there already, and to see whether the config changed (its sum).
     */
    /**
     * The device this phone's VPN is, where it was taken without a name (a scanned code, a config shared into Kiwi):
     * the one row whose address is one of the phone's [addresses]; null where none or more than one is.
     */
    fun ownOf(rows: List<DeviceRow>, addresses: List<String>): String? {
        val mine = addresses.map { it.substringBefore('/').trim() }.filter { it.isNotEmpty() }.toSet()
        fun bare(a: String) = a.substringBefore('/').trim()
        return rows.filter { r -> bare(r.address) in mine || r.places.any { bare(it.second) in mine } }.map { it.name }.distinct().singleOrNull()
    }

    fun get(api: ControlApi, name: String): DeviceInfo {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        return info(answered(api.call("GET", "/api/devices/$name")))
    }

    /** As [get]; null where the control node says that it has no device of that name: it was removed there. Thrown where it cannot know. */
    fun find(api: ControlApi, name: String): DeviceInfo? {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        val answer = api.call("GET", "/api/devices/$name")
        // (a 404 without its word is a control node older than the question)
        if (answer.status != 404 || answer.text("error") == null) return info(answered(answer))
        // with its secret store closed the control node knows no device at all, and says so of every one (kiwi-server up to 2.451.0): no removed phone
        if (storeClosed(api)) throw KiwiException(Problem.Refused, said = answer.text("error"))
        return null
    }

    /**
     * Change what goes through a device's VPN: only the network ([split]), or everything. The
     * masters give its config again, and the device needs the new one.
     */
    fun through(api: ControlApi, name: String, split: Boolean): DeviceInfo {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        return info(answered(api.call("PUT", "/api/devices/$name", JsonObject(mapOf("split" to JsonPrimitive(split))))))
    }

    private fun info(json: JsonObject): DeviceInfo = DeviceInfo(
        name = json.text("name").orEmpty(),
        config = json.text("config")?.takeIf { it.isNotBlank() } ?: throw KiwiException(Problem.BadAnswer),
        split = (json["split"] as? JsonPrimitive)?.content == "true",
        sum = json.text("sum").orEmpty(),
        // a master's WireGuard key being rotated (kiwi-server 591): followed by the phone's VPN
        next = Wire.nextOf(
            (json["vpn_next"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                .map { Triple(it.text("address"), it.text("old"), it.text("new")) },
        ),
        one = VpnKept.oneOf(json),
    )

    /** Take a device off the VPN: the masters forget its key at once. */
    fun remove(api: ControlApi, name: String) {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        answered(api.call("DELETE", "/api/devices/$name"))
    }

    /**
     * Whether a device was seen on the VPN (kiwi-server 722): its first or last handshake with any master, in
     * seconds since 1970, 0 not yet; null where the control node cannot tell (no such device, no master answers,
     * or older than 722).
     */
    fun seen(api: ControlApi, name: String): Long? {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        val answer = api.call("GET", "/api/devices/$name/seen")
        return when (answer.status) {
            200 -> (answer.json["seen"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            else -> null
        }
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        405 -> throw KiwiException(Problem.OldControlNode)
        404 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.DeviceRefused, said = answer.text("error"))
        else -> throw KiwiException(Problem.DeviceRefused, said = answer.text("error"))
    }
}
