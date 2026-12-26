package app.strata.launcher.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.strata.launcher.ActPref
import app.strata.launcher.Actions
import app.strata.launcher.BoolPref
import app.strata.launcher.ChoicePref
import app.strata.launcher.ColorPref
import app.strata.launcher.Core
import app.strata.launcher.IconPacks
import app.strata.launcher.IntPref
import app.strata.launcher.Keys
import app.strata.launcher.MainActivity
import app.strata.launcher.Notes
import app.strata.launcher.Pref
import app.strata.launcher.Prefs
import app.strata.launcher.Rigs
import app.strata.launcher.SearchEngine
import app.strata.launcher.Shapes
import app.strata.launcher.TextPref

object StudioState { var tall by mutableStateOf(false); var query by mutableStateOf(""); var section by mutableStateOf("Start") }

/** Every setting, over a live view of the home screen. Built entirely from the registry in [Prefs]. */
@Composable
fun StudioSheet(first: String?) {
    val p = LocalPal.current
    var searching by remember { mutableStateOf(StudioState.query.isNotEmpty()) }
    LaunchedEffect(first) { if (first != null) StudioState.section = first }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (searching) Field(StudioState.query, "Search ${Prefs.all.size} settings", Modifier.weight(1f), size = 18) { StudioState.query = it }
            else Txt("Studio", Modifier.weight(1f), 22, weight = 650)
            IconBtn(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, if (searching) "Stop searching" else "Search settings") { searching = !searching; StudioState.query = "" }
            IconBtn(Icons.AutoMirrored.Rounded.Undo, "Undo", enabled = Core.canUndo) { Core.undo() }
            IconBtn(Icons.AutoMirrored.Rounded.Redo, "Redo", enabled = Core.canRedo) { Core.redo() }
            IconBtn(if (StudioState.tall) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore, if (StudioState.tall) "Show home screen" else "Full height") { StudioState.tall = !StudioState.tall }
        }
        if (!searching) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
            (listOf("Start") + Prefs.sections).forEach { s ->
                // Sections can also be opened from search, so bring the current tab into view.
                val seen = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                if (s == StudioState.section) LaunchedEffect(Unit) { seen.bringIntoView() }
                Box(Modifier.bringIntoViewRequester(seen)) { Chip(s, s == StudioState.section) { StudioState.section = s } }
            }
        }
        val q = StudioState.query
        val list = if (searching) (if (q.isBlank()) Prefs.all.filter { it.modified } else Prefs.all.map { it to maxOf(SearchEngine.score(q, it.title), SearchEngine.score(q, it.section) / 2, SearchEngine.score(q, it.desc) / 2) }.filter { it.second >= 200 }.sortedByDescending { it.second }.map { it.first })
        else Prefs.all.filter { it.section == StudioState.section && it.visible() }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 60.dp)) {
            if (searching && q.isBlank()) item { Txt(if (list.isEmpty()) "Type to search. Nothing has been changed from its default yet" else "Changed from default", Modifier.padding(vertical = 12.dp), color = p.dim, size = 13) }
            if (searching && q.isNotBlank() && list.isEmpty()) item { Txt("No setting matches “$q”", Modifier.padding(vertical = 16.dp), color = p.dim) }
            if (!searching && StudioState.section == "Start") item { StartSection() }
            list.forEachIndexed { i, s ->
                if (!searching && (i == 0 || list[i - 1].group != s.group)) item("g${s.group}$i") { Label(s.group) }
                item(s.key) { Column(Modifier.animateItem()) { if (searching) Txt("${s.section}, ${s.group}", Modifier.padding(top = 10.dp), 11, p.dim); PrefRow(s) } }
            }
        }
    }
}

@Composable
private fun Head(s: Pref<*>, value: String = "", trailing: @Composable () -> Unit = {}) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt(s.title, size = 15); if (s.desc.isNotEmpty()) Txt(s.desc, size = 12, color = p.dim) }
        if (s.modified) Ico(Icons.Rounded.Refresh, "Reset ${s.title}", Modifier.tap("Reset ${s.title}") { reset(s) }.padding(8.dp), 34.dp, p.dim)
        if (value.isNotEmpty()) Txt(value, size = 13, data = true, color = p.accent)
        trailing()
    }
}
private fun <T> reset(s: Pref<T>) = s.set(s.default)

@Composable
fun PrefRow(s: Pref<*>) = Column(Modifier.padding(vertical = 9.dp), Arrangement.spacedBy(6.dp)) {
    when (s) {
        is BoolPref -> Head(s) { Toggle(s.value, s.title) { v -> s.set(v); if (v && s === Prefs.sContacts) Ui.activity?.requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS), 6) } }
        is IntPref -> { Head(s, "${s.value}${s.unit}"); Ruler(s.value, s.range, s.title, default = s.default) { s.set(it) } }
        is ChoicePref -> { Head(s); if (s === Prefs.iconShape) ShapePicker() else if (s === Prefs.palette) PalettePicker() else if (s === Prefs.font) FontPicker() else Chips(s.options, s.value) { s.set(it) } }
        is ColorPref -> { Head(s); Swatches(s.value) { s.set(it) } }
        is ActPref -> Box(Modifier.tap(s.title) { Ui.open(Ui.Sheet.PickAction(s.title, s.value) { s.set(it) }) }) { Head(s, "") { Box(Modifier.panel(17.dp, LocalPal.current.raised, 1f).padding(12.dp, 7.dp)) { Txt(Actions.title(s.value), size = 13, lines = 1, color = if (s.value.isNone) LocalPal.current.dim else LocalPal.current.text) } } }
        is TextPref -> if (s === Prefs.iconPack) {
            Head(s)
            val packs = remember { IconPacks.installed() }
            if (packs.isEmpty()) Txt("No icon packs installed", size = 13, color = LocalPal.current.dim)
            else Chips(listOf("None") + packs.map { it.second }, packs.firstOrNull { it.first == s.value }?.second ?: "None") { n -> s.set(packs.firstOrNull { it.second == n }?.first ?: "") }
        } else { Head(s); BoxField(s.value, "") { s.set(it) } }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ShapePicker() {
    val p = LocalPal.current
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Shapes.names.forEach { n ->
            val on = Prefs.iconShape() == n
            Box(Modifier.size(44.dp).tap(n) { Prefs.iconShape.set(n) }, Alignment.Center) {
                if (n == "None") Txt("Off", size = 13, color = if (on) p.accent else p.dim, weight = 600)
                else Box(Modifier.size(38.dp).clip(remember(n) { Shapes.compose(n, 5f) }).background(if (on) p.accent else p.dim.copy(alpha = .5f)))
            }
        }
    }
}

@Composable
private fun PalettePicker() {
    val p = LocalPal.current
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        Prefs.palette.options.forEach { n ->
            if (n == "Wallpaper" && android.os.Build.VERSION.SDK_INT < 31) return@forEach
            val m = if (n == "Wallpaper") null else Minerals.pal(n, p.dark, Prefs.black(), 0); val on = Prefs.palette() == n
            Column(Modifier.width(70.dp).tap(n) { Prefs.palette.set(n) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                // A core sample: ground, surface, and a band of accent.
                Column(Modifier.size(56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(corner.coerceAtMost(18.dp))).background(m?.bg ?: p.raised)) {
                    Box(Modifier.fillMaxWidth().weight(1f)); Box(Modifier.fillMaxWidth().weight(.9f).background(m?.accent ?: p.dim)); Box(Modifier.fillMaxWidth().weight(.5f).background(m?.raised ?: p.line))
                }
                Txt(n, size = 11, color = if (on) p.accent else p.dim, weight = if (on) 700 else null, lines = 1)
            }
        }
    }
}

@Composable
private fun FontPicker() = Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
    val p = LocalPal.current
    Prefs.font.options.forEach { n ->
        val on = Prefs.font() == n
        Column(Modifier.panel(corner.coerceAtMost(16.dp), if (on) p.accent else p.raised, 1f).tap(n) { Prefs.font.set(n) }.padding(14.dp, 10.dp)) { Txt("Ag 48", size = 20, family = Fonts.get(n), color = if (on) p.onAccent else p.text); Txt(n, size = 11, color = if (on) p.onAccent else p.dim, lines = 1) }
    }
}

@Composable
private fun StartSection() {
    val c = LocalContext.current; val p = LocalPal.current
    val a = Ui.activity as? MainActivity
    Column {
        val need = Ui.homeResumed.let { buildList {
            if (!isDefault(c)) add(Triple("Make Strata the default", Icons.Rounded.Home) { requestDefault(c) })
            if (!Notes.granted(c)) add(Triple("Turn on badges and media", Icons.Rounded.Notifications) { Ui.ask(Ui.Grant.NOTES) })
            if (!Keys.on) add(Triple("Turn on lock and system gestures", Icons.Rounded.TouchApp) { Ui.ask(Ui.Grant.KEYS) })
        } }
        need.forEach { (t, i, f) -> Line(t, icon = i, onClick = f) }
        Label("Rigs")
        Txt("Complete starting points. Your apps, folders and widgets are kept and refitted to the new grid. Undo brings the old look back.", size = 12, color = p.dim)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), Arrangement.spacedBy(10.dp)) { Rigs.all.forEach { r -> Column(Modifier.width(170.dp).height(104.dp).panel(color = p.raised, alpha = 1f).tap(r.name) { Core.applyPrefs(r.prefs); Ui.toast("${r.name} applied", undo = true) }.padding(14.dp)) { Txt(r.name, size = 16, weight = 650); Txt(r.desc, size = 12, color = p.dim, lines = 3) } } }
        Label("More")
        Line("My looks", "Save this look, share it, or roll a new one", Icons.Rounded.Palette, onClick = { Ui.open(Ui.Sheet.Looks) })
        Line("Clean up", "Find apps you no longer use", Icons.Rounded.CleaningServices, onClick = { Ui.open(Ui.Sheet.Cleanup) })
        Line("Scenes", "Save whole setups and switch between them", Icons.Rounded.Layers, onClick = { Ui.open(Ui.Sheet.Scenes) })
        Line("Automation", "Run actions on a schedule, when charging, and more", Icons.Rounded.AutoAwesome, onClick = { Ui.open(Ui.Sheet.Rules) })
        Line("Macros", "Several actions from one gesture", ActionIcons.bolt, onClick = { Ui.open(Ui.Sheet.Macros) })
        Line("Drawn gestures", "Draw a letter to run anything", Icons.Rounded.Gesture, onClick = { Ui.open(Ui.Sheet.Drawings) })
        Line("Focus and limits", "Hold back distracting apps", Icons.Rounded.Timer, onClick = { Ui.open(Ui.Sheet.Focus) })
        Line("Wallpaper lab", "Generate one in your colours", Icons.Rounded.Wallpaper, onClick = { Ui.open(Ui.Sheet.Wallpaper) })
        Label("Share and back up")
        Line("Copy theme code", "Your look as a short text, without your apps", Icons.Rounded.ContentCopy, onClick = { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Strata theme", Core.themeCode())); Ui.toast("Theme code copied") })
        Line("Paste theme code", "", Icons.Rounded.ContentPaste, onClick = { Ui.open(Ui.Sheet.Prompt("Theme code", "strata1:…", "") { Ui.toast(if (Core.applyThemeCode(it)) "Theme applied" else "That is not a valid theme code", undo = true) }) })
        Line("Time machine", "Go back to how things were on another day", Icons.Rounded.History, onClick = { Ui.open(Ui.Sheet.Backups) })
        Line("Save a backup", "Everything, as one file", Icons.Rounded.Upload, onClick = { a?.exportBackup() })
        Line("Restore a backup", "", Icons.Rounded.Download, onClick = { a?.importBackup { Ui.toast(if (Core.importJson(it)) "Backup restored" else "That is not a Strata backup", undo = true) } })
        Line("Reset the look", "Every setting back to default. Your layout stays", Icons.Rounded.Refresh, onClick = { Core.applyPrefs(emptyMap()); Ui.toast("Look reset", undo = true) })
    }
}

/** First run: pick a rig, optionally become the default. */
@Composable
fun Onboarding() {
    val c = LocalContext.current; val p = LocalPal.current
    var pick by remember { mutableStateOf(Rigs.all[0]) }
    var bmp by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(Unit) { bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { app.strata.launcher.Contours.render(540, 1200, "Contours", 11, 0xFF171D23.toInt(), 0xFFE4D65B.toInt(), 55, 45) } }
    Box(Modifier.fillMaxSize().background(p.bg)) {
        bmp?.let { androidx.compose.foundation.Image(remember(it) { it.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alpha = .75f) }
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp)) {
            Txt("Strata", Modifier.padding(top = 36.dp), 52, weight = 700, height = 1f)
            Txt("Pick a starting point. Every part of it can be changed later.", Modifier.padding(top = 10.dp, bottom = 22.dp), 16, p.dim)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Rigs.all, { it.name }) { r ->
                    val on = r == pick
                    Row(Modifier.fillMaxWidth().panel(color = if (on) p.accent else p.surface, alpha = if (on) 1f else .92f).tap(r.name) { pick = r }.padding(16.dp, 13.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Txt(r.name, size = 17, weight = 650, color = if (on) p.onAccent else p.text); Txt(r.desc, size = 13, color = if (on) p.onAccent else p.dim) }
                        Box(Modifier.size(10.dp).background(if (on) p.onAccent else p.line, CircleShape))
                    }
                }
            }
            Btn("Start with ${pick.name}", Modifier.fillMaxWidth().padding(top = 14.dp), primary = true) { if (Core.apps.isNotEmpty()) { Core.finishOnboarding(pick); WallpaperLab.applyDefault(c); if (!isDefault(c)) Ui.ask(Ui.Grant.DEFAULT) } }
        }
    }
}
