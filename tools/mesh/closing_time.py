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
    o += balloon((0, 6.45, -1.6), (0, 4.6, -3.35), .2, m, 8) + sphere(.32, tie, 8, 6).at(0, 4.2, -3.4)
    # bow round the neck, price tag
    for x in (-1, 1): o += cone(.55, 1.05, tie, 8).rot('z', 90 * x).at(x * .95, 8.6, 3.25)
    o += sphere(.32, tie, 8, 6).at(0, 8.3, 3.4)
    return o.smooth()

# ---- escalator: one quarter turn from 86 degrees (south) to 10 (east), then a landing that reaches the gallery 13 blocks from the centre ----
R0, R1, RISE, N, EDGE = 7.4, 10.4, 9., 18, 12.99
Z0, Z1 = -1.97, 1.95 # the landing, four cells of the gallery edge
def pt(r, a, y): return (r * C(a), y, r * S(a))
def height(a): return 0 if a >= 80 else RISE if a <= 10 else (80 - a) / 70 * RISE
ARC = [86, 83] + [80 - 5 * i for i in range(15)]
CORNER = pt(R0, 10, 0)[0] + .08
SIDES = ([pt(R0 + .08, a, height(a)) for a in ARC] + [(CORNER, RISE, Z0 + .08), (EDGE - .04, RISE, Z0 + .08)], [pt(R1 - .08, a, height(a)) for a in ARC] + [(EDGE - .04, RISE, Z1 - .08)])
def balustrade(path, side, trim, gl, rail):
    """Skirt, brass edge, glass and handrail along a path of (x, floor height, z). Higher than a jump (1.25), so nobody hops over it by accident."""
    P = [V(*q) for q in path]; n = len(P); T = [unit((P[min(i + 1, n - 1)] - P[max(i - 1, 0)]) * V(1, 0, 1)) for i in range(n)]; o = Mesh(); up = lambda q, h: q + V(0, h, 0); low = lambda q: V(q[0], max(.02, q[1] - .55), q[2])
    W = [V(t[2], 0, -t[0]) * .08 / max(.7, abs(t @ unit((P[min(i + 1, n - 1)] - P[min(i, n - 2)]) * V(1, 0, 1)))) for i, t in enumerate(T)]; A, B = [p + w for p, w in zip(P, W)], [p - w for p, w in zip(P, W)]
    for i in range(n - 1):
        for q, f in ((A, 1), (B, 0)): c = [low(q[i]), low(q[i + 1]), up(q[i + 1], .5), up(q[i], .5)]; o += quad(c[::-1] if f else c, side)
        o += quad([up(B[i], .5), up(B[i + 1], .5), up(A[i + 1], .5), up(A[i], .5)], trim) + quad([low(A[i]), low(A[i + 1]), low(B[i + 1]), low(B[i])], side)
        c = [up(P[i], .5), up(P[i + 1], .5), up(P[i + 1], 1.4), up(P[i], 1.4)]; o += quad(c, gl) + quad(c[::-1], gl)
    for i, f in ((0, 1), (n - 1, 0)): c = [low(A[i]), low(B[i]), up(B[i], .5), up(A[i], .5)]; o += quad(c if f else c[::-1], side)
    return o + tube([up(P[0], .5), *[up(q, 1.44) for q in P], up(P[-1], .5)], .07, rail, 6)
def escalator():
    tread = metal('#7b828f', edge=.6).on(lambda c: c.v % 2 == 0, metal('#596070')); edge = painted('#e8b83a'); side = painted(TEAL); under = plaster('#f4ecd9'); A = lambda i: 80 - 70 * i / N; o = Mesh(); r0, r1 = R0 + .16, R1 - .16; m = (r0 + r1) / 2
    for i in range(N): # tread i has height (i+1)/2 and spans one step
        a, b, y = A(i), A(i + 1), (i + 1) * .5
        for u, v in ((r0, m), (m, r1)): o += quad([pt(v, a, y), pt(v, b, y), pt(u, b, y), pt(u, a, y)], tread) + quad([pt(v, a, max(.02, y - .5)), pt(v, a, y), pt(u, a, y), pt(u, a, max(.02, y - .5))], tread)
        k = .8; o += quad([pt(r1, a, y + .015), pt(r1, a - k, y + .015), pt(r0, a - k * 1.2, y + .015), pt(r0, a, y + .015)], edge)
    o += quad([pt(r1, 86, .02), pt(r1, 80, .02), pt(r0, 80, .02), pt(r0, 86, .02)], tread) # comb plate
    for a, b in zip(ARC, ARC[1:]):
        lo = lambda q: height(q) - .53 # just above the lower edge of the skirts
        if lo(b) > .02: o += quad([pt(R0, a, max(.02, lo(a))), pt(R0, b, lo(b)), pt(R1, b, lo(b)), pt(R1, a, max(.02, lo(a)))], under)
    # landing: a plate from the last step to the gallery
    x0, z10 = pt(R0, 10, 0)[0], pt(R0, 10, 0)[2]; far = pt(R1, 10, 0); plate = [(x0, Z0), (x0, z10), (far[0], far[2]), (EDGE, Z1), (EDGE, Z0)]
    for y, f in ((RISE, 1), (RISE - .5, 0)): q = [(x, y, z) for x, z in plate]; tri = [[q[0], q[1], q[2]], [q[0], q[2], q[3], q[4]]]; o += sum((quad(t if f else t[::-1], tread if f else under) for t in tri), Mesh())
    gl = glass('#d4f0ee', .2); rail = plastic('#b3262e', edge=.6)
    return o + sum((balustrade(q, side, brass(), gl, rail) for q in SIDES), Mesh())
def escalator_boxes(cell=.4):
    """The way as boxes: small cells in steps of an eighth, so neighbours differ by less than a stride (.6) and bodies of every size glide up and down. Merged along x, then z."""
    rows, n = {}, int(R1 / cell) + 1
    for j in range(n):
        for i in range(n):
            x, z = (i + .5) * cell, (j + .5) * cell; r = math.hypot(x, z); a = math.degrees(math.atan2(z, x))
            if R0 - .05 < r < R1 + .05 and 10 <= a < 80: rows.setdefault(j, []).append((i, max(.125, math.floor((80 - a) / 70 * RISE * 8 + 1) / 8)))
    flat = []
    for j, l in rows.items():
        l.sort(); s = l[0][0]
        for k, (i, y) in enumerate(l):
            if k + 1 == len(l) or l[k + 1] != (i + 1, y): flat.append([s, j, i + 1, j + 1, y]); s = l[k + 1][0] if k + 1 < len(l) else 0
    for f in list(flat):
        for g in flat:
            if g is not f and g[0] == f[0] and g[2] == f[2] and g[4] == f[4] and g[3] == f[1]: g[3] = f[3]; flat.remove(f); break
    out = [(x0 * cell, max(0, y - 1), z0 * cell, x1 * cell, y, z1 * cell) for x0, z0, x1, z1, y in flat] + [(pt(R0, 10, 0)[0], RISE - .5, Z0, EDGE, RISE, 1.6), (9.6, RISE - .5, 1.6, EDGE, RISE, Z1)]
    for path in SIDES:
        for a, b in zip(path, path[1:]):
            a, b = V(*a), V(*b); k = 1 if abs(a[1] - b[1]) < .01 and min(abs(a[0] - b[0]), abs(a[2] - b[2])) < .1 else 2
            for i in range(k): p, q = a + (b - a) * i / k, a + (b - a) * (i + 1) / k; lo, hi = np.minimum(p, q), np.maximum(p, q); out.append((lo[0] - .07, max(0, lo[1] - .1), lo[2] - .07, hi[0] + .07, hi[1] + 1.48, hi[2] + .07))
    return [tuple(round(float(v), 3) for v in b) for b in out]

# ---- a small old car: 4 long, 1.8 wide, 1.5 high ----
def car(col):
    p, k, ch = painted(col, edge=1.), plastic(INK), metal('#c6ced8'); gl = metal('#5d7f92'); side = [(-1.95, .34), (1.95, .34), (1.98, .62), (1.8, .86), (.95, .93), (-1.75, .93), (-1.98, .7)]
    o = extrude(side, 1.7, p, bevel=.05).at(0, 0, -.85).rot('y', -90) # nose to the south
    o += extrude([(-1.5, .92), (.95, .92), (.5, 1.44), (-1.05, 1.44)], 1.44, p, bevel=.05).at(0, 0, -.72).rot('y', -90)
    for x in (-1, 1):
        for q in ([(-1.28, .97), (-.38, .97), (-.38, 1.36), (-.98, 1.36)], [(-.28, .97), (.74, .97), (.42, 1.36), (-.28, 1.36)]): f = [(x * .735, y, z) for z, y in q]; o += quad(f if x < 0 else f[::-1], gl)
        for z in (-1.2, 1.25): o += cylinder(.34, .22, k, 14, bevel=.03).rot('z', 90).at(x * .78 + .11, .36, z).at(0, -.02, 0) + cylinder(.17, .24, ch, 10).rot('z', 90).at(x * .78 + .12, .34, z)
        o += cylinder(.15, .06, bulb('#fff1c2'), 10).rot('x', 90).at(x * .6, .72, 1.93) + box(.24, .14, .05, plastic(RED)).at(x * .62, .66, -1.99)
    for z, h_ in ((2.02, .4), (-2.03, .4)): o += box(1.72, .14, .1, ch, .03).at(0, h_, z)
    w = [(-.62, .98, .915), (.62, .98, .915), (.56, 1.38, .565), (-.56, 1.38, .565)]; o += quad([(x, y, z + .035) for x, y, z in w], gl); w = [(.62, .98, -1.52), (-.62, .98, -1.52), (-.56, 1.38, -1.14), (.56, 1.38, -1.14)]
    return o + quad([(x, y, z - .035) for x, y, z in w], gl)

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
        o += tube([(x * 1.0, .62, .3), (x * 1.35, .635, 1.4), (x * 1.4, .62, 2.35)], .6, body, 10, radii=[.62, .62, .5]) + sphere(.62, plush('#f6e6cf'), 10, 7, ry=.7).at(x * 1.42, 0, 2.5) + sphere(.2, plush(PINK), 8, 5, ry=.22).at(x * 1.42, .5, 3.02)
        o += tube([(x * 1.35, 2.45, .2), (x * 1.95, 1.75, .75), (x * 1.6, 1.15, 1.45)], .38, body, 8, radii=[.36, .42, .4])
        o += sweep([(-.42, 0), (-.3, .13), (.3, .13), (.42, 0), (.3, -.13), (-.3, -.13)], curve([(x * .55, 4.6, 0), (x * 1.0, 5.55, -.05), (x * 1.75, 5.5, .15), (x * 2.05, 4.35, .4), (x * 2.0, 3.55, .5)], 3), body, up=(0, 0, 1), scale=[.7] + [1] * 10 + [.9, .55]) if x > 0 else sweep([(-.42, 0), (-.3, .13), (.3, .13), (.42, 0), (.3, -.13), (-.3, -.13)], curve([(x * .5, 4.6, 0), (x * .75, 5.6, -.05), (x * .9, 6.4, -.1), (x * 1.0, 6.95, -.05)], 4), body, up=(0, 0, 1), scale=[.7] + [1.05] * 10 + [.8, .3])
        o += cylinder(.24, .07, plastic(INK), 10, bevel=.02).rot('x', 90).at(x * .5, 3.95, 1.26).rot('y', x * 4) + sphere(.42, plush('#f6e6cf'), 10, 7, ry=.32).at(x * .3, 3.05, 1.15)
    o += sphere(.17, plush('#c9405a'), 8, 5).at(0, 3.5, 1.5) + sphere(.42, plush('#f6e6cf'), 8, 6).at(0, .5, -1.85)
    # bow tie and the tag nobody may remove
    for x in (-1, 1): o += cone(.42, .8, fabric(RED), 8).scale(1, 1, .6).rot('z', 90 * x).at(x * .75, 2.62, 1.12)
    o += box(.28, .3, .24, fabric('#a32626'), .04).at(0, 2.47, 1.2) + box(.62, .36, .03, paper()).rot('z', -12).at(1.26, .5, -.9)
    return o.smooth()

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
def forklift():
    y = painted('#f0b429'); k = plastic(INK); s = metal('#6b7280'); o = box(1.1, .55, 1.5, y, .06).at(0, .25, -.2) + box(1.1, .4, .45, painted('#3a3d48'), .05).at(0, .8, -.72) + box(.6, .12, .5, leather(INK), .04).at(0, .8, -.15) + box(.6, .5, .12, leather(INK), .04).at(0, .92, -.42)
    for x in (-1, 1):
        for z, r in ((.4, .28), (-.7, .24)): o += cylinder(r, .18, k, 12, bevel=.03).rot('z', 90).at(x * .56 + .09, r, z) + cylinder(r * .45, .2, painted(CREAM), 8).rot('z', 90).at(x * .56 + .1, r, z)
        o += tube([(x * .48, .8, .45), (x * .46, 2.05, .3), (x * .46, 2.05, -.75), (x * .48, 1.2, -.8)], .045, painted('#3a3d48'), 5) + box(.1, 2.1, .14, s, .02).at(x * .3, .1, .72) + box(.14, .05, 1.0, s).at(x * .25, .28, 1.25)
    return o + box(1.02, .06, 1.15, y, .02).at(0, 2.05, -.22) + box(.67, .1, .08, s).at(0, 1.9, .72) + box(.8, .1, .08, s).at(0, .5, .8) + box(.5, .16, .16, s).at(0, .45, .6) + torus(.16, .03, k, 12, 5).rot('x', 60).at(0, 1.1, .3) + tube([(0, .8, .42), (0, 1.12, .3)], .025, s, 5) + sphere(.09, bulb('#ff9a3d'), 8, 5).at(0, 2.1, -.5)
def bag(col): l = leather(col); return extrude([(-.26, 0), (.26, 0), (.2, .34), (-.2, .34)], .2, l, bevel=.03).at(0, 0, -.1) + tube([(-.13, .33, 0), (-.1, .55, 0), (.1, .55, 0), (.13, .33, 0)], .022, l, 5) + box(.1, .07, .03, gold()).at(0, .2, .1)
k = Kit('closing_time')
BODY = dict(collision=[(-.28, 0, -.22, .28, 1.9, .22)]) # mannequins stop a body and a bullet
CAR = dict(collision=[(-.88, .02, -2.05, .88, .93, 2.05), (-.74, .93, -1.5, .74, 1.2, .9), (-.74, 1.2, -1.3, .74, 1.46, .7)])
LIST = {
    'gerald': (gerald, dict(collision='skin', res=.25, most=160)), 'escalator': (escalator, dict(collision=escalator_boxes(), ground=False)),
    'bottle': (bottle, dict(collision=[])), 'bottle_stand': (bottle_stand, dict(collision=[(-1.4, 0, -1.4, 1.4, .92, 1.4), (-1.05, .9, -1.05, 1.05, 4.6, 1.05)])), 'rabbit': (rabbit, dict(collision='skin', res=.25, most=120)),
    'lady_red': (lambda: mannequin(0, velvet('#b3263c'), 'skirt', velvet('#b3263c').stripes(velvet('#8c1a30'), 3)) + hat('#2a2733', RED).at(0, 1.91, 0), BODY), 'lady_teal': (lambda: mannequin(1, fabric(TEAL), 'skirt', fabric(CREAM).check(fabric(TEAL), 3)) + hat('#e0a62e', TEAL).at(0, 1.91, 0), BODY),
    'gent': (lambda: mannequin(2, fabric('#3a4a7a').stripes(fabric('#53659c'), 1, 3), fabric('#3a4a7a')) + bag('#8a4b2a').scale(.8).at(0, .73, .36), BODY),
    'till': (till, dict(collision=[(-.35, 0, -.3, .35, .75, .3)])), 'bread': (bread, {}), 'forklift': (forklift, dict(collision=[(-.62, 0, -.95, .62, 1.2, .8), (-.55, 1.2, -.85, .55, 2.12, .5), (-.35, .25, .8, .35, .36, 1.75)])),
    'car_red': (lambda: car('#c23a35'), CAR), 'car_teal': (lambda: car(TEAL), CAR)}
if __name__ == '__main__':
    want = sys.argv[1:]
    for n, (f, o) in LIST.items():
        if not want or n in want: k.add(n, f(), **{'collision': [], **o})
    k.write()
