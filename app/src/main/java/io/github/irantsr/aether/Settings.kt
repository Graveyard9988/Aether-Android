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
        "mim — MASQUE in MASQUE"
    )
    val MODE_SHORT = listOf(
        "MASQUE h3 ✦", "MASQUE h3", "MASQUE h2", "WireGuard",
        "gool", "gool-classic", "mim"
    )
    val MODE_DESC = listOf(
        "Foreign exit IP — handshake abroad, traffic direct",
        "MASQUE over HTTP/3 (QUIC)",
        "MASQUE over HTTP/2 (TCP)",
        "Classic WireGuard tunnel",
        "WireGuard inside MASQUE — NAT64 exit country",
        "Nested WireGuard (warp-in-warp)",
        "MASQUE inside MASQUE"
    )
    val NAT64 = listOf("Auto", "NL", "GB", "FI", "US", "off")
    val SCAN = listOf("balanced", "turbo", "thorough", "stealth", "ironclad")
    val NOIZE = listOf("balanced", "light", "aggressive", "off")

    /**
     * Countries Psiphon offers as egress regions. Aether passes a two-letter
     * --handshake-via value straight to psiphon-tunnel-core as EgressRegion;
     * the core reports the live set as AvailableEgressRegions, so actual
     * availability can vary over time. This is the union of the regions
     * Psiphon clients list by default.
     */
    val HANDSHAKE_COUNTRIES = listOf(
        Country("AT", "Austria", "اتریش"),
        Country("AU", "Australia", "استرالیا"),
        Country("BE", "Belgium", "بلژیک"),
        Country("BG", "Bulgaria", "بلغارستان"),
        Country("BR", "Brazil", "برزیل"),
        Country("CA", "Canada", "کانادا"),
        Country("CH", "Switzerland", "سوئیس"),
        Country("CZ", "Czechia", "چک"),
        Country("DE", "Germany", "آلمان"),
        Country("DK", "Denmark", "دانمارک"),
        Country("EE", "Estonia", "استونی"),
        Country("ES", "Spain", "اسپانیا"),
        Country("FI", "Finland", "فنلاند"),
        Country("FR", "France", "فرانسه"),
        Country("GB", "United Kingdom", "بریتانیا"),
        Country("HR", "Croatia", "کرواسی"),
        Country("HU", "Hungary", "مجارستان"),
        Country("ID", "Indonesia", "اندونزی"),
        Country("IE", "Ireland", "ایرلند"),
        Country("IN", "India", "هند"),
        Country("IT", "Italy", "ایتالیا"),
        Country("JP", "Japan", "ژاپن"),
        Country("LT", "Lithuania", "لیتوانی"),
        Country("LV", "Latvia", "لتونی"),
        Country("NL", "Netherlands", "هلند"),
        Country("NO", "Norway", "نروژ"),
        Country("PL", "Poland", "لهستان"),
        Country("PT", "Portugal", "پرتغال"),
        Country("RO", "Romania", "رومانی"),
        Country("RS", "Serbia", "صربستان"),
        Country("SE", "Sweden", "سوئد"),
        Country("SG", "Singapore", "سنگاپور"),
        Country("SK", "Slovakia", "اسلواکی"),
        Country("UA", "Ukraine", "اوکراین"),
        Country("US", "United States", "آمریکا")
    )

    fun country(code: String): Country? =
        HANDSHAKE_COUNTRIES.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
