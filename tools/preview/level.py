"""Python side of level.c. World(mapdata or Build, solids) knows collision, light and sight of a map."""
import ctypes, os, subprocess
import numpy as np
import build as B
_l = None
def lib():
    global _l
    if _l is None:
        so, src = B.ROOT + '/out/preview/level.so', B.HERE + '/level.c'
        if not os.path.exists(so) or os.path.getmtime(so) < os.path.getmtime(src): os.makedirs(os.path.dirname(so), exist_ok=True); t = '%s.%d' % (so, os.getpid()); subprocess.run(['gcc', '-O3', '-march=native', '-w', '-shared', '-fPIC', '-o', t, src, '-lm'], check=True); os.replace(t, so)
        _l = ctypes.CDLL(so); _l.world.restype = ctypes.c_void_p
    return _l
p_ = lambda a: a.ctypes.data_as(ctypes.c_void_p); f_ = ctypes.c_float
CLIMB = ('ladder', 'vine', 'vines', 'vines_plant', 'scaffolding')
SEE = ('glass', 'glass_pane', 'iron_bars', 'barrier', 'chain', 'light')
class World:
    def __init__(self, m, solids=(), holes=()):
        """m: MapData or Build. solids: collision boxes of meshes in map space. holes: regions {from, to} treated as air (open doors)."""
        if isinstance(m, B.Build):
            lo, hi = m.bounds(); lo = np.array(lo) - 1; g = np.zeros((hi[1] - lo[1] + 6, hi[2] - lo[2] + 2, hi[0] - lo[0] + 2), np.uint16); keys, ix = [('minecraft:air', {})], {}
            for (x, y, z), (n, p) in m.b.items():
                k = B.key(n, p)
                if k not in ix: ix[k] = len(keys); keys.append((n, p))
                g[y - lo[1], z - lo[2], x - lo[0]] = ix[k]
        else: lo, g, keys = m.lo, np.pad(m.g, ((0, 4), (0, 0), (0, 0))), m.keys
        for r in holes: a, b = np.minimum(r['from'], r['to']) - lo, np.maximum(r['from'], r['to']) - lo + 1; g[max(a[1], 0):b[1], max(a[2], 0):b[2], max(a[0], 0):b[0]] = 0
        self.lo, self.keys = np.asarray(lo), keys; self.g = np.ascontiguousarray(g); f = [B.facts(n, p) if n != 'minecraft:air' else (0, False, 0, []) for n, p in keys]; s = [n.split(':')[1] for n, _ in keys]; u8 = lambda l: np.array(l, np.uint8)
        self.off = np.cumsum([0] + [len(q[3]) for q in f]).astype(np.int32); self.box = np.array([b for q in f for b in q[3]] or [(0,) * 6], np.float32); self.opaque, self.emit = u8([q[1] for q in f]), u8([q[0] for q in f]); self.damp = u8([min(15, q[2]) for q in f]); self.climb = u8([n in CLIMB for n in s]); self.clear = u8([n.endswith(SEE) for n in s])
        off = np.array([*self.lo, *self.lo], np.float32); self.ex = np.ascontiguousarray(np.array(list(solids) or np.zeros((0, 6)), np.float32).reshape(-1, 6) - off); ny, nz, nx = self.g.shape
        self.w = ctypes.c_void_p(lib().world(nx, ny, nz, p_(self.g), p_(self.off), p_(self.box), p_(self.opaque), p_(self.damp), p_(self.emit), p_(self.climb), p_(self.clear), len(self.ex), p_(self.ex)))
    def __del__(self):
        try: lib().unworld(self.w)
        except Exception: pass
    def reach(self, starts, w=.9, h=2.7, jump=1.2, play=None, ban=()):
        """Spots (n, 3) = x, feet y, z at cell centres, and their four neighbours."""
        ny, nz, nx = self.g.shape; s = np.array(starts, float).reshape(-1, 3) - self.lo; s[:, [0, 2]] = np.floor(s[:, [0, 2]]) + .5; s = np.ascontiguousarray(s, np.float32); most = nx * nz * 6; out = np.zeros((most, 3), np.float32); nb = np.zeros((most, 4), np.int32); a = [0, 0, 0, nx, ny, nz] if play is None else [play[i] - self.lo[i % 3] for i in range(6)]; a = np.array(a, np.float32); b = np.ascontiguousarray(np.array(list(ban) or np.zeros((0, 6)), np.float32).reshape(-1, 6) - np.array([*self.lo, *self.lo], np.float32))
        n = lib().reach(self.w, len(s), p_(s), f_(w), f_(h), f_(jump), p_(a), len(b), p_(b), most, p_(out), p_(nb)); return out[:n] + self.lo, nb[:n].copy()
    def light(self):
        bl, sl = np.zeros(self.g.shape, np.uint8), np.zeros(self.g.shape, np.uint8); lib().light(self.w, p_(bl), p_(sl)); return bl, sl
    def pockets(self, spots, nb, rad=1.6, least=20): p = np.ascontiguousarray(spots, np.float32); s, w = np.zeros(len(p), np.int32), np.zeros(len(p), np.int32); lib().pockets(len(p), p_(p), p_(nb), f_(rad), least, p_(s), p_(w)); return s, w
    def sight(self, spots, eyes, rng=32, cap=12): lo = self.lo.astype(np.float32); h, e = np.ascontiguousarray(spots - lo, np.float32), np.ascontiguousarray(eyes - lo, np.float32); s = np.zeros(len(h), np.int32); lib().sight(self.w, len(h), p_(h), len(e), p_(e), rng, cap, p_(s)); return s
