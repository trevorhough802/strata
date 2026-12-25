package app.strata.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import kotlin.random.Random

class GridTest {
    private fun app(id: Long, x: Int, y: Int, w: Int = 1, h: Int = 1) = Item(id, if (w * h > 1) Kind.BUILTIN else Kind.APP, x, y, w, h, app = "a$id")
    private fun valid(l: List<Item>, c: Int, r: Int) = l.all { GridOps.inside(it, c, r) } && l.indices.none { i -> l.indices.any { j -> i < j && GridOps.overlaps(l[i], l[j]) } }

    @Test fun displacesNeighbour() {
        val out = GridOps.place(listOf(app(1, 0, 0), app(2, 1, 0)), app(1, 1, 0), 4, 4)!!
        assertEquals(1, out.first { it.id == 1L }.x); assertTrue(valid(out, 4, 4)); assertEquals(2, out.size)
    }
    @Test fun refusesWhenFull() {
        val full = (0 until 4).map { app(it + 1L, it % 2, it / 2) }
        assertNull(GridOps.place(full, app(9, 0, 0), 2, 2)); assertNull(GridOps.place(emptyList(), app(9, 1, 0, 2, 1), 2, 2))
    }
    @Test fun randomPlacementsNeverOverlapOrLose() {
        val rnd = Random(4)
        repeat(3000) {
            val c = rnd.nextInt(2, 8); val r = rnd.nextInt(3, 9)
            var page = emptyList<Item>(); var id = 0L
            repeat(rnd.nextInt(1, 25)) {
                val w = rnd.nextInt(1, 4); val h = rnd.nextInt(1, 3)
                val i = if (page.isNotEmpty() && rnd.nextBoolean()) page.random(rnd).copy(x = rnd.nextInt(c), y = rnd.nextInt(r)) else app(++id, rnd.nextInt(c), rnd.nextInt(r), w, h)
                val before = (page.map { it.id } + i.id).toSet()
                GridOps.place(page, i, c, r)?.let { page = it; assertEquals(before, it.map { x -> x.id }.toSet()) }
                assertTrue(valid(page, c, r))
            }
            val nc = rnd.nextInt(2, 8); val nr = rnd.nextInt(3, 9); var pid = 100L
            val fit = GridOps.refit(listOf(Page(1, page)), nc, nr) { ++pid }
            assertEquals(page.map { it.id }.toSet(), fit.flatMap { p -> p.items.map { it.id } }.toSet())
            assertTrue(fit.all { valid(it.items, nc, nr) })
            assertTrue(valid(GridOps.compact(page, c, r), c, r))
        }
    }
    @Test fun dockInsertShifts() {
        val row = listOf(app(1, 0, 0), app(2, 1, 0), app(3, 2, 0))
        assertEquals(listOf(1L, 9L, 2L, 3L), GridOps.insertRow(row, app(9, 0, 0), 1, 5)!!.sortedBy { it.x }.map { it.id })
        assertNull(GridOps.insertRow(row, app(9, 0, 0), 1, 3))
        assertEquals(listOf(2L, 3L, 1L), GridOps.insertRow(row, app(1, 0, 0), 3, 3)!!.sortedBy { it.x }.map { it.id })
    }
    @Test fun merging() {
        val f = GridOps.merge(app(1, 0, 0), app(2, 1, 0), "F", 5)!!
        assertEquals(Kind.FOLDER, f.kind); assertEquals(listOf("a1", "a2"), f.apps)
        assertEquals(3, GridOps.merge(f, app(3, 0, 0), "F", 6)!!.apps.size)
        assertNull(GridOps.merge(f.copy(smart = "recent"), app(3, 0, 0), "F", 6))
        assertEquals(Kind.STACK, GridOps.merge(app(1, 0, 0, 2, 2), app(2, 0, 0, 2, 2), "", 7)!!.kind)
        assertNull(GridOps.merge(app(1, 0, 0, 2, 2), app(2, 0, 0, 3, 2), "", 7))
    }
    @Test fun removingFromStackUnwraps() {
        val s = GridOps.merge(app(1, 1, 1, 2, 2), app(2, 0, 0, 2, 2), "", 7)!!
        val l = Layout(listOf(Page(1, listOf(s)))).remove(1)
        assertEquals(2L, l.pages[0].items.single().id); assertEquals(1, l.pages[0].items.single().x)
    }
}

class SearchTest {
    private fun best(q: String, vararg n: String) = n.filter { SearchEngine.score(q, it) > 0 }.maxByOrNull { SearchEngine.score(q, it) }
    @Test fun ranking() {
        assertEquals("Maps", best("map", "Maps", "Bitmap Viewer", "Google Maps"))
        assertEquals("Google Maps", best("gm", "Telegram", "Google Maps")); assertEquals("YouTube", best("yt", "YouTube", "Styler"))
        assertEquals("Camera", best("camrea", "Camera", "Calendar")); assertEquals("Café", best("cafe", "Café", "Cat"))
        assertNull(best("xyz", "Maps", "Camera"))
    }
    @Test fun arithmetic() {
        mapOf("2+3*4" to "14", "(2+3)*4" to "20", "18% of 240" to "43.2", "2^3^2" to "512", "-2^2" to "-4", "10/4" to "2.5", "sqrt(16)+1" to "5", "5!" to "120", "10%3" to "1", "1,200*2" to "2,400", "sin(30)" to "0.5", "0.1+0.2" to "0.3", "2(3+4)" to "14").forEach { (q, a) -> assertEquals(q, a, SearchEngine.calc(q)) }
        listOf("maps", "2048", "5/0", "2+", "wi-fi", "a-b", "", "e").forEach { assertNull(it, SearchEngine.calc(it)) }
    }
    @Test fun units() {
        assertEquals("8.04672 km", SearchEngine.calc("5 mi in km")); assertEquals("100 °C", SearchEngine.calc("212f to c")); assertEquals("2.204623 lb", SearchEngine.calc("1 kg to lb"))
        assertNull(SearchEngine.convert("5 kg in km")); assertNull(SearchEngine.convert("5 cats in dogs"))
    }
    @Test fun webPrefixes() {
        assertEquals("YouTube", SearchEngine.web("yt lo fi", "DuckDuckGo").first); assertTrue(SearchEngine.web("yt lo fi", "DuckDuckGo").second.endsWith("lo+fi"))
        assertEquals("DuckDuckGo", SearchEngine.web("yt", "DuckDuckGo").first); assertTrue(SearchEngine.web("a&b=c", "Google").second.endsWith("a%26b%3Dc"))
    }
}

class TemplateTest {
    private val v = mapOf("battery" to "15", "media" to "", "apps" to "80")
    private fun r(t: String) = Template.render(t, Date(0), v::get)
    @Test fun rendering() {
        assertEquals("15%", r("{battery}%")); assertEquals("low", r("{if battery<20}low{else}ok{end}")); assertEquals("ok!", r("{if battery>=20}low{else}ok{end}!"))
        assertEquals("██░░░░░░░░", r("{bar:battery}")); assertEquals("silence", r("{if media}on{else}silence{end}"))
        assertEquals("both", r("{if battery<20}{if apps>50}both{else}one{end}{end}"))
    }
    @Test fun mistakesStayVisible() { listOf("{nope}", "a { b", "{bar:nope}").forEach { assertEquals(it, r(it)) }; r("{if"); r("{if battery<20}open"); r("{end}{else}"); r("{time:QQQQbad}") }
}

class RuleTest {
    @Test fun time() { val r = Rule(1, "time", "07:05", listOf(1, 2)); assertTrue(Core.timeMatches(r, 7, 5, 1)); assertFalse(Core.timeMatches(r, 7, 5, 3)); assertFalse(Core.timeMatches(r, 19, 5, 1)) }
    @Test fun suggestionsFavourTheHour() {
        val now = 1_800_000_000_000
        val morning = Usage(10, now, List(24) { if (it == 8) 10 else 0 }); val night = Usage(12, now, List(24) { if (it == 22) 12 else 0 })
        assertTrue(Core.suggestScore(morning, 8, now) > Core.suggestScore(night, 8, now)); assertTrue(Core.suggestScore(night, 22, now) > Core.suggestScore(morning, 22, now))
    }
    @Test fun registriesAreConsistent() {
        assertEquals(Prefs.all.size, Prefs.all.map { it.key }.distinct().size); assertEquals(Actions.all.size, Actions.byId.size)
        // Every gesture default and every rig must refer to things that exist, with values that decode.
        Prefs.all.filterIsInstance<ActPref>().forEach { assertNotNull(it.key, Actions.byId[it.default.id]) }
        Rigs.all.forEach { rig -> rig.prefs.forEach { (k, v) -> val p = Prefs.byKey[k]; assertNotNull("${rig.name}: $k", p); assertNotNull("${rig.name}: $k=$v", p!!.decode(v)) } }
        println("PREFS=${Prefs.all.size} ACTIONS=${Actions.all.size - 1}")
    }
}
