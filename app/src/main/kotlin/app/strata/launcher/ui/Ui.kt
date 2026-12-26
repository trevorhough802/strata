package app.strata.launcher.ui

import android.app.Activity
import android.graphics.Rect as ARect
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.strata.launcher.AppInfo
import app.strata.launcher.Core
import app.strata.launcher.Item
import app.strata.launcher.Prefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Transient interface state: what is open, what is being dragged, where things are on screen. */
object Ui {
    sealed interface Sheet {
        data class Studio(val section: String? = null) : Sheet
        data object Widgets : Sheet
        data object Scenes : Sheet
        data object Rules : Sheet
        data object Wallpaper : Sheet
        data object Control : Sheet
        data object Macros : Sheet
        data class EditMacro(val id: String) : Sheet
        data object Drawings : Sheet
        data object Focus : Sheet
        data object Backups : Sheet
        data object Looks : Sheet
        data object Cleanup : Sheet
        data object Hidden : Sheet
        data class EditApp(val key: String) : Sheet
        data class EditItem(val id: Long) : Sheet
        data class PickIcon(val key: String) : Sheet
        data class PickAction(val title: String, val current: app.strata.launcher.Act, val steps: Boolean = false, val onPick: (app.strata.launcher.Act) -> Unit) : Sheet
        data class PickApps(val title: String, val selected: List<String>, val single: Boolean, val all: Boolean = false, val onPick: (List<String>) -> Unit) : Sheet
        data class Prompt(val title: String, val hint: String, val initial: String, val multiline: Boolean = false, val onDone: (String) -> Unit) : Sheet
        data class PickColor(val title: String, val current: Int, val onPick: (Int) -> Unit) : Sheet
    }
    enum class Grant { KEYS, NOTES, DEFAULT, USAGE, WRITE }
    data class Pause(val app: AppInfo, val seconds: Int, val note: String? = null, val open: () -> Unit)
    data class Menu(val item: Item?, val app: AppInfo?, val anchor: Rect, val onHome: Boolean)

    var view: View? = null
    var activity: Activity? = null
    var dark by mutableStateOf(true)
    var torch by mutableStateOf(false)
    /** The wallpaper is bright enough that things drawn straight on it should be dark. */
    var wallLight by mutableStateOf(false)
    val onWall get() = if (wallLight) androidx.compose.ui.graphics.Color(0xFF14181C) else androidx.compose.ui.graphics.Color.White

    /** Lives with the composition, so animations have a frame clock. Set by Root. */
    var scope: kotlinx.coroutines.CoroutineScope = Core.scope

    /** 0 closed, 1 open. Follows the finger. */
    val drawer = Animatable(0f)
    var search by mutableStateOf(false)
    var palette by mutableStateOf(false)
    var searchSeed by mutableStateOf("")
    var editing by mutableStateOf(false)
    var overview by mutableStateOf(false)
    val selected = mutableStateListOf<Long>()
    var folder by mutableStateOf<Long?>(null)
    var folderAnchor by mutableStateOf(Rect.Zero)
    val sheets = mutableStateListOf<Sheet>()
    var menu by mutableStateOf<Menu?>(null)
    var resize by mutableStateOf<Long?>(null)
    /** The gesture pad. Holds what to do with the next line drawn. */
    var pad by mutableStateOf<((List<Float>) -> Unit)?>(null)
    /** Centre of the open radial menu. */
    var pie by mutableStateOf<Offset?>(null)
    /** Letter chosen on the edge strip, whose apps are showing. */
    var letter by mutableStateOf<Char?>(null)
    var pause by mutableStateOf<Pause?>(null)
    var grant by mutableStateOf<Grant?>(null)
    var hiddenUnlocked by mutableStateOf(false)
    var toastText by mutableStateOf<String?>(null)
    var homeResumed by mutableIntStateOf(0)

    /** Set by the pager; page index counts only real home pages. */
    var goTo: (Int) -> Unit = {}
    var goToday: () -> Unit = {}
    var homePage by mutableIntStateOf(0)

    var unlocker: (String, () -> Unit) -> Unit = { _, f -> f() }
    fun unlock(why: String, then: () -> Unit) = unlocker(why, then)

    private var toastJob: Job? = null
    var toastUndo by mutableStateOf(false)
    fun toast(s: String, undo: Boolean = false) { toastText = s; toastUndo = undo; toastJob?.cancel(); toastJob = Core.scope.launch { delay(if (undo) 4500 else 2200); toastText = null } }
    fun ask(g: Grant) { grant = g }

    fun open(s: Sheet) {
        menu = null
        if (s is Sheet.Studio && Prefs.lockStudio()) unlock("Open Studio") { sheets += s } else sheets += s
    }
    fun closeSheet() { sheets.removeLastOrNull() }

    fun openDrawer() { scope.launch { drawer.animateTo(1f, Motion.panel()) } }
    fun closeDrawer() { scope.launch { drawer.animateTo(0f, Motion.panel()) } }
    fun openSearch(seed: String = "") { searchSeed = seed; palette = false; search = true }

    fun typed(c: Int): Boolean = when {
        c > 32 && !busy && Core.onboarded -> { openSearch(c.toChar().toString()); true }
        // Keys that arrive before the search field is ready still count.
        c >= 32 && search && sheets.isEmpty() -> { searchSeed += c.toChar(); true }
        else -> false
    }

    val busy get() = drawer.value > 0f || search || folder != null || sheets.isNotEmpty() || menu != null || resize != null || overview || pad != null || pie != null || letter != null

    /** Closes the topmost thing. False when there was nothing to close. */
    fun back(): Boolean {
        when {
            pause != null -> pause = null
            pad != null -> pad = null
            pie != null -> pie = null
            letter != null -> letter = null
            grant != null -> grant = null
            menu != null -> menu = null
            resize != null -> resize = null
            sheets.isNotEmpty() -> closeSheet()
            search -> search = false
            folder != null -> folder = null
            drawer.targetValue > 0f -> closeDrawer()
            overview -> overview = false
            selected.isNotEmpty() -> selected.clear()
            editing -> editing = false
            else -> return false
        }
        return true
    }
    fun closeAll() {
        menu = null; resize = null; sheets.clear(); search = false; folder = null; overview = false; editing = false; selected.clear(); pause = null; pad = null; pie = null; letter = null; grant = null
        hiddenUnlocked = false
        if (drawer.value > 0f) closeDrawer()
    }
    fun launched() {
        menu = null; search = false; letter = null
        if (Prefs.folderClose()) folder = null
        if (Prefs.drawerClose()) scope.launch { delay(350); drawer.snapTo(0f) }
    }

    /** Launcher-side half of [app.strata.launcher.Actions.run]. */
    fun perform(id: String) {
        when (id) {
            "drawer" -> openDrawer()
            "pie" -> { haptic(true); pie = pointer }
            "looks" -> open(Sheet.Looks)
            "cleanup" -> open(Sheet.Cleanup)
            "search" -> openSearch()
            "palette" -> { searchSeed = ""; palette = true; search = true }
            "control" -> open(Sheet.Control)
            "today" -> if (Prefs.todayPage()) goToday() else toast("Turn on the Today page in Studio first")
            "page_main" -> goTo((Prefs.defaultPage() - 1).coerceAtMost(Core.layout.pages.lastIndex))
            "page_next" -> goTo((homePage + 1).coerceAtMost(Core.layout.pages.lastIndex))
            "page_prev" -> goTo((homePage - 1).coerceAtLeast(0))
            "edit" -> if (Prefs.lock()) toast("Layout is locked. Unlock it in Studio") else { editing = true; haptic(true) }
            "overview" -> overview = true
            "widgets" -> open(Sheet.Widgets)
            "studio" -> open(Sheet.Studio())
            "wallpaper" -> open(Sheet.Wallpaper)
            "scenes" -> open(Sheet.Scenes)
            "macros" -> open(Sheet.Macros)
            "drawings" -> open(Sheet.Drawings)
            "focus_setup" -> open(Sheet.Focus)
            "backups" -> open(Sheet.Backups)
            "draw" -> if (Core.drawn.isEmpty()) { toast("Draw your first gesture here"); open(Sheet.Drawings) } else pad = { s ->
                pad = null
                val c = activity ?: Core.app
                app.strata.launcher.Strokes.best(s, Core.drawn)?.let { d -> haptic(true); toast(app.strata.launcher.Actions.title(d.act)); app.strata.launcher.Actions.run(d.act, c) } ?: toast("No gesture looks like that")
            }
            "hidden" -> if (Prefs.lockHidden()) unlock("Show hidden apps") { hiddenUnlocked = true; open(Sheet.Hidden) } else { hiddenUnlocked = true; open(Sheet.Hidden) }
        }
    }

    fun haptic(strong: Boolean = false) {
        val v = view ?: return
        when (Prefs.haptics()) {
            "Off" -> return
            "Light" -> v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            "Strong" -> v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            else -> v.performHapticFeedback(if (strong) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    // ------------------------------------------------------------ geometry, all in root pixels

    var pointer by mutableStateOf(Offset.Zero)
    var touching by mutableStateOf(false)
    var root = Rect.Zero
    var grid = Rect.Zero
    var dockRect = Rect.Zero
    val cellW get() = grid.width / Prefs.cols()
    val cellH get() = grid.height / Prefs.rows()
    fun cellRect(i: Item) = Rect(Offset(grid.left + i.x * cellW, grid.top + i.y * cellH), androidx.compose.ui.geometry.Size(i.w * cellW, i.h * cellH))
}

fun Rect.toAndroid() = ARect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
