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
    skin = P('#ffdcae', ao=1.6); T_ = 1.72
    grin = Polygon([(-2.7, -1), (2.7, -1), (3.0, 1.2), (3.7, 2.8), (4.35, 4.4), (4.75, 6.1), (3.6, 5.35), (2.0, 4.72), (0, 4.5), (-2.0, 4.72), (-3.6, 5.35), (-4.75, 6.1), (-4.35, 4.4), (-3.7, 2.8), (-3.0, 1.2)])
    head = unary_union([ell(0, 8.3, 7.3, 7.0), ell(0, 3.6, 6.0, 4.6)]).intersection(rect(-9, .02, 9, 17)).difference(grin); above = rect(-9, .02, 9, 17)
    m = extrude(head, T_ * 2, skin, P('#fbc68e'), bevel=.5).at(0, 0, -T_); m += extrude(ell(0, 10.0, 5.7, 4.6).difference(grin.buffer(.8)), .35, skin, bevel=.3).at(0, 0, T_ - .02)
    lip = grin.buffer(.42, quad_segs=2).difference(grin).intersection(above); m += extrude(lip, .42, P(RED), bevel=.14).at(0, 0, T_ - .02)
    # upper teeth follow the smile; three blocks and more stay free below
    band = grin.intersection(Polygon([(-4.2, 9), (-4.2, 5.0), (-2.0, 3.95), (0, 3.7), (2.0, 3.95), (4.2, 5.0), (4.2, 9)])); m += extrude(band.difference(unary_union([rect(x - .035, 0, x + .035, 9) for x in (-3.4, -2.6, -1.75, -.9, 0, .9, 1.75, 2.6, 3.4)])), .5, porcelain('#fbf6e6'), bevel=.05).at(0, 0, T_ - .55)
    for s in (-1, 1):
        m += ball(2.35 * s, 10.5, T_ + .15, 1.55, porcelain('#fffaf0'), 1.85, .6, 14, 8); m += ball(2.05 * s, 10.0, T_ + .62, .72, P(TEAL), .85, .3, 10, 6); m += ball(1.95 * s, 9.85, T_ + .82, .4, P(INK), .5, .2, 8, 6); m += ball(2.2 * s, 10.3, T_ + 1.0, .14, porcelain('#ffffff'), seg=6, rings=4)
        m += sweep(ring_pts(.3, 6), curve([(.9 * s, 12.9, T_ + .4), (2.4 * s, 13.6, T_ + .4), (4.1 * s, 12.6, T_ + .2)], 4), P('#b5491f'), scale=[.55, .8, 1, 1.1, 1.1, 1, .9, .7, .5][:9])
        m += ball(5.25 * s, 7.0, T_ + .05, 1.3, P('#ff8f8a', ao=1.6), 1.15, .6, 12, 6); m += tube(curve([(4.3 * s, 6.0, T_ + .3), (4.95 * s, 6.1, T_ + .34), (5.3 * s, 5.6, T_ + .2)], 3), .14, P('#c98350'), 6)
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
    m += dots([(q.x, q.y, T_ - .25) for q in at if q.y > .6 and grin.distance(q) > .6 and math.hypot(q.x, (q.y - 8.3)) > 6.2 and not (abs(q.x) > 6.3 and q.y > 7) and q.y < 14.4], .13)
    body = []
    for k in range(15):
        band = head.intersection(rect(-9, k, 9, k + 1))
        for q in band.geoms if hasattr(band, 'geoms') else [band]:
            if q.area > .1: x0, _, x1, _ = q.bounds; body.append((x0 + .12, k, -T_, x1 - .12, k + 1, T_))
    m.solid(*body, (-.6, 14.9, -1.6, 2.9, 17.6, 1.6))
    for s in (-1, 1): m.solid((min(7. * s, 8.7 * s), 7.2, -1.1, max(7. * s, 8.7 * s), 12.6, 1.1))
    return m

# ---------------------------------------------------------------- ferris wheel. Origin in the hub, axis z.
RW, RZ = 13., 1.68
def wheel():
    m = Mesh(); white, red = P(CREAM), P(RED)
    for z in (-RZ, RZ):
        A = [(RW * cos(tau * (i + .5) / 24), RW * sin(tau * (i + .5) / 24), z) for i in range(24)]; m += tube(A, .19, white, 4, closed=True); B_ = [(x * .62, y * .62, z) for x, y, _ in A]; m += tube(B_, .12, P(TEAL), 4, closed=True)
        for i in range(12):
            a = tau * i / 12; c, s = cos(a), sin(a); m += tube([(1.2 * c, 1.2 * s, z), (RW * c, RW * s, z)], .16, red if i % 2 else white, 4)
            b, d = tau * (i + .5) / 12, .62 * RW; m += tube([(d * c, d * s, z), (RW * cos(b), RW * sin(b), z)], .085, white, 4); b = tau * (i - .5) / 12; m += tube([(d * c, d * s, z), (RW * cos(b), RW * sin(b), z)], .07, white, 4)
        sg = 1 if z > 0 else -1; star = [((2.9 if i % 2 == 0 else 1.45) * sin(tau * i / 16), (2.9 if i % 2 == 0 else 1.45) * cos(tau * i / 16)) for i in range(16)]; st = extrude(star, .22, P(GOLD), bevel=.08) + extrude(ell(0, 0, 1.15, 1.15, 5), .3, P(RED), bevel=.1).at(0, 0, .04) + dots([(2.25 * sin(tau * i / 8), 2.25 * cos(tau * i / 8), .25) for i in range(8)], .12); m += st.at(0, 0, RZ + .13) if sg > 0 else st.rot('y', 180).at(0, 0, -RZ - .13)
        m += dots([((RW + .02) * cos(tau * i / 48), (RW + .02) * sin(tau * i / 48), z + sg * .24) for i in range(48)], .11).drop(lambda c, n: n[2] * sg < -.9); m += dots([(r * cos(tau * i / 12), r * sin(tau * i / 12), z + sg * .19) for i in range(12) for r in (4.4, 6, 9.6, 11.2)], .09)
    return m + cylinder(.55, 5.06, iron(), 10, bevel=.08).rot('x', 90).at(0, 0, -2.53)
def gondola(col):
    """Hangs from its origin."""
    c = P(col).band(P(CREAM), -1.75, -1.6); tub = lathe([(.98, -1.45), (1.08, -1.6), (.95, -2.1), (.6, -2.4), (0, -2.45)], [P(GOLD), c, P(col), P(GOLD)], 10); ins = lathe([(0, -2.15), (.88, -2.15), (.94, -1.45)], wood('#9a6a3c'), 10).flip()
    roof = lathe([(0, -.05), (.5, -.2), (1.25, -.55), (1.25, -.68)], [P(col), P(col).stripes(P(CREAM), 5), P(GOLD)], 10); under = disc(1.25, P(CREAM), 10, up=False, y=-.68)
    return tub + ins + roof + under + sum((cylinder(.05, 1.05, brass(), 4).at(.85 * cos(a), -1.6, .85 * sin(a)) for a in (pi / 4, 3 * pi / 4, 5 * pi / 4, 7 * pi / 4)), Mesh()) + dots([(1.27 * cos(tau * i / 10), -.605, 1.27 * sin(tau * i / 10)) for i in range(10)], .06) + cylinder(.08, 2.98, iron(), 6).rot('x', 90).at(0, 0, -1.49)
HUB = 18.69
def legs():
    """Two A frames, feet on the ground at x -9 and 9, z -3.7 and 3.7."""
    m = Mesh(); st = P(TEAL).worn(P('#17605f'), .3); at = lambda x, z, t, s: (x * (1 - t), .3 + (HUB - .3) * t, z + (2.92 * s - z) * t); q = lambda a: [(-a, -a), (a, -a), (a, a), (-a, a)]
    for s in (-1, 1):
        z = 3.7 * s
        for x in (-9., 9.): m += sweep(q(.3), [at(x, z, 0, s), at(x, z, 1, s)], st, up=(0, 0, 1)) + box(1.3, .45, 1.3, iron(), .06).at(x, 0, z); m.solid((x - .65, 0, z - .65, x + .65, 3.2, z + .65))
        m += sweep(q(.14), [at(-9., z, .5, s), at(9., z, .5, s)], st, up=(0, 1, 0)) + extrude(ell(0, 0, .95, .95, 3), .5, iron(), bevel=.1).at(0, HUB, 2.55 if s > 0 else -3.05)
        for x in (-9, 9): m += dots([(p[0], p[1], p[2] + .36 * s) for p in (at(x, z, t, s) for t in np.linspace(.12, .9, 11))], .1)
    return m

# ---------------------------------------------------------------- carousel. Animals nobody has seen elsewhere, all heads forward (+x at angle 0 goes round).
def saddle(col): return ball(0, .18, 0, .34, velvet(col), .26, .36, 8, 5) + tube([(-.3, .3, 0), (-.36, .5, 0)], .07, P(GOLD), 5)
def snail():
    b = P('#e9c48a'); s = sweep(ring_pts(.22, 7), curve([(-.9, -.35, 0), (-.2, -.42, 0), (.6, -.3, 0), (.8, .15, 0), (.95, .45, 0)], 3), b, scale=[.25, .6, .9, 1, 1.05, 1.1, 1.1, 1.1, 1, .95, 1., 1.05, 1.]); sp = helix(.5, .02, 2.1, 10, .06); s += tube([(x, z, 0) for x, y, z in sp], .2, P(RED).stripes(P(CREAM), 3), 6, radii=[1.35 - .85 * i / len(sp) for i in range(len(sp))]).at(-.15, .12, 0)
    return s + sum((tube([(.97, .4, z), (1.15, .95, z * 1.6)], .04, b, 4) + ball(1.15, .98, z * 1.6, .09, P(INK), seg=6, rings=4) for z in (-.1, .1)), Mesh()) + ball(-.1, .72, 0, .3, velvet(TEAL), .1, .3, 8, 4)
def hare():
    b = plush(CREAM); m = ball(0, 0, 0, .72, b, .48, .42, 10, 7) + ball(.8, .42, 0, .36, b, .36, .32, 10, 7) + ball(-.72, .14, 0, .18, plush('#ffffff'), seg=7, rings=5)
    for z in (-.13, .13): m += ball(.62, 1.02, z, .12, b, .42, .08, 7, 6).rot('z', 14, (.7, .7, 0)) + ball(1.06, .5, z * 1.6, .05, P(INK), seg=6, rings=4)
    for x, z, k in ((.5, .2, 1), (.42, -.2, 1), (-.4, .2, -1), (-.48, -.2, -1)): m += tube(curve([(x, -.2, z), (x + .3 * k, -.55, z), (x + .62 * k, -.6, z)], 2), .1, b, 5)
    return m + ball(1.12, .4, 0, .06, P(PINK), seg=6, rings=4) + saddle(PLUM).at(0, .28, 0) + torus(.3, .06, P(GOLD), 10, 4).rot('z', 70).at(.55, .24, 0)
def duck():
    b = P(GOLD); m = ball(0, -.05, 0, .8, b, .5, .5, 10, 7) + ball(.68, .68, 0, .38, b, seg=10, rings=7) + tube(curve([(.5, .2, 0), (.66, .5, 0)], 2), .22, b, 7) + ball(1.1, .6, 0, .24, P(ORANGE), .07, .18, 8, 4) + cone(.26, .5, b, 6).rot('z', 60).at(-.62, .12, 0)
    for s in (-1, 1): m += ball(-.05, 0, .46 * s, .48, P('#e0982a'), .28, .12, 8, 5) + ball(.86, .8, .24 * s, .07, P(INK), seg=6, rings=4)
    return m + saddle(RED).at(-.02, .32, 0) + cylinder(.24, .3, P(TEAL), 8, .2).at(.62, 1.02, 0) + cylinder(.38, .06, P(TEAL), 10).at(.62, 1.0, 0)
def fox():
    b = P(ORANGE); w = P(CREAM); m = ball(0, 0, 0, .75, b, .36, .33, 10, 7) + ball(.82, .42, 0, .33, b, .3, .3, 9, 6) + cone(.17, .42, w, 7).rot('z', -96).at(1.02, .36, 0) + ball(1.44, .33, 0, .06, P(INK), seg=6, rings=4)
    m += tube(curve([(-.65, .05, 0), (-1.1, .3, 0), (-1.2, .85, 0)], 3), .2, b, 7, radii=[.5, .8, 1.1, 1.3, 1.25, .9, .3])
    for s in (-1, 1): m += cone(.13, .36, b, 4).at(.72, .62, .17 * s) + ball(1.0, .52, .22 * s, .05, P(INK), seg=6, rings=4)
    for x, z, k in ((.5, .17, 1), (.42, -.17, 1), (-.45, .17, -1), (-.5, -.17, -1)): m += tube(curve([(x, -.15, z), (x + .25 * k, -.5, z), (x + .6 * k, -.62, z)], 2), .085, P('#5b2d22'), 5)
    return m + saddle(TEAL).at(0, .2, 0)
def whale():
    b = P('#4d86b8'); m = ball(0, 0, 0, .95, b, .55, .55, 12, 8) + ball(.12, -.14, 0, .86, P(CREAM), .48, .5, 12, 8) + tube(curve([(-.75, .05, 0), (-1.15, .25, 0), (-1.25, .65, 0)], 3), .2, b, 7, radii=[1.6, 1.4, 1.2, 1., .8, .7, .5])
    for s in (-1, 1): m += ball(-1.25, .72, .24 * s, .26, b, .07, .2, 7, 4) + ball(.62, .1, .41 * s, .06, P(INK), seg=6, rings=4) + ball(.1, -.25, .6 * s, .32, b, .06, .16, 7, 4)
    return m + saddle(GOLD).at(-.05, .38, 0) + tube([(.45, .5, 0), (.45, .75, 0)], .04, P(SKY), 4) + ball(.45, .85, 0, .16, cloud('#dff4ff'), .1, seg=7, rings=4)
def carousel_ride():
    kinds = [snail, hare, duck, fox, whale]; m = Mesh(); LOW[0] = .62
    for i in range(8):
        a = 45 * i; r = 5.1; h_ = .8 + .2 * (i % 2); an = (kinds[i % 5]() if i < 5 else kinds[(i * 2 + 1) % 5]()).at(0, h_, r) + tube([(0, .01, r), (0, 5.12, r)], .055, brass().stripes(P(CREAM), 3, axis='v'), 6); m += an.rot('y', a)
    LOW[0] = .86; return m
def carousel_top():
    """Canopy; rim at y 5, drum radius 1.6 comes up to 5."""
    n = 20; g = P(RED); w = P(CREAM); R_ = 8.1; m = Mesh(); prof = [(0.35, 8.4), (2.2, 7.35), (5.2, 6.3), (R_, 5.55)]
    for i in range(n): m += lathe(prof, g if i % 2 else w, 1, arc=360 / n, phase=360 * i / n, crease=80)
    m += lathe([(R_ + .05, 5.6), (R_ + .05, 4.75)], P(TEAL), n, phase=0) + lathe([(R_ - .1, 5.55), (0, 6.6)], P('#e9b04a').stripes(P(CREAM), 10), n, phase=0).flip() + lathe([(R_ - .1, 4.75), (R_ - .1, 5.55)], P(GOLD), n, phase=0) if False else lathe([(R_ + .06, 5.6), (R_ + .06, 4.8)], P(TEAL), n, phase=0) + lathe([(R_ - .12, 4.8), (R_ - .12, 5.5), (1.7, 5.75)], [P(GOLD), P('#f0d9a4')], n, phase=0) + lathe([(R_ + .06, 4.8), (R_ - .12, 4.8)], P(GOLD), n, phase=0)
    for i in range(n):
        a = 360 * (i + .5) / n; d = extrude(unary_union([rect(-1.15, 0, 1.15, .32), ell(0, 0, 1.0, .62, 4)]), .12, P(GOLD if i % 2 else RED), bevel=.04); m += d.at(0, 4.82, R_ * cos(pi / n) + .05).rot('y', a); m += dot((0, 5.35, R_ * cos(pi / n) + .14), .12).rot('y', a); m += box(.5, .62, .06, porcelain('#cfe9ee'), 0).at(0, 4.92, R_ * cos(pi / n) + .06).rot('y', a + 180 / n) if False else Mesh()
        m += dot((0, 4.85, R_ - .1), .1).rot('y', 360 * i / n)
    m += cylinder(1.25, .8, P(GOLD), 12).at(0, 4.92, 0)
    m += lathe([(0, 10.2), (.28, 9.9), (.18, 9.3), (.42, 8.9), (.42, 8.4)], gold(), 10); m += flag(1.5, .8, P(TEAL)).at(.05, 10.0, 0)
    return m

# ---------------------------------------------------------------- big top roof: two masts at (0, 0, +-5), eaves 13.7 out. Origin on the ground in the middle.
def tent_roof():
    n = 32; ez = .5; m = Mesh(); red, cream = fabric('#c9302c', edge=0, ao=0), fabric('#f3ead6', edge=0, ao=0); peak = 17.2; eave = 4.55
    def at(a, t): # t 0 mast .. 1 eave. Fans round both masts, a sagging saddle of four gores on either side between them
        c, s = cos(a), sin(a); dev = math.degrees(math.asin(max(-1, min(1, s)))); f = max(-1, min(1, dev / 33.75)); pz = 5. * f; w = 1 - abs(f); ix, iz = (.5 * c if w <= 0 else .02 * (1 if c > 0 else -1)), pz + (.5 * s if w <= 0 else 0)
        k = t; h_ = peak + (eave - peak) * (1 - (1 - k) ** 1.75); return (ix + (14.35 * c - ix) * k, h_ - 1.7 * (1 - f * f) * (1 - k) ** 2, iz + (14.35 * s - iz) * k)
    T_ = [0, .12, .28, .5, .75, 1]
    for i in range(n):
        a0, a1 = tau * i / n, tau * (i + 1) / n; g = [[at(a1, t), at(a0, t)] for t in T_]; mat = red if i % 2 else cream; q = surf(g, mat, 1); q = q if q.f[-1].normal()[1] > 0 else q.flip(); m += q; m += q.map(lambda p: np.column_stack([p[:, 0] * (1 - .1 / np.maximum(.3, np.abs(p[:, 0]))), p[:, 1] - .12, p[:, 2]])).flip()
        c = (a0 + a1) / 2; x0, x1 = np.array(at(a0, 1)), np.array(at(a1, 1)); w = np.linalg.norm(x1 - x0); v = extrude(unary_union([rect(-w / 2, -.1, w / 2, .1), ell(0, -.1, w / 2, .75, 4).intersection(rect(-9, -2, 9, 0))]), .08, P(GOLD) if i % 2 else P(TEAL)); mid = (x0 + x1) / 2; m += v.rot('y', 90 - math.degrees(c)).at(*mid) ; m += dot((x0[0], x0[1] + .05, x0[2]), .13)
    for z in (-5, 5): m += lathe([(0, 1.3), (.3, 1.0), (.62, .3), (.62, -.3)], P(GOLD), 10).at(0, peak - .1, z) + disc(.6, P(GOLD), 10, up=False).at(0, peak - .38, z); m += cylinder(.08, 3.4, P(CREAM), 6).at(0, peak, z) + flag(2.4, 1.3, P(RED if z > 0 else TEAL).stripes(P(CREAM), 5, axis='v')).at(.06, peak + 1.9, z)
    for i in range(16): m += cylinder(.13, .62, P(GOLD), 6).at(0, 4.01, 12.5).rot('y', 11.25 + 22.5 * i)      # short poles on the ring wall
    m += cord((0, peak + .3, -5), (0, peak + .3, 5), .8, P(CREAM), .04, 10, 4) + dots(sag((0, peak + .2, -5), (0, peak + .2, 5), .8, 12)[1:-1], .13)
    return m

# ---------------------------------------------------------------- balloon. Origin at the basket's middle on the ground.
# ---------------------------------------------------------------- coaster
def coaster_path():
    import importlib.util; s = importlib.util.spec_from_file_location('ride_track', ROOT + '/tools/assets/map_ride_track.py'); t = importlib.util.module_from_spec(s); s.loader.exec_module(t); return t
def track(p, R, U, o):
    """The whole closed track in one piece, relative to o."""
    m = Mesh(); I = range(len(p)); q = lambda k, a, b: tuple(p[k] + R[k] * a + U[k] * b - o)
    for a in (-.6, .6): m += tube([q(k, a, 0) for k in I], .1, P('#e4483a'), 4, closed=True, up=(0, 1, 0))
    m += sweep([(-.17, -.2), (.17, -.2), (.17, .2), (-.17, .2)], [q(k, 0, -.42) for k in I], P(CREAM), closed=True, up=(0, 1, 0)); w = wood('#8a5a34')
    for k in I: m += sweep([(-.09, -.07), (.09, -.07), (.09, .07), (-.09, .07)], [np.array(q(k, -.78, -.16)), np.array(q(k, .78, -.16))], w, up=tuple(U[k]))
    return m
def bents(T_, o_all):
    """Trestles from the sea bed to the track, two splayed legs with cross braces."""
    m = Mesh(); w = P(CREAM); q = lambda a: [(-a, -a), (a, -a), (a, a), (-a, a)]
    for (x, z, top, rx, rz, foot) in T_:
        r = np.array([rx, 0, rz]); c = np.array([x, 0, z]); n = max(1, round((top - foot) / 5)); sp = 1.05 + .07 * (top - foot); P_ = lambda s, t: c + r * s * (sp + (1.05 - sp) * t) + V(0, foot + (top - foot) * t, 0)
        m += sweep(q(.16), [c - r * 1.4 + V(0, top, 0), c + r * 1.4 + V(0, top, 0)], w, up=(0, 1, 0))
        for s in (-1, 1): m += tube([P_(s, .02), P_(s, .995)], .19, w, 4) + box(.7, .5, .7, stone('#8a8478'), .05).at(*P_(s, 0))
        for k in range(n):
            a, b = k / n, (k + 1) / n; m += tube([P_(-1, a + .05), P_(1, b)], .07, w, 4)
            if k: m += tube([P_(-1, a), P_(1, a)], .08, w, 4)
    return m.at(*[-v for v in o_all])
def car(col, nose=False):
    """Travels to +x. 2.3 long, wheels on the rail at y 0."""
    side = [(-1.05, .15), (.95, .15), (1.12, .5), (.95, .72), (.5, .78), (.3, .5), (-.55, .5), (-.75, 1.25), (-1.05, 1.3)]; b = sum((extrude(side, .1, P(col), P(GOLD), bevel=.02).at(0, 0, z) for z in (-.7, .6)), Mesh()) + box(2.0, .12, 1.2, wood(), 0).at(-.05, .15, 0) + box(.14, 1.1, 1.2, P(col)).at(-.97, .2, 0) + box(.2, .55, 1.2, P(col), .04).at(.88, .2, 0)
    for x in (-.35,): b += box(.62, .22, 1.15, leather('#7a2f2a'), .05).at(x - .1, .27, 0) + box(.18, .62, 1.15, leather('#7a2f2a'), .05).at(x - .42, .4, 0)
    b += tube([(.46, .66, -.65), (.2, .95, -.5), (.2, .95, .5), (.46, .66, .65)], .05, brass(), 5) + sum((cylinder(.17, .12, iron(), 8).rot('x', 90).at(x, .1, z) for x in (-.7, .7) for z in (-.68, .56)), Mesh())
    if nose: # a beetle that enjoys its job
        b += ball(1.25, .55, 0, .72, P(col), .55, .68, 12, 8); b += ball(1.95, .5, 0, .13, plastic(INK), seg=6, rings=4)
        for z in (-.3, .3): b += ball(1.6, .95, z, .22, porcelain('#fffaf0'), seg=8, rings=6) + ball(1.76, 1.0, z, .1, P(INK), seg=6, rings=4) + tube(curve([(1.4, 1.05, z), (1.55, 1.5, z * 1.4), (1.8, 1.6, z * 1.8)], 2), .035, P(INK), 4) + dot((1.82, 1.62, z * 1.8), .08)
    return b
def train(): return (car(RED, True).at(3.75, 0, 0) + sum((car(c).at(1.25 - 2.5 * i, 0, 0) for i, c in enumerate((GOLD, TEAL, RED))), Mesh()) + sum((box(.4, .08, .2, iron()).at(2.45 - 2.5 * i, .22, 0) for i in range(3)), Mesh())).solid((-4.8, .1, -.7, 5.6, .75, .7))

# ---------------------------------------------------------------- supporting pieces
def awning(col, w):
    """w wide, hangs on a wall at y 0, reaches 1.5 out, 1 down; an iron stay every five blocks."""
    a, b = fabric(col), fabric(CREAM); m = Mesh(); pr = [(0, 0), (.55, -.12), (1.1, -.36), (1.5, -.72)]
    for i in range(w * 2):
        x = -w / 2 + i * .5; mt = b if i % 2 else a; q = surf([[(x, y, z), (x + .5, y, z)] for z, y in pr], mt, 1); q = q if q.f[0].normal()[1] > 0 else q.flip(); m += q + q.at(0, -.03, 0).flip() + extrude(unary_union([rect(x, -.86, x + .5, -.7), ell(x + .25, -.86, .25, .14, 3).intersection(rect(-99, -2, 99, -.86))]), .05, mt).at(0, 0, 1.47)
    X = lambda x: min(max(x, .06 - w / 2), w / 2 - .06); return m + sum((tube([(X(x), -.95, .04), (X(x), -.7, 1.44)], .035, iron(), 4) for x in np.arange(-w / 2, w / 2 + .1, 5)), Mesh())
def parasol(col):
    m = cylinder(.06, 3.6, P(CREAM), 6)
    for i in range(12): m += lathe([(0, 3.9), (.9, 3.62), (1.75, 3.15)], P(col) if i % 2 else P(CREAM), 1, arc=30, phase=30 * i, crease=80) + lathe([(1.75, 3.15), (1.77, 2.95)], P(CREAM) if i % 2 else P(col), 1, arc=30, phase=30 * i)
    return m + lathe([(1.72, 3.12), (0, 3.6)], P('#c9b48c'), 12, phase=0) + ball(0, 3.95, 0, .1, brass(), seg=6, rings=4)
def cannon():
    """Clown cannon, aims up along +z. 3.4 long."""
    b = lathe([(.0, 3.1), (.36, 3.1), (.42, 3.3), (.62, 3.3), (.62, 3.0), (.5, 2.9), (.62, .7), (.5, .1), (0, -.05)], [P(INK), P(INK), P(GOLD), P(GOLD), P(GOLD), P(RED).stripes(P(CREAM), 9, axis='v'), P(RED), P(GOLD)], 12).rot('x', 52).at(0, 1.0, -1.0); m = b
    for s in (-1, 1): m += (torus(.78, .11, P(TEAL), 14, 5).rot('x', 90) + sum((box(.09, 1.5, .09 + .014 * i, P(GOLD)).at(0, -.75, 0).rot('z', 45 * i) for i in range(4)), Mesh()) + extrude(ell(0, 0, .2, .2, 3), .2, P(RED)).at(0, 0, -.1)).rot('y', 90).at(.85 * s, .88, -.1)
    m += tube(curve([(0, .98, -1.02), (.05, .7, -1.4), (.2, .35, -1.75), (.1, .5, -2.1)], 3), .05, rope(), 5) + dot((.1, .55, -2.1), .1, neon('#ffa53a')) + box(1.5, .18, .3, wood()).at(0, .8, -.1)
    return m.solid((-.95, 0, -1.4, .95, 1.6, .9), (-.6, 1.3, .3, .6, 2.9, 1.6))
def rowboat(col):
    def f(t, s): k = sin(t * pi) ** .55; w = .72 * k; a = (s - .5) * pi; return (w * sin(a), .75 - .68 * cos(a) * (.35 + .65 * k) + .18 * (2 * t - 1) ** 2, (t - .5) * 3.4)
    g = [[f(t, s) for s in np.linspace(0, 1, 7)] for t in np.linspace(0, 1, 9)]; h_ = surf(g, P(col).band(P(CREAM), .56, .7), 1); h_ = h_ if h_.f[20].normal()[1] < 0 else h_.flip(); m = h_ + h_.scale(.94, .97, .97, False).at(0, .04, 0).flip().paint(wood('#a9814e', plank=4))
    for z in (-.7, .5): m += box(1.25, .07, .28, wood()).at(0, .52, z)
    return (m + sum((tube([(.2 * s, .6, .9), (.3 * s, .66, -1.1)], .035, wood('#d2ac72'), 4) for s in (-1, 1)), Mesh())).solid((-.65, 0, -1.4, .65, .6, 1.4))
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
def lighthouse():
    m = lathe([(2.0, 11.0), (2.3, 11.0), (2.3, 10.6), (1.9, 10.4), (3.0, 0)], [P(INK), P(INK), P(INK), P(CREAM).stripes(P(RED), 32, axis='v')], 12) + lathe([(1.2, 13.0), (1.2, 11.0)], bulb('#fff0b0'), 8) + lathe([(0, 14.6), (1.6, 13.0), (1.2, 13.0)], P(RED), 10); m += ball(0, -.6, 0, 7.5, stone('#8a8478'), 2.0, 5.0, 10, 5) + ball(5, -.8, 1, 4, stone('#7c776d'), 1.6, 3.0, 8, 4); return m + box(3, 2.4, 2.4, plaster(), .05).at(4, .6, 0) + extrude([(-1.8, 0), (0, 1.4), (1.8, 0)], 2.8, P(RED)).at(4, 3.0, -1.4)
def sailboat(col): return rowboat(TEAL).scale(1.6, 1.4, 1.8) + tube([(0, .8, .3), (0, 7.0, .3)], .08, wood(), 5) + sheet(lambda s, t: (.35 * sin(s * pi) * (1 - t * .5), 6.7 - 5.0 * t, .2 - s * 3.0 * (t + .04) - .05), 5, 5, fabric(col)) + sheet(lambda s, t: (.25 * sin(s * pi), 5.9 - 4.2 * t, .45 + s * 2.1 * (t + .05)), 4, 4, fabric(CREAM))
def cloudbank(): return sum((ball(x, y, z, r, cloud('#f6c3a0').glow(), r * .5, r * .6, 8, 5) for x, y, z, r in ((0, 0, 0, 7), (8, -.8, 1, 5), (-8, -1, 0, 5.4), (15, -1.6, 0, 3.4), (-15, -1.8, 1, 3.6), (3, 2.4, -1, 4.4))), Mesh())

KERB = .66                       # a step climbs .6, a hider's eye is at .8: nobody walks over it, everybody looks over it
def kerb(beach):
    """One plain beam along every edge above the sea, a hand's breadth inside its face. Relative to the middle of the map."""
    sys.path[:0] = [ROOT + '/tools/assets', ROOT + '/tools/preview']; import map_ride as A
    deck, sand = A.shore_cells(); cells = lambda s: unary_union([rect(x, z, x + 1, z + 1) for x, z in s]); land = cells(deck | sand); own = cells(sand if beach else deck)
    sea = rect(-9, 7, 120, 120).difference(land); strip = own.intersection(sea.buffer(.49, join_style=2)).difference(sea.buffer(.05, join_style=2)).intersection(own.buffer(-.05, join_style=2)).intersection(rect(0, 7.02, 99, 99))
    xs, zs = (sorted({round(v, 4) for g in (strip.geoms if hasattr(strip, 'geoms') else [strip]) for ring in [g.exterior, *g.interiors] for v in np.array(ring.coords)[:, k]}) for k in (0, 1)); inn = {(i, j) for i in range(len(xs) - 1) for j in range(len(zs) - 1) if strip.contains(Point((xs[i] + xs[i + 1]) / 2, (zs[j] + zs[j + 1]) / 2))}; m = Mesh(); boxes = []
    while inn: # largest beams first
        best = None
        for i, j in inn:
            a = i
            while (a + 1, j) in inn: a += 1
            b = j
            while (i, b + 1) in inn: b += 1
            for q in ((xs[a + 1] - xs[i], i, j, a, j), (zs[b + 1] - zs[j], i, j, i, b)):
                if best is None or q[0] > best[0] + 1e-6: best = q
        _, i, j, a, b = best; inn -= {(u, v) for u in range(i, a + 1) for v in range(j, b + 1)}; boxes.append((xs[i], zs[j], xs[a + 1], zs[b + 1]))
    grain, along = Block('stripped_dark_oak_log'), Block('stripped_dark_oak_log', turn=True)
    for x0, z0, x1, z1 in boxes:
        lx = x1 - x0 >= z1 - z0; n = max(1, round(max(x1 - x0, z1 - z0) / 12)); w, d = (x1 - x0) / (n if lx else 1), (z1 - z0) / (1 if lx else n)
        for k in range(n): m += box(w, KERB, d, along, top=along if lx else grain, at=(x0 + w / 2 + (k * w if lx else 0) - 48, 0, z0 + d / 2 + (0 if lx else k * d) - 48))
        m.solid((x0 - 48, 0, z0 - 48, x1 - 48, KERB, z1 - 48))
    return m
def horizon():
    """Sunset clouds, stored at a quarter of their size round the middle of the map."""
    return sum((cloudbank().scale(k / 4, k / 4, k / 4, False).yaw(w).at((x - 48) / 4, y / 4, (z - 48) / 4) for x, y, z, w, k in ((-104, 24, 20, -90, 1.2), (-86, 40, 150, -45, 1.), (110, 34, 190, 0, 1.2), (-112, 47, 92, -80, .8))), Mesh()).paint(cloud('#f6c3a0', rough=.05).glow())
def deckchair(col):
    """Striped canvas chair, front towards +z."""
    w = wood('#c99a5c'); m = Mesh()
    for x in (-.36, .36): m += tube([(x, .05, .55), (x, 1.15, -.5)], .035, w, 4) + tube([(x * .9, .05, -.45), (x * .9, .62, .3)], .035, w, 4)
    m += box(.8, .06, .06, w).at(0, 1.1, -.48) + box(.72, .06, .06, w).at(0, .58, .28)
    m.solid((-.4, 0, -.4, .4, .6, .32), (-.4, .6, -.52, .4, 1.14, -.12)); return m + sheet(lambda a, t: ((a - .5) * .64, 1.12 - .56 * t - .34 * sin(t * pi), -.46 + .74 * t), 2, 5, fabric(col).stripes(fabric(CREAM), 2))
def coaster():
    """The track and the trestles in three pieces; each piece knows where it stands."""
    t = coaster_path(); p, R, U = t.path(); o = np.round(p.mean(0)); out = dict(track=(track(p, R, U, o), o)); spots = t.bents()
    for j in range(3): l = spots[len(spots) * j // 3:len(spots) * (j + 1) // 3]; o = np.round([l[len(l) // 2][0], 9, l[len(l) // 2][1]]); out['timber_%d' % j] = (bents(l, o), o)
    return out

HERO = dict(kerb=(lambda: kerb(False), 'kerb', 900), kerb_beach=(lambda: kerb(True), 'kerb', 900), face=(face, 'face', 3000), wheel=(wheel, 'wheel', 3000), legs=(legs, 'wheel', 1500), gondola_red=(lambda: gondola(RED), 'gondola', 600), gondola_teal=(lambda: gondola(TEAL), 'gondola', 600), gondola_gold=(lambda: gondola(GOLD), 'gondola', 600), carousel_ride=(carousel_ride, 'carousel', 3000), carousel_top=(carousel_top, 'carousel_top', 2000),
            tent_roof=(tent_roof, 'tent', 2500), train=(train, 'train', 1500), title=(title, 'title', 3000), awning=(lambda: awning(RED, 26), 'cloth', 1300), parasol_red=(lambda: parasol(RED), 'cloth', 300), parasol_teal=(lambda: parasol(TEAL), 'cloth', 300), deckchair_red=(lambda: deckchair(RED), 'cloth', 200), deckchair_teal=(lambda: deckchair(TEAL), 'cloth', 200),
            cannon=(cannon, 'props', 700), rowboat_red=(lambda: rowboat(RED), 'props', 400), rowboat_teal=(lambda: rowboat(TEAL), 'props', 400), lighthouse=(lighthouse, 'far', 500), sailboat=(lambda: sailboat(ORANGE), 'far', 500), horizon=(horizon, 'sky', 2000))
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
        if not want or sh in sheets: k.add(n, f(), PROPS.get(n), sheet=sh, budget=bud, ground=n.startswith(('face', 'legs', 'train', 'cannon', 'rowboat', 'deckchair', 'parasol')))
    if not want or 'track' in want:
        c = coaster(); [k.add(n, m, sheet='track' if n[1] == 'r' else 'timber', budget=3400, ground=False) for n, (m, o) in c.items()]; json.dump({n: [float(v) for v in o] for n, (m, o) in c.items()}, open(ROOT + '/tools/assets/map_ride_pieces.json', 'w'))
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
