#!/usr/bin/env python3
"""Meshes of the museum: frames for every picture, ropes, and the exhibits that are too odd for blocks.  museum.py [names ...] writes all (or tests a few with look.py)."""
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path[:0] = [HERE, HERE + '/../assets']
from kit import *
import museum_art as A
BONE = porcelain('#e8dcc0', dirt=.6); BRZ = metal('#94703e'); VERD = plaster('#5fa593'); PAPER = paper('#f3ead4'); INKY = painted('#2a2733'); RED = '#c8402f'; TEAL = '#2a9d8f'; MUST = '#e0a030'

# ---- frames: origin at the middle of the lower edge, on the picture plane, out to +z. At most .13 deep, hiders are traced past them.
def rail(w, h, sec, mat):
    p = [(-w / 2, 0), (w / 2, 0), (w / 2, h), (-w / 2, h)]; m = Mesh(); k = len(sec); s = newid()
    for i in range(4):
        a, b = V(*p[i], 0), V(*p[(i + 1) % 4], 0); d = unit(b - a); o = V(d[1], -d[0], 0); L = np.linalg.norm(b - a)
        for j in range(k - 1): # sec: (outwards, depth), mitred corners
            (r0, z0), (r1, z1) = sec[j], sec[j + 1]; P = np.array([a + (o - d) * r0 + V(0, 0, z0), a + (o - d) * r1 + V(0, 0, z1), b + (o + d) * r1 + V(0, 0, z1), b + (o + d) * r0 + V(0, 0, z0)]); f = Face(P, project(P), mat[j] if isinstance(mat, list) else mat, 0)
            t = (r1 - r0, z1 - z0); want = o * -t[1] + V(0, 0, t[0]); f = f if f.normal() @ want > 0 else Face(P[::-1].copy(), project(P[::-1]), f.mat, 0); m.f.append(f)
    return m
PLAIN = dict(oak=(.28, lambda: wood('#8a5c34', along='u')), black=(.14, lambda: painted('#2b2735')), white=(.14, lambda: painted('#dcd7cb')))
KINDS = dict(gold=(lambda: gold(), lambda: gold().tint('#7a4a14', .35)), walnut=(lambda: wood('#7a4a2a', along='u'), lambda: gold()), ebony=(lambda: painted('#2b2735'), lambda: brass()), ivory=(lambda: painted('#f0ece2'), lambda: gold().tint('#fff3d6', .25)), tile=(lambda: painted('#1f6f7a'), lambda: gold()))
def frame(w, h, kind):
    if kind in PLAIN: r_, m = PLAIN[kind]; return rail(w, h, [(0, 0), (0, .07), (r_ * .25, .1), (r_, .1), (r_, 0)], m())
    if kind != 'tape': # one carved moulding, five finishes: rosettes in the corners, leaves on the long sides, a crest on top, a title plate below
        g, d = (f() for f in KINDS[kind]); m = rail(w, h, [(0, 0), (0, .05), (.07, .05), (.12, .12), (.24, .12), (.3, .07), (.42, .09), (.46, 0)], [d, d, g, g, d, g, d]); O = [(math.cos(i * tau / 8) * .2, math.sin(i * tau / 8) * .2) for i in range(8)]
        for x in (-1, 1):
            for y in (0, 1): m += (extrude(O, .125, g, back=False) + extrude([(a * .45, b * .45) for a, b in O[::2]], .13, d, back=False)).at(x * (w / 2 + .23), y * h + (.23 if y else -.23), 0)
        leaf_ = [(-.26, 0), (-.1, -.06), (0, -.11), (.1, -.06), (.26, 0), (.1, .06), (0, .11), (-.1, .06)]; n = max(1, int(w // 2.5))
        for i in range(n):
            if n % 2 == 0 or i != n // 2: m += extrude(leaf_, .13, d, back=False).at((i + .5) * w / n - w / 2, h + .18, 0) + (extrude(leaf_, .13, d, back=False).at((i + .5) * w / n - w / 2, -.18, 0))
        return m + extrude([(-.42, 0), (.42, 0), (.3, .16), (.12, .2), (0, .32), (-.12, .2), (-.3, .16)], .13, g, back=False).at(0, h + .28, 0) + extrude([(-.5, 0), (.5, 0), (.5, .17), (-.5, .17)], .135, brass(), back=False).at(0, -.3, 0)
    if kind == 'tape':
        m = Mesh()
        for i, (x, y, a) in enumerate(((-1, 1, 42), (1, 1, -40), (-1, 0, -46), (1, 0, 44))): m += box(.75, .22, .012, paper(['#e8b84a', '#d8604a', '#5aa9b8', '#8fb95a'][i])).at(0, -.11, 0).rot('z', a).at(x * w / 2, y * h, .02)
        return m + rail(w, h, [(0, 0), (0, .015), (.02, .015), (.02, 0)], PAPER)

# ---- ropes: a post at x = 0, the rope runs to x = length
def post():
    b = brass(); return lathe([(0, 1.05), (.05, 1.04), (.075, .98), (.05, .92), (.04, .9), (.04, .84), (.065, .82), (.065, .78), (.035, .76), (.035, .1), (.12, .07), (.17, 0), (0, 0)], b, 6)
def cord_(l): return tube(sag((.088, .8, 0), (l - .088, .8, 0), (.24 + .012 * l), 7), .045, velvet('#a01c30'), 5)

# ---- hero pieces
def whale():
    L = [(-6.6, .1, .1, .75), (-6., .3, .24, .7), (-4.6, .62, .52, .45), (-3., 1.15, 1.02, .2), (-1.2, 1.62, 1.5, 0), (.8, 1.82, 1.74, -.05), (2.8, 1.78, 1.72, 0), (4.4, 1.45, 1.45, .06), (5.5, .95, 1.05, .12), (6.1, .4, .5, .2)]
    sky = paper('#4f9fae').on(lambda c: (np.floor(c.u) + np.floor(c.v)) % 16 < 1, paper('#7cc0c4')); belly = paper('#f6efdc').stripes(paper('#dccfb2'), 1, 3, 'v')
    m = sweep([(math.sin(a) * 1., math.cos(a)) for a in [-i * tau / 10 for i in range(10)]][::-1], [(x, y, 0) for x, _, _, y in L], sky, scale=[(z, r) for _, r, z, _ in L], smooth=False)
    m = m.paint(belly, lambda c, n: n[1] < -.25 and c[0] > -4.2)
    fluke = extrude([(0, -.25), (.9, -.2), (-.35, -2.6), (-1.1, -2.7), (-.75, -1.2), (-.55, 0), (-.75, 1.2), (-1.1, 2.7), (-.35, 2.6), (.9, .2), (0, .25)], .07, paper('#2f7f92')).rot('x', 90).at(-6.5, .85, 0); m += fluke
    fin = extrude([(0, 0), (1.1, .1), (-.2, 2.5), (-.9, 2.7), (-.6, 1.3)], .06, paper('#2f7f92'))
    m += fin.rot('x', 118).at(1.9, -.6, 1.45) + fin.rot('x', 118).mirror('z').at(1.9, -.6, -1.45); m += extrude([(0, 0), (.9, 0), (-.35, .75), (-.55, .7)], .06, paper('#2f7f92')).at(-2.4, 1.25, -.03)
    for z in (-1, 1):
        m += (cylinder(.17, .06, paper('#fffaf0'), 8) + cylinder(.09, .08, INKY, 8).at(0, .01, 0)).rot('x', 90 if z > 0 else -90).at(4.35, .12, z * 1.37)
        m += tube(curve([(5.75, -.28, z * .72), (4.9, -.5, z * 1.24), (4.1, -.42, z * 1.44), (3.5, -.1, z * 1.6)], 4), .035, INKY, 4)
    for x, r, t in ((3.6, 1.7, 18.79), (0, 1.75, 19.79), (-3.4, 1.15, 18.79)): m += tube([(x, r, 0), (x, t, 0)], .022, iron(), 3) # up to the dome of the hall
    # a little spout of folded paper
    for a in range(5): m += tube(curve([(3.2, 1.7, 0), (3.2 + .3 * math.cos(a * tau / 5), 2.4, .3 * math.sin(a * tau / 5)), (3.2 + .85 * math.cos(a * tau / 5), 2.25, .85 * math.sin(a * tau / 5))], 3), .045, paper('#a8dce0'), 4)
    return m
def skeleton():
    B = BONE; sp = curve([(-7.2, .5, .4), (-5.4, 1.1, -.2), (-3.4, 2.7, 0), (-1.2, 3.9, 0), (1.1, 4.0, 0), (2.9, 4.4, 0), (4.2, 5.8, .1), (5., 7.1, .2), (6.1, 7.7, .2)], 5); n = len(sp); m = tube(sp, .09, B, 5)
    for i in range(1, n - 1):
        t = i / n; k = .13 + .17 * math.sin(math.pi * min(1, t * 1.25)) if t < .8 else .15; d = unit(sp[i + 1] - sp[i - 1]); m += (box(k * 1.7, k * 1.1, k * 1.7, B, .03).at(0, -k * .5, 0) + box(.07, k * 1.9, k * .8, B).rot('x', 90).at(0, 0, k * 1.3)).rot('y', 0).aim(d).at(*sp[i])
    for i in range(8): # ribs
        x = -1.75 + i * .52; y = 3.78 + .03 * i; r = (.75, 1.0, 1.15, 1.2, 1.15, 1.05, .9, .7)[i]
        for z in (-1, 1): m += tube(curve([(x, y, z * .1), (x - .08, y - .15, z * r * .8), (x - .12, y - 1.0, z * r), (x - .02, y - 1.7 - (r - .7) * .4, z * r * .45)], 3), .07, B, 4, radii=[1.1, 1.1, 1.1, 1., 1., 1., .9, .9, .8, .6])
    def leg(x, y, z, knee, foot):
        a, b, c = V(x, y, z), V(*knee), V(*foot); q = Mesh()
        for p, e, r in ((a, b, .15), (b, c, .12)): q += tube([p, p + (e - p) * .15, p + (e - p) * .5, p + (e - p) * .85, e], r, B, 6, radii=[1.5, 1.05, .8, 1.05, 1.4])
        for k in (-1, 0, 1): q += tube([c, c + V(.32, -.06, k * .2), c + V(.55, -.14, k * .27)], .07, B, 4, radii=[1.2, 1, .6])
        return q
    for z in (-1, 1): m += leg(-2.1, 3.3, z * .5, (-1.5, 1.8, z * .85), (-2.0 + z * .3, .2, z * .85)) + leg(1.9, 3.5, z * .6, (1.4, 1.9, z * .9), (1.9 - z * .3, .2, z * .9)) + tube([(1.7, 4.1, z * .35), (2.05, 3.4, z * .62)], .13, B, 5)
    m += box(.9, .5, .9, B, .12).at(-2.1, 3.15, 0)
    # the skull smiles
    sk = box(1.25, .62, .82, B, .16).at(.35, 0, 0) + box(.75, .4, .6, B, .1).at(1.15, -.02, 0) + box(1.5, .18, .62, B, .05).at(.75, -.38, 0) + box(.4, .5, .5, B, .08).at(-.15, -.35, 0)
    for z in (-1, 1): sk += cylinder(.17, .05, INKY, 8).rot('x', z * 90).at(.45, .36, z * .4) + box(.1, .08, .03, INKY).at(1.4, .22, z * .3); sk += tube(curve([(1.45, -.12, z * .32), (.9, -.24, z * .43), (.3, -.08, z * .43)], 3), .03, INKY, 3)
    for i in range(7): sk += cone(.05, .14, porcelain('#fbf6e6'), 4).rot('x', 180).at(.55 + i * .15, -.02, .27) + cone(.05, .14, porcelain('#fbf6e6'), 4).rot('x', 180).at(.55 + i * .15, -.02, -.27)
    sk += cylinder(.42, .04, INKY, 10).at(.2, .62, 0) + cylinder(.27, .42, INKY, 10, bevel=.03).at(.2, .64, 0) + cylinder(.28, .09, fabric(RED), 10).at(.2, .67, 0)
    m += sk.rot('z', -8).at(6., 7.55, .2)
    for x, y in ((-1.6, 3.45), (1.6, 3.6)): m += tube([(x, 0, 0), (x, y, 0)], .045, iron(), 5) + cylinder(.22, .05, iron(), 8).at(x, 0, 0)
    return m
def head():
    br = metal('#8f6a3a').on(lambda c: (vn3(c, .35, 3) + .25 * (c.ny < .2)) > .78, VERD); s = sphere(1.55, br, 14, 11, 2.0)
    def f(x, y, z): # jaw, forehead, eye hollows
        k = 1 - .3 * np.clip((-y - .3) / 1.7, 0, 1); z2 = z * (1. + .12 * np.clip(y, 0, 2)); h_ = np.exp(-((np.abs(x) - .58) / .3) ** 2 - ((y - .25) / .26) ** 2) * (z > .3); return (x * k, y, z2 - .28 * h_)
    m = s.map(lambda p: np.column_stack(f(p[:, 0], p[:, 1], p[:, 2]))).at(0, 2.9, 0)
    m += sweep([(-.2, 0), (.2, 0), (.1, .3), (-.1, .3)], [(0, 2.35, 1.42), (0, 2.75, 1.5), (0, 3.4, 1.42)], br, scale=[1.5, 1.1, .55], up=(0, 0, 1), smooth=False)
    for x in (-1, 1): m += box(.62, .16, .3, br, .06).rot('z', x * -9).at(x * .5, 3.4, 1.3) + sphere(.2, br, 8, 6, .15).at(x * .58, 3.14, 1.28)
    m += box(.85, .13, .2, br, .05).at(0, 1.95, 1.32) + box(.66, .16, .2, br, .06).at(0, 1.76, 1.26)
    ear = torus(.3, .1, br, 10, 5).rot('z', 90).scale(1, 1.25, .8) + box(.1, .4, .3, br, .04).at(0, -.2, 0); m += ear.at(1.52, 2.8, 0); m += ear.rot('x', 90).rot('z', 74).at(-1.9, .16, 1.35) # the other one fell off
    m += cylinder(.18, .04, copper(), 8).rot('z', 90).at(-1.44, 2.85, 0)
    for r, y, a in ((1.5, 4.0, 0), (1.25, 4.42, 20), (.85, 4.78, 0), (.4, 4.98, 0)):
        n_ = max(4, int(r * 8)); m += sum((sphere(.3, br, 6, 4, .24).at(math.sin(a + i * tau / n_) * r * .92, y, math.cos(a + i * tau / n_) * r * .98 - .1) for i in range(n_)), Mesh())
    m += cylinder(.95, 1.25, br, 10, .8).at(0, .3, -.1) + cylinder(1.35, .32, br, 12, 1.2, .06); return m.solid((-1.5, 0, -1.4, 1.5, 4.6, 1.4))
def hand():
    M = marble(); m = cylinder(.95, .9, M, 10, .8, .06) + torus(.85, .12, M, 12, 5).at(0, .85, 0) + box(1.5, 1.6, .75, M, .16).at(0, .85, 0)
    m += box(.36, 1.0, .4, M, .1).at(-.52, 2.35, 0) + box(.33, 1.0, .37, M, .1).rot('x', 3).at(-.52, 3.12, 0) # one finger points up
    for i in range(3): x = -.13 + i * .38; h_ = (.62, .55, .42)[i]; m += box(.35, h_, .42, M, .1).at(x, 2.35, .02) + box(.34, .42, .62, M, .1).at(x, 2.4 + h_ - .5, .34)
    m += box(.34, .36, .95, M, .1).rot('y', -28).at(-.2, 2.0, .5); return m.solid((-.95, 0, -.95, .95, 2.9, .95))
def mobile():
    c = [painted(q) for q in (RED, '#2f62a8', MUST, '#2a2733', TEAL)]; m = tube([(0, 0, 0), (0, 2.2, 0)], .03, iron(), 4)
    def disk(r, k): return cylinder(r, .05, c[k], 12).rot('x', 78)
    def arm(p, w1, w2, yaw, drop, a, b):
        q = tube(curve([(-w1, -.12, 0), (0, .1, 0), (w2, -.12, 0)], 4), .03, iron(), 4)
        for x, s in ((-w1, a), (w2, b)): q += (tube([(0, -.12, 0), (0, -drop, 0)], .015, iron(), 3) + s.at(0, -drop, 0)).at(x, 0, 0)
        return (q + tube([(0, .1, 0), (0, .5, 0)], .015, iron(), 3)).rot('y', yaw).at(*p)
    tri = extrude([(-.5, -.5), (.5, -.4), (0, .5)], .05, c[1]); sq = box(.8, .8, .05, c[2]).at(0, -.8, 0).rot('z', 10); moon = extrude([(math.cos(t) * .6, math.sin(t) * .6) for t in np.linspace(.6, 5.6, 12)] + [(math.cos(t) * .42 + .2, math.sin(t) * .42) for t in np.linspace(5.4, .8, 9)], .05, c[3])
    leaf_ = extrude([(0, 0), (.4, -.35), (.45, -.9), (0, -1.35), (-.35, -.8), (-.3, -.3)], .05, c[4])
    m += arm((0, -.1, 0), 3., 2.6, 0, .7, disk(.7, 0), Mesh()) + arm((2.55, -1.1, 0), 1.3, 1.6, 40, .6, tri, sq) + arm((-3., -1.5, 0), .1, 1.4, 70, .6, leaf_, moon) + arm((0, .3, 0), 1.9, 1.7, 95, .9, leaf_.scale(1.2, 1.2, 1), disk(.5, 2)); return m
def van():
    y, d = painted('#e8b23a', dirt=1.6), painted('#f2ecdc', dirt=1.4); g = glass('#9fd3dc', .55); k = painted('#33333d'); m = box(2.5, 2.0, 4.3, d, .12).at(0, .67, -1.05) + box(2.52, .55, 4.32, y, .04).at(0, .62, -1.05)
    m += extrude([(-.2, .6), (1.75, .6), (1.8, 1.25), (1.55, 1.42), (.85, 2.3), (-.2, 2.42)], 2.36, y, bevel=0).at(0, 0, -1.18).rot('y', -90).at(0, 0, 1.3)
    m += quad([(-1.03, 2.2, 2.27), (-1.03, 1.45, 2.88), (1.03, 1.45, 2.88), (1.03, 2.2, 2.27)], glass('#2f4a58', .85)).at(0, .02, .03)
    for x in (-1, 1):
        q = [(x * 1.2, 2.15, 1.5), (x * 1.2, 1.45, 1.5), (x * 1.2, 1.45, 2.6), (x * 1.2, 2.15, 2.1)]; m += quad(q if x < 0 else q[::-1], glass('#2f4a58', .85)); m += cylinder(.17, .08, bulb(), 8).rot('x', 90).at(x * .82, .98, 3.06) + box(.3, .12, .1, plastic('#d83a2a')).at(x * 1.05, .9, -3.24)
        for z in (2.05, -2.2): m += (cylinder(.5, .32, rubber := painted('#26262e', dirt=2), 12, bevel=.05) + cylinder(.24, .37, metal('#b8bcc4'), 8).at(0, -.02, 0)).rot('z', 90).at(x * 1.18 + .16, .5, z)
        m += box(.08, .3, .2, k, .02).at(x * 1.35, 1.55, 2.3) + box(.18, .05, .05, k).at(x * 1.25, 1.62, 2.3); m += box(1.22, 1.75, .06, d, .02).rot('y', x * 68).at(x * 1.48, .78, -3.72)
    m += box(2.5, .16, .2, k, .04).at(0, .5, 3.08) + box(2.5, .16, .2, k, .04).at(0, .48, -3.25) + box(2.2, 1.65, .02, painted('#4a4038')).at(0, .82, -3.215) + box(1.4, .3, .04, k).at(0, .85, 3.06)
    for x in (-1, 1): m += letters('ART', .8, .05, painted(TEAL)).rot('y', x * 90).at(x * 1.27, 1.55, -.6)
    return m.solid((-1.28, .3, -3.25, 1.28, 2.7, 1.2), (-1.2, .3, 1.2, 1.2, 1.4, 3.15), (-1.2, 1.4, 1.2, 1.2, 2.4, 2.2))

# ---- supporting pieces
def chandelier():
    b = brass(); m = tube([(0, .5, 0), (0, 3., 0)], .03, b, 4) + lathe([(0, .62), (.12, .5), (.2, .3), (.1, .1), (.05, -.05), (0, -.12)], b, 8) + torus(1.0, .045, b, 12, 4).at(0, .2, 0)
    arm = tube(curve([(.12, .3, 0), (.5, .05, 0), (1.0, .2, 0), (1.18, .32, 0)], 3), .03, b, 4) + cylinder(.1, .04, b, 6, .13).at(1.18, .32, 0) + cylinder(.05, .22, porcelain(), 6).at(1.18, .36, 0) + cone(.045, .14, bulb(), 5).at(1.18, .59, 0); return m + arm.radial(5)
def globe():
    sea, land = painted('#3a8fa8'), painted('#d8b050'); E = sea.on(lambda c: vn3(c, .42, 8) > .55, land).on(lambda c: np.abs(c.ny) > .93, painted('#f2efe6')); w = wood('#6a3f26'); m = sphere(.72, E, 14, 10).rot('z', 20).at(0, 1.35, 0) + torus(.86, .04, brass(), 18, 5).rot('x', 90).rot('z', 20).at(0, 1.35, 0) + torus(.9, .06, w, 16, 4).at(0, 1.3, 0)
    leg = tube(curve([(.88, 1.28, 0), (.7, .7, 0), (.35, .4, 0), (.6, .04, 0)], 3), .05, w, 5); return (m + leg.radial(4) + cylinder(.36, .08, w, 10).at(0, .36, 0)).solid((-.7, 0, -.7, .7, 2.05, .7))
def easel():
    w = wood('#a87848'); m = Mesh()
    for x in (-1, 1): m += box(.09, 2.3, .07, w).rot('z', x * 7).at(x * .48, 0, .1)
    return m + box(.09, 2.2, .07, w).rot('x', 17).at(0, 0, -.62) + box(1.3, .08, .2, w).at(0, .72, .18) + box(.9, .08, .07, w).at(0, 1.7, .1) + box(1.15, 1.0, .06, PAPER.on(lambda c: (np.hypot(c.x, c.y - .5) < .27), painted(RED)), .01).rot('x', -5).at(0, .81, .2)
def parasol(a=RED):
    f, g = fabric(a), fabric('#f3ead4'); n = 10; m = Mesh()
    for i in range(n): t0, t1 = tau * i / n, tau * (i + 1) / n; k = f if i % 2 else g; P = lambda r, y, t: V(r * math.sin(t), y, r * math.cos(t)); m += quad([P(0, 3.55, 0), P(1.5, 3.05, t0), P(1.5, 3.05, t1)], k).twosided() + quad([P(1.5, 3.05, t0), P(1.53, 2.86, t0), P(1.53, 2.86, t1), P(1.5, 3.05, t1)], g if i % 2 else f).twosided()
    return m + tube([(0, 0, 0), (0, 3.6, 0)], .04, wood(), 6) + sphere(.08, brass(), 6, 4).at(0, 3.62, 0)
def moose():
    f, l = plush('#7a4e30'), wood('#d8b98a'); m = extrude([(-.55, 0), (.55, 0), (.6, .75), (0, 1.15), (-.6, .75)], .09, wood('#5a3420'), bevel=.03).at(0, -.2, 0) + box(.52, .62, .7, f, .1).at(0, .05, .4) + box(.44, .44, .75, f, .12).rot('x', 18).at(0, .0, .95) + box(.4, .28, .2, plush('#a8805a'), .08).at(0, -.18, 1.38)
    for x in (-1, 1): m += extrude([(0, 0), (.25, .1), (.7, .05), (1.2, .5), (1.05, .55), (1.1, .85), (.88, .65), (.82, .98), (.62, .66), (.48, .95), (.4, .5), (.1, .2)], .07, l).mirror('x', 0).at(0, .55, .5) if x < 0 else extrude([(0, 0), (.25, .1), (.7, .05), (1.2, .5), (1.05, .55), (1.1, .85), (.88, .65), (.82, .98), (.62, .66), (.48, .95), (.4, .5), (.1, .2)], .07, l).at(0, .55, .5); m += box(.08, .08, .05, INKY).at(x * .2, .42, .76) + box(.1, .2, .12, f, .03).rot('z', x * -50).at(x * .32, .45, .45)
    return m
def clock():
    t = painted('#f6f0de').on(lambda c: 0 * c.u > 1, INKY); m = cylinder(1., .14, brass(), 20, bevel=.05).rot('x', 90) + cylinder(.86, .02, t, 20).rot('x', 90).at(0, 0, .14)
    for i in range(12): m += box(.07, .16 if i % 3 else .24, .02, INKY).at(0, .62 if i % 3 else .54, .155).rot('z', i * 30)
    return m + box(.08, .46, .02, INKY).at(0, -.05, .175).rot('z', -142) + box(.05, .7, .02, painted(RED)).at(0, -.08, .19).rot('z', 90)
def pendant(c=TEAL): return tube([(0, .3, 0), (0, 3., 0)], .015, iron(), 3) + lathe([(.05, .42), (.1, .34), (.42, .02), (.44, -.04)], painted(c), 10) + lathe([(.43, -.04), (.40, .02), (.05, .33)], painted('#f6ecc8'), 10) + sphere(.13, bulb(), 8, 5).at(0, .06, 0)
def coatrack():
    w = wood('#6a3f26'); m = tube([(0, 0, 0), (0, 2.2, 0)], .05, w, 6) + (box(.6, .07, .09, w).at(.3, 0, 0)).radial(3) + sphere(.09, w, 6, 4).at(0, 2.24, 0)
    for i, c in enumerate(('#c8402f', '#2f62a8', '#e0a030', '#4a7a4a')): m += tube([(0, 1.8, 0), (.2, 1.82, 0), (.26, 1.98, 0)], .025, brass(), 4).rot('y', i * 90 + 20); m += (sheet(lambda s, t: ((s - .5) * (.22 + .4 * t ** .6), 1.86 - t * 1.05, .05 * math.sin(s * 9) + .05), 4, 3, fabric(c), .05)).rot('y', 90 + i * 90 + 20).at(.26 * math.cos(math.radians(i * 90 + 20)), 0, -.26 * math.sin(math.radians(i * 90 + 20))) if i != 3 else Mesh()
    return m
def cards():
    m = tube([(0, 0, 0), (0, 1.95, 0)], .035, metal(), 6) + cylinder(.36, .05, metal(), 10); cs = ['harbour', 'cows', 'melon', 'city', 'birches', 'balloons', 'sea', 'cake_lady', 'market', 'tiles']
    for j in range(4):
        for i in range(6): im = np.array(A.render(cs[(i * 3 + j) % len(cs)]))[8:50, 8:44][::4, ::4]; m += quad([(-.15, .32, 0), (-.15, 0, 0), (.15, 0, 0), (.15, .32, 0)], Pic(np.dstack([im, np.full(im.shape[:2], 255, np.uint8)]), fit=True)).twosided().rot('x', -8).at(0, .4 + j * .38, .34).rot('y', i * 60)
        m += torus(.32, .012, metal(), 12, 3).at(0, .39 + j * .38, 0)
    return m
def telescope(): return tube([(0, .0, 0), (0, 1.25, 0)], .07, iron(), 6) + cylinder(.28, .06, iron(), 10) + (cylinder(.16, .55, painted(TEAL), 10, .2) + cylinder(.11, .5, brass(), 10, .13).at(0, -.45, 0) + torus(.2, .03, brass(), 10, 4).at(0, .54, 0)).rot('x', 78).at(0, 1.45, 0) + box(.24, .26, .2, painted(MUST), .04).at(0, 1.1, 0)
def column(h_=8.98):
    s = stone('#e6d8b8'); n = 10; ring = []
    for i in range(n): a = tau * i / n; ring += [(math.cos(a) * .55, math.sin(a) * .55), (math.cos(a + tau / n / 2) * .49, math.sin(a + tau / n / 2) * .49)]
    m = sweep(ring, [(0, y, 0) for y in (.5, h_ * .4, h_ - .9)], s, scale=[1, .98, .84], caps=False, smooth=False) + box(1.5, .25, 1.5, s, .04) + lathe([(.62, .55), (.7, .47), (.7, .4), (.62, .35), (.72, .25), (.72, .24)], s, 14)
    v = tube([(math.cos(t) * .3 * (1 - t / 14), math.sin(t) * .3 * (1 - t / 14), 0) for t in np.linspace(0, 10, 14)], .07, s, 4)
    for z in (-1, 1): m += v.at(.52, h_ - .55, z * .42) + v.mirror('x').at(-.52, h_ - .55, z * .42)
    return (m + lathe([(.5, h_ - .3), (.62, h_ - .4), (.46, h_ - .9)], s, 14) + box(1.5, .3, 1.3, s, .05).at(0, h_ - .3, 0)).solid((-.55, 0, -.55, .55, h_, .55))
def cat(): # one of the two stone cats by the door, asleep on duty
    s = stone('#d8c8a4'); m = box(2.6, .8, 1.15, s, .3).at(0, .0, 0) + box(1.0, .75, 1.0, s, .28).at(1.15, .28, .1) + box(.4, .3, .6, s, .1).at(1.62, .3, .1) + box(1.0, .28, .34, s, .1).at(1.35, 0, .55) + tube(curve([(-1.2, .2, 0), (-1.6, .16, .5), (-.9, .16, .95), (.2, .15, .8)], 4), .16, s, 6)
    for z in (-1, 1): m += extrude([(-.17, 0), (.17, 0), (0, .34)], .12, s).rot('y', 90).at(1.0, 1.0, .1 + z * .3) + box(.03, .05, .26, INKY).at(1.655, .72, .1 + z * .22)
    m += box(.05, .09, .14, painted('#c87a6a')).at(1.82, .5, .1); return m.solid((-1.3, 0, -.55, 1.7, .9, .7))
def vane(): return tube([(0, 0, 0), (0, 2.6, 0)], .05, gold(), 5) + tube([(-1.1, 1.7, 0), (1.1, 1.7, 0)], .04, gold(), 4) + extrude([(-1.1, -.1), (-.6, .0), (.2, .42), (.7, .4), (1.0, .1), (.7, -.12), (0, -.22), (-.6, -.12), (-1.3, -.45), (-1.25, .3)], .08, gold()).at(0, 2.45, -.04) + sphere(.14, gold(), 8, 6).at(0, .9, 0)
def banner(t, c, d): return sheet(lambda s, v: ((s - .5) * 1.9, -v * 6.2, .05 * (1 + math.sin(v * 7 - 1.6)) * v), 2, 8, fabric(c).band(fabric(d), -5.9, -5.4).band(fabric(d), -.6, -.3), .04) + tube([(-1.1, .02, 0), (1.1, .02, 0)], .05, brass(), 5) + sum((letters(ch, .75, .03, fabric('#f6efdc')).at(0, -1.7 - i * 1.0, .09) for i, ch in enumerate(t)), Mesh())
def tapestry(c, d, e): # long cloth without words, a rising sun over waves
    m = fabric(c); sun = lambda q: np.hypot(q.x, q.y + 2.2) < .62; wave = lambda q: (q.y < -3.6 + .16 * np.sin(q.x * 6)) & ((q.y * 2.6 + .4 * np.sin(q.x * 6)) % 1 < .5); m = m.on(sun, fabric(d)).on(wave, fabric(e)).on(lambda q: (np.abs(np.abs(q.x) - .84) < .05), fabric(d))
    return sheet(lambda s, v: ((s - .5) * 2., -v * 6.6, .08 * math.sin(v * 6 + 1) * v), 2, 9, m, .04) + tube([(-1.15, .02, 0), (1.15, .02, 0)], .06, brass(), 5) + sum((cone(.07, .22, brass(), 5).rot('x', 180).at(x * .25, -6.58, .04) for x in range(-3, 4)), Mesh())
def framestack(): # empty frames leaning in a pile
    m = Mesh(); c = [gold(), wood('#7a4a2a', along='u'), painted('#2a9d8f'), painted('#c8402f'), gold().tint('#7a4a14', .3), painted('#efece4')]
    for i in range(6): w, h_ = (2.1, 1.7, 1.9, 1.3, 1.5, 1.0)[i], (1.9, 2.2, 1.4, 1.7, 1.1, 1.3)[i]; m += rail(w, h_, [(0, 0), (0, .07), (.12, .07), (.12, 0), (0, 0)], c[i]).at(0, .12, 0).rot('x', -9 - i * 1.3).at((-.2, .25, 0, -.3, .3, .1)[i], 0, -.35 + i * .13)
    return m.solid((-1.2, 0, -.5, 1.2, 1.5, .5))
def opencrate(): # half unpacked: straw, a lid that slipped, a marble head looking out
    w, st = wood('#b98a54', along='u', plank=4), plush('#d8b458'); m = tray(1.7, 1.15, 1.3, .09, w) + box(1.5, .7, 1.1, st).at(0, .1, 0)
    for x in (-1, 1): m += box(.14, 1.2, 1.4, wood('#8a6238')).at(x * .8, 0, 0)
    for i in range(14): a = i * 2.4; m += box(.06, .3, .05, st).rot('z', 50 * math.sin(a * 3)).rot('y', i * 77).at(.62 * math.cos(a), .72, .42 * math.sin(a))
    return (m + bust().scale(.85).rot('z', 16).at(.15, .55, 0) + box(1.75, .09, 1.35, w).rot('z', 62).at(-1.05, .1, 0)).solid((-.88, 0, -.7, .88, 1.15, .7))
def wrapped(): # a statue under a sheet, tied up; whoever it is, it waves
    c = fabric('#e8e0cc'); m = lathe([(0, 2.55), (.2, 2.5), (.29, 2.25), (.2, 1.98), (.5, 1.8), (.55, 1.4), (.4, 1.05), (.56, .5), (.7, .12), (.72, .1)], c, 9) + tube(curve([(.42, 1.6, 0), (.8, 1.75, .05), (.95, 2.25, .1)], 3), .15, c, 6) + box(1.3, .12, 1.3, wood())
    for y, r in ((1.96, .22), (1.05, .42), (1.55, .56)): m += torus(r, .03, rope(), 9, 4).at(0, y, 0)
    return m.solid((-.6, 0, -.6, .6, 2.5, .6))
def mural(): # painted on the wall of the hall, too high for anybody to hide in
    im = np.array(A.render('night_swim')); im = np.dstack([im, np.full(im.shape[:2], 255, np.uint8)]); return quad([(-8, 5, .03), (-8, 0, .03), (8, 0, .03), (8, 5, .03)], Pic(im, fit=True)) + rail(16, 5, [(0, 0), (0, .07), (.05, .1), (.2, .1), (.2, 0)], painted('#2b2735'))
def magnifier(): # lamp of the restorers, clamped to a table
    b = metal('#c8ccd0'); return box(.2, .12, .2, b, .02) + tube([(0, .1, 0), (-.35, .85, 0), (.4, 1.4, 0)], .03, b, 4) + torus(.28, .045, bulb('#fff0c8'), 12, 5).rot('z', 14).at(.62, 1.32, 0) + cylinder(.26, .02, glass(), 12).rot('z', 14).at(.62, 1.31, 0)
def picturelamp(): b = brass(); return tube(curve([(0, 0, 0), (0, .25, .1), (0, .3, .45)], 3), .025, b, 4) + cylinder(.07, 1.1, b, 8).rot('z', 90).at(.55, .28, .45) + box(1.0, .02, .06, bulb()).at(0, .2, .45)
def bust(): M = marble('#efe9dc'); return box(.7, .12, .5, M, .03) + cylinder(.2, .25, M, 8, .16).at(0, .1, 0) + box(1.0, .45, .5, M, .16).at(0, .3, 0) + box(.24, .25, .24, M, .05).at(0, .7, 0) + box(.44, .52, .46, M, .1).at(0, .88, .02) + box(.1, .16, .12, M, .03).at(0, 1.05, .27) + box(.5, .2, .5, M, .08).at(0, 1.28, -.02) + box(.3, .05, .06, M).at(0, .96, .25)

def main():
    """Only what the map uses. Written in one go, so nothing old stays behind."""
    import map_museum as MM, glob
    k = Kit('museum'); done = set(); mm = MM.museum(); used = {q['mesh'].split('/')[1] for q in mm.scenery}
    for f in glob.glob('%s/scenery/museum/*.json' % ASSETS): os.remove(f)
    for name, _, _, _, _, w, h_, f in mm.frames:
        if (w, h_, f) not in done: done.add((w, h_, f)); k.add('frame_%s_%dx%d' % (f, w, h_), frame(w, h_, f), [], 'frames', ground=False)
    k.add('post', post(), []); [k.add('cord_%d' % l, cord_(l / 100), [], ground=False) for l in mm.cords]
    big = dict(whale=whale, head=head, van=van); small = dict(mural=mural, banner_a=lambda: banner('ART!', '#8e1b2e', MUST), banner_b=lambda: banner('OPEN', '#1f6f7a', MUST), parasol_red=parasol, parasol_teal=lambda: parasol(TEAL), column=column, wrapped=wrapped)
    for n, f in big.items(): n in used and k.add(n, f(), [] if n == 'whale' else None, 'heroes', ground=n != 'whale')
    for n, f in small.items(): n in used and k.add(n, f(), [] if n.startswith('banner') else None, 'small', ground=n not in ('banner_a', 'banner_b', 'mural'))
    k.write()
if __name__ == '__main__': main()
