#!/usr/bin/env python3
"""Offline renderer for vanilla structures: real block models and textures, block entities, common mobs and props, sun shadows, sky and block light.

  render.py out.png --nbt a.nbt[@x,y,z] [--nbt b.nbt@...]  --cam ex,ey,ez,tx,ty,tz[,fov]   perspective from e to t (fov default 70)
  render.py out.png --map folder/with/map.json             --plan [y]                      top view, everything at or above y cut away
Scenery meshes, texts and canvases of the map are drawn too (motion at rest). --fast: half size, one sample, good enough for layout. VANILLA_LIGHT=1 shows the light of the plain game.
Options: --iso (three quarter overview), --size 960x540, --time 3000 (day time ticks), --hour not needed. Several --cam options give out_0.png, out_1.png ...
From Python: Scene().add(Build), .entity(...), .shoot(path, cam=(ex,ey,ez,tx,ty,tz,fov), size=(960,540), time=3000, cut=None).
The first call compiles trace.c and dumps the vanilla block table into out/preview (a few seconds)."""
import argparse, json, math, os, struct, subprocess, sys, tempfile, zipfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image
import build as B, mapdata, pickle
from scenery import Soup
JAR = zipfile.ZipFile(B.MC + '/mc-dev.jar'); NAMES = set(JAR.namelist())
N = B.DIR; DI = {(1, 0, 0): 0, (-1, 0, 0): 1, (0, 1, 0): 2, (0, -1, 0): 3, (0, 0, 1): 4, (0, 0, -1): 5}
GRASS, FOLIAGE = (.569, .741, .349), (.467, .671, .184)
TINT = {'spruce_leaves': (.38, .6, .38), 'birch_leaves': (.502, .655, .333), 'lily_pad': (.125, .5, .188), 'water': (.247, .463, .894), 'water_cauldron': (.247, .463, .894), 'redstone_wire': (.6, 0, 0)}
def tint(n):
    n = n[10:]; return TINT.get(n) or (FOLIAGE if n.endswith(('leaves', 'vine')) else GRASS)
def js(p): return json.loads(JAR.read('assets/minecraft/%s.json' % p))
def strip(s): return s.split(':')[-1]

class Tex:
    def __init__(self): self.id = {}; self.im = []
    def __call__(self, p, over=None):
        k = (p, over)
        if k not in self.id:
            f = 'assets/minecraft/textures/%s.png' % p; im = Image.open(JAR.open(f)).convert('RGBA')
            if f + '.mcmeta' in NAMES and im.height > im.width and p.startswith(('block/', 'item/')): im = im.crop((0, 0, im.width, im.width))
            for o in over or (): im.alpha_composite(Image.open(JAR.open('assets/minecraft/textures/%s.png' % o)).convert('RGBA'))
            self.id[k] = len(self.im); self.im.append(im)
        return self.id[k]
def rot(p, ax, deg, o=(.5, .5, .5), sc=None):
    t = math.radians(deg); c, s = math.cos(t), math.sin(t); x, y, z = (p[i] - o[i] for i in range(3))
    if ax == 'x': y, z = y * c - z * s, y * s + z * c
    elif ax == 'y': x, z = x * c + z * s, -x * s + z * c
    else: x, y = x * c - y * s, x * s + y * c
    if sc: x, y, z = (v if 'xyz'[i] == ax else v * sc for i, v in enumerate((x, y, z)))
    return (x + o[0], y + o[1], z + o[2])
def corners(f, b):
    x0, y0, z0, x1, y1, z1 = b
    return {'north': ((x1, y1, z0), (x0, y1, z0), (x1, y0, z0)), 'south': ((x0, y1, z1), (x1, y1, z1), (x0, y0, z1)), 'west': ((x0, y1, z0), (x0, y1, z1), (x0, y0, z0)),
            'east': ((x1, y1, z1), (x1, y1, z0), (x1, y0, z1)), 'up': ((x0, y1, z0), (x1, y1, z0), (x0, y1, z1)), 'down': ((x0, y0, z1), (x1, y0, z1), (x0, y0, z0))}[f]
def lockuv(p, d): x, y, z = p; return {0: (1 - z, 1 - y), 1: (z, 1 - y), 2: (x, z), 3: (x, 1 - z), 4: (x, 1 - y), 5: (1 - x, 1 - y)}[d]
def quad(P, U, tex, flags=0, cull=-1, n=None, c=(1, 1, 1)):
    u, v = ([P[k][i] - P[0][i] for i in range(3)] for k in (1, 2))
    if n is None: n = np.cross(v, u); n = n / (np.linalg.norm(n) or 1)
    return [*P[0], *u, *v, *U[0], U[1][0] - U[0][0], U[1][1] - U[0][1], U[2][0] - U[0][0], U[2][1] - U[0][1], tex, flags, cull, *n, *c]
def pack(q): return struct.pack('<15f3i6f', *q)

_mod = {}
def model(p):
    p = strip(p)
    if p not in _mod:
        m = js('models/' + p); t = {}; e = m.get('elements')
        if 'parent' in m and not strip(m['parent']).startswith('builtin'): pt, pe = model(m['parent']); t.update(pt); e = e if e is not None else pe
        t.update(m.get('textures', {})); _mod[p] = (t, e)
    return _mod[p]
def refs(n, p):
    d = js('blockstates/' + n[10:]); one = lambda a: a[0] if isinstance(a, list) else a
    if 'variants' in d:
        for k, a in d['variants'].items():
            if all(p.get(x.split('=')[0]) == x.split('=')[1] for x in k.split(',') if x): return [one(a)]
        return []
    def ok(w):
        if 'OR' in w: return any(ok(x) for x in w['OR'])
        if 'AND' in w: return all(ok(x) for x in w['AND'])
        return all(p.get(k) in str(v).split('|') for k, v in w.items())
    return [one(m['apply']) for m in d['multipart'] if 'when' not in m or ok(m['when'])]

class Baker:
    """Quads of block states. What was baked once is kept in out/preview/cache."""
    FILE = B.ROOT + '/out/preview/cache/baker.pkl'
    def __init__(self):
        self.tex = Tex(); self.cache = {}; src = os.path.getmtime(os.path.abspath(__file__))
        try:
            if os.path.getmtime(self.FILE) > src: self.cache, self.tex.id, self.tex.im = pickle.load(open(self.FILE, 'rb'))
        except Exception: pass
        self.size = len(self.cache)
    def save(self):
        if len(self.cache) > self.size: os.makedirs(os.path.dirname(self.FILE), exist_ok=True); t = '%s.%d' % (self.FILE, os.getpid()); pickle.dump((self.cache, self.tex.id, self.tex.im), open(t, 'wb'), 4); os.replace(t, self.FILE)
    def ref(self, r, col, translucent=False, same=False):
        t, els = model(r['model']); out = []
        def tx(k):
            while k.startswith('#'): k = t[k[1:]]
            return strip(k)
        for e in els or []:
            b = [v / 16 for v in e['from'] + e['to']]
            for f, q in e['faces'].items():
                P = list(corners(f, b)); n = N[f]
                if 'uv' in q: uv = [v / 16 for v in q['uv']]
                else: d = DI[N[f]]; a, c = lockuv(P[0], d), lockuv((P[1][0] + P[2][0] - P[0][0], P[1][1] + P[2][1] - P[0][1], P[1][2] + P[2][2] - P[0][2]), d); uv = [*a, *c]
                g = q.get('rotation', 0) // 90; at = lambda i: (uv[0] if (i + g) % 4 in (0, 1) else uv[2], uv[1] if (i + g) % 4 in (0, 3) else uv[3]); U = [at(0), at(3), at(1)]
                if 'rotation' in e:
                    k = e['rotation']; o = tuple(v / 16 for v in k['origin']); s = 1 / math.cos(math.radians(k['angle'])) if k.get('rescale') else None
                    P = [rot(p, k['axis'], k['angle'], o, s) for p in P]; n = rot(n, k['axis'], k['angle'], (0, 0, 0))
                cu = N[q['cullface']] if 'cullface' in q else None
                for ax in 'xy':
                    if r.get(ax): P = [rot(p, ax, -r[ax]) for p in P]; n = rot(n, ax, -r[ax], (0, 0, 0)); cu = cu and rot(cu, ax, -r[ax], (0, 0, 0))
                if r.get('uvlock') and 'rotation' not in e: d = DI[tuple(round(v) for v in n)]; U = [lockuv(p, d) for p in P]
                fl = (2 if translucent else 0) | (8 if same else 0) | (4 if e.get('shade') is False else 0)
                out.append(quad(P, U, self.tex(tx(q['texture'])), fl, -1 if cu is None else DI[tuple(round(v) for v in cu)], n, col if 'tintindex' in q else (1, 1, 1)))
        return out
    def state(self, n, p):
        k = B.key(n, p)
        if k in self.cache: return self.cache[k]
        s = n[10:]; out = []; col = tint(n)
        if s in ('light', 'barrier', 'structure_void', 'air'): pass
        elif s in ('water', 'lava'): h = 14 / 16; out = [quad(corners(f, (0, 0, 0, 1, h, 1)), [(0, 0), (1, 0), (0, 1)], self.tex('block/%s_still' % s), 2 | 8 if s == 'water' else 1 | 8, DI[N[f]], None, col if s == 'water' else (1, 1, 1)) for f in N]
        else:
            tr = s.endswith('stained_glass') or s.endswith('stained_glass_pane') or s in ('ice', 'slime_block', 'honey_block', 'tinted_glass')
            for r in refs(n, p): out += self.ref(r, col, tr, 'glass' in s or s in ('ice', 'slime_block'))
            out += self.special(s, p)
            if B.light(n, p) >= 10 and s.endswith(('fire', 'lantern', 'glowstone', 'froglight', 'torch', 'candle')):
                for q in out: q[16] |= 1 if s not in ('lantern', 'torch') else 0
        self.cache[k] = out; return out
    # entity style boxes: y grows downwards in model space, xf maps model pixels to blocks
    def box(self, tex, uv, o, s, xf, grow=0, c=(1, 1, 1), flags=0):
        W, H = self.tex.im[tex].size; k = W / {64: 64}.get(W, W); u, v = uv; w, h, d = s; x0, y0, z0 = (a - grow for a in o); x1, y1, z1 = (a + b + grow for a, b in zip(o, s)); q = []
        for (a, b, e), (uu, vv, uw, uh) in ((((x0, y0, z0), (x1, y0, z0), (x0, y1, z0)), (u + d, v + d, w, h)), (((x0, y0, z1), (x0, y0, z0), (x0, y1, z1)), (u, v + d, d, h)), (((x1, y0, z0), (x1, y0, z1), (x1, y1, z0)), (u + d + w, v + d, d, h)),
                                          (((x1, y0, z1), (x0, y0, z1), (x1, y1, z1)), (u + 2 * d + w, v + d, w, h)), (((x0, y0, z1), (x1, y0, z1), (x0, y0, z0)), (u + d, v, w, d)), (((x0, y1, z0), (x1, y1, z0), (x0, y1, z1)), (u + d + w, v, w, d))):
            q.append(quad([xf(p) for p in (a, b, e)], [(uu * k / W, vv * k / H), ((uu + uw) * k / W, vv * k / H), (uu * k / W, (vv + uh) * k / H)], tex, 4 * 0 | flags, -1, None, c))
        return q
    def special(self, s, p):
        yaw = {'south': 0, 'west': 90, 'north': 180, 'east': 270}; f = yaw.get(p.get('facing'), 0)
        if s in ('chest', 'trapped_chest', 'ender_chest'):
            t = self.tex('entity/chest/' + {'chest': 'normal', 'trapped_chest': 'trapped', 'ender_chest': 'ender'}[s] + {'single': '', 'left': '_left', 'right': '_right'}[p.get('type', 'single')])
            x0, w = {'single': (1, 14), 'left': (0, 15), 'right': (1, 15)}[p.get('type', 'single')]; lx, lw = {'single': (7, 2), 'left': (0, 1), 'right': (15, 1)}[p.get('type', 'single')]
            X = lambda q: rot([v / 16 for v in q], 'y', -f); Y = lambda q: rot([q[0] / 16, (q[1] + 9) / 16, (q[2]) / 16], 'y', -f)
            return self.box(t, (0, 19), (x0, 0, 1), (w, 10, 14), X) + self.box(t, (0, 0), (x0, 0, 1), (w, 5, 14), Y) + self.box(t, (0, 0), (lx, -2, 15), (lw, 4, 1), Y)
        if s.endswith('_bed'):
            t = self.tex('entity/bed/' + s[:-4]); a = 180 + f
            def X(q): v = rot([c / 16 for c in q], 'z', a); return (v[0], -v[2] + .5625, v[1])
            if p['part'] == 'head': return self.box(t, (0, 0), (0, 0, 0), (16, 16, 6), X) + self.box(t, (50, 6), (0, 0, 6), (3, 3, 3), X) + self.box(t, (50, 18), (13, 0, 6), (3, 3, 3), X)
            return self.box(t, (0, 22), (0, 0, 0), (16, 16, 6), X) + self.box(t, (50, 0), (0, 13, 6), (3, 3, 3), X) + self.box(t, (50, 12), (13, 13, 6), (3, 3, 3), X)
        if s.endswith(('_sign',)) and 'hanging' not in s:
            w = s.endswith('_wall_sign'); a = f if w else int(p['rotation']) * 22.5; t = self.tex('entity/signs/' + s.replace('_wall_sign', '').replace('_sign', ''))
            def X(q): x, y, z = (q[0] / 24, -q[1] / 24, -q[2] / 24); v = rot((x, y - (.3125 if w else 0), z - (.4375 if w else 0)), 'y', -a, (0, 0, 0)); return (v[0] + .5, v[1] + .5, v[2] + .5)
            return self.box(t, (0, 0), (-12, -14, -1), (24, 12, 2), X) + ([] if w else self.box(t, (0, 14), (-1, -2, -1), (2, 14, 2), X))
        if s == 'decorated_pot':
            t = self.tex('entity/decorated_pot/decorated_pot_side'); b = self.tex('entity/decorated_pot/decorated_pot_base'); bx = (1 / 16, 0, 1 / 16, 15 / 16, 1, 15 / 16); X = lambda q: ((q[0] + 8) / 16, q[1] / 16, (q[2] + 8) / 16)
            return [quad(corners(d, bx), [(1 / 16, 0), (15 / 16, 0), (1 / 16, 1)], t) for d in B.HOR] + [quad(corners('up', bx), [(0, 13 / 32), (14 / 32, 13 / 32), (0, 27 / 32)], b)] + self.box(b, (0, 5), (-3, 16, -3), (6, 1, 6), X) + self.box(b, (0, 0), (-4, 17, -4), (8, 3, 8), X)
        if s == 'bell': t = self.tex('entity/bell/bell_body'); X = lambda q: (q[0] / 16, q[1] / 16, q[2] / 16); return self.box(t, (0, 0), (5, 6, 5), (6, 7, 6), X) + self.box(t, (0, 13), (4, 4, 4), (8, 2, 8), X)
        if s.endswith('_banner'):
            w = s.endswith('_wall_banner'); a = f if w else int(p['rotation']) * 22.5; t = self.tex('entity/banner_base'); dye = {'white': 0xF9FFFE, 'orange': 0xF9801D, 'magenta': 0xC74EBD, 'light_blue': 0x3AB3DA, 'yellow': 0xFED83D, 'lime': 0x80C71F, 'pink': 0xF38BAA, 'gray': 0x474F52, 'light_gray': 0x9D9D97, 'cyan': 0x169C9C, 'purple': 0x8932B8, 'blue': 0x3C44AA, 'brown': 0x835432, 'green': 0x5E7C16, 'red': 0xB02E26, 'black': 0x1D1D21}[s.replace('_wall_banner', '').replace('_banner', '')]
            c = tuple((dye >> k & 255) / 255 for k in (16, 8, 0)); dy, dz = (-.1667, -.4375) if w else (.5, 0)
            def X(q): v = rot((q[0] / 24, -q[1] / 24 + dy, -q[2] / 24 + dz), 'y', -a, (0, 0, 0)); return (v[0] + .5, v[1], v[2] + .5)
            return self.box(t, (0, 0), (-10, -32, -2), (20, 40, 1), X, 0, c) + self.box(t, (0, 42), (-10, -32, -1), (20, 2, 2), X) + ([] if w else self.box(t, (44, 0), (-1, -30, -1), (2, 42, 2), X))
        if s.endswith(('_skull', '_head')) and 'piston' not in s:
            t = {'skeleton_skull': 'skeleton/skeleton', 'wither_skeleton_skull': 'skeleton/wither_skeleton', 'zombie_head': 'zombie/zombie', 'creeper_head': 'creeper/creeper', 'piglin_head': 'piglin/piglin'}.get(s.replace('_wall', ''))
            if not t: t = 'player/wide/steve'
            w = 'wall' in s; a = f + 180 if w else int(p['rotation']) * 22.5
            def X(q): v = rot((q[0] / 16, -q[1] / 16 + (.25 if w else 0), -q[2] / 16 * -1), 'y', -a, (0, 0, 0)); o = rot((0, 0, -.25), 'y', -f, (0, 0, 0)) if w else (0, 0, 0); return (v[0] + .5 + o[0], v[1], v[2] + .5 + o[2])
            return self.box(self.tex('entity/' + t), (0, 0), (-4, -8, -4), (8, 8, 8), X)
        return []
    def moved(self, qs, f, turn):
        out = []
        for q in qs:
            a = [q[i] for i in range(3)]; P = [f(a), f([a[i] + q[3 + i] for i in range(3)]), f([a[i] + q[6 + i] for i in range(3)])]; out.append([*P[0], *(P[1][i] - P[0][i] for i in range(3)), *(P[2][i] - P[0][i] for i in range(3)), *q[9:17], -1, *turn(q[18:21]), *q[21:24]])
        return out
    def item(self, id, at, yaw, size, flat=False, pitch=0):
        """An item as a small block or a sprite, centred on at."""
        n = id if ':' in id else 'minecraft:' + id; s = n[10:]
        def f(v, o=at): v = rot([(c - .5) * size for c in v], 'x', pitch, (0, 0, 0)); v = rot(v, 'y', -yaw, (0, 0, 0)); return tuple(v[i] + o[i] for i in range(3))
        t = lambda n_: f(n_ if False else [c / size + .5 for c in n_], (0, 0, 0))
        gen = 'assets/minecraft/models/item/%s.json' % s in NAMES and 'layer0' in js('models/item/' + s).get('textures', {})
        if n in B.DEFS and not gen: return self.moved([q[:] for q in self.state(*B.parse(n))], f, t)
        l = strip(js('models/item/' + s)['textures']['layer0']); q = quad(((0, 1, .5), (1, 1, .5), (0, 0, .5)), [(0, 0), (1, 0), (0, 1)], self.tex(l), 4, -1, (0, 0, 1)); return self.moved([q], f, t)
    def entity(self, e):
        t = e['type'].split(':')[-1]; x, y, z = e['pos']; yaw = e.get('yaw') or 0; g = e.get('nbt') or {}; sc = .5 if g.get('Age', 0) < 0 or g.get('baby') else 1
        def at(off=(0, 0, 0), rx=0):
            def f(q):
                v = rot(q, 'x', rx, (0, 0, 0)); v = [v[i] + off[i] for i in range(3)]; v = rot((v[0] / 16 * sc, (24 - v[1]) / 16 * sc, -v[2] / 16 * sc), 'y', -yaw, (0, 0, 0)); return (v[0] + x, v[1] + y, v[2] + z)
            return f
        bx = lambda T, uv, o, s, off=(0, 0, 0), rx=0, **k: self.box(T, uv, o, s, at(off, rx), **k)
        if t in ('cow', 'mooshroom'):
            T = self.tex('entity/cow/cow' if t == 'cow' else 'entity/cow/red_mooshroom'); q = bx(T, (0, 0), (-4, -4, -6), (8, 8, 6), (0, 4, -8)) + bx(T, (22, 0), (-5, -5, -4), (1, 3, 1), (0, 4, -8)) + bx(T, (22, 0), (4, -5, -4), (1, 3, 1), (0, 4, -8)) + bx(T, (18, 4), (-6, -10, -7), (12, 18, 10), (0, 5, 2), 90)
            for a, b in ((-4, 7), (4, 7), (-4, -6), (4, -6)): q += bx(T, (0, 16), (-2, 0, -2), (4, 12, 4), (a, 12, b))
            return q
        if t in ('pig', 'sheep'):
            T = self.tex('entity/%s/%s' % (t, t)); l = 6 if t == 'pig' else 12; q = bx(T, (0, 0), (-4, -4, -8) if t == 'pig' else (-3, -4, -6), (8, 8, 8) if t == 'pig' else (6, 6, 8), (0, 18 - l, -6 if t == 'pig' else -8)) + bx(T, (28, 8), (-5, -10, -7) if t == 'pig' else (-4, -10, -7), (10, 16, 8) if t == 'pig' else (8, 16, 6), (0, 17 - l, 2), 90)
            if t == 'sheep': F = self.tex('entity/sheep/sheep_fur'); q += bx(F, (28, 8), (-4, -10, -7), (8, 16, 6), (0, 5, 2), 90, grow=1.75) + bx(F, (0, 0), (-3, -4, -4), (6, 6, 6), (0, 6, -8), grow=.6)
            for a, b in ((-3, 7), (3, 7), (-3, -5), (3, -5)): q += bx(T, (0, 16), (-2, 0, -2), (4, l, 4), (a, 24 - l, b))
            return q
        if t in ('cat', 'ocelot'):
            sc *= .8; T = self.tex('entity/cat/' + g.get('variant', 'minecraft:tabby').split(':')[-1]); H = (0, 15, -9); q = bx(T, (0, 0), (-2.5, -2, -3), (5, 4, 5), H) + bx(T, (0, 24), (-1.5, 0, -4), (3, 2, 2), H) + bx(T, (0, 10), (-2, -3, 0), (1, 1, 2), H) + bx(T, (6, 10), (1, -3, 0), (1, 1, 2), H) + bx(T, (20, 0), (-2, 3, -8), (4, 16, 6), (0, 12, -10), 90) + bx(T, (0, 15), (-.5, 0, 0), (1, 8, 1), (0, 15, 8), 52) + bx(T, (4, 15), (-.5, 0, 0), (1, 8, 1), (0, 20, 14))
            for a in (1.1, -1.1): q += bx(T, (8, 13), (-1, 0, 1), (2, 6, 2), (a, 18, 5)) + bx(T, (40, 0), (-1, 0, 0), (2, 10, 2), (a, 14.1, -5))
            return q
        if t == 'chicken':
            T = self.tex('entity/chicken'); q = bx(T, (0, 0), (-2, -6, -2), (4, 6, 3), (0, 15, -4)) + bx(T, (14, 0), (-2, -4, -4), (4, 2, 2), (0, 15, -4)) + bx(T, (14, 4), (-1, -2, -3), (2, 2, 2), (0, 15, -4)) + bx(T, (0, 9), (-3, -4, -3), (6, 8, 6), (0, 16, 0), 90) + bx(T, (24, 13), (0, 0, -3), (1, 4, 6), (-4, 13, 0)) + bx(T, (24, 13), (-1, 0, -3), (1, 4, 6), (4, 13, 0))
            for a in (-2, 1): q += bx(T, (26, 0), (-1, 0, -3), (3, 5, 3), (a, 19, 1))
            return q
        if t in ('villager', 'wandering_trader'):
            pr = g.get('VillagerData', {}).get('profession', 'none').split(':')[-1]; ov = ['entity/villager/type/plains'] + (['entity/villager/profession/' + pr] if pr != 'none' else []); T = self.tex('entity/villager/villager', tuple(ov)) if t == 'villager' else self.tex('entity/wandering_trader'); sc *= .9375
            q = bx(T, (0, 0), (-4, -10, -4), (8, 10, 8)) + bx(T, (32, 0), (-4, -10, -4), (8, 10, 8), grow=.51) + bx(T, (30, 47), (-8, -8, -6), (16, 16, 1), (0, 0, 0), -90) + bx(T, (24, 0), (-1, -1, -6), (2, 4, 2), (0, -2, 0)) + bx(T, (16, 20), (-4, 0, -3), (8, 12, 6)) + bx(T, (0, 38), (-4, 0, -3), (8, 20, 6), grow=.5) + bx(T, (44, 22), (-8, -2, -2), (4, 8, 4), (0, 3, -1), -43) + bx(T, (44, 22), (4, -2, -2), (4, 8, 4), (0, 3, -1), -43) + bx(T, (40, 38), (-4, 2, -2), (8, 4, 4), (0, 3, -1), -43)
            return q + bx(T, (0, 22), (-2, 0, -2), (4, 12, 4), (-2, 12, 0)) + bx(T, (0, 22), (-2, 0, -2), (4, 12, 4), (2, 12, 0))
        if t in ('player', 'armor_stand_player'):  # scale reference: nbt scale
            sc = g.get('scale', 1.) * .9375; T = self.tex('entity/player/wide/' + g.get('skin', 'steve')); return bx(T, (0, 0), (-4, -8, -4), (8, 8, 8)) + bx(T, (16, 16), (-4, 0, -2), (8, 12, 4)) + bx(T, (40, 16), (-8, 0, -2), (4, 12, 4)) + bx(T, (32, 48), (4, 0, -2), (4, 12, 4)) + bx(T, (0, 16), (-4, 12, -2), (4, 12, 4)) + bx(T, (16, 48), (0, 12, -2), (4, 12, 4))
        if t == 'armor_stand':
            T = self.tex('entity/armorstand/wood'); return bx(T, (0, 0), (-1, -7, -1), (2, 7, 2)) + bx(T, (0, 26), (-6, 0, -1.5), (12, 3, 3)) + bx(T, (8, 0), (-1, 0, -1), (2, 11, 2), (-1.9, 12, 0)) + bx(T, (40, 16), (-1, 0, -1), (2, 11, 2), (1.9, 12, 0)) + bx(T, (16, 0), (-3, 3, -1), (2, 7, 2)) + bx(T, (48, 16), (1, 3, -1), (2, 7, 2)) + bx(T, (0, 48), (-4, 10, -1), (8, 2, 2)) + bx(T, (0, 32), (-6, 11, -6), (12, 1, 12), (0, 12, 0))
        if t in ('item_frame', 'glow_item_frame'):
            d = 'down up north south west east'.split()[int(g.get('Facing', 3))]; a = {'south': 0, 'west': 90, 'north': 180, 'east': 270}.get(d, 0); pt = {'up': -90, 'down': 90}.get(d, 0); c = [math.floor(v) + .5 for v in (x, y, z)]
            def f(v): v = rot([v[0] - .5, v[1] - .5, .5 - v[2] - 0], 'x', pt, (0, 0, 0)); v = rot(v, 'y', -a, (0, 0, 0)); return tuple(v[i] + c[i] for i in range(3))
            def f2(v): v = rot([.5 - v[0], v[1] - .5, .5 - v[2]], 'x', pt, (0, 0, 0)); v = rot(v, 'y', -a, (0, 0, 0)); return tuple(v[i] + c[i] for i in range(3))
            qs = [q[:] for q in self.ref({'model': 'block/' + t}, (1, 1, 1))]; out = self.moved(qs, f2, lambda n: [p - q for p, q in zip(f2([k + .5 for k in n]), c)])
            if 'Item' in g:
                o = [c[i] - N[d][i] * .4375 for i in range(3)]; out += self.item(g['Item']['id'], o, a, .5, pitch=pt)
            return out
        if t == 'item': return self.item(g['Item']['id'], (x, y + .22, z), yaw, .25 if g['Item']['id'] in B.DEFS else .5)
        if t == 'painting':
            v = g.get('variant', 'minecraft:kebab').split(':')[-1]; T = self.tex('painting/' + v); W, H = (i // 16 for i in self.tex.im[T].size); d = ('south', 'west', 'north', 'east')[int(g.get('facing', 0))]; a = {'south': 0, 'west': 90, 'north': 180, 'east': 270}[d]; c = [math.floor(q) + .5 for q in (x, y, z)]
            ox, oy = (0.5 if W % 2 == 0 else 0), (0.5 if H % 2 == 0 else 0); f = lambda v_: tuple(p + q for p, q in zip(rot((v_[0] + ox, v_[1] + oy, -.47), 'y', -a, (0, 0, 0)), c)); return [quad([f((-W / 2, H / 2)), f((W / 2, H / 2)), f((-W / 2, -H / 2))], [(0, 0), (1, 0), (0, 1)], T)]
        if t == 'block_display':
            s = g['block_state']; n, p = B.parse(s['Name'][10:]); p.update(s.get('Properties', {})); return self.moved([q[:] for q in self.state(n, p)], lambda v: (v[0] + x, v[1] + y, v[2] + z), lambda n_: n_)
        return bx(self.tex('block/white_wool'), (0, 0), (-4, 8, -4), (8, 16, 8))  # unknown entity: a plain white block of its rough size

class Scene:
    def __init__(self): self.b = {}; self.ents = []; self.grids = []; self.soup = Soup()
    def add(self, build, dx=0, dy=0, dz=0):
        for (x, y, z), v in build.b.items(): self.b[(x + dx, y + dy, z + dz)] = v
        for e in build.ents: self.ents.append(dict(e, pos=(e['pos'][0] + dx, e['pos'][1] + dy, e['pos'][2] + dz)))
        return self
    def add_map(self, folder, scenery=True, phase='hunt'):
        d = mapdata.load(folder); m = d.m; self.grids.append(d); self.ents += d.ents; dr = m.get('dressing', {})
        for k in ('mobs', 'npcs', 'props'):
            for e in dr.get(k, []): self.entity(e['type'], *e['pos'], e.get('yaw', 0), **(e.get('nbt') or {}))
        if scenery: self.soup.all(m, phase)
        return self
    def entity(self, type, x, y, z, yaw=0, **nbt): self.ents.append(dict(type=type, pos=(x, y, z), yaw=yaw, nbt=nbt)); return self
    def bounds(self):
        k = [d.lo for d in self.grids] + [d.lo + np.array(d.g.shape)[[2, 0, 1]] - 1 for d in self.grids]
        if self.b: q = np.array(list(self.b)); k += [q.min(0), q.max(0)]
        return np.min(k, 0), np.max(k, 0)
    def shoot(self, shots, size=(960, 540), time=3000, fast=False):
        """shots: list of (path, (ex, ey, ez, tx, ty, tz[, fov]), cut or None). fov < 0 is an orthographic view height."""
        bk = Baker(); fast = fast or bool(os.environ.get('FAST')); size = (size[0] // 2, size[1] // 2) if fast else size; lo, hi = self.bounds(); lo = lo - 1; hi = hi + 2; nx, ny, nz = (int(v) for v in hi - lo + 1); st = {('air',): 0}; recs = [struct.pack('<3i', 0, 0, 0)]; g = np.zeros((ny, nz, nx), '<u2')
        def idx(n, p):
            k = B.key(n, p)
            if k not in st:
                q = bk.state(n, p)
                if p.get('waterlogged') == 'true': q = q + bk.state('minecraft:water', B.parse('water')[1])
                st[k] = len(recs); recs.append(struct.pack('<3i', int(B.opaque(n, p)), B.light(n, p), len(q)) + b''.join(map(pack, q)))
            return st[k]
        for d in self.grids: o = d.lo - lo; m = np.array([0] + [idx(n, p) for n, p in d.keys[1:]], '<u2')[d.g]; a, b, c = m.shape; v = g[o[1]:o[1] + a, o[2]:o[2] + b, o[0]:o[0] + c]; v[m > 0] = m[m > 0]
        for (x, y, z), (n, p) in self.b.items(): g[y - lo[1], z - lo[2], x - lo[0]] = idx(n, p)
        bk.save(); ex = []
        for e in self.ents:
            for q in bk.entity(e): q[0] -= lo[0]; q[1] -= lo[1]; q[2] -= lo[2]; ex.append(pack(q))
        a = (time % 24000 / 12000) * math.pi; day = max(0, math.sin(a)) if time < 12600 else 0; s = np.array([math.cos(a), math.sin(a), .32]); s /= np.linalg.norm(s)
        if day <= .02: s = np.array([-.4, .8, .35]); s /= np.linalg.norm(s); sc, am, sa, sb = (.10, .13, .2), (.16, .19, .3), (.02, .03, .08), (.05, .07, .14)
        else: w = min(1, day * 2.2); sc = (.62, .40 + .18 * w, .22 + .3 * w); am = (.42 + .1 * w, .46 + .1 * w, .56 + .08 * w); sa, sb = (.36, .56, .92), (.62 + .25 * (1 - w), .76, .95 - .2 * (1 - w))
        if 11600 <= time < 12600: # golden hour: the sun stays just above the horizon, long warm shadows, violet shade
            s = np.array([-.93, .27, .26]); s /= np.linalg.norm(s); sc, am, sa, sb = (.92, .56, .28), (.40, .37, .47), (.30, .37, .64), (.93, .70, .56)
        td = tempfile.mkdtemp(); tr = B.ROOT + '/out/preview/trace'; src = B.HERE + '/trace.c'
        if not os.path.exists(tr) or os.path.getmtime(tr) < max(os.path.getmtime(src), os.path.getmtime(B.HERE + '/bvh.h')): subprocess.run(['gcc', '-O3', '-march=native', '-ffast-math', '-w', '-o', tr, src, '-lm', '-lpthread'], check=True)
        for i in self.soup.im: assert i.mode == 'RGBA'
        with open(td + '/s.bin', 'wb') as f:
            f.write(struct.pack('<6i', nx, ny, nz, len(recs), len(bk.tex.im) + len(self.soup.im), len(ex)) + struct.pack('<15f', *s, *sc, *am, *sa, *sb) + b''.join(recs))
            for im in bk.tex.im + self.soup.im: f.write(struct.pack('<2i', *im.size) + im.tobytes())
            f.write(g.tobytes() + b''.join(ex) + self.soup.pack(lo, len(bk.tex.im)))
        L = ''
        for i, (path, c, cut) in enumerate(shots):
            c = list(c) + [70] * (7 - len(c)); e = [c[k] - lo[k % 3] for k in range(6)]; L += '%s/%d.ppm %d %d %s %d\n' % (td, i, *size, ' '.join('%.4f' % v for v in e + [c[6]]), -999 if cut is None else cut - lo[1])
        subprocess.run([tr, td + '/s.bin'], input=L, text=True, check=True, env=dict(os.environ, **({'FAST': '1'} if fast else {})), preexec_fn=lambda: os.nice(10))
        for i, (path, c, cut) in enumerate(shots): os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True); Image.open('%s/%d.ppm' % (td, i)).save(path)
        import shutil; shutil.rmtree(td, ignore_errors=True)
    def plan(self, path, cut=None, size=(1000, 1000), time=5500, fast=False): lo, hi = self.bounds(); c = (lo + hi + 1) / 2; self.shoot([(path, (c[0], hi[1] + 40, c[2], c[0], 0, c[2] - .001, -(max(hi[2] - lo[2], (hi[0] - lo[0]) * size[1] / size[0]) + 3)), cut)], size, time, fast)
    def iso(self, k=0, fov=38):
        lo, hi = self.bounds(); c = (lo + hi + 1) / 2; r = max(hi - lo) * 1.35; a = math.radians(45 + 90 * k); return (c[0] + math.cos(a) * r, c[1] + r * .8, c[2] + math.sin(a) * r, *c, fov)

def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('out'); a.add_argument('--nbt', action='append', default=[]); a.add_argument('--map'); a.add_argument('--cam', action='append', default=[]); a.add_argument('--plan', nargs='?', const='', default=None)
    a.add_argument('--iso', action='store_true'); a.add_argument('--size', default='960x540'); a.add_argument('--time', type=int, default=None); a.add_argument('--fast', action='store_true'); a.add_argument('--boxes', action='store_true', help='collision boxes of meshes in red, ropes for seekers in blue'); a.add_argument('--plain', action='store_true', help='without scenery'); o = a.parse_args(); s = Scene(); size = tuple(map(int, o.size.split('x')))
    if o.map: s.add_map(o.map, not o.plain); o.time = o.time if o.time is not None else s.grids[0].m.get('time')
    if o.boxes and o.map: s.soup.boxes(mapdata.solids(s.grids[0].m)); s.soup.boxes([(*np.minimum(r['from'], r['to']), *np.maximum(r['from'], r['to'])) for r in s.grids[0].m.get('ropes', [])], (60, 120, 255, 110))
    for n in o.nbt: f, _, at = n.partition('@'); s.add(B.Build.load(f, tuple(map(int, at.split(','))) if at else (0, 0, 0)))
    o.time = 3000 if o.time is None else o.time
    if o.plan is not None: return s.plan(o.out, int(o.plan) if o.plan else None, size, fast=o.fast)
    cams = [tuple(map(float, c.split(','))) for c in o.cam] or [s.iso()]; root, ext = os.path.splitext(o.out)
    s.shoot([(o.out if len(cams) == 1 else '%s_%d%s' % (root, i, ext), c, None) for i, c in enumerate(cams)], size, o.time, o.fast)
if __name__ == '__main__': main()
