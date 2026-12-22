package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R

/**
 * What Kiwi is made of: [name], its [licence], the licence's [text] (`assets/licences/TEXT.txt`), and the Maven
 * groups (or `group:artifact`) it ships [from]; none where another library carries it. LicencesTest holds that every
 * library in the release has its entry.
 */
internal class Library(val name: String, val licence: String, val text: String, vararg val from: String)

private const val APACHE = "Apache 2.0"

internal val Libraries = listOf(
    Library("AndroidX, Jetpack Compose, CameraX", APACHE, "apache", "androidx"),
    Library("atomicfu, coroutines, serialization", APACHE, "apache", "org.jetbrains.kotlinx"),
    Library("Bouncy Castle", "MIT", "bouncycastle", "org.bouncycastle"),
    Library("Checker Framework qualifiers", "MIT", "checker", "org.checkerframework"),
    Library("Dagger, AutoValue, Error Prone, J2ObjC", APACHE, "apache", "com.google.dagger", "com.google.auto.value", "com.google.errorprone", "com.google.j2objc"),
    Library("FindBugs annotations, JSpecify", APACHE, "apache", "com.google.code.findbugs", "org.jspecify"),
    Library("Go", "BSD", "go"),
    Library("Guava", APACHE, "apache", "com.google.guava"),
    Library("HKDF", APACHE, "apache", "at.favre.lib"),
    Library("JSch, with JZlib and jBCrypt", "BSD, ISC", "jsch", "com.github.mwiede"),
    Library("kage", APACHE, "apache", "com.github.android-password-store"),
    Library("Kotlin", APACHE, "apache", "org.jetbrains.kotlin", "org.jetbrains:annotations"),
    Library("kotlin-result", "ISC", "kotlin-result", "com.michael-bull.kotlin-result"),
    Library("libyuv", "BSD", "libyuv"),
    Library("OkHttp, Okio", APACHE, "apache", "com.squareup.okhttp3", "com.squareup.okio"),
    Library("Public Suffix List", "MPL 2.0", "publicsuffix"),
    Library("javax.inject, jakarta.inject", APACHE, "apache", "javax.inject", "jakarta.inject"),
    Library("WireGuard for Android", APACHE, "apache", "com.wireguard.android"),
    Library("wireguard-go", "MIT", "wireguard-go"),
    Library("ZXing", APACHE, "apache", "com.google.zxing"),
).sortedBy { it.name.lowercase() }

/** Kiwi's own source: the licence asks that whoever has the app finds it. */
internal const val KIWI_SOURCE = "https://github.com/${io.github.derlocke_ng.kiwi.BuildConfig.KIWI_ORG}/kiwi-app"

/** What Kiwi connects to and keeps (PRIVACY.md): the stores ask that the app leads there. */
internal const val KIWI_PRIVACY = "$KIWI_SOURCE/blob/main/PRIVACY.md"

/** The version of the app on the phone. */
@Composable
internal fun kiwiVersion(): String {
    val context = LocalContext.current
    return remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
}

/** About Kiwi: its version, its licence, its source, its privacy policy, and the libraries in it with theirs. */
@Composable
internal fun AboutScreen(onText: (String) -> Unit, onLink: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.about))
            Text(stringResource(R.string.version, kiwiVersion()), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LicenceRow(stringResource(R.string.licence), "GPL-3.0-or-later") { onText("kiwi") }
        LinkRow(stringResource(R.string.source_code), KIWI_SOURCE.removePrefix("https://")) { onLink(KIWI_SOURCE) }
        LinkRow(stringResource(R.string.privacy), stringResource(R.string.privacy_what)) { onLink(KIWI_PRIVACY) }
        Text(
            stringResource(R.string.licences), Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
        )
        Libraries.forEach { l -> LicenceRow(l.name, l.licence) { onText(l.text) } }
    }
}

/** A row that opens in the browser. */
@Composable
private fun LinkRow(name: String, what: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Text(what) },
        trailingContent = { Icon(AreaIcons["out"], contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun LicenceRow(name: String, licence: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Text(licence) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** A licence's text, its lines wrapped to the phone: a paragraph of the file is one here. */
@Composable
internal fun LicenceScreen(text: String) {
    val context = LocalContext.current
    val paragraphs = remember(text) {
        // only the texts listed: never a path from elsewhere
        val known = text == "kiwi" || Libraries.any { it.text == text }
        paragraphsOf(if (known) context.assets.open("licences/$text.txt").bufferedReader().use { it.readText() } else "")
    }
    SelectionContainer {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            items(paragraphs) { Text(it, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** The paragraphs of a licence's file, each on one line: the words stay as they are. */
internal fun paragraphsOf(text: String): List<String> =
    text.split(Regex("\\n[ \\t]*\\n")).map { p -> p.lines().joinToString(" ") { it.trim() }.trim() }.filter { it.isNotEmpty() }
