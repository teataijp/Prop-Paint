#!/usr/bin/env python3
"""Meshes, textures and placements of the scenery fixture (src/dev/resources), one of every feature the engine has. Needs numpy and Pillow.
Not an example of good looks: see the mesh kit (tools/mesh) for that."""
import json, math, os
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'); RES = os.path.join(ROOT, 'src/dev/resources')
MESH = os.path.join(RES, 'assets/paintedprophunt/scenery/demo'); TEX = os.path.join(RES, 'assets/paintedprophunt/textures/scenery/demo')
rng = np.random.default_rng(7)

def norm(v): v = np.asarray(v, float); return v / max(1e-9, np.linalg.norm(v))
class Group:
    def __init__(self, tex, mode='solid', smooth=False): self.tex, self.mode, self.smooth, self.v, self.shade = tex, mode, smooth, [], None
    def quad(self, p, uv, n=None):
        """corners against the clock from outside"""
        p = np.array(p, float); m = norm(np.cross(p[2] - p[0], p[3] - p[1])) if n is None else None
        for i in range(4): self.v += [round(float(x), 5) for x in (*p[i], *uv[i], *(m if n is None else norm(n[i])))]
    def box(self, a, b, uv=None, open_=()):
        (x0, y0, z0), (x1, y1, z1) = a, b; f = {'n': [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)], 's': [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)], 'w': [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
            'e': [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)], 'u': [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], 'd': [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)]}
        for k, p in f.items():
            if k in open_: continue
            q = np.array(p, float); w, h = np.linalg.norm(q[3] - q[0]), np.linalg.norm(q[1] - q[0]); u = uv or (0, 0, min(1, w / 4), min(1, h / 4)); self.quad(p, [(u[0], u[1]), (u[0], u[3]), (u[2], u[3]), (u[2], u[1])])
    def out(self): return {'texture': self.tex, 'mode': self.mode, 'smooth': self.smooth, 'vertices': self.v, **({'shade': self.shade} if self.shade else {})}

def save(name, groups, boxes=()):
    os.makedirs(MESH, exist_ok=True); json.dump({'groups': [g.out() for g in groups], 'collision': [list(map(float, b)) for b in boxes]}, open(os.path.join(MESH, name + '.json'), 'w'), separators=(',', ':')); print(name, sum(len(g.v) for g in groups) // 32, 'quads', len(boxes), 'boxes')
def picture(name, a): os.makedirs(TEX, exist_ok=True); Image.fromarray(a.astype(np.uint8)).save(os.path.join(TEX, name + '.png'))
D = 'paintedprophunt:scenery/demo/'

def textures():
    a = np.zeros((64, 64, 4)); a[..., 3] = 255                                     # ashlar, 4 blocks wide
    for y in range(64):
        for x in range(64):
            r = y // 8; bx = (x + r % 2 * 8) % 64; s = 150 + (hash((bx // 16, r)) % 28) + rng.integers(-6, 7); s -= 38 * (y % 8 == 7 or bx % 16 == 15) - 14 * (y % 8 == 0)
            a[y, x, :3] = (s, s * .95, s * .84)
    picture('stone', a)
    b = np.zeros((16, 16, 4)); b[..., 3] = 255; b[..., :3] = [(222, 60, 52), (250, 196, 54), (48, 164, 160), (246, 240, 226)][0]
    for i, c in enumerate([(222, 60, 52), (250, 196, 54), (48, 164, 160), (246, 240, 226)]): b[:, i * 4:i * 4 + 4, :3] = np.array(c) + rng.integers(-7, 8, (16, 4, 1))
    picture('paint', np.clip(b, 0, 255))
    l = np.zeros((16, 16, 4)); 
    for y in range(16):
        for x in range(16): l[y, x] = (70 + 22 * ((x * 5 + y * 3) % 4), 150 + 18 * ((x + y * 7) % 3), 60, 255 if (x * 7 + y * 13 + x * y) % 5 > 1 else 0)
    picture('leaf', l)
    g = np.zeros((16, 16, 4)); g[...] = (130, 210, 230, 110); g[0, :] = g[-1, :] = g[:, 0] = g[:, -1] = (235, 250, 255, 200); picture('glass', g)
    w = np.zeros((16, 16, 4)); w[...] = (255, 214, 120, 255); w[4:12, 4:12] = (255, 246, 214, 255); picture('bulb', w)
    for n, (w, h) in {'picture_a': (48, 48), 'picture_b': (40, 32)}.items():        # hills under a low sun; every texel its own shade
        p = np.zeros((h, w, 4)); p[..., 3] = 255
        for y in range(h):
            for x in range(w):
                hill = h * .62 + 4 * math.sin(x / 5) + 2 * math.sin(x / 2.3 + 1); sun = math.hypot(x - w * .68, y - h * .34)
                c = (250, 214, 90) if sun < h * .13 else (236 - y * 2, 150 + y, 120 + y) if y < hill else (40 + (x * 3 + y) % 17, 120 - (y - int(hill)) * 2, 96)
                p[y, x, :3] = np.array(c) + (x * 5 + y * 3) % 7
        picture(n, np.clip(p, 0, 255))

def meshes():
    c = Group('minecraft:block/white_concrete'); c.box((-.5, 0, -.5), (.5, 1, .5), (0, 0, 1, 1)); save('cube', [c], [(-.5, 0, -.5, .5, 1, .5)])
    # an arch: 4 wide, 1 deep, opening 2.4 wide and 2.6 high
    a = Group(D + 'stone'); n = 14; ro, ri = 2., 1.2; base = 1.4; boxes = [(-2, 0, -.5, -1.2, base, .5), (1.2, 0, -.5, 2, base, .5)]
    for s in (-1, 1): x0, x1 = sorted((s * 1.2, s * 2)); a.box((x0, 0, -.5), (x1, base, .5), open_=('u',))
    for i in range(n):
        t0, t1 = math.pi * i / n, math.pi * (i + 1) / n; P = lambda r, t, z: (r * math.cos(t), base + r * math.sin(t), z); u0, u1 = i / n, (i + 1) / n
        a.quad([P(ro, t1, .5), P(ri, t1, .5), P(ri, t0, .5), P(ro, t0, .5)], [(u1, 0), (u1, .2), (u0, .2), (u0, 0)]); a.quad([P(ro, t0, -.5), P(ri, t0, -.5), P(ri, t1, -.5), P(ro, t1, -.5)], [(u0, 0), (u0, .2), (u1, .2), (u1, 0)])
        a.quad([P(ro, t0, .5), P(ro, t0, -.5), P(ro, t1, -.5), P(ro, t1, .5)], [(u0, 0), (u0, .25), (u1, .25), (u1, 0)]); a.quad([P(ri, t1, .5), P(ri, t1, -.5), P(ri, t0, -.5), P(ri, t0, .5)], [(u1, 0), (u1, .25), (u0, .25), (u0, 0)])
        xs = [r * math.cos(t) for r in (ri, ro) for t in (t0, t1)]; ys = [base + r * math.sin(t) for r in (ri, ro) for t in (t0, t1)]; boxes.append((min(xs), min(ys), -.5, max(xs), max(ys), .5))
    save('arch', [a], boxes)
    # lamp: painted foot (smooth), glowing bulb, glass around it, leaves, with a baked shadow on the foot
    f, b, g, l = Group(D + 'paint', smooth=True), Group(D + 'bulb', 'glow'), Group(D + 'glass', 'translucent'), Group(D + 'leaf', 'cutout'); f.shade = []
    for i in range(12):
        t0, t1 = 2 * math.pi * i / 12, 2 * math.pi * (i + 1) / 12; prof = [(.35, 0), (.35, .1), (.12, .3), (.1, 1.2), (.3, 1.3)]
        for (r0, y0), (r1, y1) in zip(prof, prof[1:]):
            q = lambda r, t, y: (r * math.sin(t), y, r * math.cos(t)); s = norm((y1 - y0, r0 - r1)); m = lambda t: (math.sin(t) * s[0], s[1], math.cos(t) * s[0])
            f.quad([q(r1, t0, y1), q(r0, t0, y0), q(r0, t1, y0), q(r1, t1, y1)], [(.55, 0), (.55, 1), (.7, 1), (.7, 0)], [m(t0), m(t0), m(t1), m(t1)]); f.shade += [1 if y1 > .2 else .8, 1 if y0 > .2 else .6, 1 if y0 > .2 else .6, 1 if y1 > .2 else .8]
        f.quad([(0, 1.3, 0), (.3 * math.sin(t0), 1.3, .3 * math.cos(t0)), (.3 * math.sin(t1), 1.3, .3 * math.cos(t1)), (.3 * math.sin(t1), 1.3, .3 * math.cos(t1))], [(.3, .5)] * 4, [(0, 1, 0)] * 4); f.shade += [1] * 4
    b.box((-.125, 1.35, -.125), (.125, 1.6, .125), (0, 0, 1, 1)); g.box((-.28, 1.3, -.28), (.28, 1.8, .28), (0, 0, 1, 1), ('d',))
    for r in (0, math.pi / 2):
        x, z = math.cos(r) * .5, math.sin(r) * .5; p = [(-x, 1, -z), (-x, 0, -z), (x, 0, z), (x, 1, z)]; l.quad(p, [(0, 0), (0, 1), (1, 1), (1, 0)]); l.quad([p[3], p[2], p[1], p[0]], [(1, 0), (1, 1), (0, 1), (0, 0)])
    save('lamp', [f, b, g, l], [(-.3, 0, -.3, .3, 1.8, .3)])
    # a wheel about its own middle, for spinning around z
    w = Group(D + 'paint'); n = 16
    for i in range(n):
        t0, t1 = 2 * math.pi * i / n, 2 * math.pi * (i + 1) / n; u = i % 4 / 4 + .05; P = lambda r, t, z: (r * math.cos(t), r * math.sin(t), z); k = [(u, 0), (u, 1), (u + .15, 1), (u + .15, 0)]
        for z, s in ((.1, 1), (-.1, -1)): q = [P(2, t1, z), P(1.6, t1, z), P(1.6, t0, z), P(2, t0, z)]; w.quad(q[::s], k)
        w.quad([P(2, t0, .1), P(2, t0, -.1), P(2, t1, -.1), P(2, t1, .1)], k); w.quad([P(1.6, t1, .1), P(1.6, t1, -.1), P(1.6, t0, -.1), P(1.6, t0, .1)], k)
    w.box((-1.6, -.06, -.06), (1.6, .06, .06), (.8, 0, .95, 1)); w.box((-.06, -1.6, -.06), (.06, 1.6, .06), (.8, 0, .95, 1)); save('wheel', [w])
    # hanging board, pivot at the top; a drum with a body; a duck; a wall
    s = Group(D + 'paint'); s.box((-1, -1.2, -.06), (1, -.3, .06), (.3, 0, .45, 1)); s.box((-.8, -.3, -.03), (-.74, 0, .03), (.8, 0, .95, 1)); s.box((.74, -.3, -.03), (.8, 0, .03), (.8, 0, .95, 1)); save('board', [s])
    d = Group(D + 'paint')
    for i in range(8):
        t0, t1 = 2 * math.pi * i / 8, 2 * math.pi * (i + 1) / 8; u = i % 2 / 4 + .02; q = lambda t, y: (.8 * math.sin(t), y, .8 * math.cos(t)); d.quad([q(t0, 1), q(t0, 0), q(t1, 0), q(t1, 1)], [(u, 0), (u, 1), (u + .2, 1), (u + .2, 0)]); d.quad([(0, 1, 0), q(t0, 1), q(t1, 1), q(t1, 1)], [(.6, .5), (.52, 1), (.7, 1), (.7, 1)])
    save('drum', [d], [(-.6, 0, -.6, .6, 1, .6)])
    k = Group(D + 'paint'); k.box((-.3, 0, -.4), (.3, .45, .4), (.27, 0, .48, 1)); k.box((-.2, .45, .1), (.2, .85, .45), (.27, 0, .48, 1)); k.box((-.12, .55, .45), (.12, .65, .65), (.02, 0, .23, 1)); save('duck', [k])
    m = Group(D + 'stone'); m.box((-1.5, 0, -.25), (1.5, 2, .25)); save('wall', [m], [(-1.5, 0, -.25, 1.5, 2, .25)])

def places():
    p = lambda mesh, pos, **k: {'mesh': 'demo/' + mesh, 'pos': pos, **k}
    extra = {
        'scenery': [p('cube', [33.5, 4, 30.5]), p('arch', [37, 4, 31.5]), p('lamp', [40.5, 4, 29.5]), p('cube', [32.5, 4, 34.5], scale=.5, yaw=30, pitch=25),
                    p('wheel', [33.5, 8, 28.5], motion={'type': 'spin', 'axis': 'z', 'degrees_per_second': 30}), p('board', [36.5, 9.5, 20.5], motion={'type': 'swing', 'degrees': 20, 'seconds': 3}), p('drum', [39, 4, 34], motion={'type': 'spin', 'degrees_per_second': 40}),
                    p('duck', [36.5, 7, 19], motion={'type': 'orbit', 'radius': 2, 'degrees_per_second': 45, 'height': .2, 'seconds': 2}), p('wall', [33.6, 4, 21], yaw=30), p('cube', [40.5, 4, 20.5], solid=False)],
        'texts': [{'text': 'SCENERY', 'pos': [37, 8.6, 31.5], 'yaw': 180, 'size': .9, 'color': '#ffcc33', 'outline': '#2b2440', 'depth': .3}, {'text': 'glow', 'pos': [41.8, 8.4, 34.5], 'yaw': 90, 'size': .6, 'style': 'bold', 'color': '#ff5a8a', 'glow': True, 'depth': .1},
                  {'text': 'Hello\nyou', 'pos': [33.5, 6.6, 33.5], 'size': .4, 'style': 'hand', 'color': '#f6f0e2', 'outline': '#2a8f8a', 'billboard': True, 'motion': {'type': 'bob', 'height': .1, 'seconds': 3}}, {'text': 'HUNT', 'pos': [36.5, 11, 20], 'yaw': 0, 'size': 1, 'color': '#de3c34', 'phases': ['hunt']}],
        'canvases': [{'id': 'hills', 'corner': [42, 5, 33], 'facing': 'west', 'w': 3, 'h': 3, 'texture': 'demo/picture_a'}, {'id': 'askew', 'corner': [42, 5.25, 26.25], 'facing': 'west', 'w': 2.5, 'h': 2, 'texture': 'demo/picture_b'}],
        'ropes': [{'from': [41, 4, 33], 'to': [42, 7, 36]}]}
    os.makedirs(os.path.join(RES, 'scenery_demo'), exist_ok=True); json.dump(extra, open(os.path.join(RES, 'scenery_demo/extra.json'), 'w'), indent=1)

if __name__ == '__main__': textures(); meshes(); places()
