#!/usr/bin/env python3
"""Meshes of the map Last Ride (docs/design/maps/last_ride.md). last_ride.py [name ...] writes all or only the sheets of the named meshes."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from shapely.geometry import Polygon, Point, box as rect
from shapely.ops import unary_union
from shapely import affinity
RED, CREAM, TEAL, GOLD, INK, PINK, ORANGE, SKY, LEAF, PLUM = '#cf2f2a', '#f4ead2', '#1f8f8c', '#f2b632', '#2a2733', '#ef8f8a', '#e8772e', '#5fb8d8', '#7fae3c', '#7a4a9a'
P = lambda c, **k: painted(c, **{'edge': 1.1, **k})
LIT = bulb('#ffd98a')
def dot(p, r=.09, mat=None): return box(r * 2, r * 2, r * 2, mat or LIT).at(p[0], p[1] - r, p[2])
def dots(pts, r=.09, mat=None): return sum((dot(p, r, mat) for p in pts), Mesh())
def ell(x, y, rx, ry, n=9): return affinity.translate(affinity.scale(Point(0, 0).buffer(1, quad_segs=n), rx, ry), x, y)
LOW = [.86]
def ball(x, y, z, r, mat, ry=None, rz=None, seg=12, rings=8):
    seg, rings = max(5, round(seg * LOW[0])), max(4, round(rings * LOW[0]))
    m = sphere(r, mat, seg, rings, ry); return (m.scale(1, 1, rz / r, False) if rz else m).at(x, y, z)

# ---------------------------------------------------------------- the laughing face, 17 wide, passage 5 wide and 4 high. +z laughs, -z yawns.
def face():
    skin = P('#f7c78e'); T_ = 1.72
    grin = Polygon([(-2.7, -1), (2.7, -1), (3.0, 1.2), (3.7, 2.8), (4.35, 4.4), (4.75, 6.1), (3.6, 5.35), (2.0, 4.72), (0, 4.5), (-2.0, 4.72), (-3.6, 5.35), (-4.75, 6.1), (-4.35, 4.4), (-3.7, 2.8), (-3.0, 1.2)])
    head = unary_union([ell(0, 8.3, 7.3, 7.0), ell(0, 3.6, 6.0, 4.6)]).intersection(rect(-9, .02, 9, 17)).difference(grin); above = rect(-9, .02, 9, 17)
    m = extrude(head, T_ * 2, skin, P('#eeb277'), bevel=.5).at(0, 0, -T_); m += extrude(ell(0, 10.0, 5.7, 4.6).difference(grin.buffer(.8)), .35, skin, bevel=.3).at(0, 0, T_ - .02)
    lip = grin.buffer(.42, quad_segs=2).difference(grin).intersection(above); m += extrude(lip, .42, P(RED), bevel=.14).at(0, 0, T_ - .02)
    # upper teeth follow the smile; three blocks and more stay free below
    band = grin.intersection(Polygon([(-4.2, 9), (-4.2, 5.0), (-2.0, 3.95), (0, 3.7), (2.0, 3.95), (4.2, 5.0), (4.2, 9)])); m += extrude(band.difference(unary_union([rect(x - .035, 0, x + .035, 9) for x in (-3.4, -2.6, -1.75, -.9, 0, .9, 1.75, 2.6, 3.4)])), .5, porcelain('#fbf6e6'), bevel=.05).at(0, 0, T_ - .55)
    for s in (-1, 1):
        m += ball(2.35 * s, 10.5, T_ + .15, 1.55, porcelain('#fffaf0'), 1.85, .6, 14, 8); m += ball(2.05 * s, 10.0, T_ + .62, .72, P(TEAL), .85, .3, 10, 6); m += ball(1.95 * s, 9.85, T_ + .82, .4, P(INK), .5, .2, 8, 6); m += ball(2.2 * s, 10.3, T_ + 1.0, .14, porcelain('#ffffff'), seg=6, rings=4)
        m += sweep(ring_pts(.3, 6), curve([(.9 * s, 12.9, T_ + .4), (2.4 * s, 13.6, T_ + .4), (4.1 * s, 12.6, T_ + .2)], 4), P('#b5491f'), scale=[.55, .8, 1, 1.1, 1.1, 1, .9, .7, .5][:9])
        m += ball(5.25 * s, 7.0, T_ + .05, 1.3, P(PINK), 1.15, .6, 12, 6); m += tube(curve([(4.3 * s, 6.0, T_ + .3), (4.95 * s, 6.1, T_ + .34), (5.3 * s, 5.6, T_ + .2)], 3), .14, P('#c98350'), 6)
        for (x, y, r) in ((7.2, 8.0, 1.35), (7.8, 9.9, 1.5), (7.1, 11.8, 1.4)): m += ball(x * s, y, 0, r, plush(ORANGE), seg=10, rings=6)
        # back: fast asleep
        m += tube(curve([(1.1 * s, 10.2, -T_ - .1), (2.4 * s, 9.4, -T_ - .2), (3.7 * s, 10.2, -T_ - .1)], 4), .2, P(INK), 6)
        for x in (1.5, 2.4, 3.3): m += tube([(x * s, 9.65, -T_ - .15), ((x + (x - 2.4) * .3) * s, 9.0, -T_ - .25)], .09, P(INK), 4)
        m += ball(5.2 * s, 7.1, -T_, 1.15, P(PINK), 1., .4, 12, 6)
    m += ball(0, 7.6, T_ + .75, 1.35, plastic(RED), 1.2, 1.15, 14, 10); m += ball(0, 7.5, -T_ - .35, .95, plastic(RED), .9, .8, 12, 8)
    m += extrude(lip, .3, P('#b5533f'), bevel=.12).rot('y', 180).at(0, 0, -T_ + .02)
    # little hat, tipped, with a daisy
    hat = lathe([(0, 3.1), (1.75, 3.1), (1.95, 2.9), (1.6, .45), (1.6, .3)], [P(TEAL), P(TEAL), P(TEAL).stripes(P(CREAM), 8), P(RED)], 16) + cylinder(3., .32, P(TEAL), 18, bevel=.1) + torus(1.68, .2, P(GOLD), 16, 6).at(0, .55, 0)
    fl = sum((ball(.62 * cos(tau * i / 7), .62 * sin(tau * i / 7), 0, .36, porcelain('#fffaf0'), rz=.16, seg=8, rings=4) for i in range(7)), Mesh()) + ball(0, 0, .1, .36, P(GOLD), rz=.25, seg=8, rings=4)
    m += (hat + tube(curve([(1.2, .6, 1.4), (1.6, 2.2, 1.9), (1.2, 3.3, 2.2)], 3), .1, P(LEAF), 5) + fl.at(1.2, 3.5, 2.25)).rot('z', -9).at(1.1, 14.75, 0)
    o = head.buffer(.02).exterior; at = [o.interpolate(d) for d in np.arange(0, o.length, 1.05)]
    m += dots([(q.x, q.y, T_ - .25) for q in at if q.y > .6 and math.hypot(q.x, (q.y - 8.3)) > 6.2 and not (abs(q.x) > 6.3 and q.y > 7) and q.y < 14.4], .13)
    return m.solid((-7, 6.2, -T_, 7, 15.2, T_), (-6, 0, -T_, -3.5, 6.2, T_), (3.5, 0, -T_, 6, 6.2, T_))

# ---------------------------------------------------------------- ferris wheel. Origin in the hub, axis z.
RW = 13.
def wheel():
    m = Mesh(); white, red = P(CREAM), P(RED)
    for z in (-1.35, 1.35):
        A = [(RW * cos(tau * (i + .5) / 24), RW * sin(tau * (i + .5) / 24), z) for i in range(24)]; m += tube(A, .19, white, 4, closed=True); B_ = [(x * .62, y * .62, z) for x, y, _ in A]; m += tube(B_, .12, P(TEAL), 4, closed=True)
        for i in range(12):
            a = tau * i / 12; c, s = cos(a), sin(a); m += tube([(1.2 * c, 1.2 * s, z), (RW * c, RW * s, z)], .16, red if i % 2 else white, 4)
            b, d = tau * (i + .5) / 12, .62 * RW; m += tube([(d * c, d * s, z), (RW * cos(b), RW * sin(b), z)], .07, white, 4); b = tau * (i - .5) / 12; m += tube([(d * c, d * s, z), (RW * cos(b), RW * sin(b), z)], .07, white, 4)
        sg = 1 if z > 0 else -1; star = [((2.9 if i % 2 == 0 else 1.45) * sin(tau * i / 16), (2.9 if i % 2 == 0 else 1.45) * cos(tau * i / 16)) for i in range(16)]; st = extrude(star, .22, P(GOLD), bevel=.08) + extrude(ell(0, 0, 1.15, 1.15, 5), .34, P(RED), bevel=.1) + dots([(2.25 * sin(tau * i / 8), 2.25 * cos(tau * i / 8), .25) for i in range(8)], .12); m += st.at(0, 0, 1.45) if sg > 0 else st.rot('y', 180).at(0, 0, -1.45)
        m += dots([((RW + .02) * cos(tau * i / 48), (RW + .02) * sin(tau * i / 48), z + sg * .24) for i in range(48)], .11).drop(lambda c, n: n[2] * sg < -.9); m += dots([(r * cos(tau * i / 12), r * sin(tau * i / 12), z + sg * .19) for i in range(12) for r in (4.4, 6, 9.6, 11.2)], .09)
    for i in range(12): a = tau * i / 12; m += cylinder(.09, 2.7, metal(), 6).rot('x', 90).at((RW - .05) * cos(a), (RW - .05) * sin(a), -1.35)
    return m + cylinder(.55, 3.6, iron(), 10, bevel=.08).rot('x', 90).at(0, 0, -1.8)
def gondola(col):
    """Hangs from its origin."""
    c = P(col).band(P(CREAM), -1.75, -1.6); tub = lathe([(.98, -1.45), (1.08, -1.6), (.95, -2.1), (.6, -2.4), (0, -2.45)], [P(GOLD), c, P(col), P(GOLD)], 10); ins = lathe([(0, -2.15), (.88, -2.15), (.94, -1.45)], wood('#9a6a3c'), 10).flip()
    roof = lathe([(0, -.05), (.5, -.2), (1.25, -.55), (1.25, -.68)], [P(col), P(col).stripes(P(CREAM), 5), P(GOLD)], 10); under = disc(1.25, P(CREAM), 10, up=False, y=-.68)
    return tub + ins + roof + under + sum((cylinder(.05, 1.05, brass(), 4).at(.85 * cos(a), -1.6, .85 * sin(a)) for a in (pi / 4, 3 * pi / 4, 5 * pi / 4, 7 * pi / 4)), Mesh()) + dots([(1.27 * cos(tau * i / 10), -.62, 1.27 * sin(tau * i / 10)) for i in range(10)], .06) + ball(0, .02, 0, .14, brass(), seg=6, rings=4)
def legs():
    """Two A frames; feet at x -9 and 9, z -3 and 3, height 19.2 to the hub."""
    m = Mesh(); st = P(TEAL).worn(P('#17605f'), .3)
    for z in (-3., 3.):
        s = 1 if z > 0 else -1; hub = (0, 19.2, 1.95 * s)
        for x in (-9., 9.): m += sweep([(-.3, -.3), (.3, -.3), (.3, .3), (-.3, .3)], [(x, 2.45, z), hub], st, up=(0, 0, 1))
        for t in (.3, .62):
            a = [(-9 + 9 * t, 2.45 + 16.75 * t, z + (hub[2] - z) * t), (9 - 9 * t, 2.45 + 16.75 * t, z + (hub[2] - z) * t)]; m += sweep([(-.14, -.14), (.14, -.14), (.14, .14), (-.14, .14)], a, st, up=(0, 1, 0))
        m += cylinder(.95, .5, iron(), 10, bevel=.1).rot('x', 90 * s).at(0, 19.2, 1.75 * s) if False else extrude(ell(0, 0, .95, .95, 3), .5, iron(), bevel=.1).at(0, 19.2, 1.75 if s > 0 else -2.25)
        for x in (-9, 9): m += box(1.1, .35, 1.1, iron(), .06).at(x, 2.2, z); m += dots([(x * (1 - t), 2.45 + 16.75 * t, z + (hub[2] - z) * t + .36 * s) for t in np.linspace(.08, .9, 11)], .1)
    return m

# ---------------------------------------------------------------- carousel. Animals nobody has seen elsewhere, all heads forward (+x at angle 0 goes round).
def saddle(col): return ball(0, .18, 0, .34, velvet(col), .26, .36, 8, 5) + tube([(-.3, .3, 0), (-.36, .5, 0)], .07, P(GOLD), 5)
def snail():
    b = P('#e9c48a'); s = sweep(ring_pts(.22, 7), curve([(-.9, -.35, 0), (-.2, -.42, 0), (.6, -.3, 0), (.8, .15, 0), (.95, .45, 0)], 3), b, scale=[.25, .6, .9, 1, 1.05, 1.1, 1.1, 1.1, 1, .95, 1., 1.05, 1.]); sp = helix(.5, .02, 2.1, 10, .06); s += tube([(x, z, 0) for x, y, z in sp], .2, P(RED).stripes(P(CREAM), 3), 6, radii=[.27 - .17 * i / len(sp) for i in range(len(sp))]).at(-.15, .12, 0)
    return s + sum((tube([(1.0, .6, z), (1.15, .95, z * 1.6)], .04, b, 4) + ball(1.15, .98, z * 1.6, .09, P(INK), seg=6, rings=4) for z in (-.1, .1)), Mesh()) + ball(-.1, .72, 0, .3, velvet(TEAL), .1, .3, 8, 4)
def hare():
    b = plush(CREAM); m = ball(0, 0, 0, .72, b, .48, .42, 10, 7) + ball(.8, .42, 0, .36, b, .36, .32, 10, 7) + ball(-.72, .14, 0, .18, plush('#ffffff'), seg=7, rings=5)
    for z in (-.13, .13): m += ball(.62, 1.02, z, .12, b, .42, .08, 7, 6).rot('z', 14, (.7, .7, 0)) + ball(1.06, .5, z * 1.6, .05, P(INK), seg=6, rings=4)
    for x, z, k in ((.55, .22, 1), (.45, -.22, 1), (-.5, .26, -1), (-.6, -.26, -1)): m += tube(curve([(x, -.2, z), (x + .3 * k, -.55, z), (x + .62 * k, -.6, z)], 2), .1, b, 5)
    return m + ball(1.12, .4, 0, .06, P(PINK), seg=6, rings=4) + saddle(PLUM).at(0, .28, 0) + torus(.3, .06, P(GOLD), 10, 4).rot('z', 70).at(.55, .24, 0)
def duck():
    b = P(GOLD); m = ball(0, -.05, 0, .8, b, .5, .5, 10, 7) + ball(.68, .68, 0, .38, b, seg=10, rings=7) + tube(curve([(.5, .2, 0), (.66, .5, 0)], 2), .22, b, 7) + ball(1.1, .6, 0, .24, P(ORANGE), .07, .18, 8, 4) + cone(.26, .5, b, 6).rot('z', 60).at(-.62, .12, 0)
    for s in (-1, 1): m += ball(-.05, 0, .46 * s, .48, P('#e0982a'), .28, .12, 8, 5) + ball(.86, .8, .24 * s, .07, P(INK), seg=6, rings=4)
    return m + saddle(RED).at(-.02, .32, 0) + cylinder(.24, .3, P(TEAL), 8, .2).at(.62, 1.02, 0) + cylinder(.38, .06, P(TEAL), 10).at(.62, 1.0, 0)
def fox():
    b = P(ORANGE); w = P(CREAM); m = ball(0, 0, 0, .75, b, .36, .33, 10, 7) + ball(.82, .42, 0, .33, b, .3, .3, 9, 6) + cone(.17, .42, w, 7).rot('z', -96).at(1.02, .36, 0) + ball(1.44, .33, 0, .06, P(INK), seg=6, rings=4)
    m += tube(curve([(-.65, .05, 0), (-1.1, .3, 0), (-1.2, .85, 0)], 3), .2, b, 7, radii=[.1, .16, .22, .26, .25, .18, .06][:7])
    for s in (-1, 1): m += cone(.13, .36, b, 4).at(.72, .62, .17 * s) + ball(1.0, .52, .22 * s, .05, P(INK), seg=6, rings=4)
    for x, z, k in ((.55, .2, 1), (.45, -.2, 1), (-.5, .2, -1), (-.55, -.2, -1)): m += tube(curve([(x, -.15, z), (x + .25 * k, -.5, z), (x + .6 * k, -.62, z)], 2), .085, P('#5b2d22'), 5)
    return m + saddle(TEAL).at(0, .2, 0)
def whale():
    b = P('#4d86b8'); m = ball(0, 0, 0, .95, b, .55, .55, 12, 8) + ball(.12, -.14, 0, .86, P(CREAM), .48, .5, 12, 8) + tube(curve([(-.75, .05, 0), (-1.15, .25, 0), (-1.25, .65, 0)], 3), .2, b, 7, radii=[.32, .28, .24, .2, .16, .14, .1][:7])
    for s in (-1, 1): m += ball(-1.25, .72, .24 * s, .26, b, .07, .2, 7, 4) + ball(.62, .1, .47 * s, .06, P(INK), seg=6, rings=4) + ball(.1, -.25, .6 * s, .32, b, .06, .16, 7, 4)
    return m + saddle(GOLD).at(-.05, .38, 0) + tube([(.45, .5, 0), (.45, .75, 0)], .04, P(SKY), 4) + ball(.45, .85, 0, .16, cloud('#dff4ff'), .1, seg=7, rings=4)
def carousel_ride():
    kinds = [snail, hare, duck, fox, whale]; m = Mesh(); LOW[0] = .62
    for i in range(8):
        a = 45 * i; r = 5.55 if i % 2 == 0 else 4.0; h_ = 1.55 + .45 * (i % 3) / 2; an = (kinds[i % 5]() if i < 5 else kinds[(i * 2 + 1) % 5]()).at(0, h_, r) + tube([(0, .02, r), (0, 5.0, r)], .055, brass().stripes(P(CREAM), 3, axis='v'), 6); m += an.rot('y', a)
    LOW[0] = .86; return m
def carousel_top():
    """Canopy; rim at y 5, drum radius 1.6 comes up to 5."""
    n = 20; g = P(RED); w = P(CREAM); R_ = 8.1; m = Mesh(); prof = [(0.35, 8.4), (2.2, 7.35), (5.2, 6.3), (R_, 5.55)]
    for i in range(n): m += lathe(prof, g if i % 2 else w, 1, arc=360 / n, phase=360 * i / n, crease=80)
    m += lathe([(R_ + .05, 5.6), (R_ + .05, 4.75)], P(TEAL), n, phase=0) + lathe([(R_ - .1, 5.55), (0, 6.6)], P('#e9b04a').stripes(P(CREAM), 10), n, phase=0).flip() + lathe([(R_ - .1, 4.75), (R_ - .1, 5.55)], P(GOLD), n, phase=0) if False else lathe([(R_ + .06, 5.6), (R_ + .06, 4.8)], P(TEAL), n, phase=0) + lathe([(R_ - .12, 4.8), (R_ - .12, 5.5), (1.7, 5.75)], [P(GOLD), P('#f0d9a4')], n, phase=0) + lathe([(R_ + .06, 4.8), (R_ - .12, 4.8)], P(GOLD), n, phase=0)
    for i in range(n):
        a = 360 * (i + .5) / n; d = extrude(unary_union([rect(-1.15, 0, 1.15, .32), ell(0, 0, 1.0, .62, 4)]), .12, P(GOLD if i % 2 else RED), bevel=.04); m += d.at(0, 4.82, R_ * cos(pi / n) + .05).rot('y', a); m += dot((0, 5.35, R_ * cos(pi / n) + .14), .12).rot('y', a); m += box(.5, .62, .06, porcelain('#cfe9ee'), 0).at(0, 4.92, R_ * cos(pi / n) + .06).rot('y', a + 180 / n) if False else Mesh()
        m += dot((0, 4.85, R_ - .1), .1).rot('y', 360 * i / n)
    m += lathe([(0, 10.2), (.28, 9.9), (.18, 9.3), (.42, 8.9), (.42, 8.4)], gold(), 10); m += flag(1.5, .8, P(TEAL)).at(.05, 10.0, 0)
    return m

# ---------------------------------------------------------------- big top roof: two masts at (0, 0, +-5), eaves 13.7 out. Origin on the ground in the middle.
def tent_roof():
    n = 32; ez = .5; m = Mesh(); red, cream = fabric('#c9302c', edge=0, ao=0), fabric('#f3ead6', edge=0, ao=0); peak = 17.2; eave = 4.75
    def at(a, t): # t 0 mast .. 1 eave. Fans round both masts, a sagging saddle of four gores on either side between them
        c, s = cos(a), sin(a); dev = math.degrees(math.asin(max(-1, min(1, s)))); f = max(-1, min(1, dev / 33.75)); pz = 5. * f; w = 1 - abs(f); ix, iz = (.5 * c if w <= 0 else .28 * (1 if c > 0 else -1)), pz + (.5 * s if w <= 0 else 0)
        k = t; h_ = peak + (eave - peak) * (1 - (1 - k) ** 1.75); return (ix + (13.75 * c - ix) * k, h_ - 1.7 * (1 - f * f) * (1 - k) ** 2, iz + (13.75 * s - iz) * k)
    T_ = [0, .12, .28, .5, .75, 1]
    for i in range(n):
        a0, a1 = tau * i / n, tau * (i + 1) / n; g = [[at(a1, t), at(a0, t)] for t in T_]; mat = red if i % 2 else cream; q = surf(g, mat, 1); q = q if q.f[-1].normal()[1] > 0 else q.flip(); m += q; m += q.map(lambda p: np.column_stack([p[:, 0] * (1 - .1 / np.maximum(.3, np.abs(p[:, 0]))), p[:, 1] - .12, p[:, 2]])).flip()
        c = (a0 + a1) / 2; x0, x1 = np.array(at(a0, 1)), np.array(at(a1, 1)); w = np.linalg.norm(x1 - x0); v = extrude(unary_union([rect(-w / 2, -.1, w / 2, .1), ell(0, -.1, w / 2, .75, 4).intersection(rect(-9, -2, 9, 0))]), .08, P(GOLD) if i % 2 else P(TEAL)); mid = (x0 + x1) / 2; m += v.rot('y', 90 - math.degrees(c)).at(*mid) ; m += dot((x0[0], x0[1] + .05, x0[2]), .13)
    for z in (-5, 5): m += lathe([(0, 1.3), (.3, 1.0), (.62, .3), (.62, -.3)], P(GOLD), 10).at(0, peak - .1, z); m += cylinder(.08, 3.4, P(CREAM), 6).at(0, peak, z) + flag(2.4, 1.3, P(RED if z > 0 else TEAL).stripes(P(CREAM), 5, axis='v')).at(.06, peak + 1.9, z)
    m += cord((0, peak + .3, -5), (0, peak + .3, 5), .8, P(CREAM), .04, 10, 4) + dots(sag((0, peak + .2, -5), (0, peak + .2, 5), .8, 12)[1:-1], .13)
    return m

# ---------------------------------------------------------------- balloon. Origin at the basket's middle on the ground.
def balloon():
    n = 16; pr = [(0, 21.6), (2.6, 21.0), (4.6, 19.6), (5.7, 17.4), (5.75, 15.2), (4.7, 12.6), (3.2, 10.4), (1.7, 8.6), (1.45, 8.0)]; c = [P(RED), P(CREAM), P(GOLD), P(CREAM)]; m = Mesh()
    for i in range(n): m += lathe(pr, c[i % 4], 1, arc=360 / n, phase=360 * i / n, crease=80)
    m = m.paint(P(TEAL), lambda p, q: 15.2 < p[1] < 17.4) + lathe([(1.4, 8.0), (1.6, 8.6)], P('#3a2430'), n, phase=0)
    star = [((1.25 if i % 2 == 0 else .55) * sin(tau * i / 10), (1.25 if i % 2 == 0 else .55) * cos(tau * i / 10)) for i in range(10)]
    for i in range(8): m += extrude(star, .12, P(GOLD), bevel=.04).rot('x', 0).at(0, 16.3, 5.72 * cos(pi / 16) + .02).rot('y', 45 * i)
    m += torus(1.5, .12, wood(), 16, 5).at(0, 8.0, 0) + cylinder(.28, .7, brass(), 8, .2).at(0, 5.6, 0) + lathe([(0, 1.1), (.2, .6), (.3, .2), (0, 0)], neon('#ffb347'), 7).at(0, 6.35, 0)
    for x in (-1.5, 1.5):
        for z in (-1.5, 1.5): m += tube([(x, 2.7, z), (x * .72, 8.0, z * .72)], .05, rope(), 4) + tube([(x * .93, 4.2, z * .93), (0, 5.7, 0)], .04, iron(), 4)
        m += ball(x * 1.15, 3.5, 0, .2, rope('#a88a5a'), .32, seg=7, rings=5)
    return m

# ---------------------------------------------------------------- coaster
def coaster_path():
    import importlib.util; s = importlib.util.spec_from_file_location('ride_track', ROOT + '/tools/assets/map_ride_track.py'); t = importlib.util.module_from_spec(s); s.loader.exec_module(t); return t
def track(pts, right, ups, i0, i1, o):
    """Pieces between two samples, relative to o."""
    m = Mesh(); I = list(range(i0, i1 + 1)); n = len(pts); p = lambda k, a, b: tuple(pts[k % n] + right[k % n] * a + ups[k % n] * b - o); rail_ = P('#e4483a'); spine = P(CREAM)
    for a in (-.6, .6): m += tube([p(k, a, 0) for k in I], .1, rail_, 4, up=(0, 1, 0))
    m += sweep([(-.17, -.2), (.17, -.2), (.17, .2), (-.17, .2)], [p(k, 0, -.42) for k in I], spine, up=(0, 1, 0))
    for k in I[:-1]:
        a, b = np.array(p(k, -.78, -.16)), np.array(p(k, .78, -.16)); m += sweep([(-.09, -.07), (.09, -.07), (.09, .07), (-.09, .07)], [a, b], wood('#8a5a34'), up=tuple(ups[k % n]))
    return m
def bents(T_, o_all):
    """Cross beams and braces that sit on the block posts."""
    m = Mesh(); w = P(CREAM)
    for (x, z, top, bot, rx, rz, half) in T_: # middle, beam height, ground, right vector
        r = np.array([rx, 0, rz]); c = np.array([x, 0, z]); a, b = c - r * (half + .25), c + r * (half + .25); m += sweep([(-.17, -.17), (.17, -.17), (.17, .17), (-.17, .17)], [a + V(0, top, 0), b + V(0, top, 0)], w, up=(0, 1, 0))
        if half > 2:
            for q in (1, -1): m += tube([c + r * half * q + V(0, top - 2.2, 0), c + r * (half - 1.9) * q + V(0, top - .1, 0)], .1, w, 4)
            continue
        h_ = top; k = 0
        while h_ - 3.4 > bot + 3.2 and k < 4:
            for s in (1, -1): m += tube([c - r * 1.5 * s + V(0, h_ - .1, 0), c + r * 1.5 * s + V(0, h_ - 3.4, 0)], .07, w, 4)
            m += sweep([(-.1, -.1), (.1, -.1), (.1, .1), (-.1, .1)], [c - r * 1.5 + V(0, h_ - 3.4, 0), c + r * 1.5 + V(0, h_ - 3.4, 0)], w, up=(0, 1, 0)); h_ -= 3.4; k += 1
    return m.at(*[-v for v in o_all])
def car(col, nose=False):
    """Travels to +x. 2.3 long, wheels on the rail at y 0."""
    side = [(-1.05, .15), (.95, .15), (1.12, .5), (.95, .72), (.5, .78), (.3, .5), (-.55, .5), (-.75, 1.25), (-1.05, 1.3)]; b = sum((extrude(side, .1, P(col), P(GOLD), bevel=.02).at(0, 0, z) for z in (-.7, .6)), Mesh()) + box(2.0, .12, 1.2, wood(), 0).at(-.05, .15, 0) + box(.14, 1.1, 1.2, P(col)).at(-.97, .2, 0) + box(.2, .55, 1.2, P(col), .04).at(.88, .2, 0)
    for x in (-.35,): b += box(.62, .22, 1.15, leather('#7a2f2a'), .05).at(x - .1, .27, 0) + box(.18, .62, 1.15, leather('#7a2f2a'), .05).at(x - .42, .4, 0)
    b += tube([(.2, .85, -.6), (.2, .95, -.45), (.2, .95, .45), (.2, .85, .6)], .05, brass(), 5) + sum((cylinder(.17, .12, iron(), 8).rot('x', 90).at(x, .1, z) for x in (-.7, .7) for z in (-.68, .56)), Mesh())
    if nose: # a beetle that enjoys its job
        b += ball(1.25, .55, 0, .72, P(col), .55, .68, 12, 8); b += ball(1.95, .5, 0, .13, plastic(INK), seg=6, rings=4)
        for z in (-.3, .3): b += ball(1.6, .95, z, .22, porcelain('#fffaf0'), seg=8, rings=6) + ball(1.76, 1.0, z, .1, P(INK), seg=6, rings=4) + tube(curve([(1.4, 1.05, z), (1.55, 1.5, z * 1.4), (1.8, 1.6, z * 1.8)], 2), .035, P(INK), 4) + dot((1.82, 1.62, z * 1.8), .08)
    return b
def train(): return (car(RED, True).at(3.75, 0, 0) + sum((car(c).at(1.25 - 2.5 * i, 0, 0) for i, c in enumerate((GOLD, TEAL, RED))), Mesh()) + sum((box(.4, .08, .2, iron()).at(2.45 - 2.5 * i, .22, 0) for i in range(3)), Mesh())).solid((-4.8, .1, -.7, 5.6, .75, .7))

# ---------------------------------------------------------------- supporting pieces
def striker():
    """High striker, 8.6 tall, bell on top, puck half way."""
    m = box(2.2, .5, .7, P(RED), .06) + box(1.3, 7.2, .35, P(TEAL), .05).at(0, .5, 0) + box(.34, 7.0, .06, P(CREAM)).at(0, .6, .19)
    for i, c in enumerate((LEAF, SKY, GOLD, ORANGE, RED)): m += box(.42, 1.1, .05, P(c)).at(-.41, 1.0 + 1.3 * i, .19) + box(.42, 1.1, .05, P(c)).at(.41, 1.0 + 1.3 * i, .19)
    m += box(.42, .3, .2, iron(), .04).at(0, 4.4, .25); st = [((1.5 if i % 2 == 0 else .8) * sin(tau * i / 12), (1.5 if i % 2 == 0 else .8) * cos(tau * i / 12)) for i in range(12)]; m += extrude(st, .3, P(GOLD), bevel=.08).at(0, 8.2, -.1) + lathe([(0, .5), (.3, .4), (.42, .1), (.6, -.1)], brass(), 10).at(0, 8.0, .45)
    m += dots([(x, y, .2) for x in (-.62, .62) for y in np.arange(.9, 7.6, .55)], .08) + dots([(1.15 * sin(tau * i / 6 ), 8.2 + 1.15 * cos(tau * i / 6), .24) for i in range(6)], .09)
    return m.solid((-.65, 0, -.18, .65, 7.7, .18))
def awning(col):
    """6 wide, hangs on a wall at y 0, reaches 1.55 out, 1 down."""
    a, b = fabric(col), fabric(CREAM); m = Mesh(); pr = [(0, 0), (.55, -.12), (1.1, -.36), (1.5, -.72)]
    for i in range(12):
        x = -3 + i * .5; mt = b if i % 2 else a; q = surf([[(x, y, z), (x + .5, y, z)] for z, y in pr], mt, 1); q = q if q.f[0].normal()[1] > 0 else q.flip(); m += q + q.at(0, -.03, 0).flip() + extrude(unary_union([rect(x, -.86, x + .5, -.7), ell(x + .25, -.86, .25, .14, 3).intersection(rect(-9, -2, 9, -.86))]), .05, mt).at(0, 0, 1.47)
    return m + sum((tube([(x, -.95, .02), (x, -.7, 1.44)], .035, iron(), 4) for x in (-2.95, 2.95)), Mesh())
def on_plinth(m, col): return m + cylinder(.75, .22, P(col), 10, .65).at(0, 0, 0)
def icon_duck(): return on_plinth(duck().scale(1.25).rot('y', -90).at(0, .85, 0), TEAL)
def icon_bear():
    b = plush('#b97a45'); c = plush('#e8c79a'); m = ball(0, .75, 0, .62, b, .62, .5, 10, 7) + ball(0, 1.62, .05, .52, b, .48, .46, 10, 7) + ball(0, 1.5, .46, .24, c, .18, .2, 8, 5) + ball(0, 1.58, .66, .08, P(INK), seg=6, rings=4) + ball(0, .72, .32, .4, c, .42, .26, 8, 6)
    for s in (-1, 1): m += ball(.4 * s, 2.02, 0, .2, b, rz=.12, seg=8, rings=5) + ball(.19 * s, 1.72, .46, .06, P(INK), seg=6, rings=4) + ball(.62 * s, .95, .2, .22, b, .4, seg=8, rings=5).rot('z', 25 * s, (.62 * s, .95, .2)) + ball(.38 * s, .32, .5, .25, b, .24, .36, 8, 5)
    return on_plinth(m + ball(-.13, 1.2, .5, .16, P(RED), .11, .06, 6, 4) + ball(.13, 1.2, .5, .16, P(RED), .11, .06, 6, 4), RED)
def icon_pot(): return on_plinth(lathe([(.38, 1.9), (.5, 1.85), (.3, 1.6), (.72, 1.15), (.66, .6), (.38, .2)], [P('#c4623d'), P(GOLD), P('#c4623d'), P('#c4623d').band(P(CREAM), 1.0, 1.08).band(P(TEAL), .8, .95), P('#c4623d')], 10) + disc(.36, soil(), 10, y=1.8) + tube([(.1, 1.7, 0), (.55, 2.35, .1)], .08, P(CREAM), 5) + ball(.62, 2.4, .1, .16, P(CREAM), seg=6, rings=4), GOLD)
def icon_target():
    m = Mesh()
    for i, (r, c) in enumerate(((1.05, RED), (.8, CREAM), (.55, RED), (.28, GOLD))): m += extrude(ell(0, 1.2, r, r, 5), .22 + .06 * i, P(c), bevel=.05)
    return on_plinth(m.at(0, .1, -.15) + tube([(.12, 1.35, .3), (.5, 1.7, 1.3)], .05, wood(), 4) + sum((box(.03, .28, .3, P(TEAL)).rot('z', 90 * i).at(.5, 1.7, 1.25) for i in range(2)), Mesh()), GOLD)
def icon_head():
    """A friendly paper monster."""
    g = P('#6fae5a'); m = box(1.5, 1.35, 1.2, g, .16).at(0, .35, 0) + box(1.1, .22, .12, P(INK), .03).at(0, .62, .58) + sum((box(.14, .16, .08, porcelain()).at(x, .72, .64) for x in (-.38, -.05, .3)), Mesh())
    for s in (-1, 1): m += ball(.36 * s, 1.35, .58, .26, porcelain('#fffaf0'), rz=.16, seg=8, rings=6) + ball(.32 * s, 1.32, .72, .11, P(INK), seg=6, rings=4) + cone(.16, .5, P(CREAM), 6).rot('z', -22 * s).at(.5 * s, 1.62, 0) + ball(.82 * s, .95, 0, .16, P('#588f47'), seg=6, rings=4)
    return on_plinth(m + box(.5, .12, .14, plush('#7a3a22')).at(-.36, 1.66, .56), RED)
def icon_tile():
    c = Pic(np.array([[rgb({'t': TEAL, 'c': CREAM, 'g': GOLD, 'r': RED, 's': SKY}[q]) for q in l for _ in (0, 1)] for l in ('ttttcccc', 'tggtcrrc', 'tgsssrrc', 'ttscctcc', 'ccstgstt', 'crrsssgt', 'crrctggt', 'cccctttt') for _ in (0, 1)]) * 1., fit=True)
    return on_plinth(box(1.7, 1.7, .3, P(CREAM), .05, front=c).rot('z', 45).at(0, 1.45, -.1), TEAL)
def mirror(kind):
    """Joke mirror: a painted reflection that is wrong. 1.6 x 2.6, hangs flat on a wall at z 0."""
    W_, H_ = 20, 36; a = np.zeros((H_, W_, 3)); body, skin_ = rgb('#3a3550'), rgb('#4b4668')
    for y in range(H_):
        for x in range(W_):
            a[y, x] = mixc('#bfe3ea', '#8fc3d4', y / H_) if (x + y) % 11 not in (0, 1, 5) else rgb('#e6f6f8'); t = (y - 5) / (H_ - 7.); w = (2.2 + 7 * max(0, sin(t * pi)) ** 2 if kind == 0 else 1.6 + .5 * sin(y * .9)); c = W_ / 2 + (0 if kind == 0 else 3 * sin(y / 5.))
            if (0 <= t <= 1 if kind == 0 else 3 <= y <= 34) and abs(x + .5 - c) < w: a[y, x] = skin_ if (x + y) % 2 else body
    eyes = [(9, 8), (9, 11)] if kind == 0 else [(6, 11), (6, 13)]
    for y, x in eyes: a[y, x] = rgb('#fff6df')
    fr = rect(-.92, -.12, .92, 2.52).union(ell(0, 2.4, .7, .5, 4)); m = extrude(fr.difference(rect(-.625, .1, .625, 2.35)), .16, gold(), bevel=.05) + box(1.25, 2.25, .06, P(INK), front=Pic(a)).at(0, .1, .04)
    return m + dots([(x, y, .17) for x in (-.77, .77) for y in (.2, .9, 1.6, 2.3)], .06)
def garland(L):
    """String of bulbs and pennants from (0,0,0) to (L,0,0)."""
    p = sag((0, 0, 0), (L, 0, 0), .11 * L, 14); m = tube(p, .035, P(INK), 4); n = int(L / .95); q = lambda t: np.array([L * t, -4 * .11 * L * t * (1 - t), 0])
    for i in range(1, n):
        o = q(i / n)
        if i % 2: m += box(.1, .1, .1, iron()).at(o[0], o[1] - .12, 0) + ball(o[0], o[1] - .23, 0, .13, bulb(('#ffd98a', '#ffb0a0', '#bfeaf0')[i // 2 % 3]), .15, seg=6, rings=4)
        else: m += extrude([(o[0] - .26, o[1]), (o[0], o[1] - .6), (o[0] + .26, o[1])], .03, P((RED, CREAM, TEAL, GOLD)[i // 2 % 4])).at(0, 0, -.015)
    return m
def parasol(col):
    m = cylinder(.06, 3.6, P(CREAM), 6)
    for i in range(12): m += lathe([(0, 3.9), (.9, 3.62), (1.75, 3.15)], P(col) if i % 2 else P(CREAM), 1, arc=30, phase=30 * i, crease=80) + lathe([(1.75, 3.15), (1.77, 2.95)], P(CREAM) if i % 2 else P(col), 1, arc=30, phase=30 * i)
    return m + lathe([(1.72, 3.12), (0, 3.6)], P('#c9b48c'), 12, phase=0) + ball(0, 3.95, 0, .1, brass(), seg=6, rings=4)
def cannon():
    """Clown cannon, aims up along +z. 3.4 long."""
    b = lathe([(.0, 3.1), (.36, 3.1), (.42, 3.3), (.62, 3.3), (.62, 3.0), (.5, 2.9), (.62, .7), (.5, .1), (0, -.05)], [P(INK), P(INK), P(GOLD), P(GOLD), P(GOLD), P(RED).stripes(P(CREAM), 9, axis='v'), P(RED), P(GOLD)], 12).rot('x', 52).at(0, 1.0, -1.0); m = b
    for s in (-1, 1): m += (torus(.78, .11, P(TEAL), 14, 5).rot('x', 90) + sum((box(.09, 1.5, .09, P(GOLD)).at(0, -.75, 0).rot('z', 45 * i) for i in range(4)), Mesh()) + extrude(ell(0, 0, .2, .2, 3), .2, P(RED)).at(0, 0, -.1)).rot('y', 90).at(.85 * s, .88, -.1)
    m += tube(curve([(0, .4, -1.3), (.2, .25, -1.8), (.1, .5, -2.1)], 3), .05, rope(), 5) + dot((.1, .55, -2.1), .1, neon('#ffa53a')) + box(1.5, .18, .3, wood()).at(0, .8, -.1)
    return m.solid((-.95, 0, -1.4, .95, 1.6, .9), (-.6, 1.3, .3, .6, 2.9, 1.6))
def telescope(): return (cylinder(.3, .15, iron(), 8) + cylinder(.09, 1.1, P(TEAL), 8, .07).at(0, .12, 0) + (cylinder(.17, .75, P(TEAL), 10, .2) + cylinder(.23, .14, brass(), 10).at(0, .7, 0) + cylinder(.1, .25, brass(), 8).at(0, -.22, 0)).rot('x', 82).at(0, 1.4, -.3)).solid((-.2, 0, -.4, .2, 1.6, .5))
def gull():
    m = ball(0, .32, 0, .2, porcelain('#fbfaf4'), .17, .3, 8, 6) + ball(0, .56, .2, .12, porcelain('#fbfaf4'), seg=7, rings=5) + cone(.045, .16, P(ORANGE), 5).rot('x', 95).at(0, .55, .3) + box(.12, .04, .22, P(INK)).at(0, .33, -.36)
    for s in (-1, 1): m += ball(.17 * s, .35, -.05, .06, P('#8d97a3'), .11, .27, 6, 5) + tube([(.07 * s, 0, .02), (.07 * s, .2, .02)], .02, P(ORANGE), 4) + dot((.1 * s, .6, .25), .018, P(INK)) + box(.09, .02, .12, P(ORANGE)).at(.07 * s, 0, .05)
    return m
def rowboat(col):
    def f(t, s): k = sin(t * pi) ** .55; w = .72 * k; a = (s - .5) * pi; return (w * sin(a), .75 - .68 * cos(a) * (.35 + .65 * k) + .18 * (2 * t - 1) ** 2, (t - .5) * 3.4)
    g = [[f(t, s) for s in np.linspace(0, 1, 7)] for t in np.linspace(0, 1, 9)]; h_ = surf(g, P(col).band(P(CREAM), .56, .7), 1); h_ = h_ if h_.f[20].normal()[1] < 0 else h_.flip(); m = h_ + h_.scale(.94, .97, .97, False).at(0, .04, 0).flip().paint(wood('#a9814e', plank=4))
    for z in (-.7, .5): m += box(1.25, .07, .28, wood()).at(0, .52, z)
    return (m + sum((tube([(.2 * s, .6, .9), (.3 * s, .66, -1.1)], .035, wood('#d2ac72'), 4) for s in (-1, 1)), Mesh())).solid((-.65, 0, -1.4, .65, .6, 1.4))
def icecream():
    m = cylinder(.75, 2.0, Mat('#d99a4e', lambda c: 1.0 * (((c.u + c.v) % 6 == 0) | ((c.u - c.v) % 6 == 0)) - .4), 10, .02).rot('x', 180).at(0, 2.1, 0) + ball(0, 2.35, 0, .82, P(PINK), .7, seg=12, rings=7) + ball(-.1, 3.05, .05, .68, P(CREAM), .6, seg=11, rings=7) + ball(.05, 3.68, 0, .2, plastic(RED), seg=8, rings=6) + tube(curve([(.05, 3.8, 0), (.12, 4.05, 0), (.3, 4.2, 0)], 2), .03, P(LEAF), 4)
    m += sum((box(.05, .16, .05, P(c)).rot('z', 40 * i).at(.6 * sin(i * 2.4), 3.05 + .3 * cos(i * 1.7), .28 + .3 * abs(cos(i * 2.4))) for i, c in enumerate((RED, TEAL, GOLD, PLUM, LEAF, ORANGE, SKY))), Mesh())
    for s in (-1, 1): m += ball(.25 * s, 2.5, .72, .12, P(INK), .16, .08, 6, 4)
    return m + tube(curve([(-.2, 2.2, .76), (0, 2.12, .8), (.2, 2.2, .76)], 2), .035, P(INK), 4)
def ghost():
    """2.6 tall, nervous."""
    w = porcelain('#f1f3ff'); n = 14; m = lathe([(0, 2.6), (.45, 2.45), (.75, 2.0), (.8, 1.3), (.95, .55), (1.1, .1)], w, n); m = m.map(lambda p: np.column_stack([p[:, 0], p[:, 1] - (p[:, 1] < .15) * .22 * np.cos(np.arctan2(p[:, 0], p[:, 2]) * 7), p[:, 2]]), False) + disc(1.0, P('#8f93c4'), n, up=False, y=.12)
    for s in (-1, 1): m += ball(.27 * s, 1.85, .66, .17, P(INK), .24, .1, 8, 6) + ball(.31 * s, 1.93, .75, .05, porcelain(), seg=6, rings=4) + tube(curve([(.12 * s, 2.24, .6), (.36 * s, 2.32, .56)], 1), .04, P(INK), 4) + tube(curve([(.72 * s, 1.3, .2), (.9 * s, 1.0, .6), (.35 * s, 1.15, .95)], 3), .15, w, 6)
    return m + ball(0, 1.45, .8, .15, P(INK), .1, .06, 6, 4)
def ghostcart():
    c = P('#5a3f7a'); m = box(1.5, .7, 1.9, c, .1).at(0, .25, 0) + box(1.5, .9, .2, c, .06).at(0, .8, -.85) + box(1.15, .1, 1.3, velvet('#8e1b2e')).at(0, .93, 0) + sum((cylinder(.2, .1, iron(), 8).rot('z', 90).at(x, .2, z) for x in (-.68, .78) for z in (-.6, .6)), Mesh())
    for s in (-1, 1): m += ball(.4 * s, .75, .95, .2, porcelain('#fff2c4'), seg=8, rings=5) + ball(.37 * s, .73, 1.1, .09, P(INK), seg=6, rings=4) + cone(.14, .4, P(GOLD), 5).at(.55 * s, 1.65, -.85)
    return (m + sum((cone(.08, .18, porcelain(), 4).rot('x', 180).at(x, .52, 1.0) for x in (-.4, -.2, 0, .2, .4)), Mesh())).solid((-.75, .1, -.95, .75, .95, .95), (-.75, .95, -.95, .75, 1.7, -.75))
def fishsign():
    m = ball(0, 0, 0, 1.1, P(SKY).band(P(CREAM), -.6, -.12), .6, .32, 12, 8) + extrude([(-.9, 0), (-1.75, .62), (-1.5, 0), (-1.75, -.62)], .16, P(TEAL), bevel=.04).at(0, 0, -.08) + extrude([(-.4, .5), (.3, .95), (.45, .45)], .12, P(TEAL)).at(0, 0, -.06)
    for s in (-1, 1): m += ball(.62, .18, .27 * s, .14, porcelain('#fffaf0'), seg=8, rings=5) + ball(.65, .18, .38 * s, .07, P(INK), seg=6, rings=4)
    return m + ball(1.05, -.1, 0, .12, P(RED), .07, .2, 6, 4) + sum((tube([(x, .5, 0), (x, 1.1, 0)], .03, iron(), 4) for x in (-.3, .4)), Mesh())
def wagonwheel(): return (torus(.95, .13, P(RED), 18, 6).rot('x', 90) + sum((box(.12, 1.8, .1, P(GOLD), .02).at(0, -.9, 0).rot('z', 30 * i) for i in range(6)), Mesh()) + extrude(ell(0, 0, .28, .28, 4), .3, P(TEAL), bevel=.06).at(0, 0, -.12)).at(0, 1.08, .1)
def popcorn():
    """Box of popcorn, 3.4 tall, for a roof."""
    m = lathe([(1.15, 2.1), (.85, 0)], P(RED).stripes(P(CREAM), 6), 4, phase=45) + disc(1.1, P(CREAM), 4, y=2.0).rot('y', 45)
    return m + sum((ball(.72 * sin(i * 2.4) * (1 - .1 * (i // 7)), 2.25 + .32 * (i // 7) + .1 * (i % 3), .72 * cos(i * 2.4) * (1 - .1 * (i // 7)), .38, cloud('#ffeeb0', ao=.8), .32, seg=7, rings=5) for i in range(14)), Mesh())
def title():
    """LAST RIDE in bulbs on a painted board, reads towards +z. Origin at the lower middle."""
    o = outline('LAST RIDE', 'bold', 4.0); x0, y0, x1, y1 = o.bounds; o = affinity.translate(o, -(x0 + x1) / 2, .55 - y0); hh = y1 - y0; w = (x1 - x0) / 2 + .8
    bd = unary_union([rect(-w, 0, w, hh + 1.0), ell(0, hh + .8, w * .42, 1.5)]); m = extrude(bd, .3, P(TEAL), P(GOLD), bevel=.08) + extrude(bd.buffer(-.18).difference(bd.buffer(-.34)), .06, P(GOLD)).at(0, 0, .3) + extrude(o.buffer(.12, quad_segs=1), .16, P(INK)).at(0, 0, .29) + extrude(o, .34, P(RED), P(CREAM), bevel=.06).at(0, 0, .3)
    pts = []
    for g in (o.buffer(-.24).geoms if hasattr(o.buffer(-.24), 'geoms') else [o.buffer(-.24)]):
        for r in [g.exterior, *g.interiors]: n = max(1, round(r.length / .8)); pts += [r.interpolate(r.length * i / n) for i in range(n)]
    keep = []
    for q in pts:
        if all((q.x - k.x) ** 2 + (q.y - k.y) ** 2 > .22 for k in keep): keep.append(q)
    e = bd.buffer(-.26).exterior; m += dots([(q.x, q.y, .66) for q in keep], .085).drop(lambda c, n: n[2] < -.9) + dots([(q.x, q.y, .4) for q in (e.interpolate(d) for d in np.arange(0, e.length, 1.2))], .1, bulb('#fff0c0')).drop(lambda c, n: n[2] < -.9)
    st = [((.95 if i % 2 == 0 else .42) * sin(tau * i / 10), (.95 if i % 2 == 0 else .42) * cos(tau * i / 10)) for i in range(10)]; m += extrude(st, .3, P(GOLD), bevel=.08).at(0, hh + 1.25, .3)
    return m
def misprint():
    """The first delivery of letters, leaning on the fence: LAST RIED."""
    m = Mesh(); x = -4.2
    for i, c in enumerate('RIED'): q = letters(c, 1.9, .3, P((RED, CREAM, RED, GOLD)[i]), P(INK), 'bold', .04); lo, hi = q.bounds(); m += q.at(x - lo[0], -lo[1], 0).rot('z', (-7, 5, -3, 12)[i], (x, 0, 0)).rot('x', -12); x += hi[0] - lo[0] + .45
    return m
def anchor(): return tube([(0, .4, 0), (0, 2.6, 0)], .13, iron(), 6) + tube(curve([(-.95, 1.0, 0), (-.7, .5, 0), (0, .2, 0), (.7, .5, 0), (.95, 1.0, 0)], 3), .13, iron(), 6) + torus(.24, .07, iron(), 10, 5).rot('x', 90).at(0, 2.8, 0) + box(1.1, .16, .16, wood(), .03).at(0, 2.25, 0) + cone(.2, .4, iron(), 5).rot('z', 25).at(-1.0, .9, 0) + cone(.2, .4, iron(), 5).rot('z', -25).at(1.0, .9, 0)
def spare_hare(): return hare().at(0, 1.35, 0) + cylinder(.05, 1.4, brass(), 6) + cylinder(.5, .1, iron(), 8) + torus(.36, .1, P(SKY), 10, 5).rot('z', 80).at(.66, 1.72, 0)
def lighthouse():
    m = lathe([(2.0, 11.0), (2.3, 11.0), (2.3, 10.6), (1.9, 10.4), (3.0, 0)], [P(INK), P(INK), P(INK), P(CREAM).stripes(P(RED), 32, axis='v')], 12) + lathe([(1.2, 13.0), (1.2, 11.0)], bulb('#fff0b0'), 8) + lathe([(0, 14.6), (1.6, 13.0), (1.2, 13.0)], P(RED), 10); m += ball(0, -.6, 0, 7.5, stone('#8a8478'), 2.0, 5.0, 10, 5) + ball(5, -.8, 1, 4, stone('#7c776d'), 1.6, 3.0, 8, 4); return m + box(3, 2.4, 2.4, plaster(), .05).at(4, .6, 0) + extrude([(-1.8, 0), (0, 1.4), (1.8, 0)], 2.8, P(RED)).at(4, 3.0, -1.4)
def sailboat(col): return rowboat(TEAL).scale(1.6, 1.4, 1.8) + tube([(0, .8, .3), (0, 7.0, .3)], .08, wood(), 5) + sheet(lambda s, t: (.35 * sin(s * pi) * (1 - t * .5), 6.7 - 5.0 * t, .2 - s * 3.0 * (t + .04) - .05), 5, 5, fabric(col)) + sheet(lambda s, t: (.25 * sin(s * pi), 5.9 - 4.2 * t, .45 + s * 2.1 * (t + .05)), 4, 4, fabric(CREAM))
def cloudbank(): return sum((ball(x, y, z, r, cloud('#f6c3a0').glow(), r * .5, r * .6, 8, 5) for x, y, z, r in ((0, 0, 0, 7), (8, -.8, 1, 5), (-8, -1, 0, 5.4), (15, -1.6, 0, 3.4), (-15, -1.8, 1, 3.6), (3, 2.4, -1, 4.4))), Mesh())

def horizon():
    """Sunset clouds, stored at a quarter of their size round the middle of the map."""
    return sum((cloudbank().scale(k / 4, k / 4, k / 4, False).yaw(w).at((x - 48) / 4, y / 4, (z - 48) / 4) for x, y, z, w, k in ((-104, 24, 20, -90, 1.2), (-86, 40, 150, -45, 1.), (110, 34, 190, 0, 1.2), (-112, 47, 92, -80, .8))), Mesh()).paint(cloud('#f6c3a0', rough=.05).glow())
def deckchair(col):
    """Striped canvas chair, front towards +z."""
    w = wood('#c99a5c'); m = Mesh()
    for x in (-.36, .36): m += tube([(x, .05, .55), (x, 1.15, -.5)], .035, w, 4) + tube([(x * .9, .05, -.45), (x * .9, .62, .3)], .035, w, 4)
    m += box(.8, .06, .06, w).at(0, 1.1, -.48) + box(.72, .06, .06, w).at(0, .58, .28)
    return m + sheet(lambda a, t: ((a - .5) * .64, 1.12 - .56 * t - .34 * sin(t * pi), -.46 + .74 * t), 2, 5, fabric(col).stripes(fabric(CREAM), 2))
def netrack():
    """Fishing net drying on a frame, 2.6 wide, 2 high, floats along the hem."""
    n = Mat('#7d9a8c', lambda c: h(c.u, c.v, 2) - .5, mode='cutout', alpha=lambda c: ((c.u + c.v) % 4 == 0) | ((c.u - c.v) % 4 == 0)); w = wood('#7a5a3a'); m = box(2.7, .1, .1, w).at(0, 1.95, 0)
    for x in (-1.25, 1.25): m += box(.1, 2.0, .1, w).at(x, 0, 0) + box(.12, .1, .9, w).at(x, 0, 0)
    q = sheet(lambda a, t: ((a - .5) * 2.4, 1.95 - 1.6 * t - .18 * sin(a * 3 * pi) ** 2 * t, .22 * sin(a * 2 * tau) * t), 8, 4, n); return m + q + sum((ball(-1.1 + .37 * i, .42 + .06 * (i % 2), .1, .1, P((RED, CREAM, GOLD)[i % 3]), seg=6, rings=4) for i in range(7)), Mesh())
def lifebuoy():
    m = Mesh()
    for i in range(8): m += torus(.42, .12, P(RED if i % 2 else CREAM), 3, 6, 45).rot('y', 45 * i)
    return m.rot('x', 90)
def poster(k):
    """Printed bill, 1.1 x 1.6, flat on a wall at z 0."""
    a = np.zeros((26, 18, 3)); bg, fg, sp = [(TEAL, CREAM, GOLD), (GOLD, RED, INK), (PLUM, '#e8f4ff', ORANGE)][k]; yy, xx = np.mgrid[0:26, 0:18]; a[:] = rgb(bg); a[(np.floor(np.arctan2(yy - 13.5, xx - 8.5) / pi * 8) % 2 == 0)] = mixc(bg, '#ffffff', .18)
    d = np.hypot(xx - 8.5, (yy - 13)); a[d < 5.6] = rgb(sp); a[d < 4.7] = rgb(fg)
    if k == 0: a[(np.abs(d - 4) < .6)] = rgb(RED); a[(np.abs(xx - 8.5) < .6) & (d < 4) | (np.abs(yy - 13) < .6) & (d < 4)] = rgb(RED)
    if k == 1: a[(np.abs(xx - 8.5) < (yy - 8) * .5) & (yy < 16) & (yy > 8)] = rgb(CREAM)
    if k == 2: a[12:14, 6] = a[12:14, 11] = rgb(INK); a[15:17, 8:10] = rgb(INK)
    a[2:4, 3:15] = rgb(fg); a[21:23, 2:16] = rgb(fg); a[2:4, 6:15:4] = rgb(bg); a[21:23, 4:16:5] = rgb(bg); a[0] = a[-1] = rgb(CREAM); a[:, 0] = a[:, -1] = rgb(CREAM)
    return box(1.125, 1.625, .04, P(CREAM), front=Pic(a))
def gear(n=12, r=1.3, col=GOLD):
    o = []
    for i in range(n):
        a = tau * i / n; d = tau / n; o += [((r + q) * cos(a + d * f), (r + q) * sin(a + d * f)) for f, q in ((0, 0), (.12, .24), (.42, .24), (.54, 0))]
    h_ = [ell(.62 * r * cos(tau * i / 5), .62 * r * sin(tau * i / 5), .22 * r, .22 * r, 2) for i in range(5)]; m = extrude(Polygon(o).difference(unary_union(h_)), .3, metal(col), bevel=.05); return (m + extrude(ell(0, 0, .3, .3, 2), .5, iron(), bevel=.06).at(0, 0, -.05)).at(0, 0, -.15)
def claw():
    """Prize machine, 1.9 x 1.6 x 3.1, everything inside is out of reach."""
    c = P(PLUM); m = box(1.9, .95, 1.5, c, .05) + box(1.94, .12, 1.54, P(GOLD), .03).at(0, .93, 0) + box(1.9, .5, 1.5, c, .05).at(0, 2.45, 0) + sum((box(.12, 1.42, .12, P(GOLD)).at(x, 1.04, z) for x in (-.88, .88) for z in (-.68, .68)), Mesh()) + box(1.7, 1.4, .05, P(SKY)).at(0, 1.05, -.66)
    for z in (.7,): m += quad([(-.82, 2.45, z), (-.82, 1.05, z), (.82, 1.05, z), (.82, 2.45, z)], glass('#dff4ff', .16))
    for i, k in enumerate((RED, GOLD, TEAL, CREAM, PINK, LEAF, ORANGE, SKY, RED, GOLD)): m += ball(-.6 + .3 * (i % 5), 1.2 + .16 * (i // 5), -.3 + .34 * (i // 5) + .08 * (i % 2), .2, plush(k), seg=6, rings=5)
    m += tube([(.1, 2.45, 0), (.1, 2.05, 0)], .035, iron(), 4) + ball(.1, 2.0, 0, .11, metal(), seg=6, rings=4) + sum((tube([(.1, 2.0, 0), (.1 + .22 * sin(a), 1.88, .22 * cos(a)), (.1 + .1 * sin(a), 1.68, .1 * cos(a))], .025, metal(), 4) for a in (0, tau / 3, 2 * tau / 3)), Mesh())
    m += box(.62, .1, .3, iron(), .02).at(-.35, .88, .85) + tube([(-.45, .95, .86), (-.45, 1.2, .9)], .03, iron(), 4) + ball(-.45, 1.24, .9, .08, plastic(RED), seg=6, rings=4) + box(.5, .4, .06, P(INK)).at(.45, .25, .74) + letters('PRIZES', .3, .06, neon('#ffd45a'), font='bold').at(-.62, 2.55, .75) if False else m + box(.62, .1, .3, iron(), .02).at(-.35, .88, .85) + tube([(-.45, .95, .86), (-.45, 1.2, .9)], .03, iron(), 4) + ball(-.45, 1.24, .9, .08, plastic(RED), seg=6, rings=4) + box(.5, .4, .06, P(INK)).at(.45, .25, .74)
    return (m + dots([(x, y, .78) for x in np.linspace(-.8, .8, 6) for y in (2.53, 2.87)], .05, bulb('#ffb0d0'))).solid((-.95, 0, -.75, .95, 2.95, .75))
def neonstar(col): 
    s = [((1.1 if i % 2 == 0 else .48) * sin(tau * i / 10), (1.1 if i % 2 == 0 else .48) * cos(tau * i / 10), 0) for i in range(10)]; return tube(s, .06, neon(col), 4, closed=True) + tube([(x * .55, y * .55, 0) for x, y, _ in s], .04, neon('#ffffff'), 4, closed=True)

def coaster():
    """Track in five pieces plus the timber between the posts; each piece knows where it stands."""
    t = coaster_path(); p, R, U = t.path(); n = len(p); out = {}; k = 5
    for j in range(k): a, b = n * j // k, n * (j + 1) // k; o = np.round(p[(a + b) // 2]); out['track_%d' % j] = (track(p, R, U, a, b, o), o)
    spots = json.load(open(ROOT + '/tools/assets/map_ride_posts.json'))
    for j in range(2): l = spots[len(spots) * j // 2:len(spots) * (j + 1) // 2]; o = np.round([l[len(l) // 2][0], 9, l[len(l) // 2][1]]); out['timber_%d' % j] = (bents(l, o), o)
    return out

HERO = dict(face=(face, 'face', 3000), wheel=(wheel, 'wheel', 3000), legs=(legs, 'wheel', 1500), gondola_red=(lambda: gondola(RED), 'gondola', 600), gondola_teal=(lambda: gondola(TEAL), 'gondola', 600), gondola_gold=(lambda: gondola(GOLD), 'gondola', 600), carousel_ride=(carousel_ride, 'carousel', 3000), carousel_top=(carousel_top, 'carousel_top', 2000), tent_roof=(tent_roof, 'tent', 2500), balloon=(balloon, 'balloon', 2000), train=(train, 'train', 1500),
            title=(title, 'title', 3000), striker=(striker, 'props', 900), awning_red=(lambda: awning(RED), 'cloth', 300), awning_teal=(lambda: awning(TEAL), 'cloth', 300), awning_gold=(lambda: awning(GOLD), 'cloth', 300), parasol_red=(lambda: parasol(RED), 'cloth', 300), parasol_teal=(lambda: parasol(TEAL), 'cloth', 300),
            garland_9=(lambda: garland(9.), 'cloth', 500), garland_14=(lambda: garland(14.), 'cloth', 500), icon_duck=(icon_duck, 'icons', 900), icon_bear=(icon_bear, 'icons', 1200), icon_pot=(icon_pot, 'icons', 500), icon_target=(icon_target, 'icons', 500), icon_head=(icon_head, 'icons', 700), icon_tile=(icon_tile, 'icons', 300),
            mirror_wide=(lambda: mirror(0), 'props', 300), mirror_wave=(lambda: mirror(1), 'props', 300), cannon=(cannon, 'props', 700), telescope=(telescope, 'props', 300), gull=(gull, 'props', 400), rowboat_red=(lambda: rowboat(RED), 'props', 400), rowboat_teal=(lambda: rowboat(TEAL), 'props', 400), icecream=(icecream, 'icons', 700),
            ghost=(ghost, 'ghosts', 500), ghostcart=(ghostcart, 'ghosts', 500), fishsign=(fishsign, 'props', 500), wagonwheel=(wagonwheel, 'props', 400), popcorn=(popcorn, 'icons', 900), misprint=(misprint, 'props', 500), anchor=(anchor, 'props', 300), spare_hare=(spare_hare, 'props', 600),
            lighthouse=(lighthouse, 'far', 500), sailboat=(lambda: sailboat(ORANGE), 'far', 500), horizon=(horizon, 'sky', 2000), gear=(gear, 'props', 500), claw=(claw, 'icons', 1000), deckchair_red=(lambda: deckchair(RED), 'cloth', 200), deckchair_teal=(lambda: deckchair(TEAL), 'cloth', 200), netrack=(netrack, 'props', 300), lifebuoy=(lifebuoy, 'props', 200), poster_wheel=(lambda: poster(0), 'cloth', 20), poster_top=(lambda: poster(1), 'cloth', 20), poster_ghost=(lambda: poster(2), 'cloth', 20), neonstar_pink=(lambda: neonstar('#ff5fa8'), 'cloth', 200), neonstar_blue=(lambda: neonstar('#58d8ff'), 'cloth', 200))
BASED = {'face', 'train', 'striker', 'cannon', 'icon_duck'}
def sea():
    """Open water beyond the blocks to the horizon: a ring of large quads with its own coarse texture. Map coordinates, y 0 is the surface."""
    n = 128; yy, xx = np.mgrid[0:n, 0:n]; f = lambda s, q: mats.vn((xx % n) / s, (yy % n) / (s * .45), q); w = (f(8., 1) + f(4., 2)) / 2; w = (w + np.roll(w, n // 2, 1)[:, ::-1]) / 2; r = np.array([rgb(c) for c in ('#3c5fae', '#4167b5', '#486fbc', '#527ac4', '#7196d2', '#e9b98c')]); i = np.clip(((w - .3) * 9).astype(int), 0, 4); i[(w > .69) & ((xx + yy) % 2 == 0)] = 5
    im = np.dstack([(r[i] * 255).astype(np.uint8), np.full((n, n), 255, np.uint8)]); Image.fromarray(im).save(ASSETS + '/textures/scenery/last_ride/sea.png'); v = []; s = 32
    for a in range(-256, 352, s):
        for b in range(-128, 352, s):
            if 0 <= a < 96 and 0 <= b < 96 or b < 0 and -160 <= a < 256 and b >= -128: continue
            v += [a, 0, b, 0, 0, 0, 1, 0, a, 0, b + s, 0, 1, 0, 1, 0, a + s, 0, b + s, 1, 1, 0, 1, 0, a + s, 0, b, 1, 0, 0, 1, 0]
    # the coast behind the houses: meadows and low hills, one texel per half block
    k = 64; yy, xx = np.mgrid[0:k, 0:k]; g = np.clip((mats.vn(xx / 9., yy / 5., 7) * 5).astype(int), 0, 4); g[:, -1] = g[:, 0]; Image.fromarray(np.dstack([(np.array([rgb(c) for c in ('#5f7f3c', '#6b8a40', '#7a9546', '#8aa04c', '#a3ab58')])[g] * 255).astype(np.uint8), np.full((k, k), 255, np.uint8)])).save(ASSETS + '/textures/scenery/last_ride/land.png'); w = []
    H_ = lambda x, z: 4.9 + max(0, (-z - 22) / 9) * (1 + .55 * sin(x * .045 + 1) + .5 * sin(x * .11 + z * .05)) if z < -8 else 4.9
    for a in range(-160, 256, 16):
        for b in range(-128, 0, 16):
            q = [(a, H_(a, b), b), (a, H_(a, b + 16), b + 16), (a + 16, H_(a + 16, b + 16), b + 16), (a + 16, H_(a + 16, b), b)]; nn = unit(np.cross(np.array(q[1], float) - q[0], np.array(q[3], float) - q[0])); w += [round(float(t), 4) for i, r_ in enumerate(q) for t in (*r_, (0, 0, 1, 1)[i], (0, 1, 1, 0)[i], *nn)]
        if a + 16 <= 0 or a >= 96: w += [a, -1, 0, 0, 0, 0, 0, 1, a + 16, -1, 0, 1, 0, 0, 0, 1, a + 16, 4.9, 0, 1, .3, 0, 0, 1, a, 4.9, 0, 0, .3, 0, 0, 1]
    for q in (v, w): # stored at a quarter of its size round the middle of the map
        for i in range(0, len(q), 8): q[i] = (q[i] - 48) / 4; q[i + 1] = round(q[i + 1] / 4, 4); q[i + 2] = (q[i + 2] - 48) / 4
    json.dump(dict(groups=[dict(texture='paintedprophunt:scenery/last_ride/sea', mode='solid', smooth=False, vertices=v), dict(texture='paintedprophunt:scenery/last_ride/land', mode='solid', smooth=False, vertices=w)], collision=[]), open(ASSETS + '/scenery/last_ride/sea.json', 'w')); print('sea', len(v) // 32, 'quads')
def sunset():
    """Pixel sunset: a dithered band of evening colours along the western horizon and the light of the sun on the water. Glowing, stored at a quarter of its size."""
    D = ASSETS + '/textures/scenery/last_ride/'; W_, H_ = 512, 48; B_ = np.array([[0, 32, 8, 40, 2, 34, 10, 42], [48, 16, 56, 24, 50, 18, 58, 26], [12, 44, 4, 36, 14, 46, 6, 38], [60, 28, 52, 20, 62, 30, 54, 22], [3, 35, 11, 43, 1, 33, 9, 41], [51, 19, 59, 27, 49, 17, 57, 25], [15, 47, 7, 39, 13, 45, 5, 37], [63, 31, 55, 23, 61, 29, 53, 21]]) / 64.
    yy, xx = np.mgrid[0:H_, 0:W_]; t = 1 - yy / (H_ - 1.); side = np.abs(xx / (W_ - 1.) * 2 - 1); d = B_[yy % 8, xx % 8]; C_ = np.array([rgb(c) for c in ('#ffd58a', '#ffbd72', '#ff9f68', '#f58a7c', '#d97f97', '#a97fae')]); i = np.clip(np.floor(t * 6.2 + side * .8 + d - .5), 0, 5).astype(int); al = (1 - t) ** 1.1 * 1.25 * (1 - side ** 3) > d
    Image.fromarray(np.dstack([(C_[i] * 255).astype(np.uint8), (al * 255).astype(np.uint8)])).save(D + 'dusk.png'); n = 128; yy, xx = np.mgrid[0:64, 0:n]; q = 1 - np.abs(yy - 31.5) / 32; g = (mats.h(xx // 2, yy, 3) < .4 * q ** 1.6 * (1.1 - xx / n * .55)); Image.fromarray(np.dstack([np.full((64, n), 255, np.uint8), np.where(mats.h(xx // 2, yy, 4) > .6, 232, 196).astype(np.uint8), np.where(mats.h(xx // 2, yy, 4) > .6, 176, 116).astype(np.uint8), (g * 255).astype(np.uint8)])).save(D + 'glitter.png')
    v, w, seg = [], [], 16; r = 41.; P_ = lambda j: (r * cos(pi - 1.75 + 3.5 * j / seg), r * sin(pi - 1.75 + 3.5 * j / seg))
    for j in range(seg):
        (x0, z0), (x1, z1) = P_(j), P_(j + 1); m = unit(np.array([-(x0 + x1), 0, -(z0 + z1)])); u0, u1 = j / seg, (j + 1) / seg; q = [(x0, 11, z0, u0, 0), (x0, .9, z0, u0, 1), (x1, .9, z1, u1, 1), (x1, 11, z1, u1, 0)]; c = np.cross(np.array(q[1][:3]) - q[0][:3], np.array(q[2][:3]) - q[0][:3]); q = q if c @ m > 0 else q[::-1]
        for p in q: v += [round(float(t), 4) for t in (*p, *m)]
    for x0, x1, u0, u1 in ((-39, -26, 1, .5), (-26, -12.2, .5, 0)): w += [x0, 0, -4, u0, 0, 0, 1, 0, x0, 0, 12, u0, 1, 0, 1, 0, x1, 0, 12, u1, 1, 0, 1, 0, x1, 0, -4, u1, 0, 0, 1, 0]
    json.dump(dict(groups=[dict(texture='paintedprophunt:scenery/last_ride/dusk', mode='glow', smooth=False, vertices=v)], collision=[]), open(ASSETS + '/scenery/last_ride/dusk.json', 'w')); json.dump(dict(groups=[dict(texture='paintedprophunt:scenery/last_ride/glitter', mode='glow', smooth=False, vertices=w)], collision=[]), open(ASSETS + '/scenery/last_ride/glitter.json', 'w'))
# things as large as a person stop bodies and bullets
PROPS = dict(spare_hare=[(-.4, 0, -.4, .4, 2.3, .4)], misprint='fit', anchor=[(-.25, .1, -.18, .25, 3, .15), (-1.05, .1, -.18, 1.05, .9, .15)])
def main():
    k = Kit('last_ride'); want = set(sys.argv[1:]); sheets = {v[1] for n, v in HERO.items() if n in want}
    for n, (f, sh, bud) in HERO.items():
        if not want or sh in sheets: k.add(n, f(), PROPS.get(n), sheet=sh, budget=bud, ground=n.startswith(('face', 'train', 'striker', 'cannon', 'icon', 'rowboat', 'ghost', 'spare', 'anchor', 'misprint', 'wagon')))
    if not want or 'track' in want:
        c = coaster(); [k.add(n, m, sheet='track' if n[1] == 'r' else 'timber', budget=3000, ground=False) for n, (m, o) in c.items()]; json.dump({n: [float(v) for v in o] for n, (m, o) in c.items()}, open(ROOT + '/tools/assets/map_ride_pieces.json', 'w'))
    k.write()
    for n in k.items: # a thousandth of a block and a hundredth of a texel are enough, and a third less to load
        p = ASSETS + '/scenery/last_ride/%s.json' % n; d = json.load(open(p)); f = lambda v, q: int(v) if float(v).is_integer() else round(v, q)
        for g in d['groups']: g['vertices'] = [f(v, (3, 3, 3, 5, 5, 2, 2, 2)[i % 8]) for i, v in enumerate(g['vertices'])]
        json.dump(d, open(p, 'w'), separators=(',', ':'))
    if not want or 'sea' in want: sea(); sunset()
    for f in os.listdir(ASSETS + '/textures/scenery/last_ride'):
        p = ASSETS + '/textures/scenery/last_ride/' + f; im = Image.open(p)
        if im.mode == 'RGBA' and im.getextrema()[3][0] == 255: im.convert('RGB').quantize(256, dither=Image.Dither.NONE).save(p, optimize=True)
if __name__ == '__main__': main()
