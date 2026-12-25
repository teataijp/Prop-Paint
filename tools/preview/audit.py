#!/usr/bin/env python3
"""Checks a map against the safety and size rules of docs/design/Maps-V2.md and prints a compact report. How open and calm it is: open.py. Whether meshes fit: fit.py.
  audit.py --map museum [--png out/audit.png] [--strict]        PASS / WARN / FAIL per rule, positions are x,y,z in map coordinates
--png: floor plan with marks: red = no seeker can see it, orange = darker than 5, blue = only on hands and knees, violet = hiders only, white ring = choke point with one way out behind it, yellow = nothing within 3 blocks (no fault, just where it is empty).
--strict: exit code 1 when a rule fails."""
import argparse, collections, glob, math, os, sys
import numpy as np
import build as B, level, mapdata
from reach import BODIES
SPEED = 4.32 # blocks per second, a walking player
def groups(p, r=1.6):
    """Clusters of spots -> [(count, centre)], largest first."""
    left = {tuple(np.floor(q).astype(int)): q for q in p}; out = []
    while left:
        k, q = left.popitem(); g, st = [q], [k]
        while st:
            a = st.pop()
            for d in ((x, y, z) for x in (-1, 0, 1) for y in (-1, 0, 1) for z in (-1, 0, 1)):
                b = (a[0] + d[0], a[1] + d[1], a[2] + d[2])
                if b in left: g.append(left.pop(b)); st.append(b)
        g = np.array(g); c = g[np.argmin(((g - g.mean(0)) ** 2).sum(1))]; out.append((len(g), c))
    return sorted(out, key=lambda q: -q[0])
at = lambda c: ','.join('%g' % round(float(v), 1) for v in c)
def spots(l, n=6): return '; '.join('%d @ %s' % (k, at(c)) for k, c in l[:n]) + (' ...' if len(l) > n else '')
class Report:
    def __init__(self): self.bad = 0
    def line(self, state, name, text): self.bad += state == 'FAIL'; print('%-4s %-13s %s' % (state, name, text))
    def rule(self, ok, name, text, soft=False): self.line('PASS' if ok else 'WARN' if soft else 'FAIL', name, text)
def analyse(name):
    d = mapdata.load(name); m = d.m; W = level.World(d, mapdata.solids(m), [q['region'] for q in m.get('doors', [])]); p = m['play']; lo = np.minimum(p['from'], p['to']); hi = np.maximum(p['from'], p['to']) + 1; ban = [[*q['region']['from'], *[v + 1 for v in q['region']['to']]] for q in m.get('protected', [])]
    go = lambda s, w, h: W.reach([s], w, h, 1.2, [*lo, *hi], ban); s = max((q['pos'] for q in m['spawns']['hiders'][:6]), key=lambda s: len(go(s, .9, 2.7)[0])); return d, m, W, lo, hi, {n: go(s, w, h) for n, w, h in BODIES}
def key(a): return {(int(x // 1), int(round(y * 4)), int(z // 1)) for x, y, z in a.tolist()}
def names_at(d, q): n = [d.at(*(int(math.floor(v)) + (k if i == 1 else 0) for i, v in enumerate(q)))[0].split(':')[1] for k in (0, 1, 2)]; n = [v for v in n if v != 'air']; return 'stands in ' + n[0] if n else 'no way there'
def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('--map', required=True); a.add_argument('--png'); a.add_argument('--strict', action='store_true'); o = a.parse_args(); r = Report(); _, _, _, lo0, hi0, R0 = analyse('test_arena') # first: loading a map also picks its mesh folder
    d, m, W, lo, hi, R = analyse(o.map); hid, crawl, stand = (R[n][0] for n, _, _ in BODIES); print('== %s  %s' % (m.get('id', o.map), 'x'.join(str(v) for v in hi - lo)))
    # size
    fp, n0 = int((hi - lo)[0] * (hi - lo)[2]), len(R0['stand'][0]); r.rule(fp >= 4200, 'footprint', '%d m2 (rule: 4200)' % fp); r.rule(len(stand) >= 3 * n0, 'floor', '%d m2 for standing seekers, %.1f x the test arena (rule: 3); crawling %d, hiders %d' % (len(stand), len(stand) / n0, len(crawl), len(hid)))
    # everybody gets everywhere
    kh, kc, ks = key(hid), key(crawl), key(stand); miss = [q['pos'] for g in ('hiders', 'conversions', 'seekers') for q in m['spawns'].get(g, []) if not any((x, z) == (math.floor(q['pos'][0]), math.floor(q['pos'][2])) and abs(y - q['pos'][1]) < 1.3 for x, y, z in ((math.floor(a_), b_, math.floor(c_)) for a_, b_, c_ in (stand if g != 'hiders' else hid)))]
    r.rule(not miss, 'spawns', 'all connected with open doors' if not miss else 'not on reachable floor: ' + '; '.join('%s (%s)' % (at(q), names_at(d, q)) for q in miss[:6]))
    near = {(x + i, z + j, y) for x, y4, z in kc for y in ((y4 // 4) - 1, y4 // 4, y4 // 4 + 1) for i in (-1, 0, 1) for j in (-1, 0, 1)}; only = np.array([q for q in hid if (int(q[0] // 1), int(q[2] // 1), int(round(q[1] * 4)) // 4) not in near] or np.zeros((0, 3))); ns = {(x + i, z + j, y) for x, y4, z in ks for y in ((y4 // 4) - 1, y4 // 4, y4 // 4 + 1) for i in (-1, 0, 1) for j in (-1, 0, 1)}; low = np.array([q for q in crawl if (int(q[0] // 1), int(q[2] // 1), int(round(q[1] * 4)) // 4) not in ns] or np.zeros((0, 3)))
    g = groups(only); r.rule(not g or g[0][0] < 12, 'hiders only', 'no place out of seekers\' reach' if not g else '%d spots no seeker comes near: %s' % (len(only), spots(g)), True); g = groups(low); r.line('INFO', 'crawlspaces', '%d spots only on hands and knees: %s' % (len(low), spots(g)) if g else 'none')
    # light
    bl, sl = W.light(); t = m.get('time', 6000); day = 0 if t < 12000 or t > 23500 else min(11, (t - 12000) // 150) if t < 13700 else 11; sky = np.maximum(0, sl.astype(int) - day - (3 if m.get('weather') == 'rain' else 5 if m.get('weather') == 'thunder' else 0) * (day == 0)); L = np.maximum(bl, sky); ix = np.floor(hid + (0, .3, 0) - W.lo).astype(int); top = np.array(W.g.shape)[[2, 0, 1]] - 1; ix = np.clip(ix, 0, top); lv = L[ix[:, 1], ix[:, 2], ix[:, 0]]; dark = hid[lv < 5]; h_ = np.bincount(lv, minlength=16)
    r.rule(not len(dark), 'light', 'darkest floor %d, spots per level 0-4:%d 5-7:%d 8-11:%d 12-15:%d%s' % (lv.min(), h_[:5].sum(), h_[5:8].sum(), h_[8:12].sum(), h_[12:].sum(), '; below 5: ' + spots(groups(dark)) if len(dark) else ''))
    # one way in, one way out
    s, w = W.pockets(*R['stand'], 1.6, 20); pk = []; used = []
    for i in np.argsort(-s):
        if s[i] < 20 or len(pk) >= 40: break
        c = stand[w[i]]
        if s[i] < len(stand) * .5 and all(np.linalg.norm(stand[i] - u) > 7 for u in used): pk.append((int(s[i]), stand[i])); used.append(stand[i])
    r.rule(not pk, 'dead ends', 'no part of 20 spots or more hangs on a single passage' if not pk else 'one passage holds back: ' + spots(pk, 8), True)
    # props: blocks that stand out of floor and wall
    g_ = W.g; air = np.pad(W.opaque[g_] == 0, 1, constant_values=True); open_ = sum(np.roll(air, k, ax)[1:-1, 1:-1, 1:-1].astype(int) for ax in range(3) for k in (1, -1)); full = W.opaque[g_] > 0; names = np.array([n.split(':')[1] for n, _ in W.keys]); quiet = np.array([n in ('air', 'cave_air', 'water', 'lava', 'barrier', 'light', 'structure_void', 'short_grass', 'tall_grass', 'dirt_path', 'farmland', 'glass', 'snow') for n in names]); prop = ~quiet[g_] & (g_ > 0) & (~full & (open_ >= 1) | full & (open_ >= 3)); py, pz, px = np.nonzero(prop); P = np.column_stack([px, py, pz]) + W.lo
    inside = ((P >= lo) & (P < hi)).all(1); near2 = np.zeros((g_.shape[2], g_.shape[1], g_.shape[0]), bool); q = np.floor(stand - W.lo).astype(int)
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            for dy in range(-1, 4): c = np.clip(q + (dx, dy, dz), 0, top); near2[c[:, 0], c[:, 2], c[:, 1]] = True
    c = P - W.lo; inside &= near2[c[:, 0], c[:, 2], c[:, 1]]; P = P[inside]; nm = names[g_[py, pz, px]][inside]; fam = collections.Counter(nm)
    # empty walks: distance through spots without props, corners or choices around them
    C = np.zeros((g_.shape[2], g_.shape[1], g_.shape[0]), np.int32); np.add.at(C, tuple((P - W.lo)[:, [0, 2, 1]].T), 1); S = C.cumsum(0).cumsum(1).cumsum(2); S = np.pad(S, ((1, 0), (1, 0), (1, 0)))
    def count(q, a, b): i, j = np.clip(q + a, 0, top + 1), np.clip(q + b + 1, 0, top + 1); f = lambda x, z, y: S[x, z, y]; return f(j[:, 0], j[:, 2], j[:, 1]) - f(i[:, 0], j[:, 2], j[:, 1]) - f(j[:, 0], i[:, 2], j[:, 1]) - f(j[:, 0], j[:, 2], i[:, 1]) + f(i[:, 0], i[:, 2], j[:, 1]) + f(i[:, 0], j[:, 2], i[:, 1]) + f(j[:, 0], i[:, 2], i[:, 1]) - f(i[:, 0], i[:, 2], i[:, 1])
    busy = count(q, np.array([-3, -1, -3]), np.array([3, 3, 3])) >= 3; nb = R['stand'][1]; dist = np.where(busy, 0, 10 ** 6); fr = list(np.nonzero(busy)[0]); k = 0; und = [[] for _ in range(len(stand))]
    for i in range(len(stand)):
        for j in nb[i]:
            if j >= 0: und[i].append(j); und[j].append(i)
    while fr:
        k += 1; nx = []
        for i in fr:
            for j in und[i]:
                if dist[j] > k: dist[j] = k; nx.append(j)
        fr = nx
    e = np.nonzero((dist < 10 ** 6) & (dist > 1))[0]; em = groups(stand[e]); far = int(dist[e].max()) if len(e) else 0; sec = 2 * far / SPEED; wc = stand[e[np.argmax(dist[e])]] if len(e) else None
    r.rule(sec <= 14, 'empty walk', 'longest %.1f s with nothing within 3 blocks (a view or a goal should fill more than 14)%s; empty floor %.0f%%' % (sec, ' around ' + at(wc) if wc is not None else '', 100 * (~busy).mean()), True)
    # what hiders can be, per area
    A = 16; nxA, nzA = [int(math.ceil((hi - lo)[i] / A)) for i in (0, 2)]; cell = collections.defaultdict(collections.Counter); fl = collections.Counter((int((x - lo[0]) // A), int((z - lo[2]) // A)) for x, _, z in stand)
    for (x, _, z), n in zip(P, nm): cell[(int((x - lo[0]) // A), int((z - lo[2]) // A))][n] += 1
    famof = lambda c: sum(v >= 3 for v in c.values()); weak = [(i, j) for (i, j), n in fl.items() if n >= 40 and famof(cell[(i, j)]) < 1]; r.rule(not weak, 'families', '%d props of %d kinds, %d kinds with 8 or more; most: %s' % (len(P), len(fam), sum(v >= 8 for v in fam.values()), ', '.join('%s %d' % q for q in fam.most_common(8))) + ('; not one set of 3 equal blocks to hide among near ' + ', '.join('%d,%d' % (lo[0] + i * A + A // 2, lo[2] + j * A + A // 2) for i, j in weak[:6]) if weak else ''), True)
    print('     props / families per %d x %d area (north on top, x from %d, z from %d), . = no floor' % (A, A, lo[0], lo[2]))
    for j in range(nzA): print('       ' + ' '.join(('%4d/%-2d' % (sum(cell[(i, j)].values()), famof(cell[(i, j)]))) if fl[(i, j)] else '   .   ' for i in range(nxA)))
    # nowhere to be found
    eyes = np.vstack([stand + (0, 2.43, 0), crawl + (0, .7, 0)]); seen = W.sight(hid, eyes); none = hid[seen == 0]; few = int(((seen > 0) & (seen < 6)).sum()); r.rule(not len(none), 'in sight', 'every hider spot is seen from somewhere legal; %d spots from fewer than 6 places' % few if not len(none) else '%d hider spots no seeker can see: %s' % (len(none), spots(groups(none))))
    # meshes
    sc = m.get('scenery', []); Q = {s['mesh']: sum(len(g['vertices']) // 32 for g in mapdata.mesh(s['mesh'])['groups']) for s in sc}; tot = sum(Q[s['mesh']] for s in sc)
    if sc:
        pos = np.array([s['pos'] for s in sc], float); wq = np.array([Q[s['mesh']] for s in sc]); best = (0, None); BB = []
        for s in sc: v = np.concatenate([np.array(g['vertices'], float).reshape(-1, 8)[:, :3] for g in mapdata.mesh(s['mesh'])['groups']]); a_, b_ = v.min(0), v.max(0); f_ = np.array([(i, j, k) for i in (.1, .9) for j in (.1, .9) for k in (.1, .9)] + [(.5, .5, .5)]); BB.append(mapdata.turned(a_ + (b_ - a_) * f_, s.get('yaw', 0), s.get('pitch', 0), s.get('scale', 1), s['pos']))
        BB = np.array(BB); W2 = level.World(d, (), [q_['region'] for q_ in m.get('doors', [])])
        for e_ in stand[::max(1, len(stand) // 120)]:
            v = pos - (e_ + (0, 2.4, 0)); n = np.linalg.norm(v[:, [0, 2]], axis=1); ok = (W2.sight(BB.reshape(-1, 3) - (0, .4, 0), np.array([e_ + (0, 2.43, 0)]), 100, 1).reshape(len(sc), -1) > 0).any(1) | (n < 4)
            for k in range(8): an = k * math.tau / 8; q_ = int(wq[ok & ((n < 5) | ((v[:, 0] * math.cos(an) + v[:, 2] * math.sin(an)) > .57 * n))].sum()); best = max(best, (q_, at(e_)), key=lambda x: x[0])
        big = [(k, v) for k, v in Q.items() if v > 3000]; r.rule(tot <= 150000 and best[0] <= 40000 and not big, 'quads', '%d in %d meshes of %d kinds (rule: 150000), up to %d in view at %s (rule: 40000)%s' % (tot, len(sc), len(Q), *best, '; over 3000: ' + ', '.join('%s %d' % b for b in big) if big else ''))
        # touchable surface: block faces against mesh faces within reach of a standing player
        reach_ = np.zeros_like(near2)
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for dy in (-1, 0, 1, 2): c = np.clip(q + (dx, dy, dz), 0, top); reach_[c[:, 0], c[:, 2], c[:, 1]] = True
        rr = reach_.transpose(2, 1, 0); bf = int((open_ * (g_ > 0) * ~quiet[g_] * rr).sum()); mf = 0.
        for s in sc:
            for gr in mapdata.mesh(s['mesh'])['groups']:
                v = np.array(gr['vertices'], float).reshape(-1, 4, 8)[..., :3]; v = mapdata.turned(v, s.get('yaw', 0), s.get('pitch', 0), s.get('scale', 1), s['pos']); ar = np.linalg.norm(np.cross(v[:, 1] - v[:, 0], v[:, 2] - v[:, 0]), axis=1) / 2 + np.linalg.norm(np.cross(v[:, 2] - v[:, 0], v[:, 3] - v[:, 0]), axis=1) / 2; c = np.floor(v.mean(1) - W.lo).astype(int); ok = ((c >= 0) & (c <= top)).all(1); c = np.clip(c, 0, top); mf += float((ar * (ok & reach_[c[:, 0], c[:, 2], c[:, 1]])).sum())
        sh = bf / (bf + mf + 1e-9); r.rule(sh >= .85, 'blocks', '%.0f%% of the surface in reach is ordinary blocks (rule: 85)' % (100 * sh))
    else: r.line('INFO', 'meshes', 'no scenery yet')
    n = os.path.basename(d.folder); by = sum(os.path.getsize(f) for g in (d.folder + '/**/*', mapdata.ASSETS + '/scenery/%s/*' % n, mapdata.ASSETS + '/textures/scenery/%s/*' % n) for f in glob.glob(g, recursive=True) if os.path.isfile(f)) / 2 ** 20; r.rule(by <= 6, 'files', '%.1f MB (rule: 6)' % by)
    if o.png:
        import render; from PIL import Image, ImageDraw
        S_ = max(600, min(1400, int(max(hi - lo) * 11))); c = (lo + hi) / 2; H = max(hi[2] - lo[2], hi[0] - lo[0]) + 4; sc_ = render.Scene().add_map(o.map); a_, b_ = sc_.bounds(); ys = np.round(stand[:, 1]).astype(int); levels = [y for y, n in collections.Counter(ys.tolist()).most_common() if n > max(60, len(stand) * .06)]; keep = []
        for y in sorted(levels):
            if not keep or y - keep[-1] >= 3: keep.append(y)
        keep = keep or [int(ys[0])]; ims = []
        for i, y in enumerate(keep):
            f = '%s_%d.png' % (os.path.splitext(o.png)[0], y); sc_.shoot([(f, (c[0], b_[1] + 40, c[2], c[0], 0, c[2] - .001, -H), y + 3)], (S_, S_), 5500, bool(os.environ.get('FAST'))); im = Image.open(f).convert('RGB').resize((S_, S_), Image.LANCZOS); D = ImageDraw.Draw(im, 'RGBA'); X = lambda x, z: ((x - c[0]) / H * S_ + S_ / 2, (z - c[2]) / H * S_ + S_ / 2); u = S_ / H; up = keep[i + 1] if i + 1 < len(keep) else 999
            def mark(pts, col, k=.5):
                for q_ in pts:
                    if (y if i else -999) - .6 <= q_[1] < up - .6: x, z = X(q_[0], q_[2]); D.rectangle((x - u * k, z - u * k, x + u * k, z + u * k), fill=col)
            mark(stand[(dist > 1)], (255, 220, 40, 110)); mark(low, (40, 110, 255, 120)); mark(only, (170, 60, 255, 170)); mark(dark, (255, 140, 0, 170), .35); mark(none, (255, 0, 30, 220), .3)
            for k, q_ in pk:
                if (y if i else -999) - .6 <= q_[1] < up - .6: x, z = X(q_[0], q_[2]); D.ellipse((x - u * 1.6, z - u * 1.6, x + u * 1.6, z + u * 1.6), outline=(255, 255, 255, 255), width=3); D.text((x + 4, z - 5), str(k), fill=(255, 255, 255, 255))
            D.text((8, 8), '%s  level y=%d' % (o.map, y), fill=(0, 0, 0, 255)); im.save(f); ims.append(f)
        print('     pictures: ' + ' '.join(ims))
    print('%d rules failed' % r.bad if r.bad else 'all rules pass'); sys.exit(1 if o.strict and r.bad else 0)
if __name__ == '__main__': main()
