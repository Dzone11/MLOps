package io.hsr.salah

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * HSR Salah - native, dependency-light UI.
 * The displayed times come from the cached AlAdhan response, not local calculation.
 * The source is not a verified mosque Adhan schedule.
 */
class MainActivity : Activity() {
    private enum class Tab { TODAY, WEEK, SETTINGS }
    private data class Palette(
        val background: Int, val surface: Int, val subtleSurface: Int,
        val foreground: Int, val secondary: Int, val outline: Int,
        val accent: Int, val heroTop: Int, val heroBottom: Int
    )

    private var tab = Tab.TODAY
    private var advancedExpanded = false
    private var statusLine = ""
    private var heroPrayer: TextView? = null
    private var heroCountdown: TextView? = null
    private var heroStartTime: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val countdownTick = object : Runnable {
        override fun run() {
            updateCountdown()
            handler.postDelayed(this, 30_000L)
        }
    }

    private val dark: Boolean
        get() {
            val preferences = Times.prefs(this)
            if (preferences.contains("ui_dark")) return preferences.getBoolean("ui_dark", false)
            return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

    private val palette: Palette
        get() = if (dark) Palette(
            Color.rgb(11, 16, 22), Color.rgb(22, 30, 38), Color.rgb(31, 43, 50),
            Color.rgb(247, 249, 250), Color.rgb(169, 186, 194), Color.rgb(48, 64, 74),
            Color.rgb(106, 225, 158), Color.rgb(18, 47, 60), Color.rgb(7, 24, 36)
        ) else Palette(
            Color.rgb(246, 248, 247), Color.WHITE, Color.rgb(235, 244, 240),
            Color.rgb(21, 35, 41), Color.rgb(104, 124, 129), Color.rgb(223, 231, 229),
            Color.rgb(20, 121, 78), Color.rgb(69, 129, 132), Color.rgb(19, 63, 77)
        )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Scheduler.channels(this)
        render()
        Times.refreshAsync(this) { result ->
            runOnUiThread { statusLine = result; render() }
        }
        handler.post(countdownTick)
    }

    override fun onResume() {
        super.onResume()
        Scheduler.scheduleAll(this)
        render()
    }

    override fun onDestroy() {
        handler.removeCallbacks(countdownTick)
        super.onDestroy()
    }

    private fun rounded(color: Int, radius: Int = 22, border: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(color)
            if (border != null) setStroke(dp(1), border)
        }

    private fun add(
        parent: LinearLayout, child: View, top: Int = 0, bottom: Int = 0
    ) {
        parent.addView(child, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        })
    }

    private fun label(
        text: String, size: Int, color: Int, weight: Boolean = false
    ): TextView = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        typeface = Typeface.create(if (weight) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        includeFontPadding = true
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(17), dp(17), dp(17), dp(17))
        background = rounded(palette.surface, 22, palette.outline)
        elevation = dp(1).toFloat()
    }

    private fun render() {
        val p = palette
        window.statusBarColor = p.background
        window.navigationBarColor = p.background
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.background)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(21), dp(20), dp(28))
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        when (tab) {
            Tab.TODAY -> renderToday(body)
            Tab.WEEK -> renderWeek(body)
            Tab.SETTINGS -> renderSettings(body)
        }
        root.addView(bottomNavigation(), LinearLayout.LayoutParams(-1, dp(82)))
        setContentView(root)
        updateCountdown()
    }


    private fun heading(parent: LinearLayout, title: String, subtitle: String) {
        val p = palette
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        add(column, label(title, 30, p.foreground, true))
        add(column, label(subtitle, 13, p.secondary), 3)
        row.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
        if (tab == Tab.TODAY) {
            val action = label("⚙", 23, p.foreground).apply {
                gravity = Gravity.CENTER
                contentDescription = "Open HSR Salah settings"
                background = rounded(p.surface, 16, p.outline)
                isClickable = true
                isFocusable = true
                setOnClickListener { tab = Tab.SETTINGS; render() }
            }
            row.addView(action, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
        add(parent, row, bottom = 22)
    }


    private fun renderToday(body: LinearLayout) {
        val p = palette
        val today = LocalDate.now(Times.zone)
        heading(body, "HSR Salah", "Sector 7, Bengaluru  ·  IST")

        val hero = FrameLayout(this).apply {
            minimumHeight = dp(208)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(p.heroTop, p.heroBottom)
            ).apply { cornerRadius = dp(27).toFloat() }
            clipToOutline = true
        }
        hero.addView(MosqueScene(this, p.accent), FrameLayout.LayoutParams(-1, -1))
        val heroContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(25), dp(24), dp(24))
        }
        add(heroContent, label("UP NEXT", 12, Color.rgb(210, 237, 226), true))
        heroPrayer = label("—", 38, Color.WHITE, true)
        add(heroContent, heroPrayer!!, 7)
        heroCountdown = label("Loading prayer times", 21, Color.WHITE, true)
        add(heroContent, heroCountdown!!, 3)
        heroStartTime = label("Prayer time unavailable", 13, Color.rgb(214, 236, 230))
        add(heroContent, heroStartTime!!, 8)
        hero.addView(heroContent, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
        add(body, hero, bottom = 23)

        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        add(section, label("Today's prayers", 20, p.foreground, true))
        add(section, label(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)),
            13, p.secondary), 3)
        add(body, section, bottom = 13)

        val schedule = card()
        schedule.setPadding(dp(10), dp(10), dp(10), dp(10))
        val timings = Times.cached(this, today)
        if (timings == null) {
            add(schedule, label("No timetable available. Use Refresh below to load prayer times.",
                14, p.secondary).apply { setPadding(dp(9), dp(18), dp(9), dp(18)) })
        } else {
            val upcoming = nextPrayer()?.first
            Times.prayers.forEachIndexed { index, prayer ->
                val isNext = prayer == upcoming
                val line = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(59)
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = rounded(if (isNext) p.subtleSurface else p.surface, 15)
                }
                val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                add(left, label(prayer, 16, if (isNext) p.accent else p.foreground, isNext))
                if (isNext) {
                    add(left, label("NEXT PRAYER", 10, p.accent, true), 2)
                }
                line.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
                line.addView(label(displayTime(timings.optString(prayer)), 16,
                    if (isNext) p.accent else p.foreground, true))
                add(schedule, line, if (index == 0) 0 else 2)
            }
        }
        add(body, schedule, bottom = 15)
        add(body, dataCard())
    }


    private fun dataCard(): LinearLayout {
        val p = palette
        val source = card()
        val headingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        add(headingText, label("Timetable source", 15, p.foreground, true))
        add(headingText, label("AlAdhan · calculated times", 12, p.secondary), 3)
        headingRow.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        val refresh = label("Refresh ↻", 13, p.accent, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(p.subtleSurface, 12)
            contentDescription = "Refresh prayer timetable"
            isClickable = true
            isFocusable = true
            setOnClickListener { refresh(true) }
        }
        headingRow.addView(refresh)
        add(source, headingRow)
        val synced = Times.lastSync(this)
        val updated = if (synced == 0L) "Not yet synced" else
            Instant.ofEpochMilli(synced).atZone(Times.zone)
                .format(DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)) + " IST"
        add(source, label("Last updated: $updated", 12, p.secondary), 13)
        add(source, label("Prayer starts are estimates, not mosque-confirmed Adhan times.",
            12, p.secondary), 5)
        if (statusLine.isNotBlank()) {
            add(source, label(statusLine, 12, p.accent), 8)
        }
        return source
    }


    private fun renderWeek(body: LinearLayout) {
        val p = palette
        heading(body, "Prayer calendar", "Next seven days  ·  Bengaluru IST")
        val today = LocalDate.now(Times.zone)
        for (d in 0L..6L) {
            val day = today.plusDays(d)
            val item = card()
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dayTitle = (if (d == 0L) "Today  ·  " else "") +
                day.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
            header.addView(label(dayTitle, 16, p.foreground, true),
                LinearLayout.LayoutParams(0, -2, 1f))
            add(header, label("5 PRAYERS", 10, p.secondary, true))
            add(item, header, bottom = 12)
            val cached = Times.cached(this, day)
            if (cached == null) {
                add(item, label("Timetable not downloaded", 13, p.secondary))
            } else {
                Times.prayers.forEachIndexed { index, prayer ->
                    val line = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        minimumHeight = dp(31)
                    }
                    line.addView(label(prayer, 14, p.secondary),
                        LinearLayout.LayoutParams(0, -2, 1f))
                    line.addView(label(displayTime(cached.optString(prayer)),
                        14, p.foreground, true))
                    add(item, line, if (index == 0) 0 else 3)
                }
            }
            add(body, item, bottom = 12)
        }
        add(body, label("Times are calculated using AlAdhan. Confirm local mosque prayer times independently.",
            12, p.secondary), 5)
    }

    private fun renderSettings(body: LinearLayout) {
        val p = palette
        heading(body, "Settings", "Make HSR Salah yours")
        val preferences = card()
        add(preferences, label("APPEARANCE", 12, p.secondary, true), bottom = 13)
        val theme = Switch(this).apply {
            text = "Dark mode"
            textSize = 16f
            setTextColor(p.foreground)
            isChecked = dark
            setOnCheckedChangeListener { _, selected ->
                Times.prefs(this@MainActivity).edit().putBoolean("ui_dark", selected).apply()
                render()
            }
        }
        add(preferences, theme, bottom = 11)
        add(preferences, label("Light and dark themes designed for easy reading.",
            12, p.secondary))
        add(body, preferences, bottom = 12)

        val reminders = card()
        add(reminders, label("REMINDERS", 12, p.secondary, true), bottom = 13)
        val enabled = Switch(this).apply {
            text = "Prayer notifications"
            textSize = 16f
            setTextColor(p.foreground)
            isChecked = Times.enabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                Times.prefs(this@MainActivity).edit().putBoolean("enabled", checked).apply()
                if (checked) requestNecessaryPermissions()
                Scheduler.scheduleAll(this@MainActivity)
            }
        }
        add(reminders, enabled)
        val leadOptions = listOf(5, 10, 15, 20, 30)
        actionRow(reminders, "Remind me before prayer",
            Times.lead(this).toString() + " minutes") {
            val index = leadOptions.indexOf(Times.lead(this)).coerceAtLeast(0)
            Times.prefs(this).edit().putInt("lead", leadOptions[(index + 1) % leadOptions.size]).apply()
            Scheduler.scheduleAll(this)
            render()
        }
        actionRow(reminders, "Send test notification", "Test now") {
            if (requestNotificationsIfNeeded()) {
                Scheduler.notify(this, "HSR Salah test", "Your notification permission is working.", 9900)
            }
        }
        add(reminders, label(
            "Notifications: " + (if (Scheduler.canNotify(this)) "allowed" else "permission required") +
            "  •  Precise alarms: " + (if (Scheduler.canExact(this)) "allowed" else "permission required"),
            12, p.secondary
        ), top = 10)
        add(body, reminders, bottom = 12)

        val advanced = card()
        actionRow(advanced, "Advanced prayer settings",
            if (advancedExpanded) "Hide  ⌃" else "Show  ⌄") {
            advancedExpanded = !advancedExpanded
            render()
        }
        if (advancedExpanded) {
            add(advanced, label("The API calculates prayer starts using these methods.",
                12, p.secondary), top = 6, bottom = 7)
            actionRow(advanced, "Calculation method",
                if (Times.method(this) == 1) "Karachi" else "Muslim World League") {
                Times.prefs(this).edit().putInt("method", if (Times.method(this) == 1) 3 else 1).apply()
                Scheduler.scheduleAll(this)
                render()
                refresh(true)
            }
            actionRow(advanced, "Asr calculation",
                if (Times.school(this) == 1) "Hanafi" else "Standard / Shafi") {
                Times.prefs(this).edit().putInt("school", if (Times.school(this) == 1) 0 else 1).apply()
                Scheduler.scheduleAll(this)
                render()
                refresh(true)
            }
        }
        add(body, advanced, bottom = 12)
        val privacy = card()
        add(privacy, label("PRIVACY & LOCATION", 12, p.secondary, true), bottom = 11)
        add(privacy, label("Lifesight Innovation Hub · HSR Layout, Sector 7", 14, p.foreground))
        add(privacy, label("Bengaluru · Asia/Kolkata (UTC+05:30)", 12, p.secondary), 4)
        add(privacy, label("No account, analytics, advertising SDK, or location permission. " +
            "HTTPS timetable requests use configured office coordinates. " +
            "Prayer times are calculated and may differ from Madeena Masjid's Adhan.",
            12, p.secondary), 13)
        add(body, privacy)
    }

    private fun actionRow(parent: LinearLayout, title: String, value: String, onTap: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(13), 0, dp(13))
            minimumHeight = dp(54)
            isClickable = true
            isFocusable = true
            contentDescription = title + ", " + value
            setOnClickListener { onTap() }
        }
        row.addView(label(title, 14, palette.foreground), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(label(value, 12, palette.accent, true))
        add(parent, row)
    }


    private fun bottomNavigation(): LinearLayout {
        val p = palette
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(10))
            background = rounded(p.surface, 0, p.outline)
        }
        val tabs = listOf(
            Triple(Tab.TODAY, "⌂", "Today"),
            Triple(Tab.WEEK, "▦", "Calendar"),
            Triple(Tab.SETTINGS, "⚙", "Settings")
        )
        tabs.forEach { entry ->
            val selected = tab == entry.first
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(6))
                minimumHeight = dp(54)
                background = rounded(if (selected) p.subtleSurface else p.surface, 17)
                contentDescription = entry.third + (if (selected) " tab, selected" else " tab")
                isSelected = selected
                isFocusable = true
                isClickable = true
                setOnClickListener { tab = entry.first; render() }
            }
            add(col, label(entry.second, 21,
                if (selected) p.accent else p.secondary, selected).apply {
                gravity = Gravity.CENTER
            })
            add(col, label(entry.third, 12,
                if (selected) p.accent else p.secondary, selected).apply {
                gravity = Gravity.CENTER
            }, 1)
            bar.addView(col, LinearLayout.LayoutParams(0, -1, 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
        return bar
    }


    private fun nextPrayer(): Triple<String, Long, LocalTime>? {
        val now = ZonedDateTime.now(Times.zone)
        for (offset in 0L..1L) {
            val day = now.toLocalDate().plusDays(offset)
            val cached = Times.cached(this, day) ?: continue
            for (prayer in Times.prayers) {
                val time = try {
                    LocalTime.parse(cached.optString(prayer))
                } catch (_: Exception) { continue }
                val target = ZonedDateTime.of(day, time, Times.zone)
                val remaining = Duration.between(now, target).seconds
                if (remaining >= 0) return Triple(prayer, remaining, time)
            }
        }
        return null
    }

    private fun updateCountdown() {
        val upcoming = nextPrayer()
        heroPrayer?.text = upcoming?.first ?: "No timetable"
        val seconds = upcoming?.second
        heroCountdown?.text = if (seconds == null) "Refresh to load times" else {
            val hours = seconds / 3600
            val minutes = (seconds % 3600) / 60
            if (hours > 0) "In " + hours + "h " + minutes + "m" else "In " + minutes + " min"
        }
        heroStartTime?.text = upcoming?.third?.format(
            DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
        )?.let { "Prayer begins at $it  ·  IST" }
            ?: "Calculated prayer starts · AlAdhan"
    }

    private fun displayTime(raw: String): String = try {
        LocalTime.parse(raw).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    } catch (_: Exception) { "—" }

    private fun refresh(force: Boolean) {
        statusLine = "Refreshing prayer calendar…"
        if (tab == Tab.TODAY) render()
        Times.refreshAsync(this, force = force) { result ->
            runOnUiThread { statusLine = result; render() }
        }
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
        if (Build.VERSION.SDK_INT >= 31 && !Scheduler.canExact(this)) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:" + packageName)))
        }
        Scheduler.scheduleAll(this)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                requestNecessaryPermissions()
            }
            Scheduler.scheduleAll(this)
            render()
        }
    }

    private class MosqueScene(
        context: MainActivity, private val accent: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            paint.color = Color.argb(65, 226, 254, 245)
            canvas.drawCircle(w * .84f, h * .24f, w * .065f, paint)
            paint.color = Color.argb(50, 0, 13, 31)
            canvas.drawRect(w * .60f, h * .76f, w * .99f, h, paint)
            canvas.drawOval(RectF(w * .69f, h * .46f, w * .90f, h * .89f), paint)
            canvas.drawRect(w * .94f, h * .40f, w * .97f, h, paint)
            canvas.drawOval(RectF(w * .935f, h * .34f, w * .975f, h * .44f), paint)
            canvas.drawRect(w * .62f, h * .56f, w * .64f, h, paint)
            paint.color = accent
            paint.alpha = 55
            canvas.drawCircle(w * .79f, h * .48f, w * .016f, paint)
            paint.alpha = 255
        }
    }
}
