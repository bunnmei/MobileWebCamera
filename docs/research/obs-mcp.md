# OBS 用 MCP サーバー調査（2026-12-15）

目的: OBS が受けている映像を AI に見せる（obs-websocket の GetSourceScreenshot）。

| 候補 | 星 | 最終更新 | 画像の返し方 |
|---|---|---|---|
| royshil/obs-mcp（npm `obs-mcp`） | 187 | 2025-08 | base64 の先頭100文字をテキストで返すだけ → AI は見られない。保存ツールはある |
| dearlordylord/obs-mcp（npm `@firfi/obs-mcp`） | 0 | 2026-09 | base64 を JSON テキストで返す。`save_source_screenshot` は `OBS_MCP_SCREENSHOT_OUTPUT_DIR` の中に保存 |
| xDarkzx/OBS_MCP（PyPI `obs-mcp`） | 33 | 2026-10 | 結果の dict をそのまま返す（テキスト）。保存ツールあり |
| itznan/obs-mcp（royshil のフォーク） | 0 | 2026-12 | MCP の画像ブロックで返すと書いてあるが、実績がなく、案内の npx はフォーク元を入れてしまう |

- 結論: 画像ブロックで返す信頼できる候補はない。「ファイルに保存 → Claude Code の Read で見る」なら既存のもので動く。
- Fedora: OBS は Flatpak 33.0.3。権限 network と filesystem=host があるので ws://localhost:4455 に繋がり、保存先はどこでもよい。
