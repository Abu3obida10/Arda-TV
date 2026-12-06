#!/usr/bin/env python3
"""Design diff: render the TV home against the approved reference and report
every measured difference. Empty report = the screen matches.

Usage: python3 tools/design_diff.py [--render PATH] [--ref PATH]

It measures structure, not intentions: the page colour, the vertical bands
(each block of content separated by background), and the horizontal extent of
each band. Any band whose top, bottom or edges differ by more than the
tolerance is printed as a numbered difference.
"""
import argparse
import sys

from PIL import Image

TOL_PX = 2
TOL_RGB = 3


def page_colour(im):
    w, h = im.size
    # background: sample points that sit in empty space on both screens
    pts = [(4, 4), (w - 5, 4), (4, 130), (w - 5, 130), (4, 520), (w - 5, 520)]
    cols = [im.getpixel(p) for p in pts]
    return tuple(sorted(c[i] for c in cols)[len(cols) // 2] for i in range(3))


def row_bands(im, page, min_rows=4):
    w, h = im.size
    filled = []
    for y in range(h):
        n = 0
        for x in range(0, w, 4):
            p = im.getpixel((x, y))
            if sum(abs(p[i] - page[i]) for i in range(3)) > 26:
                n += 1
        filled.append(n > 10)
    bands = []
    start = None
    for y, f in enumerate(filled):
        if f and start is None:
            start = y
        elif not f and start is not None:
            if y - start >= min_rows:
                bands.append((start, y - 1))
            start = None
    if start is not None:
        bands.append((start, h - 1))
    return bands


def band_extent(im, page, band):
    w = im.size[0]
    y = (band[0] + band[1]) // 2
    xs = [x for x in range(w) if sum(abs(im.getpixel((x, y))[i] - page[i]) for i in range(3)) > 26]
    return (xs[0], xs[-1]) if xs else (None, None)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--render', default='launcher/build/screenshots/tv-1920-home.png')
    ap.add_argument('--ref', default='/downloads/image-f3d0b3e9.jpg')
    a = ap.parse_args()

    ref = Image.open(a.ref).convert('RGB')
    new = Image.open(a.render).convert('RGB')
    diffs = []

    if ref.size != new.size:
        diffs.append('size: ref %s vs render %s' % (ref.size, new.size))

    pr, pn = page_colour(ref), page_colour(new)
    if any(abs(pr[i] - pn[i]) > TOL_RGB for i in range(3)):
        diffs.append('page colour: ref %s vs render %s' % (pr, pn))

    br = row_bands(ref, pr)
    bn = row_bands(new, pn)
    if len(br) != len(bn):
        diffs.append('bands: ref has %d, render has %d' % (len(br), len(bn)))
    for i in range(min(len(br), len(bn))):
        r, n = br[i], bn[i]
        if abs(r[0] - n[0]) > TOL_PX or abs(r[1] - n[1]) > TOL_PX:
            diffs.append('band %d vertical: ref y%d..%d (%d tall) vs render y%d..%d (%d tall)'
                         % (i + 1, r[0], r[1], r[1] - r[0] + 1, n[0], n[1], n[1] - n[0] + 1))
        er, en = band_extent(ref, pr, r), band_extent(new, pn, n)
        if er[0] is not None and en[0] is not None:
            if abs(er[0] - en[0]) > TOL_PX or abs(er[1] - en[1]) > TOL_PX:
                diffs.append('band %d horizontal: ref x%d..%d vs render x%d..%d'
                             % (i + 1, er[0], er[1], en[0], en[1]))

    if diffs:
        print('%d difference(s):' % len(diffs))
        for i, d in enumerate(diffs, 1):
            print(' %d) %s' % (i, d))
        return 1
    print('no differences')
    return 0


if __name__ == '__main__':
    sys.exit(main())
