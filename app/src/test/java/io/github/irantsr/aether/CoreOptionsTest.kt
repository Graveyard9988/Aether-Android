package io.github.irantsr.aether

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CoreOptionsTest {
    private val fields = CoreOptions.groups.values.flatten()
    private fun field(key: String) = fields.single { it.key == key }

    @Test fun settingsAreStable() {
        assertEquals(9, Settings.MODES.size)
        assertEquals(Settings.MODE_SHORT.size, Settings.MODE_DESC.size)
        assertEquals(listOf("Auto","NL","GB","FI","US","off"), Settings.NAT64.take(6))
        assertEquals(fields.size, fields.distinctBy { it.key }.size)
        assertTrue(fields.all { it.valid("") })
        assertTrue(8 in field("fragment-mode").modes)
        assertFalse(8 in field("handoff").modes)
        assertFalse(3 in field("quic-cc").modes)
    }

    @Test fun rejectsInvalidSettings() {
        assertFalse(field("h2-pool").valid("9"))
        assertTrue(field("h2-pool").valid("8"))
        assertFalse(field("masque-ports").valid("443,65536"))
        assertFalse(field("quic-migrate-secs").valid("4"))
        assertFalse(field("proxy-auth-file").valid("u:p'"))
        assertNotNull(CoreOptions.validate(mapOf("api-listen" to "8080")))
        assertNotNull(CoreOptions.validate(mapOf("dns-listen" to "1819")))
        assertNotNull(CoreOptions.validate(mapOf("handoff" to "nat64", "oob-h2" to "on")))
    }

    @Test fun argumentsRespectDependencies() {
        val dir = java.nio.file.Files.createTempDirectory("options").toFile()
        try {
            val args = mutableListOf<String>()
            CoreOptions.append(args, mapOf("fragment-size" to "12", "ephemeral" to "on",
                "log-file" to "on", "dns-listen" to "5353", "dns-fakeip" to "on"), dir)
            assertEquals(listOf("--ephemeral","--dns-listen","127.0.0.1:5353","--dns-fakeip"), args)
        } finally { dir.deleteRecursively() }
    }
}

class HandoffTest {
    @Test fun optionsAreSeparatedFromEnvironmentVariables() {
        val dir = java.nio.file.Files.createTempDirectory("handoff").toFile()
        try {
            val args = mutableListOf<String>()
            CoreOptions.append(args, mapOf("native" to "on", "psiphon-tactics" to "0",
                "release-helper" to "on", "h3-keepalive" to "25", "idle-tick" to "750",
                "ip" to "v6", "offline-guard" to "off"), dir)
            assertEquals(listOf("--psiphon-tactics","0","--ip","v6","--offline-guard","off"), args)
            assertNotNull(CoreOptions.validate(mapOf("handoff" to "nat64:DE", "ip" to "v6")))
        } finally { dir.deleteRecursively() }
    }
}

class EngineTest {
    @Test fun bridgesAreExclusiveAndCompatible() {
        assertEquals("hev", CoreOptions.engine(emptyMap()))
        assertEquals("Native", CoreOptions.engine(mapOf("native" to "on")))
        val v = mapOf("native" to "zeptun", "tun-mtu" to "1400", "tun-bypass-private" to "on", "h2-pool" to "2")
        assertEquals("Zeptun", CoreOptions.engine(v))
        assertNull(CoreOptions.validate(v))
        assertNotNull(CoreOptions.validate(v + ("native" to "on")))
        val args = mutableListOf<String>()
        val dir = java.nio.file.Files.createTempDirectory("bridge").toFile()
        try {
            CoreOptions.append(args, v, dir)
            assertEquals(listOf("--h2-pool", "2"), args)
        } finally { dir.deleteRecursively() }
    }
}
