#!/usr/bin/env python3
"""Does every mesh fit? Tests each placed piece, text and picture of a map against the real block models, the props and all other pieces.
  fit.py --map museum [--piece bench] [--sizes] [--shots out/fit] [--strict]        --map desk for the lobby, or the folder of a map in another checkout
OVERLAP  a part lies more than 0.005 inside a block, a prop or another mesh, or swallows a block. Moving pieces are followed over their whole path.
FLUSH    a face lies within 0.004 of a visible block face or of another mesh's face and looks the same way: it flickers. Contact back to back is fine.
FLOATS   nothing within 0.03 of the piece: no floor, wall, ceiling or mesh that itself stands. Free: things that bob or orbit, texts, and things more than 3 blocks from everything.
FEET     it stands, but some of its lowest points have nothing under them.
WALL     a picture is not on the face of full blocks, or blocks stand within 0.13 in front of it.
Light (translucent faces) crosses air only: it may touch but not enter blocks or meshes; shading laid flat on a floor may run under the feet of other meshes.
Findings more than 8 blocks outside the play area (horizon, sea, sky) are only listed.
No list of exceptions. PASS means none of these. --sizes: real size of every mesh kind. --shots: a close-up of each finding. --strict: exit code 1 on findings."""
import argparse, collections, ctypes, math, os, subprocess, sys
import numpy as np
import build as B, mapdata, scenery
from shapes import Shapes, obb
import render
D_ = ctypes.c_double; p_ = lambda a: a.ctypes.data_as(ctypes.c_void_p); d64 = lambda a: np.ascontiguousarray(a, np.float64); i32 = lambda a: np.ascontiguousarray(a, np.int32)
TOL, NEAR, PLANE = .005, .03, .004
def lib():
    so = B.ROOT + '/out/preview/fit.so'; src = [B.HERE + '/fit.c', B.HERE + '/bvh.h']
    if not os.path.exists(so) or os.path.getmtime(so) < max(map(os.path.getmtime, src)): os.makedirs(os.path.dirname(so), exist_ok=True); t = '%s.%d' % (so, os.getpid()); subprocess.run(['gcc', '-O3', '-march=native', '-w', '-shared', '-fPIC', '-o', t, src[0], '-lm'], check=True); os.replace(t, so)
    l = ctypes.CDLL(so); l.grid.restype = ctypes.c_void_p; return l
L = lib()
def tris(q):
    """Quads (n, 4, 3) -> triangles (m, 9) without empty ones."""
    q = np.asarray(q, float).reshape(-1, 4, 3); t = np.concatenate([q[:, [0, 1, 2]], q[:, [0, 2, 3]]]).reshape(-1, 9); return d64(t[np.linalg.norm(np.cross(t[:, 3:6] - t[:, :3], t[:, 6:] - t[:, :3]), axis=1) > 1e-9])
_kind = {}
def cropped(v, tex):
    """Cutout quads (n, 4, 5: position and uv) reduced to their opaque part."""
    from PIL import Image
    a = np.array(Image.open(tex).convert('RGBA'))[..., 3] if os.path.exists(tex) else np.full((1, 1), 255); out = []; g = (np.arange(24) + .5) / 24; S, U = np.meshgrid(g, g); B_ = lambda q, x, y: (q[0] * (1 - x) + q[1] * x) * (1 - y) + (q[3] * (1 - x) + q[2] * x) * y
    for q in v:
        uv = B_(q[:, None, None, 3:], S[..., None], U[..., None]); o = a[np.clip((uv[..., 1] * a.shape[0]).astype(int), 0, a.shape[0] - 1), np.clip((uv[..., 0] * a.shape[1]).astype(int), 0, a.shape[1] - 1)] > 127
        if o.any(): c, d = np.nonzero(o.any(0))[0], np.nonzero(o.any(1))[0]; x0, x1, y0, y1 = c[0] / 24, (c[-1] + 1) / 24, d[0] / 24, (d[-1] + 1) / 24; out.append([B_(q[:, :3], *w) for w in ((x0, y0), (x1, y0), (x1, y1), (x0, y1))])
    return np.array(out).reshape(-1, 4, 3)
def kind(id):
    """Triangles of a mesh and which of them are translucent."""
    if id not in _kind:
        T, M = [], []
        for g in mapdata.mesh(id)['groups']:
            v = np.array(g['vertices'], float).reshape(-1, 4, 8); t = tris(cropped(v[..., :5], '%s/textures/%s.png' % (mapdata.ASSETS, g['texture'].split(':')[-1])) if g['mode'] == 'cutout' else v[..., :3]); T.append(t); M.append(np.full(len(t), g['mode'] == 'translucent'))
        _kind[id] = d64(np.concatenate(T)), np.concatenate(M)
    return _kind[id]
class Piece:
    def __init__(s, i, what, name, at, T, yaw=0, pitch=0, scale=1, motion=None, light=None): s.light = np.zeros(len(T), bool) if light is None else light; s.decal = np.zeros(len(T), bool); s.i, s.what, s.name, s.pos, s.T, s.yaw, s.pitch, s.scale, s.m = i, what, name, np.array(at, float), T, yaw, pitch, scale, motion or {}; s.found = []; s.rest = s.pose(0); s.lo, s.hi = s.rest.reshape(-1, 3).min(0), s.rest.reshape(-1, 3).max(0); s.sweep()
    def __str__(s): return '%s %s @ %s' % (s.what, s.name, ','.join('%g' % round(v, 2) for v in s.pos))
    @property
    def moving(s): return s.m.get('type', 'none') != 'none'
    def pose(s, t, sel=None):
        """The engine's Sway.apply, for some triangles or all."""
        P = (s.T if sel is None else s.T[sel]).reshape(-1, 3) * s.scale; m = s.m; ty = m.get('type')
        if ty and ty != 'none':
            wave = math.sin(math.tau * (t / m.get('seconds', 4) + m.get('phase', 0))); turn = ((t * m.get('degrees_per_second', 20) / 360 + m.get('phase', 0)) % 1 * 360) if ty in ('spin', 'orbit') else m.get('degrees', 15) * wave if ty == 'swing' else 0; ax = m.get('axis', 'z' if ty == 'swing' else 'y'); R = np.eye(3)
            if ty != 'bob':
                a = -math.radians(turn); c, n = math.cos(a), math.sin(a); R = np.array({'x': [[1, 0, 0], [0, c, -n], [0, n, c]], 'y': [[c, 0, n], [0, 1, 0], [-n, 0, c]], 'z': [[c, -n, 0], [n, c, 0], [0, 0, 1]]}[ax]); pv = np.array(m.get('pivot', (0, 0, 0)), float); r = m.get('radius', 0)
                if ty == 'orbit': P = P + (0, 0, r) if ax == 'y' else P @ R + (0, r, 0)   # round x and z it stays upright
                P = (P - pv) @ R.T + pv
            P = P + (0, m.get('height', .2 if ty == 'bob' else 0) * wave, 0)
        return d64(mapdata.turned(P, s.yaw, s.pitch, 1, s.pos).reshape(-1, 9))
    def sweep(s):
        """Top speed of every triangle, length of a cycle, box of the whole path."""
        s.a, s.b = s.lo, s.hi
        if not s.moving: return
        m = s.m; ty = m['type']; P = s.T.reshape(-1, 3) * s.scale; h = m.get('height', .2 if ty == 'bob' else 0); sec = m.get('seconds', 4); w = abs(math.radians(m.get('degrees_per_second', 20))) if ty in ('spin', 'orbit') else math.radians(m.get('degrees', 15)) * math.tau / sec if ty == 'swing' else 0
        ax = m.get('axis', 'z' if ty == 'swing' else 'y'); q = P - np.array(m.get('pivot', (0, 0, 0)), float); k = [i for i in range(3) if 'xyz'[i] != ax]; r = m.get('radius', 0) if ty == 'orbit' else 0; far = (np.linalg.norm(q[:, k], axis=1) if ty != 'orbit' or ax == 'y' else 0 * q[:, 0]) + abs(r)
        s.v = d64((far * w + abs(h) * math.tau / sec).reshape(-1, 3).max(1)); s.cycle = 360 / abs(m.get('degrees_per_second', 20)) if ty in ('spin', 'orbit') else sec
        if h and ty in ('spin', 'orbit'): s.cycle = max(s.cycle, sec)
        n = 48; X = np.concatenate([s.pose(s.cycle * i / n).reshape(-1, 3) for i in range(n)]); e = s.v.max() * s.cycle / n / 2; s.a, s.b = X.min(0) - e, X.max(0) + e
class Fit:
    def __init__(self, name):
        d = mapdata.load(name); self.d, self.m = d, d.m; m = d.m; self.bk = bk = Shapes(); st = [bk.solid(n, p) if n != 'minecraft:air' else [] for n, p in d.keys]; self.off = i32(np.cumsum([0] + [len(b) for b in st])); self.box = d64([b for l in st for b in l] or [[0] * 15]); self.lo = np.array(d.lo, float); self.g = np.ascontiguousarray(d.g)
        self.names = [n.split(':')[1] for n, _ in d.keys]; ents, self.ents = [], []; dr = m.get('dressing', {}); el = list(d.ents) + dr.get('props', []) + [e for e in dr.get('npcs', []) if e.get('behavior', 'stand') != 'wander']
        for e in el:
            for b in bk.prop(dict(e, nbt=e.get('nbt') or {}, yaw=e.get('yaw', 0))): ents.append([b[0] - self.lo[0], b[1] - self.lo[1], b[2] - self.lo[2], *b[3:]]); self.ents.append(e['type'].split(':')[-1])
        for f in m.get('doors', []) + dr.get('moving', []): # sliding blocks: every box drawn out along its way
            mo = f['motion']
            if mo.get('type') != 'slide': continue
            a, b = np.minimum(f['region']['from'], f['region']['to']), np.maximum(f['region']['from'], f['region']['to']); dv = np.array(B.DIR[mo['direction']], float); ds = mo.get('distance') or int((b - a + 1)[np.argmax(np.abs(dv))])
            for x in range(a[0], b[0] + 1):
                for y in range(a[1], b[1] + 1):
                    for z in range(a[2], b[2] + 1):
                        n, p = d.at(x, y, z)
                        for c in bk.solid(n, p) if n != 'minecraft:air' else []: c = list(c); k = int(np.argmax([abs(np.dot(c[3 + 3 * i:6 + 3 * i], dv)) for i in range(3)])); c[12 + k] += ds / 2; ents.append([*(np.array(c[:3]) + (x, y, z) - self.lo + dv * ds / 2), *c[3:]]); self.ents.append('moving ' + f.get('id', 'feature'))
        self.ent = d64(ents or [[0] * 15]); ny, nz, nx = self.g.shape; self.G = ctypes.c_void_p(L.grid(nx, ny, nz, p_(self.g), p_(self.off), p_(self.box), len(ents), p_(self.ent)))
        qs = [[q for q in bk.state(n, p)] if n != 'minecraft:air' and n.split(':')[1] not in ('barrier', 'light') else [] for n, p in d.keys]; self.qoff = i32(np.cumsum([0] + [len(l) for l in qs])); c = np.array([q[:9] for l in qs for q in l] or [[0] * 9], float); self.quad = d64(np.concatenate([c[:, :3], c[:, :3] + c[:, 6:9], c[:, :3] + c[:, 3:6] + c[:, 6:9], c[:, :3] + c[:, 3:6]], 1)); self.cull = i32([q[17] for l in qs for q in l] or [-1]); self.opq = np.array([B.opaque(n, p) if n != 'minecraft:air' else 0 for n, p in d.keys], np.uint8); self.glass = np.array(['glass' in n for n in self.names], np.uint8)
        # a quad turned the wrong way round would hide real flicker: use the normal the renderer has
        nn = np.array([q[18:21] for l in qs for q in l] or [[0, 1, 0]], float); f = self.quad.reshape(-1, 4, 3); w = np.cross(f[:, 1] - f[:, 0], f[:, 2] - f[:, 0]); fl = (w * nn).sum(1) < 0; f[fl] = f[fl][:, ::-1]; self.quad = d64(f.reshape(-1, 12))
        P = self.P = []
        for i, s in enumerate(m.get('scenery', [])): P.append(Piece(i, 'mesh', s['mesh'], s['pos'], kind(s['mesh'])[0], s.get('yaw', 0), s.get('pitch', 0), s.get('scale', 1), s.get('motion'), kind(s['mesh'])[1]))
        for i, t in enumerate(m.get('texts', [])): so = scenery.Soup(); so.text(**dict(t, pos=(0, 0, 0), yaw=0, pitch=0)); f = np.concatenate([r['f'] for r in so.q]).astype(float); P.append(Piece(i, 'text', repr(t['text'].replace('\n', ' / ')), t['pos'], d64(np.concatenate([f[:, :3], f[:, :3] + f[:, 3:6], f[:, :3] + f[:, 6:9]], 1)), t.get('yaw', 0), t.get('pitch', 0), 1, t.get('motion') or ({'type': 'spin', 'axis': 'y', 'degrees_per_second': 90} if t.get('billboard') else None)))
        self.o = np.tile(self.lo, 3)
        for p in P: # shading laid on a floor or wall: translucent, along the axes, all corners on blocks
            l = np.nonzero(p.light)[0]
            if p.moving or not len(l): continue
            t = p.rest[l].reshape(-1, 3, 3); n = np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]); n /= np.linalg.norm(n, axis=1, keepdims=True); v = (t + (t.mean(1, keepdims=True) - t) * .02).reshape(-1, 3); ok = np.zeros(len(v), bool); e = .001; ok[self.touch(np.concatenate([v, v + (e, 0, 0), v + (0, e, e)], 1), .06, True)[0][:, 0]] = True; p.decal[l] = ok.reshape(-1, 3).all(1) & (np.abs(n).max(1) > .999)
    def name(self, h): x, y, z, k = h; return self.ents[k] if x < 0 else '%s at %d,%d,%d' % (self.names[self.g[y, z, x]], *(np.array((x, y, z)) + self.lo.astype(int)))
    bix, bv = np.zeros((20000, 5), np.int32), np.zeros((20000, 5))
    def touch(self, T, grow, first=False, most=20000):
        T = np.ascontiguousarray(T - self.o, np.float64)
        if first: most = len(T) + 1
        if len(self.bix) < most: self.bix, self.bv = np.zeros((most, 5), np.int32), np.zeros((most, 5))
        ix, v = self.bix, self.bv; n = L.touch(self.G, len(T), p_(T), p_(d64(np.broadcast_to(grow, len(T)))), int(first), most, p_(ix), p_(v)); ix, v = ix[:n].copy(), v[:n].copy(); v[:, 2:] += self.lo; return ix, v
    def add(self, p, kind_, text, at, size=0.): p.found.append((kind_, text, tuple(at), float(size)))
    def blocks(self, p):
        area = lambda T: np.linalg.norm(np.cross(T[:, 3:6] - T[:, :3], T[:, 6:] - T[:, :3]), axis=1).sum() / 2; hits = collections.defaultdict(lambda: [0., 0., None]); bodies = set()
        def take(ix, v, k=1.):
            for a, b in zip(ix, v):
                if b[0] <= TOL and self.half(a) > 0: continue
                h = hits[tuple(a[1:])]; h[1] += b[1] * k
                if h[2] is None or b[0] > h[0]: h[0], h[2] = b[0], b[2:]
        if p.moving:
            st = [(0., p.cycle)]; ns = max(1, math.ceil(p.v.max() * p.cycle / .5)); st = [(p.cycle * i / ns, p.cycle * (i + 1) / ns, None) for i in range(ns)]; n = 0
            while st and n < 6000:
                a, b, sel = st.pop(); n += 1; sel = np.arange(len(p.T)) if sel is None else sel; T = p.pose((a + b) / 2, sel); g = p.v[sel] * (b - a) / 2; ix, _ = self.touch(T, g - TOL, True)
                if not len(ix): continue
                k = np.unique(ix[:, 0]); sel = sel[k]; ix, v = self.touch(T[k], -TOL); take(ix, v, 0)
                if p.v[sel].max() * (b - a) / 2 > .004 and len(hits) < 30: st += [(a, (a + b) / 2, sel), ((a + b) / 2, b, sel)]
        else: ix, v = self.touch(p.rest, -TOL); take(ix, v)
        # whole blocks inside a shape
        if p.what == 'mesh':
            a, b = np.floor(p.lo - self.lo).astype(int), np.ceil(p.hi - self.lo).astype(int); a = np.maximum(a, 0); b = np.minimum(b, np.array(self.g.shape)[[2, 0, 1]]); C, K = [], []
            if (b > a).all():
                for y, z, x in np.argwhere(self.g[a[1]:b[1], a[2]:b[2], a[0]:b[0]] > 0):
                    x, y, z = x + a[0], y + a[1], z + a[2]; s = self.g[y, z, x]
                    for k in range(self.off[s], self.off[s + 1]):
                        if (x, y, z, k) not in hits:
                            c = self.box[k][:3] + (x, y, z) + self.lo
                            if ((c > p.lo) & (c < p.hi)).all(): C.append(c); K.append((x, y, z, k))
            if C:
                C = d64(C); o = np.zeros(len(C), np.uint8); L.inner(len(p.rest), p_(p.rest), len(C), p_(C), p_(o)); C2, K2 = C[o > 0], [k for k, q in zip(K, o) if q]
                if len(C2):
                    C2 = d64(C2); w = np.zeros(len(C2)); L.winding(len(p.rest), p_(p.rest), len(C2), p_(C2), p_(w)); inn = [(k, c) for k, c, q in zip(K2, C2, w) if q > .6]
                    if inn: self.add(p, 'OVERLAP', 'holds %d whole block parts inside: %s' % (len(inn), ', '.join(sorted({self.name(k) for k, _ in inn})[:3])), inn[0][1], .5)
        if hits:
            l = sorted(hits.items(), key=lambda q: -q[1][0]); sh = 100 * sum(h[1] for _, h in l) / max(area(p.rest), 1e-9); by = collections.OrderedDict()
            for k, h in l: by.setdefault(self.ents[k[3]] if k[0] < 0 else self.names[self.g[k[1], k[2], k[0]]], (k, h))
            self.add(p, 'OVERLAP', '%.3f deep in %s%s%s' % (l[0][1][0], self.name(l[0][0]), '' if p.moving else ', %.1f%% of its surface is inside blocks' % sh, '; also ' + ', '.join('%s %.3f' % (self.name(k), h[0]) for k, h in list(by.values())[1:4]) if len(by) > 1 else ' and %d more parts' % (len(l) - 1) if len(l) > 1 else ''), l[0][1][2], l[0][1][0])
        # flicker
        T = d64(p.rest - self.o); ix, v = np.zeros((4000, 4), np.int32), np.zeros(4000); n = L.flush(self.G, p_(self.qoff), p_(self.quad), p_(self.cull), p_(self.opq), p_(self.glass), len(T), p_(T), D_(PLANE), 4000, p_(ix), p_(v))
        if n and not (p.moving and p.m['type'] != 'spin'): k = int(np.argmax(v[:n])); self.add(p, 'FLUSH', '%.3f m2 in one plane with %s' % (v[:n].sum(), self.name((*ix[k, 1:4], 0))), p.rest[ix[k, 0]].reshape(3, 3).mean(0), v[:n].sum() / 10)
    def beyond(self, at): b = self.m.get('play') or self.m['bounds']; return ((np.array(at) < np.minimum(b['from'], b['to']) - 8) | (np.array(at) > np.maximum(b['from'], b['to']) + 9))[[0, 2]].any()
    def half(self, a): b = (self.ent if a[1] < 0 else self.box)[a[4]][12:]; return min(b)
    def pairs(self, first=None):
        P = self.P; self.near = collections.defaultdict(set); r = np.zeros(10)
        def pair(A, C, far):
            """A, C: triangles and sort (0 body, 1 light, 2 laid-on shading). Light may not run into bodies; laid-on shading may run under them; light in light is only brighter."""
            o = [0., None, 1e9, 0., None]
            for i in (0, 1, 2):
                for j in (0, 1, 2):
                    a, c = d64(A[0][A[1] == i]), d64(C[0][C[1] == j])
                    if not len(a) or not len(c): continue
                    L.pair(len(a), p_(a), len(c), p_(c), D_(far), D_(PLANE), D_(TOL), 0, p_(r))
                    if i + j < 2 and r[0] > max(o[0], TOL): o[0], o[1] = r[0], r[1:4].copy()
                    if i * j == 0 and r[5]: o[3] += r[5]; o[4] = r[6:9].copy()
                    o[2] = min(o[2], r[4])
            return o
        memo = {}
        def near_(s, a, b):
            n = 64; e = s.v * s.cycle / n / 2 + .01; k = np.zeros(len(s.T), bool)
            for j in range(n): X = s.pose(s.cycle * (j + .5) / n).reshape(-1, 3, 3); k |= ((X.max(1) + e[:, None] >= a) & (X.min(1) - e[:, None] <= b)).all(1)
            return k
        for i, p in enumerate(P[:first]):
            for iq in range(i + 1, len(P)):
                q = P[iq]
                if (p.a > q.b + NEAR).any() or (q.a > p.b + NEAR).any(): continue
                a, b = np.maximum(p.a, q.a) - .5, np.minimum(p.b, q.b) + .5; sort = lambda s: s.light * 1 + s.decal
                def cut(s, t):
                    if s.moving: # only what comes near at any time
                        if (id(s), iq, i) not in memo: memo[id(s), iq, i] = np.nonzero(near_(s, a, b))[0]
                        sel = memo[id(s), iq, i]; T = s.pose(t, sel)
                    else: sel = None; T = s.rest
                    k = ((T.reshape(-1, 3, 3).max(1) >= a) & (T.reshape(-1, 3, 3).min(1) <= b)).all(1); return T[k], (sort(s) if sel is None else sort(s)[sel])[k]
                worst = (0., None); same = p.moving and q.moving and p.m == q.m and p.yaw == q.yaw and p.pitch == q.pitch and (p.m['type'] == 'bob' or np.allclose(p.pos[[0, 2]], q.pos[[0, 2]]) and p.m.get('axis', 'y') == 'y')
                if not (p.moving or q.moving) or same:
                    o = pair(cut(p, 0), cut(q, 0), NEAR)
                    if o[2] <= NEAR: self.near[i].add(iq); self.near[iq].add(i)
                    if o[1] is not None: worst = (o[0], o[1])
                    if o[3] > 2e-3: self.add(p, 'FLUSH', '%.3f m2 in one plane with %s' % (o[3], q), o[4], o[3] / 10)
                else: # step as far as nothing can have met
                    v = (p.v.max() if p.moving else 0) + (q.v.max() if q.moving else 0); end = max(p.cycle if p.moving else 0, q.cycle if q.moving else 0) * (2 if p.moving and q.moving and abs(p.cycle - q.cycle) > 1e-6 else 1); t, n, bad = 0., 0, 0
                    if p.moving and q.moving and {p.m['type'], q.m['type']} == {'spin', 'orbit'} and p.m.get('degrees_per_second', 20) == q.m.get('degrees_per_second', 20) and np.allclose(p.pos, q.pos) and p.m.get('axis', 'y') == q.m.get('axis', 'y') != 'y' and p.yaw == q.yaw: o_ = p if p.m['type'] == 'orbit' else q; v = math.radians(abs(o_.m['degrees_per_second'])) * np.linalg.norm(o_.T.reshape(-1, 3) * o_.scale, axis=1).max() # a cabin only turns against its wheel
                    while t < end and n < 5000 and bad < 12:
                        n += 1; o = pair(cut(p, t), cut(q, t), .5); dist = min(o[2], .5)
                        if t == 0 and dist <= NEAR: self.near[i].add(iq); self.near[iq].add(i)
                        if o[1] is not None:
                            bad += 1
                            if o[0] > worst[0]: worst = (o[0], o[1])
                        t += max(dist, .05 if o[1] is not None else .02) / v
                if worst[1] is None:
                    for x, y in ((p, q), (q, p)): # one swallowed by the other without touching
                        V_ = x.rest[~x.light].reshape(-1, 3); V_ = V_[((V_ > y.lo) & (V_ < y.hi)).all(1)]
                        if not len(V_) or y.what != 'mesh': continue
                        V_ = d64(np.unique(V_, axis=0)); V_ = d64(V_[::max(1, len(V_) // 60)]); w = np.zeros(len(V_)); L.winding(len(y.rest), p_(y.rest), len(V_), p_(V_), p_(w)); k = int(np.argmax(w))
                        if w[k] > .6 and not self.skin(V_[w > .6], y): worst = (.1, V_[k]); break
                if worst[1] is not None: self.add(p, 'OVERLAP', '%.3f deep in %s' % (worst[0], q), worst[1], worst[0])
    def skin(self, V_, y):
        """All of these points only touch the surface."""
        e = 2e-4; T = d64(np.concatenate([V_, V_ + (e, 0, 0), V_ + (0, 0, e)], 1)); r = np.zeros(10)
        for t in T[:12]:
            L.pair(1, p_(d64(t[None])), len(y.rest), p_(y.rest), D_(.02), D_(0), D_(TOL), 0, p_(r))
            if r[4] > TOL: return False
        return True
    def stand(self, first=None):
        P = self.P; held = set()
        for i, p in enumerate(P):
            if len(self.touch(p.rest, NEAR, True)[0]): held.add(i)
        st = list(held)
        while st:
            for j in self.near[st.pop()]:
                if j not in held: held.add(j); st.append(j)
        for i, p in enumerate(P[:first]):
            if p.what == 'text': continue
            if i not in held and p.m.get('type') not in ('bob', 'orbit'):
                far = next((g for g in (.05, .1, .2, .5, 1, 2, 3) if len(self.touch(p.rest, g, True, 200000)[0])), None)
                if far is None: continue
                y = p.lo[1]; self.add(p, 'FLOATS', 'nearest block %s%g away, lowest point at y %.3f, highest %.3f' % ('less than ', far, y, p.hi[1]), (p.lo + p.hi) / 2 * (1, 0, 1) + (0, y, 0), far)
            elif i in held and not p.moving and p.pitch == 0:
                V_ = p.rest[~p.light].reshape(-1, 3)
                if not len(V_): continue
                V_ = V_[V_[:, 1] < V_[:, 1].min() + .03]; k = {tuple(np.floor(v[[0, 2]] / .3).astype(int)): v for v in V_[np.argsort(-V_[:, 1], kind='stable')]}; F = np.array(list(k.values())); c = (p.lo + p.hi) / 2; F = F + np.clip(c - F, -.04, .04) * (1, 0, 1) - (0, .02, 0); e = .001; T = d64(np.concatenate([F, F + (e, 0, 0), F + (0, 0, e)], 1)); ok = np.zeros(len(F), bool); ok[self.touch(T, .012, True)[0][:, 0]] = True; r = np.zeros(10)
                for j in self.near[i]:
                    for a in np.nonzero(~ok)[0]:
                        for up in (0, .01, .02): L.pair(1, p_(d64(T[a:a + 1] + np.tile((0, up, 0), 3))), len(P[j].rest), p_(P[j].rest), D_(.015), D_(0), D_(TOL), 0, p_(r)); ok[a] |= r[4] <= .012 # from .02 below the foot up to the foot: the surface of the mesh below may touch it
                if ok.any() and not ok.all(): self.add(p, 'FEET', '%d of %d lowest points hang in the air' % ((~ok).sum(), len(ok)), F[np.argmin(ok)], .02 * (~ok).mean())
    def pictures(self):
        C = []; full = {}
        for c in self.m.get('canvases', []):
            n = np.array(B.DIR[c['facing']], float); r = np.array(B.DIR[B.CCW[c['facing']]], float); o = np.array(c['corner'], float); p = Piece(len(C), 'picture', c['id'], o, d64([[0., 0, 0, .001, 0, 0, 0, .001, 0]])); C.append((p, o, r, n, c)); nb = 0; front = set(); bad = None
            for u in np.arange(.25, c['w'], .5):
                for v in np.arange(.25, c['h'], .5):
                    q = o + r * u + (0, v, 0); e = .002; t = lambda z: d64([[*(q + n * z), *(q + n * z + r * e), *(q + n * z + (0, e, 0))]])
                    if not len(self.touch(t(-.02), 0, True)[0]) or np.abs((q @ np.abs(n)) - round(float(q @ np.abs(n)))) > .001: nb += 1; bad = q
                    for z in (.03, .08, .125):
                        for h in self.touch(t(z), 0)[0]: front.add(self.name(tuple(h[1:]))); bad = q
            if nb: self.add(p, 'WALL', 'no full block face behind %d of its half block fields' % nb, bad, .1)
            if front: self.add(p, 'WALL', 'blocks lie in front of it: ' + ', '.join(sorted(front)[:3]), bad, .1)
            for p2, o2, r2, n2, c2 in C[:-1]:
                if (n2 == n).all() and abs((o2 - o) @ n) < .3:
                    a, b = sorted((float(o @ r), float(o @ r) + c['w'])), sorted((float(o2 @ r), float(o2 @ r) + c2['w']))
                    if a[0] < b[1] - .01 and b[0] < a[1] - .01 and o[1] < o2[1] + c2['h'] - .01 and o2[1] < o[1] + c['h'] - .01: self.add(p, 'OVERLAP', 'lies over picture ' + c2['id'], o, .1)
        return [c[0] for c in C]
    def kinds(self):
        """Faces of one mesh in one plane, once per kind."""
        out = []
        for k in sorted({p.name for p in self.P if p.what == 'mesh'}):
            T, li = kind(k); T = T[~li]
            if not len(T): continue
            T = d64(T[~((np.ptp(T[:, 1::3], axis=1) < 1e-4) & (T[:, 1] < T[:, 1::3].min() + .02))]) # what lies on the ground is never seen
            r = np.zeros(10)
            if not len(T): continue
            r = np.zeros(10); L.pair(len(T), p_(T), len(T), p_(T), D_(0), D_(.001), D_(TOL), 1, p_(r))
            if r[5] > .004: p = Piece(0, 'kind', k, (0, 0, 0), T); self.add(p, 'FLUSH', '%.3f m2 of its own faces lie in one plane, near %s in the mesh' % (r[5], ','.join('%.2f' % v for v in r[6:9])), r[6:9].copy(), r[5] / 10); out.append(p)
        return out
    def run(self, want=None):
        if want: self.P = [p for p in self.P if want in p.name] + [p for p in self.P if want not in p.name]
        n = len([p for p in self.P if not want or want in p.name])
        for p in self.P[:n]: self.blocks(p)
        self.pairs(n); self.stand(n); pics = self.pictures(); return self.P[:n] + (pics if not want else []) + [k for k in self.kinds() if not want or want in k.name]
    def sizes(self):
        by = collections.defaultdict(list); [by[p.name].append(p) for p in self.P if p.what == 'mesh']; print('\nReal sizes in blocks, width x height x depth (scale 1; other scales behind)')
        for k, l in sorted(by.items()): t = kind(k)[0].reshape(-1, 3); s = t.max(0) - t.min(0); sc = sorted({round(p.scale, 3) for p in l}); print('  %-34s %6.2f x %5.2f x %5.2f  %3d placed%s%s' % (k, *s, len(l), '' if sc == [1] else '  scale ' + ' '.join('%g (%.2f high)' % (c, c * s[1]) for c in sc[:5]), '  moves' if any(p.moving for p in l) else ''))
def shoot(F, bad, folder, most=40):
    os.makedirs(folder, exist_ok=True); s = render.Scene().add_map(F.d.path); sh = []
    for i, (p, f) in enumerate(bad[:most]):
        a = np.array(f[2], float)
        if p.what == 'kind': continue
        best = None; e_ = np.concatenate([[1e-3] * 3])
        for k in range(16):
            an = k * math.tau / 16
            for up in (.5, 1.2, -.4):
                e = a + np.array([math.cos(an) * 1.8, up, math.sin(an) * 1.8]); t = np.linspace(.15, 1, 12)[:, None]; q = a + (e - a) * t; T = d64(np.concatenate([q, q + (.002, 0, 0), q + (0, .002, 0)], 1)); c = len(F.touch(T, .0, True)[0]); c = (c, abs(up - .5))
                if best is None or c < best[0]: best = (c, e)
        sh.append(('%s/%02d_%s_%s.png' % (folder, i, f[0].lower(), p.name.strip("'").replace('/', '_').replace(' ', '_')[:30]), (*best[1], *a, 60), None))
    if sh: s.shoot(sh, (480, 360), F.m.get('time', 5000)); print('%d close-ups in %s' % (len(sh), folder))
def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('--map', required=True); a.add_argument('--piece'); a.add_argument('--sizes', action='store_true'); a.add_argument('--shots'); a.add_argument('--strict', action='store_true'); o = a.parse_args(); F = Fit(o.map); P = F.run(o.piece); bad = sorted(((p, f) for p in P for f in p.found), key=lambda q: -q[1][3]); far = [q for q in bad if q[0].what != 'kind' and F.beyond(q[1][2])]; bad = [q for q in bad if q not in far]; c = collections.Counter(f[0] for _, f in bad)
    print('== fit %s: %d meshes of %d kinds, %d texts, %d pictures' % (F.m.get('id', o.map), len(F.m.get('scenery', [])), len({s['mesh'] for s in F.m.get('scenery', [])}), len(F.m.get('texts', [])), len(F.m.get('canvases', []))))
    for k in ('OVERLAP', 'FLUSH', 'FLOATS', 'FEET', 'WALL'):
        l = [(p, f) for p, f in bad if f[0] == k]
        if l: print('%s  %d' % (k, len(l)))
        for p, f in l: print('  %-46s %s  [%s]' % (p, f[1], ','.join('%.2f' % v for v in f[2])))
    if far: print('Backdrop, more than 8 blocks outside the play area, not counted: %d  %s' % (len(far), '; '.join('%s %s' % (p.name, f[0]) for p, f in far[:8])))
    print('FAIL: %d findings on %d pieces (%s)' % (len(bad), len({id(p) for p, _ in bad}), ', '.join('%s %d' % q for q in c.most_common())) if bad else 'PASS: nothing overlaps, flickers or floats')
    if o.sizes: F.sizes()
    if o.shots: shoot(F, bad, o.shots)
    sys.exit(1 if o.strict and bad else 0)
if __name__ == '__main__': main()
