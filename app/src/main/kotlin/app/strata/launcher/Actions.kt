package app.strata.launcher

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import app.strata.launcher.ui.Ui

data class ActionDef(val id: String, val title: String, val group: String, val arg: String = "", val words: String = "")

/** Registry of everything a gesture, icon, rule, search result or external link can trigger. */
object Actions {
    val all = listOf(
        ActionDef("none", "Do nothing", "Basic"),
        ActionDef("app", "Open an app", "Basic", "app"),
        ActionDef("url", "Open a link", "Basic", "text"),
        ActionDef("drawer", "App drawer", "Launcher", words = "all apps"),
        ActionDef("search", "Search", "Launcher"),
        ActionDef("palette", "Command palette", "Launcher", words = "commands actions"),
        ActionDef("control", "Control panel", "Launcher", words = "toggles brightness volume"),
        ActionDef("today", "Today page", "Launcher"),
        ActionDef("page_main", "Main page", "Launcher"),
        ActionDef("page_next", "Next page", "Launcher"),
        ActionDef("page_prev", "Previous page", "Launcher"),
        ActionDef("edit", "Edit home screen", "Launcher", words = "arrange move jiggle"),
        ActionDef("overview", "Page overview", "Launcher", words = "reorder pages"),
        ActionDef("widgets", "Add a widget", "Launcher"),
        ActionDef("studio", "Open Studio", "Launcher", words = "settings customise customize preferences theme"),
        ActionDef("wallpaper", "Wallpaper lab", "Launcher", words = "background generate"),
        ActionDef("hidden", "Hidden apps", "Launcher"),
        ActionDef("undo", "Undo last change", "Launcher"),
        ActionDef("redo", "Redo", "Launcher"),
        ActionDef("toggle_lock", "Lock or unlock layout", "Launcher"),
        ActionDef("scenes", "Choose a scene", "Scenes", words = "profile focus"),
        ActionDef("scene", "Switch to a scene", "Scenes", "scene"),
        ActionDef("scene_next", "Next scene", "Scenes"),
        ActionDef("mode", "Toggle light and dark", "Look", words = "theme night"),
        ActionDef("labels", "Toggle labels", "Look"),
        ActionDef("style_next", "Next icon style", "Look"),
        ActionDef("palette_next", "Next mineral", "Look", words = "colour color"),
        ActionDef("notifications", "Notification shade", "System"),
        ActionDef("quick", "Quick settings", "System"),
        ActionDef("lock", "Lock screen", "System", words = "sleep off"),
        ActionDef("recents", "Recent apps", "System"),
        ActionDef("power", "Power menu", "System", words = "shutdown restart"),
        ActionDef("shot", "Screenshot", "System"),
        ActionDef("split", "Split screen", "System"),
        ActionDef("torch", "Flashlight", "Device", words = "torch"),
        ActionDef("ringer", "Cycle ringer mode", "Device", words = "silent vibrate mute"),
        ActionDef("volume", "Volume panel", "Device"),
        ActionDef("internet", "Internet panel", "Device", words = "wifi data network"),
        ActionDef("bluetooth", "Bluetooth settings", "Device"),
        ActionDef("android", "Android settings", "Device"),
        ActionDef("battery", "Battery settings", "Device"),
        ActionDef("camera", "Camera", "Device", words = "photo"),
        ActionDef("alarm", "Alarms", "Device", words = "clock"),
        ActionDef("timer", "Start a timer", "Device", "number"),
        ActionDef("assistant", "Assistant", "Device", words = "voice"),
        ActionDef("play", "Play or pause", "Media", words = "music"),
        ActionDef("next", "Next track", "Media", words = "skip music"),
        ActionDef("prev", "Previous track", "Media", words = "music"),
    )
    val byId = all.associateBy { it.id }
    fun title(a: Act) = when (a.id) {
        "app" -> Core.appIndex[a.arg]?.let { "Open ${it.label}" } ?: "Open an app"
        "scene" -> Core.scenes.firstOrNull { it.id == a.arg }?.let { "Scene: ${it.name}" } ?: "Switch to a scene"
        "url" -> a.arg.ifEmpty { "Open a link" }
        "timer" -> "Start a ${a.arg.ifEmpty { "5" }} minute timer"
        else -> byId[a.id]?.title ?: "Do nothing"
    }

    fun run(a: Act, c: Context) {
        if (a.isNone) return
        val key = { k: Int -> c.getSystemService(AudioManager::class.java).run { dispatchMediaKeyEvent(KeyEvent(0, k)); dispatchMediaKeyEvent(KeyEvent(1, k)) }; Unit }
        when (a.id) {
            "app" -> Core.appIndex[a.arg]?.let { launch(it, c) } ?: Ui.toast("That app is not installed")
            "url" -> open(c, Intent(Intent.ACTION_VIEW, Uri.parse(if (":" in a.arg) a.arg else "https://${a.arg}")))
            "undo" -> Ui.toast(if (Core.undo()) "Undone" else "Nothing to undo")
            "redo" -> Ui.toast(if (Core.redo()) "Redone" else "Nothing to redo")
            "toggle_lock" -> { Prefs.lock.set(!Prefs.lock()); Ui.toast(if (Prefs.lock()) "Layout locked" else "Layout unlocked") }
            "scene" -> if (!Core.switchScene(a.arg)) Ui.toast("That scene no longer exists")
            "scene_next" -> if (Core.scenes.isEmpty()) Ui.toast("No scenes saved yet") else Core.nextScene()
            "mode" -> Prefs.mode.set(if (Ui.dark) "Light" else "Dark")
            "labels" -> Prefs.labelHome.set(!Prefs.labelHome())
            "style_next" -> cycle(Prefs.iconStyle)
            "palette_next" -> cycle(Prefs.palette)
            "notifications" -> shade(c, "expandNotificationsPanel", AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            "quick" -> shade(c, "expandSettingsPanel", AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            "lock" -> if (Build.VERSION.SDK_INT >= 28) press(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) else Ui.toast("Locking needs Android 9")
            "recents" -> press(AccessibilityService.GLOBAL_ACTION_RECENTS)
            "power" -> press(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
            "split" -> press(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            "shot" -> if (Build.VERSION.SDK_INT >= 28) press(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) else Ui.toast("Screenshots need Android 9")
            "torch" -> torch(c)
            "ringer" -> ringer(c)
            "volume" -> c.getSystemService(AudioManager::class.java).adjustSuggestedStreamVolume(AudioManager.ADJUST_SAME, AudioManager.STREAM_MUSIC, AudioManager.FLAG_SHOW_UI)
            "internet" -> open(c, Intent(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS))
            "bluetooth" -> open(c, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "android" -> open(c, Intent(Settings.ACTION_SETTINGS))
            "battery" -> open(c, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
            "camera" -> open(c, Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            "alarm" -> open(c, Intent(AlarmClock.ACTION_SHOW_ALARMS))
            "timer" -> open(c, Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, (a.arg.toIntOrNull() ?: 5) * 60).putExtra(AlarmClock.EXTRA_SKIP_UI, false))
            "assistant" -> open(c, Intent(Intent.ACTION_VOICE_COMMAND))
            "play" -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "next" -> key(KeyEvent.KEYCODE_MEDIA_NEXT)
            "prev" -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            else -> Ui.perform(a.id)
        }
    }

    private fun cycle(p: ChoicePref) { val n = p.options[(p.options.indexOf(p.value) + 1) % p.options.size]; p.set(n); Ui.toast(n) }

    fun open(c: Context, i: Intent): Boolean = try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
    catch (e: ActivityNotFoundException) { Ui.toast("No app can do that"); false } catch (e: SecurityException) { Ui.toast("Android blocked that"); false }

    private fun press(action: Int) { if (!Keys.press(action)) Ui.ask(Ui.Grant.KEYS) }

    /** The public route needs accessibility; the old status bar service still works on most phones without it. */
    @SuppressLint("WrongConstant", "PrivateApi")
    private fun shade(c: Context, method: String, fallback: Int) {
        if (Keys.press(fallback)) return
        runCatching { val s = c.getSystemService("statusbar"); Class.forName("android.app.StatusBarManager").getMethod(method).invoke(s) }.onFailure { Ui.ask(Ui.Grant.KEYS) }
    }

    var torchOn = false; private set
    private var torchHooked = false
    fun torch(c: Context) = runCatching {
        val m = c.getSystemService(CameraManager::class.java)
        if (!torchHooked) { torchHooked = true; m.registerTorchCallback(object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, on: Boolean) { torchOn = on; Ui.torch = on } }, null) }
        val id = m.cameraIdList.first { m.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        m.setTorchMode(id, !Ui.torch); Ui.torch = !Ui.torch
    }.onFailure { Ui.toast("No flashlight available") }

    private fun ringer(c: Context) {
        val m = c.getSystemService(AudioManager::class.java)
        runCatching {
            m.ringerMode = when (m.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE; AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT; else -> AudioManager.RINGER_MODE_NORMAL }
            Ui.toast(when (m.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> "Ringer on"; AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"; else -> "Silent" })
        }.onFailure { open(c, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
    }

    // ------------------------------------------------------------ launching apps

    /** Checks the app's lock and pause first, then opens it. */
    fun launch(app: AppInfo, c: Context, from: Rect? = null) {
        val m = Core.meta[app.key]
        val go = { if ((m?.pause ?: 0) > 0) Ui.pause = Ui.Pause(app, m!!.pause, from) else start(app, c, from) }
        if (m?.locked == true) Ui.unlock("Open ${app.label}") { go() } else go()
    }
    fun start(app: AppInfo, c: Context, from: Rect? = null) {
        runCatching { Apps.launcher.startMainActivity(app.component, app.user, from, options(c, from)) }
            .onSuccess { Core.recordLaunch(app.key); Ui.launched() }.onFailure { Ui.toast("${app.label} could not be opened") }
    }
    fun shortcut(i: Item, c: Context, from: Rect? = null) = shortcut(i.app.substringBefore('#'), i.shortcutId, Apps.user(i.app.substringAfter('#').toLongOrNull() ?: 0), c, from)
    fun shortcut(pkg: String, id: String, user: android.os.UserHandle, c: Context, from: Rect? = null) {
        runCatching { Apps.launcher.startShortcut(pkg, id, from, options(c, from), user) }.onSuccess { Ui.launched() }.onFailure { Ui.toast("That shortcut is no longer available") }
    }
    private fun options(c: Context, r: Rect?) = when (Prefs.openAnim()) {
        "Zoom" -> Ui.view?.takeIf { r != null }?.let { ActivityOptions.makeClipRevealAnimation(it, r!!.left, r.top, r.width(), r.height()) }
        "Slide" -> ActivityOptions.makeCustomAnimation(c, R.anim.slide_in, R.anim.hold)
        "Fade" -> ActivityOptions.makeCustomAnimation(c, android.R.anim.fade_in, R.anim.hold)
        "None" -> ActivityOptions.makeCustomAnimation(c, 0, 0)
        else -> null
    }?.toBundle()

    fun webSearch(c: Context, q: String) {
        val (_, url, _) = SearchEngine.web(q, Prefs.engine())
        try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: ActivityNotFoundException) { open(c, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q)) }
    }
}
