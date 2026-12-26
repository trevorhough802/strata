package app.strata.launcher.ui

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.provider.CalendarContract
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.strata.launcher.Actions
import app.strata.launcher.Act
import app.strata.launcher.Core
import app.strata.launcher.Device
import app.strata.launcher.Item
import app.strata.launcher.Kind
import app.strata.launcher.Notes
import app.strata.launcher.Prefs
import app.strata.launcher.Template
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One editable option of a built-in widget. Empty [choices] means free text; "color" and "photo" are special. */
data class Opt(val key: String, val title: String, val default: String, val choices: List<String> = emptyList(), val kind: String = "")

class Builtin(val id: String, val name: String, val desc: String, val w: Int, val h: Int, val opts: List<Opt> = emptyList(), val plain: Boolean = false, val body: @Composable (Item) -> Unit)

internal fun Item.opt(k: String) = opts[k] ?: Builtins.byId[builtin]?.opts?.firstOrNull { it.key == k }?.default.orEmpty()
private val yesNo = listOf("On", "Off")
private val bg = Opt("bg", "Background", "Panel", listOf("Panel", "None"))

object Builtins {
    val all: List<Builtin> by lazy {
        listOf(
            Builtin("clock", "Clock", "Eight faces, from dot matrix to words", 5, 2, listOf(Opt("face", "Face", "Strata", listOf("Strata", "Digital", "Dots", "Serif", "Analog", "Words", "Binary", "Stacked")), Opt("h24", "24 hour", "On", yesNo), Opt("date", "Date", "On", yesNo), Opt("align", "Alignment", "Center", listOf("Left", "Center", "Right")), Opt("color", "Colour", "0", kind = "color")), true) { Clock(it) },
            Builtin("template", "Template", "Write your own with live values and conditions", 4, 2, listOf(Opt("text", "Template", "# {time:HH:mm}\n{greeting}. ~{time:EEEE}~\n{bar:battery:14} {battery}%", kind = "template"), Opt("align", "Alignment", "Left", listOf("Left", "Center", "Right")), bg), false) { TemplateW(it) },
            Builtin("battery", "Battery", "Level, state and temperature", 2, 2, listOf(bg)) { Battery() },
            Builtin("month", "Month", "Calendar for this month", 3, 3, listOf(bg)) { Month() },
            Builtin("agenda", "Agenda", "What is next in your calendar", 4, 3, listOf(bg)) { Agenda() },
            Builtin("media", "Now playing", "Controls for whatever is playing", 4, 2, listOf(bg)) { MediaW() },
            Builtin("system", "System", "Memory and storage gauges", 2, 2, listOf(bg)) { System() },
            Builtin("screen", "Screen time", "Today's total and top apps", 4, 2, listOf(bg)) { ScreenTime() },
            Builtin("suggest", "Suggestions", "Apps you are likely to want now", 4, 1, listOf(bg, Opt("count", "Apps", "8", listOf("4", "5", "8", "10")))) { Suggest(it) },
            Builtin("note", "Note", "Jot something down in place", 3, 2, listOf(Opt("text", "Text", "", kind = "long"), bg)) { NoteW(it) },
            Builtin("countdown", "Countdown", "Days until a date", 2, 2, listOf(Opt("title", "Title", "New Year"), Opt("date", "Date (YYYY-MM-DD)", "", kind = "date"), bg)) { Countdown(it) },
            Builtin("year", "Year", "Every day of the year as a dot", 4, 2, listOf(bg)) { Year() },
            Builtin("toggles", "Actions", "Buttons for any launcher action", 4, 1, listOf(Opt("a", "Actions", "torch,ringer,mode,control", kind = "actions"), bg)) { Toggles(it) },
            Builtin("checklist", "Checklist", "Tick things off. Type “todo milk” in search to add", 4, 3, listOf(Opt("title", "Title", "To do"), Opt("items", "Items, one per line", "", kind = "long"), bg)) { ChecklistW(it) },
            Builtin("habit", "Habit", "One tap a day, and your streak", 3, 2, listOf(Opt("name", "Habit", "Read"), bg)) { HabitW(it) },
            Builtin("world", "World clock", "The time in cities you choose", 3, 3, listOf(Opt("cities", "Cities, separated by commas", "London, New York, Tokyo"), bg)) { WorldW(it) },
            Builtin("focus", "Focus", "Start a session, watch it count down", 2, 2, listOf(bg)) { FocusW() },
            Builtin("inbox", "Notifications", "Read, open and dismiss from home", 4, 3, listOf(bg)) { InboxW() },
            Builtin("people", "People", "Call your favourites with one tap", 4, 1, listOf(Opt("people", "People", "", kind = "people"), bg)) { PeopleW(it) },
            Builtin("links", "Links", "Websites and deep links as a list", 3, 2, listOf(Opt("links", "One per line, like News | example.com", "", kind = "long"), bg)) { LinksW(it) },
            Builtin("counter", "Counter", "Tap to count glasses, laps or anything", 2, 2, listOf(Opt("name", "Name", "Water"), Opt("goal", "Goal", "8"), Opt("reset", "Start again", "Every day", listOf("Every day", "Never")), bg)) { CounterW(it) },
            Builtin("stopwatch", "Stopwatch", "Tap to start and stop", 3, 1, listOf(bg)) { StopwatchW(it) },
            Builtin("moon", "Moon", "Tonight's phase", 2, 2, listOf(Opt("side", "Seen from", "North", listOf("North", "South")), bg)) { MoonW(it) },
            Builtin("progress", "Progress", "How much of the day, week, month and year is gone", 3, 2, listOf(bg)) { ProgressW() },
            Builtin("search", "Search bar", "Opens search", 5, 1, emptyList(), true) { Box(Modifier.fillMaxSize(), Alignment.Center) { SearchBar() } },
            Builtin("photo", "Photo", "A picture from your gallery", 2, 2, listOf(Opt("file", "Picture", "", kind = "photo")), true) { Photo(it) },
        )
    }
    val byId by lazy { all.associateBy { it.id } }
}

/** A widget of any kind, filling its cell area. */
@Composable
fun WidgetBody(i: Item, modifier: Modifier, onLong: () -> Unit) {
    when (i.kind) {
        Kind.WIDGET -> Hosted.Show(i, modifier, onLong)
        Kind.STACK -> {
            val s = rememberPagerState { i.stack.size }
            Box(modifier) {
                VerticalPager(s, Modifier.fillMaxSize().clip(RoundedCornerShape(corner))) { n -> i.stack.getOrNull(n)?.let { WidgetBody(it.copy(w = i.w, h = i.h), Modifier.fillMaxSize(), onLong) } }
                Column(Modifier.align(Alignment.CenterEnd).padding(end = 5.dp), Arrangement.spacedBy(4.dp)) { repeat(i.stack.size) { n -> Box(Modifier.size(5.dp).background(if (n == s.currentPage) LocalPal.current.accent else LocalPal.current.dim.copy(alpha = .5f), CircleShape)) } }
            }
        }
        else -> {
            val b = Builtins.byId[i.builtin] ?: return
            Box(modifier.itemTouch(b.name, { tapBuiltin(i) }, onLong).then(if (b.plain || i.opt("bg") == "None") Modifier else Modifier.panel())) { b.body(i) }
        }
    }
}

private fun tapBuiltin(i: Item) {
    val c = Ui.activity ?: return
    when (i.builtin) {
        "clock" -> Actions.run(Act("alarm"), c)
        "battery" -> Actions.run(Act("battery"), c)
        "month", "agenda" -> if (i.builtin == "agenda" && !Device.has(c, Manifest.permission.READ_CALENDAR)) c.requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 5)
        else Actions.open(c, Intent(Intent.ACTION_VIEW, ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"), java.lang.System.currentTimeMillis()).build()))
        "media" -> if (!Notes.granted(c)) Ui.ask(Ui.Grant.NOTES) else Notes.media?.let { m -> Core.apps.firstOrNull { it.pkg == m.pkg }?.let { Actions.launch(it, c) } }
        "system" -> Actions.open(c, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        "screen" -> if (!Device.usageGranted()) Ui.ask(Ui.Grant.USAGE)
        "note" -> Ui.open(Ui.Sheet.Prompt("Note", "Write anything", i.opts["text"].orEmpty(), true) { t -> Core.edit(i.id) { it.copy(opts = it.opts + ("text" to t)) } })
        "habit" -> toggleHabit(i)
        "counter" -> count(i, 1)
        "stopwatch" -> toggleWatch(i)
        "focus" -> Ui.open(Ui.Sheet.Focus)
        "inbox" -> if (!Notes.granted(c)) Ui.ask(Ui.Grant.NOTES)
        "template", "countdown", "photo", "year", "world", "checklist", "people", "links" -> Ui.open(Ui.Sheet.EditItem(i.id))
        "search" -> Ui.openSearch()
    }
}

private fun fmt(p: String, d: Date = Date(Core.minute)): String = SimpleDateFormat(p, Locale.getDefault()).format(d)

@Composable
private fun Clock(i: Item) = BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
    val p = LocalPal.current
    val now = Calendar.getInstance().apply { timeInMillis = maxOf(Core.minute, java.lang.System.currentTimeMillis()) }
    val c = i.opt("color").toLongOrNull(16)?.toInt()?.takeIf { it != 0 }?.let(::Color) ?: Ui.onWall
    val h24 = i.opt("h24") == "On"
    val time = fmt(if (h24) "HH:mm" else "h:mm", now.time); val date = fmt("EEEE, d MMMM", now.time)
    val al = when (i.opt("align")) { "Left" -> Alignment.Start; "Right" -> Alignment.End; else -> Alignment.CenterHorizontally }
    val showDate = i.opt("date") == "On"
    val hpx = maxHeight.value; val wpx = maxWidth.value
    val k = 1 / Prefs.fontScale.f
    fun big(w: Float, h: Float) = (minOf(wpx * w, hpx * h) * k).toInt().coerceAtLeast(12)
    Column(Modifier.fillMaxSize(), Arrangement.Center, al) {
        when (i.opt("face")) {
            "Analog" -> Box(Modifier.fillMaxSize(), Alignment.Center) { Analog(now, c, p.accent) }
            "Words" -> Txt(words(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)), size = big(.12f, .26f), color = c, weight = 500, shadow = true, height = 1.1f, align = if (al == Alignment.Start) TextAlign.Start else if (al == Alignment.End) TextAlign.End else TextAlign.Center)
            "Binary" -> Canvas(Modifier.fillMaxWidth().fillMaxHeight(.8f)) {
                val digits = "%02d%02d".format(Locale.US, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)).map { it.digitToInt() }
                val s = minOf(size.height / 4, size.width / 6); val x0 = (size.width - s * 4.6f) / 2
                digits.forEachIndexed { x, v -> for (b in 0..3) { val on = v shr (3 - b) and 1 == 1; drawCircle(if (on) p.accent else c.copy(alpha = .22f), s * .32f, Offset(x0 + s * (x + .5f + if (x > 1) .6f else 0f), s * (b + .5f))) } }
            }
            "Stacked" -> { Txt(fmt(if (h24) "HH" else "hh", now.time), size = big(.6f, .42f), color = c, weight = 700, height = .95f, shadow = true); Txt(fmt("mm", now.time), size = big(.6f, .42f), color = p.accent, weight = 700, height = .95f, shadow = true) }
            "Strata" -> StrataClock(now, c, p.accent, time, date, showDate && wpx > 240, big(if (wpx > 240) (if ("Mono" in Prefs.font()) .225f else .27f) else .34f, .56f))
            else -> {
                val f = i.opt("face")
                Txt(time, size = big(if (f == "Dots") .3f else .3f, .58f), color = c, weight = if (f == "Dots") 800 else if (f == "Serif") 400 else 500, shadow = true, height = 1.05f, family = when (f) { "Dots" -> Fonts.get("Doto"); "Serif" -> Fonts.get("Fraunces"); else -> null })
                if (showDate) Txt(date, size = big(.055f, .14f).coerceIn(12, 20), color = c.copy(alpha = .85f), shadow = true)
            }
        }
    }
}

/** The house face: large figures over a ruler of the day, with sediment building up behind the current hour. */
@Composable
private fun StrataClock(now: Calendar, c: Color, accent: Color, time: String, date: String, showDate: Boolean, size: Int) = Column(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
        Txt(time, size = size, color = c, weight = 600, height = 1f, shadow = true)
        if (showDate) Column(Modifier.padding(bottom = (size * .12f).dp), horizontalAlignment = Alignment.End) { Txt(fmt("EEEE", now.time), size = 15, color = c, weight = 600, shadow = true, lines = 1); Txt(fmt("d MMMM", now.time), size = 13, color = c.copy(alpha = .8f), shadow = true, lines = 1) }
    }
    Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(18.dp)) {
        val f = (now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)) / 1440f
        for (n in 0..96) {
            val x = n / 96f; val major = n % 24 == 0; val mid = n % 4 == 0
            val h = (if (major) 14 else if (mid) 9 else 5).dp.toPx()
            drawLine(if (x <= f) accent else c.copy(alpha = .4f), Offset(x * this.size.width, 0f), Offset(x * this.size.width, h), 1.4.dp.toPx())
        }
        drawLine(accent, Offset(f * this.size.width, -4.dp.toPx()), Offset(f * this.size.width, this.size.height), 3.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun Analog(now: Calendar, c: Color, accent: Color) = Canvas(Modifier.fillMaxSize().padding(4.dp)) {
    val r = size.minDimension / 2; val o = center
    for (n in 0 until 60) rotate(n * 6f, o) { val m = n % 5 == 0; drawLine(c.copy(alpha = if (m) .95f else .4f), Offset(o.x, o.y - r), Offset(o.x, o.y - r * (if (m) .88f else .94f)), (if (m) 2.4f else 1.2f).dp.toPx(), StrokeCap.Round) }
    val m = now.get(Calendar.MINUTE); val h = now.get(Calendar.HOUR) + m / 60f
    fun hand(deg: Float, len: Float, w: Dp, col: Color) { val a = (deg - 90) * PI / 180; drawLine(col, o, o + Offset((cos(a) * r * len).toFloat(), (sin(a) * r * len).toFloat()), w.toPx(), StrokeCap.Round) }
    hand(h * 30, .5f, 5.dp, c); hand(m * 6f, .78f, 3.5.dp, accent); drawCircle(c, 5.dp.toPx(), o)
}

fun words(h: Int, m: Int): String {
    val n = listOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven")
    val r = (m + 2) / 5 * 5
    val hour = n[(h + if (r > 30) 1 else 0) % 12]
    val part = when (if (r > 30) 60 - r else r) { 5 -> "five"; 10 -> "ten"; 15 -> "quarter"; 20 -> "twenty"; 25 -> "twenty-five"; 30 -> "half"; else -> "" }
    return when { r == 0 || r == 60 -> "It is $hour o’clock"; r <= 30 -> "It is $part past $hour"; else -> "It is $part to $hour" }
}

@Composable
private fun Ring(f: Float, big: String, small: String) = BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp), Alignment.Center) {
    val p = LocalPal.current; val s = minOf(maxWidth, maxHeight)
    Canvas(Modifier.size(s)) {
        // A gauge of ticks rather than a solid arc, matching the rulers elsewhere.
        for (n in 0 until 48) rotate(n * 7.5f, center) { drawLine(if (n / 48f < f) p.accent else p.dim.copy(alpha = .3f), Offset(center.x, 2.dp.toPx()), Offset(center.x, size.height * .1f), 2.6.dp.toPx(), StrokeCap.Round) }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) { Txt(big, size = (s.value * .22f).toInt().coerceAtLeast(9), data = true, weight = 600, height = 1.1f); if (s > 84.dp) Txt(small, size = 11, color = p.dim, lines = 1) }
}

@Composable
private fun Battery() { val b = Core.battery; Ring(b.level / 100f, "${b.level}", if (b.charging) "Charging" else "%.0f °C".format(b.temp)) }

@Composable
private fun Month() = BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
    val p = LocalPal.current
    val now = remember(Core.minute / 60000) { Calendar.getInstance() }
    val today = now.get(Calendar.DAY_OF_MONTH); val first = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
    val lead = (first.get(Calendar.DAY_OF_WEEK) - now.firstDayOfWeek + 7) % 7; val days = now.getActualMaximum(Calendar.DAY_OF_MONTH)
    val rows = (lead + days + 6) / 7 + 1
    val title = maxHeight / (rows + 1) > 15.dp
    val fs = (minOf(maxHeight.value / (rows + if (title) 1 else 0), maxWidth.value / 7) * .52f / Prefs.fontScale.f).toInt().coerceIn(6, 15)
    val names = DateFormatSymbols.getInstance().shortWeekdays
    Column(Modifier.fillMaxSize()) {
        if (title) Txt(fmt("MMMM"), Modifier.padding(start = 4.dp), fs + 2, p.accent, 600, lines = 1)
        for (r in 0 until rows) Row(Modifier.weight(1f)) {
            for (c in 0..6) {
                val n = (r - 1) * 7 + c - lead + 1
                Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                    if (r == 0) Txt(names[(now.firstDayOfWeek - 1 + c) % 7 + 1].take(1), size = fs, color = p.dim, height = 1f)
                    else if (n in 1..days) Box(if (n == today) Modifier.size((fs * 1.9f).dp).background(p.accent, CircleShape) else Modifier, Alignment.Center) { Txt("$n", size = fs, color = if (n == today) p.onAccent else p.text, weight = if (n == today) 700 else null, height = 1f) }
                }
            }
        }
    }
}

@Composable
internal fun Empty(s: String) = Box(Modifier.fillMaxSize().padding(14.dp), Alignment.Center) { Txt(s, size = 13, color = LocalPal.current.dim, align = TextAlign.Center) }

@Composable
private fun Agenda() {
    val c = LocalContext.current; val p = LocalPal.current
    var ev by remember { mutableStateOf<List<Device.Event>>(emptyList()) }
    val ok = Ui.homeResumed.let { Device.has(c, Manifest.permission.READ_CALENDAR) }
    LaunchedEffect(Core.minute / 300000, ok) { ev = withContext(Dispatchers.IO) { Device.events() } }
    if (!ok) return Empty("Tap to show your calendar")
    if (ev.isEmpty()) return Empty("Nothing in the next seven days")
    Column(Modifier.fillMaxSize().padding(14.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(9.dp)) {
        ev.forEach { e -> Row(Modifier.height(36.dp).tap(e.title) { Actions.open(c, Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))) }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(Color(e.color or 0xFF000000.toInt()), CircleShape))
            Column { Txt(e.title, size = 14, weight = 600, lines = 1); Txt(fmt("EEE ", Date(e.start)) + if (e.allDay) "All day" else fmt("HH:mm", Date(e.start)), size = 12, color = p.dim, lines = 1) }
        } }
    }
}

@Composable
private fun MediaW() {
    val m = Notes.media; val c = LocalContext.current; val p = LocalPal.current
    if (m == null) return Empty(if (Ui.homeResumed.let { Notes.granted(c) }) "Nothing playing" else "Tap to show what is playing")
    Box(Modifier.fillMaxSize()) {
        val art = remember(m.art) { m.art?.asImageBitmap() }
        if (art != null) { Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .45f); Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = .4f))) }
        Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
            Column { Txt(m.title, size = 17, weight = 600, lines = 1); Txt(m.artist, size = 13, color = p.dim, lines = 1) }
            val t = m.controller?.transportControls
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { IconBtn(Icons.Rounded.SkipPrevious, "Previous") { t?.skipToPrevious() }; IconBtn(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", on = true) { if (m.playing) t?.pause() else t?.play() }; IconBtn(Icons.Rounded.SkipNext, "Next") { t?.skipToNext() } }
        }
    }
}

@Composable
private fun Gauge(name: String, m: Device.Mem) {
    val p = LocalPal.current
    Column {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt(name, size = 12, color = p.dim, lines = 1); Txt("${m.pct}%", size = 12, data = true) }
        Canvas(Modifier.fillMaxWidth().height(12.dp)) { for (n in 0 until 24) drawLine(if (n / 24f < m.pct / 100f) p.accent else p.dim.copy(alpha = .3f), Offset((n + .5f) * size.width / 24, 2.dp.toPx()), Offset((n + .5f) * size.width / 24, size.height), 2.dp.toPx()) }
        Txt("%.1f of %.0f GB".format(m.used / 1e9, m.total / 1e9), size = 11, color = p.dim, lines = 1)
    }
}
@Composable
private fun System() { val s = remember(Core.minute) { Device.ram() to Device.storage() }; Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceEvenly) { Gauge("Memory", s.first); Gauge("Storage", s.second) } }

@Composable
private fun ScreenTime() {
    val ok = Ui.homeResumed.let { Device.usageGranted() }
    if (!ok) return Empty("Tap to show today's screen time")
    var l by remember { mutableStateOf<List<Pair<app.strata.launcher.AppInfo, Int>>>(emptyList()) }
    LaunchedEffect(Core.minute / 300000, Core.apps.size) { l = withContext(Dispatchers.IO) { Device.screenTime() } }
    val p = LocalPal.current; val total = l.sumOf { it.second }
    Row(Modifier.fillMaxSize().padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Column { Txt("${total / 60}h ${total % 60}m", size = 24, weight = 600, lines = 1); Txt("Today", size = 12, color = p.dim) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { l.take(3).forEach { (a, m) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { AppIcon(a, 20.dp); Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth(m / l[0].second.toFloat()).height(6.dp).background(p.accent, CircleShape)) }; Txt("${m}m", size = 11, data = true, color = p.dim) } } }
    }
}

@Composable
private fun Suggest(i: Item) = BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
    val n = i.opt("count").toIntOrNull() ?: 8
    val l = Core.suggestions(n).ifEmpty { Core.visibleApps().take(n) }
    val per = if (n >= 8) n / 2 else n
    val rows = l.chunked(per).take(if (maxHeight < 100.dp) 1 else 2)
    val s = minOf(maxWidth / per * .82f, maxHeight / rows.size.coerceAtLeast(1) * .86f, 60.dp)
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) { rows.forEach { r -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { r.forEach { a -> AppTouch(a) { if (textOnly) Txt(a.label, size = 13, lines = 1) else AppIcon(a, s) } }; repeat(per - r.size) { Box(Modifier.size(s)) } } } }
}

@Composable
private fun NoteW(i: Item) { val t = i.opts["text"].orEmpty(); if (t.isBlank()) Empty("Tap to write a note") else Txt(t, Modifier.fillMaxSize().padding(14.dp), 15) }

@Composable
private fun Countdown(i: Item) {
    val p = LocalPal.current
    val target = runCatching { java.time.LocalDate.parse(i.opt("date")) }.getOrNull() ?: java.time.LocalDate.of(java.time.LocalDate.now().year + 1, 1, 1)
    val d = Core.minute.let { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), target) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
        val fit = minOf(maxWidth.value / 2.6f, maxHeight.value * .5f)
        Column(Modifier.fillMaxSize(), Arrangement.Center) { Txt("${kotlin.math.abs(d)}", size = fit.toInt().coerceAtLeast(12), weight = 600, color = p.accent, height = 1f); Txt(if (d >= 0) "days to ${i.opt("title")}" else "days since ${i.opt("title")}", size = 12, color = p.dim, lines = 2) }
    }
}

@Composable
private fun Year() {
    val p = LocalPal.current; val c = Core.minute.let { Calendar.getInstance() }; val d = c.get(Calendar.DAY_OF_YEAR); val n = c.getActualMaximum(Calendar.DAY_OF_YEAR)
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt("${c.get(Calendar.YEAR)}", size = 12, weight = 600); Txt("${n - d} left", size = 12, color = p.dim, lines = 1) }
        Canvas(Modifier.fillMaxSize().padding(top = 6.dp)) {
            var cols = 10; while (cols < n && (n + cols - 1) / cols * (size.width / cols) > size.height) cols++
            val s = size.width / cols
            for (k in 0 until n) drawCircle(if (k + 1 == d) p.text else if (k < d) p.accent else p.dim.copy(alpha = .28f), s * if (k + 1 == d) .45f else .32f, Offset((k % cols + .5f) * s, (k / cols + .5f) * s))
        }
    }
}

@Composable
private fun Toggles(i: Item) {
    val c = LocalContext.current; val p = LocalPal.current
    Row(Modifier.fillMaxSize().padding(8.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        i.opt("a").split(",").filter { it in Actions.byId }.take(7).forEach { id -> val on = id == "torch" && Ui.torch; Box(Modifier.size(46.dp).clip(CircleShape).background(if (on) p.accent else p.raised).tap(Actions.byId[id]!!.title) { Actions.run(Act(id), c) }, Alignment.Center) { Ico(actionIcon(Act(id)), null, tint = if (on) p.onAccent else p.text) } }
    }
}

@Composable
private fun Photo(i: Item) {
    val f = i.opt("file"); val c = LocalContext.current
    var b by remember(f) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(f) { if (f.isNotEmpty()) b = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(c.filesDir, f).path)?.asImageBitmap() } }
    b?.let { Image(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(corner)), contentScale = ContentScale.Crop) } ?: Box(Modifier.fillMaxSize().panel()) { Empty("Tap to choose a picture") }
}

@Composable
private fun TemplateW(i: Item) {
    val p = LocalPal.current
    var tick by remember { mutableLongStateOf(0L) }
    val src = i.opt("text")
    if ("ss" in src) LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val text = remember(src, tick, Core.minute, Core.battery, Notes.media, Notes.active) { Template.render(src, Date(), Device::variable) }
    val al = when (i.opt("align")) { "Center" -> Alignment.CenterHorizontally; "Right" -> Alignment.End; else -> Alignment.Start }
    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.Center, al) {
        // "#" and "##" set the size of a line, ~text~ uses the accent colour.
        text.lines().forEach { l ->
            val (s, w, t) = when { l.startsWith("## ") -> Triple(24, 600, l.drop(3)); l.startsWith("# ") -> Triple(44, 600, l.drop(2)); else -> Triple(15, 450, l) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                t.split("~").forEachIndexed { n, part ->
                    // Gauges arrive as block characters and are drawn as ruler ticks.
                    Regex("[█░]+|[^█░]+").findAll(part).forEach { m ->
                        if (m.value[0] == '█' || m.value[0] == '░') Canvas(Modifier.size((m.value.length * s * .42f).dp, (s * .8f).dp)) { m.value.forEachIndexed { k, ch -> val x = (k + .5f) * size.width / m.value.length; drawLine(if (ch == '█') p.accent else p.dim.copy(alpha = .35f), Offset(x, size.height * .08f), Offset(x, size.height * .92f), 2.4.dp.toPx(), StrokeCap.Round) } }
                        else Txt(m.value, size = s, weight = w, color = if (n % 2 == 1) p.accent else p.text, lines = 1, height = 1.2f)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Today

/** A free-scrolling column of widgets beside the home pages. */
@Composable
fun TodayPage() {
    val items = Core.layout.today
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        val u = maxWidth / 4
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 24.dp), Arrangement.spacedBy(8.dp)) {
            Txt(Template.render("{greeting}", Date(Core.minute), Device::variable), Modifier.padding(4.dp, 4.dp), 28, Ui.onWall, 600, shadow = true)
            // Fill rows left to right, wrapping when the next widget does not fit.
            val rows = remember(items) { buildList<MutableList<Item>> { items.forEach { i -> val l = lastOrNull(); if (l != null && l.sumOf { it.w } + i.w <= 4) l += i else add(mutableListOf(i)) } } }
            rows.forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { i -> androidx.compose.runtime.key(i.id) {
                WidgetBody(i, Modifier.width(u * i.w - 6.dp).height(u * i.h * .92f)) { Ui.open(Ui.Sheet.EditItem(i.id)) }
            } } } }
            Btn("Add a widget", Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), Icons.Rounded.Add) { WidgetTarget.today = true; Ui.open(Ui.Sheet.Widgets) }
        }
    }
}
object WidgetTarget { var today = false }

// ---------------------------------------------------------------- control panel

@Composable
fun ControlPanel() {
    val c = LocalContext.current; val p = LocalPal.current
    val am = remember { c.getSystemService(AudioManager::class.java) }
    Column(Modifier.padding(horizontal = 20.dp)) {
        listOf(listOf("internet", "bluetooth", "torch", "ringer"), listOf("mode", "lock", "shot", "power"), listOf("timer", "camera", "scene_next", "android")).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceBetween) {
                r.forEach { id ->
                    val on = id == "torch" && Ui.torch
                    Column(Modifier.width(76.dp).tap(Actions.byId[id]!!.title) { if (id !in listOf("torch", "ringer", "mode", "scene_next")) Ui.closeSheet(); Actions.run(Act(id, if (id == "timer") "5" else ""), c) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.size(56.dp).background(if (on) p.accent else p.raised, RoundedCornerShape(corner.coerceAtMost(28.dp))), Alignment.Center) { Ico(panelIcon(id), null, tint = if (on) p.onAccent else p.text) }
                        Txt(Actions.byId[id]!!.title.removeSuffix(" panel").removeSuffix(" settings"), size = 11, color = p.dim, lines = 2, align = TextAlign.Center)
                    }
                }
            }
        }
        val max = remember { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
        var vol by remember { mutableIntStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC)) }
        Txt("Media volume", Modifier.padding(top = 12.dp), 13, p.dim)
        Ruler(vol, 0..max, "Media volume") { vol = it; am.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }
        var br by remember { mutableIntStateOf(runCatching { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255 }.getOrDefault(50)) }
        Txt("Brightness", Modifier.padding(top = 8.dp), 13, p.dim)
        Ruler(br, 1..100, "Brightness") {
            if (!Settings.System.canWrite(c)) Ui.ask(Ui.Grant.WRITE)
            else { br = it; Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0); Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, it * 255 / 100) }
        }
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(120.dp).panel(color = p.raised)) { MediaW() }
    }
}
