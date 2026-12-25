#!/usr/bin/env python3
"""Custom meshes of Grandma's House. grandma.py writes all of them; then look.py --all grandma DIR."""
import math, os, sys; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image, ImageDraw
from kit import *
RED, TEAL, MUST, CREAM, INK, PINK = '#c0392f', '#1f8a86', '#dfa22c', '#f2ead6', '#2b2440', '#e58aa0'
S = lambda l: sum(l, Mesh())
def ball(r, mat, seg=12, rings=8, ry=None): """A sphere that stands on y = 0."""; return sphere(r, mat, seg, rings, ry).at(0, r if ry is None else ry, 0)
def knit(col, **k):
    """Stocking stitch: little v shapes, four texels wide."""
    return Mat(ramp(col, 8, .085), lambda c: np.where(((c.u % 4) - 1.5) * np.where(c.u % 4 < 2, 1, -1) * 2 + (c.v % 4) - 1 > 0, .7, -.9) * 1. - 1.1 * (c.u % 4 == 0), **{'edge': .4, 'dith': .3, **k})

# ---- the cat
def cat():
    ginger = plush('#d98a3d'); fur = ginger.on(lambda c: np.sin(c.x * 3.1 + np.sin(c.z * 1.7) * 1.2 + c.y * 1.1) > .62, plush('#a85a24')); pale = plush('#f4dfc0'); nose = painted('#d8737c'); dark = painted('#3a2a24')
    body = ball(2.35, fur, 18, 10, ry=1.45).scale(1, 1, .9).at(0, -.35, 0)
    rump = ball(1.55, fur, 14, 8, ry=1.35).at(1.15, -.2, -.35); chest = ball(1.2, fur, 12, 8).at(-1.35, 0, .75)
    tail = tube(curve([(1.9, .55, -1.2), (2.6, .5, .1), (2.15, .5, 1.5), (.9, .5, 2.15), (-.5, .48, 2.25)], 6), .42, fur, 8)
    tip = ball(.43, pale, 8, 6).at(-.55, .06, 2.25)
    head = ball(1.12, fur, 14, 9, ry=.95) + ball(.5, pale, 8, 6, ry=.36).at(-.26, .12, .88) + ball(.5, pale, 8, 6, ry=.36).at(.26, .12, .88) + ball(.14, nose, 6, 4).at(0, .72, 1.2)
    for s in (-1, 1):
        ear = extrude([(-.42, 0), (.42, 0), (.05, .85)], .22, fur, bevel=.05).at(0, 0, -.1) + extrude([(-.24, .06), (.24, .06), (.04, .58)], .05, painted('#e9a0a0')).at(0, 0, .12)
        head += ear.rot('z', -14 * s).at(.62 * s, 1.38, .1)
        head += tube([(.2 * s, .98, 1.03), (.42 * s, .86, 1.04), (.66 * s, .98, .87)], .045, dark, 4)
        head += S([tube([(.35 * s, .52 + k * .1, 1.1), (1.35 * s, .42 + k * .22, 1.12)], .018, painted('#fff8ea'), 3) for k in range(3)])
    paws = S([ball(.42, pale, 8, 6, ry=.3).scale(1, 1, 1.35).at(x, .05, z) for x, z in ((-1.7, 1.95), (-.85, 2.1))])
    return body + rump + chest + tail + tip + head.rot('z', 9).yaw(12).at(-1.55, .18, 1.2) + paws
def cat_bed():
    w = knit(TEAL).stripes(knit(CREAM), 10, 22); rim = torus(2.85, .58, w, 22, 8).at(0, .55, 0); return (rim + cylinder(2.9, .35, plush('#efe3c8'), 22)).solid((-2.9, 0, -2.4, 2.9, 1.1, 2.4), (-1.9, 1.1, -1.5, 2, 2.3, 1.6))

# ---- the clock
def pendulum():
    b = brass(); return box(.14, 5.2, .1, wood('#5a3620')).at(0, -5.2, 0) + cylinder(.85, .22, gold(), 20, bevel=.05).rot('x', 90).at(0, -5.7, -.11) + cylinder(.5, .1, painted(RED), 16).rot('x', 90).at(0, -5.7, .1) + box(.5, .5, .24, b, .04).at(0, -.25, 0) + cylinder(.16, .5, b, 8).at(0, -6.9, 0)
def clock_face():
    """Bezel, hands and hour marks, front to +z, centre at the origin."""
    ink = iron(); m = torus(3.72, .3, gold(), 30, 6).rot('x', 90)
    hand = lambda l, w: extrude([(-w * .4, -.5), (w * .4, -.5), (w, l * .55), (0, l), (-w, l * .55)], .08, ink)
    return m + hand(1.7, .26).rot('z', -58).at(0, 0, .12) + hand(2.55, .17).rot('z', -4).at(0, 0, .22) + cylinder(.3, .3, gold(), 12).rot('x', 90).at(0, 0, .1)
def clock_crown():
    w = wood('#4a2c1a'); g = gold(); arc = [(-5.5, 0), (5.5, 0), (5.5, .7), (4.4, 1.0), (3.2, 1.1), (2.3, 1.7), (1.2, 2.5), (0, 2.7), (-1.2, 2.5), (-2.3, 1.7), (-3.2, 1.1), (-4.4, 1.0), (-5.5, .7)]
    return extrude(arc, .8, w, bevel=.08).at(0, 0, -.4) + S([ball(.42, g, 10, 7).at(x, .7, 0) + cylinder(.14, .4, g, 8).at(x, 1.4, 0) for x in (-5, 5)]) + cylinder(.95, .16, g, 16).rot('x', 90).at(0, 1.4, .36) + cylinder(.62, .12, painted(RED), 14).rot('x', 90).at(0, 1.4, .5) + S([cylinder(.2, .06, painted(CREAM), 8).rot('x', 90).at(.4 * math.sin(a * 1.2566), 1.4 + .4 * math.cos(a * 1.2566), .62) for a in range(5)])

# ---- living room
def rocking_chair():
    w = wood('#8a4f2b', plank=0); m = Mesh(); pt = lambda y, z: (y, z)
    for x in (-1.85, 1.85):
        m += sweep([(-.13, -.16), (.13, -.16), (.13, .16), (-.13, .16)], [(x, .16 + .075 * (z * z) * .55, z) for z in np.linspace(-3, 3, 9)], w)
        m += tube([(x, .25, 1.6), (x, 3.9, 1.75)], .15, w, 6) + tube([(x, .25, -1.5), (x, 2.4, -1.6)], .15, w, 6) + tube([(x, 2.2, -1.55), (x * .97, 4.6, -2.0), (x * .93, 7.1, -2.75)], .16, w, 6)
        m += box(.42, .2, 3.8, w, .05).at(x, 3.85, .1) + ball(.22, w, 8, 6).at(x * .93, 7.05, -2.75)
    m += box(3.9, .28, 3.5, w, .06).at(0, 2.25, 0) + box(3.6, .5, 3.2, knit(RED).stripes(knit(CREAM), 8, 24), .16).at(0, 2.5, .05)
    for i in range(6): x = -1.4 + i * .56; m += tube([(x, 2.45, -1.6), (x * .97, 4.7, -2.12), (x * .95, 6.5, -2.62)], .08, w, 5)
    m += extrude([(-1.9, 0), (1.9, 0), (1.9, .6), (1.1, 1.0), (0, 1.15), (-1.1, 1.0), (-1.9, .6)], .22, w, bevel=.05).rot('x', -17).at(0, 6.35, -2.72) + tube([(-1.8, 1.1, 1.65), (1.8, 1.1, 1.65)], .1, w, 5) + tube([(-1.8, 1.3, -1.55), (1.8, 1.3, -1.55)], .1, w, 5)
    shawl = sheet(lambda s, t: ((s - .5) * 3.3, 7.15 - 2.6 * t + .18 * math.sin(s * 9), -2.32 - .75 * (1 - t) + .55 * t + .06 * math.sin(s * 14)), 12, 6, knit(MUST).check(knit(CREAM), 12), .06); return m + shawl
def chair_feet(): return box(4.4, .06, 6.2, knit(TEAL).check(knit(CREAM), 8), .02).solid((-2, 0, -1.9, 2, 3, 1.8), (-2, 3, -2.7, 2, 6.8, -1.5))
def teapot():
    k = knit(RED).band(knit(CREAM), .75, 1.05).band(knit(MUST), 1.3, 1.5).band(knit(CREAM), 1.75, 2.0); p = porcelain()
    m = lathe([(.5, 2.55), (1.05, 2.4), (1.45, 1.9), (1.6, 1.25), (1.4, .55), (.95, .12), (.9, 0)], k, 18) + lathe([(.05, 3.1), (.3, 3.0), (.52, 2.72), (.56, 2.5)], p, 14) + ball(.3, knit(TEAL), 10, 7).at(0, 2.95, 0)
    m += tube(curve([(1.35, .95, 0), (2.05, 1.15, 0), (2.3, 1.9, 0), (2.75, 2.4, 0)], 5), .26, p, 9) + tube(curve([(-1.35, 2.05, 0), (-2.2, 2.2, 0), (-2.4, 1.4, 0), (-1.45, .7, 0)], 6), .15, p, 7); return m.solid((-1.4, 0, -1.4, 1.4, 2.6, 1.4))
def teacup():
    p = porcelain(); t = p.band(painted(TEAL), .62, .74); return lathe([(.92, .02), (1.0, .12), (.7, .06), (0, .05)], p, 16) + disc(1.0, p, 16, False, .01) + lathe([(.62, .95), (.58, .5), (.38, .18), (.3, .1)], t, 14) + lathe([(.3, .16), (.52, .5), (.57, .95), (.62, .95)], p, 14) + disc(.55, glass('#a8551c', .95), 14, True, .8) + torus(.22, .055, p, 10, 5).rot('x', 90).at(.74, .32, 0)
def yarn(col):
    d = wool(col); w = Mat(ramp(col, 8, .11), lambda c: np.array([.9, .3, -1.2])[(c.v + (c.f % 3) * (c.u // 2)) % 3], edge=0, dith=.2); b = ball(1, w, 14, 9)
    for i, (ax, a) in enumerate((('x', 20), ('z', 65), ('x', 110), ('z', -35), ('x', 70))): b += torus(1.0, .06, d, 18, 4).rot(ax, a).yaw(i * 37).at(0, 1, 0)
    path = curve([(.8, .3, .5), (1.3, .05, .9), (1.8, .05, .3), (2.5, .05, .9), (2.2, .05, 1.8), (3.2, .05, 2.1), (3.9, .05, 1.5)], 5); return (b + tube(path, .055, d, 4)).solid((-.75, 0, -.75, .75, 1.7, .75))
def needles():
    a = lambda c: tube([(0, 0, 0), (0, 4.4, 0)], .07, painted('#d8c9a8'), 5) + ball(.2, painted(c), 8, 6).at(0, 4.35, 0); return a(RED).rot('z', 24) + a(TEAL).rot('z', -20).rot('x', 9)
def lampshade():
    f = fabric('#e9b64f').stripes(fabric('#c0392f'), 3, 21).copy(mode='glow'); inner = bulb(); m = lathe([(1.5, 3.1), (2.7, .35)], f, 18) + lathe([(2.6, .35), (1.42, 3.05)], inner, 18) + torus(1.5, .1, brass(), 18, 5).at(0, 3.05, 0) + torus(2.7, .11, brass(), 18, 5).at(0, .3, 0)
    m += S([tube([(2.7 * math.cos(a), .3, 2.7 * math.sin(a)), (2.72 * math.cos(a), -.22, 2.72 * math.sin(a))], .09, wool(CREAM), 4, radii=[.05, .11]) for a in [tau * i / 24 for i in range(24)]]); return m + ball(.55, inner, 10, 7).at(0, .9, 0) + tube([(0, -.6, 0), (0, 3.4, 0)], .09, brass(), 6) + ball(.2, brass(), 8, 6).at(0, 3.3, 0)
def spectacles():
    g = gold(); m = Mesh()
    for s in (-1, 1): m += torus(.62, .07, g, 14, 5).rot('x', 90).at(.8 * s, .55, 0) + disc(.6, glass('#cfeaf0', .25), 14).rot('x', 90).at(.8 * s, .55 + .0, 0) + tube([(1.4 * s, .75, 0), (1.45 * s, .75, -1.9), (1.45 * s, .35, -2.5)], .055, g, 5)
    return m + tube(curve([(-.22, .65, 0), (0, .82, .05), (.22, .65, 0)], 4), .06, g, 5)
def bunting():
    m = cord((0, 0, 0), (12, 0, 0), 1.0, rope(CREAM), .05, 14, 4); cs = [RED, CREAM, TEAL, MUST, PINK]
    for i in range(12): t = (i + .5) / 12; y = -4 * t * (1 - t); m += extrude([(-.42, 0), (.42, 0), (0, -.95)][::-1], .06, knit(cs[i % 5])).at(12 * t, y, -.03)
    return m
def train():
    """Engine and two wagons on a circle of radius 4.4 round the origin; it is spun as a whole."""
    r, g, y, k, ir = painted(RED), painted(TEAL), painted(MUST), painted(INK), iron(); wheels = lambda xs, rr=.2: S([cylinder(rr, .1, k, 10).rot('x', 90).at(x, rr, z) for x in xs for z in (-.36, .28)])
    def eng(): return box(1.5, .16, .62, k, .03).at(0, .3, 0) + cylinder(.29, .95, r, 12, bevel=.04).rot('z', 90).at(.68, .74, 0) + box(.55, .78, .66, g, .05).at(-.45, .44, 0) + box(.72, .1, .8, r, .03).at(-.45, 1.2, 0) + cylinder(.1, .38, ir, 8, r2=.16).at(.45, .98, 0) + ball(.12, brass(), 8, 6).at(.1, .95, 0) + ball(.1, bulb(), 6, 5).at(.74, .66, 0) + wheels((-.5, 0, .45), .22)
    def wag(c, load): return tray(1.2, .5, .66, .07, c).at(0, .3, 0) + load + wheels((-.38, .38))
    a = eng(); b = wag(y, S([ball(.2, knit(c), 8, 6).at(x, .55, z) for c, x, z in ((RED, -.3, 0), (TEAL, .05, .1), (PINK, .35, -.08))])); c = wag(g, box(.7, .5, .4, cardboard(), .03).at(0, .45, 0) + box(.12, .52, .42, painted(RED)).at(0, .45, 0)); m = Mesh()
    for part, ang in ((a, 0), (b, 21), (c, 39)): m += part.at(0, .1, 4.4).rot('y', -ang)
    return m
def track():
    m = S([box(.22, .07, 1.05, wood('#7a5230')).at(0, 0, 4.4).rot('y', 360 * i / 34) for i in range(34)]); return m + torus(4.12, .045, iron(), 34, 4).at(0, .1, 0) + torus(4.68, .045, iron(), 34, 4).at(0, .1, 0)

# ---- dining room, kitchen
def gramophone():
    w = wood('#7a4326'); b = brass(); m = box(2.3, 1.0, 2.3, w, .08) + box(2.6, .16, 2.6, w, .05) + box(2.5, .14, 2.5, w, .05).at(0, .95, 0) + cylinder(.95, .1, painted(INK).dots(painted('#4b4468'), 3, .8), 18).at(0, 1.1, 0) + cylinder(.3, .12, painted(RED), 10).at(0, 1.1, 0)
    horn = lathe([(1.75, 2.6), (1.2, 2.15), (.62, 1.4), (.3, .6), (.17, 0)], b.stripes(painted(TEAL), 2, 12), 12) + lathe([(.12, .02), (.25, .6), (.56, 1.4), (1.12, 2.13), (1.75, 2.6)], painted('#e9b64f'), 12)
    m += tube(curve([(-.9, 1.05, -.95), (-.95, 2.1, -1.15), (-.5, 2.75, -.9), (-.15, 2.75, -.35)], 5), .13, b, 7) + horn.rot('x', 62).at(-.15, 2.72, -.4) + tube([(-.75, 1.4, -.8), (-.2, 1.32, .1), (0, 1.28, .3)], .07, b, 5) + tube([(1.15, .55, 0), (1.6, .55, 0), (1.6, .2, 0)], .07, b, 5)
    return m.solid((-1.25, 0, -1.25, 1.25, 1.1, 1.25))
def chandelier():
    b = brass(); m = chain((0, 3.0, 0), (0, 5, 0), 0, b, .3, .05) + lathe([(.12, 3.1), (.25, 2.6), (.5, 2.2), (.22, 1.7), (.6, 1.1), (.75, .75), (.3, .35), (.1, 0)], b, 12)
    arm = tube(curve([(.5, .9, 0), (1.5, .35, 0), (2.4, .7, 0), (2.7, 1.35, 0)], 5), .09, b, 6) + cylinder(.34, .1, b, 10).at(2.7, 1.35, 0) + cylinder(.17, .75, painted('#f6efda'), 8).at(2.7, 1.45, 0) + ball(.17, bulb(), 6, 6, ry=.27).at(2.7, 2.2, 0) + ball(.12, glass('#ffe1b0', .6), 6, 5, ry=.2).at(2.1, .1, 0)
    return m + arm.radial(8) + torus(2.05, .045, b, 24, 4).at(0, 1.05, 0)
def kettle():
    c = painted(TEAL).dots(painted(CREAM), 8, 2); m = lathe([(.55, 1.65), (1.1, 1.35), (1.3, .7), (1.2, .1), (1.1, 0)], c, 16) + lathe([(.08, 1.95), (.3, 1.85), (.6, 1.65)], painted(CREAM), 12) + ball(.16, painted(RED), 8, 6).at(0, 1.9, 0)
    return (m + tube(curve([(1.1, .6, 0), (1.7, .95, 0), (1.95, 1.6, 0)], 4), .2, c, 8) + tube(curve([(-.95, 1.3, 0), (-.7, 2.5, 0), (.7, 2.5, 0), (.95, 1.3, 0)], 6), .12, wood('#5a3620', plank=0), 6)).solid((-1, 0, -1, 1, 1.6, 1))
def bowl():
    c = porcelain('#e9c46a').band(porcelain(CREAM), .7, .95); m = lathe([(1.5, 1.35), (1.25, .7), (.75, .15), (.7, 0)], c, 18) + lathe([(0, .5), (.9, .55), (1.35, 1.2), (1.5, 1.35)], porcelain(), 18) + disc(1.2, plaster('#f4e3b4'), 18, True, .95)
    wh = S([tube(curve([(0, 0, 0), (.32, .5, 0), (.28, 1.1, 0), (0, 1.5, 0)], 4), .03, iron(), 4).rot('y', a) for a in range(0, 360, 60)]) + tube([(0, 1.4, 0), (0, 3.1, 0)], .11, wood('#a4633a', plank=0), 6); return (m + wh.rot('z', -32).at(-.3, .6, 0)).solid((-1.1, 0, -1.1, 1.1, 1.2, 1.1))
def rolling_pin(): w = wood('#c4915a', plank=0); p = painted(RED); return (cylinder(.45, 3.6, w, 12, bevel=.06).at(0, -1.8, 0) + cylinder(.17, 5.2, p, 8, bevel=.04).at(0, -2.6, 0)).rot('z', 90).at(0, .45, 0).solid((-1.8, 0, -.4, 1.8, .8, .4))
def pie():
    cr = plaster('#d99a4e'); t = lathe([(1.45, .75), (1.15, .1), (1.1, 0)], metal('#b9bcc4'), 16) + disc(1.3, painted('#9e2c3b'), 16, True, .68) + torus(1.38, .17, cr, 18, 6).at(0, .72, 0)
    for k in range(-2, 3):
        l = 2 * math.sqrt(1.3 ** 2 - (k * .48) ** 2); t += box(l, .1, .24, cr, .03).at(0, .72, k * .48) + box(.24, .1, l, cr, .03).at(k * .48, .78, 0)
    return t.solid((-1.1, 0, -1.1, 1.1, .8, 1.1))

# ---- sewing room
def sewing_machine():
    bl = painted('#23222c'); g = gold(); w = wood('#8a4f2b'); scroll = bl.on(lambda c: (np.abs(np.sin(c.u * .34) * 3 + 8 - c.v % 16) < 1.1) & (c.nz ** 2 > .5), g)
    m = box(8.6, .5, 3.6, w, .1) + box(8.0, .22, 3.0, bl, .06).at(0, .5, 0) + box(2.2, .06, 1.5, metal('#c9ced6')).at(-2.7, .72, .2)
    arm = extrude([(3.4, .7), (3.4, 4.2), (2.9, 4.95), (1.8, 5.15), (-2.6, 5.0), (-3.5, 4.7), (-3.7, 4.1), (-3.7, 2.7), (-2.2, 2.7), (-2.1, 3.55), (-1.3, 3.8), (.9, 3.7), (1.45, 3.1), (1.5, 1.6), (1.1, .7)][::-1], 1.7, scroll, side=bl, bevel=.16).at(0, 0, -.85)
    m += arm + tube([(-2.95, 2.7, 0), (-2.95, 1.0, 0)], .11, metal('#c9ced6'), 6) + box(.9, .1, .6, metal('#c9ced6'), .03).at(-2.95, .82, .1) + cylinder(.28, .35, g, 10).at(-3.1, 4.75, 0)
    wh = torus(1.15, .17, bl, 18, 6).rot('x', 90) + S([box(.14, 2.1, .1, bl).at(0, -1.05, 0).rot('z', 60 * i) for i in range(3)]) + cylinder(.28, .4, g, 10).rot('x', 90).at(0, 0, -.2); m += wh.rot('y', 90).at(3.75, 3.7, 0)
    m += cylinder(.2, 1.2, wood('#c4915a', plank=0), 8).at(.6, 5.05, 0) + cylinder(.42, .85, rope(RED), 10).at(.6, 5.2, 0) + tube([(.6, 5.9, .35), (-3.0, 4.95, .6), (-3.0, 1.0, .12)], .025, wool(RED), 3)
    return m.solid((-4.3, 0, -1.8, 4.3, .7, 1.8), (1.2, .7, -.85, 3.4, 5, .85), (-3.7, 2.8, -.85, 1.2, 5, .85))
def button(col, n=4):
    c = plastic(col); r = 1.0; hole = [[(.27 * math.cos(a) + .13 * math.cos(b), .27 * math.sin(a) + .13 * math.sin(b)) for b in [tau * i / 8 for i in range(8)]] for a in [tau * i / n + .785 for i in range(n)]]
    return (extrude(ring_pts(.72, 18), .16, c, holes=hole).at(0, 0, .04) + torus(.84, .17, c, 18, 6).rot('x', 90).at(0, 0, .14)).rot('x', -90)
def scissors():
    st = metal('#cdd3dc'); r = painted(RED); m = Mesh()
    for s in (-1, 1): h_ = extrude([(-.22, 0), (.3, 0), (.24, 2.2), (0, 4.2), (-.16, 2.2)], .1, st, bevel=.02).at(0, 0, .05 * s) + tube([(0, .1, .05 * s), (.35 * -s * -1, -.9, .05 * s)], .14, r, 6) + torus(.62, .15, r, 14, 6).rot('x', 90).at(.62 * s, -1.5, .05 * s); m += h_.rot('z', 13 * s)
    return (m + cylinder(.16, .3, brass(), 8).rot('x', 90).at(0, .15, -.05)).rot('x', -90).at(0, .16, 1)
def dress_form():
    f = fabric('#e8d3b0').on(lambda c: np.abs(c.x) < .035, fabric(RED)); m = lathe([(.0, 6.75), (.42, 6.7), (.44, 6.3), (.75, 6.1), (1.35, 5.75), (1.45, 5.0), (1.0, 4.0), (1.1, 3.6), (1.55, 2.8), (1.5, 2.45), (.2, 2.4)], f, 16).scale(1, 1, .74); w = wood('#5a3620', plank=0)
    m += tube([(0, .5, 0), (0, 2.5, 0)], .13, w, 6) + tube(curve([(0, .75, 0), (.7, .55, 0), (1.2, .1, 0)], 4), .1, w, 5).radial(3) + ball(.22, w, 8, 6).at(0, 6.6, 0)
    tape = lambda c: np.where(c.u % 4 < 1, 1, 0); y = painted(MUST).on(lambda c: c.v % 4 == 0, painted(INK)); m += tube(curve([(-.75, 3.2, 1.0), (-.6, 4.0, .8), (-.7, 5, 1.08), (-.55, 6.0, .72), (0, 6.4, -.4), (.55, 6.0, .72), (.7, 5, 1.08), (.6, 4.1, .78)], 5), .07, y, 4); return m.solid((-1.2, 2.4, -.9, 1.2, 6.6, .9), (-.3, 0, -.3, .3, 2.4, .3))

# ---- bathroom, bedroom, attic
def duck():
    y = plastic('#ffc928'); o = plastic('#ee7a2a'); k = plastic(INK); m = ball(1.3, y, 16, 9, ry=.85).scale(1, 1, 1.2) + ball(.82, y, 14, 9).at(0, 1.25, .75) + ball(.42, o, 10, 6, ry=.14).scale(1, 1, 1.3).at(0, 1.72, 1.6) + extrude([(-.5, 0), (.5, 0), (0, .9)], .25, y, bevel=.06).rot('x', -50).at(0, .85, -1.3)
    for s in (-1, 1): m += ball(.13, k, 8, 6).at(.36 * s, 1.95, 1.4) + ball(.62, y, 10, 6, ry=.4).scale(.35, 1, 1.15).at(1.18 * s, .65, -.15)
    return m + torus(.72, .16, knit(RED), 14, 6).at(0, 1.38, .62) + extrude([(-.17, 0), (.17, 0), (.24, -.8), (-.12, -.8)][::-1], .1, knit(RED)).rot('x', -20).at(.35, 1.35, 1.35)
def slipper():
    p = plush('#e9a3b4'); w = plush('#fff4ea'); k = painted(INK); m = ball(1.0, p, 14, 8, ry=.75).scale(1, 1, 1.25).at(0, 0, .85) + box(1.7, .22, 3.7, w, .1).at(0, 0, 0) + torus(.72, .27, w, 14, 6).scale(1.05, 1, 1.25).at(0, .62, -.75) + ball(.2, painted('#d8737c'), 7, 5).at(0, .85, 2.0) + ball(.3, w, 8, 6).at(0, .35, -1.95)
    for s in (-1, 1): m += ball(.13, k, 7, 5).at(.38 * s, 1.02, 1.72) + (extrude([(-.25, 0), (.25, 0), (.36, .9), (.18, 1.6), (0, 1.75), (-.18, 1.6), (-.36, .9)], .2, p, bevel=.05) + extrude([(-.13, .2), (.13, .2), (.18, .9), (0, 1.45), (-.18, .9)], .04, w).at(0, 0, .2)).rot('x', -28).rot('z', -14 * s).at(.36 * s, 1.25, .9)
    return m.solid((-.8, 0, .1, .8, 1.3, 1.8), (-.8, 0, -1.6, .8, .7, .1))
def alarm_clock():
    r = painted(TEAL); b = brass(); face = disc(.82, porcelain(), 16).rot('x', 90); m = cylinder(1.0, .7, r, 18, bevel=.08).rot('x', 90).at(0, 1.25, -.35) + face.at(0, 1.25, .38) + torus(.86, .08, b, 18, 5).rot('x', 90).at(0, 1.25, .37)
    m += S([box(.06, .15, .03, painted(INK)).at(0, .6, 0).rot('z', 30 * i).at(0, 1.25, .4) for i in range(12)]) + box(.09, .5, .03, painted(INK)).rot('z', -60).at(0, 1.25, .42) + box(.07, .68, .03, painted(INK)).rot('z', 25).at(0, 1.25, .44)
    for s in (-1, 1): m += dome(.42, b, 10, 4).rot('z', -32 * s).at(.62 * s, 2.1, 0) + tube([(.55 * s, .5, 0), (.85 * s, 0, .1)], .1, b, 5)
    return m + torus(.35, .06, b, 10, 5).rot('x', 90).at(0, 2.3, 0)
def rocking_horse():
    w = painted(CREAM).dots(painted('#a98f6e'), 9, 2.2); r = painted(RED); m = ball(1.0, w, 12, 8, ry=.95).scale(.9, 1, 1.75).at(0, 2.1, 0)
    m += tube(curve([(0, 3.3, 1.2), (0, 4.4, 1.9), (0, 5.1, 2.3)], 4), .55, w, 8, radii=None) + ball(.55, w, 10, 7, ry=.5).scale(.85, 1, 1.6).at(0, 4.55, 2.75) + torus(.52, .09, r, 12, 5).rot('x', 60).at(0, 4.75, 3.05) + box(1.7, .22, 1.4, r, .08).at(0, 3.85, -.1)
    for x in (-.62, .62):
        for z, d in ((1.15, .7), (-1.15, -.7)): m += tube([(x, 2.5, z), (x * 1.25, .55, z + d)], .2, w, 6)
        m += sweep([(-.12, -.14), (.12, -.14), (.12, .14), (-.12, .14)], [(x * 1.3, .2 + .055 * z * z, z) for z in np.linspace(-3.1, 3.1, 9)], painted(TEAL)) + extrude([(-.12, 0), (.14, 0), (0, .45)], .1, w).at(x * .4, 5.35, 2.35) + ball(.09, painted(INK), 6, 5).at(x * .78, 4.95, 2.95)
    m += S([ball(.26, wool(MUST), 6, 5).at(0, 3.45 + i * .38, .95 + i * .2) for i in range(6)]) + tube(curve([(0, 3.1, -1.6), (0, 3.0, -2.3), (0, 1.9, -2.6)], 4), .2, wool(MUST), 6) + box(.12, .12, 3, painted(TEAL)).rot('y', 90).scale(.55, 1, 1).at(0, .35, 0); return m.solid((-.9, 1.9, -1.6, .9, 4, 1.6), (-.6, 3.9, 1.2, .6, 5.5, 3.4), (-.9, 0, -2.2, .9, 1.9, 2.2))
def knob(): b = brass(); return cylinder(.34, .08, b, 12).rot('x', 90) + cylinder(.1, .35, b, 8).rot('x', 90) + ball(.3, gold(), 10, 7).at(0, -.3, .5)

# ---- pictures, drawn here
def portrait(kind):
    W, H = 40, 52; im = Image.new('RGB', (W, H), ('#3f6f6b', '#8b3a46', '#c98f35')[kind]); d = ImageDraw.Draw(im); q = np.random.default_rng(kind + 4); fur, sh = (('#d98a3d', '#a85a24'), ('#8f8f9c', '#666676'), ('#f1e6d2', '#c9b79a'))[kind]
    for _ in range(260): x, y = q.integers(0, W), q.integers(0, H); c = im.getpixel((int(x), int(y))); d.point((int(x), int(y)), tuple(max(0, v - 14) for v in c))
    d.ellipse([7, 33, 33, 62], fill=('#c0392f', '#dfa22c', '#1f8a86')[kind])                       # jumper
    for y in range(36, 52, 4): d.line([(9, y), (31, y)], fill='#f2ead6')
    d.polygon([(9, 20), (11, 6), (18, 13)], fill=fur); d.polygon([(31, 20), (29, 6), (22, 13)], fill=fur); d.polygon([(11, 16), (12, 10), (15, 14)], fill='#e9a0a0'); d.polygon([(29, 16), (28, 10), (25, 14)], fill='#e9a0a0'); d.ellipse([8, 11, 32, 34], fill=fur)
    for x in (17, 20, 23): d.line([(x, 12), (x, 16)], fill=sh)
    for y in (24, 27): d.line([(8, y), (11, y)], fill=sh); d.line([(29, y), (32, y)], fill=sh)
    for x in (14, 24): d.rectangle([x, 20, x + 2, 23], fill='#2b2440'); d.point((x, 20), '#ffffff')
    d.ellipse([15, 25, 25, 32], fill='#fff4e0'); d.rectangle([19, 25, 21, 26], fill='#d8737c'); d.line([(20, 27), (20, 29)], fill='#7a4a3a')
    if kind == 0: d.ellipse([11, 17, 19, 26], outline='#e8c04a'); d.ellipse([21, 17, 29, 26], outline='#e8c04a')
    if kind == 1: d.rectangle([12, 4, 28, 9], fill='#2b2440'); d.rectangle([9, 9, 31, 11], fill='#2b2440'); d.rectangle([12, 8, 28, 8], fill='#c0392f')
    if kind == 2: d.arc([6, 4, 34, 36], 180, 360, fill='#c0392f', width=3); d.polygon([(16, 35), (20, 38), (24, 35), (24, 41), (20, 38), (16, 41)], fill='#c0392f')
    return np.array(im.convert('RGBA'))
def frame(kind):
    w, hh = 2.5, 3.25; g = gold() if kind != 1 else wood('#4a2c1a'); m = quad([(-w / 2, 0, .06), (w / 2, 0, .06), (w / 2, hh, .06), (-w / 2, hh, .06)], Pic(portrait(kind), fit=True))
    return m + S([box(w + .7, .36, .3, g, .07).at(0, y, .15) for y in (-.33, hh - .03)]) + S([box(.36, hh + .1, .3, g, .07).at(x, -.05, .15) for x in (-w / 2 - .17, w / 2 + .17)])
def pendant(col):
    """Ceiling lamp, the origin is where the cord meets the ceiling; five blocks long."""
    f = fabric(col).stripes(fabric(CREAM), 2, 14); m = lathe([(.55, -2.9), (1.5, -3.3), (2.3, -4.3)], f, 18) + lathe([(2.25, -4.3), (1.45, -3.35), (.5, -2.95)], bulb(), 18) + torus(2.3, .1, wool(CREAM), 18, 5).at(0, -4.3, 0) + ball(.6, bulb(), 10, 7).at(0, -4.5, 0) + cylinder(.6, .25, brass(), 12).at(0, -2.95, 0) + tube([(0, 0, 0), (0, -2.8, 0)], .06, painted(INK), 5) + cylinder(.5, .2, brass(), 12).at(0, -.2, 0)
    return m + S([tube([(2.3 * math.cos(a), -4.3, 2.3 * math.sin(a)), (2.3 * math.cos(a), -4.75, 2.3 * math.sin(a))], .08, wool(CREAM), 4, radii=[.05, .1]) for a in [tau * i / 18 for i in range(18)]])
def doily():
    """Crocheted lace, hanging a little over the edge of whatever it lies on."""
    N = 56; y, x = np.mgrid[0:N, 0:N] - (N - 1) / 2; d = np.hypot(x, y); t = np.arctan2(y, x); a = np.zeros((N, N, 4), np.uint8); edge = 25 + 2.4 * np.abs(np.sin(t * 8)); on = (d < edge) & ~((np.abs(d % 7 - 3.5) < 1.6) & (np.abs(np.sin(t * (8 + 4 * (d // 14)))) > .55) & (d > 5))
    a[on] = (246, 240, 226, 255); a[on & (np.abs(d % 7) < 1)] = (222, 212, 192, 255); a[(d < 4) & on] = (229, 138, 160, 255); r = 1.75
    return quad([(-r, 0, r), (r, 0, r), (r, 0, -r), (-r, 0, -r)], Pic(a, fit=True, mode='cutout')).twosided()
def raindrops():
    W, H = 112, 112; a = np.zeros((H, W, 4), np.uint8); q = np.random.default_rng(5)
    for _ in range(120):
        x, y = q.integers(1, W - 2), q.integers(0, H - 14); n = int(q.integers(1, 3)); a[y:y + n + 1, x] = (205, 228, 245, 150); a[y + n, x] = (240, 250, 255, 210)
        if q.random() < .3: k = int(q.integers(4, 13)); a[max(0, y - k):y, x] = (170, 200, 225, 70)
    return quad([(-3.5, 0, 0), (3.5, 0, 0), (3.5, 7, 0), (-3.5, 7, 0)], Pic(a, fit=True, mode='translucent')).twosided()

def main():
    k = Kit('grandma')
    for n, m in dict(cat_bed=cat_bed(), rocking_chair=rocking_chair(), chair_feet=chair_feet(), teapot=teapot(), teacup=teacup(), yarn_red=yarn(RED), yarn_teal=yarn(TEAL), yarn_mustard=yarn(MUST), needles=needles(), lampshade=lampshade(), spectacles=spectacles(), bunting=bunting(), train=train(), track=track(),
                     gramophone=gramophone(), chandelier=chandelier(), kettle=kettle(), bowl=bowl(), rolling_pin=rolling_pin(), pie=pie(), sewing_machine=sewing_machine(), button_red=button(RED), button_teal=button(TEAL), button_mustard=button(MUST, 2), scissors=scissors(), dress_form=dress_form(), cat=cat(), pendulum=pendulum(), clock_face=clock_face(), clock_crown=clock_crown(),
                     duck=duck(), slipper=slipper(), alarm_clock=alarm_clock().solid((-.95, 0, -.35, .95, 2.4, .4)), rocking_horse=rocking_horse(), knob=knob(), portrait_0=frame(0), portrait_1=frame(1), portrait_2=frame(2), doily=doily(), raindrops=raindrops(), pendant_teal=pendant(TEAL), pendant_pink=pendant(PINK), pendant_red=pendant(RED), pendant_mustard=pendant(MUST)).items():
        k.add(n, m, 'skin' if n in ('rocking_horse', 'dress_form') else None, most=90, ground=n not in ('pendulum', 'clock_face', 'bunting', 'chandelier', 'knob', 'duck', 'raindrops', 'portrait_0', 'portrait_1', 'portrait_2', 'lampshade', 'pendant_teal', 'pendant_pink', 'pendant_red', 'pendant_mustard'))
    k.write()
if __name__ == '__main__': main()
