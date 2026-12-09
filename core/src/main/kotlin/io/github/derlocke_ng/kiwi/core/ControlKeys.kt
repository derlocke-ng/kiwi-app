package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The network's SSH CA, as Controllers shows it: made or not, its fingerprint. */
data class SshCa(val made: Boolean, val fingerprint: String)

/** A certificate that lets an SSH key in on every machine for [days] days: shown, never kept. */
class SshCertificate(val certificate: String, val days: Int) {
    override fun toString(): String = "SshCertificate($days days)"
}

/**
 * Controllers' forms as JSON (kiwi-server 585): the control page password, the SSH CA, and Close
 * the secret store now. The control node checks every value and says what is wrong in its words.
 */
object ControlKeys {
    /** The control page's password: [old], then the [new] one (12 characters or more, checked there). Neither is kept. */
    fun changePassword(api: ControlApi, old: String, new: String, again: String) {
        // the control node changes it after the running job: an apply may take a while
        answered(api.call("POST", "/api/control/password", jsonOf("old" to old, "new" to new, "again" to again), readSeconds = WAITS))
    }

    fun sshCa(api: ControlApi): SshCa = ca(answered(api.call("GET", "/api/sshca")))

    /** Create the network's SSH CA: each machine takes it at its next apply. */
    fun createSshCa(api: ControlApi): SshCa = ca(answered(api.call("POST", "/api/sshca", JsonObject(emptyMap()), readSeconds = WAITS)))

    /** Sign [publicKey] (one line of a .pub file) for [days] days, 1 to 365. */
    fun signSshKey(api: ControlApi, publicKey: String, days: Int): SshCertificate {
        if (days !in 1..365) throw KiwiException(Problem.Refused, said = "days: a whole number from 1 to 365")
        val j = answered(api.call("POST", "/api/sshca/sign", JsonObject(mapOf("public_key" to JsonPrimitive(publicKey.trim()), "days" to JsonPrimitive(days)))))
        val cert = j.text("certificate").orEmpty().trim()
        if (!Regex("[a-z0-9@.-]+-cert-v01@openssh\\.com \\S+.*").matches(cert)) throw KiwiException(Problem.BadAnswer)
        return SshCertificate(cert, (j["days"] as? JsonPrimitive)?.content?.toIntOrNull() ?: days)
    }

    /** Close the secret store now: nothing is checked or done by itself until the next login on the page. */
    fun closeStore(api: ControlApi) {
        answered(api.call("POST", "/api/store/close", JsonObject(emptyMap()), readSeconds = WAITS))
    }

    /**
     * How long an answer that comes after the running job is waited for: two minutes, then the
     * app says it may still go through (the control node waits for the job however long it takes).
     */
    private const val WAITS = 120L

    private fun ca(j: JsonObject) = SshCa(j.flag("made"), j.text("fingerprint").orEmpty())

    private fun answered(answer: Answer): JsonObject = when (answer.status) {
        200 -> answer.json
        401, 403 -> throw KiwiException(Problem.LoggedOut)
        404, 405 -> if (answer.text("error") == null) throw KiwiException(Problem.OldControlNode) else throw KiwiException(Problem.Refused, said = answer.text("error"))
        else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
    }
}
