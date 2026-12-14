"""Mask and layout checks for the artwork generator (Python/Pillow)."""
import filecmp
import runpy
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

APP = Path(__file__).resolve().parents[1]
generator = runpy.run_path(str(APP / 'scripts/generate-assets.py'))


class AssetsTest(unittest.TestCase):
    def test_given_mascot_when_placed_then_keep_ratio_and_requested_center(self):
        layer = Image.new("RGBA", (100, 100))
        generator["place"](layer, Image.new("RGBA", (12, 8), "black"), 20, (47, 53))
        self.assertEqual(layer.getbbox(), (32, 43, 62, 63))

    def test_given_full_canvas_art_when_composed_then_codi_bleeds_past_every_edge_without_badge(self):
        # given: art that is opaque blue everywhere
        art = Image.new("RGBA", (200, 200), (0, 0, 255, 255))
        # when: composing the launcher layer
        layer = generator["icon_layers"](art)
        # then: Codi is enlarged past the icon edges and no white badge is drawn
        for point in [(0, 0), (1023, 0), (0, 1023), (1023, 1023), (763, 763)]:
            self.assertEqual(layer.getpixel(point), (0, 0, 255, 255))

    def test_given_generated_foreground_when_masked_then_art_stays_inside_visible_72dp_area(self):
        # given: the committed xxxhdpi adaptive foreground (108dp canvas)
        res = APP / 'android/app/src/main/res/mipmap-xxxhdpi'
        with Image.open(res / 'ic_launcher_foreground.png') as image:
            alpha = image.getchannel("A")
        self.assertEqual(alpha.size, (432, 432))
        # when: masking with the 72dp area every launcher mask fits inside
        mask = Image.new("L", alpha.size)
        ImageDraw.Draw(mask).rectangle((72, 72, 359, 359), fill=255)
        # then: nothing is drawn outside it, and the face fills the centre
        # Lanczos filtering can leave a one-level alpha fringe outside the artwork.
        self.assertLessEqual(ImageChops.subtract(alpha, mask).getextrema()[1], 1)
        self.assertEqual(alpha.getpixel((216, 216)), 255)

    def test_given_repo_sources_when_regenerated_then_match_all_committed_pngs(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            app = root / "mobile/codi"
            script = Path("scripts/generate-assets.py")
            (app / "scripts").mkdir(parents=True)
            shutil.copy(APP / script, app / script)
            for source in ["img/agents/codi/codi_3d.webp"]:
                relative = Path("src/main/resources/static") / source
                (root / relative).parent.mkdir(parents=True, exist_ok=True)
                shutil.copy(APP.parents[1] / relative, root / relative)
            res = Path("android/app/src/main/res")
            assets = Path("ios/App/App/Assets.xcassets")
            for target in [*(res / f"mipmap-{d}" for d in generator["DENSITIES"]),
                           assets / "AppIcon.appiconset", assets / "Splash.imageset"]:
                (app / target).mkdir(parents=True)
            catalog = assets / "Splash.imageset/Contents.json"
            shutil.copy(APP / catalog, app / catalog)
            subprocess.run([sys.executable, app / script], check=True)
            generated = list(app.rglob("*.png"))
            self.assertEqual(len(generated), 20)
            for path in generated:
                with self.subTest(asset=path.name):
                    self.assertTrue(filecmp.cmp(path, APP / path.relative_to(app), shallow=False))


if __name__ == "__main__":
    unittest.main()
