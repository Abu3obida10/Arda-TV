#!/usr/bin/env python3
"""Island concept A ("الخيط"): one line, fixed height, grows sideways only.

Every state is rendered from MATCH below, so the same code draws a goal for
either team, any player, any fixture. Nothing is mirrored by who scored: the
home team keeps the same side in every state.

Height is one knob. `--h 100` is the chosen size, `--h 70` is the compact
variant kept ready in the same repo.

Run: python3 build.py --h 100   ->  island-A-states-100.png, A-*-home-100.png
     python3 build.py --h 70    ->  island-A-states-70.png
"""
import os, subprocess, sys

D = "/downloads/island"
A = D + "/assets"
RM = "file://" + A + "/crest-rm.png"
RS = "file://" + A + "/crest-rs.png"
CAIRO = "file://" + A + "/Cairo.ttf"
INTER = "file://" + A + "/Inter.ttf"

GOLD, TXT, SUB = "#DFBC5F", "#F2F6FB", "#9FB0C4"
# Island material (user decision 12:25): translucent over a background blur, no solid block, no shadow.
TINT, BLUR_PX = "rgba(19,30,48,.55)", 24
SURF = f"{TINT};backdrop-filter:blur({BLUR_PX}px) saturate(1.15);-webkit-backdrop-filter:blur({BLUR_PX}px) saturate(1.15)"
RIGHT_EDGE = 1090
BAND_L, BAND_R = 404, 1122          # free band in the top bar: after the HDMI icons, before the date line
BAND_W = BAND_R - BAND_L

# ---------------------------------------------------------------- the data
# Real fixture, 2026-12-02: Real Sociedad 0-4 Real Madrid (feed match_live.json,
# score.state=two_source_agree). Goal 76' Vinicius Junior, assist Arda Guler
# (feed match_events.json, assist_state=single_source_kooora). Sub 83' Carlos
# Espi on for Kylian Mbappe (365scores game 4750685). Provenance:
# docs/island/fixture.json.
MATCH = {
    "home": {"name": "ريال سوسيداد", "crest": RS},
    "away": {"name": "ريال مدريد", "crest": RM},
    "score": "0 — 4",
    "score_ht": "0 — 0",
    "goal": {"minute": "٧٦′", "team": "ريال مدريد", "scorer": "فينيسيوس جونيور",
             "scorer_face": "vini", "assist": "أردا غولر", "assist_face": "guler"},
    "sub": {"minute": "٨٣′", "team": "ريال مدريد", "on": "كارلوس إسبي", "on_face": "espi",
            "off": "كيليان مبابي", "off_face": "mbappe"},
    "scorers": [
        {"name": "إدواردو كامافينجا", "face": "camavinga", "minute": "٥١′"},
        {"name": "أنطونيو روديغر", "face": "rudiger", "minute": "٦٥′"},
        {"name": "أردا غولر", "face": "guler", "minute": "٧١′"},
        {"name": "فينيسيوس جونيور", "face": "vini", "minute": "٧٦′"},
    ],
    "yellow": {"minute": "٩٠′", "team": "ريال مدريد", "player": "أوريليان تشواميني", "face": "tchouameni"},
    "red": {"minute": "٥٣′", "team": "ألباسيتي", "player": "داني برنابيو", "face": "bernabeu"},
    "pre": "تبدأ بعد ١٥ دقيقة",
}

BASE_CSS = """
@font-face { font-family:'Cairo'; src:url('%s') format('truetype'); font-weight:400 900; }
@font-face { font-family:'Inter'; src:url('%s') format('truetype'); font-weight:100 900; }
* { margin:0; padding:0; box-sizing:border-box; }
html,body { width:1920px; height:1700px; overflow:hidden; }
body { background:#070C17; font-family:'Cairo'; -webkit-font-smoothing:antialiased; }
.num { font-family:'Inter'; font-variant-numeric:tabular-nums; font-feature-settings:'tnum'; }
.isl, .isl * { white-space:nowrap; flex-shrink:0; }
""" % (CAIRO, INTER)


def s(px, h, base=70):
    """Scale a value that was measured at the 70px height."""
    return round(px * h / base)


def dot(px):
    return (f'<span style="width:{px}px;height:{px}px;border-radius:50%;background:{GOLD};'
            f'box-shadow:0 0 10px rgba(223,188,95,.8)"></span>')


def sep(px=26):
    return f'<span style="width:1px;height:{px}px;background:#243349"></span>'


def img(src, h):
    return f'<img src="{src}" style="height:{h}px;width:auto;object-fit:contain">'


FACE = "file://" + A + "/face-"


def face(name, px):
    """A real headshot of the named player, cropped head-centred, circular."""
    return (f'<img src="{FACE}{name}.png" style="width:{px}px;height:{px}px;border-radius:50%;'
            f'object-fit:cover;display:block">')


AR_DIGITS = str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩")


def ar(text):
    """Digits are Arabic-Indic everywhere in the island, score included (owner rule)."""
    return str(text).translate(AR_DIGITS)


SCORE_SCALE = 1.7          # 34->58, 32->54, 28->48, 25->42


def score(size, text=None, weight=700):
    size = round(size * SCORE_SCALE)
    """The score in Arabic-Indic digits. Bidi flips two Arabic-Indic numbers either
    side of a dash even inside dir=ltr, so each number is its own span in a flex row:
    DOM order is then visual order, and the away digit stays on the right."""
    t = ar(text or MATCH["score"])
    parts = [p.strip() for p in t.replace("\u2013", "\u2014").split("\u2014")]
    inner = '<span style="margin:0 .16em">\u2014</span>'.join(f"<span>{p}</span>" for p in parts)
    return (f'<span class="num" dir="ltr" style="display:inline-flex;align-items:center;'
            f'font-size:{size}px;font-weight:{weight};color:{TXT}">{inner}</span>')


def minute(text, size, colour=GOLD, weight=600):
    return f'<span class="num" style="font-size:{size}px;font-weight:{weight};color:{colour}">{text}</span>'


def pill(body, h, w="auto", pad=None, gap=None):
    gap = gap if gap is not None else s(12, h)
    pad = pad if pad is not None else s(24, h)
    width = "auto" if w == "auto" else f"{w}px"
    return (f'<div class="isl" style="display:flex;align-items:center;gap:{gap}px;height:{h}px;'
            f'width:{width};padding:0 {pad}px;border-radius:{h // 2}px;background:{SURF};'
            f'">{body}</div>')


# ---------------------------------------------------------------- A: the thread
SHORT = {"ميكيل أويارزابال": "أويارزابال", "تاكيفوسا كوبو": "كوبو", "إدواردو كامافينجا": "كامافينجا", "أنطونيو روديغر": "روديغر", "أردا غولر": "غولر", "فينيسيوس جونيور": "فينيسيوس"}


import os
if os.environ.get("SCEN") == "42":
    # TEST SCENARIO, not a real match: Real Sociedad 2-4 Real Madrid. Madrid scorers are the real four;
    # Sociedad scorers are real squad members (feed lineup), minutes invented for the layout test.
    MATCH["score"] = "2 — 4"
    MATCH["scorers_home"] = [
        {"name": "ميكيل أويارزابال", "face": "oyarzabal", "minute": "٤١′"},
        {"name": "تاكيفوسا كوبو", "face": "kubo", "minute": "٨٣′"}]


def a(state, h=100):
    """Fixed height in every state. Grows sideways only. Nothing mirrors."""
    tight = dict(pad=16, gap=8)                      # for the two states that carry faces
    if state == "live":
        body = (f"{dot(s(9, h))}{minute(MATCH['goal']['minute'], s(24, h))}{sep(s(26, h))}"
                f"{img(MATCH['away']['crest'], s(32, h))}{score(s(26, h))}"
                f"{img(MATCH['home']['crest'], s(32, h))}")
    elif state == "goal":
        # One line: the goal, the team, the minute, the scorer with his photo,
        # then the assist with his photo. The team is a field, not a constant.
        g = MATCH["goal"]
        fpx = 64 if h >= 100 else 46
        body = (f"{dot(s(9, h))}{minute(g['minute'], 24)}{sep(s(26, h))}"
                f'<span style="font-size:21px;font-weight:800;color:{GOLD}">هدف {g["team"]}</span>'
                f'{sep(s(26, h))}'
                f'<span style="display:flex;align-items:center;gap:9px">{face(g["scorer_face"], fpx)}'
                f'<span style="font-size:20px;font-weight:700;color:{TXT}">{g["scorer"]}</span></span>'
                f'{sep(s(26, h))}<span style="font-size:17px;color:{SUB}">صناعة:</span>'
                f'<span style="display:flex;align-items:center;gap:9px">{face(g["assist_face"], fpx)}'
                f'<span style="font-size:19px;font-weight:600;color:{SUB}">{g["assist"]}</span></span>')
    elif state == "sub":
        # One line: both players with their own photos, دخل / خرج kept.
        b = MATCH["sub"]
        fpx = 64 if h >= 100 else 46
        body = (f"{dot(s(9, h))}{minute(b['minute'], 24)}{sep(s(26, h))}"
                f'<span style="font-size:21px;font-weight:800;color:{TXT}">تبديل</span>'
                f'{sep(s(26, h))}'
                f'<span style="display:flex;align-items:center;gap:9px">{face(b["on_face"], fpx)}'
                f'<span style="font-size:20px;font-weight:700;color:{TXT}">{b["on"]} '
                f'<span style="font-size:17px;color:{GOLD}">دخل</span></span></span>'
                f'{sep(s(26, h))}'
                f'<span style="display:flex;align-items:center;gap:9px">{face(b["off_face"], fpx)}'
                f'<span style="font-size:19px;font-weight:600;color:{SUB}">{b["off"]} '
                f'<span style="font-size:17px">خرج</span></span></span>')
    elif state == "pre":
        body = (f'{dot(s(9, h))}<span style="font-size:21px;font-weight:800;color:{TXT}">{MATCH["pre"]}</span>'
                f'{sep(s(26, h))}{img(MATCH["away"]["crest"], s(28, h))}'
                f'{img(MATCH["home"]["crest"], s(28, h))}')
    elif state == "summary2":
        # Each team gets a column under its own crest, so the name's place says
        # which team it belongs to. A team that scored nothing keeps its column
        # (crest, empty) so the zero reads as theirs, not as missing.
        def cell(x):
            return (f'<div style="display:flex;align-items:center;gap:9px;height:66px">'
                    f'{face(x["face"], 64)}'
                    f'<span style="font-size:19px;font-weight:600;color:{TXT}">{SHORT.get(x["name"], x["name"])}</span>'
                    f'<span class="num" style="font-size:16px;color:{SUB}">{x["minute"]}</span></div>')

        sc_l, sc_r = MATCH["score"].replace("—", "-").split("-")   # LTR: left team first

        def col(team, scorers, digit):
            n = len(scorers)
            per = 1 if n <= 3 else 2          # user rule: 2-3 scorers one per row, 4+ two per row
            inner = "".join(cell(x) for x in scorers)
            grid = (f'<div style="display:grid;grid-template-columns:repeat({per},auto);'
                    f'column-gap:18px;row-gap:4px">{inner}</div>') if n else ""
            # the score digit sits right beside its own crest: it cannot be read as the other team's
            return (f'<div style="display:flex;flex-direction:column;align-items:center;gap:8px;min-width:96px">'
                    f'<div style="height:44px;display:flex;align-items:center;gap:12px">'
                    f'<img src="{team["crest"]}" style="height:40px;width:auto">'
                    f'{score(34, digit.strip())}</div>{grid}</div>')

        home_col = col(MATCH["home"], MATCH.get("scorers_home", []), sc_l)
        away_col = col(MATCH["away"], MATCH["scorers"], sc_r)
        return (f'<div class="isl" style="display:flex;align-items:flex-start;gap:36px;'
                f'padding:12px 24px;border-radius:40px;background:{SURF};'
                f'">'
                f'{away_col}<div style="width:2px;align-self:stretch;background:#2B3B55"></div>{home_col}</div>')
    elif state == "summary1":
        sc = MATCH["scorers"]
        entries = "".join(
            f'<span style="display:flex;align-items:center;gap:8px">{face(x["face"], 64)}'
            f'<span style="font-size:19px;font-weight:600;color:{TXT}">{x["name"]} '
            f'<span class="num" style="font-size:16px;color:{SUB}">{x["minute"]}</span></span></span>'
            for x in sc)
        body = (f'<span style="font-size:21px;font-weight:700;color:{SUB}">انتهت المباراة</span>'
                f'{sep(26)}{img(MATCH["away"]["crest"], 28)}{score(25)}'
                f'{img(MATCH["home"]["crest"], 28)}{sep(26)}{entries}')
        return pill(body, 100, **tight)
    elif state in ("yellow", "red"):
        c = MATCH["yellow" if state == "yellow" else "red"]
        colour = GOLD if state == "yellow" else "#E0453B"
        word = "إنذار" if state == "yellow" else "طرد"
        body = (f"{dot(s(9, h))}{minute(c['minute'], 24)}{sep(s(26, h))}"
                f'<span style="font-size:21px;font-weight:800;color:{colour}">{word}</span>'
                f'{sep(s(26, h))}'
                f'<span style="display:flex;align-items:center;gap:9px">{face(c["face"], 64)}'
                f'<span style="font-size:20px;font-weight:700;color:{TXT}">{c["player"]}</span></span>'
                f'{sep(s(26, h))}'
                f'<span style="font-size:19px;color:{SUB}">{c["team"]}</span>')
        return pill(body, h, **tight)
    elif state == "start":
        body = (f'{dot(s(9, h))}<span style="font-size:{s(23, h)}px;font-weight:800;color:{TXT}">'
                f'انطلاق المباراة</span>'
                f"{img(MATCH['away']['crest'], s(28, h))}{img(MATCH['home']['crest'], s(28, h))}")
    elif state == "ht":
        body = (f'<span style="font-size:{s(22, h)}px;font-weight:700;color:{SUB}">نهاية الشوط الأول</span>'
                f"{img(MATCH['away']['crest'], s(28, h))}{score(s(25, h), MATCH['score_ht'])}"
                f"{img(MATCH['home']['crest'], s(28, h))}")
    else:
        body = (f'<span style="font-size:{s(22, h)}px;font-weight:700;color:{SUB}">انتهت المباراة</span>'
                f"{img(MATCH['away']['crest'], s(28, h))}{score(s(25, h))}"
                f"{img(MATCH['home']['crest'], s(28, h))}")
    if state in ("goal", "sub"):
        return pill(body, h, **tight)
    return pill(body, h)


# ---------------------------------------------------------------- B: the hanging card
def b(state, h=100):
    """Docked to the top edge, grows downward only. Kept for comparison."""
    if state == "live":
        return (f'<div class="isl" style="width:96px;height:96px;border-radius:0 0 48px 48px;'
                f'background:{SURF};box-shadow:0 16px 38px rgba(0,0,0,.6);display:flex;'
                f'flex-direction:column;align-items:center;justify-content:flex-end;'
                f'padding-bottom:15px;gap:6px">{dot(9)}{minute(MATCH["goal"]["minute"], 22)}</div>')
    shell = ('<div class="isl" style="width:420px;height:%dpx;border-radius:0 0 26px 26px;'
             'background:%s;box-shadow:0 18px 44px rgba(0,0,0,.65);padding:20px 26px;'
             'display:flex;flex-direction:column;align-items:center;'
             'justify-content:space-between">%s</div>')
    g = MATCH["goal"]
    if state == "goal":
        inner = f"""
          <div style="display:flex;align-items:center;justify-content:space-between;width:100%">
            <span style="font-size:21px;font-weight:800;color:{GOLD}">هدف · {g['team']}</span>
            {minute(g['minute'], 17, SUB)}</div>
          <div style="display:flex;align-items:center;gap:24px">
            {img(MATCH['away']['crest'], 52)}{score(34)}{img(MATCH['home']['crest'], 52)}</div>
          <div style="text-align:center">
            <div style="font-size:19px;font-weight:600;color:{TXT}">{g['scorer']}</div>
            <div style="font-size:16px;color:{SUB};margin-top:4px">صناعة: {g['assist']}</div></div>"""
        return shell % (186, SURF, inner)
    if state == "sub":
        b_ = MATCH["sub"]
        inner = f"""
          <div style="display:flex;align-items:center;justify-content:space-between;width:100%">
            <span style="font-size:21px;font-weight:800;color:{TXT}">تبديل · {b_['team']}</span>
            {minute(b_['minute'], 17, SUB)}</div>
          <div style="display:flex;align-items:center;gap:18px;width:100%;justify-content:center">
            {img(MATCH['away']['crest'], 46)}
            <div style="text-align:right">
              <div style="font-size:20px;font-weight:600;color:{TXT}">{b_['on']}
                <span style="color:{GOLD};font-size:17px">دخل</span></div>
              <div style="font-size:20px;font-weight:600;color:{SUB};margin-top:8px">{b_['off']}
                <span style="font-size:17px">خرج</span></div>
            </div></div>"""
        return shell % (186, SURF, inner)
    if state == "start":
        inner = f"""
          <div style="font-size:21px;font-weight:800;color:{TXT}">انطلاق المباراة</div>
          <div style="display:flex;align-items:center;gap:26px">{img(MATCH['away']['crest'], 50)}{img(MATCH['home']['crest'], 50)}</div>
          <div style="font-size:17px;color:{SUB}">{MATCH['away']['name']} × {MATCH['home']['name']}</div>"""
        return shell % (170, SURF, inner)
    label = "نهاية الشوط الأول" if state == "ht" else "انتهت المباراة"
    inner = f"""
          <div style="font-size:20px;font-weight:700;color:{SUB}">{label}</div>
          <div style="display:flex;align-items:center;gap:22px">
            {img(MATCH['away']['crest'], 46)}{score(32, MATCH['score_ht'] if state == 'ht' else None)}{img(MATCH['home']['crest'], 46)}</div>"""
    return shell % (150, SURF, inner)


# ---------------------------------------------------------------- C: the plaque
def c(state, h=100):
    """One footprint for every state. Kept for comparison."""
    g, b_ = MATCH["goal"], MATCH["sub"]
    head, body = {
        "live": (f'{dot(9)}<span style="font-size:19px;font-weight:700;color:{SUB}">مباشر</span>'
                 f'<span class="num" style="font-size:19px;color:{GOLD};margin-right:auto">{g["minute"]}</span>',
                 f"{img(MATCH['away']['crest'], 38)}{score(28)}{img(MATCH['home']['crest'], 38)}"),
        "goal": (f'{dot(9)}<span style="font-size:19px;font-weight:800;color:{GOLD}">هدف · {g["scorer"]}</span>'
                 f'<span class="num" style="font-size:19px;color:{SUB};margin-right:auto">{g["minute"]}</span>',
                 f"{img(MATCH['away']['crest'], 38)}{score(28)}{img(MATCH['home']['crest'], 38)}"),
        "sub": (f'{dot(9)}<span style="font-size:19px;font-weight:800;color:{TXT}">تبديل</span>'
                f'<span class="num" style="font-size:19px;color:{SUB};margin-right:auto">{b_["minute"]}</span>',
                f'{img(MATCH["away"]["crest"], 38)}<span style="font-size:18px;color:{TXT};font-weight:600">{b_["on"]} دخل</span>'
                f'<span style="font-size:17px;color:{SUB}">· {b_["off"]} خرج</span>'),
        "start": (f'{dot(9)}<span style="font-size:19px;font-weight:800;color:{TXT}">انطلاق</span>'
                  f'<span class="num" style="font-size:19px;color:{SUB};margin-right:auto">٠′</span>',
                  f'{img(MATCH["away"]["crest"], 38)}{img(MATCH["home"]["crest"], 38)}'
                  f'<span style="font-size:17px;color:{TXT}">{MATCH["away"]["name"]} × {MATCH["home"]["name"]}</span>'),
        "ht": (f'<span style="font-size:19px;font-weight:700;color:{SUB}">نهاية الشوط الأول</span>',
               f"{img(MATCH['away']['crest'], 38)}{score(28, MATCH['score_ht'])}{img(MATCH['home']['crest'], 38)}"),
        "ft": (f'<span style="font-size:19px;font-weight:700;color:{SUB}">انتهت المباراة</span>',
               f"{img(MATCH['away']['crest'], 38)}{score(28)}{img(MATCH['home']['crest'], 38)}"),
    }[state]
    return (f'<div class="isl" style="width:340px;height:124px;border-radius:20px;background:{SURF};'
            f'box-shadow:0 16px 38px rgba(0,0,0,.6);padding:16px 20px;display:flex;'
            f'flex-direction:column;justify-content:center;gap:12px">'
            f'<div style="display:flex;align-items:center;gap:9px">{head}</div>'
            f'<div style="display:flex;align-items:center;gap:11px">{body}</div></div>')


BUILDERS = {"A": a, "B": b, "C": c}

STATES = [("live", "مباشر · مصغّر"), ("goal", "هدف"), ("sub", "تبديل"),
          ("pre", "ما قبل المباراة"), ("ht", "نهاية الشوط الأول"), ("summary2", "النهاية · صفّين"),
          ("yellow", "إنذار"), ("red", "طرد")]


def home_page(key, state="goal", h=100):
    isl = BUILDERS[key](state, h)
    top = {"A": 17, "B": 0, "C": 0}[key]
    if key == "A" and h > 70:
        top = 10
    edge = {"A": RIGHT_EDGE, "B": 660, "C": RIGHT_EDGE}[key]
    side = "right" if key in ("A", "C") else "left"
    offset = (1920 - edge) if side == "right" else edge
    band_r = 1920
    if key == "A":
        # The free band in the top bar: after the last HDMI icon (ends x=404)
        # and before the date line (starts x=1122). The clock starts at 1203,
        # but the date line is the binding edge because the island spans its rows.
        wrap = (f'<div style="position:absolute;left:0;top:{top}px;width:1920px;'
                f'display:flex;justify-content:center">{isl}</div>')
    else:
        wrap = f'<div style="position:absolute;{side}:{offset}px;top:{top}px">{isl}</div>'
    return f"""<!doctype html><html dir="rtl"><head><meta charset="utf-8"><style>{BASE_CSS}</style></head><body>
    <img src="file://{D}/backdrop-v10.png" style="position:absolute;left:0;top:0;width:1920px;height:1080px">
    {wrap}
    </body></html>"""


def states_page(key, h=100):
    cells = []
    for i, (state, label) in enumerate(STATES):
        if i < 8:
            row, col = divmod(i, 2)
            x = [20, 980][col]
            y = [200, 490, 780, 1070][row]
            w = 900
        else:
            x, y, w = 20, 1360, 1880
        cells.append(f"""<div style="position:absolute;right:{x}px;top:{y}px;width:{w}px;height:280px">
            <div style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center">
              {BUILDERS[key](state, h)}</div>
            <div style="position:absolute;bottom:0;right:0;left:0;text-align:center">
              <span style="font-size:20px;font-weight:700;color:{TXT}">{label}</span></div>
          </div>""")
    return f"""<!doctype html><html dir="rtl"><head><meta charset="utf-8"><style>{BASE_CSS}</style></head><body>
    <div style="position:absolute;right:60px;top:50px;width:1150px;text-align:right">
      <div style="font-size:44px;font-weight:900;color:{TXT}">«الخيط» <span style="color:{GOLD}">·</span> كبسولة سطر واحد</div>
      <div style="font-size:21px;color:{SUB};margin-top:14px">ارتفاع ثابت {h}px في كل الحالات · يتوسّع أفقيًا فقط · لا شيء يتحرك رأسيًا</div>
    </div>
    <div style="position:absolute;left:60px;top:56px;width:560px;text-align:left">
      <div class="num" style="font-size:20px;color:{GOLD};letter-spacing:1px">CONCEPT A · {h}px</div>
      <div style="font-size:18px;color:{SUB};margin-top:10px;line-height:1.65">الحالات التسع مرسومة بالحجم الحقيقي ١:١ على ١٩٢٠×١٠٨٠ — لا تصغير ولا تكبير.</div>
    </div>
    <div style="position:absolute;left:0;right:0;top:218px;height:2px;background:#16202F"></div>
    {''.join(cells)}
    <div style="position:absolute;left:60px;right:60px;bottom:52px;border-top:2px solid #16202F;padding-top:20px">
      <div style="font-size:19px;color:{SUB}">الألوان والخطوط من الشاشة المعتمدة v9 · لا إطار حول الشارة · لا شيء أصغر من ١٤px · شعارات وصور حقيقية فقط</div>
    </div>
    </body></html>"""


def render_sheet(html_path, png_path, height, tries=3):
    import time
    for _ in range(tries):
        subprocess.run(["google-chrome", "--headless=new", "--no-sandbox", "--disable-gpu",
                        "--hide-scrollbars", "--force-device-scale-factor=1",
                        f"--window-size=1920,{height}", "--virtual-time-budget=6000",
                        f"--screenshot={png_path}", "file://" + html_path],
                       capture_output=True, text=True)
        if os.path.exists(png_path) and os.path.getsize(png_path) > 60000:
            return True
        time.sleep(0.8)
    return False


def render(html_path, png_path, tries=4):
    import time
    from PIL import Image
    import numpy as np
    import numpy as np
    from PIL import Image
    base = np.asarray(Image.open(D + "/backdrop-v10.png").convert("RGB")).astype(int)[900:1080, :]
    for _ in range(tries):
        cmd = ["google-chrome", "--headless=new", "--no-sandbox", "--disable-gpu",
               "--hide-scrollbars", "--force-device-scale-factor=1",
               "--window-size=1920,1080", "--virtual-time-budget=6000",
               f"--screenshot={png_path}", "file://" + html_path]
        subprocess.run(cmd, capture_output=True, text=True)
        if not os.path.exists(png_path):
            time.sleep(0.6)
            continue
        im = np.asarray(Image.open(png_path).convert("RGB")).astype(int)
        if im.shape[0] != 1080:
            time.sleep(0.6)
            continue
        # the news ticker must be untouched: if it is not, the capture was cut short
        if (np.abs(im[900:1080, :] - base).max(axis=2) > 8).sum() > 0:
            time.sleep(0.8)
            continue
        return True
    return False


if __name__ == "__main__":
    h = 100
    for i, arg in enumerate(sys.argv):
        if arg == "--h":
            h = int(sys.argv[i + 1])
    suffix = "" if h == 100 else "-%d" % h
    for k in ("A",):
        for state, _ in STATES:
            hp = f"{D}/{k}-{state}-home{suffix}.html"
            open(hp, "w").write(home_page(k, state, h))
            render(hp, f"{D}/{k}-{state}-home{suffix}.png")
        sp = f"{D}/{k}-states{suffix}.html"
        open(sp, "w").write(states_page(k, h))
        render_sheet(sp, f"{D}/island-{k}-states{suffix}.png", 1700)
    print("rendered at h=%d" % h)
