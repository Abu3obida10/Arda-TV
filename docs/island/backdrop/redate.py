"""Re-draw the top-bar date line with Latin digits (owner decision 2026-12-06).

The old line was baked into the reference image with Arabic-Indic digits. It is
re-rendered in Cairo 17px (the size that reproduces the original 19px ink height
and 316px width), right-aligned to x=1723, ink top y=82, then composited over a
clean fill of the old line. Nothing else in the image is touched.
"""
import subprocess, numpy as np
from PIL import Image

SRC="/downloads/island/backdrop-v12.png"; DST="/downloads/island/backdrop-v13.png"
CAIRO="/downloads/island/assets/Cairo.ttf"
TEXT="الأربعاء 2 ديسمبر 2026 · 14 جمادى الآخرة 1447"
COLOR="#9AA7BE"
SIZE=17

html=f"""<html><head><style>
@font-face {{ font-family:'Cairo'; src:url('file://{CAIRO}') format('truetype'); font-weight:400 900; }}
html,body {{ margin:0; padding:0; background:transparent; }}
div {{ position:absolute; right:20px; top:20px; font-family:'Cairo'; font-size:{SIZE}px; font-weight:400; color:{COLOR}; white-space:nowrap; }}
</style></head><body><div>{TEXT}</div></body></html>"""
open("/tmp/rd.html","w").write(html)
subprocess.run(["google-chrome","--headless=new","--no-sandbox","--hide-scrollbars","--force-device-scale-factor=1",
                "--window-size=900,120","--default-background-color=00000000","--virtual-time-budget=3000",
                "--screenshot=/tmp/rd.png","file:///tmp/rd.html"],capture_output=True)
text=Image.open("/tmp/rd.png").convert("RGBA")
a=np.asarray(text)[:,:,3]; ys,xs=np.where(a>40)
crop=text.crop((xs.min(),ys.min(),xs.max()+1,ys.max()+1))
print("rendered date ink:",crop.size)

im=np.asarray(Image.open(SRC).convert("RGB")).astype(float)
out=im.copy()
# fill the old date line (ink 1412..1723, 82..100) by horizontal interpolation
for y in range(74,106):
    l=im[y,1400:1406].mean(axis=0); r=im[y,1729:1735].mean(axis=0)
    t=np.linspace(0,1,1724-1408+1)[:,None]
    out[y,1408:1725]=(1-t)*l+t*r
base=Image.fromarray(np.clip(out,0,255).astype("uint8"))
base.paste(crop,(1723-crop.width+1,82),crop)
base.save(DST)
chk=np.asarray(Image.open(DST).convert("RGB")).astype(int)
lum=chk[70:110,1350:1760].max(axis=2); ys,xs=np.where(lum>90)
print("new date ink: x",1350+xs.min(),"..",1350+xs.max()," y",70+ys.min(),"..",70+ys.max())
d=(np.abs(chk-np.asarray(Image.open(SRC).convert("RGB")).astype(int)).sum(axis=2)>0)
d[70:110,1395:1740]=False
print("pixels changed outside the date band:",int(d.sum()))
