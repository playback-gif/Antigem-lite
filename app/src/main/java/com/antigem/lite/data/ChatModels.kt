package com.antigem.lite.data

import java.util.UUID

enum class ChatRole { USER, ASSISTANT, TOOL, SYSTEM }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: ChatRole,
    val text: String,
    val toolName: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class PendingApproval(
    val toolName: String,
    val argumentsSummary: String,
    val onDecision: (Boolean) -> Unit
)
