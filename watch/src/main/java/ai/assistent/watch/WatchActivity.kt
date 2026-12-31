package ai.assistent.watch

/** Center-crops the portrait by 5% zoom to hide the thin black bands at its edges. */
private fun zoomPupiiPortrait(source: android.graphics.Bitmap): android.graphics.Bitmap {
    val cropWidth = (source.width / 1.05f).toInt().coerceIn(1, source.width)
    val cropHeight = (source.height / 1.05f).toInt().coerceIn(1, source.height)
    val left = (source.width - cropWidth) / 2
    val top = (source.height - cropHeight) / 2
    return android.graphics.Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
}

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import java.util.Locale

class WatchActivity : ComponentActivity(), MessageClient.OnMessageReceivedListener {
    private var responseCallback: ((String) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var response by remember { mutableStateOf("Ask your phone assistant.") }
            responseCallback = { response = it }
            val voiceLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val request = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (result.resultCode == Activity.RESULT_OK && !request.isNullOrBlank()) {
                    response = "Sending to phone…"
                    Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
                        if (nodes.isEmpty()) {
                            response = "Phone not connected. Open AI-assistent on your phone."
                        } else {
                            nodes.forEach { node ->
                                Wearable.getMessageClient(this)
                                    .sendMessage(node.id, "/ai-assistent/request", request.toByteArray(Charsets.UTF_8))
                                    .addOnFailureListener { response = "Couldn't send request to phone." }
                            }
                        }
                    }
                } else response = "Voice request cancelled."
            }
            MaterialTheme {
                Column(
                    Modifier.fillMaxSize().padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val context = LocalContext.current
                    val pupiiPortrait = remember {
                        context.assets.open("anima/file_00000000d43481fa82e97f8c15562e5f.png").use {
                            zoomPupiiPortrait(BitmapFactory.decodeStream(it)).asImageBitmap()
                        }
                    }
                    Image(bitmap = pupiiPortrait, contentDescription = "Pupii Solís", modifier = Modifier.size(112.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    Spacer(Modifier.height(8.dp))
                    Text("Pupii Solís", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(response, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask your assistant")
                        }
                        try { voiceLauncher.launch(intent) }
                        catch (_: Exception) { response = "No speech recognition service is available." }
                    }) { Text("Talk") }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Wearable.getMessageClient(this).addListener(this)
    }

    override fun onStop() {
        Wearable.getMessageClient(this).removeListener(this)
        super.onStop()
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == "/ai-assistent/reply") {
            runOnUiThread { responseCallback?.invoke(String(event.data, Charsets.UTF_8)) }
        }
    }
}
