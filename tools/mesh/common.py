#!/usr/bin/env python3
"""Shared scenery pieces, usable from every map: assets/paintedprophunt/scenery/common. The functions take sizes and colours, so a map can also make its own version:
  from common import *;  k.add('frame_big', picture_frame(6, 4, 'baroque'))        python3 tools/mesh/common.py writes the library."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *
INK, RED, TEAL, MUSTARD, PAPER, WINE, NAVY, WALNUT = '#2a2733', '#d8433b', '#1f8a86', '#e5a92f', '#f2eadb', '#8a1a2c', '#2b3f63', '#6b4027'

# ---- barrier
def stanchion(mat=None):
    b = mat or brass(); d = iron()
    m = lathe([(.0, .13), (.05, .125), (.14, .085), (.2, .05), (.215, .035), (.215, 0), (0, 0)], [b, b, b, b, d, d], 14) + lathe([(.028, .94), (.028, .12)], b, 8) + lathe([(.0, 1.1), (.035, 1.09), (.055, 1.055), (.035, 1.02), (.03, 1.), (.06, .985), (.06, .9), (.034, .88), (.028, .86)], b, 10)
    for a in range(4): m += torus(.026, .009, b, 6, 4).rot('x', 90).at(0, .925, .075).rot('y', 90 * a)
    return m.scale(1, .91, 1)   # one block high
def velvet_rope(l=2., col=WINE, drop=.26):
    b = brass(); r = velvet(col); y = .842; e = l / 2 - .121; P = sag((-e + .11, y - .02, 0), (e - .11, y - .02, 0), drop, 12); m = tube(P, .042, r, 8, caps=False)
    for s in (-1, 1): d = P[1] - P[0]; c = lathe([(0, .12), (.02, .115), (.022, .095), (.05, .085), (.055, .0), (.043, -.02)], b, 8).aim((-d[0], -d[1], 0)).at(*P[0]); c += tube([(-e + .02, y + .02, 0), (-e - .015, y + .025, 0), (-e - .025, y, 0), (-e, y - .015, 0)], .009, b, 4); m += c if s < 0 else c.mirror('x')
    return m
# ---- frames
def picture_frame(w, h, style='baroque', back=None):
    """Opening w x h blocks. The rails add .1 to .35 per side. Styles: baroque, classic, modern, white, rustic, poster."""
    if style == 'modern': m = frame(w, h, [(-.02, .066), (-.02, .1), (.05, .1), (.05, 0)], painted('#26242c', edge=1.6))
    elif style == 'white': m = frame(w, h, [(-.02, .066), (0, .085), (.12, .1), (.14, .08), (.14, 0)], [gold(), painted(PAPER), painted(PAPER), painted(PAPER)])
    elif style == 'poster': m = frame(w, h, [(-.03, .066), (-.03, .085), (.03, .085), (.03, 0)], brass())
    elif style == 'classic': g, d = gold(), wood(WALNUT, 'u'); m = frame(w, h, [(-.03, .066), (0, .1), (.03, .085), (.05, .08), (.1, .13), (.17, .14), (.21, .08), (.21, 0)], [g, g, d, d, d, d, d])
    elif style == 'rustic':
        d = wood('#8a6038', 'u'); e = wood('#7d5530'); m = sum((box(w + .5, .17, .09, d, .02, at=(0, y, .045)) for y in (0, h + .17)), Mesh()) + sum((box(.17, h + .04, .07, e, .02, at=(x, .15, .035)) for x in (-w / 2 - .085, w / 2 + .085)), Mesh()); n = iron()
        for x in (-w / 2 - .085, w / 2 + .085):
            for y in (.085, h + .255): m += cylinder(.022, .02, n, 6).rot('x', 90).at(x, y, .085)
        return m.jitter(.008).map(lambda p: np.maximum(p, (-99, -99, 0)), False, turns=False)
    else:
        g, r = gold(), Mat(gold().ramp * .8 + rgb(WINE) * .06, gold().field, edge=.8, ao=4.5); o = .3; bead = g.on(lambda c: c.u % 3 == 2, Mat(rgb('#6b3a12'), edge=0))
        m = frame(w, h, [(-.03, .066), (0, .105), (.035, .105), (.06, .07), (.13, .08), (.2, .17), (.26, .19), (.3, .14), (.3, 0)], [g, bead, g, r, r, g, g, g]); L = leaf_scroll(g)
        for sx, a in ((1, 0), (-1, 1)):
            for sy in (0, 1):
                c = L.rot('z', 45).at(-w / 2 - .15, o + h + .15, .13); c = c.mirror('x') if sx > 0 else c; c = c.mirror('y', o + h / 2) if not sy else c; m += c
        crest = shell(g).at(0, o + h + .17, .14); m += crest + crest.mirror('y', o + h / 2)
        if h > 1.6: s = shell(g, .8); m += s.rot('z', 90).at(-w / 2 - .17, o + h / 2, .14) + s.rot('z', -90).at(w / 2 + .17, o + h / 2, .14)
    m = m.drop(lambda c, n: n[2] < -.5 and c[2] < .16) # nobody sees the wall side
    if back: m += quad([(-w / 2 - .02, m.bounds()[0][1] + .1, .02), (w / 2 + .02, m.bounds()[0][1] + .1, .02), (w / 2 + .02, m.bounds()[1][1] - .1, .02), (-w / 2 - .02, m.bounds()[1][1] - .1, .02)], back)
    return m
def shell(mat, s=1.):
    """Fan of petals, the middle ornament of a rail."""
    m = Mesh()
    for i in range(5): a = -60 + 30 * i; l = (.17, .21, .25, .21, .17)[i] * s; m += lathe([(0, l), (.034 * s, l * .72), (.014 * s, 0)], mat, 5).scale(1, 1, .8, False).rot('x', 12).rot('z', -a)
    return m + sphere(.05 * s, mat, 6, 4) + tube(curve([(.05 * s, -.02, 0), (.16 * s, -.05, .01), (.27 * s, .0, 0), (.25 * s, .06 * s, 0), (.2 * s, .04 * s, 0)], 2), .024 * s, mat, 4, radii=[1.1] * 5 + [1, .8, .6, .4]).both('x')
def leaf_scroll(mat):
    """Corner ornament pointing up."""
    m = shell(mat, .85)
    for x in (1, -1): m += tube([(x * p[0], p[1], p[2]) for p in curve([(0, .02, 0), (.12, -.02, .01), (.22, -.12, 0), (.2, -.2, 0), (.13, -.19, 0), (.13, -.14, 0)], 2)], .028, mat, 4, radii=[1.2, 1.2, 1.1, 1, 1, .9, .9, .8, .7, .6, .5])
    return m
# ---- lamps, hanging from y = 0 downwards
def hang(m): """Top edge exactly at y = 0."""; return m.at(0, -m.bounds()[1][1], 0)
def _cable(l, r=.014): return tube([(0, 0, 0), (0, -l, 0)], r, Mat(INK, edge=0, rough=.6), 5, caps=False) + lathe([(.0, 0), (.09, 0), (.08, -.03), (.02, -.06)], brass(), 8).drop(lambda c, n: n[1] > .9)
def lamp_dome(l=1.2, col=TEAL, r=.42):
    """Enamelled workshop lamp."""
    e, w = painted(col, edge=1.8), Mat(ramp('#fff3cf', 8, .04), mode='glow', ao=0, edge=0, rough=.1); p = [(.05, 0), (.07, -.05), (.1, -.09), (.2, -.13), (.32, -.22), (r - .02, -.33), (r, -.37), (r, -.4)]
    m = lathe([(.0, .02), (.04, .02), (.05, 0)] + p[1:], [brass(), brass(), brass()] + [e] * (len(p) - 1), 14); inner = lathe([(r, -.4), (r - .03, -.4), (r - .05, -.33), (.28, -.22), (.12, -.14), (0, -.12)], [e, w, w, w, w], 14); return _cable(l) + (m + inner + sphere(.09, bulb(), 8, 6).at(0, -.27, 0)).at(0, -l, 0)
def lamp_globe(l=1., r=.26):
    b = brass(); m = lathe([(.0, .1), (.03, .1), (.05, .06), (.11, .03), (.12, -.02), (.1, -.03)], b, 10) + sphere(r, Mat(bulb('#ffdf9a').ramp, lambda c: 1.6 - 9 * np.abs(c.y + l + .1 + r * .7) + (h(c.u, c.v, 2) - .5) * .5, mode='glow', edge=0, ao=0), 12, 8).at(0, -r * .96, 0) + torus(r * 1.02, .018, b, 14, 4).at(0, -r * .96, 0) + lathe([(.05, -2 * r + .03), (.03, -2 * r - .02), (0, -2 * r - .06)], b, 8); return _cable(l) + m.at(0, -l - .1, 0)
def lamp_cage(l=.9):
    d = iron(); m = lathe([(0, .16), (.06, .15), (.08, .1), (.1, .02), (.16, -.02), (.16, -.05), (0, -.05)], painted('#c9a227', edge=2), 10) + sphere(.09, bulb(), 8, 6, .13).at(0, -.17, 0)
    for i in range(6): a = tau * i / 6; m += tube([(r * sin(a), y, r * cos(a)) for r, y in ((.14, -.05), (.165, -.16), (.14, -.3), (.05, -.38), (0, -.39))], .011, d, 4)
    return _cable(l) + (m + torus(.166, .011, d, 12, 4).at(0, -.17, 0)).at(0, -l - .1, 0)
def lamp_paper(l=.8, col='#e8573f', r=.38):
    """Paper lantern with ribs and a tassel."""
    n = 7; prof = []
    for i in range(n * 2 + 1): t = i / (n * 2); q = r * math.sqrt(max(.1, 1 - (2 * t - 1) ** 2)) * (1 if i % 2 else .93); prof.append((q, -.78 * r * 2 * t))
    c = rgb(col); g = Mat(np.array([np.clip(mixc(c * .6, mixc(c, '#ffd070', .5), i / 7), 0, 1) for i in range(8)]), lambda c_: 2.6 * (1 - np.abs(c_.y + l + .06 + .78 * r) / (.8 * r)) - 2.2 + (h(c_.u, c_.v, 3) - .5) * .7, mode='glow', edge=0, ao=0)
    m = lathe(prof, g, 12, 100) + lathe([(0, .05), (.13, .04), (.13, -.02), (.12, -.03)], painted(INK), 10) + lathe([(r * .33, -.78 * r * 2 + .02), (.13, -.78 * r * 2 - .03), (0, -.78 * r * 2 - .03)], painted(INK), 10); y = -.78 * r * 2 - .03
    m += tube([(0, y, 0), (0, y - .08, 0)], .012, rope(MUSTARD), 4) + lathe([(0, y - .07), (.035, y - .1), (.03, y - .14), (.055, y - .32), (0, y - .32)], fabric(MUSTARD).stripes(fabric('#b97a1c'), 1), 8); return _cable(l) + m.at(0, -l - .06, 0)
def chandelier(l=.8, arms=6):
    g, b = gold(), bulb('#ffe2a0'); m = lathe([(0, .1), (.03, .08), (.05, .0), (.03, -.08), (.09, -.18), (.13, -.27), (.09, -.36), (.04, -.4), (.1, -.47), (.07, -.54), (0, -.62)], g, 10); a = tube(curve([(0, -.3, .1), (0, -.44, .3), (0, -.42, .55), (0, -.24, .66)], 4), .026, g, 6) + tube(curve([(0, -.05, .04), (0, .02, .2), (0, -.1, .3), (0, -.2, .22)], 3), .016, g, 5)
    a += lathe([(0, 0), (.1, .015), (.1, 0), (.04, -.04), (0, -.05)], g, 8).at(0, -.2, .66) + cylinder(.032, .16, plaster('#f7efdb'), 6).at(0, -.2, .66) + lathe([(0, .13), (.02, .08), (.034, .035), (0, 0)], b, 6).at(0, -.05, .66) + lathe([(0, 0), (.02, -.04), (.026, -.08), (0, -.12)], glass('#dff3f7', .5), 5).at(0, -.26, .66); return chain((0, 0, 0), (0, -l, .0001), 0, brass(), .13, .014) + (m + a.radial(arms)).at(0, -l - .1, 0)
# ---- festive
def bunting(l=6., drop=.5, cols=(RED, MUSTARD, TEAL, PAPER, NAVY), size=.42):
    P = sag((-l / 2, 0, 0), (l / 2, 0, 0), drop, 24); m = tube(P, .016, rope('#e9dfc6'), 4); n = int(l / (size * 1.12)); L = lambda t: V(-l / 2 + l * t, -4 * drop * t * (1 - t), 0)
    for i in range(n):
        a, b = L((i + .06) / n), L((i + .94) / n); mid = (a + b) / 2; k = .05 * (1 if i % 2 else -1); c = cols[i % len(cols)]; mt = fabric(c); mt = mt.dots(fabric(PAPER), 5, 1.2) if i % 5 in (0, 2) and c != PAPER else mt.band(fabric(mixc(c, '#ffffff', .55)), mid[1] - .11, mid[1] - .045)
        def f(s, t, a=a, b=b, mid=mid, k=k): p = a + (b - a) * s; tip = mid + V(0, -size * 1.15, 0); q = p * (1 - t) + tip * t; return q + V(0, 0, k * sin(pi * t) + .03 * sin(tau * s) * (1 - t))
        m += sheet(f, 2, 3, mt, .012)
    return m
def balloon(col=RED, string=1.6, at=(0, 0, 0)):
    X, Y, Z = at; p = plastic(col, edge=0); m = lathe([(0, .66), (.12, .64), (.22, .56), (.28, .43), (.27, .3), (.2, .16), (.1, .06), (.03, .01), (.05, -.03), (0, -.035)], p.on(lambda c: ((c.x - .13 - X) ** 2 + (c.z - .17 - Z) ** 2 + (c.y - .54 - string - Y) ** 2 < .0062) | ((c.x - .2 - X) ** 2 + (c.z - .17 - Z) ** 2 + (c.y - .4 - string - Y) ** 2 < .0016), Mat(mixc(col, '#ffffff', .75), edge=0)), 14).smooth(); return m.at(0, string, 0) + tube([(.03 * sin(i * 1.1) * (i > 0), string * i / 8 - .02, .03 * cos(i * 1.7) * (i > 0) - .03 * (i > 0)) for i in range(9)], .008, rope('#efe6d2'), 3)
def balloons(cols=(RED, MUSTARD, TEAL, PAPER, '#e77aa0'), string=1.7):
    m = Mesh(); place = [(0, .42, 0), (.38, .1, .1), (-.36, .14, .12), (.1, -.05, -.38), (-.05, -.12, .42)]
    for c, (x, y, z) in zip(cols, place): b = balloon(c, 0.0001, (x, string + y, z)).drop(lambda q, n: q[1] < -.04); m += b.rot('z', -x * 40).rot('x', z * 40).at(x, string + y, z) + tube(curve([(0, .1, 0), (x * .2, string * .5, z * .2), (x * .92, string + y - .02, z * .92)], 4), .008, rope('#efe6d2'), 3)
    return m + box(.24, .1, .24, painted(NAVY).check(painted(PAPER), 2), .02) + sphere(.05, gold(), 6, 4).at(0, .12, 0)
def cloud_puff(seed=1, w=2.4, n=7):
    import random; q = random.Random(seed); c = cloud(); m = Mesh()
    for i in range(n): t = (i + .5) / n * 2 - 1; r = (.34 + .3 * (1 - t * t)) * w / 2.4 * q.uniform(.85, 1.2); m += sphere(r, c, 10, 6, r * .86).at(t * w * .4, r * .62 + q.uniform(0, .1), q.uniform(-.2, .2) * w / 2.4)
    m = m.cut((0, .1, 0), (0, -1, 0), c); return m.at(0, -.1, 0)
def arrow_sign(w=3., h=1.3, col=RED, text=None, bulbs=True):
    """Fairground arrow pointing to +x, stands on a pole or hangs: centre of the board at the origin's height + 0. Board only, back at z = 0."""
    a = h / 2; s = h * .3; o = [(-w / 2, -s), (w / 2 - a * 1.05, -s), (w / 2 - a * 1.05, -a), (w / 2, 0), (w / 2 - a * 1.05, a), (w / 2 - a * 1.05, s), (-w / 2, s), (-w / 2 + s * .6, 0)]; from shapely.geometry import Polygon; P = Polygon(o); I_ = P.buffer(-.1, join_style=2)
    c, g = painted(col, dirt=0), gold(); m = extrude(o, .16, g, g, .035).at(0, a, -.08) + extrude(I_, .02, c, g).at(0, a, .08)
    if text: m += letters(text, s * 1.1, .05, painted(PAPER, ao=1), painted(mixc(col, '#000000', .45)), 'marker', .0, 2, False).at(-a * .35, a - s * .55, .125)
    if bulbs:
        R = P.buffer(-.055, join_style=2).exterior; n = int(R.length / .21); b = bulb(); 
        for i in range(n): p = R.interpolate(R.length * i / n); m += dome(.04, b, 6, 2, .05, False).rot('x', 90).at(p.x, a + p.y, .08)
    return m.at(0, 0, .08)
def signpost(m, height=2.4): """Puts a sign on a turned pole."""; p = lathe([(0, height + 1.75), (.07, height + 1.7), (.09, height + 1.6), (.05, height + 1.52), (.055, 1.0), (.08, .95), (.08, .5), (.16, .3), (.2, .1), (.2, 0), (0, 0)], [gold(), gold(), gold()] + [painted(TEAL).stripes(painted(PAPER), 4, axis='v')] + [painted(TEAL)] * 6, 10); return m.at(0, height, .02) + p
# ---- rooms
def curtains(w=3., h=4., col=WINE, open_=.35, rail=True):
    """Pair of tied curtains with a valance and a rail. Front +z."""
    v, g = velvet(col), gold(); tr = v.on(lambda c: (c.y < .1) & (c.y > .035), fabric(MUSTARD)); s = w * (1 - open_) / 2; m = Mesh()
    def half(a, b): k = 1 - .62 * math.exp(-((b - .6) / .2) ** 2) - .12 * b; return (-w / 2 + a * s * k, h * (1 - b) + .02, .1 * (.5 + .5 * b) * sin(a * 5 * tau) * (.55 + .45 * k))
    c = sheet(half, 20, 9, tr, .03) + tube([(-w / 2 - .02 + (s * .44) * (.5 - .5 * cos(t)), h * .4 + .06 * sin(t * .5), .13 * sin(t)) for t in np.linspace(0, tau, 11)[:-1]], .03, rope(MUSTARD), 5, True) + lathe([(0, .02), (.05, 0), (.04, -.05), (.07, -.24), (0, -.24)], fabric(MUSTARD).stripes(fabric('#a86c1c'), 1), 8).at(-w / 2 + .3 * s, h * .4 - .04, .15); m += c.both('x')
    def val(a, b): f = abs(sin(a * pi * 4)); return ((a - .5) * (w + .16), h + .12 - b * (.28 + .3 * f), .14 + .05 * sin(b * pi * .9) + .03 * sin(a * tau * 12) * b)
    m += sheet(val, 24, 3, v.on(lambda c: c.v % 100 < 0, v), .025)
    if rail: m += tube([(-w / 2 - .25, h + .1, .05), (w / 2 + .25, h + .1, .05)], .045, g, 8) + (lathe([(0, .17), (.05, .15), (.08, .1), (.05, .04), (.03, .02), (.055, 0), (0, 0)], g, 8).rot('z', 90).at(-w / 2 - .25, h + .1, .05)).both('x')
    return m
def spotlight(stand=False, col=INK, on=True):
    """Stage light with barn doors, looking along +z and a little down. Hangs from y = 0, or on a tripod."""
    p, d = painted(col, edge=2.2, rough=.3), iron(); lens = bulb('#ffe6a8') if on else glass(); m = lathe([(0, .3), (.12, .29), (.17, .22), (.18, -.12), (.2, -.14), (.2, -.2), (.17, -.2), (.16, -.16), (0, -.15)], [p, p, p.on(lambda c: (c.v % 4 == 1) & (c.y > .05), Mat('#000000', edge=0)), p, d, d, d, lens], 12).rot('x', -90)
    for a in range(4): m += box(.3 if a % 2 == 0 else .3, .2, .014, p, 0).rot('x', 35).at(0, .19, .2).rot('z', 90 * a)
    y = tube([(-.23, 0, 0), (-.23, .2, 0), (-.16, .3, 0), (.16, .3, 0), (.23, .2, 0), (.23, 0, 0)], .02, d, 4, up=(0, 0, 1)); m = m.rot('x', 22) + y + (cylinder(.05, .05, brass(), 8).rot('z', 90).at(-.21, 0, 0)).both('x')
    if not stand: return (m + cylinder(.035, .12, d, 6).at(0, .28, 0) + box(.14, .06, .1, d, .015, at=(0, .38, 0))).at(0, -.44, 0)
    t = cylinder(.03, 1.5, d, 8).at(0, .3, 0) + cylinder(.05, .1, brass(), 8, bevel=.012).at(0, 1.1, 0) + (tube([(0, .75, .03), (0, .03, .5)], .02, d, 4) + sphere(.035, plastic('#1c1b20'), 6, 4).at(0, .035, .5) + tube([(0, .42, .02), (0, .38, .28)], .012, d, 4)).radial(3); return t + m.at(0, 1.62 + .0, 0)
def bench(w=2., seat=WINE, back=False):
    """Upholstered gallery bench on curved legs."""
    g, v = gold(), velvet(seat); wd = wood(WALNUT, 'u'); m = box(w, .09, .62, wd, .025, at=(0, .36, 0)) + frame(w - .06, .5, [(0, .0), (.02, .02), (.04, 0)], g).rot('x', -90).at(0, .45, .29).scale(1)
    def pad(a, b): x, z = (a - .5) * (w - .08), (.5 - b) * -.54; k = min(1, min(a, 1 - a) * 9, min(b, 1 - b) * 4.); return (x, .45 + .13 * math.sqrt(max(k, 0)) - .018 * (abs(math.sin(a * pi * 4)) < .1) * (0 < k), z)
    n = 16; G = np.array([[pad(j / n, i / 6) for j in range(n + 1)] for i in range(7)]); m += surf(G, v)
    for i in range(1, 4):
        for z in (-.13, .13): m += sphere(.028, g, 6, 4, .02).at((i / 4 - .5) * (w - .08), .575, z)
    leg = sweep([(-.032, -.035), (.032, -.035), (.032, .035), (-.032, .035)], curve([(-w / 2 + .16, .37, .22), (-w / 2 + .05, .28, .27), (-w / 2 + .1, .12, .25), (-w / 2 + .0, .035, .31)], 4), wd, up=(0, 0, 1), scale=[1.5, 1.45, 1.35, 1.25, 1.1, 1, .95, .9, .85, .85, .9, 1, 1.1]) + sphere(.05, g, 8, 4, .035).at(-w / 2, .035, .31); return (m + leg.both('x').both('z')).scale(1, .84, 1)   # seat at half a block
def urn(h_=1.4, base='#f0ebe0', ink='#2b5a8c', style='waves'):
    """Large vase with a painted belly."""
    s = h_ / 1.4; p = porcelain(base); i = porcelain(ink); g = gold(); belly = p.on(lambda c: ((c.v % 12 < 1) | (np.abs((c.v % 12) - 6 - 2.4 * np.sin(c.u * tau / 8)) < 1.05)), i) if style == 'waves' else p.on(lambda c: (np.abs((c.u % 12) - 6) + np.abs((c.v % 12) - 6) < 4) & (np.abs((c.u % 12) - 6) + np.abs((c.v % 12) - 6) > 1.5) | (c.v % 12 == 11), i); br = p.stripes(i, 1, 2, 'v')
    pr = [(.1, 1.3), (.2, 1.36), (.25, 1.4), (.27, 1.37), (.22, 1.3), (.13, 1.18), (.13, 1.08), (.26, .98), (.36, .84), (.39, .68), (.34, .48), (.22, .28), (.13, .17), (.13, .13), (.22, .08), (.24, .06), (.24, 0), (0, 0)]; mt = [g, g, g, p, br, i, p, belly, belly, belly, belly, p, g, i, i, p, p]
    m = lathe(pr, mt, 16) + tube(curve([(.13, 1.14, 0), (.27, 1.24, 0), (.36, 1.12, 0), (.32, .94, 0)], 4), .026, g, 6, radii=[.9, 1, 1, 1, 1.1, 1.1, 1.1, 1, 1, 1, 1, 1.1, 1.3]).both('x') + disc(.115, Mat('#17141c', edge=0), 16, True, 1.2); return m.scale(s)
def leaf_blade(l, w, droop, mat, fold=.35, n=6, rise=70, tip=.1):
    """Leaf growing from the origin to +z: a channel that arches over."""
    P, a = [V(0, 0, 0)], math.radians(rise)
    for i in range(n): P.append(P[-1] + V(0, sin(a), cos(a)) * l / n); a -= math.radians(droop) / n
    g = []
    for i, p in enumerate(P): t = i / n; ww = w * (.32 + 1.6 * t * (1 - t) * 1.7) * (1 - t ** 5) + .004; g.append([p + V(-ww / 2, fold * ww / 2, 0), p, p + V(ww / 2, fold * ww / 2, 0)])
    m = surf(np.array(g)[::-1], mat); return m if m.f[0].normal()[1] > 0 or m.f[-1].normal()[1] > 0 else m.flip()
def leaf_double(*a, **k): m = leaf_blade(*a, **k); return m + m.flip().map(lambda p: p - V(0, .004, 0))
def pot(r=.3, hh=.5, col='#b5563a', mat=None):
    p = mat or plaster(col, edge=1.4, dirt=1.2); return lathe([(r * .86, hh - .07), (r * .86, hh), (r, hh), (r * 1.06, hh - .02), (r * 1.06, hh - .1), (r * .95, hh - .12), (r * .74, .03), (r * .7, 0), (0, 0)], p, 12) + disc(r * .88, soil(), 12, True, hh - .06)
def fern(seed=1, r=.9, n=16, green='#5a9a3c', p=None):
    import random; q = random.Random(seed); m = p if p is not None else pot(); y = m.bounds()[1][1] - .06; mats_ = [leaf(green, ao=2.6).on(lambda c: c.k < .9, leaf(mixc(green, '#d8e88a', .45))), leaf(mixc(green, '#1c5a3c', .4), ao=2.6)]
    for i in range(n): ring = i % 3; a = 360 * i / n * 1.0 + q.uniform(-9, 9) + ring * 20; m = m + leaf_double(r * (1.1, .95, .75)[ring] * q.uniform(.85, 1.1), .2, (120, 100, 70)[ring], mats_[i % 2], rise=(62, 74, 84)[ring], n=6).at(0, 0, .04).rot('y', a).at(0, y, 0)
    return m
def palm(seed=2, h_=1.9, p=None):
    """Indoor palm: thin bowed stems with split leaves."""
    import random; q = random.Random(seed); m = p if p is not None else pot(.34, .55, '#e9e2d2', porcelain('#e9e2d2')); y0 = m.bounds()[1][1] - .06; g, g2 = leaf('#3f8a4a', ao=2.4), leaf('#5fa548', ao=2.4)
    for i in range(5):
        a = 72 * i + q.uniform(-14, 14); t = h_ * q.uniform(.72, 1.05); P = curve([(0, 0, .05), (0, t * .55, .1), (0, t * .85, .3), (0, t * .86, .62 + .1 * q.random())], 4); s = tube(P, .018, wood('#6f8a3c'), 4, radii=[1.4 - i_ / 16 for i_ in range(len(P))])
        for j in range(4, len(P)):
            k = (j - 4) / (len(P) - 5); l = .5 * (1 - .55 * abs(k - .45)); d = P[j] - P[j - 1]; el = math.degrees(math.atan2(d[1], math.hypot(d[0], d[2])))
            for sd in (-1, 1): s += leaf_double(l, .075, 75, g if (j + sd) % 3 else g2, rise=18, n=2, fold=.5).rot('y', sd * (62 - 22 * k)).at(*P[j])
        s += leaf_double(.4, .08, 60, g2, rise=5, n=3, fold=.5).at(*P[-1]); m += s.rot('y', a).at(0, y0, 0)
    return m
def carton(w, hh, d, open_=False, tape='#d9c08a', col='#b98a54', label=0):
    c = cardboard(col); t = paper(tape, edge=.3); tp = c.on(lambda q: np.abs(q.z) < .035, t); fr = c.on(lambda q: (np.abs(q.x) < .035) & (q.y > hh - .13) & (np.abs(q.nz) > .9) , t) if False else c.on(lambda q: (np.abs(q.z) < .035) & (q.y > hh - .16), t)
    if label == 1: fr = fr.on(lambda q: (q.nz > .9) & (q.x > w / 2 - .27) & (q.x < w / 2 - .06) & (q.y > .06) & (q.y < .24), paper('#f4efe2').on(lambda q: (q.v % 2 == 0) & (h(q.u, q.v, 2) > .25), Mat(INK, edge=0)))
    if label == 2: fr = fr.on(lambda q: (q.nz > .9) & (np.abs(q.x + .0) < .13) & (q.y > hh * .3) & (q.y < hh * .3 + .3) & (np.abs(q.x) < (hh * .3 + .3 - q.y) * .62), Mat(RED, edge=0))
    if not open_: return box(w, hh, d, fr, .012, top=tp)
    m = tray(w, hh, d, .02, fr, c); x, z = w / 2, d / 2; f1 = box(w - .02, d * .46, .016, c).at(0, 0, 0); f2 = box(d - .02, w * .46, .016, c); return m + f1.rot('x', 118).at(0, hh, z - .01) + f1.rot('x', -140).at(0, hh, -z + .01) + f2.rot('x', 130).rot('y', 90).at(x - .01, hh, 0) + f2.rot('x', 112).rot('y', -90).at(-x + .01, hh, 0)
def box_pile():
    m = carton(.95, .7, .8, label=1).rot('y', 4).at(-.42, 0, 0) + carton(.72, .55, .7, col='#a97b49').rot('y', -8).at(.52, 0, .06) + carton(.62, .5, .55, col='#c79a62', label=2).rot('y', 14).at(-.45, .7, .02) + carton(.5, .34, .4, True).rot('y', -21).at(.5, .55, .02) + carton(.36, .26, .36, col='#a97b49').rot('y', 33).at(-.02, 0, .62) + carton(.34, .2, .26, tape=RED).rot('y', -12).at(-.42, 1.2, 0)
    return m.solid((-.92, 0, -.44, .1, .7, .44), (.1, 0, -.35, .92, .55, .45), (-.8, .7, -.32, -.1, 1.2, .36))
def wheel(r=.12, w=.06, hub=None): return lathe([(0, w / 2 + .008), (r * .3, w / 2 + .008), (r * .34, w / 2 - .01), (r * .62, w / 2 - .012), (r * .7, w / 2), (r * .93, w / 2), (r, w / 2 - .014), (r, -w / 2 + .014), (r * .93, -w / 2), (r * .7, -w / 2), (r * .62, -w / 2 + .012), (r * .34, -w / 2 + .01), (r * .3, -w / 2 - .008), (0, -w / 2 - .008)], [hub or brass()] * 4 + [plastic('#2b2930')] * 5 + [hub or brass()] * 4, 12, phase=0).rot('z', 90)
def trolley(col=TEAL):
    """Flat hand cart with a bowed handle."""
    p, d = painted(col, edge=2).worn(iron(), .35), iron(); wd = wood('#a9814e', 'u', 5); m = box(1.5, .05, .8, wd, .0, at=(0, .27, 0)) + box(1.56, .07, .05, p, .012, at=(0, .25, .425)).both('z') + box(.05, .07, .8, p, .012, at=(.755, .25, 0)).both('x')
    m += tube(curve([(-.72, .3, .34), (-.78, .8, .34), (-.88, 1.08, .3), (-.9, 1.14, .15), (-.9, 1.14, -.15), (-.88, 1.08, -.3), (-.78, .8, -.34), (-.72, .3, -.34)], 3), .028, p, 6) + tube([(-.905, 1.14, .13), (-.905, 1.14, -.13)], .038, plastic(RED), 6) + tube([(-.765, .7, .34), (-.765, .7, -.34)], .018, p, 5)
    c = wheel(.115, .06) + box(.03, .12, .06, d, .006, at=(.048, 0, 0)).both('x') + box(.14, .03, .14, d, .006, at=(0, .12, 0)) + cylinder(.018, .12, d, 6).rot('z', 90).at(.06, 0, 0); m += c.rot('y', 0).at(.58, .115, .3) + c.rot('y', 18).at(.58, .115, -.3) + c.at(-.58, .115, .3) + c.rot('y', -10).at(-.58, .115, -.3); return m.solid((-.8, .2, -.45, .8, .33, .45), (-.94, .3, -.4, -.72, 1.16, .4))
def cable_run(l=3., col='#2b2930', seed=1):
    """Loose cable on the floor from -x to +x."""
    import random; q = random.Random(seed); n = max(4, int(l * 1.6)); return tube(curve([(-l / 2 + l * i / n, .03, 0 if i in (0, n) else q.uniform(-.22, .22)) for i in range(n + 1)], 4), .03, plastic(col), 5)
def cable_coil(col='#d8622b'):
    P = []; n = 14
    for i in range(n * 4 + 1): a = tau * i / n; r = .3 + .035 * sin(a * .5 + 1) + .02 * (i % 3 == 0); P.append((r * sin(a), .035 + .055 * i / n * .8 + .012 * sin(a * 3), r * cos(a)))
    P += [(.1, .2, .42), (.24, .07, .62), (.5, .035, .66), (.72, .035, .55)]; m = tube(P, .032, plastic(col), 6); return m + (cylinder(.05, .13, plastic(INK), 8, .04, .012) + box(.012, .08, .03, brass(), at=(-.02, .13, 0)) + box(.012, .08, .03, brass(), at=(.02, .13, 0))).aim((.8, 0, -.45)).at(.72, .045, .55)
def table_round(r=.6, cloth=None):
    t = wood(WALNUT, 'u'); m = cylinder(r, .06, t, 16, bevel=.02).at(0, .7, 0) + lathe([(.09, .7), (.05, .62), (.045, .5), (.09, .38), (.05, .26), (.07, .16)], wood(WALNUT), 10) + tube(curve([(0, .2, .04), (0, .22, .2), (0, .08, .34), (0, .03, .46)], 3), .035, wood(WALNUT), 6).radial(3); return m
def clock(r=.36, col=TEAL):
    f = paper(PAPER, edge=0); tick = Mat(INK, edge=0)
    def face(c): a = np.degrees(np.arctan2(c.x, c.y)) % 360; q = np.hypot(c.x, c.y); return (np.abs((a + 15) % 30 - 15) * q * .0175 < np.where(((a + 15) % 90) < 30, .032, .018)) & (q > r * .66) & (q < r * .82)
    m = lathe([(r * .9, .06), (r * .93, .12), (r * 1.02, .13), (r * 1.08, .08), (r * 1.08, 0), (0, 0)], [gold(), painted(col), painted(col), painted(col), painted(col)], 20).rot('x', 90); d = disc(r * .92, None, 20).rot('x', 90); k = Mesh([Face(q.p, project(q.p, V(0, 0, 1)), f.on(face, tick)) for q in d.f]).at(0, 0, .06); hand = lambda l, w, a, z: extrude([(-w, -.05), (w, -.05), (w * .5, l), (-w * .5, l)], .014, tick).rot('z', -a).at(0, 0, z); return m + k + hand(r * .45, .024, 305, .07) + hand(r * .68, .018, 48, .085) + dome(.035, gold(), 8, 2, .03, False).rot('x', 90).at(0, 0, .09)

def library():
    k = Kit('common'); S = lambda *b: list(b)
    k.add('stanchion', stanchion(), S((-.2, 0, -.2, .2, .12, .2), (-.07, .12, -.07, .07, 1, .07))); k.add('velvet_rope_2', velvet_rope(2), S((-.88, .5, -.05, .88, .87, .05))); k.add('velvet_rope_3', velvet_rope(3, drop=.34), S((-1.38, .42, -.05, 1.38, .87, .05))); k.add('velvet_rope_blue', velvet_rope(2, NAVY), S((-.88, .5, -.05, .88, .87, .05)))
    for n, w, hh, s in (('baroque_3x2', 3, 2, 'baroque'), ('baroque_2x3', 2, 3, 'baroque'), ('classic_2x2', 2, 2, 'classic'), ('classic_1x1', 1, 1, 'classic'), ('modern_3x2', 3, 2, 'modern'), ('white_2x2', 2, 2, 'white'), ('rustic_2x1', 2, 1, 'rustic'), ('poster_1x2', 1, 2, 'poster')): k.add('frame_' + n, picture_frame(w, hh, s), sheet='frames', ground=False)
    for n, m in (('dome_teal', lamp_dome()), ('dome_red', lamp_dome(1.2, RED)), ('dome_mustard', lamp_dome(1.2, MUSTARD)), ('globe', lamp_globe()), ('cage', lamp_cage()), ('paper_red', lamp_paper()), ('paper_mustard', lamp_paper(.8, '#eeb23a')), ('chandelier', chandelier())): k.add('lamp_' + n, hang(m), sheet='lamps', ground=False)
    for l, d in ((4, .4), (6, .55), (8, .8)): k.add('bunting_%d' % l, hang(bunting(l, d)), sheet='cloth', ground=False)
    k.add('curtains_3x4', curtains(), S((-1.55, 0, -.1, -.85, 4, .15), (.85, 0, -.1, 1.55, 4, .15)), 'cloth'); k.add('curtains_teal_3x4', curtains(3, 4, TEAL), S((-1.55, 0, -.1, -.85, 4, .15), (.85, 0, -.1, 1.55, 4, .15)), 'cloth')
    k.add('arrow_sign', arrow_sign(), sheet='signs', ground=False); k.add('arrow_signpost', signpost(arrow_sign(2.6, 1.2, TEAL)), S((-.2, 0, -.2, .2, .3, .2), (-.08, .3, -.08, .08, 4.1, .08)), 'signs'); k.add('clock', clock(), sheet='signs', ground=False)
    k.add('spotlight', hang(spotlight()), ground=False); k.add('spotlight_tripod', spotlight(True), S((-.3, 0, -.3, .3, .4, .4), (-.06, .4, -.06, .06, 1.4, .06), (-.25, 1.4, -.35, .25, 1.95, .35)))
    k.add('bench', bench(), S((-1.02, 0, -.33, 1.02, .49, .33))); k.add('bench_teal', bench(2., TEAL), S((-1.02, 0, -.33, 1.02, .49, .33))); k.add('table_round', table_round(), S((-.5, .7, -.5, .5, .76, .5), (-.12, 0, -.12, .12, .7, .12)))
    k.add('urn_blue', urn(), S((-.25, 0, -.25, .25, .35, .25), (-.36, .35, -.36, .36, 1.05, .36), (-.24, 1.05, -.24, .24, 1.4, .24))); k.add('urn_red', urn(1.1, '#f3e6cf', '#b5432c', 'diamonds'), S((-.28, 0, -.28, .28, 1.1, .28)))
    pc = S((-.3, 0, -.3, .3, .5, .3)); k.add('fern', fern(), pc, 'plants'); k.add('fern_small', fern(5, .55, 12, '#77ab3f', pot(.2, .3, TEAL, porcelain(TEAL))), S((-.2, 0, -.2, .2, .3, .2)), 'plants'); k.add('palm', palm(), S((-.34, 0, -.34, .34, .55, .34)), 'plants')
    k.add('box_pile', box_pile(), sheet='storage'); k.add('carton', carton(.7, .55, .6, label=1), S((-.35, 0, -.3, .35, .55, .3)), 'storage'); k.add('carton_open', carton(.8, .5, .6, True), S((-.4, 0, -.3, .4, .5, .3)), 'storage'); k.add('trolley', trolley(), sheet='storage')
    k.add('cable', cable_run(), sheet='storage'); k.add('cable_coil', cable_coil(), S((-.34, 0, -.34, .34, .24, .34)), 'storage')
    for i in (1, 2, 3): k.add('cloud_%d' % i, cloud_puff(i * 7, (2.4, 3.4, 1.7)[i - 1], (7, 9, 5)[i - 1]), sheet='sky', ground=False)
    k.add('balloon_red', balloon(), sheet='sky'); k.add('balloon_mustard', balloon(MUSTARD), sheet='sky'); k.add('balloon_teal', balloon(TEAL), sheet='sky'); k.add('balloons', balloons(), sheet='sky')
    return k
if __name__ == '__main__': library().write()
