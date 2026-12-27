package io.github.derlocke_ng.kiwi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/*
 * A page's Copy button. Android's web view gives a page no clipboard: `navigator.clipboard.writeText` is refused there, and
 * most pages say "Copied" without waiting for it (the control page's controller invite, 27 Dec 2026). So Kiwi copies for the
 * page. Only writing: what is on the clipboard is never told to a page.
 */

/** The most a page may put on the clipboard at once: more than this another app cannot take from it anyway. */
internal const val PAGE_COPY_MAX = 256 * 1024

/** A page copies because somebody just touched it: so long after a touch or a key. */
private const val TOUCHED_FOR_MS = 5_000L
private const val COPY_DOOR = "kiwiCopy"

/** What a page asks for: the text, by the number it hears the answer under. */
internal data class PageCopy(val id: Int, val text: String)

/** [message] read as one; null where it is none, or too much. */
internal fun pageCopy(message: String?): PageCopy? {
    if (message == null || message.length > PAGE_COPY_MAX * 2) return null
    val o = runCatching { Json.parseToJsonElement(message) }.getOrNull() as? JsonObject ?: return null
    val id = (o["id"] as? JsonPrimitive)?.intOrNull ?: return null
    val text = (o["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
    return PageCopy(id, text).takeIf { text.isNotEmpty() && text.length <= PAGE_COPY_MAX }
}

/** Stands in for the clipboard's two ways to write, before any script of the page runs; the page hears whether it was copied. */
private const val COPY_SCRIPT = """(function(){
var door=window.$COPY_DOOR,clip=navigator.clipboard;if(!door||!clip)return;
var waits={},last=0;
door.onmessage=function(e){var a=JSON.parse(e.data),w=waits[a.id];if(!w)return;delete waits[a.id];
if(a.ok)w[0]();else w[1](new DOMException('Not copied','NotAllowedError'))};
var write=function(t){return new Promise(function(yes,no){var id=++last;waits[id]=[yes,no];door.postMessage(JSON.stringify({id:id,text:String(t)}))})};
var put=function(n,f){try{Object.defineProperty(clip,n,{value:f,configurable:true,writable:true})}catch(e){}};
put('writeText',write);
put('write',function(items){return items[0].getType('text/plain').then(function(b){return b.text()}).then(write)});
})()"""

/** The web view, and when it was touched last. */
@SuppressLint("ViewConstructor")
internal class TouchedWebView(context: Context) : WebView(context) {
    private var touchedAt = 0L

    /** Whether somebody touched the page, or pressed a key on it, a moment ago. */
    val touched: Boolean get() = touchedAt != 0L && SystemClock.elapsedRealtime() - touchedAt < TOUCHED_FOR_MS

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        touchedAt = SystemClock.elapsedRealtime()
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        touchedAt = SystemClock.elapsedRealtime()
        return super.dispatchKeyEvent(event)
    }
}

/** Lets the pages of the network ([ofNetwork]) copy, the page itself and never a frame in it, when it was just touched. */
@SuppressLint("RequiresFeature") // both are asked for on the first line
internal fun TouchedWebView.letPagesCopy(ofNetwork: (host: String) -> Boolean) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
    WebViewCompat.addWebMessageListener(this, COPY_DOOR, setOf("*")) { _, message, from, isMainFrame, answer ->
        val asked = pageCopy(message.data)
        if (asked != null) {
            val may = isMainFrame && touched && isPageOf(from, ofNetwork)
            val done = may && runCatching { copy(context, from.host.orEmpty(), asked.text) }.isSuccess
            answer.postMessage("""{"id":${asked.id},"ok":$done}""")
        }
    }
    WebViewCompat.addDocumentStartJavaScript(this, COPY_SCRIPT, setOf("*"))
}

private fun isPageOf(from: Uri, ofNetwork: (host: String) -> Boolean): Boolean = from.scheme == "https" && ofNetwork(from.host.orEmpty())
