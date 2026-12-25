#!/usr/bin/env python3
"""Generates the museum "Do Not Touch" (docs/design/maps/museum.md).
  map_museum.py              writes the map package
  map_museum.py look DIR [views]   renders design views
  map_museum.py reach        reach report for the three body sizes, ropes respected
x runs east, z south. Feet level 4 on the ground floor, 13 upstairs. All inner walls are two blocks thick, one layer per room."""
import json, math, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
from build import Build, HOR, DIR, CW, CCW, OPP
import museum_art as A
from map import frame, spot, box, pieces, write
RES = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/museum'
G, U = 4, 13
R = random.Random(11); pick = lambda *s: R.choice(s)
def cyc(*s): return lambda x, y, z: s[(x + z) % len(s)]
def stair(m, f, top=False): return '%s_stairs[facing=%s,half=%s]' % (m, f, 'top' if top else 'bottom')
def leaf(n): return n + '_leaves[persistent=true,distance=1]'

class Museum(Build):
    def __init__(s): super().__init__(); s.canvases, s.ropes, s.texts, s.scenery, s.props, s.mobs, s.npcs = [], [], [], [], [], [], []
    def mesh(s, n, x, y, z, yaw=0, **k): s.scenery.append(dict(mesh='museum/' + n, pos=[round(x, 3), round(y, 3), round(z, 3)], yaw=yaw, **k))
    def text(s, t, x, y, z, yaw=0, size=1., style='bold', color='#fff3d6', outline='#2b2440', **k): s.texts.append(dict(text=t, pos=[round(x, 3), round(y, 3), round(z, 3)], yaw=yaw, size=size, style=style, color=color, outline=outline, **k))
    def painting(s, v, x, y, z, d): s.props.append({'type': 'minecraft:painting', 'pos': [x + .5, y + .5, z + .5], 'nbt': {'facing': ('south', 'west', 'north', 'east').index(d), 'variant': 'minecraft:' + v}})
    def room(s, x0, z0, x1, z1, y0, y1, floor, wall, ceil=None, base=None, crown=None):
        """Floor below y0, coloured wall layer all round from y0 to y1, ceiling on y1 + 1."""
        s.fill(x0, y0, z0, x1, y1, z1, None); s.fill(x0, y0 - 1, z0, x1, y0 - 1, z1, floor); s.walls(x0 - 1, y0, z0 - 1, x1 + 1, y1, z1 + 1, wall)
        if base: s.walls(x0 - 1, y0, z0 - 1, x1 + 1, y0, z1 + 1, base)
        if ceil: s.fill(x0 - 1, y1 + 1, z0 - 1, x1 + 1, y1 + 1, z1 + 1, ceil)
        if crown:
            for x in range(x0, x1 + 1): s.set(x, y1, z0, stair(crown, 'north', True)); s.set(x, y1, z1, stair(crown, 'south', True))
            for z in range(z0, z1 + 1): s.set(x0, y1, z, stair(crown, 'west', True)); s.set(x1, y1, z, stair(crown, 'east', True))
    def opening(s, x0, y0, z0, x1, y1, z1, trim='smooth_quartz', floor='polished_andesite'):
        """Cuts a passage through a wall, with a frame round it and a threshold."""
        ax = 'x' if x1 - x0 > z1 - z0 else 'z'
        if ax == 'x': s.fill(x0 - 1, y0, z0, x1 + 1, y1 + 1, z1, trim)
        else: s.fill(x0, y0, z0 - 1, x1, y1 + 1, z1 + 1, trim)
        s.fill(x0, y0, z0, x1, y1, z1, None); s.fill(x0, y0 - 1, z0, x1, y0 - 1, z1, floor)
    def pilaster(s, x, z, y0, y1, m='quartz_pillar', cap='chiseled_quartz_block'): s.fill(x, y0, z, x, y1, z, m); s.set(x, y0, z, cap); s.set(x, y1, z, cap)
    def hang(s, name, face, plane, at, y, frame='gold'):
        """A picture on a wall. at = lowest x or z it covers, y = its lower edge."""
        w, h, title, _, _ = A.PICS[name]; e = .0
        c = {'south': (at, y, plane), 'north': (at + w, y, plane), 'east': (plane, y, at + w), 'west': (plane, y, at)}[face]
        s.canvases.append(dict(id=name, corner=list(c), facing=face, w=w, h=h, texture='museum/' + name)); s.frames = getattr(s, 'frames', []); s.frames.append((name, face, plane, at, y, w, h, frame))
    def rope(s, face, plane, a, b, y, inlay=('polished_deepslate', 'smooth_quartz'), depth=1.5):
        """Keeps seekers off a picture wall from a to b (block edges)."""
        o = {'south': (0, 1), 'north': (0, -1), 'east': (1, 0), 'west': (-1, 0)}[face]; p = plane + (o[0] + o[1]) * depth; lo, hi = min(plane, p), max(plane, p); h = 3 if y < 12 else 3
        s.ropes.append(dict(face=face, plane=plane, a=a, b=b, y=y, **({'from': [a, y, lo], 'to': [b, y + h, hi]} if o[1] else {'from': [lo, y, a], 'to': [hi, y + h, b]})))
        for i in range(int(a), int(b)):
            for k in range(2):
                q = plane + (k if o[0] + o[1] > 0 else -1 - k); c = (i, y - 1, int(q)) if o[1] else (int(q), y - 1, i); s.set(*c, inlay[k])
    def walk(s, x0, z0, dx, dz, w, n, y, m, under=None):
        """n steps up from (x0, y, z0) towards (dx, dz), w wide to the right hand positive side; solid or arched below."""
        f = {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]
        for i in range(n):
            for k in range(w):
                x, z = (x0 + dx * i, z0 + k) if dx else (x0 + k, z0 + dz * i); s.set(x, y + i, z, stair(m, f)); s.fill(x, y + i + 1, z, x, y + i + 4, z, None)
                if i: s.set(x, y + i - 1, z, stair(m, OPP[f], True))
                if under and i > 1: s.fill(x, y, z, x, y + i - 2, z, under)

def facade(x, y, z): return 'smooth_sandstone' if (y - 4) % 9 not in (0, 8) else 'cut_sandstone'
PARQUET = cyc('birch_planks', 'birch_planks', 'stripped_birch_log[axis=x]')

def shell(b):
    # site: park, street, forecourt
    b.fill(-14, 0, -8, 101, 2, 88, 'dirt'); b.fill(-14, 3, -8, 101, 3, 88, lambda x, y, z: pick('grass_block', 'grass_block', 'grass_block', 'moss_block') if z < 72 else pick('smooth_stone', 'andesite', 'polished_andesite') if z < 76 or z > 83 else 'gray_concrete')
    b.fill(0, 3, 0, 87, 3, 59, 'stone_bricks'); b.fill(0, 4, 0, 87, 20, 59, facade); b.fill(0, 13, 0, 87, 30, 15, None); b.fill(0, 21, 0, 87, 21, 59, 'smooth_sandstone')
    # single storey north row: flat roof
    b.fill(0, 11, 0, 87, 11, 17, 'smooth_stone'); b.fill(0, 12, 0, 87, 12, 15, 'light_gray_concrete'); b.walls(0, 12, 0, 87, 12, 15, 'cut_sandstone'); b.fill(0, 13, 0, 87, 13, 0, 'sandstone_wall'); 
    # terrace: nothing above the café
    b.fill(60, 13, 40, 87, 30, 59, None)

def ground(b):
    W = lambda c1, c2: (lambda x, y, z: c1 if (x + z) % 2 else c2)
    q = 'smooth_quartz'
    b.room(2, 18, 27, 37, G, 11, PARQUET, W('cyan_wool', 'cyan_concrete_powder'), 'white_terracotta', 'dark_oak_planks', 'birch')                     # teal
    b.room(2, 2, 27, 15, G, 10, cyc('dark_oak_planks', 'dark_oak_planks', 'spruce_planks'), W('mangrove_planks', 'stripped_mangrove_log'), 'white_terracotta', 'dark_oak_planks', 'dark_oak')    # oxblood
    b.room(2, 40, 27, 45, G, 11, cyc('light_blue_terracotta', 'white_terracotta'), lambda x, y, z: 'white_concrete' if y > 6 else ('light_blue_concrete', 'yellow_concrete', 'pink_concrete')[(x + z) // 3 % 3] if y == 6 else 'white_concrete', 'birch_planks', 'birch_planks')          # small masters
    b.fill(1, G, 46, 28, 11, 47, 'white_concrete')
    b.room(2, 48, 27, 57, G, 11, cyc('spruce_planks', 'birch_planks'), lambda x, y, z: 'smooth_sandstone' if y > 5 else 'spruce_planks', 'spruce_planks', 'spruce_planks')             # shop
    b.room(30, 40, 57, 57, G, 20, lambda x, y, z: 'polished_diorite' if (x // 2 + z // 2) % 2 else 'calcite', lambda x, y, z: 'calcite' if y not in (4, 12) else 'polished_andesite', None)          # hall
    b.room(30, 18, 57, 37, G, 20, lambda x, y, z: 'smooth_stone' if (x + z) % 4 else 'polished_andesite', lambda x, y, z: 'calcite' if y not in (4, 12, 20) else 'polished_andesite', None)    # court
    b.room(60, 18, 85, 37, G, 20, cyc('spruce_planks', 'dark_oak_planks', 'spruce_planks'), lambda x, y, z: 'green_terracotta' if y > 5 else 'dark_oak_planks', None)                # history
    b.room(60, 40, 85, 57, G, 11, lambda x, y, z: 'white_concrete' if (x + z) % 2 else 'black_concrete', lambda x, y, z: 'white_terracotta' if y > 6 else 'dark_prismarine' if y < 6 else 'smooth_quartz', 'birch_planks')  # café
    b.room(30, 2, 43, 15, G, 10, 'smooth_stone', lambda x, y, z: 'white_concrete' if y > 5 else 'light_gray_concrete', 'light_gray_concrete')         # workshop
    b.room(46, 2, 63, 15, G, 10, lambda x, y, z: 'gray_concrete' if 8 <= z <= 9 else 'smooth_stone', lambda x, y, z: 'bricks', 'light_gray_concrete')          # depot
    b.room(66, 2, 85, 15, G, 10, lambda x, y, z: 'gray_concrete' if (x + z) % 7 else 'light_gray_concrete', lambda x, y, z: 'light_gray_concrete' if y > 5 else 'yellow_concrete' if (x + z + y) % 4 < 2 else 'black_concrete', 'gray_concrete')          # dock
    for a in ((22, G, 16, 25, 7, 17), (4, G, 38, 7, 7, 39), (28, G, 26, 29, 7, 29), (28, G, 7, 29, 7, 10), (28, G, 41, 29, 7, 44), (40, G, 38, 47, 8, 39), (58, G, 26, 59, 7, 29), (34, G, 16, 37, 7, 17), (50, G, 16, 53, 7, 17), (44, G, 10, 45, 7, 13),
              (78, G, 38, 81, 7, 39), (58, G, 41, 59, 7, 44), (40, G, 58, 47, 8, 59), (12, G, 58, 15, 7, 59), (64, G, 58, 67, 7, 59), (8, G, 46, 11, 7, 47), (21, G, 46, 24, 7, 47)): b.opening(*a)

def upper(b):
    b.fill(1, 12, 17, 28, 12, 58, 'smooth_stone')
    b.room(2, 40, 27, 57, U, 20, cyc('jungle_planks', 'jungle_planks', 'stripped_jungle_log[axis=z]'), lambda x, y, z: 'yellow_terracotta' if (x + z) % 2 else 'ochre' if False else 'stripped_bamboo_block', 'white_terracotta', 'dark_oak_planks', 'dark_oak')     # mustard
    b.room(2, 18, 27, 37, U, 20, lambda x, y, z: 'white_concrete' if (x // 2 + z // 2) % 2 else 'smooth_quartz', 'white_concrete', 'white_concrete')         # modern
    # hall balcony round the void x34..53, z44..57
    b.fill(30, 12, 40, 57, 12, 43, 'polished_diorite'); 
    for x in (30, 54): b.fill(x, 12, 44, x + 3, 12, 47, 'polished_diorite')
    # twin stairs
    for x in (30, 54): b.walk(x, 56, 0, -1, 4, 9, G, 'quartz', 'calcite')
    # bridge over the court
    b.fill(30, 12, 26, 57, 12, 29, lambda x, y, z: 'iron_block' if z in (26, 29) else 'smooth_quartz')
    # history balcony and stair
    b.fill(60, 12, 18, 63, 12, 37, 'spruce_planks'); b.fill(64, 12, 34, 67, 12, 37, 'spruce_planks'); b.walk(76, 34, -1, 0, 4, 9, G, 'spruce', None)
    # terrace
    b.fill(60, 12, 40, 85, 12, 57, lambda x, y, z: 'terracotta' if (x + z) % 2 else 'smooth_sandstone'); b.fill(58, 13, 40, 59, 20, 59, facade)
    for a in ((28, U, 41, 29, 16, 44), (14, U, 38, 17, 16, 39), (28, U, 26, 29, 16, 29), (58, U, 26, 59, 16, 29), (62, U, 38, 65, 16, 39), (58, U, 41, 59, 16, 44)): b.opening(*a)
    b.fill(86, 13, 38, 87, 14, 59, 'cut_sandstone'); b.fill(60, 13, 58, 87, 14, 59, 'cut_sandstone'); b.fill(60, 15, 58, 87, 15, 59, 'smooth_sandstone_slab'); b.fill(86, 15, 40, 87, 15, 59, 'smooth_sandstone_slab')
    # outer stair to the terrace
    b.walk(73, 60, 1, 0, 4, 9, G, 'sandstone', None); b.fill(82, 12, 60, 85, 12, 63, 'smooth_sandstone'); b.fill(82, 13, 58, 85, 17, 59, None); b.fill(82, 12, 58, 85, 12, 59, 'smooth_sandstone')

def roofs(b):
    cx, cz = 44., 49.
    # hall ceiling with the round opening, drum and dome
    for x in range(29, 59):
        for z in range(39, 59):
            d = math.hypot(x + .5 - cx, z + .5 - cz)
            if d > 8.6: b.set(x, 21, z, 'smooth_quartz')
            else: b.set(x, 21, z, None)
    for x in range(33, 55):
        for z in range(38, 60):
            d = math.hypot(x + .5 - cx, z + .5 - cz); a = math.degrees(math.atan2(z + .5 - cz, x + .5 - cx)) % 45
            if 8.6 < d <= 9.8:
                for y in range(22, 26): b.set(x, y, z, 'glass' if 12 < a < 33 and y < 25 else 'smooth_sandstone' if y < 25 else 'cut_sandstone')
            for y in range(26, 36):
                e = math.hypot(d, (y - 25.5) * 1.0)
                if 8.7 < e <= 9.9: b.set(x, y, z, 'glass' if 14 < a < 31 and y < 33 else 'waxed_oxidized_cut_copper' if a > 5 and a < 40 else 'waxed_weathered_copper')
    b.fill(43, 35, 48, 44, 36, 49, 'waxed_weathered_copper'); b.fill(43, 37, 48, 44, 37, 49, 'gold_block')
    # glass roof over the court, a flat vault with ribs
    for x in range(29, 59):
        for z in range(17, 39):
            h = 21 + round(4.2 * math.sin(math.pi * (z - 16.5) / 21.5) ** .7) if 17 < z < 38 else 21
            r = x % 4 == 1; b.fill(x, 21, z, x, max(21, h), z, None); b.set(x, h, z, 'smooth_quartz' if h == 21 else 'waxed_oxidized_copper' if r else 'glass')
            if x in (29, 58) and h > 21: b.fill(x, 21, z, x, h, z, 'smooth_sandstone')
        for z in range(18, 37): # close the steps of the vault
            a, c = [max(y for y in range(21, 27) if (x, y, q) in b.b) for q in (z, z + 1)]
            for y in range(min(a, c) + 1, max(a, c)): b.set(x, y, z if a > c else z + 1, 'waxed_oxidized_copper' if x % 4 == 1 else 'glass')
    # history roof with a lantern strip, modern wing with four skylights, mustard with one
    b.fill(60, 21, 18, 85, 21, 37, 'dark_oak_planks'); b.fill(66, 21, 25, 81, 21, 30, 'glass'); [b.fill(x, 21, 25, x, 21, 30, 'dark_oak_log[axis=z]') for x in (70, 74, 78)]
    for x in (5, 17): [b.fill(x, 21, z, x + 7, 21, z + 3, 'glass') for z in (21, 31)]
    b.fill(9, 21, 46, 20, 21, 51, 'glass'); b.fill(14, 21, 46, 15, 21, 51, 'dark_oak_planks')
    # parapets
    for a in ((0, 0, 29, 59), (58, 16, 87, 39)): b.walls(a[0], 22, max(a[1], 16), a[2], 22, a[3], 'cut_sandstone')

def windows(b):
    """High windows; the low sun comes from the west."""
    P = 'glass_pane'
    for z in (43, 47, 51, 55): pass
    # shop and mustard, south front
    for x in (3, 18, 23): b.fill(x, 5, 58, x + 3, 8, 58, None); b.fill(x, 5, 59, x + 3, 8, 59, P); b.fill(x, 5, 58, x + 3, 5, 58, 'spruce_slab[type=bottom]') if False else None
    # hall: tall windows left and right of the portal, upper row over it
    for x in (35, 50): b.fill(x, 5, 58, x + 2, 10, 58, None); b.fill(x, 5, 59, x + 2, 10, 59, P)
    for x in (35, 40, 45, 50): b.fill(x, 14, 58, x + 2, 19, 58, None); b.fill(x, 14, 59, x + 2, 19, 59, P)
    # café: south and east
    for x in (69, 77, 81): b.fill(x, 5, 58, x + 2, 9, 58, None); b.fill(x, 5, 59, x + 2, 9, 59, P)
    for z in (42, 46, 50, 54): b.fill(86, 5, z, 86, 9, z + 2, None); b.fill(87, 5, z, 87, 9, z + 2, P)
    # history: high east windows above the diorama and over the balcony
    for z in (20, 25, 30, 35): b.fill(86, 14, z, 86, 18, z + 1, None); b.fill(87, 14, z, 87, 18, z + 1, P)
    # west light in the modern wing and in the salon is kept out by the pictures, a slot window each at the corner
    for z0, y0 in ((36, 14), (40, 14), (55, 14)): b.fill(0, y0, z0, 0, y0 + 5, z0 + 1, P); b.fill(1, y0, z0, 1, y0 + 5, z0 + 1, None)
    for z0 in (42, 49, 53): b.fill(0, 6, z0, 0, 9, z0 + 2, P); b.fill(1, 6, z0, 1, 9, z0 + 2, None)
    for z0 in (19, 35): b.fill(0, 6, z0, 0, 9, z0 + 1, P); b.fill(1, 6, z0, 1, 9, z0 + 1, None)

def pictures(b):
    r, h, p = b.rope, b.hang, b.pilaster
    # teal: x 2..27, z 18..37
    p(20, 18, G, 11); p(27, 18, G, 11); r('south', 18, 2, 20, G); h('harbour', 'south', 18, 3, 5); h('mountain', 'south', 18, 13, 5)
    p(2, 21, G, 11); p(2, 34, G, 11); r('east', 2, 22, 34, G); h('committee', 'east', 2, 22, 5); h('untitled_teal', 'east', 2, 31, 5, 'white')
    p(9, 37, G, 11); r('north', 38, 10, 28, G); h('cake_lady', 'north', 38, 12, 5); h('late_gentleman', 'north', 38, 17, 5); h('general', 'north', 38, 22, 5)
    b.fill(9, G, 27, 20, 10, 28, lambda x, y, z: 'dark_oak_planks' if y == 4 else 'cyan_wool' if x % 2 else 'cyan_concrete_powder'); b.fill(9, 11, 27, 20, 11, 28, 'birch_planks')
    for x in (8, 21): b.fill(x, G, 26, x, 11, 29, 'quartz_pillar'); b.fill(x, G, 26, x, G, 29, 'chiseled_quartz_block')
    r('north', 27, 9, 21, G); h('cows', 'north', 27, 11, 5); r('south', 29, 9, 21, G); h('audience', 'south', 29, 11, 5)
    # oxblood: x 2..27, z 2..15
    r('south', 2, 2, 28, G); h('breakfast', 'south', 2, 3, 5, 'oak'); h('market', 'south', 2, 9, 4.5); h('melon', 'south', 2, 22, 5)
    r('east', 2, 3.5, 14.5, G) if False else None
    p(20, 15, G, 10); p(27, 15, G, 10); r('north', 16, 2, 20, G); h('storm', 'north', 16, 3, 5); h('untitled_ox', 'north', 16, 12, 5, 'white')
    p(2, 4, G, 10) if False else None; r('east', 2, 3, 15, G); h('shelf', 'east', 2, 6, 5, 'oak')
    # small masters
    p(9, 40, G, 11, 'birch_log', 'birch_planks'); r('south', 40, 10, 28, G); h('family', 'south', 40, 11, 5, 'tape'); h('dragon', 'south', 40, 17, 5, 'tape'); h('rocket', 'south', 40, 24, 5, 'tape')
    # hall balcony
    p(35, 40, U, 20); p(52, 40, U, 20); r('south', 40, 36, 52, U); h('balloons', 'south', 40, 39, 14.5)
    # court
    p(38, 18, G, 11); p(49, 18, G, 11); r('south', 18, 39, 49, G); h('sea', 'south', 18, 39, 5, 'tile')
    # history diorama
    p(85, 19, G, 11, 'stripped_dark_oak_log', 'dark_oak_planks'); p(85, 33, G, 11, 'stripped_dark_oak_log', 'dark_oak_planks'); r('west', 86, 20, 33, G); h('savannah', 'west', 86, 20, 5, 'black') if False else h('savannah', 'west', 86, 20, 5, 'black')
    # café
    p(77, 40, G, 11); r('south', 40, 60, 77, G); h('soup', 'south', 40, 61, 5, 'oak'); h('night_train', 'south', 40, 66, 5, 'black')
    # workshop, depot
    r('south', 2, 30, 44, G); h('repair', 'south', 2, 34, 5, 'none'); r('south', 2, 46, 64, G); h('parcel', 'south', 2, 57, 4.5, 'none')
    # mustard: x 2..27, z 40..57
    p(2, 42, U, 20); p(2, 54, U, 20); r('east', 2, 43, 54, U); h('city', 'east', 2, 43, 14)
    r('north', 58, 2, 28, U); h('jigsaw', 'north', 58, 4, 14); h('quilt', 'north', 58, 13, 14, 'oak'); h('untitled_mustard', 'north', 58, 22, 14, 'white')
    p(12, 40, U, 20); p(19, 40, U, 20); r('south', 40, 2, 12, U); h('tiles', 'south', 40, 4, 15, 'black'); r('south', 40, 20, 28, U); h('birches', 'south', 40, 21, 14)
    # modern: x 2..27, z 18..37
    r('south', 18, 2, 28, U); h('sneeze', 'south', 18, 4, 14, 'white'); h('argument', 'south', 18, 18, 14, 'black')
    r('east', 2, 18, 36, U); h('stairs', 'east', 2, 20, 14, 'none'); h('white', 'east', 2, 29, 14, 'white')
    p(12, 37, U, 20, 'white_concrete', 'white_concrete'); p(19, 37, U, 20, 'white_concrete', 'white_concrete'); r('north', 38, 2, 12, U); h('sunset_bands', 'north', 38, 4, 14, 'none'); r('north', 38, 20, 28, U); h('buttons', 'north', 38, 21, 14.5, 'white')
    b.fill(10, U, 27, 21, 20, 28, 'white_concrete')
    for x in (9, 22): b.fill(x, U, 26, x, 20, 29, 'white_concrete')
    r('north', 27, 10, 22, U); h('face', 'north', 27, 13, 13.5, 'none'); r('south', 29, 10, 22, U); h('untitled_modern', 'south', 29, 13, 14, 'white')

def doors(b):
    for x in range(72, 78): b.fill(x, G, 16, x, 8, 17, 'yellow_concrete' if x % 2 else 'black_concrete') if False else b.fill(x, G, 16, x, 7, 17, 'light_gray_concrete' if (x % 2) else 'iron_block')
    b.fill(71, G, 16, 71, 8, 17, 'polished_andesite'); b.fill(78, G, 16, 78, 8, 17, 'polished_andesite'); b.fill(71, 8, 16, 78, 8, 17, 'polished_andesite')
    b.fill(64, G, 6, 65, 7, 9, lambda x, y, z: 'light_gray_concrete' if z % 2 else 'iron_block'); b.fill(64, G, 5, 65, 8, 5, 'polished_andesite'); b.fill(64, G, 10, 65, 8, 10, 'polished_andesite'); b.fill(64, 8, 5, 65, 8, 10, 'polished_andesite')

MAN = {
    'format': 1, 'id': 'paintedprophunt:museum', 'name': 'Do Not Touch', 'description': 'The museum is closed, the pictures are not empty. Sink into a painting, stand on a plinth, be art. Mind the ropes.', 'players': {'min': 4, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(-14, 0, -8, 101, 41, 88), 'time': 10500, 'weather': 'clear', 'safe': spot(44, 4, 33.5, 180),
    'spawns': {'hiders': [], 'seekers': [spot(x + .5, 4, z + .5, 0) for z in (12, 9) for x in (74, 72, 76, 70)], 'conversions': [spot(74.5, 4, 20.5, 0), spot(72.5, 4, 20.5, 0), spot(76.5, 4, 20.5, 0), spot(61.5, 4, 8.5, 90), spot(62.5, 4, 12.5, 90)]},
    'waiting': box(64, 3, 0, 87, 11, 17),
    'doors': [{'id': 'south_shutter', 'region': box(72, 4, 16, 77, 7, 17), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.iron_door.open'},
              {'id': 'west_shutter', 'region': box(64, 4, 6, 65, 7, 9), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.iron_door.open'}],
    'play': box(1, 3, 1, 86, 24, 69), 'spectate': box(-4, 3, -4, 91, 34, 74), 'protected': []}
HSPAWN = [(44, 4, 48, 180), (40.5, 4, 48.5, 135), (47.5, 4, 48.5, 225), (44, 4, 33.5, 0), (36.5, 4, 31.5, 0), (52.5, 4, 31.5, 0), (24.5, 4, 24.5, 90), (14.5, 4, 32.5, 90), (24.5, 4, 12.5, 90), (18.5, 4, 53.5, 90), (66.5, 4, 48.5, -90), (70.5, 4, 28.5, 0), (44, 13, 28.5, 0), (24.5, 13, 48.5, 90), (24.5, 13, 24.5, 90), (66.5, 13, 48.5, -90), (44, 4, 63.5, 180), (20.5, 4, 64.5, 180)]

def museum():
    R.seed(11); b = Museum(); shell(b); ground(b); upper(b); roofs(b); windows(b); doors(b); pictures(b); b.connect(); return b

def manifest(b):
    m = json.loads(json.dumps(MAN)); m['spawns']['hiders'] = [spot(*s) for s in HSPAWN]; m['dressing'] = {'mobs': b.mobs, 'npcs': b.npcs, 'props': b.props}
    m['scenery'] = b.scenery; m['texts'] = b.texts; m['canvases'] = b.canvases; m['ropes'] = [{'from': r['from'], 'to': r['to']} for r in b.ropes]; return m

VIEWS = {'overview': (120, 62, 118, 44, 6, 36, 42), 'overview_n': (-30, 60, -30, 44, 6, 34, 42), 'front': (44, 7, 84, 44, 13, 58, 75), 'hall': (44, 6.5, 56, 44, 9, 40, 85), 'hall_up': (46, 6.5, 41, 43, 14, 56, 90), 'balcony': (31, 15.5, 41, 50, 13, 52, 85), 'court': (31, 6.5, 36, 48, 8, 20, 85), 'court_up': (56, 15.5, 28, 30, 11, 24, 80),
         'teal': (26.5, 6.5, 36, 8, 7, 18, 85), 'teal2': (3.5, 6.5, 25, 20, 7, 27, 85), 'teal3': (26, 6.5, 31, 6, 7, 36, 85), 'oxblood': (26.5, 6.5, 14, 10, 7, 2, 85), 'masters': (27, 6.5, 44, 12, 6, 40, 85), 'shop': (26.5, 6.5, 49, 6, 5.5, 56, 85), 'cafe': (84, 6.5, 56, 64, 6, 41, 85), 'history': (61, 6.5, 19, 84, 8, 34, 85), 'history_up': (61.5, 15.5, 36, 82, 8, 24, 85),
         'workshop': (31, 6.5, 14.5, 40, 6, 3, 85), 'depot': (47, 6.5, 14.5, 62, 6, 4, 85), 'dock': (84.5, 6.5, 14.5, 68, 6, 4, 85), 'mustard': (26.5, 15.5, 42, 6, 16, 56, 85), 'mustard2': (4, 15.5, 54, 24, 16, 41, 85), 'modern': (26.5, 15.5, 36, 6, 16, 20, 85), 'modern2': (3.8, 15.5, 25, 20, 16, 19, 85), 'terrace': (61, 15.5, 41, 84, 13, 56, 85), 'forecourt': (4, 6.5, 68, 60, 9, 58, 80)}
def scene(b, people=True):
    import render; s = render.Scene().add(b)
    for e in b.props + b.mobs + b.npcs: s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {}))
    return s
def look(d, views, size=(720, 405)):
    b = museum(); s = scene(b); s.shoot([('%s/%s.png' % (d, v), VIEWS[v], None) for v in views if v in VIEWS], size, MAN['time'])
    if 'plan' in views: s.plan(d + '/plan.png', 8, (1160, 970)); s.plan(d + '/plan_up.png', 17, (1160, 970))
def reachable(b, w, h, start=(44.5, 4., 33.5)):
    import reach, build as B
    c = Build(); c.b = b.b; hold = {}
    if w > .5: # ropes as solid cells of the coarse kind the reach tool knows: checked on the body's own box
        rs = [r['from'] + r['to'] for r in b.ropes]; f = B.boxes
        real = c.get
        def get(x, y, z): return real(x, y, z)
        def boxes(n, p): return f(n, p)
        solid = {}
        for q in rs:
            for x in range(math.floor(q[0]), math.ceil(q[3])):
                for z in range(math.floor(q[2]), math.ceil(q[5])):
                    for y in range(math.floor(q[1]), math.ceil(q[4])): solid[(x, y, z)] = 1
        c.b = dict(b.b); [c.b.setdefault(k, B.parse('barrier')) for k in solid]
    return reach.reach(c, start, w, h, (1, 1, 87, 70))
def main():
    a = sys.argv[1:]
    if a and a[0] == 'look': return look(a[1], a[2:] or list(VIEWS))
    b = museum()
    if a and a[0] == 'reach':
        for w, h in ((.45, .9), (.9, .9), (.9, 2.7)): r = reachable(b, w, h); print('%.2f x %.1f: %d spots, %d ground, %d upper' % (w, h, len(r), sum(f < 11 for _, _, f in r), sum(f >= 11 for _, _, f in r)))
        return
    os.makedirs(RES, exist_ok=True); write(pieces(b, manifest(b), RES), RES + '/map.json')
if __name__ == '__main__': main()
