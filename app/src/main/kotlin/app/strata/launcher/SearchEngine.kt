package app.strata.launcher

import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Text matching, arithmetic, unit conversion and web shortcuts. Pure Kotlin. */
object SearchEngine {
    val engines = linkedMapOf(
        "DuckDuckGo" to "https://duckduckgo.com/?q=%s", "Google" to "https://www.google.com/search?q=%s", "Brave" to "https://search.brave.com/search?q=%s",
        "Startpage" to "https://www.startpage.com/do/search?q=%s", "Kagi" to "https://kagi.com/search?q=%s", "Bing" to "https://www.bing.com/search?q=%s", "Ecosia" to "https://www.ecosia.org/search?q=%s",
    )
    val prefixes = linkedMapOf(
        "g" to ("Google" to engines["Google"]!!), "yt" to ("YouTube" to "https://www.youtube.com/results?search_query=%s"), "w" to ("Wikipedia" to "https://en.wikipedia.org/w/index.php?search=%s"),
        "maps" to ("Maps" to "geo:0,0?q=%s"), "gh" to ("GitHub" to "https://github.com/search?q=%s"), "r" to ("Reddit" to "https://www.reddit.com/search/?q=%s"), "play" to ("Play Store" to "market://search?q=%s"),
    )

    /** (engine name, url, query) for [q], honouring a one-off prefix. */
    fun web(q: String, engine: String): Triple<String, String, String> {
        val (p, rest) = q.trim().split(" ", limit = 2).let { it[0].lowercase() to it.getOrElse(1) { "" } }
        val hit = prefixes[p].takeIf { rest.isNotBlank() }
        val (name, url) = hit ?: (engine to (engines[engine] ?: engines.values.first()))
        val text = if (hit != null) rest else q.trim()
        return Triple(name, url.replace("%s", URLEncoder.encode(text, "UTF-8")), text)
    }

    private val marks = Regex("\\p{Mn}+")
    fun fold(s: String) = marks.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")

    /** 0 means no match. Prefix beats initials beats substring beats scattered letters beats one typo. */
    fun score(query: String, target: String): Int {
        val q = fold(query).trim(); val t = fold(target)
        if (q.isEmpty() || t.isEmpty()) return 0
        if (t == q) return 1000
        if (t.startsWith(q)) return 900 - (t.length - q.length).coerceAtMost(99)
        val words = t.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.any { it.startsWith(q) }) return 750
        val initials = words.joinToString("") { it.take(1) } 
        val camel = target.filter { it.isUpperCase() }.lowercase()
        if (q.length > 1 && (initials.startsWith(q) || camel.startsWith(q))) return 700
        if (t.contains(q)) return 500
        if (q.length < 3) return 0
        if (words.any { it.length >= q.length - 1 && distance(q, it.take(q.length)) <= 1 }) return 300
        var i = 0; var gaps = 0; var last = -1
        for ((j, c) in t.withIndex()) if (i < q.length && c == q[i]) { if (last >= 0) gaps += j - last - 1; last = j; i++ }
        return if (i == q.length && gaps <= q.length) 200 - gaps else 0
    }

    /** Edit distance, counting a swapped neighbouring pair as one mistake. */
    fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    // ------------------------------------------------------------ calculator

    fun calc(input: String): String? {
        convert(input)?.let { return it }
        val s = input.lowercase().replace("×", "*").replace("÷", "/").replace("−", "-").replace(",", "").trim().trimEnd('=')
        if (s.none { it.isDigit() } && "pi" !in s) return null
        val expr = s.replace(Regex("([\\d.]+)\\s*%\\s*of\\s+"), "($1/100)*")
        if (!expr.contains(Regex("[-+*/^%(]|sqrt|\\d\\s*!"))) return null
        if (Regex("^-?[\\d.]+$").matches(expr)) return null
        return runCatching { Parser(expr).run() }.getOrNull()?.takeIf { it.isFinite() }?.let(::format)
    }

    fun format(v: Double): String {
        if (v == Math.rint(v) && abs(v) < 1e15) return "%,d".format(java.util.Locale.US, v.toLong())
        val digits = if (abs(v) >= 1) 6 else 10
        if (abs(v) >= 1e15 || (v != 0.0 && abs(v) < 1e-6)) return "%.6g".format(java.util.Locale.US, v)
        return "%,.${digits}f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
    }

    private class Parser(val s: String) {
        var i = 0
        fun run(): Double { val v = sum(); ws(); require(i == s.length); return v }
        fun ws() { while (i < s.length && s[i] == ' ') i++ }
        fun eat(c: Char): Boolean { ws(); if (i < s.length && s[i] == c) { i++; return true }; return false }
        fun sum(): Double { var v = product(); while (true) v = when { eat('+') -> v + product(); eat('-') -> v - product(); else -> return v } }
        fun product(): Double {
            var v = unary()
            while (true) v = when {
                eat('*') -> v * unary(); eat('/') -> v / unary()
                // "x%" before a number is modulo, otherwise percent.
                eat('%') -> { ws(); if (i < s.length && (s[i].isDigit() || s[i] == '(')) v % unary() else v / 100 }
                i < s.length && s[i] == '(' -> v * unary()
                else -> return v
            }
        }
        fun unary(): Double = if (eat('-')) -unary() else if (eat('+')) unary() else power()
        fun power(): Double { var b = atom(); while (eat('!')) b = fact(b); return if (eat('^')) b.pow(unary()) else b }
        fun fact(n: Double): Double { require(n >= 0 && n <= 170 && n == Math.rint(n)); return (1..n.toInt()).fold(1.0) { a, b -> a * b } }
        fun atom(): Double {
            ws()
            if (eat('(')) { val v = sum(); require(eat(')')); return v }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (i > st) return s.substring(st, i).toDouble()
            while (i < s.length && s[i].isLetter()) i++
            return when (val f = s.substring(st, i)) {
                "pi" -> PI; "e" -> Math.E
                else -> { val a = if (eat('(')) sum().also { require(eat(')')) } else unary(); fn(f, a) }
            }
        }
        fun fn(f: String, a: Double) = when (f) {
            "sqrt" -> sqrt(a); "sin" -> sin(Math.toRadians(a)); "cos" -> cos(Math.toRadians(a)); "tan" -> tan(Math.toRadians(a))
            "asin" -> Math.toDegrees(asin(a)); "acos" -> Math.toDegrees(acos(a)); "atan" -> Math.toDegrees(atan(a))
            "ln" -> ln(a); "log" -> log10(a); "abs" -> abs(a); else -> error("unknown")
        }
    }

    // ------------------------------------------------------------ units (dimension, factor to base)

    private val units: Map<String, Pair<String, Double>> = buildMap {
        fun add(dim: String, f: Double, vararg n: String) = n.forEach { put(it, dim to f) }
        add("len", 1.0, "m", "meter", "meters", "metre", "metres"); add("len", 1000.0, "km", "kilometers", "kilometres"); add("len", .01, "cm"); add("len", .001, "mm")
        add("len", 1609.344, "mi", "mile", "miles"); add("len", .9144, "yd", "yard", "yards"); add("len", .3048, "ft", "foot", "feet"); add("len", .0254, "in", "inch", "inches"); add("len", 1852.0, "nmi")
        add("mass", 1.0, "kg", "kilos"); add("mass", .001, "g", "gram", "grams"); add("mass", .45359237, "lb", "lbs", "pound", "pounds"); add("mass", .028349523125, "oz", "ounce", "ounces"); add("mass", 6.35029318, "st", "stone")
        add("vol", 1.0, "l", "litre", "litres", "liter", "liters"); add("vol", .001, "ml"); add("vol", 3.785411784, "gal", "gallon", "gallons"); add("vol", .2365882365, "cup", "cups"); add("vol", .0147867648, "tbsp"); add("vol", .00492892159, "tsp"); add("vol", .473176473, "pt", "pint", "pints")
        add("speed", 1.0, "m/s", "mps"); add("speed", 1 / 3.6, "km/h", "kph", "kmh"); add("speed", .44704, "mph"); add("speed", .514444, "kn", "knots")
        add("data", 1.0, "b", "bytes"); add("data", 1e3, "kb"); add("data", 1e6, "mb"); add("data", 1e9, "gb"); add("data", 1e12, "tb"); add("data", 1024.0, "kib"); add("data", 1048576.0, "mib"); add("data", 1073741824.0, "gib")
        add("time", 1.0, "s", "sec", "seconds"); add("time", 60.0, "min", "minutes"); add("time", 3600.0, "h", "hr", "hours"); add("time", 86400.0, "day", "days"); add("time", 604800.0, "week", "weeks")
        add("area", 1.0, "m2", "sqm"); add("area", .09290304, "ft2", "sqft"); add("area", 4046.8564224, "acre", "acres"); add("area", 10000.0, "ha", "hectares")
    }
    private val conv = Regex("^(-?[\\d.,]+)\\s*°?([a-z0-9/]+)\\s+(?:in|to|as)\\s+°?([a-z0-9/]+)$")

    fun convert(input: String): String? {
        val m = conv.find(input.lowercase().trim()) ?: return null
        val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val (a, b) = m.groupValues[2] to m.groupValues[3]
        val temp = setOf("c", "f", "k")
        if (a in temp && b in temp) {
            val c = when (a) { "f" -> (v - 32) / 1.8; "k" -> v - 273.15; else -> v }
            val r = when (b) { "f" -> c * 1.8 + 32; "k" -> c + 273.15; else -> c }
            return format(Math.round(r * 100) / 100.0) + if (b == "k") " K" else " °${b.uppercase()}"
        }
        val (da, fa) = units[a] ?: return null
        val (db, fb) = units[b] ?: return null
        return if (da != db) null else format(v * fa / fb) + " " + b
    }
}
