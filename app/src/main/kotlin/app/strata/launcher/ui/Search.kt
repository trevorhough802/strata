package app.strata.launcher.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.strata.launcher.Act
import app.strata.launcher.Actions
import app.strata.launcher.AppInfo
import app.strata.launcher.Apps
import app.strata.launcher.Core
import app.strata.launcher.Device
import app.strata.launcher.Prefs
import app.strata.launcher.Quick
import app.strata.launcher.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Hit(val title: String, val sub: String, val icon: ImageVector, val app: AppInfo? = null, val run: () -> Unit)
private data class Group(val name: String, val hits: List<Hit>)

private val androidPages = listOf(
    "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "Display" to Settings.ACTION_DISPLAY_SETTINGS, "Sound" to Settings.ACTION_SOUND_SETTINGS,
    "Battery saver" to Settings.ACTION_BATTERY_SAVER_SETTINGS, "Storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "Location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Security" to Settings.ACTION_SECURITY_SETTINGS,
    "Accessibility" to Settings.ACTION_ACCESSIBILITY_SETTINGS, "Developer options" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "Date and time" to Settings.ACTION_DATE_SETTINGS, "Language" to Settings.ACTION_LOCALE_SETTINGS,
    "NFC" to Settings.ACTION_NFC_SETTINGS, "Airplane mode" to Settings.ACTION_AIRPLANE_MODE_SETTINGS, "About phone" to Settings.ACTION_DEVICE_INFO_SETTINGS, "All apps" to Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS, "Data usage" to Settings.ACTION_DATA_ROAMING_SETTINGS,
)

private fun onApp(verb: String, a: AppInfo, done: (() -> Unit) -> () -> Unit): Hit = when (verb) {
    "uninstall" -> Hit("Uninstall ${a.label}", "Android asks you to confirm", Icons.Rounded.Delete, a, done { uninstall(a) })
    "info" -> Hit("${a.label} app info", "Permissions, storage, force stop", Icons.Rounded.Settings, a, done { appInfo(a) })
    "hide" -> Hit("Hide ${a.label}", "From the drawer and search", Icons.Rounded.Settings, a, done { Core.setMeta(a.key) { it.copy(hidden = true) }; Ui.toast("${a.label} hidden", undo = true) })
    "lock" -> Hit("Lock ${a.label}", "Ask for your screen lock when opened from Strata", ActionIcons.lock, a, done { Core.setMeta(a.key) { it.copy(locked = true) }; Ui.toast("${a.label} locked", undo = true) })
    else -> Hit("Edit ${a.label}", "Icon, name, gestures and limits", Icons.Rounded.Tune, a, done { Ui.open(Ui.Sheet.EditApp(a.key)) })
}

/** Launch, compute, convert, configure or search the web from one field. In palette mode it lists commands only. */
@Composable
fun SearchView() {
    val c = LocalContext.current; val p = LocalPal.current
    val kb = LocalSoftwareKeyboardController.current
    var q by Ui::searchSeed
    val focus = remember { FocusRequester() }
    val palette = Ui.palette
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() }; kb?.show() }
    val done = { f: () -> Unit -> { if (!palette) Core.addRecent(q); Ui.search = false; f() } }
    fun commands(min: Int) = Actions.all.filter { it.id != "none" && it.arg.isEmpty() }.map { a -> a to maxOf(SearchEngine.score(q, a.title), if (a.words.split(" ").any { it.isNotEmpty() && it.startsWith(q.trim().lowercase()) }) 450 else 0) }
        .filter { it.second > min }.sortedByDescending { it.second }.map { (a, _) -> Hit(a.title, a.group, actionIcon(Act(a.id)), run = done { Actions.run(Act(a.id), c) }) }

    val contacts by produceState(emptyList<Device.Person>(), q) {
        value = if (palette || q.length < 2 || !Prefs.sContacts() || !Device.has(c, Manifest.permission.READ_CONTACTS)) emptyList() else { delay(120); withContext(Dispatchers.IO) { Device.contacts((Quick.parse(q) as? Quick.On)?.takeIf { it.verb == "call" }?.name ?: q) } }
    }
    val pool = Core.apps.filter { Prefs.sHidden() || Core.meta[it.key]?.hidden != true }
    val appHits = if (palette || !Prefs.sApps() || q.isBlank()) emptyList() else pool.map { a -> a to maxOf(SearchEngine.score(q, a.label), Core.meta[a.key]?.tags?.maxOfOrNull { SearchEngine.score(q, it) - 200 } ?: 0) }
        .filter { it.second > 0 }.sortedByDescending { (a, s) -> s + minOf(60, (Core.usage[a.key]?.count ?: 0) * 3) }.take(8).map { it.first }
    val shortcuts by produceState(emptyList<Pair<AppInfo, android.content.pm.ShortcutInfo>>(), q, pool) {
        value = if (palette || q.length < 2 || !Prefs.sShortcuts()) emptyList() else { delay(80); withContext(Dispatchers.IO) { pool.distinctBy { it.pkg }.flatMap { a -> Apps.shortcuts(a.pkg, a.user).map { a to it } }.filter { SearchEngine.score(q, it.second.shortLabel?.toString().orEmpty()) >= 500 }.take(4) } }
    }

    val typed = remember(q) { if (palette) null else Quick.parse(q) }
    // "hide maps" acts on an app, unless an app is really called that.
    val on = (typed as? Quick.On)?.takeIf { pool.none { a -> SearchEngine.score(q, a.label) >= 750 } }
    val cmd = typed.takeIf { it !is Quick.On }
    val verbs = if (on == null) emptyList() else if (on.verb == "call") contacts.filter { it.phone != null }.map { m -> Hit("Call ${m.name}", m.phone.orEmpty(), Icons.Rounded.Call, run = done { Actions.open(c, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", m.phone, null))) }) }
        .ifEmpty { if (Regex("[+*#\\d][\\d\\s()*#-]{2,}").matches(on.name)) listOf(Hit("Call ${on.name}", "", Icons.Rounded.Call, run = done { Actions.open(c, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", on.name, null))) })) else emptyList() }
    else Core.visibleApps().map { it to SearchEngine.score(on.name, it.label) }.filter { it.second >= 500 }.sortedByDescending { it.second }.take(3).map { (a, _) -> onApp(on.verb, a, done) }
    val groups = buildList {
        if (palette) return@buildList Actions.all.filter { it.id != "none" && it.arg.isEmpty() }.let { all ->
            if (q.isBlank()) all.groupBy { it.group }.forEach { (g, l) -> add(Group(g, l.map { a -> Hit(a.title, "", actionIcon(Act(a.id)), run = done { Actions.run(Act(a.id), c) }) })) } else add(Group("Commands", commands(0)))
            Unit
        }
        if (q.isBlank()) return@buildList
        if (verbs.isNotEmpty()) add(Group("Do it", verbs))
        cmd?.let { x -> val (t, d, f) = quick(x, c); add(Group(if (x is Quick.Answer) "Result" else "Do it", listOf(Hit(t, d, if (x is Quick.Answer) Icons.Rounded.Calculate else ActionIcons.bolt, run = if (x is Quick.Answer) f else done(f))))) }
        if (Prefs.sCalc()) SearchEngine.calc(q)?.let { r -> add(Group("Result", listOf(Hit(r, "Tap to copy", Icons.Rounded.Calculate) { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("result", r)); Ui.toast("Copied") }))) }
        if (Regex("^[+*#\\d][\\d\\s()*#-]{2,}$").matches(q.trim())) add(Group("Phone", listOf(Hit("Call ${q.trim()}", "", Icons.Rounded.Call, run = done { Actions.open(c, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", q.trim(), null))) }))))
        if (shortcuts.isNotEmpty()) add(Group("Shortcuts", shortcuts.map { (a, s) -> Hit(s.shortLabel.toString(), a.label, Icons.Rounded.Search, a, done { Actions.shortcut(s.`package`, s.id, s.userHandle, c) }) }))
        if (contacts.isNotEmpty() && on?.verb != "call") add(Group("Contacts", contacts.map { m -> Hit(m.name, m.phone.orEmpty(), Icons.Rounded.Person, run = done { Actions.open(c, Intent(Intent.ACTION_VIEW, m.lookup)) }) }))
        if (Prefs.sActions()) commands(290).take(3).takeIf { it.isNotEmpty() }?.let { add(Group("Actions", it)) }
        if (Prefs.sSettings()) {
            val own = Prefs.all.map { it to SearchEngine.score(q, it.title) }.filter { it.second >= 500 }.sortedByDescending { it.second }.take(3).map { (s, _) -> Hit(s.title, "Studio, ${s.section}", Icons.Rounded.Tune, run = done { StudioState.query = s.title; Ui.open(Ui.Sheet.Studio(s.section)) }) }
            val sys = androidPages.filter { SearchEngine.score(q, it.first) >= 500 }.take(3).map { (t, a) -> Hit(t, "Android settings", Icons.Rounded.Settings, run = done { Actions.open(c, Intent(a)) }) }
            if (own.isNotEmpty() || sys.isNotEmpty()) add(Group("Settings", own + sys))
        }
        val (name, _, text) = SearchEngine.web(q, Prefs.engine())
        add(Group("Web", listOf(Hit("Search for “$text”", name, Icons.Rounded.Public, run = done { Actions.webSearch(c, q) }))))
    }
    fun openFirst() {
        if (!Prefs.sEnter()) return
        val calc = !palette && q.isNotBlank() && Prefs.sCalc() && SearchEngine.calc(q) != null
        if (cmd == null && verbs.isEmpty() && !calc && appHits.isNotEmpty()) { Core.addRecent(q); Ui.search = false; Actions.launch(appHits[0], c) } else groups.firstOrNull()?.hits?.firstOrNull()?.run?.invoke()
    }

    Column(Modifier.fillMaxSize().background(p.bg.copy(alpha = if (Ui.drawer.value > 0f) 1f else .78f)).systemBarsPadding().keyboardPadding().padding(horizontal = 16.dp)) {
        Field(q, if (palette) "Run a command" else "Search or calculate", Modifier.padding(top = 10.dp).fillMaxWidth().panel(corner.coerceAtMost(28.dp), p.raised, .95f).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).focusRequester(focus), size = 19, action = ImeAction.Go, onAction = ::openFirst,
            leading = { Ico(if (palette) ActionIcons.bolt else Icons.Rounded.Search, null, tint = p.accent) }, trailing = { IconBtn(Icons.Rounded.Close, "Close search") { if (q.isEmpty()) Ui.search = false else q = "" } }) { q = it }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 24.dp)) {
            if (q.isBlank() && !palette) {
                val s = Core.suggestions(10).ifEmpty { Core.visibleApps().take(5) }
                Cells(s, "Likely now")
                if (Core.recentSearches.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Label("Recent"); Txt("Clear", Modifier.tap("Clear recent searches") { Core.clearRecent() }.padding(10.dp), 13, p.dim) }
                    Core.recentSearches.forEach { r -> Line(r, icon = Icons.Rounded.History, onClick = { q = r }) }
                }
            }
            if (appHits.isNotEmpty()) Cells(appHits, "Apps")
            groups.forEach { g ->
                Label(g.name)
                g.hits.forEach { h ->
                    Row(Modifier.fillMaxWidth().tap(h.title, onClick = h.run).padding(vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        if (h.app != null) AppIcon(h.app, 38.dp) else Box(Modifier.size(38.dp).background(p.raised, CircleShape), Alignment.Center) { Ico(h.icon, null, size = 19.dp, tint = p.accent) }
                        Column(Modifier.weight(1f)) { Txt(h.title, size = if (g.name == "Result") 26 else 16, weight = if (g.name == "Result") 600 else null, lines = 2); if (h.sub.isNotEmpty()) Txt(h.sub, size = 12, color = p.dim, lines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cells(apps: List<AppInfo>, title: String) {
    Label(title)
    val cols = if (textOnly) 2 else 5
    apps.chunked(cols).forEach { r -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { r.forEach { a -> AppTouch(a, Modifier.weight(1f)) { AppCell(a, 52.dp, true) } }; if (r.size < cols) Box(Modifier.weight((cols - r.size).toFloat())) } }
}
