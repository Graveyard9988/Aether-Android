package io.github.irantsr.aether

import android.content.Context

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
    val NAT64 = listOf("Auto", "NL", "GB", "FI", "US", "off")
    val SCAN = listOf("balanced", "turbo", "thorough", "stealth", "ironclad")
    val NOIZE = listOf("balanced", "light", "aggressive", "off")

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
