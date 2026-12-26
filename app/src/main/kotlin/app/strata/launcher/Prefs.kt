package app.strata.launcher

import androidx.compose.runtime.mutableStateOf
import kotlinx.serialization.json.Json

/**
 * A single setting. Declaring one gives you storage, the Studio control, search, "modified" tracking, reset,
 * undo and theme-code export. Each holds its own snapshot state, so changing one only recomposes its readers.
 */
sealed class Pref<T>(val key: String, val default: T, val title: String, val desc: String) {
    lateinit var section: String
    lateinit var group: String
    /** Only shown in Studio while this returns true. */
    var visible: () -> Boolean = { true }
    private val state = mutableStateOf(default)
    val value: T get() = state.value
    operator fun invoke(): T = state.value
    val modified get() = value != default
    abstract fun encode(v: T): String
    abstract fun decode(s: String): T?

    fun set(v: T) {
        if (v == state.value) return
        Core.recordPref(key)
        state.value = v
        Core.changed()
    }
    fun load(s: String?) { state.value = s?.let { runCatching { decode(it) }.getOrNull() } ?: default }
    fun encoded() = encode(value)
}

fun <P : Pref<*>> P.whenever(f: () -> Boolean): P = apply { visible = f }

class BoolPref(k: String, d: Boolean, t: String, s: String) : Pref<Boolean>(k, d, t, s) {
    override fun encode(v: Boolean) = v.toString()
    override fun decode(s: String) = s.toBooleanStrictOrNull()
}
class IntPref(k: String, d: Int, val range: IntRange, val unit: String, t: String, s: String) : Pref<Int>(k, d, t, s) {
    override fun encode(v: Int) = v.toString()
    override fun decode(s: String) = s.toIntOrNull()?.coerceIn(range)
    /** Value as a fraction, for percentage settings. */
    val f get() = value / 100f
}
class ChoicePref(k: String, d: String, val options: List<String>, t: String, s: String) : Pref<String>(k, d, t, s) {
    override fun encode(v: String) = v
    override fun decode(s: String) = s.takeIf { it in options }
    infix fun eq(o: String) = value == o
}
/** ARGB; 0 means "follow the theme". */
class ColorPref(k: String, t: String, s: String) : Pref<Int>(k, 0, t, s) {
    override fun encode(v: Int) = Integer.toHexString(v)
    override fun decode(s: String) = s.toLongOrNull(16)?.toInt()
}
class TextPref(k: String, d: String, t: String, s: String) : Pref<String>(k, d, t, s) {
    override fun encode(v: String) = v
    override fun decode(s: String) = s
}
class ActPref(k: String, d: Act, t: String, s: String) : Pref<Act>(k, d, t, s) {
    override fun encode(v: Act) = Json.encodeToString(Act.serializer(), v)
    override fun decode(s: String) = Json.decodeFromString(Act.serializer(), s)
}

object Prefs {
    val all = mutableListOf<Pref<*>>()
    val sections = mutableListOf<String>()
    private var sec = ""
    private var grp = ""
    private fun section(s: String) { sec = s; sections += s }
    private fun group(s: String) { grp = s }
    private fun <T, P : Pref<T>> P.reg(): P = apply { section = sec; group = grp; all += this }

    private fun bool(k: String, d: Boolean, t: String, s: String = "") = BoolPref(k, d, t, s).reg()
    private fun int(k: String, d: Int, r: IntRange, u: String, t: String, s: String = "") = IntPref(k, d, r, u, t, s).reg()
    private fun choice(k: String, d: String, o: List<String>, t: String, s: String = "") = ChoicePref(k, d, o, t, s).reg()
    private fun color(k: String, t: String, s: String = "") = ColorPref(k, t, s).reg()
    private fun text(k: String, d: String, t: String, s: String = "") = TextPref(k, d, t, s).reg()
    private fun act(k: String, d: Act, t: String, s: String = "") = ActPref(k, d, t, s).reg()

    val none = listOf("None")

    // ---------------------------------------------------------------- Theme
    init { section("Theme"); group("Colour") }
    val palette = choice("theme.palette", "Sulphur", listOf("Sulphur", "Malachite", "Cinnabar", "Azurite", "Amethyst", "Rhodonite", "Verdigris", "Sandstone", "Basalt", "Wallpaper"), "Mineral", "Wallpaper follows Material You on Android 12+")
    val mode = choice("theme.mode", "Dark", listOf("System", "Dark", "Light", "By time"), "Mode", "By time is light from 7:00 to 19:00")
    val ground = color("theme.ground", "Background", "Your own base colour, blended to suit light or dark")
    val black = bool("theme.black", false, "Pure black", "Turns pixels off on OLED screens")
    val accent = color("theme.accent", "Accent override")
    val surfaceAlpha = int("theme.surface", 88, 20..100, "%", "Panel opacity", "Dock, folders, menus and sheets")
    val blur = int("theme.blur", 60, 0..100, "%", "Blur strength", "Needs Android 12 and window blur enabled")
    init { group("Form") }
    val corner = int("theme.corner", 20, 0..40, "dp", "Corner radius")
    val hairlines = bool("theme.hairlines", true, "Hairline edges", "Thin outlines on panels")
    init { group("Type") }
    val font = choice("theme.font", "Instrument Sans", listOf("System", "Instrument Sans", "JetBrains Mono", "Martian Mono", "Fraunces", "Chakra Petch", "Doto", "Nunito", "Atkinson Hyperlegible"), "Typeface")
    val fontScale = int("theme.fontScale", 100, 75..140, "%", "Text size")
    val fontWeight = int("theme.fontWeight", 450, 200..800, "", "Text weight")
    init { group("Motion") }
    val speed = int("motion.speed", 100, 25..250, "%", "Animation speed")
    val openAnim = choice("motion.open", "Zoom", listOf("System", "Zoom", "Slide", "Fade", "None"), "App open animation")
    val reduce = bool("motion.reduce", false, "Reduce motion", "Replaces movement with fades")
    val haptics = choice("motion.haptics", "Medium", listOf("Off", "Light", "Medium", "Strong"), "Haptics")

    // ---------------------------------------------------------------- Icons
    init { section("Icons"); group("Look") }
    val iconSize = int("icons.size", 100, 50..160, "%", "Icon size")
    val iconShape = choice("icons.shape", "Squircle", Shapes.names, "Shape")
    val superN = int("icons.superN", 50, 20..100, "", "Squircle exponent", "2.0 is a circle, 10 is nearly square").whenever { iconShape eq "Squircle" }
    val iconStyle = choice("icons.style", "Original", listOf("Original", "Themed", "Duotone", "Mono", "Tint", "Glass", "Outline", "Wireframe", "Text only"), "Style", "Wireframe traces the edges of every icon")
    val iconFg = color("icons.fg", "Glyph colour").whenever { iconStyle.value !in listOf("Original", "Mono", "Text only") }
    val iconBg = color("icons.bg", "Plate colour").whenever { iconStyle.value in listOf("Themed", "Duotone", "Outline", "Wireframe") }
    val iconPack = text("icons.pack", "", "Icon pack", "Any ADW or Nova compatible pack")
    val maskPack = bool("icons.maskPack", false, "Reshape pack icons", "Cut icon pack icons to your shape").whenever { iconPack.value.isNotEmpty() }
    val maskLegacy = bool("icons.maskLegacy", true, "Reshape legacy icons", "Put old-style icons on a plate")
    val liveIcons = bool("icons.live", true, "Live clock and calendar", "Their icons show the real time and date")
    init { group("Fine tuning") }
    val iconZoom = int("icons.zoom", 100, 70..150, "%", "Artwork zoom", "Scales the art inside its shape")
    val iconSat = int("icons.saturation", 100, 0..200, "%", "Saturation")
    val iconAlpha = int("icons.alpha", 100, 20..100, "%", "Opacity")
    val iconShadow = int("icons.shadow", 25, 0..100, "%", "Shadow")
    init { group("Labels") }
    val labelHome = bool("labels.home", true, "On home screen")
    val labelDock = bool("labels.dock", false, "In dock")
    val labelDrawer = bool("labels.drawer", true, "In app drawer")
    val labelFolder = bool("labels.folder", true, "In folders")
    val labelSize = int("labels.size", 12, 8..20, "sp", "Label size")
    val labelLines = int("labels.lines", 1, 1..2, "", "Label lines")
    val labelColor = color("labels.color", "Label colour")
    val labelShadow = bool("labels.shadow", true, "Label shadow", "Keeps labels readable on busy wallpapers")
    init { group("Badges") }
    val badge = choice("badge.style", "Count", listOf("Off", "Dot", "Count"), "Badge", "Needs notification access")
    val badgePos = choice("badge.pos", "Top right", listOf("Top right", "Top left", "Bottom right", "Bottom left"), "Position").whenever { !(badge eq "Off") }
    val badgeSize = int("badge.size", 100, 60..160, "%", "Badge size").whenever { !(badge eq "Off") }
    val badgeColor = color("badge.color", "Badge colour").whenever { !(badge eq "Off") }

    // ---------------------------------------------------------------- Home
    init { section("Home screen"); group("Grid") }
    val cols = int("home.cols", 5, 2..12, "", "Columns")
    val rows = int("home.rows", 7, 3..14, "", "Rows")
    val marginH = int("home.marginH", 12, 0..64, "dp", "Side margin")
    val marginV = int("home.marginV", 8, 0..96, "dp", "Top and bottom margin")
    val arrange = bool("home.arrange", false, "Auto-arrange", "Items flow to the top left, as on iOS")
    val lock = bool("home.lock", false, "Lock layout", "Nothing can be moved or removed")
    init { group("Pages") }
    val transition = choice("home.transition", "Slide", listOf("Slide", "Cube", "Carousel", "Stack", "Depth", "Zoom", "Tilt", "Flip", "Fade", "Accordion"), "Page transition")
    val infinite = bool("home.infinite", false, "Loop pages")
    val todayPage = bool("home.today", true, "Today page", "Widget column to the left of the first page")
    val libraryPage = bool("home.library", false, "App library page", "Automatic categories after the last page")
    val indicator = choice("home.indicator", "Dots", listOf("Dots", "Line", "Numerals", "Bars", "None"), "Page indicator")
    val defaultPage = int("home.default", 1, 1..12, "", "Main page", "Where the home button goes")
    init { group("Screen") }
    val strip = choice("home.strip", "None", listOf("None", "Left", "Right"), "Letter strip", "Slide along the letters at the edge to reach any app with one thumb")
    val hideStatus = bool("home.hideStatus", false, "Hide status bar")
    val hideNav = bool("home.hideNav", false, "Hide navigation bar")
    val dim = int("home.dim", 0, 0..90, "%", "Dim wallpaper")
    val scrim = int("home.scrim", 30, 0..100, "%", "Edge shading", "Darkens the top and bottom of the wallpaper")
    val parallax = bool("home.parallax", true, "Scroll wallpaper with pages")
    val orientation = choice("home.orientation", "Portrait", listOf("Portrait", "Landscape", "Auto"), "Orientation")
    val jiggle = bool("home.jiggle", true, "Jiggle while editing")
    val pill = bool("home.pill", true, "Live pill", "Shows media and charging at the top of the home screen")

    // ---------------------------------------------------------------- Dock
    init { section("Dock"); group("Layout") }
    val dock = bool("dock.on", true, "Show dock")
    val dockCount = int("dock.count", 5, 2..10, "", "Icons")
    val dockPages = int("dock.pages", 1, 1..5, "", "Dock pages", "Swipe the dock sideways")
    val dockSearch = choice("dock.search", "None", listOf("None", "Above dock", "Below dock"), "Search bar")
    init { group("Look") }
    val dockStyle = choice("dock.style", "Floating", listOf("None", "Floating", "Full width", "Line"), "Background")
    val dockAlpha = int("dock.alpha", 55, 0..100, "%", "Background opacity").whenever { !(dockStyle eq "None") }
    val dockColor = color("dock.color", "Background colour").whenever { !(dockStyle eq "None") }
    val dockRadius = int("dock.radius", 28, 0..48, "dp", "Corner radius").whenever { dockStyle eq "Floating" }
    val dockIcon = int("dock.icon", 100, 60..150, "%", "Icon size", "Relative to the home screen")
    val dockMargin = int("dock.margin", 12, 0..48, "dp", "Side margin")
    val dockBottom = int("dock.bottom", 8, 0..64, "dp", "Bottom margin")

    // ---------------------------------------------------------------- Drawer
    init { section("App drawer"); group("Layout") }
    val drawerStyle = choice("drawer.style", "Grid", listOf("Grid", "List", "Pages", "Library", "Words"), "Style", "Library sorts apps into categories. Words is a wall of names sized by use")
    val drawerCols = int("drawer.cols", 5, 1..12, "", "Columns").whenever { drawerStyle.value in listOf("Grid", "Pages") }
    val drawerGap = int("drawer.gap", 14, 0..48, "dp", "Row spacing")
    val drawerSort = choice("drawer.sort", "Name", listOf("Name", "Most used", "Recent", "Newest", "Colour"), "Sort by")
    val drawerHeaders = bool("drawer.headers", true, "Letter headers").whenever { drawerStyle.value in listOf("Grid", "List") && drawerSort eq "Name" }
    val drawerTabs = choice("drawer.tabs", "None", listOf("None", "Categories", "Tags", "Work profile"), "Tabs")
    val drawerSuggest = int("drawer.suggest", 5, 0..12, "", "Suggested apps", "Learned on this phone from time of day and use")
    init { group("Look") }
    val drawerAlpha = int("drawer.alpha", 90, 0..100, "%", "Background opacity")
    val drawerIcon = int("drawer.icon", 100, 60..150, "%", "Icon size")
    val drawerSearch = choice("drawer.search", "Top", listOf("Top", "Bottom", "None"), "Search bar")
    val drawerScroll = bool("drawer.scroller", true, "Letter scroller")
    init { group("Behaviour") }
    val drawerKeyboard = bool("drawer.keyboard", false, "Open keyboard straight away")
    val drawerClose = bool("drawer.close", true, "Close after opening an app")

    // ---------------------------------------------------------------- Folders
    init { section("Folders"); group("Closed") }
    val folderPreview = choice("folder.preview", "Grid 3x3", listOf("Grid 2x2", "Grid 3x3", "Fan", "Stack", "Line", "Cover"), "Preview", "Cover shows the first app: tap opens it, swipe up opens the folder")
    val folderAlpha = int("folder.alpha", 45, 0..100, "%", "Plate opacity")
    val folderColor = color("folder.color", "Plate colour")
    init { group("Open") }
    val folderCols = int("folder.cols", 4, 2..8, "", "Columns")
    val folderFull = bool("folder.full", false, "Full screen")
    val folderClose = bool("folder.close", true, "Close after opening an app")

    // ---------------------------------------------------------------- Search
    init { section("Search"); group("Sources") }
    val sApps = bool("search.apps", true, "Apps")
    val sShortcuts = bool("search.shortcuts", true, "App shortcuts", "Needs Strata to be the default launcher")
    val sContacts = bool("search.contacts", false, "Contacts", "Asks for contacts permission")
    val sCalc = bool("search.calc", true, "Calculator and units", "Try 18% of 240 or 5 mi in km")
    val sActions = bool("search.actions", true, "Launcher actions")
    val sSettings = bool("search.settings", true, "Settings", "Strata and Android settings")
    val sHidden = bool("search.hidden", false, "Include hidden apps")
    init { group("Web") }
    val engine = choice("search.engine", "DuckDuckGo", SearchEngine.engines.keys.toList(), "Search engine", "Prefix with g, yt, w, maps, gh, r or play to switch once")
    init { group("Behaviour") }
    val sRecent = bool("search.recent", true, "Remember recent searches")
    val sEnter = bool("search.enter", true, "Enter opens the first result")

    // ---------------------------------------------------------------- Gestures
    init { section("Gestures"); group("One finger") }
    val gUp = act("g.up", Act("drawer"), "Swipe up")
    val gDown = act("g.down", Act("search"), "Swipe down")
    val gDouble = act("g.double", Act("lock"), "Double tap")
    val gLong = act("g.long", Act("edit"), "Long press")
    val gHome = act("g.home", Act("page_main"), "Home button", "While already on the home screen")
    val gBack = act("g.back", Act.NONE, "Back", "While nothing is open")
    init { group("Two fingers") }
    val gUp2 = act("g.up2", Act("scenes"), "Swipe up")
    val gDown2 = act("g.down2", Act("control"), "Swipe down")
    val gPinch = act("g.pinch", Act("overview"), "Pinch in")
    val gSpread = act("g.spread", Act("palette"), "Spread apart")
    val gCw = act("g.cw", Act("studio"), "Rotate clockwise")
    val gCcw = act("g.ccw", Act("undo"), "Rotate anticlockwise")
    val gTap2 = act("g.tap2", Act("pie"), "Tap with two fingers")
    init { group("Radial menu") }
    val pie = listOf("drawer", "search", "torch", "control", "scenes", "wallpaper_new", "surprise", "studio").mapIndexed { i, a -> act("pie.${i + 1}", Act(a), "Position ${i + 1}", if (i == 0) "At the top, then clockwise. Set one to “Do nothing” to leave it out" else "") }
    init { group("Edges and corners") }
    val gLeftDown = act("g.leftDown", Act("notifications"), "Swipe down on left side")
    val gRightDown = act("g.rightDown", Act("control"), "Swipe down on right side")
    val gSplit = bool("g.split", false, "Split swipe down by side", "Left and right sides get their own action, as on iOS")
    val gDockUp = act("g.dockUp", Act("drawer"), "Swipe up on dock")
    init { group("Feel") }
    val gSens = int("g.sens", 100, 40..200, "%", "Sensitivity")

    // ---------------------------------------------------------------- Privacy
    init { section("Privacy"); group("Protection") }
    val lockStudio = bool("privacy.studio", false, "Lock Studio", "Ask for your screen lock before changing anything")
    val lockHidden = bool("privacy.hidden", true, "Lock hidden apps", "Ask for your screen lock before showing them")
    init { group("Automation") }
    val external = bool("privacy.external", false, "Allow other apps to run actions", "Lets Tasker and similar send strata://run links")

    val byKey by lazy { all.associateBy { it.key } }

    /** Only what differs from the defaults. */
    fun snapshot(): Map<String, String> = all.filter { it.modified }.associate { it.key to it.encoded() }
    fun restore(m: Map<String, String>) = all.forEach { it.load(m[it.key]) }
}
