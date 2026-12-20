package io.github.derlocke_ng.kiwi.unlock

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Only what needs a person is told, unless its owner asks for more (20 Dec 2026). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BackNoteTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun moreNotificationsAreOffUntilTheyAreAskedFor() {
        assertFalse(Watcher.more(context))
        Watcher.setMore(context, true)
        assertTrue(Watcher.more(context))
        Watcher.setMore(context, false)
        assertFalse(Watcher.more(context))
    }
}
