package com.nagisinnra.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    onClose: () -> Unit,
    onClearData: () -> Unit,
) {
    val context = LocalContext.current
    var showEngineDialog by remember { mutableStateOf(false) }
    var showHomepageDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
            }
            Text("設定", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Group("検索とホーム") {
                SettingRow(
                    title = "検索エンジン",
                    subtitle = settings.searchEngine.name,
                    onClick = { showEngineDialog = true },
                )
                RowDivider()
                SettingRow(
                    title = "ホームページ",
                    subtitle = settings.homepage.ifBlank { "スタートページ (about:blank)" },
                    onClick = { showHomepageDialog = true },
                )
                RowDivider()
                SwitchRow(
                    title = "前回のタブを復元",
                    subtitle = "起動時、クリックされるまで読み込みません",
                    checked = settings.restoreTabs,
                    onChange = settings::updateRestoreTabs,
                )
            }

            Group("プライバシー") {
                SwitchRow(
                    title = "サードパーティ Cookie をブロック",
                    checked = settings.blockThirdPartyCookies,
                    onChange = settings::updateBlockThirdPartyCookies,
                )
                RowDivider()
                SwitchRow(
                    title = "広告・トラッカーをブロック",
                    subtitle = "主要な広告配信ドメインへの読み込みを止めます",
                    checked = settings.blockAds,
                    onChange = settings::updateBlockAds,
                )
                RowDivider()
                SwitchRow(
                    title = "自動再生をブロック",
                    subtitle = "音声・動画はタップで再生",
                    checked = settings.blockAutoplay,
                    onChange = settings::updateBlockAutoplay,
                )
                RowDivider()
                SwitchRow(
                    title = "JavaScript",
                    subtitle = "オフにすると多くのサイトが動作しません",
                    checked = settings.javaScript,
                    onChange = settings::updateJavaScript,
                )
            }

            Group("表示") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("文字サイズ", fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text(
                            "${settings.textZoom}%",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Slider(
                        value = settings.textZoom.toFloat(),
                        onValueChange = { settings.updateTextZoom(it.toInt()) },
                        valueRange = 70f..150f,
                        steps = 7,
                    )
                }
            }

            Group("データ") {
                SettingRow(
                    title = "閲覧データを消去",
                    subtitle = "Cookie・キャッシュ・サイトデータ・履歴",
                    onClick = { showClearDialog = true },
                )
            }

            Group("情報") {
                SettingRow(title = "Nagisinnra Browser (凪)", subtitle = "バージョン $version")
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showEngineDialog) {
        AlertDialog(
            onDismissRequest = { showEngineDialog = false },
            title = { Text("検索エンジン") },
            text = {
                Column {
                    SEARCH_ENGINES.forEach { engine ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    settings.updateSearchEngine(engine.id)
                                    showEngineDialog = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = engine.id == settings.searchEngine.id,
                                onClick = {
                                    settings.updateSearchEngine(engine.id)
                                    showEngineDialog = false
                                },
                            )
                            Text(engine.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEngineDialog = false }) { Text("閉じる") }
            },
        )
    }

    if (showHomepageDialog) {
        var text by remember { mutableStateOf(settings.homepage) }
        AlertDialog(
            onDismissRequest = { showHomepageDialog = false },
            title = { Text("ホームページ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        placeholder = { Text("空欄でスタートページ") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "新しいタブで最初に開くページです。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.updateHomepage(text)
                    showHomepageDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showHomepageDialog = false }) { Text("キャンセル") }
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("閲覧データを消去") },
            text = { Text("Cookie・キャッシュ・サイトデータを消去します。ログイン状態も解除されます。") },
            confirmButton = {
                TextButton(onClick = {
                    onClearData()
                    showClearDialog = false
                }) { Text("消去") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("キャンセル") }
            },
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            title,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        Modifier
            .fillMaxWidth()
            .then(clickable)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        onClick = { onChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}
