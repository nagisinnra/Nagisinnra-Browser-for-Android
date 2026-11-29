# Nagisinnra Browser (凪) for Android

デスクトップ版 (Firefox ベース) と同じ思想の、Android 向けミニマルブラウザ。
Android System WebView + Jetpack Compose。

## ビルド
Android Studio (Koala 以降) で開いて Run、または:
```bash
gradle wrapper --gradle-version 8.7   # 初回のみ (gradle-wrapper.jar を生成)
./gradlew assembleDebug               # app/build/outputs/apk/debug/
```
要件: JDK 17, Android SDK 34, minSdk 26

## 構成
```
app/src/main/java/com/nagisinnra/browser/
  MainActivity.kt      起動・テーマ(凪の配色)・外部リンク受け取り・ファイル選択
  BrowserScreen.kt     下部アドレスバー / スタートページ / タブ一覧 / メニュー
  BrowserManager.kt    WebView 生成・URL 解決・設定・ダウンロード・広告ブロック
  TabManager.kt        タブの状態と保存/復元 (復元タブは選択されるまで読み込まない)
  SettingsScreen.kt    設定画面
```

## デスクトップ版から引き継いだ方針
- 新規タブは WebView を作らない即時表示のスタートページ。アドレスバーに自動フォーカス
- 起動時のタブ復元は「選んだタブだけ読む」
- 既定の検索は DuckDuckGo、サジェスト送信・テレメトリなし
- 自動再生ブロック、サードパーティ Cookie ブロック、簡易広告ブロック
- 位置情報・カメラ・マイクの要求は常に拒否
- 配色 `#3fa396` (アクセント) / ライト・ダーク両対応

## 既知の制限
- 履歴・ブックマーク・ページ内検索・プライベートタブは未実装
- 広告ブロックは内蔵の小さなドメイン一覧のみ (uBlock Origin 相当ではない)
- Gradle Wrapper の jar は含まれていません (上記コマンドで生成)
