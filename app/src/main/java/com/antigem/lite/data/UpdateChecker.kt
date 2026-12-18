package com.antigem.lite.data

import com.antigem.lite.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val isNewer: Boolean,
    val message: String
)

object UpdateChecker {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(githubRepo: String): ReleaseInfo = withContext(Dispatchers.IO) {
        val cleaned = githubRepo.trim().removePrefix("https://github.com/").trim('/')
        if (!cleaned.contains("/")) {
            return@withContext ReleaseInfo(
                tagName = BuildConfig.VERSION_NAME,
                htmlUrl = "",
                apkDownloadUrl = null,
                isNewer = false,
                message = "Set GitHub Repo as 'username/repo' in Settings first."
            )
        }

        val url = "https://api.github.com/repos/$cleaned/releases/latest"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AntiGemLite-Android")
            .build()

        try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ReleaseInfo(
                        tagName = BuildConfig.VERSION_NAME,
                        htmlUrl = "https://github.com/$cleaned/releases",
                        apkDownloadUrl = null,
                        isNewer = false,
                        message = "No published release found yet (HTTP ${resp.code})."
                    )
                }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "")
                val htmlUrl = json.optString("html_url", "https://github.com/$cleaned/releases")
                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val dl = a.optString("browser_download_url", "")
                        if (dl.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = dl
                            break
                        }
                    }
                }
                val current = "v${BuildConfig.VERSION_NAME}"
                val newer = tag.isNotBlank() && tag != current && tag != BuildConfig.VERSION_NAME
                ReleaseInfo(
                    tagName = tag.ifBlank { current },
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    isNewer = newer,
                    message = if (newer) "New release $tag available!" else "Already on latest ($current)."
                )
            }
        } catch (e: Exception) {
            ReleaseInfo(
                tagName = BuildConfig.VERSION_NAME,
                htmlUrl = "",
                apkDownloadUrl = null,
                isNewer = false,
                message = "Update check failed: ${e.message}"
            )
        }
    }
}
