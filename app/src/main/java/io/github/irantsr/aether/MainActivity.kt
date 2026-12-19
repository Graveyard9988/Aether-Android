package io.github.irantsr.aether

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class MainActivity : AppCompatActivity() {

    // Palette (dark-first, teal/sky accent on deep navy)
    private val bg = Color.parseColor("#060D18")
    private val surface = Color.parseColor("#0E1D31")
    private val surface2 = Color.parseColor("#16283F")
    private val outline = Color.parseColor("#2A425F")
    private val accent = Color.parseColor("#2DD4BF")
    private val accent2 = Color.parseColor("#38BDF8")
    private val amber = Color.parseColor("#FBBF24")
    private val danger = Color.parseColor("#FB7185")
    private val textMain = Color.parseColor("#E6F1FF")
    private val textMuted = Color.parseColor("#93A9C4")
    private val onAccent = Color.parseColor("#04211D")

    private var modeIdx = 0
    private var nat64Idx = 0
    private var scanIdx = 0
    private var noizeIdx = 0
    private var useHandshake = true
    private var handshakeValue = "DE"

    private lateinit var sniEdit: TextInputEditText
    private lateinit var statusPill: TextView
    private lateinit var statusText: TextView
    private lateinit var summaryText: TextView
    private lateinit var heroButton: FrameLayout
    private lateinit var heroRing: View
    private lateinit var heroLabel: TextView
    private lateinit var heroIcon: ImageView
    private lateinit var countryFlag: TextView
    private lateinit var countryName: TextView
    private lateinit var countrySub: TextView
    private lateinit var countryRow: LinearLayout
    private lateinit var logText: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var logChevron: TextView
    private var logExpanded = false
    // Chat-style stickiness: follow new log lines only while the user is
    // already at (or near) the bottom of the log; if he scrolled up to
    // read, appended lines must not move anything.
    private var logStickToBottom = true
    private var pulse: ObjectAnimator? = null
    private var lastState = -1

    private val handler = Handler(Looper.getMainLooper())
    private var lastLogLength = -1

    private val ticker = object : Runnable {
        override fun run() {
            updateState()
            val log = CoreState.snapshot()
            if (log.length != lastLogLength) {
                lastLogLength = log.length
                // Capture the user's place BEFORE the text (and therefore
                // the log height) changes. Never use fullScroll() here:
                // it moves focus to a descendant, and the outer page
                // ScrollView then scrolls itself to reveal it — that is
                // what yanked the whole screen on every new log line.
                val stick = logStickToBottom
                val keepY = logScroll.scrollY
                logText.text = log
                if (logExpanded) afterLogLayout {
                    if (stick) scrollLogToBottom()
                    else logScroll.scrollTo(0, keepY)
                }
            }
            handler.postDelayed(this, 500)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: String, size: Float, color: Int = textMain, bold: Boolean = false) =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
        }

    private fun rounded(fill: Int, radiusDp: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun card(content: LinearLayout): MaterialCardView = MaterialCardView(this).apply {
        radius = dp(24).toFloat()
        cardElevation = 0f
        setCardBackgroundColor(surface)
        strokeColor = outline
        strokeWidth = dp(1)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) }
        addView(content.apply { setPadding(dp(18), dp(16), dp(18), dp(18)) })
    }

    private fun sectionHeader(icon: String, title: String, sub: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(text(icon, 20f).apply {
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) }
                gravity = Gravity.CENTER
                background = rounded(surface2, 14)
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, 16f, textMain, bold = true))
                addView(text(sub, 12f, textMuted).apply { setPadding(0, dp(3), 0, 0) })
            })
        }

    private fun chipGroup(
        labels: List<String>, selected: Int, onPick: (Int) -> Unit
    ): ChipGroup {
        val group = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
            chipSpacingHorizontal = dp(8)
            chipSpacingVertical = dp(8)
        }
        labels.forEachIndexed { i, label ->
            val chip = Chip(this).apply {
                text = label
                isCheckable = true
                isCheckedIconVisible = false
                isChipIconVisible = false
                textSize = 13f
                shapeAppearanceModel = ShapeAppearanceModel.builder()
                    .setAllCornerSizes(dp(14).toFloat()).build()
                chipBackgroundColor = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(accent, surface2)
                )
                setTextColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(onAccent, textMain)
                    )
                )
                chipStrokeColor = ColorStateList.valueOf(outline)
                chipStrokeWidth = dp(1).toFloat()
                setOnClickListener { onPick(i) }
            }
            group.addView(chip)
            if (i == selected) group.check(chip.id)
        }
        return group
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Settings.prefs(this)
        modeIdx = prefs.getInt("mode", 0).coerceIn(0, Settings.MODES.size - 1)
        nat64Idx = prefs.getInt("nat64", 0).coerceIn(0, Settings.NAT64.size - 1)
        scanIdx = prefs.getInt("scan", 0).coerceIn(0, Settings.SCAN.size - 1)
        noizeIdx = prefs.getInt("noize", 0).coerceIn(0, Settings.NOIZE.size - 1)
        useHandshake = prefs.getBoolean("useHandshake", true)
        handshakeValue = Settings.normalizeHandshake(
            prefs.getString("handshakeVia", "DE")?.trim().orEmpty()
        ).ifEmpty { "DE" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }

        // ---- Header ----
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(14) }
                background = rounded(Color.parseColor("#0A2547"), 16, outline)
                setPadding(dp(5), dp(5), dp(5), dp(5))
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(text("Aether", 28f, textMain, bold = true))
                addView(text("WARP tunnel  •  core TGIR0 52e295c + patches  •  VPN mode", 12.5f, textMuted)
                    .apply { setPadding(0, dp(4), 0, 0) })
            })
            statusPill = text("●  Stopped", 12f, textMuted, bold = true).apply {
                background = rounded(surface2, 999, outline)
                setPadding(dp(12), dp(7), dp(12), dp(7))
            }
            addView(statusPill)
        })

        // ---- Hero connect ----
        val hero = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(196), dp(196)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(26)
            }
        }
        heroRing = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(176), dp(176), Gravity.CENTER)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), accent)
            }
            alpha = 0.35f
        }
        heroButton = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(148), dp(148), Gravity.CENTER)
            isClickable = true
            isFocusable = true
            setOnClickListener { if (CoreState.running) stopVpn() else startVpn() }
        }
        // Icon + label as one column, centered in the circle by layout
        // gravity (not by hoping wrap-content children measure as
        // expected): the column is full-width and wrap-height, pinned to
        // the vertical center; the icon is center-horizontal; the label
        // is full-width with centered text. So the group's center is the
        // circle's center in every state (CONNECT / STOP / connecting),
        // whatever the label's measured width or the locale direction.
        val heroContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        heroIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_power)
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        heroLabel = text("CONNECT", 15f, textMain, bold = true).apply {
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            letterSpacing = 0.18f
            // letterSpacing also adds space after the last letter, which
            // shifts the visible word half that space to the left;
            // padding the start by the full space cancels it exactly.
            setPadding(dp(3), dp(8), 0, 0)
        }
        heroContent.addView(heroIcon)
        heroContent.addView(heroLabel)
        heroButton.addView(heroContent)
        hero.addView(heroRing)
        hero.addView(heroButton)
        root.addView(hero)

        statusText = text("Stopped", 17f, textMain, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        }
        root.addView(statusText)
        summaryText = text("", 13f, textMuted).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), 0)
        }
        root.addView(summaryText)

        // ---- Mode ----
        root.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionHeader("🧭", "Tunnel mode", "How Aether reaches Cloudflare"))
            addView(ScrollView(this@MainActivity).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(14) }
                addView(chipGroup(Settings.MODE_SHORT, modeIdx) { i ->
                    modeIdx = i; saveSettings(); updateSummary()
                })
            })
        }))

        // ---- Handshake-via country ----
        root.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(sectionHeader("🌍", "Foreign exit", "Handshake-via country / proxy").apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(MaterialSwitch(this@MainActivity).apply {
                    isChecked = useHandshake
                    setOnCheckedChangeListener { _, checked ->
                        useHandshake = checked
                        countryRow.alpha = if (checked) 1f else 0.45f
                        saveSettings(); updateSummary()
                    }
                })
            })
            countryRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(surface2, 18, outline)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(16) }
                alpha = if (useHandshake) 1f else 0.45f
                isClickable = true
                isFocusable = true
                setOnClickListener { showCountryPicker() }
                countryFlag = text("🇩🇪", 34f)
                addView(countryFlag)
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        .apply { marginStart = dp(14) }
                    countryName = text("Germany", 17f, textMain, bold = true)
                    countrySub = text("آلمان  •  DE", 12.5f, textMuted).apply { setPadding(0, dp(3), 0, 0) }
                    addView(countryName)
                    addView(countrySub)
                })
                addView(text("›", 28f, accent, bold = true))
            }
            addView(countryRow)
            addView(text(
                "Tap to switch country. The HTTP/3 handshake goes through Psiphon in that " +
                    "country, then traffic moves direct at full speed and the exit stays abroad. " +
                    "Country availability can vary.",
                12f, textMuted
            ).apply { setPadding(0, dp(12), 0, 0) })
        }))

        // ---- gool NAT64 ----
        root.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionHeader("🛡️", "Inner NAT64", "gool, gool-classic and mim • custom value takes priority"))
            val labels = Settings.NAT64.map { v ->
                when (v) {
                    "Auto" -> "🌐 Auto"
                    "off" -> "Off"
                    else -> "${Settings.flag(v)} $v"
                }
            }
            addView(chipGroup(labels, nat64Idx) { i ->
                nat64Idx = i; saveSettings(); updateSummary()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(14) }
            })
        }))

        root.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionHeader("⚙", "TGIR0 options", "Choose a mode first. Reconnect after changes."))
            CoreOptions.groups.forEach { (title, fields) ->
                addView(MaterialButton(this@MainActivity).apply {
                    text = title
                    setOnClickListener { showOptions(title, fields.filter { modeIdx in it.modes }) }
                })
            }
            addView(MaterialButton(this@MainActivity).apply {
                text = "Check SNI latency"
                setOnClickListener {
                    val names = EditText(this@MainActivity).apply { setText(sniEdit.text.toString().ifBlank { "auto" }) }
                    AlertDialog.Builder(this@MainActivity).setTitle("SNI names or auto")
                        .setMessage("Opens real MASQUE connections and may register a WARP identity.")
                        .setView(names).setNegativeButton("Cancel", null)
                        .setPositiveButton("Test") { _, _ ->
                            runProbe("SNI latency", listOf("--masque", if (modeIdx in setOf(2,8)) "--h2" else "--h3",
                                "--config", java.io.File(filesDir,"aether.toml").absolutePath,
                                "--sni-check", names.text.toString().trim().ifEmpty { "auto" }))
                        }.show()
                }
            })
            addView(MaterialButton(this@MainActivity).apply {
                text = "Check API health"
                setOnClickListener {
                    val port = CoreOptions.values(prefs, modeIdx)["api-listen"]
                    if (port == null) android.widget.Toast.makeText(this@MainActivity,
                        "Enable the API in Local services and reconnect first", android.widget.Toast.LENGTH_LONG).show()
                    else runProbe("API health", listOf("--healthcheck", "127.0.0.1:$port"))
                }
            })
            addView(MaterialButton(this@MainActivity).apply {
                text = "Network diagnostics"
                setOnClickListener { showDoctor() }
            })
        }))

        // ---- Advanced ----
        root.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionHeader("⚙️", "Advanced", "SNI, endpoint scan and obfuscation"))
            val sniLayout = TextInputLayout(this@MainActivity).apply {
                hint = "MASQUE SNI (blank = auto)"
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                boxBackgroundColor = surface2
                setBoxCornerRadii(dp(16).toFloat(), dp(16).toFloat(), dp(16).toFloat(), dp(16).toFloat())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(16) }
            }
            sniEdit = TextInputEditText(this@MainActivity).apply {
                setText(prefs.getString("sni", "") ?: "")
                inputType = InputType.TYPE_CLASS_TEXT
                setSingleLine(true)
                setTextColor(textMain)
            }
            sniLayout.addView(sniEdit)
            addView(sniLayout)
            addView(text("Endpoint scan", 13f, textMuted, bold = true).apply { setPadding(0, dp(16), 0, dp(8)) })
            addView(chipGroup(Settings.SCAN, scanIdx) { i -> scanIdx = i; saveSettings() })
            addView(text("Obfuscation (noize)", 13f, textMuted, bold = true).apply { setPadding(0, dp(16), 0, dp(8)) })
            addView(chipGroup(Settings.NOIZE, noizeIdx) { i -> noizeIdx = i; saveSettings() })
        }))

        // ---- Log (collapsible) ----
        root.addView(card(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setOnClickListener { setLogExpanded(!logExpanded) }
                addView(sectionHeader("📜", "Core log", "Live output from the Aether core").apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(MaterialButton(this@MainActivity).apply {
                    text = "Copy"
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Aether log", CoreState.snapshot()))
                        Toast.makeText(this@MainActivity, "Log copied", Toast.LENGTH_SHORT).show()
                    }
                })
                logChevron = text("›", 26f, accent, bold = true).apply { setPadding(dp(6), 0, 0, 0) }
                addView(logChevron)
            })
            logText = TextView(this@MainActivity).apply {
                textSize = 11f
                typeface = Typeface.MONOSPACE
                setTextColor(Color.parseColor("#A7F3D0"))
                setTextIsSelectable(true)
                // Selectable text is focusable by default; a focused log
                // makes the outer page ScrollView scroll to keep it
                // visible whenever its height changes (every new line).
                isFocusable = false
                isFocusableInTouchMode = false
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            logScroll = ScrollView(this@MainActivity).apply {
                addView(logText)
                isFocusable = false
                isFocusableInTouchMode = false
                // Track whether the user is at/near the log bottom; that
                // alone decides whether new lines auto-scroll the log.
                setOnScrollChangeListener { _, _, _, _, _ ->
                    logStickToBottom = logAtBottom()
                }
                background = rounded(Color.parseColor("#040A13"), 16, outline)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(280)
                ).apply { topMargin = dp(14) }
                visibility = View.GONE
            }
            addView(logScroll)
        }))

        root.addView(text("Aether core TGIR0 52e295c + patches  •  AGPL-3.0  •  app 8", 11.5f, textMuted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, 0)
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            fitsSystemWindows = true
            addView(root)
        })
        updateCountryRow()
        updateSummary()
        updateState(force = true)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
    }

    private fun setLogExpanded(expanded: Boolean) {
        // Already in the requested state: do nothing, so e.g. pressing
        // CONNECT with the log open never resets the user's scroll place.
        if (expanded == logExpanded) return
        logExpanded = expanded
        logScroll.visibility = if (expanded) View.VISIBLE else View.GONE
        logChevron.rotation = if (expanded) 90f else 0f
        if (expanded) {
            logStickToBottom = true
            afterLogLayout { scrollLogToBottom() }
        }
    }

    /** True when the log is scrolled to (or within 64dp of) its bottom. */
    private fun logAtBottom(): Boolean {
        val child = logScroll.getChildAt(0) ?: return true
        val maxScroll = child.height - logScroll.height
        return maxScroll <= 0 || logScroll.scrollY >= maxScroll - dp(64)
    }

    /** Scrolls only the log itself; the outer page never moves. */
    private fun scrollLogToBottom() {
        val child = logScroll.getChildAt(0) ?: return
        logScroll.scrollTo(0, (child.height - logScroll.height).coerceAtLeast(0))
    }

    /** Runs [action] once, after the next layout pass of the log. */
    private fun afterLogLayout(action: () -> Unit) {
        val observer = logScroll.viewTreeObserver
        observer.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                val current = logScroll.viewTreeObserver
                if (current.isAlive) current.removeOnGlobalLayoutListener(this)
                action()
            }
        })
    }

    private fun updateCountryRow() {
        val country = Settings.country(handshakeValue)
        if (country != null) {
            countryFlag.text = country.flag
            countryName.text = country.nameEn
            countrySub.text = "${country.nameFa}  •  ${country.code}"
        } else {
            countryFlag.text = "🌐"
            countryName.text = "Custom proxy"
            countrySub.text = handshakeValue
        }
    }

    private fun updateSummary() {
        val parts = mutableListOf(Settings.MODE_DESC[modeIdx])
        val values = CoreOptions.values(Settings.prefs(this), modeIdx)
        parts += CoreOptions.engine(values)
        if ("handoff" in values) parts += "Handshake " + values["handoff"]
        else if (CoreOptions.bootstrap(values)) parts += "Out-of-band bootstrap"
        else if (useHandshake && modeIdx in setOf(0, 1, 4, 6)) {
            val c = Settings.country(handshakeValue)
            parts += if (c != null) "exit ${c.flag} ${c.nameEn}" else "handshake via custom proxy"
        }
        if (modeIdx in setOf(4,5,6,8)) {
            val v = values["inner"] ?: Settings.NAT64[nat64Idx]
            parts += "NAT64 $v"
        }
        summaryText.text = parts.joinToString("  •  ")
    }

    private fun showOptions(title: String, fields: List<CoreOptions.Field>) {
        if (fields.isEmpty()) {
            android.widget.Toast.makeText(this, "These settings do not apply to the selected mode", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val prefs = Settings.prefs(this)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val hint = when (title) {
            "VPN and power" -> "Reconnect after saving. Native TUN is experimental."
            "Gateway and scan" -> "NAT64 overrides Foreign exit. DE-only NAT64 can fall back to Psiphon after two failures."
            "Local services" -> "Other apps can reach loopback. DNS serves explicit clients only. Use strong, unique credentials."
            "HTTP/3 and QUIC" -> "NAT64 handshake or bootstrap overrides Foreign exit. Select only one."
            "Profiles and rule files" -> "Paste only your own trusted settings. Direct rules bypass the VPN."
            else -> "Blank = core default. Save and reconnect to apply."
        }
        form.addView(text(hint, 13f))
        if (title == "VPN and power") {
            val battery = MaterialButton(this)
            batteryAction = battery
            form.addView(battery)
            updateBatteryAction()
        }
        val inputs = mutableMapOf<CoreOptions.Field, () -> String>()
        for (field in fields) {
            val current = prefs.getString("core."+field.key, "").orEmpty()
            form.addView(text(field.label, 15f, textMain, true).apply { setPadding(0,dp(16),0,0) })
            if (field.choices.isEmpty()) {
                val input = EditText(this).apply {
                    setSingleLine(!field.multiline)
                    if (field.multiline) minLines = 3
                    if (field.secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    setText(current)
                }
                form.addView(input)
                inputs[field] = { input.text.toString().trim() }
            } else {
                val choices = listOf("") + field.choices.split(" ")
                var selected = choices.indexOf(current).coerceAtLeast(0)
                val labels = if (field.key == "native") listOf("hev", "Zeptun", "Native")
                    else listOf("Default") + choices.drop(1)
                form.addView(chipGroup(labels, selected) { selected = it })
                inputs[field] = { choices[selected] }
            }
        }
        inputs.keys.firstOrNull { it.key == "config-json" }?.let { field ->
            for ((label, command) in listOf("Validate core JSON" to "--validate-config", "Preview redacted JSON" to "--config-json")) {
                form.addView(MaterialButton(this).apply {
                    text = label
                    setOnClickListener {
                        val value = inputs.getValue(field)().trim()
                        if (!field.valid(value) || value.isEmpty()) return@setOnClickListener
                        val file = java.io.File.createTempFile("validate", ".json", cacheDir)
                        file.writeText(value)
                        val flags = listOf(command, file.absolutePath) +
                            if (command == "--config-json") listOf("--dump-config") else emptyList()
                        runProbe(label, flags, file)
                    }
                })
            }
        }
        val dialog = AlertDialog.Builder(this).setTitle(title)
            .setView(ScrollView(this).apply { addView(form) })
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null)
            .setNeutralButton("Reset group") { _, _ ->
                prefs.edit().apply { fields.forEach { remove("core."+it.key) } }.apply()
                updateSummary()
            }.show()
        if (title == "VPN and power") dialog.setOnDismissListener { batteryAction = null }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val next = CoreOptions.values(prefs, modeIdx).toMutableMap()
            val edit = prefs.edit()
            for ((field, read) in inputs) {
                val value = read()
                if (!field.valid(value)) {
                    android.widget.Toast.makeText(this, "Check " + field.label, android.widget.Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                edit.putString("core."+field.key, value)
                if (value.isBlank()) next.remove(field.key) else next[field.key] = value
            }
            CoreOptions.validate(next)?.let { problem ->
                android.widget.Toast.makeText(this, problem, android.widget.Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            edit.apply()
            updateSummary()
            dialog.dismiss()
        }
    }

    private fun showDoctor() {
        val flags = listOf("--dpi", "--nat64", "--json")
        val enabled = BooleanArray(flags.size)
        AlertDialog.Builder(this).setTitle("Run network probes")
            .setMultiChoiceItems(arrayOf("DPI", "NAT64", "JSON output"), enabled) { _, i, on -> enabled[i] = on }
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Run") { _, _ ->
                runProbe("Network diagnostics", listOf("doctor") + flags.filterIndexed { i, _ -> enabled[i] })
            }.show()
    }

    private fun runProbe(title: String, flags: List<String>, temporary: java.io.File? = null) {
        val args = listOf(applicationInfo.nativeLibraryDir + "/libaether.so") + flags
        val report = AlertDialog.Builder(this).setTitle(title)
            .setMessage("Testing…").setNegativeButton("Close", null).show()
        val process = java.util.concurrent.atomic.AtomicReference<java.lang.Process>()
        val closed = java.util.concurrent.atomic.AtomicBoolean()
        report.setOnDismissListener {
            closed.set(true)
            process.get()?.destroyForcibly()
        }
        kotlin.concurrent.thread {
            val result = runCatching {
                val builder = ProcessBuilder(args).directory(filesDir).redirectErrorStream(true)
                builder.environment()["HOME"] = filesDir.absolutePath
                builder.environment()["TMPDIR"] = cacheDir.absolutePath
                val child = builder.start()
                process.set(child)
                if (closed.get()) child.destroyForcibly()
                val timer = kotlin.concurrent.thread {
                    if (!child.waitFor(if ("--sni-check" in flags) 600L else 120L, java.util.concurrent.TimeUnit.SECONDS)) child.destroyForcibly()
                }
                val output = child.inputStream.bufferedReader().use { it.readText() }
                timer.join()
                output + "\nExit " + child.waitFor()
            }.getOrElse { it.message ?: "Diagnostics failed" }
            temporary?.delete()
            runOnUiThread { if (!isDestroyed && report.isShowing) report.setMessage(result) }
        }
    }

    private fun showCountryPicker() {
        val sheet = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surface)
            setPadding(dp(20), dp(18), dp(20), dp(20))
        }
        container.addView(text("Handshake country", 20f, textMain, bold = true))
        container.addView(text(
            "Psiphon egress country for the handshake — flag, name and code. " +
                "Availability can vary; Germany (DE) is the proven default from Iran.",
            12.5f, textMuted
        ).apply { setPadding(0, dp(6), 0, dp(14)) })

        val search = EditText(this).apply {
            hint = "Search country…"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setTextColor(textMain)
            setHintTextColor(textMuted)
            background = rounded(surface2, 16, outline)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        container.addView(search)

        // null entry = custom proxy row, always first
        var rows: List<Country?> = listOf(null) + Settings.HANDSHAKE_COUNTRIES
        val adapter = object : BaseAdapter() {
            override fun getCount() = rows.size
            override fun getItem(position: Int) = rows[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val country = rows[position]
                val selected = country?.code?.equals(handshakeValue, ignoreCase = true) == true ||
                    (country == null && Settings.country(handshakeValue) == null)
                return LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    if (selected) background = rounded(Color.parseColor("#0E3A3A"), 16, accent)
                    addView(text(country?.flag ?: "🌐", 30f).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT)
                        gravity = Gravity.CENTER
                    })
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                            .apply { marginStart = dp(10) }
                        addView(text(country?.nameEn ?: "Custom proxy…", 16f, textMain, bold = selected))
                        addView(text(
                            if (country != null) "${country.nameFa}  •  ${country.code}"
                            else "socks5:// or http:// proxy address",
                            12f, textMuted
                        ).apply { setPadding(0, dp(3), 0, 0) })
                    })
                    if (selected) addView(text("✓", 20f, accent, bold = true))
                }
            }
        }
        val list = ListView(this).apply {
            this.adapter = adapter
            divider = null
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(520)
            ).apply { topMargin = dp(12) }
            setOnItemClickListener { _, _, position, _ ->
                val country = rows[position]
                sheet.dismiss()
                if (country == null) {
                    showCustomProxyDialog()
                } else {
                    handshakeValue = country.code
                    useHandshake = true
                    updateCountryRow()
                    saveSettings()
                    updateSummary()
                }
            }
        }
        container.addView(list)
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase().orEmpty()
                rows = if (q.isEmpty()) {
                    listOf(null) + Settings.HANDSHAKE_COUNTRIES
                } else {
                    Settings.HANDSHAKE_COUNTRIES.filter {
                        it.nameEn.lowercase().contains(q) || it.nameFa.contains(q) ||
                            it.code.lowercase() == q
                    }
                }
                adapter.notifyDataSetChanged()
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        sheet.setContentView(container)
        sheet.show()
    }

    private fun showCustomProxyDialog() {
        val input = EditText(this).apply {
            hint = "socks5://127.0.0.1:1080"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            if (Settings.country(handshakeValue) == null) setText(handshakeValue)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Custom handshake proxy")
            .setMessage("Proxy URL used for the HTTP/3 handshake instead of a Psiphon country.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotEmpty()) {
                    handshakeValue = value
                    useHandshake = true
                    updateCountryRow()
                    saveSettings()
                    updateSummary()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateState(force: Boolean = false) {
        val connected = CoreState.running && CoreState.status.startsWith("Connected")
        val state = when {
            connected -> 2
            CoreState.running -> 1
            else -> 0
        }
        statusText.text = CoreState.status
        if (state == lastState && !force) return
        lastState = state
        when (state) {
            2 -> {
                statusPill.text = "●  Connected"
                statusPill.setTextColor(accent)
                heroLabel.text = "STOP"
                heroLabel.setTextColor(onAccent)
                heroIcon.setColorFilter(onAccent)
                heroButton.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR, intArrayOf(accent, accent2)
                ).apply { shape = GradientDrawable.OVAL }
                heroRing.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(2), accent)
                }
                heroRing.alpha = 0.55f
                stopPulse()
            }
            1 -> {
                statusPill.text = "●  Connecting"
                statusPill.setTextColor(amber)
                heroLabel.text = "STOP"
                heroLabel.setTextColor(onAccent)
                heroIcon.setColorFilter(onAccent)
                heroButton.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(amber, Color.parseColor("#F59E0B"))
                ).apply { shape = GradientDrawable.OVAL }
                heroRing.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(2), amber)
                }
                startPulse()
            }
            else -> {
                statusPill.text = "●  Stopped"
                statusPill.setTextColor(textMuted)
                heroLabel.text = "CONNECT"
                heroLabel.setTextColor(textMain)
                heroIcon.setColorFilter(accent)
                heroButton.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(surface2)
                    setStroke(dp(2), accent)
                }
                heroRing.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(2), accent)
                }
                heroRing.alpha = 0.35f
                stopPulse()
            }
        }
    }

    private fun startPulse() {
        if (pulse?.isRunning == true) return
        pulse = ObjectAnimator.ofPropertyValuesHolder(
            heroRing,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.14f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.14f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.65f, 0f)
        ).apply {
            duration = 1400
            repeatCount = ObjectAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun stopPulse() {
        pulse?.cancel()
        pulse = null
        heroRing.scaleX = 1f
        heroRing.scaleY = 1f
    }

    private fun saveSettings() {
        if (!::sniEdit.isInitialized) return
        Settings.prefs(this).edit()
            .putInt("mode", modeIdx)
            .putBoolean("useHandshake", useHandshake)
            .putString("handshakeVia", handshakeValue.trim())
            .putInt("nat64", nat64Idx)
            .putString("sni", sniEdit.text.toString().trim())
            .putInt("scan", scanIdx)
            .putInt("noize", noizeIdx)
            .apply()
    }

    private fun startVpn() {
        saveSettings()
        setLogExpanded(true)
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

    private var batteryAction: MaterialButton? = null

    private fun updateBatteryAction() {
        val button = batteryAction ?: return
        val exempt = getSystemService(android.os.PowerManager::class.java)
            .isIgnoringBatteryOptimizations(packageName)
        button.text = if (exempt) "Battery optimization off • manage" else "Turn off battery optimization"
        button.setOnClickListener {
            val app = android.net.Uri.parse("package:$packageName")
            val intents = mutableListOf<Intent>()
            if (!exempt) intents += Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)
            intents += Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            intents += Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
            for (intent in intents) {
                try {
                    startActivity(intent)
                    return@setOnClickListener
                } catch (_: android.content.ActivityNotFoundException) {
                    continue
                } catch (_: SecurityException) {
                    continue
                }
            }
            Toast.makeText(this, "Open Settings → Apps → Aether → Battery", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        updateBatteryAction()
        handler.post(ticker)
    }

    override fun onPause() {
        saveSettings()
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroy() {
        stopPulse()
        super.onDestroy()
    }
}
