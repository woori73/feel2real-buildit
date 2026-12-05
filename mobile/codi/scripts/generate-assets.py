"""Regenerate the two native launchers from F2R artwork (Pillow + Inkscape)."""
from io import BytesIO
import json
from pathlib import Path
import subprocess

from PIL import Image, ImageDraw, ImageFilter

APP = Path(__file__).resolve().parents[1]
STATIC = APP.parents[1] / "src/main/resources/static"
GREEN = "#E8F6EE"
SIZE = 1024
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
LANCZOS = Image.Resampling.LANCZOS


def place(canvas, art, height, center):
    scaled = art.resize((round(height * art.width / art.height), height), LANCZOS)
    canvas.alpha_composite(scaled, (round(center[0] - scaled.width / 2),
                                    round(center[1] - height / 2)))


def icon_layers(mascot, symbol):
    layer = Image.new("RGBA", (SIZE, SIZE))
    place(layer, mascot, round(.74 * SIZE), (.47 * SIZE, .53 * SIZE))

    diameter = round(.25 * SIZE)
    left = round(.62 * SIZE)
    white = Image.new("L", layer.size)
    ImageDraw.Draw(white).ellipse((left, left, left + diameter - 1, left + diameter - 1), fill=255)
    shadow = Image.new("RGBA", layer.size)
    shadow.putalpha(white.filter(ImageFilter.GaussianBlur(.01 * SIZE)).point(lambda a: round(.27 * a)))
    layer.alpha_composite(shadow, (0, round(.008 * SIZE)))
    layer.paste("white", mask=white)
    center = left + diameter / 2
    place(layer, symbol, round(.60 * diameter), (center, center))
    return layer


def generate(mascot, symbol, res, assets):
    foreground = icon_layers(mascot, symbol)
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
    with Image.open(STATIC / "img/agents/codi/result.webp") as source:
        mascot = source.convert("RGBA")
        mascot = mascot.crop(mascot.getchannel("A").getbbox())
    png = subprocess.check_output(["inkscape", str(STATIC / "favicon.svg"),
                                   "--export-type=png", "--export-area-drawing",
                                   "--export-height=512", "--export-filename=-"])
    with Image.open(BytesIO(png)) as symbol:
        generate(mascot, symbol.convert("RGBA"), APP / "android/app/src/main/res",
                 APP / "ios/App/App/Assets.xcassets")
