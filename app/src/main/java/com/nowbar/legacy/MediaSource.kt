package com.nowbar.legacy

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper

/** Active media sessions. Requires the user to have granted Notification Access (that is what authorises the query). */
object MediaSource {
    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var manager: MediaSessionManager? = null
    private var current: MediaController? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) { publish() }
        override fun onMetadataChanged(metadata: MediaMetadata?) { publish() }
        override fun onSessionDestroyed() { publish() }
    }

    fun start(c: Context) {
        if (started) return
        try {
            val app = c.applicationContext
            val m = app.getSystemService(MediaSessionManager::class.java)
            val cn = ComponentName(app, NowBarListenerService::class.java)
            m.addOnActiveSessionsChangedListener(sessionsListener, cn, handler)
            manager = m
            started = true
            pick(m.getActiveSessions(cn))
        } catch (e: SecurityException) {
            // Notification access not granted yet; retried when the listener connects or the app resumes.
        }
    }

    fun stop() {
        manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        current?.unregisterCallback(callback)
        current = null; manager = null; started = false
        NowBarState.remove("music")
    }

    private fun pick(list: List<MediaController>?) {
        val l = list ?: emptyList()
        val chosen = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: l.firstOrNull { val s = it.playbackState?.state; s == PlaybackState.STATE_PAUSED || s == PlaybackState.STATE_BUFFERING }
        if (chosen?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(callback)
            current = chosen
            chosen?.registerCallback(callback, handler)
        }
        publish()
    }

    private fun publish() {
        val c = current
        val st = c?.playbackState
        if (c == null || st == null || st.state == PlaybackState.STATE_STOPPED || st.state == PlaybackState.STATE_NONE) {
            NowBarState.remove("music"); return
        }
        val md = c.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Unknown track"
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        val playing = st.state == PlaybackState.STATE_PLAYING
        val t = c.transportControls
        val acts = ArrayList<Action>()
        if ((st.actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L) acts.add(Action("\u23EE") { t.skipToPrevious() })
        acts.add(Action(if (playing) "\u23F8" else "\u25B6") { if (playing) t.pause() else t.play() })
        if ((st.actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L) acts.add(Action("\u23ED") { t.skipToNext() })
        NowBarState.put(Item("music", Kind.MUSIC, title, artist, actions = acts))
    }
}
