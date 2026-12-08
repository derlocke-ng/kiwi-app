package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * How a desktop's next install media install it (its Settings' Installation, kiwi-server 577):
 * its system, keyboard, time zone, language, disk, network (DHCP, or a fixed address), Wi-Fi
 * (its name; whether a password is set, never the password), SSH key. [systems] to choose from.
 */
data class DesktopInstall(
    val system: String,
    val keymap: String,
    val timezone: String,
    val lang: String,
    val disk: String,
    val dhcp: Boolean,
    val address: String,
    val gateway: String,
    val dns: String,
    val wifiSsid: String?,
    val wifiPasswordSet: Boolean,
    val adminKey: String,
    /** Who keeps its LUKS password: "network" (the network makes and keeps it) or "own" (its person sets it). */
    val diskKey: String,
    val systems: List<Choice>,
)

object DesktopInstalls {
    fun read(api: ControlApi, name: String): DesktopInstall = parse(answered(api.call("GET", path(name))))

    /**
     * Save what changed: a key left out stays, "" puts it back to its default; [wifiPassword] empty
     * keeps the one it has; [wifiSsid] null with [noWifi] takes the Wi-Fi away. Returns it as saved.
     */
    fun save(api: ControlApi, name: String, changes: Map<String, String>, network: Triple<String, String, String>? = null, dhcp: Boolean? = null, wifiSsid: String? = null, wifiPassword: String = "", noWifi: Boolean = false): DesktopInstall {
        val body = mutableMapOf<String, kotlinx.serialization.json.JsonElement>()
        changes.filterKeys { it in setOf("system", "keymap", "timezone", "lang", "disk", "disk_key", "admin_key") }.forEach { (k, v) -> body[k] = JsonPrimitive(v) }
        when {
            dhcp == true -> body["network"] = JsonPrimitive("dhcp")
            network != null -> body["network"] = JsonObject(mapOf("address" to JsonPrimitive(network.first), "gateway" to JsonPrimitive(network.second), "dns" to JsonPrimitive(network.third)))
        }
        when {
            noWifi -> body["wifi"] = JsonNull
            wifiSsid != null -> body["wifi"] = JsonObject(mapOf("ssid" to JsonPrimitive(wifiSsid), "password" to JsonPrimitive(wifiPassword)))
        }
        val answer = api.call("PUT", path(name), JsonObject(body))
        if (answer.status == 400) {
            throw FormRefused(answer.text("error").orEmpty(), (answer.json["wrong"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() }.orEmpty())
        }
        return parse(answered(answer))
    }

    private fun path(name: String): String {
        if (!isDeviceName(name)) throw KiwiException(Problem.BadName)
        return "/api/desktops/$name/install"
    }

    private fun parse(j: JsonObject): DesktopInstall {
        val i = j["install"] as? JsonObject ?: JsonObject(emptyMap())
        val net = i["network"]
        val fixed = net as? JsonObject
        val wifi = i["wifi"] as? JsonObject
        fun t(key: String) = (i[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty()
        return DesktopInstall(
            system = t("system"),
            keymap = t("keymap"),
            timezone = t("timezone"),
            lang = t("lang"),
            disk = t("disk"),
            dhcp = fixed == null,
            address = fixed?.text("address").orEmpty(),
            gateway = fixed?.text("gateway").orEmpty(),
            dns = when (val d = fixed?.get("dns")) {
                is kotlinx.serialization.json.JsonArray -> d.mapNotNull { (it as? JsonPrimitive)?.content }.joinToString(" ")
                is JsonPrimitive -> d.content
                else -> ""
            },
            wifiSsid = wifi?.text("ssid"),
            wifiPasswordSet = wifi?.flag("password_set") == true,
            adminKey = t("admin_key"),
            diskKey = t("disk_key").ifEmpty { "network" },
            systems = j.objects("systems").mapNotNull { s -> s.text("value")?.let { Choice(it, s.text("label").orEmpty().ifEmpty { it }) } },
        )
    }

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
