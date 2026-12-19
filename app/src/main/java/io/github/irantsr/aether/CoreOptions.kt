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
        val multiline get() = key in setOf("config-json", "routes", "rules", "masque-sni-file", "profile-file")
        val secret get() = key in setOf("proxy-auth-file", "api-token-file", "oob-proxy")
        fun valid(value: String): Boolean {
            if (value.isEmpty()) return true
            if (multiline) return value.length <= 262144 && !value.contains(0.toChar())
            if (value.startsWith("-") || value.any { it.isISOControl() }) return false
            if (choices.isNotEmpty()) return value in choices.split(" ")
            if (range != null) return value.toIntOrNull()?.let { it in range } == true
            return when (key) {
                "proxy-auth-file" -> value.matches(Regex("[a-zA-Z0-9._-]{1,255}:[a-zA-Z0-9._-]{1,255}"))
                "api-token-file" -> value.matches(Regex("[a-zA-Z0-9._-]{16,256}"))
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
        "VPN and power" to listOf(
            Field("native", "TUN engine", choices="zeptun on"),
            Field("tun-mtu", "VPN MTU • 1280–1500", range=1280..1500),
            Field("tun-bypass-private", "Native TUN • drop private destinations", choices="on"),
            Field("offline-guard", "Pause retries when offline", choices="on off"),
            Field("idle-tick", "Idle network timer • 50–2000 ms", range=50..2000),
            Field("h3-keepalive", "H3 keepalive • 5–120 seconds", h3, range=5..120)
        ),
        "Gateway and scan" to listOf(
            Field("ip", "Gateway family", choices="v4 v6 both"),
            Field("psiphon-tactics", "Psiphon tactics • 0 off, 1 on", h3, "0 1"),
            Field("release-helper", "Release region helper after settlement", h3, "on"),
            Field("ingress-nat64", "IPv6 ingress • DE, NL or /96"),
            Field("inner", "Custom inner NAT64 • DE,NL or /96", setOf(4,5,6,8)),
            Field("handoff", "Handshake via NAT64", h3, "nat64 nat64:DE nat64:NL nat64:GB nat64:FI nat64:US nat64:SI"),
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
            Field("masque-sni-file", "SNI entries • one per line", masque),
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
        "Local services" to listOf(
            Field("proxy-auth-file", "SOCKS user:password • letters, digits, . _ -"),
            Field("allow-from", "Allowed clients • include 127.0.0.1"),
            Field("dns-listen", "Loopback DNS port", range=1024..65535),
            Field("dns-fakeip", "Fake-IP for local DNS clients", choices="on"),
            Field("dns-fakeip-cidr", "Fake-IP network • 198.18.0.0/15"),
            Field("api-listen", "Loopback API and metrics port", range=1024..65535),
            Field("api-token-file", "Bearer token • at least 16 characters")
        ),
        "Profiles and rule files" to listOf(
            Field("config-json", "Trusted core JSON (schema v2)"),
            Field("profile-file", "Trusted TOML or JSON only • can change listeners and routes"),
            Field("routes", "Routes • [block], [direct], [proxy] sections"),
            Field("rule-action", "Rule list action", choices="block direct proxy"),
            Field("rules", "Rule list • one entry per line")
        ),
        "Logging" to listOf(
            Field("log-level", "Detail", choices="error warn info debug trace"),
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

    // Keep the original preference key and "on" value for existing native users.
    fun engine(v: Map<String, String>) = when (v["native"]) {
        "on" -> "Native"
        "zeptun" -> "Zeptun"
        else -> "hev"
    }

    fun bootstrap(v: Map<String,String>) = listOf("oob-h2","oob-region","oob-proxy").any { it in v }

    fun validate(v: Map<String,String>): String? {
        val ports = listOfNotNull(v["api-listen"], v["dns-listen"]).map { it.toInt() }
        return when {
            listOf("handoff","oob-h2","oob-region","oob-proxy").count { it in v } > 1 ->
                "Reset the other handshake or bootstrap first"
            v["native"] == "on" && (v["h2-pool"]?.toIntOrNull() ?: 1) > 1 -> "Native TUN needs a single H2 tunnel"
            "handoff" in v && v["ip"] == "v6" -> "NAT64 handoff needs IPv4 gateways"
            1819 in ports || ports.distinct().size != ports.size -> "Choose different ports and avoid 1819"
            "api-listen" in v && "api-token-file" !in v -> "Set a bearer token first"
            "dns-fakeip" in v && "dns-listen" !in v -> "Set the local DNS port first"
            "allow-from" in v && "127.0.0.1" !in v.getValue("allow-from").split(",") -> "Include 127.0.0.1 for the VPN"
            ("rules" in v) != ("rule-action" in v) -> "Set both rule list and action"
            else -> null
        }
    }

    fun append(args: MutableList<String>, v: Map<String,String>, dir: File) {
        for (field in byKey.values.filter { it.secret || it.multiline }) {
            if (field.key !in v) File(dir, "input-" + field.key).delete()
        }
        for ((key, value) in v) {
            when (key) {
                "native", "idle-tick", "release-helper", "h3-keepalive", "handoff", "inner", "rule-action" -> continue
                "tun-mtu", "tun-bypass-private" -> if (v["native"] != "on") continue
                "api-listen", "dns-listen" -> {
                    args += listOf("--$key", "127.0.0.1:$value")
                    continue
                }
                "dns-fakeip-cidr" -> if ("dns-fakeip" !in v) continue
                "config-json", "api-token-file", "proxy-auth-file", "profile-file", "routes", "rules", "masque-sni-file" -> {
                    val file = File(dir, "input-$key")
                    file.writeText(value)
                    android.system.Os.chmod(file.absolutePath, 384)
                    if (key == "rules") {
                        args += listOf("--route-ruleset", v.getValue("rule-action") + ":" + file.absolutePath)
                    } else args += listOf("--$key", file.absolutePath)
                    continue
                }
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
