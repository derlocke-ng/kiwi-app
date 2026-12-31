package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Base64

/**
 * The closed secret store opened by an admin's own phone with one tap (kiwi-server 670), where the network's admins have accounts
 * and there is no network password: the control node hands out its opening key encrypted to this phone's key, the phone opens it
 * and sends that one thing back, good for one opening. The phone's own key never leaves it.
 */
object StoreTap {
    enum class Way {
        /** This phone's key opens it. */
        Key,

        /** The network password does, as ever. */
        Password,

        /** Neither, from here: an admin's own device has to. */
        Others,
    }

    /** What opens the store from here. An older control node knows the password only. */
    fun way(api: ControlApi): Way {
        val answer = try {
            api.call("GET", "/api/store/open")
        } catch (e: KiwiException) {
            // (somebody whose role does not open it: the password does all the same where the network has one)
            if (!e.problem.ofRole) throw e
            null
        }
        if (answer != null && answer.status == 200 && !answer.text("blob").isNullOrEmpty()) return Way.Key
        if (answer != null && answer.status != 403) return Way.Password
        val me = runCatching { api.call("GET", "/api/me") }.getOrNull()
        val taken = ((me?.json?.get("password") as? JsonObject)?.get("taken") as? JsonPrimitive)?.content
        return if (taken == "false") Way.Others else Way.Password
    }

    /** The store's id, as joining asks for it: a phone that made or restored its network joined by no invite, and kept none. */
    fun idOf(api: ControlApi): String {
        val answer = api.call("GET", "/api/ca")
        return answer.text("store")?.takeIf { answer.status == 200 && it.isNotEmpty() } ?: throw KiwiException(Problem.BadAnswer)
    }

    /** Only ever after a person's tap. [store]: the store this phone joined; what is meant for another purpose or network is not answered. */
    fun open(api: ControlApi, store: String, key: AgeKey) {
        val answer = api.call("GET", "/api/store/open")
        if (answer.status != 200) throw KiwiException(Problem.Refused, said = answer.text("error"))
        val gen = answer.text("gen").orEmpty()
        val blob = try {
            Base64.getDecoder().decode(answer.text("blob").orEmpty())
        } catch (e: IllegalArgumentException) {
            throw KiwiException(Problem.BadAnswer, e)
        }
        val lines = key.open(blob).decodeToString().trimEnd('\n').split('\n')
        if (lines.size != 4 || lines[0] != "kiwi-store-open" || lines[1] != store || lines[2] != gen || !GEN.matches(gen) || !KEY.matches(lines[3])) {
            throw KiwiException(Problem.BadAnswer)
        }
        val opened = api.call("POST", "/api/store/open", jsonOf("gen" to gen, "key" to lines[3]), readSeconds = 60, once = true)
        if (opened.status !in 200..299) throw KiwiException(Problem.Refused, said = opened.text("error"))
    }

    private val GEN = Regex("[0-9a-f]{32}")
    private val KEY = Regex("[0-9a-f]{64}")
}
