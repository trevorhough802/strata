package app.strata.launcher.ui

import android.app.WallpaperManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color as AColor
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Save
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.strata.launcher.Act
import app.strata.launcher.Actions
import app.strata.launcher.AppInfo
import app.strata.launcher.Apps
import app.strata.launcher.Categories
import app.strata.launcher.Contours
import app.strata.launcher.Core
import app.strata.launcher.IconPacks
import app.strata.launcher.Item
import app.strata.launcher.Kind
import app.strata.launcher.MainActivity
import app.strata.launcher.Prefs
import app.strata.launcher.Rule
import app.strata.launcher.SearchEngine
import app.strata.launcher.Template
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Bottom sheets stack: a picker opened from an editor returns to it. */
@Composable
fun SheetHost() {
    val s = Ui.sheets.lastOrNull() ?: return
    val p = LocalPal.current
    val studio = s is Ui.Sheet.Studio
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, Motion.panel()) }
    var h by remember { mutableFloatStateOf(1f) }
    val tall = studio && StudioState.tall
    Box(Modifier.fillMaxSize().keyboardPadding(), Alignment.BottomCenter) {
        if (!studio) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .3f)).pointerInput(Unit) { detectTapGestures { Ui.closeSheet() } })
        val shape = RoundedCornerShape(topStart = corner + 8.dp, topEnd = corner + 8.dp)
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().then(if (studio) Modifier.fillMaxHeight(if (tall) .94f else .54f) else Modifier.heightIn(max = 720.dp).statusBarsPadding())
                .graphicsLayer { h = size.height; translationY = slide.value * size.height }.clip(shape).background(p.surface).pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding(),
        ) {
            Box(Modifier.fillMaxWidth().height(26.dp).pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { if (slide.value > .25f) { Ui.closeSheet(); scope.launch { slide.snapTo(0f) } } else scope.launch { slide.animateTo(0f, Motion.panel()) } }) { c, d -> c.consume(); scope.launch { slide.snapTo((slide.value + d / h).coerceIn(0f, 1f)) } }
            }, Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(p.dim.copy(alpha = .5f), CircleShape)) }
            key(s) {
                when (s) {
                    is Ui.Sheet.Studio -> StudioSheet(s.section)
                    Ui.Sheet.Widgets -> WidgetPicker()
                    Ui.Sheet.Scenes -> ScenesSheet()
                    Ui.Sheet.Rules -> RulesSheet()
                    Ui.Sheet.Wallpaper -> WallpaperLab.Sheet()
                    Ui.Sheet.Control -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) { ControlPanel() }
                    Ui.Sheet.Macros -> MacrosSheet()
                    is Ui.Sheet.EditMacro -> EditMacroSheet(s.id)
                    Ui.Sheet.Drawings -> DrawingsSheet()
                    Ui.Sheet.Focus -> FocusSheet()
                    Ui.Sheet.Backups -> BackupsSheet()
                    Ui.Sheet.Looks -> LooksSheet()
                    Ui.Sheet.Cleanup -> CleanupSheet()
                    Ui.Sheet.Hidden -> HiddenSheet()
                    is Ui.Sheet.EditApp -> EditAppSheet(s.key)
                    is Ui.Sheet.EditItem -> EditItemSheet(s.id)
                    is Ui.Sheet.PickIcon -> PickIconSheet(s.key)
                    is Ui.Sheet.PickAction -> PickActionSheet(s)
                    is Ui.Sheet.PickApps -> PickAppsSheet(s)
                    is Ui.Sheet.Prompt -> PromptSheet(s)
                    is Ui.Sheet.PickColor -> ColorSheet(s)
                }
            }
        }
    }
}

@Composable
internal fun Title(s: String, sub: String = "", trailing: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(20.dp, 2.dp, 12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Txt(s, size = 21, weight = 650); if (sub.isNotEmpty()) Txt(sub, size = 13, color = LocalPal.current.dim) }
    trailing()
}
@Composable
internal fun Body(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) = Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 0.dp, 20.dp, 28.dp), content = content)

// ---------------------------------------------------------------- editors

@Composable
internal fun ActRow(title: String, a: Act, set: (Act) -> Unit) = Line(title, onClick = { Ui.open(Ui.Sheet.PickAction(title, a, onPick = set)) }) { Txt(if (a.isNone) "None" else Actions.title(a), size = 13, color = if (a.isNone) LocalPal.current.dim else LocalPal.current.accent, lines = 1) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditAppSheet(k: String) {
    val a = Core.appIndex[k] ?: return Txt("That app is not installed", Modifier.padding(24.dp))
    val m = Core.meta[k] ?: app.strata.launcher.AppMeta()
    Title(a.label, a.pkg)
    Body {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.tap("Change icon") { Ui.open(Ui.Sheet.PickIcon(k)) }) { AppIcon(a, 72.dp) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                var name by remember { mutableStateOf(m.label) }
                BoxField(name, a.rawLabel) { name = it; Core.setMeta(k) { o -> o.copy(label = it.trim()) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Change icon") { Ui.open(Ui.Sheet.PickIcon(k)) }; if (m.icon.isNotEmpty()) Btn("Reset") { Core.setMeta(k) { it.copy(icon = "") } } }
            }
        }
        Label("Behaviour")
        Line("Ignore global icon style", "Always drawn as the developer made it") { Toggle(m.rawIcon, "Ignore style") { v -> Core.setMeta(k) { it.copy(rawIcon = v) } } }
        Line("Hide", "Left out of the drawer and search") { Toggle(m.hidden, "Hide") { v -> Core.setMeta(k) { it.copy(hidden = v) } } }
        Line("Lock", "Ask for your screen lock when opened from Strata") { Toggle(m.locked, "Lock") { v -> if (v) Core.setMeta(k) { it.copy(locked = true) } else Ui.unlock("Remove lock") { Core.setMeta(k) { it.copy(locked = false) } } } }
        Txt("Pause before opening", Modifier.padding(top = 10.dp)); Txt(if (m.pause == 0) "Off" else "${m.pause} seconds to change your mind", size = 12, color = LocalPal.current.dim)
        Ruler(m.pause, 0..30, "Pause before opening") { v -> Core.setMeta(k) { it.copy(pause = v) } }
        Txt("Daily limit", Modifier.padding(top = 10.dp)); Txt(if (m.limit == 0) "Off" else "Asks before going past ${m.limit} minutes", size = 12, color = LocalPal.current.dim)
        Ruler(m.limit / 5, 0..48, "Daily limit") { v -> Core.setMeta(k) { it.copy(limit = v * 5) } }
        if (m.limit > 0 && !Ui.homeResumed.let { app.strata.launcher.Device.usageGranted() }) Line("Allow usage access", "The limit cannot work without it", onClick = { Ui.ask(Ui.Grant.USAGE) })
        Line("Distracting", "Held back during a focus session") { Toggle(m.distracting, "Distracting") { v -> Core.setMeta(k) { it.copy(distracting = v) } } }
        Label("Gestures on this icon")
        ActRow("Swipe up", m.swipeUp) { v -> Core.setMeta(k) { it.copy(swipeUp = v) } }
        ActRow("Swipe down", m.swipeDown) { v -> Core.setMeta(k) { it.copy(swipeDown = v) } }
        ActRow("Double tap", m.doubleTap) { v -> Core.setMeta(k) { it.copy(doubleTap = v) } }
        Label("Category")
        Chips(Categories.names, a.cat) { v -> Core.setMeta(k) { it.copy(category = if (v == a.category) "" else v) } }
        Label("Tags")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (Core.tags() + m.tags).distinct().forEach { t -> Chip(t, t in m.tags) { Core.setMeta(k) { it.copy(tags = if (t in it.tags) it.tags - t else it.tags + t) } } }
            Chip("New tag", false) { Ui.open(Ui.Sheet.Prompt("New tag", "work, travel…", "") { t -> if (t.isNotBlank()) Core.setMeta(k) { it.copy(tags = (it.tags + t.trim()).distinct()) } }) }
        }
        Label("Use")
        val u = Core.usage[k]
        Txt(if (u == null) "Not opened from Strata yet" else "Opened ${u.count} times. Most often around ${u.hours.indices.maxBy { u.hours[it] }}:00", size = 13, color = LocalPal.current.dim)
    }
}

@Composable
private fun EditItemSheet(id: Long) {
    val i = Core.layout.find(id) ?: return LaunchedEffect(Unit) { Ui.closeSheet() }
    val today = Core.layout.today.any { it.id == id }
    Title(itemTitle(i)) { IconBtn(Icons.Rounded.Delete, "Remove") { Core.remove(id); Ui.closeSheet(); Ui.toast("Removed", undo = true) } }
    Body {
        if (i.isIcon) { var t by remember { mutableStateOf(i.title) }; BoxField(t, "Name") { t = it; Core.edit(id) { o -> o.copy(title = it) } } }
        if (i.kind == Kind.ACTION) ActRow("Action", i.act) { a -> Core.edit(id) { it.copy(act = a) } }
        if (i.kind == Kind.FOLDER) {
            Label("Contents")
            val rules = listOf("Chosen by me" to "", "Recently used" to "recent", "Most used" to "most", "Newly installed" to "new")
            val dyn = Categories.names.map { it to "cat:$it" } + Core.tags().map { "#$it" to "tag:$it" }
            Txt("A smart folder fills itself and stays up to date", Modifier.padding(bottom = 8.dp), 12, LocalPal.current.dim)
            Chips((rules + dyn).map { it.first }, (rules + dyn).firstOrNull { it.second == i.smart }?.first ?: "") { n -> val r = (rules + dyn).first { it.first == n }.second; Core.edit(id) { it.copy(smart = r, title = if (r.isNotEmpty() && (it.title.isEmpty() || it.title == "Folder")) n else it.title) } }
            Label("Plate colour"); Swatches(i.color) { c -> Core.edit(id) { it.copy(color = c) } }
        }
        if (i.isIcon) { Label("Gestures"); ActRow("Swipe up", i.swipeUp) { a -> Core.edit(id) { it.copy(swipeUp = a) } }; ActRow("Swipe down", i.swipeDown) { a -> Core.edit(id) { it.copy(swipeDown = a) } } }
        if (i.kind == Kind.BUILTIN) Builtins.byId[i.builtin]?.opts?.forEach { o -> OptRow(i, o) }
        if (today) {
            Label("Size on the Today page")
            Txt("Width", size = 13); Ruler(i.w, 1..4, "Width") { w -> Core.edit(id) { it.copy(w = w) } }
            Txt("Height", size = 13); Ruler(i.h, 1..6, "Height") { h -> Core.edit(id) { it.copy(h = h) } }
            val l = Core.layout.today; val n = l.indexOfFirst { it.id == id }
            fun move(by: Int) { val m = l.toMutableList(); val x = m.removeAt(n); m.add((n + by).coerceIn(0, m.size), x); Core.commit(Core.layout.copy(today = m)) }
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { Btn("Move up") { move(-1) }; Btn("Move down") { move(1) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptRow(i: Item, o: Opt) {
    val v = i.opts[o.key] ?: o.default
    fun set(s: String) = Core.edit(i.id) { it.copy(opts = it.opts + (o.key to s)) }
    Label(o.title)
    when {
        o.choices.isNotEmpty() -> Chips(o.choices, v, onPick = ::set)
        o.kind == "color" -> Swatches(v.toLongOrNull(16)?.toInt() ?: 0) { set(Integer.toHexString(it)) }
        o.kind == "people" -> PeopleOpt(v, ::set)
        o.kind == "photo" -> Btn("Choose a picture") { (Ui.activity as? MainActivity)?.pickImage(::set) }
        o.kind == "actions" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val on = v.split(",").filter { it.isNotEmpty() }
            Actions.all.filter { it.arg.isEmpty() && it.id != "none" }.forEach { a -> Chip(a.title, a.id in on) { set((if (a.id in on) on - a.id else on + a.id).takeLast(7).joinToString(",")) } }
        }
        else -> {
            var t by remember { mutableStateOf(v) }
            BoxField(t, "", single = o.kind != "template" && o.kind != "long") { t = it; set(it) }
            if (o.kind == "date" && t.isNotEmpty() && runCatching { java.time.LocalDate.parse(t) }.isFailure) Txt("Write the date like 2027-06-01", Modifier.padding(top = 4.dp), 12, LocalPal.current.accent)
            if (o.kind == "template") {
                Txt("Start a line with # or ## for large text. Wrap words in ~ for the accent colour. Tap a value to insert it.", Modifier.padding(vertical = 8.dp), 12, LocalPal.current.dim)
                Template.help.forEach { (k, d) -> Row(Modifier.fillMaxWidth().tap(d) { t += k; set(t) }.padding(vertical = 6.dp), Arrangement.spacedBy(10.dp)) { Txt(k, Modifier.weight(1f), 12, LocalPal.current.accent, data = true); Txt(d, Modifier.weight(1f), 12, LocalPal.current.dim) } }
            }
        }
    }
}

@Composable
private fun PickIconSheet(k: String) {
    val packs = remember { IconPacks.installed() }
    var pack by remember { mutableStateOf(packs.firstOrNull { it.first == Prefs.iconPack() } ?: packs.firstOrNull()) }
    var q by remember { mutableStateOf("") }
    fun use(ref: String) { Core.setMeta(k) { it.copy(icon = ref) }; Ui.closeSheet() }
    Title("Choose an icon")
    Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
        Btn("From your gallery") { (Ui.activity as? MainActivity)?.pickImage { use("file:$it") } }
        if (packs.isEmpty()) Txt("Install an icon pack to choose from its icons here", Modifier.padding(bottom = 24.dp), 13, LocalPal.current.dim)
        else { Chips(packs.map { it.second }, pack?.second ?: "") { n -> pack = packs.first { it.second == n } }; BoxField(q, "Search icons") { q = it } }
    }
    val cur = pack ?: return
    val names by androidx.compose.runtime.produceState(emptyList<String>(), cur, q) { value = withContext(Dispatchers.IO) { IconPacks.get(cur.first)?.drawables.orEmpty().filter { q.isBlank() || q.trim().lowercase().replace(' ', '_') in it.lowercase() } } }
    LazyVerticalGrid(GridCells.Adaptive(60.dp), Modifier.height(380.dp), contentPadding = PaddingValues(16.dp)) {
        items(names, { it }) { n ->
            var b by remember(n) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(n) { b = withContext(Dispatchers.IO) { runCatching { IconPacks.get(cur.first)?.drawable(n)?.toBitmap(128, 128)?.asImageBitmap() }.getOrNull() } }
            Box(Modifier.size(60.dp).tap(n) { use("pack:${cur.first}:$n") }.padding(6.dp)) { b?.let { Image(it, n, Modifier.fillMaxSize()) } }
        }
    }
}

// ---------------------------------------------------------------- pickers

@Composable
private fun PickActionSheet(s: Ui.Sheet.PickAction) {
    var q by remember { mutableStateOf("") }
    fun done(a: Act) { Ui.closeSheet(); s.onPick(a) }
    Title(s.title)
    BoxField(q, "Search actions", Modifier.padding(horizontal = 20.dp)) { q = it }
    val l = Actions.all.filter { it.id != "wait" || s.steps }.filter { q.isBlank() || SearchEngine.score(q, it.title) > 0 || it.words.contains(q.trim(), true) }
    LazyColumn(Modifier.height(460.dp), contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 20.dp)) {
        l.groupBy { it.group }.forEach { (g, items) ->
            item(g) { Label(g) }
            items(items, { it.id }) { a ->
                Line(a.title, icon = actionIcon(Act(a.id)), onClick = {
                    when (a.arg) {
                        "app" -> Ui.open(Ui.Sheet.PickApps("Open which app?", listOf(s.current.arg), true) { k -> done(Act("app", k.first())) })
                        "text" -> Ui.open(Ui.Sheet.Prompt("Link", "example.com or a deep link", if (s.current.id == a.id) s.current.arg else "") { t -> done(Act(a.id, t.trim())) })
                        "number" -> { val d = if (a.id == "focus") "25" else "5"; Ui.open(Ui.Sheet.Prompt("Minutes", d, if (s.current.id == a.id) s.current.arg else d) { t -> done(Act(a.id, (t.trim().toIntOrNull() ?: d.toInt()).coerceIn(1, 1440).toString())) }) }
                        "wait" -> Ui.open(Ui.Sheet.Prompt("Seconds", "1", if (s.current.id == a.id) s.current.arg else "1") { t -> done(Act(a.id, "${(t.trim().toFloatOrNull() ?: 1f).coerceIn(.1f, 60f)}".removeSuffix(".0"))) })
                        "macro" -> when (Core.macros.size) { 0 -> Ui.open(Ui.Sheet.Macros); 1 -> done(Act("macro", Core.macros[0].id)); else -> Ui.toast("Pick a macro below") }
                        "look" -> when (Core.looks.size) { 0 -> Ui.open(Ui.Sheet.Looks); 1 -> done(Act("look", Core.looks[0].id)); else -> Ui.toast("Pick a look below") }
                        "scene" -> when (Core.scenes.size) { 0 -> Ui.toast("Save a scene first"); 1 -> done(Act("scene", Core.scenes[0].id)); else -> Ui.toast("Pick a scene below") }
                        else -> done(Act(a.id))
                    }
                }) { if (a.id == s.current.id) Ico(Icons.Rounded.Check, "Current", tint = LocalPal.current.accent) }
                if (a.arg == "macro" && Core.macros.size > 1) Chips(Core.macros.map { it.name }.distinct(), Core.macros.firstOrNull { s.current.id == "macro" && it.id == s.current.arg }?.name ?: "") { n -> done(Act("macro", Core.macros.first { it.name == n }.id)) }
                if (a.arg == "look" && Core.looks.size > 1) Chips(Core.looks.map { it.name }.distinct(), Core.looks.firstOrNull { s.current.id == "look" && it.id == s.current.arg }?.name ?: "") { n -> done(Act("look", Core.looks.first { it.name == n }.id)) }
                if (a.arg == "scene" && Core.scenes.size > 1) Chips(Core.scenes.map { it.name }, Core.scenes.firstOrNull { s.current.id == "scene" && it.id == s.current.arg }?.name ?: "") { n -> done(Act("scene", Core.scenes.first { it.name == n }.id)) }
            }
        }
    }
}

@Composable
private fun PickAppsSheet(s: Ui.Sheet.PickApps) {
    var q by remember { mutableStateOf("") }
    val on = remember { mutableStateListOf<String>().apply { addAll(s.selected) } }
    Title(s.title) { if (!s.single) Btn(if (on.isEmpty()) "Done" else "Done (${on.size})", primary = true) { Ui.closeSheet(); s.onPick(on.toList()) } }
    BoxField(q, "Search apps", Modifier.padding(horizontal = 20.dp)) { q = it }
    val l = (if (s.all) Core.apps else Core.visibleApps()).filter { q.isBlank() || SearchEngine.score(q, it.label) > 0 }
    LazyVerticalGrid(GridCells.Fixed(if (textOnly) 2 else 5), Modifier.height(460.dp), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(l, { it.key }) { a ->
            Box(Modifier.tap(a.label) { if (s.single) { Ui.closeSheet(); s.onPick(listOf(a.key)) } else if (!on.remove(a.key)) on += a.key }, Alignment.Center) {
                AppCell(a, 52.dp, true)
                if (a.key in on) Box(Modifier.align(Alignment.TopEnd).size(22.dp).background(LocalPal.current.accent, CircleShape), Alignment.Center) { Ico(Icons.Rounded.Check, "Selected", size = 15.dp, tint = LocalPal.current.onAccent) }
            }
        }
    }
}

@Composable
private fun PromptSheet(s: Ui.Sheet.Prompt) {
    var t by remember { mutableStateOf(s.initial) }
    val done = { Ui.closeSheet(); s.onDone(t) }
    Title(s.title)
    Column(Modifier.padding(20.dp, 0.dp, 20.dp, 24.dp), Arrangement.spacedBy(14.dp), Alignment.End) {
        BoxField(t, s.hint, if (s.multiline) Modifier.heightIn(min = 140.dp) else Modifier, !s.multiline, { done() }) { t = it }
        Btn("Save", primary = true) { done() }
    }
}

@Composable
private fun ColorSheet(s: Ui.Sheet.PickColor) {
    val start = remember { FloatArray(3).also { AColor.colorToHSV(if (s.current == 0) 0xFFE4D65B.toInt() else s.current, it) } }
    var h by remember { mutableIntStateOf(start[0].toInt()) }; var sat by remember { mutableIntStateOf((start[1] * 100).toInt()) }; var v by remember { mutableIntStateOf((start[2] * 100).toInt()) }
    val c = AColor.HSVToColor(floatArrayOf(h.toFloat(), sat / 100f, v / 100f))
    Title(s.title)
    Column(Modifier.padding(20.dp, 0.dp, 20.dp, 24.dp), Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(corner)).background(Color(c)))
        Txt("Hue", Modifier.padding(top = 10.dp), 13)
        Canvas(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)) { val n = 72; for (i in 0 until n) drawRect(Color.hsv(i * 360f / n, .8f, .95f), androidx.compose.ui.geometry.Offset(size.width * i / n, 0f), androidx.compose.ui.geometry.Size(size.width / n + 1, size.height)) }
        Ruler(h, 0..359, "Hue") { h = it }; Txt("Saturation", size = 13); Ruler(sat, 0..100, "Saturation") { sat = it }; Txt("Brightness", size = 13); Ruler(v, 0..100, "Brightness") { v = it }
        var hex by remember(c) { mutableStateOf("%06X".format(c and 0xFFFFFF)) }
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            BoxField(hex, "Hex", Modifier.weight(1f)) { t -> hex = t.removePrefix("#").take(6); if (hex.length == 6) hex.toIntOrNull(16)?.let { n -> val o = FloatArray(3); AColor.colorToHSV(n or 0xFF000000.toInt(), o); h = o[0].toInt(); sat = (o[1] * 100).toInt(); v = (o[2] * 100).toInt() } }
            Btn("Use colour", primary = true) { Ui.closeSheet(); s.onPick(c) }
        }
    }
}

@Composable
private fun HiddenSheet() {
    val l = Core.hiddenApps()
    Title("Hidden apps", if (l.isEmpty()) "Hold any app in the drawer and choose Hide" else "Hold one to bring it back") { Btn("Choose") { Ui.open(Ui.Sheet.PickApps("Hide which apps?", l.map { it.key }, false, true) { on -> Core.setMetas(Core.apps.map { it.key }) { k, m -> m.copy(hidden = k in on) } }) } }
    LazyVerticalGrid(GridCells.Fixed(if (textOnly) 2 else 5), Modifier.heightIn(min = 120.dp, max = 460.dp), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { items(l, { it.key }) { a -> AppTouch(a) { AppCell(a, 52.dp, true) } } }
}

// ---------------------------------------------------------------- widgets

@Composable
private fun WidgetPicker() {
    val c = LocalContext.current; val p = LocalPal.current
    val today = remember { WidgetTarget.today.also { WidgetTarget.today = false } }
    var tab by remember { mutableStateOf("Strata") }
    Title(if (today) "Add to Today" else "Widgets")
    // Android widgets need a grid cell, so the Today page takes Strata's own.
    if (!today) Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(6.dp)) { listOf("Strata", "Your apps", "Actions").forEach { Chip(it, it == tab) { tab = it } } }
    when (tab) {
        "Strata" -> LazyVerticalGrid(GridCells.Fixed(2), Modifier.height(520.dp), contentPadding = PaddingValues(20.dp, 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(Builtins.all, { it.id }) { b ->
                fun add() {
                    val i = Item(Core.newId(), Kind.BUILTIN, w = b.w, h = b.h, builtin = b.id)
                    if (today) { Core.commit(Core.layout.copy(today = Core.layout.today + i.copy(w = b.w.coerceAtMost(4)))); Ui.closeSheet() }
                    else { val pg = Core.add(i, Ui.homePage); Ui.sheets.clear(); Ui.goTo(pg); Ui.toast("${b.name} added", undo = true) }
                }
                Column {
                    Box(Modifier.fillMaxWidth().height(124.dp).clip(RoundedCornerShape(corner)).background(p.bg)) { b.body(remember { Item(-1, Kind.BUILTIN, builtin = b.id, w = b.w, h = b.h) }); Box(Modifier.fillMaxSize().tap("Add ${b.name}") { add() }) }
                    Txt(b.name, Modifier.padding(top = 6.dp), 14, weight = 600, lines = 1); Txt(b.desc, size = 12, color = p.dim, lines = 2)
                }
            }
        }
        "Your apps" -> {
            var open by remember { mutableStateOf<String?>(null) }
            val all by androidx.compose.runtime.produceState(emptyList<Pair<String, List<AppWidgetProviderInfo>>>()) {
                value = withContext(Dispatchers.IO) { Apps.users.userProfiles.flatMap { u -> Hosted.manager.getInstalledProvidersForProfile(u) }.filter { it.provider.packageName != c.packageName }.groupBy { it.provider.packageName }.map { (k, v) -> (Core.apps.firstOrNull { it.pkg == k }?.label ?: runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(k, 0)).toString() }.getOrDefault(k)) to v }.sortedBy { it.first.lowercase() } }
            }
            LazyColumn(Modifier.height(520.dp), contentPadding = PaddingValues(20.dp, 8.dp)) {
                if (all.isEmpty()) item { Txt("No installed app offers widgets", Modifier.padding(20.dp), color = p.dim) }
                all.forEach { (name, list) ->
                    item(name + list[0].provider.packageName) { Line(name, "${list.size} widget${if (list.size == 1) "" else "s"}", onClick = { open = if (open == name) null else name }) { Core.apps.firstOrNull { it.pkg == list[0].provider.packageName }?.let { AppIcon(it, 36.dp) } } }
                    if (open == name) items(list, { it.provider.flattenToString() + it.profile }) { w ->
                        val (sw, sh) = remember { Hosted.span(w) }
                        var b by remember { mutableStateOf<ImageBitmap?>(null) }
                        LaunchedEffect(Unit) { b = withContext(Dispatchers.IO) { runCatching { (w.loadPreviewImage(c, 320) ?: w.loadIcon(c, 320))?.toBitmap()?.asImageBitmap() }.getOrNull() } }
                        Row(Modifier.fillMaxWidth().tap("Add") { Ui.activity?.let { Hosted.add(it, w) } }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(110.dp, 72.dp).clip(RoundedCornerShape(corner.coerceAtMost(14.dp))).background(p.bg), Alignment.Center) { b?.let { Image(it, null, Modifier.padding(6.dp)) } }
                            Column(Modifier.weight(1f)) { Txt(w.loadLabel(c.packageManager), size = 14, lines = 2); Txt("$sw × $sh", size = 12, color = p.dim, data = true) }
                        }
                    }
                }
            }
        }
        else -> LazyColumn(Modifier.height(520.dp), contentPadding = PaddingValues(20.dp, 8.dp)) {
            item { Txt("An icon that runs a launcher action", Modifier.padding(vertical = 6.dp), 13, p.dim) }
            item { Line("Smart folder", "Fills itself by category, tag or use", Icons.Rounded.Add, onClick = { val i = Item(Core.newId(), Kind.FOLDER, title = "Recently used", smart = "recent"); Ui.sheets.clear(); Ui.goTo(Core.add(i, Ui.homePage)); Ui.open(Ui.Sheet.EditItem(i.id)) }) }
            items(Actions.all.filter { it.id != "none" }, { it.id }) { a ->
                Line(a.title, a.group, actionIcon(Act(a.id)), onClick = {
                    fun put(x: Act) { Ui.sheets.clear(); Ui.goTo(Core.add(Item(Core.newId(), Kind.ACTION, act = x), Ui.homePage)); Ui.toast("Added", undo = true) }
                    if (a.arg.isEmpty()) put(Act(a.id)) else Ui.open(Ui.Sheet.PickAction(a.title, Act(a.id)) { put(it) })
                })
            }
        }
    }
}

// ---------------------------------------------------------------- scenes and rules

@Composable
private fun ScenesSheet() {
    val p = LocalPal.current
    Title("Scenes", "Each one is a whole home screen: look, layout and gestures") { IconBtn(Icons.Rounded.Add, "Save current as a scene", on = true) { Ui.open(Ui.Sheet.Prompt("Name this scene", "Work, Evening, Travel…", "") { if (it.isNotBlank()) { Core.saveScene(it.trim()); Ui.toast("Scene saved") } }) } }
    Body {
        if (Core.scenes.isEmpty()) Txt("Save the current setup as a scene, change things, then save another. Two-finger swipe up opens this list, and automation can switch for you.", Modifier.padding(vertical = 10.dp), color = p.dim)
        Core.scenes.forEach { s ->
            val on = s.id == Core.activeScene
            val pal = Minerals.pal(s.prefs["theme.palette"] ?: "Sulphur", true, false, 0)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).panel(color = p.raised, alpha = 1f).tap("Switch to ${s.name}") { if (!on) Core.switchScene(s.id); Ui.sheets.clear() }.padding(14.dp, 6.dp, 4.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))) { Box(Modifier.weight(1f).fillMaxWidth().background(pal.bg)); Box(Modifier.weight(1f).fillMaxWidth().background(pal.accent)) }
                Column(Modifier.weight(1f)) { Txt(s.name, size = 16, weight = 600, lines = 1); Txt(if (on) "Active. Changes are kept when you switch away" else "${s.layout.pages.size} page${if (s.layout.pages.size == 1) "" else "s"}", size = 12, color = if (on) p.accent else p.dim) }
                IconBtn(Icons.Rounded.Save, "Overwrite with current setup") { Core.updateScene(s.id); Ui.toast("${s.name} updated") }
                IconBtn(Icons.Rounded.Delete, "Delete ${s.name}") { Core.deleteScene(s.id) }
            }
        }
        Btn("Automate switching", Modifier.padding(top = 14.dp)) { Ui.open(Ui.Sheet.Rules) }
    }
}

private val triggers = linkedMapOf("time" to "At a time", "charging" to "Charger connected", "unplugged" to "Charger removed", "battery" to "Battery falls to", "battery_up" to "Battery rises to", "saver" to "Battery saver on", "saver_off" to "Battery saver off", "unlock" to "Phone unlocked", "app" to "App opened", "wifi" to "Wi-Fi connected", "wifi_off" to "Wi-Fi lost", "headphones" to "Headphones connected", "headphones_off" to "Headphones removed")

@Composable
private fun Days(days: List<Int>, set: (List<Int>) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val p = LocalPal.current
    "MTWTFSS".forEachIndexed { i, d -> val on = i + 1 in days
        Box(Modifier.size(34.dp).background(if (on) p.accent else p.surface, CircleShape).tap(listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")[i]) { set(if (on) days - (i + 1) else days + (i + 1)) }, Alignment.Center) { Txt("$d", size = 13, color = if (on) p.onAccent else p.dim, weight = 600) } }
}

/** One slider in steps of 15 minutes. */
@Composable
private fun Clock(name: String, v: String, set: (String) -> Unit) = Column {
    val q = v.split(":").let { (it[0].toIntOrNull() ?: 0) * 4 + (it.getOrNull(1)?.toIntOrNull() ?: 0) / 15 }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt(name, size = 13, color = LocalPal.current.dim); Txt(v, size = 16, data = true, weight = 600) }
    Ruler(q, 0..95, name) { set("%02d:%02d".format(java.util.Locale.US, it / 4, it % 4 * 15)) }
}

@Composable
private fun RulesSheet() {
    val p = LocalPal.current
    fun save(r: Rule) = Core.saveRules(Core.rules.map { if (it.id == r.id) r else it })
    Title("Automation", "Runs while Strata is your home app") { IconBtn(Icons.Rounded.Add, "New rule", on = true) { Core.saveRules(Core.rules + Rule(Core.newId(), "time", "22:00", act = Act("mode"))) } }
    Body {
        if (Core.rules.isEmpty()) Txt("Try switching to an evening scene at 22:00, or opening your music app when headphones connect.", Modifier.padding(vertical = 10.dp), color = p.dim)
        Core.rules.forEach { r ->
            key(r.id) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).panel(color = p.raised, alpha = 1f).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Txt("When", Modifier.weight(1f), 13, p.dim); Toggle(r.enabled, "Enabled") { save(r.copy(enabled = it)) }; IconBtn(Icons.Rounded.Delete, "Delete rule") { Core.saveRules(Core.rules - r) } }
                    Chips(triggers.values.toList(), triggers[r.trigger] ?: "") { n -> val t = triggers.entries.first { it.value == n }.key; save(r.copy(trigger = t, arg = when (t) { "time" -> "22:00"; "battery" -> "20"; "battery_up" -> "80"; else -> "" })) }
                    if (r.trigger == "app") Line(Core.appIndex[r.arg]?.label ?: "Choose an app", "When opened from Strata", onClick = { Ui.open(Ui.Sheet.PickApps("When which app opens?", listOf(r.arg), true) { k -> save((Core.rules.firstOrNull { it.id == r.id } ?: r).copy(arg = k.first())) }) }) { Core.appIndex[r.arg]?.let { AppIcon(it, 34.dp) } }
                    if (r.trigger == "time") {
                        val (h, m) = r.arg.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 22) to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
                        Txt("%02d:%02d".format(h, m), size = 26, data = true, weight = 600)
                        Ruler(h, 0..23, "Hour") { save(r.copy(arg = "%02d:%02d".format(java.util.Locale.US, it, m))) }; Ruler(m, 0..59, "Minute") { save(r.copy(arg = "%02d:%02d".format(java.util.Locale.US, h, it))) }
                        Days(r.days) { save(r.copy(days = it)) }
                    }
                    else {
                        Row(verticalAlignment = Alignment.CenterVertically) { Txt("Only at certain times", Modifier.weight(1f), 14); Toggle(r.from.isNotEmpty(), "Only at certain times") { save(if (it) r.copy(from = "09:00", to = "17:00") else r.copy(from = "", to = "")) } }
                        if (r.from.isNotEmpty()) { Clock("From", r.from) { save(r.copy(from = it)) }; Clock("To", r.to) { save(r.copy(to = it)) }; Days(r.days) { save(r.copy(days = it)) } }
                    }
                    if (r.trigger.startsWith("battery")) { Txt("${r.arg}%", size = 22, data = true); Ruler(r.arg.toIntOrNull() ?: 20, 5..95, "Battery level") { save(r.copy(arg = "$it")) } }
                    Row(Modifier.fillMaxWidth().tap("Choose action") { Ui.open(Ui.Sheet.PickAction("Then do", r.act) { a -> save((Core.rules.firstOrNull { it.id == r.id } ?: r).copy(act = a)) }) }, Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt("Then", size = 13, color = p.dim); Txt(Actions.title(r.act), size = 15, color = p.accent, weight = 600) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- wallpaper lab

object WallpaperLab {
    private fun size(c: Context) = c.resources.displayMetrics.let { it.widthPixels to maxOf(it.heightPixels, it.widthPixels) * 21 / 20 }

    suspend fun apply(c: Context, style: String, seed: Int, ground: Int, ink: Int, scale: Int, density: Int, which: Int) = withContext(Dispatchers.Default) {
        val (w, h) = size(c)
        // Wider than the screen so there is room to scroll between pages.
        runCatching { WallpaperManager.getInstance(c).setBitmap(Contours.render(w * 3 / 2, h, style, seed, ground, ink, scale, density), null, true, which) }.isSuccess
    }

    /** Another picture in the current colours. Safe to run from a rule every day. */
    private var drawing: kotlinx.coroutines.Job? = null
    fun fresh(c: Context) {
        if (drawing?.isActive == true) return
        drawing = Core.scope.launch {
            val m = Minerals.pal(Prefs.palette(), Ui.dark, Prefs.black(), Prefs.accent(), own = Prefs.ground())
            val ok = apply(c, (Contours.styles - "Plain").random(), (1..99999).random(), m.bg.toArgb(), m.accent.toArgb(), (35..80).random(), (30..65).random(), WallpaperManager.FLAG_SYSTEM)
            Ui.toast(if (ok) "New wallpaper" else "Android refused that wallpaper")
        }
    }

    /** Only on first run, and only the home screen. */
    fun applyDefault(c: Context) { Core.scope.launch { val m = Minerals.pal(Prefs.palette(), Ui.dark, Prefs.black(), Prefs.accent()); apply(c, "Contours", 11, m.bg.toArgb(), m.accent.toArgb(), 55, 45, WallpaperManager.FLAG_SYSTEM) } }

    @Composable
    fun Sheet() {
        val c = LocalContext.current; val p = LocalPal.current; val scope = rememberCoroutineScope()
        var style by remember { mutableStateOf("Contours") }; var seed by remember { mutableIntStateOf(11) }
        var scale by remember { mutableIntStateOf(55) }; var density by remember { mutableIntStateOf(45) }
        var ground by remember { mutableIntStateOf(0) }; var ink by remember { mutableIntStateOf(0) }
        val g = if (ground != 0) ground else p.bg.toArgb(); val k = if (ink != 0) ink else p.accent.toArgb()
        var img by remember { mutableStateOf<ImageBitmap?>(null) }; var working by remember { mutableStateOf(false) }
        LaunchedEffect(style, seed, scale, density, g, k) { delay(30); img = withContext(Dispatchers.Default) { Contours.render(270, 480, style, seed, g, k, scale, density).asImageBitmap() } }
        Title("Wallpaper lab") { IconBtn(Icons.Rounded.Casino, "Shuffle", on = true) { seed = (1..99999).random() } }
        Body {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.width(150.dp).aspectRatio(9 / 16f).clip(RoundedCornerShape(corner)).background(p.raised).tap("Shuffle") { seed = (1..99999).random() }) { img?.let { Image(it, "Preview", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
                Column(Modifier.weight(1f)) { Chips(Contours.styles, style) { style = it }; Txt("Scale", Modifier.padding(top = 12.dp), 13); Ruler(scale, 1..100, "Scale") { scale = it }; Txt("Density", size = 13); Ruler(density, 1..100, "Density") { density = it } }
            }
            Label("Ground"); Swatches(ground) { ground = it }; Label("Ink"); Swatches(ink) { ink = it }
            fun go(w: Int) { if (working) return; working = true; scope.launch { val ok = apply(c, style, seed, g, k, scale, density, w); working = false; Ui.toast(if (ok) "Wallpaper set" else "Android refused that wallpaper") } }
            Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { Btn(if (working) "Rendering…" else "Home screen", primary = true) { go(WallpaperManager.FLAG_SYSTEM) }; Btn("Home and lock") { go(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) } }
            Btn("Use one from another app", Modifier.padding(top = 8.dp)) { Actions.open(c, android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SET_WALLPAPER), "Wallpaper")) }
        }
    }
}
