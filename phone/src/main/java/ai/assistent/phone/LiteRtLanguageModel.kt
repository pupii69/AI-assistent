package ai.assistent.phone

import ai.assistent.language.GenerationRequest
import ai.assistent.language.GenerationResult
import ai.assistent.language.LocalLanguageModel
import ai.assistent.language.LocalModelDescriptor
import ai.assistent.language.ModelFormat
import ai.assistent.language.ModelRuntimeState
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Real local text generation through Google's LiteRT-LM Android runtime.
 * Model bytes and prompts remain inside app storage/on-device runtime.
 */
class LiteRtLanguageModel : LocalLanguageModel {
    private val mutex = Mutex()
    @Volatile
    override var state: ModelRuntimeState = ModelRuntimeState.NOT_CONFIGURED
        private set
    @Volatile
    override var descriptor: LocalModelDescriptor? = null
        private set
    private var engine: Engine? = null

    override suspend fun load(model: LocalModelDescriptor): ModelRuntimeState =
        mutex.withLock {
            if (state == ModelRuntimeState.READY && descriptor?.modelFile == model.modelFile) {
                return@withLock ModelRuntimeState.READY
            }
            if (model.format != ModelFormat.LITERT_LM) {
                state = ModelRuntimeState.FAILED
                return@withLock state
            }
            if (!model.isInstalled()) {
                state = ModelRuntimeState.MODEL_MISSING
                return@withLock state
            }
            state = ModelRuntimeState.LOADING
            try {
                withContext(Dispatchers.IO) {
                    engine?.close()
                    val candidate = Engine(
                        EngineConfig(
                            modelPath = model.modelFile.absolutePath,
                            backend = Backend.CPU()
                        )
                    )
                    candidate.initialize()
                    engine = candidate
                    descriptor = model
                }
                state = ModelRuntimeState.READY
            } catch (_: Exception) {
                engine = null
                descriptor = null
                state = ModelRuntimeState.FAILED
            }
            state
        }

    override suspend fun generate(request: GenerationRequest): GenerationResult =
        mutex.withLock {
            val activeEngine = engine
                ?: return@withLock GenerationResult.Unavailable(
                    "No local language model is loaded. Choose a .litertlm model first."
                )
            state = ModelRuntimeState.RUNNING
            try {
                val answer = withContext(Dispatchers.IO) {
                    val output = StringBuilder()
                    val config = ConversationConfig(
                        systemInstruction = Contents.of(
                            "You are Pupii Solís, a helpful, friendly personal assistant running privately on the user's phone. " +
                                "Be accurate, natural and concise. If you are unsure, say so. Never claim to have performed an action you did not perform."
                        ),
                        samplerConfig = SamplerConfig(
                            topP = request.options.topP.toDouble(),
                            temperature = request.options.temperature.toDouble()
                        ),
                        maxOutputToken = request.options.maxOutputTokens
                    )
                    activeEngine.createConversation(config).use { conversation ->
                        conversation.sendMessageAsync(request.prompt).collect { message ->
                            output.append(message.text)
                        }
                    }
                    output.toString().trim()
                }
                state = ModelRuntimeState.READY
                if (answer.isBlank()) GenerationResult.Failure("The local model returned an empty response.")
                else GenerationResult.Success(answer)
            } catch (_: Exception) {
                state = ModelRuntimeState.READY
                GenerationResult.Failure("Local model generation failed. Check that the selected model is compatible.")
            }
        }

    override suspend fun unload() {
        mutex.withLock {
            withContext(Dispatchers.IO) { engine?.close() }
            engine = null
            descriptor = null
            state = ModelRuntimeState.NOT_CONFIGURED
        }
    }
}
