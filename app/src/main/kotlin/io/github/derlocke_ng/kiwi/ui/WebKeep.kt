package io.github.derlocke_ng.kiwi.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.PageFile
import java.io.File
import java.io.OutputStream
import java.security.SecureRandom

/** A file a page offers to keep, on its way into the phone's Downloads. */
internal data class Keeping(val name: String, val done: Long = 0, val whole: Long = -1, val saved: Uri? = null, val type: String = "", val failed: Int? = null) {
    val going: Boolean get() = saved == null && failed == null
}

/** The most a file the page itself made (`blob:`, `data:`) may be: it comes through the page as text. */
internal const val MADE_BY_PAGE_MAX = 16L * 1024 * 1024

/** The name of the bridge a page's own file comes over; it does nothing without the word Kiwi gave for that file. */
internal const val KEEP_BRIDGE = "kiwiKeep"

/**
 * Where a page's file is written: the phone's Downloads (before Android 10, Kiwi's own folder among the phone's
 * files), hidden until it is whole. [done] makes it seen; [drop] takes a half one away.
 */
internal class KeepTarget(private val context: Context, name: String, type: String) {
    val name: String
    val uri: Uri
    private val type = type.substringBefore(';').trim().ifEmpty { "application/octet-stream" }

    init {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, this@KeepTarget.type)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw NoRoom()
            this.name = name
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: throw NoRoom()
            var file = File(dir, name)
            var n = 1
            while (file.exists()) file = File(dir, name.substringBeforeLast('.', name) + " (${n++})" + name.substringAfterLast('.', "").let { if (it.isEmpty() || it == name) "" else ".$it" })
            uri = Uri.fromFile(file)
            this.name = file.name
        }
    }

    fun open(): OutputStream = context.contentResolver.openOutputStream(uri, "w") ?: throw java.io.IOException("Downloads refused it")

    fun done() {
        if (Build.VERSION.SDK_INT >= 29) context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    }

    fun drop() {
        runCatching { if (uri.scheme == "content") context.contentResolver.delete(uri, null, null) else uri.path?.let { File(it).delete() } }
    }
}

/** A name for a file, with the extension its type has where the page gave none. */
internal fun keepName(disposition: String, url: String, type: String): String =
    withExtension(PageFile.nameOf(disposition, if (url.startsWith("https://")) url else "https://page/"), type)

private fun withExtension(name: String, type: String): String {
    if ('.' in name) return name
    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(type.substringBefore(';').trim().lowercase())
    return if (ext.isNullOrEmpty()) name else "$name.$ext"
}

private val main = android.os.Handler(android.os.Looper.getMainLooper())

/**
 * Fetch a file of the network's page into Downloads, telling [show] how far it is; what it ends as. [gone]: the page was
 * closed, and the file is given up. A half file is never left.
 */
internal suspend fun keepFetched(context: Context, file: PageFile, url: String, agent: String?, gone: () -> Boolean, show: (Keeping) -> Unit): Keeping =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var target: KeepTarget? = null
        var shown = Keeping(PageFile.nameOf("", url))
        var last = 0L
        try {
            val got = file.fetch(url, ::cookiesFor, agent, { type, disposition ->
                val t = KeepTarget(context, keepName(disposition, url, type), type)
                target = t
                shown = Keeping(t.name, type = type)
                t.open()
            }) { done, whole ->
                if (gone()) throw java.io.IOException("the page was closed")
                val now = System.nanoTime()
                if (now - last > 200_000_000L) {
                    last = now
                    shown = shown.copy(done = done, whole = whole)
                    val so = shown
                    main.post { show(so) }
                }
            }
            val t = target ?: throw java.io.IOException("nothing came")
            t.done()
            shown.copy(done = got.bytes, whole = got.bytes, saved = t.uri)
        } catch (e: PageFile.Refused) {
            target?.drop()
            shown.copy(failed = if (e.why == PageFile.Why.NotTrusted) R.string.web_keep_untrusted else R.string.web_keep_failed)
        } catch (e: NoRoom) {
            shown.copy(failed = R.string.web_keep_no_room)
        } catch (e: Exception) {
            target?.drop()
            shown.copy(failed = R.string.web_keep_failed)
        }
    }

/** A file the page made itself (a `data:` address, or a `blob:` the page handed over as one) into Downloads, as [name]. */
internal suspend fun keepMade(context: Context, data: String, name: String): Keeping =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val (bytes, type) = dataOf(data) ?: return@withContext Keeping(name, failed = R.string.web_keep_too_big)
        val called = withExtension(name, type)
        var target: KeepTarget? = null
        try {
            val t = KeepTarget(context, called, type)
            target = t
            t.open().use { it.write(bytes) }
            t.done()
            Keeping(t.name, done = bytes.size.toLong(), whole = bytes.size.toLong(), saved = t.uri, type = type)
        } catch (e: Exception) {
            target?.drop()
            Keeping(called, failed = R.string.web_keep_no_room)
        }
    }

/** Downloads took no new file. */
internal class NoRoom : java.io.IOException("Downloads took no new file")

/** The page's cookies for an address, as the web view keeps them. */
internal fun cookiesFor(url: String): String? = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()

/** A `data:` address's bytes and type; null where it is none or too big. */
internal fun dataOf(url: String): Pair<ByteArray, String>? {
    if (!url.startsWith("data:")) return null
    val head = url.substringAfter("data:").substringBefore(',')
    val body = url.substringAfter(',', "")
    if (body.length > MADE_BY_PAGE_MAX * 4 / 3 + 4) return null
    val type = head.substringBefore(';').ifEmpty { "text/plain" }
    val bytes = runCatching {
        if (head.endsWith(";base64")) Base64.decode(body, Base64.DEFAULT) else Uri.decode(body).toByteArray()
    }.getOrNull() ?: return null
    return bytes to type
}

/**
 * The bridge a page's own file (`blob:`) comes over: the page is asked to read it and hand it back as a `data:`
 * address, with a word only Kiwi knows for that one file. Any other call does nothing.
 */
internal class KeepBridge {
    private val asked = java.util.concurrent.ConcurrentHashMap<String, (String?) -> Unit>()

    /** A word for one file, and the script that has the page send it; [then] hears it, on the main thread. */
    fun ask(blob: String, then: (String?) -> Unit): String {
        val word = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        asked[word] = then
        val quoted = org.json.JSONObject.quote(blob)
        val script = "(async()=>{try{const b=await (await fetch($quoted)).blob();" +
            "if(b.size>$MADE_BY_PAGE_MAX){$KEEP_BRIDGE.kept('$word','');return}" +
            "const r=new FileReader();r.onload=()=>$KEEP_BRIDGE.kept('$word',r.result);" +
            "r.onerror=()=>$KEEP_BRIDGE.kept('$word','');r.readAsDataURL(b)}catch(e){$KEEP_BRIDGE.kept('$word','')}})()"
        return script
    }

    // called by the page, on a thread of the web view's
    @JavascriptInterface
    fun kept(word: String?, data: String?) {
        val then = word?.let { asked.remove(it) } ?: return
        val file = data?.takeIf { it.startsWith("data:") }
        main.post { then(file) }
    }
}

/** Ask the page for its own file [blob]; [then] hears it as a `data:` address, or null. */
internal fun WebView.askForBlob(bridge: KeepBridge, blob: String, then: (String?) -> Unit) {
    evaluateJavascript(bridge.ask(blob, then), null)
}

/** The line at the foot of a page while a file of it is saved, and after. */
@Composable
internal fun KeepLine(keeping: Keeping, onOpen: () -> Unit, onClose: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(keeping.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    val line = when {
                        keeping.failed != null -> stringResource(keeping.failed)
                        keeping.saved != null -> stringResource(R.string.web_kept)
                        keeping.whole > 0 -> stringResource(R.string.web_keeping_of, sizeWords(keeping.done), sizeWords(keeping.whole))
                        else -> stringResource(R.string.web_keeping)
                    }
                    Text(
                        line, style = MaterialTheme.typography.bodySmall,
                        color = if (keeping.failed != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (keeping.saved != null && keeping.saved.scheme == "content") {
                    FilledTonalButton(onClick = onOpen) { Text(stringResource(R.string.web_kept_open)) }
                }
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close)) }
            }
            if (keeping.going) {
                if (keeping.whole > 0) {
                    LinearProgressIndicator(progress = { (keeping.done.toFloat() / keeping.whole).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(end = 12.dp))
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = 12.dp))
                }
            }
        }
    }
}

/** Open a kept file with whatever app takes its type. */
internal fun Context.openKept(uri: Uri, type: String): Boolean = runCatching {
    startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, type.substringBefore(';').trim().ifEmpty { "*/*" })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}.isSuccess

private fun sizeWords(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / 1073741824.0)
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
