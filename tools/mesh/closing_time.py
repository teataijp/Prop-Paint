#!/usr/bin/env python3
"""Scenery meshes of Closing Time. closing_time.py [name ...] writes all (names only limit what is rebuilt when testing with --only)."""
import math, os, sys; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
from mats import *
C, S = lambda d: math.cos(math.radians(d)), lambda d: math.sin(math.radians(d))
TEAL, RED, GOLD, CREAM, INK, PINK = '#2f8f86', '#d23b3b', '#e0a62e', '#f2e9d2', '#2a2733', '#ef9fb8'

_sphere, _tube = sphere, tube
def sphere(r, mat, seg=12, rings=8, ry=None): return _sphere(r, mat, seg, rings, ry).at(0, r if ry is None else ry, 0) # stands on y = 0
def tube(path, r, mat, seg=6, closed=False, radii=None): return _tube(path, r, mat, seg, closed, radii=None if radii is None else [q / r for q in radii]) # radii in blocks

# ---- Gerald, the balloon giraffe ----
def balloon(a, b, r, mat, seg=12, bend=(0, 0, 0), tip=.22):
    a, b = V(*a), V(*b); n = 9; k = [tip, .66, .88, .98, 1, 1, .98, .88, .66, tip]; t = [0, .035, .1, .22, .4, .6, .78, .9, .965, 1]
    return tube([a + (b - a) * s + V(*bend) * 4 * s * (1 - s) for s in t], r, mat, seg, radii=[r * x for x in k])
def gerald():
    skin = plastic('#f2b632', edge=.5); spot = plastic('#c9672a', edge=.5); m = skin.on(lambda c: vn3(c, 1.05, 11) > .6, spot); tie = plastic(RED)
    o = Mesh(); hip, chest = (0, 6.1, -1.7), (0, 6.5, 1.75)
    o += balloon(hip, chest, 1.25, m, 14, (0, .25, 0))
    for x, z, k in ((-.95, 1.9, .25), (.95, 1.9, .25), (-.95, -1.8, -.3), (.95, -1.8, -.3)):
        o += balloon((x * .75, 5.9, z), (x * 1.15, 2.95, z + k), .62, m, 10) + balloon((x * 1.15, 2.95, z + k), (x * 1.25, .38, z + k * .3), .55, m, 10)
        o += sphere(.27, m, 8, 6).at(x * 1.15, 2.95 - .27, z + k) + sphere(.42, tie, 10, 6, ry=.3).at(x * 1.25, 0, z + k * .3)
    for x in (-.5, .5): o += sphere(.55, m, 10, 8).at(x, 5.95, 1.75) + sphere(.5, m, 10, 8).at(x, 5.6, -1.9)
    # neck in three balloons, a little proud
    n = [(0, 6.9, 2.0), (0, 10.4, 2.75), (0, 13.7, 2.95), (0, 16.6, 2.6)]
    for i, r in enumerate((.86, .74, .66)): o += balloon(n[i], n[i + 1], r, m, 12, (0, 0, .18))
    for p in n[1:3]: o += sphere(.36, m, 8, 6).at(p[0] - .3, p[1] - .36, p[2]) + sphere(.36, m, 8, 6).at(p[0] + .3, p[1] - .36, p[2])
    # head: muzzle, cheeks, ears, horns, eyes
    o += balloon((0, 16.75, 2.1), (0, 16.35, 4.55), .66, m, 12, (0, .12, 0)) + sphere(.5, spot, 12, 8, ry=.42).at(0, 15.98, 4.55)
    for x in (-1, 1):
        o += balloon((x * .3, 17.1, 2.3), (x * 1.75, 17.45, 1.95), .34, m, 8) + balloon((x * .28, 17.2, 2.7), (x * .5, 18.35, 2.5), .19, m, 8) + sphere(.27, tie, 8, 6).at(x * .52, 18.2, 2.48)
        o += sphere(.2, plastic(INK, edge=0), 8, 6).at(x * .6, 16.75, 3.35) + sphere(.07, bulb('#ffffff'), 6, 4).at(x * .72, 16.95, 3.47) + sphere(.07, plastic(INK), 6, 4).at(x * .2, 16.38, 4.98)
    o += balloon((0, 6.6, -2.6), (0, 4.6, -3.35), .2, m, 8) + sphere(.32, tie, 8, 6).at(0, 4.2, -3.4)
    # bow round the neck, price tag
    for x in (-1, 1): o += cone(.55, 1.05, tie, 8).rot('z', 90 * x).at(x * .95, 8.6, 3.25)
    o += sphere(.32, tie, 8, 6).at(0, 8.3, 3.4)
    return o.smooth()

# ---- escalator: one quarter turn, eight up, centre of the atrium at the origin, from 80 degrees (south) to 10 degrees (east) ----
R0, R1, RISE, N = 6.2, 9.0, 8., 16
def pt(r, a, y): return (r * C(a), y, r * S(a))
def escalator():
    tread = metal('#6b7280', edge=.6).on(lambda c: c.v % 2 == 0, metal('#474c58')); edge = painted('#e8b83a'); side = painted(TEAL); trim = brass(); under = plaster('#efe5cf')
    A = lambda i: 80 - 70 * i / N; o = Mesh()
    H = lambda a: 0 if a >= 80 else RISE if a <= 10 else (80 - a) / 70 * RISE
    for i in range(N): # tread i has height (i+1)/2 and spans one step
        a, b, y = A(i), A(i + 1), (i + 1) * .5; r0, r1 = R0 + .16, R1 - .16; m = (r0 + r1) / 2
        for u, v in ((r0, m), (m, r1)): o += quad([pt(v, a, y), pt(v, b, y), pt(u, b, y), pt(u, a, y)], tread); o += quad([pt(v, a, y - .5), pt(v, a, y), pt(u, a, y), pt(u, a, y - .5)], tread)
        k = .9; o += quad([pt(r1, a, y + .004), pt(r1, a - k, y + .004), pt(r0, a - k * 1.2, y + .004), pt(r0, a, y + .004)], edge)
    for i in range(3): a, b = 90 - i * 10 / 3, 90 - (i + 1) * 10 / 3; o += quad([pt(R1, a, .006), pt(R1, b, .006), pt(R0, b, .006), pt(R0, a, .006)], tread) + quad([pt(R0, a, -.45), pt(R0, b, -.45), pt(R1, b, -.45), pt(R1, a, -.45)], under) # landing plates, the lower one lies in the ground floor
    for i in range(3): a, b = 10 - i * 10 / 3, 10 - (i + 1) * 10 / 3; o += quad([pt(R1, a, 8), pt(R1, b, 8), pt(R0, b, 8), pt(R0, a, 8)], tread) + quad([pt(R0, a, 7.55), pt(R0, b, 7.55), pt(R1, b, 7.55), pt(R1, a, 7.55)], under)
    pa = [90 - 10 * i / 2 for i in range(2)] + [80 - 70 * i / 14 for i in range(15)] + [5, 0]
    # soffit and side skirts
    lo = lambda a: max(0, H(a) - .62)
    for a, b in zip(pa, pa[1:]):
        if H(b) > .62: o += quad([pt(R0, a, lo(a)), pt(R0, b, lo(b)), pt(R1, b, lo(b)), pt(R1, a, lo(a))], under)
        for r, s in ((R0, 0), (R0 + .16, 1), (R1 - .16, 0), (R1, 1)): # inner and outer faces of both skirts
            if r > 8 and (b < 9.99 or a > 80.01): continue
            q = [pt(r, a, lo(a)), pt(r, a, H(a) + .62), pt(r, b, H(b) + .62), pt(r, b, lo(b))]; o += quad(q[::-1] if s else q, side)
        for r in (R0, R1 - .16):
            if r > 8 and (b < 9.99 or a > 80.01): continue
            o += quad([pt(r + .16, a, H(a) + .62), pt(r + .16, b, H(b) + .62), pt(r, b, H(b) + .62), pt(r, a, H(a) + .62)], trim)
    # glass, handrail, end posts
    gl = glass('#bfe9ea', .26); rail = plastic('#b3262e', edge=.6)
    for r, end, top in ((R0 + .08, 0, 90), (R1 - .08, 10, 80)):
        q = [a for a in pa if end <= a <= top]
        for a, b in zip(q, q[1:]): f = [pt(r, a, H(a) + .62), pt(r, a, H(a) + 1.28), pt(r, b, H(b) + 1.28), pt(r, b, H(b) + .62)]; o += quad(f, gl) + quad(f[::-1], gl)
        path = [pt(r, top, .5), pt(r, top + 1.5, .9)] + [pt(r, a, H(a) + 1.32) for a in q] + ([pt(r, end - 1.5, H(end) + .9), pt(r, end - .4, H(end) + .5)] if end else []); o += tube(path, .085, rail, 6)
    # glowing strip along the outer skirt, the line one follows with the eye through the hall
    o += tube([pt(R1 + .03, a, H(a) + .28) for a in pa if 10 <= a <= 80], .06, neon('#ffd46b'), 4)
    return o
def escalator_boxes(cell=.4):
    """The way as boxes: small cells in steps of an eighth, so neighbours differ by less than a stride (.6) and bodies of every size glide up and down. Merged along x."""
    out, rows = [], {}
    n = int(R1 / cell) + 1
    for j in range(n):
        for i in range(n):
            x, z = (i + .5) * cell, (j + .5) * cell; r = math.hypot(x, z); a = math.degrees(math.atan2(z, x))
            if not R0 - .05 < r < R1 + .05: continue
            y = .01 if a > 80 else 8 if a < 10 else max(.125, math.floor((80 - a) / 70 * RISE * 8 + 1) / 8)
            if y: rows.setdefault(j, []).append((i, y))
    flat = []
    for j, l in rows.items():
        l.sort(); s = l[0][0]
        for k, (i, y) in enumerate(l):
            if k + 1 == len(l) or l[k + 1] != (i + 1, y): flat.append([s, j, i + 1, j + 1, y]); s = l[k + 1][0] if k + 1 < len(l) else 0
    for f in list(flat): # merge rows with the same span
        for g in flat:
            if g is not f and f in flat and g[0] == f[0] and g[2] == f[2] and g[4] == f[4] and g[3] == f[1]: g[3] = f[3]; flat.remove(f); break
    out = [(x0 * cell, y - 1 if y > 1 else -.45, z0 * cell, x1 * cell, 0 if y == .01 else y, z1 * cell) for x0, z0, x1, z1, y in flat]
    for r, end in ((R0 + .08, 0), (R1 - .08, 11)): # balustrades
        a = 88 if r < 8 else 79
        while a > end: h = 0 if a >= 80 else min(8, (80 - a) / 70 * 8); x, _, z = pt(r, a, 0); out.append((x - .14, h + .2, z - .14, x + .14, h + 1.35, z + .14)); a -= 3.4
    return out

# ---- perfume bottle clock ----
def bottle():
    g = glass('#f4a6c4', .42); o = Mesh(); prof = [(0, 3.1), (.42, 3.1), (.42, 2.85), (1.25, 2.45), (1.5, 1.6), (1.35, .55), (1.0, 0), (0, 0)]
    o += lathe(prof, g, 12) + lathe([(0, 1.9), (1.2, 1.9), (1.36, 1.55), (1.22, .6), (.9, .12), (0, .12)], glass('#e8588f', .55), 12)
    o += cylinder(.5, .3, gold(), 12, bevel=.05).at(0, 3.05, 0) + sphere(.62, gold(), 12, 8).at(0, 3.3, 0) + sphere(.2, plastic(RED), 8, 6).at(0, 4.45, 0)
    face = porcelain('#fff6e0'); d = cylinder(.98, .1, gold(), 20).rot('x', 90).at(0, 1.35, 1.36) + cylinder(.86, .05, face, 20).rot('x', 90).at(0, 1.35, 1.46)
    for i in range(12): d += box(.06 if i % 3 else .12, .16, .03, painted(INK)).at(0, .62, 0).rot('z', -30 * i).at(0, 1.35, 1.52)
    d += box(.09, .5, .03, painted(INK)).rot('z', 34).at(0, 1.35, 1.54) + box(.06, .68, .03, painted(RED)).rot('z', -52).at(0, 1.35, 1.56) + sphere(.08, gold(), 6, 4).at(0, 1.27, 1.56)
    return o + d + d.yaw(180)
def bottle_stand():
    v = velvet('#a51f3f'); return cylinder(1.62, .16, gold(), 16, bevel=.04) + cylinder(1.45, .62, v, 16).at(0, .16, 0) + cylinder(1.6, .14, gold(), 16, bevel=.04).at(0, .78, 0) + (sphere(.09, bulb(), 6, 4).at(0, .42, 1.46)).radial(12)

# ---- patchwork rabbit ----
def rabbit():
    base = plush('#e9b7a1'); pts = [plush('#e2705c'), plush('#6fb3a8').dots(plush(CREAM), 6, 1.3), plush('#f0c65a').stripes(plush('#e39a3c'), 3), plush('#8fa9d6').check(plush('#f2e9d2'), 4), plush('#c987b4')]
    body = base; sc = .9
    for k, p in enumerate(pts): body = body.on((lambda k: lambda c: (np.floor(c.x * sc + 20.35).astype(int) * 3 + np.floor(c.y * sc + 20.2).astype(int) * 2 + np.floor(c.z * sc + 20.4).astype(int)) % 7 == k)(k), p)
    st = plush('#7a4a3a'); body = body.on(lambda c: ((np.abs((c.x * sc + 20.35) % 1) < .05) | (np.abs((c.y * sc + 20.2) % 1) < .05)) & ((c.u + c.v) % 3 > 0), st)
    ball = lambda r, x, y, z, ry=None, mat=body, seg=14: sphere(r, mat, seg, 9, ry=ry).at(x, y, z)
    o = ball(1.75, 0, 0, -.1, 1.65) + ball(1.35, 0, 2.55, .1, 1.2) + ball(1.0, 0, .45, .85, 1.05, plush('#f6e6cf'))
    for x in (-1, 1):
        o += tube([(x * 1.0, .62, .3), (x * 1.35, .6, 1.4), (x * 1.4, .62, 2.35)], .6, body, 10, radii=[.62, .62, .5]) + sphere(.62, plush('#f6e6cf'), 10, 7, ry=.7).at(x * 1.42, 0, 2.5) + sphere(.2, plush(PINK), 8, 5, ry=.22).at(x * 1.42, .5, 3.02)
        o += tube([(x * 1.35, 2.45, .2), (x * 1.95, 1.75, .75), (x * 1.6, 1.15, 1.45)], .38, body, 8, radii=[.36, .42, .4])
        o += sweep([(-.42, 0), (-.3, .13), (.3, .13), (.42, 0), (.3, -.13), (-.3, -.13)], curve([(x * .55, 4.6, 0), (x * 1.0, 5.55, -.05), (x * 1.75, 5.5, .15), (x * 2.05, 4.35, .4), (x * 2.0, 3.55, .5)], 3), body, up=(0, 0, 1), scale=[.7] + [1] * 10 + [.9, .55]) if x > 0 else sweep([(-.42, 0), (-.3, .13), (.3, .13), (.42, 0), (.3, -.13), (-.3, -.13)], curve([(x * .5, 4.6, 0), (x * .75, 5.6, -.05), (x * .9, 6.4, -.1), (x * 1.0, 6.95, -.05)], 4), body, up=(0, 0, 1), scale=[.7] + [1.05] * 10 + [.8, .3])
        o += cylinder(.24, .07, plastic(INK), 10, bevel=.02).rot('x', 90).at(x * .5, 3.95, 1.26).rot('y', x * 4) + sphere(.42, plush('#f6e6cf'), 10, 7, ry=.32).at(x * .3, 3.05, 1.15)
    o += sphere(.17, plush('#c9405a'), 8, 5).at(0, 3.5, 1.5) + sphere(.42, plush('#f6e6cf'), 8, 6).at(0, .5, -1.85)
    # bow tie and the tag nobody may remove
    for x in (-1, 1): o += cone(.42, .8, fabric(RED), 8).scale(1, 1, .6).rot('z', 90 * x).at(x * .75, 2.62, 1.12)
    o += box(.28, .3, .24, fabric('#a32626'), .04).at(0, 2.47, 1.2) + box(.02, .5, .36, paper()).rot('x', 12).at(1.72, .35, -.9)
    return o.smooth()

# ---- sorting carousel ----
def carousel_frame():
    st = metal('#8d97a3'); hz = painted('#f0b429').on(lambda c: (c.u + c.v) // 4 % 2 == 0, painted(INK)); o = lathe([(4.75, .95), (4.75, 0)], hz, 28) + lathe([(4.55, .72), (4.55, .95), (4.75, .95)], st, 28) + lathe([(2.35, 0), (2.35, .95), (2.55, .95), (2.55, .72)], st, 24)
    return o
def ring_boxes(r0, r1, h, cell=.5):
    out = []; n = int(r1 / cell) + 1
    for j in range(-n, n):
        run = None
        for i in range(-n, n + 1):
            r = math.hypot((i + .5) * cell, (j + .5) * cell); ok = r0 < r < r1
            if ok and run is None: run = i
            if not ok and run is not None: out.append((run * cell, 0, j * cell, i * cell, h, (j + 1) * cell)); run = None
    return out
def carousel_belt():
    belt = plastic('#3b3e49', edge=0).on(lambda c: c.u % 8 == 0, plastic('#23252e', edge=0)); o = Mesh()
    for i in range(24): a, b = i * 15, i * 15 + 15; o += quad([pt(2.55, a, .74), pt(2.55, b, .74), pt(4.55, b, .74), pt(4.55, a, .74)], belt)
    cb = cardboard(); tape = cb.on(lambda c: (c.u % 12 > 4) & (c.u % 12 < 7), paper('#e9d7a8'))
    def case(col, w=.95, h=.6, d=.36): l = leather(col); return box(w, h, d, l, .05) + box(w + .02, .07, d + .02, brass()).at(0, h * .32, 0) + tube([(-.16, h, 0), (-.14, h + .12, 0), (.14, h + .12, 0), (.16, h, 0)], .03, leather(INK), 5)
    hat = cylinder(.42, .4, fabric('#c94f7c').stripes(fabric(CREAM), 3), 14, bevel=.03) + cylinder(.45, .1, fabric('#8d2f55'), 14).at(0, .38, 0)
    things = [box(.9, .7, .8, tape, .02), case('#8a4b2a'), box(.6, .5, .6, tape, .02) + box(.4, .3, .4, tape, .02).at(.04, .5, 0), case('#2f7f86'), hat, box(1.1, .45, .8, tape, .02), case('#a83232', .8, .7), box(.7, .9, .6, tape, .02), sphere(.42, plastic(RED).stripes(plastic(CREAM), 5), 12, 8), case('#c9973a')]
    for i, t in enumerate(things): o += t.yaw((i * 37) % 60 - 30).at(0, .75, 3.55).rot('y', i * 36 + (i * 53) % 11)
    return o

# ---- people of wax ----
def mannequin(pose, top, bottom, extra=None):
    sk = porcelain('#efe3d0'); j = brass(); o = cylinder(.42, .06, brass(), 14, bevel=.02) + tube([(0, .05, -.05), (0, .9, -.03)], .025, brass(), 5)
    hips, sh = .98, 1.52
    if bottom == 'skirt': o += lathe([(0, 1.12), (.17, 1.12), (.22, .98), (.42, .45), (.4, .43), (0, .5)], extra, 14)
    for x in (-1, 1): o += tube([(x * .1, hips, 0), (x * .12, .52, .03 * pose), (x * .12, .08, 0)], .09, sk if bottom == 'skirt' else bottom, 7, radii=[.105, .085, .055]) + sphere(.09, leather(INK), 7, 5, ry=.06).scale(1, 1, 1.6).at(x * .12, .06, .06)
    o += lathe([(0, 1.58), (.09, 1.56), (.21, 1.49), (.2, 1.3), (.15, 1.12), (.2, .96), (0, .92)], top, 12).scale(1, 1, .68) + cylinder(.05, .12, sk, 8).at(0, 1.54, 0) + sphere(.13, sk, 10, 8, ry=.17).at(0, 1.62, .01)
    arm = {0: [((-.22, 1.47, 0), (-.34, 1.2, .02), (-.27, .97, .13)), ((.22, 1.47, 0), (.42, 1.24, -.02), (.2, 1.06, .06))], 1: [((-.22, 1.47, 0), (-.46, 1.6, .05), (-.52, 1.88, .1)), ((.22, 1.47, 0), (.34, 1.2, 0), (.36, .94, .06))], 2: [((-.22, 1.47, 0), (-.33, 1.2, .1), (-.14, 1.16, .34)), ((.22, 1.47, 0), (.33, 1.2, .1), (.14, 1.16, .34))]}[pose]
    for a in arm: o += tube(a[:2], .055, top, 6, radii=[.065, .055]) + tube(a[1:], .055, top, 6, radii=[.057, .04]) + sphere(.05, sk, 6, 5).at(a[2][0], a[2][1] - .05, a[2][2])
    return o
def hat(col, band): return cylinder(.27, .03, fabric(col), 14) + cylinder(.15, .16, fabric(col), 12, r2=.13, bevel=.02).at(0, .03, 0) + cylinder(.155, .05, fabric(band), 12).at(0, .03, 0)

# ---- shop furniture ----
def trolley():
    w = metal('#b8c0ca', edge=.4); o = Mesh(); L = [(-.32, .42, -.5), (.32, .42, -.5), (.27, .5, .55), (-.27, .5, .55)]; T = [(-.4, 1.0, -.6), (.4, 1.0, -.6), (.33, .95, .68), (-.33, .95, .68)]
    net = metal('#c6ced8', edge=0, ao=1).copy(mode='cutout', alpha=lambda c: ((c.u % 3 == 0) | (c.v % 3 == 0)).astype(float))
    for i in range(4): a, b, c, d = L[i], L[(i + 1) % 4], T[(i + 1) % 4], T[i]; f = quad([a, b, c, d], net).dense(2); o += f + f.flip()
    f = quad(L[::-1], net).dense(2); o += f + f.flip() + tube(T, .025, w, 5, closed=True) + tube(L, .02, w, 4, closed=True)
    for x in (-1, 1): o += tube([(x * .4, 1.0, -.6), (x * .38, 1.12, -.78)], .022, w, 5) + tube([(x * .32, .42, -.5), (x * .34, .16, -.5), (x * .3, .16, .5), (x * .26, .5, .5)], .025, w, 5) + cylinder(.08, .05, plastic(INK), 8).rot('z', 90).at(x * .34 + .025, .08, -.48) + cylinder(.08, .05, plastic(INK), 8).rot('z', 90).at(x * .3 + .025, .08, .48)
    return o + tube([(-.4, 1.12, -.78), (.4, 1.12, -.78)], .04, plastic('#7fbf3f'), 6)
def till():
    b = painted(TEAL); o = box(.7, .3, .6, b, .04) + extrude([(-.3, 0), (.3, 0), (.3, .16), (-.3, .42)], .6, painted('#3fa79b')).at(0, .3, -.3).rot('y', -90)
    for i in range(3):
        for j in range(4): o += cylinder(.045, .05, plastic([CREAM, CREAM, RED][i]), 6).at(-.2 + j * .13, .44 - .0 + i * .075, .18 - i * .16)
    return o + box(.5, .2, .1, brass(), .03).at(0, .72, -.2) + letters('0.00', .17, .02, bulb('#ffb347')).at(0, .76, -.145) + tube([(.36, .3, .1), (.5, .3, .1), (.5, .5, .1)], .025, brass(), 5) + sphere(.05, plastic(RED), 6, 5).at(.5, .5, .1) + box(.62, .02, .1, paper()).at(0, .1, .31)
def loaf(c='#c98a45'): b = plaster(c, dith=.6); return sphere(.2, b, 10, 7, ry=.13).scale(1.7, 1, 1).cut((0, 0, 0), (0, -1, 0)) if False else sphere(.2, b, 10, 7, ry=.12).scale(1.7, 1, 1) + sum((box(.03, .02, .22, plaster('#f0d49a')).rot('y', 30).at(x, .22, 0) for x in (-.16, 0, .16)), Mesh())
def bread():
    w = wood('#9a6a35'); o = tray(1.7, .22, .8, .05, w)
    for i in range(3): o += loaf(['#c98a45', '#b8752f', '#d9a05a'][i]).yaw(90).at(-.55 + i * .5, .08, 0)
    for i in range(4): o += tube([(-.45, .3, 0), (0, .36, .02), (.45, .3, 0)], .075, plaster('#c27f38'), 7, radii=[.04, .08, .04]).yaw(12 * i - 18).at(.1 * i - .1, .03 * i, -.1 + .08 * i)
    return o
def fish(col, belly, l=1., tie=False):
    b = plastic(col).on(lambda c: (c.v % 4 == 0) & (c.u % 3 == 0), plastic(belly)); o = tube([(-.5 * l, .12, 0), (-.3 * l, .12, 0), (0, .12, 0), (.3 * l, .12, 0), (.45 * l, .12, 0)], .13, b, 8, radii=[.02, .12, .15, .09, .035]).scale(1, .8, 1.25)
    o += extrude([(.42 * l, 0), (.66 * l, .17), (.6 * l, 0), (.66 * l, -.17)], .04, plastic(belly)).rot('x', 90).at(0, .12, 0) + extrude([(-.1, 0), (.15, 0), (.12, .14)], .03, plastic(belly)).rot('x', 60).at(0, .12, .14)
    o += sphere(.035, plastic(INK), 6, 5).at(-.36 * l, .17, .07) + sphere(.05, porcelain(), 6, 5).at(-.355 * l, .155, .06)
    if tie: o += (cone(.07, .12, fabric(RED), 6).rot('z', 90) + cone(.07, .12, fabric(RED), 6).rot('z', -90)).rot('y', 90).at(-.2 * l, .2, .04)
    return o
def fishes(): return (fish('#6fa8c9', '#dfe9ee', 1.3).yaw(70).at(-1.6, 0, 0) + fish('#e08a5a', '#ffe1c4', 1.1, True).yaw(95).at(-.8, 0, .05) + fish('#8d97b8', '#e9ecf5', 1.4).yaw(80).at(0, 0, 0) + fish('#6fa8c9', '#dfe9ee', 1.2).yaw(105).at(.8, 0, 0) + fish('#d65a5a', '#f8d2c0', 1.0).yaw(85).at(1.6, 0, .03)).at(0, -.02, 0)
def bath():
    p = porcelain(); o = Mesh(); out = [(.95 * C(a) * 1.0, .48 * S(a)) for a in range(0, 360, 30)]
    R_ = [(0, .5, .62, 'o'), (.12, .92, 1), (.55, 1, 1)]; g = [[(x * k, y, z * k) for x, z in out] for y, k in ((.14, .62), (.3, .86), (.62, .97), (.68, 1.03), (.7, 1.0), (.66, .92), (.3, .8), (.22, .55))]
    o += surf([r + r[:1] for r in g], p)
    if o.volume() < 0: o = o.flip()
    o += disc(.5, p, 12, y=.225).scale(1.05, 1, .53) + disc(.5, p, 12, up=False, y=.14).scale(1.17, 1, .6)
    for x in (-1, 1):
        for z in (-1, 1): o += sphere(.09, gold(), 7, 5).at(x * .5, .0, z * .22)
    return o + tube([(-.98, .6, 0), (-.98, 1.0, 0), (-.8, 1.06, 0), (-.72, .95, 0)], .035, brass(), 6) + sphere(.05, plastic(RED), 6, 5).at(-.98, .86, .12) + sphere(.05, plastic('#3f7fd2'), 6, 5).at(-.98, .86, -.12)
def toilet():
    p = porcelain(); o = lathe([(.17, .42), (.24, .4), (.24, .34), (.13, .1), (.17, 0)], p, 12).scale(1, 1, 1.3) + torus(.19, .045, plastic(RED), 14, 6).scale(1, 1, 1.3).at(0, .44, 0) + disc(.17, porcelain('#cfe6ee'), 12, y=.3).scale(1, 1, 1.3)
    return o.at(0, 0, .1) + box(.52, .42, .2, p, .04).at(0, .42, -.3) + box(.56, .06, .24, p, .02).at(0, .84, -.3) + box(.1, .03, .05, gold()).at(.15, .9, -.22) + box(.2, .34, .2, p, .03).at(0, .08, -.25)
def parasol(a, b):
    ca, cb = fabric(a), fabric(b); o = tube([(0, 0, 0), (0, 2.75, 0)], .045, wood('#c79a5e'), 6) + cylinder(.35, .12, stone('#9b9488'), 12, bevel=.03)
    for i in range(12):
        x, y = i * 30, i * 30 + 30; m = ca if i % 2 else cb; t, e0, e1 = (0, 2.85, 0), pt(1.5, x, 2.25), pt(1.5, y, 2.25); o += quad([t, e1, e0], m) + quad([t, e0, e1], m) + quad([e0, e1, pt(1.52, y, 2.02), pt(1.52, x, 2.02)], m) + quad([pt(1.52, x, 2.02), pt(1.52, y, 2.02), e1, e0], m)
    return o + sphere(.09, wood('#c79a5e'), 7, 5).at(0, 2.82, 0)
def forklift():
    y = painted('#f0b429'); k = plastic(INK); s = metal('#6b7280'); o = box(1.1, .55, 1.5, y, .06).at(0, .25, -.2) + box(1.1, .4, .45, painted('#3a3d48'), .05).at(0, .8, -.72) + box(.6, .12, .5, leather(INK), .04).at(0, .8, -.15) + box(.6, .5, .12, leather(INK), .04).at(0, .92, -.42)
    for x in (-1, 1):
        for z, r in ((.4, .28), (-.7, .24)): o += cylinder(r, .18, k, 12, bevel=.03).rot('z', 90).at(x * .56 + .09, r, z) + cylinder(r * .45, .2, painted(CREAM), 8).rot('z', 90).at(x * .56 + .1, r, z)
        o += tube([(x * .48, .8, .45), (x * .46, 2.05, .3), (x * .46, 2.05, -.75), (x * .48, 1.2, -.8)], .045, painted('#3a3d48'), 5) + box(.1, 2.1, .14, s, .02).at(x * .3, .1, .72) + box(.14, .05, 1.0, s).at(x * .25, .28, 1.25)
    return o + box(1.02, .06, 1.15, y, .02).at(0, 2.05, -.22) + box(.7, .1, .08, s).at(0, 1.9, .72) + box(.8, .1, .08, s).at(0, .5, .8) + torus(.16, .03, k, 12, 5).rot('x', 60).at(0, 1.1, .3) + tube([(0, .8, .42), (0, 1.12, .3)], .025, s, 5) + sphere(.09, bulb('#ff9a3d'), 8, 5).at(0, 2.1, -.5)
def pendant(col): return tube([(0, 1.5, 0), (0, .5, 0)], .02, iron(), 4) + lathe([(.06, .56), (.14, .5), (.42, .12), (.45, .05)], painted(col), 14) + lathe([(.43, .05), (.4, .12), (.12, .48), (0, .5)], painted(CREAM), 14) + sphere(.15, bulb(), 8, 6).at(0, .05, 0) + sphere(.05, brass(), 6, 4).at(0, .52, 0)
def cloud_(): m = cloud(); return sum((sphere(r, m, 10, 7, ry=r * .8).at(x, y, z) for r, x, y, z in ((.7, 0, .1, 0), (.55, .8, .1, .1), (.5, -.8, .05, 0), (.4, 1.35, .1, 0), (.42, .3, .35, .25), (.35, -1.3, .1, .1))), Mesh()).smooth()
def plane():
    r = painted(RED); c = painted(CREAM); o = tube([(0, 0, .75), (0, 0, .5), (0, .02, -.2), (0, .08, -.9)], .2, r, 8, radii=[.17, .22, .2, .07]) + box(2.0, .05, .46, c, .02).at(0, .22, .25) + box(1.8, .05, .42, r, .02).at(0, -.16, .25) + box(.8, .04, .28, c, .015).at(0, .08, -.8) + extrude([(0, 0), (.32, 0), (.26, .34), (.1, .3)], .04, r).rot('y', 90).at(-.02, .1, -.66)
    for x in (-.75, .75): o += tube([(x, -.12, .25), (x, .22, .25)], .02, wood(), 4)
    return o + sphere(.1, brass(), 8, 5).at(0, -.1, .8) + box(.1, .95, .03, wood('#c79a5e'), .01).at(0, -.47, .88) + sphere(.12, leather('#7a4428'), 8, 6).at(0, .12, -.05) + cylinder(.1, .12, plastic(INK), 8).rot('z', 90).at(.28, -.36, .4) + cylinder(.1, .12, plastic(INK), 8).rot('z', 90).at(-.16, -.36, .4)
def tag(col): return extrude([(-.5, -.3), (.35, -.3), (.6, 0), (.35, .3), (-.5, .3)], .05, paper(col), bevel=.015) + torus(.06, .02, brass(), 8, 4).rot('x', 90).at(.4, 0, .025)
SHOWS = {'test': lambda c: np.array([rgb(q) for q in ('#f4efe0', '#f0c93a', '#3bc4c9', '#48b04a', '#c24bb0', '#d8403a', '#3a50c8')])[np.clip((c.u // 5).astype(int) % 7, 0, 6)], }
def screen(kind):
    W, H = 2.8, 1.6; o = box(W + .16, H + .16, .1, plastic(INK), .03)
    def px(c):
        u, v = np.floor(c.x * 16 + 22.4), np.floor((c.y - .08) * 16); n = len(u); P = lambda s: np.tile(rgb(s), (n, 1)); o_ = P('#101425')
        if kind == 'test': o_ = np.array([rgb(q) for q in ('#f4efe0', '#f0c93a', '#3bc4c9', '#48b04a', '#c24bb0', '#d8403a', '#3a50c8')])[np.clip(u // 6.4, 0, 6).astype(int)]; o_ = np.where((v < 6)[:, None], np.where((u // 4 % 2 == 0)[:, None], rgb('#101425'), rgb('#f4efe0')), o_)
        elif kind == 'sea':
            o_ = np.where((v < 8 + 1.5 * np.sin(u / 3.))[:, None], rgb('#2b78c5'), rgb('#ffb58a')); o_ = np.where((((u - 30) ** 2 + (v - 11) ** 2) < 30)[:, None] & (v > 8)[:, None], rgb('#fff0a8'), o_); o_ = np.where(((v > 8) & (v < 16) & (np.abs(u - 14) < (16 - v) * .7))[:, None], rgb('#f6f2e6'), o_); o_ = np.where(((v > 6) & (v <= 8) & (np.abs(u - 14) < 7))[:, None], rgb('#c23b3b'), o_)
        elif kind == 'news':
            o_ = np.where((v < 7)[:, None], rgb('#c9302c'), rgb('#254a86')); o_ = np.where(((v > 6) & (np.abs(u - 13) < 7) & (v < 15))[:, None], rgb('#e8d9b0'), o_); o_ = np.where((((u - 13) ** 2 + (v - 18) ** 2) < 17)[:, None], rgb('#f0b98d'), o_); o_ = np.where(((v > 11) & (v < 22) & (u > 25) & (u < 41))[:, None], rgb('#f2c14e'), o_); o_ = np.where(((v > 2) & (v < 5) & (u % 5 < 4) & (u < 40))[:, None], rgb('#fff4e0'), o_)
        else: o_ = np.where((h(u, v, 5) > .5)[:, None], rgb('#c8ccd8'), rgb('#3c4152')) * (.6 + .4 * (v % 4 > 0))[:, None]
        return o_
    o += quad([(-W / 2, .08, .056), (W / 2, .08, .056), (W / 2, H + .08, .056), (-W / 2, H + .08, .056)], paint(px, mode='glow', edge=0, ao=0)); return o + box(.8, .06, .3, plastic(INK)).at(0, -.06, 0)
def bag(col): l = leather(col); return extrude([(-.26, 0), (.26, 0), (.2, .34), (-.2, .34)], .2, l, bevel=.03).at(0, 0, -.1) + tube([(-.13, .33, 0), (-.1, .55, 0), (.1, .55, 0), (.13, .33, 0)], .022, l, 5) + box(.1, .07, .03, gold()).at(0, .2, .1)
def arrow():
    o = Mesh(); n = neon('#ff4d8d'); y = neon('#ffd34d')
    p = [(-1.6, .35), (.3, .35), (.3, .9), (1.6, 0), (.3, -.9), (.3, -.35), (-1.6, -.35)]; o += extrude(p, .16, painted('#3a2440'), bevel=.03).at(0, 0, -.2) + tube([(x, y_, .06) for x, y_ in p], .06, n, 5, closed=True)
    return o + sum((sphere(.09, y, 6, 4).at(-1.3 + i * .45, -.09, .05) for i in range(5)), Mesh())
def balloons():
    o = Mesh(); cols = [RED, '#f0b429', '#3aa79b', '#ef9fb8', '#6b8fd6']
    for i in range(7): a = i * 51; r = .55 if i else 0; q = (r * C(a), 2.4 + .35 * (i % 3), r * S(a)); o += sphere(.34, plastic(cols[i % 5], edge=0), 10, 7, ry=.42).at(*q) + cone(.06, .08, plastic(cols[i % 5]), 5).at(q[0], q[1] - .06, q[2]) + tube([(0, .4, 0), (q[0] * .6, 1.6, q[2] * .6), (q[0], q[1] - .04, q[2])], .012, paper(), 3)
    return o.smooth() + box(.3, .4, .3, painted(TEAL), .04)

k = Kit('closing_time')
LIST = {
    'gerald': (gerald, dict(collision=[(-1.6, 0, 1.4, -.7, 6, 2.5), (.7, 0, 1.4, 1.6, 6, 2.5), (-1.6, 0, -2.5, -.7, 6, -1.4), (.7, 0, -2.5, 1.6, 6, -1.4), (-1.2, 5.1, -2.7, 1.2, 7.5, 2.7), (-.75, 7.5, 1.6, .75, 17.2, 3.7), (-.6, 15.8, 3.7, .6, 17.1, 5)])),
    'escalator': (escalator, dict(collision=escalator_boxes(), ground=False)), 'bottle': (bottle, dict(collision=[])), 'bottle_stand': (bottle_stand, dict(collision=[(-1.4, 0, -1.4, 1.4, .92, 1.4), (-1.05, .9, -1.05, 1.05, 4.6, 1.05)])),
    'rabbit': (rabbit, dict(collision='fit', res=.3, most=22)), 'carousel_frame': (carousel_frame, dict(collision=ring_boxes(2.35, 4.8, .9))), 'carousel_belt': (carousel_belt, dict(collision=[], ground=False)),
    'lady_red': (lambda: mannequin(0, velvet('#b3263c'), 'skirt', velvet('#b3263c').stripes(velvet('#8c1a30'), 3)) + hat('#2a2733', RED).at(0, 1.91, 0), {}), 'lady_teal': (lambda: mannequin(1, fabric(TEAL), 'skirt', fabric(CREAM).check(fabric(TEAL), 3)) + hat('#e0a62e', TEAL).at(0, 1.91, 0), {}),
    'gent': (lambda: mannequin(2, fabric('#3a4a7a').stripes(fabric('#53659c'), 1, 3), fabric('#3a4a7a')) + bag('#8a4b2a').scale(.8).at(0, .73, .36), {}),
    'trolley': (trolley, dict(collision=[(-.4, 0, -.75, .4, 1.05, .65)])), 'till': (till, dict(collision=[(-.35, 0, -.3, .35, .75, .3)])), 'bread': (bread, {}), 'fishes': (fishes, {}), 'bath': (bath, dict(collision=[(-1, 0, -.48, 1, .7, .48)])), 'toilet': (toilet, dict(collision=[(-.28, 0, -.42, .28, .9, .45)])),
    'parasol_red': (lambda: parasol(RED, CREAM), dict(collision=[(-.3, 0, -.3, .3, .14, .3), (-.06, 0, -.06, .06, 2.6, .06)])), 'parasol_teal': (lambda: parasol(TEAL, CREAM), dict(collision=[(-.3, 0, -.3, .3, .14, .3), (-.06, 0, -.06, .06, 2.6, .06)])),
    'forklift': (forklift, dict(collision=[(-.62, 0, -.95, .62, 1.2, .8), (-.55, 1.2, -.85, .55, 2.12, .5), (-.35, .25, .8, .35, .36, 1.75)])), 'pendant_red': (lambda: pendant(RED), {}), 'pendant_teal': (lambda: pendant(TEAL), {}), 'cloud': (cloud_, {}), 'plane': (plane, {}), 'tag_red': (lambda: tag('#e4574f'), {}), 'tag_yellow': (lambda: tag('#f4c93f'), {}),
    'screen_test': (lambda: screen('test'), {}), 'screen_sea': (lambda: screen('sea'), {}), 'screen_news': (lambda: screen('news'), {}), 'screen_snow': (lambda: screen('snow'), {}), 'bag_red': (lambda: bag('#b3263c'), {}), 'bag_teal': (lambda: bag('#2f7f86'), {}), 'arrow': (arrow, {}), 'balloons': (balloons, {}), 'hat': (lambda: hat('#c94f7c', CREAM), {})}
if __name__ == '__main__':
    want = sys.argv[1:]
    for n, (f, o) in LIST.items():
        if not want or n in want: k.add(n, f(), **{'collision': [], **o})
    k.write()
