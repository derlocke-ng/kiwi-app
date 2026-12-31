package io.github.derlocke_ng.kiwi.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslCertificate
import android.net.http.SslError
import android.os.Build
import android.view.ViewGroup
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Lookup
import io.github.derlocke_ng.kiwi.core.PageFile
import io.github.derlocke_ng.kiwi.core.PageNames
import io.github.derlocke_ng.kiwi.core.Tunnel
import io.github.derlocke_ng.kiwi.core.isOfFleet
import io.github.derlocke_ng.kiwi.core.isPinned
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import kotlin.math.roundToInt

/**
 * A page of the network, inside the app: for the one who runs it and for the people who use it. The phone does not know the fleet's CA, so a page
 * with a certificate from it would be turned away: here it is let in when [caPem] signed the
 * certificate for that very name, and the name is one of the network's ([ofNetwork]). Any
 * other page leaves for the phone's browser.
 *
 * The web view finds addresses with the phone's resolver, which on some phones gives apps a
 * blank address for a name of the network: the page is then refused. So the names of the
 * network ([names], as a web view's rules want them: `*.home`) go through a [Tunnel] on the
 * phone itself, which finds them with [lookup] as the app's own connections do.
 */
@Composable
fun Web(
    url: String,
    title: String,
    caPem: String,
    names: List<String>,
    ofNetwork: (host: String) -> Boolean,
    lookup: Lookup,
    /** Linked networks' CAs, each only for its own domain: (domain, CA). */
    others: List<Pair<String, String>> = emptyList(),
    /** A first machine before its page has a name: the host it is reached at, and the one certificate it shows ([isPinned]). */
    pinned: Pair<String, ByteArray>? = null,
    /** Off where the page stands in a frame of its own ([LoginPageFrame]): its address is nobody's to copy. */
    bar: Boolean = true,
    onAt: (url: String) -> Unit = {},
    /** The page asked for a passkey, which no web view has; null: said at the page's foot. */
    onPasskey: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val isOfNetwork by rememberUpdatedState(ofNetwork)
    // the network's CA as it is now: a rotation changes it while a page is open
    val ca by rememberUpdatedState(caPem)
    val linked by rememberUpdatedState(others)
    var progress by remember { mutableIntStateOf(0) }
    var at by remember { mutableStateOf(url) }
    var failed by remember { mutableStateOf<String?>(null) }
    var untrusted by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var tunnel by remember { mutableStateOf<Tunnel?>(null) }
    var noPasskey by remember { mutableStateOf(false) }
    val askedForPasskey by rememberUpdatedState(onPasskey ?: { noPasskey = true })
    if (asksForLogin(at)) KeepOutOfScreenshots()

    // a file the page offers to keep, on its way into Downloads; the page closed, it is given up
    var keeping by remember { mutableStateOf<Keeping?>(null) }
    // a name of the network, or of a linked one's domain; and a certificate the one or the other's CA made for it
    val pageNames = remember { PageNames({ h -> isOfNetwork(h) }, { linked.map { it.first } }) }
    val trustedChain: (String, List<X509Certificate>) -> Boolean = { host, chain ->
        val name = host.lowercase().trimEnd('.')
        if (pinned != null && name == pinned.first) isPinned(pinned.second, chain[0]) else (isOfNetwork(host) && isOfFleet(ca, chain, host)) ||
            linked.any { (domain, pem) -> name.endsWith(".$domain") && isOfFleet(pem, chain, host) }
    }
    val keepScope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    // the file on its way: set, it is given up (its × pressed)
    var stopKeeping by remember { mutableStateOf(java.util.concurrent.atomic.AtomicBoolean()) }

    // a page that asks for a file to send
    var wanted by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { files ->
        wanted?.onReceiveValue(files.toTypedArray())
        wanted = null
    }

    val view = remember {
        newWebView(
            context,
            // the network's own CA first; a linked network's only for a name of its own domain
            trusted = { host, cert -> trustedChain(host, listOf(cert)) },
            ofNetwork = pageNames::has,
            onProgress = { progress = it },
            page = { at },
            onPage = { at = it; failed = null; untrusted = false; noPasskey = false; onAt(it) },
            onPasskey = { askedForPasskey() },
            onFailed = { what, notTrusted ->
                // with what the tunnel found in the way, where it was the tunnel that did not get there
                val inTheWay = if (notTrusted) null else tunnel?.trouble(Uri.parse(at).host.orEmpty())
                failed = listOfNotNull(what, inTheWay).joinToString("\n")
                untrusted = notTrusted
            },
            onFiles = { callback ->
                wanted?.onReceiveValue(null)
                wanted = callback
                pick.launch("*/*")
            },
            onKeep = { from, agent, disposition, type, bridge, view ->
                if (keeping?.going == true) return@newWebView
                when {
                    // a file of another place on the Internet is the browser's, as its page would be
                    from.startsWith("https://") && PageFile.hostOf(from)?.let(pageNames::has) == true -> {
                        keeping = Keeping(keepName(disposition, from, type))
                        val fileOf = PageFile(lookup.networkFirst(), pageNames::has, trustedChain)
                        val stop = java.util.concurrent.atomic.AtomicBoolean().also { stopKeeping = it }
                        keepScope.launch {
                            val ended = keepFetched(context, fileOf, from, agent, { closing || stop.get() }) { if (!stop.get()) keeping = it }
                            if (!stop.get()) keeping = ended
                        }
                    }
                    from.startsWith("data:") -> {
                        val name = keepName(disposition, "", type)
                        keeping = Keeping(name)
                        keepScope.launch { keeping = keepMade(context, from, name) }
                    }
                    from.startsWith("blob:") -> {
                        val name = keepName(disposition, "", type)
                        keeping = Keeping(name)
                        view.askForBlob(bridge, from) { data ->
                            keepScope.launch { keeping = if (data == null) Keeping(name, failed = R.string.web_keep_too_big) else keepMade(context, data, name) }
                        }
                    }
                    else -> context.openOutside(from)
                }
            },
        )
    }
    DisposableEffect(view) {
        // the first page too only where it is of the network (or a linked one): any other goes to the browser
        val first = Uri.parse(url)
        val home = first.host.orEmpty()
        if (first.scheme != "https" || !pageNames.has(home)) {
            context.openOutside(url)
            onClose()
            return@DisposableEffect onDispose {}
        }
        var gone = false
        val main = ContextCompat.getMainExecutor(context)
        val through = if (names.isNotEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            // the network's own DNS first: it knows where a name of the network is at home
            // the network's names and the linked ones', on web ports only
            val opened = runCatching { java.net.URI(url).port }.getOrDefault(-1)
            runCatching { Tunnel(lookup.networkFirst()) { host, port -> pageNames.through(host, port, opened) } }.getOrNull()
        } else {
            null
        }
        tunnel = through
        if (through == null || !WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            view.loadUrl(url)
        } else {
            val rules = ProxyConfig.Builder().addProxyRule(through.address)
            // only the names of the network go through the tunnel, where the web view can be told so
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE_REVERSE_BYPASS)) {
                names.forEach { rules.addBypassRule(it) }
                rules.setReverseBypassEnabled(true)
            }
            ProxyController.getInstance().setProxyOverride(rules.build(), main) { if (!gone) view.loadUrl(url) }
        }
        onDispose {
            gone = true
            closing = true
            if (through != null && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                ProxyController.getInstance().clearProxyOverride(main) {}
            }
            tunnel = null
            through?.close()
            wanted?.onReceiveValue(null)
            view.stopLoading()
            view.destroy()
        }
    }
    BackHandler { if (failed == null && view.canGoBack()) view.goBack() else onClose() }

    // The keyboard does not squeeze the page: a page that centres its form (a login) would lose
    // the form's top, out of reach. The page keeps its height and is lifted just far enough
    // for the field being typed in to show above the keyboard.
    val density = LocalDensity.current
    val beside = WindowInsets.safeDrawing.exclude(WindowInsets.ime)
    val keyboard = WindowInsets.ime.getBottom(density)
    val covered by rememberUpdatedState((keyboard - beside.getBottom(density)).coerceAtLeast(0))
    var lift by remember { mutableIntStateOf(0) }
    LaunchedEffect(keyboard > 0) {
        if (keyboard == 0) {
            lift = 0
            return@LaunchedEffect
        }
        while (true) {
            view.evaluateJavascript(TYPING_AT) { said ->
                // where the field ends, in the page's own measure from its top; null when nothing is typed in
                val bottom = said?.toFloatOrNull()
                lift = if (bottom == null) 0 else ((bottom + 16) * density.density - (view.height - covered)).roundToInt().coerceIn(0, covered)
            }
            delay(250)
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.windowInsetsPadding(beside)) {
            if (bar) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close)) }
                Column(Modifier.weight(1f)) {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = Uri.parse(at).host.orEmpty(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = { failed = null; view.reload() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.reload))
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.in_browser)) },
                            onClick = { menu = false; context.openOutside(at) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.copy_address)) },
                            onClick = {
                                menu = false
                                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(title, at))
                            },
                        )
                    }
                }
            }
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            val problem = failed
            // the page's view stays where it is, under the failure: taken out and put back, Android refuses it
            Box(Modifier.fillMaxSize().clipToBounds()) {
                AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().offset { IntOffset(0, -lift) })
            if (problem != null) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.page_fails), style = MaterialTheme.typography.titleMedium)
                    if (untrusted) Text(stringResource(R.string.page_not_trusted), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = problem,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = if (untrusted) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = { context.openOutside(at) }) { Text(stringResource(R.string.in_browser)) }
                }
            }
            }
            if (noPasskey) PasskeyLine(onBrowser = { noPasskey = false; context.openOutside(at) }, onClose = { noPasskey = false })
            keeping?.let { k ->
                KeepLine(
                    k,
                    onOpen = { k.saved?.let { context.openKept(it, k.type) } },
                    // on its way, the file is given up: nothing half is left in Downloads
                    onClose = { if (k.going) stopKeeping.set(true); keeping = null },
                )
            }
        }
    }
}

/** Where the field being typed in ends, from the top of what the page shows; null when there is none. */
private const val TYPING_AT = "(function(){var e=document.activeElement;if(!e||!e.getBoundingClientRect)return null;" +
    "var t=e.tagName;if(t!=='INPUT'&&t!=='TEXTAREA'&&t!=='SELECT'&&!e.isContentEditable)return null;" +
    "return e.getBoundingClientRect().bottom})()"

/** Hand a page to the phone's browser, or a mail address or phone number to the app for it. Says whether one took it. */
internal fun Context.openOutside(url: String): Boolean =
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

@SuppressLint("SetJavaScriptEnabled") // the network's services are web apps
private fun newWebView(
    context: Context,
    trusted: (host: String, cert: X509Certificate) -> Boolean,
    ofNetwork: (host: String) -> Boolean,
    onProgress: (Int) -> Unit,
    page: () -> String,
    onPage: (String) -> Unit,
    onPasskey: () -> Unit,
    onFailed: (what: String, notTrusted: Boolean) -> Unit,
    onFiles: (ValueCallback<Array<Uri>>) -> Unit,
    onKeep: (url: String, agent: String?, disposition: String, type: String, bridge: KeepBridge, view: WebView) -> Unit,
): WebView = TouchedWebView(context).apply {
    // as tall and wide as its place: left to itself a web view grows with the page, and a page cannot centre anything
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    // nothing of the phone: no files, no content of other apps, no second window
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.setSupportMultipleWindows(false)
    settings.setGeolocationEnabled(false)

    webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val to = request.url
            return when (to.scheme) {
                // inside the app only what is of the network; a link elsewhere is for the browser
                "https" -> when {
                    !request.isForMainFrame -> false
                    // the page it leads to is the one a failure is about
                    ofNetwork(to.host.orEmpty()) -> false.also { onPage(to.toString()) }
                    else -> true.also { if (!context.openOutside(to.toString())) onFailed(to.toString(), false) }
                }
                // a plain page, mail, a phone number, another app's link: for the phone to open, when the
                // owner followed it; a frame of the page or a redirect is not let anywhere
                else -> true.also { if (request.isForMainFrame && request.hasGesture()) context.openOutside(to.toString()) }
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = onPage(url)

        // nothing is let through on the phone's word: [trusted] checks the certificate itself
        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            // whatever the phone found wrong: the certificate is checked anew, against the fleet's CA and the name
            val host = Uri.parse(error.url).host.orEmpty()
            val cert = error.certificate.x509()
            if (cert != null && trusted(host, cert)) {
                handler.proceed()
            } else {
                handler.cancel()
                // the page itself and not something on it: say so, with who signed what it showed
                if (host == Uri.parse(page()).host) {
                    onFailed(listOfNotNull(host, cert?.issuerX500Principal?.name).joinToString(" · "), true)
                }
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) onFailed(error.description?.toString().orEmpty(), false)
        }
    }
    webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) = onProgress(newProgress)

        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            onFiles(callback)
            return true
        }
    }
    // what a page offers to keep is fetched by Kiwi, into Downloads: the browser does not know the network's CA
    letPagesCopy(ofNetwork)
    hearsPasskeys(ofNetwork, onPasskey)
    val bridge = KeepBridge()
    addJavascriptInterface(bridge, KEEP_BRIDGE)
    setDownloadListener { from, agent, disposition, type, _ -> onKeep(from, agent, disposition.orEmpty(), type.orEmpty(), bridge, this) }
}

/** The certificate itself, which the phone hands over in its own wrapping. */
private fun SslCertificate.x509(): X509Certificate? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        x509Certificate
    } else {
        SslCertificate.saveState(this)?.getByteArray("x509-certificate")?.let {
            CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(it)) as? X509Certificate
        }
    }
} catch (e: Exception) {
    null
}

/** Delete what the pages kept on this phone: their logins and whatever else they stored. */
fun forgetPages(context: android.content.Context? = null) {
    runCatching {
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        android.webkit.WebStorage.getInstance().deleteAllData()
        // the certificates it was let through with (another network may have the same names), and the pages themselves
        context?.let { android.webkit.WebView(it).apply { clearSslPreferences(); clearCache(true); destroy() } }
    }
}
