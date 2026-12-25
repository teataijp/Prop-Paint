"""The coaster of Last Ride as numbers: a closed spline, its frames and its trestle posts. Used by the block generator and by the mesh script, in map coordinates."""
import math
import numpy as np
KNOTS = [(41, 14.5, 64.5), (48, 14.5, 64.5), (54, 14.75, 64.5), (61, 19.7, 64.6), (71, 23.6, 65.4), (80, 27.2, 66), (87.5, 28.2, 63.5), (92.5, 26.8, 57), (94, 19.5, 48), (94, 15.4, 38), (92.8, 18.4, 28), (87.5, 22.2, 20.5), (79, 23.4, 17), (70.5, 19.6, 17.6), (63.5, 16.6, 22.5), (57, 16.6, 28.6), (49, 18.6, 31), (41, 19.4, 31.6), (34.8, 18.2, 34.4), (33, 16.6, 41), (33.2, 18.4, 49), (32.4, 19.2, 55.5), (33.2, 18.3, 61), (36.8, 15.6, 64)]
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
    bend = np.cross(np.roll(d, 2, 0), np.roll(d, -2, 0))[:, 1] / 4; bend = sum(np.roll(bend, k) for k in range(-3, 4)) / 7; lean = np.clip(bend * 2.6, -.55, .55); u = np.cross(r, d)
    R = r * np.cos(lean)[:, None] + u * np.sin(lean)[:, None]; U = np.cross(R, d); return p, R, U
def bents(every=5):
    """(x, z, beam height, right x, right z) for the trestles."""
    p, R, U = path(); out = []
    for i in range(0, len(p), every):
        r = np.array([R[i][0], R[i][2]]); r /= np.linalg.norm(r); out.append((float(p[i][0]), float(p[i][2]), float(p[i][1] - .85), float(r[0]), float(r[1])))
    return out
