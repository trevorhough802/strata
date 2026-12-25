package app.strata.launcher.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.strata.launcher.Actions
import app.strata.launcher.Core
import app.strata.launcher.GridOps
import app.strata.launcher.Item
import app.strata.launcher.Kind
import app.strata.launcher.Layout
import app.strata.launcher.Page
import app.strata.launcher.Prefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Drag and drop. A long press [arm]s it; the root pointer handler then feeds [move] and [drop], so a drag keeps
 * working while pages, folders or the drawer it started in go away. Neighbours are rearranged in a preview copy
 * of the layout, which only becomes real on drop.
 */
object Drag {
    enum class From { HOME, FOLDER, DRAWER }
    enum class Zone { REMOVE, INFO, UNINSTALL }

    var item by mutableStateOf<Item?>(null); private set
    var active by mutableStateOf(false); private set
    var pos by mutableStateOf(Offset.Zero); private set
    var merge by mutableStateOf<Long?>(null); private set
    var zone by mutableStateOf<Zone?>(null); private set
    var preview by mutableStateOf<Layout?>(null); private set
    var size = Size.Zero; private set
    var grab = Offset.Zero; private set
    val armed get() = item != null

    private var from = From.HOME
    private var start = Offset.Zero
    private var base = Layout()
    private var original = Layout()
    private var hover = ""
    private var hoverJob: Job? = null
    private var edgeJob: Job? = null
    private var pending: (() -> Layout)? = null
    private var edge = 0

    fun arm(i: Item, bounds: Rect, f: From) {
        if (Prefs.lock()) return
        item = i; from = f; start = Ui.pointer; pos = Ui.pointer; active = false
        size = if (i.isWidget) bounds.size else Size(minOf(bounds.width, Ui.cellW), minOf(bounds.height, Ui.cellH))
        grab = Offset((start.x - bounds.left).coerceIn(0f, size.width), (start.y - bounds.top).coerceIn(0f, size.height))
    }

    fun move(p: Offset, slop: Float) {
        val i = item ?: return
        pos = p
        if (!active) { if ((p - start).getDistance() < slop) return else begin(i) }
        track(i)
    }

    private fun begin(i: Item) {
        Ui.menu = null
        original = Core.layout
        base = original.remove(i.id)
        if (from == From.FOLDER) Ui.folder?.let { f -> base = original.update(f) { it.copy(apps = it.apps - i.app) } }
        // A spare page to drop onto. With looping pages it would shift the current page, so skip it there.
        if (!Prefs.infinite() && base.pages.last().items.isNotEmpty()) base = base.copy(pages = base.pages + Page(Core.newId()))
        Ui.folder = null; Ui.search = false
        if (Ui.drawer.value > 0f) Ui.scope.launch { Ui.drawer.snapTo(0f) }
        Ui.sheets.clear()
        preview = base; hover = ""; active = true
        Ui.haptic()
    }

    private fun track(i: Item) {
        val g = Ui.grid; val top = Ui.root.top
        val w = Ui.root.width
        // Drop zones across the top.
        zone = if (pos.y < top + zoneHeight) Zone.entries.filter { it == Zone.REMOVE || i.kind == Kind.APP }.let { z -> z[(pos.x / w * z.size).toInt().coerceIn(z.indices)] } else null
        // Hold near a side edge to change page.
        val e = if (pos.x < w * .05f) -1 else if (pos.x > w * .95f) 1 else 0
        if (e != edge) {
            edge = e; edgeJob?.cancel()
            if (e != 0) edgeJob = Core.scope.launch { while (true) { delay(600); Ui.goTo((Ui.homePage + e).coerceIn(0, base.pages.lastIndex)); Ui.haptic(); hover = ""; delay(500) } }
        }
        if (zone != null) return settle("zone", 0) { merge = null; base }

        if (Ui.dockRect.contains(pos) && i.isIcon) {
            val row = base.dock.getOrNull(dockPage)?.items ?: return
            val n = row.size.coerceAtLeast(1)
            val f = (pos.x - Ui.dockRect.left) / Ui.dockRect.width * n
            val over = row.getOrNull(f.toInt())
            if (over != null && abs(f - f.toInt() - .5f) < .2f && GridOps.merge(over, i, "", 0) != null) return settle("dm${over.id}", 200) { merge = over.id; base }
            val slot = f.let { Math.round(it) }.coerceIn(0, row.size)
            return settle("d$slot", 90) { merge = null; GridOps.insertRow(row, i, slot, Prefs.dockCount())?.let { r -> base.copy(dock = base.dock.mapIndexed { k, p -> if (k == dockPage) p.copy(items = r) else p }) } ?: base }
        }

        val cw = Ui.cellW; val ch = Ui.cellH
        val page = Ui.homePage.coerceIn(base.pages.indices)
        val items = base.pages[page].items
        // Where the item's own top-left lands, not the finger: matters for wide widgets.
        val tl = pos - grab
        val centre = if (i.isIcon) pos else tl + Offset(size.width / 2, size.height / 2)
        val x = Math.round((centre.x - g.left - i.w * cw / 2) / cw).coerceIn(0, (Core.cols - i.w).coerceAtLeast(0))
        val y = Math.round((centre.y - g.top - i.h * ch / 2) / ch).coerceIn(0, (Core.rows - i.h).coerceAtLeast(0))
        val under = items.firstOrNull { Ui.cellRect(it).contains(centre) }
        if (under != null && GridOps.merge(under, i, "", 0) != null) {
            val r = Ui.cellRect(under)
            if (abs(centre.x - r.center.x) < r.width * .3f && abs(centre.y - r.center.y) < r.height * .32f) return settle("m${under.id}", 120) { merge = under.id; base }
        }
        settle("$page:$x:$y", if (under == null) 0 else 160) {
            merge = null
            GridOps.place(items, i.copy(x = x, y = y), Core.cols, Core.rows)?.let { n -> base.copy(pages = base.pages.mapIndexed { k, p -> if (k == page) p.copy(items = n) else p }) } ?: base
        }
    }

    /** Apply a new hover target after a short dwell, so passing over things does not disturb them. */
    private fun settle(key: String, wait: Long, make: () -> Layout) {
        if (key == hover) return
        hover = key; hoverJob?.cancel(); pending = null
        if (wait == 0L) { preview = make(); return }
        pending = make
        hoverJob = Core.scope.launch { delay(wait); pending = null; preview = make(); Ui.haptic() }
    }

    fun drop() {
        val i = item
        if (i == null || !active) { reset(); return }
        // A quick drop still counts: apply the target the dwell was waiting on.
        pending?.let { hoverJob?.cancel(); preview = it() }
        when {
            zone == Zone.REMOVE -> { if (from != From.DRAWER) { finish(base); Ui.toast("Removed", undo = true) } }
            zone == Zone.INFO -> Core.appIndex[i.app]?.let { appInfo(it) }
            zone == Zone.UNINSTALL -> Core.appIndex[i.app]?.let { uninstall(it) }
            merge != null -> {
                val m = merge!!
                val name = Core.appIndex[i.app]?.cat?.takeIf { c -> c != "Other" && Core.appIndex[base.find(m)?.app]?.cat == c } ?: "Folder"
                finish(base.map { d -> if (d.id == m) GridOps.merge(d, i, name, Core.newId()) else d })
            }
            // Dropped where there was no room: leave things as they were.
            preview?.find(i.id) != null -> finish(preview!!)
        }
        reset()
    }

    private fun finish(l: Layout) {
        val known = original.pages.map { it.id }.toSet()
        Core.commit(l.copy(pages = l.pages.filter { it.items.isNotEmpty() || it.id in known }))
        Ui.haptic(true)
    }
    fun reset() {
        hoverJob?.cancel(); edgeJob?.cancel(); pending = null; edge = 0; hover = ""
        item = null; active = false; merge = null; zone = null; preview = null
    }

    var zoneHeight = 220f
    var dockPage = 0
}

fun appInfo(a: app.strata.launcher.AppInfo) { runCatching { app.strata.launcher.Apps.launcher.startAppDetailsActivity(a.component, a.user, null, null) } }
fun uninstall(a: app.strata.launcher.AppInfo) {
    Ui.activity?.let { Actions.open(it, Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")).putExtra(Intent.EXTRA_USER, a.user)) }
}
