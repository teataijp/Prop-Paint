#!/usr/bin/env python3
"""Level design check: which floor spots a body of a given size can walk, climb, step or jump to. Collision boxes of scenery meshes count.
  reach.py --map museum [--from x,y,z]      spots for the three bodies of the game: hider .45x.9, crawling seeker .9x.9, standing seeker .9x2.7
From Python: reach(build, start, width, height) -> set of (x, z, feet y); more in level.World. Bodies move between cell centres, climb at most a jump (1.2 blocks) and may drop."""
import argparse
import level
BODIES = (('hider', .45, .9), ('crawl', .9, .9), ('stand', .9, 2.7))
def reach(b, start, w=.9, h=2.7, box=None, jump=1.2, solids=()):
    """box: (x0, z0, x1, z1) limits."""
    W = level.World(b, solids); p = None if box is None else (box[0], W.lo[1], box[1], box[2], W.lo[1] + W.g.shape[0], box[3]); s, _ = W.reach([start], w, h, jump, p); return {(float(x), float(z), round(float(y), 4)) for x, y, z in s}
if __name__ == '__main__':
    import mapdata
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('--map', required=True); a.add_argument('--from', dest='at'); o = a.parse_args(); d = mapdata.load(o.map); m = d.m; W = level.World(d, mapdata.solids(m), [q['region'] for q in m.get('doors', [])]); p = m.get('play') or m['bounds']; p = [*p['from'], *[v + 1 for v in p['to']]]
    s = [list(map(float, o.at.split(',')))] if o.at else [q['pos'] for q in m['spawns']['hiders'][:1]] if 'spawns' in m else [m['markers']['spawn']['pos']]
    for n, w, h in BODIES: r, _ = W.reach(s, w, h, 1.2, p, [[*q['region']['from'], *[v + 1 for v in q['region']['to']]] for q in m.get('protected', [])]); print('%-6s %.2f x %.2f  %6d spots  y %s' % (n, w, h, len(r), ', '.join('%g:%d' % (y, (r[:, 1].round(2) == y).sum()) for y in sorted(set(r[:, 1].round(2).tolist()), key=lambda y: -(r[:, 1].round(2) == y).sum())[:8])))
