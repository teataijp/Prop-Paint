"""Loads a map or desk folder as one block grid, cached by content in out/preview/cache, together with the collision of its scenery meshes."""
import hashlib, json, math, os, pickle
import numpy as np
import build as B
ASSETS = os.environ.get('PPH_ASSETS') or B.ROOT + '/src/main/resources/assets/paintedprophunt'
MAPS = B.ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps'
def find(name):
    """Folder and json of 'museum', 'desk', a folder or a json file."""
    for p in (name, '%s/%s' % (MAPS, name), B.ROOT + '/src/main/resources/data/paintedprophunt/' + name, B.ROOT + '/examples/maps/' + name):
        if os.path.isfile(p): return os.path.dirname(p), p
        for j in ('map.json', 'desk.json'):
            if os.path.isfile('%s/%s' % (p, j)): return p, '%s/%s' % (p, j)
    raise SystemExit('no map called ' + name)
class MapData:
    """g[y, z, x] is an index into keys [(block, properties)], 0 is air. lo is the lowest corner."""
    def at(self, x, y, z):
        i = (y - self.lo[1], z - self.lo[2], x - self.lo[0]); return self.keys[self.g[i]] if all(0 <= a < b for a, b in zip(i, self.g.shape)) else ('minecraft:air', {})
def load(name, cache=True):
    global ASSETS
    folder, path = find(name); a = os.path.abspath(path).split('/data/paintedprophunt/')[0] + '/assets/paintedprophunt' # a map in another checkout brings its own meshes
    if not os.environ.get('PPH_ASSETS') and '/data/paintedprophunt/' in os.path.abspath(path) and os.path.isdir(a): ASSETS = a
    raw = open(path, 'rb').read(); m = json.loads(raw); h = hashlib.sha1(json.dumps(m['pieces']).encode() + b'2')
    for p in m['pieces']: h.update(open('%s/%s' % (folder, p['file']), 'rb').read())
    f = B.ROOT + '/out/preview/cache/%s.pkl' % h.hexdigest()[:16]
    if cache and os.path.exists(f): lo, g, keys, ents = pickle.load(open(f, 'rb')); os.utime(f)
    else:
        P, I, keys, ix, ents = [], [], [('minecraft:air', {})], {('minecraft:air', ()): 0}, []
        for p in m['pieces']:
            b = B.Build.load('%s/%s' % (folder, p['file']), p['origin']); ents += b.ents
            for q, (n, s) in b.b.items():
                k = B.key(n, s)
                if k not in ix: ix[k] = len(keys); keys.append((n, s))
                P.append(q); I.append(ix[k])
        P = np.array(P); lo = P.min(0); g = np.zeros((P.max(0) - lo + 1)[[1, 2, 0]], np.uint16); P = P - lo; g[P[:, 1], P[:, 2], P[:, 0]] = I; os.makedirs(os.path.dirname(f), exist_ok=True); tmp = '%s.%d' % (f, os.getpid()); pickle.dump((lo, g, keys, ents), open(tmp, 'wb'), 4); os.replace(tmp, f)
    d = MapData(); d.folder, d.path, d.m, d.lo, d.g, d.keys, d.ents = folder, path, m, lo, g, keys, ents; return d
def turned(p, yaw=0, pitch=0, scale=1, pos=(0, 0, 0)):
    """Mesh space to map space for (..., 3) arrays: scale, pitch (front down), yaw (0 south, 90 west), move."""
    p = np.asarray(p, float) * scale; a, b = math.radians(pitch), math.radians(-yaw); y, z = p[..., 1] * math.cos(a) - p[..., 2] * math.sin(a), p[..., 1] * math.sin(a) + p[..., 2] * math.cos(a); x = p[..., 0]; return np.stack([x * math.cos(b) + z * math.sin(b), y, -x * math.sin(b) + z * math.cos(b)], -1) + np.asarray(pos, float)
_mesh = {}
def mesh(id, assets=None):
    p = '%s/scenery/%s.json' % (assets or ASSETS, id.split(':')[-1])
    if p not in _mesh: _mesh[p] = json.load(open(p))
    return _mesh[p]
def solids(m, assets=None):
    """Collision boxes of all scenery in map space, as the game makes them: odd angles become strips, turning pieces the disc they sweep, tilted ones their bounding box."""
    out = []
    for s in m.get('scenery', []):
        if not s.get('solid', True): continue
        yaw, k, q = s.get('yaw', 0), s.get('scale', 1), s['pos']; mo = s.get('motion') or {}
        for b in mesh(s['mesh'], assets).get('collision', []):
            c = turned([[b[i], b[j], b[l]] for i, l in ((0, 2), (3, 2), (3, 5), (0, 5)) for j in (1, 4)], yaw, s.get('pitch', 0), k, q); lo, hi = c.min(0), c.max(0); e = c[::2][:, [0, 2]]
            if mo.get('type') in ('spin', 'orbit'):
                pv = turned(mo.get('pivot', [0, 0, 0]), yaw, 0, 1, q)[[0, 2]]; r = np.linalg.norm(e - pv, axis=1).max() + mo.get('radius', 0); n = max(2, math.ceil(r * 8)); X = np.linspace(-r, r, n + 1)
                out += [(pv[0] + a, lo[1], pv[1] - w, pv[0] + d, hi[1], pv[1] + w) for a, d in zip(X, X[1:]) for w in [math.sqrt(max(0, r * r - ((a + d) / 2) ** 2))] if w > 0]
            elif s.get('pitch', 0) or abs(yaw / 90 - round(yaw / 90)) < 1e-4: out.append((*lo, *hi))
            else:
                n = min(256, max(1, math.ceil((hi[0] - lo[0]) / .25))); X = np.linspace(lo[0], hi[0], n + 1)
                for a, d in zip(X, X[1:]):
                    m_ = (a + d) / 2; z = [p[1] + (r[1] - p[1]) * (m_ - p[0]) / (r[0] - p[0]) for p, r in zip(e, np.roll(e, -1, 0)) if abs(p[0] - r[0]) > 1e-9 and min(p[0], r[0]) <= m_ <= max(p[0], r[0])]
                    if len(z) > 1 and max(z) - min(z) > 1e-3: out.append((a, lo[1], min(z), d, hi[1], max(z)))
    return out
