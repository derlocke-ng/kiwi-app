package io.github.derlocke_ng.kiwi.core

import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.NameConstraints
import org.bouncycastle.asn1.x509.PKIXNameConstraintValidator
import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate

/**
 * A chain that ends in a cross certificate, as every machine sends it while the network's CA is rotated: the CA trusted now
 * vouches for the new one, and only for names of the network's domain. kiwi-server before 2.446 writes it as ".papaya.home",
 * and Android's own check refuses every name under a domain written with the dot, as Java 17.0.9 and 21.0.1 do (21.0.13
 * takes it): Kiwi would lose its network the moment a rotation begins. Tried on Android 16, 27 Dec 2026: with the dot
 * refused, the same certificate without it taken. So the cross certificate is checked here,
 * by the same rules, and the certificates under it by the phone's own check, with it as their anchor.
 */
internal object CrossPath {
    private const val NAME_CONSTRAINTS = "2.5.29.30"
    private const val ALTERNATIVE_NAMES = "2.5.29.17"
    private const val SIGNS_CERTIFICATES = 5

    /** What a cross certificate may say as critical: basicConstraints, keyUsage, nameConstraints. Anything else is not understood. */
    private val KNOWN = setOf("2.5.29.19", "2.5.29.15", NAME_CONSTRAINTS)

    /** Whether [chain] (the server's certificate first, the cross certificate last) is good by one of [cas]. */
    fun holds(chain: List<X509Certificate>, cas: List<X509Certificate>): Boolean = runCatching {
        val cross = chain.last()
        val under = chain.dropLast(1)
        if (under.isEmpty() || cas.none { it.subjectX500Principal == cross.issuerX500Principal && runCatching { cross.verify(it.publicKey) }.isSuccess }) return false
        // it may sign certificates, and as many CAs under it as there are
        if (cross.basicConstraints < under.size - 1 || cross.keyUsage?.get(SIGNS_CERTIFICATES) == false) return false
        cross.checkValidity()
        if (!KNOWN.containsAll(cross.criticalExtensionOIDs.orEmpty())) return false
        if (under.none { it.getExtensionValue(ALTERNATIVE_NAMES) != null } || !under.all { named(it, cross) }) return false
        val rules = PKIXParameters(setOf(TrustAnchor(cross, null))).apply { isRevocationEnabled = false }
        CertPathValidator.getInstance("PKIX").validate(CertificateFactory.getInstance("X.509").generateCertPath(under), rules)
        true
    }.getOrDefault(false)

    /** Whether every name of [cert] is one that [cross] may vouch for. */
    private fun named(cert: X509Certificate, cross: X509Certificate): Boolean {
        val said = NameConstraints.getInstance(inside(cross, NAME_CONSTRAINTS) ?: return true)
        val rule = PKIXNameConstraintValidator()
        said.permittedSubtrees?.let(rule::intersectPermittedSubtree)
        said.excludedSubtrees?.forEach(rule::addExcludedSubtree)
        return runCatching {
            val who = X500Name.getInstance(cert.subjectX500Principal.encoded)
            rule.checkPermittedDN(who)
            rule.checkExcludedDN(who)
            inside(cert, ALTERNATIVE_NAMES)?.let { GeneralNames.getInstance(it).names }?.forEach {
                rule.checkPermitted(it)
                rule.checkExcluded(it)
            }
        }.isSuccess
    }

    private fun inside(cert: X509Certificate, oid: String): ByteArray? =
        cert.getExtensionValue(oid)?.let { ASN1OctetString.getInstance(it).octets }
}
