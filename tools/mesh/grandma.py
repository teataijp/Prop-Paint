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
def pendulum():
    b = brass(); return box(.14, 5.2, .1, wood('#5a3620')).at(0, -5.2, 0) + cylinder(.85, .22, gold(), 20, bevel=.05).rot('x', 90).at(0, -5.7, -.11) + cylinder(.5, .1, painted(RED), 16).rot('x', 90).at(0, -5.7, .1) + box(.5, .5, .24, b, .04).at(0, -.25, 0) + cylinder(.16, .5, b, 8).at(0, -6.9, 0)
def teapot():
    k = knit(RED).band(knit(CREAM), .75, 1.05).band(knit(MUST), 1.3, 1.5).band(knit(CREAM), 1.75, 2.0); p = porcelain()
    m = lathe([(.5, 2.55), (1.05, 2.4), (1.45, 1.9), (1.6, 1.25), (1.4, .55), (.95, .12), (.9, 0)], k, 18) + lathe([(.05, 3.1), (.3, 3.0), (.52, 2.72), (.56, 2.5)], p, 14) + ball(.3, knit(TEAL), 10, 7).at(0, 2.95, 0)
    m += tube(curve([(1.35, .95, 0), (2.05, 1.15, 0), (2.3, 1.9, 0), (2.75, 2.4, 0)], 5), .26, p, 9) + tube(curve([(-1.35, 2.05, 0), (-2.2, 2.2, 0), (-2.4, 1.4, 0), (-1.45, .7, 0)], 6), .15, p, 7); return m.solid((-1.4, 0, -1.4, 1.4, 2.6, 1.4))
def teacup():
    p = porcelain(); t = p.band(painted(TEAL), .62, .74); return lathe([(.92, .02), (1.0, .12), (.7, .06), (0, .05)], p, 16) + disc(1.0, p, 16, False, .01) + lathe([(.62, .95), (.58, .5), (.38, .18), (.3, .1)], t, 14) + lathe([(.3, .16), (.52, .5), (.57, .95), (.62, .95)], p, 14) + disc(.55, glass('#a8551c', .95), 14, True, .8) + torus(.22, .055, p, 10, 5).rot('x', 90).at(.74, .32, 0).solid((-.6, 0, -.6, .6, .94, .6))
def yarn(col):
    d = wool(col); w = Mat(ramp(col, 8, .11), lambda c: np.array([.9, .3, -1.2])[(c.v + (c.f % 3) * (c.u // 2)) % 3], edge=0, dith=.2); b = ball(1, w, 14, 9)
    for i, (ax, a) in enumerate((('x', 20), ('z', 65), ('x', 110), ('z', -35), ('x', 70))): b += torus(1.0, .06, d, 18, 4).rot(ax, a).yaw(i * 37).at(0, 1, 0)
    path = curve([(.8, .3, .5), (1.3, .05, .9), (1.8, .05, .3), (2.5, .05, .9), (2.2, .05, 1.8), (3.2, .05, 2.1), (3.9, .05, 1.5)], 5); return (b + tube(path, .055, d, 4)).solid((-.75, 0, -.75, .75, 1.7, .75))
def lampshade():
    f = fabric('#e9b64f').stripes(fabric('#c0392f'), 3, 21).copy(mode='glow'); inner = bulb(); m = lathe([(1.5, 3.1), (2.7, .35)], f, 18) + lathe([(2.6, .35), (1.42, 3.05)], inner, 18) + torus(1.5, .1, brass(), 18, 5).at(0, 3.05, 0) + torus(2.7, .11, brass(), 18, 5).at(0, .3, 0)
    m += S([tube([(2.7 * math.cos(a), .3, 2.7 * math.sin(a)), (2.72 * math.cos(a), -.22, 2.72 * math.sin(a))], .09, wool(CREAM), 4, radii=[.6, 1.2]) for a in [tau * i / 24 for i in range(24)]]); return m + ball(.55, inner, 10, 7).at(0, .9, 0) + tube([(0, -.6, 0), (0, 3.4, 0)], .09, brass(), 6) + ball(.2, brass(), 8, 6).at(0, 3.3, 0) + S([tube([(0, 3.2, 0), (1.5 * math.cos(a), 3.1, 1.5 * math.sin(a))], .05, brass(), 4) for a in (0, tau / 3, tau * 2 / 3)]) # three wires carry the shade
def kettle():
    c = painted(TEAL).dots(painted(CREAM), 8, 2); m = lathe([(.55, 1.65), (1.1, 1.35), (1.3, .7), (1.2, .1), (1.1, 0)], c, 16) + lathe([(.08, 1.95), (.3, 1.85), (.6, 1.65)], painted(CREAM), 12) + ball(.16, painted(RED), 8, 6).at(0, 1.9, 0)
    return (m + tube(curve([(1.1, .6, 0), (1.7, .95, 0), (1.95, 1.6, 0)], 4), .2, c, 8) + tube(curve([(-.95, 1.3, 0), (-.7, 2.5, 0), (.7, 2.5, 0), (.95, 1.3, 0)], 6), .12, wood('#5a3620', plank=0), 6)).solid((-1, 0, -1, 1, 1.6, 1))
def sewing_machine():
    bl = painted('#23222c'); g = gold(); w = wood('#8a4f2b'); scroll = bl.on(lambda c: (np.abs(np.sin(c.u * .34) * 3 + 8 - c.v % 16) < 1.1) & (c.nz ** 2 > .5), g)
    m = box(8.6, .5, 3.6, w, .1) + box(8.0, .22, 3.0, bl, .06).at(0, .5, 0) + box(2.2, .06, 1.5, metal('#c9ced6')).at(-2.7, .72, .2)
    arm = extrude([(3.4, .7), (3.4, 4.2), (2.9, 4.95), (1.8, 5.15), (-2.6, 5.0), (-3.5, 4.7), (-3.7, 4.1), (-3.7, 2.7), (-2.2, 2.7), (-2.1, 3.55), (-1.3, 3.8), (.9, 3.7), (1.45, 3.1), (1.5, 1.6), (1.1, .7)][::-1], 1.7, scroll, side=bl, bevel=.16).at(0, 0, -.85)
    m += arm + tube([(-2.95, 2.7, 0), (-2.95, 1.0, 0)], .11, metal('#c9ced6'), 6) + box(.9, .1, .6, metal('#c9ced6'), .03).at(-2.95, .82, .1) + cylinder(.28, .35, g, 10).at(-3.1, 4.75, 0)
    wh = torus(1.15, .17, bl, 18, 6).rot('x', 90) + S([box(.14, 2.1, .08 + .03 * i, bl).at(0, -1.05, 0).rot('z', 60 * i) for i in range(3)]) + cylinder(.28, .4, g, 10).rot('x', 90).at(0, 0, -.2) + cylinder(.16, .4, bl, 8).rot('x', 90).at(0, 0, -.5); m += wh.rot('y', 90).at(3.75, 3.7, 0)
    m += cylinder(.2, 1.2, wood('#c4915a', plank=0), 8).at(.6, 5.05, 0) + cylinder(.42, .85, rope(RED), 10).at(.6, 5.2, 0) + tube([(.6, 5.9, .35), (-3.0, 4.95, .6), (-3.0, 1.0, .12)], .025, wool(RED), 3)
    return m.solid((-4.3, 0, -1.8, 4.3, .7, 1.8), (1.2, .7, -.85, 3.4, 5, .85), (-3.7, 2.8, -.85, 1.2, 5, .85))
def duck():
    y = plastic('#ffc928'); o = plastic('#ee7a2a'); k = plastic(INK); m = ball(1.3, y, 16, 9, ry=.85).scale(1, 1, 1.2) + ball(.82, y, 14, 9).at(0, 1.25, .75) + ball(.42, o, 10, 6, ry=.14).scale(1, 1, 1.3).at(0, 1.72, 1.6) + extrude([(-.5, 0), (.5, 0), (0, .9)], .25, y, bevel=.06).rot('x', -50).at(0, .85, -1.3)
    for s in (-1, 1): m += ball(.13, k, 8, 6).at(.36 * s, 1.95, 1.4) + ball(.62, y, 10, 6, ry=.4).scale(.35, 1, 1.15).at(1.18 * s, .65, -.15)
    return m + torus(.72, .16, knit(RED), 14, 6).at(0, 1.38, .62) + extrude([(-.17, 0), (.17, 0), (.24, -.8), (-.12, -.8)][::-1], .1, knit(RED)).rot('x', -20).at(.35, 1.35, 1.35).solid((-1.2, 0, -1.5, 1.2, 1.5, 1.4), (-.75, 1.5, 0, .75, 2.85, 1.5))
def slipper():
    p = plush('#e9a3b4'); w = plush('#fff4ea'); k = painted(INK); m = ball(1.0, p, 14, 8, ry=.75).scale(1, 1, 1.25).at(0, 0, .85) + box(1.7, .22, 3.7, w, .1).at(0, 0, 0) + torus(.72, .27, w, 14, 6).scale(1.05, 1, 1.25).at(0, .62, -.75) + ball(.2, painted('#d8737c'), 7, 5).at(0, .85, 2.0) + ball(.3, w, 8, 6).at(0, .35, -1.95)
    for s in (-1, 1): m += ball(.13, k, 7, 5).at(.38 * s, 1.02, 1.72) + (extrude([(-.25, 0), (.25, 0), (.36, .9), (.18, 1.6), (0, 1.75), (-.18, 1.6), (-.36, .9)], .2, p, bevel=.05) + extrude([(-.13, .2), (.13, .2), (.18, .9), (0, 1.45), (-.18, .9)], .04, w).at(0, 0, .2)).rot('x', -28).rot('z', -14 * s).at(.36 * s, 1.25, .9)
    return m.solid((-.8, 0, .1, .8, 1.3, 1.8), (-.8, 0, -1.6, .8, .7, .1))
def alarm_clock():
    r = painted(TEAL); b = brass(); face = disc(.82, porcelain(), 16).rot('x', 90); m = cylinder(1.0, .7, r, 18, bevel=.08).rot('x', 90).at(0, 1.25, -.35) + face.at(0, 1.25, .38) + torus(.86, .08, b, 18, 5).rot('x', 90).at(0, 1.25, .37)
    m += S([box(.06, .15, .03, painted(INK)).at(0, .6, 0).rot('z', 30 * i).at(0, 1.25, .4) for i in range(12)]) + box(.09, .5, .03, painted(INK)).rot('z', -60).at(0, 1.25, .42) + box(.07, .68, .03, painted(INK)).rot('z', 25).at(0, 1.25, .44)
    for s in (-1, 1): m += dome(.42, b, 10, 4).rot('z', -32 * s).at(.62 * s, 2.1, 0) + tube([(.55 * s, .5, 0), (.85 * s, 0, .1)], .1, b, 5)
    return m + torus(.35, .06, b, 10, 5).rot('x', 90).at(0, 2.3, 0).solid((-1., .04, -.36, 1., 2.4, .4))
def knob(): b = brass(); return cylinder(.34, .08, b, 12).rot('x', 90) + cylinder(.1, .33, b, 8).rot('x', 90).at(0, 0, .03) + ball(.3, gold(), 10, 7).at(0, -.3, .5)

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
    f = fabric(col).stripes(fabric(CREAM), 2, 14); m = lathe([(.55, -2.9), (1.5, -3.3), (2.3, -4.3)], f, 18) + lathe([(2.25, -4.3), (1.45, -3.35), (.5, -2.95)], bulb(), 18) + torus(2.3, .1, wool(CREAM), 18, 5).at(0, -4.3, 0) + ball(.6, bulb(), 10, 7).at(0, -4.5, 0) + cylinder(.6, .25, brass(), 12).at(0, -2.95, 0) + cylinder(.2, .75, brass(), 8).at(0, -3.6, 0) + tube([(0, -.1, 0), (0, -2.8, 0)], .06, painted(INK), 5) + cylinder(.5, .2, brass(), 12).at(0, -.2, 0)
    return m + S([tube([(2.3 * math.cos(a), -4.3, 2.3 * math.sin(a)), (2.3 * math.cos(a), -4.75, 2.3 * math.sin(a))], .08, wool(CREAM), 4, radii=[.6, 1.25]) for a in [tau * i / 18 for i in range(18)]])
def dial():
    """Hands and bezel of the clock, five blocks across, front to +z, centre at the origin."""
    ink = iron(); hand = lambda l, w: extrude([(-w * .4, -.3), (w * .4, -.3), (w, l * .55), (0, l), (-w, l * .55)], .06, ink)
    return hand(1.15, .16).rot('z', -58).at(0, 0, .06) + hand(1.8, .11).rot('z', -4).at(0, 0, .15) + cylinder(.2, .26, gold(), 12).rot('x', 90).at(0, 0, .02)
def egg_cup():
    p = porcelain(); return lathe([(.34, .42), (.3, .28), (.1, .2), (.1, .1), (.28, 0)], painted(TEAL), 14) + disc(.33, p, 14, True, .4) + ball(.24, plaster('#eec9a2'), 14, 9, ry=.31).at(0, .24, 0).solid((-.3, 0, -.3, .3, .85, .3))

def main():
    k = Kit('grandma')
    for n, m in dict(cat=cat(), teapot=teapot(), teacup=teacup(), egg_cup=egg_cup(), yarn=yarn(RED), yarn_teal=yarn(TEAL), lampshade=lampshade(), pendant=pendant(CREAM), kettle=kettle(), sewing_machine=sewing_machine(), pendulum=pendulum(), dial=dial(), duck=duck(), slipper=slipper(), alarm_clock=alarm_clock(), knob=knob(), portrait=frame(0), portrait_1=frame(1), portrait_2=frame(2)).items():
        if n not in ('pendulum', 'dial', 'pendant', 'knob', 'portrait', 'portrait_1', 'portrait_2'): m = m.at(0, -m.bounds()[0][1], 0)      # everything stands on y = 0
        k.add(n, m, ground=n not in ('pendulum', 'dial', 'pendant', 'knob', 'duck', 'portrait', 'portrait_1', 'portrait_2', 'lampshade'))
    k.write()
if __name__ == '__main__': main()
