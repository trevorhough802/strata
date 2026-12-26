package app.strata.launcher

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.AtomicFile
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.strata.launcher.ui.Ui
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Calendar
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import kotlin.math.exp

class App : Application() {
    override fun onCreate() { super.onCreate(); Core.init(this) }
}

/** All launcher state and every operation that changes it. UI reads the snapshot state here directly. */
object Core {
    lateinit var app: Application
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    var layout by mutableStateOf(Layout()); private set
    var apps by mutableStateOf<List<AppInfo>>(emptyList()); private set
    var meta by mutableStateOf<Map<String, AppMeta>>(emptyMap()); private set
    var usage by mutableStateOf<Map<String, Usage>>(emptyMap()); private set
    var scenes by mutableStateOf<List<Scene>>(emptyList()); private set
    var activeScene by mutableStateOf(""); private set
    var rules by mutableStateOf<List<Rule>>(emptyList()); private set
    var recentSearches by mutableStateOf<List<String>>(emptyList()); private set
    var onboarded by mutableStateOf(false); private set
    var macros by mutableStateOf<List<Macro>>(emptyList()); private set
    var drawn by mutableStateOf<List<Drawn>>(emptyList()); private set
    var focusUntil by mutableStateOf(0L); private set
    var looks by mutableStateOf<List<Look>>(emptyList()); private set
    /** Bumped every minute and when the clock changes. */
    var minute by mutableStateOf(System.currentTimeMillis()); private set
    var battery by mutableStateOf(Battery()); private set
    var appIndex: Map<String, AppInfo> = emptyMap(); private set

    data class Battery(val level: Int = 100, val charging: Boolean = false, val temp: Float = 0f)

    private lateinit var file: AtomicFile
    private var saveJob: Job? = null
    private var ready = false

    fun init(a: Application) {
        app = a
        file = AtomicFile(File(a.filesDir, "strata.json"))
        val saved = runCatching { json.decodeFromString(SaveFile.serializer(), file.readFully().decodeToString()) }.getOrElse {
            // Keep an unreadable file so a bad write never silently destroys someone's setup.
            if (file.baseFile.exists()) runCatching { file.baseFile.copyTo(File(a.filesDir, "strata.corrupt.json"), true) }
            SaveFile()
        }
        apply(saved)
        ready = true
        Apps.init(a) { reloadApps() }
        reloadApps()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(Intent.ACTION_USER_PRESENT); addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
        }
        a.registerReceiver(object : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = system(i) }, f)
        watchWifi()
    }

    internal fun apply(s: SaveFile) {
        Prefs.restore(s.prefs)
        layout = s.layout; meta = s.meta; usage = s.usage; scenes = s.scenes; activeScene = s.activeScene
        rules = s.rules; recentSearches = s.recentSearches; onboarded = s.onboarded
        macros = s.macros; drawn = s.drawn; focusUntil = s.focusUntil; looks = s.looks; armFocus()
    }

    private fun reloadApps() {
        scope.launch {
            show(withContext(Dispatchers.IO) { LiveIcons.find(); Apps.load() })
            Apps.syncPins(layout)
        }
    }
    internal fun show(l: List<AppInfo>) { appIndex = l.associateBy { it.key }; apps = l }

    // ------------------------------------------------------------ persistence

    fun saveFile() = SaveFile(1, Prefs.snapshot(), layout, meta, usage, scenes, activeScene, rules, recentSearches, onboarded, macros, drawn, focusUntil, looks)

    fun changed() {
        if (!ready) return
        saveJob?.cancel()
        saveJob = scope.launch { delay(400); val s = saveFile(); withContext(Dispatchers.IO) { write(s) } }
    }
    /** Called when the launcher leaves the screen, so nothing is lost if the process is killed. */
    fun flush() { if (saveJob?.isActive == true) { saveJob?.cancel(); write(saveFile()) } }

    @Synchronized private fun write(s: SaveFile) {
        Backups.daily(file.baseFile)
        val out = file.startWrite()
        try { out.write(json.encodeToString(SaveFile.serializer(), s).encodeToByteArray()); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out) }
    }

    fun exportJson() = json.encodeToString(SaveFile.serializer(), saveFile())
    fun importJson(text: String): Boolean = runCatching { json.decodeFromString(SaveFile.serializer(), text) }.getOrNull()?.let {
        checkpoint(); apply(it.copy(onboarded = true)); changed(); true
    } ?: false

    /** Look only, compressed small enough to paste into a chat. */
    fun themeCode(m: Map<String, String> = Prefs.snapshot()): String {
        val raw = json.encodeToString(kotlinx.serialization.serializer<Map<String, String>>(), m.filterKeys { !it.startsWith("privacy.") }).encodeToByteArray()
        val bytes = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o).use { it.write(raw) } }.toByteArray()
        return "strata1:" + Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
    fun applyThemeCode(code: String): Boolean = runCatching {
        val b = Base64.decode(code.trim().removePrefix("strata1:"), Base64.URL_SAFE)
        // Bounded read: codes come from strangers.
        val text = InflaterInputStream(b.inputStream()).use { s -> val buf = ByteArray(65536); var n = 0; while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r < 0) break; n += r }; String(buf, 0, n) }
        val m = json.decodeFromString(kotlinx.serialization.serializer<Map<String, String>>(), text)
        applyPrefs(m)
    }.isSuccess

    /** Replace every setting except privacy ones, then refit the layout. */
    fun applyPrefs(m: Map<String, String>) {
        checkpoint()
        val keep = Prefs.snapshot().filterKeys { it.startsWith("privacy.") }
        Prefs.restore(m.filterKeys { !it.startsWith("privacy.") } + keep)
        refit(); changed()
    }

    // ------------------------------------------------------------ looks

    fun saveLook(name: String) { looks = looks + Look(newId().toString(), name, Looks.of(Prefs.snapshot())); changed() }
    fun deleteLook(id: String) { looks = looks.filter { it.id != id }; changed() }
    /** Only appearance changes; gestures, search and everything else stay as they are. */
    fun applyLook(m: Map<String, String>) {
        checkpoint()
        Prefs.restore(Prefs.snapshot().filterKeys { !Looks.isLook(it) } + Looks.of(m))
        refit(); changed()
    }

    // ------------------------------------------------------------ undo

    private data class Snap(val prefs: Map<String, String>, val layout: Layout, val meta: Map<String, AppMeta>)
    private val undo = ArrayDeque<Snap>(); private val redo = ArrayDeque<Snap>()
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private var lastPref = ""; private var lastPrefAt = 0L

    private fun snap() = Snap(Prefs.snapshot(), layout, meta)
    fun checkpoint() {
        if (!ready) return
        undo.addLast(snap()); if (undo.size > 60) undo.removeFirst()
        redo.clear(); canUndo = true; canRedo = false; lastPref = ""
    }
    /** Dragging a slider is one undo step, not a hundred. */
    fun recordPref(key: String) {
        val now = System.currentTimeMillis()
        if (key != lastPref || now - lastPrefAt > 1500) checkpoint()
        lastPref = key; lastPrefAt = now
    }
    private fun restore(s: Snap) { Prefs.restore(s.prefs); layout = s.layout; meta = s.meta; changed() }
    fun undo(): Boolean { val s = undo.removeLastOrNull() ?: return false; redo.addLast(snap()); restore(s); canUndo = undo.isNotEmpty(); canRedo = true; return true }
    fun redo(): Boolean { val s = redo.removeLastOrNull() ?: return false; undo.addLast(snap()); restore(s); canRedo = redo.isNotEmpty(); canUndo = true; return true }

    // ------------------------------------------------------------ layout

    private var idSeq = System.currentTimeMillis()
    fun newId() = ++idSeq
    val cols get() = Prefs.cols.value
    val rows get() = Prefs.rows.value

    fun commit(l: Layout) {
        if (l == layout) return
        checkpoint()
        layout = tidy(l)
        Apps.syncPins(layout); changed()
    }
    private fun tidy(l: Layout): Layout = l.copy(
        pages = l.pages.map { p -> val i = p.items.map(::dissolve); p.copy(items = if (Prefs.arrange()) GridOps.compact(i, cols, rows) else i) }.ifEmpty { listOf(Page(newId())) },
        dock = l.dock.map { p -> p.copy(items = GridOps.centreRow(p.items.map(::dissolve))) },
    )
    /** A folder with one app left becomes that app. */
    private fun dissolve(i: Item) = if (i.kind == Kind.FOLDER && i.smart.isEmpty() && i.apps.size == 1) i.copy(kind = Kind.APP, app = i.apps[0], apps = emptyList(), title = "") else i

    fun edit(id: Long, f: (Item) -> Item) = commit(layout.update(id, f))
    fun remove(id: Long) = commit(layout.remove(id))

    fun refit() {
        val p = GridOps.refit(layout.pages, cols, rows, ::newId)
        if (p != layout.pages) { layout = tidy(layout.copy(pages = p)); changed() }
    }

    /** Add to [preferred] page, or the first with room, or a new one. Returns the page index used. */
    fun add(item: Item, preferred: Int = 0): Int {
        val pages = layout.pages.toMutableList()
        val fitted = item.copy(w = item.w.coerceAtMost(cols), h = item.h.coerceAtMost(rows))
        val order = listOf(preferred.coerceIn(pages.indices)) + pages.indices
        val idx = order.firstOrNull { GridOps.firstFree(pages[it].items, fitted.w, fitted.h, cols, rows) != null } ?: run { pages += Page(newId()); pages.lastIndex }
        val (x, y) = GridOps.firstFree(pages[idx].items, fitted.w, fitted.h, cols, rows)!!
        pages[idx] = pages[idx].copy(items = pages[idx].items + fitted.copy(x = x, y = y))
        commit(layout.copy(pages = pages))
        return idx
    }
    fun appItem(key: String) = Item(newId(), Kind.APP, app = key)

    fun setMeta(key: String, f: (AppMeta) -> AppMeta) {
        checkpoint()
        val m = f(meta[key] ?: AppMeta())
        meta = if (m == AppMeta()) meta - key else meta + (key to m)
        changed()
    }

    /** The same change to many apps as one undo step. */
    fun setMetas(keys: List<String>, f: (String, AppMeta) -> AppMeta) {
        checkpoint()
        val m = meta.toMutableMap()
        keys.forEach { k -> val n = f(k, m[k] ?: AppMeta()); if (n == AppMeta()) m.remove(k) else m[k] = n }
        meta = m; changed()
    }

    fun folderApps(i: Item): List<AppInfo> = when {
        i.smart.isEmpty() -> i.apps.mapNotNull { appIndex[it] }
        i.smart == "recent" -> visibleApps().sortedByDescending { usage[it.key]?.last ?: 0 }.take(12)
        i.smart == "most" -> visibleApps().sortedByDescending { usage[it.key]?.count ?: 0 }.take(12)
        i.smart == "new" -> visibleApps().sortedByDescending { it.installed }.take(12)
        i.smart.startsWith("cat:") -> visibleApps().filter { it.cat == i.smart.drop(4) }
        i.smart.startsWith("tag:") -> visibleApps().filter { i.smart.drop(4) in (meta[it.key]?.tags ?: emptyList()) }
        else -> emptyList()
    }
    fun visibleApps() = apps.filter { meta[it.key]?.hidden != true }
    fun hiddenApps() = apps.filter { meta[it.key]?.hidden == true }
    fun tags() = meta.values.flatMap { it.tags }.distinct().sorted()

    // ------------------------------------------------------------ usage

    fun recordLaunch(key: String) {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val u = usage[key] ?: Usage()
        usage = usage + (key to Usage(u.count + 1, System.currentTimeMillis(), u.hours.mapIndexed { i, n -> if (i == h) n + 1 else n }))
        changed()
        appOpened(key)
    }
    fun suggestions(n: Int): List<AppInfo> {
        val now = System.currentTimeMillis(); val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return visibleApps().map { it to (usage[it.key]?.let { u -> suggestScore(u, h, now) } ?: 0.0) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(n)
    }
    /** Use around this hour counts most; a two-week decay lets old habits fade. */
    fun suggestScore(u: Usage, hour: Int, now: Long): Double {
        val near = u.hours[hour] * 2.0 + u.hours[(hour + 1) % 24] + u.hours[(hour + 23) % 24]
        return (near * 3 + u.count * .3) * exp(-(now - u.last) / (14 * 86400000.0))
    }

    fun addRecent(q: String) { if (Prefs.sRecent() && q.isNotBlank()) { recentSearches = (listOf(q.trim()) + recentSearches).distinct().take(8); changed() } }
    fun clearRecent() { recentSearches = emptyList(); changed() }

    // ------------------------------------------------------------ macros, drawn gestures, focus

    fun saveMacros(l: List<Macro>) { macros = l; changed() }
    fun saveDrawn(l: List<Drawn>) { drawn = l; changed() }

    /** [minute] is read so screens showing this refresh as time passes. */
    val focusLeft: Int get() = ((focusUntil - maxOf(minute, System.currentTimeMillis())) / 60000.0).let { kotlin.math.ceil(it).toInt() }.coerceAtLeast(0)
    val focusing get() = focusLeft > 0
    fun heldBack(key: String) = focusing && meta[key]?.distracting == true
    private var focusJob: Job? = null
    fun startFocus(minutes: Int) { focusUntil = System.currentTimeMillis() + minutes.coerceIn(1, 1440) * 60000L; armFocus(); changed() }
    fun endFocus() { focusUntil = 0; focusJob?.cancel(); changed() }
    private fun armFocus() {
        focusJob?.cancel()
        val wait = focusUntil - System.currentTimeMillis()
        if (wait > 0) focusJob = scope.launch { delay(wait); focusUntil = 0; changed(); Ui.toast("Focus session finished"); Ui.haptic(true) }
    }

    /** Adds to the first checklist, making one on the home screen if there is none. */
    fun addTodo(text: String) {
        val i = layout.allItems().firstOrNull { it.builtin == "checklist" }
        if (i == null) add(Item(newId(), Kind.BUILTIN, w = 4, h = 3, builtin = "checklist", opts = mapOf("items" to "[ ] $text")))
        else edit(i.id) { it.copy(opts = it.opts + ("items" to listOf(it.opts["items"].orEmpty(), "[ ] $text").filter { l -> l.isNotBlank() }.joinToString("\n"))) }
    }
    fun addNote(text: String) {
        val i = layout.allItems().firstOrNull { it.builtin == "note" }
        if (i == null) add(Item(newId(), Kind.BUILTIN, w = 3, h = 2, builtin = "note", opts = mapOf("text" to text)))
        else edit(i.id) { it.copy(opts = it.opts + ("text" to listOf(it.opts["text"].orEmpty(), text).filter { l -> l.isNotBlank() }.joinToString("\n"))) }
    }
    /** Not an undo step: it only records what each widget already is. */
    fun nameWidgets(provider: (Int) -> String?) {
        fun fix(l: Layout): Layout { fun one(i: Item): Item = if (i.kind == Kind.STACK) i.copy(stack = i.stack.map(::one)) else if (i.kind == Kind.WIDGET && i.provider.isEmpty()) (provider(i.widgetId)?.let { i.copy(provider = it) } ?: i) else i
            return l.map(::one) }
        val l = fix(layout); val s = scenes.map { it.copy(layout = fix(it.layout)) }
        if (l != layout || s != scenes) { layout = l; scenes = s; changed() }
    }

    // ------------------------------------------------------------ scenes

    fun saveScene(name: String) {
        val s = Scene(newId().toString(), name, Prefs.snapshot(), layout)
        scenes = scenes + s; activeScene = s.id; changed()
    }
    fun updateScene(id: String) { scenes = scenes.map { if (it.id == id) it.copy(prefs = Prefs.snapshot(), layout = layout) else it }; activeScene = id; changed() }
    fun deleteScene(id: String) { scenes = scenes.filter { it.id != id }; if (activeScene == id) activeScene = ""; changed() }
    fun switchScene(id: String): Boolean {
        val s = scenes.firstOrNull { it.id == id || it.name.equals(id, true) } ?: return false
        checkpoint()
        // Whatever you changed since switching in stays with the scene you are leaving.
        scenes = scenes.map { if (it.id == activeScene) it.copy(prefs = Prefs.snapshot(), layout = layout) else it }
        val privacy = Prefs.snapshot().filterKeys { it.startsWith("privacy.") }
        Prefs.restore(s.prefs.filterKeys { !it.startsWith("privacy.") } + privacy); layout = s.layout; activeScene = s.id; changed()
        return true
    }
    fun nextScene() { if (scenes.isNotEmpty()) switchScene(scenes[(scenes.indexOfFirst { it.id == activeScene } + 1) % scenes.size].id) }

    // ------------------------------------------------------------ rules

    fun saveRules(r: List<Rule>) { rules = r; changed() }

    private var lastBattery = -1
    private fun system(i: Intent) {
        when (i.action) {
            Intent.ACTION_BATTERY_CHANGED -> {
                val l = i.getIntExtra("level", 100) * 100 / i.getIntExtra("scale", 100).coerceAtLeast(1)
                battery = Battery(l, i.getIntExtra("plugged", 0) != 0, i.getIntExtra("temperature", 0) / 10f)
                if (lastBattery >= 0 && l < lastBattery) fire("battery") { r -> val t = r.arg.toIntOrNull() ?: 20; l <= t && lastBattery > t }
                if (lastBattery >= 0 && l > lastBattery) fire("battery_up") { r -> val t = r.arg.toIntOrNull() ?: 80; l >= t && lastBattery < t }
                lastBattery = l
            }
            Intent.ACTION_POWER_CONNECTED -> fire("charging")
            Intent.ACTION_POWER_DISCONNECTED -> fire("unplugged")
            Intent.ACTION_USER_PRESENT -> fire("unlock")
            android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> fire(if (app.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode) "saver" else "saver_off")
            // Sticky: the first delivery describes the current state rather than a change.
            Intent.ACTION_HEADSET_PLUG -> if (minuteStarted) fire(if (i.getIntExtra("state", 0) == 1) "headphones" else "headphones_off")
            "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED" -> when (i.getIntExtra("android.bluetooth.profile.extra.STATE", -1)) { 2 -> fire("headphones"); 0 -> fire("headphones_off") }
            else -> {
                minuteStarted = true
                minute = System.currentTimeMillis()
                val c = Calendar.getInstance()
                fire("time") { r -> timeMatches(r, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1) }
            }
        }
    }
    private var minuteStarted = false
    fun timeMatches(r: Rule, h: Int, m: Int, day: Int) = r.arg == "%02d:%02d".format(java.util.Locale.US, h, m) && day in r.days
    private fun fire(trigger: String, test: (Rule) -> Boolean = { true }) {
        val c = Calendar.getInstance(); val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); val day = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
        rules.filter { it.enabled && it.trigger == trigger && test(it) && (trigger == "time" || inWindow(it, now, day)) }.forEach { Actions.run(it.act, app) }
    }
    private fun minutes(s: String) = s.split(":").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }?.let { it[0] * 60 + it[1] }
    /** A window that passes midnight belongs to the day it started on. */
    fun inWindow(r: Rule, now: Int, day: Int): Boolean {
        val a = minutes(r.from) ?: return true; val b = minutes(r.to) ?: return true
        val before = (day + 5) % 7 + 1
        return if (a < b) now in a until b && day in r.days else (now >= a && day in r.days) || (now < b && before in r.days)
    }

    private val openedAt = HashMap<Long, Long>()
    /** Rules that open apps could set each other off for ever, so each one rests after running. */
    private fun appOpened(key: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        fire("app") { r -> (r.arg == key && r.act != Act("app", key) && now - (openedAt[r.id] ?: -60000) > 15000).also { if (it) openedAt[r.id] = now } }
    }

    private var wifi = false
    /** Only whether there is Wi-Fi. Its name would need location access. */
    private fun watchWifi() = runCatching {
        val m = app.getSystemService(android.net.ConnectivityManager::class.java) ?: return@runCatching
        fun on(n: android.net.Network?) = m.getNetworkCapabilities(n)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        wifi = on(m.activeNetwork)
        fun set(v: Boolean) { scope.launch { if (v != wifi) { wifi = v; fire(if (v) "wifi" else "wifi_off") } } }
        m.registerNetworkCallback(android.net.NetworkRequest.Builder().addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI).build(), object : android.net.ConnectivityManager.NetworkCallback() {
            private val seen = java.util.Collections.synchronizedSet(HashSet<android.net.Network>())
            override fun onAvailable(n: android.net.Network) { seen += n; set(true) }
            override fun onLost(n: android.net.Network) { seen -= n; set(seen.isNotEmpty()) }
        })
    }

    // ------------------------------------------------------------ first run

    fun finishOnboarding(rig: Rig) {
        if (rig.prefs.isNotEmpty()) applyPrefs(rig.prefs)
        layout = starter(rig)
        onboarded = true
        Apps.syncPins(layout); changed()
    }

    private fun starter(rig: Rig): Layout {
        val pm = app.packageManager
        fun find(i: Intent) = pm.resolveActivity(i, 0)?.activityInfo?.packageName?.let { p -> apps.firstOrNull { it.pkg == p && !it.work } }
        fun cat(c: String) = find(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, c))
        val dockApps = listOfNotNull(
            find(Intent(Intent.ACTION_DIAL)), cat(Intent.CATEGORY_APP_MESSAGING), cat(Intent.CATEGORY_APP_BROWSER), cat(Intent.CATEGORY_APP_EMAIL),
            find(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)), cat(Intent.CATEGORY_APP_MUSIC), cat(Intent.CATEGORY_APP_GALLERY),
        ).distinct().take(Prefs.dockCount())
        val rest = apps.filter { it !in dockApps && !it.work }
        val c = cols; val r = rows
        val home = mutableListOf<Item>()
        if (rig.name == "Slate") {
            home += Item(newId(), Kind.BUILTIN, 0, 0, c, 2, builtin = "clock", opts = mapOf("face" to "Digital", "align" to "Left"))
            (dockApps + rest).take(5).forEachIndexed { i, a -> home += Item(newId(), Kind.APP, 0, 3 + i, app = a.key) }
        } else {
            home += Item(newId(), Kind.BUILTIN, 0, 0, c, 2, builtin = "clock", opts = mapOf("face" to if (rig.name == "Strata" || rig.name == "Dense") "Strata" else "Digital"))
            val half = (c / 2).coerceAtLeast(2)
            home += Item(newId(), Kind.BUILTIN, 0, 2, c - half, 2, builtin = "battery")
            home += Item(newId(), Kind.BUILTIN, c - half, 2, half, 2, builtin = "month")
            val room = (r - 4) * c - 1
            rest.take(room.coerceAtMost(c * 2 - 1)).forEach { a -> GridOps.firstFree(home, 1, 1, c, r)?.let { (x, y) -> home += Item(newId(), Kind.APP, x, y, app = a.key) } }
            val busy = rest.groupBy { it.cat }.filter { it.key != "Other" }.maxByOrNull { it.value.size }?.key
            if (busy != null) GridOps.firstFree(home, 1, 1, c, r)?.let { (x, y) -> home += Item(newId(), Kind.FOLDER, x, y, title = busy, smart = "cat:$busy") }
        }
        return Layout(
            listOf(Page(newId(), home)),
            List(Prefs.dockPages()) { p -> Page(newId(), if (p == 0) dockApps.mapIndexed { i, a -> Item(newId(), Kind.APP, i, 0, app = a.key) } else emptyList()) },
            listOf(
                Item(newId(), Kind.BUILTIN, w = 4, h = 2, builtin = "suggest"), Item(newId(), Kind.BUILTIN, w = 4, h = 2, builtin = "media"),
                Item(newId(), Kind.BUILTIN, w = 2, h = 2, builtin = "system"), Item(newId(), Kind.BUILTIN, w = 2, h = 2, builtin = "year"),
                Item(newId(), Kind.BUILTIN, w = 4, h = 3, builtin = "note"),
            ),
        )
    }
}
