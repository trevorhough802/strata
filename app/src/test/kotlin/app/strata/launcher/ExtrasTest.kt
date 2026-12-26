package app.strata.launcher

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
