package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.JsonPrimitive

/**
 * What the phone knows and a machine just installed does not: its time zone, the keyboard and the language of who
 * holds it (kiwi-server's page takes them from the browser the same way). Only what a Debian install knows: a
 * language it has no locale or layout for is left as the machine's own.
 */
object FromPhone {
    /** A language's layout and the countries it has a locale with, the first one where the phone's is none of them. */
    private class Tongue(val keyboard: String, vararg val countries: String)

    private val tongues = mapOf(
        "en" to Tongue("us", "US", "GB", "AU", "CA", "IE", "NZ", "ZA", "SG", "HK", "PH", "DK"),
        "de" to Tongue("de", "DE", "AT", "CH", "BE", "LU", "LI", "IT"),
        "fr" to Tongue("fr", "FR", "BE", "CA", "CH", "LU"),
        "it" to Tongue("it", "IT", "CH"),
        "es" to Tongue("es", "ES"),
        "pt" to Tongue("pt", "PT", "BR"),
        "nl" to Tongue("us", "NL", "BE"),
        "da" to Tongue("dk", "DK"),
        "sv" to Tongue("se", "SE", "FI"),
        "nb" to Tongue("no", "NO"),
        "fi" to Tongue("fi", "FI"),
        "pl" to Tongue("pl", "PL"),
        "cs" to Tongue("cz", "CZ"),
        "sk" to Tongue("sk", "SK"),
        "hu" to Tongue("hu", "HU"),
        "sl" to Tongue("si", "SI"),
        "hr" to Tongue("hr", "HR"),
        "ro" to Tongue("ro", "RO"),
        "tr" to Tongue("tr", "TR"),
    )

    /** A country whose layout is its own, whatever of its languages the phone speaks. */
    private val layouts = mapOf("en_GB" to "gb", "de_AT" to "at", "de_CH" to "ch", "fr_CH" to "ch", "it_CH" to "ch", "fr_BE" to "be", "nl_BE" to "be", "de_BE" to "be", "fr_CA" to "ca", "pt_BR" to "br", "sv_FI" to "fi")

    /** The answers by question id, from the phone's time [zone], [language] (`de`) and [country] (`AT`). */
    fun answers(zone: String, language: String, country: String): Map<String, String> {
        val tongue = tongues[language.lowercase()]
        val there = tongue?.let { t -> country.uppercase().takeIf { it in t.countries } ?: t.countries.first() }
        return buildMap {
            // a place, not an offset (GMT+02:00)
            if (Regex("[A-Z][A-Za-z_]+(/[A-Za-z0-9_+-]+)+").matches(zone) && !zone.startsWith("Etc/")) put("timezone", zone)
            if (tongue != null) {
                val locale = "${language.lowercase()}_$there"
                put("keyboard", layouts[locale] ?: tongue.keyboard)
                put("locale", "$locale.UTF-8")
            }
        }
    }
}

/** The form with [known] as the defaults of its questions, where the machine could not tell its own (its time zone is UTC). */
fun SetupForm.knowing(known: Map<String, String>): SetupForm {
    val all = steps.flatMap { it.questions }
    if (all.firstOrNull { it.id == "timezone" }?.defaultText !in setOf("UTC", "Etc/UTC")) return this
    val taken = known.filterKeys { id -> all.any { it.id == id } }
    if (taken.isEmpty()) return this
    return copy(
        steps = steps.map { s -> s.copy(questions = s.questions.map { q -> taken[q.id]?.let { q.copy(default = JsonPrimitive(it)) } ?: q }) },
        fromPhone = listOf("timezone", "keyboard", "locale").mapNotNull(taken::get),
    )
}
