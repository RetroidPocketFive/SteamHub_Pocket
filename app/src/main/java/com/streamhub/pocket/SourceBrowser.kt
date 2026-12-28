package com.streamhub.pocket

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private fun isVideoLink(url: String): Boolean {
    val path = Uri.parse(url).path?.lowercase() ?: return false
    return url.startsWith("https://") &&
        listOf(".mp4", ".m3u8", ".mpd", ".webm", ".mkv").any { path.endsWith(it) }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SourceBrowser(initialUrl: String, onBack: () -> Unit, onPageChange: (String) -> Unit, onPlay: (String, Map<String, String>) -> Unit) {
    fun play(view: WebView, url: String) {
        val page = Uri.parse(view.url ?: initialUrl)
        val headers = buildMap {
            put("User-Agent", view.settings.userAgentString)
            put("Referer", "${page.scheme}://${page.authority}/")
            CookieManager.getInstance().getCookie(url)?.let { put("Cookie", it) }
        }
        onPlay(url, headers)
    }
    var webView by remember { mutableStateOf<WebView?>(null) }
    // Back goes to the previous page first, then leaves the browser.
    BackHandler {
        val web = webView
        if (web != null && web.canGoBack()) web.goBack() else onBack()
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Website", Modifier.padding(top = 14.dp))
            Text("Tap a video link to play", Modifier.padding(top = 14.dp, end = 12.dp))
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    webView = this
                    webViewClient = object : WebViewClient() {
                        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                            onPageChange(url)
                        }
                        override fun shouldOverrideUrlLoading(
                            view: WebView, request: WebResourceRequest
                        ): Boolean {
                            val url = request.url.toString()
                            if (!isVideoLink(url)) return false
                            play(view, url)
                            return true
                        }
                    }
                    val web = this
                    setDownloadListener { url, _, _, mimeType, _ ->
                        if (url.startsWith("https://") &&
                            (isVideoLink(url) || mimeType.startsWith("video/"))) play(web, url)
                    }
                    webChromeClient = WebChromeClient()
                    loadUrl(initialUrl)
                    requestFocus()
                }
            }
        )
    }
}
