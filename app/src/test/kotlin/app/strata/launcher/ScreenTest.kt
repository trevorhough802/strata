package app.strata.launcher

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import androidx.compose.ui.graphics.asAndroidBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File

/** Parts that need real Android classes: icon drawing, persistence, theme codes, undo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenTest {
    private fun art(): BitmapDrawable {
        val b = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawCircle(108f, 108f, 44f, Paint(1).apply { color = Color.WHITE }); drawRect(96f, 60f, 120f, 156f, Paint().apply { color = Color.YELLOW }) }
        return BitmapDrawable(RuntimeEnvironment.getApplication().resources, b)
    }

    @Test fun everyStyleAndShapeDraws() {
        val icon = AdaptiveIconDrawable(ColorDrawable(0xFF2754C5.toInt()), art())
        val styles = Prefs.iconStyle.options - "Text only"; val s = 120
        val sheet = Bitmap.createBitmap(Shapes.names.size * s, (styles.size * 2) * s, Bitmap.Config.ARGB_8888); val c = Canvas(sheet); c.drawColor(0xFF3A4650.toInt())
        styles.forEachIndexed { y, st -> Shapes.names.forEachIndexed { x, sh ->
            listOf(icon, InsetDrawable(art(), 0)).forEachIndexed { k, d ->
                val b = IconRenderer.render(d, IconSpec(sh, 5f, st, 0xFFE4D65B.toInt(), 0xFF2B343C.toInt()), s).asAndroidBitmap()
                assertTrue("$st/$sh is blank", Color.alpha(b.getPixel(s / 2, s / 2)) > 0 || st == "Outline")
                if (sh == "Circle" && st != "Outline") assertTrue("$st corner not cut", Color.alpha(b.getPixel(3, 3)) < 20)
                c.drawBitmap(b, (x * s).toFloat(), ((y * 2 + k) * s).toFloat(), null)
            }
        } }
        File("build/icons.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun wallpapersAreDeterministic() {
        Contours.styles.forEach { st ->
            val a = Contours.render(135, 240, st, 11, 0xFF171D23.toInt(), 0xFFE4D65B.toInt(), 55, 45); val b = Contours.render(135, 240, st, 11, 0xFF171D23.toInt(), 0xFFE4D65B.toInt(), 55, 45)
            assertTrue(st, a.sameAs(b))
        }
    }

    @Test fun themeCodeRoundTripKeepsPrivacy() {
        Core.applyPrefs(emptyMap()); Prefs.cols.set(7); Prefs.palette.set("Cinnabar"); Prefs.gUp.set(Act("app", "x/y#0")); Prefs.lockStudio.set(true)
        val code = Core.themeCode()
        Core.applyPrefs(emptyMap()); assertEquals(5, Prefs.cols()); assertTrue(Prefs.lockStudio())
        Prefs.lockStudio.set(false); assertTrue(Core.applyThemeCode(code))
        assertEquals(7, Prefs.cols()); assertEquals("Cinnabar", Prefs.palette()); assertEquals("x/y#0", Prefs.gUp().arg); assertFalse("codes must not touch privacy", Prefs.lockStudio())
        assertFalse(Core.applyThemeCode("strata1:garbage")); assertFalse(Core.applyThemeCode("")); assertEquals(7, Prefs.cols())
    }

    @Test fun undoRedoAndScenes() {
        Core.applyPrefs(emptyMap()); val item = Core.appItem("p/c#0"); Core.add(item)
        assertEquals(1, Core.layout.pages[0].items.count { it.id == item.id }); Core.remove(item.id); Core.undo()
        assertTrue(Core.layout.find(item.id) != null); Core.redo(); assertTrue(Core.layout.find(item.id) == null)
        Core.saveScene("A"); val a = Core.activeScene; Core.saveScene("B"); Prefs.cols.set(9)
        assertTrue(Core.switchScene(a)); assertEquals(5, Prefs.cols()); assertTrue(Core.switchScene("B")); assertEquals("edits stay with the scene", 9, Prefs.cols())
        val json = Core.exportJson(); Core.applyPrefs(emptyMap()); assertTrue(Core.importJson(json)); assertEquals(9, Prefs.cols()); assertFalse(Core.importJson("{nope"))
    }

    @Test fun iconPackFilter() {
        val x = XmlPullParserFactory.newInstance().newPullParser().apply { setInput("""<resources><iconback img1="b"/><item component="ComponentInfo{com.a/com.a.Main}" drawable="a_icon"/><calendar component="ComponentInfo{com.cal/com.cal.M}" prefix="cal_"/><item drawable="orphan"/></resources>""".reader()) }
        val (m, c) = IconPacks.parse(x); assertEquals(mapOf("ComponentInfo{com.a/com.a.Main}" to "a_icon"), m); assertEquals("cal_", c["ComponentInfo{com.cal/com.cal.M}"])
        ComponentName("a", "b")
    }
}
