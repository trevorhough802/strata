package app.strata.launcher

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.strata.launcher.ui.Ui

data class Note(val key: String, val title: String, val text: String, val time: Long, val clearable: Boolean)
data class Media(val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val pkg: String, val duration: Long, val controller: MediaController?)

/** Feeds badges, the notification list in app menus, and now-playing. Nothing read here is stored. */
class Notes : NotificationListenerService() {
    companion object {
        /** Opens a notification, through the app's lock if it has one. */
        fun openGuarded(app: AppInfo, key: String) = Actions.guard(app) { if (open(key)) Ui.launched() else Ui.toast("Could not open that") }
        /** "pkg#userSerial" to its notifications. */
        var active by mutableStateOf<Map<String, List<Note>>>(emptyMap())
        var media by mutableStateOf<Media?>(null)
        private var self: Notes? = null
        fun granted(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty().contains(c.packageName)
        fun dismiss(key: String) { runCatching { self?.cancelNotification(key) } }
        fun open(key: String): Boolean = runCatching {
            val n = self!!.activeNotifications.first { it.key == key }.notification
            val o = if (Build.VERSION.SDK_INT >= 34) android.app.ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
            n.contentIntent!!.send(self, 0, null, null, null, null, o)
        }.isSuccess
        fun countFor(app: AppInfo) = active["${app.pkg}#${app.serial}"]?.size ?: 0
    }

    private var sessions: MediaSessionManager? = null
    private var ctl: MediaController? = null
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }
    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(s: PlaybackState?) = publish()
        override fun onSessionDestroyed() { runCatching { pick(sessions!!.getActiveSessions(me())) } }
    }
    private fun me() = ComponentName(this, Notes::class.java)

    override fun onListenerConnected() {
        self = this; refresh()
        runCatching {
            sessions = getSystemService(MediaSessionManager::class.java)
            sessions!!.addOnActiveSessionsChangedListener(onSessions, me())
            pick(sessions!!.getActiveSessions(me()))
        }
    }
    override fun onListenerDisconnected() {
        self = null; active = emptyMap(); media = null
        ctl?.unregisterCallback(cb); ctl = null
        runCatching { sessions?.removeOnActiveSessionsChangedListener(onSessions) }
    }
    override fun onNotificationPosted(n: StatusBarNotification) = refresh()
    override fun onNotificationRemoved(n: StatusBarNotification) = refresh()

    private fun refresh() {
        val all = runCatching { activeNotifications }.getOrNull() ?: return
        active = all.filter { n -> !n.isOngoing && n.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY == 0 }.groupBy { "${it.packageName}#${Apps.users.getSerialNumberForUser(it.user)}" }.mapValues { (_, v) ->
            v.map { n ->
                val e = n.notification.extras
                Note(n.key, e.getCharSequence("android.title")?.toString().orEmpty(), e.getCharSequence("android.text")?.toString().orEmpty(), n.postTime, n.isClearable)
            }.sortedByDescending { it.time }
        }
    }
    private fun pick(l: List<MediaController>) {
        ctl?.unregisterCallback(cb)
        ctl = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull()
        ctl?.registerCallback(cb); publish()
    }
    private fun publish() {
        val c = ctl; val m = c?.metadata
        media = if (c == null || m == null) null else Media(
            m.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(), (m.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m.getString(MediaMetadata.METADATA_KEY_ALBUM)).orEmpty(),
            m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART), c.playbackState?.state == PlaybackState.STATE_PLAYING, c.packageName, m.getLong(MediaMetadata.METADATA_KEY_DURATION), c,
        )
    }
}

/** Exists only to press system buttons (lock, recents, power menu, screenshot). It subscribes to no events. */
class Keys : AccessibilityService() {
    companion object {
        private var self: Keys? = null
        fun press(action: Int): Boolean = self?.performGlobalAction(action) ?: false
        val on get() = self != null
    }
    override fun onServiceConnected() { self = this }
    override fun onDestroy() { self = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
