"""OBS の画面を AI に見せるための小さな MCP サーバー（stdio）。

obs-websocket（OBS 28 以降に標準搭載）に繋ぎ、GetSourceScreenshot の結果を
MCP の画像ブロックとして返す。OBS の状態は変えない（読み取り専用）。

環境変数:
  OBS_HOST      既定 localhost
  OBS_PORT      既定 4455
  OBS_PASSWORD  OBS の WebSocket サーバー設定のパスワード（認証を切っていれば空）
"""

from __future__ import annotations

import base64
import logging
import os

import obsws_python as obs
from mcp.server.mcpserver import Image, MCPServer
from mcp.server.mcpserver.exceptions import ToolError
from mcp.types import ToolAnnotations

# obsws_python は接続時にパスワードを INFO でログに出すので抑える
logging.getLogger("obsws_python").setLevel(logging.WARNING)

READ_ONLY = ToolAnnotations(readOnlyHint=True, openWorldHint=False)

mcp = MCPServer(
    name="obs",
    instructions=(
        "OBS Studio の画面を見るためのツール。"
        "まず obs_list_sources でシーンと入力の名前を調べ、obs_snapshot で画像を取る。"
    ),
)


def _client() -> obs.ReqClient:
    """呼ばれるたびに繋ぐ。OBS を再起動しても MCP サーバーを立て直さずに済む。"""
    try:
        return obs.ReqClient(
            host=os.environ.get("OBS_HOST", "localhost"),
            port=int(os.environ.get("OBS_PORT", "4455")),
            password=os.environ.get("OBS_PASSWORD", ""),
            timeout=5,
        )
    except Exception as e:  # 接続拒否・認証失敗など
        raise ToolError(
            f"OBS に接続できません（{type(e).__name__}）。OBS が起動していて、"
            "ツール → WebSocket サーバー設定 で有効になっているか、"
            "OBS_PASSWORD が正しいかを確かめてください。"
        ) from None


@mcp.tool(annotations=READ_ONLY)
def obs_list_sources() -> dict:
    """OBS のシーン一覧・いま映っているシーン・入力（ソース）一覧を返す。"""
    cl = _client()
    try:
        current = cl.get_current_program_scene().current_program_scene_name
        scenes = [s["sceneName"] for s in reversed(cl.get_scene_list().scenes)]
        inputs = [
            {"name": i["inputName"], "kind": i["inputKind"]}
            for i in cl.get_input_list().inputs
        ]
    except obs.error.OBSSDKRequestError as e:
        raise ToolError(f"OBS がエラーを返しました: {e}") from None
    finally:
        cl.disconnect()
    return {"current_scene": current, "scenes": scenes, "inputs": inputs}


@mcp.tool(annotations=READ_ONLY)
def obs_snapshot(source: str | None = None, width: int = 1280, quality: int = 80) -> Image:
    """OBS のシーンかソースの今の画面を JPEG で取る。

    Args:
        source: シーン名か入力名（例: メディアソースの名前）。省略するといま映っているシーン。
        width: 画像の横幅（px）。縦は比率を保って決まる。8〜4096。
        quality: JPEG 品質 1〜100。
    """
    width = max(8, min(4096, width))
    quality = max(1, min(100, quality))
    cl = _client()
    try:
        name = source or cl.get_current_program_scene().current_program_scene_name
        # imageHeight を送らなければ、OBS が比率を保ったまま width に合わせて縮める
        res = cl.send(
            "GetSourceScreenshot",
            {
                "sourceName": name,
                "imageFormat": "jpg",
                "imageWidth": width,
                "imageCompressionQuality": quality,
            },
        )
    except obs.error.OBSSDKRequestError as e:
        raise ToolError(
            f"OBS がエラーを返しました: {e}（名前は obs_list_sources で確かめてください）"
        ) from None
    finally:
        cl.disconnect()
    # "data:image/jpg;base64,...." の形で返ってくる
    b64 = res.image_data.split(",", 1)[-1]
    return Image(data=base64.b64decode(b64), format="jpeg")


if __name__ == "__main__":
    mcp.run()
