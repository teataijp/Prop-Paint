#!/usr/bin/env python3
"""Generates the map "Last Ride", an open seaside promenade at sunset: structure files, manifest, preview picture. The meshes come from tools/mesh/last_ride.py.
  map_ride.py                 writes src/main/resources/data/paintedprophunt/paintedprophunt_maps/last_ride
  map_ride.py look DIR [view ...]   renders design views (names in VIEWS, plan, plan_low)
  map_ride.py plans | preview       pictures of the design document | preview.png
x runs east, z south (out to sea). Feet: pier and quay 9, beach 5. A red walk leads from the theatre through the face to the wheel; the rides stand left and right of it, one per place."""
import json, math, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
import build as B
from build import Build, DIR, OPP
from map import spot, box, pieces, write
RES = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/last_ride'
W, H, D = 95, 45, 95
R = random.Random(11)
_parse = B.parse; _memo = {}
def parse(s):
    if s not in _memo: _memo[s] = _parse(s)
    return _memo[s]
B.parse = parse
RED, WHITE, TEAL, GOLD, POST = 'red_concrete', 'white_concrete', 'warped_planks', 'yellow_concrete', 'stripped_dark_oak_log'

# ---------------------------------------------------------------- ground
PIER = [(6, 33, 90, 57), (41, 58, 52, 66), (28, 67, 66, 89), (67, 68, 69, 74), (70, 58, 90, 74)]
BEACH = [(6, 58, 32, 66), (6, 67, 27, 80)]
inside = lambda rs, x, z: any(a <= x <= c and b <= z <= d for a, b, c, d in rs)
pier = lambda x, z: inside(PIER, x, z)
def noise(x, z, size, seed=0):
    h = lambda i, j: ((i * 374761393 + j * 668265263 + seed * 1442695041) * 1274126177 >> 7 & 0xffff) / 65535.
    a, b = x / size, z / size; i, j = math.floor(a), math.floor(b); p, q = a - i, b - j; p, q = p * p * (3 - 2 * p), q * q * (3 - 2 * q)
    return (h(i, j) * (1 - p) + h(i + 1, j) * p) * (1 - q) + (h(i, j + 1) * (1 - p) + h(i + 1, j + 1) * p) * q
def beach(x, z):
    """Sand with a soft waterline in the west and south."""
    return inside(BEACH, x, z) and x - 6 > 2.6 * noise(z, 3, 5) and 80 - z > 2.6 * noise(x, 9, 5)
WALK = lambda x: 44 <= x <= 48

def ground(b):
    b.fill(0, 0, 0, W, 0, D, 'sandstone'); b.fill(0, 1, 6, W, 1, D, 'sand'); b.fill(0, 2, 6, W, 3, D, 'water')
    b.fill(0, 1, 0, W, 7, 5, 'dirt'); b.fill(0, 8, 0, W, 8, 5, 'grass_block')
    b.fill(6, 1, 6, 90, 7, 32, 'dirt'); b.fill(6, 8, 6, 90, 8, 32, lambda x, y, z: 'red_terracotta' if WALK(x) else 'smooth_sandstone')
    for x in range(6, 91):
        for z in range(6, 33):
            if x in (6, 90) or z == 32: b.fill(x, 1, z, x, 7, z, 'stone_bricks')
            if x in (6, 90): b.set(x, 8, z, 'cut_sandstone')
    for x in range(6, 91):
        for z in range(33, 90):
            if not pier(x, z): continue
            edge = not all(pier(x + i, z + j) or z + j < 33 for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            b.set(x, 8, z, POST + '[axis=%s]' % ('x' if not pier(x, z + 1) or z > 33 and not pier(x, z - 1) else 'z') if edge else 'mangrove_planks' if WALK(x) else 'oak_planks')
            if edge and any(beach(x + i, z + j) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))): b.fill(x, 1, z, x, 7, z, 'stone_bricks')
            elif x % 6 == 0 and z % 6 == 3: b.fill(x, 1, z, x, 7, z, 'spruce_log')
            elif z % 6 == 3: b.set(x, 7, z, 'stripped_spruce_log[axis=x]')
    for x in range(6, 34):
        for z in range(58, 81):
            if beach(x, z): b.fill(x, 1, z, x, 4, z, 'sand')
    # the golden sun in the middle of the plaza
    for x in range(38, 55):
        for z in range(36, 54):
            dx, dz = x + .5 - 46.5, z + .5 - 44.5; d = math.hypot(dx, dz); ray = (math.atan2(dz, dx) / (2 * math.pi) * 12) % 1
            if d < 4.2 or d < 7.6 and .25 < ray < .75: b.set(x, 8, z, 'yellow_terracotta')
    # two stairs to the beach, seven wide
    for i in range(4):
        b.fill(12, 8 - i, 58 + i, 18, 8 - i, 58 + i, 'oak_stairs[facing=north]'); b.fill(27 - i, 8 - i, 72, 27 - i, 8 - i, 78, 'oak_stairs[facing=east]')
        if i < 3: b.fill(12, 5, 58 + i, 18, 7 - i, 58 + i, 'oak_planks'); b.fill(27 - i, 5, 72, 27 - i, 7 - i, 78, 'oak_planks')

def town(b):
    """Backdrop: pastel fronts behind one plain fence."""
    for i, x0 in enumerate(range(1, 95, 9)):
        c, h, rf = [('pink_terracotta', 8, 'red_nether_brick'), ('white_terracotta', 10, 'waxed_oxidized_cut_copper'), ('light_blue_terracotta', 7, 'brick'), ('yellow_terracotta', 9, 'dark_prismarine'), ('white_terracotta', 8, 'red_nether_brick'), ('orange_terracotta', 9, 'waxed_oxidized_cut_copper')][i % 6]
        x1 = min(x0 + 7, W); b.fill(x0, 9, 1, x1, 8 + h, 2, c)
        for y in range(12, 8 + h, 3):
            for x in (x0 + 1, x0 + 4): b.fill(x, y, 2, min(x + 1, W), y + 1, 2, 'yellow_stained_glass'); b.fill(x, y, 1, min(x + 1, W), y + 1, 1, 'shroomlight')
        for k in range(3): b.fill(x0 - 1 if x0 else 0, 9 + h + k, 1 + k, x1, 9 + h + k, 1 + k, '%s_stairs[facing=north]' % rf); b.fill(x0, 9 + h + k, 0, x1, 9 + h + k, k, c)
    for x in range(6, 91): b.fill(x, 9, 6, x, 11, 6, 'white_terracotta'); b.set(x, 12, 6, 'dark_oak_slab')
    b.fill(6, 9, 6, 90, 9, 6, TEAL)

def lamp(b, x, z, y=9): b.set(x, y, z, 'prismarine_wall'); b.fill(x, y + 1, z, x, y + 4, z, 'dark_oak_fence'); b.set(x, y + 5, z, 'lantern')
def glow(b, cells, level):
    """Even light without a source: every free cell of a whole layer."""
    for c in cells:
        if c not in b.b: b.set(*c, 'light[level=%d]' % level)
def lights(b):
    glow(b, [(x, 13, z) for x in range(40, 53) for z in range(7, 13)], 12)                            # theatre
    glow(b, [(x, y, z) for x in range(38, 55) for y in range(13, 23) for z, k in ((24, 0), (31, 0))], 14)  # both sides of the face
    glow(b, [(x, 13, z) for x in range(64, 88) for z in range(9, 13)], 11)                            # stalls
    glow(b, [(x, 12, z) for i in range(4) for x in range(8 + 7 * i, 11 + 7 * i) for z in range(9, 13)], 11)
    glow(b, [(x, 13, z) for x in range(8, 32) for z in range(33, 57) if math.hypot(x + .5 - CAR[0], z + .5 - CAR[1]) < 7.6], 13)
    d = lambda x, z: math.hypot(x + .5 - TENT[0], z + .5 - TENT[1]); T = [(x, z) for x in range(60, 91) for z in range(30, 60)]
    glow(b, [(x, 13, z) for x, z in T if d(x, z) < 12] + [(x, 17, z) for x, z in T if d(x, z) < 6], 13)
def lamps(b):
    for x, z in ((33, 21), (59, 21), (33, 31), (59, 31), (30, 56), (63, 56), (42, 62), (51, 62), (30, 69), (64, 69), (30, 88), (64, 88), (72, 60), (72, 73), (8, 30), (62, 14), (89, 30), (89, 14), (8, 56)): lamp(b, x, z)
def stack(b, x, z, s, plan, y=9):
    """One pile of equal blocks. plan: heights per cell, rows run south."""
    for j, row in enumerate(plan):
        for i, n in enumerate(row):
            for k in range(int(n)): b.set(x + i, y + k, z + j, s)

# ---------------------------------------------------------------- the quay
def theatre(b):
    """Seekers wait behind the red curtain. Full cubes all round; the curtain rises into the front."""
    b.fill(39, 9, 6, 53, 20, 13, WHITE); b.fill(40, 9, 7, 52, 14, 12, None); b.fill(39, 15, 6, 53, 15, 12, 'spruce_planks')
    b.fill(40, 16, 7, 52, 20, 11, None); b.fill(39, 16, 6, 53, 20, 11, None)
    for x in range(39, 54): b.fill(x, 9, 6, x, 14, 6, RED if (x - 39) // 3 % 2 == 0 else WHITE)
    b.fill(39, 9, 13, 40, 20, 13, POST); b.fill(52, 9, 13, 53, 20, 13, POST); b.fill(41, 9, 13, 51, 14, 13, 'red_wool'); b.fill(41, 15, 13, 51, 20, 13, TEAL)
    b.fill(39, 21, 13, 53, 21, 13, GOLD); b.fill(39, 16, 12, 53, 20, 12, TEAL)
    b.fill(40, 8, 7, 52, 8, 12, 'spruce_planks'); b.fill(44, 8, 7, 48, 8, 12, 'red_terracotta')
    for z in range(7, 13): b.fill(39, 9, z, 39, 20, z, RED if z // 2 % 2 else WHITE); b.fill(53, 9, z, 53, 20, z, RED if z // 2 % 2 else WHITE)
    b.fill(41, 9, 7, 43, 9, 7, 'spruce_stairs[facing=north]'); b.fill(49, 9, 7, 51, 9, 7, 'spruce_stairs[facing=north]')

def court(b):
    for x in (33, 57): # two equal booths
        z = 16; b.walls(x, 9, z, x + 2, 9, z + 2, RED); b.set(x + 1, 9, z, None)
        for i in (0, 2):
            for j in (0, 2): b.fill(x + i, 9, z + j, x + i, 12, z + j, POST)
        b.fill(x, 13, z, x + 2, 13, z + 2, 'red_wool'); b.set(x + 1, 14, z + 1, 'red_wool')
    stack(b, 55, 8, 'white_wool', ['222', '221']); stack(b, 35, 8, 'spruce_planks', ['222', '122'])

def huts(b):
    for i, c in enumerate((RED, TEAL, RED, TEAL)):
        x = 7 + 7 * i; st = lambda x_, y, z: c if (x_ - x) % 2 == 0 else WHITE
        b.walls(x, 9, 8, x + 4, 12, 13, st); b.fill(x, 9, 9, x, 12, 12, c); b.fill(x + 4, 9, 9, x + 4, 12, 12, c); b.fill(x + 1, 9, 13, x + 3, 11, 13, None); b.fill(x + 1, 8, 9, x + 3, 8, 13, 'spruce_planks')
        for k in range(3):
            for z in range(7, 15):
                if k < 2: b.set(x + k - 0, 13 + k, z, 'spruce_stairs[facing=east]'); b.set(x + 4 - k, 13 + k, z, 'spruce_stairs[facing=west]')
                else: b.set(x + 2, 15, z, 'spruce_slab')
        for z in (8, 13): b.fill(x + 1, 13, z, x + 3, 13, z, WHITE); b.set(x + 2, 14, z, WHITE)
        b.fill(x + 1, 9, 9, x + 3, 9, 9, 'spruce_stairs[facing=north]')
    stack(b, 8, 22, 'barrel[facing=up]', ['22', '22', '11']); stack(b, 11, 30, 'spruce_planks', ['2222', '2221'])

PRIZES = ['light_blue_wool', 'decorated_pot[facing=north]', 'creeper_head[rotation=0]', 'pumpkin', 'cake']
def stalls(b):
    """One row, one building: five equal stalls, each with eight equal prizes."""
    b.fill(63, 8, 8, 88, 8, 12, 'spruce_planks'); b.fill(63, 9, 8, 88, 15, 8, 'white_wool'); b.fill(63, 16, 8, 88, 16, 12, lambda x, y, z: 'red_wool' if x % 2 else 'white_wool')
    for i in range(6):
        x = 63 + 5 * i; b.fill(x, 9, 8, x, 15, 12, 'white_wool'); b.fill(x, 9, 12, x, 15, 12, POST); b.fill(x, 9, 10, x, 11, 11, None)
    for i, p in enumerate(PRIZES):
        x = 64 + 5 * i; b.fill(x, 9, 9, x + 3, 9, 9, 'spruce_planks'); b.fill(x, 11, 9, x + 3, 11, 9, 'spruce_slab[type=top]')
        for y in (10, 12): b.fill(x, y, 9, x + 3, y, 9, p)
        b.fill(x, 9, 12, x + 1, 9, 12, 'red_wool')
    stack(b, 89, 9, 'red_wool', ['2', '2', '2']); stack(b, 61, 9, 'spruce_planks', ['2', '2', '2'])

# ---------------------------------------------------------------- the pier
def plaza(b):
    for x, z in ((34, 35), (56, 35), (34, 52), (56, 52)):
        b.fill(x, 9, z, x + 2, 9, z + 2, 'smooth_sandstone'); b.set(x + 1, 9, z + 1, 'grass_block'); b.fill(x, 10, z, x + 2, 10, z + 2, 'azalea_leaves[persistent=true]'); b.set(x + 1, 10, z + 1, 'flowering_azalea_leaves[persistent=true]')
        s = x + 3 if x < 46 else x - 1; b.fill(s, 9, z, s, 9, z + 2, 'spruce_stairs[facing=%s]' % ('west' if x < 46 else 'east'))

CAR = (19.5, 44.5)
def carousel(b):
    dist = lambda x, z: math.hypot(x + .5 - CAR[0], z + .5 - CAR[1])
    for x in range(8, 32):
        for z in range(33, 57):
            d = dist(x, z)
            if d < 7.6: b.set(x, 9, z, 'smooth_quartz_slab' if d > 6.7 else 'smooth_sandstone_slab')
            if d < 1.6: b.fill(x, 9, z, x, 13, z, TEAL if x == 19 or z == 44 else WHITE)
    ring = {(x, z) for x in range(8, 32) for z in range(33, 57) if dist(x, z) < 7.6}
    for x, z in {(x + i, z + j) for x, z in ring for i in (-1, 0, 1) for j in (-1, 0, 1)} - ring: b.set(x, 9, z, 'birch_fence')
    b.fill(18, 9, 34, 20, 9, 34, 'spruce_stairs[facing=north]'); b.fill(18, 9, 55, 20, 9, 55, 'spruce_stairs[facing=south]')
    b.fill(7, 9, 41, 7, 9, 47, 'barrel[facing=up]')

TENT = (75., 44.5)
def tent(b):
    """Empty ring under the canvas. Everything stands at the wall: benches in the west, six podiums in the east, the cannon between them. No pole in the ring."""
    cx, cz = TENT
    for x in range(60, 91):
        for z in range(30, 60):
            dx, dz = x + .5 - cx, z + .5 - cz; d = math.hypot(dx, dz); a = math.degrees(math.atan2(dz, dx)) % 360; gate = abs(dx) < 2.6 or abs(dz) < 2.6 and dx < 0
            if d >= 13: continue
            b.set(x, 8, z, 'sand' if d < 7 else 'spruce_planks')
            if d >= 12: b.fill(x, 9, z, x, 12, z, 'red_wool' if int(a / 15) % 2 else 'white_wool') if not gate else b.set(x, 12, z, 'yellow_wool')
            elif dx < 0 and not gate and d >= 10.6 and 20 < abs(a - 180) < 76:
                f = OPP[('west' if dx > 0 else 'east') if abs(dx) > abs(dz) else ('north' if dz > 0 else 'south')]
                b.set(x, 9, z, 'spruce_stairs[facing=%s]' % f)
    for a in (-54, -41, -28, 28, 41, 54):
        x, z = (math.floor(c + 11.2 * f(math.radians(a))) for c, f in ((cx, math.cos), (cz, math.sin))); b.fill(x, 9, z, x, 10, z, 'yellow_wool')
    b.fill(84, 9, 43, 86, 9, 45, 'spruce_planks')
    for x, z in ((62, 33), (86, 33), (62, 54), (86, 54)): stack(b, x, z, 'hay_block', ['22', '21'])   # outside, hay round the tent

def head(b):
    b.fill(29, 9, 81, 29, 9, 86, 'barrel[facing=up]'); b.fill(60, 9, 88, 63, 10, 88, 'spruce_planks')
    for x in (34, 56): b.fill(x, 9, 88, x + 2, 9, 88, 'spruce_stairs[facing=south]')
    stack(b, 30, 73, 'spruce_planks', ['221', '220']); stack(b, 62, 80, 'barrel[facing=up]', ['12', '22'])
def quay(b):
    b.fill(91, 8, 58, 92, 8, 69, 'spruce_slab[type=bottom]')                           # the ledge that carries the track
    stack(b, 71, 64, 'oak_log[axis=x]', ['22', '22', '22']); b.fill(74, 9, 73, 78, 9, 73, 'barrel[facing=up]'); b.fill(86, 9, 73, 89, 10, 73, 'spruce_planks'); b.fill(80, 9, 73, 82, 9, 73, 'spruce_stairs[facing=south]')
def shore(b):
    # one sand castle, five wide
    b.walls(26, 5, 60, 30, 5, 64, 'smooth_sandstone'); b.set(28, 5, 64, None)
    for x in (26, 30):
        for z in (60, 64): b.fill(x, 5, z, x, 6, z, 'cut_sandstone'); b.set(x, 7, z, 'sandstone_slab')
    stack(b, 8, 70, 'barrel[facing=up]', ['22', '21'], 5); stack(b, 9, 62, 'spruce_planks', ['22', '22'], 5)

def ride():
    R.seed(11); b = Build(); ground(b); town(b); theatre(b); court(b); huts(b); stalls(b); plaza(b); carousel(b); tent(b); head(b); quay(b); shore(b); lamps(b); lights(b); b.connect(); return b

HIDERS = [(46.5, 9, 31.5, 0), (40.5, 9, 40.5, 90), (52.5, 9, 40.5, -90), (40.5, 9, 50.5, 90), (52.5, 9, 50.5, -90), (46.5, 9, 53.5, 0), (30.5, 9, 30.5, 90), (62.5, 9, 30.5, -90), (22.5, 9, 26.5, 90), (76.5, 9, 26.5, -90), (46.5, 9, 63.5, 0), (40.5, 9, 71.5, 45), (54.5, 9, 71.5, -45), (78.5, 9, 61.5, -90), (75.5, 9, 35.5, 0), (15.5, 5, 64.5, 0)]
MAP = {
    'format': 1, 'id': 'paintedprophunt:last_ride', 'name': 'Last Ride', 'description': "A wide seaside pier on its last evening. The rides are still turning, the prizes are still waiting, and one of the barrels is you.", 'players': {'min': 6, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(0, 0, 0, W, H, D), 'time': 12200, 'weather': 'clear', 'safe': spot(46.5, 9, 31.5, 0),
    'spawns': {'hiders': [spot(*s) for s in HIDERS], 'seekers': [spot(x + .5, 9, z + .5, 0) for z in (11, 9) for x in (46, 44, 48, 42, 50)], 'conversions': [spot(46.5, 9, 16.5, 0), spot(42.5, 9, 16.5, 0), spot(50.5, 9, 16.5, 0), spot(46.5, 9, 86.5, 180), spot(87.5, 9, 22.5, 90)]},
    'waiting': box(39, 8, 6, 53, 15, 13),
    'doors': [{'id': 'curtain', 'region': box(41, 9, 13, 51, 14, 13), 'motion': {'type': 'slide', 'direction': 'up', 'distance': 6, 'ticks': 70}, 'sound': 'minecraft:block.wool.place'}],
    'play': box(6, 3, 6, 92, 26, 90), 'spectate': box(1, 3, 1, 94, 44, 94),
    'dressing': {'mobs': [{'type': 'minecraft:pig', 'pos': [75.5, 9, 44.5], 'yaw': 90, 'area': box(72, 9, 42, 78, 10, 46)}, {'type': 'minecraft:cat', 'pos': [30.5, 9, 86.5], 'yaw': 60, 'behavior': 'stand', 'nbt': {'variant': 'minecraft:red'}}],
                 'npcs': [{'type': 'minecraft:villager', 'name': n, 'pos': q, 'yaw': y, 'nbt': {'VillagerData': {'type': 'minecraft:' + t, 'profession': 'minecraft:' + j, 'level': 1}}} for n, q, y, t, j in (('Prize lady', [70.5, 9, 10.5], 0, 'plains', 'shepherd'), ('Ringmaster', [82.5, 9, 44.5], 90, 'savanna', 'cleric'), ('Angler', [57.5, 9, 86.5], 0, 'swamp', 'fisherman'))]},
    'protected': [{'name': 'sea', 'region': box(0, 0, 6, W, 3, D)}, {'name': 'theatre roof', 'region': box(38, 16, 6, 54, 26, 14)}, {'name': 'carousel', 'region': box(12, 9, 40, 26, 14, 48)}, {'name': 'carousel north', 'region': box(15, 9, 37, 23, 14, 39)}, {'name': 'carousel south', 'region': box(15, 9, 49, 23, 14, 51)}]}

def room(kind, *a): return {'box': list(a), 'kind': kind}
MAP['_rooms'] = {'theatre': room('side', 40, 9, 7, 52, 14, 12), 'court': room('outdoor', 33, 9, 14, 60, 24, 32), 'huts': room('outdoor', 6, 9, 7, 32, 24, 32), 'stalls': room('outdoor', 61, 9, 8, 90, 24, 30), 'plaza': room('outdoor', 31, 9, 33, 60, 24, 57), 'carousel': room('outdoor', 6, 9, 33, 30, 24, 57),
                 'big top': room('main', 65, 9, 35, 84, 20, 53), 'pier head': room('outdoor', 28, 9, 67, 66, 24, 89), 'coaster quay': room('outdoor', 70, 9, 58, 90, 24, 74), 'beach': room('outdoor', 6, 5, 58, 32, 20, 80)}
HUB = [46.5, 27.7, 78.5]
def M(mesh, x, y, z, yaw=0, scale=1, **motion): return dict(mesh='last_ride/' + mesh, pos=[x, y, z], yaw=yaw, **({'scale': scale} if scale != 1 else {}), **({'motion': motion} if motion else {}))
def scenery():
    l = [M('face', 46.5, 9.01, 27.5, 180), M('title', 46.5, 15.4, 14.02, 0, .5), M('tent_roof', *(TENT[0] + .5, 9, TENT[1])), M('cannon', 84.75, 10.01, 44.5, 90), M('train', 92.1, 9.268, 65, 90),
         M('carousel_ride', CAR[0], 9.505, CAR[1], type='spin', axis='y', degrees_per_second=14), M('carousel_top', CAR[0], 9.1, CAR[1], type='spin', axis='y', degrees_per_second=14),
         M('legs', HUB[0], 9.01, HUB[2]), M('wheel', *HUB, type='spin', axis='z', degrees_per_second=5), M('sea', 48, 3.86, 48, 0, 4), M('horizon', 48, 0, 48, 0, 4), M('dusk', 48, 0, 48, 0, 4), M('glitter', 48, 3.95, 48, 0, 4)]
    l += [M('gondola_' + ('red', 'gold', 'teal')[i % 3], *HUB, type='orbit', axis='z', degrees_per_second=5, radius=13, phase=round(i / 12, 4)) for i in range(12)]
    l += [M(n, *o) for n, o in json.load(open(HERE + '/map_ride_pieces.json')).items()]
    l += [M('awning', 76, 15.95, 13.015)]
    for i, x in enumerate((12.5, 18.5, 24.5)): l += [M('parasol_' + ('red', 'teal', 'red')[i], x, 5.01, 68.5), M('deckchair_' + ('teal', 'red', 'teal')[i], x - .9, 4.985, 70, 20), M('deckchair_' + ('teal', 'red', 'teal')[i], x + .9, 4.985, 70, -20)] if x < 24 else []
    l += [M('rowboat_' + c, x, 4.931, 75, 0) for c, x in (('red', 11.5), ('teal', 14.5), ('red', 17.5))]
    l += [M('lighthouse', -46, 4.4, 118, 30), M('sailboat', -34, 3.6, 62, 110, 1.6), M('sailboat', 58, 3.6, 136, 60, 1.6)]
    return l
def TX(t, x, y, z, yaw=0, size=1., color='#f4ead2', outline='#2b2440', style='bold', **k): return dict(text=t, pos=[x, y, z], yaw=yaw, size=size, style=style, color=color, outline=outline, **k)
MAP['scenery'] = scenery(); MAP['texts'] = [TX('BIG TOP', 61.0, 14.42, 44.5, 90, 1.6, '#ffd45a')]

VIEWS = {'court': (46.5, 11.4, 14.5, 46.5, 13.5, 27, 84), 'huts': (33, 11.4, 24, 16, 11, 11, 78), 'stalls': (62.5, 11.4, 25, 78, 11, 12, 78), 'plaza': (46.5, 11.4, 30.5, 46.5, 13.5, 60, 84), 'plaza_back': (52, 11.4, 56, 44, 14, 27, 80), 'carousel': (33, 11.4, 52, 19, 11.5, 43, 80), 'tent_out': (52, 11.4, 52, 76, 14, 43, 78), 'tent': (64.5, 11.4, 44.5, 84, 13.5, 44.5, 84), 'tent2': (75.5, 11.4, 55.5, 78, 12.6, 38, 88),
         'avenue': (46.5, 11.4, 57, 46.5, 17, 80, 80), 'head': (30.5, 11.4, 87, 55, 17, 74, 84), 'quay': (74.5, 11.4, 70.5, 94, 12, 62, 84), 'quay2': (75, 11.4, 61, 100, 15, 80, 80), 'beach': (22.5, 7.4, 65.5, 12, 6.4, 74, 84), 'beach2': (16, 7.4, 78.5, 34, 10, 62, 82), 'theatre': (51.5, 11.4, 11.8, 43, 11, 7.5, 88), 'theatre_out': (46.5, 11.4, 25, 46.5, 14, 13, 80), 'seaside': (88, 11.4, 21, 74, 12, 46, 80), 'prone': (46.5, 9.6, 50, 20, 10.5, 44, 80),
         'overview': (108, 62, 112, 46, 6, 46, 48), 'overview2': (-14, 58, 104, 46, 6, 46, 48), 'preview': (-6, 25, 106, 48, 12, 50, 52)}

def posed(q):
    """The preview shows motions at rest; the cabins are put where the engine has them at time 0."""
    m = q.get('motion', {})
    if m.get('type') != 'orbit': return q
    a = 2 * math.pi * m['phase']; x, y, z = q['pos']; return dict(q, pos=[x + m['radius'] * math.sin(a), y + m['radius'] * math.cos(a), z])
def scene(b, people=True):
    import render; s = render.Scene().add(b); d = MAP.get('dressing', {}); [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, [])]; s.soup.all(dict(MAP, scenery=[posed(q) for q in MAP['scenery']]))
    if people:
        for p in ((44, 9, 40, 150, 1.5), (25, 9, 20, 60, 1.5), (72, 9, 42, 90, 1.5), (58, 9, 80, 60, 1.5), (20, 5, 72, 90, 1.5), (85, 9, 66, 90, 1.5), (50, 9, 19, 20, .5)): s.entity('player', *p[:4], scale=p[4])
    return s
def look(b, out, want):
    for x in range(41, 52): # the views show the theatre after release
        for y in range(9, 15): b.set(x, y, 13, None)
    s = scene(b); size = tuple(map(int, os.environ.get('SIZE', '640x360').split('x'))); t = int(os.environ.get('TIME', '12200'))
    s.shoot([('%s/%s.png' % (out, v), VIEWS[v], None) for v in want if v in VIEWS], size, t) if any(v in VIEWS for v in want) else None
    for n, c in (('plan', 13), ('plan_low', 8), ('plan_top', 45)): s.plan('%s/%s.png' % (out, n), c, (1000, 1000)) if n in want else None

def main():
    b = ride(); a = sys.argv[1:]
    if len(a) > 1 and a[0] == 'look': look(b, a[1], a[2:] or list(VIEWS)); return
    from PIL import Image
    if a[:1] == ['plans']:
        look(b, ROOT + '/out/ride', ['plan', 'plan_low'])
        for n in ('plan', 'plan_low'): Image.open(ROOT + '/out/ride/%s.png' % n).convert('RGB').resize((800, 800), Image.LANCZOS).quantize(128).save(ROOT + '/docs/design/maps/last_ride/%s.png' % n)
        return
    os.makedirs(RES, exist_ok=True); write(pieces(b, MAP, RES), RES + '/map.json')
    if a[:1] == ['preview'] or not os.path.exists(RES + '/preview.png'):
        os.environ.update(SIZE='1280x720', TIME='12200'); look(b, ROOT + '/out/ride', ['preview']); Image.open(ROOT + '/out/ride/preview.png').resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(RES + '/preview.png', optimize=True)
if __name__ == '__main__': main()
