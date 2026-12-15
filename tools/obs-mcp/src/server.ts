/**
 * OBS の画面を AI に見せるための小さな MCP サーバー（stdio）。
 *
 * obs-websocket（OBS 28 以降に標準搭載）に繋ぎ、GetSourceScreenshot の結果を
 * MCP の画像ブロックとして返す。OBS の状態は変えない（読み取り専用）。
 *
 * 環境変数:
 *   OBS_URL       既定 ws://localhost:4455
 *   OBS_PASSWORD  OBS の WebSocket サーバー設定のパスワード（認証を切っていれば空）
 *
 * Node 22.18 以降は型を取り除いてそのまま実行できるので、ビルドは不要（node src/server.ts）。
 */

import { McpServer, type CallToolResult, type ToolAnnotations } from "@modelcontextprotocol/server";
import { StdioServerTransport } from "@modelcontextprotocol/server/stdio";
import { OBSWebSocket, OBSWebSocketError } from "obs-websocket-js";
import { z } from "zod";

const OBS_URL = process.env.OBS_URL ?? "ws://localhost:4455";
const OBS_PASSWORD = process.env.OBS_PASSWORD || undefined;

const READ_ONLY: ToolAnnotations = { readOnlyHint: true, openWorldHint: false };

/** AI に原因を伝えるためのエラー。メッセージをそのまま isError の結果にする */
class UserFacingError extends Error {}

/** 呼ばれるたびに繋いで切る。OBS を再起動しても MCP サーバーを立て直さずに済む */
async function withObs<T>(fn: (obs: OBSWebSocket) => Promise<T>): Promise<T> {
  const obs = new OBSWebSocket();
  try {
    await obs.connect(OBS_URL, OBS_PASSWORD);
  } catch (e) {
    throw new UserFacingError(
      `OBS に接続できません（${describe(e)}）。OBS が起動していて、` +
        "ツール → WebSocket サーバー設定 で有効になっているか、OBS_PASSWORD が正しいかを確かめてください。",
    );
  }
  try {
    return await fn(obs);
  } catch (e) {
    if (e instanceof OBSWebSocketError) {
      throw new UserFacingError(`OBS がエラーを返しました: ${e.message}（code ${e.code}）`);
    }
    throw e;
  } finally {
    await obs.disconnect().catch(() => {});
  }
}

function describe(e: unknown): string {
  if (e instanceof OBSWebSocketError) {
    // 1006 は相手がいない・途中で切れたとき。OBS の認証失敗は 4009
    const hint = e.code === 4009 ? "パスワードが違います" : e.code === 1006 ? "応答がありません" : e.message;
    return `${hint || "接続が閉じられました"} / code ${e.code}`;
  }
  if (e instanceof Error) return e.message || e.name;
  return String(e);
}

/** UserFacingError を isError の結果に変える。それ以外の例外は SDK に任せる */
async function run(fn: () => Promise<CallToolResult>): Promise<CallToolResult> {
  try {
    return await fn();
  } catch (e) {
    if (e instanceof UserFacingError) {
      return { content: [{ type: "text", text: e.message }], isError: true };
    }
    throw e;
  }
}

const server = new McpServer(
  { name: "obs", version: "0.1.0" },
  {
    instructions:
      "OBS Studio の画面を見るためのツール。" +
      "まず obs_list_sources でシーンと入力の名前を調べ、obs_snapshot で画像を取る。",
  },
);

server.registerTool(
  "obs_list_sources",
  {
    description: "OBS のシーン一覧・いま映っているシーン・入力（ソース）一覧を返す。",
    inputSchema: z.object({}),
    annotations: READ_ONLY,
  },
  () =>
    run(async () => {
      const info = await withObs(async (obs) => {
        const { currentProgramSceneName, scenes } = await obs.call("GetSceneList");
        const { inputs } = await obs.call("GetInputList");
        return {
          current_scene: currentProgramSceneName,
          // OBS は下から順に返すので、画面の並びに合わせて逆にする
          scenes: scenes.map((s) => String(s.sceneName)).reverse(),
          inputs: inputs.map((i) => ({ name: String(i.inputName), kind: String(i.inputKind) })),
        };
      });
      return { content: [{ type: "text", text: JSON.stringify(info, null, 2) }] };
    }),
);

server.registerTool(
  "obs_snapshot",
  {
    description: "OBS のシーンかソースの今の画面を JPEG で取る。",
    inputSchema: z.object({
      source: z
        .string()
        .optional()
        .describe("シーン名か入力名（例: メディアソースの名前）。省略するといま映っているシーン"),
      width: z.number().int().min(8).max(4096).default(1280).describe("画像の横幅（px）。縦は比率を保って決まる"),
      quality: z.number().int().min(1).max(100).default(80).describe("JPEG 品質"),
    }),
    annotations: READ_ONLY,
  },
  ({ source, width, quality }) =>
    run(async () => {
      const { name, imageData } = await withObs(async (obs) => {
        const name = source ?? (await obs.call("GetCurrentProgramScene")).currentProgramSceneName;
        // imageHeight を送らなければ、OBS が比率を保ったまま width に合わせて縮める
        const { imageData } = await obs.call("GetSourceScreenshot", {
          sourceName: name,
          imageFormat: "jpg",
          imageWidth: width,
          imageCompressionQuality: quality,
        });
        return { name, imageData };
      });
      // "data:image/jpg;base64,...." の形で返ってくる
      const data = imageData.slice(imageData.indexOf(",") + 1);
      return {
        content: [
          { type: "image", data, mimeType: "image/jpeg" },
          { type: "text", text: `source: ${name}` },
        ],
      };
    }),
);

await server.connect(new StdioServerTransport());
