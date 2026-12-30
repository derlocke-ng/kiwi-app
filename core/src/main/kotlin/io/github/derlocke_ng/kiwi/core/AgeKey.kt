package io.github.derlocke_ng.kiwi.core

import kage.Age
import kage.Identity
import kage.crypto.mlkem.MlKem768X25519Identity
import kage.crypto.x25519.X25519Identity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * This phone's age identity: the secret half opens what the control node sends it. Of the
 * store's kind: classic (X25519) or combined (ML-KEM-768 with X25519, age 1.3), since age
 * encrypts for one kind only and a store takes keys of its own kind.
 */
class AgeKey private constructor(
    private val identity: Identity,
    /** `AGE-SECRET-KEY-1…` or `AGE-SECRET-KEY-PQ-1…`: rests only wrapped, and leaves the phone in one case: [CredentialReset] with the secret store closed. */
    val secret: String,
    /** `age1…` or `age1pq1…`: what the control node keeps. */
    val public: String,
) {
    /** A combined key (post-quantum), as a store moved to combined keys takes. */
    val combined: Boolean get() = public.startsWith(PQ_PUBLIC)

    fun open(blob: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        try {
            Age.decryptStream(listOf(identity), ByteArrayInputStream(blob), out)
        } catch (e: Exception) {
            throw KiwiException(Problem.WrongKey, e)
        }
        return out.toByteArray()
    }

    override fun toString(): String = "AgeKey(${if (combined) "combined" else "classic"})"

    companion object {
        private const val PQ_PUBLIC = "age1pq1"
        private const val PQ_SECRET = "AGE-SECRET-KEY-PQ-1"

        /** A new key; [combined] for a store whose keys are combined (`pq` in `GET /api/ca`). */
        fun new(combined: Boolean = false): AgeKey =
            if (combined) of(MlKem768X25519Identity.new()) else of(X25519Identity.new())

        fun of(secret: String): AgeKey = try {
            val s = secret.trim()
            if (s.uppercase().startsWith(PQ_SECRET)) of(MlKem768X25519Identity.decode(s)) else of(X25519Identity.decode(s))
        } catch (e: KiwiException) {
            throw e
        } catch (e: Exception) {
            throw KiwiException(Problem.WrongKey, e)
        }

        private fun of(id: X25519Identity) = AgeKey(id, id.encodeToString(), id.recipient().encodeToString())
        private fun of(id: MlKem768X25519Identity) = AgeKey(id, id.encodeToString(), id.recipient().encodeToString())
    }
}
