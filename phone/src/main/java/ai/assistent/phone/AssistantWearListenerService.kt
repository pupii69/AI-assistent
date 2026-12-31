package ai.assistent.phone

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class AssistantWearListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != "/ai-assistent/request") return
        val request = String(messageEvent.data, Charsets.UTF_8).trim()
        if (request.isBlank()) return
        val response = LocalAssistantEngine(applicationContext).reply(request)
        com.google.android.gms.wearable.Wearable.getMessageClient(this)
            .sendMessage(messageEvent.sourceNodeId, "/ai-assistent/reply", response.toByteArray(Charsets.UTF_8))
    }
}
