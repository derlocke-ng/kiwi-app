package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64

/** A way to open this phone's key. The owner chooses which are set; any one of them opens it. */
enum class Lock {
    /** A password of the owner's, asked for by the app. */
    Password,

    /** Fingerprint or face alone: the phone's PIN does not open it. */
    Biometric,

    /** The phone's screen lock: PIN, pattern or password, or fingerprint or face. */
    ScreenLock,
}

/**
 * What guards the key on the phone, one key of its own per [Lock]. On Android these are
 * Keystore keys that never leave the phone:
 * - [Lock.Password]: works at any time. It only ties the password's box to this phone, so the
 *   password cannot be guessed at on a copy of the file.
 * - [Lock.Biometric], [Lock.ScreenLock]: work only shortly after the owner was asked;
 *   [open] throws [Problem.Locked] until then.
 */
interface Vault {
    /** Whether the phone can guard a key this way now. */
    fun can(lock: Lock): Boolean

    fun wrap(lock: Lock, plain: ByteArray): ByteArray

    fun open(lock: Lock, wrapped: ByteArray): ByteArray

    fun forget(lock: Lock)

    /**
     * Wrap beside what is wrapped already, by the same Keystore key: both stay openable (a rekey
     * keeps the key of before and the new one until the control node says which holds).
     */
    fun wrapBeside(lock: Lock, plain: ByteArray): ByteArray = wrap(lock, plain)
}

/** A rekey asked of the control node whose end is not known here yet: its [id] and this phone's new key's public half. */
data class PendingRekey(val id: String, val public: String)

/**
 * This phone as a controller, as it rests in [file]: the membership and the key, wrapped once
 * for every lock that is set. Every call blocks.
 */
/** One change of the kept file at a time in the whole app: the session and the background look each have a Phone. */
private val WRITING = Any()

class Phone(private val file: File, private val vault: Vault, private val lookup: Lookup = Lookup()) {
    private class Kept(val membership: Membership, val locks: Map<Lock, ByteArray>, val rekey: Rekeying? = null)

    /** The new key while a rekey is asked: wrapped beside the old one, under each lock it could be wrapped under. */
    private class Rekeying(val id: String, val public: String, val locks: Map<Lock, ByteArray>)

    /** The fleet this phone joined, or null. */
    fun membership(): Membership? = read()?.membership

    /** Something is kept and cannot be read now: no phone that never joined. */
    fun unread(): Boolean = file.isFile && read() == null

    /** A rekey whose end is not known here yet. */
    fun pendingRekey(): PendingRekey? = read()?.rekey?.let { PendingRekey(it.id, it.public) }

    /**
     * Note a rekey before it is asked: [key], the new one, wrapped beside the old one under every
     * lock set, the password's with [password] (Kiwi's own, checked). [Problem.WrongPassword]
     * when the password's lock is set and it does not open the key of now. Returns the locks.
     */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun rekeyBegin(id: String, key: AgeKey, password: String?): Set<Lock> {
        return synchronized(WRITING) {
            val kept = read() ?: throw KiwiException(Problem.KeyLost)
            if (kept.rekey != null) throw KiwiException(Problem.Refused)
            val secret = key.secret.toByteArray()
            // under every lock that is set: the password's needs the password (checked: it opens the key of now)
            val locks = kept.locks.keys.associateWith { lock ->
                if (lock != Lock.Password) {
                    vault.wrapBeside(lock, secret)
                } else {
                    if (password == null || runCatching { open(Lock.Password, password) }.isFailure) throw KiwiException(Problem.WrongPassword)
                    vault.wrapBeside(lock, PasswordBox.seal(password, secret))
                }
            }
            write(Kept(kept.membership, kept.locks, Rekeying(id, key.public, locks)))
            return locks.keys
        }
    }

    /** The locks the new key of a rekey asked has. */
    fun rekeyLocks(): Set<Lock> = read()?.rekey?.locks?.keys.orEmpty()

    /** The new key of a rekey asked, opened by [lock]: to log in with when the control node knows only that one. */
    fun openRekeyed(lock: Lock, password: String? = null): AgeKey {
        val wrapped = read()?.rekey?.locks?.get(lock) ?: throw KiwiException(Problem.KeyLost)
        val plain = vault.open(lock, wrapped)
        return AgeKey.of((if (lock == Lock.Password) PasswordBox.open(password.orEmpty(), plain) else plain).decodeToString())
    }

    /** The control node said: [done], the new key holds and the old one goes; else the old one stays. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun rekeyEnded(done: Boolean) {
        synchronized(WRITING) {
            val kept = read() ?: return
            val r = kept.rekey ?: return
            // the new key's locks are every one set (rekeyBegin, and none changes while it waits): never none
            write(Kept(kept.membership, if (done && r.locks.isNotEmpty()) r.locks else kept.locks))
        }
    }

    /** The ways to unlock that are set. */
    fun locks(): Set<Lock> = read()?.locks?.keys.orEmpty()

    /**
     * Join with an invite link. With a [password] the key rests under it, without one under the
     * screen lock. The key is made and wrapped before anything is sent, and kept only once the
     * control node took it.
     */
    fun join(link: String, name: String, password: String? = null): Pair<Membership, AgeKey> {
        val joining = prepareJoin(link, name, password)
        return finishJoin(joining) to joining.key
    }

    /**
     * A join under way: its key made and wrapped, the network's CA checked against the invite;
     * nothing sent yet. The same one is used for every try, so that a try whose answer was lost
     * can be told by the key the control node then knows. In memory only.
     */
    class Joining internal constructor(
        internal val invite: Invite,
        internal val fleet: Fleet,
        internal val name: String,
        val key: AgeKey,
        internal val lock: Lock,
        internal val wrapped: ByteArray,
    ) {
        /** What a device that is in shows for this key: shown before the join is sent, and while it waits. */
        val fingerprint: String = Fingerprint.of(key.public)

        override fun toString(): String = "Joining($name)"
    }

    fun prepareJoin(link: String, name: String, password: String? = null): Joining {
        val invite = Invite.parse(link)
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val lock = if (password.isNullOrEmpty()) Lock.ScreenLock else Lock.Password
        check(lock, password)
        val fleet = Controller.fleetOf(invite, lookup)
        val key = AgeKey.new(combined = fleet.combined)
        return Joining(invite, fleet, name, key, lock, wrap(lock, key, password))
    }

    /**
     * Send the join and keep the membership. A try whose answer was lost (no answer, or refused
     * because the code was used: by that very try) is joined all the same where the control node
     * knows this key: its challenge opens with it, under the name asked or the one it gave instead.
     */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun finishJoin(j: Joining): Membership = finishAsked(j).membership

    /**
     * As [finishJoin], and whether the new controller waits for a yes (kiwi-server 953). It is kept at once: the key
     * then outlives Kiwi stopping while it waits, and [forget] drops it where the join is refused.
     */
    fun finishAsked(j: Joining): Joined {
        return synchronized(WRITING) {
            val mine = j.fingerprint
            val joined = try {
                Controller.ask(j.invite, j.fleet, j.name, j.key, lookup)
            } catch (e: KiwiException) {
                if (e.problem != Problem.NoAnswer && e.problem != Problem.InviteRefused) throw e
                pickUp(j, mine) ?: throw e
            }
            write(Kept(joined.membership, mapOf(j.lock to j.wrapped)))
            return joined
        }
    }

    /**
     * The controller a try made though its answer was lost: under the name asked or one the control node gave
     * instead, waiting with this very key or logging in with it. A control node that answers nothing meanwhile (it
     * may be busy for minutes with the job the join started) is asked again every [pickUpEveryMs] for
     * [pickUpForMs]; one that answers and knows no such controller ends it at once.
     */
    private fun pickUp(j: Joining, mine: String): Joined? {
        val until = System.currentTimeMillis() + pickUpForMs
        while (true) {
            var deaf = false
            for (n in listOf(j.name) + (2..5).map { "${j.name}-$it" }) {
                val maybe = Membership(j.fleet.url, n, j.fleet.store, j.fleet.caPem)
                val hold = try {
                    Controller.hold(maybe, mine, lookup)
                } catch (e: KiwiException) {
                    // silent: the other names would be too; asked again in a moment
                    if (e.problem == Problem.NoAnswer) { deaf = true; break }
                    null
                }
                // one that waits with this very key is this phone's, as one this key logs in as
                when (hold) {
                    Hold.Waits -> return Joined(maybe, true, mine)
                    Hold.Allowed -> if (runCatching { Controller.login(maybe, j.key, lookup) }.isSuccess) return Joined(maybe, false, mine)
                    else -> {}
                }
            }
            if (!deaf || System.currentTimeMillis() + pickUpEveryMs > until) return null
            Thread.sleep(pickUpEveryMs)
        }
    }

    /** How long, and how often, a join whose answer was lost is looked for while the control node is silent. */
    internal var pickUpForMs = 180_000L
    internal var pickUpEveryMs = 5_000L

    /**
     * Keep a membership made elsewhere than by an invite: a network this phone made itself (its
     * first run), with the [key] it made for it. With a [password] the key rests under it, without
     * one under the screen lock.
     */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun keep(me: Membership, key: AgeKey, password: String? = null) {
        synchronized(WRITING) {
            val lock = if (password.isNullOrEmpty()) Lock.ScreenLock else Lock.Password
            check(lock, password)
            write(Kept(me, mapOf(lock to wrap(lock, key, password))))
        }
    }

    /** The membership moves (the first machine's page went onto the VPN): its address, its CA, no pin. Its locks stay. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun moved(me: Membership) {
        synchronized(WRITING) {
            val kept = read() ?: throw KiwiException(Problem.KeyLost)
            write(Kept(me, kept.locks, kept.rekey))
        }
    }

    /**
     * The network's CA moved on (a rotation's bundle, or its end), taken by the background look: only the CA
     * changes, and only for [url]'s network; everything else stays as it is kept now.
     */
    fun caMoved(url: String, caPem: String) {
        synchronized(WRITING) {
            val kept = read() ?: return
            if (kept.membership.url != url || kept.membership.caPem == caPem) return
            write(Kept(kept.membership.copy(caPem = caPem), kept.locks, kept.rekey))
        }
    }

    /**
     * Open the key by one of its locks. [Problem.Locked] until the owner was asked, for the
     * locks that ask; [Problem.WrongPassword] for the one that does not.
     */
    fun open(lock: Lock, password: String? = null): AgeKey {
        val wrapped = read()?.locks?.get(lock) ?: throw KiwiException(Problem.KeyLost)
        val plain = vault.open(lock, wrapped)
        val secret = if (lock == Lock.Password) PasswordBox.open(password.orEmpty(), plain) else plain
        return AgeKey.of(secret.decodeToString())
    }

    /** Set a lock, or set it anew (another password). [key] is the opened key. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun set(lock: Lock, key: AgeKey, password: String? = null) {
        synchronized(WRITING) {
            val kept = read() ?: throw KiwiException(Problem.KeyLost)
            // which key a lock opens is open while a rekey waits: no lock changes until it is settled
            if (kept.rekey != null) throw KiwiException(Problem.RekeyPending)
            check(lock, password)
            // a lock set anew while a rekey is asked: the new key is not under it, the old one is
            write(Kept(kept.membership, kept.locks + (lock to wrap(lock, key, password)), kept.rekey?.let { Rekeying(it.id, it.public, it.locks - lock) }))
        }
    }

    /** Take a lock away. The last one stays. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun remove(lock: Lock) {
        synchronized(WRITING) {
            val kept = read() ?: return
            if (lock !in kept.locks) return
            if (kept.rekey != null) throw KiwiException(Problem.RekeyPending)
            if (kept.locks.size == 1) throw KiwiException(Problem.LastLock)
            write(Kept(kept.membership, kept.locks - lock, kept.rekey?.let { Rekeying(it.id, it.public, it.locks - lock) }))
            vault.forget(lock)
        }
    }

    /** Log in with the opened key. */
    fun login(membership: Membership, key: AgeKey, at: String? = null): ControlApi = Controller.login(membership, key, lookup, at)

    /** Drop the membership and the key. The control node still lists this phone until it is removed there. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun forget() {
        synchronized(WRITING) {
            file.delete()
            Lock.entries.forEach(vault::forget)
        }
    }

    private fun check(lock: Lock, password: String?) {
        if (lock == Lock.Password && (password?.length ?: 0) < MIN_PASSWORD) throw KiwiException(Problem.WeakPassword)
        if (!vault.can(lock)) {
            throw KiwiException(if (lock == Lock.Biometric) Problem.NoBiometric else Problem.NoScreenLock)
        }
    }

    private fun wrap(lock: Lock, key: AgeKey, password: String?): ByteArray {
        val secret = key.secret.toByteArray()
        return vault.wrap(lock, if (lock == Lock.Password) PasswordBox.seal(password.orEmpty(), secret) else secret)
    }

    private fun read(): Kept? = try {
        val json = Json.parseToJsonElement(file.readText()).jsonObject
        fun text(key: String) = Answer(0, json).text(key) ?: throw IllegalArgumentException(key)
        val locks = (json["locks"] as JsonObject).entries.associate { (name, wrapped) ->
            Lock.entries.first { it.name.lowercase() == name } to Base64.getDecoder().decode((wrapped as JsonPrimitive).content)
        }
        require(locks.isNotEmpty())
        val rekey = (json["rekey"] as? JsonObject)?.let { r ->
            Rekeying(
                (r["id"] as JsonPrimitive).content,
                (r["public"] as JsonPrimitive).content,
                (r["locks"] as JsonObject).entries.associate { (name, wrapped) ->
                    Lock.entries.first { it.name.lowercase() == name } to Base64.getDecoder().decode((wrapped as JsonPrimitive).content)
                },
            )
        }
        Kept(Membership(text("url"), text("name"), text("store"), text("ca"), Answer(0, json).text("pin"), Answer(0, json).text("next")), locks, rekey)
    } catch (e: Exception) {
        null
    }

    private fun write(kept: Kept) {
        val me = kept.membership
        val locks = kept.locks.entries.associate { (lock, wrapped) ->
            lock.name.lowercase() to JsonPrimitive(Base64.getEncoder().encodeToString(wrapped))
        }
        val json = JsonObject(
            jsonOf("url" to me.url, "name" to me.name, "store" to me.store, "ca" to me.caPem) +
                (me.pin?.let { mapOf("pin" to JsonPrimitive(it)) } ?: emptyMap()) +
                (me.next?.let { mapOf("next" to JsonPrimitive(it)) } ?: emptyMap()) + ("locks" to JsonObject(locks)) +
                (kept.rekey?.let { r ->
                    mapOf(
                        "rekey" to JsonObject(
                            mapOf(
                                "id" to JsonPrimitive(r.id),
                                "public" to JsonPrimitive(r.public),
                                "locks" to JsonObject(r.locks.entries.associate { (l, w) -> l.name.lowercase() to JsonPrimitive(Base64.getEncoder().encodeToString(w)) }),
                            ),
                        ),
                    )
                } ?: emptyMap()),
        )
        try {
            val tmp = File(file.path + ".new")
            // on the disk before it takes the old one's place: a phone that loses its power never keeps an empty one
            java.io.FileOutputStream(tmp).use { out ->
                out.write(json.toString().toByteArray())
                out.fd.sync()
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: IOException) {
            // the phone is full, say: the locks are as they were
            throw KiwiException(Problem.KeptUnwritten, e)
        }
    }
}
