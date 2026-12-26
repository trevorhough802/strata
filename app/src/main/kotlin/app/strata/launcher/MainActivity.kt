package app.strata.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.core.animateFloatAsState
import app.strata.launcher.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private var onText: (String) -> Unit = {}
    private var onImage: (String) -> Unit = {}
    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) runCatching { contentResolver.openOutputStream(u)!!.use { it.write(Core.exportJson().encodeToByteArray()) } }.onSuccess { Ui.toast("Backup saved") }.onFailure { Ui.toast("Could not write that file") }
    }
    private val load = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) runCatching { contentResolver.openInputStream(u)!!.use { it.readBytes().decodeToString() } }.onSuccess { onText(it) }.onFailure { Ui.toast("Could not read that file") }
    }
    private val image = registerForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) Core.scope.launch {
            val name = withContext(Dispatchers.IO) { runCatching { importImage(u) }.getOrNull() }
            if (name != null) onImage(name) else Ui.toast("Could not read that picture")
        }
    }

    private var onPerson: (String, String) -> Unit = { _, _ -> }
    /** Android's own picker hands over just the chosen number, so this needs no contacts permission. */
    private val person = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val u = r.data?.data ?: return@registerForActivityResult
        runCatching { contentResolver.query(u, arrayOf("display_name", "data1"), null, null, null)!!.use { q -> q.moveToFirst(); onPerson(q.getString(0).orEmpty(), q.getString(1)) } }.onFailure { Ui.toast("Could not read that contact") }
    }
    fun pickPerson(f: (String, String) -> Unit) {
        onPerson = f
        runCatching { person.launch(android.content.Intent(android.content.Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }.onFailure { Ui.toast("No contacts app found") }
    }

    /** Copy a picked image into private storage, scaled down to something sensible. */
    private fun importImage(u: android.net.Uri): String {
        val bytes = contentResolver.openInputStream(u)!!.use { it.readBytes() }
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        val b = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = (maxOf(o.outWidth, o.outHeight) / 1200).coerceAtLeast(1) })!!
        val name = "img_${Core.newId()}.png"
        File(filesDir, name).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }

    fun exportBackup() = save.launch("strata-backup.json")
    fun importBackup(f: (String) -> Unit) { onText = f; load.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
    fun pickImage(f: (String) -> Unit) { onImage = f; image.launch("image/*") }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        Ui.activity = this; Ui.unlocker = ::confirm
        Hosted.init(this); Hosted.sweep()
        if (Build.VERSION.SDK_INT >= 27) WallpaperManager.getInstance(this).let { wm ->
            runCatching { readWallpaper(wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)) }
            wm.addOnColorsChangedListener(wallListener, android.os.Handler(mainLooper))
        }
        setContent { StrataTheme { Root() } }
        external(intent)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (i.action == Intent.ACTION_MAIN && i.hasCategory(Intent.CATEGORY_HOME)) {
            // The home button. If something is open, close it; otherwise do what the user chose.
            val foreground = hasWindowFocus()
            if (Ui.busy || Ui.editing || Ui.pause != null || Ui.grant != null) Ui.closeAll() else if (foreground) Actions.run(Prefs.gHome(), this)
        }
        external(i)
    }

    private fun external(i: Intent?) {
        val u = i?.data?.takeIf { it.scheme == "strata" && it.host == "run" } ?: return
        if (!Prefs.external()) return Ui.toast("Another app tried to run an action. Allow this in Studio, Privacy")
        val id = u.lastPathSegment ?: return
        if (id in Actions.byId) Actions.run(Act(id, u.getQueryParameter("arg").orEmpty()), this)
    }

    override fun onStart() { super.onStart(); Hosted.start() }
    override fun onStop() { super.onStop(); Hosted.stop(); Core.flush(); if (Ui.sheets.none { it is Ui.Sheet.EditApp || it is Ui.Sheet.EditItem || it is Ui.Sheet.Studio || it is Ui.Sheet.Widgets }) Ui.hiddenUnlocked = false }
    override fun onResume() { super.onResume(); Ui.activity = this; Ui.homeResumed++ }
    @get:androidx.annotation.RequiresApi(27)
    private val wallListener by lazy { WallpaperManager.OnColorsChangedListener { c, which -> if (Build.VERSION.SDK_INT >= 27 && which and WallpaperManager.FLAG_SYSTEM != 0) readWallpaper(c) } }
    @androidx.annotation.RequiresApi(27)
    private fun readWallpaper(c: android.app.WallpaperColors?) { if (c != null) Ui.wallLight = c.primaryColor.luminance() > .5f }
    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 27) WallpaperManager.getInstance(this).removeOnColorsChangedListener(wallListener)
        if (Ui.activity === this) { Ui.activity = null; Ui.view = null }; super.onDestroy() }

    @Deprecated("Widget configuration still reports through the old callback")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) { @Suppress("DEPRECATION") super.onActivityResult(req, res, data); Hosted.result(this, req, res) }

    /** Typing on a hardware keyboard anywhere on the home screen starts a search. */
    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        if (!e.isCtrlPressed && Ui.typed(e.unicodeChar)) return true
        if (e.isCtrlPressed && code == KeyEvent.KEYCODE_Z) { Actions.run(Act(if (e.isShiftPressed) "redo" else "undo"), this); return true }
        return super.onKeyDown(code, e)
    }

    private fun confirm(why: String, then: () -> Unit) {
        val km = getSystemService(android.app.KeyguardManager::class.java)
        if (!km.isDeviceSecure) { Ui.toast("Set a screen lock on this phone to protect this"); then(); return }
        if (Build.VERSION.SDK_INT < 29) { onAuth = then; auth.launch(@Suppress("DEPRECATION") km.createConfirmDeviceCredentialIntent(why, null)); return }
        // If the prompt cannot be shown the app stays locked.
        runCatching { BiometricPrompt.Builder(this).setTitle(why).apply {
            if (Build.VERSION.SDK_INT >= 30) setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") setDeviceCredentialAllowed(true)
        }.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = then()
        }) }.onFailure { Ui.toast("Could not ask for your screen lock") }
    }
    private var onAuth: () -> Unit = {}
    private val auth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) onAuth() }
}

@Composable
fun Root() {
    val c = LocalContext.current; val view = LocalView.current; val p = LocalPal.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    SideEffect { Ui.view = view; Ui.scope = scope }
    WindowState()
    BackHandler { if (!Ui.back() && Core.onboarded) Actions.run(Prefs.gBack(), c) }
    LaunchedEffect(Unit) { snapshotFlow { Prefs.cols() to Prefs.rows() }.collect { Core.refit() } }

    if (!Core.onboarded) return Onboarding()

    val sheet = Ui.sheets.lastOrNull()
    // Studio leaves the home screen visible above it, so changes are seen as they are made.
    val live = sheet is Ui.Sheet.Studio && !StudioState.tall
    val shrink by animateFloatAsState(if (live) .5f else if (Ui.editing) .82f else 1f, Motion.move(), label = "shrink")
    val lift by animateFloatAsState(if (live) 0f else if (Ui.editing) .46f else .5f, Motion.move(), label = "lift")
    val modal = Ui.search || Ui.overview || Ui.folder != null || Ui.menu != null || Ui.pause != null || (sheet != null && !live)
    val haze by animateFloatAsState(if (modal) 1f else 0f, Motion.fade(), label = "haze")
    val covered by remember { derivedStateOf { Ui.drawer.value > .99f || Ui.search || Ui.folder != null || Ui.menu != null || Ui.overview || Ui.pause != null || Ui.pad != null || Ui.pie != null || Ui.letter != null || (Ui.sheets.isNotEmpty() && Ui.sheets.last() !is Ui.Sheet.Studio) } }
    Backdrop12 { maxOf(haze, if (Ui.drawer.value > 0) Ui.drawer.value else 0f) }

    Box(Modifier.fillMaxSize().onSizeChanged { Ui.root = Rect(Offset.Zero, Size(it.width.toFloat(), it.height.toFloat())) }.rootTouch { Actions.run(it, c) }) {
        val shade = if (Ui.wallLight) Color.White else Color.Black
        val scrim = Prefs.scrim.f * .7f; val dim = Prefs.dim.f
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)).background(Brush.verticalGradient(0f to shade.copy(alpha = scrim), .16f to Color.Transparent, .78f to Color.Transparent, 1f to shade.copy(alpha = scrim))))
        Box(
            Modifier.fillMaxSize().homeSwipes { Actions.run(it, c) }.graphicsLayer {
                val d = Ui.drawer.value
                transformOrigin = TransformOrigin(.5f, lift)
                val s = shrink * (1 - .06f * d) * (1 - .04f * haze); scaleX = s; scaleY = s
                alpha = (1 - d * 1.4f).coerceIn(0f, 1f) * (1 - haze * if (Ui.overview) 1f else if (Ui.search || Ui.sheets.isNotEmpty()) .75f else .25f)
                val r = haze * Prefs.blur.f * 18 * density
                renderEffect = if (r > .5f && Build.VERSION.SDK_INT >= 31) BlurEffect(r, r, TileMode.Decal) else null
            }.statusBarsPadding().navigationBarsPadding()
                // Covered content must not be reachable by a screen reader.
                .then(if (covered) Modifier.clearAndSetSemantics { } else Modifier),
        ) { Home() }
        LivePill()
        if (Prefs.strip() != "None" && !modal && !live && !Ui.editing) LetterStrip()
        if (Ui.overview) Overview()
        Box(Modifier.fillMaxSize().graphicsLayer { val d = Ui.drawer.value; translationY = (1 - d) * size.height * .3f; alpha = (d * 1.6f).coerceIn(0f, 1f) }) { Drawer() }
        Ui.folder?.let { FolderView(it) }
        Ui.resize?.let { ResizeLayer(it) }
        EditBar()
        if (Ui.search) SearchView()
        Ui.menu?.let { MenuView(it) }
        SheetHost()
        Ui.pad?.let { app.strata.launcher.ui.Pad(it) }
        Ui.pie?.let { PieMenu(it) }
        DragLayer()
        Ui.pause?.let { PauseView(it) }
        Ui.grant?.let { GrantView(it) }
        Toast()
    }
}

/** Blurs the wallpaper behind the launcher where the system supports it. */
@Composable
private fun Backdrop12(amount: () -> Float) {
    if (Build.VERSION.SDK_INT < 31) return
    val c = LocalContext.current
    LaunchedEffect(Unit) {
        val w = (c as? android.app.Activity)?.window ?: return@LaunchedEffect
        snapshotFlow { (amount() * Prefs.blur.f * 90).toInt() }.collect { runCatching { w.setBackgroundBlurRadius(it) } }
    }
}

@Composable
private fun WindowState() {
    val c = androidx.activity.compose.LocalActivity.current ?: return
    val view = LocalView.current
    val light = !LocalPal.current.dark && (Ui.drawer.value > .6f || Ui.search)
    SideEffect {
        val i = WindowCompat.getInsetsController(c.window, view)
        i.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (Prefs.hideStatus()) i.hide(WindowInsetsCompat.Type.statusBars()) else i.show(WindowInsetsCompat.Type.statusBars())
        if (Prefs.hideNav()) i.hide(WindowInsetsCompat.Type.navigationBars()) else i.show(WindowInsetsCompat.Type.navigationBars())
        i.isAppearanceLightStatusBars = light; i.isAppearanceLightNavigationBars = light
        c.requestedOrientation = when (Prefs.orientation()) { "Landscape" -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE; "Auto" -> ActivityInfo.SCREEN_ORIENTATION_USER; else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }
}

/** Accepts shortcuts and widgets that other apps offer to pin. */
class PinActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val r = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        if (r == null || !r.isValid) return finish()
        val s = r.shortcutInfo
        val name = if (r.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) s?.shortLabel?.toString() else r.getAppWidgetProviderInfo(this)?.loadLabel(packageManager)
        android.app.AlertDialog.Builder(this).setTitle("Add “${name ?: "item"}” to your home screen?")
            .setNegativeButton("Cancel") { _, _ -> finish() }.setOnCancelListener { finish() }
            .setPositiveButton("Add") { _, _ ->
                if (s != null) { if (r.accept()) Core.add(Item(Core.newId(), Kind.SHORTCUT, app = "${s.`package`}#${Apps.users.getSerialNumberForUser(s.userHandle)}", shortcutId = s.id, title = name.orEmpty())) }
                else r.getAppWidgetProviderInfo(this)?.let { info ->
                    Hosted.init(this); val id = Hosted.allocate()
                    if (r.accept(Bundle().apply { putInt(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id) })) { val (w, h) = Hosted.span(info); Core.add(Item(Core.newId(), Kind.WIDGET, w = w, h = h, widgetId = id)) }
                }
                finish()
            }.show()
    }
}
