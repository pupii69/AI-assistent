package ai.assistent.phone

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import android.os.Bundle
import android.os.Build
import android.media.MediaPlayer
import android.util.Log
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.wear.remote.interactions.RemoteActivityHelper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import java.util.Locale

/** Center-crops the portrait by 5% zoom to hide the thin black bands at its edges. */
private fun zoomPupiiPortrait(source: android.graphics.Bitmap): android.graphics.Bitmap {
    val cropWidth = (source.width / 1.05f).toInt().coerceIn(1, source.width)
    val cropHeight = (source.height / 1.05f).toInt().coerceIn(1, source.height)
    val left = (source.width - cropWidth) / 2
    val top = (source.height - cropHeight) / 2
    return android.graphics.Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
}

private data class ChatLine(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private lateinit var engine: LocalAssistantEngine
    private var speech: TextToSpeech? = null
    private var speechReady = false
    private val voiceSettings by lazy { SecureVoiceSettings(applicationContext) }
    private val mcpVoice = ElevenLabsMcpVoice()
    private var mediaPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = LocalAssistantEngine.shared(applicationContext)
        speech = TextToSpeech(this, this)
        setContent { AssistantHome(engine = engine, voiceSettings = voiceSettings, onSpeak = { speak(it) }, onEnableFloating = { enableFloatingAssistant() }, onInstallWatch = { openWatchStoreListing() }) }
    }


    private fun openWatchStoreListing() {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=ai.assistent")
        ).addCategory(Intent.CATEGORY_BROWSABLE)
        val executor = ContextCompat.getMainExecutor(this)
        try {
            val future = RemoteActivityHelper(this, executor).startRemoteActivity(intent, null)
            future.addListener({
                try {
                    future.get()
                    Toast.makeText(this, "Opened the AI-assistent install page on your connected watch. Confirm Install on the watch.", Toast.LENGTH_LONG).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Couldn't open the watch Play Store. Make sure your watch is connected and Google Play is available.", Toast.LENGTH_LONG).show()
                }
            }, executor)
        } catch (_: Exception) {
            Toast.makeText(this, "Couldn't contact your watch. Check that it is paired and connected.", Toast.LENGTH_LONG).show()
        }
    }

    private fun enableFloatingAssistant() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow AI-assistent to display over other apps, then return here.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val intent = Intent(this, FloatingAssistantService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        Toast.makeText(this, "Pupii floating bubble enabled.", Toast.LENGTH_SHORT).show()
    }

    override fun onInit(status: Int) {
        speechReady = status == TextToSpeech.SUCCESS
        if (speechReady) speech?.language = Locale.getDefault()
    }

    private fun speak(text: String) {
        val settings = voiceSettings.load()
        if (settings.endpoint.isBlank() || settings.accessToken.isBlank()) {
            speakWithAndroid(text)
            return
        }
        lifecycleScope.launch {
            try {
                val audio = mcpVoice.synthesize(text, settings)
                val file = withContext(Dispatchers.IO) {
                    File(cacheDir, "pupii-voice.mp3").apply { writeBytes(audio) }
                }
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnPreparedListener { it.start() }
                    setOnCompletionListener { it.release(); if (mediaPlayer === it) mediaPlayer = null }
                    setOnErrorListener { player, _, _ ->
                        player.release()
                        if (mediaPlayer === player) mediaPlayer = null
                        speakWithAndroid(text)
                        true
                    }
                    prepareAsync()
                }
            } catch (error: Exception) {
                Log.w("AI-assistent", "ElevenLabs MCP voice unavailable; using Android TTS.", error)
                speakWithAndroid(text)
            }
        }
    }

    private fun speakWithAndroid(text: String) {
        if (speechReady) speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant-reply")
    }

    override fun onDestroy() {
        mediaPlayer?.release()
        mediaPlayer = null
        speech?.stop()
        speech?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun AssistantHome(
    engine: LocalAssistantEngine,
    voiceSettings: SecureVoiceSettings,
    onSpeak: (String) -> Unit,
    onEnableFloating: () -> Unit,
    onInstallWatch: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready") }
    var modelReady by remember { mutableStateOf(engine.modelState == ai.assistent.language.ModelRuntimeState.READY) }
    var showVoiceSettings by remember { mutableStateOf(false) }
    var endpoint by remember { mutableStateOf(voiceSettings.load().endpoint) }
    var accessToken by remember { mutableStateOf(voiceSettings.load().accessToken) }
    val messages = remember {
        mutableStateListOf(ChatLine("Hi! I'm your AI-assistent. Ask me something or use the Speak button.", false))
    }

    fun submit(text: String) {
        if (text.isNotBlank()) {
            val clean = text.trim()
            messages.add(ChatLine(clean, true))
            input = ""
            status = "Thinking on this phone…"
            scope.launch {
                val answer = engine.replyWithModel(clean)
                messages.add(ChatLine(answer, false))
                modelReady = engine.modelState == ai.assistent.language.ModelRuntimeState.READY
                status = if (modelReady) "Answered with the on-device model" else "Answered with the offline starter"
                onSpeak(answer)
            }
        }
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                status = "Copying local model into app storage…"
                val copied = runCatching {
                    withContext(Dispatchers.IO) {
                        val directory = File(context.filesDir, "models").apply { mkdirs() }
                        val temporary = File(directory, "pupii-model.litertlm.partial")
                        context.contentResolver.openInputStream(uri)?.use { source ->
                            temporary.outputStream().use { destination -> source.copyTo(destination) }
                        } ?: error("Android could not open the selected model file.")
                        val destination = File(directory, "pupii-model.litertlm")
                        if (destination.exists()) destination.delete()
                        check(temporary.renameTo(destination)) { "Could not finish saving the model." }
                        destination
                    }
                }
                copied.onSuccess { file ->
                    status = "Loading model on this phone…"
                    modelReady = engine.loadModel(file) == ai.assistent.language.ModelRuntimeState.READY
                    status = if (modelReady) "Local model loaded and ready" else "Model could not load. Check the .litertlm file and device memory."
                }.onFailure { error ->
                    status = "Model import failed: ${error.message ?: "unknown error"}"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (engine.modelFile.isFile && engine.modelState != ai.assistent.language.ModelRuntimeState.READY) {
            status = "Loading saved local model…"
            modelReady = engine.loadModel() == ai.assistent.language.ModelRuntimeState.READY
            status = if (modelReady) "Saved local model ready" else "Saved model could not load"
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) {
            submit(spoken)
        } else {
            status = "Voice input was cancelled or unavailable."
        }
    }

    MaterialTheme {
        Scaffold { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val pupiiPortrait = remember {
                    context.assets.open("anima/file_00000000d43481fa82e97f8c15562e5f.png").use {
                        zoomPupiiPortrait(BitmapFactory.decodeStream(it)).asImageBitmap()
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Image(bitmap = pupiiPortrait, contentDescription = "Pupii Solís", modifier = Modifier.size(104.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    Column {
                        Text("Pupii Solís", style = MaterialTheme.typography.headlineLarge)
                        Text("Your phone-powered personal assistant", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Button(onClick = onEnableFloating, modifier = Modifier.fillMaxWidth()) { Text("Enable floating Pupii bubble") }
                OutlinedButton(onClick = onInstallWatch, modifier = Modifier.fillMaxWidth()) { Text("Install companion on Galaxy Watch") }
                OutlinedButton(
                    onClick = { modelPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (modelReady) "Replace on-device model" else "Choose local AI model (.litertlm)") }
                Text(
                    if (modelReady) "Local AI is loaded. Prompts run on this phone."
                    else "No local AI model loaded. The offline starter will answer until you add one.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(onClick = { showVoiceSettings = !showVoiceSettings }) {
                    Text(if (showVoiceSettings) "Hide voice settings" else "Voice settings")
                }
                if (showVoiceSettings) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Optional Pupii ElevenLabs MCP", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = endpoint,
                                onValueChange = { endpoint = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("HTTPS MCP endpoint (…/mcp)") },
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = accessToken,
                                onValueChange = { accessToken = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("MCP access token") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true
                            )
                            Button(onClick = {
                                voiceSettings.save(endpoint, accessToken)
                                status = if (endpoint.isBlank() || accessToken.isBlank())
                                    "ElevenLabs MCP disabled; Android voice will be used."
                                else "Voice settings saved securely on this phone."
                            }) { Text("Save voice settings") }
                            Text("The token is encrypted with Android Keystore. Leave both fields blank to use Android's built-in voice.")
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages) { line ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(if (line.fromUser) "You" else "AI-assistent", style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(3.dp))
                                Text(line.text)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ask me anything") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { submit(input) }) { Text("Send") }
                    OutlinedButton(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to your AI-assistent")
                        }
                        try { voiceLauncher.launch(intent) }
                        catch (_: Exception) { status = "No speech recognition service is installed." }
                    }) { Text("Speak") }
                }
                Text(status, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
