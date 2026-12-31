package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.MediaFetch
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.DesktopInstall
import io.github.derlocke_ng.kiwi.core.MediaInfo
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/**
 * A desktop: its install media (Fedora's installer with Kiwi Agent, made on the control node,
 * fetched to the phone for a stick) and how it is installed, as its Settings' Installation.
 */
@Composable
fun DesktopScreen(
    name: String,
    install: Shown<DesktopInstall>?,
    wrong: Map<String, String>,
    media: MediaInfo?,
    fetch: MediaFetch?,
    starting: Boolean,
    onRead: () -> Unit,
    onSave: (changes: Map<String, String>, network: Triple<String, String, String>?, dhcp: Boolean?, wifiSsid: String?, wifiPassword: String, noWifi: Boolean) -> Unit,
    onMedia: (make: Boolean) -> Unit,
    onFetch: () -> Unit,
    onStopFetch: () -> Unit,
    computer: io.github.derlocke_ng.kiwi.core.Computer? = null,
    onOrder: ((what: String) -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    firstTab: Int = 0,
    busy: Boolean = false,
    said: String? = null,
    problem: io.github.derlocke_ng.kiwi.core.Problem? = null,
    detail: String? = null,
) {
    LaunchedEffect(name) { onRead() }
    var removing by rememberSaveable { mutableStateOf(false) }
    if (removing) ConfirmAction(R.string.desktop_remove_ask, name, onYes = { removing = false; onRemove?.invoke() }, onNo = { removing = false })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) { Title(name) }
        // as Kiwi Server's desktop page: how it is, Update OS and Apply profile, the rarer ones in its ⋮
        computer?.let { c ->
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(if (c.clock != null) State.Bad else if (c.unsynced) State.Warn else if (c.state == "on") State.Ok else State.Unknown)
                Text(
                    listOfNotNull(
                        c.clockWords(),
                        stringResource(if (c.state == "on") R.string.computer_on else if (c.state == "never") R.string.computer_never else R.string.computer_away_short).takeIf { c.clock == null },
                        c.os.takeIf { it.isNotEmpty() },
                        stringResource(R.string.computer_managed).takeIf { c.managed },
                    ).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onOrder != null && computer != null && computer.state != "never") {
                OutlinedButton(onClick = { onOrder("update") }, enabled = !busy) { Text(stringResource(R.string.computer_update)) }
                OutlinedButton(onClick = { onOrder("profile") }, enabled = !busy) { Text(stringResource(R.string.computer_profile)) }
            }
            Spacer(Modifier.weight(1f))
            if (onRemove != null) RowMenu(listOf(stringResource(R.string.remove) + "…" to { removing = true }), enabled = !busy)
        }
        // what came of an order or a removal, here where it was asked
        if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        said?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.primary) }
        Trouble(problem, detail, Modifier.padding(horizontal = 16.dp))
        var tab by rememberSaveable(name) { mutableStateOf(firstTab) }
        androidx.compose.material3.SecondaryTabRow(selectedTabIndex = tab) {
            listOf(R.string.tab_overview, R.string.settings).forEachIndexed { i, label ->
                androidx.compose.material3.Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(label)) })
            }
        }
        if (tab == 0) {
            MediaSection(media, fetch, starting, onMedia, onFetch, onStopFetch, R.string.media_what_desktop)
            return@Column
        }
        Heading(R.string.desktop_install)
        Trouble(install?.problem, install?.detail, Modifier.padding(horizontal = 16.dp))
        val i = install?.value
        if (i == null) {
            if (install?.loading != false) BigLoading(Modifier.height(240.dp))
            return@Column
        }
        InstallForm(i, wrong, install.loading, onSave)
    }
}

/** Its install media: none, being made, ready to download (resumed, its sum checked), dropped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MediaSection(media: MediaInfo?, fetch: MediaFetch?, starting: Boolean, onMedia: (Boolean) -> Unit, onFetch: () -> Unit, onStop: () -> Unit, what: Int) {
    Heading(R.string.media)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (media == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        if (media.state == "absent" || media.state == "unknown") {
            Text(stringResource(R.string.media_unknown), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Text(
            when (media.state) {
                "ready" -> stringResource(R.string.media_ready, media.file, sizeWords(media.size ?: 0))
                "building" -> stringResource(R.string.media_building)
                else -> stringResource(R.string.media_none)
            },
        )
        if (fetch != null) {
            when (fetch.state) {
                "running" -> {
                    Text(stringResource(R.string.media_fetching, fetch.file, sizeWords(fetch.done), sizeWords(fetch.total)), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { if (fetch.total > 0) fetch.done.toFloat() / fetch.total else 0f }, modifier = Modifier.fillMaxWidth())
                }
                "done" -> Text(stringResource(R.string.media_fetched, fetch.file), color = State.Ok.tone().color)
                "done-own" -> Text(stringResource(R.string.media_fetched_own, fetch.file), color = State.Ok.tone().color)
                else -> Trouble(fetch.problem, null)
            }
        }
        if (media.state == "ready") Text(stringResource(what), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                fetch?.state == "running" -> OutlinedButton(onClick = onStop) { Text(stringResource(R.string.media_stop)) }
                media.state == "ready" -> Button(onClick = onFetch) { Text(stringResource(R.string.media_download)) }
                media.state == "none" -> Button(onClick = { onMedia(true) }, enabled = !starting) { Text(stringResource(R.string.media_make)) }
            }
            if (media.state == "ready" && fetch?.state != "running") OutlinedButton(onClick = { onMedia(false) }, enabled = !starting) { Text(stringResource(R.string.media_drop)) }
        }
    }
}

/** A download of install media under way or ended, on its own (above the page's Install media): how far, Stop. */
@Composable
internal fun MediaFetchLine(fetch: MediaFetch, onStop: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (fetch.state) {
            "running" -> {
                Text(stringResource(R.string.media_fetching, fetch.file, sizeWords(fetch.done), sizeWords(fetch.total)), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { if (fetch.total > 0) fetch.done.toFloat() / fetch.total else 0f }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = onStop) { Text(stringResource(R.string.media_stop)) }
            }
            "done" -> Text(stringResource(R.string.media_fetched, fetch.file), color = State.Ok.tone().color)
            "done-own" -> Text(stringResource(R.string.media_fetched_own, fetch.file), color = State.Ok.tone().color)
            "stopped" -> Text(stringResource(R.string.media_stopped), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> Trouble(fetch.problem, null)
        }
    }
}

/** How it is installed: only what changed is saved; a password is never shown, only typed anew. */
@Composable
private fun InstallForm(
    i: DesktopInstall,
    wrong: Map<String, String>,
    busy: Boolean,
    onSave: (changes: Map<String, String>, network: Triple<String, String, String>?, dhcp: Boolean?, wifiSsid: String?, wifiPassword: String, noWifi: Boolean) -> Unit,
) {
    var system by rememberSaveable(i) { mutableStateOf(i.system) }
    var keymap by rememberSaveable(i) { mutableStateOf(i.keymap) }
    var timezone by rememberSaveable(i) { mutableStateOf(i.timezone) }
    var lang by rememberSaveable(i) { mutableStateOf(i.lang) }
    var disk by rememberSaveable(i) { mutableStateOf(i.disk) }
    var diskKey by rememberSaveable(i) { mutableStateOf(i.diskKey) }
    var dhcp by rememberSaveable(i) { mutableStateOf(i.dhcp) }
    var address by rememberSaveable(i) { mutableStateOf(i.address) }
    var gateway by rememberSaveable(i) { mutableStateOf(i.gateway) }
    var dns by rememberSaveable(i) { mutableStateOf(i.dns) }
    var wifi by rememberSaveable(i) { mutableStateOf(i.wifiSsid != null) }
    var ssid by rememberSaveable(i) { mutableStateOf(i.wifiSsid.orEmpty()) }
    var adminKey by rememberSaveable(i) { mutableStateOf(i.adminKey) }
    // passwords are typed anew, never kept in saved state
    var wifiPassword by remember(i) { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (i.systems.isNotEmpty()) {
            Text(stringResource(R.string.desktop_system), fontWeight = FontWeight.SemiBold)
            i.systems.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { system = c.value }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = system == c.value, onClick = { system = c.value })
                    Text(c.label)
                }
            }
        }
        Line(R.string.desktop_keymap, keymap, wrong["keymap"]) { keymap = it }
        Line(R.string.desktop_timezone, timezone, wrong["timezone"]) { timezone = it }
        Line(R.string.desktop_lang, lang, wrong["lang"]) { lang = it }
        // its disk, as the page: every disk wiped, or only the one named
        Text(stringResource(R.string.desktop_disk), fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().clickable { disk = "all" }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = disk == "all", onClick = { disk = "all" })
            Text(stringResource(R.string.desktop_disk_all))
        }
        Row(Modifier.fillMaxWidth().clickable { if (disk == "all") disk = "" }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = disk != "all", onClick = { if (disk == "all") disk = "" })
            Text(stringResource(R.string.desktop_disk_one))
        }
        if (disk != "all") Line(R.string.desktop_disk_path, disk, wrong["disk"]) { disk = it }
        // who keeps its LUKS password
        Text(stringResource(R.string.desktop_disk_key), fontWeight = FontWeight.SemiBold)
        listOf("network" to R.string.desktop_disk_key_network, "own" to R.string.desktop_disk_key_own).forEach { (value, label) ->
            Row(Modifier.fillMaxWidth().clickable { diskKey = value }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = diskKey == value, onClick = { diskKey = value })
                Text(stringResource(label))
            }
        }
        wrong["disk_key"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        ListItem(
            modifier = Modifier.turns(dhcp, onChange = { dhcp = it }),
            headlineContent = { Text(stringResource(R.string.desktop_dhcp)) },
            trailingContent = { Switch(checked = dhcp, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        if (!dhcp) {
            Line(R.string.desktop_address, address, wrong["network"]) { address = it }
            Line(R.string.desktop_gateway, gateway, null) { gateway = it }
            Line(R.string.desktop_dns, dns, null) { dns = it }
        }
        ListItem(
            modifier = Modifier.turns(wifi, onChange = { wifi = it }),
            headlineContent = { Text(stringResource(R.string.desktop_wifi)) },
            trailingContent = { Switch(checked = wifi, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        if (wifi) {
            Line(R.string.desktop_ssid, ssid, wrong["wifi"]) { ssid = it }
            KeepOutOfScreenshots()
            OutlinedTextField(
                value = wifiPassword,
                onValueChange = { wifiPassword = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.desktop_wifi_password)) },
                supportingText = { Text(stringResource(if (i.wifiPasswordSet) R.string.settings_secret_set else R.string.desktop_wifi_password_what)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            )
        }
        Line(R.string.desktop_admin_key, adminKey, wrong["admin_key"]) { adminKey = it }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(
            onClick = {
                val changes = buildMap {
                    if (system != i.system) put("system", system)
                    if (keymap != i.keymap) put("keymap", keymap)
                    if (timezone != i.timezone) put("timezone", timezone)
                    if (lang != i.lang) put("lang", lang)
                    if (disk != i.disk) put("disk", disk)
                    if (adminKey != i.adminKey) put("admin_key", adminKey)
                    if (diskKey != i.diskKey) put("disk_key", diskKey)
                }
                val netChanged = dhcp != i.dhcp || (!dhcp && (address != i.address || gateway != i.gateway || dns != i.dns))
                val wifiChanged = wifi != (i.wifiSsid != null) || (wifi && (ssid != i.wifiSsid.orEmpty() || wifiPassword.isNotEmpty()))
                onSave(
                    changes,
                    if (netChanged && !dhcp) Triple(address, gateway, dns) else null,
                    if (netChanged && dhcp) true else null,
                    if (wifiChanged && wifi) ssid else null,
                    wifiPassword,
                    wifiChanged && !wifi,
                )
            },
            enabled = !busy,
        ) { Text(stringResource(R.string.save)) }
        Text(stringResource(R.string.desktop_install_next), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Line(label: Int, value: String, wrong: String?, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        supportingText = wrong?.let { { Text(it) } },
        isError = wrong != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
    )
}
