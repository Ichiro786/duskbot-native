package bot.dusk.nativeapp.ui.settings

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bot.dusk.nativeapp.AppModel
import bot.dusk.nativeapp.data.Phase3Prefs
import bot.dusk.nativeapp.data.Workspace
import bot.dusk.nativeapp.protocol.Bot
import bot.dusk.nativeapp.protocol.HttpError
import bot.dusk.nativeapp.protocol.LiveCallEvent
import bot.dusk.nativeapp.protocol.LiveCallInfo
import bot.dusk.nativeapp.protocol.LiveCallReducer
import bot.dusk.nativeapp.protocol.LiveCallState
import bot.dusk.nativeapp.protocol.TtsVoice
import bot.dusk.nativeapp.protocol.WorkspaceClient
import bot.dusk.nativeapp.protocol.currentLiveCall
import bot.dusk.nativeapp.protocol.endLiveCall
import bot.dusk.nativeapp.protocol.patchLiveSettings
import bot.dusk.nativeapp.protocol.str
import bot.dusk.nativeapp.protocol.ttsSpeak
import bot.dusk.nativeapp.protocol.ttsVoices
import bot.dusk.nativeapp.protocol.voiceId
import bot.dusk.nativeapp.protocol.voiceNotesEnabled
import bot.dusk.nativeapp.ui.LocalSnackbar
import bot.dusk.nativeapp.ui.avatar.BotAvatar
import bot.dusk.nativeapp.ui.common.Empty
import bot.dusk.nativeapp.ui.common.GlassTopBar
import bot.dusk.nativeapp.ui.common.Haptic
import bot.dusk.nativeapp.ui.common.Loading
import bot.dusk.nativeapp.ui.common.SectionLabel
import bot.dusk.nativeapp.ui.common.rememberHaptic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Wraps raw 16kHz 16-bit mono PCM bytes into a standard WAV container for `POST /api/tts/transcribe`. */
fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int = 16_000, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
    val byteRate = sampleRate * channels * bitsPerSample / 8
    val blockAlign = (channels * bitsPerSample / 8).toShort()
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray())
        putInt(36 + pcm.size)
        put("WAVE".toByteArray())
        put("fmt ".toByteArray())
        putInt(16)
        putShort(1) // PCM
        putShort(channels.toShort())
        putInt(sampleRate)
        putInt(byteRate)
        putShort(blockAlign)
        putShort(bitsPerSample.toShort())
        put("data".toByteArray())
        putInt(pcm.size)
    }.array()
    return ByteArrayOutputStream(44 + pcm.size).apply {
        write(header)
        write(pcm)
    }.toByteArray()
}

/** Inline streaming dictation helper backed by Android's `SpeechRecognizer`. */
class InlineDictation(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(languageTag: String = "") {
        stop()
        if (!isAvailable()) {
            onError("On-device speech recognition is unavailable")
            return
        }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) {
                onError("Dictation stopped (code $error)")
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) onFinal(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) onPartial(text)
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (languageTag.isNotBlank()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        }
        recognizer = sr
        sr.startListening(intent)
    }

    fun stop() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }
}

/** Plays audio returned by `POST /api/tts/speak` at the requested speed. */
suspend fun playServerTts(context: Context, client: WorkspaceClient, text: String, voiceId: String?, speed: Float = 1f) {
    val spoken = client.ttsSpeak(text, voiceId)
    val ext = if (spoken.mime.contains("wav")) "wav" else "mp3"
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, "tts_preview.$ext").apply { writeBytes(spoken.bytes) }
    }
    withContext(Dispatchers.Main) {
        val player = MediaPlayer()
        player.setDataSource(file.absolutePath)
        player.prepare()
        runCatching { player.playbackParams = player.playbackParams.setSpeed(speed.coerceIn(0.5f, 2.0f)) }
        player.setOnCompletionListener { it.release() }
        player.start()
    }
}

private fun voiceErr(e: Exception): String = when (e) {
    is HttpError -> (e.answer as? JsonObject)?.str("error") ?: "Workspace answered ${e.status}"
    else -> e.message ?: "Voice action failed"
}

@Composable
fun BotVoicePage(model: AppModel, ws: Workspace, bot: Bot, onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val prefs by model.settings.phase3.collectAsStateWithLifecycle(Phase3Prefs())

    var query by remember { mutableStateOf("") }
    var voices by remember { mutableStateOf<List<TtsVoice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var selectedVoice by remember(bot.voiceId) { mutableStateOf(bot.voiceId.orEmpty()) }
    var voiceNotes by remember(bot.voiceNotesEnabled) { mutableStateOf(bot.voiceNotesEnabled) }
    var speed by remember(prefs.voiceSpeed) { mutableFloatStateOf(prefs.voiceSpeed) }
    var readTypedInCall by remember { mutableStateOf(false) }

    LaunchedEffect(reload, query, ws.client) {
        val client = ws.client
        if (client == null) {
            loadError = "${ws.saved.shown} isn't connected"
            loading = false
            return@LaunchedEffect
        }
        loading = true
        loadError = null
        try {
            voices = client.ttsVoices(query.takeIf { it.isNotBlank() }, bot.voiceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = voiceErr(e)
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().testTag("agent.voice")) {
        GlassTopBar("Voice", onBack, subtitle = bot.name)
        LazyColumn(Modifier.weight(1f)) {
            item(key = "notes_toggle") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Allow voice notes", style = MaterialTheme.typography.titleMedium)
                        Text("Let ${bot.name} send spoken audio replies", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = voiceNotes,
                        onCheckedChange = { on ->
                            voiceNotes = on
                            haptic(Haptic.TAP)
                            ws.patchBot(bot.id, buildJsonObject { put("voiceNotes", on) })
                        },
                        modifier = Modifier.testTag("voice.notesToggle"),
                    )
                }
            }
            item(key = "speed_slider") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Text("Playback speed · ${"%.2f".format(speed)}x", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = speed,
                        onValueChange = { speed = it },
                        onValueChangeFinished = { scope.launch { model.settings.setVoiceSpeed(speed) } },
                        valueRange = 0.75f..1.75f,
                    )
                }
            }
            item(key = "call_read") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Read typed replies on calls", style = MaterialTheme.typography.bodyLarge)
                        Text("Speak text messages while a live call is active", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = readTypedInCall,
                        onCheckedChange = { on ->
                            readTypedInCall = on
                            scope.launch {
                                try { ws.client?.patchLiveSettings(readTypedReplies = on) }
                                catch (e: CancellationException) { throw e }
                                catch (e: Exception) { snackbar.showSnackbar(voiceErr(e)) }
                            }
                        },
                    )
                }
            }
            item(key = "search_voices") {
                SectionLabel("Bot voice")
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    placeholder = { Text("Search voices") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                )
            }
            when {
                loading -> item(key = "loading") { Loading(Modifier.fillMaxWidth().padding(24.dp)) }
                loadError != null -> item(key = "err") {
                    Empty("Voices unavailable", loadError!!, Modifier.fillMaxWidth()) {
                        TextButton(onClick = { reload++ }) { Text("Try again") }
                    }
                }
                voices.isEmpty() -> item(key = "empty") {
                    Empty("No voices configured", "Add a TTS provider key (ElevenLabs, OpenAI, Cartesia, or Fish Audio) in Settings on the host computer.", Modifier.fillMaxWidth())
                }
                else -> items(voices, key = { it.id }) { voice ->
                    val chosen = selectedVoice == voice.id
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            selectedVoice = voice.id
                            haptic(Haptic.CONFIRM)
                            ws.patchBot(bot.id, buildJsonObject { put("voice", voice.id) })
                            scope.launch { snackbar.showSnackbar("${bot.name} now uses ${voice.name}") }
                        }.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(voice.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = listOfNotNull(voice.provider, voice.description).joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                try {
                                    val client = ws.client ?: throw IllegalStateException("Not connected")
                                    playServerTts(context, client, "Hello, I'm ${bot.name}.", voice.id, speed)
                                } catch (e: CancellationException) { throw e }
                                catch (e: Exception) { snackbar.showSnackbar(voiceErr(e)) }
                            }
                        }) { Icon(Icons.Rounded.PlayArrow, "Preview ${voice.name}") }
                        if (chosen) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun LiveCallScreen(model: AppModel, botId: String, threadId: String?, onBack: () -> Unit) {
    val workspace by model.workspace.collectAsStateWithLifecycle()
    val ws = workspace ?: return Loading(Modifier.fillMaxSize())
    val state by ws.state.collectAsStateWithLifecycle()
    val bot = state.bots.firstOrNull { it.id == botId }
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    var callState by remember { mutableStateOf<LiveCallState>(LiveCallState.Idle) }

    LaunchedEffect(ws.client) {
        while (true) {
            val client = ws.client
            if (client != null) {
                runCatching { client.currentLiveCall() }
                    .onSuccess { call -> callState = LiveCallReducer.reduce(callState, LiveCallEvent.CallObserved(call)) }
                    .onFailure { err ->
                        callState = if (callState is LiveCallState.Active) {
                            LiveCallReducer.reduce(callState, LiveCallEvent.ConnectionLost)
                        } else {
                            LiveCallReducer.reduce(callState, LiveCallEvent.ErrorOccurred(voiceErr(err as? Exception ?: Exception(err.message))))
                        }
                    }
            }
            delay(4_000)
        }
    }

    val active = (callState as? LiveCallState.Active)
    val muted = active?.muted == true
    val speaker = active?.speaker ?: true
    val statusText = when (val s = callState) {
        LiveCallState.Idle -> "No active call"
        LiveCallState.Connecting -> "Connecting…"
        is LiveCallState.Active -> "Active call · ${s.call.botName.ifBlank { bot?.name ?: "bot" }} (${if (s.muted) "Muted" else "Live"})"
        is LiveCallState.Reconnecting -> "Reconnecting call…"
        is LiveCallState.Ended -> "Call ended${s.call?.let { " · ${it.callId}" }.orEmpty()}"
        is LiveCallState.Failed -> s.message
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().testTag("live.call"), horizontalAlignment = Alignment.CenterHorizontally) {
        GlassTopBar("Live call", onBack, subtitle = bot?.name)
        Spacer(Modifier.weight(1f))
        if (bot != null) BotAvatar(bot.name, bot.body, bot.color, 124.dp)
        Spacer(Modifier.height(16.dp))
        Text(bot?.name ?: "Voice Call", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(statusText, style = MaterialTheme.typography.bodyMedium, color = if (callState is LiveCallState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(
            "Monitors and ends active calls via /api/live/call and /api/live/call/end. Originating a new full-duplex WebRTC audio stream from Android requires bundling a native WebRTC peer SDK (org.webrtc), which is not included in this build.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { callState = LiveCallReducer.reduce(callState, LiveCallEvent.ToggleMute) }, modifier = Modifier.size(56.dp)) {
                Icon(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, if (muted) "Unmute" else "Mute")
            }
            FilledTonalIconButton(onClick = { callState = LiveCallReducer.reduce(callState, LiveCallEvent.ToggleSpeaker) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, if (speaker) "Speaker on" else "Speaker off")
            }
            val currentCall = active?.call ?: (callState as? LiveCallState.Reconnecting)?.call
            if (currentCall != null) {
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                val ended = ws.client?.endLiveCall(currentCall.callId)
                                callState = LiveCallReducer.reduce(callState, LiveCallEvent.EndedByUser(ended ?: currentCall))
                                snackbar.showSnackbar("Call ended")
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) {
                                callState = LiveCallReducer.reduce(callState, LiveCallEvent.ErrorOccurred(voiceErr(e)))
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = CircleShape,
                    modifier = Modifier.size(64.dp),
                ) { Icon(Icons.Rounded.CallEnd, "End call") }
            } else {
                Button(
                    onClick = {
                        scope.launch {
                            snackbar.showSnackbar("Adding a native Android WebRTC SDK is required to originate a new voice call from this phone.")
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.size(64.dp),
                ) { Icon(Icons.Rounded.Call, "Start call") }
            }
        }
        Spacer(Modifier.height(36.dp))
    }
}
