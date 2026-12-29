package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The starter stick, before it installs (kiwi-server 2.450.0, `docs/design/starter.md`): it asks which disk may be erased, on the
 * computer's screen and at [URL] in the home network. The QR code on that screen holds a [code] of six characters, which has to
 * come back with the answer: only somebody who sees the screen has it. The page speaks plain http, the one place where Kiwi does:
 * a stick has no certificate anybody could check, and nothing secret is on it.
 */
object Stick {
    const val URL = "http://kiwi.local"

    private val QR = Regex("""http://kiwi\.local/?#code=([0-9A-Fa-f]{6})""", RegexOption.IGNORE_CASE)

    /** The code in the stick's QR code, or null where [text] is something else. */
    fun code(text: String): String? = QR.matchEntire(text.trim())?.groupValues?.get(1)?.lowercase()

    /** One disk that may be erased: its number for the answer, its name and size, and what is on it where the stick says so. */
    data class Disk(val number: Int, val label: String, val holds: String = "")

    enum class Asks {
        /** Whether this one disk may be erased. */
        Erase,

        /** Which of several. */
        Choose,

        /** Whether to install without encryption, which this computer cannot do. */
        Plain,

        /** Nothing: it looks at its disks, or installs. */
        Works,

        /** Nothing, and it goes no further by itself: [Seen.message] says why. */
        Stopped,
    }

    /**
     * What the stick shows now. [n]: which question this is; it goes back with the answer, and each question has its own.
     * [locked]: five wrong codes, and only a new start from the stick helps.
     */
    data class Seen(val asks: Asks, val n: String, val message: List<String>, val details: String, val disks: List<Disk>, val installs: Boolean, val locked: Boolean)

    enum class Answered { Installs, WrongCode, AnotherQuestion, Locked }

    /** [Problem.NotAStick] where something else answers there: the installed system has its own page at the same name. */
    fun look(lookup: Lookup = Lookup(), url: String = URL): Seen {
        val (status, text) = ask(lookup, Request.Builder().url("$url/state").header("Accept", "application/json").build())
        val json = try {
            kotlinx.serialization.json.Json.parseToJsonElement(text) as JsonObject
        } catch (e: Exception) {
            throw KiwiException(Problem.NotAStick, e)
        }
        val answer = Answer(status, json)
        val state = answer.text("state") ?: throw KiwiException(Problem.NotAStick)
        val disks = (json["disks"] as? JsonArray).orEmpty().mapNotNull { d ->
            val one = Answer(status, d as? JsonObject ?: return@mapNotNull null)
            Disk((one.json["d"] as? JsonPrimitive)?.content?.toIntOrNull() ?: return@mapNotNull null, one.text("label").orEmpty(), one.text("holds").orEmpty())
        }
        val n = answer.text("n").orEmpty()
        val asks = when (state) {
            "ask" -> Asks.Erase
            "choose" -> Asks.Choose
            "plain" -> Asks.Plain
            "checking", "installing" -> Asks.Works
            else -> Asks.Stopped
        }
        // a question without its number, or a disk without its name: nothing is asked of anybody then
        val whole = when (asks) {
            Asks.Erase -> n.isNotEmpty() && disks.size == 1 && disks.all { it.label.isNotBlank() }
            Asks.Choose -> n.isNotEmpty() && disks.isNotEmpty() && disks.all { it.label.isNotBlank() }
            Asks.Plain -> n.isNotEmpty()
            else -> true
        }
        return Seen(
            if (whole) asks else Asks.Works, n, answer.text("message").orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() },
            answer.text("details").orEmpty(), disks, installs = state == "installing", locked = status == LOCKED,
        )
    }

    /**
     * Yes to the question that was [seen], with the [code] of its screen; [disk] where several were to choose from. Asked once,
     * never by itself a second time.
     */
    fun yes(seen: Seen, code: String, disk: Disk? = null, lookup: Lookup = Lookup(), url: String = URL): Answered {
        require(seen.asks == Asks.Erase || seen.asks == Asks.Plain || seen.asks == Asks.Choose && disk in seen.disks)
        val form = FormBody.Builder().add("n", seen.n).add("code", code).apply { if (seen.asks == Asks.Choose) add("d", disk!!.number.toString()) }.build()
        val (status, _) = ask(lookup, Request.Builder().url("$url/erase").post(form).build())
        return when (status) {
            200 -> Answered.Installs
            LOCKED -> Answered.Locked
            // it does not say which of the two in a way to rely on: another question by now, or the code was wrong
            403 -> if (look(lookup, url).let { it.n != seen.n || it.asks != seen.asks }) Answered.AnotherQuestion else Answered.WrongCode
            else -> throw KiwiException(Problem.NotAStick)
        }
    }

    private fun ask(lookup: Lookup, request: Request): Pair<Int, String> {
        val client = OkHttpClient.Builder().dns(lookup).followRedirects(false).retryOnConnectionFailure(request.method == "GET")
            .connectTimeout(6, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build()
        try {
            client.newCall(request).execute().use { answer ->
                val source = answer.body.source()
                source.request(MOST + 1)
                if (source.buffer.size > MOST) throw KiwiException(Problem.NotAStick)
                return answer.code to source.readUtf8()
            }
        } catch (e: java.net.UnknownHostException) {
            throw KiwiException(Problem.StickNotFound, e)
        } catch (e: IOException) {
            throw KiwiException(Problem.NoAnswer, e)
        }
    }

    private const val LOCKED = 423
    private const val MOST = 64 * 1024L
}
