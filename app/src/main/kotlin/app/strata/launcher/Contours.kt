package app.strata.launcher

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Generates wallpapers. Same seed and options always give the same picture. */
object Contours {
    val styles = listOf("Contours", "Sediment", "Ridges", "Dunes", "Plain")

    private fun hash(x: Int, y: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + s * 1274126177; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777215f }
    private fun fade(t: Float) = t * t * t * (t * (t * 6 - 15) + 10)
    private fun noise(x: Float, y: Float, s: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt(); val u = fade(x - xi); val v = fade(y - yi)
        val a = hash(xi, yi, s); val b = hash(xi + 1, yi, s); val c = hash(xi, yi + 1, s); val d = hash(xi + 1, yi + 1, s)
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v
    }
    private fun fbm(x: Float, y: Float, s: Int): Float { var f = 0f; var a = .5f; var k = 1f; for (o in 0 until 4) { f += a * noise(x * k, y * k, s + o); a *= .45f; k *= 2.03f }; return f / .92f }

    /**
     * [ground] and [ink] set the colours, [scale] 1..100 the size of features, [density] 1..100 the number of lines
     * or layers.
     */
    fun render(w: Int, h: Int, style: String, seed: Int, ground: Int, ink: Int, scale: Int, density: Int): Bitmap {
        val px = IntArray(w * h)
        val dark = IconRenderer.luma(ground) < .5f
        val far = IconRenderer.mix(ground, if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), .45f)
        val near = IconRenderer.mix(ground, ink, .3f)
        val z = 1f / (h * (.1f + scale / 100f * .5f))
        val n = 5 + density / 5
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
        (0 until threads).map { t ->
            Thread {
                for (y in h * t / threads until h * (t + 1) / threads) for (x in 0 until w) px[y * w + x] = when (style) {
                    "Sediment" -> {
                        // Folded layers, one of them picked out in the accent colour.
                        val f = (y.toFloat() / h) * n + (fbm(x * z * .8f, y * z * .35f, seed) - .5f) * n * .55f + sin(x * z * 1.3f + seed) * .3f
                        val i = floor(f).toInt(); val k = hash(i, 7, seed); val e = f - i
                        val base = IconRenderer.mix(far, near, k * .85f)
                        val c = if (i == floor(n * .62f).toInt()) IconRenderer.mix(base, ink, .8f) else base
                        IconRenderer.mix(c, far, (1 - e) * .28f + (hash(x, y, seed) - .5f) * .05f)
                    }
                    "Ridges" -> {
                        var c = IconRenderer.mix(far, ground, y.toFloat() / h)
                        for (i in 0 until n / 2 + 2) {
                            val f = i / (n / 2 + 1f)
                            val top = h * (.3f + f * .62f) - (fbm(x * z * (1.6f - f * .6f) + i * 9.7f, i * 3.1f, seed) - .35f) * h * .3f * (1.1f - f * .5f)
                            if (y > top) c = IconRenderer.mix(IconRenderer.mix(ground, ink, .34f * (1 - f)), far, f * .8f).let { r -> if (y - top < h * .0016f) IconRenderer.mix(r, ink, .55f * (1 - f)) else r }
                        }
                        c
                    }
                    "Dunes" -> {
                        val f = fbm(x * z + fbm(x * z, y * z, seed) * 1.6f, y * z * 1.8f, seed + 3)
                        IconRenderer.mix(IconRenderer.mix(far, near, f), ink, (abs(sin(f * n * 2.2f)).let { it * it * it } * .22f))
                    }
                    "Plain" -> IconRenderer.mix(ground, far, hypot(x - w * .5f, y - h * .38f) / h)
                    else -> {
                        val a = fbm(x * z, y * z, seed) * n
                        // Distance to the nearest level, divided by the slope, gives lines of even width.
                        val sl = hypot(fbm((x + 1) * z, y * z, seed) * n - a, fbm(x * z, (y + 1) * z, seed) * n - a).coerceAtLeast(1e-5f)
                        val lv = Math.round(a); val d = abs(a - lv) / sl; val major = lv % 5 == 0
                        val width = w / 1080f * if (major) 2.4f else 1.3f
                        val line = (width - d + .7f).coerceIn(0f, 1f) * if (major) .5f else .2f
                        val steps = floor(a) / n
                        IconRenderer.mix(IconRenderer.mix(far, near, steps * .75f), ink, line)
                    }
                }
            }.apply { priority = Thread.MIN_PRIORITY; start() }
        }.forEach { it.join() }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
