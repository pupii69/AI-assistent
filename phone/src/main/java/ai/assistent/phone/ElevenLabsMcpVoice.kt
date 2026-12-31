package ai.assistent.phone

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VoiceMcpSettings(val endpoint: String, val accessToken: String)

class SecureVoiceSettings(context: Context) {
    private val prefs = context.getSharedPreferences("voice_mcp_settings", Context.MODE_PRIVATE)

    fun load(): VoiceMcpSettings = VoiceMcpSettings(
        endpoint = prefs.getString("endpoint", "").orEmpty(),
        accessToken = decrypt(prefs.getString("token", null))
    )

    fun save(endpoint: String, accessToken: String) {
        prefs.edit()
            .putString("endpoint", endpoint.trim().removeSuffix("/"))
            .putString("token", encrypt(accessToken.trim()))
            .apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        if (value.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decrypt(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return try {
            val packed = Base64.decode(value, Base64.NO_WRAP)
            val iv = packed.copyOfRange(0, 12)
            val encrypted = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    private companion object { const val KEY_ALIAS = "ai_assistent_voice_mcp_key" }
}

/** Minimal Streamable-HTTP MCP client for the repository's stateless /mcp service. */
class ElevenLabsMcpVoice {
    suspend fun synthesize(text: String, settings: VoiceMcpSettings): ByteArray =
        withContext(Dispatchers.IO) {
            require(settings.endpoint.startsWith("https://")) { "Voice MCP endpoint must use HTTPS." }
            require(settings.accessToken.isNotBlank()) { "Voice MCP access token is not configured." }
            val base = settings.endpoint.trimEnd('/')
            val init = request(base, settings.accessToken, JSONObject()
                .put("jsonrpc", "2.0").put("id", 1).put("method", "initialize")
                .put("params", JSONObject()
                    .put("protocolVersion", "2025-03-26")
                    .put("capabilities", JSONObject())
                    .put("clientInfo", JSONObject().put("name", "AI-assistent-Android").put("version", "0.3.0"))))
            val initResult = parseRpc(init)
            if (initResult.has("error")) throw IllegalStateException("MCP initialization failed.")
            request(base, settings.accessToken, JSONObject()
                .put("jsonrpc", "2.0").put("method", "notifications/initialized"))
            val listed = parseRpc(request(base, settings.accessToken, JSONObject()
                .put("jsonrpc", "2.0").put("id", 2).put("method", "tools/list")
                .put("params", JSONObject())))
            val tools = listed.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            val hasSpeak = (0 until tools.length()).any { tools.optJSONObject(it)?.optString("name") == "speak" }
            check(hasSpeak) { "The connected MCP service does not expose the speak tool." }
            val called = parseRpc(request(base, settings.accessToken, JSONObject()
                .put("jsonrpc", "2.0").put("id", 3).put("method", "tools/call")
                .put("params", JSONObject().put("name", "speak")
                    .put("arguments", JSONObject().put("text", text.take(5000))))))
            val result = called.optJSONObject("result") ?: throw IllegalStateException("MCP speech call returned no result.")
            check(!result.optBoolean("isError", false)) { "The MCP speech tool reported an error." }
            val payload = result.optJSONObject("structuredContent")
                ?: findJsonPayload(result.optJSONArray("content"))
                ?: throw IllegalStateException("MCP speech result did not contain an audio payload.")
            val encoded = payload.optString("audio_base64")
            check(payload.optString("mime_type") == "audio/mpeg" && encoded.isNotBlank()) {
                "MCP speech result was not a valid MP3 payload."
            }
            Base64.decode(encoded, Base64.DEFAULT)
        }

    private fun request(endpoint: String, token: String, body: JSONObject): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 100_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            setRequestProperty("MCP-Protocol-Version", "2025-03-26")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Voice MCP HTTP error $code.")
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRpc(raw: String): JSONObject {
        val jsonText = raw.lineSequence().map { it.trim() }
            .firstOrNull { it.startsWith("data:") }?.removePrefix("data:")?.trim()
            ?: raw.trim()
        return JSONObject(jsonText)
    }

    private fun findJsonPayload(content: JSONArray?): JSONObject? {
        if (content == null) return null
        for (i in 0 until content.length()) {
            val text = content.optJSONObject(i)?.optString("text").orEmpty()
            if (text.startsWith("{")) return try { JSONObject(text) } catch (_: Exception) { null }
        }
        return null
    }
}
