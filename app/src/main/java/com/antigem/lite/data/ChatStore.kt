package com.antigem.lite.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ChatStore(private val context: Context) {
    private val file: File
        get() = File(context.filesDir, "chat_history.json")

    fun load(): List<ChatMessage> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val role = runCatching { ChatRole.valueOf(o.getString("role")) }
                        .getOrDefault(ChatRole.ASSISTANT)
                    add(
                        ChatMessage(
                            id = o.optString("id"),
                            role = role,
                            text = o.optString("text"),
                            toolName = o.optString("toolName").takeIf { it.isNotEmpty() },
                            timestamp = o.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(messages: List<ChatMessage>) {
        try {
            val arr = JSONArray()
            messages.takeLast(120).forEach { m ->
                arr.put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role.name)
                        put("text", m.text)
                        if (m.toolName != null) put("toolName", m.toolName)
                        put("timestamp", m.timestamp)
                    }
                )
            }
            file.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }
}
