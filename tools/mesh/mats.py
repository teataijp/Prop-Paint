"""Procedural pixel materials for the mesh kit. A material turns texels into colours: a field gives a level, the level picks a colour from a short ramp, so everything
stays pixel art with a vanilla sized palette. Edge light, baked occlusion and dirt move the level, they never blur.
A field is f(c) -> level offset (0 = the base colour, +1 one step lighter). c holds flat arrays, one entry per texel:
  u v      texel coordinates of the surface, continuous over neighbouring faces      fu fv W H  place inside the face and its size in texels
  x y z    position in blocks                                                        nx ny nz   face normal
  e k      distance in texels to the nearest outer / inner hard edge                 ao         0 open .. 1 closed       f  number of the face"""
import io, os, zipfile
import numpy as np
from PIL import Image
MC = os.environ.get('MCDEV', '/home/claude/mcdev'); _jar = None

# ---- colour
def rgb(c):
    if isinstance(c, str): c = c.lstrip('#'); return np.array([int(c[i:i + 2], 16) for i in (0, 2, 4)], float) / 255
    return np.asarray(c, float)[:3]
def mixc(a, b, t): return rgb(a) * (1 - t) + rgb(b) * t
def ramp(c, n=8, step=.115, cool=.35, warm=.25):
    """n colours around c (index n//2+1). Shadows drift to violet, lights to warm yellow, like hand made palettes."""
    c = rgb(c); m = n // 2 + 1; out = []
    for i in range(n):
        d = i - m
        if d <= 0: k = (1 - step) ** -d; q = c * k; q = q * (1 - cool * (1 - k)) + np.array([.36, .30, .62]) * c.mean() * k * cool * (1 - k)
        else: q = c + (np.array([1, .97, .86]) - c) * (1 - (1 - step * .95) ** d); q = q * (1 - warm * .1 * d) + np.array([1, .93, .7]) * q.max() * warm * .1 * d
        out.append(np.clip(q, 0, 1))
    return np.array(out)
def vanilla(path):
    """RGBA array of a vanilla texture, 'block/oak_planks' or just 'oak_planks'; first frame of animated ones."""
    global _jar; _jar = _jar or zipfile.ZipFile(MC + '/mc-dev.jar'); p = path if '/' in path else 'block/' + path
    a = np.array(Image.open(io.BytesIO(_jar.read('assets/minecraft/textures/%s.png' % p))).convert('RGBA')); return a[:a.shape[1]] if p.startswith('block/') and a.shape[0] > a.shape[1] else a
def palette(path, n=8):
    """A ramp of n colours taken from a vanilla texture, dark to light."""
    a = vanilla(path).reshape(-1, 4); a = a[a[:, 3] > 128][:, :3] / 255.; l = a @ [.3, .59, .11]; a = a[np.argsort(l)]; q = np.array([g.mean(0) for g in np.array_split(a, n)])
    return np.array([(q[0] * (1 - .08 * (1 - i)) if i < 1 else q[i]) for i in range(n)]) if n > 1 else q

# ---- noise
def h(a, b=0, s=0):
    """Random 0..1 per integer pair."""
    x = (np.asarray(a).astype(np.int64) * 374761393 + np.asarray(b).astype(np.int64) * 668265263 + int(s) * 1442695041) & 0xffffffff; x = ((x ^ (x >> 13)) * 1274126177) & 0xffffffff; x = ((x ^ (x >> 16)) * 2246822519) & 0xffffffff; return ((x ^ (x >> 15)) & 0xffffff) / 16777216.
def vn(a, b, s=0):
    """Smooth value noise 0..1, one bump per unit."""
    i, j = np.floor(a), np.floor(b); p, q = a - i, b - j; p, q = p * p * (3 - 2 * p), q * q * (3 - 2 * q); return (h(i, j, s) * (1 - p) + h(i + 1, j, s) * p) * (1 - q) + (h(i, j + 1, s) * (1 - p) + h(i + 1, j + 1, s) * p) * q
def vn3(c, size, s=0):
    """Smooth noise in space (blocks), without seams between faces."""
    x, y, z = c.x / size, c.y / size, c.z / size; k = np.floor(z); w = z - k; w = w * w * (3 - 2 * w); return vn(x + 17.3 * k, y + 9.1 * k, s) * (1 - w) + vn(x + 17.3 * (k + 1), y + 9.1 * (k + 1), s) * w
_B = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16. + 1 / 32
def bayer(u, v): return _B[np.asarray(v).astype(int) % 4, np.asarray(u).astype(int) % 4]

# ---- material
class Mat:
    """edge: light on outer edges, ao: levels lost where closed, dith: 0 hard bands .. 1 full ordered dither, dirt: levels lost near the ground."""
    def __init__(self, colours, field=None, mode='solid', alpha=None, edge=1.3, ao=3.2, dith=.8, dirt=0, rough=.25, smooth=None):
        self.ramp = colours if isinstance(colours, np.ndarray) and colours.ndim == 2 else ramp(colours); self.field = field or (lambda c: 0 * c.x); self.mode, self.alpha, self.edge, self.ao, self.dith, self.dirt, self.rough, self.over, self.smooth = mode, alpha, edge, ao, dith, dirt, rough, [], smooth
    def copy(self, **k): m = Mat.__new__(type(self)); m.__dict__.update(self.__dict__); m.over = list(self.over); m.__dict__.update(k); return m
    def level(self, c):
        l = self.field(c) + (h(c.u, c.v, 5) - .5) * self.rough
        l = l + self.edge * np.where(c.e < 1, 1, np.where(c.e < 2, .3, 0)) * (.55 + .6 * h(c.u // 2, c.v // 2, 3)) - np.minimum(self.ao, 1.) * .8 * (c.k < 1) - self.ao * c.ao
        if self.dirt: l = l - self.dirt * np.clip(1 - c.y / .45, 0, 1) * (.4 + .9 * vn(c.u / 3, c.v / 3, 8))
        return l
    def rgba(self, c):
        n = len(self.ramp); l = self.level(c) + n // 2 + 1; i = np.clip(np.floor(l + bayer(c.u, c.v) * self.dith + (1 - self.dith) * .5), 0, n - 1).astype(int); a = self.alpha(c) if self.alpha else np.ones(len(i)); o = np.column_stack([self.ramp[i], a])
        for f in self.over: o = f(c, o)
        return o
    # combinations
    def on(self, mask, other):
        """other where mask(c) is true. mask gets the context."""
        def f(c, o): m = np.asarray(mask(c)); return np.where(m[:, None], other.rgba(c), o) if m.any() else o
        r = self.copy(); r.over.append(f); return r
    def stripes(self, other, w=2, gap=None, axis='u', shift=0): gap = w if gap is None else gap; return self.on(lambda c: (np.floor(getattr(c, axis) + shift) % (w + gap)) < w, other)
    def check(self, other, w=4): return self.on(lambda c: (c.u // w + c.v // w) % 2 == 0, other)
    def dots(self, other, step=6, r=1.3): return self.on(lambda c: ((c.u + step // 2 * ((c.v // step) % 2)) % step - step / 2 + .5) ** 2 + (c.v % step - step / 2 + .5) ** 2 < r * r, other)
    def band(self, other, lo, hi, axis='y'):
        """other between two heights (blocks), or along another field of the context."""
        return self.on(lambda c: (getattr(c, axis) >= lo) & (getattr(c, axis) < hi), other)
    def worn(self, other, amount=.5):
        """Paint rubbed off at the outer edges, other shows through."""
        return self.on(lambda c: (c.e < 1.01) & (h(c.u, c.v, 21) < amount) | (c.e < 2) & (h(c.u, c.v, 22) < amount * .22) | (vn(c.u / 2.5, c.v / 2.5, 23) > 1.02 - amount * .16), other)
    def grimy(self, d=1.5): return self.copy(dirt=d)
    def glow(self): return self.copy(mode='glow', ao=0)
    def tint(self, col, t=.5): return self.copy(ramp=self.ramp * (1 - t) + rgb(col) * t)

class Block(Mat):
    """A vanilla texture itself, repeated on the texel grid: sits next to the real block without a seam."""
    def __init__(self, path, edge=1., ao=2.6, dirt=0, turn=False, tint=None, mode='solid'): self.px = vanilla(path) / 255.; Mat.__init__(self, '#888888', edge=edge, ao=ao, dirt=dirt, rough=0, mode=mode); self.turn = turn; self.t = None if tint is None else rgb(tint)
    def rgba(self, c):
        H, W = self.px.shape[:2]; u, v = (c.v, c.u) if self.turn else (c.u, c.v); o = self.px[v % H, u % W].copy(); l = np.floor(self.level(c) * 2 + bayer(c.u, c.v)) / 2
        if self.t is not None: o[:, :3] *= self.t
        k = 1 + np.where(l < 0, .085, .09) * l; o[:, :3] = np.clip(o[:, :3] * k[:, None], 0, 1)
        for f in self.over: o = f(c, o)
        return o
class Pic(Mat):
    """A picture (path or array) laid over a flat face: its upper left texel sits at the face's upper left corner. fit=True squeezes it to the face."""
    def __init__(self, img, fit=False, mode='solid', edge=0, ao=1.6): a = img if isinstance(img, np.ndarray) else np.array(Image.open(img).convert('RGBA')); a = a / 255. if a.dtype == np.uint8 else a; self.px = a if a.shape[2] == 4 else np.dstack([a, np.ones(a.shape[:2])]); self.fit = fit; Mat.__init__(self, '#888888', edge=edge, ao=ao, rough=0, mode=mode)
    def rgba(self, c):
        H, W = self.px.shape[:2]; u, v = (c.fu * W // c.W, c.fv * H // c.H) if self.fit else (c.fu, c.fv); o = self.px[np.clip(v, 0, H - 1).astype(int), np.clip(u, 0, W - 1).astype(int)].copy(); l = np.floor(self.level(c) * 2 + bayer(c.u, c.v)) / 2; o[:, :3] = np.clip(o[:, :3] * (1 + .085 * l)[:, None], 0, 1)
        for f in self.over: o = f(c, o)
        return o
def paint(fn, mode='solid', **k):
    """Free material: fn(c) -> array (n, 3 or 4) of 0..1 colours."""
    m = Mat('#888888', mode=mode, **k)
    def f(c, o): q = np.asarray(fn(c), float); return q if q.shape[1] == 4 else np.column_stack([q, np.ones(len(q))])
    m.over = [f]; return m

# ---- library. Colours are defaults, every one takes any colour.
def _ax(c, along): return (c.u, c.v) if along == 'v' else (c.v, c.u)   # (across, along)
def wood(col='#a9814e', along='v', plank=0, **k):
    """Long broken grain lines, a few knots. plank: joint every so many texels across."""
    def f(c):
        a, l = _ax(c, along); b = a // plank if plank else 0 * a; s = np.floor(l / 9. + 7 * h(a, b, 1)); g = (h(a, s, 2) - .5) * 1.9 + (vn(a / 2.2, l / 11., 3) - .5) * 1.8
        kn = h(a // 7, l // 13 + 31 * b, 4) > .93; dx, dy = a % 7 - 3, l % 13 - 6; r = dx * dx + dy * dy * .4; g = np.where(kn & (r < 5), np.where(r < 1.5, -2.2, -.9), g)
        if plank: g = np.where(a % plank == plank - 1, -2.4, g + (h(b, 0, 6) - .5) * 1.1 + .5 * (a % plank == 0)); g = np.where((l + b * 13) % 48 == 0, -2, g)
        return g
    return Mat(col, f, **{'rough': .3, **k})
def painted(col='#2a9d8f', **k):
    """Painted wood or metal: calm surface, brush marks, tiny chips."""
    def f(c): return (vn(c.u / 1.3, c.v / 9., 3) - .5) * .9 + (vn3(c, .8, 4) - .5) * .9 - 1.4 * (h(c.u, c.v, 9) > .988)
    return Mat(col, f, **{'rough': .15, 'dith': .35, **k})
def metal(col='#8d97a3', along='v', **k):
    """Brushed metal with stepped reflections."""
    def f(c): a, l = _ax(c, along); return np.sin((c.nx * 2.1 + c.nz * 1.3 + c.ny * 1.7) * 2.2 + c.y * 1.6) * 1.1 + (h(a, l // 7, 3) - .5) * .8
    return Mat(ramp(col, 9, .15), f, **{'edge': 2.2, 'rough': .1, 'dith': .35, **k})
def brass(**k): return metal('#d9a032', **k)
def gold(**k):
    """Gilded: warm deep shadows, near white lights."""
    r = np.array([rgb(x) for x in ('#5c2f12', '#7f4716', '#a5651a', '#c98622', '#e3a62f', '#f3c548', '#fbdf72', '#fff4b8')]); return Mat(r, lambda c: np.sin(c.nx * 3.1 + c.ny * 4 + c.nz * 2.3 + c.y * 3) * .9 + (vn(c.u / 2., c.v / 2., 3) - .5) * 1.6 - .3, **{'edge': 1.8, 'ao': 4.2, 'rough': .2, **k})
def iron(**k): return metal('#4a4e5a', **k)
def copper(**k): return metal('#c26a45', **k)
def porcelain(col='#f2efe6', **k): return Mat(ramp(col, 8, .07, .5), lambda c: (vn3(c, .5, 2) - .5) * .7 + 1.2 * (np.abs(c.nx * .55 + c.ny * .6 + c.nz * .55) > .93) - .8 * (c.ny < -.3), **{'edge': 1.4, 'rough': 0, 'dith': .6, **k})
def marble(col='#ece7dd', vein='#a89f9b', **k):
    def m(c): p = c.x * 1.3 + c.z * 1.1 + c.y * .9; w = np.abs(((p * .8 + (vn3(c, .8, 3) - .5) * 2.2 + (vn3(c, .3, 5) - .5) * .5) % 1) - .5); return (w < .024) & (vn3(c, .5, 9) > .34)
    return Mat(ramp(col, 8, .07), lambda c: (vn3(c, .6, 2) - .5) * 1.8, **{'edge': 1.2, 'rough': .15, **k}).on(m, Mat(vein, edge=0, rough=.6))
def stone(col='#8b8b90', **k): return Mat(col, lambda c: (vn(c.u / 3.1, c.v / 2.1, 2) - .5) * 2.4 + (h(c.u, c.v, 3) - .5) * 1.5, **{'edge': 1., **k})
def plaster(col='#e8dcc6', **k): return Mat(ramp(col, 8, .06), lambda c: (vn3(c, .7, 2) - .5) * 1.8 + (h(c.u, c.v // 2, 3) > .9) * .8 - (h(c.u // 2, c.v, 4) > .94) * .9, **{'edge': .8, 'rough': .4, **k})
def concrete(col='#7c7f86', **k): return Mat(ramp(col, 8, .05), lambda c: (h(c.u, c.v, 3) - .5) * .9, **{'edge': .9, **k})
def fabric(col='#c8553d', **k): return Mat(ramp(col, 8, .085), lambda c: np.where((c.u + c.v) % 2 == 0, .35, -.45) + (vn(c.u / 4., c.v / 4., 2) - .5) * 1.4, **{'edge': .7, 'dith': .4, **k})
def velvet(col='#8e1b2e', **k):
    """Deep pile: light only where the surface turns away."""
    return Mat(ramp(col, 9, .17), lambda c: (vn(c.u / 2.3, c.v / 5., 2) - .5) * 1.6 - 1. + 1.9 * np.clip(c.ny, 0, 1) - 1.1 * np.clip(-c.ny, 0, 1), **{'edge': 1.4, 'rough': .4, **k})
def wool(col='#e7e3d8', **k): return Mat(ramp(col, 8, .07), lambda c: (h(c.u // 2, (c.v + c.u // 2) // 2, 2) - .5) * 1.6 + (h(c.u, c.v, 3) - .5) * 1., **{'edge': .5, **k})
def plush(col='#c58a4a', **k): return Mat(ramp(col, 8, .1), lambda c: (h(c.u, (c.v + (h(c.u, 0, 4) * 3).astype(int)) // 3, 2) - .5) * 2.2 + (vn3(c, .4, 2) - .5) * 1.2, **{'edge': 1., **k})
def paper(col='#f3ead4', **k): return Mat(ramp(col, 8, .055), lambda c: (vn(c.u / 5., c.v / 5., 2) - .5) * .9 - 1.1 * (h(c.u, c.v, 3) > .975), **{'edge': .8, 'rough': .2, **k})
def cardboard(col='#b98a54', **k): return Mat(ramp(col, 8, .08), lambda c: (h(c.u // 2, 0, 3) - .5) * .8 + (h(c.u, c.v, 4) - .5) * .5, **{'edge': 1.5, 'rough': .3, **k})
def leather(col='#7a4428', **k): return Mat(ramp(col, 8, .11), lambda c: (vn(c.u / 1.7, c.v / 1.7, 2) - .5) * 1.9 + (vn3(c, .5, 5) - .5) * 1.3, **{'edge': 1.8, **k})
def leaf(col='#4f8f3a', **k): return Mat(ramp(col, 8, .12), lambda c: (h(c.u, c.v // 2, 2) - .5) * 1.4 + (h(c.f, 0, 3) - .5) * 1.6, **{'edge': .8, 'ao': 3.6, **k})
def chalk(col='#f7f3ea', **k): return Mat(ramp(col, 8, .06), lambda c: (h(c.u, c.v, 2) - .55) * 2.2, **{'edge': .5, **k})
def cloud(col='#f6f4ff', **k): return Mat(ramp(col, 8, .05, .8), lambda c: c.ny * 1.6 + (vn3(c, .35, 2) - .5) * 1.4, **{'edge': 0, 'ao': 1.3, **k})
def plastic(col='#e63946', **k): return Mat(ramp(col, 8, .1), lambda c: 1.6 * (np.abs(c.nx * .5 + c.ny * .7 + c.nz * .5) > .95) + (vn3(c, .5, 2) - .5) * .5, **{'edge': 1.7, 'rough': 0, 'dith': .5, **k})
def rope(col='#b8935a', **k): return Mat(ramp(col, 8, .12), lambda c: np.array([1., .2, -1.6, .1])[(c.u + c.v) % 4], **{'edge': 0, 'rough': .3, 'dith': .3, **k})
def soil(col='#5d4230', **k): return Mat(col, lambda c: (h(c.u, c.v, 2) - .5) * 3, **{'edge': .4, **k})
def glass(col='#bfe6ee', a=.32, **k):
    """See-through with a frame of light and slanted streaks."""
    def al(c): s = (c.u + c.v) % 16; return np.where(c.e < 1, .72, np.where((s == 3) | (s == 4) | (s == 7), a + .22, a))
    return Mat(ramp(col, 8, .06), lambda c: 1.5 * (c.e < 1), mode='translucent', alpha=al, **{'edge': 0, 'ao': 0, 'rough': 0, **k})
def neon(col='#ff4d8d', **k): return Mat(np.array([mixc(col, '#ffffff', t) for t in (0, 0, 0, .05, .12, .2, .4, .65)]), lambda c: .4 * (vn(c.u / 3., c.v / 3., 2) - .5), mode='glow', **{'edge': 0, 'ao': 0, 'rough': 0, 'dith': .3, **k})
def bulb(col='#ffd98a', **k): return Mat(np.array([mixc(col, w, t) for w, t in (('#b8601c', .6), ('#d98428', .5), ('#ee9a34', .35), ('#f5ab40', .2), ('#ffd070', .1), ('#ffffff', .15), ('#ffffff', .45), ('#ffffff', .8))]), lambda c: 1.7 * (vn(c.u / 3.3, c.v / 3.3, 1) - .5) - .2, mode='glow', **{'edge': 0, 'ao': 0, 'rough': 0, **k})
def bricks(col='#9c5442', joint='#c9b8a4', w=8, hh=4, **k):
    j = lambda c: (c.v % hh == hh - 1) | ((c.u + (c.v // hh % 2) * (w // 2)) % w == w - 1); return Mat(col, lambda c: (h((c.u + (c.v // hh % 2) * (w // 2)) // w, c.v // hh, 2) - .5) * 1.8 + (h(c.u, c.v, 3) - .5), **k).on(j, stone(joint, edge=0))
def tiles(a='#efe9dc', b='#2b4a5a', w=8, joint='#b7ad9c', **k): t = porcelain(a, **k).check(porcelain(b, **k), w); return t.on(lambda c: (c.u % w == 0) | (c.v % w == 0), stone(joint, edge=0)) if joint else t
