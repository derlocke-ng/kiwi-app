package io.github.derlocke_ng.kiwi.core

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.Identity
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64

/**
 * An SSH session as Kiwi has them, to a boot system ([DiskUnlock]) and to a master ([AllowOnce]): this phone's one key, the
 * other side's host key on record or nothing, the key exchange post-quantum and classic at once.
 */
internal object Ssh {
    /** The key's blob from `ssh-ed25519 AAAA…`, or null where none is on record. */
    fun blobOf(line: String): ByteArray? {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 2 || parts[0] != SshKey.ALG) return null
        return runCatching { Base64.getDecoder().decode(parts[1]) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    class Seen {
        @Volatile var key: ByteArray? = null
    }

    fun session(user: String, address: InetAddress, port: Int, socket: () -> Socket, seen: Seen, onRecord: List<ByteArray>, key: SshKey?): Session {
        val jsch = JSch()
        if (key != null) jsch.addIdentity(identityOf(key), null)
        val session = jsch.getSession(user, address.hostAddress, port)
        session.setConfig("StrictHostKeyChecking", "yes")
        // a boot system's own key is Ed25519 (dropbear's, as kiwi-server pins it), and so is a master's on record
        session.setConfig("server_host_key", SshKey.ALG)
        session.setConfig("PreferredAuthentications", "publickey")
        // the key exchange post-quantum and classic at once, and nothing else: what a LUKS password travels in
        // must not be opened later by a quantum computer that recorded it (the owner, 13 Dec 2026)
        session.setConfig("kex", HYBRID_KEX)
        // Ed25519 and X25519 by BouncyCastle, as on a phone that has neither of its own (before Android 13)
        session.setConfig("xdh", "com.jcraft.jsch.bc.XDH")
        session.setConfig(SshKey.ALG, "com.jcraft.jsch.bc.SignatureEd25519")
        session.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
        session.setHostKeyRepository(Pinned(seen, onRecord))
        session.setUserInfo(Silent)
        session.setSocketFactory(object : com.jcraft.jsch.SocketFactory {
            override fun createSocket(host: String, port: Int): Socket =
                socket().apply { connect(InetSocketAddress(address, port), CONNECT_MS); soTimeout = READ_MS }
            override fun getInputStream(s: Socket): InputStream = s.getInputStream()
            override fun getOutputStream(s: Socket): OutputStream = s.getOutputStream()
        })
        session.timeout = READ_MS
        return session
    }

    /** The keys on record, and nothing else: what the other side showed is noted either way. */
    private class Pinned(private val seen: Seen, private val onRecord: List<ByteArray>) : HostKeyRepository {
        override fun check(host: String?, key: ByteArray?): Int {
            seen.key = key
            return if (key != null && onRecord.any { it.contentEquals(key) }) HostKeyRepository.OK else HostKeyRepository.CHANGED
        }
        override fun add(hostkey: HostKey?, ui: UserInfo?) {}
        override fun remove(host: String?, type: String?) {}
        override fun remove(host: String?, type: String?, key: ByteArray?) {}
        override fun getKnownHostsRepositoryID(): String = "kiwi-unlock-kit"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    /** Nobody to ask: a key that is not on record is refused, never taken. */
    private object Silent : UserInfo {
        override fun getPassphrase(): String? = null
        override fun getPassword(): String? = null
        override fun promptPassword(message: String?): Boolean = false
        override fun promptPassphrase(message: String?): Boolean = false
        override fun promptYesNo(message: String?): Boolean = false
        override fun showMessage(message: String?) {}
    }

    private fun identityOf(key: SshKey): Identity = object : Identity {
        override fun setPassphrase(passphrase: ByteArray?): Boolean = true
        override fun getPublicKeyBlob(): ByteArray = key.blob
        override fun getSignature(data: ByteArray): ByteArray = key.sign(data)
        override fun getAlgName(): String = SshKey.ALG
        override fun getName(): String = "kiwi"
        override fun isEncrypted(): Boolean = false
        override fun clear() {}
    }

    /** ML-KEM-768 with X25519 (dropbear 2025.88), else sntrup761 with X25519 (dropbear 2022.83). */
    internal const val HYBRID_KEX = "mlkem768x25519-sha256,sntrup761x25519-sha512,sntrup761x25519-sha512@openssh.com"

    const val CONNECT_MS = 5_000
    private const val READ_MS = 20_000
}
