package app.strata.launcher

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The formula language behind the Template widget.
 *
 *     {time:HH:mm}                     value with an argument
 *     {battery}% {bar:battery:12}      plain value, and a text gauge
 *     {if battery<20}Charge me{else}Fine{end}
 *
 * Unknown names stay visible as typed, so mistakes are easy to spot.
 */
object Template {
    val help = listOf(
        "{time:HH:mm}" to "Time or date in any pattern", "{battery}" to "Battery percent", "{charging}" to "1 while charging", "{temp}" to "Battery temperature",
        "{ram}" to "Memory used, percent", "{storage}" to "Storage used, percent", "{alarm}" to "Next alarm", "{media}" to "Song playing", "{artist}" to "Artist playing",
        "{notifications}" to "Notification count", "{apps}" to "Installed apps", "{greeting}" to "Good morning, and so on", "{day}" to "Day of the year", "{week}" to "Week number",
        "{bar:battery:10}" to "Gauge of any percentage", "{if battery<20}a{else}b{end}" to "Choose by comparison",
    )

    fun render(t: String, now: Date, vars: (String) -> String?): String {
        val (out, end) = block(t, 0, now, vars)
        return if (end < t.length) out + t.substring(end) else out
    }

    private fun block(t: String, from: Int, now: Date, vars: (String) -> String?): Pair<String, Int> {
        val sb = StringBuilder(); var i = from
        while (i < t.length) {
            if (t[i] != '{') { sb.append(t[i++]); continue }
            val close = t.indexOf('}', i)
            if (close < 0) { sb.append(t.substring(i)); return sb.toString() to t.length }
            val tok = t.substring(i + 1, close)
            when {
                tok == "else" || tok == "end" -> return sb.toString() to i
                tok.startsWith("if ") -> {
                    val (yes, a) = block(t, close + 1, now, vars)
                    var no = ""; var j = a
                    if (t.startsWith("{else}", j)) block(t, j + 6, now, vars).let { no = it.first; j = it.second }
                    if (t.startsWith("{end}", j)) j += 5
                    sb.append(if (test(tok.drop(3), vars)) yes else no); i = j
                }
                else -> { sb.append(value(tok, now, vars)); i = close + 1 }
            }
        }
        return sb.toString() to i
    }

    private fun value(tok: String, now: Date, vars: (String) -> String?): String {
        val p = tok.split(":", limit = 2)
        return when (p[0]) {
            "time", "date" -> runCatching { SimpleDateFormat(p.getOrElse(1) { "HH:mm" }, Locale.getDefault()).format(now) }.getOrDefault("{$tok}")
            "bar" -> {
                val a = p.getOrElse(1) { "" }.split(":")
                val v = vars(a[0])?.toFloatOrNull() ?: return "{$tok}"
                val n = (a.getOrNull(1)?.toIntOrNull() ?: 10).coerceIn(1, 60); val on = Math.round(v / 100 * n).coerceIn(0, n)
                "█".repeat(on) + "░".repeat(n - on)
            }
            else -> vars(tok) ?: "{$tok}"
        }
    }

    private val cmp = Regex("^\\s*(\\w+)\\s*(<=|>=|!=|=|<|>)\\s*(.*?)\\s*$")
    fun test(e: String, vars: (String) -> String?): Boolean {
        val m = cmp.find(e) ?: return vars(e.trim()).let { !it.isNullOrEmpty() && it != "0" }
        val (n, op, rhs) = m.destructured
        val lhs = vars(n).orEmpty()
        val a = lhs.toDoubleOrNull(); val b = rhs.toDoubleOrNull()
        val c = if (a != null && b != null) a.compareTo(b) else lhs.compareTo(rhs, true)
        return when (op) { "<" -> c < 0; ">" -> c > 0; "<=" -> c <= 0; ">=" -> c >= 0; "!=" -> c != 0; else -> c == 0 }
    }
}
