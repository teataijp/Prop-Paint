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
def board_maths():
    w, h_ = 9, 3; a = slate(w * 32, h_ * 32); write(a, '1 CUBE + 1 CUBE', 10, 8, CH[0], 2); write(a, '= WHO MOVED?', 26, 24, CH[2], 2); write(a, 'HOMEWORK: COUNT THE CHAIRS. TWICE.', 10, 82, CH[4])
    cx, cy = 230, 46
    for i in range(44): # a cube in oblique view and a ruler
        for x, y in ((cx - 26 + i, cy - 10), (cx - 26 + i, cy + 34), (cx - 12 + i, cy - 24)): a[y:y + 1, x:x + 1] = CH[0]
        a[cy - 10 + i, cx - 26] = a[cy - 10 + i, cx + 18] = a[cy - 24 + i, cx + 32] = CH[0]
        if i < 14: a[cy - 10 - i, cx - 26 + i] = a[cy - 10 - i, cx + 18 + i] = a[cy + 34 - i, cx + 18 + i] = CH[0]
    for i in range(0, 120, 3): a[58 + (i % 2), 12 + i] = CH[3]; a[58 - (3 if i % 12 == 0 else 1), 12 + i] = CH[3]
    write(a, '7 X 8 = 54', 14, 44, CH[1]); write(a, 'NO', 62, 44, CH[3]); return board(w, h_, a)
def board_menu():
    w, h_ = 4, 2; a = slate(w * 32, h_ * 32, (58, 44, 38))
    write(a, 'TODAY', 34, 5, CH[2], 3)
    for i, s in enumerate(('CAKE', 'SOUP OF THE CAKE', 'CAKE, GRILLED', 'NO FRIDAY')): write(a, s, 12, 26 + i * 9, CH[0 if i < 3 else 3])
    return board(w, h_, a)

# ---- heroes
def news(c0='#d9d2be'):
    """Newspaper strips: grey lines of text on yellowed paper."""
    return paper(c0).on(lambda c: (c.v % 4 == 1) & (h(c.u // 3, c.v // 4, 5) > .3) & (c.u % 13 > 1), Mat('#8f8a80', edge=0, rough=.5))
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
        m += tube([(s * .75, 4.55, 1.), (s * 1.05, 4.05, 1.35), (s * .85, 3.95, 1.85)], .15, skin, 6, radii=[.2, .15, .1]); m += box(.24, .12, .22, belly, .03).at(s * .82, 3.86, 1.95)
        m += tube(curve([(s * .85, 4.2, -.9), (s * 1.15, 3.0, -.35), (s * 1.08, 1.7, -1.1), (s * 1.08, .35, -.7)], 3), 1, skin, 8, radii=[float(np.interp(i / 9 * 3, range(4), [.72, .62, .34, .3])) for i in range(10)])
        m += box(.95, .36, 1.35, skin, .11).at(s * 1.08, 0, -.4)
        for i in (-1, 0, 1): m += box(.22, .16, .28, painted('#efe3c2'), .04).at(s * 1.08 + i * .3, .02, .36)
    # cardboard spines, scarf, tape
    for i in range(3, n - 2): p = path[i]; m += extrude([(-.22, 0), (.22, 0), (0, .5)], .08, cardboard(), bevel=0).at(0, 0, -.04).rot('y', 90).rot('x', -18).at(0, p[1] + rad[i] * .93, p[2]) if i % 2 else Mesh()
    sc = fabric(RED).stripes(fabric(MUSTARD), 4, 6, 'u'); m += torus(.72, .2, sc, 12, 6).rot('x', 38).at(0, 5.25, 1.2) + box(.38, 1.5, .1, sc, .02).rot('z', 7).at(.5, 3.75, 1.98) + box(.36, 1.1, .1, sc, .02).rot('z', -9).at(.15, 4.1, 1.95)
    m.boxes = [(-1.55, 0, -1.15, -.6, 2.6, .35), (.6, 0, -1.15, 1.55, 2.6, .35), (-1.1, 2.8, -2.4, 1.1, 5.2, 1.4), (-.65, 5.2, .9, .65, 7.3, 3.2)]
    return m.jitter(.02, 5)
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
def gear(r, teeth, mat, w=.28, spokes=5):
    pts = []
    for i in range(teeth):
        for d, q in ((-.27, r), (-.14, r + .26), (.14, r + .26), (.27, r)): a = tau * (i + d) / teeth; pts.append((q * cos(a), q * sin(a)))
    holes = [] ; ri, ro = r * .3, r * .74
    for i in range(spokes):
        a0, a1 = tau * (i + .13) / spokes, tau * (i + .87) / spokes; holes.append([(ro * cos(a0 + (a1 - a0) * t / 4), ro * sin(a0 + (a1 - a0) * t / 4)) for t in range(5)] + [(ri * cos(a1 - (a1 - a0) * t / 2), ri * sin(a1 - (a1 - a0) * t / 2)) for t in range(3)])
    return (extrude(pts, w, mat, holes=holes) + cylinder(r * .16, w + .3, iron(), 8).rot('x', 90).at(0, 0, -.15)).at(0, 0, -w / 2)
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
        m += tube([(s * 1.3, 2.6, 4.7), (s * 1.75, 3.0, 4.9)], .035, iron(), 5) + box(.28, .42, .08, iron(), .03).at(s * 1.8, 2.9, 4.9)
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
def crown(col, dark, seed, n=6, r=2.0):
    """Autumn leaves: lumps of cut-out foliage round a darker core."""
    q = np.random.RandomState(seed); hole = lambda c: ((h(c.u // 2, c.v // 2, seed) * .7 + h(c.u, c.v, seed + 1) * .3) > .33) + .008
    a = leaf(col, mode='cutout', alpha=hole, rough=.9, ao=1.2, edge=0); d = leaf(dark, mode='cutout', alpha=lambda c: ((h(c.u // 2, c.v // 2, seed + 5)) > .22) + .008, ao=1., edge=0); m = sphere(r * .72, d, 8, 5, r * .55).at(0, 0, 0)
    for i in range(n): t = tau * i / n + q.rand() * .5; m += sphere(r * (.5 + .16 * q.rand()), a, 7, 5, r * .46).rot('y', q.rand() * 50).at(cos(t) * r * .55, (q.rand() - .45) * r * .55, sin(t) * r * .55)
    m += sphere(r * .58, a, 7, 5, r * .5).at(0, r * .42, 0); return m.jitter(.09 * r, seed)
def slide():
    """From the tree house down to the yard: 7 high, 9 long along +z, chute 1.3 wide."""
    red, st = plastic(RED), metal('#8d97a3'); P = curve([(0, 7.02, 0), (0, 6.95, .8), (0, 5.4, 2.4), (0, 3.2, 4.5), (0, 1.0, 6.4), (0, .45, 7.4), (0, .4, 8.)], 4); sec = [(-.72, 0), (.72, 0), (.72, .42), (.62, .42), (.62, .1), (-.62, .1), (-.62, .42), (-.72, .42)]
    m = sweep(sec, P, red, up=(0, 1, 0)); 
    for z, y in ((2.4, 5.35), (4.5, 3.15), (6.4, .95)):
        for s in (-1, 1): m += tube([(s * .8, 0, z), (s * .7, y, z)], .06, st, 6)
    m += tube([(-.74, 7.1, .1), (-.74, 8.1, .1), (.74, 8.1, .1), (.74, 7.1, .1)], .06, painted(MUSTARD), 6)
    for i in range(16): z0 = i * .5; y = float(np.interp(z0 + .25, [p[2] for p in P], [p[1] for p in P])); m.solid((-.7, max(0, y - .55), z0, .7, y + .08, z0 + .5))
    return m

# ---- supporting pieces
def flasks():
    """Burner, round flask on a stand, cylinder, three test tubes. One block wide."""
    g = glass('#cfe9ee', .3); L = lambda c: neon(c).copy(mode='solid'); st = iron(); m = cylinder(.12, .05, st, 8).at(-.25, 0, 0) + cylinder(.03, .75, st, 5).at(-.42, 0, 0) + box(.3, .03, .03, st).at(-.3, .3, 0)
    m += lathe([(.05, .72), (.05, .55), (.2, .42), (.2, .3), (.1, .22), (0, .22)], g, 10).at(-.22, .06, 0) + lathe([(0, .42), (.17, .41), (.18, .32), (.09, .25), (0, .25)], L('#58c26a'), 10).at(-.22, .06, 0) + cylinder(.05, .16, brass(), 6).at(-.22, .02, 0) + cone(.03, .1, bulb('#7fb8ff'), 5).at(-.22, .18, 0)
    m += lathe([(.05, .5), (.05, .34), (.17, 0), (0, 0)], g, 10).at(.1, 0, .14) + lathe([(0, .2), (.1, .2), (.155, .02), (0, .02)], L('#d45aa0'), 10).at(.1, 0, .14)
    m += box(.36, .04, .1, wood()).at(.24, .22, -.2) + box(.36, .03, .1, wood()).at(.24, 0, -.2)
    for i, c in enumerate(('#e8b02e', '#4aa3d8', '#e0563f')): m += cylinder(.035, .4, g, 6).at(.12 + i * .12, .03, -.2) + cylinder(.028, .2 + .05 * i, L(c), 6).at(.12 + i * .12, .04, -.2)
    return m
def piano():
    k = painted('#2b2836', edge=2.); br = brass(); out = [(-.95, -.95), (.95, -.95), (.95, .1), (.75, .55), (.35, .75), (.1, 1.3), (-.3, 1.55), (-.75, 1.45), (-.95, 1.1)]; m = extrude([(x, -y) for x, y in out], .38, k, k, .03).rot('x', -90).at(0, .75, 0).mirror('z')
    m = extrude(out, .38, k, k, .03).rot('x', -90).at(0, .75, 0); lid = extrude(out[2:] + [(-.95, -.35), (.95, -.35)], .05, k, k).rot('x', -90).rot('z', 34, (-.95, 0, 0)).at(0, 1.14, 0); m += lid + box(.04, .75, .04, wood()).rot('z', 8).at(.45, 1.12, -.3)
    keys = porcelain('#f7f3ea').on(lambda c: (c.u % 2 == 0) & (c.v < 2) & (c.u % 7 > 0), painted(INK)); m += box(1.7, .06, .3, keys).at(0, .98, 1.05) + box(1.86, .1, .36, k, .02).at(0, .88, 1.05) + extrude([(-.4, 0), (.4, 0), (.4, .32), (-.4, .32)], .03, k).rot('x', -15).at(0, 1.16, .72) + box(.5, .3, .02, paper()).rot('x', -15).at(0, 1.18, .78)
    for x, z in ((-.75, .75), (.75, .75), (-.4, -1.2)): m += cylinder(.05, .72, k, 6, .1).at(x, .05, z) + sphere(.06, br, 6, 4).at(x, .06, z)
    return m
def tuba():
    b = gold(); m = lathe([(.42, 1.35), (.3, 1.2), (.17, .95), (.12, .6)], b, 12) + lathe([(.12, .6), (.17, .95), (.3, 1.2), (.4, 1.35)][::-1], b, 12).flip().scale(.97) + tube(curve([(0, .62, 0), (0, .25, 0), (.18, .08, 0), (.36, .25, 0), (.36, .75, 0), (.24, .9, .05), (.14, .75, .08), (.14, .4, .1)], 3), .07, b, 7, radii=None)
    for i in range(3): m += cylinder(.05, .28, metal('#d8d2c0'), 6).at(.02 + i * .11, .42, .16) + cylinder(.03, .1, brass(), 5).at(.02 + i * .11, .7, .16)
    return m + tube([(.36, .75, 0), (.42, .95, .15), (.36, 1., .28)], .035, b, 5) + box(.5, .05, .5, wood()).at(.12, -.0, 0)
def drums():
    r, wt, ch = plastic(RED), paper('#f5f0e2'), metal('#b8bec6'); sh = r.band(ch, 0, .04).band(ch, .3, .4); m = cylinder(.5, .5, r, 14, bevel=.02, top=wt, bottom=wt).rot('x', 90).at(0, .5, -.25) + torus(.5, .035, ch, 14, 5).rot('x', 90).at(0, .5, .26) + letters('3B', .32, .02, painted(INK)).at(0, .35, .25)
    for x, y, z, q in ((-.65, .55, .3, .28), (.62, .42, .35, .33), (-.25, 1.02, -.05, .2), (.25, 1.02, -.05, .2)): m += cylinder(q, .28 if y < 1 else .22, sh, 12, bevel=.015, top=wt).at(x, y, z) + (cylinder(.03, y, ch, 5).at(x, 0, z) if y < 1 else Mesh())
    for x, z, y in ((-.8, -.35, 1.35), (.8, -.4, 1.45)): m += cylinder(.02, y, ch, 5).at(x, 0, z) + cylinder(.34, .03, gold(), 12, .05).rot('z', 10 if x < 0 else -10).at(x, y, z)
    return m + cylinder(.22, .08, leather(), 10, bevel=.02).at(0, .55, .95) + cylinder(.03, .55, ch, 5).at(0, 0, .95) + box(.5, .03, .05, ch).at(0, 0, .95) + box(.05, .03, .5, ch).at(0, 0, .95)
def bass():
    w = wood('#a5552b', edge=1.6); o = [(0, 0), (.42, .05), (.5, .3), (.42, .55), (.3, .72), (.36, .95), (.3, 1.18), (.12, 1.3), (0, 1.32)]; o = o + [(-x, y) for x, y in o[-2:0:-1]]; m = extrude(o, .22, w, wood('#7f3d1f'), .03)
    return (m + box(.1, .85, .08, wood('#2f2430'), .01).at(0, 1.0, .24) + torus(.07, .03, wood('#5a2c18'), 8, 5).rot('y', 90).at(0, 1.89, .24) + box(.3, .2, .05, wood('#d9b277')).at(0, .5, .24) + sum((box(.012, 1.4, .012, metal('#d8d2c0')).at(-.03 + .03 * i, .42, .3) for i in range(3)), Mesh()) + cylinder(.02, .15, iron(), 5).at(0, -.13, .1)).rot('x', -8).at(0, .13, 0)
def skeleton():
    """Class skeleton on a stand, wears a scarf."""
    b = plaster('#ece3cc', edge=1.4); st = iron(); m = box(.36, .3, .34, b, .08).at(0, 1.62, 0) + box(.24, .14, .26, b, .04).at(0, 1.5, .03) + tube([(0, .95, -.04), (0, 1.3, 0), (0, 1.52, -.02)], .04, b, 5)
    for s in (-1, 1): m += box(.09, .09, .03, painted(INK)).at(s * .085, 1.74, .17) + tube(curve([(s * .06, 1.42, .06), (s * .28, 1.4, 0), (s * .32, 1.12, .04), (s * .3, .86, .1)], 2), .03, b, 5) + box(.09, .14, .05, b).at(s * .3, .74, .11) + tube([(s * .1, .92, 0), (s * .14, .52, .04), (s * .13, .14, 0)], .04, b, 5) + box(.1, .06, .24, b).at(s * .13, .08, .06) + sphere(.06, b, 5, 4).at(s * .14, .52, .05)
    for i in range(4): m += torus(.17 - .012 * i, .02, b, 10, 4).scale(1, 1, .7, retex=False).at(0, 1.38 - i * .09, .02)
    sc = fabric(TEAL).stripes(fabric(CREAM), 2, 3, 'u'); m += box(.32, .12, .1, b, .03).at(0, .9, 0) + torus(.13, .06, sc, 10, 5).at(0, 1.5, 0) + box(.12, .45, .05, sc, .01).at(.1, 1.05, .16); return m + tube([(0, 0, -.22), (0, 2.04, -.22)], .025, st, 5) + box(.05, .05, .26, st).at(0, 2.0, -.1) + box(.03, .1, .03, st).at(0, 1.9, 0) + box(.5, .05, .06, st).at(0, 0, -.2) + box(.06, .05, .5, st).at(0, 0, -.15)
def microscope(): k = painted(INK, edge=2); return box(.34, .06, .4, k, .02) + box(.08, .34, .1, k, .02).at(0, .05, -.13) + box(.24, .03, .24, iron(), .01).at(0, .2, .04) + (cylinder(.055, .3, painted(CREAM), 8) + cylinder(.035, .1, brass(), 6).at(0, .3, 0) + cylinder(.035, .08, brass(), 6).at(0, -.08, 0)).rot('x', -18).at(0, .36, 0) + cylinder(.05, .2, brass(), 8).rot('z', 90).at(.1, .26, -.13)
def bike(col=RED):
    fr, bl, m = painted(col), painted('#35323d'), Mesh()
    for z in (-.55, .55): m += torus(.36, .04, bl, 14, 4).rot('z', 90).at(0, .4, z) + sum((box(.012, .7, .012, metal('#b8bec6')).at(0, -.35, 0).rot('x', 36 * i).at(0, .4, z) for i in range(5)), Mesh())
    for a, b in (((.4, -.55), (.78, -.2)), ((.4, -.55), (.4, -.05)), ((.78, -.2), (.4, -.05)), ((.78, -.2), (.82, .36)), ((.4, -.05), (.72, .38)), ((.4, .55), (.98, .33)), ((.78, -.2), (.95, -.24))): m += tube([(0, a[0], a[1]), (0, b[0], b[1])], .03, fr, 5)
    return m + box(.14, .06, .28, leather(), .02).at(0, .93, -.25) + tube([(-.28, 1.0, .2), (-.2, 1.02, .32), (.2, 1.02, .32), (.28, 1.0, .2)], .022, metal('#b8bec6'), 5) + cylinder(.09, .03, iron(), 8).rot('z', 90).at(.02, .4, -.05) + box(.26, .2, .2, cardboard('#b98a54'), .02).at(0, .82, .58)
def swing(): return sum((tube([(s * 1.5, 0, z), (s * 1.35, 2.9, 0)], .07, painted(TEAL), 6) for s in (-1, 1) for z in (-.9, .9)), Mesh()) + tube([(-1.6, 2.9, 0), (1.6, 2.9, 0)], .07, painted(TEAL), 6)
def swing_seat(): # origin at the bar
    return sum((box(.025, 2.2, .025, metal('#b8bec6')).at(s * .27, -2.2, 0) for s in (-1, 1)), Mesh()) + box(.66, .06, .3, plastic(MUSTARD), .02).at(0, -2.26, 0)
def hoop(): # back on z = 0
    bd = painted('#f3ead4').on(lambda c: ((np.abs(c.x) < .36) & (c.y < .75) & (c.y > .15)) & ~((np.abs(c.x) < .29) & (c.y < .68) & (c.y > .22)), painted(RED)); m = box(1.9, 1.2, .08, bd, .02).at(0, 0, .5) + torus(.36, .035, plastic('#e4672c'), 14, 5).at(0, .12, .96); net = Mat(CREAM, mode='cutout', alpha=lambda c: (((c.u + c.v) % 4 == 0) | ((c.u - c.v) % 4 == 0)) + .008, edge=0, ao=0); m += lathe([(.35, .1), (.27, -.15), (.23, -.42)], net, 12).twosided().at(0, .02, .96)
    return m + sum((tube([(s * .5, .6, 0), (s * .3, .6, .48)], .04, iron(), 5) for s in (-1, 1)), Mesh())
def cup(col=0): g = [gold(), metal('#b8bec6'), copper()][col]; return lathe([(0, .5), (.2, .62), (.22, .6), (.2, .4), (.08, .28), (.045, .22), (.05, .14), (.13, .1)], g, 10) + box(.3, .1, .3, wood('#4a2c22'), .02) + sum((tube(curve([(s * .19, .56, 0), (s * .32, .54, 0), (s * .3, .4, 0), (s * .15, .36, 0)], 2), .022, g, 5) for s in (-1, 1)), Mesh())
def beam(w=3, hh=7, run=5.5, drop=6):
    """Dusty light falling through a tall window (window on z = 0, light runs to +z and down)."""
    al = lambda c: np.clip(.21 - .17 * (c.z / run), .01, .3) * np.where(h(c.u // 5, 0, 3) > .35, 1, .6); g = Mat(np.array([[1, .86, .56]] * 4), mode='translucent', alpha=al, edge=0, ao=0, rough=0, dith=0); m = Mesh()
    for i in range(4): x = -w / 2 + w * i / 3; m += quad([(x, hh, 0), (x, 0, 0), (x, -drop + .1, run), (x, hh - drop, run)], g)
    return m.twosided()
def drift(seed=1):
    """A heap of fallen leaves, half a block high, no body."""
    q = np.random.RandomState(seed); hole = lambda c: (h(c.u // 2, c.v // 2, seed) > .2) + .008; m = Mesh()
    for r, y, col in ((1., .3, '#c8612a'), (.72, .42, '#e0a02e'), (.4, .5, '#b5382a')): m += sphere(r, leaf(col, mode='cutout', alpha=hole, ao=1, edge=0), 9, 4, y, .5).jitter(.07, seed + int(y * 10))
    for i in range(12): a, r = q.rand() * tau, 1 + q.rand() * .6; m += box(.16, .02, .12, leaf(('#d97a2b', '#e6b23a', '#b5382a')[i % 3])).rot('y', q.rand() * 90).at(cos(a) * r, .01, sin(a) * r)
    return m
def scatter(seed=2):
    """Single leaves on the ground, no body."""
    q = np.random.RandomState(seed); m = Mesh()
    for i in range(46):
        a, r, k, w = q.rand() * tau, 2.6 * q.rand() ** .6, q.rand() * tau, .09 + .07 * q.rand(); x, z, y = cos(a) * r, sin(a) * r, .012 + .0006 * i; c, d = cos(k) * w, sin(k) * w
        m += quad([(x + c, y, z + d), (x + d, y + .02, z - c), (x - c, y, z - d), (x - d, y + .03 * q.rand(), z + c)], leaf(('#d97a2b', '#e6b23a', '#b5382a', '#a8552a')[i % 4], edge=0, ao=0))
    return m
def planes():
    """Paper planes on threads, origin at the ceiling."""
    m = Mesh(); p = paper()
    for i, (x, z, d, y) in enumerate(((-.8, 0, .5, 20), (.1, .7, .9, 80), (.7, -.4, .35, -40), (-.1, -.8, .75, 150))): m += (extrude([(-.3, -.3), (0, .4), (.3, -.3), (0, -.2)], .02, p).rot('x', 90) + extrude([(0, 0), (.6, 0), (.05, -.14)], .015, p).rot('y', 90).at(0, 0, .3)).rot('x', -12).rot('y', y).at(x, -d, z) + box(.012, d, .012, paper('#d8d2c0')).at(x, -d, z)
    return m
def solar():
    """Mobile of the planets, origin at the hook, 5 blocks across."""
    b = brass(); m = cylinder(.03, 1.2, b, 5).at(0, -1.2, 0) + sphere(.55, bulb('#ffc75a'), 12, 8).at(0, -1.7, 0)
    for i, (r, s, c) in enumerate(((1.0, .16, '#c8553d'), (1.5, .24, '#e0b04a'), (2.0, .26, '#3f8fbe'), (2.5, .4, '#d08a4a'))):
        a = 100 * i + 20; q = Mesh() + tube([(0, -1.0 - .08 * i, 0), (0, -1.0 - .08 * i, r)], .025, b, 5) + cylinder(.012, .7, b, 4).at(0, -1.7 - .08 * i, r) + sphere(s, painted(c).stripes(painted(c).tint('#ffffff', .3), 2, 3, 'v'), 9, 6).at(0, -1.7 - .08 * i, r)
        if i == 3: q += torus(.62, .05, painted(CREAM), 14, 4).rot('x', 20).at(0, -1.94, r)
        m += q.rot('y', a)
    return m
def wallclock(): return cylinder(.42, .1, porcelain('#f3ead4'), 14).rot('x', 90) + torus(.42, .05, painted(RED), 14, 5).rot('x', 90).at(0, 0, .08) + sum((box(.04, .09, .02, painted(INK)).at(0, .28, .1).rot('z', 30 * i) for i in range(12)), Mesh()) + box(.05, .22, .02, painted(INK)).rot('z', -105).at(0, 0, .12) + box(.035, .3, .02, painted(RED)).rot('z', -60).at(0, 0, .13)
def extinguisher(): return cylinder(.13, .5, plastic(RED), 10, bevel=.04).at(0, .1, .16) + cylinder(.05, .12, iron(), 6).at(0, .6, .16) + tube(curve([(0, .68, .16), (.16, .66, .18), (.2, .4, .2), (.17, .22, .22)], 3), .025, painted(INK), 5) + box(.14, .06, .06, painted(INK)).at(0, .7, .2) + box(.16, .16, .01, paper()).at(0, .3, .29)
def pendant(col=TEAL): return Mesh() + cylinder(.02, .8, iron(), 5).at(0, -.8, 0) + lathe([(.06, -.75), (.12, -.85), (.42, -1.08)], painted(col), 12) + lathe([(.42, -1.08), (.12, -.86), (0, -.84)], painted(CREAM), 12) + sphere(.13, bulb(), 8, 5).at(0, -1.02, 0)
def poster(lines, bg, fg, w=22, hh=30, art=None):
    a = np.zeros((hh * 2, w * 2, 4), np.uint8); a[:] = (*[int(v * 255) for v in mats.rgb(bg)], 255); c = (*[int(v * 255) for v in mats.rgb(fg)], 255); a[:2] = a[-2:] = c; a[:, :2] = a[:, -2:] = c
    for s, x, y, k in lines: write(a, s, x, y, c, k)
    if art: art(a, c)
    return quad([(-w / 32, hh / 16, .02), (-w / 32, 0, .02), (w / 32, 0, .02), (w / 32, hh / 16, .02)], Pic(a)).dense(2) + box(.1, .04, .02, painted(MUSTARD)).at(0, hh / 16 - .02, .03)
def art_chair(a, c): a[26:42, 14:17] = c; a[34:37, 14:30] = c; a[36:44, 28:31] = c; a[42:46, 14:17] = c; a[36:46, 27:30] = c
def art_stars(a, c):
    for x, y in ((8, 40), (20, 46), (32, 40), (14, 52), (28, 52)): a[y:y + 2, x - 2:x + 4] = c; a[y - 2:y + 4, x:x + 2] = c

if __name__ == '__main__':
    k = Kit('detention'); A = k.add
    A('dino', dino(), 'skin', res=.25, most=160, budget=3000, dist=.45, hidden=False); A('globe_ball', globe_ball(), sheet='globe', ground=False); A('globe_stand', globe_stand().solid((-.9, -1.88, -.9, .9, 1.1, .9)), ground=False); A('clock_face', clock_face(), ground=False); A('gear_big', gear(1.7, 18, brass()), ground=False); A('gear_small', gear(.8, 9, copper(), .3, 4), ground=False)
    A('bus', bus(), sheet='yard'); A('duck', duck(), sheet='yard'); A('slide', slide(), sheet='yard')
    for n, c, d, s in (('crown_orange', '#dd7a28', '#8f3f22', 3), ('crown_yellow', '#e8b23c', '#a8652a', 8), ('crown_red', '#c4452f', '#74262c', 14)): A(n, crown(c, d, s), sheet='leaves', ground=False, hidden=False, ao=False) if False else A(n, crown(c, d, s), sheet='leaves', ground=False, hidden=False)
    A('drift', drift(), sheet='leaves', hidden=False)
    A('scatter', scatter(), sheet='leaves', ground=False, hidden=False)
    A('flasks', flasks()); A('piano', piano().solid((-.95, .72, -1.5, .95, 1.2, 1.2))); A('tuba', tuba().solid((-.3, 0, -.3, .3, 1.3, .3)), hidden=False); A('drums', drums().solid((-1, 0, -.6, 1, .95, 1))); A('bass', bass().solid((-.35, 0, -.16, .35, 1.9, .2))); A('skeleton', skeleton().solid((-.35, 0, -.25, .35, 1.9, .25))); A('microscope', microscope())
    A('bike', bike(), sheet='yard'); A('bike_teal', bike(TEAL), sheet='yard'); A('swing', swing(), sheet='yard'); A('swing_seat', swing_seat(), sheet='yard', ground=False); A('hoop', hoop(), ground=False)
    A('cup_gold', cup(0)); A('cup_silver', cup(1)); A('cup_copper', cup(2)); A('beam', beam(), sheet='light', ground=False, hidden=False); A('beam_low', beam(3, 3, 4.2, 1.), sheet='light', ground=False, hidden=False); A('planes', planes(), ground=False); A('solar', solar(), ground=False); A('wallclock', wallclock(), ground=False); A('extinguisher', extinguisher(), ground=False); A('pendant', pendant(), ground=False); A('pendant_red', pendant(RED), ground=False)
    A('board_lines', board_lines(), sheet='boards', ground=False); A('board_maths', board_maths(), sheet='boards', ground=False); A('board_menu', board_menu(), sheet='boards', ground=False)
    A('poster_chair', poster([('MISSING', 8, 6, 1), ('CHAIR', 3, 14, 2), ('LAST SEEN', 4, 50, 1)], '#f2e9d2', '#2a2733', art=art_chair), sheet='boards', ground=False); A('poster_run', poster([('DO', 14, 6, 2), ('NOT', 10, 20, 2), ('RUN', 10, 34, 2), ('HIDE', 14, 50, 1)], '#c8402f', '#f7f3ea'), sheet='boards', ground=False); A('poster_play', poster([('TONIGHT', 8, 5, 1), ('THE', 14, 13, 1), ('TREE', 7, 21, 2)], '#2f8f86', '#f3d27a', art=art_stars), sheet='boards', ground=False); A('poster_club', poster([('PAINT', 3, 6, 2), ('CLUB', 7, 20, 2), ('IS NOT', 10, 38, 1), ('HERE', 14, 46, 1)], '#e2a72e', '#2a2733'), sheet='boards', ground=False)
    k.write()
