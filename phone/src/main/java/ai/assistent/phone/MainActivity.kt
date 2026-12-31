package ai.assistent.phone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private lateinit var engine: LocalAssistantEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = LocalAssistantEngine(applicationContext)
        setContent { AssistantHome(engine) }
    }
}

@Composable
private fun AssistantHome(engine: LocalAssistantEngine) {
    var input by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("Hi! I'm your AI-assistent. I can answer a few simple requests offline and keep basic memory on this phone.") }
    var listening by remember { mutableStateOf(false) }

    MaterialTheme {
        Scaffold { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("AI-assistent", style = MaterialTheme.typography.headlineLarge)
                Text("Phone-powered personal assistant", style = MaterialTheme.typography.titleMedium)
                Card(Modifier.fillMaxWidth()) {
                    Text(reply, Modifier.padding(16.dp))
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ask me anything") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        if (input.isNotBlank()) {
                            reply = engine.reply(input)
                            input = ""
                        }
                    }) { Text("Send") }
                    OutlinedButton(onClick = { listening = !listening }) {
                        Text(if (listening) "Stop mic" else "Voice")
                    }
                }
                Text(
                    if (listening) "Microphone control is a placeholder; speech recognition is not connected yet."
                    else "Offline starter engine and local memory are active. Voice and watch linking are next.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
