package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/*
 * The part for the people who use a network without running it. Nothing here needs a
 * controller's key or the control node's API: it reads the network's registry
 * (`https://status.<control node>/api/registry`), which asks for no login.
 */

/** A service as the registry offers it: what it is called, what it is for, where it is, whether it works. */
data class Offer(
    val label: String,
    val about: String,
    val url: String,
    val ok: Boolean,
    /** In percent over the last days, or null where it was never asked. */
    val uptime: Double?,
    val onion: String,
    /** The Android app that belongs to the service (its package name), where there is one: it opens instead of the page. */
    val android: String = "",
    /** Whether this network checks it: a linked network's service is not checked here. */
    val checked: Boolean = true,
) {
    val host: String get() = hostIn(url)
}

/** A package name as Android has them: `com.nextcloud.client`. */
fun isPackageName(name: String): Boolean = name.length <= 120 && Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+").matches(name)

/** A game server: [address] is what a player types into the game. */
data class GameServer(val name: String, val title: String, val address: String, val state: Running)

enum class Running { Yes, Asleep, Stopped, Unknown }

/**
 * A network linked with this one, and what it shares with it (kiwi-server 571): its services
 * reach through this network's VPN and DNS. [caPem] is its CA, limited to its own [domain], or
 * null when it may not be taken (then its pages are not opened inside the app).
 */
data class LinkedNetwork(val network: String, val domain: String, val caPem: String?, val services: List<Offer>)

/** The network as a person on it uses it. [join], [play] and [status] are pages, or empty. */
data class Registry(
    val network: String,
    val domain: String,
    /** When the services were last asked, in seconds since 1970, or null. */
    val checked: Long?,
    val services: List<Offer>,
    val games: List<GameServer>,
    val join: String,
    val play: String,
    val status: String,
    /** The mark of the network's CA, as the registry gives it (kiwi-server 2.196.0 and newer), or empty. */
    val caMark: String = "",
    /** The networks linked with this one, with what they share. */
    val linked: List<LinkedNetwork> = emptyList(),
    /** The control page, for a phone inside the network that is to manage it; empty from an older control node. */
    val control: String = "",
) {
    /** [control] where it is a name of this network: a phone logs in nowhere else with the network's CA. */
    val controlPage: String get() = control.takeIf { it.isNotEmpty() && has(hostIn(it)) }?.trimEnd('/').orEmpty()

    /**
     * A linked network's domain and CA, for its pages: only where its CA may be taken, and never
     * for this network's own domain, one above or below it, or a domain of the Internet.
     */
    val linkedCas: List<Pair<String, String>>
        get() = linked.mapNotNull { l -> l.caPem?.let { l.domain to it } }.filter { (d, _) ->
            d.isNotEmpty() && d != domain && !domain.endsWith(".$d") && !d.endsWith(".$domain") && !PublicDomains.has(d)
        }

    /**
     * Whether [host] is a name of this network: one of its private domain, or one the registry
     * itself names. Only for those does the app take the fleet's CA.
     */
    /** The same names as a web view's rules want them: `*.home`, and each name the registry itself names. */
    val names: List<String>
        get() = listOfNotNull("*.$ownDomain".takeIf { ownDomain.isNotEmpty() }) +
            (services.map { it.url } + listOf(join, play, status)).filter { it.isNotEmpty() }.map { hostIn(it) }.distinct()

    /** The network's own domain, where it may be one: never one of the big endings of the Internet (`com`, `org`…); `kiwi` is one networks really have. */
    private val ownDomain: String get() = domain.takeIf { it.contains('.') || !PublicDomains.isCommon(it) }.orEmpty()

    fun has(host: String): Boolean {
        val name = host.lowercase().trimEnd('.')
        return (ownDomain.isNotEmpty() && name.endsWith(".$ownDomain")) ||
            name in (services.map { it.url } + listOf(join, play, status)).filter { it.isNotEmpty() }.map { hostIn(it) }
    }
}

/** A network this phone uses: where its registry is and its CA. Nothing here is secret. */
data class Visit(val url: String, val caPem: String) {
    /** The first 32 hex digits of the SHA-256 of the CA, as kiwi-server shows its mark (2.339.1 on; 8 before). */
    val caMark: String get() = sha256Hex(caPem.toByteArray()).take(32)

    /** Whether a mark (8 to 64 hex digits, an older kiwi-server's 8 included) names this CA. */
    fun isMarkedBy(mark: String): Boolean =
        Regex("[0-9a-f]{8,64}").matches(mark.lowercase()) && sha256Hex(caPem.toByteArray()).startsWith(mark.lowercase())
}

/**
 * The QR code "Use this network" on the control page: `https://status.HOST/#use=MARK`, where its registry is and the
 * mark of its CA (kiwi-server's `ca_mark`), all 32 digits or more of it. Nothing in it is secret.
 */
data class UseCode(val host: String, val mark: String) {
    /** As the QR code says it. */
    val text: String get() = "https://$host/#use=$mark"

    /** The mark as people compare it: eight groups of four, two in a line. */
    val lines: List<String> get() = linesOf(mark)

    companion object {
        fun linesOf(mark: String): List<String> = mark.take(32).uppercase().chunked(4).chunked(2).map { it.joinToString("  ") }

        /** The code of the network whose status page is [status] (its own name for it) and whose CA is [caPem]; null without a status page. */
        fun of(status: String, caPem: String): UseCode? {
            val host = runCatching { hostOf(status) }.getOrNull()?.takeIf { status.startsWith("https://") } ?: return null
            return UseCode(host, Visit(status, caPem).caMark)
        }

        /** What [text] says, or null where it is no such code. */
        fun parse(text: String): UseCode? {
            val at = text.trim().takeIf { it.startsWith("https://") && "#use=" in it } ?: return null
            val mark = at.substringAfter("#use=").substringBefore('&').lowercase()
            if (!Regex("[0-9a-f]{32,64}").matches(mark)) return null
            return runCatching { UseCode(hostOf(at.substringBefore('#')), mark) }.getOrNull()
        }
    }
}

/** This phone as a user of a network, as it rests in [file]. Every call blocks. */
class Visitor(private val file: File, private val lookup: Lookup = Lookup()) {
    /** The network this phone uses, or null. */
    fun visit(): Visit? {
        val json = try {
            Json.parseToJsonElement(file.readText()).jsonObject
        } catch (e: Exception) {
            return null
        }
        return Visit(json.text("url") ?: return null, json.text("ca") ?: return null)
    }

    /**
     * Find the network from what was typed: a machine's name (`papaya.home`), its address on
     * the LAN, or the status page's name. A machine leads to the status name from
     * `/.well-known/kiwi`; only that lead is taken from it, since its certificate cannot be
     * checked yet (and at an address never fits). The CA is what the status name shows, and anyone on the way
     * could show another: it is believed only where it fits [mark], from the network's QR code
     * ([Problem.OtherNetwork] else), or once a person compared [Visit.caMark]. Nothing is kept here: [use] does.
     */
    fun ask(typed: String, mark: String? = null): Visit {
        val first = "https://" + hostOf(typed)
        val lead = ControlApi(first, caPem = null, lookup = lookup).call("GET", "/.well-known/kiwi")
        val at = if (lead.status in 300..399) originOf(first, lead.location) else first
        val shown = ControlApi(at, caPem = null, lookup = lookup).call("GET", "/api/ca")
        val ca = shown.text("ca")
        if (shown.status != 200 || ca.isNullOrEmpty()) throw KiwiException(Problem.NotANetwork)
        val visit = Visit(at, ca)
        if (mark != null && !visit.isMarkedBy(mark)) throw KiwiException(Problem.OtherNetwork)
        return visit
    }

    /** Use the network of [visit], whose CA is known to be its own: its registry read, and the network kept. */
    fun use(visit: Visit): Registry = registry(visit).also { keep(visit) }

    /**
     * The networks whose machines answer on a LAN: each of [addresses] that takes a connection at
     * [port] is asked where `/.well-known/kiwi` leads; the status names it leads to, each once.
     * Only the lead is taken from a machine found this way, as with a name typed in. [socket]
     * makes the sockets of the first look (on Android: of the Wi-Fi, not of a VPN).
     */
    fun look(addresses: List<InetAddress>, port: Int = 443, socket: () -> Socket = { Socket() }, sockets: javax.net.SocketFactory? = null): List<String> {
        val asking = Executors.newFixedThreadPool(LOOK_THREADS) { work -> Thread(work, "kiwi-lan").apply { isDaemon = true } }
        try {
            val open = asking.invokeAll(addresses.map { a -> Callable { a.takeIf { answers(it, port, socket) } } }, LOOK_MS, TimeUnit.MILLISECONDS)
                .mapNotNull { runCatching { it.get() }.getOrNull() }
            // asked over the same network the first look went over (the Wi-Fi), not into a VPN
            val leads = asking.invokeAll(open.map { a -> Callable { leadOf(a.hostAddress + if (port == 443) "" else ":$port", sockets) } }, LOOK_MS, TimeUnit.MILLISECONDS)
                .mapNotNull { runCatching { it.get() }.getOrNull() }
            return leads.distinct().sorted()
        } finally {
            asking.shutdownNow()
        }
    }

    /** Where a machine's `/.well-known/kiwi` leads, as `https://name`; null where it leads nowhere. */
    fun leadOf(host: String, sockets: javax.net.SocketFactory? = null): String? = try {
        val first = "https://$host"
        val lead = ControlApi(first, caPem = null, lookup = lookup, sockets = sockets).call("GET", "/.well-known/kiwi")
        if (lead.status in 300..399) originOf(first, lead.location) else null
    } catch (e: KiwiException) {
        null
    }

    private fun answers(address: InetAddress, port: Int, socket: () -> Socket): Boolean = try {
        socket().use { it.connect(InetSocketAddress(address, port), CONNECT_MS); true }
    } catch (e: Exception) {
        false
    }

    /**
     * The network's CA again, from the status name and checked against the one kept: a rotation's
     * bundle (or its end), to [keep] for the network still used. The visit, or null where nothing changed.
     */
    fun fresh(visit: Visit): Visit? {
        val ca = CaBundle.fresh(ControlApi(visit.url, visit.caPem, lookup = lookup), visit.caPem) ?: return null
        return Visit(visit.url, ca)
    }

    /** Read the registry, over a connection checked against the network's CA. */
    fun registry(visit: Visit): Registry {
        val answer = ControlApi(visit.url, visit.caPem, lookup = lookup).call("GET", "/api/registry")
        val json = answer.json
        if (answer.status != 200 || json.text("kind") != "kiwi-registry") throw KiwiException(Problem.NotANetwork)
        return Registry(
            network = json.text("network").orEmpty().ifEmpty { "Kiwi" },
            domain = json.text("domain").orEmpty().lowercase().trim('.'),
            checked = json.number("checked")?.toLong()?.takeIf { it > 0 },
            services = json.objects("services").mapNotNull { s ->
                val url = s.text("url")?.takeIf { isPage(it) } ?: return@mapNotNull null
                Offer(
                    label = s.text("label")?.takeIf { it.isNotEmpty() } ?: hostIn(url).substringBefore('.'),
                    about = s.text("about").orEmpty(),
                    url = url,
                    ok = (s["ok"] as? JsonPrimitive)?.content == "true",
                    uptime = s.number("uptime"),
                    onion = s.text("onion").orEmpty(),
                    android = s.text("android")?.takeIf { isPackageName(it) }.orEmpty(),
                )
            },
            games = json.objects("games").mapNotNull { g ->
                val name = g.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val state = when (g.text("state")) {
                    "running" -> Running.Yes
                    "asleep" -> Running.Asleep
                    "stopped" -> Running.Stopped
                    else -> Running.Unknown
                }
                GameServer(name, g.text("title").orEmpty(), g.text("address").orEmpty(), state)
            },
            join = json.text("join")?.takeIf { isPage(it) }.orEmpty(),
            play = json.text("play")?.takeIf { isPage(it) }.orEmpty(),
            status = json.text("status")?.takeIf { isPage(it) }.orEmpty(),
            caMark = json.text("ca_mark").orEmpty(),
            control = json.text("control")?.takeIf { isPage(it) }.orEmpty(),
            linked = json.objects("linked").mapNotNull { l ->
                val domain = l.text("domain").orEmpty().lowercase().trim('.')
                if (domain.isEmpty()) return@mapNotNull null
                LinkedNetwork(
                    network = l.text("network").orEmpty().ifEmpty { domain },
                    domain = domain,
                    caPem = l.text("ca")?.takeIf { it.contains("BEGIN CERTIFICATE") },
                    // only its own names: a linked network names no page of another
                    services = l.objects("services").mapNotNull { s ->
                        val url = s.text("url")?.takeIf { isPage(it) && hostIn(it).endsWith(".$domain") } ?: return@mapNotNull null
                        Offer(
                            label = s.text("label")?.takeIf { it.isNotEmpty() } ?: hostIn(url).substringBefore('.'),
                            about = s.text("about").orEmpty(),
                            url = url,
                            ok = (s["ok"] as? JsonPrimitive)?.content == "true",
                            uptime = s.number("uptime"),
                            onion = s.text("onion").orEmpty(),
                            android = s.text("android")?.takeIf { isPackageName(it) }.orEmpty(),
                            checked = (s["ok"] as? JsonPrimitive)?.let { it !is kotlinx.serialization.json.JsonNull } ?: false,
                        )
                    },
                )
            },
        ).also {
            // the registry names another CA than the one this phone took: that network is not this one any more
            if (it.caMark.isNotEmpty() && !visit.isMarkedBy(it.caMark)) throw KiwiException(Problem.NotTrusted, said = "CA ${it.caMark}, not ${visit.caMark}")
        }
    }

    /** Stop using the network on this phone. */
    fun leave() {
        file.delete()
    }

    /** Keep [visit] as the network this phone uses. */
    fun keep(visit: Visit) {
        val json = JsonObject(mapOf("url" to JsonPrimitive(visit.url), "ca" to JsonPrimitive(visit.caPem)))
        val next = File(file.parentFile, file.name + ".new")
        next.writeText(json.toString())
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private companion object {
        const val LOOK_THREADS = 64
        const val LOOK_MS = 20_000L
        const val CONNECT_MS = 700
    }

    private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
}

/**
 * Where the registry of the network is whose control page is at [controlUrl]: at the status
 * name beside it (`control.<host>` and `status.<host>`), and failing that at the control
 * page's own name, which answers it too.
 */
fun registryPlaces(controlUrl: String): List<String> {
    val url = controlUrl.trimEnd('/')
    val host = url.removePrefix("https://")
    return listOfNotNull(if (host.startsWith("control.")) "https://status." + host.removePrefix("control.") else null, url)
}

/**
 * The addresses of the LAN a phone is on, from its own [address] there and the network's
 * [prefix]: every other one, for a network of at most 1024 (a /22 or smaller); IPv4 only.
 */
fun lanAround(address: InetAddress, prefix: Int): List<InetAddress> {
    val bytes = address.address
    if (bytes.size != 4 || prefix !in 22..30) return emptyList()
    val own = bytes.fold(0L) { n, b -> (n shl 8) or (b.toLong() and 0xff) }
    val mask = (0xffffffffL shl (32 - prefix)) and 0xffffffffL
    val first = own and mask
    val last = first or (mask.inv() and 0xffffffffL)
    return ((first + 1) until last).filter { it != own }.map { n ->
        InetAddress.getByAddress(byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte()))
    }
}

/**
 * Of the phone's own [addresses] on a Wi-Fi (each with its prefix), the one whose LAN is scanned: its IPv4 one. A Wi-Fi
 * with IPv6 alone is said as that ([Problem.LanV6Only]: its addresses are too many to ask), not as no Wi-Fi.
 */
fun lanToScan(addresses: List<Pair<InetAddress, Int>>): Pair<InetAddress, Int> {
    val own = addresses.firstOrNull { it.first is java.net.Inet4Address }
        ?: throw KiwiException(if (addresses.any { it.first is java.net.Inet6Address }) Problem.LanV6Only else Problem.NoLan)
    // wider than a /22 (1022 addresses): too many to ask, said
    if (own.second < 22) throw KiwiException(Problem.LanTooBig)
    return own
}

/** The name or address in what was typed: with or without `https://`, a path, a port. */
internal fun hostOf(typed: String): String {
    val host = typed.trim().lowercase().removePrefix("https://").removePrefix("http://")
        .substringBefore('/').substringBefore('?').substringBefore('#').trimEnd('.')
    if (!Regex("[a-z0-9]([a-z0-9.-]{0,251}[a-z0-9])?(:[0-9]{1,5})?").matches(host)) throw KiwiException(Problem.NotANetwork)
    return host
}

/** Where a redirect from [from] leads, as `https://name[:port]`: nothing but https is followed. */
private fun originOf(from: String, location: String?): String {
    val to = try {
        URI("$from/").resolve(location ?: throw KiwiException(Problem.NotANetwork))
    } catch (e: IllegalArgumentException) {
        throw KiwiException(Problem.NotANetwork, e)
    }
    if (to.scheme != "https" || to.host.isNullOrEmpty()) throw KiwiException(Problem.NotANetwork)
    return "https://" + to.host + if (to.port > 0) ":${to.port}" else ""
}

private fun isPage(url: String): Boolean = url.startsWith("https://") && hostIn(url).isNotEmpty()

internal fun hostIn(url: String): String = try {
    URI(url).host.orEmpty().lowercase()
} catch (e: Exception) {
    ""
}
