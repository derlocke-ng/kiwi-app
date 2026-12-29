package io.github.derlocke_ng.kiwi.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/**
 * [text] on the phone's clipboard, called [label]. [secret]: kept out of the phone's preview of what was copied, and marked as
 * Kiwi's own, so it can be taken away again ([forgetCopied]).
 */
internal fun copy(context: Context, label: String, text: String, secret: Boolean = true) {
    val clip = ClipData.newPlainText(label, text)
    if (secret) clip.description.extras = PersistableBundle().apply {
        // (its name, for the phones before Android 13 too, whose keyboards may read it)
        putBoolean("android.content.extra.IS_SENSITIVE", true)
        putBoolean(OURS, true)
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}

private const val OURS = "io.github.derlocke_ng.kiwi.SECRET"

/**
 * A secret Kiwi copied does not outlive its lock, and what any other app copied is never touched. Only what says of itself that
 * it is Kiwi's goes: the clip's description is asked, never what is in it. From Android 10 on an app sees neither while another
 * one is in front, so this is asked as Kiwi locks, and again when a locked Kiwi comes into sight.
 */
internal fun forgetCopied(context: Context) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    runCatching {
        if (clipboard.primaryClipDescription?.extras?.getBoolean(OURS) != true) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) clipboard.clearPrimaryClip() else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
    }
}
