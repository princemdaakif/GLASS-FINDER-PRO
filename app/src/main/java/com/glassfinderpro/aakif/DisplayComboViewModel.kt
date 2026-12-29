package com.glassfinderpro.aakif

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val SHARED_MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

/**
 * Full-size persistent `WebView` subclass that stays laid out & active for Google AI Mode
 * DOM rendering while ignoring touch input whenever hidden behind Compose UI.
 */
internal class TouchGatedAiModeWebView(
    context: Context,
    private val isInteractive: () -> Boolean
) : WebView(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
        return if (isInteractive()) super.onInterceptTouchEvent(ev) else false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean {
        return if (isInteractive()) super.onTouchEvent(event) else false
    }
}

/**
 * Lightweight ViewModel keeping Spare Parts results, sources, filter state, and ONE lazily
 * created pooled [WebView] alive across tab switches (`Glass Finder <-> Spare Parts <-> Photo Tools`)
 * for instant `<16ms` switching and zero `WebView` allocation on tab open or Room cache hits.
 *
 * Cleans up and destroys the pooled `WebView` in [onCleared].
 */
class DisplayComboViewModel : ViewModel() {

    private val _sessionState = MutableStateFlow(DisplayComboSessionSnapshot())
    val sessionState: StateFlow<DisplayComboSessionSnapshot> = _sessionState.asStateFlow()

    private val _coversSessionState = MutableStateFlow(
        DisplayComboSessionSnapshot(
            selectedPart = SparePartType.BACK_COVER,
            activeLookupPart = SparePartType.BACK_COVER
        )
    )
    val coversSessionState: StateFlow<DisplayComboSessionSnapshot> = _coversSessionState.asStateFlow()

    val cachedDeviceSpecs = java.util.concurrent.ConcurrentHashMap<String, DeviceSpecEntity>()
    val cachedMissingSpecKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val sessionComboCache = java.util.concurrent.ConcurrentHashMap<String, DisplayComboResult>()

    fun getSessionCachedResult(modelKey: String, partType: SparePartType): DisplayComboResult? {
        val key = DisplayComboEngine.buildPartCacheKey(modelKey, partType)
        return sessionComboCache[key]
    }

    fun putSessionCachedResult(result: DisplayComboResult) {
        if (result.compatibleModels.isEmpty() && result.partCodes.isEmpty()) return
        if (sessionComboCache.size >= 40) {
            sessionComboCache.clear()
        }
        val key = DisplayComboEngine.buildPartCacheKey(result.displayModel, result.sparePart)
        sessionComboCache[key] = result
    }

    private var pooledWebView: WebView? = null
    private var interactiveChecker: () -> Boolean = { false }
    private var progressCallback: (Int) -> Unit = {}
    private var pageStartedCallback: (String) -> Unit = {}
    private var pageFinishedCallback: (String) -> Unit = {}

    fun updateSession(transform: (DisplayComboSessionSnapshot) -> DisplayComboSessionSnapshot) {
        _sessionState.update(transform)
    }

    fun updateCoversSession(transform: (DisplayComboSessionSnapshot) -> DisplayComboSessionSnapshot) {
        _coversSessionState.update(transform)
    }

    fun getExistingWebView(): WebView? = pooledWebView

    fun updateWebCallbacks(
        isInteractive: () -> Boolean,
        onProgressChanged: (Int) -> Unit,
        onPageStarted: (String) -> Unit,
        onPageFinished: (String) -> Unit
    ) {
        interactiveChecker = isInteractive
        progressCallback = onProgressChanged
        pageStartedCallback = onPageStarted
        pageFinishedCallback = onPageFinished
    }

    /**
     * Lazily allocates at most ONE hardened [WebView] strictly on the first live search
     * (never on tab open or cache hits), detaching it cleanly from any prior parent before reuse.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun acquireOrCreateWebView(context: Context): WebView? {
        pooledWebView?.let { existing ->
            runCatching { (existing.parent as? ViewGroup)?.removeView(existing) }
            return existing
        }
        val created = runCatching {
            TouchGatedAiModeWebView(context.applicationContext) { interactiveChecker() }.apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                runCatching { CookieManager.getInstance().setAcceptCookie(true) }
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    userAgentString = SHARED_MOBILE_CHROME_UA
                    allowFileAccess = false
                    allowContentAccess = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    loadsImagesAutomatically = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        progressCallback(newProgress)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        return !DisplayComboEngine.isAllowedAutoNavigationUrl(request?.url?.toString())
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        if (url != null) pageStartedCallback(url)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (url != null) pageFinishedCallback(url)
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: android.webkit.RenderProcessGoneDetail?
                    ): Boolean {
                        runCatching { (view?.parent as? ViewGroup)?.removeView(view) }
                        pooledWebView = null
                        return true
                    }
                }
            }
        }.getOrNull()
        pooledWebView = created
        return created
    }

    fun detachWebViewFromHost(view: WebView?) {
        val target = view ?: return
        runCatching { (target.parent as? ViewGroup)?.removeView(target) }
    }

    override fun onCleared() {
        super.onCleared()
        val wv = pooledWebView
        pooledWebView = null
        if (wv != null) {
            runCatching {
                wv.stopLoading()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.removeAllViews()
                wv.destroy()
            }
        }
        cachedDeviceSpecs.clear()
        cachedMissingSpecKeys.clear()
        sessionComboCache.clear()
    }
}

data class DisplayComboSessionSnapshot(
    val queryText: String = "",
    val selectedPart: SparePartType = SparePartType.DISPLAY,
    val activeResult: DisplayComboResult? = null,
    val activeSources: List<String> = emptyList(),
    val activeLookupUrl: String? = null,
    val activeLookupModel: String = "",
    val activeLookupPart: SparePartType = SparePartType.DISPLAY,
    val lastHandledDeepLinkNonce: Int = 0
)
