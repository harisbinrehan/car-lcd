# poses.py <res> <javaDir>: the car seen from other sides, for the Drive themes (2.17; photos since 2.18).
#
# photo_<pose>.webp is the owner's own photo of the car from that side, cut out (transparent background); photo_<pose>.json
# is the camera that took it, in the car's own frame (Blender metres: x = the car's left, -y = forward, z = up), found by
# matching the photogrammetry scan's outline to the photo's (outside this repo: ~/Desktop/Projects/vitz-scan/turntable/
# photofit.py). The photos have no ground under them: this adds a soft shadow of the car's footprint and redraws tyre
# edges the photo lost in shadow. (2.17 used Blender renders of the scan, render_<pose>.*, which the owner did not like.)
# This writes, per pose:
#   pose_<pose>.webp            the car cut to a 676 x 380 picture (the same shape as the studio picture CarView shows)
#   pose_<pose>_wf / _wr.webp   the near front / rear rim unrolled to a flat disc, which CarView turns and puts back
#   pose_<pose>_bf / _br.webp   the same discs blurred over one spoke gap (the spin blur of a fast wheel)
# and CarPoses.java: the camera of SceneView for each pose (so the road it draws lies under the wheels) and where each
# disc goes in the picture (a 2 x 3 matrix from the disc's centred pixels to picture pixels).
# Needs numpy, opencv, Pillow. Rerun after a new render.
import sys, os, json, math
import numpy as np, cv2
from PIL import Image
import carlib

RES, JAVA = sys.argv[1], sys.argv[2]
OUT_W, OUT_H = 676, 380
# how much of the picture's width the car fills, and where its tyres stand (fraction of the picture's height)
LOOK = {"side": dict(fill=0.84, ground=0.86), "rear": dict(fill=0.62, ground=0.90), "back": dict(fill=0.47, ground=0.90),
        "front2": dict(fill=0.74, ground=0.90)}
POSES = ("side", "rear", "back", "front2")
# the scan's four wheels (Blender frame): centre on the outer face, rim radius
ALLW = {"FL": ((0.8256 - 0.012, -1.1535, 0.2755), 0.2048), "RL": ((0.8125 - 0.012, 1.3605, 0.2815), 0.2069),
        "FR": ((-0.8278 + 0.012, -1.1475, 0.2755), 0.2042), "RR": ((-0.8206 + 0.012, 1.3485, 0.2845), 0.197)}
TYRE_R = 0.30
# per pose: the near rims that turn (front, rear; none when the camera looks along the axles) and the tyres whose edge the
# photo lost in the dark under the car
RIMS = {"side": ("FL", "RL"), "rear": ("FR", "RR"), "back": (), "front2": ("FR", "RR")}
REDRAW = {"side": (), "rear": ("RL", "RR"), "back": ("RL", "RR"), "front2": ()}
# the scan's wheels (Blender frame): rim centre on the outer face, rim radius
# the lamps (Blender frame, the car's left one; the right one is its mirror image)
LAMP_HEAD, LAMP_TAIL = (0.58, -1.60, 0.77), (0.585, 1.80, 0.90)


def camera(meta):
    C = np.array(meta["cam"], float); T = np.array(meta["target"], float)
    f = T - C; f /= np.linalg.norm(f)
    r = np.cross(f, [0, 0, 1.0]); r /= np.linalg.norm(r)
    u = np.cross(r, f)
    F = meta["focal"] if "focal" in meta else meta["lens"] / meta["sensor"] * meta["width"]
    return C, T, f, r, u, F


def project(P, cam, pp):
    C, T, f, r, u, F = cam
    d = np.asarray(P, float) - C
    return np.array([pp[0] + F * (d @ r) / (d @ f), pp[1] - F * (d @ u) / (d @ f)])


java = []
def poly(P, cam, pp, n=48):
    return np.array([project(q, cam, pp) for q in P])


for pose in POSES:
    meta = json.load(open("photo_%s.json" % pose))
    im = np.asarray(Image.open("photo_%s.webp" % pose).convert("RGBA")).astype(np.float32)
    H0, W0 = im.shape[:2]
    cam = camera(meta)
    pp = tuple(meta.get("pp", (W0 / 2.0, H0 / 2.0)))
    PAD = int(0.4 * W0)                                            # room round the photo for the shadow
    im = np.pad(im, ((PAD, PAD), (PAD, PAD), (0, 0))); H0, W0 = im.shape[:2]; pp = (pp[0] + PAD, pp[1] + PAD)
    # tyres the photo lost in the dark under the car: fill the tyre's outline (both faces) where the photo is empty
    for wn in REDRAW[pose]:
        (wx, wy, wz), _ = ALLW[wn]
        t = np.linspace(0, 2 * math.pi, 60)
        ring = [(x, wy + TYRE_R * math.cos(a_), max(0.0, wz + TYRE_R * math.sin(a_))) for x in (wx, wx - math.copysign(0.17, wx)) for a_ in t]
        hull = cv2.convexHull(poly(ring, cam, pp).astype(np.float32)).astype(np.int32)
        m = np.zeros((H0, W0), np.uint8); cv2.fillConvexPoly(m, hull, 1)
        m = cv2.GaussianBlur(m.astype(np.float32), (5, 5), 1.0)
        add = m * (1 - im[:, :, 3] / 255.0)
        for c, v in enumerate((24, 24, 25)): im[:, :, c] = im[:, :, c] * (1 - add) + v * add
        im[:, :, 3] = np.maximum(im[:, :, 3], 255 * m)
    a = im[:, :, 3]
    solid = a > 128
    ys, xs = np.nonzero(solid)
    bx0, bx1 = xs.min(), xs.max()
    by1 = max(project(ALLW[w][0][:2] + (0.0,), cam, pp)[1] for w in ALLW)       # where the tyres stand
    by1 = max(by1, ys.max() - 2)
    L = LOOK[pose]
    cw = (bx1 - bx0) / L["fill"]; ch = cw * OUT_H / OUT_W
    cx0 = (bx0 + bx1) / 2 - cw / 2; cy0 = by1 - L["ground"] * ch
    sc = OUT_W / cw
    # a soft shadow on the ground: the car's footprint, blurred, darker in a band close round the tyres
    canvas = np.zeros((H0 + 400, W0 + 400), np.float32); off = np.array([200.0, 200.0])
    foot = poly([(sx * 0.86, sy, 0) for sx, sy in ((1, -2.0), (-1, -2.0), (-1, 2.02), (1, 2.02))], cam, pp) + off
    cv2.fillConvexPoly(canvas, foot.astype(np.int32), 0.62)
    span = np.linalg.norm(foot[0] - foot[2])
    canvas = cv2.GaussianBlur(canvas, (0, 0), max(2.0, span * 0.03))
    for wn, ((wx, wy, wz), _) in ALLW.items():
        x2 = wx - math.copysign(0.17, wx)
        pt = poly([(wx, wy - 0.16, 0), (x2, wy - 0.16, 0), (x2, wy + 0.16, 0), (wx, wy + 0.16, 0)], cam, pp) + off
        k = np.zeros_like(canvas); cv2.fillConvexPoly(k, pt.astype(np.int32), 0.9)
        canvas = np.maximum(canvas, cv2.GaussianBlur(k, (0, 0), max(1.5, span * 0.012)))
    sh = canvas[200:200 + H0, 200:200 + W0]
    a0 = im[:, :, 3:] / 255.0
    outa = a0 + sh[..., None] * (1 - a0)
    im[:, :, :3] = np.where(outa > 1e-4, im[:, :, :3] * a0 / np.maximum(outa, 1e-4), 0)
    im[:, :, 3] = outa[..., 0] * 255
    # crop and scale (premultiplied, so that the edges do not pick up a dark fringe)
    pm = im.copy(); pm[:, :, :3] *= pm[:, :, 3:] / 255.0
    M = np.array([[sc, 0, -cx0 * sc], [0, sc, -cy0 * sc]], np.float32)
    out = cv2.warpAffine(pm, M, (OUT_W, OUT_H), flags=cv2.INTER_AREA, borderMode=cv2.BORDER_CONSTANT, borderValue=0)
    al = out[:, :, 3:]
    rgb = np.where(al > 0.5, out[:, :, :3] / np.maximum(al / 255.0, 1e-6), 0)
    pic = np.dstack([np.clip(rgb, 0, 255), np.clip(al, 0, 255)]).round().astype(np.uint8)
    carlib.save(Image.fromarray(pic), os.path.join(RES, "drawable-nodpi", "pose_%s" % pose))

    def topic(P): q = project(P, cam, pp); return np.array([(q[0] - cx0) * sc, (q[1] - cy0) * sc])
    wheel_vals = []
    for k_, tag in enumerate(("f", "r")):
        if not RIMS[pose]:                                          # no rim seen: an empty entry, CarView draws none
            wheel_vals += [0, 0, 0, 0, 0, 0, 0]; continue
        (wx, wy, wz), R = ALLW[RIMS[pose][k_]]
        c = topic((wx, wy, wz))
        eps = 0.01
        J1 = (topic((wx, wy - eps, wz)) - c) / eps * R * 0.97      # forward (-y)
        J2 = (topic((wx, wy, wz + eps)) - c) / eps * R * 0.97      # up (+z)
        Rd = int(math.ceil(max(np.linalg.norm(J1), np.linalg.norm(J2)))) + 1
        n = 2 * Rd + 1
        yy, xx = np.mgrid[0:n, 0:n].astype(np.float32)
        u1 = (xx - Rd) / Rd; u2 = (Rd - yy) / Rd
        mapx = (c[0] + J1[0] * u1 + J2[0] * u2).astype(np.float32)
        mapy = (c[1] + J1[1] * u1 + J2[1] * u2).astype(np.float32)
        disc = cv2.remap(pic.astype(np.float32), mapx, mapy, cv2.INTER_LINEAR, borderMode=cv2.BORDER_CONSTANT, borderValue=0)
        rr = np.sqrt(u1 * u1 + u2 * u2)
        edge = np.clip((1.0 - rr) * Rd / 1.5, 0, 1)                 # a soft rim edge so the turning disc leaves no seam
        disc[:, :, 3] = np.minimum(disc[:, :, 3], 255 * edge)
        carlib.save(Image.fromarray(disc.round().clip(0, 255).astype(np.uint8)), os.path.join(RES, "drawable-nodpi", "pose_%s_w%s" % (pose, tag)))
        # the blurred disc: the average over one spoke gap (72 degrees), premultiplied
        dp = disc.copy(); dp[:, :, :3] *= dp[:, :, 3:] / 255.0
        acc = np.zeros_like(dp)
        steps = 24
        for k in range(steps):
            Mr = cv2.getRotationMatrix2D((Rd, Rd), 72.0 * k / steps, 1.0)
            acc += cv2.warpAffine(dp, Mr, (n, n), flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_CONSTANT, borderValue=0)
        acc /= steps
        acc[:, :, 3] = dp[:, :, 3]
        ab = acc[:, :, 3:]
        brgb = np.where(ab > 0.5, acc[:, :, :3] / np.maximum(ab / 255.0, 1e-6), 0)
        blur = np.dstack([np.clip(brgb, 0, 255), ab]).round().astype(np.uint8)
        carlib.save(Image.fromarray(blur), os.path.join(RES, "drawable-nodpi", "pose_%s_b%s" % (pose, tag)))
        # disc pixel (x, y) relative to its centre -> picture: q = c + [J1 / Rd, -J2 / Rd] (x, y)
        wheel_vals += [Rd, J1[0] / Rd, -J2[0] / Rd, c[0], J1[1] / Rd, -J2[1] / Rd, c[1]]
    # SceneView's camera: its world is x = the car's left, y = up, z = forward (Blender x, z, -y)
    C, T = np.array(meta["cam"]), np.array(meta["target"])
    sv = lambda P: (P[0], P[2], -P[1])
    F = cam[5] * sc
    # the lamps the camera can see: kind (0 headlamp, 1 tail lamp), centre and glow radius in picture pixels. A lamp on the
    # far side shows only when the camera looks at that end of the car rather than along its side.
    lamps = []
    for kind, (lx, ly, lz) in [(0, (s * LAMP_HEAD[0], LAMP_HEAD[1], LAMP_HEAD[2])) for s in (1, -1)] + \
                              [(1, (s * LAMP_TAIL[0], LAMP_TAIL[1], LAMP_TAIL[2])) for s in (1, -1)]:
        n_end = -1 if kind == 0 else 1
        facing = (C[1] - ly) * n_end
        if lx * C[0] < 0 and (facing <= 0 or abs(C[0]) > abs(C[1] - ly) * 1.7): continue      # far side: only seen end-on
        if lx * C[0] > 0 and facing <= 0 and kind == 0: continue                                # a headlamp does not wrap round
        q = topic((lx, ly, lz)); r = np.linalg.norm(topic((lx + 0.14, ly, lz)) - q) + np.linalg.norm(topic((lx, ly, lz + 0.14)) - q)
        lamps += [kind, q[0], q[1], max(6.0, r * 0.45)]
    vals = [*sv(C), *sv(T), F, (pp[0] - cx0) * sc, (pp[1] - cy0) * sc, OUT_W] + wheel_vals + [len(lamps) // 4] + lamps
    java.append((pose, vals))
    # a check picture: the car's footprint (3.95 m x 1.70 m) and the rims drawn over the picture
    chk = Image.fromarray(pic).convert("RGB")
    chk = np.asarray(chk).copy()
    foot = [topic((sx * 0.85, sy * 1.975, 0)) for sx, sy in ((1, -1), (-1, -1), (-1, 1), (1, 1))]
    cv2.polylines(chk, [np.array(foot, np.int32)], True, (255, 0, 0), 1)
    for k in range(2):
        Rd, a_, b_, cx, c_, d_, cy = wheel_vals[k * 7:(k + 1) * 7]
        if Rd == 0: continue
        pts = [(cx + a_ * Rd * math.cos(t) + b_ * Rd * math.sin(t), cy + c_ * Rd * math.cos(t) + d_ * Rd * math.sin(t)) for t in np.linspace(0, 2 * math.pi, 40)]
        cv2.polylines(chk, [np.array(pts, np.int32)], True, (0, 255, 255), 1)
    for k in range(0, len(lamps), 4):
        cv2.circle(chk, (int(lamps[k + 1]), int(lamps[k + 2])), int(lamps[k + 3]), (0, 255, 0) if lamps[k] == 0 else (255, 0, 255), 1)
    os.makedirs(os.environ.get("CARLCD_WORK", "/tmp/carlcd"), exist_ok=True)
    Image.fromarray(chk).save(os.path.join(os.environ.get("CARLCD_WORK", "/tmp/carlcd"), "pose_check_%s.png" % pose))

with open(os.path.join(JAVA, "CarPoses.java"), "w") as f:
    f.write("package com.harislcd.launcher;\n\n")
    f.write("/** Generated by tools/gen/poses.py: the car seen from other sides (the owner's photos) for the Drive themes. */\n")
    f.write("final class CarPoses {\n    private CarPoses() {}\n\n")
    f.write("    /**\n     * SceneView's camera for the pose: position (x, y, z), the point it looks at (x, y, z), focal length, principal point\n"
            "     * (x, y) and the picture's width, all in pixels of the 676 x 380 picture; then the near front and rear rim: disc radius,\n"
            "     * and the matrix from the disc's centred pixels to picture pixels (a, b, x; c, d, y), radius 0 for none; then the number of lamps it\n"
            "     * shows and for each: kind (0 headlamp, 1 tail lamp), centre (x, y) and glow radius.\n     */\n")
    f.write("    static float[] of(String pose) {\n        switch (pose) {\n")
    for pose, vals in java:
        f.write('            case "%s": return new float[]{%s};\n' % (pose, ", ".join("%.4ff" % v for v in vals)))
    f.write("            default: return null;\n        }\n    }\n}\n")
print("poses written:", ", ".join(p for p, _ in java))
