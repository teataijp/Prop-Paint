"""Turns the scenery, texts, canvases and ropes of a map.json or desk.json into triangles for the tracer."""
import math, os, sys
import numpy as np
from PIL import Image
import build as B, mapdata
sys.path.insert(0, B.ROOT + '/tools/mesh')
MODE = {'solid': 0, 'cutout': 4, 'translucent': 2 | 4, 'glow': 1 | 32}
REC = np.dtype([('f', '<f4', 15), ('i', '<i4', 3), ('n', '<f4', 3), ('c', '<f4', 3)])
class Soup:
    def __init__(self): self.q, self.n, self.im, self.ix = [], [], [], {}
    def tex(self, key, im=None):
        if key not in self.ix:
            if im is None: im = Image.open(key).convert('RGBA') if os.path.exists(key) else Image.fromarray(np.array([[[255, 0, 220, 255], [20, 20, 20, 255]], [[20, 20, 20, 255], [255, 0, 220, 255]]], np.uint8).repeat(8, 0).repeat(8, 1))
            self.ix[key] = len(self.im); self.im.append(im)
        return self.ix[key]
    def quads(self, a, tex, flags, col=(1, 1, 1)):
        """a: (n, 4, 8) position, uv, normal."""
        a = np.asarray(a, float).reshape(-1, 4, 8)
        for i, j, k in ((0, 1, 2), (0, 2, 3)):
            p, u, v = a[:, i], a[:, j], a[:, k]; g = np.cross(u[:, :3] - p[:, :3], v[:, :3] - p[:, :3]); l = np.linalg.norm(g, axis=1); ok = l > 1e-9; r = np.zeros(ok.sum(), REC); p, u, v, g = p[ok], u[ok], v[ok], g[ok] / l[ok][:, None]
            r['f'] = np.concatenate([p[:, :3], u[:, :3] - p[:, :3], v[:, :3] - p[:, :3], p[:, 3:5], u[:, 3:5] - p[:, 3:5], v[:, 3:5] - p[:, 3:5]], 1); r['i'] = (tex, flags, -1); r['n'] = g; r['c'] = col; self.q.append(r); self.n.append(np.concatenate([p[:, 5:], u[:, 5:], v[:, 5:]], 1).astype('<f4'))
    def mesh(self, id, pos=(0, 0, 0), yaw=0, pitch=0, scale=1, assets=None, **_):
        A = assets or mapdata.ASSETS
        for g in mapdata.mesh(id, A)['groups']: a = np.array(g['vertices'], float).reshape(-1, 4, 8); a[..., :3] = mapdata.turned(a[..., :3], yaw, pitch, scale, pos); a[..., 5:] = mapdata.turned(a[..., 5:], yaw, pitch); self.quads(a, self.tex('%s/textures/%s.png' % (A, g['texture'].split(':')[-1])), MODE[g['mode']])
    def kit(self, m, pos=(0, 0, 0), yaw=0, col=None, flags=0):
        """A mesh of the kit in one colour."""
        out = []
        for f in m.f:
            n = f.normal(); k = len(f.p); out += [[[*f.p[j], .5, .5, *n] for j in (0, i, i + 1, min(i + 2, k - 1))] for i in range(1, k - 1, 2)]
        if out: a = np.array(out); a[..., :3] = mapdata.turned(a[..., :3], yaw, 0, 1, pos); a[..., 5:] = mapdata.turned(a[..., 5:], yaw); self.quads(a, self.tex('white', Image.new('RGBA', (1, 1), (255, 255, 255, 255))), flags, col)
    def boxes(self, l):
        import kit; t = self.tex('red', Image.new('RGBA', (1, 1), (255, 60, 60, 110)))
        for c in l:
            n = len(self.q); self.kit(kit.box(c[3] - c[0] + .01, c[4] - c[1] + .01, c[5] - c[2] + .01, None).at((c[0] + c[3]) / 2, c[1] - .005, (c[2] + c[5]) / 2), col=(1, 1, 1), flags=2 | 4)
            for r in self.q[n:]: r['i'][:, 0] = t
    def text(self, text, pos, yaw=0, size=1., style='bold', color='#ffffff', outline=None, depth=.12, glow=False, **_):
        import kit; fl = 1 | 32 if glow else 0; o = kit.outline(text, style, size); mid = -size / 2
        self.kit(kit.extrude(o, max(depth, .01), None).at(0, mid, -depth / 2), pos, yaw, kit.rgb(color), fl)
        if outline: self.kit(kit.extrude(o.buffer(size * .07, quad_segs=2), max(depth, .01) * .8, None).at(0, mid, -depth * .45), pos, yaw, kit.rgb(outline), fl)
    def canvas(self, corner, facing, w, h, texture=None, map='', **_):
        """corner: lowest block corner of the picture's box; the picture lies on the face that looks to facing."""
        x, y, z = corner; n = B.DIR[facing]; e = .004; s = {'north': [(x + w, z), (x, z)], 'south': [(x, z + 1), (x + w, z + 1)], 'west': [(x, z), (x, z + w)], 'east': [(x + 1, z + w), (x + 1, z)]}[facing]; (a, b), (c, d) = s; a, c = a + n[0] * e, c + n[0] * e; b, d = b + n[2] * e, d + n[2] * e; nn = n
        t = self.tex('%s/textures/scenery/%s.png' % (mapdata.ASSETS, texture)) if texture else self.tex('white', Image.new('RGBA', (1, 1), (255, 255, 255, 255))); self.quads([[[a, y + h, b, 0, 0, *nn], [a, y, b, 0, 1, *nn], [c, y, d, 1, 1, *nn], [c, y + h, d, 1, 0, *nn]]], t, 0)
    def all(self, m, phase='hunt'):
        for s in m.get('scenery', []): self.mesh(s['mesh'], s['pos'], s.get('yaw', 0), s.get('pitch', 0), s.get('scale', 1))
        for t in m.get('texts', []):
            if phase in t.get('phases', [phase]): self.text(**t)
        for c in m.get('canvases', []): self.canvas(**c)
        import mapdata as M
        for r in m.get('ropes', []): self.rope(r['from'], r['to'])
    def rope(self, a, b):
        import kit; p, q = np.minimum(a, b), np.maximum(a, b)
        if (q - p).min() < .02: q = np.maximum(q, p + .02)
        self.kit(kit.box(*(q - p), None).at(*((p + q) / 2 * (1, 0, 1) + (0, p[1], 0))), (0, 0, 0), 0, (.55, .12, .16), 0)
    def pack(self, lo, base):
        """Bytes for trace.c. lo: map corner, base: number of textures before ours."""
        if not self.q: return np.int32(0).tobytes()
        q = np.concatenate(self.q); n = np.concatenate(self.n); q['f'][:, :3] -= np.asarray(lo, 'f4'); q['i'][:, 0] += base; return np.int32(len(q)).tobytes() + q.tobytes() + n.tobytes()
