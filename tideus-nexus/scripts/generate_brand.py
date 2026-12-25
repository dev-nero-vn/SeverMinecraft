from __future__ import annotations

import math
import os
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

SIZE = 1024
random.seed(260125)


def load_font(size: int, bold: bool = False):
    candidates = [
        r"C:\Windows\Fonts\segoeuib.ttf" if bold else r"C:\Windows\Fonts\segoeui.ttf",
        r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\arial.ttf",
    ]
    for candidate in candidates:
        if os.path.exists(candidate):
            return ImageFont.truetype(candidate, size)
    return ImageFont.load_default()


def make_icon() -> Image.Image:
    image = Image.new("RGBA", (SIZE, SIZE), (5, 8, 20, 255))
    pixels = image.load()
    for y in range(SIZE):
        for x in range(SIZE):
            dx = (x - SIZE * 0.55) / SIZE
            dy = (y - SIZE * 0.42) / SIZE
            glow = max(0.0, 1.0 - math.sqrt(dx * dx * 1.6 + dy * dy) * 2.2)
            pixels[x, y] = (
                int(6 + 14 * glow),
                int(9 + 18 * glow),
                int(23 + 40 * glow),
                255,
            )

    draw = ImageDraw.Draw(image, "RGBA")
    draw.rounded_rectangle((28, 28, 996, 996), radius=220, outline=(61, 94, 150, 190), width=8)

    for _ in range(120):
        x = random.randint(70, 954)
        y = random.randint(70, 954)
        r = random.choice([2, 2, 3, 4])
        alpha = random.randint(70, 190)
        draw.ellipse((x-r, y-r, x+r, y+r), fill=(194, 220, 255, alpha))

    # Orbital halo
    orbit = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    od = ImageDraw.Draw(orbit, "RGBA")
    od.ellipse((115, 305, 910, 730), outline=(68, 205, 255, 230), width=30)
    od.arc((115, 305, 910, 730), start=190, end=345, fill=(191, 112, 255, 255), width=34)
    orbit = orbit.rotate(-27, resample=Image.Resampling.BICUBIC, center=(SIZE//2, SIZE//2))
    image.alpha_composite(orbit)

    draw = ImageDraw.Draw(image, "RGBA")
    # Core tile and inner glass face
    draw.rounded_rectangle((276, 276, 748, 748), radius=112, fill=(14, 25, 54, 255), outline=(92, 214, 255, 255), width=22)
    draw.rounded_rectangle((316, 316, 708, 708), radius=82, fill=(7, 13, 31, 255), outline=(117, 136, 255, 180), width=7)

    # Chip pins
    for offset in (365, 463, 561, 659):
        draw.line((offset, 220, offset, 274), fill=(89, 219, 255, 235), width=18)
        draw.line((offset, 750, offset, 804), fill=(89, 219, 255, 235), width=18)
        draw.line((220, offset, 274, offset), fill=(89, 219, 255, 235), width=18)
        draw.line((750, offset, 804, offset), fill=(89, 219, 255, 235), width=18)

    # Tideus "T" core
    draw.rounded_rectangle((382, 405, 642, 469), radius=20, fill=(230, 250, 255, 255))
    draw.rounded_rectangle((480, 445, 544, 638), radius=18, fill=(230, 250, 255, 255))
    draw.rounded_rectangle((440, 344, 584, 369), radius=12, fill=(154, 131, 255, 255))

    # Orbit nodes
    draw.ellipse((811, 228, 877, 294), fill=(100, 229, 255, 255), outline=(221, 250, 255, 230), width=8)
    draw.ellipse((138, 710, 190, 762), fill=(174, 127, 255, 255), outline=(235, 222, 255, 210), width=6)
    return image


def main():
    out = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    out.mkdir(parents=True, exist_ok=True)
    master = make_icon()
    sizes = [16, 24, 32, 48, 64, 128, 256, 512, 1024]
    for size in sizes:
        master.resize((size, size), Image.Resampling.LANCZOS).save(out / f"icon-{size}.png", optimize=True)
    master.save(out / "icon.ico", format="ICO", sizes=[(16,16), (24,24), (32,32), (48,48), (64,64), (128,128), (256,256)])

    wordmark = Image.new("RGBA", (1100, 260), (0, 0, 0, 0))
    small = master.resize((210, 210), Image.Resampling.LANCZOS)
    wordmark.alpha_composite(small, (0, 25))
    wd = ImageDraw.Draw(wordmark, "RGBA")
    wd.text((245, 48), "TIDEUS NEXUS", font=load_font(82, True), fill=(239, 248, 255, 255))
    wd.text((252, 145), "VIRTUAL PC WORKSPACE", font=load_font(31, True), fill=(104, 213, 255, 255))
    wordmark.save(out / "wordmark.png", optimize=True)


if __name__ == "__main__":
    main()
