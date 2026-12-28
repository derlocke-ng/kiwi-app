package io.github.derlocke_ng.kiwi.ui

import android.Manifest
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as Ink
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Recovery
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date

/** A new recovery key, shown once: its QR code, its letters, what it can do in the wrong hands, and the way onto paper. */
@Composable
internal fun RecoveryPaper(secret: String) {
    val context = LocalContext.current
    val code = remember(secret) { qrOf(secret) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (code != null) {
                Image(
                    code, contentDescription = null, filterQuality = FilterQuality.None,
                    modifier = Modifier.background(Color.White, RoundedCornerShape(12.dp)).padding(14.dp).size(190.dp),
                )
            }
            Text(Recovery.grouped(secret), Modifier.fillMaxWidth(), fontFamily = FontFamily.Monospace)
        }
    }
    Text(stringResource(R.string.recovery_print_warn))
    Button(onClick = { context.printRecovery(secret) }) { Text(stringResource(R.string.recovery_print)) }
    Text(stringResource(R.string.recovery_print_where), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

/** The recovery key where one is asked for: its printed QR code scanned, or its letters typed. */
@Composable
internal fun RecoveryKeyField(key: String, wrong: String?, enabled: Boolean, onKey: (String) -> Unit) {
    // one that is there already and right stays folded: its last characters tell which it is
    var typing by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> scanning = allowed; if (!allowed) typing = true }
    if (scanning) {
        ScanRecoveryKey(onCancel = { scanning = false }) { scanning = false; typing = false; onKey(it) }
    }
    val scan: @Composable () -> Unit = { Button(onClick = { camera.launch(Manifest.permission.CAMERA) }, enabled = enabled) { Text(stringResource(R.string.recovery_key_scan)) } }
    if (!typing && (key.isEmpty() || Recovery.whole(key))) {
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.recovery_key), fontWeight = FontWeight.SemiBold)
                Text(
                    wrong ?: if (key.isEmpty()) stringResource(R.string.recovery_key_how) else stringResource(R.string.recovery_key_have, Recovery.tidy(key).takeLast(4)),
                    color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    scan()
                    OutlinedButton(onClick = { typing = true }, enabled = enabled) { Text(stringResource(if (key.isEmpty()) R.string.recovery_key_type else R.string.change)) }
                }
            }
        }
        return
    }
    val mistyped = Recovery.mistyped(key)
    OutlinedTextField(
        value = key,
        onValueChange = { typing = true; onKey(it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.recovery_key)) },
        supportingText = { Text(wrong ?: stringResource(if (mistyped) R.string.recovery_key_mistyped else R.string.recovery_key_starts)) },
        isError = wrong != null || mistyped || key.length >= 15 && !Recovery.looksRight(key),
        enabled = enabled,
        maxLines = 4,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
    )
    scan()
}

/** The camera over the whole screen, until it reads a recovery key; any other code is passed over. */
@Composable
private fun ScanRecoveryKey(onCancel: () -> Unit, onKey: (String) -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { onCancel() }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Scanner(onText = { text -> Recovery.scanned(text)?.let(onKey) }, modifier = Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.recovery_key_hold), color = Color.White)
                Button(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

/** What stands on the paper, in its order. */
internal class PaperWords(val title: String, val what: String, val keep: String, val warn: String, val date: String, val network: String, val older: String)

/**
 * The paper, [width] by [height] points (72 an inch) from the corner: the words, the QR code five centimetres wide at
 * least, and the key's letters in groups of four. Black on white, whatever the phone's theme.
 */
internal fun drawRecoveryPaper(canvas: Canvas, width: Float, height: Float, secret: String, words: PaperWords) {
    val side = width * 0.09f
    val room = width - 2 * side
    val plain = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ink.BLACK; textSize = 12f }
    val strong = Paint(plain).apply { textSize = 24f; typeface = Typeface.DEFAULT_BOLD }
    val letters = Paint(plain).apply { typeface = Typeface.MONOSPACE; textSize = 14f }
    canvas.drawColor(Ink.WHITE)
    var y = height * 0.09f + strong.textSize
    canvas.drawText(words.title, side, y, strong)
    y += 24f
    for (line in listOf(words.what, words.warn, words.keep)) for (part in wrapped(line, plain, room)) { canvas.drawText(part, side, y, plain); y += 17f }
    y += 12f
    val matrix = QRCodeWriter().encode(secret, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q, EncodeHintType.MARGIN to 0))
    val module = minOf(room, 200f) / matrix.width
    // one shape for all of it, without antialiasing: drawn one by one, white hairlines would print between the modules
    val shape = Path()
    for (row in 0 until matrix.height) for (col in 0 until matrix.width) if (matrix[col, row]) {
        shape.addRect(side + col * module, y + row * module, side + (col + 1) * module, y + (row + 1) * module, Path.Direction.CW)
    }
    canvas.drawPath(shape, Paint().apply { color = Ink.BLACK })
    y += matrix.height * module + 32f
    for (part in wrapped(Recovery.grouped(secret), letters, room)) { canvas.drawText(part, side, y, letters); y += 21f }
    y += 12f
    // whose it is, a person writes there: a paper somebody finds does not say what it opens
    canvas.drawText(words.network, side, y, plain)
    canvas.drawLine(side + plain.measureText(words.network) + 6f, y + 2f, side + minOf(room, 300f), y + 2f, plain)
    y += 24f
    for (line in listOf(words.date, words.older)) { canvas.drawText(line, side, y, plain); y += 17f }
}

/** [text] in lines no wider than [room], broken at its spaces. */
private fun wrapped(text: String, paint: Paint, room: Float): List<String> {
    val lines = mutableListOf("")
    for (word in text.split(' ')) {
        val longer = if (lines.last().isEmpty()) word else lines.last() + " " + word
        if (paint.measureText(longer) <= room || lines.last().isEmpty()) lines[lines.size - 1] = longer else lines += word
    }
    return lines
}

private fun Context.paperWords() = PaperWords(
    getString(R.string.recovery_paper_title), getString(R.string.recovery_paper_what), getString(R.string.recovery_paper_keep),
    getString(R.string.recovery_print_warn), getString(R.string.recovery_paper_date, DateFormat.getDateInstance(DateFormat.LONG).format(Date())),
    getString(R.string.recovery_paper_network), getString(R.string.recovery_paper_older),
)

/** Android's own print screen with the one page. Nothing of it is written to a file by Kiwi. */
private fun Context.printRecovery(secret: String) {
    val words = paperWords()
    val name = words.title
    val adapter = object : PrintDocumentAdapter() {
        private var page: PrintAttributes? = null

        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal?, done: LayoutResultCallback, extras: Bundle?) {
            if (cancel?.isCanceled == true) return done.onLayoutCancelled()
            val changed = page != new
            page = new
            done.onLayoutFinished(PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build(), changed)
        }

        override fun onWrite(pages: Array<out PageRange>, to: ParcelFileDescriptor, cancel: CancellationSignal?, done: WriteResultCallback) {
            val attributes = page ?: return done.onWriteFailed(null)
            val document = PrintedPdfDocument(this@printRecovery, attributes)
            try {
                val sheet = document.startPage(0)
                val at = sheet.info.contentRect
                sheet.canvas.translate(at.left.toFloat(), at.top.toFloat())
                drawRecoveryPaper(sheet.canvas, at.width().toFloat(), at.height().toFloat(), secret, words)
                document.finishPage(sheet)
                FileOutputStream(to.fileDescriptor).use { document.writeTo(it) }
                done.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                done.onWriteFailed(null)
            } finally {
                document.close()
            }
        }
    }
    runCatching { getSystemService(PrintManager::class.java)?.print(name, adapter, null) }
}
