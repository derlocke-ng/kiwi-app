package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/*
 * The control page's Home and Services as data (`GET /api/home`, `GET /api/services`): what the
 * page shows on a phone, in its words and order, worked out by kiwi-server itself. The app draws
 * it as it comes and works out nothing of it.
 */

/** A number in a tile: its value as the page writes it ("7/9", "3 d"), its words, its level (ok, warn, bad, plain), the page it leads to ("" for none) and its tip. */
data class PageTile(val value: String, val words: String, val level: String, val to: String, val tip: String = "")

/** Home's first sentence, in its level (ok, warn, bad, dim), and the machines it counts in the table ([to], "" for none). */
data class PageBanner(val level: String, val text: String, val to: String = "")

/** A service that does not answer, as Home's "Services down" says it, with its machine. */
data class DownService(val title: String, val text: String, val machine: String, val url: String)

/**
 * A button of the page: its label, what it does ([act]: a page path, `run:apply:quince`,
 * `mute:lime:disk-plain` …; each side does what it has a way for) and what is asked first: the
 * question, a line under it and the word of its button ("" where nothing is asked).
 */
data class PageButton(val label: String, val act: String, val ask: String, val askDetail: String = "", val askYes: String = "")

/** A machine's problem on Home: what it is, the page's hint, its buttons. */
data class PageProblem(val machine: String, val level: String, val key: String, val text: String, val hint: String, val buttons: List<PageButton>)

/** A box of the network map: a machine, a master, a linked network or what it opens to us; where it stands and where a tap leads. */
data class MapBox(val name: String, val kind: String, val state: String, val cap: String, val x: Float, val y: Float, val w: Float, val h: Float, val to: String, val title: String = name)

/** A line of the map: its path ([d]: M, L and C steps in the map's units), its kind (trunk, stub, away, standby, link, fed) and whether it answers. */
data class MapLine(val d: List<Pair<Char, List<Float>>>, val kind: String, val up: Boolean?)

/** A frame of the map around one site or what a linked network opens. */
data class MapZone(val label: String, val away: Boolean, val partner: String, val x: Float, val y: Float, val w: Float, val h: Float)

/** The network map at a phone's width, as the page draws it ([w] by [h] in its units). */
data class NetworkMap(val w: Float, val h: Float, val boxes: List<MapBox>, val lines: List<MapLine>, val zones: List<MapZone>)

/** One line of a card of facts ("Domain", ".example"), and where it is set ([to], "" for nowhere). */
data class PageFact(val label: String, val value: String, val to: String = "")

/** A machine that waits for unlock at boot, as Overview lists it first: its line and its buttons (Unlock disk). */
data class PageWaiting(val machine: String, val text: String, val buttons: List<PageButton>)

/** A shortcut of Home: a page path, or an action the page knows ("add:device"); its title and its line. */
data class PageShortcut(val to: String, val title: String, val text: String)

/** Home as the control page shows it on a phone. [sub]: the line under its title ("checked 15:16:26"). */
data class HomePage(
    val sub: String,
    val banner: PageBanner?,
    val tiles: List<PageTile>,
    val down: List<DownService>,
    val problems: List<PageProblem>,
    val facts: List<PageFact>,
    val shortcuts: List<PageShortcut>,
    val map: NetworkMap? = null,
    /** The machines that wait for unlock (kiwi-server's next UI batch), and Unlock all where several wait. */
    val waiting: List<PageWaiting> = emptyList(),
    val waitingAll: PageButton? = null,
)

/** A service's onion address, with the page's words for who reaches it; [answers] null where nobody asked. */
data class Onion(val text: String, val address: String, val answers: Boolean?)

/** An entry of a service's ⋮, or a link of the page's foot: a page path or an action the page knows ("logins:papaya"). */
data class ServiceLink(val label: String, val to: String, val line: String = "")

/**
 * A service as the Services page lists it. [up]: null while the control node does not watch it
 * yet (the page's Pending); [public]: on the Internet; [bars]: the last 90 days, the oldest first,
 * each none, up, dip, part or down; [menu]: its ⋮.
 */
data class PageService(
    val title: String,
    val address: String,
    val url: String,
    val since: String,
    val up: Boolean?,
    val uptime: String,
    val public: Boolean,
    val tor: Boolean,
    val onion: Onion?,
    val bars: List<String>,
    val menu: List<ServiceLink>,
)

/** A machine's services under its name, with what it is, its hostname, and whether the page shows its Logins. */
data class ServiceGroup(val machine: String, val kind: String, val hostname: String, val services: List<PageService>, val logins: Boolean = false)

/** The Services page: its tiles, each machine's services, the text at its foot with the paths it names; [empty] (title, text) while there is none. */
data class ServicesPage(
    val tiles: List<PageTile>,
    val groups: List<ServiceGroup>,
    val foot: String,
    val footLinks: List<ServiceLink>,
    val empty: Pair<String, String>? = null,
)

object Pages {
    /** Home (`GET /api/home`), its map with a box for each site where the machines are many, [site] opened in it; or [Problem.OldControlNode] from a control node without it. */
    fun home(api: ControlApi, site: String = ""): HomePage =
        homeOf(read(api, "/api/home?lists=1" + if (site.isEmpty()) "" else "&map=" + java.net.URLEncoder.encode(site, "UTF-8")))

    /** The site a box of the map opens in the map itself (`/?map=berlin#map`; "": it closes); null for every other address. */
    fun siteIn(to: String): String? =
        Regex("/\\?map=([^&#]*)(#.*)?").matchEntire(to)?.groupValues?.get(1)?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }

    /** Home from its JSON as `/api/home` gives it. */
    fun homeOf(text: String): HomePage = homeOf(kotlinx.serialization.json.Json.parseToJsonElement(text) as? JsonObject ?: throw KiwiException(Problem.BadAnswer))

    private fun homeOf(j: JsonObject): HomePage {
        return HomePage(
            sub = j.text("sub").orEmpty(),
            banner = (j["banner"] as? JsonObject)?.let { b -> b.text("text")?.takeIf { it.isNotEmpty() }?.let { PageBanner(b.text("level").orEmpty(), it, target(b.text("to"))) } },
            tiles = tiles(j),
            down = j.objects("down").mapNotNull { d ->
                val title = d.text("title")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                DownService(title, d.text("text").orEmpty(), d.text("machine").orEmpty(), d.text("url").orEmpty())
            },
            problems = j.objects("problems").mapNotNull { p ->
                val text = p.text("text")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val buttons = p.objects("buttons").mapNotNull(::button)
                PageProblem(p.text("machine").orEmpty(), p.text("level").orEmpty(), p.text("key").orEmpty(), text, p.text("hint").orEmpty(), buttons)
            },
            facts = facts(j, "facts"),
            waiting = j.objects("waiting").mapNotNull { w ->
                val machine = w.text("machine")?.takeIf { Regex("[a-z0-9][a-z0-9-]{0,62}").matches(it) } ?: return@mapNotNull null
                PageWaiting(machine, w.text("text").orEmpty(), w.objects("buttons").mapNotNull(::button))
            },
            waitingAll = (j["waiting_all"] as? JsonObject)?.let(::button),
            shortcuts = j.objects("shortcuts").mapNotNull { s ->
                val title = s.text("title")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                PageShortcut(target(s.text("to")), title, s.text("text").orEmpty())
            },
            map = (j["map"] as? JsonObject)?.let(::map),
        )
    }

    /** A number of the map, finite and within what a phone can draw; anything else 0. */
    private fun JsonObject.num(key: String): Float =
        (this[key] as? JsonPrimitive)?.content?.toFloatOrNull()?.takeIf { it.isFinite() && it in -100_000f..100_000f } ?: 0f

    private fun map(m: JsonObject): NetworkMap? {
        val w = m.num("w")
        val h = m.num("h")
        // a map is about as wide as a phone and at most some screens long; another is not drawn
        if (w < 50f || h <= 0f || h / w > 40f) return null
        return NetworkMap(
            w, h,
            boxes = m.objects("boxes").mapNotNull { b ->
                val name = b.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val x = b.num("x").coerceIn(0f, w)
                val y = b.num("y").coerceIn(0f, h)
                MapBox(name, b.text("kind").orEmpty(), b.text("state").orEmpty(), b.text("cap").orEmpty(), x, y, b.num("w").coerceIn(0f, w - x), b.num("h").coerceIn(0f, h - y), title = b.text("title")?.takeIf { it.isNotEmpty() } ?: name, to = target(b.text("to")))
            },
            lines = m.objects("lines").mapNotNull { l ->
                // each step: its letter, then its numbers (M and L two, C six)
                // a line with a step it cannot read is left out whole, never drawn crooked
                val raw = (l["d"] as? JsonArray).orEmpty()
                val steps = raw.mapNotNull { step ->
                    val parts = (step as? JsonArray) ?: return@mapNotNull null
                    val letter = (parts.firstOrNull() as? JsonPrimitive)?.content?.singleOrNull()?.takeIf { it in "MLC" } ?: return@mapNotNull null
                    val numbers = parts.drop(1).mapNotNull { (it as? JsonPrimitive)?.content?.toFloatOrNull()?.takeIf { n -> n.isFinite() }?.coerceIn(-w, w + h) }
                    if (numbers.size != parts.size - 1 || numbers.size != if (letter == 'C') 6 else 2) return@mapNotNull null
                    letter to numbers
                }
                if (steps.isEmpty() || steps.size != raw.size || steps.first().first != 'M') return@mapNotNull null
                MapLine(steps, l.text("kind").orEmpty(), (l["up"] as? JsonPrimitive)?.booleanOrNull)
            },
            zones = m.objects("zones").map { z ->
                val x = z.num("x").coerceIn(0f, w)
                val y = z.num("y").coerceIn(0f, h)
                MapZone(z.text("label").orEmpty(), z.flag("away"), z.text("partner").orEmpty(), x, y, z.num("w").coerceIn(0f, w - x), z.num("h").coerceIn(0f, h - y))
            },
        )
    }

    /** The Services page (`GET /api/services`), or [Problem.OldControlNode] from a control node without it. */
    fun services(api: ControlApi): ServicesPage = servicesOf(read(api, "/api/services"))

    /** The Services page from its JSON as `/api/services` gives it. */
    fun servicesOf(text: String): ServicesPage = servicesOf(kotlinx.serialization.json.Json.parseToJsonElement(text) as? JsonObject ?: throw KiwiException(Problem.BadAnswer))

    private fun servicesOf(j: JsonObject): ServicesPage {
        return ServicesPage(
            tiles = tiles(j),
            groups = j.objects("groups").mapNotNull { g ->
                val machine = g.text("machine")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                ServiceGroup(
                    machine, g.text("kind").orEmpty(), g.text("hostname").orEmpty(),
                    g.objects("services").mapNotNull { s ->
                        val title = s.text("title")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        PageService(
                            title = title,
                            address = s.text("address").orEmpty(),
                            url = s.text("url").orEmpty(),
                            since = s.text("since").orEmpty(),
                            up = (s["up"] as? JsonPrimitive)?.booleanOrNull,
                            uptime = s.text("uptime").orEmpty(),
                            public = s.flag("public"),
                            tor = s.flag("tor"),
                            onion = (s["onion"] as? JsonObject)?.let { o ->
                                o.text("address")?.takeIf { it.isNotEmpty() }?.let { Onion(o.text("text").orEmpty(), it, (o["answers"] as? JsonPrimitive)?.booleanOrNull) }
                            },
                            bars = (s["bars"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("level") }.takeLast(90),
                            menu = links(s, "menu"),
                        )
                    },
                    logins = g.flag("logins"),
                )
            },
            foot = (j["foot"] as? JsonObject)?.text("text").orEmpty(),
            footLinks = (j["foot"] as? JsonObject)?.let { links(it, "links") }.orEmpty(),
            empty = (j["empty"] as? JsonObject)?.let { e -> e.text("title")?.takeIf { it.isNotEmpty() }?.let { it to e.text("text").orEmpty() } },
        )
    }

    private fun read(api: ControlApi, path: String): JsonObject {
        val answer = api.call("GET", path)
        return when (answer.status) {
            200 -> answer.json
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.BadAnswer)
        }
    }

    private fun tiles(j: JsonObject) = j.objects("tiles").mapNotNull { t ->
        val value = (t["value"] as? JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        PageTile(value, t.text("words").orEmpty(), t.text("level").orEmpty(), target(t.text("to")), t.text("tip").orEmpty())
    }

    /** Where a link leads: a page path, a page of the network (https), or what + adds and a machine's logins (`add:device`, `logins:papaya`); anything else, nowhere. */
    internal fun target(to: String?): String =
        to?.takeIf { it.startsWith("/") || it.startsWith("https://") || Regex("(add|logins):[A-Za-z0-9._-]{1,64}").matches(it) }.orEmpty()

    private fun facts(j: JsonObject, key: String) = j.objects(key).mapNotNull { f ->
        f.text("label")?.takeIf { it.isNotEmpty() }?.let { PageFact(it, (f["value"] as? JsonPrimitive)?.content.orEmpty(), target(f.text("to"))) }
    }

    /** A button of the page with what Kiwi takes of it: a page path, or `run:`, `mute:`, `add:`, `unlock-all:` with names. */
    private fun button(b: JsonObject): PageButton? {
        val label = b.text("label")?.takeIf { it.isNotEmpty() } ?: return null
        val act = b.text("do")?.takeIf {
            it.startsWith("/") || Regex("(run|mute|add):[A-Za-z0-9._-]{1,64}(:[A-Za-z0-9._-]{1,64})?").matches(it) ||
                Regex("unlock-all:[a-z0-9][a-z0-9-]{0,62}(,[a-z0-9][a-z0-9-]{0,62}){0,63}").matches(it)
        } ?: return null
        // what is asked first: [question, detail, the confirm button's word] (ui.button), or a question alone
        val ask = (b["ask"] as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content.orEmpty() }
            ?: listOf(b.text("ask").orEmpty())
        return PageButton(label, act, ask.getOrElse(0) { "" }, ask.getOrElse(1) { "" }, ask.getOrElse(2) { "" })
    }

    private fun links(j: JsonObject, key: String) = j.objects(key).mapNotNull { l ->
        val to = target(l.text("to")).ifEmpty { return@mapNotNull null }
        ServiceLink(l.text("label").orEmpty().ifEmpty { to }, to, l.text("line").orEmpty())
    }
}

/**
 * Mute: a warning this machine leaves out from now on (its setting `quiet`), as Home's button
 * (`POST /api/hosts/{name}/quiet`, kiwi-server 614). Its list of muted warnings comes back.
 */
fun mute(api: ControlApi, machine: String, key: String): List<String> {
    if (!Regex("[A-Za-z0-9._-]{1,64}").matches(machine)) throw KiwiException(Problem.Refused)
    val answer = api.call("POST", "/api/hosts/$machine/quiet", JsonObject(mapOf("key" to JsonPrimitive(key))))
    return when (answer.status) {
        200 -> answer.json.texts("quiet")
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        // a control node from before it answers 404 without words of its own
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}

/**
 * Check now, as the page's header bar: the control node checks every machine anew
 * (`POST /api/check`). False from a control node without it: only read again then.
 */
fun checkNow(api: ControlApi): Boolean {
    val answer = api.call("POST", "/api/check", JsonObject(emptyMap()))
    return when (answer.status) {
        in 200..299 -> true
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> false
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}

/**
 * Whether the control node's secret store is closed (`locked` in `GET /healthz`, which every
 * kiwi-server answers): after a reboot or an update it knows nothing of the network until the
 * network password opens it again, and answers a controller with an empty network.
 * False where it says nothing.
 */
fun storeClosed(api: ControlApi): Boolean {
    val answer = api.call("GET", "/healthz")
    if (answer.status !in 200..299) return false
    return (answer.json["locked"] as? JsonPrimitive)?.booleanOrNull == true
}

/**
 * The closed secret store opened with the network password (`POST /api/store/open`,
 * kiwi-server 626), with the page login's checks. True when it is open; false where the control
 * node has no way for it (an older one: the page's own login opens it). A wrong password, or
 * five in ten minutes: [Problem.StoreStaysClosed].
 *
 * A control node updated to roles with its store closed cannot know anybody's role yet and refuses every controller
 * (kiwi-server 2.420): there the same password opens it as on the page, by its login. The page's session that comes
 * with that is not kept.
 *
 * Where the network password is for emergencies only, that was one, and it belongs to a person (kiwi-server 657): a phone whose
 * person the control node knows is named by itself, any other is asked. [onNobody] gets the login's id then ([nameEmergency]).
 */
fun openStore(api: ControlApi, password: String, onNobody: (id: String) -> Unit = {}): Boolean {
    val answer = try {
        api.call("POST", "/api/store/open", JsonObject(mapOf("password" to JsonPrimitive(password))))
    } catch (e: KiwiException) {
        if (!e.problem.ofRole) throw e
        // in: sent on to the page; a wrong password: the login page once more
        if (api.form("/login", listOf("password" to password)).status in 300..399 && !storeClosed(api)) return true
        throw KiwiException(Problem.WrongPassword)
    }
    return when (answer.status) {
        in 200..299 -> {
            answer.nobodysLogin()?.let(onNobody)
            true
        }
        401 -> throw KiwiException(Problem.LoggedOut)
        403 -> throw KiwiException(Problem.StoreStaysClosed)
        404, 405 -> false
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}

/** The id of the emergency login this was, where the control node does not know whose. */
internal fun Answer.nobodysLogin(): String? =
    (json["emergency"] as? JsonObject)?.takeIf { it.text("name").isNullOrEmpty() }?.text("id")?.takeIf { it.isNotEmpty() }

/**
 * Who it was that logged in with the network password in an emergency (`POST /api/emergency-logins/ID/name`): any name is taken,
 * and that person confirms it later with their own account. One that has a name by now needs none.
 */
fun nameEmergency(api: ControlApi, id: String, person: String) {
    if (!Regex("[A-Za-z0-9_-]{1,80}").matches(id)) throw KiwiException(Problem.BadAnswer)
    val answer = api.call("POST", "/api/emergency-logins/$id/name", JsonObject(mapOf("person" to JsonPrimitive(person.trim()))))
    when {
        answer.status in 200..299 || answer.status == 409 && answer.text("reason") == "login-named" -> Unit
        answer.status == 401 -> throw KiwiException(Problem.LoggedOut)
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
