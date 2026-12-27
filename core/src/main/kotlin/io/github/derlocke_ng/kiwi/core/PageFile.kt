package io.github.derlocke_ng.kiwi.core

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * A file a page of the network offers to keep (a Nextcloud file, a paste, a service's export), fetched by Kiwi
 * itself: the phone's browser does not know the network's CA and would refuse it. Only over HTTPS, to a name
 * [ofNetwork] says is the network's (or a linked one's), whose certificate [trusted] checks for that very name;
 * a redirect leads on only to such a name. Knows nothing of a controller: the people's part keeps files too.
 */
class PageFile(
    private val lookup: Lookup,
    private val ofNetwork: (host: String) -> Boolean,
    private val trusted: (host: String, chain: List<X509Certificate>) -> Boolean,
) {
    /** What came: its length, and the type and file name its answer gave. */
    data class Got(val bytes: Long, val type: String, val disposition: String)

    /** Why a file did not come. */
    class Refused(val why: Why) : IOException(why.name)

    enum class Why { NotOfNetwork, NotTrusted, Answer, Cut }

    /**
     * Fetch [url] into what [to] opens, once the answer is there (its type and Content-Disposition given), with the
     * page's cookies for each address ([cookieFor]) and its [agent]. [onProgress] hears the bytes so far and the
     * whole, or -1. A file cut short is [Why.Cut]: what [to] opened then holds no whole file.
     */
    fun fetch(
        url: String,
        cookieFor: (String) -> String?,
        agent: String?,
        to: (type: String, disposition: String) -> OutputStream,
        onProgress: (done: Long, whole: Long) -> Unit = { _, _ -> },
    ): Got {
        var at = url
        repeat(MAX_REDIRECTS + 1) {
            val host = hostOf(at) ?: throw Refused(Why.NotOfNetwork)
            if (!ofNetwork(host)) throw Refused(Why.NotOfNetwork)
            val request = Request.Builder().url(at).apply {
                cookieFor(at)?.takeIf { it.isNotBlank() }?.let { header("Cookie", it) }
                agent?.takeIf { it.isNotBlank() }?.let { header("User-Agent", it) }
            }.build()
            refused.set(false)
            val response = try {
                client.newCall(request).execute()
            } catch (e: IOException) {
                // a refused certificate, though the next of a name's addresses then said something else
                if (refused.get() || e is javax.net.ssl.SSLPeerUnverifiedException || e is javax.net.ssl.SSLHandshakeException) throw Refused(Why.NotTrusted)
                throw e
            }
            response.use {
                if (it.isRedirect) {
                    val next = it.header("Location")?.let { to -> runCatching { URI(at).resolve(to).toString() }.getOrNull() }
                        ?: throw Refused(Why.Answer)
                    at = next
                    return@repeat
                }
                if (it.code != 200) throw Refused(Why.Answer)
                val type = it.header("Content-Type").orEmpty()
                val disposition = it.header("Content-Disposition").orEmpty()
                val whole = it.body.contentLength()
                var done = 0L
                to(type, disposition).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    it.body.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            onProgress(done, whole)
                        }
                    }
                }
                if (whole >= 0 && done != whole) throw Refused(Why.Cut)
                return Got(done, type, disposition)
            }
        }
        throw Refused(Why.Answer)
    }

    /** Whether this thread's last connection showed a certificate [trusted] refused (a call is made on its caller's thread). */
    private val refused = ThreadLocal.withInitial { false }

    /** The chain and the name are checked by [trusted], in the verifier: a trust manager is not told the name. */
    private val client: OkHttpClient by lazy {
        val chains = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = throw java.security.cert.CertificateException()

            // the chain is checked against the network's CA, for the name, where the name is known: by the verifier below
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                if (chain.isEmpty()) throw java.security.cert.CertificateException()
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(chains), null) }
        OkHttpClient.Builder()
            .dns(lookup)
            .sslSocketFactory(tls.socketFactory, chains)
            .hostnameVerifier { host, session ->
                val chain = runCatching { session.peerCertificates.filterIsInstance<X509Certificate>() }.getOrDefault(emptyList())
                (chain.isNotEmpty() && ofNetwork(host) && trusted(host, chain)).also { if (!it) refused.set(true) }
            }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    companion object {
        const val MAX_REDIRECTS = 5

        /** The host of an `https://` address; null for any other. */
        fun hostOf(url: String): String? = runCatching { URI(url) }.getOrNull()?.takeIf { it.scheme.equals("https", true) }?.host?.takeIf { it.isNotEmpty() }

        /**
         * The file name a Content-Disposition gives (`filename*=UTF-8''…` before `filename="…"`), else the last part of
         * [url]'s path, else [fallback]: never a path, never empty, never a hidden file.
         */
        fun nameOf(disposition: String, url: String, fallback: String = "download"): String {
            val star = Regex("""filename\*\s*=\s*([^']*)'[^']*'([^;]+)""", RegexOption.IGNORE_CASE).find(disposition)?.let { m ->
                runCatching { java.net.URLDecoder.decode(m.groupValues[2].trim().replace("+", "%2B"), m.groupValues[1].ifBlank { "UTF-8" }) }.getOrNull()
            }
            val plain = Regex("""filename\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^;]+))""", RegexOption.IGNORE_CASE).find(disposition)?.let { m ->
                (m.groups[1]?.value?.replace(Regex("""\\(.)"""), "$1") ?: m.groups[2]?.value)?.trim()
            }
            val fromPath = runCatching { URI(url).path }.getOrNull()?.substringAfterLast('/')?.let {
                runCatching { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.getOrDefault(it)
            }
            val name = listOfNotNull(star, plain, fromPath).map(::clean).firstOrNull { it.isNotEmpty() } ?: fallback
            return name.take(120)
        }

        private fun clean(name: String): String =
            name.substringAfterLast('/').substringAfterLast('\\').filter { it >= ' ' && it != '\u007f' && it !in "<>:\"|?*" }.trim().trimStart('.').trim()
    }
}
