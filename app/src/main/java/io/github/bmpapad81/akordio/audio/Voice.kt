package io.github.bmpapad81.akordio.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Says short words with the phone's Greek voice. [onMissing] runs when the phone has no Greek voice. */
class Voice(context: Context, private val onMissing: () -> Unit) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    @Volatile private var ready = false

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) { onMissing(); return }
        val r = tts.setLanguage(Locale("el", "GR"))
        ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        if (!ready) onMissing()
    }

    fun say(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tuner")
    }

    fun close() {
        runCatching { tts.stop(); tts.shutdown() }
    }
}
