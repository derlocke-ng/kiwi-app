package io.github.derlocke_ng.kiwi

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import io.github.derlocke_ng.kiwi.core.NetworkBackup
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * A network backup the owner chose in the phone's files, whole in memory: a few hundred KB, and never more than kiwi-server takes.
 * The app the file comes from may stop sending it (a cloud's, offline): given up after [deadlineMs], so Restore is not stuck.
 */
internal object BackupFile {
    fun read(files: ContentResolver, uri: Uri, most: Int = NetworkBackup.MOST, deadlineMs: Long = 60_000): NetworkBackup {
        val opened = java.util.concurrent.atomic.AtomicReference<java.io.InputStream?>()
        val read = java.util.concurrent.CompletableFuture<NetworkBackup>()
        Thread({
            runCatching { whole(files, uri, most, opened) }.fold(read::complete, read::completeExceptionally)
        }, "kiwi-backup").apply { isDaemon = true }.start()
        return try {
            read.get(deadlineMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            runCatching { opened.get()?.close() }
            throw IOException("the file did not come")
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause as? IOException ?: IOException(e.cause)
        }
    }

    private fun whole(files: ContentResolver, uri: Uri, most: Int, opened: java.util.concurrent.atomic.AtomicReference<java.io.InputStream?>): NetworkBackup {
        val name = runCatching {
            files.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "fleet.tar"
        val out = ByteArrayOutputStream()
        (files.openInputStream(uri)?.also(opened::set) ?: throw IOException("no such file")).use { from ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = from.read(buf)
                if (n < 0) break
                if (out.size() + n > most) throw IOException("too large for a network backup")
                out.write(buf, 0, n)
            }
        }
        if (out.size() == 0) throw IOException("empty")
        return NetworkBackup(name, out.toByteArray())
    }
}
