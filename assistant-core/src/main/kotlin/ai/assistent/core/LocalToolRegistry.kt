package ai.assistent.core

/** In-process boundary for explicitly allow-listed assistant-to-device actions. */
data class LocalToolDefinition(
    val name: String,
    val description: String,
    val requiresConfirmation: Boolean = false,
    val maxArgumentChars: Int = 1_000
)

fun interface LocalToolHandler {
    fun execute(arguments: Map<String, String>): String
}

enum class ToolExecutionStatus { SUCCESS, NEEDS_CONFIRMATION, REJECTED, FAILED }

data class ToolExecutionResult(val status: ToolExecutionStatus, val message: String)

/**
 * Tools are registered only by trusted app code. Callers can select a registered
 * name and provide bounded arguments, but cannot create tools or run arbitrary
 * shell commands. Android handlers must still check platform permissions.
 */
class LocalToolRegistry {
    private data class RegisteredTool(
        val definition: LocalToolDefinition,
        val handler: LocalToolHandler
    )

    private val tools = linkedMapOf<String, RegisteredTool>()

    @Synchronized
    fun register(definition: LocalToolDefinition, handler: LocalToolHandler) {
        require(definition.name.matches(Regex("[a-z][a-z0-9_]{1,63}"))) {
            "Tool names must be 2-64 lowercase letters, digits or underscores."
        }
        require(definition.description.isNotBlank()) { "Tool description cannot be blank." }
        require(definition.maxArgumentChars in 1..10_000) { "Invalid argument size limit." }
        require(!tools.containsKey(definition.name)) { "Tool is already registered." }
        tools[definition.name] = RegisteredTool(definition, handler)
    }

    @Synchronized
    fun availableTools(): List<LocalToolDefinition> = tools.values.map { it.definition }

    @Synchronized
    fun execute(
        name: String,
        arguments: Map<String, String> = emptyMap(),
        confirmed: Boolean = false
    ): ToolExecutionResult {
        val tool = tools[name]
            ?: return ToolExecutionResult(ToolExecutionStatus.REJECTED, "That tool is not available.")
        if (arguments.size > 16 || arguments.any { (key, value) ->
                !key.matches(Regex("[a-zA-Z][a-zA-Z0-9_]{0,63}")) ||
                    value.length > tool.definition.maxArgumentChars
            }) {
            return ToolExecutionResult(ToolExecutionStatus.REJECTED, "Tool arguments are invalid or too large.")
        }
        if (tool.definition.requiresConfirmation && !confirmed) {
            return ToolExecutionResult(
                ToolExecutionStatus.NEEDS_CONFIRMATION,
                "Confirmation is required before " + tool.definition.name + " can run."
            )
        }
        return try {
            ToolExecutionResult(ToolExecutionStatus.SUCCESS, tool.handler.execute(arguments))
        } catch (_: Exception) {
            ToolExecutionResult(ToolExecutionStatus.FAILED, "The tool could not complete the request.")
        }
    }
}
