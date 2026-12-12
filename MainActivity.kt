package com.archer.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private val BG = Color.parseColor("#050A14")
    private val GREEN = Color.parseColor("#00FF66")
    private val CYAN = Color.parseColor("#00E5FF")
    private val ORANGE = Color.parseColor("#FF8A00")
    private val GOLD = Color.parseColor("#FFC107")

    private lateinit var store: Store
    private lateinit var orb: OrbView
    private lateinit var transcript: TextView
    private lateinit var transcriptScroll: ScrollView
    private lateinit var status: TextView
    private lateinit var toggle: TextView
    private lateinit var headlines: TextView
    private lateinit var tasksView: TextView

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var news: List<NewsItem> = emptyList()
    private var uiActive = false
    private var setupDlg: AlertDialog? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun box(stroke: Int, fill: Int = Color.parseColor("#0A1220"), radius: Int = 12) =
        GradientDrawable().apply {
            setColor(fill); cornerRadius = dp(radius).toFloat(); setStroke(dp(2), stroke)
        }

    private fun label(text: String, color: Int, size: Float = 12f, bold: Boolean = true) =
        TextView(this).apply {
            this.text = text; setTextColor(color); textSize = size
            typeface = Typeface.MONOSPACE
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun chip(text: String, color: Int, onClick: () -> Unit) = label(text, color, 11f).apply {
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(10), dp(10), dp(10))
        background = box(color, radius = 20)
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        buildUi()
        loadNews(false)
        if (!Perms.allOk(this) && !store.setupShown) {
            store.setupShown = true
            ui.postDelayed({ setupDialog() }, 400)
        } else if (store.apiKey.isBlank()) ui.postDelayed({ settingsDialog() }, 500)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.getBooleanExtra("news", false) == true) { i.removeExtra("news"); showNewsPanel() }
    }

    override fun onResume() {
        super.onResume()
        ArcherService.stateCb = { st -> runOnUiThread { applyState(st) } }
        ArcherService.logCb = { runOnUiThread { syncLog(); refreshCards() } }
        uiActive = ArcherService.running()
        applyToggle()
        applyState(ArcherService.state)
        syncLog(); refreshCards()
        if (setupDlg?.isShowing == true) { setupDlg?.dismiss(); setupDialog() }
    }

    override fun onPause() {
        ArcherService.stateCb = null
        ArcherService.logCb = null
        super.onPause()
    }

    // ---------------------------------------------------------------- UI

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(dp(14), dp(14), dp(14), dp(10))
        }

        // header
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(label("ARCHER AI", GREEN, 16f), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(label("●", GREEN, 18f))
        root.addView(head)

        // top buttons
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun lp() = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(10), dp(3), dp(6)) }
        top.addView(chip("CAMERA", CYAN) {
            try { startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) } catch (_: Exception) {}
        }, lp())
        top.addView(chip("NEWS", GOLD) { showNewsPanel() }, lp())
        top.addView(chip("SHARE", GREEN) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, ArcherService.logBuf.toString())
            }, "Share transcript"))
        }, lp())
        root.addView(top)

        // transcript
        transcript = label("Start chepe kotha bolo...", Color.WHITE, 13f, false)
        transcriptScroll = ScrollView(this).apply {
            background = box(GREEN)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            addView(transcript)
        }
        root.addView(label("TRANSCRIPT", GREEN, 10f).apply { setPadding(dp(4), dp(4), 0, dp(2)) })
        root.addView(transcriptScroll, LinearLayout.LayoutParams(-1, 0, 1.1f))

        // nodes + orb
        val mid = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val nodes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun nlp() = LinearLayout.LayoutParams(dp(96), -2).apply { setMargins(0, dp(5), 0, dp(5)) }
        nodes.addView(chip("MEMORY", CYAN) { memoryDialog() }, nlp())
        nodes.addView(chip("CHAT", ORANGE) { chatDialog() }, nlp())
        nodes.addView(chip("SOUL", Color.LTGRAY) { soulDialog() }, nlp())
        nodes.addView(chip("SETTINGS", GREEN) { settingsDialog() }, nlp())
        mid.addView(nodes)
        orb = OrbView(this)
        mid.addView(orb, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(mid, LinearLayout.LayoutParams(-1, 0, 1.6f))

        // status + toggle
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(8)) }
        status = label("IDLE", GOLD, 12f)
        bar.addView(status, LinearLayout.LayoutParams(0, -2, 1f))
        toggle = chip("START", GREEN) { if (uiActive) stopAll() else startAll() }
        bar.addView(toggle, LinearLayout.LayoutParams(dp(110), -2))
        root.addView(bar)

        // bottom cards
        val bottom = LinearLayout(this)
        headlines = label("Headline nai", Color.WHITE, 11f, false)
        tasksView = label("Kono task nai", Color.WHITE, 11f, false)
        fun card(title: String, color: Int, tv: TextView, click: () -> Unit) =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = box(color)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                addView(label(title, color, 10f))
                addView(tv)
                setOnClickListener { click() }
            }
        bottom.addView(card("TODAY HEADLINES", ORANGE, headlines) { showNewsPanel() },
            LinearLayout.LayoutParams(0, dp(90), 1f).apply { setMargins(0, 0, dp(4), 0) })
        bottom.addView(card("TODAY TASKS", GREEN, tasksView) { tasksDialog() },
            LinearLayout.LayoutParams(0, dp(90), 1f).apply { setMargins(dp(4), 0, 0, 0) })
        root.addView(bottom)

        setContentView(root)
        refreshCards()
    }

    private fun refreshCards() {
        val t = store.list("tasks")
        tasksView.text = if (t.isEmpty()) "Kono task nai" else t.take(3).joinToString("\n") { "• $it" }
        headlines.text = if (news.isEmpty()) "Headline nai" else news.take(2).joinToString("\n") { "• " + it.title.take(48) }
    }

    private fun applyState(st: String) {
        status.text = st
        orb.state = when (st) {
            "LISTENING" -> OrbView.State.LISTENING
            "THINKING" -> OrbView.State.THINKING
            "SPEAKING" -> OrbView.State.SPEAKING
            else -> OrbView.State.IDLE
        }
    }

    private fun syncLog() {
        val t = ArcherService.logBuf.toString().trim()
        if (t.isNotEmpty()) transcript.text = t
        transcriptScroll.post { transcriptScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun applyToggle() {
        if (uiActive) { toggle.text = "STOP"; toggle.setTextColor(Color.RED); toggle.background = box(Color.RED, radius = 20) }
        else { toggle.text = "START"; toggle.setTextColor(GREEN); toggle.background = box(GREEN, radius = 20) }
    }

    // ---------------------------------------------------------------- voice service control

    private fun startAll() {
        if (!Perms.micOk(this)) { setupDialog(); return }
        if (store.apiKey.isBlank()) Toast.makeText(this, "API key chhara shudhu chhoto command cholbe", Toast.LENGTH_LONG).show()
        ContextCompat.startForegroundService(this, Intent(this, ArcherService::class.java))
        uiActive = true; applyToggle()
        if (!Perms.overlayOn(this) || !Perms.accessibilityOn(this))
            Toast.makeText(this, "Pura feature-er jonno SETTINGS > PERMISSIONS dekho", Toast.LENGTH_LONG).show()
    }

    private fun stopAll() {
        stopService(Intent(this, ArcherService::class.java))
        uiActive = false; applyToggle(); applyState("IDLE")
    }

    // ---------------------------------------------------------------- permissions guide

    private fun openAppSettings() =
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    private fun fixRuntime(perms: List<String>) {
        val missing = perms.filter { !Perms.granted(this, it) }
        if (missing.isEmpty()) return
        val blocked = store.asked && missing.any { !ActivityCompat.shouldShowRequestPermissionRationale(this, it) }
        if (blocked) {
            Toast.makeText(this, "Settings > Permissions-e giye Allow koro", Toast.LENGTH_LONG).show()
            openAppSettings()
        } else {
            store.asked = true
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1)
        }
    }

    private fun setupDialog() {
        setupDlg?.dismiss()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(4)) }
        fun row(title: String, note: String, ok: Boolean, fix: () -> Unit, extra: Pair<String, () -> Unit>? = null) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
            val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            top.addView(label((if (ok) "✓ " else "✗ ") + title, if (ok) GREEN else ORANGE, 12f), LinearLayout.LayoutParams(0, -2, 1f))
            if (!ok) top.addView(chip("FIX", CYAN) { fix() }, LinearLayout.LayoutParams(dp(70), -2))
            r.addView(top)
            r.addView(label(note, Color.LTGRAY, 10f, false))
            if (!ok && extra != null) r.addView(chip(extra.first, Color.LTGRAY) { extra.second() },
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
            col.addView(r)
        }
        row("Mic (dorkari)", "Kotha shunte lagbe", Perms.micOk(this), { fixRuntime(Perms.core) })
        row("Contacts, Call, SMS", "Naam diye call/message korte", Perms.phoneOk(this), { fixRuntime(Perms.phone) })
        if (Build.VERSION.SDK_INT >= 33)
            row("Notification", "Background-e cholar notice", Perms.notifOk(this),
                { fixRuntime(listOf(Manifest.permission.POST_NOTIFICATIONS)) })
        row("Accessibility", "Scroll, tap, WhatsApp auto-Send", Perms.accessibilityOn(this),
            { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            if (Build.VERSION.SDK_INT >= 33) "Restricted? APP INFO > ⋮ > Allow restricted settings" to { openAppSettings() } else null)
        row("Display over other apps", "Onno app-er upor ARCHER orb", Perms.overlayOn(this),
            { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) })
        row("Battery: Unrestricted", "Screen off-e-o cholar jonno", Perms.batteryOk(this), {
            try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
            catch (_: Exception) { openAppSettings() }
        })
        setupDlg = AlertDialog.Builder(this)
            .setTitle("PERMISSIONS")
            .setView(ScrollView(this).apply { addView(col) })
            .setPositiveButton("Done", null)
            .setNeutralButton("App settings") { _, _ -> openAppSettings() }
            .show()
    }

    // ---------------------------------------------------------------- news

    private fun loadNews(open: Boolean) {
        io.execute {
            try {
                val n = News.fetch("artificial intelligence")
                ui.post { news = n; refreshCards(); if (open) showNewsPanel() }
            } catch (e: Exception) {
                ui.post { if (open) Toast.makeText(this, "News load hoyni", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun showNewsPanel() {
        if (news.isEmpty()) { loadNews(true); return }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        for (n in news) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = box(Color.parseColor("#3A5AA8"), Color.parseColor("#2A4488"))
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener {
                    try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(n.link))) } catch (_: Exception) {}
                }
            }
            c.addView(label(n.title, Color.WHITE, 13f))
            if (n.desc.isNotBlank()) c.addView(label(n.desc.take(160), Color.parseColor("#DDE6FF"), 11f, false))
            col.addView(c, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(5), 0, dp(5)) })
        }
        AlertDialog.Builder(this)
            .setTitle("Information panel")
            .setView(ScrollView(this).apply { addView(col) })
            .setPositiveButton("Close", null)
            .setNeutralButton("Refresh") { _, _ -> news = emptyList(); loadNews(true) }
            .show()
    }

    // ---------------------------------------------------------------- dialogs

    private fun input(hint: String, value: String = "", multi: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(value)
        if (multi) { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE; minLines = 3 }
    }

    private fun settingsDialog() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val key = input("API key (Gemini ba Anthropic, auto chine nibe)", store.apiKey)
        val model = input("Model (khali rakhle auto: gemini-2.5-flash)", store.model)
        val name = input("Tomar naam", store.userName)
        val lang = input("Bhasha: bn ba en", store.lang)
        listOf(key, model, name, lang).forEach { col.addView(it, ViewGroup.LayoutParams(-1, -2)) }
        col.addView(chip("PERMISSIONS (shob ek jaygay)", CYAN) { setupDialog() }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(14), 0, dp(6)) })
        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(ScrollView(this).apply { addView(col) })
            .setPositiveButton("Save") { _, _ ->
                store.apiKey = key.text.toString()
                store.model = model.text.toString()
                store.userName = name.text.toString()
                store.lang = if (lang.text.toString().trim().lowercase() == "en") "en" else "bn"
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun soulDialog() {
        val e = input("Persona", store.soul, true)
        AlertDialog.Builder(this).setTitle("SOUL (ARCHER-er personality)").setView(e)
            .setPositiveButton("Save") { _, _ -> store.soul = e.text.toString() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun memoryDialog() {
        val m = store.list("memory")
        AlertDialog.Builder(this).setTitle("MEMORY")
            .setMessage(if (m.isEmpty()) "Kichu mone rakhini. Bolo: \"amar naam ... mone rakho\"" else m.joinToString("\n\n") { "• $it" })
            .setPositiveButton("Close", null)
            .setNegativeButton("Clear all") { _, _ -> store.clear("memory") }
            .show()
    }

    private fun tasksDialog() {
        val t = store.list("tasks")
        if (t.isEmpty()) {
            val e = input("Notun task")
            AlertDialog.Builder(this).setTitle("TASKS").setView(e)
                .setPositiveButton("Add") { _, _ -> store.add("tasks", e.text.toString()); refreshCards() }
                .setNegativeButton("Close", null).show()
        } else {
            AlertDialog.Builder(this).setTitle("TASKS (tap = done)")
                .setItems(t.toTypedArray()) { _, i -> store.removeAt("tasks", i); refreshCards() }
                .setPositiveButton("Add") { _, _ ->
                    val e = input("Notun task")
                    AlertDialog.Builder(this).setTitle("Notun task").setView(e)
                        .setPositiveButton("Add") { _, _ -> store.add("tasks", e.text.toString()); refreshCards() }.show()
                }
                .setNegativeButton("Close", null).show()
        }
    }

    private fun chatDialog() {
        val e = input("Likhe bolo...")
        AlertDialog.Builder(this).setTitle("CHAT").setView(e)
            .setPositiveButton("Send") { _, _ ->
                val s = e.text.toString().trim()
                if (s.isNotEmpty()) {
                    if (ArcherService.running()) ArcherService.submit(s)
                    else Toast.makeText(this, "Age START chapo", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        if (setupDlg?.isShowing == true) { setupDlg?.dismiss(); setupDialog() }
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }
}
