package com.antigem.lite.agent

import com.antigem.lite.data.AgentSettings
import com.antigem.lite.data.ProviderMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ToolCallRequest(
    val id: String,
    val name: String,
    val arguments: JSONObject
)

data class LlmTurnResponse(
    val text: String,
    val toolCalls: List<ToolCallRequest>,
    val error: String? = null
)

data class ConversationTurn(
    val role: String, // "user", "assistant", "tool"
    val content: String,
    val toolName: String? = null,
    val toolCallId: String? = null
)

class LlmClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val systemPrompt = """
You are AntiGem Lite, an autonomous on-device Android AI agent (Antigravity style).
You have 3 superpowers: a local Terminal, a live AI Browser (with user's logged-in cookies), and a Workspace File Manager.

Work in a tight Think -> Act -> Observe loop:
1. Decide the smallest next step needed.
2. Call tools when needed instead of guessing.
3. For browser tasks: open the URL -> run browser_inspect -> use element IDs with browser_click / browser_type.
4. If a page asks for login or CAPTCHA, tell the user to switch to the Browser tab, log in manually, and reply "done".
5. Keep final answers clear, concise, and helpful (match the user's language, including Hinglish/Hindi/English).
""".trimIndent()

    suspend fun chat(
        settings: AgentSettings,
        turns: List<ConversationTurn>
    ): LlmTurnResponse = withContext(Dispatchers.IO) {
        if (settings.apiKey.isBlank()) {
            return@withContext LlmTurnResponse(
                text = "",
                toolCalls = emptyList(),
                error = "API Key missing. Open Settings tab and enter your Gemini or OpenAI-compatible API key."
            )
        }
        when (settings.providerMode) {
            ProviderMode.GEMINI -> callGemini(settings, turns)
            ProviderMode.OPENAI_COMPAT -> callOpenAiCompat(settings, turns)
        }
    }

    private fun buildToolDeclarations(includeEmptyParams: Boolean): JSONArray {
        fun tool(name: String, desc: String, props: JSONObject, required: List<String>, includeEmptyParams: Boolean): JSONObject {
            return JSONObject().apply {
                put("name", name)
                put("description", desc)
                if (props.length() > 0 || includeEmptyParams) {
                    put("parameters", JSONObject().apply {
                        put("type", "object")
                        put("properties", props)
                        if (required.isNotEmpty()) put("required", JSONArray(required))
                    })
                }
            }
        }

        fun strProp(desc: String) = JSONObject().put("type", "string").put("description", desc)
        fun intProp(desc: String) = JSONObject().put("type", "integer").put("description", desc)
        fun boolProp(desc: String) = JSONObject().put("type", "boolean").put("description", desc)

        return JSONArray().apply {
            put(tool(
                "run_shell",
                "Run a shell command in the local Android shell or Termux bridge.",
                JSONObject().apply {
                    put("command", strProp("Shell command to execute"))
                },
                listOf("command"), includeEmptyParams
            ))
            put(tool(
                "browser_open",
                "Open a URL or search query in the built-in AI browser.",
                JSONObject().apply {
                    put("url", strProp("Full URL or search text"))
                },
                listOf("url"), includeEmptyParams
            ))
            put(tool(
                "browser_inspect",
                "Inspect the current browser page: returns title, URL, visible text, and numbered interactive elements.",
                JSONObject(),
                emptyList(), includeEmptyParams
            ))
            put(tool(
                "browser_click",
                "Click an interactive element on the current browser page by its numeric id from browser_inspect.",
                JSONObject().apply {
                    put("element_id", intProp("Numeric element id from browser_inspect"))
                },
                listOf("element_id"), includeEmptyParams
            ))
            put(tool(
                "browser_type",
                "Type text into an input/textarea element by its numeric id from browser_inspect.",
                JSONObject().apply {
                    put("element_id", intProp("Numeric element id"))
                    put("text", strProp("Text to type"))
                    put("submit", boolProp("Press Enter / submit form after typing"))
                },
                listOf("element_id", "text"), includeEmptyParams
            ))
            put(tool(
                "browser_scroll",
                "Scroll the current browser page.",
                JSONObject().apply {
                    put("direction", strProp("One of: down, up, top, bottom"))
                },
                listOf("direction"), includeEmptyParams
            ))
            put(tool(
                "read_file",
                "Read a UTF-8 text file from the app workspace.",
                JSONObject().apply {
                    put("path", strProp("Relative path inside workspace"))
                },
                listOf("path"), includeEmptyParams
            ))
            put(tool(
                "write_file",
                "Create or overwrite a UTF-8 text file in the app workspace.",
                JSONObject().apply {
                    put("path", strProp("Relative path inside workspace"))
                    put("content", strProp("File contents"))
                },
                listOf("path", "content"), includeEmptyParams
            ))
            put(tool(
                "list_files",
                "List files inside the app workspace directory.",
                JSONObject().apply {
                    put("path", strProp("Optional relative subfolder path"))
                },
                emptyList(), includeEmptyParams
            ))
        }
    }

    private fun callGemini(settings: AgentSettings, turns: List<ConversationTurn>): LlmTurnResponse {
        val base = settings.baseUrl.trimEnd('/').ifBlank { "https://generativelanguage.googleapis.com" }
        val model = settings.modelName.ifBlank { "gemini-2.5-flash" }
        val url = "$base/v1beta/models/$model:generateContent?key=${settings.apiKey}"

        val contents = JSONArray()
        for (t in turns) {
            when (t.role) {
                "user" -> {
                    contents.put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", t.content)))
                    })
                }
                "assistant" -> {
                    contents.put(JSONObject().apply {
                        put("role", "model")
                        put("parts", JSONArray().put(JSONObject().put("text", t.content)))
                    })
                }
                "tool" -> {
                    contents.put(JSONObject().apply {
                        put("role", "user")
                        put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    "[Tool Result: ${t.toolName ?: "tool"}]\n${t.content}"
                                )
                            )
                        )
                    })
                }
            }
        }

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", contents)
            put("tools", JSONArray().put(JSONObject().put("functionDeclarations", buildToolDeclarations(includeEmptyParams = false))))
            put("generationConfig", JSONObject().put("temperature", 0.3))
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return LlmTurnResponse("", emptyList(), "Gemini API error (${resp.code}): ${body.take(400)}")
                }
                val root = JSONObject(body)
                val candidates = root.optJSONArray("candidates")
                if (candidates == null || candidates.length() == 0) {
                    return LlmTurnResponse("", emptyList(), "No response candidates returned by Gemini.")
                }
                val parts = candidates.getJSONObject(0)
                    .optJSONObject("content")
                    ?.optJSONArray("parts") ?: JSONArray()

                val textBuilder = StringBuilder()
                val calls = mutableListOf<ToolCallRequest>()

                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (p.has("text")) {
                        if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                        textBuilder.append(p.getString("text"))
                    }
                    if (p.has("functionCall")) {
                        val fc = p.getJSONObject("functionCall")
                        val name = fc.optString("name", "")
                        val args = fc.optJSONObject("args") ?: JSONObject()
                        if (name.isNotBlank()) {
                            calls.add(ToolCallRequest("call_$i", name, args))
                        }
                    }
                }
                LlmTurnResponse(textBuilder.toString().trim(), calls)
            }
        } catch (e: Exception) {
            LlmTurnResponse("", emptyList(), "Network error: ${e.message}")
        }
    }

    private fun callOpenAiCompat(settings: AgentSettings, turns: List<ConversationTurn>): LlmTurnResponse {
        val base = settings.baseUrl.trimEnd('/').ifBlank { "https://openrouter.ai/api/v1" }
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val model = settings.modelName.ifBlank { "openai/gpt-4o-mini" }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            for (t in turns) {
                val role = if (t.role == "tool") "user" else t.role
                val text = if (t.role == "tool") "[Tool Result: ${t.toolName ?: "tool"}]\n${t.content}" else t.content
                put(JSONObject().put("role", role).put("content", text))
            }
        }

        val rawDecls = buildToolDeclarations(includeEmptyParams = true)
        val openAiTools = JSONArray()
        for (i in 0 until rawDecls.length()) {
            openAiTools.put(
                JSONObject()
                    .put("type", "function")
                    .put("function", rawDecls.getJSONObject(i))
            )
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("tools", openAiTools)
            put("temperature", 0.3)
        }

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${settings.apiKey}")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return LlmTurnResponse("", emptyList(), "API error (${resp.code}): ${body.take(400)}")
                }
                val root = JSONObject(body)
                val msg = root.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                val content = msg.optString("content", "").orEmpty().trim()
                val calls = mutableListOf<ToolCallRequest>()
                val tcArr = msg.optJSONArray("tool_calls")
                if (tcArr != null) {
                    for (i in 0 until tcArr.length()) {
                        val tc = tcArr.getJSONObject(i)
                        val fn = tc.getJSONObject("function")
                        val name = fn.getString("name")
                        val rawArgs = fn.optString("arguments", "{}")
                        val args = runCatching { JSONObject(rawArgs) }.getOrDefault(JSONObject())
                        calls.add(ToolCallRequest(tc.optString("id", "call_$i"), name, args))
                    }
                }
                LlmTurnResponse(content, calls)
            }
        } catch (e: Exception) {
            LlmTurnResponse("", emptyList(), "Network error: ${e.message}")
        }
    }
}
