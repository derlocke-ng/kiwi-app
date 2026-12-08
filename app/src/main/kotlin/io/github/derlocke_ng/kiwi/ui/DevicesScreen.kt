package io.github.derlocke_ng.kiwi.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.DeviceInfo
import io.github.derlocke_ng.kiwi.core.DeviceList
import io.github.derlocke_ng.kiwi.core.Through
import io.github.derlocke_ng.kiwi.core.isDeviceName

/** The phones and laptops on the VPN, and a new one added: with its name, its group and what goes through it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(
    devices: Shown<DeviceList>,
    thisPhone: String,
    busy: Boolean,
    onRead: () -> Unit,
    onAdd: (name: String, group: String, everything: Boolean) -> Unit,
    onDevice: (name: String) -> Unit,
) {
    LaunchedEffect(Unit) { onRead() }
    var name by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable(devices.value?.defaultGroup) { mutableStateOf(devices.value?.defaultGroup.orEmpty()) }
    var through by rememberSaveable { mutableStateOf(Through.Network) }
    PullToRefreshBox(isRefreshing = devices.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) { Title(stringResource(R.string.devices)) }
            Trouble(devices.problem, devices.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            val list = devices.value
            if (list != null) {
                if (list.devices.isEmpty()) Text(stringResource(R.string.devices_none), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                list.devices.forEach { device ->
                    ListItem(
                        headlineContent = { Text(device) },
                        supportingContent = if (device == thisPhone) ({ Text(stringResource(R.string.this_phone)) }) else null,
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        modifier = Modifier.clickable { onDevice(device) },
                    )
                }
            }
            Heading(R.string.devices_add)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val taken = name in list?.devices.orEmpty()
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.lowercase() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.devices_name)) },
                    supportingText = { Text(stringResource(if (taken) R.string.problem_device_exists else R.string.devices_name_how)) },
                    isError = name.isNotEmpty() && (!isDeviceName(name) || taken),
                    enabled = !busy,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                )
                val groups = list?.groups.orEmpty()
                if (groups.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        groups.forEach { g -> FilterChip(selected = g == group, onClick = { group = g }, label = { Text(g) }, enabled = !busy) }
                    }
                }
            }
            for (way in Through.entries) ThroughRow(way, selected = through == way, enabled = !busy && through != way) { through = way }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            Button(
                onClick = { onAdd(name, group, through == Through.Everything) },
                enabled = !busy && list != null && isDeviceName(name) && name !in list.devices,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.devices_add_it))
            }
        }
    }
}

/**
 * One device: its QR code for the WireGuard app (with its key inside, so the screen is kept out
 * of screenshots while it shows), what goes through its VPN, and Remove.
 */
@Composable
fun DeviceScreen(
    name: String,
    device: Shown<DeviceInfo>,
    thisPhone: Boolean,
    onRead: () -> Unit,
    onThrough: (everything: Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    LaunchedEffect(name) { if (device.value?.name != name) onRead() }
    var removing by rememberSaveable { mutableStateOf(false) }
    if (removing) {
        ConfirmAction(
            if (thisPhone) R.string.confirm_remove_this_phone else R.string.confirm_remove_device,
            name,
            onYes = { removing = false; onRemove() },
            onNo = { removing = false },
        )
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) { Title(name) }
        if (device.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Trouble(device.problem, device.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        val info = device.value?.takeIf { it.name == name }
        if (info != null) {
            val window = LocalActivity.current?.window
            DisposableEffect(window) {
                window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            }
            Text(
                text = stringResource(if (thisPhone) R.string.device_this_phone else R.string.device_scan_how),
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val code = remember(info.config) { qrOf(info.config) }
            if (code != null && !thisPhone) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = code,
                        contentDescription = stringResource(R.string.device_qr),
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp),
                    )
                }
            }
            Heading(R.string.vpn_through)
            for (way in Through.entries) {
                val selected = (way == Through.Network) == info.split
                ThroughRow(way, selected = selected, enabled = !device.loading && !selected) { onThrough(way == Through.Everything) }
            }
            Text(
                text = stringResource(R.string.device_through_after),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(onClick = { removing = true }, enabled = !device.loading, modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.device_remove), color = MaterialTheme.colorScheme.error)
        }
    }
}

/** A text as a QR code, black on white, one pixel a module: the screen scales it up without blurring. */
internal fun qrOf(text: String): ImageBitmap? = try {
    val matrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 0),
    )
    val picture = createBitmap(matrix.width, matrix.height)
    for (x in 0 until matrix.width) for (y in 0 until matrix.height) picture[x, y] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    picture.asImageBitmap()
} catch (e: Exception) {
    null
}
