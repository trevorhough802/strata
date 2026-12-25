package app.strata.launcher

import kotlin.math.abs

/** Pure functions over grid pages. No Android types, so all of this is unit tested on the JVM. */
object GridOps {
    fun overlaps(a: Item, b: Item) = a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h

    fun inside(i: Item, cols: Int, rows: Int) = i.x >= 0 && i.y >= 0 && i.x + i.w <= cols && i.y + i.h <= rows

    fun fits(items: List<Item>, i: Item, cols: Int, rows: Int) =
        inside(i, cols, rows) && items.none { it.id != i.id && overlaps(it, i) }

    /** First free top-left cell in reading order. */
    fun firstFree(items: List<Item>, w: Int, h: Int, cols: Int, rows: Int): Pair<Int, Int>? {
        for (y in 0..rows - h) for (x in 0..cols - w)
            if (fits(items, Item(-1, Kind.APP, x, y, w, h), cols, rows)) return x to y
        return null
    }

    /** Free cell nearest to ([cx], [cy]); reading order breaks ties. */
    fun nearestFree(items: List<Item>, w: Int, h: Int, cx: Int, cy: Int, cols: Int, rows: Int): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null
        var bestD = Int.MAX_VALUE
        for (y in 0..rows - h) for (x in 0..cols - w) {
            val d = abs(x - cx) + abs(y - cy)
            if (d < bestD && fits(items, Item(-1, Kind.APP, x, y, w, h), cols, rows)) { best = x to y; bestD = d }
        }
        return best
    }

    /**
     * Put [item] at its own x/y and move whatever it lands on to the nearest free space.
     * Returns null when something displaced has nowhere to go; the caller keeps the old page.
     */
    fun place(items: List<Item>, item: Item, cols: Int, rows: Int): List<Item>? {
        if (!inside(item, cols, rows)) return null
        val others = items.filter { it.id != item.id }
        val (hit, keep) = others.partition { overlaps(it, item) }
        val out = (keep + item).toMutableList()
        for (d in hit.sortedByDescending { it.w * it.h }) {
            val (x, y) = nearestFree(out, d.w, d.h, d.x, d.y, cols, rows) ?: return null
            out += d.copy(x = x, y = y)
        }
        return out
    }

    /** Insert into a single row, shifting neighbours along instead of scattering them. Used by the dock. */
    fun insertRow(items: List<Item>, item: Item, slot: Int, cols: Int): List<Item>? {
        val others = items.filter { it.id != item.id }.sortedBy { it.x }
        if (others.size >= cols) return null
        val at = others.count { it.x < slot }.coerceAtMost(others.size)
        return centreRow(others.toMutableList().apply { add(at, item.copy(y = 0, w = 1, h = 1)) })
    }

    /** Renumber a row by its current order. */
    fun centreRow(items: List<Item>) = items.mapIndexed { i, it -> it.copy(x = i, y = 0) }

    /** iOS-style gravity: everything flows to the top-left in reading order. */
    fun compact(items: List<Item>, cols: Int, rows: Int): List<Item> {
        val out = mutableListOf<Item>()
        for (i in items.sortedWith(compareBy({ it.y }, { it.x }))) {
            val (x, y) = firstFree(out, i.w, i.h, cols, rows) ?: return items
            out += i.copy(x = x, y = y)
        }
        return out
    }

    /**
     * Refit pages to a new grid. Items keep their cell when it still exists, otherwise move to the nearest gap,
     * and overflow goes to new pages. Nothing is ever dropped.
     */
    fun refit(pages: List<Page>, cols: Int, rows: Int, newId: () -> Long): List<Page> {
        val spill = mutableListOf<Item>()
        val out = pages.map { p ->
            val kept = mutableListOf<Item>()
            for (raw in p.items.sortedWith(compareBy({ it.y }, { it.x }))) {
                val i = raw.copy(w = raw.w.coerceIn(1, cols), h = raw.h.coerceIn(1, rows))
                if (fits(kept, i, cols, rows)) kept += i
                else nearestFree(kept, i.w, i.h, i.x, i.y, cols, rows)
                    ?.let { (x, y) -> kept += i.copy(x = x, y = y) } ?: run { spill += i }
            }
            p.copy(items = kept)
        }.toMutableList()
        for (i in spill) {
            val idx = out.indexOfFirst { firstFree(it.items, i.w, i.h, cols, rows) != null }
                .takeIf { it >= 0 } ?: run { out += Page(newId()); out.lastIndex }
            val (x, y) = firstFree(out[idx].items, i.w, i.h, cols, rows)!!
            out[idx] = out[idx].copy(items = out[idx].items + i.copy(x = x, y = y))
        }
        return out
    }

    /** What dropping [src] onto [dst] makes, or null if the two do not combine. */
    fun merge(dst: Item, src: Item, folderName: String, id: Long): Item? = when {
        dst.kind == Kind.APP && src.kind == Kind.APP && dst.app != src.app ->
            Item(id, Kind.FOLDER, dst.x, dst.y, apps = listOf(dst.app, src.app), title = folderName)
        dst.kind == Kind.FOLDER && dst.smart.isEmpty() && src.kind == Kind.APP -> dst.copy(apps = (dst.apps + src.app).distinct())
        dst.kind == Kind.FOLDER && dst.smart.isEmpty() && src.kind == Kind.FOLDER && src.smart.isEmpty() ->
            dst.copy(apps = (dst.apps + src.apps).distinct())
        dst.isWidget && src.isWidget && dst.w == src.w && dst.h == src.h -> {
            val parts = (if (dst.kind == Kind.STACK) dst.stack else listOf(dst)) + (if (src.kind == Kind.STACK) src.stack else listOf(src))
            Item(id, Kind.STACK, dst.x, dst.y, dst.w, dst.h, stack = parts)
        }
        else -> null
    }
}
