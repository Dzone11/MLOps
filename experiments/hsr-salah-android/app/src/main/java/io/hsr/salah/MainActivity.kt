package io.hsr.salah

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private lateinit var layout: LinearLayout
    private lateinit var timesBox: TextView
    private lateinit var status: TextView
    private lateinit var enableButton: Button
    private val bg = Color.rgb(9, 13, 21)
    private val textColor = Color.rgb(236, 242, 249)
    private val subtle = Color.rgb(161, 179, 198)
    private val accent = Color.rgb(146, 221, 199)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        Scheduler.channels(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(bg) }
        layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(36, 52, 36, 44) }
        scroll.addView(layout)
        setContentView(scroll)
        text("HSR SALAH", 13, accent, true)
        text("Prayer reminders", 30, textColor, true)
        text("Lifesight Innovation Hub · Sector 7, HSR Layout", 13, subtle)
        text("Bengaluru, India · Asia/Kolkata (IST)", 12, subtle)
        text("Daily calculated prayer starts", 18, textColor, true, top = 24)
        timesBox = text("Loading...", 17, textColor)
        text("Source: AlAdhan calculations (Karachi method by default). Not verified mosque Adhan or iqamah times.", 12, subtle)
        text("Reminder lead time", 16, textColor, true, top = 24)
        spinner(listOf("5 minutes", "10 minutes", "15 minutes", "20 minutes", "30 minutes"),
            listOf(5, 10, 15, 20, 30).indexOf(Times.lead(this)).coerceAtLeast(0)) { index ->
            Times.prefs(this).edit().putInt("lead", listOf(5, 10, 15, 20, 30)[index]).apply()
            Scheduler.scheduleAll(this)
        }
        text("Asr calculation", 16, textColor, true, top = 20)
        spinner(listOf("Hanafi (default)", "Standard / Shafi"), if (Times.school(this) == 1) 0 else 1) { index ->
            Times.prefs(this).edit().putInt("school", if (index == 0) 1 else 0).apply()
            updateUi(); refresh()
        }
        text("Calculation method", 16, textColor, true, top = 20)
        spinner(listOf("University of Islamic Sciences, Karachi", "Muslim World League"),
            if (Times.method(this) == 1) 0 else 1) { index ->
            Times.prefs(this).edit().putInt("method", if (index == 0) 1 else 3).apply()
            updateUi(); refresh()
        }
        enableButton = button("Enable phone reminders") {
            if (Times.enabled(this)) {
                Times.prefs(this).edit().putBoolean("enabled", false).apply()
                Scheduler.scheduleAll(this); updateUi()
            } else {
                Times.prefs(this).edit().putBoolean("enabled", true).apply()
                requestNecessaryPermissions()
                updateUi()
            }
        }
        button("Refresh daily timetable") { refresh() }
        button("Send test notification") {
            if (requestNotificationsIfNeeded()) {
                Scheduler.notify(this, "HSR Salah test", "Notification permission works.", 9900)
            }
            updateUi()
        }
        status = text("", 12, subtle, top = 18)
        text("HOW IT WORKS", 13, accent, true, top = 22)
        text("Downloads monthly calendars, schedules up to 14 days of reminders, and refreshes after midnight, on launch, and after restart. Allow notifications and alarms & reminders for reliable operation. Battery restrictions and force-stop can delay or suppress alerts.", 13, subtle)
        text("Madeena Masjid is nearby but its daily Adhan times are not available in a verified automated feed. These are calculated prayer start times and may differ from the mosque Adhan.", 12, subtle, top = 18)
        updateUi()
        Scheduler.scheduleAll(this)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::enableButton.isInitialized) { Scheduler.scheduleAll(this); updateUi() }
    }

    private fun requestNotificationsIfNeeded(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            return false
        }
        return true
    }

    private fun requestNecessaryPermissions() {
        if (!requestNotificationsIfNeeded()) return
        requestExactIfNeeded()
        Scheduler.scheduleAll(this)
    }

    private fun requestExactIfNeeded() {
        if (Build.VERSION.SDK_INT >= 31 && !Scheduler.canExact(this)) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, perms, grants)
        if (code == 100) {
            if (grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) requestExactIfNeeded()
            Scheduler.scheduleAll(this)
            updateUi()
        }
    }

    private fun refresh() {
        if (::status.isInitialized) status.text = "Refreshing prayer calendars…"
        Times.refreshAsync(this) { result ->
            runOnUiThread { if (::status.isInitialized) status.text = result; updateUi() }
        }
    }

    private fun updateUi() {
        val today = LocalDate.now(Times.zone)
        val t = Times.cached(this, today)
        val formatter = DateTimeFormatter.ofPattern("h:mm a")
        val lines = if (t == null) "No timetable cached for $today. Check your connection and press Refresh."
            else Times.prayers.joinToString("\n") { prayer ->
                val raw = t.optString(prayer)
                val display = try { LocalTime.parse(raw).format(formatter) } catch (_: Exception) { raw }
                "$prayer       $display"
            }
        timesBox.text = "${today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy"))}\n\n$lines"
        enableButton.text = if (Times.enabled(this)) "Turn reminders OFF" else "Enable phone reminders"
        if (::status.isInitialized) {
            val statusLine = "Reminders: ${if(Times.enabled(this)) "ON" else "OFF"} · Notifications: ${if(Scheduler.canNotify(this)) "allowed" else "permission needed"} · Exact alarms: ${if(Scheduler.canExact(this)) "allowed" else "permission needed"}"
            val previous = status.text.toString().substringBefore("\n")
            status.text = "$previous\n$statusLine"
        }
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false, top: Int = 9): TextView {
        val view = TextView(this).apply {
            setText(value)
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setLineSpacing(4f, 1f)
        }
        layout.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = top })
        return view
    }

    private fun button(title: String, click: () -> Unit): Button {
        val view = Button(this).apply {
            text = title
            isAllCaps = false
            setOnClickListener { click() }
            setBackgroundColor(Color.rgb(36, 67, 64))
            setTextColor(textColor)
        }
        layout.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })
        return view
    }

    private fun spinner(options: List<String>, selected: Int, onSelected: (Int) -> Unit) {
        val sp = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, options)
            setSelection(selected)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                private var initiated = false
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    if (!initiated) { initiated = true; return }
                    onSelected(pos)
                }
            }
        }
        layout.addView(sp, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 7 })
    }
}
