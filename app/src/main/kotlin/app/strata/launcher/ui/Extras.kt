package app.strata.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.strata.launcher.Act
import app.strata.launcher.Actions
import app.strata.launcher.AppInfo
import app.strata.launcher.Backups
import app.strata.launcher.Core
import app.strata.launcher.Device
import app.strata.launcher.Drawn
import app.strata.launcher.Item
import app.strata.launcher.Macro
import app.strata.launcher.Note
import app.strata.launcher.Notes
import app.strata.launcher.Quick
import app.strata.launcher.SaveFile
import app.strata.launcher.Strokes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- typed commands

/** What search shows for a typed command: a title, a hint, and what choosing it does. */
fun quick(cmd: Quick.Cmd, c: Context): Triple<String, String, () -> Unit> = when (cmd) {
    is Quick.Timer -> Triple("Start a timer for ${span(cmd.seconds)}", "Clock", { Actions.open(c, Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true)); Unit })
    is Quick.Alarm -> Triple("Set an alarm for %02d:%02d".format(cmd.hour, cmd.minute), "Clock", { Actions.open(c, Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, cmd.hour).putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute).putExtra(AlarmClock.EXTRA_SKIP_UI, true)); Unit })
    is Quick.Focus -> Triple("Focus for ${cmd.minutes} min", "Holds back distracting apps", { Actions.run(Act("focus", "${cmd.minutes}"), c) })
    is Quick.Todo -> Triple("Add “${cmd.text}”", "Checklist", { Core.addTodo(cmd.text); Ui.toast("Added to your checklist", undo = true) })
    is Quick.Jot -> Triple("Note “${cmd.text}”", "Note widget", { Core.addNote(cmd.text); Ui.toast("Noted", undo = true) })
    is Quick.On -> Triple(cmd.name, "", {})
    is Quick.Answer -> Triple(cmd.text, "Tap to copy", { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("answer", cmd.text)); Ui.toast("Copied") })
}
private fun span(s: Int) = listOfNotNull((s / 3600).takeIf { it > 0 }?.let { "$it h" }, (s % 3600 / 60).takeIf { it > 0 }?.let { "$it min" }, (s % 60).takeIf { it > 0 }?.let { "$it s" }).joinToString(" ")

// ---------------------------------------------------------------- macros

@Composable
internal fun MacrosSheet() {
    val c = LocalContext.current; val p = LocalPal.current
    Title("Macros", "Several actions from one gesture, icon or rule") {
        IconBtn(Icons.Rounded.Add, "New macro", on = true) { val m = Macro(Core.newId().toString(), "Macro ${Core.macros.size + 1}"); Core.saveMacros(Core.macros + m); Ui.open(Ui.Sheet.EditMacro(m.id)) }
    }
    Body {
        if (Core.macros.isEmpty()) Txt("For example: switch to your evening scene, set silent, start a 25 minute focus session, then open your reading app.", Modifier.padding(vertical = 10.dp), color = p.dim)
        Core.macros.forEach { m -> Line(m.name, m.steps.joinToString(", then ") { Actions.title(it) }.ifEmpty { "No steps yet" }, ActionIcons.bolt, onClick = { Ui.open(Ui.Sheet.EditMacro(m.id)) }) { IconBtn(Icons.Rounded.PlayArrow, "Run ${m.name}") { Ui.sheets.clear(); Actions.run(Act("macro", m.id), c) } } }
    }
}

@Composable
internal fun EditMacroSheet(id: String) {
    val m = Core.macros.firstOrNull { it.id == id } ?: return LaunchedEffect(Unit) { Ui.closeSheet() }
    fun save(f: (Macro) -> Macro) = Core.saveMacros(Core.macros.map { if (it.id == id) f(it) else it })
    Title(m.name, count(m.steps.size, "step") + ", run in order") { IconBtn(Icons.Rounded.Delete, "Delete macro") { Ui.closeSheet(); Core.saveMacros(Core.macros.filter { it.id != id }) } }
    Body {
        var name by remember { mutableStateOf(m.name) }
        BoxField(name, "Name") { name = it; save { x -> x.copy(name = it) } }
        Label("Steps")
        m.steps.forEachIndexed { n, s ->
            Line(Actions.title(s), icon = actionIcon(s), onClick = { Ui.open(Ui.Sheet.PickAction("Step ${n + 1}", s, true) { a -> save { x -> x.copy(steps = x.steps.mapIndexed { i, o -> if (i == n) a else o }) } }) }) {
                IconBtn(Icons.Rounded.ArrowUpward, "Move step ${n + 1} up", enabled = n > 0) { save { x -> x.copy(steps = x.steps.toMutableList().apply { add(n - 1, removeAt(n)) }) } }
                IconBtn(Icons.Rounded.Close, "Remove step ${n + 1}") { save { x -> x.copy(steps = x.steps.filterIndexed { i, _ -> i != n }) } }
            }
        }
        Btn("Add a step", Modifier.padding(top = 8.dp), Icons.Rounded.Add) { Ui.open(Ui.Sheet.PickAction("Then do", Act.NONE, true) { a -> save { it.copy(steps = it.steps + a) } }) }
    }
}

// ---------------------------------------------------------------- drawn gestures

@Composable
private fun StrokeFace(s: List<Float>, size: Dp) {
    val p = LocalPal.current
    Canvas(Modifier.size(size).background(p.raised, RoundedCornerShape(12.dp)).padding(size * .2f)) {
        val xs = s.filterIndexed { i, _ -> i % 2 == 0 }; val ys = s.filterIndexed { i, _ -> i % 2 == 1 }
        val k = this.size.minDimension / maxOf(xs.max() - xs.min(), ys.max() - ys.min(), .001f); val mx = (xs.max() + xs.min()) / 2; val my = (ys.max() + ys.min()) / 2
        val at = { i: Int -> Offset(center.x + (xs[i] - mx) * k, center.y + (ys[i] - my) * k) }
        val path = Path().apply { moveTo(at(0).x, at(0).y); for (i in 1 until xs.size) lineTo(at(i).x, at(i).y) }
        drawPath(path, p.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); drawCircle(p.text, 3.dp.toPx(), at(0))
    }
}

@Composable
internal fun DrawingsSheet() {
    val p = LocalPal.current
    fun new() { Ui.pad = { s ->
        Ui.pad = null
        val twin = Core.drawn.maxByOrNull { Strokes.similarity(it.shape, s) }?.takeIf { Strokes.similarity(it.shape, s) > .92f }
        if (twin != null) Ui.toast("Too close to the one for ${Actions.title(twin.act)}. Try another")
        else Ui.open(Ui.Sheet.PickAction("When I draw this", Act.NONE) { a -> if (!a.isNone) Core.saveDrawn(Core.drawn + Drawn(Core.newId(), s, a)) })
    } }
    Title("Drawn gestures", "Draw a letter or shape in one line to run anything") { IconBtn(Icons.Rounded.Add, "New drawing", on = true) { new() } }
    Body {
        Core.drawn.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                StrokeFace(d.shape, 56.dp)
                Box(Modifier.weight(1f)) { ActRow("Runs", d.act) { a -> Core.saveDrawn(Core.drawn.map { if (it.id == d.id) it.copy(act = a) else it }) } }
                IconBtn(Icons.Rounded.Delete, "Delete drawing") { Core.saveDrawn(Core.drawn - d) }
            }
        }
        if (Core.drawn.isEmpty()) Btn("Draw the first one", icon = Icons.Rounded.Gesture, primary = true) { new() }
        Txt("Open the pad with the action “Draw a gesture”. Give it any gesture you like:", Modifier.padding(top = 14.dp), 13, p.dim)
        listOf(app.strata.launcher.Prefs.gDouble to "Double tap", app.strata.launcher.Prefs.gUp2 to "Two fingers up", app.strata.launcher.Prefs.gSpread to "Spread apart").forEach { (g, n) ->
            Line(n) { Chip(if (g().id == "draw") "Opens the pad" else "Use for the pad", g().id == "draw") { g.set(if (g().id == "draw") g.default else Act("draw")) } }
        }
    }
}

/** A clear sheet of glass to draw one line on. */
@Composable
fun Pad(onShape: (List<Float>) -> Unit) {
    val p = LocalPal.current
    val line = remember { mutableStateListOf<Offset>() }; var hint by remember { mutableStateOf("Draw in one line") }
    Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = .82f)).pointerInput(Unit) {
        val min = 60.dp.toPx()
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume(); line.clear(); line += d.position
            while (true) { val e = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; e.historical.forEach { line += it.position }; line += e.position; e.consume(); if (!e.pressed) break }
            val s = Strokes.normalise(line.map { it.x to it.y }, min); line.clear()
            if (s == null) hint = "Make it a little longer" else onShape(s)
        }
    }) {
        Txt(hint, Modifier.align(Alignment.TopCenter).systemBarsPadding().padding(top = 60.dp), 20, weight = 600)
        Canvas(Modifier.fillMaxSize()) { if (line.size > 1) drawPath(Path().apply { moveTo(line[0].x, line[0].y); line.forEach { lineTo(it.x, it.y) } }, p.accent, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        IconBtn(Icons.Rounded.Close, "Close drawing pad", Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = 40.dp)) { Ui.pad = null }
    }
}

// ---------------------------------------------------------------- focus and limits

@Composable
internal fun FocusSheet() {
    val p = LocalPal.current; val c = LocalContext.current
    val away = Core.apps.filter { Core.meta[it.key]?.distracting == true }
    val limited = Core.apps.filter { (Core.meta[it.key]?.limit ?: 0) > 0 }
    Title("Focus and limits", if (Core.focusing) "${Core.focusLeft} minutes left" else "Makes distracting apps a deliberate choice")
    Body {
        if (Core.focusing) Btn("End focus now", primary = true) { Actions.run(Act("focus_end"), c) }
        else Chips(listOf("15 min", "25 min", "45 min", "60 min", "90 min"), "") { Actions.run(Act("focus", it.substringBefore(' ')), c); Ui.sheets.clear() }
        Label("Held back while focusing")
        Line(if (away.isEmpty()) "Choose distracting apps" else away.joinToString { it.label }, "They fade, lose their badges, and ask you to wait before opening", Icons.Rounded.Block, onClick = {
            Ui.open(Ui.Sheet.PickApps("Distracting apps", away.map { it.key }, false, true) { l -> Core.setMetas(Core.apps.map { it.key }) { k, m -> m.copy(distracting = k in l) } })
        })
        Label("Daily limits")
        val ok = Ui.homeResumed.let { Device.usageGranted() }
        if (limited.isNotEmpty() && !ok) Line("Allow usage access", "Limits cannot work without it", Icons.Rounded.Timer, onClick = { Ui.ask(Ui.Grant.USAGE) })
        limited.forEach { a ->
            var used by remember(a.key) { mutableIntStateOf(0) }; LaunchedEffect(a.key, ok, Core.minute) { used = withContext(Dispatchers.IO) { Device.minutesToday(a) } }
            Line(a.label, "$used of ${Core.meta[a.key]?.limit} minutes today", onClick = { Ui.open(Ui.Sheet.EditApp(a.key)) }) { AppIcon(a, 34.dp) }
        }
        Line("Set a limit", "", Icons.Rounded.HourglassBottom, onClick = { Ui.open(Ui.Sheet.PickApps("Limit which app?", emptyList(), true) { l -> if (Core.meta[l.first()]?.limit ?: 0 == 0) Core.setMeta(l.first()) { it.copy(limit = 30) }; Ui.open(Ui.Sheet.EditApp(l.first())) }) })
        Txt("These are reminders, not walls. Strata can only hold back apps opened from Strata.", Modifier.padding(top = 12.dp), 12, p.dim)
    }
}

// ---------------------------------------------------------------- backups

private fun count(n: Int, what: String) = "$n $what" + if (n == 1) "" else "s"

@Composable
internal fun BackupsSheet() {
    var n by remember { mutableIntStateOf(0) }
    var l by remember { mutableStateOf<List<Pair<Backups.Copy, SaveFile>>>(emptyList()) }
    LaunchedEffect(n) { l = withContext(Dispatchers.IO) { Backups.list().mapNotNull { b -> Backups.read(b)?.let { b to it } } } }
    Title("Time machine", "The last 14 copies, kept on this phone") { IconBtn(Icons.Rounded.Save, "Keep a copy now", on = true) { Backups.now("Kept"); n++; Ui.toast("Copy kept") } }
    Body {
        if (l.isEmpty()) Txt("Strata keeps a copy the first time you change something each day. The first will appear tomorrow, or save one now.", Modifier.padding(vertical = 10.dp), color = LocalPal.current.dim)
        l.forEach { (b, s) ->
            val day = runCatching { LocalDate.parse(b.name) }.getOrNull()
            val title = day?.let { "Before " + SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date.from(it.atStartOfDay(ZoneId.systemDefault()).toInstant())) } ?: (b.name.substringBefore(" 20") + ", " + SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(b.time)))
            Line(title, listOf(count(s.layout.pages.size, "page"), count(s.layout.pages.sumOf { it.items.size }, "item"), count(s.prefs.size, "changed setting")).joinToString(), Icons.Rounded.History, onClick = { val ok = Backups.restore(b); Ui.sheets.clear(); Ui.toast(if (ok) "Gone back" else "That copy could not be read", undo = ok) })
        }
        Txt("Uninstalling Strata deletes these. For a copy that lasts, use Save a backup in Studio.", Modifier.padding(top = 12.dp), 12, LocalPal.current.dim)
    }
}

// ---------------------------------------------------------------- widgets

internal fun checklist(s: String): List<Pair<Boolean, String>> = s.lines().filter { it.isNotBlank() }.map { l -> l.startsWith("[x]") to l.removePrefix("[x]").removePrefix("[ ]").trim() }
private fun text(l: List<Pair<Boolean, String>>) = l.joinToString("\n") { (d, t) -> (if (d) "[x] " else "[ ] ") + t }

@Composable
internal fun ChecklistW(i: Item) {
    val p = LocalPal.current; val l = checklist(i.opt("items"))
    fun save(x: List<Pair<Boolean, String>>) = Core.edit(i.id) { it.copy(opts = it.opts + ("items" to text(x))) }
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 6.dp, top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(i.opt("title"), Modifier.weight(1f), 14, p.accent, 600, lines = 1)
            if (l.any { it.first }) IconBtn(Icons.Rounded.Delete, "Clear finished") { save(l.filter { !it.first }); Ui.toast("Cleared", undo = true) }
            IconBtn(Icons.Rounded.Add, "Add to ${i.opt("title")}") { Ui.open(Ui.Sheet.Prompt("Add to ${i.opt("title")}", "Milk", "") { t -> if (t.isNotBlank()) Core.layout.find(i.id)?.let { n -> val now = checklist(n.opt("items")); Core.edit(i.id) { it.copy(opts = it.opts + ("items" to text(now + (false to t.trim())))) } } }) }
        }
        if (l.isEmpty()) Txt("Nothing to do", size = 13, color = p.dim)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            l.forEachIndexed { n, (done, t) ->
                Row(Modifier.fillMaxWidth().tap(if (done) "Not done: $t" else "Done: $t") { save(l.mapIndexed { k, x -> if (k == n) !x.first to x.second else x }) }.padding(vertical = 7.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).background(if (done) p.accent else p.dim.copy(alpha = .3f), CircleShape), Alignment.Center) { if (done) Ico(Icons.Rounded.Check, null, size = 14.dp, tint = p.onAccent) }
                    Txt(t, size = 15, color = if (done) p.dim else p.text, lines = 2)
                }
            }
        }
    }
}

/** Days in a row up to today. Today not being done yet does not break it. */
internal fun streak(log: Set<LocalDate>, today: LocalDate): Int { var d = if (today in log) today else today.minusDays(1); var n = 0; while (d in log) { n++; d = d.minusDays(1) }; return n }
private fun log(i: Item) = i.opt("log").split(",").mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
internal fun toggleHabit(i: Item) { val t = LocalDate.now(); val l = log(i); Ui.haptic(true); Core.edit(i.id) { it.copy(opts = it.opts + ("log" to (if (t in l) l - t else l + t).sorted().takeLast(400).joinToString(","))) } }

@Composable
internal fun HabitW(i: Item) {
    val p = LocalPal.current; val today = Core.minute.let { LocalDate.now() }; val l = log(i); val n = streak(l, today)
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(i.opt("name"), Modifier.weight(1f), 14, weight = 600, lines = 1); Txt("$n", size = 18, color = if (today in l) p.accent else p.dim, weight = 700, data = true) }
        // Columns are weeks, rows Monday to Sunday, ending with this week.
        Canvas(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp)) {
            val s = size.height / 7; val weeks = (size.width / s).toInt().coerceIn(1, 53); val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            for (w in 0 until weeks) for (d in 0 until 7) { val day = monday.minusWeeks((weeks - 1 - w).toLong()).plusDays(d.toLong()); if (!day.isAfter(today)) drawCircle(if (day in l) p.accent else p.dim.copy(alpha = if (day == today) .6f else .22f), s * .34f, Offset((w + .5f) * size.width / weeks, (d + .5f) * s)) }
        }
        Txt(if (today in l) "Done today" else "Tap when done", size = 12, color = p.dim, lines = 1)
    }
}

private val cities by lazy { ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc") && !it.startsWith("System") }.associateBy { it.substringAfterLast('/').replace('_', ' ').lowercase() } }
internal fun zone(city: String): ZoneId? = cities[city.trim().replace('_', ' ').lowercase()]?.let(ZoneId::of)

@Composable
internal fun WorldW(i: Item) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val p = LocalPal.current; val here = Core.minute.let { ZonedDateTime.now() }; val narrow = maxWidth < 170.dp
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp).verticalScroll(rememberScrollState()), Arrangement.SpaceEvenly) {
        i.opt("cities").split(",").filter { it.isNotBlank() }.take(8).forEach { name ->
            val t = zone(name)?.let { here.withZoneSameInstant(it) }
            val diff = t?.let { (it.offset.totalSeconds - here.offset.totalSeconds) / 3600f }
            val day = t?.toLocalDate()?.compareTo(here.toLocalDate())?.let { if (it == 0) "" else if (it > 0) ", tomorrow" else ", yesterday" }.orEmpty()
            val sub = if (diff == null) "City not found" else (if (diff == 0f) "Same time" else "%+.1f h".format(Locale.US, diff).replace(".0", "")) + day
            val time: @Composable () -> Unit = { if (t != null) Txt("%02d:%02d".format(t.hour, t.minute), size = 22, weight = 600, data = true, color = if (t.hour in 7..18) p.text else p.accent, height = 1.1f) }
            if (narrow) Column(Modifier.padding(vertical = 4.dp)) { Txt(name.trim(), size = 13, weight = 600, lines = 1); time(); Txt(sub, size = 11, color = p.dim, lines = 1) }
            else Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt(name.trim(), size = 14, weight = 600, lines = 1); Txt(sub, size = 11, color = p.dim, lines = 1) }; time() }
        }
    }
}

@Composable
internal fun FocusW() {
    val p = LocalPal.current; val c = LocalContext.current; val left = Core.focusLeft
    if (left == 0) Column(Modifier.fillMaxSize().padding(10.dp), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
        Txt("Focus", size = 14, weight = 600, color = p.accent)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("15", "25", "50").forEach { m -> Box(Modifier.size(38.dp).background(p.raised, CircleShape).tap("Focus for $m minutes") { Actions.run(Act("focus", m), c) }, Alignment.Center) { Txt(m, size = 14, weight = 600, data = true) } } }
    } else BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp), Alignment.Center) {
        val s = minOf(maxWidth, maxHeight)
        // One tick a minute, as on a kitchen timer, up to an hour.
        Canvas(Modifier.size(s)) { for (k in 0 until 60) { val a = Math.PI * 2 * k / 60; val r = size.minDimension / 2; val dir = Offset(kotlin.math.sin(a).toFloat(), -kotlin.math.cos(a).toFloat()); drawLine(if (k < left) p.accent else p.dim.copy(alpha = .25f), center + dir * (r * .84f), center + dir * r, 2.dp.toPx(), StrokeCap.Round) } }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { Txt("$left", size = (s.value * .3f).toInt(), weight = 700, height = 1f); Txt("End", Modifier.tap("End focus session") { Actions.run(Act("focus_end"), c) }.padding(6.dp), 12, p.dim) }
    }
}

/** What to show of a notification: nothing private for apps behind a lock. */
internal fun shown(a: AppInfo, n: Note) = if (Core.meta[a.key]?.locked == true) n.copy(title = a.label, text = "Unlock to read") else n

@Composable
internal fun InboxW() {
    val c = LocalContext.current; val p = LocalPal.current
    if (!Ui.homeResumed.let { Notes.granted(c) }) return Empty("Tap to show your notifications")
    val l = Core.apps.distinctBy { "${it.pkg}#${it.serial}" }.filter { !Core.heldBack(it.key) }.flatMap { a -> Notes.active["${a.pkg}#${a.serial}"].orEmpty().map { a to shown(a, it) } }.sortedByDescending { it.second.time }.take(20)
    if (l.isEmpty()) return Empty("All caught up")
    Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 2.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        l.forEach { (a, n) ->
            Row(Modifier.fillMaxWidth().tap(n.title.ifEmpty { a.label }) { Notes.openGuarded(a, n.key) }.padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                AppIcon(a, 32.dp)
                Column(Modifier.weight(1f)) { Txt(n.title.ifEmpty { a.label }, size = 14, weight = 600, lines = 1); if (n.text.isNotEmpty()) Txt(n.text, size = 12, color = p.dim, lines = 1) }
                if (n.clearable) IconBtn(Icons.Rounded.Close, "Dismiss ${n.title}") { Notes.dismiss(n.key) }
            }
        }
    }
}
