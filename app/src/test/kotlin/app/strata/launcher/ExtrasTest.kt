package app.strata.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.strata.launcher.ui.*
import app.strata.launcher.ui.checklist
import app.strata.launcher.ui.streak
import app.strata.launcher.ui.zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

class ExtrasTest {
    private val day = LocalDate.of(2026, 12, 20)
    private fun q(s: String) = Quick.parse(s, day) { it }

    @Test fun durationsAndTimes() {
        assertEquals(600, Quick.duration("10")); assertEquals(5400, Quick.duration("1h 30m")); assertEquals(5400, Quick.duration("1.5 hours")); assertEquals(90, Quick.duration("90s")); assertEquals(300, Quick.duration("5 minutes"))
        assertNull(Quick.duration("ten")); assertNull(Quick.duration("5 miles")); assertNull(Quick.duration("0"))
        assertEquals(7 to 30, Quick.time("7:30")); assertEquals(19 to 0, Quick.time("7pm")); assertEquals(0 to 15, Quick.time("12:15 am")); assertEquals(12 to 0, Quick.time("12pm")); assertNull(Quick.time("25:00")); assertNull(Quick.time("13pm"))
    }
    @Test fun commands() {
        assertEquals(Quick.Timer(600), q("timer 10")); assertEquals(Quick.Timer(600), q("Timer for 10 min")); assertEquals(Quick.Alarm(6, 45), q("alarm 6:45")); assertEquals(Quick.Focus(25), q("focus 25"))
        assertEquals(Quick.Todo("Buy Milk"), q("todo Buy Milk")); assertEquals(Quick.Jot("call back"), q("note call back"))
        assertEquals(Quick.Answer("5 days"), q("days until 25 dec")); assertEquals(Quick.Answer("12 days"), q("days until 1 January")); assertEquals(Quick.Answer("1 day"), q("days until tomorrow")); assertEquals(Quick.Answer("360 days"), q("days since 25 dec"))
        assertEquals(Quick.Answer("12  (6 + 6)"), q("roll 2d6")); assertEquals(Quick.Answer("Tails"), q("flip"))
        listOf("timer", "timers", "notes", "roll call", "todoist", "focus", "alarm clock", "days until", "note").forEach { assertNull(it, q(it)) }
    }
    @Test fun strokesMatchWhateverTheSizeAndPlace() {
        fun circle(r: Float, x: Float, n: Int) = List(n) { val a = 6.0 * it / n; (x + r * cos(a)).toFloat() to (x + r * sin(a)).toFloat() }
        val v = listOf(0f to 0f, 50f to 100f, 100f to 0f); val z = listOf(0f to 0f, 100f to 0f, 0f to 100f, 100f to 100f); val l = listOf(0f to 0f, 0f to 100f, 70f to 100f)
        val saved = listOf(v, z, l, circle(50f, 0f, 60)).mapIndexed { i, s -> Drawn(i.toLong(), Strokes.normalise(s)!!, Act("a$i")) }
        fun wobble(s: List<Pair<Float, Float>>) = s.mapIndexed { i, (x, y) -> x * 3.1f + 200 + (i % 2) * 9 to y * 2.7f + 400 - (i % 3) * 7 }
        listOf(v, z, l, circle(50f, 0f, 90)).forEachIndexed { i, s -> assertEquals("shape $i", i.toLong(), Strokes.best(Strokes.normalise(wobble(s))!!, saved)?.id) }
        assertNull(Strokes.best(Strokes.normalise(listOf(100f to 100f, 0f to 0f))!!, saved)); assertNull(Strokes.normalise(listOf(1f to 1f, 2f to 2f), 60f)); assertNull(Strokes.normalise(listOf(1f to 1f, 1f to 1f)))
        assertEquals(80, saved[0].shape.size)
    }
    @Test fun appVerbs() {
        assertEquals(Quick.On("uninstall", "Maps"), q("uninstall Maps")); assertEquals(Quick.On("uninstall", "Maps"), q("remove Maps")); assertEquals(Quick.On("info", "bank"), q("app info bank")); assertEquals(Quick.On("call", "alex"), q("call alex"))
        listOf("hide", "locksmith", "calling", "informer").forEach { assertNull(it, q(it)) }
    }
    @Test fun ruleWindows() {
        fun at(h: Int, m: Int = 0) = h * 60 + m
        val work = Rule(1, "wifi", days = listOf(1, 2, 3, 4, 5), from = "09:00", to = "17:00")
        assertTrue(Core.inWindow(work, at(9), 1)); assertTrue(!Core.inWindow(work, at(17), 1)); assertTrue(!Core.inWindow(work, at(8, 59), 1)); assertTrue(!Core.inWindow(work, at(12), 6))
        // Friday night runs into Saturday morning, but Sunday night does not start one.
        val night = Rule(2, "charging", days = listOf(5), from = "22:00", to = "06:00")
        assertTrue(Core.inWindow(night, at(23), 5)); assertTrue(Core.inWindow(night, at(5), 6)); assertTrue(!Core.inWindow(night, at(5), 5)); assertTrue(!Core.inWindow(night, at(23), 6))
        val sun = night.copy(days = listOf(7)); assertTrue(Core.inWindow(sun, at(1), 1))
        assertTrue(Core.inWindow(Rule(3, "unlock", days = emptyList()), at(3), 2))
    }
    @Test fun onlyRealKeyboardsTakeRoom() { assertEquals(620, realKeyboard(620, 1520f)); assertEquals(0, realKeyboard(1430, 1520f)); assertEquals(600, realKeyboard(600, 0f)) }
    @Test fun radialSlots() {
        assertEquals(0, slot(Offset(0f, -9f), 8)); assertEquals(2, slot(Offset(9f, 0f), 8)); assertEquals(4, slot(Offset(0f, 9f), 8)); assertEquals(6, slot(Offset(-9f, 0f), 8)); assertEquals(0, slot(Offset(-1f, -9f), 8)); assertEquals(7, slot(Offset(-9f, -9f), 8)); assertEquals(0, slot(Offset(3f, 3f), 1))
    }
    @Test fun looksStayReadableAndLeaveHabitsAlone() {
        val now = mapOf("g.up" to "x", "privacy.studio" to "true", "home.lock" to "true", "search.engine" to "Google", "home.cols" to "7", "icons.size" to "80", "theme.accent" to "ff112233")
        val seen = List(300) { Looks.surprise(now, kotlin.random.Random(it)) }
        assertTrue(seen.distinct().size > 250)
        seen.forEach { m -> assertEquals("7", m["home.cols"]); assertNull(m["theme.accent"]); assertTrue(m.keys.all(Looks::isLook)); m.forEach { (k, v) -> val p = Prefs.all.first { it.key == k }; assertNotNull("$k=$v", when (p) { is ChoicePref -> p.decode(v); is IntPref -> p.decode(v)?.takeIf { "$it" == v }; is BoolPref -> p.decode(v); else -> v }) } }
        listOf(Color.White, Color.Black, Color.Red, Color.Green, Color.Yellow, Color.Blue).forEach { assertTrue(tame(it, true).luminance() <= .046f); assertTrue(tame(it, false).luminance() >= .71f) }
    }
    @Test fun moreWidgets() {
        fun day(s: String) = java.time.Instant.parse(s).toEpochMilli()
        assertEquals("Full moon", moonName(moon(day("2024-01-25T17:54:00Z")))); assertEquals("New moon", moonName(moon(day("2024-04-08T18:21:00Z")))); assertEquals("First quarter", moonName(moon(day("2024-05-15T11:48:00Z")))); assertEquals("Last quarter", moonName(moon(day("2025-11-12T05:28:00Z"))))
        assertEquals(listOf("Alex Kim" to "+44 1", "Bo" to "2"), people("Alex Kim|+44 1\n\nBo|2\nbroken")); assertEquals(listOf("News" to "a.com", "b.org" to "https://www.b.org/"), links("News | a.com\n https://www.b.org/ \n"))
        assertEquals("01:05", watchText(65_900)); assertEquals("1:01:01", watchText(3_661_000))
        val p = progress(java.time.LocalDateTime.of(2026, 7, 1, 12, 0)).toMap(); assertEquals(.5f, p["Day"]!!, .001f); assertEquals(2.5f / 7, p["Week"]!!, .001f); assertEquals(.5f / 31, p["Month"]!!, .001f)
        val now = day("2026-12-20T00:00:00Z"); assertEquals("No use on record", Device.ago(0, now)); assertEquals("Last used 45 days ago", Device.ago(now - 45 * 86400000L, now)); assertEquals("Last used 3 months ago", Device.ago(now - 95 * 86400000L, now)); assertEquals("Last used 1 year ago", Device.ago(now - 400 * 86400000L, now))
    }
    @Test fun widgets() {
        assertEquals(listOf(true to "a", false to "b", false to "c"), checklist("[x] a\n[ ] b\n\nc"))
        val d = (0L..4L).map { day.minusDays(it) }.toSet()
        assertEquals(5, streak(d, day)); assertEquals(4, streak(d - day, day)); assertEquals(1, streak(d - day.minusDays(1), day)); assertEquals(0, streak(emptySet(), day))
        assertNotNull(zone("New York")); assertNotNull(zone(" tokyo ")); assertNull(zone("Atlantis"))
    }
    @Test fun oldSavesStillLoad() {
        val s = Core.json.decodeFromString(SaveFile.serializer(), """{"version":1,"layout":{"pages":[{"id":1,"items":[{"id":2,"kind":"WIDGET","widgetId":7}]}]},"meta":{"a":{"locked":true}},"onboarded":true}""")
        assertTrue(s.macros.isEmpty() && s.focusUntil == 0L && s.meta["a"]!!.limit == 0 && s.layout.pages[0].items[0].provider == "")
    }
}
