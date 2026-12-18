#!/usr/bin/env python3
"""The traffic of the dynamic layouts as real photos (2.21): Pakistani trucks and luxury cars, seen from the front and
from behind.

    python3 vehicles.py <res> <javaDir> <spriteDir>

<spriteDir>/vehicles.json lists the vehicles: {"id", "label", "kind": "truck"|"car", "w_m", "h_m",
"front": {"file", "lamps": [[x, y], [x, y]], "ground", "from", "credit": {"title", "author", "license", "url"}},
"rear": {...}, "side": {"file", "faces": "left"|"right", "ground", "credit"}}. Each file is a cut-out WebP (transparent background, number plate already blanked), the vehicle seen
end-on; lamps and ground are fractions of the picture (the lamp centres, the row where the tyres touch); "from" is the
side the camera sees a little of: "left", "right" or "straight". An end may carry "grade": [low, high, saturation, gamma]
for a washed-out photo: its colours are stretched from the low to the high percentile, then saturated and darkened by the
gamma (colour grading only, nothing painted in). Photos: Wikimedia Commons, CC BY / BY-SA / CC0 / PD only.

A "side" photo (2.24) is the vehicle in profile, cropped to it (front bumper to rear bumper, roof to the tyres), "faces"
the way its front points in the picture; it may show either side (SceneView mirrors it as needed). With it a vehicle can
pass close by the camera broadside, which a front or rear photo cannot show.

Writes drawable-nodpi/veh_<id>_front.webp, _rear.webp and _side.webp, Vehicles.java (the table SceneView draws from) and the credits
in README.md between <!-- vehicle-credits --> markers. Without a vehicles.json it writes an empty table (the drawn
vehicles of 2.15 to 2.20 are used then).
"""
import json, os, re, sys
from PIL import Image

FREE = ("CC BY", "CC0", "Public domain", "PD")


def grade(im, lo, hi, sat, gamma):
    """A washed-out photo made solid: its opaque pixels' colours stretched from the lo to the hi percentile, saturated."""
    import numpy as np
    from PIL import ImageEnhance
    a = np.asarray(im).astype(np.float32)
    rgb, al = a[..., :3], a[..., 3]
    p0, p1 = np.percentile(rgb[al > 200], [lo, hi])
    rgb = np.clip((rgb - p0) / (p1 - p0), 0, 1) ** gamma * 255
    c = ImageEnhance.Color(Image.fromarray(rgb.astype(np.uint8))).enhance(sat)
    return Image.merge("RGBA", (*c.split(), Image.fromarray(al.astype(np.uint8))))


def main():
    res, jdir = sys.argv[1], sys.argv[2]
    sdir = sys.argv[3] if len(sys.argv) > 3 else None
    spec = json.load(open(os.path.join(sdir, "vehicles.json"))) if sdir and os.path.exists(os.path.join(sdir, "vehicles.json")) else []
    out = os.path.join(res, "drawable-nodpi")
    keep = set()
    rows, credits = [], []
    for v in spec:
        ends = []
        for end in ("front", "rear"):
            e = v.get(end)
            if not e: ends.append(None); continue
            lic = e["credit"]["license"]
            if not lic.startswith(FREE) or re.search(r"\b(NC|ND)\b", lic):
                sys.exit(f"{v['id']} {end}: licence {lic} is not allowed")
            name = f"veh_{v['id']}_{end}"
            # at most 300 px tall (trucks) / 240 (cars): no vehicle is drawn taller on the 648 px screen, and the decoded
            # pictures stay small in memory
            im = Image.open(os.path.join(sdir, e["file"])).convert("RGBA")
            th = 300 if v["kind"] == "truck" else 240
            if im.height > th: im = im.resize((round(im.width * th / im.height), th), Image.LANCZOS)
            if e.get("grade"): im = grade(im, *e["grade"])
            im.save(os.path.join(out, name + ".webp"), "WEBP", quality=86, method=6)
            keep.add(name + ".webp")
            (l1, l2), g = e["lamps"], e.get("ground", 0.98)
            m = re.search(r"from its (left|right)", e.get("view", ""))
            frm = e.get("from") or (m.group(1) if m else "straight")
            side = {"left": -1, "right": 1}.get(frm, 0)
            ends.append(f"{{{l1[0]:.3f}f, {l1[1]:.3f}f, {l2[0]:.3f}f, {l2[1]:.3f}f, {g:.3f}f, {side}f}}")
            c = e["credit"]
            credits.append((v["label"] + (" (front)" if end == "front" else " (rear)"), c))
        if not any(ends): continue
        sd = v.get("side"); sv = None
        if sd:
            lic = sd["credit"]["license"]
            if not lic.startswith(FREE) or re.search(r"\b(NC|ND)\b", lic):
                sys.exit(f"{v['id']} side: licence {lic} is not allowed")
            name = f"veh_{v['id']}_side"
            im = Image.open(os.path.join(sdir, sd["file"])).convert("RGBA")
            th = 220 if v["kind"] == "truck" else 170          # drawn at most about this tall when passing close
            if im.height > th: im = im.resize((round(im.width * th / im.height), th), Image.LANCZOS)
            if sd.get("grade"): im = grade(im, *sd["grade"])
            im.save(os.path.join(out, name + ".webp"), "WEBP", quality=86, method=6)
            keep.add(name + ".webp")
            sv = f"{{{1 if sd['faces'] == 'left' else 0}f, {sd.get('ground', 0.98):.3f}f}}"
            credits.append((v["label"] + " (side)", sd["credit"]))
        rows.append((v["id"], v["kind"] == "truck", v["w_m"], v["h_m"], ends, sv))
    for f in os.listdir(out):
        if f.startswith("veh_") and f not in keep: os.remove(os.path.join(out, f))

    def arr(vals): return "{" + ", ".join(vals) + "}"
    java = f'''package com.harislcd.launcher;

/**
 * GENERATED by tools/gen/vehicles.py: do not edit. The traffic as real photos (drawable veh_<id>_front / _rear): for
 * each end {{lamp 1 x, y, lamp 2 x, y, ground row, side seen (-1 its left, 0 straight, 1 its right)}}, fractions of the
 * picture; null where there is no photo of that end. SIDE (drawable veh_<id>_side): {{front on the left (1) or right (0),
 * ground row}}, null where there is no side photo; the vehicle's length is its height times the photo's proportions.
 */
final class Vehicles {{
    private Vehicles() {{}}

    static final String[] ID = {arr('"' + r[0] + '"' for r in rows)};
    static final boolean[] TRUCK = {arr("true" if r[1] else "false" for r in rows)};
    static final float[] W = {arr(f"{r[2]}f" for r in rows)};
    static final float[] H = {arr(f"{r[3]}f" for r in rows)};
    static final float[][] FRONT = {arr(r[4][0] or "null" for r in rows)};
    static final float[][] REAR = {arr(r[4][1] or "null" for r in rows)};
    static final float[][] SIDE = {arr(r[5] or "null" for r in rows)};
    static final String[][] CREDITS = {arr('{"' + lab + '", "' + (c["title"] + " — " + c["author"] + ", " + c["license"] + ", " + c["url"]).replace('"', "'") + '"}' for lab, c in credits)};
}}
'''
    open(os.path.join(jdir, "Vehicles.java"), "w").write(java)

    readme = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "README.md")
    if os.path.exists(readme):
        t = open(readme).read()
        a, b = "<!-- vehicle-credits -->", "<!-- /vehicle-credits -->"
        if a in t and b in t:
            lines = "\n".join(f"- **{lab}**: [{c['title']}]({c['url']}) by {c['author']}, {c['license']}" for lab, c in credits)
            t = t[:t.index(a) + len(a)] + ("\n" + lines + "\n" if lines else "\n") + t[t.index(b):]
            open(readme, "w").write(t)
    print(f"{len(rows)} vehicles, {len(keep)} pictures")


if __name__ == "__main__":
    main()
