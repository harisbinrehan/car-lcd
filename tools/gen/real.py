# real.py <res> <javaDir> <photoDir>: the "Real" backgrounds (2.20): real photographs of places, graded to sit in the themes.
#
# The owner (2026-12-16): "add a new section ... animated and ... real ... the real images ... like real faisal mosque
# badshahi mosque and so on". The photos are not drawn here: they are freely licensed photos (Wikimedia Commons, CC BY,
# CC BY-SA, CC0 or public domain only; never NC or ND), each credited in real.json. The originals are kept outside the
# repo (photoDir, given on the command line); real.json says, per photo:
#   key, label, base     drawable real_<key>, the name shown, and the animated world whose road, roadside things, traffic
#                        and colours go with it (SceneView, ThemeStore.style)
#   src / night          the day photo, and optionally a real night photo of the same place (else night is made from day)
#   crop / ncrop         [x0, y0, x1, y1] as fractions of the photo: the part kept (about 2.2 : 1 suits the screen)
#   lm / nlm             the landmark in the whole photo, as fractions: [top, base on the ground, centre x] (nlm: in
#                        the night photo). The moving scene sizes the photo so the landmark runs from near the top of the
#                        screen down to the road's horizon; a static theme shows the whole kept part.
#   grade                optional {bright, contrast, sat, warm}: how the photo is brought towards the themes' look
#   credit / ncredit     {title, author, license, url} of the day / night photo: shown in Car LCD settings › Photo
#                        credits and in the README
#   get / nget           where real_fetch.py downloads them from (Wikimedia's 1920 px copies)
# A photo whose original is missing from photoDir keeps the pictures already made from it (so a new photo needs only its
# own download). Writes drawable-nodpi/real_<key>.webp and real_<key>_n.webp (night) at 1024 px wide, and RealPhotos.java.
# "Fitted to the themes" means graded here with ordinary image processing (exposure, contrast, colour, a soft lift of
# the shadows; at night: darkened, cooled, the landmark floodlit, stars in the open sky); nothing in a photo is invented.
# A photo published under CC BY-SA stays under CC BY-SA after this grading (the README says so beside the credits).
import sys, os, json, html, re
import numpy as np
from PIL import Image, ImageFilter
import carlib

RES, JAVA, SRC = sys.argv[1], sys.argv[2], os.path.expanduser(sys.argv[3]) if len(sys.argv) > 3 else None
HERE = os.path.dirname(os.path.abspath(__file__))
SPEC = json.load(open(os.environ.get("REAL_SPEC") or os.path.join(HERE, "real.json")))   # REAL_SPEC: a trial list
OUT_W = 1280      # the unit's screen width: the scene shows a photo exactly this wide, so every pixel is its own (HD, 2.21)
OK_LICENCES = ("CC BY", "CC0", "Public domain", "PD")


def licence_ok(lic):
    return any(lic.startswith(k) for k in OK_LICENCES) and "NC" not in lic and "ND" not in lic


def cut(img, box):
    w, h = img.size
    x0, y0, x1, y1 = box
    img = img.crop((round(x0 * w), round(y0 * h), round(x1 * w), round(y1 * h)))
    return img.resize((OUT_W, round(OUT_W * img.size[1] / img.size[0])), Image.LANCZOS)


def grade(a, g):
    """a: float RGB 0..1. Exposure, an S-curve, saturation and a warm/cool shift, then shadows lifted a little."""
    a = a * g.get("bright", 1.0)
    c = g.get("contrast", 1.06)
    a = np.clip(0.5 + (a - 0.5) * c, 0, 1)
    a = a * a * (3 - 2 * a) * 0.25 + a * 0.75                       # a gentle S
    lum = (a * [0.299, 0.587, 0.114]).sum(2, keepdims=True)
    a = lum + (a - lum) * g.get("sat", 1.06)
    wm = g.get("warm", 0.0)
    a = a * [1 + wm, 1 + wm * 0.3, 1 - wm]
    a = a + (1 - a) * 0.04 * (1 - lum)                              # shadows a touch lighter: text sits on them
    return np.clip(a, 0, 1)


def sky_mask(a, ground):
    """Open sky in the top part: bright, smooth and bluish or pale. Used for the stars of a made night."""
    h, w, _ = a.shape
    lum = (a * [0.299, 0.587, 0.114]).sum(2)
    blur = np.asarray(Image.fromarray((lum * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(3)), np.float32) / 255
    smooth = np.abs(lum - blur) < 0.03
    # sky is blue (or a warm evening sky); snow and white stone are grey-white, so they are not taken for sky
    bluish = a[..., 2] > a[..., 0] + 0.08
    m = smooth & bluish & (lum > 0.35)
    m[int(h * min(ground, 0.95)):] = False
    # only sky that is connected to the top edge
    m = m.astype(np.uint8)
    import cv2
    n, lab = cv2.connectedComponents(m)
    keep = set(np.unique(lab[0][m[0] > 0])) - {0}
    return np.isin(lab, list(keep)) if keep else np.zeros_like(m, bool)


def geo(lm, box):
    """The landmark [top, ground, focus] in a whole photo -> fractions of the kept part."""
    x0, y0, x1, y1 = box
    return [(lm[0] - y0) / (y1 - y0), (lm[1] - y0) / (y1 - y0), (lm[2] - x0) / (x1 - x0)]


def make_night(a, p, g):
    """Day to night: dark and cool all over, the open sky deeper still with stars, the landmark lit warm as it is floodlit
    at night. The sky is blended in softly (a blurred mask), so clouds and the edges of buildings show no cut line."""
    h, w, _ = a.shape
    rng = np.random.default_rng(len(p["key"]) * 7919)
    sky = sky_mask(a, g[1])
    soft = np.asarray(Image.fromarray((sky * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(w / 70)), np.float32)[..., None] / 255
    lum = (a * [0.299, 0.587, 0.114]).sum(2, keepdims=True)
    ys = np.linspace(0, 1, h)[:, None, None]
    # everything: darker the higher it is (the sky above fades to night first), cooler, a little desaturated
    n = (a * 0.2 + lum * 0.07) * [0.8, 0.92, 1.22] * (0.7 + 0.5 * ys)
    deep = np.array([0.02, 0.035, 0.09]) * (1 - ys) + np.array([0.08, 0.09, 0.18]) * ys
    n = n * (1 - soft * 0.85) + deep * soft * 0.85
    # floodlight on the landmark: a soft warm glow around its centre, stronger on the bright (pale stone) parts
    fx, top, gr = g[2] * w, g[0] * h, g[1] * h
    yy, xx = np.mgrid[0:h, 0:w]
    rx, ry = max(w * 0.12, (gr - top) * 0.8), max(h * 0.1, (gr - top) * 0.62)
    glow = np.exp(-(((xx - fx) / rx) ** 2 + ((yy - (top + gr) / 2) / ry) ** 2))[..., None] * (1 - soft)
    lit = a * [1.0, 0.86, 0.62] * (0.55 + 0.45 * lum)
    n = n * (1 - glow * 0.85) + lit * glow * 0.85
    sky = soft[..., 0] > 0.92
    # stars in the open sky
    ny, nx = np.nonzero(sky[: int(h * 0.6)])
    if len(ny):
        for i in rng.choice(len(ny), min(260, len(ny) // 40 + 1), replace=False):
            y, x = ny[i], nx[i]
            b = rng.uniform(0.45, 1.0)
            n[y, x] = np.maximum(n[y, x], [b, b, b * 0.95])
            if b > 0.9 and 0 < y < h - 1 and 0 < x < w - 1:
                n[y - 1:y + 2, x] = np.maximum(n[y - 1:y + 2, x], b * 0.45)
                n[y, x - 1:x + 2] = np.maximum(n[y, x - 1:x + 2], b * 0.45)
    return np.clip(n, 0, 1)


def save(a, name, budget):
    """WebP, at the best quality that keeps it under budget bytes (not below 70, so it stays sharp; HD since 2.21)."""
    img = Image.fromarray((np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8))
    path = os.path.join(RES, "drawable-nodpi", name)
    if os.path.exists(path + ".png"): os.remove(path + ".png")
    for q in range(90, 69, -4):
        img.save(path + ".webp", "WEBP", quality=q, method=6)
        if os.path.getsize(path + ".webp") <= budget: break
    return os.path.getsize(path + ".webp")


def jstr(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'


def plain(s):
    """Commons gives the author as HTML; the credit shows it as text."""
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", "", s))).strip()


photos = SPEC.get("photos", [])
total = 0
for p in photos:
    for cr in (p["credit"], p.get("ncredit")):
        if cr and not licence_ok(cr["license"]):
            sys.exit(f"{p['key']}: licence {cr['license']} may not be used (only CC BY, CC BY-SA, CC0, public domain)")
    if not SRC: sys.exit("give the folder of the original photos")
    have = os.path.join(RES, "drawable-nodpi", "real_" + p["key"])
    if not os.path.exists(os.path.join(SRC, p["src"])) and os.path.exists(have + ".webp") and os.path.exists(have + "_n.webp"):
        # its original is not in photoDir (only new photos were fetched): keep the pictures already made from it
        p["geo"] = geo(p["lm"], p["crop"])
        p["ngeo"] = geo(p.get("nlm", p["lm"]), p.get("ncrop", p["crop"])) if p.get("night") else p["geo"]
        total += os.path.getsize(have + ".webp") + os.path.getsize(have + "_n.webp")
        print(f"{p['key']:12s} kept")
        continue
    day = cut(Image.open(os.path.join(SRC, p["src"])).convert("RGB"), p["crop"])
    p["geo"] = geo(p["lm"], p["crop"])
    a = grade(np.asarray(day, np.float32) / 255, p.get("grade", {}))
    total += save(a, "real_" + p["key"], 210 * 1024)
    if p.get("night"):
        nbox = p.get("ncrop", p["crop"])
        nimg = cut(Image.open(os.path.join(SRC, p["night"])).convert("RGB"), nbox)
        na = grade(np.asarray(nimg, np.float32) / 255, p.get("ngrade", {"contrast": 1.05, "sat": 1.05}))
        p["ngeo"] = geo(p.get("nlm", p["lm"]), nbox)
    else:
        na = make_night(a, p, p["geo"])
        p["ngeo"] = p["geo"]
    total += save(na, "real_" + p["key"] + "_n", 160 * 1024)
    print(f"{p['key']:12s} {day.size[0]}x{day.size[1]}")
print(f"{len(photos)} photos, {total // 1024} KB")

# drawables of photos taken out of real.json go too
keys = {"real_" + p["key"] for p in photos}
d = os.path.join(RES, "drawable-nodpi")
for f in os.listdir(d):
    m = re.match(r"(real_[a-z0-9]+?)(_n)?\.webp$", f)
    if m and m.group(1) not in keys:
        os.remove(os.path.join(d, f)); print("removed", f)

def credit_text(c):
    return f'{plain(c["title"])} — {plain(c["author"])}, {c["license"]}, {c["url"]}'


rows = []
for p in photos:
    t = credit_text(p["credit"]) + ("; at night: " + credit_text(p["ncredit"]) if p.get("ncredit") else "")
    rows.append("            {%s, %s, %s, %s}," % (jstr("real_" + p["key"]), jstr(p["label"]), jstr(p["base"]), jstr(t)))
geo = ["            {%s}," % ", ".join("%.4ff" % v for v in p["geo"] + p["ngeo"]) for p in photos]
src = f"""package com.harislcd.launcher;

/**
 * GENERATED by tools/gen/real.py from real.json; do not edit. The "Real" backgrounds (2.20): real photographs of
 * places, graded to the themes. LIST: drawable key (real_<key>, night real_<key>_n), name, the animated world that goes
 * with it, the credit. GEO: the landmark's top, its base on the ground and its centre, as fractions of the picture, by
 * day and then at night.
 */
final class RealPhotos {{
    private RealPhotos() {{}}

    static final String[][] LIST = {{
{chr(10).join(rows)}
    }};

    static final float[][] GEO = {{
{chr(10).join(geo)}
    }};
}}
"""
open(os.path.join(JAVA, "RealPhotos.java"), "w").write(src)

# the credits in the README, between the markers
readme = os.path.join(HERE, "..", "..", "README.md")
if os.path.exists(readme):
    t = open(readme).read()
    a, b = "<!-- real-credits -->", "<!-- /real-credits -->"
    def md(c): return f'[{plain(c["title"])}]({c["url"]}) by {plain(c["author"])}, {c["license"]}'
    lines = [f'- **{p["label"]}**: {md(p["credit"])}' + (f'; at night {md(p["ncredit"])}' if p.get("ncredit") else "")
             for p in photos] or ["- (none yet)"]
    if a in t and b in t:
        t = t[:t.index(a) + len(a)] + "\n" + "\n".join(lines) + "\n" + t[t.index(b):]
        open(readme, "w").write(t)
