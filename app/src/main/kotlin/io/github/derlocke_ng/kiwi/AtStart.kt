package io.github.derlocke_ng.kiwi

import android.os.StrictMode

/**
 * What Kiwi must know before its first frame, read on the screen's thread: its own files' folder and settings (whether
 * screenshots are blocked, the VPN's state). Each is a first look of well under a millisecond; everything later goes
 * through a coroutine. Said here so that the test build's StrictMode log shows only what is not meant.
 */
internal inline fun <T> atStart(block: () -> T): T {
    val before = StrictMode.allowThreadDiskWrites()
    try {
        return block()
    } finally {
        StrictMode.setThreadPolicy(before)
    }
}
