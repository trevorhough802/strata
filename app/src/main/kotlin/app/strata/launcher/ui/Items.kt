package app.strata.launcher.ui

import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.CleaningServices
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.strata.launcher.Act
import app.strata.launcher.Actions
import app.strata.launcher.AppInfo
import app.strata.launcher.Apps
import app.strata.launcher.Core
import app.strata.launcher.Item
import app.strata.launcher.Kind
import app.strata.launcher.LiveIcons
import app.strata.launcher.Notes
import app.strata.launcher.Prefs
import app.strata.launcher.Shapes
import kotlin.math.abs

val textOnly get() = Prefs.iconStyle eq "Text only"

fun LayoutCoordinates.rootRect(): Rect = if (!isAttached) Rect.Zero else Rect(localToRoot(Offset.Zero), localToRoot(Offset(size.width.toFloat(), size.height.toFloat())))

/** Tap, double tap, long press and per-icon swipes, without getting in the way of the pager or home gestures. */
fun Modifier.itemTouch(label: String, onTap: () -> Unit, onLong: () -> Unit, onDouble: (() -> Unit)? = null, onUp: (() -> Unit)? = null, onDown: (() -> Unit)? = null): Modifier = composed {
    val tap by rememberUpdatedState(onTap); val long by rememberUpdatedState(onLong)
    val dbl by rememberUpdatedState(onDouble); val up by rememberUpdatedState(onUp); val down by rememberUpdatedState(onDown)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) .92f else 1f, Motion.move(), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
        .semantics(mergeDescendants = true) {
            contentDescription = label; role = Role.Button
            onClick { tap(); true }; onLongClick { long(); true }
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val d = awaitFirstDown(requireUnconsumed = false)
                pressed = true
                var result = ""
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (result.isEmpty()) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == d.id }
                        val m = if (c == null) Offset.Zero else c.position - d.position
                        result = when {
                            c == null || e.changes.size > 1 || c.isConsumed -> "cancel"
                            // Distance first: when frames drop, a flick can arrive as just a touch and a lift.
                            m.getDistance() < viewConfiguration.touchSlop -> if (c.pressed) "" else { c.consume(); "tap" }
                            abs(m.y) > abs(m.x) && m.y < 0 && up != null -> { c.consume(); "up" }
                            abs(m.y) > abs(m.x) && m.y > 0 && down != null -> { c.consume(); "down" }
                            else -> "cancel"
                        }
                    }
                }
                pressed = false
                when (result) {
                    "" -> { Ui.haptic(true); long() }
                    "tap" -> {
                        val second = if (dbl != null) withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown(false) } else null
                        if (second != null) { second.consume(); dbl?.invoke() } else tap()
                    }
                    "up" -> { Ui.haptic(); up?.invoke() }
                    "down" -> { Ui.haptic(); down?.invoke() }
                }
                if (result != "cancel") while (currentEvent.changes.any { it.pressed }) awaitPointerEvent().changes.forEach { it.consume() }
            }
        }
}

@Composable
fun AppIcon(app: AppInfo, size: Dp, modifier: Modifier = Modifier) {
    val base = LocalIcons.current
    // A clock face is a new picture every minute; everything else at most daily.
    val spec = if (base.live && LiveIcons.isClock(app.pkg)) base.copy(day = 1000 + (Core.minute / 60000 % 1440).toInt()) else base
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(8)
    val meta = Core.meta[app.key]
    // Keep the old face until the next is drawn, so a ticking clock never blinks.
    var bmp by remember(app.key, base, px, meta?.icon, meta?.rawIcon) { mutableStateOf(Apps.cached(app.key, spec, px)) }
    LaunchedEffect(app.key, spec, px, meta?.icon, meta?.rawIcon) { Apps.icon(app, spec, px)?.let { bmp = it } }
    Box(modifier.size(size), Alignment.Center) { bmp?.let { Image(it, null, Modifier.size(size), alpha = Prefs.iconAlpha.f * if (Core.heldBack(app.key)) .28f else 1f) } }
}

@Composable
fun Badge(count: Int, size: Dp, modifier: Modifier) {
    if (count <= 0 || Prefs.badge eq "Off") return
    val p = LocalPal.current
    val c = Prefs.badgeColor().takeIf { it != 0 }?.let(::Color) ?: p.accent
    val k = size * .32f * Prefs.badgeSize.f
    if (Prefs.badge eq "Dot") Box(modifier.size(k * .7f).background(c, CircleShape))
    else Box(modifier.defaultMinSize(k, k).background(c, CircleShape).padding(horizontal = k * .22f), Alignment.Center) {
        Txt(if (count > 99) "99+" else "$count", size = (k.value * .62f).toInt().coerceAtLeast(7), weight = 700, color = if (c.luminance() > .4f) Color(0xFF14171A) else Color.White, height = 1.1f)
    }
}
private fun Color.luminance() = .299f * red + .587f * green + .114f * blue

val badgeAlign get() = when (Prefs.badgePos()) { "Top left" -> Alignment.TopStart; "Bottom right" -> Alignment.BottomEnd; "Bottom left" -> Alignment.BottomStart; else -> Alignment.TopEnd }

@Composable
fun NameLabel(text: String, modifier: Modifier = Modifier, onWallpaper: Boolean = true, size: Int = Prefs.labelSize(), align: TextAlign = TextAlign.Center) {
    val c = Prefs.labelColor().takeIf { it != 0 }?.let(::Color) ?: if (onWallpaper) Ui.onWall else LocalPal.current.text
    Txt(text, modifier, size, c, lines = Prefs.labelLines(), align = align, shadow = onWallpaper && Prefs.labelShadow(), height = 1.2f)
}

/** Icon (or bare name in text-only style), badge and label. */
@Composable
fun AppCell(app: AppInfo, icon: Dp, label: Boolean, modifier: Modifier = Modifier, onWallpaper: Boolean = false) {
    val meta = Core.meta[app.key]
    val n = if (Core.heldBack(app.key)) 0 else Notes.countFor(app)
    if (textOnly) return Box(modifier.padding(horizontal = 6.dp), Alignment.CenterStart) {
        NameLabel(app.label + if (n > 0) "  •" else "", onWallpaper = onWallpaper, align = TextAlign.Start)
    }
    Column(modifier, Arrangement.Center, Alignment.CenterHorizontally) {
        Box {
            AppIcon(app, icon)
            Badge(n, icon, Modifier.align(badgeAlign))
            if (app.work) Marker("W", icon, Modifier.align(Alignment.BottomStart))
            if (meta?.locked == true) Box(Modifier.align(Alignment.BottomEnd).size(icon * .32f).background(LocalPal.current.surface, CircleShape), Alignment.Center) { Ico(Icons.Rounded.Lock, "Locked", size = icon * .2f) }
        }
        if (label) NameLabel(app.label, Modifier.padding(top = 3.dp, start = 2.dp, end = 2.dp), onWallpaper)
    }
}

@Composable
private fun Marker(s: String, icon: Dp, m: Modifier) = Box(m.size(icon * .32f).background(LocalPal.current.accent, CircleShape), Alignment.Center) {
    Txt(s, size = (icon.value * .17f).toInt().coerceAtLeast(6), color = LocalPal.current.onAccent, weight = 700, height = 1f)
}

val baseIcon get() = 54.dp * Prefs.iconSize.f

// ---------------------------------------------------------------- folders

@Composable
fun FolderFace(item: Item, size: Dp, modifier: Modifier = Modifier) {
    val apps = Core.folderApps(item)
    val style = Prefs.folderPreview()
    if (style == "Cover" && apps.isNotEmpty()) return Box(modifier.size(size)) {
        AppIcon(apps[0], size)
        Box(Modifier.align(Alignment.BottomEnd).size(size * .3f).background(LocalPal.current.accent, CircleShape), Alignment.Center) {
            Txt("${apps.size}", size = (size.value * .15f).toInt().coerceAtLeast(6), color = LocalPal.current.onAccent, weight = 700, height = 1f)
        }
    }
    val tint = (item.color.takeIf { it != 0 } ?: Prefs.folderColor().takeIf { it != 0 })?.let(::Color) ?: LocalPal.current.surface
    val shape = remember(Prefs.iconShape(), Prefs.superN()) { Shapes.compose(Prefs.iconShape().let { if (it == "None") "Rounded" else it }, Prefs.superN() / 10f) }
    val body = size * app.strata.launcher.IconRenderer.INSET
    Box(modifier.size(size), Alignment.Center) {
        Box(Modifier.size(body).clip(shape).background(tint.copy(alpha = Prefs.folderAlpha.f)).then(if (Prefs.hairlines()) Modifier.border(1.dp, Color.White.copy(alpha = .16f), shape) else Modifier), Alignment.Center) {
            when (style) {
                "Fan" -> apps.take(3).forEachIndexed { i, a -> AppIcon(a, body * .5f, Modifier.graphicsLayer { rotationZ = (i - 1) * 16f; translationX = (i - 1) * body.toPx() * .17f; translationY = abs(i - 1) * body.toPx() * .05f }) }
                "Stack" -> apps.take(3).reversed().forEachIndexed { i, a -> val k = 3 - i - 1; AppIcon(a, body * (.6f - k * .08f), Modifier.offset(y = body * (-.13f * k + .08f))) }
                "Line" -> androidx.compose.foundation.layout.Row { apps.take(3).forEach { AppIcon(it, body * .27f) } }
                else -> {
                    val n = if (style == "Grid 2x2") 2 else 3
                    val k = body * (if (n == 2) .34f else .24f)
                    Column(verticalArrangement = Arrangement.spacedBy(body * .02f)) {
                        apps.take(n * n).chunked(n).forEach { r -> androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(body * .02f)) { repeat(n) { i -> r.getOrNull(i)?.let { AppIcon(it, k) } ?: Spacer(Modifier.size(k)) } } }
                    }
                }
            }
        }
        val count = apps.sumOf { Notes.countFor(it) }
        Badge(count, size, Modifier.align(badgeAlign))
    }
}

fun actionIcon(a: Act): ImageVector =
    when (a.id) {
        "drawer" -> ActionIcons.apps; "search", "palette" -> ActionIcons.search; "torch" -> ActionIcons.torch; "lock" -> ActionIcons.lock; "studio" -> ActionIcons.tune
        "scene", "scenes", "scene_next" -> ActionIcons.layers; "url" -> ActionIcons.link; "play", "next", "prev" -> ActionIcons.play; "mode" -> ActionIcons.contrast
        "undo" -> ActionIcons.undo; "camera" -> ActionIcons.camera; "power" -> ActionIcons.power; "timer", "alarm", "focus", "focus_end", "focus_setup", "wait" -> ActionIcons.timer; "control" -> ActionIcons.dash
        "pie" -> Icons.Rounded.DonutLarge; "surprise" -> Icons.Rounded.Casino; "look", "looks" -> Icons.Rounded.Palette; "wallpaper", "wallpaper_new" -> Icons.Rounded.Wallpaper
        "cleanup" -> Icons.Rounded.CleaningServices; "app" -> ActionIcons.apps
        else -> ActionIcons.bolt
    }

@Composable
fun ActionFace(a: Act, size: Dp) {
    val shape = remember(Prefs.iconShape(), Prefs.superN()) { Shapes.compose(Prefs.iconShape(), Prefs.superN() / 10f) }
    Box(Modifier.size(size), Alignment.Center) {
        Box(Modifier.size(size * .92f).clip(shape).background(LocalPal.current.raised), Alignment.Center) { Ico(actionIcon(a), null, size = size * .42f, tint = LocalPal.current.accent) }
    }
}

@Composable
private fun ShortcutFace(item: Item, size: Dp) {
    val spec = LocalIcons.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    var bmp by remember(item.shortcutId, spec, px) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(item.shortcutId, spec, px) { bmp = Apps.shortcutIcon(item, spec, px) }
    Box(Modifier.size(size)) {
        bmp?.let { Image(it, null, Modifier.size(size)) } ?: ActionFace(Act("app"), size)
        Core.apps.firstOrNull { it.pkg == item.app.substringBefore('#') }?.let { AppIcon(it, size * .36f, Modifier.align(Alignment.BottomEnd)) }
    }
}

fun itemTitle(i: Item): String = when (i.kind) {
    Kind.APP -> i.title.ifEmpty { Core.appIndex[i.app]?.label ?: "Missing app" }
    Kind.ACTION -> i.title.ifEmpty { Actions.title(i.act) }
    Kind.FOLDER -> i.title.ifEmpty { "Folder" }
    Kind.BUILTIN -> Builtins.byId[i.builtin]?.name ?: "Widget"
    Kind.WIDGET -> "Widget"; Kind.STACK -> "Widget stack"
    else -> i.title
}

/** Run whatever tapping this item does. */
fun activate(i: Item, c: Context, bounds: Rect) {
    when (i.kind) {
        Kind.APP -> Core.appIndex[i.app]?.let { Actions.launch(it, c, bounds.toAndroid()) } ?: Ui.toast("That app is not installed")
        Kind.SHORTCUT -> Actions.shortcut(i, c, bounds.toAndroid())
        Kind.ACTION -> Actions.run(i.act, c)
        Kind.FOLDER -> if (Prefs.folderPreview eq "Cover") Core.folderApps(i).firstOrNull()?.let { Actions.launch(it, c, bounds.toAndroid()) } ?: openFolder(i, bounds) else openFolder(i, bounds)
        else -> {}
    }
}
fun openFolder(i: Item, b: Rect) { Ui.folderAnchor = b; Ui.folder = i.id }

/** One thing on a page or in the dock, with touch handling, edit decorations and drag ghosting. */
@Composable
fun ItemView(item: Item, modifier: Modifier, icon: Dp, label: Boolean) {
    val c = LocalContext.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val bounds = { coords?.rootRect() ?: Rect(Ui.pointer, Size(1f, 1f)) }
    val ghost = Drag.item?.id == item.id && Drag.active
    val merge = Drag.merge == item.id
    val selected = item.id in Ui.selected
    val s by animateFloatAsState(if (merge) 1.14f else 1f, Motion.move(), label = "merge")
    val jig = if (Ui.editing && Prefs.jiggle() && !Prefs.reduce()) {
        val t = rememberInfiniteTransition(label = "jiggle")
        t.animateFloat(-1f, 1f, infiniteRepeatable(tween(130 + (item.id % 5).toInt() * 9, easing = LinearEasing), RepeatMode.Reverse), label = "j").value
    } else 0f
    val long = {
        if (Prefs.lock()) { if (item.isIcon) Ui.menu = Ui.Menu(item, Core.appIndex[item.app], bounds(), true) }
        else { Drag.arm(item, bounds(), Drag.From.HOME); if (!Ui.editing) Ui.menu = Ui.Menu(item, Core.appIndex[item.app].takeIf { item.kind == Kind.APP }, bounds(), true) }
    }
    Box(modifier.graphicsLayer { alpha = if (ghost) .28f else 1f; scaleX = s; scaleY = s; rotationZ = jig * if (item.isWidget) .5f else 1.8f }) {
        if (item.isWidget) {
            Box(Modifier.fillMaxSize().padding(4.dp).onGloballyPositioned { coords = it }) { WidgetBody(item, Modifier.fillMaxSize(), long) }
            // Widgets take their own touches, so while editing a cover catches them instead.
            if (Ui.editing) Box(Modifier.fillMaxSize().itemTouch(itemTitle(item), { toggle(item) }, long))
        } else {
            val meta = Core.meta[item.app]
            fun act(own: Act, shared: Act?) = own.takeIf { !it.isNone } ?: shared?.takeIf { !it.isNone && item.kind == Kind.APP }
            val up = act(item.swipeUp, meta?.swipeUp); val down = act(item.swipeDown, meta?.swipeDown); val dbl = act(Act.NONE, meta?.doubleTap)
            val folderUp: (() -> Unit)? = if (item.kind == Kind.FOLDER && Prefs.folderPreview eq "Cover") ({ openFolder(item, bounds()) }) else null
            Column(
                Modifier.fillMaxSize().itemTouch(
                    itemTitle(item), { if (Ui.editing) toggle(item) else activate(item, c, bounds()) }, long,
                    dbl?.takeIf { !Ui.editing }?.let { { Actions.run(it, c) } }, (up?.let { { Actions.run(it, c) } } ?: folderUp).takeIf { !Ui.editing }, down?.takeIf { !Ui.editing }?.let { { Actions.run(it, c) } },
                ),
                Arrangement.Center, if (textOnly) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                if (textOnly) NameLabel(itemTitle(item), Modifier.padding(horizontal = 8.dp).onGloballyPositioned { coords = it }, align = TextAlign.Start)
                else {
                    Box(Modifier.onGloballyPositioned { coords = it }) {
                        when (item.kind) {
                            Kind.APP -> Core.apps.let { Core.appIndex[item.app] }?.let { AppCell(it, icon, false) } ?: Box(Modifier.size(icon).padding(4.dp).border(1.dp, Ui.onWall.copy(alpha = .4f), CircleShape))
                            Kind.FOLDER -> FolderFace(item, icon)
                            Kind.SHORTCUT -> ShortcutFace(item, icon)
                            else -> ActionFace(item.act, icon)
                        }
                    }
                    if (label) NameLabel(itemTitle(item), Modifier.padding(top = 3.dp, start = 2.dp, end = 2.dp))
                }
            }
        }
        if (Ui.editing && !ghost) EditMarks(item, selected)
    }
}

private fun toggle(i: Item) { if (!Ui.selected.remove(i.id)) Ui.selected += i.id }

@Composable
private fun BoxScope.EditMarks(item: Item, selected: Boolean) {
    val p = LocalPal.current
    if (selected) Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(22.dp).background(p.accent, CircleShape), Alignment.Center) { Ico(Icons.Rounded.Check, "Selected", size = 15.dp, tint = p.onAccent) }
    else Box(Modifier.align(Alignment.TopStart).size(26.dp).tap("Remove ${itemTitle(item)}") { Core.remove(item.id) }.padding(2.dp).background(p.raised, CircleShape).border(1.dp, p.line, CircleShape), Alignment.Center) {
        Ico(Icons.Rounded.Remove, null, size = 14.dp)
    }
}

/** Lays items out on a cols x rows grid and animates them between cells. */
@Composable
fun GridPage(items: List<Item>, cols: Int, rows: Int, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val w = maxWidth / cols; val h = maxHeight / rows
    val lines = Prefs.labelLines() * Prefs.labelSize() * 1.35f * Prefs.fontScale.f
    val label = Prefs.labelHome()
    val icon = minOf(baseIcon, w * .96f, (h - if (label) lines.dp else 0.dp).coerceAtLeast(20.dp))
    val d = LocalDensity.current
    items.forEach { i ->
        androidx.compose.runtime.key(i.id) {
            val pos by androidx.compose.animation.core.animateIntOffsetAsState(with(d) { androidx.compose.ui.unit.IntOffset((w * i.x).roundToPx(), (h * i.y).roundToPx()) }, Motion.move(), label = "cell")
            ItemView(i, Modifier.offset { pos }.size(w * i.w, h * i.h), icon, label)
        }
    }
}
