#!/usr/bin/env python3
"""Cells inside a mesh where a hider could lock itself and vanish: nooks.py leaves out moving pieces, this one looks into every piece.
  inside.py --map museum        lists free cells that lie wholly within a mesh, are not taken by its body and are in reach of a hider
Cure: give the mesh a body, or put a barrier block into the cell when the piece moves (nobody can lock into one)."""
import argparse
import numpy as np
import fit, level, mapdata
from fit import L, p_, d64
def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('--map', required=True); F = fit.Fit(a.parse_args().map); m, d = F.m, F.d; sol = np.array(mapdata.solids(m) or np.zeros((0, 6))); W = level.World(d, sol, [q['region'] for q in m.get('doors', [])])
    p = m['play']; lo, hi = np.minimum(p['from'], p['to']), np.maximum(p['from'], p['to']) + 1; ban = [[*q['region']['from'], *[v + 1 for v in q['region']['to']]] for q in m.get('protected', [])]; hid = W.reach([m['spawns']['hiders'][0]['pos']], .45, .9, 1.2, [*lo, *hi], ban)[0] + (0, .8, 0); n = 0; print('== inside', m['id'])
    for q in F.P:
        if q.what != 'mesh' or q.light.all(): continue
        i, j = np.floor(np.maximum(q.lo, lo)).astype(int), np.ceil(np.minimum(q.hi, hi)).astype(int); C = np.array([(x, y, z) for x in range(i[0], j[0]) for y in range(i[1], j[1]) for z in range(i[2], j[2]) if d.at(x, y, z)[0].split(':')[1] in ('air', 'light')]).reshape(-1, 3) + .5
        C = C[[not ((sol[:, :3] < c + .45) & (sol[:, 3:] > c - .45)).all(1).any() for c in C]] if len(C) else C
        if not len(C): continue
        T = d64(q.rest[~q.light]); ok = np.ones(len(C), bool)
        for k in np.array(np.meshgrid(*[(-.42, .42)] * 3)).reshape(3, -1).T: c = d64(C + k); w = np.zeros(len(c)); L.winding(len(T), p_(T), len(c), p_(c), p_(w)); ok &= w > .5
        for c in C[ok]:
            if (np.linalg.norm(hid - c, axis=1) < 4.6).any(): n += 1; print('  %s hides %s' % (q.name, ','.join('%d' % v for v in np.floor(c))))
    print('FAIL: %d cells to vanish in' % n if n else 'PASS: nobody can vanish inside a mesh')
if __name__ == '__main__': main()
