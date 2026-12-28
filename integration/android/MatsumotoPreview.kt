package app.vivy.android

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.ViewTreeObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal enum class PreviewAudio { Idle, Loading, Reading, Unavailable }

/** Created without binding a service. Only an explicit tap may start synthesis. */
internal class PreviewReader {
    var state by mutableStateOf(PreviewAudio.Idle)
        private set
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0
    private var engine: TextToSpeech? = null
    private val timeout = Runnable { release(PreviewAudio.Unavailable) }

    fun release(next: PreviewAudio = PreviewAudio.Idle) {
        generation++
        main.removeCallbacks(timeout)
        val old = engine
        engine = null
        state = next
        runCatching { old?.stop() }
        runCatching { old?.shutdown() }
    }

    private fun installed(v: Voice) = !v.isNetworkConnectionRequired &&
        v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == false

    fun read(context: Context, text: String, locale: Locale) {
        release()
        if (text.isBlank()) return
        val ticket = generation
        state = PreviewAudio.Loading
        main.postDelayed(timeout, 8000L)
        fun finish(result: PreviewAudio) {
            main.post { if (generation == ticket) release(result) }
        }
        try {
            engine = TextToSpeech(context.applicationContext) { status ->
                // Some engines report initialization failure before the constructor returns.
                main.post {
                    if (ticket != generation) return@post
                    try {
                        check(status == TextToSpeech.SUCCESS)
                        val tts = checkNotNull(engine)
                        val voice = checkNotNull(tts.voices?.filter {
                            it.locale.language == locale.language && installed(it)
                        }?.maxByOrNull { if (it.locale.country == locale.country) 1 else 0 })
                        check(tts.setVoice(voice) == TextToSpeech.SUCCESS)
                        val active = checkNotNull(tts.voice)
                        check(active.name == voice.name && installed(active))
                        val listener = object : UtteranceProgressListener() {
                            override fun onStart(id: String?) {
                                main.post {
                                    if (ticket == generation) {
                                        state = PreviewAudio.Reading
                                        main.removeCallbacks(timeout)
                                        main.postDelayed(timeout, 120000L)
                                    }
                                }
                            }
                            override fun onDone(id: String?) = finish(PreviewAudio.Idle)
                            @Suppress("OVERRIDE_DEPRECATION")
                            override fun onError(id: String?) = finish(PreviewAudio.Unavailable)
                            override fun onStop(id: String?, interrupted: Boolean) = finish(PreviewAudio.Idle)
                        }
                        check(tts.setOnUtteranceProgressListener(listener) == TextToSpeech.SUCCESS)
                        check(tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "preview-$ticket") == TextToSpeech.SUCCESS)
                    } catch (_: Exception) {
                        release(PreviewAudio.Unavailable)
                    }
                }
            }
        } catch (_: Exception) {
            release(PreviewAudio.Unavailable)
        }
    }
}
