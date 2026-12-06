#!/usr/bin/env python3
"""Design diff: compare the rendered TV home with the approved reference,
region by region, using the boxes recorded in design/tokens.json.

Usage: python3 tools/design_diff.py [--render PATH] [--ref PATH] [--json]

Each region is measured in both images: its edges (where the surface starts and
ends against the page), its mean colour, and the share of pixels that differ by
more than 30 levels. A region whose edges differ by more than TOL_PX, whose mean
colour differs by more than TOL_MEAN, or whose differing-pixel share is above
TOL_SHARE is printed as a numbered difference. An empty report means the screen
matches the approved reference at 1920x1080.
"""
import argparse
import json
import os
import sys

from PIL import Image

TOL_PX = 3
TOL_MEAN = 6
TOL_SHARE = 12.0

TOKENS = os.path.join(os.path.dirname(__file__), '..', 'design', 'tokens.json')


def page_colour(im):
    w = im.size[0]
    pts = [(4, 130), (w - 5, 130), (4, 520), (w - 5, 520)]
    cols = [im.getpixel(p) for p in pts]
    return tuple(sorted(c[i] for c in cols)[len(cols) // 2] for i in range(3))


def edges(im, page, box):
    """Content edges inside a search window around the expected box."""
    x0, x1, y0, y1 = box
    w, h = im.size

    def filled(x, y):
        p = im.getpixel((x, y))
        return sum(abs(p[i] - page[i]) for i in range(3)) > 26

    xs = [x for x in range(max(0, x0 - 12), min(w, x1 + 12)) if filled(x, (y0 + y1) // 2)]
    ys = [y for y in range(max(0, y0 - 12), min(h, y1 + 12)) if filled((x0 + x1) // 2, y)]
    return (xs[0] if xs else None, xs[-1] if xs else None,
            ys[0] if ys else None, ys[-1] if ys else None)


def stats(im, box):
    x0, x1, y0, y1 = box
    px = im.crop((x0, y0, x1, y1))
    px = px.convert('RGB')
    data = list(px.getdata())
    n = len(data)
    mean = tuple(sum(p[i] for p in data) / n for i in range(3))
    return mean, data


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--render', default='launcher/build/screenshots/tv-1920-home.png')
    ap.add_argument('--ref', default='/downloads/image-f3d0b3e9.jpg')
    ap.add_argument('--json', action='store_true')
    a = ap.parse_args()

    tokens = json.load(open(TOKENS))
    g = tokens['geometry']
    page_x = g['page_margin_x']
    regions = [
        ('header', (page_x, 1920 - page_x, g['header']['top_y'], g['header']['block_bottom_y'])),
        ('cards', (page_x, 1920 - page_x, g['cards']['top_y'], g['cards']['bottom_y'])),
        ('weather', (g['weather_prayer_row']['weather_x'][0], g['weather_prayer_row']['weather_x'][1],
                     g['weather_prayer_row']['top_y'], g['weather_prayer_row']['top_y'] + g['weather_prayer_row']['height'])),
        ('prayer', (g['weather_prayer_row']['prayer_x'][0], g['weather_prayer_row']['prayer_x'][1],
                    g['weather_prayer_row']['top_y'], g['weather_prayer_row']['top_y'] + g['weather_prayer_row']['height'])),
        ('apps', (page_x, 1920 - page_x, g['app_row']['top_y'], g['app_row']['top_y'] + g['app_row']['cell_height'])),
        ('ticker', (page_x, 1920 - page_x, g['ticker']['top_y'], g['ticker']['top_y'] + g['ticker']['height'])),
    ]

    ref = Image.open(a.ref).convert('RGB')
    new = Image.open(a.render).convert('RGB')
    pr, pn = page_colour(ref), page_colour(new)
    out = {'page': {'ref': pr, 'render': pn}, 'regions': [], 'differences': []}

    for name, box in regions:
        er, en = edges(ref, pr, box), edges(new, pn, box)
        mr, dr = stats(ref, box)
        mn, dn = stats(new, box)
        share = 100.0 * sum(1 for i in range(len(dr))
                            if sum(abs(dr[i][c] - dn[i][c]) for c in range(3)) > 30) / len(dr)
        row = {'region': name, 'box': box, 'ref_edges': er, 'render_edges': en,
               'mean_ref': [round(v, 1) for v in mr], 'mean_render': [round(v, 1) for v in mn],
               'diff_share_pct': round(share, 1)}
        out['regions'].append(row)
        d = []
        for i, side in enumerate(('left', 'right', 'top', 'bottom')):
            if er[i] is None or en[i] is None:
                d.append('%s edge missing (ref %s, render %s)' % (side, er[i], en[i]))
            elif abs(er[i] - en[i]) > TOL_PX:
                d.append('%s edge ref %d vs render %d (%+d)' % (side, er[i], en[i], en[i] - er[i]))
        if max(abs(mr[i] - mn[i]) for i in range(3)) > TOL_MEAN:
            d.append('mean colour ref %s vs render %s' % (row['mean_ref'], row['mean_render']))
        if share > TOL_SHARE:
            d.append('%.1f%% of pixels differ by more than 30 levels' % share)
        for item in d:
            out['differences'].append('%s: %s' % (name, item))

    if a.json:
        print(json.dumps(out, indent=2, ensure_ascii=False))
    else:
        for row in out['regions']:
            print('%-8s ref edges %s render edges %s  share %.1f%%  mean ref %s / render %s'
                  % (row['region'], row['ref_edges'], row['render_edges'], row['diff_share_pct'],
                     row['mean_ref'], row['mean_render']))
        print('')
        if out['differences']:
            print('%d difference(s):' % len(out['differences']))
            for i, d in enumerate(out['differences'], 1):
                print(' %d) %s' % (i, d))
            return 1
        print('no differences')
    return 0 if not out['differences'] else 1


if __name__ == '__main__':
    sys.exit(main())
