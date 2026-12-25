"""Scene building kit for structure art: a sparse block dictionary, vanilla-like connections (fences, panes, walls, stairs), structure file export.
Block states are written like in commands: 'oak_stairs[facing=north,half=top]'. Missing properties take the vanilla default."""
import os, subprocess, sys
import nbt
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); MC = os.environ.get('MCDEV', '/home/claude/mcdev')
DATA_VERSION = 3955
DIR = {'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0), 'up': (0, 1, 0), 'down': (0, -1, 0)}
OPP = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}
CW = {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north'}; CCW = {v: k for k, v in CW.items()}
HOR = ('north', 'east', 'south', 'west')

def _facts():
    p = ROOT + '/out/preview/blocks.txt'
    if not os.path.exists(p):
        os.makedirs(os.path.dirname(p), exist_ok=True); cp = open(MC + '/compile.cp').read().strip(); env = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS')}
        subprocess.run(['javac', '-nowarn', '-proc:none', '-d', ROOT + '/out/preview', '-cp', cp, HERE + '/Dump.java'], check=True, env=env, stderr=subprocess.DEVNULL)
        subprocess.run(['java', '-cp', ROOT + '/out/preview:' + cp, 'Dump', p], check=True, env=env, stdout=subprocess.DEVNULL)
    defs, st, cur = {}, {}, None
    for l in open(p, encoding='utf8'):
        f = l.rstrip('\n').split(' ')
        if f[0] == 'B':
            cur = f[1]; d = {}
            for q in f[2:]: k, v = q.split('='); a, b = v.split(':'); d[k] = (a, b.split('|'))
            defs[cur] = d
        else: st[(cur, tuple(sorted(x for x in f[1].split(',') if x)))] = (int(f[2]), f[3] == '1', int(f[4]), [tuple(map(float, b.split(','))) for b in f[5].split(';') if b])
    return defs, st
DEFS, STATES = _facts()

def parse(s):
    """'name[a=b]' -> (full id, complete property dict). Raises on unknown blocks, properties and values."""
    n, _, p = s.partition('['); n = n if ':' in n else 'minecraft:' + n
    if n not in DEFS: raise KeyError('unknown block ' + n)
    d = {k: v[0] for k, v in DEFS[n].items()}
    for kv in filter(None, p.rstrip(']').split(',')):
        k, v = kv.split('=')
        if k not in d or v not in DEFS[n][k][1]: raise KeyError('%s has no %s' % (n, kv))
        d[k] = v
    return n, d
def key(n, p): return n, tuple(sorted('%s=%s' % kv for kv in p.items()))
def facts(n, p): return STATES[key(n, p)]
def light(n, p): return facts(n, p)[0]
def opaque(n, p): return facts(n, p)[1]
def boxes(n, p): return facts(n, p)[3]

_sturdy = {}
def sturdy(n, p, face):
    """The collision shape covers the whole face, as Block.isFaceFull would say."""
    k = (key(n, p), face)
    if k not in _sturdy:
        ax = {'east': 0, 'west': 0, 'up': 1, 'down': 1}.get(face, 2); hi = face in ('east', 'up', 'south'); u, v = [i for i in range(3) if i != ax]; g = set()
        for b in boxes(n, p):
            if (b[ax + 3] >= .999) if hi else (b[ax] <= .001):
                g.update((i, j) for i in range(16) for j in range(16) if b[u] * 16 <= i + .01 and b[u + 3] * 16 >= i + .99 and b[v] * 16 <= j + .01 and b[v + 3] * 16 >= j + .99)
        _sturdy[k] = len(g) == 256
    return _sturdy[k]
NOCONNECT = ('leaves', 'carved_pumpkin', 'jack_o_lantern', 'melon', 'pumpkin', 'shulker_box', 'barrier')

class Build:
    def __init__(self): self.b = {}; self.nbt = {}; self.ents = []
    # placing
    def set(self, x, y, z, s, nbt=None):
        p = (x, y, z); self.nbt.pop(p, None)
        if s is None or s == 'air': self.b.pop(p, None); return
        self.b[p] = parse(s)
        if nbt: self.nbt[p] = nbt
    def fill(self, x0, y0, z0, x1, y1, z1, s, keep=False):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if not keep or (x, y, z) not in self.b: self.set(x, y, z, s(x, y, z) if callable(s) else s)
    def walls(self, x0, y0, z0, x1, y1, z1, s):
        for a in ((x0, y0, z0, x1, y1, z0), (x0, y0, z1, x1, y1, z1), (x0, y0, z0, x0, y1, z1), (x1, y0, z0, x1, y1, z1)): self.fill(*a, s)
    def door(self, x, y, z, s, facing, hinge='left', open=False):
        for i, h in enumerate(('lower', 'upper')): self.set(x, y + i, z, '%s[facing=%s,half=%s,hinge=%s,open=%s]' % (s, facing, h, hinge, str(open).lower()))
    def tall(self, x, y, z, s):
        for i, h in enumerate(('lower', 'upper')): self.set(x, y + i, z, '%s[half=%s]' % (s, h))
    def bed(self, x, y, z, s, facing):
        d = DIR[facing]; self.set(x, y, z, '%s[facing=%s,part=foot]' % (s, facing)); self.set(x + d[0], y, z + d[2], '%s[facing=%s,part=head]' % (s, facing))
    def get(self, x, y, z): return self.b.get((x, y, z), ('minecraft:air', {}))
    def entity(self, type, x, y, z, yaw=0, **tag): self.ents.append(dict(type=type if ':' in type else 'minecraft:' + type, pos=(x, y, z), yaw=yaw, nbt=tag))
    def paste(self, o, dx, dy, dz):
        for (x, y, z), v in o.b.items():
            p = (x + dx, y + dy, z + dz); self.b[p] = v; self.nbt.pop(p, None)
            if (x, y, z) in o.nbt: self.nbt[p] = o.nbt[(x, y, z)]
        for e in o.ents: self.ents.append(dict(e, pos=(e['pos'][0] + dx, e['pos'][1] + dy, e['pos'][2] + dz)))
    # connections
    def connect(self):
        """Sets the shape properties vanilla would compute: fences, gates in walls, panes, bars, walls, stair corners. Call once when done."""
        for (x, y, z), (n, p) in list(self.b.items()):
            if n.endswith('_stairs'): p = dict(p, shape=self._stairs(x, y, z, p)); self.b[(x, y, z)] = (n, p)
        for (x, y, z), (n, p) in list(self.b.items()):
            fence, pane, wall = n.endswith('_fence'), n.endswith('_pane') or n == 'minecraft:iron_bars', n.endswith('_wall') and 'north' in p
            if not (fence or pane or wall): continue
            p = dict(p); c = {}
            for d in HOR:
                v = DIR[d]; m, q = self.get(x + v[0], y, z + v[2]); solid = not m.endswith(NOCONNECT) and m in DEFS and m != 'minecraft:air' and sturdy(m, q, OPP[d]); gate = m.endswith('_fence_gate') and q['facing'] in (CW[d], CCW[d])
                c[d] = solid or (fence and (gate or m.endswith('_fence') and (m == 'minecraft:nether_brick_fence') == (n == 'minecraft:nether_brick_fence'))) or ((pane or wall) and (m.endswith('_pane') or m == 'minecraft:iron_bars' or m.endswith('_wall') and 'up' in q)) or (wall and gate)
            if wall:
                an, aq = self.get(x, y + 1, z); cover = an != 'minecraft:air' and sturdy(an, aq, 'down')
                for d in HOR: p[d] = 'none' if not c[d] else 'tall' if cover or an.endswith('_wall') and aq.get(d, 'none') != 'none' else 'low'
                straight = c['north'] and c['south'] and not c['east'] and not c['west'] or c['east'] and c['west'] and not c['north'] and not c['south']
                p['up'] = str(not straight or an.endswith(('_wall', 'lantern', 'torch', 'campfire')) or an.endswith('_fence')).lower()
            else:
                for d in HOR: p[d] = str(c[d]).lower()
            self.b[(x, y, z)] = (n, p)
    def _stairs(self, x, y, z, p):
        f = p['facing']; is_ = lambda m, q: m.endswith('_stairs') and q['half'] == p['half']
        def take(d):
            v = DIR[d]; m, q = self.get(x + v[0], y, z + v[2]); return not (is_(m, q) and q['facing'] == f)
        v = DIR[f]; m, q = self.get(x + v[0], y, z + v[2])
        if is_(m, q) and q['facing'] in (CW[f], CCW[f]) and take(OPP[q['facing']]): return 'outer_left' if q['facing'] == CCW[f] else 'outer_right'
        m, q = self.get(x - v[0], y, z - v[2])
        if is_(m, q) and q['facing'] in (CW[f], CCW[f]) and take(q['facing']): return 'inner_left' if q['facing'] == CCW[f] else 'inner_right'
        return 'straight'
    # files
    def bounds(self):
        k = list(self.b); return [min(p[i] for p in k) for i in range(3)], [max(p[i] for p in k) for i in range(3)]
    def structure(self, lo, hi, author='Painted Prop Hunt'):
        """Vanilla structure compound of the inclusive box lo..hi."""
        pal, idx, bl = [], {}, []
        for (x, y, z) in sorted(self.b, key=lambda p: (p[1], p[2], p[0])):
            if not all(lo[i] <= v <= hi[i] for i, v in enumerate((x, y, z))): continue
            n, p = self.b[(x, y, z)]; k = key(n, p)
            if k not in idx: idx[k] = len(pal); pal.append({'Name': n, **({'Properties': dict(sorted(p.items()))} if p else {})})
            e = {'pos': [x - lo[0], y - lo[1], z - lo[2]], 'state': idx[k]}
            if (x, y, z) in self.nbt: e['nbt'] = self.nbt[(x, y, z)]
            bl.append(e)
        en = []
        for e in self.ents:
            p = e['pos']
            if all(lo[i] <= p[i] < hi[i] + 1 for i in range(3)): r = [float(p[i] - lo[i]) for i in range(3)]; en.append({'pos': r, 'blockPos': [int(v // 1) for v in r], 'nbt': {'id': e['type'], 'Rotation': [nbt.Float(e['yaw']), nbt.Float(0)], **e['nbt']}})
        return {'DataVersion': DATA_VERSION, 'author': author, 'size': [hi[i] - lo[i] + 1 for i in range(3)], 'palette': pal, 'blocks': bl, 'entities': en}
    def save(self, path, lo, hi): os.makedirs(os.path.dirname(path), exist_ok=True); nbt.dump(self.structure(lo, hi), path)
    @staticmethod
    def load(path, origin=(0, 0, 0)):
        t = nbt.load(path); b = Build(); pal = [('%s' % q['Name'], dict(parse(q['Name'])[1], **q.get('Properties', {}))) for q in t['palette']]
        for e in t['blocks']:
            p = tuple(e['pos'][i] + origin[i] for i in range(3)); s = pal[e['state']]
            if s[0] in ('minecraft:air', 'minecraft:structure_void'): continue
            b.b[p] = s
            if 'nbt' in e: b.nbt[p] = e['nbt']
        for e in t.get('entities', []): b.ents.append(dict(type=e['nbt'].get('id', ''), pos=tuple(e['pos'][i] + origin[i] for i in range(3)), yaw=(e['nbt'].get('Rotation') or [0])[0], nbt=e['nbt']))
        return b
