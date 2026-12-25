#!/usr/bin/env python3
"""Generates the map "Detention": an airy old school on an autumn afternoon. Plan: docs/design/maps/detention.md.
  map_detention.py                     writes the package
  map_detention.py look DIR [view ...] renders design views ("plan" for the floor plan)
x runs east, z south. Feet: yard 8, indoors 9, stage 11, tree house 15, pool basin 7."""
import json, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
from build import Build, HOR, DIR, OPP, CW, CCW
import map as base
from map import spot, box
R = random.Random(11)
MAP = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/detention'
LO, HI = (-7, 0, -7), (102, 46, 90)
G, Y = 9, 8
WALL, CEIL, WOOD = 'smooth_quartz', 'white_concrete', 'stripped_oak_log'
X0, X1, Z0, Z1 = 4, 91, 4, 67                       # outer walls
LAWN = (32, 26, 63, 45)
# name: (rectangles of the clear space before cladding, ceiling level, floor, dado, roof)
ROOMS = {
    'corridor':  ([(25, 5, 30, 52), (65, 5, 70, 52), (25, 19, 70, 24), (25, 47, 70, 52)], 15, 'smooth_sandstone', 'warped_planks', 'flat'),
    'detention': ([(5, 5, 23, 26)], 17, 'birch_planks', 'orange_concrete', 'hip'),
    'gym':       ([(5, 28, 23, 52)], 20, 'birch_planks', 'light_blue_concrete', 'hip'),
    'canteen':   ([(5, 54, 36, 66)], 16, 'smooth_sandstone', 'yellow_concrete', 'hip'),
    'hall':      ([(38, 47, 57, 66)], 21, 'smooth_sandstone', 'warped_planks', 'hip'),
    'office':    ([(59, 54, 70, 66)], 16, 'oak_planks', 'red_concrete', 'hip'),
    'theatre':   ([(32, 5, 63, 17)], 20, 'oak_planks', 'red_concrete', 'hip'),
    'pool':      ([(72, 5, 90, 22)], 17, 'smooth_quartz', 'light_blue_concrete', 'glass'),
    'library':   ([(72, 24, 90, 45)], 19, 'oak_planks', 'green_concrete', 'hip'),
    'art':       ([(72, 47, 90, 66)], 16, 'birch_planks', WALL, 'hip')}

CELL = {}
for _n in ROOMS:
    for a, c, d, e in ROOMS[_n][0]:
        for _x in range(a, d + 1):
            for _z in range(c, e + 1):
                if _n == 'corridor' or CELL.get((_x, _z)) in (None, 'corridor'): CELL[_x, _z] = _n
def built(x, z): return X0 <= x <= X1 and Z0 <= z <= Z1 and not (LAWN[0] <= x <= LAWN[2] and LAWN[1] <= z <= LAWN[3])
def height(x, z): return max(ROOMS[CELL[x + i, z + j]][1] for i in (-1, 0, 1) for j in (-1, 0, 1) if (x + i, z + j) in CELL)
def shell(b):
    for x in range(LO[0], HI[0] + 1):
        for z in range(LO[2], HI[2] + 1):
            b.set(x, 5, z, 'dirt'); b.set(x, 6, z, 'dirt')
            if not built(x, z): b.set(x, 7, z, 'grass_block'); continue
            b.set(x, 7, z, 'stone_bricks'); n = CELL.get((x, z))
            if n: b.set(x, 8, z, ROOMS[n][2]); b.set(x, ROOMS[n][1], z, CEIL)
            else:
                h = height(x, z); b.set(x, 8, z, 'stone_bricks'); b.fill(x, 9, z, x, h, z, 'bricks'); b.set(x, h, z, 'smooth_sandstone')

# windows: axis, line, spans, from, to
WIN = [('x', X0, ((7, 10), (13, 16), (20, 23)), 11, 15), ('x', X0, ((30, 33), (36, 39), (42, 45), (48, 50)), 13, 18), ('x', X0, ((56, 59), (61, 64)), 11, 14), ('x', X1, ((7, 10), (12, 15), (17, 20)), 11, 15), ('x', X1, ((26, 29), (31, 34), (36, 39), (41, 43)), 11, 17), ('x', X1, ((49, 52), (55, 58), (61, 64)), 11, 14),
       ('z', Z0, ((8, 11), (16, 19), (75, 78), (84, 87)), 11, 14), ('z', Z0, ((27, 29), (66, 68)), 10, 13), ('z', Z1, ((7, 10), (18, 21), (27, 30), (32, 35), (74, 77), (85, 88)), 11, 14), ('z', Z1, ((40, 43), (52, 55)), 10, 18), ('z', Z1, ((46, 49),), 16, 18),
       ('z', 46, ((39, 44), (51, 56)), 10, 18), ('z', 46, ((46, 49),), 15, 18), ('z', 46, ((32, 35), (60, 63)), 10, 13), ('z', 25, ((33, 37), (39, 43), (52, 56), (58, 62)), 10, 13), ('x', 31, ((28, 32), (38, 42)), 10, 13), ('x', 64, ((28, 32), (38, 42)), 10, 13)]
# doors: walls and claddings they go through (x0, z0, x1, z1), height
DOORS = [(23, 10, 24, 13, 4), (23, 19, 24, 22, 4), (19, 26, 22, 28, 4), (23, 31, 24, 34, 4), (23, 47, 24, 50, 4), (12, 52, 15, 54, 4), (36, 58, 38, 61, 5), (28, 53, 31, 54, 4), (31, 9, 32, 12, 4), (46, 17, 49, 18, 4),
         (71, 9, 72, 12, 4), (79, 22, 82, 24, 4), (71, 30, 72, 34, 4), (79, 45, 82, 47, 4), (71, 48, 72, 51, 4), (57, 56, 59, 59, 5), (64, 53, 67, 54, 4)]
OUT = [(46, 67, 49, 67, 0, 1, 5), (12, 66, 15, 67, 0, 1, 4), (79, 66, 82, 67, 0, 1, 4), (46, 46, 49, 47, 0, -1, 4), (46, 24, 49, 25, 0, 1, 4), (30, 34, 31, 36, 1, 0, 4), (64, 34, 65, 36, -1, 0, 4)]
def clad(b):
    """Inner face of every room: skirting, dado three high, plain wall, wooden cornice. Rooms get a layer of their own, corridors take over the shared wall."""
    for (x, z), n in CELL.items():
        c = ROOMS[n][1]
        for f in HOR:
            d = DIR[f]; w = (x + d[0], z + d[2])
            if w in CELL or not built(*w): continue
            far = (w[0] + d[0], w[1] + d[2]); own = n not in ('corridor',) and not (n == 'hall' and z < 54) or not built(*far); at = (x, z) if own else w
            for y in range(9, c):
                s = b.get(w[0], y, w[1])[0]
                if s == 'minecraft:air' or 'glass' in s: continue
                b.set(at[0], y, at[1], WOOD + '[axis=%s]' % ('x' if d[2] else 'z') if y == c - 1 else ROOMS[n][3] if y < (11 if n in ('corridor', 'hall') else 12) else WALL)
    for x, dx in ((30, 1), (65, -1)): # clean corners round the lawn
        for z, dz in ((24, 1), (47, -1)):
            for i, j in ((x, z), (x, z + dz), (x + dx, z)): b.fill(i, 9, j, i, 14, j, WALL); b.fill(i, 9, j, i, 10, j, 'warped_planks'); b.set(i, 14, j, WOOD)
def openings(b):
    for a, l, spans, y0, y1 in WIN:
        for p, q in spans: b.fill(*((p, y0, l, q, y1, l) if a == 'z' else (l, y0, p, l, y1, q)), 'glass_pane')
    for x0, z0, x1, z1, h in DOORS: b.fill(x0, 9, z0, x1, 8 + h, z1, None)
    for x0, z0, x1, z1, dx, dz, h in OUT: b.fill(x0, 9, z0, x1, 8 + h, z1, None)
def frames(b):
    for x0, z0, x1, z1, h in DOORS + [(*o[:4], o[6]) for o in OUT]:
        ax = 'x' if min((x1 - x0), 9) >= 3 and z1 - z0 < 3 else 'z'; b.fill(x0, 8, z0, x1, 8, z1, 'smooth_sandstone'); b.fill(x0, 9, z0, x1, 8 + h, z1, None); b.fill(x0, 9 + h, z0, x1, 9 + h, z1, WOOD + '[axis=%s]' % ax)
        for q in (-1, 1):
            if ax == 'x': u = x0 - 1 if q < 0 else x1 + 1; b.fill(u, 9, z0, u, 9 + h, z1, WOOD)
            else: u = z0 - 1 if q < 0 else z1 + 1; b.fill(x0, 9, u, x1, 9 + h, u, WOOD)
    for x0, z0, x1, z1, dx, dz, h in OUT:
        f = {(1, 0): 'west', (-1, 0): 'east', (0, 1): 'north', (0, -1): 'south'}[(dx, dz)]; a = (x0, z1 + 1, x1, z1 + 1) if dz > 0 else (x0, z0 - 1, x1, z0 - 1) if dz < 0 else (x1 + 1, z0, x1 + 1, z1) if dx > 0 else (x0 - 1, z0, x0 - 1, z1)
        b.fill(a[0], 8, a[1], a[2], 8, a[3], 'stone_brick_stairs[facing=%s]' % f)
def roofs(b):
    SL = 'dark_prismarine'
    for n, (rects, c, _f, _d, kind) in ROOMS.items():
        if n == 'corridor':
            for (x, z), m in CELL.items():
                if m != n: continue
                sky = x in (27, 28, 67, 68) and z % 6 in (1, 2, 3) or z in (21, 22) and 31 <= x <= 64 and x % 6 in (1, 2, 3) or z in (49, 50) and x % 6 in (1, 2, 3)
                b.set(x, c, z, 'glass' if sky else CEIL); b.set(x, c + 1, z, None if sky else 'deepslate_tile_slab')
            continue
        x0, z0, x1, z1 = rects[0]; x0 -= 1; z0 -= 1; x1 += 1; z1 += 1
        if n == 'hall': z0 = 46
        if kind == 'glass':
            for x in range(x0 + 1, x1):
                for z in range(z0 + 1, z1): b.set(x, c, z, 'glass' if (x - x0) % 6 and (z - z0) % 7 and x0 + 2 < x < x1 - 2 and z0 + 2 < z < z1 - 2 else CEIL)
            b.walls(x0, c + 1, z0, x1, c + 1, z1, 'smooth_sandstone_slab'); continue
        top = min(5, (min(x1 - x0, z1 - z0) + 1) // 2 - 1)
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                l = [('east', x - x0), ('west', x1 - x), ('south', z - z0), ('north', z1 - z)]; f, d = min(l, key=lambda q: q[1]); y = c + 1 + min(d, top)
                b.set(x, y, z, SL + '_stairs[facing=%s]' % f if d < top else SL + '_slab')
                if 0 < d < top: b.set(x, y - 1, z, SL)
    for x, o in ((37, 36), (58, 59)): b.fill(x, 16, 46, x, 21, 53, WALL); b.fill(o, 17, 46, o, 21, 53, 'bricks') # hall walls above the corridor
    for (x, z) in {(x, z) for x in range(X0 - 1, X1 + 2) for z in range(Z0 - 1, Z1 + 2) if not built(x, z) and not (LAWN[0] < x < LAWN[2] and LAWN[1] < z < LAWN[3])}: # cornice outside
        f = next((f for f in HOR if built(x + DIR[f][0], z + DIR[f][2])), None)
        if f: h = height(x + DIR[f][0], z + DIR[f][2]); b.set(x, h, z, 'smooth_sandstone_stairs[facing=%s,half=top]' % f) if (x, h, z) not in b.b else None
TX, TZ = (44, 51), (60, 67)
def tower(b):
    """Clock tower over the front door, closed below by the hall's ceiling."""
    for x in range(TX[0], TX[1] + 1):
        for z in range(TZ[0], TZ[1] + 1):
            e = x in TX or z in TZ
            if e: b.fill(x, 22, z, x, 36, z, 'bricks'); b.set(x, 28, z, 'smooth_sandstone'); b.set(x, 36, z, 'smooth_sandstone')
            else: b.fill(x, 22, z, x, 36, z, None)
    for i in range(5):
        for x in range(TX[0] - 1 + i, TX[1] + 2 - i):
            for z in range(TZ[0] - 1 + i, TZ[1] + 2 - i):
                l = [('east', x - TX[0] + 1 - i), ('west', TX[1] + 1 - i - x), ('south', z - TZ[0] + 1 - i), ('north', TZ[1] + 1 - i - z)]; f, d = min(l, key=lambda q: q[1]); b.set(x, 37 + i, z, 'dark_prismarine_stairs[facing=%s]' % f if d == 0 else 'dark_prismarine')
    b.set(47, 42, 63, 'dark_prismarine_slab'); b.set(48, 42, 63, 'dark_prismarine_slab'); b.set(47, 42, 64, 'dark_prismarine_slab'); b.set(48, 42, 64, 'dark_prismarine_slab')

# ---------------------------------------------------------------- the ten rooms
def desk(b, x, z, f, wood='oak'): d = DIR[OPP[f]]; b.set(x, 9, z, '%s_trapdoor[half=top,facing=%s]' % (wood, f)); b.set(x + d[0], 9, z + d[2], '%s_stairs[facing=%s]' % (wood, OPP[f]))
def row(b, cells, y, s): [b.set(x, y, z, s) for x, z in cells]
def lockers(b, x0, z0, x1, z1, f):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1): b.door(x, 9, z, 'waxed_oxidized_copper_door', f)
def border(b, x0, z0, x1, z1, s): b.walls(x0, 8, z0, x1, 8, z1, s)
def niche(b, x0, z0, x1, z1): b.fill(x0, 8, z0, x1, 8, z1, 'smooth_sandstone'); b.fill(x0, 9, z0, x1, 10, z1, None)
def corridors(b):
    """Lockers and prize pots stand in niches of the wall, so the way stays free. A bench under the window at each north end."""
    for x, z0, f in ((24, 37, 'east'), (71, 15, 'west'), (71, 37, 'west')): niche(b, x, z0, x, z0 + 7); lockers(b, x, z0, x, z0 + 7, f)
    for x0 in (37, 52): niche(b, x0, 18, x0 + 7, 18); lockers(b, x0, 18, x0 + 7, 18, 'south')
    for x, z0, z1, f in ((24, 15, 17, 'east'), (71, 25, 28, 'west')): # clear of the door frames on both sides
        b.fill(x, 9, z0, x, 9, z1, 'smooth_quartz'); b.fill(x, 10, z0, x, 11, z1, None); b.fill(x, 10, z0, x, 10, z1, 'decorated_pot[facing=%s]' % f)
    for x0 in (26, 66): row(b, [(x, 6) for x in range(x0, x0 + 4)], 9, 'oak_stairs[facing=north]')
def hall(b):
    b.fill(44, 9, 56, 51, 9, 59, 'smooth_quartz_slab')
    for x0 in (39, 51): b.fill(x0, 9, 47, x0 + 5, 9, 47, 'smooth_quartz'); b.fill(x0, 10, 47, x0 + 5, 10, 47, 'flowering_azalea')
    for z in (52, 57, 62): b.fill(38, 20, z, 57, 20, z, WOOD + '[axis=x]')
def office(b):
    for z in range(56, 60): b.fill(58, 9, z, 58, 13, z, 'mangrove_planks')
    for x in range(64, 68): b.fill(x, 9, 53, x, 12, 53, 'mangrove_planks')
    b.fill(67, 9, 58, 67, 9, 62, 'dark_oak_planks'); b.set(67, 10, 60, 'bell[attachment=floor]'); b.set(67, 10, 58, 'lantern'); b.set(69, 9, 60, 'dark_oak_stairs[facing=east]')
    b.fill(61, 9, 65, 68, 11, 65, 'bookshelf')
    for x in (62, 66):
        for z in (56, 61): b.set(x, 15, z, 'lantern[hanging=true]')
def gym(b):
    cx, cz = 14.5, 40.5
    for x in range(6, 23):
        for z in range(29, 52):
            r = ((x + .5 - cx) ** 2 + (z + .5 - cz) ** 2) ** .5
            if 3.6 < r < 4.6 or z == 40 and r > 4.5 and x > 7: b.set(x, 8, z, 'blue_concrete')
    border(b, 7, 30, 21, 50, 'white_concrete')
    for i in range(3): b.fill(20 + i, 9, 37, 20 + i, 9 + i, 44, 'spruce_planks')           # the stand
    b.fill(8, 9, 29, 13, 10, 29, 'blue_wool'); b.fill(17, 9, 51, 22, 10, 51, 'hay_block'); row(b, [(6, z) for z in range(37, 45)], 9, 'spruce_stairs[facing=west]')
    for z in (34, 40, 46): b.fill(5, 19, z, 23, 19, z, WOOD + '[axis=x]')
def canteen(b):
    b.fill(27, 9, 64, 34, 9, 64, 'birch_planks')
    for x in range(27, 35): b.set(x, 10, 64, 'cake')
    for x in (8, 14, 20): # three long tables with benches
        for z in range(57, 63): b.set(x, 9, z, 'birch_planks' if z in (57, 62) else 'birch_slab[type=top]'); b.set(x - 1, 9, z, 'birch_stairs[facing=west]'); b.set(x + 1, 9, z, 'birch_stairs[facing=east]')
def detention(b):
    for z in (19, 22): # eight desks in pairs on both sides of an aisle, the east half and the back of the room stay free
        for x in (7, 8, 11, 12): desk(b, x, z, 'south')
    b.fill(11, 9, 6, 16, 9, 6, 'bookshelf')
    b.fill(10, 9, 25, 13, 9, 25, 'spruce_planks'); b.set(10, 10, 25, 'bell[attachment=floor]')
def theatre(b):
    b.fill(52, 9, 6, 61, 9, 16, 'light[level=9]'); b.fill(51, 10, 6, 62, 10, 16, 'spruce_planks'); b.fill(51, 9, 6, 51, 9, 16, 'spruce_planks'); b.fill(62, 9, 5, 62, 9, 17, 'spruce_planks')
    for z in (8, 9, 13, 14): b.set(51, 9, z, None)                                              # into the crawlspace
    for z0 in (6, 15): b.fill(50, 9, z0, 50, 9, z0 + 1, 'spruce_stairs[facing=east]')
    b.fill(57, 9, 16, 60, 9, 16, 'spruce_planks')
    sky = ['PPPPPPPPP', 'PPPPPPPPP', 'OOPPPPOOO', 'OOOOOOOOO', 'YYOOOYYYO', 'YYYYYYYYY', 'GYYYYYGGY', 'GGGYGGGGG', 'GGGGGGGGG']; col = {'P': 'purple_concrete', 'O': 'orange_concrete', 'Y': 'yellow_concrete', 'G': 'green_concrete'}
    for r, l in enumerate(sky):
        for i, c in enumerate(l): b.set(62, 19 - r, 7 + i, col[c])
    for z in (6, 16): b.fill(52, 11, z, 52, 18, z, 'red_wool')
    b.fill(52, 17, 6, 52, 19, 16, 'red_wool')
    for x in (34, 36): row(b, [(x, z) for z in (6, 7, 8, 14, 15, 16)], 9, 'mangrove_stairs[facing=west]')
    b.fill(60, 11, 15, 61, 12, 16, 'oak_planks'); b.fill(62, 11, 16, 62, 12, 16, 'oak_planks'); b.fill(60, 11, 6, 62, 11, 6, 'oak_planks')
    for x in (36, 41, 46):
        for z, f in ((6, 'south'), (16, 'north')): b.set(x, 15, z, 'red_wall_banner[facing=%s]' % f)
    for x in (38, 44): b.fill(x, 19, 5, x, 19, 17, WOOD + '[axis=z]')
def pool(b):
    x0, x1, z0, z1 = 77, 87, 9, 18; b.fill(x0, 6, z0, x1, 6, z1, 'light_blue_concrete'); b.fill(x0, 7, z0, x1, 8, z1, None); b.walls(x0 - 1, 7, z0 - 1, x1 + 1, 7, z1 + 1, 'light_blue_concrete')
    b.fill(x0, 7, z0, x0, 7, z1, 'smooth_quartz_stairs[facing=west]'); b.fill(x0 - 1, 8, z0, x0 - 1, 8, z1, 'smooth_quartz_stairs[facing=west]')
    row(b, [(89, z) for z in range(10, 18)], 9, 'birch_stairs[facing=east]'); b.fill(84, 9, 21, 87, 10, 21, 'white_wool'); row(b, [(x, 6) for x in range(83, 88)], 9, 'birch_stairs[facing=north]') # a second bench
def library(b):
    for z in (25, 44): b.fill(75, 9, z, 77, 15, z, 'bookshelf'); b.fill(84, 9, z, 88, 15, z, 'bookshelf')
    b.fill(73, 9, 26, 73, 15, 28, 'bookshelf'); b.fill(73, 9, 36, 73, 15, 43, 'bookshelf')
    b.fill(80, 9, 34, 82, 9, 35, 'dark_oak_planks'); b.set(82, 10, 35, 'lantern')
    row(b, [(80, 33), (82, 33)], 9, 'dark_oak_stairs[facing=north]'); row(b, [(80, 36), (82, 36)], 9, 'dark_oak_stairs[facing=south]')
def art(b):
    for i, c in enumerate(('red', 'orange', 'yellow', 'lime', 'light_blue', 'blue')): b.fill(73, 9, 53 + 2 * i, 73, 13, 54 + 2 * i, c + '_concrete')
    for z in range(50, 65, 2): b.set(89, 9, z, 'birch_fence'); b.set(89, 10, z, 'white_wool')
    b.fill(79, 9, 56, 80, 9, 61, 'birch_slab[type=top]'); b.fill(79, 9, 56, 80, 9, 56, 'birch_planks'); b.fill(79, 9, 61, 80, 9, 61, 'birch_planks'); b.fill(79, 10, 57, 79, 10, 60, 'flower_pot')
    row(b, [(78, z) for z in range(57, 61)], 9, 'birch_stairs[facing=west]'); row(b, [(81, z) for z in range(57, 61)], 9, 'birch_stairs[facing=east]')

# ---------------------------------------------------------------- outside
TREE = (40, 33)                                       # north west corner of the 3 x 3 trunk
def lawn(b):
    x, z = TREE; b.fill(x, 8, z, x + 2, 18, z + 2, 'oak_wood')
    b.fill(x - 3, 14, z - 3, x + 5, 14, z + 5, 'spruce_planks'); b.fill(x, 14, z, x + 2, 14, z + 2, 'oak_wood')
    b.walls(x - 3, 15, z - 3, x + 5, 15, z + 5, 'spruce_fence')
    for i, j in ((-3, -3), (5, -3), (-3, 5), (5, 5)): b.fill(x + i, 8, z + j, x + i, 13, z + j, 'stripped_spruce_log')
    # stair along the south side, slide to the east on the north side
    for i in range(7): b.fill(x + 12 - i, 8 + i, z + 3, x + 12 - i, 8 + i, z + 5, 'spruce_stairs[facing=west]'); b.fill(x + 12 - i, 7 + i, z + 3, x + 12 - i, 7 + i, z + 5, 'spruce_stairs[facing=east,half=top]') if i else None
    b.fill(x + 5, 15, z + 3, x + 5, 15, z + 5, None); b.fill(x + 6, 14, z + 3, x + 6, 14, z + 5, 'spruce_stairs[facing=west]'); b.fill(x + 5, 15, z - 2, x + 5, 15, z - 1, None)
    b.fill(x - 2, 15, z + 4, x, 15, z + 4, 'hay_block')
    row(b, [(q, 27) for q in range(53, 58)], 8, 'oak_stairs[facing=north]'); row(b, [(62, q) for q in range(39, 45)], 8, 'pumpkin')
def yard(b):
    b.fill(46, 7, 69, 49, 7, 79, 'smooth_sandstone'); b.fill(54, 7, 71, 90, 7, 77, 'gray_concrete_powder')
    for q in range(56, 90, 6): b.fill(q, 7, 74, q + 2, 7, 74, 'white_concrete')
    for q in range(X0 - 1, X1 + 2):
        b.set(q, 8, 80, 'bricks'); b.fill(q, 9, 80, q, 10, 80, 'iron_bars')
        if q % 8 == 4: b.fill(q, 8, 80, q, 10, 80, 'bricks'); b.set(q, 11, 80, 'smooth_sandstone_slab')
    for q in (3, 92): b.fill(q, 8, 68, q, 10, 80, 'bricks'); b.fill(q, 11, 68, q, 11, 80, 'smooth_sandstone_slab')
    for q in (45, 50): b.fill(q, 8, 80, q, 11, 80, 'bricks'); b.set(q, 12, 80, 'lantern')
    b.fill(8, 8, 72, 8, 10, 72, 'white_concrete'); b.fill(8, 8, 77, 8, 10, 77, 'white_concrete'); b.fill(8, 10, 72, 8, 10, 77, 'white_concrete')
    b.fill(34, 8, 78, 41, 8, 78, 'hay_block'); b.fill(36, 9, 78, 39, 9, 78, 'hay_block'); row(b, [(q, 68) for q in range(26, 31)], 8, 'oak_stairs[facing=north]'); row(b, [(q, 68) for q in range(32, 37)], 8, 'pumpkin'); row(b, [(q, 68) for q in range(84, 90)], 8, 'oak_planks'); row(b, [(q, 79) for q in range(84, 90)], 8, 'oak_stairs[facing=south]'); row(b, [(q, 79) for q in range(64, 70)], 8, 'oak_stairs[facing=south]')
OUTER = [(-3, 2, 8), (-3, 18, 10), (-3, 34, 8), (-3, 50, 9), (-3, 68, 8), (14, -3, 9), (36, -3, 8), (58, -3, 10), (80, -3, 8), (97, 4, 9), (97, 22, 8), (97, 40, 10), (97, 58, 8), (97, 74, 9), (12, 86, 9), (32, 86, 8), (64, 86, 9), (84, 86, 8)]
INNER = [(22, 76, 6)]
def surroundings(b):
    for x in range(-6, 102):
        for z in range(-6, 90):
            if (x in (-6, 101) or z in (-6, 89)): b.fill(x, 8, z, x, 10, z, 'azalea_leaves[persistent=true]')
    for x, z, h in OUTER: b.fill(x, 8, z, x, 7 + h, z, 'birch_log')
    for x, z, h in INNER: b.fill(x, 8, z, x, 7 + h, z, 'birch_log')
    b.fill(-5, 7, 82, 100, 7, 84, 'gray_concrete_powder')

def school(lit=True):
    b = Build(); R.seed(11); shell(b); openings(b); clad(b); roofs(b); tower(b); frames(b)
    for f in (corridors, hall, office, gym, canteen, detention, theatre, pool, library, art, lawn, yard, surroundings): f(b)
    if lit: glowing(b); brighten(b)
    for q in ((7, 11, 8), (37, 21, 37)): b.set(*q, 'barrier') # inside the turning globe and the crown of the maple: nobody locks in where nobody can see
    b.connect(); return b

def scenery():
    """Meshes and texts."""
    s, t = [], []
    def m(n, x, y, z, yaw=0, scale=1, **k): s.append({'mesh': 'detention/' + n, 'pos': [round(x, 3), round(y, 3), round(z, 3)], 'yaw': yaw, **({'scale': scale} if scale != 1 else {}), **k})
    def w(text, x, y, z, yaw, size=.6, color='#f6ecd2', outline='#2b2440', style='hand', depth=.06, **k): t.append({'text': text, 'pos': [x, y, z], 'yaw': yaw, 'size': size, 'style': style, 'color': color, 'outline': outline, 'depth': depth, **k})
    spin = lambda d: {'type': 'spin', 'axis': 'y', 'degrees_per_second': d}
    m('dino', 47.35, 9.51, 57.5, -90, .9)
    m('globe_stand', 7.4, 11.65, 7.82, 90, 1.4); m('globe_ball', 7.4, 11.65, 7.82, 90, 1.4, motion=spin(8))
    m('duck', 85.4, 7.01, 14, 90); m('solar', 81.5, 18.98, 35, motion=spin(5)); m('board_lines', 11.9, 10.6, 25.975, 180)
    m('hoop', 14, 14.3, 29.03); m('hoop', 14, 14.3, 51.97, 180)
    m('bus', 70, 8.01, 74, 90); [m('bike' if i % 2 else 'bike_teal', 57.5 + 2 * i, 8.01, 69.4) for i in range(4)]
    for x, z, a in ((48, 68.05, 0), (48, 59.95, 180), (52.05, 64, -90), (43.95, 64, 90)): m('clock_face', x, 32.2, z, a)
    x, z = TREE; m('crown_great', x + 1.5, 19.02, z + 1.5); m('slide', x + 6.09, 8.01, z - 1, -90)
    for i, (x, z, h) in enumerate(OUTER + INNER): m('crown_' + ('orange', 'yellow', 'red')[(i * 7 + i // 3) % 3], x + .5, 7.985 + h, z + .5, 90 * (i % 4), 1.3)
    for z in (30.5, 40.5): m('beam', 66.05, 13.915, z, -90)
    for z in (32, 38, 44): m('beam_gym', 6.06, 18.915, z, -90)
    w('OLD OAK SCHOOL', 48, 15.05, 68.14, 0, 1.05, '#2c7a72', '#f8ecc8', 'bold', .18)
    for n, x, z, yaw in (('DETENTION', 25.06, 21, -90), ('GYM', 25.06, 49, -90), ('THEATRE', 48, 19.06, 0), ('POOL', 70.94, 11, 90), ('LIBRARY', 70.94, 32.5, 90), ('ART', 70.94, 50, 90), ('CANTEEN', 30, 52.94, 180), ('HEADMASTER', 56.94, 58, 90)): w(n, x, 14.5 if n == 'HEADMASTER' else 13.5, z, yaw, .5)
    w('CLOSED SINCE 1987', 81, 14.6, 21.94, 180, .7, '#2f8f86', '#f6ecd2', 'marker')
    return s, t
SCENERY, TEXTS = scenery()
def pt(x, y, z, yaw=0): return {'pos': [x, y, z], 'yaw': yaw}
def npc(p, x, y, z, yaw, name, kind='plains'): return {'type': 'minecraft:villager', 'name': name, 'pos': [x, y, z], 'yaw': yaw, 'nbt': {'VillagerData': {'type': 'minecraft:' + kind, 'profession': 'minecraft:' + p, 'level': 1}}}
MAN = {
    'format': 1, 'id': 'paintedprophunt:detention', 'name': 'Detention', 'description': 'The bell has rung. The headmaster counts the chairs.', 'players': {'min': 4, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(*LO, *HI), 'time': 9600, 'weather': 'clear', 'safe': pt(47.5, 9, 50.5, 0),
    'spawns': {'hiders': [pt(47.5, 9, 50.5), pt(40.5, 9, 22.5, 180), pt(28.5, 9, 40.5, 90), pt(67.5, 9, 35.5, -90), pt(12.5, 9, 47.5), pt(11.5, 9, 60.5), pt(78.5, 9, 27.5), pt(76.5, 9, 56.5), pt(20.5, 9, 23.5), pt(14.5, 9, 9.5), pt(48.5, 8, 31.5), pt(56.5, 8, 38.5), pt(47.5, 8, 74.5), pt(18.5, 8, 71.5), pt(39.5, 9, 11.5, -90), pt(33.5, 9, 61.5)],
               'seekers': [pt(x + .5, 9, z + .5, 90) for x in (60, 61, 63) for z in (57, 59)] + [pt(61.5, 9, 61.5, 90), pt(63.5, 9, 61.5, 90)],
               'conversions': [pt(41.5, 9, 54.5, 180), pt(53.5, 9, 61.5), pt(48.5, 8, 71.5), pt(33.5, 9, 49.5, -90), pt(62.5, 9, 49.5, 90)]},
    'waiting': box(58, 8, 53, 71, 16, 67),
    'doors': [{'id': 'door_north', 'region': box(58, 9, 56, 58, 13, 57), 'motion': {'type': 'slide', 'direction': 'north', 'distance': 2, 'ticks': 34}, 'sound': 'minecraft:block.bell.use'}, {'id': 'door_south', 'region': box(58, 9, 58, 58, 13, 59), 'motion': {'type': 'slide', 'direction': 'south', 'distance': 2, 'ticks': 34}, 'sound': 'minecraft:block.wooden_door.open'},
              {'id': 'side_west', 'region': box(64, 9, 53, 65, 12, 53), 'motion': {'type': 'slide', 'direction': 'west', 'distance': 2, 'ticks': 34}, 'sound': 'minecraft:block.wooden_door.open'}, {'id': 'side_east', 'region': box(66, 9, 53, 67, 12, 53), 'motion': {'type': 'slide', 'direction': 'east', 'distance': 2, 'ticks': 34}, 'sound': 'minecraft:block.wooden_door.open'}],
    'play': box(4, 5, 4, 91, 35, 79), 'spectate': box(-4, 5, -4, 99, 45, 87),
    'protected': [{'name': n + ' roof', 'region': box(r[0][0][0] - 1, r[1] + 1, (47 if n == 'hall' else r[0][0][1]) - 1, r[0][0][2] + 1, 35, r[0][0][3] + 1)} for n, r in ROOMS.items() if n != 'corridor'] + [{'name': 'corridor roof', 'region': box(a, 16, c, d, 35, e)} for a, c, d, e in ((24, 4, 31, 53), (64, 4, 71, 53), (24, 18, 71, 25), (24, 46, 37, 53), (58, 46, 71, 53))] + [{'name': 'maple', 'region': box(32, 20, 26, 63, 35, 45)}],
    '_rooms': {**{n: {'box': [r[0][0][0] + (n != 'corridor'), 9, r[0][0][1] + 1, r[0][0][2] - 1, r[1] - 1, r[0][0][3] - 1], 'kind': 'side' if n in ('office', 'canteen') else 'main'} for n, r in ROOMS.items() if n != 'corridor'}, 'corridor west': {'box': [25, 9, 5, 29, 14, 52], 'kind': 'corridor'}, 'corridor east': {'box': [66, 9, 5, 70, 14, 52], 'kind': 'corridor'},
               'corridor north': {'box': [30, 9, 19, 65, 14, 23], 'kind': 'corridor'}, 'lawn': {'box': [32, 8, 26, 63, 14, 45], 'kind': 'outdoor'}, 'yard': {'box': [4, 8, 68, 91, 14, 79], 'kind': 'outdoor'}},
    'scenery': SCENERY, 'texts': TEXTS,
    'dressing': {'mobs': [{'type': 'minecraft:cat', 'pos': [81.5, 10, 34.5], 'yaw': 60, 'behavior': 'stand', 'nbt': {'variant': 'minecraft:british_shorthair'}}],
                 'npcs': [npc('butcher', 30.5, 9, 65.5, 180, 'The cook'), npc('librarian', 87.5, 9, 32.5, 90, 'The librarian'), npc('cartographer', 14.8, 9, 24.6, 180, 'Detention', 'savanna'), npc('fletcher', 76.5, 9, 50.5, -60, 'Art', 'desert')], 'props': []}}

VIEWS = {'preview': (26, 32, 114, 50, 17, 56, 45), 'over_sw': (4, 62, 126, 46, 8, 40, 48), 'over_ne': (118, 58, -34, 48, 8, 36, 48), 'gate': (47.5, 10.4, 78.6, 48, 18, 64, 85), 'release': (60.3, 11.4, 58, 46, 12.8, 58, 85),
         'hall': (56, 11.4, 65.5, 44, 13, 54, 85), 'hall_back': (39.5, 11.4, 48.5, 51, 13, 61, 85), 'office': (60.6, 11.4, 63.6, 68, 10.5, 56, 80), 'gym': (22.3, 11.4, 32.5, 8, 11.5, 47, 85), 'gym_back': (13.5, 11.4, 51, 14, 11.5, 30, 85), 'canteen': (35.3, 11.4, 56, 14, 10.5, 61.5, 85), 'prizes': (28.8, 11, 20.5, 24.4, 10.4, 15, 80), 'prizes_east': (66.6, 11, 23, 71, 10.4, 28, 80), 'canteen_back': (6.6, 11.4, 64.5, 30, 10.5, 58, 85), 'detention': (21.5, 11.4, 12.5, 10, 10.4, 22, 80), 'globe': (21.5, 11.4, 24.5, 8, 11.5, 9, 80),
         'theatre': (33.4, 11.4, 11, 60, 13.5, 11.3, 80), 'stage': (54, 13.4, 11, 36, 11, 11, 85), 'pool': (73.4, 11.4, 20.6, 86, 9, 12, 85), 'library': (73.6, 11.4, 31.2, 87, 13, 39, 85), 'library_north': (81, 11.4, 43.4, 81, 12.5, 24, 85), 'art': (74, 11.4, 48.4, 85, 11, 62, 85), 'art_back': (88.6, 11.4, 63.6, 73, 11, 53, 85),
         'cor_n': (26.5, 11.4, 21.8, 64, 11, 21.8, 80), 'cor_w': (28, 11.4, 5.8, 27.6, 11, 45, 80), 'cor_e': (68, 11.4, 46, 67, 11, 20, 80), 'cor_s': (68, 11.4, 49.5, 34, 11.5, 50, 80), 'court': (62, 10.4, 44.5, 41, 13, 32, 85), 'court_n': (47.5, 10.6, 26.4, 47.5, 12, 50, 80), 'treehouse': (38.2, 17.4, 31.4, 50, 14, 38, 85), 'yard': (6, 10.4, 70, 60, 11, 74, 80), 'bus': (52, 10.4, 70, 68, 10, 74, 78), 'understage': (52.6, 9.6, 15.5, 60, 9.5, 8, 90)}
def scene(b, man, people=()):
    import render; s = render.Scene().add(b); s.soup.all(man); d = man.get('dressing', {})
    [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, []) if e['type'] != 'minecraft:text_display']
    return s
START = (47.5, 9.0, 50.5)
def floors(b, w=.9, h=2.7, start=START): import reach; return reach.reach(b, start, w, h, (4.5, 4.5, 91.5, 79.5))
def glowing(b):
    """Hidden light in whole planes from wall to wall: brightness changes only with the height, never along a wall or a ceiling."""
    for (x, z), n in CELL.items():
        c = ROOMS[n][1]
        for y in [c - 2] + ([13] if c > 17 else []):
            if (x, y, z) not in b.b: b.set(x, y, z, 'light[level=14]')
def brighten(b):
    """Soft fill light three blocks above every route that would stay below level 8."""
    ban = [(q['region']['from'], q['region']['to']) for q in MAN['protected']]; n = 0
    s = sorted(q for q in floors(b, .45, .9) if q[2] < 24 and not any(f[0] <= q[0] <= t[0] + 1 and f[1] <= q[2] and f[2] <= q[1] <= t[2] + 1 for f, t in ban))
    for _ in range(4):
        l, _s = light(b); at = lambda x, y, z: l[int(x // 1) - LO[0] + 1, int(y + .3) - LO[1] + 1, int(z // 1) - LO[2] + 1]; new = []
        for v, x, y, z in sorted((int(at(x, y, z)), x, y, z) for x, z, y in s):
            if v >= 8: break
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
def main():
    b = school(); a = sys.argv[1:]
    if a and a[0] == 'look':
        os.makedirs(a[1], exist_ok=True); s = scene(b, MAN); want = a[2:] or list(VIEWS); size = (900, 506)
        s.shoot([('%s/%s.png' % (a[1], v), VIEWS[v], None) for v in want if v in VIEWS and v != 'release'], size, MAN['time'])
        if 'release' in want:
            for x in (58,): b.fill(x, 9, 56, x, 13, 59, None)
            scene(b, MAN).shoot([(a[1] + '/release.png', VIEWS['release'], None)], size, MAN['time'])
        for v, y in (('plan', 13),):
            if v in want: s.plan('%s/%s.png' % (a[1], v), y, (1100, 940))
    if not a:
        os.makedirs(MAP, exist_ok=True); base.write(base.pieces(b, MAN, MAP), MAP + '/map.json')
        from PIL import Image
        if os.environ.get('PREVIEW', '1') == '1' or not os.path.exists(MAP + '/preview.png'):
            s = scene(b, MAN); s.shoot([(MAP + '/preview.png', VIEWS['preview'], None)], (1280, 720), MAN['time']); Image.open(MAP + '/preview.png').resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(MAP + '/preview.png', optimize=True)
if __name__ == '__main__': main()
