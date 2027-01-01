package io.github.derlocke_ng.kiwi

import android.Manifest
import android.content.Context
import android.app.Application
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.derlocke_ng.kiwi.core.HomePage
import io.github.derlocke_ng.kiwi.core.PageAddress
import io.github.derlocke_ng.kiwi.core.Pages
import io.github.derlocke_ng.kiwi.core.ServicesPage
import io.github.derlocke_ng.kiwi.core.Access
import io.github.derlocke_ng.kiwi.core.AccessView
import io.github.derlocke_ng.kiwi.core.Accounts
import io.github.derlocke_ng.kiwi.core.AccountsView
import io.github.derlocke_ng.kiwi.core.Activity
import io.github.derlocke_ng.kiwi.core.AgeKey
import io.github.derlocke_ng.kiwi.core.ControlApi
import io.github.derlocke_ng.kiwi.core.CaBundle
import android.net.Uri
import io.github.derlocke_ng.kiwi.core.DeviceInfo
import io.github.derlocke_ng.kiwi.core.ErasePlan
import io.github.derlocke_ng.kiwi.core.Federation
import io.github.derlocke_ng.kiwi.core.Partner
import io.github.derlocke_ng.kiwi.core.DeviceList
import io.github.derlocke_ng.kiwi.core.Job
import io.github.derlocke_ng.kiwi.core.Jobs
import io.github.derlocke_ng.kiwi.core.Devices
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.Login
import io.github.derlocke_ng.kiwi.core.Look
import io.github.derlocke_ng.kiwi.core.Lookup
import io.github.derlocke_ng.kiwi.core.MachineTable
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.core.Network
import io.github.derlocke_ng.kiwi.core.Phone
import io.github.derlocke_ng.kiwi.core.PhoneKeys
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.BackupAt
import io.github.derlocke_ng.kiwi.core.Backups
import io.github.derlocke_ng.kiwi.core.Change
import io.github.derlocke_ng.kiwi.core.Snapshots
import io.github.derlocke_ng.kiwi.core.DiskOpens
import io.github.derlocke_ng.kiwi.core.ControllersView
import io.github.derlocke_ng.kiwi.core.Controllers
import io.github.derlocke_ng.kiwi.core.Firmware
import io.github.derlocke_ng.kiwi.core.FirmwareOffer
import io.github.derlocke_ng.kiwi.core.Netboot
import io.github.derlocke_ng.kiwi.core.NetbootState
import io.github.derlocke_ng.kiwi.core.MoveChoice
import io.github.derlocke_ng.kiwi.core.MovePlan
import io.github.derlocke_ng.kiwi.core.Moves
import io.github.derlocke_ng.kiwi.core.Store
import io.github.derlocke_ng.kiwi.core.Wire
import io.github.derlocke_ng.kiwi.core.LinkedAlready
import io.github.derlocke_ng.kiwi.core.Linked
import io.github.derlocke_ng.kiwi.core.DesktopInstalls
import io.github.derlocke_ng.kiwi.core.DesktopInstall
import io.github.derlocke_ng.kiwi.core.sha256Of
import io.github.derlocke_ng.kiwi.core.Provision
import io.github.derlocke_ng.kiwi.core.MediaInfo
import io.github.derlocke_ng.kiwi.core.FormRefused
import io.github.derlocke_ng.kiwi.core.AddedMachine
import io.github.derlocke_ng.kiwi.core.AddWay
import io.github.derlocke_ng.kiwi.core.AddMachineForm
import io.github.derlocke_ng.kiwi.core.AdoptKey
import io.github.derlocke_ng.kiwi.core.Steps
import io.github.derlocke_ng.kiwi.core.SetupCard
import io.github.derlocke_ng.kiwi.core.InviteOut
import io.github.derlocke_ng.kiwi.core.Added
import io.github.derlocke_ng.kiwi.core.AddChoices
import io.github.derlocke_ng.kiwi.core.FromPhone
import io.github.derlocke_ng.kiwi.core.knowing
import io.github.derlocke_ng.kiwi.core.Add
import io.github.derlocke_ng.kiwi.core.RestoreRefused
import io.github.derlocke_ng.kiwi.core.SwitchWaits
import io.github.derlocke_ng.kiwi.core.SetupRefused
import io.github.derlocke_ng.kiwi.core.FirstRun
import io.github.derlocke_ng.kiwi.core.HosterSignIn
import io.github.derlocke_ng.kiwi.core.ofRole
import io.github.derlocke_ng.kiwi.core.Made
import io.github.derlocke_ng.kiwi.core.SetupForm
import io.github.derlocke_ng.kiwi.core.Starter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import io.github.derlocke_ng.kiwi.unlock.Shows
import kotlinx.coroutines.isActive
import io.github.derlocke_ng.kiwi.core.Invite
import io.github.derlocke_ng.kiwi.core.StoreKeys
import io.github.derlocke_ng.kiwi.core.isDeviceName
import io.github.derlocke_ng.kiwi.core.ControlKeys
import io.github.derlocke_ng.kiwi.core.SshCa
import io.github.derlocke_ng.kiwi.core.SshCertificate
import io.github.derlocke_ng.kiwi.core.Timeline
import io.github.derlocke_ng.kiwi.core.Timelines
import io.github.derlocke_ng.kiwi.core.RekeyEnd
import io.github.derlocke_ng.kiwi.core.Rekey
import io.github.derlocke_ng.kiwi.core.Unlock
import io.github.derlocke_ng.kiwi.core.Changes
import io.github.derlocke_ng.kiwi.core.Computer
import io.github.derlocke_ng.kiwi.core.Computers
import io.github.derlocke_ng.kiwi.core.Order
import io.github.derlocke_ng.kiwi.core.Reading
import io.github.derlocke_ng.kiwi.core.Saved
import io.github.derlocke_ng.kiwi.core.Settings
import io.github.derlocke_ng.kiwi.core.Sources
import io.github.derlocke_ng.kiwi.core.SourcesView
import io.github.derlocke_ng.kiwi.core.SettingsForm
import io.github.derlocke_ng.kiwi.core.ShownOnce
import io.github.derlocke_ng.kiwi.core.Fingerprint
import io.github.derlocke_ng.kiwi.core.Hold
import io.github.derlocke_ng.kiwi.core.JoinWait
import io.github.derlocke_ng.kiwi.core.Joined
import io.github.derlocke_ng.kiwi.core.Joins
import io.github.derlocke_ng.kiwi.core.Registry
import io.github.derlocke_ng.kiwi.core.Visit
import io.github.derlocke_ng.kiwi.core.Visitor
import io.github.derlocke_ng.kiwi.core.WireKey
import io.github.derlocke_ng.kiwi.core.lanAround
import io.github.derlocke_ng.kiwi.core.lanToScan
import io.github.derlocke_ng.kiwi.core.registryPlaces
import io.github.derlocke_ng.kiwi.lock.KeystoreVault
import io.github.derlocke_ng.kiwi.ui.AccountOp
import io.github.derlocke_ng.kiwi.ui.SourceOp
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress

/** Where this phone stands with its fleet. */
sealed interface Session {
    /** Reading what the phone kept. */
    data object Starting : Session

    /** In no fleet and using no network: the start, with both ways in. */
    data class Out(
        val busy: Boolean = false,
        val problem: Problem? = null,
        val detail: String? = null,
        val step: JoinStep? = null,
        /** This phone's key as a device that is in shows it (kiwi-server 953): from the join on, also when it was refused. */
        val fingerprint: String? = null,
    ) : Session

    /** Using a network without running it: no key, no control node. */
    data class Visiting(val visit: Visit) : Session

    /** Joined, the key locked. [locks] are the ways to open it; [ask] the one the owner is wanted for now. */
    data class Locked(
        val membership: Membership,
        val locks: Set<Lock>,
        val busy: Boolean = false,
        val ask: Lock? = null,
        /** What a fingerprint or face has to release, where that is what is asked. */
        val cipher: javax.crypto.Cipher? = null,
        val problem: Problem? = null,
        val detail: String? = null,
        /** Why Kiwi asks to be unlocked, where nothing went wrong. */
        val why: Why? = null,
    ) : Session

    /** Why Kiwi is locked: it was started anew (its key is in memory only), or was out of sight too long. */
    enum class Why { Started, Idle }

    /**
     * Unlocked, but the control node does not answer: the unlock kit's machines, opened from the phone over its
     * Wi-Fi (kiwi-server's docs/design/unlock-kit.md). [key] lives in memory only, as in [In].
     */
    data class Away(
        val membership: Membership,
        val locks: Set<Lock>,
        val key: AgeKey,
        val problem: Problem? = null,
        val detail: String? = null,
        val busy: Boolean = false,
    ) : Session

    /** Unlocked and logged in: [api] carries the token, [key] is the opened key. Both live in memory only. */
    data class In(
        val membership: Membership,
        val api: ControlApi,
        val key: AgeKey,
        val locks: Set<Lock>,
        val busy: Boolean = false,
        val problem: Problem? = null,
    ) : Session
}

/**
 * A network made from the phone (kiwi-server's starter): the first machine found, its questions,
 * then what it made. [compare] is its certificate's start to compare with its screen, where its
 * QR code gave none.
 */
data class FirstRunState(
    val starter: Starter? = null,
    val compare: String? = null,
    val form: SetupForm? = null,
    val busy: Boolean = false,
    val problem: Problem? = null,
    val detail: String? = null,
    val wrong: Map<String, String> = emptyMap(),
    val made: Made? = null,
    val hoster: HosterSignIn? = null,
    /** The phone keeps its membership of the network made already (kept as soon as it was made). */
    val kept: Boolean = false,
    /** The network backup chosen to restore a network from; [unread]: the file chosen could not be read. */
    val backup: io.github.derlocke_ng.kiwi.core.NetworkBackup? = null,
    val unread: Boolean = false,
    /** The host keys an SFTP server shows, while a person has yet to compare them with its provider's. */
    val hostKeys: List<String> = emptyList(),
    /** The connection broke while the machine restored: Kiwi asks it how that ended. */
    val asking: Boolean = false,
)

/** A download of install media to the phone: how far, and how it ended. */
/**
 * A big file fetched into Downloads: install media ([name] its machine), or a file of the download act ([name] `file:PATH`,
 * [again] the act, for Again). [uri]: where it is once done, for Open with and Share.
 */
data class MediaFetch(
    val name: String,
    val file: String,
    val done: Long,
    val total: Long,
    val state: String,
    val problem: Problem? = null,
    val uri: String = "",
    val again: io.github.derlocke_ng.kiwi.core.Act.Fetch? = null,
    /** Files out of a backup: no sum to check and nothing to go on with, whole or not kept at all. */
    val ofBackup: Boolean = false,
    /** Why not, in the control node's own words. */
    val said: String? = null,
)

/** Files of a backup that turned out to be much, asked about before the first byte is written: a folder's size is known to the control node only. */
class MuchOfBackup(val path: String, val q: String, val name: String, val length: Long, val to: android.net.Uri?)

/** A folder of a backup as it was opened ([id]: this one, apart from every other). */
class BackupFolder(val id: Long, val ask: io.github.derlocke_ng.kiwi.core.BackupAsk, val answer: io.github.derlocke_ng.kiwi.core.PlaceAnswer)

/**
 * A look into a backup: the [folders] opened one after another, the last one shown; whether one is being opened ([asking]), or why
 * it was not. [ticked]: what is chosen in the folder [at], with its bytes (none: a folder). In memory only: it names a person's files.
 */
class BackupLook(
    val folders: List<BackupFolder> = emptyList(),
    val asking: Boolean = false,
    val problem: Problem? = null,
    val detail: String? = null,
    val at: String = "",
    val ticked: Map<String, Long?> = emptyMap(),
) {
    fun with(
        folders: List<BackupFolder> = this.folders, asking: Boolean = false, problem: Problem? = null, detail: String? = null,
        at: String = this.at, ticked: Map<String, Long?> = this.ticked,
    ) = BackupLook(folders, asking, problem, detail, at, ticked)
}

/** Where joining with a phone's one code is: its one-time VPN, the join, its own place on the VPN. */
enum class JoinStep {
    Vpn, Join,

    /** Joined, and waiting for a yes from a device that is in. */
    Waits,
    OwnPlace,
}

/** What was read from the control node since the last unlock. */
data class Seen(
    val loading: Boolean = false,
    val network: Network? = null,
    val look: Look? = null,
    val problem: Problem? = null,
    val detail: String? = null,
)

/** A job of the control node, as its screen follows it: how it is, and its log so far. */
data class Followed(
    val id: String,
    val job: Job? = null,
    val text: String = "",
    val offset: Long = 0,
    val state: String = "",
    val problem: Problem? = null,
    val detail: String? = null,
    /** The problem is the connection's, for a moment: it is asked again. */
    val passing: Boolean = false,
    /** Since when (elapsed ms) the control node has not answered: it restarts, a count is shown. */
    val awaySince: Long = 0,
    /** What it waits for in the control node's queue, in its words; "" once it began. */
    val waits: String = "",
) {
    val ended: Boolean get() = state in Jobs.ENDED || (problem != null && !passing)
}

/** A word on how something the owner did here ended, shown once at the foot of the screen. */
class Notice(val what: What, val job: Job? = null, val id: String = "", val state: String = "") {
    enum class What {
        Saved, SavedApplying, Done, JobEnded,

        /** The machine ([id]) that was waited for runs again: said with one vibration too. */
        Back,

        /** The new controller [id] was allowed, or refused, from here. */
        Allowed, Refused,

        /** The machine [id] was let in from its new address, once. */
        AllowedOnce,

        /** What was done, about [id] where it names one. */
        Removed, Withdrawn, Deleted, Muted, Published, FullTunnel, SplitTunnel,

        /** The spare [id] is the control node now. */
        TookOver,

        /** The control node's own sentence, in [id]. */
        Said,
    }
}

/** Something asked of the control node for one screen. */
data class Shown<T>(
    val loading: Boolean = false,
    val value: T? = null,
    val problem: Problem? = null,
    val detail: String? = null,
)

class SessionViewModel @JvmOverloads constructor(
    app: Application,
    private val restore: androidx.lifecycle.SavedStateHandle,
    /** What guards this phone's key: Android's Keystore, but in a test. (Android makes this class by its first two.) */
    private val vault: io.github.derlocke_ng.kiwi.core.Vault = KeystoreVault(app),
) : AndroidViewModel(app) {
    companion object {
        /** How long a join's own key may go without a handshake before the one-time place carries the phone again. */
        const val OWN_KEY_WAIT_MS = 20_000L

        /** A master that did not load the own key at once takes it within ten seconds (kiwi-server 543). */
        const val OWN_KEY_LATE_MS = 10_000L

        /** A join waits for a yes this long at most: the invite's fifteen minutes, and a little. */
        const val JOIN_WAITS_MS = 16 * 60 * 1000L

        /** After a cut connection a restoring machine is asked so often, five seconds apart: as long as a restore may take. */
        const val RESTORE_LOOKS = 180

        /** The control page starting anew may refuse this phone so often before its word counts. */
        const val RESTORE_REFUSED = 12
        const val JOIN_ASK_EVERY_S = 3

        /** How often a phone that joins by login asks where that stands. */
        const val LOGIN_ASK_EVERY_MS = 2_000L
        const val APP_LOG = 100
        const val PERSON_ASK_MS = 5_000L
        /** The first machine and the hoster's sign-in, kept in the saved state while the first run goes on. */
        private const val SAVED_STARTER = "first-run-starter"
        private const val SAVED_HOSTER = "first-run-hoster"

        /** Android 17: the first to keep apps off the local network until the owner allows it. */
        const val LOCAL_NETWORK_SINCE = 37

        private const val FOLLOW_MS = 1500L

        /** How often, a second apart, an adoption is asked whether it waits for the host key: with the form still there, and after that. */
        private const val KEY_LOOKS = 15
        private const val KEY_LOOKS_LATE = 600

        /** A job started here whose screen was left: how it ended is looked for this often, this long. */
        private const val QUIET_EVERY_MS = 5_000L
        private const val QUIET_TRIES = 1440

        /** While the starter stick checks its disks or installs: how often it is looked at. */
        private const val STICK_EVERY_MS = 4_000L

        /** Unlocking, the control node silent this long: what the phone can open itself is shown beside it. */
        private const val SILENT_AFTER_MS = 3_000L

        /** The name of a download out of a backup: one of Kiwi's line on top (`file:…`). */
        private const val BACKUP_FILES = "file:backup"

        /** Files out of a backup are asked about from here on, where their size was not known when they were chosen. */
        private const val MUCH = 1_000_000_000L

        /** Kept free on the phone beside a download. */
        private const val ROOM_LEFT = 200_000_000L

        /** So many folders of a backup are remembered for Back. */
        private const val FOLDERS_KEPT = 40

        /** A new device on the VPN: asked every 5 s for 20 minutes, as the page does. */
        private const val ON_VPN_EVERY_MS = 5_000L
        private const val ON_VPN_FOR_MS = 20 * 60_000L

        /** While the control node is silent: whether it answers again, asked this often; and the boot systems looked at. */
        private const val BACK_EVERY_MS = 4_000L
        private const val SILENT_EVERY_MS = 3_000L

        /** How often a page that is silent at its address is looked for at the names it may have by now. */
        private const val ELSEWHERE_EVERY_MS = 60_000L

        /** The phone's own way to an address, but in a test. */
        @Volatile
        internal var names: (String) -> Array<java.net.InetAddress> = java.net.InetAddress::getAllByName
        private const val SLOW_S = 20L
        private const val BUSY_AGAIN_MS = 60_000L

        /** Silent this long, the spare control node is looked for, and again every so often. */
        private const val SPARE_AFTER_MS = 20_000L
        private const val SPARE_EVERY_MS = 10_000L
        private const val TAKE_EVERY_MS = 1_500L

        /** A takeover that ended says nothing until the new control node is up: this many looks at most. */
        private const val TAKE_LOOKS = 160
        private const val LOOK_EVERY_MS = 5_000L

        /** A master is asked who dials from a new address this often: each question is a login there. */
        private const val DIALS_EVERY_MS = 20_000L

        /** A machine dials its masters every 20 seconds: so long its tunnel is asked for before its password goes there. */
        private const val TUNNEL_FOR_MS = 30_000L
        private const val TUNNEL_STEP_MS = 3_000L

        /** A machine just opened is not looked at again for this long: it boots on. */
        private const val OPENED_FOR_MS = 2 * 60_000L

        /** One waits: it is looked at less, as each look opens a connection to its boot system. */
        private const val LOOK_WAITS_MS = 20_000L

        /** A planned restart of the control node begins within this. */
        private const val GOES_WITHIN_MS = 60_000L
        private const val HELD_AFTER_MS = 2 * 60_000L

        /** How often the network's CA is asked again while logged in (a rotation's overlap lasts a day or more). */
        private const val CA_EVERY_MS = 30 * 60_000L

        /** What says only that nothing answered. */
        /** A new address of the control page that did not answer yet: asked again after this. */
        private const val PAGE_EVERY_MS = 10 * 60_000L

        private val SILENT = setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress)

        /** What a connection says for a moment: a job's log is asked for again after it. */
        private val PASSING = setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress, Problem.NoLocalNetwork, Problem.BadAnswer, Problem.NotInCharge)

        /** What of a job's log the screen keeps: the end of a long one. */
        private const val LOG_KEPT = 200_000
    }

    /** Finds the addresses of the network's names, for the app's connections and the pages inside it. */
    val lookup = Lookup(own = { names(it) }, servers = ::dnsServers)
    private val phone = io.github.derlocke_ng.kiwi.lock.phoneOf(app, vault, lookup)

    // the control node at its LAN address when the VPN's path fails (kiwi-server 711): kept per network, its
    // sockets bound to the Wi-Fi
    private val lanPrefs = app.getSharedPreferences("control-lan", android.content.Context.MODE_PRIVATE)

    init {
        lookup.beside.sockets = io.github.derlocke_ng.kiwi.unlock.LanSockets(app, lookup.beside)
    }

    /** The LAN addresses kept for [membership]'s control node, given to the lookup before logging in there. */
    private fun besideFor(membership: Membership) {
        val host = runCatching { java.net.URI(membership.url).host }.getOrNull() ?: return
        lookup.beside.set(host, lanPrefs.getString(membership.url, "").orEmpty().split(',').filter { it.isNotBlank() })
    }

    /** What a person called the network (kiwi-server 2.454): shown only while logged in, kept nowhere. */
    var networkName: io.github.derlocke_ng.kiwi.core.NetworkName? by mutableStateOf(null)
        private set

    /** After a login: where the control node says it is on its LAN, kept for the next time the VPN's path fails. */
    private fun lookAtLan(now: Session.In) {
        viewModelScope.launch {
            val where = runCatching { io { io.github.derlocke_ng.kiwi.core.Controller.where(now.api) } }.getOrNull() ?: return@launch
            if (stillIn(now)) networkName = where.name
            lanPrefs.edit().putString(now.membership.url, where.lan.joinToString(",")).apply()
            besideFor(now.membership)
        }
        // whose this phone is, for the lock screen's "Logged in as": asked at every login, as another admin may have changed it meanwhile
        viewModelScope.launch {
            val me = runCatching { io { io.github.derlocke_ng.kiwi.core.Me.read(now.api) } }.getOrNull() ?: return@launch
            if (stillIn(now)) belongsTo(me.name)
        }
    }

    /** The part for the people who use a network: apart from the controller's. */
    private val visitor = Visitor(File(app.filesDir, "network.json"), lookup)

    /**
     * The DNS servers of the networks the phone is on, the one in use first. The control node's
     * name is asked of them where the phone's own resolver gives nothing (core's Lookup).
     */
    private fun dnsServers(): List<InetAddress> {
        val networks = getApplication<Application>().getSystemService(ConnectivityManager::class.java) ?: return emptyList()
        val inUse = networks.activeNetwork
        @Suppress("DEPRECATION")
        val all = listOfNotNull(inUse) + networks.allNetworks.filter { it != inUse }
        return all.flatMap { networks.getLinkProperties(it)?.dnsServers.orEmpty() }.distinct()
    }

    var session: Session by mutableStateOf(Session.Starting)
        private set

    var seen: Seen by mutableStateOf(Seen())
        private set

    var activity: Shown<Activity> by mutableStateOf(Shown())
        private set

    /** The logins of one machine, by its name, while its page shows them. With passwords: never kept longer. */
    var logins: Pair<String, Shown<List<Login>>>? by mutableStateOf(null)
        private set

    /** The devices on the VPN and the groups a new one may go into, for the VPN's screen. */
    var devices: Shown<DeviceList> by mutableStateOf(Shown())
        private set

    /** The network's accounts, for their screen. */
    var accounts: Shown<AccountsView> by mutableStateOf(Shown())
        private set

    /** What the control node showed this once (a code, a link): until the owner closes it. */
    var shownOnce: ShownOnce? by mutableStateOf(null)
        private set

    /** Whether an account's button is being done: one at a time. */
    var accountBusy: Boolean by mutableStateOf(false)
        private set

    fun readAccounts() {
        val now = session as? Session.In ?: return
        if (accounts.loading) return
        accounts = accounts.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            accounts = try {
                Shown(value = io { Accounts.read(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else accounts.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** One of the Accounts page's buttons; what it shows once is shown, and the page read again. */
    fun account(op: AccountOp) {
        val now = session as? Session.In ?: return
        if (accountBusy) return
        accountBusy = true
        accounts = accounts.copy(problem = null, detail = null)
        viewModelScope.launch {
            try {
                shownOnce = io {
                    when (op) {
                        is AccountOp.Accept -> Accounts.accept(now.api, op.hint, op.jabber)
                        is AccountOp.Deny -> Accounts.deny(now.api, op.hint, op.jabber)
                        is AccountOp.Withdraw -> Accounts.withdraw(now.api, op.hint, op.jabber)
                        is AccountOp.Invite -> Accounts.invite(now.api, op.note, op.uses, op.days, op.jabber)
                        is AccountOp.Create -> Accounts.create(now.api, op.name)
                        is AccountOp.Link -> Accounts.link(now.api, op.name)
                        is AccountOp.Delete -> Accounts.delete(now.api, op.name)
                        is AccountOp.Member -> Accounts.member(now.api, op.group, op.name, op.on)
                    }
                }
                accountBusy = false
                readAccounts()
            } catch (e: KiwiException) {
                accountBusy = false
                if (!loggedOut(now, e)) accounts = accounts.copy(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** Who opens whom: how each machine's disk opens. */
    var disks: Shown<List<DiskOpens>> by mutableStateOf(Shown())
        private set

    /** The firmware updates fwupd offers on the machine whose page is open: (its name, the offer or null). */
    var firmware: Pair<String, FirmwareOffer?>? by mutableStateOf(null)
        private set
    private var firmwareRead: kotlinx.coroutines.Job? = null

    fun readFirmware(host: String) {
        val now = session as? Session.In ?: return
        firmwareRead?.cancel()
        if (firmware?.first != host) firmware = null
        firmwareRead = viewModelScope.launch {
            // an offer that cannot be read is no offer: the machine's page says the rest
            val offer = try {
                io { Firmware.of(now.api, host) }
            } catch (e: KiwiException) {
                loggedOut(now, e)
                null
            }
            if (stillIn(now)) firmware = host to offer
        }
    }

    /** A machine's reinstall over the network, for its page: (its name, what was read; null from an older node or unread). */
    var netboot: Pair<String, NetbootState?>? by mutableStateOf(null)
        private set
    private var netbootRead: kotlinx.coroutines.Job? = null

    fun readNetboot(host: String) {
        val now = session as? Session.In ?: return
        netbootRead?.cancel()
        if (netboot?.first != host) netboot = null
        netbootRead = viewModelScope.launch {
            // what cannot be read is not offered: the ⋮ has no entry, the page no line
            val read = try {
                io { Netboot.state(now.api, host) }
            } catch (e: KiwiException) {
                loggedOut(now, e)
                null
            }
            if (stillIn(now)) netboot = host to read
        }
    }

    /** Reinstall [host] over the network ([restart]: at once), or [cancel] the one that waits; [then] gets the job. */
    fun netboot(host: String, cancel: Boolean, restart: Boolean, then: (id: String) -> Unit) {
        val now = session as? Session.In ?: return
        // one at a time: a second tap would ask twice
        if (starting) return
        starting = true
        startProblem = null
        viewModelScope.launch {
            try {
                val job = io { if (cancel) Netboot.cancel(now.api, host) else Netboot.start(now.api, host, restart) }
                readNetboot(host)
                then(job)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) startProblem = e.told() to e.detail
                readNetboot(host)
            } finally {
                starting = false
            }
        }
    }

    /** A machine's parts, where they can go and what is kept ready elsewhere: (its name, what was read; null from an older node). */
    var moves: Pair<String, MoveChoice?>? by mutableStateOf(null)
        private set
    private var movesRead: kotlinx.coroutines.Job? = null

    /** The machine whose moves could not be read (older control node, no answer): said, with Try again. */
    var movesFailed: String? by mutableStateOf(null)
        private set

    fun readMoves(host: String) {
        val now = session as? Session.In ?: return
        movesRead?.cancel()
        movesFailed = null
        if (moves?.first != host) moves = null
        movesRead = viewModelScope.launch {
            val read = try {
                io { Moves.choice(now.api, host) }
            } catch (e: KiwiException) {
                loggedOut(now, e)
                null
            }
            if (stillIn(now)) {
                moves = host to read
                if (read == null) movesFailed = host
            }
        }
    }

    /** What a move would do, asked before it is done. */
    var movePlan: Shown<MovePlan> by mutableStateOf(Shown())
        private set
    private var movePlanRead: kotlinx.coroutines.Job? = null

    fun readMovePlan(host: String, part: String, to: String, gone: Boolean) {
        val now = session as? Session.In ?: return
        movePlanRead?.cancel()
        movePlan = Shown(loading = true)
        movePlanRead = viewModelScope.launch {
            val read = try {
                Shown(value = io { Moves.plan(now.api, host, part, to, gone) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else Shown(problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) movePlan = read
        }
    }

    /** The plan goes when the choice changes or its screen closes. */
    fun forgetMovePlan() {
        movePlanRead?.cancel()
        movePlan = Shown()
    }

    /** Keep it ready: [to] keeps [part] of [host] ready, then both are applied; the job is followed. */
    fun keepReady(host: String, part: String, to: String, then: (id: String) -> Unit) {
        val now = session as? Session.In ?: return
        if (starting) return
        starting = true
        startProblem = null
        viewModelScope.launch {
            try {
                then(io { Moves.keepReady(now.api, host, part, to) })
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) startProblem = e.told() to e.detail
            } finally {
                starting = false
            }
        }
    }

    /** What Add offers (what it is, the groups), and what it gave, shown once. */
    var addChoices: Shown<AddChoices> by mutableStateOf(Shown())
        private set
    var added: Added? by mutableStateOf(null)
        private set
    var addProblem: Pair<Problem, String?>? by mutableStateOf(null)
        private set
    var adding by mutableStateOf(false)
        private set

    fun readAdd() {
        val now = session as? Session.In ?: return
        if (addChoices.loading) return
        addProblem = null
        addChoices = addChoices.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Add.choices(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else addChoices.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) addChoices = read
        }
    }

    fun add(kind: String, name: String, group: String, manage: Boolean, everything: Boolean, person: String?, account: Map<String, String> = emptyMap()) {
        val now = session as? Session.In ?: return
        if (adding) return
        adding = true
        addProblem = null
        viewModelScope.launch {
            try {
                // (without a master there is no VPN to put it on, and nothing to wait for on it)
                val vpn = addChoices.value?.vpn != false
                val got = io { Add.add(now.api, kind, name, group, manage, everything, person, vpn, account) }
                if (stillIn(now)) {
                    added = got
                    addedName = if (vpn) name else ""
                    if (got.link.isNotEmpty() || got.invite.isNotEmpty()) invited()
                }
            } catch (e: io.github.derlocke_ng.kiwi.core.AccountMade) {
                // its reset link is given this once: it stays until this Add is through, whatever comes after
                if (stillIn(now)) {
                    accountMade = e
                    addChoices = addChoices.copy(value = addChoices.value?.with(e.person))
                    addProblem = Problem.Refused to e.said
                }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) addProblem = e.told() to e.detail
            } finally {
                adding = false
            }
        }
    }

    /** The account was made and the device was not: whose the next try is, and the link that sets its password. */
    var accountMade: io.github.derlocke_ng.kiwi.core.AccountMade? by mutableStateOf(null)
        private set

    /** What Add gave is seen: it goes (a code or a config is shown once). */
    fun addedSeen() {
        added = null
        accountMade = null
        stopOnVpn()
    }

    /** The name of what Add gave, for whether it is on the VPN yet. */
    var addedName: String by mutableStateOf("")
        private set

    /**
     * Whether a device added for another phone is on the VPN yet (kiwi-server 722), as the page asks after its QR
     * code: every 5 s for up to 20 minutes. Null: not asked, or the control node cannot tell.
     */
    var onVpn: OnVpn? by mutableStateOf(null)
        private set
    private var onVpnAsking: kotlinx.coroutines.Job? = null

    enum class OnVpn { Waiting, There, NotYet }

    fun watchOnVpn(name: String) {
        val now = session as? Session.In ?: return
        onVpnAsking?.cancel()
        onVpn = null
        onVpnAsking = viewModelScope.launch {
            val until = android.os.SystemClock.elapsedRealtime() + ON_VPN_FOR_MS
            var told = false
            while (stillIn(now)) {
                val seen = try {
                    io { Devices.seen(now.api, name) }
                } catch (e: KiwiException) {
                    if (loggedOut(now, e)) return@launch
                    null
                }
                when {
                    seen != null && seen > 0 -> { onVpn = OnVpn.There; return@launch }
                    seen != null -> { told = true; onVpn = OnVpn.Waiting }
                    // never told (an older control node, no master answers): no row
                    !told -> { onVpn = null; return@launch }
                }
                if (android.os.SystemClock.elapsedRealtime() >= until) { onVpn = OnVpn.NotYet; return@launch }
                kotlinx.coroutines.delay(ON_VPN_EVERY_MS)
            }
        }
    }

    fun stopOnVpn() {
        onVpnAsking?.cancel()
        onVpn = null
    }

    /** The invites that are out, for Controllers. */
    var invites: Shown<List<InviteOut>> by mutableStateOf(Shown())
        private set

    fun readInvites() {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Add.invites(now.api) })
            } catch (e: KiwiException) {
                // an older control node lists none
                if (loggedOut(now, e) || e.problem == Problem.OldControlNode) Shown() else Shown(problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) invites = read
        }
    }

    fun withdrawInvite(id: String) {
        val now = session as? Session.In ?: return
        // one at a time; what went wrong is said under the invites
        if (invites.loading) return
        invites = invites.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Add.withdraw(now.api, id) }).also { if (stillIn(now)) notice = Notice(Notice.What.Withdrawn) }
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else invites.copy(problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) invites = read
        }
    }

    /** Add a machine: the page's form, what was added (its next step), what was wrong. */
    var machineForm: Shown<AddMachineForm> by mutableStateOf(Shown())
        private set
    var machineAdded: AddedMachine? by mutableStateOf(null)
        private set
    var machineWrong: Map<String, String> by mutableStateOf(emptyMap())
        private set
    var machineProblem: Pair<Problem, String?>? by mutableStateOf(null)
        private set
    var machineHoster: HosterSignIn? by mutableStateOf(null)
        private set
    private var machineHosterFollow: kotlinx.coroutines.Job? = null

    /** It is added, but was not taken over: why, in the control node's words, and the job that says more. */
    var machineFailed: Pair<String, String>? by mutableStateOf(null)
        private set

    /** The machine's SSH host key that somebody has to compare before its password is sent ([machineKeyIs], [machineKeyNot]). */
    var machineKey: AdoptKey? by mutableStateOf(null)
        private set

    /** The form that waits for that answer, its password in it: here only, and gone with the answer, the screen and the lock. */
    private var machineKeyForm: ((fingerprint: String) -> Unit)? = null
    private var machineFollow: kotlinx.coroutines.Job? = null

    fun readMachineForm() {
        val now = session as? Session.In ?: return
        if (machineForm.loading) return
        machineForm = machineForm.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Provision.form(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else machineForm.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) machineForm = read
        }
    }

    fun addMachine(kind: String, way: AddWay, fields: Map<String, String>, apps: Map<String, List<String>>, checks: Map<String, Boolean> = emptyMap()) {
        val now = session as? Session.In ?: return
        if (adding) return
        adding = true
        machineProblem = null
        machineWrong = emptyMap()
        machineFollow?.cancel()
        machineFollow = viewModelScope.launch {
            val mine = coroutineContext[kotlinx.coroutines.Job]
            try {
                val got = io { Provision.submit(now.api, kind, way, fields, apps, checks) }
                val job = got.job?.takeIf { way.form == "debian" }
                // (an older control node never asks: nothing to wait for)
                val looks = if (machineForm.value?.asksKey == true) KEY_LOOKS else 0
                var last: Job? = null
                // whether it asks for the host key shows within seconds; what takes longer goes on by itself
                for (look in 0..Int.MAX_VALUE) {
                    last = job?.let { runCatching { io { Jobs.get(now.api, it) } }.getOrNull() }
                    if (!stillIn(now)) return@launch
                    val ended = job == null || last?.state in Jobs.ENDED
                    if (ended || (look == looks && machineAdded == null)) {
                        last?.let(AdoptKey::of)?.let { key ->
                            machineAdded = null
                            machineKeyForm = { print -> addMachine(kind, way, fields + ("fingerprint" to print), apps, checks) }
                            machineKey = key
                            return@launch
                        }
                        if (machineAdded == null) machineAdded = got
                        if (job != null && last?.state == "failed") machineFailed = last.error to job
                        adding = false
                        refresh(quiet = true)
                    }
                    if (ended || look >= KEY_LOOKS_LATE) break
                    delay(1_000)
                }
            } catch (e: FormRefused) {
                machineWrong = e.wrong
                machineProblem = Problem.Refused to e.said
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) machineProblem = e.told() to e.detail
            } finally {
                if (machineFollow === mine) adding = false
            }
        }
    }

    /** It is this machine's key: asked again with it, and with the password that was typed. */
    fun machineKeyIs(fingerprint: String) {
        val send = machineKeyForm ?: return
        machineKeyNot()
        send(fingerprint)
    }

    /** Not its key, or not now: nothing was sent to the machine, and the form stands as it was. */
    fun machineKeyNot() {
        machineKeyForm = null
        machineKey = null
    }

    /** The screen was left: no question comes any more, and what was typed is gone. What the control node does goes on. */
    fun machineKeyLeft() {
        if (machineFollow?.isActive == true) {
            machineFollow?.cancel()
            adding = false
        }
        machineFollow = null
        machineKeyNot()
    }

    /** A new Add a machine: nothing of the last one. */
    fun machineAddAgain() {
        machineKeyLeft()
        machineAdded = null
        machineFailed = null
        machineWrong = emptyMap()
        machineProblem = null
        machineHosterFollow?.cancel()
        machineHoster = null
    }

    /** Sign in at the hoster; its page opens in the browser; its servers are listed when it is done. */
    fun machineHosterLogin(provider: String, keys: Map<String, String> = emptyMap(), open: (String) -> Unit) {
        val now = session as? Session.In ?: return
        if (machineHosterFollow?.isActive == true) return
        machineHosterFollow = viewModelScope.launch {
            try {
                var signIn = io { Provision.hosterLogin(now.api, provider, keys) }
                machineHoster = signIn
                if (signIn.url.isNotEmpty()) open(signIn.url)
                repeat(300) {
                    if (signIn.state in setOf("listed", "failed")) return@launch
                    delay(3000)
                    signIn = io { Provision.hosterState(now.api, provider, signIn.handle) }
                    if (stillIn(now)) machineHoster = signIn
                }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) machineProblem = e.told() to e.detail
            }
        }
    }

    /** A machine's install media, as the control node has it: (its name, what it is). */
    var media: Pair<String, MediaInfo?>? by mutableStateOf(null)
        private set

    fun readMedia(name: String, desktop: Boolean = false) {
        val now = session as? Session.In ?: return
        val key = mediaKey(name, desktop)
        if (media?.first != key) media = null
        viewModelScope.launch {
            // an older control node has none to show; anything else is said, not waited for
            val read = try {
                io { Provision.media(now.api, name, desktop) }
            } catch (e: KiwiException) {
                if (e.problem == Problem.OldControlNode) MediaInfo("absent", null, "", "", "") else MediaInfo("unknown", null, "", "", "")
            }
            if (stillIn(now)) media = key to read
        }
    }

    /** A machine's media by its name, a desktop's by "desktop:" and its name: the two may share a name. */
    fun mediaKey(name: String, desktop: Boolean) = if (desktop) "desktop:$name" else name

    fun makeMedia(name: String, make: Boolean, then: (id: String) -> Unit, desktop: Boolean = false) {
        val now = session as? Session.In ?: return
        // one at a time: a second tap would make it twice (a desktop's join code anew)
        if (starting) return
        starting = true
        viewModelScope.launch {
            try {
                val job = io { Provision.mediaDo(now.api, name, make, desktop) }
                readMedia(name, desktop)
                if (job != null) then(job)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) startProblem = e.told() to e.detail
            } finally {
                starting = false
            }
        }
    }

    /** A desktop's install settings, for its page. */
    var desktopInstall: Pair<String, Shown<DesktopInstall>>? by mutableStateOf(null)
        private set
    var desktopWrong: Map<String, String> by mutableStateOf(emptyMap())
        private set

    fun readDesktopInstall(name: String) {
        val now = session as? Session.In ?: return
        desktopWrong = emptyMap()
        desktopInstall = name to Shown(loading = true, value = desktopInstall?.takeIf { it.first == name }?.second?.value)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { DesktopInstalls.read(now.api, name) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else Shown(problem = e.told(), detail = e.detail)
            }
            if (stillIn(now) && desktopInstall?.first == name) desktopInstall = name to read
        }
    }

    fun saveDesktopInstall(name: String, changes: Map<String, String>, network: Triple<String, String, String>?, dhcp: Boolean?, wifiSsid: String?, wifiPassword: String, noWifi: Boolean) {
        val now = session as? Session.In ?: return
        val before = desktopInstall?.takeIf { it.first == name }?.second ?: return
        desktopWrong = emptyMap()
        desktopInstall = name to before.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { DesktopInstalls.save(now.api, name, changes, network, dhcp, wifiSsid, wifiPassword, noWifi) }).also { if (stillIn(now)) notice = Notice(Notice.What.Saved) }
            } catch (e: FormRefused) {
                desktopWrong = e.wrong
                before.copy(loading = false, problem = Problem.Refused, detail = e.said)
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else before.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (stillIn(now) && desktopInstall?.first == name) desktopInstall = name to read
        }
    }

    /** Linking another network: busy, what it said, one linked already (its name), what went wrong. */
    var linking by mutableStateOf(false)
        private set
    var linkedNow: Linked? by mutableStateOf(null)
        private set
    var linkedAlready: String? by mutableStateOf(null)
        private set
    var linkProblem: Pair<Problem, String?>? by mutableStateOf(null)
        private set

    /** This network's link file, handed to [share] (the phone's share sheet). */
    fun shareLinkFile(share: (String) -> Unit) {
        val now = session as? Session.In ?: return
        if (linking) return
        linking = true
        linkProblem = null
        viewModelScope.launch {
            try {
                share(io { Federation.linkFile(now.api) })
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) linkProblem = e.told() to e.detail
            } finally {
                linking = false
            }
        }
    }

    /** Take another network's link file; [again] takes one linked already anew. */
    fun takeLinkFile(card: String, again: Boolean) {
        val now = session as? Session.In ?: return
        if (linking) return
        linking = true
        linkProblem = null
        linkedAlready = null
        // a take before is not this one's answer
        linkedNow = null
        viewModelScope.launch {
            try {
                linkedNow = io { Federation.take(now.api, card, again) }
            } catch (e: LinkedAlready) {
                linkedAlready = e.network.ifEmpty { "?" }
                linkProblem = Problem.Refused to e.said
            } catch (e: FormRefused) {
                linkProblem = Problem.Refused to (e.wrong["card"] ?: e.said)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) linkProblem = e.told() to e.detail
            } finally {
                linking = false
            }
        }
    }

    fun linkAgain() {
        linkedNow = null
        linkedAlready = null
        linkProblem = null
    }

    /** The download under way or last ended; only one at a time. */
    var mediaFetch: MediaFetch? by mutableStateOf(null)
        private set
    private var fetching: kotlinx.coroutines.Job? = null
    @Volatile private var stopFetch = false
    private val fetched = app.getSharedPreferences("media", Context.MODE_PRIVATE)

    /**
     * Fetch a machine's install media into the phone's Downloads, from where it stopped before;
     * its SHA-256 checked against the control node's before it is shown there.
     */
    fun fetchMedia(name: String, desktop: Boolean = false) {
        val now = session as? Session.In ?: return
        if (fetching?.isActive == true) return
        stopFetch = false
        fetching = viewModelScope.launch {
            val info = try {
                io { Provision.media(now.api, name, desktop) }
            } catch (e: KiwiException) {
                mediaFetch = MediaFetch(mediaKey(name, desktop), "", 0, 0, "failed", e.told())
                return@launch
            }
            if (info.state != "ready") {
                mediaFetch = MediaFetch(mediaKey(name, desktop), info.file, 0, info.size ?: 0, "failed", if (info.state == "building") Problem.MediaBuilding else Problem.NoMedia)
                return@launch
            }
            val file = info.file.ifEmpty { "$name.${info.kind.ifEmpty { "iso" }}" }
            fetchInto(now, mediaKey(name, desktop), Provision.mediaPath(name, desktop), file, info.size ?: 0, info.sha256, Problem.NoMedia)
        }
    }

    /** A file of the control node's download act (a board's image, a backup) into Downloads: as install media are. */
    fun fetchFile(f: io.github.derlocke_ng.kiwi.core.Act.Fetch) {
        val now = session as? Session.In ?: return
        if (fetching?.isActive == true) return
        stopFetch = false
        fetching = viewModelScope.launch {
            fetchInto(now, "file:" + f.path, f.path, f.name, f.size, f.sha256, Problem.NoFile, again = f)
        }
    }

    /**
     * A big file into the phone's Downloads, from where it stopped before, never held in memory; its SHA-256 checked
     * against the control node's before it is shown there, and deleted where it differs. Kept alive by [FetchService]
     * meanwhile, its progress in a notification.
     */
    private suspend fun fetchInto(
        now: Session.In,
        name: String,
        path: String,
        file: String,
        size: Long,
        sha256: String,
        missing: Problem,
        again: io.github.derlocke_ng.kiwi.core.Act.Fetch? = null,
    ) {
        mediaFetch = MediaFetch(name, file, 0, size, "running", again = again)
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        val key = "$name $sha256"
        FetchService.begin(app, file, size)
        var noted = 0L
        try {
            val (uri, from) = io { downloadTarget(resolver, key, file) }
            val got = io {
                now.api.download(
                    path, from,
                    open = { append -> resolver.openOutputStream(uri, if (append) "wa" else "wt") ?: throw KiwiException(Problem.Unexpected) },
                    // how far is the file's own size (resumed from it): nothing written per megabyte besides
                    onProgress = { done, total ->
                        val all = if (total > 0) total else size
                        mediaFetch = mediaFetch?.copy(done = done, total = all)
                        val at = System.currentTimeMillis()
                        if (at - noted >= 1000) {
                            noted = at
                            FetchService.progress(app, file, done, all)
                        }
                    },
                    // stopped by the owner (here or in the notification), by a lock, or with the app
                    stop = { stopFetch || FetchService.stopAsked || fetching?.isCancelled == true },
                    sha256 = sha256,
                    missing = missing,
                )
            }
            // the whole file, checked against the control node's sum before it is shown in Downloads
            val sum = io { resolver.openInputStream(uri)?.use { sha256Of(it) }.orEmpty() }
            val expected = got.sha256.ifEmpty { sha256 }
            if (expected.isNotEmpty() && sum != expected) {
                io { runCatching { if (uri.scheme == "file") File(uri.path.orEmpty()).delete() else resolver.delete(uri, null, null) } }
                forgetTarget(key)
                mediaFetch = mediaFetch?.copy(state = "failed", problem = Problem.WrongSum)
                return
            }
            io { publishTarget(resolver, uri) }
            // before Android 10 the file is in Kiwi's own folder, not in Downloads: said so
            mediaFetch = mediaFetch?.copy(state = if (Build.VERSION.SDK_INT >= 29) "done" else "done-own", uri = uri.toString())
        } catch (e: KiwiException) {
            mediaFetch = mediaFetch?.copy(state = if (e.problem == Problem.Stopped) "stopped" else "failed", problem = e.told().takeIf { e.problem != Problem.Stopped })
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Kiwi was locked: said as stopped, it goes on from there. Left "running", its wheel turned for ever, with no way to close it
            mediaFetch = mediaFetch?.copy(state = "stopped")
            throw e
        } catch (e: Exception) {
            // the file went away under it, or Downloads refused: said, never a crash
            mediaFetch = mediaFetch?.copy(state = "failed", problem = Problem.Unexpected)
        } finally {
            FetchService.end(app)
        }
    }

    /** What is looked at of a backup; gone with its screen and with the lock. */
    var backup: BackupLook by mutableStateOf(BackupLook())
        private set
    private var backupAsked: kotlinx.coroutines.Job? = null
    private var backupCount = 0L

    /** Open what [ask] names: under the folder shown ([deeper]) or in its place. One opened before, above it, is shown as it was. */
    fun openBackup(ask: io.github.derlocke_ng.kiwi.core.BackupAsk, deeper: Boolean) {
        val now = session as? Session.In ?: return
        backupAsked?.cancel()
        backup.folders.indexOfLast { it.ask == ask }.takeIf { it >= 0 }?.let { n ->
            backup = backup.with(folders = backup.folders.take(n + 1))
            return
        }
        backup = backup.with(asking = true)
        backupAsked = viewModelScope.launch {
            var cancel: () -> Unit = {}
            // cancelled here, the backup server ends too: the connection goes, as with a browser's page that is closed
            val end = launch { try { kotlinx.coroutines.awaitCancellation() } finally { cancel() } }
            try {
                val answer = io { io.github.derlocke_ng.kiwi.core.OpenBackup.look(now.api, ask) { cancel = it } }
                val folder = BackupFolder(++backupCount, ask, answer)
                if (stillIn(now)) backup = backup.with(folders = ((if (deeper) backup.folders else backup.folders.dropLast(1)) + folder).takeLast(FOLDERS_KEPT))
            } catch (e: KiwiException) {
                if (e.problem != Problem.Stopped && !loggedOut(now, e) && stillIn(now)) backup = backup.with(problem = e.told(), detail = e.detail)
            } finally {
                end.cancel()
            }
        }
    }

    /** Cancel while a folder is being opened, and the word of why one was not put away. */
    fun cancelBackup() {
        backupAsked?.cancel()
        backup = backup.with()
    }

    /** One folder back; false: there is none before. */
    fun backInBackup(): Boolean {
        if (backup.asking && backup.folders.isNotEmpty()) {
            cancelBackup()
            return true
        }
        if (backup.folders.size < 2) return false
        backup = backup.with(folders = backup.folders.dropLast(1))
        return true
    }

    fun leaveBackup() {
        backupAsked?.cancel()
        backup = BackupLook()
    }

    /** What is ticked in the folder [at]: another folder's ticks are its own. */
    fun tickInBackup(at: String, ticked: Map<String, Long?>) {
        backup = backup.with(asking = backup.asking, problem = backup.problem, detail = backup.detail, at = at, ticked = ticked)
    }

    /**
     * Files out of a backup, chosen by the person: into the phone's Downloads, or [to] where they said (before Android 10). Written
     * there and nowhere else; what does not come whole is deleted. [label] stands until the control node says the name. Not [sized] (a folder
     * is among them): a gigabyte or more is asked about first ([muchOfBackup]).
     */
    fun fetchFromBackup(path: String, q: String, label: String, to: android.net.Uri? = null, sized: Boolean = true) {
        val now = session as? Session.In ?: return
        if (fetching?.isActive == true) return
        stopFetch = false
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        // (its note is read on a lock screen: no name of a file in it)
        val noted = app.getString(io.github.derlocke_ng.kiwi.R.string.backup_files_note)
        mediaFetch = MediaFetch(BACKUP_FILES, label, 0, 0, "running", ofBackup = true)
        fetching = viewModelScope.launch {
            var cancel: () -> Unit = {}
            var uri: android.net.Uri? = to
            var whole = false
            var much: MuchOfBackup? = null
            FetchService.begin(app, noted, 0)
            // the first byte can take minutes (a ZIP is listed first): Stop has to end that too
            val end = launch {
                try {
                    while (!stopFetch && !FetchService.stopAsked) kotlinx.coroutines.delay(200)
                } finally {
                    cancel()
                }
            }
            var at = 0L
            try {
                io {
                    io.github.derlocke_ng.kiwi.core.OpenBackup.fetch(
                        now.api, path, q,
                        open = { name, length ->
                            mediaFetch = mediaFetch?.copy(file = name, total = length)
                            // said before the first byte, not after half an hour (where the person chose the place, nobody knows its room)
                            val room = if (to == null) roomInDownloads() else Long.MAX_VALUE
                            if (length > room) throw KiwiException(Problem.NoRoom, said = app.getString(io.github.derlocke_ng.kiwi.R.string.backup_no_room, io.github.derlocke_ng.kiwi.ui.fileSize(length), io.github.derlocke_ng.kiwi.ui.fileSize(room)))
                            if (!sized && length >= MUCH) {
                                much = MuchOfBackup(path, q, name, length, to)
                                throw KiwiException(Problem.Stopped)
                            }
                            val place = uri ?: newDownload(resolver, name).also { uri = it }
                            resolver.openOutputStream(place, "wt") ?: throw KiwiException(Problem.NotSaved)
                        },
                        onProgress = { done, total ->
                            mediaFetch = mediaFetch?.copy(done = done, total = total)
                            val t = System.currentTimeMillis()
                            if (t - at >= 1000) {
                                at = t
                                FetchService.progress(app, noted, done, total)
                            }
                        },
                        begun = { cancel = it },
                    )
                    uri?.let { publishTarget(resolver, it) }
                }
                whole = true
                mediaFetch = mediaFetch?.copy(state = "done", uri = uri?.toString().orEmpty())
            } catch (e: KiwiException) {
                if (much != null) {
                    mediaFetch = null
                    muchOfBackup = much
                } else if (!loggedOut(now, e)) mediaFetch = mediaFetch?.copy(state = if (e.problem == Problem.Stopped) "stopped" else "failed", problem = e.told().takeIf { e.problem != Problem.Stopped }, said = e.words)
            } catch (e: kotlinx.coroutines.CancellationException) {
                mediaFetch = mediaFetch?.copy(state = "stopped")
                throw e
            } catch (e: Exception) {
                mediaFetch = mediaFetch?.copy(state = "failed", problem = Problem.NotSaved)
            } finally {
                end.cancel()
                FetchService.end(app)
                if (!whole && much == null) uri?.let { gone ->
                    runCatching { if (gone == to) android.provider.DocumentsContract.deleteDocument(resolver, gone) else resolver.delete(gone, null, null) }
                }
            }
        }
    }

    /** Asked before much of a backup is fetched; null: nothing is asked. */
    var muchOfBackup: MuchOfBackup? by mutableStateOf(null)
        private set

    fun muchOfBackupSaid(yes: Boolean) {
        val much = muchOfBackup ?: return
        muchOfBackup = null
        if (yes) fetchFromBackup(much.path, much.q, much.name, much.to)
        // (the empty file made where the person chose)
        else much.to?.let { runCatching { android.provider.DocumentsContract.deleteDocument(getApplication<Application>().contentResolver, it) } }
    }

    /** What the phone's shared storage takes, a little kept free: a phone filled to its last byte stops working. */
    private fun roomInDownloads(): Long =
        runCatching { (android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path).availableBytes - ROOM_LEFT).coerceAtLeast(0) }.getOrDefault(Long.MAX_VALUE)

    /** A new file in Downloads that nobody sees before it is whole (Android 10 on), of the kind its ending says. Blocks. */
    private fun newDownload(resolver: android.content.ContentResolver, file: String): android.net.Uri {
        if (Build.VERSION.SDK_INT < 29) throw KiwiException(Problem.NotSaved)
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, file)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, io.github.derlocke_ng.kiwi.ui.mimeOf(file))
            put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
        }
        return resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw KiwiException(Problem.NotSaved)
    }

    fun stopMediaFetch() {
        stopFetch = true
    }

    fun mediaFetchSeen() {
        if (fetching?.isActive != true) mediaFetch = null
    }

    /** Where a download goes: one begun before for the same file and sum (and how far it got), or a new one in Downloads. Blocks. */
    private fun downloadTarget(resolver: android.content.ContentResolver, key: String, file: String): Pair<android.net.Uri, Long> {
        fetched.getString(key, null)?.let { saved ->
            val uri = android.net.Uri.parse(saved)
            val there = runCatching { resolver.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull()
            if (there != null && there >= 0) return uri to there
        }
        // a half file of this machine's media of before (made anew since, another sum): gone, not left hidden
        val base = key.substringBeforeLast(' ') + " "
        fetched.all.keys.filter { it.startsWith(base) && it != key }.forEach { old ->
            (fetched.all[old] as? String)?.let { saved ->
                runCatching {
                    val gone = android.net.Uri.parse(saved)
                    if (gone.scheme == "content") resolver.delete(gone, null, null) else gone.path?.let { File(it).delete() }
                }
            }
            fetched.edit().remove(old).apply()
        }
        val uri = if (Build.VERSION.SDK_INT >= 29) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, file)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
            }
            resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw KiwiException(Problem.Unexpected)
        } else {
            // before Android 10: Kiwi's own folder among the phone's files
            val dir = getApplication<Application>().getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: throw KiwiException(Problem.Unexpected)
            android.net.Uri.fromFile(File(dir, file))
        }
        fetched.edit().putString(key, uri.toString()).apply()
        return uri to 0L
    }

    private fun publishTarget(resolver: android.content.ContentResolver, uri: android.net.Uri) {
        if (Build.VERSION.SDK_INT >= 29 && uri.scheme == "content") {
            resolver.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        }
    }

    private fun forgetTarget(key: String) {
        fetched.edit().remove(key).remove("$key done").apply()
    }

    /** The computers that manage the network (the page's Controllers), and the one just removed. */
    var controllers: Shown<ControllersView> by mutableStateOf(Shown())
        private set
    var controllerRemoved: String? by mutableStateOf(null)
        private set

    /** What of the one just removed is still somewhere, in the control node's words. */
    var controllerWarning: String? by mutableStateOf(null)
        private set

    fun readControllers() {
        val now = session as? Session.In ?: return
        if (controllers.loading) return
        controllers = controllers.copy(loading = true, problem = null, detail = null)
        // (one that is still in a boot system stays said: nothing here hears when it is out)
        if (controllerWarning == null) controllerRemoved = null
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Controllers.read(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else controllers.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (!stillIn(now)) return@launch
            controllers = read
            // it says itself what is left, and until when: its word, in place of the one of the removal
            if (read.value?.left != null) {
                controllerWarning = null
                controllerRemoved = null
            }
        }
    }

    fun removeController(name: String) {
        val now = session as? Session.In ?: return
        if (controllers.loading) return
        controllers = controllers.copy(loading = true, problem = null, detail = null)
        controllerRemoved = null
        controllerWarning = null
        viewModelScope.launch {
            val read = try {
                val gone = io { Controllers.remove(now.api, name) }
                if (stillIn(now)) {
                    controllerRemoved = name
                    controllerWarning = gone.warning.takeIf { gone.left == null }
                }
                Shown(value = ControllersView(gone.rows, controllers.value?.rotation, controllers.value?.own == true, gone.left))
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else controllers.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) controllers = read
        }
    }

    /** The store's keys (classic or combined) and what is kept from before a move, as Controllers on the page says. */
    var storeKeys: Shown<StoreKeys> by mutableStateOf(Shown())
        private set

    fun readStore() {
        val now = session as? Session.In ?: return
        if (storeKeys.loading) return
        storeKeys = storeKeys.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Store.read(now.api) })
            } catch (e: KiwiException) {
                // an older control node says nothing of its keys: nothing is shown
                if (loggedOut(now, e) || e.problem == Problem.OldControlNode) Shown() else storeKeys.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) storeKeys = read
        }
    }

    /** The store as it was before the move to combined keys, deleted on the control node. */
    fun deleteOldStore() {
        val now = session as? Session.In ?: return
        if (storeKeys.loading) return
        storeKeys = storeKeys.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            var deleted = false
            val read = try {
                io { Store.deleteOld(now.api) }
                deleted = true
                if (stillIn(now)) notice = Notice(Notice.What.Deleted)
                Shown(value = io { Store.read(now.api) })
            } catch (e: KiwiException) {
                // deleted, but not read again: what was kept is gone all the same
                if (loggedOut(now, e)) Shown() else storeKeys.copy(loading = false, problem = e.told(), detail = e.detail,
                    value = storeKeys.value?.let { if (deleted) it.copy(old = emptyList()) else it })
            }
            if (stillIn(now)) storeKeys = read
        }
    }

    /** Rekey to hybrid from this phone: its step, the new recovery key while it is shown, what the control node said. */
    var rekey: RekeyShown by mutableStateOf(RekeyShown())
        private set

    /** The new key of a rekey whose end is not known, opened while a lock was open. Gone on lock. */
    private var rekeyedKey: AgeKey? = null

    /** The rekey's screen was left while it asked: the recovery key goes from memory when the answer comes. */
    private var rekeyLeft = false

    /** Whether the rekey's form asks for Kiwi's own password: its lock is set. It is kept nowhere, however Kiwi was opened. */
    val rekeyNeedsPassword: Boolean
        get() = (session as? Session.In)?.locks?.contains(Lock.Password) == true

    /** The new recovery key, made here and shown once; kept in memory only until the rekey is done or the screen left. */
    fun rekeyShowKey() {
        if (session !is Session.In || rekey.busy) return
        rekeyLeft = false
        rekey = RekeyShown(step = "key", recovery = AgeKey.new(combined = true).secret)
    }

    fun rekeyClosed() {
        if (rekey.busy) {
            rekeyLeft = true
            return
        }
        // a rekey whose end is not known stays said; the recovery key goes
        rekey = if (rekey.step == "unknown" || rekey.step == "done") rekey.copy(recovery = null) else RekeyShown()
    }

    /** What is shown after an answer, without the recovery key once the screen was left. */
    private fun rekeyAfter(shown: RekeyShown): RekeyShown =
        if (rekeyLeft) shown.copy(recovery = null, step = shown.step.takeIf { it != "key" }.orEmpty()).also { rekeyLeft = false } else shown

    /**
     * Rekey: the phone's new hybrid key is noted beside the old one first, under every lock (Kiwi's
     * own password with [kiwiPassword] where it was not opened with it), then asked for. The control
     * node's yes: the new key holds; its no: nothing changed; no word: asked for by the id.
     */
    fun rekeyNow(typed: String, password: String, kiwiPassword: String? = null) {
        val now = session as? Session.In ?: return
        val secret = rekey.recovery ?: return
        if (rekey.busy || !Rekey.typedRight(secret, typed)) return
        rekey = rekey.copy(busy = true, said = null, problem = null)
        viewModelScope.launch {
            try {
                val recovery = AgeKey.of(secret)
                val key = AgeKey.new(combined = true)
                val id = Rekey.newId()
                val kept = io { phone.rekeyBegin(id, key, kiwiPassword?.takeIf { it.isNotEmpty() }) }
                // locked meanwhile: nothing sent; the next unlock asks about the noted rekey (unknown there: given up)
                if (!stillIn(now)) return@launch
                rekeyedKey = key
                when (val end = io { Rekey.ask(now.api, id, password, key, recovery) }) {
                    is RekeyEnd.Done -> rekeyDone(now, key, end.dropped, kept)
                    is RekeyEnd.NotDone -> {
                        io { phone.rekeyEnded(false) }
                        rekeyedKey = null
                        settleLocks(now.key)
                        rekey = rekeyAfter(rekey.copy(busy = false, said = end.said))
                    }
                    RekeyEnd.NotKnown -> settleRekey(now, key, kept, waitSeconds = 120)
                }
            } catch (e: KiwiException) {
                val pending = runCatching { io { phone.pendingRekey() } }.getOrNull() != null
                // noted and not known: asked again later; not even noted: nothing was sent
                rekey = rekeyAfter(
                    if (pending) {
                        rekey.copy(busy = false, step = "unknown", recovery = null)
                    } else {
                        rekey.copy(busy = false, problem = e.told(), said = e.detail)
                    },
                )
                loggedOut(now, e)
            }
        }
    }

    /** A rekey whose answer did not come: asked again, by its id, with the new key opened at unlock or by Kiwi's password. */
    fun rekeyAskAgain() {
        val now = session as? Session.In ?: return
        if (rekey.busy) return
        rekey = rekey.copy(busy = true, said = null, problem = null)
        viewModelScope.launch {
            val key = rekeyedKey
            if (key == null) {
                // the new key needs a lock opened: Kiwi locked and opened again asks at once
                rekey = rekey.copy(busy = false, problem = Problem.RekeyPending, said = null)
                return@launch
            }
            try {
                settleRekey(now, key, io { phone.rekeyLocks() }, waitSeconds = 0)
            } catch (e: KiwiException) {
                rekey = rekey.copy(busy = false)
                loggedOut(now, e)
            }
        }
    }

    private suspend fun settleRekey(now: Session.In, key: AgeKey, kept: Set<Lock>, waitSeconds: Int) {
        val pending = io { phone.pendingRekey() } ?: return
        val until = System.currentTimeMillis() + waitSeconds * 1000L
        while (stillIn(now)) {
            val end = io {
                // the old login may be over once the rekey is done: logged in with the new key then
                try {
                    Rekey.state(now.api, pending.id, pending.public)
                } catch (e: KiwiException) {
                    if (e.problem != Problem.LoggedOut) throw e
                    Rekey.state(loginHere(now.membership, key), pending.id, pending.public)
                }
            }
            when (end) {
                is RekeyEnd.Done -> return rekeyDone(now, key, end.dropped, kept)
                is RekeyEnd.NotDone -> {
                    io { phone.rekeyEnded(false) }
                    rekeyedKey = null
                    settleLocks(now.key)
                    rekey = rekeyAfter(rekey.copy(busy = false, step = if (rekey.recovery != null) "key" else "", said = end.said))
                    return
                }
                RekeyEnd.NotKnown -> if (System.currentTimeMillis() >= until) {
                    rekey = rekeyAfter(rekey.copy(busy = false, step = "unknown", recovery = null))
                    return
                }
            }
            kotlinx.coroutines.delay(3000)
        }
    }

    private suspend fun rekeyDone(now: Session.In, key: AgeKey, dropped: List<String>, kept: Set<Lock>) {
        io { phone.rekeyEnded(true) }
        rekeyedKey = null
        rekeyLeft = false
        val api = try {
            io { loginHere(now.membership, key) }
        } catch (e: KiwiException) {
            now.api
        }
        if (session is Session.In && (session as Session.In).membership == now.membership) {
            session = (session as Session.In).copy(api = api, key = key, locks = kept)
        }
        settleLocks(key)
        // the recovery key goes from memory: it was written down, its last 8 characters typed back
        rekey = RekeyShown(step = "done", dropped = dropped.filter { it != now.membership.name }, locksGone = kept != now.locks)
        storeKeys = Shown()
        readStore()
    }

    /** What had to wait for the rekey's end: the one lock an older Kiwi's several become ([Phone.settle]). */
    private suspend fun settleLocks(key: AgeKey) {
        val by = openedBy ?: return
        val locks = io { runCatching { phone.settle(key, by) }; phone.locks() }
        (session as? Session.In)?.let { session = it.copy(locks = locks) }
    }

    fun readDisks() {
        val now = session as? Session.In ?: return
        if (disks.loading) return
        disks = disks.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Unlock.picture(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else disks.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            disks = if (stillIn(now)) read else disks.copy(loading = false)
        }
    }

    /** A machine's snapshots, for Bring something back. */
    var snapshots: Shown<Snapshots> by mutableStateOf(Shown())
        private set

    private var snapshotsRead: kotlinx.coroutines.Job? = null

    fun readSnapshots(host: String) {
        val now = session as? Session.In ?: return
        snapshotsRead?.cancel()
        snapshots = Shown(loading = true)
        snapshotsRead = viewModelScope.launch {
            snapshots = try {
                Shown(value = io { Backups.snapshots(now.api, host) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else Shown(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** Where a person has data, for Erase everywhere. */
    var erasePlan: Shown<ErasePlan> by mutableStateOf(Shown())
        private set

    private var eraseRead: kotlinx.coroutines.Job? = null

    fun readErase(name: String) {
        val now = session as? Session.In ?: return
        eraseRead?.cancel()
        erasePlan = Shown(loading = true)
        eraseRead = viewModelScope.launch {
            erasePlan = try {
                Shown(value = io { Accounts.where(now.api, name) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else Shown(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** Erase the person in the ticked parts and the account, as a job, followed ([toJob]). */
    fun erase(name: String, parts: List<String>, toJob: (String) -> Unit) {
        val now = session as? Session.In ?: return
        if (accountBusy) return
        accountBusy = true
        viewModelScope.launch {
            try {
                val job = io { Accounts.erase(now.api, name, parts) }
                erasePlan = Shown()
                toJob(job)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) erasePlan = erasePlan.copy(problem = e.told(), detail = e.detail)
            } finally {
                accountBusy = false
            }
        }
    }

    fun shownOnceSeen() {
        shownOnce = null
        shownAsCode = false
        // the next one of the same answer (a desktop made: its enrolment code, then the controller invite)
        onceNext.removeFirstOrNull()?.let { showOnce(listOf(it) + onceNext.toList().also { onceNext.clear() }) }
    }

    private val onceNext = ArrayDeque<io.github.derlocke_ng.kiwi.core.OnceShown>()

    /** Codes a place's answer shows once, one after the other in Kiwi's dialog (kept out of screenshots, never kept). */
    private fun showOnce(list: List<io.github.derlocke_ng.kiwi.core.OnceShown>) {
        val first = list.firstOrNull() ?: return
        onceNext.addAll(list.drop(1))
        shownAsCode = first.qr
        shownOnce = first.shown
    }

    /** A page's address that only shows something once (`/api/hosts/NAME/luks-password`): asked, shown, and Kiwi stays where it is. */
    fun peekOnce(path: String) {
        val now = session as? Session.In ?: return
        // (each asking is a line in the audit log: a second tap while the first is under way is none)
        if (peeking) return
        peeking = true
        viewModelScope.launch {
            try {
                val read = io { io.github.derlocke_ng.kiwi.core.Places.read(now.api, path) }
                if (stillIn(now)) read?.once?.let { showOnce(it) }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e) && stillIn(now)) startProblem = e.told() to e.detail
            } finally {
                peeking = false
            }
        }
    }

    private var peeking = false

    /** The settings of the machine (or of every machine) whose screen is open. */
    var settings: Shown<SettingsForm> by mutableStateOf(Shown())
        private set

    /** What the last save said, for the settings' screen. */
    var saved: Saved? by mutableStateOf(null)
        private set

    var settingsBusy: Boolean by mutableStateOf(false)
        private set

    /** Read the settings of [host], or of every machine. */
    private var settingsRead: kotlinx.coroutines.Job? = null

    /** The settings screen's machine (null: every machine): a read for another one is dropped. */
    private var settingsHost: String? = null

    fun readSettings(host: String?, section: String? = null) {
        val now = session as? Session.In ?: return
        if (settings.loading && settingsHost == host) return
        settingsRead?.cancel()
        settingsHost = host
        settings = Shown(loading = true, value = settings.value?.takeIf { it.host == host })
        saved = null
        settingsRead = viewModelScope.launch {
            val read = try {
                Shown(value = io { Settings.read(now.api, host, section) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else settings.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (settingsHost == host) settings = read
        }
    }

    /** Save what changed; with [apply] the job that applies it is followed ([toJob]). */
    /** Settings saved so far: a save clears what was typed, whatever the form reads back. */
    var settingsSaves by mutableStateOf(0)
        private set

    fun saveSettings(host: String?, changes: Map<String, Change>, apply: Boolean, toJob: (String) -> Unit) {
        val now = session as? Session.In ?: return
        if (settingsBusy || changes.isEmpty()) return
        settingsBusy = true
        saved = null
        viewModelScope.launch {
            try {
                val done = io { Settings.save(now.api, host, changes, apply) }
                saved = done
                if (done.wrong.isEmpty()) {
                    readSettings(host)
                    saved = done
                    if (done.error == null) notice = Notice(if (done.job != null) Notice.What.SavedApplying else Notice.What.Saved)
                    // (the network's name may be among them)
                    if (host == null) lookAtLan(now)
                    done.job?.let { startedHere(it); toJob(it) }
                    // what was typed stays, greyed, until the form is read again: gone at once, it looked lost. Then it goes, a
                    // password too, also where the form reads back the same
                    settingsRead?.join()
                    settingsSaves++
                }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) settings = settings.copy(problem = e.told(), detail = e.detail)
            } finally {
                settingsBusy = false
            }
        }
    }

    /** Who may reach what, for its screens. */
    var access: Shown<AccessView> by mutableStateOf(Shown())
        private set

    var accessBusy: Boolean by mutableStateOf(false)
        private set

    fun readAccess() {
        val now = session as? Session.In ?: return
        if (access.loading) return
        access = access.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            access = try {
                Shown(value = io { Access.read(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else access.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** Save one rule, or make a new group; then read them again. [then] when it was saved. */
    fun changeAccess(ask: (ControlApi) -> Unit, then: () -> Unit = {}) {
        val now = session as? Session.In ?: return
        if (accessBusy) return
        accessBusy = true
        access = access.copy(problem = null, detail = null)
        viewModelScope.launch {
            try {
                io { ask(now.api) }
                accessBusy = false
                notice = Notice(Notice.What.Saved)
                readAccess()
                then()
            } catch (e: KiwiException) {
                accessBusy = false
                if (!loggedOut(now, e)) access = access.copy(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** The module sources, for their screen; and what the last change said. */
    var sources: Shown<SourcesView> by mutableStateOf(Shown())
        private set

    var sourcesSaid: String? by mutableStateOf(null)
        private set

    var sourcesBusy: Boolean by mutableStateOf(false)
        private set

    fun readSources(check: Boolean) {
        val now = session as? Session.In ?: return
        if (sources.loading) return
        sources = sources.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            sources = try {
                Shown(value = io { Sources.read(now.api, check) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else sources.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    fun source(op: SourceOp) {
        val now = session as? Session.In ?: return
        if (sourcesBusy) return
        sourcesBusy = true
        sourcesSaid = null
        sources = sources.copy(problem = null, detail = null)
        viewModelScope.launch {
            try {
                sourcesSaid = io {
                    when (op) {
                        is SourceOp.Add -> Sources.add(now.api, op.url, op.name, op.ref)
                        is SourceOp.Update -> Sources.update(now.api, op.name, op.ref)
                        is SourceOp.Remove -> Sources.remove(now.api, op.name)
                    }
                }
                sourcesBusy = false
                readSources(false)
            } catch (e: KiwiException) {
                sourcesBusy = false
                if (!loggedOut(now, e)) sources = sources.copy(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** The linked networks, for their screen. */
    var linked: Shown<List<Partner>> by mutableStateOf(Shown())
        private set

    var linkedBusy: Boolean by mutableStateOf(false)
        private set

    fun readLinked() {
        val now = session as? Session.In ?: return
        if (linked.loading) return
        linked = linked.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            linked = try {
                Shown(value = io { Federation.read(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else linked.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    fun saveLinked(p: Partner) {
        val now = session as? Session.In ?: return
        if (linkedBusy) return
        linkedBusy = true
        linked = linked.copy(problem = null, detail = null)
        viewModelScope.launch {
            try {
                io { Federation.save(now.api, p) }
                linkedBusy = false
                notice = Notice(Notice.What.Saved)
                readLinked()
            } catch (e: KiwiException) {
                linkedBusy = false
                if (!loggedOut(now, e)) linked = linked.copy(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** People's computers, for their screen; what the last order said. */
    var computers: Shown<List<Computer>> by mutableStateOf(Shown())
        private set

    var computersSaid: String? by mutableStateOf(null)
        private set

    var computersBusy: Boolean by mutableStateOf(false)
        private set

    /** Whether what is shown once is a link to scan as well: then with its QR code. */
    var shownAsCode: Boolean by mutableStateOf(false)
        private set

    /** Each computer's newest order and what came of it. */
    var orders: Map<String, Order> by mutableStateOf(emptyMap())
        private set

    fun readComputers() {
        val now = session as? Session.In ?: return
        if (computers.loading) return
        computers = computers.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            computers = try {
                Shown(value = io { Computers.read(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else computers.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            // what came of the orders: no news is no problem
            orders = runCatching { io { Computers.orders(now.api) } }.getOrNull()?.associateBy { it.host } ?: orders
        }
    }

    /** An order for a computer's agent; [said] once it was handed over. */
    fun orderComputer(name: String, what: String, said: String) = computer {
        Computers.order(it, name, what)
        viewModelScope.launch {
            computersSaid = said
            orders = orders + (name to Order(name, what, "waiting", "", System.currentTimeMillis() / 1000))
        }
    }

    /** A desktop out of the network, as the page's Remove. */
    fun removeComputer(name: String, said: String) = computer { api ->
        val left = Computers.remove(api, name)
        viewModelScope.launch {
            computersSaid = said
            computers = Shown(value = left)
        }
    }

    fun computerJoinCode(name: String) = computer { api ->
        val shown = Computers.joinCode(api, name)
        viewModelScope.launch { shownAsCode = false; shownOnce = shown }
    }

    /** The new controllers that wait for a yes (kiwi-server 953); the one asked about now, over every screen. */
    var joinAsks: List<JoinWait> by mutableStateOf(emptyList())
        private set
    var joinShown: JoinWait? by mutableStateOf(null)
        private set
    var joinBusy by mutableStateOf(false)
        private set
    var joinProblem: Pair<Problem, String?>? by mutableStateOf(null)
        private set

    /** Those put away with Later: not shown by themselves again, still in the line at the top. */
    private val joinPutAway = mutableSetOf<String>()

    /** When this Kiwi last made an invite: its fifteen minutes are watched for a request. */
    private var invitedAt = 0L
    private var joinWatch: kotlinx.coroutines.Job? = null

    /** Read who waits; a new one is shown at once, over whatever screen is open. */
    fun lookAtJoins() {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            val asks = runCatching { io { Joins.waiting(now.api) } }.getOrNull() ?: return@launch
            if (!stillIn(now)) return@launch
            joinAsks = asks
            joinShown = joinShown?.let { shown -> asks.firstOrNull { it.key == shown.key } } ?: asks.firstOrNull { it.key !in joinPutAway }
        }
    }

    /** Watch for a request while an invite of this Kiwi is out: every few seconds, the invite's fifteen minutes. */
    private fun invited() {
        invitedAt = System.currentTimeMillis()
        if (joinWatch?.isActive == true) return
        joinWatch = viewModelScope.launch {
            while (session is Session.In && System.currentTimeMillis() - invitedAt < JOIN_WAITS_MS) {
                lookAtJoins()
                delay(JOIN_ASK_EVERY_S * 1000L)
            }
        }
    }

    fun showJoin(name: String) {
        joinProblem = null
        joinShown = joinAsks.firstOrNull { it.name == name }
    }

    /** Later: the request stays in the line at the top, and runs out by itself. */
    fun joinLater() {
        joinShown?.let { joinPutAway += it.key }
        joinShown = null
        joinProblem = null
    }

    /** Allow, or refuse: one tap, the dialog was the question. Allowing one of two with the same code refuses the other. */
    fun answerJoin(allow: Boolean) {
        val now = session as? Session.In ?: return
        val asked = joinShown ?: return
        if (joinBusy) return
        joinBusy = true
        joinProblem = null
        viewModelScope.launch {
            try {
                io { Joins.answer(now.api, asked.name, allow, asked.fingerprint) }
                if (!stillIn(now)) return@launch
                joinShown = null
                notice = Notice(if (allow) Notice.What.Allowed else Notice.What.Refused, id = asked.name)
                // its code is used: the QR code that showed it goes
                if (allow && shownAsCode) shownOnceSeen()
                if (allow && added?.link?.isNotEmpty() == true) addedSeen()
                // the list it stands in now, where that is what is open
                if (placeShown.containsKey("/controllers")) readPlace("/controllers", quiet = true)
                lookAtJoins()
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) joinProblem = e.told() to e.detail
                lookAtJoins()
            } finally {
                joinBusy = false
            }
        }
    }

    /** An invite for another computer that manages the network: its link, with its QR code, shown once. */
    private var inviting = false

    fun inviteController(title: String, text: String, note: String) {
        val now = session as? Session.In ?: return
        if (inviting || shownOnce != null) return
        inviting = true
        viewModelScope.launch {
            try {
                val link = io { Computers.invite(now.api) }
                shownAsCode = true
                shownOnce = ShownOnce(title, link, text, note)
                invited()
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) startProblem = e.told() to e.detail
            } finally {
                inviting = false
            }
        }
    }

    private fun computer(ask: (ControlApi) -> Unit) {
        val now = session as? Session.In ?: return
        if (computersBusy) return
        computersBusy = true
        computersSaid = null
        computers = computers.copy(problem = null, detail = null)
        viewModelScope.launch {
            try {
                io { ask(now.api) }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) computers = computers.copy(problem = e.told(), detail = e.detail)
            } finally {
                computersBusy = false
            }
        }
    }

    /** The job a screen follows, while it is open. */
    var followed: Followed? by mutableStateOf(null)
        private set

    /** Whether a job is being started: one at a time. */
    var starting: Boolean by mutableStateOf(false)
        private set

    /** What went wrong starting a job, for the screen it was started from. */
    var startProblem: Pair<Problem, String?>? by mutableStateOf(null)
        private set

    private var following: kotlinx.coroutines.Job? = null

    /** How what the owner did ended, until it was shown. */
    private var noticeNow: Notice? by mutableStateOf(null)
    var notice: Notice?
        get() = noticeNow
        private set(told) {
            noticeNow = told
            if (told != null) {
                appLog.add(0, System.currentTimeMillis() to told)
                if (appLog.size > APP_LOG) appLog.removeRange(APP_LOG, appLog.size)
            }
        }

    /** Every notice since Kiwi was opened, newest first (Kiwi Server's App log): only in memory. */
    val appLog = androidx.compose.runtime.mutableStateListOf<Pair<Long, Notice>>()

    fun clearAppLog() = appLog.clear()

    fun noticeSeen(shown: Notice) {
        if (notice === shown) notice = null
    }

    /** The jobs started from this Kiwi whose end was not told yet, and those looked after with their screen left. */
    private val mine = mutableSetOf<String>()
    private val quietly = mutableMapOf<String, kotlinx.coroutines.Job>()

    /** Those still running, for the line under the header bar. */
    val running = androidx.compose.runtime.mutableStateMapOf<String, Job>()

    private fun startedHere(id: String) {
        mine += id
    }

    private fun tellEnd(id: String, job: Job?, state: String) {
        if (job?.action == "unlock" && state == "ok") job.machines.forEach { openedAt[it] = System.currentTimeMillis() }
        running.remove(id)
        if (mine.remove(id)) {
            jobsTold += id
            // done, but a master was not told of the machine: the control node's sentence in place of "done"
            val said = job?.said.orEmpty()
            notice = if (state == "ok" && said.isNotEmpty()) Notice(Notice.What.Said, job, said, state) else Notice(Notice.What.JobEnded, job, id, state)
        }
    }

    /** A job started here whose screen was left before its end: how it ended is told all the same. */
    private fun lookAfter(id: String, api: ControlApi) {
        if (id !in mine) return
        followed?.takeIf { it.id == id }?.job?.let { running[id] = it }
        if (quietly[id]?.isActive == true) return
        quietly[id] = viewModelScope.launch {
            repeat(QUIET_TRIES) {
                delay(QUIET_EVERY_MS)
                if ((session as? Session.In)?.api !== api) return@launch
                // its screen open again says it itself; out of sight nothing is asked
                if (followed?.id == id || !inFront) return@repeat
                val job = runCatching { io { Jobs.get(api, id) } }.getOrNull() ?: return@repeat
                if (job.state in Jobs.ENDED) {
                    tellEnd(id, job, job.state)
                    refresh(quiet = true)
                    return@launch
                }
                running[id] = job
            }
        }
    }

    /** Have the control node run [action] on [hosts]; [then] gets the job's name, to follow it. */
    fun run(action: String, hosts: List<String>, then: (id: String) -> Unit) = run(action, hosts, "", "", then)

    /** The same with what the action needs besides: [at] (a container's op, a snapshot's time), [module] (a container, a part). */
    fun run(action: String, hosts: List<String>, at: String, module: String, then: (id: String) -> Unit) = run(action, hosts, at, module, false, false, "", then)

    /** A button of a setup step: the page's own form, or its job just as the control node gave it. */
    fun runStep(step: io.github.derlocke_ng.kiwi.core.StepAction, at: String, then: (id: String) -> Unit) {
        val form = step.send
        if (form != null) placeSend("/", form, emptyList()) {} else run(step.action, step.hosts, at, "", step.only, step.again, step.confirmed, then)
    }

    /** The same, [only] set up (a setup step's "Set it up": never install), or installed [again] (its "Install at …", its question [confirmed]). */
    private fun run(action: String, hosts: List<String>, at: String, module: String, only: Boolean, again: Boolean, confirmed: String, then: (id: String) -> Unit) {
        val now = session as? Session.In ?: return
        if (starting) return
        starting = true
        startProblem = null
        // the firmware updates shown are being installed: the machine's page asks fwupd's list again
        if (action.startsWith("firmware") && firmware?.first in hosts) firmware = null
        viewModelScope.launch {
            try {
                val id = io { Jobs.start(now.api, action, hosts, at, module, only, again, confirmed) }
                startedHere(id)
                askedDown(now, action, hosts)
                then(id)
            } catch (e: SwitchWaits) {
                askSwitch(now, e, at) { run(action, hosts, SwitchWaits.ANYWAY, module, then) }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) startProblem = e.told() to e.detail
                // what the question was about changed meanwhile: the steps with the new question, asked by the owner's own press
                if (confirmed.isNotEmpty() && stillIn(now)) questionAgain(now, hosts)
            } finally {
                starting = false
            }
        }
    }

    /** The steps of [hosts] read again wherever they are shown: Overview, Rebuild, a machine just added. */
    private suspend fun questionAgain(now: Session.In, hosts: List<String>) {
        readSteps(now)
        rebuild?.first?.takeIf { it in hosts }?.let(::readRebuild)
        machineAdded?.takeIf { it.name in hosts && it.next != null && stillIn(now) }?.let { a ->
            machineAdded = AddedMachine(a.kind, a.name, a.job, steps.firstOrNull { it.machine == a.name }, a.joinCode)
        }
    }

    fun startProblemSeen() {
        startProblem = null
    }

    /** A master's key is not switched yet: [names] would be cut off from the VPN. [anyway] does it all the same. */
    class SwitchAsk(val names: List<String>, internal val anyway: () -> Unit)

    var switchAsk: SwitchAsk? by mutableStateOf(null)
        private set

    /** Asked once: refused again though [at] said so already, the control node's own words are shown. */
    private fun askSwitch(now: Session.In, e: SwitchWaits, at: String, anyway: () -> Unit) {
        if (!stillIn(now)) return
        if (at == SwitchWaits.ANYWAY) startProblem = Problem.JobRefused to e.said.ifEmpty { null } else switchAsk = SwitchAsk(e.waits.map { it.name }, anyway)
    }

    fun switchAnyway() {
        val ask = switchAsk ?: return
        switchAsk = null
        ask.anyway()
    }

    fun switchLater() {
        switchAsk = null
    }

    /** Follow a job's log until it ends; when it changed something, the machines are read again. */
    fun follow(id: String) {
        val now = session as? Session.In ?: return
        jobsOpened += id
        if (applying?.level == "bad" && applying?.job == id) applying = null
        following?.cancel()
        running.remove(id)
        followed = Followed(id)
        following = viewModelScope.launch {
            try {
                // how it is: asked again over a connection that blinks, as the log is
                var wait = FOLLOW_MS
                while (true) {
                    try {
                        followed = followed?.copy(job = io { Jobs.get(now.api, id) })
                        break
                    } catch (e: KiwiException) {
                        if (e.problem !in PASSING) throw e
                        followed = followed?.copy(problem = e.told(), detail = e.detail, passing = true)
                        kotlinx.coroutines.delay(wait)
                        wait = (wait * 2).coerceAtMost(30_000L)
                    }
                }
                wait = FOLLOW_MS
                var rounds = 0
                while (true) {
                    // out of sight: nothing asked until Kiwi is looked at again
                    while (!inFront) kotlinx.coroutines.delay(2_000)
                    val at = followed ?: return@launch
                    val piece = try {
                        io { Jobs.log(now.api, id, at.offset) }
                    } catch (e: KiwiException) {
                        // the connection, for a moment: said, and asked again a little later
                        if (e.problem !in PASSING) throw e
                        followed = at.copy(problem = e.told(), detail = e.detail, passing = true, awaySince = at.awaySince.takeIf { it > 0 } ?: android.os.SystemClock.elapsedRealtime())
                        kotlinx.coroutines.delay(wait)
                        wait = (wait * 2).coerceAtMost(30_000L)
                        continue
                    }
                    wait = FOLLOW_MS
                    followed = at.copy(text = (at.text + piece.text).takeLast(LOG_KEPT), offset = piece.offset, state = piece.state, waits = piece.waits, problem = null, detail = null, passing = false, awaySince = 0)
                    // each machine's part, every few pieces and at the end (kiwi-server 648)
                    if (++rounds % 3 == 0 || piece.state in Jobs.ENDED) {
                        runCatching { io { Jobs.get(now.api, id) } }.getOrNull()?.let { job -> followed = followed?.copy(job = job) }
                    }
                    if (piece.state in Jobs.ENDED) break
                    kotlinx.coroutines.delay(FOLLOW_MS)
                }
                followed?.let { tellEnd(id, it.job, it.state) }
                refresh()
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) followed = followed?.copy(problem = e.told(), detail = e.detail, passing = false)
            }
        }
    }

    /** A job's whole log, handed [to] the phone to pass on. */
    fun shareLog(id: String, to: (String) -> Unit) {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            try {
                to(io { Jobs.wholeLog(now.api, id) })
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) followed = followed?.takeIf { it.id == id }?.copy(problem = e.told(), detail = e.detail, passing = true)
            }
        }
    }

    /** A job's log as the owner chose to see it: only its errors, its changes, or all of it. */
    var shownLog: Pair<String, Shown<String>>? by mutableStateOf(null)
        private set

    fun showLog(id: String, show: String) {
        val now = session as? Session.In ?: return
        shownLog = show to Shown(loading = true)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Jobs.shownLog(now.api, id, show) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                Shown(problem = e.told(), detail = e.detail)
            }
            if (stillIn(now) && shownLog?.first == show) shownLog = show to read
        }
    }

    /** The job [id] again as it was asked, by the control node's own word on it; [skip] without what failed. */
    fun againById(id: String, skip: Boolean, then: (String) -> Unit) {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            try {
                val job = followed?.takeIf { it.id == id }?.job
                val next = io { Jobs.again(now.api, id, skip) }
                startedHere(next)
                if (job != null) askedDown(now, job.action, job.retry?.hosts.orEmpty())
                if (stillIn(now)) then(next)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e) && stillIn(now)) startProblem = e.told() to e.detail
            }
        }
    }

    /**
     * A file of the control node saved to [to], where the owner said: fetched whole first, a network backup looked at
     * (it is an archive, not a page that says why there is none), then written and read again. "Saved" only after that;
     * what could not be saved leaves no file behind.
     */
    fun saveFile(path: String, to: android.net.Uri) {
        val now = session as? Session.In ?: return
        if (placeBusy) return
        placeBusy = true
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val here = File(getApplication<Application>().cacheDir, "save.part")
            try {
                io {
                    val size = here.outputStream().use { now.api.save(path, it) }
                    val head = here.inputStream().use { i -> ByteArray(512).let { b -> b.copyOf(i.read(b).coerceAtLeast(0)) } }
                    if (path == io.github.derlocke_ng.kiwi.core.Places.NETWORK_BACKUP && !io.github.derlocke_ng.kiwi.core.Backups.isTar(head)) throw KiwiException(Problem.BadAnswer)
                    // a zip asked for and a page come back (the control node's settings with what went wrong): nothing kept
                    if (path.substringBefore('?').endsWith(".zip") && !io.github.derlocke_ng.kiwi.core.SettingsPages.isZip(head)) throw KiwiException(Problem.BadAnswer)
                    (resolver.openOutputStream(to, "wt") ?: throw KiwiException(Problem.NotSaved)).use { out -> here.inputStream().use { it.copyTo(out) } }
                    val sum = here.inputStream().use { sha256Of(it) }
                    if (size == 0L || resolver.openInputStream(to)?.use { sha256Of(it) } != sum) throw KiwiException(Problem.NotSaved)
                }
                notice = Notice(Notice.What.Saved)
            } catch (e: Exception) {
                runCatching { io { android.provider.DocumentsContract.deleteDocument(resolver, to) } }
                val said = e as? KiwiException ?: throw e
                // an error nobody expected while writing is the place's: full, or gone
                if (!loggedOut(now, said) && stillIn(now)) startProblem = (if (said.problem == Problem.Unexpected) Problem.NotSaved else said.told()) to said.detail
            } finally {
                here.delete()
                placeBusy = false
            }
        }
    }

    /** A stopped job again: Retry (the failed machine and those not reached) or Skip (those not reached only). */
    fun again(action: String, hosts: List<String>, then: (String) -> Unit) {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            try {
                val id = io { Jobs.again(now.api, action, hosts) }
                startedHere(id)
                if (stillIn(now)) then(id)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e) && stillIn(now)) startProblem = e.told() to e.detail
            }
        }
    }

    /** Stop the job followed (kiwi-server 676): it ends as stopped, and what it left can be retried. */
    fun stopJob(id: String) {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            try {
                io { Jobs.stop(now.api, id) }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e) && stillIn(now)) followed = followed?.takeIf { it.id == id }?.copy(problem = e.told(), detail = e.detail, passing = true)
            }
        }
    }

    /** The job's screen closed: only that job's following ends. */
    fun unfollow(id: String) {
        if (followed?.id != id) return
        (session as? Session.In)?.let { lookAfter(id, it.api) }
        following?.cancel()
        following = null
        followed = null
        shownLog = null
    }

    /** Ask the control node which groups a new device may go into. */
    fun readDevices() {
        val now = session as? Session.In ?: return
        if (devices.loading) return
        devices = devices.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            devices = try {
                Shown(value = io { Devices.list(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else devices.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /**
     * Put this phone on the VPN: the control node and the masters make its place, or hand over
     * the one a device by that [name] has already, with its config and its key. It goes
     * straight [to] the VPN and is kept nowhere else.
     */
    fun addThisPhone(name: String, group: String, everything: Boolean, to: (config: String, sum: String) -> Unit) =
        device({ api -> ownPlace(api, name, group, everything, devices.value?.devices) }) { place ->
            if (place.said.isNotEmpty()) notice = Notice(Notice.What.Said, id = place.said)
            to(place.config, place.sum)
        }

    /** This phone's own place: its config, its sum, and what each master said of its key (null: not known). */
    private data class OwnPlace(val config: String, val sum: String, val masters: List<io.github.derlocke_ng.kiwi.core.MasterReady>? = null, val said: String = "")

    /**
     * This phone's own place on the VPN, made by the control node with this phone's key, or the
     * place a device by that [name] has already ([known]: the devices known to be there). Blocks.
     */
    private fun ownPlace(api: ControlApi, name: String, group: String, everything: Boolean, known: List<String>?): OwnPlace {
        val vpn = getApplication<KiwiApplication>().vpn
        // a place already there: as it is; with an empty key, this phone's only if it made that key
        // a key this phone made for that name before (an add whose answer was lost), or none
        val before = vpn.pendingFor(name)
        fun taken(): OwnPlace {
            val there = Devices.get(api, name)
            if (WireKey.privateOf(there.config) != null) return OwnPlace(there.config, there.sum)
            val mine = before ?: throw KiwiException(Problem.KeyElsewhere)
            return OwnPlace(WireKey.fill(there.config, mine), there.sum)
        }
        if (known != null && name in known) return taken()
        // no group chosen (the groups could not be read): one that opens the control page, or the phone loses it on the VPN
        val into = group.ifEmpty { runCatching { Add.choices(api).ownGroup }.getOrDefault("") }
        // the key is made here, and kept until its config is taken; only its public half goes to the control node
        val mine = before ?: vpn.keyFor(name)
        return try {
            val added = Devices.added(api, name, into, split = !everything, publicKey = WireKey.publicOf(mine))
            OwnPlace(WireKey.fill(added.config, mine), "", added.masters, added.said)
        } catch (e: KiwiException) {
            if (e.problem != Problem.DeviceExists) throw e
            // made before, its answer lost: the place is there with the key made then; a key made just
            // now is not that place's (it was there with another): forgotten, and said
            if (before == null) vpn.forgetPending(name)
            taken()
        }
    }

    /** One device as the control node has it, with its config: for its screen, and only while that is open. */
    var device: Shown<DeviceInfo> by mutableStateOf(Shown())
        private set

    /** Put another device on the VPN; its config is shown on its screen, [then]. */
    fun addDevice(name: String, group: String, everything: Boolean, then: (name: String) -> Unit) =
        device({ api -> Devices.added(api, name, group, split = !everything) }) { added ->
            val config = added.config
            if (added.said.isNotEmpty()) notice = Notice(Notice.What.Said, id = added.said)
            // its screen's: the config (its key in it) goes when that screen closes (forgetDevice)
            deviceRead?.cancel()
            deviceName = name
            device = Shown(value = DeviceInfo(name, config, split = !everything, sum = ""))
            devices = devices.copy(value = devices.value?.let { it.copy(devices = (it.devices + name).sorted()) })
            then(name)
        }

    /** Read one device's config, for its QR code. */
    fun readDevice(name: String) = deviceAsk(name) { api -> Devices.get(api, name) }

    /** Change what goes through a device's VPN; its new config is shown. */
    fun changeDevice(name: String, everything: Boolean) = deviceAsk(name, Notice(if (everything) Notice.What.FullTunnel else Notice.What.SplitTunnel, id = name)) { api -> Devices.through(api, name, split = !everything) }

    /** Take a device off the VPN: its key no longer works. [then] when it is done. */
    fun removeDevice(name: String, then: () -> Unit) {
        val now = session as? Session.In ?: return
        // the list's busy and problem (from its ⋮ no device's screen is open); its screen's too where it is
        if (devices.loading) return
        devices = devices.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            try {
                io { Devices.remove(now.api, name) }
                if (!stillIn(now)) return@launch
                devices = devices.copy(loading = false, value = devices.value?.let { it.copy(devices = it.devices - name) })
                if (deviceName == name) forgetDevice(name)
                notice = Notice(Notice.What.Removed, id = name)
                then()
            } catch (e: KiwiException) {
                if (loggedOut(now, e) || !stillIn(now)) return@launch
                devices = devices.copy(loading = false, problem = e.told(), detail = e.detail)
                if (deviceName == name) device = device.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** The device's screen closed: its config goes. */
    fun forgetDevice(name: String) {
        if (deviceName != name) return
        deviceRead?.cancel()
        deviceName = null
        device = Shown()
    }

    private var deviceRead: kotlinx.coroutines.Job? = null

    /** The device whose screen is open: what comes back for another one is dropped. */
    private var deviceName: String? = null

    private fun deviceAsk(name: String, done: Notice? = null, ask: (ControlApi) -> DeviceInfo) {
        val now = session as? Session.In ?: return
        if (device.loading && deviceName == name) return
        deviceRead?.cancel()
        deviceName = name
        device = Shown(loading = true, value = device.value?.takeIf { it.name == name })
        deviceRead = viewModelScope.launch {
            val got = try {
                Shown(value = io { ask(now.api) }).also { if (done != null && stillIn(now)) notice = done }
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else device.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (deviceName == name) device = got
        }
    }

    /** Change what goes through this phone's VPN, on the control node: its new config goes [to] the VPN. */
    fun changeThrough(name: String, everything: Boolean, to: (config: String, sum: String) -> Unit) =
        device({ api -> Devices.through(api, name, split = !everything) }) { to(it.config, it.sum) }

    /** The phone's VPN taken without a device name (a scanned code): its device on the control node, found by its address. */
    fun findOwnDevice(addresses: List<String>, then: (String) -> Unit) {
        val now = session as? Session.In ?: return
        if (addresses.isEmpty()) return
        viewModelScope.launch {
            val rows = runCatching { io { Devices.list(now.api) } }.getOrNull()?.rows ?: return@launch
            val name = Devices.ownOf(rows, addresses) ?: return@launch
            if (stillIn(now)) then(name)
        }
    }

    /**
     * Look whether the control node has another config for this phone's device by now, or removed it ([gone]): a problem
     * here is no news.
     */
    fun lookAtDevice(name: String, gone: (name: String) -> Unit = {}, to: (config: String, sum: String, next: List<io.github.derlocke_ng.kiwi.core.NextKey>, one: io.github.derlocke_ng.kiwi.core.OneAddress?) -> Unit) {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            val info = runCatching { io { Devices.find(now.api, name) } }.getOrElse { return@launch }
            if (!stillIn(now)) return@launch
            if (info == null) gone(name) else to(info.config, info.sum, info.next, info.one)
        }
    }

    /** One thing asked of the control node about a device, then [after] with what it gave; its trouble shown with the devices. */
    private fun <T> device(ask: (ControlApi) -> T, after: (T) -> Unit) {
        val now = session as? Session.In ?: return
        if (devices.loading) return
        devices = devices.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            try {
                val got = io { ask(now.api) }
                devices = devices.copy(loading = false)
                after(got)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) devices = devices.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** What the network offers, while the phone uses one. */
    var offered: Shown<Registry> by mutableStateOf(Shown())
        private set

    private val crashFile = File(app.filesDir, MainActivity.CRASH_FILE)

    /** What the app said when it last stopped by itself, until the owner has seen it. */
    var crash: String? by mutableStateOf(null)
        private set

    init {
        // read away from the screen's thread: a slow phone's storage never holds Kiwi's first frame
        viewModelScope.launch(AFTER_MADE) { crash = withContext(Dispatchers.IO) { runCatching { crashFile.takeIf { it.isFile }?.readText() }.getOrNull() } }
    }

    fun crashSeen() {
        crash = null
        viewModelScope.launch(Dispatchers.IO) { crashFile.delete() }
    }

    init {
        readKept()
    }

    /** What Kiwi keeps could not be read as it started: once more. */
    fun readAgain() {
        if ((session as? Session.Out)?.problem == Problem.KeptUnread) readKept()
    }

    private fun readKept() {
        viewModelScope.launch(AFTER_MADE) {
            suspend fun read() = runCatching { io { phone.membership()?.let { it to phone.locks() } } }.getOrNull()
            // (the phone started, and told Kiwi nothing of it: it does not where Kiwi was stopped by hand before)
            io { runCatching { phone.restarted() } }
            var kept = read()
            // there is one that cannot be read at this moment: asked again, and never taken for a phone that did not join
            for (n in 1..3) if (kept == null && io { phone.unread() }) { delay(500); kept = read() }
            if (kept == null && io { phone.unread() }) {
                session = Session.Out(problem = Problem.KeptUnread)
            } else if (kept == null) {
                val visit = runCatching { io { visitor.visit() } }.getOrNull()
                session = if (visit == null) Session.Out() else Session.Visiting(visit)
            } else {
                session = Session.Locked(kept.first, kept.second, why = Session.Why.Started)
                offeredLink = null
            }
        }
    }

    /**
     * Off the main thread. An error nobody expected (a Keystore that behaves in its own way)
     * becomes a problem with its detail, shown where it happened, instead of stopping the app.
     */
    private var triedByItself = false

    /**
     * Once per start of the app: try the locks that need no typing right away. Called by the
     * screen, after the phone was asked to let the app onto the local network.
     */
    fun unlockByItself() {
        if (triedByItself) return
        triedByItself = true
        val now = session as? Session.Locked ?: return
        viewModelScope.launch {
            lookAtLock()
            // (after a start of the phone the password comes first: no fingerprint is asked for that would open nothing)
            // (beside a password, as an older Kiwi had it, the screen lock waits to be asked for)
            val by = if (Lock.ScreenLock in now.locks && Lock.Password !in now.locks) Lock.ScreenLock else Lock.Biometric.takeIf { lockSeen.finger == Phone.Finger.Now }
            if (by != null && (session as? Session.Locked)?.busy == false) unlock(by)
        }
    }

    /** What the lock screen says of the lock itself: the fingerprint, the wait after wrong tries, and how many are left. */
    data class LockSeen(val finger: Phone.Finger = Phone.Finger.Off, val waitUntil: Long = 0, val left: Int = io.github.derlocke_ng.kiwi.core.LockTries.FREE)

    var lockSeen: LockSeen by mutableStateOf(LockSeen())
        private set

    /** A wait is over. */
    fun lookAtLockAgain() {
        viewModelScope.launch { lookAtLock() }
    }

    suspend fun lookAtLock() {
        lockSeen = runCatching {
            io { LockSeen(phone.finger(), phone.waits().let { if (it > 0) android.os.SystemClock.elapsedRealtime() + it else 0 }, phone.triesLeft()) }
        }.getOrDefault(LockSeen())
    }

    /**
     * What to tell the owner. A connection that failed while the phone keeps the app off the
     * local network is most likely that: Android gives no better sign of it than no answer or
     * a blank address.
     */
    private fun KiwiException.told(): Problem {
        val app = getApplication<Application>()
        val shutOut = Build.VERSION.SDK_INT >= LOCAL_NETWORK_SINCE &&
            app.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        return if (shutOut && problem in setOf(Problem.NoAnswer, Problem.BlankAddress, Problem.NoName)) Problem.NoLocalNetwork else problem
    }

    /** Whether the phone can guard the key this way now. */
    fun can(lock: Lock): Boolean = vault.can(lock)

    /**
     * Join with an invite. A phone's one code brings a one-time place on the VPN: the phone
     * reaches the control node through it, joins, makes its own place (everything through it,
     * the app's choice), switches to that and takes the one-time place off. The owner allowed
     * the app to be the phone's VPN before ([KiwiVpn.consent]).
     */
    /** A join that waits for Android's yes to Kiwi as the phone's VPN: here, not in a screen Android may make anew. Never saved. */
    var askedJoin: Triple<String, String, String?>? = null

    fun join(link: String, name: String, password: String?) {
        if ((session as? Session.Out)?.busy != false) return
        val invite = runCatching { Invite.parse(link) }.getOrNull()
        val oneTime = invite?.vpn
        val vpn = getApplication<KiwiApplication>().vpn
        session = Session.Out(busy = true, step = if (oneTime != null) JoinStep.Vpn else JoinStep.Join)
        viewModelScope.launch {
            triedByItself = true
            // what the VPN was before the one-time place: put back if the join does not come through
            val before = vpn.keptNow()
            if (oneTime != null && vpn.unread) {
                // there is one that cannot be read now: not written over, and the invite is not used up
                session = Session.Out(problem = Problem.KeptUnread)
                return@launch
            }
            if (oneTime != null && !vpn.use(oneTime, invite.joinPlace ?: return@launch)) {
                val problem = vpn.seen.problem ?: Problem.VpnFailed
                val detail = vpn.seen.detail
                vpn.restore(before)
                session = Session.Out(problem = problem, detail = detail)
                return@launch
            }
            session = Session.Out(busy = true, step = JoinStep.Join)
            val (joined, key) = try {
                joinTrying(link, name, password, again = oneTime != null)
            } catch (e: KiwiException) {
                if (oneTime != null) vpn.restore(before)
                // that VPN was Kiwi's to put on: asking whether it is on would send its owner to look for nothing
                val silent = oneTime != null && e.problem in SILENT
                // the key it would have joined with stays shown: a code someone else used first is told by it
                session = Session.Out(problem = if (silent) Problem.CodeVpnSilent else e.told(), detail = e.detail, fingerprint = (session as? Session.Out)?.fingerprint)
                return@launch
            }
            val me = joined.membership
            if (joined.waits) {
                // nothing read until a device that is in allows it (kiwi-server 953): asked again every few seconds
                heldJoin(me, joined.fingerprint)?.let { out ->
                    if (oneTime != null) vpn.restore(before)
                    session = out
                    return@launch
                }
            }
            val locks = runCatching { io { phone.locks() } }.getOrDefault(emptySet())
            val now = try {
                Session.In(me, io { loginHere(me, key) }, key, locks)
            } catch (e: KiwiException) {
                // joined: the own place is made at the next login (ownPlaceAfterJoin)
                session = Session.Locked(me, locks, problem = e.told(), detail = e.detail)
                return@launch
            }
            if (oneTime != null && invite.joinPlace != null) {
                session = Session.Out(busy = true, step = JoinStep.OwnPlace)
                session = ownPlaceAfterJoin(now, invite.name ?: me.name, invite.group.orEmpty())
            } else {
                session = now
            }
            refresh()
        }
    }

    /**
     * After a join through a one-time place: the phone's own place made (tried again over a slow
     * tunnel; a place made by a try whose answer was lost is found by its key), switched to, and
     * the one-time place taken off. Also at a login after a join that stopped before (the VPN is
     * still on a `-join` place). The session, with what went wrong said.
     */
    private suspend fun ownPlaceAfterJoin(now: Session.In, placeName: String, group: String): Session.In {
        val vpn = getApplication<KiwiApplication>().vpn
        val joinPlace = "$placeName-join"
        var tries = 0
        while (true) {
            try {
                val place = io { ownPlace(now.api, placeName, group, everything = true, known = null) }
                val (config, sum, masters) = place
                // a master that was not told of this phone: it gets it with its next update; said once, at the foot
                if (place.said.isNotEmpty()) notice = Notice(Notice.What.Said, id = place.said)
                // the config as the login's look reads it (POST's answer is written otherwise), with one address with every
                // master and the keys being rotated: else that look takes it again a few seconds later, on a new interface
                val info = io { runCatching { Devices.find(now.api, placeName) }.getOrNull() }
                val key = WireKey.privateOf(config)
                val same = if (info != null && key != null) WireKey.fill(info.config, key) else null
                // the one-time place as it runs: back to it while no master takes the own key yet
                val onJoin = vpn.keptNow()?.takeIf { it.name == joinPlace }
                // the master the one-time place leaves through has not said it loaded the own key: a while on the one-time place
                if (onJoin != null && Devices.waitsFor(masters, vpn.seen.exit)) delay(OWN_KEY_LATE_MS)
                var waited = 0
                while (true) {
                    if (!vpn.use(same ?: config, placeName, if (same != null) info?.sum ?: sum else sum, info?.next.orEmpty(), info?.one, keepKey = true)) {
                        if (onJoin != null) vpn.restore(onJoin)
                        return now.copy(problem = vpn.seen.problem ?: Problem.VpnFailed)
                    }
                    if (onJoin == null || vpn.answeredWithin(OWN_KEY_WAIT_MS)) break
                    // the masters have not taken the own key yet: the one-time place goes on carrying the phone, the own
                    // one is tried again; after the last try at the next login (the VPN is still on the one-time place)
                    vpn.restore(onJoin)
                    if (++waited >= 4) return now
                    delay(3000)
                }
                io { vpn.forgetPending(placeName) }
                // the one-time place is no longer needed: the control node would take it off within the hour too. Not waited
                // for: each master forgets its key in turn, some seconds that kept Overview away after a join (26 Dec 2026)
                viewModelScope.launch { io { runCatching { Devices.remove(now.api, joinPlace) } } }
                return now
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return now
                if (++tries >= 5 || e.problem !in setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress)) return now.copy(problem = e.told())
                delay(3000)
            }
        }
    }

    /**
     * Shows this phone's key and waits for the yes: null once a device that is in allowed it, else where the phone
     * stands then, its membership gone with it.
     */
    private suspend fun heldJoin(me: Membership, fingerprint: String): Session.Out? {
        joinCancelled = false
        session = Session.Out(busy = true, step = JoinStep.Waits, fingerprint = fingerprint)
        val problem = when (waitForYes(me, fingerprint)) {
            Hold.Allowed -> return null
            null -> null
            Hold.Refused -> Problem.JoinRefused
            Hold.Other -> Problem.OtherKey
            else -> Problem.JoinGone
        }
        io { phone.forget() }
        return Session.Out(problem = problem, fingerprint = fingerprint.takeIf { problem != null })
    }

    /** Set by Cancel while a join waits for a yes. */
    @Volatile
    private var joinCancelled = false

    /** Stop waiting for a yes: the join is dropped here, and the control node lets it run out. */
    fun cancelJoin() {
        joinCancelled = true
    }

    /**
     * Asked every few seconds until a device that is in answers, the invite's fifteen minutes (and a little) are over,
     * or Cancel; null for Cancel. No answer from the control node is asked again.
     */
    private suspend fun waitForYes(me: Membership, fingerprint: String): Hold? {
        val until = System.currentTimeMillis() + JOIN_WAITS_MS
        while (System.currentTimeMillis() < until) {
            if (joinCancelled) return null
            val now = try {
                io { io.github.derlocke_ng.kiwi.core.Controller.hold(me, fingerprint, lookup) }
            } catch (e: KiwiException) {
                Hold.Waits
            }
            if (now != Hold.Waits) return now
            repeat(JOIN_ASK_EVERY_S) {
                if (joinCancelled) return null
                delay(1000)
            }
        }
        return Hold.Gone
    }

    /** Join; over a tunnel just up, the first answers may take a moment: tried again a few times, with one key. */
    private suspend fun joinTrying(link: String, name: String, password: String?, again: Boolean): Pair<Joined, AgeKey> {
        var tries = 0
        // the key made once: a try whose answer was lost is then known by it (Phone.finishJoin)
        var joining: Phone.Joining? = null
        while (true) {
            val began = System.currentTimeMillis()
            try {
                val j = joining ?: io { phone.prepareJoin(link, name, password) }.also { joining = it }
                // shown before it is sent: the device that allows it shows the same
                (session as? Session.Out)?.let { session = it.copy(fingerprint = j.fingerprint) }
                return io { phone.finishAsked(j) } to j.key
            } catch (e: KiwiException) {
                // a try that waited minutes for a silent control node (Phone.pickUp) is not made again
                val long = System.currentTimeMillis() - began > 30_000
                if (!again || long || ++tries >= 5 || e.problem !in setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress)) throw e
                delay(3000)
            }
        }
    }

    private val searches = app.getSharedPreferences("search", Context.MODE_PRIVATE)

    /** The searches of before, newest first, ten at most; only on this phone. */
    var recentSearches: List<String> by mutableStateOf(searches.getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() })
        private set

    fun searched(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        recentSearches = (listOf(q) + recentSearches.filter { !it.equals(q, true) }).take(10)
        searches.edit().putString("recent", recentSearches.joinToString("\n")).apply()
    }

    /** What the page's Find found for a search: its text and the found, asked once per search; none from an older control node. */
    var pageFound: Pair<String, List<io.github.derlocke_ng.kiwi.core.PageFound>> by mutableStateOf("" to emptyList())
        private set
    private var finding: kotlinx.coroutines.Job? = null

    fun findOnPage(text: String) {
        val now = session as? Session.In ?: return
        if (text.length < 2) {
            finding?.cancel()
            pageFound = "" to emptyList()
            return
        }
        if (pageFound.first == text) return
        finding?.cancel()
        finding = viewModelScope.launch {
            val found = try {
                io { io.github.derlocke_ng.kiwi.core.Find.ask(now.api, text) }.orEmpty()
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                emptyList()
            }
            if (stillIn(now)) pageFound = text to found
        }
    }

    fun clearSearches() {
        recentSearches = emptyList()
        searches.edit().remove("recent").apply()
    }

    var firstRun: FirstRunState by mutableStateOf(FirstRunState())
        private set

    /** What first run made and the key for it, until the recovery key was seen; then the phone keeps it. */
    private var madeKey: AgeKey? = null
    private var madePassword: String? = null
    private var madeName: String = ""

    private fun starterApi(): ControlApi? = firstRun.starter?.let { ControlApi(it.url, null, pin = it.pin) }

    /** The first machine, by its QR code or its address: with a sum its page is read; without one, the sum is shown to compare. */
    /** The starter stick asked from here, before it installs; null: none. Its code is kept in memory only. */
    var stick: io.github.derlocke_ng.kiwi.ui.StickState? by mutableStateOf(null)
        private set
    private var stickLooks: kotlinx.coroutines.Job? = null

    /** The stick's QR code was scanned: nothing is erased by that, its question is read and shown. */
    fun stickAt(code: String) {
        stick = io.github.derlocke_ng.kiwi.ui.StickState(code)
        stickLook()
    }

    fun stickLeave() {
        stickLooks?.cancel()
        stick = null
    }

    /**
     * Look what it asks, and on while it works. An open question is not read again under the finger: that another one stands
     * there by now is what the answer says ([io.github.derlocke_ng.kiwi.core.Stick.Answered.AnotherQuestion]).
     */
    fun stickLook() {
        stickLooks?.cancel()
        stick = stick?.copy(busy = true, problem = null, detail = null)
        stickLooks = viewModelScope.launch {
            while (true) {
                val now = stick ?: return@launch
                val installs = now.started || now.seen?.installs == true
                val next = try {
                    val seen = io { io.github.derlocke_ng.kiwi.core.Stick.look(lookup) }
                    now.copy(seen = seen, busy = false, started = installs, problem = null, detail = null)
                } catch (e: KiwiException) {
                    when {
                        // the installed system answers at that name: it is done
                        installs && e.problem == Problem.NotAStick -> now.copy(busy = false, ready = true)
                        // it starts again, and says nothing meanwhile
                        installs -> now.copy(busy = false, started = true)
                        else -> now.copy(seen = null, busy = false, problem = e.told(), detail = e.detail)
                    }
                }
                stick = next
                val asks = next.seen?.asks
                val works = next.started && asks != io.github.derlocke_ng.kiwi.core.Stick.Asks.Plain && asks != io.github.derlocke_ng.kiwi.core.Stick.Asks.Stopped
                if (next.ready || next.problem != null || !works && asks != io.github.derlocke_ng.kiwi.core.Stick.Asks.Works) return@launch
                do delay(STICK_EVERY_MS) while (!inFront)
            }
        }
    }

    /** The owner's own press: this disk is erased. Sent once. */
    fun stickYes(disk: io.github.derlocke_ng.kiwi.core.Stick.Disk?) {
        val now = stick ?: return
        val seen = now.seen ?: return
        if (now.busy) return
        stickLooks?.cancel()
        stick = now.copy(busy = true, answered = null, problem = null, detail = null)
        stickLooks = viewModelScope.launch {
            val answered = try {
                io { io.github.derlocke_ng.kiwi.core.Stick.yes(seen, now.code, disk, lookup) }
            } catch (e: KiwiException) {
                // it may have taken it all the same: what it shows now says so
                val after = runCatching { io { io.github.derlocke_ng.kiwi.core.Stick.look(lookup) } }.getOrNull()
                stick = if (after != null) now.copy(seen = after, busy = false, started = after.installs, problem = if (after.installs) null else e.told())
                else now.copy(busy = false, problem = e.told(), detail = e.detail)
                if (after?.installs == true) stickLook()
                return@launch
            }
            stick = now.copy(busy = false, answered = answered, started = now.started || answered == io.github.derlocke_ng.kiwi.core.Stick.Answered.Installs)
            if (answered == io.github.derlocke_ng.kiwi.core.Stick.Answered.Installs || answered == io.github.derlocke_ng.kiwi.core.Stick.Answered.AnotherQuestion) stickLook()
        }
    }

    fun firstRunAt(text: String) {
        val starter = try {
            Starter.parse(text)
        } catch (e: KiwiException) {
            firstRun = FirstRunState(problem = e.problem)
            return
        }
        firstRun = FirstRunState(starter = starter, busy = true)
        viewModelScope.launch {
            if (starter.pin != null) {
                readFirstRun()
            } else {
                firstRun = try {
                    val sum = io { ControlApi(starter.url, null).certificateSha256() }
                    firstRun.copy(busy = false, compare = sum.take(8).joinToString(":") { "%02X".format(it) }, starter = Starter(starter.url, sum))
                } catch (e: KiwiException) {
                    FirstRunState(problem = e.told(), detail = e.detail)
                }
            }
        }
    }

    /** The owner compared the sum with the machine's screen: it is the one. */
    fun firstRunSame(same: Boolean) {
        if (!same) {
            firstRun = FirstRunState(problem = Problem.NotAStarter)
            return
        }
        firstRun = firstRun.copy(compare = null, busy = true)
        viewModelScope.launch { readFirstRun() }
    }

    /** This phone's time zone, keyboard and language, for a machine that does not know its own. */
    private fun phoneKnows(): Map<String, String> {
        val here = java.util.Locale.getDefault()
        return FromPhone.answers(java.util.TimeZone.getDefault().id, here.toLanguageTag().substringBefore('-'), here.country)
    }

    private suspend fun readFirstRun() {
        val api = starterApi() ?: return
        firstRun = try {
            firstRun.copy(busy = false, form = io { FirstRun.read(api) }.knowing(phoneKnows()), problem = null, detail = null)
                .also { now -> now.starter?.let { restore[SAVED_STARTER] = it.code() } }
        } catch (e: KiwiException) {
            firstRun.copy(busy = false, problem = e.told(), detail = e.detail)
        }
    }

    /** The setup code, asked before the questions: [then] where it is right, or where the machine cannot say yet. */
    fun firstRunCode(code: String, then: () -> Unit) {
        val api = starterApi() ?: return
        if (firstRun.busy) return
        firstRun = firstRun.copy(busy = true, problem = null, detail = null, wrong = emptyMap())
        viewModelScope.launch {
            firstRun = try {
                io { FirstRun.codeOk(api, code) }
                // what comes next may ask the machine again
                firstRun = firstRun.copy(busy = false)
                then()
                firstRun
            } catch (e: SetupRefused) {
                firstRun.copy(busy = false, wrong = e.wrong)
            } catch (e: KiwiException) {
                firstRun.copy(busy = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** Sign in at the hoster for the master; the page there is opened in the browser, and its account's servers listed. */
    private var hosterFollow: kotlinx.coroutines.Job? = null

    fun firstRunHoster(code: String, hoster: String, keys: Map<String, String> = emptyMap(), open: (url: String) -> Unit) {
        val api = starterApi() ?: return
        if (firstRun.busy || hosterFollow?.isActive == true) return
        firstRun = firstRun.copy(busy = true, problem = null)
        hosterFollow = viewModelScope.launch {
            try {
                val signIn = io { FirstRun.hoster(api, code, hoster, keys) }
                firstRun = firstRun.copy(busy = false, hoster = signIn)
                restore[SAVED_HOSTER] = signIn.handle
                if (signIn.url.isNotEmpty()) open(signIn.url)
                followHoster(api, signIn)
            } catch (e: KiwiException) {
                firstRun = firstRun.copy(busy = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** The hoster's sign-in followed until the servers are listed or it failed; a quarter of an hour at most. */
    private suspend fun followHoster(api: ControlApi, first: HosterSignIn) {
        var signIn = first
        repeat(300) {
            if (signIn.state in setOf("listed", "failed") || firstRun.made != null) return
            delay(3000)
            signIn = io { FirstRun.hosterState(api, signIn.handle) }
            firstRun = firstRun.copy(hoster = signIn)
        }
    }

    /**
     * Android ended Kiwi during the first run (the hoster's sign-in in the browser): the first machine read again,
     * and that sign-in followed on. The answers come back with the screen's saved state; the setup code is typed again.
     */
    private fun firstRunBack() {
        val code = restore.get<String>(SAVED_STARTER) ?: return
        val starter = runCatching { Starter.parse(code) }.getOrNull()
        if (starter == null) {
            firstRunForget()
            return
        }
        firstRun = FirstRunState(starter = starter, busy = true)
        val handle = restore.get<String>(SAVED_HOSTER)
        viewModelScope.launch(AFTER_MADE) {
            // the phone is in a network by now (a Keystore read: not on the screen's thread)
            if (io { phone.membership() } != null) {
                firstRun = FirstRunState()
                firstRunForget()
                return@launch
            }
            readFirstRun()
            val api = starterApi() ?: return@launch
            if (handle.isNullOrEmpty() || firstRun.form == null) return@launch
            hosterFollow = viewModelScope.launch(AFTER_MADE) {
                runCatching {
                    val signIn = io { FirstRun.hosterState(api, handle) }
                    firstRun = firstRun.copy(hoster = signIn)
                    followHoster(api, signIn)
                }
            }
        }
    }

    private val firstRunPrefs by lazy { getApplication<Application>().getSharedPreferences("first-run", android.content.Context.MODE_PRIVATE) }

    /**
     * A network was made here and nobody said that its recovery key is written down: Kiwi was ended while it showed it.
     * It is kept nowhere, so another one takes its place (Home says so).
     */
    var recoveryOpen by mutableStateOf(false)
        private set

    private fun recoveryOpenIs(open: Boolean) {
        recoveryOpen = open
        firstRunPrefs.edit().putBoolean("recovery-open", open).apply()
    }

    private fun firstRunForget() {
        restore.remove<String>(SAVED_STARTER)
        restore.remove<String>(SAVED_HOSTER)
    }

    init {
        firstRunBack()
        viewModelScope.launch(AFTER_MADE) { recoveryOpen = io { firstRunPrefs.getBoolean("recovery-open", false) } }
    }

    /** Make the network: this phone its first controller, under [name]; its key rests under [password], or the screen lock. */
    fun firstRunMake(code: String, answers: Map<String, String>, password: String, name: String, phonePassword: String?, apps: Map<String, List<String>> = emptyMap()) {
        val api = starterApi() ?: return
        if (firstRun.busy) return
        // the key must have a place to rest before the network takes it: after, a lost key could not be made again
        if (phonePassword.isNullOrEmpty() && !vault.can(Lock.ScreenLock)) {
            firstRun = firstRun.copy(problem = Problem.NoScreenLock, detail = null)
            return
        }
        firstRun = firstRun.copy(busy = true, problem = null, detail = null, wrong = emptyMap())
        val starter = firstRun.starter ?: return
        viewModelScope.launch {
            // the key of the kind the answers chose for the secret store: classic unless hybrid was chosen
            val combined = answers["store_keys"] == "combined"
            val key = AgeKey.new(combined)
            firstRun = try {
                val made = io { FirstRun.make(api, code, answers, password, name, key, firstRun.hoster?.handle, apps) }
                madeKey = key
                madePassword = phonePassword
                madeName = name
                // the network takes this key now: the phone keeps its membership at once, not only once the
                // recovery key is written down (a process ended meanwhile would lose the only key on the phone)
                val kept = runCatching { io { phone.keep(membershipOf(starter, made, name), key, phonePassword) } }.isSuccess
                if (made.recoveryKey.isNotEmpty()) recoveryOpenIs(true)
                firstRun.copy(busy = false, made = made, starter = starter, kept = kept).also { firstRunForget() }
            } catch (e: SetupRefused) {
                firstRun.copy(busy = false, wrong = e.wrong, problem = Problem.Refused, detail = e.said)
            } catch (e: KiwiException) {
                firstRun.copy(busy = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** A network backup chosen on this phone, read at once: the file may be gone from where it is later. */
    fun firstRunBackup(uri: android.net.Uri) {
        if (firstRun.busy) return
        firstRun = firstRun.copy(busy = true, backup = null, unread = false, problem = null, detail = null, wrong = emptyMap())
        viewModelScope.launch {
            val read = withContext(Dispatchers.IO) { runCatching { BackupFile.read(getApplication<Application>().contentResolver, uri) }.getOrNull() }
            firstRun = firstRun.copy(busy = false, backup = read, unread = read == null)
        }
    }

    /** The network back from the backup chosen, on the first machine; this phone one of its controllers under [name]. */
    fun firstRunRestore(code: String, opens: String, password: String, name: String, unsigned: Boolean) {
        val api = starterApi() ?: return
        val starter = firstRun.starter ?: return
        val backup = firstRun.backup ?: return
        if (firstRun.busy) return
        // as at the first run: the key must have a place to rest before the network takes it
        if (!vault.can(Lock.ScreenLock)) {
            firstRun = firstRun.copy(problem = Problem.NoScreenLock, detail = null)
            return
        }
        firstRun = firstRun.copy(busy = true, problem = null, detail = null, wrong = emptyMap())
        viewModelScope.launch {
            broughtBack(starter, name) {
                io {
                    val keys = PhoneKeys()
                    try {
                        FirstRun.restore(api, code, backup, opens, password, name, keys.classic, unsigned, other = keys.combined)
                    } catch (e: RestoreRefused) {
                        // the network's keys are of the other kind, which only its backup knows, and an older kiwi-server takes one key
                        if (e.reason != "controller-key") throw e
                        FirstRun.restore(api, code, backup, opens, password, name, keys.combined, unsigned)
                    }
                }
            }
        }
    }

    private var bringingBack: kotlinx.coroutines.Job? = null

    /**
     * The network back from where its backup is ([from]): the first machine fetches it, which takes minutes. An SFTP
     * server nobody confirmed yet: its host keys come first ([FirstRunState.hostKeys]). A connection that breaks is no
     * failure: the machine goes on, and Kiwi asks it how that ended.
     */
    fun firstRunRestoreFrom(code: String, from: BackupAt, opens: String, name: String) {
        val api = starterApi() ?: return
        val starter = firstRun.starter ?: return
        if (firstRun.busy) return
        if (!vault.can(Lock.ScreenLock)) {
            firstRun = firstRun.copy(problem = Problem.NoScreenLock, detail = null)
            return
        }
        firstRun = firstRun.copy(busy = true, asking = false, hostKeys = emptyList(), problem = null, detail = null, wrong = emptyMap())
        bringingBack = viewModelScope.launch {
            broughtBack(starter, name) {
                val keys = io { PhoneKeys() }
                val made = try {
                    io { FirstRun.restoreFrom(api, code, from, opens, name, keys) }
                } catch (e: KiwiException) {
                    if (e.problem != Problem.NoAnswer) throw e
                    firstRun = firstRun.copy(asking = true)
                    howItEnded(api, starter, name, keys) ?: throw e
                }
                // the network is back, and only its answer for this phone went wrong: asked for once more
                if (made.token == null) runCatching { io { FirstRun.cameBack(api, starter, name, keys) } }.getOrNull() ?: made else made
            }
        }
    }

    /** Asks the machine every few seconds, as long as a restore may take; null: it never said. */
    private suspend fun howItEnded(api: ControlApi, starter: Starter, name: String, keys: PhoneKeys): Made? {
        var refused = 0
        repeat(RESTORE_LOOKS) {
            try {
                io { FirstRun.cameBack(api, starter, name, keys) }?.let { return it }
                refused = 0
            } catch (e: KiwiException) {
                // the control page starts anew as the network comes back: what it says in that moment is no last word
                if (e.problem != Problem.NoAnswer && ++refused > RESTORE_REFUSED) throw e
            }
            delay(5_000)
        }
        return null
    }

    /** The owner waits no longer: the machine may still bring the network back, and says so on its page. */
    fun firstRunStopAsking() {
        if (!firstRun.asking) return
        bringingBack?.cancel()
        firstRun = firstRun.copy(busy = false, asking = false, problem = Problem.NoAnswer, detail = null)
    }

    /** What a restore ends with, whichever way it went: this phone a controller of the network, or why not. */
    private suspend fun broughtBack(starter: Starter, name: String, restore: suspend () -> Made) {
        firstRun = try {
            val made = restore()
            val key = made.key ?: throw KiwiException(Problem.BadAnswer)
            madeKey = key
            madePassword = null
            madeName = made.controller ?: name
            val kept = runCatching { io { phone.keep(membershipOf(starter, made, madeName), key, null) } }.isSuccess
            firstRun.copy(busy = false, asking = false, made = made, kept = kept, backup = null).also { firstRunForget() }
        } catch (e: RestoreRefused) {
            firstRun.copy(busy = false, asking = false, hostKeys = e.fingerprints, wrong = if (e.reason == "offsite-confirm") emptyMap() else mapOf(e.reason to e.said))
        } catch (e: KiwiException) {
            firstRun.copy(busy = false, asking = false, problem = e.told(), detail = e.detail)
        }
        // it keeps the recovery key it had: nothing to write down. What went wrong with this phone's part is read first
        if (firstRun.made?.let { it.recoveryKey.isEmpty() && it.error.isEmpty() } == true) firstRunDone()
    }

    /**
     * The recovery key is written down: the phone keeps its membership (at the first machine,
     * by its certificate's sum, until its page moves onto the VPN) and is logged in.
     */
    fun firstRunDone() {
        val made = firstRun.made ?: return
        val starter = firstRun.starter ?: return
        val key = madeKey ?: return
        // one tap: a second would wrap the key anew under a new Keystore key while the first is written
        if (firstRun.busy) return
        firstRun = firstRun.copy(busy = true)
        viewModelScope.launch {
            val me = membershipOf(starter, made, madeName)
            if (!firstRun.kept) {
                try {
                    io { phone.keep(me, key, madePassword) }
                } catch (e: KiwiException) {
                    firstRun = firstRun.copy(busy = false, problem = e.told(), detail = e.detail)
                    return@launch
                }
            }
            val locks = runCatching { io { phone.locks() } }.getOrDefault(emptySet())
            val api = ControlApi(starter.url, null, made.token, pin = starter.pin)
            session = if (made.token != null) Session.In(me, api, key, locks) else Session.Locked(me, locks)
            madeKey = null
            madePassword = null
            recoveryOpenIs(false)
            firstRun = FirstRunState()
            refresh()
        }
    }

    fun firstRunAgain() {
        // not while the network is being made: its answer is this phone's membership
        if (firstRun.busy) return
        hosterFollow?.cancel()
        firstRun = FirstRunState()
        firstRunForget()
    }

    /** This phone's membership of a network made on its first machine: there, by its certificate's sum, until its page moves. */
    private fun membershipOf(starter: Starter, made: Made, name: String): Membership {
        val pin = starter.pin?.let { java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        return Membership(starter.url, name, "", made.ca.orEmpty(), pin, next = made.controlUrl)
    }

    /** A link handed to the app (kiwi://…): offered on Join as controller while the phone is in no network. */
    var offeredLink: String? by mutableStateOf(null)
        private set

    fun offerLink(link: String) {
        // only where Kiwi joins: while joined or locked it would come up later, stale; while Kiwi
        // starts it is kept, and dropped if Kiwi turns out to be joined (Locked below)
        if (session is Session.In || session is Session.Locked || session is Session.Away) return
        if (runCatching { Invite.parse(link) }.isSuccess) offeredLink = link
    }

    fun linkTaken() {
        offeredLink = null
    }

    /** Kiwi's VPN screen asked for (the tile), and a VPN config or link file shared into Kiwi, until taken. */
    var vpnAsked by mutableStateOf(false)
        private set
    var sharedConfig: String? by mutableStateOf(null)
        private set
    /** Whether [sharedConfig] was read by Kiwi's own camera. */
    var sharedScanned by mutableStateOf(false)
        private set
    var sharedLinkFile: String? by mutableStateOf(null)
        private set

    fun openVpn() {
        vpnAsked = true
    }

    /** A machine's page asked for (the note of a machine waiting for unlock), until taken. */
    var machineAsked: String? by mutableStateOf(null)
        private set

    fun openMachine(name: String) {
        if (io.github.derlocke_ng.kiwi.core.isDeviceName(name)) machineAsked = name
    }

    fun machineShown() {
        machineAsked = null
    }

    /** A PC's or laptop's page asked for (the note that it waits for unlock), until taken. */
    var desktopAsked: String? by mutableStateOf(null)
        private set

    fun openDesktop(name: String) {
        if (io.github.derlocke_ng.kiwi.core.isDeviceName(name)) desktopAsked = name
    }

    fun desktopShown() {
        desktopAsked = null
    }

    /** The audit log asked for (the note of something odd), until it is shown. */
    var logAsked by mutableStateOf(false)
        private set

    fun openLog() {
        logAsked = true
    }

    fun logShown() {
        logAsked = false
    }

    /** Something shared into Kiwi: an invite goes to joining, a VPN config to the VPN, a link file to Link a network. */
    fun offerShared(text: String, scanned: Boolean = false) {
        val t = text.trim()
        sharedScanned = scanned
        when {
            runCatching { Invite.parse(t) }.isSuccess -> offerLink(t)
            Linked.isLinkFile(t) -> sharedLinkFile = t
            runCatching { Wire.parse(t) }.isSuccess -> {
                sharedConfig = t
                vpnAsked = true
            }
        }
    }

    fun vpnShown() {
        vpnAsked = false
    }

    fun sharedConfigTaken() {
        sharedConfig = null
    }

    fun sharedLinkFileTaken() {
        sharedLinkFile = null
    }

    /** The owner said no when the system asked whether the app may be the phone's VPN, to join with a phone's code. */
    fun vpnDeclined() {
        if ((session as? Session.Out)?.busy == true) return
        session = Session.Out(problem = Problem.VpnNotAllowed)
    }

    /**
     * Open the key by [lock] and log in. The screen lock and a fingerprint are asked for first, every time: no yes from a
     * moment ago opens Kiwi. [afterAsking] the owner said yes, with what a fingerprint [released].
     */
    fun unlock(lock: Lock, password: String? = null, afterAsking: Boolean = false, released: javax.crypto.Cipher? = null) {
        val now = session as? Session.Locked ?: return
        if (now.busy) return
        if (lock != Lock.Password && !afterAsking) {
            session = now.copy(busy = true, ask = null, cipher = null, problem = null, detail = null)
            viewModelScope.launch {
                session = try {
                    val cipher = io { phone.ready(lock) }
                    now.copy(ask = lock, cipher = cipher, problem = null, detail = null)
                } catch (e: KiwiException) {
                    now.copy(problem = e.told(), detail = e.detail)
                }
                lookAtLock()
            }
            return
        }
        besideFor(now.membership)
        session = now.copy(busy = true, ask = null, cipher = null, problem = null, detail = null)
        viewModelScope.launch {
            val turn = ++unlocking
            var silent: kotlinx.coroutines.Job? = null
            var opened: AgeKey? = null
            val got: Session = try {
                io {
                    val key = phone.open(lock, password, released)
                    opened = key
                    openedBy = lock
                    // what a Kiwi before this kept: several ways in, one from here on
                    runCatching { phone.settle(key, lock) }
                    val locks = phone.locks()
                    // the look of a closed Kiwi may have found the page's new address since this lock screen came up
                    val me = phone.membership()?.takeIf { it.name == now.membership.name && it.store == now.membership.store } ?: now.membership
                    if (me.url != now.membership.url) besideFor(me)
                    elsewhereAsked = 0L
                    val here = now.copy(locks = locks, membership = me)
                    // a control node that says nothing for a while: the machines that wait are shown meanwhile
                    silent = viewModelScope.launch { delay(SILENT_AFTER_MS); awayMeanwhile(here, key, turn) }
                    // a rekey whose end is not known: its new key opened now, while the lock is open (every lock has it)
                    var shut: KiwiException? = null
                    val rekeyed = if (phone.pendingRekey() == null) null else try {
                        phone.openRekeyed(lock, password)
                    } catch (e: KiwiException) {
                        // (the old key may be the right one still; if not, this is why, and never "this key does not fit")
                        shut = e.takeIf { it.problem == Problem.Locked || it.problem == Problem.KeptUnread }
                        null
                    }
                    val inside: Session = try {
                        Session.In(me, loginHere(me, key), key, locks)
                    } catch (e: KiwiException) {
                        // done meanwhile: the control node knows only the new key, and the session holds that one
                        rekeyed?.let { k -> runCatching { Session.In(me, loginHere(me, k), k, locks) }.getOrNull() }
                            // the first machine's page may have moved onto the VPN since: there, with the network's CA
                            ?: movedLogin(me, key, locks, lost = e.problem in SILENT || e.problem == Problem.NotTrusted)
                            ?: (if (addressGone(me, e)) throw KiwiException(Problem.AddressGone, e) else null)
                            // the control node does not answer: what the phone can open itself (it may be the one that waits)
                            ?: awayWith(here, key, e) ?: throw shut?.takeIf { e.problem == Problem.WrongKey || e.problem == Problem.LoggedOut || e.problem == Problem.UnknownController } ?: e
                    }
                    rekeyedKey = rekeyed
                    inside
                }
            } catch (e: KiwiException) {
                val key = opened
                if (e.problem == Problem.JoinWaits && key != null) {
                    // Kiwi was closed while its join waited: waited on, and in with the yes
                    silent?.cancel()
                    joinHeldBefore(now.copy(locks = runCatching { io { phone.locks() } }.getOrDefault(now.locks)), key)
                } else {
                    // a finger set alone by an older Kiwi, taken, and its key shut all the same: another finger was added since
                    val gone = lock == Lock.Biometric && afterAsking && released == null && key == null && e.problem == Problem.Locked
                    val weak = lock == Lock.ScreenLock && afterAsking && key == null && e.problem == Problem.Locked
                    now.copy(
                        // (what an older Kiwi kept may have become another lock by now)
                        locks = runCatching { io { phone.locks() } }.getOrNull()?.takeIf { it.isNotEmpty() } ?: now.locks,
                        busy = false, ask = null, cipher = null, problem = if (gone) Problem.KeyLost else if (weak) Problem.PinNeeded else e.told(), detail = e.detail,
                    )
                }
            }
            lookAtLock()
            silent?.cancel()
            if (turn != unlocking) {
                // locked again by the owner meanwhile: this login opens nothing any more, whatever is typed since
                (got as? Session.In)?.let {
                    it.api.renew = null
                    it.api.token = null
                }
                rekeyedKey = null
                return@launch
            }
            val shown = session
            if (shown is Session.Away && got is Session.Away) {
                // what is looked at or opened already goes on
                session = shown.copy(busy = false, problem = got.problem, detail = got.detail)
            } else {
                if (shown is Session.Away) awayForget()
                session = got
                refresh()
                if (session is Session.Away) awayWatch()
            }
            // a join that stopped before the phone's own place was made: the VPN is still on its one-time place
            val unfinished = getApplication<KiwiApplication>().vpn.seen.name.takeIf { it.endsWith("-join") }?.removeSuffix("-join")
            val inside = session as? Session.In
            if (unfinished != null && inside != null && isDeviceName(unfinished)) session = ownPlaceAfterJoin(inside, unfinished, "")
            // a rekey whose end is not known: asked now
            if (session is Session.In && runCatching { io { phone.pendingRekey() } }.getOrNull() != null) {
                rekey = RekeyShown(step = "unknown")
                rekeyAskAgain()
            }
        }
    }

    /** A join that waited when Kiwi was closed: [heldJoin] again; the one-time VPN goes where it ends without a yes. */
    private suspend fun joinHeldBefore(now: Session.Locked, key: AgeKey): Session {
        heldJoin(now.membership, io { Fingerprint.of(key.public) })?.let { out ->
            val vpn = getApplication<KiwiApplication>().vpn
            if (vpn.seen.name.endsWith("-join")) vpn.forget()
            return out
        }
        return try {
            Session.In(now.membership, io { loginHere(now.membership, key) }, key, now.locks)
        } catch (e: KiwiException) {
            now.copy(busy = false, ask = null, problem = e.told(), detail = e.detail)
        }
    }

    /** Which unlocking is the last one: one begun before Kiwi was locked again opens nothing. */
    private var unlocking = 0

    /** What opened Kiwi: a password that was given is proven ([Phone.settle]). */
    @Volatile private var openedBy: Lock? = null

    /** Still unlocking, and the control node has not answered: the kit's machines shown while the login goes on. */
    private suspend fun awayMeanwhile(now: Session.Locked, key: AgeKey, turn: Int) {
        if (runCatching { io { kits.read()?.first?.forKey } }.getOrNull() != key.public) return
        if (turn != unlocking || (session as? Session.Locked)?.busy != true) return
        session = Session.Away(now.membership, now.locks, key, busy = true)
        awayWatch()
    }

    private var reading = false

    /**
     * Log in. Where the control page opens on the VPN only and Auto-connect has it off here (at home), the VPN comes
     * on and stays while Kiwi is open, and the login goes over it. Blocks, never on the main thread.
     */
    private fun loginHere(me: Membership, key: AgeKey): ControlApi = try {
        loginThere(me, key)
    } catch (e: KiwiException) {
        val vpn = getApplication<KiwiApplication>().vpn
        if (e.problem != Problem.VpnOnly || !kotlinx.coroutines.runBlocking { vpn.hold() }) throw e
        loginThere(me, key)
    }

    /** Where the control node was found last, while it is not at the membership's own name ([io.github.derlocke_ng.kiwi.core.Spare]). */
    @Volatile
    private var foundAt: String? = null

    private fun Membership.now(): Membership = foundAt?.takeIf { it == io.github.derlocke_ng.kiwi.core.Spare.other(url) }?.let { copy(url = it) } ?: this

    private fun loginThere(me: Membership, key: AgeKey): ControlApi {
        val at = me.now().url.takeIf { it != me.url }
        val api = try {
            phone.login(me, key, at)
        } catch (e: KiwiException) {
            // both names lead elsewhere again: its own one, as ever
            if (at == null || e.problem !in SILENT) throw e
            foundAt = null
            phone.login(me, key)
        }
        foundAt = api.base.takeIf { it != me.url }
        return api
    }

    /** [me] at the name its page has by now ([PageAddress.find]); looked for once a minute at most, as it takes some seconds. Blocks. */
    private fun elsewhere(me: Membership): Membership? {
        val at = android.os.SystemClock.elapsedRealtime()
        if (me.next == null && elsewhereAsked != 0L && at - elsewhereAsked < ELSEWHERE_EVERY_MS) return null
        elsewhereAsked = at
        return PageAddress.find(me, lookup)
    }

    @Volatile
    private var elsewhereAsked = 0L

    /** Whether [e] says that the page is not where [me] has it, rather than nothing at all: another certificate of the network, or no such name. Blocks. */
    private fun addressGone(me: Membership, e: KiwiException): Boolean {
        if (me.pin != null) return false
        if (e.problem == Problem.NotTrusted) return generateSequence(e.cause) { it.cause }.take(5).any { it is javax.net.ssl.SSLPeerUnverifiedException }
        if (e.problem !in SILENT) return false
        // only where the network's own name server is asked: any other knows none of its names
        val vpn = getApplication<KiwiApplication>().vpn.seen
        val on = vpn.on && !vpn.quiet || vpn.where == io.github.derlocke_ng.kiwi.core.Where.Site
        return on && lookup.gone(runCatching { java.net.URI(me.url).host }.getOrNull() ?: return false)
    }

    /**
     * The membership where the page went: a first machine's onto the VPN ([Membership.next]), or the network's to another name, the one said
     * before or, with [lost] (it does not answer at the one kept), one it may have by now: logged in there, kept. Blocks.
     */
    private fun movedLogin(me: Membership, key: AgeKey, locks: Set<Lock>, lost: Boolean): Session.In? {
        if (me.caPem.isBlank()) return null
        // (the page's new name: only where the control node in charge answers there)
        val moved = if (me.pin != null) Membership(me.next ?: return null, me.name, me.store, me.caPem)
        else (if (lost) elsewhere(me) else PageAddress.since(me, lookup)) ?: return null
        val api = try {
            loginHere(moved, key)
        } catch (e: KiwiException) {
            return null
        }
        if (me.pin == null) addressMoved(me, moved)
        phone.moved(moved)
        return Session.In(moved, api, key, locks)
    }

    /**
     * The first machine's certificate changed (its page restarted): its start, to compare with its screen again. Asked of whoever
     * just opened Kiwi's lock ([unlock] got as far as the certificate), and of nobody later: whoever finds the locked phone could
     * have it trust another machine.
     */
    var repin: String? by mutableStateOf(null)
        private set
    private var repinSum: ByteArray? = null

    /** Kiwi is left: the question goes, and comes again with the next unlock. */
    private fun repinLeft() {
        repin = null
        repinSum = null
        (session as? Session.Locked)?.takeIf { !it.busy && it.membership.pin != null && it.problem == Problem.NotTrusted }?.let {
            session = it.copy(problem = null, detail = null)
        }
    }

    fun repinLook() {
        val now = session as? Session.Locked ?: return
        if (now.membership.pin == null || now.problem != Problem.NotTrusted) return
        viewModelScope.launch {
            try {
                val sum = io { ControlApi(now.membership.url, null).certificateSha256() }
                if (session !== now) return@launch
                repinSum = sum
                repin = sum.take(8).joinToString(":") { "%02X".format(it) }
            } catch (e: KiwiException) {
                session = now.copy(problem = e.told(), detail = e.detail)
            }
        }
    }

    fun repinSame(same: Boolean) {
        val now = session as? Session.Locked
        val sum = repinSum
        repin = null
        repinSum = null
        if (!same || now == null || sum == null || now.problem != Problem.NotTrusted) return
        val me = now.membership.copy(pin = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(sum))
        viewModelScope.launch {
            runCatching { io { phone.moved(me) } }
            session = now.copy(membership = me, problem = null, detail = null)
        }
    }

    /** The control page's Machines table, filtered by [tableQuery]; [noTable]: the control node has none (older), the app groups itself. */
    var table: Shown<MachineTable> by mutableStateOf(Shown())
        private set

    var tableQuery: String by mutableStateOf("")
        private set

    var noTable: Boolean by mutableStateOf(false)
        private set

    private var tableRead: kotlinx.coroutines.Job? = null

    /** The filter text changed: the table is asked again a moment after the last key. */
    fun query(q: String) {
        tableQuery = q
        readTable(wait = 400)
    }

    /** The table unfiltered, for Home's sites and the Services' grouping, whatever the Machines tab filters. */
    var overview: MachineTable? by mutableStateOf(null)
        private set

    /** The owner pulled the Machines tab: the table with the spinner, and the rest quietly. */
    fun refreshTable() {
        refresh(quiet = true)
        readTable(quiet = false)
    }

    private fun readTable(quiet: Boolean = false, wait: Long = 0) {
        val now = session as? Session.In ?: return
        if (noTable) return
        tableRead?.cancel()
        val q = tableQuery
        table = if (!quiet) table.copy(loading = true, problem = null, detail = null) else table.copy(loading = false)
        tableRead = viewModelScope.launch {
            kotlinx.coroutines.delay(wait)
            try {
                val read = io { MachineTable.read(now.api, q) }
                val whole = if (q.isEmpty()) read else io { MachineTable.read(now.api, "") }
                if (!stillIn(now)) return@launch
                overview = whole
                if (tableQuery == q) table = Shown(value = read)
            } catch (e: KiwiException) {
                when {
                    loggedOut(now, e) || !stillIn(now) -> Unit
                    e.problem == Problem.OldControlNode -> { noTable = true; table = Shown(); overview = null }
                    else -> table = table.copy(loading = false, problem = e.told(), detail = e.detail)
                }
            }
        }
    }

    /**
     * Read the machines and the last look again. A token that is no longer taken locks the app.
     * [quiet]: because the control node said something changed, not because the owner asked:
     * no spinner, and a failure keeps what was shown.
     */
    /** A change came while a read ran: read once more after it. */
    private var readAgain = false

    fun refresh(quiet: Boolean = false) {
        val now = session as? Session.In ?: return
        if (reading) {
            readAgain = true
            return
        }
        reading = true
        if (quiet) changeCount++
        if (!quiet) seen = seen.copy(loading = true, problem = null, detail = null)
        // the page's Home first, beside the rest: what is shown after a login comes without waiting for Kiwi's own reads
        // (a control node found without places the last time is asked again after each login: it may be newer by now)
        if (places != false) readPlace("/", quiet = true)
        viewModelScope.launch {
            try {
                val read = io {
                    // (before anything is asked: a Kiwi put away now still follows its network)
                    runCatching { io.github.derlocke_ng.kiwi.unlock.Watcher.begin(getApplication()) }
                    // the machines first: a control node too old for the app says so here
                    Seen(network = Reading.network(now.api), look = Reading.look(now.api))
                }
                if (!stillIn(now)) return@launch
                // before all the rest is read: whoever joins and puts the phone away at once is told of what waits all the same (30 Dec 2026)
                lookAtWatch(now)
                seen = read
                seenAt = System.currentTimeMillis()
                nowDown(now, read.look?.down.orEmpty().withControl())
                goingDown = io.github.derlocke_ng.kiwi.core.Down.ofControl(down, goingDown, System.currentTimeMillis() / 1000)
                // read here before the stream said it: waited for all the same (20 Dec 2026: the job's page said "does not answer")
                if (downNow().any { it.control }) silent(now, planned = true)
                readTable(quiet = true)
                readSteps(now)
                readPages(now)
                readApplying(now)
                readStore(now)
                caFresh(now)
                pageFresh(now)
                lookAtKit()
                lookAtLan(now)
                // (the role may have changed meanwhile, and with it what may be opened and added)
                if (places == true) lookForAreas(now)
                lookAtJoins()
                watchChanges()
            } catch (e: KiwiException) {
                // the first machine's page moved onto the VPN: the phone follows it there
                if (e.problem in setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress, Problem.NotTrusted) && followMove(now)) return@launch
                // the first machine shows another certificate (its starter started anew): compared again on
                // the lock screen, where Kiwi offers it, before anything more is sent there
                if (e.problem == Problem.NotTrusted && now.membership.pin != null && stillIn(now)) {
                    session = Session.Locked(now.membership, now.locks, problem = e.told(), detail = e.detail)
                    forgetWhatWasRead()
                    return@launch
                }
                if (e.problem in SILENT) silent(now)
                if (e.problem.ofRole) forWhom(now)
                if (!loggedOut(now, e) && !quiet) seen = seen.copy(loading = false, problem = e.told(), detail = e.detail)
            } finally {
                reading = false
                if (readAgain) {
                    readAgain = false
                    if (stillIn(now)) refresh(quiet = true) else refresh()
                }
            }
        }
    }

    /** No admin has said yet whose phone this is (kiwi-server's roles): it may do nothing, and asks until one has. */
    var noPerson by mutableStateOf(false)
        private set
    /** What the control node said of this phone meanwhile: whose it is, and how one logs in to say it. */
    var noPersonMe by mutableStateOf<io.github.derlocke_ng.kiwi.core.Me?>(null)
        private set
    private var personAsk: kotlinx.coroutines.Job? = null

    /** Refused for its role as the network is read: whether that is for want of a person, asked every few seconds while it is. */
    private fun forWhom(now: Session.In) {
        if (personAsk?.isActive == true) return
        personAsk = viewModelScope.launch {
            // waited for a person here: the network is read once there is one, as nothing of it could be until then
            var waited = false
            while (stillIn(now)) {
                val me = runCatching { io { io.github.derlocke_ng.kiwi.core.Me.read(now.api) } }.getOrNull()
                if (!stillIn(now)) break
                // a closed store after an update to roles: the control node knows nobody's role yet, and no admin is waited for
                if (me != null && me.role == null) readStore(now)
                if (!stillIn(now)) break
                // no answer now says nothing either way
                if (me != null) { noPersonMe = me; noPerson = me.role == null }
                waited = waited || noPerson
                me?.let { belongsTo(it.name) }
                if (me?.role != null || me == null && !noPerson) break
                delay(PERSON_ASK_MS)
            }
            noPerson = false
            if (waited && stillIn(now)) refresh()
        }
    }

    /** A machine's first install's steps again, for one that is lost or was replaced: (its name, them). */
    var rebuild: Pair<String, Shown<List<SetupCard>>>? by mutableStateOf(null)
        private set

    fun readRebuild(name: String) {
        val now = session as? Session.In ?: return
        rebuild = name to Shown(loading = true)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Steps.read(now.api, name) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else Shown(problem = e.told(), detail = e.detail)
            }
            if (stillIn(now) && rebuild?.first == name) rebuild = name to read
        }
    }

    /** When the network's CA was last asked for (elapsed time), and over which session. */
    private var caAskedAt = 0L
    private var caAskedBy: ControlApi? = null

    /**
     * The network's CA asked again, after a login and at most every half hour: a rotation's bundle
     * (or its end) is taken over this session's checked connection, kept, and trusted by the
     * session, the Service directory and Auto-connect from then on. The membership as it is now.
     */
    private suspend fun caFresh(now: Session.In, force: Boolean = false): Membership {
        val me = (session as? Session.In)?.takeIf { stillIn(now) }?.membership ?: now.membership
        // a first machine's own certificate is pinned: its CA comes another way (readSteps)
        if (me.pin != null || me.caPem.isBlank()) return me
        val at = android.os.SystemClock.elapsedRealtime()
        if (!force && caAskedBy === now.api && at - caAskedAt < CA_EVERY_MS) return me
        caAskedBy = now.api
        caAskedAt = at
        val ca = runCatching { io { CaBundle.fresh(now.api, me.caPem) } }.getOrNull() ?: return me
        if (!stillIn(now)) return me
        val moved = (session as Session.In).membership.copy(caPem = ca)
        now.api.trust(ca)
        // the session first, before anything waits: a lock or a leave meanwhile is not undone by it
        session = (session as Session.In).copy(membership = moved)
        runCatching { io { phone.moved(moved) } }
        Uri.parse(moved.url).host?.let { getApplication<KiwiApplication>().vpn.homeCa(it, ca) }
        return moved
    }

    /** The page's address as it was looked at last: what was said, and when (elapsed time). */
    private var pageAsked: Pair<String, Long>? = null

    /** The control page has another name (its address said at each login): this session and the phone go there once it answers there. */
    private suspend fun pageFresh(now: Session.In) {
        val me = (session as? Session.In)?.takeIf { stillIn(now) }?.membership ?: return
        val said = now.api.page ?: return
        val at = android.os.SystemClock.elapsedRealtime()
        // one that did not answer there yet is asked again after a while
        if (pageAsked?.let { (what, since) -> what == said && at - since < PAGE_EVERY_MS } == true) return
        pageAsked = said to at
        val to = io { PageAddress.follow(me, said, lookup) } ?: return
        if (stillIn(now)) goTo(now, to)
    }

    /** This session's membership is [to] from now on, its address too where that is another; kept on the phone. */
    private suspend fun goTo(now: Session.In, to: Membership) {
        val before = (session as Session.In).membership
        // (the CA may have been taken anew meanwhile)
        val me = to.copy(caPem = before.caPem)
        if (me.url != before.url) {
            now.api.at(me.url)
            foundAt = null
        }
        session = (session as Session.In).copy(membership = me)
        runCatching {
            io {
                if (me.url != before.url) addressMoved(before, me)
                phone.moved(me)
            }
        }
    }

    /** What is kept by the control page's address goes along to its new one. Blocks. */
    private fun addressMoved(from: Membership, to: Membership) {
        PageMoved.keep(getApplication(), from, to)
        besideFor(to)
    }

    /** Home and Services as the control page shows them on a phone (`/api/home`, `/api/services`); null from an older control node. */
    var homePage: HomePage? by mutableStateOf(null)
        private set
    var servicesPage: ServicesPage? by mutableStateOf(null)
        private set

    /** The control node's secret store is closed: it shows nothing until the network password opens it. */
    var storeClosed by mutableStateOf(false)
        private set

    private suspend fun readStore(now: Session.In) {
        // not known: as before (a card that is wrong is worse than none)
        val closed = runCatching { io { io.github.derlocke_ng.kiwi.core.storeClosed(now.api) } }.getOrDefault(false)
        if (stillIn(now)) storeClosed = closed
        if (closed) lookAtStoreWay(now)
    }

    /**
     * Whether the control node serves its places (kiwi-server 632): then Kiwi draws every area as
     * the page does, from the page's own description; null until asked, false for an older one.
     */
    var places: Boolean? by mutableStateOf(null)
        private set

    /** What a control node was found to serve, by its address: Kiwi starts in the right look at once after a login. */
    private val placesKept = app.getSharedPreferences("places", Context.MODE_PRIVATE)

    /** Whether this control node serves its places: as found now, else as found the last time; null: never asked. */
    fun placesFor(url: String): Boolean? = places ?: if (placesKept.contains(url)) placesKept.getBoolean(url, false) else null

    private fun keepPlaces(now: Session.In, there: Boolean) {
        places = there
        placesKept.edit().putBoolean(now.membership.url, there).apply()
    }

    /** Each place read, by its path (`/devices`, `/hosts/quince?tab=services`). */
    val placeShown = androidx.compose.runtime.mutableStateMapOf<String, Shown<io.github.derlocke_ng.kiwi.core.PlaceAnswer>>()

    /** The Machines table's place with its filter (`/machines?q=state:warn`), as the page's address has it. */
    var machinesPath by mutableStateOf("/machines")
        private set

    fun machinesPlace(path: String) {
        machinesPath = path
        readPlace(path)
    }

    /** Something of a place being sent now: its buttons wait. */
    var placeBusy by mutableStateOf(false)
        private set

    /** Counts what changed on the control node (its stream, a job's end): the page on the screen is read again then, as the control page does. */
    var changeCount by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /** The page on the screen after a change. Nobody asked for it: a failure keeps what is shown. */
    fun followPlace(path: String) {
        val now = session as? Session.In ?: return
        if (path == "/" || placeShown[path]?.let { it.value == null || it.loading } != false) return      // (Overview is read with every change already)
        viewModelScope.launch {
            val read = runCatching { io { io.github.derlocke_ng.kiwi.core.Places.read(now.api, path, placeLooks[path].orEmpty()) } }.getOrNull() ?: return@launch
            if (stillIn(now) && read.place != null && read.once.isEmpty() && placeShown[path]?.loading == false) placeShown[path] = Shown(value = read)
        }
    }

    /** How the long lists of a place are looked at now (a search, how many rows): kept by its screen, asked with every read of it. */
    private val placeLooks = mutableMapOf<String, String>()

    /** The place [path] with its lists looked at so, read again where that is new. */
    fun lookAtLists(path: String, looks: String) {
        if (placeLooks[path].orEmpty() == looks) return
        placeLooks[path] = looks
        if (placeShown[path] != null) readPlace(path)
    }

    fun readPlace(path: String, quiet: Boolean = false) {
        val now = session as? Session.In ?: return
        val before = placeShown[path]
        if (!quiet || before == null) placeShown[path] = (before ?: Shown()).copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            try {
                val looks = placeLooks[path].orEmpty()
                val read = io { io.github.derlocke_ng.kiwi.core.Places.read(now.api, path, looks) }
                // (typed on meanwhile: the answer to the last words counts)
                if (!stillIn(now) || placeLooks[path].orEmpty() != looks) return@launch
                if (read == null) {
                    placeShown[path] = Shown(problem = Problem.OldControlNode)
                } else {
                    if (places != true) lookForAreas(now)
                    if (places != true) keepPlaces(now, true)
                    showOnce(read.once)
                    // what is shown once is never kept with the place
                    if (read.place != null) placeShown[path] = Shown(value = read.copy(once = emptyList())) else placeShown.remove(path)
                }
            } catch (e: KiwiException) {
                if (loggedOut(now, e) || !stillIn(now)) return@launch
                if (e.problem == Problem.OldControlNode && path == "/") keepPlaces(now, false)
                placeShown[path] = (placeShown[path] ?: Shown()).copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** The page's menu from the control node (`/api/areas`); null: Kiwi's own list. */
    var menuAreas: List<io.github.derlocke_ng.kiwi.core.AreaEntry>? by mutableStateOf(null)
        private set

    /** Whether this phone's person may add anything: else no +, as on the page. */
    var mayAdd by mutableStateOf(true)
        private set

    private fun lookForAreas(now: Session.In) {
        viewModelScope.launch {
            // (no answer: what was read before stays)
            val menu = runCatching { io { io.github.derlocke_ng.kiwi.core.Areas.read(now.api) } }.getOrNull() ?: return@launch
            if (stillIn(now)) { menuAreas = menu.areas; mayAdd = menu.mayAdd }
        }
    }

    /** What a `do` is on the page: from the place's own list where it has one, else asked of the control node. */
    fun placeAct(here: String, doing: String, then: (io.github.derlocke_ng.kiwi.core.Act?) -> Unit) {
        val known = placeShown[here]?.value?.acts
        if (known != null && known.containsKey(doing)) return then(known[doing])
        if (doing.startsWith("/") || doing.startsWith("https://")) return then(io.github.derlocke_ng.kiwi.core.Act.Open(doing))
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            val act = try {
                io { io.github.derlocke_ng.kiwi.core.Places.act(now.api, doing, here) }
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                startProblem = e.told() to e.detail
                return@launch
            }
            if (stillIn(now)) then(act)
        }
    }

    /** The control node's words for a form whose screen was left before they came. */
    fun saidLate(words: String) {
        if (session is Session.In) notice = Notice(Notice.What.Said, id = words.trim().lineSequence().first().take(200))
    }

    /** A form of the page sent where the page sends it, with what was typed; then where it led. */
    fun placeSend(here: String, act: io.github.derlocke_ng.kiwi.core.Act.Send, typed: List<Pair<String, String>>, then: (io.github.derlocke_ng.kiwi.core.Sent) -> Unit) {
        val now = session as? Session.In ?: return
        if (placeBusy) return
        placeBusy = true
        viewModelScope.launch {
            try {
                val sent = io { io.github.derlocke_ng.kiwi.core.Places.send(now.api, act.path, act.fields + typed) }
                if (!stillIn(now)) return@launch
                if (sent is io.github.derlocke_ng.kiwi.core.Sent.Shown) {
                    showOnce(sent.once)
                    readPlace(here, quiet = true)
                }
                if (sent is io.github.derlocke_ng.kiwi.core.Sent.Said) {
                    // stayed: the place again, with the page's words
                    readPlace(here, quiet = true)
                }
                when {
                    sent is io.github.derlocke_ng.kiwi.core.Sent.Job -> {
                        startedHere(sent.id)
                        // the page's own Reboot and Power off, at a machine's ⋮
                        val sentOf = act.fields + typed
                        askedDown(now, sentOf.firstOrNull { it.first == "action" }?.second.orEmpty(), sentOf.filter { it.first == "host" }.map { it.second })
                    }
                    // the control node's own sentence; from an older one, what its address says
                    sent is io.github.derlocke_ng.kiwi.core.Sent.Place && sent.said.isNotEmpty() -> notice = Notice(Notice.What.Said, id = sent.said)
                    sent is io.github.derlocke_ng.kiwi.core.Sent.Place && "saved=" in sent.to -> if ("saved=0" !in sent.to) notice = Notice(Notice.What.Saved)
                    sent is io.github.derlocke_ng.kiwi.core.Sent.Said && sent.passing -> notice = Notice(Notice.What.Said, id = sent.text)
                    // no words of the page's own came with it
                    sent is io.github.derlocke_ng.kiwi.core.Sent.Place || sent is io.github.derlocke_ng.kiwi.core.Sent.Said && sent.text.isEmpty() && !sent.bad -> notice = Notice(Notice.What.Done)
                }
                then(sent)
                refresh(quiet = true)
            } catch (e: SwitchWaits) {
                val fields = act.fields + typed
                askSwitch(now, e, fields.lastOrNull { it.first == "at" }?.second.orEmpty()) {
                    placeSend(here, act.copy(fields = fields.filter { it.first != "at" } + ("at" to SwitchWaits.ANYWAY)), emptyList(), then)
                }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e) && stillIn(now)) startProblem = e.told() to e.detail
            } finally {
                placeBusy = false
            }
        }
    }

    /** The network password asked to open the closed store; being sent; what went wrong. */
    var storeAsking by mutableStateOf(false)
        private set
    var storeOpening by mutableStateOf(false)
        private set
    var storeProblem: Pair<Problem, String?>? by mutableStateOf(null)
        private set

    fun askStore(asking: Boolean) {
        storeProblem = null
        if (asking && storeWay == io.github.derlocke_ng.kiwi.core.StoreTap.Way.Key) return openStoreByKey()
        storeAsking = asking
    }

    /** What opens the closed store from this phone: its own key, the network password, or neither. */
    var storeWay: io.github.derlocke_ng.kiwi.core.StoreTap.Way by mutableStateOf(io.github.derlocke_ng.kiwi.core.StoreTap.Way.Password)
        private set

    private suspend fun lookAtStoreWay(now: Session.In) {
        val way = runCatching { io { io.github.derlocke_ng.kiwi.core.StoreTap.way(now.api) } }.getOrNull() ?: return
        if (stillIn(now)) storeWay = way
    }

    /** The owner's tap: nothing is asked, Kiwi's lock was just passed. */
    private fun openStoreByKey() {
        val now = session as? Session.In ?: return
        if (storeOpening) return
        storeOpening = true
        viewModelScope.launch {
            try {
                val store = now.membership.store.ifEmpty { io { io.github.derlocke_ng.kiwi.core.StoreTap.idOf(now.api).also { phone.storeIs(it) } } }
                io { io.github.derlocke_ng.kiwi.core.StoreTap.open(now.api, store, now.key) }
                if (!stillIn(now)) return@launch
                (session as? Session.In)?.let { session = it.copy(membership = it.membership.copy(store = store)) }
                storeClosed = false
                notice = Notice(Notice.What.Said, id = getApplication<Application>().getString(R.string.store_opened))
                refresh()
            } catch (e: KiwiException) {
                if (stillIn(now)) notice = Notice(Notice.What.Said, id = e.words ?: getApplication<Application>().getString(R.string.store_not_opened))
            } finally {
                storeOpening = false
            }
        }
    }

    /**
     * The closed secret store opened with the network password (`POST /api/store/open`);
     * then everything read again. A control node without it: [onOlder] (the page's own login).
     */
    fun openStore(password: String, onOlder: () -> Unit) {
        val now = session as? Session.In ?: return
        if (storeOpening) return
        storeOpening = true
        storeProblem = null
        viewModelScope.launch {
            try {
                var nobody: String? = null
                val opened = io { io.github.derlocke_ng.kiwi.core.openStore(now.api, password) { nobody = it } }
                if (!stillIn(now)) return@launch
                emergency = nobody?.let { EmergencyAsk(it) }
                storeAsking = false
                if (opened) {
                    storeClosed = false
                    refresh()
                } else {
                    onOlder()
                }
            } catch (e: KiwiException) {
                if (!loggedOut(now, e) && stillIn(now)) storeProblem = e.told() to e.detail
            } finally {
                storeOpening = false
            }
        }
    }

    /** An emergency login of this phone that belongs to nobody yet: asked "Who are you?". */
    data class EmergencyAsk(val id: String, val busy: Boolean = false, val problem: Problem? = null, val detail: String? = null)

    var emergency: EmergencyAsk? by mutableStateOf(null)
        private set

    fun emergencyLater() {
        if (emergency?.busy != true) emergency = null
    }

    fun nameEmergency(person: String) {
        val now = session as? Session.In ?: return
        val ask = emergency?.takeIf { !it.busy } ?: return
        emergency = ask.copy(busy = true, problem = null, detail = null)
        viewModelScope.launch {
            val after = try {
                io { io.github.derlocke_ng.kiwi.core.nameEmergency(now.api, ask.id, person) }
                null
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) null else ask.copy(problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) emergency = after
        }
    }

    /** The forgotten network password: "ask" while its form is open. */
    var forgotten: RekeyShown by mutableStateOf(RekeyShown())
        private set

    fun askForgotten(asking: Boolean) {
        askStore(false)
        forgotten = RekeyShown(step = if (asking) "ask" else "")
    }

    /** A new network password with the recovery key; the closed store is open after it. */
    fun newPassword(recovery: String, new: String) {
        val now = session as? Session.In ?: return
        if (forgotten.busy) return
        forgotten = RekeyShown(step = "ask", busy = true)
        viewModelScope.launch {
            var nobody: String? = null
            val failed = try {
                io { io.github.derlocke_ng.kiwi.core.Recovery.newPassword(now.api, recovery, new) { nobody = it } }
                null
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                e
            }
            if (!stillIn(now)) return@launch
            if (failed != null) {
                forgotten = RekeyShown(step = "ask", problem = failed.told(), said = failed.detail)
            } else {
                forgotten = RekeyShown()
                emergency = nobody?.let { EmergencyAsk(it) }
                storeClosed = false
                notice = Notice(Notice.What.Saved)
                refresh()
            }
        }
    }

    /** A new recovery key: "" what it is, "key" shown, "both" (keep the old one too), "done". In memory only while its screen is open. */
    var newRecovery: RekeyShown by mutableStateOf(RekeyShown())
        private set

    fun newRecoveryShow() {
        val kind = storeKeys.value ?: return
        if (session !is Session.In || newRecovery.busy) return
        newRecovery = RekeyShown(step = "key", recovery = AgeKey.new(combined = kind.combined).secret)
    }

    fun newRecoveryClosed() {
        newRecovery = RekeyShown()
    }

    fun newRecoveryTake(typed: String, password: String) {
        val now = session as? Session.In ?: return
        val secret = newRecovery.recovery ?: return
        if (newRecovery.busy || !Rekey.typedRight(secret, typed)) return
        newRecovery = newRecovery.copy(busy = true, said = null, problem = null)
        viewModelScope.launch {
            val shown = try {
                when (val end = io { io.github.derlocke_ng.kiwi.core.Recovery.replace(now.api, password, AgeKey.of(secret)) }) {
                    io.github.derlocke_ng.kiwi.core.Recovery.End.Done -> RekeyShown(step = "done")
                    is io.github.derlocke_ng.kiwi.core.Recovery.End.Both -> RekeyShown(step = "both", said = end.said)
                    is io.github.derlocke_ng.kiwi.core.Recovery.End.NotDone -> newRecovery.copy(busy = false, said = end.said)
                    // no answer: it may be in place
                    io.github.derlocke_ng.kiwi.core.Recovery.End.NotKnown -> RekeyShown(step = "both")
                }
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                newRecovery.copy(busy = false, problem = e.told(), said = e.detail)
            }
            if (shown.step == "done") recoveryOpenIs(false)
            // its screen left meanwhile: nothing of it is shown again
            if (stillIn(now) && newRecovery.recovery == secret) newRecovery = shown
        }
    }

    // ---- the network password and the recovery key both lost (core's CredentialReset) ----

    /** How the credential reset stands. */
    var reset: Shown<io.github.derlocke_ng.kiwi.core.ResetSeen> by mutableStateOf(Shown())
        private set

    /** The new recovery key while both are set: "key" shown, "both" (perhaps in place), "done". In memory only while its screen is open. */
    var bothLost: RekeyShown by mutableStateOf(RekeyShown())
        private set

    fun readReset() = resetDo { io.github.derlocke_ng.kiwi.core.CredentialReset.read(it) ?: throw KiwiException(Problem.OldControlNode) }

    fun askReset() {
        val own = (session as? Session.In)?.key ?: return
        resetDo { io.github.derlocke_ng.kiwi.core.CredentialReset.ask(it, own) }
    }

    fun confirmReset() {
        val seen = reset.value ?: return
        resetDo { io.github.derlocke_ng.kiwi.core.CredentialReset.confirm(it, seen) }
    }

    fun stopReset() {
        val seen = reset.value ?: return
        resetDo { io.github.derlocke_ng.kiwi.core.CredentialReset.stop(it, seen) }
    }

    private fun resetDo(step: (ControlApi) -> io.github.derlocke_ng.kiwi.core.ResetSeen) {
        val now = session as? Session.In ?: return
        if (reset.loading) return
        reset = reset.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val shown = try {
                Shown(value = io { step(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                reset.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (stillIn(now)) reset = shown
        }
    }

    fun bothLostShowKey() {
        // its kind is the store's: not known, no key is made
        val kind = storeKeys.value ?: return
        if (session !is Session.In || bothLost.busy) return
        bothLost = RekeyShown(step = "key", recovery = AgeKey.new(combined = kind.combined).secret)
    }

    fun bothLostClosed() {
        bothLost = RekeyShown()
        reset = Shown()
    }

    fun bothLostFinish(typed: String, password: String) {
        val now = session as? Session.In ?: return
        val secret = bothLost.recovery ?: return
        if (bothLost.busy || !Rekey.typedRight(secret, typed)) return
        bothLost = bothLost.copy(busy = true, said = null, problem = null)
        viewModelScope.launch {
            val shown = try {
                when (val end = io { io.github.derlocke_ng.kiwi.core.CredentialReset.finish(now.api, password, AgeKey.of(secret), now.key, reset.value?.at ?: 0) }) {
                    io.github.derlocke_ng.kiwi.core.Recovery.End.Done -> RekeyShown(step = "done")
                    is io.github.derlocke_ng.kiwi.core.Recovery.End.Both -> RekeyShown(step = "both", said = end.said)
                    is io.github.derlocke_ng.kiwi.core.Recovery.End.NotDone -> bothLost.copy(busy = false, said = end.said)
                    // no answer: they may be in place
                    io.github.derlocke_ng.kiwi.core.Recovery.End.NotKnown -> RekeyShown(step = "both")
                }
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                bothLost.copy(busy = false, problem = e.told(), said = e.detail)
            }
            if (stillIn(now) && bothLost.recovery == secret) bothLost = shown
        }
    }

    /** The control node has no `/api/home`: Kiwi's own Home and Services, as before. */
    private var noPages = false

    /** The page's bar of a running job, under the header bar of every screen but the job's own (kiwi-server 1248). */
    var applying: io.github.derlocke_ng.kiwi.core.ApplyingBar? by mutableStateOf(null)
        private set

    /** The control node has no `/api/applying`: Kiwi's own line of the jobs started here, as before. */
    private var noApplying = false

    /** The jobs opened here: a failed one's bar goes once its job was looked at, as the page remembers it. */
    private val jobsOpened = mutableSetOf<String>()

    /** The jobs whose end was told already: the page's word for it is not said twice. */
    private val jobsTold = mutableSetOf<String>()
    private var applyingLoop: kotlinx.coroutines.Job? = null

    private suspend fun readApplying(now: Session.In) {
        if (noApplying) return
        val stood = applying != null
        val shown = applying?.job.orEmpty()
        val answer = try {
            io { io.github.derlocke_ng.kiwi.core.Applyings.ask(now.api, shown) }
        } catch (e: KiwiException) {
            if (loggedOut(now, e)) return
            return
        }
        if (!stillIn(now)) return
        if (answer == null) {
            noApplying = true
            applying = null
            return
        }
        applying = answer.bar?.takeUnless { it.level == "bad" && it.job in jobsOpened }
        // ended well: the page's one word at the foot, unless Kiwi told that job's end itself. Asked with nothing shown before, the
        // control node says "The machines took the change" all the same (it takes it for the end of a bar): no word then
        if (stood && answer.toast.isNotEmpty() && shown !in jobsTold && shown !in mine) notice = Notice(Notice.What.Said, id = answer.toast)
        if (shown.isNotEmpty()) jobsTold += shown
        // asked again every 3 seconds while it runs, as the page does
        if (applying?.level == "run" && applyingLoop?.isActive != true) {
            applyingLoop = viewModelScope.launch {
                while (applying?.level == "run") {
                    delay(3_000)
                    if (session !== now) return@launch
                    readApplying(now)
                }
            }
        }
    }

    /** The site opened in the network map, where it has a box for each site; "": none. */
    private var mapSite = ""

    fun openInMap(site: String) {
        val now = session as? Session.In ?: return
        mapSite = site
        viewModelScope.launch { readPages(now) }
    }

    private suspend fun readPages(now: Session.In) {
        if (noPages) return
        try {
            val site = mapSite
            val home = io { Pages.home(now.api, site) }
            // with the page's places, Services is its place: only Home's map is read here (the place's map slot)
            val services = if (placesFor(now.membership.url) == true) null else io { Pages.services(now.api) }
            if (!stillIn(now)) return
            homePage = home
            servicesPage = services
        } catch (e: KiwiException) {
            // older: as before; anything else keeps what was shown, the next read tries again
            if (e.problem == Problem.OldControlNode && stillIn(now)) {
                noPages = true
                homePage = null
                servicesPage = null
            }
        }
    }

    /**
     * Check now, as the page's header bar: the control node checks every machine anew (a
     * control node without it: read again only), then what is shown is read again.
     */
    fun checkNow() {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            try {
                io { io.github.derlocke_ng.kiwi.core.checkNow(now.api) }
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
            }
            refresh()
        }
    }

    /** Mute on Home: the warning is left out from now on, and Home read again. */
    fun mute(machine: String, key: String) {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            try {
                io { io.github.derlocke_ng.kiwi.core.mute(now.api, machine, key) }
                if (stillIn(now)) notice = Notice(Notice.What.Muted, id = machine)
                refresh(quiet = true)
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) seen = seen.copy(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** The machines still to set up (the control page's Home cards, `/api/steps`). */
    var steps: List<SetupCard> by mutableStateOf(emptyList())
        private set

    /** The steps alone, again: this phone is on the VPN now, and the control node sees it a moment later. */
    fun stepsAgain() {
        val now = session as? Session.In ?: return
        viewModelScope.launch { readSteps(now) }
    }

    private suspend fun readSteps(now: Session.In) {
        // a first run that did not hand over the network's CA: taken now, from the pinned first machine itself
        if (now.membership.pin != null && now.membership.caPem.isBlank()) {
            val ca = runCatching { io { now.api.call("GET", "/api/ca").text("ca") } }.getOrNull()
            if (!ca.isNullOrBlank() && stillIn(now)) {
                val me = now.membership.copy(caPem = ca)
                runCatching { io { phone.moved(me) } }
                session = now.copy(membership = me)
                return
            }
        }
        val read = runCatching { io { Steps.read(now.api) } }.getOrNull() ?: return
        if (!stillIn(now)) return
        steps = read
        // where the page goes when the first machine is set up: kept, so the phone finds it there
        val to = read.firstOrNull { it.here }?.movesTo
        if (to != null && now.membership.pin != null && now.membership.next != to) {
            val me = now.membership.copy(next = to)
            runCatching { io { phone.moved(me) } }
            session = now.copy(membership = me)
        }
    }

    /**
     * The first machine is set up and its page moved onto the VPN with the network's CA, or the page has the new name
     * by now that it said before: the phone logs in there with its key and keeps that address from then on. False: not (yet).
     */
    private suspend fun followMove(now: Session.In): Boolean {
        val me = now.membership
        if (me.next == null && me.pin != null) return false
        val got = runCatching { io { movedLogin(me, now.key, now.locks, lost = true) } }.getOrNull() ?: return false
        if (session != now) return true
        session = got
        // read again from the new place once this read has ended
        viewModelScope.launch {
            while (reading) delay(100)
            refresh()
        }
        return true
    }

    /** Whether the app is on the screen: only then are the control node's changes listened to. */
    private var inFront = false
    private var changes: Changes? = null
    private var listening: kotlinx.coroutines.Job? = null

    /** The login the stream listens with: a new one (the first machine's page moved) gets its own stream. */
    private var listeningTo: ControlApi? = null
    private var soon: kotlinx.coroutines.Job? = null

    /** The app came to the screen, or left it. */
    /** When Kiwi went out of sight (elapsed realtime), or 0: kept here, not by an activity that may be made anew. */
    var leftAt = 0L

    /** Out of sight for as long as Kiwi stays open: locked now, also where nobody comes back ([LockTimer]). */
    fun lockAway() {
        if (inFront || leftAt == 0L) return
        val out = android.os.SystemClock.elapsedRealtime() - leftAt
        // (at once is the screen's going off, and never is never: no timer for either)
        if (autoLock <= 0) return
        val left = autoLock * 60_000L - out
        // what is under way is not cut off: a file coming in, a page's own being saved, a new key being asked for
        val busy = fetching?.isActive == true || placeBusy || rekey.busy || awayOpening != null || (session as? Session.In)?.busy == true
        // Android lets a sleeping phone's alarms through every nine minutes only: the next one would come too late, and nobody uses it
        val asleep = getApplication<Application>().getSystemService(android.os.PowerManager::class.java)?.isDeviceIdleMode == true
        if ((left <= 0 || asleep) && !busy) lock(Session.Why.Idle) else LockTimer.start(getApplication(), if (left > 0) left else BUSY_AGAIN_MS)
    }

    /** Minutes out of sight until Kiwi locks by itself, as the owner set it ([LockTimer.minutes]). */
    var autoLock: Int by mutableStateOf(5)
        private set

    fun autoLockAfter(minutes: Int) {
        autoLock = minutes
        LockTimer.setMinutes(getApplication(), minutes)
    }

    fun goneTooLong(ms: Long): Boolean = autoLock > 0 && ms > autoLock * 60_000L

    /** The person this phone's key belongs to, as the control node last said it; else the phone's own name there. */
    var whose: String by mutableStateOf("")
        private set
    private val lockPrefs by lazy { getApplication<Application>().getSharedPreferences("lock", android.content.Context.MODE_PRIVATE) }

    private fun belongsTo(name: String) {
        if (name == whose) return
        whose = name
        lockPrefs.edit().putString("whose", name).apply()
    }

    init {
        viewModelScope.launch(AFTER_MADE) { autoLock = io { LockTimer.minutes(getApplication()) }; whose = io { lockPrefs.getString("whose", "").orEmpty() } }
    }

    fun foreground(on: Boolean) {
        inFront = on
        if (!on) repinLeft()
        getApplication<KiwiApplication>().lockAway = ::lockAway
        getApplication<KiwiApplication>().screenOff = { if (autoLock == 0) lock(Session.Why.Idle) }
        // (locked already, nothing is left to wait for)
        if (on || autoLock <= 0 || !(session is Session.In || session is Session.Away || (session as? Session.Locked)?.busy == true)) LockTimer.stop(getApplication()) else LockTimer.start(getApplication(), autoLock * 60_000L)
        io.github.derlocke_ng.kiwi.unlock.Watcher.inFront = on
        letGo?.cancel()
        if (on) {
            watchChanges()
            // Auto-connect that the phone did not let start from the background starts from here
            getApplication<KiwiApplication>().vpn.inSight()
            // what was said before Kiwi left the screen may be long over
            (session as? Session.In)?.takeIf { silentSince != null || down.isNotEmpty() }?.let { if (silentSince != null) silent(it) else refresh(quiet = true) }
            return
        }
        stopWatching()
        // it waits for a person soon, or does already: looked for again before the quarter of an hour is over (the watch
        // token is read for it, from the Keystore: not on the screen's thread, which Android is ending the activity on)
        if (downNow().isNotEmpty() || silentSince != null || session is Session.Away) {
            val back = awayMachines.firstOrNull { it.shows == Shows.Opened }?.name ?: goingDown?.name
            viewModelScope.launch(Dispatchers.IO) {
                io.github.derlocke_ng.kiwi.unlock.Watcher.waitedFor(getApplication(), back)
                io.github.derlocke_ng.kiwi.unlock.Watcher.soon(getApplication(), first = true)
            }
        }
        // a VPN held on at home goes off a while after Kiwi is out of sight, or after a download it still makes
        letGo = viewModelScope.launch {
            delay(HELD_AFTER_MS)
            fetching?.join()
            getApplication<KiwiApplication>().vpn.release()
        }
    }

    private var letGo: kotlinx.coroutines.Job? = null

    override fun onCleared() {
        LockTimer.stop(getApplication())
        getApplication<KiwiApplication>().screenOff = null
        getApplication<KiwiApplication>().lockAway = null
        getApplication<KiwiApplication>().vpn.release()
        super.onCleared()
    }

    /**
     * While logged in and on the screen: listen to what the control node says changed, and read
     * again what is shown, a moment after (changes come in bursts). A stream that breaks is
     * opened again, a little later each time.
     */
    private fun watchChanges() {
        val now = session as? Session.In ?: return
        if (!inFront || (listening?.isActive == true && listeningTo === now.api)) return
        listening?.cancel()
        changes?.close()
        listeningTo = now.api
        listening = viewModelScope.launch {
            var wait = 5_000L
            var last = ""
            while (stillIn(now) && inFront) {
                var first = true
                val began = android.os.SystemClock.elapsedRealtime()
                val stream = Changes(now.api).also { changes = it }
                try {
                    io {
                        stream.watch(
                            onDown = { list -> viewModelScope.launch { heardDown(now, list) } },
                            onWaiting = { list -> viewModelScope.launch { if (stillIn(now)) waits = list } },
                            onApplying = { viewModelScope.launch { if (stillIn(now)) readApplying(now) } },
                        ) { mark ->
                            // the first mark is the one it starts with (who waits is said after it): something changed only
                            // where it is not the last one of the stream before
                            val news = !first || last.isNotEmpty() && mark != last
                            if (first) viewModelScope.launch { if (stillIn(now)) waits = emptyList() }
                            first = false
                            last = mark
                            if (news) viewModelScope.launch { changed(now) }
                        }
                    }
                    // its token ran out after ten minutes: opened again with a new one, at once
                    wait = if (android.os.SystemClock.elapsedRealtime() - began > 60_000L) 200L else 5_000L
                } catch (e: KiwiException) {
                    if (e.problem == Problem.LoggedOut) {
                        loggedOut(now, e)
                        return@launch
                    }
                    if (e.problem == Problem.VpnOnly) loggedOut(now, e)
                    if (e.problem in SILENT) silent(now)
                    // an older control node has no stream: nothing to listen to
                    if (e.problem == Problem.OldControlNode) return@launch
                }
                kotlinx.coroutines.delay(wait)
                wait = (wait * 2).coerceIn(5_000L, 60_000L)
            }
        }
    }

    private fun changed(now: Session.In) {
        soon?.cancel()
        soon = viewModelScope.launch {
            kotlinx.coroutines.delay(800)
            if (!stillIn(now)) return@launch
            refresh(quiet = true)
            if (activity.value != null) readActivity()
        }
    }

    private fun stopWatching() {
        changes?.close()
        changes = null
        listening?.cancel()
        listening = null
    }

    /** The incidents this phone said it has, asked and not answered yet: not asked twice. */
    var havingIt by mutableStateOf(emptySet<String>())
        private set

    /** "I have it": the emergency is told no more, and the look read again. */
    fun haveIt(key: String) {
        val now = session as? Session.In ?: return
        if (key in havingIt) return
        havingIt = havingIt + key
        viewModelScope.launch {
            try {
                io { io.github.derlocke_ng.kiwi.core.haveIt(now.api, key) }
                refresh()
            } catch (e: KiwiException) {
                // not taken: it may be asked again
                havingIt = havingIt - key
                if (!loggedOut(now, e)) seen = seen.copy(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** "Publish the restored network" asked and not answered yet: not asked twice. */
    var publishing by mutableStateOf(false)
        private set

    /** The network restored from a network backup reaches the machines, [without] the controllers removed since; Home read again. */
    fun publishRestored(without: List<String> = emptyList()) {
        val now = session as? Session.In ?: return
        if (publishing) return
        publishing = true
        viewModelScope.launch {
            try {
                io { io.github.derlocke_ng.kiwi.core.publishRestored(now.api, without) }
                if (stillIn(now)) notice = Notice(Notice.What.Published)
                refresh()
            } catch (e: KiwiException) {
                if (!loggedOut(now, e)) seen = seen.copy(problem = e.told(), detail = e.detail)
            } finally {
                publishing = false
            }
        }
    }

    /** Controllers' forms: the SSH CA, a certificate just signed (shown, not kept), what the control node said. */
    var keys: KeysShown by mutableStateOf(KeysShown())
        private set

    fun readSshCa() {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            val ca = try {
                io { ControlKeys.sshCa(now.api) }
            } catch (e: KiwiException) {
                loggedOut(now, e)
                null
            }
            if (stillIn(now)) keys = keys.copy(sshCa = ca)
        }
    }

    fun changePassword(old: String, new: String, again: String) = keysDo({ keys.copy(passwordSaid = it) }) { api ->
        ControlKeys.changePassword(api, old, new, again)
        keys.copy(changed = true, passwordSaid = null)
    }

    fun signSshKey(key: String, days: Int) = keysDo({ keys.copy(caSaid = it) }) { api -> keys.copy(certificate = ControlKeys.signSshKey(api, key, days), caSaid = null) }

    private fun keysDo(refused: (String) -> KeysShown, block: (ControlApi) -> KeysShown) {
        val now = session as? Session.In ?: return
        if (keys.busy) return
        keys = keys.copy(busy = true, passwordSaid = null, caSaid = null)
        viewModelScope.launch {
            val after = try {
                io { block(now.api) }.copy(busy = false)
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                // no answer in time: the control node does it after its running job, so it may still go through
                val said = if (e.problem == Problem.NoAnswer) getApplication<Application>().getString(R.string.keys_after_job) else e.detail ?: e.message.orEmpty()
                refused(said).copy(busy = false)
            }
            if (stillIn(now)) keys = after
        }
    }

    /** Close the secret store now, as the Audit log page's button: nothing is checked or done by itself until the next login on the page. */
    fun closeStore(done: () -> Unit) {
        val now = session as? Session.In ?: return
        if (closing) return
        closing = true
        viewModelScope.launch {
            try {
                io { ControlKeys.closeStore(now.api) }
                // the login it was asked from only: another one since is not locked by it
                if (stillIn(now)) done()
            } catch (e: KiwiException) {
                // said on the Audit log, where the button is
                if (!loggedOut(now, e) && stillIn(now)) {
                    val said = if (e.problem == Problem.NoAnswer) getApplication<Application>().getString(R.string.keys_after_job) else e.detail
                    timeline = timeline.copy(loading = false, problem = e.told(), detail = said)
                }
            } finally {
                closing = false
            }
        }
    }

    /** Close the secret store was asked and has no answer yet. */
    var closing by mutableStateOf(false)
        private set

    /** The Audit log by day, or a machine's ([timelineFor]): one at a time. */
    private var timeline: Shown<Timeline> by mutableStateOf(Shown())
    private var timelineFor: String? by mutableStateOf(null)

    /** The control node has no Audit log by day (before kiwi-server 585): the jobs and lines as before. */
    var noTimeline by mutableStateOf(false)
        private set

    fun timelineOf(machine: String?): Shown<Timeline> = if (timelineFor == machine) timeline else Shown(loading = true)

    fun readTimeline(show: String, machine: String?) {
        val now = session as? Session.In ?: return
        if (timelineFor != machine) {
            timelineFor = machine
            timeline = Shown()
        }
        timeline = timeline.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            val read = try {
                Shown(value = io { Timelines.read(now.api, show, machine) })
            } catch (e: KiwiException) {
                if (e.problem == Problem.OldControlNode && machine == null) {
                    noTimeline = true
                    return@launch
                }
                if (loggedOut(now, e)) Shown() else timeline.copy(loading = false, problem = e.told(), detail = e.detail)
            }
            if (stillIn(now) && timelineFor == machine) timeline = read
        }
    }

    /** Read the control node's Activity. */
    fun readActivity() {
        val now = session as? Session.In ?: return
        if (activity.loading) return
        activity = activity.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            activity = try {
                Shown(value = io { Reading.activity(now.api) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) Shown() else activity.copy(loading = false, problem = e.told(), detail = e.detail)
            }
        }
    }

    /** Ask for the logins of a machine's services, passwords included. The control node writes down that it was asked. */
    fun showLogins(machine: String) {
        val now = session as? Session.In ?: return
        if (logins?.first == machine && logins?.second?.loading == true) return
        logins = machine to Shown(loading = true)
        viewModelScope.launch {
            val shown = try {
                Shown(value = io { Reading.logins(now.api, machine) })
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                Shown(problem = e.told(), detail = e.detail)
            }
            // only if the owner is still on that machine's page
            if (logins?.first == machine) logins = machine to shown
        }
    }

    /** Forget the logins: the owner left the machine's page, or hid them. */
    fun hideLogins() {
        logins = null
    }

    /**
     * Whether [now] is still the login in use: the same token, whatever else changed since (a
     * lock set anew makes another Session.In of the same login).
     */
    private fun stillIn(now: Session.In): Boolean = (session as? Session.In)?.api === now.api

    /** A token that is no longer taken, and no new one to be had with the key, locks the app. Says whether that happened. */
    private fun loggedOut(now: Session.In, e: KiwiException): Boolean {
        // refused from this network (the phone came home, Auto-connect took the VPN off): on again, and read over it
        if (e.problem == Problem.VpnOnly) {
            viewModelScope.launch {
                if (!getApplication<KiwiApplication>().vpn.hold() || !stillIn(now)) return@launch
                now.api.afresh()
                refresh(quiet = true)
            }
        }
        if (e.problem != Problem.LoggedOut) return false
        if (stillIn(now)) {
            val current = session as Session.In
            current.api.renew = null
            session = Session.Locked(current.membership, current.locks, problem = e.problem)
            forgetWhatWasRead()
        }
        return true
    }

    private fun forgetWhatWasRead() {
        leaveBackup()
        muchOfBackup = null
        networkName = null
        emergency = null
        oldPhone = null
        oldPhoneLeft = null
        controllerWarning = null
        // what was shown once and what opens keys goes with the login: the recovery key, a certificate, Kiwi's password
        rekey = RekeyShown()
        takeOver = null
        switchAsk = null
        havingIt = emptySet()
        rekeyLeft = false
        rekeyedKey = null
        keys = KeysShown()
        timeline = Shown()
        timelineFor = null
        noTimeline = false
        // what is still on its way is for a login that ended
        tableRead?.cancel()
        snapshotsRead?.cancel()
        eraseRead?.cancel()
        settingsRead?.cancel()
        deviceRead?.cancel()
        notice = null
        down = emptyList()
        waits = emptyList()
        awayForget()
        openedAt.clear()
        silentSince = null
        silence?.cancel()
        running.clear()
        mine.clear()
        quietly.values.forEach { it.cancel() }
        quietly.clear()
        seen = Seen()
        homePage = null
        mapSite = ""
        placeLooks.clear()
        servicesPage = null
        noPages = false
        storeClosed = false
        places = null
        menuAreas = null
        mayAdd = true
        placeShown.clear()
        storeAsking = false
        storeProblem = null
        forgotten = RekeyShown()
        newRecovery = RekeyShown()
        bothLost = RekeyShown()
        reset = Shown()
        overview = null
        table = Shown()
        tableQuery = ""
        noTable = false
        activity = Shown()
        devices = Shown()
        device = Shown()
        accounts = Shown()
        erasePlan = Shown()
        snapshots = Shown()
        disks = Shown()
        storeKeys = Shown()
        firmwareRead?.cancel()
        firmware = null
        netbootRead?.cancel()
        netboot = null
        controllers = Shown()
        controllerRemoved = null
        stopFetch = true
        fetching?.cancel()
        machineForm = Shown()
        machineAddAgain()
        media = null
        steps = emptyList()
        addChoices = Shown()
        added = null
        accountMade = null
        invites = Shown()
        movesRead?.cancel()
        moves = null
        movePlanRead?.cancel()
        movePlan = Shown()
        shownOnce = null
        onceNext.clear()
        shownAsCode = false
        joinWatch?.cancel()
        joinAsks = emptyList()
        joinShown = null
        applyingLoop?.cancel()
        applying = null
        rebuild = null
        desktopInstall = null
        linkedNow = null
        clearAppLog()
        io.github.derlocke_ng.kiwi.ui.forgetCopied(getApplication())
        settings = Shown()
        saved = null
        access = Shown()
        sources = Shown()
        sourcesSaid = null
        linked = Shown()
        computers = Shown()
        computersSaid = null
        offered = Shown()
        following?.cancel()
        followed = null
        stopWatching()
        logins = null
    }

    /** The owner is being asked, or declined. */
    fun asked(declined: Boolean = false) {
        val now = session as? Session.Locked ?: return
        session = if (declined) now.copy(ask = null, cipher = null, problem = Problem.Locked, detail = null) else now.copy(ask = null, cipher = null)
    }

    /** Set a lock (with another [password], set it anew), or take it away. Only while unlocked. */
    fun setLock(lock: Lock, on: Boolean, password: String? = null) {
        val now = session as? Session.In ?: return
        if (now.busy) return
        session = now.copy(busy = true, problem = null)
        viewModelScope.launch {
            session = try {
                io {
                    if (on) phone.set(lock, now.key, password) else phone.remove(lock)
                    now.copy(busy = false, locks = phone.locks())
                }
            } catch (e: KiwiException) {
                now.copy(busy = false, problem = e.told())
            }
        }
    }

    /** A way in was chosen, or left again: what went wrong on the other is not shown there. */
    fun startOver() {
        // a look around still running is ended: its answer would come in over the next
        looking?.cancel()
        around = Shown()
        foundNetwork = null
        if ((session as? Session.Out)?.busy == false) session = Session.Out()
    }

    /** The networks found on the Wi-Fi the phone is on: the status names their machines lead to. */
    var around: Shown<List<String>> by mutableStateOf(Shown())
        private set

    /** Ask the addresses of the Wi-Fi (or cable) the phone is on which network they belong to. */
    private var looking: kotlinx.coroutines.Job? = null

    fun lookAround() {
        if (session !is Session.Out || around.loading) return
        around = Shown(loading = true)
        looking?.cancel()
        looking = viewModelScope.launch {
            around = try {
                Shown(
                    value = io {
                        val networks = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
                        @Suppress("DEPRECATION")
                        val lan = networks?.allNetworks.orEmpty().firstOrNull { n ->
                            networks?.getNetworkCapabilities(n)?.let {
                                // a VPN carries the transport of the network under it: not that one
                                !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                                    (it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                            } == true
                        } ?: throw KiwiException(Problem.NoLan)
                        val (own, prefix) = lanToScan(networks?.getLinkProperties(lan)?.linkAddresses.orEmpty().map { it.address to it.prefixLength })
                        visitor.look(lanAround(own, prefix), socket = { lan.socketFactory.createSocket() }, sockets = lan.socketFactory)
                    },
                )
            } catch (e: KiwiException) {
                Shown(problem = e.told(), detail = e.detail)
            }
        }
    }

    /** A network found by a name, until a person said whether its code is the right one ([foundSame]). */
    var foundNetwork: Visit? by mutableStateOf(null)
        private set

    /**
     * Find the network from a name of it, or from its QR code (or that code's link, pasted). The QR code names the
     * network's CA and it is used from now on; with a name alone its mark is compared first, and nothing kept before.
     */
    fun find(name: String) {
        if ((session as? Session.Out)?.busy != false) return
        val code = io.github.derlocke_ng.kiwi.core.UseCode.parse(name)
        foundNetwork = null
        session = Session.Out(busy = true)
        viewModelScope.launch {
            session = try {
                val visit = io { visitor.ask(code?.host ?: name, code?.mark) }
                if (code != null) {
                    use(visit)
                } else {
                    foundNetwork = visit
                    Session.Out()
                }
            } catch (e: KiwiException) {
                Session.Out(problem = e.told(), detail = e.detail)
            }
        }
    }

    private suspend fun use(visit: Visit): Session {
        offered = Shown(value = io { visitor.use(visit) })
        return Session.Visiting(visit)
    }

    /** The person compared the code of [foundNetwork]: the same, and the network is used; else it is forgotten. */
    fun foundSame(same: Boolean) {
        val visit = foundNetwork ?: return
        if ((session as? Session.Out)?.busy != false) return
        foundNetwork = null
        if (!same) return
        session = Session.Out(busy = true)
        viewModelScope.launch {
            session = try {
                use(visit)
            } catch (e: KiwiException) {
                Session.Out(problem = e.told(), detail = e.detail)
            }
        }
    }

    /**
     * Read again what the network offers. What was read before stays while it cannot be reached.
     * A phone that joined the fleet reads it too, to see what the people see: with the fleet's
     * CA, and without its token.
     */
    fun readRegistry() {
        val now = session
        if (now !is Session.Visiting && now !is Session.In) return
        if (offered.loading) return
        offered = offered.copy(loading = true, problem = null, detail = null)
        viewModelScope.launch {
            // the network's CA first: during a rotation the registry names the bundle
            val places = when (now) {
                is Session.Visiting -> {
                    val fresh = runCatching { io { visitor.fresh(now.visit) } }.getOrNull()
                    // kept only for the network still used: one found or left meanwhile stays as it is
                    if (fresh != null && session == now) {
                        session = now.copy(visit = fresh)
                        runCatching { io { visitor.keep(fresh) } }
                        Uri.parse(fresh.url).host?.let { getApplication<KiwiApplication>().vpn.homeCa(it, fresh.caPem) }
                    }
                    listOf(fresh ?: now.visit)
                }
                is Session.In -> caFresh(now).let { me -> registryPlaces(me.url).map { Visit(it, me.caPem) } }
                else -> return@launch
            }
            val asked = if (now is Session.Visiting && (session as? Session.Visiting)?.visit?.url == now.visit.url) session else now
            val read = try {
                Shown(value = io { firstRegistry(places) })
            } catch (e: KiwiException) {
                // the registry names a CA this phone has not taken yet (a rotation begun since it last asked): asked now, read again
                if (e.problem == Problem.NotTrusted && now is Session.In && stillIn(now)) {
                    val before = (session as Session.In).membership.caPem
                    val me = caFresh(now, force = true)
                    if (me.caPem != before) {
                        val again = try {
                            Shown(value = io { firstRegistry(registryPlaces(me.url).map { Visit(it, me.caPem) }) })
                        } catch (e2: KiwiException) {
                            offered.copy(loading = false, problem = e2.told(), detail = e2.detail)
                        }
                        offered = if (stillIn(now)) again else offered.copy(loading = false)
                        return@launch
                    }
                }
                // a control node without a registry is an older one
                val problem = if (now is Session.In && e.problem == Problem.NotANetwork) Problem.OldControlNode else e.told()
                offered.copy(loading = false, problem = problem, detail = e.detail)
            }
            val same = when (now) {
                is Session.In -> stillIn(now)
                else -> session == asked
            }
            offered = if (same) read else offered.copy(loading = false)
        }
    }

    /** The registry from the first place that has it; what the first place said when none has. */
    private fun firstRegistry(places: List<Visit>): Registry {
        var first: KiwiException? = null
        for (place in places) {
            try {
                return visitor.registry(place)
            } catch (e: KiwiException) {
                if (first == null) first = e
            }
        }
        throw first ?: KiwiException(Problem.NotANetwork)
    }

    /** Stop using the network on this phone: back to the start. */
    fun leave() {
        if (session !is Session.Visiting) return
        viewModelScope.launch {
            runCatching { io { visitor.leave() } }
            session = Session.Out()
            offered = Shown()
        }
    }

    /** Lock: the token and the opened key are dropped. */
    // ---- the unlock kit (kiwi-server's docs/design/unlock-kit.md) ----
    private val kits by lazy { io.github.derlocke_ng.kiwi.unlock.KitStore(getApplication<Application>().filesDir) }
    private val bootPlaces by lazy { io.github.derlocke_ng.kiwi.unlock.BootPlaces(getApplication<Application>().filesDir) }
    private val unlockLog by lazy { io.github.derlocke_ng.kiwi.core.UnlockLog(File(getApplication<Application>().filesDir, "unlocks.json")) }
    private val unlockPrefs by lazy { getApplication<Application>().getSharedPreferences("unlock", android.content.Context.MODE_PRIVATE) }

    /**
     * While logged in: this phone's SSH key given to the control node once, and the kit fetched again where what is
     * in it changed or it was for another key (a rekey). An older control node has none: nothing happens.
     */
    fun lookAtKit() {
        val now = session as? Session.In ?: return
        viewModelScope.launch {
            // one after the other: asked at the login and by the screen at once, the kit was fetched twice
            lookingAtKit.withLock { kitLookedAt(now) }
        }
    }

    private val lookingAtKit = kotlinx.coroutines.sync.Mutex()

    private suspend fun kitLookedAt(now: Session.In) {
        // what this phone unlocked itself while the control node was away, for its audit log
        runCatching { io { unlockLog.send(now.api) } }
        runCatching {
            io {
                val state = io.github.derlocke_ng.kiwi.core.UnlockKit.state(now.api) ?: return@io
                // a key that cannot be read now stays the one the boot systems know; the kit is fetched all the same
                runCatching {
                    val ssh = kits.sshKey()
                    if (!state.key || unlockPrefs.getString("sent", null) != ssh.public) {
                        io.github.derlocke_ng.kiwi.core.UnlockKit.setKey(now.api, ssh.public)
                        unlockPrefs.edit().putString("sent", ssh.public).apply()
                    }
                }
                val kept = kits.read()?.first?.takeIf { it.sum == state.sum && it.forKey == now.key.public }
                val kit = kept ?: io.github.derlocke_ng.kiwi.core.UnlockKit.fetch(now.api, now.key).also {
                    // the old places first: a Kiwi that ends between the two never looks at addresses of the kit before
                    bootPlaces.drop()
                    kits.write(it, state.ready + state.waits)
                }
                // where the boot systems answer, without a password: for the look while Kiwi is locked
                if (kept == null || bootPlaces.read().isEmpty()) io.github.derlocke_ng.kiwi.core.UnlockKit.open(kit, now.key).let { bootPlaces.write(it.machines, it.allow) }
            }
        }
    }

    /** A watch token kept (or none from an older control node), so a machine waiting for unlock is told while Kiwi is locked. */
    var watching by mutableStateOf(false)
        private set

    private fun lookAtWatch(now: Session.In) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            watching = runCatching {
                io {
                    io.github.derlocke_ng.kiwi.unlock.Watcher.has(app, now.membership) ||
                        (io.github.derlocke_ng.kiwi.core.Watch.token(now.api)?.also { io.github.derlocke_ng.kiwi.unlock.Watcher.keep(app, now.membership, it) } != null)
                }
            }.getOrDefault(false)
        }
    }

    /** The away state where the login failed for want of an answer and a kit for [key] is kept; else null. Blocks. */
    private fun awayWith(now: Session.Locked, key: AgeKey, e: KiwiException): Session.Away? {
        if (e.problem !in setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress)) return null
        if (kits.read()?.first?.forKey != key.public) return null
        return Session.Away(now.membership, now.locks, key, e.told(), e.detail)
    }

    /** A machine of the kit as the phone sees it now: [shows] is one of [Shows]. */
    data class AwayMachine(val name: String, val shows: Shows, val ready: Boolean = true)

    var awayMachines: List<AwayMachine> by mutableStateOf(emptyList())
        private set

    /** The machine being opened now, and how the last one ended (its name, what happened). */
    var awayOpening: String? by mutableStateOf(null)
        private set
    var awayEnded: Pair<String, io.github.derlocke_ng.kiwi.core.Unlocked>? by mutableStateOf(null)
        private set
    private var awayLooking: kotlinx.coroutines.Job? = null
    private var awayBack: kotlinx.coroutines.Job? = null

    private fun awayForget() {
        spare = null
        spareLooked = 0L
        // a question that nobody has to answer any more
        if (takeOver?.running == false && takeOver?.problem == null) takeOver = null
        awayLooking?.cancel()
        awayBack?.cancel()
        awayMachines = emptyList()
        awayOpening = null
        awayEnded = null
        dialing?.cancel()
        dialedAt = 0L
        dials = null
        dialsProblem = null
        allowing = null
    }

    // ---- a machine that waits at an address no master knows (kiwi-server, docs/design/unlock-kit.md, "Allow once") ----

    /** What the master the VPN goes through says of the machines that dial from a new address, while the control node is silent. */
    var dials: io.github.derlocke_ng.kiwi.core.Dials? by mutableStateOf(null)
        private set

    /** Why it says nothing, where a person should know: another host key than the masters on record. */
    var dialsProblem: Problem? by mutableStateOf(null)
        private set
    private var dialing: kotlinx.coroutines.Job? = null
    private var dialedAt = 0L

    /** An address to allow, as it is asked: read first, then Allow once. */
    data class Allowing(val one: io.github.derlocke_ng.kiwi.core.NewAddress, val running: Boolean = false, val problem: Pair<Problem, String?>? = null)

    var allowing: Allowing? by mutableStateOf(null)
        private set

    /** The masters' login in the kit for [key]; null: none, or the VPN does not lead there now. Blocks. */
    private fun mastersLogin(key: AgeKey): io.github.derlocke_ng.kiwi.core.AllowOnce? {
        val kept = kits.read()?.first?.takeIf { it.forKey == key.public } ?: return null
        val allow = io.github.derlocke_ng.kiwi.core.UnlockKit.open(kept, key).allow ?: return null
        return boot.loginAt(allow, kits.kept() ?: return null)
    }

    /** Ask the master who dials from a new address: now and then while the control node is silent, one question at a time. */
    private fun askDials(key: AgeKey) {
        val at = android.os.SystemClock.elapsedRealtime()
        if (dialing?.isActive == true || dialedAt != 0L && at - dialedAt < DIALS_EVERY_MS) return
        dialedAt = at
        dialing = viewModelScope.launch {
            try {
                val said = io { mastersLogin(key)?.dials() }
                if (keyInHand() !== key) return@launch
                dials = said
                dialsProblem = null
            } catch (e: KiwiException) {
                // (no answer is what a silent master looks like: asked again, and what it said before is old by then)
                if (keyInHand() === key) {
                    dials = null
                    dialsProblem = e.problem.takeIf { it == Problem.MasterOtherKey }
                }
            }
            // a master that takes no question: not at every look
            dialedAt = android.os.SystemClock.elapsedRealtime()
        }
    }

    fun askAllow(one: io.github.derlocke_ng.kiwi.core.NewAddress) {
        allowing = Allowing(one)
    }

    fun allowLater() {
        if (allowing?.running != true) allowing = null
    }

    /** Allow the address that was asked about, once, at the master the VPN goes through. */
    fun allowOnce() {
        val asked = allowing?.takeIf { !it.running } ?: return
        val key = keyInHand() ?: return
        allowing = asked.copy(running = true, problem = null)
        viewModelScope.launch {
            val failed = try {
                io { (mastersLogin(key) ?: throw KiwiException(Problem.MasterSilent)).allow(asked.one.machine, asked.one.address) }
                null
            } catch (e: KiwiException) {
                e.told() to e.detail
            }
            if (allowing?.one != asked.one) return@launch
            allowing = if (failed == null) null else asked.copy(problem = failed)
            if (failed == null) notice = Notice(Notice.What.AllowedOnce, id = asked.one.machine)
            // what the masters say now: allowed, or why not
            dialing?.join()
            dialedAt = 0L
            askDials(key)
        }
    }

    /** Why [name]'s password must not go through the master now; null: it may. Asked for half a minute, as it dials anew. Blocks. */
    private fun whyNotThrough(login: io.github.derlocke_ng.kiwi.core.AllowOnce, name: String): String? {
        val until = System.currentTimeMillis() + TUNNEL_FOR_MS
        while (true) {
            val said = try {
                login.tunnel(name)
            } catch (e: KiwiException) {
                return e.detail.takeIf { e.problem == Problem.Refused }.orEmpty()
            }
            if (said.safe) return null
            if (!said.soon || System.currentTimeMillis() > until) return said.why
            Thread.sleep(TUNNEL_STEP_MS)
        }
    }

    private val boot by lazy { io.github.derlocke_ng.kiwi.unlock.BootLook(getApplication()) { getApplication<KiwiApplication>().vpn.sourceTo(it) } }

    /** When (epoch ms) a machine was opened: from this phone, or by the job it asked for. */
    private val openedAt = androidx.compose.runtime.mutableStateMapOf<String, Long>()

    private fun justOpened(name: String) = openedAt[name]?.let { System.currentTimeMillis() - it < OPENED_FOR_MS } == true

    /**
     * Who waits for a person now, and who was just opened and starts: the control node goes on naming a machine until it
     * reports again, a minute or so after its disk opened (the owner, 20 Dec 2026: "it still wants to get unlocked").
     */
    fun waitingNow(): List<String> = (awayMachines.filter { it.shows == Shows.Waits }.map { it.name } + waits.filterNot { it.pc }.map { it.name }).distinct().filterNot(::justOpened)

    /** The PCs and laptops that wait: the control node alone opens them, so none while it is silent. */
    fun pcsWaiting(): List<io.github.derlocke_ng.kiwi.core.Wait> = if (silentSince != null) emptyList() else waits.filter { it.pc }

    fun startingNow(): List<String> = (awayMachines.filter { it.shows == Shows.Opened }.map { it.name } +
        // kiwi-server 2.411 takes it off the waiting ones at once and counts it as restarting until it reports
        (waits.filterNot { it.pc }.map { it.name } + down.map { it.name }).filter(::justOpened)).distinct()

    /** Each machine of the kit as it shows itself from here: side by side, as one that is silent takes seconds. */
    private suspend fun lookAtBoots(key: AgeKey): List<AwayMachine> {
        // asked every few seconds: where they answer is kept beside the kit without a password (BootPlaces), so the kit stays shut.
        // Where that is not there, the kit opened in memory, its passwords dropped with it at the end of this
        val machines = io {
            kits.read()?.first?.takeIf { it.forKey == key.public }?.let { kit ->
                bootPlaces.read().ifEmpty { io.github.derlocke_ng.kiwi.core.UnlockKit.open(kit, key).machines }
            }.orEmpty()
        }
        val lan = boot.lan()
        // one just opened boots on: its boot system is gone, and knocking at it opens connections for nothing (20 Dec 2026)
        return coroutineScope {
            machines.map { m -> async { AwayMachine(m.name, if (justOpened(m.name)) Shows.Opened else io { boot.showsOf(m, lan) }, m.ready) } }.awaitAll()
        }
    }

    /** Whether each machine of the kit waits for its password here; [quiet]: what is shown stays until it is known. */
    fun awayLook(quiet: Boolean = false) {
        val now = session as? Session.Away ?: return
        if (awayOpening != null) return
        awayLooking?.cancel()
        awayLooking = viewModelScope.launch {
            if (!quiet || awayMachines.isEmpty()) awayMachines = io { kits.read()?.second.orEmpty() }.map { AwayMachine(it, Shows.Looking) }
            val seen = runCatching { lookAtBoots(now.key) }.getOrDefault(emptyList())
            // another look took its place (the VPN came on): what this one did not finish is no answer
            if (!isActive || session !is Session.Away || awayOpening != null) return@launch
            // one that was opened boots on: silent now, as it should be, for two minutes; after that what is seen is said
            val opened = awayMachines.filter { it.shows == Shows.Opened && justOpened(it.name) }.map { it.name }
            awayMachines = seen.ifEmpty { awayMachines.map { it.copy(shows = Shows.Silent) } }
                .map { if (it.name in opened && it.shows != Shows.Waits) it.copy(shows = Shows.Opened) else it }
        }
    }

    /**
     * While the control node is silent and Kiwi is looked at: the boot systems looked at again and again, and the
     * login tried as soon as the control node answers. No button for either (the owner, 19 Dec 2026).
     */
    private fun awayWatch() {
        awayBack?.cancel()
        // the machine a note was tapped for is on this very screen
        awayBack = viewModelScope.launch {
            if (machineAsked in io { kits.read()?.second.orEmpty() }) machineAsked = null
            launch {
                while (session is Session.Away) {
                    if (inFront) tryBack()
                    delay(BACK_EVERY_MS)
                }
            }
            var quiet = awayMachines.isNotEmpty()
            while (session is Session.Away) {
                if (inFront) {
                    awayLook(quiet)
                    keyInHand()?.let { askDials(it) }
                    awayLooking?.join()
                    quiet = true
                }
                delay(if (awayMachines.any { it.shows == Shows.Waits }) LOOK_WAITS_MS else LOOK_EVERY_MS)
            }
        }
    }

    private fun keyInHand(): AgeKey? = when (val now = session) {
        is Session.Away -> now.key
        is Session.In -> now.key
        else -> null
    }

    /**
     * Unlock disk from the line under the header bar, the screen staying as it is (the owner, 20 Dec 2026): from the
     * phone itself while the control node is silent, else by the control node's job, which that line then follows.
     */
    fun unlockHere(name: String) {
        val now = session as? Session.In ?: return
        if (silentSince != null) {
            awayUnlock(name)
            return
        }
        run("unlock", listOf(name)) { id ->
            running[id] = Job(id, "unlock", listOf(name), now.membership.name, "running")
            lookAfter(id, now.api)
        }
    }

    /** Send [name] its LUKS password from the kit, over the Wi-Fi or through a master: Unlock disk, from the phone itself. */
    fun awayUnlock(name: String) {
        // with Kiwi locked out of the control node, or still where its owner was when it went silent
        val key = keyInHand() ?: return
        if (awayOpening != null) return
        awayLooking?.cancel()
        awayOpening = name
        awayEnded = null
        viewModelScope.launch {
            var way = ""
            val ended = runCatching {
                io {
                    val kept = kits.read()?.first ?: return@io io.github.derlocke_ng.kiwi.core.Unlocked.KeyUnread
                    val opened = io.github.derlocke_ng.kiwi.core.UnlockKit.open(kept, key)
                    val machine = opened.machines.firstOrNull { it.name == name } ?: return@io io.github.derlocke_ng.kiwi.core.Unlocked.Silent
                    val password = opened.password(name) ?: return@io io.github.derlocke_ng.kiwi.core.Unlocked.Silent
                    // only the key the boot systems know: none is made here, where no control node could pass it on
                    val ssh = (1..3).firstNotNullOfOrNull { n ->
                        runCatching { kits.kept() }.onFailure { if (n < 3) Thread.sleep(300) }.takeIf { it.isSuccess }
                    } ?: return@io io.github.derlocke_ng.kiwi.core.Unlocked.KeyUnread
                    val known = ssh.getOrNull() ?: return@io io.github.derlocke_ng.kiwi.core.Unlocked.NotLetIn
                    io.github.derlocke_ng.kiwi.core.DiskUnlock.unlock(machine, boot.waysTo(machine, boot.lan()), known, password, whyNot = { through ->
                        // (its own LAN needs no word of a master)
                        opened.allow?.takeIf { machine.tunnels.any { it.address == through.address.hostAddress && it.port == through.port } }?.let { allow ->
                            whyNotThrough(boot.loginAt(allow, known) ?: return@let "", name)
                        }
                    }) { sent ->
                        way = machine.tunnels.firstOrNull { it.address == sent.address.hostAddress && it.port == sent.port }?.master ?: "lan"
                    }
                }
            }.getOrElse { io.github.derlocke_ng.kiwi.core.Unlocked.Refused(it.message.orEmpty().take(200)) }
            awayOpening = null
            // written down before anything else: the control node could not, and gets it once it is back
            when (ended) {
                io.github.derlocke_ng.kiwi.core.Unlocked.Opened -> "opened"
                is io.github.derlocke_ng.kiwi.core.Unlocked.Refused -> "refused".takeIf { way.isNotEmpty() }
                io.github.derlocke_ng.kiwi.core.Unlocked.OtherKey -> "other-key"
                else -> null
            }?.let { how ->
                runCatching { io { unlockLog.add(io.github.derlocke_ng.kiwi.core.UnlockDone(name, System.currentTimeMillis() / 1000, how, way)) } }
            }
            if (keyInHand() !== key) return@launch
            awayEnded = name to ended
            if (ended == io.github.derlocke_ng.kiwi.core.Unlocked.Opened) {
                // it boots on: the watch logs in as soon as the control node answers
                openedAt[name] = System.currentTimeMillis()
                awayMachines = awayMachines.map { if (it.name == name) it.copy(shows = Shows.Opened) else it }
                io.github.derlocke_ng.kiwi.unlock.Watcher.done(getApplication(), name)
            }
        }
    }

    /** The control page's address typed by hand on the lock screen, where Kiwi did not find it: null while none is asked for. */
    data class AddressAsked(val busy: Boolean = false, val wrong: Boolean = false)

    var addressAsked: AddressAsked? by mutableStateOf(null)
        private set

    fun askAddress(asking: Boolean) {
        if (addressAsked?.busy != true) addressAsked = if (asking && session is Session.Locked) AddressAsked() else null
    }

    /**
     * [text] taken as the control page's address where the control node in charge answers there with a certificate of this network's CA. No lock is asked
     * for: nothing is trusted here that was not before, and Kiwi stays locked.
     */
    fun takeAddress(text: String) {
        val now = session as? Session.Locked ?: return
        if (addressAsked == null || addressAsked?.busy == true) return
        val to = PageAddress.typed(text)
        addressAsked = AddressAsked(busy = to != null, wrong = to == null)
        if (to == null) return
        viewModelScope.launch {
            val me = now.membership
            val moved = io {
                me.copy(url = to, next = null).takeIf { PageAddress.answers(to, me, lookup) && (to == me.url || phone.pageMoved(me.url, it)) }?.also { addressMoved(me, it) }
            }
            if (moved == null) {
                addressAsked = AddressAsked(wrong = true)
                return@launch
            }
            addressAsked = null
            (session as? Session.Locked)?.let { session = it.copy(membership = moved, problem = null, detail = null) }
        }
    }

    /** The page has another name by now, and the phone is in there. */
    private suspend fun awayMoved(now: Session.Away, lost: Boolean): Boolean {
        val got = runCatching { io { movedLogin(now.membership, now.key, now.locks, lost) } }.getOrNull() ?: return false
        if (session !is Session.Away) return false
        session = got
        silentSince = null
        refresh()
        awayForget()
        return true
    }

    /** Log in again with the key in memory, once the control node answers at all. */
    private suspend fun tryBack() {
        val now = session as? Session.Away ?: return
        // still unlocking: that login goes on by itself
        if (now.busy) return
        if (now.membership.next != null) {
            if (awayMoved(now, lost = false)) return
        }
        val me = now.membership
        if (!io { ControlApi(me.now().url, me.caPem.ifBlank { null }, null, lookup, pin = me.pinBytes).answers() } && !lookAtSpare(me.now())) {
            awayMoved(now, lost = true)
            return
        }
        try {
            val api = io { loginHere(me, now.key) }
            if (session !is Session.Away) return
            // the one that was waited for: opened from here, or restarted as planned
            val back = awayMachines.firstOrNull { it.shows == Shows.Opened }?.name ?: goingDown?.name
            session = Session.In(me, api, now.key, now.locks)
            silentSince = null
            isBack(back)
            refresh()
            // last: it ends the watch this runs in
            awayForget()
        } catch (e: KiwiException) {
            val at = session as? Session.Away ?: return
            if (e.problem == Problem.NotTrusted && me.pin != null) {
                // the first machine answers again, with another certificate (it started anew): compared where Kiwi offers it, on the lock screen
                session = Session.Locked(me, at.locks, problem = e.told(), detail = e.detail)
                awayForget()
                return
            }
            session = at.copy(problem = e.told(), detail = e.detail)
        }
    }

    // ---- the spare control node (kiwi-server, docs/design/control-twice.md) ----

    /** The spare that could take over, while the control node is silent; null: none, or it has nothing to take over with. */
    var spare: io.github.derlocke_ng.kiwi.core.SpareSeen? by mutableStateOf(null)
        private set
    private var spareLooked = 0L

    /** A takeover asked for here: its question, how it goes ([step], [running]), or why it did not ([problem]). */
    data class TakeOver(
        val spare: io.github.derlocke_ng.kiwi.core.SpareSeen,
        val running: Boolean = false,
        val step: String = "",
        val problem: Pair<Problem, String?>? = null,
        /** The control node answers after all and is busy: it may go on without its newest changes. */
        val busy: Boolean = false,
    )

    var takeOver: TakeOver? by mutableStateOf(null)
        private set

    /** A look at the other name of the control node ([at]: where it was asked in vain): whether it is there now. */
    private suspend fun lookAtSpare(at: Membership): Boolean {
        if (System.currentTimeMillis() - spareLooked < SPARE_EVERY_MS) return false
        spareLooked = System.currentTimeMillis()
        val there = io { io.github.derlocke_ng.kiwi.core.Spare.look(at, lookup) }
        spare = (there as? io.github.derlocke_ng.kiwi.core.OtherName.Waits)?.spare?.takeIf { it.copyAt != null }
        if (there != io.github.derlocke_ng.kiwi.core.OtherName.Control) return false
        foundThere(at)
        return true
    }

    /** The control node is at the other name than [at]'s. */
    private fun foundThere(at: Membership) {
        val own = (session as? Session.In)?.membership?.url ?: (session as? Session.Away)?.membership?.url
        foundAt = io.github.derlocke_ng.kiwi.core.Spare.other(at.url)?.takeIf { it != own }
    }

    fun askTakeOver() {
        spare?.let { takeOver = TakeOver(it) }
    }

    /** The question closed; a takeover that runs goes on at the spare all the same. */
    fun takeOverLater() {
        takeOver = null
    }

    /** The spare becomes the control node, with the control page's [password]; [anyway]: without the newest changes of one that is busy. */
    fun takeOver(password: String, anyway: Boolean) {
        val asked = takeOver ?: return
        if (asked.running) return
        val mine = session
        val at = when (mine) {
            is Session.In -> mine.membership.copy(url = mine.api.base)
            is Session.Away -> mine.membership.now()
            else -> return
        }
        takeOver = TakeOver(asked.spare, running = true)
        viewModelScope.launch {
            // closed meanwhile: it goes on, and is not shown again
            fun show(next: TakeOver) { if (takeOver != null) takeOver = next }
            try {
                val going = io { io.github.derlocke_ng.kiwi.core.Spare.take(at, password, anyway, lookup) }
                var looks = 0
                while (true) {
                    delay(TAKE_EVERY_MS)
                    val how = io { going.how() }
                    if (how == null) {
                        // the spare no longer: the control node, as soon as its page is up
                        if (io { io.github.derlocke_ng.kiwi.core.Spare.look(at, lookup) } == io.github.derlocke_ng.kiwi.core.OtherName.Control) break
                        if (++looks > TAKE_LOOKS) throw KiwiException(Problem.NoAnswer)
                    } else if (how.error.isNotEmpty()) {
                        show(TakeOver(asked.spare, problem = Problem.Refused to how.error, busy = how.busy))
                        return@launch
                    } else {
                        show(TakeOver(asked.spare, running = true, step = how.step))
                    }
                }
                takeOver = null
                if (session is Session.Locked || session is Session.Out) return@launch
                foundThere(at)
                (session as? Session.In)?.let { it.api.at(foundAt ?: it.membership.url) }
                notice = Notice(Notice.What.TookOver, id = asked.spare.name)
            } catch (e: KiwiException) {
                show(TakeOver(asked.spare, problem = e.told() to e.detail))
            }
        }
    }

    // ---- the control node silent while Kiwi is open (the owner, 19 Dec 2026) ----

    /** What goes down as planned, as the control node said it last. */
    var down: List<io.github.derlocke_ng.kiwi.core.Down> by mutableStateOf(emptyList())
        private set

    /** The machines that wait for their unlock, as the control node's stream says them. */
    var waits: List<io.github.derlocke_ng.kiwi.core.Wait> by mutableStateOf(emptyList())
        private set

    /** Since when (epoch ms) the control node says nothing; null: it answers. */
    var silentSince: Long? by mutableStateOf(null)
        private set

    /** When (epoch ms) what the screens show was read. */
    var seenAt: Long by mutableStateOf(0L)
        private set
    private var silence: kotlinx.coroutines.Job? = null

    /**
     * The control node's own planned restart: it cannot say it again while it is gone. Kept when Kiwi locks meanwhile
     * (the phone went dark while its owner waited, 20 Dec 2026), until the control node answers without it.
     */
    private var goingDown: io.github.derlocke_ng.kiwi.core.Down? by mutableStateOf(null)

    /** The planned restarts to show now: one that takes far too long is no planned one any more. */
    fun downNow(): List<io.github.derlocke_ng.kiwi.core.Down> =
        (down + listOfNotNull(goingDown?.takeIf { g -> down.none { it.name == g.name } })).filter { it.goesOn(System.currentTimeMillis() / 1000) }

    /** [name] was waited for and runs again: a line and one vibration, as Kiwi is on the screen. */
    private fun isBack(name: String?) {
        if (name == null) return
        notice = Notice(Notice.What.Back, id = name)
        io.github.derlocke_ng.kiwi.unlock.Watcher.waitedFor(getApplication(), null)
    }

    /** Whether the control page itself runs on machine [name]: known from the network, whatever an announcement says of it. */
    private fun isControl(name: String): Boolean = seen.network?.machines.orEmpty().any { it.name == name && "control" in it.modules }

    private fun List<io.github.derlocke_ng.kiwi.core.Down>.withControl() = map { if (!it.control && isControl(it.name)) it.copy(control = true) else it }

    /** Kiwi itself asked for the control node's restart: known at once, whether or not its word still reaches the phone. */
    private fun askedDown(now: Session.In, action: String, hosts: List<String>) {
        if (action != "reboot" && action != "poweroff") return
        val control = hosts.firstOrNull(::isControl) ?: return
        goingDown = io.github.derlocke_ng.kiwi.core.Down(control, action, now.membership.name, System.currentTimeMillis() / 1000, control = true, unlock = false)
        silent(now, planned = true)
    }

    /** The list as it is now; a machine this phone restarted itself that left it is back, if it did not take too long. */
    private fun nowDown(now: Session.In, list: List<io.github.derlocke_ng.kiwi.core.Down>) {
        val time = System.currentTimeMillis() / 1000
        val back = down.firstOrNull { d -> !d.control && d.why != "poweroff" && d.by == now.membership.name && d.goesOn(time) && list.none { it.name == d.name } }
        down = list
        isBack(back?.name)
    }

    private fun heardDown(now: Session.In, said: List<io.github.derlocke_ng.kiwi.core.Down>) {
        if (!stillIn(now)) return
        val list = said.withControl()
        nowDown(now, list)
        list.firstOrNull { it.control }?.let { goingDown = it }
        // it goes in a moment, and its stream may end without a word (one look at it at a time, however often it is said)
        if (list.any { it.control }) silent(now, planned = true)
    }

    /**
     * Nothing came back from the control node: it is asked again every few seconds, the line under the header bar says
     * so, and as soon as a machine of the kit waits for its password that line has Unlock disk; no screen is left for it.
     * [planned]: it still answers, and goes in a moment.
     */
    private fun silent(now: Session.In, planned: Boolean = false) {
        if (silence?.isActive == true || !stillIn(now) || !inFront) return
        val from = System.currentTimeMillis()
        silence = viewModelScope.launch {
            var gone = false
            var looked = 0L
            while (stillIn(now) && inFront) {
                // silent once: given more time from then on, as a slow one is not silent
                if (io { now.api.answers(if (gone) SLOW_S else 5) }) {
                    if (gone || !planned || System.currentTimeMillis() - from > GOES_WITHIN_MS) break
                } else {
                    gone = true
                    if (silentSince == null) silentSince = from
                    // the page got the new name by now that it said before, and the one before is gone
                    val me = (session as? Session.In)?.membership ?: break
                    if (me.pin == null) {
                        val to = io { elsewhere(me) }
                        if (to != null && stillIn(now)) {
                            goTo(now, to)
                            continue
                        }
                    }
                    // its spare took over meanwhile: Kiwi goes on there
                    if (System.currentTimeMillis() - from > SPARE_AFTER_MS && lookAtSpare(now.membership.copy(url = now.api.base))) {
                        foundAt?.let { now.api.at(it) } ?: now.api.at(now.membership.url)
                        continue
                    }
                    askDials(now.key)
                    // one waits already: looked at less, as each look opens a connection to its boot system
                    val every = if (awayMachines.any { it.shows == Shows.Waits }) LOOK_WAITS_MS else 0L
                    if (awayOpening == null && System.currentTimeMillis() - looked >= every) {
                        val boots = runCatching { lookAtBoots(now.key) }.getOrDefault(emptyList())
                        looked = System.currentTimeMillis()
                        if (stillIn(now) && awayOpening == null) awayMachines = boots
                    }
                }
                delay(SILENT_EVERY_MS)
            }
            if (!stillIn(now) || !inFront) return@launch
            silentSince = null
            if (gone) isBack(awayMachines.firstOrNull { it.shows == Shows.Opened }?.name ?: goingDown?.name)
            awayForget()
            stopWatching()
            // the screens that failed meanwhile, and the rest; the stream begins again after it
            placeShown.filterValues { it.problem != null }.keys.toList().forEach { readPlace(it, quiet = true) }
            refresh(quiet = true)
        }
    }

    fun lock(why: Session.Why? = null) {
        (session as? Session.Away)?.let { away ->
            triedByItself = true
            unlocking++
            forgetWhatWasRead()
            session = Session.Locked(away.membership, away.locks, why = why)
            awayForget()
            return
        }
        // it is being opened, and the phone's screen went off or Kiwi was left meanwhile: that opens nothing any more
        (session as? Session.Locked)?.takeIf { it.busy }?.let { opening ->
            triedByItself = true
            unlocking++
            session = opening.copy(busy = false, ask = null, cipher = null, why = why)
            return
        }
        val now = session as? Session.In ?: return
        triedByItself = true
        // the login ends here: no new token from the key, which goes with it
        now.api.renew = null
        now.api.token = null
        session = Session.Locked(now.membership, now.locks, why = why)
        forgetWhatWasRead()
    }

    /**
     * The network this phone just left, or lost its key for: its address and its CA, trusted since it joined. There its person may
     * log in again without any code. In the screen's saved state only: whoever leaves for good leaves nothing on the disk.
     */
    var known: io.github.derlocke_ng.kiwi.core.Fleet? by mutableStateOf(
        restore.get<ArrayList<String>>("known")?.takeIf { it.size == 3 }?.let { io.github.derlocke_ng.kiwi.core.Fleet(it[0], it[1], it[2]) },
    )
        private set

    private fun knows(me: Membership?) {
        // (a first machine by its own certificate has no CA to go by yet)
        known = me?.takeIf { it.pin == null }?.let { io.github.derlocke_ng.kiwi.core.Fleet(it.url, it.caPem, it.store) }
        restore["known"] = known?.let { arrayListOf(it.url, it.caPem, it.store) }
    }

    /** Joining by the person's login ([LoginJoin]), whichever step it is at; null where it is not begun. */
    var loginJoin: io.github.derlocke_ng.kiwi.ui.LoginJoinState? by mutableStateOf(null)
        private set
    private var loginWaiting: Phone.LoginWaiting? = null

    /** The request that is out, by the network's address: its ID ends it, and nothing else can be done with it from here. */
    private val loginAsked by lazy { getApplication<Application>().getSharedPreferences("login-asked", android.content.Context.MODE_PRIVATE) }
    private var loginWatch: kotlinx.coroutines.Job? = null

    private fun loginStart(problem: KiwiException? = null) = known?.let {
        val host = android.net.Uri.parse(it.url).host.orEmpty()
        io.github.derlocke_ng.kiwi.ui.LoginJoinState(host.substringAfter('.', host), problem = problem?.told(), detail = problem?.detail)
    }

    /** Shown where the network is known; the invite and its QR code stay a tap away. */
    fun loginOffer() {
        if (loginJoin == null) loginJoin = loginStart()
    }

    /** From a network this phone only uses: its CA is known, and the registry names the control page. */
    fun loginFromVisit() {
        val visit = (session as? Session.Visiting)?.visit ?: return
        val page = offered.value?.controlPage?.takeIf { it.isNotEmpty() } ?: return
        known = io.github.derlocke_ng.kiwi.core.Fleet(page, visit.caPem, "")
        loginJoin = loginStart()
    }

    /** By the invite, as before: chosen, or the control node knows no other way. */
    fun loginLeave() {
        loginCancel()
        loginJoin = null
        knows(null)
    }

    fun loginAsk(name: String, password: String?) {
        val network = known ?: return
        val now = loginJoin?.takeIf { !it.busy } ?: return
        loginJoin = now.copy(busy = true, problem = null, detail = null)
        loginWatch = viewModelScope.launch {
            val waiting = try {
                io {
                    // Kiwi ended in the middle of one before (closed, or its web view failed): that one goes first
                    loginAsked.getString(network.url, null)?.let { io.github.derlocke_ng.kiwi.core.LoginJoin.giveUp(network, it, lookup) }
                    phone.askLogin(network, name, password).also { loginAsked.edit().putString(network.url, it.asked.id).apply() }
                }
            } catch (e: KiwiException) {
                if (e.problem == Problem.OldControlNode && session is Session.Visiting) {
                    loginJoin = loginStart()?.copy(said = getApplication<Application>().getString(R.string.login_needs_invite))
                } else if (e.problem == Problem.OldControlNode) {
                    // it takes an invite only: on with that, and nothing went wrong
                    loginJoin = null
                    knows(null)
                } else {
                    loginJoin = loginStart(e)
                }
                return@launch
            }
            loginWaiting = waiting
            loginJoin = loginStart()?.copy(step = io.github.derlocke_ng.kiwi.ui.LoginStep.Page, page = waiting.asked.page, fingerprint = waiting.asked.fingerprint)
            loginLook(waiting)
        }
    }

    /** Asked every few seconds where it stands, until it is in or over. */
    private suspend fun loginLook(waiting: Phone.LoginWaiting) {
        while (loginWaiting === waiting) {
            val stands = try {
                io { io.github.derlocke_ng.kiwi.core.LoginJoin.look(waiting.asked, lookup) }
            } catch (e: KiwiException) {
                // silent for a moment (the login goes on in the page): asked again
                if (e.problem !in SILENT) {
                    loginEnded(waiting) { loginStart(e) }
                    return
                }
                null
            }
            if (loginWaiting !== waiting) return
            if (stands?.state == io.github.derlocke_ng.kiwi.core.LoginJoin.State.In) {
                loginIn(waiting, stands)
                return
            }
            if (stands != null) loginShow(waiting, stands)
            if (loginWaiting !== waiting) return
            delay(LOGIN_ASK_EVERY_MS)
        }
    }

    private suspend fun loginShow(waiting: Phone.LoginWaiting, stands: io.github.derlocke_ng.kiwi.core.LoginJoin.Stands) {
        val now = loginJoin ?: return
        val to = when (stands.state) {
            io.github.derlocke_ng.kiwi.core.LoginJoin.State.Login -> io.github.derlocke_ng.kiwi.ui.LoginStep.Page
            io.github.derlocke_ng.kiwi.core.LoginJoin.State.Elsewhere -> io.github.derlocke_ng.kiwi.ui.LoginStep.Elsewhere
            io.github.derlocke_ng.kiwi.core.LoginJoin.State.Yes -> io.github.derlocke_ng.kiwi.ui.LoginStep.Waits
            io.github.derlocke_ng.kiwi.core.LoginJoin.State.Closed -> io.github.derlocke_ng.kiwi.ui.LoginStep.Closed
            else -> {
                loginEnded(waiting) {
                    now.copy(
                        step = io.github.derlocke_ng.kiwi.ui.LoginStep.Refused, busy = false,
                        refused = when {
                            stands.state == io.github.derlocke_ng.kiwi.core.LoginJoin.State.Over -> io.github.derlocke_ng.kiwi.ui.LoginRefused.Over
                            stands.reason == io.github.derlocke_ng.kiwi.core.LoginJoin.Reason.NoRole -> io.github.derlocke_ng.kiwi.ui.LoginRefused.NoRole
                            stands.reason == io.github.derlocke_ng.kiwi.core.LoginJoin.Reason.Blocked -> io.github.derlocke_ng.kiwi.ui.LoginRefused.Blocked
                            else -> io.github.derlocke_ng.kiwi.ui.LoginRefused.NotAllowed
                        },
                    )
                }
                return
            }
        }
        // (the recovery key is being typed: not taken from under the fingers)
        val step = if (now.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Recovery) now.step else to
        if (now.step == io.github.derlocke_ng.kiwi.ui.LoginStep.Page && step != now.step) io.github.derlocke_ng.kiwi.ui.forgetPages(getApplication())
        loginUnder = to
        loginJoin = now.copy(step = step, by = stands.by, admin = stands.admin, recovery = stands.recovery || stands.state == io.github.derlocke_ng.kiwi.core.LoginJoin.State.Closed, newFactor = stands.newFactor)
    }

    /** What stands under the recovery key's screen. */
    private var loginUnder = io.github.derlocke_ng.kiwi.ui.LoginStep.Page

    private fun loginEnded(waiting: Phone.LoginWaiting, shown: () -> io.github.derlocke_ng.kiwi.ui.LoginJoinState?) {
        if (loginWaiting !== waiting) return
        loginWaiting = null
        loginAsked.edit().clear().apply()
        io.github.derlocke_ng.kiwi.ui.forgetPages(getApplication())
        loginJoin = shown()
    }

    /** This person's phone of the asked name, still in beside the new one: whether it goes is asked once ([oldPhoneAnswered]). */
    var oldPhone: io.github.derlocke_ng.kiwi.core.LoginJoin.Yours? by mutableStateOf(null)
        private set

    /** It was removed, and what of it is still somewhere, in the control node's words: stands until it is closed. */
    var oldPhoneLeft: Pair<String, String>? by mutableStateOf(null)
        private set

    fun oldPhoneLeftClosed() {
        oldPhoneLeft = null
    }

    fun oldPhoneAnswered(remove: Boolean) {
        val old = oldPhone ?: return
        oldPhone = null
        val now = session as? Session.In ?: return
        if (!remove) return
        // its end is said right here: asked on whichever screen the login ended, not on Controllers
        viewModelScope.launch {
            val app = getApplication<Application>()
            val said = try {
                val gone = io { Controllers.remove(now.api, old.name) }
                gone.warning?.let {
                    if (stillIn(now)) oldPhoneLeft = old.name to it
                    return@launch
                }
                Notice(Notice.What.Removed, id = old.name)
            } catch (e: KiwiException) {
                if (loggedOut(now, e)) return@launch
                // the answer is lost, not what was done: looked at, and never sent again
                val lost = e.problem == Problem.NoAnswer
                if (lost && runCatching { io { Controllers.read(now.api) }.rows.none { it.name == old.name } }.getOrDefault(false)) Notice(Notice.What.Removed, id = old.name)
                else if (lost) Notice(Notice.What.Said, id = app.getString(R.string.old_phone_unknown, old.name))
                else Notice(Notice.What.Said, id = e.words ?: app.getString(if (e.problem.ofRole) R.string.old_phone_admin else R.string.old_phone_stays, old.name))
            }
            if (stillIn(now)) notice = said
        }
    }

    private suspend fun loginIn(waiting: Phone.LoginWaiting, stands: io.github.derlocke_ng.kiwi.core.LoginJoin.Stands) {
        val (me, locks) = try {
            io { phone.keepLogin(waiting, stands.name) to phone.locks() }
        } catch (e: KiwiException) {
            loginEnded(waiting) { loginStart(e) }
            return
        }
        loginEnded(waiting) { null }
        knows(null)
        // it manages the network it used until now: the service directory is under More
        if (session is Session.Visiting) {
            runCatching { io { visitor.leave() } }
            offered = Shown()
        }
        triedByItself = true
        session = try {
            Session.In(me, io { loginHere(me, waiting.key) }, waiting.key, locks)
        } catch (e: KiwiException) {
            Session.Locked(me, locks, problem = e.told(), detail = e.detail)
        }
        if (session is Session.In) {
            notice = Notice(Notice.What.Said, id = getApplication<Application>().getString(R.string.login_in))
            oldPhone = stands.yours?.takeIf { it.name != me.name }
            refresh()
        }
    }

    /** Log in on another device: from now on this phone stands there for whoever is logged in. */
    fun loginElsewhere() {
        val waiting = loginWaiting ?: return
        viewModelScope.launch {
            try {
                io { io.github.derlocke_ng.kiwi.core.LoginJoin.elsewhere(waiting.asked, lookup) }
            } catch (e: KiwiException) {
                notice = Notice(Notice.What.Said, id = e.words ?: getApplication<Application>().getString(R.string.login_not_sent))
            }
        }
    }

    fun loginRecovery(open: Boolean) {
        loginJoin = loginJoin?.copy(step = if (open) io.github.derlocke_ng.kiwi.ui.LoginStep.Recovery else loginUnder, said = null)
    }

    fun loginRecoveryKey(key: String) {
        val waiting = loginWaiting ?: return
        loginJoin = loginJoin?.copy(busy = true, said = null)
        viewModelScope.launch {
            val said = try {
                io { io.github.derlocke_ng.kiwi.core.LoginJoin.recovery(waiting.asked, key, lookup) }
                null
            } catch (e: KiwiException) {
                e.words ?: getApplication<Application>().getString(R.string.login_not_sent)
            }
            loginJoin = loginJoin?.copy(busy = false, said = said, step = if (said == null) loginUnder else io.github.derlocke_ng.kiwi.ui.LoginStep.Recovery)
        }
    }

    fun loginCancel() {
        val waiting = loginWaiting
        loginWatch?.cancel()
        if (loginJoin != null) {
            io.github.derlocke_ng.kiwi.ui.forgetPages(getApplication())
            loginJoin = loginStart()?.copy(busy = waiting != null)
        }
        if (waiting == null) return
        loginWatch = viewModelScope.launch {
            val inAlready = io { io.github.derlocke_ng.kiwi.core.LoginJoin.cancel(waiting.asked, waiting.key, lookup) }
            if (loginWaiting !== waiting) return@launch
            if (inAlready) {
                // let in a moment before: it is in, and says so. Leaving is under More, as for any phone that is in
                loginIn(waiting, io.github.derlocke_ng.kiwi.core.LoginJoin.Stands(io.github.derlocke_ng.kiwi.core.LoginJoin.State.In))
                if (session is Session.In) notice = Notice(Notice.What.Said, id = getApplication<Application>().getString(R.string.login_in_already))
            } else {
                loginWaiting = null
                loginAsked.edit().clear().apply()
                loginJoin = loginJoin?.copy(busy = false)
            }
        }
    }

    /** Leave the fleet on this phone: back to the join screen. */
    fun forget() {
        recoveryOpenIs(false)
        knows((session as? Session.Locked)?.membership ?: (session as? Session.In)?.membership ?: (session as? Session.Away)?.membership)
        viewModelScope.launch {
            runCatching { io { phone.forget() } }
            runCatching { io { kits.forget(); bootPlaces.forget(); unlockLog.forget(); unlockPrefs.edit().clear().apply(); lanPrefs.edit().clear().apply() } }
            runCatching { io { io.github.derlocke_ng.kiwi.unlock.Watcher.forget(getApplication()) } }
            // what else it left on the phone: files fetched, what its control node could do, the last crash, its pages' logins
            belongsTo("")
            runCatching { io { fetched.edit().clear().apply(); placesKept.edit().clear().apply(); crashFile.delete() } }
            crash = null
            clearAppLog()
            io.github.derlocke_ng.kiwi.ui.forgetPages(getApplication())
            watching = false
            goingDown = null
            lookup.beside.addresses = emptyMap()
            awayForget()
            session = Session.Out()
            forgetWhatWasRead()
            clearSearches()
        }
    }
}

/** Rekey to hybrid as shown: "" what happens, "key" the new recovery key, "unknown", "done". */
data class RekeyShown(
    val step: String = "",
    val recovery: String? = null,
    val busy: Boolean = false,
    val said: String? = null,
    val dropped: List<String> = emptyList(),
    val locksGone: Boolean = false,
    val problem: Problem? = null,
) {
    /** Never the recovery key, wherever this is written out. */
    override fun toString(): String = "RekeyShown($step, busy=$busy)"
}

/** Controllers' forms as shown: the SSH CA, a certificate just signed, the password changed, what was refused. */
data class KeysShown(
    val sshCa: SshCa? = null,
    val certificate: SshCertificate? = null,
    val changed: Boolean = false,
    val busy: Boolean = false,
    val passwordSaid: String? = null,
    val caSaid: String? = null,
)
