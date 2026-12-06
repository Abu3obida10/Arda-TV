#!/usr/bin/env python3
"""Draw the launcher's own icon and TV banner from the approved palette.

The two files the TV shows before the app is open - the tile icon and the 320x180 banner - used to be hand-written
vectors: a white M on flat blue, with the app's own name written differently inside the app. This draws them from the
same palette and the same Kufi face the home uses, at every density, from one master per asset.

    python3 tools/make_launcher_assets.py

Writes into app/src/main/res/{mipmap,drawable}-<density>/. Needs Pillow with Raqm (Arabic shaping) - Pillow's wheels
carry it; a build without it draws unshaped, disconnected letters, so the script refuses to run.

The banner is a lockup, not a picture of text: the mark on the right because Arabic reads right to left, the wordmark
to its left, the pair centred. The script prints the ink box and the margins it used, so "nothing clips" is a number
and not an opinion: the wordmark occupies 645 of the 1280 master's width with 91 units of air on either side.
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont, ImageFilter, features

if not features.check("raqm"):
    sys.exit("Pillow was built without Raqm: Arabic would be drawn with disconnected letters. Refusing to draw.")
import math, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
OUT = os.path.join(ROOT, "app", "build", "launcher-assets")
os.makedirs(OUT, exist_ok=True)

ROYAL600 = (0x1A, 0x31, 0x80)
ROYAL700 = (0x12, 0x23, 0x5E)
INK900 = (0x05, 0x09, 0x1A)
GOLD400 = (0xF0, 0xC8, 0x60)
GOLD300 = (0xF7, 0xD8, 0x8A)
GOLD600 = (0xC4, 0x92, 0x2E)
PAPER = (0xF4, 0xF7, 0xFF)

FONT = os.path.join(ROOT, "design-kit", "src", "main", "assets", "fonts", "kufi_v.ttf")


def gradient(size, c1, c2, c3=None, angle=115):
    w, h = size
    base = Image.new("RGB", (w, h))
    px = base.load()
    a = math.radians(angle)
    dx, dy = math.cos(a), math.sin(a)
    span = abs(dx) * w + abs(dy) * h
    for y in range(h):
        row = []
        for x in range(w):
            t = ((x * dx) + (y * dy)) / span
            t = min(max(t, 0.0), 1.0)
            if c3 is None or t <= 0.5:
                u = t * 2 if c3 is not None else t
                row.append(tuple(int(c1[i] + (c2[i] - c1[i]) * u) for i in range(3)))
            else:
                u = (t - 0.5) * 2
                row.append(tuple(int(c2[i] + (c3[i] - c2[i]) * u) for i in range(3)))
        for x, c in enumerate(row):
            px[x, y] = c
    return base


def glow(size, center, radius, color, strength=90):
    w, h = size
    layer = Image.new("L", (w, h), 0)
    d = ImageDraw.Draw(layer)
    cx, cy = center
    steps = 26
    for i in range(steps, 0, -1):
        r = radius * i / steps
        a = int(strength * (1 - i / steps) ** 1.7)
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=a)
    layer = layer.filter(ImageFilter.GaussianBlur(radius / 12))
    tint = Image.new("RGB", (w, h), color)
    return layer, tint


def gold_gradient(size):
    w, h = size
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        t = y / max(h - 1, 1)
        c = tuple(int(GOLD300[i] + (GOLD600[i] - GOLD300[i]) * t) for i in range(3))
        for x in range(w):
            px[x, y] = c
    return img


def meem_mask(size, font_px):
    w, h = size
    m = Image.new("L", (w, h), 0)
    d = ImageDraw.Draw(m)
    f = ImageFont.truetype(FONT, font_px, layout_engine=ImageFont.Layout.RAQM)
    box = d.textbbox((0, 0), "م", font=f, direction="rtl", language="ar")
    tw, th = box[2] - box[0], box[3] - box[1]
    d.text((w / 2 - tw / 2 - box[0], h / 2 - th / 2 - box[1]), "م",
           font=f, fill=255, direction="rtl", language="ar")
    return m


def make_icon(master=512):
    img = gradient((master, master), ROYAL600, ROYAL700, INK900, angle=125).convert("RGBA")
    layer, tint = glow((master, master), (master * 0.5, master * 0.52), master * 0.42, GOLD400, 70)
    img = Image.composite(tint, img, layer.point(lambda v: int(v * 0.55)))

    ring = Image.new("RGBA", (master, master), (0, 0, 0, 0))
    d = ImageDraw.Draw(ring)
    inset = int(master * 0.135)
    d.arc([inset, inset, master - inset, master - inset], start=-60, end=300,
          fill=GOLD400 + (235,), width=max(3, int(master * 0.022)))
    img = Image.alpha_composite(img, ring.filter(ImageFilter.GaussianBlur(master * 0.004)))

    mask = meem_mask((master, master), int(master * 0.46))
    shadow = mask.filter(ImageFilter.GaussianBlur(master * 0.02)).point(lambda v: int(v * 0.6))
    sh = Image.new("RGBA", (master, master), (0, 0, 0, 255))
    sh.putalpha(shadow)
    img = Image.alpha_composite(img, sh)
    gold = gold_gradient((master, master)).convert("RGBA")
    gold.putalpha(mask)
    img = Image.alpha_composite(img, gold)
    return img


def make_banner(master=(1280, 720)):
    w, h = master
    img = gradient((w, h), ROYAL600, ROYAL700, INK900, angle=108).convert("RGBA")
    layer, tint = glow((w, h), (w * 0.80, h * 0.30), w * 0.45, GOLD400, 66)
    img = Image.composite(tint, img, layer.point(lambda v: int(v * 0.5)))

    d = ImageDraw.Draw(img)
    # One lockup, centred: the mark on the right because Arabic reads right to left, the name to its left.
    ring_r = int(h * 0.27)
    tf = ImageFont.truetype(FONT, int(h * 0.23), layout_engine=ImageFont.Layout.RAQM)
    tb = d.textbbox((0, 0), "مدريد TV", font=tf, direction="rtl", language="ar")
    tw = tb[2] - tb[0]
    gap = int(w * 0.05)
    group = tw + gap + ring_r * 2
    left = (w - group) // 2
    cx, cy = left + group - ring_r, int(h * 0.5)
    ring = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    rd = ImageDraw.Draw(ring)
    rd.arc([cx - ring_r, cy - ring_r, cx + ring_r, cy + ring_r], start=-60, end=300,
           fill=GOLD400 + (240,), width=max(3, int(h * 0.013)))
    img = Image.alpha_composite(img, ring.filter(ImageFilter.GaussianBlur(1.2)))

    mask = Image.new("L", (w, h), 0)
    md = ImageDraw.Draw(mask)
    f = ImageFont.truetype(FONT, int(h * 0.34), layout_engine=ImageFont.Layout.RAQM)
    b = md.textbbox((0, 0), "م", font=f, direction="rtl", language="ar")
    md.text((cx - (b[2] - b[0]) / 2 - b[0], cy - (b[3] - b[1]) / 2 - b[1]), "م",
            font=f, fill=255, direction="rtl", language="ar")
    gold = gold_gradient((w, h)).convert("RGBA")
    gold.putalpha(mask)
    img = Image.alpha_composite(img, gold)

    d = ImageDraw.Draw(img)
    text = "مدريد TV"
    th = tb[3] - tb[1]
    right_edge = cx - ring_r - gap
    tx = right_edge - tw - tb[0]
    ty = cy - th / 2 - tb[1]
    d.text((tx, ty), text, font=tf, fill=PAPER, direction="rtl", language="ar")
    print("banner ink w", tw, "group", group, "margins", tx + tb[0], w - (cx + ring_r))
    return img


icon = make_icon()
banner = make_banner()

for name, img, folder, sizes in [
    ("ic_launcher", icon, "mipmap", {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}),
    ("tv_banner", banner, "drawable", {"mdpi": (160, 90), "hdpi": (240, 135), "xhdpi": (320, 180), "xxhdpi": (480, 270)}),
]:
    for dens, size in sizes.items():
        s = (size, size) if isinstance(size, int) else size
        target = os.path.join(RES, f"{folder}-{dens}")
        os.makedirs(target, exist_ok=True)
        img.resize(s, Image.LANCZOS).save(os.path.join(target, f"{name}.png"))
    img.save(f"{OUT}/{name}-master.png")
    print(name, "written at", len(sizes), "densities", img.size)
