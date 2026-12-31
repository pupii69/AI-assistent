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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

private data class ChatLine(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private lateinit var engine: LocalAssistantEngine
    private var speech: TextToSpeech? = null
    private var speechReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = LocalAssistantEngine(applicationContext)
        speech = TextToSpeech(this, this)
        setContent { AssistantHome(engine = engine, onSpeak = { speak(it) }) }
    }

    override fun onInit(status: Int) {
        speechReady = status == TextToSpeech.SUCCESS
        if (speechReady) speech?.language = Locale.getDefault()
    }

    private fun speak(text: String) {
        if (speechReady) speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant-reply")
    }

    override fun onDestroy() {
        speech?.stop()
        speech?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun AssistantHome(engine: LocalAssistantEngine, onSpeak: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready") }
    val messages = remember {
        mutableStateListOf(ChatLine("Hi! I'm your AI-assistent. Ask me something or use the Speak button.", false))
    }

    fun submit(text: String) {
        if (text.isNotBlank()) {
            messages.add(ChatLine(text.trim(), true))
            val answer = engine.reply(text)
            messages.add(ChatLine(answer, false))
            input = ""
            status = "Answered on this phone"
            onSpeak(answer)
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
                Text("AI-assistent", style = MaterialTheme.typography.headlineLarge)
                Text("Your phone-powered personal assistant", style = MaterialTheme.typography.titleMedium)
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
