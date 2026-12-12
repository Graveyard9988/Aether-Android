package io.github.irantsr.aether

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var modeSpinner: Spinner
    private lateinit var handshakeCheck: CheckBox
    private lateinit var handshakeEdit: EditText
    private lateinit var nat64Spinner: Spinner
    private lateinit var sniEdit: EditText
    private lateinit var scanSpinner: Spinner
    private lateinit var noizeSpinner: Spinner
    private lateinit var startButton: Button
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var logScroll: ScrollView
    private val handler = Handler(Looper.getMainLooper())
    private var lastLogLength = -1

    private val ticker = object : Runnable {
        override fun run() {
            statusText.text = CoreState.status
            startButton.text = if (CoreState.running) "Stop" else "Start"
            val log = CoreState.snapshot()
            if (log.length != lastLogLength) {
                lastLogLength = log.length
                logText.text = log
                logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Settings.prefs(this)
        val pad = (16 * resources.displayMetrics.density).toInt()

        fun label(text: String) = TextView(this).apply {
            this.text = text
            textSize = 14f
            setPadding(0, pad / 2, 0, 4)
        }
        fun spinner(items: List<String>, selected: Int) = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
            setSelection(selected.coerceIn(0, items.size - 1))
        }
        fun edit(value: String, hint: String) = EditText(this).apply {
            setText(value)
            this.hint = hint
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
        }

        modeSpinner = spinner(Settings.MODES, prefs.getInt("mode", 0))
        handshakeCheck = CheckBox(this).apply {
            text = "Use handshake-via (foreign exit, HTTP/3 modes)"
            isChecked = prefs.getBoolean("useHandshake", true)
        }
        handshakeEdit = edit(prefs.getString("handshakeVia", "DE") ?: "DE", "Country code (DE) or proxy URL")
        nat64Spinner = spinner(Settings.NAT64, prefs.getInt("nat64", 0))
        sniEdit = edit(prefs.getString("sni", "") ?: "", "MASQUE SNI list, comma-separated (blank = auto)")
        scanSpinner = spinner(Settings.SCAN, prefs.getInt("scan", 0))
        noizeSpinner = spinner(Settings.NOIZE, prefs.getInt("noize", 0))
        statusText = TextView(this).apply { textSize = 16f; setPadding(0, pad, 0, pad / 2) }
        startButton = Button(this).apply {
            text = "Start"
            setOnClickListener { if (CoreState.running) stopVpn() else startVpn() }
        }
        logText = TextView(this).apply {
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        logScroll = ScrollView(this).apply {
            addView(logText)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (320 * resources.displayMetrics.density).toInt()
            )
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(TextView(this@MainActivity).apply { text = "Aether"; textSize = 26f })
            addView(TextView(this@MainActivity).apply {
                text = "WARP tunnel client (Aether v2.5.0 core) — VPN mode"
                textSize = 13f
            })
            addView(label("Mode")); addView(modeSpinner)
            addView(handshakeCheck)
            addView(label("Handshake-via country / proxy")); addView(handshakeEdit)
            addView(label("gool exit country (NAT64)")); addView(nat64Spinner)
            addView(label("MASQUE SNI")); addView(sniEdit)
            addView(label("Endpoint scan")); addView(scanSpinner)
            addView(label("Obfuscation (noize)")); addView(noizeSpinner)
            addView(statusText)
            addView(startButton)
            addView(label("Log"))
            addView(logScroll)
            addView(TextView(this@MainActivity).apply {
                text = "Tip: on HyperOS/MIUI enable Autostart for this app and set battery usage to unrestricted, or Android may refuse to start the VPN service."
                textSize = 12f
                setPadding(0, pad, 0, 0)
            })
        }
        setContentView(ScrollView(this).apply { addView(root) })

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
    }

    private fun saveSettings() {
        Settings.prefs(this).edit()
            .putInt("mode", modeSpinner.selectedItemPosition)
            .putBoolean("useHandshake", handshakeCheck.isChecked)
            .putString("handshakeVia", handshakeEdit.text.toString().trim())
            .putInt("nat64", nat64Spinner.selectedItemPosition)
            .putString("sni", sniEdit.text.toString().trim())
            .putInt("scan", scanSpinner.selectedItemPosition)
            .putInt("noize", noizeSpinner.selectedItemPosition)
            .apply()
    }

    private fun startVpn() {
        saveSettings()
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            @Suppress("DEPRECATION")
            startActivityForResult(prepare, 42)
        } else {
            launchService()
        }
    }

    private fun launchService() {
        val intent = Intent(this, AetherVpnService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
    }

    private fun stopVpn() {
        val intent = Intent(this, AetherVpnService::class.java).setAction(AetherVpnService.ACTION_STOP)
        startService(intent)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) launchService()
        else if (requestCode == 42) statusText.text = "VPN permission denied"
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        saveSettings()
        handler.removeCallbacks(ticker)
        super.onPause()
    }
}
