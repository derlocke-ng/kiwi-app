package io.github.derlocke_ng.kiwi.unlock

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.derlocke_ng.kiwi.core.Beside
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import javax.net.SocketFactory

/** The Wi-Fi (or cable) under any VPN, or null. */
fun lanNetwork(context: Context): Network? {
    val networks = context.getSystemService(ConnectivityManager::class.java) ?: return null
    @Suppress("DEPRECATION")
    return networks.allNetworks.firstOrNull { n ->
        networks.getNetworkCapabilities(n)?.let {
            !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                (it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        } == true
    }
}

/**
 * Sockets for the control node's connections: one to its LAN address ([Beside], kiwi-server 711) is bound to
 * the Wi-Fi, past a VPN that may carry the LAN's own range too (a full tunnel does); any other goes as the
 * phone routes it.
 */
class LanSockets(private val context: Context, private val beside: Beside) : SocketFactory() {
    override fun createSocket(): Socket = object : Socket() {
        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            if (beside.has((endpoint as? InetSocketAddress)?.address)) {
                lanNetwork(context)?.let { runCatching { it.bindSocket(this) } }
            }
            super.connect(endpoint, timeout)
        }
    }

    override fun createSocket(host: String, port: Int): Socket = createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(host: String, port: Int, local: InetAddress?, localPort: Int): Socket =
        createSocket().apply { bind(InetSocketAddress(local, localPort)); connect(InetSocketAddress(host, port)) }

    override fun createSocket(address: InetAddress, port: Int): Socket = createSocket().apply { connect(InetSocketAddress(address, port)) }

    override fun createSocket(address: InetAddress, port: Int, local: InetAddress?, localPort: Int): Socket =
        createSocket().apply { bind(InetSocketAddress(local, localPort)); connect(InetSocketAddress(address, port)) }
}
