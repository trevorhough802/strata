package app.strata.launcher.ui

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import android.app.WallpaperManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.strata.launcher.Act
import app.strata.launcher.Actions
import app.strata.launcher.Core
import app.strata.launcher.GridOps
import app.strata.launcher.Item
import app.strata.launcher.Kind
import app.strata.launcher.Page
import app.strata.launcher.Prefs
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

private sealed interface Vp { data object Today : Vp; data object Library : Vp; data class Home(val i: Int) : Vp }

/** What the pages show: the live drag preview when there is one. */
val shown get() = Drag.preview ?: Core.layout

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Home(modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val today = Prefs.todayPage(); val library = Prefs.libraryPage()
    val pages = shown.pages
    val vps = buildList { if (today) add(Vp.Today); pages.indices.forEach { add(Vp.Home(it)) }; if (library) add(Vp.Library) }
    val loop = Prefs.infinite() && vps.size > 1
    key(loop, today, library) {
        val current by rememberUpdatedState(vps)
        val origin = if (loop) vps.size * 500 else 0
        val state = rememberPagerState(origin + vps.indexOf(Vp.Home((Prefs.defaultPage() - 1).coerceIn(pages.indices)))) { if (loop) current.size * 1000 else current.size }
        val scope = rememberCoroutineScope()
        val vp = { i: Int -> current[i.mod(current.size)] }
        SideEffect {
            // The page may have been added a moment ago, so give the pager a chance to learn about it.
            fun to(v: Vp) { scope.launch { val n = withTimeoutOrNull(1000) { snapshotFlow { current.indexOf(v) }.first { it >= 0 } } ?: return@launch; val t = state.currentPage - state.currentPage.mod(current.size) + n; if (Prefs.reduce()) state.scrollToPage(t) else state.animateScrollToPage(t) } }
            Ui.goTo = { to(Vp.Home(it)) }; Ui.goToday = { to(Vp.Today) }
        }
        LaunchedEffect(state) { snapshotFlow { vp(state.currentPage) }.collect { if (it is Vp.Home) Ui.homePage = it.i } }
        WallpaperScroll(state, vps.size)

        val top = Prefs.dockSearch()
        Column(modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Marks where the grid is, independent of which page is showing.
                val mh = Prefs.marginH().dp; val mv = Prefs.marginV().dp
                Spacer(Modifier.fillMaxSize().padding(mh, mv).onGloballyPositioned { gridAt = it })
                // When something closes, Android may focus an item on a neighbouring page. That must not turn the page.
                val scrolling = LocalBringIntoViewSpec.current
                CompositionLocalProvider(LocalBringIntoViewSpec provides HoldStill) {
                    HorizontalPager(state, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { i -> when (val v = vp(i)) { is Vp.Home -> if (loop) i else (pages.getOrNull(v.i)?.id ?: -i.toLong()); else -> "$i$v" } }, userScrollEnabled = !Drag.active) { i ->
                        val off = { (state.currentPage - i) + state.currentPageOffsetFraction }
                        Box(Modifier.fillMaxSize().zIndex(-abs(state.currentPage - i).toFloat()).transition(Prefs.transition(), off)) {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides scrolling) {
                                when (val v = vp(i)) {
                                    Vp.Today -> TodayPage()
                                    Vp.Library -> Box(Modifier.fillMaxSize().padding(horizontal = mh)) { LibraryGrid(true) }
                                    is Vp.Home -> pages.getOrNull(v.i)?.let { HomePage(it, Modifier.fillMaxSize().padding(mh, mv)) }
                                }
                            }
                        }
                    }
                }
            }
            Indicator(state, vps.size, today, library)
            if (top == "Above dock") SearchBar(Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            if (Prefs.dock()) Dock()
            if (top == "Below dock") SearchBar(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private val HoldStill = object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f }
private var gridAt: LayoutCoordinates? = null
private var dockAt: LayoutCoordinates? = null
/** Read positions at the moment they are needed, so scaling the home screen never leaves them stale. */
fun measureHome() { gridAt?.let { Ui.grid = it.rootRect() }; Ui.dockRect = if (Prefs.dock()) dockAt?.rootRect() ?: Rect.Zero else Rect.Zero }

@Composable
private fun HomePage(page: Page, modifier: Modifier) {
    val c = LocalContext.current
    val cols = Prefs.cols(); val rows = Prefs.rows()
    val line = LocalPal.current.accent
    Box(modifier) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures(
                    onTap = { if (Ui.selected.isNotEmpty()) Ui.selected.clear() else if (Ui.editing) Ui.editing = false },
                    onDoubleTap = if (Prefs.gDouble().isNone) null else ({ if (!Ui.editing) Actions.run(Prefs.gDouble(), c) }),
                    onLongPress = { Ui.haptic(true); if (!Ui.editing) Actions.run(Prefs.gLong(), c) },
                )
            }.drawBehind {
                // Registration marks at cell corners while arranging.
                if (Ui.editing || Drag.active) for (x in 0..cols) for (y in 0..rows) {
                    val o = Offset(x * size.width / cols, y * size.height / rows); val k = 3.dp.toPx()
                    drawLine(line.copy(alpha = .55f), o - Offset(k, 0f), o + Offset(k, 0f), 1.dp.toPx()); drawLine(line.copy(alpha = .55f), o - Offset(0f, k), o + Offset(0f, k), 1.dp.toPx())
                }
            },
        )
        GridPage(page.items, cols, rows, Modifier.fillMaxSize())
        if (page.items.isEmpty() && Ui.editing && !Drag.active) Txt("Empty page. Drag something here or add a widget", Modifier.align(Alignment.Center).padding(32.dp), 14, Ui.onWall, shadow = true, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Page offset [o]: 0 centred, negative to the right, positive to the left. */
private fun Modifier.transition(name: String, o: () -> Float) = graphicsLayer {
    val f = o().coerceIn(-1f, 1f)
    if (f == 0f) return@graphicsLayer
    val a = abs(f); val w = size.width
    when (if (Prefs.reduce()) "Fade" else name) {
        "Cube" -> { cameraDistance = 14 * density; transformOrigin = TransformOrigin(if (f > 0) 1f else 0f, .5f); rotationY = -f * 82f; alpha = 1 - a * .3f }
        "Carousel" -> { cameraDistance = 12 * density; rotationY = f * 38f; scaleX = 1 - a * .22f; scaleY = 1 - a * .22f; translationX = f * w * .12f }
        "Stack" -> if (f < 0) { scaleX = 1 - a * .18f; scaleY = 1 - a * .18f; alpha = 1 - a; translationX = f * w }
        "Depth" -> { val s = if (f > 0) 1 + a * .5f else 1 - a * .35f; scaleX = s; scaleY = s; alpha = (1 - a * 1.3f).coerceAtLeast(0f); translationX = f * w }
        "Zoom" -> { scaleX = 1 - a * .4f; scaleY = 1 - a * .4f; alpha = 1 - a * .6f }
        "Tilt" -> { transformOrigin = TransformOrigin(.5f, 1.4f); rotationZ = -f * 22f }
        "Flip" -> { cameraDistance = 14 * density; rotationY = f * 180f; translationX = f * w; alpha = if (a < .5f) 1f else 0f }
        "Fade" -> { alpha = 1 - a; translationX = f * w }
        "Accordion" -> { transformOrigin = TransformOrigin(if (f > 0) 1f else 0f, .5f); scaleX = (1 - a).coerceAtLeast(.01f) }
    }
}

@Composable
private fun WallpaperScroll(state: PagerState, n: Int) {
    val view = LocalView.current
    val wm = remember { WallpaperManager.getInstance(view.context) }
    LaunchedEffect(state, n) {
        snapshotFlow { if (!Prefs.parallax() || n < 2) .5f else ((state.currentPage.mod(n) + state.currentPageOffsetFraction) / (n - 1)).coerceIn(0f, 1f) }
            .collect { x -> view.windowToken?.let { t -> runCatching { wm.setWallpaperOffsetSteps(1f / (n - 1).coerceAtLeast(1), 1f); wm.setWallpaperOffsets(t, x, .5f) } } }
    }
}

@Composable
private fun Indicator(state: PagerState, n: Int, today: Boolean, library: Boolean) {
    val style = Prefs.indicator()
    if (style == "None") return Spacer(Modifier.height(6.dp))
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    if (style == "Numerals") {
        val i = state.currentPage.mod(n)
        val name = if (today && i == 0) "Today" else if (library && i == n - 1) "Library" else "${i + if (today) 0 else 1} / ${n - (if (today) 1 else 0) - (if (library) 1 else 0)}"
        return Txt(name, Modifier.fillMaxWidth().padding(vertical = 5.dp), 11, Ui.onWall, data = true, align = androidx.compose.ui.text.style.TextAlign.Center, shadow = true)
    }
    Canvas(
        Modifier.fillMaxWidth().height(22.dp).pointerInput(n) {
            detectTapGestures { o -> val step = 16.dp.toPx(); val i = ((o.x - (size.width - n * step) / 2) / step).toInt(); if (i in 0 until n) scope.launch { state.animateScrollToPage(state.currentPage - state.currentPage.mod(n) + i) } }
        },
    ) {
        val step = 16.dp.toPx(); val left = (size.width - (n - 1) * step) / 2; val y = size.height / 2
        val at = (state.currentPage.mod(n) + state.currentPageOffsetFraction).coerceIn(0f, n - 1f)
        if (style == "Line") {
            val w = size.width * .28f; val x0 = (size.width - w) / 2; val seg = w / n
            drawLine(Ui.onWall.copy(alpha = .3f), Offset(x0, y), Offset(x0 + w, y), 2.dp.toPx())
            drawLine(p.accent, Offset(x0 + at * seg, y), Offset(x0 + (at + 1) * seg, y), 3.dp.toPx())
        } else for (i in 0 until n) {
            val k = (1 - abs(at - i)).coerceIn(0f, 1f); val x = left + i * step
            val col = if (k > .5f) p.accent else Ui.onWall.copy(alpha = .55f)
            if (style == "Bars") drawLine(col, Offset(x, y - (3 + 4 * k).dp.toPx()), Offset(x, y + (3 + 4 * k).dp.toPx()), 2.5.dp.toPx())
            // The Today page gets a dash so you can tell it from the home pages.
            else if (today && i == 0) drawLine(col, Offset(x - 4.dp.toPx(), y), Offset(x + 4.dp.toPx(), y), (2 + k).dp.toPx())
            else drawCircle(col, (2.6f + 1.4f * k).dp.toPx(), Offset(x, y))
        }
    }
}

@Composable
private fun Dock() {
    val p = LocalPal.current
    val style = Prefs.dockStyle()
    val tint = (Prefs.dockColor().takeIf { it != 0 }?.let(::Color) ?: p.surface).copy(alpha = Prefs.dockAlpha.f)
    val icon = baseIcon * Prefs.dockIcon.f
    val shape = RoundedCornerShape(if (style == "Floating") Prefs.dockRadius().dp else 0.dp)
    val pages = shown.dock
    val state = rememberPagerState { shown.dock.size }
    LaunchedEffect(state.currentPage) { Drag.dockPage = state.currentPage }
    LaunchedEffect(Prefs.dockPages()) {
        // Growing adds empty pages. Shrinking only drops pages that are empty, so icons are never lost.
        val d = Core.layout.dock; val n = Prefs.dockPages()
        val next = if (d.size < n) d + List(n - d.size) { Page(Core.newId()) } else d.filterIndexed { i, pg -> i < n || pg.items.isNotEmpty() }
        if (next.size != d.size) Core.commit(Core.layout.copy(dock = next))
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = if (style == "Full width") 0.dp else Prefs.dockMargin().dp).padding(bottom = if (style == "Full width") 0.dp else Prefs.dockBottom().dp)
            .then(
                when (style) {
                    "Floating" -> Modifier.clip(shape).background(tint).then(if (Prefs.hairlines()) Modifier.border(1.dp, Color.White.copy(alpha = .13f), shape) else Modifier)
                    "Full width" -> Modifier.background(tint)
                    "Line" -> Modifier.drawBehind { drawLine(p.accent, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()); for (i in 0..40) drawLine(p.accent, Offset(size.width * i / 40, 0f), Offset(size.width * i / 40, (if (i % 5 == 0) 7 else 4).dp.toPx()), 1.dp.toPx()) }
                    else -> Modifier
                },
            ).padding(vertical = 9.dp).onGloballyPositioned { dockAt = it },
    ) {
        HorizontalPager(state, Modifier.fillMaxWidth(), userScrollEnabled = pages.size > 1 && !Drag.active) { i ->
            Row(Modifier.fillMaxWidth().height(icon + if (Prefs.labelDock()) (Prefs.labelSize() * 1.7f).dp else 4.dp).padding(horizontal = 6.dp), Arrangement.SpaceEvenly) {
                pages.getOrNull(i)?.items?.sortedBy { it.x }?.forEach { key(it.id) { ItemView(it, Modifier.weight(1f).fillMaxHeight(), icon, Prefs.labelDock()) } }
            }
        }
    }
}

@Composable
fun SearchBar(modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Row(modifier.fillMaxWidth().height(48.dp).panel(corner.coerceAtMost(24.dp)).tap("Search") { Ui.openSearch() }.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Ico(Icons.Rounded.Search, null, size = 20.dp, tint = p.accent); Txt("Search", color = p.dim, size = 15)
    }
}

// ---------------------------------------------------------------- root gestures

/** Sees every event first. Runs drags, and picks out two-finger gestures before the pager can claim a finger. */
fun Modifier.rootTouch(onTwo: (Act) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val first = awaitFirstDown(false, PointerEventPass.Initial); val began = first.uptimeMillis
        Ui.pointer = first.position; Ui.touching = true
        measureHome()
        var two: Triple<Offset, Float, Float>? = null
        var fired = false; var last = began; var moved = false
        try {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val down = e.changes.filter { it.pressed }; last = e.changes.maxOf { it.uptimeMillis }
                if (Drag.armed) {
                    e.changes.forEach { it.consume() }
                    if (down.isEmpty()) break
                    Ui.pointer = down[0].position; Drag.move(down[0].position, viewConfiguration.touchSlop * 1.2f)
                    continue
                }
                if (down.isEmpty()) break
                Ui.pointer = down[0].position
                if (down.size == 2 && !Ui.busy && !Ui.editing) {
                    e.changes.forEach { it.consume() }
                    val v = down[1].position - down[0].position; val mid = (down[0].position + down[1].position) / 2f
                    val ang = atan2(v.y, v.x) * 180f / PI.toFloat()
                    val s = two
                    if (s == null) two = Triple(mid, v.getDistance(), ang)
                    else if (!fired) {
                        if ((mid - s.first).getDistance() > viewConfiguration.touchSlop * 1.5f || abs(v.getDistance() - s.second) > viewConfiguration.touchSlop * 2) moved = true
                        val k = Prefs.gSens.f; val dy = (mid - s.first).y; val zoom = v.getDistance() / s.second.coerceAtLeast(1f)
                        val rot = ((ang - s.third + 540) % 360) - 180
                        val a = when {
                            abs(rot) > 32 / k -> if (rot > 0) Prefs.gCw() else Prefs.gCcw()
                            zoom < 1 - .3f / k -> Prefs.gPinch(); zoom > 1 + .4f / k -> Prefs.gSpread()
                            abs(dy) > 90.dp.toPx() / k -> if (dy < 0) Prefs.gUp2() else Prefs.gDown2()
                            else -> null
                        }
                        if (a != null) { fired = true; Ui.haptic(true); onTwo(a) }
                    }
                } else if (two != null) e.changes.forEach { it.consume() }
            }
            // Two fingers down and up again without going anywhere.
            val s = two
            if (s != null && !fired && !moved && last - began < 350 && !Ui.busy) { Ui.pointer = s.first; onTwo(Prefs.gTap2()) }
        } finally { Ui.touching = false; if (Drag.armed) Drag.drop() }
    }
}

/** One-finger vertical swipes on the home screen. The drawer tracks the finger; other actions fire at a threshold. */
fun Modifier.homeSwipes(run: (Act) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false)
        if (Ui.busy || Ui.editing) return@awaitEachGesture
        val v = VelocityTracker(); v.addPosition(first.uptimeMillis, first.position)
        var act: Act? = null; var follow = false; var fired = false; var reach = 0f; var pace = 0f
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == first.id } ?: break
            v.addPosition(c.uptimeMillis, c.position)
            val d = c.position - first.position
            if (act == null) {
                if (c.isConsumed || e.changes.size > 1 || Drag.armed) break
                if (d.getDistance() < viewConfiguration.touchSlop) { if (c.pressed) continue else break }
                if (abs(d.y) < abs(d.x) * 1.2f) break
                act = if (d.y < 0) (if (Ui.dockRect.contains(first.position)) Prefs.gDockUp() else Prefs.gUp())
                else if (Prefs.gSplit()) (if (first.position.x < size.width / 2) Prefs.gLeftDown() else Prefs.gRightDown()) else Prefs.gDown()
                follow = act.id == "drawer" && d.y < 0
            }
            c.consume()
            if (follow) {
                val to = (-d.y * Prefs.gSens.f / (size.height * .62f)).coerceIn(0f, 1f)
                reach = to; pace = d.y * 1000f / (c.uptimeMillis - first.uptimeMillis).coerceAtLeast(1)
                Ui.scope.launch { Ui.drawer.snapTo(to) }
            }
            else if (!fired && abs(d.y) > 56.dp.toPx() / Prefs.gSens.f) { fired = true; Ui.haptic(); run(act) }
            if (!c.pressed) break
        }
        if (follow) {
            // Judge by the finger, not the drawer: when frames run late the drawer has not caught up, and sparse points read as no speed at all.
            val vy = v.calculateVelocity().y.let { if (abs(it) < 1f) pace else it }
            if (vy < -600 || (reach > .4f && vy < 600)) Ui.openDrawer() else Ui.closeDrawer()
        }
    }
}

// ---------------------------------------------------------------- overlays that belong to the home screen

@Composable
fun BoxScope.DragLayer() {
    val i = Drag.item ?: return
    if (!Drag.active) return
    val p = LocalPal.current
    val d = LocalDensity.current
    val zones = Drag.Zone.entries.filter { it == Drag.Zone.REMOVE || i.kind == Kind.APP }
    Row(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().onGloballyPositioned { Drag.zoneHeight = it.size.height.toFloat() }.statusBarsPadding().padding(12.dp).height(56.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        zones.forEach { z ->
            val on = Drag.zone == z
            val (t, ic) = when (z) { Drag.Zone.REMOVE -> "Remove" to Icons.Rounded.RemoveCircleOutline; Drag.Zone.INFO -> "App info" to Icons.Rounded.Info; Drag.Zone.UNINSTALL -> "Uninstall" to Icons.Rounded.Delete }
            Row(Modifier.weight(1f).fillMaxHeight().panel(color = if (on) p.accent else p.surface, alpha = .95f), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Ico(ic, null, size = 18.dp, tint = if (on) p.onAccent else p.text); Txt(t, size = 13, color = if (on) p.onAccent else p.text, weight = 600, lines = 1)
            }
        }
    }
    val scale by animateFloatAsState(if (Drag.merge != null || Drag.zone != null) .8f else 1.1f, Motion.move(), label = "lift")
    Box(Modifier.offset { (Drag.pos - Drag.grab).let { IntOffset(it.x.toInt(), it.y.toInt()) } }.size(with(d) { Drag.size.width.toDp() }, with(d) { Drag.size.height.toDp() }).graphicsLayer { scaleX = scale; scaleY = scale; alpha = .94f }, Alignment.Center) {
        val icon = minOf(baseIcon, with(d) { minOf(Drag.size.width, Drag.size.height).toDp() })
        when (i.kind) {
            Kind.APP -> Core.appIndex[i.app]?.let { if (textOnly) NameLabel(it.label) else AppIcon(it, icon) }
            Kind.FOLDER -> FolderFace(i, icon)
            Kind.BUILTIN, Kind.WIDGET, Kind.STACK -> Box(Modifier.fillMaxSize().panel(alpha = .8f), Alignment.Center) { Txt(itemTitle(i), weight = 600) }
            else -> ActionFace(i.act, icon)
        }
    }
}

@Composable
fun BoxScope.EditBar() {
    AnimatedVisibility(Ui.editing && !Drag.active && Ui.sheets.isEmpty(), Modifier.align(Alignment.TopCenter), fadeIn() + slideInVertically { -it }, fadeOut() + slideOutVertically { -it }) {
        Row(Modifier.statusBarsPadding().padding(8.dp).panel(alpha = .95f).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.AutoMirrored.Rounded.Undo, "Undo", enabled = Core.canUndo) { Core.undo() }
            IconBtn(Icons.AutoMirrored.Rounded.Redo, "Redo", enabled = Core.canRedo) { Core.redo() }
            Spacer(Modifier.width(8.dp))
            Txt(if (Ui.selected.isEmpty()) "Tap to select" else "${Ui.selected.size} selected", size = 13, color = LocalPal.current.dim)
            Spacer(Modifier.width(8.dp))
            IconBtn(Icons.Rounded.Check, "Done", on = true) { Ui.editing = false; Ui.selected.clear() }
        }
    }
    AnimatedVisibility(Ui.editing && !Drag.active && Ui.sheets.isEmpty(), Modifier.align(Alignment.BottomCenter), fadeIn() + slideInVertically { it }, fadeOut() + slideOutVertically { it }) {
        Row(Modifier.navigationBarsPadding().padding(10.dp).fillMaxWidth().panel(alpha = .96f).padding(vertical = 8.dp), Arrangement.SpaceEvenly) {
            if (Ui.selected.isEmpty()) {
                Tool(Icons.Rounded.Widgets, "Widgets") { Ui.open(Ui.Sheet.Widgets) }
                Tool(Icons.Rounded.Add, "Add") { Ui.open(Ui.Sheet.PickApps("Add to this page", emptyList(), false) { l -> l.forEach { Core.add(Core.appItem(it), Ui.homePage) } }) }
                Tool(Icons.Rounded.Wallpaper, "Wallpaper") { Ui.open(Ui.Sheet.Wallpaper) }
                Tool(Icons.Rounded.Layers, "Pages") { Ui.editing = false; Ui.overview = true }
                Tool(Icons.Rounded.Tune, "Studio") { Ui.open(Ui.Sheet.Studio()) }
            } else {
                Tool(Icons.Rounded.CreateNewFolder, "Folder") { groupSelected() }
                Tool(Icons.Rounded.Layers, "To new page") { moveSelected() }
                Tool(Icons.Rounded.RemoveCircleOutline, "Remove") { var l = Core.layout; Ui.selected.forEach { l = l.remove(it) }; Core.commit(l); Ui.selected.clear(); Ui.toast("Removed", undo = true) }
            }
        }
    }
}

@Composable
private fun Tool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Column(Modifier.tap(label, onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Ico(icon, null, tint = LocalPal.current.accent); Txt(label, size = 11, lines = 1) }

private fun groupSelected() {
    val l = Core.layout
    val items = Ui.selected.mapNotNull { l.find(it) }.filter { it.kind == Kind.APP || (it.kind == Kind.FOLDER && it.smart.isEmpty()) }
    if (items.size < 2) return Ui.toast("Select at least two apps")
    val apps = items.flatMap { if (it.kind == Kind.APP) listOf(it.app) else it.apps }.distinct()
    val first = items[0]
    var n = l.update(first.id) { Item(Core.newId(), Kind.FOLDER, it.x, it.y, apps = apps, title = "Folder") }
    items.drop(1).forEach { n = n.remove(it.id) }
    Core.commit(n); Ui.selected.clear()
}
private fun moveSelected() {
    var l = Core.layout
    val moving = l.pages.flatMap { it.items }.filter { it.id in Ui.selected }
    if (moving.isEmpty()) return
    moving.forEach { l = l.remove(it.id) }
    val placed = GridOps.refit(listOf(Page(Core.newId(), moving)), Core.cols, Core.rows, Core::newId)
    Core.commit(l.copy(pages = l.pages + placed)); Ui.selected.clear(); Ui.goTo(l.pages.size)
}

/** Thumbnails of every page: reorder, add, delete, jump. */
@Composable
fun Overview() {
    val p = LocalPal.current
    val l = Core.layout
    fun move(i: Int, by: Int) { val a = l.pages.toMutableList(); val x = a.removeAt(i); a.add((i + by).coerceIn(0, a.size), x); Core.commit(l.copy(pages = a)) }
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        androidx.compose.foundation.lazy.grid.GridCells.Fixed(2), Modifier.fillMaxSize().background(p.bg.copy(alpha = .8f)).systemBarsPadding().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(l.pages.size, key = { l.pages[it].id }) { i ->
            val pg = l.pages[i]
            Column(Modifier.animateItem().panel(alpha = .7f).tap("Page ${i + 1}") { Ui.overview = false; Ui.goTo(i) }.padding(8.dp)) {
                Box(Modifier.fillMaxWidth().height(190.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cw = size.width / Core.cols; val ch = size.height / Core.rows
                        pg.items.filter { it.isWidget }.forEach { drawRoundRect(p.raised, Offset(it.x * cw + 2, it.y * ch + 2), androidx.compose.ui.geometry.Size(it.w * cw - 4, it.h * ch - 4), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())) }
                    }
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                        val cw = maxWidth / Core.cols; val ch = maxHeight / Core.rows
                        pg.items.filter { it.isIcon }.forEach { it2 ->
                            Box(Modifier.offset(cw * it2.x, ch * it2.y).size(cw, ch), Alignment.Center) { Core.appIndex[it2.app]?.let { AppIcon(it, minOf(cw, ch) * .85f) } ?: Box(Modifier.size(minOf(cw, ch) * .6f).background(p.accent.copy(alpha = .5f), CircleShape)) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Move earlier", enabled = i > 0) { move(i, -1) }
                    Txt("${i + 1}", data = true, size = 13, color = if (i == Prefs.defaultPage() - 1) p.accent else p.dim)
                    IconBtn(Icons.AutoMirrored.Rounded.ArrowForward, "Move later", enabled = i < l.pages.lastIndex) { move(i, 1) }
                    IconBtn(Icons.Rounded.Delete, "Delete page", enabled = l.pages.size > 1) { Core.commit(l.copy(pages = l.pages - pg)); Ui.toast("Page deleted", undo = true) }
                }
            }
        }
        item(key = "add") { Box(Modifier.fillMaxWidth().height(190.dp).panel(alpha = .3f).tap("Add page") { Core.commit(l.copy(pages = l.pages + Page(Core.newId()))) }, Alignment.Center) { Ico(Icons.Rounded.Add, null, size = 32.dp, tint = p.accent) } }
    }
}

/** Drag the edges to resize; neighbours move out of the way. */
@Composable
fun ResizeLayer(id: Long) {
    val i = Core.layout.find(id) ?: return run { Ui.resize = null }
    val page = Core.layout.pages.indexOfFirst { pg -> pg.items.any { it.id == id } }
    if (page < 0) return run { Ui.resize = null }
    val p = LocalPal.current; val d = LocalDensity.current
    LaunchedEffect(id) { measureHome() }
    val r = Ui.cellRect(i)
    val cur by rememberUpdatedState(i)
    fun apply(n: Item) {
        if (n.w < 1 || n.h < 1 || n == cur) return
        val items = GridOps.place(Core.layout.pages[page].items, n, Core.cols, Core.rows) ?: return
        Ui.haptic(); Core.commit(Core.layout.copy(pages = Core.layout.pages.mapIndexed { k, pg -> if (k == page) pg.copy(items = items) else pg }))
    }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { Ui.resize = null } }) {
        Box(Modifier.offset { IntOffset(r.left.toInt(), r.top.toInt()) }.size(with(d) { r.width.toDp() }, with(d) { r.height.toDp() }).border(2.dp, p.accent, RoundedCornerShape(corner))) {
            Txt("${i.w} × ${i.h}", Modifier.align(Alignment.Center).background(p.surface, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), 14, data = true)
            listOf(Alignment.CenterStart to 0, Alignment.TopCenter to 1, Alignment.CenterEnd to 2, Alignment.BottomCenter to 3).forEach { (al, side) ->
                Box(
                    Modifier.align(al).size(48.dp).pointerInput(side) {
                        awaitEachGesture {
                            val f = awaitFirstDown(); f.consume(); val from = cur; val origin = Ui.pointer
                            while (true) {
                                val e = awaitPointerEvent(); e.changes.forEach { it.consume() }
                                if (e.changes.none { it.pressed }) break
                                val m = Ui.pointer - origin
                                val dx = Math.round(m.x / Ui.cellW); val dy = Math.round(m.y / Ui.cellH)
                                apply(when (side) { 0 -> cur.copy(x = from.x + dx, w = from.w - dx); 1 -> cur.copy(y = from.y + dy, h = from.h - dy); 2 -> cur.copy(w = from.w + dx); else -> cur.copy(h = from.h + dy) })
                            }
                        }
                    },
                    Alignment.Center,
                ) { Box(Modifier.size(18.dp).background(p.accent, CircleShape).border(2.dp, p.onAccent, CircleShape)) }
            }
        }
    }
}
