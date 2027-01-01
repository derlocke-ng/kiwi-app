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

/**
 * What opens this phone's key. The owner chooses one of two: Kiwi's own [Password], or [ScreenLock]. Beside the password a
 * [Biometric] is the quick way, until the phone starts again.
 */
enum class Lock {
    /** Kiwi's own password or PIN, asked for by the app: what is kept is encrypted with it. */
    Password,

    /** Fingerprint or face, beside the password only. */
    Biometric,

    /** The phone's screen lock: PIN, pattern or password, or fingerprint or face. */
    ScreenLock,
}

/**
 * What guards the key on the phone: Keystore keys that never leave it, one of its own for everything that is wrapped, named
 * in what comes back. So what was wrapped before stays openable until [clean] says what is kept: a phone that is full, or
 * goes off in between, never loses the only way in.
 * - [Lock.Password]: works at any time. It ties the password's box to this phone, so nobody guesses at a copy of the file.
 * - [Lock.Biometric]: each opening is released by a fingerprint or face of its own ([ready]), and never again once
 *   another one is added to the phone.
 * - [Lock.ScreenLock]: only shortly after the owner was asked; [open] throws [Problem.Locked] until then.
 */
interface Vault {
    /** Whether the phone can guard a key this way now. */
    fun can(lock: Lock): Boolean

    fun wrap(lock: Lock, plain: ByteArray): ByteArray

    /** What the owner's fingerprint or face has to release before [wrapped] opens; null where nothing is. */
    fun ready(lock: Lock, wrapped: ByteArray): javax.crypto.Cipher? = null

    fun open(lock: Lock, wrapped: ByteArray, released: javax.crypto.Cipher? = null): ByteArray

    /** Deletes every key that guards none of [kept]. */
    fun clean(kept: Collection<Pair<Lock, ByteArray>>)
}

/** A rekey asked of the control node whose end is not known here yet: its [id] and this phone's new key's public half. */
data class PendingRekey(val id: String, val public: String)

/**
 * This phone as a controller, as it rests in [file]: the membership and the key, wrapped once
 * for every lock that is set. Every call blocks.
 */
/** One change of the kept file at a time in the whole app: the session and the background look each have a Phone. */
private val WRITING = Any()

class Phone(
    private val file: File,
    private val vault: Vault,
    private val lookup: Lookup = Lookup(),
    /** Wrong tries at Kiwi's password; null where nobody types one (the background look). */
    private val tries: LockTries? = null,
    /** Which start of the phone this is. */
    private val boot: () -> Int = { 1 },
) {
    /**
     * [finger]: the owner wants the fingerprint beside the password. Its box is among the [locks] only while it may open:
     * made when the password was given, in the phone's start [since], and dropped after the next one ([restarted]).
     */
    private class Kept(val membership: Membership, val locks: Map<Lock, ByteArray>, val rekey: Rekeying? = null, val finger: Boolean = false, val since: Int? = null) {
        fun with(locks: Map<Lock, ByteArray> = this.locks, rekey: Rekeying? = this.rekey, membership: Membership = this.membership, finger: Boolean = this.finger, since: Int? = this.since) =
            Kept(membership, locks, rekey, finger, since)
    }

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
            // under every lock that is set: the password's needs the password (checked: it opens the key of now)
            if (Lock.Password in kept.locks) open(Lock.Password, password ?: throw KiwiException(Problem.WrongPassword))
            val locks = kept.locks.keys.associateWith { lock -> wrap(lock, key, password) }
            keep(kept.with(rekey = Rekeying(id, key.public, locks)))
            return locks.keys
        }
    }

    /** The locks the new key of a rekey asked has. */
    fun rekeyLocks(): Set<Lock> = read()?.rekey?.locks?.keys.orEmpty()

    /** The new key of a rekey asked, opened by [lock]: to log in with when the control node knows only that one. */
    fun openRekeyed(lock: Lock, password: String? = null, released: javax.crypto.Cipher? = null): AgeKey {
        val wrapped = read()?.rekey?.locks?.get(lock) ?: throw KiwiException(Problem.KeyLost)
        val plain = vault.open(lock, wrapped, released)
        return AgeKey.of((if (lock == Lock.Password) PasswordBox.open(password.orEmpty(), plain) else plain).decodeToString())
    }

    /** The control node said: [done], the new key holds and the old one goes; else the old one stays. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun rekeyEnded(done: Boolean) {
        synchronized(WRITING) {
            val kept = read() ?: return
            val r = kept.rekey ?: return
            // the new key's locks are every one set (rekeyBegin, and none changes while it waits): never none
            keep(Kept(kept.membership, if (done && r.locks.isNotEmpty()) r.locks else kept.locks, null, kept.finger, kept.since))
        }
    }

    /** The ways to unlock that are set. */
    fun locks(): Set<Lock> = read()?.let { k -> k.locks.keys + (if (k.finger) setOf(Lock.Biometric) else emptySet()) }.orEmpty()

    /** Whether a fingerprint or face may open it now: not after a start of the phone, until the password was given once. */
    fun fingerNow(): Boolean = read()?.let(::fingerIn) == true

    /** How it stands with the fingerprint or face beside the password. */
    enum class Finger {
        /** Not set. */
        Off,

        /** It opens Kiwi. */
        Now,

        /** The phone started since: the password first. */
        Restarted,

        /** Another one was added to the phone, or this one is gone: the password once. */
        Changed,
    }

    fun finger(): Finger {
        val kept = read() ?: return Finger.Off
        return when {
            fingerIn(kept) -> Finger.Now
            !kept.finger -> Finger.Off
            sameStart(kept) -> Finger.Changed
            else -> Finger.Restarted
        }
    }

    private fun fingerIn(kept: Kept): Boolean =
        // (not while a rekey waits: which of two keys holds is tried then, and a finger releases one)
        // One that an older Kiwi set alone has no password beside it to be asked first, and opens both keys
        Lock.Biometric in kept.locks && (Lock.Password !in kept.locks || kept.rekey == null && kept.finger && sameStart(kept))

    /** The password was given since the phone started. A phone that does not count its starts never says so: the password, then. */
    private fun sameStart(kept: Kept): Boolean = boot().let { it > 0 && kept.since == it }

    /** The phone started: no fingerprint opens Kiwi before the password did. */
    fun restarted() {
        synchronized(WRITING) {
            val kept = read() ?: return
            if (Lock.Password !in kept.locks || Lock.Biometric !in kept.locks || sameStart(kept)) return
            keep(kept.with(locks = kept.locks - Lock.Biometric))
        }
    }

    /** How long until the password may be tried again, in milliseconds; 0: now. And how many wrong ones before a wait. */
    fun waits(): Long = tries?.waits() ?: 0

    fun triesLeft(): Int = tries?.left() ?: LockTries.FREE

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

    /** A join by the person's login that waits ([LoginJoin]): its key made and wrapped, and kept only once the phone is in ([keepLogin]). */
    class LoginWaiting internal constructor(val asked: LoginJoin.Asked, val key: AgeKey, internal val lock: Lock, internal val wrapped: ByteArray) {
        override fun toString(): String = "LoginWaiting($asked)"
    }

    /**
     * Ask to join [known], a network whose CA this phone trusts already, by its person's login. The key is wrapped before anything
     * is sent: a phone that cannot guard one is not let in for nothing.
     */
    fun askLogin(known: Fleet, name: String, password: String? = null): LoginWaiting {
        if (!isControllerName(name)) throw KiwiException(Problem.BadName)
        val lock = if (password.isNullOrEmpty()) Lock.ScreenLock else Lock.Password
        check(lock, password)
        // (over a connection checked against the CA it has: what kind of key the store takes now)
        val now = ControlApi(known.url, known.caPem, lookup = lookup).call("GET", "/api/ca")
        val store = now.text("store")
        if (now.status != 200 || store.isNullOrEmpty()) throw KiwiException(Problem.NotAControlNode)
        val fleet = known.copy(store = store, combined = (now.json["pq"] as? JsonPrimitive)?.content == "true")
        val key = AgeKey.new(combined = fleet.combined)
        val wrapped = wrap(lock, key, password)
        return LoginWaiting(LoginJoin.ask(fleet, name, key, lookup), key, lock, wrapped)
    }

    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    /** It is in, as [name] where the control node gave it another one than it asked for. */
    fun keepLogin(w: LoginWaiting, name: String? = null): Membership {
        val me = w.asked.membership.let { if (name == null) it else it.copy(name = name) }
        synchronized(WRITING) { keep(Kept(me, mapOf(w.lock to w.wrapped))) }
        return me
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
                pickUp(j, mine, late = e.problem == Problem.NoAnswer) ?: throw e
            }
            keep(Kept(joined.membership, mapOf(j.lock to j.wrapped)))
            return joined
        }
    }

    /**
     * The controller a try made though its answer was lost: under the name asked or one the control node gave
     * instead, waiting with this very key or logging in with it. A control node that answers nothing meanwhile (it
     * may be busy for minutes with the job the join started) is asked again every [pickUpEveryMs] for
     * [pickUpForMs]; one that answers and knows no such controller ends it at once.
     *
     * Unless no answer came at all ([late]): then the join may still stand in line there, behind a job that holds the secret store
     * (the daily backup to 60 machines that were all off, 1 Jan 2027), while everything else is answered. It is sent again: the
     * same code with the same key is the same controller (kiwi-server 547), never a second one.
     */
    private fun pickUp(j: Joining, mine: String, late: Boolean): Joined? {
        val until = System.currentTimeMillis() + pickUpForMs
        var inLine = late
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
            if (!deaf && !inLine || System.currentTimeMillis() + pickUpEveryMs > until) return null
            if (!deaf) {
                try {
                    return Controller.ask(j.invite, j.fleet, j.name, j.key, lookup)
                } catch (e: KiwiException) {
                    // refused: the one in line was let in meanwhile, which the next look says, or the code is used up by another device
                    if (e.problem == Problem.InviteRefused) inLine = false else if (e.problem != Problem.NoAnswer) throw e
                }
            }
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
            keep(Kept(me, mapOf(lock to wrap(lock, key, password))))
        }
    }

    /** The membership moves (the first machine's page went onto the VPN): its address, its CA, no pin. Its locks stay. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun moved(me: Membership) {
        synchronized(WRITING) {
            val kept = read() ?: throw KiwiException(Problem.KeyLost)
            write(kept.with(membership = me))
        }
    }

    /** The network's store is [id], where this phone kept none ([StoreTap.idOf]); nothing else changes. */
    fun storeIs(id: String) {
        synchronized(WRITING) {
            val kept = read() ?: return
            if (kept.membership.store.isEmpty()) write(kept.with(membership = kept.membership.copy(store = id)))
        }
    }

    /** The control page's address moved, found by the background look: only that changes, and only where it is still [url]. False: it was not. */
    fun pageMoved(url: String, to: Membership): Boolean = synchronized(WRITING) {
        val kept = read() ?: return false
        if (kept.membership.url != url) return false
        write(kept.with(membership = kept.membership.copy(url = to.url, next = to.next)))
        true
    }

    /**
     * The network's CA moved on (a rotation's bundle, or its end), taken by the background look: only the CA
     * changes, and only for [url]'s network; everything else stays as it is kept now.
     */
    fun caMoved(url: String, caPem: String) {
        synchronized(WRITING) {
            val kept = read() ?: return
            if (kept.membership.url != url || kept.membership.caPem == caPem) return
            write(kept.with(membership = kept.membership.copy(caPem = caPem)))
        }
    }

    /** What the owner's fingerprint or face has to release for [open]; null where nothing is. */
    fun ready(lock: Lock): javax.crypto.Cipher? {
        val kept = read() ?: throw KiwiException(Problem.KeyLost)
        if (lock == Lock.Biometric && !fingerIn(kept)) throw KiwiException(Problem.PasswordFirst)
        return finger(lock) { vault.ready(lock, kept.locks[lock] ?: throw KiwiException(Problem.KeyLost)) }
    }

    /**
     * Open the key by one of its locks. [Problem.Locked] until the owner was asked, for the lock that asks;
     * [Problem.WrongPassword] for the one that does not, and [Problem.TooManyTries] while there is a wait ([waits]).
     */
    fun open(lock: Lock, password: String? = null, released: javax.crypto.Cipher? = null): AgeKey {
        val kept = read() ?: throw KiwiException(Problem.KeyLost)
        if (lock == Lock.Biometric && Lock.Password in kept.locks && !fingerIn(kept)) throw KiwiException(Problem.PasswordFirst)
        val wrapped = kept.locks[lock] ?: throw KiwiException(Problem.KeyLost)
        if (lock != Lock.Password) return AgeKey.of(finger(lock) { vault.open(lock, wrapped, released) }.decodeToString())
        // counted before it is looked at; one the phone never looked at is given back
        val back = try {
            tries?.begin()
        } catch (e: TooSoon) {
            throw KiwiException(Problem.TooManyTries, e)
        }
        val box = try {
            vault.open(lock, wrapped)
        } catch (e: KiwiException) {
            back?.invoke()
            throw e
        }
        val key = AgeKey.of(PasswordBox.open(password.orEmpty(), box).decodeToString())
        tries?.right()
        fingerAgain(key)
        return key
    }

    /** A finger or face added to the phone ends the fingerprint's key for good: only that one, the password opens as before. */
    private fun <T> finger(lock: Lock, open: () -> T): T = try {
        open()
    } catch (e: KiwiException) {
        // (set alone by an older Kiwi: there is no password to go on with, and it is said as it is)
        if (lock != Lock.Biometric || e.problem != Problem.KeyLost || Lock.Password !in locks()) throw e
        synchronized(WRITING) { read()?.let { keep(it.with(locks = it.locks - Lock.Biometric)) } }
        throw KiwiException(Problem.FingersChanged, e)
    }

    /** The password was given: the fingerprint works from here until the phone's next start, by a key of its own. */
    private fun fingerAgain(key: AgeKey) {
        synchronized(WRITING) {
            val kept = read() ?: return
            if (!kept.finger || kept.rekey != null || fingerIn(kept)) return
            // no finger enrolled any more, say: the password is enough
            try {
                keep(kept.with(locks = kept.locks + (Lock.Biometric to wrap(Lock.Biometric, key, null)), since = boot()))
            } catch (e: Exception) {
                // (the password opened it: that is what counts)
            }
        }
    }

    /**
     * Set what opens Kiwi, or set it anew (another password). [key] is the opened key. The password and the screen lock take
     * each other's place; a fingerprint is set beside the password only.
     */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun set(lock: Lock, key: AgeKey, password: String? = null) {
        synchronized(WRITING) {
            val kept = read() ?: throw KiwiException(Problem.KeyLost)
            // which key a lock opens is open while a rekey waits: no lock changes until it is settled
            if (kept.rekey != null) throw KiwiException(Problem.RekeyPending)
            check(lock, password)
            val wrapped = lock to wrap(lock, key, password)
            when (lock) {
                Lock.Password -> {
                    // (the fingerprint, where it was set, gets a new key too: whoever changes the password begins anew)
                    val finger = if (!kept.finger) null else try {
                        Lock.Biometric to wrap(Lock.Biometric, key, null)
                    } catch (e: Exception) {
                        null
                    }
                    keep(kept.with(locks = listOfNotNull(wrapped, finger).toMap(), since = boot()))
                }
                Lock.ScreenLock -> keep(kept.with(locks = mapOf(wrapped), finger = false, since = null))
                Lock.Biometric -> {
                    if (Lock.Password !in kept.locks) throw KiwiException(Problem.PasswordFirst)
                    keep(kept.with(locks = kept.locks + wrapped, finger = true, since = boot()))
                }
            }
        }
    }

    /** Take the fingerprint away. What opens Kiwi itself stays: it is only changed ([set]). */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun remove(lock: Lock) {
        synchronized(WRITING) {
            val kept = read() ?: return
            if (kept.rekey != null) throw KiwiException(Problem.RekeyPending)
            if (lock != Lock.Biometric || kept.locks.keys == setOf(Lock.Biometric)) throw KiwiException(Problem.LastLock)
            keep(kept.with(locks = kept.locks - lock, finger = false, since = null))
        }
    }

    /**
     * What a Kiwi before this kept: any of three locks opened it. With the [key] opened [by] one of them: where there was a
     * password, the screen lock beside it goes, but only once that password was given and opened it: nobody loses the way they
     * use to one they forgot. A fingerprint alone becomes the screen lock.
     */
    fun settle(key: AgeKey, by: Lock) {
        val kept = read() ?: return
        if (kept.rekey != null) return
        if (Lock.Password in kept.locks && Lock.ScreenLock in kept.locks) {
            if (by != Lock.Password) return
            synchronized(WRITING) { read()?.let { keep(it.with(locks = it.locks - Lock.ScreenLock)) } }
        } else if (Lock.Password !in kept.locks && Lock.Biometric in kept.locks && vault.can(Lock.ScreenLock)) {
            set(Lock.ScreenLock, key)
        }
    }

    /** Log in with the opened key. */
    fun login(membership: Membership, key: AgeKey, at: String? = null): ControlApi = Controller.login(membership, key, lookup, at)

    /** Drop the membership and the key. The control node still lists this phone until it is removed there. */
    // one change of the kept file at a time (WRITING): each reads it, then writes it whole
    fun forget() {
        synchronized(WRITING) {
            file.delete()
            tries?.right()
            vault.clean(emptyList())
        }
    }

    private fun check(lock: Lock, password: String?) {
        if (lock == Lock.Password && passwordLength(password.orEmpty()) < MIN_PASSWORD) throw KiwiException(Problem.WeakPassword)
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
        Kept(
            Membership(text("url"), text("name"), text("store"), text("ca"), Answer(0, json).text("pin"), Answer(0, json).text("next")), locks, rekey,
            finger = (json["finger"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: (Lock.Password in locks && Lock.Biometric in locks),
            since = (json["since"] as? JsonPrimitive)?.content?.toIntOrNull(),
        )
    } catch (e: Exception) {
        null
    }

    /** On the disk first, then the Keystore keys that guard nothing of it any more go. */
    private fun keep(kept: Kept) {
        // (the phone does not say that it is there to stay: the old keys go with the next change, then)
        if (!write(kept)) return
        vault.clean(kept.locks.toList() + kept.rekey?.locks?.toList().orEmpty())
    }

    /** Whether it is sure to be there after a loss of power, too. */
    private fun write(kept: Kept): Boolean {
        val me = kept.membership
        val locks = kept.locks.entries.associate { (lock, wrapped) ->
            lock.name.lowercase() to JsonPrimitive(Base64.getEncoder().encodeToString(wrapped))
        }
        val json = JsonObject(
            jsonOf("url" to me.url, "name" to me.name, "store" to me.store, "ca" to me.caPem) +
                (me.pin?.let { mapOf("pin" to JsonPrimitive(it)) } ?: emptyMap()) +
                (me.next?.let { mapOf("next" to JsonPrimitive(it)) } ?: emptyMap()) + ("locks" to JsonObject(locks)) + ("finger" to JsonPrimitive(kept.finger)) +
                (kept.since?.let { mapOf("since" to JsonPrimitive(it)) } ?: emptyMap()) +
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
        return try {
            val tmp = File(file.path + ".new")
            // on the disk before it takes the old one's place: a phone that loses its power never keeps an empty one
            java.io.FileOutputStream(tmp).use { out ->
                out.write(json.toString().toByteArray())
                out.fd.sync()
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            // the folder too: until then a phone whose battery ends may come back with the old file, whose Keystore key [keep]
            // deletes right after this
            runCatching { java.nio.channels.FileChannel.open(file.absoluteFile.parentFile.toPath(), java.nio.file.StandardOpenOption.READ).use { it.force(true) } }.isSuccess
        } catch (e: IOException) {
            // the phone is full, say: the locks are as they were
            throw KiwiException(Problem.KeptUnwritten, e)
        }
    }
}
