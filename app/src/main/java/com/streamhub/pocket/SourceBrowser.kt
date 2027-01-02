package com.streamhub.pocket

import android.annotation.SuppressLint
import com.streamhub.pocket.downloads.downloadStatus
import com.streamhub.pocket.downloads.DownloadDialog
import kotlinx.coroutines.delay
import com.streamhub.pocket.downloads.startDownload
import com.streamhub.pocket.downloads.Downloads
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import android.view.KeyEvent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import java.util.Locale

private fun isVideoLink(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    if (uri.scheme != "https" && uri.scheme != "http") return false
    val path = uri.path?.lowercase(Locale.ROOT) ?: return false
    return listOf(".mp4", ".m3u8", ".mpd", ".webm", ".mkv", ".ism/manifest", ".ismc")
        .any { path.endsWith(it) }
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
        return blockedHosts.any { host == it || host.endsWith(".$it") }
    }

    fun emptyResponse() = WebResourceResponse(
        "text/plain", "UTF-8", 204, "No Content",
        mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0))
    )
}

private data class BrowserStreamCandidate(
    val url: String,
    val headers: Map<String, String>,
    val priority: Int
)

private fun streamPriority(url: String): Int = when {
    url.substringBefore('?').endsWith(".m3u8", true) -> 4
    url.substringBefore('?').endsWith(".mpd", true) -> 3
    url.substringBefore('?').endsWith(".mp4", true) -> 2
    else -> 1
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SourceBrowser(
    initialUrl: String,
    onBack: () -> Unit,
    onPageChange: (String) -> Unit,
    onPlay: (String, Map<String, String>) -> Unit
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var streamCandidate by remember { mutableStateOf<BrowserStreamCandidate?>(null) }

    val context = LocalContext.current
    val found = remember { mutableStateListOf<BrowserStreamCandidate>() }
    var downloadTarget by remember { mutableStateOf<BrowserStreamCandidate?>(null) }
    var downloadTitle by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (notice != null && notice != "Preparing…") { delay(4000); notice = null }
    }

    // The headers the page used, so playback and download are accepted the same way.
    fun headersFor(view: WebView, url: String, requestHeaders: Map<String, String>): Map<String, String> {
        val page = Uri.parse(view.url ?: initialUrl)
        return buildMap {
            put("User-Agent", view.settings.userAgentString)
            if (page.scheme != null && page.authority != null) {
                put("Referer", "${page.scheme}://${page.authority}/")
                put("Origin", "${page.scheme}://${page.authority}")
            }
            requestHeaders.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank() &&
                    !name.equals("Host", true) &&
                    !name.equals("Content-Length", true) &&
                    !name.equals("Connection", true) &&
                    !name.equals("Accept-Encoding", true) &&
                    !name.equals("Range", true) // would fetch only part of the file
                ) put(name, value)
            }
            CookieManager.getInstance().getCookie(url)?.let { put("Cookie", it) }
        }
    }

    fun play(view: WebView, url: String, requestHeaders: Map<String, String> = emptyMap()) {
        DiagnosticLogger.record("browser", "stream_handoff", "page" to view.url, "media_url" to url)
        onPlay(url, headersFor(view, url, requestHeaders))
    }

    fun askDownload() {
        val found = streamCandidate
        when {
            found == null -> notice = "No video found yet. Start the video, then try again."
            !found.url.startsWith("https://", true) -> notice = "Only HTTPS videos can be downloaded."
            else -> {
                downloadTitle = webView?.title
                downloadTarget = found
            }
        }
    }

    // X closes the top pop-up. B stays Back.
    fun closePopup() {
        val main = webView ?: return
        val container = main.parent as? ViewGroup ?: return
        val popup = (container.childCount - 1 downTo 0).map { container.getChildAt(it) }
            .firstOrNull { it is WebView && it !== main } as? WebView ?: return
        container.removeView(popup)
        popup.stopLoading()
        popup.destroy()
    }

    OnControllerButton { code ->
        when (code) {
            KeyEvent.KEYCODE_BUTTON_Y -> { askDownload(); true }
            KeyEvent.KEYCODE_BUTTON_X -> { closePopup(); true }
            else -> false
        }
    }

    BackHandler {
        val web = webView
        if (web != null && web.canGoBack()) web.goBack() else onBack()
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val container = FrameLayout(context)
                val mainWebView = WebView(context)
                val mainHandler = Handler(Looper.getMainLooper())
                var customView: View? = null
                var customViewCallback: WebChromeClient.CustomViewCallback? = null

                fun configureWebView(target: WebView, isPopup: Boolean = false) {
                    var pageStartedAt = 0L
                    target.settings.javaScriptEnabled = true
                    target.settings.domStorageEnabled = true
                    target.settings.mediaPlaybackRequiresUserGesture = false
                    target.settings.javaScriptCanOpenWindowsAutomatically = true
                    target.settings.setSupportMultipleWindows(true)

                    target.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                            pageStartedAt = SystemClock.elapsedRealtime()
                            if (!isPopup) run { streamCandidate = null; found.clear() }
                            DiagnosticLogger.record("browser", "page_started", "url" to url, "popup" to isPopup)
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            val elapsed = if (pageStartedAt > 0L) SystemClock.elapsedRealtime() - pageStartedAt else -1L
                            DiagnosticLogger.record("browser", "page_finished", "url" to url,
                                "elapsed_ms" to elapsed, "popup" to isPopup)
                        }

                        override fun onReceivedError(
                            view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError
                        ) {
                            DiagnosticLogger.record("browser", "resource_error",
                                "url" to request.url.toString(),
                                "main_frame" to request.isForMainFrame,
                                "popup" to isPopup,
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
                                    "popup" to isPopup,
                                    "status" to response.statusCode,
                                    "reason" to response.reasonPhrase)
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError
                        ) {
                            DiagnosticLogger.record("browser", "ssl_error",
                                "url" to error.url, "primary_error" to error.primaryError, "popup" to isPopup)
                            handler.cancel()
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                            if (!isPopup) onPageChange(url)
                        }

                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest
                        ): WebResourceResponse? {
                            val url = request.url.toString()
                            if (BrowserAdBlocker.shouldBlock(url)) {
                                DiagnosticLogger.record("browser", "blocked_resource", "url" to url, "popup" to isPopup)
                                return BrowserAdBlocker.emptyResponse()
                            }

                            // Capture the actual media URL requested by the embedded player.
                            // This gives StreamHub a native playback/download path even when
                            // the provider's own overlay controls are not wired for WebView.
                            if (isVideoLink(url)) {
                                val headers = request.requestHeaders.toMap()
                                mainHandler.post {
                                    val next = BrowserStreamCandidate(url, headers, streamPriority(url))
                                    if (found.size < 8 && found.none { it.url == url }) found.add(next)
                                    if (streamCandidate == null || next.priority > streamCandidate!!.priority) {
                                        streamCandidate = next
                                    }
                                }
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest
                        ): Boolean {
                            val url = request.url.toString()
                            DiagnosticLogger.record("browser", "navigation_requested", "url" to url,
                                "gesture" to request.hasGesture(), "popup" to isPopup)
                            if (BrowserAdBlocker.shouldBlock(url)) {
                                DiagnosticLogger.record("browser", "blocked_navigation", "url" to url, "popup" to isPopup)
                                return true
                            }
                            if (isVideoLink(url)) {
                                play(view, url, request.requestHeaders)
                                return true
                            }
                            return false
                        }
                    }

                    target.webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                            if (customView != null) {
                                callback.onCustomViewHidden()
                                return
                            }
                            customView = view
                            customViewCallback = callback
                            container.addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            view.requestFocus()
                        }

                        override fun onHideCustomView() {
                            customView?.let { container.removeView(it) }
                            customView = null
                            customViewCallback?.onCustomViewHidden()
                            customViewCallback = null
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

                        override fun onCreateWindow(
                            view: WebView,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message
                        ): Boolean {
                            DiagnosticLogger.record("browser", "popup_requested",
                                "user_gesture" to isUserGesture, "dialog" to isDialog)
                            val popup = WebView(view.context)
                            configureWebView(popup, true)
                            container.addView(
                                popup,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                            transport.webView = popup
                            resultMsg.sendToTarget()
                            return true
                        }

                        override fun onCloseWindow(window: WebView) {
                            if (window.parent === container) {
                                container.removeView(window)
                                window.stopLoading()
                                window.destroy()
                            }
                        }
                    }

                    target.setDownloadListener { url, _, _, mimeType, _ ->
                        DiagnosticLogger.record("browser", "download_requested", "url" to url, "mime" to mimeType)
                        if (url.startsWith("https://", true) &&
                            (isVideoLink(url) || mimeType.startsWith("video/"))
                        ) play(target, url)
                    }
                }

                configureWebView(mainWebView)
                container.addView(
                    mainWebView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                webView = mainWebView
                DiagnosticLogger.record("browser", "open_provider", "url" to initialUrl)
                mainWebView.loadUrl(initialUrl)
                mainWebView.requestFocus()
                container
            },
            update = { container ->
                val main = (0 until container.childCount)
                    .map { container.getChildAt(it) }
                    .filterIsInstance<WebView>()
                    .firstOrNull()
                if (main != null) webView = main
            }
        )

        streamCandidate?.let { candidate ->
            Row(
                Modifier.align(Alignment.BottomEnd).padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val progress = downloadStatus(candidate.url)
                if (progress != null) Text(progress, Modifier.padding(12.dp), color = Color.White)
                else Button(onClick = { askDownload() }, modifier = Modifier.focusOutline()) {
                    Text("Download (Y)")
                }
                Button(
                    onClick = {
                        val current = webView
                        if (current != null) play(current, candidate.url, candidate.headers)
                        else onPlay(candidate.url, candidate.headers)
                    },
                    modifier = Modifier.focusOutline()
                ) {
                    Text("Open in StreamHub")
                }
            }
        }
        notice?.let {
            Text(
                it,
                Modifier.align(Alignment.TopStart).padding(12.dp)
                    .background(Color(0xCC000000)).padding(8.dp),
                color = Color.White
            )
        }
    }

    downloadTarget?.let { best ->
        val list = (listOf(best) + found).distinctBy { it.url }
        val choices = list.map {
            val uri = Uri.parse(it.url)
            val name = uri.lastPathSegment.orEmpty().takeLast(30)
            "${name.substringAfterLast('.').uppercase()} · ${uri.host} · $name" to it.url
        }
        DownloadDialog(choices, { downloadTarget = null }) { link, volume, height ->
            val view = webView
            val target = list.first { it.url == link }
            if (view != null) {
                notice = "Preparing…"
                startDownload(
                    context, link, downloadTitle, volume,
                    headersFor(view, link, target.headers), height, view.url
                ) { notice = it }
            }
        }
    }

    // Keep the latest WebView reference without restarting the effect when it is assigned.
    val currentWebView by rememberUpdatedState(webView)
    DisposableEffect(Unit) {
        onDispose {
            currentWebView?.let {
                it.stopLoading()
                it.loadUrl("about:blank")
                it.destroy()
            }
        }
    }
}
