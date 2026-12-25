"""Real shapes of block states and props for the exact tests: oriented boxes of the model's elements, flat elements cropped to their opaque texels, and the visible quads."""
import math
import numpy as np
import build as B, render
FLUID = ('water', 'lava', 'bubble_column'); NONE = ('air', 'cave_air', 'void_air', 'light', 'barrier', 'structure_void')
def obb(c):
    """Corner and its three neighbours -> centre, axes, half sizes (15 numbers)."""
    o, a = np.array(c[0], float), [np.array(q, float) - np.array(c[0], float) for q in c[1:]]; l = [float(np.linalg.norm(v)) for v in a]; ax = [v / k if k > 1e-6 else None for v, k in zip(a, l)]; i = [k for k in range(3) if ax[k] is None]
    if len(i) > 1: return None
    if i: ax[i[0]] = np.cross(ax[(i[0] + 1) % 3], ax[(i[0] + 2) % 3])
    return [*(o + sum(a) / 2), *np.concatenate(ax), *(k / 2 if k > 1e-4 else 0. for k in l)]
def flat(q, im):
    """Rectangle of the opaque texels of one quad."""
    P, u, v = np.array(q[:3]), np.array(q[3:6]), np.array(q[6:9]); a = np.array(im)[..., 3]; n = 32; g = (np.arange(n) + .5) / n; S, T = np.meshgrid(g, g); x = np.clip(((q[9] + S * q[11] + T * q[13]) * a.shape[1]).astype(int), 0, a.shape[1] - 1); y = np.clip(((q[10] + S * q[12] + T * q[14]) * a.shape[0]).astype(int), 0, a.shape[0] - 1); o = a[y, x] > 25
    if not o.any(): return None
    r, c = np.nonzero(o.any(1))[0], np.nonzero(o.any(0))[0]; s0, s1, t0, t1 = c[0] / n, (c[-1] + 1) / n, r[0] / n, (r[-1] + 1) / n; return obb([P + u * s0 + v * t0, P + u * s1 + v * t0, P + u * s0 + v * t1, P + u * s0 + v * t0])
class Shapes(render.Baker):
    def __init__(self): super().__init__(); self.got = None
    def box(self, tex, uv, o, s, xf, grow=0, c=(1, 1, 1), flags=0):
        if self.got is not None and grow < .3: x, y, z = (a - grow for a in o); w, h, d = (a + 2 * grow for a in s); self.got.append(obb([xf(p) for p in ((x, y, z), (x + w, y, z), (x, y + h, z), (x, y, z + d))]))
        return super().box(tex, uv, o, s, xf, grow, c, flags)
    def solid(self, n, p):
        """Oriented boxes of a state in its cell."""
        s = n[10:]
        if s in NONE or s in FLUID: return []
        out = []
        for r in render.refs(n, p):
            t, els = render.model(r['model'])
            for e in els or []:
                b = [v / 16 for v in e['from'] + e['to']]
                if min(b[i + 3] - b[i] for i in range(3)) < 1e-4:
                    if sum(b[i + 3] - b[i] < 1e-4 for i in range(3)) > 1: continue
                    render._mod['_one'] = (t, [e]); q = self.ref(dict(r, model='_one'), (1, 1, 1))
                    if q: out.append(flat(q[0], self.tex.im[q[0][15]]))
                    continue
                def f(c):
                    if 'rotation' in e: k = e['rotation']; c = render.rot(c, k['axis'], k['angle'], tuple(v / 16 for v in k['origin']), 1 / math.cos(math.radians(k['angle'])) if k.get('rescale') else None)
                    for a in 'xy':
                        if r.get(a): c = render.rot(c, a, -r[a])
                    return c
                x, y, z, X, Y, Z = b; out.append(obb([f(c) for c in ((x, y, z), (X, y, z), (x, Y, z), (x, y, Z))]))
        self.got = []; self.special(s, p); out += self.got; self.got = None
        if s == 'decorated_pot': out.append([.5, .5, .5, 1, 0, 0, 0, 1, 0, 0, 0, 1, 7 / 16, .5, 7 / 16])
        seen, r = set(), []
        for b in out:
            if b is not None and tuple(np.round(b, 4)) not in seen: seen.add(tuple(np.round(b, 4))); r.append(b)
        return r
    def prop(self, e):
        """Oriented boxes of a painting, frame, stand or person in map space."""
        t = e['type'].split(':')[-1]
        if t == 'item': return []
        self.got = []; q = self.entity(e); g, self.got = self.got, None
        if t == 'painting':
            P, u, v = np.array(q[0][:3]), np.array(q[0][3:6]), np.array(q[0][6:9]); n = np.cross(v, u); n /= np.linalg.norm(n); P = P + n * .03; return [obb([P, P + u, P + v, P - n / 16])] # as thick as in the game, its back on the wall
        if t == 'block_display': x, y, z = e['pos']; s = e['nbt']['block_state']; n, p = B.parse(s['Name'][10:]); p.update(s.get('Properties', {})); return [[b[0] + x, b[1] + y, b[2] + z, *b[3:]] for b in self.solid(n, p)]
        if t in ('item_frame', 'glow_item_frame'): c = np.concatenate([[k[:3], [k[i] + k[3 + i] + k[6 + i] for i in range(3)]] for k in q]); lo, hi = c.min(0), c.max(0); return [obb([lo, (hi[0], lo[1], lo[2]), (lo[0], hi[1], lo[2]), (lo[0], lo[1], hi[2])])]
        return [b for b in g if b]
