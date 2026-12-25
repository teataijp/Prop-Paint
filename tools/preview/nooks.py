#!/usr/bin/env python3
"""Hiding places a seeker cannot hit, and places nobody gets out of.
  nooks.py --map museum
A hider can lock itself 4.5 blocks away, let go there and stand on a ledge no jump reaches. This follows those hops, then asks for every cell a block (or a flower pot)
can be locked into whether a bullet from a seeker's eye, standing or prone, reaches it. Ropes and the free block around pictures hold seekers back; glass stops bullets."""
import argparse, ctypes, os, subprocess, sys, collections
import numpy as np
import build as B, level, mapdata
from audit import groups, at
p_, f_ = level.p_, level.f_
def lib():
    so = B.ROOT + '/out/preview/nooks.so'; src = [B.HERE + '/nooks.c', B.HERE + '/level.c']
    if not os.path.exists(so) or os.path.getmtime(so) < max(map(os.path.getmtime, src)): os.makedirs(os.path.dirname(so), exist_ok=True); subprocess.run(['gcc', '-O3', '-march=native', '-w', '-shared', '-fPIC', '-o', so, src[0], '-lm'], check=True)
    l = ctypes.CDLL(so); l.drop.restype = ctypes.c_float; l.world.restype = ctypes.c_void_p; return l
L = lib(); level._l = L
def ropes(m):
    """What only seekers bump into: ropes, and one block around each picture down to the floor (3 at most)."""
    out = [[*np.minimum(r['from'], r['to']), *np.maximum(r['from'], r['to'])] for r in m.get('ropes', [])]
    for c in m.get('canvases', []):
        x, y, z = c['corner']; f = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}[c['facing']]; r = {'north': (-1, 0), 'south': (1, 0), 'west': (0, 1), 'east': (0, -1)}[c['facing']]
        X = [x - r[0], x + r[0] * (c['w'] + 1), x + f[0]]; Z = [z - r[1], z + r[1] * (c['w'] + 1), z + f[1]]; out.append([min(X), y - 3, min(Z), max(X), y + c['h'] + 1, max(Z)])
    return out
def triangles(m, still=True):
    """Drawn triangles of the scenery that stands still, without glass and holed cloth, and the piece each belongs to."""
    out, who = [], []
    for i, q in enumerate(m.get('scenery', [])):
        if q.get('motion'): continue
        for g in mapdata.mesh(q['mesh'])['groups']:
            if g.get('mode', 'solid') in ('translucent', 'cutout'): continue
            v = mapdata.turned(np.array(g['vertices'], float).reshape(-1, 4, 8)[..., :3], q.get('yaw', 0), q.get('pitch', 0), q.get('scale', 1), q['pos']); t = np.concatenate([v[:, [0, 1, 2]], v[:, [0, 2, 3]]]); out.append(t); who += [i] * len(t)
    return np.vstack(out) if out else np.zeros((0, 3, 3)), np.array(who, int)
def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('--map', required=True); o = a.parse_args(); d = mapdata.load(o.map); m = d.m; so = mapdata.solids(m); doors = [q['region'] for q in m.get('doors', [])]
    p = m['play']; lo = np.minimum(p['from'], p['to']); hi = np.maximum(p['from'], p['to']) + 1; box = [*lo, *hi]; ban = [[*q['region']['from'], *[v + 1 for v in q['region']['to']]] for q in m.get('protected', [])]
    X, Y, Z = lo - 1; x, y, z = hi + 1; Y += 1; shell = [(X, Y, Z, X + 1, y, z), (x - 1, Y, Z, x, y, z), (X, Y, Z, x, y, Z + 1), (X, Y, z - 1, x, y, z), (X, y - 1, Z, x, y, z)] # the invisible limits stop bodies, not bullets
    W = level.World(d, so + shell, doors); S = level.World(d, so + shell + ropes(m), doors); sh = level.World(d, so, doors); names = [n.split(':')[1] for n, _ in W.keys]; sh.clear[:] = [n in ('barrier', 'light') for n in names]; T = level.World(d, so + shell, doors); T.clear[:] = 0 # hands do not go through glass
    eyes = []; more = []; seeds = [q['pos'] for q in m['spawns']['conversions']]; print('== %s' % m['id'])
    for n, w, h, e in (('standing', .9, 2.7, 2.43), ('crawling', .9, .9, .7)):
        r, nb = S.reach(seeds, w, h, 1.2, box, ban); eyes.append(r + (0, e, 0))
        for q in [(i, 0, j) for i in (-.3, 0, .3) for j in (-.3, 0, .3)] + [(0, 1.1, 0)] * (h > 1): # off the middle of the cell, and in a jump
            v = np.ascontiguousarray(r + q - W.lo, np.float32); ok = np.zeros(len(v), np.uint8); L.fits(S.w, len(v), p_(v), f_(w), f_(h), p_(ok)); more.append((r + q)[ok > 0] + (0, e, 0))
        s0 = np.nonzero(np.abs(r - np.floor(seeds[0]) - .5)[:, [0, 2]].max(1) < .1)[0].astype(np.int32); ok = np.zeros(len(r), np.uint8); L.back(len(r), p_(nb), len(s0), p_(s0), p_(ok)); t = r[ok == 0]
        print('%-9s %d spots; no way back from %d: %s' % (n, len(r), len(t), '; '.join('%d @ %s' % (k, at(c)) for k, c in groups(t)[:14])))
    eyes = np.vstack(eyes); more = np.ascontiguousarray(np.vstack(more) - W.lo, np.float32)
    empty = np.array([n in ('air', 'cave_air', 'void_air', 'light', 'water') for n in names], np.uint8); lk = np.zeros(W.g.shape, np.uint8); of = np.array([*W.lo, *W.lo], np.float32); pl = np.array(box, np.float32) - of; bn = np.ascontiguousarray(np.array(ban or np.zeros((0, 6)), np.float32).reshape(-1, 6) - of)
    seeds = [q['pos'] for q in m['spawns']['hiders']]; walk = None; done = set()
    for k in range(40):
        r, nb = W.reach(seeds, .45, .9, 1.2, box, ban); walk = r if walk is None else walk
        new = np.array([q for q in r.tolist() if tuple(q) not in done]); done |= {tuple(q) for q in r.tolist()}
        if not len(new): break
        q = np.ascontiguousarray(new - W.lo, np.float32); before = (lk & 63) > 0; L.locks(T.w, len(q), p_(q), f_(.81), f_(4.5), p_(empty), p_(pl), len(bn), p_(bn), p_(lk)); y, z, x = np.nonzero(((lk & 63) > 0) & ~before); add = []
        for i, j, l in zip(x, y, z):
            f = L.drop(W.w, f_(i + .5), f_(j), f_(l + .5), f_(.45), f_(.9))
            q = (i + .5 + W.lo[0], f + W.lo[1], l + .5 + W.lo[2])
            if f >= 0 and not any(b[0] <= q[0] < b[3] and b[1] <= q[1] < b[4] and b[2] <= q[2] < b[5] for b in ban): add.append(q)
        seeds = list(seeds) + add
    have = {(int(q[0] // 1), round(q[1] * 2), int(q[2] // 1)) for q in walk.tolist()}; far = np.array([q for q in done if (int(q[0] // 1), round(q[1] * 2), int(q[2] // 1)) not in have] or np.zeros((0, 3)))
    print('hiders    %d spots on foot, %d more by locking and letting go: %s' % (len(walk), len(far), '; '.join('%d @ %s' % (k, at(c)) for k, c in groups(far)[:24])))
    y, z, x = np.nonzero((lk & 63) > 0); bits = lk[y, z, x]; C = np.stack([x, y, z], 1).astype(np.float32); E = np.ascontiguousarray(eyes - W.lo, np.float32); E = np.ascontiguousarray(E[np.random.default_rng(1).permutation(len(E))])
    def hit(w, C, a, b, E=E): b_ = np.ascontiguousarray(np.hstack([C + np.array(a, np.float32), C + np.array(b, np.float32)]), np.float32); s = np.zeros(len(C), np.int32); f = np.zeros(len(C), np.int32); b_ = b_.reshape(-1, 6); L.hits(w.w, len(C), p_(b_), len(E), p_(E), f_(56), 6, p_(s), p_(f)); return s, f
    for n, bit, a, b in (('block', 64, (0, 0, 0), (1, 1, 1)), ('pot', 128, (.3125, 0, .3125), (.6875, .375, .6875))):
        c = C[(bits & bit > 0) & ((bits & 1 > 0) | (bit == 64))]; s, _ = hit(sh, c, a, b); bad = c[s == 0]; bad = bad[hit(sh, bad, a, b, more)[0] == 0] if len(bad) else bad; g = hit(W, bad, a, b)[0] if len(bad) else np.zeros(0)
        print('%-9s %d cells to lock into; never hit %d (seen through glass %d): %s' % (n, len(c), len(bad), int((g > 0).sum()), '; '.join('%d @ %s%s' % (k, at(q), '') for k, q in groups(bad + W.lo + .0)[:30]))); few = c[(s > 0) & (s < 6)]; print('          hit from fewer than 6 of %d eyes: %d: %s' % (len(E), len(few), '; '.join('%d @ %s' % (k, at(q)) for k, q in groups(few + W.lo)[:12]))); print('          buried (no free side at all): %d' % int((s < 0).sum()))
    # what is drawn against what stops a body or a bullet
    t, who = triangles(m); tri = np.ascontiguousarray((t - W.lo).reshape(-1, 9), np.float32)
    if not len(tri): return
    L.quads.restype = ctypes.c_void_p; Q = ctypes.c_void_p(L.quads(W.w, len(tri), p_(tri))); C_ = C[bits & 64 > 0]; b_ = np.ascontiguousarray(np.hstack([C_, C_ + 1]), np.float32); s = np.zeros(len(C_), np.int32); L.sees(sh.w, Q, len(b_), p_(b_), len(E), p_(E), f_(56), p_(s)); bad = C_[s == 0]
    print('drawn     %d blocks nobody sees behind or inside meshes: %s' % (len(bad), '; '.join('%d @ %s' % (k, at(q)) for k, q in groups(bad + W.lo)[:20])))
    rng = np.random.default_rng(3); n = 400000; o_ = E[rng.integers(len(E), size=n)]; c = tri.reshape(-1, 3, 3).mean(1)[rng.integers(len(tri), size=n)]; near = np.linalg.norm(c - o_, axis=1) < 24; o_, c = np.ascontiguousarray(o_[near]), c[near]; c = np.ascontiguousarray(o_ + (c - o_) * 1.3, np.float32)
    B_ = level.World(d, (), doors); B_.clear[:] = sh.clear; e_ = level.World(B.Build(), ()) if 0 else None; box_, pic = np.zeros(len(c), np.float32), np.zeros(len(c), np.float32); only = level.World(d, so, doors); only.clear[:] = sh.clear; L.gaps(B_.w, only.w, Q, len(c), p_(o_), p_(c), p_(box_), p_(pic))
    air = (box_ < 900) & (pic - box_ > .6); ghost = (pic < 900) & (box_ - pic > .6); names_ = [q['mesh'] for q in m['scenery']]; mids = [np.array(q['pos']) - W.lo for q in m['scenery']]
    for label, k, l in (('stopped in the air by', air, box_), ('through', ghost, pic)):
        hit_ = o_[k] + (c[k] - o_[k]) / np.linalg.norm(c[k] - o_[k], axis=1)[:, None] * l[k][:, None]; cnt = collections.Counter(); all_ = tri.reshape(-1, 3, 3).mean(1)
        for h_ in hit_[:4000]: cnt[names_[who[np.argmin(((all_ - h_) ** 2).sum(1))]]] += 1
        print('bullets   %-22s meshes in %.2f%% of %d looks at them: %s' % (label, 100 * k.sum() / max(1, ((pic < 900) | (box_ < 900)).sum()), len(c), ', '.join('%s %d' % q for q in cnt.most_common(12))))
if __name__ == '__main__': main()
