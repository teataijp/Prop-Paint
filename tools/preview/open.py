#!/usr/bin/env python3
"""How open is a map? The numbers of docs/design/Maps-V3-Open.md, before and after side by side.
  open.py --map museum [--base d8c105f] [--rooms] [--png out/open.png] [--strict]        --map desk for the lobby; --base none = no comparison
Standing floor   where a standing seeker (0.9 x 2.7) gets to, in connected levels of 20 m2 or more; tops of crates and tables do not count.
Loose props      things that stand on that floor and end below the ceiling, less than 4 high: a group of touching equal blocks is one prop (a stack of six equal crates 1, six different
                 things 6; what stands on a table counts too), a mesh is one prop, equal meshes at most 4 apart are one row and count once. Not counted: walls and piers, things flat on the floor (carpets, rails, plates), wild grass, things fixed to walls or ceilings (pictures and cloths whose rail comes down to the floor too).
Open             floor spots with at least 2 free blocks on every side (nothing between 0.6 and 2.7 above the floor), as a share of the spots that would have them if the same rooms were empty.
                 Reason: next to a wall no spot can have 2 free blocks, an empty room of 25 x 19 has them on only 66 % of its floor. The share of all floor is printed too, "(all)".
Ceiling          mean height up to the first block above, indoors. Low lamps: lamps, bells, garlands, hanging meshes with their lowest point 1.8 to 4.5 above a floor spot people walk on (lamps
                 close to a wall are fine).
Kinds            different blocks one can see; stairs, slabs and walls of a material are the same kind.
Rooms            from "_rooms" in map.json: { "hall": { "box": [x0,y0,z0,x1,y1,z1], "kind": "main" }, ... } block corners, both inclusive, y0 = feet level, y1 = just below the ceiling.
                 kind: main, gallery, side (default), corridor, outdoor. Without it the map is cut into areas of 16 x 16. The rooms of 2.0.0 are in rooms_v2.json where known."""
import argparse, collections, json, math, os, subprocess, sys
import numpy as np
from scipy import ndimage as nd
import build as B, level, mapdata
import audit
FLAT = ('carpet', 'pressure_plate', 'rail', 'snow', 'water', 'lava', 'lily_pad', 'dirt_path', 'farmland', 'tripwire', 'redstone_wire', 'repeater', 'comparator', 'moss_carpet', 'glow_lichen', 'sculk_vein', 'pink_petals'); GONE = ('air', 'cave_air', 'light', 'barrier', 'structure_void'); WILD = ('short_grass', 'tall_grass', 'fern', 'large_fern', 'dead_bush', 'seagrass', 'tall_seagrass', 'kelp', 'kelp_plant', 'vine')
ALIKE = ('_stairs', '_slab', '_wall', '_fence_gate', '_fence', '_trapdoor', '_door', '_button', '_pane')
def base(ref, name):
    """Map folder of another version, unpacked once under out/preview/base."""
    out = B.ROOT + '/out/preview/base/' + ref; rel = 'src/main/resources/data/paintedprophunt/' + ('desk' if name == 'desk' else 'paintedprophunt_maps/' + name)
    if not os.path.exists(out + '/' + rel):
        if subprocess.run(['git', '-C', B.ROOT, 'cat-file', '-e', '%s:%s' % (ref, rel)], stderr=subprocess.DEVNULL).returncode: return None
        os.makedirs(out, exist_ok=True); a = subprocess.Popen(['git', '-C', B.ROOT, 'archive', ref, rel, 'src/main/resources/assets/paintedprophunt/scenery', 'src/main/resources/assets/paintedprophunt/textures/scenery'], stdout=subprocess.PIPE); subprocess.run(['tar', '-x', '-C', out], stdin=a.stdout, check=True)
    return out + '/' + rel
def plain(n):
    n = n.replace('_wall_', '_').replace('wall_torch', 'torch').replace('waxed_', '')
    for e in ALIKE:
        if n.endswith(e) and n not in ('glass_pane',): return n[:-len(e)].replace('planks', '')
    return n.replace('_planks', '').replace('_block', '').replace('bricks', 'brick').replace('tiles', 'tile')
class Open:
    def __init__(self, name):
        d = self.d = mapdata.load(name); m = self.m = d.m; desk = 'markers' in m; sol = self.sol = mapdata.solids(m); W = self.W = level.World(d, sol, [q['region'] for q in m.get('doors', [])]); p = m.get('play') or m['bounds']; self.a, self.b = np.minimum(p['from'], p['to']), np.maximum(p['from'], p['to']) + 1; ban = [[*q['region']['from'], *[v + 1 for v in q['region']['to']]] for q in m.get('protected', [])]; w, h = (.6, 1.8) if desk else (.9, 2.7)
        go = lambda s: W.reach([s], w, h, 1.2, [*self.a, *self.b], ban); at = [m['markers']['spawn']['pos']] if desk else [q['pos'] for q in m['spawns']['hiders'][:6]]; self.stand, nb = max((go(s) for s in at), key=lambda r: len(r[0])); S = self.stand; n = len(S)
        # levels: spots joined by steps of at most .6
        from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
        I = np.repeat(np.arange(n), 4); J = nb.reshape(-1); k = J >= 0; I, J = I[k], J[k]; k = np.abs(S[I, 1] - S[J, 1]) <= .6; _, c = connected_components(coo_matrix((np.ones(k.sum()), (I[k], J[k])), (n, n)), False); big = np.bincount(c)[c] >= 20; F = self.F = S[big]
        g = W.g; ny, nz, nx = g.shape; names = [q.split(':')[1] for q, _ in W.keys]; fl = lambda t: np.array([bool(t(q)) for q in names])[g]; gone = fl(lambda q: q in GONE); flat = fl(lambda q: q.endswith(FLAT) and not q.endswith('brick_wall')); wild = fl(lambda q: q in WILD); occ = ~gone & ~flat & ~wild; self.names = names; self.lo = W.lo
        body = np.array([len(B.facts(q, p_)[3]) > 0 if q != 'minecraft:air' else False for q, p_ in W.keys])[g] & occ; mass = np.zeros_like(occ)
        for s in sol: # mesh bodies as cells: at least a third of the cell across
            u, v = np.array(s[:3]) - W.lo, np.array(s[3:]) - W.lo; i, j = np.maximum(np.floor(u).astype(int), 0), np.minimum(np.ceil(v).astype(int), (nx, ny, nz))
            for x in range(i[0], j[0]):
                for z in range(i[2], j[2]):
                    if (min(v[0], x + 1) - max(u[0], x)) > .3 and (min(v[2], z + 1) - max(u[2], z)) > .3:
                        for y in range(i[1], j[1]):
                            if min(v[1], y + 1) - max(u[1], y) > .3: mass[y, z, x] = True
        ix = np.floor(F - W.lo).astype(int); fy = np.ceil(F[:, 1] - W.lo[1] - .1).astype(int); self.ix, self.fy = ix, fy; self.floor = np.zeros((ny + 6, nz, nx), bool); self.floor[fy, ix[:, 2], ix[:, 0]] = True; Fl = self.floor
        # clear distance per level
        blocked = {}; clear = np.zeros(len(F), int); solid = np.pad(body | mass, ((0, 8), (0, 0), (0, 0)))
        for y in np.unique(fy):
            step = Fl[y] | (Fl[y + 1] if y + 1 < len(Fl) else False) | (Fl[y - 1] if y else False); bl = solid[y:y + 3].any(0) & ~step; blocked[y] = bl; dist = nd.distance_transform_cdt(np.pad(~bl, 1), 'chessboard')[1:-1, 1:-1]; k = fy == y; clear[k] = dist[ix[k, 2], ix[k, 0]] - 1
        self.clear = clear
        # ceiling: first full or see-through block above
        lid = np.array([(B.opaque(q, p_) or q.endswith(('glass', '_slab', '_stairs', 'leaves', 'glass_pane', 'ice'))) if q != 'minecraft:air' else False for q, p_ in W.keys])[g]; nxt = np.full((ny + 1, nz, nx), 9999); 
        for y in range(ny - 1, -1, -1): nxt[y] = np.where(lid[y], y, nxt[y + 1])
        f2 = np.minimum(fy + 1, ny); self.high = np.where(nxt[f2, ix[:, 2], ix[:, 0]] > 9000, np.inf, nxt[f2, ix[:, 2], ix[:, 0]] - (F[:, 1] - W.lo[1]))
        # props: runs of blocks standing on the floor's level that end within 4 blocks
        near = {}
        for y in np.unique(fy): near[y] = nd.maximum_filter(Fl[y], 5)
        prop = np.zeros_like(occ); base_ = np.zeros(g.shape, np.int16)
        for y, r in near.items():
            if y >= ny: continue
            for z, x in np.argwhere(occ[y] & r & ~(Fl[y] & body[y])):
                if any(Fl[t, z, x] for t in range(y + 1, min(y + 5, len(Fl))) if t - y <= 1): continue        # a step or a platform
                t = y
                while t < ny and occ[t, z, x] and t - y < 5: t += 1
                if t - y >= 4 or t - y >= 3 and t < ny and lid[t, z, x]: continue        # wall, pier, full height shelf
                prop[y:t, z, x] = True; base_[y:t, z, x] = y
        # the same rooms with nothing in them: only walls, that is bodies of 25 cells or more that are no props
        self.empty = np.zeros(len(F), int); self.piers = []
        for y, bl in blocked.items():
            w = bl & ~prop[y:y + 3].any(0) & ~(mass[y:y + 3].any(0) & ~body[y:y + 3].any(0)); lab, nl = nd.label(w, np.ones((3, 3))); sz = nd.sum(w, lab, range(1, nl + 1)) if nl else []; small = [i + 1 for i, q in enumerate(sz) if q < 25]; w &= ~np.isin(lab, small); k = fy == y; dist = nd.distance_transform_cdt(np.pad(~w, 1), 'chessboard')[1:-1, 1:-1]; self.empty[k] = np.maximum(dist[ix[k, 2], ix[k, 0]] - 1, clear[k])
            for i in small:
                z, x = np.nonzero(lab == i); c = np.array([x.mean() + .5, y, z.mean() + .5]) + W.lo
                if Fl[y][max(z.min() - 1, 0):z.max() + 2, max(x.min() - 1, 0):x.max() + 2].any() and all(np.abs(c - q[1]).max() > 1.5 for q in self.piers): self.piers.append((len(z), c))
        self.props = []; kind_ = np.array([hash(plain(q)) & 0x7fffffff for q in names])[g]
        lab = np.zeros(g.shape, int); cells = list(map(tuple, np.argwhere(prop))); left = set(cells)
        while left:
            c0 = left.pop(); q = [c0]; gr = [c0]
            while q:
                y, z, x = q.pop()
                for e in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                    e = (y + e[0], z + e[1], x + e[2])
                    if e in left and kind_[e] == kind_[c0]: left.remove(e); q.append(e); gr.append(e)
            G = np.array(gr); c = G.mean(0) + .5; self.props.append((names[g[c0]], len(gr), np.array([c[2], G[:, 0].min(), c[1]]) + W.lo, gr))
        # meshes: standing ones are props, hanging ones are lamps
        self.low = []; self.pieces = []; fx = {}; free = {}
        for (x, _, z), y, c in zip(ix, F[:, 1], clear):
            fx.setdefault((x, z), []).append(y)
            if c >= 1: free.setdefault((x, z), []).append(y)
        over = lambda x, z, y: any(q <= y - 1.8 and q > y - 4.5 for q in free.get((int(x - W.lo[0] // 1), int(z - W.lo[2] // 1)), []))
        row = []
        for s in m.get('scenery', []):
            v = np.concatenate([np.array(q['vertices'], float).reshape(-1, 8)[:, :3] for q in mapdata.mesh(s['mesh'])['groups']]); v = mapdata.turned(v, s.get('yaw', 0), s.get('pitch', 0), s.get('scale', 1), s['pos']); a, b = v.min(0), v.max(0); c = (a + b) / 2; self.pieces.append((s['mesh'], c, a, b)); r = max(1, int(max(b[0] - a[0], b[2] - a[2]) / 2) + 2); i = int(c[0] - W.lo[0] // 1), int(c[2] - W.lo[2] // 1); ys = [y for dx in range(-min(r, 6), min(r, 6) + 1) for dz in range(-min(r, 6), min(r, 6) + 1) for y in fx.get((i[0] + dx, i[1] + dz), []) if y <= a[1] + .6]
            if not ys: continue
            f = max(ys); t = 0 if b[0] - a[0] < b[2] - a[2] else 2; e = np.zeros(3); e[t] = .6
            if b[t] - a[t] < .45 and b[1] - a[1] > .8 and any(all(0 <= j < k for j, k in zip(q, (ny, nz, nx))) and body[tuple(q)] for q in (np.floor(c + g_ * e - W.lo).astype(int)[[1, 2, 0]] for g_ in (1, -1))): continue   # a picture or cloth on a wall
            if a[1] - f < .35 and b[1] - f > .2: row.append((s['mesh'], a, b))
            elif over(c[0], c[2], a[1]) and 1.8 <= a[1] - f < 4.5 and max(b[0] - a[0], b[2] - a[2]) < 12: self.low.append((s['mesh'], np.array([c[0], a[1], c[2]])))
        while row: # equal meshes at most 4 apart are one row of chairs, posts, ropes
            g_ = [row.pop()]; i = 0
            while i < len(g_):
                for q in [q for q in row if q[0] == g_[i][0] and np.maximum(q[1] - g_[i][2], g_[i][1] - q[2]).max() <= 4]: g_.append(q); row = [w for w in row if w is not q]
                i += 1
            c = np.mean([(a + b) / 2 for _, a, b in g_], 0); self.props.append((g_[0][0], len(g_), np.array([c[0], min(a[1] for _, a, _ in g_), c[2]]), None))
        hang = np.array([any(t in q for t in ('lantern', 'chain', 'candle', 'torch', 'bell', 'end_rod')) for q in names])[g] & ~prop
        for y, z, x in np.argwhere(hang):
            if y and hang[y - 1, z, x]: continue
            ys = [q for dx in (-1, 0, 1) for dz in (-1, 0, 1) for q in fx.get((x + dx, z + dz), []) if q <= y + .5]
            if ys and over(x + W.lo[0] + .5, z + W.lo[2] + .5, y + W.lo[1]) and 1.8 <= y - max(ys) + W.lo[1] < 4.5: self.low.append((names[g[y, z, x]], np.array([x, y, z]) + W.lo + .5))
        air = np.pad(W.opaque[g] == 0, 1, constant_values=False); self.seen = (sum(np.roll(air, k, ax)[1:-1, 1:-1, 1:-1].astype(int) for ax in range(3) for k in (1, -1)) > 0) & ~gone
        R = m.get('_rooms') or json.load(open(B.HERE + '/rooms_v2.json')).get(os.path.basename(d.folder)) or {}; self.rooms = {k: v if isinstance(v, dict) else {'box': v} for k, v in R.items()}; self.named = bool(R)
        if not R:
            A = 16; L = sorted(collections.Counter(np.round(F[:, 1]).astype(int).tolist()).items()); top = []
            for y, c in L:
                if c > max(60, len(F) * .05) and (not top or y - top[-1] >= 4): top.append(y)
            for i, y in enumerate(top or [int(F[0, 1])]):
                for z in range(int(self.a[2]), int(self.b[2]), A):
                    for x in range(int(self.a[0]), int(self.b[0]), A): self.rooms['y%d x%d z%d' % (y, x, z)] = {'box': [x, y, z, x + A - 1, (top[i + 1] - 2 if i + 1 < len(top) else y + 12), z + A - 1]}
    def measure(self, box=None):
        if box is None: k = np.ones(len(self.F), bool); isin = lambda p: True; a = np.zeros(3, int); b = np.array(self.W.g.shape)[[2, 0, 1]]
        else:
            lo, hi = np.minimum(box[:3], box[3:]), np.maximum(box[:3], box[3:]) + 1; k = ((self.F >= lo - (0, 1, 0)) & (self.F < hi)).all(1); isin = lambda p: bool(((np.array(p) >= lo - (0, .6, 0)) & (np.array(p) < hi)).all()); a, b = np.maximum(lo - 1 - self.lo, 0).astype(int), np.minimum(hi + 1 - self.lo, np.array(self.W.g.shape)[[2, 0, 1]]).astype(int)
        n = int(k.sum()); P = [p for p in self.props if isin(p[2])]; h = self.high[k]; ind = h[np.isfinite(h)]
        if box is None: q = np.unique(np.concatenate([self.W.g[y0:y0 + 1][self.seen[y0:y0 + 1]] for y0 in range(self.W.g.shape[0])]))
        else: s = np.s_[a[1]:b[1], a[2]:b[2], a[0]:b[0]]; q = np.unique(self.W.g[s][self.seen[s]])
        K = {plain(self.names[i]) for i in q}
        return dict(floor=n, open=100. * (self.clear[k] >= 2).sum() / max((self.empty[k] >= 2).sum(), 1), raw=100. * (self.clear[k] >= 2).mean() if n else 0, bare=100. * (self.empty[k] >= 2).mean() if n else 0, piers=sum(isin(q[1]) for q in self.piers), high=float(ind.mean()) if len(ind) else float('nan'), indoor=100. * len(ind) / max(n, 1), props=len(P), loose=100. * len(P) / max(n, 1), kinds=len(K), sets=sum(p[1] >= 4 for p in P), low=sum(isin(q[1]) for q in self.low), mesh=sum(isin(q[1]) for q in self.pieces), names=K, P=P)
def plan(o, title):
    from PIL import Image, ImageDraw
    U = 8; L = collections.Counter(np.round(o.F[:, 1]).astype(int).tolist()); keep = []
    for y in sorted(y for y, c in L.items() if c > max(60, len(o.F) * .05)):
        if not keep or y - keep[-1] >= 4: keep.append(y)
    keep = keep or [int(o.F[0, 1])]; ims = []; W_, D_ = int((o.b - o.a)[0]), int((o.b - o.a)[2]); col = {0: (214, 62, 52), 1: (236, 140, 60), 2: (178, 214, 120), 3: (112, 188, 112), 4: (70, 160, 120), 5: (52, 132, 130)}
    for i, y in enumerate(keep):
        im = Image.new('RGB', (W_ * U, D_ * U + 18), (52, 50, 60)); D = ImageDraw.Draw(im); up = keep[i + 1] if i + 1 < len(keep) else 999; X = lambda x, z: ((x - o.a[0]) * U, (z - o.a[2]) * U + 18)
        for (x, fy, z), c in zip(o.F, o.clear):
            if (y - 1.6 if i else -999) <= fy < up - 1.6: p = X(math.floor(x), math.floor(z)); D.rectangle((*p, p[0] + U - 1, p[1] + U - 1), fill=col[min(max(int(c), 0), 5)])
        for n, k, c, cells in o.props:
            if not (y - 1.6 if i else -999) <= c[1] < up - 1.6: continue
            if cells:
                for cy, cz, cx in cells: p = X(cx + o.lo[0], cz + o.lo[2]); D.rectangle((p[0] + 1, p[1] + 1, p[0] + U - 2, p[1] + U - 2), fill=(30, 30, 46) if k < 4 else (74, 70, 150))
            else: p = X(c[0], c[2]); D.ellipse((p[0] - 4, p[1] - 4, p[0] + 4, p[1] + 4), fill=(250, 240, 200), outline=(30, 30, 46))
        for n, c in o.low:
            if (y - 1.6 if i else -999) <= c[1] - 1.8 < up - 1.6: p = X(c[0], c[2]); D.line((p[0] - 3, p[1], p[0] + 3, p[1]), fill=(255, 255, 255)); D.line((p[0], p[1] - 3, p[0], p[1] + 3), fill=(255, 255, 255))
        for n, r in o.rooms.items() if o.named else ():
            q = r['box']
            if min(q[1], q[4]) - 1 <= y <= max(q[1], q[4]): p, e = X(min(q[0], q[3]), min(q[2], q[5])), X(max(q[0], q[3]) + 1, max(q[2], q[5]) + 1); D.rectangle((*p, e[0] - 1, e[1] - 1), outline=(255, 255, 255)); D.text((p[0] + 3, p[1] + 2), n, fill=(20, 20, 30))
        D.text((4, 3), '%s  y=%d' % (title, y), fill=(255, 255, 255)); ims.append(im)
    s = Image.new('RGB', (max(i.width for i in ims), sum(i.height + 6 for i in ims)), (20, 20, 26)); t = 0
    for i in ims: s.paste(i, (0, t)); t += i.height + 6
    return s
def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('--map', required=True); a.add_argument('--base', default='d8c105f'); a.add_argument('--rooms', action='store_true'); a.add_argument('--png'); a.add_argument('--strict', action='store_true'); a.add_argument('--props', help='list the loose props of a room, or "all"'); o = a.parse_args(); name = os.path.basename(mapdata.find(o.map)[0]); old = None
    if o.base != 'none':
        p = base(o.base, name)
        if p: old = Open(p); q0 = old.measure()
    ar = len(audit.analyse('test_arena')[5]['stand'][0]); new = Open(o.map); q = new.measure(); r = audit.Report(); same = lambda k, f: (f + ' (2.0.0: ' + f + ')') % (q[k], q0[k]) if old else f % q[k]; mus = name == 'museum'; print('== open %s%s' % (new.m.get('id', o.map), '   against ' + o.base if old else ''))
    r.line('INFO', 'loose props', same('loose', '%.1f per 100 m2') + '; %d props, nothing to compare with' % q['props']) if old is None else r.rule(q['loose'] <= q0['loose'] * .5 + 1e-9, 'loose props', same('loose', '%.1f per 100 m2') + '; %s props' % same('props', '%d') + ' (rule: half of before)'); r.rule(q['open'] >= 55, 'open floor', same('open', '%.0f%%') + ' of what the walls allow has 2 free blocks on every side (rule: 55); of all floor %s, empty rooms would have %s' % (same('raw', '%.0f%%'), same('bare', '%.0f%%'))); r.rule(q['high'] >= 6 or q['indoor'] < 10, 'ceiling', same('high', '%.1f') + ' mean height indoors (rule: 6); %s of the floor is indoors' % same('indoor', '%.0f%%') if q['indoor'] >= 1 else 'no floor under a roof')
    r.line('INFO', 'meshes', '%d placed, %d kinds' % (len(new.pieces), len({p[0] for p in new.pieces}))) if old is None else r.rule(len(new.pieces) < len(old.pieces) or not len(old.pieces), 'meshes', '%d placed, %d kinds%s (rule: fewer)' % (len(new.pieces), len({p[0] for p in new.pieces}), '  (2.0.0: %d, %d)' % (len(old.pieces), len({p[0] for p in old.pieces})) if old else '')); r.rule(not q['low'], 'low lamps', same('low', '%d') + ' lamps, bells, garlands hang lower than 4.5' + ('; ' + ', '.join('%s @ %s' % (n, audit.at(c)) for n, c in new.low[:5]) if new.low else ''))
    if name != 'desk': fp = int((new.b - new.a)[0] * (new.b - new.a)[2]); r.rule(fp >= 4104 and len(new.stand) >= 3 * ar, 'size', '%d m2, standing floor %.1f x the test arena (rules: 4104 and 3)' % (fp, len(new.stand) / ar))
    r.line('INFO', 'piers', same('piers', '%d') + ' free-standing piers and shelves from floor to ceiling height')
    r.line('INFO', 'kinds', same('kinds', '%d') + ' different blocks to be seen in the whole map'); R = [(n, v, new.measure(v['box'])) for n, v in new.rooms.items()]; R = [x for x in R if x[2]['floor'] >= 6]; bad = []
    for n, v, x in R:
        k = v.get('kind', 'side'); w = []
        if new.named:
            if k in ('main', 'gallery') and x['open'] < 70: w.append('open %.0f%% < 70' % x['open'])
            if k in ('main', 'gallery') and x['indoor'] > 50 and x['high'] < 6: w.append('ceiling %.1f < 6' % x['high'])
            if k == 'corridor' and x['indoor'] > 50 and x['high'] < 5: w.append('ceiling %.1f < 5' % x['high'])
            if x['kinds'] > (9 if k == 'gallery' else 14): w.append('%d kinds > %d' % (x['kinds'], 9 if k == 'gallery' else 14))
            if k == 'gallery' and old and x['loose'] > q0['loose'] * .2: w.append('loose %.1f > a fifth of before (%.1f)' % (x['loose'], q0['loose'] * .2))
        bad.append(w)
    if new.named: r.rule(not any(bad), 'rooms', '%d of %d rooms keep their rules' % (sum(not w for w in bad), len(bad)))
    else: r.line('INFO', 'rooms', 'no "_rooms" in map.json yet: areas of 16 x 16 below, rules for rooms not tested')
    if o.rooms:
        print('     %-22s %-8s %6s %6s %6s %7s %6s %5s %5s %5s %5s %5s   before: open loose kinds' % ('room', 'kind', 'floor', 'open', '(all)', 'ceiling', 'loose', 'kinds', 'sets', 'piers', 'low', 'mesh')); ob = {n: old.measure(v['box']) for n, v in old.rooms.items()} if old else {}
        for (n, v, x), w in zip(R, bad): b = ob.get(n); print('     %-22s %-8s %6d %5.0f%% %5.0f%% %7s %6.1f %5d %5d %5d %5d %5d   %s%s' % (n[:22], v.get('kind', 'side') if new.named else '', x['floor'], x['open'], x['raw'], 'sky' if x['indoor'] < 50 else '%.1f' % x['high'], x['loose'], x['kinds'], x['sets'], x['piers'], x['low'], x['mesh'], '%4.0f%% %5.1f %3d' % (b['open'], b['loose'], b['kinds']) if b else '-', '   ! ' + ', '.join(w) if w else ''))
    if o.props:
        for n, v, x in R:
            if o.props in ('all', n): print('  %s: %s\n     sees %s' % (n, ', '.join('%s%s @ %s' % (p[0], ' x%d' % p[1] if p[1] > 1 else '', audit.at(p[2])) for p in x['P']) or 'no props', ' '.join(sorted(x['names']))))
    if o.png:
        from PIL import Image
        I = [plan(old, 'before (%s)' % o.base)] if old else []; I.append(plan(new, 'now')); s = Image.new('RGB', (sum(i.width + 8 for i in I), max(i.height for i in I)), (20, 20, 26)); t = 0
        for i in I: s.paste(i, (t, 0)); t += i.width + 8
        os.makedirs(os.path.dirname(os.path.abspath(o.png)), exist_ok=True); s.save(o.png); print('     plan: %s  red 0, orange 1, light green 2, darker 3 and more free blocks; dark = loose prop, violet = set of 4 or more, cream dot = mesh, white cross = low lamp' % o.png)
    print('%d rules failed' % r.bad if r.bad else 'all rules pass'); sys.exit(1 if o.strict and r.bad else 0)
if __name__ == '__main__': main()
