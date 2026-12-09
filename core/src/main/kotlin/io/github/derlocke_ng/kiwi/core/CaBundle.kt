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
 * now, and only where it keeps a certificate the phone trusts already (the overlap, Finish and
 * Undo each keep one, a CA put in place of the network's keeps none) and a CA new to it is vouched
 * for by a cross certificate the trusted CA signed. Trust is then the bundle last taken. A phone that slept through the whole overlap knows only the old CA after Finish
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

    /**
     * Whether [shown] (read over a connection checked against [trusted]) takes the place of
     * [trusted]: it keeps a certificate trusted now, and each CA in it that is new is vouched for
     * by a cross certificate in [vouched] that a CA trusted now signed, for its very name and key.
     * So the server's own certificate alone can bring in no CA: the old CA's key must have signed.
     */
    fun takes(trusted: String, shown: String, vouched: List<X509Certificate>): Boolean {
        if (shown.trim() == trusted.trim()) return false
        val now = certificates(trusted) ?: return false
        val next = certificates(shown) ?: return false
        fun known(c: X509Certificate) = now.any { it.encoded.contentEquals(c.encoded) }
        if (next.none(::known)) return false
        return next.filterNot(::known).all { n ->
            vouched.any { x ->
                x.basicConstraints >= 0 && x.subjectX500Principal == n.subjectX500Principal && x.publicKey == n.publicKey &&
                    now.any { ca -> ca.subjectX500Principal == x.issuerX500Principal && runCatching { x.verify(ca.publicKey) }.isSuccess }
            }
        }
    }

    /**
     * Ask [api] (checked against [trusted]) for the network's CA: the bundle to trust from now on,
     * or null where it stays as it is (or the answer is none to take).
     */
    fun fresh(api: ControlApi, trusted: String): String? {
        val answer = api.call("GET", "/api/ca")
        val shown = answer.text("ca") ?: return null
        return shown.takeIf { answer.status == 200 && takes(trusted, it, api.vouched()) }
    }
}
