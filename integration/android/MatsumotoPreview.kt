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

@Composable
internal fun MatsumotoPreview(zh: Boolean, options: List<String>, preference:String, onChoose: (Int) -> Unit) {
    fun t(en: String, cn: String) = if (zh) cn else en
    val context = LocalContext.current
    val view = LocalView.current
    val ink = Color(0xFF12463E)
    val muted = Color(0xFF446159)
    val names = if (zh) listOf("简明", "周全", "省时") else listOf("Simple", "Detailed", "Quick")
    val copy = List(3) { options.getOrNull(it).orEmpty() }
    var open by remember { mutableStateOf(false) }
    var index by remember(copy,preference) { mutableIntStateOf(listOf("A","B","C").indexOf(preference).coerceAtLeast(0)) }
    val reader = remember(copy, zh) { PreviewReader() }
    DisposableEffect(view, reader) {
        val observer = view.viewTreeObserver
        val focus = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (!hasFocus) reader.release()
        }
        observer.addOnWindowFocusChangeListener(focus)
        onDispose {
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(focus)
            reader.release()
        }
    }

    val frame = RoundedCornerShape(19.dp)
    Column(Modifier.fillMaxWidth().background(Color(0xFFEEF3EF), frame)) {
        Row(
            Modifier.fillMaxWidth().semantics {
                stateDescription = if (open) t("Expanded", "已展开") else t("Collapsed", "已收起")
            }.clickable(role = Role.Button) {
                reader.release()
                open = !open
            }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Three offset sheets, drawn with the same palette as the three reading modes.
            Box(Modifier.size(28.dp)) {
                Box(Modifier.offset(0.dp, 0.dp).size(20.dp, 22.dp).background(ink, RoundedCornerShape(4.dp)))
                Box(Modifier.offset(4.dp, 3.dp).size(20.dp, 22.dp).background(Color(0xFFF5AA6C), RoundedCornerShape(4.dp)))
                Column(Modifier.offset(8.dp, 6.dp).size(20.dp, 22.dp).background(Color.White, RoundedCornerShape(4.dp))
                    .padding(4.dp), verticalArrangement = Arrangement.Center) {
                    Box(Modifier.fillMaxWidth().height(2.dp).background(ink))
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.width(8.dp).height(2.dp).background(ink))
                }
            }
            Text(t("Wording preview", "表达预览"), Modifier.weight(1f),
                color = ink, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
            Text(if (open) t("Close −", "收起 −") else t("Open +", "展开 ＋"),
                color = muted, fontSize = 13.sp)
        }
        if (open) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Compare the wording only. This is not a live project view.",
                    "只比较三种表达，不代表工程实际运行效果。"),
                    Modifier.padding(horizontal = 4.dp), color = muted, fontSize = 13.sp, lineHeight = 20.sp)
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    names.forEachIndexed { i, name ->
                        val current = i == index
                        Column(Modifier.weight(1f)
                            .background(if (current) ink else Color.White, RoundedCornerShape(11.dp))
                            .selectable(selected = current, role = Role.Tab, onClick = {
                                reader.release()
                                index = i
                            }).heightIn(min = 56.dp).padding(vertical = 6.dp, horizontal = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Text("ABC"[i].toString(), color = if (current) Color(0xFFFFD5A3) else muted,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(name, color = if (current) Color.White else ink,
                                fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                val body = copy[index]
                val available = body.isNotBlank()
                val sheet = listOf(Color.White, Color(0xFFFFF3DC), ink)[index]
                val foreground = if (index == 2) Color.White else ink
                Column(Modifier.fillMaxWidth().background(sheet, RoundedCornerShape(13.dp))
                    .padding(if (index == 2) 14.dp else 17.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.width(if (index == 1) 46.dp else 24.dp).height(3.dp)
                        .background(if (index == 2) Color(0xFFFFCE8A) else Color(0xFFCD673F)))
                    Text(if (available) body else t("No text for this option yet.", "这个方案还没有内容。"),
                        color = foreground,
                        fontSize = if (index == 0) 19.sp else 16.sp,
                        lineHeight = if (index == 2) 23.sp else 29.sp,
                        fontWeight = if (index == 1) FontWeight.Normal else FontWeight.Medium,
                        fontFamily = if (index == 0) FontFamily.Serif else FontFamily.SansSerif)
                }
                if (available) {
                    val listening = reader.state == PreviewAudio.Loading || reader.state == PreviewAudio.Reading
                    val listenLabel = when (reader.state) {
                        PreviewAudio.Loading -> t("Cancel", "取消加载")
                        PreviewAudio.Reading -> t("Stop", "停止试听")
                        PreviewAudio.Unavailable -> t("Retry", "重试试听")
                        PreviewAudio.Idle -> t("Listen offline", "离线试听")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).background(Color.White, RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) {
                                if (listening) reader.release()
                                else reader.read(context, body, if (zh) Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH)
                            }.heightIn(min = 48.dp).padding(8.dp), contentAlignment = Alignment.Center) {
                            Text(listenLabel, color = ink, fontSize = 14.sp, lineHeight = 21.sp)
                        }
                        Box(Modifier.weight(1f).background(ink, RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) {
                                reader.release()
                                onChoose(index)
                            }.heightIn(min = 48.dp).padding(8.dp), contentAlignment = Alignment.Center) {
                            Text(t("Choose ", "选用 ") + "ABC"[index], color = Color.White,
                                fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 21.sp)
                        }
                    }
                    if (reader.state == PreviewAudio.Unavailable) {
                        Text(t("Offline playback unavailable. Check installed system voices.",
                            "暂时无法离线试听，请检查系统是否已安装对应语言的离线语音。"),
                            color = muted, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
    }
}
