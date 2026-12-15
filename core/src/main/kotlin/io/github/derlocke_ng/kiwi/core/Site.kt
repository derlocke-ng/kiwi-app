package io.github.derlocke_ng.kiwi.core

import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/** Where the phone is, as far as its VPN cares. */
enum class Where {
    /** On no network at all. */
    Nowhere,

    /** On mobile data. */
    Mobile,

    /** On the Wi-Fi (or cable) of one of the network's sites: its machines are reached directly. */
    Site,

    /** On any other Wi-Fi. */
    Elsewhere,
}

/**
 * The network a VPN leads into, to know its sites by: a name of it that a site's name server
 * answers with an address at the site (the control page's, the status page's), and its CA.
 * Nothing here is secret.
 */
data class Home(val name: String, val caPem: String, val domain: String = "")

/**
 * The VPN on by itself (kiwi-server, docs/design/phone-vpn.md): on on mobile data and on any
 * Wi-Fi that is not one of the network's sites, off at a site.
 */
object ByItself {
    /**
     * Whether the VPN is wanted [where] the phone is; null where there is no network: it stays as it is.
     * [held]: at a site too, for a page open now that the site's own network may not open.
     */
    fun wanted(where: Where, held: Boolean = false): Boolean? = when (where) {
        Where.Mobile, Where.Elsewhere -> true
        Where.Site -> held
        Where.Nowhere -> null
    }
}

object Site {
    /**
     * Whether the Wi-Fi the phone is on is one of the network's sites: a machine of the fleet
     * answers there, at an address inside that Wi-Fi, with a certificate the fleet's CA signed
     * for [Home.name], or for any name of the network's [Home.domain]: a site without the
     * control node has its own machines (its name server is often one). Whoever runs a Wi-Fi can make its name server say
     * anything; a certificate of the fleet's CA they cannot make. They can relay one, though: a
     * router that passes 443 on to a machine of the network it can reach talks the VPN off
     * (kiwi-server's docs/design/phone-vpn.md says the limit).
     *
     * Where to look: what the Wi-Fi's own name servers ([servers]) say for the name, those
     * servers themselves and the Wi-Fi's [gateways] (a site's name server and its router are
     * often machines of the network). Every socket comes from [socket] and [bind], which tie
     * it to the Wi-Fi: the question must not travel through the VPN it is about.
     */
    fun isHere(
        home: Home,
        servers: List<InetAddress>,
        gateways: List<InetAddress>,
        socket: () -> Socket = { Socket() },
        bind: (DatagramSocket) -> Unit = {},
        port: Int = 443,
        ask: (name: String, server: InetAddress) -> List<InetAddress> = { name, server -> DnsQuery.addresses(name, server, bind = bind) },
        inside: (InetAddress) -> Boolean = { it.isInside() },
    ): Boolean {
        val asking = Executors.newCachedThreadPool { work -> Thread(work, "kiwi-site").apply { isDaemon = true } }
        try {
            val said = asking.invokeAll(servers.map { server -> Callable { ask(home.name, server) } }, ASK_MS, TimeUnit.MILLISECONDS)
                .flatMap { runCatching { it.get() }.getOrDefault(emptyList()) }
            val places = (said + servers + gateways).filter(inside).distinct().take(MAX_PLACES)
            val answers = asking.invokeAll(places.map { place -> Callable { answers(home, place, port, socket) } }, ANSWER_MS, TimeUnit.MILLISECONDS)
            return answers.any { runCatching { it.get() }.getOrDefault(false) }
        } finally {
            asking.shutdownNow()
        }
    }

    /** Whether a machine at [place] shows a certificate of the fleet's CA for the network's name. */
    private fun answers(home: Home, place: InetAddress, port: Int, socket: () -> Socket): Boolean {
        val plain = socket()
        try {
            plain.connect(InetSocketAddress(place, port), CONNECT_MS)
            plain.soTimeout = CONNECT_MS
            // anyone may answer; what counts is the certificate, checked against the CA and the name below
            val tls = anyone.socketFactory.createSocket(plain, home.name, port, true) as SSLSocket
            tls.startHandshake()
            // the whole chain: during a rotation of the CA the old one vouches for the new by a cross certificate in it
            val chain = tls.session.peerCertificates.mapNotNull { it as? X509Certificate }
            val shown = chain.firstOrNull() ?: return false
            if (isOfFleet(home.caPem, chain, home.name)) return true
            val domain = home.domain.lowercase().trim('.')
            return domain.isNotEmpty() && namesOf(shown).any { it.endsWith(".$domain") && isOfFleet(home.caPem, chain, it) }
        } catch (e: Exception) {
            return false
        } finally {
            runCatching { plain.close() }
        }
    }

    private val anyone: SSLContext by lazy {
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }
    }

    private const val ASK_MS = 4000L
    private const val ANSWER_MS = 6000L
    private const val CONNECT_MS = 2500
    private const val MAX_PLACES = 6
}
