package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.UnknownHostException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.security.cert.CertPathValidator
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.X509TrustManager

/**
 * What the control node answered: the HTTP status and the JSON object (empty when it sent none).
 * [location] is where a redirect leads; it is never followed by itself.
 */
class Answer(val status: Int, val json: JsonObject, val location: String? = null, val retryAfter: Long? = null) {
    fun text(key: String): String? = (json[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}

/** What came to [ControlApi.signed]: nothing of it counts before [signature] was checked. */
class Signed(val status: Int, val body: ByteArray = ByteArray(0), val signature: String = "", val retryAfter: Long? = null)

/**
 * HTTPS to the control node. With [caPem] the certificate is checked against the fleet's CA and
 * nothing else; without it nothing is checked, which is only for fetching the CA itself (the
 * invite's code says whether it is the right one). [lookup] finds the address of its name.
 */
class ControlApi(
    url: String,
    private val caPem: String?,
    @Volatile var token: String? = null,
    lookup: Lookup = Lookup(),
    pin: ByteArray? = null,
    /** Sockets of one network (on Android: the Wi-Fi's, for a look around it past a VPN), else the phone's default. */
    sockets: javax.net.SocketFactory? = null,
) {
    /** Where the control node is asked: the other of the network's two names, once its spare took over ([Spare]). */
    @Volatile
    var base: String = url.trimEnd('/')
        private set

    /** The control page's address as the last login said it; null from an older control node. */
    @Volatile
    var page: String? = null

    /** Ask at [url] from now on: the control node was found there. */
    fun at(url: String) {
        base = url.trimEnd('/')
    }

    /**
     * A new token, where this login can get one by itself (the controller key it was opened with, in memory):
     * a token lasts ten minutes and a restart of the control node ends them all; then the request is sent
     * once more with the new one, and the owner sees nothing of it.
     */
    @Volatile
    var renew: (() -> String?)? = null
    private val renewing = Any()
    /** The fleet's CA as this connection trusts it, where it is checked against one: [trust] changes it. */
    private val fleet: FleetTrust? = try {
        if (pin == null && caPem != null) FleetTrust(caPem) else null
    } catch (e: Exception) {
        throw KiwiException(Problem.NotAControlNode, e)
    }
    private val client: OkHttpClient = try {
        // a first machine's own certificate is known by its SHA-256 ([pin]), from its screen's QR code
        val trust = if (pin != null) PinnedTrust(pin) else fleet ?: Anyone
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }.socketFactory
        shared.newBuilder()
            .apply { (sockets ?: lookup.beside.sockets)?.let { socketFactory(it) } }
            .dns(lookup)
            .sslSocketFactory(tls, trust)
            .authenticator { _, response -> again(response) }
            .addInterceptor(::busy)
            .addInterceptor(::asItWas)
            .apply { if (pin == null && caPem != null) addInterceptor(::whereItIs) }
            .addNetworkInterceptor(::tokenRefused)
            // a pinned certificate is the very one its screen named, whatever name or address it is reached by
            .apply { if (caPem == null || pin != null) hostnameVerifier { _, _ -> true } }
            .build()
    } catch (e: Exception) {
        // what was shown as the CA is no certificate
        throw KiwiException(Problem.NotAControlNode, e)
    }

    /**
     * A page's path asked with a token that has ended (ten minutes, a restart of the control node) is sent to the login page,
     * where an `/api/` one is told 401. The same thing for Kiwi: a new token is got and it is asked again ([again]).
     */
    private fun tokenRefused(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val answer = chain.proceed(chain.request())
        if (renew == null || answer.code !in 300..399 || chain.request().header("Authorization") == null) return answer
        if (answer.header("Location")?.substringBefore('?') != "/login") return answer
        return answer.newBuilder().code(401).header(TO_LOGIN, answer.code.toString()).build()
    }

    /** Sent to the login page with a new token too: a control node whose pages take no token at all, so its answer as it was. */
    private fun asItWas(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val answer = chain.proceed(chain.request())
        val was = answer.header(TO_LOGIN)?.toIntOrNull() ?: return answer
        return if (answer.code == 401 && answer.priorResponse != null) answer.newBuilder().code(was).build() else answer
    }

    /**
     * Every request, at the one place: a control node that was replaced by its spare refuses it (409 `not-in-charge`, and
     * nothing was done) and says where the control node is. It is sent there once, and all that follows goes there too.
     */
    private fun whereItIs(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val answer = chain.proceed(request)
        if (answer.code != 409 || request.body?.isOneShot() == true) return answer
        // where this one was asked: another may have been sent on meanwhile
        val asked = request.url.toString()
        val from = asked.removeSuffix(request.url.encodedPath + request.url.encodedQuery?.let { "?$it" }.orEmpty())
        val to = Spare.sentTo(from, answer.peekBody(DOOR_PAGE).string()) ?: return answer
        answer.close()
        at(to)
        return chain.proceed(request.newBuilder().url(to + asked.removePrefix(from)).build())
    }

    /**
     * Throws where the web server before the control page refused by the address asked from: the page
     * kiwi-server 2.366 gives it (its `kiwi` mark), or nginx's own 403 page (older, and where names are open to the
     * Internet). Everything the control page itself answers is something else, JSON for what the app asks.
     */
    private fun pastTheDoor(response: okhttp3.Response) {
        // both machines say so: neither can be asked now (the names change places in a moment)
        if (response.code == 409 && Spare.refused(response.peekBody(DOOR_PAGE).string())) throw KiwiException(Problem.NotInCharge)
        if (response.code < 400) return
        val page = response.peekBody(DOOR_PAGE).string()
        // what this phone's role may not do is no ended login: told apart here, once, for every question Kiwi asks
        val said = runCatching { Json.parseToJsonElement(page).jsonObject }.getOrNull()
        // closed is neither: nobody's role is known then, and no login ended. kiwi-server after 2.450.0 says it by this field, whatever the
        // code (400, 403, 409, 423, 503) and the words beside it. Not where the store is being opened: that answer is about the opening.
        val opening = response.request.url.encodedPath == "/api/store/open"
        if (!opening && (said?.get("closed") as? JsonPrimitive)?.booleanOrNull == true) throw KiwiException(Problem.StoreClosed)
        if (response.code != 403) return
        if (said?.text("error") == "role") throw KiwiException(if (said.text("needs") == "operator") Problem.OperatorOnly else Problem.AdminOnly)
        // (kiwi-modules 0.181.0 alone has the page without its mark: known by its title)
        if (DOOR_MARK in page || "<center>nginx</center>" in page || "<title>Opens on the VPN only</title>" in page) throw KiwiException(Problem.VpnOnly)
    }

    /**
     * The control node's "a job is running" (kiwi-server 1276: 503, `busy`, Retry-After, said at once with nothing done):
     * asked again after the time it names, for [busyMostMs] at most; then its own sentence stands.
     */
    private fun busy(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val until = System.currentTimeMillis() + busyMostMs
        var answer = chain.proceed(chain.request())
        while (answer.code == 503 && chain.request().body?.isOneShot() != true) {
            val wait = answer.header("Retry-After")?.toLongOrNull() ?: return answer
            val said = runCatching { Json.parseToJsonElement(answer.peekBody(DOOR_PAGE).string()).jsonObject }.getOrNull()
            if ((said?.get("busy") as? JsonPrimitive)?.booleanOrNull != true) return answer
            val ms = wait.coerceIn(1, 10) * 1000
            if (System.currentTimeMillis() + ms > until) return answer
            answer.close()
            try {
                Thread.sleep(ms)
            } catch (e: InterruptedException) {
                throw java.io.InterruptedIOException("busy")
            }
            answer = chain.proceed(chain.request())
        }
        return answer
    }

    /**
     * Throws where the web server answered for a control page that is not up (it starts): a gateway's 502, 503 or
     * 504 without the page's own words ([error]). It says nothing of this phone or its login.
     */
    private fun up(code: Int, error: String?) {
        // ("starting": it asks first whether its spare took over meanwhile)
        if (code in 502..504 && (error == null || error == "starting")) throw KiwiException(Problem.NoAnswer)
    }

    /** The time [response] was sent at, where its certificate was checked against the network's CA: the phone's clock is measured by it. */
    private fun clock(response: okhttp3.Response) {
        // (a first machine's is not asked: it may not have its time yet)
        if (fleet != null) response.headers.getDate("Date")?.let { PhoneClock.heard(it.time) }
    }

    /**
     * Whether the control page answers at all, whatever it says: it is given [seconds] once it is reached, 3 to be reached.
     * Little patience by default; more tells a slow one from a silent one.
     */
    fun answers(seconds: Long = 5): Boolean = try {
        client.newBuilder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(seconds, TimeUnit.SECONDS).callTimeout(seconds + 3, TimeUnit.SECONDS).build()
            .newCall(Request.Builder().url(base + "/healthz").build()).execute().use { it.code !in 502..504 }
    } catch (e: SSLException) {
        // it is there, with another certificate: the login says what is wrong
        true
    } catch (e: IOException) {
        false
    }

    /**
     * For what is sent once and never a second time: a connection of its own. One kept from before may be closed by the
     * other side in that very moment, or lead over a network the phone has left, and then what was sent is neither
     * done nor known to be ("unexpected end of stream" where a setting was saved, 22 Dec 2026).
     */
    private val sender: OkHttpClient by lazy {
        client.newBuilder().retryOnConnectionFailure(false).connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.MILLISECONDS)).build()
    }

    /** New connections from now on: the ones open still go the way the phone went before its VPN came up. */
    fun afresh() = client.connectionPool.evictAll()

    /** [response] refused the token it carried: the request with a new one, or null (it stays refused). */
    private fun again(response: okhttp3.Response): Request? {
        val get = renew ?: return null
        if (response.priorResponse != null) return null
        val sent = response.request.header("Authorization")?.removePrefix("Bearer ") ?: return null
        val fresh = synchronized(renewing) {
            // another request got one meanwhile: that one
            if (token != null && token != sent) {
                token
            } else {
                try {
                    get()?.also { token = it }
                } catch (e: KiwiException) {
                    // only the control node's own no ends a login; anything else (it restarts, it is busy) says nothing of
                    // it: the request failed so, and is asked again later
                    if (e.problem !in ENDED) throw Unanswered(e)
                    null
                } catch (e: Exception) {
                    null
                }
            }
        } ?: return null
        return response.request.newBuilder().header("Authorization", "Bearer $fresh").build()
    }

    /**
     * Trust [caPem] from now on (the network's CA bundle as a rotation changes it), for the
     * connections made after this. Nothing changes where a first machine's certificate is pinned.
     */
    /**
     * The cross certificates seen on this connection's checked chains: by them a CA trusted now
     * vouches for a rotation's new CA. Empty where nothing is checked against a CA.
     */
    fun vouched(): List<X509Certificate> = fleet?.vouched().orEmpty()

    fun trust(caPem: String) {
        try {
            fleet?.use(caPem)
        } catch (e: Exception) {
            throw KiwiException(Problem.NotTrusted, e)
        }
    }

    /** The SHA-256 of the certificate the server shows (its DER), for comparing with a first machine's screen. */
    fun certificateSha256(): ByteArray {
        val url = try {
            java.net.URI(base)
        } catch (e: Exception) {
            throw KiwiException(Problem.NotAStarter, e)
        }
        val host = url.host ?: throw KiwiException(Problem.NotAStarter)
        val port = if (url.port > 0) url.port else 443
        try {
            val address = client.dns.lookup(host).first()
            java.net.Socket().use { plain ->
                plain.connect(java.net.InetSocketAddress(address, port), 15_000)
                (client.sslSocketFactory.createSocket(plain, host, port, false) as javax.net.ssl.SSLSocket).use { tls ->
                    tls.soTimeout = 15_000
                    tls.startHandshake()
                    val leaf = tls.session.peerCertificates.firstOrNull() ?: throw KiwiException(Problem.NotAStarter)
                    return java.security.MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                }
            }
        } catch (e: IOException) {
            throw told(e)
        }
    }

    /** Whoever answers here has a certificate of the network's CA, over TLS: the least for a secret of this phone. */
    val proven: Boolean get() = fleet != null && base.startsWith("https://")

    /** A body that goes out once, whatever the answer: not again after a wait, to the spare control node, or with a new token ([single]). */
    private fun single(body: String) = object : okhttp3.RequestBody() {
        private val bytes = body.toByteArray()
        override fun contentType() = JSON
        override fun contentLength() = bytes.size.toLong()
        override fun isOneShot() = true
        override fun writeTo(sink: okio.BufferedSink) { sink.write(bytes) }
    }

    /** [single]: sent this one time and never by itself again, for what holds this phone's own key; only where it is [proven] who answers. */
    fun call(method: String, path: String, body: JsonObject? = null, readSeconds: Long? = null, once: Boolean = method != "GET", single: Boolean = false): Answer {
        if (single && !proven) throw KiwiException(Problem.NotTrusted)
        val request = try {
            Request.Builder()
                .url(base + path)
                .header("Accept", "application/json")
                .header(OWN, OWN_SCREENS).header(CAN, CAN_DRAW)
                .apply { token?.let { header("Authorization", "Bearer $it") } }
                .method(method, body?.toString()?.let { if (single) single(it) else it.toRequestBody(JSON) } ?: if (method == "GET") null else EMPTY)
                .build()
        } catch (e: IllegalArgumentException) {
            throw KiwiException(Problem.NoAnswer, e)
        }
        try {
            // [once]: never sent a second time by the client on a broken connection (the control node would take it twice)
            (if (once || single) sender else client).let { c -> readSeconds?.let { c.newBuilder().readTimeout(it, TimeUnit.SECONDS).build() } ?: c }
                .newCall(request).execute().use { response ->
                clock(response)
                pastTheDoor(response)
                val json = try {
                    // an answer is a few KB, a registry some hundred: a body that does not end is not read to its end
                    val source = response.body.source()
                    if (source.request(MOST_READ + 1)) throw KiwiException(Problem.BadAnswer)
                    Json.parseToJsonElement(source.buffer.readUtf8()).jsonObject
                } catch (e: KiwiException) {
                    throw e
                } catch (e: Exception) {
                    JsonObject(emptyMap())
                }
                return Answer(response.code, json, response.header("Location"), response.header("Retry-After")?.toLongOrNull()).also { up(it.status, it.text("error")) }
            }
        } catch (e: IOException) {
            throw told(e)
        }
    }

    /**
     * A form sent as the control page's own form is (`application/x-www-form-urlencoded`), with this
     * controller's token instead of the page's login: a field may come more than once (a switch of
     * several). Never sent twice on a broken connection. The answer is the page's: a redirect
     * ([Answer.location]: a job or the next place) or a page with what went wrong.
     */
    fun form(path: String, fields: List<Pair<String, String>>, readSeconds: Long? = null, begun: (cancel: () -> Unit) -> Unit = {}): Answer {
        val body = okhttp3.FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        val request = try {
            Request.Builder()
                .url(base + path)
                .header("Accept", "application/json")
                // (the form that comes back after a refusal is a place too)
                .header(OWN, OWN_SCREENS).header(CAN, CAN_DRAW)
                .apply { token?.let { header("Authorization", "Bearer $it") } }
                .post(body)
                .build()
        } catch (e: IllegalArgumentException) {
            throw KiwiException(Problem.NoAnswer, e)
        }
        val call = (readSeconds?.let { sender.newBuilder().readTimeout(it, TimeUnit.SECONDS).build() } ?: sender).newCall(request)
        begun(call::cancel)
        try {
            call.execute().use { response ->
                clock(response)
                pastTheDoor(response)
                val source = response.body.source()
                if (source.request(MOST_READ + 1)) throw KiwiException(Problem.BadAnswer)
                val json = runCatching { Json.parseToJsonElement(source.buffer.readUtf8()).jsonObject }.getOrElse { JsonObject(emptyMap()) }
                return Answer(response.code, json, response.header("Location"), response.header("Retry-After")?.toLongOrNull()).also { up(it.status, it.text("error")) }
            }
        } catch (e: IOException) {
            if (call.isCanceled()) throw KiwiException(Problem.Stopped)
            throw told(e)
        }
    }

    /**
     * The file that answers a form (files out of a backup) into [open]'s stream, which gets the name it is given and its
     * length. Never sent twice, nothing resumed: fewer bytes than said are [Problem.BrokeOff]. An answer that is no file says
     * why in its `error`. [begun] gets what ends it, also while the first byte is waited for. Blocks.
     */
    fun formFile(
        path: String, fields: List<Pair<String, String>>, readSeconds: Long,
        open: (name: String, length: Long) -> java.io.OutputStream, onProgress: (done: Long, total: Long) -> Unit, begun: (cancel: () -> Unit) -> Unit,
    ) {
        val request = Request.Builder().url(base + path)
            .header("Accept", "application/json").header(OWN, OWN_SCREENS).header(CAN, CAN_DRAW)
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .post(okhttp3.FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build())
            .build()
        val call = sender.newBuilder().readTimeout(readSeconds, TimeUnit.SECONDS).build().newCall(request)
        begun(call::cancel)
        var coming = false
        try {
            call.execute().use { response ->
                clock(response)
                pastTheDoor(response)
                val disposition = response.header("Content-Disposition").orEmpty()
                val length = response.body.contentLength()
                if (response.code != 200 || !disposition.startsWith("attachment", ignoreCase = true)) {
                    val said = runCatching { Json.parseToJsonElement(response.peekBody(MOST_READ).string()).jsonObject }.getOrNull()?.text("error")?.takeIf { it.isNotEmpty() }
                    if (response.code == 401 || response.code == 403 && said == null) throw KiwiException(Problem.LoggedOut)
                    if (response.code in 300..399) throw KiwiException(Problem.StoreClosed)
                    if (said == null) up(response.code, null)
                    throw KiwiException(if (said == null) Problem.BadAnswer else Problem.Refused, said = said)
                }
                // without its length nobody could tell a whole file from one that broke off
                if (length < 0) throw KiwiException(Problem.BadAnswer)
                open(OpenBackup.nameIn(disposition).orEmpty(), length).use { out ->
                    coming = true
                    val source = response.body.byteStream()
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = 0L
                    onProgress(0, length)
                    while (true) {
                        val n = source.read(buf)
                        if (n < 0) break
                        try {
                            out.write(buf, 0, n)
                        } catch (e: IOException) {
                            // (the phone is full: nothing of the connection)
                            throw KiwiException(Problem.NotSaved, e)
                        }
                        done += n
                        if (done - last >= 1_000_000) {
                            onProgress(done, length)
                            last = done
                        }
                    }
                    if (done != length) throw KiwiException(Problem.BrokeOff)
                    onProgress(done, length)
                }
            }
        } catch (e: IOException) {
            if (call.isCanceled()) throw KiwiException(Problem.Stopped)
            throw if (coming) KiwiException(Problem.BrokeOff, e) else told(e)
        }
    }

    /**
     * A form with one [file] in it, named [fileName] in the field [fileField] (`multipart/form-data`), as the page's own
     * sends one. Never sent twice on a broken connection; what is done with it may take minutes.
     */
    fun upload(path: String, fields: List<Pair<String, String>>, fileField: String, fileName: String, file: ByteArray): Answer {
        val body = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
            .apply { fields.forEach { (k, v) -> addFormDataPart(k, v) } }
            .addFormDataPart(fileField, fileName, file.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val request = Request.Builder()
            .url(base + path)
            .header("Accept", "application/json")
            .header(OWN, OWN_SCREENS).header(CAN, CAN_DRAW)
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .post(body)
            .build()
        try {
            sender.newBuilder().writeTimeout(60, TimeUnit.SECONDS).readTimeout(300, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                clock(response)
                pastTheDoor(response)
                val source = response.body.source()
                if (source.request(MOST_READ + 1)) throw KiwiException(Problem.BadAnswer)
                val json = runCatching { Json.parseToJsonElement(source.buffer.readUtf8()).jsonObject }.getOrElse { JsonObject(emptyMap()) }
                return Answer(response.code, json, response.header("Location"), response.header("Retry-After")?.toLongOrNull()).also { up(it.status, it.text("error")) }
            }
        } catch (e: IOException) {
            throw told(e)
        }
    }

    /** A GET proven by [headers], with no token; its short answer is taken as it came, with what it says it is signed with ([NearAsk]). */
    fun signed(path: String, headers: Map<String, String>): Signed {
        val request = Request.Builder().url(base + path).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body.source().let { s ->
                    s.request(SIGNED_MOST + 1)
                    if (s.buffer.size > SIGNED_MOST) throw KiwiException(Problem.BadAnswer)
                    s.buffer.readByteArray()
                }
                Signed(response.code, body, response.header("X-Kiwi-Sign").orEmpty(), response.header("Retry-After")?.toLongOrNull())
            }
        } catch (e: IOException) {
            throw told(e)
        }
    }

    /** A GET whose answer is text, not JSON (a job's whole log): the status and the text. */
    fun text(path: String): Pair<Int, String> {
        val request = Request.Builder()
            .url(base + path)
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .build()
        try {
            client.newCall(request).execute().use { response ->
                clock(response)
                pastTheDoor(response)
                val source = response.body.source()
                source.request(MOST_TEXT + 1)
                if (source.buffer.size > MOST_TEXT) throw KiwiException(Problem.BadAnswer)
                return response.code to source.buffer.readUtf8()
            }
        } catch (e: IOException) {
            throw told(e)
        }
    }

    /**
     * A big file from the control node (an ISO, an image) into [open]'s stream, from byte [from] on
     * where something was fetched before (`Range`); [open] gets whether to add to what is there.
     * The control node's sum of the whole file (`X-Content-SHA256`) comes back to check it by.
     * Stops when [stop] says so. Blocks.
     */
    fun download(
        path: String,
        from: Long,
        open: (append: Boolean) -> java.io.OutputStream,
        onProgress: (done: Long, total: Long) -> Unit,
        stop: () -> Boolean,
        sha256: String = "",
        /** What a 404 says: no install media yet, or (for a file of the download act) no such file now. */
        missing: Problem = Problem.NoMedia,
    ): Fetched {
        val request = Request.Builder()
            .url(base + path)
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            // the rest only of the very file begun: one made anew since comes whole
            .apply { if (from > 0) header("Range", "bytes=$from-") }
            .apply { if (from > 0 && sha256.isNotEmpty()) header("If-Range", "\"$sha256\"") }
            .build()
        val call = client.newBuilder().readTimeout(downloadReadS, TimeUnit.SECONDS).build().newCall(request)
        try {
            call.execute().use { response ->
                clock(response)
                pastTheDoor(response)
                when (response.code) {
                    200, 206 -> Unit
                    401, 403 -> throw KiwiException(Problem.LoggedOut)
                    404 -> throw KiwiException(missing)
                    409 -> throw KiwiException(if (missing == Problem.NoMedia) Problem.MediaBuilding else Problem.NoFile)
                    416 -> return Fetched(response.header("X-Content-SHA256").orEmpty(), from, restarted = false)
                    else -> throw KiwiException(Problem.BadAnswer)
                }
                // a range answered as the whole file: from the start
                val append = response.code == 206
                val start = if (append) from else 0L
                val length = response.body.contentLength()
                val total = if (length >= 0) start + length else -1
                val sum = response.header("X-Content-SHA256").orEmpty().lowercase()
                open(append).use { out ->
                    val source = response.body.byteStream()
                    val buf = ByteArray(64 * 1024)
                    var done = start
                    var last = 0L
                    while (true) {
                        if (stop()) {
                            call.cancel()
                            throw KiwiException(Problem.Stopped)
                        }
                        val n = source.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - last >= 1_000_000) {
                            onProgress(done, total)
                            last = done
                        }
                    }
                    onProgress(done, total)
                }
                return Fetched(sum, total, restarted = !append && from > 0)
            }
        } catch (e: IOException) {
            throw told(e)
        }
    }

    /**
     * A small file of the control node into [to]: how many bytes. Whole or not at all: a page in its place (the login,
     * what went wrong) or one that breaks off is an error. Blocks.
     */
    fun save(path: String, to: java.io.OutputStream): Long {
        val request = Request.Builder().url(base + path).apply { token?.let { header("Authorization", "Bearer $it") } }.build()
        try {
            client.newBuilder().readTimeout(120, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                clock(response)
                pastTheDoor(response)
                val kind = response.header("Content-Type").orEmpty().lowercase()
                when {
                    response.code == 401 || response.code == 403 -> throw KiwiException(Problem.LoggedOut)
                    response.code in 502..504 -> throw KiwiException(Problem.NoAnswer)
                    response.code == 404 -> throw KiwiException(Problem.OldControlNode)
                    response.code != 200 || kind.startsWith("text/html") || kind.startsWith("application/json") -> throw KiwiException(Problem.Refused)
                }
                val length = response.body.contentLength()
                val done = response.body.byteStream().copyTo(to)
                if (length >= 0 && done != length) throw KiwiException(Problem.NoAnswer)
                return done
            }
        } catch (e: IOException) {
            throw told(e)
        }
    }

    /**
     * A stream of the control node's (server-sent events at [path]): each line to [onLine]
     * until it says stop, the stream ends, or [stopper] is cancelled from elsewhere. Blocks.
     */
    fun stream(path: String, stopper: (okhttp3.Call) -> Unit, onLine: (String) -> Boolean) {
        val request = Request.Builder()
            .url(base + path)
            .header("Accept", "text/event-stream")
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .build()
        // quiet for a while is normal: the control node says something every 20 seconds (a machine that died says nothing)
        val call = client.newBuilder().readTimeout(50, TimeUnit.SECONDS).build().newCall(request)
        stopper(call)
        try {
            call.execute().use { response ->
                clock(response)
                pastTheDoor(response)
                when (response.code) {
                    200 -> Unit
                    401, 403 -> throw KiwiException(Problem.LoggedOut)
                    404, 405 -> throw KiwiException(Problem.OldControlNode)
                    in 502..504 -> throw KiwiException(Problem.NoAnswer)
                    else -> throw KiwiException(Problem.BadAnswer)
                }
                val source = response.body.source()
                while (true) {
                    if (source.exhausted()) break
                    // (one that never ends its line is no control node: that ends the stream as a lost one does)
                    val line = source.readUtf8LineStrict(MOST_LINE)
                    if (!onLine(line)) break
                }
            }
        } catch (e: IOException) {
            if (call.isCanceled()) return
            throw told(e)
        }
    }

    /**
     * Every address of the name is tried; the last failure is thrown, the others ride along.
     * A server that answered with the wrong certificate says more than an address where nothing is.
     */
    private fun told(e: IOException): KiwiException {
        val all = listOf<Throwable>(e) + e.suppressed
        val untrusted = all.firstOrNull { it is SSLException }
        return when {
            e is Unanswered -> e.why
            untrusted != null -> KiwiException(Problem.NotTrusted, untrusted)
            e is BlankAddressException -> KiwiException(Problem.BlankAddress, e)
            e is UnknownHostException -> KiwiException(Problem.NoName, e)
            else -> KiwiException(Problem.NoAnswer, e)
        }
    }

    /** A new token could not be asked for now: [why], as the request it was for then says it. */
    private class Unanswered(val why: KiwiException) : IOException(why)

    private companion object {
        /** What ends a login when a new token is asked for: the control node does not know this phone, or not its key. */
        val ENDED = setOf(Problem.UnknownController, Problem.WrongKey)

        val JSON = "application/json".toMediaType()

        /** How much of a refusal is looked at: nginx's own page is some 150 bytes, kiwi-server's has its style in it. */
        const val DOOR_PAGE = 64 * 1024L

        /** Kiwi's own mark on an answer that led to the login page: the code it came with. */
        private const val TO_LOGIN = "X-Kiwi-To-Login"

        /** The control page's own pages that this Kiwi has a screen for: a control node offers them only to a Kiwi that says so. */
        const val OWN = "X-Kiwi-Own"
        const val OWN_SCREENS = "recover,reset"

        /**
         * What this Kiwi can draw and one of before cannot, said with everything: the control node offers it only then. `new-account`: the
         * fields of a new account in Add (kiwi-server 2.454); `files`: a folder of a backup ([OpenBackup], 2.457).
         */
        const val CAN = "X-Kiwi-Can"
        const val CAN_DRAW = "new-account,files"
        val DOOR_MARK = Regex("""<meta\s+name=["']kiwi["']\s+content=["']vpn-only["']""")

        /** The most of an answer that is read: 8 MB. */
        const val MOST_READ = 8L * 1024 * 1024
        /** A job's whole log, and one line of the stream: more is not kept in memory. */
        private const val MOST_TEXT = 32L * 1024 * 1024
        private const val MOST_LINE = 1024L * 1024

        private const val SIGNED_MOST = 256L * 1024
        val EMPTY = ByteArray(0).toRequestBody(null)

        /** One pool of connections and threads for every control node client; each sets its own trust. */
        val shared: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        /** For the one question asked before the fleet's CA is known: what the fleet's CA is. */
        val Anyone = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
    }
}

/**
 * Trusts what the fleet's CA signed, and nothing else: not the phone's own list of CAs, and
 * none of its rules for public web sites (which a private CA cannot meet). The path from the
 * server's certificate to the CA is checked here; that the certificate is for the name asked
 * is checked by the connection, as always.
 */
/** Only the certificate whose SHA-256 (of its DER) is [pin]: a first machine's own, made at its start. */
private class PinnedTrust(private val pin: ByteArray) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        val leaf = chain.firstOrNull() ?: throw CertificateException("the server sent no certificate")
        val sum = java.security.MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
        if (!java.security.MessageDigest.isEqual(sum, pin)) throw CertificateException("not the certificate its screen shows")
    }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = throw CertificateException("no clients")

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

private class FleetTrust(caPem: String) : X509TrustManager {
    private val factory = CertificateFactory.getInstance("X.509")

    @Volatile
    private var cas: List<X509Certificate> = read(caPem)

    /** The cross certificates seen in chains checked here: a trusted CA vouching for another CA's key (a rotation). */
    private val crosses = java.util.concurrent.ConcurrentLinkedDeque<X509Certificate>()

    /** What [crosses] holds now. */
    fun vouched(): List<X509Certificate> = crosses.toList()

    private fun read(pem: String): List<X509Certificate> =
        factory.generateCertificates(ByteArrayInputStream(pem.toByteArray())).map { it as X509Certificate }
            .also { require(it.isNotEmpty()) { "no certificate in the CA" } }

    /** The CA as the network has it now (a rotation's bundle): connections made from now on are checked against it. */
    fun use(pem: String) {
        cas = read(pem)
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        val cas = cas
        // what the server sent, without the CA itself: the CA is where the path ends
        val sent = chain.filter { it !in cas }
        if (sent.isEmpty()) throw CertificateException("the server sent no certificate of its own")
        val rules = PKIXParameters(cas.map { TrustAnchor(it, null) }.toSet()).apply { isRevocationEnabled = false }
        // the chain as sent; else shorter, where a CA trusted now signed an earlier certificate of it: after a
        // rotation's Finish a machine sends the cross certificate until it is applied again, and the old CA it
        // leads to is no longer trusted
        var failed: GeneralSecurityException? = null
        val path = (sent.size downTo 1).firstNotNullOfOrNull { n ->
            if (CrossPath.holds(sent.take(n), cas)) return@firstNotNullOfOrNull sent.take(n)
            try {
                CertPathValidator.getInstance("PKIX").validate(factory.generateCertPath(sent.take(n)), rules)
                sent.take(n)
            } catch (e: GeneralSecurityException) {
                if (failed == null) failed = e
                null
            }
        } ?: throw CertificateException("not signed by the fleet's CA: ${failed?.message}", failed)
        // a CA certificate in the path that a trusted CA signed: kept, as what vouches for a rotation's new CA
        path.drop(1).filter { it.basicConstraints >= 0 && cas.any { ca -> signs(ca, it) } }.forEach { c ->
            if (crosses.none { it.encoded.contentEquals(c.encoded) }) {
                crosses.addFirst(c)
                while (crosses.size > 8) crosses.pollLast()
            }
        }
        val uses = sent[0].extendedKeyUsage
        if (uses != null && SERVER !in uses && ANY_USE !in uses) throw CertificateException("not a server's certificate")
    }

    private fun signs(ca: X509Certificate, cert: X509Certificate): Boolean =
        ca.subjectX500Principal == cert.issuerX500Principal && runCatching { cert.verify(ca.publicKey) }.isSuccess

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
        throw CertificateException("the app is no server")

    override fun getAcceptedIssuers(): Array<X509Certificate> = cas.toTypedArray()

    private companion object {
        const val SERVER = "1.3.6.1.5.5.7.3.1"
        const val ANY_USE = "2.5.29.37.0"
    }
}

/**
 * Whether [cert] is a server's certificate for [host] that the CA in [caPem] signed, and is
 * valid now: for a page of the network shown inside the app, where the phone's own list of CAs
 * does not know the fleet's.
 */
fun isOfFleet(caPem: String, cert: X509Certificate, host: String): Boolean = isOfFleet(caPem, listOf(cert), host)

/**
 * The same with the [chain] the server sent: during a rotation of the CA a machine's certificate
 * is signed by the new CA, and the old one vouches for that by a cross certificate in the chain.
 */
fun isOfFleet(caPem: String, chain: List<X509Certificate>, host: String): Boolean = try {
    FleetTrust(caPem).checkServerTrusted(chain.toTypedArray(), "UNKNOWN")
    chain[0].isFor(host.lowercase().trimEnd('.'))
} catch (e: Exception) {
    false
}

/** Whether [cert] is the very one whose SHA-256 (of its DER) is [pin]: a first machine's own, whatever name or address it is reached by. */
fun isPinned(pin: ByteArray, cert: X509Certificate): Boolean =
    java.security.MessageDigest.isEqual(java.security.MessageDigest.getInstance("SHA-256").digest(cert.encoded), pin)

/** The DNS names a certificate is made for, as written in it. */
internal fun namesOf(cert: X509Certificate): List<String> = try {
    cert.subjectAlternativeNames.orEmpty().filter { it.size >= 2 && it[0] == 2 }.mapNotNull { (it[1] as? String)?.lowercase()?.trimEnd('.') }
} catch (e: Exception) {
    emptyList()
}

/** The names a certificate is for: `*.` stands for one first part of a name, and no more. */
private fun X509Certificate.isFor(host: String): Boolean =
    subjectAlternativeNames.orEmpty()
        .filter { it.size >= 2 && it[0] == 2 }
        .mapNotNull { (it[1] as? String)?.lowercase()?.trimEnd('.') }
        .any { name -> name == host || (name.startsWith("*.") && '.' in host && host.substringAfter('.') == name.drop(2)) }

internal fun jsonOf(vararg pairs: Pair<String, String>): JsonObject =
    JsonObject(pairs.associate { (k, v) -> k to JsonPrimitive(v) })

/** What a download got: the control node's sum of the whole file, its size, and whether it started over. */
data class Fetched(val sha256: String, val total: Long, val restarted: Boolean)

/** The SHA-256 of what [input] holds, as hex. */
fun sha256Of(input: java.io.InputStream): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        digest.update(buf, 0, n)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** How long "a job is running" is asked again before its sentence is shown. */
@Volatile
internal var busyMostMs = 30_000L

/** How long a big download may bring nothing before it counts as broken off (its first byte may take a while). */
@Volatile
internal var downloadReadS = 120L
