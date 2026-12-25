#!/usr/bin/env python3
"""Generates the map Closing Time: structure files, scenery, manifest, preview.
  map_closing_time.py [preview]       writes the package, and the preview picture if it is missing or asked for
  map_closing_time.py look DIR [v..]  renders the named views (default all) into DIR
  map_closing_time.py check           writes the package and runs tools/preview/audit.py on it
x runs east, z south (the street). Rooms are drawn on a grid of seven per storey (feet 5, 12, 19); lift() then slips a ceiling layer below each
slab, so in the world the feet levels are 5, 13 and 21. Stairs, scenery and the manifest use world heights (up() converts)."""
import json, math, os, random, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', ROOT + '/tools', HERE]
from build import Build, DIR, OPP, CW, CCW
import nbt
NAME = 'closing_time'; OUT = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/' + NAME
R = random.Random(19)
pick = lambda *s: R.choice(s)
G, F1, F2 = 5, 12, 19
LO, HI = (-12, 1, -12), (99, 36, 80)
RAINBOW = ['white', 'light_gray', 'yellow', 'orange', 'red', 'pink', 'magenta', 'purple', 'blue', 'light_blue', 'cyan', 'green', 'lime', 'brown', 'gray', 'black']
COP = 'waxed_oxidized_cut_copper'

# ---- small kit ----
def stair_run(b, x0, x1, z, dz, y, n, s, under=None):
    """n steps from z towards dz, the first one at feet height y."""
    f = 'south' if dz > 0 else 'north'
    for i in range(n):
        for x in range(x0, x1 + 1):
            b.set(x, y + i, z + dz * i, '%s[facing=%s]' % (s, f))
            if i and under is None: b.set(x, y + i - 1, z + dz * i, '%s[facing=%s,half=top]' % (s, OPP[f]))
            elif i: b.fill(x, y, z + dz * i, x, y + i - 1, z + dz * i, under)
def lamp(b, x, y, z, s='lantern', chain=1):
    for i in range(chain): b.set(x, y - i, z, 'chain')
    b.set(x, y - chain, z, s + ('[hanging=true]' if s.endswith('lantern') and s != 'sea_lantern' else ''))
def coffer(b, x, y, z, s='ochre_froglight', t='birch_trapdoor'):
    """Ceiling light in a wooden collar."""
    b.set(x, y, z, s)
    for d, f in (((1, 0), 'east'), ((-1, 0), 'west'), ((0, 1), 'south'), ((0, -1), 'north')): b.set(x + d[0], y, z + d[1], '%s[facing=%s,open=true]' % (t, f))
def tubes(b, x0, x1, y, z, axis='x'):
    for i in range(x0, x1 + 1): b.set(*((i, y, z) if axis == 'x' else (z, y, i)), 'end_rod[facing=%s]' % ('east' if axis == 'x' else 'south'))
def column(b, x, z, y0, y1, w=2):
    """Quartz shaft, copper foot and capital."""
    b.fill(x, y0, z, x + w - 1, y1, z + w - 1, 'quartz_pillar'); b.fill(x, y0, z, x + w - 1, y0, z + w - 1, COP); b.fill(x, y1, z, x + w - 1, y1, z + w - 1, 'chiseled_quartz_block' if w == 1 else COP)
def table(b, x0, z0, x1, z1, y, leg='birch_fence', top='birch_slab[type=bottom]'):
    for x in {x0, x1}:
        for z in {z0, z1}: b.set(x, y, z, leg)
    b.fill(x0, y + 1, z0, x1, y + 1, z1, top)
def seat(b, x, y, z, back, s='birch_stairs'): b.set(x, y, z, '%s[facing=%s]' % (s, back))
def row(items, n, gap=.12, run=(3, 5)):
    """n shelf cells: runs of one product, now and then one is sold out."""
    out = []; i = R.randrange(len(items))
    while len(out) < n: out += [items[i % len(items)]] * R.randint(*run); i += 1
    return [None if R.random() < gap else s for s in out[:n]]
def shelf(b, cells, y, big, small, top=None, board='smooth_quartz_slab[type=top]', lid='birch_trapdoor[half=top]', gap=.12):
    """A run of shelving, one cell deep: big goods on the floor, a board, small goods at a hunter's eye level, stock on the lid."""
    n = len(cells); lo, mid, hi = row(big, n, gap), row(small, n, gap * 1.6, (2, 4)), row(top, n, .3, (1, 3)) if top else None
    for i, (x, z) in enumerate(cells):
        if lo[i]: b.set(x, y, z, lo[i])
        b.set(x, y + 1, z, board)
        if mid[i]: b.set(x, y + 2, z, mid[i])
        if top: b.set(x, y + 3, z, lid); hi[i] and b.set(x, y + 4, z, hi[i])
line = lambda x0, z0, x1, z1: [(x, z) for x in range(min(x0, x1), max(x0, x1) + 1) for z in range(min(z0, z1), max(z0, z1) + 1)]
def gondola(b, x, z0, z1, y, left, right, tall=True):
    """Two shelves back to back along z. left and right: (big, small, top)."""
    for dx, (g, s, t) in ((0, left), (1, right)): shelf(b, line(x + dx, z0 + 1, x + dx, z1 - 1), y, g, s, t if tall else None)
    for z in (z0, z1): # displays at both heads of the rack
        for dx, (g, s, t) in ((0, left), (1, right)):
            k = R.randrange(len(g)); b.set(x + dx, y, z, g[k]); b.set(x + dx, y + 1, z, g[k] if tall else 'smooth_quartz_slab[type=bottom]'); tall and R.random() < .8 and b.set(x + dx, y + 2, z, pick(*s))
def bin_(b, x, z, y, s, n=2, f=('west', 'east')):
    """Loose goods in a wooden crate: powders as fruit."""
    for i in range(n): b.set(x, y, z + i, s)
def pyramid(b, x, z, y, s, r=2, alt=None):
    for i in range(r + 1):
        for dx in range(-(r - i), r - i + 1):
            for dz in range(-(r - i), r - i + 1):
                if abs(dx) + abs(dz) <= (r - i) * 1.5: b.set(x + dx, y + i, z + dz, alt if alt and (dx + dz + i) % 2 else s)
def carpet(b, x0, z0, x1, z1, y, c, edge=None):
    for x, z in line(x0, z0, x1, z1):
        if (x, y, z) not in b.b: b.set(x, y, z, (edge if edge and (x in (x0, x1) or z in (z0, z1)) else c) + '_carpet')
def planter(b, x0, z0, x1, z1, y, plants, rim='smooth_sandstone'):
    b.fill(x0, y, z0, x1, y, z1, 'moss_block')
    for x, z in line(x0, z0, x1, z1):
        s = pick(*plants)
        if s in ('peony', 'lilac', 'rose_bush', 'large_fern'): b.tall(x, y + 1, z, s)
        elif s: b.set(x, y + 1, z, s)
def paint(b, cells, y, rows, key, flip=False):
    """Pixel picture on a wall: rows from the top, cells from left to right."""
    for r, l in enumerate(rows):
        for (x, z), c in zip(cells, l):
            if c in key: b.set(x, y - r, z, key[c])
pot = lambda *n: ['potted_' + s for s in n]
FLOWERS = pot('poppy', 'dandelion', 'cornflower', 'oxeye_daisy', 'allium', 'red_tulip', 'pink_tulip', 'white_tulip', 'orange_tulip', 'azure_bluet')
candle = lambda c, n=3: '%s_candle[candles=%d,lit=true]' % (c, n)

# ---- shell ----
def wall(x, y, z):
    """Copper band per storey, then the paint of the department on that side."""
    f = (y - 4) // 7; h = (y - 4) % 7 # 0 band, 1 skirting, 2.. paint
    if h == 0: return COP
    if x < 25 or x == 25 and f == 0: return 'white_concrete' if h != 4 else 'lime_concrete' if h == 4 and x != 25 else 'white_concrete'
    if f == 0: return ('cherry_planks' if h < 4 else 'quartz_bricks') if z > 42 else 'smooth_sandstone' if h == 1 else 'quartz_bricks'
    if x == 25 and z % 8 == 2 and not (f == 1 and 26 < z < 38): return 'quartz_pillar'
    if x == 25: return 'smooth_sandstone' if h in (1, 6) else 'quartz_bricks' # also the front towards the car park
    if f == 1: return ('smooth_sandstone' if h == 1 else 'quartz_bricks') if z > 21 else 'light_blue_concrete' if h > 3 else 'white_concrete'
    if z > 42: return 'gray_concrete' if h != 5 else 'cyan_concrete'
    if x == 70: return 'light_blue_glazed_terracotta' if h == 4 else 'smooth_quartz'
    return 'bricks' if z < 22 and h < 3 else 'mossy_stone_bricks' if z < 22 and (x * 7 + y) % 5 == 0 and h < 4 else 'quartz_bricks'
def shell(b):
    b.fill(3, 2, 3, 88, 3, 60, 'stone')
    # floors
    food = lambda x, y, z: 'white_concrete' if (x + z) % 2 else 'lime_terracotta' if (x // 2 + z // 2) % 9 == 0 else 'light_gray_concrete'
    b.fill(4, 4, 4, 25, 4, 59, food)
    cream = lambda x, y, z: 'dark_prismarine' if (x - 26) % 6 == 0 and (z - 4) % 6 == 0 else 'smooth_sandstone' if (x - 26) % 6 in (0,) or (z - 4) % 6 in (0,) else 'white_terracotta' if (x + z) % 2 else 'calcite'
    b.fill(26, 4, 4, 70, 4, 59, cream)
    b.fill(71, 4, 4, 87, 4, 59, lambda x, y, z: pick('smooth_stone', 'smooth_stone', 'smooth_stone', 'polished_andesite'))
    # outer walls
    b.walls(3, 4, 3, 25, 10, 60, wall); b.walls(70, 4, 3, 88, 10, 60, lambda x, y, z: 'bricks' if y > 5 else 'stone_bricks')
    b.walls(25, 4, 3, 70, 25, 60, wall)
    # storey slabs
    b.fill(26, 11, 4, 69, 11, 59, 'birch_planks'); b.fill(26, 18, 4, 69, 18, 59, 'smooth_quartz'); b.fill(26, 25, 4, 69, 25, 59, 'smooth_sandstone')
    b.fill(26, 25, 43, 69, 25, 59, lambda x, y, z: 'pearlescent_froglight' if z % 3 == 0 and x % 6 < 3 else 'cyan_terracotta' if x % 6 == 5 else 'gray_concrete')
    b.fill(26, 25, 22, 36, 25, 41, lambda x, y, z: 'stripped_birch_log[axis=z]' if x % 3 else 'birch_planks'); b.fill(59, 25, 22, 69, 25, 41, lambda x, y, z: 'light_blue_concrete' if (x - 59) % 5 == 0 or (z - 22) % 5 == 0 else 'smooth_quartz')
    b.fill(3, 11, 3, 24, 11, 60, 'gray_concrete'); b.fill(71, 11, 3, 88, 11, 60, 'stone_bricks')
    for y in (11, 18, 25): b.fill(38, y, 22, 57, y, 41, None)
    b.fill(26, 25, 4, 62, 25, 21, None)
    for y in (11, 18): # rim of the void
        for x, z in line(37, 21, 58, 21) + line(37, 42, 58, 42) + line(37, 21, 37, 42) + line(58, 21, 58, 42): b.set(x, y, z, COP)
    # columns through all floors
    for y0, y1 in ((5, 10), (12, 17), (19, 24)):
        for x, z in ((36, 20), (58, 20), (36, 42), (58, 42)): column(b, x, z, y0, y1)
        for x, z in ((37, 26), (37, 37), (58, 26), (58, 37), (42, 21), (53, 21), (42, 42), (53, 42)): column(b, x, z, y0, y1, 1)

def openings(b):
    hole = lambda x0, y0, z0, x1, y1, z1: b.fill(x0, y0, z0, x1, y1, z1, None)
    # food hall to the middle, three wide arches; clock arch in the south
    for z0, z1 in ((13, 16), (30, 34), (47, 52)):
        hole(25, 5, z0, 25, 8, z1)
        for z in (z0 - 1, z1 + 1): b.fill(25, 5, z, 25, 9, z, 'quartz_pillar')
        b.fill(25, 9, z0, 25, 9, z1, COP); b.set(25, 9, (z0 + z1) // 2, 'sea_lantern')
    # middle to the staff wing
    for z0, z1 in ((16, 19), (47, 50)):
        hole(70, 5, z0, 70, 7, z1); b.fill(70, 8, z0, 70, 8, z1, 'yellow_concrete')
        for z in range(z0, z1 + 1, 2): b.set(70, 8, z, 'black_concrete')
    # car park to the lamps
    hole(25, 12, 27, 25, 15, 30); hole(25, 12, 34, 25, 15, 36); b.fill(25, 16, 27, 25, 16, 30, COP); b.fill(25, 16, 34, 25, 16, 36, COP)

def windows(b):
    """Shop front: raised stages behind the panes on the ground floor, tall windows above."""
    for x0, x1 in ((27, 33), (35, 41), (54, 60), (62, 68)):
        b.fill(x0, 5, 57, x1, 5, 59, 'stripped_birch_log[axis=x]'); b.fill(x0, 6, 60, x1, 9, 60, 'glass'); b.fill(x0, 10, 57, x1, 10, 59, 'smooth_sandstone')
        for x in (x0 + 1, x0 + 3, x0 + 5): b.set(x, 9, 59, 'pearlescent_froglight' if (x0 + x) % 4 else 'ochre_froglight')
    b.fill(44, 5, 60, 51, 8, 60, 'glass'); b.fill(44, 9, 60, 51, 9, 60, COP)
    for x0 in range(28, 68, 7):
        for y in (13, 20): b.fill(x0, y, 60, x0 + 4, y + 3, 60, 'glass')
    for z0 in (44, 52): # upper windows over the car park and the staff roof
        for y in (13, 20):
            for x in (25, 70): b.fill(x, y, z0, x, y + 2, z0 + 4, 'light_blue_stained_glass' if y == 13 else 'glass')
    for z0, z1 in ((24, 29), (33, 39)): b.fill(25, 20, z0, 25, 22, z1, 'glass')
    for x0 in (6, 12, 18): b.fill(x0, 6, 60, x0 + 4, 8, 60, 'glass')

# ---- the way up ----
def tower(b):
    """Walls of the back stairs, on the drawing grid, and lamps in dark corners."""
    for x, y, z in ((3, 7, 12), (3, 7, 15), (65, 7, 3), (68, 7, 3), (70, 14, 8), (70, 14, 13), (25, 8, 8), (70, 7, 10)): b.set(x, y, z, 'sea_lantern')
    tubes(b, 78, 80, 10, 23); tubes(b, 72, 74, 10, 23); tubes(b, 71, 73, 10, 39); tubes(b, 80, 82, 10, 39); tubes(b, 75, 77, 10, 49); tubes(b, 84, 86, 10, 49)
    skin = lambda x, y, z: ('cyan_terracotta' if (y + z) % 2 else 'white_terracotta') if y < 7 else 'quartz_bricks' if y < 11 else COP if y in (11, 18) else ['red', 'orange', 'yellow', 'lime'][y - 12] + '_concrete' if y < 16 else 'light_blue_concrete' if y < 18 else 'mossy_stone_bricks' if y < 21 and (y * 3 + z) % 4 == 0 else 'bricks' if y < 21 else 'quartz_bricks'
    b.fill(63, 4, 4, 63, 24, 21, skin)
    b.fill(63, 5, 16, 63, 7, 19, None); b.fill(63, 12, 4, 63, 14, 6, None); b.fill(63, 12, 17, 63, 14, 20, None); b.fill(63, 19, 16, 63, 21, 19, None); b.fill(63, 19, 4, 63, 21, 6, None)
    for x, z, s in ((67, 6, 'barrel[facing=up]'), (68, 6, 'water_cauldron[level=2]'), (69, 5, 'barrel[facing=west]'), (69, 6, 'barrel[facing=up]'), (69, 13, 'white_concrete'), (68, 13, 'white_concrete'), (69, 12, 'cauldron'), (69, 10, 'chest[facing=west]'), (67, 9, 'barrel[facing=up]'), (69, 4, 'spruce_planks')): b.set(x, 5, z, s)
def stairs(b):
    """World heights. Back stairs in two lanes: x 64..66 ground to first, 67..69 first to second; food hall to car park; behind LIVING."""
    b.fill(64, 11, 7, 66, 12, 14, None); b.fill(67, 19, 7, 69, 20, 14, None)
    stair_run(b, 64, 66, 14, -1, 5, 8, 'polished_andesite_stairs'); stair_run(b, 67, 69, 7, 1, 13, 8, 'polished_andesite_stairs')
    for z in range(7, 15): b.set(66, 12, z, 'smooth_stone'); b.set(66, 13, z, 'iron_bars'); b.set(66, 21, z, 'iron_bars')
    b.fill(66, 11, 7, 66, 11, 14, 'smooth_stone'); b.fill(64, 13, 15, 66, 13, 15, 'iron_bars'); b.fill(66, 20, 7, 66, 20, 14, 'smooth_stone'); b.fill(67, 21, 6, 69, 21, 6, 'iron_bars'); b.fill(67, 20, 6, 69, 20, 6, 'spruce_planks')
    b.fill(4, 11, 10, 6, 12, 17, None); stair_run(b, 4, 6, 17, -1, 5, 8, 'polished_andesite_stairs')
    b.walls(3, 13, 6, 7, 16, 18, 'quartz_bricks'); b.fill(3, 17, 6, 7, 17, 18, COP); b.fill(7, 13, 7, 7, 15, 9, None); b.fill(4, 13, 6, 6, 15, 6, None); b.fill(7, 14, 12, 7, 15, 16, 'glass'); b.set(5, 16, 8, 'pearlescent_froglight'); b.set(5, 16, 14, 'pearlescent_froglight')
    b.fill(26, 19, 46, 28, 20, 53, None); stair_run(b, 26, 28, 46, 1, 13, 8, 'birch_stairs')
    b.fill(29, 21, 45, 29, 21, 53, 'cyan_stained_glass_pane'); b.fill(26, 21, 45, 28, 21, 45, 'cyan_stained_glass_pane')

def rails(b):
    """Glass rails round the void, open where the escalators land."""
    for y, gaps in ((12, [('x', 58, 30, 33), ('x', 37, 30, 33)]), (19, [('z', 21, 45, 49), ('z', 42, 46, 50)])):
        for x, z in line(38, 21, 57, 21) + line(38, 42, 57, 42) + line(37, 22, 37, 41) + line(58, 22, 58, 41):
            if any((x if a == 'x' else z) == p and q0 <= (z if a == 'x' else x) <= q1 for a, p, q0, q1 in gaps): continue
            if (x, y, z) not in b.b: b.set(x, y, z, 'cyan_stained_glass_pane')
    # landings
    b.fill(57, 11, 30, 57, 11, 33, COP); b.fill(38, 11, 30, 38, 11, 33, COP)
    b.fill(45, 18, 22, 49, 18, 22, COP); b.fill(45, 18, 23, 47, 18, 25, COP); b.fill(46, 18, 41, 50, 18, 41, COP); b.fill(48, 18, 38, 50, 18, 40, COP)
    for z in (22, 23, 24, 25): b.set(44, 19, z, None); b.set(45, 19, z, 'cyan_stained_glass_pane')
    b.set(46, 19, 25, 'cyan_stained_glass_pane'); b.set(47, 19, 25, 'cyan_stained_glass_pane')
    for z in (38, 39, 40, 41): b.set(50, 19, z, 'cyan_stained_glass_pane')
    b.set(48, 19, 38, 'cyan_stained_glass_pane'); b.set(49, 19, 38, 'cyan_stained_glass_pane')

# ---- ground floor ----
def food_hall(b):
    for x in (6, 11, 16, 21):
        for z in range(13 if x > 7 else 20, 58, 5): tubes(b, z, z + 2, 10, x, 'z')
    green = [None]
    fam = {
        'field': (['hay_block', 'pumpkin', 'melon', 'hay_block[axis=x]'], FLOWERS[:4] + ['decorated_pot'], ['barrel[facing=up]', 'hay_block']),
        'sweet': (['honeycomb_block', 'brown_glazed_terracotta', 'pink_concrete_powder', 'honeycomb_block'], ['cake', 'cake', candle('pink'), candle('yellow', 4), 'cake[bites=3]'], ['honeycomb_block', 'white_concrete_powder']),
        'tins': (['barrel[facing=%s]', 'cauldron', 'barrel[facing=up]', 'barrel[facing=%s]'], ['flower_pot', candle('white', 4), 'decorated_pot', 'lantern', candle('red', 2)], ['barrel[facing=up]', 'barrel[facing=%s]']),
        'wash': (['white_concrete_powder', 'light_blue_concrete_powder', 'sponge', 'wet_sponge', 'white_wool'], ['sea_pickle[pickles=3,waterlogged=false]', 'turtle_egg[eggs=4]', candle('light_blue', 4), 'flower_pot'], ['sponge', 'light_blue_concrete_powder']),
        'dry': (['dried_kelp_block', 'mushroom_stem', 'brown_mushroom_block', 'red_mushroom_block'], pot('brown_mushroom', 'red_mushroom', 'fern', 'bamboo') + ['sniffer_egg'], ['dried_kelp_block', 'mushroom_stem'])}
    f = lambda k, face: tuple([s % face if '%s' in s else s for s in l] for l in fam[k])
    # aisles: high and low racks take turns, a display closes the view between the two halves
    for x, l, r, t0, t1 in ((8, 'tins', 'sweet', True, False), (13, 'sweet', 'dry', False, True), (18, 'dry', 'wash', True, False)):
        gondola(b, x, 16, 24, G, f(l, 'west'), f(r, 'east'), t0); gondola(b, x, 29, 37, G, f(r, 'west'), f(l, 'east'), t1)
    # east wall and west cold wall
    shelf(b, line(24, 19, 24, 27), G, *f('field', 'west')); shelf(b, line(24, 37, 24, 44), G, *f('wash', 'west'))
    for z in range(20, 40): # freezers
        if z in (26, 33): b.fill(4, 5, z, 4, 9, z, 'light_blue_concrete'); continue
        b.set(4, 5, z, pick('packed_ice', 'packed_ice', 'snow_block', 'blue_ice') if z < 33 else pick('snow_block', 'white_wool', 'packed_ice')); b.set(4, 6, z, 'smooth_quartz_slab[type=top]')
        if R.random() < .8: b.set(4, 7, z, 'packed_ice' if z % 4 else 'turtle_egg[eggs=3]')
        b.set(4, 8, z, 'smooth_quartz_slab[type=top]'); b.set(4, 9, z, 'sea_lantern' if z % 3 == 0 else 'light_blue_concrete')
    # displays in the cross aisle
    pyramid(b, 11, 26, G, 'melon', 1); pyramid(b, 16, 27, G, 'pumpkin', 2, 'carved_pumpkin[facing=south]'); pyramid(b, 21, 26, G, 'honeycomb_block', 1)
    for z, s in ((20, 'barrel[facing=up]'), (21, 'barrel[facing=up]'), (33, 'hay_block'), (34, 'hay_block')): b.set(11, 5, z, s)
    b.set(11, 6, 20, 'barrel[facing=south]'); b.set(11, 6, 34, 'hay_block[axis=x]'); b.set(16, 5, 19, 'mushroom_stem'); b.set(16, 5, 20, 'red_mushroom_block'); b.set(16, 6, 20, 'red_mushroom_block'); b.set(16, 5, 33, 'cauldron'); b.set(21, 5, 32, 'sponge'); b.set(21, 5, 33, 'sponge'); b.set(21, 6, 33, 'wet_sponge')
    # produce: slanted crates of powder fruit
    fruit = ['red_concrete_powder', 'orange_concrete_powder', 'lime_concrete_powder', 'yellow_concrete_powder', 'purple_concrete_powder', 'green_concrete_powder', 'pink_concrete_powder', 'magenta_concrete_powder']
    for k, (x0, z0) in enumerate(((7, 40), (13, 40), (19, 40), (7, 44), (13, 44))):
        for i in range(4):
            c = fruit[(k * 3 + i) % 8]; b.set(x0 + i, 5, z0, c); b.set(x0 + i, 5, z0 + 1, 'stripped_oak_log[axis=x]'); b.set(x0 + i, 6, z0 + 1, c if R.random() < .85 else 'oak_slab')
        b.set(x0 - 1, 5, z0, 'composter[level=%d]' % (3 + k)); b.set(x0 + 4, 5, z0 + 1, 'composter')
    pyramid(b, 21, 46, G, 'melon', 2); b.set(4, 5, 42, 'bee_nest[facing=east]'); b.set(4, 5, 43, 'beehive[facing=east]'); b.set(4, 6, 43, 'beehive[facing=east]'); b.set(4, 5, 44, 'beehive[facing=east]'); b.set(4, 5, 46, 'pumpkin'); b.set(4, 5, 47, 'pumpkin'); b.set(4, 6, 46, 'potted_azalea_bush')
    # checkouts
    for i, x in enumerate((6, 10, 14, 18)):
        b.fill(x, 5, 50, x + 1, 5, 54, 'smooth_quartz'); b.fill(x, 5, 50, x, 5, 53, 'polished_blackstone'); b.fill(x, 6, 50, x, 6, 52, 'black_carpet'); b.set(x + 1, 5, 53, 'lime_concrete' if i != 2 else 'red_concrete'); b.set(x, 5, 54, 'barrel[facing=up]')
        b.set(x + 1, 6, 50, [candle('lime', 2), 'potted_dandelion', 'flower_pot', candle('red', 2)][i]); b.set(x, 6, 51, [None, 'melon', 'cake', 'honeycomb_block'][i]); b.set(x, 6, 52, ['hay_block', None, None, 'pumpkin'][i])
        b.set(x + 1, 9, 53, 'chain'); b.set(x + 1, 10, 53, 'chain'); b.set(x + 1, 8, 53, 'redstone_lamp[lit=%s]' % str(i != 2).lower())
    for i, z in enumerate((50, 51, 52, 53)): b.set(22, 5, z, ['chest[facing=west]', 'barrel[facing=up]', 'barrel[facing=up]', 'jukebox'][i])
    for x in range(7, 22, 3): b.set(x, 5, 58, pick('potted_fern', 'potted_azalea_bush', 'barrel[facing=up]', 'hay_block', 'composter[level=8]')); b.set(x, 5, 59, pick('hay_block', 'pumpkin', 'moss_block'))
    b.fill(22, 5, 57, 24, 5, 59, 'oak_planks'); b.set(23, 6, 58, 'potted_flowering_azalea_bush'); b.set(24, 6, 59, 'pumpkin'); b.set(22, 6, 59, 'melon'); b.set(4, 5, 57, 'cauldron'); b.set(4, 5, 58, 'cauldron'); b.set(4, 5, 59, 'cauldron')

def bakery_fish(b):
    # bakery: brick oven wall, counter, racks
    b.fill(4, 4, 4, 13, 4, 10, lambda x, y, z: 'spruce_planks' if (x + z) % 2 else 'birch_planks'); b.fill(14, 4, 4, 24, 4, 10, lambda x, y, z: 'prismarine_bricks' if (x + z) % 2 else 'light_blue_terracotta')
    for x in range(7, 14): b.set(x, 9, 9, ('red' if x % 2 else 'white') + '_wool'); b.set(x, 10, 9, 'stripped_spruce_log[axis=x]')
    for x in range(16, 23): b.set(x, 9, 8, ('light_blue' if x % 2 else 'white') + '_wool'); b.set(x, 10, 8, 'stripped_birch_log[axis=x]')
    b.fill(7, 5, 4, 13, 9, 4, 'bricks'); b.fill(4, 5, 4, 6, 9, 4, 'mud_bricks')
    for x in (8, 10, 12): b.set(x, 5, 4, 'smoker[facing=south,lit=true]'); b.set(x, 7, 4, 'furnace[facing=south,lit=%s]' % str(x != 10).lower())
    b.fill(7, 5, 9, 12, 5, 9, 'stripped_spruce_log[axis=x]'); b.fill(7, 6, 9, 12, 6, 9, 'spruce_slab')
    for x, s in ((7, 'cake'), (10, 'cake[bites=2]')): b.set(x, 6, 9, 'spruce_planks' if 0 else s) if s != 'hay_block' else b.set(x, 6, 9, 'brown_glazed_terracotta')
    b.fill(4, 5, 5, 4, 5, 9, 'spruce_planks'); [b.set(4, 6, z, s) for z, s in ((5, 'hay_block'), (6, 'hay_block'), (7, 'hay_block'), (8, 'cake'), (9, 'cake'))]; b.set(4, 5, 7, 'barrel[facing=east]'); b.set(13, 5, 6, 'crafting_table'); b.set(13, 5, 5, 'barrel[facing=up]'); b.set(13, 6, 5, 'barrel[facing=up]'); b.set(13, 5, 7, 'white_concrete_powder'); b.set(13, 6, 7, 'white_concrete_powder')
    table(b, 7, 6, 9, 6, G, 'spruce_fence', 'spruce_slab[type=top]') if False else None
    for x in (5, 10): coffer(b, x, 10, 7)
    # fish: blue tiles, ice counter
    b.fill(14, 5, 4, 14, 9, 7, 'light_blue_glazed_terracotta'); b.fill(15, 5, 4, 24, 9, 4, lambda x, y, z: 'light_blue_glazed_terracotta' if y in (5, 9) else 'white_concrete' if (x + y) % 2 else 'light_blue_concrete')
    b.fill(16, 5, 8, 22, 5, 8, 'blue_ice'); b.fill(16, 5, 7, 22, 5, 7, 'packed_ice'); b.fill(16, 6, 7, 22, 6, 7, 'snow[layers=4]')
    for x in (16, 22): b.set(x, 6, 7, 'packed_ice')
    b.set(16, 6, 8, 'sea_pickle[pickles=4,waterlogged=false]'); b.set(19, 6, 8, 'sea_pickle[pickles=2,waterlogged=false]'); b.set(22, 6, 8, 'flower_pot')
    b.set(24, 5, 5, 'water_cauldron[level=3]'); b.set(24, 5, 6, 'water_cauldron[level=3]'); b.set(24, 5, 7, 'barrel[facing=up]'); b.set(24, 6, 7, 'barrel[facing=up]'); b.set(24, 5, 9, 'packed_ice'); b.set(24, 5, 10, 'packed_ice'); b.set(24, 6, 10, 'packed_ice'); b.set(23, 5, 10, 'snow_block'); b.set(15, 5, 5, 'barrel[facing=south]')
    for x in (17, 21): coffer(b, x, 10, 6, 'sea_lantern', 'iron_trapdoor')

def rugs(b):
    X0, X1 = 26, 47
    b.fill(48, 4, 4, 48, 10, 19, 'quartz_bricks'); b.fill(48, 5, 8, 48, 7, 11, None); b.fill(48, 5, 4, 48, 5, 7, 'light_gray_terracotta')
    b.fill(26, 4, 4, 47, 4, 20, lambda x, y, z: 'spruce_planks' if (x // 2 + z) % 2 else 'dark_oak_planks')
    # rainbow wall: bolts of cloth, two high, hollow behind
    for i, x in enumerate(range(27, 47)):
        c = RAINBOW[2 + i * 12 // 20]; b.set(x, 5, 5, c + '_wool'); b.set(x, 6, 5, 'spruce_slab[type=top]'); b.set(x, 7, 5, c + '_wool') if R.random() < .85 else None; b.set(x, 8, 5, 'spruce_trapdoor[half=top,facing=north]'); b.set(x, 9, 5, RAINBOW[2 + (i + 3) * 12 // 20 % 12] + '_wool') if R.random() < .7 else None
    for x in (29, 36, 43): b.set(x, 5, 5, None) # ways in behind the wall
    shelf(b, line(26, 5, 26, 11), 5, ['white_wool', 'light_gray_wool', 'loom[facing=east]', 'brown_wool'], [candle('white'), 'flower_pot', candle('brown', 2), 'lantern'], ['white_wool', 'barrel[facing=east]', 'yellow_wool'], 'spruce_slab[type=top]', 'spruce_trapdoor[half=top]')
    shelf(b, line(47, 13, 47, 19), 5, ['loom[facing=west]', 'loom[facing=west]', 'orange_wool', 'barrel[facing=west]'], ['decorated_pot', candle('red'), 'flower_pot'], ['red_wool', 'orange_wool', 'magenta_wool'], 'spruce_slab[type=top]', 'spruce_trapdoor[half=top]')
    for x, c in ((29, 'red'), (32, 'blue'), (39, 'green'), (42, 'purple'), (45, 'orange')): b.set(x, 5, 19 if x < 40 else 20, c + '_banner[rotation=0]')
    # rug stacks: a carpet on wool
    for k, (x, z) in enumerate(((29, 9), (33, 9), (37, 9), (41, 9))):
        c, d = RAINBOW[(k * 3 + 4) % 13], RAINBOW[(k * 5 + 1) % 13]
        for dx in (0, 1):
            for dz in (0, 1, 2):
                n = 1 + (dx + dz + k) % 2; b.fill(x + dx, 5, z + dz, x + dx, 4 + n, z + dz, (c if dz != 1 else d) + '_wool')
                if (dx + dz) % 2 == 0: b.set(x + dx, 5 + n, z + dz, (d if dz != 1 else c) + '_carpet')
    # hanging rugs as partitions with gaps below
    for k, x in enumerate((30, 35, 40)):
        c, d = (('red', 'yellow'), ('blue', 'white'), ('green', 'orange'))[k]
        for z in range(14, 18):
            for y in range(6, 9): b.set(x, y, z, (c if (z + y) % 2 else d) + '_wool')
        b.fill(x, 9, 13, x, 9, 18, 'stripped_spruce_log[axis=z]'); b.fill(x, 5, 13, x, 8, 13, 'spruce_fence'); b.fill(x, 5, 18, x, 8, 18, 'spruce_fence')
    for x, z, s in ((45, 14, 'loom[facing=west]'), (45, 15, 'loom[facing=west]'), (45, 17, 'loom[facing=west]'), (46, 9, 'loom[facing=west]'), (27, 13, 'white_wool'), (27, 14, 'white_wool'), (27, 15, 'light_gray_wool'), (28, 14, 'white_wool'), (27, 19, 'pink_wool'), (28, 19, 'magenta_wool'), (32, 16, 'purple_wool'), (33, 16, 'pink_wool'), (37, 15, 'cyan_wool'), (38, 15, 'light_blue_wool'), (43, 19, 'lime_wool'), (44, 19, 'yellow_wool')): b.set(x, 5, z, s)
    b.set(27, 6, 14, 'white_wool'); b.set(45, 6, 14, 'red_wool'); b.set(33, 6, 16, 'pink_carpet'); b.set(37, 6, 15, 'cyan_wool')
    carpet(b, 42, 12, 44, 17, 5, 'red', 'orange'); carpet(b, 36, 13, 39, 18, 5, 'light_blue', 'blue'); carpet(b, 31, 13, 34, 18, 5, 'magenta', 'pink')
    for i, x in enumerate((28, 32, 44, 46)): b.set(x, 8, 4, None)
    for x in (31, 38, 44):
        for z in (8, 15): lamp(b, x, 10, z, 'lantern', 1)
    for x in range(28, 48, 4): b.set(x, 10, 19, 'ochre_froglight')

def kitchens(b):
    b.fill(49, 4, 4, 62, 4, 20, lambda x, y, z: 'white_terracotta' if (x // 2 + z // 2) % 2 else 'orange_terracotta')
    # the wall of cookers: one furnace too many is nobody's business
    kinds = ['furnace', 'furnace', 'smoker', 'furnace', 'blast_furnace']
    for x in range(49, 63):
        for y in (5, 7):
            if R.random() < .88: b.set(x, y, 4, '%s[facing=south,lit=%s]' % (kinds[(x + y) % 5], str(R.random() < .35).lower()))
        b.set(x, 6, 4, 'smooth_quartz_slab[type=top]'); b.set(x, 8, 4, 'smooth_quartz_slab[type=top]'); b.set(x, 9, 4, pick('barrel[facing=south]', 'barrel[facing=up]', 'bricks', 'bricks'))
    # islands
    for (x0, z0), k in (((51, 8), 0), ((56, 8), 1), ((51, 13), 2), ((56, 13), 3)):
        w = ('bricks', 'red_terracotta', 'cyan_terracotta', 'yellow_terracotta')[k]
        b.fill(x0, 5, z0, x0 + 3, 5, z0 + 1, w); b.set(x0, 5, z0 + 1, 'furnace[facing=south,lit=%s]' % str(k % 2 == 0).lower()); b.set(x0 + 1, 5, z0 + 1, 'smoker[facing=south]'); b.set(x0 + 3, 5, z0, 'water_cauldron[level=3]'); b.set(x0 + 2, 5, z0, 'crafting_table'); b.set(x0 + 2, 5, z0 + 1, 'barrel[facing=south]')
        b.set(x0, 6, z0, ('potted_cactus', 'cake', 'flower_pot', candle('orange'))[k]); b.set(x0 + 1, 6, z0 + 1, ('decorated_pot', 'decorated_pot', 'lantern', 'cauldron')[k])
        for dx in (0, 3): b.set(x0 + dx, 8, z0, 'chain'); b.set(x0 + dx, 9, z0, 'chain'); b.set(x0 + dx, 10, z0, 'chain'); b.set(x0 + dx, 7, z0, 'lantern[hanging=true]') if dx else b.set(x0 + dx, 7, z0, 'cauldron') if False else None
        b.set(x0 + 3, 8, z0, 'chain'); b.set(x0 + 3, 7, z0, None); b.set(x0 + 3, 8, z0, 'lantern[hanging=true]'); b.fill(x0, 8, z0, x0, 10, z0, None)
    for z, s in ((6, 'cauldron'), (7, 'cauldron'), (12, 'furnace[facing=west]'), (13, 'furnace[facing=west,lit=true]'), (14, 'smoker[facing=west]')): b.set(62, 5, z, s)
    b.set(62, 6, 6, 'cauldron'); b.set(62, 6, 13, 'furnace[facing=west]'); b.set(49, 5, 13, 'composter'); b.set(49, 5, 14, 'crafting_table'); b.set(49, 5, 15, 'crafting_table'); b.set(49, 6, 15, 'barrel[facing=up]'); b.set(49, 5, 18, 'decorated_pot'); b.set(49, 5, 19, 'decorated_pot'); b.set(50, 5, 19, 'decorated_pot'); b.set(61, 5, 19, 'cauldron'); b.set(62, 5, 20, 'decorated_pot')
    for x in (52, 58):
        for z in (6, 11, 17): coffer(b, x, 10, z)
    for z in range(8, 15): b.set(62, 7, z, 'smooth_quartz_slab[type=top]'); R.random() < .85 and b.set(62, 8, z, pick('decorated_pot', 'cauldron', 'flower_pot', 'barrel[facing=west]', 'decorated_pot'))
    for z in range(12, 19): b.set(49, 7, z, 'smooth_quartz_slab[type=top]'); R.random() < .85 and b.set(49, 8, z, pick('potted_red_tulip', 'decorated_pot', candle('orange', 3), 'flower_pot', 'barrel[facing=east]'))
    for z in list(range(4, 8)) + list(range(12, 20)): b.set(48, 5, z, 'cyan_terracotta' if z % 2 else 'white_terracotta'); b.set(48, 6, z, 'white_terracotta' if z % 2 else 'cyan_terracotta')
    # the passage to the stock room below the stairs
    for x, z, s in ((64, 20, 'barrel[facing=up]'), (65, 20, 'barrel[facing=up]'), (64, 21, 'barrel[facing=east]'), (69, 21, 'spruce_planks'), (68, 21, 'spruce_planks'), (69, 20, 'spruce_planks')): b.set(x, 5, z, s)
    b.set(69, 6, 21, 'oak_planks'); b.set(65, 6, 20, 'cauldron')

def words(b):
    b.fill(26, 4, 22, 36, 4, 41, lambda x, y, z: 'dark_oak_planks' if (x - 26) % 5 == 0 or (z - 22) % 5 == 0 else 'oak_planks')
    bk = lambda *a: pick('bookshelf', 'bookshelf', 'bookshelf', 'chiseled_bookshelf[facing=%s,slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true,slot_4_occupied=true]' % a[0])
    for z0, z1 in ((22, 28), (36, 41)):
        for z in range(z0, z1 + 1):
            for y in range(5, 9):
                if R.random() < .94 or y < 6: b.set(26, y, z, bk('east'))
            b.set(26, 9, z, 'dark_oak_slab[type=bottom]')
    # cases across the room, open below for crawling
    for z, x0, x1 in ((25, 29, 32), (29, 30, 34), (34, 29, 33), (38, 30, 34)):
        for x in range(x0, x1 + 1):
            b.set(x, 5, z, 'bookshelf' if x not in (x0 + 1, x1 - 1) else None); b.set(x, 6, z, bk('south')); b.set(x, 7, z, bk('south') if x % 3 else pick('lectern[facing=south]', 'potted_fern', None)); b.set(x, 8, z, 'bookshelf' if (x + z) % 4 else None)
    for x, z, s in ((28, 31, 'cartography_table'), (28, 32, 'lectern[facing=east]'), (35, 23, 'lectern[facing=south]'), (33, 23, 'lectern[facing=south]'), (31, 23, 'lectern[facing=south]'), (35, 40, 'cartography_table'), (34, 40, 'bookshelf'), (29, 41, 'bookshelf'), (30, 41, 'bookshelf'), (35, 33, 'bookshelf'), (35, 32, 'cartography_table'), (28, 36, 'bookshelf'), (28, 40, 'lectern[facing=north]'), (36, 25, 'chest[facing=west]')): b.set(x, 5, z, s)
    b.set(30, 6, 41, 'bookshelf'); b.set(35, 6, 33, 'potted_blue_orchid'); b.set(28, 6, 36, candle('green')); carpet(b, 29, 30, 34, 33, 5, 'green', 'brown'); seat(b, 31, 5, 32, 'south', 'dark_oak_stairs'); seat(b, 33, 5, 32, 'south', 'dark_oak_stairs')
    for x, z in ((30, 27), (33, 31), (30, 36), (34, 40), (28, 23), (34, 24)): lamp(b, x, 10, z, 'lantern', 1)

def luggage(b):
    b.fill(59, 4, 22, 69, 4, 41, lambda x, y, z: 'red_terracotta' if 29 <= z <= 34 and (z in (29, 34) or (x + z) % 2) else 'white_terracotta' if (x + z) % 2 else 'smooth_sandstone')
    ch = lambda f: pick('chest[facing=%s]' % f, 'chest[facing=%s]' % f, 'trapped_chest[facing=%s]' % f, 'barrel[facing=%s]' % f, 'barrel[facing=up]')
    for z0, z1 in ((22, 26), (38, 41)): shelf(b, line(69, z0, 69, z1), G, [ch('west') for _ in range(5)], ['chest[facing=west]', 'barrel[facing=west]', 'brown_shulker_box', 'red_shulker_box'], ['barrel[facing=west]', 'chest[facing=west]'], 'spruce_slab[type=top]', 'spruce_trapdoor[half=top]')
    tr = ['chest[facing=%s]', 'trapped_chest[facing=%s]', 'barrel[facing=%s]', 'chest[facing=%s]']
    for cells, f in ((line(59, 22, 59, 25), 'east'), (line(59, 38, 59, 41), 'east'), (line(62, 41, 66, 41), 'north')): shelf(b, cells, G, [q % f for q in tr], ['red_shulker_box', 'brown_shulker_box', 'cyan_shulker_box', 'orange_shulker_box'], ['barrel[facing=%s]' % f, 'chest[facing=%s]' % f], 'spruce_slab[type=top]', 'spruce_trapdoor[half=top]')
    # suitcase mountains left and right of the release lane
    for x, z, h in ((61, 24, 2), (62, 24, 3), (63, 24, 2), (62, 25, 1), (61, 25, 1), (65, 26, 2), (66, 26, 1), (62, 38, 2), (63, 38, 3), (64, 38, 1), (63, 39, 2), (62, 39, 1), (66, 37, 2), (66, 38, 1), (60, 40, 1)):
        for y in range(h): b.set(x, 5 + y, z, ch('south' if z < 30 else 'north') if y else pick('barrel[facing=up]', 'barrel[facing=south]', 'spruce_planks', 'barrel[facing=up]'))
    for x, z, c in ((60, 26, 'red'), (64, 25, 'cyan'), (67, 24, 'brown'), (60, 37, 'orange'), (65, 39, 'cyan'), (67, 40, 'red'), (61, 41, 'brown')): b.set(x, 5, z, c + '_shulker_box')
    b.set(67, 5, 28, 'ender_chest[facing=west]'); b.set(60, 5, 28, 'potted_fern'); b.set(60, 5, 35, 'potted_fern')
    for x in (61, 66):
        for z in (24, 32, 39): coffer(b, x, 10, z, 'ochre_froglight', 'spruce_trapdoor')

def atrium(b):
    for x, z in line(38, 22, 57, 41):
        d = math.hypot(x + .5 - 48, z + .5 - 32); a = math.degrees(math.atan2(z + .5 - 32, x + .5 - 48)) % 45
        b.set(x, 4, z, 'yellow_terracotta' if d < 3.4 else COP if d < 4.4 else ('dark_prismarine' if 14 < a < 31 else 'smooth_quartz') if d < 6.6 else 'gold_block' if d < 7.2 and False else 'white_terracotta' if d < 9.2 and (x + z) % 2 else 'calcite' if d < 9.2 else 'dark_prismarine' if d < 10.2 else 'smooth_sandstone')
    # planters and benches between the escalators
    for x0, z0 in ((39, 37), (53, 23)):
        planter(b, x0, z0, x0 + 2, z0 + 2, 5, ['azalea', 'flowering_azalea', 'fern', 'pink_tulip', 'white_tulip', 'oxeye_daisy']); b.fill(x0 + 1, 5, z0 + 1, x0 + 1, 8, z0 + 1, 'stripped_birch_log')
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for y in (8, 9):
                    if (dx or dz or y == 9) and R.random() < .86: b.set(x0 + 1 + dx, y, z0 + 1 + dz, 'flowering_azalea_leaves[persistent=true]' if R.random() < .4 else 'birch_leaves[persistent=true]')
    for x, z, f in ((42, 38, 'west'), (42, 39, 'west'), (52, 24, 'east'), (52, 25, 'east'), (43, 36, 'north'), (53, 27, 'north'), (54, 27, 'north'), (39, 36, 'south'), (40, 36, 'south')): seat(b, x, 5, z, f, 'birch_stairs')
    for x, z in ((43, 41), (52, 41), (43, 22), (52, 22), (38, 28), (38, 35), (57, 28), (57, 35)): b.set(x, 5, z, 'decorated_pot'); b.set(x, 6, z, pick('potted_fern', 'potted_azalea_bush', 'potted_white_tulip')) if R.random() < .6 else None
    for x, z in ((40, 29), (56, 36), (45, 39), (51, 25)): b.set(x, 5, z, 'quartz_pillar'); b.set(x, 6, z, 'lantern')
    b.fill(47, 4, 31, 48, 4, 32, 'ochre_froglight')
    # light around Gerald, who would otherwise stand in the dusk
    for y in (9, 14, 19, 23):
        for x, z in ((44, 32), (52, 32), (48, 28), (48, 37)): b.set(x, y, z, 'light[level=15]')
    # glass roof
    for x, z in line(38, 22, 57, 41):
        rib = x in (38, 43, 47, 48, 52, 57) or z in (22, 27, 31, 32, 36, 41); b.set(x, 26 + (min(x - 38, 57 - x, z - 22, 41 - z) >= 4) , z, COP if rib else 'glass')
    b.walls(42, 26, 26, 53, 26, 37, COP); b.walls(37, 26, 21, 58, 26, 42, COP)

def beauty(b):
    b.fill(26, 4, 43, 69, 4, 59, lambda x, y, z: 'pink_terracotta' if (x - z) % 6 == 0 or (x + z) % 6 == 0 else 'white_terracotta' if (x + z) % 2 else 'calcite')
    b.fill(45, 4, 43, 50, 4, 59, lambda x, y, z: 'gold_block' if x in (45, 50) and z % 4 == 0 else 'red_terracotta' if x in (45, 50) else 'red_concrete'); carpet(b, 46, 43, 49, 59, 5, 'red')
    smalls = [candle('pink'), candle('magenta', 4), 'brewing_stand', 'amethyst_cluster[facing=up]', 'end_rod', 'flower_pot', candle('white', 2), 'potted_pink_tulip', 'medium_amethyst_bud[facing=up]']
    def counter(x0, z0, x1, z1, g):
        for x, z in line(x0, z0, x1, z1):
            edge = x in (x0, x1) or z in (z0, z1)
            if edge: b.set(x, 5, z, g if (x + z) % 3 else 'amethyst_block'); R.random() < .75 and b.set(x, 6, z, pick(*smalls))
        b.set(x0, 5, (z0 + z1) // 2, None); b.set(x0, 6, (z0 + z1) // 2, None)
    counter(29, 45, 33, 48, 'pink_stained_glass'); counter(37, 46, 42, 49, 'magenta_stained_glass'); counter(54, 46, 59, 49, 'light_blue_stained_glass'); counter(63, 44, 67, 47, 'pink_stained_glass')
    counter(30, 51, 35, 54, 'white_stained_glass'); counter(61, 51, 66, 54, 'magenta_stained_glass')
    for x, z in ((31, 46), (39, 47), (40, 47), (56, 47), (57, 47), (65, 45), (32, 52), (33, 52), (63, 52), (64, 52)): b.set(x, 5, z, 'purpur_pillar'); b.set(x, 6, z, pick('amethyst_block', 'budding_amethyst', 'pink_glazed_terracotta', 'magenta_glazed_terracotta')); b.set(x, 7, z, pick('amethyst_cluster[facing=up]', 'end_rod', candle('pink'), 'brewing_stand'))
    # the round perfume tower under the clock
    for x, z, h in ((39, 52, 2), (40, 52, 3), (41, 52, 2), (40, 51, 2), (40, 53, 2), (55, 52, 2), (56, 52, 3), (57, 52, 2), (56, 51, 2), (56, 53, 2)):
        for y in range(h): b.set(x, 5 + y, z, pick('pink_concrete', 'magenta_concrete', 'white_concrete', 'purpur_block', 'pink_wool'))
        b.set(x, 5 + h, z, pick(*smalls))
    for x, z, s in ((26, 44, 'pink_wool'), (26, 45, 'pink_wool'), (26, 54, 'chest[facing=east]'), (27, 55, 'pink_concrete'), (28, 55, 'white_concrete'), (69, 53, 'magenta_concrete'), (69, 54, 'pink_concrete'), (69, 43, 'potted_pink_tulip'), (36, 55, 'potted_allium'), (59, 55, 'potted_allium'), (44, 55, 'potted_azalea_bush'), (51, 55, 'potted_azalea_bush'), (68, 56, 'purpur_block'), (52, 44, 'pink_concrete')): b.set(x, 5, z, s)
    b.set(26, 6, 44, 'pink_wool'); b.set(69, 6, 53, 'white_concrete')
    # windows: three small stories and one of plain cubes
    w = [(28, 58, 'red_wool'), (29, 58, 'white_wool'), (31, 58, 'red_wool'), (32, 59, 'chest[facing=north]'), (30, 59, 'white_wool'), (36, 58, 'pumpkin'), (37, 59, 'hay_block'), (39, 58, 'hay_block'), (40, 59, 'pumpkin'), (40, 58, 'jack_o_lantern[facing=south]'), (55, 59, 'light_blue_concrete'), (56, 58, 'white_concrete'), (58, 58, 'yellow_concrete'), (59, 59, 'light_blue_concrete'), (59, 58, 'red_concrete'), (63, 58, 'bookshelf'), (64, 59, 'bookshelf'), (66, 58, 'note_block'), (67, 59, 'jukebox'), (67, 58, 'bookshelf')]
    for x, z, s in w: b.set(x, 6, z, s)
    for x, z, s in ((29, 58, 'white_wool'), (30, 59, candle('red')), (37, 59, 'potted_dandelion'), (59, 59, 'white_concrete'), (55, 59, 'yellow_concrete'), (64, 59, 'potted_fern')): b.set(x, 7, z, s)
    for x0 in (29, 37, 56, 64): b.set(x0 + 1, 5, 56, 'birch_stairs[facing=south]')
    for x in (30, 38, 57, 65):
        for z in (47, 53): coffer(b, x, 10, z, 'pearlescent_froglight')
    for z in (45, 55): lamp(b, 47, 10, z, 'lantern', 1); lamp(b, 48, 10, z, 'lantern', 1)

# ---- staff wing ----
SHUT = ['GGGGGGGG', 'WWRRRRWW', 'WWRWWRWW', 'YKYKYKYK']
def security(b):
    """The hunters wait here. Full blocks on every side, two shutters."""
    b.fill(71, 4, 26, 82, 4, 37, 'smooth_stone'); b.walls(70, 4, 26, 82, 10, 37, 'stone_bricks'); b.fill(70, 10, 26, 82, 10, 37, 'gray_concrete'); b.fill(71, 5, 27, 81, 5, 36, None)
    b.fill(70, 5, 26, 70, 9, 37, lambda x, y, z: 'quartz_bricks' if y > 5 else 'smooth_sandstone')
    key = {'G': 'light_gray_concrete', 'W': 'white_concrete', 'R': 'red_concrete', 'Y': 'yellow_concrete', 'K': 'black_concrete'}
    paint(b, line(70, 28, 70, 35), 8, SHUT, key); b.fill(70, 9, 27, 70, 9, 36, 'red_concrete')
    paint(b, line(74, 26, 77, 26), 8, ['GGGG', 'WWWW', 'GGGG', 'YKYK'], key)
    # inside: lockers, monitors, a very long tea break
    for z in range(28, 36): b.set(81, 5, z, 'iron_trapdoor') if False else None
    for z in (28, 29, 30, 31): b.set(81, 5, z, 'barrel[facing=west]'); b.set(81, 6, z, 'barrel[facing=west]')
    for z in range(32, 37): b.set(81, 5, z, 'polished_andesite'); b.set(81, 7, z, 'black_concrete'); b.set(81, 8, z, 'black_concrete')
    for z in (32, 34, 36): b.set(81, 7, z, 'light_blue_concrete'); b.set(81, 8, z, 'cyan_concrete')
    b.set(81, 6, 33, 'lever[face=floor,facing=west]'); b.set(81, 6, 35, 'potted_cactus'); seat(b, 79, 5, 34, 'west', 'dark_oak_stairs'); b.set(80, 5, 36, 'cake') if False else b.set(78, 5, 36, 'crafting_table'); b.set(78, 6, 36, 'cake[bites=5]'); b.set(77, 5, 36, 'dark_oak_stairs[facing=east]')
    b.set(71, 5, 27, 'chest[facing=south]'); b.set(72, 5, 27, 'barrel[facing=up]'); b.set(80, 5, 27, 'jukebox'); b.fill(73, 4, 30, 77, 4, 33, 'red_concrete'); b.fill(74, 4, 31, 76, 4, 32, 'gray_concrete')
    for x in (73, 78):
        for z in (29, 34): b.set(x, 9, z, 'ochre_froglight')

def stock(b):
    # corridor walls beside the office
    b.fill(83, 5, 26, 83, 9, 37, None)
    for z in (26, 37): b.fill(83, 8, z, 87, 10, z, 'stone_bricks')
    cr = ['oak_planks', 'spruce_planks', 'birch_planks', 'bamboo_mosaic', 'bamboo_planks', 'packed_mud', 'barrel[facing=up]', 'white_concrete']
    def pallet(x, z, h, s=None, w=2):
        for dx, dz in line(0, 0, w - 1, 1): b.set(x + dx, 5, z + dz, 'spruce_slab[type=bottom]')
        for dx, dz in line(0, 0, w - 1, 1):
            n = max(0, h - (R.random() < .3)) 
            for y in range(n): b.set(x + dx, 6 + y, z + dz, s or pick(*cr))
    # high racking along the north and east wall
    for x in range(72, 87):
        post = x in (72, 77, 82, 86)
        for z in (4, 5):
            if post: b.fill(x, 5, z, x, 9, z, 'iron_bars')
            else:
                for y in (5, 7): R.random() < .82 and b.set(x, y, z, pick(*cr)); 
                b.set(x, 6, z, 'spruce_slab[type=top]'); b.set(x, 8, z, 'spruce_trapdoor[half=top,facing=south]'); R.random() < .5 and b.set(x, 9, z, pick('barrel[facing=south]', 'white_concrete', 'oak_planks'))
    for z in range(8, 25):
        if z % 5 == 0: b.fill(87, 5, z, 87, 9, z, 'iron_bars'); continue
        b.set(87, 5, z, pick(*cr)); b.set(87, 6, z, 'spruce_slab[type=top]'); R.random() < .8 and b.set(87, 7, z, pick('barrel[facing=west]', 'oak_planks', 'chest[facing=west]')); b.set(87, 8, z, 'spruce_slab[type=top]')
    for x, z, h in ((72, 8, 2), (72, 11, 1), (75, 8, 1)): pallet(x, z, h)
    # sorting carousel: a ring of belt round a crate island (the turning part is scenery)
    cx, cz = 80, 15
    for x, z in line(cx - 5, cz - 5, cx + 4, cz + 4):
        d = math.hypot(x + .5 - cx, z + .5 - cz)
        if d < 2: b.set(x, 5, z, pick('oak_planks', 'spruce_planks', 'birch_planks')); d < 1 and b.set(x, 6, z, pick('oak_planks', 'white_concrete'))
    pallet(73, 21, 2, 'bamboo_mosaic'); pallet(76, 22, 1); pallet(84, 21, 2, None); b.set(72, 5, 15, 'spruce_planks'); b.set(72, 5, 16, 'spruce_planks'); b.set(72, 6, 15, 'oak_planks'); b.set(79, 5, 24, 'barrel[facing=up]'); b.set(80, 5, 24, 'barrel[facing=up]')
    for x in (74, 80, 85):
        for z in (7, 13, 19): tubes(b, x, x + 2, 10, z) if x < 85 else tubes(b, 84, 86, 10, z)
    for z in (28, 34): tubes(b, 84, 86, 10, z)
    for z, s in ((28, 'barrel[facing=west]'), (29, 'barrel[facing=west]'), (31, 'white_concrete'), (32, 'white_concrete'), (34, 'cauldron'), (35, 'water_cauldron[level=1]')): b.set(87, 5, z, s)
    b.set(87, 6, 28, 'barrel[facing=west]'); b.set(83, 5, 30, 'spruce_planks'); b.set(83, 5, 31, 'oak_planks'); b.set(83, 6, 31, 'oak_planks'); b.set(83, 5, 35, 'barrel[facing=up]')
    # loading bay: a sunken ramp, a lorry to crawl under, the closed outer shutter
    b.fill(78, 4, 48, 86, 4, 59, None); b.fill(78, 3, 48, 86, 3, 59, 'gray_concrete'); b.set(82, 3, 59, 'sea_lantern'); b.set(86, 3, 49, 'sea_lantern')
    for z in range(48, 60): b.set(87, 4, z, 'yellow_concrete' if z % 2 else 'black_concrete')
    for x in range(78, 87): b.set(x, 4, 47, 'yellow_concrete' if x % 2 else 'black_concrete')
    for z in range(48, 60): b.set(77, 4, z, 'yellow_concrete' if z % 2 else 'black_concrete')
    b.fill(78, 4, 48, 78, 4, 50, 'smooth_stone_slab') ; b.fill(78, 4, 56, 78, 4, 58, 'smooth_stone_slab')
    b.fill(79, 4, 60, 86, 8, 60, lambda x, y, z: 'light_gray_concrete' if y % 2 else 'white_concrete')
    # lorry body x 80..84, z 48..58
    b.set(86, 4, 54, 'smooth_stone')
    for z in (49, 55, 56): b.set(80, 4, z, 'black_concrete'); b.set(84, 4, z, 'black_concrete')
    b.fill(80, 5, 48, 84, 5, 57, 'smooth_quartz_slab[type=bottom]')
    b.fill(80, 6, 50, 80, 8, 57, 'white_concrete'); b.fill(84, 6, 50, 84, 8, 57, 'white_concrete'); b.fill(80, 9, 48, 84, 9, 57, 'cyan_concrete'); b.fill(80, 6, 58, 84, 8, 58, 'cyan_concrete'); b.fill(81, 7, 58, 83, 8, 58, 'light_blue_stained_glass'); b.fill(80, 5, 58, 84, 5, 58, 'cyan_concrete')
    b.fill(80, 6, 50, 80, 6, 57, 'cyan_concrete'); b.fill(84, 6, 50, 84, 6, 57, 'cyan_concrete'); b.fill(80, 6, 48, 80, 8, 49, None); b.fill(84, 6, 48, 84, 8, 49, None); b.fill(80, 9, 48, 84, 9, 49, None); b.fill(81, 6, 57, 83, 8, 57, 'white_concrete')
    for x, y, z, s in ((81, 6, 56, 'oak_planks'), (81, 7, 56, 'oak_planks'), (82, 6, 56, 'white_concrete'), (83, 6, 55, 'barrel[facing=up]'), (81, 6, 54, 'spruce_planks'), (83, 6, 53, 'oak_planks')): b.set(x, y, z, s)
    b.set(82, 8, 53, 'pearlescent_froglight')
    # dock floor
    for x, z, h, s in ((72, 40, 2, None), (75, 40, 1, None), (72, 53, 2, 'packed_mud'), (75, 50, 2, None), (72, 47, 1, 'bamboo_planks'), (76, 58, 1, 'white_concrete'), (72, 57, 1, None), (79, 39, 2, None), (84, 42, 1, 'oak_planks')): pallet(x, z, h, s)
    for x, z, s in ((71, 45, 'cauldron'), (71, 44, 'composter'), (71, 43, 'composter[level=5]'), (76, 55, 'barrel[facing=up]'), (76, 56, 'barrel[facing=up]'), (75, 56, 'barrel[facing=west]'), (87, 5, 'air'), (74, 47, 'spruce_planks'), (86, 38, 'white_concrete'), (87, 38, 'white_concrete'), (87, 39, 'oak_planks'), (87, 44, 'spruce_planks'), (87, 45, 'spruce_planks')):
        if s != 'air': b.set(x, 5, z, s)
    b.set(76, 6, 55, 'barrel[facing=up]'); b.set(87, 6, 38, 'white_concrete'); b.set(87, 6, 45, 'spruce_planks')
    for x in (73, 78, 84):
        for z in (41, 46, 52, 57): tubes(b, x, x + 1, 10, z)

def tunnels(b):
    """Service tunnel one block below the floors, one high. Every mouth is two cells long so that everybody can climb out."""
    run = line(20, 24, 84, 24) + line(66, 24, 66, 44) + line(84, 24, 84, 41) + line(33, 10, 33, 24)
    for x, z in run:
        if (x, z) not in (): b.set(x, 3, z, None); b.set(x, 2, z, pick('stone_bricks', 'cobblestone', 'stone_bricks', 'cracked_stone_bricks'))
    def mouth(x, z, dx, dz):
        b.set(x, 3, z, None); b.set(x, 4, z, None); b.set(x, 5, z, None); b.set(x + dx, 3, z + dz, 'polished_andesite'); b.fill(x + dx, 4, z + dz, x + dx, 7, z + dz, None) # a standing seeker has to fit on the step
    MOUTHS = [(20, 24, 0, 1), (31, 24, 0, 1), (60, 24, 0, 1), (75, 24, 0, -1), (84, 41, 0, 1), (66, 44, 0, 1), (33, 10, 0, -1)]
    for m in MOUTHS: mouth(*m)
    b.set(60, 5, 26, None)
    for x, z in ((81, 24), (45, 24), (52, 24), (66, 33), (84, 32), (28, 24), (71, 24), (33, 17)): b.set(x, 2, z, 'sea_lantern')
    for x, z, s in ((40, 23, 'barrel[facing=up]'), (56, 25, 'barrel[facing=up]'), (67, 30, 'spruce_planks'), (65, 38, 'oak_planks'), (85, 30, 'cobweb'), (34, 14, 'red_wool'), (25, 25, 'melon'), (78, 25, 'barrel[facing=up]')): b.set(x, 3, z, s)

# ---- first floor ----
def toys(b):
    Y = F1
    b.fill(26, 11, 4, 62, 11, 20, lambda x, y, z: ['red', 'yellow', 'light_blue', 'lime'][(x // 3 + z // 3 * 2) % 4] + '_concrete' if (x // 3 + z // 3) % 2 else 'white_concrete')
    # air duct behind the wall
    b.set(25, 14, 10, 'sea_lantern'); b.set(25, 14, 17, 'sea_lantern'); b.fill(26, Y, 5, 62, Y + 3, 5, lambda x, y, z: 'white_concrete' if (x + y) % 2 else 'light_blue_concrete'); b.fill(26, Y + 1, 4, 62, Y + 3, 4, 'smooth_stone')
    for x in (28, 37, 46, 54, 61): b.set(x, Y, 5, None)
    b.set(37, Y, 5, 'iron_trapdoor[facing=west,open=true]'); b.set(54, Y, 5, 'iron_trapdoor[facing=west,open=true]')
    for x in (33, 42, 50, 58): b.set(x, 11, 4, 'sea_lantern')
    # shelves of boxed things on the wall
    big = ['note_block', 'jukebox', 'target', 'piston[facing=up]', 'sticky_piston[facing=up]', 'slime_block', 'observer[facing=south]', 'redstone_lamp[lit=true]']
    for x0, x1 in ((29, 36), (47, 53)): shelf(b, line(x0, 6, x1, 6), Y, big, ['creeper_head', 'skeleton_skull', 'zombie_head', 'slime_block', 'bell', 'note_block', 'piglin_head'], ['red_concrete', 'yellow_concrete', 'blue_concrete', 'lime_concrete'])
    # castle of coloured cubes with a small gate
    bx = lambda x, y, z: pick('red', 'yellow', 'blue', 'lime', 'orange', 'white', 'light_blue') + '_concrete'
    b.walls(38, Y, 11, 45, Y + 1, 17, bx); b.fill(38, Y + 2, 11, 45, Y + 2, 11, None)
    for x, z in ((38, 11), (45, 11), (38, 17), (45, 17)): b.fill(x, Y, z, x, Y + 3, z, bx); b.set(x, Y + 4, z, 'redstone_lamp[lit=true]')
    for x in range(39, 45, 2): b.set(x, Y + 2, 11, bx(0, 0, 0)); b.set(x, Y + 2, 17, bx(0, 0, 0))
    b.fill(41, Y, 17, 42, Y + 2, 17, None); b.fill(45, Y, 13, 45, Y + 2, 14, None); b.set(40, Y, 13, 'slime_block'); b.set(41, Y, 13, 'target'); b.set(43, Y, 15, 'red_concrete'); b.set(40, Y, 12, 'chest[facing=south]')
    # ball pit: low glass rim, wool balls
    b.walls(48, Y, 13, 54, Y, 18, 'light_blue_stained_glass')
    for x, z in line(49, 14, 53, 17):
        if R.random() < .6: b.set(x, Y, z, pick('red', 'yellow', 'lime', 'light_blue', 'magenta', 'orange') + '_wool')
    b.set(48, Y, 16, 'birch_slab') ; b.set(51, Y, 13, 'birch_slab')
    # towers and loose bricks
    for x, z, h in ((30, 11, 4), (31, 11, 2), (30, 12, 1), (34, 9, 1), (34, 10, 3), (47, 9, 2), (46, 9, 1), (57, 8, 3), (58, 8, 2), (57, 9, 1), (59, 19, 2), (60, 19, 1), (28, 18, 2), (29, 18, 1), (37, 19, 1), (47, 19, 1), (36, 12, 1)):
        for y in range(h): b.set(x, Y + y, z, bx(0, 0, 0))
    # train set on a table and along the floor
    b.fill(32, Y, 15, 36, Y, 18, 'birch_slab[type=top]')
    for x in range(32, 37):
        for z in (15, 18): b.set(x, Y + 1, z, 'rail[shape=east_west]' if x not in (32, 36) else 'rail[shape=%s]' % {(32, 15): 'south_east', (36, 15): 'south_west', (32, 18): 'north_east', (36, 18): 'north_west'}[(x, z)])
    for z in (16, 17):
        for x in (32, 36): b.set(x, Y + 1, z, 'rail[shape=north_south]')
    b.set(34, Y + 1, 16, 'moss_block'); b.set(34, Y + 1, 17, 'lantern'); b.set(33, Y + 1, 17, 'potted_oak_sapling'); b.set(35, Y + 1, 16, 'red_concrete')
    for x, z, s in ((26, 8, 'target'), (26, 9, 'target'), (26, 10, 'note_block'), (26, 14, 'jukebox'), (26, 15, 'note_block'), (62, 8, 'slime_block'), (61, 8, 'slime_block'), (62, 16, 'piston[facing=up]'), (41, 7, 'creeper_head[rotation=0]')): b.set(x, Y, z, s)
    b.set(26, Y + 1, 8, 'target'); b.set(26, Y + 1, 15, 'creeper_head[rotation=12]')
    for x in (32, 44, 53): coffer(b, x, 17, 19, 'pearlescent_froglight')

def pattern(kind, a, c, e=None):
    e = e or a
    return {'stripes': lambda u, y: a if u % 2 else c, 'wide': lambda u, y: a if u // 2 % 2 else c, 'check': lambda u, y: a if (u + y) % 2 else c, 'bands': lambda u, y: [c, a, e, c][y % 4],
            'diamond': lambda u, y: a if (u + y) % 4 == 0 or (u - y) % 4 == 0 else c, 'split': lambda u, y: 'white_concrete' if u % 3 == 1 and y % 3 == 1 else a if u < 6 else c, 'dado': lambda u, y: a if y < 13 else e if y == 13 else c}[kind]
def flat(b, x0, z0, x1, z1, wall, floor, gaps):
    """A show flat: four high walls without ceiling. gaps: door cells (x, z)."""
    Y = F1
    for x, z in line(x0 - 1, z0 - 1, x1 + 1, z0 - 1) + line(x0 - 1, z1 + 1, x1 + 1, z1 + 1) + line(x0 - 1, z0, x0 - 1, z1) + line(x1 + 1, z0, x1 + 1, z1):
        if z > 59 or x > 69 or x < 26: continue
        u = x - x0 if z in (z0 - 1, z1 + 1) else z - z0
        for y in range(Y, Y + 4):
            if (x, z) in gaps and y < Y + 3: b.set(x, y, z, None)
            elif (x, y, z) not in b.b or b.get(x, y, z)[0] != 'minecraft:glass': b.set(x, y, z, wall(u, y))
    b.fill(x0, 11, z0, x1, 11, z1, floor)
def living(b):
    Y = F1; wide = lambda x0, x1, z: line(x0, z, x1, z); con = lambda c: c + '_concrete'; gl = lambda c, f='south': '%s_glazed_terracotta[facing=%s]' % (c, f)
    b.fill(26, 11, 43, 69, 11, 59, 'spruce_planks'); b.fill(29, 11, 51, 69, 11, 53, lambda x, y, z: 'yellow_concrete' if z == 52 and x % 4 < 2 else 'light_gray_concrete' if (x + z) % 2 else 'smooth_quartz')
    # rows: A z 46..49 at the gallery, corridor z 51..53, B z 55..59 at the windows
    A, B_ = (46, 49), (55, 59)
    flat(b, 30, *[A[0]], 42, A[1], pattern('stripes', con('blue'), con('white')), 'dark_oak_planks', wide(35, 38, 45) + wide(32, 34, 50))
    flat(b, 44, A[0], 55, A[1], pattern('check', con('pink'), con('magenta')), 'white_wool', wide(48, 51, 45) + wide(52, 54, 50))
    flat(b, 57, A[0], 69, A[1], pattern('dado', con('black'), con('gray'), con('orange')), 'polished_blackstone', wide(61, 64, 45) + wide(58, 60, 50))
    flat(b, 30, B_[0], 42, B_[1], pattern('split', con('orange'), con('cyan')), 'birch_planks', wide(35, 37, 54) + line(43, 57, 43, 58))
    flat(b, 44, B_[0], 55, B_[1], pattern('diamond', gl('lime'), con('green')), 'moss_block', wide(48, 50, 54) + line(43, 57, 43, 58) + line(56, 57, 56, 58))
    flat(b, 57, B_[0], 69, B_[1], pattern('check', gl('yellow'), gl('red')), 'jungle_planks', wide(61, 63, 54) + line(56, 57, 56, 58))
    b.fill(29, 12, 43, 29, 15, 59, 'quartz_bricks'); b.fill(29, 12, 51, 29, 14, 53, None); b.fill(29, 12, 43, 29, 15, 44, None); b.fill(43, 12, 57, 43, 14, 58, None); b.fill(56, 12, 57, 56, 14, 58, None)
    S = lambda x, z, s, dy=0: b.set(x, Y + dy, z, s)
    # 1 the Admiral
    b.bed(41, Y, 47, 'blue_bed', 'north'); b.bed(40, Y, 47, 'white_bed', 'north'); S(42, 46, 'chest[facing=south]'); S(39, 46, 'chest[facing=south]'); S(30, 46, 'barrel[facing=up]'); S(30, 47, 'barrel[facing=up]'); S(30, 46, 'bell', 1); S(31, 46, 'barrel[facing=south]'); table(b, 33, 47, 34, 47, Y, 'dark_oak_fence', 'dark_oak_slab'); S(33, 47, 'lantern', 2); seat(b, 32, Y, 47, 'west', 'dark_oak_stairs'); S(42, 49, 'cartography_table'); S(30, 49, gl('blue')); S(31, 49, gl('blue')); S(39, 49, 'note_block'); carpet(b, 36, 47, 38, 48, Y, 'blue', 'white')
    # 2 Aunt Delia
    for x in (44, 45, 46): seat(b, x, Y, 46, 'north', 'cherry_stairs')
    S(55, 46, 'cherry_planks'); S(55, 46, 'potted_pink_tulip', 1); S(55, 47, 'cherry_planks'); S(55, 47, 'potted_allium', 1); S(44, 49, 'pink_wool'); S(45, 49, 'white_wool'); S(46, 49, 'pink_wool'); S(45, 49, 'white_wool', 1); S(50, 49, 'loom[facing=north]'); S(47, 46, 'potted_azalea_bush'); S(54, 49, None); S(53, 46, 'jukebox'); S(52, 46, 'cherry_planks'); S(52, 46, 'cake', 1); carpet(b, 46, 47, 49, 48, Y, 'pink', 'magenta')
    # 3 the Bachelor
    seat(b, 65, Y, 48, 'east', 'polished_blackstone_stairs'); b.fill(57, Y, 46, 60, Y, 46, 'black_concrete'); S(58, 46, 'jukebox'); S(59, 46, 'observer[facing=south]', 1); S(58, 46, 'observer[facing=south]', 1); S(57, 47, 'gray_wool'); b.bed(68, Y, 47, 'black_bed', 'north'); S(69, 46, 'barrel[facing=up]'); S(66, 46, 'cauldron'); S(69, 49, 'gray_concrete'); S(68, 49, 'gray_concrete'); S(69, 49, 'orange_concrete', 1); S(63, 49, 'cake[bites=6]') ; S(62, 49, 'gray_concrete')
    # 4 the Twins, mirrored
    b.bed(31, Y, 57, 'orange_bed', 'south'); b.bed(41, Y, 57, 'cyan_bed', 'south')
    for x, c in ((30, 'orange'), (42, 'cyan')): S(x, 58, con(c)); S(x, 58, 'lantern', 1); S(x, 55, 'chest[facing=south]'); S(x, 56, c + '_wool')
    S(33, 59, 'orange_concrete'); S(34, 59, 'orange_concrete'); S(33, 59, 'orange_wool', 1); S(39, 59, 'cyan_concrete'); S(38, 59, 'cyan_concrete'); S(39, 59, 'cyan_wool', 1); S(33, 55, 'note_block'); S(39, 55, 'note_block'); carpet(b, 34, 56, 35, 58, Y, 'orange'); carpet(b, 36, 56, 37, 58, Y, 'cyan')
    # 5 the Botanist
    for x, s in ((44, 'moss_block'), (45, 'azalea'), (46, 'flowering_azalea'), (54, 'azalea'), (55, 'moss_block')): S(x, 59, s)
    S(44, 59, 'potted_fern', 1); S(55, 59, 'potted_bamboo', 1); table(b, 48, 59, 51, 59, Y, 'jungle_fence', 'jungle_slab'); [S(48 + i, 59, FLOWERS[i + 2], 2) for i in (0, 1, 3)]; S(44, 55, 'composter[level=7]'); S(45, 55, 'composter[level=3]'); S(55, 55, 'green_concrete'); S(54, 55, 'green_concrete'); S(54, 55, 'potted_cactus', 1); S(52, 55, 'jungle_leaves[persistent=true]'); S(53, 55, 'jungle_leaves[persistent=true]'); S(47, 56, 'potted_oak_sapling')
    # 6 the Collector of pots
    for x in range(58, 70):
        if x not in (63, 64) and R.random() < .85: S(x, 59, 'decorated_pot[facing=north]')
    for z in (55, 56, 57): S(69, z, 'jungle_planks'); S(69, z, 'decorated_pot[facing=west]' if z != 56 else 'flower_pot', 1)
    S(58, 55, 'decorated_pot'); S(59, 55, 'decorated_pot'); S(58, 55, 'flower_pot', 1) if False else None; seat(b, 66, Y, 56, 'east', 'jungle_stairs'); S(66, 55, 'jungle_planks'); S(65, 55, 'barrel[facing=south]'); carpet(b, 60, 56, 64, 58, Y, 'yellow', 'red')
    # brooms under the stairs, corridor clutter
    for x, z, s in ((26, 59, 'barrel[facing=up]'), (27, 59, 'cauldron'), (28, 59, 'white_concrete'), (26, 58, 'barrel[facing=up]'), (26, 55, 'birch_planks'), (26, 54, 'birch_planks'), (28, 56, 'cauldron'), (47, 51, 'potted_fern'), (56, 53, 'potted_azalea_bush'), (69, 51, 'birch_planks'), (69, 52, 'birch_planks'), (69, 53, 'white_concrete'), (43, 52, 'barrel[facing=up]')): S(x, z, s)
    S(69, 51, 'birch_planks', 1); S(26, 59, 'barrel[facing=up]', 1)
    for x in (32, 38, 44, 49, 55, 61, 66):
        for z in (47, 52, 57): coffer(b, x, 17, z, 'ochre_froglight')
    coffer(b, 27, 17, 57)

def lamps(b):
    Y = F1
    b.fill(26, 11, 22, 36, 11, 41, lambda x, y, z: 'dark_oak_planks' if (x + z) % 2 else 'spruce_planks')
    kinds = ['lantern[hanging=true]', 'soul_lantern[hanging=true]', 'lantern[hanging=true]', 'sea_lantern', 'redstone_lamp[lit=true]', 'ochre_froglight', 'verdant_froglight']
    for x in range(27, 36, 2):
        for z in range(22, 42, 3):
            if (x + z) % 2 and 26 < z < 37 and x < 29: continue
            n = R.randint(0, 2); [b.set(x, 17 - i, z, 'chain') for i in range(n)]; b.set(x, 17 - n, z, kinds[(x * 3 + z) % 7])
    big = ['redstone_lamp[lit=true]', 'sea_lantern', 'shroomlight', 'glowstone', 'ochre_froglight', 'verdant_froglight', 'pearlescent_froglight', 'redstone_lamp']
    small = ['lantern', 'soul_lantern', 'end_rod', candle('white', 4), candle('yellow', 3), 'torch', 'lantern']
    shelf(b, line(26, 22, 26, 25), Y, big, small, big); shelf(b, line(26, 38, 26, 41), Y, big, small, big)
    for x0, z in ((29, 24), (30, 28), (29, 35), (30, 39)):
        shelf(b, line(x0, z, x0 + 4, z), Y, big, small, None, 'dark_oak_slab[type=top]', gap=.2)
    for x, z, s in ((36, 23, 'redstone_lamp'), (36, 24, 'redstone_lamp[lit=true]'), (36, 40, 'shroomlight'), (28, 32, 'jack_o_lantern[facing=west]'), (28, 33, 'jack_o_lantern[facing=west]'), (33, 32, 'campfire[lit=true]'), (32, 32, 'glowstone'), (36, 39, 'lantern'), (35, 26, 'soul_campfire[lit=true]')): b.set(x, Y, z, s)

def fashion(b):
    Y = F1
    b.fill(59, 11, 22, 69, 11, 41, lambda x, y, z: 'white_wool' if x >= 67 else 'red_terracotta' if (x + z) % 4 == 0 else 'smooth_sandstone')
    # fitting rooms: five cabins, curtains, holes from one to the next
    for i, z in enumerate((22, 26, 30, 34, 38)):
        b.fill(66, Y, z, 69, Y + 3, z, 'red_wool' if i % 2 else 'white_wool'); b.fill(66, Y, z + 1, 66, Y + 3, z + 3, None)
        b.set(66, Y + 3, z + 2, 'red_wool'); b.set(66, Y + 3, z + 1, 'red_wool'); b.set(66, Y + 3, z + 3, 'red_wool'); b.fill(66, Y, z + 1, 66, Y + 2, z + 1, 'red_wool' if i != 2 else 'white_wool')
        b.set(69, Y, z + 1, 'birch_slab'); b.set(69, Y, z + 3, pick('white_wool', 'red_wool', 'chest[facing=west]', 'pink_wool')); b.set(67, 17, z + 2, 'ochre_froglight')
        if i: b.set(68, Y, z, None)
    b.fill(66, Y, 41, 69, Y + 3, 41, 'white_wool')
    b.set(68, Y, 22, None)
    # racks: folded cloth on tables, clothes rails of banners
    st = ['white', 'red', 'black', 'light_blue', 'yellow', 'pink', 'gray', 'lime']
    for k, (x0, z0) in enumerate(((60, 24), (60, 27), (60, 35), (60, 38))):
        for i in range(4):
            c = st[(k * 2 + i) % 8]; b.set(x0 + i, Y, z0, 'birch_planks' if i % 3 else c + '_wool'); b.set(x0 + i, Y + 1, z0, c + ('_wool' if (i + k) % 3 else '_carpet'))
    for z, c in ((25, 'red'), (26, 'white')): b.set(64, Y, z, c + '_wool')
    for i, (x, z) in enumerate(((60, 30), (60, 33), (63, 31), (63, 32))): b.set(x, Y, z, st[i * 2] + '_banner[rotation=%d]' % (4 + i * 3))
    for x, z, s in ((64, 40, 'chest[facing=north]'), (63, 40, 'chest[facing=north]'), (60, 41, 'pink_wool'), (61, 41, 'white_wool'), (65, 36, 'birch_stairs[facing=south]'), (65, 28, 'white_concrete'), (65, 24, 'white_concrete')): b.set(x, Y, z, s)
    for x in (61, 64):
        for z in (24, 29, 34, 39): coffer(b, x, 17, z, 'pearlescent_froglight')
    box_ = ['white_shulker_box', 'pink_shulker_box', 'red_shulker_box']
    for cells in (line(60, 22, 63, 22), line(60, 41, 64, 41)): shelf(b, cells, Y, ['red_wool', 'white_wool', 'pink_wool', 'black_wool'], box_, ['white_wool', 'red_wool', 'pink_wool'])
    for i, z in enumerate((29, 30, 32, 33)): b.set(65, Y, z, ('red', 'white', 'black', 'pink')[i] + '_banner[rotation=4]')
    # stairs lobby
    for x, z, s in ((69, 20, 'barrel[facing=up]'), (69, 19, 'chest[facing=west]'), (64, 21, 'white_wool'), (64, 16, 'potted_fern'), (65, 21, 'red_wool')): b.set(x, Y, z, s)

def car_park(b):
    Y = F1
    for x, z in line(4, 4, 24, 59):
        if b.get(x, 11, z)[0] != 'minecraft:gray_concrete': continue
        if x in (10, 18) and z % 4 < 2 and 6 < z < 57: b.set(x, 11, z, 'white_concrete') if x == 18 and False else None
        if (z - 21) % 6 == 0 and z > 19 and (x < 10 or x > 18): b.set(x, 11, z, 'white_concrete')
        elif x == 14 and z % 5 < 3: b.set(x, 11, z, 'yellow_concrete')
        elif R.random() < .14: b.set(x, 11, z, pick('gray_concrete_powder', 'gray_concrete_powder', 'black_concrete'))
    for x0, z0, x1, z1 in ((3, 3, 24, 3), (3, 60, 24, 60), (3, 3, 3, 60)): b.fill(x0, 12, z0, x1, 12, z1, 'smooth_sandstone'); b.fill(x0, 13, z0, x1, 13, z1, 'iron_bars')
    def car(x, z, c, s=1):
        """Three wide, five long, a crawl space of one block below."""
        for dz in (0, 3, 4) if False else (0, 4):
            for dx in (0, 2): b.set(x + dx, Y, z + dz, 'black_concrete')
        b.fill(x, Y + 1, z, x + 2, Y + 1, z + 4, c + '_concrete')
        for dx in range(3): b.set(x + dx, Y + 1, z, 'redstone_lamp[lit=true]' if dx != 1 else c + '_concrete'); b.set(x + dx, Y + 1, z + 4, 'red_concrete' if dx != 1 else c + '_concrete')
        b.fill(x, Y + 2, z + 1, x + 2, Y + 2, z + 3, 'light_blue_stained_glass'); b.fill(x, Y + 3, z + 1, x + 2, Y + 3, z + 3, c + '_concrete_powder' if False else 'smooth_quartz_slab' if c == 'white' else c + '_carpet')
    for x, z, c in ((5, 22, 'red'), (5, 34, 'light_blue'), (5, 46, 'yellow'), (20, 40, 'white'), (20, 22, 'lime'), (20, 52, 'orange')): car(x, z, c)
    for x0, z0 in ((12, 14), (12, 30), (12, 46)):
        planter(b, x0, z0, x0 + 3, z0 + 1, Y, ['azalea', 'fern', 'flowering_azalea', None]); b.set(x0 + 1, Y + 1, z0, 'potted_fern') if False else None
        b.fill(x0 + 2, Y + 1, z0, x0 + 2, Y + 4, z0, 'dark_oak_fence'); b.set(x0 + 2, Y + 5, z0, 'lantern'); b.set(x0 + 1, Y + 4, z0, 'dark_oak_fence'); b.set(x0 + 1, Y + 3, z0, 'lantern[hanging=true]'); b.set(x0 + 3, Y + 4, z0, 'dark_oak_fence'); b.set(x0 + 3, Y + 3, z0, 'lantern[hanging=true]')
    # air plant, crates of the food hall, barriers
    for x0, z0 in ((10, 6), (17, 7)): b.fill(x0, Y, z0, x0 + 2, Y + 1, z0 + 2, 'light_gray_concrete'); b.fill(x0, Y + 2, z0, x0 + 2, Y + 2, z0 + 2, 'iron_trapdoor'); b.fill(x0, Y, z0 + 1, x0 + 2, Y, z0 + 1, None)
    for x, z, s in ((22, 5, 'barrel[facing=up]'), (23, 5, 'barrel[facing=up]'), (23, 6, 'oak_planks'), (24, 5, 'oak_planks'), (22, 14, 'red_concrete'), (22, 15, 'white_concrete'), (22, 16, 'red_concrete'), (22, 17, 'white_concrete'), (4, 58, 'composter[level=8]'), (4, 59, 'composter'), (5, 59, 'cauldron'), (12, 58, 'red_concrete'), (13, 58, 'white_concrete'), (14, 58, 'red_concrete'), (15, 58, 'white_concrete'), (12, 38, 'gray_concrete'), (14, 40, 'white_concrete'), (23, 33, 'potted_azalea_bush'), (23, 31, 'potted_azalea_bush'), (24, 38, 'jukebox'), (9, 42, 'barrel[facing=up]'), (10, 42, 'barrel[facing=up]'), (10, 28, 'orange_concrete'), (17, 35, 'orange_concrete'), (4, 20, 'hay_block'), (17, 20, 'pumpkin')): b.set(x, Y, z, s)
    b.set(23, Y + 1, 5, 'barrel[facing=up]'); b.set(10, Y + 1, 42, 'potted_dandelion')
    # canopy at the doors
    b.fill(22, 16, 26, 24, 16, 37, 'red_concrete'); [b.fill(22, 16, z, 24, 16, z, 'white_concrete') for z in range(27, 38, 2)]
    for z in (26, 37): b.fill(22, Y, z, 22, 15, z, 'quartz_pillar')
    for z in (28, 32, 35): b.set(24, 15, z, 'lantern[hanging=true]')
    for x, z in ((4, 30), (4, 42), (4, 54), (24, 48), (24, 20), (14, 4)): b.fill(x, Y, z, x, Y + 2, z, 'dark_oak_fence'); b.set(x, Y + 3, z, 'lantern')

# ---- second floor ----
def garden(b):
    Y = F2
    b.fill(26, 18, 4, 62, 18, 20, lambda x, y, z: 'packed_mud' if (x - 26) % 9 in (3, 4, 5) and False else pick('mud_bricks', 'mud_bricks', 'packed_mud', 'bricks'))
    b.fill(26, 18, 11, 62, 18, 13, lambda x, y, z: pick('stone_bricks', 'mossy_stone_bricks', 'andesite'))
    # greenhouse roof
    for i in range(9):
        y = 25 + (i + 1) // 2
        for x in range(26, 63):
            rib = (x - 26) % 6 == 0 or i == 8
            for z in (4 + i, 21 - i):
                b.set(x, y, z, ('ochre_froglight' if i in (2, 5) else COP) if rib else 'glass')
                if rib and i % 2 and i < 8: b.set(x, y - 1, z, COP)
    for x in (25, 63):
        for i in range(9): b.fill(x, 25, 4 + i, x, 25 + (i + 1) // 2, 21 - i, 'glass')
    b.fill(26, 25, 3, 62, 25, 3, COP)
    for x0 in range(28, 62, 6): b.fill(x0, 20, 3, x0 + 3, 23, 3, 'glass')
    # flower tables in rows of identical pots
    for k, x0 in enumerate((28, 34, 40, 50)):
        for z0 in (6, 15):
            table(b, x0, z0, x0 + 3, z0 + 1, Y, 'spruce_fence', 'spruce_slab')
            a, c = FLOWERS[(k * 2 + z0) % 10], FLOWERS[(k * 2 + z0 + 5) % 10]
            for x, z in line(x0, z0, x0 + 3, z0 + 1):
                if x == x0 + 2 and z == z0 + (z0 > 9): b.set(x, Y + 2, z, 'lantern')
                elif R.random() < .84: b.set(x, Y + 2, z, a if z == z0 else c)
    for x0, z0 in ((28, 9), (40, 18), (56, 7)): planter(b, x0, z0, x0 + 3, z0, Y, ['azalea', 'flowering_azalea', 'fern', 'rose_bush', 'peony', 'lilac', 'oxeye_daisy'])
    fl = pot('poppy', 'dandelion', 'fern', 'azalea_bush', 'cactus', 'oak_sapling', 'blue_orchid')
    for cells, bg in ((line(43, 9, 48, 9), ['moss_block', 'barrel[facing=up]', 'composter[level=8]', 'coarse_dirt']), (line(28, 19, 33, 19), ['hay_block', 'melon', 'pumpkin', 'moss_block']), (line(50, 19, 53, 19), ['composter', 'podzol', 'barrel[facing=up]'])): shelf(b, cells, Y, bg, fl, None, 'spruce_slab[type=top]')
    for x, z in line(55, 9, 61, 9)[::2] + line(35, 9, 37, 9): b.set(x, Y, z, 'flowering_azalea')
    # hedge corner and trees in tubs, sacks, hives
    for x, z, h in ((56, 15, 2), (57, 15, 1), (58, 15, 2), (58, 16, 1), (58, 17, 2), (56, 18, 1), (55, 18, 2), (45, 7, 2), (46, 7, 1)): b.fill(x, Y, z, x, Y + h - 1, z, pick('oak_leaves', 'azalea_leaves', 'flowering_azalea_leaves', 'birch_leaves') + '[persistent=true]')
    for x, z in ((32, 13), (47, 16), (60, 11)):
        b.set(x, Y, z, 'composter[level=8]') if False else b.set(x, Y, z, 'moss_block'); b.fill(x, Y + 1, z, x, Y + 3, z, 'jungle_log')
        for dx, dy, dz in ((0, 4, 0), (1, 3, 0), (-1, 3, 0), (0, 3, 1), (0, 3, -1), (1, 4, 0), (-1, 4, 0), (0, 4, 1), (0, 4, -1), (0, 5, 0)): b.set(x + dx, Y + dy, z + dz, 'jungle_leaves[persistent=true]')
    for x, z, s in ((26, 6, 'composter[level=4]'), (26, 7, 'composter'), (26, 8, 'composter[level=8]'), (26, 15, 'melon'), (26, 16, 'melon'), (26, 17, 'pumpkin'), (27, 16, 'pumpkin'), (62, 4, 'lantern'), (62, 9, 'bee_nest[facing=west]'), (62, 10, 'beehive[facing=west]'), (62, 13, 'beehive[facing=west]'), (62, 14, 'moss_block'), (45, 18, 'coarse_dirt'), (46, 18, 'coarse_dirt'), (46, 19, 'podzol'), (54, 13, 'water_cauldron[level=3]'), (38, 10, 'hay_block'), (38, 9, 'hay_block'), (36, 19, 'moss_block'), (37, 19, 'moss_block'), (53, 10, 'rooted_dirt'), (54, 10, 'rooted_dirt'), (48, 8, 'mossy_cobblestone'), (49, 9, 'mossy_cobblestone')): b.set(x, Y, z, s)
    b.set(62, Y + 1, 10, 'beehive[facing=west]'); b.set(46, Y + 1, 18, 'podzol'); b.set(26, Y + 1, 16, 'melon'); b.set(54, Y + 1, 10, 'potted_oak_sapling'); b.set(37, Y + 1, 19, 'moss_carpet')
    for x in range(29, 62, 6):
        for z in (8, 17): lamp(b, x, 25 + (z - 3 if z < 12 else 22 - z) // 2 - 1, z, 'lantern', 2)
    for x in range(29, 62, 8): lamp(b, x, 28, 12, 'lantern', 3)
    # potting shed in the stair tower
    b.fill(64, 18, 4, 66, 18, 14, 'spruce_planks'); b.fill(67, 18, 4, 69, 18, 6, 'spruce_planks')
    for x, z, s in ((69, 4, 'barrel[facing=up]'), (69, 5, 'composter[level=6]'), (68, 4, 'barrel[facing=south]'), (67, 4, 'coarse_dirt'), (64, 9, 'crafting_table'), (64, 10, 'spruce_planks'), (64, 11, 'spruce_planks'), (64, 13, 'moss_block'), (65, 4, 'hay_block')): b.set(x, Y, z, s)
    b.set(69, Y + 1, 4, 'lantern'); b.set(64, Y + 1, 10, 'potted_cactus'); b.set(64, Y + 1, 11, 'flower_pot'); b.set(64, Y + 1, 13, 'potted_fern'); b.set(67, Y + 1, 4, 'flower_pot'); lamp(b, 65, 24, 9, 'lantern', 1)
    for x in (65, 68): b.set(x, 24, 18, 'sea_lantern')

def cafe(b):
    Y = F2
    b.fill(26, 18, 22, 36, 18, 41, lambda x, y, z: 'red_concrete' if (x + z) % 2 else 'white_concrete')
    b.fill(28, Y, 22, 33, Y, 22, 'red_terracotta') ; b.fill(28, Y, 24, 33, Y, 24, 'smooth_quartz'); b.set(34, Y, 24, 'smooth_quartz'); b.set(34, Y, 23, None)
    for x, s in ((28, 'cake'), (29, 'cake'), (31, 'cake[bites=1]'), (32, 'cake'), (34, 'flower_pot')): b.set(x, Y + 1, 24, s)
    for x, s in ((28, 'smoker[facing=south,lit=true]'), (30, 'barrel[facing=south]'), (31, 'water_cauldron[level=2]'), (33, 'furnace[facing=south]')): b.set(x, Y, 22, s)
    for x in (28, 29, 32): b.set(x, Y + 1, 22, pick(candle('white'), 'decorated_pot', 'brewing_stand'))
    for i, (x, z) in enumerate(((28, 28), (32, 28), (30, 32), (34, 34), (28, 36), (32, 38))):
        b.set(x, Y, z, 'birch_fence'); b.set(x, Y + 1, z, pick('red_carpet', 'white_carpet')); 
        for d in ('west', 'east') if i % 2 else ('north', 'south'): v = DIR[d]; b.set(x + v[0], Y, z + v[2], '%s_stairs[facing=%s]' % ('birch' if i % 3 else 'cherry', d))
    for x, z, s in ((26, 26, 'potted_fern'), (26, 31, 'barrel[facing=up]'), (26, 32, 'barrel[facing=up]'), (26, 40, 'white_concrete'), (26, 41, 'red_concrete'), (27, 41, 'white_concrete'), (35, 41, 'potted_azalea_bush'), (36, 28, 'potted_red_tulip')): b.set(x, Y, z, s)
    b.set(26, Y + 1, 31, 'cake'); b.set(26, Y + 1, 41, 'red_concrete')
    for x, z in ((29, 29), (33, 29), (30, 33), (34, 36), (29, 38), (30, 23)): lamp(b, x, 24, z, 'lantern', 2)

def baths(b):
    Y = F2; gl = '%s_glazed_terracotta[facing=south]'
    b.fill(59, 18, 22, 69, 18, 41, lambda x, y, z: 'light_blue_concrete' if (x + z) % 2 else 'white_concrete')
    tiles = [gl % 'light_blue', gl % 'white', 'prismarine_bricks', gl % 'cyan', 'light_blue_terracotta']
    for i, z in enumerate((22, 26, 31, 36, 41)): # partitions of tiled bays, each with a hole for the small
        b.fill(65, Y, z, 69, Y + 2, z, lambda x, y, zz: tiles[i] if (x + y) % 2 else 'smooth_quartz'); b.fill(65, Y + 3, z, 69, Y + 3, z, 'smooth_quartz_slab')
        if i in (1, 2, 3): b.set(67, Y, z, None)
    for i, (z0, z1) in enumerate(((23, 25), (27, 30), (32, 35), (37, 40))):
        for z in range(z0, z1 + 1): b.set(69, Y, z, tiles[(i + 1) % 5]); b.set(69, Y + 1, z, tiles[i] if z % 2 else 'white_concrete')
        b.set(68, Y, z0, 'water_cauldron[level=3]'); b.set(68, Y, z1, 'cauldron'); b.set(66, 24, z0 + 1, 'sea_lantern')
        b.set(68, Y, z0 + 1, pick('quartz_stairs[facing=east]', 'smooth_quartz_stairs[facing=east]'))
    for x, z, s in ((61, 23, 'sponge'), (62, 23, 'sponge'), (61, 24, 'white_wool'), (62, 24, 'sponge'), (60, 27, 'quartz_block'), (60, 28, 'quartz_block'), (61, 28, 'prismarine_bricks'), (62, 34, 'cauldron'), (62, 35, 'cauldron'), (63, 35, 'water_cauldron[level=3]'), (60, 38, 'light_blue_wool'), (61, 38, 'white_wool'), (61, 39, 'white_wool'), (60, 41, 'smooth_quartz'), (61, 41, 'smooth_quartz'), (62, 41, 'sponge'), (63, 30, 'quartz_stairs[facing=south]'), (62, 30, 'quartz_stairs[facing=south]')): b.set(x, Y, z, s)
    for x, z, s in ((61, 23, 'sponge'), (60, 27, 'sea_pickle[pickles=3,waterlogged=false]'), (60, 28, 'potted_white_tulip'), (61, 38, 'white_wool'), (60, 41, candle('light_blue')), (61, 41, 'flower_pot')): b.set(x, Y + 1, z, s)
    for x in (61, 63):
        for z in (25, 31, 37): coffer(b, x, 24, z, 'sea_lantern', 'iron_trapdoor')

def screens(b):
    Y = F2
    b.fill(26, 18, 43, 69, 18, 59, lambda x, y, z: 'cyan_concrete' if (x + z) % 6 == 0 else 'magenta_concrete' if (x - z) % 12 == 0 else 'gray_concrete' if (x // 2 + z // 2) % 2 else 'light_gray_concrete')
    b.fill(26, 18, 46, 28, 18, 52, None)
    dev = ['observer[facing=%s]', 'dispenser[facing=%s]', 'dropper[facing=%s]', 'observer[facing=%s]', 'jukebox', 'note_block']
    sm = ['daylight_detector', 'comparator', 'repeater', 'lever[face=floor]', 'lightning_rod', 'daylight_detector', 'stone_button[face=floor]']
    # two walls of sets with a slot to look through
    for x0, x1, z, f in ((33, 43, 48, 'north'), (53, 63, 48, 'north'), (33, 43, 54, 'south'), (53, 63, 54, 'south')):
        for x in range(x0, x1 + 1):
            for y in range(4):
                s = None if y == 1 and (x - x0) % 5 == 2 else 'redstone_lamp[lit=%s]' % str((x + y) % 3 == 0).lower() if (x + y) % 4 == 0 else dev[(x // 2 + y) % 4] % f
                if s and R.random() < .95: b.set(x, Y + y, z, s)
        for x in (x0 - 1, x1 + 1):
            for y in range(5): b.set(x, Y + y, z, ['black_concrete', 'cyan_concrete', 'redstone_lamp[lit=true]', 'cyan_concrete', 'black_concrete'][y]); b.fill(x0, Y + 4, z, x1, Y + 4, z, 'cyan_concrete')
    for x in range(33, 69):
        if x % 9 not in (0, 5) and (x, Y, 59) not in b.b: b.set(x, Y, 59, ['jukebox', 'note_block', 'observer[facing=north]', 'dropper[facing=north]'][x // 3 % 4])
    for x0 in (34, 54): shelf(b, line(x0, 45, x0 + 7, 45), Y, ['note_block', 'jukebox', 'redstone_lamp[lit=true]', 'target'], ['skeleton_skull', 'daylight_detector', 'lightning_rod', 'comparator', 'end_rod'], None, 'polished_blackstone_slab[type=top]')
    shelf(b, line(45, 56, 50, 56), Y, ['dropper[facing=south]', 'redstone_lamp[lit=true]', 'observer[facing=south]', 'dispenser[facing=south]'], ['daylight_detector', 'lightning_rod', 'end_rod', 'repeater'], None, 'polished_blackstone_slab[type=top]')
    for x, z in ((46, 48), (49, 48), (46, 51), (49, 51)): b.set(x, Y, z, 'verdant_froglight'); b.set(x, Y + 1, z, 'redstone_lamp[lit=true]'); b.set(x, Y + 2, z, 'daylight_detector')
    # tables of gadgets
    for x0, z0 in ((31, 51), (38, 51), (54, 51), (61, 51)):
        b.fill(x0, Y, z0, x0 + 3, Y, z0, 'polished_blackstone'); b.set(x0 + 1, Y, z0, 'dispenser[facing=north]')
        for i in range(4): R.random() < .85 and b.set(x0 + i, Y + 1, z0, sm[(x0 + i) % 7])
    b.fill(46, Y, 47, 49, Y, 47, 'jukebox') if False else None
    for x, z, s in ((47, 49, 'note_block'), (48, 49, 'jukebox'), (47, 50, 'jukebox'), (48, 50, 'note_block'), (47, 54, 'redstone_lamp[lit=true]'), (48, 54, 'redstone_block'), (69, 45, 'redstone_block'), (69, 46, 'lapis_block'), (69, 47, 'iron_block'), (69, 48, 'redstone_block'), (69, 54, 'iron_block'), (69, 55, 'iron_block'), (30, 58, 'dropper[facing=north]'), (31, 58, 'dropper[facing=north]'), (32, 58, 'dispenser[facing=north]'), (36, 58, 'black_concrete'), (37, 58, 'black_concrete'), (44, 57, 'jukebox'), (52, 57, 'jukebox'), (57, 58, 'dispenser[facing=north]'), (58, 58, 'dropper[facing=north]'), (63, 57, 'iron_block'), (64, 57, 'iron_block'), (26, 58, 'cyan_concrete'), (26, 59, 'black_concrete'), (27, 59, 'cyan_concrete'), (32, 44, 'note_block'), (33, 44, 'note_block'), (62, 44, 'note_block'), (45, 51, 'black_concrete'), (51, 52, 'black_concrete')): b.set(x, Y, z, s)
    for x, z, s in ((48, 49, 'note_block'), (69, 46, 'redstone_block'), (69, 55, 'comparator'), (31, 58, 'observer[facing=north]'), (37, 58, 'daylight_detector'), (58, 58, 'lever[face=floor]'), (64, 57, 'redstone_lamp[lit=true]'), (32, 44, 'jukebox')): b.set(x, Y + 1, z, s)

# ---- what one sees outside ----
def street(b):
    b.fill(-12, 3, 61, 99, 3, 80, lambda x, y, z: 'gray_concrete' if z > 64 else 'smooth_stone'); b.fill(-12, 4, 61, 99, 4, 63, 'stone_brick_slab') if False else None
    b.fill(-12, 4, 61, 99, 4, 63, 'smooth_stone'); b.fill(-12, 4, 71, 99, 4, 80, 'smooth_stone')
    for x in range(-12, 99, 5): b.fill(x, 3, 67, x + 1, 3, 67, 'white_concrete')
    for x in range(22, 80, 14): b.fill(x, 5, 63, x, 8, 63, 'dark_oak_fence'); b.set(x, 9, 63, 'lantern'); b.fill(x + 6, 5, 72, x + 6, 8, 72, 'dark_oak_fence'); b.set(x + 6, 9, 72, 'lantern')
    def house(x0, x1, z0, z1, h, m, front):
        b.walls(x0, 4, z0, x1, h, z1, m); b.fill(x0, h, z0, x1, h, z1, 'dark_prismarine')
        for y in range(6, h - 2, 4):
            for p in range(x0 + 2, x1 - 1, 3) if front in 'ns' else range(z0 + 2, z1 - 1, 3):
                g = pick('ochre_froglight', 'yellow_stained_glass', 'blue_stained_glass', 'black_stained_glass', 'black_stained_glass')
                if front == 'n': b.fill(p, y, z0, p, y + 1, z0, g)
                elif front == 's': b.fill(p, y, z1, p, y + 1, z1, g)
                else: b.fill(x1, y, p, x1, y + 1, p, g)
    ms = ['bricks', 'light_gray_terracotta', 'brown_terracotta', 'blue_terracotta', 'mud_bricks', 'cyan_terracotta', 'white_terracotta']
    x, i = -12, 0
    while x < 94: w = 10 + (i * 5) % 7; house(x, min(x + w, 99), 74, 80, 14 + (i * 7) % 13, ms[i % 7], 'n'); x += w + 1; i += 1
    z = -12
    while z < 58: w = 11 + (i * 5) % 6; house(-12, -5, z, z + w, 15 + (i * 5) % 12, ms[i % 7], 'e'); z += w + 1; i += 1
    x = -3
    while x < 24: house(x, x + 9, -12, -5, 14 + (i * 7) % 9, ms[i % 7], 's'); x += 10; i += 1
    b.fill(-12, 3, -12, 2, 3, 60, 'gray_concrete'); b.fill(3, 3, -12, 99, 3, 2, 'gray_concrete')
    b.fill(26, 26, 43, 69, 26, 43, 'smooth_sandstone_slab'); b.walls(25, 26, 43, 70, 26, 60, COP)

up = lambda y: y + (y >= 11) + (y >= 18)
LAMPS = {(49, 8, 1), (56, 12, 1), (61, 10, 1), (68, 28, 0), (68, 35, 0), (62, 28, 0), (35, 36, 0), (28, 31, 0), (28, 39, 0), (44, 51, 0), (69, 45, 1), (58, 45, 1), (27, 14, 0), (54, 12, 1)}
def ceiling(x, z, f):
    """Plaster with recessed lamps, per department."""
    if (x, z, f) in LAMPS: return 'ochre_froglight'
    if x < 25: return 'sea_lantern' if (x - 4) % 5 == 2 and z % 4 < 2 else 'light_gray_concrete' if (x - 4) % 5 == 0 or z % 4 == 3 and x % 5 == 0 else 'white_concrete'
    if x > 70: return 'stone_bricks'
    k = (x - 26) % 6, (z - 4) % 6
    if x > 63 and z < 22: return 'sea_lantern' if (x, z) in ((67, 5), (65, 18), (68, 18), (69, 10)) else 'light_gray_concrete'
    if f == 0:
        if z > 42: return 'pearlescent_froglight' if k == (3, 3) else 'gold_block' if k == (0, 0) else 'cherry_planks' if 0 in k else 'smooth_quartz'
        if z < 22 and x < 48: return 'ochre_froglight' if k == (3, 2) else 'stripped_spruce_log[axis=z]' if k[0] == 0 else 'birch_planks'
        return 'ochre_froglight' if k == (3, 3) and x > 37 else COP if k == (0, 0) else 'smooth_sandstone' if 0 in k else 'smooth_quartz'
    if z < 22: # a painted sky over the toys
        d = min(math.hypot((x - a) / 2.2, z - c) for a, c in ((31, 8), (40, 15), (50, 7), (58, 14))); return 'pearlescent_froglight' if (x % 7, z % 6) == (3, 3) else 'white_concrete' if d < 1.6 else 'light_blue_concrete'
    if z > 42: return 'ochre_froglight' if k == (3, 3) else 'smooth_quartz' if 0 not in k else 'smooth_sandstone'
    if x < 38: return 'blue_terracotta' if (x + z) % 7 else 'gray_concrete'
    return 'pearlescent_froglight' if k == (3, 3) else 'red_concrete' if k[0] == 0 else 'smooth_quartz'
def lift(b):
    room = lambda x, z: 4 <= z <= 59 and (4 <= x <= 24 or 26 <= x <= 69 or 71 <= x <= 87) and not (38 <= x <= 57 and 22 <= z <= 41)
    old, tags = b.b, b.nbt; b.b, b.nbt = {(x, up(y), z): v for (x, y, z), v in old.items()}, {(x, up(y), z): v for (x, y, z), v in tags.items()}
    for (x, y, z), v in old.items():
        if y not in (11, 18): continue
        lo = old.get((x, y - 1, z)); post = lo and lo[0][10:] in (COP, 'quartz_pillar', 'chiseled_quartz_block')
        if not room(x, z): b.b[(x, up(y) - 1, z)] = v
        elif post: b.b[(x, up(y) - 1, z)] = lo
        else: b.set(x, up(y) - 1, z, ceiling(x, z, y // 18))
def build():
    R.seed(19); b = Build()
    for f in (shell, openings, windows, atrium, food_hall, bakery_fish, rugs, kitchens, words, luggage, beauty, security, stock, toys, living, lamps, fashion, car_park, garden, cafe, baths, screens, tower, rails, tunnels, street, lift, stairs): f(b)
    b.connect(); return b

# ---- manifest ----
spot = lambda x, y, z, yaw=0: {'pos': [x, up(y), z], 'yaw': yaw}
box = lambda *a: {'from': list(a[:3]), 'to': list(a[3:])}
MAP = {
    'format': 1, 'id': 'paintedprophunt:closing_time', 'name': 'Closing Time', 'description': "Pumpernickel's, the grandest store in town, eight minutes after the last customer. Three floors, fourteen departments, one balloon giraffe. Everything has its place on the shelf. One thing too many does not.", 'players': {'min': 6, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(*LO, *HI), 'time': 13000, 'weather': 'clear', 'safe': spot(43.5, 5, 44.5, 180),
    'spawns': {
        'hiders': [spot(43.5, 5, 45.5, 180), spot(51.5, 5, 46.5, 180), spot(40.5, 5, 33.5, -90), spot(41.5, 5, 26.5, -45), spot(44.5, 5, 20.5, 180), spot(50.5, 5, 20.5, 180), spot(54.5, 5, 38.5, 135), spot(35.5, 5, 43.5, 90), spot(56.5, 5, 43.5, -90), spot(33.5, 5, 27.5, 90), spot(39.5, 12, 43.5, 0), spot(47.5, 12, 43.5, 0), spot(56.5, 12, 43.5, 0), spot(39.5, 12, 20.5, 180), spot(47.5, 12, 20.5, 180), spot(56.5, 12, 20.5, 180)],
        'seekers': [spot(x + .5, 5, z + .5, 90) for x in (73, 75, 77) for z in (29, 31, 33, 35)][:10],
        'conversions': [spot(75.5, 5, 32.5, 90), spot(78.5, 5, 32.5, 90), spot(85.5, 5, 39.5, 90), spot(85.5, 5, 27.5, 0), spot(14.5, 12, 54.5, 180)]},
    'waiting': box(70, 4, 26, 82, 10, 37),
    'doors': [{'id': 'shutter', 'region': box(70, 5, 28, 70, 8, 35), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 60}, 'sound': 'minecraft:block.iron_door.open'},
              {'id': 'stock_shutter', 'region': box(74, 5, 26, 77, 8, 26), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 60}, 'sound': 'minecraft:block.iron_door.open'}],
    'play': box(4, 3, 4, 87, 29, 59), 'spectate': box(-4, 3, -4, 95, 35, 72),
    'protected': [],
    'dressing': {
        'mobs': [{'type': 'minecraft:sheep', 'name': 'the supplier', 'pos': [38.5, 5, 7.5], 'yaw': 90, 'area': box(28, 5, 7, 46, 5, 8), 'nbt': {'Color': 6}}, {'type': 'minecraft:cat', 'pos': [55.5, 5, 17.5], 'yaw': 90, 'area': box(50, 5, 16, 61, 5, 18), 'nbt': {'variant': 'minecraft:red'}}, {'type': 'minecraft:chicken', 'pos': [12.5, 5, 48.5], 'yaw': 90, 'area': box(6, 5, 47, 19, 5, 48)},
                 {'type': 'minecraft:rabbit', 'pos': [57.5, 13, 18.5], 'yaw': 90, 'area': box(56, 13, 17, 58, 13, 20), 'nbt': {'RabbitType': 1}}, {'type': 'minecraft:chicken', 'pos': [44.5, 21, 12.5], 'yaw': 90, 'area': box(37, 21, 11, 45, 21, 12)}],
        'npcs': [{'type': 'minecraft:villager', 'name': 'fishmonger', 'pos': [19.5, 5, 6.5], 'yaw': 0, 'nbt': {'VillagerData': {'type': 'minecraft:plains', 'profession': 'minecraft:fisherman', 'level': 1}}}, {'type': 'minecraft:villager', 'name': 'baker', 'pos': [8.5, 5, 7.5], 'yaw': 0, 'nbt': {'VillagerData': {'type': 'minecraft:plains', 'profession': 'minecraft:butcher', 'level': 1}}},
                 {'type': 'minecraft:villager', 'name': 'still reading', 'pos': [32.5, 5, 31.5], 'yaw': 180, 'nbt': {'VillagerData': {'type': 'minecraft:plains', 'profession': 'minecraft:librarian', 'level': 1}}}, {'type': 'minecraft:villager', 'name': 'gardener', 'pos': [51.5, 21, 9.5], 'yaw': 0, 'nbt': {'VillagerData': {'type': 'minecraft:plains', 'profession': 'minecraft:farmer', 'level': 1}}}],
        'props': [],
        'moving': [{'id': 'lorry_lift', 'region': box(86, 4, 54, 86, 4, 54), 'motion': {'type': 'slide', 'direction': 'up', 'distance': 1, 'ticks': 40}, 'delay': 200, 'open_for': 200, 'closed_for': 200}]}}

# ---- scenery, world heights ----
M_ = lambda mesh, x, y, z, yaw=0, scale=1, **motion: {'mesh': 'closing_time/' + mesh, 'pos': [x, y, z], **({'yaw': yaw} if yaw else {}), **({'scale': scale} if scale != 1 else {}), **({'motion': motion} if motion else {})}
def T_(text, x, y, z, yaw=0, size=1., color='#ffd46b', outline='#2b2440', style='bold', **k): return {'text': text, 'pos': [x, y, z], 'yaw': yaw, 'size': size, 'style': style, 'color': color, 'outline': outline, **k}
def scenery():
    s = [M_('gerald', 48, 5, 31.6), M_('escalator', 48, 5, 32), M_('escalator', 48, 5, 32, 180), M_('escalator', 48, 13, 32, -90), M_('escalator', 48, 13, 32, 90),
         M_('bottle_stand', 48, 5, 50.5, 0, .95), M_('bottle', 48, 5.87, 50.5, 0, .95, type='spin', axis='y', degrees_per_second=12), M_('rabbit', 60, 13, 13.4, 90, .84), M_('carousel_frame', 80, 5, 15), M_('carousel_belt', 80, 5, 15, 0, 1, type='spin', axis='y', degrees_per_second=9)]
    # people of wax: windows, fashion, one who is lost
    s += [M_('lady_red', 34.5 - 4, 6, 58.4, 150), M_('gent', 32.4, 6, 57.9, 200), M_('lady_teal', 38.5, 6, 58.6, 170), M_('gent', 57.4, 6, 58.7, 150), M_('lady_teal', 65.3, 6, 58.6, 195), M_('lady_red', 62.2, 13, 30.4, 100, 1.1), M_('lady_teal', 62.2, 13, 33.6, 80, 1.1), M_('gent', 65.2, 13, 26.4, 60, 1.1), M_('lady_red', 60.4, 13, 37.0, 130, 1.1), M_('gent', 13.4, 5, 19.0, 20)]
    s += [M_('hat', 61.5, 15, 24.5), M_('bag_red', 60.5, 15, 27.5, 20), M_('bag_teal', 60.5, 15, 35.5, -15), M_('bag_teal', 26.5, 7, 44.5, -90), M_('hat', 69.5, 7, 53.5, 60)]
    # food hall
    s += [M_('trolley', 23.5, 5, z, 0) for z in (54.6, 55.2, 55.8)] + [M_('trolley', 11.8, 5, 38.9, 35), M_('trolley', 5.4, 5, 26.2, 170), M_('trolley', 15.6, 13, 35.5, 120), M_('trolley', 42.4, 13, 9.6, -60)]
    s += [M_('till', x + 1.5, 6, 53.5, -90, .95) for x in (6, 10, 14, 18)] + [M_('bread', 9.0, 6.5, 9.5), M_('bread', 11.9, 6.5, 9.4, 180, .8), M_('fishes', 19.45, 6.4, 7.45, 0, 1.25)]
    s += [M_('pendant_red', x, 9.5, z) for x, z in ((9, 41), (15, 41), (21, 41), (8.5, 9.5), (11.5, 9.5))] + [M_('pendant_teal', x, 9.5, 8.2) for x in (17.5, 20.5)]
    s += [M_('forklift', 75.6, 5, 46.4, 60), M_('balloons', 44.2, 5, 43.6, 0, 1, type='swing', axis='z', degrees=3, seconds=5), M_('balloons', 39.6, 13, 19.6, 0, 1, type='swing', axis='x', degrees=3, seconds=6)]
    # toys: weather and an aeroplane
    s += [M_('cloud', x, y, z, yaw, c, type='bob', height=.12, seconds=t) for x, y, z, yaw, c, t in ((32, 17.4, 9.5, 10, .9, 7), (43, 17.6, 16.5, -20, .8, 9), (51, 17.5, 8.5, 5, .85, 8))] + [M_('plane', 47, 16.6, 11.5, 0, .8, type='orbit', axis='y', radius=3.2, degrees_per_second=22)]
    # screens face each other across the gadget tables
    k = ['screen_test', 'screen_sea', 'screen_news', 'screen_snow']; i = 0
    for x0 in (34.8, 54.8):
        for n in range(3): s += [M_(k[i % 4], x0 + n * 3.2, 22.1, 49.06), M_(k[(i + 2) % 4], x0 + n * 3.2, 22.1, 53.94, 180)]; i += 1
    for n, z in enumerate((45.4, 48.7, 52.0, 55.3)): s += [M_(k[(n + r) % 4], 69.93, 21.9 + 1.95 * r, z, 90) for r in (0, 1)]
    s += [M_(k[n % 4], x, 24.9, 48.95 if n < 4 else 47.94, 180, .95) for n, x in enumerate((34.8, 41.0, 54.8, 61.2))]
    s += [M_('screen_news', 26.2, 22.4, 56.5, -90, .8), M_('screen_sea', 59.4, 14.3, 46.95 + 50 - 50, 0, .55)]
    # baths and the famous display toilets, cafe parasols, car park neon
    s += [M_('bath', 66.4, 21, 29.0, 90), M_('bath', 66.4, 21, 38.9, 90), M_('bath', 62.6, 21, 32.4)] + [M_('toilet', 60.1, 21, z, -90) for z in (30.6, 32.0, 33.4)]
    s += [M_('parasol_red', 28.5, 21, 28.5, 0, 1.25), M_('parasol_teal', 34.5, 21, 34.5, 0, 1.25), M_('parasol_red', 28.5, 21, 36.5, 0, 1.25), M_('parasol_teal', 9.5, 13, 41.5, 0, 1.3), M_('pendant_red', 29.5, 25.5, 24.5), M_('pendant_red', 32.5, 25.5, 24.5), M_('arrow', 24.72, 17.6, 21.5, 90, 1.1)]
    return s
def texts():
    rim = [('RUGS', 'BOOKS', 'LUGGAGE', 'BEAUTY'), ('TOYS', 'LAMPS', 'FASHION', 'LIVING'), ('GARDEN', 'CAFE', 'BATHS', 'SCREENS')]; t = []
    for f, (n, w, e, s) in enumerate(rim): # names on the copper bands round the atrium
        y = (12, 20, 27.45)[f]; c = ('#ffd46b', '#ff9ab8', '#8ff0dc')[f]; k = dict(size=1.25 if f < 2 else 1.0, color=c, glow=True)
        t += [T_(n, 43 if not f else 48, y, 22.12, 0, **k), T_(w, 38.12, y, 37.4 if f < 2 else 32, -90, **k), T_(e, 57.88, y, (28.4, 26.6, 32)[f], 90, **k), T_(s, 48 if f != 1 else 43, y, 41.88, 180, **k)]
    t += [T_('THANK YOU, WALK IN AGAIN', 13.5, 9.9, 49.75, 0, .55, '#ffffff', '#2f7f4a', style='marker', both_sides=False)]
    t += [T_('KITCHENS', 52.9, 12, 22.12, 0, 1.1, glow=True), T_("PUMPERNICKEL'S", 24.6, 29.4, 32, 90, 3.0, '#ff5a8a', '#4a1030', depth=.3, glow=True), T_("PUMPERNICKEL'S", 48, 10.1, 59.6, 180, .95, '#e0a62e', '#5a2a1a'),
          T_('FOOD HALL', 26.15, 9.9, 32.5, -90, 1.0, '#b6f06a', glow=True), T_('FOOD HALL', 26.15, 9.9, 50, -90, 1.0, '#b6f06a', glow=True), T_('FOOD HALL', 26.15, 9.9, 15, -90, .8, '#b6f06a', glow=True),
          T_('SALE', 16.5, 9.7, 27.5, 0, 1.5, '#ff4b4b', '#fff3d6', billboard=True, motion=dict(type='bob', height=.15, seconds=3)), T_('WAS 5, NOW 6', 21.5, 9.2, 46.5, 0, .5, '#ffffff', '#c0342c', style='marker', billboard=True),
          T_('10 ITEMS OR FEWER, ROUGHLY', 13.5, 9.9, 49.6, 180, .55, '#ffffff', '#2f7f4a', style='marker', both_sides=False), T_('HALF A CAKE, FULL PRICE', 10.5, 9.0, 5.15, 0, .5, '#fff3d6', '#5a2a1a', style='hand'), T_('FRESH-ISH FISH', 20, 9.0, 5.15, 0, .75, '#ffffff', '#1f5f86', style='marker'),
          T_('WE ARE CLOSED', 69.85, 10.05, 32, 90, .9, '#fff3d6', '#a3262e'), T_('STAFF ONLY, MOSTLY', 69.85, 9.3, 18, 90, .5, '#2b2440', None, style='marker'), T_('DO NOT USE THE DISPLAY TOILETS', 69.85, 25.7, 31.5, 90, .62, '#d23b3b', '#ffffff', style='marker'),
          T_("PUMPERNICKEL'S", 79.93, 8.2, 54, 90, .66, '#1f8f8a', None), T_("PUMPERNICKEL'S", 85.07, 8.2, 54, -90, .66, '#1f8f8a', None), T_('PARKING', 24.7, 19.6, 21.5, 90, 1.1, '#ffe27a', '#4a1030', glow=True)]
    for n, x, z in (('THE ADMIRAL', 37, 44.85), ('AUNT DELIA', 50, 44.85), ('THE BACHELOR', 63, 44.85), ('THE TWINS', 36.5, 53.85), ('THE BOTANIST', 49.5, 53.85), ('THE COLLECTOR', 62.5, 53.85)): t.append(T_(n, x, 16.55, z, 180, .6, '#fff3d6', '#2b2440', style='hand'))
    for q in t:
        if q['outline'] is None: del q['outline']
        if q.get('glow'): q.setdefault('depth', .14)
    return t
MAP['scenery'], MAP['texts'] = scenery(), texts()

VIEWS = {
    'rabbit': (52, 14.4, 19.5, 60, 15.5, 13.4, 80), 'castle': (47.4, 14.4, 8, 40, 13.4, 15, 85), 'fashion2': (59.6, 14.4, 23.6, 66, 13.2, 36, 88), 'gardenback': (45, 21.4, 14, 49, 24, 22, 85), 'exit': (12.5, 7.4, 57.5, 14, 7.5, 44, 90), 'lorry': (74, 7.4, 57, 83, 6.4, 52, 85),
    'preview': (56.8, 15.6, 41.4, 45.5, 13.6, 27, 92), 'p2': (39.2, 7.2, 34.5, 50, 12.5, 30, 95), 'p3': (39, 23, 40.8, 51, 15.5, 27, 88), 'p4': (47.2, 8.6, 41.6, 48.4, 14, 30, 95), 'cut': (62, 78, 118, 46, 8, 34, 48, 34), 'entrance': (52.6, 7.4, 57.5, 47, 9.5, 36, 85), 'atrium': (38.6, 7.4, 41.4, 50, 12, 29, 92), 'release': (68.5, 7.4, 32, 48, 11, 32, 88), 'gallery1': (57, 14.4, 43.5, 46, 16, 28, 90), 'gallery2': (36, 21.4, 36, 52, 15, 29, 90), 'food1': (11.2, 7.4, 38.5, 11, 6.2, 18, 80), 'food2': (24.3, 7.4, 48.8, 8, 6, 38, 85), 'cross': (5.5, 7.4, 28.2, 20, 6.5, 26, 80), 'checkout': (4.8, 7.4, 48.2, 20, 5.8, 57, 85),
    'bakery': (12.5, 7.4, 13.5, 9, 6.2, 5, 85), 'fish': (18.5, 7.4, 13, 19.5, 6.0, 6, 80), 'rugs': (46.5, 7.4, 18.5, 30, 6, 6, 85), 'kitchens': (50, 7.4, 19.5, 58, 6, 6, 85), 'words': (27.5, 7.4, 33, 34, 6.5, 24, 88), 'luggage': (59.5, 7.4, 36, 68, 6.6, 26, 90), 'beauty': (28, 7.4, 43.5, 44, 6, 54, 85), 'windows': (45.5, 7.4, 53, 34, 7, 59, 80),
    'security': (72, 7.4, 36, 80, 6.4, 28, 88), 'stock': (74.5, 7.4, 24, 81, 5.8, 13, 90), 'loading': (72.5, 7.4, 43.5, 84, 5.6, 54, 85), 'toys': (41, 14.4, 11, 60, 14.2, 13.5, 80), 'toys2': (47, 14.4, 19.5, 32, 13.5, 8, 90), 'living1': (36.5, 14.4, 44, 38, 13, 49, 95), 'living2': (45, 14.4, 58.4, 55, 12.8, 55, 95), 'living3': (57.6, 14.4, 55.6, 68, 12.8, 59, 95), 'corridor': (30, 14.4, 52.4, 60, 13, 52.6, 85), 'delia': (55, 14.4, 49, 45, 12.6, 46, 95), 'lamps': (36, 14.4, 33, 28, 14, 24, 88), 'fashion': (60, 14.4, 41, 65, 13, 26, 88),
    'carpark': (12, 14.4, 56, 16, 15, 24, 88), 'carpark2': (8.6, 14.4, 11.5, 22, 15, 32, 88), 'garden': (27, 21.4, 12, 60, 20.5, 12, 85), 'garden2': (60, 21.4, 19, 40, 20, 8, 85), 'cafe': (35.5, 21.4, 40, 28, 20, 25, 85), 'baths': (60, 21.4, 25, 67, 19.6, 36, 90), 'screens': (31.5, 21.4, 50, 45, 20.5, 51.5, 88), 'screens2': (68, 21.4, 58, 45, 20, 50, 80), 'stairs': (66, 7.4, 19, 65.5, 9, 6, 80), 'tunnel': (34, 3.5, 24.5, 50, 3.5, 24.5, 80)}
VIEWS = {k: (v[0], up(v[1]) if k != 'cut' else v[1], v[2], v[3], up(v[4]), *v[5:]) for k, v in VIEWS.items()}
def check():
    """Everything Maps-V2 asks for, on the written package."""
    import subprocess; subprocess.run([sys.executable, ROOT + '/tools/preview/audit.py', '--map', NAME, '--strict'], check=True)

def scene(b, man):
    import render; s = render.Scene().add(b); d = man['dressing']; s.soup.all(man)
    [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, [])]
    return s
def look(b, out, want, size=(960, 540)):
    s = scene(b, MAP); s.shoot([('%s/%s.png' % (out, v), VIEWS[v][:7], VIEWS[v][7] if len(VIEWS[v]) > 7 else None) for v in want or VIEWS], size, MAP['time'])
def package(b, picture=False):
    import map as M
    os.makedirs(OUT, exist_ok=True); M.write(M.pieces(b, MAP, OUT), OUT + '/map.json')
    if picture or not os.path.exists(OUT + '/preview.png'):
        from PIL import Image
        t = OUT + '/preview.png'; scene(b, MAP).shoot([(t, VIEWS['preview'], None)], (1280, 720), MAP['time']); Image.open(t).resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(t, optimize=True)
def main():
    b = build(); a = sys.argv[1:]
    if a and a[0] == 'look': return look(b, a[1], a[2:])
    if a and a[0] == 'plan':
        s = scene(b, MAP)
        for y in (9, 17, 25): s.plan('%s/cut_%d.png' % (a[1], y), y, (1100, 940))
        return
    if a and a[0] == 'check': package(b); return check()
    package(b, 'preview' in a)
if __name__ == '__main__': main()
