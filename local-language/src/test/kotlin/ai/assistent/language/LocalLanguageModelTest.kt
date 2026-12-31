package ai.assistent.language

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLanguageModelTest {
    @Test
    fun unavailableRuntimeDoesNotPretendToGenerate() = runBlocking {
        val runtime = UnavailableLocalLanguageModel()
        val result = runtime.generate(GenerationRequest("Hello"))
        assertTrue(result is GenerationResult.Unavailable)
        assertEquals(ModelRuntimeState.NOT_CONFIGURED, runtime.state)
    }

    @Test
    fun descriptorReportsMissingModelFile() {
        val descriptor = LocalModelDescriptor(
            id = "test-model",
            displayName = "Test model",
            modelFile = File("missing-test-model.gguf"),
            format = ModelFormat.GGUF,
            contextWindowTokens = 2048
        )
        assertTrue(!descriptor.isInstalled())
    }

    @Test
    fun generationOptionsRejectInvalidValues() {
        val rejected = runCatching { GenerationOptions(maxOutputTokens = 0) }.isFailure
        assertTrue(rejected)
    }
}
