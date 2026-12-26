package app.strata.launcher

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.provider.AlarmClock
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Things you can type into search that do something straight away. Pure Kotlin. */
object Quick {
    sealed interface Cmd
    data class Timer(val seconds: Int) : Cmd
    data class Alarm(val hour: Int, val minute: Int) : Cmd
    data class Focus(val minutes: Int) : Cmd
    data class Todo(val text: String) : Cmd
    data class Jot(val text: String) : Cmd
    data class Answer(val text: String) : Cmd
    /** Something to do to an app or a person named [name]. */
    data class On(val verb: String, val name: String) : Cmd
    private val verbs = mapOf("uninstall" to "uninstall", "remove" to "uninstall", "delete" to "uninstall", "info" to "info", "app info" to "info", "hide" to "hide", "lock" to "lock", "edit" to "edit", "customize" to "edit", "customise" to "edit", "call" to "call")

    private val part = Regex("(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)?(?![a-z])\\s*")
    /** "10", "90s", "1h 30m" to seconds. A bare number is minutes. */
    fun duration(s: String): Int? {
        var at = 0; var total = 0.0; val t = s.trim().lowercase()
        if (t.isEmpty()) return null
        while (at < t.length) {
            val m = part.matchAt(t, at) ?: return null
            total += m.groupValues[1].toDouble() * when (m.groupValues[2].take(1)) { "h" -> 3600; "s" -> 1; else -> 60 }
            at = m.range.last + 1
        }
        return total.toInt().takeIf { it in 1..86400 }
    }

    private val clock = Regex("^(?:at |for )?(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?$")
    fun time(s: String): Pair<Int, Int>? {
        val m = clock.find(s.trim().lowercase()) ?: return null
        val h = m.groupValues[1].toInt(); val min = m.groupValues[2].ifEmpty { "0" }.toInt(); val half = m.groupValues[3]
        if (min > 59 || if (half.isEmpty()) h > 23 else h !in 1..12) return null
        return (if (half == "pm") h % 12 + 12 else if (half == "am") h % 12 else h) to min
    }

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    /** "2027-06-01", "25 dec", "dec 25 2027", "tomorrow". Without a year, the next one to come. */
    fun date(s: String, today: LocalDate): LocalDate? = runCatching {
        val t = s.trim().lowercase()
        when (t) { "today" -> return today; "tomorrow" -> return today.plusDays(1); "christmas" -> return date("25 dec", today); "new year" -> return date("1 jan", today) }
        if (Regex("\\d{4}-\\d{2}-\\d{2}").matches(t)) return LocalDate.parse(t)
        val w = t.replace(",", " ").split(Regex("\\s+"))
        val mo = w.firstNotNullOf { x -> months.indexOfFirst { x.startsWith(it) }.takeIf { i -> i >= 0 } } + 1
        val nums = w.mapNotNull { x -> x.removeSuffix("st").removeSuffix("nd").removeSuffix("rd").removeSuffix("th").toIntOrNull() }
        val day = nums.first { it in 1..31 }; val year = nums.firstOrNull { it > 1000 }
        if (year != null) LocalDate.of(year, mo, day) else LocalDate.of(today.year, mo, day).let { if (it.isBefore(today)) it.plusYears(1) else it }
    }.getOrNull()

    fun parse(q: String, today: LocalDate = LocalDate.now(), roll: (Int) -> Int = { (1..it).random() }): Cmd? {
        val t = q.trim(); val low = t.lowercase()
        fun after(vararg p: String) = p.firstOrNull { low.startsWith("$it ") }?.let { t.drop(it.length).trim() }?.takeIf { it.isNotEmpty() }
        after("timer", "timer for")?.let { a -> duration(a.removePrefix("for "))?.let { return Timer(it) } }
        after("alarm")?.let { a -> time(a)?.let { return Alarm(it.first, it.second) } }
        after("focus")?.let { a -> duration(a.removePrefix("for "))?.let { return Focus((it / 60).coerceAtLeast(1)) } }
        after("todo", "task")?.let { return Todo(it) }
        after("note", "jot")?.let { return Jot(it) }
        after("days until", "days till", "days to", "days since")?.let { a -> date(a, today)?.let { d ->
            // "since" looks back, so take the last one rather than the next.
            val since = low.startsWith("days since"); val dated = Regex("\\d{4}").containsMatchIn(a)
            val x = if (since && !dated && d.isAfter(today)) d.minusYears(1) else d
            val n = ChronoUnit.DAYS.between(today, x).let { if (since) -it else it }
            return Answer(if (n == 1L) "1 day" else "$n days")
        } }
        verbs.forEach { (w, v) -> after(w)?.let { return On(v, it) } }
        if (low == "flip" || low == "flip a coin") return Answer(if (roll(2) == 1) "Heads" else "Tails")
        Regex("^roll(?: a)?(?: (\\d{1,2})?d(\\d{1,4}))?$").find(low)?.let { m ->
            val n = (m.groupValues[1].toIntOrNull() ?: 1).coerceIn(1, 20); val sides = (m.groupValues[2].toIntOrNull() ?: 6).coerceAtLeast(2)
            val r = List(n) { roll(sides) }
            return Answer(if (n == 1) "${r[0]}" else "${r.sum()}  (${r.joinToString(" + ")})")
        }
        return null
    }
}

/** Matches a drawn line against saved ones by comparing direction and proportion, not size or position. */
object Strokes {
    private const val N = 40
    const val MATCH = .86f

    /** Flat x,y list, evenly spaced, centred and scaled to length one. Null when too short to mean anything. */
    fun normalise(p: List<Pair<Float, Float>>, min: Float = 0f): List<Float>? {
        if (p.size < 2) return null
        val total = (1 until p.size).sumOf { hypot(p[it].first - p[it - 1].first, p[it].second - p[it - 1].second).toDouble() }.toFloat()
        if (total <= min || total == 0f) return null
        val out = ArrayList<Pair<Float, Float>>(N); out += p[0]
        val step = total / (N - 1); var carried = 0f
        for (i in 1 until p.size) {
            var a = p[i - 1]; val b = p[i]; var d = hypot(b.first - a.first, b.second - a.second)
            while (d > 0 && carried + d >= step && out.size < N) {
                val t = (step - carried) / d
                a = (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)
                out += a; carried = 0f; d = hypot(b.first - a.first, b.second - a.second)
            }
            carried += d
        }
        while (out.size < N) out += p.last()
        val cx = out.map { it.first }.average().toFloat(); val cy = out.map { it.second }.average().toFloat()
        val flat = out.flatMap { listOf(it.first - cx, it.second - cy) }
        val len = sqrt(flat.sumOf { (it * it).toDouble() }).toFloat()
        return if (len == 0f) null else flat.map { it / len }
    }
    /** 1 is identical, 0 unrelated, negative opposite. */
    fun similarity(a: List<Float>, b: List<Float>): Float = if (a.size != b.size) 0f else a.indices.sumOf { (a[it] * b[it]).toDouble() }.toFloat()
    fun best(s: List<Float>, all: List<Drawn>): Drawn? = all.maxByOrNull { similarity(s, it.shape) }?.takeIf { similarity(s, it.shape) >= MATCH }
}

/** Clock and calendar icons that show the actual time and date, in whatever icon style is on. */
object LiveIcons {
    private var clocks = emptySet<String>(); private var calendars = emptySet<String>()
    fun find() {
        val pm = Core.app.packageManager
        fun who(i: Intent) = runCatching { pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.toSet() }.getOrDefault(emptySet())
        clocks = who(Intent(AlarmClock.ACTION_SHOW_ALARMS)); calendars = who(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)) - clocks
    }
    fun isClock(pkg: String) = pkg in clocks
    fun of(pkg: String): Drawable? = when { !Prefs.liveIcons() -> null; pkg in clocks -> clock(Calendar.getInstance()); pkg in calendars -> calendar(Calendar.getInstance()); else -> null }

    fun clock(t: Calendar): Drawable = AdaptiveIconDrawable(ColorDrawable(0xFF20262D.toInt()), Art { c, b ->
        val r = b.width() / 2; val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 12) { val a = Math.PI * i / 6; p.strokeWidth = r * if (i % 3 == 0) .075f else .04f; val k = if (i % 3 == 0) .66f else .72f
            c.drawLine(b.centerX() + (sin(a) * r * k).toFloat(), b.centerY() - (cos(a) * r * k).toFloat(), b.centerX() + (sin(a) * r * .8f).toFloat(), b.centerY() - (cos(a) * r * .8f).toFloat(), p) }
        fun hand(turn: Double, len: Float, w: Float, col: Int) { val a = turn * 2 * Math.PI; p.strokeWidth = r * w; p.color = col; c.drawLine(b.centerX(), b.centerY(), b.centerX() + (sin(a) * r * len).toFloat(), b.centerY() - (cos(a) * r * len).toFloat(), p) }
        val m = t.get(Calendar.MINUTE)
        hand((t.get(Calendar.HOUR) + m / 60.0) / 12, .38f, .12f, Color.WHITE); hand(m / 60.0, .56f, .075f, 0xFFE4D65B.toInt())
        p.color = Color.WHITE; c.drawCircle(b.centerX(), b.centerY(), r * .075f, p)
    })
    fun calendar(t: Calendar): Drawable = AdaptiveIconDrawable(ColorDrawable(0xFFF6F4EE.toInt()), Art { c, b ->
        val s = b.width(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
        p.color = 0xFFD8442F.toInt(); p.textSize = s * .2f
        c.drawText(t.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault()).orEmpty().take(4), b.centerX(), b.top + s * .31f, p)
        p.color = 0xFF20262D.toInt(); p.textSize = s * .52f; c.drawText("${t.get(Calendar.DAY_OF_MONTH)}", b.centerX(), b.top + s * .78f, p)
    })

    /** Draws into the visible middle of an adaptive layer. */
    private class Art(val draw: (Canvas, RectF) -> Unit) : Drawable() {
        override fun draw(c: Canvas) { val b = RectF(bounds); b.inset(b.width() / 6, b.height() / 6); draw(c, b) }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Required by Drawable") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}

/** A copy of the whole setup for each day it changed, kept on the phone. */
object Backups {
    private const val KEEP = 14
    data class Copy(val file: File, val name: String, val time: Long)
    private val dir get() = File(Core.app.filesDir, "backups").apply { mkdirs() }
    fun list(): List<Copy> = dir.listFiles().orEmpty().filter { it.extension == "json" }.map { Copy(it, it.nameWithoutExtension, it.lastModified()) }.sortedByDescending { it.time }

    /** Called before the first save of a day, so the copy is how things were when the day began. */
    fun daily(current: File) {
        if (!current.exists() || current.length() == 0L) return
        val f = File(dir, "${LocalDate.now()}.json")
        if (!f.exists()) keep(f) { current.readText() }
    }
    fun now(label: String) = keep(File(dir, "$label ${java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(System.currentTimeMillis())}.json")) { Core.exportJson() }
    private fun keep(f: File, text: () -> String) {
        runCatching { val t = File(dir, "tmp"); t.writeText(text()); t.renameTo(f); list().drop(KEEP).forEach { it.file.delete() } }
    }
    fun read(c: Copy): SaveFile? = runCatching { Core.json.decodeFromString(SaveFile.serializer(), c.file.readText()) }.getOrNull()
    /** Keeps the present state too, so going back is itself reversible. */
    fun restore(c: Copy): Boolean { val text = runCatching { c.file.readText() }.getOrNull() ?: return false; now("Before going back"); return Core.importJson(text) }
}
