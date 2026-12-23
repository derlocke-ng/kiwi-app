package io.github.derlocke_ng.kiwi

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import io.github.derlocke_ng.kiwi.core.NetworkBackup
import java.io.ByteArrayOutputStream
import java.io.IOException

/** A network backup the owner chose in the phone's files, whole in memory: a few hundred KB, and never more than kiwi-server takes. */
internal object BackupFile {
    fun read(files: ContentResolver, uri: Uri, most: Int = NetworkBackup.MOST): NetworkBackup {
        val name = runCatching {
            files.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "fleet.tar"
        val out = ByteArrayOutputStream()
        (files.openInputStream(uri) ?: throw IOException("no such file")).use { from ->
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
