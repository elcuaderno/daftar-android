"""The launcher's and the status bar's images from the art in this folder.

The launcher's canvas is 108dp and its mask shows the middle 72dp of it, so
the full-bleed art is drawn at 62dp and its wall and its table go on to the
edges: no launcher's shape cuts the ears or shows an edge, and a round one
takes only the corners of the book.
Run with `just icons`; needs Pillow and rsvg-convert.
"""

import io
import subprocess
from pathlib import Path

from PIL import Image, ImageFilter

art = Path(__file__).parent
app, data = art.parent / "app/src/main/res", art.parent / "core/data/src/main/res"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}


def drawn(svg: str, width: int) -> Image.Image:
    png = subprocess.run(["rsvg-convert", "-w", str(width), str(art / svg)], check=True, capture_output=True).stdout
    return Image.open(io.BytesIO(png)).convert("RGBA")


icon = Image.open(art / "icon.png").convert("RGB")
# What a store or a page asks for.
icon.resize((512, 512), Image.LANCZOS).save(art / "icon-512.png", optimize=True)
side = icon.width
full = round(side * 108 / 62)
room = (full - side) // 2
canvas = Image.new("RGB", (full, full))
# The art's own edges, stretched outward, and softened so that no line of theirs shows.
strips = [
    ((0, 0, side, 1), (side, room), (room, 0)),
    ((0, side - 1, side, side), (side, full - room - side), (room, room + side)),
]
for box, size, at in strips:
    canvas.paste(icon.crop(box).resize(size), at)
canvas.paste(icon, (room, room))
canvas.paste(canvas.crop((room, 0, room + 1, full)).resize((room, full)), (0, 0))
canvas.paste(canvas.crop((room + side - 1, 0, room + side, full)).resize((full - room - side, full)), (room + side, 0))
soft = canvas.filter(ImageFilter.GaussianBlur(6))
soft.paste(icon, (room, room))

mark = drawn("status-mark.svg", 1728)
mark = mark.crop(mark.getchannel("A").getbbox())
# 22dp of the status bar's 24.
status = Image.new("RGBA", (round(max(mark.size) * 24 / 22),) * 2, (255, 255, 255, 0))
white = Image.new("RGBA", mark.size, (255, 255, 255, 255))
white.putalpha(mark.getchannel("A"))
status.paste(white, ((status.width - mark.width) // 2, (status.height - mark.height) // 2))

for density, scale in DENSITIES.items():
    pixels = round(108 * scale)
    soft.resize((pixels, pixels), Image.LANCZOS).save(app / f"mipmap-{density}/ic_launcher_foreground.png", optimize=True)
    drawn("launcher-mark.svg", pixels).save(app / f"mipmap-{density}/ic_launcher_monochrome.png", optimize=True)
    pixels = round(24 * scale)
    status.resize((pixels, pixels), Image.LANCZOS).save(data / f"drawable-{density}/ic_stat_daftar.png", optimize=True)
print("background", "#%02X%02X%02X" % soft.getpixel((full // 2, 8)))
