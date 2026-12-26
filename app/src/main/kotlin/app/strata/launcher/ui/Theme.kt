package app.strata.launcher.ui

import android.os.Build
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.strata.launcher.Core
import app.strata.launcher.IconPacks
import app.strata.launcher.IconSpec
import app.strata.launcher.Prefs
import app.strata.launcher.R
import java.util.Calendar

/** Colours in use right now. [bg] is the deepest layer, [raised] sits on [surface]. */
data class Pal(val dark: Boolean, val bg: Color, val surface: Color, val raised: Color, val line: Color, val text: Color, val dim: Color, val accent: Color, val onAccent: Color)

val LocalPal = staticCompositionLocalOf { Minerals.pal("Sulphur", true, false, 0) }
val LocalFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }
val LocalIcons = staticCompositionLocalOf { IconSpec() }

object Minerals {
    /** Dark ground, dark accent, light ground, light accent. */
    private class M(val dg: Long, val da: Long, val lg: Long, val la: Long)
    private val table = mapOf(
        "Sulphur" to M(0xFF171D23, 0xFFE4D65B, 0xFFEDEFE9, 0xFF7A6C00),
        "Malachite" to M(0xFF121D1A, 0xFF52C79A, 0xFFE8F0EC, 0xFF0B7352),
        "Cinnabar" to M(0xFF211A1C, 0xFFF0644C, 0xFFF3EDEC, 0xFFB5341F),
        "Azurite" to M(0xFF131A2A, 0xFF7BA4FF, 0xFFEBEFF7, 0xFF2754C5),
        "Amethyst" to M(0xFF1D1927, 0xFFBE9CF5, 0xFFF0EDF6, 0xFF6C41B4),
        "Rhodonite" to M(0xFF231920, 0xFFF08BB0, 0xFFF6EDF1, 0xFFAA2F61),
        "Verdigris" to M(0xFF122023, 0xFF6CCBD0, 0xFFE8F1F1, 0xFF0C6D74),
        "Sandstone" to M(0xFF221D18, 0xFFE2A869, 0xFFF3EEE7, 0xFF8D5614),
        "Basalt" to M(0xFF161616, 0xFFECECEC, 0xFFF2F2F2, 0xFF1C1C1C),
    )
    fun pal(name: String, dark: Boolean, black: Boolean, accent: Int, wall: Pair<Color, Color>? = null, own: Int = 0): Pal {
        val m = table[name] ?: table.getValue("Sulphur")
        val ground = if (dark && black) Color.Black else if (own != 0) tame(Color(own), dark) else wall?.first ?: Color(if (dark) m.dg else m.lg)
        val acc = if (accent != 0) Color(accent) else wall?.second ?: Color(if (dark) m.da else m.la)
        val ink = lerp(if (dark) Color.White else Color(0xFF101214), ground, .06f)
        return Pal(
            dark, ground, lerp(ground, ink, if (dark) .055f else .0f).let { if (dark) it else lerp(it, Color.White, .55f) },
            lerp(ground, ink, if (dark) .12f else .07f), ink.copy(alpha = if (dark) .14f else .16f), ink, lerp(ink, ground, .36f), acc,
            if (acc.luminance() > .4f) Color(0xFF14171A) else Color.White,
        )
    }
}

/** Any colour can be the background: it keeps its hue but is pulled dark or light enough for text to read. */
internal fun tame(c: Color, dark: Boolean): Color {
    val to = if (dark) Color.Black else Color.White
    var k = 0f
    while (k < 1f && lerp(c, to, k).luminance().let { if (dark) it > .045f else it < .72f }) k += .04f
    return lerp(c, to, k.coerceAtMost(1f)).copy(alpha = 1f)
}

object Motion {
    private val k get() = Prefs.speed().coerceAtLeast(1) / 100f
    fun ms(base: Int) = (base / k).toInt()
    fun <T> move(): FiniteAnimationSpec<T> = if (Prefs.reduce()) tween(1) else spring(dampingRatio = .82f, stiffness = 480f * k * k)
    fun <T> panel(): AnimationSpec<T> = if (Prefs.reduce()) tween(ms(120)) else spring(dampingRatio = .95f, stiffness = 420f * k * k)
    fun <T> fade(): FiniteAnimationSpec<T> = tween(ms(180))
}

@OptIn(ExperimentalTextApi::class)
object Fonts {
    private fun variable(id: Int) = FontFamily(listOf(300, 400, 500, 600, 700, 800).map { Font(id, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
    private val cache = HashMap<String, FontFamily>()
    fun get(n: String): FontFamily = cache.getOrPut(n) {
        when (n) {
            "Instrument Sans" -> variable(R.font.instrument); "JetBrains Mono" -> variable(R.font.jetbrains); "Martian Mono" -> variable(R.font.martian)
            "Fraunces" -> variable(R.font.fraunces); "Doto" -> variable(R.font.doto); "Nunito" -> variable(R.font.nunito)
            "Chakra Petch" -> FontFamily(Font(R.font.chakra)); "Atkinson Hyperlegible" -> FontFamily(Font(R.font.atkinson)); else -> FontFamily.Default
        }
    }
    /** Used for readings and numbers, whatever the main typeface. */
    val data get() = get("Martian Mono")
}

@Composable
fun StrataTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = when (Prefs.mode()) {
        "Dark" -> true; "Light" -> false; "System" -> isSystemInDarkTheme()
        else -> Core.minute.let { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) !in 7..18 }
    }
    val wall = if (Prefs.palette eq "Wallpaper" && Build.VERSION.SDK_INT >= 31)
        Color(ctx.getColor(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50)) to Color(ctx.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600)) else null
    val pal = Minerals.pal(Prefs.palette(), dark, Prefs.black(), Prefs.accent(), wall, Prefs.ground())
    SideEffect { Ui.dark = dark }
    val style = Prefs.iconStyle()
    val spec = IconSpec(
        Prefs.iconShape(), Prefs.superN() / 10f, style,
        Prefs.iconFg().takeIf { it != 0 } ?: pal.accent.toArgb(), Prefs.iconBg().takeIf { it != 0 } ?: pal.raised.toArgb(),
        Prefs.iconPack(), Prefs.maskPack(), Prefs.maskLegacy(), Prefs.iconZoom.f, Prefs.iconSat.f, Prefs.iconShadow.f, Core.minute.let { IconPacks.today() }, Prefs.liveIcons(),
    )
    CompositionLocalProvider(LocalPal provides pal, LocalFont provides Fonts.get(Prefs.font()), LocalIcons provides spec, content = content)
}

/** All text goes through here so typeface, size and weight settings reach everything. */
@Composable
fun Txt(
    s: String, modifier: Modifier = Modifier, size: Int = 14, color: Color = LocalPal.current.text, weight: Int? = null, data: Boolean = false,
    lines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Start, shadow: Boolean = false, height: Float = 1.3f, spacing: TextUnit = TextUnit.Unspecified, family: FontFamily? = null,
) {
    val fs = size * Prefs.fontScale.f
    BasicText(
        s, modifier,
        TextStyle(
            color, fs.sp, FontWeight((weight ?: Prefs.fontWeight()).coerceIn(100, 900)), fontFamily = family ?: if (data) Fonts.data else LocalFont.current,
            textAlign = align, lineHeight = (fs * height).sp, letterSpacing = spacing, fontFeatureSettings = if (data) "tnum" else null,
            shadow = if (shadow) Shadow(if (color.luminance() > .4f) Color.Black.copy(alpha = .55f) else Color.White.copy(alpha = .6f), blurRadius = 8f) else null,
        ),
        overflow = TextOverflow.Ellipsis, maxLines = lines,
    )
}

val corner: Dp get() = Prefs.corner().dp

/** Standard panel: translucent surface, theme corners, optional hairline. */
@Composable
fun Modifier.panel(radius: Dp = corner, color: Color = LocalPal.current.surface, alpha: Float = Prefs.surfaceAlpha.f): Modifier {
    val shape = remember(radius) { RoundedCornerShape(radius) }
    return this.clip(shape).background(color.copy(alpha = alpha)).then(if (Prefs.hairlines()) Modifier.border(BorderStroke(1.dp, LocalPal.current.line), shape) else Modifier)
}
