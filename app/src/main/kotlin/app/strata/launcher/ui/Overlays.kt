package app.strata.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.strata.launcher.Actions
import app.strata.launcher.AppInfo
import app.strata.launcher.Apps
import app.strata.launcher.Core
import app.strata.launcher.Item
import app.strata.launcher.Kind
import app.strata.launcher.Notes
import app.strata.launcher.Prefs
import kotlinx.coroutines.delay

@Composable
private fun Backdrop(alpha: Float, onDismiss: () -> Unit) = Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = alpha)).pointerInput(Unit) { detectTapGestures { onDismiss() } })

// ---------------------------------------------------------------- folder

@Composable
fun FolderView(id: Long) {
    val item = Core.layout.find(id)
    if (item == null || item.kind != Kind.FOLDER) { LaunchedEffect(Unit) { Ui.folder = null }; return }
    val p = LocalPal.current
    val full = Prefs.folderFull()
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, Motion.panel()) }
    val root = Ui.root
    val o = if (root.width > 0) TransformOrigin(Ui.folderAnchor.center.x / root.width, Ui.folderAnchor.center.y / root.height) else TransformOrigin.Center
    val apps = Core.apps.let { Core.folderApps(item) }
    Box(Modifier.fillMaxSize()) {
        Backdrop(.35f * anim.value) { Ui.folder = null }
        Box(Modifier.fillMaxSize().graphicsLayer { transformOrigin = o; val s = if (Prefs.reduce()) 1f else .2f + .8f * anim.value; scaleX = s; scaleY = s; alpha = anim.value.coerceIn(0f, 1f) }, Alignment.Center) {
            Column(
                (if (full) Modifier.fillMaxSize().systemBarsPadding().padding(20.dp) else Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth().panel(corner + 6.dp, alpha = if (android.os.Build.VERSION.SDK_INT < 31) maxOf(.95f, Prefs.surfaceAlpha.f) else Prefs.surfaceAlpha.f))
                    .pointerInput(Unit) { if (!full) detectTapGestures { } }.padding(16.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    var name by remember(id) { mutableStateOf(item.title) }
                    Field(name, "Folder name", Modifier.weight(1f).padding(horizontal = 6.dp), size = if (full) 28 else 20, onAction = { Ui.view?.clearFocus() }) { name = it; Core.edit(id) { i -> i.copy(title = it) } }
                    if (item.smart.isEmpty()) IconBtn(Icons.Rounded.Add, "Add apps") { Ui.open(Ui.Sheet.PickApps("Apps in ${item.title}", item.apps, false) { l -> Core.edit(id) { it.copy(apps = l) } }) }
                    IconBtn(Icons.Rounded.Edit, "Edit folder") { Ui.open(Ui.Sheet.EditItem(id)) }
                }
                if (apps.isEmpty()) Txt("Nothing matches this folder yet", Modifier.padding(20.dp), color = p.dim)
                LazyVerticalGrid(GridCells.Fixed(if (textOnly) 1 else Prefs.folderCols()), Modifier.padding(top = 12.dp).heightIn(max = if (full) 2000.dp else 400.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(apps, { it.key }) { a -> AppTouch(a, Modifier.animateItem(), if (item.smart.isEmpty()) Drag.From.FOLDER else Drag.From.DRAWER) { AppCell(a, baseIcon.coerceAtMost(72.dp), Prefs.labelFolder()) } }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- long-press menu

private data class Row2(val icon: ImageVector, val text: String, val run: () -> Unit)

@Composable
fun MenuView(m: Ui.Menu) {
    val c = LocalContext.current
    val p = LocalPal.current
    val app = m.app; val item = m.item
    val shortcuts = remember(app?.key) { app?.let { Apps.shortcuts(it.pkg, it.user).take(5) } ?: emptyList() }
    val notes = app?.let { Notes.active["${it.pkg}#${it.serial}"].orEmpty().map { n -> shown(it, n) } }.orEmpty().take(3)
    val anim = remember(m) { Animatable(.7f) }
    LaunchedEffect(m) { anim.animateTo(1f, Motion.move()) }
    fun close(f: () -> Unit): () -> Unit = { Ui.menu = null; f() }
    val rows = buildList {
        if (item != null && !Prefs.lock()) {
            if (item.kind == Kind.BUILTIN || item.isIcon) add(Row2(Icons.Rounded.Edit, if (item.kind == Kind.APP) "Edit app" else "Edit", close { Ui.open(if (item.kind == Kind.APP) Ui.Sheet.EditApp(item.app) else Ui.Sheet.EditItem(item.id)) }))
            if (item.isWidget || item.kind == Kind.FOLDER) add(Row2(Icons.Rounded.AspectRatio, "Resize", close { Ui.resize = item.id }))
            if (item.kind == Kind.STACK) add(Row2(Icons.Rounded.AutoAwesome, "Take top widget out", close { unstack(item) }))
            add(Row2(Icons.Rounded.OpenWith, "Arrange home screen", close { Ui.editing = true }))
            add(Row2(Icons.Rounded.RemoveCircleOutline, "Remove from home", close { Core.remove(item.id); Ui.toast("Removed", undo = true) }))
        }
        if (app != null) {
            if (item == null) {
                if (!Prefs.lock()) add(Row2(Icons.Rounded.Home, "Add to home", close { Core.add(Core.appItem(app.key), Ui.homePage); Ui.toast("Added", undo = true) }))
                add(Row2(Icons.Rounded.Edit, "Edit app", close { Ui.open(Ui.Sheet.EditApp(app.key)) }))
                add(Row2(Icons.Rounded.VisibilityOff, if (Core.meta[app.key]?.hidden == true) "Unhide" else "Hide", close { Core.setMeta(app.key) { it.copy(hidden = !it.hidden) } }))
            }
            val locked = Core.meta[app.key]?.locked == true
            add(Row2(if (locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, if (locked) "Remove lock" else "Lock app", close { val f = { Core.setMeta(app.key) { it.copy(locked = !locked) } }; if (locked) Ui.unlock("Remove lock") { f() } else f() }))
            add(Row2(Icons.Rounded.Info, "App info", close { appInfo(app) }))
            add(Row2(Icons.Rounded.Delete, "Uninstall", close { uninstall(app) }))
        }
    }
    Box(Modifier.fillMaxSize()) {
        Backdrop(.3f) { Ui.menu = null }
        val d = LocalDensity.current
        val pad = with(d) { 12.dp.roundToPx() }
        val below = m.anchor.center.y < Ui.root.height * .5f
        Layout(
            {
                Column(Modifier.graphicsLayer { scaleX = anim.value; scaleY = anim.value; transformOrigin = TransformOrigin(.5f, if (below) 0f else 1f); alpha = ((anim.value - .7f) / .2f).coerceIn(0f, 1f) }.width(272.dp).panel(alpha = 1f).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                    notes.forEach { n ->
                        Row(Modifier.fillMaxWidth().tap(n.title) { Ui.menu = null; Notes.openGuarded(app!!, n.key) }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Txt(n.title, size = 14, weight = 600, lines = 1); Txt(n.text, size = 12, color = p.dim, lines = 2) }
                            if (n.clearable) IconBtn(Icons.Rounded.Close, "Dismiss") { Notes.dismiss(n.key) }
                        }
                    }
                    if (notes.isNotEmpty()) Rule()
                    shortcuts.forEach { s ->
                        Row(Modifier.fillMaxWidth().tap(s.shortLabel?.toString()) { Ui.menu = null; Actions.shortcut(s.`package`, s.id, s.userHandle, c) }.padding(start = 16.dp, end = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            Txt((s.shortLabel ?: s.longLabel ?: "").toString(), Modifier.weight(1f), 15, lines = 1)
                            if (!Prefs.lock()) IconBtn(Icons.Rounded.Add, "Add to home") { Ui.menu = null; Core.add(Item(Core.newId(), Kind.SHORTCUT, app = "${s.`package`}#${app!!.serial}", shortcutId = s.id, title = s.shortLabel?.toString().orEmpty()), Ui.homePage) }
                        }
                    }
                    if (shortcuts.isNotEmpty()) Rule()
                    rows.forEach { r -> Row(Modifier.fillMaxWidth().tap(r.text, onClick = r.run).padding(16.dp, 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ico(r.icon, null, size = 19.dp, tint = p.accent); Txt(r.text, size = 15, lines = 1) } }
                }
            },
            Modifier.fillMaxSize().systemBarsPadding(),
        ) { ms, cs ->
            val room = if (below) cs.maxHeight - m.anchor.bottom.toInt() - pad else m.anchor.top.toInt() - pad
            val pl = ms[0].measure(Constraints(maxWidth = cs.maxWidth, maxHeight = room.coerceIn(cs.maxHeight / 3, cs.maxHeight)))
            layout(cs.maxWidth, cs.maxHeight) {
                val x = (m.anchor.center.x.toInt() - pl.width / 2).coerceIn(pad, (cs.maxWidth - pl.width - pad).coerceAtLeast(pad))
                val y = if (below) m.anchor.bottom.toInt() + pad / 2 else m.anchor.top.toInt() - pl.height - pad / 2
                pl.place(x, y.coerceIn(0, (cs.maxHeight - pl.height).coerceAtLeast(0)))
            }
        }
    }
}

@Composable
fun Rule() = Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(1.dp).background(LocalPal.current.line))

private fun unstack(i: Item) {
    val top = i.stack.first()
    Core.commit(Core.layout.remove(top.id)); Core.add(top.copy(w = i.w, h = i.h), Ui.homePage)
}

// ---------------------------------------------------------------- live pill

/** Now playing, or a brief charging reading, in a capsule under the status bar. Tap to expand. */
@Composable
fun BoxScope.LivePill() {
    val media = Notes.media
    val b = Core.battery
    var showCharge by remember { mutableStateOf(false) }
    var was by remember { mutableStateOf(b.charging) }
    LaunchedEffect(b.charging) { if (b.charging && !was) { showCharge = true; delay(4000); showCharge = false }; was = b.charging }
    var open by remember { mutableStateOf(false) }
    val p = LocalPal.current
    // A focus widget already shows the countdown.
    val focus = Core.focusing && Core.layout.allItems().none { it.builtin == "focus" }
    val show = Prefs.pill() && !Ui.busy && !Ui.editing && !Drag.active && (showCharge || media?.playing == true || focus)
    AnimatedVisibility(show, Modifier.align(Alignment.TopCenter), fadeIn() + scaleIn(Motion.move(), .6f), fadeOut() + scaleOut(Motion.move(), .6f)) {
        Row(Modifier.statusBarsPadding().padding(top = 2.dp).clip(CircleShape).background(Color.Black).tap("Live activity") { open = !open }.padding(horizontal = 14.dp, vertical = 7.dp).widthIn(max = 300.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            if (showCharge) { Ico(Icons.Rounded.BatteryChargingFull, null, size = 16.dp, tint = p.accent); Txt("${b.level}%", size = 13, color = Color.White, data = true) }
            else if (focus) {
                Ico(Icons.Rounded.Timer, null, size = 16.dp, tint = p.accent); Txt("${Core.focusLeft} min", size = 13, color = Color.White, data = true)
                if (open) Txt("End", Modifier.tap("End focus session") { Core.endFocus(); open = false }, 13, p.accent, 700)
            }
            else media?.let { m ->
                m.art?.let { art -> androidx.compose.foundation.Image(remember(art) { art.asImageBitmap() }, null, Modifier.size(22.dp).clip(CircleShape)) }
                Column(Modifier.widthIn(max = if (open) 190.dp else 130.dp)) { Txt(m.title, size = 12, color = Color.White, lines = 1); if (open) Txt(m.artist, size = 11, color = Color.White.copy(alpha = .65f), lines = 1) }
                if (open) { Ico(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", Modifier.tap { m.controller?.transportControls?.run { if (m.playing) pause() else play() } }, tint = Color.White); Ico(Icons.Rounded.SkipNext, "Next", Modifier.tap { m.controller?.transportControls?.skipToNext() }, tint = Color.White) }
                else Bars(p.accent)
            }
        }
    }
}

@Composable
fun Bars(color: Color) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "bars")
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), "x")
    Canvas(Modifier.size(16.dp, 12.dp)) { for (i in 0..3) { val h = size.height * (.3f + .7f * kotlin.math.abs(kotlin.math.sin((x * 6.283f) * (1 + i % 2) + i))); drawLine(color, Offset((i + .5f) * size.width / 4, size.height), Offset((i + .5f) * size.width / 4, size.height - h), 2.dp.toPx()) } }
}

// ---------------------------------------------------------------- pause, permissions, toast

/** A breath before opening apps you have chosen to slow down. */
@Composable
fun PauseView(x: Ui.Pause) {
    val p = LocalPal.current; val c = LocalContext.current
    val a = remember(x) { Animatable(0f) }
    LaunchedEffect(x) { a.animateTo(1f, tween(x.seconds * 1000, easing = LinearEasing)) }
    val opens = Core.usage[x.app.key]?.count ?: 0
    Column(Modifier.fillMaxSize().background(p.bg.copy(alpha = .97f)).pointerInput(Unit) { detectTapGestures { } }.systemBarsPadding().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(200.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawArc(p.raised, 0f, 360f, false, style = Stroke(6.dp.toPx())); drawArc(p.accent, -90f, 360 * a.value, false, style = Stroke(6.dp.toPx())) }
            AppIcon(x.app, 84.dp)
        }
        Txt("Open ${x.app.label}?", Modifier.padding(top = 28.dp), 24, weight = 600, align = TextAlign.Center)
        x.note?.let { Txt(it, Modifier.padding(top = 6.dp), 16, p.accent, 600, align = TextAlign.Center) }
        Txt(if (opens == 1) "Opened once so far" else "Opened $opens times so far", Modifier.padding(top = 6.dp, bottom = 28.dp), color = p.dim)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Not now", primary = true) { Ui.pause = null }
            if (a.value >= 1f) Btn("Open") { Ui.pause = null; x.open() }
        }
    }
}

@Composable
fun GrantView(g: Ui.Grant) {
    val c = LocalContext.current; val p = LocalPal.current
    val (title, text, intent) = when (g) {
        Ui.Grant.KEYS -> Triple("Let Strata press system buttons", "Android only lets accessibility services lock the screen, open recents, show the power menu or take screenshots. Turn on “Strata system buttons” in the next screen. It cannot read your screen.", Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        Ui.Grant.NOTES -> Triple("Show badges and media", "Badges, notification previews and now playing need notification access. Strata has no internet permission, so nothing it sees can leave the phone.", Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        Ui.Grant.DEFAULT -> Triple("Make Strata your home app", "App shortcuts and the home button only work once Strata is the default.", null)
        Ui.Grant.USAGE -> Triple("Show screen time", "The screen time widget reads Android's own usage totals.", Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        Ui.Grant.WRITE -> Triple("Control brightness", "Android asks for this separately before an app may change brightness.", Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${c.packageName}")))
    }
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        Backdrop(.45f) { Ui.grant = null }
        Column(Modifier.navigationBarsPadding().padding(12.dp).widthIn(max = 480.dp).fillMaxWidth().panel(alpha = .98f).padding(22.dp)) {
            Txt(title, size = 20, weight = 600); Txt(text, Modifier.padding(top = 8.dp, bottom = 18.dp), color = p.dim)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { Btn("Not now") { Ui.grant = null }; Btn("Open settings", primary = true) { Ui.grant = null; if (intent == null) requestDefault(c) else Actions.open(c, intent) } }
        }
    }
}

fun requestDefault(c: Context) {
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val rm = c.getSystemService(android.app.role.RoleManager::class.java)
        val a = Ui.activity
        if (a != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
            @Suppress("DEPRECATION") a.startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 77); return
        }
    }
    Actions.open(c, Intent(Settings.ACTION_HOME_SETTINGS))
}
fun isDefault(c: Context) = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName

@Composable
fun BoxScope.Toast() {
    AnimatedVisibility(Ui.toastText != null, Modifier.align(Alignment.BottomCenter), fadeIn() + scaleIn(initialScale = .9f), fadeOut()) {
        var last by remember { mutableStateOf("") }
        Ui.toastText?.let { last = it }
        val p = LocalPal.current
        Row(Modifier.navigationBarsPadding().padding(bottom = 120.dp).panel(22.dp, alpha = .98f).padding(start = 18.dp, end = if (Ui.toastUndo) 6.dp else 18.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Txt(last, Modifier.padding(vertical = 12.dp).widthIn(max = 260.dp))
            if (Ui.toastUndo) Box(Modifier.tap("Undo") { Core.undo(); Ui.toastText = null }.padding(12.dp)) { Txt("Undo", color = p.accent, weight = 700) }
        }
    }
}
