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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AssistantHome() }
    }
}

@Composable
private fun AssistantHome() {
    var input by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("Hi! I'm your AI-assistent. The phone will run the assistant; the watch will be your companion.") }
    var listening by remember { mutableStateOf(false) }

    MaterialTheme {
        Scaffold { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("AI-assistent", style = MaterialTheme.typography.headlineLarge)
                Text("Your personal assistant", style = MaterialTheme.typography.titleMedium)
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
                            reply = "I heard: $input\n\nThe conversation engine is the next implementation step."
                            input = ""
                        }
                    }) { Text("Send") }
                    OutlinedButton(onClick = { listening = !listening }) {
                        Text(if (listening) "Stop mic" else "Voice")
                    }
                }
                Text(
                    if (listening) "Microphone UI prototype — speech recognition is not connected yet."
                    else "Voice, local memory and phone controls are being added in stages.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
