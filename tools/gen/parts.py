# parts.py <res> <javaDir>: the pieces of each theme's car that move or light up, cut from that theme's
# picture (cut_<picture>.png with geo_<picture>.json, see carlib.py), and CarParts.java telling CarView
# where they sit. Run cars.py first (it writes meta.json).
#   wheel_f/r   rim, un-squashed to a flat circle so it can be turned; made to turn true (balanced_rim, 2.24)
#   wheelshade_f/r  the photo's light on that rim, laid over it without turning (black: shade only, broad)
#   mirror      the door mirror head;  mirrorlit = the same with its indicator strip on
#   mirrorbg    the door and glass that show once the head has folded away
#   blink       the indicator sections of both headlamps switched on
import sys, json, math, numpy as np, cv2
from PIL import Image, ImageDraw, ImageFilter
import carlib as C
RAD = 72

def rim(P, off, wd):
    """The rim is an ellipse leaning a little; map it onto a circle."""
    (cx, cy), rx, ry, t = wd["c"], wd["rx"], wd["ry"], math.radians(wd["tilt"])
    # circle point (u,v) in -1..1 -> picture: rotate(tilt) * (u*rx, v*ry) + centre
    A = np.array([[math.cos(t) * rx, -math.sin(t) * ry, cx], [math.sin(t) * rx, math.cos(t) * ry, cy]], np.float32)
    S = np.array([[1 / RAD, 0, -1], [0, 1 / RAD, -1], [0, 0, 1]], np.float32)       # disc pixel -> -1..1
    Mx = A @ S
    disc = cv2.warpAffine(off.astype(np.uint8), Mx, (RAD * 2, RAD * 2), flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP)
    a = Image.new("L", (RAD * 2, RAD * 2), 0); ImageDraw.Draw(a).ellipse((3, 3, RAD * 2 - 3, RAD * 2 - 3), fill=255)
    solid = cv2.warpAffine(P.ALPHA, Mx, (RAD * 2, RAD * 2), flags=cv2.INTER_LINEAR | cv2.WARP_INVERSE_MAP)   # a rim at the picture's edge
    a = np.asarray(a.filter(ImageFilter.GaussianBlur(2))).astype(np.float32) * np.clip(solid, 0, 1)
    im = Image.fromarray(disc).convert("RGBA"); im.putalpha(Image.fromarray(a.round().astype(np.uint8))); return im

# ---- a rim that turns true (2.24). Flattened from a three-quarter photo of a dished alloy, the rim's spokes are a little
# uneven and the photo's light is on it, so turned as it is it looks lopsided, like a wheel out of balance (the owner,
# 2026-12-18: the tyres "look like unbalanced"). Both wheels are the same alloy: the front one (seen more squarely) is made
# exactly periodic (its spokes repeat 8 times a turn, its nuts 4), centred on its hub, and used for both; each wheel's own
# light goes into a still layer drawn over the turning rim.
NA = 720


def polar(img, cx, cy, R):
    """Rings round (cx, cy), one row per pixel of radius, NA samples a turn; cx, cy may give a centre per radius."""
    t = np.radians(np.arange(NA) * 360.0 / NA)
    r = np.arange(R, dtype=np.float32) + 0.5
    cx = np.broadcast_to(np.asarray(cx, np.float32), r.shape)[:, None]
    cy = np.broadcast_to(np.asarray(cy, np.float32), r.shape)[:, None]
    X = (cx + r[:, None] * np.cos(t)[None]).astype(np.float32)
    Y = (cy + r[:, None] * np.sin(t)[None]).astype(np.float32)
    return cv2.remap(img, X, Y, cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE)


def unpolar(Pp, size, c):
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    r = np.hypot(xx + 0.5 - c, yy + 0.5 - c) - 0.5
    t = (np.degrees(np.arctan2(yy + 0.5 - c, xx + 0.5 - c)) % 360) * NA / 360.0
    return cv2.remap(np.concatenate([Pp, Pp[:, :8]], 1), t, np.clip(r, 0, Pp.shape[0] - 1), cv2.INTER_CUBIC)


def repeats(L, k):
    """The share of a polar band's angular detail that repeats k times a turn."""
    F = np.abs(np.fft.rfft(L - L.mean(1, keepdims=True), axis=1)) ** 2
    return F[:, k:60:k].sum() / F[:, 1:60].sum()


def hub_centre(disc, nsp, nuts):
    """Where the rim is most symmetric (nuts round the hub, spokes round the rim), in disc pixels from its centre."""
    L = disc[..., :3].mean(2); c = disc.shape[0] / 2.0; R = int(c)
    best = None
    for dx in np.arange(-6, 6.5, 0.5):
        for dy in np.arange(-6, 6.5, 0.5):
            Pp = polar(L, c + dx, c + dy, R)
            s = repeats(Pp[int(0.15 * R):int(0.33 * R)], nuts) + repeats(Pp[int(0.36 * R):int(0.8 * R)], nsp)
            if best is None or s > best[0]: best = (s, dx, dy)
    return best[1], best[2]


def periodic(Pp, L, n, maxshift):
    """Rows of a polar picture made to repeat exactly n times a turn: each of the n sectors is shifted (within maxshift
    samples) onto the sector most like the rest, and the sharpest of those that match well is laid all round. (2.24 laid
    their median all round: sectors seen at different angles never line up exactly, so it came out soft and smeared.)"""
    step = NA // n
    secs = [np.roll(L, -k * step, 1)[:, :step] for k in range(n)]
    def nc(a, b):
        a = a - a.mean(); b = b - b.mean(); return (a * b).sum() / (np.sqrt((a * a).sum() * (b * b).sum()) + 1e-6)
    ref = max(range(n), key=lambda i: sum(nc(secs[i], secs[j]) for j in range(n)))
    sh = [max(range(-maxshift, maxshift + 1), key=lambda s: nc(np.roll(L, -(k * step + s), 1)[:, :step], secs[ref]))
          for k in range(n)]
    e = 6                                                          # a little more than a sector, for a soft seam
    S = np.stack([np.roll(Pp, -(k * step + sh[k]), 1)[:, :step + e] for k in range(n)])
    cor = [nc(np.roll(L, -(k * step + sh[k]), 1)[:, :step], secs[ref]) for k in range(n)]
    sharp = [np.abs(cv2.Laplacian(np.ascontiguousarray(S[k][:, :step, :3].mean(2)), cv2.CV_32F)).mean() for k in range(n)]
    good = [k for k in range(n) if cor[k] > 0.5] or list(range(n))
    W = S[max(good, key=lambda k: sharp[k])]
    tile = W[:, :step].copy()
    w = ((np.arange(e) + 0.5) / e)[None, :, None]                  # its start fades in from what follows its end
    tile[:, :e] = W[:, step:step + e] * (1 - w) + W[:, :e] * w
    g = np.clip((Pp[..., :3].mean((1, 2)) + 1) / (tile[..., :3].mean((1, 2)) + 1), 0.8, 1.5)
    tile[..., :3] *= cv2.GaussianBlur(g.astype(np.float32)[:, None], (0, 0), 3)[:, 0][:, None, None]   # as bright as the photo
    return np.roll(np.tile(tile, (1, n, 1)), ref * step, 1)


def balanced_rim(disc, nsp=8, nuts=4):
    """The flattened rim (RGBA, square) made to turn true, concentric on the disc's centre; its outline kept."""
    disc = np.asarray(disc).astype(np.float32); size = disc.shape[0]; c = size / 2.0; R = int(c)
    hx, hy = hub_centre(disc, nsp, nuts)
    k = np.clip((np.arange(R) - 0.3 * R) / (0.6 * R), 0, 1)      # the hub sits deeper than the lip, so seen at an angle
    Pp = polar(disc, c + hx * (1 - k), c + hy * (1 - k), R)        # its centre is a little off: each ring round its own
    L = Pp[..., :3].mean(2); L = L - cv2.GaussianBlur(L, (0, 0), 5)  # fitted on detail only, not on the light
    r0, r1, r2 = int(0.11 * R), int(0.31 * R), int(0.90 * R)
    out = Pp.copy()
    out[r1:r2] = periodic(Pp[r1:r2], L[r1:r2], nsp, 14)
    out[r0:r1] = periodic(Pp[r0:r1], L[r0:r1], nuts, 14)
    out[r2:] = np.median(Pp[r2:], 1, keepdims=True)              # the lip: a plain ring
    w = np.clip((np.arange(R) - (r0 - 3)) / 4.0, 0, 1)[:, None, None]
    out = out * w + Pp * (1 - w)                                   # the badge in the middle as it is
    D = unpolar(out.astype(np.float32), size, c)
    g = D[..., :3].mean(2, keepdims=True)                          # alloy is grey: the sky's blue in its highlights goes
    D[..., :3] = g + (D[..., :3] - g) * 0.3
    D[..., 3] = disc[..., 3]
    return D


def rim_shade(photo, rim_rgba):
    """The photo's light over the balanced rim, as an overlay that does not turn: black, as dark as the photo is darker
    there than at its brightest (alpha = 1 - factor). Only the broad light is kept: per ring its mean and its one-sided part
    (the first harmonic round the turn), smooth from hub to lip. 2.24 kept detail down to a spoke's width, so a still
    ghost of the photo's spokes lay over the turning rim and the wheels looked blurred, not turning."""
    photo = np.asarray(photo).astype(np.float32); a = photo[..., 3] / 255.0
    size = photo.shape[0]; c = size / 2.0; R = int(c)
    Lp = photo[..., :3].mean(2) * a; Lr = rim_rgba[..., :3].mean(2) * a
    f = (cv2.GaussianBlur(Lp, (0, 0), 9) + 1) / (cv2.GaussianBlur(Lr, (0, 0), 9) + 1)
    F = polar(np.log(np.clip(f, 0.3, 3.0)).astype(np.float32), c, c, R)          # rings x NA
    A = polar(a.astype(np.float32), c, c, R)
    t = np.radians(np.arange(NA) * 360.0 / NA)[None]
    wsum = A.sum(1) + 1e-3
    m0 = (F * A).sum(1) / wsum
    m1c = 2 * (F * A * np.cos(t)).sum(1) / wsum; m1s = 2 * (F * A * np.sin(t)).sum(1) / wsum
    sm = lambda v: cv2.GaussianBlur(v.astype(np.float32)[:, None], (0, 0), 6)[:, 0]
    G = sm(m0)[:, None] + sm(m1c)[:, None] * np.cos(t) + sm(m1s)[:, None] * np.sin(t)
    G = G - G[int(0.2 * R):int(0.85 * R)].max()                    # only shade: brightening greyed the dark gaps
    f = np.clip(np.exp(unpolar(G.astype(np.float32), size, c)), 0.72, 1.0)
    return C.rgba(np.zeros((size, size, 3)), (1 - f) * a)


def true_rims(wf, wr):
    """Balanced rims and still light for both wheels: the front rim's pattern on both, each wheel's outline and light."""
    D = balanced_rim(wf)
    out = {}
    for n, ph in (("f", wf), ("r", wr)):
        ph = np.asarray(ph).astype(np.float32)
        Dn = D.copy(); Dn[..., 3] = ph[..., 3]
        out["wheel_" + n] = Image.fromarray(np.clip(Dn, 0, 255).round().astype(np.uint8))
        out["wheelshade_" + n] = rim_shade(ph, Dn)
    return out


def behind(P, off, mi):
    """What is behind the mirror head: carry the door's glass, trim and paint along the lines they run in into the gap."""
    hole = cv2.dilate((P.poly(mi["head"], 0) > 0.5).astype(np.uint8), np.ones((7, 7), np.uint8)) > 0
    def dirs(s): return [s] if isinstance(s[0], (int, float)) else s           # one direction, or several to blend
    which = np.zeros((P.H, P.W), np.int32); sets = [dirs(mi["sill"])]
    for f in mi.get("fills", []):
        which[P.poly(f["area"], 0) > 0.5] = len(sets); sets.append(dirs(f["sill"]))
    bg = off.copy(); solid = P.ALPHA > 0.6
    ys_, xs_ = np.nonzero(hole)
    for y, x in zip(ys_, xs_):
        tot = np.zeros(3, np.float32); wsum = 0.0
        for dx, dy in sets[which[y, x]]:
            t = 1.0
            while True:
                px, py = x - dx * t, y - dy * t
                if not hole[int(round(py)), int(round(px))]: break
                t += 1.0
            acc = np.zeros(3, np.float32); n = 0
            for e in (1.5, 3.0, 4.5):                           # a few steps past the edge, so one odd pixel cannot streak
                qx, qy = int(round(px - dx * e)), int(round(py - dy * e))
                if not hole[qy, qx] and solid[qy, qx]: acc += off[qy, qx]; n += 1
            if n: tot += acc / n / (t * t); wsum += 1.0 / (t * t)                # the nearer edge counts for more
        if wsum: bg[y, x] = tot / wsum
    soft = cv2.GaussianBlur(bg, (0, 0), 1.1); bg[hole] = soft[hole]
    return bg, np.clip(cv2.GaussianBlur(hole.astype(np.float32), (0, 0), 1.0) * 1.5, 0, 1) * P.ALPHA

def pieces(P):
    """Everything cut from one picture, at the cutout's own size."""
    G = P.G; off, _ = P.lights_off(); mi = G["mirror"]
    head = P.poly(mi["head"], 0.8)
    xs = [p[0] for p in mi["head"]]; ys = [p[1] for p in mi["head"]]
    pad = 46                                                    # room for the head to swing up when it folds
    box = (int(min(xs)) - 10, int(min(ys)) - pad, int(max(xs)) + 10, int(max(ys)) + 8)
    bg, bga = behind(P, off, mi)
    lit_rgb, lit_a = P.turn_lit(mi["turn"], mi["bulb"])
    lit = off * (1 - lit_a[..., None]) + lit_rgb * lit_a[..., None]
    bl = np.zeros((P.H, P.W, 4), np.float32)                    # the indicators in the headlamps
    for key in ("lamp_near", "lamp_far"):
        if "turn" not in G[key]: continue
        rgb, a = P.turn_lit(G[key]["turn"], G[key]["bulb"])
        keep = a >= bl[..., 3]
        bl[..., :3] = np.where(keep[..., None], rgb, bl[..., :3]); bl[..., 3] = np.maximum(bl[..., 3], a)
    return dict(**true_rims(rim(P, off, G["wheel_f"]), rim(P, off, G["wheel_r"])), box=box,
                mirror=C.rgba(off, head * P.ALPHA).crop(box), mirrorlit=C.rgba(lit, np.maximum(head, lit_a * 0.9) * P.ALPHA).crop(box),
                mirrorbg=C.rgba(bg, bga).crop(box), blink=P.canvas(C.rgba(bl[..., :3], bl[..., 3])))

def values(P, m, box):
    """One theme's line of CarParts: the picture's geometry in that theme's car_<theme>.png pixels."""
    G = P.G; mi = G["mirror"]; sc = m["sc"]
    def fx(x): return (x - m["bx0"] + m["ms"]) * sc
    def fy(y): return (y - m["by0"] + m["mt"]) * sc
    vals = [m["w"], m["h"]]
    for n in ("f", "r"):
        wd = G["wheel_" + n]
        vals += [fx(wd["c"][0]), fy(wd["c"][1]), wd["rx"] * sc, wd["ry"] * sc, wd["tilt"]]
    vals += [fx(box[0]), fy(box[1]), (box[2] - box[0]) * sc, (box[3] - box[1]) * sc,
             fx(mi["hinge"][0]), fy(mi["hinge"][1]), mi["fold_deg"], mi["fold_scale"]]
    vals += [len(G["fogs"])]
    for F in G["fogs"]: vals += [fx(F["core"][0]), fy(F["core"][1])]
    for x, y in G.get("plate", [[0, 0]] * 4): vals += [fx(x) if x else 0, fy(y) if y else 0]   # blank plate: TL, TR, BR, BL
    return vals

if __name__ == "__main__":
    R, J = sys.argv[1], sys.argv[2]
    M = json.load(open("meta.json")); done = {}; java = []
    for k, m in M.items():
        P = C.picture(m["src"])
        if m["src"] not in done: done[m["src"]] = pieces(P)
        pc = done[m["src"]]; sc = m["sc"]; box = pc["box"]
        for n in ("f", "r"):
            C.save(pc["wheel_" + n], f"{R}/drawable-nodpi/wheel_{n}_{k}")
            C.save(pc["wheelshade_" + n], f"{R}/drawable-nodpi/wheelshade_{n}_{k}")
        fw, fh = max(2, round((box[2] - box[0]) * sc * 2)), max(2, round((box[3] - box[1]) * sc * 2))   # stored at 2x for sharpness
        for name in ("mirror", "mirrorlit", "mirrorbg"):
            C.save(pc[name].resize((fw, fh), Image.LANCZOS), f"{R}/drawable-nodpi/{name}_{k}")
        C.save(pc["blink"].resize((m["w"], m["h"]), Image.LANCZOS), f"{R}/drawable-nodpi/blink_{k}")
        java.append(f'            case "{k}": return new float[]{{' + ", ".join(f"{v:.2f}f" for v in values(P, m, box)) + "};")
    open(J + "/CarParts.java", "w").write('''package com.harislcd.launcher;

/** Generated by parts.py: where the wheels, the door mirror and the fog lamps sit in each theme's car picture. */
final class CarParts {
    private CarParts() {}

    /**
     * In picture pixels: width, height; front rim (cx, cy, rx, ry, lean in degrees); rear rim (the same five);
     * mirror patch (left, top, width, height); mirror hinge (x, y); how far the mirror swings when it folds
     * (degrees) and how much shorter it looks folded; number of fog lamps (the indicator tap points) and
     * their centres (x, y); then the four corners of the blank number plate (top left, top right, bottom
     * right, bottom left; all zero if the picture has none), where the owner's own plate text is drawn.
     */
    static float[] of(String theme) {
        switch (theme) {
''' + "\n".join(java) + '''
            default: return of("classic");
        }
    }
}
''')
    print("parts for", len(M), "themes")
