package io.github.hrvergilyogurt.sinonexus.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.webkit.WebViewAssetLoader
import io.github.hrvergilyogurt.sinonexus.BuildConfig
import io.github.hrvergilyogurt.sinonexus.data.PortalSyncManager

const val PORTAL_VIRTUAL_HOST = "appassets.androidplatform.net"
const val PORTAL_ENTRY_URL = "https://$PORTAL_VIRTUAL_HOST/portal/index.html"
private const val PORTAL_CSS_URL = "https://$PORTAL_VIRTUAL_HOST/assets/mobile_adapt.css"
private const val PORTAL_JS_URL = "https://$PORTAL_VIRTUAL_HOST/assets/mobile_bridge.js"

/**
 * Custom WebView that prevents parent Compose/AndroidViewHolder containers from
 * intercepting touch/scroll gestures on Android 14+ devices.
 */
class SinoWebView(context: Context) : WebView(context) {
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.onTouchEvent(event)
    }
}

class PortalWebController {
    internal var webView: WebView? = null

    fun switchPage(pageId: String) {
        val safeId = pageId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        webView?.evaluateJavascript(
            "if(window.__sinoAndroid && window.__sinoAndroid.navigateTo){window.__sinoAndroid.navigateTo('$safeId');}else if(typeof switchPage==='function'){switchPage('$safeId');window.scrollTo(0,0);}",
            null
        )
    }

    fun scrollToTop() {
        webView?.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'});", null)
    }

    fun reloadPortal() {
        webView?.loadUrl(PORTAL_ENTRY_URL)
    }

    fun onResume() {
        webView?.let {
            it.onResume()
            it.resumeTimers()
        }
    }

    fun onPause() {
        webView?.onPause()
    }

    /**
     * Asks the JS bridge to pop modal history / close active modal / close sidebar /
     * step back in page history. Returns true via [onResult] if handled inside the web app.
     */
    fun handleBackPress(onResult: (Boolean) -> Unit) {
        val view = webView
        if (view == null) {
            onResult(false)
            return
        }
        view.evaluateJavascript(
            "(function(){ return (window.__sinoAndroid && window.__sinoAndroid.handleBack) ? window.__sinoAndroid.handleBack() : false; })()"
        ) { raw ->
            val handled = raw?.trim()?.equals("true", ignoreCase = true) == true
            if (handled) {
                onResult(true)
            } else if (view.canGoBack()) {
                view.goBack()
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }
}

private class AndroidPortalBridge(
    private val onPageChanged: (String) -> Unit,
    private val onVersionDetected: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun notifyPageChanged(pageId: String?) {
        if (!pageId.isNullOrBlank()) {
            mainHandler.post { onPageChanged(pageId) }
        }
    }

    @JavascriptInterface
    fun notifyVersion(version: String?) {
        if (!version.isNullOrBlank()) {
            mainHandler.post { onVersionDetected(version) }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun createConfiguredPortalWebView(
    context: Context,
    syncManager: PortalSyncManager,
    controller: PortalWebController,
    onPageChanged: (String) -> Unit,
    onVersionDetected: (String) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onFirstLoadComplete: () -> Unit
): WebView {
    if (BuildConfig.DEBUG) {
        WebView.setWebContentsDebuggingEnabled(true)
    }

    val assetLoader = WebViewAssetLoader.Builder()
        .setDomain(PORTAL_VIRTUAL_HOST)
        .addPathHandler("/portal/") { path ->
            if (path == "index.html" || path.isEmpty()) {
                try {
                    val stream = syncManager.openActiveIndexStream()
                    WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        200,
                        "OK",
                        mapOf("Cache-Control" to "no-store, no-cache, must-revalidate"),
                        stream
                    )
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        }
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .build()

    var hasFinishedOnce = false
    fun markReady() {
        if (!hasFinishedOnce) {
            hasFinishedOnce = true
            onFirstLoadComplete()
        }
    }

    val webView = SinoWebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setBackgroundColor(Color.parseColor("#070B14"))
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        isLongClickable = true
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = false
        overScrollMode = WebView.OVER_SCROLL_NEVER

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            textZoom = 100
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
        }

        addJavascriptInterface(
            AndroidPortalBridge(onPageChanged, onVersionDetected),
            "AndroidBridge"
        )

        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url ?: return false
                val host = uri.host.orEmpty()
                if (host == PORTAL_VIRTUAL_HOST) {
                    return false
                }
                if (uri.scheme == "http" || uri.scheme == "https") {
                    openExternalUrl(context, uri)
                    return true
                }
                return try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    true
                } catch (_: Exception) {
                    true
                }
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                super.onPageCommitVisible(view, url)
                markReady()
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                injectMobileEnhancements(view)
                markReady()
                view.requestFocus()
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgressChanged(newProgress)
                if (newProgress >= 85) {
                    markReady()
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val hitTest = view?.hitTestResult
                val extraUrl = hitTest?.extra
                if (!extraUrl.isNullOrBlank() && (extraUrl.startsWith("http://") || extraUrl.startsWith("https://"))) {
                    openExternalUrl(context, Uri.parse(extraUrl))
                    return false
                }
                return false
            }
        }
    }

    controller.webView = webView
    // Defer initial load until the WebView is attached and measured with real screen dimensions.
    webView.post {
        webView.loadUrl(PORTAL_ENTRY_URL)
    }
    return webView
}

private fun injectMobileEnhancements(webView: WebView) {
    val script = """
        (function() {
          if (!document.getElementById('sino-android-css')) {
            var link = document.createElement('link');
            link.id = 'sino-android-css';
            link.rel = 'stylesheet';
            link.href = '$PORTAL_CSS_URL';
            document.head.appendChild(link);
          }
          if (!document.getElementById('sino-android-js')) {
            var s = document.createElement('script');
            s.id = 'sino-android-js';
            s.src = '$PORTAL_JS_URL';
            document.body.appendChild(s);
          }
        })();
    """.trimIndent()
    webView.evaluateJavascript(script, null)
}

fun openExternalUrl(context: Context, uri: Uri) {
    try {
        val colorParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(Color.parseColor("#0D1526"))
            .setNavigationBarColor(Color.parseColor("#070B14"))
            .build()
        val intent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colorParams)
            .setShowTitle(true)
            .build()
        intent.launchUrl(context, uri)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            // No browser available
        }
    }
}
