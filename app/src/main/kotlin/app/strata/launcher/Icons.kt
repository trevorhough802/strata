package app.strata.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

object Shapes {
    val names = listOf("Squircle", "Circle", "Rounded", "Square", "Teardrop", "Leaf", "Hexagon", "Octagon", "Diamond", "Pebble", "Flower", "Cookie", "Shield", "Cylinder", "None")

    /** Outline of shape [name] in an [s] by [s] box at the origin. */
    fun path(name: String, s: Float, superN: Float = 5f): Path {
        val p = Path()
        val c = s / 2
        fun polar(steps: Int, r: (Double) -> Double) {
            for (i in 0 until steps) {
                val t = 2 * PI * i / steps
                val x = (c + c * r(t) * cos(t)).toFloat()
                val y = (c + c * r(t) * sin(t)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
        }
        fun poly(n: Int, rot: Double) = polar(n) { 1.0 }.also { p.transform(Matrix().apply { setRotate(Math.toDegrees(rot).toFloat(), c, c) }) }
        fun round(tl: Float, tr: Float, br: Float, bl: Float) =
            p.addRoundRect(RectF(0f, 0f, s, s), floatArrayOf(tl, tl, tr, tr, br, br, bl, bl).map { it * s }.toFloatArray(), Path.Direction.CW)
        when (name) {
            "Circle" -> p.addCircle(c, c, c, Path.Direction.CW)
            "Rounded" -> round(.22f, .22f, .22f, .22f)
            "Square" -> round(.04f, .04f, .04f, .04f)
            "Teardrop" -> round(.5f, .5f, .1f, .5f)
            "Leaf" -> round(.5f, .08f, .5f, .08f)
            "Hexagon" -> poly(6, PI / 6)
            "Octagon" -> poly(8, PI / 8)
            "Diamond" -> { round(.2f, .2f, .2f, .2f); p.transform(Matrix().apply { setRotate(45f, c, c); postScale(.8f, .8f, c, c) }) }
            "Pebble" -> polar(120) { .93 + .035 * sin(2 * it + .6) + .03 * cos(3 * it) }
            "Flower" -> polar(180) { .89 + .11 * cos(6 * it) }
            "Cookie" -> polar(240) { .95 + .05 * cos(12 * it) }
            "Shield" -> round(.16f, .16f, .5f, .5f)
            "Cylinder" -> {
                p.moveTo(0f, s * .12f); p.quadTo(c, -s * .08f, s, s * .12f); p.lineTo(s, s * .88f)
                p.quadTo(c, s * 1.08f, 0f, s * .88f); p.close()
            }
            "None" -> p.addRect(0f, 0f, s, s, Path.Direction.CW)
            else -> { // superellipse |x|^n + |y|^n = 1
                for (i in 0 until 160) {
                    val t = 2 * PI * i / 160
                    val x = (c + c * sign(cos(t)) * abs(cos(t)).pow(2.0 / superN)).toFloat()
                    val y = (c + c * sign(sin(t)) * abs(sin(t)).pow(2.0 / superN)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
        }
        return p
    }

    fun compose(name: String, n: Float): Shape = GenericShape { size: Size, _ -> asAndroidPath().addPath(path(name, size.minDimension, n)) }
}

/** Everything that determines how an icon looks. Equality doubles as the cache key. */
data class IconSpec(
    val shape: String = "Squircle", val superN: Float = 5f, val style: String = "Original",
    val fg: Int = Color.WHITE, val bg: Int = Color.DKGRAY, val pack: String = "",
    val maskPack: Boolean = false, val maskLegacy: Boolean = true,
    val zoom: Float = 1f, val saturation: Float = 1f, val shadow: Float = .25f, val day: Int = 0, val live: Boolean = true,
)

object IconRenderer {
    /** Artwork occupies this much of the bitmap; the rest is room for the baked shadow. */
    const val INSET = .92f

    fun render(d: Drawable, spec: IconSpec, size: Int, fromPack: Boolean = false, raw: Boolean = false): ImageBitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val s = size * INSET
        val off = (size - s) / 2
        canvas.translate(off, off * .8f)
        val body = body(d, spec, s.toInt().coerceAtLeast(1), fromPack, raw)
        if (spec.shadow > 0 && spec.style != "Glass") {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                maskFilter = android.graphics.BlurMaskFilter(size * .035f + 1, android.graphics.BlurMaskFilter.Blur.NORMAL)
                color = Color.BLACK; alpha = (spec.shadow * 200).toInt()
            }
            canvas.drawBitmap(body.extractAlpha(), 0f, size * .02f, p)
        }
        canvas.drawBitmap(body, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
            if (spec.saturation != 1f) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(spec.saturation) })
        })
        return out.asImageBitmap()
    }

    private fun body(d: Drawable, spec: IconSpec, s: Int, fromPack: Boolean, raw: Boolean): Bitmap {
        val natural = if (d is AdaptiveIconDrawable) null else bitmap(s) { c -> fit(d, c, s, 1f) }
        if (raw || (fromPack && !spec.maskPack && spec.style == "Original"))
            return natural ?: bitmap(s) { c -> adaptive(d as AdaptiveIconDrawable, c, s, spec.zoom, true, true) }
        val mask = Shapes.path(spec.shape, s.toFloat(), spec.superN)
        val full = when {
            d is AdaptiveIconDrawable -> bitmap(s) { c -> adaptive(d, c, s, spec.zoom, true, true) }
            !spec.maskLegacy && spec.style == "Original" -> return natural!!
            else -> legacyPlate(natural!!, s, spec.zoom)
        }
        return when (spec.style) {
            "Themed", "Duotone", "Glass", "Outline" -> {
                val glyph = glyph(d, full, s, spec.zoom, spec.style == "Duotone")
                bitmap(s) { c ->
                    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
                    when (spec.style) {
                        "Glass" -> {
                            fill.color = Color.argb(52, 255, 255, 255); c.drawPath(mask, fill)
                            fill.style = Paint.Style.STROKE; fill.strokeWidth = s * .018f
                            fill.shader = android.graphics.LinearGradient(0f, 0f, s.toFloat(), s.toFloat(), intArrayOf(Color.argb(210, 255, 255, 255), Color.argb(30, 255, 255, 255), Color.argb(120, 255, 255, 255)), null, android.graphics.Shader.TileMode.CLAMP)
                            c.drawPath(inset(mask, s, .985f), fill)
                        }
                        "Outline" -> { fill.color = spec.fg; fill.style = Paint.Style.STROKE; fill.strokeWidth = s * .03f; c.drawPath(inset(mask, s, .96f), fill) }
                        else -> { fill.color = spec.bg; c.drawPath(mask, fill) }
                    }
                    val tint = if (spec.style == "Glass") Color.WHITE else spec.fg
                    c.drawBitmap(glyph, 0f, 0f, Paint().apply { colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN) })
                }.also { if (spec.style != "Outline") clip(it, mask) }
            }
            "Wireframe" -> {
                val edges = edges(full, spec.fg)
                bitmap(s) { c ->
                    c.drawPath(mask, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = spec.bg; alpha = 150 })
                    c.drawBitmap(edges, 0f, 0f, null)
                    c.drawPath(inset(mask, s, .97f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = spec.fg; style = Paint.Style.STROKE; strokeWidth = s * .02f })
                }.also { clip(it, mask) }
            }
            else -> {
                val filter = when (spec.style) {
                    "Mono" -> ColorMatrix().apply { setSaturation(0f) }
                    "Tint" -> ColorMatrix().apply {
                        setSaturation(0f)
                        val r = Color.red(spec.fg) / 255f; val g = Color.green(spec.fg) / 255f; val b = Color.blue(spec.fg) / 255f
                        // A dark tint colours the shadows and leaves highlights light, so the drawing never disappears.
                        val deep = IconRenderer.luma(spec.fg) < .4f; val k = .85f
                        fun gain(x: Float) = if (deep) (1 - x) * .92f else x * k
                        fun base(x: Float) = if (deep) x * 255 else 255 * (1 - k) * .3f
                        postConcat(ColorMatrix(floatArrayOf(
                            gain(r), 0f, 0f, 0f, base(r),
                            0f, gain(g), 0f, 0f, base(g),
                            0f, 0f, gain(b), 0f, base(b),
                            0f, 0f, 0f, 1f, 0f)))
                    }
                    else -> null
                }
                if (filter != null) bitmap(s) { c -> c.drawBitmap(full, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(filter) }) }.also { clip(it, mask) }
                else full.also { clip(it, mask) }
            }
        }
    }

    private inline fun bitmap(s: Int, draw: (Canvas) -> Unit) = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun inset(p: Path, s: Int, k: Float) = Path(p).apply { transform(Matrix().apply { setScale(k, k, s / 2f, s / 2f) }) }

    private fun fit(d: Drawable, c: Canvas, s: Int, k: Float) {
        val m = ((1 - k) * s / 2).toInt()
        d.setBounds(m, m, s - m, s - m); d.draw(c)
    }

    /** Adaptive layers are 108dp with the middle 72dp visible, hence the 1.5x overdraw. */
    private fun adaptive(d: AdaptiveIconDrawable, c: Canvas, s: Int, zoom: Float, back: Boolean, front: Boolean) {
        val e = (s * .25f).toInt()
        if (back) d.background?.let { it.setBounds(-e, -e, s + e, s + e); it.draw(c) }
        if (front) d.foreground?.let { val f = ((s * 1.5f * zoom - s) / 2).toInt(); it.setBounds(-f, -f, s + f, s + f); it.draw(c) }
    }

    /** Old-style icons get a plate in their own average colour, or white when they are nearly opaque already. */
    private fun legacyPlate(b: Bitmap, s: Int, zoom: Float): Bitmap {
        val solid = coverage(b) > .82f
        val k = (if (solid) 1.08f else .72f) * zoom
        val avg = average(b)
        val plate = if (luma(avg) > .55f) mix(avg, Color.BLACK, .72f) else mix(avg, Color.WHITE, .86f)
        return bitmap(s) { c ->
            c.drawColor(if (solid) avg else plate)
            c.drawBitmap(b, null, RectF(s * (1 - k) / 2, s * (1 - k) / 2, s * (1 + k) / 2, s * (1 + k) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    /** A single-colour silhouette: the app's own monochrome layer if it ships one, otherwise derived from the artwork. */
    private fun glyph(d: Drawable, full: Bitmap, s: Int, zoom: Float, tonal: Boolean): Bitmap {
        if (!tonal && Build.VERSION.SDK_INT >= 33 && d is AdaptiveIconDrawable) d.monochrome?.let { m ->
            return bitmap(s) { c -> val f = ((s * 1.5f * zoom - s) / 2).toInt(); m.setBounds(-f, -f, s + f, s + f); m.draw(c) }
        }
        val fore = if (d is AdaptiveIconDrawable) bitmap(s) { c -> adaptive(d, c, s, zoom, false, true) } else null
        val useFore = fore != null && coverage(fore) in .03f..(.8f)
        val src = if (useFore) fore!! else full
        val px = IntArray(s * s).also { src.getPixels(it, 0, s, 0, 0, s, s) }
        // Distance from the background colour becomes opacity, so white-on-colour and colour-on-white both work.
        val bg = if (useFore) 0 else corner(src)
        var max = .001f
        val v = FloatArray(px.size) { i ->
            val a = Color.alpha(px[i]) / 255f
            val r = if (useFore) (if (tonal) a * (.35f + .65f * luma(px[i])) else a) else a * dist(px[i], bg)
            if (r > max) max = r
            r
        }
        for (i in px.indices) px[i] = Color.argb(((v[i] / max).coerceIn(0f, 1f).let { if (tonal) it else smooth(it) } * 255).toInt(), 255, 255, 255)
        return Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888)
    }

    /** Sobel edge detection. */
    fun edges(b: Bitmap, color: Int): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val l = FloatArray(px.size) { luma(px[it]) * Color.alpha(px[it]) / 255f }
        val out = IntArray(px.size)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = l[i - w + 1] + 2 * l[i + 1] + l[i + w + 1] - l[i - w - 1] - 2 * l[i - 1] - l[i + w - 1]
            val gy = l[i + w - 1] + 2 * l[i + w] + l[i + w + 1] - l[i - w - 1] - 2 * l[i - w] - l[i - w + 1]
            val e = ((hypot(gx, gy) - .12f) * 1.6f).coerceIn(0f, 1f)
            if (e > 0) out[i] = Color.argb((e * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun clip(b: Bitmap, mask: Path) {
        val m = bitmap(b.width) { it.drawPath(mask, Paint(Paint.ANTI_ALIAS_FLAG)) }
        Canvas(b).drawBitmap(m, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        m.recycle()
    }

    private fun smooth(x: Float) = ((x - .15f) / .5f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    private fun dist(a: Int, b: Int) = (abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))) / 765f
    private fun corner(b: Bitmap) = b.getPixel(b.width / 8, b.height / 8)
    fun luma(c: Int) = (.299f * Color.red(c) + .587f * Color.green(c) + .114f * Color.blue(c)) / 255f
    fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

    private inline fun sample(b: Bitmap, f: (Int) -> Unit) {
        val step = (b.width / 16).coerceAtLeast(1)
        for (y in step / 2 until b.height step step) for (x in step / 2 until b.width step step) f(b.getPixel(x, y))
    }
    private fun coverage(b: Bitmap): Float { var n = 0; var a = 0; sample(b) { n++; if (Color.alpha(it) > 128) a++ }; return a / n.toFloat() }
    fun average(b: Bitmap): Int {
        var r = 0L; var g = 0L; var bl = 0L; var n = 0L
        sample(b) { val a = Color.alpha(it); if (a > 64) { r += Color.red(it); g += Color.green(it); bl += Color.blue(it); n++ } }
        return if (n == 0L) Color.GRAY else Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
    }
    /** Hue for colour sorting; greys come last, dark to light. */
    fun hueKey(c: Int): Float { val h = FloatArray(3); Color.colorToHSV(c, h); return if (h[1] < .15f) 400 + h[2] else h[0] }
}
