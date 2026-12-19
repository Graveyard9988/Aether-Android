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
    @Volatile private var zeptunProcess: Process? = null
    private var hevActive = false
    @Volatile private var coreProcess: Process? = null
    private var tunFd: ParcelFileDescriptor? = null
    @Volatile private var worker: Thread? = null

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
        val next = thread(start = false, name = "aether-vpn") { runTunnel() }
        worker = next
        next.start()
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
            CoreState.log("TGIR0 52e295c + patches • " + Settings.MODE_SHORT[mode])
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
            val mtu = options["tun-mtu"]?.toInt() ?: 1400
            val engine = CoreOptions.engine(options)
            val native = engine == "Native"
            val socketName = "aether-" + java.util.UUID.randomUUID()
            options["idle-tick"]?.let { pb.environment()["AETHER_NETSTACK_IDLE_TICK_MS"] = it }
            options["h3-keepalive"]?.let { pb.environment()["AETHER_MASQUE_H3_KEEPALIVE_SECS"] = it }
            if ("release-helper" in options) pb.environment()["AETHER_RELEASE_HELPER"] = "1"
            if (native) {
                args += listOf("--tun-ipv4", "172.19.0.1/30", "--tun-ipv6", "fd00:19::1/126")
                if ("tun-mtu" !in options) args += listOf("--tun-mtu", mtu.toString())
                pb.command(listOf(File(nativeDir, "libtunlauncher.so").absolutePath, socketName) + args)
            }
            val process = synchronized(this) {
                if (stopping || worker !== Thread.currentThread()) return
                pb.start().also { coreProcess = it }
            }
            if (stopping) { process.destroyForcibly(); return }
            if (native) {
                establishVpn(mtu, true).use { tun -> sendTunnel(socketName, process, tun) }
            }
            thread(name = "aether-log") {
                try {
                    process.inputStream.bufferedReader().forEachLine { CoreState.log(it) }
                } catch (_: Exception) {
                }
            }

            CoreState.status = "Connecting (scanning for a gateway)…"
            waitForSocks(process, "proxy-auth-file" in options)

            if (stopping || coreProcess !== process) return
            CoreState.status = "Starting VPN tunnel…"
            if (engine == "Zeptun") {
                establishVpn(mtu, false).use { tun -> startZeptun(tun, options, mtu, process) }
            } else if (!native) {
                synchronized(this) {
                    if (stopping || coreProcess !== process) return
                    val tun = establishVpn(mtu, false)
                    tunFd = tun
                    startBridge(tun, options, mtu)
                }
            }
            if (stopping || coreProcess !== process) return
            CoreState.status = "Connected — $engine"
            CoreState.log(if (native) "Native TUN active" else "VPN via $engine → Aether SOCKS5 127.0.0.1:$SOCKS_PORT")

            // Stay alive until the core exits or the user stops us.
            while (!process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) {
                if (stopping || coreProcess !== process) return
                if (engine == "hev" && !TProxyService.TProxyIsRunning()) error("hev stopped unexpectedly")
            }
            val exit = process.exitValue()
            if (!stopping && worker === Thread.currentThread()) {
                CoreState.log("Aether core exited with code $exit")
                stopAll("Core exited ($exit) — see log")
                stopSelf()
            }
        } catch (e: LinkageError) {
            if (!stopping && worker === Thread.currentThread()) {
                stopAll("Cannot load VPN bridge: ${e.message}")
                stopSelf()
            }
        } catch (e: Exception) {
            if (!stopping && worker === Thread.currentThread()) {
                CoreState.log("ERROR: ${e.message}")
                stopAll("Error: ${e.message}")
                stopSelf()
            }
        }
    }

    private fun sendTunnel(name: String, child: Process, tun: ParcelFileDescriptor) {
        val address = android.net.LocalSocketAddress(name, android.net.LocalSocketAddress.Namespace.ABSTRACT)
        repeat(100) {
            if (stopping || !child.isAlive) error("Native TUN launcher stopped")
            android.net.LocalSocket().use { socket ->
                try {
                    socket.connect(address)
                } catch (_: java.io.IOException) {
                    Thread.sleep(50)
                    return@repeat
                }
                check(socket.peerCredentials.uid == android.os.Process.myUid())
                socket.setFileDescriptorsForSend(arrayOf(tun.fileDescriptor))
                socket.outputStream.write(1)
                return
            }
        }
        error("Native TUN launcher timed out")
    }

    private fun establishVpn(mtu: Int, native: Boolean): ParcelFileDescriptor {
        val builder = Builder()
            .setSession("Aether")
            .setMtu(mtu)
            .addAddress("172.19.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")
            .addDnsServer("8.8.8.8")
        if (native) builder.addRoute("::", 0).addAddress("fd00:19::1", 126)
        try {
            // The core runs under our uid; keep our own traffic out of the
            // tunnel so the core does not loop into itself.
            builder.addDisallowedApplication(packageName)
        } catch (e: Exception) {
            throw IllegalStateException("Cannot exclude the VPN process", e)
        }
        val tun = builder.establish()
            ?: throw IllegalStateException("VPN establish() returned null. If the app cannot start its service on HyperOS/MIUI, enable Autostart and set battery usage to unrestricted, then retry.")
        return tun
    }

    private fun startZeptun(tun: ParcelFileDescriptor, options: Map<String,String>, mtu: Int, core: Process) {
        val dir = applicationInfo.nativeLibraryDir
        val name = "zeptun-" + java.util.UUID.randomUUID()
        val child = synchronized(this) {
            check(!stopping && coreProcess === core)
            ProcessBuilder("$dir/libtunlauncher.so", name, "$dir/libzeptun.so", mtu.toString(), SOCKS_PORT.toString())
                .directory(filesDir).redirectErrorStream(true).start().also { zeptunProcess = it }
        }
        sendTunnel(name, child, tun)
        child.outputStream.bufferedWriter().use { it.write(options["proxy-auth-file"].orEmpty() + "\n") }
        val ready = java.util.concurrent.CountDownLatch(1)
        thread(name = "zeptun-log") {
            try {
                child.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        CoreState.log(line)
                        if (line.startsWith("Zeptun ") && line.endsWith(" configured")) ready.countDown()
                    }
                }
            } catch (_: java.io.IOException) {
                // A normal stop closes this pipe.
            } finally {
                val exit = child.waitFor()
                ready.countDown()
                if (!stopping && zeptunProcess === child) {
                    CoreState.log("Zeptun exited ($exit)")
                    core.destroy()
                }
            }
        }
        check(ready.await(8, java.util.concurrent.TimeUnit.SECONDS) && child.isAlive) { "Zeptun failed to start" }
    }

    @Synchronized
    private fun startBridge(tun: ParcelFileDescriptor, options: Map<String,String>, mtu: Int) {
        check(!stopping && worker === Thread.currentThread())
        val hevConfig = File(filesDir, "hev.yml")
        val auth = options["proxy-auth-file"]?.let {
            "username: '" + it.substringBefore(':') + "'\n              password: '" + it.substringAfter(':') + "'"
        }.orEmpty()
        hevConfig.writeText(
            """
            tunnel:
              name: tun0
              mtu: $mtu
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
        // hev borrows externally supplied descriptors until TProxyStopService joins its worker.
        if (!TProxyService.TProxyStartService(hevConfig.absolutePath, tun.fd)) {
            throw IllegalStateException("tun2socks (hev-socks5-tunnel) failed to start")
        }
        hevActive = true
    }

    private fun waitForSocks(process: Process, authenticated: Boolean) {
        val deadline = android.os.SystemClock.elapsedRealtime() + 240_000
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            if (stopping || coreProcess !== process) return
            if (!process.isAlive) {
                throw IllegalStateException("Aether core exited early (code ${process.exitValue()}). See log above.")
            }
            try {
                // The TCP socket is bound before scanning. Only a served SOCKS greeting
                // means that the core has finished establishing its upstream tunnel.
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", SOCKS_PORT), 500)
                    socket.soTimeout = 4000
                    val method = if (authenticated) 2 else 0
                    socket.getOutputStream().write(byteArrayOf(5, 1, method.toByte()))
                    val input = socket.getInputStream()
                    check(input.read() == 5 && input.read() == method)
                }
                check(process.isAlive)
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
        zeptunProcess?.destroyForcibly()
        zeptunProcess = null
        if (hevActive) {
            hevActive = false
            try { TProxyService.TProxyStopService() } catch (_: Exception) {}
        }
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
        if (!stopping) stopAll("Stopped")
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
