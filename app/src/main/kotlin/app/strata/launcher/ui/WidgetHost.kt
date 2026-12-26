package app.strata.launcher.ui

import androidx.compose.foundation.layout.Box
import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.viewinterop.AndroidView
import app.strata.launcher.Core
import app.strata.launcher.Item
import app.strata.launcher.Kind
import kotlin.math.ceil
import kotlin.math.hypot

/** Android app widgets: binding, configuration and display. */
object Hosted {
    private const val BIND = 71
    private const val CONFIG = 72
    private lateinit var host: AppWidgetHost
    val manager: AppWidgetManager by lazy { AppWidgetManager.getInstance(Core.app) }
    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null
    /** Set when bringing back a widget that is already on the page. */
    private var pendingItem: Long? = null

    fun init(c: Context) {
        if (::host.isInitialized) return
        host = object : AppWidgetHost(c.applicationContext, 0x57A7) { override fun onCreateView(ctx: Context, id: Int, i: AppWidgetProviderInfo?) = HoldView(ctx) }
    }
    fun start() { runCatching { host.startListening() } }
    fun stop() { runCatching { host.stopListening() } }

    /** Free ids nothing refers to any more, scenes included. Undo history may still want recent ones, so this runs at startup only. */
    fun sweep() {
        val used = (listOf(Core.layout) + Core.scenes.map { it.layout }).flatMap { l -> l.allItems().filter { it.kind == Kind.WIDGET }.map { it.widgetId }.toList() }.toSet()
        Core.nameWidgets { id -> runCatching { manager.getAppWidgetInfo(id)?.provider?.flattenToString() }.getOrNull() }
        runCatching { host.appWidgetIds.filter { it !in used }.forEach { host.deleteAppWidgetId(it) } }
    }

    /** A restored layout names its widgets, but Android gives out the ids afresh on every phone. */
    private fun revive(a: Activity, i: Item) {
        val info = manager.installedProviders.firstOrNull { it.provider.flattenToString() == i.provider } ?: return Ui.toast("Install that widget's app first")
        add(a, info, i.id)
    }
    fun add(a: Activity, info: AppWidgetProviderInfo, into: Long? = null) {
        pendingItem = into
        pendingId = host.allocateAppWidgetId(); pendingInfo = info
        if (manager.bindAppWidgetIdIfAllowed(pendingId, info.profile, info.provider, null)) configure(a)
        else @Suppress("DEPRECATION") a.startActivityForResult(
            Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingId)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile), BIND)
    }
    private fun configure(a: Activity) {
        val i = pendingInfo ?: return
        val optional = Build.VERSION.SDK_INT >= 28 && i.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (i.configure != null && !optional) runCatching { host.startAppWidgetConfigureActivityForResult(a, pendingId, 0, CONFIG, null) }.onFailure { place() } else place()
    }
    fun result(a: Activity, req: Int, res: Int) {
        if (req != BIND && req != CONFIG) return
        if (res != Activity.RESULT_OK) { if (pendingId >= 0) host.deleteAppWidgetId(pendingId); pendingId = -1; pendingInfo = null } else if (req == BIND) configure(a) else place()
    }
    private fun place() {
        val i = pendingInfo ?: return
        pendingItem?.let { old -> val id = pendingId; pendingId = -1; pendingInfo = null; pendingItem = null; return Core.edit(old) { it.copy(widgetId = id) } }
        val (w, h) = span(i)
        val item = Item(Core.newId(), Kind.WIDGET, w = w, h = h, widgetId = pendingId, provider = i.provider.flattenToString())
        pendingId = -1; pendingInfo = null
        val p = Core.add(item, Ui.homePage); Ui.sheets.clear(); Ui.goTo(p)
    }
    /** For widgets another app asked to pin: already bound by the system request. */
    fun allocate() = host.allocateAppWidgetId()

    fun span(i: AppWidgetProviderInfo): Pair<Int, Int> {
        measureHome()
        val cw = Ui.cellW.takeIf { it > 0 } ?: 200f; val ch = Ui.cellH.takeIf { it > 0 } ?: 260f
        return ceil(i.minWidth / cw).toInt().coerceIn(1, Core.cols) to ceil(i.minHeight / ch).toInt().coerceIn(1, Core.rows)
    }

    @Composable
    fun Show(item: Item, modifier: Modifier, onLong: () -> Unit) {
        val id = item.widgetId
        // An id from another phone may belong to a different widget here, so check it is the right one.
        val info = androidx.compose.runtime.remember(id, Core.apps) { manager.getAppWidgetInfo(id)?.takeIf { item.provider.isEmpty() || it.provider.flattenToString() == item.provider } }
        if (info == null) return Box(modifier.itemTouch("Widget to set up", { if (item.provider.isEmpty()) onLong() else Ui.activity?.let { revive(it, item) } }, onLong).panel()) { Empty(if (item.provider.isEmpty()) "This widget is no longer connected. Hold to remove it, then add it again" else "Tap to set this widget up again") }
        key(id) {
            AndroidView(
                { c -> (host.createView(c.applicationContext, id, info) as HoldView).apply { setPadding(0, 0, 0, 0) } },
                modifier.clip(RoundedCornerShape(corner)),
                update = { it.onHold = onLong },
            )
        }
    }
}

/** Host view that notices a long press without stealing ordinary touches from the widget. */
class HoldView(c: Context) : AppWidgetHostView(c) {
    var onHold: () -> Unit = {}
    private var x0 = 0f; private var y0 = 0f; private var held = false
    private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private val check = Runnable { held = true; Ui.haptic(true); onHold() }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean { watch(e); return held }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { watch(e); return true }
    private fun watch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { held = false; x0 = e.x; y0 = e.y; removeCallbacks(check); postDelayed(check, ViewConfiguration.getLongPressTimeout().toLong()) }
            MotionEvent.ACTION_MOVE -> if (hypot(e.x - x0, e.y - y0) > slop) removeCallbacks(check)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(check)
        }
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (changed) {
            val d = resources.displayMetrics.density; val w = (r - l) / d; val h = (b - t) / d
            if (Build.VERSION.SDK_INT >= 31) updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
            else @Suppress("DEPRECATION") updateAppWidgetSize(null, w.toInt(), h.toInt(), w.toInt(), h.toInt())
        }
    }
}
