package io.github.derlocke_ng.kiwi.vpn

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.net.Inet6Address
import java.net.InetAddress

/**
 * One ping, as Android lets any app send it. Not `InetAddress.isReachable`: where no answer comes that knocks at a TCP
 * port as well and takes the refusal for an answer, so a master that is about to stop, and says so by not answering
 * pings, counted as there (seen in the emulator, 22 Dec 2026).
 */
internal object Ping {
    /** [bytes]: what the ping carries besides its head; many of them show that big packets pass. */
    fun answers(address: String, timeout: Int = 1_000, bytes: Int = 0): Boolean {
        val to = InetAddress.getByName(address)
        val six = to is Inet6Address
        val socket = try {
            Os.socket(if (six) OsConstants.AF_INET6 else OsConstants.AF_INET, OsConstants.SOCK_DGRAM, if (six) OsConstants.IPPROTO_ICMPV6 else OsConstants.IPPROTO_ICMP)
        } catch (e: ErrnoException) {
            // a phone that lets no app ping: nothing is known, so nothing is asked either
            return true
        }
        return try {
            // the system fills in the number and the sum of an echo request
            val request = byteArrayOf((if (six) 128 else 8).toByte(), 0, 0, 0, 0, 0, 0, 1) + ByteArray(bytes)
            Os.sendto(socket, request, 0, request.size, 0, to, 0)
            val wait = StructPollfd().apply { fd = socket; events = OsConstants.POLLIN.toShort() }
            if (Os.poll(arrayOf(wait), timeout) <= 0) return false
            val answer = ByteArray(64 + bytes)
            Os.read(socket, answer, 0, answer.size) >= 8 && answer[0] == (if (six) 129 else 0).toByte()
        } catch (e: ErrnoException) {
            false
        } finally {
            runCatching { Os.close(socket) }
        }
    }
}
