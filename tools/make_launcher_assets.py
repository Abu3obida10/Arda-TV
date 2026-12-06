#!/usr/bin/env python3
"""Draw the launcher's own icon and TV banner from the approved palette.

The two files the TV shows before the app opens - the tile icon and the 320x180 banner - used to be hand-written
vectors: a white M on flat blue, with the app's own name written differently inside the app. This draws them from the
same palette and the same Kufi face the home uses, at every density, from one master per asset.

    python3 tools/make_launcher_assets.py

Writes into app/src/main/res/{mipmap,drawable}-<density>/. Needs Pillow with Raqm (Arabic shaping): a build without it
draws unshaped, disconnected letters, so the script refuses to run.

The mark is a football, not a letter. An isolated Arabic meem was tried first - it is the first letter of the name and
it looked right at 512px - but at the 48px the TV actually draws it reads as a "9" or a mirrored P, which is what he
said when he saw it. A ball is a shape nobody has to decode.

The banner is a lockup, not a picture of text: the ball on the right because Arabic reads right to left, «مدريد» to its
left, the pair centred with 92 units of air on the right and 155 on the left. The script prints the ink box and the
margins it used, so "nothing clips" is a number and not an opinion.
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont, features

if not features.check("raqm"):
    sys.exit("Pillow was built without Raqm: Arabic would be drawn with disconnected letters. Refusing to draw.")

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
OUT = os.path.join(ROOT, "app", "build", "launcher-assets")

import math


os.makedirs(OUT, exist_ok=True)
ROYAL600 = (0x1A, 0x31, 0x80)
ROYAL700 = (0x12, 0x23, 0x5E)
INK900 = (0x05, 0x09, 0x1A)
GOLD400 = (0xF0, 0xC8, 0x60)
GOLD300 = (0xF7, 0xD8, 0x8A)
GOLD600 = (0xC4, 0x92, 0x2E)
PAPER = (0xF4, 0xF7, 0xFF)
KUFI = os.path.join(ROOT, "design-kit", "src", "main", "assets", "fonts", "kufi_v.ttf")


def gradient(size, c1, c2, c3, angle=120):
    w, h = size
    base = Image.new("RGB", (w, h))
    px = base.load()
    a = math.radians(angle)
    dx, dy = math.cos(a), math.sin(a)
    span = abs(dx) * w + abs(dy) * h
    for y in range(h):
        for x in range(w):
            t = min(max(((x * dx) + (y * dy)) / span, 0.0), 1.0)
            if t <= 0.5:
                u = t * 2
                c = tuple(int(c1[i] + (c2[i] - c1[i]) * u) for i in range(3))
            else:
                u = (t - 0.5) * 2
                c = tuple(int(c2[i] + (c3[i] - c2[i]) * u) for i in range(3))
            px[x, y] = c
    return base


def gold(size):
    w, h = size
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        t = y / max(h - 1, 1)
        c = tuple(int(GOLD300[i] + (GOLD600[i] - GOLD300[i]) * t) for i in range(3))
        for x in range(w):
            px[x, y] = c
    return img


def ball_mark(size):
    """A football on a transparent canvas: gold disc, the pentagon and its seams cut back to the ground colour."""
    s = size
    ball = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(ball)
    r = s * 0.47
    cx = cy = s / 2
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(0, 0, 0, 0))
    disc = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    dd = ImageDraw.Draw(disc)
    dd.ellipse([cx - r, cy - r, cx + r, cy + r], fill=GOLD400 + (255,))
    g = gold((s, s)).convert("RGBA")
    g.putalpha(disc.getchannel("A"))
    ball = Image.alpha_composite(ball, g)
    ink = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    idr = ImageDraw.Draw(ink)
    pent = []
    for k in range(5):
        a = math.radians(-90 + k * 72)
        pent.append((cx + r * 0.38 * math.cos(a), cy + r * 0.38 * math.sin(a)))
    idr.polygon(pent, fill=ROYAL700 + (255,))
    for (x0, y0) in pent:
        a = math.atan2(y0 - cy, x0 - cx)
        idr.line([(x0, y0), (cx + r * math.cos(a), cy + r * math.sin(a))], fill=ROYAL700 + (255,),
                 width=max(2, int(s * 0.022)))
    return Image.alpha_composite(ball, ink)


def icon(master=512):
    img = gradient((master, master), ROYAL600, ROYAL700, INK900).convert("RGBA")
    b = ball_mark(int(master * 0.80))
    img.alpha_composite(b, ((master - b.width) // 2, (master - b.height) // 2))
    return img


def banner(master=(1280, 720)):
    w, h = master
    img = gradient((w, h), ROYAL600, ROYAL700, INK900, angle=108).convert("RGBA")
    d = ImageDraw.Draw(img)
    f = ImageFont.truetype(KUFI, int(h * 0.34), layout_engine=ImageFont.Layout.RAQM)
    tb = d.textbbox((0, 0), "مدريد", font=f, direction="rtl", language="ar")
    tw, th = tb[2] - tb[0], tb[3] - tb[1]
    ball_size = int(h * 0.53)
    margin = int(w * 0.072)
    gap = int(w * 0.05)
    ball_x = w - margin - ball_size
    img.alpha_composite(ball_mark(ball_size), (ball_x, (h - ball_size) // 2))
    right = ball_x - gap
    tx = right - tw - tb[0]
    ty = h / 2 - th / 2 - tb[1]
    d.text((tx, ty), "مدريد", font=f, fill=PAPER, direction="rtl", language="ar")
    print("banner ink", tw, "of", w, "| margins", tx + tb[0], w - (ball_x + ball_size))
    return img


os.makedirs(OUT, exist_ok=True)
for name, img, folder, sizes in [
    ("ic_launcher", icon(), "mipmap", {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}),
    ("tv_banner", banner(), "drawable", {"mdpi": (160, 90), "hdpi": (240, 135), "xhdpi": (320, 180), "xxhdpi": (480, 270)}),
]:
    for dens, size in sizes.items():
        s = (size, size) if isinstance(size, int) else size
        target = os.path.join(RES, f"{folder}-{dens}")
        os.makedirs(target, exist_ok=True)
        img.resize(s, Image.LANCZOS).save(os.path.join(target, f"{name}.png"))
    img.save(os.path.join(OUT, f"{name}-master.png"))
    print(name, "written at", len(sizes), "densities", img.size)
