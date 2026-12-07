#!/usr/bin/env python3
"""Put an approved render next to the screen we built, in one image.

The rule from the user: a screen is not done until the approved render and the
built screen are in one picture and the difference has been seen. This makes
that picture.

    python3 tools/side_by_side.py approved.jpg built.png out.png
    python3 tools/side_by_side.py a.jpg b.png out.png --stack      # top/bottom
    python3 tools/side_by_side.py a.jpg b.png out.png --label "المعتمد" "البناء"

Both images are scaled to the same width (the narrower one's), and a thin gold
rule separates them so the seam is obvious.
"""
import sys

from PIL import Image, ImageDraw

GOLD = (238, 186, 76)
GAP = 8


def load(path, width):
    im = Image.open(path).convert("RGB")
    if im.width != width:
        im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    return im


def main(argv):
    if len(argv) < 4:
        print(__doc__)
        return 2
    a, b, out = argv[1], argv[2], argv[3]
    rest = argv[4:]
    stack = "--stack" in rest
    labels = []
    if "--label" in rest:
        i = rest.index("--label")
        labels = rest[i + 1:i + 3]

    ia, ib = Image.open(a), Image.open(b)
    width = min(ia.width, ib.width)
    ia, ib = load(a, width), load(b, width)

    if stack:
        canvas = Image.new("RGB", (width, ia.height + GAP + ib.height), GOLD)
        canvas.paste(ia, (0, 0))
        canvas.paste(ib, (0, ia.height + GAP))
    else:
        canvas = Image.new("RGB", (width * 2 + GAP, max(ia.height, ib.height)), GOLD)
        canvas.paste(ia, (0, 0))
        canvas.paste(ib, (width + GAP, 0))

    if labels:
        d = ImageDraw.Draw(canvas)
        d.text((10, 10), labels[0], fill=GOLD)
        if len(labels) > 1:
            pos = (width + GAP + 10, 10) if not stack else (10, ia.height + GAP + 10)
            d.text(pos, labels[1], fill=GOLD)

    canvas.save(out)
    print(f"{out} {canvas.width}x{canvas.height}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
