#!/usr/bin/env python3
"""Renders the banner that heads a GitHub release, as a transparent PNG.

    python tools/release/banner/make_banner.py --version 2.4.20 --out banner.png
    python tools/release/banner/make_banner.py --version 2.4.21-nightly.3 --out banner.png

The version decides the look: stable or nightly. Anything else is refused.
"""
import argparse
import base64
import io
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
LOGO = HERE.parents[2] / "assets" / "Hazel.png"
TAGLINE = "Save anything. From anywhere."

FONTS = {300: "Light", 400: "Regular", 600: "SemiBold", 800: "ExtraBold"}

STABLE = {"DOT": "#7dffb2", "ORB_A": "rgba(60,145,255,.22)", "ORB_B": "rgba(70,160,255,.22)"}
NIGHTLY = {"DOT": "#ffc46b", "ORB_A": "rgba(255,170,90,.17)", "ORB_B": "rgba(150,120,255,.22)"}


def data_uri(path: Path, mime: str) -> str:
    return f"data:{mime};base64,{base64.b64encode(path.read_bytes()).decode()}"


def look(version: str) -> dict[str, str]:
    match = re.fullmatch(r"v?(\d+\.\d+\.\d+)(?:-nightly\.(\d+))?", version.strip())
    if not match:
        sys.exit(f"'{version}' is neither a stable version (2.4.20) nor a nightly (2.4.21-nightly.3).")
    number, build = match.groups()
    if build:
        return {**NIGHTLY, "VERSION": number, "LABEL": f"Nightly Build {build}"}
    return {**STABLE, "VERSION": number, "LABEL": "Stable Update"}


def build_html(version: str) -> str:
    faces = "\n".join(
        "@font-face{font-family:'Inter';font-weight:%d;src:url(%s) format('woff2')}"
        % (weight, data_uri(HERE / "fonts" / f"Inter-{name}.woff2", "font/woff2"))
        for weight, name in FONTS.items()
    )
    values = {**look(version), "FONT_FACES": faces, "TAGLINE": TAGLINE, "LOGO": data_uri(LOGO, "image/png")}
    html = (HERE / "banner.html").read_text(encoding="utf-8")
    for key, value in values.items():
        html = html.replace("{{" + key + "}}", value)
    left = re.findall(r"\{\{[A-Z_]+\}\}", html)
    if left:
        sys.exit(f"Unfilled placeholders in banner.html: {sorted(set(left))}")
    return html


def render(html: str, out: Path) -> None:
    from PIL import Image
    from playwright.sync_api import sync_playwright

    with sync_playwright() as p:
        browser = p.chromium.launch()
        page = browser.new_page(viewport={"width": 2440, "height": 1200})
        page.set_content(html, wait_until="load")
        page.evaluate("document.fonts.ready.then(() => true)")
        png = page.screenshot(omit_background=True)
        browser.close()

    image = Image.open(io.BytesIO(png)).convert("RGBA")
    image = image.crop(image.getchannel("A").getbbox())
    out.parent.mkdir(parents=True, exist_ok=True)
    image.save(out, optimize=True)
    print(f"Wrote {out} ({image.width}x{image.height})")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--version", required=True)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    render(build_html(args.version), args.out)


if __name__ == "__main__":
    main()
