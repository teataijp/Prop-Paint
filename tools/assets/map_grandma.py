#!/usr/bin/env python3
"""Generates Grandma's House, V3: six calm rooms at one scale, 1 block = 10 cm of Grandma's world.
  map_grandma.py            writes the package (structures, manifest, preview)      map_grandma.py fast   without a new preview
  map_grandma.py look DIR [view ...]   renders design views      map_grandma.py plan FILE   floor plan
x runs east, z south, feet level 8, ceiling 32. Shell and package here, furniture in grandma_rooms.py, meshes in grandma_props.py and tools/mesh/grandma.py."""
import json, os, random, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
from build import Build, HOR, DIR
OUT = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/grandmas_house'
W, H, D = 131, 36, 87; F, C = 8, 32                        # size, feet level, ceiling
ROOMS = {'kitchen': (12, 12, 57, 39), 'living': (12, 42, 57, 75), 'sewing': (60, 12, 83, 37), 'hall': (60, 40, 83, 75), 'bathroom': (86, 12, 119, 37), 'bedroom': (86, 40, 119, 75)}
DOORS = [(39, 40, 47, 41), (58, 60, 59, 68), (58, 22, 59, 30), (67, 38, 75, 39), (84, 20, 85, 28), (103, 38, 111, 39), (84, 54, 85, 62)]   # nine wide, twenty high
HOLES = [(36, 40, 36, 41), (84, 72, 85, 72)]                # mouse holes
WALL = {'kitchen': 'smooth_sandstone', 'living': 'stripped_warped_hyphae', 'sewing': 'cherry_planks', 'hall': 'yellow_terracotta', 'bathroom': 'waxed_oxidized_copper', 'bedroom': 'light_blue_terracotta'}
FLOOR = 'oak_planks'; TIME = 10800      # a wet late afternoon: bright windows, warm lamps

def shell(b):
    b.fill(0, 5, 0, W, 6, D, 'dirt'); b.fill(0, 7, 0, W, 7, D, 'grass_block')
    b.fill(10, 7, 10, 121, C, 77, 'bricks')
    for n, (x0, z0, x1, z1) in ROOMS.items():
        b.fill(x0 - 1, F, z0 - 1, x1 + 1, C - 1, z1 + 1, lambda x, y, z: 'smooth_quartz' if y < F + 8 else 'birch_planks' if y == F + 8 else WALL[n])
        b.fill(x0, F, z0, x1, C - 1, z1, None); b.fill(x0, C, z0, x1, C, z1, 'smooth_quartz'); b.fill(x0, F - 1, z0, x1, F - 1, z1, 'smooth_stone' if n == 'bathroom' else FLOOR)
    for x0, z0, x1, z1 in DOORS:
        ew = x1 - x0 == 1; g = (0, 1) if ew else (1, 0)
        b.fill(x0 - g[0], F, z0 - g[1], x1 + g[0], F + 20, z1 + g[1], 'birch_planks'); b.fill(x0, F, z0, x1, F + 19, z1, None); b.fill(x0, F - 1, z0, x1, F - 1, z1, FLOOR)
    for h in HOLES: b.fill(h[0], F, h[1], h[2], F, h[3], None)
    b.fill(8, C + 1, 8, 123, C + 1, 79, 'deepslate_tiles')

def window(b, wall, a0, a1, y0, y1, cloth):
    """Panes in the outer skin with one cross, a deep white sill, a plain curtain on both sides."""
    s, o, i = {'north': (11, 10, 12), 'south': (76, 77, 75), 'west': (11, 10, 12), 'east': (120, 121, 119)}[wall]; P = (lambda a, y, d: (a, y, d)) if wall in ('north', 'south') else (lambda a, y, d: (d, y, a))
    for a in range(a0 - 1, a1 + 2):
        for y in range(y0 - 1, y1 + 2):
            edge = a in (a0 - 1, a1 + 1) or y in (y0 - 1, y1 + 1); b.set(*P(a, y, s), 'smooth_quartz' if edge else None)
            if not edge: b.set(*P(a, y, o), 'birch_planks' if a == (a0 + a1) // 2 or y == y1 - 4 else 'glass_pane')
    for k in range(3):
        for a in (a0 - 2 - k, a1 + 2 + k): [b.set(*P(a, y, i), cloth) for y in range(y0 - 2, C)]

def garden(b):
    """Only seen through the windows: lawn, hedge, a lamp for each side."""
    for x in range(0, W + 1):
        for z in range(0, D + 1):
            if x < 2 or z < 2 or x > W - 2 or z > D - 2: b.fill(x, 8, z, x, 20, z, 'oak_leaves[persistent=true]')
    for x, z in ((34, 5), (72, 5), (104, 5), (5, 58), (34, 82), (103, 82), (126, 57)): b.fill(x, 8, z, x, 25, z, 'polished_blackstone_wall'); b.set(x, 26, z, 'ochre_froglight')

LIGHT = 'light[level=15]'
def light(b):
    """Hidden light in an even grid, one block off every surface so nothing a disguise could lock to is taken; low light below the big furniture."""
    free = lambda x, y, z, r: all((x + a, y + c, z + e) not in b.b for a in range(-r, r + 1) for c in range(-r, r + 1) for e in range(-r, r + 1))
    line = lambda a, c, d: sorted({round(a + 1 + (c - a - 2) * i / max(1, round((c - a - 2) / d))) for i in range(max(1, round((c - a - 2) / d)) + 1)})
    for x0, z0, x1, z1 in list(ROOMS.values()) + DOORS:
        X, Z, Y = line(x0, x1, 3), line(z0, z1, 3), line(F, C - 1, 3)
        for i, x in enumerate(X):
            for k, z in enumerate(Z):
                for n, y in enumerate(Y):       # dense along the walls, floor and ceiling, so no pools show; the middle needs half
                    if (i in (0, len(X) - 1) or k in (0, len(Z) - 1) or n in (0, len(Y) - 1) or (i + k + n) % 2 == 0) and free(x, y, z, 1): b.set(x, y, z, LIGHT)
    import grandma_rooms as G
    for x0, z0, x1, z1 in G.SHADE:
        for x in range(x0, x1 + 1, 4):
            for z in range(z0, z1 + 1, 4):
                if free(x, F, z, 0): b.set(x, F, z, 'light[level=9]')

def house():
    import grandma_rooms as G
    b = Build(); shell(b); garden(b); G.furnish(b); b.connect(); light(b); return b

def spot(x, y, z, yaw): return {'pos': [x, y, z], 'yaw': yaw}
def box(*a): return {'from': list(a[:3]), 'to': list(a[3:])}
def settle(b, spots, w, h):
    """Puts feet on top of carpets and names every spot without room."""
    import build as K; out = []
    for q in spots:
        x, y, z = q['pos']; cells = [(i, k) for i in range(int(x - w / 2 + .001), int(x + w / 2 - .001) + 1) for k in range(int(z - w / 2 + .001), int(z + w / 2 - .001) + 1)]; y0 = int(y)
        tops = [c[4] for i, k in cells for c in K.boxes(*b.get(i, y0, k)) if b.get(i, y0, k)[0] != 'minecraft:air']; t = max(tops, default=0)
        if t > .1 or any(K.boxes(*b.get(i, y0 + j, k)) for i, k in cells for j in range(1, int(h) + 1) if b.get(i, y0 + j, k)[0] != 'minecraft:air'): print('no room at', q, [b.get(i, y0, k)[0] for i, k in cells])
        out.append(dict(q, pos=[x, y0 + t, z]))
    return out
def manifest(b):
    import grandma_rooms as G
    return {'format': 1, 'id': 'paintedprophunt:grandmas_house', 'name': "Grandma's House", 'description': "You are as tall as a teacup. Grandma dusts everything.", 'players': {'min': 4, 'max': 16}, 'preview': 'preview.png',
            'pieces': [], 'bounds': box(0, 5, 0, W, H, D), 'time': TIME, 'weather': 'rain', 'safe': settle(b, [spot(71.5, F, 60.5, 180)], .9, 2.7)[0], 'spawns': {k: settle(b, v, *((.45, .9) if k == 'hiders' else (.9, 2.7))) for k, v in G.SPAWNS.items()},
            'waiting': box(54, 7, 46, 63, 17, 54), 'doors': G.RELEASE, 'play': box(11, 7, 11, 120, 31, 76), 'spectate': box(11, 7, 11, 120, 31, 76),
            'protected': [{'name': 'clockwork', 'region': box(60, 18, 47, 63, 31, 53)}], 'dressing': G.DRESSING}

def scene(people=True):
    """The written package with its meshes and texts, and a few people for scale."""
    import render, grandma_rooms as G; s = render.Scene().add_map(OUT)
    if people: [s.entity('player', *p, scale=k) for *p, k in G.PEOPLE]
    return s

def pieces(b, man, folder, cut=48):
    lo, hi = man['bounds']['from'], man['bounds']['to']; shutil.rmtree(folder + '/pieces', ignore_errors=True); man = dict(man, pieces=[])
    for x in range(lo[0], hi[0] + 1, cut):
        for z in range(lo[2], hi[2] + 1, cut): n = 'pieces/part_%d_%d.nbt' % (x // cut, z // cut); b.save('%s/%s' % (folder, n), (x, lo[1], z), (min(x + cut - 1, hi[0]), hi[1], min(z + cut - 1, hi[2]))); man['pieces'].append({'file': n, 'origin': [x, lo[1], z]})
    return man

def main():
    import grandma_rooms as G
    a = sys.argv[1:]
    if a[:1] == ['plan']: import grandma_plan; return grandma_plan.draw(a[1])
    if a[:1] == ['look']:                                      # draws what was written last
        s = scene(); want = a[2:] or list(G.VIEWS); sz = tuple(map(int, os.environ.get('SIZE', '720x405').split('x')))
        s.shoot([('%s/%s.png' % (a[1], v), G.VIEWS[v], G.CUTS.get(v)) for v in want if v in G.VIEWS], sz, TIME); return
    b = house()
    from map import write
    os.makedirs(OUT, exist_ok=True); m = pieces(b, manifest(b), OUT)
    if os.path.exists(HERE + '/grandma_props.py'): import grandma_props as P; m.update(P.placed())
    m['_rooms'] = {n: {'box': [x0, F, z0, x1, C - 1, z1], 'kind': 'main'} for n, (x0, z0, x1, z1) in ROOMS.items()}
    write(m, OUT + '/map.json')
    from PIL import Image
    p = OUT + '/preview.png'
    if a[:1] == ['fast'] and os.path.exists(p): return
    scene(False).shoot([(p, G.VIEWS['preview'], G.CUTS.get('preview'))], (1280, 720), TIME); Image.open(p).resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(p, optimize=True)
if __name__ == '__main__': main()
