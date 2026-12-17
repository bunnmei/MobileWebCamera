# 環境構築

PCごとの違い（ツールの場所など）は書かず、wb の config.toml に置く。

## 必要なもの
- JDK（Gradle が `gradle/gradle-daemon-jvm.properties` のバージョンを使う。CI は Temurin 25）
- Android SDK（compileSdk 37）。場所は `local.properties` の `sdk.dir`
- 実機に入れるなら adb（USB デバッグを有効にした端末）
- ストア画像を作り直すなら Google Chrome / Chromium と ImageMagick（`magick`）

## 手順
1. `local.properties` に `sdk.dir=<Android SDK の場所>` を書く
2. `wb run build`（= `./gradlew assembleDebug`）でビルド、`wb run test` で単体テスト
3. CI と同じ検査は `./gradlew lintDebug testDebugUnitTest assembleDebug`
4. 端末に入れる: `wb run install`（デバッグ版は `.debug` 付きの別アプリとして入る）
5. リリースは README の「自動ビルド」の手順（versionCode を上げて `v*` タグを push）
