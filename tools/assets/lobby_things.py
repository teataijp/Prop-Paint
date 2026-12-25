"""The things on the artist's desk as meshes: sketchbook, button, bell, mug, paint tin, brush, lamp, pencils, tape, crumpled paper, cards, and the studio around as a soft painted backdrop.
Every maker returns a Mesh with its foot at the origin, looking south. Textures are painted here too, 16 texels per block where people come near."""
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from lobby_mesh import Mesh, V, rot, yaw, shades, noise, put, field, rgb
T = Mesh.textures
PAPER, INK = ['#d2c2a6', '#ecdfc4', '#f8f0dc', '#fffaec', '#fffef8'], '#35293f'
RED = ['#6e1420', '#96202a', '#bf2f2f', '#dc4636', '#f0644a', '#ff8f6b']; SUN = ['#8a4d10', '#bd7414', '#e59d1e', '#f8bf35', '#ffd75e', '#ffedA0']; TEAL = ['#0d4650', '#14626a', '#1c8285', '#2ea39c', '#55c2b1', '#94e0c9']
PINK = ['#9a2f5e', '#c4467c', '#e4659a', '#f585b1', '#ffa9c8', '#ffd3e2']; STEEL = ['#4a5163', '#6f788b', '#98a2b3', '#bfc8d3', '#e0e6ea', '#ffffff']; WOOD = ['#8a5a34', '#a8713f', '#c48a50', '#d9a468', '#e9be86', '#f5d6a6']
NAVY = ['#141c40', '#1d2a5c', '#27397a', '#35509a', '#4b6cb8']; LIME = ['#3c6a1f', '#568f28', '#78b634', '#9bd44a', '#c2ec78', '#e2f8ae']; SKY = ['#1d5a94', '#2b7cc0', '#409fe0', '#69bdf0', '#9ad8fa', '#d2f0ff']; ORANGE = ['#8c3a10', '#bd5616', '#e4761f', '#f89737', '#ffb765', '#ffd9a0']

def shadow(m, pts, y=.02, tex='shadow', mode='translucent'):
    """Soft contact shadows: [(x, z, rx, rz)] discs just over the table."""
    for i, (x, z, rx, rz) in enumerate(pts): h = y + i * .004; m.quad(tex, [(x - rx, h, z + rz), (x + rx, h, z + rz), (x + rx, h, z - rz), (x - rx, h, z - rz)], [(0, 1), (1, 1), (1, 0), (0, 0)], None, mode)
def soft(n, colour, alpha, power=1.6, steps=0):
    x, y = field(n, n); d = np.clip(1 - np.hypot(x - n / 2, y - n / 2) / (n / 2), 0, 1); a = d ** power if power > 0 else np.minimum(1, d * 4)
    if steps: a = np.round(a * steps) / steps
    t = np.zeros((n, n, 4), np.uint8); t[..., :3] = rgb(colour); t[..., 3] = a * alpha; return t
def base_textures():
    T['shadow'] = soft(48, '#2a1626', 150, 1.1)
    T['glowpool'] = soft(96, '#ffd98a', 80, 1.2)

# ---------------------------------------------------------------- sketchbook
PW, PH, CURVE, OPEN, TILT, LEDGE = 14.6, 14.6, .95, 9., 13., .9
def bend(s): return CURVE * math.sin(math.pi * max(0, s) ** .6) if s > 0 else 0.   # height of the paper over its flat back, s = 0 at the spine, 1 at the outer edge. The same formula lifts the lettering: lobby/client/Curve.java
def page_frame(side):
    """Origin at the foot of the spine, then the directions right, up and out of one page. side -1 left, 1 right."""
    t = rot('x', -TILT); a = math.radians(OPEN); r = t @ V(math.cos(a), 0, side * math.sin(a)); n = t @ V(-side * math.sin(a), 0, math.cos(a)); return V(0, LEDGE, 0), r, t @ V(0, 1, 0), n
def page_point(side, s, h, lift=0): o, r, u, n = page_frame(side); return o + r * side * s * PW + u * h + n * (bend(s) + 1.0 + lift)
def book():
    m = Mesh(); w, h = 240, 240
    x, y = field(w, h); v = .8 + noise(w, h, 22, seed=3) * .12 - .5 * np.clip(1 - x / 42, 0, 1) ** 1.5 - .12 * np.clip((x - 200) / 40, 0, 1); p = shades(v, PAPER, .8, .3)
    p[(y.astype(int) % 15 == 7) & (x.astype(int) % 15 == 7)] = (*rgb('#d6cdb8'), 255); T['page'] = p     # dotted sketch paper
    e = shades(.55 + .4 * ((field(64, 16)[1].astype(int) % 3) - 1) * .5 + noise(64, 16, 9, 1.2, 5) * .3, PAPER); T['pages_edge'] = e
    c = shades(.35 + noise(256, 256, 3, 3, 8) * .35, NAVY); x, y = field(256, 256); b = (np.minimum(np.minimum(x, 256 - x), np.minimum(y, 256 - y)) - 9); put(c, (b > 0) & (b < 2), SUN, noise(256, 256, 5)); T['cover'] = c
    T['steel'] = shades(np.repeat(np.array([[.2, .45, .75, 1, .8, .5, .3, .15]]).T, 32, 1), STEEL)
    for side in (-1, 1):
        def f(u, t, side=side):
            s = u if side > 0 else 1 - u; h = t * PH; q = page_point(side, s, h)
            if side > 0: k = max(0, s - t * 1.2 - .925) / .075; q = q + page_frame(1)[3] * k * k * .55 - page_frame(1)[1] * k * k * .22
            return q
        us = [0, .02, .05, .09, .14, .2, .28, .37, .47, .58, .7, .82, .925, .96, 1]; us = us if side > 0 else [1 - q for q in us[::-1]]
        m.grid('page', f, 0, 0, (0, 0, 1, 1) if side > 0 else (1, 0, 0, 1), us=us, vs=[0, .03, .0625, .5, 1], mode='glow')
        o, r, u, n = page_frame(side); d = lambda s, h, z, side=side, o=o, r=r, u=u, n=n: o + r * side * s * PW + u * h + n * z
        # the leaves below: top, foot and fore edge
        for h, fl in ((PH, side < 0), (0, side > 0)): m.grid('pages_edge', lambda a, t, h=h: d(a, h - (.04 if h else -.04), .25 + t * (.72 + bend(a))), 12, 1, flip=not fl if h else not fl, smooth=False)
        m.grid('pages_edge', lambda a, t: d(1 - .012, a * PH, .25 + t * .72), 4, 1, (0, 0, 1, 1), flip=side > 0, smooth=False)
        k = Mesh(); k.box('cover', (0, -.45, -.12) if side > 0 else (-PW - .55, -.45, -.12), (PW + .55, PH + .5, .26) if side > 0 else (0, PH + .5, .26), bevel=.09)
        m.add(k, np.stack([r, u, n], 1), o)
    o, r, u, n = page_frame(1); t = rot('x', -TILT)
    for i in range(12):                           # spiral binding
        y = .75 + i * (PH - 1.5) / 11
        m.tube('steel', lambda a, y=y: o + t @ V(math.sin(a * 2 * math.pi) * .62, y, .72 + math.cos(a * 2 * math.pi) * .78), .11, 5, 10)
    # wooden rest: ledge with a lip, two pegs, one leg behind
    wx, wy = field(384, 48); T['rest'] = shades(.45 + noise(384, 48, 40, 2.2, 9) * .5 - .2 * (wy < 2), WOOD)
    m.box('rest', (-11.5, 0, -1.9), (11.5, LEDGE, 2.9), bevel=.12, texel=(24, 3)); m.box('rest', (-11.5, LEDGE, 2.35), (11.5, LEDGE + .55, 2.9), bevel=.1, texel=(24, 3))
    for x in (-6, 6): m.tube('rest', lambda a, x=x: V(x, .4 + a * 11.5, -5.6 + a * 2.6), .42, 7, 1); m.tube('rest', lambda a, x=x: V(x, .25, -6 + 5 * a), .3, 6, 1)
    m.boxes += [(-11.5, 0, -1.9, 11.5, LEDGE + .55, 2.9)]
    for side in (-1, 1):
        for lo, hi, n in ((0, .16, 5), (.16, .33, 5), (.33, .66, 3), (.66, 1, 3)):     # finer where people get
            for i in range(n): q = np.array([page_point(side, a / n, b * PH) + page_frame(side)[3] * c for a in (i, i + 1) for b in (lo, hi) for c in (0, -1.2)]); m.boxes.append((*q.min(0), *q.max(0)))
    return m

# ---------------------------------------------------------------- button and bell
def gloss(w, h, ramp, seed=0, spot=.18, lo=.15, hi=.75, rows=None):
    """Turned glossy thing: brighter upwards, one pixel highlight streak."""
    x, y = field(w, h); v = hi - (hi - lo) * (y / h) + (noise(w, h, w / 4, h / 3, seed, True) - .5) * .08; t = shades(v, ramp, .7, .1)
    a = ((x / w - spot + .5) % 1 - .5) * w; q = np.hypot(a / (w * .035), (y / h - .4) / .24); put(t, q < 1.25, ramp[-1]); put(t, q < .85, '#fff6ea'); put(t, np.hypot((a - w * .06) / (w * .009), (y / h - .4) / .16) < 1, ramp[-1]); return t
def button():
    m = Mesh(); T['button'] = gloss(320, 48, RED, 1, .04, .3, .86); T['button_rim'] = gloss(352, 24, SUN, 2, .06, .35, .85); T['button_foot'] = gloss(352, 16, NAVY, 3, .5, .1, .6)
    m.lathe('button_foot', [(3.55, 0), (3.55, .3), (3.4, .4)], 28); m.lathe('button_rim', [(3.4, .4), (3.4, .62), (3.28, .75), (2.75, .8), (2.62, .7), (2.62, .55)], 28)
    m.lathe('button', [(2.5, .5), (2.5, 1.12), (2.42, 1.3), (2.2, 1.45), (1.7, 1.58), (.9, 1.66), (0, 1.68)], 28)
    m.rings(3.4, 0, .75, .5); m.rings(2.4, .75, 1.4, .5); return m
def bell():
    m = Mesh(); T['brass'] = gloss(224, 48, SUN, 4, .05, .22, .9); T['bell_foot'] = gloss(224, 16, TEAL, 5, .5, .1, .55)
    m.lathe('bell_foot', [(2.5, .05), (2.5, .42), (2.3, .55), (1.9, .58)], 24); m.lathe('brass', [(2.12, .6), (2.16, .72), (2.02, .85), (1.94, 1.25), (1.7, 1.72), (1.25, 2.1), (.7, 2.3), (.3, 2.36)], 24)
    m.lathe('steel', [(.2, 2.3), (.2, 2.62)], 10); m.lathe('button', [(.42, 2.6), (.46, 2.74), (.34, 2.9), (0, 2.96)], 12)
    m.rings(2.4, 0, .55, .5); m.rings(1.9, .55, 1.7, .5); m.rings(1.1, 1.7, 2.3, .4); return m
def note(w=7.4, colour=SUN):
    """Sticky note, one corner curling up."""
    n = 118; m = Mesh(); x, y = field(n, n); t = shades(.72 + noise(n, n, 30, 8, 6) * .18 - .3 * (y < 16) * (1 - y / 16), colour[2:]); T['note'] = t
    def f(u, v): k = max(0, u + (1 - v) - 1.45); return ((u - .5) * w, .035 + k * k * 4.2, (.5 - v) * w + k * k * -.8)
    m.grid('note', f, 10, 10, both=False); m.grid('note', f, 10, 10, flip=True); return m

# ---------------------------------------------------------------- mug, steam
def mug(r=4.1, h=8.6, handle=90):
    m = Mesh(); w, k = 412, 138; x, y = field(w, k); a = x / w * 2 * math.pi
    drip = 30 + 9 * np.sin(a * 5) + 6 * np.sin(a * 3 + 1) + 4 * np.sin(a * 11 + 2); v = .72 - .45 * (y / k) + .12 * np.sin(a - .8) + noise(w, k, 14, 5, 11, True) * .1
    t = shades(v, TEAL, .8, .25); put(t, y < drip, ['#cbb79e', '#eadcc6', '#fff6e6', '#ffffff'], .95 - (y / 40) * .3 + .1 * np.sin(a - .8)); put(t, (y >= drip) & (y < drip + 3), TEAL[0:3], np.full((k, w), .4))
    hl = (np.abs(x - 40) < 5) & (y > 16) & (y < 100); put(t, hl & (y < drip), '#ffffff'); put(t, hl & (y >= drip + 3), TEAL[5]); put(t, (np.abs(x - 50) < 1.5) & (y > 24) & (y < 84), TEAL[5]); T['mug'] = t
    m.lathe('mug', [(r * .8, 0), (r * .9, .22), (r * .95, .8), (r, 2.4), (r, h - .3)], 28); T['mug_lip'] = shades(np.full((8, 64), .8) + noise(64, 8, 8) * .2, ['#d8c7ae', '#f3e8d6', '#ffffff'])
    m.lathe('mug_lip', [(r, h - .3), (r - .08, h - .05), (r - .28, h + .04), (r - .48, h - .05), (r - .55, h - .3)], 28); m.lathe('mug_lip', [(r - .55, h - .3), (r - .55, h - 1.3)], 28)
    n = 128; x, y = field(n, n); d = np.hypot(x - n / 2, y - n / 2); g = np.arctan2(y - n / 2, x - n / 2); c = shades(.42 + .38 * np.sin(d / 5.5 + g) * np.clip(1 - d / 60, 0, 1) + .15 * noise(n, n, 6), ['#3a1f14', '#5a3220', '#7c4a2c', '#a86e42', '#d6a470', '#f0d2a4']); put(c, d > n / 2 - 5, '#d6a470'); T['coffee'] = c
    m.quad('coffee', [(-r, h - 1.1, r), (r, h - 1.1, r), (r, h - 1.1, -r), (-r, h - 1.1, -r)], [(0, 1), (1, 1), (1, 0), (0, 0)]) if False else m.grid('coffee', lambda u, q: ((r - .5) * q * math.sin(u * 2 * math.pi), h - 1.1, (r - .5) * q * math.cos(u * 2 * math.pi)), 0, 0, us=[0], vs=[0]) if False else None
    R = r - .5
    for i in range(24):
        p, q = i / 24 * 2 * math.pi, (i + 1) / 24 * 2 * math.pi; P = [(0, h - 1.1, 0), (R * math.sin(p), h - 1.1, R * math.cos(p)), (R * math.sin(q), h - 1.1, R * math.cos(q))]; U = [(.5 + z[0] / R / 2, .5 + z[2] / R / 2) for z in P]; m.quad('coffee', P + [P[2]], U + [U[2]], [(0, 1, 0)] * 4)
    k = Mesh(); T['mug_handle'] = gloss(48, 96, TEAL, 12, .1, .3, .75)
    k.tube('mug_handle', lambda t: V(0, 4.5 + 2.45 * math.cos(math.pi * t), r - .15 + 2.5 * math.sin(math.pi * t) ** .8), lambda t: .52 + .12 * abs(2 * t - 1), 10, 14); m.add(k, yaw(-handle))
    m.rings(r, 0, h, .75); a = math.radians(handle); c = V(math.sin(a), 0, math.cos(a)) * (r + 1.3); m.boxes.append((c[0] - .8, 1.6, c[2] - .8, c[0] + .8, 7.4, c[2] + .8)); return m
def steam():
    """One ribbon of steam, to be turned slowly."""
    m = Mesh(); w, h = 24, 96; x, y = field(w, h); s = np.clip(1 - np.abs(x - 12) / 11, 0, 1) ** 1.2 * np.sin(np.clip(1 - y / h, 0, 1) * math.pi) ** .8 * (.65 + .5 * noise(w, h, 5, 14, 3)); t = np.full((h, w, 4), 255, np.uint8); t[..., 3] = np.clip(np.round(s * 6) / 6 * 120, 0, 255); T['steam'] = t
    for g in (0, 1): m.grid('steam', lambda u, v, g=g: V(math.sin(v * 5 + g * 3) * (.5 + v * .7) + (u - .5) * (1.3 + v * 1.4) * (1 - g * .4), v * 6.4, math.cos(v * 4.2 + g * 2) * (.4 + v * .6) + g * .6), 2, 10, mode='translucent', both=True)
    return m

# ---------------------------------------------------------------- paint tin and brush
def tin(r=4.4, h=8.2, front=0):
    m = Mesh(); w, k = 440, 131; x, y = field(w, k); a = x / w * 2 * math.pi; shine = .5 + .28 * np.sin(a - .6) + .14 * np.sin(a * 3 + .4); t = shades(shine + .1 * noise(w, k, 40, 1.4, 21, True), STEEL)
    lab = (y > 22) & (y < 112); put(t, lab, PAPER, .9 - .25 * np.sin(a + 2.4)); band = (y > 34) & (y < 100); put(t, band, ORANGE, .62 + .22 * np.sin(a - .6) + .08 * noise(w, k, 6, 6, 22, True)); put(t, band & ((y < 37) | (y > 97)), INK)
    for i, c in enumerate((RED, SUN, TEAL)): q = np.hypot(x - 78 - i * 15, y - 68) < 9 - (i == 1); put(t, q, c, .75 - (y - 58) / 36)
    T['tin'] = t; T['tin_rim'] = shades(np.repeat(np.array([[.9, .55, .3, .75, 1, .6, .25, .5]]).T, 64, 1), STEEL)
    m.lathe('tin_rim', [(r, 0), (r + .16, .1), (r + .16, .3), (r, .42)], 28); m.lathe('tin', [(r, .42), (r, h - .5)], 28); m.lathe('tin_rim', [(r, h - .5), (r + .2, h - .36), (r + .24, h - .1), (r + .08, h), (r - .4, h), (r - .5, h - .15), (r - .5, h - .9)], 28)
    # glossy paint: the surface, the run over the rim, the puddle
    n = 96; X, Y = field(n, n); s = shades(.52 + .22 * np.sin(X / 9 + 2 * noise(n, n, 24, seed=2)) * noise(n, n, 18, seed=5) + .2 * noise(n, n, 11, 5, 9), PINK); put(s, (np.hypot((X - 34) / 13, (Y - 30) / 5) < 1), PINK[5]); T['paint'] = s; R = r - .45
    for i in range(24): p, q = i / 24 * 2 * math.pi, (i + 1) / 24 * 2 * math.pi; P = [(0, h - .75, 0), (R * math.sin(p), h - .75, R * math.cos(p)), (R * math.sin(q), h - .75, R * math.cos(q))]; U = [(.5 + z[0] / R / 2, .5 + z[2] / R / 2) for z in P]; m.quad('paint', P + [P[2]], U + [U[2]], [(0, 1, 0)] * 4)
    lobes = [(-44, 7, 2.6), (-29, 8, 4.9), (-13, 6.5, 3.2), (1, 9.5, 7.9), (16, 7, 5.6), (30, 6.5, 2.2), (42, 6, 3.8)]; g = np.linspace(-52, 50, 52)
    def length(d): return max([1.0] + [l * max(0, 1 - ((d - c) / b) ** 2) ** .5 for c, b, l in lobes])
    x, y = field(160, 128); v = .5 - .15 * (y / 128) + .1 * noise(160, 128, 30, seed=3); d = shades(v, PINK, .7, .1); deg = -52 + 102 * (x / 160)
    for c, b, l in lobes: put(d, (np.abs(deg - c + b * .35) < .8) & (y > 14) & (y < 128 * (.86 - (.35 if l < 4 else 0))), PINK[5])
    T['drip'] = d
    def run(u, v):
        deg = -52 + 102 * u; L = length(deg); near = min(abs(deg - c) / b for c, b, l in lobes); fat = .42 * max(.18, 1 - near * near) ** .5; q = (1 - v) * (L + 1.1); a = math.radians(deg)
        if q < .55: rr, yy = r - .5 + q * .35, h - .75 + q * 1.5 + 0
        elif q < 1.1: k = (q - .55) / .55; rr, yy = r - .3 + k * .62, h + .09 + .1 * math.sin(k * math.pi)
        else: k = (q - 1.1) / max(.01, L); rr, yy = r + .06 + .27 * (k < .02) + fat * (.55 + .75 * k) * (1 if k < .93 else max(0, (1 - k) / .07) ** .5), h + .02 - k * L
        return V(rr * math.sin(a), max(.03, yy), rr * math.cos(a))
    k = Mesh(); k.grid('drip', run, 0, 0, us=list((g + 52) / 102), vs=[0, .02, .05, .09, .2, .4, .6, .74, .82, .88, .93, .97, 1])
    th = np.linspace(0, 2 * math.pi, 29); rad = lambda t: 1 + .16 * math.sin(3 * t + 1) + .12 * math.sin(5 * t)
    for i in range(28):
        for (r0, y0), (r1, y1) in (((0, .16), (.72, .15)), ((.72, .15), (.93, .1)), ((.93, .1), (1, .02))):
            P = [V(3.6 * rad(t) * q * math.sin(t), y, r + 1 + 1.9 * rad(t) * q * math.cos(t)) for t, q, y in ((th[i], r0, y0), (th[i], r1, y1), (th[i + 1], r1, y1), (th[i + 1], r0, y0))]; nn = [V(math.sin(t) * e, 1, math.cos(t) * e) / math.hypot(1, e) for t, e in ((th[i], r0 ** 6), (th[i], r1 ** 6), (th[i + 1], r1 ** 6), (th[i + 1], r0 ** 6))]
            U = [(.5 + p[0] / 9.5, .5 + (p[2] - r - 1) / 6) for p in P]
            if r0 == 0: P, U, nn = P[:3] + [P[2]], U[:3] + [U[2]], nn[:3] + [nn[2]]
            k.quad('paint', P, U, nn, 'solid', True)
    m.add(k, yaw(front)); m.rings(r, 0, h, .75); return m
def brush(L=15., col=RED):
    """Round brush along x, bristles at -x, thickest at the ferrule. Foot = middle of the bar."""
    m = Mesh(); X = lambda a, b, y=0: (lambda t: V(a + (b - a) * t, 0, 0))
    x, y = field(160, 32); T['brush_wood'] = shades(np.clip(.95 - np.abs(((y / 32 + .2) % 1) - .3) * 1.4, 0, 1) + noise(160, 32, 30, 3) * .06, col); T['bristle'] = shades(.25 + .5 * (field(48, 32)[0] / 48) + .35 * noise(48, 32, 20, 1.3, 4), ['#c4467c', '#e4659a', '#f585b1', '#e8b48a', '#f3d2a4', '#fbe6c2'])
    m.tube('bristle', X(-L * .5, -L * .5 + 3.2), lambda t: .06 + .8 * math.sin(math.pi * min(1, t * .85 + .02) ** .8) ** .7 * (1 - .12 * t), 12, 8); m.tube('steel', X(-L * .5 + 2.7, -L * .5 + 5.2), lambda t: .78 - .12 * t + .07 * (abs(t - .3) < .06 or abs(t - .7) < .06), 12, 10)
    m.tube('brush_wood', X(-L * .5 + 5.1, L * .5), lambda t: (.66 + .2 * math.sin(math.pi * min(1, t * 2.2))) if t < .45 else max(.02, .66 - .42 * ((t - .45) / .55) ** .8) * (1 if t < .97 else .6), 12, 12); return m

# ---------------------------------------------------------------- lamp
def lamp(base=(0, 0), elbow=(5, 19, -1), head=(-15, 25, 9), aim=(-3, -1, 3)):
    """Desk lamp: round foot, two arms with a mustard joint, a big enamel shade, its light as a pale cone."""
    m = Mesh(); T['enamel'] = gloss(448, 112, RED, 31, .1, .28, .8); T['shade_in'] = shades(.6 + .4 * (1 - field(64, 64)[1] / 64), ['#ffcf7a', '#ffe3a4', '#fff3cf', '#ffffff']); T['bulb'] = shades(np.full((8, 8), .9), ['#fff0c0', '#fffdf0'])
    m.lathe('enamel', [(4.3, 0), (4.3, .5), (4.1, .8), (3, 1.05), (1.1, 1.3), (.8, 1.9), (0, 2)], 28); e, H = np.array(elbow, float), np.array(head, float)
    for z in (-.38, .38): m.tube('steel', lambda t, z=z: V(0, 1.6, z) + (e - V(0, 1.6, 0)) * t, .2, 6, 1); m.tube('steel', lambda t, z=z: V(0, 0, z) + e + (H - e) * t, .2, 6, 1)
    for p, r in ((V(0, 1.9, 0), .62), (e, .85)): k = Mesh(); k.lathe('button_rim', [(0, -.75), (r, -.75), (r, .75), (0, .75)], 14, smooth=False); m.add(k, rot('x', 90), p)
    d = np.array(aim, float); d /= np.linalg.norm(d); y = -d; x = np.cross((0, 0, 1), y); x /= np.linalg.norm(x); B = np.stack([x, y, np.cross(x, y)], 1); k = Mesh()
    k.lathe('enamel', [(5.4, -5.2), (5.35, -4.9), (4.4, -3), (2.9, -1.3), (1.5, -.4), (1.35, .9), (.9, 1.3), (0, 1.35)], 28); k.lathe('shade_in', [(5.38, -5.2), (4.3, -3), (2.8, -1.4), (1.3, -.6), (0, -.55)], 28, flip=True, mode='glow'); k.lathe('bulb', [(0, -4.4), (.9, -4.1), (1.35, -3.2), (1.05, -2.2), (.6, -1.4)], 12, mode='glow'); m.add(k, B, H)
    m.rings(4.2, 0, 1.0, .6); return m, H, d
def cone(H, d, floor=0., r0=5., r1=9.5):
    """Light of the lamp: a cone from the shade to the table, fading downwards."""
    m = Mesh(); w, h = 8, 64; t = np.zeros((h, w, 4), np.uint8); t[..., :3] = rgb('#ffe2a0'); t[..., 3] = np.round((1 - field(w, h)[1] / h) ** 1.3 * 20); T['beam'] = t
    a = H + d * 5.1; b = H + d * ((floor + .1 - H[1]) / d[1]); x = np.cross(d, (0, 0, 1)); x /= np.linalg.norm(x); z = np.cross(d, x)
    def f(u, v): g = 2 * math.pi * u; q = 1 - v; c = a + (b - a) * q; r = r0 + (r1 - r0) * q; e0 = c + (x * math.cos(g) + z * math.sin(g)) * r; e1 = c + V(math.sin(g) * 0 + 1, 0, 0) * 0 + (x * math.cos(g) + z * math.sin(g)) * r; e1 = e1 + V(0, (floor + .1 - e1[1]) * q ** 8, 0); return e1
    m.grid('beam', f, 24, 4, mode='translucent', both=True); return m, b

# ---------------------------------------------------------------- pencils, tape, paper
def pencil(L, name, col, r=.92):
    """Lying pencil along x, lead at +x, resting on the table."""
    m = Mesh(); w, h = 192, 64; x, y = field(w, h); q = y / h * 6; v = .62 + .3 * np.cos((y / h - .3) * 2 * math.pi) + .06 * (np.floor(q) % 2); t = shades(v, col, .6, .15); put(t, np.abs(((q + .5) % 1) - .5) < .045, col[1:4], v); put(t, np.abs(y / h - .27) < .03, col[5]); put(t, (x > w - 14) & (x < w - 8), '#fff6e0'); T['pencil_' + name] = t
    wd = shades(.5 + noise(48, 64, 12, 1.6, 41) * .5, WOOD[1:]); X, Y = field(48, 64); put(wd, X < 7 + 5 * np.abs(np.sin(Y / 64 * 6 * math.pi)), col, .62 + .3 * np.cos((Y / 64 - .3) * 2 * math.pi)); T['pencil_%s_cut' % name] = wd
    T.setdefault('eraser', shades(.6 + .3 * np.cos((field(32, 64)[1] / 64 - .3) * 2 * math.pi), PINK)); T.setdefault('lead', shades(.5 + .4 * np.cos((field(16, 64)[1] / 64 - .3) * 2 * math.pi), ['#1c1824', '#35293f', '#574a63', '#8b8096']))
    fx, fy = field(48, 64); T.setdefault('ferrule', shades(np.clip(.6 + .35 * np.cos((fy / 64 - .3) * 2 * math.pi) - .3 * ((fx.astype(int) // 5) % 2), 0, 1), SUN))
    seg = lambda a, b: (lambda t: V(-L / 2 + a + (b - a) * t, r, 0)); f = 12
    m.tube('eraser', seg(0, 1.5), lambda t: r * (1 - max(0, 1 - t * 2.6) ** 2.4 * .75), f, 6); m.quad('eraser', [(-L / 2, r - .23, -.23), (-L / 2, r - .23, .23), (-L / 2, r + .23, .23), (-L / 2, r + .23, -.23)], [(0, .4), (.1, .4), (.1, .3), (0, .3)])
    m.tube('ferrule', seg(1.4, 3.3), lambda t: r * (1.05 + .035 * math.cos(t * 6 * 2 * math.pi)), f, 12); m.tube('pencil_' + name, seg(3.3, L - 3.4), r, f, 1); m.tube('pencil_%s_cut' % name, seg(L - 3.4, L - 1.0), lambda t: r * (1 - t * .72), f, 1); m.tube('lead', seg(L - 1, L), lambda t: r * .28 * (1 - t * .86), f, 1)
    m.boxes = [(-L / 2, 0, -r * .85, L / 2 - 3, r * 1.95, r * .85), (L / 2 - 3, .3, -r * .45, L / 2 - .4, r * 1.5, r * .45)]; return m
def tape(L=11., w=2.4, col=(TEAL, PAPER)):
    """Strip of patterned paper tape stuck to the table; its end lifts and curls."""
    m = Mesh(); W, H = 176, 38; x, y = field(W, H); t = shades(.7 + noise(W, H, 9, 20, 5) * .2, col[0]); put(t, ((x + y) % 22) < 9, col[1], .85 + noise(W, H, 9) * .1); e = np.random.default_rng(3).random(H) * 5; t[(x < np.repeat(e[:, None], W, 1))] = (0, 0, 0, 0); t[(y < 1) | (y > H - 1)] = (*rgb(TEAL[2]), 255); t[(x < np.repeat(e[:, None], W, 1))] = 0; T['tape'] = t; T['tape_back'] = shades(.6 + noise(64, 38, 9) * .2, PAPER)
    def f(u, v):
        s = u * L; flat = L * .55
        if s < flat: px, py = s, .03
        else: a = (s - flat); th = a * .62 + a * a * .055; k = np.linspace(0, a, 24); ang = k * .5 + k * k * .085; px, py = flat + np.trapezoid(np.cos(ang), k), .03 + np.trapezoid(np.sin(ang), k)
        return V(px - L / 2, py, (.5 - v) * w)
    us = list(np.r_[0, np.linspace(.55, 1, 17)]); m.grid('tape', f, 0, 0, us=us, vs=[0, 1], mode='cutout'); m.grid('tape_back', f, 0, 0, us=us, vs=[0, 1], flip=True); return m
def crumple(r=1.6, seed=1):
    m = Mesh(); q = np.random.default_rng(seed); T['crumple'] = shades(.6 + noise(64, 64, 14, seed=4) * .3 + (noise(64, 64, 4, seed=6) - .5) * .3, PAPER); n = 9; dirs = q.normal(size=(16, 3)); dirs /= np.linalg.norm(dirs, axis=1)[:, None]; off = .78 + q.random(16) * .25
    g = {}
    def p(u, v):
        k = (round(u % 1, 4), round(v, 4)); a, b = u * 2 * math.pi, (v - .5) * math.pi; d = V(math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b)); s = min(o / max(1e-3, d @ e) for e, o in zip(dirs, off) if d @ e > .15); s = min(s, 1.15); j = np.random.default_rng(int(abs(math.sin(k[0] * 91.7 + k[1] * 311.3)) * 1e6) + seed).random() * .16; return d * r * (s - j)
    m.grid('crumple', p, 14, 8, smooth=False); lo = min(P_[1] for l in m.g.values() for P, _, _ in l for P_ in P); o = Mesh(); o.add(m, at=(0, -lo * .93, 0)); o.boxes = [(-r * .7, 0, -r * .7, r * .7, r * 1.5, r * .7)]; return o
def card(w=5.6, h=2.1, col=None):
    """Folded place card; the client letters its front, which stands upright."""
    m = Mesh(); a, b = int(w * 16), int(h * 16) + 10; x, y = field(a, b); t = shades(.88 + noise(a, b, 20) * .1, PAPER); put(t, y < 4, col or SUN, .6 + noise(a, b, 7) * .3); T['card_%d' % rgb((col or SUN)[2])[2]] = t; n = 'card_%d' % rgb((col or SUN)[2])[2]
    m.box(n, (-w / 2, 0, -.14), (w / 2, h, 0), bevel=.03); m.grid(n, lambda u, v: V((.5 - u) * w, h * v, -.14 - (1 - v) * 1.1), 1, 1); m.grid(n, lambda u, v: V((.5 - u) * w, h * v, -.2 - (1 - v) * 1.1), 1, 1, flip=True) if False else None
    m.boxes = [(-w / 2, 0, -.7, w / 2, h, 0)]; return m

# ---------------------------------------------------------------- the studio around, painted out of focus
def _wall(w, h, dark=0.):
    """Teal wallpaper with pale sprigs over warm panelling, w x h blocks, 8 pixels per block while painting."""
    k = 8; W, H = int(w * k), int(h * k); x, y = field(W, H); v = np.clip(.62 - .3 * (y / H) + .12 * noise(W, H, 160, seed=1) - dark, 0, 1); t = shades(v, ['#0f3f49', '#165862', '#1f7078', '#2c8b8d', '#43a69f', '#66bfb0'], 0, 0); im = Image.fromarray(t).convert('RGB'); d = ImageDraw.Draw(im)
    for i in range(int(w / 7) + 1):
        for j in range(int(h / 7) + 1):
            X, Y = (i + .5 * (j % 2)) * 7 * k, j * 7 * k; d.ellipse((X - 7, Y - 10, X + 7, Y + 10), fill='#5fb9a8'); d.ellipse((X - 4, Y - 4, X + 4, Y + 4), fill='#e8c25a')
    return im, d, k
def _soft(im, w, h, texel, blur, seed=0):
    """Out of focus, then put back on a coarse pixel grid with a little hand-made grain."""
    im = im.filter(ImageFilter.GaussianBlur(blur)).resize((int(w * texel), int(h * texel)), Image.BOX); a = np.asarray(im.convert('RGB'), float); H, W = a.shape[:2]
    d = np.tile(BAY, (H // 4 + 1, W // 4 + 1))[:H, :W, None]; a = np.round(np.clip(a + d * 9, 0, 255) / 9) * 9; out = np.full((H, W, 4), 255, np.uint8); out[..., :3] = np.clip(a, 0, 255); return out
from lobby_mesh import BAYER as BAY
def studio(x0=-26.5, x1=82.5, y0=-24.5, y1=43.5, z0=-26.5, z1=66.5, texel=4):
    """Inside of the room, seen from the table. y = 0 is the table top. Ignores the world's light, so it always looks like late afternoon."""
    w, d, h = x1 - x0, z1 - z0, y1 - y0; m = Mesh(); X = lambda v: (v - x0) * 8; Z = lambda v: (v - z0) * 8; Y = lambda v: (y1 - v) * 8; q = np.random.default_rng(12)
    def dado(D, W):
        D.rectangle((0, Y(-6), W, Y(y0)), fill='#8a5638'); D.rectangle((0, Y(-6), W, Y(-7.4)), fill='#c98a55'); D.rectangle((0, Y(y0 + 3), W, Y(y0)), fill='#5d3426')
        for i in range(0, W, 72): D.rectangle((i, Y(-8), i + 5, Y(y0 + 3)), fill='#75452f')
    # north: the big window over the sketchbook, garden and sky behind
    im, D, k = _wall(w, h); dado(D, im.width); a, b, t, s = 0, 50, 38, -4
    g = Image.new('RGB', im.size); gx, gy = field(*im.size); sky = np.clip((gy - Y(t)) / (Y(s) - Y(t)), 0, 1); g = Image.fromarray(shades(1 - sky, ['#fff3cf', '#ffe9b8', '#d9ecd8', '#a9ddec', '#83c9ee'], 0, 0)).convert('RGB'); G = ImageDraw.Draw(g)
    for cx, cy, r in ((12, 28, 4), (16, 29, 5), (21, 28, 3.6), (37, 32, 3.4), (41, 32.6, 4.4), (46, 32, 3)): G.ellipse((X(cx - r * 1.5), Y(cy + r * .7), X(cx + r * 1.5), Y(cy - r * .7)), fill='#fffaf0')
    for i in range(70): cx = q.uniform(-4, 54); r = q.uniform(3, 6); cy = 5 + 4 * math.sin(cx / 9 + 1); G.ellipse((X(cx - r), Y(cy + r), X(cx + r), Y(cy - r)), fill=['#a6cf8a', '#8fc07c', '#b9d99a'][i % 3])
    for i in range(90): cx = q.uniform(-4, 54); r = q.uniform(2, 5); cy = -2 + 3 * math.sin(cx / 6) + (6 if cx < 9 or cx > 44 else 0) * q.random(); G.ellipse((X(cx - r), Y(cy + r), X(cx + r), Y(cy - r)), fill=['#5f9c4c', '#78b455', '#4b8445', '#8ec65f'][i % 4])
    im.paste(g.crop((int(X(a)), int(Y(t)), int(X(b)), int(Y(s)))), (int(X(a)), int(Y(t))))
    for p in ((X(a) - 14, Y(t) - 14, X(b) + 14, Y(t)), (X(a) - 14, Y(s), X(b) + 14, Y(s) + 18), (X(a) - 14, Y(t), X(a), Y(s)), (X(b), Y(t), X(b) + 14, Y(s)), (X(16.6) - 5, Y(t), X(16.6) + 5, Y(s)), (X(33.3) - 5, Y(t), X(33.3) + 5, Y(s)), (X(a), Y(24) - 4, X(b), Y(24) + 4)): D.rectangle(p, fill='#fbf1dd')
    D.rectangle((X(a) - 60, Y(t) - 40, X(b) + 60, Y(t) - 30), fill='#7a4630')
    for e, sg in ((X(a), -1), (X(b), 1)):
        for i in range(8): u = e + sg * (i * 12 - 26); D.polygon([(u, Y(t) - 32), (u + 13, Y(t) - 32), (u + 13 + sg * 10, Y(s - 5)), (u + sg * 10, Y(s - 5))], fill=['#f3cf7a', '#e6b558', '#f8dc98'][i % 3])
    for cx, r, c in ((62, 0, '#d8402f'), (72, 0, '#f2b632')):
        D.rectangle((X(cx - 4), Y(26 if r == 0 else 20), X(cx + 4), Y(13)), fill='#8a5638'); D.rectangle((X(cx - 3.4), Y(25.4), X(cx + 3.4), Y(13.6)), fill='#fbf1dd'); D.ellipse((X(cx - 2.2), Y(22), X(cx + 2.2), Y(17.4)), fill=c)
    T['studio_n'] = _soft(im, w, h, texel, 5)
    # west: a shelf of paint jars, two frames
    im, D, k = _wall(d, h, .06); dado(D, im.width); L = lambda z: (z1 - z) * 8
    for cy in (12, 25):
        D.rectangle((L(56), Y(cy), L(-6), Y(cy - 1.2)), fill='#a96a40'); D.rectangle((L(56), Y(cy - 1.2), L(-6), Y(cy - 1.9)), fill='#5d3426'); z = -3.
        while z < 52: r = q.uniform(1.6, 2.8); hh = q.uniform(4, 8); c = ['#d8402f', '#f2b632', '#2fa39a', '#f585b1', '#fbf1dd', '#4b6cb8', '#f89737', '#9bd44a'][q.integers(8)]; D.rounded_rectangle((L(z + 2 * r), Y(cy + hh), L(z), Y(cy)), 8, fill=c); D.rectangle((L(z + 2 * r) + 3, Y(cy + hh) - 5, L(z) - 3, Y(cy + hh) + 5), fill='#fbf1dd'); D.rectangle((L(z + 2 * r) + 4, Y(cy + hh - 1), L(z + 2 * r) + 8, Y(cy + 1)), fill='#fff6e8'); z += 2 * r + q.uniform(.6, 2.6)
    T['studio_w'] = _soft(im, d, h, texel, 5)
    # east: a bookcase
    im, D, k = _wall(d, h, .1); dado(D, im.width); R = lambda z: (z - z0) * 8; D.rectangle((R(-12), Y(30), R(46), Y(y0)), fill='#7d4a30')
    for cy in (-22, -10, 3, 16):
        D.rectangle((R(-10), Y(cy + 11), R(44), Y(cy)), fill='#4f2c25'); z = -9.4
        while z < 41.5:
            r = q.uniform(1.4, 3.2); hh = q.uniform(7, 10.2); c = ['#d8402f', '#f2b632', '#2fa39a', '#27397a', '#fbf1dd', '#f89737', '#b5476f', '#78b634'][q.integers(8)]
            if q.random() < .12: z += 3; continue
            D.rectangle((R(z), Y(cy + hh), R(z + r) - 2, Y(cy)), fill=c); D.rectangle((R(z), Y(cy + hh * .78), R(z + r) - 2, Y(cy + hh * .7)), fill='#fbe9bd'); z += r
    T['studio_e'] = _soft(im, d, h, texel, 5)
    # south: a door with a round window and a clock
    im, D, k = _wall(w, h, .12); dado(D, im.width); S = lambda x: (x1 - x) * 8; D.rectangle((S(24), Y(22), S(-2), Y(y0)), fill='#a5452f'); D.rectangle((S(22), Y(20), S(0), Y(y0)), fill='#c95a3c'); D.ellipse((S(16), Y(16), S(6), Y(6)), fill='#ffe9b8'); D.ellipse((S(2), Y(-1), S(.4), Y(-2.6)), fill='#f2b632')
    D.ellipse((S(61), Y(27), S(45), Y(11)), fill='#d8402f'); D.ellipse((S(59.4), Y(25.4), S(46.6), Y(12.6)), fill='#fbf1dd'); D.line((S(53), Y(19), S(53), Y(24)), fill='#35293f', width=9); D.line((S(53), Y(19), S(49.6), Y(17.4)), fill='#35293f', width=9)
    T['studio_s'] = _soft(im, w, h, texel, 5)
    # floor with the round rug, ceiling with a warm glow from the window
    k = 8; fx, fy = field(w * k, d * k); t = shades(.4 + .35 * noise(w * k, d * k, 60, 200, 6) + .2 * ((fx.astype(int) // 48) % 2) - .2 * (fy / (d * k)), ['#4b2a24', '#65382a', '#7d4a30', '#94603c', '#b07a4c'], 0, 0); im = Image.fromarray(t).convert('RGB'); D = ImageDraw.Draw(im)
    for r, c in ((30, '#b8402f'), (27, '#fbe3b8'), (24, '#2a8a86'), (17, '#fbe3b8'), (14, '#d8702f'), (7, '#f2b632')): D.ellipse(((28 - x0 - r) * 8, (40 - z0 - r * .8) * 8, (28 - x0 + r) * 8, (40 - z0 + r * .8) * 8), fill=c)
    T['studio_f'] = _soft(im, w, d, 2, 7); cx, cy = field(w * 2, d * 2); T['studio_c'] = shades(np.clip(1 - np.hypot((cx / 2 + x0 - 25) / 70, (cy / 2 + z0 + 20) / 90), 0, 1), ['#c79a68', '#dcb482', '#efcf9f', '#fbe6bd', '#fff4d8'], .8, .1)
    A = lambda x, y, z: (x, y, z); U = [(0, 1), (1, 1), (1, 0), (0, 0)]
    for tx, P in (('n', [A(x0, y0, z0), A(x1, y0, z0), A(x1, y1, z0), A(x0, y1, z0)]), ('s', [A(x1, y0, z1), A(x0, y0, z1), A(x0, y1, z1), A(x1, y1, z1)]), ('w', [A(x0, y0, z1), A(x0, y0, z0), A(x0, y1, z0), A(x0, y1, z1)]), ('e', [A(x1, y0, z0), A(x1, y0, z1), A(x1, y1, z1), A(x1, y1, z0)]),
                  ('f', [A(x0, y0, z1), A(x1, y0, z1), A(x1, y0, z0), A(x0, y0, z0)]), ('c', [A(x0, y1, z0), A(x1, y1, z0), A(x1, y1, z1), A(x0, y1, z1)])): m.quad('studio_' + tx, P, U, None, 'glow')
    return m
def sunbeams(x0=2, z0=-24):
    """Three broad shafts of light from the window."""
    m = Mesh(); w, h = 32, 32; x, y = field(w, h); t = np.zeros((h, w, 4), np.uint8); t[..., :3] = rgb('#fff0c4'); t[..., 3] = np.round(np.sin(x / w * math.pi) ** .8 * (1 - y / h) * 5) / 5 * 34; T['ray'] = t
    for i in range(3): a = x0 + i * 16.6; m.grid('ray', lambda u, v, a=a, i=i: V(a + u * 14 + (1 - v) * 16, 36 - (1 - v) * 36, z0 + (1 - v) * (34 + i * 3)), 1, 1, mode='translucent', both=True)
    return m

# ---------------------------------------------------------------- the floating name of the game
FONT = Mesh and __import__('lobby_mesh').RES + '/font/marker.ttf'
def _glyphs(text, size, spacing=.05):
    """Outlines of the mod's marker lettering as one shapely shape, capitals size high, centred on x = 0."""
    from fontTools.ttLib import TTFont; from fontTools.pens.recordingPen import DecomposingRecordingPen; from shapely.geometry import Polygon; from shapely.ops import unary_union; from shapely import affinity
    f = TTFont(FONT); gs, cm = f.getGlyphSet(), f.getBestCmap(); x, out, cap = 0., [], None
    for ch in 'H' + text:
        pen = DecomposingRecordingPen(gs); g = gs[cm[ord(ch)]]; g.draw(pen); rings, cur = [], []
        for op, a in pen.value:
            if op == 'moveTo': cur = [a[0]]
            elif op == 'lineTo': cur.append(a[0])
            elif op == 'qCurveTo':
                pts = list(a); p0 = cur[-1]
                for i in range(len(pts) - 1):
                    c = pts[i]; e = pts[i + 1] if i == len(pts) - 2 else ((c[0] + pts[i + 1][0]) / 2, (c[1] + pts[i + 1][1]) / 2); cur += [tuple((1 - t) ** 2 * p0[k] + 2 * t * (1 - t) * c[k] + t * t * e[k] for k in (0, 1)) for t in (.5, 1)]; p0 = e
            elif op in ('closePath', 'endPath') and len(cur) > 2: rings.append(cur)
        s = None
        for r in sorted((Polygon(r).buffer(0) for r in rings), key=lambda p: -p.area): s = r if s is None else s.difference(r) if s.contains(r.representative_point()) else s.union(r)
        if cap is None: cap = s.bounds[3] - s.bounds[1]; continue
        if s is not None: out.append(affinity.translate(s, x, 0))
        x += g.width + spacing * cap
    u = affinity.scale(unary_union(out), size / cap, size / cap, origin=(0, 0)); b = u.bounds; return affinity.translate(u, -(b[0] + b[2]) / 2, 0)
def _slab(m, tex, shape, z0, z1, u, bevel=0., back=False, cell=None):
    """A flat shape with thickness. u maps x, y to the texture."""
    import shapely; shape = shape.simplify(.015); top = shape.buffer(-bevel, join_style=1).simplify(.012) if bevel else shape
    for z, sh, fl in ((z1, top, 1), (z0, shape, 0)):
        if not fl and not back: continue
        for t in shapely.constrained_delaunay_triangles(sh).geoms:
            p = list(t.exterior.coords)[:3]; a = (p[1][0] - p[0][0]) * (p[2][1] - p[0][1]) - (p[2][0] - p[0][0]) * (p[1][1] - p[0][1]); p = p if (a > 0) == bool(fl) else p[::-1]; P = [V(q[0], q[1], z) for q in p]; m.quad(tex, P + [P[2]], [u(*q) for q in p] + [u(*p[2])], [(0, 0, 1 if fl else -1)] * 4, 'glow')
    for g in getattr(shape, 'geoms', [shape]):
        for r, ccw in [(g.exterior, True)] + [(i, False) for i in g.interiors]:
            c = list(r.coords); c = c if r.is_ccw == ccw else c[::-1]
            for a, b in zip(c, c[1:]):
                n = V(b[1] - a[1], a[0] - b[0], 0); L = np.linalg.norm(n)
                if L < 1e-6: continue
                n /= L; h = z1 - (bevel or 0); s = lambda q: (lambda k: (min(1, max(0, k[0])), min(1, k[1] + .0)))(u(*q))
                m.quad(tex + '_side', [V(*a, z0), V(*b, z0), V(*b, h), V(*a, h)], [(0, 1), (1, 1), (1, 0), (0, 0)], [n] * 4, 'glow')
                if bevel: q = [V(a[0] - n[0] * bevel, a[1] - n[1] * bevel, z1), V(b[0] - n[0] * bevel, b[1] - n[1] * bevel, z1)]; m.quad(tex, [V(*a, h), V(*b, h), q[1], q[0]], [u(*a), u(*b), u(q[1][0], q[1][1]), u(q[0][0], q[0][1])], [(n + V(0, 0, 1)) / 1.414] * 4, 'glow')
def title(text, size, ramp, name, drips=()):
    """Thick glossy letters on a dark backing; paint runs from some of them. drips: (x, length, radius)."""
    from shapely.geometry import LineString, Point; from shapely.ops import unary_union
    m = Mesh(); g = _glyphs(text, size); runs = [LineString([(x, size * .2), (x, -l)]).buffer(r, 6).union(Point(x, -l).buffer(r * 1.35, 6)) for x, l, r in drips]
    # a run only starts where a letter stands on the line
    runs = [q for q, (x, l, r) in zip(runs, drips) if g.intersects(LineString([(x, 0), (x, size * .3)]))]; g = unary_union([g] + runs).buffer(.05).buffer(-.05); b = g.bounds; w, h = b[2] - b[0], size + 2.2
    W, H = int(w * 12), 64; x, y = field(W, H); Y = 1 - y / H; line = (Y * h - 2.2) / size                       # 0 at the foot of the letters, 1 at their head
    v = np.clip(.5 + .42 * line, .25, .95) + (noise(W, H, 40, 6, 3) - .5) * .06; t = shades(v, ramp, .75, .1); band = (line > .62 + .05 * np.sin(x / 9)) & (line < .8 + .04 * np.sin(x / 9)); put(t, band, ramp[-1]); T['title_' + name] = t; T['title_%s_side' % name] = shades(np.repeat(np.array([[.35, .3, .2, .1]]).T, 4, 1), ramp, .3, 0)
    T['title_ink'] = shades(np.full((8, 8), .5), ['#241b38', '#2b2140', '#33284c'], .3, 0); T['title_ink_side'] = shades(np.full((8, 8), .3), ['#1b142c', '#241b38'], .3, 0)
    u = lambda px, py: ((px - b[0]) / w, 1 - (py + 2.2) / h); _slab(m, 'title_' + name, g, 0, size * .2, u, size * .035); _slab(m, 'title_ink', g.buffer(size * .13, 5), -size * .18, size * .02, lambda px, py: (.5, .5), 0, True); return m
