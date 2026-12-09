package io.github.derlocke_ng.kiwi.core

import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * The network's CA as it changes when kiwi-server rotates it (pull request 591): for a day or
 * more `GET /api/ca` shows a bundle, the new CA's certificate first, then the old one; after
 * Finish the new one alone; after Undo the old one alone. Meanwhile each machine's chain carries
 * a cross certificate, by which the old CA vouches for the new one, so a phone that knows only
 * the old CA still reaches everything and can learn the new one.
 *
 * The phone takes what `/api/ca` shows only over a connection checked against the CA it trusts
 * now, and only where it keeps a certificate the phone trusts already: the overlap, Finish and
 * Undo each keep one, a CA put in place of the network's keeps none. Trust is then the bundle
 * last taken. A phone that slept through the whole overlap knows only the old CA after Finish
 * and joins again.
 */
object CaBundle {
    /** At most this many certificates in a bundle (two during a rotation). */
    private const val MOST = 4

    /** The CA certificates of a bundle; null where it is none, or holds anything but CA certificates. */
    fun certificates(pem: String): List<X509Certificate>? = try {
        CertificateFactory.getInstance("X.509").generateCertificates(ByteArrayInputStream(pem.toByteArray()))
            .map { it as X509Certificate }
            .takeIf { it.isNotEmpty() && it.size <= MOST && it.all { c -> c.basicConstraints >= 0 } }
    } catch (e: Exception) {
        null
    }

    /** Whether [shown] (read over a connection checked against [trusted]) takes the place of [trusted]. */
    fun takes(trusted: String, shown: String): Boolean {
        if (shown.trim() == trusted.trim()) return false
        val now = certificates(trusted) ?: return false
        val next = certificates(shown) ?: return false
        return next.any { n -> now.any { it.encoded.contentEquals(n.encoded) } }
    }

    /**
     * Ask [api] (checked against [trusted]) for the network's CA: the bundle to trust from now on,
     * or null where it stays as it is (or the answer is none to take).
     */
    fun fresh(api: ControlApi, trusted: String): String? {
        val answer = api.call("GET", "/api/ca")
        val shown = answer.text("ca") ?: return null
        return shown.takeIf { answer.status == 200 && takes(trusted, it) }
    }
}
