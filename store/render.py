#!/usr/bin/env python3
"""Google Play 用の画像を store/out/ に書き出す。

  python3 store/render.py            アイコン・フィーチャーグラフィック・スクリーンショットをすべて
  python3 store/render.py icon       アイコンだけ
  python3 store/render.py feature    フィーチャーグラフィックだけ

アイコンの元は store/phone_camera_2lens_pill.svg。512px の PNG（Play のアプリアイコン）と、
サイト用の docs/img/icon.webp を書き出す（webp への変換に ImageMagick の magick を使う）。
アプリ内のアイコンは同じ図形を app/src/main/res/drawable/ic_launcher_*.xml に手で写している。

スクリーンショットの中身は store/screenshots.json、元画像は store/raw/ に置く。
"""
import json
import shutil
import subprocess
import sys
from pathlib import Path
from urllib.parse import urlencode

STORE = Path(__file__).resolve().parent
OUT = STORE / "out"
CHROME = next(
    (c for c in ("google-chrome", "chromium", "chromium-browser") if shutil.which(c)), None
)


def shoot(page: str, fragment: str, size: tuple[int, int], dest: Path) -> None:
    subprocess.run(
        [
            CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars",
            "--allow-file-access-from-files", "--virtual-time-budget=5000",
            f"--window-size={size[0]},{size[1]}", f"--screenshot={dest}",
            f"{(STORE / page).as_uri()}" + (f"#{fragment}" if fragment else ""),
        ],
        check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    print(dest.relative_to(STORE.parent))


ICON_SVG = STORE / "phone_camera_2lens_pill.svg"


def render_icon() -> None:
    png = OUT / "icon-512.png"
    shoot(ICON_SVG.name, "", (512, 512), png)
    shutil.copyfile(png, STORE.parent / "app/src/main/ic_launcher-playstore.png")
    print("app/src/main/ic_launcher-playstore.png")
    if shutil.which("magick") is None:
        print("skip: magick が無いので docs/img/icon.webp は作りません")
        return
    webp = STORE.parent / "docs/img/icon.webp"
    subprocess.run(["magick", png, "-resize", "192x192", "-quality", "95", webp], check=True)
    print(webp.relative_to(STORE.parent))


def main() -> None:
    if CHROME is None:
        sys.exit("Chrome / Chromium が見つかりません")
    OUT.mkdir(exist_ok=True)
    only = sys.argv[1] if len(sys.argv) > 1 else None

    if only in (None, "icon"):
        render_icon()
    if only == "icon":
        return

    for lang in ("ja", "en"):
        shoot("feature-graphic.html", lang, (1024, 500), OUT / f"feature-graphic-{lang}.png")
    if only == "feature":
        return

    shots = json.loads((STORE / "screenshots.json").read_text())
    for lang, items in shots.items():
        for i, item in enumerate(items, 1):
            if not (STORE / item["img"]).is_file():
                print(f"skip: {item['img']} がありません")
                continue
            shoot("screenshot.html", urlencode({**item, "lang": lang}), (1080, 1920),
                  OUT / f"screenshot-{lang}-{i:02}.png")


if __name__ == "__main__":
    main()
