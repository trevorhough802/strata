package app.strata.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.strata.launcher.Actions
import app.strata.launcher.AppInfo
import app.strata.launcher.Apps
import app.strata.launcher.Core
import app.strata.launcher.Item
import app.strata.launcher.Kind
import app.strata.launcher.Prefs
import app.strata.launcher.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.roundToInt

/** Touch handling shared by every list of apps outside the home screen: tap opens, hold shows the menu, hold and move drags. */
@Composable
fun AppTouch(app: AppInfo, modifier: Modifier = Modifier, from: Drag.From = Drag.From.DRAWER, content: @Composable () -> Unit) {
    val c = LocalContext.current
    var at by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun rect() = at?.rootRect() ?: Rect.Zero
    val m = Core.meta[app.key]
    Box(
        modifier.onGloballyPositioned { at = it }.itemTouch(
            app.label, { Actions.launch(app, c, rect().toAndroid()) },
            { val i = Core.appItem(app.key); Drag.arm(i, rect(), from); Ui.menu = Ui.Menu(null, app, rect(), false) },
            m?.doubleTap?.takeIf { !it.isNone }?.let { { Actions.run(it, c) } },
        ),
        Alignment.Center,
    ) { content() }
}

fun firstLetter(s: String) = SearchEngine.fold(s).firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'

@Composable
fun Drawer() {
    val p = LocalPal.current
    val c = LocalContext.current
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("All") }
    val open by remember { derivedStateOf { Ui.drawer.value > 0f } }
    LaunchedEffect(open) { if (!open) { query = ""; tab = "All" } }
    if (!open) return

    val all = Core.visibleApps().let { a -> Core.usage.let { a } }
    var sorted by remember { mutableStateOf(all) }
    LaunchedEffect(all, Prefs.drawerSort()) {
        sorted = withContext(Dispatchers.Default) {
            when (Prefs.drawerSort()) {
                "Most used" -> all.sortedByDescending { Core.usage[it.key]?.count ?: 0 }
                "Recent" -> all.sortedByDescending { Core.usage[it.key]?.last ?: 0 }
                "Newest" -> all.sortedByDescending { it.installed }
                "Colour" -> all.sortedBy { Apps.hue(it) }
                else -> all.sortedBy { SearchEngine.fold(it.label) }
            }
        }
    }
    val tabs = when (Prefs.drawerTabs()) {
        "Categories" -> listOf("All") + all.map { it.cat }.distinct().sorted()
        "Tags" -> listOf("All") + Core.tags()
        "Work profile" -> if (all.any { it.work }) listOf("All", "Personal", "Work") else emptyList()
        else -> emptyList()
    }
    val inTab = when {
        tab == "All" -> sorted
        Prefs.drawerTabs() == "Tags" -> sorted.filter { tab in (Core.meta[it.key]?.tags ?: emptyList()) }
        Prefs.drawerTabs() == "Work profile" -> sorted.filter { it.work == (tab == "Work") }
        else -> sorted.filter { it.cat == tab }
    }
    val apps = if (query.isBlank()) inTab else inTab.map { it to SearchEngine.score(query, it.label) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }

    // Pulling down past the top hands the drag over to the drawer itself.
    val scope = rememberCoroutineScope()
    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (Ui.drawer.value < 1f && available.y < 0) { scope.launch { Ui.drawer.snapTo((Ui.drawer.value - available.y / Ui.root.height * 1.4f).coerceIn(0f, 1f)) }; return available }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0 && source == NestedScrollSource.UserInput) { scope.launch { Ui.drawer.snapTo((Ui.drawer.value - available.y / Ui.root.height * 1.4f).coerceIn(.02f, 1f)) }; return available }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (Ui.drawer.value >= 1f) return Velocity.Zero
                if (available.y > 600 || Ui.drawer.value < .75f) Ui.closeDrawer() else Ui.openDrawer()
                return available
            }
        }
    }
    val bar: @Composable () -> Unit = {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (Prefs.drawerKeyboard()) runCatching { focus.requestFocus() } }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(52.dp).panel(corner.coerceAtMost(26.dp), p.raised, .9f).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(
                query, "${all.size} apps", Modifier.weight(1f).focusRequester(focus), action = ImeAction.Go,
                onAction = { if (Prefs.sEnter()) apps.firstOrNull()?.let { Actions.launch(it, c) } }, leading = { Ico(Icons.Rounded.Search, null, size = 20.dp, tint = p.accent) },
                trailing = {
                    if (query.isNotEmpty()) IconBtn(Icons.Rounded.Close, "Clear") { query = "" }
                    else { if (Core.hiddenApps().isNotEmpty()) IconBtn(Icons.Rounded.VisibilityOff, "Hidden apps") { Ui.perform("hidden") }; IconBtn(Icons.Rounded.Tune, "Drawer settings") { Ui.open(Ui.Sheet.Studio("App drawer")) } }
                },
            ) { query = it }
        }
    }
    Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = Prefs.drawerAlpha.f)).nestedScroll(nested)) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            if (Prefs.drawerSearch eq "Top") bar()
            if (tabs.size > 1 && query.isBlank()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(6.dp)) { tabs.forEach { Chip(it, it == tab) { tab = it } } }
            Box(Modifier.weight(1f)) {
                when {
                    apps.isEmpty() -> Column(Modifier.align(Alignment.Center).padding(32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                        Txt(if (query.isBlank()) "No apps here yet" else "No app called “$query”", color = p.dim)
                        if (query.isNotBlank()) Btn("Search everywhere") { Ui.openSearch(query) }
                    }
                    query.isNotBlank() -> AppGrid(apps, false, false)
                    Prefs.drawerStyle eq "List" -> AppList(apps)
                    Prefs.drawerStyle eq "Pages" -> AppPages(apps)
                    Prefs.drawerStyle eq "Library" -> LibraryGrid(false)
                    Prefs.drawerStyle eq "Words" -> WordWall(apps)
                    else -> AppGrid(apps, Prefs.drawerSort eq "Name", tab == "All")
                }
            }
            if (Prefs.drawerSearch eq "Bottom") bar()
        }
    }
}

private val dIcon: Dp get() = baseIcon * Prefs.drawerIcon.f

@Composable
private fun AppGrid(apps: List<AppInfo>, byLetter: Boolean, suggest: Boolean) {
    val cols = if (textOnly) 2 else Prefs.drawerCols()
    val state = rememberLazyGridState()
    val headers = byLetter && Prefs.drawerHeaders()
    val picks = if (suggest && Prefs.drawerSuggest() > 0) Core.suggestions(Prefs.drawerSuggest()) else emptyList()
    val groups = remember(apps, headers) { if (headers) apps.groupBy { firstLetter(it.label) }.toSortedMap(compareBy { if (it == '#') '\uFFFF' else it }).toList() else listOf(' ' to apps) }
    Row {
        BoxWithConstraints(Modifier.weight(1f)) {
            val icon = minOf(dIcon, (maxWidth - 24.dp) / cols * .92f)
            LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), state, PaddingValues(12.dp, 4.dp, 12.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(Prefs.drawerGap().dp)) {
                if (picks.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.padding(bottom = 6.dp)) { Txt("Likely now", Modifier.padding(start = 6.dp, bottom = 8.dp), 13, LocalPal.current.dim); FlowApps(picks, cols, icon) } }
                }
                groups.forEach { (l, list) ->
                    if (headers) item("h$l", { GridItemSpan(maxLineSpan) }, "header") { Letter(l) }
                    items(list, { it.key }, contentType = { "app" }) { a -> AppTouch(a, Modifier.animateItem()) { AppCell(a, icon, Prefs.labelDrawer()) } }
                }
            }
        }
        if (byLetter && Prefs.drawerScroll() && apps.size > 20) LetterScroller(apps, state) { letter ->
            // Position of the letter's first cell, counting headers and the suggestion row.
            var n = if (picks.isNotEmpty()) 1 else 0
            if (headers) for ((l, list) in groups) { if (l == letter) break; n += list.size + 1 } else n += apps.indexOfFirst { firstLetter(it.label) == letter }.coerceAtLeast(0)
            n
        }
    }
}

@Composable
private fun Letter(l: Char) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Txt("$l", size = 13, color = p.accent, data = true, weight = 600); Box(Modifier.weight(1f).height(1.dp).background(p.line))
    }
}

@Composable
private fun FlowApps(apps: List<AppInfo>, cols: Int, icon: Dp) = Column(verticalArrangement = Arrangement.spacedBy(Prefs.drawerGap().dp)) {
    apps.chunked(cols).forEach { r -> Row { r.forEach { a -> AppTouch(a, Modifier.weight(1f)) { AppCell(a, icon, Prefs.labelDrawer()) } }; if (r.size < cols) Box(Modifier.weight((cols - r.size).toFloat())) } }
}

/** Slide along the letters to jump. The active one swells so it is not hidden under the finger. */
@Composable
private fun LetterScroller(apps: List<AppInfo>, state: LazyGridState, indexOf: (Char) -> Int) {
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    val letters = remember(apps) { apps.map { firstLetter(it.label) }.distinct().sortedBy { if (it == '#') '\uFFFF' else it } }
    var at by remember { mutableStateOf<Char?>(null) }
    val jump by rememberUpdatedState(indexOf)
    Column(
        Modifier.fillMaxHeight().width(30.dp).pointerInput(letters) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                fun go(y: Float) { val l = letters[(y / size.height * letters.size).toInt().coerceIn(letters.indices)]; if (l != at) { at = l; Ui.haptic(); scope.launch { state.scrollToItem(jump(l)) } } }
                go(d.position.y)
                while (true) { val e = awaitPointerEvent(); val c = e.changes[0]; if (!c.pressed) break; c.consume(); go(c.position.y) }
                at = null
            }
        },
        Arrangement.SpaceEvenly, Alignment.CenterHorizontally,
    ) {
        letters.forEach { l ->
            val on = l == at
            Box(Modifier.offset(x = if (on) (-44).dp else 0.dp).size(if (on) 44.dp else 18.dp).background(if (on) p.accent else Color.Transparent, CircleShape), Alignment.Center) { Txt("$l", size = if (on) 20 else 10, color = if (on) p.onAccent else p.dim, data = true, height = 1f) }
        }
    }
}

@Composable
private fun AppList(apps: List<AppInfo>) {
    val state = rememberLazyGridState()
    val byLetter = Prefs.drawerSort eq "Name"
    val p = LocalPal.current
    Row {
        LazyVerticalGrid(GridCells.Fixed(1), Modifier.weight(1f), state, PaddingValues(16.dp, 4.dp, 8.dp, 32.dp), verticalArrangement = Arrangement.spacedBy((Prefs.drawerGap() / 2).dp)) {
            items(apps.size, { apps[it].key }) { i ->
                val a = apps[i]; val l = firstLetter(a.label)
                AppTouch(a, Modifier.fillMaxWidth().animateItem()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        if (byLetter && Prefs.drawerHeaders()) Txt(if (i == 0 || firstLetter(apps[i - 1].label) != l) "$l" else "", Modifier.width(18.dp), 13, p.accent, data = true, weight = 600)
                        if (!textOnly) AppIcon(a, dIcon * .74f)
                        Column(Modifier.weight(1f)) { Txt(a.label, size = if (textOnly) Prefs.labelSize() + 3 else 16, lines = 1); app.strata.launcher.Notes.active["${a.pkg}#${a.serial}"]?.firstOrNull()?.let { Txt(it.title, size = 12, color = p.dim, lines = 1) } }
                    }
                }
            }
        }
        if (byLetter && Prefs.drawerScroll() && apps.size > 20) LetterScroller(apps, state) { l -> apps.indexOfFirst { firstLetter(it.label) == l }.coerceAtLeast(0) }
    }
}

@Composable
private fun AppPages(apps: List<AppInfo>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val cols = Prefs.drawerCols(); val icon = minOf(dIcon, maxWidth / cols * .9f)
    val rowH = icon + (if (Prefs.labelDrawer()) (Prefs.labelSize() * 1.6f).dp else 0.dp) + Prefs.drawerGap().dp
    val rows = ((maxHeight - 40.dp) / rowH).toInt().coerceAtLeast(1)
    val pages = apps.chunked(cols * rows)
    val state = rememberPagerState { pages.size }
    Column {
        HorizontalPager(state, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp), verticalAlignment = Alignment.Top) { i -> Box(Modifier.padding(top = 8.dp)) { FlowApps(pages[i], cols, icon) } }
        Txt("${state.currentPage + 1} / ${pages.size}", Modifier.fillMaxWidth().padding(8.dp), 12, LocalPal.current.dim, data = true, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** App names set in type sized by how often you use them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordWall(apps: List<AppInfo>) = FlowRow(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp, 8.dp, 18.dp, 40.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(6.dp), ) {
    val p = LocalPal.current
    apps.forEach { a ->
        val n = Core.usage[a.key]?.count ?: 0
        val s = (15 + 7 * ln(1f + n)).roundToInt().coerceAtMost(46)
        AppTouch(a) { Txt(a.label, size = s, weight = (350 + n * 25).coerceAtMost(700), color = if (n > 0) p.text else p.dim, height = 1.15f) }
    }
}

/** Automatic categories: three apps to open directly, a fourth cell that opens the whole category. */
@Composable
fun LibraryGrid(onHome: Boolean) {
    val p = LocalPal.current
    var openCat by remember { mutableStateOf<String?>(null) }
    val apps = Core.visibleApps()
    val order = compareByDescending<AppInfo> { Core.usage[it.key]?.count ?: 0 }.thenBy { it.label }
    val groups = buildList {
        Core.suggestions(8).takeIf { it.size >= 4 }?.let { add("Likely now" to it) }
        add("Recently added" to apps.sortedByDescending { it.installed }.take(8))
        apps.groupBy { it.cat }.toList().sortedByDescending { it.second.size }.forEach { (c, l) -> add(c to l.sortedWith(order)) }
    }
    val cat = groups.firstOrNull { it.first == openCat }
    if (cat != null) Column(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(cat.first, size = 22, weight = 600, color = if (onHome) Ui.onWall else p.text); IconBtn(Icons.Rounded.Close, "Back to library") { openCat = null } }
        AppGrid(cat.second, false, false)
    } else LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 32.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (onHome) item(span = { GridItemSpan(2) }) { SearchBar() }
        items(groups, { it.first }) { (name, list) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.fillMaxWidth().height(158.dp).panel(alpha = if (onHome) Prefs.surfaceAlpha.f * .7f else .8f).padding(10.dp)) {
                    val cell = minOf(maxWidth, maxHeight) / 2; val k = cell * .84f
                    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { repeat(2) { i -> Box(Modifier.size(k)) { list.getOrNull(i)?.let { a -> AppTouch(a) { AppCell(a, k, false) } } } } }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                            Box(Modifier.size(k)) { list.getOrNull(2)?.let { a -> AppTouch(a) { AppCell(a, k, false) } } }
                            Box(Modifier.size(k).then(if (list.size > 3) Modifier.tap("Open $name") { openCat = name } else Modifier), Alignment.Center) {
                                if (list.size > 3) Column { list.drop(3).take(4).chunked(2).forEach { r -> Row { r.forEach { AppIcon(it, k * .46f, Modifier.padding(1.dp)) } } } }
                            }
                        }
                    }
                }
                Txt(name, Modifier.padding(top = 5.dp), 13, if (onHome) Ui.onWall else p.dim, shadow = onHome, lines = 1)
            }
        }
    }
}
