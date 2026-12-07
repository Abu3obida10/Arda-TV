"""Move the clock+date into the space the Madrid TV logo used to occupy.

Source of truth: backdrop-v10.png (measured ink boxes).
  date   x 1122..1433  y 82..100   (w 312)
  clock  x 1203..1354  y 19..57    (w 152)
  Madrid TV: badge 1514..1571 y23..80, text 1589..1723 y41..62
  right icons: 1767..1788, 1840..1859
Method: erase both old clusters by per-row horizontal interpolation of the
background gradient, then re-composite the same glyph masks at the new place
right-aligned to x=1723 (the old Madrid TV text right edge, 44px clear of the
sun icon). Nothing else in the image is touched.
"""
import numpy as np
from PIL import Image

SRC = "/downloads/island/backdrop-v10.png"
DST = "/downloads/island/backdrop-v12.png"

im = np.asarray(Image.open(SRC).convert("RGB")).astype(float)
out = im.copy()

CLOCK = (1198, 15, 1360, 64)     # x0,y0,x1,y1 inclusive (ink 1203..1354, 19..59)
DATE = (1114, 76, 1440, 104)      # ink 1122..1433, 82..100
LOGO = (1500, 6, 1745, 96)       # Madrid TV badge + wordmark, generous box

def bg_row(x0, x1, y, pad=8):
    """Interpolate the background across a gap from the pixels just outside it."""
    left = im[y, max(0, x0 - pad):x0 - 1].mean(axis=0)
    right = im[y, x1 + 2:x1 + pad + 2].mean(axis=0)
    return left, right

def erase(x0, y0, x1, y1):
    for y in range(y0, y1 + 1):
        l, r = bg_row(x0, x1, y)
        t = np.linspace(0, 1, x1 - x0 + 1)[:, None]
        out[y, x0:x1 + 1] = (1 - t) * l + t * r

def ink_mask(box, peak):
    x0, y0, x1, y1 = box
    box_px = im[y0:y1 + 1, x0:x1 + 1]
    lum = box_px.max(axis=2)
    # local background = the darkest 20% of the box, per row
    bg = np.percentile(lum, 20, axis=1)[:, None]
    denom = np.maximum(1.0, peak - bg)
    a = np.clip((lum - bg) / denom, 0, 1)
    color = np.zeros_like(box_px)
    color[:] = box_px
    return a, color

def place(mask, color, target_right, y0, peak):
    a, c = mask
    h, w = a.shape
    tx0 = target_right - w + 1
    for j in range(h):
        y = y0 + j
        seg = out[y, tx0:tx0 + w]
        # text colour = the mask's own bright pixels, composited over the target bg
        alpha = a[j][:, None]
        out[y, tx0:tx0 + w] = seg * (1 - alpha) + c[j] * alpha

clock_peak = im[CLOCK[1]:CLOCK[3] + 1, CLOCK[0]:CLOCK[2] + 1].max()
date_peak = im[DATE[1]:DATE[3] + 1, DATE[0]:DATE[2] + 1].max()
print("peaks: clock %.0f date %.0f" % (clock_peak, date_peak))
clock_mask = ink_mask(CLOCK, clock_peak)
date_mask = ink_mask(DATE, date_peak)

# 1. erase old positions and the Madrid TV lockup
erase(*CLOCK); erase(*DATE); erase(*LOGO)

# 2. re-place, right-aligned to 1723, same rows
place(clock_mask, clock_mask[1], 1723 + (CLOCK[2] - 1354), CLOCK[1], clock_peak)
place(date_mask, date_mask[1], 1723 + (DATE[2] - 1433), DATE[1], date_peak)

Image.fromarray(np.clip(out, 0, 255).astype("uint8")).save(DST)
print("wrote", DST)

# ---- verification -------------------------------------------------------
chk = np.asarray(Image.open(DST).convert("RGB")).astype(int)
v10 = im.astype(int)
def box(x0, y0, x1, y1, name):
    lum = chk[y0:y1 + 1, x0:x1 + 1].max(axis=2)
    ys, xs = np.where(lum > 90)
    if len(xs) == 0:
        print(f"{name}: EMPTY"); return None
    print(f"{name}: x {x0 + xs.min()}..{x0 + xs.max()} (w {xs.max()-xs.min()+1})  y {y0 + ys.min()}..{y0 + ys.max()}")
    return (x0 + xs.min(), x0 + xs.max())
box(1350, 5, 1760, 70, "new clock")
box(1300, 70, 1760, 110, "new date")
box(1100, 5, 1360, 110, "old clock+date area")
# untouched pixels outside the three edited boxes
diff = np.abs(chk - v10).sum(axis=2) > 0
mask = np.zeros_like(diff)
for (x0, y0, x1, y1) in (CLOCK, DATE, LOGO, (1400, 10, 1740, 104)):
    mask[y0 - 10:y1 + 11, x0 - 10:x1 + 11] = True
print("pixels changed outside the edited boxes:", int((diff & ~mask).sum()))
