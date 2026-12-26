package app.strata.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.util.Calendar

data class AppInfo(
    val key: String, val pkg: String, val cls: String, val user: UserHandle, val serial: Long,
    val rawLabel: String, val category: String, val installed: Long, val work: Boolean, val info: LauncherActivityInfo?,
) {
    val label: String get() = Core.meta[key]?.label?.ifEmpty { null } ?: rawLabel
    val cat: String get() = Core.meta[key]?.category?.ifEmpty { null } ?: category
    val component get() = ComponentName(pkg, cls)
}

object Apps {
    lateinit var ctx: Context
    val launcher: LauncherApps by lazy { ctx.getSystemService(LauncherApps::class.java) }
    val users: UserManager by lazy { ctx.getSystemService(UserManager::class.java) }

    fun init(c: Context, onChange: () -> Unit) {
        ctx = c
        launcher.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) { cache.evictAll(); onChange() }
            override fun onPackageAdded(p: String, u: UserHandle) = onChange()
            override fun onPackageChanged(p: String, u: UserHandle) { cache.evictAll(); onChange() }
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = onChange()
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = onChange()
        })
    }

    fun load(): List<AppInfo> = users.userProfiles.flatMap { u ->
        val serial = users.getSerialNumberForUser(u)
        runCatching { launcher.getActivityList(null, u) }.getOrDefault(emptyList()).map { i ->
            AppInfo(
                "${i.componentName.packageName}/${i.componentName.className}#$serial", i.componentName.packageName, i.componentName.className,
                u, serial, i.label.toString(), Categories.of(i.componentName.packageName, i.label.toString(), i.applicationInfo.category),
                i.firstInstallTime, u != Process.myUserHandle(), i,
            )
        }
    }.filter { it.pkg != ctx.packageName }.sortedBy { it.rawLabel.lowercase() }

    fun user(serial: Long): UserHandle = users.getUserForSerialNumber(serial) ?: Process.myUserHandle()

    // ------------------------------------------------------------ shortcuts

    fun shortcuts(pkg: String, user: UserHandle, id: String? = null): List<ShortcutInfo> = runCatching {
        if (!launcher.hasShortcutHostPermission()) return emptyList()
        val q = LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        if (id != null) q.setShortcutIds(listOf(id))
        launcher.getShortcuts(q, user).orEmpty().filter { it.isEnabled }.distinctBy { it.id }.sortedBy { it.rank }
    }.getOrDefault(emptyList())

    /** The system drops shortcuts nobody pins, so tell it about every one the layout uses. */
    fun syncPins(layout: Layout) = runCatching {
        if (!launcher.hasShortcutHostPermission()) return@runCatching
        layout.allItems().filter { it.kind == Kind.SHORTCUT }.groupBy { it.app }.forEach { (k, items) ->
            launcher.pinShortcuts(k.substringBefore('#'), items.map { it.shortcutId }.distinct(), user(k.substringAfter('#').toLongOrNull() ?: 0))
        }
    }

    // ------------------------------------------------------------ icons

    private val cache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(k: String, v: ImageBitmap) = v.width * v.height * 4
    }
    private fun cacheKey(id: String, spec: IconSpec, size: Int) = "$id|${Core.meta[id]?.icon}|${Core.meta[id]?.rawIcon}|$size|${spec.hashCode()}"
    fun cached(id: String, spec: IconSpec, size: Int): ImageBitmap? = cache.get(cacheKey(id, spec, size))

    suspend fun icon(app: AppInfo, spec: IconSpec, size: Int): ImageBitmap? = withContext(Dispatchers.Default) {
        val key = cacheKey(app.key, spec, size)
        cache.get(key) ?: runCatching {
            val meta = Core.meta[app.key]
            val (d, pack) = resolve(app, meta, spec)
            IconRenderer.render(d, spec, size, pack, meta?.rawIcon == true).also { cache.put(key, it) }
        }.getOrNull()
    }

    private fun resolve(app: AppInfo, meta: AppMeta?, spec: IconSpec): Pair<Drawable, Boolean> {
        meta?.icon?.takeIf { it.isNotEmpty() }?.let { custom(it) }?.let { return it to true }
        if (spec.pack.isNotEmpty()) IconPacks.get(spec.pack)?.iconFor(app.component, spec.day)?.let { return it to true }
        if (meta?.rawIcon != true) LiveIcons.of(app.pkg)?.let { return it to false }
        val d = app.info?.getIcon(ctx.resources.displayMetrics.densityDpi.coerceAtLeast(480)) ?: ctx.packageManager.defaultActivityIcon
        return d to false
    }

    fun custom(ref: String): Drawable? = runCatching {
        if (ref.startsWith("pack:")) { val (_, p, n) = ref.split(":", limit = 3); IconPacks.get(p)?.drawable(n) }
        else BitmapFactory.decodeFile(File(ctx.filesDir, ref.removePrefix("file:")).path)?.let { BitmapDrawable(ctx.resources, it) }
    }.getOrNull()

    suspend fun shortcutIcon(item: Item, spec: IconSpec, size: Int): ImageBitmap? = withContext(Dispatchers.Default) {
        val key = cacheKey(item.app + "/" + item.shortcutId, spec, size)
        cache.get(key) ?: runCatching {
            val s = shortcuts(item.app.substringBefore('#'), user(item.app.substringAfter('#').toLongOrNull() ?: 0), item.shortcutId).first()
            IconRenderer.render(launcher.getShortcutIconDrawable(s, 480)!!, spec, size).also { cache.put(key, it) }
        }.getOrNull()
    }

    private val hues = HashMap<String, Float>()
    fun hue(app: AppInfo): Float = hues.getOrPut(app.key) {
        runCatching { IconRenderer.hueKey(IconRenderer.average(IconRenderer.render(app.info!!.getIcon(160), IconSpec(shadow = 0f), 32).asAndroidBitmap())) }.getOrDefault(500f)
    }
}

object Categories {
    val names = listOf("Social", "Productivity", "Media", "Creativity", "Games", "Travel", "Shopping", "Finance", "Health", "News", "Utilities", "Other")
    private val words = listOf(
        "Finance" to "bank|pay|wallet|finance|invest|crypto|money|cash",
        "Health" to "health|fitness|workout|medic|sleep|run|strava",
        "Shopping" to "shop|store.app|amazon|ebay|market|deliver|food|eats|vending",
        "Social" to "messag|chat|whatsapp|telegram|signal|discord|social|contact|dialer|phone|mms|sms|mastodon|reddit|instagram",
        "Creativity" to "camera|photo|gallery|draw|paint|edit|studio|design",
        "Media" to "music|video|player|spotify|youtube|podcast|radio|tv|audio|book|read|record",
        "Travel" to "map|navig|travel|uber|flight|transit|train|weather",
        "Productivity" to "mail|calendar|note|docs|sheet|office|drive|task|todo|slack|browser|chrome|firefox|webview",
        "Utilities" to "setting|calc|clock|file|tool|vpn|terminal|scan|manager|search",
    ).map { (c, r) -> c to Regex(r) }

    fun of(pkg: String, label: String, system: Int): String = when (system) {
        ApplicationInfo.CATEGORY_GAME -> "Games"
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Media"
        ApplicationInfo.CATEGORY_IMAGE -> "Creativity"
        ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        ApplicationInfo.CATEGORY_NEWS -> "News"
        ApplicationInfo.CATEGORY_MAPS -> "Travel"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
        else -> "$pkg $label".lowercase().let { s -> words.firstOrNull { it.second.containsMatchIn(s) }?.first ?: "Other" }
    }
}

/** ADW-format icon packs, the format every major Android launcher and pack uses. */
class IconPack(val pkg: String, private val res: Resources, private val map: Map<String, String>, private val calendars: Map<String, String>) {
    val drawables: List<String> by lazy { map.values.distinct().sorted() }

    fun drawable(name: String): Drawable? {
        @Suppress("DiscouragedApi") val id = res.getIdentifier(name, "drawable", pkg)
        return if (id == 0) null else runCatching { res.getDrawable(id, null) }.getOrNull()
    }
    fun iconFor(c: ComponentName, day: Int): Drawable? {
        val k = "ComponentInfo{${c.packageName}/${c.className}}"
        calendars[k]?.let { p -> drawable(p + day)?.let { return it } }
        return map[k]?.let(::drawable)
    }
}

object IconPacks {
    private val loaded = HashMap<String, IconPack?>()

    fun installed(): List<Pair<String, String>> = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme").flatMap {
        Apps.ctx.packageManager.queryIntentActivities(Intent(it), 0)
    }.map { it.activityInfo.packageName to it.loadLabel(Apps.ctx.packageManager).toString() }.distinctBy { it.first }.sortedBy { it.second }

    @Synchronized fun get(pkg: String): IconPack? = loaded.getOrPut(pkg) {
        runCatching {
            val res = Apps.ctx.packageManager.getResourcesForApplication(pkg)
            @Suppress("DiscouragedApi") val id = res.getIdentifier("appfilter", "xml", pkg)
            val xml = if (id != 0) res.getXml(id) else XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), "UTF-8") }
            val (map, cal) = parse(xml)
            IconPack(pkg, res, map, cal)
        }.getOrNull()
    }

    fun parse(x: XmlPullParser): Pair<Map<String, String>, Map<String, String>> {
        val map = HashMap<String, String>(); val cal = HashMap<String, String>()
        while (x.next() != XmlPullParser.END_DOCUMENT) if (x.eventType == XmlPullParser.START_TAG) {
            val c = x.getAttributeValue(null, "component") ?: continue
            when (x.name) {
                "item" -> x.getAttributeValue(null, "drawable")?.let { map[c] = it }
                "calendar" -> x.getAttributeValue(null, "prefix")?.let { cal[c] = it }
            }
        }
        return map to cal
    }
    fun today() = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
}
