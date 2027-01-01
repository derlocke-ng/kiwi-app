package io.github.derlocke_ng.kiwi.core

/** Something the owner should read: the message is short and says what to do. */
class KiwiException(val problem: Problem, cause: Throwable? = null, private val said: String? = null) : Exception(problem.name, cause) {
    /** The control node's own sentence alone, for a person to read; null where it said none (never an exception's words, as [detail] has them). */
    val words: String? get() = said?.takeIf { it.isNotEmpty() }?.take(300)

    /**
     * What the system said, for the problems of the connection: the error and what it came from,
     * as it is. Not for the owner to understand, but to tell someone who can. Or what the control
     * node [said] when it refused something, in its own words.
     */
    val detail: String?
        get() {
            if (said != null) return said.take(300)
            val first = cause ?: return null
            var last: Throwable = first
            while (last.cause != null && last.cause !== last) last = last.cause!!
            fun say(e: Throwable) = e.javaClass.simpleName + (e.message?.let { ": $it" } ?: "")
            return (if (last === first) say(first) else say(first) + " / " + say(last)).take(300)
        }
}

/** The control node turned an answer down and [said] why, in its own words: whoever asked shows it where it belongs. */
open class TurnedDown(val said: String) : Exception(said)

enum class Problem {
    /** The text is not an invite link. */
    NotAnInvite,

    /** The name is not one the control node takes. */
    BadName,

    /** The phone finds no address for the control node's name. */
    NoName,

    /** Joining through the VPN that a phone's code brings along: it is on, and the control node does not answer through it. */
    CodeVpnSilent,

    /**
     * The phone's DNS answered with a blank address (0.0.0.0), as DNS blockers do: it is not the
     * network's DNS that was asked.
     */
    BlankAddress,

    /**
     * The phone does not let the app onto the local network (Android 17 and newer ask the owner),
     * and the control node could not be reached.
     */
    NoLocalNetwork,

    /** Nothing answers at the control node's address. */
    NoAnswer,

    /** The network knows the control page by another name now, which this phone could not find ([PageAddress.find]). */
    AddressGone,

    /** Something answers, but the connection could not be secured: the certificate is not the fleet's, or not for this name. */
    NotTrusted,

    /** The address answers, but not as a control node, or it has no CA yet. */
    NotAControlNode,

    /** The phone is on no Wi-Fi or cable whose addresses could be asked. */
    NoLan,

    /** The name or address answers, but no Kiwi network's registry is there. */
    NotANetwork,

    /** The machine has no install media: make it first. */
    NoMedia,

    /** The control node has no such file (now): a download it offered went away. */
    NoFile,

    /** Its install media is being made: in a few minutes. */
    MediaBuilding,

    /** Stopped on purpose (a download the owner stopped). */
    Stopped,

    /** What was fetched is not what the control node made (its SHA-256 differs). */
    WrongSum,

    /** The first machine's first run is done already, or it is being taken into a network. */
    SetUpAlready,

    /** A rekey waits for the control node's answer: the locks stay as they are until it is settled. */
    RekeyPending,

    /** An invite whose CA mark is too short to trust (an older kiwi-server): a new one is needed. */
    OldInvite,

    /** The Wi-Fi is wider than a /22: too many addresses to ask; a name is typed instead. */
    LanTooBig,

    /** The Wi-Fi has IPv6 addresses only: too many to ask; a name is typed, or the network's QR code scanned. */
    LanV6Only,

    /** The text is no first machine's QR code or address. */
    NotAStarter,

    /** At kiwi.local answers something else than the starter stick: the installed system, or nothing of Kiwi's. */
    NotAStick,

    /** The name kiwi.local is not found: another network than the computer's, or a phone that does not look for such names. */
    StickNotFound,

    /** The fleet there is not the one the invite is from. Nothing was sent. */
    WrongFleet,

    /** The network answering is not the one its QR code names: its CA is another. Nothing was kept. */
    OtherNetwork,

    /** The invite is used, or older than fifteen minutes. */
    InviteRefused,

    /** The control node knows no controller by this name: removed, or never joined. */
    UnknownController,

    /** Joined, and waiting for a yes from a device that is in (kiwi-server 953). */
    JoinWaits,

    /** A device that is in refused this phone's join. */
    JoinRefused,

    /** Nobody allowed the join within its fifteen minutes. */
    JoinGone,

    /** The control node names another key for this phone than the one it sent. */
    OtherKey,

    /** The machine asked is the control node no longer, and the other one not yet: its spare takes over. */
    NotInCharge,

    /** This phone's person may not do that: an admin may (roles, kiwi-server). Its login goes on. */
    AdminOnly,

    /** The same, where an operator may as well. */
    OperatorOnly,

    /** Nobody's role can be read while the secret store is closed (kiwi-server after 2.450.0: `closed` beside `role`): it is opened first. */
    StoreClosed,

    /** No admin has said yet whose phone this is: until then it may do nothing. */
    NoPerson,

    /** This key does not open the control node's challenge. */
    WrongKey,

    /** The token is no longer taken: log in again. */
    LoggedOut,

    /**
     * The control node's web server turned the phone away before the control page saw it: it opens on the VPN only,
     * and there for the groups that have the admin services. Says nothing about this controller or its token.
     */
    VpnOnly,

    /** The control node does not have what the app asks for: it is older than the app. */
    OldControlNode,

    /** The control node answered something else than expected. */
    BadAnswer,

    /** The phone has no screen lock, so it cannot guard the key. Nothing was sent. */
    NoScreenLock,

    /** The phone cannot guard a key by fingerprint or face alone: none is set up, or it is older than Android 11. */
    NoBiometric,

    /** Too many wrong passwords or PINs of Kiwi's own: there is a wait before the next one. Nothing is erased. */
    TooManyTries,

    /** A fingerprint or face opens Kiwi only once its password was given since the phone started. */
    PasswordFirst,

    /** A fingerprint or face was added to the phone: Kiwi's password once, then they work again. */
    FingersChanged,

    /** Android said yes, and the key stays shut: a face it does not trust with keys. The PIN or pattern opens it. */
    PinNeeded,

    /** The password is shorter than [MIN_PASSWORD] characters. Nothing was sent. */
    WeakPassword,

    /** The password does not open the key. */
    WrongPassword,

    /** The network password did not open the secret store: a wrong one, or five wrong ones in ten minutes. */
    StoreStaysClosed,

    /** A recovery key that is not this network's (or five wrong ones in ten minutes). */
    WrongRecoveryKey,

    /** The key rests wrapped: the fingerprint, face or screen lock opens it. */
    Locked,

    /** This way to unlock is the only one left: it stays. */
    LastLock,

    /** What Kiwi keeps on the phone could not be read now (the Keystore did not answer): left as it is, another time it may. */
    KeptUnread,

    /** What Kiwi keeps on the phone could not be written (its storage is full, say): what was kept before stays. */
    KeptUnwritten,

    /** The text is no WireGuard config: no key, no address, or no master to connect to. */
    NotAVpnConfig,

    /** The control node has a device by this name already. */
    DeviceExists,

    /** That device's key was made on another phone and never left it: this phone cannot take its place. */
    KeyElsewhere,

    /** The control node did not make the device: its detail says why, in the control node's words. */
    DeviceRefused,

    /** The control node did not start the job: its detail says why, in the control node's words. */
    JobRefused,

    /** The control node did not do what was asked: its detail says why, in its words. */
    Refused,

    /** The phone's owner did not allow the app to be the phone's VPN. */
    VpnNotAllowed,

    /** The phone did not start the VPN: its detail says what it said. */
    VpnFailed,

    /** No master answers at the address of its login for Allow once: the VPN is off, or none is there. */
    MasterSilent,

    /** What answers there shows an SSH host key that is not on record: nothing was asked. */
    MasterOtherKey,

    /** The master does not take this phone's key: its person is no admin, or it was not written there yet. */
    MasterNotLetIn,

    /** A file could not be saved where the owner said: the place is full, or gone. */
    NotSaved,

    /** More than the phone has room for: nothing was written. */
    NoRoom,

    /** A file out of a backup came in part only: nothing of it is kept. */
    BrokeOff,

    /** An error the app did not expect: its detail says what. */
    Unexpected,

    /** The wrapped key cannot be opened any more (the screen lock was removed, a new fingerprint added), or was never kept. */
    KeyLost,
}

/** A refusal for this phone's role, or for what is not known of it: its login goes on. */
val Problem.ofRole: Boolean get() = this == Problem.AdminOnly || this == Problem.OperatorOnly || this == Problem.StoreClosed
