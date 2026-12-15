# obs-mcp

OBS の画面を AI（Claude Code など）に見せる小さな MCP サーバー。読み取り専用で、OBS の状態は変えない。

| ツール | 内容 |
|---|---|
| `obs_list_sources` | シーン一覧・いま映っているシーン・入力（ソース）一覧 |
| `obs_snapshot(source?, width=1280, quality=80)` | シーンかソースの今の画面を JPEG の画像ブロックで返す。`source` を省くと今のシーン |

## 準備（Fedora / Flatpak 版 OBS で確認）
1. OBS の「ツール → WebSocket サーバー設定」で「WebSocket サーバーを有効にする」をオンにする（ポート 4455）。「接続情報を表示」でパスワードを確かめる。
2. 依存を入れる（Node 22.18 以降。TS をそのまま実行するのでビルドは不要）:
   ```sh
   cd tools/obs-mcp
   npm install
   ```
3. Claude Code に登録する（local スコープなので、パスワードはリポジトリに入らない）:
   ```sh
   claude mcp add obs --scope local -e OBS_PASSWORD='パスワード' -- \
     node "$PWD/src/server.ts"
   ```

Flatpak 版 OBS は権限 `network` を持つので、ホストから `ws://localhost:4455` に繋がる。

環境変数: `OBS_URL`（既定 ws://localhost:4455）/ `OBS_PASSWORD`。

型チェック: `npm run typecheck`
