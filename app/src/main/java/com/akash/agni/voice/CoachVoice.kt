package com.akash.agni.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Says the phrases of [VoiceSchedule] with the phone's own speech engine. Your music becomes quieter for
 * each phrase and loud again after it. It stays silent during a call and while something records.
 */
class CoachVoice(context: Context, private val onUnavailable: () -> Unit = {}) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        // A call or another app takes the sound in the middle of a phrase: stop at once.
        .setOnAudioFocusChangeListener { change -> if (change < 0) stop() }
        .build()
    private val open = AtomicInteger()
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var waiting: List<String> = emptyList()

    /** Starts the engine; safe to call again. */
    fun prepare() {
        if (tts != null || failed) return
        tts = TextToSpeech(app) { status -> onInit(status) }
    }

    private fun onInit(status: Int) {
        val engine = tts
        val usable = status == TextToSpeech.SUCCESS && engine != null &&
            engine.setLanguage(Locale.US) >= TextToSpeech.LANG_AVAILABLE
        if (!usable) {
            failed = true
            shutdown()
            onUnavailable()
            return
        }
        engine?.setAudioAttributes(attributes)
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finished()

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished()
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finished()
        })
        ready = true
        val late = waiting
        waiting = emptyList()
        say(late)
    }

    fun say(phrases: List<String>) {
        if (phrases.isEmpty() || failed) return
        if (!ready) {
            waiting = phrases
            prepare()
            return
        }
        if (busy()) return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        phrases.forEachIndexed { i, text ->
            val id = "coach-${System.nanoTime()}-$i"
            open.incrementAndGet()
            val queued = tts?.speak(text, TextToSpeech.QUEUE_ADD, Bundle.EMPTY, id)
            if (queued != TextToSpeech.SUCCESS) finished()
        }
    }

    /** A call, a voice chat or a voice recording is on. */
    private fun busy() = audio.mode != AudioManager.MODE_NORMAL || audio.activeRecordingConfigurations.isNotEmpty()

    private fun finished() {
        if (open.decrementAndGet() <= 0) {
            open.set(0)
            audio.abandonAudioFocusRequest(focus)
        }
    }

    fun stop() {
        waiting = emptyList()
        tts?.stop()
        open.set(0)
        audio.abandonAudioFocusRequest(focus)
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
