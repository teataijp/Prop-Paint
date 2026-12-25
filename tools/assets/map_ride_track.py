"""The coaster of Last Ride as numbers: a closed spline beside and beyond the pier, in map coordinates. Used by the mesh script."""
import math
import numpy as np
KNOTS = [(92.1, 9.2, 56), (92.1, 9.2, 64), (92.1, 9.2, 72), (92.3, 10.6, 80), (94, 16.5, 89.5), (100, 24.5, 97.5), (109.5, 29, 98.5), (118, 26.5, 91.5), (121, 17, 80), (117.5, 10.6, 68), (114.5, 11.6, 56), (117, 20, 44.5), (113.5, 25.5, 33.5), (105, 21.5, 28.5), (97.6, 13.6, 35), (93.6, 9.9, 46)]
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
    """(x, z, beam height, right x, right z) of the trestles standing in the water."""
    p, R, U = path(); out = []
    for i in range(2, len(p), every):
        r = np.array([R[i][0], R[i][2]]); r /= np.linalg.norm(r); out.append((float(p[i][0]), float(p[i][2]), float(p[i][1] - .95), float(r[0]), float(r[1])))
    return out
