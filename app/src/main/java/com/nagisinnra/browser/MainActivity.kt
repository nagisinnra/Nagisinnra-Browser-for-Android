package com.nagisinnra.browser

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {

    private lateinit var settings: BrowserSettings
    private lateinit var tabs: TabManager
    private lateinit var browser: BrowserManager

    private var fileCallback: ((Array<Uri>?) -> Unit)? = null

    private val fileLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = fileCallback
        fileCallback = null
        callback?.invoke(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        settings = BrowserSettings(this)
        tabs = TabManager(this)
        browser = BrowserManager(this, settings, tabs)

        browser.launchFileChooser = { intent, callback ->
            fileCallback?.invoke(null) // 前のダイアログが残っていたらキャンセル扱い
            fileCallback = callback
            try {
                fileLauncher.launch(intent)
            } catch (e: ActivityNotFoundException) {
                fileCallback = null
                callback(null)
            }
        }

        val restored = settings.restoreTabs && tabs.restore()
        if (!restored) tabs.newTab(browser.homeUrl())

        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            NagiTheme {
                BrowserScreen(tabs = tabs, browser = browser, settings = settings)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** 他アプリからのリンク (ACTION_VIEW) は新しいタブで開く。http(s) のみ許可。 */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        tabs.newTab(uri.toString())
    }

    override fun onResume() {
        super.onResume()
        browser.onResume()
    }

    override fun onPause() {
        browser.onPause()
        tabs.save()
        super.onPause()
    }

    override fun onStop() {
        tabs.save()
        super.onStop()
    }

    override fun onDestroy() {
        tabs.destroyAll()
        super.onDestroy()
    }
}

// ─────────────────────────────────────────────────────────────
// テーマ: デスクトップ版 userChrome.css の配色 (凪)
// ─────────────────────────────────────────────────────────────

private val LightScheme = lightColorScheme(
    primary = Color(0xFF3FA396),
    onPrimary = Color.White,
    background = Color(0xFFE9ECEE),
    onBackground = Color(0xFF1C1E21),
    surface = Color(0xFFFBFCFC),
    onSurface = Color(0xFF1C1E21),
    surfaceVariant = Color(0xFFC8CCD1),
    onSurfaceVariant = Color(0xFF7B828B),
    outline = Color(0xFFC8CCD1),
    outlineVariant = Color(0x14000000),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF6CC9BB),
    onPrimary = Color(0xFF0B2A26),
    background = Color(0xFF1A1C1F),
    onBackground = Color(0xFFECECEE),
    surface = Color(0xFF2B2E33),
    onSurface = Color(0xFFECECEE),
    surfaceVariant = Color(0xFF4B4F56),
    onSurfaceVariant = Color(0xFF8B919A),
    outline = Color(0xFF4B4F56),
    outlineVariant = Color(0x17FFFFFF),
)

@Composable
fun NagiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkScheme else LightScheme,
        content = content,
    )
}
