package com.tuberosus.ayl.ui.components

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun AylWebView(
    url: String,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val host = url.toUri().host

    val webView = remember(context, uriHandler, host) {
        WebView(context).apply {
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.isForMainFrame && openExternalLink(request.url)

                @Suppress("OVERRIDE_DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                    openExternalLink(url.toUri())

                private fun openExternalLink(link: Uri): Boolean {
                    if (link.scheme == "https" && link.host == host) return false
                    if (link.scheme != "https" && link.scheme != "http") return true
                    return try {
                        uriHandler.openUri(link.toString())
                        true
                    } catch (_: IllegalArgumentException) {
                        false
                    }
                }
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        update = { view ->
            if (view.url != url) {
                view.loadUrl(url)
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}