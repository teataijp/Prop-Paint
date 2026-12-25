#!/usr/bin/env python3
"""Scenery of the map Detention. See docs/MESH_KIT.md; placement is in tools/assets/map_detention.py.
  detention.py            writes all meshes"""
import os, sys; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
import numpy as np
TEAL, MUSTARD, RED, CREAM, INK = '#2f8f86', '#e2a72e', '#c8402f', '#f2e9d2', '#2a2733'

# ---- 3x5 pixel letters for boards and labels
_F = dict(zip('ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.,!?:-+=/ ', '''757 5 5|656 5 6|744 4 7|655 5 6|746 4 7|746 4 4|745 5 7|557 5 5|722 2 7|111 5 7|556 5 5|444 4 7|577 5 5|755 5 5|755 5 7|757 4 4|755 7 1|756 5 5|746 1 7|722 2 2|555 5 7|555 5 2|557 7 5|552 5 5|552 2 2|712 4 7|755 5 7|262 2 7|717 4 7|717 1 7|557 1 1|747 1 7|747 5 7|711 2 2|757 5 7|757 1 7|000 0 2|000 2 4|222 0 2|712 0 2|020 2 0|007 0 0|027 2 0|070 7 0|112 4 4|000 0 0'''.replace(' ', '').split('|')))
_F['A'] = '75755'; _F['S'] = '74717'
def write(a, s, x, y, c, k=1):
    """Writes pixel text into an RGBA array, k pixels per dot."""
    for ch in s.upper():
        g = _F.get(ch, '00000')
        for r in range(5):
            for q in range(3):
                if int(g[r]) >> (2 - q) & 1: a[y + r * k:y + r * k + k, x + q * k:x + q * k + k] = c
        x += 4 * k
    return x
R = np.random.RandomState(4)
def slate(w, h, col=(48, 84, 70)):
    a = np.zeros((h, w, 4), np.uint8); n = (R.rand(h // 4 + 1, w // 9 + 1).repeat(4, 0).repeat(9, 1)[:h, :w] - .5) * 9 + (R.rand(h, w) - .5) * 5
    for i in range(3): a[..., i] = np.clip(col[i] + n, 0, 255)
    a[..., 3] = 255; return a
CH = [(238, 234, 220, 255), (214, 212, 200, 255), (244, 214, 120, 255), (240, 150, 130, 255), (150, 205, 225, 255)]
def board(w, h, img):
    """Slate with an oak frame and a chalk ledge, hangs with its back on z = 0, foot at y = 0."""
    f = wood('#a9743c'); m = quad([(-w / 2, h, .05), (-w / 2, 0, .05), (w / 2, 0, .05), (w / 2, h, .05)], Pic(img)).dense(2)
    for y in (-.1, h): m += box(w + .2, .1, .09, f, .02).at(0, y, .045)
    for x in (-1, 1): m += box(.1, h, .09, f, .02).at(x * (w / 2 + .05), 0, .045)
    m += box(w * .8, .05, .16, f, .01).at(0, -.12, .1)
    for i, c in enumerate(('#f7f3ea', '#e8c04a', '#e07a68', '#f7f3ea')): m += box(.16, .04, .04, chalk(c)).at(-w * .3 + i * w * .17, -.07, .12)
    return m + box(.26, .09, .1, wood('#6b4a2c'), .01, bottom=fabric('#d8d2c0')).at(w * .3, -.07, .1)
def board_lines():
    w, h_ = 11, 3; a = slate(w * 32, h_ * 32, (44, 50, 56)); y = 4; n = 0; L = 'I MUST NOT PAINT THE FURNITURE'
    while y < h_ * 32 - 6:
        x = 5 + R.randint(3)
        for c in range(2):
            s = L if (n not in (7, 16)) else ('I MUST NOT PAINT THE FERRET' if n == 7 else 'I MUST NOT BE A FURNITURE'); s = s if y < h_ * 32 - 18 or c == 0 else s[:17]; write(a, '%d.' % (71 + n), x, y, CH[1]); write(a, s, x + 16 + R.randint(3), y + R.randint(2), CH[R.randint(2)]); x += 172; n += 1
        y += 8
    return board(w, h_, a)
# ---- heroes
def news(c0='#d9d2be'):
    """Newspaper strips: grey lines of text on yellowed paper."""
    return paper(c0).on(lambda c: (c.v % 4 == 1) & (h(c.u // 3, c.v // 4, 5) > .3) & (c.u % 13 > 1), Mat('#8f8a80', edge=0, rough=.5))
def flat(m): # everything near the ground stands exactly on it
    def f(p): q = p.copy(); q[:, 1] = np.where(q[:, 1] < .07, 0, q[:, 1]); return q
    return m.map(f, False)
def dino():
    """Papier-mache tyrant with a school scarf, built by class 3B. Looks to +z, 8 long, 7.6 high."""
    skin = paper('#86c295', edge=1.2, ao=1.8).on(lambda c: h(np.floor(c.x * 1.7 + .3 * c.y), np.floor(c.y * 1.6), np.int64(3)) * .55 + h(np.floor(c.z * 1.5 + c.y * .4), np.floor(c.y * 1.6) + 40, 7) * .45 > .66, news())
    skin = skin.on(lambda c: (vn3(c, .62, 9) > .70), paper('#e0b04a')).on(lambda c: (vn3(c, .3, 12) > .86), paper('#c8553d'))
    belly = paper('#f3e8c8', ao=1.8); m = Mesh()
    path = curve([(0, 5.6, -4.6), (0, 4.4, -3.4), (0, 3.9, -2.), (0, 3.95, -.7), (0, 4.4, .5), (0, 5.3, 1.25), (0, 6.2, 1.75)], 3); n = len(path); keys = [.07, .3, .72, 1.18, 1.12, .74, .56]; rad = [float(np.interp(i / (n - 1) * 6, range(7), keys)) for i in range(n)]
    m += tube(path, 1, skin, 10, radii=rad).paint(belly, lambda c, n_: n_[1] < -.55 and -2.6 < c[2] < 1.4)
    # head: skull, brow, open jaw with paper teeth
    m += box(1.25, .72, 1.75, skin, .16).at(0, 6.25, 2.35) + box(1.0, .4, .9, skin, .12).at(0, 6.88, 1.95); m += box(1.05, .3, 1.5, belly, .09, top=paper('#b5483c')).rot('x', 17).at(0, 5.72, 2.3)
    for s in (-1, 1):
        for i in range(5): m += cone(.085, .24, paper('#fbf7ea'), 4).rot('x', 180).at(s * .5, 6.29, 1.95 + i * .27)
        for i in range(3): m += cone(.07, .18, paper('#fbf7ea'), 4).at(s * .4, 5.72, 2.35 + i * .25)
        m += sphere(.24, porcelain('#fbf7ea'), 8, 5).at(s * .56, 6.95, 2.22) + sphere(.12, painted(INK), 6, 4).at(s * .72, 6.97, 2.36) + box(.12, .1, .12, painted(INK)).at(s * .3, 6.85, 3.2)
        # small arms holding nothing, big legs
        m += tube([(s * .75, 4.55, 1.), (s * 1.05, 4.05, 1.35), (s * .85, 3.95, 1.85)], .15, skin, 6, radii=[1.3, 1., .7]); m += box(.24, .12, .22, belly, .03).at(s * .82, 3.86, 1.95)
        m += tube(curve([(s * .85, 4.2, -.9), (s * 1.15, 3.0, -.35), (s * 1.08, 1.7, -1.1), (s * 1.08, .35, -.7)], 3), 1, skin, 8, radii=[float(np.interp(i / 9 * 3, range(4), [.72, .62, .34, .3])) for i in range(10)])
        m += box(.95, .36, 1.35, skin, .11).at(s * 1.08, 0, -.4)
        for i in (-1, 0, 1): m += box(.22, .16, .28, painted('#efe3c2'), .04).at(s * 1.08 + i * .3, .02, .36)
    # cardboard spines, scarf, tape
    for i in range(3, n - 2): p = path[i]; m += extrude([(-.22, 0), (.22, 0), (0, .5)], .08, cardboard(), bevel=0).at(0, 0, -.04).rot('y', 90).rot('x', -18).at(0, p[1] + rad[i] * .93, p[2]) if i % 2 else Mesh()
    sc = fabric(RED).stripes(fabric(MUSTARD), 4, 6, 'u'); m += torus(.72, .2, sc, 12, 6).rot('x', 38).at(0, 5.25, 1.2) + box(.38, 1.5, .1, sc, .02).rot('z', 7).at(.5, 3.75, 1.98) + box(.36, 1.1, .1, sc, .02).rot('z', -9).at(.15, 4.1, 1.95)
    m.boxes = [(-1.55, 0, -1.15, -.6, 2.6, .35), (.6, 0, -1.15, 1.55, 2.6, .35), (-1.1, 2.8, -2.4, 1.1, 5.2, 1.4), (-.65, 5.2, .9, .65, 7.3, 3.2)]
    return flat(m.jitter(.02, 5))
def globe_ball():
    def world(c):
        l = np.arctan2(c.x, c.z); y = c.y; x, zz = np.sin(l), np.cos(l); n = vn((x + 2) * 2.1, (y + 2) * 2.3, 31) * .5 + vn((zz + 2) * 2.2, (y + 2) * 1.9, 8) * .5 + (vn((x + 3) * 6, (y * 6 + zz * 5) + 30, 4) - .5) * .28; o = np.empty((len(x), 3)); pal = [mats.rgb(q) for q in ('#2b6fa3', '#3f8fbe', '#6fae4e', '#4f8f3a', '#dcb85a', '#f4f2ea')]
        g = h(c.u, c.v, 3); o[:] = pal[0]; o[n > .43] = pal[1]; o[n > .52] = pal[2]; o[(n > .52) & (g > .7)] = pal[3]; o[(n > .52) & (np.abs(y) < .28)] = pal[4]; o[(n > .52) & (np.abs(y) < .28) & (g > .72)] = pal[2]; o[np.abs(y) > .9 - .08 * g] = pal[5]
        line = (np.abs(((l / (pi / 6)) % 1) - .5) > .475) | (np.abs((y * 3) % 1 - .5) > .478); o[line] = o[line] * .82; return o
    return sphere(1, paint(world, ao=0, edge=0), 16, 10) + cylinder(.05, 2.24, brass(), 6).at(0, -1.12, 0)
def globe_stand():
    b = brass(); w = wood('#7a4526'); m = torus(1.2, .06, b, 24, 6, 360).rot('x', 90); m += cylinder(.14, .5, w, 8, .1).at(0, -1.72, 0) + cylinder(.62, .16, w, 12, .5, .04).at(0, -1.88, 0)
    for i in range(12): m += box(.03, .06, .15, painted(INK)).at(0, 1.23, 0).rot('z', 30 * i)
    return m
def clock_face():
    """Outer clock of the tower, 5 blocks across, back on z = 0. Ten minutes past the last bell."""
    r = 2.35; f = porcelain('#f3ead4'); m = cylinder(r, .14, f, 24).rot('x', 90) + torus(r + .03, .16, metal(MUSTARD), 24, 6).rot('x', 90).at(0, 0, .12) + torus(1.45, .035, painted(TEAL), 24, 4).rot('x', 90).at(0, 0, .15)
    for i in range(60):
        big = i % 5 == 0
        if big: m += box(.2 if i % 15 else .28, .5 if i % 15 else .62, .06, painted(INK), .015).at(0, 1.62, .17).rot('z', 6 * i)
    m += extrude([(-.13, -.45), (.13, -.45), (.09, .95), (.2, 1.), (0, 1.3), (-.2, 1.), (-.09, .95)], .07, painted(INK), bevel=.02).rot('z', -105).at(0, 0, .22) + extrude([(-.09, -.55), (.09, -.55), (.05, 1.7), (0, 1.95), (-.05, 1.7)], .06, painted(RED), bevel=.02).rot('z', -60).at(0, 0, .3)
    return m + cylinder(.17, .14, brass(), 8, .12).rot('x', 90).at(0, 0, .25)
def bus():
    """The school bus. 11.2 long along z, 3 wide. The floor is one block above the road, room to crawl."""
    ye, dk, gl = painted(MUSTARD), painted(INK), glass('#9fd0dc', .55); W = 1.45; m = Mesh()
    side = [(-5.5, 1.0), (4.0, 1.0), (5.5, 1.0), (5.6, 1.3), (5.5, 2.35), (4.35, 2.55), (3.9, 3.95), (3.6, 4.15), (-5.2, 4.15), (-5.5, 3.9)]
    body = ye.on(lambda c: (np.abs(c.y - 1.55) < .06) | (np.abs(c.y - 2.28) < .06), dk).grimy(.8)
    m += extrude([(-z, y) for z, y in side][::-1], 2 * W, body, ye, .08).at(0, 0, -W).rot('y', 90)
    for s in (-1, 1):
        for i in range(6): z = -4.75 + i * 1.32; m += box(.06, .95, 1.06, dk, .02).at(s * (W + .0), 2.62, z) + quad([(s * (W + .04), 3.48, z + s * .45), (s * (W + .04), 2.7, z + s * .45), (s * (W + .04), 2.7, z - s * .45), (s * (W + .04), 3.48, z - s * .45)], porcelain('#a9d3dd').on(lambda c: ((c.u + c.v) % 14 < 3), porcelain('#d8eef0')))
        for z in (-3.6, 3.9): m += cylinder(.62, .34, painted('#35323d'), 14, bevel=.06).rot('z', 90).at(s * W + .17 - (s > 0) * .1, .62, z) + cylinder(.28, .4, porcelain('#d8d2c4'), 8).rot('z', 90).at(s * W + .2 - (s > 0) * .02, .62, z)
        m += cylinder(.2, .1, bulb('#fff0b8'), 10).rot('x', 90).at(s * 1.05, 1.85, 5.53) + box(.24, .16, .06, plastic(RED), .02).at(s * 1.15, 1.7, -5.55) + cylinder(.1, .1, plastic('#ff8a3c'), 6).rot('x', 90).at(s * 1.05, 4.0, 3.8)
        m += tube([(s * 1.3, 2.46, 4.7), (s * 1.75, 3.0, 4.9)], .035, iron(), 5) + box(.28, .42, .08, iron(), .03).at(s * 1.8, 2.9, 4.9)
    # windscreen, grille, bumpers, door, roof hatch
    m += quad([(-1.2, 3.8, 4.0), (-1.2, 2.72, 4.34), (1.2, 2.72, 4.34), (1.2, 3.8, 4.0)], porcelain('#a9d3dd').on(lambda c: ((c.u + c.v) % 18 < 4), porcelain('#d8eef0'))) + box(1.5, .6, .08, iron().stripes(dk, 1, 2, 'v'), .02).at(0, 1.4, 5.56)
    for z in (5.62, -5.6): m += box(2.8, .24, .22, metal('#8d97a3'), .05).at(0, 1.02, z)
    m += box(1.5, .14, 1.1, painted('#f2c766'), .04).at(0, 4.15, -2.5) + letters('SCHOOL', .36, .05, painted(INK), steps=1).at(0, 3.72, 0).at(0, 0, 4.12)
    for s in (-1, 1): m += letters('PRETTY LATE EXPRESS', .4, .04, painted(INK), steps=1).rot('y', 90 * s).at(s * W, 1.72, -.9)
    m.boxes = [(-1.5, 1.0, -5.55, 1.5, 2.45, 5.55), (-1.5, 2.45, -5.55, 1.5, 4.15, 4.2)] + [(s * 1.45 - .2, 0, z - .6, s * 1.45 + .2, 1.1, z + .6) for s in (-1, 1) for z in (-3.6, 3.9)]
    return m
def duck():
    """Bath duck, 3.6 high, on duty since 1987."""
    y = plastic('#f6c23a', ao=.9, edge=.4); m = sphere(1.35, y, 14, 8, 1.0).scale(1, 1, 1.2, retex=False).at(0, 1.0, 0) + sphere(.85, y, 12, 8, .82).at(0, 2.55, .55)
    m += tube([(0, 1.4, -1.2), (0, 1.75, -1.75), (0, 2.15, -1.95)], 1, y, 8, radii=[.7, .42, .06])
    for s in (-1, 1): m += sphere(.7, plastic('#e8a622'), 8, 6, .42).scale(.35, 1, 1.15, retex=False).rot('z', s * -12).at(s * 1.25, 1.25, -.2) + sphere(.13, porcelain(), 6, 4).at(s * .42, 2.8, 1.24) + sphere(.09, painted(INK), 6, 4).at(s * .44, 2.8, 1.34)
    m += box(.7, .16, .62, plastic('#e4672c'), .06).at(0, 2.42, 1.5) + box(.6, .1, .5, plastic('#c9531f'), .04).at(0, 2.3, 1.45)
    m.boxes = [(-1.3, 0, -1.4, 1.3, 1.95, 1.4), (-.75, 1.95, -.2, .75, 3.35, 1.3)]; return m.smooth()
def slide():
    """From the tree house down to the yard: 7 high, 9 long along +z, chute 1.3 wide."""
    red, st = plastic(RED), metal('#8d97a3'); P = curve([(0, 7.02, 0), (0, 6.95, .8), (0, 5.4, 2.4), (0, 3.2, 4.5), (0, 1.0, 6.4), (0, .45, 7.4), (0, .4, 8.)], 4); sec = [(-.72, 0), (.72, 0), (.72, .42), (.62, .42), (.62, .1), (-.62, .1), (-.62, .42), (-.72, .42)]
    m = sweep(sec, P, red, up=(0, 1, 0)); 
    for z, y in ((2.4, 5.35), (4.5, 3.15), (6.4, .95)):
        for s in (-1, 1): m += tube([(s * .8, 0, z), (s * .7, y, z)], .06, st, 6)
    m += tube([(-.74, 7.1, .1), (-.74, 8.1, .1), (.74, 8.1, .1), (.74, 7.1, .1)], .06, painted(MUSTARD), 6)
    for i in range(16): z0 = i * .5; y = float(np.interp(z0 + .25, [p[2] for p in P], [p[1] for p in P])); m.solid((-.7, max(0, y - .55), z0, .7, y + .08, z0 + .5))
    return flat(m)

# ---- supporting pieces
def bike(col=RED):
    fr, bl, m = painted(col), painted('#35323d'), Mesh()
    for z in (-.55, .55): m += torus(.36, .04, bl, 14, 4).rot('z', 90).at(0, .4, z) + sum((box(.012, .7, .012, metal('#b8bec6')).at(0, -.35, 0).rot('x', 36 * i).at(0, .4, z) for i in range(5)), Mesh())
    for a, b in (((.4, -.55), (.78, -.2)), ((.4, -.55), (.4, -.05)), ((.78, -.2), (.4, -.05)), ((.78, -.2), (.82, .36)), ((.4, -.05), (.72, .38)), ((.4, .55), (.98, .33)), ((.78, -.2), (.95, -.24))): m += tube([(0, a[0], a[1]), (0, b[0], b[1])], .03, fr, 5)
    return m + box(.14, .06, .28, leather(), .02).at(0, .93, -.25) + tube([(-.28, 1.0, .2), (-.2, 1.02, .32), (.2, 1.02, .32), (.28, 1.0, .2)], .022, metal('#b8bec6'), 5) + cylinder(.09, .03, iron(), 8).rot('z', 90).at(.02, .4, -.05) + box(.26, .2, .2, cardboard('#b98a54'), .02).at(0, .82, .58)
def hoop(): # back on z = 0
    bd = painted('#f3ead4').on(lambda c: ((np.abs(c.x) < .36) & (c.y < .75) & (c.y > .15)) & ~((np.abs(c.x) < .29) & (c.y < .68) & (c.y > .22)), painted(RED)); m = box(1.9, 1.2, .08, bd, .02).at(0, 0, .5) + torus(.36, .035, plastic('#e4672c'), 14, 5).at(0, .12, .96); net = Mat(CREAM, mode='cutout', alpha=lambda c: (((c.u + c.v) % 4 == 0) | ((c.u - c.v) % 4 == 0)) + .008, edge=0, ao=0); m += lathe([(.35, .1), (.27, -.15), (.23, -.42)], net, 12).twosided().at(0, .02, .96)
    return m + sum((tube([(s * .5, .6, 0), (s * .3, .6, .48)], .04, iron(), 5) for s in (-1, 1)), Mesh())
def solar():
    """Mobile of the planets, origin at the hook, 5 blocks across."""
    b = brass(); m = cylinder(.03, 1.2, b, 5).at(0, -1.2, 0) + sphere(.55, bulb('#ffc75a'), 12, 8).at(0, -1.7, 0)
    for i, (r, s, c) in enumerate(((1.0, .16, '#c8553d'), (1.5, .24, '#e0b04a'), (2.0, .26, '#3f8fbe'), (2.5, .4, '#d08a4a'))):
        a = 100 * i + 20; q = Mesh() + tube([(0, -1.0 - .08 * i, 0), (0, -1.0 - .08 * i, r)], .025, b, 5) + cylinder(.012, .7, b, 4).at(0, -1.7 - .08 * i, r) + sphere(s, painted(c).stripes(painted(c).tint('#ffffff', .3), 2, 3, 'v'), 9, 6).at(0, -1.7 - .08 * i, r)
        if i == 3: q += torus(.62, .05, painted(CREAM), 14, 4).rot('x', 20).at(0, -1.94, r)
        m += q.rot('y', a)
    return m
def lump(r, col, hole, q, ry=.8): return sphere(r, leaf(col, mode='cutout', alpha=hole, rough=.9, ao=1.2, edge=0), 8, 6, r * ry).rot('y', q.rand() * 50)
def crown(col, dark, seed):
    """Autumn leaves for a trunk one block wide. Stands on the trunk's top, nothing hangs below it. About 3.6 wide."""
    q = np.random.RandomState(seed); hole = lambda c: (h(c.u // 2, c.v // 2, seed) > .2) + .008; m = lump(1.25, dark, hole, q).at(0, 1.35, 0) + cylinder(.3, .5, wood('#6b5a48'), 6).at(0, 0, 0)
    for i in range(5): t = tau * i / 5 + q.rand() * .5; m += lump(.85 + .25 * q.rand(), col, hole, q).at(cos(t) * .95, 1.2 + .5 * q.rand(), sin(t) * .95)
    m += lump(1.05, col, hole, q).at(.1, 2.15, 0); return m.at(0, .02 - min(0, m.bounds()[0][1]), 0)
def sunlit(m):
    """Foliage shading: normals lean to the sky, so a crown glows also on its shady side."""
    for f in m.f:
        if f.mat.mode == 'cutout': n = unit(f.normal() + V(0, .93, 0)); f.n = np.repeat(n[None], len(f.p), 0)
    return m
def crown_great():
    """The old maple: forked branches under one wide dome of leaves, 15 wide, 9 high, stands on a trunk three blocks wide."""
    q = np.random.RandomState(7); hole = lambda c: (h(c.u // 2, c.v // 2, 7) > .24) + .008; bark = Block('oak_log'); m = cylinder(1.35, 1.6, bark, 8, .8); C = ('#f79a34', '#f0832a', '#ffbf4e', '#ea6a2c')
    def l(r, col, ry): return sphere(r, leaf(col, mode='cutout', alpha=hole, rough=.9, ao=.3, edge=0), 9, 6, r * ry).jitter(.32, int(r * 100)).rot('y', q.rand() * 50)
    n = len(curve([(0, 0, 0), (1, 1, 1), (2, 2, 2)], 3))
    for i in range(5):
        a = tau * i / 5 + .3; m += tube(curve([(0, .5, 0), (cos(a) * 1.6, 1.8, sin(a) * 1.6), (cos(a) * 3.6, 3.4, sin(a) * 3.6)], 3), 1, bark, 6, radii=[float(v) for v in np.linspace(.6, .25, n)])
    for i in range(8): a = tau * i / 8 + .2 * q.rand(); r = 4.4 + .5 * (i % 2); m += l(2.5 + .3 * (i % 2), C[i % 4], .62).at(cos(a) * r, 3.7 + .7 * (i % 3) / 2, sin(a) * r)
    for i in range(5): a = tau * i / 5 + .5; m += l(2.6, C[(i + 1) % 4], .7).at(cos(a) * 2.6, 5.7, sin(a) * 2.6)
    return m + l(3., C[0], .62).at(0, 7.1, 0) + l(3.4, C[1], .5).at(0, 4.6, 0)
def beam(w, hh, run, drop):
    """Dusty light falling through a window: starts at its top edge on z = 0, ends just above the floor, hh is the window's height."""
    al = lambda c: np.clip(.17 - .13 * (c.z / run), .02, .2) * np.where(h(c.u // 5, 0, 3) > .35, 1, .6); g = Mat(np.array([[1, .86, .56]] * 4), mode='translucent', alpha=al, edge=0, ao=0, rough=0, dith=0); m = Mesh(); k = run / drop
    for i in range(3): x = -w / 2 + w * i / 2; m += quad([(x, 0, 0), (x, -hh, 0), (x, -drop, (drop - hh) * k), (x, -drop, run)], g)
    return m.twosided()

if __name__ == '__main__':
    k = Kit('detention'); A = k.add
    for f in ('scenery/detention', 'textures/scenery/detention'): # nothing of an older version stays behind
        for q in os.listdir(ASSETS + '/' + f): os.remove('%s/%s/%s' % (ASSETS, f, q))
    A('dino', dino(), 'skin', res=.25, most=160, dist=.45, hidden=False); A('globe_ball', globe_ball(), sheet='globe', ground=False); A('globe_stand', globe_stand().solid((-.9, -1.88, -.9, .9, 1.1, .9)), ground=False)
    A('clock_face', clock_face(), ground=False); A('board_lines', board_lines(), sheet='boards', ground=False); A('hoop', hoop(), ground=False); A('solar', solar(), ground=False)
    A('bus', bus(), sheet='yard'); A('duck', duck(), sheet='yard'); A('slide', slide(), sheet='yard'); A('bike', flat(bike()).solid((-.14, 0, -.92, .14, .95, .92)), sheet='yard'); A('bike_teal', flat(bike(TEAL)).solid((-.14, 0, -.92, .14, .95, .92)), sheet='yard')
    for n, c, d, e in (('crown_orange', '#dd7a28', '#a8502a', 3), ('crown_yellow', '#e8b23c', '#c07a2c', 8), ('crown_red', '#c4452f', '#8a3030', 14)): A(n, sunlit(crown(c, d, e)), sheet='leaves', ground=False, hidden=False)
    A('crown_great', sunlit(crown_great().solid((-1.2, 0, -1.2, 1.2, 1.4, 1.2))), sheet='leaves', ground=False, hidden=False)
    A('beam', beam(4.6, 4, 3.8, 4.9), sheet='light', ground=False, hidden=False); A('beam_gym', beam(3.6, 6, 8, 9.9), sheet='light', ground=False, hidden=False)
    k.write()
