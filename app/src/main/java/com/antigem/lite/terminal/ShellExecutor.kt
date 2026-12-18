package com.antigem.lite.terminal

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class ShellResult(
    val exitCode: Int,
    val output: String,
    val cwd: String
)

class ShellExecutor(private val context: Context) {
    val workspaceDir: File = File(context.filesDir, "workspace").apply { mkdirs() }
    var currentDir: File = workspaceDir
        private set

    fun resetDir() {
        currentDir = workspaceDir
    }

    suspend fun run(command: String, useTermux: Boolean = false, timeoutSec: Long = 30): ShellResult =
        withContext(Dispatchers.IO) {
            val trimmed = command.trim()
            if (trimmed.isEmpty()) {
                return@withContext ShellResult(0, "", currentDir.absolutePath)
            }

            if (useTermux) {
                return@withContext dispatchToTermux(trimmed)
            }

            // Handle 'cd' natively so working directory persists between commands
            if (trimmed == "cd" || trimmed.startsWith("cd ")) {
                val targetArg = trimmed.removePrefix("cd").trim()
                val target = when {
                    targetArg.isEmpty() || targetArg == "~" -> workspaceDir
                    targetArg.startsWith("/") -> File(targetArg)
                    else -> File(currentDir, targetArg)
                }.canonicalFile
                return@withContext if (target.exists() && target.isDirectory) {
                    currentDir = target
                    ShellResult(0, "Changed directory to ${currentDir.absolutePath}", currentDir.absolutePath)
                } else {
                    ShellResult(1, "cd: no such directory: $targetArg", currentDir.absolutePath)
                }
            }

            try {
                val pb = ProcessBuilder("/system/bin/sh", "-c", trimmed)
                    .directory(currentDir)
                    .redirectErrorStream(true)
                pb.environment()["HOME"] = workspaceDir.absolutePath
                pb.environment()["PWD"] = currentDir.absolutePath
                val proc = pb.start()
                val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
                val out = proc.inputStream.bufferedReader().readText()
                if (!finished) {
                    proc.destroyForcibly()
                    return@withContext ShellResult(
                        124,
                        "$out\n[Timed out after ${timeoutSec}s]",
                        currentDir.absolutePath
                    )
                }
                val clipped = if (out.length > 12000) out.take(12000) + "\n...[truncated]" else out
                ShellResult(proc.exitValue(), clipped.ifEmpty { "(no output)" }, currentDir.absolutePath)
            } catch (e: Exception) {
                ShellResult(1, "Shell error: ${e.message}", currentDir.absolutePath)
            }
        }

    private fun dispatchToTermux(command: String): ShellResult {
        return try {
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", command))
                putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
            }
            context.startService(intent)
            ShellResult(
                0,
                "Dispatched to Termux: $command\n(Make sure 'allow-external-apps=true' is set in ~/.termux/termux.properties)",
                currentDir.absolutePath
            )
        } catch (e: Exception) {
            ShellResult(
                1,
                "Termux bridge failed: ${e.message}\nEnsure Termux (F-Droid/GitHub) is installed and RUN_COMMAND permission is granted.",
                currentDir.absolutePath
            )
        }
    }
}
