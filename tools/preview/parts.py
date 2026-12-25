#!/usr/bin/env python3
"""Parts of a mesh that hang in the air. fit.py asks whether a piece touches anything at all; this asks it for every connected part of a piece.
  parts.py --map museum [--gap .06]        every part that is further than --gap from the rest of its mesh, from blocks and from other meshes
A hint for your eyes, not a verdict: the ring of a planet and the hands of a clock may keep their distance, a hand without an arm may not."""
import argparse, collections
import numpy as np
from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
import fit; from fit import L, p_, d64, D_
_parts = {}
def dist(a, b, far): r = np.zeros(10); L.pair(len(a), p_(a), len(b), p_(b), D_(far), D_(0), D_(.005), 0, p_(r)); return r[4]
def parts(name, T):
    """Masks of the triangles that hang together: common corners, or closer than .03."""
    if name not in _parts:
        u, ix = np.unique(np.round(T.reshape(-1, 3), 3), axis=0, return_inverse=True); ix = ix.reshape(-1, 3); c = connected_components(coo_matrix((np.ones(len(ix) * 2), (np.r_[ix[:, 0], ix[:, 1]], np.r_[ix[:, 1], ix[:, 2]])), (len(u),) * 2), False)[1][ix[:, 0]]
        ids = np.unique(c); P = [d64(T[c == i]) for i in ids]; lo, hi = (np.array([f(q.reshape(-1, 3), 0) for q in P]) for f in (np.min, np.max)); up = list(range(len(P)))
        def root(a):
            while up[a] != a: a = up[a]
            return a
        for i in range(len(P)):
            for j in range(i + 1, len(P)):
                if root(i) != root(j) and not (lo[i] > hi[j] + .03).any() and not (lo[j] > hi[i] + .03).any() and dist(P[i], P[j], .03) <= .03: up[root(j)] = root(i)
        g = collections.defaultdict(list); [g[root(i)].append(ids[i]) for i in range(len(P))]; _parts[name] = [np.isin(c, q) for q in g.values()]
    return _parts[name]
def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('--map', required=True); a.add_argument('--gap', type=float, default=.06); o = a.parse_args(); F = fit.Fit(o.map); seen = set(); n = 0; print('== parts', F.m.get('id', o.map))
    for p in F.P:
        if p.what != 'mesh' or p.name in seen or F.beyond((p.lo + p.hi) / 2): continue
        seen.add(p.name); C = parts(p.name, p.T)
        for k in C if len(C) > 1 else ():
            t = d64(p.rest[k]); b = t.reshape(-1, 3); lo, hi = b.min(0), b.max(0)
            if p.light[k].all() or len(F.touch(t, .03, True)[0]): continue
            g = dist(t, d64(p.rest[~k]), 2.)
            if g > o.gap and not any(q is not p and q.what == 'mesh' and (q.a < hi + .05).all() and (q.b > lo - .05).all() and dist(t, q.rest, .05) <= .05 for q in F.P): n += 1; print('  %-28s %s big, %s away  [%s]' % (p.name, ' x '.join('%.2f' % v for v in hi - lo), '%.2f' % g if g < 99 else 'more than 2', ','.join('%.2f' % v for v in (lo + hi) / 2)))
    print('%d loose parts' % n)
if __name__ == '__main__': main()
