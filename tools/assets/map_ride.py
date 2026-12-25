#!/usr/bin/env python3
"""Generates the map "Last Ride", a seaside pier fairground at sunset: structure files, manifest, preview picture. The meshes come from map_ride_mesh.py.
  map_ride.py                 writes src/main/resources/data/paintedprophunt/paintedprophunt_maps/last_ride
  map_ride.py look DIR [view ...]   renders design views (names in VIEWS, plan, plan_low, plan_top, iso)
  map_ride.py reach           counts what a hider, a cube and a seeker can reach, darkest floors, block families
x runs east, z south (out to sea). Feet: boards and quay 9, low route by the water 5, roofs 14."""
import json, math, os, random, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
import build as B
from build import Build, DIR, OPP, CW, CCW
from map import text, spot, box, frame, pieces, write
RES = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/last_ride'
W, H, D = 95, 45, 95
R = random.Random(11)
pick = lambda *s: R.choice(s)
sign = lambda *l: dict(id='minecraft:sign', **text(*l))
RED, WHITE, TEAL, GOLD = 'red_concrete', 'white_concrete', 'warped_planks', 'yellow_concrete'
_parse = B.parse; _memo = {}
def parse(s):
    if s not in _memo: _memo[s] = _parse(s)
    return _memo[s]
B.parse = parse

# ---------------------------------------------------------------- where there are boards, sand and water
PIER = [(6, 33, 61, 56), (61, 33, 92, 60), (6, 57, 34, 80), (35, 57, 61, 90), (62, 61, 92, 80)]
HOLES = [(6, 33, 11, 41), (40, 76, 56, 85), (64, 54, 67, 56)]                       # beach, boat dock, stair shaft by the big top
LOW = [(6, 32, 33, 44), (30, 37, 58, 41), (50, 34, 61, 49), (56, 47, 66, 56), (18, 44, 23, 62), (10, 60, 32, 75), (30, 70, 41, 74), (36, 73, 44, 85), (40, 76, 56, 85), (52, 57, 59, 77)]
CRAWL = [(46, 42, 47, 76)]                                                          # one block high tunnel through the piles
def noise(x, z, size, seed=0):
    """Smooth value noise 0..1, so surfaces change in patches and never cell by cell."""
    h = lambda i, j: ((i * 374761393 + j * 668265263 + seed * 1442695041) * 1274126177 >> 7 & 0xffff) / 65535.
    a, b = x / size, z / size; i, j = math.floor(a), math.floor(b); p, q = a - i, b - j; p, q = p * p * (3 - 2 * p), q * q * (3 - 2 * q)
    return (h(i, j) * (1 - p) + h(i + 1, j) * p) * (1 - q) + (h(i, j + 1) * (1 - p) + h(i + 1, j + 1) * p) * q
inside = lambda rs, x, z: any(a <= x <= c and b <= z <= d for a, b, c, d in rs)
deck_at = lambda x, z: inside(PIER, x, z) and not inside(HOLES, x, z)
basin = lambda x, z: 45 <= x <= 51 and 78 <= z <= 83
def boards(x, y, z):
    k = (x * 13 + (z + x * 5) // 9 * 7) % 17                                        # every strip is a run of nine block planks, a few of them replaced over the years
    return 'stripped_spruce_log[axis=z]' if k < 3 else 'stripped_oak_log[axis=z]' if k == 3 else 'dark_oak_planks' if k == 4 and x % 3 == 0 else 'oak_planks' if k < 10 else 'spruce_planks'

def ground(b):
    b.fill(0, 0, 0, W, 0, D, 'sandstone'); b.fill(0, 1, 0, W, 1, D, lambda x, y, z: 'sand' if (x * 3 + z * 5) % 7 else 'gravel'); b.fill(0, 2, 33, W, 3, D, 'water')
    for x in range(W + 1):
        for z in range(33, D + 1):
            if R.random() < .05 and not inside(LOW, x, z): b.set(x, 2, z, pick('seagrass', 'sand', 'mossy_cobblestone', 'seagrass'))
    # quay: solid ground with a stone face to the sea
    b.fill(0, 1, 0, W, 6, 32, 'dirt'); b.fill(0, 7, 0, W, 7, 32, 'stone_bricks')
    for x in range(W + 1):
        for y in range(1, 8): b.set(x, y, 32, pick('stone_bricks', 'stone_bricks', 'mossy_stone_bricks', 'cobblestone', 'cracked_stone_bricks') if y > 3 else pick('mossy_cobblestone', 'mossy_stone_bricks'))
    def quay(x, y, z):
        if x < 31:
            n = noise(x, z, 3.2, 1) + R.random() * .12
            if z > 28: return 'stone_bricks' if z == 29 else 'smooth_stone' if (x // 2 + z // 2) % 2 else 'andesite'
            return 'gravel' if n < .36 else 'coarse_dirt' if n < .5 else 'packed_mud' if n < .84 else 'dirt_path'
        if x > 61: return 'cut_sandstone' if x % 6 == 0 or z % 6 == 0 else 'smooth_sandstone'
        d = math.hypot(x - 46, z - 19); return ('red_terracotta' if int(d / 2.2) % 2 else 'smooth_sandstone') if d < 13 else 'cut_sandstone' if x % 6 == 0 or z % 6 == 0 else 'smooth_sandstone'
    b.fill(0, 8, 0, W, 8, 32, quay); b.fill(0, 8, 0, W, 8, 5, 'grass_block')
    # boards on piles
    for x in range(6, 93):
        for z in range(33, 91):
            if deck_at(x, z): b.set(x, 8, z, boards(x, 8, z))
            if deck_at(x, z) and not (deck_at(x - 1, z) and deck_at(x + 1, z) and deck_at(x, z - 1) and deck_at(x, z + 1)) and z > 33: b.set(x, 8, z, 'stripped_dark_oak_log[axis=%s]' % ('z' if not (deck_at(x - 1, z) and deck_at(x + 1, z)) else 'x'))
    walk = lambda x, z: inside(LOW, x, z) and not basin(x, z) and not (x < 8 and z > 36)
    for x in range(6, 93):
        for z in range(32, 91):
            if not walk(x, z): continue
            sandy = z < 45 and x < 36 or 50 <= x <= 61 and 34 <= z <= 49
            edge = not (walk(x - 1, z) and walk(x + 1, z) and walk(x, z + 1))
            b.fill(x, 1, z, x, 3, z, 'sand' if sandy else 'stripped_spruce_log' if (x + z) % 5 == 0 else 'water')
            b.set(x, 4, z, (('sand' if noise(x, z, 3.5, 5) < .62 else 'smooth_sandstone' if noise(x, z, 3.5, 5) < .74 else 'gravel') if not edge or R.random() < .7 else 'mossy_cobblestone') if sandy else ('spruce_planks', 'spruce_planks', 'dark_oak_planks', 'spruce_planks', 'stripped_spruce_log[axis=x]')[(z * 3 + (x + z * 4) // 8) % 5] if not edge else 'stripped_dark_oak_log[axis=x]')
    for a, c, d, e in CRAWL:
        b.fill(a - 1, 1, c, d + 1, 6, e, 'spruce_planks'); b.fill(a - 1, 7, c, d + 1, 7, e, 'stripped_spruce_log[axis=x]'); b.fill(a, 5, c, d, 5, e, None); b.fill(a, 5, 58, d, 6, 62, None); b.set(a, 6, 60, 'lantern[hanging=true]')
        for z in (45, 53, 69): b.fill(a - 1, 5, z, a - 1, 5, z + 1, None)
    # piles and beams; beams cross the low route only where it stays walkable beside them
    for x in range(8, 92, 6):
        for z in range(36, 90, 6):
            if deck_at(x, z) and not (inside(LOW, x, z) and (31 < x < 45 and z < 45 or 18 <= x <= 23 and z > 45)):
                b.fill(x, 1, z, x, 7, z, 'spruce_log')
                if (x, 4, z) in b.b: b.set(x, 3, z, 'mossy_cobblestone'); b.set(x, 1, z, 'mossy_cobblestone')
            for i in range(x + 1, x + 6):
                if deck_at(i, z) and not inside(LOW, i, z) and not inside(CRAWL, i, z) and i < 92: b.set(i, 7, z, 'stripped_spruce_log[axis=x]')
    # backdrop north: gardens and pastel house fronts behind the fence
    for i, x0 in enumerate(range(1, 95, 9)):
        c, h, rf = [('pink_terracotta', 8, 'red_nether_brick'), ('white_terracotta', 10, 'waxed_oxidized_cut_copper'), ('light_blue_terracotta', 7, 'brick'), ('yellow_terracotta', 9, 'dark_prismarine'), ('white_terracotta', 8, 'red_nether_brick'), ('orange_terracotta', 9, 'waxed_oxidized_cut_copper')][i % 6]
        x1 = min(x0 + 7, W); b.fill(x0, 9, 1, x1, 8 + h, 2, c); b.fill(x0, 9, 2, x1, 9, 2, 'stone_bricks')
        for y in range(11, 8 + h, 3):
            for x in (x0 + 1, x0 + 4): b.fill(x, y, 2, min(x + 1, W), y + 1, 2, 'yellow_stained_glass' if (x + y + i) % 3 else 'white_stained_glass'); b.fill(x, y, 1, min(x + 1, W), y + 1, 1, 'shroomlight' if (x + y + i) % 3 else 'white_wool')
        for k in range(3): b.fill(x0 - 1 if x0 else 0, 9 + h + k, 1 + k, x1, 9 + h + k, 1 + k, '%s_stairs[facing=north]' % rf if 'x' else ''); b.fill(x0, 9 + h + k, 0, x1, 9 + h + k, k, c)
        b.set(x0 + 3, 12 + h, 1, 'bricks')

def rail(b, cells, s='spruce_fence'):
    for x, z in cells:
        if (x, 9, z) not in b.b: b.set(x, 9, z, s)

def edges(b):
    """Fair fence on land, railings with lamp posts over the sea."""
    pal = [RED, WHITE, TEAL, WHITE, GOLD, WHITE]
    for x in range(6, 93):
        b.fill(x, 9, 6, x, 11, 6, pal[(x // 2) % 6] if x > 31 else pick('spruce_planks', 'spruce_planks', 'dark_oak_planks', 'oak_planks')); b.set(x, 12, 6, 'dark_oak_slab')
        if x % 6 == 0: b.fill(x, 9, 6, x, 12, 6, 'stripped_dark_oak_log')
    for z in range(6, 33):
        for x in (6, 92):
            if x == 6 and z > 26: b.set(x, 9, z, 'stone_brick_wall'); continue
            b.fill(x, 9, z, x, 11, z, pick('spruce_planks', 'dark_oak_planks', 'spruce_planks') if x == 6 else pal[(z // 2) % 6]); b.set(x, 12, z, 'dark_oak_slab')
            if z % 6 == 0: b.fill(x, 9, z, x, 12, z, 'stripped_dark_oak_log')
    for x in range(6, 93):
        for z in range(33, 91):
            if deck_at(x, z) and any(not inside(PIER, x + i, z + j) and z + j > 32 for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                b.set(x, 9, z, 'spruce_fence')
                if (x + z) % 9 == 0: b.fill(x, 9, z, x, 11, z, 'spruce_fence'); b.set(x, 12, z, 'lantern')
    # rails round the openings
    for z in range(33, 42): b.set(12, 9, z, 'spruce_fence')
    for x in range(6, 13): b.set(x, 9, 42, 'spruce_fence')
    for x in range(39, 58):
        if not 40 <= x <= 42: b.set(x, 9, 75, 'spruce_fence')
        if not 54 <= x <= 56: b.set(x, 9, 86, 'spruce_fence')
    for z in range(75, 87): b.set(39, 9, z, 'spruce_fence'); b.set(57, 9, z, 'spruce_fence')
    for x in range(63, 68): b.set(x, 9, 53, 'spruce_fence'); b.set(x, 9, 57, 'spruce_fence')
    for z in range(53, 58): b.set(63, 9, z, 'spruce_fence')

def steps(b):
    """The four ways between the levels: beach, shaft by the big top, two at the dock."""
    b.fill(7, 5, 28, 9, 11, 32, None)
    for i in range(4):
        b.fill(7, 8 - i, 28 + i, 9, 8 - i, 28 + i, 'stone_brick_stairs[facing=north]'); b.fill(7, 1, 28 + i, 9, 7 - i, 28 + i, 'stone_bricks')
        for x in (6, 10): b.fill(x, 5, 28 + i, x, 8, 28 + i, 'stone_bricks'); b.set(10, 9, 28 + i, 'stone_brick_wall')
        b.fill(67 - i, 8 - i, 54, 67 - i, 8 - i, 56, 'spruce_stairs[facing=east]'); b.fill(67 - i, 5, 54, 67 - i, 7 - i, 56, 'spruce_planks') if i < 3 else None
        b.fill(40, 8 - i, 76 + i, 42, 8 - i, 76 + i, 'spruce_stairs[facing=north]'); b.fill(40, 5, 76 + i, 42, 7 - i, 76 + i, 'spruce_planks') if i < 3 else None
        b.fill(54, 8 - i, 85 - i, 56, 8 - i, 85 - i, 'spruce_stairs[facing=south]'); b.fill(54, 5, 85 - i, 56, 7 - i, 85 - i, 'spruce_planks') if i < 3 else None
    b.fill(7, 4, 32, 9, 4, 33, 'sand'); b.fill(64, 5, 53, 67, 7, 53, 'spruce_planks'); b.fill(68, 4, 53, 68, 7, 57, 'spruce_planks'); b.fill(64, 5, 57, 67, 7, 57, 'spruce_planks')

def lamp(b, x, z, h=4, y=9, post='dark_oak_fence'):
    b.set(x, y, z, 'prismarine_wall'); b.fill(x, y + 1, z, x, y + h - 1, z, post); b.set(x, y + h, z, 'lantern')
def crate(b, x, y, z, *s):
    for i, t in enumerate(s): b.set(x, y + i, z, t)

# ---------------------------------------------------------------- the quay
def wagon(b):
    """Seekers wait in here. Full cubes on every side; the painted flank rises and becomes the billboard above the roof."""
    st = lambda x, y, z: RED if (x // 2) % 2 else WHITE
    b.fill(39, 9, 7, 53, 9, 13, 'dark_oak_planks'); b.walls(39, 10, 7, 53, 13, 13, st); b.fill(39, 14, 7, 53, 14, 12, 'waxed_oxidized_cut_copper'); b.fill(40, 10, 8, 52, 13, 12, None)
    b.fill(39, 10, 13, 40, 13, 13, 'stripped_dark_oak_log'); b.fill(52, 10, 13, 53, 13, 13, 'stripped_dark_oak_log')
    art = ['TTTTTYTTTTT', 'TWWTYYYTWWT', 'WWWWYYYWWWW', 'BBOBOYOBOBB']; col = dict(T='cyan_concrete', Y=GOLD, W=WHITE, B='blue_concrete', O='orange_concrete')
    for r, l in enumerate(art):
        for i, c in enumerate(l): b.set(41 + i, 13 - r, 13, col[c])
    for x in range(38, 55): b.set(x, 14, 6, None); b.set(x, 15, 8, 'waxed_oxidized_cut_copper_slab') if 39 <= x <= 53 else None
    b.fill(39, 15, 9, 53, 15, 10, 'waxed_oxidized_cut_copper'); b.fill(39, 15, 11, 53, 15, 11, 'waxed_oxidized_cut_copper_slab'); b.fill(39, 14, 7, 53, 14, 7, 'waxed_oxidized_cut_copper_stairs[facing=south]'); b.fill(39, 13, 7, 53, 13, 7, st)
    for x in (40, 52): b.fill(x, 14, 13, x, 18, 13, 'stripped_dark_oak_log')
    b.fill(41, 18, 13, 51, 18, 13, 'dark_oak_slab')
    b.fill(41, 9, 14, 51, 9, 14, 'dark_oak_stairs[facing=north]'); b.set(40, 9, 14, 'barrel[facing=up]'); b.set(52, 9, 14, 'barrel[facing=up]'); b.set(52, 10, 14, 'potted_red_tulip')
    # inside: a dressing room
    for x in (42, 46, 50): b.set(x, 13, 10, 'lantern[hanging=true]')
    b.set(40, 10, 8, 'barrel[facing=south]'); b.set(40, 11, 8, 'potted_fern'); b.set(40, 10, 9, 'chest[facing=east]'); b.set(52, 10, 8, 'loom[facing=south]'); b.set(51, 10, 8, 'red_wool'); b.set(52, 10, 9, 'jukebox'); b.set(52, 11, 9, 'creeper_head[rotation=4]')
    b.fill(43, 11, 8, 49, 11, 8, 'white_stained_glass_pane') if False else b.fill(43, 10, 8, 49, 10, 8, 'spruce_slab[type=top]')
    for x, s in ((43, 'red_candle[candles=3,lit=true]'), (45, 'flower_pot'), (47, 'cake'), (49, 'candle[candles=2,lit=true]')): b.set(x, 11, 8, s)
    b.fill(42, 10, 10, 50, 10, 11, lambda x, y, z: ('red_carpet', 'yellow_carpet')[x % 2])

def booth(b, x, z, c, front='south'):
    """Free standing ticket booth, 3 x 3, walkable round."""
    b.walls(x, 9, z, x + 2, 9, z + 2, c); b.walls(x, 10, z, x + 2, 11, z + 2, None)
    for i in (0, 2):
        for j in (0, 2): b.fill(x + i, 9, z + j, x + i, 11, z + j, 'stripped_dark_oak_log')
    b.set(x + 1, 9, z + 1, 'chest'); b.set(x + 1, 10, z + 1, 'yellow_wool'); b.fill(x, 12, z, x + 2, 12, z + 2, lambda i, y, j: (WHITE, c)[(i + j) % 2]); b.set(x + 1, 13, z + 1, c); b.set(x + 1, 14, z + 1, 'lantern')
    for i, j, f in ((1, -1, 'north'), (1, 3, 'south'), (-1, 1, 'west'), (3, 1, 'east')): b.set(x + i, 12, z + j, 'dark_oak_trapdoor[facing=%s,half=top]' % f)

def plaza(b):
    booth(b, 35, 15, RED); booth(b, 55, 15, RED)
    # the face stands on a stage wall with a gap at either end; the mouth is five wide
    for a, c in ((37, 42), (50, 55)): b.fill(a, 9, 25, c, 11, 27, lambda x, y, z: (RED, WHITE)[(x // 2) % 2]); b.fill(a, 12, 25, c, 12, 27, 'waxed_oxidized_cut_copper')
    for x in (37, 55): b.fill(x, 9, 25, x, 11, 25, 'stripped_dark_oak_log'); b.fill(x, 9, 27, x, 11, 27, 'stripped_dark_oak_log'); b.set(x, 13, 26, 'lantern')
    for x in (38, 54): b.set(x, 10, 24, 'stone_button[face=wall,facing=north]')
    for x in range(43, 50): b.set(x, 8, 25, 'red_wool'); b.set(x, 8, 26, 'red_wool'); b.set(x, 8, 27, 'red_wool')
    # planter with the flower clock: first cover after release
    for x in range(41, 52):
        for z in range(18, 23):
            d = (x - 46) ** 2 / 25 + (z - 20) ** 2 / 4.6
            if d <= 1.05:
                ed = d > .55; b.set(x, 9, z, 'smooth_sandstone' if ed else 'grass_block')
                if not ed: b.set(x, 10, z, ('red_tulip', 'white_tulip', 'dandelion', 'orange_tulip', 'oxeye_daisy')[(x + z) % 5])
                elif (x + z) % 4 == 0: b.set(x, 10, z, 'potted_red_tulip')
    for x in (43, 49): b.set(x, 10, 20, 'lantern')
    # queue fences lead to the booths and break the long look across the square
    for z in range(20, 24): b.set(36, 9, z, 'spruce_fence'); b.set(56, 9, z, 'spruce_fence')
    for x in range(33, 37): b.set(x, 9, 23, 'spruce_fence')
    for x in range(56, 60): b.set(x, 9, 23, 'spruce_fence')
    for x, z in ((32, 8), (60, 8), (32, 22), (60, 22)): lamp(b, x, z, 5)
    for x, f in ((33, 'east'), (59, 'west')): b.fill(x, 9, 10, x, 9, 12, 'spruce_stairs[facing=%s]' % OPP[f]); b.set(x, 9, 9, 'barrel[facing=up]'); b.set(x, 9, 13, 'barrel[facing=up]'); b.set(x, 10, 13, 'potted_blue_orchid')
    for x, z, s in ((34, 7, ['yellow_wool', 'yellow_wool']), (35, 7, ['hay_block', 'red_wool']), (36, 7, ['hay_block']), (56, 7, ['barrel[facing=up]', 'barrel[facing=south]']), (57, 7, ['barrel[facing=up]']), (58, 7, ['white_wool'])): crate(b, x, 9, z, *s)
    for x in (31, 61): # wall between plaza and its neighbours, wide open in the middle
        for z in list(range(7, 13)) + list(range(18, 28)): b.fill(x, 9, z, x, 10, z, 'spruce_planks' if x == 31 else TEAL); b.set(x, 11, z, 'dark_oak_slab')
        for z in (12, 18): b.fill(x, 9, z, x, 12, z, 'stripped_dark_oak_log'); b.set(x, 13, z, 'lantern')
    b.set(37, 11, 28, 'stone_button[face=wall,facing=south]') if False else None

def gates(b):
    """Beams that carry the area names."""
    for x in (31, 61): b.fill(x, 13, 12, x, 13, 18, 'stripped_dark_oak_log[axis=z]'); b.fill(x, 14, 13, x, 14, 17, 'dark_oak_slab'); b.set(x, 14, 12, 'lantern'); b.set(x, 14, 18, 'lantern')

def yard(b):
    """Storage yard: the densest cover of the shore, with the painters' workshop."""
    X0, X1, Z0, Z1 = 9, 20, 8, 16
    b.fill(X0, 8, Z0, X1, 8, Z1, lambda x, y, z: 'smooth_stone' if (x + z) % 4 else 'stone'); b.walls(X0, 9, Z0, X1, 12, Z1, lambda x, y, z: 'stripped_dark_oak_log' if x in (X0, X1) and z in (Z0, Z1) else 'bricks' if y == 9 else 'red_terracotta' if y < 12 else 'stripped_dark_oak_log[axis=%s]' % ('x' if z in (Z0, Z1) else 'z'))
    b.fill(13, 9, Z1, 16, 11, Z1, None); b.fill(X1, 9, 11, X1, 11, 13, None); b.fill(X0, 9, 13, X0, 11, 14, None); b.fill(11, 10, Z0, 12, 11, Z0, 'glass_pane'); b.fill(15, 10, Z0, 17, 11, Z0, 'glass_pane'); b.fill(X0, 10, 10, X0, 11, 11, 'glass_pane')
    for i in range(5):
        y = 13 + i; a, c = Z0 - 1 + i, Z1 + 1 - i
        for x in range(X0 - 1, X1 + 2): b.set(x, y, a, 'waxed_weathered_cut_copper_stairs[facing=south]' if (x * 5 + i) % 4 else 'waxed_oxidized_cut_copper_stairs[facing=south]'); b.set(x, y, c, 'waxed_weathered_cut_copper_stairs[facing=north]' if (x * 3 + i) % 4 else 'waxed_oxidized_cut_copper_stairs[facing=north]')
        for x in (X0, X1): b.fill(x, y, a + 1, x, y, c - 1, 'spruce_planks')
    b.fill(X0 - 1, 17, 12, X1 + 1, 17, 12, 'waxed_oxidized_cut_copper_slab'); b.fill(X0 + 1, 13, 12, X1 - 1, 13, 12, 'stripped_spruce_log[axis=x]')
    for x in (12, 17): b.set(x, 12, 12, 'lantern[hanging=true]')
    # workshop: benches with a gap underneath, paint shelf, carousel horse on the stand
    for x in range(10, 14): b.set(x, 10, 9, 'spruce_slab[type=bottom]') if x in (11, 12) else (b.set(x, 9, 9, 'spruce_fence'), b.set(x, 10, 9, 'spruce_slab[type=bottom]'))
    b.set(10, 11, 9, 'potted_cactus'); b.set(12, 11, 9, 'lantern'); b.set(13, 11, 9, 'white_candle[candles=3]')
    for i, c in enumerate(('red', 'orange', 'yellow', 'lime', 'cyan')): b.set(14 + i, 9, 9, c + '_concrete'); b.set(14 + i, 10, 9, (c + '_wool', 'flower_pot', c + '_concrete_powder', 'barrel[facing=up]', c + '_wool')[i])
    for x, z, s in ((19, 9, ['barrel[facing=up]', 'barrel[facing=up]', 'potted_fern']), (19, 10, ['barrel[facing=west]']), (10, 10, ['anvil[facing=south]']), (10, 12, ['smithing_table']), (10, 15, ['cartography_table', 'cake']), (11, 15, ['grindstone[face=floor]']), (12, 15, ['stonecutter']), (17, 15, ['white_wool', 'white_wool']), (18, 15, ['white_wool']), (19, 15, ['crafting_table', 'red_wool'])): crate(b, x, 9, z, *s)
    b.fill(14, 9, 11, 16, 9, 13, 'light_gray_carpet'); b.set(15, 9, 12, 'white_carpet')
    # crate rows: three lanes with gaps, two and three high, one crawl hole
    C = ('oak_planks', 'spruce_planks', 'birch_planks', 'oak_planks', 'barrel[facing=up]')
    for x0, x1, z0, z1, h in ((22, 23, 9, 13, 2), (26, 28, 9, 10, 3), (26, 27, 13, 16, 2), (12, 15, 19, 20, 2), (18, 20, 20, 21, 3), (23, 25, 19, 20, 2), (13, 14, 23, 26, 2), (18, 19, 24, 26, 1), (23, 24, 23, 26, 3)):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                n = max(0, h - R.choice((0, 0, 0, 1, 1, 2)))
                for y in range(n): b.set(x, 9 + y, z, pick(*C))
                if n and R.random() < .3: b.set(x, 9 + n, z, pick('lantern', 'flower_pot', 'red_wool', 'yellow_wool', 'potted_dead_bush', 'spruce_slab', 'white_carpet', 'light_blue_carpet', 'barrel[facing=up]'))
    b.fill(18, 9, 20, 20, 9, 20, None)
    for x, z, s in ((8, 18, ['hay_block', 'hay_block']), (8, 19, ['hay_block[axis=x]', 'hay_block']), (9, 18, ['hay_block[axis=z]']), (8, 22, ['spruce_log[axis=z]', 'spruce_log[axis=z]']), (9, 22, ['spruce_log[axis=z]']), (8, 23, ['spruce_log[axis=z]', 'spruce_log[axis=z]']), (9, 23, ['spruce_log[axis=z]']),
                    (28, 19, ['red_concrete', 'white_concrete']), (28, 20, ['white_concrete']), (28, 21, ['red_concrete', 'red_concrete', 'white_concrete']), (28, 25, ['waxed_copper_bulb[lit=true]']), (27, 25, ['waxed_copper_bulb', 'waxed_copper_bulb']), (28, 26, ['waxed_copper_bulb']), (30, 8, ['composter', None]), (29, 8, ['composter[level=6]']), (22, 16, ['red_wool', 'orange_wool']), (24, 9, ['cyan_wool', 'cyan_wool']), (24, 10, ['cyan_wool']), (30, 23, ['jack_o_lantern[facing=west]']), (16, 27, ['yellow_glazed_terracotta']), (11, 25, ['cauldron'])): crate(b, x, 9, z, *[q for q in s if q])
    for x in list(range(11, 14)) + list(range(20, 28)): b.fill(x, 9, 28, x, 10, 28, 'spruce_planks'); b.set(x, 11, 28, 'dark_oak_slab')
    for x, z in ((13, 28), (20, 28), (27, 28)): b.fill(x, 9, z, x, 11, z, 'stripped_dark_oak_log'); b.set(x, 12, z, 'lantern')
    b.fill(24, 9, 17, 24, 13, 17, 'spruce_fence'); b.fill(24, 14, 17, 25, 14, 17, 'stripped_spruce_log[axis=x]'); b.set(25, 13, 17, 'chain'); b.set(25, 9, 17, 'barrel[facing=up]')
    lamp(b, 21, 18, 5); lamp(b, 10, 21, 4); lamp(b, 25, 12, 5)

FOOD = [(63, 'pink', 'candy'), (69, 'orange', 'pumpkin'), (75, 'white', 'cake'), (81, 'lime', 'melon')]
def food(b):
    """Stall row with a service alley behind, street, raised terrace."""
    for x0, c, k in FOOD:
        x1 = x0 + 5; st = lambda x, y, z: ('white' if (x - x0) % 2 else c if c != 'white' else 'red') + '_wool'
        b.fill(x0, 8, 10, x1, 8, 14, lambda x, y, z: ('white_terracotta', 'light_gray_terracotta')[(x + z) % 2])
        for x in (x0, x1): b.fill(x, 9, 10, x, 12, 10, 'stripped_dark_oak_log'); b.fill(x, 9, 14, x, 11, 14, 'spruce_fence'); b.fill(x, 9, 11, x, 9, 11, 'spruce_planks')
        b.fill(x0 + 1, 9, 10, x1 - 1, 12, 10, 'white_terracotta'); b.fill(x0 + 1, 9, 10, x1 - 1, 9, 10, 'spruce_planks'); b.fill(x0 + 2, 9, 10, x0 + 3, 11, 10, None)
        b.fill(x0, 13, 9, x1, 13, 12, st); b.fill(x0, 12, 13, x1, 12, 14, st); b.fill(x0, 14, 9, x1, 14, 9, 'dark_oak_slab')
        b.fill(x0 + 1, 9, 13, x1 - 1, 9, 13, 'barrel[facing=south]' if c != 'white' else 'smooth_quartz'); b.set(x0 + 1 if c != 'lime' else x1 - 1, 9, 13, None); b.set(x0 + 4, 12, 11, 'lantern[hanging=true]')
        goods = dict(candy=['pink_wool', 'white_wool', 'magenta_wool', 'pink_wool'], pumpkin=['pumpkin', 'jack_o_lantern[facing=south]', 'carved_pumpkin[facing=south]', 'pumpkin'], cake=['cake', 'cake[bites=2]', 'red_candle_cake[lit=true]', 'cake'], melon=['melon', 'moss_block', 'melon', 'red_mushroom_block'])[k]
        for i, g in enumerate(goods):
            if (x0 + 1 + i, 9, 13) in b.b: b.set(x0 + 1 + i, 10, 13, g)
        for i, x in enumerate((x0 + 1, x1 - 1)): b.set(x, 9, 11, goods[i]); b.set(x, 10, 11, goods[2 + i]) if i == 0 or k in ('melon', 'pumpkin') else None
        b.set(x0 + 2 if c == 'lime' else x1 - 1, 9, 12, dict(candy='water_cauldron[level=3]', pumpkin='smoker[facing=west,lit=true]', cake='furnace[facing=west,lit=true]', melon='composter[level=5]')[k])
        b.set(x0 + 5 if x0 < 81 else x0, 9, 15, dict(candy='potted_pink_tulip', pumpkin='pumpkin', cake='barrel[facing=up]', melon='melon')[k])
    b.fill(87, 9, 10, 87, 11, 14, 'spruce_planks') if False else None
    # alley behind the stalls: deliveries and bins
    for x, z, s in ((63, 7, ['barrel[facing=up]', 'barrel[facing=up]']), (64, 7, ['barrel[facing=south]']), (68, 7, ['pink_wool', 'white_wool']), (71, 7, ['composter[level=7]']), (72, 7, ['composter']), (74, 7, ['pumpkin', 'pumpkin']), (75, 7, ['pumpkin']), (79, 7, ['oak_planks', 'oak_planks']), (80, 7, ['birch_planks']), (84, 7, ['melon', 'melon']), (85, 7, ['hay_block']), (88, 7, ['barrel[facing=up]', 'spruce_planks']), (89, 7, ['spruce_planks']), (68, 11, ['oak_planks']), (62, 9, ['potted_fern']), (90, 12, ['hay_block', 'hay_block']), (91, 12, ['hay_block']), (91, 13, ['hay_block', 'pumpkin']), (91, 18, ['barrel[facing=up]', 'barrel[facing=up]']), (90, 18, ['barrel[facing=west]'])): crate(b, x, 9, z, *s)
    # terrace, one step up, with tables on legs
    b.fill(66, 9, 21, 88, 9, 27, lambda x, y, z: ('white_terracotta', 'cyan_terracotta')[(x // 2 + z // 2) % 2]); b.walls(66, 9, 21, 88, 9, 27, 'smooth_sandstone')
    for x0, x1 in ((69, 72), (80, 83)):
        for z, f in ((21, 'south'), (27, 'north')): b.fill(x0, 9, z, x1, 9, z, 'sandstone_stairs[facing=%s]' % f)
    for x, f in ((66, 'east'), (88, 'west')): b.fill(x, 9, 23, x, 9, 25, 'sandstone_stairs[facing=%s]' % f)
    for x in list(range(66, 69)) + list(range(73, 80)) + list(range(84, 89)):
        for z in (21, 27):
            if x not in (75, 76, 77) or z == 21: b.set(x, 10, z, 'spruce_fence')
    for i, (x, z) in enumerate(((68, 23), (74, 23), (78, 25), (85, 23))):
        b.set(x, 10, z, 'spruce_fence'); b.set(x + 1, 10, z + 1, 'spruce_fence'); b.fill(x, 11, z, x + 1, 11, z + 1, 'spruce_slab[type=bottom]')
        b.set(x - 1, 10, z, 'spruce_stairs[facing=west]'); b.set(x + 2, 10, z + 1, 'spruce_stairs[facing=east]'); b.set(x, 12, z, ('cake', 'potted_oxeye_daisy', 'cake[bites=3]', 'red_candle[candles=2,lit=true]')[i]); b.set(x + 1, 12, z + 1, ('flower_pot', 'candle[candles=3,lit=true]', 'potted_azure_bluet', 'cake')[i]) if i != 2 else None
    b.fill(75, 10, 27, 77, 12, 27, None); b.fill(81, 10, 24, 82, 10, 25, 'hay_block'); b.set(81, 11, 24, 'pumpkin'); b.set(82, 11, 25, 'white_wool')
    lamp(b, 73, 21, 4, 10); lamp(b, 79, 27, 4, 10); lamp(b, 84, 21, 4, 10); lamp(b, 63, 19, 5); lamp(b, 90, 21, 5); lamp(b, 63, 26, 5)
    for x, z, s in ((62, 24, ['hay_block']), (63, 23, ['melon']), (90, 26, ['barrel[facing=up]', 'cake']), (91, 26, ['oak_planks', 'oak_planks']), (91, 27, ['oak_planks']), (91, 25, ['birch_planks'])): crate(b, x, 9, z, *s)
    for x in range(65, 91):
        if not 73 <= x <= 78 and not x in (83, 84, 85) and x % 3: b.set(x, 9, 29, pick('potted_allium', 'flowering_azalea_leaves[persistent=true]', 'azalea_leaves[persistent=true]', 'azalea_leaves[persistent=true]')) if (x - 75.5) ** 2 + (29 - 41) ** 2 > 14 ** 2 else None

# ---------------------------------------------------------------- the pier
CAR = (21.5, 38.5)
def carousel(b):
    """Round platform, drum in the middle; the revolving animals and the canopy are meshes."""
    for x in range(12, 32):
        for z in range(29, 48):
            d = math.hypot(x + .5 - CAR[0], z + .5 - CAR[1])
            if d < 7.6: b.set(x, 9, z, 'smooth_quartz_slab' if d > 6.7 else ('red_nether_brick_slab', 'smooth_sandstone_slab')[int((math.atan2(z + .5 - CAR[1], x + .5 - CAR[0]) + math.pi) / math.pi * 8) % 2])
    for x in range(19, 24):
        for z in range(36, 41):
            d = math.hypot(x + .5 - CAR[0], z + .5 - CAR[1])
            if d < 2.7: b.set(x, 9, z, 'smooth_quartz'); b.fill(x, 10, z, x, 13, z, None)
            if d < 1.6: b.fill(x, 10, z, x, 14, z, (TEAL, GOLD, RED, WHITE)[(x + z) % 4])
    for x, z in ((19, 37), (23, 39), (20, 40), (22, 36)): b.set(x, 10, z, pick('jukebox', 'note_block', 'barrel[facing=up]', 'yellow_wool'))
    # square furniture
    for x, z in ((14, 31), (29, 31), (14, 45), (29, 46)): lamp(b, x, z, 5)
    for x, f, z in ((13, 'west', 36), (31, 'east', 40), (13, 'west', 43), (31, 'east', 33)): b.fill(x, 9, z, x, 9, z + 2, 'oak_stairs[facing=%s]' % f); b.set(x, 9, z + 3, 'potted_orange_tulip'); b.set(x, 9, z - 1, 'barrel[facing=up]')
    b.fill(23, 9, 30, 27, 9, 30, 'spruce_planks'); b.fill(23, 10, 30, 27, 11, 30, lambda x, y, z: ('light_blue_concrete', 'light_blue_concrete', 'cyan_concrete')[(x + y) % 3]); b.set(24, 11, 30, None); b.set(26, 10, 30, None); b.fill(23, 12, 30, 27, 12, 30, 'spruce_slab')    # photo wall
    for x, z, s in ((16, 30, ['white_wool', 'red_wool']), (17, 30, ['red_wool']), (16, 46, ['yellow_concrete', 'red_concrete']), (17, 46, ['light_blue_concrete']), (18, 46, ['white_concrete']), (33, 45, ['pink_wool', 'pink_wool']), (33, 46, ['white_wool']), (33, 30, ['barrel[facing=up]', 'potted_poppy']), (8, 44, ['oak_planks', 'spruce_planks']), (8, 45, ['oak_planks']), (9, 44, ['lantern'])): crate(b, x, 9, z, *s)

def carousel_rail(b):
    """The animals sweep over the platform, so it is a show: rail outside, protected inside."""
    ring = {(x, z) for x in range(10, 34) for z in range(27, 51) if math.hypot(x + .5 - CAR[0], z + .5 - CAR[1]) < 7.6}
    for x, z in {(x + i, z + j) for x, z in ring for i in (-1, 0, 1) for j in (-1, 0, 1)} - ring: b.set(x, 9, z, ('spruce_fence', 'birch_fence')[(x + z) % 2])
    for x, z, f in ((21, 30, 'north'), (21, 46, 'south'), (13, 38, 'west'), (29, 38, 'east')): b.set(x, 9, z, 'spruce_fence_gate[facing=%s]' % f)

def stall(b, side, z0, c, kind):
    """Game stall, 7 deep, 6 wide: counter, stepped prize wall, side openings so it can be walked through."""
    X = (lambda d: 43 - d) if side == 'w' else (lambda d: 53 + d); f = 'east' if side == 'w' else 'west'; bk = OPP[f]
    P = lambda d, y, w, s, nbt=None: b.set(X(d), y, z0 + w, 'warped_planks' if s == 'cyan_terracotta' else s, nbt)
    for w in range(6):
        for d in range(7): P(d, 8, w, ('stripped_birch_log[axis=x]', 'birch_planks')[w % 2])
        for y in range(9, 13): P(6, y, w, ('white' if w % 2 else c) + ('_wool' if y > 9 else '_terracotta'))
        for d in range(1, 7): P(d, 13, w, ('white' if (w % 2) else c) + '_wool')
        P(0, 12, w, ('white' if w % 2 else c) + '_wool'); P(3, 14, w, 'dark_oak_slab')
        P(4, 9, w, 'spruce_planks'); P(5, 9, w, 'spruce_planks'); P(5, 10, w, 'spruce_planks')
    for w in (0, 5):
        P(0, 9, w, 'stripped_dark_oak_log'); P(0, 10, w, 'dark_oak_fence'); P(0, 11, w, 'dark_oak_fence')
        for d in (4, 5):
            for y in range(9, 13): P(d, y, w, c + '_terracotta' if y == 9 else 'stripped_birch_log[axis=y]' if d == 5 else 'birch_planks')
        for d in range(1, 4): P(d, 12, w, 'spruce_slab[type=top]')
    for w in range(1, 5): P(1, 9, w, 'barrel[facing=%s]' % f if w % 2 else c + '_terracotta')
    P(3, 12, 1, 'lantern[hanging=true]'); P(3, 12, 4, 'lantern[hanging=true]')
    A = lambda d, w, *s: [P(d, {4: 10, 5: 11, 1: 10, 2: 9, 3: 9}[d] + i, w, q) for i, q in enumerate(s)]
    rot = {'east': 4, 'west': 12}[f]
    if kind == 'pots':
        for w in range(1, 5): A(4, w, pick('decorated_pot', 'flower_pot', 'decorated_pot')); A(5, w, pick('decorated_pot', 'potted_red_tulip', 'decorated_pot', 'flower_pot'))
        A(1, 2, 'flower_pot'); A(2, 4, 'decorated_pot')
    if kind == 'wool':
        for w, (p, q) in zip(range(1, 5), (('red', 'yellow'), ('light_blue', 'pink'), ('lime', 'red'), ('yellow', 'cyan'))): A(4, w, p + '_wool'); A(5, w, q + '_wool')
        A(4, 2, 'light_blue_wool', 'white_wool'); A(1, 1, 'pink_wool'); A(2, 4, 'red_wool', 'yellow_wool')
    if kind == 'duck':
        for w in range(1, 5): A(2, w, 'water_cauldron[level=3]') if w != 1 else None; A(4, w, ('yellow_wool', 'sponge', 'horn_coral_block', 'yellow_wool')[w - 1]); A(5, w, ('lantern', 'yellow_concrete', 'sea_pickle[pickles=3,waterlogged=false]', 'yellow_concrete')[w - 1])
        A(1, 3, 'yellow_wool')
    if kind == 'heads':
        for w, h in zip(range(1, 5), ('zombie_head', 'skeleton_skull', 'creeper_head', 'piglin_head')): A(4, w, '%s[rotation=%d]' % (h, rot)); A(5, w, '%s[rotation=%d]' % (('creeper_head', 'piglin_head', 'zombie_head', 'player_head')[w - 1], rot))
        A(1, 2, 'skeleton_skull[rotation=%d]' % rot); A(2, 1, 'note_block')
    if kind == 'tiles':
        for w, p in zip(range(1, 5), ('yellow', 'light_blue', 'red', 'lime')): A(4, w, p + '_glazed_terracotta[facing=%s]' % f); A(5, w, ('white', 'orange', 'cyan', 'magenta')[w - 1] + '_glazed_terracotta[facing=%s]' % f)
        A(2, 2, 'orange_glazed_terracotta'); A(2, 3, 'white_carpet'); A(1, 4, 'flower_pot')
    if kind == 'target':
        for w in range(1, 5): A(4, w, ('target', 'hay_block', 'target', 'hay_block')[w - 1]); A(5, w, ('hay_block', 'target', 'hay_block', 'jack_o_lantern[facing=%s]' % f)[w - 1])
        A(1, 1, 'red_candle[candles=4]'); A(2, 4, 'hay_block')
    P(-1 if False else 0, 11, 0, 'dark_oak_fence')

STALLS = [('w', 30, 'red', 'wool'), ('w', 39, 'cyan', 'duck'), ('w', 48, 'yellow', 'pots'), ('e', 30, 'yellow', 'target'), ('e', 39, 'red', 'heads'), ('e', 48, 'cyan', 'tiles')]
def midway(b):
    for s in STALLS: stall(b, *s)
    # islands break the avenue in three
    for x, z, c in ((47, 34, 'cyan'), (48, 51, 'red')):
        b.fill(x - 1, 9, z, x + 1, 9, z + 2, 'smooth_sandstone'); b.set(x, 9, z + 1, 'grass_block'); b.set(x, 10, z + 1, 'flowering_azalea'); b.set(x - 1, 10, z, c + '_concrete'); b.set(x + 1, 10, z + 2, 'potted_oxeye_daisy'); b.set(x + 1, 10, z, 'lantern'); b.set(x - 1, 10, z + 2, 'yellow_wool')
    b.fill(46, 9, 42, 50, 9, 44, 'oak_slab'); b.fill(47, 9, 43, 49, 9, 43, 'oak_planks')                                                                     # high striker, tower is a mesh
    for x, s in ((46, 'barrel[facing=up]'), (50, 'hay_block')): b.set(x, 9, 45, s)
    for x, z in ((45, 31), (51, 37), (45, 40), (51, 46), (45, 55), (51, 56)): lamp(b, x, z, 4)
    for x, z, f in ((44, 36, 'west'), (52, 45, 'east'), (44, 46, 'west'), (52, 36, 'east')): b.fill(x, 9, z, x, 9, z + 1, 'oak_stairs[facing=%s]' % f)
    # back lanes: leftovers
    for x, z, s in ((36, 31, ['hay_block', 'hay_block']), (36, 32, ['hay_block']), (36, 37, ['red_wool']), (36, 42, ['barrel[facing=up]', 'barrel[facing=up]']), (36, 43, ['barrel[facing=east]']), (36, 50, ['decorated_pot']), (36, 51, ['oak_planks', 'decorated_pot']), (36, 52, ['oak_planks']), (60, 31, ['target', 'target']), (60, 32, ['hay_block']), (60, 40, ['oak_planks', 'spruce_planks']), (60, 41, ['oak_planks', 'skeleton_skull[rotation=4]']), (60, 46, ['yellow_glazed_terracotta', 'cyan_glazed_terracotta']), (60, 52, ['white_concrete', 'cyan_concrete']), (60, 53, ['red_concrete']), (40, 37, ['oak_slab']), (56, 38, ['barrel[facing=up]']), (39, 46, ['yellow_wool', 'light_blue_wool']), (57, 46, ['composter[level=5]'])): crate(b, x, 9, z, *s)

def mirrors(b):
    """Colour maze. Every partition is one block thick, so cubes stand in it like pieces of wall."""
    X0, X1, Z0, Z1 = 10, 30, 48, 57; COL = ['red', 'yellow', 'light_blue', 'lime', 'magenta', 'orange', 'white', 'cyan']
    b.fill(X0, 8, Z0, X1, 8, Z1, lambda x, y, z: ('white_concrete', 'black_concrete')[(x + z) % 2]); b.walls(X0, 9, Z0, X1, 12, Z1, lambda x, y, z: COL[(x + z) // 2 % 8] + '_concrete' if y < 12 else WHITE)
    b.fill(X0 + 1, 13, Z0 + 1, X1 - 1, 13, Z1 - 1, lambda x, y, z: ('light_blue_stained_glass', 'white_stained_glass', 'yellow_stained_glass')[(x + z) // 2 % 3]); b.walls(X0, 13, Z0, X1, 13, Z1, 'waxed_oxidized_cut_copper_slab')
    cut = 52
    for i, x in enumerate((14, 18, 22, 26)):
        b.fill(x, 9, Z0 + 1, x, 12, Z1 - 1, lambda x_, y, z: COL[(i * 3 + z // 2) % 8] + ('_concrete' if y != 11 or z % 2 else '_stained_glass'))
        z = (49, 54, 49, 54)[i]; b.fill(x, 9, z, x, 11, z + 2, None)
        if i in (1, 2): z = (49, 54)[i - 1]; b.fill(x, 9, z, x, 11, z + 1, None)
    for i, x in enumerate(range(11, 30, 4)):
        b.fill(x, 9, cut, x + 2, 12, cut, lambda x_, y, z: COL[(i * 5 + x_) % 8] + '_concrete'); 
        if i != 2: b.fill(x, 9, cut, x + 2, 11, cut, None) if i in (0, 3) else b.fill(x + 1, 9, cut, x + 2, 11, cut, None)
    b.fill(19, 9, Z0, 21, 11, Z0, None); b.fill(X1, 9, 54, X1, 11, 56, None); b.fill(X0, 9, 49, X0, 11, 51, None); b.fill(23, 9, Z1, 25, 11, Z1, None)
    for x, y, z, s in ((11, 9, 56, 'red_concrete'), (13, 9, 53, 'yellow_concrete'), (17, 9, 51, 'light_blue_concrete'), (17, 10, 51, 'white_concrete'), (15, 9, 56, 'lime_wool'), (21, 9, 56, 'magenta_concrete'), (21, 10, 56, 'orange_concrete'), (19, 9, 53, 'white_wool'), (25, 9, 49, 'cyan_concrete'), (23, 9, 51, 'orange_concrete'), (27, 9, 49, 'yellow_concrete'), (27, 10, 49, 'red_concrete'), (29, 9, 51, 'light_blue_wool'), (29, 9, 49, 'lantern'), (27, 9, 56, 'lime_concrete')): b.set(x, y, z, s)
    for x, z in ((12, 50), (16, 55), (20, 50), (24, 55), (28, 50), (12, 55), (24, 50)): b.set(x, 13, z, 'sea_lantern')

TENT = (76., 41.5)
def tent(b):
    """Ring wall, stands with crawl room below, ring, two king poles. Canvas roof is a mesh."""
    cx, cz = TENT; op = lambda x, z: 74 <= x <= 77 or 40 <= z <= 42 and x < 70
    for x in range(62, 91):
        for z in range(27, 57):
            dx, dz = x + .5 - cx, z + .5 - cz; d = math.hypot(dx, dz); a = math.atan2(dz, dx) / math.pi * 180 % 360
            if d >= 13: continue
            seg = int(a / 7.5); gate = op(x, z)
            b.set(x, 8, z, 'smooth_sandstone' if gate and d > 5 else pick('sand', 'sand', 'smooth_sandstone', 'sand') if d < 5 else 'spruce_planks')
            if d >= 12: 
                if not gate: b.set(x, 9, z, 'red_concrete' if seg % 2 else 'smooth_quartz'); b.fill(x, 10, z, x, 12, z, 'red_wool' if seg % 2 else 'white_wool'); b.set(x, 13, z, GOLD)
                else: b.set(x, 13, z, GOLD); b.set(x, 12, z, 'red_wool')
                continue
            if gate or 86 <= x or 48 <= a % 180 <= 58 and False: continue
            fc = ('west' if dx > 0 else 'east') if abs(dx) > abs(dz) else ('north' if dz > 0 else 'south')
            fc = OPP[fc]
            if 5 <= d < 6: b.set(x, 9, z, ('red_wool', 'white_wool')[seg // 2 % 2])
            elif 8.2 <= d < 9.3: b.set(x, 9, z, 'spruce_stairs[facing=%s]' % fc)
            elif 9.3 <= d < 10.4: b.set(x, 10, z, 'oak_slab[type=bottom]' if (x + z) % 5 else 'oak_planks'); b.set(x, 9, z, 'spruce_fence') if (x * 2 + z) % 5 == 0 else None
            elif d >= 10.4: b.set(x, 11, z, 'oak_slab[type=bottom]' if (x * 3 + z) % 7 else 'oak_planks'); b.fill(x, 9, z, x, 10, z, 'spruce_fence') if (x + z * 2) % 5 == 0 else None
    for x, z in ((74, 30), (77, 30), (74, 52), (77, 52), (64, 39), (64, 43)): b.fill(x, 9, z, x, 11, z, 'stripped_dark_oak_log'); b.set(x, 12, z, 'waxed_copper_bulb[lit=true]') 
    for z in (36, 46): b.fill(76, 9, z, 76, 22, z, 'stripped_oak_log'); b.set(75, 12, z, 'lantern'); b.set(77, 12, z, 'lantern'); b.set(75, 11, z, 'oak_fence'); b.set(77, 11, z, 'oak_fence')
    # ring: pedestals, drums, hoops
    for x, z, s in ((73, 39, ['red_concrete', 'white_concrete', 'yellow_concrete']), (78, 38, ['white_wool', 'red_wool']), (79, 38, ['white_wool']), (73, 44, ['note_block']), (79, 44, ['light_blue_concrete', 'jack_o_lantern[facing=west]']), (78, 45, ['hay_block']), (74, 45, ['barrel[facing=up]', 'potted_red_tulip']), (78, 41, ['orange_wool'])): crate(b, x, 9, z, *s)
    for x, y, z, s in ((66, 9, 35, 'barrel[facing=up]'), (67, 9, 47, 'red_wool'), (84, 9, 36, 'hay_block'), (70, 9, 50, 'barrel[facing=east]'), (83, 9, 48, 'white_wool'), (81, 9, 31, 'yellow_wool'), (70, 9, 32, 'oak_planks'), (69, 11, 35, 'red_carpet'), (68, 11, 45, 'yellow_carpet'), (82, 11, 34, 'light_blue_carpet'), (71, 11, 48, 'red_carpet'), (66, 12, 38, 'potted_poppy'), (84, 11, 46, 'yellow_carpet'), (80, 12, 51, 'cake'), (69, 12, 32, 'red_wool')):
        if b.get(x, y, z)[0] in ('minecraft:air', 'minecraft:spruce_fence'): b.set(x, y, z, s)
    b.fill(86, 8, 38, 87, 8, 44, 'spruce_planks')                                    # backstage behind a curtain
    for z in range(36, 47):
        if z not in (40, 41, 42): b.fill(85, 9, z, 85, 11, z, 'red_wool') if math.hypot(85.5 - cx, z + .5 - cz) < 12 else None
    for x, z, s in ((87, 38, ['barrel[facing=up]', 'barrel[facing=up]']), (87, 44, ['oak_planks', 'red_wool']), (87, 45, ['white_wool'])): crate(b, x, 9, z, *s)
    b.fill(88, 9, 40, 88, 11, 42, None); b.fill(87, 9, 40, 87, 11, 42, None)          # stage door to the sea side
    for x, z, s in ((62, 30, ['spruce_planks', 'spruce_planks']), (63, 30, ['spruce_planks']), (62, 50, ['barrel[facing=up]']), (62, 33, ['red_wool', 'white_wool']), (91, 34, ['oak_planks', 'barrel[facing=up]']), (91, 35, ['oak_planks']), (91, 48, ['hay_block', 'hay_block']), (91, 49, ['hay_block']), (90, 52, ['cauldron']), (88, 31, ['white_wool', 'red_wool']), (89, 31, ['red_wool']), (88, 52, ['spruce_planks', 'potted_cactus']), (89, 53, ['spruce_planks']), (70, 57, ['oak_stairs[facing=south]']), (71, 57, ['oak_stairs[facing=south]'])): crate(b, x, 9, z, *s)
    for x, z in ((62, 36), (62, 47), (91, 40), (91, 55), (80, 56), (70, 55)): lamp(b, x, z, 5)

WHEEL = (20.5, 27., 69.5)
def ferris(b):
    # legs: block feet, mesh above
    for x in (11, 29):
        for z in (66, 72): b.fill(x, 9, z, x + 1, 10, z + 1, 'polished_blackstone_bricks'); b.fill(x, 11, z, x + 1, 11, z + 1, 'waxed_oxidized_cut_copper_slab')
    # low platform under the wheel, the machine house beside it
    b.fill(15, 9, 67, 26, 9, 71, 'spruce_slab'); 
    b.walls(15, 9, 74, 22, 11, 78, lambda x, y, z: RED if y == 9 else 'white_terracotta'); b.fill(14, 12, 73, 23, 12, 79, 'waxed_oxidized_cut_copper_slab'); b.fill(15, 12, 74, 22, 12, 78, 'waxed_oxidized_cut_copper')
    b.fill(18, 9, 74, 20, 11, 74, None); b.fill(22, 9, 76, 22, 11, 77, None); b.fill(16, 10, 78, 17, 10, 78, 'glass_pane'); b.fill(20, 10, 78, 21, 10, 78, 'glass_pane')
    for x, z, s in ((16, 75, ['blast_furnace[facing=east,lit=true]', 'waxed_copper_block']), (16, 76, ['waxed_copper_grate', 'waxed_copper_grate']), (16, 77, ['barrel[facing=up]', 'lantern']), (19, 77, ['anvil']), (21, 77, ['waxed_copper_bulb[lit=true]'])): crate(b, x, 9, z, *s)
    b.set(17, 10, 77, 'lever[face=wall,facing=north]') if False else None; b.set(20, 11, 76, 'lantern[hanging=true]')
    # queue: fences folded in three with open ends
    for x in range(9, 26):
        if x % 9 not in (0, 1): b.set(x, 9, 63, 'spruce_fence')
        if x % 9 not in (4, 5): b.set(x, 9, 65, 'spruce_fence')
    for x, z in ((8, 62), (27, 62), (13, 80 - 1), (31, 76), (8, 73)): lamp(b, x, z, 5)
    # gondolas waiting for paint, made of blocks
    for x, z, c in ((9, 76, 'red'), (30, 71, 'yellow'), (28, 77, 'cyan')):
        b.fill(x, 9, z, x + 2, 9, z + 2, c + '_concrete'); b.fill(x + 1, 9, z + 1, x + 1, 9, z + 1, 'spruce_slab'); b.set(x + 1, 9, z, None); b.set(x, 10, z + 2, 'dark_oak_fence'); b.set(x + 2, 10, z + 2, 'dark_oak_fence'); b.set(x, 10, z, 'dark_oak_fence')
    for x, z, s in ((8, 60, ['oak_planks', 'oak_planks']), (9, 60, ['oak_planks']), (8, 66, ['barrel[facing=up]', 'barrel[facing=up]']), (8, 67, ['barrel[facing=east]']), (8, 70, ['waxed_copper_bulb[lit=true]']), (13, 73, ['red_concrete']), (25, 74, ['oak_planks', 'yellow_wool']), (33, 67, ['hay_block']), (33, 68, ['hay_block', 'hay_block']), (25, 78, ['white_wool', 'cyan_wool']), (26, 78, ['white_wool']), (32, 58, ['barrel[facing=up]']), (13, 59, ['potted_fern'])): crate(b, x, 9, z, *s)
    b.fill(16, 9, 59, 18, 9, 59, 'oak_stairs[facing=north]')

def arcade(b):
    X0, X1, Z0, Z1 = 37, 57, 58, 70
    b.fill(X0, 8, Z0, X1, 8, Z1, lambda x, y, z: 'magenta_wool' if (x + z) % 8 == 0 else 'blue_wool' if (x - z) % 8 == 4 else 'purple_wool')
    b.walls(X0, 9, Z0, X1, 12, Z1, lambda x, y, z: 'stripped_dark_oak_log' if (x in (37, 42, 52, 57) and z in (Z0, Z1)) or (z in (58, 62, 66, 70)) and x in (X0, X1) else TEAL if y == 9 else 'white_terracotta' if y < 12 else GOLD)
    b.fill(X0, 13, Z0, X1, 13, Z1, 'dark_oak_planks'); b.fill(X0 + 1, 13, Z0 + 1, X1 - 1, 13, Z1 - 1, lambda x, y, z: ('spruce_planks', 'oak_planks', 'spruce_planks')[z % 3])
    for z in (Z0, Z1): b.fill(45, 9, z, 49, 11, z, None)
    b.fill(X0, 9, 63, X0, 11, 65, None); b.fill(X1, 9, 63, X1, 11, 65, None)
    for x0 in (39, 53): b.fill(x0, 10, Z0, x0 + 2, 11, Z0, 'white_stained_glass_pane'); b.fill(x0, 10, Z1, x0 + 2, 11, Z1, 'white_stained_glass_pane')
    def cab(x, z, f, c, k):
        v = DIR[f]; b.set(x, 9, z, c + '_concrete'); b.set(x, 10, z, (c + '_glazed_terracotta[facing=%s]' % f) if k % 3 else 'white_stained_glass'); b.set(x, 11, z, ('stripped_dark_oak_log[axis=%s]' % ('x' if v[0] == 0 else 'z')) if k % 2 else c + '_wool'); 
        if (x + v[0], 9, z + v[2]) not in b.b: b.set(x + v[0], 9, z + v[2], '%s_button[face=wall,facing=%s]' % (pick('stone', 'crimson', 'warped', 'birch'), f))
    cs = ['red', 'yellow', 'light_blue', 'lime', 'magenta', 'orange', 'cyan']
    for i, x in enumerate((40, 41, 42, 43)): cab(x, 61, 'south', cs[i], i); cab(x, 60, 'north', cs[i + 2], i + 1)
    for i, x in enumerate((51, 52, 53, 54)): cab(x, 68, 'north', cs[i + 1], i); cab(x, 67, 'north', cs[(i + 3) % 7], i + 2) if False else None
    for i, z in enumerate((64, 65, 66, 67)): cab(47, z, 'west', cs[i + 3], i + 1); cab(48, z, 'east', cs[i], i)
    for i, x in enumerate((39, 40, 41, 42)): cab(x, 69, 'north', cs[6 - i], i)
    # skee lanes, change counter, jukebox corner
    for i, z in enumerate((59, 60, 61)): b.fill(52, 9, z, 54, 9, z, ('birch_slab', 'spruce_slab')[i % 2]); b.set(55, 9, z, ('red', 'white', 'yellow')[i] + '_concrete'); b.set(55, 10, z, 'target'); b.set(56, 9, z, 'spruce_planks'); b.set(56, 10, z, 'spruce_planks')
    b.fill(38, 9, 66, 39, 9, 66, 'barrel[facing=up]'); b.set(38, 10, 66, 'cake'); b.set(38, 9, 67, 'jukebox'); b.set(38, 10, 67, 'potted_bamboo'); b.set(56, 9, 69, 'note_block'); b.set(56, 9, 68, 'jukebox'); b.set(56, 10, 69, 'yellow_wool'); b.set(38, 9, 59, 'barrel[facing=up]'); b.set(38, 10, 59, 'red_wool')
    for x, z in ((40, 64), (44, 60), (50, 61), (54, 64), (45, 68), (50, 68), (40, 68)): b.set(x, 12, z, 'lantern[hanging=true]')
    for x in (43, 51): b.fill(x, 9, 63, x, 12, 63, 'stripped_dark_oak_log')
    # roof: coaster station. track bed in the middle, platforms either side
    for x in range(X0, X1 + 1):
        for z in (Z0, Z1):
            if not (z == Z0 and x in (42, 43)) and not (z == Z1 and x in (50, 51)): b.set(x, 14, z, 'dark_oak_fence')
    for z in range(Z0, Z1 + 1):
        if z not in (59, 60, 63, 64, 65): b.set(X0, 14, z, 'dark_oak_fence')
        if z not in (60, 61, 63, 64, 65): b.set(X1, 14, z, 'dark_oak_fence')
    b.fill(39, 13, 63, 56, 13, 65, 'gravel')
    for x in (40, 46, 52, 56):
        for z in (61, 67): b.fill(x, 14, z, x, 17, z, 'stripped_oak_log')
    b.fill(39, 18, 60, 57, 18, 68, lambda x, y, z: ('red_wool' if (x // 2) % 2 else 'white_wool')); b.fill(39, 18, 63, 57, 18, 65, None)
    for x in (43, 49, 54):
        for z in (61, 67): b.set(x, 17, z, 'lantern[hanging=true]')
    for x, z, s in ((41, 69, ['barrel[facing=up]', 'barrel[facing=up]']), (42, 69, ['barrel[facing=north]']), (47, 69, ['yellow_wool', 'red_wool']), (45, 59, ['oak_stairs[facing=north]']), (46, 59, ['oak_stairs[facing=north]']), (47, 59, ['oak_stairs[facing=north]']), (51, 59, ['oak_planks', 'potted_red_tulip']), (55, 69, ['hay_block']), (54, 69, ['oak_planks', 'oak_planks']), (38, 61, ['lever[face=floor]']), (55, 59, ['red_concrete', 'white_concrete']), (44, 69, ['cyan_wool'])): crate(b, x, 14, z, *s)
    # stairs: queue ramp on the midway side, back stairs on the sea side
    for i in range(5):
        for z in (56, 57): b.set(37 + i, 9 + i, z, 'oak_stairs[facing=east]'); b.set(37 + i, 8 + i, z, 'oak_stairs[facing=west,half=top]') if i > 1 else (b.set(37 + i, 9, z, 'oak_planks') if i == 1 else None)
        for z in (71, 72): b.set(56 - i, 9 + i, z, 'oak_stairs[facing=west]'); b.set(56 - i, 8 + i, z, 'oak_stairs[facing=east,half=top]') if i > 1 else (b.set(56 - i, 9, z, 'oak_planks') if i == 1 else None)
        b.set(37 + i, 10 + i, 55, 'dark_oak_fence') if i else None; b.set(37 + i, 9 + i, 55, 'oak_planks'); b.set(56 - i, 10 + i, 73, 'dark_oak_fence') if i else None; b.set(56 - i, 9 + i, 73, 'oak_planks')
    b.fill(42, 13, 56, 43, 13, 57, 'oak_planks'); b.fill(50, 13, 71, 51, 13, 72, 'oak_planks'); b.fill(44, 14, 56, 44, 14, 57, 'dark_oak_fence'); b.fill(42, 14, 55, 44, 14, 55, 'dark_oak_fence'); b.fill(42, 13, 55, 44, 13, 57, 'oak_planks'); b.fill(49, 13, 71, 51, 13, 73, 'oak_planks'); b.fill(49, 14, 71, 49, 14, 72, 'dark_oak_fence'); b.fill(49, 14, 73, 51, 14, 73, 'dark_oak_fence')
    for x, z in ((44, 55), (49, 73)): b.fill(x, 9, z, x, 12, z, 'stripped_dark_oak_log')
    # bridges
    b.fill(58, 13, 60, 61, 13, 61, 'spruce_planks'); b.fill(58, 14, 59, 61, 14, 59, 'dark_oak_fence'); b.fill(58, 13, 59, 61, 13, 59, 'stripped_dark_oak_log[axis=x]'); b.fill(58, 14, 62, 61, 14, 62, 'dark_oak_fence'); b.fill(58, 13, 62, 61, 13, 62, 'stripped_dark_oak_log[axis=x]')
    b.fill(29, 13, 59, 36, 13, 60, 'spruce_planks')
    for z in (58, 61): b.fill(29, 13, z, 36, 13, z, 'stripped_dark_oak_log[axis=x]'); b.fill(29, 14, z, 36, 14, z, 'dark_oak_fence')
    for x in (30, 35):
        for z in (58, 61): b.fill(x, 9, z, x, 12, z, 'dark_oak_fence')
    for i in range(5):
        for z in (59, 60): b.set(28 - i, 13 - i, z, 'oak_stairs[facing=east]'); b.fill(28 - i, 9, z, 28 - i, 12 - i, z, 'spruce_planks') if i in (3,) else None
    # lanes beside the arcade
    for x, z, s in ((35, 63, ['barrel[facing=up]']), (35, 68, ['magenta_concrete', 'cyan_wool']), (35, 69, ['light_blue_concrete']), (59, 67, ['barrel[facing=up]', 'barrel[facing=up]']), (59, 68, ['white_wool']), (60, 73, ['oak_planks', 'spruce_planks']), (36, 73, ['oak_planks'])): crate(b, x, 9, z, *s)
    for x, z in ((35, 71), (60, 64), (60, 76)): lamp(b, x, z, 4)

def ghost(b):
    X0, X1, Z0, Z1 = 62, 87, 61, 74
    wall = lambda x, y, z: ('purple_terracotta' if (x + z) // 2 % 2 else 'blue_terracotta') if 9 < y < 12 else 'deepslate_bricks' if y == 9 else 'polished_blackstone_bricks'
    b.fill(X0, 8, Z0, X1, 8, Z1, lambda x, y, z: ('deepslate_tiles', 'polished_blackstone_bricks')[(x // 2 + z // 2) % 2] if noise(x, z, 3, 9) < .72 else 'cracked_deepslate_tiles'); b.walls(X0, 9, Z0, X1, 12, Z1, wall); b.fill(X0, 13, Z0, X1, 13, Z1, lambda x, y, z: 'spruce_planks' if (z * 5 + x // 7) % 6 == 0 else 'dark_oak_planks')
    for x in (70, 79):
        b.fill(x, 9, Z0 + 1, x, 12, Z1 - 1, lambda x_, y, z: 'deepslate_bricks' if y < 11 else 'polished_blackstone_bricks'); b.fill(x, 9, 64, x, 11, 66, None); b.fill(x, 9, 70 if x == 70 else 69, x, 11, 72 if x == 70 else 71, None)
    b.fill(64, 9, Z0, 66, 11, Z0, None); b.fill(83, 9, Z0, 85, 11, Z0, None); b.fill(73, 9, Z1, 75, 11, Z1, None); b.fill(X0, 9, 70, X0, 11, 72, None)
    # rails: out of one mouth, into the other
    for x in range(65, 85): b.set(x, 9, 65, 'rail[shape=east_west]'); b.set(x, 9, 60, 'rail[shape=east_west]') if not 65 < x < 84 or True else None
    for z in range(61, 65): b.set(65, 9, z, 'rail'); b.set(84, 9, z, 'rail')
    b.set(65, 9, 65, 'rail[shape=north_east]'); b.set(84, 9, 65, 'rail[shape=north_west]'); b.set(65, 9, 60, 'rail[shape=south_east]'); b.set(84, 9, 60, 'rail[shape=south_west]')
    b.fill(73, 9, 60, 76, 9, 60, None)                                                 # the level crossing nobody finished
    # A pumpkin patch
    for x, z, s in ((63, 62, ['pumpkin']), (68, 62, ['jack_o_lantern[facing=south]', 'carved_pumpkin[facing=south]']), (69, 63, ['pumpkin']), (63, 67, ['jack_o_lantern[facing=east]']), (64, 68, ['carved_pumpkin[facing=east]']), (67, 68, ['hay_block', 'jack_o_lantern[facing=north]']), (68, 69, ['pumpkin']), (69, 68, ['hay_block']), (63, 73, ['dead_bush']), (66, 73, ['pumpkin', 'pumpkin']), (67, 73, ['pumpkin']), (69, 73, ['potted_dead_bush']), (69, 62, ['cobweb'])): crate(b, x, 9, z, *s)
    b.fill(66, 8, 68, 69, 8, 69, 'podzol'); b.set(63, 8, 73, 'coarse_dirt')
    # B haunted dinner
    for x, z in ((73, 68), (77, 68), (73, 70), (77, 70)): b.set(x, 9, z, 'dark_oak_fence')
    b.fill(73, 10, 68, 77, 10, 70, 'dark_oak_slab[type=bottom]')
    for x, z, s in ((74, 69, 'cake'), (76, 69, 'skeleton_skull[rotation=2]'), (75, 69, 'candle[candles=3,lit=true]'), (73, 69, 'flower_pot'), (77, 70, 'red_candle_cake[lit=true]'), (73, 70, 'candle[candles=2,lit=true]')): b.set(x, 11, z, s)
    for x, z, f in ((72, 69, 'west'), (78, 69, 'east'), (75, 67, 'north'), (74, 71, 'south')): b.set(x, 9, z, 'dark_oak_stairs[facing=%s]' % f)
    b.fill(71, 9, 62, 78, 11, 62, lambda x, y, z: 'bookshelf' if (x * 3 + y) % 7 else 'chiseled_bookshelf[facing=south,slot_1_occupied=true,slot_4_occupied=true]'); b.fill(74, 9, 62, 75, 11, 62, None); b.set(74, 9, 62, 'barrel[facing=south]'); b.set(75, 9, 62, 'bookshelf'); b.set(75, 10, 62, 'wither_skeleton_skull[rotation=8]')
    b.set(71, 9, 73, 'bookshelf'); b.set(71, 10, 73, 'bookshelf'); b.set(77, 9, 73, 'barrel[facing=up]'); b.set(78, 9, 73, 'barrel[facing=north]'); b.set(78, 10, 73, 'lantern')
    # C crypt: barrels as coffins, bones, soul light
    for x, z, s in ((81, 68, ['bone_block[axis=x]', 'skeleton_skull[rotation=4]']), (82, 68, ['bone_block[axis=x]']), (86, 68, ['bone_block', 'bone_block']), (86, 69, ['bone_block']), (81, 73, ['barrel[facing=north]', 'barrel[facing=north]']), (82, 73, ['barrel[facing=north]']), (84, 73, ['barrel[facing=north]', 'soul_lantern']), (86, 73, ['chiseled_deepslate']), (80, 62, ['chiseled_deepslate', 'skeleton_skull']), (86, 63, ['cauldron']), (86, 62, ['cobweb']), (81, 62, ['bone_block']), (83, 70, ['white_wool', 'carved_pumpkin[facing=west]'])): crate(b, x, 9, z, *s)
    for x, z, s in ((66, 66, 'lantern'), (64, 71, 'lantern'), (68, 71, 'soul_lantern'), (72, 65, 'lantern'), (77, 65, 'soul_lantern'), (74, 72, 'lantern'), (82, 65, 'soul_lantern'), (81, 71, 'lantern'), (85, 71, 'soul_lantern'), (85, 65, 'lantern'), (75, 69, 'soul_lantern')): b.set(x, 12, z, s + '[hanging=true]')
    # roof terrace with a crooked parapet
    for x in range(X0, X1 + 1):
        b.set(x, 14, Z0, 'polished_blackstone_brick_wall' if x % 3 else 'polished_blackstone_bricks'); b.set(x, 14, Z1, 'polished_blackstone_brick_wall') if x not in (80, 81) else None
        if x % 3 == 0: b.set(x, 15, Z0, 'jack_o_lantern[facing=north]' if x % 6 else 'polished_blackstone_brick_slab')
    for z in range(Z0, Z1 + 1):
        b.set(X1, 14, z, 'polished_blackstone_brick_wall'); b.set(X0, 14, z, 'polished_blackstone_brick_wall') if z not in (60, 61, 62) else None
    b.set(62, 14, 61, None); b.set(62, 14, 62, None); b.set(63, 14, 61, 'polished_blackstone_bricks')
    for x, z, s in ((66, 72, ['deepslate_bricks', 'deepslate_bricks', 'jack_o_lantern[facing=north]']), (67, 72, ['deepslate_bricks', 'pumpkin']), (70, 70, ['purple_wool', 'purple_wool']), (71, 70, ['purple_wool']), (74, 64, ['barrel[facing=up]', 'barrel[facing=up]']), (75, 64, ['barrel[facing=up]']), (78, 71, ['white_wool', 'carved_pumpkin[facing=west]']), (83, 64, ['purple_terracotta', 'purple_terracotta', 'soul_lantern']), (84, 64, ['purple_terracotta']), (85, 70, ['spruce_planks', 'spruce_planks']), (85, 71, ['spruce_planks']), (72, 73, ['pumpkin']), (82, 68, ['lantern'])): crate(b, x, 14, z, *s)
    for x, z in ((65, 68), (76, 67), (81, 63)): b.set(x, 14, z, 'lantern')
    b.fill(80, 13, 75, 81, 13, 76, 'dark_oak_planks'); b.fill(79, 14, 75, 79, 14, 76, 'dark_oak_fence'); b.fill(79, 13, 75, 79, 13, 76, 'dark_oak_planks'); b.fill(79, 14, 77, 81, 14, 77, 'dark_oak_fence'); b.fill(79, 13, 77, 81, 13, 77, 'dark_oak_planks'); b.fill(79, 9, 77, 79, 12, 77, 'stripped_dark_oak_log')
    for i in range(5):
        for z in (75, 76): b.set(82 + i, 13 - i, z, 'dark_oak_stairs[facing=west]'); b.set(82 + i, 12 - i, z, 'dark_oak_stairs[facing=east,half=top]') if i < 3 else (b.set(85, 9, z, 'dark_oak_planks') if i == 3 else None)
        b.set(82 + i, 13 - i, 77, 'dark_oak_planks'); b.set(82 + i, 14 - i, 77, 'dark_oak_fence')
    for x, z, s in ((89, 63, ['purple_wool', 'white_wool']), (89, 64, ['white_wool']), (91, 70, ['barrel[facing=up]', 'barrel[facing=up]']), (91, 71, ['barrel[facing=west]']), (89, 76, ['oak_planks'])): crate(b, x, 9, z, *s)
    lamp(b, 91, 66, 4); lamp(b, 68, 59, 4); lamp(b, 81, 59, 4)

def pierhead(b):
    """Fishing huts on the east boards, balloon in the west, boat dock in the middle."""
    for x0, c, rf in ((63, 'light_blue_terracotta', 'dark_prismarine'), (70, 'yellow_terracotta', 'red_nether_brick')) :
        b.fill(x0, 9, 76, x0 + 4, 9, 79, 'spruce_planks') if False else None
        b.walls(x0, 9, 76, x0 + 4, 11, 79, lambda x, y, z: 'stripped_spruce_log' if x in (x0, x0 + 4) and z in (76, 79) else c); b.fill(x0 + 1, 9, 76, x0 + 3, 11, 76, None); b.set(x0, 10, 78, 'glass_pane'); b.fill(x0 + 4, 9, 77, x0 + 4, 11, 77, None) if x0 == 63 else b.fill(x0, 9, 77, x0, 11, 77, None)
        for k in range(3): b.fill(x0 - 1 + k, 12 + k, 75, x0 - 1 + k, 12 + k, 80, rf + '_stairs[facing=east]'); b.fill(x0 + 5 - k, 12 + k, 75, x0 + 5 - k, 12 + k, 80, rf + '_stairs[facing=west]')
        for k in (0, 1): b.fill(x0 + k, 12 + k, 79, x0 + 4 - k, 12 + k, 79, c); b.fill(x0 + 1 + k, 12 + k, 76, x0 + 3 - k, 12 + k, 76, c)
        b.fill(x0 + 2, 14, 75, x0 + 2, 14, 80, rf + '_slab[type=bottom]'); b.fill(x0 + 2, 14, 75, x0 + 2, 14, 80, 'dark_oak_slab'); b.set(x0 + 2, 11, 78, 'lantern[hanging=true]')
        crate(b, x0 + 1, 9, 78, 'barrel[facing=up]', 'dried_kelp_block'); crate(b, x0 + 3, 9, 78, *(['dried_kelp_block', 'dried_kelp_block'] if x0 == 63 else ['barrel[facing=north]', 'tube_coral_block']))
    # balloon basket, real blocks
    for x, z, s in ((36, 78, ['barrel[facing=up]', 'barrel[facing=up]']), (36, 79, ['barrel[facing=east]']), (37, 78, ['dried_kelp_block']), (36, 82, ['oak_planks', 'spruce_planks']), (59, 78, ['sponge']), (59, 79, ['barrel[facing=up]', 'wet_sponge']), (59, 84, ['dried_kelp_block', 'dried_kelp_block']), (60, 84, ['dried_kelp_block']), (60, 88, ['barrel[facing=up]', 'lantern']), (78, 79, ['barrel[facing=up]']), (77, 79, ['barrel[facing=up]', 'barrel[facing=up]']), (87, 79, ['oak_planks', 'oak_planks']), (88, 79, ['oak_planks']), (83, 79, ['oak_stairs[facing=south]']), (84, 79, ['oak_stairs[facing=south]'])): crate(b, x, 9, z, *s)
    b.fill(41, 9, 89, 43, 9, 89, 'oak_stairs[facing=south]'); b.fill(50, 9, 89, 52, 9, 89, 'oak_stairs[facing=south]')
    for x, z in ((37, 81), (58, 81), (46, 88), (68, 78), (90, 78)): lamp(b, x, z, 4)

def basket(b, x, z):
    """Balloon basket, open on one side; the envelope above is a mesh."""
    b.fill(x, 9, z, x + 3, 9, z + 3, 'spruce_slab'); b.walls(x, 9, z, x + 3, 9, z + 3, 'barrel[facing=up]'); b.fill(x + 1, 9, z, x + 2, 9, z, None)
    for i in (0, 3):
        for j in (0, 3): b.set(x + i, 9, z + j, 'stripped_spruce_log'); b.fill(x + i, 10, z + j, x + i, 11, z + j, 'spruce_fence')
    for x1, z1 in ((x - 1, z + 1), (x + 4, z + 2), (x + 1, z + 4)): b.set(x1, 9, z1, pick('white_wool', 'brown_wool', 'white_wool'))

def below(b):
    """Under the boards: beach, timber walk, lost property, engine cellar, dock."""
    def L(*a):
        for x, z, s in a:
            if (x, 4, z) in b.b and (x, 5, z) not in b.b: crate(b, x, 5, z, *s)
    L((14, 34, ['oak_planks', 'spruce_planks']), (15, 34, ['oak_planks']), (13, 38, ['mossy_cobblestone']), (12, 43, ['mossy_cobblestone', 'mossy_cobblestone']), (13, 43, ['cobblestone']), (18, 35, ['barrel[facing=up]']), (18, 34, ['barrel[facing=east]', 'barrel[facing=up]']), (25, 34, ['spruce_log[axis=x]']), (24, 34, ['spruce_log[axis=x]', 'spruce_log[axis=x]']), (28, 41, ['sponge']), (29, 41, ['brain_coral_block']), (31, 35, ['barrel[facing=up]', 'lantern']), (7, 35, ['turtle_egg[eggs=3]']), (10, 40, ['mossy_cobblestone']), (22, 42, ['hay_block']), (31, 43, ['white_wool']), (27, 37, ['spruce_planks']), (16, 41, ['oak_planks']))
    # lost property
    L((58, 35, ['red_wool', 'yellow_wool']), (59, 35, ['light_blue_wool', 'red_wool', 'white_wool']), (60, 35, ['barrel[facing=up]', 'pink_wool']), (59, 36, ['chest[facing=west]']), (60, 36, ['yellow_concrete', 'red_wool']), (57, 34, ['zombie_head[rotation=8]']), (60, 38, ['decorated_pot']), (56, 34, ['cake']), (60, 41, ['bell[attachment=floor]']), (59, 42, ['jukebox']), (60, 42, ['white_wool', 'lime_wool']), (52, 34, ['pumpkin']), (53, 34, ['oak_planks', 'skeleton_skull[rotation=8]']), (60, 46, ['yellow_glazed_terracotta', 'barrel[facing=up]']), (51, 47, ['barrel[facing=up]', 'barrel[facing=up]']), (52, 48, ['barrel[facing=north]']), (51, 44, ['hay_block']))
    # engine cellar
    L((11, 61, ['waxed_copper_block', 'waxed_copper_grate']), (12, 61, ['waxed_copper_block']), (14, 61, ['blast_furnace[facing=south,lit=true]']), (11, 66, ['barrel[facing=up]', 'barrel[facing=up]']), (11, 67, ['barrel[facing=east]']), (11, 72, ['oak_planks', 'oak_planks']), (12, 73, ['oak_planks']), (11, 74, ['red_concrete']), (17, 74, ['anvil']), (16, 69, ['waxed_copper_bulb[lit=true]']), (17, 69, ['waxed_copper_block', 'waxed_copper_bulb[lit=true]']), (22, 68, ['oak_planks', 'spruce_planks']), (23, 68, ['oak_planks']), (28, 74, ['white_concrete', 'red_concrete']), (29, 74, ['yellow_concrete']), (30, 62, ['coal_block', 'coal_block']), (29, 61, ['coal_block']), (31, 66, ['cauldron']), (25, 61, ['hay_block']), (15, 65, ['dark_oak_planks']))
    L((13, 66, ['barrel[facing=up]', 'barrel[facing=up]']), (13, 67, ['barrel[facing=south]']), (18, 63, ['oak_planks', 'oak_planks']), (18, 64, ['spruce_planks']), (22, 62, ['barrel[facing=up]', 'lantern']), (24, 71, ['waxed_copper_block']), (25, 71, ['waxed_copper_block', 'waxed_copper_grate']), (30, 69, ['red_wool', 'white_wool']), (30, 70, ['yellow_wool']), (21, 74, ['barrel[facing=up]']), (22, 74, ['barrel[facing=up]', 'barrel[facing=up]']), (13, 70, ['oak_planks']), (28, 65, ['coal_block']), (29, 65, ['coal_block', 'coal_block']), (15, 72, ['spruce_planks', 'spruce_planks']), (16, 72, ['oak_planks']), (26, 74, ['dried_kelp_block']))
    L((53, 38, ['red_wool', 'white_wool']), (54, 38, ['light_blue_wool']), (54, 43, ['barrel[facing=up]', 'yellow_wool']), (55, 43, ['orange_wool']), (57, 41, ['decorated_pot']), (55, 47, ['oak_planks', 'oak_planks']), (54, 47, ['spruce_planks', 'potted_cactus']), (58, 46, ['chest[facing=north]']), (51, 41, ['pink_wool']), (57, 36, ['oak_planks', 'creeper_head[rotation=6]']), (55, 35, ['white_concrete', 'lime_wool']), (52, 45, ['magenta_wool']), (59, 47, ['skeleton_skull[rotation=2]']))
    L((40, 38, ['barrel[facing=up]']), (47, 38, ['oak_planks', 'oak_planks']), (38, 41, ['spruce_planks']), (20, 46, ['barrel[facing=up]']), (22, 50, ['oak_planks']), (18, 53, ['yellow_concrete', 'red_concrete']), (22, 57, ['barrel[facing=up]', 'barrel[facing=up]']), (33, 71, ['hay_block']), (57, 58, ['oak_planks']), (53, 63, ['barrel[facing=up]']), (57, 68, ['white_wool', 'yellow_wool']), (53, 70, ['oak_planks', 'lantern']), (24, 38, ['oak_planks']), (30, 39, ['barrel[facing=up]', 'barrel[facing=up]']), (20, 41, ['white_concrete']))
    # dock
    L((36, 82, ['barrel[facing=up]', 'barrel[facing=up]']), (36, 81, ['barrel[facing=up]']), (37, 84, ['dried_kelp_block']), (44, 85, ['oak_planks', 'lantern']), (52, 77, ['barrel[facing=up]', 'dried_kelp_block']), (53, 77, ['barrel[facing=up]']), (47, 76, ['white_wool']), (48, 76, ['oak_planks', 'white_wool']), (52, 60, ['spruce_planks']), (58, 62, ['barrel[facing=up]', 'barrel[facing=up]']), (52, 66, ['mossy_cobblestone']), (58, 72, ['oak_planks', 'oak_planks']), (58, 55, ['barrel[facing=up]']), (57, 49, ['mossy_cobblestone']), (59, 56, ['oak_planks']), (52, 73, ['sponge']))
    for x, z in ((17, 40), (26, 40), (33, 42), (36, 39), (43, 39), (51, 40), (56, 45), (57, 38), (61, 52), (20, 48), (21, 54), (20, 59), (14, 64), (26, 64), (20, 71), (28, 71), (35, 72), (38, 78), (55, 60), (54, 67), (56, 74), (12, 70), (44, 41), (57, 53), (24, 67), (22, 35), (65, 48), (31, 62), (52, 49), (12, 36), (59, 64), (15, 73), (23, 43), (24, 72), (31, 67), (40, 71), (52, 35), (61, 36), (61, 43)):
        if (x, 8, z) in b.b and (x, 7, z) not in b.b: b.set(x, 7, z, 'lantern[hanging=true]')

def furnish(b):
    """Second pass: cover and stories on the open boards."""
    P = lambda *a: [crate(b, x, y, z, *q) for x, y, z, q in a if b.get(x, y, z)[0] == 'minecraft:air' and b.get(x, y - 1, z)[0] != 'minecraft:air']
    # wheel square: ticket kiosk, spare spokes, painters at work
    booth(b, 27, 63, TEAL); b.fill(9, 9, 69, 9, 9, 72, 'stripped_oak_log[axis=z]'); b.fill(10, 9, 69, 10, 9, 71, 'stripped_oak_log[axis=z]'); b.fill(9, 10, 69, 9, 10, 71, 'stripped_oak_log[axis=z]')
    P((12, 9, 62, ['yellow_wool']), (20, 9, 62, ['barrel[facing=up]', 'potted_orange_tulip']), (24, 9, 62, ['hay_block']), (13, 9, 77, ['red_concrete', 'yellow_concrete']), (12, 9, 78, ['yellow_concrete']), (24, 9, 73, ['waxed_copper_block', 'waxed_copper_grate']), (24, 9, 72, ['waxed_copper_block']), (32, 9, 65, ['cyan_concrete', 'white_concrete']), (33, 9, 73, ['lime_wool', 'pink_wool']), (32, 9, 73, ['orange_wool']), (33, 9, 78, ['barrel[facing=up]', 'barrel[facing=up]']), (8, 9, 58, ['barrel[facing=up]']), (28, 9, 74, ['cauldron']), (7, 9, 79, ['spruce_planks', 'lantern']), (12, 9, 67, ['light_blue_carpet']), (13, 9, 70, ['white_carpet']))
    # promenade by the mirrors
    P((7, 9, 47, ['barrel[facing=up]']), (7, 9, 53, ['potted_pink_tulip']), (9, 9, 47, ['oak_planks']), (9, 9, 56, ['light_blue_concrete', 'yellow_concrete']), (31, 9, 49, ['orange_concrete']), (31, 9, 52, ['lime_concrete', 'magenta_concrete']), (32, 9, 56, ['white_concrete']))
    b.fill(7, 9, 50, 7, 9, 52, 'oak_stairs[facing=east]')
    # ghost roof: props waiting for their cue
    P((66, 14, 69, ['deepslate_bricks', 'deepslate_bricks']), (67, 14, 69, ['deepslate_bricks']), (69, 14, 67, ['barrel[facing=up]', 'jack_o_lantern[facing=west]']), (73, 14, 68, ['bone_block', 'bone_block']), (74, 14, 68, ['bone_block[axis=x]']), (77, 14, 64, ['purple_wool', 'white_wool']), (79, 14, 67, ['deepslate_bricks', 'deepslate_bricks', 'skeleton_skull[rotation=6]']), (80, 14, 67, ['deepslate_bricks']), (64, 14, 71, ['hay_block']), (76, 14, 72, ['pumpkin', 'pumpkin']), (75, 14, 72, ['pumpkin']), (83, 14, 71, ['cauldron']), (71, 14, 63, ['purple_terracotta', 'blue_terracotta']), (86, 14, 66, ['spruce_planks', 'spruce_planks']), (86, 14, 67, ['spruce_planks']))
    # sea side of the ghost train and the huts: nets, kelp racks, crates of ice
    P((76, 9, 78, ['dried_kelp_block', 'dried_kelp_block']), (69, 9, 77, ['barrel[facing=up]']), (76, 9, 75, ['purple_wool']), (72, 9, 75, ['jack_o_lantern[facing=south]']), (67, 9, 75, ['barrel[facing=up]', 'tube_coral_block']), (89, 9, 68, ['oak_planks']), (91, 9, 63, ['blue_ice', 'packed_ice']), (90, 9, 63, ['packed_ice']), (89, 9, 73, ['potted_fern']), (91, 9, 74, ['oak_planks', 'oak_planks']), (89, 9, 58, ['yellow_wool', 'red_wool']), (91, 9, 58, ['barrel[facing=up]']), (74, 9, 57, ['pumpkin']), (78, 9, 58, ['purple_wool', 'jack_o_lantern[facing=north]']), (86, 9, 58, ['hay_block']))
    # pier head: fishing rods in barrels, folded chairs
    P((59, 9, 72, ['barrel[facing=up]']), (58, 9, 88, ['oak_planks', 'spruce_planks']), (59, 9, 88, ['oak_planks']), (45, 9, 73, ['yellow_wool']), (46, 9, 89, ['barrel[facing=up]']), (54, 9, 88, ['white_wool']), (55, 9, 88, ['white_wool', 'light_blue_wool']), (60, 9, 80, ['spruce_planks']), (38, 9, 73, ['barrel[facing=up]', 'barrel[facing=up]']), (43, 9, 73, ['magenta_wool']))
    # square and plaza
    P((28, 9, 47, ['orange_wool']), (12, 9, 46, ['barrel[facing=up]']), (10, 9, 45, ['potted_azure_bluet']), (34, 9, 34, ['yellow_concrete', 'red_concrete']), (34, 9, 35, ['light_blue_concrete']), (34, 9, 53, ['barrel[facing=up]', 'potted_cactus']), (34, 9, 42, ['hay_block']), (39, 9, 29, ['red_wool', 'white_wool']), (38, 9, 29, ['white_wool']), (54, 9, 29, ['barrel[facing=up]', 'potted_poppy']), (43, 9, 23, ['barrel[facing=up]']), (50, 9, 23, ['red_wool']), (40, 9, 17, ['yellow_concrete']), (52, 9, 17, ['red_concrete', 'white_concrete']), (33, 9, 20, ['hay_block']), (59, 9, 20, ['oak_planks', 'oak_planks']))
    # food street: trolleys stop the look down the row
    for x, z, c in ((68, 17, 'pink'), (78, 18, 'orange'), (86, 17, 'lime')): b.set(x, 9, z, 'barrel[facing=east]'); b.set(x + 1, 9, z, c + '_wool'); b.fill(x, 10, z, x, 11, z, 'spruce_fence'); b.set(x, 12, z, c + '_wool'); b.set(x + 1, 12, z, 'white_wool'); b.set(x + 1, 10, z, 'flower_pot')
    # pen for the two smallest performers
    for x in range(22, 27): b.set(x, 9, 22, 'oak_fence') if (x, 9, 22) not in b.b else None

def seaside(b):
    """Third pass: the walk along the sea. Everything a pier needs and nobody tidies up."""
    P = lambda y, *a: [crate(b, x, y, z, *q) for x, z, q in a if b.get(x, y, z)[0] == 'minecraft:air' and b.get(x, y - 1, z)[0] not in ('minecraft:air', 'minecraft:water') and not b.get(x, y - 1, z)[0].endswith('_stairs')]
    P(9, (91, 37, ['barrel[facing=up]', 'potted_red_tulip']), (91, 38, ['white_wool', 'light_blue_wool']), (91, 43, ['packed_ice', 'packed_ice']), (91, 44, ['blue_ice']), (90, 44, ['oak_planks']), (91, 46, ['yellow_concrete', 'white_concrete']), (91, 51, ['dried_kelp_block', 'dried_kelp_block']), (91, 53, ['barrel[facing=west]']), (89, 56, ['hay_block', 'hay_block']), (88, 56, ['hay_block']), (85, 57, ['barrel[facing=up]', 'barrel[facing=up]']), (84, 57, ['barrel[facing=up]']), (80, 57, ['red_concrete', 'white_concrete', 'red_concrete']), (76, 57, ['yellow_wool']), (89, 66, ['packed_ice']), (89, 67, ['packed_ice', 'blue_ice']), (91, 72, ['dried_kelp_block']), (90, 75, ['barrel[facing=up]', 'lantern']), (91, 77, ['white_wool', 'red_wool']), (86, 78, ['spruce_planks']), (80, 79, ['barrel[facing=up]']), (79, 79, ['barrel[facing=north]', 'dried_kelp_block']))
    P(9, (7, 59, ['barrel[facing=up]', 'potted_dandelion']), (7, 61, ['light_blue_wool', 'white_wool']), (7, 62, ['white_wool']), (7, 72, ['hay_block']), (7, 74, ['oak_planks', 'oak_planks']), (7, 75, ['spruce_planks']), (7, 77, ['barrel[facing=up]']), (15, 79, ['packed_ice', 'packed_ice']), (17, 79, ['yellow_wool']), (19, 79, ['barrel[facing=up]', 'barrel[facing=up]']), (20, 79, ['barrel[facing=north]']), (23, 79, ['oak_planks']), (29, 79 - 3, ['red_wool']), (31, 79, ['light_blue_concrete', 'white_concrete']), (13, 60, ['red_concrete', 'white_concrete']), (19, 60, ['hay_block']), (22, 61, ['barrel[facing=up]']), (10, 61, ['yellow_concrete']), (30, 66, ['oak_planks', 'spruce_planks']), (29, 65, ['yellow_wool']), (12, 74, ['cyan_wool']))
    P(9, (52, 88, ['barrel[facing=up]', 'dried_kelp_block']), (44, 89, ['oak_planks']), (57, 89, ['packed_ice', 'packed_ice']), (56, 89, ['blue_ice']), (36, 76, ['yellow_wool', 'red_wool']), (36, 74, ['oak_planks', 'barrel[facing=up]']), (48, 73, ['hay_block', 'hay_block']), (54, 74, ['barrel[facing=up]']), (55, 74, ['barrel[facing=up]', 'potted_blue_orchid']), (58, 76, ['white_concrete', 'cyan_concrete']), (60, 70, ['barrel[facing=up]']), (60, 82, ['barrel[facing=up]', 'barrel[facing=up]']), (62, 58, ['hay_block']), (35, 60, ['red_wool']), (35, 65, ['oak_planks', 'yellow_concrete']), (36, 57, ['barrel[facing=up]']))
    # ghost train queue, folded once
    for x in range(67, 73): b.set(x, 9, 58, 'dark_oak_fence') if x != 70 and (x, 9, 58) not in b.b else None

def signs(b):
    """Small print. Every joke is short and harmless."""
    def S(x, y, z, f, *l): b.set(x, y, z, 'spruce_wall_sign[facing=%s]' % f, sign(*l))
    S(44, 11, 38 - 2, 'east', '', 'EVERY BALL', 'WINS A BALL') if False else None
    S(36, 11, 18, 'south', '', 'TICKETS', 'also: tickets'); S(56, 11, 18, 'south', '', 'CLOSED', 'please queue'); S(13, 12, 17, 'south', 'WORKSHOP', 'wet paint', 'dry humour'); S(39, 11, 58 - 1, 'north', '', 'ALL MACHINES', 'OUT OF ORDER') if False else None
    S(50, 11, 57, 'north', 'ARCADE', 'all machines', 'out of order'); S(44, 11, 57, 'north', '', 'LAST RIDE', 'one floor up'); S(67, 11, 60, 'north', '', 'the ghost is', 'more scared', 'than you'); S(82, 11, 60, 'north', '', 'EXIT', '(probably)')
    S(22, 11, 47, 'north', 'MIRRORS', 'you look', 'shorter inside'); S(17, 11, 73, 'north', '', 'WHEEL ROOM', 'do not turn'); S(63 + 1, 11, 75, 'north', 'BAIT', 'fresh-ish') if False else None; S(73, 11, 57, 'south', '', 'STAGE DOOR', 'for clowns') if False else None

def trestles(b):
    """White posts under the coaster, wherever they can reach the ground without spoiling a path, a roof or a stall. Writes the list for the mesh script."""
    import map_ride_track as T
    ok = ('_planks', '_log', 'sandstone', 'gravel', 'stone_bricks', 'smooth_stone', 'andesite', 'packed_mud', 'coarse_dirt', 'grass_block', 'water', 'red_terracotta'); spots = []
    for x, z, top, rx, rz in T.bents(4):
        if top < 15: continue
        for half in (1.5, 3, 4, 2.2):
            legs = []
            for s in (-half, half):
                px, pz = math.floor(x + rx * s), math.floor(z + rz * s); y = math.floor(top)
                while y > 0 and (b.get(px, y, pz)[0] in ('minecraft:air', 'minecraft:water')): y -= 1
                n = b.get(px, y, pz)[0]; near = sum((px + i, y + 1 + h, pz + j) in b.b for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)) for h in (0, 1)); low = y < 8 and z > 32 and 6 <= px <= 92
                legs.append(None if not n.endswith(ok) or low or y in (9, 10, 11, 12) or y == 13 and not 62 < px < 87 or near > 3 or inside(STREETS, px, pz) else (px, y + 1, pz))
            if None not in legs: break
        else: continue
        for px, y, pz in legs: b.fill(px, y, pz, px, math.floor(top) - 1, pz, 'stripped_birch_log[axis=y]'); b.set(px, y, pz, 'smooth_quartz')
        spots.append((x, z, top, max(l[1] for l in legs), rx, rz, half))
    json.dump([[round(v, 3) for v in q] for q in spots], open(HERE + '/map_ride_posts.json', 'w')); return len(spots)
STREETS = [(62, 15, 91, 19), (43, 28, 53, 56), (62, 58, 88, 60), (37, 9, 57, 28), (33, 36, 35, 42)]      # no trestle stands in these

def tunnel_lights(b):
    for z in (49, 55, 66, 73): b.set(46, 6, z, 'waxed_copper_bulb[lit=true]')
    for x, z in ((78, 63), (77, 68), (86, 71)): b.set(x, 12, z, 'lantern[hanging=true]')

def scatter(b):
    """Small life on the quay: tufts along walls. Nothing random stands on a path."""
    for x in range(7, 31):
        for z in range(7, 29):
            if (x, 9, z) not in b.b and (x, 10, z) not in b.b and b.get(x, 8, z)[0].endswith(('packed_mud', 'coarse_dirt', 'gravel')) and any((x + i, 9, z + j) in b.b for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))) and R.random() < .07:
                b.set(x, 8, z, 'grass_block'); b.set(x, 9, z, pick('short_grass', 'dandelion', 'short_grass', 'fern'))

def ride():
    R.seed(11); b = Build(); ground(b); edges(b); steps(b); wagon(b); plaza(b); gates(b); yard(b); food(b); carousel(b); midway(b); mirrors(b); tent(b); ferris(b); arcade(b); ghost(b); pierhead(b); basket(b, 36, 85); furnish(b); seaside(b); signs(b); trestles(b); carousel_rail(b)
    below(b); tunnel_lights(b); scatter(b); b.set(7, 10, 59, None); b.connect(); return b # without the pot nobody stays behind the barrel

HIDERS = [(46.5, 9, 23.5, 0), (34.5, 9, 28.5, 0), (58.5, 9, 28.5, 0), (32.5, 9, 14.5, 90), (60.5, 9, 14.5, -90), (46.5, 9, 30.5, 0), (48.5, 9, 40.5, 0), (46.5, 9, 48.5, 0), (34.5, 9, 40.5, 90), (61.5, 9, 41.5, -90), (22.5, 9, 47, 90), (75.5, 9, 33.5, 0), (32.5, 9, 48.5, 0), (47.5, 9, 55.5, 0), (64.5, 9, 28.5, 0), (26.5, 9, 23.5, 0)]
MAP = {
    'format': 1, 'id': 'paintedprophunt:last_ride', 'name': 'Last Ride', 'description': "A seaside pier fair on its last evening. The rides are still turning, the prizes are still waiting, and one of the barrels is you.", 'players': {'min': 6, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(0, 0, 0, W, H, D), 'time': 12200, 'weather': 'clear', 'safe': spot(46.5, 9, 23.5, 0),
    'spawns': {'hiders': [spot(*s) for s in HIDERS], 'seekers': [spot(x + .5, 10.0625 if z in (10, 11) else 10, z + .5, 0) for z in (11, 9) for x in (46, 44, 48, 42, 50)], 'conversions': [spot(46.5, 9, 16.5, 0), spot(43.5, 9, 16.5, 0), spot(49.5, 9, 16.5, 0), spot(47.5, 9, 74, 180), spot(90, 9, 30.5, 90)]},
    'waiting': box(39, 9, 7, 53, 14, 13),
    'doors': [{'id': 'wagon', 'region': box(41, 10, 13, 51, 13, 13), 'motion': {'type': 'slide', 'direction': 'up', 'distance': 4, 'ticks': 60}, 'sound': 'minecraft:block.wooden_trapdoor.open'}],
    'play': box(6, 3, 6, 92, 26, 90), 'spectate': box(1, 3, 1, 94, 44, 94),
    'dressing': {
        'mobs': [{'type': 'minecraft:pig', 'pos': [75.5, 9, 39.5], 'yaw': 90, 'area': box(74, 9, 39, 78, 10, 43)}, {'type': 'minecraft:sheep', 'pos': [28.5, 9, 23.5], 'yaw': 90, 'area': box(26, 9, 22, 29, 10, 24), 'nbt': {'Color': 6}}, {'type': 'minecraft:chicken', 'pos': [88.5, 9, 16.5], 'yaw': 90, 'area': box(84, 9, 15, 90, 10, 17)},
                 {'type': 'minecraft:cat', 'pos': [38.5, 9, 72.5], 'yaw': -60, 'behavior': 'stand', 'nbt': {'variant': 'minecraft:red'}}, {'type': 'minecraft:parrot', 'pos': [60.5, 11, 84.5], 'yaw': 60, 'behavior': 'stand', 'nbt': {'Variant': 0}}],
        'npcs': [{'type': 'minecraft:villager', 'name': n, 'pos': q, 'yaw': y, 'nbt': {'VillagerData': {'type': 'minecraft:' + t, 'profession': 'minecraft:' + j, 'level': 1}}} for n, q, y, t, j in (
            ('Baker', [77.5, 9, 12.5], 0, 'plains', 'butcher'), ('Mechanic', [19.5, 9, 75.5], 180, 'taiga', 'toolsmith'), ('Angler', [44.5, 9, 88.5], 0, 'swamp', 'fisherman'), ('Ringmaster', [71.5, 9, 41.5], 90, 'savanna', 'cleric'), ('Prize lady', [40.5, 9, 33.5], -90, 'plains', 'shepherd'))]
                + [{'type': 'minecraft:wandering_trader', 'name': 'Lost tourist', 'pos': [30.5, 9, 43.5], 'yaw': 120}],
        'moving': [{'id': 'hoist', 'region': box(25, 9, 17, 25, 9, 17), 'motion': {'type': 'slide', 'direction': 'up', 'distance': 3, 'ticks': 60}, 'delay': 300, 'open_for': 260, 'closed_for': 360},
                   {'id': 'booth_shutters', 'region': box(34, 12, 14, 38, 12, 18), 'motion': {'type': 'toggle', 'property': 'open'}, 'delay': 200, 'open_for': 400, 'closed_for': 400, 'sound': 'minecraft:block.wooden_trapdoor.open'}]},
    'protected': [{'name': 'carousel', 'region': box(14, 9, 34, 28, 14, 42)}, {'name': 'carousel north', 'region': box(17, 9, 31, 25, 14, 33)}, {'name': 'carousel south', 'region': box(17, 9, 43, 25, 14, 45)}, {'name': 'sea', 'region': box(0, 0, 32, W, 3, D)}, {'name': 'wagon roof', 'region': box(39, 14, 6, 53, 26, 13)}, {'name': 'station roof', 'region': box(38, 19, 59, 58, 26, 69)}, {'name': 'workshop roof', 'region': box(7, 13, 6, 22, 26, 18)}]}

def M(mesh, x, y, z, yaw=0, scale=1, **motion): return dict(mesh='last_ride/' + mesh, pos=[x, y, z], yaw=yaw, **({'scale': scale} if scale != 1 else {}), **({'motion': motion} if motion else {}), **({'solid': False} if motion and mesh.startswith('rowboat') else {}))
def scenery():
    l = [M('face', 46.5, 9, 26.5, 180), M('tent_roof', 76.5, 9, 41.5), M('legs', 21, 9, 70), M('wheel', 21, 28.2, 70, type='spin', axis='z', degrees_per_second=5), M('carousel_ride', 21.5, 9.5, 38.5, type='spin', axis='y', degrees_per_second=14), M('carousel_top', 21.5, 9.1, 38.5, type='spin', axis='y', degrees_per_second=14),
         M('balloon', 38, 9, 87, type='bob', height=.18, seconds=7), M('train', 47, 14.55, 64.5), M('title', 47.5, 19, 61.2, 180), M('sea', 48, 3.86, 48, 0, 4), M('horizon', 48, 0, 48, 0, 4), M('dusk', 48, 0, 48, 0, 4), M('glitter', 48, 3.95, 48, 0, 4)]
    for i in range(12): l.append(M('gondola_' + ('red', 'gold', 'teal')[i % 3], 21, 28.2, 70, type='orbit', axis='z', degrees_per_second=5, radius=13, phase=round(i / 12, 4)))
    for n, o in json.load(open(HERE + '/map_ride_pieces.json')).items(): l.append(M(n, *o))
    icon = dict(wool='bear', duck='duck', pots='pot', target='target', heads='head', tiles='tile')
    for side, z, c, k in STALLS: x, y = (44, -90) if side == 'w' else (53, 90); l.append(M('awning_' + dict(red='red', cyan='teal', yellow='gold')[c], x, 13, z + 3, y)); l.append(M('icon_' + icon[k], 41.5 if side == 'w' else 55.5, 14, z + 3, y, **(dict(type='swing', axis='y', degrees=14, seconds=6) if k == 'duck' else {})))
    l += [M('striker', 48.5, 9.5, 43.5, 0), M('cannon', 82.5, 9, 41.5, 90), M('telescope', 46.5, 9, 87.3, 180), M('icecream', 66, 14, 11.5), M('popcorn', 84, 14, 11.5), M('fishsign', 65.5, 14.2, 75.4, 0, type='swing', axis='y', degrees=12, seconds=5), M('anchor', 73.7, 9, 80.2, 90) if False else M('anchor', 88.4, 9, 78.3, 180)]
    l += [M('ghost', 69, 15.4, 62.5, 180, 1.3, type='bob', height=.35, seconds=4), M('ghost', 78.5, 9.4, 72.2, 135, type='bob', height=.12, seconds=3), M('ghostcart', 69.5, 9.05, 65.5, 90), M('ghostcart', 80, 9.05, 60.5, -90), M('ghostcart', 77.5, 9.05, 65.5, 90)]
    l += [M('mirror_wide', 12.5, 9.2, 48.05 + .95, 0), M('mirror_wave', 28.5, 9.2, 48.05 + .95, 0), M('mirror_wide', 20.5, 9.2, 57, 180), M('mirror_wave', 12.5, 9.2, 57, 180), M('mirror_wide', 16.5, 9.2, 57.98, 0), M('mirror_wave', 28, 9.2, 57.98, 0)]
    for x, z, w in ((44.5, 33, 9), (44.5, 41.5, 9), (44.5, 50.5, 9)): l.append(M('garland_9', x - .5, 14.6, z))
    l += [M('garland_14', 32.5, 14.2, 22.5, -48) if False else M('garland_9', 63.5, 13.6, 19.5, 90), M('garland_14', 73.5, 14, 21.5, 0), M('garland_14', 32, 13.6, 8.5, 90)]
    for (x, z), c in zip(((69, 24), (75, 24), (79, 26), (86, 24)), ('red', 'teal', 'red', 'teal')): l.append(M('parasol_' + c, x, 11.5, z))
    l += [M('wagonwheel', x, 9, 14.02) for x in (39.9, 53.1)] + [M('misprint', 25, 9, 7.5), M('spare_hare', 15.5, 9.06, 12.5, 30), M('rowboat_red', 48.5, 3.4, 80.5, 80, type='bob', height=.07, seconds=5), M('rowboat_teal', 11.5, 4.9, 38, 25), M('rowboat_teal', 28, 3.4, 83.5, 100, type='bob', height=.08, seconds=6), M('rowboat_red', 64.5, 3.4, 84, 60, type='bob', height=.08, seconds=5)]
    l += [M('gull', x, y, z, w) for x, y, z, w in ((59.5, 10, 89.6 + .9, 20), (24.5, 10, 80.5, 160), (6.5, 10, 55.5, 70), (92.5, 10, 45.5, -80), (65.5, 14.5, 79.5, 200), (41.5, 18.5, 60.5, 150), (12.5, 18, 12.5, 40))]
    l += [M('lighthouse', -46, 4.4, 118, 30), M('sailboat', -34, 3.6, 62, 110, 1.6), M('sailboat', 58, 3.6, 136, 60, 1.6)]
    l += [M('garland_14', 38.2, 14.4, 13.4, 90), M('garland_14', 54.8, 14.4, 13.4, 90)]
    for i, (x, z, w) in enumerate(((8.5, 63.5, 90), (8.5, 65, 90), (7.8, 69 - .5, 90), (89.8, 51, -90), (90.2, 60.5, -90), (90.2, 62, -90), (47.6, 88.4, 0), (49, 88.4, 0), (74.6, 78.4, 0), (81.5, 78.4, 0), (8.2, 48.6, 90))): l.append(M('deckchair_' + ('red', 'teal')[i % 2], x, 9, z, w))
    l += [M('netrack', 82, 9, 77.9, 0), M('netrack', 58.6, 9, 82, 90), M('netrack', 90.6, 9, 68.4, 90), M('netrack', 38, 5, 82.8, 90)]
    l += [M('lifebuoy', x, y, z, w) for x, y, z, w in ((9.98, 10.6, 53, 90), (57.98 + .15, 10.8, 68.6, -90), (62 - .15, 10.7, 68, 90), (35, 10.0, 86.98 - .3, 90), (22.5, 10.6, 79.15, 0))]
    l += [M('poster_' + k, x, y, z, w) for k, x, y, z, w in (('wheel', 27, 9.4, 47.95, 180), ('top', 24.5, 9.6, 47.95, 180), ('ghost', 40.5, 9.7, 57.95, 180) if False else ('ghost', 61.95, 9.8, 65.5, 90), ('wheel', 58.05, 9.8, 67.2, -90), ('top', 36.95, 9.8, 67.3, 90), ('ghost', 31.05, 9.8, 50.5, -90), ('top', 72.5, 9.8, 60.95, 180), ('wheel', 81.5, 9.8, 60.95, 180), ('ghost', 88.05, 9.8, 64, -90), ('top', 88.05, 9.8, 70, -90))]
    l += [M('gear', x, y, 59.25, 0, k, type='spin', axis='z', degrees_per_second=v, phase=f) for x, y, k, v, f in ((12.1, 6.2, 1, 16, 0), (14.95, 6.45, 1, -16, .042), (17.3, 6.0, .72, 22.2, 0), (24.0, 6.3, 1, 16, 0), (26.85, 6.1, 1, -16, .042))]
    l += [M('claw', 44, 9, 65.2, 90), M('claw', 51.3, 9, 65.2, -90), M('neonstar_pink', 41, 11.6, 58.95 + .1, 0), M('neonstar_blue', 53.6, 11.7, 69.9, 180), M('neonstar_pink', 47.5, 12.1, 69.6, 180, .7)]
    return l
def TX(t, x, y, z, yaw=0, size=1., color='#f4ead2', outline='#2b2440', style='bold', **k): return dict(text=t, pos=[x, y, z], yaw=yaw, size=size, style=style, color=color, outline=outline, **k)
def texts():
    l = [TX('TICKETS', 46.5, 16.2, 14.15, 0, 1.3, '#ffd45a') if False else TX('HA', 37.4, 14.2, 25.2, 180, 1.4, '#ffd45a', style='marker', motion=dict(type='swing', axis='z', degrees=5, seconds=2.4)), TX('HA', 55.6, 14.2, 25.2, 180, 1.4, '#ffd45a', style='marker', motion=dict(type='swing', axis='z', degrees=5, seconds=2.4, phase=.5)), TX('MIRRORS', 20.5, 12.6, 47.85, 180, 1.0, '#ffd45a'), TX('ARCADE', 47.5, 12.55, 57.85, 180, 1.0, '#7fe0dc', glow=True), TX('GHOST TRAIN', 75, 12.6, 60.75, 180, 1.35, '#c9f2a0', style='marker', glow=True), TX('BIG TOP', 76, 14.35, 27.35, 180, 1.4, '#ffd45a'), TX('COME AGAIN', 47.5, 21.2, 61.45, 0, 2.2, '#f4ead2'), TX('BIG TOP', 61.9, 14.35, 41.5, 90, 1.4, '#ffd45a'),
         TX('EATS', 60.85, 13.5, 15.5, 90, 1.2, '#ffb0a0'), TX('YARD', 32.15, 13.5, 15.5, -90, 1.0), TX('BAIT', 65.5, 12.6, 75.9, 180, .8, '#7fe0dc')]
    name = dict(wool='CUDDLES', duck='DUCKS', pots='SMASH', target='BULLSEYE', heads='HEADS', tiles='TILES')
    for side, z, c, k in STALLS: x, y = (44.1, -90) if side == 'w' else (52.9, 90); l.append(TX(name[k], x, 13.62, z + 3, y, .95, '#ffd45a' if c == 'red' else '#cf2f2a' if c == 'yellow' else '#f4ead2'))
    return l
MAP['scenery'] = scenery(); MAP['texts'] = texts()

VIEWS = {'overview': (108, 62, 112, 46, 6, 46, 48), 'overview2': (-14, 58, 104, 46, 6, 46, 48), 'overview3': (46, 60, -30, 46, 6, 44, 55), 'release': (45, 12.5, 11, 46.5, 13.6, 26, 88), 'plaza': (33, 11.4, 21, 56, 11, 12, 75), 'face_back': (45.5, 11.4, 37.5, 46.5, 14, 26, 80), 'yard': (29.5, 11.4, 17.5, 10, 10, 22, 78), 'yard2': (8, 11.4, 26.5, 26, 10, 12, 78), 'workshop': (19.3, 11.4, 14.8, 11, 10, 9, 85),
         'food': (62.5, 11.4, 16, 85, 11.5, 15, 78), 'terrace': (87.5, 12.6, 22.5, 68, 12, 25, 78), 'alley': (62.5, 11.4, 8, 88, 10, 8.5, 70), 'carousel': (31.5, 11.4, 30.2, 19, 12, 41, 82), 'midway': (48.5, 11.4, 57, 47.5, 11.5, 30, 72), 'midway2': (46, 11.4, 29.5, 49, 11, 55, 75), 'stall': (47, 11, 41.5, 57, 10.5, 42, 80), 'lane': (35.3, 11.4, 29.5, 35.5, 10, 55, 75), 'mirrors': (28.5, 11.4, 55.5, 12, 10, 50, 88), 'mirrors2': (12, 11.4, 49.8, 24, 10, 52, 88),
         'tent': (66, 11.6, 41.5, 84, 12, 41, 85), 'tent2': (80, 12.5, 49, 70, 11, 34, 85), 'ferris': (9.5, 11.4, 59.5, 24, 18, 72, 88), 'ferris2': (8, 11.4, 78.5, 28, 14, 62, 80), 'arcade': (55.5, 11.4, 69, 41, 10, 60, 88), 'arcade2': (39, 11.4, 63, 52, 10, 66, 88), 'station': (39.3, 16.5, 61.5, 54, 15, 66, 82), 'ghostfront': (60, 11.4, 56, 78, 12, 63, 78), 'ghost': (69, 11.4, 72.5, 64, 10, 63, 88), 'ghost2': (71.5, 11.4, 72.5, 77, 10, 63, 88), 'ghost3': (80.5, 11.4, 72, 86, 10, 63, 88), 'roof': (64, 16.5, 73, 84, 15, 62, 80),
         'head': (58.5, 11.4, 88.5, 40, 13, 74, 82), 'sunset': (75, 16.6, 72.5, 20, 17, 66, 70), 'sweep': (44, 11.4, 56.5, 30, 14, 40, 80), 'mid_up': (47, 11.4, 36, 47.5, 17, 62, 80), 'huts': (60.5, 11.4, 74.8, 80, 11, 77.5, 78), 'dock': (43, 7.4, 84, 54, 6, 77, 85), 'beach': (8.5, 7.4, 34, 28, 5.6, 40, 80), 'walk': (32, 7.4, 39, 56, 6, 40, 78), 'lost': (52, 7.4, 46, 60, 5.6, 35, 85), 'cellar': (30.5, 7.4, 73, 12, 5.6, 62, 85), 'prone': (48.5, 9.6, 38, 58, 9.6, 41, 75), 'crawl': (46.8, 5.6, 75, 46.9, 5.5, 50, 75)}

def posed(q):
    """The preview shows motions at rest; the cabins are put where the engine has them at time 0."""
    m = q.get('motion', {})
    if m.get('type') != 'orbit': return q
    a = 2 * math.pi * m['phase']; x, y, z = q['pos']; return dict(q, pos=[x + m['radius'] * math.sin(a), y + m['radius'] * math.cos(a), z])

def scene(b, people=True):
    import render; s = render.Scene().add(b); d = MAP.get('dressing', {}); [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, [])]; s.soup.all(dict(MAP, scenery=[posed(q) for q in MAP['scenery']]))
    if people:
        for p in ((49, 9, 45.5, 160, 1.5), (43, 9, 24, 20, .5), (24, 9, 23, 60, 1.5), (64, 9, 58.5, 90, 1.5), (22, 5, 40, 90, 1.5), (71, 9, 17, 90, 1.5)): s.entity('player', *p[:4], scale=p[4])
    return s

def look(b, out, want):
    for x in range(41, 52): # the views show the wagon after release
        for y in range(13, 9, -1): b.b[(x, y + 4, 13)] = b.b.pop((x, y, 13))
    s = scene(b); size = tuple(map(int, os.environ.get('SIZE', '640x360').split('x'))); t = int(os.environ.get('TIME', '12200'))
    s.shoot([('%s/%s.png' % (out, v), VIEWS[v], None) for v in want if v in VIEWS], size, t) if any(v in VIEWS for v in want) else None
    for n, c in (('plan', 12), ('plan_low', 8), ('plan_top', 18)): s.plan('%s/%s.png' % (out, n), c, (1000, 1000)) if n in want else None

LABELS = {'plan_top': [(46, 16, 'TICKET PLAZA'), (46, 10, 'wagon: seekers'), (46, 26, 'face arch'), (19, 21, 'STORAGE YARD'), (15, 12, 'workshop'), (77, 12, 'FOOD ROW'), (77, 24, 'terrace +1'), (21, 38, 'CAROUSEL'), (48, 39, 'MIDWAY'), (76, 41, 'BIG TOP'), (20, 53, 'HALL OF MIRRORS'), (20, 69, 'FERRIS WHEEL'),
                       (47, 64, 'ARCADE / station +5'), (75, 67, 'GHOST TRAIN / roof +5'), (70, 78, 'huts'), (48, 80, 'DOCK'), (47, 88, 'PIER HEAD')], 'plan_low': [(20, 38, 'BEACH'), (44, 39, 'TIMBER WALK'), (56, 43, 'LOST PROPERTY'), (20, 51, 'mirror walk'), (21, 67, 'ENGINE CELLAR'), (47, 60, 'crawl 1 high'), (56, 66, 'east walk'), (48, 84, 'DOCK')]}
LOOPS = {'plan_top': [((46, 24), (46, 57), (60, 57), (60, 30), (46, 30)), ((33, 24), (35, 57), (8, 58), (8, 46), (33, 46)), ((62, 16), (76, 18), (76, 57), (62, 57)), ((39, 56), (43, 60), (60, 60), (70, 68), (81, 75), (88, 75)), ((36, 60), (24, 60)), ((60, 74), (36, 74), (36, 87), (59, 87), (59, 74)), ((31, 15), (18, 18), (15, 30), (32, 30))],
         'plan_low': [((8, 32), (8, 36), (20, 39), (20, 65), (33, 72), (41, 80)), ((20, 39), (55, 40), (57, 55), (55, 75), (55, 82)), ((58, 55), (66, 55)), ((46, 42), (46, 76))]}
def annotate(folder):
    from PIL import Image, ImageDraw, ImageFont
    k = 1000 / 99; f = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', 15)
    for n in LABELS:
        im = Image.open('%s/%s.png' % (folder, n)).convert('RGB'); d = ImageDraw.Draw(im); P = lambda x, z: ((x + 1.5) * k, (z + 1.5) * k)
        for l in LOOPS[n]: d.line([P(*p) for p in l], fill=(255, 0, 140), width=4)
        if n == 'plan_top':
            for s in MAP['spawns']['hiders']: x, z = P(s['pos'][0] - .5, s['pos'][2] - .5); d.ellipse((x - 5, z - 5, x + 5, z + 5), fill=(0, 200, 255), outline='black')
            for s in MAP['spawns']['conversions']: x, z = P(s['pos'][0] - .5, s['pos'][2] - .5); d.rectangle((x - 5, z - 5, x + 5, z + 5), fill=(255, 40, 40), outline='black')
        for x, z, t in LABELS[n]: d.text(P(x, z), t, font=f, fill='white', stroke_width=3, stroke_fill='black', anchor='mm')
        out = ROOT + '/docs/design/maps/last_ride'; os.makedirs(out, exist_ok=True); im.resize((800, 800), Image.LANCZOS).quantize(128).save(out + '/%s.png' % n)

def clearance(b):
    """Room above every floor a seeker reaches: under the coaster and under the lowest cabin of the wheel."""
    import map_ride_track as T
    p, _, _ = T.path(); fl = [(x, z, f) for x, z, f in reached(b)['seeker'] if f >= 5]; worst = []
    for x, z, f in fl:
        for q in p:
            if abs(q[0] - x) < 1.5 and abs(q[2] - z) < 1.5 and q[1] > f - 1 and not (37 < x < 58 and 62 < z < 67): worst.append((round(float(q[1] - .72 - f), 2), x, z, f))
        if abs(z - 70) < 2 and abs(x - 21) < 14.5: d = x - 21; worst.append((round(28.2 - math.sqrt(max(0, 13 ** 2 - max(0, abs(d) - 1.25) ** 2)) - 2.45 - f, 2), x, z, f))
    worst.sort(); print('lowest clearance above seeker floors (they are 2.7 tall):', worst[:1], 'too low:', sorted({q[1:] for q in worst if q[0] < 2.75}))

def reached(b):
    import reach
    return {n: reach.reach(b, (46.5, 23.5, 9.0), w, h, (6, 6, 93, 91)) for n, w, h in (('hider', .45, .9), ('cube', .9, .9), ('seeker', .9, 2.7))}

def report(b):
    from collections import Counter
    r = reached(b); ok = lambda p: p[2] >= 5
    for n, s in r.items(): s = [p for p in s if ok(p)]; print('%-7s %5d floor spots, low %d, boards %d, roofs %d' % (n, len(s), sum(p[2] < 8 for p in s), sum(8 <= p[2] < 13 for p in s), sum(p[2] >= 13 for p in s)))
    c = Counter(n[10:] for (x, y, z), (n, p) in b.b.items() if y >= 5 and 6 <= x <= 92 and 6 <= z <= 90 and y < 16); print(len(c), 'kinds;', ', '.join('%s %d' % k for k in c.most_common(400)[20:90]))
    # light: flood from lamps and open sky (at 12200 the sky gives about 13)
    import collections
    L = {}; q = collections.deque(); op = {}
    def solid(p): v = b.b.get(p); return v is not None and B.opaque(*v)
    for x in range(W + 1):
        for z in range(D + 1):
            y = H
            while y > 0 and not solid((x, y, z)): L[(x, y, z)] = 13; y -= 1
    for p, v in b.b.items():
        e = B.light(*v)
        if e > L.get(p, 0): L[p] = e
    for p, l in sorted(L.items(), key=lambda k: -k[1]): q.append(p)
    while q:
        p = q.popleft(); l = L[p] - 1
        if l <= 0: continue
        for d in DIR.values():
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if 0 <= n[0] <= W and 0 <= n[1] <= H and 0 <= n[2] <= D and not solid(n) and L.get(n, 0) < l: L[n] = l; q.append(n)
    dark = sorted({(int(x), int(f + .01), int(z), L.get((int(x), int(f + .01), int(z)), 0)) for x, z, f in r['hider'] if f >= 5 and L.get((int(x), int(f + .01), int(z)), 0) < 7}); print('floors below light 7:', len(dark), dark[:120])
    miss = [(k, s) for k in ('hiders', 'conversions') for s in [q['pos'] for q in MAP['spawns'][k]] if not any(abs(p[0] - s[0]) < .8 and abs(p[1] - s[2]) < .8 for p in r['cube'])]; print('spawns off the network:', miss)
    return r

GALLERY = {'x_wagon': (52.3, 12.4, 12.3, 41, 11, 8, 92), 'x_plaza': (58.5, 11.4, 23.8, 44, 14, 13, 80), 'x_face': (46.5, 11.4, 16.5, 46.5, 16, 27, 92), 'g01_release': VIEWS['release'], 'g02_midway': (48.6, 11.4, 35.5, 47.2, 14.5, 60, 82), 'g03_carousel': (33.4, 11.4, 45.8, 20, 12.5, 37, 84), 'g04_wheel': VIEWS['ferris'], 'g05_bigtop': (66, 11.6, 41, 84, 13.5, 41.8, 88), 'g06_food': (91, 11.4, 19.5, 66, 11.5, 15.5, 80), 'g07_mirrors': (12, 11.4, 55.5, 26, 10.5, 53.5, 86),
           'g08_ghost': (72, 11.4, 58.4, 84, 13, 63.5, 86), 'g09_dinner': (71.8, 11.4, 66.8, 78, 9.8, 71, 92), 'g10_arcade': (39, 11.4, 61.9, 54, 10.2, 67, 90), 'g11_station': (43.6, 16.5, 68.2, 52, 14.6, 62.5, 88), 'g12_head': (59, 11.4, 83.5, 38, 14.5, 76, 84), 'g13_cellar': (29, 7.4, 73, 15, 5.8, 60, 86), 'g14_lost': (51.5, 7.4, 47.5, 58, 5.4, 36, 84),
           'g15_yard': (29.8, 11.4, 15.6, 14, 10.4, 24, 82), 'g16_terrace': (87.4, 12.6, 25.8, 66, 13, 22.5, 80), 'g17_prone': (47.6, 9.6, 53, 42, 10.4, 40, 80), 'g18_pier': (30, 11.4, 78.8, 12, 15, 60, 84), 'g19_roofs': (63.6, 16.5, 72.5, 40, 17, 52, 82), 'g20_seaside': (91, 11.4, 58.5, 84, 13, 30, 84)}
VIEWS.update(GALLERY)

def main():
    b = ride()
    if len(sys.argv) > 1 and sys.argv[1] == 'reach': report(b); clearance(b); return
    if len(sys.argv) > 2 and sys.argv[1] == 'look': look(b, sys.argv[2], sys.argv[3:] or list(VIEWS)); return
    if len(sys.argv) > 1 and sys.argv[1] == 'plans': look(b, '/tmp/ride', ['plan_top', 'plan_low']); annotate('/tmp/ride'); return
    os.makedirs(RES, exist_ok=True); write(pieces(b, MAP, RES), RES + '/map.json')
    if len(sys.argv) > 1 and sys.argv[1] == 'preview' or not os.path.exists(RES + '/preview.png'):
        from PIL import Image
        VIEWS['preview'] = (-9, 24, 101, 44, 14.5, 47, 50); os.environ.update(SIZE='1280x720', TIME='12200'); look(b, '/tmp/ride', ['preview']); Image.open('/tmp/ride/preview.png').resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(RES + '/preview.png', optimize=True)
if __name__ == '__main__': main()
