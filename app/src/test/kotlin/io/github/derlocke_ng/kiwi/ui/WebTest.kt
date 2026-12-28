package io.github.derlocke_ng.kiwi.ui

import android.content.Intent
import android.net.Uri
import android.net.http.SslCertificate
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.derlocke_ng.kiwi.core.Lookup
import io.github.derlocke_ng.kiwi.core.TestCa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadow.api.Shadow
import java.security.cert.X509Certificate

/** A page of the network inside Kiwi: what opens here, whose certificate counts, and what is said when it does not open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-420dpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
class WebTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ca = TestCa()
    private val linkedCa = TestCa("linked CA")
    private var pem by mutableStateOf(ca.pem)
    private var open by mutableStateOf(true)
    private var closed = 0

    private fun show(url: String = CLOUD) {
        compose.setContent {
            if (open) {
                Web(
                    url = url,
                    title = "Files",
                    caPem = pem,
                    // no names: the tunnel is a real web view's (TunnelTest has its own part)
                    names = emptyList(),
                    ofNetwork = { it == "papaya.example" || it.endsWith(".papaya.example") },
                    lookup = Lookup(),
                    others = listOf("kumquat.example" to linkedCa.pem),
                    onClose = { closed++ },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun find(view: View): WebView? = when (view) {
        is WebView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private fun page(): WebView = find(compose.activity.window.decorView)!!

    /** Where the phone was sent last, null where nowhere. */
    private fun outside(): String? = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString

    private fun request(url: String, main: Boolean = true, touched: Boolean = true) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = main
        override fun isRedirect() = false
        override fun hasGesture() = touched
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    /** Whether Kiwi keeps the page's view from following a link itself. */
    private fun follow(url: String, main: Boolean = true, touched: Boolean = true): Boolean {
        val view = page()
        val kept = compose.runOnUiThread { view.webViewClient.shouldOverrideUrlLoading(view, request(url, main, touched)) }
        compose.waitForIdle()
        return kept
    }

    /** Whether a page at [url] that shows [cert], unknown to the phone, is let in. */
    private fun letIn(url: String, cert: X509Certificate): Boolean {
        val view = page()
        val handler = Shadow.newInstanceOf(SslErrorHandler::class.java)
        compose.runOnUiThread {
            view.webViewClient.onReceivedSslError(view, handler, SslError(SslError.SSL_UNTRUSTED, SslCertificate(cert), url))
        }
        compose.waitForIdle()
        val said = shadowOf(handler)
        assertTrue("one answer, not none and not both", said.wasProceedCalled() != said.wasCancelCalled())
        return said.wasProceedCalled()
    }

    @Test
    fun aPageOfTheNetworkOpensHereAndReachesNothingOfThePhone() {
        show()
        assertEquals(CLOUD, shadowOf(page()).lastLoadedUrl)
        compose.onNodeWithText("cloud.papaya.example").assertExists()
        assertFalse(page().settings.allowFileAccess)
        assertFalse(page().settings.allowContentAccess)
        assertNull(outside())
        assertEquals(0, closed)
    }

    @Test
    fun anotherPlacesPageIsTheBrowsers() {
        show("https://elsewhere.example/a")
        assertEquals("https://elsewhere.example/a", outside())
        assertEquals(1, closed)
    }

    @Test
    fun aPageWithoutTlsDoesNotOpenHere() {
        show("http://cloud.papaya.example/")
        assertEquals("http://cloud.papaya.example/", outside())
        assertEquals(1, closed)
    }

    @Test
    fun aLinkInsideTheNetworkStaysAndOneElsewhereLeaves() {
        show()
        assertFalse(follow("https://photos.papaya.example/"))
        compose.onNodeWithText("photos.papaya.example").assertExists()
        assertFalse(follow("https://git.kumquat.example/"))
        assertNull(outside())
        // a name that only looks like one of the network's
        assertTrue(follow("https://evilpapaya.example/"))
        assertEquals("https://evilpapaya.example/", outside())
        compose.onAllNodesWithText("evilpapaya.example").assertCountEquals(0)
    }

    @Test
    fun anotherAppOpensOnlyWhereSomebodyTouchedTheLink() {
        show()
        assertTrue(follow("mailto:a@papaya.example"))
        assertEquals("mailto:a@papaya.example", outside())
        assertTrue(follow("mailto:a@papaya.example", touched = false))
        assertTrue(follow("intent://x#Intent;scheme=x;end", main = false))
        assertTrue(follow("http://cloud.papaya.example/", touched = false))
        assertNull(outside())
    }

    @Test
    fun aLinkNoAppTakesIsSaid() {
        show()
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
        assertTrue(follow("https://elsewhere.example/a"))
        compose.onNodeWithText("This page does not open here.").assertExists()
        compose.onNodeWithText("https://elsewhere.example/a").assertExists()
        // the certificate is not what was wrong
        compose.onAllNodesWithText("Its certificate is not from the network's CA, or not for this name.").assertCountEquals(0)
    }

    @Test
    fun theNetworksCertificateCountsForItsNameOnly() {
        show()
        assertTrue(letIn(CLOUD, ca.leaf("cloud.papaya.example")))
        compose.onAllNodesWithText("This page does not open here.").assertCountEquals(0)
        assertFalse(letIn(CLOUD, ca.leaf("photos.papaya.example")))
        assertFalse(letIn(CLOUD, ca.leaf("cloud.papaya.example", expired = true)))
        assertFalse(letIn(CLOUD, TestCa().leaf("cloud.papaya.example")))
        // the network's CA is no word on a place of the Internet
        assertFalse(letIn("https://elsewhere.example/", ca.leaf("elsewhere.example")))
    }

    @Test
    fun aLinkedNetworksCaCountsForItsOwnDomainOnly() {
        show()
        assertTrue(letIn("https://git.kumquat.example/", linkedCa.leaf("git.kumquat.example")))
        assertFalse(letIn(CLOUD, linkedCa.leaf("cloud.papaya.example")))
        assertFalse(letIn("https://git.kumquat.example/", ca.leaf("git.kumquat.example")))
    }

    @Test
    fun aRotatedCaCountsForThePageThatIsOpen() {
        show()
        val next = TestCa("the next CA")
        assertFalse(letIn(CLOUD, next.leaf("cloud.papaya.example")))
        compose.runOnUiThread { pem = next.pem }
        compose.waitForIdle()
        assertTrue(letIn(CLOUD, next.leaf("cloud.papaya.example")))
        assertFalse(letIn(CLOUD, ca.leaf("cloud.papaya.example")))
    }

    @Test
    fun aRefusedCertificateIsSaidWithWhoSignedIt() {
        show()
        // a picture from somewhere else on the page is left out, the page itself stays
        assertFalse(letIn("https://photos.papaya.example/a.png", TestCa("a stranger").leaf("photos.papaya.example")))
        compose.onAllNodesWithText("This page does not open here.").assertCountEquals(0)
        assertFalse(letIn(CLOUD, TestCa("a stranger").leaf("cloud.papaya.example")))
        compose.onNodeWithText("This page does not open here.").assertExists()
        compose.onNodeWithText("Its certificate is not from the network's CA, or not for this name.").assertExists()
        compose.onNodeWithText("cloud.papaya.example · CN=a stranger").assertExists()
        // asked again, it is not said until it fails again
        compose.onNodeWithContentDescription("Refresh").performClick()
        compose.onAllNodesWithText("This page does not open here.").assertCountEquals(0)
    }

    @Test
    fun aFileOfAnotherPlaceIsTheBrowsers() {
        show()
        val keep = shadowOf(page()).downloadListener
        compose.runOnUiThread { keep.onDownloadStart("https://elsewhere.example/a.zip", "agent", "", "application/zip", 1) }
        assertEquals("https://elsewhere.example/a.zip", outside())
    }

    @Test
    fun aPageThatWaitsForAFileIsAnsweredEvenWhenClosed() {
        show()
        val answers = mutableListOf<Pair<Int, Array<Uri>?>>()
        val view = page()
        fun ask(n: Int) = compose.runOnUiThread { view.webChromeClient!!.onShowFileChooser(view, ValueCallback { answers += n to it }, noWishes) }
        assertTrue(ask(1))
        assertTrue(ask(2))
        // unanswered, a page's file button is dead for good
        assertEquals(listOf(1 to null), answers)
        compose.runOnUiThread { open = false }
        compose.waitForIdle()
        assertEquals(listOf(1 to null, 2 to null), answers)
        assertTrue(shadowOf(view).wasDestroyCalled())
    }

    @Test
    fun backGoesBackInThePageThenCloses() {
        show()
        val shadow = shadowOf(page())
        fun back() {
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
        shadow.pushEntryToHistory(CLOUD)
        shadow.pushEntryToHistory(CLOUD + "b")
        back()
        assertEquals(1, shadow.goBackInvocations)
        assertEquals(0, closed)
        back()
        assertEquals(1, closed)
    }

    private val noWishes = object : WebChromeClient.FileChooserParams() {
        override fun getMode() = MODE_OPEN
        override fun getAcceptTypes() = emptyArray<String>()
        override fun isCaptureEnabled() = false
        override fun getTitle(): CharSequence? = null
        override fun getFilenameHint(): String? = null
        override fun createIntent() = Intent(Intent.ACTION_GET_CONTENT)
    }

    private companion object {
        const val CLOUD = "https://cloud.papaya.example/"
    }
}
