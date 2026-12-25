#!/usr/bin/env python3
"""Paints the pictures of the museum map: original pixel art, 16 texels per block.
  museum_art.py              writes the PNG files into the scenery textures
  museum_art.py sheet OUT    contact sheet of everything (names as further arguments: only these, larger)
A half size hider is 8 x 16 texels (head 4x4, body 4x6, arms and legs 2x6), a block 16 x 16: the pictures are full of things of these sizes."""
import math, os, sys
import numpy as np
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); OUT = ROOT + '/src/main/resources/assets/paintedprophunt/textures/scenery/museum'
BAYER = (np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) + .5) / 16
def C(h): h = h.lstrip('#'); return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)
def R(s): return [C(x) for x in s.split()]
def mix(a, b, t): return np.asarray(a) * (1 - t) + np.asarray(b) * t

# colour ramps, dark to light, hues shift on the way
SKIN = [R('8a4b3c b8705a e0a07e f6cda6 ffe6c8'), R('5a3024 7e4a34 a56a48 c98e64 e2b088'), R('3a1f1c 55302a 77473a 976150 b57f68'), R('a0564a cc8068 eeb090 fbd8b8 fff0dc')]
RED = R('4a1220 7a1c26 b0302c d8503a f08a5a'); BLUE = R('16204a 233a78 2f62a8 4d92cc 8cc8e4'); TEAL = R('0e3038 14505a 1f7a7c 3aa79a 86d4b8'); GOLD = R('5a3414 8c5a1c c48a2a e8b844 fbe08a')
GREEN = R('16301e 28502a 447a34 74a446 b4cc6a'); PURP = R('2a1a44 4a2c6a 744690 a46cb0 d8a4cc'); BROWN = R('2c1a18 4c2e24 744a32 a07048 cca070'); GREY = R('24242e 44464e 6e7074 a0a09c d4d0c4'); WHITE = R('8a8690 b4b0b0 d6d0c8 eee8dc fffaf0')
PINK = R('6a2440 a03c5a d0647a ec9a9c fcd0c4'); ORNG = R('6a2414 a04018 d4681e f09a3a fccc74'); INK = C('#1c1826')
RAMPS = [RED, BLUE, TEAL, GOLD, GREEN, PURP, BROWN, GREY, WHITE, PINK, ORNG]

class Pic:
    def __init__(s, w, h, seed=0, bg='#d8c8a8'):
        s.W, s.H = w * 16, h * 16; s.a = np.zeros((s.H, s.W, 3)); s.a[:] = C(bg) if isinstance(bg, str) else bg
        s.y, s.x = np.mgrid[0:s.H, 0:s.W].astype(float); s.r = np.random.default_rng(seed); s.seed = seed; s.B = np.tile(BAYER, (s.H // 4 + 1, s.W // 4 + 1))[:s.H, :s.W]
    # masks
    def box(s, x0, y0, x1, y1): return (s.x >= x0) & (s.x < x1) & (s.y >= y0) & (s.y < y1)
    def ell(s, cx, cy, rx, ry=None): ry = rx if ry is None else ry; return ((s.x + .5 - cx) / rx) ** 2 + ((s.y + .5 - cy) / ry) ** 2 <= 1
    def poly(s, *p): im = Image.new('1', (s.W, s.H)); ImageDraw.Draw(im).polygon([(float(a), float(b)) for a, b in p], fill=1); return np.array(im)
    def line(s, *p, w=1): im = Image.new('1', (s.W, s.H)); ImageDraw.Draw(im).line([(float(a), float(b)) for a, b in p], fill=1, width=w); return np.array(im)
    def curve(s, pts, w=1, n=24):
        p = np.array(pts, float); q = [];
        for t in np.linspace(0, 1, n):
            v = p
            while len(v) > 1: v = v[:-1] * (1 - t) + v[1:] * t
            q.append(tuple(v[0]))
        return s.line(*q, w=w)
    # paint
    def put(s, m, c, a=1.): c = C(c) if isinstance(c, str) else np.asarray(c); s.a[m] = s.a[m] * (1 - a) + (c[m] if c.ndim == 3 else c) * a; return s
    def ramp(s, m, t, cols, d=1.):
        """Tone field t (0 dark .. 1 light) in the colours of a ramp, ordered dither between neighbours."""
        n = len(cols); v = np.clip(np.broadcast_to(t, (s.H, s.W)), 0, 1) * (n - 1); i = np.clip(np.floor(v + (s.B - .5) * d + .5), 0, n - 1).astype(int); s.a[m] = np.array(cols)[i][m]; return s
    def noise(s, sx, sy=None, o=3, seed=0):
        sy = sy or sx; g = np.random.default_rng(s.seed * 977 + seed); out = 0; amp = 1; tot = 0
        for _ in range(o):
            gw, gh = int(s.W / sx) + 3, int(s.H / sy) + 3; G = g.random((gh, gw)); u, v = s.x / sx, s.y / sy; i, j = u.astype(int), v.astype(int); f, k = u - i, v - j; f, k = f * f * (3 - 2 * f), k * k * (3 - 2 * k)
            out = out + amp * ((G[j, i] * (1 - f) + G[j, i + 1] * f) * (1 - k) + (G[j + 1, i] * (1 - f) + G[j + 1, i + 1] * f) * k); tot += amp; amp *= .5; sx, sy = max(1, sx / 2), max(1, sy / 2)
        return out / tot
    def ball(s, cx, cy, rx, ry, cols, lx=-.45, ly=-.6, lo=.05, hi=1., d=.7, m=None):
        """Round thing lit from the upper left."""
        k = s.ell(cx, cy, rx, ry); k = k if m is None else k & m; nx, ny = (s.x + .5 - cx) / rx, (s.y + .5 - cy) / ry; nz = np.sqrt(np.clip(1 - nx * nx - ny * ny, 0, 1)); s.ramp(k, lo + (hi - lo) * np.clip(nx * lx + ny * ly + nz * .66, 0, 1), cols, d); return k
    def tube(s, m, cx, rx, cols, lo=.1, hi=.95, d=.6): u = (s.x + .5 - cx) / rx; s.ramp(m, lo + (hi - lo) * np.clip(.85 - (u + .35) ** 2 * .75, 0, 1), cols, d); return m
    def rect(s, x0, y0, x1, y1, c): s.put(s.box(x0, y0, x1, y1), c); return s
    def px(s, x, y, c):
        if 0 <= int(x) < s.W and 0 <= int(y) < s.H: s.a[int(y), int(x)] = C(c) if isinstance(c, str) else c
    def rim(s, m, c, a=1., inner=False):
        e = np.zeros_like(m); e[1:] |= m[:-1]; e[:-1] |= m[1:]; e[:, 1:] |= m[:, :-1]; e[:, :-1] |= m[:, 1:]; q = ~m; f = np.zeros_like(m); f[1:] |= q[:-1]; f[:-1] |= q[1:]; f[:, 1:] |= q[:, :-1]; f[:, :-1] |= q[:, 1:]
        s.put(f & m if inner else e & ~m, c, a); return s
    def sprite(s, x, y, rows, pal, flip=False):
        for j, l in enumerate(rows):
            for i, k in enumerate(l[::-1] if flip else l):
                if k in pal: s.px(x + i, y + j, pal[k])
    # surface
    def strokes(s, amt=10, sx=9, sy=2, seed=50, m=None): n = (s.noise(sx, sy, 2, seed) - .5) * 2 * amt; s.a = s.a + (n if m is None else n * m)[..., None]; return s
    def aged(s, k=1.):
        """Old varnish: warmer, darker corners, a few hairline cracks."""
        d = np.hypot((s.x / s.W - .5) * 1.5, (s.y / s.H - .5) * 1.5); s.a = s.a * (1 - np.clip(d - .55, 0, 1) * .55 * k)[..., None] * np.array([1.02, .985, .92]); s.strokes(5 * k); return s
    def weave(s): s.a = s.a + np.where((s.x + s.y) % 2 == 0, 1.5, -1.5)[..., None]; return s
    def image(s): return Image.fromarray(np.clip(s.a, 0, 255).astype(np.uint8), 'RGB')

# ---- small cast: the size of a half size hider
HATS = ('none', 'none', 'flat', 'top', 'straw', 'scarf', 'bun', 'bowler')
def person(p, x, y, top=RED, low=BLUE, skin=0, hair=BROWN, hat='none', skirt=False, back=False, arm='down', item=None, side=1, dark=0.):
    """x left edge of the 8 texel wide figure, y the row below the feet. Lit from the left."""
    x, y = int(x), int(y); S = SKIN[skin]; f = lambda c: mix(c, C('#2a2038'), dark); Q = lambda x0, y0, x1, y1, c: p.rect(x + x0, y - y0, x + x1, y - y1, f(c))
    # legs or skirt
    if skirt:
        Q(2, 7, 6, 5, low[2]); Q(1, 5, 7, 2, low[2]); Q(1, 5, 2, 2, low[3]); Q(2, 7, 3, 2, low[3]); Q(5, 6, 7, 2, low[1]); Q(3, 2, 4, 1, S[1]); Q(5, 2, 6, 1, S[1]); Q(2, 1, 4, 0, INK); Q(5, 1, 7, 0, INK)
    else: Q(2, 6, 4, 1, low[2]); Q(4, 6, 6, 1, low[1]); Q(2, 6, 3, 1, low[3]); Q(2, 1, 4, 0, INK); Q(4, 1, 6, 0, INK)
    # torso
    Q(2, 12, 6, 6, top[2]); Q(2, 12, 3, 7, top[3]); Q(5, 11, 6, 6, top[1]); Q(2, 7, 6, 6, top[1]) if not skirt else None
    # arms
    if arm == 'up': Q(0, 15, 2, 11, top[3]); Q(0, 16, 2, 15, S[3]); Q(6, 15, 8, 11, top[1]); Q(6, 16, 8, 15, S[2])
    elif arm == 'one': Q(0, 12, 2, 7, top[3]); Q(0, 7, 2, 6, S[3]); Q(6, 16, 8, 11, top[1]); Q(6, 17, 8, 16, S[2])
    elif arm == 'fold': Q(1, 12, 2, 9, top[3]); Q(6, 12, 7, 9, top[1]); Q(1, 10, 7, 8, top[3]); Q(3, 9, 5, 8, S[3])
    else: Q(0, 12, 2, 7, top[3]); Q(1, 11, 2, 7, top[2]); Q(0, 7, 2, 6, S[3]); Q(6, 12, 8, 7, top[1]); Q(6, 7, 8, 6, S[2])
    # head
    Q(2, 16, 6, 12, S[3]); Q(5, 16, 6, 12, S[2]); Q(2, 12.9, 6, 12, S[2])
    if back: Q(2, 16, 6, 12, hair[2]); Q(2, 16, 3, 13, hair[3]); Q(2, 13, 6, 12, S[2])
    else: Q(2, 16, 6, 15, hair[2]); Q(5 if side > 0 else 2, 16, 6 if side > 0 else 3, 13, hair[1]); Q(3, 14, 4, 13, INK); Q(5 if side < 0 else 4, 14, 6 if side < 0 else 5, 13, INK)
    if hat == 'flat': Q(1, 17, 7, 16, hair[1]); Q(2, 18, 6, 17, hair[2])
    elif hat == 'top': Q(1, 16.5, 7, 15.5, INK); Q(2, 20, 6, 16, C('#2e2a3c')); Q(2, 20, 3, 16, C('#4e4a60')); Q(2, 17, 6, 16, top[2])
    elif hat == 'straw': Q(0, 17, 8, 16, GOLD[3]); Q(2, 19, 6, 17, GOLD[4]); Q(2, 18, 6, 17, top[2])
    elif hat == 'scarf': Q(2, 17, 6, 15, low[3]); Q(1, 15, 2, 12, low[2]); Q(6, 15, 7, 12, low[1])
    elif hat == 'bun': Q(3, 18, 5, 16, hair[2]); Q(2, 16, 6, 15, hair[3])
    elif hat == 'bowler': Q(1, 16.5, 7, 15.5, BROWN[0]); Q(2, 18, 6, 16, BROWN[1])
    if item == 'basket': Q(-2, 7, 2, 3, BROWN[3]); Q(-2, 5, 2, 3, BROWN[2]); Q(-1, 8, 1, 7, RED[3]); Q(1, 8, 2, 7, GREEN[3])
    elif item == 'balloon':
        for k in range(8): p.px(x + 7 + (k // 4), y - 17 - k, f(WHITE[3]))
        p.ball(x + 9, y - 30, 4.5, 5.5, low)
    elif item == 'loaf': Q(-1, 9, 3, 7, ORNG[3]); Q(-1, 8, 3, 7, ORNG[2])
    elif item == 'cane': Q(8, 8, 9, 0, BROWN[1])
    elif item == 'book': Q(2, 10, 6, 7, WHITE[3]); Q(4, 10, 5, 7, WHITE[1])
def crowd(p, r, x, y, **k):
    a = dict(top=RAMPS[r.integers(len(RAMPS))], low=RAMPS[r.integers(len(RAMPS))], skin=int(r.choice([0, 0, 1, 2, 3])), hair=[BROWN, GOLD, GREY, ORNG, R('120e18 221c28 38303c 5a4c54 80707a')][r.integers(5)], hat=str(r.choice(HATS)), skirt=bool(r.random() < .45), back=bool(r.random() < .25), arm=str(r.choice(['down', 'down', 'down', 'fold', 'one', 'up'])), item=[None, None, None, 'basket', 'loaf', 'cane'][r.integers(6)], side=int(r.choice([-1, 1]))); a.update(k); person(p, x, y, **a)

# ---- still life things, about one block big
def melon(p, cx, cy, r=8): m = p.ball(cx, cy, r, r * .92, GREEN); p.put(m & (np.abs(((p.x + .5 - cx) / np.sqrt(np.clip(1.02 - ((p.y + .5 - cy) / (r * .92)) ** 2, .02, 1)) + 40) % 5 - 2.5) < .9), GREEN[1], .75)
def cutmelon(p, cx, cy, r=8):
    u = p.ell(cx, cy, r, r * .9) & (p.y >= cy); p.put(u, GREEN[1]); p.put(p.ell(cx, cy, r - 1, r * .9 - 1) & (p.y >= cy), WHITE[3]); k = p.ell(cx, cy, r - 2, r * .9 - 2) & (p.y >= cy); p.ramp(k, .8 - (p.y - cy) / r * .5, RED[1:])
    for i in range(-2, 3): p.px(cx + i * 2.4, cy + 2 + (i % 2) * 2, INK)
def pumpkin(p, cx, cy, r=8):
    for o in (-.62, .62, -.32, .32, 0): p.ball(cx + o * r, cy, r * .5, r * .82, ORNG)
    p.rect(cx - 1, cy - r - 1, cx + 1, cy - r + 3, GREEN[1])
def lantern(p, x, y): # x left, y bottom, 8 wide 12 high
    p.rect(x + 1, y - 10, x + 7, y, GREY[1]); p.rect(x, y - 1, x + 8, y, GREY[0]); p.rect(x + 2, y - 8, x + 6, y - 2, GOLD[3]); p.rect(x + 3, y - 7, x + 5, y - 3, GOLD[4]); p.rect(x + 1, y - 8, x + 2, y - 1, GREY[2]); p.rect(x + 2, y - 12, x + 6, y - 10, GREY[2]); p.rect(x + 3, y - 14, x + 5, y - 12, GREY[1])
def pot(p, x, y, w=14, h=14, cols=ORNG, band=True):
    c = x + w / 2
    for j in range(h):
        t = j / (h - 1); r = w / 2 * (0.62 + .38 * math.sin(min(1, (1 - t) * 1.15) * math.pi * .86) if t < .86 else .78); r = w * .3 if .8 < t <= .88 else w * .38 if t > .88 else r
        m = p.box(c - r, y - 1 - j, c + r, y - j); p.tube(m, c, r, cols)
    if band: k = p.box(x + 1, y - h * .55, x + w - 1, y - h * .4) & (np.any(p.a != 0, axis=2)); p.put(k & ((p.x.astype(int) - int(x)) % 4 < 2), cols[4], .8)
def vase(p, x, y, cols=BLUE, w=10, h=18, flowers=None, r=None):
    c = x + w / 2
    if flowers:
        for i in range(11):
            a = -math.pi / 2 + (i - 5) * .27; L = 9 + (i * 5) % 7; ex, ey = c + math.cos(a) * L * 1.15, y - h + 2 + math.sin(a) * L; p.put(p.line((c, y - h + 2), (ex, ey)), GREEN[2])
            f = flowers[i % len(flowers)]; p.put(p.ell(ex, ey, 2.6), f[2]); p.put(p.ell(ex - .6, ey - .6, 1.6), f[3]); p.px(ex, ey, GOLD[4])
        for i in range(8): a = -math.pi + i * .45; p.put(p.ell(c + math.cos(a) * 6, y - h + math.sin(a) * 4, 2.2, 1.3), GREEN[1 + i % 3])
    for j in range(h):
        t = j / h; r_ = w * (.32 if t < .08 else .28 + .24 * math.sin(math.pi * min(1, t * 1.25)) if t < .72 else .24 if t < .9 else .34); p.tube(p.box(c - r_, y - 1 - j, c + r_, y - j), c, r_, cols)
def book(p, x, y, w, h, cols): p.rect(x, y - h, x + w, y, cols[2]); p.rect(x, y - h, x + 1, y, cols[3]); p.rect(x + w - 1, y - h, x + w, y, cols[1]); p.rect(x, y - h + 2, x + w, y - h + 3, cols[4]); p.rect(x, y - 3, x + w, y - 2, cols[4])
def crate(p, x, y, fruit=None, w=16, h=12):
    p.rect(x, y - h, x + w, y, BROWN[2])
    for j in range(0, h, 4): p.rect(x, y - h + j, x + w, y - h + j + 3, BROWN[3]); p.rect(x, y - h + j, x + w, y - h + j + 1, BROWN[4])
    p.rect(x, y - h, x + 2, y, BROWN[2]); p.rect(x + w - 2, y - h, x + w, y, BROWN[1])
    if fruit is not None:
        for j in range(2):
            for i in range(int(w / 4)): p.ball(x + 2.2 + i * 4 - (j % 2), y - h - 1 - j * 2.4 + 1, 2.3, 2.3, fruit)
def cake(p, x, y, w=16):
    p.rect(x, y - 8, x + w, y, BROWN[3]); p.rect(x, y - 3, x + w, y, BROWN[2]); p.rect(x, y - 5, x + w, y - 4, PINK[3]); p.rect(x, y - 10, x + w, y - 7, WHITE[4]); p.rect(x + w - 3, y - 10, x + w, y - 5, WHITE[2])
    for i in range(x, x + w, 4): p.rect(i, y - 7, i + 2, y - 5 - (i // 4) % 2, WHITE[3])
    for i in range(3): p.ball(x + 3 + i * (w - 6) / 2, y - 11, 1.8, 1.8, RED)
def cloth(p, y, cols, top=None): # table with a hanging cloth
    p.ramp(p.y >= y, .95 - (p.y - y) / max(1, p.H - y) * .3 - (np.sin(p.x * .5 + np.sin(p.x * .13) * 3) > .3) * np.clip((p.y - y - 6) / 12, 0, 1) * .4, cols, .8); p.rect(0, y, p.W, y + 1, cols[4])
def tree(p, cx, base, r, h, cols=GREEN, seed=0):
    g = np.random.default_rng(seed); p.rect(cx - max(1, r * .12), base - h, cx + max(1, r * .12), base, BROWN[1])
    for i in range(9): a = g.random() * 6.28; d = r * .6 * g.random(); p.ball(cx + math.cos(a) * d, base - h - r * .4 + math.sin(a) * d * .8, r * .55, r * .5, cols, lo=.0, hi=.9)
def house(p, x, y, w, h, wall, roof, r, gable=True, win=GOLD, door=True, n=None):
    p.ramp(p.box(x, y - h, x + w, y), .75 - (p.x - x) / w * .35 + (p.noise(5, 2, 2, int(x) + 3) - .5) * .25, wall, .6)
    if gable: p.ramp(p.poly((x - 2, y - h), (x + w / 2, y - h - w * .5), (x + w + 1, y - h)), .7 - (p.x - x) / w * .5 + ((p.y.astype(int) % 3) == 0) * .15, roof, .4)
    else: p.ramp(p.poly((x - 2, y - h), (x + 3, y - h - 10), (x + w - 4, y - h - 10), (x + w + 1, y - h)), .7 - (p.x - x) / w * .3 + ((p.y.astype(int) % 3) == 0) * .2, roof, .4)
    n = n or max(1, int((w - 4) // 9)); st = (w - n * 5) / (n + 1)
    for j in range(int((h - 6) // 11)):
        for i in range(n):
            wx, wy = int(x + st + i * (5 + st)), int(y - h + 4 + j * 11)
            if j == int((h - 6) // 11) - 1 and door and i == n // 2: p.rect(wx - 1, y - 11, wx + 6, y, BROWN[1]); p.rect(wx, y - 10, wx + 5, y, BROWN[2]); p.px(wx + 4, y - 5, GOLD[4]); continue
            lit = r.random() < .4; p.rect(wx - 1, wy - 1, wx + 6, wy + 7, WHITE[3]); p.rect(wx, wy, wx + 5, wy + 6, win[4] if lit else BLUE[1]); p.rect(wx, wy, wx + 5, wy + 2, win[3] if lit else BLUE[2]); p.rect(wx + 2, wy, wx + 3, wy + 6, WHITE[2]); p.rect(wx - 1, wy + 7, wx + 6, wy + 8, WHITE[1])
def clouds(p, y0, y1, cols, seed=0, thr=.55, sx=26): n = p.noise(sx, sx * .35, 4, seed); m = (n > thr) & (p.y >= y0) & (p.y < y1); u = np.roll(n, 2, 0); p.ramp(m, np.clip(.55 + (n - u) * 4 + (n - thr) * 1.4, 0, 1), cols); return m

PICS = {}
def pic(name, w, h, title, seed=0):
    def d(f): PICS[name] = (w, h, title, seed, f); return f
    return d

# ==== the market, the biggest canvas of the house
@pic('market', 14, 7, 'Market Day, Everybody Came', 3)
def market(p):
    r = p.r; p.ramp(p.y < 50, 1 - p.y / 54, R('f6c88a f4dca8 c8dcc8 8cc4d0 5aa4c4'), .7); clouds(p, 2, 34, R('e8c0a0 f6dcc0 fff4e0'), 4, .6)
    for x, w, h, wl, rf, g in ((-6, 26, 34, WHITE, RED, 1), (20, 20, 44, GOLD, BROWN, 1), (40, 26, 31, PINK, TEAL, 0), (66, 16, 40, BLUE, RED, 1), (138, 18, 42, WHITE, BROWN, 1), (156, 24, 33, TEAL, RED, 1), (180, 18, 46, ORNG, BROWN, 1), (198, 30, 34, WHITE, BLUE, 0)): house(p, x, 54, w, h, wl, rf, r, g)
    p.ramp(p.box(84, 20, 136, 54), .8 - (p.x - 84) / 52 * .3, WHITE, .5); p.ramp(p.poly((81, 20), (110, 6), (139, 20)), .75 - (p.x - 82) / 60 * .5, TEAL, .4); p.rect(105, 0, 115, 19, WHITE[3]); p.rect(113, 0, 115, 19, WHITE[1]); p.put(p.ell(110, 9, 4.4), GOLD[4]); p.put(p.line((110, 9), (110, 6)), INK); p.put(p.line((110, 9), (112, 10)), INK)
    for i in range(6): p.rect(88 + i * 8, 26, 92 + i * 8, 36, BLUE[1]); p.rect(88 + i * 8, 26, 92 + i * 8, 29, BLUE[3]); p.tube(p.box(86 + i * 8, 39, 90 + i * 8, 54), 88 + i * 8, 2, WHITE); i < 5 and p.rect(91 + i * 8, 42, 94 + i * 8, 54, BROWN[0])
    n = p.noise(14, 5, 3, 9); g = p.y >= 52; p.ramp(g, .45 + (p.y - 52) / 60 * .32 + (n - .5) * .35, R('8a6a5a a88a70 c4a882 dcc49a ecdcb4'), .7); j = ((p.y.astype(int) - 52) % 5 == 0) | ((p.x.astype(int) + ((p.y.astype(int) - 52) // 5 % 2) * 5) % 10 == 0); p.put(g & j, '#9a7a66', .24)
    for a, b in ((0, 45), (45, 90), (134, 179), (179, 223)):
        for t in np.linspace(0, 1, 10)[:-1]: x = a + (b - a) * t; y = 30 + 9 * (4 * t * (1 - t)); k = [RED, GOLD, TEAL, WHITE][int(x) % 4]; p.put(p.poly((x, y), (x + 4, y), (x + 2, y + 4)), k[3])
    S = ((3, 75, 38, RED, (ORNG, GREEN)), (48, 73, 36, TEAL, (RED, GOLD)), (138, 73, 36, GOLD, (PURP, GREEN)), (182, 75, 38, BLUE, (RED, ORNG)))
    for x, y in [(int(a), 65 + int(r.integers(-3, 3))) for a in np.linspace(0, 212, 13) + r.integers(-3, 4, 13)]: crowd(p, r, x, y, dark=.18)
    for x, y, w, c, goods in S:
        p.rect(x + 1, y - 26, x + 2, y, BROWN[1]); p.rect(x + w - 2, y - 26, x + w - 1, y, BROWN[1]); p.rect(x + 2, y - 20, x + w - 2, y - 8, mix(BROWN[1], INK, .35))
        for q in (.22, .64): crowd(p, r, x + w * q, y - 3, item=None, back=False, arm='fold', hat=str(r.choice(['none', 'bun', 'scarf', 'flat'])))
        for i in range(0, w, 4):
            k = c if i // 4 % 2 else WHITE
            for q in range(8): p.rect(x + i - (q // 3), y - 30 + q, x + i + 4 + (q // 3 if i + 4 >= w else 0), y - 29 + q, k[4 - q // 3] if q < 7 else k[2])
            p.put(p.ell(x + i + 2, y - 22, 2, 2.4) & (p.y >= y - 22), k[2])
        for i, f in enumerate(goods): crate(p, x + 1 + i * (w // 2 - 1), y, f, w // 2 - 1, 9)
    p.ball(111, 83, 20, 6.5, WHITE); p.put(p.ell(111, 82, 17, 4.4), BLUE[3]); p.put(p.ell(109, 81.5, 11, 2.4), BLUE[4]); p.tube(p.box(109, 62, 113, 82), 111, 2.4, WHITE); p.ball(111, 66, 8, 2.8, WHITE); p.put(p.ell(111, 65, 6.4, 1.4), BLUE[4]); p.ball(111, 59, 3, 3, GOLD)
    for q in (-1, 1): p.put(p.curve([(111, 60), (111 + 10 * q, 57), (111 + 11 * q, 80)]), BLUE[4])
    ps = [(int(a), int(b)) for b, m in ((88, 15), (98, 14), (111, 13)) for a in np.linspace(0, 212, m) + r.integers(-4, 5, m)]
    for i, (x, y) in enumerate(ps):
        if (86 < x + 4 < 136 and y < 96) or (y > 100 and (x < 48 or x > 174)): continue
        crowd(p, r, x, y, item='balloon' if i in (3, 24) else [None, 'basket', 'loaf', 'cane', None, None][int(r.integers(6))])
    for x, f in ((2, ORNG), (208, GREEN)): crate(p, x, 110, f, 14, 11)
    melon(p, 27, 103, 7); melon(p, 39, 105, 5.8); pumpkin(p, 185, 102, 8); pumpkin(p, 199, 105, 5.5)
    for x, g in ((62, 1), (156, 0)): p.rect(x, 106, x + 8, 109, BROWN[3]); p.rect(x + (0 if g else 6), 103, x + (2 if g else 9), 107, BROWN[2]); p.rect(x + 1, 109, x + 2, 111, BROWN[1]); p.rect(x + 6, 109, x + 7, 111, BROWN[1])
    p.strokes(5)
# ==== teal gallery: people and places
def bust(p, bg, coat, skin, hair, cx=None, cy=None, k=1., seed=0, lace=False, beard=False, hairdo='short', hat=None, smile=0, brow=0, glasses=False, bow=None, wide=1.):
    """Half length portrait, face about one block."""
    W, H = p.W, p.H; cx = cx or W / 2; cy = cy or H * .36; rx, ry = 9.5 * k * wide, 12 * k; S = SKIN[skin]; n = p.noise(12, 8, 3, seed)
    p.ramp(p.y >= 0, .75 - np.hypot((p.x - cx - 8) / W, (p.y - cy) / H) * 1.1 + (n - .5) * .35, bg)
    sh = p.poly((cx - 23 * k * wide, H), (cx - 21 * k * wide, cy + 25 * k), (cx - 13 * k * wide, cy + 18 * k), (cx - 5 * k, cy + 14 * k), (cx + 5 * k, cy + 14 * k), (cx + 13 * k * wide, cy + 18 * k), (cx + 21 * k * wide, cy + 25 * k), (cx + 24 * k * wide, H))
    if hairdo == 'long': p.ramp(p.ell(cx, cy + 6 * k, rx + 4 * k, ry + 9 * k), .75 - (p.x - cx + 10) / 34 + (np.sin(p.x * 1.7) * .1), hair, .5)
    if hairdo == 'big': p.ball(cx, cy - 5 * k, rx + 7 * k, ry + 3 * k, hair)
    p.ramp(sh, .72 - (p.x - cx + 20) / 60 + (p.noise(7, 4, 2, 5) - .5) * .4, coat, .8); p.put(p.line((cx - 13 * k * wide, cy + 30 * k), (cx - 15 * k * wide, H), w=1), coat[0]); p.put(p.line((cx + 13 * k * wide, cy + 30 * k), (cx + 15 * k * wide, H), w=1), coat[0])
    p.ramp(p.box(cx - 5 * k, cy + 6 * k, cx + 5 * k, cy + 16 * k) , .45 - (p.x - cx) / 26 - (p.y < cy + 13 * k) * .2, S, .5)
    for q in (-1, 1): p.ball(cx + q * rx, cy + 2 * k, 2.4 * k, 3.4 * k, S, hi=.8)
    face = p.ball(cx, cy, rx, ry, S, lx=-.5, ly=-.45, lo=.18, hi=1.02, d=.5)
    p.put(p.ell(cx - rx * .52, cy + 4.5 * k, 2.4 * k, 1.8 * k) & face, PINK[3], .45); p.put(p.ell(cx + rx * .5, cy + 4.5 * k, 2.4 * k, 1.8 * k) & face, PINK[2], .35)
    ey = int(cy); d = int(round(4 * k * wide))
    for q in (-1, 1):
        ex = int(cx + q * d - 1); p.rect(ex - 1, ey - 1, ex + 3, ey + 2, WHITE[4]); p.rect(ex + (0 if q < 0 else 0), ey - 1, ex + 2, ey + 2, BLUE[1] if seed % 2 else BROWN[1]); p.px(ex, ey - 1, WHITE[4]); p.rect(ex - 1, ey - 2, ex + 3, ey - 1, S[0]); y = ey - 5 - (brow if q > 0 else 0); p.rect(ex - 1, y, ex + 4, y + 1 + (k > 1), hair[1])
        if glasses: m = p.ell(ex + 1, ey + .5, 4.2, 4.2); p.rim(m, GOLD[3], inner=True)
    if glasses: p.rect(cx - 1, ey, cx + 1, ey + 1, GOLD[3])
    nx = int(cx); p.rect(nx, ey + 1, nx + 2, ey + 5 * k, S[2]); p.rect(nx - 1, ey + 1, nx, ey + 5 * k, S[4]); p.rect(nx - 1, ey + 5 * k, nx + 3, ey + 5 * k + 1, S[1])
    if beard: p.ramp(p.ell(cx, cy + 9 * k, rx * .92, 8 * k) & (p.y > cy + 5 * k) & ~p.ell(cx, cy + 8.4 * k, 3.4, 1.6), .75 - (p.x - cx + 8) / 22 + np.sin(p.x * 2.1) * .15, hair, .4)
    my = int(cy + 8 * k); p.rect(nx - 3, my, nx + 4, my + 1, RED[1]); p.rect(nx - 2, my + 1, nx + 3, my + 2, PINK[2])
    if smile: p.px(nx - 4, my - 1, RED[1]); p.px(nx + 4, my - 1, RED[1])
    top = p.ell(cx, cy - 1 * k, rx + 1.4 * k, ry + 1.6 * k) & (p.y < cy - 5 * k + np.abs(p.x - cx) * (.42 if hairdo != 'bald' else 9)); 
    if hairdo != 'bald': p.ramp(top, .8 - (p.x - cx + 10) / 26 + np.sin(p.x * 1.3 + p.y * .4) * .14, hair, .5)
    else: p.ramp(p.ell(cx, cy, rx + 1.5 * k, ry) & (np.abs(p.x - cx) > rx * .86) & (p.y < cy + 3) & (p.y > cy - 7), .6, hair)
    if hairdo == 'bun': p.ball(cx, cy - ry - 3 * k, 5 * k, 4 * k, hair)
    if lace:
        for i in range(-4, 5): p.ball(cx + i * 3.1 * k, cy + (15.5 + 3 * math.cos(i * .36)) * k, 2.8 * k, 2.8 * k, WHITE)
    elif bow: p.put(p.poly((cx - 7, cy + 13 * k), (cx, cy + 16 * k), (cx - 7, cy + 20 * k)), bow[3]); p.put(p.poly((cx + 7, cy + 13 * k), (cx, cy + 16 * k), (cx + 7, cy + 20 * k)), bow[1]); p.rect(cx - 1, cy + 15 * k, cx + 2, cy + 18 * k, bow[4])
    else: p.put(p.poly((cx - 5, cy + 13 * k), (cx + 5, cy + 13 * k), (cx, cy + 22 * k)), WHITE[3]); p.put(p.line((cx - 6, cy + 13 * k), (cx, cy + 24 * k), w=2), coat[3]); p.put(p.line((cx + 6, cy + 13 * k), (cx, cy + 24 * k), w=2), coat[1])
    if hat: hat(cx, cy - ry * .72)

@pic('cake_lady', 3, 4, 'Lady, Guarding a Cake', 11)
def cake_lady(p):
    bust(p, R('1a2a34 24404a 3a6266 648a80'), PURP, 0, ORNG, cy=20, k=.95, hairdo='bun', lace=True, smile=1, seed=1)
    p.ramp(p.y >= 53, .9 - (p.y - 53) / 24, WHITE); p.rect(0, 53, 48, 54, WHITE[4]); p.ball(24, 55, 13, 2.6, GREY); cake(p, 16, 55, 16)
    for q, x in ((0, 10), (1, 35)): p.ball(x + 2, 51, 4, 2.8, SKIN[0]); p.tube(p.box(x - 1, 44, x + 6, 49), x + 2.5, 4, PURP)
    p.aged(.8)
@pic('late_gentleman', 3, 4, 'Gentleman, Slightly Late', 12)
def late(p):
    def hat(cx, y): p.rect(cx - 13, y - 1, cx + 13, y + 1, INK); p.tube(p.box(cx - 8, y - 15, cx + 8, y - 1), cx, 9, R('1c1826 2c2a3c 46465c 6e6e84')); p.rect(cx - 8, y - 4, cx + 8, y - 1, RED[2])
    bust(p, R('3a1c1a 5c2e22 86502e b27c48'), R('16202c 22344a 345270 5a7e9a 90b0bc'), 3, GREY, cy=29, k=.9, beard=True, hat=hat, brow=1, bow=RED)
    p.ball(38, 57, 5, 5, GOLD); p.put(p.ell(38, 57, 3.4), WHITE[4]); p.put(p.line((38, 57), (38, 54)), INK); p.put(p.line((38, 57), (40, 57)), INK); p.put(p.curve([(34, 60), (26, 64), (24, 52)]), GOLD[3]); p.aged()
@pic('general', 3, 4, 'General Without a War', 13)
def general(p):
    def hat(cx, y): p.put(p.poly((cx - 16, y + 1), (cx - 9, y - 7), (cx, y - 11), (cx + 9, y - 7), (cx + 16, y + 1), (cx, y - 2)), BLUE[0]); p.put(p.line((cx - 16, y + 1), (cx, y - 2), (cx + 16, y + 1), w=2), GOLD[3]); p.ball(cx, y - 6, 2.6, 2.6, RED); p.ball(cx, y - 13, 2.5, 4, WHITE)
    bust(p, R('1c2e24 2e4a34 54744a 88a064'), RED, 2, GREY, cy=24, k=1., beard=False, hat=hat, wide=1.06)
    p.put(p.curve([(17, 30), (12, 34), (9, 28)], w=2), GREY[4]); p.put(p.curve([(31, 30), (36, 34), (39, 28)], w=2), GREY[3]); p.rect(19, 30, 30, 32, GREY[3])
    for x in (5, 43): p.ball(x, 45, 6, 3, GOLD); [p.rect(x - 5 + i * 2, 47, x - 4 + i * 2, 51, GOLD[3]) for i in range(5)]
    for i, c in enumerate((GOLD, BLUE, GREEN, PINK, GOLD, WHITE)): x, y = 27 + (i % 3) * 6, 50 + (i // 3) * 7; p.rect(x, y - 3, x + 3, y, c[3]); p.ball(x + 1.5, y + 1.5, 2, 2, GOLD)
    for y in range(48, 64, 5): p.px(23, y, GOLD[4]); p.px(24, y, GOLD[3])
    p.aged()
@pic('committee', 8, 4, 'The Committee Decides Nothing', 14)
def committee(p):
    r = p.r; p.ramp(p.y < 64, .5 + (p.noise(18, 10, 3, 2) - .5) * .5 - np.abs(p.x - 64) / 200, R('221a26 3a2c34 5a4440 7e6450')); 
    for x in (6, 52, 98): p.rect(x, 5, x + 24, 24, GOLD[1]); p.rect(x + 1, 6, x + 23, 23, GOLD[3]); p.ramp(p.box(x + 3, 8, x + 21, 21), 1 - (p.y - 8) / 14 + (p.noise(7, 4, 2, x) - .5), [BLUE[1:], GREEN, ORNG][x // 46]); 
    p.rect(0, 58, 128, 64, BROWN[1]); p.rect(0, 58, 128, 59, BROWN[2])
    hats = ['top', 'none', 'bowler', 'bun', 'none', 'top', 'flat', 'none', 'bun', 'bowler', 'none', 'top']
    for i in range(12): crowd(p, r, 4 + i * 10.4, 48 - (i % 2) * 2, hat=hats[i], back=False, item=None, arm='down', skirt=False, dark=.22, top=[GREY, BLUE, BROWN, GREEN][i % 4])
    # the table with papers, front row seated behind it
    for i in range(11): crowd(p, r, 9 + i * 10.4, 58, hat=hats[(i * 5 + 2) % 12], back=False, item=None, arm='fold', side=1 if i < 5 else -1, top=[PURP, RED, TEAL, GREY, GOLD, BLUE][i % 6])
    p.ramp(p.y >= 53, .75 - (p.y - 53) / 14, GREEN[:4]); p.rect(0, 53, 128, 54, GREEN[4])
    for x in (12, 34, 58, 81, 104): p.rect(x, 56, x + 10, 61, WHITE[3]); p.rect(x, 56, x + 10, 57, WHITE[4]); [p.rect(x + 1, q, x + 8 - q % 3, q + 1, GREY[2]) for q in (58, 60)]
    lantern(p, 24, 58); lantern(p, 95, 58); p.rect(48, 52, 54, 57, BLUE[1]); p.rect(51, 47, 52, 52, WHITE[4]); p.aged()
@pic('audience', 12, 6, 'The Audience Is Looking at You', 15)
def audience(p):
    r = p.r; p.ramp(p.y >= 0, .55 - p.y / 260 - np.abs(p.x - 96) / 260, R('2a0e20 461428 6e1c2c 962c30'), .7)
    for x in range(0, 192, 32):
        p.rect(x + 2, 0, x + 30, 14, mix(RED[0], INK, .4)); p.put(p.ell(x + 16, 15, 14, 5), GOLD[2]); p.put(p.ell(x + 16, 14, 14, 4), GOLD[3]); crowd(p, r, x + 5, 17, item=None, arm='down', back=False); crowd(p, r, x + 18, 17, item=None, arm='fold', back=False)
        p.ramp(p.box(x + 2, 12, x + 30, 21), .8 - (p.x - x) / 60, RED); p.rect(x + 2, 12, x + 30, 13, GOLD[3]); p.ball(x, 17, 3, 6, GOLD)
    for k, y in enumerate((37, 49, 61, 74, 88)):
        o = (k % 2) * 6
        for x in range(-6 + o, 192, 13): crowd(p, r, x + 1, y + 4, item=None, back=False, arm=str(r.choice(['fold', 'down', 'fold', 'one' if k in (2, 4) else 'down'])), dark=.3 - k * .075)
        for x in range(-6 + o, 192, 13): p.ball(x + 5, y, 6.4, 4.4, RED, hi=.6 + .08 * k); p.rect(x - 1, y + 1, x + 12, y + 9, RED[1] if k < 3 else RED[2]); p.rect(x + 11, y + 1, x + 12, y + 9, RED[0]); p.px(x + 5, y + 4, GOLD[3])
    p.aged(.5)
@pic('harbour', 8, 4, 'Harbour, Before Supper', 16)
def harbour(p):
    r = p.r; hz = 27; p.ramp(p.y < hz, 1 - p.y / hz * .95, R('fbe6a0 f8c07c ee9474 b8748c 6a5a94')[::1][::-1][::-1]); p.ball(88, 19, 7, 7, R('f8c07c fbe08a fff4c4 fffbe4')); clouds(p, 0, 22, R('b06a80 e88a78 fcc890'), 2, .57, 30)
    p.ramp(p.y >= hz, .15 + (p.y - hz) / 45 * .35 + (p.noise(16, 2, 3, 6) - .5) * .9, R('2a2f5e 3a5088 5a80a4 a89aa0 f4b484')); p.put((p.y >= hz) & (np.abs(p.x - 88 + np.sin(p.y * 1.9) * 3) < 4 + (p.y - hz) * .16) & ((p.y.astype(int)) % 2 == 0), '#fbdc9a')
    for x, w, h, c, f in ((0, 13, 17, WHITE, RED), (12, 11, 22, ORNG, BROWN), (23, 13, 15, PINK, RED), (36, 9, 11, GOLD, BROWN)): house(p, x, 30, w, h, c, f, r)
    p.rect(45, 26, 58, 30, BROWN[2]); p.tube(p.box(49, 9, 55, 27), 52, 3.4, WHITE); [p.rect(49, y, 55, y + 3, RED[3]) for y in (12, 19)]; p.rect(48, 7, 56, 9, INK); p.rect(50, 3, 54, 7, GOLD[4]); p.put(p.poly((48, 3), (52, 0), (56, 3)), RED[2])
    def boat(x, y, w, hull, sail, m=22):
        p.rect(x + w * .45, y - m, x + w * .45 + 1, y - 4, BROWN[0]); p.ramp(p.poly((x + w * .45 + 2, y - m), (x + w * .45 + 2, y - 7), (x + w * .98, y - 7)), .95 - (p.x - x) / w * .5, sail); p.ramp(p.poly((x + w * .45 - 1, y - m + 3), (x + w * .45 - 1, y - 7), (x + 1, y - 7)), .6 + (p.x - x) / w * .5, sail)
        p.ramp(p.poly((x, y - 6), (x + w, y - 6), (x + w * .86, y), (x + w * .14, y)), .8 - (p.y - y + 6) / 9, hull); p.rect(x, y - 6, x + w, y - 5, WHITE[4]); 
        for q in range(4): p.put(p.box(x + 3 + q, y + q * 2, x + w - 3 - q * 2, y + q * 2 + 1), hull[1], .7)
    boat(66, 36, 16, TEAL, WHITE, 18); boat(98, 40, 26, RED, ORNG, 28); boat(60, 47, 22, BLUE, WHITE, 24)
    # quay
    p.ramp(p.y >= 53 + (p.x > 70) * 0, .7 - (p.y - 53) / 16 + (p.noise(8, 3, 2, 8) - .5) * .5, R('4a3a48 6e5658 947a6c b89c80')); p.rect(0, 53, 128, 54, '#d8bc94'); p.put((p.y > 54) & (((p.x.astype(int) + (p.y.astype(int) // 5 % 2) * 6) % 12 == 0) | (p.y.astype(int) % 5 == 4)), '#5a4650', .5)
    for x, y in ((6, 58), (18, 62), (47, 60), (80, 61), (118, 60)): crowd(p, r, x, y, back=x in (47, 80))
    for x, y, f in ((28, 60, None), (32, 50, None), (92, 62, ORNG)): crate(p, x, y, f, 14, 10)
    for x in (66, 110): p.tube(p.box(x, 53, x + 9, 64), x + 4.5, 5, BROWN); p.rect(x, 56, x + 9, 57, GREY[1]); p.rect(x, 61, x + 9, 62, GREY[1])
    p.strokes(7); p.aged(.5)
@pic('mountain', 6, 4, 'Mountain, Not Yet Awake', 17)
def mountain(p):
    p.ramp(p.y < 64, 1 - p.y / 44, R('fbd8b0 f4b49c c48aa4 7a78ac 3e5490')); clouds(p, 4, 24, R('c890a8 f0b8a8 fce0c0'), 3, .58, 28)
    def ridge(y0, amp, sx, seed, cols, snow=None):
        n = (np.abs(p.noise(sx, 999, 4, seed)[0] - .5) * -2 + .5) * amp; y = y0 - n; m = p.y >= y[None, :]; s = np.gradient(y)[None, :] * .55 + .5; t = np.clip(s + (p.noise(5, 7, 2, seed + 1) - .5) * .7, 0, 1); p.ramp(m, t * .8 - (p.y - y0) / 120, cols)
        if snow is not None: p.ramp(m & (p.y < y[None, :] + snow + (p.noise(4, 9, 2, seed + 2) - .5) * 16), t, R('6a7ab4 a4b0d4 e4dce4 fffaf0'))
    pk = p.poly((8, 52), (30, 24), (38, 27), (54, 5), (62, 14), (70, 20), (78, 31), (96, 46), (96, 60), (0, 60)); f = p.poly((54, 5), (62, 14), (70, 20), (78, 31), (96, 46), (96, 60), (58, 60), (50, 40), (57, 26)); n = p.noise(6, 8, 3, 5)
    p.ramp(pk, .72 + (n - .5) * .7, R('4a4a80 6a64a0 a07eb0 e09c9c fcc89c')); p.ramp(f & pk, .25 + (n - .5) * .6, R('2e3468 46508c 6a64a0 a07eb0')); sn = pk & (p.y < 27 + (n - .5) * 26); p.ramp(sn, .9 + (n - .5) * .6, R('b4a4cc e8c4c8 fff0dc fffaf0')); p.ramp(sn & f, .4 + (n - .5) * .6, R('5a68a8 8a94c8 bcb4d8'))
    ridge(46, 14, 26, 7, R('2c3a5c 3e5674 5a7c88 8aa49c')); m = p.y > 48; p.ramp(m, .9 - (p.y - 48) / 26 + (p.noise(14, 2, 3, 2) - .5) * .5, R('28483c 3c6a4a 6c9a5a b4c078 f0dc98'))
    for i, (x, y, h) in enumerate([(4, 58, 15), (12, 62, 18), (22, 57, 12), (84, 59, 17), (92, 63, 19), (74, 56, 11), (64, 54, 8)]):
        for q in range(h): w = 1 + (q % 5) * .55 + q * .26; p.rect(x - w, y - h + q, x + w, y - h + q + 1, GREEN[0]); p.rect(x - w, y - h + q, x - w * .2, y - h + q + 1, GREEN[1 + (q % 5 > 2)])
    house(p, 40, 57, 14, 8, BROWN, RED, p.r, n=1); p.put(p.curve([(46, 47), (50, 40), (46, 36), (52, 30)], w=2), WHITE[4], .5); p.ball(60, 61, 8, 2.5, BLUE); p.strokes(6); p.aged(.4)
def cow(p, x, y, c=WHITE, spots=BROWN, flip=False, seed=0):
    g = np.random.default_rng(seed); X = (lambda a, b: (x + 16 - b, x + 16 - a)) if flip else (lambda a, b: (x + a, x + b)); B = lambda a, y0, b, y1, k: p.rect(*[X(a, b)[0], y - y0, X(a, b)[1], y - y1], k)
    for a in (3, 6, 10, 13): B(a, 5, a + 2, 0, c[1] if a in (6, 13) else c[2]); B(a, 1, a + 2, 0, INK)
    B(2, 11, 15, 4, c[3]); B(2, 11, 15, 10, c[4]); B(2, 5, 15, 4, c[1])
    for _ in range(3): a = int(g.integers(3, 12)); q = int(g.integers(6, 10)); B(a, q + 2, a + 3, q - 1, spots[1]); B(a, q + 2, a + 2, q + 1, spots[2])
    B(-1, 14, 4, 8, c[3]); B(-1, 10, 1, 8, PINK[3]); B(-1, 14, 4, 13, spots[1]); B(0, 12, 1, 11, INK); B(3, 15, 4, 13, GOLD[4]); B(-1, 15, 0, 14, GOLD[4]); B(15, 11, 16, 5, c[1]); B(4, 13, 5, 11, spots[2]); B(9, 5, 12, 4, PINK[3])
@pic('cows', 8, 4, 'Nine Cows, One Cloud', 18)
def cows(p):
    p.ramp(p.y < 30, .95 - p.y / 40, R('f4ecc0 c4e4d4 8ccce0 56a4d4 3a7cbc')); 
    for a in ((78, 12, 11, 7), (90, 9, 12, 8), (101, 13, 10, 6), (89, 15, 19, 4)): p.ball(*a, R('a0b4d0 dce0e4 fffaf0 ffffff'), lo=.2)
    for i, (y, c) in enumerate(((22, R('4a7a84 6a9c90 9cc09c')), (28, R('3c7048 5e944c 94bc5c')), (35, R('4a8038 74a840 a8cc58 d4e07c')))): h = y + np.sin(p.x / (19 + i * 5) + i * 2) * 4; p.ramp(p.y >= h, .8 - (p.y - h) / 40 + (p.noise(12, 3, 3, i) - .5) * .7, c)
    for x in range(-2, 128, 9): p.rect(x, 27 + math.sin(x / 9) * 1, x + 2, 34 + math.sin(x / 9), BROWN[3])
    tree(p, 14, 32, 10, 8, seed=2); tree(p, 116, 34, 9, 7, seed=3)
    for x, y in ((62, 31), (66, 30)): p.ramp(p.poly((x, y), (x + 6, y - 8), (x + 12, y)), .8 - (p.x - x) / 14, GOLD)
    p.put(p.curve([(56, 64), (70, 48), (40, 42), (58, 33)], w=5), '#dcc890', .8)
    for i, (x, y, c, s, f) in enumerate(((26, 42, WHITE, BROWN, 0), (92, 42, BROWN, WHITE, 1), (4, 47, ORNG, WHITE, 0), (70, 48, WHITE, GREY, 1), (108, 50, WHITE, BROWN, 0), (34, 55, WHITE, GREY, 1), (84, 60, ORNG, WHITE, 0), (10, 63, WHITE, BROWN, 1), (56, 62, BROWN, WHITE, 0))): p.put(p.ell(x + 8, y, 9, 1.5), GREEN[1], .6); cow(p, x, y, c, s, f, i)
    for _ in range(60): x, y = p.r.integers(0, 128), p.r.integers(44, 64); p.px(x, y, [WHITE[4], GOLD[4], RED[3]][p.r.integers(3)])
    p.strokes(5)
@pic('untitled_teal', 3, 4, 'Untitled', 19, )
def untitled(p): blank(p)
def blank(p):
    p.ramp(p.y >= 0, .72 + (p.noise(30, 30, 2, 1) - .5) * .3, R('d8d0c0 e4dccc eee8da f6f2e8'), .8); p.put((p.x.astype(int) % 4 == 0) ^ (p.y.astype(int) % 4 == 0), '#d8d0c0', .16)

# ==== oxblood gallery: things to eat, weather
def wall(p, cols, seed=1): p.ramp(p.y >= 0, .62 - (p.x / p.W) * .45 - p.y / p.H * .1 + (p.noise(16, 12, 3, seed) - .5) * .5, cols)
@pic('melon', 5, 3, 'Melon With Witnesses', 21)
def melonpic(p):
    wall(p, R('241a24 40282c 644034 8c6044')); p.ramp(p.poly((56, 0), (80, 0), (80, 34), (64, 26)), .7 - (p.x - 56) / 40 + np.sin(p.x * .7 + p.y * .1) * .25, TEAL); cloth(p, 33, WHITE)
    for a in ((12, 40, 9, 2), (31, 41, 10, 2), (50, 40, 7, 2), (68, 41, 9, 2)): p.put(p.ell(*a), WHITE[1], .7)
    vase(p, 3, 38, BLUE, 12, 20, [RED, WHITE, ORNG]); melon(p, 31, 31, 9.5); lantern(p, 45, 39); cutmelon(p, 65, 33, 9); pumpkin(p, 23, 38, 5.5)
    p.ball(42, 40, 2.8, 2.8, RED); p.ball(47, 42, 2.8, 2.8, GOLD); p.ball(54, 42, 2.8, 2.8, RED); p.put(p.line((30, 45), (42, 45)), GREY[3]); p.rect(40, 44, 46, 46, BROWN[1]); p.aged()
@pic('breakfast', 4, 3, 'Breakfast, Abandoned', 22)
def breakfast(p):
    p.ramp(p.y >= 0, .8 - p.x / 100 + (p.noise(12, 12, 2, 2) - .5) * .3, R('5a7c84 84a8a0 b8ccb4 e4e4c8')); p.rect(38, 0, 64, 22, WHITE[3]); p.ramp(p.box(40, 0, 64, 20), 1 - p.y / 26, R('fbe08a f8c890 b8dce0 7cc0dc')[::1]); p.rect(50, 0, 52, 20, WHITE[4]); p.rect(38, 20, 64, 22, WHITE[1])
    m = p.y >= 27; k = ((p.x.astype(int) // 4) + (p.y.astype(int) - 27) // 4) % 2; p.put(m, RED[3]); p.put(m & (k == 0), WHITE[4]); p.put(m & (p.x.astype(int) // 4 % 2 == 0) & ((p.y.astype(int) - 27) // 4 % 2 == 1), PINK[3]); p.ramp(p.y >= 44, .6, RED[1:4])
    cake(p, 3, 38, 16); p.ball(34, 40, 9, 3, WHITE); p.ball(34, 38.6, 5, 1.8, WHITE); p.ball(34, 38, 2, 1.6, GOLD); p.tube(p.box(23, 26, 30, 35), 26.5, 4, BLUE); p.rect(30, 28, 32, 32, BLUE[2]); p.put(p.ell(26.5, 26, 3, 1), BROWN[1]); p.put(p.curve([(26, 24), (24, 20), (28, 17), (26, 12)]), WHITE[4], .6)
    pot(p, 44, 38, 13, 15, TEAL); p.ball(24, 43, 6, 2.6, ORNG); p.rect(20, 42, 22, 43, ORNG[4]); p.rect(25, 41, 27, 43, ORNG[4]); p.rect(48, 41, 58, 46, WHITE[4]); [p.rect(49, y, 57, y + 1, GREY[2]) for y in (42, 44)]; p.aged(.4)
@pic('shelf', 6, 3, 'The Long Shelf', 23)
def shelf(p):
    p.ramp(p.y >= 0, .35 + (p.noise(9, 30, 2, 3) - .5) * .5, R('1e2c30 2c4444 3e5e58 5a7e70'))
    for y in (24, 47): p.rect(0, y - 1, 96, y + 1, BROWN[3]); p.rect(0, y - 1, 96, y, BROWN[4]); p.put(p.box(0, y + 1, 96, y + 4), INK, .5)
    x = 2
    for i, (w, h, c) in enumerate(((4, 16, RED), (3, 14, GOLD), (5, 17, BLUE), (4, 15, GREEN), (3, 18, PURP), (4, 13, ORNG))): book(p, x, 23, w, h, c); x += w
    pot(p, 28, 23, 14, 15, ORNG); lantern(p, 45, 23); 
    for i, (w, h, c) in enumerate(((5, 15, TEAL), (4, 17, RED), (4, 14, WHITE), (5, 16, BROWN))): book(p, 56 + i * 5, 23, w, h, c)
    vase(p, 79, 23, PINK, 13, 17); vase(p, 2, 46, WHITE, 13, 18); melon(p, 24, 39, 7.4)
    for i, c in enumerate((RED, GOLD, TEAL)): p.tube(p.box(35 + i * 9, 34, 42 + i * 9, 46), 38.5 + i * 9, 4, c); p.rect(35 + i * 9, 32, 42 + i * 9, 35, WHITE[3]); p.rect(36 + i * 9, 38, 41 + i * 9, 42, WHITE[4])
    p.ball(70, 40, 5.5, 6, WHITE); p.rect(67, 43, 73, 46, WHITE[2]); p.rect(67, 39, 69, 41, INK); p.rect(71, 39, 73, 41, INK); [p.px(q, 44, INK) for q in (68, 70, 72)]
    for i, (w, h, c) in enumerate(((4, 17, BLUE), (5, 14, GOLD), (4, 16, PINK))): book(p, 80 + i * 5, 46, w, h, c)
    p.aged(.5)
@pic('storm', 6, 4, 'Storm, Apologising', 24)
def storm(p):
    n = p.noise(30, 11, 5, 1); p.ramp(p.y >= 0, .2 + n * .55 + np.exp(-((p.x - 66) / 20) ** 2 - ((p.y - 24) / 15) ** 2) * .75, R('1c2236 2e3a56 4a5c74 7c8c90 c4bc98 fcecb0'), 1.1)
    for i in range(7):
        y0 = 32 + i * 5.2; w = y0 + np.sin(p.x / (9 + i * 1.6) + i * 1.9) * (2 + i * .7) + (np.abs(((p.x + i * 23) % (22 + i * 4)) / (11 + i * 2) - 1)) * -(2 + i * .5); m = p.y >= w; p.ramp(m, .62 - (p.y - w) / 13 + (p.noise(9, 2, 3, 20 + i) - .5) * .55 + .12 * np.exp(-((p.x - 66) / 22) ** 2), R('10263a 1a4454 2c6c74 58a090 a4d0b4 f4f4dc')); p.put(m & (p.y < w + 1.4) & (p.noise(6, 3, 2, 40 + i) > .45), '#fffaf0')
        if i == 2:
            p.put(p.poly((22, 36), (48, 40), (44, 49), (26, 46)), BROWN[1]); p.put(p.line((22, 36), (48, 40), w=2), BROWN[4]); p.put(p.line((33, 38), (39, 12), w=2), BROWN[0]); p.ramp(p.poly((40, 14), (38, 36), (54, 34)), .9 - (p.y - 14) / 40, WHITE); p.ramp(p.poly((37, 17), (34, 35), (24, 31)), .6, WHITE); p.put(p.poly((39, 12), (46, 9), (40, 15)), RED[3])
            person(p, 26, 42, top=GOLD, low=BLUE, hat='straw', arm='one')
    p.strokes(9); p.aged(.8)
@pic('untitled_ox', 3, 4, 'Untitled (After Lunch)', 25)
def u2(p): blank(p)

# ==== small masters: wax crayon on paper
CR = dict(r='d8453c', b='3a6ec4', g='4a9c48', y='f0c030', k='38303c', o='ec8430', p='c85a9c', v='7a4cac', n='8a5a34', s='f0b48c', t='38a0a0')
class Crayon:
    def __init__(s, p, seed): s.p = p; s.r = np.random.default_rng(seed); p.ramp(p.y >= 0, .7 + (p.noise(14, 14, 2, 1) - .5) * .4, R('ece4d0 f4eedc faf6ea'))
    def ln(s, c, *pts, w=2):
        q = [(a + s.r.normal(0, .5), b + s.r.normal(0, .5)) for a, b in pts]; m = s.p.line(*q, w=w); g = s.p.noise(2, 2, 1, 77) ; s.p.put(m, CR[c], .92); s.p.put(m & (g > .66), '#faf6ea', .35)
    def fill(s, c, m, a=.85): # scribbled hatching that misses the edges now and then
        g = (s.p.x * 1. + s.p.y * 1.0 + s.p.noise(6, 6, 2, 31) * 5) % 4; s.p.put(m & (g < 2.7), CR[c], a); s.p.put(m & (g >= 2.7), CR[c], .42)
    def ring(s, c, cx, cy, rx, ry=None, w=1.6): ry = ry or rx; m = s.p.ell(cx, cy, rx, ry) & ~s.p.ell(cx + .3, cy + .2, rx - w, ry - w); s.p.put(m, CR[c], .92)
    def sun(s, cx, cy, r):
        s.fill('y', s.p.ell(cx, cy, r)); s.ring('o', cx, cy, r)
        for i in range(12): a = i * .524; s.ln('y', (cx + math.cos(a) * (r + 2), cy + math.sin(a) * (r + 2)), (cx + math.cos(a) * (r + 6 + i % 2 * 2), cy + math.sin(a) * (r + 6 + i % 2 * 2)))
    def man(s, x, y, h, c, hair='n', skirt=False, hat=None): # y feet; big head, stick limbs
        r = h * .2; hy = y - h + r; s.fill('s', s.p.ell(x, hy, r)); s.ring('k', x, hy, r, w=1.2); s.p.px(x - 2, hy - 1, INK); s.p.px(x + 1, hy - 1, INK); s.p.put(s.p.line((x - 2, hy + 1), (x, hy + 2), (x + 2, hy + 1)), CR['r'])
        for i in range(-3, 4): s.ln(hair, (x + i * r * .3, hy - r * .8), (x + i * r * .42, hy - r - 2 + abs(i) * .6), w=1)
        t, b = hy + r, y - h * .28; m = s.p.poly((x - 1, t), (x + 1, t), (x + h * .2, b), (x - h * .2, b)) if skirt else s.p.box(x - h * .14, t, x + h * .14, b); s.fill(c, m, .95)
        s.ln('k', (x - h * .08, b), (x - h * .1, y), w=2); s.ln('k', (x + h * .08, b), (x + h * .1, y), w=2); s.ln('k', (x - 2, t + 2), (x - h * .28, t + h * .14), w=1); s.ln('k', (x + 2, t + 2), (x + h * .28, t + h * .06), w=1)
        if hat: s.fill(hat, s.p.poly((x - r, hy - r + 1), (x, hy - r - 6), (x + r, hy - r + 1)), .95)
def grass(c, y): p = c.p; c.fill('g', p.y > y + np.sin(p.x * .9) * 1.2); [c.ln('g', (x, y + 1), (x + 1, y - 3), w=1) for x in range(1, p.W, 5)]
@pic('family', 4, 3, 'My Family and the Dog (the Dog Is Big)', 31)
def family(p):
    c = Crayon(p, 1); c.fill('b', p.y < 5 + np.sin(p.x * .5)); grass(c, 42); c.sun(47, 10, 4.5); c.man(9, 43, 24, 'b', 'k'); c.man(22, 43, 22, 'r', 'o', True); c.man(33, 43, 15, 'v', 'y', hat='p')
    c.fill('n', p.ell(47, 34, 8, 5)); c.ring('k', 47, 34, 8, 5); c.fill('n', p.ell(56, 28, 4)); c.ring('k', 56, 28, 4); [c.ln('n', (x, 38), (x, 43)) for x in (41, 45, 50, 53)]; c.ln('n', (39, 32), (35, 26)); p.px(57, 27, INK); p.px(60, 28, INK); c.ln('n', (54, 25), (52, 29))
@pic('dragon', 5, 3, 'Our House With Dragon', 32)
def dragon(p):
    c = Crayon(p, 2); c.fill('b', (p.y < 6 + np.sin(p.x * .4) * 1.5)); grass(c, 42); c.sun(8, 12, 5)
    c.fill('r', p.poly((14, 24), (26, 12), (38, 24))); c.ln('k', (14, 24), (26, 12), (38, 24), (14, 24)); c.fill('y', p.box(16, 25, 36, 43), .7); c.ln('k', (16, 25), (16, 43), (36, 43), (36, 25)); c.fill('n', p.box(23, 33, 29, 43)); c.fill('b', p.box(18, 28, 22, 32)); c.fill('b', p.box(31, 28, 35, 32)); c.ln('k', (32, 17), (32, 11), (35, 11), (35, 20))
    c.fill('t', p.ell(60, 33, 9, 7)); c.ring('g', 60, 33, 9, 7); c.fill('t', p.poly((53, 30), (47, 14), (52, 13), (59, 27))); c.fill('t', p.ell(47, 14, 6, 4)); c.ring('g', 47, 14, 6, 4); p.px(47, 12, INK); p.px(48, 12, INK); c.fill('v', p.poly((58, 27), (62, 10), (74, 20), (66, 28))); c.ln('v', (62, 10), (66, 28), w=1); c.ln('t', (68, 35), (77, 40), (78, 32), w=3)
    for x in (55, 64): c.ln('t', (x, 38), (x, 43), w=3)
    for i, k in enumerate('oryor'): c.ln(k, (41, 14 + i % 2), (36 - i % 3, 4 + i * 4), w=1)
    for i in range(4): c.fill('o', p.poly((52 + i * 4, 28 - (i == 1) * 2), (54 + i * 4, 23), (56 + i * 4, 28)))
@pic('rocket', 3, 3, 'I Go to the Moon at Six', 33)
def rocket(p):
    c = Crayon(p, 3); c.fill('v', p.y >= 0, .8); 
    for x, y in ((6, 8), (14, 20), (40, 28), (8, 34), (34, 42), (22, 6)): c.ln('y', (x - 2, y), (x + 2, y), w=1); c.ln('y', (x, y - 2), (x, y + 2), w=1)
    p.put(p.ell(38, 10, 7), '#faf6ea'); c.ring('y', 38, 10, 7); c.ring('k', 36, 9, 2, w=1); c.ring('k', 40, 12, 1.6, w=1)
    p.put(p.box(19, 16, 28, 36), '#faf6ea'); c.fill('r', p.poly((18, 16), (23.5, 7), (29, 16)), .95); c.fill('b', p.ell(23.5, 22, 3.2), .95); c.ln('k', (19, 16), (19, 36), (28, 36), (28, 16), (19, 16), w=1); c.fill('r', p.poly((19, 28), (13, 37), (19, 36)), .95); c.fill('r', p.poly((28, 28), (34, 37), (28, 36)), .95)
    for x, k, h in ((20, 'o', 44), (22, 'y', 47), (24, 'o', 48), (26, 'y', 46)): c.ln(k, (x, 37), (x, h), w=2)

# ==== hall, court, history, café, back rooms
@pic('balloons', 10, 5, 'Everyone Forgot the Ropes', 41)
def balloons(p):
    r = p.r; p.ramp(p.y >= 0, 1 - p.y / 84, R('fce0a8 f8c89c dcc4bc 9cc4d4 62a8d0 3f88c0')); clouds(p, 4, 72, R('d8a8b0 f0d0c0 fff0dc fffcf4'), 1, .56, 34)
    for i, c in enumerate((R('6a86a8 86a4b8'), R('4c7a7c 6a9c84 94bc84'), R('3a6a44 5c9048 9cbc58'))): h = 64 + i * 5 + np.sin(p.x / (17 - i * 3) + i * 3) * 3; p.ramp(p.y >= h, .85 - (p.y - h) / 14 + (p.noise(7, 2, 2, i) - .5) * .5, c)
    for x in (22, 30, 37, 118, 127): house(p, x, 76, 7, 6, WHITE, RED, r, n=1, door=False)
    def bal(cx, cy, rad, c, k, who=True):
        ry = rad * 1.12; m = p.ball(cx, cy, rad, ry, c); w = np.sqrt(np.clip(1 - ((p.y + .5 - cy) / ry) ** 2, .02, 1)); u = (p.x + .5 - cx) / rad / w; s = (np.floor((np.arcsin(np.clip(u, -1, 1)) / math.pi + .5) * 7) % 2 == 0); nx = (p.x - cx) / rad; p.ramp(m & s, .85 - (nx + .6) * .4 - np.clip((p.y - cy) / ry, 0, 1) * .3, k)
        by = cy + ry; p.ramp(p.poly((cx - rad * .5, by - 2), (cx + rad * .5, by - 2), (cx + min(3, rad * .3), by + min(4, rad * .3)), (cx - min(3, rad * .3), by + min(4, rad * .3))), .4 - (p.x - cx) / 20, c); b = by + (13 if who else 6); p.put(p.line((cx - 3, by + 1), (cx - 4, b - 1)), BROWN[0]); p.put(p.line((cx + 3, by + 1), (cx + 3, b - 1)), BROWN[0])
        if who: crowd(p, r, cx - 4, b + 5, hat='none', back=False, item=None, arm='one', skirt=False)
        p.ramp(p.box(cx - 5, b, cx + 5, b + 6), .8 - (p.x - cx + 5) / 14 - (p.y.astype(int) % 2) * .15, BROWN); p.rect(cx - 5, b, cx + 5, b + 1, BROWN[4])
    bal(24, 21, 14, RED, WHITE); bal(60, 34, 10, TEAL, GOLD); bal(91, 18, 13, GOLD, BLUE); bal(133, 27, 16, PURP, ORNG); bal(109, 46, 7, PINK, WHITE); bal(44, 11, 6, BLUE, WHITE, False); bal(78, 55, 5, GREEN, GOLD, False); bal(7, 50, 6, ORNG, RED, False)
    p.strokes(5)
def fish(p, x, y, L, c, k, flip=False, tall=.55):
    g = -1 if flip else 1; h = L * tall / 2; m = p.ball(x, y, L / 2, h, c); p.ramp(p.poly((x - g * L * .42, y), (x - g * L * .72, y - h * 1.1), (x - g * L * .64, y), (x - g * L * .72, y + h * 1.1)), .6, c); p.ramp(p.poly((x - L * .15, y - h * .8), (x, y - h * 1.6), (x + L * .2, y - h * .8)), .7, k)
    for q in (-.15, .12): p.put(m & (np.abs(p.x - (x + g * q * L)) < max(.8, L * .055)), k[3])
    p.rect(x + g * L * .3 - 1, y - 2, x + g * L * .3 + 1, y, WHITE[4]); p.px(x + g * L * .3 - (0 if flip else 0), y - 1, INK)
@pic('sea', 14, 7, 'The Sea, From the Fish Side', 42)
def sea(p):
    p.ramp(p.y >= 0, 1 - p.y / 108 + (p.noise(30, 7, 3, 1) - .5) * .22, R('10264e 164a78 1e76a0 3aaabc 8edcd0'), .8)
    for x in (22, 70, 128, 186): p.put(p.poly((x, 0), (x + 16, 0), (x - 12, 100), (x - 36, 100)), '#d4f4e0', .13)
    h = 94 + np.sin(p.x / 15) * 3; p.ramp(p.y >= h, .9 - (p.y - h) / 28 + (p.noise(6, 2, 2, 5) - .5) * .4, R('8a6a60 c49a74 e8c890 fbe8b8'))
    for x, H_, c in ((6, 52, GREEN), (14, 36, GREEN), (22, 24, TEAL), (84, 28, GREEN), (92, 38, TEAL), (152, 42, TEAL), (160, 30, GREEN), (206, 58, GREEN), (214, 40, TEAL)):
        for y in range(H_): p.rect(x + math.sin(y * .22 + x) * 2.8, 99 - y, x + math.sin(y * .22 + x) * 2.8 + 4, 100 - y, c[1 + (y // 5) % 3])
    for x, y, r_, c in ((38, 97, 11, PINK), (54, 102, 8, ORNG), (122, 99, 12, RED), (138, 103, 8, PURP), (186, 100, 10, GOLD)): p.ball(x, y, r_, r_ * .85, c); [p.ball(x + math.cos(a) * r_ * .7, y - abs(math.sin(a)) * r_ * .8, r_ * .33, r_ * .33, c) for a in np.linspace(.2, 2.9, 5)]
    for a in ((48, 30, 44, ORNG, WHITE, 0), (108, 18, 24, GOLD, BLUE, 1), (170, 36, 52, RED, GOLD, 1), (96, 56, 32, PURP, GOLD, 0), (206, 14, 22, TEAL, ORNG, 0), (26, 66, 24, BLUE, GOLD, 1), (138, 70, 26, PINK, WHITE, 0), (188, 72, 26, GOLD, RED, 1), (68, 78, 20, TEAL, WHITE, 1), (124, 42, 20, GREEN, GOLD, 0), (12, 14, 18, PINK, GOLD, 0), (78, 40, 16, BLUE, WHITE, 1)): fish(p, *a[:5], flip=bool(a[5]), tall=.62)
    person(p, 100, 104, top=GREY, low=GREY, arm='one', hat='none'); p.ball(104, 90, 5, 5, GOLD); p.put(p.ell(104.4, 90, 3), BLUE[3]); p.rect(103, 89, 104, 91, INK); p.rect(106, 89, 107, 91, INK)
    for x, y in ((111, 82), (113, 75), (110, 68), (72, 24), (200, 34), (40, 58)): p.rim(p.ell(x, y, 2.4), WHITE[4], inner=True)
    p.put((p.x.astype(int) % 4 == 3) | (p.y.astype(int) % 4 == 3), '#0e2440', .1)
@pic('savannah', 12, 5, 'Savannah, Painted From Memory', 43)
def savannah(p):
    p.ramp(p.y < 50, 1 - p.y / 56, R('fff0b8 fcd088 f0a068 d87a68 a05c78')[::1]); p.ball(140, 30, 12, 12, R('fcd088 fff0b8 fffbe0')); clouds(p, 0, 26, R('c87078 e89878 fcc890'), 2, .6, 40)
    h = 40 + np.sin(p.x / 21) * 3; p.ramp(p.y >= h, .6 + (p.noise(12, 6, 2, 4) - .5) * .5, R('8a5c70 a87870 c89878')); h2 = 47 + np.sin(p.x / 31 + 2) * 1.5; p.ramp(p.y >= h2, .95 - (p.y - h2) / 44 + (p.noise(10, 2, 3, 3) - .5) * .7, R('8a5424 b87c30 dcaa48 f4d47c'))
    def acacia(x, y, s): p.put(p.line((x, y), (x + s * .1, y - s * .6), w=max(2, int(s / 12))), BROWN[0]); [p.put(p.line((x + s * .05, y - s * .4), (x + q * s * .5, y - s * .8), w=1 + (s > 24)), BROWN[0]) for q in (-1, .2, 1)]; [p.ball(x + a * s * .36, y - s * (.86 + b), s * .36, s * .11, GREEN, hi=.8) for a, b in ((-1, 0), (1, .03), (0, .1), (-.4, .04), (.5, .07))]
    acacia(28, 58, 46); acacia(168, 56, 36); acacia(100, 50, 15); acacia(118, 49, 11)
    def beast(x, y, s, body, neck, head, legs, tail=True, flip=False):
        X = lambda a: x + (s * 2 - a if flip else a); q = lambda *pts: p.poly(*[(X(a), y - b) for a, b in pts]); t = lambda m, k=0: p.ramp(m, .95 - (p.y - y + s * 2.2) / (s * 2.6) - k, body)
        for a in legs: t(q((a, s), (a + s * .2, s), (a + s * .17, 0), (a + .03 * s, 0)), .18 if a in legs[1::2] else 0)
        t(p.ell(X(s), y - s * 1.05, s * .82, s * .42)); neck(q, t, X, y, s); head(q, t, X, y, s)
    def giraffe(x, y, s, flip=False):
        beast(x, y, s, R('a0561c d08a34 ecb45c fcd894'), lambda q, t, X, y, s: t(q((s * .2, s * 1.1), (s * .6, s * 1.35), (s * .12, s * 2.75), (-s * .1, s * 2.7))), lambda q, t, X, y, s: (t(q((s * .2, s * 2.85), (s * .1, s * 2.6), (-s * .5, s * 2.45), (-s * .5, s * 2.62))), p.rect(X(-.02 * s), y - s * 3.05, X(-.02 * s) + 1, y - s * 2.8, BROWN[1]), p.px(X(-.1 * s), y - s * 2.7, INK)), [s * .3, s * .5, s * 1.3, s * 1.5], flip=flip)
        g = np.random.default_rng(int(x)); m = (np.abs(p.a - C('ecb45c')).sum(2) < 1) | (np.abs(p.a - C('fcd894')).sum(2) < 1) | (np.abs(p.a - C('d08a34')).sum(2) < 1); k = ((p.x.astype(int) // 3 + p.y.astype(int) // 3) % 2 == 0) & p.box(x - s, y - s * 2.8, x + s * 3, y - s * .7); p.put(m & k, '#a85c24')
    giraffe(52, 63, 15); giraffe(78, 57, 11, True)
    def ele(x, y, s, flip=False):
        c = R('4a4a5e 6e6e80 9494a0 bcbab8'); beast(x, y, s, c, lambda q, t, X, y, s: t(p.ell(X(s * .22), y - s * 1.3, s * .42, s * .42)), lambda q, t, X, y, s: (t(q((-s * .15, s * 1.3), (s * .12, s * 1.1), (0, s * .1), (-s * .16, s * .1))), t(p.ell(X(s * .52), y - s * 1.32, s * .3, s * .38), .3), p.rim(p.ell(X(s * .52), y - s * 1.32, s * .3, s * .38), c[0], .6, True), p.put(p.line((X(.0), y - s * 1.02), (X(-s * .35), y - s * .85), w=2), WHITE[4]), p.rect(X(s * .06), y - s * 1.42, X(s * .06) + 1, y - s * 1.36, INK)), [s * .45, s * .7, s * 1.3, s * 1.55], flip=flip)
    ele(112, 70, 17); ele(144, 62, 10)
    for i, (x, y) in enumerate(((8, 62), (20, 72), (92, 64), (182, 66), (170, 74))): # zebras, about a block long
        f = i % 2; X = lambda a, w: x + (16 - a - w if f else a)
        for a in (4, 6, 11, 13): p.rect(X(a, 1.5), y - 5, X(a, 1.5) + 1.5, y, WHITE[2])
        p.rect(X(3, 12), y - 10, X(3, 12) + 12, y - 4, WHITE[4]); p.rect(X(1, 4), y - 14, X(1, 4) + 4, y - 7, WHITE[4]); p.rect(X(-2, 5), y - 14, X(-2, 5) + 5, y - 11, WHITE[3]); p.rect(X(-2, 1), y - 13, X(-2, 1) + 1, y - 11, INK)
        k = p.box(x - 2, y - 14, x + 16, y - 1) & (p.x.astype(int) % 3 == (0 if f else 1)); w = (p.a.sum(2) > 640); p.put(k & w, INK)
    for x in range(0, 192, 5): q = 76 + int(p.r.integers(0, 4)); p.put(p.line((x, q + 4), (x - 1, q - 4)), GOLD[2]); p.put(p.line((x + 1, q + 4), (x + 4, q - 3)), GOLD[4]); p.put(p.line((x + 2, q + 4), (x + 2, q - 6)), GOLD[3])
    p.strokes(6)
@pic('soup', 4, 3, 'Soup of the Day: Yes', 44)
def soup(p):
    p.ramp(p.y >= 0, .4 + (p.noise(18, 8, 3, 1) - .5) * .9, R('1e2826 28352f 36453c 48594c')); ch = lambda m, c='#f0ead8', a=.85: p.put(m & (p.noise(2, 2, 1, 9) > .22), c, a)
    f = {'S': '111100111001111', 'O': '111101101101111', 'U': '101101101101111', 'P': '111101111100100', 'Y': '101101010010010', 'E': '111100110100111', '?': '111001011000010'}
    def word(t, x, y, k, c): [p.put(p.box(x + i * 4 * k + q % 3 * k, y + q // 3 * k, x + i * 4 * k + (q % 3 + 1) * k, y + (q // 3 + 1) * k), c) for i, l in enumerate(t) for q, b in enumerate(f[l]) if b == '1']
    word('SOUP?', 3, 3, 3, '#f8e0a0'); word('YES', 34, 24, 2, '#f4b0a0'); ch(p.ell(16, 34, 12, 9) & (p.y >= 33) & ~(p.ell(16, 33, 10, 7) & (p.y > 35))); ch(p.rim is not None and (p.ell(16, 33, 12, 3) & ~p.ell(16, 33, 10.5, 1.8))); [ch(p.curve([(x, 29), (x - 3, 26), (x + 3, 24), (x, 21)])) for x in (10, 16, 22)]
    ch(p.ell(38, 41, 5, 3) & ~p.ell(38, 41, 4, 2)); ch(p.box(46, 38, 53, 44) & ~p.box(47, 39, 52, 44)); ch(p.line((56, 36), (56, 45), w=2)); ch(p.line((60, 36), (60, 45))); ch(p.box(34, 35, 60, 36), '#a0d4c0')
@pic('night_train', 10, 3, 'Night Train With Everybody Awake', 45)
def night_train(p):
    r = p.r; p.ramp(p.y >= 0, 1 - p.y / 40, R('4a4a7e 34386c 242858 181c42')); 
    for _ in range(46): p.px(r.integers(0, 160), r.integers(0, 13), [WHITE[4], GOLD[4], BLUE[4]][r.integers(3)])
    p.ball(142, 7, 4.5, 4.5, R('d8d4bc f4ecc8 fffbe4')); h = 13 - np.abs(((p.x * .9) % 38) / 19 - 1) * 6; p.put((p.y > h) & (p.y < 40), '#161a3a')
    p.ramp(p.y >= 40, .7 - (p.y - 40) / 12, R('1c1826 34303e 544a50')); [p.rect(x, 42, x + 5, 44, BROWN[1]) for x in range(0, 160, 8)]; p.rect(0, 41, 160, 42, GREY[3])
    for i, (x, c) in enumerate(((0, RED), (54, TEAL), (108, RED))):
        w = 52; p.ramp(p.box(x, 9, x + w, 38), .8 - (p.y - 9) / 44, c); p.ramp(p.box(x - 0, 6, x + w, 10), .8 - (p.y - 6) / 6, GREY); p.rect(x, 28, x + w, 30, GOLD[3]); p.rect(x, 13, x + w, 14, GOLD[2]); 
        for k in range(4):
            wx = x + 3 + k * 12; p.rect(wx - 1, 14, wx + 11, 28, GOLD[1]); p.ramp(p.box(wx, 15, wx + 10, 27), 1 - (p.y - 15) / 18, R('d88a38 f4c058 fce890'))
            if (i * 4 + k) not in (5, 10): q = p.a.copy(); crowd(p, r, wx + 1, 34, item=None, back=False, skirt=False, arm=str(r.choice(['down', 'fold', 'one'])), hat=str(r.choice(['none', 'bun', 'flat', 'bowler', 'scarf']))); m = p.box(wx, 15, wx + 10, 27); q[m] = p.a[m]; p.a = q
        for wx in (x + 9, x + 17, x + 35, x + 43): p.ball(wx, 39, 3.6, 3.6, GREY); p.ball(wx, 39, 1.4, 1.4, GOLD)
        p.rect(x + w, 34, x + w + 2, 36, INK)
@pic('repair', 6, 4, 'Returned for Repair (Half)', 46)
def repair(p):
    r = p.r; p.ramp(p.y < 40, 1 - p.y / 48, R('f8e4b0 b8dcd0 78bcd0 4a94c4')); clouds(p, 2, 24, R('c8d4dc fffaf0'), 1, .57, 24); p.ramp(p.y >= 34 + np.sin(p.x / 15) * 3, .8 - (p.y - 34) / 50 + (p.noise(9, 3, 2, 2) - .5) * .5, GREEN)
    house(p, 10, 44, 26, 22, WHITE, RED, r); house(p, 60, 42, 20, 28, GOLD, BLUE, r); p.put(p.curve([(20, 64), (30, 52), (60, 54), (70, 42)], w=7), '#dcc48c'); tree(p, 48, 42, 8, 7, seed=4); tree(p, 88, 50, 9, 9, seed=5)
    for x, y in ((6, 60), (30, 60), (54, 62), (78, 61)): crowd(p, r, x, y, item=None)
    m = (p.x > 46 + np.sin(p.y * .4) * 1.5); g = p.a.mean(2); p.a[m] = (g[..., None] * np.array([.62, .5, .34]) + np.array([26, 18, 10]))[m] # still under brown varnish
    for x, y in ((58, 8), (74, 22), (58, 40), (84, 34)): p.put(p.box(x, y, x + 8, y + 8), C('#fffaf0'), .16)
    for a in ([(64, 0), (68, 12), (62, 20), (70, 34)], [(90, 20), (80, 30), (84, 46), (76, 64)]): p.put(p.line(*a), '#1c140c')
    for x, y in ((4, 6), (34, 30), (18, 50)): p.rect(x, y, x + 6, y + 3, '#f8f0c8'); p.rect(x, y + 2, x + 6, y + 3, '#dcd0a0')
@pic('parcel', 4, 4, 'Not Yet Unpacked', 47)
def parcel(p):
    n = p.noise(20, 20, 4, 1); p.ramp(p.y >= 0, .62 + (n - .5) * .9 - (p.x + p.y) / 400, R('7a5030 9c6c40 bc8c58 d4a874 e8c498'))
    for a in ((0, 14, 26, 0), (64, 40, 40, 64), (0, 50, 16, 64), (30, 20, 44, 34)): p.put(p.line(a[:2], a[2:]), '#8a5e38', .6); p.put(p.line((a[0], a[1] + 1), (a[2], a[3] + 1)), '#ecd0a8', .5)
    for q in (21, 22): p.rect(q, 0, q + 1, 64, RED[3 if q == 21 else 1]); p.rect(0, q + 12, 64, q + 13, RED[3 if q == 21 else 1])
    p.ball(17, 31, 5, 3.2, RED); p.ball(27, 31, 5, 3.2, RED); p.ball(22, 33, 2, 2, RED); p.rect(38, 6, 58, 20, WHITE[4]); p.rect(38, 6, 58, 8, TEAL[2]); [p.rect(40, y, 56 - y % 5, y + 1, GREY[1]) for y in (11, 14, 17)]
    for x, y, t in ((36, 44, 0), (48, 44, 1)): p.rect(x, y, x + 9, y + 11, RED[2]); p.rect(x + 1, y + 1, x + 8, y + 10, '#d4a874'); (p.put(p.poly((x + 4.5, y + 2), (x + 1.5, y + 5), (x + 7, y + 5)), RED[2]), p.rect(x + 4, y + 5, x + 5, y + 9, RED[2])) if not t else (p.put(p.poly((x + 2, y + 2), (x + 7, y + 2), (x + 5, y + 6), (x + 4, y + 6)), RED[2]), p.rect(x + 4, y + 6, x + 5, y + 8, RED[2]), p.rect(x + 3, y + 8, x + 6, y + 9, RED[2]))

# ==== mustard salon: patterns
@pic('jigsaw', 6, 4, 'Jigsaw, 1 Missing', 51)
def jigsaw(p):
    r = p.r; p.ramp(p.y < 64, 1 - p.y / 70, R('fce4a8 a8d8d0 5cb0d0 3a80b8')); clouds(p, 2, 28, R('d8e0e8 fffaf0'), 5, .55, 22); p.ramp(p.y > 36 + np.sin(p.x / 12) * 4, .8 - (p.y - 34) / 60 + (p.noise(8, 3, 2, 1) - .5) * .5, GREEN); p.ramp(p.y > 52, .8 - (p.y - 52) / 30 + (p.noise(9, 1.5, 2, 2) - .5) * .7, BLUE)
    p.tube(p.box(58, 12, 70, 46), 64, 6.6, WHITE); p.ball(64, 13, 7.5, 7, RED); p.rect(62, 38, 67, 46, BROWN[1]); p.rect(62, 22, 66, 27, BLUE[1])
    for i in range(4): a = .5 + i * math.pi / 2; q = [(64 + math.cos(a + d) * L, 14 + math.sin(a + d) * L) for d, L in ((0, 4), (.05, 19), (.32, 19), (.6, 5))]; p.put(p.poly(*q), WHITE[3]); p.put(p.line((64, 14), q[1]), BROWN[1])
    tree(p, 14, 46, 9, 8, seed=6); tree(p, 86, 44, 8, 7, seed=7); cow(p, 30, 48, WHITE, BROWN); crowd(p, r, 46, 50, item='basket', hat='straw')
    for x in range(1, 95, 7): p.put(p.line((x, 58), (x + 3, 59)), BLUE[4])
    # the cut: interlocking pieces of one block
    own = np.zeros((p.H, p.W), int); gx, gy = p.x.astype(int) // 16, p.y.astype(int) // 16; own = gy * 6 + gx
    for j in range(4):
        for i in range(5):
            s_ = 1 if r.random() < .5 else -1; x = (i + 1) * 16; y = j * 16 + 8; own[p.ell(x + s_ * 2.5, y, 3, 3)] = j * 6 + (i if s_ > 0 else i + 1)
    for j in range(3):
        for i in range(6): s_ = 1 if r.random() < .5 else -1; y = (j + 1) * 16; x = i * 16 + 8; own[p.ell(x, y + s_ * 2.5, 3, 3)] = (j if s_ > 0 else j + 1) * 6 + i
    e = np.zeros_like(own, bool); e[:, 1:] |= own[:, 1:] != own[:, :-1]; e[1:] |= own[1:] != own[:-1]; l = np.zeros_like(e); l[1:, 1:] = e[:-1, :-1]; p.put(l & ~e, '#ffffff', .3); p.put(e, '#2c2838', .62)
    m = own == 2 * 6 + 4; p.ramp(m, .45 + (p.noise(12, 2, 2, 8) - .5) * .8, BROWN); q = np.zeros_like(m); q[1:, 1:] = m[1:, 1:] & ~m[:-1, :-1]; p.put(q, INK, .7)
@pic('quilt', 5, 5, 'Grandmother, Generalised', 52)
def quilt(p):
    g = np.random.default_rng(5); cs = [RED, TEAL, GOLD, BLUE, PINK, WHITE, GREEN, ORNG]
    for j in range(5):
        for i in range(5):
            x, y = i * 16, j * 16; a, b = cs[(i * 3 + j * 2) % 8], cs[(i + j * 5 + 3) % 8]; a = a if a is not b else WHITE; u, v = p.x - x, p.y - y; B = p.box(x, y, x + 16, y + 16); t = (i + 2 * j) % 5; p.ramp(B, .62, a)
            if t == 0: m = (np.abs(u - 7.5) + np.abs(v - 7.5) < 7)
            elif t == 1: m = (u + v < 15.5)
            elif t == 2: m = ((u // 4 + v // 4) % 2 == 0)
            elif t == 3: m = (np.maximum(np.abs(u - 7.5), np.abs(v - 7.5)) % 5 < 2.5)
            else: m = (np.abs(u - 7.5) < 2.5) | (np.abs(v - 7.5) < 2.5)
            p.ramp(B & m, .66, b); p.ramp(B & m & (t == 0) & (np.abs(u - 7.5) + np.abs(v - 7.5) < 3), .9, a)
    k = np.minimum(np.minimum(p.x % 16, 15 - p.x % 16), np.minimum(p.y % 16, 15 - p.y % 16)); p.a = p.a * (1 - .28 * (k == 0) + .1 * (k == 1))[..., None]; p.put((k == 2) & ((p.x + p.y).astype(int) % 4 < 2), '#fffaf0', .5); p.strokes(12, 3, 3); p.strokes(8, 14, 14, 9)
@pic('tiles', 6, 3, 'Bathroom of a Duke', 53)
def tiles(p):
    u, v = p.x % 16 - 7.5, p.y % 16 - 7.5; odd = ((p.x // 16 + p.y // 16) % 2 == 0); r_, a = np.hypot(u, v), np.arctan2(v, u); p.ramp(p.y >= 0, .8 + (p.noise(16, 16, 2, 1) - .5) * .4, WHITE); f = lambda m, c: p.put(m, c)
    f(odd & (r_ < 3.4 + 3.2 * np.abs(np.cos(2 * a))), BLUE[2]); f(odd & (r_ < 2.0 + 2.4 * np.abs(np.cos(2 * a))), BLUE[4]); f(odd & (r_ < 2), GOLD[3])
    f(~odd & (np.abs(np.abs(u) + np.abs(v) - 7.5) < 1), BLUE[1]); f(~odd & (np.abs(u) + np.abs(v) < 5), TEAL[3]); f(~odd & (np.abs(u) + np.abs(v) < 2.6), WHITE[4]); f((np.abs(np.hypot(np.abs(u) - 8, np.abs(v) - 8) - 4) < .8), BLUE[3])
    f(np.hypot(np.abs(u) - 8, np.abs(v) - 8) < 2, GOLD[2]); k = (p.x % 16 == 15) | (p.y % 16 == 15); f(k, WHITE[0]); p.put((p.x % 16 == 0) | (p.y % 16 == 0), '#ffffff', .45)
    for x, y in ((3, 1), (0, 2)): B = p.box(x * 16, y * 16, x * 16 + 15, y * 16 + 15); p.put(B, WHITE[1], .35); p.put(p.line((x * 16 + 4, y * 16), (x * 16 + 8, y * 16 + 7), (x * 16 + 5, y * 16 + 14)), WHITE[0])
    p.strokes(4)
@pic('birches', 6, 5, 'Birches, Counting Each Other', 54)
def birches(p):
    p.ramp(p.y >= 0, .95 - p.y / 110 + (p.noise(9, 7, 3, 1) - .5) * .7, R('7a3a2c b0582c dc8c34 f4bc50 fce498')); 
    def trunk(x, w, d, s):
        g = np.random.default_rng(s); c = [mix(k, C('d89c5c'), d) for k in WHITE]; L = np.linspace(0, 1, 80); off = np.sin(L * 3 + s) * 1.6
        for y in range(0, int(80 - d * 26)): q = p.box(x + off[y], y, x + w + off[y], y + 1); p.tube(q, x + w / 2 + off[y], w * .56, c)
        for _ in range(int(16 * (1 - d))): y = int(g.integers(0, 72)); a = int(g.integers(0, max(1, w - 3))); L_ = int(g.integers(2, max(3, w // 2 + 1))); p.rect(x + a + off[y], y, x + a + L_ + off[y], y + 1, mix(INK, C('b0582c'), d)); g.random() < .4 and p.rect(x + a + off[y] + 1, y + 1, x + a + L_ + off[y], y + 2, mix(GREY[1], C('b0582c'), d))
    for i, x in enumerate((6, 21, 35, 47, 62, 76, 88)): trunk(x, 3, .62, i)
    p.ramp(p.y >= 56 + np.sin(p.x / 9) * 2, .8 - (p.y - 56) / 40 + (p.noise(6, 3, 2, 3) - .5) * .7, R('6a2c28 a0482c cc7430 ecac44'))
    for i, x in enumerate((13, 42, 70)): trunk(x, 5, .28, 10 + i)
    p.ramp(p.y >= 66 + np.sin(p.x / 13 + 2) * 2, .75 - (p.y - 66) / 40 + (p.noise(5, 3, 2, 4) - .5) * .8, R('4a2028 7c3428 b0582c dc8c34'))
    for i, x in enumerate((1, 27, 52, 82)): trunk(x, 8, 0, 20 + i)
    for _ in range(90): x, y = p.r.integers(0, 96), p.r.integers(0, 80); p.rect(x, y, x + 2, y + 1 + (x % 2), [ORNG[3], GOLD[3], RED[2], ORNG[2]][p.r.integers(4)])
    crowd(p, p.r, 63, 76, top=RED, low=GREY, hat='scarf', back=True, item=None, arm='down')
@pic('city', 10, 5, 'City of Other People', 55)
def city(p):
    r = p.r; p.ramp(p.y >= 0, .9 - p.y / 70, R('f8c898 e894a0 9a6aa0 4c4480 2a2a5e')[::1][::-1]); p.ball(136, 12, 6, 6, R('f4d8a0 fff4d0')); 
    for x in range(-4, 160, 13): h = 30 + (x * 7) % 19; p.rect(x, 80 - h - 14, x + 12, 80, '#6a5490'); [p.rect(x + 2 + (k % 3) * 3, 80 - h - 10 + (k // 3) * 5, x + 4 + (k % 3) * 3, 80 - h - 8 + (k // 3) * 5, '#f4c078') for k in range(9) if (x * k) % 5 < 2]
    xs = [0, 20, 38, 60, 78, 98, 118, 138]; ws = [20, 18, 22, 18, 20, 20, 20, 22]; hs = [56, 44, 64, 50, 38, 62, 48, 57]; cs = [RED, TEAL, GOLD, PINK, BLUE, ORNG, WHITE, GREEN]
    for x, w, h, c, i in zip(xs, ws, hs, cs, range(8)):
        t = 74 - h; p.ramp(p.box(x, t, x + w, 74), .66 - (p.x - x) / w * .3 + (p.noise(5, 2, 2, i) - .5) * .25, c); p.rect(x, t, x + w, t + 2, c[4]); p.rect(x, t + 2, x + w, t + 3, c[0]); p.rect(x + w - 1, t, x + w, 74, c[0])
        if i % 3 == 0: p.rect(x + 4, t - 8, x + 8, t, BROWN[1]); p.rect(x + 3, t - 9, x + 9, t - 7, BROWN[2])
        elif i % 3 == 1: p.tube(p.box(x + 4, t - 9, x + 13, t - 1), x + 8.5, 5, BROWN); p.put(p.poly((x + 3, t - 9), (x + 8.5, t - 14), (x + 14, t - 9)), RED[1])
        for j in range((h - 14) // 17):
            for k in range(2): # each window holds one half size person
                wx, wy = x + 1 + k * (w - 2) // 2 + (w // 2 - 10) // 2 + 1, t + 6 + j * 17; lit = r.random() < .72; p.rect(wx - 1, wy - 1, wx + 9, wy + 14, WHITE[3]); p.ramp(p.box(wx, wy, wx + 8, wy + 13), 1 - (p.y - wy) / 20, R('c87830 f0b850 fce490') if lit else BLUE[:3])
                if lit and r.random() < .75: q = p.a.copy(); crowd(p, r, wx, wy + 17, item=None, back=r.random() < .2, arm=str(r.choice(['down', 'fold', 'one'])), hat=str(r.choice(['none', 'bun', 'flat', 'none', 'scarf']))); m = p.box(wx, wy, wx + 8, wy + 13); q[m] = p.a[m]; p.a = q
                elif not lit: p.put(p.line((wx + 1, wy + 9), (wx + 6, wy + 2)), BLUE[3])
                p.rect(wx - 2, wy + 14, wx + 10, wy + 15, WHITE[1])
        dx = x + w // 2 - 4; p.rect(dx - 1, 61, dx + 9, 74, c[0]); p.rect(dx, 62, dx + 8, 74, BROWN[2] if i % 2 else TEAL[1]); p.rect(dx, 62, dx + 1, 74, BROWN[3] if i % 2 else TEAL[2]); p.rect(dx + 6, 68, dx + 7, 69, GOLD[4])
    p.ramp(p.y >= 74, .55 - (p.y - 74) / 20 + (p.noise(9, 2, 2, 5) - .5) * .4, GREY); p.rect(0, 74, 160, 75, GREY[4])
    for x in (12, 33, 72, 108, 134, 150): crowd(p, r, x, 79)
    for x in (56, 94): p.rect(x, 50, x + 2, 79, INK); p.rect(x - 1, 45, x + 3, 51, GOLD[4]); p.rect(x - 2, 43, x + 4, 45, INK)
@pic('untitled_mustard', 4, 4, 'Untitled (Please Respect It)', 56)
def u3(p): blank(p)

# ==== modern wing
@pic('white', 6, 4, 'White Cat, White Room, White Lie', 61)
def white(p):
    c = R('dcd8d0 e6e2da efece4 f7f4ed fffefa'); p.ramp(p.y >= 0, .72 + (p.noise(9, 3, 2, 1) - .5) * .25, c); p.ramp(p.y >= 47, .45 + (p.noise(12, 2, 2, 3) - .5) * .3, c)
    def thing(m, t=.95): sh = np.roll(np.roll(m, 1, 0), 1, 1) & ~m; p.put(sh, '#cfcac2'); p.ramp(m, t + (p.noise(5, 5, 2, 2) - .5) * .2, c); hi = m & ~np.roll(np.roll(m, 1, 0), 1, 1); p.put(hi, '#fffffe')
    thing(p.box(8, 14, 24, 47)); thing(p.box(11, 18, 21, 30)); thing(p.box(11, 33, 21, 44)); p.px(21, 32, '#b8b2a8') # a door
    thing(p.box(66, 8, 86, 26)); thing(p.box(68, 10, 75, 24)); thing(p.box(77, 10, 84, 24)) # a window
    for x in (33, 53): thing(p.box(x, 40, x + 3, 54))
    thing(p.box(30, 36, 59, 40)); thing(p.box(36, 24, 46, 36)); thing(p.ell(41, 23, 7, 3)) # table and pot
    thing(p.ell(72, 50, 9, 6)); thing(p.ell(63, 44, 5, 4.6)); thing(p.poly((59, 42), (59, 36), (63, 40))); thing(p.poly((64, 40), (67, 36), (67, 42))); thing(p.curve([(80, 52), (92, 54), (88, 40)], w=2)); p.px(61, 44, '#a8a298'); p.px(64, 44, '#a8a298'); p.px(62, 46, '#d8c4be')
@pic('sunset_bands', 5, 5, 'Sunset, Rounded Down', 62)
def bands(p):
    y = 0
    for h, c in ((16, '#2e3a78'), (11, '#5c4c94'), (9, '#a45c98'), (8, '#dc6c7c'), (7, '#f08c5c'), (6, '#f8b454'), (7, '#fcdc84'), (16, '#1f7a7c')): p.rect(0, y, 80, y + h, c); y += h
    p.rect(48, 48, 64, 64, '#fff0c0'); p.rect(48, 64, 64, 80, '#3aa79a'); p.strokes(5, 20, 1.5); p.strokes(4, 3, 3, 7)
@pic('argument', 8, 5, 'Argument Between Squares', 63)
def argument(p):
    p.ramp(p.y >= 0, .8 + (p.noise(20, 20, 2, 1) - .5) * .3, WHITE[1:]); g = np.random.default_rng(21); f = [RED[2], BLUE[2], GOLD[3], INK, TEAL[2], ORNG[3], PINK[3], WHITE[4]]
    G = ['..R.B..K', '.RRYB.T.', 'K.RTTO.B', '.YK.OOPB', 'Y..B.P.R']; key = dict(R=0, B=1, Y=2, K=3, T=4, O=5, P=6)
    for j, l in enumerate(G):
        for i, c in enumerate(l):
            if c != '.':
                x, y = i * 16, j * 16; p.rect(x, y, x + 16, y + 16, f[key[c]]); t = (i * 5 + j * 3) % 6
                if t == 0: p.put(p.ell(x + 8, y + 8, 5), f[7])
                elif t == 1: p.put(p.poly((x, y), (x + 15, y), (x, y + 15)), f[(key[c] + 3) % 7])
                elif t == 2: p.rect(x + 5, y + 5, x + 11, y + 11, f[(key[c] + 2) % 7])
                elif t == 3: [p.rect(x, y + q, x + 16, y + q + 2, f[7]) for q in (3, 8, 13)]
    p.put(p.ell(24, 60, 13) & ~p.ell(24, 60, 10.5), INK); p.put(p.line((4, 76), (124, 12), w=2), INK); p.put(p.line((60, 0), (100, 79), w=1), INK); p.put(p.curve([(70, 78), (84, 20), (126, 70)], w=2), RED[2]); p.strokes(6, 5, 5)
@pic('stairs', 6, 5, 'Stairs for Nobody', 64)
def stairs(p):
    c = [(R('ffe6b0 f8c468'), R('d8744c c05840'), R('54305c 3c2450')), (R('c8f0dc 8cd4c4'), R('3a9c9c 2c8088'), R('1c4460 163450'))]; u, v = p.x + 0., p.y + 0.
    for j in range(-1, 8):
        for i in range(-1, 7):
            x, y = i * 16 + (j % 2) * 8, j * 12 - 6; k = c[(i + (j // 2) * 2 + (j % 3 == 0)) % 5 == 0]; t, l, r_ = k; q = p.B > .7
            for m, w in ((p.poly((x + 8, y), (x + 16, y + 4), (x + 8, y + 8), (x, y + 4)), t), (p.poly((x, y + 4), (x + 7, y + 8), (x + 7, y + 16), (x, y + 12)), l), (p.poly((x + 8, y + 8), (x + 15, y + 4), (x + 15, y + 12), (x + 8, y + 16)), r_)): p.put(m, w[0]); p.put(m & ((p.y - y) > 9 if w is not t else (p.y - y) > 4) & (p.B > .5), w[1])
    person(p, 44, 34, top=RED, low=INK * np.ones((5, 1)), back=True); person(p, 20, 70, top=GOLD, low=BLUE); p.strokes(4)
@pic('buttons', 6, 4, 'Rain of Buttons', 65)
def buttons(p):
    p.ramp(p.y >= 0, .75 - p.y / 200, R('1a3450 24486a 2e5c80')); cs = [RED, GOLD, TEAL, PINK, WHITE, ORNG, PURP, BLUE]
    for j in range(4):
        for i in range(6): 
            if (i, j) in ((4, 2),): continue
            x, y = i * 16 + 8, j * 16 + 8; c = cs[(i * 3 + j * 5 + (i * j) // 3) % 8]; p.put(p.ell(x + 1, y + 1.4, 7), '#122840'); p.ball(x, y, 7, 7, c, lo=.35); p.rim(p.ell(x, y, 4.8), c[1], .8, True); n = 2 if (i + j) % 3 else 4; [p.rect(x + a, y + b, x + a + 1.5, y + b + 1.5, c[0]) for a, b in ((-2, -2), (1, 1), (1, -2), (-2, 1))[:n]]
@pic('sneeze', 14, 7, 'Somebody Sneezed', 66)
def sneeze(p):
    p.ramp(p.y >= 0, .8 + (p.noise(24, 24, 2, 1) - .5) * .4, R('dcd4c0 ece4d0 f6f0e0')); r = p.r; cs = ['#1c1826', '#d8503a', '#2f62a8', '#e8b844', '#3aa79a', '#ec9a9c', '#1c1826', '#fffaf0', '#744690']
    for k in range(210):
        x, y = r.integers(0, 224), r.integers(0, 112); a = r.random() * 6.3; L = r.integers(12, 70); c = cs[r.integers(len(cs))]; w = int(r.choice([1, 1, 2, 2, 3, 5])); q = [(x, y), (x + math.cos(a) * L * .5 + r.normal(0, 13), y + math.sin(a) * L * .5 + r.normal(0, 13)), (x + math.cos(a + .6) * L, y + math.sin(a + .6) * L * .7)]; p.put(p.curve(q, w), c)
    for k in range(95):
        x, y, s, c = r.integers(0, 224), r.integers(0, 112), r.choice([1, 1.5, 2, 3, 4.5, 6, 8]), cs[r.integers(len(cs))]; m = p.ell(x, y, s, s * .9); p.put(m, c)
        if s > 2.5: p.rect(x, y, x + 1, y + s * r.integers(1, 4), c); p.px(x - 1, y - 1, '#ffffff')
@pic('face', 6, 6, 'Portrait, Seen by a Potato', 67)
def face(p):
    g = ['bbbbbbbbbbbb', 'bbbhhhhhhbbb', 'bbhhHHhhhhbb', 'bbhHsssshhbb', 'bbhssSSsshbb', 'bbSkwSswksbb', 'bbSssSTsstbb', 'bbSsRTTrstbb', 'bbbSrrrrtbbb', 'bbbbSSttbbbb', 'bbyYYttyyybb', 'byYYYyyyyyyb']
    k = dict(b='#2f8c8c', h='#5a2c4c', H='#8c4468', s='#f0b48c', S='#fcd4a8', T='#e09470', t='#c87860', k='#241c34', w='#fff6e4', R='#ec7c74', r='#c83c44', y='#e0a030', Y='#f8cc5c')
    for j, l in enumerate(g):
        for i, c in enumerate(l): p.rect(i * 8, j * 8, i * 8 + 8, j * 8 + 8, C(k[c]) + ((i * 7 + j * 13) % 5 - 2) * 3.5)
@pic('untitled_modern', 3, 4, 'Untitled No. 7 (No. 1 to 6 Are Better)', 68)
def u4(p): blank(p)

# ==== the wall painting of the hall, seen from far below: few, large shapes
@pic('night_swim', 16, 5, 'It Was Here First', 71)
def night_swim(p):
    r = p.r; hz = 44; p.ramp(p.y < hz, p.y / 60, R('1a2450 24346c 34508c 5478a8 88a4b8'), .6)
    for _ in range(70): x, y = r.integers(0, 256), r.integers(0, 32); s_ = 1 + (r.random() < .25); p.rect(x, y, x + s_, y + s_, WHITE[4] if r.random() < .6 else GOLD[4])
    p.put(p.ell(186, 23, 21), '#40609c', .7); p.ball(186, 23, 17, 17, R('d8c890 f0e0a8 fcf0c8 fffbe4'), lo=.45); p.put(p.ell(180, 18, 3.4) | p.ell(192, 28, 4.6) | p.ell(191, 15, 2), '#dcc890')
    p.ramp(p.y >= hz, .12 + (p.y - hz) / 60 + (p.noise(26, 2.4, 3, 3) - .5) * .7, R('101c44 183468 24568c 3a84a8 74b8c0'), .7)
    p.put((p.y >= hz) & (np.abs(p.x - 186 + np.sin(p.y * 1.3) * 5) < 7 + (p.y - hz) * .35) & (p.y.astype(int) % 3 != 0), '#fcecb0')
    p.ramp((p.y < hz) & (p.y > hz - 9 - np.sin(p.x / 23) * 4) & (p.x < 86), .3, R('141c3c 1c2a50'))
    for i, (x, h) in enumerate(((3, 17), (15, 23), (27, 15), (38, 20), (50, 14), (62, 18), (73, 12))): c = [ORNG, PINK, TEAL, GOLD, WHITE, RED, TEAL][i]; p.rect(x, hz - h, x + 11, hz + 1, mix(c[1], INK, .25)); p.put(p.poly((x - 1, hz - h), (x + 5.5, hz - h - 7), (x + 12, hz - h)), mix(RED[1], INK, .3)); [p.rect(x + 2 + q % 2 * 5, hz - h + 3 + q // 2 * 6, x + 4 + q % 2 * 5, hz - h + 6 + q // 2 * 6, GOLD[4]) for q in range(2 * max(1, h // 7)) if (q + i) % 3]
    w = R('0c1430 162450 24407c 3c6ca0') # the tail, as large as a ship
    p.ramp(p.poly((116, 58), (122, 34), (118, 22), (128, 22), (130, 36), (140, 60)), .75 - (p.x - 114) / 40, w); p.ramp(p.poly((123, 27), (108, 21), (92, 6), (110, 7), (124, 15), (138, 5), (157, 3), (143, 19), (127, 27)), .85 - (p.x - 92) / 90 - (p.y - 3) / 60, w); p.put(p.line((93, 6), (110, 8), (124, 16), (138, 6), (156, 4)), '#7cacc4')
    for q in range(5): p.put(p.ell(127, 60 + q, 22 - q * 2, 2.4) & ~p.ell(127, 59 + q, 20 - q * 2, 1.8), '#cfe8e4', .8)
    def boat(x, y, s_): p.put(p.poly((x, y - 4 * s_), (x + 16 * s_, y - 4 * s_), (x + 13 * s_, y), (x + 3 * s_, y)), BROWN[1]); p.rect(x, y - 4 * s_, x + 16 * s_, y - 4 * s_ + 1, BROWN[3]); p.rect(x + 7 * s_, y - 13 * s_, x + 7 * s_ + 1, y - 4 * s_, BROWN[2]); p.put(p.ell(x + 7 * s_, y - 12 * s_, 5), GOLD[3], .35); p.ball(x + 7 * s_, y - 12 * s_, 2.4, 2.4, R('f0b040 fce490 fffbe4')); p.put(p.box(x + 3, y + 1, x + 14, y + 6) & (p.y.astype(int) % 2 == 0), GOLD[3], .6)
    boat(44, 68, 1.5); boat(80, 58, 1); boat(212, 70, 1.6); boat(158, 74, 1.2); boat(12, 60, 1); p.strokes(5)

def main():
    a = sys.argv[1:]
    if a and a[0] == 'sheet':
        names = a[2:] or list(PICS); k = 5 if a[2:] else 3; ims = [(n, render(n)) for n in names]; W = 1500; x = y = rowh = 0; pos = []
        for n, i in ims:
            w, h = i.width * k, i.height * k + 16
            if x and x + w > W: x = 0; y += rowh + 6; rowh = 0
            pos.append((x, y, n, i)); x += w + 8; rowh = max(rowh, h)
        W = max(q[0] + q[3].width * k for q in pos); s = Image.new('RGB', (W, y + rowh), '#e8e2d4'); d = ImageDraw.Draw(s)
        for x, y, n, i in pos: s.paste(i.resize((i.width * k, i.height * k), Image.NEAREST), (x, y)); d.text((x, y + i.height * k + 2), '%s  "%s" %dx%d' % (n, PICS[n][2], *PICS[n][:2]), fill='#2b2440')
        s.save(a[1]); return
    os.makedirs(OUT, exist_ok=True)
    for n in a or PICS: render(n).save('%s/%s.png' % (OUT, n))
def render(n): w, h, _, seed, f = PICS[n]; p = Pic(w, h, seed); f(p); return p.weave().image()
if __name__ == '__main__': main()
