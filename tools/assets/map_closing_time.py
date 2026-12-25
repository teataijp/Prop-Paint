#!/usr/bin/env python3
"""Generates the map Closing Time: structure files, scenery, manifest, preview. Design: docs/design/maps/closing_time.md
  map_closing_time.py [preview]       writes the package, and the preview picture if it is missing or asked for
  map_closing_time.py look DIR [v..]  renders the named views (default all) into DIR
  map_closing_time.py plan DIR        floor plans cut at both storeys
  map_closing_time.py check           writes the package and runs the map tools on it
x runs east, z south (the street). Ground floor feet 5, first floor feet 14, glass roof of the atrium 27.
The atrium void is x 35..60, z 19..44, its middle (48, 32)."""
import math, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', ROOT + '/tools', HERE]
from build import Build, DIR, OPP
NAME = 'closing_time'; OUT = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/' + NAME
R = random.Random(19)
pick = lambda *s: R.choice(s)
LO, HI = (-12, 1, -12), (99, 34, 80)
COP, PALE, BIRCH, WHITE, BRICK, LIGHT = 'waxed_oxidized_cut_copper', 'smooth_quartz', 'birch_planks', 'white_concrete', 'quartz_bricks', 'pearlescent_froglight'
SLAB = 'smooth_quartz_slab[type=top]'
con = lambda c: c + '_concrete'
candle = lambda c, n=3: '%s_candle[candles=%d,lit=true]' % (c, n)
line = lambda x0, z0, x1, z1: [(x, z) for x in range(min(x0, x1), max(x0, x1) + 1) for z in range(min(z0, z1), max(z0, z1) + 1)]

# ---- small kit ----
def stair_run(b, x0, x1, z, dz, y, n, s):
    """n steps from z towards dz, the first one at feet height y, closed below."""
    f = 'south' if dz > 0 else 'north'
    for i in range(n):
        for x in range(x0, x1 + 1):
            b.set(x, y + i, z + dz * i, '%s[facing=%s]' % (s, f))
            if i: b.set(x, y + i - 1, z + dz * i, '%s[facing=%s,half=top]' % (s, OPP[f]))
def shelf(b, cells, y, rows, run=4, gap=.1):
    """Wall shelving: one product per row and bay of run cells, boards between, now and then one is sold out."""
    for i, (x, z) in enumerate(cells):
        for k, goods in enumerate(rows):
            if k: b.set(x, y + 2 * k - 1, z, SLAB)
            g = goods[i // run % len(goods)]
            if g and R.random() >= gap: b.set(x, y + 2 * k, z, g)
def tree(b, x, y, z, h, r, log, leaf, w=1, seed=1):
    q = random.Random(seed); b.fill(x, y, z, x + w - 1, y + h, z + w - 1, log); c = (x + w / 2, y + h + .5, z + w / 2)
    for dx, dz in line(-r - 1, -r - 1, r + w, r + w):
        for dy in range(-r, r + 1):
            p = (x + dx, y + h + dy, z + dz); d = math.sqrt((p[0] + .5 - c[0]) ** 2 + ((p[1] + .5 - c[1]) * 1.4) ** 2 + (p[2] + .5 - c[2]) ** 2)
            if d < r + .2 - q.random() * .7 and p not in b.b: b.set(*p, leaf + '[persistent=true]')

# ---- shell ----
def paint(x, z, f):
    """Wall colour of the room on storey f that this wall cell belongs to."""
    if x > 67: return ('bricks' if f == 0 else WHITE)
    if f == 0: return 'cherry_planks' if z > 44 else 'stripped_birch_log' if z < 19 else BRICK
    return 'red_terracotta' if z > 44 else 'light_blue_concrete' if z < 19 else BRICK
def shell(b):
    b.fill(3, 2, 3, 88, 3, 60, 'stone'); b.fill(4, 4, 4, 67, 4, 59, PALE); b.fill(68, 4, 4, 87, 4, 59, 'smooth_stone')
    skin = lambda x, y, z: COP if y in (4, 13, 22) else PALE if y in (5, 14) else paint(x, z, y > 13)
    b.walls(3, 4, 3, 28, 12, 60, lambda x, y, z: COP if y == 4 else PALE if y == 5 else 'yellow_terracotta'); b.walls(67, 4, 3, 88, 12, 60, lambda x, y, z: 'stone_bricks' if y < 6 else 'bricks'); b.walls(67, 13, 3, 88, 22, 60, lambda x, y, z: COP if y in (13, 22) else PALE if y == 14 else BRICK if z < 31 else WHITE)
    b.walls(28, 4, 3, 67, 22, 60, skin)
    b.fill(27, 5, 4, 27, 11, 59, lambda x, y, z: PALE if y == 5 else 'yellow_terracotta'); b.fill(68, 5, 4, 68, 11, 59, lambda x, y, z: 'stone_bricks' if y < 6 else 'bricks') # the wings have their own paint on the shared walls
    b.fill(27, 14, 3, 27, 22, 60, lambda x, y, z: COP if y == 22 else PALE if y == 14 else BRICK); b.fill(68, 14, 4, 68, 21, 20, lambda x, y, z: PALE if y == 14 else BRICK); b.fill(68, 14, 44, 68, 21, 59, lambda x, y, z: PALE if y == 14 else WHITE) # and so have the fronts towards car park, garden and living
    # ceilings and floors: lamps lie flush in a regular grid, light blocks below them carry it down
    def ceiling(x0, z0, x1, z1, y, ox=0, oz=0, sx=8, sz=7):
        for x, z in line(x0, z0, x1, z1):
            u, v = (x - x0 - ox) % sx, (z - z0 - oz) % sz; b.set(x, y, z, LIGHT if u < 2 and v < 2 else WHITE)
    ceiling(4, 4, 27, 59, 12, 3, 4); ceiling(28, 4, 67, 18, 12, 3, 3); ceiling(28, 45, 67, 59, 12, 3, 3); ceiling(28, 19, 34, 44, 12, 3, 3, 9); ceiling(61, 19, 67, 44, 12, 2, 3, 9); ceiling(68, 4, 87, 59, 12, 3, 3)
    ceiling(29, 4, 66, 18, 22, 2, 3); ceiling(29, 45, 66, 59, 22, 2, 3); ceiling(29, 19, 34, 44, 22, 2, 3, 9); ceiling(61, 19, 66, 44, 22, 1, 3, 9); ceiling(68, 32, 87, 59, 22, 2, 3)
    b.fill(29, 13, 4, 66, 13, 59, BIRCH); b.fill(68, 13, 32, 87, 13, 59, BIRCH); b.fill(68, 13, 4, 87, 13, 31, 'smooth_sandstone'); b.fill(3, 13, 3, 26, 13, 60, 'gray_concrete'); b.fill(27, 13, 3, 27, 13, 60, COP)
    b.fill(29, 23, 4, 66, 23, 59, 'smooth_sandstone'); b.fill(68, 23, 32, 87, 23, 59, 'smooth_sandstone'); b.walls(28, 23, 3, 67, 24, 60, COP)
    # atrium: void, copper edge, lantern of glass, four pillars
    b.fill(35, 12, 19, 60, 13, 44, None); b.fill(35, 22, 19, 60, 23, 44, None); b.fill(35, 9, 19, 60, 9, 44, None)
    for y in (12, 13, 22, 23): b.walls(34, y, 18, 61, y, 45, COP)
    for y in (24, 25, 26): b.walls(34, y, 18, 61, y, 45, lambda x, y, z: COP if x in (34, 61) and z in (18, 45) or (x - 34) % 9 == 0 and z in (18, 45) or (z - 18) % 9 == 0 and x in (34, 61) else 'glass')
    b.fill(34, 27, 18, 61, 27, 45, lambda x, y, z: COP if (x - 34) % 9 == 0 or (z - 18) % 9 == 0 or x == 61 or z == 45 else 'glass')
    for x, z in ((34, 18), (61, 18), (34, 45), (61, 45)):
        for y0, y1 in ((5, 11), (14, 21)): b.fill(x, y0, z, x, y1, z, 'quartz_pillar')
    for x, z in line(43, 27, 52, 36): # Gerald's floor
        if math.hypot(x + .5 - 48, z + .5 - 32) < 5: b.set(x, 4, z, COP)
    # balustrade, open where the escalators land
    for x, z in line(35, 18, 60, 18) + line(35, 45, 60, 45) + line(34, 19, 34, 44) + line(61, 19, 61, 44):
        if not (x in (34, 61) and 30 <= z <= 33): b.set(x, 14, z, 'glass_pane')
def openings(b):
    def gate(x0, x1, z0, z1, y, h): b.fill(x0, y, z0, x1, y + h - 1, z1, None); b.fill(x0, y + h, z0, x1, y + h, z1, COP)
    gate(27, 28, 8, 14, 5, 5); gate(27, 28, 46, 52, 5, 5); gate(67, 68, 7, 13, 5, 5); gate(67, 68, 46, 52, 5, 5)
    gate(27, 28, 20, 25, 14, 4); gate(27, 28, 38, 43, 14, 4); gate(67, 67, 21, 27, 14, 5); gate(67, 67, 37, 43, 14, 5)
def windows(b):
    for x0, x1 in ((31, 42), (53, 64)): b.fill(x0, 6, 60, x1, 10, 60, 'glass'); b.fill(x0, 5, 58, x1, 5, 59, 'cherry_planks') # show windows with a low stage
    b.fill(45, 5, 60, 50, 9, 60, 'glass'); b.fill(47, 5, 60, 48, 9, 60, 'glass_pane')
    for x0, x1 in ((31, 38), (43, 52), (57, 64)): b.fill(x0, 15, 60, x1, 20, 60, 'glass')
    for x0, x1 in ((30, 38), (57, 65)): b.fill(x0, 16, 3, x1, 20, 3, 'glass')
    for x0 in (8, 16): b.fill(x0, 7, 60, x0 + 5, 10, 60, 'glass')
    b.fill(70, 15, 60, 77, 20, 60, 'glass')

# ---- the ways up and the way below ----
def stairs(b):
    # food hall to car park
    b.fill(4, 9, 8, 6, 13, 16, None); stair_run(b, 4, 6, 16, -1, 5, 9, 'polished_andesite_stairs')
    b.walls(3, 14, 5, 7, 17, 17, BRICK); b.fill(3, 18, 5, 7, 18, 17, COP); b.fill(7, 14, 5, 7, 16, 7, None); b.set(7, 14, 5, BRICK); b.fill(7, 14, 5, 7, 17, 5, BRICK); b.fill(4, 14, 5, 6, 16, 5, None); b.set(5, 17, 9, 'light[level=14]'); b.set(5, 8, 17, 'light[level=12]')
    # stock room to garden
    b.fill(85, 9, 6, 87, 13, 14, None); stair_run(b, 85, 87, 14, -1, 5, 9, 'polished_andesite_stairs'); b.fill(84, 14, 6, 84, 14, 14, 'glass_pane'); b.fill(84, 14, 15, 87, 14, 15, 'glass_pane'); b.set(86, 10, 10, 'light[level=14]')
def tunnel(b):
    """Service tunnel one block below the floor, one high. Each mouth is two cells long, so everybody can climb out."""
    for x, z in line(23, 22, 74, 22) + line(63, 10, 63, 22): b.set(x, 3, z, None); b.set(x, 2, z, 'stone_bricks' if (x + z) % 9 else 'sea_lantern')
    for x, z, dx, dz in ((23, 22, -1, 0), (74, 22, 1, 0), (63, 10, 0, -1)): b.set(x, 4, z, None); b.set(x + dx, 3, z + dz, 'smooth_stone'); b.set(x + dx, 4, z + dz, None)

# ---- ground floor ----
def atrium(b):
    for x0, z0 in ((36, 20), (57, 20), (36, 41), (57, 41)): # four equal planters
        b.fill(x0, 5, z0, x0 + 2, 5, z0 + 2, 'moss_block'); tree(b, x0 + 1, 6, z0 + 1, 3, 2, 'birch_log', 'flowering_azalea_leaves', 1, x0 + z0)
    for z0 in (22, 38): # benches along the west wall
        for z in range(z0, z0 + 4): b.set(29, 5, z, 'birch_stairs[facing=west]')
def perfume(b):
    for x0 in (33, 55): # two long low counters
        b.fill(x0, 5, 49, x0 + 7, 5, 50, 'amethyst_block')
        for x in range(x0, x0 + 8): b.set(x, 6, 49 + x % 2, candle('pink', 1 + x % 4))
    for x in (29, 66): shelf(b, line(x, 47, x, 56) if x > 60 else line(x, 53, x, 57), 5, [['amethyst_block'], [con('pink')], ['amethyst_block']])
    # east window: a pyramid of parcels. West window: one lady and her suitcase
    for y, x0, x1 in ((6, 57, 61), (7, 58, 60), (8, 59, 59)): b.fill(x0, y, 59, x1, y, 59, con('pink'))
    b.set(39, 6, 59, 'barrel[facing=north]')
RAIN = ['red', 'orange', 'yellow', 'lime', 'green', 'cyan', 'light_blue', 'blue', 'purple']
def cloth(b):
    for x in range(30, 66): # the rainbow wall
        c = RAIN[(x - 30) // 4] + '_wool'
        for y in (5, 7, 9): R.random() > .07 and b.set(x, y, 4, c)
        for y in (6, 8): b.set(x, y, 4, 'birch_slab[type=top]')
    for x0, c in ((36, 'red'), (55, 'blue')): b.fill(x0, 5, 10, x0 + 3, 5, 12, c + '_wool'); b.fill(x0, 6, 10, x0 + 3, 6, 11, c + '_wool')
    for z in range(14, 18): b.set(29, 5, z + 0, 'loom[facing=east]')
def food_hall(b):
    # bakery along the north wall
    b.fill(9, 5, 4, 26, 11, 4, 'bricks')
    for x in range(11, 25, 2):
        for y in (5, 7): b.set(x, y, 4, 'smoker[facing=south,lit=%s]' % str((x + y) % 4 == 0).lower())
    b.fill(12, 5, 8, 22, 5, 8, BIRCH)
    for x in (12, 13, 21, 22): b.set(x, 6, 8, 'cake')
    # tall shelves on the walls only
    for cells in (line(4, 20, 4, 55), line(26, 19, 26, 42)): shelf(b, cells, 5, [['barrel[facing=up]', 'hay_block', 'pumpkin'], ['pumpkin', 'barrel[facing=up]', 'melon'], ['hay_block', 'melon', 'barrel[facing=up]']], 6)
    # two low rows and the pyramid between them
    b.fill(14, 5, 16, 15, 5, 22, 'hay_block'); b.fill(14, 5, 34, 15, 5, 40, 'pumpkin')
    for i in range(4):
        for x, z in line(12 + i, 25 + i, 18 - i, 31 - i): b.set(x, 5 + i, z, 'melon')
    for x in (9, 15, 21): b.fill(x, 5, 49, x, 5, 53, PALE); b.fill(x - 1, 5, 49, x - 1, 5, 53, PALE)
# ---- staff wing ----
def security(b):
    """The hunters wait here. Full blocks on every side, two shutters."""
    b.walls(68, 5, 26, 81, 11, 37, 'stone_bricks'); b.fill(69, 5, 27, 80, 9, 36, None); b.fill(69, 10, 27, 80, 10, 36, WHITE); b.fill(67, 5, 26, 68, 11, 37, BRICK); b.fill(67, 5, 26, 67, 5, 37, PALE)
    for x in (71, 77):
        for z in (30, 33): b.set(x, 10, z, LIGHT)
    rows = [con('white'), con('red'), con('red'), con('white')]
    b.fill(68, 5, 28, 68, 8, 35, None); b.fill(67, 5, 28, 67, 8, 35, lambda x, y, z: rows[y - 5]); b.fill(74, 5, 26, 78, 8, 26, lambda x, y, z: rows[y - 5])
    for z in range(29, 35): b.set(80, 5, z, 'barrel[facing=west]'); b.set(80, 6, z, 'barrel[facing=west]')
def stock(b):
    crates = ['oak_planks', 'barrel[facing=up]', 'spruce_planks']
    shelf(b, line(70, 4, 82, 4), 5, [['oak_planks', 'spruce_planks', 'barrel[facing=up]'], ['barrel[facing=up]', 'oak_planks', 'spruce_planks'], ['spruce_planks', 'barrel[facing=up]', 'oak_planks']], 5)
    b.fill(72, 5, 13, 74, 6, 15, 'oak_planks'); b.fill(87, 5, 19, 87, 6, 24, 'barrel[facing=up]') # one pallet, one stack
    b.fill(69, 5, 55, 71, 6, 59, 'spruce_planks'); b.fill(87, 5, 40, 87, 6, 44, 'oak_planks')
    # the lorry, five wide, with a crawlspace below
    for z in (47, 55):
        for x in (78, 82): b.set(x, 5, z, con('black'))
    b.fill(78, 6, 46, 82, 9, 56, con('white')); b.fill(79, 7, 46, 81, 8, 55, None); b.fill(78, 9, 46, 82, 9, 56, con('cyan')); b.fill(78, 6, 57, 82, 8, 58, con('cyan')); b.fill(79, 7, 58, 81, 8, 58, 'light_blue_stained_glass')
    b.fill(79, 7, 53, 81, 7, 55, 'oak_planks'); b.fill(76, 5, 60, 84, 9, 60, con('white'))

# ---- first floor ----
def toys(b):
    cube = lambda c, x, y, z: b.fill(x, y, z, x + 1, y + 1, z + 1, con(c))
    for x, z in line(33, 7, 39, 12): # a castle of cubes, open to the south
        if x in (33, 39) or z == 7: b.fill(x, 14, z, x, 15, z, con(('red', 'yellow', 'blue')[(x + z) // 2 % 3]))
    for x, z, c in ((33, 7, 'yellow'), (39, 7, 'yellow'), (33, 12, 'red'), (39, 12, 'red')): b.fill(x, 14, z, x, 17, z, con(c))
    for c, x, y, z in (('red', 57, 14, 9), ('blue', 59, 14, 9), ('yellow', 61, 14, 9), ('yellow', 58, 16, 9), ('red', 60, 16, 9), ('blue', 59, 18, 9)): cube(c, x, y, z) # big building blocks
    for x in (29, 66): shelf(b, line(x, 5, x, 16), 14, [['note_block', con('blue'), con('red')], [con('yellow'), 'note_block', con('blue')]], 4)
def fashion(b):
    b.fill(38, 13, 50, 57, 13, 53, 'red_wool')
    for x0 in (39, 50): # two rows of chairs on each side of the runway
        for x in range(x0, x0 + 7): b.set(x, 14, 47, 'birch_stairs[facing=north]')
    w = [['red_wool', 'white_wool'], ['white_wool', 'black_wool'], ['black_wool', 'red_wool']]
    for x in (29, 66): shelf(b, line(x, 47, x, 57), 14, w, 4)
def garden(b):
    X0, X1, Z0, Z1 = 68, 87, 4, 30
    b.walls(67, 14, 3, 88, 14, 31, PALE); b.fill(88, 15, 4, 88, 20, 30, lambda x, y, z: COP if z % 7 == 3 else 'glass'); b.fill(68, 15, 3, 87, 20, 3, lambda x, y, z: COP if x % 7 == 4 else 'glass')
    b.fill(68, 14, 31, 87, 22, 31, WHITE); b.fill(68, 14, 31, 87, 14, 31, PALE); b.fill(74, 14, 31, 79, 18, 31, None)
    for i in range(10): # gable roof of glass
        y = 21 + i // 2
        for z in range(3, 32):
            for x in (68 + i, 87 - i): b.set(x, y, z, COP if z % 7 == 3 or i == 9 else 'glass')
        for z in (3, 31): b.fill(68 + i, 21, z, 87 - i, y, z, 'glass' if z == 3 else WHITE)
    b.fill(67, 14, 21, 67, 18, 27, None); b.fill(67, 19, 21, 67, 19, 27, COP)
    for x, z in line(72, 13, 81, 22): # the round bed with the old tree
        d = math.hypot(x + .5 - 77, z + .5 - 18)
        if d < 3.1: b.set(x, 14, z, 'moss_block'); 2 < d and R.random() < .55 and b.set(x, 15, z, pick('azalea', 'flowering_azalea'))
    tree(b, 76, 15, 17, 5, 4, 'oak_log', 'oak_leaves', 2, 5)
    for x in range(70, 82): b.set(x, 14, 4, 'spruce_planks'); b.set(x, 15, 4, 'potted_red_tulip' if (x // 4) % 2 else 'potted_white_tulip') # flower tables
    for z in range(19, 29): b.set(87, 14, z, 'spruce_planks'); b.set(87, 15, z, 'potted_red_tulip' if (z // 4) % 2 else 'potted_white_tulip')
    for z in range(6, 17): b.set(69, 14, z, 'azalea_leaves[persistent=true]')
    for x, z in ((71, 9), (71, 26), (83, 26), (82, 18)): b.set(x, 18, z, 'light[level=14]')
def living(b):
    def stage(z0, z1, c):
        for z in (z0 - 1, z1 + 1): b.fill(81, 14, z, 87, 17, z, con(c))
        b.fill(87, 14, z0, 87, 17, z1, con(c))
    stage(34, 40, 'blue'); stage(43, 49, 'yellow'); stage(52, 58, 'green')
    for z in (35, 37, 39): b.bed(85, 14, z, 'white_bed', 'east') # the bedroom
    for z in (36, 38): b.set(86, 14, z, 'barrel[facing=up]')
    for z in range(43, 50): b.set(86, 14, z, 'furnace[facing=west,lit=%s]' % str(z == 46).lower() if z % 2 == 0 else 'barrel[facing=up]') # the kitchen
    for z in range(52, 59): b.fill(86, 14, z, 86, 16, z, 'bookshelf') # the study
    b.set(83, 14, 55, 'birch_stairs[facing=west]')
    for z in range(47, 55): b.set(69, 14, z, 'birch_stairs[facing=west]')
    for x in (74, 75): # the long table, laid for eight
        for z in range(38, 43): b.set(x, 14, z, 'birch_slab[type=top]')
    for z in (38, 39, 41, 42): b.set(73, 14, z, 'birch_stairs[facing=west]'); b.set(76, 14, z, 'birch_stairs[facing=east]')
    for z0, z1, c in ((36, 38, 'light_blue'), (45, 47, 'orange'), (54, 56, 'lime')):
        for x, z in line(82, z0, 84, z1): (x, 14, z) not in b.b and b.set(x, 14, z, c + '_carpet')
def car_park(b):
    for x0, z0, x1, z1 in ((3, 3, 26, 3), (3, 60, 26, 60), (3, 3, 3, 60)): b.fill(x0, 14, z0, x1, 14, z1, PALE); b.fill(x0, 15, z0, x1, 15, z1, 'iron_bars')
    for z in range(23, 57, 5): b.fill(4, 13, z, 8, 13, z, con('white')) # bays
    for z0 in (10, 46): b.fill(16, 14, z0, 17, 14, z0 + 8, 'moss_block'); b.fill(16, 15, z0, 17, 15, z0 + 8, 'azalea_leaves[persistent=true]')
    for x in range(12, 22): b.set(x, 14, 58, con('red') if x % 2 else con('white'))
    b.fill(25, 14, 30, 26, 15, 33, 'barrel[facing=up]')
    for z in (14, 32, 50): b.fill(12, 14, z, 12, 18, z, 'dark_oak_fence'); b.set(12, 19, z, 'lantern')
    for z0, z1 in ((19, 26), (37, 44)): b.fill(25, 18, z0, 26, 18, z1, COP) # canopies over the doors
    for x, z in ((8, 27), (8, 42), (20, 20), (20, 40)): b.set(x, 18, z, 'light[level=12]')

# ---- what one sees outside ----
def street(b):
    b.fill(-12, 3, 61, 99, 3, 80, lambda x, y, z: 'gray_concrete' if z > 64 else 'smooth_stone'); b.fill(-12, 4, 61, 99, 4, 63, 'smooth_stone'); b.fill(-12, 4, 71, 99, 4, 80, 'smooth_stone')
    for x in range(-12, 99, 5): b.fill(x, 3, 67, x + 1, 3, 67, con('white'))
    for x in range(22, 80, 14): b.fill(x + 6, 5, 72, x + 6, 8, 72, 'dark_oak_fence'); b.set(x + 6, 9, 72, 'lantern')
    def house(x0, x1, z0, z1, h, m, front):
        b.walls(x0, 4, z0, x1, h, z1, m); b.fill(x0, h, z0, x1, h, z1, 'dark_prismarine')
        for y in range(6, h - 2, 4):
            for p in range(x0 + 2, x1 - 1, 3) if front in 'ns' else range(z0 + 2, z1 - 1, 3):
                g = pick('ochre_froglight', 'yellow_stained_glass', 'blue_stained_glass', 'black_stained_glass', 'black_stained_glass')
                b.fill(*((p, y, z0, p, y + 1, z0) if front == 'n' else (p, y, z1, p, y + 1, z1) if front == 's' else (x1, y, p, x1, y + 1, p)), g)
    ms = ['bricks', 'light_gray_terracotta', 'brown_terracotta', 'blue_terracotta', 'mud_bricks', 'cyan_terracotta', 'white_terracotta']; x, i = -12, 0
    while x < 94: w = 10 + (i * 5) % 7; house(x, min(x + w, 99), 74, 80, 14 + (i * 7) % 13, ms[i % 7], 'n'); x += w + 1; i += 1
    z = -12
    while z < 58: w = 11 + (i * 5) % 6; house(-12, -5, z, z + w, 15 + (i * 5) % 12, ms[i % 7], 'e'); z += w + 1; i += 1
    x = -3
    while x < 24: house(x, x + 9, -12, -5, 14 + (i * 7) % 9, ms[i % 7], 's'); x += 10; i += 1
    b.fill(-12, 3, -12, 2, 3, 60, 'gray_concrete'); b.fill(3, 3, -12, 99, 3, 2, 'gray_concrete')

def light(b):
    """Unseen light between the lamps, four above each floor, so that no corner of a room is dim."""
    for y in (9, 11, 18, 21):
        for x, z in line(5, 5, 87, 58):
            if (x - 6) % 5 or (z - 6) % 5 or (x, y, z) in b.b or (x, y - 1, z) in b.b: continue
            if y > 13 and x < 28 and (y > 18 or x % 2 or z % 2): continue # the car park keeps some evening
            b.set(x, y, z, 'light[level=14]')
    for x, y, z in ((80, 5, 48), (80, 5, 52), (80, 5, 56), (84, 9, 28), (84, 9, 32), (84, 9, 36), (76, 9, 24), (5, 9, 6), (5, 12, 12), (86, 12, 10), (84, 17, 40), (84, 17, 52), (84, 17, 46), (84, 17, 34), (84, 17, 58)): (x, y, z) not in b.b and b.set(x, y, z, 'light[level=13]')
def build():
    R.seed(19); b = Build()
    for f in (shell, openings, windows, atrium, perfume, cloth, food_hall, security, stock, toys, fashion, garden, living, car_park, stairs, tunnel, street, light): f(b)
    b.connect(); return b

# ---- scenery ----
def M_(mesh, x, y, z, yaw=0, scale=1, **motion): return {'mesh': 'closing_time/' + mesh, 'pos': [x, y, z], **({'yaw': yaw} if yaw else {}), **({'scale': scale} if scale != 1 else {}), **({'motion': motion} if motion else {})}
def T_(text, x, y, z, yaw=0, size=1.1, color='#f2c14e', outline='#5a3a1a', **k): return {'text': text, 'pos': [x, y, z], 'yaw': yaw, 'size': size, 'style': 'bold', 'color': color, 'outline': outline, 'glow': True, **k}
def scenery():
    s = [M_('gerald', 48, 5, 31.6), M_('escalator', 48, 5, 32), M_('escalator', 48, 5, 32, 180), M_('bottle_stand', 48, 5, 52), M_('bottle', 48, 5.94, 52, type='spin', axis='y', degrees_per_second=12), M_('rabbit', 48, 14, 7.6)]
    s += [M_('lady_teal', 41.5, 14, 51.9, 180), M_('gent', 48, 14, 51.9, 180), M_('lady_red', 54.5, 14, 51.9, 180), M_('lady_red', 36.5, 6, 59, 0)]
    s += [M_('till', x, 6, 51.5, 90) for x in (9, 15, 21)] + [M_('bread', 15.5, 6, 8.5), M_('bread', 18.6, 6, 8.5)]
    s += [M_('forklift', 73.5, 5, 18.6, 180), M_('car_red', 6.4, 14, 30.9, -90), M_('car_teal', 6.4, 14, 45.9, -90), M_('car_red', 22, 14, 53, 180)]
    return s
def texts():
    return [T_('CLOTH', 48, 13, 19.09), T_('TOYS', 48, 23, 19.09), T_('PERFUME', 48, 13, 44.91, 180), T_('FASHION', 48, 23, 44.91, 180), T_('FOOD HALL', 29.09, 8.4, 32, -90), T_('GARDEN', 66.91, 20.6, 24.5, 90), T_('LIVING', 66.91, 20.6, 40.5, 90),
            T_('WE ARE CLOSED', 66.91, 10.2, 32, 90, .9), T_("PUMPERNICKEL'S", 26.86, 20.4, 32, 90, 2.6, '#ff5a8a', '#4a1030', depth=.2)]
spot = lambda x, y, z, yaw=0: {'pos': [x, y, z], 'yaw': yaw}
box = lambda *a: {'from': list(a[:3]), 'to': list(a[3:])}
MAP = {
    'format': 1, 'id': 'paintedprophunt:closing_time', 'name': 'Closing Time', 'description': "Pumpernickel's, the grandest store in town, a few minutes after closing. Two bright floors, seven departments, one balloon giraffe. Everything has its place on the shelf. One thing too many does not.", 'players': {'min': 6, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(*LO, *HI), 'time': 11700, 'weather': 'clear', 'safe': spot(43.5, 5, 46.5, 180),
    'spawns': {
        'hiders': [spot(43.5, 5, 46.5, 180), spot(52.5, 5, 46.5, 180), spot(40.5, 5, 32.5, -90), spot(55.5, 5, 31.5, 90), spot(44.5, 5, 16.5, 180), spot(51.5, 5, 16.5, 180), spot(31.5, 5, 19.5, 90), spot(31.5, 5, 44.5, 90),
                   spot(40.5, 14, 47.5 - 1, 0), spot(47.5, 14, 48.9, 0), spot(55.5, 14, 46.5, 0), spot(40.5, 14, 16.5, 180), spot(48.5, 14, 16.5, 180), spot(55.5, 14, 16.5, 180), spot(31.5, 14, 28.5, 90), spot(64.5, 14, 36.5, -90)],
        'seekers': [spot(x + .5, 5, z + .5, 90) for x in (71, 73, 75) for z in (29, 31, 33)],
        'conversions': [spot(73.5, 5, 32.5, 90), spot(76.5, 5, 32.5, 90), spot(84.5, 5, 32.5, 0), spot(74.5, 5, 41.5, 90), spot(14.5, 14, 36.5, 180)]},
    'waiting': box(67, 4, 26, 81, 11, 37),
    'doors': [{'id': 'shutter', 'region': box(67, 5, 28, 67, 8, 35), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 60}, 'sound': 'minecraft:block.iron_door.open'},
              {'id': 'stock_shutter', 'region': box(74, 5, 26, 78, 8, 26), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 60}, 'sound': 'minecraft:block.iron_door.open'}],
    'play': box(4, 3, 4, 87, 29, 59), 'spectate': box(-4, 3, -4, 95, 33, 72), 'protected': [],
    'dressing': {
        'mobs': [{'type': 'minecraft:sheep', 'name': 'the supplier', 'pos': [47.5, 5, 8.5], 'yaw': 90, 'area': box(42, 5, 7, 53, 5, 9), 'nbt': {'Color': 6}}, {'type': 'minecraft:cat', 'pos': [20.5, 5, 28.5], 'yaw': 90, 'area': box(20, 5, 24, 23, 5, 34), 'nbt': {'variant': 'minecraft:red'}}],
        'npcs': [{'type': 'minecraft:villager', 'name': 'baker', 'pos': [17.5, 5, 6.5], 'yaw': 0, 'nbt': {'VillagerData': {'type': 'minecraft:plains', 'profession': 'minecraft:butcher', 'level': 1}}}, {'type': 'minecraft:villager', 'name': 'gardener', 'pos': [72.5, 14, 17.5], 'yaw': -90, 'nbt': {'VillagerData': {'type': 'minecraft:plains', 'profession': 'minecraft:farmer', 'level': 1}}}],
        'props': [], 'moving': []},
    'scenery': scenery(), 'texts': texts()}

# eye of a hunter: 2.4 above the floor
VIEWS = {
    'preview': (59.5, 16.6, 46.2, 45, 12.5, 27, 88), 'entrance': (50.6, 7.4, 57, 47.4, 9.4, 36, 85), 'release': (66, 7.4, 32, 48, 10, 32, 88), 'gallery': (33, 16.4, 43, 52, 13, 27, 88), 'gallery_south': (48.5, 16.4, 46.6, 48, 15.5, 20, 88), 'gallery_north': (47, 16.4, 16.5, 48, 15.5, 44, 88), 'ground_west': (31, 7.4, 43, 52, 10, 27, 88),
    'perfume': (31, 7.4, 45.5, 52, 6.4, 54, 85), 'windows': (45, 7.4, 53.5, 36, 7, 60, 80), 'cloth': (48, 7.4, 20, 47, 7, 4, 90), 'food_hall': (25.6, 7.4, 48.5, 10, 6.4, 24, 85), 'food_hall_north': (15.5, 7.4, 44, 15.5, 6.8, 5, 80), 'bakery': (22, 7.4, 14.5, 16, 6.4, 4, 85), 'checkouts': (24, 7.4, 57.5, 9, 6, 46, 85),
    'stock': (70, 7.4, 23, 79, 6.6, 5, 88), 'loading': (71, 7.4, 40, 82, 6.8, 54, 88), 'security': (70, 7.4, 35.6, 79, 6.6, 28, 90),
    'toys': (55, 16.4, 20 - 2.6, 45, 16, 6, 90), 'toys_west': (62, 16.4, 16, 38, 15.4, 8, 85), 'fashion': (33, 16.4, 46.6, 52, 15, 54, 85), 'garden': (69, 16.4, 27, 80, 17.5, 12, 90), 'living': (69.5, 16.4, 41, 84, 15, 47, 95), 'living_south': (70, 16.4, 57.6, 85, 15, 45, 90), 'car_park': (10, 16.4, 57, 21, 17.5, 28, 85), 'car_park_north': (12, 16.4, 8.5, 20, 17, 40, 85)}

def check():
    """Everything the design documents ask for, on the written package."""
    import subprocess
    for t in ('audit.py --strict', 'nooks.py', 'open.py', 'fit.py'):
        f, *o = t.split(); p = ROOT + '/tools/preview/' + f
        if os.path.exists(p): subprocess.run([sys.executable, p, '--map', NAME, *o])
def scene(b, man):
    import render; s = render.Scene().add(b); d = man['dressing']; s.soup.all(man)
    [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, [])]
    return s
def look(b, out, want, size=(960, 540)): scene(b, MAP).shoot([('%s/%s.png' % (out, v), VIEWS[v], None) for v in want or VIEWS], size, MAP['time'])
def package(b, picture=False):
    import map as M
    os.makedirs(OUT, exist_ok=True); M.write(M.pieces(b, MAP, OUT), OUT + '/map.json')
    if picture or not os.path.exists(OUT + '/preview.png'):
        from PIL import Image
        t = OUT + '/preview.png'; scene(b, MAP).shoot([(t, VIEWS['preview'], None)], (1280, 720), MAP['time']); Image.open(t).resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(t, optimize=True)
def main():
    b = build(); a = sys.argv[1:]
    if a and a[0] == 'look': return look(b, a[1], a[2:])
    if a and a[0] == 'plan': s = scene(b, MAP); return [s.plan('%s/cut_%d.png' % (a[1], y), y, (1100, 940)) for y in (9, 19)]
    if a and a[0] == 'check': package(b); return check()
    package(b, 'preview' in a)
if __name__ == '__main__': main()
