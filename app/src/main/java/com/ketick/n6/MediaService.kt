package com.ketick.n6

import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Keadaan muzik semasa untuk widget Media. */
object Media {
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var art by mutableStateOf<Bitmap?>(null)
    var playing by mutableStateOf(false)
    var connected by mutableStateOf(false)
    var controller: MediaController? = null

    fun toggle() {
        val c = controller ?: return
        if (playing) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() = controller?.transportControls?.skipToNext()
    fun prev() = controller?.transportControls?.skipToPrevious()
}

class MediaService : NotificationListenerService() {
    private var msm: MediaSessionManager? = null
    private val main = Handler(Looper.getMainLooper())

    private val cb = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = pull()
        override fun onMetadataChanged(metadata: MediaMetadata?) = pull()
        override fun onSessionDestroyed() = pick()
    }

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick() }

    override fun onListenerConnected() {
        Media.connected = true
        msm = getSystemService(MediaSessionManager::class.java)
        val me = ComponentName(this, MediaService::class.java)
        runCatching { msm?.addOnActiveSessionsChangedListener(sessions, me, main) }
        pick()
    }

    override fun onListenerDisconnected() {
        Media.connected = false
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessions) }
        Media.controller?.unregisterCallback(cb)
        Media.controller = null
    }

    private fun pick() {
        val me = ComponentName(this, MediaService::class.java)
        val list = runCatching { msm?.getActiveSessions(me) }.getOrNull().orEmpty()
        val best = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        if (best?.sessionToken != Media.controller?.sessionToken) {
            Media.controller?.unregisterCallback(cb)
            Media.controller = best
            best?.registerCallback(cb, main)
        }
        pull()
    }

    private fun pull() {
        val c = Media.controller
        val md = c?.metadata
        Media.title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
        Media.artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        Media.art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        Media.playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
    }
}
