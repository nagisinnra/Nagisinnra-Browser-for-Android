package com.nagisinnra.browser

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

const val BLANK_URL = "about:blank"

/** 1 枚のタブ。WebView は表示される直前まで作らない (新規タブ・復元タブを軽く保つため)。 */
@Stable
class Tab(val id: Long, url: String, title: String = "") {
    var url by mutableStateOf(url)
    var title by mutableStateOf(title)
    var progress by mutableIntStateOf(0)
    var isLoading by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var desktopMode by mutableStateOf(false)

    /** 実体。必要になるまで null。 */
    var webView: WebView? = null

    /** まだ読み込んでいない URL (復元直後など)。表示された時に初めて読む。 */
    var pendingUrl: String? = null

    /** スタートページ (Compose 側で描画する。WebView 不要)。 */
    val isStartPage: Boolean get() = url.isBlank() || url == BLANK_URL
}

class TabManager(context: Context) {

    val tabs = mutableStateListOf<Tab>()

    var selectedId by mutableLongStateOf(-1L)
        private set

    val selected: Tab? get() = tabs.firstOrNull { it.id == selectedId }

    private val prefs = context.applicationContext
        .getSharedPreferences("tabs", Context.MODE_PRIVATE)

    private var nextId = 1L

    fun newTab(url: String = BLANK_URL, select: Boolean = true): Tab {
        val tab = Tab(nextId++, url.ifBlank { BLANK_URL })
        if (!tab.isStartPage) tab.pendingUrl = tab.url
        tabs.add(tab)
        if (select) selectedId = tab.id
        return tab
    }

    fun select(id: Long) {
        if (tabs.any { it.id == id }) selectedId = id
    }

    fun close(id: Long) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val tab = tabs.removeAt(index)
        release(tab)
        if (tabs.isEmpty()) {
            newTab()
            return
        }
        if (selectedId == id) {
            selectedId = tabs[index.coerceAtMost(tabs.lastIndex)].id
        }
    }

    fun closeAll() {
        tabs.toList().forEach { release(it) }
        tabs.clear()
        newTab()
    }

    /** WebView だけ破棄する (タブ自体は残す)。 */
    fun release(tab: Tab) {
        tab.webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        tab.webView = null
    }

    fun destroyAll() {
        tabs.forEach { release(it) }
    }

    // ── 永続化 (URL とタイトルだけ。復元されたタブはクリックされるまで読み込まない) ──

    fun save() {
        val list = tabs.takeLast(MAX_SAVED)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("url", it.url).put("title", it.title))
        }
        val selectedIndex = list.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
        prefs.edit()
            .putString(KEY_TABS, arr.toString())
            .putInt(KEY_SELECTED, selectedIndex)
            .apply()
    }

    /** 保存されたタブを復元する。復元できたら true。 */
    fun restore(): Boolean {
        val raw = prefs.getString(KEY_TABS, null) ?: return false
        val arr = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return false
        }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url", BLANK_URL)
            val safe = if (url.startsWith("http://") || url.startsWith("https://")) url else BLANK_URL
            newTab(safe, select = false).title = o.optString("title", "")
        }
        if (tabs.isEmpty()) return false
        val index = prefs.getInt(KEY_SELECTED, 0).coerceIn(0, tabs.lastIndex)
        selectedId = tabs[index].id
        return true
    }

    private companion object {
        const val KEY_TABS = "tabs"
        const val KEY_SELECTED = "selected"
        const val MAX_SAVED = 50
    }
}
