package com.antigem.lite.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

data class BrowserUiState(
    val url: String = "https://www.google.com",
    val title: String = "New Tab",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val desktopMode: Boolean = false
)

class BrowserBridge(private val context: Context) {
    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state

    private val pageAgentJs: String by lazy {
        context.assets.open("page-agent.js").bufferedReader().use { it.readText() }
    }

    private var defaultUserAgent: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    val webView: WebView = WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            defaultUserAgent = userAgentString
        }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(this, true)

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val target = request?.url?.toString() ?: return false
                return !(target.startsWith("http://") || target.startsWith("https://"))
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                _state.value = _state.value.copy(
                    url = url ?: _state.value.url,
                    isLoading = true,
                    canGoBack = view?.canGoBack() == true,
                    canGoForward = view?.canGoForward() == true
                )
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                CookieManager.getInstance().flush()
                _state.value = _state.value.copy(
                    url = url ?: _state.value.url,
                    title = view?.title ?: "Page",
                    isLoading = false,
                    progress = 100,
                    canGoBack = view?.canGoBack() == true,
                    canGoForward = view?.canGoForward() == true
                )
                view?.evaluateJavascript(pageAgentJs, null)
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                _state.value = _state.value.copy(progress = newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    _state.value = _state.value.copy(title = title)
                }
            }
        }

        loadUrl("https://www.google.com")
    }

    fun setDesktopMode(enabled: Boolean) {
        webView.settings.userAgentString = if (enabled) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        } else {
            defaultUserAgent
        }
        _state.value = _state.value.copy(desktopMode = enabled)
        webView.reload()
    }

    suspend fun openUrl(rawUrl: String): String = withContext(Dispatchers.Main) {
        val target = when {
            rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
            rawUrl.contains(".") && !rawUrl.contains(" ") -> "https://$rawUrl"
            else -> "https://www.google.com/search?q=${java.net.URLEncoder.encode(rawUrl, "UTF-8")}"
        }
        webView.loadUrl(target)
        // Wait briefly for initial load
        repeat(16) {
            delay(300)
            if (!_state.value.isLoading && _state.value.progress >= 90) return@repeat
        }
        JSONObject().apply {
            put("ok", true)
            put("url", webView.url ?: target)
            put("title", webView.title ?: "")
        }.toString()
    }

    fun goBack() {
        if (webView.canGoBack()) webView.goBack()
    }

    fun goForward() {
        if (webView.canGoForward()) webView.goForward()
    }

    fun reload() {
        webView.reload()
    }

    suspend fun inspectPage(): String {
        ensureAgentInjected()
        return evalJs("window.__agAgent ? window.__agAgent.inspect(65) : JSON.stringify({ok:false,error:'agent missing'})")
    }

    suspend fun clickElement(elementId: Int): String {
        ensureAgentInjected()
        val res = evalJs("window.__agAgent.click($elementId)")
        delay(500)
        return res
    }

    suspend fun typeElement(elementId: Int, text: String, submit: Boolean): String {
        ensureAgentInjected()
        val quotedText = JSONObject.quote(text)
        val res = evalJs("window.__agAgent.type($elementId, $quotedText, $submit)")
        delay(400)
        return res
    }

    suspend fun scroll(direction: String): String {
        ensureAgentInjected()
        val safeDir = JSONObject.quote(direction)
        return evalJs("window.__agAgent.scroll($safeDir)")
    }

    suspend fun runCustomJs(code: String): String {
        val wrapped = "(function(){ try { const r = (function(){ $code })(); return JSON.stringify({ok:true, result: r === undefined ? null : r}); } catch(e) { return JSON.stringify({ok:false, error: String(e)}); } })();"
        return evalJs(wrapped)
    }

    private suspend fun ensureAgentInjected() {
        evalJs(pageAgentJs)
    }

    private suspend fun evalJs(script: String): String = withContext(Dispatchers.Main) {
        val raw = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                webView.evaluateJavascript(script) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
        } ?: return@withContext JSONObject().put("ok", false).put("error", "JS evaluation timeout").toString()

        decodeJsResult(raw)
    }

    private fun decodeJsResult(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed == "null" || trimmed.isEmpty()) return "{}"
        return try {
            val parsed = JSONArray("[$trimmed]").get(0)
            parsed?.toString() ?: "{}"
        } catch (_: Exception) {
            trimmed
        }
    }
}
