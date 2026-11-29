package com.nagisinnra.browser

import android.app.Activity
import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.Canvas

@Composable
fun BrowserScreen(tabs: TabManager, browser: BrowserManager, settings: BrowserSettings) {
    var showTabs by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val tab = tabs.selected
    val customView = browser.customView

    FullscreenEffect(active = customView != null)

    BackHandler(
        enabled = customView != null || showSettings || showTabs ||
            tab?.canGoBack == true || tabs.tabs.size > 1 || tab?.isStartPage == false
    ) {
        when {
            customView != null -> browser.hideCustomView()
            showSettings -> showSettings = false
            showTabs -> showTabs = false
            tab?.canGoBack == true -> tab?.webView?.goBack()
            tabs.tabs.size > 1 -> tab?.let { tabs.close(it.id) }
            tab != null -> browser.goStart(tab)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize()) {
            when {
                showSettings -> SettingsScreen(
                    settings = settings,
                    onClose = { showSettings = false },
                    onClearData = { browser.clearData() },
                )

                showTabs -> TabSwitcher(
                    tabs = tabs,
                    onClose = { showTabs = false },
                    onNewTab = {
                        tabs.newTab(browser.homeUrl())
                        showTabs = false
                    },
                )

                else -> MainContent(
                    tabs = tabs,
                    browser = browser,
                    onShowTabs = { showTabs = true },
                    onShowSettings = { showSettings = true },
                )
            }

            if (customView != null) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    factory = {
                        (customView.parent as? ViewGroup)?.removeView(customView)
                        customView
                    },
                )
            }
        }
    }
}

/** 動画の全画面表示中はシステムバーを隠す */
@Composable
private fun FullscreenEffect(active: Boolean) {
    val activity = LocalContext.current as? Activity
    LaunchedEffect(active) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (active) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

// ─────────────────────────────────────────────────────────────
// メイン画面: 進捗線 / コンテンツ / 下部バー
// ─────────────────────────────────────────────────────────────

@Composable
private fun MainContent(
    tabs: TabManager,
    browser: BrowserManager,
    onShowTabs: () -> Unit,
    onShowSettings: () -> Unit,
) {
    val tab = tabs.selected
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ProgressLine(tab)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (tab == null || tab.isStartPage) {
                StartPage()
            } else {
                WebContainer(tab, browser)
            }
        }
        BottomBar(tabs, browser, tab, onShowTabs, onShowSettings)
    }
}

@Composable
private fun ProgressLine(tab: Tab?) {
    val target = if (tab != null && tab.isLoading) tab.progress / 100f else 0f
    val progress by animateFloatAsState(target, label = "progress")
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        if (progress > 0f && progress < 1f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun WebContainer(tab: Tab, browser: BrowserManager) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { FrameLayout(it) },
        update = { container ->
            val wv = browser.webViewFor(tab)
            if (container.childCount != 1 || container.getChildAt(0) !== wv) {
                (container.getChildAt(0) as? WebView)?.onPause()
                container.removeAllViews()
                (wv.parent as? ViewGroup)?.removeView(wv)
                container.addView(
                    wv,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ),
                )
                wv.onResume()
            }
        },
        onRelease = { it.removeAllViews() },
    )
}

// ─────────────────────────────────────────────────────────────
// スタートページ (WebView を使わない即時表示)
// ─────────────────────────────────────────────────────────────

@Composable
private fun StartPage() {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(96.dp)) {
            drawWave(accent, 54f, 0.45f)
            drawWave(accent, 68f, 1f)
            drawWave(accent, 82f, 0.45f)
        }
        Spacer(Modifier.height(12.dp))
        Text("凪", fontSize = 40.sp, fontWeight = FontWeight.Light)
        Text(
            "Nagisinnra",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** packaging/nagisinnra.svg の波 (128x128 座標) */
private fun DrawScope.drawWave(color: Color, y: Float, alpha: Float) {
    val s = size.width / 128f
    val path = Path().apply {
        moveTo(30f * s, y * s)
        relativeCubicTo(11f * s, -9f * s, 22f * s, 9f * s, 34f * s, 0f)
        relativeCubicTo(12f * s, -9f * s, 23f * s, -9f * s, 34f * s, 0f)
    }
    drawPath(path, color.copy(alpha = alpha), style = Stroke(width = 5f * s, cap = StrokeCap.Round))
}

// ─────────────────────────────────────────────────────────────
// 下部バー: アドレスバー + ナビゲーション
// ─────────────────────────────────────────────────────────────

@Composable
private fun BottomBar(
    tabs: TabManager,
    browser: BrowserManager,
    tab: Tab?,
    onShowTabs: () -> Unit,
    onShowSettings: () -> Unit,
) {
    val context = LocalContext.current
    var addressFocused by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        AddressBar(
            tab = tab,
            onSubmit = { input -> tab?.let { browser.open(it, input) } },
            onReloadOrStop = { tab?.let { browser.reloadOrStop(it) } },
            onFocusChange = { addressFocused = it },
        )

        if (!addressFocused) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavButton(Icons.AutoMirrored.Filled.ArrowBack, "戻る", enabled = tab?.canGoBack == true) {
                    tab?.webView?.goBack()
                }
                NavButton(Icons.AutoMirrored.Filled.ArrowForward, "進む", enabled = tab?.canGoForward == true) {
                    tab?.webView?.goForward()
                }
                NavButton(Icons.Filled.Add, "新しいタブ") {
                    tabs.newTab(browser.homeUrl())
                }
                IconButton(onClick = onShowTabs) {
                    TabCountIcon(tabs.tabs.size)
                }
                Box {
                    NavButton(Icons.Filled.MoreVert, "メニュー") { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("ホーム") },
                            leadingIcon = { Icon(Icons.Filled.Home, null) },
                            onClick = {
                                menuOpen = false
                                tab?.let {
                                    val home = browser.homeUrl()
                                    if (home == BLANK_URL) browser.goStart(it) else browser.open(it, home)
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("再読み込み") },
                            leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                            enabled = tab?.isStartPage == false,
                            onClick = {
                                menuOpen = false
                                tab?.let { browser.reloadOrStop(it) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("PC 版サイトで見る") },
                            trailingIcon = {
                                if (tab?.desktopMode == true) Icon(Icons.Filled.Check, null)
                            },
                            onClick = {
                                menuOpen = false
                                tab?.let { browser.toggleDesktop(it) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("共有") },
                            leadingIcon = { Icon(Icons.Filled.Share, null) },
                            enabled = tab?.isStartPage == false,
                            onClick = {
                                menuOpen = false
                                tab?.let {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, it.title)
                                        putExtra(Intent.EXTRA_TEXT, it.url)
                                    }
                                    context.startActivity(Intent.createChooser(send, null))
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("設定") },
                            leadingIcon = { Icon(Icons.Filled.Settings, null) },
                            onClick = {
                                menuOpen = false
                                onShowSettings()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, contentDescription = description)
    }
}

@Composable
private fun TabCountIcon(count: Int) {
    val color = MaterialTheme.colorScheme.onBackground
    Box(
        Modifier
            .size(22.dp)
            .border(1.5.dp, color, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) ":)" else count.toString(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

// ─────────────────────────────────────────────────────────────
// アドレスバー
// 非フォーカス時はホスト名だけを中央に、フォーカス時は完全な URL を全選択して表示
// ─────────────────────────────────────────────────────────────

@Composable
private fun AddressBar(
    tab: Tab?,
    onSubmit: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue("")) }

    val fullUrl = if (tab == null || tab.isStartPage) "" else tab.url
    val isHttps = fullUrl.startsWith("https://")

    // 非フォーカス時はホスト名を表示
    LaunchedEffect(fullUrl, focused) {
        if (!focused) field = TextFieldValue(displayHost(fullUrl))
    }

    // スタートページでは自動でアドレスバーにフォーカス (デスクトップ版と同じ挙動)
    val autoFocus = tab?.isStartPage != false
    LaunchedEffect(tab?.id, autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = scheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!focused && isHttps) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = "保護された通信",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.size(6.dp))
            }

            BasicTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = scheme.onSurface,
                    fontSize = 15.sp,
                    textAlign = if (focused) TextAlign.Start else TextAlign.Center,
                ),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        onSubmit(field.text)
                        keyboard?.hide()
                        focusManager.clearFocus()
                    },
                ),
                decorationBox = { inner ->
                    Box(contentAlignment = if (focused) Alignment.CenterStart else Alignment.Center) {
                        if (field.text.isEmpty()) {
                            Text(
                                "検索または URL を入力",
                                color = scheme.onSurfaceVariant,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { state ->
                        if (state.isFocused && !focused) {
                            field = TextFieldValue(fullUrl, TextRange(0, fullUrl.length))
                        }
                        focused = state.isFocused
                        onFocusChange(state.isFocused)
                    },
            )

            // 右端のボタン: 入力中は消去、それ以外は 更新 / 停止
            when {
                focused && field.text.isNotEmpty() -> {
                    IconButton(onClick = { field = TextFieldValue("") }) {
                        Icon(Icons.Filled.Close, "入力を消去", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }

                !focused && tab != null && !tab.isStartPage -> {
                    IconButton(onClick = onReloadOrStop) {
                        Icon(
                            if (tab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                            if (tab.isLoading) "停止" else "再読み込み",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                else -> Spacer(Modifier.size(12.dp))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// タブ一覧
// ─────────────────────────────────────────────────────────────

@Composable
private fun TabSwitcher(tabs: TabManager, onClose: () -> Unit, onNewTab: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "タブ (${tabs.tabs.size})",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { tabs.closeAll() }) { Text("すべて閉じる") }
            TextButton(onClick = onClose) { Text("完了") }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(tabs.tabs, key = { it.id }) { t ->
                TabCard(
                    tab = t,
                    selected = t.id == tabs.selectedId,
                    onSelect = {
                        tabs.select(t.id)
                        onClose()
                    },
                    onClose = { tabs.close(t.id) },
                )
            }
        }

        Button(
            onClick = onNewTab,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(48.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("新しいタブ")
        }
    }
}

@Composable
private fun TabCard(tab: Tab, selected: Boolean, onSelect: () -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val border = if (selected) BorderStroke(2.dp, scheme.primary) else BorderStroke(1.dp, scheme.outlineVariant)
    val title = tab.title.ifBlank { displayHost(tab.url).ifBlank { "新しいタブ" } }

    Column(
        Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(shape)
            .background(scheme.surface)
            .border(border, shape)
            .clickable(onClick = onSelect)
            .padding(start = 14.dp, top = 12.dp, end = 6.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "タブを閉じる",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            displayHost(tab.url).ifBlank { "スタートページ" },
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
