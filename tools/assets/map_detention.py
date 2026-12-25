#!/usr/bin/env python3
"""Generates the map "Detention": an old school on an autumn afternoon. Plan and coordinates: docs/design/maps/detention.md.
  map_detention.py                     writes the package
  map_detention.py look DIR [view ...] renders design views ("plans" for the floor plans)
  map_detention.py check               reach, light and family report
x runs east, z south. Feet: cellar 3, yard 8, ground floor 9, upper floor 15, attic and terrace 21."""
import json, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
from build import Build, HOR, DIR, OPP, CW, CCW
import map as base
from map import frame, spot, box, text
R = random.Random(11)
pick = lambda *s: R.choice(s)
MAP = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/detention'
LO, HI = (-7, 0, -7), (102, 44, 84)
G, U, A, C, Y = 9, 15, 21, 3, 8     # feet levels: ground, upper, attic, cellar, yard
DYES = ['red', 'orange', 'yellow', 'lime', 'light_blue', 'blue', 'purple', 'magenta']

# ---------------------------------------------------------------- helpers
def mix(*s): return lambda x, y, z: R.choice(s)
def checker(a, c, n=1): return lambda x, y, z: a if (x // n + z // n) % 2 else c
def tiles(field, line, n=4): return lambda x, y, z: line if x % n == 0 or z % n == 0 else field
def sign(b, x, y, z, facing, *lines, wood='oak'): b.set(x, y, z, '%s_wall_sign[facing=%s]' % (wood, facing), dict(id='minecraft:sign', **text(*lines)))
def gap(b, x0, z0, x1, z1, y, h=3, trim='stripped_oak_log', arch=True):
    """A doorway: clear cells, timber lintel. Works for walls of any thickness."""
    b.fill(x0, y, z0, x1, y + h - 1, z1, None); ax = 'x' if x1 - x0 >= z1 - z0 else 'z'
    if arch: b.fill(x0, y + h, z0, x1, y + h, z1, '%s[axis=%s]' % (trim, ax))
def lamp(b, x, y, z, kind='lantern'): b.set(x, y, z, 'lantern[hanging=true]' if kind == 'lantern' else kind)
def panel(b, x0, z0, x1, z1, y, glow='ochre_froglight', rim='birch_trapdoor[half=top]'):
    """Ceiling light: a glowing strip with a thin wooden rim."""
    b.fill(x0, y, z0, x1, y, z1, glow)
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            if (x < x0 or x > x1) != (z < z0 or z > z1) and (x, y, z) not in b.b: b.set(x, y, z, rim)
def wall(b, x0, z0, x1, z1, y, h, low, high, skirt=None, top=None, n=2):
    for i in range(h):
        s = skirt if skirt and i == 0 else top if top and i == h - 1 else low if i <= n - (0 if skirt else 1) else high
        b.fill(x0, y + i, z0, x1, y + i, z1, s)
def window(b, x0, z0, x1, z1, y0, y1, s='glass_pane'): b.fill(x0, y0, z0, x1, y1, z1, s)
def desk(b, x, z, y, f, wood='birch', chair='birch', top=None):
    """School desk with its chair: the pupil looks towards f."""
    d = DIR[OPP[f]]; b.set(x, y, z, '%s_trapdoor[half=top,facing=%s]' % (wood, f)); b.set(x + d[0], y, z + d[2], '%s_stairs[facing=%s]' % (chair, OPP[f]))
    if top: b.set(x, y + 1, z, top)
def table(b, x0, z0, x1, z1, y, wood='oak', legs='oak_fence', cloth=None):
    b.fill(x0, y, z0, x1, y, z1, None)
    for x in {x0, x1}:
        for z in {z0, z1}: b.set(x, y, z, legs)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, y, z) not in b.b: b.set(x, y, z, '%s_slab[type=top]' % wood)
def locker(b, x, z, f, y=G, c='waxed_oxidized', open=False): b.door(x, y, z, c + '_copper_door', f, open=open)
def rug(b, x0, z0, x1, z1, y, a, c=None):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, y, z) not in b.b: b.set(x, y, z, (c if c and (x in (x0, x1) or z in (z0, z1)) else a) + '_carpet')
def put(b, l, y, s): [b.set(x, y, z, pick(*s) if isinstance(s, tuple) else s) for x, z in l]
def stack(b, x, y, z, *s): [b.set(x, y + i, z, t) for i, t in enumerate(s) if t]
def shelf(b, x0, z0, x1, z1, y, h, f, cap=None):
    """Book wall in three kinds of shelves."""
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for z in range(min(z0, z1), max(z0, z1) + 1):
            for i in range(h):
                r = R.random()
                b.set(x, y + i, z, 'bookshelf' if r < .62 else 'chiseled_bookshelf[facing=%s,%s]' % (f, ','.join('slot_%d_occupied=%s' % (k, str(R.random() < .7).lower()) for k in range(6))))
            if cap: b.set(x, y + h, z, cap)
PLANTS = ['potted_fern', 'potted_oxeye_daisy', 'potted_red_tulip', 'potted_azalea_bush', 'potted_cornflower', 'potted_bamboo', 'potted_orange_tulip', 'potted_cactus', 'potted_dandelion']
def plant(): return pick(*PLANTS)
def flight(b, x, z, w, dx, dz, y, n, stair, under=True):
    """n steps rising from feet level y, w wide across, first step at (x, z). A mirrored stair below each step makes a sloped soffit."""
    f = {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]
    for i in range(n):
        for k in range(w):
            px, pz = x + dx * i + (k if dz else 0), z + dz * i + (k if dx else 0); b.set(px, y + i, pz, '%s_stairs[facing=%s]' % (stair, f))
            if under and i: b.set(px, y + i - 1, pz, '%s_stairs[facing=%s,half=top]' % (stair, OPP[f]))

# ---------------------------------------------------------------- shell
BX0, BX1, BZ0, BZ1 = 4, 91, 4, 63
def building(x, z): return BX0 <= x <= BX1 and BZ0 <= z <= BZ1 and not (34 <= x <= 61 and 26 <= z <= 45)
def ground(b):
    def top(x, y, z):
        if 34 <= x <= 61 and 26 <= z <= 45: return 'grass_block'
        return 'grass_block'
    for x in range(LO[0], HI[0] + 1):
        for z in range(LO[2], HI[2] + 1):
            if not building(x, z): b.set(x, 7, z, top(x, 7, z)); b.set(x, 6, z, 'dirt'); b.set(x, 5, z, 'dirt')
    # the plateau ends in a rounded stone edge instead of a cut
    for x in range(LO[0], HI[0] + 1):
        for z in (LO[2], HI[2]): b.fill(x, 5, z, x, 6, z, 'coarse_dirt')

LINO = lambda x, y, z: 'terracotta' if (x + z) % 6 == 0 or (x - z) % 6 == 0 else 'smooth_sandstone'
PARQ = lambda x, y, z: 'oak_planks' if (x // 2 + z // 2) % 2 else 'stripped_oak_log[axis=%s]' % ('x' if x % 2 else 'z')
def facade(b, x0, z0, x1, z1, y0, y1):
    """Outer wall: brick with a stone base, cream band at the floors, pilasters every six blocks."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(y0, y1 + 1):
                k = (x + z) % 6; s = 'stone_bricks' if y <= 8 else 'smooth_sandstone' if y in (14, 20) else 'polished_granite' if k == 0 and y not in (9,) else pick('bricks', 'bricks', 'bricks', 'bricks', 'granite')
                b.set(x, y, z, s)
def shell(b):
    fl = b.fill
    # slabs of the three floors
    fl(4, 8, 4, 91, 8, 63, 'stone_bricks'); fl(34, 8, 26, 61, 8, 45, None)
    fl(4, 14, 4, 91, 14, 63, 'oak_planks'); fl(34, 14, 26, 61, 14, 45, None)
    fl(4, 20, 4, 91, 20, 63, 'spruce_planks'); fl(34, 20, 26, 61, 20, 45, None)
    for a in ((4, 4, 91, 4), (4, 63, 91, 63), (4, 4, 4, 63), (91, 4, 91, 63), (33, 25, 62, 25), (33, 46, 62, 46), (33, 25, 33, 46), (62, 25, 62, 46)): facade(b, *a, 7, 20)
    # corridors
    for x0, z0, x1, z1 in ((28, 20, 67, 24), (28, 47, 67, 51), (28, 20, 32, 51), (63, 20, 67, 51)): fl(x0, 8, z0, x1, 8, z1, LINO); fl(x0, 14, z0, x1, 14, z1, PARQ)
    cg = dict(low='warped_planks', high='white_terracotta', skirt='dark_oak_planks', top='stripped_oak_log[axis=x]'); cu = dict(low='yellow_terracotta', high='white_terracotta', skirt='dark_oak_planks', top='stripped_oak_log[axis=x]')
    for a in ((27, 4, 27, 62), (68, 4, 68, 62), (28, 19, 67, 19), (28, 52, 67, 52)): wall(b, *a, 9, 5, **cg); wall(b, *a, 15, 5, **cu)
    # walls between the rooms: (x0, z0, x1, z1), floors
    P = dict(low='birch_planks', high='white_terracotta', skirt='spruce_planks')
    for a, lv in (((5, 29, 26, 29), 'GU'), ((5, 33, 26, 33), 'GU'), ((5, 52, 26, 52), 'G'), ((5, 43, 26, 43), 'U'), ((5, 53, 26, 53), 'U'), ((33, 5, 33, 18), 'GU'), ((63, 5, 63, 18), 'GU'), ((69, 15, 90, 15), 'G'), ((69, 24, 90, 24), 'GU'), ((69, 28, 90, 28), 'GU'),
                  ((69, 47, 90, 47), 'GU'), ((37, 53, 37, 62), 'GU'), ((58, 53, 58, 62), 'GU')):
        for l in lv: wall(b, *a, G if l == 'G' else U, 5, **P)
    # two storey rooms lose the slab between
    fl(5, 14, 5, 22, 14, 24, None); fl(38, 14, 5, 62, 14, 18, None); fl(38, 14, 53, 57, 14, 62, None); fl(73, 14, 33, 87, 14, 42, None)
    fl(38, 15, 52, 57, 18, 52, None)        # the upper corridor looks into the hall
    for x in (63,): fl(x, 14, 5, x, 14, 18, 'spruce_planks')

def roofs(b):
    SL = 'dark_prismarine'; F = {}
    def terr(x, z): return x >= 68 and z >= 28
    def att(x, z): return 27 <= x <= 68 and z >= 52
    cells = [(x, z) for x in range(4, 92) for z in range(4, 64) if building(x, z) and not terr(x, z) and not att(x, z)]
    def dist(x, z):
        d = min(x - 4, 91 - x, z - 4, 63 - z)
        dx = max(34 - x, x - 61, 0); dz = max(26 - z, z - 45, 0); return max(0, min(d, max(dx, dz) - 1, 4))
    for c in cells: F[c] = dist(*c)
    for (x, z), d in F.items():
        y = 21 + d
        if d == 4: b.set(x, y, z, 'deepslate_tiles' if (x + z) % 9 else 'polished_deepslate')
        else:
            up = [f for f in HOR if F.get((x + DIR[f][0], z + DIR[f][2]), -1) > d]; b.set(x, y, z, SL + ('_stairs[facing=%s]' % up[0] if up else ''))
            if not up: # hip corners: take the diagonal's facing
                for f in HOR:
                    if F.get((x + DIR[f][0], z + DIR[f][2]), -1) == d and F.get((x + DIR[f][0] + DIR[CW[f]][0], z + DIR[f][2] + DIR[CW[f]][2]), -1) > d: b.set(x, y, z, SL + '_stairs[facing=%s]' % CW[f]); break
        for f in HOR: # closed where the roof meets terrace or attic
            q = (x + DIR[f][0], z + DIR[f][2])
            if q not in F and building(*q): b.fill(x, 21, z, x, y - 1, z, 'bricks'); break
        if d and (x + z) % 1 == 0: b.set(x, y - 1, z, 'spruce_planks')
    for x in range(3, 93): # cornice
        for z in range(3, 65):
            if not building(x, z) and any(building(x + i, z + j) for i in (-1, 0, 1) for j in (-1, 0, 1)):
                f = next((f for f in HOR if building(x + DIR[f][0], z + DIR[f][2])), None); b.set(x, 20, z, 'smooth_sandstone_stairs[facing=%s,half=top]' % f if f else 'smooth_sandstone_slab[type=top]')
    # attic: a gable along the south front
    for x in range(27, 69):
        for z in range(52, 64):
            i = min(z - 52, 63 - z); y = 22 + i
            b.set(x, y, z, SL + ('_stairs[facing=%s]' % ('south' if z < 58 else 'north'))); b.set(x, y - 1, z, SL + '_stairs[facing=%s,half=top]' % ('north' if z < 58 else 'south') if i else 'bricks')
            if x in (27, 68): b.fill(x, 21, z, x, y - 1, z, 'bricks')
            if i == 0: b.fill(x, 21, z, x, 21, z, 'bricks')
            if x % 5 == 0 and x not in (45, 50) and i: b.set(x, y - 1, z, 'stripped_spruce_log[axis=z]')
    b.fill(27, 28, 57, 68, 28, 58, SL + '_slab')
    # dormers to the yard and the courtyard
    for x in (32, 38, 57, 63):
        for z, s in ((62, 1), (53, -1)):
            b.fill(x - 1, 22, z, x + 1, 24, z, None); b.fill(x - 1, 22, z + s, x + 1, 24, z + s, 'glass_pane')
            for k in (x - 2, x + 2): b.fill(k, 22, z, k, 24, z + s, 'bricks')
            for q in (z, z + s): b.fill(x - 2, 25, q, x + 2, 25, q, SL); b.set(x - 2, 25, q, SL + '_stairs[facing=east]'); b.set(x + 2, 25, q, SL + '_stairs[facing=west]'); b.fill(x - 1, 26, q, x + 1, 26, q, SL + '_slab')
            b.fill(x - 1, 21, z + s, x + 1, 21, z + s, 'bricks')
    # chimneys
    for x, z in ((10, 58), (20, 58), (80, 10), (30, 36)): b.fill(x, 21, z, x + 1, 29, z + 1, 'bricks'); b.fill(x - 0, 30, z, x + 1, 30, z + 1, 'stone_brick_wall'); b.fill(x, 27, z, x + 1, 27, z + 1, 'smooth_sandstone')

TX0, TX1, TZ0, TZ1 = 44, 51, 56, 63
def tower(b):
    """Clock tower: open legs in the attic, belfry above, spire. Clock faces and gears are meshes."""
    b.fill(TX0 + 1, 21, TZ0 + 1, TX1 - 1, 36, TZ1 - 1, None)
    for x in range(TX0, TX1 + 1):
        for z in range(TZ0, TZ1 + 1):
            e = (x in (TX0, TX1)) + (z in (TZ0, TZ1))
            if e: b.fill(x, 21, z, x, 38, z, 'polished_granite' if e == 2 else mix('bricks', 'bricks', 'bricks', 'granite')); b.set(x, 29, z, 'smooth_sandstone'); b.set(x, 37, z, 'smooth_sandstone')
    for z in range(TZ0 + 1, TZ1): pass
    for f in (TX0, TX1): gap(b, f, 58, f, 61, 21, 4, 'stripped_spruce_log')
    gap(b, 46, TZ0, 49, TZ0, 21, 4, 'stripped_spruce_log'); b.fill(46, 22, TZ1, 49, 26, TZ1, 'orange_stained_glass_pane')
    b.fill(TX0 + 1, 37, TZ0 + 1, TX1 - 1, 37, TZ1 - 1, 'spruce_planks')
    for i in range(5): # spire
        for x in range(TX0 - 1 + i, TX1 + 2 - i):
            for z in range(TZ0 - 1 + i, TZ1 + 2 - i):
                l = [('east', x - TX0 + 1 - i), ('west', TX1 + 1 - i - x), ('south', z - TZ0 + 1 - i), ('north', TZ1 + 1 - i - z)]; f, d = min(l, key=lambda q: q[1])
                b.set(x, 38 + i, z, 'waxed_oxidized_cut_copper_stairs[facing=%s]' % f if d == 0 else 'waxed_oxidized_cut_copper')
    b.set(47, 43, 59, 'waxed_oxidized_cut_copper'); b.set(48, 43, 59, 'waxed_oxidized_cut_copper'); b.set(47, 43, 60, 'waxed_oxidized_cut_copper'); b.set(48, 43, 60, 'waxed_oxidized_cut_copper'); b.set(47, 44, 59, 'lightning_rod')
    for x in (46, 49): lamp(b, x, 28, 60) if False else None
    b.fill(45, 29, 57, 50, 29, 57, 'stripped_spruce_log[axis=x]'); b.fill(45, 29, 62, 50, 29, 62, 'stripped_spruce_log[axis=x]'); b.set(47, 28, 57, 'lantern[hanging=true]'); b.set(48, 28, 62, 'lantern[hanging=true]')

def openings(b):
    g = lambda *a, **k: gap(b, *a, **k)
    # ground floor
    for a in ((27, 21, 27, 23), (27, 6, 27, 8), (27, 30, 27, 32), (27, 37, 27, 39), (27, 48, 27, 50), (27, 56, 27, 58), (68, 8, 68, 10), (68, 20, 68, 22), (68, 25, 68, 27), (68, 36, 68, 38), (68, 49, 68, 51), (29, 19, 32, 19), (40, 19, 42, 19), (64, 19, 66, 19),
              (30, 52, 32, 52), (46, 52, 49, 52), (6, 29, 8, 29), (6, 33, 8, 33), (8, 52, 10, 52), (20, 52, 22, 52), (33, 6, 33, 8), (76, 15, 78, 15), (87, 24, 89, 24), (87, 28, 89, 28), (86, 47, 88, 47), (37, 56, 37, 58)): g(*a, G)
    # upper floor
    for a in ((27, 21, 27, 23), (27, 30, 27, 32), (27, 37, 27, 39), (27, 47, 27, 49), (27, 57, 27, 59), (68, 20, 68, 22), (68, 36, 68, 38), (68, 49, 68, 51), (68, 56, 68, 58), (68, 8, 68, 10), (31, 19, 32, 19), (64, 19, 66, 19), (29, 52, 31, 52), (62, 52, 64, 52), (24, 29, 26, 29), (12, 29, 14, 29),
              (8, 33, 10, 33), (8, 43, 10, 43), (8, 53, 10, 53), (33, 6, 33, 8), (78, 24, 81, 24), (78, 28, 81, 28), (86, 47, 88, 47)): g(*a, U)
    # to the outside, with a step down
    for x0, z0, x1, z1, dx, dz, h in ((45, 63, 50, 63, 0, 1, 4), (8, 63, 10, 63, 0, 1, 3), (78, 63, 80, 63, 0, 1, 3), (33, 34, 33, 36, 1, 0, 3), (62, 34, 62, 36, -1, 0, 3), (46, 25, 48, 25, 0, 1, 3), (38, 46, 40, 46, 0, -1, 3), (55, 46, 57, 46, 0, -1, 3)):
        g(x0, z0, x1, z1, G, h=h); f = {(1, 0): 'west', (-1, 0): 'east', (0, 1): 'north', (0, -1): 'south'}[(dx, dz)]
        b.fill(x0 + dx, 8, z0 + dz, x1 + dx, 8, z1 + dz, 'stone_brick_stairs[facing=%s]' % f)
    # tree house bridges, attic to terrace
    g(33, 31, 33, 33, U); g(46, 25, 48, 25, U); g(68, 56, 68, 58, A)

def windows(b):
    def row(f, at, spans, y0, y1, s='glass_pane'):
        for a, c in spans: window(b, *((a, at, c, at) if f == 'z' else (at, a, at, c)), y0, y1, s)
    # tall windows of the ground and upper floors, west and east fronts
    w = [(6, 8), (12, 14), (18, 20), (24, 26), (36, 38), (42, 44), (48, 50), (54, 56), (59, 61)]
    row('x', 4, w[:4], 11, 18); row('x', 4, w[4:], 10, 12); row('x', 4, w[4:], 16, 18)
    row('x', 91, w[:4], 10, 12); row('x', 91, w[:4], 16, 18); row('x', 91, [(30, 32), (36, 38), (42, 44)], 10, 18); row('x', 91, w[6:], 10, 12); row('x', 91, w[6:], 16, 18)
    row('z', 4, [(7, 9), (13, 15), (19, 21)], 13, 18); row('z', 4, [(71, 73), (77, 79), (83, 85)], 10, 12); row('z', 4, [(71, 73), (77, 79), (83, 85)], 16, 18); row('z', 4, [(29, 31), (65, 66)], 16, 18)
    row('z', 63, [(13, 15), (19, 21), (25, 26), (30, 31), (34, 35), (71, 73), (84, 86)], 10, 12); row('z', 63, [(7, 9), (13, 15), (19, 21), (30, 32), (62, 64), (71, 73), (77, 79), (84, 86)], 16, 18); row('z', 63, [(39, 41), (54, 56)], 10, 18); row('z', 63, [(45, 50)], 15, 18)
    # courtyard fronts
    for z in (25, 46):
        for x in (35, 41, 51, 59) if z == 25 else (35, 43, 51, 59): row('z', z, [(x, x + 1 + (x < 59))], 10, 12); row('z', z, [(x, x + 1 + (x < 59))], 16, 18)
    for x in (33, 62):
        for z in (27, 38, 42): row('x', x, [(z, z + 2)], 10, 12)
        for z in ((27, 35, 39, 43) if x == 33 else (27, 32, 37, 42)): row('x', x, [(z, z + 2)], 16, 18)
    # ledges below the windows
def stairs(b):
    # west strip: up to the west, down to the east
    b.fill(5, 8, 30, 26, 8, 32, 'polished_andesite'); b.fill(18, 14, 30, 21, 14, 32, None); flight(b, 23, 30, 3, -1, 0, G, 6, 'spruce')
    b.fill(10, 8, 30, 15, 8, 32, None); b.fill(9, 8, 30, 9, 8, 32, 'polished_andesite')
    for i in range(6): b.fill(10 + i, 8 - i, 30, 10 + i, 8 - i, 32, 'stone_brick_stairs[facing=west]')
    for x in range(18, 22): pass
    # east strip
    b.fill(69, 8, 25, 90, 8, 27, 'polished_andesite'); b.fill(74, 14, 25, 77, 14, 27, None); flight(b, 72, 25, 3, 1, 0, G, 6, 'spruce'); b.fill(78, 9, 25, 78, 13, 27, 'stone_bricks')
    b.fill(81, 8, 25, 86, 8, 27, None)
    for i in range(6): b.fill(86 - i, 8 - i, 25, 86 - i, 8 - i, 27, 'stone_brick_stairs[facing=east]')
    b.fill(84, 20, 25, 87, 20, 27, None); flight(b, 82, 25, 3, 1, 0, U, 6, 'spruce')
    # north west: up to the north
    b.fill(28, 14, 11, 30, 14, 14, None); flight(b, 28, 15, 3, 0, -1, G, 6, 'spruce')
    # hall: two flights
    flight(b, 45, 53, 3, -1, 0, G, 6, 'dark_oak'); flight(b, 50, 53, 3, 1, 0, G, 6, 'dark_oak'); b.fill(38, 14, 53, 39, 14, 55, PARQ); b.fill(56, 14, 53, 57, 14, 55, PARQ)
    # attic stairs from lost and found and from the computer room
    b.fill(31, 20, 60, 34, 20, 62, None); flight(b, 29, 60, 3, 1, 0, U, 6, 'spruce'); b.fill(61, 20, 60, 64, 20, 62, None); flight(b, 66, 60, 3, -1, 0, U, 6, 'spruce')

def cellar(b):
    """Boiler room, tunnel, dry pool, archive. Everything below the slab at y=8."""
    st = mix('stone_bricks', 'stone_bricks', 'stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks'); br = mix('bricks', 'bricks', 'bricks', 'mud_bricks')
    def vault(x0, z0, x1, z1, fl, w, h=5): b.fill(x0, 2, z0, x1, 2, z1, fl); b.walls(x0 - 1, 2, z0 - 1, x1 + 1, 7, z1 + 1, w)
    vault(5, 34, 26, 51, mix('smooth_stone', 'smooth_stone', 'andesite', 'polished_andesite'), br); vault(69, 29, 90, 46, tiles('packed_mud', 'mud_bricks', 3), st); vault(28, 47, 74, 51, mix('stone_bricks', 'andesite', 'cobblestone'), st); vault(36, 53, 60, 62, 'light_blue_concrete', 'quartz_bricks')
    b.fill(5, 2, 30, 26, 2, 32, 'smooth_stone'); b.fill(4, 2, 29, 27, 7, 29, st); b.fill(4, 2, 30, 4, 7, 32, st); b.fill(27, 2, 30, 27, 7, 32, st); b.fill(69, 2, 25, 90, 2, 27, 'smooth_stone'); b.fill(68, 2, 24, 91, 7, 24, st); b.fill(68, 2, 25, 68, 7, 27, st); b.fill(91, 2, 25, 91, 7, 27, st)
    # solid below the flights
    for i in range(6): b.fill(10 + i, 2, 30, 10 + i, 7 - i, 32, st, keep=True) if i < 5 else None; b.fill(86 - i, 2, 25, 86 - i, 7 - i, 27, st, keep=True) if i < 5 else None
    b.fill(9, 2, 30, 9, 7, 32, st); b.fill(87, 2, 25, 87, 7, 27, st)
    g = lambda *a, **k: gap(b, *a, C, trim='polished_andesite' if False else 'stripped_spruce_log', **k)
    g(17, 33, 19, 33); g(27, 48, 27, 50); g(72, 47, 74, 47) ; g(77, 28, 79, 28); g(39, 52, 41, 52); g(55, 52, 57, 52); g(23, 33, 25, 33)
    # stair to the courtyard
    b.fill(45, 2, 41, 49, 7, 46, st); b.fill(46, 3, 47, 48, 7, 47, None)
    for i in range(5): b.fill(46, 3 + i, 46 - i, 48, 11, 46 - i, None) if i else b.fill(46, 3, 46, 48, 6, 46, None); b.fill(46, 3 + i, 46 - i, 48, 3 + i, 46 - i, 'stone_brick_stairs[facing=north]')
    facade(b, 45, 46, 49, 46, 8, 13); b.fill(46, 7, 46, 48, 7, 46, 'stripped_spruce_log[axis=x]')
    # the pool basin: one deeper than its rim
    pt = checker('light_blue_concrete', 'cyan_terracotta', 1); b.fill(35, 1, 52, 61, 1, 63, 'light_blue_concrete'); b.fill(36, 2, 53, 60, 2, 62, tiles('smooth_quartz', 'light_gray_concrete', 3))
    b.fill(41, 0, 55, 57, 0, 60, lambda x, y, z: 'blue_terracotta' if z in (56, 59) else 'light_blue_concrete' if (x + z) % 2 else 'light_blue_glazed_terracotta'); b.fill(41, 1, 55, 57, 2, 60, None); b.walls(40, 1, 54, 58, 1, 61, 'light_blue_concrete'); b.walls(40, 2, 54, 58, 2, 61, 'smooth_quartz')
    b.fill(41, 1, 55, 41, 1, 60, 'quartz_stairs[facing=west]'); b.fill(42, 1, 55, 42, 1, 60, None); b.fill(57, 1, 55, 57, 1, 60, 'quartz_stairs[facing=east]')
ROOMS = []
def school():
    b = Build(); R.seed(11)
    for f in (ground, shell, roofs, tower, cellar, openings, windows, stairs): f(b)
    for f in ROOMS: f(b)
    b.connect(); return b

VIEWS = {'over_sw': (4, 62, 122, 46, 8, 38, 48), 'over_ne': (118, 58, -34, 48, 8, 36, 48), 'front': (30, 11, 82, 48, 22, 58, 75)}
def scene(b, man, people=()):
    import render; s = render.Scene().add(b); d = man.get('dressing', {})
    [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, []) if e['type'] != 'minecraft:text_display']
    return s
START = (47.5, 49.5, 9.0)
def floors(b, w=.9, h=2.7, start=START): import reach; return reach.reach(b, start, w, h, (4.5, 4.5, 91.5, 75.5))
def light(b):
    """Vanilla light: sky and block light in one array, coordinates relative to LO."""
    import numpy as np, build as B
    n = [HI[i] - LO[i] + 3 for i in range(3)]; op = np.zeros(n, bool); em = np.zeros(n, 'i1'); damp = np.zeros(n, 'i1')
    for (x, y, z), (k, p) in b.b.items():
        q = (x - LO[0] + 1, y - LO[1] + 1, z - LO[2] + 1); op[q] = B.opaque(k, p); em[q] = B.light(k, p); damp[q] = 1 if k.endswith(('leaves', 'water')) else 0
    sky = np.where(np.cumsum((op | (damp > 0))[:, ::-1], 1)[:, ::-1] == 0, 15, 0).astype('i1')
    def flood(l):
        for _ in range(16):
            m = l.copy()
            for ax in range(3):
                for s in (1, -1): r = np.roll(l, s, ax) - 1; m = np.maximum(m, r)
            m[op] = l[op]; l = m
        return l
    return np.maximum(flood(sky), flood(em)), flood(sky)
def check(b):
    from collections import Counter
    s = {}
    for w, h in ((.45, .9), (.9, .9), (.9, 2.7)):
        s[w, h] = r = floors(b, w, h); print('body %.2f x %.1f: %d floor cells, %d columns; cellar %d ground %d upper %d top %d' % (w, h, len(r), len({(x, z) for x, z, y in r}), *(sum(a <= y < c for _, _, y in r) for a, c in ((0, 7.4), (7.4, 13.4), (13.4, 19.4), (19.4, 60)))))
    l, _ = light(b); dark = sorted((int(l[int(x - .5) - LO[0] + 1, int(y + .99) - LO[1] + 1, int(z - .5) - LO[2] + 1]), x, y, z) for x, z, y in s[.45, .9]); bad = [d for d in dark if d[0] < 5]
    print('dark floor cells (<5):', len(bad), bad[:40:3])
    for (x, y, z), n in GAPS: print('UNREACHED', n, x, y, z) if not any(abs(a - x) <= 1.1 and abs(c - z) <= 1.1 and abs(f - y) < 1 for a, c, f in s[.9, 2.7]) else None
    return s
GAPS = []
MAN = {'bounds': box(*LO, *HI), 'time': 9600}
def main():
    b = school(); a = sys.argv[1:]
    if a and a[0] == 'check': return check(b)
    if a and a[0] == 'look':
        os.makedirs(a[1], exist_ok=True); s = scene(b, MAN); want = a[2:] or list(VIEWS); size = (900, 506)
        s.shoot([('%s/%s.png' % (a[1], v), VIEWS[v], None) for v in want if v in VIEWS], size, MAN['time'])
        for v, y in (('plan_c', 6), ('plan_g', 12), ('plan_u', 18), ('plan_a', 24)):
            if v in want or 'plans' in want: s.plan('%s/%s.png' % (a[1], v), y, (1100, 940))
if __name__ == '__main__': main()
