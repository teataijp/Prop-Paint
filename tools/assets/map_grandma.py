#!/usr/bin/env python3
"""Generates Grandma's House.   map_grandma.py            writes the package (structures, manifest, preview)
  map_grandma.py look DIR [view ...]   renders design views      map_grandma.py plan DIR   floor plans       map_grandma.py check   reach, light and sight report
One block is 20 cm of Grandma's world. x runs east, z south. Ground floor feet level 8, attic 24. Shell and package here, rooms in grandma_rooms.py, custom meshes in grandma_meshes.py."""
import json, os, random, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
from build import Build, HOR, DIR
import nbt
OUT = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/grandmas_house'
W, H, D = 114, 42, 82; F = 8; A = 24                       # size, feet levels
#          x0  z0  x1  z1  ceiling block
ROOMS = {'kitchen': (12, 12, 37, 35, 22), 'pantry': (41, 12, 50, 31, 22), 'dining': (54, 12, 73, 35, 22), 'sewing': (77, 12, 102, 31, 22), 'bathroom': (77, 35, 102, 46, 22), 'bedroom': (77, 50, 102, 70, 22), 'living': (12, 39, 50, 70, 24), 'hall': (54, 39, 73, 70, 99)}
# doorways through the walls: x0 z0 x1 z1, height, door leaf (hinge cell and the direction it stands open to) or None for an arch
DOORS = [(22, 36, 25, 38, 10), (38, 26, 40, 29, 10), (51, 16, 53, 19, 10), (61, 36, 66, 38, 10), (74, 22, 76, 25, 10), (51, 54, 53, 61, 11), (74, 40, 76, 43, 10), (74, 64, 76, 67, 10), (92, 32, 95, 34, 10), (84, 47, 87, 49, 10)]
def roof(z): return 25 + max(0, min(z - 10, 72 - z)) // 2
PAPER = {  # skirting, dado, rail, stripes, cornice, floor
    'kitchen': ('calcite', ['white_concrete', 'red_concrete'], 'stripped_birch_log', ['smooth_sandstone', 'smooth_sandstone', 'smooth_quartz', 'smooth_quartz'], 'birch_planks'),
    'pantry': ('stone_bricks', ['diorite', 'calcite', 'polished_diorite'], 'spruce_planks', ['calcite', 'calcite', 'diorite', 'calcite', 'calcite'], 'spruce_planks'),
    'dining': ('calcite', ['stripped_oak_log', 'oak_planks', 'oak_planks'], 'stripped_oak_log', ['stripped_crimson_hyphae', 'stripped_crimson_hyphae', 'pink_terracotta', 'smooth_sandstone'], 'birch_planks'),
    'sewing': ('calcite', ['white_terracotta', 'cherry_planks'], 'stripped_birch_log', ['cherry_planks', 'cherry_planks', 'stripped_cherry_log', 'stripped_cherry_log'], 'birch_planks'),
    'bathroom': ('polished_diorite', ['light_blue_concrete', 'white_concrete'], 'quartz_pillar', ['white_concrete', 'quartz_bricks', 'white_concrete', 'light_blue_terracotta'], 'smooth_quartz'),
    'bedroom': ('calcite', ['birch_planks', 'stripped_birch_log', 'birch_planks'], 'calcite', ['light_blue_terracotta', 'light_blue_terracotta', 'calcite', 'calcite'], 'birch_planks'),
    'living': ('calcite', ['stripped_oak_log', 'oak_planks', 'oak_planks', 'oak_planks'], 'stripped_oak_log', ['stripped_warped_hyphae', 'stripped_warped_hyphae', 'smooth_sandstone', 'smooth_sandstone'], 'oak_planks'),
    'hall': ('calcite', ['stripped_oak_log', 'oak_planks', 'oak_planks'], 'stripped_oak_log', ['yellow_terracotta', 'yellow_terracotta', 'smooth_sandstone', 'smooth_sandstone'], 'spruce_planks')}
def paper(room, u, y, top):
    sk, dado, rail, st, corn = PAPER[room]
    if y < F + 2: return sk
    if y < F + 5 or room == 'kitchen' and y < F + 7:
        if room in ('kitchen', 'bathroom'): return dado[(u + y) % 2]
        return dado[u % len(dado)]
    if y == F + (7 if room == 'kitchen' else 5): return rail + ('[axis=y]' if rail.endswith(('log', 'pillar')) else '')
    if y == top: return corn
    s = st[u % len(st)]
    if room == 'bedroom' and (u % 8, y % 6) in ((1, 0), (5, 3)): return 'yellow_terracotta'      # little stars
    if room == 'dining' and u % 6 == 2 and y % 5 == 1: return 'pink_terracotta'
    if room == 'sewing' and u % 8 == 5 and y % 4 == 0: return 'pink_terracotta'
    return s
R = random.Random(11)
pick = lambda *s: R.choice(s)
def board(x, z, kinds, seed=0, length=7):
    """Floor boards along x: a kind per plank, so the grain reads at Grandma's scale."""
    q = random.Random(z * 91 + seed); off = q.randrange(length); return kinds[random.Random(z * 131 + (x + off) // length * 17 + seed).randrange(len(kinds))]
FLOOR = {
    'kitchen': lambda x, z: 'white_terracotta' if (x // 2 + z // 2) % 2 else 'red_terracotta',
    'pantry': lambda x, z: ('polished_andesite', 'andesite', 'stone_bricks', 'polished_andesite')[(x * 7 + z * 3) % 4],
    'dining': lambda x, z: 'spruce_planks' if (x // 3 + z // 3) % 2 else 'stripped_spruce_log[axis=x]',
    'sewing': lambda x, z: board(x, z, ['birch_planks', 'birch_planks', 'stripped_birch_log[axis=x]'], 3),
    'bathroom': lambda x, z: 'polished_diorite' if x % 3 and z % 3 else 'light_blue_terracotta' if not x % 3 and not z % 3 else 'smooth_quartz',
    'bedroom': lambda x, z: board(x, z, ['oak_planks', 'oak_planks', 'stripped_oak_log[axis=x]'], 5),
    'living': lambda x, z: board(x, z, ['oak_planks', 'spruce_planks', 'oak_planks', 'stripped_oak_log[axis=x]', 'stripped_spruce_log[axis=x]'], 1),
    'hall': lambda x, z: 'spruce_planks' if (x + z) % 4 < 2 else 'oak_planks'}

def shell(b):
    b.fill(0, 4, 0, W, 6, D, 'dirt'); b.fill(0, 7, 0, W, 7, D, 'grass_block')
    for z in range(10, 73):                                   # outer walls, gables, roof
        r = roof(z)
        for x in (10, 11, 103, 104): b.fill(x, 5, z, x, r - 1, z, 'bricks')
        if z in (10, 11, 71, 72): b.fill(10, 5, z, 104, r - 1, z, 'bricks')
        for x in range(8, 107):
            b.set(x, r, z, 'spruce_planks'); b.set(x, r + 1, z, 'deepslate_tiles' if (x // 3 + z // 2) % 5 else 'cracked_deepslate_tiles')
    for z, r in ((8, 24), (9, 24), (73, 24), (74, 24)): b.fill(8, r, z, 106, r, z, 'deepslate_tiles')
    b.fill(12, 7, 12, 102, 7, 70, 'spruce_planks'); b.fill(12, 5, 12, 102, 6, 70, 'stone_bricks')
    # solid partitions up to the attic floor, then rooms are painted onto their skins
    for x0, z0, x1, z1 in ((38, 12, 40, 35), (51, 12, 53, 70), (74, 12, 76, 70), (12, 36, 76, 38), (77, 32, 102, 34), (77, 47, 102, 49), (41, 32, 50, 35)): b.fill(x0, F, z0, x1, 22, z1, 'bricks')
    b.fill(12, 23, 12, 102, 23, 38, 'spruce_planks'); b.fill(74, 23, 39, 102, 23, 70, 'spruce_planks'); b.fill(12, 23, 36, 53, 26, 38, 'bricks'); b.fill(51, 23, 39, 53, 37, 70, 'bricks', True)
    for n, (x0, z0, x1, z1, c) in ROOMS.items():
        top = min(c, 24) - 1
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                b.set(x, 7, z, FLOOR[n](x, z))
                if c < 99: b.set(x, c, z, {'kitchen': 'birch_planks', 'pantry': 'spruce_planks', 'bathroom': 'white_concrete', 'living': 'smooth_quartz', 'dining': 'smooth_quartz', 'sewing': 'white_concrete', 'bedroom': 'smooth_quartz'}[n])
        for y in range(F, top + 1 if c < 99 else 40):
            for x in range(x0, x1 + 1):
                for z in (z0 - 1, z1 + 1):
                    if c < 99 or y < (24 if z == z0 - 1 else roof(z)): b.set(x, y, z, paper(n, x - x0, y, top))
            for z in range(z0, z1 + 1):
                for x in (x0 - 1, x1 + 1):
                    if (c < 99 or y < roof(z)) and not (n == 'hall' and x == x1 + 1 and y > 23): b.set(x, y, z, paper(n, z - z0, y, top))
        if c < 99 and n not in ('pantry',):                    # cornice
            m = PAPER[n][4].replace('_planks', '') + '_stairs'
            for x in range(x0, x1 + 1): b.set(x, top, z0, m + '[facing=north,half=top]'); b.set(x, top, z1, m + '[facing=south,half=top]')
            for z in range(z0, z1 + 1): b.set(x0, top, z, m + '[facing=west,half=top]'); b.set(x1, top, z, m + '[facing=east,half=top]')
    for x0, z0, x1, z1, h in DOORS: doorway(b, x0, z0, x1, z1, h)

def doorway(b, x0, z0, x1, z1, h, frame='calcite'):
    ew = x1 - x0 == 2 and z1 - z0 != 2                         # leads east-west
    b.fill(x0, F, z0, x1, F + h - 1, z1, None)
    for s in range(x0, x1 + 1) if ew else range(z0, z1 + 1):
        for y in range(F, F + h + 1):
            for c in ((z0 - 1, z1 + 1) if ew else (x0 - 1, x1 + 1)): b.set(*((s, y, c) if ew else (c, y, s)), frame)
        for c in range(z0 - 1, z1 + 2) if ew else range(x0 - 1, x1 + 2): b.set(*((s, F + h, c) if ew else (c, F + h, s)), 'smooth_quartz')
    for i in range(3):
        for c in range(z0, z1 + 1) if ew else range(x0, x1 + 1): b.set(*((x0 + i, F - 1, c) if ew else (c, F - 1, z0 + i)), 'dark_oak_planks' if i == 1 else 'spruce_planks')

WINDOWS = []
def window(b, wall, a0, a1, y0, y1, rail=True, cloth=('white_wool', 'red_wool'), drop=None, every=4):
    """wall: 'north' 'south' 'west' 'east' of the house. Panes outside, deep sill inside, curtains hanging on both sides."""
    s = {'north': 11, 'south': 71, 'west': 11, 'east': 103}[wall]; o = {'north': 10, 'south': 72, 'west': 10, 'east': 104}[wall]; i = {'north': 12, 'south': 70, 'west': 12, 'east': 102}[wall]; ns = wall in ('north', 'south')
    WINDOWS.append((wall, a0, a1, y0, y1))
    P = (lambda a, y, d: (a, y, d)) if ns else (lambda a, y, d: (d, y, a))
    for a in range(a0, a1 + 1):
        for y in range(y0, y1 + 1): b.set(*P(a, y, s), None); b.set(*P(a, y, o), 'birch_planks' if (a - a0) % every == every - 1 and a < a1 or y == (y0 + y1) // 2 + 1 else 'glass_pane')
        b.set(*P(a, y0 - 1, s), 'smooth_quartz'); b.set(*P(a, y0 - 1, i), {'north': 'quartz_stairs[facing=south,half=top]', 'south': 'quartz_stairs[facing=north,half=top]', 'west': 'quartz_stairs[facing=east,half=top]', 'east': 'quartz_stairs[facing=west,half=top]'}[wall]) if b.get(*P(a, y0 - 1, i))[0] == 'minecraft:air' else None
        b.set(*P(a, y1 + 1, s), 'smooth_quartz')
    for y in range(y0 - 1, y1 + 2):
        for a in (a0 - 1, a1 + 1): b.set(*P(a, y, s), 'smooth_quartz')
    if rail:
        for a in range(a0 - 3, a1 + 4): b.set(*P(a, y1 + 2, i), 'stripped_dark_oak_log[axis=%s]' % ('x' if ns else 'z'))
        for k in (0, 1, 2, 3):
            for a in (a0 - 3 + k, a1 + 3 - k):
                for y in range(drop if drop is not None else y0 - 2, y1 + 2):
                    if k < 3 or y > y1 - 1: b.set(*P(a, y, i), cloth[(k + (y == y0)) % len(cloth)])

def leaf(b, x, z, along, sign, w=4, h=10, skin='calcite', panel='birch_planks'):
    """An open door: one block thick, hinge at x, z, reaching w blocks along 'x' or 'z'."""
    for i in range(w):
        for y in range(F, F + h):
            k = y - F; edge = i in (0, w - 1) or k in (0, 4, h - 1); b.set(x + (i * sign if along == 'x' else 0), y, z + (i * sign if along == 'z' else 0), skin if edge else panel)

def old_paper(x, y):
    """Attic walls: boards, with leftovers of every wallpaper the house ever had."""
    k = x // 6; torn = y > 26 + (x * 7 + k * 3) % 4 and y < 32 - (x * 5) % 3
    if k % 3 == 0 or not torn: return 'oak_planks' if y % 4 else 'stripped_oak_log[axis=x]'
    a, c = (('yellow_terracotta', 'smooth_sandstone'), ('stripped_warped_hyphae', 'smooth_sandstone'), ('cherry_planks', 'stripped_cherry_log'), ('light_blue_terracotta', 'calcite'))[k % 4]; return a if x % 2 else c

def attic(b):
    for x in range(54, 103):
        for z in range(23, 60):
            if (z <= 38 or x >= 74 or x >= 68 and z <= 46): b.set(x, 23, z, board(x, z, ['oak_planks', 'spruce_planks', 'stripped_oak_log[axis=x]', 'oak_planks', 'birch_planks'], 9, 9))
    # knee walls, the eaves behind them can be crawled through
    for x in range(54, 103):
        for y in range(A, roof(26)): b.set(x, y, 26, old_paper(x, y) if x % 6 else 'stripped_spruce_log')
        for y in range(A, roof(23) + 1): b.set(x, y, 23, 'bricks')
    for y in range(A, 40):
        for z in range(23, 39):
            if y < roof(z): b.set(53, y, z, 'bricks' if y % 5 else 'stripped_spruce_log[axis=z]')
    for x in range(74, 103):
        for y in range(A, roof(57)): b.set(x, y, 57, old_paper(x, y) if x % 6 else 'stripped_spruce_log')
        for y in range(A, roof(60) + 1): b.set(x, y, 60, 'bricks')
    for z in range(47, 60):                                    # wall between attic and the upper hall, open as a balcony in the middle
        for y in range(A, 40):
            if y < roof(z): b.set(74, y, z, paper('hall', z, y, 99) if z != 57 else 'stripped_spruce_log')
    b.fill(74, A, 48, 74, A + 4, 52, None); b.fill(74, A, 48, 74, A, 52, 'spruce_fence')
    for x in range(54, 68): b.set(x, A, 38, 'spruce_fence' if x % 4 else 'stripped_spruce_log')
    for z in range(39, 47): b.set(68, A, z, 'spruce_fence' if z % 4 else 'stripped_spruce_log')
    for x in range(54, 103, 6):                                # rafters
        for z in range(24, 59):
            if (x >= 74 or z <= 38) and (x, roof(z) - 1, z) not in b.b: b.set(x, roof(z) - 1, z, 'stripped_spruce_log[axis=z]')
        if x >= 74: b.fill(x, 33, 34, x, 33, 48, 'stripped_spruce_log[axis=z]'); b.fill(x, 34, 41, x, 38, 41, 'stripped_spruce_log')
    for x, z in ((57, 26), (72, 26), (90, 26), (100, 26), (78, 57), (89, 57), (100, 57)): b.fill(x, A, z, x + 1, A, z, None)   # ways into the eaves
    b.fill(54, A, 24, 102, A + 1, 25, None); b.fill(75, A, 58, 102, A + 1, 59, None); b.fill(54, A + 2, 24, 102, A + 2, 25, 'spruce_planks'); b.fill(75, A + 2, 58, 102, A + 2, 59, 'spruce_planks')
    for y in range(A + 3, A + 12):                             # round window in the east gable
        for z in range(37, 46):
            d = ((y - 31) ** 2 + (z - 41) ** 2) ** .5
            if d < 4.6: b.set(103, y, z, 'smooth_quartz' if d > 3.6 else None); b.set(104, y, z, 'smooth_quartz' if d > 3.6 else 'birch_planks' if y == 31 or z == 41 else 'glass_pane')

def garden(b):
    """Only seen through the windows: a wet evening garden at Grandma's scale."""
    for x in range(0, W + 1):
        for z in range(0, D + 1):
            if 9 < x < 105 and 9 < z < 73: continue
            if x < 2 or z < 2 or x > W - 2 or z > D - 2: b.fill(x, 8, z, x, 13 + (x * 5 + z * 3) % 3, z, pick('spruce_leaves[persistent=true]', 'oak_leaves[persistent=true]', 'dark_oak_leaves[persistent=true]')); continue
            r = R.random()
            if r < .06: b.set(x, 7, z, pick('podzol', 'moss_block', 'coarse_dirt'))
            elif r < .22: b.set(x, 8, z, pick('short_grass', 'fern', 'short_grass'))
    for x, z, h, c in [(16, 7, 9, 'red'), (21, 6, 11, 'yellow'), (26, 7, 8, 'white'), (62, 6, 10, 'pink'), (69, 7, 8, 'red'), (84, 6, 10, 'yellow'), (90, 7, 12, 'magenta'), (94, 6, 9, 'white'), (6, 42, 10, 'orange'), (7, 47, 8, 'red'), (17, 76, 9, 'yellow'), (23, 77, 11, 'pink'), (82, 76, 10, 'red'), (108, 60, 10, 'yellow'), (108, 22, 9, 'red'), (108, 39, 11, 'orange')]:
        b.fill(x, 8, z, x, 8 + h, z, 'green_concrete'); b.set(x + 1, 10, z, 'lime_wool'); b.set(x + 1, 11, z, 'lime_wool'); b.set(x - 1, 12, z, 'lime_wool')
        for i in (-1, 0, 1):
            for j in (-1, 0, 1): b.set(x + i, 9 + h, z + j, c + '_wool'); (i or j) and b.set(x + i, 10 + h, z + j, c + '_wool')
        b.set(x, 10 + h, z, 'shroomlight')
    for x, z in ((33, 5), (76, 5), (30, 77), (92, 77), (5, 55), (109, 48)): b.fill(x, 8, z, x, 17, z, 'polished_blackstone_wall'); b.set(x, 18, z, 'ochre_froglight'); b.set(x, 19, z, 'polished_blackstone_slab')
    for x, z in ((40, 5), (52, 76), (6, 66), (108, 30)):
        for i in range(-2, 3):
            for j in range(-1, 2):
                if abs(i) + abs(j) < 3: b.set(x + i, 7, z + j, 'water'); b.set(x + i, 8, z + j, None)

def house():
    import grandma_rooms as G
    R.seed(11); WINDOWS.clear(); b = Build(); shell(b); attic(b); garden(b); G.furnish(b); b.connect()
    import grandma_check as C; C.lit(b, {'bounds': box(0, 4, 0, W, H, D)}, G.LIT); return b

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
    return {'format': 1, 'id': 'paintedprophunt:grandmas_house', 'name': "Grandma's House", 'description': "You are as tall as a teacup. It rains, the fire is lit, the cat is asleep and everything has been knitted, labelled and dusted. Mind the clock.", 'players': {'min': 4, 'max': 16}, 'preview': 'preview.png',
            'pieces': [], 'bounds': box(0, 4, 0, W, H, D), 'time': 13200, 'weather': 'rain', 'safe': settle(b, [spot(63.5, F, 55.5, 180)], .9, 2.7)[0], 'spawns': {k: settle(b, v, *((.45, .9) if k == 'hiders' else (.9, 2.7))) for k, v in G.SPAWNS.items()},
            'waiting': box(54, 7, 39, 60, 17, 49), 'doors': G.RELEASE, 'play': box(11, 7, 11, 103, 40, 71), 'spectate': box(11, 7, 11, 103, 40, 71),
            'protected': [{'name': 'clockwork', 'region': box(54, 18, 39, 60, 34, 49)}], 'dressing': G.DRESSING}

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
        s.shoot([('%s/%s.png' % (a[1], v), G.VIEWS[v], G.CUTS.get(v)) for v in want if v in G.VIEWS], sz, 13200); return
    b = house()
    if a[:1] == ['check']: import grandma_check; return grandma_check.report(b, manifest(b), a[1:])
    from map import write
    os.makedirs(OUT, exist_ok=True); m = pieces(b, manifest(b), OUT)
    if os.path.exists(HERE + '/grandma_props.py'): import grandma_props as P; m.update(P.placed())
    write(m, OUT + '/map.json')
    from PIL import Image
    p = OUT + '/preview.png'
    if a[:1] == ['fast'] and os.path.exists(p): return
    scene(False).shoot([(p, G.VIEWS['preview'], G.CUTS.get('preview'))], (1280, 720), 13200); Image.open(p).resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(p, optimize=True)
if __name__ == '__main__': main()
