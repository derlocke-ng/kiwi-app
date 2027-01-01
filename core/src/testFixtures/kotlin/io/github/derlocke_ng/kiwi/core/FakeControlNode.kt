package io.github.derlocke_ng.kiwi.core

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import kage.Age
import kage.crypto.mlkem.MlKem768X25519Recipient
import kage.crypto.x25519.X25519Recipient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** A CA made for one test run. */
class TestCa(name: String = "kiwi test CA") {
    private val keys: KeyPair = newKeys()
    private val subject = X500Name("CN=$name")
    val cert: X509Certificate = sign(subject, keys.public, ca = true, host = null)
    val pem: String = "-----BEGIN CERTIFICATE-----\n" +
        Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(cert.encoded) +
        "\n-----END CERTIFICATE-----\n"

    /** A TLS context for a server called [host]. */
    fun serverContext(host: String, expired: Boolean = false, forServers: Boolean = true, above: List<X509Certificate> = listOf(cert)): SSLContext {
        val leafKeys = newKeys()
        val leaf = sign(X500Name("CN=$host"), leafKeys.public, ca = false, host = host, expired = expired, forServers = forServers)
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        store.setKeyEntry("leaf", leafKeys.private, CharArray(0), (listOf(leaf) + above).toTypedArray())
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
        return SSLContext.getInstance("TLS").apply { init(km.keyManagers, null, null) }
    }

    /** A server's certificate for [host], as a page of the network shows it. */
    fun leaf(host: String, expired: Boolean = false): X509Certificate =
        sign(X500Name("CN=$host"), newKeys().public, ca = false, host = host, expired = expired)

    /**
     * A cross certificate: this CA vouches for [next]'s key under [next]'s name, as kiwi-server's rotation makes it;
     * [only] for the names of that domain (kiwi-server writes ".papaya.home", with the dot).
     */
    fun vouchFor(next: TestCa, only: String? = null): X509Certificate = sign(next.subject, next.cert.publicKey, ca = true, host = null, only = only)

    private fun sign(
        who: X500Name,
        whose: java.security.PublicKey,
        ca: Boolean,
        host: String?,
        expired: Boolean = false,
        forServers: Boolean = true,
        only: String? = null,
    ): X509Certificate {
        val now = System.currentTimeMillis()
        val from = Date(now - if (expired) 3_600_000 else 60_000)
        val until = Date(now + if (expired) -60_000 else 3_600_000)
        val builder = JcaX509v3CertificateBuilder(subject, BigInteger.valueOf(now + if (ca) 0 else 1), from, until, who, whose)
        if (!ca) {
            val use = if (forServers) KeyPurposeId.id_kp_serverAuth else KeyPurposeId.id_kp_emailProtection
            builder.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(use))
        }
        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(ca))
        if (only != null) {
            val tree = org.bouncycastle.asn1.x509.GeneralSubtree(GeneralName(GeneralName.dNSName, only))
            builder.addExtension(Extension.nameConstraints, true, org.bouncycastle.asn1.x509.NameConstraints(arrayOf(tree), null))
        }
        if (host != null) {
            builder.addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, host)))
        }
        val signer = JcaContentSignerBuilder("SHA256withECDSA").build(keys.private)
        return JcaX509CertificateConverter().getCertificate(builder.build(signer))
    }

    private fun newKeys(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
}

/**
 * The control node's side of joining and logging in, as `lib/kiwiserver/control.py` and `web.py`
 * in kiwi-server do it: one invite, used once; a challenge encrypted to the controller's key.
 */
class FakeControlNode(
    val ca: TestCa = TestCa(),
    tlsFrom: TestCa = ca,
    /** What `GET /api/ca` shows: the CA, or a rotation's bundle (null: none yet). */
    var shownCa: String? = ca.pem,
    val old: Boolean = false,
    tls: SSLContext = tlsFrom.serverContext("localhost"),
    at: InetSocketAddress = InetSocketAddress("127.0.0.1", 0),
) : AutoCloseable {
    /** What `GET /api/machines` and `GET /api/status` answer: `list --porcelain` and the last `status --porcelain`. */
    var machines = "{}"
    var status = "{}"
    var activity = "{}"
    var logins = "{}"

    /** The devices on the VPN, by name, and the config a new one gets (`/api/devices`). */
    val devices = mutableMapOf<String, String>()
    var deviceConfig = ""

    /** The config of a device whose everything goes through the VPN; and whether `/api/devices/<name>` is there yet. */
    var deviceConfigFull = ""

    /** What `GET /api/devices/<name>` says of masters whose WireGuard key is being rotated (`vpn_next`), as JSON. */
    var vpnNext = "[]"

    /** What it says beside the config where a device has one address with every master (`vpn_subnet`, `masters`), as JSON. */
    var vpnOne = "{}"
    var deviceRows = "[]"
    var devicesByName = true
    var groups = """["family", "guests"]"""

    /** The unlocks phones said they made (`POST /api/unlock/done`); null: an older control node, which has no such thing. */
    var unlocksDone: MutableList<String>? = mutableListOf()

    /** What `GET /backups/network.tar` answers: its content type and the bytes. */
    var networkBackup: Pair<String, ByteArray> = "application/x-tar" to ByteArray(0)

    /** The jobs started, by name: what was asked, how it is, and its log so far (`/api/jobs`). */
    class FakeJob(val action: String, val hosts: List<String>, var state: String = "running", val log: StringBuilder = StringBuilder(), val at: String = "", val module: String = "", val only: Boolean = false, /** As it was sent; null: not at all. */ val again: String? = null, var summary: String? = null, var restartsControl: Boolean = false, var retry: String? = null, var waits: String? = null, var said: String? = null, var goesOn: Boolean = false, val hostKeys: List<String> = emptyList(), val error: String? = null)

    val jobs = linkedMapOf<String, FakeJob>()

    /** The SSH host keys a running machine shows (kiwi-server's `host-key-new`): adopting it without one of them, or with another, ends with that question. */
    var shownKeys = emptyList<String>()

    /** Why a machine added was not taken over; null: its job is not known here. */
    var adoptSays: String? = null

    /** What stands before that question: another key was known at the address. */
    var keyWhy = ""

    /** How many looks a sign-in at the hoster still waits for its person. */
    var hosterWaits = 0

    /** The mark of the install question as it stands now; an install again with any other is refused. "" for an older one, which asks for none. */
    var installNow = ""

    /** What a master's key switch (`at` "switch") is refused with, by `/api/jobs` and the page's form alike; "" for not at all. */
    var switchRefused = ""

    /** What `GET /api/accounts` answers, and what `POST /api/accounts` was asked: its op, name, hint, note. */
    var accounts = """{"available": false, "people": [], "invites": [], "waiting": [], "jabber": null, "error": null}"""
    val accountOps = mutableListOf<List<String>>()
    var whereAnswer = """{"name": "NAME", "rows": [], "backups": {}, "failing": [], "anything": false, "error": null}"""

    /** What `GET /api/settings` answers, and the bodies `POST /api/settings` was sent. */
    var settings = """{"host": null, "groups": []}"""
    val settingsPosted = mutableListOf<JsonObject>()

    /** `saved` as an older control node says it: how many, not which. */
    var savedAsNumber = false

    /** What `GET /api/access` answers, and the bodies `POST /api/access` was sent. */
    var access = """{"master": "gate", "who": [], "machines": []}"""
    val accessPosted = mutableListOf<JsonObject>()

    /** What `GET /api/modules` answers (with `?check=1`: [sourcesChecked]), and what `POST /api/modules` was asked. */
    var sources = """{"sources": [], "news": {}}"""
    var sourcesChecked = """{"sources": [], "news": {}}"""
    val sourceOps = mutableListOf<List<String>>()

    /** What `/api/v1/events` sends, as it is, before the stream ends; and the emergencies taken (`/api/v1/ack`). */
    var events = ""

    /** What `GET /api/federation` answers, and the bodies `POST /api/federation` was sent. */
    var federation = "{}"
    var unlock = """{"machines": []}"""

    /** What `GET /api/machine-table` answers, and the filter texts it was asked with. */
    /** What `GET /api/home` and `GET /api/services` answer; null: a control node from before them (404). */
    var homePage: String? = null

    /** Whether `POST /api/check` is there (kiwi-server 2.341.0), and how often it was asked. */
    var checks = false
    var checked = 0

    /** What `GET /devices` answers as JSON (a place, kiwi-server 632); null: only the page's HTML. The forms sent to the page. */
    var placeDevices: String? = null
    val formsSent = mutableListOf<String>()

    companion object {
        /** The id of its secret store (`GET /api/ca`), which the opening key it hands out names too. */
        const val STORE = "0123456789abcdef"
    }

    /** Whether the secret store is closed (`locked` in `GET /healthz`); null: a /healthz without it. */
    var storeLocked: Boolean? = false

    /** The network password is for emergencies only (kiwi-server 657): whom a login with it names, empty while nobody. */
    var emergencyOnly = false
    var emergencyBy = ""

    /** Whether `POST /api/store/open` is there (kiwi-server 626), and the network password it takes. */
    var storeOpens = false
    var pagePassword = "page-pw"

    /** What `POST /recover` takes, and how `POST /api/store/recovery` answers; what was asked there. */
    val recoveryKey = "AGE-SECRET-KEY-1TESTKEY"

    /** A control node that has the page's form for it only; and why it takes no key at this moment, the right one neither. */
    var recoverByForm = false

    /** The public key of the phone that may open the store with its own key, what it is handed, and what came back. */
    var tapFor: String? = null

    /** Set: this one does not open the store, and this is the answer (403). */
    var tapRefused: String? = null
    var tapText: (gen: String) -> String = { "kiwi-store-open\n$STORE\n$it\n${"a".repeat(64)}\n" }
    val tapSent = mutableListOf<String>()

    /** The bodies of the sign-ins at a hosting provider. */
    val hosterAsked = mutableListOf<String>()
    var recoverRefused: String? = null
    var recoveryAnswer = 200 to """{"changed": true}"""
    var recoveryAsked = ""

    /** Each machine's muted warnings (`POST /api/hosts/{name}/quiet`). */
    val quiet = mutableMapOf<String, MutableList<String>>()
    var servicesPage: String? = null

    var machineTable = """{"all": 0, "shown": 0, "filtered": false, "q": "", "counts": [], "sites": [], "groups": []}"""
    val tableAsked = mutableListOf<String>()

    /** What `GET /api/hosts/papaya/snapshots` answers. */
    var snapshots = """{"host": "papaya", "parts": {}, "missed": []}"""

    /** What `GET /api/clients` answers, and the orders and join codes asked for. */
    var clients = """{"clients": []}"""
    val orders = mutableListOf<String>()
    var ordersAnswer = """{"orders": []}"""
    val federationPosted = mutableListOf<JsonObject>()
    val acked = mutableListOf<String>()

    /** Who published the restored network (`POST /api/restored/publish`): [machines] then says `"restored": null`. */
    val published = mutableListOf<String>()

    /** The controllers left out as it was published. */
    val leftOut = mutableListOf<String>()

    /** What `GET /api/registry` answers, to anyone; and where `/.well-known/kiwi` leads, as a machine's proxy does. */
    var registry = "{}"
    var lead: String? = null
    val controllers = mutableMapOf<String, String>()

    /** Whether the store's keys are combined (`pq` in `GET /api/ca`): a key of the other kind is refused. */
    var combined = false

    /** Add a machine's form, what was added, and one machine's install media (`/api/machines/...`). */
    var addForm = "{}"
    val addedMachines = mutableListOf<String>()
    val addedBodies = mutableListOf<JsonObject>()
    var media = ByteArray(0)

    /** Set, the media stop half way until it is opened: a download under way. */
    var mediaHeld: java.util.concurrent.CountDownLatch? = null

    /** A board's image behind the download act (`board-image:papaya`), and where a fetch of it breaks off once. */
    var board = ByteArray(0)
    var boardBreaksAt = -1

    /** A desktop's install settings, and what was put (`/api/desktops/{name}/install`). */
    var desktopInstall = "{}"
    val desktopPuts = mutableListOf<JsonObject>()

    /** Link files taken (`/api/federation/accept`). */
    val linkedCards = mutableListOf<String>()

    /** Home's "Still to set up" as `/api/steps` gives it. */
    var steps = """{"steps": []}"""

    /** What Add was asked for, and the invites that are out (`/api/add`, `/api/invites`). */
    val added = mutableListOf<JsonObject>()
    val invitesOut = mutableListOf<String>()

    /** A first machine waiting for its first run (`/api/setup`): its questions, and what was posted. */
    var setupOpen = true
    var setupForm = "{}"
    val setupPosted = mutableListOf<JsonObject>()

    /** What `GET /api/controllers` says of the keys being replaced (`rotation`), as JSON; null: an older node. */
    var rotation: String? = null

    /** What `GET /api/hosts/{name}/firmware` offers, by machine: the `firmware` object as JSON. */
    val firmware = mutableMapOf<String, String>()

    /** What `GET /api/machines/{name}/netboot` says, by machine, as JSON (none: nothing under way, it can); the bodies posted. */
    val netboot = mutableMapOf<String, String>()
    val netbootPosted = mutableListOf<String>()

    /** The network password; rekeys asked, by id (their state and who joins again); what the last one sent. */
    var controlPassword = "the control password"
    val rekeys = mutableMapOf<String, Pair<String, List<String>>>()
    var rekeyAsked: JsonObject? = null

    /** A join is made but its answer lost on the way (a gateway's 502). */
    var joinAnswerLost = false

    /** What the asking phone's role is refused for (kiwi-server's roles): "admin" or "operator" needed; null: nothing is. */
    @Volatile
    var needs: String? = null

    /** `GET /api/me`, as JSON; null: a control node without roles. */
    @Volatile
    var me: String? = null

    /** The port each request came from: one per connection. */
    val ports: MutableList<Int> = java.util.Collections.synchronizedList(mutableListOf())

    /** Joins wait for a yes from a device that is in (kiwi-server 953): name to key. */
    @Volatile
    var holdJoins = false

    /** So many joins get no answer, as behind a job that holds the store, while all else is answered. With [joinTakenLate] they are let in later. */
    @Volatile
    var joinsUnanswered = 0
    var joinTakenLate = false
    private var joinInLine: Pair<String, String>? = null
    /** Phones may join by their person's login (kiwi-server 665); the request that waits, and what hello says of it. */
    var loginJoins = false

    /** One request at a time (the control node: three of an address). */
    var loginJoinOne = false

    /** The bar of `GET /api/applying`, as JSON, "null" for none; null: an older control node. With none and no job asked about it says its sentence, always. */
    @Volatile
    var applyingBar: String? = null
    var loginJoinId = ""
    var loginJoinStands = """{"state": "login", "until": 1798506327}"""

    /** The login was enough, or somebody said yes. */
    fun loginJoinIn() { held.forEach { (n, k) -> controllers[n] = k }; held.clear() }

    /** As above, and the asked name is taken by the same person's phone from before: it is in as [name], hello says so to whoever knows the request. */
    fun loginJoinInAs(name: String, yours: String) {
        val (asked, key) = held.entries.first()
        controllers[name] = key; held.clear()
        loginJoinRenamed = asked to """{"name": "$name", "yours": {"name": "$yours", "last": 1798540000}}"""
        loginJoinAs = name
    }
    var loginJoinRenamed: Pair<String, String>? = null

    /** Set: no controller goes, and this is the answer (403). */
    var removeRefused: String? = null

    /** The answer to a removal gets lost: true: after it was done, false: before. */
    @Volatile var removeLost: Boolean? = null

    /** The one who asks is no admin: their own devices only (`own`). And what a removal leaves behind (`warning`). */
    var controllersOwn = false
    var removeWarning: String? = null

    /** What the list says of keys still in a boot system (kiwi-server 2.453), as JSON; null: an older one. */
    var keysLeft: String? = null
    var loginJoinAs = ""

    val held = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** Answered on this path in place of what stands here: the code and the body. */
    val answerAs: MutableMap<String, Pair<Int, String>> = java.util.concurrent.ConcurrentHashMap()

    /** Answered on this path one after another, before [answerAs]; code 0: the connection ends without an answer. A 503 names one second, a 302 leads to /elsewhere. */
    val inTurn: MutableMap<String, java.util.concurrent.ConcurrentLinkedQueue<Pair<Int, String>>> = java.util.concurrent.ConcurrentHashMap()

    /** Every body that came, with its path, in order. */
    val came: MutableList<Pair<String, String>> = java.util.Collections.synchronizedList(mutableListOf())

    /** What was sent to such a path last. */
    val bodies: MutableMap<String, String> = java.util.concurrent.ConcurrentHashMap()

    /** The query such a path was last asked with. */
    val queries: MutableMap<String, String?> = java.util.Collections.synchronizedMap(HashMap())

    /** What Kiwi said there that it can draw (`X-Kiwi-Can`). */
    val saysItCan: MutableMap<String, String> = java.util.concurrent.ConcurrentHashMap()

    /** A file in answer to a form (files out of a backup), by its path: [length] is what it says of itself; [hold] keeps it from ending. */
    class FileAs(val disposition: String, val bytes: ByteArray, val length: Long = bytes.size.toLong(), val hold: java.util.concurrent.CountDownLatch? = null)
    val filesAs: MutableMap<String, FileAs> = java.util.concurrent.ConcurrentHashMap()

    /** Its store is closed, and only that says who is a controller: hello's 503 (kiwi-server after 2.450.0). */
    @Volatile
    var helloClosed = false

    val refusedJoins: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** A control node that names another fingerprint than the key's. */
    @Volatile
    var otherFingerprint = false

    /** The rekey is made but its answer lost on the way (a gateway's 502). */
    var rekeyAnswerLost = false

    /** The network's SSH CA made; the secret store closed by Close the secret store now. */
    var sshCaMade = false

    /** Why no network backup is made, as `/run` says it with the place and 200; "": a job. */
    var noBackup = ""
    var storeClosed = false

    /** Who joins again after a rekey, and why it cannot be made (`GET /api/store`, kiwi-server's plan). */
    var joinAgain: List<String>? = null
    var rekeyWhy = ""

    /** The store's files from before a move to combined keys, still kept (`GET /api/store`). */
    val oldStore = mutableListOf<String>()
    val requests = mutableListOf<String>()
    val tokens = mutableMapOf<String, String>()

    /** What hello says in the token's place. */
    var instead: String? = null

    /** How often a page's path led to the login page. */
    @Volatile
    var sentToLogin = 0

    /** Where `POST /machines/rename` leads (303), and the sentence said once at the address with `answer=TOKEN`. */
    var renamedTo: String? = null
    var answerOnce = ""

    /** Every token ends, as after ten minutes or a restart of the control node. */
    fun forgetTokens() = synchronized(tokens) { tokens.clear() }

    /** Watch tokens given, by token (whose); the machines waiting for unlock, as `GET /api/watch` gives them. */
    val watchTokens = mutableMapOf<String, String>()
    var waiting = """{"waiting": []}"""

    /** The unlock kit (kiwi-server 2.349): what is inside, as JSON, encrypted to the asking controller; null: none. */
    var kitInside: String? = null
    var kitSum = "sum-1"

    /** What `GET /api/setup` was asked with: what this Kiwi draws. */
    var setupAsked = ""

    /** A restore on the first machine (`POST /api/setup/restore`): the form's fields as they came, whether the network's keys are
     *  hybrid, whether its backup is signed, the recovery key it makes (an older backup), and the role this phone then has. */
    val restores = mutableListOf<Map<String, String>>()
    var restoreHybrid = false
    var restoreSigned = true
    var restoreMakes: String? = null

    /** A restore that fetches its backup itself (`/api/setup/fetch`, `/api/setup/offsite`): each request as it came. [restoreCut]: the
     *  connection breaks before the answer; the network comes back all the same, seen as such after so many looks. */
    val fetches = mutableListOf<Pair<String, JsonObject>>()
    var restoreCut: Int? = null
    private var looksLeft = 0

    /** The lost network's admins logged in with accounts: its machines let the recovery key in alone. */
    var restoreAccounts = false

    /** Whether the setup code can be asked by itself (`POST /api/setup/code`); an older starter cannot. */
    var setupCodeAsked = true

    /** When each device was first seen on the VPN (`GET /api/devices/<name>/seen`, kiwi-server 722): 0 not yet. */
    val seen = mutableMapOf<String, Long>()

    /** The network's name a person gave it, "" for none; null: a control node from before 2.454 says nothing of it. */
    @Volatile var networkName: String? = null

    /** The control node's static LAN addresses (`GET /api/control/where`, kiwi-server 711). */
    var controlLan = listOf("127.0.0.1")

    /** The controllers' SSH keys for the boot systems, as `POST /api/unlock/key` set them. */
    val unlockKeys = mutableMapOf<String, String>()
    private var invite: String? = null
    private val server = HttpsServer.create(at, 0)

    // the server's TLS, which a rotation of the CA changes while it runs (the JDK's server takes one context, once)
    private val switching = Switching(tls)
    private val serving = object : SSLContext(switching, null, "TLS") {}

    val url: String get() = "https://localhost:${server.address.port}"
    val port: Int get() = server.address.port

    /** Not in charge (kiwi-server's control-twice.md): where it says the control node is; null: it is the control node itself. */
    @Volatile
    var chargeAt: String? = null

    /** The spare's copy, as `copy_at` in JSON; its password; what `GET /api/spare` says to who began a takeover, one after the other, then it is the control node. */
    var copyAt = "1766398320"
    var sparePassword = "right"
    val takeSteps = ArrayDeque<String>()
    val takes = mutableListOf<String>()

    /** The control page's address by the network's settings, as hello says it (kiwi-server 2.433); null: an older one. */
    @Volatile
    var page: String? = null

    /** Just started: it asks its spare first whether it was replaced. */
    @Volatile
    var asksFirst = false

    /** Asked from a network its web server does not let in: nginx's own page, before anything of the control page. */
    @Volatile
    var vpnOnly = false

    /** The web server is up and the control page behind it is not (it starts): nginx's 502 page for everything. */
    @Volatile
    var starting = false

    /** The control page starts for logins only, everything else answers: what a token's renewal meets right after a restart. */
    @Volatile
    var helloStarting = false

    /** So many hellos answered by the gateway alone (the control node busy with a job, kiwi-server's backlog 547). */
    @Volatile
    var hellosDeaf = 0

    /** So many requests answered "a job is running" (kiwi-server 1276), with [busyAfter] as Retry-After. */
    @Volatile
    var busy = 0

    /** A master that was not told of a device added now (kiwi-server 2.444): the answer's `said`; "" where all were. */
    @Volatile var untold = ""
    var busyAfter = "1"

    /** So many logins are turned away with a 429, as too many at once are (kiwi-server 2.410). */
    @Volatile
    var hellosTurnedAway = 0

    /** That page: nginx's own, or kiwi-server 2.366's. */
    var door = "<html>\r\n<head><title>403 Forbidden</title></head>\r\n<body>\r\n<center><h1>403 Forbidden</h1></center>\r\n<hr><center>nginx</center>\r\n</body>\r\n</html>\r\n"

    init {
        server.httpsConfigurator = HttpsConfigurator(serving)
        server.createContext("/") { x ->
            requests += "${x.requestMethod} ${x.requestURI.path}"
            ports += x.remoteAddress.port
            val raw = x.requestBody.readBytes().decodeToString()
            if (raw.isNotEmpty()) came += x.requestURI.path to raw
            inTurn[x.requestURI.path]?.poll()?.let { (code, said) ->
                if (code == 0) { x.close(); return@createContext }
                if (code == 503) x.responseHeaders.add("Retry-After", "1")
                if (code == 302) x.responseHeaders.add("Location", "/elsewhere")
                x.sendText(code, said); return@createContext
            }
            val body = try {
                Json.parseToJsonElement(raw).jsonObject
            } catch (e: Exception) {
                JsonObject(emptyMap())
            }
            fun text(key: String) = (body[key] as? JsonPrimitive)?.content ?: ""
            if (vpnOnly) {
                x.sendText(403, door)
                return@createContext
            }
            if (busy > 0 && x.requestURI.path != "/api/controller/hello") {
                busy--
                x.responseHeaders.add("Retry-After", busyAfter)
                x.responseHeaders.add("Content-Type", "application/json")
                x.sendText(503, """{"error": "A job is running: try again in a moment.", "busy": true}""")
                return@createContext
            }
            if (hellosDeaf > 0 && x.requestURI.path == "/api/controller/hello") {
                hellosDeaf--
                x.sendText(502, "<html><body>nginx</body></html>")
                return@createContext
            }
            if (starting || helloStarting && x.requestURI.path == "/api/controller/hello") {
                x.sendText(502, "<html><head><title>502 Bad Gateway</title></head><body><center>nginx</center></body></html>")
                return@createContext
            }
            if (asksFirst) {
                x.send(503, "error" to "starting")
                return@createContext
            }
            val away = chargeAt
            if (x.requestURI.path == "/api/charge") {
                x.sendText(200, """{"role": "${if (away == null) "acting" else "spare"}", "number": 3, "name": "quince", "acts": false, "unsent": []${if (away == null) page?.let { """, "url": "$it"""" }.orEmpty() else ""}}""")
                return@createContext
            }
            if (away != null && x.requestURI.path == "/api/spare" && x.requestMethod == "GET") {
                val asks = x.requestHeaders.getFirst("Authorization") == "Bearer the-ticket"
                val more = if (!asks) "" else takeSteps.removeFirstOrNull()?.let { ", $it" } ?: run { chargeAt = null; "" }
                if (chargeAt == null) x.send(401, "error" to "who?") else x.sendText(200, """{"spare": true, "name": "quince", "copy_at": $copyAt$more}""")
                return@createContext
            }
            if (away != null && x.requestURI.path == "/api/spare/take") {
                takes += raw
                if (text("password") != sparePassword) x.send(403, "error" to "wrong password")
                else x.sendText(202, """{"taking": true, "url": "x", "ticket": "the-ticket"}""")
                return@createContext
            }
            if (away != null) {
                x.send(409, "error" to "not-in-charge", "charge" to "quince", "url" to away)
                return@createContext
            }
            if (x.requestURI.path == "/api/me") {
                x.sendText(if (me == null) 404 else 200, me ?: """{"detail": "Not Found"}""")
                return@createContext
            }
            val needed = needs
            if (x.requestMethod == "POST" && x.requestURI.path == "/login") {
                // the page's own login: it opens the store, and only then the control node knows the roles
                if (raw == "password=$pagePassword") { storeLocked = false; needs = null; x.responseHeaders.add("Location", "/"); x.sendText(303, "") }
                else x.sendText(200, "<html>Wrong password.</html>")
                return@createContext
            }
            if (x.requestMethod == "POST" && x.requestURI.path == "/api/recover" && !recoverByForm) {
                val typed = kotlinx.serialization.json.Json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonObject
                fun text(key: String) = (typed[key] as? kotlinx.serialization.json.JsonPrimitive)?.content
                val no = recoverRefused ?: "that is not this network's recovery key; after five wrong tries, wait ten minutes".takeIf { text("recovery") != recoveryKey }
                if (no != null) x.send(400, "error" to no) else {
                    pagePassword = text("new").orEmpty()
                    storeLocked = false
                    x.sendText(200, """{"changed": true${if (emergencyOnly) """, "emergency": {"id": "e1", "name": "$emergencyBy", "known": ${emergencyBy.isNotEmpty()}}""" else ""}}""")
                }
                return@createContext
            }
            if (loginJoinId.isNotEmpty() && x.requestMethod == "POST" && x.requestURI.path == "/api/join/$loginJoinId/recovery") {
                if (recoveryKey in raw) { loginJoinStands = """{"state": "login"}"""; x.sendText(200, "{}") } else x.send(400, "error" to "that is not this network's recovery key")
                return@createContext
            }
            if (loginJoinId.isNotEmpty() && x.requestMethod == "POST" && x.requestURI.path == "/api/join/$loginJoinId/elsewhere") {
                loginJoinStands = """{"state": "elsewhere"}"""; x.sendText(200, loginJoinStands)
                return@createContext
            }
            if (loginJoinId.isNotEmpty() && x.requestMethod == "POST" && x.requestURI.path == "/api/join/$loginJoinId/cancel") {
                held.clear(); loginJoinId = ""; x.sendText(200, "{}")
                return@createContext
            }
            applyingBar?.takeIf { x.requestURI.path == "/api/applying" }?.let {
                val over = it == "null" && x.requestURI.query == null
                x.sendText(200, """{"bar": $it, "toast": "${if (over) "The machines took the change" else ""}"}"""); return@createContext
            }
            filesAs[x.requestURI.path]?.let { f ->
                bodies[x.requestURI.path] = raw
                x.responseHeaders.add("Content-Disposition", f.disposition)
                // (fewer bytes than said, where a test wants a download that breaks off)
                x.sendResponseHeaders(200, f.length)
                runCatching {
                    x.responseBody.write(f.bytes)
                    x.responseBody.flush()
                    f.hold?.await()
                    x.close()
                }
                return@createContext
            }
            answerAs[x.requestURI.path]?.let { (code, body) -> bodies[x.requestURI.path] = raw; queries[x.requestURI.path] = x.requestURI.rawQuery; saysItCan[x.requestURI.path] = x.requestHeaders.getFirst("X-Kiwi-Can").orEmpty(); x.sendText(code, body); return@createContext }
            tapRefused?.takeIf { x.requestURI.path == "/api/store/open" }?.let { x.sendText(403, it); return@createContext }
            if (tapFor != null && x.requestURI.path == "/api/store/open") {
                val gen = "0123456789abcdef0123456789abcdef"
                if (x.requestMethod == "GET") {
                    val out = ByteArrayOutputStream()
                    val to = tapFor!!
                    Age.encryptStream(listOf(if (to.startsWith("age1pq1")) MlKem768X25519Recipient.decode(to) else X25519Recipient.decode(to)), ByteArrayInputStream(tapText(gen).toByteArray()), out, false)
                    x.send(200, "gen" to gen, "blob" to Base64.getEncoder().encodeToString(out.toByteArray()))
                } else {
                    tapSent += raw
                    if ("a".repeat(64) in raw && gen in raw) { storeLocked = false; x.sendText(200, """{"open": true}""") } else x.send(403, "error" to "The store did not open.")
                }
                return@createContext
            }
            if (x.requestMethod == "POST" && x.requestURI.path == "/recover") {
                // the page's form, before any login: the recovery key sets a new password and opens the store
                val typed = raw.split('&').associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
                if (typed["recovery"] == recoveryKey && typed["password"] == typed["again"]) {
                    pagePassword = typed["password"].orEmpty()
                    storeLocked = false
                    x.responseHeaders.add("Location", "/?answer=abc")
                    x.sendText(303, "")
                } else {
                    x.sendText(200, "<html>That is not this network's recovery key.</html>")
                }
                return@createContext
            }
            if (needed != null && x.requestURI.path !in setOf("/api/ca", "/api/join", "/api/controller/hello", "/healthz")) {
                x.send(403, "error" to "role", "needs" to needed)
                return@createContext
            }
            if (x.requestMethod == "POST" && x.requestURI.path.startsWith("/api/controllers/waiting/")) {
                val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                val name = x.requestURI.path.substringAfterLast('/')
                when {
                    who == null -> x.send(401, "error" to "who?")
                    !held.containsKey(name) -> x.send(404, "error" to "nobody waits as $name")
                    // (kiwi-server 1135: only the key whose fingerprint was shown)
                    text("fingerprint") != Fingerprint.of(held.getValue(name)) -> x.send(400, "error" to "another device asks as $name now")
                    text("allow") == "true" -> { controllers[name] = held.remove(name)!!; x.send(200, "allowed" to name) }
                    else -> { held.remove(name); refusedJoins += name; x.send(200, "refused" to name) }
                }
                return@createContext
            }
            when ("${x.requestMethod} ${x.requestURI.path}") {
                "GET /api/ca" ->
                    if (shownCa == null) {
                        x.send(404, "error" to "no CA yet")
                    } else {
                        x.sendText(200, buildJsonObject { put("ca", shownCa); put("store", STORE); put("pq", combined) }.toString())
                    }
                "POST /api/join" -> {
                    if (loginJoins && loginJoinId.isNotEmpty() && loginJoinOne && Regex("\"login\": *true") in raw) {
                        x.send(429, "error" to "Three requests from here wait already. Cancel one, or try again in 15 minutes.")
                        return@createContext
                    }
                    if (loginJoins && Regex("\"login\": *true") in raw) {
                        val name = text("name")
                        held[name] = text("key")
                        loginJoinId = "0123456789abcdef-$name"
                        x.sendText(200, buildJsonObject { put("name", name); put("waits", true); put("fingerprint", Fingerprint.of(text("key"))); put("login", "/join/$loginJoinId") }.toString())
                        return@createContext
                    }
                    joinInLine?.let { (name, key) -> controllers[name] = key; invite = null; joinInLine = null }
                    if (joinsUnanswered > 0) {
                        joinsUnanswered--
                        if (joinTakenLate) joinInLine = text("name") to text("key")
                        x.close()
                        return@createContext
                    }
                    var name = text("name")
                    val ok = invite != null && text("code") == invite &&
                        Regex("[a-z0-9][a-z0-9-]{0,27}").matches(name) &&
                        Regex(if (combined) "age1pq1[0-9a-z]{1952}" else "age1[0-9a-z]{58}").matches(text("key")) &&
                        text("key") !in controllers.values
                    val otherKind = text("key").startsWith("age1pq1") != combined
                    if (!ok && otherKind && invite != null && text("code") == invite) {
                        x.send(403, "error" to "that key is classic and this store's keys are post-quantum")
                    } else if (!ok) {
                        x.send(403, "error" to "refused")
                    } else {
                        val base = name
                        var n = 2
                        while (name in controllers) name = "$base-${n++}"
                        invite = null
                        if (holdJoins) {
                            held[name] = text("key")
                            val print = if (otherFingerprint) "AAAA-AAAA-AAAA-AAAA" else Fingerprint.of(text("key"))
                            if (joinAnswerLost) {
                                x.send(502, "error" to "bad gateway")
                            } else {
                                x.sendText(200, buildJsonObject { put("name", name); put("waits", true); put("fingerprint", print) }.toString())
                            }
                        } else {
                            controllers[name] = text("key")
                            if (joinAnswerLost) x.send(502, "error" to "bad gateway") else x.send(200, "name" to name)
                        }
                    }
                }
                "POST /api/controller/hello" -> {
                    if (hellosTurnedAway > 0) {
                        hellosTurnedAway--
                        x.responseHeaders.add("Retry-After", "1")
                        x.send(429, "error" to "too many at once: try again")
                        return@createContext
                    }
                    // the request's ID says which one asks, whatever name it got
                    val renamed = loginJoinRenamed?.takeIf { it.first == text("name") && loginJoinId.isNotEmpty() && text("join") == loginJoinId }
                    val key = controllers[if (renamed != null) loginJoinAs else text("name")]
                    if (helloClosed) {
                        x.sendText(503, """{"error": "store-closed", "closed": true}""")
                    } else if (key == null && held.containsKey(text("name"))) {
                        val print = Fingerprint.of(held.getValue(text("name")))
                        // (who may say yes, and that somebody logged in: only for whoever knows the request)
                        if (loginJoinId.isNotEmpty() && text("join") == loginJoinId) x.sendText(403, """{"error": "waits", "fingerprint": "$print", "join": $loginJoinStands}""")
                        else x.send(403, "error" to "waits", "fingerprint" to print)
                    } else if (key == null && text("name") in refusedJoins) {
                        x.send(403, "error" to "refused")
                    } else if (key == null) {
                        x.send(404, "error" to "unknown")
                    } else {
                        val token = "token-${tokens.size}-${System.nanoTime()}"
                        tokens[token] = text("name")
                        val out = ByteArrayOutputStream()
                        val to = if (key.startsWith("age1pq1")) MlKem768X25519Recipient.decode(key) else X25519Recipient.decode(key)
                        Age.encryptStream(listOf(to), ByteArrayInputStream((instead ?: token).toByteArray()), out, false)
                        if (renamed != null) {
                            x.sendText(200, """{"challenge": "${Base64.getEncoder().encodeToString(out.toByteArray())}", "join": ${renamed.second}}""")
                            return@createContext
                        }
                        val challenge = "challenge" to Base64.getEncoder().encodeToString(out.toByteArray())
                        page?.let { x.send(200, challenge, "page" to it) } ?: x.send(200, challenge)
                    }
                }
                "POST /api/watch" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.send(404, "error" to "not found")
                        who == null -> x.send(401, "error" to "log in")
                        else -> {
                            val token = "watch-${watchTokens.size}-${System.nanoTime()}"
                            watchTokens[token] = who
                            x.send(200, "token" to token)
                        }
                    }
                }
                "GET /api/controllers/waiting" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (old) {
                        x.sendText(404, """{"detail": "Not Found"}""")
                    } else if (who == null) {
                        x.send(401, "error" to "who?")
                    } else {
                        x.sendText(200, buildJsonObject {
                            put("waiting", kotlinx.serialization.json.buildJsonArray {
                                held.forEach { (n, k) ->
                                    add(buildJsonObject {
                                        put("name", n); put("fingerprint", Fingerprint.of(k)); put("invite", "inv1")
                                        put("since", 1766400000); put("from", "10.10.0.9"); put("again", false)
                                    })
                                }
                            })
                        }.toString())
                    }
                }
                "GET /api/watch" -> {
                    // a watch token reads this and nothing else; a controller's token is no watch token
                    val who = watchTokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (who == null) x.send(401, "error" to "withdrawn") else x.sendText(200, waiting)
                }
                "GET /api/fleet/revision" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (who == null) x.send(401, "error" to "who?") else x.send(200, "revision" to "rev-for-$who")
                }
                "GET /api/activity", "GET /api/hosts/papaya/logins" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val logins = x.requestURI.path.endsWith("/logins")
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        // an older control node hands logins to the page's login only
                        logins && old -> x.send(401, "error" to "log in")
                        else -> x.sendText(200, if (logins) this.logins else activity)
                    }
                }
                "GET /api/status", "GET /api/machines" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val machines = x.requestURI.path == "/api/machines"
                    when {
                        // an older control node: the status only for the page's login, no list at all
                        old && machines -> x.send(404, "error" to "not found")
                        who == null || old -> x.send(401, "error" to "log in")
                        else -> x.sendText(200, if (machines) this.machines else status)
                    }
                }
                "GET /api/devices", "POST /api/devices" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val name = text("name")
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" ->
                            x.sendText(200, """{"devices": [${devices.keys.sorted().joinToString { "\"$it\"" }}], "groups": $groups, "default_group": "family", "rows": $deviceRows}""")
                        !Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?").matches(name) ->
                            x.send(400, "error" to "a name for the device: lowercase letters, digits and dashes, like annas-phone")
                        name in devices -> x.send(409, "error" to "a device called $name exists already")
                        else -> {
                            val made = if (body["split"]?.toString() == "true") deviceConfig else deviceConfigFull
                            // the phone's own key: the control node keeps no private key, and says so with an empty line
                            val config = if (text("public_key").isNotEmpty()) made.replace(Regex("PrivateKey = .*"), "PrivateKey = ") else made
                            devices[name] = config
                            if (untold.isEmpty()) x.send(200, "name" to name, "config" to config, "qr" to "<svg/>", "dns_search" to "~home")
                            else x.send(200, "name" to name, "config" to config, "qr" to "<svg/>", "dns_search" to "~home", "said" to untold)
                        }
                    }
                }
                "POST /api/unlock/done" -> when {
                    tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")] == null -> x.send(401, "error" to "who?")
                    unlocksDone == null -> x.sendText(404, """{"detail": "Not Found"}""")
                    else -> {
                        val list = (body["unlocks"] as? kotlinx.serialization.json.JsonArray).orEmpty().map { it.toString() }
                        unlocksDone!! += list
                        x.sendText(200, """{"taken": ${list.size}}""")
                    }
                }
                "GET /backups/network.tar" -> {
                    if (tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")] == null) {
                        x.send(401, "error" to "who?")
                    } else {
                        x.responseHeaders.add("Content-Type", networkBackup.first)
                        x.sendResponseHeaders(200, networkBackup.second.size.toLong())
                        x.responseBody.use { it.write(networkBackup.second) }
                    }
                }
                // as kiwi-server's: /run takes one host (of several the last one), /run-many several, for a few actions
                "POST /run", "POST /run-many" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val form = raw.split('&').filter { it.isNotEmpty() }.map { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
                    formsSent += raw
                    if (who == null) {
                        x.send(401, "error" to "who?")
                    } else if (form.contains("action" to "backup") && noBackup.isNotEmpty()) {
                        x.sendText(200, """{"place": {"title": "Backups", "parts": []}, "said": "", "here": "/backups", "acts": {}, "error": "$noBackup"}""")
                    } else if (form.contains("at" to "switch") && switchRefused.isNotEmpty()) {
                        x.sendText(400, switchRefused)
                    } else {
                        val id = "20261208-0900%02d-a1b2c%d".format(jobs.size, jobs.size)
                        val action = form.firstOrNull { it.first == "action" }?.second.orEmpty()
                        val hosts = form.filter { it.first == "host" }.map { it.second }
                        val many = x.requestURI.path == "/run-many"
                        if (many && action !in setOf("status", "plan", "apply", "update")) {
                            x.responseHeaders.add("Location", "/machines")
                        } else {
                            jobs[id] = FakeJob(action, if (many) hosts else hosts.takeLast(1))
                            x.responseHeaders.add("Location", "/jobs/$id")
                        }
                        x.sendResponseHeaders(303, -1)
                        x.close()
                    }
                }
                "POST /api/jobs" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val action = text("action")
                    val hosts = (body["hosts"] as? kotlinx.serialization.json.JsonArray).orEmpty().map { (it as JsonPrimitive).content }
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        installNow.isNotEmpty() && body["again"] != null && text("confirmed") != installNow ->
                            x.send(400, "error" to "The server, its disks or its install media changed. Check the install again.")
                        text("at") == "switch" && switchRefused.isNotEmpty() -> x.sendText(400, switchRefused)
                        action !in setOf("apply", "plan", "reboot", "update", "status", "restore", "firmware", "firmware-now", "rotate", "rotate-seed", "move", "move-gone", "switch", "setup", "build", "rotate-ca", "rotate-wireguard") -> x.send(400, "error" to "unknown action")
                        else -> {
                            val id = "20261208-0900%02d-a1b2c%d".format(jobs.size, jobs.size)
                            jobs[id] = FakeJob(action, hosts, at = text("at"), module = text("module"), only = (body["only"] as? JsonPrimitive)?.content == "true", again = (body["again"] as? JsonPrimitive)?.content)
                            x.send(200, "job" to id)
                        }
                    }
                }
                "POST /api/accounts/where" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (who == null) x.send(401, "error" to "who?") else x.sendText(200, whereAnswer.replace("NAME", text("name")))
                }
                "GET /api/accounts", "POST /api/accounts" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val op = text("op")
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" -> x.sendText(200, accounts)
                        op == "erase" -> {
                            accountOps += listOf(op, text("name"), body["parts"].toString())
                            x.sendText(200, """{"done": "erase", "job": "20261208-110000-e1a5e0"}""")
                        }
                        op.removePrefix("jabber-") !in setOf("invite", "accept", "deny", "revoke", "create", "link", "delete", "admins", "computers", "games") ->
                            x.send(400, "error" to "not a thing to do here")
                        text("name") == "taken" -> x.send(400, "error" to "an account called taken exists already")
                        else -> {
                            accountOps += listOf(op, text("name"), text("hint"), text("note"), text("uses"), text("days"))
                            val shown = when (op) {
                                "invite", "jabber-invite" -> """{"title": "An invite code", "value": "ABCD-EFGH", "text": "Give it to them.", "note": "It is shown this once."}"""
                                "create", "link" -> """{"title": "The account", "value": "https://id.gate.home/reset/x", "text": "Hand this link to its person.", "note": "It works for a day, once."}"""
                                else -> "null"
                            }
                            x.sendText(200, """{"done": "$op", "shown": $shown}""")
                        }
                    }
                }
                "GET /api/settings", "POST /api/settings" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val host = (x.requestURI.query ?: "").substringAfter("host=", "")
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" && host == "nobody" -> x.send(404, "error" to "no such host: nobody")
                        x.requestMethod == "GET" -> x.sendText(200, settings)
                        else -> {
                            settingsPosted += body
                            val values = body["values"] as? JsonObject
                            if (values?.containsKey("network.address") == true && (values["network.address"] as JsonPrimitive).content == "wrong") {
                                x.sendText(400, """{"error": "Not saved: not an address", "wrong": {"network.address": "not an address"}}""")
                            } else {
                                val apply = body["apply"].toString() == "true"
                                x.sendText(200, """{"saved": ${if (savedAsNumber) (values?.size ?: 0).toString() else values.orEmpty().keys.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }}, "job": ${if (apply) "\"20261208-100000-abc123\"" else "null"}, "error": null}""")
                            }
                        }
                    }
                }
                "GET /api/access", "POST /api/access" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" -> x.sendText(200, access)
                        (body["who"] as? JsonObject)?.containsKey("nobody") == true -> x.send(400, "error" to "no group or linked network called nobody")
                        else -> {
                            accessPosted += body
                            val names = (body["who"] as? JsonObject)?.keys.orEmpty() + listOfNotNull(text("new").takeIf { it.isNotEmpty() })
                            x.sendText(200, """{"saved": [${names.joinToString { "\"$it\"" }}]}""")
                        }
                    }
                }
                "GET /api/modules", "POST /api/modules" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" -> x.sendText(200, if ((x.requestURI.query ?: "").contains("check=1")) sourcesChecked else sources)
                        text("op") == "remove" && text("name") == "nobody" -> x.send(400, "error" to "no module source called nobody")
                        else -> {
                            sourceOps += listOf(text("op"), text("url"), text("name"), text("ref"))
                            x.send(200, "said" to "${text("op")}: done")
                        }
                    }
                }
                "GET /api/v1/events" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (who == null) {
                        x.send(401, "error" to "log in")
                    } else {
                        x.responseHeaders.add("Content-Type", "text/event-stream")
                        x.sendResponseHeaders(200, 0)
                        x.responseBody.use { it.write(events.toByteArray()) }
                    }
                }
                "GET /api/store", "POST /api/store/delete-old" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" ->
                            x.sendText(
                                200,
                                """{"keys": "${if (combined) "combined" else "classic"}", "old": [${oldStore.joinToString { "\"$it\"" }}]""" +
                                    (joinAgain?.let { j -> """, "join_again": [${j.joinToString { "\"$it\"" }}], "can": ${rekeyWhy.isEmpty()}, "why": "$rekeyWhy"""" } ?: "") + "}",
                            )
                        else -> {
                            val gone = oldStore.toList()
                            oldStore.clear()
                            x.sendText(200, """{"deleted": [${gone.joinToString { "\"$it\"" }}]}""")
                        }
                    }
                }
                "POST /api/setup/code" -> when {
                    old || !setupCodeAsked -> x.sendText(404, """{"detail": "Not Found"}""")
                    !setupOpen -> x.send(409, "error" to "This machine has its network already.")
                    text("code") != "abcd-1234" -> x.sendText(400, """{"error": "Not this machine's setup code.", "wrong": {"code": "Not this machine's setup code."}}""")
                    else -> x.sendText(200, """{"ok": true}""")
                }
                "POST /api/setup/restore" -> {
                    // the form, a part at a time: its name, and what is in it
                    val line = "--" + x.requestHeaders.getFirst("Content-Type").orEmpty().substringAfter("boundary=", "none").trim('"')
                    val form = raw.split(line).mapNotNull { part ->
                        Regex("name=\"([^\"]+)\"").find(part)?.let { it.groupValues[1] to part.substringAfter("\r\n\r\n").removeSuffix("\r\n") }
                    }.toMap()
                    fun no(reason: String, why: String, status: Int = 400) = x.send(status, "error" to why, "reason" to reason)
                    restores += form
                    val name = form["controller_name"].orEmpty()
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        !setupOpen -> x.send(409, "error" to "This machine has its network already.")
                        form["code"] == "5555-5555" -> x.sendText(429, """{"error": "Five wrong setup codes.", "locked_until": 5, "wrong": {"code": "Five wrong setup codes."}}""")
                        form["code"] != "abcd-1234" -> no("code", "That is not the setup code.")
                        !restoreSigned && form["unsigned"] != "1" -> no("unsigned-copy", "This network backup has no signature.")
                        form["recovery"] != "AGE-SECRET-KEY-1RIGHT" && form["recovery"] != "an old passphrase" -> no("copy-key-wrong", "That recovery key does not open this network backup.")
                        name in controllers -> no("controller-name", "The network has a controller named $name already: take another name.")
                        (form["controller_key"].orEmpty().length > 100) != restoreHybrid -> no("controller-key", "The network's keys are of the other kind.")
                        else -> {
                            setupOpen = false
                            controllers[name] = form["controller_key"].orEmpty()
                            tokens["token-restored"] = name
                            x.sendText(200, buildJsonObject {
                                put("recovery_key", restoreMakes)
                                put("token", "token-restored")
                                put("network", buildJsonObject { put("domain", "home"); put("control_url", "https://control.kiwi.home"); put("ca", ca.pem) })
                                put("controller", name)
                                put("role", "")
                                put("error", "")
                            }.toString())
                        }
                    }
                }
                "POST /api/setup/fetch", "POST /api/setup/offsite" -> {
                    val way = x.requestURI.path.substringAfterLast('/')
                    fun no(reason: String, why: String, status: Int = 400) = x.send(status, "error" to why, "reason" to reason)
                    fetches += way to body
                    val name = text("controller_name")
                    val key = text(if (restoreHybrid) "controller_key_pq" else "controller_key")
                    val sftp = way == "offsite" && text("url").startsWith("sftp://")
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        !setupOpen -> x.send(409, "error" to "This machine has a network already: log in.")
                        text("code") == "5555-5555" -> x.sendText(429, """{"error": "Five wrong setup codes.", "locked_until": 5, "wrong": {"code": "Five wrong setup codes."}, "reason": "code"}""")
                        text("code") != "abcd-1234" -> no("code", "That is not the setup code.")
                        sftp && text("fingerprint").isEmpty() ->
                            x.sendText(400, """{"error": "Is this the host key?", "reason": "offsite-confirm", "fingerprints": ["SHA256:right (ED25519)", "SHA256:also (RSA)"]}""")
                        sftp && !text("fingerprint").startsWith("SHA256:right") -> no("offsite-host-key", "Another host key: nothing was sent there.")
                        way == "offsite" && text("password") != text("again") -> no("password", "The two passwords are not the same.")
                        way == "offsite" && text("offsite_password") != "storage" -> no("offsite-login", "The offsite host refuses this login.")
                        way == "fetch" && (if ("password" in body) text("password") != "a long password" else !restoreAccounts) -> no("copy-login-refused", "Recovery key and password do not fit together.")
                        text("recovery") != "AGE-SECRET-KEY-1RIGHT" -> no("copy-key-wrong", "That recovery key does not open this network backup.")
                        name in controllers -> no("controller-name", "The network has a controller named $name already: take another name.")
                        key.startsWith("age1pq1") != restoreHybrid -> no("controller-key", "The network's keys are of the other kind.")
                        else -> {
                            controllers[name] = key
                            val cut = restoreCut
                            if (cut != null) {
                                looksLeft = cut
                                if (cut == 0) setupOpen = false
                                x.close()
                            } else {
                                setupOpen = false
                                tokens["token-fetched"] = name
                                x.sendText(200, buildJsonObject {
                                    put("recovery_key", null as String?)
                                    put("token", "token-fetched")
                                    put("network", buildJsonObject { put("domain", "home"); put("control_url", "https://control.kiwi.home"); put("ca", ca.pem) })
                                    put("controller", name)
                                    put("controller_key", key)
                                    put("role", "admin")
                                    put("error", "")
                                }.toString())
                            }
                        }
                    }
                }
                "GET /api/setup", "POST /api/setup" -> when {
                    // a restore whose answer was cut off, still at work: the first run looks open until it is done
                    looksLeft > 0 && x.requestMethod == "GET" -> { if (--looksLeft == 0) setupOpen = false; x.sendText(200, setupForm) }
                    old -> x.sendText(404, """{"detail": "Not Found"}""")
                    !setupOpen -> x.send(409, "error" to "This machine has its network already.")
                    x.requestMethod == "GET" -> { setupAsked = x.requestURI.rawQuery.orEmpty(); x.sendText(200, setupForm) }
                    text("code") != "abcd-1234" -> x.sendText(400, """{"error": "Look at its screen again.", "wrong": {"code": "Not this machine's setup code."}}""")
                    else -> {
                        setupPosted += body
                        setupOpen = false
                        val controller = body["controller"] as? JsonObject
                        val name = (controller?.get("name") as? JsonPrimitive)?.content.orEmpty()
                        controllers[name] = (controller?.get("key") as? JsonPrimitive)?.content.orEmpty()
                        val token = "token-first-run"
                        tokens[token] = name
                        x.sendText(200, buildJsonObject {
                            put("recovery_key", "AGE-SECRET-KEY-1RECOVERYFORTHETEST")
                            put("token", token)
                            put("network", buildJsonObject { put("domain", "home"); put("control_url", "https://control.kiwi.home"); put("ca", ca.pem) })
                            put("error", "")
                        }.toString())
                    }
                }
                "GET /api/machines/add", "POST /api/machines/add", "POST /api/machines/adopt", "POST /api/hosters/netcup/login" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestURI.path.startsWith("/api/hosters/") -> { hosterAsked += raw; x.sendText(200, """{"handle": "h1", "url": "https://www.customercontrolpanel.de/x", "user_code": "ABCD-1234", "state": "signing-in", "error": ""}""") }
                        x.requestMethod == "GET" -> x.sendText(200, addForm)
                        text("name").isEmpty() -> x.sendText(400, """{"error": "Some fields need a look.", "wrong": {"name": "A name, please."}}""")
                        x.requestURI.path == "/api/machines/adopt" && shownKeys.isNotEmpty() && shownKeys.none { it.substringBefore(' ') == text("fingerprint") } -> {
                            addedBodies += body
                            val id = "20270101-1800%02d-ab12".format(jobs.size)
                            jobs[id] = FakeJob("adopt-debian", listOf(text("name")), "failed", hostKeys = shownKeys,
                                error = keyWhy + "Compare the SSH host key ${shownKeys[0].substringBefore(' ')} and send it again.")
                            x.sendText(200, """{"kind": "machine", "name": "${text("name")}", "machine": "${text("name")}", "job": "$id"}""")
                        }
                        text("name") in addedMachines -> x.send(409, "error" to "a machine called ${text("name")} exists already")
                        else -> {
                            addedMachines += text("name")
                            addedBodies += body
                            adoptSays?.let { jobs["20261208-130000-ab12"] = FakeJob("adopt-debian", listOf(text("name")), "failed", error = it) }
                            x.sendText(200, """{"kind": "machine", "name": "${text("name")}", "machine": "${text("name")}", "job": "20261208-130000-ab12",
                              "next": {"machine": "${text("name")}", "role": "node", "phase": "install", "title": "Next: its install media.", "text": "", "actions": [{"label": "Make its install media", "job": {"action": "build", "hosts": ["${text("name")}"]}}]}}""")
                        }
                    }
                }
                "POST /api/federation/invite", "POST /api/federation/accept" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestURI.path.endsWith("/invite") -> x.sendText(200, """{"card": "# gate's link file for a linked network (kiwi-server link NETWORK --accept THIS). Nothing secret.\nfederation: 1\nnetwork: gate\n", "qr": "", "until": null}""")
                        !Linked.isLinkFile(text("card")) -> x.sendText(400, """{"error": "That is no link file.", "wrong": {"card": "That is no link file."}}""")
                        // kiwi-server: a VPN subnet that clashes with another linked network's
                        text("card").contains("clash") -> x.sendText(409, """{"error": "its VPN subnet is aunt's already."}""")
                        text("card") in linkedCards && (body["again"] as? JsonPrimitive)?.content != "true" -> x.sendText(409, """{"error": "kiwi2 is linked already.", "network": "kiwi2"}""")
                        else -> {
                            linkedCards += text("card")
                            x.sendText(200, """{"network": "kiwi2", "domain": "internal", "said": ["kiwi2 is linked.", "Apply both masters."], "again": ${(body["again"] as? JsonPrimitive)?.content == "true"}, "ca_mark": "0123456789abcdef0123456789abcdef", "ca_why": "it signs only its own names", "apply": ["gate"], "signed": ${if ((body["again"] as? JsonPrimitive)?.content == "true") "{\"file\": \"kiwi2-signed.yml\", \"text\": \"federation-signed: 1\\nnetwork: gate\\n\"}" else "null"}}""")
                        }
                    }
                }
                "GET /api/steps" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        else -> x.sendText(200, steps)
                    }
                }
                "GET /api/add", "POST /api/add", "GET /api/invites" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestURI.path == "/api/invites" -> x.sendText(200, """{"invites": [${invitesOut.joinToString()}]}""")
                        x.requestMethod == "GET" -> x.sendText(
                            200,
                            """{"kinds": [{"kind": "phone", "title": "Smartphone", "text": "One QR code."}, {"kind": "pc", "title": "PC or laptop", "text": ""}],
                               "pc_ways": [{"kind": "desktop", "title": "Desktop", "text": ""}, {"kind": "managed", "title": "Managed desktop", "text": ""}, {"kind": "vpn", "title": "Only its VPN", "text": ""}],
                               "groups": [{"name": "admins", "says": "everything", "admin": true, "default": false}, {"name": "family", "says": "every app", "admin": false, "default": true}],
                               "default_group": "family", "vpn": true}""",
                        )
                        text("name") in devices -> x.send(409, "error" to "a device called ${text("name")} exists already")
                        else -> {
                            added += body
                            x.sendText(
                                200,
                                when (text("kind")) {
                                    "phone" -> if ((body["manage"] as? JsonPrimitive)?.content == "true") """{"link": "https://control.gate.home/#join=abc.def&as=${text("name")}", "qr": "<svg/>", "until": 1795000900, "vpn": true, "app_link": "kiwi://x"}"""
                                    else """{"config": "[Interface]\nPrivateKey = x\n", "qr": "<svg/>", "dns_search": ""}"""
                                    "vpn" -> """{"config": "[Interface]\nPrivateKey = x\n", "qr": "<svg/>", "dns_search": "", "invite": "https://control.gate.home/#join=xyz.def", "invite_qr": "<svg/>"}"""
                                    else -> """{"join_code": "KIWI-1234-5678"}"""
                                }.let { a -> if (untold.isEmpty() || text("kind") !in setOf("phone", "vpn")) a else a.trimEnd().removeSuffix("}") + ", \"said\": ${JsonPrimitive(untold)}}" },
                            )
                        }
                    }
                }
                "POST /api/restored/publish" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        else -> {
                            // as Control.publish_restored: false where nothing waited
                            val waited = Regex("\"restored\":\\s*\\{").containsMatchIn(machines)
                            if (waited) {
                                published += who
                                (body["remove"] as? JsonArray)?.forEach { leftOut += (it as JsonPrimitive).content }
                                machines = machines.replace(Regex("\"restored\":\\s*\\{[^}]*\\}"), "\"restored\": null")
                            }
                            x.sendText(200, """{"published": $waited}""")
                        }
                    }
                }
                "POST /api/v1/ack" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        !Regex("[a-z]+:[A-Za-z0-9._:-]{1,200}").matches(text("key")) -> x.send(400, "error" to "which emergency?")
                        else -> {
                            acked += text("key")
                            x.sendText(200, """{"ok": true}""")
                        }
                    }
                }
                "GET /api/federation", "POST /api/federation" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" -> x.sendText(200, federation)
                        body.containsKey("nobody") -> x.send(400, "error" to "no linked network called nobody")
                        else -> {
                            federationPosted += body
                            x.sendText(200, """{"saved": true}""")
                        }
                    }
                }
                "GET /api/orders" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (who == null) x.send(401, "error" to "log in") else x.sendText(200, ordersAnswer)
                }
                "GET /api/clients", "POST /api/orders", "POST /api/client/invite", "POST /api/invite" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        x.requestURI.path == "/api/clients" -> x.sendText(200, clients)
                        x.requestURI.path == "/api/invite" -> x.send(200, "link" to "$url/#join=abcdefghjkmnpqrstuvw.12345678")
                        text("name") == "nobody" || text("host") == "nobody" -> x.send(400, "error" to "no such machine: nobody")
                        x.requestURI.path == "/api/orders" -> {
                            orders += "${text("host")} ${text("what")}"
                            x.sendText(200, """{"id": "1", "host": "${text("host")}", "what": "${text("what")}", "state": "waiting"}""")
                        }
                        else -> x.send(200, "command" to "x", "link" to "y", "code" to "control.gate.home/7K2QX-M0PD9")
                    }
                }
                "POST /api/hosts/quince/quiet", "POST /api/hosts/nobody/quiet" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val name = x.requestURI.path.split('/')[3]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        name == "nobody" -> x.send(404, "error" to "No machine nobody.")
                        text("key") !in setOf("disk-plain", "clock", "memory") -> x.send(400, "error" to "That warning cannot be muted.")
                        else -> {
                            val list = quiet.getOrPut(name) { mutableListOf() }
                            if (text("key") !in list) list += text("key")
                            x.sendText(200, """{"quiet": [${list.joinToString(",") { "\"$it\"" }}]}""")
                        }
                    }
                }
                "GET /machines", "POST /machines/rename" -> {
                    // a page's path, as the real one's: without a login it leads to the login page; [old]: with a token too
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (who == null || old) {
                        sentToLogin++
                        x.responseHeaders.add("Location", "/login")
                        x.sendResponseHeaders(303, -1)
                        x.close()
                    } else {
                        if (x.requestMethod == "POST") formsSent += raw
                        val leads = renamedTo.takeIf { x.requestMethod == "POST" }
                        if (leads != null) {
                            x.responseHeaders.add("Location", leads)
                            x.sendResponseHeaders(303, -1)
                            x.close()
                        } else {
                            val said = if (x.requestURI.query.orEmpty().contains("answer=")) answerOnce.also { answerOnce = "" } else ""
                            x.sendText(200, """{"place": {"title": "Machines", "parts": []}, "said": "$said", "here": "/machines", "acts": {}}""")
                        }
                    }
                }
                "GET /devices" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        old || placeDevices == null -> x.sendText(200, "<html>the page</html>")
                        else -> x.sendText(200, placeDevices!!)
                    }
                }
                "GET /api/hosts/desk/luks-password" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    if (who == null) x.send(401, "error" to "who?") else x.sendText(200,
                        """{"place": null, "said": "", "here": "/hosts/desk", "acts": {}, "shown_once": [{"title": "desk: LUKS password", "text": "Typed at its boot.", "code": "made-up-not-a-secret"}]}""")
                }
                "POST /api/act" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        text("do") == "board-image:papaya" -> x.sendText(200,
                            """{"download": "/api/files/papaya-board.img.xz", "name": "papaya-board.img.xz", "size": ${board.size}, "sha256": "${sha256Hex(board)}"}""")
                        text("do") == "device-remove:laptop" ->
                            x.sendText(200, """{"post": "/devices/remove", "fields": {"name": "laptop"}, "confirm": "Remove laptop? It cannot reach the network then."}""")
                        else -> x.send(404, "error" to "the page has no way for that")
                    }
                }
                "POST /devices/remove", "POST /accounts/invite" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    formsSent += raw
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        x.requestURI.path == "/accounts/invite" && raw.contains("uses=0") -> x.send(400, "error" to "Uses: a number from 1 to 99.")
                        x.requestURI.path == "/accounts/invite" -> x.sendText(200,
                            """{"place": {"title": "Accounts", "parts": []}, "said": "Made.", "here": "/accounts", "acts": {}, "shown_once": [{"title": "Invite code", "text": "Give it to the person.", "code": "ABCD-EFGH"}, {"title": "Controller invite", "text": "", "code": "https://x/#join=1", "qr": "<svg/>"}]}""")
                        else -> {
                            x.responseHeaders.add("Location", "/jobs/20261212-1")
                            x.sendResponseHeaders(303, -1)
                            x.close()
                        }
                    }
                }
                "GET /healthz" -> x.sendText(200, """{"ok": true${storeLocked?.let { ", \"locked\": $it" } ?: ""}}""")
                "POST /api/store/open" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old || !storeOpens -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        text("password").isEmpty() -> x.send(400, "error" to "a JSON object: {password}")
                        storeLocked == true && text("password") != pagePassword ->
                            x.send(403, "error" to "the password did not open it (or too many tries: wait ten minutes)")
                        else -> {
                            val was = storeLocked == true
                            storeLocked = false
                            val login = if (emergencyOnly && was) """, "emergency": {"id": "e1", "name": "$emergencyBy", "known": ${emergencyBy.isNotEmpty()}${if (emergencyBy.isEmpty()) ", \"reason\": \"person-missing\"" else ""}}""" else ""
                            x.sendText(200, """{"open": true$login}""")
                        }
                    }
                }
                "POST /api/emergency-logins/e1/name" -> when {
                    text("person").isEmpty() -> x.sendText(409, """{"error": "Say who you are.", "reason": "person-missing"}""")
                    emergencyBy.isNotEmpty() -> x.sendText(409, """{"error": "It has a name already.", "reason": "login-named"}""")
                    else -> { emergencyBy = text("person"); x.sendText(200, """{"logins": []}""") }
                }
                "POST /api/store/recovery" -> {
                    recoveryAsked = raw
                    x.sendText(recoveryAnswer.first, recoveryAnswer.second)
                }
                "POST /api/check" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old || !checks -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        else -> {
                            checked++
                            x.sendText(200, """{"checking": true}""")
                        }
                    }
                }
                "GET /api/home", "GET /api/services" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val page = if (x.requestURI.path == "/api/home") homePage else servicesPage
                    when {
                        old || page == null -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        else -> x.sendText(200, page)
                    }
                }
                "GET /api/machine-table" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        else -> {
                            tableAsked += java.net.URLDecoder.decode((x.requestURI.rawQuery ?: "").substringAfter("q=", ""), Charsets.UTF_8)
                            x.sendText(200, machineTable)
                        }
                    }
                }
                "GET /api/unlock" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        else -> x.sendText(200, kitInside?.let {
                            val kit = buildJsonObject {
                                put("sum", kitSum); put("key", who in unlockKeys)
                                put("ready", kotlinx.serialization.json.JsonArray(emptyList())); put("waits", kotlinx.serialization.json.JsonArray(emptyList()))
                            }
                            JsonObject(Json.parseToJsonElement(unlock).jsonObject + ("kit" to kit)).toString()
                        } ?: unlock)
                    }
                }
                "GET /api/control/where" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        else -> x.sendText(200, buildJsonObject { put("name", "localhost"); put("lan", kotlinx.serialization.json.JsonArray(controlLan.map { JsonPrimitive(it) })); networkName?.let { put("network", it); put("node", "papaya.home") } }.toString())
                    }
                }
                "GET /api/unlock/kit" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val inside = kitInside
                    when {
                        old || inside == null -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        else -> {
                            val key = controllers.getValue(who)
                            val out = ByteArrayOutputStream()
                            val to = if (key.startsWith("age1pq1")) MlKem768X25519Recipient.decode(key) else X25519Recipient.decode(key)
                            Age.encryptStream(listOf(to), ByteArrayInputStream(inside.toByteArray()), out, false)
                            x.sendText(200, buildJsonObject { put("kit", Base64.getEncoder().encodeToString(out.toByteArray())); put("sum", kitSum) }.toString())
                        }
                    }
                }
                "POST /api/unlock/key" -> {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val public = (body["public"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        public != null && !Regex("ssh-ed25519 [A-Za-z0-9+/]{60,80}={0,2}").matches(public) -> x.send(400, "error" to "not an Ed25519 SSH public key")
                        else -> {
                            if (public == null) unlockKeys.remove(who) else unlockKeys[who] = public
                            x.send(200, "job" to "boot-keys-1")
                        }
                    }
                }
                "GET /api/registry" -> if (old) x.send(404, "error" to "not found") else x.sendText(200, registry)
                "GET /.well-known/kiwi" -> {
                    val to = lead
                    if (to == null) {
                        x.send(404, "error" to "not found")
                    } else {
                        x.responseHeaders.add("Location", to)
                        x.sendResponseHeaders(302, -1)
                        x.close()
                    }
                }
                else -> if (x.requestURI.path == "/api/desktops/annas-laptop/install") {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "PUT" && (body["keymap"] as? JsonPrimitive)?.content == "xx" -> x.sendText(400, """{"error": "Which keyboard?", "wrong": {"keymap": "Which keyboard?"}}""")
                        else -> {
                            if (x.requestMethod == "PUT") desktopPuts += body
                            x.sendText(200, desktopInstall)
                        }
                    }
                } else if (x.requestURI.path in setOf("/api/control/password", "/api/sshca", "/api/sshca/sign", "/api/store/close")) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val ca = """{"made": $sshCaMade, "fingerprint": "${if (sshCaMade) "SHA256:abc" else ""}"}"""
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        x.requestURI.path == "/api/control/password" -> when {
                            text("old") != controlPassword -> x.send(400, "error" to "the current password is not right")
                            text("new") != text("again") -> x.send(400, "error" to "the two new passwords are not the same")
                            else -> { controlPassword = text("new"); x.sendText(200, """{"changed": true}""") }
                        }
                        x.requestURI.path == "/api/sshca" && x.requestMethod == "GET" -> x.sendText(200, ca)
                        x.requestURI.path == "/api/sshca/sign" -> when {
                            !sshCaMade -> x.send(409, "error" to "the network has no SSH CA yet: create it first")
                            !text("public_key").startsWith("ssh-ed25519 ") -> x.send(400, "error" to "not a public SSH key")
                            else -> x.sendText(200, """{"certificate": "ssh-ed25519-cert-v01@openssh.com AAAAcert admin", "days": ${text("days")}}""")
                        }
                        else -> { storeClosed = true; x.sendText(200, """{"closed": true}""") }
                    }
                } else if (x.requestURI.path == "/api/timeline" || x.requestURI.path.matches(Regex("/api/machines/[^/]+/history"))) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val show = x.requestURI.query.orEmpty().substringAfter("show=", "all")
                    val machine = x.requestURI.path.removePrefix("/api/machines/").substringBefore("/history").takeIf { x.requestURI.path.endsWith("/history") }
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        machine != null && machine != "papaya" -> x.send(404, "error" to "no such machine")
                        else -> x.sendText(
                            200,
                            """{"show": "$show", "filters": [["all", "All"], ["changes", "Changes"], ["backups", "Backups"], ["problems", "Problems"]],
                               "days": [{"day": "Today", "items": [{"what": "Apply", "detail": "", "job": "20261208-1", "state": "failed", "badge": "failed",
                                 "clock": "10:02", "who": "owner", "hosts": ["papaya"], "time": "2026-12-08T10:02:00"}]}]""" +
                                (if (machine != null) """, "own_answered": false}""" else "}"),
                        )
                    }
                } else if (x.requestURI.path == "/api/store/move" || x.requestURI.path.startsWith("/api/store/move/")) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val rest = x.requestURI.path.removePrefix("/api/store/move").removePrefix("/")
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        // kiwi-server's keys_move_begin: an id asked before is refused, nothing changes
                        rest.isEmpty() && text("id") in rekeys -> x.send(409, "error" to "this rekey was asked before (${rekeys[text("id")]?.first}): nothing changed")
                        rest.isEmpty() && text("password") != controlPassword -> {
                            rekeys[text("id")] = "failed" to emptyList()
                            x.send(400, "error" to "the password is not right: nothing changed")
                        }
                        rest.isEmpty() -> {
                            rekeyAsked = body
                            val dropped = controllers.keys.filter { it != who }
                            controllers.keys.retainAll(setOf(who))
                            controllers[who] = text("key")
                            combined = true
                            tokens.clear()          // the logins from before are over
                            rekeys[text("id")] = "done" to dropped
                            if (rekeyAnswerLost) x.send(502, "error" to "bad gateway") else x.sendText(200, """{"dropped": [${dropped.joinToString { "\"$it\"" }}]}""")
                        }
                        else -> {
                            val id = rest.removeSuffix("/cancel")
                            val seen = rekeys[id] ?: if (rest.endsWith("/cancel")) ("cancelled" to emptyList<String>()).also { rekeys[id] = it } else null
                            if (seen == null) {
                                x.send(404, "error" to "unknown")
                            } else {
                                x.sendText(200, """{"state": "${seen.first}", "dropped": [${seen.second.joinToString { "\"$it\"" }}]}""")
                            }
                        }
                    }
                } else if (x.requestURI.path.matches(Regex("/api/(hosters/netcup/login|setup/hoster)/[^/]+"))) {
                    // as kiwi-server's: the answer never says the handle, and a person takes a while to sign in
                    if (!x.requestURI.path.endsWith("/h1")) {
                        x.send(404, "error" to "no such sign-in")
                    } else if (hosterWaits > 0) {
                        hosterWaits--
                        x.sendText(200, """{"provider": "netcup", "state": "signing-in", "url": "", "user_code": "ABCD-1234", "error": "", "servers": []}""")
                    } else {
                        x.sendText(200, """{"provider": "netcup", "state": "listed", "url": "", "user_code": "", "error": "", "servers": [{"id": "v1", "name": "v2202612", "address": "188.68.1.2"}]}""")
                    }
                } else if (x.requestURI.path == "/api/files/papaya-board.img.xz") {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val from = (x.requestHeaders.getFirst("Range") ?: "").removePrefix("bytes=").removeSuffix("-").toIntOrNull() ?: 0
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        board.isEmpty() -> x.send(404, "error" to "no such file")
                        from >= board.size -> { x.sendResponseHeaders(416, -1); x.close() }
                        else -> {
                            x.responseHeaders.add("X-Content-SHA256", sha256Hex(board))
                            x.sendResponseHeaders(if (from > 0) 206 else 200, (board.size - from).toLong())
                            val end = if (boardBreaksAt in (from + 1) until board.size) boardBreaksAt.also { boardBreaksAt = -1 } else board.size
                            // a break: fewer bytes than said, and the connection gone
                            runCatching { x.responseBody.use { it.write(board, from, end - from) } }
                        }
                    }
                } else if (x.requestURI.path == "/api/machines/papaya/media") {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val sum = sha256Hex(media)
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "POST" -> x.sendText(200, """{"job": "20261208-130100-cd34", "media": {"state": "building"}}""")
                        (x.requestURI.query ?: "").contains("info=1") ->
                            x.sendText(200, """{"state": "ready", "size": ${media.size}, "kind": "iso", "file": "/media/papaya/papaya.iso", "sha256": "$sum", "url": "/api/machines/papaya/media"}""")
                        else -> {
                            val from = (x.requestHeaders.getFirst("Range") ?: "").removePrefix("bytes=").removeSuffix("-").toIntOrNull()
                            x.responseHeaders.add("X-Content-SHA256", sum)
                            if (from != null && from < media.size) {
                                x.sendResponseHeaders(206, (media.size - from).toLong())
                                x.responseBody.use { it.write(media, from, media.size - from) }
                            } else {
                                x.sendResponseHeaders(200, media.size.toLong())
                                val half = if (mediaHeld != null) media.size / 2 else 0
                                runCatching {
                                    x.responseBody.use {
                                        it.write(media, 0, half)
                                        it.flush()
                                        mediaHeld?.await(20, java.util.concurrent.TimeUnit.SECONDS)
                                        it.write(media, half, media.size - half)
                                    }
                                }
                            }
                        }
                    }
                } else if (x.requestURI.path.startsWith("/api/invites/") && x.requestMethod == "DELETE") {
                    val id = x.requestURI.path.removePrefix("/api/invites/")
                    val before = invitesOut.size
                    invitesOut.removeAll { it.contains("\"id\": \"$id\"") }
                    if (invitesOut.size == before) x.send(404, "error" to "no such invite") else x.sendText(200, """{"withdrawn": "$id", "invites": [${invitesOut.joinToString()}]}""")
                } else if (x.requestURI.path.matches(Regex("/api/hosts/[^/]+/(move|keep-ready)"))) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val host = x.requestURI.path.split('/')[3]
                    val q = (x.requestURI.query ?: "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
                    val common = """"targets": ["sorbet"], "standby": [{"part": "vault", "ready_on": "sorbet", "age": 30}, {"part": "media", "ready_on": "sorbet", "age": null}]"""
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        host != "papaya" -> x.send(404, "error" to "there is no machine called $host")
                        x.requestMethod == "POST" -> {
                            val id = "20261208-1200%02d-k%d".format(jobs.size, jobs.size)
                            jobs[id] = FakeJob("keep-ready", listOf(host, text("to")), module = text("part"))
                            x.send(200, "job" to id)
                        }
                        q["part"].isNullOrEmpty() -> x.sendText(200, """{"parts": ["cloud", "vault"], $common}""")
                        q["to"] != "sorbet" -> x.sendText(200, """{"part": "${q["part"]}", "name": "", "steps": [], "notes": [], "stops": ["${q["to"]} is no machine of its kind"], $common}""")
                        else -> x.sendText(
                            200,
                            """{"part": "${q["part"]}", "name": "cloud.papaya.home", "steps": ["${q["part"]} stops on papaya", "${if (q["gone"] == "1") "its newest backup goes to sorbet" else "its data goes to sorbet"}"],
                               "notes": ["the name stays"], "stops": [], $common}""",
                        )
                    }
                } else if (x.requestURI.path.matches(Regex("/api/machines/[^/]+/netboot"))) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val host = x.requestURI.path.split('/')[3]
                    val now = netboot[host] ?: """{"state": "none", "until": null, "node": "sorbet", "mac": "52:54:00:12:34:56", "why": null, "at": null, "job": null, "can": true, "cant_why": null}"""
                    val st = Json.parseToJsonElement(now) as JsonObject
                    fun newJob(module: String, at: String): String {
                        val id = "20261209-0900%02d-e%d".format(jobs.size, jobs.size)
                        jobs[id] = FakeJob("netboot", listOf(host), at = at, module = module)
                        return id
                    }
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        host !in setOf("papaya", "sorbet") -> x.send(404, "error" to "there is no machine called $host")
                        x.requestMethod == "GET" -> x.sendText(200, now)
                        x.requestMethod == "POST" -> {
                            netbootPosted += body.toString()
                            if ((st["can"] as? JsonPrimitive)?.content != "true") {
                                x.send(409, "error" to ((st["cant_why"] as? JsonPrimitive)?.content ?: "it cannot"))
                            } else {
                                val restart = text("restart") == "true"
                                val id = newJob(if (restart) "restart" else "", "24")
                                netboot[host] = """{"state": "waiting", "until": null, "node": "sorbet", "why": null, "job": "$id", "can": true, "cant_why": null}"""
                                x.send(200, "job" to id)
                            }
                        }
                        x.requestMethod == "DELETE" -> {
                            if ((st["state"] as? JsonPrimitive)?.content !in setOf("waiting", "held")) {
                                x.send(409, "error" to "$host waits for no reinstall over the network")
                            } else {
                                netboot.remove(host)
                                x.send(200, "job" to newJob("cancel", ""))
                            }
                        }
                        else -> x.send(405, "error" to "no")
                    }
                } else if (x.requestURI.path.matches(Regex("/api/hosts/[^/]+/firmware"))) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val host = x.requestURI.path.split('/')[3]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        host !in setOf("papaya", "sorbet") -> x.send(404, "error" to "there is no machine called $host")
                        else -> x.sendText(200, """{"host": "$host", "firmware": ${firmware[host] ?: "null"}}""")
                    }
                } else if (x.requestURI.path == "/api/controllers" || x.requestURI.path.startsWith("/api/controllers/")) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val name = x.requestURI.path.removePrefix("/api/controllers").removePrefix("/")
                    fun rows() = buildJsonObject {
                        put(
                            "controllers",
                            kotlinx.serialization.json.JsonArray(
                                ((if (controllersOwn) emptyList() else listOf("control", "recovery")) + controllers.keys).map { n ->
                                    buildJsonObject {
                                        put("name", n)
                                        put("words", mapOf("control" to "this machine (your password)", "recovery" to "your recovery key, on paper")[n] ?: "")
                                        put("me", n == who)
                                        put("removable", n !in setOf("control", "recovery") && n != who)
                                    }
                                },
                            ),
                        )
                        if (controllersOwn && name.isEmpty()) put("own", true)
                        if (name.isEmpty()) keysLeft?.let { put("unlock_keys_left", Json.parseToJsonElement(it)) }
                        if (name.isNotEmpty()) removeWarning?.let { put("warning", it) }
                        if (name.isNotEmpty()) put("removed", name) else if (!controllersOwn) rotation?.let { put("rotation", Json.parseToJsonElement(it)) }
                    }.toString()
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "who?")
                        x.requestMethod == "GET" && name.isEmpty() -> x.sendText(200, rows())
                        x.requestMethod == "DELETE" && removeLost != null -> { if (removeLost == true) controllers.remove(name); x.close() }
                        x.requestMethod == "DELETE" && removeRefused != null -> x.sendText(403, removeRefused!!)
                        x.requestMethod != "DELETE" || name.isEmpty() -> x.sendText(405, """{"detail": "Method Not Allowed"}""")
                        name !in controllers && name !in setOf("control", "recovery") -> x.send(404, "error" to "there is no computer called $name")
                        name == who -> x.send(409, "error" to "that is the computer asking: remove it from another one")
                        name in setOf("control", "recovery") -> x.send(400, "error" to "$name is not removed here")
                        else -> {
                            controllers.remove(name)
                            x.sendText(200, rows())
                        }
                    }
                } else if (x.requestURI.path.matches(Regex("/api/hosts/[^/]+/snapshots"))) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    when {
                        old -> x.sendText(404, """{"detail": "Not Found"}""")
                        who == null -> x.send(401, "error" to "log in")
                        x.requestURI.path != "/api/hosts/papaya/snapshots" -> x.send(404, "error" to "no such machine")
                        else -> x.sendText(200, snapshots)
                    }
                } else if (x.requestURI.path.startsWith("/api/jobs/")) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val rest = x.requestURI.path.removePrefix("/api/jobs/")
                    val job = jobs[rest.removeSuffix("/log").removeSuffix("/stop").removeSuffix("/again")]
                    val offset = (x.requestURI.query ?: "").substringAfter("offset=", "0").substringBefore('&').toIntOrNull() ?: 0
                    when {
                        who == null -> x.send(401, "error" to "log in")
                        job == null -> x.send(404, "error" to "no such job")
                        rest.endsWith("/stop") && x.requestMethod == "POST" -> {
                            val running = job.state == "running" || job.state == "waiting"
                            if (running) job.state = "stopped"
                            x.sendText(200, """{"stopped": $running}""")
                        }
                        // the job again as it was asked (kiwi-server 2.411)
                        rest.endsWith("/again") -> {
                            val what = job.retry?.let { Json.parseToJsonElement(it) as? JsonObject }
                            val skip = (body["skip"] as? JsonPrimitive)?.content == "true"
                            val on = (what?.get(if (skip) "skip" else "hosts") as? kotlinx.serialization.json.JsonArray).orEmpty().map { (it as JsonPrimitive).content }
                            if (on.isEmpty()) {
                                x.send(400, "error" to if (skip) "no machine is left to go on with" else "it went through")
                            } else {
                                val next = "20261220-1100%02d-a1b2c%d".format(jobs.size, jobs.size)
                                jobs[next] = FakeJob(job.action, on, at = job.at, module = job.module)
                                x.send(200, "job" to next)
                            }
                        }
                        rest.endsWith("/log") && (x.requestURI.query ?: "").contains("text=1") -> {
                            val show = (x.requestURI.query ?: "").substringAfter("show=", "all").substringBefore('&')
                            val raw = job.log.lines().filter { show != "errors" || "fatal" in it || "failed" in it }.joinToString("\n").toByteArray()
                            x.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
                            x.sendResponseHeaders(200, raw.size.toLong())
                            x.responseBody.use { it.write(raw) }
                        }
                        rest.endsWith("/log") -> x.sendText(
                            200,
                            JsonObject(
                                mapOf(
                                    "text" to JsonPrimitive(job.log.substring(offset.coerceAtMost(job.log.length))),
                                    "offset" to JsonPrimitive(job.log.length),
                                    "state" to JsonPrimitive(job.state),
                                    "waits" to JsonPrimitive(job.waits),
                                ),
                            ).toString(),
                        )
                        else -> x.sendText(
                            200,
                            JsonObject(
                                mapOf(
                                    "id" to JsonPrimitive(rest), "action" to JsonPrimitive(job.action),
                                    "hosts" to kotlinx.serialization.json.JsonArray(job.hosts.map { JsonPrimitive(it) }),
                                    "user" to JsonPrimitive(who), "state" to JsonPrimitive(job.state),
                                    "restarts_control" to JsonPrimitive(job.restartsControl), "waits" to JsonPrimitive(job.waits),
                                ) + (job.summary?.let { mapOf("summary" to Json.parseToJsonElement(it)) } ?: emptyMap()) +
                                    (job.said?.let { mapOf("said" to JsonPrimitive(it)) } ?: emptyMap()) +
                                    (if (job.goesOn) mapOf("goes_on" to JsonPrimitive(true)) else emptyMap()) +
                                    (job.error?.let { mapOf("error" to JsonPrimitive(it)) } ?: emptyMap()) +
                                    (if (job.hostKeys.isEmpty()) emptyMap() else mapOf("reason" to JsonPrimitive("host-key-new"), "fingerprints" to kotlinx.serialization.json.JsonArray(job.hostKeys.map { JsonPrimitive(it) }))) +
                                    (job.retry?.let { mapOf("retry" to Json.parseToJsonElement(it)) } ?: emptyMap()),
                            ).toString(),
                        )
                    }
                } else if (x.requestURI.path.startsWith("/api/devices/") && x.requestURI.path.endsWith("/seen")) {
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    val name = x.requestURI.path.removePrefix("/api/devices/").removeSuffix("/seen")
                    val at = seen[name]
                    when {
                        who == null -> x.send(401, "error" to "who?")
                        old || at == null -> x.sendText(404, """{"detail": "Not Found"}""")
                        else -> x.sendText(200, """{"name": "$name", "seen": $at, "masters": {"crumble": $at}}""")
                    }
                } else {
                    val device = x.requestURI.path.removePrefix("/api/devices/")
                    val who = tokens[(x.requestHeaders.getFirst("Authorization") ?: "").removePrefix("Bearer ")]
                    fun info(name: String) = x.sendText(
                        200,
                        JsonObject(
                            mapOf(
                                "name" to JsonPrimitive(name),
                                "config" to JsonPrimitive(devices.getValue(name)),
                                "split" to JsonPrimitive(devices.getValue(name) == deviceConfig),
                                "sum" to JsonPrimitive(sha256Hex(devices.getValue(name).toByteArray()).take(16)),
                                "vpn_next" to Json.parseToJsonElement(vpnNext),
                            ) + Json.parseToJsonElement(vpnOne).jsonObject,
                        ).toString(),
                    )
                    when {
                        device == x.requestURI.path -> x.send(404, "error" to "not found")
                        // before the app carried the VPN a device could only be removed by its name
                        x.requestMethod != "DELETE" && !devicesByName -> x.sendText(405, """{"detail": "Method Not Allowed"}""")
                        who == null -> x.send(401, "error" to "who?")
                        device !in devices -> x.send(404, "error" to "there is no device called $device")
                        x.requestMethod == "DELETE" -> x.send(200, "removed" to device).also { devices.remove(device) }
                        x.requestMethod == "GET" -> info(device)
                        x.requestMethod == "PUT" && (body["split"] as? JsonPrimitive)?.isString == false -> {
                            devices[device] = if (body["split"].toString() == "true") deviceConfig else deviceConfigFull
                            info(device)
                        }
                        else -> x.send(400, "error" to "a JSON object: {split: true or false}")
                    }
                }
            }
        }
        server.start()
    }

    /** An invite link as the page's "Add a computer" makes it. */
    fun newInvite(): String {
        val code = "abcdefghjkmnpqrstuvw.${sha256Hex(ca.pem.toByteArray()).take(32)}"
        invite = code
        return "$url/#join=$code"
    }

    /** Serve with another certificate from now on (a rotation of the CA): connections made after this. */
    fun serveWith(tls: SSLContext) {
        switching.now = tls
    }

    override fun close() = server.stop(0)

    private fun HttpExchange.send(status: Int, vararg pairs: Pair<String, String>) =
        sendText(status, JsonObject(pairs.associate { (k, v) -> k to JsonPrimitive(v) }).toString())

    private fun HttpExchange.sendText(status: Int, text: String) {
        val raw = text.toByteArray()
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(status, raw.size.toLong())
        responseBody.use { it.write(raw) }
    }
}

/** An SSLContext that hands every new connection to the one it holds [now]. */
private class Switching(@Volatile var now: SSLContext) : javax.net.ssl.SSLContextSpi() {
    override fun engineInit(km: Array<out javax.net.ssl.KeyManager>?, tm: Array<out javax.net.ssl.TrustManager>?, sr: java.security.SecureRandom?) = Unit
    override fun engineGetSocketFactory(): javax.net.ssl.SSLSocketFactory = now.socketFactory
    override fun engineGetServerSocketFactory(): javax.net.ssl.SSLServerSocketFactory = now.serverSocketFactory
    override fun engineCreateSSLEngine(): javax.net.ssl.SSLEngine = now.createSSLEngine()
    override fun engineCreateSSLEngine(host: String?, port: Int): javax.net.ssl.SSLEngine = now.createSSLEngine(host, port)
    override fun engineGetServerSessionContext(): javax.net.ssl.SSLSessionContext = now.serverSessionContext
    override fun engineGetClientSessionContext(): javax.net.ssl.SSLSessionContext = now.clientSessionContext
    override fun engineGetDefaultSSLParameters(): javax.net.ssl.SSLParameters = now.defaultSSLParameters
    override fun engineGetSupportedSSLParameters(): javax.net.ssl.SSLParameters = now.supportedSSLParameters
}
