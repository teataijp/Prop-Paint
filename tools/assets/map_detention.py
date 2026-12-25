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
    'geography': ([(5, 5, 23, 18)], 16, 'birch_planks', 'lime_concrete', 'hip'),
    'detention': ([(5, 20, 23, 33)], 16, 'birch_planks', 'orange_concrete', 'hip'),
    'gym':       ([(5, 35, 23, 66)], 20, 'birch_planks', 'light_blue_concrete', 'hip'),
    'canteen':   ([(25, 54, 36, 66)], 16, 'smooth_sandstone', 'yellow_concrete', 'hip'),
    'hall':      ([(38, 47, 57, 66)], 21, 'smooth_sandstone', 'warped_planks', 'hip'),
    'office':    ([(59, 54, 70, 66)], 16, 'oak_planks', 'red_concrete', 'hip'),
    'theatre':   ([(32, 5, 63, 17)], 20, 'oak_planks', 'red_concrete', 'hip'),
    'pool':      ([(72, 5, 90, 18)], 17, 'smooth_quartz', 'light_blue_concrete', 'glass'),
    'library':   ([(72, 20, 90, 45)], 19, 'oak_planks', 'green_concrete', 'hip'),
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
WIN = [('x', X0, ((7, 10), (13, 16), (22, 25), (28, 31)), 11, 14), ('x', X0, ((38, 41), (44, 47), (50, 53), (56, 59), (62, 64)), 13, 18), ('x', X1, ((7, 10), (13, 16)), 11, 15), ('x', X1, ((22, 25), (28, 31), (34, 37), (40, 43)), 11, 17), ('x', X1, ((49, 52), (55, 58), (61, 64)), 11, 14),
       ('z', Z0, ((8, 11), (16, 19), (75, 78), (84, 87)), 11, 14), ('z', Z0, ((27, 29), (66, 68)), 10, 13), ('z', Z1, ((7, 9), (18, 21)), 13, 18), ('z', Z1, ((27, 30), (32, 35), (74, 77), (85, 88)), 11, 14), ('z', Z1, ((40, 43), (52, 55)), 10, 18), ('z', Z1, ((46, 49),), 16, 18),
       ('z', 46, ((39, 44), (51, 56)), 10, 18), ('z', 46, ((46, 49),), 15, 18), ('z', 46, ((32, 35), (60, 63)), 10, 13), ('z', 25, ((33, 37), (39, 43), (52, 56), (58, 62)), 10, 13), ('x', 31, ((28, 32), (38, 42)), 10, 13), ('x', 64, ((28, 32), (38, 42)), 10, 13)]
# doors: walls and claddings they go through (x0, z0, x1, z1), height
DOORS = [(23, 10, 24, 13, 4), (19, 18, 22, 20, 4), (23, 25, 24, 28, 4), (12, 33, 15, 35, 4), (23, 39, 24, 42, 4), (23, 48, 24, 51, 4), (23, 59, 25, 62, 4), (36, 58, 38, 61, 5), (28, 53, 31, 54, 4), (31, 9, 32, 12, 4), (34, 17, 37, 18, 4), (46, 17, 49, 18, 4),
         (71, 9, 72, 12, 4), (79, 18, 82, 20, 4), (71, 30, 72, 34, 4), (79, 45, 82, 47, 4), (71, 48, 72, 51, 4), (57, 56, 59, 59, 5), (64, 53, 67, 54, 4)]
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
def corridors(b):
    lockers(b, 25, 30, 25, 37, 'east'); lockers(b, 70, 37, 70, 44, 'west'); lockers(b, 52, 19, 59, 19, 'south')
    row(b, [(25, z) for z in range(17, 22)], 9, 'oak_stairs[facing=west]'); row(b, [(70, z) for z in range(17, 22)], 9, 'oak_stairs[facing=east]'); row(b, [(x, 19) for x in range(39, 44)], 9, 'oak_stairs[facing=north]')
def hall(b):
    for x, f in ((39, 'west'), (56, 'east')): row(b, [(x, z) for z in ((62, 63, 64, 65) if x == 39 else (62, 63, 64, 65))], 9, 'oak_stairs[facing=%s]' % f)
    b.fill(44, 9, 56, 51, 9, 59, 'smooth_quartz_slab')
    for x0 in (39, 51): b.fill(x0, 9, 47, x0 + 5, 9, 47, 'smooth_quartz'); b.fill(x0, 10, 47, x0 + 5, 10, 47, 'flowering_azalea')
    for z in (52, 57, 62): b.fill(38, 20, z, 57, 20, z, WOOD + '[axis=x]')
def office(b):
    for z in range(56, 60): b.fill(58, 9, z, 58, 13, z, 'mangrove_planks')
    for x in range(64, 68): b.fill(x, 9, 53, x, 12, 53, 'mangrove_planks')
    b.fill(66, 9, 56, 66, 9, 59, 'dark_oak_planks'); b.set(66, 10, 59, 'bell[attachment=floor]'); b.set(66, 10, 56, 'lantern'); b.set(68, 9, 58, 'dark_oak_stairs[facing=east]')
    b.fill(61, 9, 65, 68, 11, 65, 'bookshelf'); b.fill(61, 9, 57, 63, 9, 58, None)
    for x in (62, 66):
        for z in (56, 61): b.set(x, 15, z, 'lantern[hanging=true]')
    for x in (61, 65, 69):
        for z in (55, 60, 64): b.set(x, 12, z, 'light[level=14]')
def gym(b):
    cx, cz = 14.5, 50.5
    for x in range(6, 23):
        for z in range(36, 66):
            r = ((x + .5 - cx) ** 2 + (z + .5 - cz) ** 2) ** .5
            if 3.6 < r < 4.6 or z == 50 and r > 4.5 and x > 7: b.set(x, 8, z, 'blue_concrete')
    border(b, 7, 37, 21, 64, 'white_concrete')
    for i in range(3): b.fill(20 + i, 9, 53, 20 + i, 9 + i, 57, 'spruce_planks')           # the stand
    b.fill(19, 9, 36, 22, 10, 36, 'blue_wool'); b.fill(6, 9, 36, 9, 9, 36, 'hay_block'); row(b, [(6, z) for z in range(47, 53)], 9, 'spruce_stairs[facing=west]')
    for z in (42, 50, 58): b.fill(5, 19, z, 23, 19, z, WOOD + '[axis=x]')
def canteen(b):
    b.fill(27, 9, 64, 34, 9, 64, 'birch_planks')
    for x in range(27, 35): b.set(x, 10, 64, 'cake')
    b.fill(29, 9, 58, 32, 9, 58, 'birch_slab[type=top]'); b.set(29, 9, 58, 'birch_planks'); b.set(32, 9, 58, 'birch_planks'); row(b, [(x, 57) for x in range(29, 33)], 9, 'birch_stairs[facing=north]'); row(b, [(x, 59) for x in range(29, 33)], 9, 'birch_stairs[facing=south]')
def geography(b):
    for z in (8, 14):
        for x in (13, 17, 20): desk(b, x, z, 'west')
    art = ['BBGGBBBBGGGB', 'BGGGBBGBGGGG', 'BBGYBBGYYGGB', 'BBBGBBBYBBBG']
    for r, l in enumerate(art):
        for i, c in enumerate(l): b.set(6 + i, 14 - r, 18, {'B': 'light_blue_concrete', 'G': 'lime_concrete', 'Y': 'yellow_concrete'}[c])
    b.fill(17, 9, 6, 20, 10, 6, 'bookshelf')
def detention(b):
    for z in (26, 30):
        for x in (8, 11, 17, 20): desk(b, x, z, 'north')
    b.fill(11, 9, 23, 13, 9, 23, 'spruce_planks'); b.set(11, 10, 23, 'bell[attachment=floor]'); b.fill(18, 9, 32, 21, 10, 32, 'bookshelf')
def theatre(b):
    b.fill(52, 9, 6, 61, 9, 16, None); b.fill(51, 10, 6, 62, 10, 16, 'spruce_planks'); b.fill(51, 9, 6, 51, 9, 16, 'spruce_planks'); b.fill(62, 9, 5, 62, 9, 17, 'spruce_planks')
    for z in (8, 9, 13, 14): b.set(51, 9, z, None)                                              # into the crawlspace
    for z0 in (6, 15): b.fill(50, 9, z0, 50, 9, z0 + 1, 'spruce_stairs[facing=east]')
    b.fill(53, 9, 6, 53, 9, 7, 'jack_o_lantern[facing=west]'); b.fill(57, 9, 15, 60, 9, 16, 'spruce_planks')
    sky = ['PPPPPPPPP', 'PPPPPPPPP', 'OOPPPPOOO', 'OOOOOOOOO', 'YYOOOYYYO', 'YYYYYYYYY', 'GYYYYYGGY', 'GGGYGGGGG', 'GGGGGGGGG']; col = {'P': 'purple_concrete', 'O': 'orange_concrete', 'Y': 'yellow_concrete', 'G': 'green_concrete'}
    for r, l in enumerate(sky):
        for i, c in enumerate(l): b.set(62, 19 - r, 7 + i, col[c])
    for z in (6, 16): b.fill(52, 11, z, 52, 18, z, 'red_wool')
    b.fill(52, 17, 6, 52, 19, 16, 'red_wool')
    for x in (36, 39, 42, 45): row(b, [(x, z) for z in (7, 8, 14, 15)], 9, 'mangrove_stairs[facing=west]')
    b.fill(58, 11, 14, 59, 11, 15, 'oak_planks'); b.fill(58, 11, 7, 59, 11, 8, 'oak_planks'); b.set(59, 12, 7, 'oak_planks')
    for x in (38, 44): b.fill(x, 19, 5, x, 19, 17, WOOD + '[axis=z]')
def pool(b):
    b.fill(75, 6, 8, 86, 6, 15, 'light_blue_concrete'); b.fill(75, 7, 8, 86, 8, 15, None); b.walls(74, 7, 7, 87, 7, 16, 'light_blue_concrete'); b.fill(75, 7, 8, 75, 7, 15, 'smooth_quartz_stairs[facing=west]')
    b.fill(75, 8, 8, 75, 8, 15, None); b.fill(74, 8, 8, 74, 8, 15, 'smooth_quartz_stairs[facing=west]')
    row(b, [(89, z) for z in range(9, 14)], 9, 'birch_stairs[facing=east]'); b.fill(84, 9, 17, 86, 10, 17, 'white_wool')
def library(b):
    shelf = 'bookshelf'
    b.fill(75, 9, 21, 77, 15, 21, shelf); b.fill(84, 9, 21, 88, 15, 21, shelf); b.fill(75, 9, 44, 77, 15, 44, shelf); b.fill(84, 9, 44, 88, 15, 44, shelf); b.fill(73, 9, 22, 73, 15, 28, shelf); b.fill(73, 9, 36, 73, 15, 43, shelf)
    b.fill(79, 9, 31, 83, 9, 32, 'dark_oak_planks'); b.set(79, 10, 31, 'lantern'); b.set(83, 10, 32, 'lantern')
    row(b, [(x, 30) for x in (80, 82)], 9, 'dark_oak_stairs[facing=north]'); row(b, [(x, 33) for x in (80, 82)], 9, 'dark_oak_stairs[facing=south]')
    b.fill(89, 9, 26, 89, 9, 27, 'dark_oak_stairs[facing=east]'); b.fill(89, 9, 38, 89, 9, 39, 'dark_oak_stairs[facing=east]')
def art(b):
    for i, c in enumerate(('red', 'orange', 'yellow', 'lime', 'light_blue', 'blue')): b.fill(73, 9, 53 + 2 * i, 73, 13, 54 + 2 * i, c + '_concrete')
    for z in (53, 57, 61):
        for x in (82, 86): b.set(x, 9, z, 'birch_fence'); b.set(x, 10, z, 'white_wool')
    b.fill(85, 9, 48, 88, 9, 48, 'birch_planks'); b.fill(85, 10, 48, 87, 10, 48, 'white_wool')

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
    for f in (corridors, hall, office, gym, canteen, geography, detention, theatre, pool, library, art, lawn, yard, surroundings): f(b)
    if lit: glowing(b); brighten(b)
    b.connect(); return b

def scenery():
    """Meshes and texts."""
    s, t = [], []
    def m(n, x, y, z, yaw=0, scale=1, **k): s.append({'mesh': 'detention/' + n, 'pos': [round(x, 3), round(y, 3), round(z, 3)], 'yaw': yaw, **({'scale': scale} if scale != 1 else {}), **k})
    def w(text, x, y, z, yaw, size=.6, color='#f6ecd2', outline='#2b2440', style='hand', depth=.06, **k): t.append({'text': text, 'pos': [x, y, z], 'yaw': yaw, 'size': size, 'style': style, 'color': color, 'outline': outline, 'depth': depth, **k})
    spin = lambda d: {'type': 'spin', 'axis': 'y', 'degrees_per_second': d}
    m('dino', 47.8, 9.51, 58, -90)
    m('globe_stand', 9, 11.65, 11.5, 90, 1.4); m('globe_ball', 9, 11.65, 11.5, 90, 1.4, motion=spin(8))
    m('duck', 81.5, 7.01, 11.5, 65); m('solar', 81.5, 18.98, 32, motion=spin(5)); m('board_lines', 11.85, 10.6, 21.02)
    m('hoop', 14, 14.3, 36.03); m('hoop', 14, 14.3, 65.97, 180)
    m('bus', 70, 8.01, 74, 90); [m('bike' if i % 2 else 'bike_teal', 57.5 + 2 * i, 8.01, 69.4) for i in range(4)]
    for x, z, a in ((48, 68.05, 0), (48, 59.95, 180), (52.05, 64, -90), (43.95, 64, 90)): m('clock_face', x, 32.2, z, a)
    x, z = TREE; m('crown_great', x + 1.5, 19.02, z + 1.5); m('slide', x + 6.09, 8.01, z - 1, -90)
    for i, (x, z, h) in enumerate(OUTER + INNER): m('crown_' + ('orange', 'yellow', 'red')[(i * 7 + i // 3) % 3], x + .5, 7.985 + h, z + .5, 90 * (i % 4), 1.3)
    for z in (30.5, 40.5): m('beam', 66.05, 13.915, z, -90)
    for z in (40, 46, 52, 58): m('beam_gym', 6.06, 18.915, z, -90)
    w('OLD OAK SCHOOL', 48, 15.05, 68.14, 0, 1.05, '#2c7a72', '#f8ecc8', 'bold', .18)
    for n, x, z, yaw in (('GEOGRAPHY', 25.06, 12, -90), ('DETENTION', 25.06, 27, -90), ('GYM', 25.06, 50, -90), ('THEATRE', 48, 19.06, 0), ('POOL', 70.94, 11, 90), ('LIBRARY', 70.94, 32.5, 90), ('ART', 70.94, 50, 90), ('CANTEEN', 30, 52.94, 180), ('HEADMASTER', 56.94, 58, 90)): w(n, x, 14.5 if n == 'HEADMASTER' else 13.5, z, yaw, .5)
    w('CLOSED SINCE 1987', 81, 14.6, 17.94, 180, .7, '#2f8f86', '#f6ecd2', 'marker')
    return s, t
SCENERY, TEXTS = scenery()
def pt(x, y, z, yaw=0): return {'pos': [x, y, z], 'yaw': yaw}
def npc(p, x, y, z, yaw, name, kind='plains'): return {'type': 'minecraft:villager', 'name': name, 'pos': [x, y, z], 'yaw': yaw, 'nbt': {'VillagerData': {'type': 'minecraft:' + kind, 'profession': 'minecraft:' + p, 'level': 1}}}
MAN = {
    'format': 1, 'id': 'paintedprophunt:detention', 'name': 'Detention', 'description': 'The bell has rung. The headmaster counts the chairs.', 'players': {'min': 4, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(*LO, *HI), 'time': 9600, 'weather': 'clear', 'safe': pt(47.5, 9, 50.5, 0),
    'spawns': {'hiders': [pt(47.5, 9, 50.5), pt(40.5, 9, 22.5, 180), pt(28.5, 9, 40.5, 90), pt(67.5, 9, 35.5, -90), pt(14.5, 9, 44.5), pt(14.5, 9, 60.5), pt(78.5, 9, 27.5), pt(78.5, 9, 56.5), pt(14.5, 9, 24.5), pt(12.5, 9, 16.5), pt(48.5, 8, 31.5), pt(56.5, 8, 38.5), pt(47.5, 8, 74.5), pt(18.5, 8, 71.5), pt(33.5, 9, 11.5, -90), pt(33.5, 9, 61.5)],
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
    'dressing': {'mobs': [{'type': 'minecraft:cat', 'pos': [82.5, 10, 31.5], 'yaw': 60, 'behavior': 'stand', 'nbt': {'variant': 'minecraft:british_shorthair'}}],
                 'npcs': [npc('butcher', 30.5, 9, 65.5, 180, 'The cook'), npc('librarian', 87.5, 9, 32.5, 90, 'The librarian'), npc('cartographer', 11.5, 9, 16.5, -130, 'Geography', 'savanna'), npc('fletcher', 79.5, 9, 61.5, 150, 'Art', 'desert')], 'props': []}}

VIEWS = {'preview': (26, 32, 114, 50, 17, 56, 45), 'over_sw': (4, 62, 126, 46, 8, 40, 48), 'over_ne': (118, 58, -34, 48, 8, 36, 48), 'gate': (47.5, 10.4, 78.6, 48, 18, 64, 85), 'release': (60.3, 11.4, 58, 46, 12.8, 58, 85),
         'hall': (56, 11.4, 65.5, 44, 13, 54, 85), 'hall_back': (39.5, 11.4, 48.5, 51, 13, 61, 85), 'office': (60.6, 11.4, 63.6, 68, 10.5, 56, 80), 'gym': (22.3, 11.4, 40.5, 8, 11.5, 60, 85), 'gym_back': (13.5, 11.4, 65, 14, 11.5, 38, 80), 'canteen': (35.3, 11.4, 56, 28, 10.5, 64, 80), 'geography': (22.5, 11.4, 11.5, 8, 11, 11.5, 85), 'detention': (22.3, 11.4, 26, 10, 11, 23, 85),
         'theatre': (33.5, 11.4, 11, 60, 13.5, 11.3, 80), 'stage': (54, 13.4, 11, 36, 11, 11, 85), 'pool': (73.4, 11.4, 16.6, 85, 9, 9, 85), 'library': (74.6, 11.4, 29.2, 86, 13, 40, 85), 'library_north': (81, 11.4, 43.4, 81, 12.5, 24, 85), 'art': (74, 11.4, 48.4, 85, 11, 62, 85), 'art_back': (88.6, 11.4, 63.6, 73, 11, 53, 85),
         'cor_n': (26.5, 11.4, 21.8, 64, 11, 21.8, 80), 'cor_w': (28, 11.4, 5.8, 27.6, 11, 45, 80), 'cor_e': (68, 11.4, 46, 67, 11, 20, 80), 'cor_s': (68, 11.4, 49.5, 34, 11.5, 50, 80), 'court': (62, 10.4, 44.5, 41, 13, 32, 85), 'court_n': (47.5, 10.6, 26.4, 47.5, 12, 50, 80), 'treehouse': (38.2, 17.4, 31.4, 50, 14, 38, 85), 'yard': (6, 10.4, 70, 60, 11, 74, 80), 'bus': (52, 10.4, 70, 68, 10, 74, 78), 'understage': (52.6, 9.6, 15.5, 60, 9.5, 8, 90)}
def scene(b, man, people=()):
    import render; s = render.Scene().add(b); s.soup.all(man); d = man.get('dressing', {})
    [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, []) if e['type'] != 'minecraft:text_display']
    return s
START = (47.5, 9.0, 50.5)
def floors(b, w=.9, h=2.7, start=START): import reach; return reach.reach(b, start, w, h, (4.5, 4.5, 91.5, 79.5))
def glowing(b):
    """Hidden light under every ceiling, so that white looks white."""
    for (x, z), n in CELL.items():
        c = ROOMS[n][1]
        if x % 4 == 2 and z % 4 == 2 and (x, c - 2, z) not in b.b: b.set(x, c - 2, z, 'light[level=15]')
def brighten(b):
    """Soft fill light three blocks above every route that would stay below level 11."""
    ban = [(q['region']['from'], q['region']['to']) for q in MAN['protected']]; n = 0
    s = sorted(q for q in floors(b, .45, .9) if q[2] < 24 and not any(f[0] <= q[0] <= t[0] + 1 and f[1] <= q[2] and f[2] <= q[1] <= t[2] + 1 for f, t in ban))
    for _ in range(4):
        l, _s = light(b); at = lambda x, y, z: l[int(x // 1) - LO[0] + 1, int(y + .3) - LO[1] + 1, int(z // 1) - LO[2] + 1]; new = []
        for v, x, y, z in sorted((int(at(x, y, z)), x, y, z) for x, z, y in s):
            if v >= 11: break
            if any(abs(x - i) + abs(z - k) < 5 and abs(y - j) < 4 for i, j, k in new): continue
            for h in (3, 2, 1, 0):
                c = (int(x // 1), int(y + .3) + h, int(z // 1))
                if c not in b.b: b.set(*c, 'light[level=%d]' % (14 if h > 1 else 11)); new.append((x, y, z)); n += 1; break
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
