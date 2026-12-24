package com.antigravity.nimilauncher.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.MutableContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.lifecycle.AndroidViewModel
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URISyntaxException
import java.net.URLEncoder

/**
 * Owns the in-app browser. The [WebView] instance lives here so history, scroll position and the
 * loaded page survive switching between launcher screens; the composable only attaches it.
 */
class WebViewModel(application: Application) : AndroidViewModel(application) {

    private val hostContext = MutableContextWrapper(application)

    private val _input = MutableStateFlow(HOME_URL)

    /** Text shown in the address field; follows the page URL until the user edits it. */
    val input: StateFlow<String> = _input.asStateFlow()

    private val _progress = MutableStateFlow(0)

    /** Page load progress 0..100; 100 when idle. */
    val progress: StateFlow<Int> = _progress.asStateFlow()

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private var darkAllowed: Boolean? = null

    /** Holder of the browser view so [onCleared] can tell whether it was ever created. */
    private val webViewHolder = lazy { createWebView() }

    /** The single browser view. Created lazily on the main thread. */
    val webView: WebView by webViewHolder

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView =
        WebView(hostContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowContentAccess = false
            settings.allowFileAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = browserClient
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    _progress.value = newProgress
                }
            }
            loadUrl(HOME_URL)
        }

    private val browserClient = object : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            _input.value = url
            syncHistory(view)
        }

        override fun onPageFinished(view: WebView, url: String) {
            _progress.value = FULL_PROGRESS
            syncHistory(view)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            _input.value = url
            syncHistory(view)
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            val scheme = uri.scheme?.lowercase()
            if (scheme == "http" || scheme == "https") return false
            val allowed = mayLeaveApp(
                isForMainFrame = request.isForMainFrame,
                hasGesture = request.hasGesture(),
                isShown = view.isShown,
                isWindowVisible = view.windowVisibility == View.VISIBLE,
            )
            if (allowed && scheme in FORWARDED_SCHEMES) openExternally(uri)
            return true
        }
    }

    /** Binds the activity context used for dialogs and external links while the view is on screen. */
    fun attach(activity: Context) {
        hostContext.baseContext = activity
    }

    /** Releases the activity so it can be garbage collected while the browser stays alive. */
    fun detach() {
        hostContext.baseContext = getApplication()
    }

    /** Enables or disables page darkening to match the launcher theme, when WebView supports it. */
    fun applyDarkMode(enabled: Boolean) {
        if (darkAllowed == enabled) return
        darkAllowed = enabled
        val settings = webView.settings
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, enabled)
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            @Suppress("DEPRECATION")
            WebSettingsCompat.setForceDark(
                settings,
                if (enabled) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF,
            )
        }
    }

    fun onInputChange(text: String) {
        _input.value = text
    }

    /** Loads the address-field text: a URL as typed, a bare host as https, anything else as a Google search. */
    fun submit() {
        webView.loadUrl(resolveInput(_input.value))
    }

    fun clearInput() {
        _input.value = ""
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

    fun goHome() {
        webView.loadUrl(HOME_URL)
    }

    override fun onCleared() {
        if (webViewHolder.isInitialized()) webView.destroy()
    }

    private fun syncHistory(view: WebView) {
        _canGoBack.value = view.canGoBack()
        _canGoForward.value = view.canGoForward()
    }

    /**
     * Hands an allow-listed non-web link to the system. `intent:` links are sanitised first: explicit component
     * and selector are dropped and the BROWSABLE category is required, so a page cannot reach private activities.
     */
    private fun openExternally(uri: Uri) {
        ignoringBadLink {
            val intent = if (uri.scheme.equals("intent", ignoreCase = true)) {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                    component = null
                    selector = null
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
            getApplication<Application>().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun resolveInput(raw: String): String {
        val text = raw.trim()
        return when {
            text.isEmpty() -> HOME_URL
            text.contains("://") -> text
            !text.contains(' ') && text.contains('.') -> "https://$text"
            else -> SEARCH_URL + URLEncoder.encode(text, "UTF-8")
        }
    }

    private companion object {
        const val HOME_URL = "https://www.google.com/"
        const val SEARCH_URL = "https://www.google.com/search?q="
        const val FULL_PROGRESS = 100
        val FORWARDED_SCHEMES = setOf("tel", "mailto", "geo", "market", "intent")
    }
}

/**
 * Runs [open] for a page-supplied link, ignoring the navigation when it cannot be parsed or launched. Parsing
 * and launching throw assorted runtime exceptions on hostile input (bad extras, exposed file URIs, no handler).
 */
internal inline fun ignoringBadLink(open: () -> Unit) {
    try {
        open()
    } catch (_: URISyntaxException) {
        // Malformed intent: link.
    } catch (_: RuntimeException) {
        // Rejected by the parser or the system.
    }
}

/** A page may open another app only from a tap in the top frame of a browser the user can see. */
internal fun mayLeaveApp(
    isForMainFrame: Boolean,
    hasGesture: Boolean,
    isShown: Boolean,
    isWindowVisible: Boolean,
): Boolean = isForMainFrame && hasGesture && isShown && isWindowVisible
