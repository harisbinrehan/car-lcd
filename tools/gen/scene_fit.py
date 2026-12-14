# scene_fit.py: works out the camera of the Drive themes' SceneView (2.15) from the car picture, so that the road
# drawn in code lies exactly under the car's wheels.
#
# The ground footprint of the car in cut_forest.png (geo_forest.json "ground"), moved into the 587 x 330 car picture
# (meta.json, outrun), is matched with a 3.95 m x 1.70 m car standing at the origin and facing +Z, seen by a camera
# that looks at a point near it. Prints CX, CY, CZ, the look-at point, FOCAL, PX0 and PY0 for SceneView.java.
# Needs numpy and scipy. Rerun only if the car picture changes.
import json
import numpy as np
from scipy.optimize import least_squares

geo = json.load(open("geo_forest.json"))["ground"]["footprint"]     # front-left, front-right, rear-right, rear-left
m = json.load(open("meta.json"))["outrun"]
W, H = m["w"], m["h"]
tgt = np.array([[(x - m["bx0"] + m["ms"]) * m["sc"], (y - m["by0"] + m["mt"]) * m["sc"]] for x, y in geo])
L, Wd = 3.95, 1.70
pts = np.array([[-Wd / 2, 0, L / 2], [Wd / 2, 0, L / 2], [Wd / 2, 0, -L / 2], [-Wd / 2, 0, -L / 2]])

def proj(p, P):
    cx, cy, cz, tx, tz, F, X0, Y0 = P
    C = np.array([cx, cy, cz]); T = np.array([tx, 0.5, tz])
    f = T - C; f /= np.linalg.norm(f)
    r = np.cross(f, [0, 1, 0]); r /= np.linalg.norm(r)
    u = np.cross(r, f)
    d = p - C
    return np.array([X0 + F * (d @ r) / (d @ f), Y0 - F * (d @ u) / (d @ f)])

lo = [-20, 0.3, -20, -3, -3, 100, -500, -500]; hi = [20, 10, 20, 3, 3, 5000, 1500, 1500]
best = min((least_squares(lambda P: np.concatenate([proj(p, P) - t for p, t in zip(pts, tgt)]), [*c0, 0, 0, 600, 300, 250], bounds=(lo, hi))
            for c0 in ([4, 1.5, 7], [6, 2, 4], [2, 1.5, 8])), key=lambda r: r.cost)
cx, cy, cz, tx, tz, F, X0, Y0 = best.x
print(f"CX = {cx:.3f}, CY = {cy:.3f}, CZ = {cz:.3f}; look at ({tx:.1f}, 0.5, {tz:.1f}); FOCAL = {F:.1f}, PX0 = {X0:.1f}, PY0 = {Y0:.1f}")
print("corner error (px):", np.round([np.linalg.norm(proj(p, best.x) - t) for p, t in zip(pts, tgt)], 1))
