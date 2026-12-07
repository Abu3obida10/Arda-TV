package com.uobidah.madridlauncher.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

/**
 * Every URL in the app opens here, in a WebView, with a toolbar a remote can
 * drive. Nothing in this path starts an external browser, a custom tab or a
 * chooser: a link that cannot render shows an in-app error with the address.
 */
class BrowserActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = intent?.getStringExtra(EXTRA_URL).orEmpty()
        setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    BrowserScreen(initialUrl = start, onClose = { finish() })
                }
            }
        }
    }

    companion object {
        const val EXTRA_URL = "url"
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(initialUrl: String, onClose: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var address by remember { mutableStateOf(initialUrl) }
    var failure by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(NavyDeep)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolButton("رجوع") { web?.goBack() }
            Spacer(Modifier.padding(horizontal = 6.dp))
            ToolButton("تحميل") { web?.reload() }
            Spacer(Modifier.padding(horizontal = 6.dp))
            ToolButton("خروج", primary = true, onClick = onClose)
            Spacer(Modifier.padding(horizontal = 10.dp))
            Text(
                address,
                color = if (failure != null) LiveRed else TextSecondary,
                fontSize = 20.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        // A remote has no touch: the WebView takes the d-pad and
                        // the focus ring is its own.
                        isFocusable = true
                        isFocusableInTouchMode = true
                        webViewClient = object : WebViewClient() {
                            // Everything stays in this WebView. Returning true
                            // for every request is what stops a link from
                            // becoming an external app.
                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean = false

                            override fun onPageStarted(v: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                address = url.orEmpty()
                                loading = true
                                failure = null
                            }

                            override fun onPageFinished(v: WebView, url: String?) {
                                address = url.orEmpty()
                                loading = false
                            }

                            override fun onReceivedError(
                                v: WebView,
                                request: WebResourceRequest,
                                error: WebResourceError,
                            ) {
                                if (request.isForMainFrame) {
                                    failure = "الصفحة مش راضية تفتح (" + error.errorCode + ")"
                                    loading = false
                                }
                            }
                        }
                        loadUrl(initialUrl)
                        web = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (failure != null) {
                Box(
                    Modifier.fillMaxSize().background(NavyDeep),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(failure!!, color = LiveRed, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        Text(address, color = TextPrimary, fontSize = 22.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("جرّب «تحميل» تاني، أو «خروج»", color = TextSecondary, fontSize = 20.sp)
                    }
                }
            } else if (loading) {
                Box(Modifier.fillMaxSize().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
                    Text("بيفتح…", color = TextSecondary, fontSize = 20.sp)
                }
            }
        }
    }
}

@Composable
private fun ToolButton(label: String, primary: Boolean = false, onClick: () -> Unit) {
    // Focusable, so the remote can reach it and the focus ring is visible.
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) Gold else NavyCard)
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        Text(
            label,
            color = if (primary) NavyDeep else TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
