package com.hydralauncher.android.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.hydralauncher.android.ui.i18n.HydraLocale
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.theme.HydraColors

/**
 * Full-screen Hydra Cloud authentication overlay.
 *
 * Fixes landscape handheld clipping by:
 * 1. Rendering at root level (full screen + status/nav/IME padding, no rounded-corner clip).
 * 2. Enabling third-party cookies and clean Chrome mobile UA for Cloudflare Turnstile.
 * 3. Injecting a responsive scroll CSS patch so auth.hydralauncher.gg's fixed 100vh desktop layout
 *    scrolls cleanly on short landscape screens and when the soft keyboard is open.
 * 4. Providing a 1-tap "Open in Browser" button that returns via the hydralauncher://auth deep link.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuthWebViewOverlay(
    baseUrl: String,
    onCallback: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val s = S
    var progress by remember { mutableFloatStateOf(0f) }
    var handled by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val targetUrl = remember(baseUrl, HydraLocale.currentCode) {
        val cleanBase = baseUrl.trimEnd('/')
        val lang = HydraLocale.currentCode.ifBlank { "en" }
        val sep = if (cleanBase.contains("?")) "&" else "?"
        "$cleanBase/${sep}lng=$lang".replace("//?", "/?")
    }

    val openInExternalBrowser = {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }
        Unit
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1C1C1C))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.Border)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = s.signInWebViewTitle,
                color = HydraColors.Muted,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 6.dp,
                            shape = RoundedCornerShape(6.dp),
                            onClick = openInExternalBrowser,
                        )
                        .background(HydraColors.TealSoft, RoundedCornerShape(6.dp))
                        .border(1.dp, HydraColors.Teal.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = HydraColors.TealBright,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            s.openInBrowser,
                            color = HydraColors.TealBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 6.dp,
                            shape = RoundedCornerShape(6.dp),
                            onClick = {
                                loadError = null
                                webViewRef?.reload()
                            },
                        )
                        .background(HydraColors.Surface, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = HydraColors.Muted,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 6.dp,
                            shape = RoundedCornerShape(6.dp),
                            onClick = onDismiss,
                        )
                        .background(HydraColors.Surface, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = null,
                            tint = HydraColors.Muted,
                            modifier = Modifier.size(13.dp),
                        )
                        Text("${s.close} (B)", color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        if (progress in 0.01f..0.99f) {
            LinearProgressIndicator(
                progress = { progress },
                color = HydraColors.Teal,
                trackColor = HydraColors.Surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
            )
        }

        if (loadError != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2B1418))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = loadError.orEmpty(),
                    color = HydraColors.Error,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 6.dp,
                            shape = RoundedCornerShape(6.dp),
                            onClick = openInExternalBrowser,
                        )
                        .background(HydraColors.TealSoft, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(s.openInBrowser, color = HydraColors.TealBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { context ->
                val container = android.widget.FrameLayout(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(AndroidColor.parseColor("#1C1C1C"))
                }
                val wv = WebView(context).apply {
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(AndroidColor.parseColor("#1C1C1C"))
                    isFocusable = true
                    isFocusableInTouchMode = true
                    isVerticalScrollBarEnabled = true
                    overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS

                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(this, true)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        javaScriptCanOpenWindowsAutomatically = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        builtInZoomControls = false
                        displayZoomControls = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        // Remove "; wv" token so Cloudflare Turnstile treats WebView cleanly.
                        val cleanedUa = userAgentString
                            ?.replace("; wv", "")
                            ?.replace("Version/4.0 ", "")
                        if (!cleanedUa.isNullOrBlank()) {
                            userAgentString = cleanedUa
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress / 100f
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        private fun maybeHandleAuthRedirect(u: String?): Boolean {
                            if (u.isNullOrBlank()) return false
                            if (u.startsWith("hydra://") || u.startsWith("hydralauncher://")) {
                                if (!handled) {
                                    handled = true
                                    onCallback(u)
                                }
                                return true
                            }
                            return false
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            return maybeHandleAuthRedirect(request?.url?.toString())
                        }

                        @Deprecated("Deprecated in Java")
                        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                            return maybeHandleAuthRedirect(url)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            CookieManager.getInstance().flush()
                            // Make auth.hydralauncher.gg scroll cleanly on compact landscape screens
                            // instead of clipping inside body { overflow: hidden; height: 100%; }.
                            view?.evaluateJavascript(AUTH_LAYOUT_FIX_JS, null)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                val u = request.url?.toString()
                                if (maybeHandleAuthRedirect(u)) return
                                loadError = error?.description?.toString() ?: "Failed to load sign-in page"
                            }
                        }
                    }

                    webViewRef = this
                    loadUrl(targetUrl)
                }
                container.addView(wv)
                container
            },
            onRelease = { container ->
                val wv = webViewRef
                webViewRef = null
                runCatching {
                    container.removeAllViews()
                    wv?.stopLoading()
                    wv?.destroy()
                }
            },
        )
    }
}

private const val AUTH_LAYOUT_FIX_JS = """
(() => {
  if (document.getElementById('hydra-android-layout-fix')) return;
  const style = document.createElement('style');
  style.id = 'hydra-android-layout-fix';
  style.textContent = `
    html, body {
      height: auto !important;
      min-height: 100% !important;
      overflow-x: hidden !important;
      overflow-y: auto !important;
      -webkit-overflow-scrolling: touch !important;
    }
    #root, main {
      height: auto !important;
      min-height: 100% !important;
      overflow: visible !important;
    }
    .container {
      min-height: auto !important;
      height: auto !important;
      justify-content: flex-start !important;
      padding: 12px 16px 36px 16px !important;
    }
    .container::before, .container::after {
      display: none !important;
      flex: 0 !important;
    }
    @media (max-height: 560px) {
      .page-header { margin-bottom: 4px !important; }
      .page-header__logo { width: 34px !important; margin-bottom: 4px !important; }
      .page-header__title { font-size: 18px !important; }
      .sign-in__form { gap: 10px !important; width: 100% !important; max-width: 420px !important; }
    }
  `;
  (document.head || document.documentElement).appendChild(style);
})();
"""
