"""Regenerate the native launchers and splashes from the 3D Codi artwork (Pillow)."""
import json
from pathlib import Path

from PIL import Image, ImageDraw

APP = Path(__file__).resolve().parents[1]
STATIC = APP.parents[1] / "src/main/resources/static"
GREEN = "#CFF1E4"
# The launcher shows Codi 66/48 of the icon edge, shifted up-left so the face fills it.
ICON_SCALE = 66 / 48
ICON_OFFSET = (-9 / 48, -4.5 / 48)
SIZE = 1024
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
LANCZOS = Image.Resampling.LANCZOS


def place(canvas, art, height, center):
    scaled = art.resize((round(height * art.width / art.height), height), LANCZOS)
    canvas.alpha_composite(scaled, (round(center[0] - scaled.width / 2),
                                    round(center[1] - height / 2)))


def icon_layers(art):
    """Codi fills the icon and bleeds past its edges; no badge."""
    layer = Image.new("RGBA", (SIZE, SIZE))
    edge = round(ICON_SCALE * SIZE)
    layer.alpha_composite(art.resize((edge, edge), LANCZOS).crop(
        (-round(ICON_OFFSET[0] * SIZE), -round(ICON_OFFSET[1] * SIZE),
         -round(ICON_OFFSET[0] * SIZE) + SIZE, -round(ICON_OFFSET[1] * SIZE) + SIZE)))
    return layer


def generate(art, res, assets):
    foreground = icon_layers(art)
    mascot = art.crop(art.getchannel("A").getbbox())
    square = Image.new("RGB", foreground.size, GREEN)
    square.paste(foreground, mask=foreground.getchannel("A"))
    circle = Image.new("L", square.size)
    ImageDraw.Draw(circle).ellipse((0, 0, SIZE - 1, SIZE - 1), fill=255)
    rounded = square.convert("RGBA")
    rounded.putalpha(circle)
    for density, scale in DENSITIES.items():
        folder = res / f"mipmap-{density}"
        edge = round(48 * scale)
        square.resize((edge, edge), LANCZOS).save(folder / "ic_launcher.png")
        rounded.resize((edge, edge), LANCZOS).save(folder / "ic_launcher_round.png")
        edge = round(108 * scale)
        adaptive = Image.new("RGBA", (edge, edge))
        place(adaptive, foreground, round(72 * scale), (edge / 2, edge / 2))
        adaptive.save(folder / "ic_launcher_foreground.png")

    square.save(assets / "AppIcon.appiconset/AppIcon-512@2x.png")
    # Android 12+ masks the center of a 288dp drawable. Keep the mascot at 128dp.
    splash = Image.new("RGBA", (864, 864))
    place(splash, mascot, 384, (432, 432))
    folder = res / "drawable-xxhdpi"
    folder.mkdir(exist_ok=True)
    splash.save(folder / "codi_splash.png")
    folder = assets / "Splash.imageset"
    for entry in json.loads((folder / "Contents.json").read_text())["images"]:
        scale = int(entry["scale"].removesuffix("x"))
        edge = 160 * scale
        splash = Image.new("RGBA", (edge, edge), GREEN)
        place(splash, mascot, 128 * scale, (edge / 2, edge / 2))
        splash.convert("RGB").save(folder / entry["filename"])


if __name__ == "__main__":
    with Image.open(STATIC / "img/agents/codi/codi_3d.webp") as source:
        generate(source.convert("RGBA"), APP / "android/app/src/main/res",
                 APP / "ios/App/App/Assets.xcassets")
