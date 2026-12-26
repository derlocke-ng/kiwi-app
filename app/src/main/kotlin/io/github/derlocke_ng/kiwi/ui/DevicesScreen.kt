package io.github.derlocke_ng.kiwi.ui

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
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
    onThrough: ((name: String, everything: Boolean) -> Unit)? = null,
    onRemove: ((name: String) -> Unit)? = null,
    onDesktops: (() -> Unit)? = null,
) {
    // a ⋮ entry that asks first: "what|name|split"
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    asking?.let { what ->
        val (op, name, split) = what.split('|').let { Triple(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }
        ConfirmAction(
            if (op == "remove") stringResource(R.string.device_remove_confirm, name) else stringResource(if (split == "true") R.string.device_to_full_ask else R.string.device_to_split_ask, name),
            onYes = { asking = null; if (op == "remove") onRemove?.invoke(name) else onThrough?.invoke(name, split == "true") },
            onNo = { asking = null },
        )
    }
    LaunchedEffect(Unit) { onRead() }
    var name by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable(devices.value?.defaultGroup) { mutableStateOf(devices.value?.defaultGroup.orEmpty()) }
    var through by rememberSaveable { mutableStateOf(Through.Network) }
    PullRefresh(loading = devices.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) { Title(stringResource(R.string.devices)) }
            // as Kiwi Server's Devices: the desktops beside the VPN's devices
            onDesktops?.let {
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.computers)) },
                    supportingContent = { Text(stringResource(R.string.computers_short)) },
                    leadingContent = { androidx.compose.material3.Icon(AreaIcons["screen"], contentDescription = null) },
                    trailingContent = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    modifier = Modifier.clickable(onClick = it),
                )
            }
            Trouble(devices.problem, devices.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            val list = devices.value
            // adding comes first: with many devices the list is long
            var adding by rememberSaveable { mutableStateOf(false) }
            if (!adding) {
                OutlinedButton(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(stringResource(R.string.devices_add)) }
            } else {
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
                    Text(stringResource(R.string.who_group), style = MaterialTheme.typography.labelLarge)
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
            if (list != null) {
                if (list.devices.isEmpty()) Text(stringResource(R.string.devices_none), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (list.rows.isEmpty()) {
                    // an older control node: names only
                    list.devices.forEach { device ->
                        ListItem(
                            headlineContent = { Text(device) },
                            supportingContent = if (device == thisPhone) ({ Text(stringResource(R.string.this_phone)) }) else null,
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                            modifier = Modifier.clickable { onDevice(device) },
                        )
                    }
                } else {
                    // as the Devices page: by the site of the master each connects to, then by group
                    var find by rememberSaveable { mutableStateOf("") }
                    if (list.rows.size > 8) {
                        OutlinedTextField(
                            find, { find = it.trim() }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            label = { Text(stringResource(R.string.devices_find)) }, singleLine = true,
                        )
                    }
                    val shown = list.rows.filter { r -> find.isEmpty() || r.name.contains(find, true) || r.address.startsWith(find) || r.places.any { it.second.startsWith(find) } }
                    val sites = shown.groupBy { it.site }.toSortedMap(compareBy<String> { it.lowercase() }.thenBy { it })
                    val split = stringResource(R.string.vpn_network)
                    val everything = stringResource(R.string.vpn_everything)
                    sites.forEach { (site, rows) ->
                        if (sites.size > 1) {
                            Text(
                                stringResource(R.string.site_of, site.ifEmpty { "?" }, rows.size),
                                Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        rows.sortedWith(compareBy({ it.group.ifEmpty { "~" } }, { it.name })).forEach { r ->
                            ListItem(
                                headlineContent = { Text(r.name) },
                                supportingContent = {
                                    Text(
                                        listOfNotNull(
                                            stringResource(R.string.this_phone).takeIf { r.name == thisPhone },
                                            r.group.takeIf { it.isNotEmpty() },
                                            (r.places.takeIf { it.size > 1 }?.joinToString(", ") { it.second } ?: r.address).takeIf { it.isNotEmpty() },
                                            if (r.split) split else everything,
                                        ).joinToString(" · "),
                                    )
                                },
                                // the control page's ⋮ for a device: its QR code, the other tunnel, Remove
                                trailingContent = {
                                    RowMenu(
                                        listOfNotNull(
                                            stringResource(R.string.device_show_qr) to { onDevice(r.name) },
                                            // this phone's own tunnel is changed on its VPN screen, which takes the new config
                                            onThrough?.takeIf { r.name != thisPhone }?.let { stringResource(if (r.split) R.string.device_to_full else R.string.device_to_split) to { asking = "through|${r.name}|${r.split}" } },
                                            onRemove?.let { stringResource(R.string.device_remove_ask_label) to { asking = "remove|${r.name}|" } },
                                        ),
                                        enabled = !busy,
                                    )
                                },
                                modifier = Modifier.clickable { onDevice(r.name) },
                            )
                        }
                    }
                }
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
    blocks: Boolean = false,
) {
    LaunchedEffect(name) { if (device.value?.name != name) onRead() }
    var removing by rememberSaveable { mutableStateOf(false) }
    // this phone blocks all that goes beside its VPN: a split tunnel leaves it without the Internet, asked first as on the VPN's page
    var splitting by rememberSaveable { mutableStateOf(false) }
    if (splitting) {
        ConfirmAction(R.string.vpn_split_blocks_ask, onYes = { splitting = false; onThrough(false) }, onNo = { splitting = false })
    }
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
            KeepOutOfScreenshots()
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
                ThroughRow(way, selected = selected, enabled = !device.loading && !selected) {
                    if (way == Through.Network && thisPhone && blocks) splitting = true else onThrough(way == Through.Everything)
                }
            }
            Text(
                text = stringResource(R.string.device_through_after),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedButton(onClick = { removing = true }, enabled = !device.loading, modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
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
