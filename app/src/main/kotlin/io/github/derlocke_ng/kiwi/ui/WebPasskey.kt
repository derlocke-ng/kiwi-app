package io.github.derlocke_ng.kiwi.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.github.derlocke_ng.kiwi.R

/*
 * A page's "Use passkey". Android lends an app a passkey only for a domain that names the app at an address of the Internet, which a
 * network's own domain has none of: its web view has no passkeys at all. The button then did nothing, and nobody was told (tried with a
 * real passkey account of Kanidm, 31 Dec 2026). So Kiwi hears that one was asked for and says so. It hears that much and no more: nothing
 * of what the page wanted to ask, and the page hears "not allowed", as from a person who cancelled.
 */

private const val PASSKEY_DOOR = "kiwiPasskey"

/** Before any script of the page runs, and only where the web view has no passkeys. */
private const val PASSKEY_SCRIPT = """(function(){
var door=window.$PASSKEY_DOOR;if(!door||window.PublicKeyCredential)return;
var no=function(){door.postMessage('');return Promise.reject(new DOMException('No passkeys in here','NotAllowedError'))};
try{Object.defineProperty(navigator,'credentials',{value:{get:no,create:no},configurable:true})}catch(e){}
})()"""

/** [onAsked]: a page of the network ([ofNetwork]) asked for a passkey, itself and not a frame in it. */
@SuppressLint("RequiresFeature") // both are asked for on the first line
internal fun WebView.hearsPasskeys(ofNetwork: (host: String) -> Boolean, onAsked: () -> Unit) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
    WebViewCompat.addWebMessageListener(this, PASSKEY_DOOR, setOf("*")) { _, _, from, isMainFrame, _ ->
        if (isMainFrame && from.scheme == "https" && ofNetwork(from.host.orEmpty())) onAsked()
    }
    WebViewCompat.addDocumentStartJavaScript(this, PASSKEY_SCRIPT, setOf("*"))
}

/** At a page's foot: no passkey in here, and the browser is the way that is left. */
@Composable
internal fun PasskeyLine(onBrowser: () -> Unit, onClose: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.passkey_not_here), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = onBrowser) { Text(stringResource(R.string.in_browser)) }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close)) }
        }
    }
}
