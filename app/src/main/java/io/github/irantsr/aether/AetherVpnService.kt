package io.github.irantsr.aether

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import hev.htproxy.TProxyService
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.concurrent.thread

class AetherVpnService : VpnService() {

    @Volatile private var stopping = false
    private var coreProcess: Process? = null
    private var tunFd: ParcelFileDescriptor? = null
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAll("Stopped")
            stopSelf()
            return START_NOT_STICKY
        }
        if (CoreState.running) return START_STICKY
        stopping = false
        CoreState.running = true
        CoreState.clearLog()
        startForegroundNotification()
        worker = thread(name = "aether-vpn") { runTunnel() }
        return START_STICKY
    }

    private fun runTunnel() {
        try {
            val prefs = Settings.prefs(this)
            val mode = prefs.getInt("mode", 0).coerceIn(Settings.MODES.indices)
            val options = CoreOptions.values(prefs, mode)
            CoreOptions.validate(options)?.let { error(it) }
            val handshakeVia = Settings.normalizeHandshake(
                prefs.getString("handshakeVia", "DE")?.trim().orEmpty()
            )
            val useHandshake = prefs.getBoolean("useHandshake", true)
            val nat64 = Settings.NAT64[prefs.getInt("nat64", 0).coerceIn(Settings.NAT64.indices)]
            val sni = prefs.getString("sni", "")?.trim().orEmpty()
            val scan = Settings.SCAN[prefs.getInt("scan", 0).coerceIn(Settings.SCAN.indices)]
            val noize = Settings.NOIZE[prefs.getInt("noize", 0).coerceIn(Settings.NOIZE.indices)]

            val binary = File(applicationInfo.nativeLibraryDir, "libaether.so")
            if (!binary.exists()) throw IllegalStateException("Aether core binary missing: ${binary.absolutePath}")
            val configFile = File(filesDir, "aether.toml")

            val args = mutableListOf(binary.absolutePath)
            when (mode) {
                0 -> { args += listOf("--masque", "--h3") }
                1 -> { args += listOf("--masque", "--h3") }
                2 -> { args += listOf("--masque", "--h2") }
                3 -> { args += "--wg" }
                4 -> { args += "--gool" }
                5 -> { args += "--gool-classic" }
                6 -> { args += "--mim" }
                7 -> args += listOf("--masque", "--auto")
                8 -> args += listOf("--mim", "--h2")
            }
            val handshakeModes = setOf(0, 1, 4, 6)
            if ("handoff" in options) {
                args += listOf("--handshake-via", options.getValue("handoff"))
            } else if (!CoreOptions.bootstrap(options) && useHandshake && handshakeVia.isNotEmpty() && mode in handshakeModes) {
                args += listOf("--handshake-via", handshakeVia)
            }
            val inner = options["inner"] ?: nat64
            if (mode in setOf(4,5,6,8) && inner != "Auto") {
                args += listOf("--nat64", inner)
            }
            if ("masque-sni-file" !in options && sni.isNotEmpty() && mode in setOf(0, 1, 2, 4, 6, 7, 8)) {
                args += listOf("--masque-sni", sni)
            }
            args += listOf(
                "--bind", "127.0.0.1:$SOCKS_PORT",
                "--scan", scan,
                "--noize", noize
            )

            if ("ephemeral" !in options) args += listOf("--config", configFile.absolutePath)
            CoreOptions.append(args, options, filesDir)
            CoreState.status = "Starting Aether core…"
            CoreState.log("TGIR0 52e295c • " + Settings.MODE_SHORT[mode])
            val pb = ProcessBuilder(args)
                .directory(filesDir)
                .redirectErrorStream(true)
            pb.environment()["HOME"] = filesDir.absolutePath
            pb.environment()["TMPDIR"] = cacheDir.absolutePath
            // Runtime helpers shipped in the upstream tarball's pt/ folder,
            // packaged as lib*.so so they exec from nativeLibraryDir.
            // --handshake-via <region> starts psiphon; Tor bridge modes use
            // lyrebird. Without these the core exits immediately.
            val nativeDir = applicationInfo.nativeLibraryDir
            val psiphonBin = File(nativeDir, "libpsiphon.so")
            val lyrebirdBin = File(nativeDir, "liblyrebird.so")
            pb.environment()["AETHER_NATIVE_LIB_DIR"] = nativeDir
            if (psiphonBin.exists()) {
                pb.environment()["AETHER_PSIPHON_BIN"] = psiphonBin.absolutePath
            } else {
                CoreState.log("WARNING: psiphon helper missing: ${psiphonBin.absolutePath}")
            }
            if (lyrebirdBin.exists()) {
                pb.environment()["AETHER_TOR_PT"] = lyrebirdBin.absolutePath
            }
            val psiphonDir = File(filesDir, "psiphon").apply { mkdirs() }
            pb.environment()["AETHER_PSIPHON_DIR"] = psiphonDir.absolutePath
            val process = pb.start()
            coreProcess = process
            thread(name = "aether-log") {
                try {
                    process.inputStream.bufferedReader().forEachLine { CoreState.log(it) }
                } catch (_: Exception) {
                }
            }

            CoreState.status = "Connecting (scanning for a gateway)…"
            waitForSocks(process)

            if (stopping) return
            CoreState.status = "Starting VPN tunnel…"
            val builder = Builder()
                .setSession("Aether")
                .setMtu(1400)
                .addAddress("172.19.0.1", 30)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("8.8.8.8")
            try {
                // The core runs under our uid; keep our own traffic out of the
                // tunnel so the core does not loop into itself.
                builder.addDisallowedApplication(packageName)
            } catch (e: Exception) {
                CoreState.log("addDisallowedApplication failed: ${e.message}")
            }
            val tun = builder.establish()
                ?: throw IllegalStateException("VPN establish() returned null. If the app cannot start its service on HyperOS/MIUI, enable Autostart and set battery usage to unrestricted, then retry.")
            tunFd = tun

            val hevConfig = File(filesDir, "hev.yml")
            val auth = options["proxy-auth-file"]?.let {
                "username: '" + it.substringBefore(':') + "'\n                  password: '" + it.substringAfter(':') + "'"
            }.orEmpty()
            hevConfig.writeText(
                """
                tunnel:
                  name: tun0
                  mtu: 1400
                  ipv4: 172.19.0.1
                  icmp: 'reply'
                socks5:
                  port: $SOCKS_PORT
                  address: 127.0.0.1
                  udp: 'udp'
                  $auth
                misc:
                  log-file: stderr
                  log-level: warn
                """.trimIndent() + "\n"
            )
            android.system.Os.chmod(hevConfig.absolutePath, 384)
            val fd = tun.detachFd()
            tunFd = null
            if (!TProxyService.TProxyStartService(hevConfig.absolutePath, fd)) {
                throw IllegalStateException("tun2socks (hev-socks5-tunnel) failed to start")
            }

            CoreState.status = "Connected — VPN active"
            CoreState.log("VPN tunnel up; all traffic via Aether SOCKS5 127.0.0.1:$SOCKS_PORT")

            // Stay alive until the core exits or the user stops us.
            val exit = process.waitFor()
            if (!stopping) {
                CoreState.log("Aether core exited with code $exit")
                stopAll("Core exited ($exit) — see log")
                stopSelf()
            }
        } catch (e: Exception) {
            if (!stopping) {
                CoreState.log("ERROR: ${e.message}")
                stopAll("Error: ${e.message}")
                stopSelf()
            }
        }
    }

    private fun waitForSocks(process: Process) {
        val deadline = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < deadline) {
            if (stopping) return
            if (!process.isAlive) {
                throw IllegalStateException("Aether core exited early (code ${process.exitValue()}). See log above.")
            }
            try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", SOCKS_PORT), 500) }
                CoreState.log("Aether SOCKS5 proxy is listening on 127.0.0.1:$SOCKS_PORT")
                return
            } catch (_: Exception) {
                Thread.sleep(500)
            }
        }
        throw IllegalStateException("Timed out waiting for Aether to connect (4 minutes). See log; try another mode or scan profile.")
    }

    @Synchronized
    private fun stopAll(status: String) {
        stopping = true
        try { TProxyService.TProxyStopService() } catch (_: Exception) {}
        try { tunFd?.close() } catch (_: Exception) {}
        tunFd = null
        coreProcess?.let { p ->
            try {
                p.destroy()
                if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly()
            } catch (_: Exception) {}
        }
        coreProcess = null
        CoreState.running = false
        CoreState.status = status
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
    }

    override fun onRevoke() {
        stopAll("VPN permission revoked")
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopAll("Stopped")
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val channelId = "aether_vpn"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Aether VPN", NotificationManager.IMPORTANCE_LOW)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = Notification.Builder(this, channelId)
            .setContentTitle("Aether")
            .setContentText("VPN tunnel running")
            .setSmallIcon(R.drawable.ic_stat_aether)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    companion object {
        const val ACTION_STOP = "io.github.irantsr.aether.STOP"
        const val SOCKS_PORT = 1819
    }
}
