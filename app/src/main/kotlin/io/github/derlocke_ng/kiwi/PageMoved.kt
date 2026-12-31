package io.github.derlocke_ng.kiwi

import android.content.Context
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.unlock.Watcher
import java.net.URI

/** What is kept by the control page's address goes along to its new one: by the session as by the look of a closed Kiwi. A new such thing belongs here. */
internal object PageMoved {
    /** Blocks: storage. */
    fun keep(context: Context, from: Membership, to: Membership) {
        if (from.url == to.url) return
        val lan = context.getSharedPreferences("control-lan", Context.MODE_PRIVATE)
        lan.getString(from.url, null)?.let { lan.edit().putString(to.url, it).remove(from.url).apply() }
        val places = context.getSharedPreferences("places", Context.MODE_PRIVATE)
        if (places.contains(from.url)) places.edit().putBoolean(to.url, places.getBoolean(from.url, false)).remove(from.url).apply()
        Watcher.moved(context, from, to)
        val (was, host) = listOf(from, to).map { runCatching { URI(it.url).host }.getOrNull().orEmpty() }
        if (was.isNotEmpty() && host.isNotEmpty()) (context.applicationContext as? KiwiApplication)?.vpn?.homeMoved(was, host)
    }
}
