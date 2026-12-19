package io.github.irantsr.aether

import android.content.SharedPreferences
import java.io.File

object CoreOptions {
    private val h3 = setOf(0, 1, 4, 6)
    private val h2 = setOf(2, 8)
    private val wg = setOf(3, 4, 5)
    private val masque = h3 + h2 + 7

    data class Field(
        val key: String, val label: String, val modes: Set<Int> = (0..8).toSet(),
        val choices: String = "", val range: IntRange? = null
    ) {
        fun valid(value: String): Boolean {
            if (value.isEmpty()) return true
            if (value.startsWith("-") || value.any { it.isISOControl() }) return false
            if (choices.isNotEmpty()) return value in choices.split(" ")
            if (range != null) return value.toIntOrNull()?.let { it in range } == true
            return when (key) {
                "wg-ports", "masque-ports" -> value.split(',').all { (it.toIntOrNull() ?: 0) in 1..65535 }
                "scan-max-bytes" -> value.matches(Regex("[1-9][0-9]*[KM]?"))
                "quic-migrate-secs" -> value == "0" || (value.toIntOrNull() ?: 0) >= 5
                "oob-proxy" -> value.startsWith("http://") || value.startsWith("socks5://")
                "oob-region" -> value == "auto" || value.matches(Regex("[A-Za-z]{2}"))
                "fragment-size" -> value.matches(Regex("[1-9][0-9]*(-[1-9][0-9]*)?"))
                else -> true
            }
        }
    }

    val groups = linkedMapOf(
        "Gateway and scan" to listOf(
            Field("ingress-nat64", "IPv6 ingress • DE, NL or /96"),
            Field("inner", "Custom inner NAT64 • DE,NL or /96", setOf(4,5,6,8)),
            Field("handoff", "Handshake via NAT64", h3, "nat64 nat64:DE nat64:NL nat64:GB nat64:FI nat64:US"),
            Field("scan-max-bytes", "Scan budget • 512K or 2M"),
            Field("masque-ports", "MASQUE ports • 443,8443", masque),
            Field("wg-ports", "WireGuard ports • 2408,500", wg),
            Field("egress-iface", "Outgoing interface • wlan0 (OS dependent)")
        ),
        "HTTP/3 and QUIC" to listOf(
            Field("oob-h2", "Temporary H2 bootstrap", h3, "on"),
            Field("oob-h2-peer", "Bootstrap IP:port", h3),
            Field("oob-region", "Bootstrap region • auto or DE", h3),
            Field("oob-proxy", "Bootstrap proxy URL", h3),
            Field("quic-primer", "Primer", h3, "off stun 0rtt v2 poly"),
            Field("quic-cc", "Congestion control", h3, "bbr2 cubic reno"),
            Field("quic-migrate-secs", "Port hopping • 0 or ≥5 seconds", h3),
            Field("quic-ooo-init", "Out-of-order Initial", h3, "on")
        ),
        "HTTP/2 and TLS" to listOf(
            Field("h2-pool", "Parallel tunnels • 1–8", setOf(2), range=1..8),
            Field("fragment-mode", "ClientHello fragmentation", h2, "tcp tls oob disorder"),
            Field("fragment-size", "Chunk bytes • 8-16", h2),
            Field("fragment-delay", "Fragment delay (ms)", h2, range=0..60000),
            Field("no-fragment-sni", "Disable SNI split", h2, "on"),
            Field("tls-profile", "TLS profile", masque, "chrome chrome-chacha20 chrome-legacy firefox safari semi-go semi-python random"),
            Field("tls-chrome-pq", "Chrome PQ", masque, "on")
        ),
        "Tunnel and identity" to listOf(
            Field("masque-mtu", "MASQUE MTU • 576–1400", masque, range=576..1400),
            Field("wg-mtu", "WireGuard MTU • 576–1420", wg, range=576..1420),
            Field("keepalive", "WireGuard keepalive (seconds)", wg, range=0..65535),
            Field("udp-idle-secs", "Idle UDP timeout (seconds)", range=1..86400),
            Field("ephemeral", "Temporary core identity", choices="on")
        ),
        "DNS and routes" to listOf(
            Field("dns", "Core resolvers • comma-separated"),
            Field("dns-strategy", "Address preference", choices="prefer-v4 prefer-v6 dual v4-only v6-only"),
            Field("dns-no-cache", "Disable DNS cache", choices="on"),
            Field("dns-no-stale", "Disable stale answers", choices="on"),
            Field("route-block", "Block list"),
            Field("route-direct", "Bypass VPN for these destinations"),
            Field("route-proxy", "Force tunnel list")
        ),
        "Logging" to listOf(
            Field("log-format", "Format", choices="text json"),
            Field("log-redact", "Redaction", choices="off safe strict"),
            Field("log-file", "Save private rotating log", choices="on"),
            Field("log-max-mb", "MiB per file • 1–1024", range=1..1024),
            Field("log-max-files", "Backups • 0–50", range=0..50)
        )
    )

    private val byKey = groups.values.flatten().associateBy { it.key }

    fun values(p: SharedPreferences, mode: Int) = groups.values.flatten()
        .filter { mode in it.modes }.associate { it.key to p.getString("core."+it.key, "").orEmpty() }
        .filterValues { it.isNotBlank() }

    fun bootstrap(v: Map<String,String>) = listOf("oob-h2","oob-region","oob-proxy").any { it in v }

    fun append(args: MutableList<String>, v: Map<String,String>, dir: File) {
        for ((key, value) in v) {
            when (key) {
                "handoff", "inner" -> continue
                "log-file" -> {
                    if ("ephemeral" !in v) args += listOf("--log-file", File(dir,"core.log").absolutePath)
                    continue
                }
                "oob-h2-peer" -> if ("oob-h2" !in v) continue
                "fragment-mode" -> args += "--fragment"
                "fragment-size", "fragment-delay", "no-fragment-sni" -> if ("fragment-mode" !in v) continue
            }
            args += "--$key"
            if (byKey.getValue(key).choices != "on") args += value
        }
    }
}
