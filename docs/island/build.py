#!/usr/bin/env python3
"""Island concept sheets: three alternative designs, six states each, 1:1 on 1920x1080.

Geometry is measured off the approved v9 render, not guessed:
  clock digits begin near x=1257, the date line at x=1122, so every concept
  ends at or before x=1090 (A, C) or spans 660..1080 (B).

Run: python3 build.py   -> writes island-<K>-states.png and island-<K>-home.png
"""
import os, subprocess

D = "/downloads/island"
A = D + "/assets"
RM = "file://" + A + "/crest-rm.png"
RS = "file://" + A + "/crest-rs.png"
CAIRO = "file://" + A + "/Cairo.ttf"
INTER = "file://" + A + "/Inter.ttf"

GOLD, TXT, SUB, SURF = "#DFBC5F", "#F2F6FB", "#9FB0C4", "#131E30"
RIGHT_EDGE = 1090

BASE_CSS = """
@font-face { font-family:'Cairo'; src:url('%s') format('truetype'); font-weight:400 900; }
@font-face { font-family:'Inter'; src:url('%s') format('truetype'); font-weight:100 900; }
* { margin:0; padding:0; box-sizing:border-box; }
html,body { width:1920px; height:1080px; overflow:hidden; }
body { background:#070C17; font-family:'Cairo'; -webkit-font-smoothing:antialiased; }
.num { font-family:'Inter'; font-variant-numeric:tabular-nums; font-feature-settings:'tnum'; }
.isl, .isl * { white-space:nowrap; flex-shrink:0; }
""" % (CAIRO, INTER)


def dot(px=9):
    return (f'<span style="width:{px}px;height:{px}px;border-radius:50%;background:{GOLD};'
            f'box-shadow:0 0 10px rgba(223,188,95,.8)"></span>')


def sep():
    return '<span style="width:1px;height:26px;background:#243349"></span>'


def img(src, h):
    return f'<img src="{src}" style="height:{h}px;width:auto;object-fit:contain">'


FACE = "file://" + A + "/face-"


def face(name, px=46):
    """A real headshot of the named player, cropped head-centred, circular."""
    return (f'<img src="{FACE}{name}.png" style="width:{px}px;height:{px}px;border-radius:50%;'
            f'object-fit:cover;display:block">')


def score(size, weight=700, text="0 — 4"):
    """The score, isolated LTR: in an RTL paragraph '1 — 2' reorders to '2 — 1'.
    Real fixture 2026-12-02: Real Sociedad 0 - 4 Real Madrid."""
    return (f'<span class="num" dir="ltr" style="unicode-bidi:isolate;font-size:{size}px;'
            f'font-weight:{weight};color:{TXT}">{text}</span>')


def minute(text, size=24, colour=GOLD, weight=600):
    return f'<span class="num" style="font-size:{size}px;font-weight:{weight};color:{colour}">{text}</span>'


# ---------------------------------------------------------------- A: the thread
def a(state):
    """Fixed 70px height in every state. Grows sideways only."""
    if state == "live":
        w = 265
        body = (f"{dot()}{minute('٧٦′')}{sep()}{img(RM,32)}{score(26)}{img(RS,32)}")
    elif state in ("goal100", "goal_noassist"):
        # Two variants the user is choosing between.
        # goal100: same content, 100px capsule, 64px faces (a face that reads at 3m).
        # goal_noassist: 70px, goal alone, because the assist is single-source kooora.
        h = 100 if state == "goal100" else 70
        fpx = 64 if state == "goal100" else 46
        w = "auto"
        body = (f"{dot()}{minute('٧٦′')}{sep()}"
                f'<span style="font-size:21px;font-weight:800;color:{GOLD}">هدف ريال مدريد</span>{sep()}'
                f'<span style="display:flex;align-items:center;gap:9px">{face("vini",fpx)}'
                f'<span style="font-size:20px;font-weight:700;color:{TXT}">فينيسيوس جونيور</span></span>')
        if state == "goal100":
            body += (f'{sep()}<span style="font-size:17px;color:{SUB}">صناعة:</span>'
                     f'<span style="display:flex;align-items:center;gap:9px">{face("guler",fpx)}'
                     f'<span style="font-size:19px;font-weight:600;color:{SUB}">أردا غولر</span></span>')
        gap = 6 if state == "goal100" else 8
        pad = 14 if state == "goal100" else 16
        rad = h // 2
        return (f'<div class="isl" style="display:flex;align-items:center;gap:{gap}px;height:{h}px;width:auto;'
                f'padding:0 {pad}px;border-radius:{rad}px;background:{SURF};'
                f'box-shadow:0 16px 38px rgba(0,0,0,.6)">{body}</div>')
    elif state == "goal":
        # Real fixture 2026-12-02, Real Sociedad 0-4 Real Madrid:
        # 76' Vinicius Junior, assist Arda Guler.
        # Source: feed match_events.json, assist_state=single_source_kooora.
        w = "auto"
        body = (f"{dot()}{minute('٧٦′')}{sep()}"
                f'<span style="font-size:21px;font-weight:800;color:{GOLD}">هدف ريال مدريد</span>{sep()}'
                f'<span style="display:flex;align-items:center;gap:9px">{face("vini",46)}'
                f'<span style="font-size:20px;font-weight:700;color:{TXT}">فينيسيوس جونيور</span></span>'
                f'{sep()}<span style="font-size:17px;color:{SUB}">صناعة:</span>'
                f'<span style="display:flex;align-items:center;gap:9px">{face("guler",46)}'
                f'<span style="font-size:19px;font-weight:600;color:{SUB}">أردا غولر</span></span>')
    elif state == "sub":
        # Same fixture, 83': Carlos Espi on for Kylian Mbappe.
        # Source: 365scores game 4750685 substitution event, member names.
        w = "auto"
        body = (f"{dot()}{minute('٨٣′')}{sep()}"
                f'<span style="font-size:21px;font-weight:800;color:{TXT}">تبديل ريال مدريد</span>{sep()}'
                f'<span style="display:flex;align-items:center;gap:9px">{face("espi",46)}'
                f'<span style="font-size:20px;font-weight:700;color:{TXT}">كارلوس إسبي '
                f'<span style="font-size:17px;color:{GOLD}">دخل</span></span></span>'
                f'<span style="width:1px;height:30px;background:#243349"></span>'
                f'<span style="display:flex;align-items:center;gap:9px">{face("mbappe",46)}'
                f'<span style="font-size:19px;font-weight:600;color:{SUB}">كيليان مبابي '
                f'<span style="font-size:17px">خرج</span></span></span>')
    elif state == "start":
        w = 340
        body = (f'{dot()}<span style="font-size:23px;font-weight:800;color:{TXT}">انطلاق المباراة</span>'
                f"{img(RM,28)}{img(RS,28)}")
    elif state == "ht":
        w = 355
        body = (f'<span style="font-size:22px;font-weight:700;color:{SUB}">نهاية الشوط الأول</span>'
                f"{img(RM,28)}{score(25, text='0 — 0')}{img(RS,28)}")
    else:
        w = 335
        body = (f'<span style="font-size:22px;font-weight:700;color:{SUB}">انتهت المباراة</span>'
                f"{img(RM,28)}{score(25)}{img(RS,28)}")
    gap = 8 if w == "auto" else 12
    pad = 16 if w == "auto" else 24
    return (f'<div class="isl" style="display:flex;align-items:center;gap:{gap}px;height:70px;width:{w if w != "auto" else "auto"};'
            f'padding:0 {pad}px;border-radius:35px;background:{SURF};'
            f'box-shadow:0 16px 38px rgba(0,0,0,.6)">{body}</div>')


# ---------------------------------------------------------------- B: the hanging card
def b(state):
    """Docked to the top edge, grows downward only. Compact is a 96px disc."""
    if state == "live":
        return (f'<div class="isl" style="width:96px;height:96px;border-radius:0 0 48px 48px;'
                f'background:{SURF};box-shadow:0 16px 38px rgba(0,0,0,.6);display:flex;'
                f'flex-direction:column;align-items:center;justify-content:flex-end;'
                f'padding-bottom:15px;gap:6px">{dot()}{minute("٦٨′", 22)}</div>')
    shell = ('<div class="isl" style="width:420px;height:%dpx;border-radius:0 0 26px 26px;'
             'background:%s;box-shadow:0 18px 44px rgba(0,0,0,.65);padding:20px 26px;'
             'display:flex;flex-direction:column;align-items:center;'
             'justify-content:space-between">%s</div>')
    if state == "goal":
        inner = f"""
          <div style="display:flex;align-items:center;justify-content:space-between;width:100%">
            <span style="font-size:21px;font-weight:800;color:{GOLD}">هدف · ريال مدريد</span>
            {minute('٦٨′', 17, SUB)}</div>
          <div style="display:flex;align-items:center;gap:24px">
            {img(RM,52)}{score(34)}{img(RS,52)}</div>
          <div style="text-align:center">
            <div style="font-size:19px;font-weight:600;color:{TXT}">ڤينيسيوس جونيور ·
              <span class="num" style="color:{SUB}">٢٣′</span></div>
            <div style="font-size:16px;color:{SUB};margin-top:4px">صناعة: بيلينغهام</div></div>"""
        return shell % (186, SURF, inner)
    if state == "sub":
        inner = f"""
          <div style="display:flex;align-items:center;justify-content:space-between;width:100%">
            <span style="font-size:21px;font-weight:800;color:{TXT}">تبديل · ريال مدريد</span>
            {minute('٧١′', 17, SUB)}</div>
          <div style="display:flex;align-items:center;gap:18px;width:100%;justify-content:center">
            {img(RM,46)}
            <div style="text-align:right">
              <div style="font-size:20px;font-weight:600;color:{TXT}">خوسيلو
                <span style="color:{GOLD};font-size:17px">دخل</span></div>
              <div style="font-size:20px;font-weight:600;color:{SUB};margin-top:8px">ڤينيسيوس
                <span style="font-size:17px">خرج</span></div>
            </div></div>"""
        return shell % (186, SURF, inner)
    if state == "start":
        inner = f"""
          <div style="font-size:21px;font-weight:800;color:{TXT}">انطلاق المباراة</div>
          <div style="display:flex;align-items:center;gap:26px">{img(RM,50)}{img(RS,50)}</div>
          <div style="font-size:17px;color:{SUB}">ريال مدريد × ريال سوسيداد</div>"""
        return shell % (170, SURF, inner)
    label = "نهاية الشوط الأول" if state == "ht" else "انتهت المباراة"
    inner = f"""
          <div style="font-size:20px;font-weight:700;color:{SUB}">{label}</div>
          <div style="display:flex;align-items:center;gap:22px">
            {img(RM,46)}{score(32)}{img(RS,46)}</div>"""
    return shell % (150, SURF, inner)


# ---------------------------------------------------------------- C: the plaque
def c(state):
    """One footprint, 340x124, for every state. Content swaps in place."""
    head, body = {
        "live": (f'{dot()}<span style="font-size:19px;font-weight:700;color:{SUB}">مباشر</span>'
                 f'<span class="num" style="font-size:19px;color:{GOLD};margin-right:auto">٦٨′</span>',
                 f"{img(RM,38)}{score(28)}{img(RS,38)}"),
        "goal": (f'{dot()}<span style="font-size:19px;font-weight:800;color:{GOLD}">هدف · ڤينيسيوس</span>'
                 f'<span class="num" style="font-size:19px;color:{SUB};margin-right:auto">٢٣′</span>',
                 f"{img(RM,38)}{score(28)}{img(RS,38)}"),
        "sub": (f'{dot()}<span style="font-size:19px;font-weight:800;color:{TXT}">تبديل</span>'
                f'<span class="num" style="font-size:19px;color:{SUB};margin-right:auto">٧١′</span>',
                f'{img(RM,38)}<span style="font-size:18px;color:{TXT};font-weight:600">خوسيلو دخل</span>'
                f'<span style="font-size:17px;color:{SUB}">· ڤينيسيوس خرج</span>'),
        "start": (f'{dot()}<span style="font-size:19px;font-weight:800;color:{TXT}">انطلاق</span>'
                  f'<span class="num" style="font-size:19px;color:{SUB};margin-right:auto">٠′</span>',
                  f'{img(RM,38)}{img(RS,38)}'
                  f'<span style="font-size:17px;color:{TXT}">ريال مدريد × سوسيداد</span>'),
        "ht": (f'<span style="font-size:19px;font-weight:700;color:{SUB}">نهاية الشوط الأول</span>',
               f"{img(RM,38)}{score(28)}{img(RS,38)}"),
        "ft": (f'<span style="font-size:19px;font-weight:700;color:{SUB}">انتهت المباراة</span>',
               f"{img(RM,38)}{score(28)}{img(RS,38)}"),
    }[state]
    return (f'<div class="isl" style="width:340px;height:124px;border-radius:20px;background:{SURF};'
            f'box-shadow:0 16px 38px rgba(0,0,0,.6);padding:16px 20px;display:flex;'
            f'flex-direction:column;justify-content:center;gap:12px">'
            f'<div style="display:flex;align-items:center;gap:9px">{head}</div>'
            f'<div style="display:flex;align-items:center;gap:11px">{body}</div></div>')


BUILDERS = {"A": a, "B": b, "C": c}

META = {
    "A": ("الخيط", "كبسولة سطر واحد",
          "ارتفاع ثابت ٧٠px في الحالات الست · يتوسّع أفقيًا فقط: ٢٦٥ مصغّر ← ٦٣٦ عند الهدف ← ٦٥٠ عند التبديل · بصمة خاملة ١٨٬٥٥٠px²"),
    "B": ("القرص المعلّق", "قرص معلّق بالحافة العليا",
          "أصغر بصمة خاملة: قرص ٩٦px = ٩٬٢١٦px² · ينمو رأسيًا فقط لأسفل، حتى ٤٢٠×١٨٦"),
    "C": ("اللوح", "لوح ثابت لا يتغيّر حجمه",
          "بصمة واحدة ٣٤٠×١٢٤ لكل الحالات · المحتوى يُستبدل في مكانه، لا حركة تخطيط إطلاقًا"),
}

STATES = [("live", "مباشر · مصغّر"), ("goal", "هدف"), ("sub", "تبديل"),
          ("start", "انطلاق المباراة"), ("ht", "نهاية الشوط الأول"), ("ft", "انتهت المباراة")]


def home_page(key, state="goal"):
    isl = BUILDERS[key](state)
    top = {"A": 17, "B": 0, "C": 0}[key]
    if state == "goal100":
        top = 10
    edge = {"A": RIGHT_EDGE, "B": 660, "C": RIGHT_EDGE}[key]
    side = "right" if key in ("A", "C") else "left"
    offset = (1920 - edge) if side == "right" else edge
    return f"""<!doctype html><html dir="rtl"><head><meta charset="utf-8"><style>{BASE_CSS}</style></head><body>
    <img src="file://{D}/backdrop.png" style="position:absolute;left:0;top:0;width:1920px;height:1080px">
    <div style="position:absolute;{side}:{offset}px;top:{top}px">{isl}</div>
    </body></html>"""


def states_page(key):
    name, kind, foot = META[key]
    cells = []
    for i, (state, label) in enumerate(STATES):
        row, col = divmod(i, 2)
        x = [20, 960][col]                # RTL: first state at the right edge
        y = [230, 480, 730][row]
        cells.append(f"""<div style="position:absolute;right:{x}px;top:{y}px;width:900px;height:230px">
            <div style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center">
              {BUILDERS[key](state)}</div>
            <div style="position:absolute;bottom:0;right:0;left:0;text-align:center">
              <span style="font-size:20px;font-weight:700;color:{TXT}">{label}</span></div>
          </div>""")
    return f"""<!doctype html><html dir="rtl"><head><meta charset="utf-8"><style>{BASE_CSS}</style></head><body>
    <div style="position:absolute;right:60px;top:50px;width:1150px;text-align:right">
      <div style="font-size:44px;font-weight:900;color:{TXT}">«{name}» <span style="color:{GOLD}">·</span> {kind}</div>
      <div style="font-size:21px;color:{SUB};margin-top:14px">{foot}</div>
    </div>
    <div style="position:absolute;left:60px;top:56px;width:560px;text-align:left">
      <div class="num" style="font-size:20px;color:{GOLD};letter-spacing:1px">CONCEPT {key}</div>
      <div style="font-size:18px;color:{SUB};margin-top:10px;line-height:1.65">الحالات الست من الورقة الحالية، كل واحدة مرسومة بالحجم الحقيقي ١:١ على ١٩٢٠×١٠٨٠ — لا تصغير ولا تكبير.</div>
    </div>
    <div style="position:absolute;left:0;right:0;top:218px;height:2px;background:#16202F"></div>
    {''.join(cells)}
    <div style="position:absolute;left:60px;right:60px;bottom:52px;border-top:2px solid #16202F;padding-top:20px">
      <div style="font-size:19px;color:{SUB}">الألوان والخطوط من الشاشة المعتمدة v9 · لا إطار حول الشارة · لا شيء أصغر من ١٤px · شعارات حقيقية فقط</div>
    </div>
    </body></html>"""


def render(html_path, png_path):
    cmd = ["google-chrome", "--headless=new", "--no-sandbox", "--disable-gpu",
           "--hide-scrollbars", "--force-device-scale-factor=1",
           "--window-size=1920,1080", "--virtual-time-budget=4000",
           f"--screenshot={png_path}", "file://" + html_path]
    r = subprocess.run(cmd, capture_output=True, text=True)
    ok = os.path.exists(png_path)
    msg = "" if ok else r.stderr[-300:]
    print(("OK   " if ok else "FAIL ") + png_path + " " + msg)


if __name__ == "__main__":
    for k in BUILDERS:
        hp = f"{D}/{k}-home.html"
        open(hp, "w").write(home_page(k))
        render(hp, f"{D}/island-{k}-home.png")
        sp = f"{D}/{k}-states.html"
        open(sp, "w").write(states_page(k))
        render(sp, f"{D}/island-{k}-states.png")
