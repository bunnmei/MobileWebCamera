# 決定ログ

1行に「日付 / 決定 / 理由」。追記は `wb decide "..." --why "..."`。

- 2026-12-02 / MobileWebCamera を products/mobile-webcam に移した（build/・.gradle は除外、旧パスはシンボリックリンク、元は *.moved-20261202）。wb の記録は Pages 配信元の docs/ に置く / wb で管理するため。anas の .claude/commands が旧パスを参照しているのでリンクを残す
- 2026-12-02 / Camera2 のリクエスト組み立てと回転・サイズ計算を CameraController から別ファイルの関数に分けた / 793 行に責務が集中しており、純粋な計算は単体テストしたいため
- 2026-12-15 / OBS の画面を AI に見せる MCP サーバーを tools/obs-mcp/ に自作した（Python、mcp 2.x、読み取り専用の2ツール） / 既存の OBS 用 MCP は画像をテキストで返し AI が見られない（docs/research/obs-mcp.md）
- 2026-12-15 / tools/obs-mcp を Node + TypeScript（@modelcontextprotocol/server v2、obs-websocket-js）で作り直した / ツール類は基本 Node + TS で作る方針にしたため（~/.claude/CLAUDE.md に追記）
- 2026-12-17 / 次のリリースを v1.3.0（versionCode 5）にする / v1.2.1 の後に受信モード・画面配信・接続キーを足したため
- 2026-12-17 / 接続キー（SharedPreferences access.xml）を Android のバックアップ対象から外した / 秘密の値をクラウドバックアップに載せないため
- 2026-12-17 / アダプティブアイコンを背景・前景・モノクロの3層に分け、元を store/phone_camera_2lens_pill.svg に統一した / 前景に背景色まで入っていて、テーマアイコンが四角一色になっていたため
