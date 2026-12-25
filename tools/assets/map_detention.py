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
GAPS = []
def gap(b, x0, z0, x1, z1, y, h=3, trim='stripped_oak_log', arch=True):
    """A doorway: clear cells, timber lintel. Works for walls of any thickness."""
    b.fill(x0, y, z0, x1, y + h - 1, z1, None); ax = 'x' if x1 - x0 >= z1 - z0 else 'z'
    GAPS.append(((x0 + x1) / 2 + .5, y, (z0 + z1) / 2 + .5, y))
    if arch: b.fill(x0, y + h, z0, x1, y + h, z1, '%s[axis=%s]' % (trim, ax))
def lamp(b, x, y, z, kind='lantern'): b.set(x, y, z, 'lantern[hanging=true]' if kind == 'lantern' else kind)
LEAF = [0]
def panel(b, x0, z0, x1, z1, y, glow='ochre_froglight', rim='birch_trapdoor[half=top]'):
    """Ceiling light: a glowing strip with a thin wooden rim."""
    b.fill(x0, y, z0, x1, y, z1, glow)
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            if (x < x0 or x > x1) != (z < z0 or z > z1) and (x, y, z) not in b.b: b.set(x, y, z, rim)
def wall(b, x0, z0, x1, z1, y, h, low, high, skirt=None, top=None, n=2):
    for i in range(h):
        s = skirt if skirt and i == 0 else top if top and i == h - 1 else low if i <= n - (0 if skirt else 1) else high
        b.fill(x0, y + i, z0, x1, y + i, z1, s.replace('axis=x', 'axis=z') if x0 == x1 else s)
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
    fl(4, 20, 4, 91, 20, 63, lambda x, y, z: 'stripped_oak_log[axis=x]' if z % 6 == 2 else 'smooth_quartz' if x < 34 or x > 62 else 'birch_planks'); fl(34, 20, 26, 61, 20, 45, None)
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
    for x0, z0 in ((12, 10), (18, 10), (12, 18), (18, 18), (42, 11), (48, 11), (54, 11), (76, 12), (82, 12), (76, 18), (82, 18), (12, 38), (18, 38), (12, 48), (18, 48), (12, 58)): b.fill(x0 - 1, 25, z0 - 1, x0 + 1, 25, z0 + 1, 'waxed_oxidized_cut_copper'); b.fill(x0 - 1, 26, z0 - 1, x0 + 1, 26, z0 + 1, 'waxed_oxidized_cut_copper_slab'); b.set(x0, 26, z0, 'light_blue_stained_glass')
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
            if x % 5 == 0 and x not in (45, 50) and i: b.set(x, y - 1, z, 'stripped_spruce_wood[axis=z]')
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
              (8, 33, 10, 33), (8, 43, 10, 43), (8, 53, 10, 53), (33, 6, 33, 8), (27, 6, 27, 8), (78, 24, 81, 24), (78, 28, 81, 28), (86, 47, 88, 47)): g(*a, U)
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
    b.fill(5, 8, 30, 26, 8, 32, 'polished_andesite'); b.fill(18, 14, 30, 22, 14, 32, None); flight(b, 23, 30, 3, -1, 0, G, 6, 'spruce')
    b.fill(10, 8, 30, 15, 8, 32, None); b.fill(9, 8, 30, 9, 8, 32, 'polished_andesite')
    for i in range(6): b.fill(10 + i, 8 - i, 30, 10 + i, 8 - i, 32, 'stone_brick_stairs[facing=west]')
    for x in range(18, 22): pass
    # east strip
    b.fill(69, 8, 25, 90, 8, 27, 'polished_andesite'); b.fill(73, 14, 25, 77, 14, 27, None); flight(b, 72, 25, 3, 1, 0, G, 6, 'spruce'); b.fill(78, 9, 25, 78, 13, 27, 'stone_bricks')
    b.fill(81, 8, 25, 86, 8, 27, None)
    for i in range(6): b.fill(86 - i, 8 - i, 25, 86 - i, 8 - i, 27, 'stone_brick_stairs[facing=east]')
    b.fill(83, 20, 25, 87, 20, 27, None); flight(b, 82, 25, 3, 1, 0, U, 6, 'spruce')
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
    g(17, 33, 19, 33); g(27, 48, 27, 50); g(72, 46, 74, 47) ; g(77, 28, 79, 28); g(39, 52, 41, 52); g(55, 52, 57, 52); g(23, 33, 25, 33)
    # stair to the courtyard
    b.fill(45, 2, 41, 49, 7, 46, st); b.fill(46, 3, 47, 48, 7, 47, None)
    for i in range(5): b.fill(46, 3 + i, 46 - i, 48, 11, 46 - i, None) if i else b.fill(46, 3, 46, 48, 6, 46, None); b.fill(46, 3 + i, 46 - i, 48, 3 + i, 46 - i, 'stone_brick_stairs[facing=north]')
    facade(b, 45, 46, 49, 46, 8, 13); b.fill(46, 7, 46, 48, 7, 46, None)
    # the pool basin: one deeper than its rim
    pt = checker('light_blue_concrete', 'cyan_terracotta', 1); b.fill(35, 1, 52, 61, 1, 63, 'light_blue_concrete'); b.fill(36, 2, 53, 60, 2, 62, tiles('smooth_quartz', 'light_gray_concrete', 3))
    b.fill(41, 0, 55, 57, 0, 60, lambda x, y, z: 'blue_terracotta' if z in (56, 59) else 'light_blue_concrete' if (x + z) % 2 else 'light_blue_glazed_terracotta'); b.fill(41, 1, 55, 57, 2, 60, None); b.walls(40, 1, 54, 58, 1, 61, 'light_blue_concrete'); b.walls(40, 2, 54, 58, 2, 61, 'smooth_quartz')
    b.fill(41, 1, 55, 41, 1, 60, 'quartz_stairs[facing=west]'); b.fill(42, 1, 55, 42, 1, 60, None); b.fill(57, 1, 55, 57, 1, 60, 'quartz_stairs[facing=east]')
# ---------------------------------------------------------------- rooms
def skin(b, x0, z0, x1, z1, y, low, high, skirt='spruce_planks', top='stripped_spruce_log[axis=x]', sides='NESW', h=5, n=2, pil=None):
    """Clads the inside of a room, keeps doors and windows open and carries the lintels through."""
    for f, cells in (('N', [(x, z0, 0, -1) for x in range(x0, x1 + 1)]), ('S', [(x, z1, 0, 1) for x in range(x0, x1 + 1)]), ('W', [(x0, z, -1, 0) for z in range(z0, z1 + 1)]), ('E', [(x1, z, 1, 0) for z in range(z0, z1 + 1)])):
        if f not in sides: continue
        for x, z, dx, dz in cells:
            for i in range(h):
                s = b.get(x + dx, y + i, z + dz)[0]
                if s == 'minecraft:air' or 'glass' in s: continue
                v = 'stripped_oak_log[axis=%s]' % ('x' if dz else 'z') if s.endswith('stripped_oak_log') and 'top' not in s and i == 3 else skirt if i == 0 and skirt else top if i == h - 1 and top else low if i <= n else high
                if pil and i < h - 1 and v in (skirt, low, high) and (x if dz else z) % 6 == 4: v = pil
                b.set(x, y + i, z, v.replace('axis=x', 'axis=z') if dx else v)
def clear(b, x, z, y, h=3): return all((x, y + i, z) not in b.b for i in range(h))
def lamps(b, xs, zs, y, s='lantern[hanging=true]'):
    for x in xs:
        for z in zs:
            if (x, y, z) not in b.b and (x, y + 1, z) in b.b: b.set(x, y, z, s)
def floor(b, x0, z0, x1, z1, y, s): b.fill(x0, y - 1, z0, x1, y - 1, z1, s)
def board(b, x0, z0, x1, z1, y, f, col='green_terracotta'):
    """Chalkboard in a wooden frame with a ledge for chalk."""
    b.fill(x0, y + 1, z0, x1, y + 2, z1, col); d = DIR[f]; b.fill(x0, y + 3, z0, x1, y + 3, z1, 'stripped_oak_log[axis=%s]' % ('x' if z0 == z1 else 'z'))
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x + d[0], y, z + d[2]) not in b.b and False: b.set(x + d[0], y, z + d[2], 'oak_slab')
def mosaic(b, art, col, x, y, z, ax='x', step=1):
    for r, l in enumerate(art):
        for i, c in enumerate(l):
            if c != ' ': b.set(x + (i * step if ax == 'x' else 0), y - r, z + (i * step if ax == 'z' else 0), col[c])

def gym(b):
    def fl(x, y, z):
        if z in (5, 24) or x in (5, 22): return 'white_concrete'
        if (x - 13.5) ** 2 + (z - 18.5) ** 2 <= 14 and (x - 13.5) ** 2 + (z - 18.5) ** 2 >= 8: return 'blue_concrete'
        if x in (9, 18) and 14 <= z <= 23: return 'red_concrete'
        return 'birch_planks' if (z // 2) % 2 else 'stripped_birch_log[axis=x]'
    floor(b, 5, 5, 26, 28, G, fl); floor(b, 23, 5, 26, 28, U, 'spruce_planks'); floor(b, 5, 25, 22, 28, U, 'spruce_planks')
    skin(b, 5, 5, 26, 28, G, 'cyan_terracotta', 'smooth_sandstone', 'dark_oak_planks', None, 'ES'); skin(b, 5, 5, 26, 28, U, 'smooth_sandstone', 'smooth_sandstone', 'dark_oak_planks', 'stripped_oak_log[axis=x]', 'ES')
    # ball pit
    b.fill(6, 7, 6, 13, 7, 12, lambda *a: pick(*DYES) + '_wool'); b.fill(6, 8, 6, 13, 8, 12, None); b.walls(5, 9, 5, 14, 9, 13, 'red_concrete'); b.set(14, 9, 13, 'redstone_lamp[lit=true]'); b.set(5, 9, 13, 'redstone_lamp[lit=true]'); b.set(14, 9, 5, 'redstone_lamp[lit=true]'); b.fill(14, 9, 8, 14, 9, 9, None); b.set(14, 9, 7, 'yellow_concrete'); b.set(14, 9, 10, 'yellow_concrete')
    for x in range(6, 14):
        for z in range(6, 13):
            if R.random() < .5: b.set(x, 8, z, pick(*DYES) + pick('_wool', '_wool', '_concrete'))
            if x < 9 and z > 8 and R.random() < .5: b.set(x, 8, z, pick(*DYES) + '_wool'); b.set(x, 9, z, pick(*DYES) + '_wool')
    put(b, ((15, 6), (16, 11), (18, 9), (21, 14), (12, 15), (20, 6), (7, 16)), G, tuple(d + '_wool' for d in DYES))
    # wall bars and ropes
    for z in (15, 16, 18, 19, 21, 22): b.fill(5, 9, z, 5, 13, z, 'ladder[facing=east]')
    for z in (14, 17, 20, 23): b.fill(5, 9, z, 5, 13, z, 'stripped_oak_log')
    b.fill(15, 18, 8, 22, 18, 8, 'stripped_spruce_log[axis=x]')
    for x in (16, 18, 20): b.fill(x, 11, 8, x, 17, 8, 'chain')
    # apparatus
    for x, z in ((8, 19), (8, 20)): stack(b, x, G, z, 'stripped_oak_log[axis=z]', 'oak_planks', 'brown_wool')
    b.fill(11, 9, 20, 12, 9, 22, 'blue_wool'); b.fill(13, 9, 21, 14, 9, 22, 'blue_carpet'); b.fill(16, 9, 11, 17, 9, 12, 'light_blue_wool') if False else None
    for x in (16, 20): b.set(x, 9, 16, 'oak_fence')
    b.fill(16, 10, 16, 20, 10, 16, 'oak_slab'); b.set(11, 9, 16, 'slime_block'); b.set(12, 9, 17, 'slime_block'); b.set(11, 9, 17, 'slime_block'); b.set(12, 9, 16, 'slime_block')
    b.set(22, 9, 5, 'barrel[facing=up]'); b.set(21, 9, 5, 'barrel[facing=up]'); b.set(22, 10, 5, 'orange_concrete'); b.set(19, 9, 5, 'hay_block'); b.set(18, 9, 5, 'hay_block'); b.set(19, 10, 5, 'hay_block[axis=x]')
    # baskets made of hoppers
    for z in (): pass
    # scoreboard on the gallery front
    for x in range(8, 20): b.set(x, 14, 24, 'stripped_oak_log[axis=x]') if (x, 14, 24) in b.b else None
    # stand under the south gallery, open below
    for i, z in enumerate((26, 27)): b.fill(10, 9 + i, z, 21, 9 + i, z, 'spruce_slab[type=top]')
    for x in (10, 14, 18, 21): b.set(x, 9, 27, 'spruce_fence')
    put(b, ((12, 27), (17, 27)), G, 'red_wool'); b.set(20, 9, 27, 'orange_wool'); b.set(24, 9, 26, 'composter'); b.set(25, 9, 25, 'water_cauldron[level=3]')
    # galleries
    for z in range(5, 25): b.set(23, 15, z, 'oak_fence')
    for x in range(5, 23): b.set(x, 15, 25, 'oak_fence')
    b.set(23, 15, 25, 'oak_fence')
    for z in (8, 9, 12, 13, 17, 18): b.set(25, 15, z, 'oak_stairs[facing=east]')
    for z, s in ((6, 'blue_wool'), (10, 'red_wool'), (11, 'barrel[facing=up]'), (15, 'yellow_wool'), (19, 'potted_cactus')): b.set(25, 15, z, s)
    for x, s in ((6, 'anvil'), (7, 'anvil[facing=east]'), (9, 'iron_block'), (10, 'hay_block'), (17, 'blue_wool'), (18, 'blue_wool'), (19, 'red_wool'), (21, 'chest[facing=north]')): b.set(x, 15, 27, s)
    b.set(17, 16, 27, 'blue_carpet')
    for x in (9, 18):
        for z in (10, 19): panel(b, x - 1, z, x + 1, z, 15); b.fill(x, 16, z, x, 19, z, 'chain')
    for x in (7, 12, 17, 24): lamp(b, x, 13, 27)
    for z in (7, 14, 20): lamp(b, 25, 13, z); lamp(b, 25, 19, z)
    for x in (7, 14, 20): lamp(b, x, 19, 27)
    for z in (8, 16): b.set(24, 9, z, 'oak_stairs[facing=east]'); b.set(24, 9, z + 1, 'oak_stairs[facing=east]')
    b.set(24, 9, 13, 'orange_wool'); b.set(24, 9, 14, 'yellow_wool'); b.set(24, 10, 13, 'light_blue_wool'); b.set(24, 9, 5, 'white_wool'); b.set(25, 9, 5, 'white_wool'); b.set(25, 10, 5, 'white_wool')

def strips(b):
    # west strip, ground: caretaker's corner
    b.fill(17, 9, 30, 17, 13, 32, 'bricks'); b.set(5, 9, 30, 'barrel[facing=up]'); b.set(5, 9, 31, 'cauldron'); b.set(5, 9, 32, 'barrel[facing=east]'); b.set(5, 10, 30, 'potted_dead_bush'); b.set(16, 9, 30, 'composter'); b.set(16, 9, 31, 'hay_block') ; b.set(16, 9, 32, 'chest[facing=west]'); b.set(26, 9, 30, None)
    for z in (30, 31, 32): b.set(9, 9, z, None)
    for x in range(10, 16): pass
    # upstairs: a map cabinet and a bench by the window
    b.fill(5, 15, 30, 5, 15, 32, 'oak_stairs[facing=west]'); b.set(6, 15, 32, 'potted_fern'); b.set(16, 15, 30, 'barrel[facing=up]'); b.set(16, 16, 30, 'potted_red_tulip'); b.set(17, 15, 30, 'chest[facing=south]')
    for z in (30, 32): b.set(18, 15, z, None)
    for x in (22,): b.set(x, 15, 30, None)
    for x, z, y in ((7, 31, 13), (24, 31, 13), (8, 31, 19), (15, 31, 19), (24, 31, 19)): lamp(b, x, y, z)
    b.fill(23, 15, 30, 23, 15, 31, 'oak_fence') if False else None
    # east strip
    for x, z, y in ((70, 26, 13), (88, 26, 13), (79, 26, 19), (71, 26, 19), (89, 26, 25)): lamp(b, x, y, z)
    b.set(69, 15, 25, 'chest[facing=east]'); b.set(69, 15, 26, 'barrel[facing=up]'); b.set(69, 15, 27, 'white_wool'); b.fill(70, 15, 25, 71, 15, 25, 'spruce_stairs[facing=north]'); b.fill(72, 15, 25, 72, 15, 27, 'oak_fence')
    b.set(90, 9, 25, 'barrel[facing=up]'); b.set(90, 9, 27, 'potted_azalea_bush'); b.set(79, 9, 26, 'chest[facing=east]'); b.set(79, 9, 25, 'spruce_planks'); b.set(79, 9, 27, 'barrel[facing=up]'); b.set(79, 10, 27, 'lantern')
    # north west stairwell
    b.fill(28, 9, 5, 28, 9, 7, None); b.set(28, 9, 10, None)
    for z in (5,): b.fill(29, 9, z, 32, 9, z, 'spruce_stairs[facing=north]')
    b.set(28, 9, 5, 'barrel[facing=up]'); b.set(28, 10, 5, 'yellow_concrete'); b.set(32, 9, 11, 'yellow_concrete'); b.set(32, 9, 12, 'red_concrete'); b.set(32, 10, 12, 'white_concrete'); b.set(32, 9, 16, 'potted_fern')
    for z in range(10, 15): b.set(31, 15, z, 'oak_fence')
    b.set(31, 15, 15, 'oak_fence'); b.fill(28, 15, 15, 30, 15, 15, 'oak_fence'); b.fill(28, 15, 17, 29, 15, 18, 'barrel[facing=up]'); b.set(28, 16, 18, 'potted_cornflower'); b.set(30, 15, 5, 'oak_stairs[facing=north]'); b.set(31, 15, 5, 'oak_stairs[facing=north]')
    b.set(31, 12, 12, 'light[level=12]'); b.set(20, 12, 23, 'light[level=12]')
    for x, y, z in ((30, 13, 7), (31, 13, 17), (30, 19, 7), (32, 19, 14)): lamp(b, x, y, z)

def corridors(b):
    LOCK = {G: ('waxed_oxidized', 'waxed_oxidized', 'waxed_oxidized', 'waxed_weathered', 'waxed_exposed'), U: ('waxed_exposed', 'waxed_exposed', 'waxed', 'waxed_weathered')}
    def run(y, cells, f, inner):
        """Dresses one side of an arm. cells runs along the wall, f is the way the furniture faces."""
        d = DIR[OPP[f]]; free = lambda c: (c[0] + d[0], y, c[1] + d[2]) in b.b and clear(b, c[0], c[1], y); i = 0
        while i < len(cells):
            n = 0
            while i + n < len(cells) and free(cells[i + n]) and n < 8: n += 1
            if n < 2: i += max(n, 1); continue
            seg = cells[i:i + n]; i += n; kind = R.random()
            glassy = any('glass' in b.get(x + d[0], y + 1, z + d[2])[0] for x, z in seg)
            if inner or glassy:
                k = R.randrange(4); m = seg[: max(2, min(len(seg), 5))]
                for j, (x, z) in enumerate(m):
                    e = j in (0, len(m) - 1)
                    if k == 0: b.set(x, y, z, 'smooth_quartz' if e else 'oak_slab[type=top]'); b.set(x, y + 1, z, plant()) if e else None
                    elif k == 1: b.set(x, y, z, 'barrel[facing=up]' if e else 'oak_stairs[facing=%s]' % OPP[f])
                    elif k == 2: b.set(x, y, z, 'spruce_planks' if e else 'moss_block'); b.set(x, y + 1, z, pick('fern', 'azalea', 'flowering_azalea', 'dead_bush')) if not e else None
                    else: b.set(x, y, z, 'birch_stairs[facing=%s]' % OPP[f] if j % 2 == 0 else pick('birch_planks', 'composter', 'bookshelf')); 
            elif kind < .66:
                m = seg[:6]; c = pick(*LOCK[y])
                for x, z in m:
                    locker(b, x, z, f, y, c, open=R.random() < .12)
                    b.set(x, y + 2, z, pick('oak_slab', 'oak_slab'));
                    if R.random() < .3: b.set(x, y + 2, z, pick('oak_planks', 'barrel[facing=up]', 'red_wool', 'yellow_wool', 'light_blue_concrete', 'bookshelf'))
                for x, z in seg[6:]: b.set(x, y, z, pick('composter', 'potted_fern', 'barrel[facing=up]'))
            elif kind < .84 and all('minecraft:air' != b.get(x + 2 * d[0], y + 1, z + 2 * d[2])[0] and 'glass' not in b.get(x + 2 * d[0], y + 1, z + 2 * d[2])[0] and (x + 2 * d[0], y, z + 2 * d[2]) in b.b for x, z in seg[:5]): # a recess with a seat and exhibits
                m = seg[:5]
                for j, (x, z) in enumerate(m):
                    w = (x + d[0], z + d[2])
                    if j in (0, len(m) - 1): b.fill(w[0], y, w[1], w[0], y + 3, w[1], 'stripped_oak_log'); b.set(x, y, z, 'barrel[facing=up]' if j == 0 else 'smooth_quartz'); b.set(x, y + 1, z, plant()) if j else None
                    else: b.fill(w[0], y, w[1], w[0], y + 2, w[1], None); b.set(w[0], y, w[1], 'oak_stairs[facing=%s]' % OPP[f] if j % 2 else pick('smooth_quartz', 'oak_planks', 'yellow_concrete')); b.set(w[0], y + 1, w[1], pick('decorated_pot', 'lantern', 'potted_azalea_bush', 'pumpkin', 'bookshelf')) if j % 2 == 0 else None
            else: # notice board over a bench
                for j, (x, z) in enumerate(seg[:6]):
                    b.set(x, y, z, 'oak_stairs[facing=%s]' % OPP[f] if j % 5 else pick('water_cauldron[level=3]', 'composter', 'barrel[facing=up]'))
                    b.set(x + d[0], y + 2, z + d[2], pick('stripped_birch_log[axis=y]', 'orange_terracotta', 'yellow_wool'))
    for y in (G, U):
        run(y, [(x, 20) for x in range(34, 63)], 'south', False); run(y, [(x, 24) for x in range(34, 62)], 'north', True)
        run(y, [(x, 51) for x in range(34, 63) if y == G or not 37 <= x <= 58], 'north', False); run(y, [(x, 47) for x in range(34, 62)], 'south', True)
        run(y, [(28, z) for z in range(25, 47)], 'east', False); run(y, [(32, z) for z in range(26, 46)], 'west', True)
        run(y, [(67, z) for z in range(25, 47)], 'west', False); run(y, [(63, z) for z in range(26, 46)], 'east', True)
    # wings: a trophy wall reaches past the middle from one side, the next one from the other
    def wing(y, cells, ax):
        for k, (x, z) in enumerate(cells):
            end = k == len(cells) - 1
            b.set(x, y, z, 'dark_oak_planks'); b.set(x, y + 1, z, 'stripped_oak_log' if end else pick('chiseled_bookshelf[facing=%s,slot_0_occupied=true,slot_1_occupied=true,slot_4_occupied=true]' % ('north' if ax == 'z' else 'east'), 'bookshelf', 'glass')); b.set(x, y + 2, z, 'stripped_oak_log' if end else pick('glass', 'bookshelf', 'warped_planks', 'yellow_wool')); b.set(x, y + 3, z, 'warped_planks' if y == G else 'yellow_terracotta')
    for y in (G, U):
        for n, x in enumerate((44, 53)):
            wing(y, [(x, z) for z in ((20, 21, 22) if n == 0 else (24, 23, 22))], 'x'); b.fill(x, y + 4, 20, x, y + 4, 24, 'stripped_oak_log[axis=z]')
            if y == G: wing(y, [(x, z) for z in ((47, 48, 49) if n == 0 else (51, 50, 49))], 'x'); b.fill(x, y + 4, 47, x, y + 4, 51, 'stripped_oak_log[axis=z]')
        for n, z in enumerate((29, 41)):
            for x0 in (28, 63): wing(y, [(x, z) for x in ((x0, x0 + 1, x0 + 2) if (n + (x0 > 30)) % 2 == 0 else (x0 + 4, x0 + 3, x0 + 2))], 'z'); b.fill(x0, y + 4, z, x0 + 4, y + 4, z, 'stripped_oak_log[axis=x]')
        for x in list(range(36, 61, 5)):
            for z in (22, 49): lamp(b, x, y + 4, z)
        for z in range(26, 47, 5):
            for x in (30, 65): lamp(b, x, y + 4, z)
        for x in (30, 65):
            for z in (22, 49): panel(b, x, z - 1, x, z + 1, y + 4)
    # junction islands
    for (x, z), y, s in (((30, 22), G, ('smooth_quartz', 'decorated_pot')), ((65, 22), G, ('oak_planks', 'flowering_azalea')), ((30, 49), G, ('chiseled_quartz_block', 'jack_o_lantern[facing=south]')), ((65, 49), G, ('barrel[facing=up]', 'potted_bamboo')),
                         ((30, 22), U, ('chiseled_bookshelf', 'lantern')), ((65, 22), U, ('smooth_quartz', 'skeleton_skull[rotation=12]')), ((65, 49), U, ('oak_planks', 'potted_azalea_bush'))):
        stack(b, x, y, z, *s)
        for f in ('north', 'south'): b.set(x, y, z + DIR[f][2], 'oak_stairs[facing=%s]' % OPP[f])
    # things left lying about
    for x, z, y, s in ((38, 22, G, 'red_carpet'), (51, 23, G, 'white_carpet'), (57, 21, G, 'orange_wool'), (31, 35, G, 'yellow_carpet'), (64, 32, G, 'composter'), (59, 48, G, 'white_carpet'), (36, 50, G, 'light_blue_carpet'), (49, 22, G, 'oak_button[face=floor]'), (56, 22, U, 'white_carpet'), (31, 43, U, 'red_carpet'), (66, 45, U, 'yellow_wool'), (50, 22, U, 'white_carpet')):
        if (x, y, z) not in b.b: b.set(x, y, z, s)
    # balustrade between upper corridor and hall
    for x in range(40, 56): b.set(x, 15, 52, 'dark_oak_fence')
    for x in (40, 45, 50, 55): b.set(x, 15, 52, 'stripped_dark_oak_log'); b.set(x, 16, 52, 'lantern' if x in (45, 50) else plant())
    for x in range(40, 46): b.set(x, 15, 56, None)

def theatre(b):
    skin(b, 34, 5, 62, 18, G, 'red_terracotta', 'orange_terracotta', 'dark_oak_planks', 'stripped_oak_log[axis=x]', 'NESW', 5, pil='stripped_oak_log'); skin(b, 34, 5, 62, 18, U, 'orange_terracotta', 'yellow_terracotta', 'stripped_oak_log[axis=x]', 'dark_oak_planks', 'NESW', 5, pil='stripped_oak_log')
    floor(b, 34, 5, 50, 18, G, lambda x, y, z: 'red_wool' if z in (11, 12) or z in (17,) else 'dark_oak_planks')
    for x in (38, 40, 42, 44, 46):
        for z in (6, 7, 8, 9, 10, 13, 14, 15, 16):
            if x < 40 and z < 9 and x == 38: continue
            b.set(x, G, z, 'mangrove_stairs[facing=west]')
    for p, s in (((42, 8), 'red_wool'), ((46, 14), 'mangrove_planks'), ((40, 16), None), ((44, 6), 'red_carpet')): b.set(p[0], G, p[1], s)
    # stage: planks over a crawlspace
    b.fill(51, 9, 6, 61, 9, 17, None); b.fill(50, 10, 6, 62, 10, 17, 'spruce_planks'); b.fill(50, 9, 6, 50, 9, 17, 'dark_oak_planks'); b.fill(62, 9, 6, 62, 9, 17, 'dark_oak_planks')
    for z in (8, 9, 15): b.set(50, 9, z, None)
    b.set(62, 9, 12, None); b.set(63, 9, 12, None); b.set(62, 9, 11, None); b.set(63, 9, 11, None)
    for x in (54, 58):
        for z in (8, 11, 15): b.set(x, 9, z, 'spruce_log')
    for x, z, s in ((52, 6, 'barrel[facing=up]'), (53, 6, 'barrel[facing=south]'), (57, 13, 'jack_o_lantern[facing=west]'), (52, 13, 'pumpkin'), (60, 7, 'jack_o_lantern[facing=south]'), (60, 16, 'red_wool'), (61, 16, 'red_wool'), (55, 17, 'chest[facing=north]'), (56, 9, 'white_wool'), (52, 17, 'jack_o_lantern[facing=east]'), (59, 13, 'cobweb'), (56, 6, 'oak_planks')): b.set(x, 9, z, s)
    b.fill(49, 9, 6, 49, 9, 7, 'dark_oak_stairs[facing=east]'); b.fill(49, 9, 16, 49, 9, 17, 'dark_oak_stairs[facing=east]')
    for z in range(8, 16): b.set(50, 11, z, None)
    for z in (9, 11, 13, 15): b.set(50, 11, z, 'lantern' if z in (11, 13) else 'redstone_lamp[lit=true]') if z in (11, 13) else None
    # curtain
    for z in (6, 17): b.fill(52, 11, z, 52, 18, z, 'red_wool')
    b.fill(52, 18, 6, 52, 19, 17, 'red_wool'); b.fill(52, 17, 6, 52, 17, 17, lambda x, y, z: 'yellow_wool' if z % 3 == 0 else 'red_wool')
    # backdrops: sunset hills at the back, a castle and a sea as flats
    sky = ['PPPPPPPPPPPP', 'MMMMPPPPMMMM', 'OOOMMMMMOOOO', 'OYYOOOOOOYOO', 'YYYYLLYYYYYY', 'YLLYYYYYDDYY', 'DDDDYYDDDDDD', 'GDDDDDDDGGGG', 'GGGGGGGGGGGG']; col = {'P': 'purple_concrete', 'M': 'magenta_concrete', 'O': 'orange_concrete', 'Y': 'yellow_concrete', 'L': 'white_concrete', 'D': 'green_concrete', 'G': 'lime_concrete'}
    mosaic(b, sky, col, 61, 19, 6, 'z')
    b.fill(61, 11, 7, 61, 13, 9, None); b.fill(61, 11, 14, 61, 13, 16, None)
    mosaic(b, ['S S S', 'SSSSS', 'SSBSS', 'SBBBS', 'SBBBS'], {'S': 'light_gray_concrete', 'B': 'black_concrete'}, 58, 15, 10, 'z')
    b.fill(58, 11, 11, 58, 12, 13, None); b.fill(58, 11, 12, 58, 12, 12, None)
    mosaic(b, ['WLLW', 'LBBL', 'BBBB'], {'W': 'white_concrete', 'L': 'light_blue_concrete', 'B': 'blue_concrete'}, 56, 13, 6, 'z'); b.set(56, 11, 6, 'blue_concrete')
    for x, z in ((54, 15), (57, 16)): stack(b, x, 11, z, 'brown_concrete', 'lime_concrete', 'lime_concrete')
    b.set(54, 11, 8, 'chest[facing=west]'); b.set(55, 11, 13, 'gold_block'); b.set(53, 11, 9, 'barrel[facing=up]'); b.set(59, 11, 9, 'light_gray_concrete'); b.set(54, 11, 11, None); b.set(60, 11, 12, 'hay_block'); b.set(53, 11, 14, 'oak_stairs[facing=east]'); b.set(55, 11, 10, 'yellow_concrete')
    # lights
    b.fill(49, 19, 6, 49, 19, 17, 'iron_bars'); [b.set(49, 18, z, 'redstone_lamp[lit=true]') for z in (7, 9, 11, 13, 15)]
    b.fill(57, 19, 7, 57, 19, 16, lambda x, y, z: 'redstone_lamp[lit=true]' if z % 3 == 0 else 'dark_oak_planks')
    for x in (40, 45):
        for z in (8, 15): b.fill(x, 18, z, x, 19, z, 'chain'); b.set(x, 17, z, 'lantern[hanging=true]')
    for x in (36,):
        for z in (7, 12, 16): lamp(b, x, 13, z)
    # balcony
    b.fill(34, 14, 5, 37, 14, 18, 'dark_oak_planks'); [b.set(37, 15, z, 'dark_oak_fence') for z in range(6, 18)]
    for z in (9, 10, 12, 13, 15, 16): b.set(35, 15, z, 'mangrove_stairs[facing=west]')
    b.set(36, 15, 17, 'observer[facing=east]'); b.set(35, 15, 17, 'redstone_lamp[lit=true]'); b.set(35, 15, 11, 'red_carpet'); lamp(b, 35, 19, 8); lamp(b, 35, 19, 14)
    b.set(48, 9, 9, None)
    for x, y, z in ((54, 14, 9), (54, 14, 14), (57, 16, 11), (59, 13, 8), (59, 13, 15), (60, 17, 11), (43, 12, 7), (43, 12, 15), (47, 13, 11), (39, 12, 11)): b.set(x, y, z, 'light[level=13]') if (x, y, z) not in b.b else None
    for x in (40, 46):
        for z in (6, 17): b.set(x, 12, z, 'wall_torch[facing=%s]' % ('south' if z == 6 else 'north'))

def backstage(b):
    for z in (7, 14): gap(b, 63, z, 63, z + 2, 11); b.fill(62, 11, z, 62, 13, z + 2, None); b.fill(64, 10, z, 64, 10, z + 2, 'spruce_stairs[facing=west]'); b.fill(65, 9, z, 65, 9, z + 2, 'spruce_stairs[facing=west]'); b.fill(64, 9, z, 64, 9, z + 2, 'spruce_planks')
    b.fill(63, 9, 11, 63, 9, 12, None)
    floor(b, 64, 5, 67, 18, G, 'spruce_planks')
    for x, s in ((64, 'barrel[facing=up]'), (65, 'red_wool'), (66, 'loom[facing=south]'), (67, 'chest[facing=south]')): b.set(x, 9, 5, s)
    b.set(64, 10, 5, 'potted_red_tulip'); b.set(65, 10, 5, 'yellow_wool'); b.set(67, 9, 6, 'crimson_planks'); b.set(67, 9, 12, 'smooth_quartz'); b.set(67, 9, 13, 'smooth_quartz'); b.set(67, 10, 12, 'candle[candles=3,lit=true]'); b.set(67, 11, 12, 'glass_pane'); b.set(67, 11, 13, 'glass_pane'); b.set(66, 9, 13, 'crimson_stairs[facing=west]'); b.set(67, 10, 13, 'potted_red_tulip')
    b.set(64, 9, 18, None); b.set(67, 9, 16, 'white_wool'); b.set(67, 10, 16, 'purple_wool'); b.set(67, 9, 17, 'magenta_wool')
    for z in (6, 11, 17): lamp(b, 66, 13, z)
    # upstairs: costumes on racks
    floor(b, 64, 5, 67, 18, U, 'dark_oak_planks')
    for z in (12, 14):
        b.set(65, 15, z, 'spruce_fence') ; b.set(66, 15, z, pick(*DYES) + '_wool'); b.set(65, 16, z, 'purple_wool'); b.set(66, 16, z, 'orange_wool')
    b.fill(64, 15, 5, 67, 15, 5, lambda x, y, z: pick('chest[facing=south]', 'barrel[facing=up]', 'white_wool')); b.set(64, 15, 6, 'loom[facing=east]'); b.set(64, 15, 7, 'yellow_shulker_box'); b.set(64, 15, 9, 'red_wool'); b.set(64, 16, 9, 'red_carpet'); b.set(64, 15, 17, 'light_blue_shulker_box'); b.set(67, 15, 12, 'creeper_head[rotation=4]'); b.set(67, 15, 13, 'red_shulker_box')
    for z in (7, 11, 16): lamp(b, 65, 19, z)

def music(b):
    skin(b, 69, 5, 90, 14, G, 'cherry_planks', 'white_terracotta', 'dark_oak_planks', pil='stripped_cherry_log'); floor(b, 70, 6, 89, 13, G, lambda x, y, z: 'cherry_planks' if (x + z) % 5 else 'stripped_cherry_log[axis=x]')
    # tiers for the orchestra round a grand piano (mesh) in the south east
    b.fill(79, 9, 6, 89, 9, 7, 'spruce_slab'); b.fill(85, 9, 6, 89, 9, 9, 'spruce_slab')
    for x in (72, 74, 76):
        for z in (6, 8): b.set(x, 9, z + 0, 'lectern[facing=west]') ; b.set(x + 1, 9, z, 'cherry_stairs[facing=east]')
    for x in range(79, 85, 2): b.set(x, 9, 6, 'note_block'); 
    b.set(80, 9, 9, 'cherry_stairs[facing=north]') ; b.set(82, 9, 9, 'cherry_stairs[facing=north]')
    b.set(88, 9, 6, 'white_wool'); b.set(88, 10, 6, 'red_carpet'); b.set(89, 9, 6, 'red_concrete'); b.set(89, 10, 6, 'white_carpet'); b.set(87, 9, 6, 'yellow_concrete')
    b.set(70, 9, 6, 'jukebox'); b.set(70, 10, 6, 'potted_cornflower'); b.set(70, 9, 13, 'jukebox'); b.set(71, 9, 13, 'note_block'); b.set(72, 9, 13, 'note_block'); b.set(73, 9, 13, 'barrel[facing=up]'); b.set(73, 10, 13, 'bell[attachment=floor]')
    b.set(80, 9, 13, 'bookshelf'); b.set(81, 9, 13, 'bookshelf'); b.set(81, 10, 13, 'note_block'); b.set(82, 9, 13, 'chest[facing=north]'); b.set(89, 9, 13, 'bell[attachment=floor]'); b.set(89, 9, 11, 'note_block'); b.set(75, 9, 11, 'cherry_stairs[facing=east]'); b.set(73, 9, 11, 'lectern[facing=west]')
    rug(b, 82, 10, 87, 12, G, 'light_blue', 'white')
    lamps(b, (73, 79, 85), (8, 12), 13)

def lounge(b):
    skin(b, 69, 16, 90, 23, G, 'yellow_concrete', 'white_terracotta', 'dark_oak_planks', pil='stripped_oak_log'); floor(b, 70, 17, 89, 22, G, checker('oak_planks', 'birch_planks', 1))
    # tea kitchen on the north side
    for x, s in ((80, 'smooth_quartz'), (81, 'furnace[facing=south]'), (82, 'water_cauldron[level=2]'), (83, 'smooth_quartz'), (84, 'smooth_quartz'), (85, 'barrel[facing=south]'), (86, 'barrel[facing=south]')): b.set(x, 9, 17, s)
    b.set(80, 10, 17, 'cake'); b.set(83, 10, 17, 'brewing_stand'); b.set(84, 10, 17, 'potted_fern'); b.fill(80, 12, 17, 86, 12, 17, 'spruce_slab'); b.set(81, 13, 17, 'flower_pot'); b.set(84, 13, 17, 'candle[candles=3]')
    # sofas
    for x in (71, 72, 73): b.set(x, 9, 17, 'mangrove_stairs[facing=north]')
    b.set(70, 9, 17, 'red_wool'); b.set(74, 9, 17, 'red_wool'); b.set(72, 9, 19, 'spruce_slab[type=top]'); b.set(73, 9, 19, 'spruce_slab[type=top]'); b.set(72, 10, 19, 'cake[bites=3]'); b.set(75, 9, 19, 'mangrove_stairs[facing=east]')
    for x in (76, 77, 78): b.set(x, 9, 22, 'mangrove_stairs[facing=south]')
    b.set(75, 9, 22, 'red_wool'); b.set(79, 9, 22, 'potted_bamboo'); rug(b, 71, 18, 78, 20, G, 'orange', 'brown')
    table(b, 81, 20, 84, 21, G, 'spruce', 'spruce_fence'); b.set(82, 10, 20, 'cake'); b.set(83, 10, 21, 'candle[candles=2]'); b.set(84, 10, 20, 'potted_dandelion')
    for x in (81, 83): b.set(x, 9, 19, 'spruce_stairs[facing=north]'); 
    b.set(82, 9, 22, 'spruce_stairs[facing=south]'); b.set(84, 9, 22, 'spruce_stairs[facing=south]'); b.set(80, 9, 21, 'spruce_stairs[facing=west]')
    b.set(89, 9, 17, 'bookshelf'); b.set(89, 10, 17, 'bookshelf'); b.set(89, 9, 18, 'bookshelf'); b.set(89, 10, 18, 'cake'); b.set(89, 9, 20, 'barrel[facing=up]'); b.set(70, 9, 18, 'red_wool'); b.set(86, 9, 22, 'chest[facing=north]')
    lamps(b, (72, 77, 82, 87), (19,), 13, 'light[level=15]')

def library(b):
    skin(b, 69, 29, 90, 46, G, 'green_concrete', 'orange_terracotta', 'dark_oak_planks', 'stripped_dark_oak_log[axis=x]', pil='stripped_dark_oak_log'); skin(b, 69, 29, 90, 46, U, 'green_concrete', 'white_terracotta', 'dark_oak_planks', 'stripped_dark_oak_log[axis=x]', pil='stripped_dark_oak_log')
    floor(b, 70, 30, 89, 45, G, lambda x, y, z: 'oak_planks' if (x + z) % 2 else 'spruce_planks'); b.fill(69, 14, 29, 90, 14, 46, lambda x, y, z: 'stripped_dark_oak_log[axis=z]' if x % 5 == 0 else 'birch_planks'); b.fill(74, 14, 34, 85, 14, 41, None)
    for x in range(73, 87):
        for z in (33, 42): b.set(x, 15, z, 'dark_oak_fence')
    for z in range(33, 43):
        for x in (73, 86): b.set(x, 15, z, 'dark_oak_fence')
    for x in (73, 86):
        for z in (33, 42): b.fill(x, 9, z, x, 19, z, 'stripped_dark_oak_log')
    # shelves along the walls, both floors, broken by doors and windows
    def along(y, cells, f):
        d = DIR[OPP[f]]
        for i, (x, z) in enumerate(cells):
            if any((x + d[0], y + k, z + d[2]) not in b.b or 'glass' in b.get(x + d[0], y + k, z + d[2])[0] for k in range(3)) or not clear(b, x, z, y): continue
            if i % 7 == 6: b.set(x, y, z, pick('barrel[facing=up]', 'smooth_quartz', 'lectern[facing=%s]' % f)); continue
            shelf(b, x, z, x, z, y, 3 if i % 7 not in (0, 5) else 2, f)
            if i % 7 in (0, 5): b.set(x, y + 2, z, pick(plant(), 'candle[candles=3]', 'lantern', 'bookshelf'))
    for y in (G, U): along(y, [(x, 30) for x in range(71, 90)], 'south'); along(y, [(x, 45) for x in range(71, 90)], 'north'); along(y, [(70, z) for z in range(30, 46)], 'east'); 
    # free standing stacks on the ground floor: two rows of three with offset gaps
    for x0, x1, z in ((74, 77, 33), (80, 84, 33), (72, 75, 36), (72, 75, 39), (76, 79, 42), (82, 85, 42)): shelf(b, x0, z, x1, z, G, 2, 'south', 'dark_oak_slab')
    for x, z in ((73, 33), (86, 33), (73, 42), (86, 42)): b.fill(x, 9, z, x, 19, z, 'stripped_dark_oak_log')
    for x0 in (78, 82):
        table(b, x0, 37, x0 + 2, 38, G, 'dark_oak', 'dark_oak_fence'); b.set(x0 + 1, 10, 37, 'lantern'); b.set(x0, 10, 38, pick('bookshelf', 'candle[candles=2]')); [b.set(x, 9, 36, 'oak_stairs[facing=north]') for x in (x0, x0 + 2)]; [b.set(x, 9, 39, 'oak_stairs[facing=south]') for x in (x0, x0 + 1)]
    rug(b, 77, 35, 85, 40, G, 'green', 'yellow')
    b.fill(87, 9, 34, 87, 9, 37, 'dark_oak_planks'); b.set(87, 10, 34, 'lantern'); b.set(87, 10, 36, 'bookshelf'); b.set(88, 9, 35, 'oak_stairs[facing=east]'); b.set(87, 9, 38, 'lectern[facing=west]')
    for z in (31, 43): b.set(89, 9, z, 'red_wool'); b.set(89, 9, z + 1, 'mangrove_stairs[facing=east]')
    b.set(89, 9, 40, 'mangrove_stairs[facing=east]')
    # gallery
    for z in (31, 34, 40, 43): b.set(89, 15, z, 'mangrove_stairs[facing=east]')
    b.set(89, 15, 37, 'dark_oak_planks'); b.set(89, 16, 37, 'lantern'); shelf(b, 71, 34, 71, 35, U, 2, 'east', 'dark_oak_slab') ; shelf(b, 71, 40, 71, 42, U, 2, 'east', 'dark_oak_slab')
    b.set(76, 15, 43, 'barrel[facing=up]'); b.set(82, 15, 43, 'lectern[facing=south]'); b.set(84, 15, 32, 'chest[facing=south]'); b.set(75, 15, 32, 'lectern[facing=north]'); b.set(88, 15, 45, None)
    for x in (71, 88):
        for z in (32, 38, 44): lamp(b, x, 13, z); lamp(b, x, 19, z)
    for x in (76, 83): lamp(b, x, 13, 31); lamp(b, x, 13, 44); lamp(b, x, 19, 31); lamp(b, x, 19, 44)
    # dome opening, glass comes with the terrace
    b.fill(76, 20, 35, 83, 20, 40, 'glass'); b.walls(75, 20, 34, 84, 20, 41, 'stripped_dark_oak_log[axis=x]')

def art(b):
    skin(b, 69, 48, 90, 62, G, 'white_concrete', 'white_concrete', 'light_gray_concrete', 'stripped_birch_log[axis=x]')
    floor(b, 70, 49, 89, 61, G, lambda x, y, z: pick(*DYES) + '_concrete' if R.random() < .07 else pick('white_terracotta', 'white_terracotta', 'birch_planks') if (x + z) % 3 else 'birch_planks')
    # colour wall: every dye as powder below and concrete above
    for i, x in enumerate(range(70, 78)): b.set(x, 9, 49, DYES[i] + '_concrete_powder') if x > 71 else None; b.set(x, 10, 49, DYES[i] + '_concrete') if x > 71 else None; b.set(x, 12, 49, 'birch_slab') if x > 71 else None; b.set(x, 13, 49, pick('flower_pot', DYES[i] + '_candle[candles=3]')) if x > 71 else None
    b.set(79, 9, 49, 'barrel[facing=up]'); b.set(80, 9, 49, 'barrel[facing=up]'); b.set(79, 10, 49, 'white_concrete'); b.set(82, 9, 49, 'blast_furnace[facing=south,lit=true]'); b.set(82, 10, 49, 'bricks'); b.set(82, 11, 49, 'bricks'); b.set(82, 12, 49, 'brick_wall'); b.set(83, 9, 49, 'terracotta'); b.set(84, 9, 49, 'decorated_pot')
    # big tables, crawl room below
    for x0, z0 in ((73, 53), (81, 53), (74, 58)):
        table(b, x0, z0, x0 + 3, z0 + 1, G, 'birch', 'birch_fence')
        for i, s in enumerate(R.sample(['red_candle[candles=3]', 'potted_orange_tulip', 'light_blue_concrete_powder', 'blue_candle[candles=2]', 'yellow_concrete', 'flower_pot', 'magenta_candle[candles=4]', 'white_carpet'], 5)): b.set(x0 + i % 4, 10, z0 + (i * 3) % 2, s)
        for i in (0, 2, 3): b.set(x0 + i, 9, z0 - 1, 'birch_stairs[facing=north]')
        for i in (0, 1, 3): b.set(x0 + i, 9, z0 + 2, 'birch_stairs[facing=south]')
    # easels in a half circle round the still life
    for x, z, s in ((82, 58, 'white_wool'), (82, 60, 'light_blue_glazed_terracotta[facing=east]'), (84, 57, 'yellow_glazed_terracotta[facing=south]'), (88, 57, 'white_wool'), (89, 59, 'magenta_glazed_terracotta[facing=west]'), (71, 57, 'orange_glazed_terracotta[facing=east]'), (71, 60, 'white_wool')): b.set(x, 9, z, 'birch_fence'); b.set(x, 10, z, s)
    stack(b, 86, 9, 59, 'smooth_quartz', 'pumpkin'); b.set(86, 9, 60, 'smooth_quartz'); b.set(86, 10, 60, 'decorated_pot'); b.set(85, 9, 60, 'melon'); b.set(87, 9, 60, 'chiseled_quartz_block'); b.set(87, 10, 60, 'potted_red_tulip')
    for p, d in (((78, 56), 'red'), ((79, 60), 'yellow'), ((72, 51), 'light_blue'), ((86, 52), 'lime'), ((80, 51), 'magenta'), ((76, 61), 'orange'), ((88, 54), 'purple')): b.set(p[0], 9, p[1], d + '_carpet')
    b.set(89, 9, 49, None); b.set(89, 9, 54, 'red_concrete'); b.set(89, 9, 53, 'yellow_concrete'); b.set(89, 10, 53, 'blue_concrete'); b.set(89, 9, 52, 'white_concrete'); b.set(70, 9, 53, 'cauldron'); b.set(70, 9, 54, 'water_cauldron[level=3]'); b.set(70, 9, 55, 'white_concrete'); b.set(73, 9, 61, 'barrel[facing=up]'); b.set(72, 9, 61, 'red_concrete_powder'); b.set(82, 9, 61, 'white_wool')
    lamps(b, (73, 79, 85), (51, 55, 59), 13)

def museum(b):
    skin(b, 28, 53, 36, 62, G, 'cyan_terracotta', 'light_gray_terracotta', 'dark_oak_planks'); floor(b, 29, 54, 35, 61, G, checker('polished_andesite', 'calcite'))
    case = lambda x, z, s, base='dark_oak_planks': (b.set(x, 9, z, base), b.set(x, 10, z, s), b.set(x, 11, z, 'glass'))
    for x, z, s in ((29, 54, 'gold_block'), (35, 54, 'decorated_pot'), (29, 61, 'amethyst_block'), (35, 61, 'raw_copper_block'), (32, 58, 'skeleton_skull[rotation=8]')): case(x, z, s)
    for x, z, s in ((32, 61, 'decorated_pot'), (33, 61, None), (31, 61, None), (35, 59, 'lapis_block'), (29, 60, 'decorated_pot'), (34, 54, None), (33, 54, 'bone_block')): b.set(x, 9, z, 'smooth_quartz'); b.set(x, 10, z, s)
    b.set(32, 9, 57, 'red_carpet'); b.set(31, 9, 58, 'red_carpet'); b.set(33, 9, 58, 'red_carpet'); b.set(32, 9, 59, 'red_carpet')
    lamps(b, (30, 34), (56, 60), 13)

def hall(b):
    skin(b, 38, 53, 57, 62, G, 'warped_planks', 'white_terracotta', 'dark_oak_planks', 'stripped_dark_oak_log[axis=x]', 'ESW'); skin(b, 38, 53, 57, 62, U, 'white_terracotta', 'yellow_terracotta', 'stripped_dark_oak_log[axis=x]', 'dark_oak_planks', 'ESW')
    def fl(x, y, z):
        r = ((x - 47.5) ** 2 + (z - 58) ** 2) ** .5
        return 'yellow_terracotta' if 3.4 < r < 4.4 else 'red_terracotta' if r < 1.2 else ('calcite' if (x + z) % 2 else 'cyan_terracotta')
    floor(b, 38, 53, 57, 63, G, fl); floor(b, 46, 52, 49, 52, G, fl)
    b.fill(46, 9, 57, 49, 9, 59, 'smooth_quartz_slab')           # plinth of the dinosaur
    for x, z in ((41, 61), (54, 61)): b.set(x, 9, z, 'smooth_quartz'); b.set(x, 10, z, 'flowering_azalea')
    b.fill(39, 9, 57, 39, 9, 59, 'dark_oak_stairs[facing=west]'); b.set(39, 9, 60, 'barrel[facing=up]'); b.set(39, 10, 60, plant()); b.fill(39, 9, 56, 39, 9, 56, None)
    for x, z in ((43, 61), (52, 61)): b.set(x, 9, z, 'oak_stairs[facing=south]'); b.set(x - 1 if x < 47 else x + 1, 9, z, 'oak_stairs[facing=south]')
    b.set(56, 9, 61, 'bookshelf'); b.set(56, 10, 61, 'bell[attachment=floor]'); b.set(39, 9, 61, 'bookshelf'); b.set(39, 10, 61, 'potted_fern')
    # under the flights
    for x, s in ((39, 'barrel[facing=up]'), (40, 'chest[facing=south]'), (41, 'composter'), (54, 'yellow_concrete'), (55, 'red_concrete'), (56, 'barrel[facing=up]')): b.set(x, 9, 53, s)
    for x in range(38, 40): b.set(x, 15, 56, 'dark_oak_fence'); b.set(x, 14, 56, 'stripped_dark_oak_log[axis=x]')
    for x in range(56, 58): b.set(x, 15, 56, 'dark_oak_fence'); b.set(x, 14, 56, 'stripped_dark_oak_log[axis=x]')
    for x in (40, 55): b.set(x, 9, 56, 'red_wall_banner[facing=south]') if False else None
    for x in (41, 54): b.fill(x, 17, 59, x, 19, 59, 'chain'); b.set(x, 16, 59, 'ochre_froglight'); [b.set(x + DIR[f][0], 16, 59 + DIR[f][2], 'lantern[hanging=false]') if False else b.set(x + DIR[f][0], 16, 59 + DIR[f][2], 'birch_trapdoor[facing=%s,open=true]' % f) for f in HOR]
    for y, c in ((17, 'red'), (17, 'yellow')): b.set(56 if c == 'red' else 39, y, 58, '%s_wall_banner[facing=%s]' % (c, 'west' if c == 'red' else 'east'))
    for x in (41, 47, 54): lamp(b, x, 13, 52)
    for x in (44, 51): b.fill(x, 18, 59, x, 19, 59, 'chain'); b.set(x, 17, 59, 'light[level=14]')
    for x in (43, 48, 53): b.set(x, 14, 58, 'light[level=12]')
    for x in (42, 53): b.set(x, 10, 62, None)

def office(b):
    """The seekers wait here. Closed with full cubes on every side."""
    skin(b, 59, 53, 67, 62, G, 'mangrove_planks', 'yellow_terracotta', 'stripped_dark_oak_log[axis=x]', 'stripped_oak_log[axis=x]', 'NES')
    b.fill(58, 9, 53, 58, 13, 62, lambda x, y, z: 'mangrove_planks' if y < 12 else 'yellow_terracotta'); floor(b, 59, 53, 67, 62, G, 'dark_oak_planks')
    # double doors, each wing slides into the wall
    for z in range(56, 60): b.fill(58, 9, z, 58, 12, z, 'stripped_mangrove_log' if z in (56, 59) else 'mangrove_planks'); b.set(58, 11, z, 'yellow_concrete' if z in (57, 58) else 'stripped_mangrove_log')
    b.fill(57, 9, 56, 57, 12, 59, None); b.fill(57, 13, 55, 57, 13, 60, 'stripped_oak_log[axis=z]'); b.fill(57, 9, 55, 57, 12, 55, 'stripped_oak_log'); b.fill(57, 9, 60, 57, 12, 60, 'stripped_oak_log')
    rug(b, 60, 56, 63, 59, G, 'red', 'yellow')
    b.fill(65, 9, 56, 65, 9, 59, 'spruce_slab[type=top]'); b.set(65, 9, 56, 'spruce_planks'); b.set(65, 9, 59, 'spruce_planks'); b.set(65, 10, 56, 'lantern'); b.set(65, 10, 58, 'bell[attachment=floor]'); b.set(66, 9, 57, 'red_nether_brick_stairs[facing=east]')
    shelf(b, 61, 54, 64, 54, G, 3, 'south'); shelf(b, 60, 61, 63, 61, G, 2, 'north', 'dark_oak_slab'); b.set(66, 9, 54, 'barrel[facing=up]'); b.set(66, 9, 61, 'chest[facing=west]'); b.set(66, 10, 54, 'potted_cactus'); b.set(65, 9, 61, 'red_wool'); b.set(59, 9, 54, 'potted_fern') ; b.set(59, 9, 61, 'cake')
    lamps(b, (61, 65), (56, 59), 13)

def cafeteria(b):
    skin(b, 5, 34, 26, 51, G, 'orange_terracotta', 'white_terracotta', 'terracotta', 'stripped_birch_log[axis=x]', pil='stripped_birch_log'); floor(b, 6, 35, 25, 50, G, checker('white_concrete', 'light_gray_terracotta'))
    for x0 in (9, 14, 19):
        for z0 in (37, 42, 47):
            if (x0, z0) == (19, 37): continue
            w = pick('birch', 'oak'); table(b, x0, z0, x0 + 2, z0 + 1, G, w, w + '_fence')
            [b.set(x0 + i, 9, z0 - 1, 'birch_stairs[facing=north]') for i in range(3) if R.random() < .75]; [b.set(x0 + i, 9, z0 + 2, 'birch_stairs[facing=south]') for i in range(3) if R.random() < .75]
            for i in range(3): 
                if R.random() < .5: b.set(x0 + i, 10, z0 + R.randrange(2), pick('cake', 'cake[bites=2]', 'melon', 'candle[candles=2]', 'flower_pot', 'pumpkin', 'red_carpet'))
    # a tray trolley, vending machines, bins
    for z in (41, 42): stack(b, 25, 9, z, 'red_concrete' if z == 41 else 'light_blue_concrete', 'glass', 'red_concrete' if z == 41 else 'light_blue_concrete')
    b.set(25, 10, 41, 'melon'); b.set(25, 10, 42, 'cake'); b.set(25, 9, 44, 'composter'); b.set(25, 9, 45, 'composter'); b.set(25, 9, 46, 'barrel[facing=up]'); b.set(19, 9, 37, 'potted_bamboo'); b.set(20, 9, 38, 'yellow_carpet')
    b.set(6, 9, 35, None); b.set(12, 9, 35, 'melon'); b.set(13, 9, 35, 'pumpkin'); b.set(14, 9, 35, 'hay_block'); b.set(14, 10, 35, 'pumpkin'); b.set(23, 9, 35, 'barrel[facing=up]'); b.set(22, 9, 35, 'barrel[facing=south]'); b.set(22, 10, 35, 'cake')
    for z in (40, 45): b.set(6, 9, z, 'smooth_quartz'); b.set(6, 10, z, plant()); b.set(6, 9, z + 1, 'birch_stairs[facing=west]')
    # serving hatch into the kitchen
    b.fill(12, 10, 51, 18, 11, 52, None); b.fill(12, 9, 51, 18, 9, 51, 'smooth_quartz'); b.fill(12, 12, 51, 18, 12, 52, 'stripped_birch_log[axis=x]')
    for x, s in ((12, 'cake'), (14, 'cake[bites=1]'), (15, 'cake'), (17, 'melon'), (18, 'potted_dandelion')): b.set(x, 10, 51, s)
    lamps(b, (8, 15, 22), (37, 42, 47), 13, 'light[level=15]')

def kitchen(b):
    skin(b, 5, 53, 26, 62, G, 'light_blue_terracotta', 'white_concrete', 'polished_andesite', 'stripped_birch_log[axis=x]', 'ESW'); floor(b, 5, 53, 26, 62, G, checker('polished_diorite', 'light_gray_concrete'))
    # range island
    for i, s in enumerate(('smoker[facing=south,lit=true]', 'furnace[facing=south]', 'furnace[facing=south,lit=true]', 'smoker[facing=south]', 'smooth_quartz')): b.set(13 + i, 9, 57, s)
    for i, s in enumerate(('smooth_quartz', 'water_cauldron[level=3]', 'smooth_quartz', 'barrel[facing=north]', 'smooth_quartz')): b.set(13 + i, 9, 56, s)
    b.set(13, 10, 56, 'potted_fern'); b.set(15, 10, 56, 'cake'); b.set(17, 10, 57, 'candle[candles=4]'); b.set(17, 10, 56, 'melon')
    b.fill(13, 13, 56, 17, 13, 57, 'iron_block'); b.fill(13, 12, 57, 17, 12, 57, 'iron_trapdoor[half=top]')
    # counters by the windows, shelves
    for x in range(12, 26):
        if x < 23: b.set(x, 9, 61, pick('smooth_quartz', 'smooth_quartz', 'barrel[facing=north]', 'water_cauldron[level=1]'))
    for x, s in ((13, 'cake'), (16, 'potted_oxeye_daisy'), (18, 'pumpkin'), (21, 'melon')): b.set(x, 9, 61, 'smooth_quartz'); b.set(x, 10, 61, s)
    for x, s in ((23, 'barrel[facing=up]'), (24, 'barrel[facing=up]'), (25, 'barrel[facing=west]')): b.set(x, 9, 61, s)
    b.set(24, 10, 61, 'barrel[facing=up]'); b.set(25, 9, 60, 'hay_block'); b.set(6, 9, 61, 'melon'); b.set(6, 9, 60, 'melon'); b.set(6, 10, 61, 'melon'); b.set(6, 9, 58, 'pumpkin'); b.set(6, 9, 57, 'pumpkin'); b.set(6, 9, 56, 'composter'); b.set(6, 9, 55, 'cauldron')
    for z in (54, 55): b.set(25, 9, z, 'iron_block'); b.set(25, 10, z, 'iron_block')
    b.set(24, 9, 54, 'white_concrete'); b.set(24, 10, 54, 'white_concrete'); b.set(21, 9, 57, 'oak_planks'); b.set(21, 10, 57, 'cake'); b.set(21, 9, 56, 'crafting_table'); b.set(9, 9, 57, 'crafting_table'); b.set(9, 9, 56, 'oak_planks'); b.set(9, 10, 56, 'pumpkin')
    lamps(b, (8, 15, 22), (54, 59), 13)
# upper floor
def maths(b):
    skin(b, 5, 34, 26, 42, U, 'cyan_concrete', 'white_terracotta', 'birch_planks', 'stripped_birch_log[axis=x]', pil='stripped_birch_log'); floor(b, 6, 35, 25, 41, U, checker('birch_planks', 'stripped_birch_log[axis=x]', 2))
    for x in (13, 15, 17, 19, 21):
        for z in (37, 40): desk(b, x, z, U, 'north', 'birch', 'birch', pick(None, None, 'white_carpet', 'candle', DYES[x % 8] + '_concrete')) if (x, z) != (19, 40) else None
    b.set(19, 15, 40, 'birch_stairs[facing=east]')
    # number towers one to six in the bay by the window
    for i, (x, z) in enumerate(((6, 35), (7, 37), (6, 39), (8, 39), (7, 41), (6, 41))):
        for k in range((1, 2, 3, 4, 2, 1)[i]): b.set(x, 15 + k, z, DYES[(i + k) % 8] + '_concrete')
    b.set(10, 15, 36, 'lime_concrete'); b.set(11, 15, 41, 'red_concrete'); b.set(12, 15, 41, 'yellow_concrete'); b.set(11, 16, 41, 'blue_concrete')
    b.set(24, 15, 35, 'birch_planks'); b.set(25, 15, 35, 'bookshelf'); b.set(25, 16, 35, 'potted_cactus'); b.set(25, 15, 41, 'chest[facing=west]'); b.set(24, 15, 41, 'barrel[facing=up]'); b.set(24, 16, 41, 'orange_concrete')
    lamps(b, (9, 15, 21), (38,), 19)
def geography(b):
    skin(b, 5, 44, 26, 52, U, 'lime_concrete', 'smooth_sandstone', 'spruce_planks', 'stripped_spruce_log[axis=x]', pil='stripped_spruce_log'); floor(b, 6, 45, 25, 51, U, lambda x, y, z: 'oak_planks' if x % 3 else 'stripped_oak_log[axis=z]')
    # world map: a mosaic across the south wall
    art = ['BBGGBBBBGGGGBB', 'BGGGBBGBGGGGGB', 'BBGYBBGYYGGBBB', 'BBBGBBBYBBBGYB']; mosaic(b, art, {'B': 'light_blue_concrete', 'G': 'lime_concrete', 'Y': 'yellow_concrete'}, 12, 19, 52)
    for x in (13, 15, 17, 19, 21):
        for z in (46, 48): desk(b, x, z, U, 'south', 'acacia', 'acacia', pick(None, None, 'potted_cactus', 'white_carpet', 'moss_carpet')) if z == 46 or x != 17 else None
    # soil samples: the crust of the world on a shelf
    for i, s in enumerate(('grass_block', 'sand', 'snow_block', 'red_sand', 'moss_block', 'mycelium', 'packed_ice')): b.set(12 + i, 15, 44, s) if not (12 + i in (8, 9, 10)) else None
    for i, s in enumerate(('netherrack', 'end_stone', 'gravel', 'mud', 'podzol')): b.set(20 + i, 15, 44, s)
    b.set(13, 16, 44, 'dead_bush'); b.set(12, 16, 44, 'dandelion'); b.set(25, 15, 45, 'barrel[facing=up]'); b.set(25, 15, 51, 'barrel[facing=up]'); b.set(24, 15, 51, 'barrel[facing=north]'); b.set(25, 16, 51, 'potted_dead_bush'); b.set(6, 15, 45, 'cartography_table'); b.set(6, 15, 51, 'chest[facing=north]')
    b.fill(6, 15, 47, 7, 15, 49, 'spruce_slab'); lamps(b, (9, 15, 21), (47, 50), 19)
def detention(b):
    skin(b, 5, 54, 26, 62, U, 'orange_concrete', 'white_terracotta', 'spruce_planks', 'stripped_oak_log[axis=x]', pil='stripped_oak_log'); floor(b, 6, 55, 25, 61, U, checker('birch_planks', 'oak_planks', 1))
    for x in range(12, 24, 2):
        for z in (57, 60): desk(b, x, z, U, 'north', 'dark_oak', 'spruce', pick(None, 'white_carpet', 'white_carpet', 'candle')) if z == 57 or x != 16 else None
    b.set(16, 15, 60, 'white_wool'); b.set(6, 15, 55, 'dark_oak_planks'); b.set(6, 15, 56, 'dark_oak_planks'); b.set(6, 16, 55, 'bell[attachment=floor]'); b.set(6, 16, 56, 'bookshelf'); b.set(7, 15, 57, None); b.set(6, 15, 60, 'oak_planks'); b.set(6, 16, 60, 'potted_dead_bush'); b.set(6, 15, 61, 'barrel[facing=up]'); b.set(25, 15, 61, 'composter'); b.set(25, 15, 55, 'bookshelf'); b.set(25, 16, 55, 'bookshelf')
    for p in ((10, 58), (19, 59), (24, 58), (14, 61)): b.set(p[0], 15, p[1], 'white_carpet') if (p[0], 15, p[1]) not in b.b else None
    lamps(b, (9, 15, 21), (58,), 19)
def lost(b):
    skin(b, 28, 53, 36, 62, U, 'purple_concrete', 'pink_terracotta', 'dark_oak_planks', 'stripped_spruce_log[axis=x]', 'NEW'); floor(b, 29, 53, 35, 59, U, 'oak_planks')
    for x, s in ((33, 'red_shulker_box'), (34, 'light_blue_shulker_box'), (35, 'yellow_shulker_box')): b.set(x, 15, 54, s); b.set(x, 16, 54, pick('white_shulker_box', 'lime_shulker_box', 'purple_shulker_box', 'red_wool'))
    b.set(35, 15, 55, 'chest[facing=west]'); b.set(35, 15, 56, 'orange_wool'); b.set(35, 16, 56, 'orange_carpet'); b.set(35, 15, 57, 'barrel[facing=up]'); b.set(35, 15, 58, 'lime_shulker_box'); b.set(35, 15, 59, 'white_wool')
    table(b, 32, 56, 33, 57, U, 'oak', 'oak_fence'); b.set(32, 16, 56, 'light_blue_wool'); b.set(33, 16, 57, 'creeper_head'); b.set(29, 15, 54, None); b.set(28, 15, 61, None); b.fill(31, 15, 59, 34, 15, 59, 'spruce_planks') if False else None
    b.set(31, 15, 59, 'yellow_wool'); b.set(33, 15, 59, 'purple_wool'); b.set(34, 15, 61, 'chest[facing=west]') if False else None
    b.fill(35, 15, 60, 36, 19, 62, 'spruce_planks'); lamps(b, (30, 34), (55, 58), 19)
def computers(b):
    skin(b, 59, 53, 67, 62, U, 'light_gray_concrete', 'cyan_terracotta', 'gray_concrete', 'gray_concrete', 'NEW'); floor(b, 60, 54, 66, 59, U, checker('gray_concrete', 'light_gray_concrete')); b.fill(59, 15, 60, 60, 19, 62, 'light_gray_concrete')
    for z in (54, 56, 58): b.set(60, 15, z, 'smooth_stone_slab[type=top]'); b.set(60, 16, z, pick('redstone_lamp[lit=true]', 'observer[facing=east]')); b.set(61, 15, z, 'warped_stairs[facing=east]')
    b.set(60, 15, 55, 'smooth_stone_slab[type=top]'); b.set(60, 15, 57, 'smooth_stone_slab[type=top]'); b.set(60, 16, 55, 'potted_cactus')
    for x in (63, 64): b.set(x, 15, 56, 'smooth_stone_slab[type=top]'); b.set(x, 16, 56, 'observer[facing=south]' if x == 63 else 'redstone_lamp[lit=true]'); b.set(x, 15, 57, 'warped_stairs[facing=south]')
    for x, s in ((66, 'dispenser[facing=south]'), (65, 'dropper[facing=south]')): b.set(x, 15, 54, s); b.set(x, 16, 54, 'observer[facing=south]' if x == 66 else 'crafter')
    b.set(66, 17, 54, 'redstone_lamp[lit=true]'); b.set(66, 15, 59, None); lamps(b, (62, 65), (55, 58), 19, 'ochre_froglight')
def chemistry(b):
    skin(b, 69, 5, 90, 23, U, 'light_blue_concrete', 'white_concrete', 'gray_concrete', 'smooth_quartz'); floor(b, 70, 6, 89, 22, U, checker('white_concrete', 'light_gray_concrete', 1))
    # periodic table on the south wall
    art = ['R                L', 'RO           YGCBL', 'ROMMMMMMMMMMPPYGCBL', 'ROMMMMMMMMMMPPPYGBL']; mosaic(b, [a[:18] for a in art], {'R': 'red_concrete', 'O': 'orange_concrete', 'M': 'yellow_concrete', 'P': 'lime_concrete', 'Y': 'light_blue_concrete', 'G': 'cyan_concrete', 'C': 'blue_concrete', 'B': 'purple_concrete', 'L': 'magenta_concrete'}, 71, 19, 23)
    for l in (78, 79, 80, 81): b.fill(l, 15, 23, l, 17, 23, None)
    for x0 in (72, 79, 85):
        for z0 in (8, 12, 17):
            w = 3 if x0 != 85 else 2; b.fill(x0, 15, z0, x0 + w, 15, z0, 'smooth_quartz'); b.fill(x0 + 1, 15, z0, x0 + w - 1, 15, z0, 'smooth_quartz_slab[type=top]')
            for i in range(w + 1):
                r = R.random()
                if r < .6: b.set(x0 + i, 16, z0, pick('brewing_stand', 'brewing_stand', 'candle[candles=1,lit=true]', 'lime_candle[candles=2]', 'purple_candle[candles=3]', 'glass', 'flower_pot', 'lime_stained_glass', 'magenta_stained_glass'))
            for i in range(0, w + 1, 2): b.set(x0 + i, 15, z0 + 1, 'polished_andesite_stairs[facing=south]')
    for x, y, z in FLASKS: b.set(int(x), y, int(z), None)
    b.set(76, 15, 15, 'cauldron'); b.set(83, 15, 10, 'water_cauldron[level=3]')
    # reagent shelf along the north
    for x in (75, 76, 81, 82, 87, 88): b.set(x, 15, 6, 'barrel[facing=south]'); b.set(x, 16, 6, pick('lime', 'magenta', 'yellow', 'light_blue', 'orange') + '_stained_glass')
    for z in (7, 9, 20, 21): b.set(89, 15, z, pick('lime_concrete', 'yellow_concrete', 'barrel[facing=west]')); b.set(89, 16, z, pick('glass', 'brewing_stand'))
    b.set(70, 15, 6, 'slime_block'); b.set(71, 15, 6, 'slime_block'); b.set(70, 16, 6, 'slime_block'); b.set(70, 15, 13, 'red_concrete'); b.set(70, 15, 14, 'yellow_concrete'); b.set(70, 16, 14, 'black_concrete'); b.set(70, 15, 16, 'water_cauldron[level=3]')
    lamps(b, (73, 79, 86), (8, 14, 20), 19, 'pearlescent_froglight') ; lamps(b, (76, 83), (11, 17), 19, 'lantern[hanging=true]')
def biology(b):
    skin(b, 69, 48, 90, 62, U, 'moss_block', 'white_terracotta', 'mangrove_planks', 'stripped_mangrove_log[axis=x]'); floor(b, 70, 49, 89, 61, U, checker('mangrove_planks', 'packed_mud', 2))
    # aquarium
    b.fill(78, 15, 54, 82, 15, 56, 'dark_prismarine'); b.fill(78, 16, 54, 82, 17, 56, 'glass'); b.fill(79, 16, 55, 81, 16, 55, 'water'); b.fill(78, 18, 54, 82, 18, 56, 'dark_prismarine_slab'); b.fill(79, 15, 55, 81, 15, 55, 'sea_lantern')
    for x, s in ((79, 'brain_coral[waterlogged=true]'), (80, 'seagrass'), (81, 'horn_coral[waterlogged=true]')): b.set(x, 16, 55, s)
    # terrariums
    for x0, z0, s in ((72, 52, ('moss_block', 'azalea')), (85, 52, ('sand', 'cactus')), (72, 58, ('podzol', 'fern')), (86, 58, ('mud', 'mangrove_propagule'))):
        for i in (0, 1): b.set(x0 + i, 15, z0, 'mangrove_planks'); b.set(x0 + i, 16, z0, s[0]); b.set(x0 + i, 17, z0, s[1])
    for x, z in ((75, 53), (75, 58), (84, 58)): desk(b, x, z, U, 'north', 'mangrove', 'mangrove', None); desk(b, x + 1, z, U, 'north', 'mangrove', 'mangrove', pick('potted_red_mushroom', 'candle', 'bone_block'))
    for x, s in ((71, 'bone_block'), (72, 'skeleton_skull[rotation=8]'), (75, 'potted_brown_mushroom'), (76, 'honeycomb_block'), (81, 'potted_crimson_fungus'), (82, 'wither_skeleton_skull[rotation=9]'), (84, 'potted_bamboo')): b.set(x, 15, 49, 'mangrove_planks'); b.set(x, 16, 49, s)
    b.set(89, 15, 50, 'bee_nest[facing=west]'); b.set(89, 15, 52, 'hay_block'); b.set(89, 15, 56, 'pumpkin'); b.set(89, 15, 57, 'melon'); b.set(70, 15, 53, 'moss_block'); b.set(70, 16, 53, 'flowering_azalea'); b.set(70, 15, 60, 'red_mushroom_block'); b.set(70, 15, 61, 'mushroom_stem'); b.set(70, 16, 61, 'red_mushroom_block'); b.set(76, 15, 61, 'azalea_leaves[persistent=true]'); b.set(81, 15, 61, 'azalea_leaves[persistent=true]'); b.set(81, 16, 61, 'flowering_azalea_leaves[persistent=true]')
    lamps(b, (72, 80, 87), (51, 58), 19); lamps(b, (76, 84), (55, 60), 19)

# attic, tower, terrace
def attic(b):
    floor(b, 28, 53, 67, 62, A, lambda x, y, z: pick('birch_planks', 'birch_planks', 'oak_planks')); 
    for x in range(30, 34): b.set(x, 21, 59, 'spruce_fence')
    b.fill(30, 20, 60, 34, 20, 62, None); b.fill(61, 20, 60, 65, 20, 62, None); b.fill(34, 20, 60, 34, 20, 62, 'spruce_stairs[facing=east]'); b.fill(61, 20, 60, 61, 20, 62, 'spruce_stairs[facing=west]')
    for x in range(62, 66): b.set(x, 21, 59, 'spruce_fence')
    b.set(29, 21, 60, 'spruce_fence'); b.set(29, 21, 61, 'spruce_fence'); b.set(66, 21, 59, 'spruce_fence')
    junk = ['chest[facing=south]', 'barrel[facing=up]', 'oak_planks', 'spruce_planks', 'white_wool', 'hay_block', 'bookshelf', 'decorated_pot', 'barrel[facing=south]', 'note_block', 'jack_o_lantern[facing=south]', 'red_wool', 'loom', 'crafting_table']
    for x, z, h in ((29, 54, 2), (30, 54, 1), (33, 54, 2), (34, 54, 1), (36, 57, 1), (37, 57, 2), (37, 56, 1), (40, 54, 2), (41, 54, 1), (42, 54, 1), (40, 60, 1), (41, 60, 2), (39, 61, 1), (42, 61, 1), (53, 54, 1), (54, 54, 2), (55, 54, 1), (54, 60, 2), (55, 60, 1), (55, 61, 1), (58, 56, 1), (58, 57, 2), (60, 54, 2), (61, 54, 1), (64, 54, 2), (65, 54, 1), (66, 54, 1), (47, 54, 1), (48, 54, 2), (28, 57, 1), (28, 58, 1)):
        for k in range(h): b.set(x, 21 + k, z, pick(*junk))
    b.set(56, 21, 58, 'red_bed[facing=east]') if False else None
    for x in (31, 38, 43, 52, 59, 65): b.set(x, 26, 57, 'chain'); b.set(x, 25, 57, 'lantern[hanging=true]')
    for x, z in ((46, 58), (49, 61)): b.set(x, 21, z, 'barrel[facing=up]')
    b.set(45, 21, 57, 'copper_block'); b.set(50, 21, 57, 'waxed_exposed_copper'); b.set(50, 21, 62, 'chest[facing=north]')
def terrace(b):
    PX0, PX1, PZ0, PZ1 = 69, 91, 28, 63
    floor(b, 69, 29, 90, 62, A, lambda x, y, z: pick('smooth_sandstone', 'smooth_sandstone', 'cut_sandstone') if (x % 4 and z % 4) else 'terracotta')
    b.fill(76, 20, 35, 83, 20, 40, 'glass'); b.fill(91, 21, 24, 91, 22, 63, 'bricks'); b.fill(68, 21, 63, 91, 22, 63, 'bricks'); b.fill(91, 23, 24, 91, 23, 63, 'smooth_sandstone_slab'); b.fill(69, 23, 63, 91, 23, 63, 'smooth_sandstone_slab')
    # stair hut
    b.fill(78, 21, 24, 91, 24, 28, 'bricks'); b.fill(82, 21, 25, 90, 24, 27, None); b.fill(77, 21, 24, 81, 24, 28, 'bricks'); b.fill(77, 25, 23, 92, 25, 29, 'dark_prismarine_slab'); gap(b, 88, 28, 90, 28, A, trim='stripped_spruce_log'); b.fill(68, 21, 24, 76, 24, 28, 'bricks'); lamp(b, 89, 24, 26)
    b.fill(68, 21, 28, 68, 25, 51, 'bricks')
    # dome of the library: a glass hood on a timber ring
    b.walls(75, 21, 34, 84, 21, 41, 'stripped_dark_oak_log[axis=x]'); b.walls(76, 22, 35, 83, 22, 40, 'glass'); b.fill(77, 23, 36, 82, 23, 39, 'glass'); b.fill(76, 21, 35, 83, 21, 40, None)
    # roof garden
    for x0, z0, x1, z1 in ((70, 30, 73, 31), (70, 44, 71, 48), (76, 45, 80, 46), (86, 33, 87, 38), (84, 45, 88, 46)):
        b.walls(x0, 21, z0, x1, 21, z1, 'spruce_planks')
        b.fill(x0, 21, z0, x1, 21, z1, lambda x, y, z: pick('moss_block', 'podzol', 'spruce_planks', 'grass_block'))
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1): b.set(x, 22, z, pick('fern', 'azalea', 'orange_tulip', 'pumpkin', 'oxeye_daisy', 'dead_bush', 'cornflower', 'poppy', 'flowering_azalea', 'short_grass')) if b.get(x, 21, z)[0] in ('minecraft:moss_block', 'minecraft:grass_block', 'minecraft:podzol') else None
    for x, z in ((75, 31), (77, 31), (80, 31)): b.set(x, 21, z, 'beehive[facing=south]'); 
    b.set(78, 21, 31, 'barrel[facing=up]'); b.set(81, 21, 31, 'hay_block')
    # glass house
    X0, X1, Z0, Z1 = 78, 88, 50, 58
    b.walls(X0, 21, Z0, X1, 21, Z1, 'mud_bricks'); b.walls(X0, 22, Z0, X1, 24, Z1, 'glass'); b.fill(X0, 25, Z0, X1, 25, Z1, 'glass'); [b.fill(x, 21, z, x, 25, z, 'stripped_birch_log') for x in (X0, 83, X1) for z in (Z0, 54, Z1) if (x, z) != (83, 54)]; b.fill(X0, 25, 54, X1, 25, 54, 'stripped_birch_log[axis=x]')
    gap(b, X0, 52, X0, 53, A, trim='stripped_birch_log'); gap(b, 84, Z1, 86, Z1, A, trim='stripped_birch_log')
    for x in (80, 81, 82, 85, 86): b.set(x, 21, 51, 'birch_slab[type=top]'); b.set(x, 22, 51, plant())
    for x in (80, 82, 84): b.set(x, 21, 55, 'birch_planks'); b.set(x, 22, 55, plant()); b.set(x + 1, 21, 55, 'composter[level=5]' if x == 82 else 'melon'); 
    b.set(87, 21, 52, 'moss_block'); b.set(87, 22, 52, 'flowering_azalea'); b.set(87, 21, 53, 'melon'); b.set(87, 21, 54, 'pumpkin'); b.set(79, 21, 57, 'moss_block'); b.set(79, 22, 57, 'azalea'); b.set(83, 24, 54, 'lantern[hanging=true]'); b.set(79, 24, 54, 'lantern[hanging=true]'); b.set(87, 24, 54, 'lantern[hanging=true]')
    for z in range(30, 50):
        n = (0, 3, 2, 1, 0, 0, 2, 4, 3, 1)[z % 10]
        for k in range(n): b.set(69, 21 + k, z, pick('azalea_leaves[persistent=true]', 'azalea_leaves[persistent=true]', 'flowering_azalea_leaves[persistent=true]'))
    for z, s in ((29, 'barrel[facing=up]'), (34, 'oak_stairs[facing=west]'), (35, 'oak_stairs[facing=west]'), (44, 'composter')): b.set(69, 21, z, s)
    # water tank on legs, laundry of gym shirts, benches, crates
    for x in (71, 74):
        for z in (51, 54): b.fill(x, 21, z, x, 23, z, 'stripped_spruce_log')
    b.fill(71, 24, 51, 74, 27, 54, lambda x, y, z: 'waxed_oxidized_cut_copper' if y == 25 else 'spruce_planks'); b.fill(70, 28, 50, 75, 28, 55, 'spruce_slab'); b.set(72, 21, 52, 'barrel[facing=up]'); b.set(73, 21, 53, 'cauldron')
    for z in (57, 61): b.fill(75, 21, z, 75, 23, z, 'spruce_fence')
    b.fill(75, 23, 58, 75, 23, 60, 'chain[axis=z]'); b.set(75, 22, 58, 'white_wall_banner[facing=west]') if False else None
    for x, z, s in ((70, 60, 'oak_planks'), (70, 61, 'oak_planks'), (71, 61, 'white_wool'), (89, 60, 'oak_planks'), (89, 61, 'barrel[facing=up]'), (88, 61, 'oak_planks'), (80, 61, 'oak_stairs[facing=south]'), (81, 61, 'oak_stairs[facing=south]'), (73, 38, 'oak_stairs[facing=east]'), (73, 37, 'oak_stairs[facing=east]'), (89, 42, 'potted_bamboo'), (89, 48, 'oak_stairs[facing=east]'), (89, 31, 'smooth_quartz'), (70, 36, 'barrel[facing=up]'), (70, 40, 'hay_block'), (70, 41, 'hay_block')): b.set(x, 21, z, s)
    b.set(70, 22, 61, 'red_wool'); b.set(89, 22, 61, 'potted_cactus'); b.set(70, 22, 36, 'lantern'); b.set(89, 22, 31, 'lantern')

# cellar
def cellar_rooms(b):
    # boiler room: two big copper boilers with pipes
    for z0 in (37, 43):
        b.fill(7, 3, z0, 11, 5, z0 + 3, lambda x, y, z: 'waxed_cut_copper' if y == 4 else 'waxed_exposed_copper'); b.set(12, 3, z0 + 1, 'blast_furnace[facing=east,lit=true]'); b.set(12, 3, z0 + 2, 'blast_furnace[facing=east,lit=true]'); b.fill(8, 6, z0 + 1, 8, 7, z0 + 1, 'waxed_copper_block')
        b.fill(12, 6, z0 + 1, 25, 6, z0 + 1, 'waxed_weathered_copper') ; b.fill(12, 7, z0 + 1, 25, 7, z0 + 1, None)
        for x in (15, 20, 25): b.set(x, 7, z0 + 1, 'chain')
    b.fill(9, 6, 38, 9, 6, 45, 'waxed_weathered_copper')
    for x, z, h in ((6, 49, 2), (7, 50, 1), (6, 50, 3), (8, 50, 1), (6, 51, 2)): b.fill(x, 3, z, x, 2 + h, z, 'coal_block')
    for x, z, s in ((24, 35, 'barrel[facing=up]'), (25, 35, 'barrel[facing=up]'), (25, 36, 'barrel[facing=west]'), (15, 35, 'cauldron'), (14, 35, 'composter'), (15, 41, 'barrel[facing=up]'), (16, 41, 'spruce_planks'), (16, 42, 'barrel[facing=up]'), (22, 40, 'crafting_table'), (23, 40, 'anvil'), (22, 41, 'smithing_table'), (18, 47, 'spruce_planks'), (19, 47, 'spruce_planks'), (20, 47, 'barrel[facing=up]'), (12, 50, 'spruce_planks'), (13, 51, 'barrel[facing=up]'), (25, 45, 'coal_block'), (25, 46, 'barrel[facing=up]'), (21, 51, 'chest[facing=north]'), (22, 51, 'furnace[facing=north]'), (5, 35, 'jack_o_lantern[facing=south]')): b.set(x, 3, z, s)
    b.set(16, 4, 41, 'lantern'); b.set(18, 4, 47, 'barrel[facing=up]'); b.set(25, 4, 35, 'potted_dead_bush')
    lamps(b, (14, 21, 25), (36, 40, 46, 50), 7); lamps(b, (7,), (35, 41, 48), 7); lamps(b, (7, 20, 25), (31,), 7)
    # tunnel: a pipe on the north side to crawl behind, crates on the south
    for x in range(30, 72):
        if not 44 <= x <= 50: b.set(x, 5, 47, 'waxed_exposed_copper' if x % 9 else 'waxed_oxidized_copper')
        if x % 9 == 0 and not 44 <= x <= 50: b.fill(x, 3, 47, x, 4, 47, 'waxed_cut_copper')
    for x, s in ((31, 'barrel[facing=up]'), (35, 'spruce_planks'), (36, 'barrel[facing=up]'), (43, 'cauldron'), (44, 'barrel[facing=up]'), (51, 'spruce_planks'), (53, 'hay_block'), (60, 'barrel[facing=up]'), (61, 'spruce_planks'), (67, 'chest[facing=north]'), (69, 'barrel[facing=up]')): b.set(x, 3, 51, s)
    b.set(35, 4, 51, 'barrel[facing=up]'); b.set(61, 4, 51, 'lantern'); b.set(53, 4, 51, 'jack_o_lantern[facing=north]')
    for x in (34, 52, 63): # arches
        b.set(x, 3, 51, 'stone_brick_wall'); b.fill(x, 4, 51, x, 6, 51, 'stone_brick_wall'); b.fill(x, 7, 47, x, 7, 51, 'stone_bricks')
    lamps(b, (31, 38, 45, 55, 60, 67, 72), (49,), 7)
    for x in (42, 50): b.set(x, 3, 47, 'jack_o_lantern[facing=south]')
    # pool room
    for x, z, s in ((37, 53, None), (36, 57, 'quartz_stairs[facing=west]'), (36, 58, 'quartz_stairs[facing=west]'), (36, 59, 'quartz_stairs[facing=west]'), (60, 57, 'quartz_stairs[facing=east]'), (60, 58, 'quartz_stairs[facing=east]'), (37, 62, 'barrel[facing=up]'), (38, 62, 'light_blue_wool'), (39, 62, 'white_wool'), (45, 62, 'red_wool'), (46, 62, 'yellow_wool'), (59, 62, 'barrel[facing=up]'), (60, 62, 'light_blue_concrete'), (51, 62, 'smooth_quartz'), (47, 53, 'smooth_quartz'), (48, 53, 'white_wool'), (36, 54, 'composter')): b.set(x, 3, z, s) if s else None
    for x, z, s in ((44, 57, 'white_wool'), (45, 59, 'blue_wool'), (52, 56, 'light_blue_wool'), (55, 60, 'smooth_quartz'), (54, 60, 'light_blue_concrete'), (43, 60, 'red_wool'), (47, 56, 'yellow_carpet')): b.set(x, 1, z, s)
    lamps(b, (39, 44, 49, 54, 59), (54, 61), 7); [b.set(x, 2, z, 'sea_lantern') for x, z in ((38, 57), (60, 60), (47, 54), (52, 61))]
    # archive: shelves, boxes, card index
    for z in (32, 35, 38, 41, 44):
        for x0, x1 in ((72, 76), (79, 82), (85, 88)): 
            if (z, x0) in ((35, 79), (41, 72)): continue
            for x in range(x0, x1 + 1):
                for y in range(3, 3 + pick(2, 2, 3)): b.set(x, y, z, pick('bookshelf', 'bookshelf', 'chiseled_bookshelf[facing=south,slot_1_occupied=true,slot_3_occupied=true]', 'barrel[facing=south]'))
    for x, z, s in ((80, 35, 'chest[facing=south]'), (81, 35, 'oak_planks'), (73, 41, 'spruce_planks'), (74, 41, 'barrel[facing=up]'), (89, 30, 'barrel[facing=up]'), (89, 46, 'chest[facing=north]'), (70, 30, 'oak_planks'), (70, 45, 'cobweb'), (90, 36, 'lectern[facing=west]'), (70, 38, 'white_wool'), (88, 26, 'spruce_planks') )[:-1]: b.set(x, 3, z, s)
    b.set(73, 4, 41, 'lantern'); lamps(b, (71, 78, 84, 89), (30, 34, 40, 45), 7); lamps(b, (71, 77), (26,), 7)
    for x, s in ((69, 'barrel[facing=up]'), (70, 'spruce_planks'), (71, 'barrel[facing=up]')): b.set(x, 3, 25, s)

# outside
def tree(b, x, z, y, h, log='oak_log', s=2):
    b.fill(x, y, z, x + s - 1, y + h, z + s - 1, log)
def leaves(b, x0, z0, x1, z1, y, p, *c):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, y, z) not in b.b and b.get(x, y - 1, z)[0][10:] in ('grass_block', 'dirt_path', 'podzol', 'coarse_dirt', 'smooth_sandstone', 'stone_bricks', 'bricks', 'gravel') and R.random() < p: b.set(x, y, z, pick(*(c or ('orange', 'orange', 'yellow', 'red', 'brown'))) + '_carpet')
def courtyard(b):
    X0, X1, Z0, Z1 = 34, 61, 26, 45
    b.fill(X0, 7, Z0, X1, 7, Z1, lambda x, y, z: pick('grass_block', 'grass_block', 'podzol', 'coarse_dirt') if (x - 45) ** 2 + (z - 33) ** 2 < 40 else 'grass_block')
    path = lambda x, y, z: pick('bricks', 'bricks', 'bricks', 'granite', 'packed_mud')
    b.fill(34, 7, 34, 40, 7, 36, path); b.fill(50, 7, 34, 61, 7, 36, path); b.fill(38, 7, 37, 40, 7, 45, path); b.fill(55, 7, 37, 57, 7, 45, path); b.fill(46, 7, 26, 48, 7, 29, path); b.fill(38, 7, 39, 57, 7, 40, path)
    # stairwell to the tunnel
    b.fill(46, 7, 41, 48, 7, 41, 'stone_bricks'); b.fill(46, 7, 42, 48, 11, 45, None); b.fill(45, 7, 42, 45, 7, 45, 'stone_bricks'); b.fill(49, 7, 42, 49, 7, 45, 'stone_bricks')
    for i in range(1, 5): b.fill(46, 3 + i, 46 - i, 48, 3 + i, 46 - i, 'stone_brick_stairs[facing=north]')
    for z in range(42, 46): b.set(45, 8, z, 'stone_brick_wall'); b.set(49, 8, z, 'stone_brick_wall')
    b.set(45, 9, 42, 'lantern'); b.set(49, 9, 42, 'lantern')
    # the maple and its tree house: platform at the height of the upper corridor
    b.fill(44, 8, 32, 46, 20, 34, 'dark_oak_log'); b.fill(44, 8, 32, 44, 8, 32, 'dark_oak_wood')
    for x, z in ((43, 33), (47, 33), (45, 31), (45, 35), (47, 32), (43, 34)): b.set(x, 8, z, 'dark_oak_wood')
    b.fill(40, 14, 29, 50, 14, 37, lambda x, y, z: 'spruce_planks' if (x + z) % 7 else 'oak_planks'); b.fill(44, 14, 32, 46, 14, 34, 'dark_oak_log')
    for x, z in ((40, 29), (50, 29), (40, 37), (50, 37)): b.fill(x, 8, z, x, 18, z, 'stripped_spruce_log')
    b.fill(34, 14, 31, 39, 14, 33, 'spruce_planks'); b.fill(46, 14, 26, 48, 14, 28, 'spruce_planks')
    for x in range(34, 41): b.set(x, 15, 30, 'spruce_fence') ; b.set(x, 15, 34, 'spruce_fence')
    for z in range(26, 30): b.set(45, 15, z, 'spruce_fence'); b.set(49, 15, z, 'spruce_fence')
    for x in range(41, 50):
        if x < 45: b.set(x, 15, 29, 'spruce_fence')
        b.set(x, 15, 37, 'spruce_fence')
    for z in range(30, 37):
        if z not in (31, 32, 33): b.set(40, 15, z, 'spruce_fence')
        if z not in (31, 32): b.set(50, 15, z, 'spruce_fence')
    # the hut on it: half open, patched together from everything
    b.fill(41, 15, 35, 43, 17, 36, None); b.fill(47, 15, 30, 49, 15, 31, None)
    for x in range(40, 51): 
        for z in (35, 36, 37): b.set(x, 18, z, 'spruce_slab') if x % 11 else None
    for x, y, z, s in ((41, 15, 36, 'barrel[facing=up]'), (42, 15, 36, 'oak_planks'), (42, 16, 36, 'red_wool'), (48, 15, 36, 'chest[facing=north]'), (49, 15, 36, 'yellow_wool'), (49, 15, 30, 'orange_wool'), (48, 15, 30, 'barrel[facing=up]'), (41, 15, 30, 'white_wool'), (42, 15, 30, 'red_wool'), (43, 15, 36, 'lantern')): b.set(x, y, z, s)
    b.set(45, 17, 36, None); b.set(47, 17, 35, 'lantern[hanging=true]'); b.set(42, 17, 35, 'lantern[hanging=true]')
    # playground: hopscotch, sand box, climbing cubes, seesaw
    b.fill(52, 7, 27, 57, 7, 29, 'sand'); b.walls(51, 7, 26, 58, 7, 30, 'spruce_planks')
    for x, z, s in ((53, 29, 'sandstone'), (54, 29, 'cut_sandstone'), (53, 28, 'chiseled_sandstone'), (56, 27, 'sandstone'), (55, 28, 'red_concrete'), (57, 28, 'yellow_concrete')): b.set(x, 8, z, s)
    b.set(53, 9, 29, 'sandstone_wall'); b.set(54, 9, 29, 'cut_sandstone')
    for i, (x, z) in enumerate(((36, 39), (36, 40), (35, 41), (36, 41), (36, 42), (35, 43), (36, 43), (36, 44))): b.set(x, 7, z, DYES[i] + '_concrete')
    for x, z, h in ((52, 42, 3), (53, 42, 2), (52, 43, 2), (53, 44, 1), (51, 44, 1)):
        for k in range(h): b.set(x, 8 + k, z, pick('red', 'yellow', 'light_blue', 'lime') + '_concrete')
    # beds, benches and pumpkins
    for x0, z0, x1, z1 in ((35, 27, 38, 28), (59, 38, 60, 43), (42, 43, 43, 44), (59, 27, 60, 29)):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1): b.set(x, 7, z, 'podzol'); b.set(x, 8, z, pick('orange_tulip', 'dead_bush', 'fern', 'pumpkin', 'allium', 'azure_bluet', 'dandelion', 'red_mushroom', 'short_grass'))
    for x, z, f in ((42, 41, 'south'), (43, 41, 'south'), (36, 33, 'south'), (37, 33, 'south'), (52, 38, 'north'), (53, 38, 'north'), (59, 45, 'south'), (60, 45, 'south')): b.set(x, 8, z, 'oak_stairs[facing=%s]' % OPP[f] if f == 'north' else 'oak_stairs[facing=%s]' % f)
    for x, z, s in ((41, 38, 'pumpkin'), (42, 38, 'jack_o_lantern[facing=south]'), (41, 42, 'pumpkin'), (54, 38, 'composter'), (34, 45, 'barrel[facing=up]'), (35, 45, 'barrel[facing=up]'), (61, 45, 'hay_block'), (61, 44, 'hay_block'), (34, 38, 'oak_log[axis=z]'), (34, 39, 'oak_log[axis=z]'), (43, 27, 'oak_log[axis=x]'), (42, 27, 'oak_log[axis=x]'), (42, 28, 'oak_log[axis=x]')): b.set(x, 8, z, s)
    for x, z in ((39, 33), (51, 37), (58, 34), (40, 41)): b.set(x, 8, z, 'oak_fence'); b.set(x, 9, z, 'oak_fence'); b.set(x, 10, z, 'lantern')
    leaves(b, 34, 26, 61, 45, 8, .06)
def yard(b):
    b.fill(4, 7, 64, 91, 7, 75, 'grass_block'); path = lambda x, y, z: pick('bricks', 'bricks', 'granite', 'packed_mud', 'bricks')
    b.fill(44, 7, 65, 51, 7, 75, path); b.fill(5, 7, 66, 90, 7, 68, lambda x, y, z: 'dirt_path' if z == 67 or R.random() < .82 else 'coarse_dirt'); b.fill(54, 7, 69, 78, 7, 75, lambda x, y, z: 'white_concrete' if z == 70 and x % 4 < 2 or z == 74 and x % 4 < 2 else pick(*['gray_concrete_powder'] * 14, 'gravel', 'andesite'))
    # fence and hedges round the plot, gate posts with lanterns
    for x in range(3, 93):
        for z in (76,):
            b.set(x, 8, z, 'bricks'); b.set(x, 9, z, 'iron_bars'); b.set(x, 10, z, 'iron_bars')
            if x % 6 == 0: b.fill(x, 8, z, x, 10, z, 'polished_granite'); b.set(x, 11, z, 'smooth_sandstone_slab')
    for x in (3, 92):
        for z in range(64, 77): b.fill(x, 8, z, x, 10, z, 'bricks'); b.set(x, 11, z, 'smooth_sandstone_slab')
    for x in (44, 51): b.fill(x, 8, 76, x, 11, 76, 'polished_granite'); b.set(x, 12, 76, 'lantern')
    # kitchen garden in the west
    for x0 in (7, 11, 15):
        b.walls(x0, 8, 70, x0 + 2, 8, 74, 'spruce_planks'); b.fill(x0 + 1, 8, 71, x0 + 1, 8, 73, 'moss_block'); b.set(x0 + 1, 9, 71, 'pumpkin'); b.set(x0 + 1, 9, 72, pick('melon', 'azalea')); b.set(x0 + 1, 9, 73, pick('pumpkin', 'fern', 'dead_bush'))
    b.set(22, 8, 74, 'composter[level=6]'); b.set(22, 8, 73, 'composter[level=8]')
    b.walls(18, 8, 70, 21, 8, 74, 'oak_fence'); b.set(19, 8, 73, 'hay_block'); b.set(20, 8, 70, 'oak_fence_gate[facing=north]'); b.set(5, 8, 65, 'barrel[facing=up]'); b.set(5, 8, 66, 'barrel[facing=up]'); b.set(6, 8, 64, 'barrel[facing=south]'); b.set(12, 8, 64, 'melon'); b.set(13, 8, 64, 'hay_block'); b.set(14, 8, 64, 'hay_block'); b.set(13, 9, 64, 'pumpkin'); b.set(16, 8, 64, 'white_wool')
    # goal, football corner, bales
    for z in (70, 74): b.fill(24, 8, z, 24, 10, z, 'white_concrete')
    b.fill(24, 10, 70, 24, 10, 74, 'white_concrete'); b.fill(23, 8, 70, 23, 9, 74, 'white_stained_glass_pane') ; b.set(28, 8, 72, 'white_concrete')
    for x, z, h in ((33, 73, 2), (34, 73, 1), (34, 74, 2), (35, 74, 1), (33, 74, 1), (39, 71, 1), (22, 66, 1)):
        for k in range(h): b.set(x, 8 + k, z, pick('hay_block', 'hay_block[axis=x]', 'hay_block[axis=z]'))
    for x, z, s in ((38, 71, 'pumpkin'), (40, 71, 'jack_o_lantern[facing=south]'), (36, 73, 'pumpkin'), (32, 74, 'oak_log[axis=x]'), (31, 74, 'oak_log[axis=x]'), (31, 73, 'oak_log[axis=x]'), (27, 65, 'oak_stairs[facing=north]'), (28, 65, 'oak_stairs[facing=north]'), (37, 65, 'oak_stairs[facing=north]'), (38, 65, 'oak_stairs[facing=north]'), (42, 69, 'oak_stairs[facing=west]'), (42, 70, 'oak_stairs[facing=west]'), (53, 65, 'oak_stairs[facing=north]'), (54, 65, 'oak_stairs[facing=north]'), (57, 65, 'composter'), (26, 65, 'potted_fern'), (41, 65, 'composter')): b.set(x, 8, z, s)
    # hedge planters by the steps, painted cubes from the art class outside its door
    for x in (42, 43, 52, 53): b.set(x, 8, 64, 'moss_block'); b.set(x, 9, 64, 'azalea' if x % 2 else 'flowering_azalea')
    for x, z, l in ((82, 71, ('white_concrete', 'red_concrete')), (83, 71, ('yellow_concrete',)), (83, 72, ('light_blue_concrete', 'white_concrete', 'lime_concrete')), (85, 73, ('orange_concrete',)), (86, 72, ('white_concrete', 'magenta_concrete')), (87, 73, ('oak_planks',)), (81, 74, ('oak_planks', 'yellow_concrete')), (88, 70, ('blue_concrete',)), (84, 66, ('white_concrete',)), (89, 65, ('oak_planks', 'white_wool')), (88, 65, ('oak_planks',)), (76, 65, ('oak_planks', 'red_concrete')), (75, 65, ('white_concrete',))): stack(b, x, 8, z, *l)
    # bike stand
    for x in range(58, 70, 2): b.set(x, 8, 65, 'iron_bars')
    for x, z in ((20, 69), (30, 69), (41, 74), (54, 74), (80, 69), (89, 74)): b.fill(x, 8, z, x, 10, z, 'spruce_fence'); b.set(x, 11, z, 'lantern')
    for x, z, h in ((36, 70, 6), (79, 73, 7), (90, 68, 6)): tree(b, x, z, 8, h, 'dark_oak_log' if x % 2 else 'oak_log', 1)
    leaves(b, 4, 64, 91, 75, 8, .045)
def surroundings(b):
    """Hedges and tree trunks outside the play area; the crowns are meshes."""
    for x in range(-4, 100):
        for z in range(-4, 82):
            if (x in (-4, 99) or z in (-4, 81)) and not 44 <= x <= 51: b.fill(x, 8, z, x, 10 + ((x * 7 + z * 3) % 5 == 0), z, pick('azalea_leaves[persistent=true]', 'azalea_leaves[persistent=true]', 'flowering_azalea_leaves[persistent=true]', 'oak_leaves[persistent=true]'))
    for x, z, h in OUTER: tree(b, x, z, 8, h, pick('oak_log', 'dark_oak_log', 'birch_log'), 1)
    for x in range(-3, 99): 
        for z in (78, 79, 80): b.set(x, 7, z, pick(*['gray_concrete_powder'] * 9, 'gravel'))
    leaves(b, -3, -3, 3, 80, 8, .03); leaves(b, 92, -3, 98, 80, 8, .03)
OUTER = [(0, 0, 9), (12, -2, 8), (25, -2, 10), (38, -2, 9), (52, -2, 8), (66, -2, 10), (79, -2, 8), (95, 1, 9), (96, 14, 10), (95, 27, 8), (96, 40, 10), (95, 53, 9), (96, 66, 8), (0, 13, 10), (-1, 26, 8), (0, 39, 9), (-1, 52, 10), (0, 65, 8), (6, 82, 8), (20, 82, 10), (34, 82, 9), (62, 82, 9), (76, 82, 10), (90, 82, 8)]

FLASKS = [(73.5, 16, 12.5), (80.5, 16, 8.5), (86.5, 16, 17.5), (75.5, 16, 17.5), (82.5, 16, 12.5), (80.5, 16, 17.5), (73.5, 16, 8.5)]
def scenery():
    """Meshes and texts: (list for "scenery", list for "texts")."""
    s, t = [], []; q = random.Random(5)
    def m(n, x, y, z, yaw=0, scale=1, **k): s.append({'mesh': 'detention/' + n, 'pos': [round(x, 3), round(y, 3), round(z, 3)], 'yaw': yaw, **({'scale': scale} if scale != 1 else {}), **k})
    def w(text, x, y, z, yaw, size=.5, color='#f6ecd2', outline='#2b2440', style='hand', depth=.06, **k): t.append({'text': text, 'pos': [x, y, z], 'yaw': yaw, 'size': size, 'style': style, 'color': color, 'outline': outline, 'depth': depth, **k})
    spin = lambda d, ax='y': {'type': 'spin', 'axis': ax, 'degrees_per_second': d}
    def globe(x, y, z, k, yaw=0, d=8): m('globe_stand', x, y + 1.88 * k, z, yaw, k); m('globe_ball', x, y + 1.88 * k, z, yaw, k, motion=spin(d))
    # hall, tower, yard
    m('dino', 47.7, 9.5, 58.5, -90)
    for x, z, a in ((48, 64, 0), (48, 56, 180), (52, 60, -90), (44, 60, 90)): m('clock_face', x, 33.4, z, a)
    for z, d in ((58.4, 1), (61.4, -1)): m('gear_big', 46.97, 27, z, motion=spin(12 * d, 'z')); m('gear_small', 49.05, 28.35, z, motion=spin(-24 * d, 'z'))
    m('bus', 64, 8, 72, 90)
    for i, x in enumerate((59, 61, 63, 67)): m('bike' if i % 2 else 'bike_teal', x + .5, 8, 66.2, 180 if i == 2 else 0)
    m('duck', 49, 1, 58, 65)
    # the maple: crowns, slide, swing
    for n, x, y, z, k in (('orange', 45.5, 23.4, 33.5, 2.), ('yellow', 41.4, 21.6, 30.6, 1.45), ('red', 50, 21.9, 31, 1.4), ('red', 41.6, 22, 37, 1.4), ('orange', 50, 21.7, 37.2, 1.45), ('yellow', 45.6, 26.4, 33.4, 1.3)): m('crown_' + n, x, y, z, q.choice((0, 90, 180, 270)), k)
    m('slide', 50.95, 7.92, 32, -90); m('swing', 37.6, 8, 30.9)
    for x, p in ((36.9, 0), (38.3, .4)): m('swing_seat', x, 10.9, 30.9, motion={'type': 'swing', 'axis': 'x', 'degrees': 16, 'seconds': 3.4, 'phase': p})
    for i, (x, z, h) in enumerate(OUTER): m('crown_' + ('orange', 'yellow', 'red')[(i * 7 + i // 3) % 3], x + .5, 9.2 + h, z + .5, 90 * (i % 4), 1.25 + .12 * (i % 3))
    for i, (x, z, h) in enumerate(((36, 70, 6), (79, 73, 7), (90, 68, 6))): m('crown_' + ('yellow', 'red', 'orange')[i], x + .5, 9.4 + h, z + .5, 90 * i, 1.15)
    for x, y, z in ((41, 8, 40.6), (60, 8, 42), (30, 8, 66), (72, 8, 65.6), (41, 8, 67), (88, 8, 74), (16.5, 8, 68.8), (35.4, 8, 30.4), (74, 21, 57.6)): m('drift', x, y - .06, z, q.choice((0, 90, 180)), .8 + .3 * q.random())
    for i, (x, z) in enumerate(((12, 67), (26, 71.5), (34, 67.5), (47, 70), (54.5, 67), (75, 69), (84, 68.5), (38, 42), (46, 37.6), (55, 41), (51.5, 35.5), (40, 35), (58, 31.5), (36.5, 30.4))): m('scatter', x, 8, z, 90 * (i % 4))
    m('scatter', 73, 21, 58)
    def c(n, x, y, z, yaw=0): s.append({'mesh': 'common/' + n, 'pos': [x, y, z], 'yaw': yaw})
    c('bunting_8', 48, 19.75, 64.1); c('bunting_8', 48, 14.95, 61.9, 180); c('bunting_8', 11, 13.95, 24.9, 180); c('bunting_6', 17.5, 18.95, 41.9, 180); c('spotlight_tripod', 52.9, 11, 8.6, 110) if False else None
    # class rooms
    globe(7, 15.5, 48.5, 1, 90); globe(62.6, 10, 61.5, .3, 160, 12); globe(87.5, 10, 35.5, .3, 60, 6); globe(74.4, 16, 53.4 + 5, .001, 0) if False else None
    m('board_lines', 18.4, 15.95, 55); m('board_maths', 17.5, 15.95, 35); m('board_menu', 18.5, 10.55, 35)
    for x, y, z in FLASKS: m('flasks', x, y, z, q.choice((0, 30, -40, 180)))
    for x, z in ((75.5, 53.5), (75.5, 58.5), (84.5, 58.5)): m('microscope', x, 16, z, 180)
    m('skeleton', 78.5, 15, 50.6, 0); m('piano', 84.2, 9, 10.6, 0); m('drums', 87.6, 9.5, 8.7); m('tuba', 82.5, 9.5, 7.5, 20); m('bass', 84.4, 9.5, 6.6); m('tuba', 80.4, 9.5, 7.4, -30)
    m('hoop', 14, 12.6, 5); m('hoop', 14, 13.5, 25, 180); m('solar', 80, 20, 38, motion=spin(5))
    for x, y, z, yaw in ((10, 20, 38, 0), (22, 20, 38, 90), (52.5, 20, 57, 40), (43, 20, 60.6, 200), (15.5, 20, 48, 90)): m('planes', x, y, z, yaw, motion={'type': 'spin', 'axis': 'y', 'degrees_per_second': 3})
    for x, z, n in ((33.5, 61.5, 'gold'), (31.5, 61.5, 'silver'), (34.5, 54.5, 'gold')): m('cup_' + n, x, 10, z, 180 if z > 58 else 0)
    m('cup_copper', 32.5, 10, 58.5) if False else None
    for x in (8, 15, 22):
        for z in (37, 42, 47): m('pendant' if (x + z) % 2 else 'pendant_red', x + .5, 14, z + .5)
    for x in (72, 77, 82, 87): m('pendant_red', x + .5, 14, 19.5)
    for x, y, z, yaw in ((26, 18.2, 56, 90), (6, 12, 40.5, -90), (89.98, 18.3, 14.5, 90), (66.98, 12.4, 57.9, 90)): m('wallclock', x, y, z, yaw)
    # light through the west windows
    for z in (7.5, 13.5, 19.5): m('beam', 5, 11, z, -90)
    for y, zs in ((10, (37.5, 43.5, 49.5)), (16, (37.5, 49.5, 55.5, 60.5))):
        for z in zs: m('beam_low', 5 if y == 10 else 5, y, z, -90)
    for y, zs in ((10, (28.5, 39.5, 43.5)), (16, (28.5, 33.5, 38.5, 43.5))):
        for z in zs: m('beam_low', 63, y, z, -90)
    for x in (39.5, 55.5): m('beam', x + .5, 10.8, 62.98, 180) if False else None
    # posters on the trophy walls, extinguishers beside them
    P = ('poster_chair', 'poster_run', 'poster_play', 'poster_club')
    for i, (x, y, z, yaw) in enumerate(((44, 9.95, 22, 90), (54, 9.95, 23, -90), (45, 9.95, 48.5, -90), (53, 9.95, 50.5, 90), (30, 9.95, 29, 180), (31, 9.95, 42, 0), (66, 9.95, 29, 180), (64.5, 9.95, 42, 0), (44, 15.95, 21.6, 90), (54, 15.95, 23.4, -90), (30, 15.95, 30, 0), (31, 15.95, 41, 180), (66, 15.95, 30, 0), (64.5, 15.95, 41, 180))): m(P[i % 4], x, y, z, yaw)
    for x, y, z, yaw in ((28, 9.4, 33.5, -90), (68, 9.4, 40.5, 90), (28, 15.4, 45.5, -90), (68, 15.4, 33.5, 90), (43.6, 9.4, 52, 180)): m('extinguisher', x, y, z, yaw)
    # texts
    w('OLD OAK SCHOOL', 48, 14.35, 64.16, 0, 1.05, '#2c7a72', '#f8ecc8', 'bold', .18)
    w("WALK, DON'T RUN", 48, 14.5, 53.08, 0, .55, '#f6ecd2', '#7a2a24', 'marker'); w('THE TREE', 51.9, 18.45, 12, 90, .95, '#ffd257', '#5a1420', 'marker', .14, glow=True)
    for n, x, z, yaw, y in (('GYM', 28.06, 22.5, -90, 12), ('CANTEEN', 28.06, 38.5, -90, 12), ('STAFF ONLY', 67.94, 21.5, 90, 12), ('LIBRARY', 67.94, 37.5, 90, 12), ('ART', 67.94, 50.5, 90, 12), ('MUSIC', 67.94, 9.5, 90, 12), ('THEATRE', 41.5, 20.06, 0, 12), ('MUSEUM', 31.5, 51.94, 180, 12), ('HEADMASTER', 56.94, 58, 90, 13),
                            ('MATHS', 28.06, 38.5, -90, 18), ('GEOGRAPHY', 28.06, 48.5, -90, 18), ('CHEMISTRY', 67.94, 21.5, 90, 18), ('READING ROOM', 67.94, 37.5, 90, 18), ('BIOLOGY', 67.94, 50.5, 90, 18), ('LOST + FOUND', 30.5, 51.94, 180, 18), ('COMPUTERS', 63.5, 51.94, 180, 18), ('DETENTION', 29.06, 58.5, -90, 18), ('COSTUMES', 65.5, 20.06, 0, 18)):
        w(n, x, y + .5, z, yaw, .5 if len(n) < 9 else .4)
    w('CLOSED SINCE 1987', 48.5, 5.9, 62.9, 180, .6, '#2f8f86', '#f6ecd2', 'marker'); w('CONFISCATED', 81.2, 11.3, 17.1, 0, .28, '#c8402f', '#f6ecd2'); w('HOT', 13.1, 5.3, 39, -90, .4, '#ffb545', '#4a2c22', 'marker'); w('QUIET, PLEASE', 80, 14.55, 33.94, 180, .4)
    return s, t
SCENERY, TEXTS = scenery()
def pt(x, y, z, yaw=0): return {'pos': [x, y, z], 'yaw': yaw}
def npc(p, x, y, z, yaw, name, kind='plains'): return {'type': 'minecraft:villager', 'name': name, 'pos': [x, y, z], 'yaw': yaw, 'nbt': {'VillagerData': {'type': 'minecraft:' + kind, 'profession': 'minecraft:' + p, 'level': 1}}}
MAN = {
    'format': 1, 'id': 'paintedprophunt:detention', 'name': 'Detention', 'description': 'An old school, ten minutes after the last bell. A papier-mache dinosaur, a dry pool, a tree house, and a headmaster who counts the chairs.', 'players': {'min': 4, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(*LO, *HI), 'time': 9600, 'weather': 'clear', 'safe': pt(47.5, 9, 49.5, 0),
    'spawns': {'hiders': [pt(47.5, 9, 49.5), pt(48.5, 9, 22.5, 180), pt(30.5, 9, 35.5, 90), pt(65.5, 9, 35.5, -90), pt(15.5, 9, 14.5, 90), pt(71.5, 9, 10.5, -90), pt(80.5, 9, 41.5), pt(77.5, 9, 56.5), pt(11.5, 9, 40.5, 90), pt(8.5, 9, 59.5), pt(48.5, 8, 39.5), pt(47.5, 8, 69.5), pt(30.5, 15, 35.5, 90), pt(65.5, 15, 35.5, -90), pt(77.5, 15, 20.5), pt(47.5, 9, 14.5, -90)],
               'seekers': [pt(x + .5, 9.0625, z + .5, 90) for x in (60, 61, 63) for z in (57, 59)] + [pt(61.5, 9, 55.45, 90), pt(63.5, 9, 55.45, 90)],
               'conversions': [pt(47.5, 9, 61.5, 180), pt(43.5, 9, 60.0, 0), pt(48.5, 8, 66.5), pt(35.5, 9, 48.5, -90), pt(60.5, 9, 48.5, 90)]},
    'waiting': box(58, 8, 53, 68, 14, 63),
    'doors': [{'id': 'door_north', 'region': box(58, 9, 56, 58, 12, 57), 'motion': {'type': 'slide', 'direction': 'north', 'distance': 2, 'ticks': 34}, 'sound': 'minecraft:block.bell.use'}, {'id': 'door_south', 'region': box(58, 9, 58, 58, 12, 59), 'motion': {'type': 'slide', 'direction': 'south', 'distance': 2, 'ticks': 34}, 'sound': 'minecraft:block.wooden_door.open'}],
    'play': box(4, 0, 4, 91, 35, 75), 'spectate': box(-4, 0, -4, 99, 43, 81),
    'protected': [{'name': n, 'region': box(*r)} for n, r in (('north roof', (4, 21, 4, 91, 35, 23)), ('north roof', (4, 21, 24, 76, 35, 27)), ('stair hut', (77, 25, 24, 91, 35, 28)), ('west roof', (4, 21, 24, 33, 35, 51)), ('south roof', (27, 21, 46, 67, 35, 51)), ('east roof', (62, 21, 24, 67, 35, 51)), ('kitchen roof', (4, 21, 52, 26, 35, 63)), ('attic roof', (27, 29, 52, 43, 35, 63)), ('attic roof', (52, 29, 52, 68, 35, 63)), ('front eaves', (4, 19, 64, 91, 35, 65)), *(('attic roof', r) for r in ((27, 26, 52, 68, 35, 55), *((x0, y, z, x1, 25, z) for x0, x1 in ((27, 29), (35, 35), (41, 54), (60, 60), (66, 68)) for z, y in ((52, 23), (53, 24), (54, 25))))), ('maple', (34, 19, 26, 61, 35, 45)))],
    'scenery': SCENERY, 'texts': TEXTS,
    'dressing': {
        'mobs': [{'type': 'minecraft:chicken', 'pos': [x + .5, 8, z + .5], 'yaw': 40, 'area': box(19, 8, 71, 20, 9, 72)} for x, z in ((19, 71), (20, 72))] + [{'type': 'minecraft:cat', 'pos': [88.5, 15, 44.5], 'yaw': 120, 'behavior': 'stand', 'nbt': {'variant': 'minecraft:british_shorthair'}}, {'type': 'minecraft:cat', 'pos': [22.5, 3, 44.5], 'yaw': 20, 'behavior': 'stand', 'nbt': {'variant': 'minecraft:black'}}],
        'npcs': [npc('butcher', 15.5, 9, 59.0, 180, 'The cook'), npc('librarian', 88.4, 9, 36.5, 90, 'The librarian'), npc('cleric', 79.5, 15, 10.5, 0, 'Chemistry'), npc('cartographer', 9.5, 15, 50.5, -120, 'Geography', 'savanna'), npc('toolsmith', 20.5, 3, 41.5, 60, 'The caretaker'), npc('fletcher', 80.5, 9, 56.5, 150, 'Art', 'desert')],
        'props': [{'type': 'minecraft:armor_stand', 'pos': [64.6, 15, 11.5], 'yaw': -90, 'nbt': {'ShowArms': True}}],
        'moving': [{'id': 'stage_lights', 'region': box(49, 18, 7, 49, 18, 15), 'motion': {'type': 'toggle', 'property': 'lit'}, 'delay': 260, 'open_for': 60, 'closed_for': 420, 'sound': 'minecraft:block.lever.click'}, {'id': 'sea_flat', 'region': box(56, 11, 6, 56, 13, 9), 'motion': {'type': 'slide', 'direction': 'up', 'distance': 4, 'ticks': 80}, 'delay': 300, 'open_for': 300, 'closed_for': 500, 'sound': 'minecraft:block.barrel.open'}]}}

ROOMS = [gym, strips, theatre, backstage, music, lounge, library, art, museum, hall, office, cafeteria, kitchen, maths, geography, detention, lost, computers, chemistry, biology, corridors, attic, terrace, cellar_rooms, courtyard, yard, surroundings]
def school():
    b = Build(); R.seed(11)
    for f in (ground, shell, roofs, tower, cellar, openings, windows, stairs): f(b)
    for f in ROOMS: f(b)
    b.set(86, 22, 51, None) # a way out of the corner behind the planter
    brighten(b); b.connect(); return b

VIEWS = {'preview': (24, 34, 108, 50, 18.5, 54, 45), 'over_sw': (4, 62, 122, 46, 8, 38, 48), 'over_ne': (118, 58, -34, 48, 8, 36, 48), 'front': (30, 10.4, 74, 50, 19, 60, 80), 'gate': (47.5, 10.4, 74.6, 48, 17.5, 60, 85),
         'release': (59.8, 11.4, 58, 46, 12.8, 58, 85), 'hall': (39.6, 11.4, 61.4, 52, 12, 55, 85), 'hall2': (47.7, 11.4, 50, 47.6, 11.6, 62, 85), 'office': (60, 11.4, 60.5, 66, 10, 54, 85), 'museum': (36, 11.4, 61.5, 29, 10, 55, 85), 'balcony': (42, 17.4, 50, 52, 13, 61, 80), 'court': (60, 10.4, 44.5, 42, 12, 30, 80), 'court2': (35, 10.4, 27, 52, 10, 42, 80), 'treehouse': (34.5, 17.4, 32, 48, 16, 33, 80), 'courtyard': (57, 11, 43.5, 44, 14.5, 31, 85), 'dino': (55.5, 17.4, 52.4, 45, 13.5, 59.5, 80), 'bell': (47.8, 23.2, 57.4, 47.9, 28.5, 61.4, 95), 'globe': (12.5, 17.2, 45.8, 6.8, 16.6, 49.4, 75), 'duck': (56.8, 5.2, 54.2, 47, 2.6, 59.5, 75), 'bus': (52.5, 10.4, 68, 66, 9.8, 72.5, 78), 'museum2': (29.6, 11.4, 57, 34.5, 10, 61, 80), 'music2': (77, 11.4, 12.4, 87, 10, 8, 78), 'flasks': (72.2, 17.4, 14.6, 75.5, 16.2, 11, 70), 'gym3': (22, 11.6, 23.5, 8, 11.5, 11, 80), 'glasshouse': (76.5, 23.4, 47.8, 85, 22.5, 55, 80),
         'gym': (25.5, 11.4, 23, 8, 11, 8, 85), 'gym2': (6, 17, 27.5, 18, 10, 8, 85), 'cafe': (25.5, 11.4, 50, 9, 10, 37, 85), 'kitchen': (25, 11.4, 59.5, 9, 10, 55, 85), 'theatre': (36, 11.4, 17, 58, 13, 10, 80), 'stage': (51.5, 13.4, 14.5, 61, 14, 10, 85), 'understage': (52.5, 9.6, 16.5, 60, 9.5, 8, 90), 'backstage': (66.5, 11.4, 17.5, 65, 10.5, 6, 85),
         'music': (70.5, 11.4, 11.5, 88, 10, 7, 85), 'lounge': (88.5, 11.4, 21.5, 72, 10, 18, 85), 'library': (71, 11.4, 44, 86, 12, 32, 85), 'library_up': (72, 17.4, 44, 84, 12, 32, 85), 'art': (70.6, 11.4, 50.8, 87, 10, 60, 85), 'art2': (89, 11.4, 50.5, 73, 10, 60, 85),
         'cor_n': (33.5, 11.4, 22.2, 62, 11, 22.5, 80), 'cor_w': (30.5, 11.4, 26, 30, 11, 50, 80), 'cor_e': (66.3, 11.4, 40.5, 64.4, 10.8, 31, 85), 'cor_e2': (65.5, 11.4, 46.5, 65, 11, 38, 85), 'cor_s': (61, 11.4, 49, 34, 11, 49, 80), 'cor_un': (62, 17.4, 22.5, 34, 17, 22, 80), 'cor_ue': (65.5, 17.4, 24, 65, 17, 47, 80),
         'maths': (25, 17.4, 38.5, 8, 16, 38, 85), 'geo': (25, 17.4, 46, 8, 16, 50, 85), 'detention': (24.5, 17.4, 60.6, 11, 16, 55, 85), 'lost': (29.5, 17.4, 58.5, 35, 16, 54.5, 85), 'computers': (65.5, 17.4, 59, 61, 16, 54, 85), 'chem': (88.5, 17.4, 21.5, 72, 16, 9, 85), 'chem2': (70.6, 17.4, 11, 84, 16.5, 22, 85), 'bio': (70.6, 17.4, 50.5, 87, 16, 58, 85),
         'attic': (29, 23.4, 57, 60, 23, 57.5, 80), 'terrace': (69.5, 23.4, 61.5, 84, 23, 34, 80), 'terrace2': (89.5, 23.4, 30, 72, 23, 52, 80), 'boiler': (25.5, 5.4, 49, 9, 5, 38, 85), 'tunnel': (30, 5.4, 49.2, 70, 5, 49.2, 75), 'pool': (37, 5.4, 61.5, 56, 3, 55, 85), 'archive': (70.5, 5.4, 45.5, 86, 4.5, 32, 85), 'yard': (10, 10.4, 67, 60, 11, 70, 80), 'yard2': (88, 10.4, 74, 60, 13, 62, 80), 'prone': (34.5, 9.7, 14.5, 50, 9.6, 10, 80)}
def scene(b, man, people=()):
    import render; s = render.Scene().add(b); s.soup.all(man); d = man.get('dressing', {})
    [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, []) if e['type'] != 'minecraft:text_display']
    return s
START = (47.5, 49.5, 9.0)
def floors(b, w=.9, h=2.7, start=START): import reach; return reach.reach(b, start, w, h, (4.5, 4.5, 91.5, 75.5))
def brighten(b):
    """Soft fill light three blocks above every route that would stay below level 9 (cellar 8)."""
    ban = [(q['region']['from'], q['region']['to']) for q in MAN['protected']]; n = 0
    s = sorted(q for q in floors(b, .45, .9) if q[2] < 24 and not any(f[0] <= q[0] <= t[0] + 1 and f[1] <= q[2] and f[2] <= q[1] <= t[2] + 1 for f, t in ban))
    for _ in range(4):
        l, _s = light(b); at = lambda x, y, z: l[int(x // 1) - LO[0] + 1, int(y + .3) - LO[1] + 1, int(z // 1) - LO[2] + 1]; new = []
        for v, x, y, z in sorted((int(at(x, y, z)), x, y, z) for x, z, y in s):
            if v >= (8 if y < 7 else 9): break
            if any(abs(x - i) + abs(z - k) < 5 and abs(y - j) < 4 for i, j, k in new): continue
            for h in (3, 2, 1, 0):
                c = (int(x // 1), int(y + .3) + h, int(z // 1))
                if c not in b.b: b.set(*c, 'light[level=%d]' % (12 if h > 1 else 9)); new.append((x, y, z)); n += 1; break
        if not new: break
    print('fill lights:', n)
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
    for x, y, z, n in GAPS: print('UNREACHED', x, y, z) if not any(abs(a - x) <= 1.1 and abs(c - z) <= 1.1 and abs(f - y) < 1 for a, c, f in s[.9, 2.7]) else None
    return s
def main():
    b = school(); a = sys.argv[1:]
    if a and a[0] == 'check': return check(b)
    if a and a[0] == 'look':
        os.makedirs(a[1], exist_ok=True); s = scene(b, MAN); want = a[2:] or list(VIEWS); size = (900, 506)
        s.shoot([('%s/%s.png' % (a[1], v), VIEWS[v], None) for v in want if v in VIEWS and v != 'release'], size, MAN['time'])
        if 'release' in want:
            for x in (58,): b.fill(x, 9, 56, x, 12, 59, None)
            scene(b, MAN).shoot([(a[1] + '/release.png', VIEWS['release'], None)], size, MAN['time'])
        for v, y in (('plan_c', 6), ('plan_g', 12), ('plan_u', 18), ('plan_a', 24)):
            if v in want or 'plans' in want: s.plan('%s/%s.png' % (a[1], v), y, (1100, 940))
    if not a:
        os.makedirs(MAP, exist_ok=True); base.write(base.pieces(b, MAN, MAP), MAP + '/map.json')
        from PIL import Image
        if os.environ.get('PREVIEW', '1') == '1' or not os.path.exists(MAP + '/preview.png'):
            s = scene(b, MAN); s.shoot([(MAP + '/preview.png', VIEWS['preview'], None)], (1280, 720), MAN['time']); Image.open(MAP + '/preview.png').resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(MAP + '/preview.png', optimize=True)
if __name__ == '__main__': main()
