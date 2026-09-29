package com.fonte.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Pause des podcasts et de la musique pendant une série, par le focus audio
 * d'Android : Fonte demande le son « pour un moment » (AUDIOFOCUS_GAIN_TRANSIENT),
 * comme le ferait un appel. Les lecteurs (AntennaPod, Spotify, VLC…) se mettent en
 * pause, et reprennent d'eux-mêmes quand Fonte rend la main.
 *
 * Par sécurité, la main est rendue au bout de [AUTO_RELEASE_MS] même sans nouvelle
 * série : une séance oubliée ne doit pas bloquer le podcast.
 */
actual object MediaPause {
    private const val AUTO_RELEASE_MS = 5 * 60 * 1000L

    private val context: Context get() = AppContext.context
    private val audio: AudioManager get() = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val autoRelease = Runnable { release() }

    private var request: AudioFocusRequest? = null

    actual fun hold() {
        handler.post {
            if (request != null) return@post
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes)
                // L'usager relance lui-même son podcast : on le laisse faire.
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS) {
                        request = null
                        handler.removeCallbacks(autoRelease)
                    }
                }
                .build()
            if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                request = focus
                handler.postDelayed(autoRelease, AUTO_RELEASE_MS)
            }
        }
    }

    actual fun release() {
        handler.post {
            handler.removeCallbacks(autoRelease)
            request?.let { audio.abandonAudioFocusRequest(it) }
            request = null
        }
    }
}
