package io.github.derlocke_ng.kiwi.core

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** [bytes] in this file, on the disk before they replace the old ones, in one step: a cut never leaves neither. */
fun File.replaceWith(bytes: ByteArray) {
    val next = File(parentFile, "$name.new")
    FileOutputStream(next).use { out ->
        out.write(bytes)
        out.fd.sync()
    }
    Files.move(next.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}
