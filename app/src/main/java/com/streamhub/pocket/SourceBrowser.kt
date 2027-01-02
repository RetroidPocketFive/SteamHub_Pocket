package com.streamhub.pocket

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.SslErrorHandler
import android.net.http.SslError
import android.content.Intent
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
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
    var browserError by remember { mutableStateOf<String?>(null) }
    var pageLoading by remember { mutableStateOf(true) }

    fun play(view: WebView, url: String, requestHeaders: Map<String, String> = emptyMap()) {
        val page = Uri.parse(view.url ?: initialUrl)
        val headers = buildMap {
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
                    !name.equals("Accept-Encoding", true)
                ) put(name, value)
            }
            CookieManager.getInstance().getCookie(url)?.let { put("Cookie", it) }
        }
        onPlay(url, headers)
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
                    target.settings.javaScriptEnabled = true
                    target.settings.domStorageEnabled = true
                    target.settings.mediaPlaybackRequiresUserGesture = false
                    target.settings.javaScriptCanOpenWindowsAutomatically = true
                    target.settings.setSupportMultipleWindows(true)
                    // Provider pages commonly use cross-site cookies for their embedded player.
                    CookieManager.getInstance().setAcceptThirdPartyCookies(target, true)

                    target.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                            if (!isPopup) {
                                pageLoading = true
                                browserError = null
                                onPageChange(url)
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            if (!isPopup) pageLoading = false
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: android.webkit.WebResourceError
                        ) {
                            if (!isPopup && request.isForMainFrame) {
                                pageLoading = false
                                browserError = "Page could not load: ${error.description} (error ${error.errorCode})."
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: WebResourceRequest,
                            response: WebResourceResponse
                        ) {
                            if (!isPopup && request.isForMainFrame && response.statusCode >= 400) {
                                pageLoading = false
                                browserError = "The provider returned HTTP ${response.statusCode} ${response.reasonPhrase}."
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView,
                            handler: SslErrorHandler,
                            error: SslError
                        ) {
                            if (!isPopup) {
                                pageLoading = false
                                browserError = "Secure connection failed. StreamHub blocked the page because its certificate could not be verified."
                            }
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
                            if (BrowserAdBlocker.shouldBlock(url)) return BrowserAdBlocker.emptyResponse()

                            // Capture the actual media URL requested by the embedded player.
                            // This gives StreamHub a native playback/download path even when
                            // the provider's own overlay controls are not wired for WebView.
                            if (isVideoLink(url)) {
                                val headers = request.requestHeaders.toMap()
                                mainHandler.post {
                                    val next = BrowserStreamCandidate(url, headers, streamPriority(url))
                                    if (streamCandidate == null || next.priority >= streamCandidate!!.priority) {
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
                            if (BrowserAdBlocker.shouldBlock(url)) return true
                            if (isVideoLink(url)) {
                                play(view, url, request.requestHeaders)
                                return true
                            }
                            return false
                        }
                    }

                    target.webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            if (!isPopup && newProgress >= 100) pageLoading = false
                        }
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

                        override fun onCreateWindow(
                            view: WebView,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message
                        ): Boolean {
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

        if (pageLoading && browserError == null) {
            Text("Loading provider page…", modifier = Modifier.align(Alignment.TopCenter).padding(12.dp))
        }
        browserError?.let { message ->
            androidx.compose.material3.Card(
                modifier = Modifier.align(Alignment.Center).padding(20.dp)
            ) {
                androidx.compose.foundation.layout.Column(Modifier.padding(18.dp)) {
                    Text("Provider page did not load")
                    Text(message, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { browserError = null; pageLoading = true; webView?.reload() }) { Text("Retry") }
                        OutlinedButton(onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(initialUrl))
                                webView?.context?.startActivity(intent)
                            }
                        }) { Text("Open in browser") }
                    }
                }
            }
        }

        streamCandidate?.let { candidate ->
            Button(
                onClick = {
                    val current = webView
                    if (current != null) play(current, candidate.url, candidate.headers)
                    else onPlay(candidate.url, candidate.headers)
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp)
            ) {
                Text("Open in StreamHub")
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView?.let {
                it.stopLoading()
                it.loadUrl("about:blank")
                it.destroy()
            }
        }
    }
}
