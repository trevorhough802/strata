package app.strata.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Process
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import app.strata.launcher.ui.Drag
import app.strata.launcher.ui.StrataTheme
import app.strata.launcher.ui.StudioState
import app.strata.launcher.ui.Ui
import app.strata.launcher.ui.shown
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule as JRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Drives the real interface: taps, holds, drags and types, then checks what changed. Pictures land in build/shots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-420dpi")
class UiTest {
    @get:JRule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val names = "Phone Messages Browser Mail Camera Calendar Maps Photos Music Notes Clock Weather Files Podcasts Bank Fitness Chess Reader Translate Terminal Recorder Wallet Transit Radio Sketch Settings".split(" ")
    private val hues = listOf(0xFF2E7D5B, 0xFF2D6CDF, 0xFFE0592A, 0xFFB3324A, 0xFF3A3F47, 0xFFF2F2EE, 0xFF4C9F70, 0xFFE8B931, 0xFFC2417C, 0xFFF0C94A).map { it.toInt() }

    @Before fun setUp() {
        reset(); StudioState.tall = false; StudioState.section = "Start"; StudioState.query = ""
        Core.apply(SaveFile())
        val dir = Core.app.filesDir.apply { mkdirs() }
        names.forEachIndexed { i, n ->
            val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(hues[i % hues.size])
            val light = IconRenderer.luma(hues[i % hues.size]) > .6f
            val p = Paint(1).apply { color = if (light) 0xFF20262C.toInt() else -1; style = if (i % 3 == 0) Paint.Style.STROKE else Paint.Style.FILL; strokeWidth = 14f }
            when (i % 4) { 0 -> c.drawCircle(96f, 96f, 42f, p); 1 -> c.drawRoundRect(54f, 60f, 138f, 126f, 18f, 18f, p); 2 -> c.drawPath(Shapes.path("Diamond", 96f).apply { offset(48f, 48f) }, p); else -> c.drawArc(50f, 50f, 142f, 142f, 30f, 240f, true, p) }
            File(dir, "t$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        Core.show(names.mapIndexed { i, n -> AppInfo("p.$n/M#0", "p.$n", "M", Process.myUserHandle(), 0, n, Categories.of("p.$n", n, -1), i.toLong(), false, null) }.sortedBy { it.label })
        // Robolectric's native layer must first decode on this thread, not on a worker.
        android.graphics.BitmapFactory.decodeFile(File(dir, "t0.png").path)
        val metas = names.withIndex().associate { (i, n) -> "p.$n/M#0" to AppMeta(icon = "file:t$i.png") }
        Core.apply(Core.saveFile().copy(meta = metas))
        // Icons here stand in for icon pack art, so let shapes and styles act on them.
        Prefs.maskPack.set(true)
        // A plausible history, so suggestions have something to go on.
        val hours = List(24) { 1 }
        Core.apply(Core.saveFile().copy(usage = names.withIndex().associate { (i, n) -> "p.$n/M#0" to Usage(30 - i, System.currentTimeMillis(), hours) }))
    }
    @After fun tearDown() = reset()
    private fun reset() { Ui.closeAll(); Ui.toastText = null; Ui.menu = null; Drag.reset(); kotlinx.coroutines.runBlocking { Ui.drawer.snapTo(0f) } }

    private fun key(n: String) = "p.$n/M#0"
    private fun show() = rule.setContent { StrataTheme { Root() } }
    private fun start(rig: String = "Strata") {
        show(); rule.runOnUiThread {
            val mask = Prefs.maskPack(); Core.finishOnboarding(Rigs.all.first { it.name == rig }); Prefs.maskPack.set(mask); Ui.grant = null
            val dock = listOf("Phone", "Messages", "Browser", "Mail", "Camera").take(Prefs.dockCount())
            // No default apps resolve on the test device, so give the dock its usual occupants.
            val home = Core.layout.pages[0].items.filter { i -> dock.none { key(it) == i.app } }
            Core.commit(Core.layout.copy(pages = listOf(Core.layout.pages[0].copy(items = home)), dock = listOf(Page(5, dock.mapIndexed { x, n -> Item(900L + x, Kind.APP, x, 0, app = key(n)) }))))
        }
        settle()
    }
    private fun settle() { repeat(6) { rule.mainClock.advanceTimeBy(200); rule.waitForIdle(); Thread.sleep(40) } }
    private fun shot(n: String) {
        rule.runOnUiThread { Ui.wallLight = !Ui.dark }
        settle()
        rule.runOnUiThread { rule.activity.window.setBackgroundDrawable(null) }; val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread {
            val pal = app.strata.launcher.ui.Minerals.pal(Prefs.palette(), Ui.dark, Prefs.black(), Prefs.accent())
            fun c(x: androidx.compose.ui.graphics.Color) = android.graphics.Color.argb((x.alpha * 255).toInt(), (x.red * 255).toInt(), (x.green * 255).toInt(), (x.blue * 255).toInt())
            val c = Canvas(b); c.drawBitmap(Contours.render(v.width / 2, v.height / 2, "Contours", 11, c(pal.bg), c(pal.accent), 55, 45), null, android.graphics.Rect(0, 0, v.width, v.height), Paint(2)); v.draw(c)
        }
        File("build/shots").mkdirs(); File("build/shots/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** Neighbouring pages are composed too, so take the copy that is on screen. */
    private fun centre(s: String): Offset = rule.onAllNodes(hasContentDescription(s)).fetchSemanticsNodes().map { it.boundsInRoot }.first { it.width > 0 && it.center.x > 0 && it.center.x < Ui.root.width }.center
    private fun drag(from: Offset, to: Offset, hold: Long = 500) {
        rule.onRoot().performTouchInput { down(from); advanceEventTime(700); move() }
        settle()
        rule.onRoot().performTouchInput { for (i in 1..12) { moveTo(from + (to - from) * (i / 12f)); advanceEventTime(30) } }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(hold, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(hold); settle()
        rule.onRoot().performTouchInput { up() }; settle()
    }
    private fun homeItem(n: String) = Core.layout.pages.flatMap { it.items }.firstOrNull { it.app == key(n) }

    @Test fun firstRun() { show(); settle(); shot("01-onboarding"); rule.onNodeWithText("Start with Strata").performClick(); settle(); assertTrue(Core.onboarded); assertTrue(Core.layout.pages[0].items.isNotEmpty()); rule.runOnUiThread { Ui.grant = null } }

    @Test fun homeAndDrawer() {
        start(); shot("02-home")
        rule.onRoot().performTouchInput { swipeUp(startY = height * .7f, endY = height * .15f, durationMillis = 250) }; settle()
        assertEquals(1f, Ui.drawer.value, .01f); shot("03-drawer")
        rule.onNode(hasSetTextAction()).performTextInput("mu"); settle(); shot("03b-drawer-search"); assertTrue(rule.onAllNodesWithText("Music").fetchSemanticsNodes().isNotEmpty()); assertTrue(rule.onAllNodesWithText("Chess").fetchSemanticsNodes().isEmpty())
        rule.runOnUiThread { assertTrue(Ui.back()) }; settle(); assertEquals(0f, Ui.drawer.value, .01f)
    }

    @Test fun dragOntoAppMakesFolderAndUndoRestores() {
        start(); val a = Core.layout.pages[0].items.filter { it.kind == Kind.APP }; val (x, y) = a[0] to a[1]
        val before = Core.layout
        drag(centre(Core.appIndex[x.app]!!.label), centre(Core.appIndex[y.app]!!.label))
        val f = Core.layout.pages[0].items.firstOrNull { it.kind == Kind.FOLDER && it.smart.isEmpty() }
        assertNotNull("no folder made", f); assertEquals(setOf(x.app, y.app), f!!.apps.toSet())
        rule.runOnUiThread { Core.undo() }; settle(); assertEquals(before, Core.layout)
    }

    @Test fun quickDropStillCounts() {
        start(); val a = Core.layout.pages[0].items.filter { it.kind == Kind.APP }; val from = centre(Core.appIndex[a[0].app]!!.label); val to = centre(Core.appIndex[a[1].app]!!.label)
        rule.onRoot().performTouchInput { down(from); advanceEventTime(700); move() }; settle()
        // Let go at once, before the target has had time to settle.
        rule.onRoot().performTouchInput { for (i in 1..4) moveTo(from + (to - from) * (i / 4f)); up() }; settle()
        assertTrue("quick drop was lost", Core.layout.pages[0].items.any { it.kind == Kind.FOLDER && it.apps.toSet() == setOf(a[0].app, a[1].app) })
    }

    @Test fun focusElsewhereDoesNotTurnThePage() {
        start(); val n = Core.layout.pages[0].items.first { it.kind == Kind.APP }.let { Core.appIndex[it.app]!!.label }; val at = centre(n)
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val off = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("off screen and focusable") { it.boundsInRoot.isEmpty && it.config.contains(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) })
        assertTrue("nothing to focus", off.fetchSemanticsNodes().isNotEmpty())
        off.fetchSemanticsNodes().take(3).forEach { x -> rule.runOnUiThread { x.config[androidx.compose.ui.semantics.SemanticsActions.RequestFocus].action!!() }; settle() }
        assertEquals(at, centre(n))
    }

    @Test fun addingToANewPageShowsIt() {
        start(); val had = Core.layout.pages.size
        rule.runOnUiThread { Ui.goTo(Core.add(Item(Core.newId(), Kind.BUILTIN, w = 5, h = 6, title = ""), 0)) }; settle(); settle()
        assertEquals(had + 1, Core.layout.pages.size); assertEquals(had, Ui.homePage)
    }

    @Test fun macrosRunInOrderAndCannotLoop() {
        start(); val a = Macro("a", "A", listOf(Act("labels"), Act("macro", "b"), Act("macro", "gone"))); val b = Macro("b", "B", listOf(Act("palette_next"), Act("macro", "a")))
        rule.runOnUiThread { Core.saveMacros(listOf(a, b)) }
        assertEquals(listOf("labels", "palette_next", "labels").take(2), Actions.flatten(a).map { it.id })
        val labels = Prefs.labelHome(); val pal = Prefs.palette()
        rule.runOnUiThread { Actions.run(Act("macro", "a"), rule.activity) }; org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS); settle()
        assertEquals(!labels, Prefs.labelHome()); assertTrue(pal != Prefs.palette())
        rule.runOnUiThread { Ui.open(Ui.Sheet.EditMacro("a")) }; shot("21-macro")
    }

    @Test fun lockAndFocusCoverEveryWayIn() {
        start(); val k = key("Music"); val app = Core.appIndex[k]!!; var opened = 0; var asked = 0
        val real = Ui.unlocker
        rule.runOnUiThread { Ui.unlocker = { _, f -> asked++; f() }; Core.setMeta(k) { it.copy(locked = true) }; Actions.guard(app) { opened++ } }
        assertEquals(1, asked); assertEquals(1, opened)
        // A shortcut of a locked app must ask as well.
        rule.runOnUiThread { Actions.shortcut(app.pkg, "x", app.user, rule.activity) }; assertEquals(2, asked)
        assertEquals("Unlock to read", shown(app, Note("k", "Secret", "Text", 0, true)).text)
        rule.runOnUiThread { Core.setMeta(k) { it.copy(locked = false, distracting = true) }; Core.startFocus(25); Actions.guard(app) { opened++ } }; settle()
        assertEquals(1, opened); assertNotNull(Ui.pause); assertEquals(25, Core.focusLeft); shot("22-heldback")
        rule.runOnUiThread { Ui.pause = null; Core.endFocus(); Actions.guard(app) { opened++ }; Ui.unlocker = real }; assertEquals(2, opened)
    }

    @Test fun padRecognisesADrawing() {
        start(); val before = Prefs.labelHome()
        fun draw() = rule.onRoot().performTouchInput { down(Offset(200f, 500f)); for (i in 1..10) moveTo(Offset(200f + i * 20, 500f + i * 40)); for (i in 1..10) moveTo(Offset(400f + i * 20, 900f - i * 40)); up() }
        var s: List<Float>? = null
        rule.runOnUiThread { Ui.pad = { s = it; Ui.pad = null } }; settle(); draw(); settle(); assertNotNull(s)
        rule.runOnUiThread { Core.saveDrawn(listOf(Drawn(1, s!!, Act("labels")))); Ui.perform("draw") }; settle(); draw(); settle()
        assertEquals(null, Ui.pad); assertEquals(!before, Prefs.labelHome())
        rule.runOnUiThread { Ui.open(Ui.Sheet.Drawings) }; shot("23-drawings")
    }

    @Test fun typedCommandsFillTheChecklist() {
        start(); rule.runOnUiThread { Ui.openSearch() }; settle(); rule.onNode(hasSetTextAction()).performTextInput("todo buy milk"); settle(); shot("24-command")
        rule.onNodeWithText("Add “buy milk”").performClick(); settle()
        rule.runOnUiThread { Core.addTodo("post letter") }; settle()
        val i = Core.layout.allItems().first { it.builtin == "checklist" }; assertEquals("[ ] buy milk\n[ ] post letter", i.opts["items"])
        rule.runOnUiThread { Ui.goTo(Core.layout.pages.indexOfFirst { p -> p.items.any { it.id == i.id } }) }; settle(); settle()
        rule.onNodeWithText("buy milk").performClick(); settle(); assertTrue(Core.layout.find(i.id)!!.opts["items"]!!.startsWith("[x] buy milk"))
    }

    @Test fun timeMachineGoesBackAndForth() {
        start(); val before = Core.layout; Backups.list().forEach { it.file.delete() }
        rule.runOnUiThread { Backups.now("Kept") }; val copy = Backups.list().single()
        rule.runOnUiThread { Core.commit(Layout()); Prefs.cols.set(9); assertTrue(Backups.restore(copy)) }
        assertEquals(before, Core.layout); assertTrue(Prefs.cols() != 9); assertEquals("present kept too", 2, Backups.list().size)
        rule.runOnUiThread { Ui.open(Ui.Sheet.Backups) }; settle(); shot("25-backups")
    }

    @Test fun newWidgetsRender() {
        start(); val log = (0L..40L).filter { it % 6 != 5L }.joinToString(",") { java.time.LocalDate.now().minusDays(it).toString() }
        rule.runOnUiThread {
            fun b(n: String, x: Int, y: Int, w: Int, h: Int, vararg o: Pair<String, String>) = Item(Core.newId(), Kind.BUILTIN, x, y, w, h, builtin = n, opts = mapOf(*o))
            Core.commit(Core.layout.copy(pages = listOf(Page(9, listOf(b("checklist", 0, 0, 3, 3, "items" to "[x] Book flights\n[ ] Buy milk\n[ ] Post letter"), b("focus", 3, 0, 2, 2), b("habit", 0, 3, 3, 2, "log" to log), b("world", 3, 2, 2, 3), b("inbox", 0, 5, 5, 2))))))
        }; settle(); shot("26-widgets-new")
        rule.runOnUiThread { Core.setMeta(key("Phone")) { it.copy(distracting = true) }; Core.startFocus(25) }; settle(); shot("27-focus-on")
        rule.runOnUiThread { Ui.open(Ui.Sheet.Focus) }; shot("28-focus-sheet"); rule.runOnUiThread { Core.endFocus() }
    }

    @Test fun radialMenuOpensUnderTwoFingersAndRuns() {
        start(); val a = Ui.root.center - Offset(80f, 0f); val b = a + Offset(160f, 0f)
        rule.onRoot().performTouchInput { down(0, a); down(1, b); advanceEventTime(60); up(0); up(1) }; settle()
        assertTrue(Ui.pie != null); shot("29-pie"); rule.onNodeWithContentDescription("Scenes").assertDoesNotExist()
        rule.onNodeWithText("App drawer").performClick(); settle(); assertTrue(Ui.pie == null); assertTrue(Ui.drawer.value > .9f)
        rule.runOnUiThread { Ui.closeAll(); Prefs.gLong.set(Act("pie")) }; settle()
        // Holding opens it, and lifting on a choice runs it: control panel is on the right-hand lower side.
        val at = rule.runOnUiThread<Offset> { Core.commit(Core.layout.copy(pages = listOf(Page(9, emptyList())))); Ui.root.center }; settle()
        rule.onRoot().performTouchInput { down(at); advanceEventTime(900); move() }; settle(); assertTrue("held", Ui.pie != null)
        rule.onRoot().performTouchInput { moveTo(at + Offset(0f, 150f)); advanceEventTime(50); moveTo(at + Offset(0f, 260f)) }; settle()
        rule.onRoot().performTouchInput { up() }; settle(); assertTrue(Ui.pie == null); assertEquals(Ui.Sheet.Scenes, Ui.sheets.lastOrNull())
    }

    @Test fun letterStripFindsApps() {
        start(); rule.runOnUiThread { Prefs.strip.set("Right") }; settle()
        val m = rule.onNodeWithContentDescription("Apps starting with M").fetchSemanticsNode().boundsInRoot.center
        rule.onRoot().performTouchInput { down(m + Offset(0f, 120f)); moveTo(m) }; settle(); assertEquals('M', Ui.letter); shot("30-strip")
        rule.onRoot().performTouchInput { up() }; settle(); assertEquals('M', Ui.letter)
        rule.runOnUiThread { assertTrue(Ui.back()) }; settle(); assertTrue(Ui.letter == null)
    }

    @Test fun looksKeepLayoutAndGestures() {
        start(); val before = Core.layout
        rule.runOnUiThread { Prefs.palette.set("Cinnabar"); Core.saveLook("Red"); Prefs.gUp.set(Act("torch")); Prefs.palette.set("Azurite"); Actions.run(Act("look", Core.looks[0].id), Core.app) }; settle()
        assertEquals("Cinnabar", Prefs.palette()); assertEquals(Act("torch"), Prefs.gUp()); assertEquals(before, Core.layout)
        val back = Core.json.decodeFromString(SaveFile.serializer(), Core.exportJson()); assertEquals("Red", back.looks.single().name)
        rule.runOnUiThread { Ui.open(Ui.Sheet.Looks) }; settle(); shot("31-looks"); rule.runOnUiThread { Ui.closeAll(); Ui.toastText = null }
        repeat(6) { n -> rule.runOnUiThread { Core.applyLook(Looks.surprise(Prefs.snapshot(), kotlin.random.Random(n + 4))) }; settle(); println("LOOK $n ${Prefs.iconStyle()} ${Prefs.palette()}"); shot("32-surprise-$n") }
        rule.runOnUiThread { Core.undo() }
    }

    @Test fun searchActsOnApps() {
        start(); rule.runOnUiThread { Ui.openSearch("hide weather") }; settle(); rule.onNodeWithText("Hide Weather").assertExists(); shot("33-verbs")
        rule.onNodeWithText("Hide Weather").performClick(); settle(); assertTrue(Core.meta[key("Weather")]!!.hidden)
        rule.runOnUiThread { Ui.openSearch("edit bank") }; settle(); rule.onNodeWithText("Edit Bank").performClick(); settle(); assertEquals(Ui.Sheet.EditApp(key("Bank")), Ui.sheets.last())
    }

    @Test fun appOpenedRuleRunsOnceAndNeverLoops() {
        start(); rule.runOnUiThread { Core.saveRules(listOf(Rule(1, "app", key("Maps"), act = Act("mode")), Rule(2, "app", key("Bank"), act = Act("app", key("Bank"))))); val d = Ui.dark
            Core.recordLaunch(key("Maps")); Core.recordLaunch(key("Maps")); assertEquals(if (d) "Light" else "Dark", Prefs.mode()); Core.recordLaunch(key("Bank")) }
        rule.runOnUiThread { Core.saveRules(listOf(Rule(1, "app", key("Maps"), act = Act("mode"), from = "09:00", to = "17:00"))); Ui.open(Ui.Sheet.Rules) }; settle(); shot("34-rule-window")
        rule.runOnUiThread { Ui.closeAll(); Ui.open(Ui.Sheet.Cleanup) }; settle(); shot("35-cleanup")
    }

    @Test fun peopleMoonAndFriendsRender() {
        start()
        rule.runOnUiThread {
            fun b(n: String, x: Int, y: Int, w: Int, h: Int, vararg o: Pair<String, String>) = Item(Core.newId(), Kind.BUILTIN, x, y, w, h, builtin = n, opts = mapOf(*o))
            Core.commit(Core.layout.copy(pages = listOf(Page(9, listOf(b("people", 0, 0, 5, 1, "people" to "Alex Kim|1\nBo|2\nChris Lee|3\nDana|4"), b("moon", 0, 1, 2, 2), b("counter", 2, 1, 2, 2, "n" to "5", "day" to java.time.LocalDate.now().toString()), b("progress", 0, 3, 3, 2), b("links", 3, 3, 2, 2, "links" to "News | example.com\nhttps://www.wikipedia.org"), b("stopwatch", 0, 5, 3, 1, "had" to "83000"))))))
        }; settle(); shot("36-widgets-more")
        val n = Core.layout.allItems().first { it.builtin == "counter" }
        rule.onNodeWithContentDescription("One less").performClick(); settle(); assertEquals("4", Core.layout.find(n.id)!!.opts["n"])
        val w = Core.layout.allItems().first { it.builtin == "stopwatch" }; rule.runOnUiThread { app.strata.launcher.ui.toggleWatch(w); Thread.sleep(30); app.strata.launcher.ui.toggleWatch(Core.layout.find(w.id)!!) }; assertTrue(Core.layout.find(w.id)!!.opts["had"]!!.toLong() >= 83030)
    }

    @Test fun flickWithDroppedFramesIsNotATap() {
        start(); var tapped = 0; val a = homeItem(Core.layout.pages[0].items.first { it.kind == Kind.APP }.let { Core.appIndex[it.app]!!.label })!!
        val before = Core.usage.size to Core.usage.values.sumOf { it.count }
        // The finger lands on an icon and is next seen lifting far below it: one jump, no moves between.
        rule.onRoot().performTouchInput { down(centre(Core.appIndex[a.app]!!.label)); updatePointerTo(0, Offset(centre(Core.appIndex[a.app]!!.label).x, centre(Core.appIndex[a.app]!!.label).y + 300f)); advanceEventTime(60); up() }; settle()
        assertEquals(before, Core.usage.size to Core.usage.values.sumOf { it.count }); assertEquals(0, tapped)
        assertTrue("swipe did nothing", Ui.search || Ui.sheets.isNotEmpty())
    }

    @Test fun quickFlickOpensDrawerEvenWhenFramesRunLate() {
        start(); rule.runOnUiThread { Prefs.gUp.set(Act("drawer")) }; settle()
        // Two sightings of the finger, far apart in time, delivered in one go.
        rule.onRoot().performTouchInput { down(Offset(20f, height * .7f)); updatePointerTo(0, Offset(20f, height * .5f)); advanceEventTime(120); move(); advanceEventTime(60); up() }; settle()
        assertEquals(1f, Ui.drawer.value)
    }

    @Test fun typingAtHomeKeepsEveryLetterInOrder() {
        start(); rule.runOnUiThread { "to".forEach { assertTrue(Ui.typed(it.code)) } }; settle()
        rule.onNode(hasSetTextAction()).performTextInput("day"); settle()
        assertEquals("today", Ui.searchSeed)
    }

    @Test fun dragMovesRemovesAndDocks() {
        start(); val i = Core.layout.pages[0].items.first { it.kind == Kind.APP }; val n = Core.appIndex[i.app]!!.label
        rule.runOnUiThread { app.strata.launcher.ui.measureHome() }; val g = Ui.grid
        val empty = GridOps.firstFree(Core.layout.pages[0].items, 1, 1, 5, 7)!!
        drag(centre(n), Offset(g.left + (empty.first + .5f) * Ui.cellW, g.top + (empty.second + .5f) * Ui.cellH))
        assertEquals(empty, homeItem(n)!!.let { it.x to it.y })
        val m = Core.layout.pages[0].items.first { it.kind == Kind.APP && it.id != i.id }.let { Core.appIndex[it.app]!!.label }
        rule.runOnUiThread { Core.remove(Core.layout.dock[0].items.last().id) }; settle()
        drag(centre(n), Offset(Ui.dockRect.right - 12, Ui.dockRect.center.y)); assertTrue("not docked", Core.layout.dock[0].items.any { it.app == key(n) }); assertEquals(null, homeItem(n))
        drag(centre(m), Offset(60f, 90f)); assertEquals("not removed", null, homeItem(m))
    }

    @Test fun holdShowsMenu() {
        start(); val n = Core.layout.pages[0].items.first { it.kind == Kind.APP }.let { Core.appIndex[it.app]!!.label }; val at = centre(n)
        rule.onRoot().performTouchInput { down(at); advanceEventTime(700); move(); up() }; settle(); shot("04-menu")
        assertNotNull(Ui.menu); rule.onNodeWithText("Remove from home").performClick(); settle(); assertEquals(null, homeItem(n)); assertEquals(null, Ui.menu)
    }

    @Test fun searchCalculatesAndFinds() {
        start(); rule.runOnUiThread { Ui.openSearch() }; settle(); shot("05-search-empty")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("18% of 240"); settle(); rule.onNodeWithText("43.2").assertExists()
        rule.runOnUiThread { Ui.search = false }; settle(); rule.runOnUiThread { Ui.openSearch("ca") }; settle(); shot("06-search"); assertTrue(rule.onAllNodesWithText("Camera").fetchSemanticsNodes().isNotEmpty())
        rule.runOnUiThread { Ui.search = false; Ui.perform("palette") }; settle(); shot("07-palette")
    }

    @Test fun studioChangesHomeLive() {
        start(); rule.runOnUiThread { Ui.open(Ui.Sheet.Studio("Icons")) }; settle(); rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).let { l -> l[l.fetchSemanticsNodes().lastIndex] }.performScrollToNode(hasText("Wireframe")); rule.onNodeWithText("Wireframe").performClick(); settle(); assertEquals("Wireframe", Prefs.iconStyle()); shot("08-studio")
        Prefs.sections.forEach { s -> rule.runOnUiThread { StudioState.section = s; StudioState.tall = true }; settle(); shot("studio-" + s.lowercase().replace(' ', '-')) }
        rule.runOnUiThread { StudioState.section = "Start" }; shot("studio-start")
        rule.runOnUiThread { Ui.closeAll(); Prefs.cols.set(3) }; settle(); val l = Core.layout.pages.flatMap { it.items }; assertTrue(l.all { it.x + it.w <= 3 }); 
    }

    @Test fun editFolderPagesAndSheets() {
        start(); rule.runOnUiThread { Ui.perform("edit") }; settle(); shot("09-edit"); rule.runOnUiThread { Ui.editing = false; Ui.overview = true }; settle(); shot("10-overview")
        rule.runOnUiThread { Ui.overview = false; val f = Item(Core.newId(), Kind.FOLDER, apps = names.take(9).map(::key), title = "Tools"); Core.add(f); Ui.folder = f.id }; settle(); shot("11-folder")
        rule.runOnUiThread { Ui.folder = null; Ui.goToday() }; settle(); settle(); shot("12-today")
        val sheets = mapOf("13-widgets" to Ui.Sheet.Widgets, "14-wallpaper" to Ui.Sheet.Wallpaper, "15-control" to Ui.Sheet.Control, "16-scenes" to Ui.Sheet.Scenes, "17-rules" to Ui.Sheet.Rules, "18-app" to Ui.Sheet.EditApp(key("Music")))
        rule.runOnUiThread { Core.saveScene("Work"); Core.saveScene("Evening"); Core.saveRules(listOf(Rule(1, "time", "22:00", act = Act("scene", Core.activeScene)))) }
        sheets.forEach { (n, s) -> rule.runOnUiThread { Ui.sheets.clear(); Ui.open(s) }; settle(); shot(n) }
        rule.runOnUiThread { Ui.sheets.clear(); Ui.pause = Ui.Pause(Core.appIndex[key("Music")]!!, 5) {} }; settle(); shot("19-pause")
    }

    @Test fun rigsRender() {
        start(); Rigs.all.drop(1).forEach { r -> rule.runOnUiThread { Core.finishOnboarding(r); Prefs.maskPack.set(true); if (Prefs.dock()) Core.commit(Core.layout.copy(dock = listOf(Page(5, listOf("Phone", "Messages", "Browser", "Mail").mapIndexed { x, n -> Item(900L + x, Kind.APP, x, 0, app = key(n)) })))) }; settle(); shot("rig-" + r.name.lowercase()) }
        rule.runOnUiThread { Core.applyPrefs(mapOf("theme.mode" to "Light", "theme.palette" to "Cinnabar", "icons.maskPack" to "true")); Ui.openDrawer() }; settle(); shot("20-light-drawer")
        listOf("List", "Library", "Words", "Pages").forEach { s -> rule.runOnUiThread { Prefs.drawerStyle.set(s) }; settle(); shot("drawer-" + s.lowercase()) }
        Prefs.transition.options.forEach { t -> rule.runOnUiThread { Prefs.transition.set(t) }; settle() }
    }
}
