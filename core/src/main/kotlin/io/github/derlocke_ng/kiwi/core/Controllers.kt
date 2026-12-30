package io.github.derlocke_ng.kiwi.core

/**
 * A computer that manages the network, as the control page's Controllers lists it: [words] the
 * page's note ("your recovery key, on paper"), [me] the one asking, [removable] whether Remove is offered.
 */
data class ControllerRow(val name: String, val words: String, val me: Boolean, val removable: Boolean)

/** An unlock ring's keys being replaced, as the page's lost-or-stolen card says it: [last] a date-time, or null. */
data class RingRotation(val name: String, val pending: List<String>, val underWay: Boolean, val last: String?)

/**
 * How far the keys are replaced (the page's `rot`): machines still on the old SSH keys, on the
 * old secrets, and each ring's; when each was last replaced. Names and times only.
 */
data class Rotation(
    val pending: List<String>,
    val last: String?,
    val seedPending: List<String>,
    val seedLast: String?,
    val rings: List<RingRotation>,
    /** The network's CA (kiwi-server 591); null where it has none, or the control node is older. */
    val ca: CaRotation? = null,
    /** The masters whose WireGuard key the network data keeps (kiwi-server 591). */
    val wireguard: List<WireRotation> = emptyList(),
) {
    /** What is under way besides the machines still on old keys: "CA certificate", "WireGuard key of M" (the page's words). */
    val underWay: List<String>
        get() = listOfNotNull("CA certificate".takeIf { ca?.underWay == true }) +
            wireguard.filter { it.begun != null }.map { "WireGuard key of ${it.name}" }
}

/** Who a step waits for, and why. */
data class Waiting(val name: String, val why: String)

/**
 * A master's WireGuard key was not switched: [waits] have not fetched the new config yet and would be cut off from the VPN
 * until they have it (kiwi-server's 400 with the reason `switch-waits`). Asked for with `at` [ANYWAY] it is done all the same.
 */
class SwitchWaits(said: String, val waits: List<Waiting>) : TurnedDown(said) {
    companion object {
        const val ANYWAY = "switch-anyway"

        /** [answer] as such a refusal; null for any other, whose own words are shown. */
        fun of(answer: Answer): SwitchWaits? {
            if (answer.status != 400 || answer.text("reason") != "switch-waits") return null
            return waitsOf(answer.json).takeIf { it.isNotEmpty() }?.let { SwitchWaits(answer.text("error").orEmpty(), it) }
        }
    }
}

private fun waitsOf(j: kotlinx.serialization.json.JsonObject, key: String = "waits") = j.objects(key).mapNotNull { w ->
    w.text("name")?.takeIf { it.isNotEmpty() }?.let { Waiting(it, w.text("why").orEmpty()) }
}

/**
 * The network's CA as Rotate keys shows it: its [kind] (rsa4096, ecdsa-p384, ecdsa-p256,
 * ed25519), when it was [last] rotated; while [underWay] since [begun], who Finish [waits] for, or
 * when the control node finishes by itself ([finishesWords]).
 */
data class CaRotation(
    val kind: String,
    val last: String?,
    val underWay: Boolean,
    val begun: String?,
    val waits: List<Waiting>,
    val finishesWords: String,
)

/**
 * A master's WireGuard key: announced ([begun]), [switched], and who each step waits for, or when
 * the control node takes it by itself ([window]: its maintenance window, in words); the [devices]
 * with only a WireGuard app, which need a new config.
 */
data class WireRotation(
    val name: String,
    val last: String?,
    val begun: String?,
    val switched: String?,
    val switchWaits: List<Waiting>,
    val window: String,
    val switchesWords: String,
    val waits: List<Waiting>,
    val finishesWords: String,
    val devices: List<String>,
)

/**
 * The page's Controllers: the computers, and how far a replacing of keys has come (null: an older control node). [own]: only the
 * devices of the person who asks, who is no admin.
 */
data class ControllersView(
    val rows: List<ControllerRow>, val rotation: Rotation?, val own: Boolean = false,
    /** The removed ones whose key is still in a boot system, as it stands now (kiwi-server 2.453); null: an older one does not say. */
    val left: List<KeyLeft>? = null,
)

/** A removed controller [name] whose key is still in the boot systems of [machines]: it goes out when they are back. */
data class KeyLeft(val name: String, val machines: List<String>)

/** One removed: who is left, and what is not done yet in the control node's words ("Its key is still in node1's boot system."). */
data class ControllerGone(val rows: List<ControllerRow>, val warning: String?, val left: List<KeyLeft>? = null)

object Controllers {
    /** `GET /api/controllers` (kiwi-server pull requests 558 and 559 and newer). */
    fun read(api: ControlApi): ControllersView {
        val j = answered(api.call("GET", "/api/controllers"))
        val rot = j["rotation"] as? kotlinx.serialization.json.JsonObject
        return ControllersView(
            rows(j),
            rot?.let { r ->
                Rotation(
                    pending = r.texts("pending"),
                    last = r.text("last")?.takeIf { it.isNotEmpty() },
                    seedPending = r.texts("seed_pending"),
                    seedLast = r.text("seed_last")?.takeIf { it.isNotEmpty() },
                    rings = r.objects("rings").mapNotNull { g ->
                        val name = g.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        RingRotation(name, g.texts("pending"), g.flag("under_way"), g.text("last")?.takeIf { it.isNotEmpty() })
                    },
                    ca = (r["ca"] as? kotlinx.serialization.json.JsonObject)?.let { c ->
                        CaRotation(
                            kind = c.text("kind").orEmpty(),
                            last = c.text("last")?.takeIf { it.isNotEmpty() },
                            underWay = c.flag("under_way"),
                            begun = c.text("begun")?.takeIf { it.isNotEmpty() },
                            waits = waitsOf(c),
                            finishesWords = c.text("finishes_words").orEmpty(),
                        )
                    },
                    wireguard = r.objects("wireguard").mapNotNull { w ->
                        val name = w.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        WireRotation(
                            name = name,
                            last = w.text("last")?.takeIf { it.isNotEmpty() },
                            begun = w.text("begun")?.takeIf { it.isNotEmpty() },
                            switched = w.text("switched")?.takeIf { it.isNotEmpty() },
                            switchWaits = waitsOf(w, "switch_waits"),
                            window = w.text("window").orEmpty(),
                            switchesWords = w.text("switches_words").orEmpty(),
                            waits = waitsOf(w),
                            finishesWords = w.text("finishes_words").orEmpty(),
                            devices = w.texts("devices"),
                        )
                    },
                )
            },
            own = j.flag("own"),
            left = left(j),
        )
    }

    /**
     * `DELETE /api/controllers/{name}`: it gets nothing new from then on, as the page's Remove.
     * Never this phone itself: the control node refuses that too. Returns the list after.
     */
    fun remove(api: ControlApi, name: String): ControllerGone {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val j = answered(api.call("DELETE", "/api/controllers/$name"))
        return ControllerGone(rows(j), j.text("warning")?.takeIf { it.isNotEmpty() }, left(j))
    }

    /** The CA's kinds, as the page offers them: (key, name, one line). */
    val CA_KINDS = listOf(
        Triple("rsa4096", "RSA-4096", "The default: every browser and phone takes it"),
        Triple("ecdsa-p384", "ECDSA P-384", "Smaller and faster; browsers and Android take it"),
        Triple("ecdsa-p256", "ECDSA P-256", "As P-384, shorter"),
        Triple("ed25519", "Ed25519", "No browser takes it: for curl and the network's own tools only"),
    )

    private fun left(j: kotlinx.serialization.json.JsonObject): List<KeyLeft>? = if ("unlock_keys_left" !in j) null else j.objects("unlock_keys_left").mapNotNull { k ->
        k.text("controller")?.takeIf { it.isNotEmpty() }?.let { KeyLeft(it, k.texts("machines")) }
    }

    private fun rows(j: kotlinx.serialization.json.JsonObject) = j.objects("controllers").mapNotNull { c ->
        val name = c.text("name")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        ControllerRow(name, c.text("words").orEmpty(), c.flag("me"), c.flag("removable"))
    }

    private fun answered(answer: Answer) = when (answer.status) {
        200 -> answer.json
        // (a sentence is a refusal of this one thing; an ended login says a word at most)
        401, 403 -> throw answer.text("error")?.takeIf { answer.status == 403 && ' ' in it.trim() }?.let { KiwiException(Problem.Refused, said = it) } ?: KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
