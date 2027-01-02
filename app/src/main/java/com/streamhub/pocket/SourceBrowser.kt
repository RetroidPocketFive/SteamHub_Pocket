package com.streamhub.pocket

import android.annotation.SuppressLint
import android.net.Uri
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.WebSettings
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import java.util.Locale

private fun isVideoLink(url: String): Boolean {
    val path = Uri.parse(url).path?.lowercase() ?: return false
    return url.startsWith("https://") &&
        listOf(".mp4", ".m3u8", ".mpd", ".webm", ".mkv").any { path.endsWith(it) }
}

/** Lightweight in-app blocking for common ad networks and popup providers. */
private object BrowserAdBlocker {
    private val blockedHosts = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "adnxs.com", "adsrvr.org", "taboola.com",
        "outbrain.com", "popads.net", "popcash.net", "propellerads.com",
        "exoclick.com", "trafficjunky.net", "adsterra.com", "pushwelcome.com",
        "onclickalgo.com", "hilltopads.net", "juicyads.com", "yllix.com",
        "mgid.com", "revcontent.com", "criteo.com", "smartadserver.com",
        "adform.net", "casalemedia.com", "media.net", "zedo.com"
    )

    fun shouldBlock(rawUrl: String): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        return blockedHosts.any { host == it.trim() || host.endsWith(".${it.trim()}") }
    }

    fun emptyResponse() = WebResourceResponse(
        "text/plain", "UTF-8", 204, "No Content",
        mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0))
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SourceBrowser(
    initialUrl: String,
    onBack: () -> Unit,
    onPageChange: (String) -> Unit,
    onPlay: (String, Map<String, String>) -> Unit
) {
    fun play(view: WebView, url: String) {
        val page = Uri.parse(view.url ?: initialUrl)
        DiagnosticLogger.record("browser", "stream_handoff", "page" to page.toString(), "media_url" to url)
        val headers = buildMap {
            put("User-Agent", view.settings.userAgentString)
            put("Referer", "${page.scheme}://${page.authority}/")
            CookieManager.getInstance().getCookie(url)?.let { put("Cookie", it) }
        }
        onPlay(url, headers)
    }

    var webView by remember { mutableStateOf<WebView?>(null) }
    // Android/Retroid Back navigates the page history, then exits the browser.
    BackHandler {
        val web = webView
        if (web != null && web.canGoBack()) web.goBack() else onBack()
    }

    // The WebView now occupies the entire available screen; no website toolbar is drawn.
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            var pageStartedAt = 0L
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.loadsImagesAutomatically = true
                settings.mediaPlaybackRequiresUserGesture = true
                // Some provider pages still embed HTTP media/scripts inside HTTPS pages.
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                // Keep new-window links in this WebView instead of creating a blank popup layer.
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(false)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webView = this
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                        pageStartedAt = SystemClock.elapsedRealtime()
                        DiagnosticLogger.record("browser", "page_started", "url" to url)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        val elapsed = if (pageStartedAt > 0L) SystemClock.elapsedRealtime() - pageStartedAt else -1L
                        DiagnosticLogger.record("browser", "page_finished", "url" to url, "elapsed_ms" to elapsed)
                    }

                    override fun onReceivedError(
                        view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError
                    ) {
                        DiagnosticLogger.record("browser", "resource_error",
                            "url" to request.url.toString(),
                            "main_frame" to request.isForMainFrame,
                            "code" to error.errorCode,
                            "description" to error.description)
                    }

                    override fun onReceivedHttpError(
                        view: WebView, request: WebResourceRequest, response: WebResourceResponse
                    ) {
                        if (response.statusCode >= 400) {
                            DiagnosticLogger.record("browser", "http_error",
                                "url" to request.url.toString(),
                                "main_frame" to request.isForMainFrame,
                                "status" to response.statusCode,
                                "reason" to response.reasonPhrase)
                        }
                    }

                    override fun onReceivedSslError(
                        view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError
                    ) {
                        DiagnosticLogger.record("browser", "ssl_error",
                            "url" to error.url,
                            "primary_error" to error.primaryError)
                        handler.cancel()
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                        onPageChange(url)
                    }

                    override fun shouldInterceptRequest(
                        view: WebView, request: WebResourceRequest
                    ): WebResourceResponse? {
                        return if (BrowserAdBlocker.shouldBlock(request.url.toString())) {
                            DiagnosticLogger.record("browser", "blocked_resource", "url" to request.url.toString())
                            BrowserAdBlocker.emptyResponse()
                        } else {
                            super.shouldInterceptRequest(view, request)
                        }
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView, request: WebResourceRequest
                    ): Boolean {
                        val url = request.url.toString()
                        DiagnosticLogger.record("browser", "navigation_requested", "url" to url, "gesture" to request.hasGesture())
                        if (BrowserAdBlocker.shouldBlock(url)) return true
                        if (!isVideoLink(url)) return false
                        play(view, url)
                        return true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView, isDialog: Boolean, isUserGesture: Boolean,
                        resultMsg: android.os.Message
                    ): Boolean {
                        DiagnosticLogger.record("browser", "popup_requested",
                            "user_gesture" to isUserGesture, "dialog" to isDialog)
                        return false
                    }

                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            DiagnosticLogger.record("browser", "javascript_error",
                                "message" to message.message(),
                                "source" to message.sourceId(),
                                "line" to message.lineNumber())
                        }
                        return super.onConsoleMessage(message)
                    }
                }
                setDownloadListener { url, _, _, mimeType, _ ->
                    DiagnosticLogger.record("browser", "download_requested", "url" to url, "mime" to mimeType)
                    if (url.startsWith("https://") &&
                        (isVideoLink(url) || mimeType.startsWith("video/"))) play(this, url)
                }
                DiagnosticLogger.record("browser", "open_provider", "url" to initialUrl)
                loadUrl(initialUrl)
                requestFocus()
            }
        },
        update = { webView = it }
    )
}
