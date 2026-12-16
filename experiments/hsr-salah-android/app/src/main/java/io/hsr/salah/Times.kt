package io.hsr.salah

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import javax.net.ssl.HttpsURLConnection
import java.time.LocalTime
import java.net.URL
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

object Times {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    val prayers = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-uuuu")
    private const val PREFS = "hsr_salah"
    private const val LAT = "12.912"
    private const val LON = "77.639"
    private val refreshExecutor = Executors.newSingleThreadExecutor()

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun lead(ctx: Context) = prefs(ctx).getInt("lead", 10)
    fun method(ctx: Context) = prefs(ctx).getInt("method", 1)
    fun school(ctx: Context) = prefs(ctx).getInt("school", 1)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("enabled", false)
    fun configKey(ctx: Context): String = "m${method(ctx)}_s${school(ctx)}"

    fun cached(ctx: Context, day: LocalDate): JSONObject? {
        val raw = prefs(ctx).getString("date_${configKey(ctx)}_$day", null) ?: return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }

    // Follow AlAdhan redirects, but never leave the HTTPS API origin.
    private fun fetchCalendarJson(initial: URL): String {
        var current = initial
        repeat(4) { hop ->
            require(current.protocol == "https" &&
                current.host.equals("api.aladhan.com", ignoreCase = true) &&
                (current.port == -1 || current.port == 443)) {
                "Rejected unsafe calendar redirect"
            }
            val conn = (current.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "HSR-Salah-Android/1.3.0")
            }
            try {
                val status = conn.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    require(hop < 3) { "Too many calendar redirects" }
                    val location = conn.getHeaderField("Location")
                        ?: throw IOException("Calendar HTTP $status without Location")
                    current = URL(current, location)
                    return@repeat
                }
                require(status == 200) { "Calendar HTTP $status" }
                return conn.inputStream.bufferedReader().use { reader ->
                    val limit = 512_000
                    val text = StringBuilder()
                    val buffer = CharArray(4096)
                    while (true) {
                        val n = reader.read(buffer)
                        if (n == -1) break
                        require(text.length + n <= limit) { "Calendar response too large" }
                        text.append(buffer, 0, n)
                    }
                    text.toString()
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Too many calendar redirects")
    }

    private fun fetchMonth(ctx: Context, monthDay: LocalDate): Int {
        val month = monthDay.monthValue
        val year = monthDay.year
        val url = URL("https://api.aladhan.com/v1/calendar?latitude=$LAT&longitude=$LON&month=$month&year=$year&method=${method(ctx)}&school=${school(ctx)}&timezonestring=Asia%2FKolkata")
        require(url.protocol == "https" && url.host == "api.aladhan.com")
        val content = fetchCalendarJson(url)
        val obj = JSONObject(content)
        require(obj.optInt("code") == 200) { "Prayer service returned an error" }
        val data: JSONArray = obj.getJSONArray("data")
        var count = 0
        val edit = prefs(ctx).edit()
        for (i in 0 until data.length()) {
            val row = data.getJSONObject(i)
            val dateText = row.getJSONObject("date").getJSONObject("gregorian").getString("date")
            val date = try { LocalDate.parse(dateText, dateFmt) } catch (_: Exception) { continue }
            if (date.monthValue != month || date.year != year) continue
            val t = row.getJSONObject("timings")
            val times = JSONObject()
            var valid = true
            for (p in prayers) {
                val time = Regex("^([01]\\d|2[0-3]):[0-5]\\d").find(t.optString(p, ""))?.value
                if (time == null) { valid = false; break }
                times.put(p, time)
            }
            if (valid) {
                val values = prayers.map { LocalTime.parse(times.getString(it)) }
                valid = values.zipWithNext().all { (a, b) -> a.isBefore(b) }
            }
            if (valid) { edit.putString("date_${configKey(ctx)}_$date", times.toString()); count++ }
        }
        require(count >= 25) { "Incomplete monthly timetable" }
        edit.apply()
        return count

    }

    // The AlAdhan public API is free and needs no key. Cache complete calendars
    // to avoid repeated downloads when Android launches or restarts the app.
    fun lastSync(ctx: Context): Long = prefs(ctx).getLong("last_sync_${configKey(ctx)}", 0L)

    fun refresh(ctx: Context, force: Boolean = false): String {
        val today = LocalDate.now(zone)
        val end = today.plusDays(13)
        val complete = (0L..13L).all { cached(ctx, today.plusDays(it)) != null }
        val age = System.currentTimeMillis() - lastSync(ctx)
        if (!force && complete && age in 0L..43_200_000L) return "Up to date · cached prayer calendar"
        val months = listOf(today.withDayOfMonth(1), end.withDayOfMonth(1)).distinct()
        val problems = mutableListOf<String>()
        for (month in months) try { fetchMonth(ctx, month) } catch (e: Exception) {
            problems.add("${month.month.name.lowercase().replaceFirstChar { it.uppercase() }}: ${e.message}")
        }
        if (problems.isEmpty()) prefs(ctx).edit()
            .putLong("last_sync_${configKey(ctx)}", System.currentTimeMillis()).apply()
        return if (problems.isEmpty()) "Calendar updated · free AlAdhan API"
               else "Offline/cache mode: ${problems.joinToString("; ")}"
    }

    fun refreshAsync(ctx: Context, force: Boolean = false, onDone: ((String) -> Unit)? = null) {
        val app = ctx.applicationContext
        refreshExecutor.execute {
            val status = refresh(app, force)
            Scheduler.scheduleAll(app)
            PrayerWidget.updateAll(app)
            onDone?.invoke(status)
        }
    }
}
