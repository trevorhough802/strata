package app.strata.launcher

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Readings from the phone for widgets and templates. */
object Device {
    private val c get() = Core.app
    data class Mem(val used: Long, val total: Long) { val pct get() = if (total == 0L) 0 else (used * 100 / total).toInt() }

    fun ram(): Mem = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.let { Mem(it.totalMem - it.availMem, it.totalMem) }
    fun storage(): Mem = StatFs(Environment.getDataDirectory().path).let { Mem(it.totalBytes - it.availableBytes, it.totalBytes) }
    fun alarm(): String = c.getSystemService(AlarmManager::class.java).nextAlarmClock?.let { SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(Date(it.triggerTime)) } ?: ""

    fun variable(n: String): String? {
        val cal = Calendar.getInstance()
        return when (n) {
            "battery" -> "${Core.battery.level}"; "charging" -> if (Core.battery.charging) "1" else "0"; "temp" -> "%.0f".format(Core.battery.temp)
            "ram" -> "${ram().pct}"; "storage" -> "${storage().pct}"; "alarm" -> alarm()
            "media" -> Notes.media?.title.orEmpty(); "artist" -> Notes.media?.artist.orEmpty()
            "notifications" -> "${Notes.active.values.sumOf { it.size }}"; "apps" -> "${Core.apps.size}"
            "greeting" -> when (cal.get(Calendar.HOUR_OF_DAY)) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; in 18..22 -> "Good evening"; else -> "Good night" }
            "focus" -> "${Core.focusLeft}"
            "day" -> "${cal.get(Calendar.DAY_OF_YEAR)}"; "week" -> "${cal.get(Calendar.WEEK_OF_YEAR)}"; "hour" -> "${cal.get(Calendar.HOUR_OF_DAY)}"
            else -> null
        }
    }

    data class Event(val title: String, val start: Long, val allDay: Boolean, val color: Int, val id: Long)
    fun events(days: Int = 7): List<Event> = runCatching {
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath("$now").appendPath("${now + days * 86400000L}").build()
        c.contentResolver.query(uri, arrayOf("title", "begin", "allDay", "displayColor", "event_id"), "visible=1", null, "begin ASC")!!.use { q ->
            buildList { while (q.moveToNext() && size < 12) add(Event(q.getString(0).orEmpty().ifEmpty { "Untitled" }, q.getLong(1), q.getInt(2) == 1, q.getInt(3), q.getLong(4))) }
        }
    }.getOrDefault(emptyList())

    fun usageGranted() = c.getSystemService(android.app.AppOpsManager::class.java).let { @Suppress("DEPRECATION") it.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.packageName) == android.app.AppOpsManager.MODE_ALLOWED }

    /** Minutes in the foreground since midnight, largest first. */
    fun screenTime(): List<Pair<AppInfo, Int>> {
        val from = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis
        val m = c.getSystemService(UsageStatsManager::class.java).queryAndAggregateUsageStats(from, System.currentTimeMillis())
        return Core.apps.filter { !it.work }.distinctBy { it.pkg }.mapNotNull { a -> m[a.pkg]?.totalTimeInForeground?.let { (it / 60000).toInt() }?.takeIf { it > 0 }?.let { a to it } }.sortedByDescending { it.second }
    }

    fun minutesToday(a: AppInfo): Int = if (!usageGranted()) 0 else screenTime().firstOrNull { it.first.pkg == a.pkg }?.second ?: 0

    data class Person(val name: String, val lookup: android.net.Uri, val phone: String?)
    fun contacts(q: String): List<Person> = runCatching {
        val uri = android.net.Uri.withAppendedPath(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, android.net.Uri.encode(q))
        c.contentResolver.query(uri, arrayOf("display_name", "contact_id", "lookup", "data1"), null, null, null)!!.use { r ->
            buildList { while (r.moveToNext() && size < 12) add(Person(r.getString(0).orEmpty(), android.provider.ContactsContract.Contacts.getLookupUri(r.getLong(1), r.getString(2)), r.getString(3))) }
        }.distinctBy { it.name }.take(4)
    }.getOrDefault(emptyList())

    fun has(ctx: Context, perm: String) = ctx.checkSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
