#!/usr/bin/env python3
"""Genera iconos PNG de reserva (squircle degradado + núcleo JARVIS) por densidad."""
import math
import os
from PIL import Image, ImageDraw

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "res")
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
C1 = (43, 75, 255)      # azul
C2 = (123, 47, 247)     # violeta
C3 = (232, 179, 61)     # dorado


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def make(size):
    scale = 4
    s = size * scale
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    px = img.load()
    for y in range(s):
        for x in range(s):
            t = (x + y) / (2 * s)
            color = lerp(C1, C2, t * 2) if t < 0.5 else lerp(C2, C3, (t - 0.5) * 2)
            px[x, y] = color + (255,)
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, s - 1, s - 1], radius=int(s * 0.28), fill=255)
    img.putalpha(mask)
    d = ImageDraw.Draw(img)
    cx = cy = s / 2
    d.ellipse([cx - s * 0.27, cy - s * 0.27, cx + s * 0.27, cy + s * 0.27],
              outline=(255, 255, 255, 255), width=max(2, int(s * 0.055)))
    d.ellipse([cx - s * 0.09, cy - s * 0.09, cx + s * 0.09, cy + s * 0.09],
              fill=(255, 255, 255, 255))
    for angle in (45, 135, 225, 315):
        a = math.radians(angle)
        x1, y1 = cx + math.cos(a) * s * 0.33, cy + math.sin(a) * s * 0.33
        x2, y2 = cx + math.cos(a) * s * 0.40, cy + math.sin(a) * s * 0.40
        d.line([x1, y1, x2, y2], fill=(255, 255, 255, 230), width=max(2, int(s * 0.04)))
    return img.resize((size, size), Image.LANCZOS)


for density, size in SIZES.items():
    folder = os.path.join(BASE, "mipmap-" + density)
    os.makedirs(folder, exist_ok=True)
    make(size).save(os.path.join(folder, "ic_launcher.png"))
    print("icono", density, size)
