package com.uobidah.madridtv.browserplayer

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * The web view's client. It catches stream manifests two ways, the requests the page loads and the navigations it makes,
 * and never lets a non-http(s) address leave the view, so no external browser or app can start.
 */
class PageClient(private val onStream: (StreamRequest) -> Unit) : WebViewClient() {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var lastUrl: String? = null
    private val seen = HashSet<String>()

    private fun report(view: WebView?, url: String) {
        val kind = StreamUrl.kind(url) ?: return
        if (!synchronized(seen) { seen.add(url) }) return
        val page = lastUrl
        val ua = view?.settings?.userAgentString
        main.post { onStream(StreamRequest(url, kind, page, ua)) }
    }

    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
        val url = request?.url?.toString()
        // A page's own .mp4 requests are usually ads or previews; only manifests are caught here.
        if (url != null && StreamUrl.kind(url) != StreamKind.MP4) report(view, url)
        return null
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val url = request?.url?.toString() ?: return true
        if (StreamUrl.isStream(url)) { report(view, url); return true }
        return !StreamUrl.allowedToLoad(url)
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        if (url != null) lastUrl = url
    }
}
