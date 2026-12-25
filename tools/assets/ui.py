#!/usr/bin/env python3
"""Draws every interface sprite of the mod: paper, pencil lines, tape, paint and icons. All original, all procedural.

One sheet per GUI scale (textures/gui/ui_<scale>.png), so a sprite is never resampled at scales 1, 2, 3, 4 and 6; the same positions in GUI
pixels go into com.paintedprophunt.client.UiArt. Coordinates below are GUI pixels.
Usage: python3 tools/assets/ui.py [contact.png]            needs: pycairo, numpy, Pillow (and ui_font.py's needs)
"""
import cairo, math, os, sys, random
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ui_font import corner, ROOT

SCALES = (1, 2, 3, 4, 6)
INK, INK2 = '#35293F', '#7A6C80'
WHITE, CREAM, KRAFT, SUN, LEAF, SKY, RED, VIOLET, PINK, WOOD, GREY, ROSE = '#FFFFFF', '#FFF6E2', '#D9B27C', '#FFBE1A', '#35A853', '#1F8FE0', '#EA4630', '#8B5CD9', '#FF8FA8', '#E39A45', '#C9BECB', '#F7C6B4'

def rgb(h, a=1): return (int(h[1:3], 16) / 255, int(h[3:5], 16) / 255, int(h[5:7], 16) / 255, a)

def noise(w, h, cell, seed, octaves=3):
    """Seamless value noise, 0..1."""
    rng = np.random.default_rng(seed); out = np.zeros((h, w), np.float32); amp = 1; tot = 0
    for _ in range(octaves):
        gw, gh = max(1, round(w / cell)), max(1, round(h / cell)); g = rng.random((gh, gw), np.float32)
        x = np.arange(w) * gw / w; y = np.arange(h) * gh / h; x0 = x.astype(int); y0 = y.astype(int); fx = x - x0; fy = (y - y0)[:, None]; fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy)
        x1 = (x0 + 1) % gw; y1 = (y0 + 1) % gh
        out += amp * ((g[y0][:, x0] * (1 - fx) + g[y0][:, x1] * fx) * (1 - fy) + (g[y1][:, x0] * (1 - fx) + g[y1][:, x1] * fx) * fy); tot += amp; amp *= .5; cell = max(1, cell / 2)
    return out / tot

class Pic:
    """A sprite at one scale. Paint goes under, pencil lines go on top with their own grain."""
    def __init__(p, w, h, s, seed):
        p.w, p.h, p.s, p.seed = w, h, s, seed; p.rng = random.Random(seed)
        p.layers = [cairo.ImageSurface(cairo.FORMAT_ARGB32, w * s, h * s) for _ in range(2)]
        p.ctx = []
        for l in p.layers:
            c = cairo.Context(l); c.scale(s, s); c.set_line_cap(cairo.LINE_CAP_ROUND); c.set_line_join(cairo.LINE_JOIN_ROUND); c.set_antialias(cairo.ANTIALIAS_BEST); p.ctx.append(c)
    def path(p, c, pts, closed=False, r=0):
        q = corner([(x[0], x[1], x[2] if len(x) > 2 else r) for x in pts], closed)
        c.move_to(*q[0]); [c.line_to(*a) for a in q[1:]]
        if closed: c.close_path()
    def fill(p, pts, col, r=0, a=1): c = p.ctx[0]; p.path(c, pts, True, r); c.set_source_rgba(*rgb(col, a)); c.fill()
    def line(p, pts, col=INK, w=1.1, r=0, closed=False, a=1, layer=1): c = p.ctx[layer]; p.path(c, pts, closed, r); c.set_line_width(w); c.set_source_rgba(*rgb(col, a)); c.stroke()
    def both(p, pts, col, r=0, w=1.1): p.fill(pts, col, r); p.line(pts, INK, w, r, True)
    def disc(p, x, y, r, col=None, w=1.1, ry=None, ink=INK, a0=0, a1=2 * math.pi):
        for k in (0, 1):
            if k == 0 and not col or k == 1 and not w: continue
            c = p.ctx[k]; c.save(); c.translate(x, y); c.scale(1, (ry or r) / r); c.new_path(); c.arc(0, 0, r, a0, a1); c.restore()
            if k == 0: c.set_source_rgba(*rgb(col)); c.fill()
            else: c.set_line_width(w); c.set_source_rgba(*rgb(ink)); c.stroke()
    def pencil(p, a, b, w=1.0, wob=.35, col=INK, over=0, layer=1):
        """A drawn straight line: two passes that part a little. Ends keep their place, so it tiles."""
        if p.s == 1: wob = 0
        n = 16; L = math.hypot(b[0] - a[0], b[1] - a[1]); dx, dy = (b[0] - a[0]) / L, (b[1] - a[1]) / L
        for k, (lw, al) in enumerate(((w, 1), (w * .55, .45))):
            if k and p.s == 1: break
            f = [p.rng.uniform(-1, 1) for _ in range(3)]
            c = p.ctx[layer]; c.set_line_width(lw); c.set_source_rgba(*rgb(col, al))
            for i in range(n + 1):
                t = i / n; o = wob * sum(f[j] * math.sin(math.pi * (j + 1) * t) for j in range(3)) / 1.6 + (k * .45 * math.sin(math.pi * t))
                q = (a[0] + dx * (L * t) - dy * o, a[1] + dy * (L * t) + dx * o); (c.line_to if i else c.move_to)(*q)
            c.stroke()
    @staticmethod
    def arr(s): return np.ndarray((s.get_height(), s.get_width(), 4), np.uint8, s.get_data())
    def done(p, grain=.42):
        for s in p.layers: s.flush()
        under, over = (p.arr(l).astype(np.float32) / 255 for l in p.layers)
        if p.s > 1 and grain:
            H, W = over.shape[:2]; over = over * (1 - grain * np.clip(noise(W, H, .7 * p.s, p.seed + 5, 2) * 2.4 - .95, 0, 1))[..., None]
        o = over + under * (1 - over[..., 3:]); a = o[..., 3:]
        col = np.where(a > 0, o[..., :3] / np.maximum(a, 1e-6), 0)
        return np.concatenate([col[..., ::-1], a], 2)          # straight RGBA, 0..1

SPR = {}                                                       # name -> (w, h, border l t r b, draw)
def sprite(name, w, h, border=(0, 0, 0, 0)):
    def deco(f): SPR[name] = (w, h, border, f); return f
    return deco

# ---- paper -------------------------------------------------------------------------------------------------------------------------------
def sheet_edge(p, inset, r, seed, amp):
    """Outline of a hand-cut sheet: nearly straight, corners slightly off square."""
    rng = random.Random(seed); w, h = p.w, p.h; pts = []
    if p.s == 1: amp = 0
    def side(a, b, n):
        f = [rng.uniform(-1, 1) for _ in range(3)]
        for i in range(n):
            t = i / n; o = amp * sum(f[j] * math.sin(math.pi * (j + 1) * t) for j in range(3)) / 2
            pts.append((a[0] + (b[0] - a[0]) * t + (o if a[0] == b[0] else 0), a[1] + (b[1] - a[1]) * t + (o if a[1] == b[1] else 0)))
    i = inset
    side((i + r, i), (w - i - r, i), 24); pts.append((w - i - r, i)); side((w - i, i + r), (w - i, h - i - r), 24); pts.append((w - i, h - i - r))
    side((w - i - r, h - i), (i + r, h - i), 24); pts.append((i + r, h - i)); side((i, h - i - r), (i, i + r), 24); pts.append((i, i + r))
    return pts
def grain(p, img, strength=1.0):
    """Paper tooth and a few fibres, seamless over the 64 px middle of the sprite."""
    s = p.s; n = 64 * s
    g = (noise(n, n, 22 * s, 3, 2) - .5) * .05 + (noise(n, n, 1.6 * max(s, 1), 4, 2) - .5) * (.075 if s > 1 else .03)
    f = cairo.ImageSurface(cairo.FORMAT_A8, n, n); c = cairo.Context(f); c.scale(s, s); rng = random.Random(9); c.set_line_width(.45)
    for _ in range(26):
        x, y, a, l = rng.uniform(0, 64), rng.uniform(0, 64), rng.uniform(0, 6.3), rng.uniform(1.5, 4)
        for ox in (-64, 0, 64):
            for oy in (-64, 0, 64): c.move_to(x + ox, y + oy); c.rel_curve_to(l * math.cos(a) / 2, l * math.sin(a) / 2, l * math.cos(a + .6) / 2, l * math.sin(a + .6) / 2, l * math.cos(a + .3), l * math.sin(a + .3))
        c.set_source_rgba(0, 0, 0, rng.uniform(.04, .13)); c.stroke()
    f.flush(); fib = np.ndarray((n, f.get_stride()), np.uint8, f.get_data())[:, :n] / 255
    b = (img.shape[0] - n) // 2; k = np.roll(np.tile(g - fib * (1 if s > 1 else .4), (2, 2)), (b, b), (0, 1))[:img.shape[0], :img.shape[1]]
    img[..., :3] = np.clip(img[..., :3] * (1 + k * strength)[..., None], 0, 1); return img
@sprite('PAPER', 80, 80, (8, 8, 8, 8))                         # drawn tinted; no line
def _(p): p.fill(sheet_edge(p, .5 if p.s > 1 else 0, 1.6, 1, .3), WHITE); return grain(p, p.done())
@sprite('SHADOW', 40, 40, (12, 12, 12, 12))
def _(p):
    s = p.s; H = 40 * s; y, x = np.mgrid[0:H, 0:H]; x = (x + .5) / s; y = (y + .5) / s
    d = lambda v: np.clip((np.minimum(v, 40 - v) - 1) / 8, 0, 1); a = d(x) * d(y); a = a * a * (3 - 2 * a) * .42
    return np.dstack([np.full((H, H), v) for v in rgb('#241A30')[:3]] + [a])
def frame(p, i, over, w=1.0):
    W, H = p.w, p.h
    p.pencil((i - over, i), (W - i + over, i), w); p.pencil((W - i, i - over), (W - i, H - i + over), w); p.pencil((W - i + over, H - i), (i - over, H - i), w); p.pencil((i, H - i + over), (i, i - over), w)
@sprite('LINE', 80, 80, (8, 8, 8, 8))                          # pencil frame inside a sheet, lines cross at the corners
def _(p): frame(p, 3.5, 2.0); return p.done()
@sprite('BOX', 56, 24, (5, 5, 5, 5))                           # pencil frame of a control
def _(p): frame(p, 1.5, .9, 1.0); return p.done(.3)
@sprite('DASH', 48, 24, (4, 4, 4, 4))                          # frame of something that is not available
def _(p):
    for c in p.ctx[1:]: c.set_dash([2.5, 2.5], 1.2)
    for a, b in (((1.5, 1.5), (46.5, 1.5)), ((46.5, 1.5), (46.5, 22.5)), ((46.5, 22.5), (1.5, 22.5)), ((1.5, 22.5), (1.5, 1.5))): p.line([a, b], INK2, 1)
    return p.done(0)
@sprite('RULE', 64, 4, (2, 0, 2, 0))
def _(p): p.pencil((1.5, 1.5), (62.5, 1.5), 1, .3, INK2); return p.done()
@sprite('FOCUS', 56, 24, (6, 6, 6, 6))                         # keyboard focus
def _(p): p.line([(1.5, 1.5), (54.5, 1.5), (54.5, 22.5), (1.5, 22.5)], SKY, 2, 3, True); return p.done(0)
def tape(p, zig):
    w, h = p.w, p.h; pts = []
    for i in range(zig + 1): pts.append((.4 if i % 2 else 2.6, h * i / zig))
    for i in range(zig, -1, -1): pts.append((w - (.4 if i % 2 else 2.6), h * i / zig))
    p.fill(pts, WHITE, 0, .86); im = p.done()
    s = p.s; H, W = im.shape[:2]; n = noise(W, H, 3 * s, 21, 2)[..., None] if s > 1 else .5
    im[..., :3] *= .97 + .05 * n; im[..., 3:] *= .93 + .12 * n * (im[..., 3:] < 2)
    im[: max(1, s // 2), :, :3] *= .93; im[-max(1, s // 2):, :, :3] *= .88; return np.clip(im, 0, 1)
@sprite('TAPE', 48, 12, (5, 0, 5, 0))
def _(p): return tape(p, 6)
@sprite('BANNER', 64, 26, (6, 0, 6, 0))                        # wide tape for announcements
def _(p): im = tape(p, 10); im[..., 3] = np.where(im[..., 3] > .5, np.maximum(im[..., 3], .97), im[..., 3]); return im
# ---- paint -------------------------------------------------------------------------------------------------------------------------------
def brush(p, y0, y1, x0, x1, seed, ragged, dry):
    """A stroke from left to right: bristle streaks, a fairly clean start and an end that runs dry."""
    s = p.s; H, W = p.h * s, p.w * s; rng = np.random.default_rng(seed); y, x = np.mgrid[0:H, 0:W]; x = (x + .5) / s; y = (y + .5) / s
    rows = int((y1 - y0) * 2) + 2; k = np.clip(((y - y0) * 2).astype(int), 0, rows - 1); ft = np.clip((y - y0) * 2 - k, 0, 1)
    def per(v): v = np.append(v, v[-1]); return v[k] * (1 - ft) + v[np.minimum(k + 1, rows)] * ft
    smooth = lambda v, m: np.convolve(np.pad(v, m, 'edge'), np.ones(2 * m + 1) / (2 * m + 1), 'valid')
    end = per(x1 - ragged * smooth(rng.random(rows), 1) ** 1.3 * 1.5); start = per(x0 + 1.3 * smooth(rng.random(rows), 1))
    e = .5 / s + .25
    a = np.clip((x - start) / e, 0, 1) * np.clip((end - x) / (e * 1.6), 0, 1) * np.clip((y - y0 - .25) / e, 0, 1) * np.clip((y1 - .25 - y) / e, 0, 1)
    gap = per((rng.random(rows) < .33) * rng.uniform(.4, 1, rows)); a *= 1 - gap * np.clip((x - (x1 - ragged * dry)) / (ragged * .8), 0, 1)
    v = 1 + (per(smooth(rng.random(rows), 1)) - .5) * .20 - .05 * np.clip((y - y1 + 2) / 2, 0, 1)
    return np.dstack([np.clip(np.full((H, W), 1.) * v, 0, 1)] * 3 + [a])
@sprite('PAINT', 96, 24, (6, 4, 26, 4))                        # the unfinished fill of buttons, tinted
def _(p): return brush(p, .6, 23.4, .5, 95, 11, 11, 1.7)
@sprite('PAINT_FULL', 64, 24, (5, 4, 5, 4))                    # the same surface painted to the edge
def _(p): return brush(p, .6, 23.4, .3, 63.8, 12, 1.4, 1)
@sprite('STROKE', 128, 14, (12, 0, 40, 0))                     # underline and progress
def _(p): return brush(p, 1.5, 12.5, 1, 127, 13, 22, 1.8)
@sprite('SPLAT', 80, 80)
def _(p):
    rng = random.Random(41); c = p.ctx[0]; c.set_source_rgba(1, 1, 1, 1); n = 22; pts = []
    for i in range(n): a = 2 * math.pi * i / n; r = 27 + (8 if i % 2 else -1.5) * rng.uniform(.35, 1.25); pts.append((40 + r * math.cos(a), 40 + r * math.sin(a), 5))
    p.fill(pts, WHITE, 5)
    for _ in range(17): a, r, q = rng.uniform(0, 6.3), rng.uniform(33, 38), rng.uniform(.7, 2.2); c.arc(40 + r * math.cos(a), 40 + r * math.sin(a), q, 0, 6.3); c.fill()
    im = p.done(); s = p.s; im[..., :3] *= (.90 + .14 * noise(80 * s, 80 * s, 9 * s, 7, 3))[..., None]; return np.clip(im, 0, 1)
@sprite('SWATCH', 12, 12, (3, 3, 3, 3))
def _(p): p.fill([(1, 1), (11, 1), (11, 11), (1, 11)], WHITE, 1); p.line([(1, 1), (11, 1), (11, 11), (1, 11)], INK, 1, 1, True, .55); return p.done(0)
# ---- controls ----------------------------------------------------------------------------------------------------------------------------
@sprite('KNOB', 13, 13)
def _(p): p.disc(6.5, 6.5, 5, WHITE, 1.1); p.line([(4.7, 5), (4.7, 8)], INK2, .8); p.line([(6.5, 4.6), (6.5, 8.4)], INK2, .8); p.line([(8.3, 5), (8.3, 8)], INK2, .8); return p.done(.2)
@sprite('KEY', 16, 14, (5, 4, 5, 6))
def _(p): p.fill([(.5, .5), (15.5, .5), (15.5, 13.5), (.5, 13.5)], INK, 3); p.fill([(1.5, 1.5), (14.5, 1.5), (14.5, 10.7), (1.5, 10.7)], WHITE, 2); return p.done()
@sprite('THUMB', 6, 24, (2, 5, 2, 5))
def _(p): p.both([(.8, .8), (5.2, .8), (5.2, 23.2), (.8, 23.2)], KRAFT, 2, 1); return p.done(.2)
# ---- HUD ---------------------------------------------------------------------------------------------------------------------------------
@sprite('CROSS', 17, 17)                                       # neutral on every background: light core, dark rim
def _(p):
    L = [[(8.5, 1.5), (8.5, 4.5)], [(8.5, 12.5), (8.5, 15.5)], [(1.5, 8.5), (4.5, 8.5)], [(12.5, 8.5), (15.5, 8.5)]]
    for l in L: p.line(l, INK, 2.6, a=.75, layer=0)
    for l in L: p.line(l, WHITE, 1)
    p.disc(8.5, 8.5, 1.5, INK, 0); p.disc(8.5, 8.5, .45, None, .9, ink=WHITE); return p.done(0)
@sprite('RING_BACK', 32, 32)
def _(p): p.disc(16, 16, 12, None, 5.4, ink=INK); im = p.done(0); im[..., 3] *= .6; return im
@sprite('RING', 32, 32)                                        # drawn as a wedge, tinted
def _(p): p.disc(16, 16, 12, None, 3.4, ink=WHITE); im = p.done(0); s = p.s; im[..., :3] *= (.9 + .12 * noise(32 * s, 32 * s, 2.2 * s, 6, 2))[..., None]; return np.clip(im, 0, 1)
@sprite('TURNTABLE', 72, 20)
def _(p):
    p.disc(36, 11.5, 33, KRAFT, 1.1, 7); p.disc(36, 8.6, 33, CREAM, 1.1, 7); c = p.ctx[1]
    for i in range(7): x = 41 + i * 3.4; p.line([(x, 13.6 - i * .55), (x + 5, 9.6 - i * .5)], INK2, .7, a=.5)
    return p.done()
def digit(n, spec):
    @sprite('BIG_%d' % n, 56, 72)
    def _(p):
        pts = [(28 + (x - 2) * 8.2, 60.5 - y * 8.3, 14) for x, y in spec]
        for w, col, off in ((17, '#241A30', 2.2), (16, INK, 0), (11.6, WHITE, 0)): c = p.ctx[0]; c.save(); c.translate(off * .4, off); p.line(pts, col, w, 14, layer=0); c.restore()
        im = p.done(); s = p.s; k = im[..., 0:1] > .8; H, W = im.shape[:2]
        im[..., :3] = np.where(k, im[..., :3] * (.9 + .16 * noise(W, H, 3 * s, 70 + n, 2))[..., None], im[..., :3]); return np.clip(im, 0, 1)
digit(1, [(.7, 4.9), (2.3, 6), (2.3, 0)]); digit(2, [(0.2, 4.7), (.4, 6), (3.8, 6), (3.8, 3.2), (.1, 0), (4, 0)]); digit(3, [(.2, 6), (3.7, 6), (1.8, 3.6), (4, 3.4), (3.7, 0), (.1, 0), (0, .9)])
# Two halves of the joke: painted front, white side.
def cube(p, x, y, r, front, dots=True):
    a, b = r, r * .52
    top, left, right = [(x, y - r), (x + a, y - r + b), (x, y - r + 2 * b), (x - a, y - r + b)], [(x - a, y - r + b), (x, y - r + 2 * b), (x, y + r), (x - a, y + r - b)], [(x, y - r + 2 * b), (x + a, y - r + b), (x + a, y + r - b), (x, y + r)]
    p.both(top, WHITE, .6); p.both(left, front, .6); p.both(right, WHITE, .6)
def role(name, bg, art):
    @sprite(name, 30, 30)
    def _(p): art(p); return p.done(.25)
@sprite('ROLE_HIDER', 30, 30)                                  # square: a cube painted on one side
def _(p):
    p.both([(2, 3), (28, 2), (28, 27.5), (2.5, 28)], SKY, 4, 1.3); cube(p, 15, 15.3, 9.6, SUN)
    p.line([(8.2, 13.6), (12.4, 15.8)], RED, 1.6, layer=0); p.line([(8.2, 17), (12.4, 19.2)], RED, 1.6, layer=0); return p.done(.25)
@sprite('ROLE_SEEKER', 30, 30)                                 # triangle warning sign with an eye
def _(p):
    p.both([(15, .8), (29, 26.8), (1, 26.8)], RED, 6, 1.3); p.fill([(6.6, 18.4), (15, 11.4), (23.4, 18.4), (15, 25)], WHITE, 6); p.line([(6.6, 18.4), (15, 11.4), (23.4, 18.4), (15, 25)], INK, 1.2, 6, True)
    p.disc(15, 18.3, 3.1, INK, 0); p.disc(16.1, 17.2, 1, WHITE, 0); return p.done(.25)
@sprite('ROLE_SPECTATOR', 30, 30)                              # circle with field glasses
def _(p):
    p.disc(15, 15, 13, VIOLET, 1.3); p.both([(8, 9), (13, 9), (14, 19), (6, 19)], CREAM, 1.5); p.both([(17, 9), (22, 9), (24, 19), (16, 19)], CREAM, 1.5); p.both([(12.7, 11), (17.3, 11), (17.3, 15), (12.7, 15)], KRAFT, 1)
    p.disc(10, 19, 3.8, WHITE, 1.2); p.disc(20, 19, 3.8, WHITE, 1.2); return p.done(.25)
# ---- icons, 16 x 16 ----------------------------------------------------------------------------------------------------------------------
def icon(name):
    def deco(f):
        def draw(p): f(p); return p.done(.2)
        SPR['I_' + name] = (16, 16, (0, 0, 0, 0), draw); return f
    return deco
L = lambda p, *pts, **k: p.line(list(pts), **k)
@icon('HIDER')
def _(p): cube(p, 8, 8, 6.6, SKY)
@icon('SEEKER')
def _(p): p.both([(1, 8.5), (8, 2.6), (15, 8.5), (8, 14.2)], WHITE, 5); p.disc(8, 8.4, 2.9, RED); p.disc(8, 8.4, 1, INK, 0)
@icon('SPECTATOR')
def _(p): p.both([(3, 3), (6.4, 3), (7, 9), (1.8, 9)], KRAFT, 1); p.both([(9.6, 3), (13, 3), (14.2, 9), (9, 9)], KRAFT, 1); L(p, (6.6, 5.5), (9.4, 5.5), w=1.6); p.disc(4.3, 10.3, 3, VIOLET); p.disc(11.7, 10.3, 3, VIOLET)
@icon('LOCK')
def _(p): L(p, (4.6, 7), (4.6, 2), (11.4, 2), (11.4, 7), r=3, w=3); L(p, (4.6, 7), (4.6, 2), (11.4, 2), (11.4, 7), r=3, w=1, col=GREY); p.both([(2.5, 7), (13.5, 7), (13.5, 14.5), (2.5, 14.5)], SUN, 1.5); L(p, (8, 9.8), (8, 11.8), w=1.8)
@icon('UNLOCK')
def _(p): L(p, (4.6, 7), (4.6, 2), (11.4, 1), (11.4, 4), r=3, w=3); L(p, (4.6, 7), (4.6, 2), (11.4, 1), (11.4, 4), r=3, w=1, col=GREY); p.both([(2.5, 7), (13.5, 7), (13.5, 14.5), (2.5, 14.5)], WHITE, 1.5); L(p, (8, 9.8), (8, 11.8), w=1.8)
@icon('TAUNT')
def _(p): p.both([(1.5, 6), (4.5, 6), (10.5, 2), (10.5, 13), (4.5, 10), (1.5, 10)], PINK, .6); L(p, (4.2, 10.3), (5.3, 14), (7, 14), (6.4, 11), w=1.1); L(p, (12.6, 5), (13.6, 7.6), (12.6, 10), r=2); L(p, (14.2, 3), (15.4, 7.6), (14.2, 12), r=4)
@icon('AMMO')
def _(p): p.both([(5, 6), (8, .8), (11, 6)], WOOD, .5); p.fill([(7, 2.7), (8, 1), (9, 2.7)], INK); p.both([(5, 6), (11, 6), (11, 15), (5, 15)], SUN, .6); L(p, (5, 12.4), (11, 12.4)); L(p, (8, 6.6), (8, 12), col=INK2, w=.8)
@icon('EYE')
def _(p): p.both([(1, 8.4), (8, 3), (15, 8.4), (8, 13.8)], WHITE, 5); p.disc(8, 8.4, 2.6, SKY); p.disc(8, 8.4, .9, INK, 0)
@icon('CLOCK')
def _(p): p.disc(8, 8.6, 6, WHITE); L(p, (8, 5.2), (8, 8.6), (10.6, 10), w=1.2); L(p, (6.4, 1), (9.6, 1), w=1.4); L(p, (8, 1), (8, 2.4))
@icon('CROWN')
def _(p): p.both([(1.8, 4.4), (5, 8), (8, 2.4), (11, 8), (14.2, 4.4), (13, 13.5), (3, 13.5)], SUN, .5); L(p, (3.4, 11.2), (12.6, 11.2), w=.9)
@icon('PLAYERS')
def _(p):
    for x, y, c in ((11, 5.2, GREY), (5.4, 5.8, SKY)): p.both([(x - 3.9, y + 8.6), (x - 3.9, y + 3.4), (x + 3.9, y + 3.4), (x + 3.9, y + 8.6)], c, 3); p.disc(x, y, 2.7, WHITE)
@icon('MAP')
def _(p): p.both([(1.5, 4), (6, 2), (10, 4), (14.5, 2), (14.5, 12), (10, 14), (6, 12), (1.5, 14)], CREAM, .3); p.fill([(6, 2.6), (10, 4.5), (10, 13.4), (6, 11.4)], '#BFE3A6'); L(p, (6, 2), (6, 12), w=.8); L(p, (10, 4), (10, 14), w=.8); L(p, (11.4, 6), (13.4, 8), col=RED, w=1.3); L(p, (13.4, 6), (11.4, 8), col=RED, w=1.3)
@icon('PENCIL')
def _(p): p.both([(1.6, 14.4), (3, 10), (6, 13)], ROSE, .3); p.both([(3, 10), (10.6, 2.4), (13.6, 5.4), (6, 13)], SUN, .3); p.both([(10.6, 2.4), (12, 1), (15, 4), (13.6, 5.4)], PINK, .7); p.fill([(1.6, 14.4), (2.2, 12.4), (3.6, 13.8)], INK); L(p, (4.6, 11.4), (11.9, 4.1), w=.7)
@icon('ERASER')
def _(p): p.both([(1.6, 10), (8.6, 3), (14, 8), (7.6, 14)], PINK, 1.2); p.both([(6, 5.6), (8.6, 3), (14, 8), (11.4, 10.6)], WHITE, 1); L(p, (8, 14.4), (14.6, 14.4))
@icon('DROPPER')
def _(p): p.both([(1.8, 14.2), (2.4, 11), (8.6, 4.8), (11.2, 7.4), (5, 13.6)], WHITE, .4); p.fill([(2.2, 13.8), (3, 11.4), (5.4, 9.2), (7.8, 10.2), (5, 13.2)], LEAF, .3); L(p, (7.2, 3.8), (12.2, 8.8), w=2.2); p.both([(9, 5.2), (11.6, 1.4), (14.6, 4.4), (10.8, 7)], INK, 1.4)
@icon('BUCKET')
def _(p): p.both([(2.4, 7.4), (8, 2), (13, 7.6), (7.4, 13)], WHITE, .8); p.fill([(3, 7.6), (12.6, 7.6), (7.4, 12.6)], SKY); p.line([(2.4, 7.4), (8, 2), (13, 7.6), (7.4, 13)], INK, 1.1, .8, True); L(p, (6.2, 5.6), (4.4, 1.6), w=1.1); p.both([(14, 8.6), (15.2, 12), (14, 14), (12.8, 12)], SKY, .9, .9)
@icon('SELECT')
def _(p):
    c = p.ctx[1]; c.set_dash([2, 2], 1); L(p, (2.5, 2.5), (13.5, 2.5), (13.5, 13.5), (2.5, 13.5), (2.5, 2.5), w=1.2); c.set_dash([])
    for x in (2.5, 13.5):
        for y in (2.5, 13.5): p.fill([(x - 1.5, y - 1.5), (x + 1.5, y - 1.5), (x + 1.5, y + 1.5), (x - 1.5, y + 1.5)], SKY)
@icon('COPY')
def _(p): p.both([(5.5, 1.5), (13.5, 1.5), (13.5, 10.5), (5.5, 10.5)], GREY, .5); p.both([(2.5, 5), (10.5, 5), (10.5, 14.5), (2.5, 14.5)], WHITE, .5); p.fill([(4.2, 7), (8.8, 7), (8.8, 12.6), (4.2, 12.6)], SKY)
@icon('PASTE')
def _(p): p.both([(2.5, 2.5), (13.5, 2.5), (13.5, 14.5), (2.5, 14.5)], KRAFT, 1); p.fill([(4.4, 5), (11.6, 5), (11.6, 13), (4.4, 13)], WHITE); p.fill([(5.4, 6.6), (10.6, 6.6), (10.6, 11.4), (5.4, 11.4)], SKY); p.both([(5.6, 1), (10.4, 1), (10.4, 4), (5.6, 4)], GREY, .8)
def arrowhead(p, x, y, a, r=3.2): p.fill([(x + r * math.cos(a), y + r * math.sin(a)), (x + r * math.cos(a + 2.2), y + r * math.sin(a + 2.2)), (x + r * math.cos(a - 2.2), y + r * math.sin(a - 2.2))], INK)
@icon('UNDO')
def _(p): p.disc(8.6, 9, 5, None, 1.7, a0=-math.pi * .85, a1=math.pi * .6); arrowhead(p, 3.6, 6.2, 2.0, 3.4)
@icon('REDO')
def _(p): p.disc(7.4, 9, 5, None, 1.7, a0=math.pi * .4, a1=math.pi * 1.85); arrowhead(p, 12.4, 6.2, math.pi - 2.0, 3.4)
@icon('TURN')
def _(p): p.disc(8, 8, 5.4, None, 1.7, a0=-math.pi * .4, a1=math.pi * 1.25); arrowhead(p, 9.4, 2.7, math.pi, 3)
@icon('FLIP_H')
def _(p): p.both([(6, 3), (6, 13), (1.2, 13)], SKY, .3); p.both([(10, 3), (10, 13), (14.8, 13)], WHITE, .3); c = p.ctx[1]; c.set_dash([1.6, 2]); L(p, (8, 1.2), (8, 15), w=1); c.set_dash([])
@icon('FLIP_V')
def _(p): p.both([(3, 6), (13, 6), (13, 1.2)], SKY, .3); p.both([(3, 10), (13, 10), (13, 14.8)], WHITE, .3); c = p.ctx[1]; c.set_dash([1.6, 2]); L(p, (1.2, 8), (15, 8), w=1); c.set_dash([])
@icon('ORBIT')
def _(p): cube(p, 8, 7.4, 4.6, SUN); p.disc(8, 9, 7, None, 1.1, 4.6, a0=math.pi * .05, a1=math.pi * .95); arrowhead(p, 14.8, 8.9, -1.2, 2.2)
@icon('RESET')
def _(p): p.both([(1.6, 8), (8, 2), (14.4, 8)], RED, .4); p.both([(3.4, 7.8), (12.6, 7.8), (12.6, 14), (3.4, 14)], CREAM, .4); p.both([(6.4, 14), (6.4, 10), (9.6, 10), (9.6, 14)], WOOD, .4, .9)
@icon('PLUS')
def _(p): L(p, (8, 3.5), (8, 12.5), w=2); L(p, (3.5, 8), (12.5, 8), w=2)
@icon('MINUS')
def _(p): L(p, (3.5, 8), (12.5, 8), w=2)
@icon('CHECK')
def _(p): L(p, (2.5, 8.6), (6.4, 12.6), (13.6, 3.4), w=3.6, r=.6); L(p, (2.5, 8.6), (6.4, 12.6), (13.6, 3.4), col=LEAF, w=1.9, r=.6)
@icon('CLOSE')
def _(p): L(p, (3.6, 3.6), (12.4, 12.4), w=3.6); L(p, (12.4, 3.6), (3.6, 12.4), w=3.6); L(p, (3.6, 3.6), (12.4, 12.4), col=RED, w=1.9); L(p, (12.4, 3.6), (3.6, 12.4), col=RED, w=1.9)
@icon('LEFT')
def _(p): L(p, (10, 3.4), (5.4, 8), (10, 12.6), w=2, r=.4)
@icon('RIGHT')
def _(p): L(p, (6, 3.4), (10.6, 8), (6, 12.6), w=2, r=.4)
@icon('UP')
def _(p): L(p, (3.4, 10), (8, 5.4), (12.6, 10), w=2, r=.4)
@icon('DOWN')
def _(p): L(p, (3.4, 6), (8, 10.6), (12.6, 6), w=2, r=.4)
@icon('SEARCH')
def _(p): L(p, (9.8, 9.8), (14, 14), w=2.6); p.disc(6.6, 6.6, 4.4, WHITE, 1.3); L(p, (4.4, 6), (6, 4.4), col=SKY, w=1)
@icon('WARN')
def _(p): p.both([(8, .6), (15.4, 14), (.6, 14)], SUN, 2); L(p, (8, 5.6), (8, 9.2), w=1.8); p.disc(8, 11.9, .95, INK, 0)
@icon('PAUSE')
def _(p): p.both([(3.4, 2.5), (6.6, 2.5), (6.6, 13.5), (3.4, 13.5)], WHITE, .8); p.both([(9.4, 2.5), (12.6, 2.5), (12.6, 13.5), (9.4, 13.5)], WHITE, .8)
@icon('PLAY')
def _(p): p.both([(3.6, 1.8), (13.8, 8), (3.6, 14.2)], LEAF, .8)
@icon('STOP')
def _(p): p.both([(3, 3), (13, 3), (13, 13), (3, 13)], RED, 1)
@icon('SPLAT')
def _(p):
    pts = [(8 + r * math.cos(a), 8 + r * math.sin(a), 2) for i in range(14) for a, r in [(2 * math.pi * i / 14, 6.8 if i % 2 else 3.9)]]
    p.both(pts, LEAF, 2); L(p, (6, 7), (6, 7.4), w=1.6); L(p, (10, 7), (10, 7.4), w=1.6); L(p, (6, 10), (8, 10.8), (10, 10), w=1, r=1)
@icon('FLY')
def _(p): p.both([(1, 9), (15, 2), (10.4, 14), (7.4, 10)], WHITE, .4); L(p, (15, 2), (7.4, 10)); p.fill([(7.6, 10.2), (14, 3.6), (10.2, 13)], SKY)
@icon('FOLLOW')
def _(p): p.disc(5.4, 5, 2.8, WHITE); p.both([(1.6, 14), (1.6, 8.8), (9.2, 8.8), (9.2, 14)], SKY, 3); L(p, (10.6, 5), (14.4, 5), w=1.4); arrowhead(p, 13.4, 5, 0, 2.4)
@icon('NAMES')
def _(p): p.both([(1, 3), (15, 3), (15, 9.4), (9.8, 9.4), (8, 12.4), (6.2, 9.4), (1, 9.4)], WHITE, 1); L(p, (3.6, 6.2), (12.4, 6.2), w=1.6, col=SKY)
@icon('OUTLINE')
def _(p):
    a = [(8, 1.6), (14, 4.8), (14, 11.2), (8, 14.4), (2, 11.2), (2, 4.8)]; p.line(a, INK, 3.4, .6, True, layer=0); p.line(a, LEAF, 1.7, .6, True, layer=0); p.fill([(8, 5), (11, 6.6), (11, 9.6), (8, 11.2), (5, 9.6), (5, 6.6)], GREY, .4)
@icon('BRUSHES')
def _(p):
    L(p, (3, 14), (11, 4), w=3); L(p, (3, 14), (11, 4), w=1.2, col=WOOD); p.both([(9.6, 4), (13.6, .8), (12.4, 5.8)], RED, .8, .9); L(p, (13, 14), (5, 4), w=3); L(p, (13, 14), (5, 4), w=1.2, col=SUN); p.both([(6.4, 4), (2.4, .8), (3.6, 5.8)], SKY, .8, .9)
@icon('HOURGLASS')
def _(p): p.both([(3.4, 2), (12.6, 2), (8.8, 8), (12.6, 14), (3.4, 14), (7.2, 8)], WHITE, .4); p.fill([(5.4, 4), (10.6, 4), (8, 7.6)], SUN); p.fill([(8, 10), (11, 13.2), (5, 13.2)], SUN); L(p, (2.4, 1.6), (13.6, 1.6), w=1.7); L(p, (2.4, 14.4), (13.6, 14.4), w=1.7)
@icon('RADIUS')
def _(p): p.disc(8, 8, 6.4, None, 1); p.disc(8, 8, 3.6, None, .9, ink=INK2); p.disc(8, 8, 1.6, PINK, 1)
@icon('INFINITE')
def _(p):
    a = [(8, 8, .6), (5.8, 11, 3), (1.6, 11, 3), (1.6, 5, 3), (5.8, 5, 3), (8, 8, .6), (10.2, 11, 3), (14.4, 11, 3), (14.4, 5, 3), (10.2, 5, 3)]; p.line(a, INK, 2.2, 3, True)
def small(name):
    def deco(f):
        def draw(p): f(p); return p.done(0)
        SPR['S_' + name] = (10, 10, (0, 0, 0, 0), draw); return f
    return deco
@small('CLOCK')
def _(p): p.disc(5, 5, 4, WHITE, 1); L(p, (5, 2.8), (5, 5.2), (6.8, 6.2), w=1)
@small('EYE')
def _(p): p.both([(.6, 5), (5, 1.6), (9.4, 5), (5, 8.4)], WHITE, 3, 1); p.disc(5, 5, 1.5, RED, .8)
@small('CROWN')
def _(p): p.both([(1, 2.6), (3.2, 4.8), (5, 1.4), (6.8, 4.8), (9, 2.6), (8.2, 8.4), (1.8, 8.4)], SUN, .3, .9)
@small('LOCK')
def _(p): L(p, (3, 5), (3, 1.4), (7, 1.4), (7, 5), r=2, w=1.1); p.both([(1.5, 4.6), (8.5, 4.6), (8.5, 9), (1.5, 9)], SUN, 1, 1)
@small('WARN')
def _(p): p.both([(5, .6), (9.4, 8.8), (.6, 8.8)], SUN, 1, 1); L(p, (5, 3.8), (5, 5.4), w=1); L(p, (5, 7.2), (5, 7.3), w=1)

def pack(width=256, pad=2):
    pos = {}; x = y = pad; row = 0
    for n, (w, h, _, _) in sorted(SPR.items(), key=lambda e: (-e[1][1], -e[1][0], e[0])):
        if x + w + pad > width: x = pad; y += row + pad; row = 0
        pos[n] = (x, y); x += w + pad; row = max(row, h)
    return pos, width, (y + row + pad + 7) // 8 * 8

def bleed(im):
    """Clear pixels take the colour of their neighbours, so filtering never pulls in black."""
    a = im[..., 3:] > 0; col = im[..., :3] * a; known = a.astype(np.float32)
    for _ in range(3):
        c = sum(np.roll(col, d, ax) for d in (1, -1) for ax in (0, 1)); k = sum(np.roll(known, d, ax) for d in (1, -1) for ax in (0, 1))
        new = (known == 0) & (k > 0); col = np.where(new, c / np.maximum(k, 1), col); known = np.where(new, 1, known)
    return np.concatenate([col, im[..., 3:]], 2)

def main():
    pos, W, H = pack(); d = os.path.join(ROOT, 'src/main/resources/assets/paintedprophunt/textures/gui'); os.makedirs(d, exist_ok=True)
    for s in SCALES:
        out = np.zeros((H * s, W * s, 4), np.float32)
        for i, (n, (w, h, b, f)) in enumerate(SPR.items()):
            im = f(Pic(w, h, s, 100 + i)); x, y = pos[n]; assert im.shape == (h * s, w * s, 4), n; out[y * s:(y + h) * s, x * s:(x + w) * s] = im
        im = Image.fromarray((np.clip(bleed(out), 0, 1) * 255 + .5).astype(np.uint8), 'RGBA'); im.save(os.path.join(d, 'ui_%d.png' % s), optimize=True)
        open(os.path.join(d, 'ui_%d.png.mcmeta' % s), 'w').write('{"texture": {"blur": true, "clamp": true}}\n')
        if s == 4 and len(sys.argv) > 1: bg = Image.new('RGBA', im.size, '#8FA58A'); bg.alpha_composite(im); bg.convert('RGB').save(sys.argv[1])
    rows = ',\n'.join('    %s(%d, %d, %d, %d, %d, %d, %d, %d)' % ((n,) + pos[n] + SPR[n][:2] + SPR[n][2]) for n in SPR)
    open(os.path.join(ROOT, 'src/main/java/com/paintedprophunt/client/UiArt.java'), 'w').write('''package com.paintedprophunt.client;

/** Generated by tools/assets/ui.py. Places on the interface sheet in GUI pixels: position, size and the borders (left, top, right, bottom) of stretchable ones. I_ icons are 16 x 16, S_ icons 10 x 10. */
public enum UiArt {
%s;

    public static final int SHEET_W = %d, SHEET_H = %d;
    /** GUI scales the sheet was drawn for. */
    public static final int[] SCALES = {%s};
    public final int x, y, w, h, left, top, right, bottom;
    UiArt(int x, int y, int w, int h, int left, int top, int right, int bottom) { this.x = x; this.y = y; this.w = w; this.h = h; this.left = left; this.top = top; this.right = right; this.bottom = bottom; }
}
''' % (rows, W, H, ', '.join(map(str, SCALES))))
    print('sheet', W, H, len(SPR), 'sprites')

if __name__ == '__main__': main()
