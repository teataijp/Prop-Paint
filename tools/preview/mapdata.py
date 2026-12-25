"""Loads a map or desk folder as one block grid, cached by content in out/preview/cache, together with the collision of its scenery meshes."""
import hashlib, json, math, os, pickle
import numpy as np
import build as B
ASSETS = B.ROOT + '/src/main/resources/assets/paintedprophunt'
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
    folder, path = find(name); raw = open(path, 'rb').read(); m = json.loads(raw); h = hashlib.sha1(json.dumps(m['pieces']).encode() + b'2')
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
    """Collision boxes of all scenery in map space, turned boxes take their bounding box."""
    out = []
    for s in m.get('scenery', []):
        for b in mesh(s['mesh'], assets).get('collision', []): c = turned([[b[i], b[j], b[k]] for i in (0, 3) for j in (1, 4) for k in (2, 5)], s.get('yaw', 0), s.get('pitch', 0), s.get('scale', 1), s['pos']); out.append((*c.min(0), *c.max(0)))
    return out
