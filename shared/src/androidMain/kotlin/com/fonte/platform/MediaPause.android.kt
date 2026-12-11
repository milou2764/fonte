package com.fonte.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Pause des podcasts et de la musique pendant une série, par le focus audio
 * d'Android : Fonte demande le son « pour un moment » (AUDIOFOCUS_GAIN_TRANSIENT),
 * comme le ferait un appel. Les lecteurs (AntennaPod, Spotify, VLC…) se mettent en
 * pause, et reprennent d'eux-mêmes quand Fonte rend la main.
 *
 * Par sécurité, la main est rendue au bout de [AUTO_RELEASE_MS] même sans nouvelle
 * série : une séance oubliée ne doit pas bloquer le podcast.
 *
 * Le signal de fin de récup passe par le son « média » : il sort là où sort le
 * podcast (écouteurs Bluetooth compris), à son volume, juste après la pause.
 */
actual object MediaPause {
    private const val AUTO_RELEASE_MS = 5 * 60 * 1000L

    /** Le temps que le lecteur coupe le son avant le signal, pour qu'on l'entende net. */
    private const val CHIME_DELAY_MS = 350L
    /** Un bip, et l'écart d'un bip au suivant. */
    private const val BEEP_MS = 150
    private const val BEEP_GAP_MS = 260L
    private const val CHIME_VOLUME = 80
    private const val TAG = "FonteSon"

    private val context: Context get() = AppContext.context
    private val audio: AudioManager get() = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val autoRelease = Runnable { release() }

    private var request: AudioFocusRequest? = null

    /** Vrai tant que Fonte tient le son (le podcast est en pause). */
    val holding: Boolean get() = request != null

    /**
     * Un son « média » joue-t-il en ce moment ? La liste des lecteurs ne dit pas
     * lesquels jouent (elle garde aussi ceux à l'arrêt) : seul isMusicActive le sait.
     */
    fun somethingPlaying(): Boolean = audio.isMusicActive

    actual fun hold(chime: Chime?) {
        handler.post {
            if (request != null) return@post
            // Un podcast jouait-il ? Seulement alors le signal a du sens : sans lui, la
            // notification de fin de récup suffit.
            val playing = somethingPlaying()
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
                if (chime != null && playing) handler.postDelayed({ playChime(chime) }, CHIME_DELAY_MS)
            }
            Log.i(TAG, "pause du son : signal demandé=${chime ?: "aucun"}, son en cours=$playing, main prise=${request != null}")
        }
    }

    /**
     * Les bips du signal sur le son média, à intervalle régulier : deux pour la série
     * suivante, trois pour la dernière de l'exercice. Rien de grave s'il ne peut pas sonner.
     */
    private fun playChime(chime: Chime) {
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, CHIME_VOLUME) }
            .onFailure { Log.w(TAG, "signal impossible", it) }.getOrNull() ?: return
        repeat(chime.beeps) { i ->
            handler.postDelayed({ tone.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_MS) }, i * BEEP_GAP_MS)
        }
        Log.i(TAG, "signal de fin de récup : ${chime.beeps} bips ($chime)")
        handler.postDelayed({ tone.release() }, chime.beeps * BEEP_GAP_MS + 300L)
    }

    actual fun release() {
        handler.post {
            handler.removeCallbacks(autoRelease)
            request?.let { audio.abandonAudioFocusRequest(it) }
            request = null
        }
    }
}
