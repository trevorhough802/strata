package app.strata.launcher

import kotlinx.serialization.Serializable

/** An executable command. [id] refers to an entry in [Actions]; [arg] is its parameter (app key, URL, scene id…). */
@Serializable
data class Act(val id: String = "none", val arg: String = "", val label: String = "") {
    val isNone get() = id == "none"
    companion object { val NONE = Act() }
}

@Serializable
enum class Kind { APP, SHORTCUT, ACTION, FOLDER, WIDGET, BUILTIN, STACK }

/**
 * Anything that can sit on a page or in the dock. One flat type rather than a hierarchy: items change kind
 * (app -> folder, widget -> stack) and the unused fields cost nothing.
 */
@Serializable
data class Item(
    val id: Long,
    val kind: Kind,
    val x: Int = 0,
    val y: Int = 0,
    val w: Int = 1,
    val h: Int = 1,
    /** App key ("pkg/cls#userSerial"); for SHORTCUT, "pkg#userSerial". */
    val app: String = "",
    val title: String = "",
    val shortcutId: String = "",
    val act: Act = Act.NONE,
    /** Folder contents (app keys). */
    val apps: List<String> = emptyList(),
    /** Smart folder rule: "", "cat:<name>", "tag:<name>", "recent", "most", "new". */
    val smart: String = "",
    val widgetId: Int = -1,
    /** Which app widget this is, so it can be set up again after moving to another phone. */
    val provider: String = "",
    val builtin: String = "",
    val opts: Map<String, String> = emptyMap(),
    val stack: List<Item> = emptyList(),
    val swipeUp: Act = Act.NONE,
    val swipeDown: Act = Act.NONE,
    val color: Int = 0,
) {
    val isIcon get() = kind == Kind.APP || kind == Kind.SHORTCUT || kind == Kind.ACTION || kind == Kind.FOLDER
    val isWidget get() = kind == Kind.WIDGET || kind == Kind.BUILTIN || kind == Kind.STACK
}

@Serializable
data class Page(val id: Long, val items: List<Item> = emptyList())

@Serializable
data class Layout(
    val pages: List<Page> = listOf(Page(1)),
    val dock: List<Page> = listOf(Page(2)),
    val today: List<Item> = emptyList(),
) {
    fun allItems(): Sequence<Item> = sequence {
        (pages + dock).forEach { p -> p.items.forEach { yield(it); yieldAll(it.stack) } }
        today.forEach { yield(it) }
    }
    fun find(id: Long): Item? = allItems().firstOrNull { it.id == id }
    fun map(f: (Item) -> Item?): Layout = Layout(
        pages.map { p -> p.copy(items = p.items.mapNotNull(f)) },
        dock.map { p -> p.copy(items = p.items.mapNotNull(f)) },
        today.mapNotNull(f),
    )
    fun update(id: Long, f: (Item) -> Item): Layout = map { i ->
        if (i.id == id) f(i) else if (i.stack.any { it.id == id }) i.copy(stack = i.stack.map { if (it.id == id) f(it) else it }) else i
    }
    fun remove(id: Long): Layout = map { i ->
        when {
            i.id == id -> null
            i.stack.any { it.id == id } -> {
                val left = i.stack.filter { it.id != id }
                if (left.size == 1) left[0].copy(x = i.x, y = i.y, w = i.w, h = i.h) else i.copy(stack = left)
            }
            else -> i
        }
    }
}

/** Per-app overrides that apply everywhere the app appears. */
@Serializable
data class AppMeta(
    val label: String = "",
    /** "pack:<package>:<drawable>" or "file:<name>". */
    val icon: String = "",
    val hidden: Boolean = false,
    val locked: Boolean = false,
    /** Seconds of breathing room before the app opens. */
    val pause: Int = 0,
    val tags: List<String> = emptyList(),
    val category: String = "",
    val swipeUp: Act = Act.NONE,
    val swipeDown: Act = Act.NONE,
    val doubleTap: Act = Act.NONE,
    /** Drawn untouched, ignoring global shape and style. */
    val rawIcon: Boolean = false,
    /** Minutes a day before Strata asks whether to go on. 0 is no limit. */
    val limit: Int = 0,
    /** Held back during a focus session. */
    val distracting: Boolean = false,
)

/** Several actions run in order. */
@Serializable
data class Macro(val id: String, val name: String, val steps: List<Act> = emptyList())

/** A line drawn on the gesture pad, normalised by [Strokes], and what it does. */
@Serializable
data class Drawn(val id: Long, val shape: List<Float>, val act: Act)

@Serializable
data class Usage(val count: Int = 0, val last: Long = 0, val hours: List<Int> = List(24) { 0 })

/** A complete saved state of the launcher: look plus layout. */
@Serializable
data class Scene(val id: String, val name: String, val prefs: Map<String, String>, val layout: Layout)

/** When [trigger] becomes true, run [act]. */
@Serializable
data class Rule(
    val id: Long,
    val trigger: String,
    /** Trigger-specific: "HH:mm" for time, percent for battery. */
    val arg: String = "",
    /** Days of week (1 = Monday) a time trigger is active on. */
    val days: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val act: Act = Act.NONE,
    val enabled: Boolean = true,
    /** Optional window for triggers other than time, "HH:mm" to "HH:mm" on [days]. Empty means always. */
    val from: String = "",
    val to: String = "",
)

/** A saved appearance, without layout, gestures or anything private. */
@Serializable
data class Look(val id: String, val name: String, val prefs: Map<String, String>)

@Serializable
data class SaveFile(
    val version: Int = 1,
    val prefs: Map<String, String> = emptyMap(),
    val layout: Layout = Layout(),
    val meta: Map<String, AppMeta> = emptyMap(),
    val usage: Map<String, Usage> = emptyMap(),
    val scenes: List<Scene> = emptyList(),
    val activeScene: String = "",
    val rules: List<Rule> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val onboarded: Boolean = false,
    val macros: List<Macro> = emptyList(),
    val drawn: List<Drawn> = emptyList(),
    /** When the running focus session ends, or 0. */
    val focusUntil: Long = 0,
    val looks: List<Look> = emptyList(),
)
