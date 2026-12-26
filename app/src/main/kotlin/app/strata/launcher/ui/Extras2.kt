package app.strata.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.strata.launcher.Act
import app.strata.launcher.Actions
import app.strata.launcher.AppInfo
import app.strata.launcher.Core
import app.strata.launcher.Device
import app.strata.launcher.Item
import app.strata.launcher.MainActivity
import app.strata.launcher.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ---------------------------------------------------------------- radial menu

/** Which of [n] slots lies in direction [d], the first one straight up and the rest clockwise. */
internal fun slot(d: Offset, n: Int): Int = ((atan2(d.x, -d.y) / (2 * PI) * n).roundToInt() + n) % n

/** Opens around the finger. Lift on a choice, or let go and tap one. */
@Composable
fun PieMenu(at: Offset) {
    val p = LocalPal.current; val c = LocalContext.current; val d = LocalDensity.current
    val acts = Prefs.pie.map { it() }.filter { !it.isNone && it.id != "pie" }
    val ring = with(d) { 104.dp.toPx() }; val edge = with(d) { 142.dp.toPx() }; val inner = with(d) { 34.dp.toPx() }
    val mid = remember(at, Ui.root) { Offset(at.x.coerceIn(edge, maxOf(edge, Ui.root.width - edge)), at.y.coerceIn(edge + ring * .3f, maxOf(edge + ring * .3f, Ui.root.height - edge - ring * .3f))) }
    fun run(a: Act) { Ui.pie = null; Actions.run(a, c) }
    val held = remember { Ui.touching }
    val aim = if (held && Ui.touching && acts.isNotEmpty() && (Ui.pointer - at).getDistance() > inner && (Ui.pointer - mid).getDistance() > inner) slot(Ui.pointer - mid, acts.size) else -1
    LaunchedEffect(aim) { if (aim >= 0) Ui.haptic() }
    LaunchedEffect(Unit) {
        if (!held) return@LaunchedEffect
        snapshotFlow { Ui.touching }.first { !it }
        val m = Ui.pointer
        if (acts.isNotEmpty() && (m - at).getDistance() > inner && (m - mid).getDistance() > inner) run(acts[slot(m - mid, acts.size)])
    }
    val open = remember { Animatable(0f) }; LaunchedEffect(Unit) { open.animateTo(1f, Motion.move()) }
    Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = .84f)).pointerInput(Unit) { detectTapGestures { Ui.pie = null } }) {
        val cell = 78.dp; val half = with(d) { cell.toPx() / 2 }
        if (acts.isEmpty()) Txt("Choose what goes here in Studio, Gestures", Modifier.align(Alignment.Center).padding(40.dp), 16, align = TextAlign.Center)
        acts.forEachIndexed { i, a ->
            val t = 2 * PI * i / acts.size; val on = i == aim
            Column(
                Modifier.offset { val r = ring * open.value; IntOffset((mid.x + r * sin(t) - half).roundToInt(), (mid.y - r * cos(t) - half).roundToInt()) }.width(cell).graphicsLayer { alpha = open.value.coerceIn(0f, 1f); val s = if (on) 1.14f else 1f; scaleX = s; scaleY = s }.tap(Actions.title(a)) { run(a) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val app = if (a.id == "app") Core.appIndex[a.arg] else null
                Box(Modifier.size(50.dp).background(if (on) p.accent else p.raised, CircleShape), Alignment.Center) { if (app != null) AppIcon(app, 40.dp) else Ico(actionIcon(a), null, tint = if (on) p.onAccent else p.accent) }
                Txt(app?.label ?: Actions.title(a), Modifier.padding(top = 3.dp), 11, lines = 2, align = TextAlign.Center, height = 1.1f)
            }
        }
        IconBtn(Icons.Rounded.Close, "Close radial menu", Modifier.offset { val h = 22.dp.toPx(); IntOffset((mid.x - h).roundToInt(), (mid.y - h).roundToInt()) }) { Ui.pie = null }
    }
}

// ---------------------------------------------------------------- letter strip

/** Letters down one edge. Slide to a letter and its apps appear beside your thumb; slide onto one and lift, or tap it. */
@Composable
fun BoxScope.LetterStrip() {
    val p = LocalPal.current; val c = LocalContext.current; val left = Prefs.strip() == "Left"
    val apps = Core.visibleApps()
    val letters = remember(apps) { apps.map { firstLetter(it.label) }.distinct().sortedBy { if (it == '#') '\uFFFF' else it } }
    if (letters.isEmpty()) return
    val rows = remember { HashMap<String, Rect>() }
    var over by remember { mutableStateOf<String?>(null) }; var y by remember { mutableStateOf(0f) }
    val pick = Ui.letter; val shown = remember(pick, apps) { apps.filter { firstLetter(it.label) == pick }.sortedBy { it.label.lowercase() } }
    if (pick != null) {
        rows.keys.retainAll(shown.map { it.key }.toSet())
        Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = .88f)).pointerInput(Unit) { detectTapGestures { Ui.letter = null } })
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().padding(start = if (left) 64.dp else 20.dp, end = if (left) 20.dp else 64.dp)) {
            val row = 58.dp; val tall = (row * shown.size).coerceAtMost(maxHeight - 40.dp)
            val top = with(LocalDensity.current) { (y.toDp() - tall / 2).coerceIn(20.dp, maxHeight - tall - 20.dp) }
            Column(Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd).offset(y = top).heightIn(max = tall).verticalScroll(rememberScrollState())) {
                shown.forEach { a ->
                    val on = a.key == over
                    AppTouch(a, Modifier.onGloballyPositioned { rows[a.key] = it.rootRect() }) {
                        Row(Modifier.width(230.dp).clip(RoundedCornerShape(corner.coerceAtMost(18.dp))).background(if (on) p.accent else Color.Transparent).padding(10.dp, 6.dp), Arrangement.spacedBy(14.dp, if (left) Alignment.Start else Alignment.End), Alignment.CenterVertically) {
                            if (left && !textOnly) AppIcon(a, 46.dp)
                            Txt(a.label, Modifier.weight(1f, false), 18, if (on) p.onAccent else p.text, 550, lines = 1)
                            if (!left && !textOnly) AppIcon(a, 46.dp)
                        }
                    }
                }
            }
        }
    }
    Column(
        Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight(.62f).width(26.dp).systemGestureExclusion().pointerInput(letters) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); over = null
                fun go(o: Offset) {
                    // Once the thumb leaves the strip it is choosing an app, not a letter.
                    val away = if (left) o.x > size.width * 2f else o.x < -size.width
                    if (away) { over = rows.entries.firstOrNull { Ui.pointer.y in it.value.top..it.value.bottom }?.key.also { if (it != null && it != over) Ui.haptic() }; return }
                    over = null
                    val l = letters[(o.y / size.height * letters.size).toInt().coerceIn(letters.indices)]
                    if (l != Ui.letter) { y = Ui.pointer.y; Ui.letter = l; Ui.haptic() }
                }
                go(d.position)
                while (true) { val e = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; e.consume(); if (!e.pressed) break; go(e.position) }
                over?.let { k -> over = null; Ui.letter = null; Core.appIndex[k]?.let { Actions.launch(it, c) } }
            }
        },
        Arrangement.SpaceEvenly, Alignment.CenterHorizontally,
    ) {
        letters.forEach { l ->
            val on = l == pick
            Box(Modifier.size(26.dp, 15.dp).semantics { contentDescription = "Apps starting with $l"; onClick { y = Ui.root.height / 2; Ui.letter = l; true } }, Alignment.Center) { Txt("$l", size = if (on) 15 else 10, color = if (on) p.accent else if (pick != null) p.dim else Ui.onWall, weight = if (on) 800 else 600, data = true, height = 1f, shadow = pick == null) }
        }
    }
}

// ---------------------------------------------------------------- looks

@Composable
internal fun LooksSheet() {
    val c = LocalContext.current; val p = LocalPal.current
    Title("My looks", "Colours, icons and style, without your layout or gestures") {
        IconBtn(Icons.Rounded.Add, "Save this look", on = true) { Ui.open(Ui.Sheet.Prompt("Name this look", "Night city, Paper…", "") { if (it.isNotBlank()) { Core.saveLook(it.trim()); Ui.toast("Look saved") } }) }
    }
    Body {
        Btn("Surprise me", icon = Icons.Rounded.Casino, primary = true) { Actions.run(Act("surprise"), c) }
        Txt("Rolls a new look each time. Undo brings the last one back, and + keeps the one you like.", Modifier.padding(vertical = 8.dp), 12, p.dim)
        Core.looks.forEach { l ->
            val m = Minerals.pal(l.prefs["theme.palette"] ?: "Sulphur", l.prefs["theme.mode"] != "Light", l.prefs["theme.black"] == "true", l.prefs["theme.accent"]?.toLongOrNull(16)?.toInt() ?: 0, own = l.prefs["theme.ground"]?.toLongOrNull(16)?.toInt() ?: 0)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).panel(color = p.raised, alpha = 1f).tap("Apply ${l.name}") { Actions.run(Act("look", l.id), c) }.padding(14.dp, 6.dp, 4.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))) { Box(Modifier.weight(1f).fillMaxWidth().background(m.bg)); Box(Modifier.weight(1f).fillMaxWidth().background(m.accent)) }
                Column(Modifier.weight(1f)) { Txt(l.name, size = 16, weight = 600, lines = 1); Txt("${l.prefs["theme.palette"] ?: "Sulphur"}, ${l.prefs["theme.font"] ?: Prefs.font.default}", size = 12, color = p.dim, lines = 1) }
                IconBtn(Icons.Rounded.ContentCopy, "Copy ${l.name} as a code") { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Strata look", Core.themeCode(l.prefs))); Ui.toast("Code copied") }
                IconBtn(Icons.Rounded.Delete, "Delete ${l.name}") { Core.deleteLook(l.id) }
            }
        }
    }
}

// ---------------------------------------------------------------- clean up

@Composable
internal fun CleanupSheet() {
    val p = LocalPal.current; val c = LocalContext.current
    var days by remember { mutableIntStateOf(60) }
    var found by remember { mutableStateOf<List<Device.Idle>?>(null) }
    val ok = Ui.homeResumed.let { Device.usageGranted() }
    LaunchedEffect(days, ok, Core.apps) { found = null; if (ok) found = withContext(Dispatchers.IO) { runCatching { Device.idle(days) }.getOrDefault(emptyList()) } }
    fun size(b: Long) = android.text.format.Formatter.formatShortFileSize(c, b)
    Title("Clean up", found?.filter { Core.meta[it.app.key]?.hidden != true }?.takeIf { it.isNotEmpty() }?.let { l -> "${l.size} unused, ${size(l.sumOf { it.bytes })}" } ?: "Apps you installed and no longer open")
    Body {
        if (!ok) { Line("Allow usage access", "Android then tells Strata when each app was last used", Icons.Rounded.Timer, onClick = { Ui.ask(Ui.Grant.USAGE) }); return@Body }
        val spans = linkedMapOf("1 month" to 30, "2 months" to 60, "6 months" to 180)
        Chips(spans.keys.toList(), spans.entries.first { it.value == days }.key) { days = spans.getValue(it) }
        val l = found
        if (l == null) Txt("Checking your apps…", Modifier.padding(vertical = 16.dp), color = p.dim)
        else if (l.isEmpty()) Txt("Nothing to clear. You have used every app you installed.", Modifier.padding(vertical = 16.dp), color = p.dim)
        else l.filter { Core.meta[it.app.key]?.hidden != true }.forEach { i ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                AppIcon(i.app, 40.dp)
                Column(Modifier.weight(1f)) { Txt(i.app.label, size = 15, lines = 1); Txt(Device.ago(i.last, System.currentTimeMillis()) + if (i.bytes > 0) ", ${size(i.bytes)}" else "", size = 12, color = p.dim) }
                IconBtn(Icons.Rounded.VisibilityOff, "Hide ${i.app.label}") { Core.setMeta(i.app.key) { it.copy(hidden = true) }; Ui.toast("${i.app.label} hidden", undo = true) }
                IconBtn(Icons.Rounded.Delete, "Uninstall ${i.app.label}") { uninstall(i.app) }
            }
        }
    }
}

// ---------------------------------------------------------------- widgets

internal fun people(s: String) = s.lines().mapNotNull { l -> l.split('|').takeIf { it.size == 2 && it[1].isNotBlank() }?.let { it[0].trim() to it[1].trim() } }

@Composable
internal fun PeopleOpt(v: String, set: (String) -> Unit) = Column {
    val l = people(v)
    fun save(n: List<Pair<String, String>>) = set(n.joinToString("\n") { "${it.first.replace('|', ' ')}|${it.second}" })
    l.forEach { x -> Line(x.first, x.second) { IconBtn(Icons.Rounded.Close, "Remove ${x.first}") { save(l - x) } } }
    if (l.size < 8) Btn("Add someone", icon = Icons.Rounded.Add) { (Ui.activity as? MainActivity)?.pickPerson { n, t -> save(l + (n to t)) } }
}

@Composable
internal fun PeopleW(i: Item) {
    val p = LocalPal.current; val c = LocalContext.current; val l = people(i.opt("people"))
    if (l.isEmpty()) return Empty("Tap to add people")
    BoxWithConstraints(Modifier.fillMaxSize().padding(6.dp)) {
        val s = minOf(maxWidth / l.size * .72f, maxHeight * .62f, 60.dp); val named = maxHeight > 56.dp
        Row(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            l.forEach { (n, t) ->
                Column(Modifier.weight(1f).tap("Call $n") { Actions.open(c, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", t, null))) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(s).background(p.accent, CircleShape), Alignment.Center) { Txt(n.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }, size = (s.value * .38f).toInt().coerceAtLeast(9), color = p.onAccent, weight = 700, height = 1f) }
                    if (named) Txt(n.substringBefore(' '), Modifier.padding(top = 2.dp), 11, lines = 1)
                }
            }
        }
    }
}

/** "News | example.com" or just an address. */
internal fun links(s: String) = s.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { l -> val a = l.substringAfterLast('|').trim(); (l.substringBeforeLast('|', "").trim().ifEmpty { a.substringAfter("://").removePrefix("www.").trimEnd('/') }) to a }

@Composable
internal fun LinksW(i: Item) {
    val p = LocalPal.current; val c = LocalContext.current; val l = links(i.opt("links"))
    if (l.isEmpty()) return Empty("Tap to add links")
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp).verticalScroll(rememberScrollState()), Arrangement.SpaceEvenly) {
        l.forEach { (t, a) -> Row(Modifier.fillMaxWidth().tap("Open $t") { Actions.run(Act("url", a), c) }.padding(vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico(Icons.Rounded.Link, null, size = 17.dp, tint = p.accent); Txt(t, size = 14, lines = 1) } }
    }
}

private fun counted(i: Item) = if (i.opt("reset") != "Never" && i.opt("day") != LocalDate.now().toString()) 0 else i.opt("n").toIntOrNull() ?: 0
internal fun count(i: Item, by: Int) { val n = (counted(i) + by).coerceAtLeast(0); Ui.haptic(by > 0); Core.edit(i.id) { it.copy(opts = it.opts + mapOf("n" to "$n", "day" to LocalDate.now().toString())) } }

@Composable
internal fun CounterW(i: Item) {
    val p = LocalPal.current; val n = Core.minute.let { counted(i) }; val goal = i.opt("goal").toIntOrNull() ?: 0
    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
        val fit = minOf(maxWidth.value / 3f, maxHeight.value * .42f)
        Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(i.opt("name"), Modifier.weight(1f), 13, p.dim, 600, lines = 1); if (n > 0) Ico(Icons.Rounded.Remove, "One less", Modifier.tap("One less") { count(i, -1) }, 20.dp, p.dim) }
            Txt("$n", size = fit.toInt().coerceAtLeast(12), color = if (goal in 1..n) p.accent else p.text, weight = 650, height = 1f)
            if (goal > 0) Bar(n / goal.toFloat()) else Txt("Tap to add", size = 11, color = p.dim)
        }
    }
}

@Composable
private fun Bar(f: Float, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Box(modifier.fillMaxWidth().heightIn(5.dp, 5.dp).background(p.line, CircleShape)) { if (f > 0) Box(Modifier.fillMaxWidth(f.coerceIn(.02f, 1f)).fillMaxHeight().background(p.accent, CircleShape)) }
}

/** Elapsed is kept as a start time, so it keeps counting if Strata is closed. */
internal fun toggleWatch(i: Item) {
    val now = System.currentTimeMillis(); val from = i.opt("from").toLongOrNull() ?: 0; val had = i.opt("had").toLongOrNull() ?: 0
    Ui.haptic(true); Core.edit(i.id) { it.copy(opts = it.opts + if (from > 0) mapOf("from" to "0", "had" to "${had + now - from}") else mapOf("from" to "$now")) }
}
internal fun watchText(ms: Long): String { val s = ms.coerceAtLeast(0) / 1000; return if (s >= 3600) "%d:%02d:%02d".format(Locale.US, s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(Locale.US, s / 60, s % 60) }

@Composable
internal fun StopwatchW(i: Item) {
    val p = LocalPal.current; val from = i.opt("from").toLongOrNull() ?: 0; val had = i.opt("had").toLongOrNull() ?: 0
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(from) { now = System.currentTimeMillis(); while (from > 0) { delay(1000 - (System.currentTimeMillis() - from) % 1000); now = System.currentTimeMillis() } }
    val ms = had + if (from > 0) now - from else 0
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        val fit = minOf(maxWidth.value / 5.6f, maxHeight.value * .5f)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Txt(watchText(ms), Modifier.weight(1f), fit.toInt().coerceAtLeast(12), if (from > 0) p.accent else p.text, 600, data = true, height = 1f, lines = 1)
            if (from == 0L && had > 0) IconBtn(Icons.Rounded.Refresh, "Reset stopwatch") { Core.edit(i.id) { it.copy(opts = it.opts + ("had" to "0")) } }
        }
    }
}

/** 0 is new, 0.5 full, counted from a known new moon. Good to within about half a day. */
internal fun moon(at: Long): Double { val x = (at / 86400000.0 - 10962.76) / 29.530588853; return x - floor(x) }
internal fun moonName(f: Double) = listOf("New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent")[(f * 8 + .5).toInt() % 8]

@Composable
internal fun MoonW(i: Item) {
    val p = LocalPal.current; val f = moon(Core.minute); val south = i.opt("side") == "South"
    Column(Modifier.fillMaxSize().padding(10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val r = minOf(size.width, size.height) / 2; val m = center
            drawCircle(p.dim.copy(alpha = .22f), r, m)
            // Drawn as a waxing moon, then mirrored for the other half of the month and the other half of the world.
            val k = cos(2 * PI * minOf(f, 1 - f)).toFloat()
            val lit = Path().apply { arcTo(Rect(m - Offset(r, r), Size(2 * r, 2 * r)), -90f, 180f, true); for (s in 20 downTo -20) { val y = s / 20f; lineTo(m.x + k * r * sqrt(1 - y * y), m.y + y * r) }; close() }
            scale(if ((f > .5) != south) -1f else 1f, 1f, m) { drawPath(lit, p.accent) }
        }
        Txt(moonName(f), size = 12, weight = 600, lines = 1); Txt("${((1 - cos(2 * PI * f)) * 50).roundToInt()}% lit", size = 11, color = p.dim, lines = 1)
    }
}

/** How far through the day, week, month and year. */
internal fun progress(t: LocalDateTime): List<Pair<String, Float>> {
    val day = (t.hour * 60 + t.minute) / 1440f
    return listOf("Day" to day, "Week" to (t.dayOfWeek.value - 1 + day) / 7, "Month" to (t.dayOfMonth - 1 + day) / t.toLocalDate().lengthOfMonth(), "Year" to (t.dayOfYear - 1 + day) / t.toLocalDate().lengthOfYear())
}

@Composable
internal fun ProgressW() {
    val l = Core.minute.let { progress(LocalDateTime.now()) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.SpaceEvenly) {
        l.forEach { (n, f) -> Row(verticalAlignment = Alignment.CenterVertically) { Txt(n, Modifier.width(46.dp), 12, lines = 1); Bar(f, Modifier.weight(1f)); Txt("${(f * 100).toInt()}%", Modifier.width(40.dp), 11, LocalPal.current.dim, data = true, align = TextAlign.End, lines = 1) } }
    }
}
