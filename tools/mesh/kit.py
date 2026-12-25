"""Mesh kit for scenery (docs/SCENERY.md is the format, docs/MESH_KIT.md the guide).
  from kit import *                      in a script with tools/mesh on sys.path
  m = box(1, .1, .5, wood()) + cylinder(.05, .8, brass()).at(.4, .1, 0)
  k = Kit('museum'); k.add('table', m, collision='fit'); k.write()
Units are blocks, y is up, +z is the front (south). Every face carries its own texel coordinates at 16 per block; the kit cuts one small chart per face, paints it
with the face's material (mats.py) including edge light and baked occlusion, and packs the charts of all meshes of a sheet into one texture."""
import ctypes, json, math, os, subprocess, sys, zlib
import numpy as np
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE))
if HERE not in sys.path: sys.path.insert(0, HERE)
from mats import *
import mats
ASSETS = ROOT + '/src/main/resources/assets/paintedprophunt'
OUT = os.environ.get('PPH_ASSETS') or ASSETS   # another folder for experiments
T = 16          # texels per block
sin, cos, pi, tau = math.sin, math.cos, math.pi, math.tau
_id = [0]
def newid(): _id[0] += 1; return _id[0]
V = lambda *a: np.array(a, float)
def unit(v): v = np.asarray(v, float); l = np.linalg.norm(v); return v / l if l > 1e-12 else v

def lib():
    so = ROOT + '/out/mesh/bake.so'; src = [HERE + '/bake.c', ROOT + '/tools/preview/bvh.h']
    if not os.path.exists(so) or os.path.getmtime(so) < max(map(os.path.getmtime, src)):
        os.makedirs(os.path.dirname(so), exist_ok=True); tmp = '%s.%d' % (so, os.getpid()); subprocess.run(['gcc', '-O3', '-march=native', '-ffast-math', '-w', '-shared', '-fPIC', '-o', tmp, src[0], '-lm'], check=True); os.replace(tmp, so)
    return ctypes.CDLL(so)
_f = lambda a: np.ascontiguousarray(a, np.float32)
_p = lambda a: a.ctypes.data_as(ctypes.c_void_p)

class Face:
    """Convex polygon, counter-clockwise from outside. uv in texels, v down. sm: faces with the same number belong to one smooth surface."""
    __slots__ = ('p', 'uv', 'mat', 'sm', 'n', 'd', 'keep')
    def __init__(s, p, uv, mat, sm=0, n=None, d=1, keep=False): s.p = np.asarray(p, float); s.uv = np.asarray(uv, float); s.mat, s.sm, s.n, s.d, s.keep = mat, sm, n, d, keep
    def copy(s): return Face(s.p.copy(), s.uv.copy(), s.mat, s.sm, s.n, s.d, s.keep)
    def normal(s): # Newell
        a, b = s.p, np.roll(s.p, -1, 0); return unit([((a[:, 1] - b[:, 1]) * (a[:, 2] + b[:, 2])).sum(), ((a[:, 2] - b[:, 2]) * (a[:, 0] + b[:, 0])).sum(), ((a[:, 0] - b[:, 0]) * (a[:, 1] + b[:, 1])).sum()])

def project(p, n=None):
    """Planar texel coordinates of points on a face as seen from outside, aligned with the world grid like vanilla's uvlock."""
    p = np.asarray(p, float); n = Face(p, p[:, :2], None).normal() if n is None else n
    if abs(n[1]) > .94: r, d = V(1, 0, 0), V(0, 0, 1) if n[1] > 0 else V(0, 0, -1)
    else: up = unit(V(0, 1, 0) - n * n[1]); r, d = np.cross(up, n), -up
    return np.column_stack([p @ r, p @ d]) * T
def quad(p, mat, uv=None, sm=0, **k): return Mesh([Face(p, project(p) if uv is None else uv, mat, sm, **k)])

class Mesh:
    def __init__(self, faces=()): self.f = list(faces); self.boxes = []; self.smoothed = False
    def __add__(self, o): m = Mesh(self.f + o.f); m.boxes = self.boxes + o.boxes; return m
    def __iadd__(self, o): self.f = self.f + o.f; self.boxes = self.boxes + o.boxes; return self
    def __radd__(self, o): return self if o == 0 else o + self   # sum()
    def __len__(self): return len(self.f)
    def quads(self): return sum((len(f.p) - 1) // 2 for f in self.f)
    def copy(self): m = Mesh([f.copy() for f in self.f]); m.boxes = list(self.boxes); return m
    def points(self): return np.vstack([f.p for f in self.f])
    def bounds(self): p = self.points(); return p.min(0), p.max(0)
    def solid(self, *b): """Adds collision boxes (x0, y0, z0, x1, y1, z1); they follow later transforms."""; self.boxes = self.boxes + [tuple(map(float, x)) for x in b]; return self
    def solid_bounds(self, grow=0): lo, hi = self.bounds(); return self.solid((*(lo - grow), *(hi + grow)))
    # transforms, all return a new mesh
    def map(self, fn, boxes=True, turns=None):
        """fn takes and returns an (n, 3) array. Turns faces around if fn mirrors, which a look at the origin decides; turns: say so yourself when fn is not smooth there."""
        m = self.copy()
        if not m.f: return m
        q = [fn(f.p) for f in m.f]; a, b = V(0, 0, 0), np.eye(3) * 1e-3; o = np.asarray(fn(np.vstack([a, b]))); flip = np.linalg.det((o[1:] - o[0]) * 1e3) < 0 if turns is None else turns; ids = {}
        for f, p in zip(m.f, q):
            f.p = np.asarray(p, float); f.n = None
            if f.sm: f.sm = ids.setdefault(f.sm, newid())
            if flip: f.p = f.p[::-1].copy(); f.uv = f.uv[::-1].copy()
        if boxes:
            for i, b in enumerate(m.boxes): c = np.asarray(fn(np.array([[b[j], b[k], b[l]] for j in (0, 3) for k in (1, 4) for l in (2, 5)], float))); m.boxes[i] = (*c.min(0), *c.max(0))
        return _smooth(m, [f.n is not None for f in self.f]) if any(f.n is not None for f in self.f) else m
    def at(self, x=0, y=0, z=0): return self.map(lambda p: p + V(x, y, z))
    def scale(self, x, y=None, z=None, retex=True):
        s = V(x, x if y is None else y, x if z is None else z); m = self.map(lambda p: p * s); return m.retex() if retex and not np.allclose(np.abs(s), 1) else m
    def rot(self, axis, deg, at=(0, 0, 0)):
        t = math.radians(deg); c, s = cos(t), sin(t); a = V(*at); R = {'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis]; R = np.array(R, float); return self.map(lambda p: (p - a) @ R.T + a)
    def yaw(self, d): """Minecraft yaw: 0 keeps the front at south, 90 turns it west, 180 north."""; return self.rot('y', -d)
    def aim(self, d, up=(0, 1, 0)):
        """Turns +y of the mesh into direction d."""
        y = unit(d); u = V(*up); x = unit(np.cross(y, u) if abs(y @ unit(u)) < .99 else np.cross(y, V(0, 0, 1))); z = np.cross(x, y); R = np.column_stack([x, y, z]); return self.map(lambda p: p @ R.T)
    def mirror(self, axis='x', at=0): i = 'xyz'.index(axis); s = np.ones(3); s[i] = -1; o = np.zeros(3); o[i] = 2 * at; return self.map(lambda p: p * s + o)
    def both(self, axis='x', at=0): return self + self.mirror(axis, at)
    def array(self, n, dx=0, dy=0, dz=0): return sum((self.at(dx * i, dy * i, dz * i) for i in range(n)), Mesh())
    def radial(self, n, start=0, total=360): return sum((self.rot('y', start + total * i / n) for i in range(n)), Mesh())
    def jitter(self, amount=.012, seed=1):
        """Hand made feel: moves each corner a little, equal corners equally."""
        def f(p): q = np.round(p * 512).astype(np.int64); a, b = q[:, 0] * 73 + q[:, 1] * 9973, q[:, 2] * 193 + q[:, 1]; return p + (np.column_stack([mats.h(a, b, seed + i) for i in range(3)]) - .5) * 2 * amount
        return self.map(f, False, turns=False)
    def warp(self, fn, cuts=0):
        """fn(x, y, z) -> (x, y, z) on arrays. Split long faces first with .fine(size)."""
        return self.map(lambda p: np.column_stack(np.broadcast_arrays(*fn(p[:, 0], p[:, 1], p[:, 2]))), False).retex()
    def bend(self, deg, axis='x'):
        """Bends the height around an axis: the top leans by deg."""
        lo, hi = self.bounds(); H = hi[1] - lo[1]; k = math.radians(deg) / H; j = 2 if axis == 'x' else 0
        def f(p): q = p.copy(); a = (p[:, 1] - lo[1]) * k; r = 1 / k - p[:, j]; q[:, 1] = lo[1] + r * np.sin(a); q[:, j] = 1 / k - r * np.cos(a); return q
        return self.map(f, False)
    def twist(self, deg): lo, hi = self.bounds(); H = hi[1] - lo[1]; k = math.radians(deg) / H; return self.map(lambda p: np.column_stack([p[:, 0] * np.cos((p[:, 1] - lo[1]) * k) + p[:, 2] * np.sin((p[:, 1] - lo[1]) * k), p[:, 1], p[:, 2] * np.cos((p[:, 1] - lo[1]) * k) - p[:, 0] * np.sin((p[:, 1] - lo[1]) * k)]), False)
    def fine(self, size=.5):
        """Cuts four sided faces so that no side is longer than size, for warp, bend and twist."""
        out = []
        for f in self.f:
            if len(f.p) != 4: out.append(f); continue
            p, t = f.p, f.uv; l = lambda a, b: np.linalg.norm(p[a] - p[b]); n = max(1, math.ceil(max(l(0, 1), l(3, 2)) / size - 1e-6)); m = max(1, math.ceil(max(l(1, 2), l(0, 3)) / size - 1e-6)); g = f.sm or newid(); B = lambda q, a, b: (q[0] * (1 - b) + q[3] * b) * (1 - a) + (q[1] * (1 - b) + q[2] * b) * a
            for i in range(n):
                for j in range(m): c = [(i / n, j / m), ((i + 1) / n, j / m), ((i + 1) / n, (j + 1) / m), (i / n, (j + 1) / m)]; out.append(Face([B(p, *x) for x in c], [B(t, *x) for x in c], f.mat, g, None, f.d, f.keep))
        m = Mesh(out); m.boxes = list(self.boxes); return m
    def retex(self):
        """Measures the texel coordinates again after a stretch: keeps every face's corner and directions, restores 16 texels per block."""
        for f in self.f:
            n = f.normal(); a, b = f.p[1:] - f.p[0], f.uv[1:] - f.uv[0]; M, *_ = np.linalg.lstsq(b, a, rcond=None)   # du, dv in blocks
            u = M[0]; v = M[1]; lu, lv = np.linalg.norm(u) * T, np.linalg.norm(v) * T
            if lu > 1e-6 and lv > 1e-6: c = f.uv.mean(0); f.uv = f.uv * V(lu, lv)
        return self
    def paint(self, mat, where=None):
        """Same shape, other material. where(face centre, normal) -> bool picks faces."""
        m = self.copy()
        for f in m.f:
            if where is None or where(f.p.mean(0), f.normal()): f.mat = mat
        return m
    def shift(self, u, v): """Moves the pattern by texels."""; m = self.copy(); [setattr(f, 'uv', f.uv + V(u, v)) for f in m.f]; return m
    def smooth(self): """Rounded shading on smooth surfaces (vertex normals averaged)."""; return _smooth(self.copy())
    def flip(self): m = self.copy(); [(setattr(f, 'p', f.p[::-1].copy()), setattr(f, 'uv', f.uv[::-1].copy())) for f in m.f]; return m
    def twosided(self): return self + self.flip()
    def dense(self, d=2): """d times the texels, only for things seen from very near."""; m = self.copy(); [setattr(f, 'd', d) for f in m.f]; return m
    def drop(self, where): """Removes faces: where(centre, normal)."""; m = self.copy(); m.f = [f for f in m.f if not where(f.p.mean(0), f.normal())]; return m
    def volume(self): return sum(np.dot(f.p[0], np.cross(f.p[i], f.p[i + 1])) for f in self.f for i in range(1, len(f.p) - 1)) / 6
    # solids
    def cut(self, at, normal, cap=None):
        """Keeps the part behind the plane (away from normal). cap: material that closes the hole."""
        n = unit(normal); w = n @ V(*at); out, segs = [], []
        for f in self.f:
            a, b = _split(f, n, w)
            if a is not None: out.append(a)
            if a is not None and b is not None or a is not None and _onplane(a, n, w) is not None:
                e = _onplane(a, n, w)
                if e is not None: segs.append(e)
        m = Mesh(out); m.boxes = list(self.boxes)
        if cap is not None and segs:
            from shapely.geometry import MultiLineString
            from shapely.ops import polygonize, unary_union
            x = unit(np.cross(n, V(0, 1, 0) if abs(n[1]) < .9 else V(1, 0, 0))); y = np.cross(n, x); L = [[tuple(np.round((q @ x, q @ y), 5)) for q in s] for s in segs]; L = [s for s in L if s[0] != s[1]]; polys = list(polygonize(unary_union(MultiLineString(L))))
            for g in polys:
                if g.area < 1e-5: continue
                for t in _convex(g): p = np.array([x * a + y * b + n * w for a, b in t]); f = Face(p, project(p, n), cap, 0); f = f if f.normal() @ n > 0 else Face(p[::-1], project(p[::-1], n), cap, 0); m.f.append(f)
        return m
    def minus(self, o): return _csg(self, o, 'minus')
    def union(self, o): return _csg(self, o, 'union')
    def inter(self, o): return _csg(self, o, 'inter')
    def arrays(self, opaque=True):
        """Triangles (n, 9)."""
        t = [np.concatenate([f.p[0], f.p[i], f.p[i + 1]]) for f in self.f if not opaque or f.mat is None or f.mat.mode in ('solid',) for i in range(1, len(f.p) - 1)]; return _f(np.array(t).reshape(-1, 9))
    def contains(self, pts): p = _f(pts).reshape(-1, 3); t = self.arrays(False); o = np.zeros(len(p), np.uint8); lib().inside(len(t), _p(t), len(p), _p(p), _p(o)); return o > 0

def _smooth(m, which=None):
    g = {}; ns = [f.normal() for f in m.f]; k = lambda f, p: (f.sm, *np.round(p * 1024).astype(int))
    for f, n in zip(m.f, ns):
        a = np.linalg.norm(np.cross(f.p[1] - f.p[0], f.p[-1] - f.p[0])) + 1e-9
        for p in f.p: g[k(f, p)] = g.get(k(f, p), 0) + n * (a if f.sm else 1)
    for i, f in enumerate(m.f): f.n = np.array([unit(g[k(f, p)]) for p in f.p]) if f.sm and (which is None or which[i]) else None
    return m
def _split(f, n, w, eps=1e-6):
    s = f.p @ n - w
    if (s <= eps).all(): return f, None
    if (s >= -eps).all(): return None, f
    a, b = [], []; N_ = len(s)
    for i in range(N_):
        j = (i + 1) % N_
        if s[i] <= eps: a.append((f.p[i], f.uv[i]))
        if s[i] >= -eps: b.append((f.p[i], f.uv[i]))
        if s[i] < -eps and s[j] > eps or s[i] > eps and s[j] < -eps: t = s[i] / (s[i] - s[j]); q = (f.p[i] + (f.p[j] - f.p[i]) * t, f.uv[i] + (f.uv[j] - f.uv[i]) * t); a.append(q); b.append(q)
    mk = lambda l: Face([x[0] for x in l], [x[1] for x in l], f.mat, f.sm, None, f.d, f.keep) if len(l) > 2 else None
    return mk(a), mk(b)
def _onplane(f, n, w):
    s = np.abs(f.p @ n - w) < 2e-5
    if s.sum() != 2: return None
    return f.p[s]
def _csg(a, b, op):
    """Binary space partition booleans for closed meshes of moderate size (up to about 1500 faces together)."""
    sys.setrecursionlimit(max(20000, sys.getrecursionlimit()))
    def node(fs): return {'n': None, 'f': [], 'a': None, 'b': None} if not fs else build({'n': None, 'f': [], 'a': None, 'b': None}, fs)
    def parts(nd, f):
        n, w = nd['n']; s = f.p @ n - w
        if (np.abs(s) < 1e-6).all(): return ('co', f) if f.normal() @ n > 0 else ('oc', f), None, None
        x, y = _split(f, n, w); return None, x, y
    def build(nd, fs):
        if not fs: return nd
        if nd['n'] is None: f = fs[len(fs) // 2]; n = f.normal(); nd['n'] = (n, float(n @ f.p[0]))
        back, front = [], []
        for f in fs:
            c, x, y = parts(nd, f)
            if c: nd['f'].append(f); continue
            if x is not None: back.append(x)
            if y is not None: front.append(y)
        for k, l in (('b', back), ('a', front)):
            if l: nd[k] = nd[k] or {'n': None, 'f': [], 'a': None, 'b': None}; build(nd[k], l)
        return nd
    def clip(nd, fs):
        if nd['n'] is None: return list(fs)
        back, front = [], []
        for f in fs:
            c, x, y = parts(nd, f)
            if c: (front if c[0] == 'co' else back).append(f); continue
            if x is not None: back.append(x)
            if y is not None: front.append(y)
        return (clip(nd['a'], front) if nd['a'] else front) + (clip(nd['b'], back) if nd['b'] else [])
    def clipto(nd, o): nd['f'] = clip(o, nd['f']); [clipto(nd[k], o) for k in 'ab' if nd[k]]
    def inv(nd):
        nd['f'] = [Face(f.p[::-1], f.uv[::-1], f.mat, f.sm, None, f.d, f.keep) for f in nd['f']]
        if nd['n']: nd['n'] = (-nd['n'][0], -nd['n'][1])
        nd['a'], nd['b'] = nd['b'], nd['a']; [inv(nd[k]) for k in 'ab' if nd[k]]
    def allf(nd): return nd['f'] + sum((allf(nd[k]) for k in 'ab' if nd[k]), [])
    A, B = node([f.copy() for f in a.f]), node([f.copy() for f in b.f])
    if op == 'union': clipto(A, B); clipto(B, A); inv(B); clipto(B, A); inv(B); build(A, allf(B))
    elif op == 'minus': inv(A); clipto(A, B); clipto(B, A); inv(B); clipto(B, A); inv(B); build(A, allf(B)); inv(A)
    else: inv(A); clipto(B, A); inv(B); clipto(A, B); clipto(B, A); build(A, allf(B)); inv(A)
    m = Mesh(allf(A)); m.boxes = list(a.boxes); return m

# ---------------------------------------------------------------- primitives. Flat ones stand on y = 0 and are centred on x and z.
def box(w, hh, d, mat, bevel=0, top=None, front=None, bottom=None, at=(0, 0, 0)):
    """w x h x d. bevel cuts all twelve edges. top / front / bottom: other materials."""
    x, z, o = w / 2, d / 2, V(*at); b = min(bevel, w / 2.01, hh / 2.01, d / 2.01); S = {'e': (0, 1), 'w': (0, -1), 'u': (1, 1), 'd': (1, -1), 's': (2, 1), 'n': (2, -1)}; m = Mesh(); lo, hi = V(-x, 0, -z), V(x, hh, z); mt = {'u': top, 's': front, 'd': bottom}
    def add(p, mt_, n):
        p = np.array(p); f = Face(p, project(p), mt_, 0)
        if f.normal() @ n < 0: p = p[::-1].copy(); f = Face(p, project(p), mt_, 0)
        f.p = f.p + o; m.f.append(f)
    for k, (a, s) in S.items():
        u, v = [i for i in range(3) if i != a]; n = np.zeros(3); n[a] = s; p = []
        for i, j in ((0, 0), (1, 0), (1, 1), (0, 1)): q = np.zeros(3); q[a] = hi[a] if s > 0 else lo[a]; q[u] = (hi[u] - b) if i else lo[u] + b; q[v] = (hi[v] - b) if j else lo[v] + b; p.append(q)
        add(p, mt.get(k) or mat, n)
    if b > 0:
        for a in range(3):
            u, v = [i for i in range(3) if i != a]
            for i in (0, 1):
                for j in (0, 1):
                    n = np.zeros(3); n[u] = 2 * i - 1; n[v] = 2 * j - 1; p = []
                    for e, side in ((0, 0), (1, 0), (1, 1), (0, 1)): q = np.zeros(3); q[a] = hi[a] - b if e else lo[a] + b; q[u] = (hi[u] if i else lo[u]) - (0 if side == 0 else (2 * i - 1) * b); q[v] = (hi[v] if j else lo[v]) - (0 if side == 1 else (2 * j - 1) * b); p.append(q)
                    add(p, (top if top and n[1] > 0 and a != 1 and False else mat), n)
        for i in (0, 1):
            for j in (0, 1):
                for l in (0, 1): s = V(2 * i - 1, 2 * j - 1, 2 * l - 1); c = np.where(s > 0, hi, lo); add([c - s * b * V(0, 1, 1), c - s * b * V(1, 0, 1), c - s * b * V(1, 1, 0)], mat, s)
    return m
def boxes(l, mat, bevel=0): """Many boxes given as (x0, y0, z0, x1, y1, z1)."""; return sum((box(b[3] - b[0], b[4] - b[1], b[5] - b[2], mat, bevel, at=((b[0] + b[3]) / 2, b[1], (b[2] + b[5]) / 2)) for b in l), Mesh())

def surf(g, mat, sm=None, closed=False, off=(0, 0), exact=False):
    """Surface over a grid of points g[row][column], rows run down and columns to the right as seen from outside. Rows may collapse into a point."""
    g = np.asarray(g, float); R, C = g.shape[:2]; m = Mesh(); vcol = np.zeros(C - 1) + off[1]; s = newid() if sm is None else sm
    for i in range(R - 1):
        u0 = float(off[0]); si = s[i] if isinstance(s, (list, tuple)) else s
        for j in range(C - 1):
            tl, bl, br, tr = g[i, j], g[i + 1, j], g[i + 1, j + 1], g[i, j + 1]; a, b = np.linalg.norm(tr - tl) * T, np.linalg.norm(br - bl) * T; c, d = np.linalg.norm(bl - tl) * T, np.linalg.norm(br - tr) * T; w, hh = max(1, round((a + b) / 2)), max(1, round((c + d) / 2)); v0 = vcol[j]
            p = [q for q in (tl, bl, br, tr)]
            if min(a, b) < .02 or min(c, d) < .02 or abs(a - b) > max(1.2, .3 * max(a, b)): # wedge: true shape in its own frame, centred on the column
                x = unit(tr - tl + br - bl) if max(a, b) > .02 else unit(tr - tl + 1e-9); n = Face(np.array(p), np.zeros((4, 2)), None).normal(); y = np.cross(n, x); y = -y if y @ (bl + br - tl - tr) < 0 else y; o = (tl + tr) / 2; uv = [((q - o) @ x * T + u0 + w / 2, (q - o) @ y * T + v0) for q in p]; hh = max(1, round(max(z[1] for z in uv) - v0))
            else: uv = [(u0, v0), (u0, v0 + hh), (u0 + w, v0 + hh), (u0 + w, v0)]
            k = [q for q in range(4) if np.linalg.norm(p[q] - p[q - 1]) > 1e-5]
            if len(k) >= 3: m.f.append(Face([p[q] for q in k], [uv[q] for q in k], mat[i] if isinstance(mat, (list, tuple)) else mat, si))
            vcol[j] += hh; u0 += w
    return m
def lathe(prof, mat, seg=12, crease=40, arc=360, phase=None):
    """Turns a profile [(radius, y), ...] from top to bottom around y. mat: one material or one per profile step. Corners above crease degrees stay sharp."""
    pr = [V(*q) for q in prof]; ph = (-180 / seg if phase is None else phase); A = [math.radians(ph + arc * j / seg) for j in range(seg + 1)]; g = [[(r * sin(a), y, r * cos(a)) for a in A] for r, y in pr]; ids, cur = [], newid()
    for i in range(len(pr) - 1):
        if i:
            a, b = unit(pr[i] - pr[i - 1]), unit(pr[i + 1] - pr[i])
            if a @ b < cos(math.radians(crease)): cur = newid()
        ids.append(cur)
    return surf(g, mat, ids)
def cylinder(r, hh, mat, seg=12, r2=None, bevel=0, top=None, bottom=None):
    """Radius r at the bottom, r2 at the top, closed."""
    r2 = r if r2 is None else r2; b = bevel; p, k = [], []
    if r2 > 0: p.append((0, hh)); k.append(top or mat)
    if b and r2 > b: p += [(r2 - b, hh), (r2, hh - b)]; k += [mat, mat]
    else: p.append((r2, hh)); k.append(mat)
    if b and r > b: p += [(r, b), (r - b, 0)]; k += [mat, bottom or mat]
    else: p.append((r, 0)); k.append(bottom or mat)
    p.append((0, 0)); m = lathe(p, k, seg); return _disc(m)
def _disc(m):
    """Flat fans of a turned body get one continuous planar pattern."""
    for f in m.f:
        n = f.normal()
        if abs(n[1]) > .999: f.uv = project(f.p, n)
    return m
def cone(r, hh, mat, seg=12, bottom=None): return cylinder(r, hh, mat, seg, 0, 0, None, bottom)
def ring_pts(r, seg, phase=0): return [(r * cos(tau * i / seg + phase), r * sin(tau * i / seg + phase)) for i in range(seg)]
def sphere(r, mat, seg=12, rings=8, ry=None, cutoff=0.):
    """Centred ball, ry: other half height. cutoff 0..1: leaves out the lower part (.5 = dome, open below)."""
    ry = r if ry is None else ry; e = pi * (1 - cutoff); return lathe([(r * sin(e * i / rings) if 0 < i and (i < rings or cutoff) else 0, ry * cos(e * i / rings)) for i in range(rings + 1)], mat, seg, 91)
def dome(r, mat, seg=12, rings=5, ry=None, base=True): m = sphere(r, mat, seg, rings, ry, .5); return m + disc(r, mat, seg, up=False) if base else m
def disc(r, mat, seg=12, up=True, y=0):
    p = np.array([(r * sin(tau * (i - .5) / seg), y, r * cos(tau * (i - .5) / seg)) for i in range(seg)]); p = p if up else p[::-1]; return Mesh([Face(p, project(p), mat, 0)])
def _frames(path, closed=False, up=None):
    P = np.asarray(path, float); n = len(P); d = [unit((P[(i + 1) % n] - P[i - 1]) if closed or 0 < i < n - 1 else (P[1] - P[0]) if i == 0 else P[-1] - P[-2]) for i in range(n)]
    x = unit(np.cross(V(*up) if up is not None else (V(0, 1, 0) if abs(d[0][1]) < .9 else V(1, 0, 0)), d[0])); out = []
    for i in range(n):
        if up is not None and np.linalg.norm(np.cross(V(*up), d[i])) > .05: x = unit(np.cross(V(*up), d[i]))
        else: x = unit(x - d[i] * (x @ d[i]))
        out.append((P[i], x, np.cross(d[i], x), d[i]))
    return out
def sweep(section, path, mat, closed=False, caps=True, up=None, scale=None, smooth=True, turn=0, capmat=None):
    """Pulls a section [(right, up), ...] (counter-clockwise when the path comes towards you) along a path. up keeps it upright. scale: number or (a, b) per path point. turn: degrees over the length."""
    fr = _frames(path, closed, up); k = len(section); S = np.asarray(section, float); g = []; L = np.cumsum([0] + [np.linalg.norm(fr[i + 1][0] - fr[i][0]) for i in range(len(fr) - 1)]); corr = 0
    if closed and up is None: # spread the leftover roll of the transported frame
        a, b = fr[-1], fr[0]; x = unit(a[1] - b[3] * (a[1] @ b[3])); corr = math.atan2(np.cross(x, b[1]) @ b[3], x @ b[1])
    for i, (o, x, y, d) in enumerate(fr):
        s = 1 if scale is None else scale[i]; s = V(s, s) if np.isscalar(s) else V(*s); t = math.radians(turn) * L[i] / max(L[-1], 1e-9) + corr * i / len(fr); q = S * s; q = np.column_stack([q[:, 0] * cos(t) - q[:, 1] * sin(t), q[:, 0] * sin(t) + q[:, 1] * cos(t)]); g.append([o + x * a + y * b for a, b in q] + [o + x * q[0][0] + y * q[0][1]])
    if closed: g.append(g[0])
    g = np.array(g); m = Mesh(); ids = []; cur = newid(); first = cur # columns: the section, one smoothing group between its hard corners
    area = sum(S[i][0] * S[(i + 1) % k][1] - S[(i + 1) % k][0] * S[i][1] for i in range(k)); G = g if area < 0 else g[:, ::-1]
    m = surf(G[::-1] if False else G, mat, 1)
    # Outside is outside: every side face against the middle of its own stretch of the path. (The volume of a pipe without its ends depends on where the origin lies: short pipes far from it came out inside out and were then dropped as unseen.)
    mid = [(g[i][:-1].mean(0) + g[i + 1][:-1].mean(0)) / 2 for i in range(len(g) - 1)]; row = (lambda i, f: mid[i // k]) if len(m.f) == k * len(mid) else (lambda i, f: min(mid, key=lambda q: ((q - f.p.mean(0)) ** 2).sum()))
    if sum((f.normal() @ (f.p.mean(0) - row(i, f))) * np.linalg.norm(np.cross(f.p[2] - f.p[0], f.p[-1] - f.p[1])) for i, f in enumerate(m.f)) < 0: m = surf(G[:, ::-1], mat, 1)
    dirs = [unit(S[(i + 1) % k] - S[i]) for i in range(k)]; hard = [(dirs[i] @ dirs[i - 1]) < cos(math.radians(65)) for i in range(k)]
    gid = newid()
    for f in m.f: f.sm = gid
    if any(hard) or not smooth: # separate groups per side
        rows = len(g) - 1; per = len(m.f) // rows if rows else 0
        if per == k:
            base = [newid() for _ in range(k)]; seq = list(range(k)); lab = []; c = 0
            for i in seq:
                if i and hard[i]: c += 1
                lab.append(c)
            if not hard[0]: lab = [0 if q == c else q for q in lab]
            m.f = [f for f in m.f]; order = m.f[0].p[0]
            for q, f in enumerate(m.f):
                j = q % k; mid = f.p.mean(0); f.sm = base[lab[_side(f, g, S, q // k, k)] % k]
    if caps and not closed:
        for r, sgn in ((g[0][:-1], -1), (g[-1][:-1], 1)):
            d = fr[0][3] * -1 if sgn < 0 else fr[-1][3]; p = r if Face(r, r[:, :2], None).normal() @ d > 0 else r[::-1]
            if np.linalg.norm(r[0] - r[len(r) // 2]) > 1e-4: m.f += _flat(p, capmat or (mat if not isinstance(mat, (list, tuple)) else mat[0]))
    return m
def _side(f, g, S, i, k): a = np.linalg.norm(g[i][:-1, None] - f.p[None], axis=2).min(1); near = np.argsort(a)[:2]; lo, hi = sorted(near); return hi if (lo, hi) == (0, k - 1) else lo
def _flat(p, mat, sm=0):
    """Any planar outline as convex faces."""
    from shapely.geometry import Polygon
    p = np.asarray(p, float); n = Face(p, p[:, :2], None).normal(); e = np.roll(p, -1, 0) - p; q = np.roll(e, -1, 0)
    if ((np.cross(e, q) @ n) > -1e-9).all(): return [Face(p, project(p, n), mat, sm)]
    x = unit(np.cross(n, V(0, 1, 0) if abs(n[1]) < .9 else V(1, 0, 0))); y = np.cross(n, x); o = p[0]; out = []
    for t in _convex(Polygon([((v - o) @ x, (v - o) @ y) for v in p])): r = np.array([o + x * a + y * b for a, b in t]); f = Face(r, project(r, n), mat, sm); out.append(f if f.normal() @ n > 0 else Face(r[::-1], project(r[::-1], n), mat, sm))
    return out
def _convex(poly):
    """Splits a shapely polygon (holes allowed) into few convex rings."""
    import shapely
    ts = [list(t.exterior.coords)[:3] for t in shapely.constrained_delaunay_triangles(poly).geoms]; R = lambda q: (round(q[0], 6), round(q[1], 6)); out = []
    for t in ts:
        t = [R(q) for q in t]; a = (t[1][0] - t[0][0]) * (t[2][1] - t[0][1]) - (t[1][1] - t[0][1]) * (t[2][0] - t[0][0])
        if abs(a) > 1e-9: out.append(t if a > 0 else t[::-1])
    ok = lambda r: all((r[(i + 1) % len(r)][0] - r[i][0]) * (r[(i + 2) % len(r)][1] - r[(i + 1) % len(r)][1]) - (r[(i + 1) % len(r)][1] - r[i][1]) * (r[(i + 2) % len(r)][0] - r[(i + 1) % len(r)][0]) > -1e-9 for i in range(len(r)))
    edges = {}; alive = dict(enumerate(out))
    for i, r in alive.items():
        for j in range(len(r)): edges[(r[j], r[(j + 1) % len(r)])] = i
    for e in sorted(edges, key=lambda e: -((e[0][0] - e[1][0]) ** 2 + (e[0][1] - e[1][1]) ** 2)):
        i, j = edges.get(e), edges.get((e[1], e[0]))
        if i is None or j is None or i == j: continue
        a, b = alive[i], alive[j]; q = a.index(e[1]); a = a[q:] + a[:q]; w = b.index(e[0]); b = b[w:] + b[:w]; r = a + b[1:-1]
        if len(set(r)) == len(r) and ok(r):
            alive[i] = r; del alive[j]; edges.pop(e); edges.pop((e[1], e[0]))
            for q in range(len(r)): edges[(r[q], r[(q + 1) % len(r)])] = i
    return list(alive.values())
def _ccw(p): p = [V(*q) for q in p]; a = sum(p[i][0] * p[(i + 1) % len(p)][1] - p[(i + 1) % len(p)][0] * p[i][1] for i in range(len(p))); return p if a > 0 else p[::-1]
def _inset(p, b):
    n = len(p); out = []
    for i in range(n):
        a, c = unit(p[i] - p[i - 1]), unit(p[(i + 1) % n] - p[i]); na, nc = V(-a[1], a[0]), V(-c[1], c[0]); m = unit(na + nc) if np.linalg.norm(na + nc) > 1e-6 else na; out.append(p[i] + m * min(b / max(m @ na, .35), b * 2.2))
    return out
def extrude(outline, depth, mat, side=None, bevel=0, holes=(), back=True, crease=35):
    """Outline [(x, y), ...] or a shapely polygon pulled along +z from 0 to depth. bevel slants the front edge."""
    from shapely.geometry import Polygon
    if hasattr(outline, 'geoms'): return sum((extrude(q, depth, mat, side, bevel, (), back, crease) for q in outline.geoms), Mesh())
    if hasattr(outline, 'exterior'): holes = [list(q.coords)[:-1] for q in outline.interiors]; outline = list(outline.exterior.coords)[:-1]
    side = side or mat; m = Mesh(); ring = [_ccw(outline)] + [_ccw(q)[::-1] for q in holes]; inner = [_inset(r, bevel) if bevel else r for r in ring]
    def flat(rs, z, front):
        for t in _convex(Polygon(rs[0], rs[1:]).buffer(0)) if len(rs) > 1 or len(rs[0]) > 4 else [[tuple(q) for q in rs[0]]]:
            p = np.array([(a, b, z) for a, b in t]); p = p if front else p[::-1]; m.f.append(Face(p, project(p, V(0, 0, 1 if front else -1)), mat, 0))
    flat(inner, depth, True)
    if back: flat(ring, 0, False)
    for r, q in zip(ring, inner):
        n = len(r); per = 0; sid = newid()
        for i in range(n):
            j = (i + 1) % n; a, c = unit(r[i] - r[i - 1]), unit(r[j] - r[i]); sid = sid if a @ c > cos(math.radians(crease)) else newid(); l = max(1, round(np.linalg.norm(r[j] - r[i]) * T)); z1 = depth - bevel; x0, y0 = r[i]; x1, y1 = r[j]
            p = [(x0, y0, z1), (x0, y0, 0), (x1, y1, 0), (x1, y1, z1)]; dz = max(1, round(z1 * T)); m.f.append(Face(p, [(per, 0), (per, dz), (per + l, dz), (per + l, 0)], side, sid))
            if bevel: p = np.array([(*q[i], depth), (x0, y0, z1), (x1, y1, z1), (*q[j], depth)]); m.f.append(Face(p, project(p), side, sid + 10 ** 7))
            per += l
    return m
def tube(path, r, mat, seg=6, closed=False, caps=True, radii=None, turn=0, up=None):
    """Round pipe along points. radii: factor per point."""
    return sweep(ring_pts(r, seg, pi / seg), path, mat, closed, caps, up, radii, True, turn)
def torus(R_, r, mat, seg=16, tseg=6, arc=360):
    n = seg; p = [(R_ * sin(math.radians(arc) * i / n), 0, R_ * cos(math.radians(arc) * i / n)) for i in range(n + (arc < 360))]; return tube(p, r, mat, tseg, arc >= 360, up=(0, 1, 0))
def curve(pts, n=6, closed=False):
    """Smooth path through points (Catmull-Rom), n steps between two of them."""
    P = [V(*p) for p in pts]; k = len(P); out = []; g = (lambda i: P[i % k]) if closed else (lambda i: P[min(max(i, 0), k - 1)])
    for i in range(k if closed else k - 1):
        a, b, c, d = g(i - 1), g(i), g(i + 1), g(i + 2)
        for j in range(n): t = j / n; out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return out if closed else out + [P[-1]]
def sag(a, b, drop, n=8): """Hanging line between two points."""; a, b = V(*a), V(*b); return [a + (b - a) * i / n - V(0, 4 * drop * (i / n) * (1 - i / n), 0) for i in range(n + 1)]
def helix(r, hh, turns, n=12, r2=None): r2 = r if r2 is None else r2; k = int(n * turns); return [((r + (r2 - r) * i / k) * sin(tau * turns * i / k), hh * i / k, (r + (r2 - r) * i / k) * cos(tau * turns * i / k)) for i in range(k + 1)]
def cord(a, b, drop, mat=None, r=.045, n=9, seg=6): return tube(sag(a, b, drop, n), r, mat or rope(), seg)
def chain(a, b, drop, mat=None, size=.12, r=.022):
    P = sag(a, b, drop, 40); L = np.cumsum([0] + [np.linalg.norm(P[i + 1] - P[i]) for i in range(40)]); n = max(2, round(L[-1] / (size * .72))); m = Mesh(); mat = mat or iron()
    ln = tube([(sin(t) * size * .3, cos(t) * size * .5, 0) for t in np.linspace(0, tau, 7)[:-1]], r, mat, 4, True)
    for i in range(n):
        s = L[-1] * (i + .5) / n; j = min(39, int(np.searchsorted(L, s) - 1)); d = P[j + 1] - P[j]; q = P[j] + d * ((s - L[j]) / (L[j + 1] - L[j])); m += (ln.rot('y', 90) if i % 2 else ln).aim(d).at(*q)
    return m
def sheet(fn, nu, nv, mat, thick=.02, back=None, rim=True):
    """Cloth: fn(s, t) -> point, s left to right and t top to bottom, 0..1, seen from the front."""
    g = np.array([[fn(j / nu, i / nv) for j in range(nu + 1)] for i in range(nv + 1)], float); du = np.gradient(g, axis=1); dv = np.gradient(g, axis=0); n = np.cross(dv, du); n /= np.linalg.norm(n, axis=2, keepdims=True) + 1e-9; a, b = g + n * thick / 2, g - n * thick / 2; m = surf(a, mat) + surf(b[:, ::-1], back or mat)
    if rim and thick > .004:
        for x, y in ((a[-1], b[-1]), (b[0], a[0])): m += surf([x, y], mat)
        for x, y in ((b[:, 0], a[:, 0]), (a[:, -1], b[:, -1])): m += surf(np.stack([x, y], 1), mat)
    return m
def curtain(w, hh, mat, folds=5, depth=.12, gather=0., thick=.03, nv=4):
    """Hanging cloth with folds, top edge at y = h. gather 0..1 pulls it in at two thirds like a tie."""
    def f(s, t): k = 1 - gather * math.exp(-((t - .62) / .22) ** 2); return ((s - .5) * w * k, hh * (1 - t), depth * (.45 + .55 * t) * sin(s * folds * tau) * (.6 + .4 * k))
    return sheet(f, folds * 4, nv, mat, thick)
def flag(w, hh, mat, wave=.12, waves=1.2, nu=8, nv=3, back=None): """Flying from x = 0 to w, top at y = h."""; return sheet(lambda s, t: (s * w, hh * (1 - t) - .12 * hh * s * s, wave * s ** .7 * sin(s * waves * tau + t * .8)), nu, nv, mat, .02, back)
def drape(w, d, drop, mat, folds=6, over=.06):
    """Table cloth: covers w x d at y = 0 and hangs down by drop in folds."""
    per = []; N_ = folds * 4; 
    for i in range(N_ * 4):
        s, k = i % N_ / N_, i // N_; c = [(-w / 2, d / 2), (w / 2, d / 2), (w / 2, -d / 2), (-w / 2, -d / 2)]; a, b = V(*c[k]), V(*c[(k + 1) % 4]); q = a + (b - a) * s; nn = V((b - a)[1], -(b - a)[0]); nn = -unit(nn) if unit(nn) @ q < 0 else unit(nn); per.append((q, nn, sin(s * folds * tau)))
    rows = [[(q[0] + n[0] * (over * t * (1 + f)), -drop * t * (1 + .05 * f), q[1] + n[1] * (over * t * (1 + f))) for q, n, f in per + per[:1]] for t in (0, .12, .5, 1)]; m = surf(rows, mat); m += surf(np.array(rows)[:, ::-1] * V(.995, 1, .995), mat); p = np.array([(-w / 2, 0, -d / 2), (-w / 2, 0, d / 2), (w / 2, 0, d / 2), (w / 2, 0, -d / 2)]); return m + quad(p, mat)
def frame(w, hh, prof, mat):
    """Moulding around an opening w x h with mitred corners, standing on y = 0 below its lower rail, back at z = 0. prof: [(outward, z), ...] from the inner edge over the front to the outer back edge. mat: one, or one per step."""
    o = max(a for a, _ in prof); g = [] # each profile point runs round the opening
    for a, z in prof: x, y0, y1 = w / 2 + a, o - a, o + hh + a; g.append([(-x, y0, z), (x, y0, z), (x, y1, z), (-x, y1, z)])
    m = Mesh(); v = 0
    for i in range(len(prof) - 1):
        a, b = np.array(g[i], float), np.array(g[i + 1], float); W = max(1, round(math.hypot(prof[i + 1][0] - prof[i][0], prof[i + 1][1] - prof[i][1]) * T)); mt = mat[i] if isinstance(mat, (list, tuple)) else mat
        for k in range(4): # bottom, right, top, left
            j = (k + 1) % 4; d = unit(a[j] - a[k]) if np.linalg.norm(a[j] - a[k]) > 1e-9 else unit(b[j] - b[k]); f = Face([a[k], b[k], b[j], a[j]], [((q @ d) * T, v if n < 2 else v + W) for q, n in ((a[k], 0), (b[k], 2), (b[j], 2), (a[j], 0))], mt, 0); m.f.append(f)
        v += W
    return m
def arch(w, hh, depth, thick, mat, seg=10, foot=True, side=None):
    """Round arch: opening w wide, h high to its crown, wall thick around it, centred, standing on y = 0."""
    r = w / 2; s = max(0, hh - r); out = [(r + thick, 0)] if foot else []; inn = [(r, 0)] if foot else []
    out += [((r + thick) * cos(pi * i / seg), s + (r + thick) * sin(pi * i / seg)) for i in range(seg + 1)]; inn += [(r * cos(pi * i / seg), s + r * sin(pi * i / seg)) for i in range(seg + 1)]
    if foot: out.append((-r - thick, 0)); inn.append((-r, 0))
    m = Mesh(); n = len(out); z = depth / 2; u = 0; so, si = newid(), newid()
    for i in range(n - 1):
        a, b, c, d = V(*out[i]), V(*out[i + 1]), V(*inn[i]), V(*inn[i + 1])
        if np.linalg.norm(a - b) < 1e-6: continue
        for zz, flip in ((z, 0), (-z, 1)): p = np.array([(*a, zz), (*b, zz), (*d, zz), (*c, zz)]); p = p[::-1] if flip else p; m.f.append(Face(p, project(p), side or mat, 0))
        l = max(1, round(np.linalg.norm(a - b) * T)); li = max(1, round(np.linalg.norm(c - d) * T)); D = max(1, round(depth * T)); m.f.append(Face([(*a, z), (*a, -z), (*b, -z), (*b, z)], [(0, u), (D, u), (D, u + l), (0, u + l)], mat, so)); m.f.append(Face([(*d, z), (*d, -z), (*c, -z), (*c, z)], [(0, u + li), (D, u + li), (D, u), (0, u)], mat, si)); u += l
    for a, c in ((out[0], inn[0]), (inn[-1], out[-1])): p = np.array([(c[0], c[1], z), (c[0], c[1], -z), (a[0], a[1], -z), (a[0], a[1], z)]); m.f += [f if f.normal()[1] < 0 else Face(p[::-1], project(p[::-1]), mat, 0) for f in [Face(p, project(p), mat, 0)]]
    return m
def stairs(n, w, rise, run, mat, side=None, open_=False, tread=None):
    """n steps climbing towards -z (north), first step at z = 0."""
    m = Mesh()
    for i in range(n): y = rise * i; m += box(w, rise if not open_ else min(rise, .12), run, side or mat, top=tread or mat, at=(0, y if not open_ else y + rise - min(rise, .12), -run * (i + .5))) if open_ else box(w, rise * (i + 1), run, side or mat, top=tread or mat, at=(0, 0, -run * (i + .5)))
    return m
def spiral(r0, r1, hh, turns, steps, mat, thick=.12, pole=None):
    """Spiral stair around the y axis, climbing with rising angle."""
    m = cylinder(r0, hh + .9, pole or mat, 10, bevel=.04); da = tau * turns / steps
    for i in range(steps): a, b = da * i, da * (i + 1.12); o = [(r0 * .8 * sin(a), r0 * .8 * cos(a)), (r1 * sin(a), r1 * cos(a)), (r1 * sin((a + b) / 2), r1 * cos((a + b) / 2)), (r1 * sin(b), r1 * cos(b)), (r0 * .8 * sin(b), r0 * .8 * cos(b))]; m += extrude([(x, -z) for x, z in o], thick, mat).rot('x', -90).at(0, hh * (i + 1) / steps - thick, 0)
    return m
FONTS = {'hand': 'hand.ttf', 'bold': 'hand_bold.ttf', 'marker': 'marker.ttf'}
def outline(text, font='marker', size=1., steps=3, spacing=0.):
    """Text as shapely polygons, baseline at y = 0, centred on x. size: height of a capital in blocks. font: hand, bold, marker or a .ttf path."""
    from fontTools.ttLib import TTFont
    from fontTools.pens.recordingPen import DecomposingRecordingPen
    from shapely.geometry import Polygon, MultiPolygon
    from shapely.ops import unary_union
    from shapely import affinity
    F = TTFont(ASSETS + '/font/' + FONTS[font] if font in FONTS else font); gs, cm = F.getGlyphSet(), F.getBestCmap(); x = 0; out = []; cap = None
    def rings(g):
        pen = DecomposingRecordingPen(gs); gs[g].draw(pen); rs, cur = [], []
        for op, a in pen.value:
            if op == 'moveTo': cur = [a[0]]
            elif op == 'lineTo': cur.append(a[0])
            elif op == 'qCurveTo':
                pts = list(a); on = cur[-1] if cur else None
                for i in range(len(pts) - 1): c = pts[i]; e = pts[-1] if i == len(pts) - 2 else ((pts[i][0] + pts[i + 1][0]) / 2, (pts[i][1] + pts[i + 1][1]) / 2); s = cur[-1]; cur += [((1 - t) ** 2 * s[0] + 2 * t * (1 - t) * c[0] + t * t * e[0], (1 - t) ** 2 * s[1] + 2 * t * (1 - t) * c[1] + t * t * e[1]) for t in [q / steps for q in range(1, steps + 1)]]
            elif op == 'curveTo': s = cur[-1]; a1, a2, a3 = a; cur += [tuple((1 - t) ** 3 * s[k] + 3 * t * (1 - t) ** 2 * a1[k] + 3 * t * t * (1 - t) * a2[k] + t ** 3 * a3[k] for k in (0, 1)) for t in [q / steps for q in range(1, steps + 1)]]
            elif op in ('closePath', 'endPath') and len(cur) > 2: rs.append(cur); cur = []
        return rs
    def poly(rs):
        P = None
        for r in sorted((Polygon(r).buffer(0) for r in rs), key=lambda q: -q.area): P = r if P is None else (P.difference(r) if P.contains(r.representative_point()) else P.union(r))
        return P
    H_ = poly(rings(cm[ord('H')])).bounds; k = size / (H_[3] - H_[1])
    for ch in text:
        g = cm.get(ord(ch)); 
        if g is None: x += F['head'].unitsPerEm * .3; continue
        r = rings(g)
        if r: out.append(affinity.translate(poly(r), x, 0))
        x += F['hmtx'][g][0] + spacing / k
    U = unary_union(out); b = U.bounds; U = affinity.scale(affinity.translate(U, -(b[0] + b[2]) / 2, 0), k, k, origin=(0, 0)); U = U.simplify(size * .008); return U if hasattr(U, 'geoms') else MultiPolygon([U])
def letters(text, size=1., depth=.2, mat=None, side=None, font='marker', bevel=0, steps=3, back=True, spacing=0.):
    """Solid letters standing on y = 0, front at z = depth / 2."""
    return extrude(outline(text, font, size, steps, spacing), depth, mat or painted('#ffcc33'), side, bevel, back=back).at(0, 0, -depth / 2)
def tray(w, hh, d, wall, mat, inner=None, bevel=0):
    """Open box: crate, planter, drawer."""
    i = inner or mat; x, z = w / 2, d / 2; m = box(w, wall, d, mat, at=(0, 0, 0)); return m + boxes([(-x, wall, z - wall, x, hh, z), (-x, wall, -z, x, hh, -z + wall), (-x, wall, -z + wall, -x + wall, hh, z - wall), (x - wall, wall, -z + wall, x, hh, z - wall)], mat, bevel)

# ---------------------------------------------------------------- collision
def skin(mesh, res=.25, most=128):
    """Boxes that follow the surface closely, for heroes people shoot past: cells the surface runs through, joined without filling anything in. Coarser cells until most is enough."""
    P = []
    for f in mesh.f:
        for i in range(1, len(f.p) - 1): a, u, v = f.p[0], f.p[i] - f.p[0], f.p[i + 1] - f.p[0]; k = max(2, int(math.ceil(max(np.linalg.norm(u), np.linalg.norm(v)) / res * 5)) + 1); s, t = np.meshgrid(np.linspace(0, 1, k), np.linspace(0, 1, k)); q = s + t <= 1 + 1e-9; P.append(a + s[q][:, None] * u + t[q][:, None] * v)
    P = np.vstack(P); lo = P.min(0) - 1e-4
    while True:
        I = np.floor((P - lo) / res).astype(int); n = I.max(0) + 1; g = np.zeros(n, bool); g[tuple(I.T)] = True; left = g.copy(); own = np.full(n, -1); k = 0
        for c in np.argwhere(g):
            if not left[tuple(c)]: continue
            best = None
            for order in ((1, 0, 2), (0, 2, 1), (2, 1, 0)):
                a, b = list(c), [v + 1 for v in c]
                for x in order:
                    while b[x] < n[x]:
                        e, h = list(a), list(b); e[x], h[x] = b[x], b[x] + 1
                        if not left[e[0]:h[0], e[1]:h[1], e[2]:h[2]].all(): break
                        b[x] += 1
                v = np.prod(np.subtract(b, a)); best = (v, a, b) if best is None or v > best[0] else best
            _, a, b = best; w = tuple(slice(p, q) for p, q in zip(a, b)); left[w] = False; own[w] = k; k += 1
        if k <= most: break
        res *= 1.12
    o = own[tuple(I.T)]; A, B = np.full((k, 3), 9e9), np.full((k, 3), -9e9); np.minimum.at(A, o, P); np.maximum.at(B, o, P); t = np.maximum(0, .06 - (B - A)) / 2
    return [tuple(round(float(v), 3) for v in (*a, *b)) for a, b in zip(A - t, B + t)]
def fit(mesh, res=.25, most=16, thin=True):
    """A few boxes around the shape. res: cell size in blocks. thin: also counts surfaces without a volume."""
    lo, hi = mesh.bounds(); n = np.maximum(1, np.ceil((hi - lo) / res - 1e-6)).astype(int); st = (hi - lo) / n; ax = [lo[i] + st[i] * (np.arange(n[i]) + .5) for i in range(3)]; X = np.stack(np.meshgrid(*ax, indexing='ij'), -1).reshape(-1, 3); g = mesh.contains(X).reshape(n)
    pts, raw = [], [] # points on the surface, close enough to touch every cell
    for f in mesh.f:
        inn = f.normal() * st.min() * .02
        for i in range(1, len(f.p) - 1): a, u, v = f.p[0] - inn, f.p[i] - f.p[0], f.p[i + 1] - f.p[0]; k = max(2, int(math.ceil(max(np.linalg.norm(u), np.linalg.norm(v)) / st.min() * 2)) + 1); s, t = np.meshgrid(np.linspace(0, 1, k), np.linspace(0, 1, k)); o = s + t <= 1.0001; q = a + s[o][:, None] * u + t[o][:, None] * v; pts.append(q + (q.mean(0) - q) * .02); raw.append(q + inn)
    P, RW = np.vstack(pts), np.vstack(raw); I_ = np.clip(((P - lo) / st).astype(int), 0, n - 1)
    if thin: c = np.zeros(n, int); np.add.at(c, tuple(I_.T), 1); g |= c >= 3
    def grab(g):
        left = g.copy(); out = []
        while left.any():
            best = None
            for s in ([tuple(q) for q in np.argwhere(left)[::max(1, int(left.sum()) // 60)]]):
                for order in ((0, 2, 1), (1, 0, 2), (2, 1, 0)):
                    a, b = list(s), [q + 1 for q in s]
                    for x in order:
                        for d in (1, -1):
                            while True:
                                c, e = list(a), list(b)
                                if d > 0: c[x], e[x] = b[x], b[x] + 1
                                else: c[x], e[x] = a[x] - 1, a[x]
                                if c[x] < 0 or e[x] > g.shape[x] or not g[c[0]:e[0], c[1]:e[1], c[2]:e[2]].all(): break
                                if d > 0: b[x] += 1
                                else: a[x] -= 1
                    k = left[a[0]:b[0], a[1]:b[1], a[2]:b[2]].sum()
                    if best is None or k > best[0]: best = (k, a, b)
            _, a, b = best; left[a[0]:b[0], a[1]:b[1], a[2]:b[2]] = False; out.append((V(*a), V(*b)))
        return out
    B = grab(g); vol = lambda a, b: float(np.prod(b - a))
    while len(B) > most:
        c = [(vol(np.minimum(a[0], b[0]), np.maximum(a[1], b[1])) - vol(*a) - vol(*b), i, j) for i, a in enumerate(B) for j, b in enumerate(B) if i < j]; _, i, j = min(c); m = (np.minimum(B[i][0], B[j][0]), np.maximum(B[i][1], B[j][1])); B = [x for k, x in enumerate(B) if k not in (i, j) and not ((x[0] >= m[0]).all() and (x[1] <= m[1]).all())] + [m]
    out = []
    for a, b in B: # tighten to the surface inside
        s = ((I_ >= a) & (I_ < b)).all(1); q = RW[s]; l, u = lo + a * st, lo + b * st; l, u = (np.maximum(l, q.min(0)) if len(q) else l), (np.minimum(u, q.max(0)) if len(q) else u); u = np.maximum(u, l + .02); out.append(tuple(round(float(x), 3) for x in (*l, *u)))
    return out

# ---------------------------------------------------------------- baking and export
class Ctx: pass
_grids = {}
def _grid(W, H):
    if (W, H) not in _grids: fu, fv = np.meshgrid(np.arange(W), np.arange(H)); fu, fv = fu.ravel(), fv.ravel(); _grids[W, H] = fu, fv, np.column_stack([fu + .5, fv + .5]), np.column_stack([fu + .5, fv + .5, np.ones(W * H)])
    return _grids[W, H]
def _affine(t, p):
    """Texel (x, y, 1) -> position."""
    if len(t) <= 4:
        a, b = t[1] - t[0], t[-1] - t[0]; d = a[0] * b[1] - a[1] * b[0]
        if abs(d) > 1e-6 and (len(t) == 3 or abs(t[2] - t[1] - b).max() < .05):
            u, v = p[1] - p[0], p[-1] - p[0]
            if len(t) == 4: u, v = (u + p[2] - p[3]) / 2, (v + p[2] - p[1]) / 2; o = p.mean(0); c = t.mean(0)
            else: o, c = p[0], t[0]
            x, y = (u * b[1] - v * a[1]) / d, (v * a[0] - u * b[0]) / d; return np.array([x, y, o - x * c[0] - y * c[1]])
    return np.linalg.lstsq(np.column_stack([t, np.ones(len(t))]), p, rcond=None)[0]
def bake(meshes, ao=True, rays=20, dist=.7, ground=True, hidden=True):
    """[(mesh, seed)] -> per mesh a list of (face, chart array (H, W, 4), uv inside the chart in texels). Drops faces nobody can see."""
    L = lib(); F, rows = [], []; per = {}
    for mi, (m, seed) in enumerate(meshes):
        E = {}; N_ = [f.normal() for f in m.f]; KS = list(map(tuple, np.round(np.vstack([f.p for f in m.f]) * 2048).astype(int).tolist())) if m.f else []; ks = []; at = 0; mid = [f.p.mean(0) for f in m.f]
        for f in m.f: ks.append(KS[at:at + len(f.p)]); at += len(f.p)
        for i, k in enumerate(ks):
            for j in range(len(k)): E.setdefault((k[j], k[(j + 1) % len(k)]), i)
        for i, f in enumerate(m.f):
            n = N_[i]; uv = f.uv * f.d; lo, hi = uv.min(0), uv.max(0); rect = len(uv) == 4 and (np.minimum(np.abs(uv - lo), np.abs(uv - hi)).max() < .02)
            if rect: o = np.round(lo); size = np.maximum(1, np.round(hi - lo)).astype(int); loc = (uv - lo) / np.maximum(hi - lo, 1e-9) * size
            else: o = np.floor(lo + 1e-3); size = np.maximum(1, np.ceil(hi - o - 1e-3)).astype(int); loc = np.minimum(uv - o, size)
            W, H = int(size[0]), int(size[1])
            if W * H > 1 << 20: raise ValueError('a face of %d x %d texels: split it or give it .dense(.5)' % (W, H))
            fu, fv, q, q1 = _grid(W, H); M = _affine(loc, f.p); pos = q1 @ M
            if not rect: # texels outside the outline take the nearest inside place, so occlusion and light do not bleed
                c = loc.mean(0); inn = np.ones(len(q), bool); a = loc; b = np.roll(loc, -1, 0); s = np.sign(sum(a[:, 0] * b[:, 1] - b[:, 0] * a[:, 1])) or 1
                for x, y in zip(a, b): inn &= s * ((y[0] - x[0]) * (q[:, 1] - x[1]) - (y[1] - x[1]) * (q[:, 0] - x[0])) > 0
                if not inn.all():
                    t = np.ones(len(q))
                    for x, y in zip(a, b):
                        nn = s * V(-(y - x)[1], (y - x)[0]); den = (q - c) @ nn; num = (x - c) @ nn; g = den < -1e-9; t[g] = np.minimum(t[g], num / den[g])
                    qq = c + (q - c) * np.clip(t, 0, 1)[:, None] * .98; pos = np.column_stack([qq, np.ones(len(q))]) @ M
            e = np.full(len(q), 99.); kk = np.full(len(q), 99.); K = ks[i]
            for j in range(len(K)):
                o2 = E.get((K[(j + 1) % len(K)], K[j]))
                if o2 is None or o2 == i or (f.sm and m.f[o2].sm == f.sm): continue
                if n @ N_[o2] > .72: continue
                a, b = loc[j], loc[(j + 1) % len(K)]; d = b - a; l = math.hypot(*d)
                if l < 1e-6: continue
                r = np.abs((q[:, 0] - a[0]) * d[1] - (q[:, 1] - a[1]) * d[0]) / l + .5 - .02
                if (mid[o2] - (f.p[j] + f.p[(j + 1) % len(K)]) / 2) @ n < 0: e = np.minimum(e, r)
                else: kk = np.minimum(kk, r)
            F.append((mi, f, W, H, loc, len(q))); rows.append((pos, np.repeat(n[None], len(q), 0), fu, fv, fu + int(o[0]), fv + int(o[1]), e, kk, np.full(len(q), i + seed * 7919), np.full(len(q), W), np.full(len(q), H)))
    if not F: return []
    C = [np.concatenate([r[k] for r in rows]) for k in range(11)]; ends = np.cumsum([0] + [f[5] for f in F]); occ = np.zeros(len(C[2])); drop = set()
    if ao or hidden:
        start = 0
        for mi, (m, _) in enumerate(meshes):
            n = len(m.f); a, b = ends[start], ends[start + n]; t = m.arrays(); p, q = _f(C[0][a:b]), _f(C[1][a:b]); o, s = np.zeros(b - a, np.float32), np.ones(b - a, np.float32)
            if len(t) and b > a: g = int(ground and abs(m.bounds()[0][1]) < .02); L.occlusion(len(t), _p(t), len(p), _p(p), _p(q), rays, ctypes.c_float(dist), g, _p(o), _p(s))
            occ[a:b] = np.clip(o * 1.15 - .08, 0, 1) if ao else 0
            if hidden and len(t):
                sus = [i for i in range(start, start + n) if not F[i][1].keep and s[ends[i] - a:ends[i + 1] - a].max() == 0]
                if sus:
                    ix = np.concatenate([np.arange(ends[i] - a, ends[i + 1] - a) for i in sus]); p2, q2 = _f(p[ix]), _f(q[ix]); o2, s2 = np.zeros(len(ix), np.float32), np.zeros(len(ix), np.float32); L.occlusion(len(t), _p(t), len(ix), _p(p2), _p(q2), 160, ctypes.c_float(dist), 0, _p(o2), _p(s2)); at = 0
                    for i in sus:
                        c = F[i][5]
                        if s2[at:at + c].max() == 0: drop.add(i)
                        at += c
            start += n
    col = np.zeros((len(occ), 4)); by = {}
    for i, f in enumerate(F):
        if i not in drop: by.setdefault(id(f[1].mat), []).append(i)
    for l in by.values():
        mat = F[l[0]][1].mat; ix = np.concatenate([np.arange(ends[i], ends[i + 1]) for i in l]); c = Ctx(); c.x, c.y, c.z = C[0][ix].T; c.nx, c.ny, c.nz = C[1][ix].T; c.fu, c.fv, c.u, c.v, c.e, c.k, c.f, c.W, c.H = (C[k][ix] for k in range(2, 11)); c.ao = occ[ix]; c.d = F[l[0]][1].d; col[ix] = mat.rgba(c)
    out = [[] for _ in meshes]; col = (np.clip(col, 0, 1) * 255 + .5).astype(np.uint8)
    for i, (mi, f, W, H, loc, _) in enumerate(F):
        if i not in drop: out[mi].append((f, col[ends[i]:ends[i + 1]].reshape(H, W, 4), loc))
    return out
def pack(charts, most=2048):
    """Shelf packing of arrays with one texel of repeated border. Equal charts share their place. Returns (image, places)."""
    seen, order, keys = {}, [], []
    for a in charts:
        k = (a.shape, a.tobytes()); keys.append(k)
        if k not in seen: seen[k] = None; order.append((k, a))
    tone = lambda a: int(a[..., :3].mean(axis=(0, 1)) @ (1, 1.5, .8)) // 24; order.sort(key=lambda q: (-q[1].shape[0], tone(q[1]), -q[1].shape[1])); area = sum((a.shape[0] + 2) * (a.shape[1] + 2) for _, a in order); wide = max([a.shape[1] + 2 for _, a in order] + [16]); s = 16 # like colours side by side: the game's two mip levels mix neighbours
    while s < wide: s *= 2
    while True:
        for W, H in ((s, s // 2), (s, s)) if s >= 32 else ((s, s),):
            if W * H < area * .98 or W < wide: continue
            sh, y, ok = [], 0, True
            for k, a in order:
                h_, w_ = a.shape[0] + 2, a.shape[1] + 2; b = min((q for q in sh if q[2] >= h_ and W - q[1] >= w_), key=lambda q: q[2], default=None)
                if b is None or b[2] > h_ * 1.35 + 2 and y + h_ <= H:
                    if y + h_ > H:
                        if b is None: ok = False; break
                    else: b = [y, 0, h_]; sh.append(b); y += h_
                seen[k] = (b[1] + 1, b[0] + 1); b[1] += w_
            if ok:
                im = np.zeros((H, W, 4), np.uint8)
                for k, a in order: x, y = seen[k]; im[y - 1:y + a.shape[0] + 1, x - 1:x + a.shape[1] + 1] = np.pad(a, ((1, 1), (1, 1), (0, 0)), 'edge')
                return spread(im), [seen[k] for k in keys]
        s *= 2
        if s > most: raise ValueError('charts do not fit into %d x %d: use more sheets' % (most, most))
def spread(im):
    """Fills unused texels with their nearest neighbour, for the mip levels."""
    e = im[..., 3] == 0
    if e.any() and not e.all():
        from scipy.ndimage import distance_transform_edt as edt
        i = edt(e, return_distances=False, return_indices=True); q = im[tuple(i)]; free = np.ones(im.shape[:2], bool); im = np.where((e & free)[..., None], q, im) if not (im[..., 3][~e] < 250).any() else im
    return im
def num(v, d): s = '%.*f' % (d, v); s = s.rstrip('0').rstrip('.') if '.' in s else s; return '0' if s in ('-0', '') else s

def unstack(faces):
    """Faces of one mesh that lie on each other in one plane would flicker. Small ones on top of large ones come .006 forward, on the underside and the back they go .006 in. Returns one offset per face."""
    so = ROOT + '/out/mesh/fit.so'; src = [ROOT + '/tools/preview/fit.c', ROOT + '/tools/preview/bvh.h']
    if not os.path.exists(so) or os.path.getmtime(so) < max(map(os.path.getmtime, src)): os.makedirs(os.path.dirname(so), exist_ok=True); tmp = '%s.%d' % (so, os.getpid()); subprocess.run(['gcc', '-O3', '-march=native', '-w', '-shared', '-fPIC', '-o', tmp, src[0], '-lm'], check=True); os.replace(tmp, so)
    T_ = [(np.concatenate([f.p[0], f.p[i], f.p[i + 1]]), k) for k, f in enumerate(faces) if f.mat.mode != 'translucent' for i in range(1, len(f.p) - 1)]; off = np.zeros((len(faces), 3))
    if not T_: return off
    A = np.ascontiguousarray([t for t, _ in T_], np.float64); I = np.ascontiguousarray([k for _, k in T_], np.int32); out = np.zeros((40000, 2), np.int32); n = ctypes.CDLL(so).layers(len(A), _p(A), _p(I), ctypes.c_double(.0045), ctypes.c_double(5e-5), 40000, _p(out)); nb = {}
    for a, b in out[:n].tolist(): nb.setdefault(a, set()).add(b); nb.setdefault(b, set()).add(a)
    area = lambda f: np.linalg.norm(sum(np.cross(f.p[i] - f.p[0], f.p[i + 1] - f.p[0]) for i in range(1, len(f.p) - 1))); lo = np.vstack([f.p for f in faces]).min(0); lev = {}
    for k in sorted(nb, key=lambda k: (-area(faces[k]), k)):
        used = {lev[j] for j in nb[k] if j in lev}; l = 0
        while l in used: l += 1
        lev[k] = l; q = faces[k].normal(); back = q[1] < -.99 and faces[k].p[:, 1].min() < lo[1] + .02 or q[2] < -.99 and faces[k].p[:, 2].min() < lo[2] + .02; off[k] = q * l * (-.006 if back else .006)
    return off
class Kit:
    """Collects the meshes of one map and writes meshes and textures."""
    def __init__(self, map, out=OUT, ao=True, quiet=False): self.map, self.out, self.ao, self.quiet, self.items = map, out, ao, quiet, {}
    def add(self, name, mesh, collision=None, sheet='sheet', budget=3000, ground=True, hidden=True, res=.25, most=16, dist=.7):
        """collision: None = the boxes set with .solid(...), 'fit' = found from the shape, 'skin' = close to the surface with many boxes, or a list of boxes. sheet: meshes with the same sheet share a texture."""
        b = fit(mesh, res, most) if collision == 'fit' else skin(mesh, res, most) if collision == 'skin' else list(collision) if collision is not None else list(mesh.boxes); self.items[name] = dict(mesh=mesh, col=b, sheet=sheet, budget=budget, ground=ground, hidden=hidden, dist=dist); return mesh
    def write(self):
        sheets = {}; bad = []
        for n, i in self.items.items(): sheets.setdefault(i['sheet'], []).append(n)
        md, td = '%s/scenery/%s' % (self.out, self.map), '%s/textures/scenery/%s' % (self.out, self.map); os.makedirs(md, exist_ok=True); os.makedirs(td, exist_ok=True)
        for sh, names in sheets.items():
            baked = [bake([(self.items[n]['mesh'], zlib.crc32(n.encode()) % 9973)], self.ao, ground=self.items[n]['ground'], hidden=self.items[n]['hidden'], dist=self.items[n]['dist'])[0] for n in names]; im, pl = pack([c for b in baked for _, c, _ in b]); H, W = im.shape[:2]; Image.fromarray(im).save('%s/%s.png' % (td, sh), optimize=True); at = 0
            fine = {n for n in names if self.items[n]['mesh'].f and np.ptp(self.items[n]['mesh'].points(), 0).max() < .5}
            for n, b in zip(names, baked):
                g = {}; it = self.items[n]
                off = unstack([f for f, _, _ in b])
                for (f, c, loc), o_ in zip(b, off):
                    if o_.any(): f = f.copy(); f.p = f.p + o_
                    x, y = pl[at]; at += 1; e = .01; q = np.column_stack([np.clip(loc[:, 0], e, c.shape[1] - e) + x, np.clip(loc[:, 1], e, c.shape[0] - e) + y]) / (W, H); nn = f.n if f.n is not None else np.repeat(f.normal()[None], len(f.p), 0); mode = f.mat.mode; mode = 'cutout' if mode == 'solid' and (c[..., 3] < 128).any() else mode; l = g.setdefault((mode, f.n is not None), []); m = len(f.p)
                    for i in range(1, m - 1, 2):
                        r = np.round([f.p[j] for j in (0, i, i + 1, min(i + 2, m - 1))], 3 if n not in fine else 5); cr = np.cross(r[2] - r[0], r[3] - r[1])
                        if np.linalg.norm(cr) > 2e-6 and cr @ nn[0] > 0: l.append([(f.p[j], q[j], nn[j]) for j in (0, i, i + 1, min(i + 2, m - 1))])
                s = '{"groups":[' + ',\n'.join('{"texture":"paintedprophunt:scenery/%s/%s","mode":"%s","smooth":%s,"vertices":[%s]}' % (self.map, sh, k[0], str(k[1]).lower(), ','.join(','.join([*(num(v, 3 if n not in fine else 5) for v in p), *(num(v, 5) for v in t), *(num(v, 3) for v in o)]) for q in l for p, t, o in q)) for k, l in sorted(g.items())) + '],\n"collision":%s}\n' % json.dumps([[round(float(v), 4) for v in c] for c in it['col']]).replace(' ', '')
                open('%s/%s.json' % (md, n), 'w').write(s); r = check('%s/%s.json' % (md, n), it['budget'], (W, H)); bad += ['%s: %s' % (n, e) for e in r['errors']]
                if not self.quiet: print('%-24s %5d quads  %2d boxes  %5.0f KB  %s%s' % (n, r['quads'], len(it['col']), len(s) / 1024, 'x'.join('%.2f' % v for v in r['size']), ''.join('\n   ! ' + e for e in r['errors'] + r['warnings'])))
            if not self.quiet: print('  texture %s/%s.png %dx%d' % (self.map, sh, W, H))
        if bad: raise SystemExit('\n'.join(bad))
def check(path, budget=3000, tex=None):
    """Validates a mesh file against the contract."""
    d = json.load(open(path)); er, wa, q, lo, hi = [], [], 0, np.full(3, 1e9), np.full(3, -1e9)
    for g in d['groups']:
        a = np.array(g['vertices'], float)
        if a.size % 32: er.append('vertex count is not a multiple of four'); continue
        a = a.reshape(-1, 4, 8); q += len(a); p, uv, n = a[..., :3], a[..., 3:5], a[..., 5:]; ok = np.isfinite(a).all()
        if not ok: er.append('NaN or infinite numbers')
        if g['mode'] not in ('solid', 'cutout', 'translucent', 'glow'): er.append('unknown mode ' + g['mode'])
        if np.abs(p).max() > 96: er.append('reaches more than 96 blocks from its origin')
        lo, hi = np.minimum(lo, p.min((0, 1))), np.maximum(hi, p.max((0, 1)))
        if uv.min() < 0 or uv.max() > 1: er.append('uv outside 0..1')
        c = np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0]) + np.cross(p[:, 2] - p[:, 0], p[:, 3] - p[:, 0]); l = np.linalg.norm(c, axis=1); w = (c * n.mean(1)).sum(1)
        if (w < -1e-7).any(): er.append('%d faces wound against their normal' % (w < -1e-7).sum())
        if (l < 2e-7).any(): wa.append('%d faces without area' % (l < 2e-7).sum())
        if (np.abs(np.linalg.norm(n, axis=2) - 1) > .02).any(): er.append('normals are not unit length')
        f = '%s/textures/%s.png' % (path.split('/scenery/')[0], g['texture'].split(':')[1])
        if not os.path.exists(f): er.append('missing texture ' + f)
        else:
            s = Image.open(f).size
            if any(v & (v - 1) for v in s): er.append('texture size %dx%d is no power of two' % s)
            if max(s) > 2048: er.append('texture larger than 2048')
    if q > 6000: er.append('%d quads, the game refuses more than 6000' % q)
    elif q > budget: er.append('%d quads, budget is %d' % (q, budget))
    for b in d['collision']:
        if len(b) != 6 or any(b[i] >= b[i + 3] for i in range(3)): er.append('bad collision box %s' % b)
    if len(d['collision']) > 256: er.append('more than 256 collision boxes')
    elif len(d['collision']) > 32: wa.append('%d collision boxes' % len(d['collision']))
    return dict(quads=q, size=[round(float(v), 2) for v in hi - lo] if q else [0, 0, 0], errors=er, warnings=wa)
def outward(mesh):
    """Share of faces of a closed mesh that point outwards; 1.0 is right."""
    c = np.array([f.p.mean(0) + f.normal() * .002 for f in mesh.f]); return 1 - mesh.contains(c).mean()
