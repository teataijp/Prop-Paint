"""The coaster of Last Ride as numbers: a closed spline beside and beyond the pier, in map coordinates. Used by the mesh script."""
import math
import numpy as np
KNOTS = [(92.1, 9.14, 54), (92.1, 9.13, 59), (92.1, 9.13, 64.5), (92.1, 9.13, 70), (92.1, 9.14, 75), (92.4, 10.8, 81.5), (94, 16.5, 89.5), (100, 24.5, 97.5), (109.5, 29, 98.5), (118, 26.5, 91.5), (121, 17, 80), (117.5, 10.6, 68), (114.5, 11.6, 56), (117, 20, 44.5), (113.5, 25.5, 33.5), (105, 21.5, 28.5), (97.6, 13.6, 35), (93.6, 9.9, 46)]
def path(step=1.25):
    """Points, unit right and up vectors at even distances along the closed track. Curves lean inwards."""
    K = np.array(KNOTS, float); n = len(K); fine = []
    for i in range(n): # centripetal Catmull-Rom
        a, b, c, d = K[i - 1], K[i], K[(i + 1) % n], K[(i + 2) % n]; t = [0]
        for p, q in ((a, b), (b, c), (c, d)): t.append(t[-1] + np.linalg.norm(q - p) ** .5)
        for u in np.linspace(t[1], t[2], 40, endpoint=False):
            A = [(t[k + 1] - u) / (t[k + 1] - t[k]) * p + (u - t[k]) / (t[k + 1] - t[k]) * q for k, p, q in ((0, a, b), (1, b, c), (2, c, d))]
            B = [(t[k + 2] - u) / (t[k + 2] - t[k]) * A[k] + (u - t[k]) / (t[k + 2] - t[k]) * A[k + 1] for k in (0, 1)]; fine.append((t[2] - u) / (t[2] - t[1]) * B[0] + (u - t[1]) / (t[2] - t[1]) * B[1])
    F = np.array(fine); L = np.concatenate([[0], np.cumsum(np.linalg.norm(np.roll(F, -1, 0) - F, axis=1))]); m = round(L[-1] / step); F = np.vstack([F, F[:1]]); s = np.linspace(0, L[-1], m, endpoint=False)
    p = np.column_stack([np.interp(s, L, F[:, k]) for k in range(3)]); d = np.roll(p, -1, 0) - np.roll(p, 1, 0); d /= np.linalg.norm(d, axis=1)[:, None]; r = np.cross(d, [0, 1, 0]); r /= np.linalg.norm(r, axis=1)[:, None]
    bend = np.cross(np.roll(d, 2, 0), np.roll(d, -2, 0))[:, 1] / 4; bend = sum(np.roll(bend, k) for k in range(-3, 4)) / 7; lean = np.clip(bend * 2.6, -.55, .55); lean = np.where(p[:, 1] < 9.6, 0, lean); u = np.cross(r, d)
    R = r * np.cos(lean)[:, None] + u * np.sin(lean)[:, None]; U = np.cross(R, d); return p, R, U
def bents(every=6):
    """(x, z, beam height, right x, right z, foot height) of the trestles. Low enough to clear the spine on slopes and in banked curves; on the sea bed inside the map, at the surface beyond it."""
    p, R, U = path(); out = []; n = len(p)
    for i in range(2, n, every):
        x, y, z = p[i]; d = p[(i + 1) % n] - p[i - 1]; flat = math.hypot(d[0], d[2]); t = abs(d[1]) / flat; r = np.array([-d[2], 0, d[0]]) / flat; lean = abs(float(R[i][1])); top = y - (.64 * math.hypot(1, t) + .19 * t + .8 * lean + .2)
        if y < 9.7 and 53 < z < 76: continue                                        # beside the quay the pier carries it
        reach = 1.05 + .07 * (top - 2) + .4; xs = (x - abs(r[0]) * reach, x + abs(r[0]) * reach); zs = (z - abs(r[2]) * reach, z + abs(r[2]) * reach)
        if 30 < z < 77 and xs[0] < 91.7: continue                                   # room for the piles of the pier
        if xs[1] < 95.6 and zs[1] < 95.6: foot = 2.01
        elif xs[0] > 100.4 or zs[0] > 98.8: foot = 3.9
        else: continue
        out.append((float(x), float(z), float(top), float(r[0]), float(r[2]), foot))
    return out
