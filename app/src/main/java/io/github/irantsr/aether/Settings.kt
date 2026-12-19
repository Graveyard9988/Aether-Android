package io.github.irantsr.aether

import android.content.Context

data class Country(val code: String, val nameEn: String, val nameFa: String) {
    val flag: String
        get() = code.uppercase().map { ch ->
            String(Character.toChars(0x1F1E6 + (ch - 'A')))
        }.joinToString("")
}

object Settings {
    const val PREFS = "aether_settings"
    val MODES = listOf(
        "MASQUE HTTP/3 — foreign exit (handshake-via)",
        "MASQUE HTTP/3",
        "MASQUE HTTP/2",
        "WireGuard",
        "gool — WireGuard over MASQUE",
        "gool-classic — nested WireGuard",
        "mim — MASQUE in MASQUE", "MASQUE automatic", "mim HTTP/2"
    )
    val MODE_SHORT = listOf(
        "MASQUE h3 ✦", "MASQUE h3", "MASQUE h2", "WireGuard",
        "gool", "gool-classic", "mim", "Auto", "mim HTTP/2"
    )
    val MODE_DESC = listOf(
        "Foreign exit IP — handshake abroad, traffic direct",
        "MASQUE over HTTP/3 (QUIC)",
        "MASQUE over HTTP/2 (TCP)",
        "Classic WireGuard tunnel",
        "WireGuard inside MASQUE — NAT64 exit country",
        "Nested WireGuard (warp-in-warp)",
        "MASQUE inside MASQUE", "Automatic MASQUE transport", "mim HTTP/2"
    )
    val NAT64 = listOf("Auto", "NL", "GB", "FI", "US", "off", "DE")
    val SCAN = listOf("balanced", "turbo", "thorough", "stealth", "ironclad", "verified")
    val NOIZE = listOf("balanced", "light", "aggressive", "off", "dtls", "stun", "0rtt", "dns", "ntp", "ikev2", "quic", "stealth", "firewall")

    /**
     * Countries Psiphon can actually leave from, as reported by the core in
     * the log ("psiphon can leave from: AT AU BE BR CA CH CZ DE DK ES FR GB
     * ID IE IN IT JP LT NL NO PL RO RS SE SG US"). Aether passes a two-letter
     * --handshake-via value straight to psiphon-tunnel-core as EgressRegion,
     * so only these 26 are offered in the picker.
     */
    val HANDSHAKE_COUNTRIES = listOf(
        Country("AT", "Austria", "اتریش"),
        Country("AU", "Australia", "استرالیا"),
        Country("BE", "Belgium", "بلژیک"),
        Country("BR", "Brazil", "برزیل"),
        Country("CA", "Canada", "کانادا"),
        Country("CH", "Switzerland", "سوئیس"),
        Country("CZ", "Czechia", "چک"),
        Country("DE", "Germany", "آلمان"),
        Country("DK", "Denmark", "دانمارک"),
        Country("ES", "Spain", "اسپانیا"),
        Country("FR", "France", "فرانسه"),
        Country("GB", "United Kingdom", "بریتانیا"),
        Country("ID", "Indonesia", "اندونزی"),
        Country("IE", "Ireland", "ایرلند"),
        Country("IN", "India", "هند"),
        Country("IT", "Italy", "ایتالیا"),
        Country("JP", "Japan", "ژاپن"),
        Country("LT", "Lithuania", "لیتوانی"),
        Country("NL", "Netherlands", "هلند"),
        Country("NO", "Norway", "نروژ"),
        Country("PL", "Poland", "لهستان"),
        Country("RO", "Romania", "رومانی"),
        Country("RS", "Serbia", "صربستان"),
        Country("SE", "Sweden", "سوئد"),
        Country("SG", "Singapore", "سنگاپور"),
        Country("US", "United States", "آمریکا")
    )

    fun country(code: String): Country? =
        HANDSHAKE_COUNTRIES.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }

    /** Flag emoji for any two-letter code (e.g. NAT64 countries like FI). */
    fun flag(code: String): String = Country(code.trim(), "", "").flag

    /**
     * A saved two-letter code that is no longer offered falls back to DE.
     * Custom proxy values (anything that is not a bare two-letter code)
     * pass through untouched.
     */
    fun normalizeHandshake(value: String): String {
        val v = value.trim()
        return if (v.length == 2 && v.all { it.isLetter() } && country(v) == null) "DE" else v
    }

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
