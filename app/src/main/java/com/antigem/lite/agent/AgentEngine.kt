package com.antigem.lite.agent

import com.antigem.lite.browser.BrowserBridge
import com.antigem.lite.data.AgentSettings
import com.antigem.lite.data.ChatMessage
import com.antigem.lite.data.ChatRole
import com.antigem.lite.data.ChatStore
import com.antigem.lite.data.PendingApproval
import com.antigem.lite.terminal.ShellExecutor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

class AgentEngine(
    private val scope: CoroutineScope,
    private val llmClient: LlmClient,
    private val shell: ShellExecutor,
    private val browser: BrowserBridge,
    private val chatStore: ChatStore
) {
    private val _messages = MutableStateFlow(chatStore.load())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    private val _statusText = MutableStateFlow("Idle")
    val statusText: StateFlow<String> = _statusText

    private val _pendingApproval = MutableStateFlow<PendingApproval?>(null)
    val pendingApproval: StateFlow<PendingApproval?> = _pendingApproval

    private var activeJob: Job? = null

    private val sensitiveTools = setOf("run_shell", "write_file", "browser_click", "browser_type")

    fun clearChat() {
        stop()
        _messages.value = emptyList()
        chatStore.clear()
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        _pendingApproval.value?.onDecision?.invoke(false)
        _pendingApproval.value = null
        _isRunning.value = false
        _statusText.value = "Stopped"
    }

    fun sendUserMessage(userText: String, settings: AgentSettings) {
        val cleaned = userText.trim()
        if (cleaned.isEmpty() || _isRunning.value) return

        appendMessage(ChatMessage(role = ChatRole.USER, text = cleaned))

        activeJob = scope.launch(Dispatchers.IO) {
            _isRunning.value = true
            _statusText.value = "Thinking..."
            try {
                runAgentLoop(settings)
            } catch (_: CancellationException) {
                appendMessage(ChatMessage(role = ChatRole.SYSTEM, text = "Agent stopped by user."))
            } catch (e: Exception) {
                appendMessage(ChatMessage(role = ChatRole.SYSTEM, text = "Error: ${e.message}"))
            } finally {
                _pendingApproval.value = null
                _isRunning.value = false
                _statusText.value = "Idle"
            }
        }
    }

    private suspend fun runAgentLoop(settings: AgentSettings) {
        val turns = _messages.value
            .filter { it.role != ChatRole.SYSTEM }
            .takeLast(24)
            .map { m ->
                val r = when (m.role) {
                    ChatRole.USER -> "user"
                    ChatRole.ASSISTANT -> "assistant"
                    ChatRole.TOOL -> "tool"
                    ChatRole.SYSTEM -> "user"
                }
                ConversationTurn(role = r, content = m.text, toolName = m.toolName)
            }
            .toMutableList()

        for (step in 1..settings.maxSteps) {
            _statusText.value = "Step $step/${settings.maxSteps}: Thinking..."
            val resp = llmClient.chat(settings, turns)

            if (resp.error != null) {
                appendMessage(ChatMessage(role = ChatRole.SYSTEM, text = resp.error))
                return
            }

            if (resp.text.isNotBlank()) {
                appendMessage(ChatMessage(role = ChatRole.ASSISTANT, text = resp.text))
                turns.add(ConversationTurn(role = "assistant", content = resp.text))
            }

            if (resp.toolCalls.isEmpty()) {
                return
            }

            for (call in resp.toolCalls) {
                if (settings.approvalGuard && call.name in sensitiveTools) {
                    _statusText.value = "Waiting for approval: ${call.name}"
                    val approved = requestApproval(call.name, call.arguments.toString(2))
                    if (!approved) {
                        val deniedMsg = "User denied execution of ${call.name}."
                        appendMessage(ChatMessage(role = ChatRole.TOOL, text = deniedMsg, toolName = call.name))
                        turns.add(ConversationTurn(role = "tool", content = deniedMsg, toolName = call.name))
                        continue
                    }
                }

                _statusText.value = "Step $step: Running ${call.name}..."
                val result = executeTool(call.name, call.arguments, settings)
                val preview = if (result.length > 3500) result.take(3500) + "\n...[truncated]" else result
                appendMessage(ChatMessage(role = ChatRole.TOOL, text = preview, toolName = call.name))
                turns.add(ConversationTurn(role = "tool", content = preview, toolName = call.name))
            }
        }

        appendMessage(
            ChatMessage(
                role = ChatRole.SYSTEM,
                text = "Reached max steps (${settings.maxSteps}). Send 'continue' to keep going."
            )
        )
    }

    private suspend fun requestApproval(toolName: String, summary: String): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        _pendingApproval.value = PendingApproval(
            toolName = toolName,
            argumentsSummary = summary,
            onDecision = { allowed ->
                _pendingApproval.value = null
                if (!deferred.isCompleted) deferred.complete(allowed)
            }
        )
        return deferred.await()
    }

    private suspend fun executeTool(name: String, args: JSONObject, settings: AgentSettings): String {
        return try {
            when (name) {
                "run_shell" -> {
                    val cmd = args.optString("command", "")
                    val res = shell.run(cmd, useTermux = settings.useTermuxBridge)
                    "Exit ${res.exitCode} (cwd: ${res.cwd})\n${res.output}"
                }
                "browser_open" -> browser.openUrl(args.optString("url", ""))
                "browser_inspect" -> browser.inspectPage()
                "browser_click" -> browser.clickElement(args.optInt("element_id", -1))
                "browser_type" -> browser.typeElement(
                    args.optInt("element_id", -1),
                    args.optString("text", ""),
                    args.optBoolean("submit", false)
                )
                "browser_scroll" -> browser.scroll(args.optString("direction", "down"))
                "read_file" -> {
                    val f = resolveWorkspaceFile(args.optString("path", ""))
                    if (!f.exists() || !f.isFile) "File not found: ${f.name}"
                    else f.readText().take(8000)
                }
                "write_file" -> {
                    val f = resolveWorkspaceFile(args.optString("path", ""))
                    f.parentFile?.mkdirs()
                    f.writeText(args.optString("content", ""))
                    "Saved ${f.relativeTo(shell.workspaceDir).path} (${f.length()} bytes)"
                }
                "list_files" -> {
                    val sub = args.optString("path", "").trim()
                    val dir = if (sub.isEmpty()) shell.workspaceDir else resolveWorkspaceFile(sub)
                    if (!dir.exists() || !dir.isDirectory) "Directory not found"
                    else {
                        val items = dir.listFiles()?.sortedBy { it.name } ?: emptyList()
                        if (items.isEmpty()) "(empty folder)"
                        else items.joinToString("\n") {
                            val tag = if (it.isDirectory) "[DIR]" else "${it.length()}B"
                            "$tag ${it.name}"
                        }
                    }
                }
                else -> "Unknown tool: $name"
            }
        } catch (e: Exception) {
            "Tool error ($name): ${e.message}"
        }
    }

    private fun resolveWorkspaceFile(relativePath: String): File {
        val clean = relativePath.trim().removePrefix("/")
        val target = File(shell.workspaceDir, clean).canonicalFile
        val rootPath = shell.workspaceDir.canonicalPath
        require(target.path.startsWith(rootPath)) { "Path escapes workspace directory" }
        return target
    }

    private fun appendMessage(message: ChatMessage) {
        val updated = _messages.value + message
        _messages.value = updated
        chatStore.save(updated)
    }
}
