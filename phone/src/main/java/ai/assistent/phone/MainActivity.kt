package ai.assistent.phone

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private lateinit var engine: LocalAssistantEngine
    private var speech: TextToSpeech? = null
    private var speechReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = LocalAssistantEngine(applicationContext)
        speech = TextToSpeech(this, this)
        setContent {
            AssistantHome(
                engine = engine,
                onSpeak = { speak(it) },
                onWatchSend = { sendToWatch(it) }
            )
        }
    }

    override fun onInit(status: Int) {
        speechReady = status == TextToSpeech.SUCCESS
        if (speechReady) speech?.language = Locale.getDefault()
    }

    private fun speak(text: String) {
        if (speechReady) speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant-reply")
    }

    private fun sendToWatch(text: String) {
        com.google.android.gms.wearable.Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nodes ->
                nodes.forEach { node ->
                    com.google.android.gms.wearable.Wearable.getMessageClient(this)
                        .sendMessage(node.id, "/ai-assistent/reply", text.toByteArray(Charsets.UTF_8))
                }
            }
    }

    override fun onDestroy() {
        speech?.stop()
        speech?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun AssistantHome(
    engine: LocalAssistantEngine,
    onSpeak: (String) -> Unit,
    onWatchSend: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("Hi! I'm your AI-assistent. I can answer simple requests offline and remember facts on this phone.") }
    var status by remember { mutableStateOf("Ready") }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) {
            input = spoken
            status = "Heard: $spoken"
        } else {
            status = "Voice input was cancelled or unavailable."
        }
    }

    fun submit(text: String) {
        if (text.isNotBlank()) {
            reply = engine.reply(text)
            input = ""
            status = "Answered offline on this phone"
            onSpeak(reply)
            onWatchSend(reply)
        }
    }

    MaterialTheme {
        Scaffold { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("AI-assistent", style = MaterialTheme.typography.headlineLarge)
                Text("Your phone-powered personal assistant", style = MaterialTheme.typography.titleMedium)
                Card(Modifier.fillMaxWidth()) { Text(reply, Modifier.padding(16.dp)) }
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
                        try {
                            voiceLauncher.launch(intent)
                        } catch (_: Exception) {
                            status = "No speech recognition service is installed."
                        }
                    }) { Text("Speak") }
                }
                OutlinedButton(onClick = { onSpeak(reply) }) { Text("Read response aloud") }
                Text(status, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Voice input uses Android speech recognition. Replies are spoken by Android Text-to-Speech. Internet or a speech service may be required by the recognizer.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
