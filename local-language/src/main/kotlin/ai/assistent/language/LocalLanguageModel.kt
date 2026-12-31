package ai.assistent.language

import java.io.File

/** Metadata for a model stored locally on the phone. */
data class LocalModelDescriptor(
    val id: String,
    val displayName: String,
    val modelFile: File,
    val format: ModelFormat,
    val contextWindowTokens: Int,
    val quantization: String? = null
) {
    init {
        require(id.isNotBlank()) { "Model id must not be blank." }
        require(displayName.isNotBlank()) { "Model display name must not be blank." }
        require(contextWindowTokens > 0) { "Context window must be positive." }
    }

    fun isInstalled(): Boolean = modelFile.isFile && modelFile.canRead() && modelFile.length() > 0
}

enum class ModelFormat {
    GGUF,
    LITERT,
    LITERT_LM,
    UNKNOWN
}

enum class ModelRuntimeState {
    NOT_CONFIGURED,
    MODEL_MISSING,
    READY,
    LOADING,
    RUNNING,
    FAILED
}

data class GenerationOptions(
    val maxOutputTokens: Int = 256,
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f
) {
    init {
        require(maxOutputTokens in 1..4096) { "maxOutputTokens must be between 1 and 4096." }
        require(temperature in 0.0f..2.0f) { "temperature must be between 0 and 2." }
        require(topP in 0.0f..1.0f) { "topP must be between 0 and 1." }
    }
}

data class GenerationRequest(
    val prompt: String,
    val options: GenerationOptions = GenerationOptions()
) {
    init {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
    }
}

sealed class GenerationResult {
    data class Success(val text: String, val generatedTokens: Int? = null) : GenerationResult()
    data class Unavailable(val reason: String) : GenerationResult()
    data class Failure(val reason: String) : GenerationResult()
}

/**
 * Runtime boundary implemented by a real on-device inference engine.
 * Implementations must not silently send prompts or model data to a server.
 */
interface LocalLanguageModel {
    val state: ModelRuntimeState
    val descriptor: LocalModelDescriptor?

    suspend fun load(model: LocalModelDescriptor): ModelRuntimeState
    suspend fun generate(request: GenerationRequest): GenerationResult
    suspend fun unload()
}

/** Honest placeholder used until a supported on-device inference engine is integrated. */
class UnavailableLocalLanguageModel : LocalLanguageModel {
    override val state: ModelRuntimeState = ModelRuntimeState.NOT_CONFIGURED
    override val descriptor: LocalModelDescriptor? = null

    override suspend fun load(model: LocalModelDescriptor): ModelRuntimeState =
        if (model.isInstalled()) ModelRuntimeState.NOT_CONFIGURED else ModelRuntimeState.MODEL_MISSING

    override suspend fun generate(request: GenerationRequest): GenerationResult =
        GenerationResult.Unavailable(
            "No on-device inference engine is configured. Install a compatible runtime and model first."
        )

    override suspend fun unload() = Unit
}
