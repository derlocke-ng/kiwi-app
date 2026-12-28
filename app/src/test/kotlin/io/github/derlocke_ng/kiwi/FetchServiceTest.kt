package io.github.derlocke_ng.kiwi

import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A big download's notification: how far it is, and Stop. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FetchServiceTest {
    private val app: KiwiApplication = ApplicationProvider.getApplicationContext()
    private val notes = app.getSystemService(NotificationManager::class.java)

    @Test
    fun `it is kept alive with its progress, Stop in the notification is heard, and nothing is left behind`() {
        FetchService.begin(app, "papaya.iso", 200L shl 20)
        val started = shadowOf(app).nextStartedService
        assertEquals(FetchService::class.java.name, started.component?.className)
        val service = Robolectric.buildService(FetchService::class.java, started).create().startCommand(0, 1)
        val note = shadowOf(service.get()).lastForegroundNotification
        assertEquals("Downloading papaya.iso", note.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(0, note.extras.getInt(Notification.EXTRA_PROGRESS))

        FetchService.progress(app, "papaya.iso", 50L shl 20, 200L shl 20)
        assertEquals(25, notes.activeNotifications.single().notification.extras.getInt(Notification.EXTRA_PROGRESS))
        // more than it was said to be, or of no known size: no crash, no odd number
        FetchService.progress(app, "papaya.iso", 300L shl 20, 200L shl 20)
        assertEquals(100, notes.activeNotifications.single().notification.extras.getInt(Notification.EXTRA_PROGRESS))
        FetchService.progress(app, "papaya.iso", 5, 0)
        assertTrue(notes.activeNotifications.single().notification.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))

        assertFalse(FetchService.stopAsked)
        note.actions.single().actionIntent.send()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        Robolectric.buildService(FetchService::class.java, shadowOf(app).nextStartedService).create().startCommand(0, 2)
        assertTrue(FetchService.stopAsked)

        FetchService.end(app)
        assertTrue(notes.activeNotifications.none { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "Downloading papaya.iso" })
        // the next one begins unstopped
        FetchService.begin(app, "crumble.iso", 1)
        assertFalse(FetchService.stopAsked)
    }
}
