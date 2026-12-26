package app.strata.launcher.ui

import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.strata.launcher.Prefs
import kotlin.math.roundToInt

@Composable
fun Ico(v: ImageVector, label: String?, modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = LocalPal.current.text) =
    Image(rememberVectorPainter(v), label, modifier.size(size), colorFilter = ColorFilter.tint(tint))

/** Clickable without ripple, with a haptic tick. */
@Composable
fun Modifier.tap(label: String? = null, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val f by rememberUpdatedState(onClick)
    return clickable(remember { MutableInteractionSource() }, null, enabled, label, Role.Button) { Ui.haptic(); f() }
}

@Composable
fun IconBtn(v: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(modifier.size(44.dp).clip(CircleShape).background(if (on) p.accent else Color.Transparent).tap(label, enabled, onClick), Alignment.Center) {
        Ico(v, label, tint = (if (on) p.onAccent else p.text).copy(alpha = if (enabled) 1f else .3f))
    }
}

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, primary: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(corner.coerceAtMost(22.dp))
    Row(
        modifier.defaultMinSize(minHeight = 44.dp).clip(shape).background(if (primary) p.accent else p.raised).tap(text, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        val c = if (primary) p.onAccent else p.text
        if (icon != null) Ico(icon, null, size = 18.dp, tint = c)
        Txt(text, color = c, weight = 600, lines = 1)
    }
}

@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    val x by animateDpAsState(if (on) 22.dp else 4.dp, Motion.move(), label = "toggle")
    val track by animateColorAsState(if (on) p.accent else p.raised, label = "track")
    Box(
        Modifier.size(46.dp, 28.dp).clip(CircleShape).background(track).border(1.dp, p.line, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Switch, onClickLabel = label) { Ui.haptic(); onChange(!on) },
        Alignment.CenterStart,
    ) { Box(Modifier.offset(x = x).size(20.dp).background(if (on) p.onAccent else p.dim, CircleShape)) }
}

/**
 * Slider drawn as a ruler. Vertical swipes pass through so lists stay scrollable, and it ticks on each step.
 */
@Composable
fun Ruler(value: Int, range: IntRange, label: String, modifier: Modifier = Modifier, default: Int? = null, onChange: (Int) -> Unit) {
    val p = LocalPal.current
    val v by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val span = (range.last - range.first).coerceAtLeast(1)
    Canvas(
        modifier.fillMaxWidth().height(36.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat())
                setProgress { change(it.roundToInt().coerceIn(range)); true }
            }
            .pointerInput(range) {
                fun at(x: Float) { val n = (range.first + x / size.width * span).roundToInt().coerceIn(range); if (n != v) { if (span <= 20 || n % 5 == 0) Ui.haptic(); change(n) } }
                awaitEachGesture {
                    val d = awaitFirstDown()
                    var up = true
                    val s = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> up = false; c.consume(); at(c.position.x) }
                    if (s != null) horizontalDrag(s.id) { it.consume(); at(it.position.x) }
                    else if (up && currentEvent.changes.all { !it.pressed && !it.isConsumed }) at(d.position.x)
                }
            },
    ) {
        val n = if (span <= 40) span else 40
        val base = size.height * .78f
        val here = (value - range.first) / span.toFloat()
        for (i in 0..n) {
            val f = i / n.toFloat()
            val major = i % 5 == 0
            drawLine(if (f <= here) p.accent else p.dim.copy(alpha = .45f), Offset(f * size.width, base), Offset(f * size.width, base - (if (major) 12 else 7).dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
        }
        if (default != null) { val x = (default - range.first) / span.toFloat() * size.width; drawCircle(p.dim, 2.dp.toPx(), Offset(x, base + 5.dp.toPx())) }
        drawLine(p.accent, Offset(here * size.width, base + 3.dp.toPx()), Offset(here * size.width, size.height * .12f), 4.dp.toPx(), StrokeCap.Round)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(options: List<String>, value: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) = FlowRow(modifier, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
    options.forEach { Chip(it, it == value) { onPick(it) } }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val bg by animateColorAsState(if (on) p.accent else p.raised, label = "chip")
    Box(modifier.clip(RoundedCornerShape(corner.coerceAtMost(17.dp))).background(bg).tap(text, onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp), Alignment.Center) {
        Txt(text, size = 13, color = if (on) p.onAccent else p.text, weight = if (on) 600 else null, lines = 1)
    }
}

@Composable
fun Field(
    value: String, hint: String, modifier: Modifier = Modifier, single: Boolean = true, size: Int = 16, action: ImeAction = ImeAction.Done, caps: Boolean = false,
    onAction: () -> Unit = {}, trailing: @Composable RowScope.() -> Unit = {}, leading: @Composable RowScope.() -> Unit = {}, onChange: (String) -> Unit,
) {
    val p = LocalPal.current
    // Text put here from outside gets the cursor after it, ready to go on typing.
    var held by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val now = if (held.text == value) held else TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        now, { val changed = it.text != value; held = it; if (changed) onChange(it.text) }, modifier, singleLine = single,
        textStyle = TextStyle(p.text, (size * Prefs.fontScale.f).sp, FontWeight(Prefs.fontWeight()), fontFamily = LocalFont.current),
        cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(if (caps) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, imeAction = if (single) action else ImeAction.Default),
        keyboardActions = KeyboardActions { onAction() },
    ) { inner ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            leading()
            Box(Modifier.weight(1f)) { if (value.isEmpty()) Txt(hint, size = size, color = p.dim, lines = 1); inner() }
            trailing()
        }
    }
}

@Composable
fun BoxField(value: String, hint: String, modifier: Modifier = Modifier, single: Boolean = true, onAction: () -> Unit = {}, onChange: (String) -> Unit) =
    Field(value, hint, modifier.fillMaxWidth().panel(corner.coerceAtMost(16.dp), LocalPal.current.raised, 1f).padding(14.dp), single, onAction = onAction, onChange = onChange)

val swatches = listOf(
    0xFFF0644C, 0xFFF08A3C, 0xFFE2A869, 0xFFE4D65B, 0xFFA9CF54, 0xFF52C79A, 0xFF6CCBD0, 0xFF7BA4FF, 0xFFBE9CF5, 0xFFF08BB0, 0xFFFFFFFF, 0xFFA8ADB3, 0xFF5A626B, 0xFF1F262D, 0xFF000000,
).map { it.toInt() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Swatches(value: Int, onPick: (Int) -> Unit) {
    val p = LocalPal.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.height(36.dp).clip(CircleShape).background(if (value == 0) p.accent else p.raised).tap("Follow theme") { onPick(0) }.padding(horizontal = 12.dp), Alignment.Center) { Txt("Auto", size = 13, color = if (value == 0) p.onAccent else p.text) }
        (if (value != 0 && value !in swatches) listOf(value) + swatches else swatches).forEach { c ->
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(c)).border(1.dp, p.line, CircleShape).tap("Colour ${Integer.toHexString(c)}") { onPick(c) }, Alignment.Center) {
                if (c == value) Ico(Icons.Rounded.Check, null, size = 18.dp, tint = if (app.strata.launcher.IconRenderer.luma(c) > .5f) Color.Black else Color.White)
            }
        }
        Box(Modifier.height(36.dp).clip(CircleShape).background(p.raised).tap("Custom colour") { Ui.open(Ui.Sheet.PickColor("Custom colour", value, onPick)) }.padding(horizontal = 12.dp), Alignment.Center) { Txt("Custom", size = 13) }
    }
}

@Composable
fun Label(s: String, modifier: Modifier = Modifier) = Txt(s, modifier.padding(top = 18.dp, bottom = 6.dp), size = 13, color = LocalPal.current.accent, weight = 600)

@Composable
fun Line(title: String, desc: String = "", icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) =
    Row(modifier.fillMaxWidth().then(if (onClick != null) Modifier.tap(title, onClick = onClick) else Modifier).padding(PaddingValues(vertical = 11.dp)), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (icon != null) Ico(icon, null, tint = LocalPal.current.accent)
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Txt(title, size = 15); if (desc.isNotEmpty()) Txt(desc, size = 12, color = LocalPal.current.dim)
        }
        trailing()
    }

/** With a physical keyboard attached, some input methods claim nearly the whole screen while showing nothing. Making room for that would leave none for us. */
private class RealKeyboard(val ime: androidx.compose.foundation.layout.WindowInsets) : androidx.compose.foundation.layout.WindowInsets by ime {
    override fun getBottom(density: androidx.compose.ui.unit.Density) = realKeyboard(ime.getBottom(density), Ui.root.height)
}
internal fun realKeyboard(claim: Int, screen: Float) = if (screen > 0 && claim > screen * .7f) 0 else claim

@Composable
fun Modifier.keyboardPadding(): Modifier {
    val ime = androidx.compose.foundation.layout.WindowInsets.ime
    return windowInsetsPadding(remember(ime) { RealKeyboard(ime) })
}
