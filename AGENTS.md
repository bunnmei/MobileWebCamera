# mobile-webcam — AI向けガイド

## この製品
Android 端末のカメラ（または画面）を PC の OBS や別の Android 端末へ配信するアプリ（Camera2 + Compose + Hilt）。docs/ は GitHub Pages の配信元。詳細は README.md。

## 構成
構成の正は hub.toml（この節は `wb agents sync` が生成。手で書き換えない）。
- アプリ android: ./
- 状態: docs/status.md  決定: docs/decisions.md
- 実行できるタスク（wb run <名前>）:
  - build: `./gradlew assembleDebug`（.） 注意: local.properties（sdk.dir）が要る
  - install: `./gradlew installDebug`（.） 注意: USB / adb で繋いだ端末に入れる
  - test: `./gradlew testDebugUnitTest`（.）

## ルール
- 応答は日本語。コード・コマンドは英語のまま。
- 決定事項は docs/decisions.md に1行追記してよい（確認不要）。
- 区切りで docs/status.md の「現在の状態」「次にやること」を更新してよい（確認不要）。
- fab/ と build/ は生成物。直接編集しない。
- ユーザーが貼る画像は inbox/ にある。
- ファイルは削除しない。不要なら _archive/ へ移動を提案する。
- docs/ に置いたものは GitHub Pages で公開される。wb の記録（status.md・decisions.md）も docs/ にある。
- リモートは GitHub の `bunnmei/MobileWebCamera`。push は確認してから。

## wb コマンド（全一覧: wb help --json / docs/wb-cli.md）
- wb status --json    状態の要約
- wb path [<名前>]    場所を調べる（名前なしで一覧）
- wb open <名前>      KiCad などで開く
- wb run <task>       hub.toml の tasks を実行
- wb decide "..." --why "..."   決定ログに追記
- wb note "..."       inbox/notes.md にメモ
- wb ignore why <path> 無視されている理由
- wb run build
- wb run install
- wb run test
