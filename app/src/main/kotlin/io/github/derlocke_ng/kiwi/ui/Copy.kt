package io.github.derlocke_ng.kiwi.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/** [text] on the phone's clipboard, called [label]. [secret]: kept out of the phone's preview of what was copied. */
internal fun copy(context: Context, label: String, text: String, secret: Boolean = true) {
    val clip = ClipData.newPlainText(label, text)
    if (secret && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    secretCopied = secret
}

/** A secret of Kiwi's went to the clipboard, and nothing of Kiwi's after it. */
@Volatile private var secretCopied = false

/**
 * As Kiwi locks: a secret it copied is not left for whoever holds the phone. Android tells an app out of sight nothing of the
 * clipboard, so what another app copied since goes with it.
 */
internal fun forgetCopied(context: Context) {
    if (!secretCopied) return
    secretCopied = false
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) clipboard.clearPrimaryClip() else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
    }
}
