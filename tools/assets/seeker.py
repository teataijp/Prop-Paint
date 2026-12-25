#!/usr/bin/env python3
"""The pencil rifle: geometry, texture, effect sprites. Writes assets/paintedprophunt/rifle/rifle.json and textures/entity/rifle.png,
textures/entity/shot_fx.png. `seeker.py preview <dir>` also renders the model from several sides.
Frame: 1 unit = 1 pixel of a player model, x right, y up, the muzzle points to -z. Bore on the z axis, z=0 is the shoulder."""
import json, math, os, sys
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(ROOT, 'src/main/resources/assets/paintedprophunt')
D = 4            # texels per unit
ATLAS = 256
rng = np.random.default_rng(7)

# ---------------------------------------------------------------- materials: colour of a point (n,3) with its face normal
def h2(a, b, s=0):
    v = np.sin(np.floor(a) * 127.1 + np.floor(b) * 311.7 + s * 74.7) * 43758.5453
    return v - np.floor(v)
def col(h): return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)
def ramp(v, cs):
    cs = np.array([col(c) for c in cs]); i = np.clip((v * len(cs)).astype(int), 0, len(cs) - 1); return cs[i]

STAINS = []      # x side, f, y, radius, colour, drip
for side, f, y, r, c, drip in [
    (1, 2.6, -1.2, 1.05, 'e8483f', 1.9), (1, 4.9, -2.0, .55, '27b0c9', .9), (1, 1.7, -3.0, .5, 'f6c62f', 0), (1, 13.6, -1.7, .8, '3fb068', .5),
    (1, 15.4, -1.3, .45, 'e8483f', .5), (1, 10.7, -2.1, .4, 'f58a2c', .3), (1, 5.9, -1.1, .32, 'f3efe2', .5), (1, 3.7, -3.2, .3, 'f3efe2', 0),
    (-1, 3.1, -1.4, 1.1, '2f7fe0', 1.7), (-1, 5.2, -1.6, .55, 'f6c62f', .8), (-1, 1.6, -2.3, .5, 'e8483f', .6), (-1, 13.0, -1.6, .7, 'a052c8', .7),
    (-1, 15.0, -1.5, .5, '27b0c9', .3), (-1, 4.2, -3.1, .35, 'f3efe2', 0), (-1, 11.4, -2.0, .4, '3fb068', .4)]:
    STAINS.append((side, f, y, r, col(c), drip))

def wood(p, n):
    f, y, x = -p[:, 2], p[:, 1], p[:, 0]
    g = .5 + .28 * np.sin(y * 5.1 + .55 * np.sin(f * .8) + x * 2.3) + .22 * (h2(f * 1.3, y * 4 + x * 4) - .5) + .12 * (h2(f * 4, y * 4 + x * 4, 3) - .5)
    c = ramp(np.clip(g, 0, .999), ['7a4526', '8c522d', '9e6136', 'b07040', 'c0804b'])
    knot = (f - 3.4) ** 2 * 1.2 + (y + 2.45) ** 2 * 5
    c[knot < .5] = col('5e3219'); c[(knot >= .5) & (knot < 1.0)] = col('7d4826')
    for side, sf, sy, r, k, drip in STAINS:
        q = np.floor(np.stack([f, y], 1) * D) / D + .5 / D
        a = np.arctan2(q[:, 1] - sy, q[:, 0] - sf); wob = r * (1 + .22 * np.sin(a * 3 + sf) + .14 * np.sin(a * 7 + sy * 3))
        d = np.hypot(q[:, 0] - sf, q[:, 1] - sy)
        near = (p[:, 0] * side > -.35)
        blob = near & (d < wob)
        run = near & (np.abs(q[:, 0] - sf - .15 * r) < .17) & (q[:, 1] < sy) & (q[:, 1] > sy - r - drip) if drip else np.zeros(len(p), bool)
        run2 = near & (np.abs(q[:, 0] - sf + .5 * r) < .15) & (q[:, 1] < sy) & (q[:, 1] > sy - r - drip * .45) if drip > .6 else np.zeros(len(p), bool)
        m = blob | run | run2
        c[m] = k; c[blob & (d < wob * .55) & (q[:, 1] > sy + r * .1) & (q[:, 0] < sf)] = np.minimum(255, k * .75 + 75)
        c[m & ~(blob & (d < wob - .24)) & (q[:, 1] < sy - r * .5)] *= .86
    return c

def pencil(p, n):
    f = -p[:, 2]; ang = np.arctan2(n[:, 1], n[:, 0])
    c = np.tile(col('f7bd26'), (len(p), 1))
    c[n[:, 1] > .8] = col('ffd34f'); c[n[:, 1] < -.3] = col('dd9a18')
    along = np.abs(p[:, 0] * -n[:, 1] + p[:, 1] * n[:, 0]) # distance from the middle of the flat
    c[along > .56] *= .87
    c[(along < .14) & (n[:, 1] > .2)] = np.minimum(255, c[(along < .14) & (n[:, 1] > .2)] * 1.0 + 18)
    band = (f > 17.4) & (f < 18.2); c[band] = col('2c6e58'); c[(f > 18.2) & (f < 18.46)] = col('f4ead2')
    nick = h2(f * 2, ang * 3, 5) > .965; c[nick & ~band] = col('c98612')
    return c

FONT = {'H': ['101', '101', '111', '101', '101'], 'B': ['1110', '1001', '1110', '1001', '1110'], '2': ['110', '001', '010', '100', '111'], ' ': ['0'] * 5}
def stamp(img, text, ox, oy, k):
    for ch in text:
        g = FONT[ch]
        for y, row in enumerate(g):
            for x, b in enumerate(row):
                if b == '1': img[oy + y, ox + x] = k
        ox += len(g[0]) + 1

def cone(p, n):
    f = -p[:, 2]; r = np.hypot(p[:, 0], p[:, 1]); a = np.arctan2(p[:, 1], p[:, 0])
    c = ramp(np.clip(.5 + .35 * np.sin(a * 9 + f) + .25 * (h2(a * 6, f * 4) - .5), 0, .99), ['d9a86c', 'e5ba80', 'f0cb95'])
    scallop = f < 18.95 + .32 * np.abs(np.sin(a * 3))
    c[scallop] = col('f7bd26'); c[scallop & (n[:, 1] < -.3)] = col('dd9a18'); c[f > 21.15] = col('3a3a42')
    return c
def graphite(p, n):
    c = ramp(np.clip(.45 + .3 * n[:, 1] + .3 * (h2(p[:, 2] * 4, p[:, 0] * 4 + p[:, 1] * 9) - .5), 0, .99), ['25252b', '303038', '3c3c46', '53535f']); return c
def hole(p, n):
    c = np.tile(col('34343c'), (len(p), 1)); c[np.hypot(p[:, 0], p[:, 1]) < .5] = col('08080a'); return c
def metal(p, n):
    v = .5 + .24 * n[:, 1] + .13 * (h2(p[:, 2] * 4, p[:, 1] * 4 + p[:, 0] * 4) - .5) - .06 * (h2(p[:, 2] * .9, 1) - .5)
    return ramp(np.clip(v, 0, .99), ['2b3a40', '35484f', '41575f', '4f6871', '637e87'])
def shine(p, n):
    a = np.arctan2(p[:, 1] - .45, p[:, 0]); v = .52 + .3 * np.sin(a * 1 + .6) + .1 * (h2(p[:, 2] * 4, a * 4) - .5)
    return ramp(np.clip(v, 0, .99), ['8a97a0', 'a4b1b9', 'c0cbd1', 'dde5e8', 'f4f8f8'])
def ferrule(p, n):
    f = -p[:, 2]; v = .5 + .25 * n[:, 1] + .16 * np.sign(np.sin(f * 2 * math.pi / .5))
    c = ramp(np.clip(v, 0, .99), ['7a8a52', '97a765', 'b4c27c', 'd2dc9e']); return c
def eraser(p, n):
    v = .5 + .22 * n[:, 1] + .22 * (h2(p[:, 2] * 4, p[:, 1] * 4 + p[:, 0] * 4) - .5)
    c = ramp(np.clip(v, 0, .99), ['d9727c', 'e8858d', 'f29aa0', 'f9b3b5'])
    c[(p[:, 2] > .55) & (h2(p[:, 0] * 2, p[:, 1] * 2, 4) > .6)] = col('8d5560'); return c
def dark(p, n): return np.tile(col('14181b'), (len(p), 1)) + 10 * (h2(p[:, 2] * 4, p[:, 0] * 4)[:, None] - .5)
def brass(p, n): return ramp(np.clip(.5 + .3 * n[:, 1] + .2 * (h2(p[:, 2] * 4, p[:, 1] * 4) - .5), 0, .99), ['9a6a1f', 'bd8730', 'dba64a', 'f2c873'])
def tape(p, n):
    v = .5 + .18 * n[:, 1] + .3 * (h2(p[:, 2] * 4, p[:, 1] * 4 + p[:, 0] * 3) - .5)
    c = ramp(np.clip(v, 0, .99), ['d8c9a0', 'e6d9b4', 'f0e6c8']); c[np.abs(-p[:, 2] - 13.42) > .42] *= .9; return c
def red(p, n): return ramp(np.clip(.45 + .4 * n[:, 1] + .12 * n[:, 0], 0, .99), ['a3231f', 'c8302a', 'e8483f', 'ff7d6e'])
def tin(p, n):
    f, y = -p[:, 2], p[:, 1]
    c = ramp(np.clip(.5 + .25 * n[:, 1] + .1 * (h2(f * 4, y * 4) - .5), 0, .99), ['c9c4b4', 'ddd8c9', 'ebe7da'])
    c[y > -2.05] = col('8c9aa0'); c[y < -3.95] = col('8c9aa0')
    side = np.abs(n[:, 0]) > .7
    r = np.floor((-2.2 - y) * D + 1e-6).astype(int); k = np.floor((f - 8.1) * D + 1e-6).astype(int) # texel row and column
    win = side & (r >= 1) & (r <= 6) & (k >= 1) & (k <= 11); c[win] = col('2a2f33')
    for i, h in enumerate(['e8483f', '27b0c9']):
        m = win & ((r == 1 + i * 3) | (r == 2 + i * 3)) & (k >= 2); c[m & (k <= 10)] = col(h); c[m & (k == 4)] = col('f4ead2'); c[m & (k == 8)] = col('f4ead2')
        c[m & (r == 2 + i * 3) & (k != 4) & (k != 8) & (k <= 10)] = col(h) * .78; c[m & (k == 10)] = col(h) * .6 + 90
    return np.clip(c, 0, 255)
def wax(p, n):   # greyscale, tinted in game
    f = p[:, 2]; r = np.hypot(p[:, 0], p[:, 1]); v = 216 + 30 * n[:, 1] + 10 * (h2(f * 6, p[:, 0] * 8) - .5)
    c = np.stack([v, v, v], 1); band = (np.abs(np.abs(f) - .62) < .09); c[band] = 70; c[(np.abs(f) < .3)] = 250; c[f < -.88] *= .8
    return c

# ---------------------------------------------------------------- mesh
class Part:
    def __init__(s, name): s.name, s.quads = name, []
parts = {n: Part(n) for n in ('stock', 'barrel', 'bolt', 'magazine', 'cartridge')}
def quad(part, mat, a, b, c, d, out=None, **k):
    """a b c d counter-clockwise seen from outside; out: any vector pointing outwards, puts a wrong order right."""
    v = np.array([a, b, c, d], float); n = np.cross(v[2] - v[0], v[3] - v[1])
    if out is not None and n @ out < 0: v = v[::-1]; n = -n
    n /= np.linalg.norm(n) + 1e-12
    parts[part].quads.append(dict(v=v, n=n, mat=mat, **k))
def loft(part, mat, rings, caps=(None, None)):
    """rings: list of point loops (m,3), ordered from back to front."""
    m = len(rings[0])
    for r, s in zip(rings, rings[1:]):
        for i in range(m):
            j = (i + 1) % m; o = (r[i] + r[j] + s[i] + s[j]) / 4 - (np.mean(r, 0) + np.mean(s, 0)) / 2
            quad(part, mat, r[i], s[i], s[j], r[j], out=o)
    for ring, mt, front in ((rings[0], caps[0], False), (rings[-1], caps[1], True)):
        if mt is None: continue
        c = np.mean(ring, 0)
        for i in range(0, m, 2):
            q = [ring[i], ring[(i + 1) % m], ring[(i + 2) % m], c]
            quad(part, mt, *q, out=np.array([0, 0, -1 if front else 1]))
def ngon(k, r, f, cx=0, cy=0, rot=0, sx=1, sy=1):
    return np.array([[cx + sx * r * math.cos(rot - 2 * math.pi * i / k), cy + sy * r * math.sin(rot - 2 * math.pi * i / k), -f] for i in range(k)])
def slab(f, w, top, bot, ch=.35):
    """chamfered rectangle section, 8 points"""
    ch = min(ch, w * .8, (top - bot) * .4)
    return np.array([[w, top - ch, -f], [w, bot + ch, -f], [w - ch, bot, -f], [-w + ch, bot, -f], [-w, bot + ch, -f], [-w, top - ch, -f], [-w + ch, top, -f], [w - ch, top, -f]])
def box(part, mat, x0, x1, y0, y1, f0, f1, skip=''):
    z0, z1 = -f1, -f0
    P = lambda x, y, z: (x, y, z)
    F = dict(r=[P(x1, y1, z1), P(x1, y0, z1), P(x1, y0, z0), P(x1, y1, z0)], l=[P(x0, y1, z0), P(x0, y0, z0), P(x0, y0, z1), P(x0, y1, z1)],
             u=[P(x0, y1, z0), P(x0, y1, z1), P(x1, y1, z1), P(x1, y1, z0)], d=[P(x0, y0, z1), P(x0, y0, z0), P(x1, y0, z0), P(x1, y0, z1)],
             b=[P(x0, y1, z1), P(x0, y0, z1), P(x1, y0, z1), P(x1, y1, z1)], f=[P(x1, y1, z0), P(x1, y0, z0), P(x0, y0, z0), P(x0, y1, z0)])
    for k, q in F.items():
        if k not in skip: quad(part, mat, *q)

# stock: eraser butt, ferrule, walnut
loft('stock', eraser, [slab(-1.1, .75, -.75, -3.85, .3), slab(-.8, 1.02, -.42, -4.15, .4), slab(.05, 1.05, -.4, -4.15, .4)], (eraser, None))
loft('stock', ferrule, [slab(0, 1.16, -.3, -4.25, .4), slab(1.15, 1.16, -.3, -4.1, .4)], (ferrule, ferrule))
loft('stock', wood, [slab(1.1, 1.02, -.4, -3.98), slab(2.8, 1.02, -.42, -3.6), slab(4.4, .92, -.62, -2.95), slab(5.5, .82, -.75, -2.55), slab(6.6, .95, -.62, -2.45), slab(7.4, 1.18, -.55, -2.35),
                     slab(9.5, 1.2, -.55, -2.35), slab(12.0, 1.24, -.45, -2.35), slab(15.2, 1.16, -.45, -2.05), slab(16.2, 1.0, -.5, -1.85), slab(16.6, .7, -.65, -1.6)], (None, wood))
# grip bulge towards the trigger hand
loft('stock', wood, [slab(3.5, .62, -1.6, -3.4, .25), slab(4.1, .74, -1.6, -4.0, .3), slab(4.9, .72, -1.6, -3.75, .3), slab(5.5, .6, -1.6, -2.9, .25)], (wood, wood))
# trigger guard and trigger
box('stock', brass, -.28, .28, -3.75, -3.45, 5.5, 7.9); box('stock', brass, -.28, .28, -3.5, -2.3, 7.6, 7.9); box('stock', brass, -.28, .28, -3.5, -2.6, 5.3, 5.6)
box('stock', red, -.16, .16, -3.2, -2.3, 6.5, 6.8)
# receiver with a window that shows the bolt or the chamber
R = 1.32
box('stock', metal, -R, R, -1.0, -.15, 7.0, 12.0)
box('stock', metal, -R, -.82, -.15, 1.05, 7.0, 12.0)
box('stock', dark, -.82, R - .02, -.17, -.1, 7.9, 10.7, 'dblrf')
box('stock', metal, -.82, R, -.15, .1, 7.9, 10.7, 'udblf')
loft('stock', metal, [slab(7.0, R, 1.32, -.6, .5), slab(7.95, R, 1.32, -.6, .5)], (metal, metal))
loft('stock', metal, [slab(10.65, R, 1.36, -.6, .5), slab(12.0, R + .06, 1.44, -.6, .5), slab(12.35, R + .06, 1.44, -.6, .5)], (metal, metal))
box('stock', brass, -R - .06, -R + .02, -.55, .55, 8.6, 10.0)
# barrel: hexagonal pencil, taped to the forend, sharpened, a push pin for a front sight
rot = math.pi / 2 + math.pi / 6
hexa = lambda f, r: ngon(6, r, f, rot=rot)
loft('barrel', pencil, [hexa(12.3, 1.36), hexa(18.75, 1.36)])
loft('barrel', cone, [hexa(18.75, 1.36), hexa(21.2, .62)])
loft('barrel', graphite, [hexa(21.2, .62), hexa(22.2, .5)])
loft('barrel', graphite, [hexa(21.75, .56), hexa(21.8, .74), hexa(22.3, .74)], (graphite, hole))
loft('barrel', tape, [slab(12.85, 1.5, 1.5, -2.45, .55), slab(14.0, 1.5, 1.5, -2.35, .55)], (tape, tape))
box('barrel', shine, -.08, .08, 1.1, 1.75, 17.75, 17.9)
loft('barrel', red, [ngon(6, .34, 17.4, cy=1.95), ngon(6, .34, 18.2, cy=1.95)], (red, red))
box('barrel', red, -.42, .42, 1.62, 1.8, 17.35, 18.25)
# bolt: axis y .45. Rear knob is a paint tube cap, handle ends in a red ball
oct_ = lambda f, r, cy=.45: ngon(8, r, f, cy=cy, rot=math.pi / 8)
loft('bolt', shine, [oct_(5.9, .56), oct_(10.55, .56)], (shine, shine))
loft('bolt', brass, [oct_(5.05, .5), oct_(5.25, .74), oct_(5.95, .74), oct_(6.1, .5)], (brass, brass))
box('bolt', shine, .3, 2.15, .17, .73, 6.2, 6.76)
loft('bolt', red, [ngon(8, .42, 5.72, 2.55, .45, math.pi / 8), ngon(8, .8, 6.06, 2.55, .45, math.pi / 8), ngon(8, .8, 6.9, 2.55, .45, math.pi / 8), ngon(8, .42, 7.24, 2.55, .45, math.pi / 8)], (red, red))
# magazine: little tin with a window onto the crayons
loft('magazine', tin, [slab(8.1, 1.02, -2.2, -4.2, .15), slab(11.3, 1.02, -2.2, -4.2, .15)], (tin, tin))
box('magazine', red, -1.1, 1.1, -4.4, -4.15, 8.0, 11.4)
# cartridge: a crayon, centred on its own origin, tip forward
cr = lambda f, r: ngon(8, r, f, rot=math.pi / 8)
loft('cartridge', wax, [cr(-1.0, .4), cr(.75, .4), cr(.85, .3), cr(1.15, .12)], (wax, wax))

# ---------------------------------------------------------------- bake: every quad gets its own rectangle, coloured by position
def bake():
    img = np.zeros((ATLAS, ATLAS, 4), np.uint8); todo = []
    for p in parts.values():
        for q in p.quads:
            v = q['v']; w = max(np.linalg.norm(v[3] - v[0]), np.linalg.norm(v[2] - v[1])); h = max(np.linalg.norm(v[1] - v[0]), np.linalg.norm(v[2] - v[3]))
            q['s'] = (max(1, round(w * D)), max(1, round(h * D))); todo.append(q)
    x = y = row = 0
    for q in sorted(todo, key=lambda q: (-q['s'][1], -q['s'][0])):
        w, h = q['s']
        if x + w + 2 > ATLAS: x, y, row = 0, y + row, 0
        if y + h + 2 > ATLAS: raise SystemExit('atlas full')
        u, t = np.meshgrid((np.arange(w) + .5) / w, (np.arange(h) + .5) / h)
        v = q['v']; P = ((1 - u) * (1 - t))[..., None] * v[0] + ((1 - u) * t)[..., None] * v[1] + (u * t)[..., None] * v[2] + (u * (1 - t))[..., None] * v[3]
        c = np.clip(q['mat'](P.reshape(-1, 3), np.tile(q['n'], (w * h, 1))), 0, 255).reshape(h, w, 3).astype(np.uint8)
        if q['mat'] is pencil and w > 20 or q['mat'] is pencil and h > 20:
            if abs(q['n'][0]) > .5 and q['n'][1] > .2: q['print'] = True
        px = np.dstack([c, np.full((h, w), 255, np.uint8)])
        if q.get('print'):
            # text runs along the barrel: columns of the face are its length when h > w
            long = px if w > h else np.rot90(px, 1 if q['n'][0] > 0 else -1).copy()
            stamp(long, 'HB', 9 if q['n'][0] > 0 else long.shape[1] - 16, max(0, (long.shape[0] - 5) // 2), (44, 110, 88, 255)); px = long if w > h else np.rot90(long, -1 if q['n'][0] > 0 else 1)
        img[y:y + h + 2, x:x + w + 2] = np.pad(px, ((1, 1), (1, 1), (0, 0)), 'edge')
        q['uv'] = [(x + 1, y + 1), (x + 1, y + 1 + h), (x + 1 + w, y + 1 + h), (x + 1 + w, y + 1)]
        x += w + 2; row = max(row, h + 2)
    print('atlas rows used', y + row)
    return img

def effects():
    """64x64: a crayon stroke for the tracer (top half, 64 long) and four paint puffs (bottom)."""
    im = np.zeros((64, 64, 4), np.uint8); r = np.random.default_rng(3)
    for y in range(16):
        for x in range(64):
            d = abs(y - 7.5) / 7.5; rough = r.random()
            if d < .28: im[y, x] = (255, 255, 255, 255)
            elif d < .62 and rough > .12: im[y, x] = (255, 255, 255, 215)
            elif d < .95 and rough > .45 + d * .4: im[y, x] = (255, 255, 255, 150)
    for i in range(4):
        ph = r.random(3) * 6.28
        for y in range(16):
            for x in range(16):
                dx, dy = x - 7.5, y - 7.5; a = math.atan2(dy, dx)
                e = 5.4 + 1.1 * math.sin(a * 3 + ph[0]) + .9 * math.sin(a * 5 + ph[1])
                d = math.hypot(dx, dy)
                if d < e: im[32 + y, i * 16 + x] = (255, 255, 255, 255) if d < e - 1.2 or dy < 0 else (214, 214, 214, 255)
                if d < 2.2 and dx < 0 and dy < 0 and d > .8: im[32 + y, i * 16 + x] = (255, 255, 255, 255)
    return im

def write(img):
    for d in ('rifle', 'textures/entity'): os.makedirs(os.path.join(RES, d), exist_ok=True)
    Image.fromarray(img).save(os.path.join(RES, 'textures/entity/rifle.png')); Image.fromarray(effects()).save(os.path.join(RES, 'textures/entity/shot_fx.png'))
    out = {'atlas': ATLAS, 'parts': {p.name: [[*(round(float(c), 4) for v, t in zip(q['v'], q['uv']) for c in (*v, *t)), *(round(float(c), 4) for c in q['n'])] for q in p.quads] for p in parts.values()}}
    json.dump(out, open(os.path.join(RES, 'rifle/rifle.json'), 'w'), separators=(',', ':'))
    print({p.name: len(p.quads) for p in parts.values()})

# ---------------------------------------------------------------- preview
def raster(quads, eye, target, size=(900, 420), fov=20, bg=(214, 224, 226), up=(0, 1, 0)):
    """quads: (v 4x3, uv 4x2 or None, texture or colour, normal). Orientation is checked: back faces are culled like in game."""
    W, H = size; eye = np.array(eye, float); z = np.array(target, float) - eye; z /= np.linalg.norm(z); x = np.cross(z, up); x /= np.linalg.norm(x); y = np.cross(x, z)
    out = np.tile(np.array(bg, float), (H, W, 1)); zb = np.full((H, W), 1e9); k = H / 2 / math.tan(math.radians(fov) / 2)
    L0 = np.array([.2, 1, -.7]); L0 /= np.linalg.norm(L0); L1 = np.array([-.2, 1, .7]); L1 /= np.linalg.norm(L1)
    for v, uv, tex, n in quads:
        r = v - eye; c = np.stack([r @ x, r @ y, r @ z], 1)
        if (c[:, 2] < .05).any(): continue
        if n @ (v.mean(0) - eye) > 0: continue
        sh = min(1, .4 + .6 * max(0, n @ L0) + .6 * max(0, n @ L1)) * .999
        s = np.stack([W / 2 + c[:, 0] / c[:, 2] * k, H / 2 - c[:, 1] / c[:, 2] * k], 1)
        for t in ((0, 1, 2), (0, 2, 3)):
            a, b, d = s[t[0]], s[t[1]], s[t[2]]; area = (b[0] - a[0]) * (d[1] - a[1]) - (b[1] - a[1]) * (d[0] - a[0])
            if abs(area) < 1e-9: continue
            x0, x1 = max(0, int(min(a[0], b[0], d[0]))), min(W - 1, int(max(a[0], b[0], d[0])) + 1); y0, y1 = max(0, int(min(a[1], b[1], d[1]))), min(H - 1, int(max(a[1], b[1], d[1])) + 1)
            if x0 > x1 or y0 > y1: continue
            gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + .5, np.arange(y0, y1 + 1) + .5)
            w1 = ((gx - a[0]) * (d[1] - a[1]) - (gy - a[1]) * (d[0] - a[0])) / area; w2 = ((b[0] - a[0]) * (gy - a[1]) - (b[1] - a[1]) * (gx - a[0])) / area; w0 = 1 - w1 - w2
            iz = w0 / c[t[0], 2] + w1 / c[t[1], 2] + w2 / c[t[2], 2]
            m = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
            m &= 1 / np.where(m, iz, 1) < zb[y0:y1 + 1, x0:x1 + 1]
            if not m.any(): continue
            if uv is None: px = np.tile(np.array(tex, float), (m.sum(), 1))
            else:
                U = sum(w * uv[i][0] / c[i, 2] for w, i in zip((w0, w1, w2), t)) / iz; V = sum(w * uv[i][1] / c[i, 2] for w, i in zip((w0, w1, w2), t)) / iz
                px = tex[np.clip(V[m].astype(int), 0, tex.shape[0] - 1), np.clip(U[m].astype(int), 0, tex.shape[1] - 1)].astype(float)
                if px.shape[1] == 4:
                    keep = px[:, 3] > 25; mm = m.copy(); mm[m] = keep; m = mm; px = px[keep][:, :3]
            zb[y0:y1 + 1, x0:x1 + 1][m] = (1 / iz)[m]; out[y0:y1 + 1, x0:x1 + 1][m] = px * sh
    return out.astype(np.uint8)

def rifle_quads(img, tint=(232, 72, 63), back=0., turn=0., cart=None):
    out = []; tex = img; tt = img.astype(float).copy(); tt[..., :3] *= np.array(tint) / 255; tt = tt.astype(np.uint8)
    for p in parts.values():
        for q in p.quads:
            v, n, t = q['v'], q['n'], tex
            if p.name == 'bolt':
                a = math.radians(turn); R_ = np.array([[math.cos(a), -math.sin(a), 0], [math.sin(a), math.cos(a), 0], [0, 0, 1]]); o = np.array([0, .45, 0])
                v = (v - o) @ R_.T + o + np.array([0, 0, back]); n = R_ @ n
            if p.name == 'cartridge':
                if cart is None: continue
                v = v + np.array(cart); t = tt
            out.append((v, q['uv'], t, n))
    return out

if __name__ == '__main__':
    img = bake(); write(img)
    if len(sys.argv) > 2 and sys.argv[1] == 'preview':
        d = sys.argv[2]; os.makedirs(d, exist_ok=True); mid = (0, -1, -10.5)
        closed = rifle_quads(img); opened = rifle_quads(img, back=2.7, turn=70, cart=(.05, .4, -9.3))
        views = [raster(closed, (44, 6, -14), mid), raster(closed, (-42, 8, -22), mid), raster(opened, (26, 20, 8), mid), raster(closed, (16, 6, -48), mid),
                 raster(opened, (13, 12, -3), (0, -.3, -8.5), fov=40), raster(closed, (-20, -14, -30), mid, fov=36)]
        sheet = np.vstack([np.hstack(views[i:i + 2]) for i in (0, 2, 4)]); Image.fromarray(sheet).save(os.path.join(d, 'rifle_sheet.png'))
