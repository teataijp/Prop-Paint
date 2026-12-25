"""Mesh primitives and pixel textures for the desk, in the file format of docs/SCENERY.md. Pure geometry: numpy and Pillow, no game."""
import json, math, os
import numpy as np
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); RES = ROOT + '/src/main/resources/assets/paintedprophunt'
V = lambda *a: np.array(a, float)

# ---------------------------------------------------------------- textures
def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))
_grain = np.random.default_rng(7).random((1024, 1024))
def noise(w, h, sx, sy=None, seed=0, wrap=False):
    """Smooth value noise w x h, 0..1. wrap: the right edge meets the left one."""
    sy = sy or sx; g = np.random.default_rng(seed + 1).random((int(h / sy) + 3, int(w / sx) + 3)); nx = max(1, round(w / sx))
    if wrap: g[:, nx] = g[:, 0]; g[:, nx + 1] = g[:, 1]; sx = w / nx
    x, y = (np.arange(w) + .5) / sx, (np.arange(h) + .5) / sy; i, j = x.astype(int), y.astype(int); f, k = x - i, y - j; f = f * f * (3 - 2 * f); k = (k * k * (3 - 2 * k))[:, None]
    return (g[np.ix_(j, i)] * (1 - f) + g[np.ix_(j, i + 1)] * f) * (1 - k) + (g[np.ix_(j + 1, i)] * (1 - f) + g[np.ix_(j + 1, i + 1)] * f) * k
BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 - .47
def shades(v, colours, dither=.55, grain=.25):
    """Field 0..1 to a ramp of colours with ordered pixels between the tones, like hand-made pixel art. (h, w, 4) uint8."""
    h, w = v.shape; c = np.array([rgb(q) for q in colours]); n = len(c)
    d = np.tile(BAYER, (h // 4 + 1, w // 4 + 1))[:h, :w] * dither + (np.tile(_grain, (h // 1024 + 1, w // 1024 + 1))[:h, :w] - .5) * grain
    out = np.full((h, w, 4), 255, np.uint8); out[..., :3] = c[np.clip(np.round(v * (n - 1) + d), 0, n - 1).astype(int)]; return out
def put(t, mask, colours, v=None, **k):
    """Paints a ramp where the mask is set."""
    s = shades(np.full(t.shape[:2], .5) if v is None else v, colours if isinstance(colours, (list, tuple)) else [colours], **k); t[mask] = s[mask]; return t
def field(w, h): return np.meshgrid(np.arange(w) + .5, np.arange(h) + .5)

# ---------------------------------------------------------------- meshes
def rot(axis, deg):
    a = math.radians(deg); c, s = math.cos(a), math.sin(a)
    return np.array({'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis], float)
def yaw(deg): return rot('y', -deg)          # Minecraft's yaw: 0 south, 90 west
class Mesh:
    textures = {}                            # name -> pixels, shared by all meshes
    def __init__(self): self.g = {}; self.boxes = []
    def quad(self, tex, P, U, N=None, mode='solid', smooth=False):
        P = [np.asarray(p, float) for p in P]
        if N is None: n = np.cross(P[2] - P[0], P[3] - P[1]); n = n / (np.linalg.norm(n) or 1); N = [n] * 4
        self.g.setdefault((tex, mode, smooth), []).append((P, U, N))
    def quads(self): return sum(map(len, self.g.values()))
    def grid(self, tex, f, nu, nv, uv=(0, 0, 1, 1), mode='solid', smooth=True, flip=False, both=False, us=None, vs=None):
        """Surface f(u, v), both 0..1; the outside is where d/du x d/dv points. uv = left, top, right, bottom of the texture; v = 0 is the bottom."""
        us = np.linspace(0, 1, nu + 1) if us is None else us; vs = np.linspace(0, 1, nv + 1) if vs is None else vs; e = 1e-4
        P = [[np.asarray(f(u, v), float) for u in us] for v in vs]
        def normal(u, v):
            a, b, c, d = max(0, u - e), min(1, u + e), max(0, v - e), min(1, v + e); n = np.cross(np.subtract(f(b, v), f(a, v)), np.subtract(f(u, d), f(u, c))); L = np.linalg.norm(n)
            if L < 1e-14: v2 = v + (.01 if v < .5 else -.01); u2 = min(.99, max(.01, u)); n = np.cross(np.subtract(f(u2 + e, v2), f(u2 - e, v2)), np.subtract(f(u2, v2 + e), f(u2, v2 - e))); L = np.linalg.norm(n) or 1
            return n / L * (-1 if flip else 1)
        N = [[normal(u, v) for u in us] for v in vs] if smooth else None; T = lambda u, v: (uv[0] + (uv[2] - uv[0]) * u, uv[3] + (uv[1] - uv[3]) * v)
        for j in range(len(vs) - 1):
            for i in range(len(us) - 1):
                k = [(j, i), (j, i + 1), (j + 1, i + 1), (j + 1, i)]; k = k[::-1] if flip else k; p = [P[a][b] for a, b in k]
                if np.linalg.norm(np.cross(p[2] - p[0], p[3] - p[1])) < 1e-9: continue
                q = [T(us[b], vs[a]) for a, b in k]; n = [N[a][b] for a, b in k] if smooth else None; same = [i_ for i_ in range(4) if np.allclose(p[i_], p[(i_ + 1) % 4])]
                if same: r = [(same[0] + 1 + m) % 4 for m in range(3)]; r.append(r[2]); p = [p[m] for m in r]; q = [q[m] for m in r]; n = n and [n[m] for m in r]
                if not n: c = np.cross(p[1] - p[0], p[2] - p[0]); c = c / (np.linalg.norm(c) or 1); n = [c] * 4
                c = np.cross(p[1] - p[0], p[2] - p[0]) + np.cross(p[2] - p[0], p[3] - p[0])
                if c @ sum(n) < 0: n = [c / np.linalg.norm(c)] * 4      # a fold sharper than the net
                self.quad(tex, p, q, n, mode, smooth)
        if both: self.grid(tex, f, nu, nv, uv, mode, smooth, not flip, False, us, vs)
    def lathe(self, tex, profile, seg=24, uv=(0, 0, 1, 1), arc=(0, 360), **k):
        """Turned body around y. profile: (radius, height) from bottom to top as seen from outside; corners stay sharp between profiles, so cut it there."""
        q = np.array(profile, float); d = np.r_[0, np.cumsum(np.hypot(*np.diff(q, axis=0).T))]; d /= d[-1]
        def f(u, v): a = math.radians(arc[0] + (arc[1] - arc[0]) * u); r, y = np.interp(v, d, q[:, 0]), np.interp(v, d, q[:, 1]); return (r * math.sin(a), y, r * math.cos(a))
        self.grid(tex, f, seg, len(q) - 1, uv, vs=d, **k)
    def tube(self, tex, path, radius, seg=8, n=12, uv=(0, 0, 1, 1), flat=1, **k):
        """Round bar along path(t), radius a number or a function of t. flat squeezes it along its second axis."""
        r = radius if callable(radius) else lambda t: radius
        def f(u, t):
            t0, t1 = max(0, t - .01), min(1, t + .01); d = np.subtract(path(t1), path(t0)); d = d / np.linalg.norm(d); side = np.cross((0, 1, 0) if abs(d[1]) < .93 else (0, 0, 1), d); side /= np.linalg.norm(side); up = np.cross(d, side); a = -2 * math.pi * u
            return np.add(path(t), (side * math.cos(a) - up * math.sin(a) * flat) * -r(t))
        self.grid(tex, f, seg, n, uv, **k)
    def box(self, tex, lo, hi, uv=(0, 0, 1, 1), bevel=0, faces='nsewud', texel=None, mode='solid'):
        """Box with cut edges. texel = texture size in blocks: faces take their true part of it, otherwise each face shows all of uv."""
        lo, hi = np.array(lo, float), np.array(hi, float); b = bevel; F = {'s': (2, 1, 0), 'n': (2, 0, 0), 'e': (0, 1, 2), 'w': (0, 0, 2), 'u': (1, 1, 0), 'd': (1, 0, 0)}
        def uvs(w, h): U = (uv[0], uv[1], uv[0] + (uv[2] - uv[0]) * min(1, w / texel[0]), uv[1] + (uv[3] - uv[1]) * min(1, h / texel[1])) if texel else uv; return [(U[0], U[3]), (U[2], U[3]), (U[2], U[1]), (U[0], U[1])]
        def face(k):
            ax, top, a = F[k]; c = 1 if ax != 1 else 2; p = []
            for s, t in ((0, 0), (1, 0), (1, 1), (0, 1)):
                q = np.zeros(3); q[ax] = hi[ax] if top else lo[ax]; q[a] = hi[a] - b if s else lo[a] + b; q[c] = hi[c] - b if t else lo[c] + b; p.append(q)
            return p, a, c, ax, top
        for k in faces:
            p, a, c, ax, top = face(k); m = 'nsewud'.index(k)
            if np.cross(p[1] - p[0], p[3] - p[0])[ax] * (1 if top else -1) < 0: p = [p[1], p[0], p[3], p[2]]
            self.quad(tex, p, uvs(hi[a] - lo[a], hi[c] - lo[c]), None, mode)
        if b:
            e = lambda i, j: (uv[0] + (uv[2] - uv[0]) * i, uv[1] + (uv[3] - uv[1]) * j)
            for ax in range(3):
                o = [i for i in range(3) if i != ax]
                for s in (0, 1):
                    for t in (0, 1):
                        p = []
                        for x, inner in ((0, 0), (1, 0), (1, 1), (0, 1)):
                            q = np.zeros(3); q[ax] = hi[ax] - b if x else lo[ax] + b
                            q[o[0]] = (hi[o[0]] - (b if inner else 0)) if s else (lo[o[0]] + (b if inner else 0)); q[o[1]] = (hi[o[1]] - (0 if inner else b)) if t else (lo[o[1]] + (0 if inner else b)); p.append(q)
                        n = np.zeros(3); n[o[0]] = 1 if s else -1; n[o[1]] = 1 if t else -1
                        if np.dot(np.cross(p[1] - p[0], p[3] - p[0]), n) < 0: p = p[::-1]
                        self.quad(tex, p, [e(0, .06), e(1, .06), e(1, 0), e(0, 0)], None, mode)
            for s in range(8):
                g = [(s >> i) & 1 for i in range(3)]; p = []
                for ax in range(3): q = np.array([(hi[i] if g[i] else lo[i]) + (0 if i == ax else (-b if g[i] else b)) for i in range(3)]); p.append(q)
                if np.dot(np.cross(p[1] - p[0], p[2] - p[0]), [1 if v else -1 for v in g]) < 0: p = p[::-1]
                self.quad(tex, p + [p[2]], [e(0, 0), e(.02, 0), e(0, .02), e(0, .02)], None, mode)
    def add(self, o, m=None, at=(0, 0, 0)):
        """Another mesh, turned by the matrix m and moved. Its boxes only follow the move."""
        m = np.eye(3) if m is None else m
        for k, l in o.g.items(): self.g.setdefault(k, []).extend(([m @ p + at for p in P], U, [m @ n for n in N]) for P, U, N in l)
        self.boxes += [tuple(np.array(b) + np.r_[at, at]) for b in o.boxes]; return self
    def json(self, folder):
        G = []; two = lambda n: 1 << (n - 1).bit_length()
        for (t, mode, smooth), l in self.g.items():
            h, w = Mesh.textures[t].shape[:2]; k = (w / two(w), h / two(h)); v = [float('%.4f' % x) for P, U, N in l for p, u, n in zip(P, U, N) for x in (*p, min(1, max(0, u[0])) * k[0], min(1, max(0, u[1])) * k[1], *n)]; G.append({'texture': 'paintedprophunt:scenery/%s/%s' % (folder, t), 'mode': mode, 'smooth': smooth, 'vertices': [int(x) if x == int(x) else x for x in v]})
        return {'groups': G, 'collision': [[round(float(x), 3) for x in b] for b in self.boxes]}
    def save(self, folder, name):
        p = '%s/scenery/%s/%s.json' % (RES, folder, name); os.makedirs(os.path.dirname(p), exist_ok=True); json.dump(self.json(folder), open(p, 'w'), separators=(',', ':'))
    def rings(self, r, y0, y1, step=1., inner=0):
        """Collision of a round body: rows of boxes that stay inside the circle."""
        z = -r
        while z < r - 1e-6:
            m = max(abs(z), abs(z + step)); m = min(m, r); w = math.sqrt(max(0, r * r - ((abs(z + step / 2)) ** 2))); h = math.sqrt(max(0, inner * inner - (z + step / 2) ** 2)) if inner else 0
            if w > .15:
                if h: self.boxes += [(-w, y0, z, -h, y1, z + step), (h, y0, z, w, y1, z + step)]
                else: self.boxes.append((-w, y0, z, w, y1, z + step))
            z += step
def save_textures(folder):
    d = '%s/textures/scenery/%s' % (RES, folder); os.makedirs(d, exist_ok=True)
    for n, t in Mesh.textures.items():   # sides are powers of two; the rest repeats the last pixels, json() scales the coordinates to match
        h, w = t.shape[:2]; H, W = 1 << (h - 1).bit_length(), 1 << (w - 1).bit_length(); Image.fromarray(np.pad(t, ((0, H - h), (0, W - w), (0, 0)), 'edge')).save('%s/%s.png' % (d, n), optimize=True)
