package com.nagisinnra.browser

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayInputStream
import java.net.URLEncoder

// ─────────────────────────────────────────────────────────────
// 検索エンジン
// ─────────────────────────────────────────────────────────────

class SearchEngine(val id: String, val name: String, val template: String)

val SEARCH_ENGINES = listOf(
    SearchEngine("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    SearchEngine("google", "Google", "https://www.google.com/search?q=%s"),
    SearchEngine("bing", "Bing", "https://www.bing.com/search?q=%s"),
    SearchEngine("brave", "Brave Search", "https://search.brave.com/search?q=%s"),
    SearchEngine("ecosia", "Ecosia", "https://www.ecosia.org/search?q=%s"),
    SearchEngine("startpage", "Startpage", "https://www.startpage.com/do/search?q=%s"),
)

// ─────────────────────────────────────────────────────────────
// 設定 (SharedPreferences に保存。Compose から直接観測できる)
// ─────────────────────────────────────────────────────────────

class BrowserSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("settings", Context.MODE_PRIVATE)

    var searchEngineId by mutableStateOf(prefs.getString("engine", "duckduckgo") ?: "duckduckgo")
        private set
    var homepage by mutableStateOf(prefs.getString("homepage", "") ?: "")
        private set
    var restoreTabs by mutableStateOf(prefs.getBoolean("restore_tabs", true))
        private set
    var javaScript by mutableStateOf(prefs.getBoolean("javascript", true))
        private set
    var blockThirdPartyCookies by mutableStateOf(prefs.getBoolean("block_3p_cookies", true))
        private set
    var blockAds by mutableStateOf(prefs.getBoolean("block_ads", true))
        private set
    var blockAutoplay by mutableStateOf(prefs.getBoolean("block_autoplay", true))
        private set
    var textZoom by mutableIntStateOf(prefs.getInt("text_zoom", 100))
        private set

    val searchEngine: SearchEngine
        get() = SEARCH_ENGINES.firstOrNull { it.id == searchEngineId } ?: SEARCH_ENGINES.first()

    fun updateSearchEngine(id: String) { searchEngineId = id; prefs.edit().putString("engine", id).apply() }
    fun updateHomepage(v: String) { homepage = v.trim(); prefs.edit().putString("homepage", homepage).apply() }
    fun updateRestoreTabs(v: Boolean) { restoreTabs = v; prefs.edit().putBoolean("restore_tabs", v).apply() }
    fun updateJavaScript(v: Boolean) { javaScript = v; prefs.edit().putBoolean("javascript", v).apply() }
    fun updateBlockThirdPartyCookies(v: Boolean) { blockThirdPartyCookies = v; prefs.edit().putBoolean("block_3p_cookies", v).apply() }
    fun updateBlockAds(v: Boolean) { blockAds = v; prefs.edit().putBoolean("block_ads", v).apply() }
    fun updateBlockAutoplay(v: Boolean) { blockAutoplay = v; prefs.edit().putBoolean("block_autoplay", v).apply() }
    fun updateTextZoom(v: Int) { textZoom = v; prefs.edit().putInt("text_zoom", v).apply() }
}

// ─────────────────────────────────────────────────────────────
// URL ユーティリティ
// ─────────────────────────────────────────────────────────────

/** "https://www.example.com/path" → "example.com" */
fun displayHost(url: String): String {
    if (url.isBlank() || url == BLANK_URL) return ""
    val host = try { Uri.parse(url).host } catch (e: Exception) { null }
    return host?.removePrefix("www.") ?: url
}

private val HTTP_URL = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
private val DOMAIN = Regex("^([\\p{L}\\p{N}-]+\\.)+\\p{L}{2,}$")
private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

// 簡易広告・トラッカーブロック用 (サブリソースのみ。メインフレームは対象外)
private val AD_HOSTS = listOf(
    "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
    "google-analytics.com", "2mdn.net", "adnxs.com", "taboola.com", "outbrain.com",
    "criteo.com", "criteo.net", "scorecardresearch.com", "amazon-adsystem.com",
    "pubmatic.com", "rubiconproject.com", "openx.net", "moatads.com", "adsrvr.org",
    "advertising.com", "yieldmo.com", "smartadserver.com", "zedo.com", "popads.net",
    "exoclick.com", "mgid.com", "hotjar.com", "quantserve.com", "adform.net",
    "ads.yahoo.com", "adtechus.com", "casalemedia.com", "teads.tv",
)

private val LOCAL_SCHEMES = setOf("http", "https", "about", "data", "blob", "javascript", "file")

// ─────────────────────────────────────────────────────────────
// BrowserManager: WebView の生成・設定・ナビゲーション
// ─────────────────────────────────────────────────────────────

class BrowserManager(
    private val context: Context,
    val settings: BrowserSettings,
    private val tabs: TabManager,
) {
    /** 動画などの全画面表示 (BrowserScreen が重ねて描画する) */
    var customView by mutableStateOf<View?>(null)
        private set
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    /** ファイル選択 (MainActivity が実装する) */
    var launchFileChooser: ((Intent, (Array<Uri>?) -> Unit) -> Unit)? = null

    private val defaultUserAgent: String by lazy { WebSettings.getDefaultUserAgent(context) }
    private val desktopUserAgent: String by lazy {
        defaultUserAgent
            .replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)")
            .replace(" Mobile", "")
    }

    // ── 入力 → URL ─────────────────────────────────────────

    fun resolve(input: String): String {
        val s = input.trim()
        if (s.isEmpty() || s.equals(BLANK_URL, ignoreCase = true)) return BLANK_URL
        if (HTTP_URL.matches(s)) return s
        if (!s.contains(' ')) {
            val hostPart = s.substringBefore('/').substringBefore('?').substringBefore('#')
            val host = hostPart.substringBeforeLast(':', hostPart)
            if (host.equals("localhost", ignoreCase = true) || IPV4.matches(host)) return "http://$s"
            if (DOMAIN.matches(host)) return "https://$s"
        }
        return settings.searchEngine.template.replace("%s", URLEncoder.encode(s, "UTF-8"))
    }

    fun homeUrl(): String = if (settings.homepage.isBlank()) BLANK_URL else resolve(settings.homepage)

    // ── ナビゲーション ─────────────────────────────────────

    /** アドレスバーの入力を開く */
    fun open(tab: Tab, input: String) {
        val url = resolve(input)
        if (url == BLANK_URL) {
            goStart(tab)
            return
        }
        tab.url = url
        tab.title = ""
        tab.pendingUrl = url
        tab.webView?.let { loadPending(tab, it) }
    }

    /** スタートページへ戻る (WebView は破棄してメモリを返す) */
    fun goStart(tab: Tab) {
        tabs.release(tab)
        tab.url = BLANK_URL
        tab.title = ""
        tab.pendingUrl = null
        tab.progress = 0
        tab.isLoading = false
        tab.canGoBack = false
        tab.canGoForward = false
    }

    fun reloadOrStop(tab: Tab) {
        val wv = tab.webView ?: return
        if (tab.isLoading) {
            wv.stopLoading()
            tab.isLoading = false
        } else {
            wv.reload()
        }
    }

    fun toggleDesktop(tab: Tab) {
        tab.desktopMode = !tab.desktopMode
        tab.webView?.let {
            it.settings.userAgentString = if (tab.desktopMode) desktopUserAgent else defaultUserAgent
            it.reload()
        }
    }

    private fun loadPending(tab: Tab, wv: WebView) {
        val url = tab.pendingUrl ?: return
        tab.pendingUrl = null
        wv.loadUrl(url)
    }

    /** 表示する直前に呼ぶ。WebView が無ければ作り、読み込み待ちの URL があれば読む。 */
    fun webViewFor(tab: Tab): WebView {
        val wv = tab.webView ?: createWebView(tab)
        loadPending(tab, wv)
        applySettings(tab)
        return wv
    }

    fun applySettings(tab: Tab) {
        val wv = tab.webView ?: return
        wv.settings.javaScriptEnabled = settings.javaScript
        wv.settings.mediaPlaybackRequiresUserGesture = settings.blockAutoplay
        wv.settings.textZoom = settings.textZoom
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !settings.blockThirdPartyCookies)
    }

    fun clearData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        tabs.tabs.forEach { tab ->
            tab.webView?.let {
                it.clearCache(true)
                it.clearHistory()
                it.clearFormData()
            }
        }
        Toast.makeText(context, "閲覧データを消去しました", Toast.LENGTH_SHORT).show()
    }

    fun onPause() { tabs.selected?.webView?.onPause() }
    fun onResume() { tabs.selected?.webView?.onResume() }

    fun hideCustomView() {
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
    }

    // ── WebView 生成 ───────────────────────────────────────

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(tab: Tab): WebView {
        val wv = WebView(context)
        wv.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        wv.settings.apply {
            javaScriptEnabled = settings.javaScript
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            setSupportMultipleWindows(false)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            safeBrowsingEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = if (tab.desktopMode) desktopUserAgent else defaultUserAgent
        }
        CookieManager.getInstance().setAcceptCookie(true)
        wv.webViewClient = clientFor(tab)
        wv.webChromeClient = chromeClientFor(tab)
        wv.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            startDownload(url, userAgent, contentDisposition, mimeType)
        }
        tab.webView = wv
        return wv
    }

    private fun clientFor(tab: Tab) = object : WebViewClient() {

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            if (!url.isNullOrBlank() && url != BLANK_URL) tab.url = url
            tab.isLoading = true
            syncNav(view, tab)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            tab.isLoading = false
            tab.progress = 100
            view?.title?.takeIf { it.isNotBlank() }?.let { tab.title = it }
            syncNav(view, tab)
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            if (!url.isNullOrBlank() && url != BLANK_URL) tab.url = url
            syncNav(view, tab)
        }

        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val uri = request?.url ?: return false
            return handleExternal(uri, view)
        }

        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
            if (request == null || request.isForMainFrame || !settings.blockAds) return null
            val host = request.url.host ?: return null
            val blocked = AD_HOSTS.any { host == it || host.endsWith(".$it") }
            return if (blocked) {
                WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            } else {
                null
            }
        }

        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
            if (view == null || request == null || !request.isForMainFrame) return
            if (error?.errorCode == ERROR_UNKNOWN) return // 中断 (net::ERR_ABORTED) など
            val failing = request.url.toString()
            val message = error?.description?.toString().orEmpty()
            view.loadDataWithBaseURL(failing, errorPage(failing, message), "text/html", "utf-8", failing)
        }
    }

    private fun chromeClientFor(tab: Tab) = object : WebChromeClient() {

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            tab.progress = newProgress
            tab.isLoading = newProgress < 100
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            if (!title.isNullOrBlank()) tab.title = title
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?,
        ): Boolean {
            val callback = filePathCallback ?: return false
            val launcher = launchFileChooser
            if (launcher == null || fileChooserParams == null) {
                callback.onReceiveValue(null)
                return true
            }
            launcher(fileChooserParams.createIntent()) { uris -> callback.onReceiveValue(uris) }
            return true
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view == null) return
            customViewCallback?.onCustomViewHidden()
            customView = view
            customViewCallback = callback
        }

        override fun onHideCustomView() {
            hideCustomView()
        }

        // 位置情報・カメラ・マイクは常に拒否 (プロンプトも出さない)
        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?,
        ) {
            callback?.invoke(origin, false, false)
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
            request?.deny()
        }
    }

    // ── 補助 ──────────────────────────────────────────────

    private fun syncNav(view: WebView?, tab: Tab) {
        if (view == null) return
        tab.canGoBack = view.canGoBack()
        tab.canGoForward = view.canGoForward()
    }

    /** http(s) 以外 (mailto:, tel:, intent: など) は外部アプリへ渡す。true を返したら WebView は読み込まない。 */
    private fun handleExternal(uri: Uri, view: WebView?): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme in LOCAL_SCHEMES) return false
        try {
            if (scheme == "intent") {
                val intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                val fallback = intent.getStringExtra("browser_fallback_url")
                intent.addCategory(Intent.CATEGORY_BROWSABLE)
                intent.component = null
                intent.selector = null
                try {
                    context.startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    if (fallback != null && HTTP_URL.matches(fallback)) view?.loadUrl(fallback)
                }
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        } catch (e: Exception) {
            Toast.makeText(context, "開けるアプリがありません", Toast.LENGTH_SHORT).show()
        }
        return true
    }

    private fun startDownload(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(context, "このダウンロードには未対応です", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                setTitle(name)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(context, "ダウンロードを開始: $name", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "ダウンロードできませんでした", Toast.LENGTH_SHORT).show()
        }
    }

    private fun errorPage(url: String, message: String): String {
        val u = TextUtils.htmlEncode(url)
        val m = TextUtils.htmlEncode(message)
        return """
            <!doctype html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <style>
              :root{color-scheme:light dark}
              body{font-family:sans-serif;margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#e9ecee;color:#1c1e21}
              @media (prefers-color-scheme:dark){body{background:#1a1c1f;color:#ececee}}
              main{max-width:420px;padding:32px;text-align:center}
              h1{font-size:44px;font-weight:300;margin:0 0 8px;color:#3fa396}
              p{color:#7b828b;word-break:break-all;margin:6px 0}
            </style></head><body><main>
              <h1>凪</h1>
              <p>ページを開けませんでした</p>
              <p>$u</p>
              <p>$m</p>
            </main></body></html>
        """.trimIndent()
    }
}
