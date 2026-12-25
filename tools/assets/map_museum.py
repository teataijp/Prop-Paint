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
        w, h, title, _, _ = A.PICS[name]; frame = dict(white='ivory', black='ebony', oak='walnut', none='ivory' if y > 12 else 'walnut').get(frame, frame)
        c = {'south': (at, y, plane), 'north': (at + w, y, plane), 'east': (plane, y, at + w), 'west': (plane, y, at)}[face]
        s.canvases.append(dict(id=name, corner=list(c), facing=face, w=w, h=h, texture='museum/' + name)); s.frames = getattr(s, 'frames', []); s.frames.append((name, face, plane, at, y, w, h, frame))
    def rope(s, face, plane, a, b, y, inlay=('polished_deepslate', 'smooth_quartz'), depth=1.5):
        """Keeps seekers off a picture wall from a to b (block edges)."""
        o = {'south': (0, 1), 'north': (0, -1), 'east': (1, 0), 'west': (-1, 0)}[face]; p = plane + (o[0] + o[1]) * depth; lo, hi = min(plane, p), max(plane, p); h = 7 # up to the ceiling, or somebody climbs along the top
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
def stonewall(x, y, z): return 'polished_andesite' if y in (4, 12) else 'quartz_bricks' if y < 7 else 'chiseled_quartz_block' if y == 20 else 'smooth_quartz' if (x * 3 + z * 3 + y) % 13 else 'quartz_bricks'
def coffer(x, y, z): return 'birch_planks' if x % 6 == 2 or z % 5 == 2 else 'white_concrete'
PARQUET = cyc('birch_planks', 'birch_planks', 'stripped_birch_log[axis=x]')

def shell(b):
    # site: park, street, forecourt
    b.fill(-14, 0, -8, 101, 2, 88, 'dirt'); b.fill(-14, 3, -8, 101, 3, 88, lambda x, y, z: pick('grass_block', 'grass_block', 'grass_block', 'moss_block') if z < 72 else pick('smooth_stone', 'andesite', 'polished_andesite') if z < 76 or z > 83 else 'gray_concrete')
    b.fill(0, 3, 0, 87, 3, 59, 'stone_bricks'); b.fill(0, 4, 0, 87, 20, 59, facade); b.fill(0, 13, 0, 87, 30, 15, None); b.fill(0, 21, 0, 87, 21, 59, 'smooth_sandstone')
    # single storey north row: flat roof
    b.fill(0, 11, 0, 87, 11, 17, 'smooth_stone'); b.fill(0, 12, 0, 87, 12, 15, 'light_gray_concrete'); b.walls(0, 12, 0, 87, 12, 15, 'cut_sandstone'); b.fill(0, 13, 0, 87, 13, 0, 'sandstone_wall'); 
    # terrace: nothing above the café
    b.fill(60, 13, 40, 87, 30, 59, None)

def damask(dado, one, two, frieze, y0, y1):
    """Gallery wall: panelled dado, woven stripes, a frieze under the cornice."""
    return lambda x, y, z: dado[(x + z) % 2] if y == y0 else frieze[(x + z) % len(frieze)] if y >= y1 - 1 else one if (x + z) % 2 else two
def inlay(b, x0, z0, x1, z1, y, line, dot, field=None, rose=None):
    """Polished border round a room just outside the ropes, a dot in each corner, and a rose in the middle: every wing has its own."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            e = min(x - x0, x1 - x, z - z0, z1 - z)
            if e == 2: b.set(x, y - 1, z, dot if (x - x0 == 2 or x1 - x == 2) and (z - z0 == 2 or z1 - z == 2) or (x + z) % 6 == 0 else line)
            elif field and e == 3: b.set(x, y - 1, z, field)
    if rose:
        cx, cz, r = rose
        for x in range(math.floor(cx - r), math.ceil(cx + r) + 1):
            for z in range(math.floor(cz - r), math.ceil(cz + r) + 1):
                u, v = abs(x + .5 - cx), abs(z + .5 - cz); d = math.hypot(u, v)
                if d <= r: b.set(x, y - 1, z, line if d > r - 1 else dot if u * v < r * .32 or abs(u - v) < .6 and d < r * .7 else field or line)
def ground(b):
    W = lambda c1, c2: (lambda x, y, z: c1 if (x + z) % 2 else c2)
    q = 'smooth_quartz'
    b.room(2, 18, 27, 37, G, 10, PARQUET, damask(('stripped_dark_oak_log', 'dark_oak_planks'), 'warped_planks', 'stripped_warped_stem', ('dark_prismarine',), 4, 10), coffer, None, 'dark_oak')                     # teal
    b.room(2, 2, 27, 15, G, 10, cyc('dark_oak_planks', 'dark_oak_planks', 'spruce_planks'), damask(('stripped_dark_oak_log', 'dark_oak_planks'), 'mangrove_planks', 'stripped_mangrove_log', ('red_nether_bricks',), 4, 10), coffer, None, 'dark_oak')    # oxblood
    b.room(2, 40, 27, 45, G, 10, cyc('light_blue_terracotta', 'white_terracotta'), lambda x, y, z: ('red_concrete', 'yellow_concrete', 'blue_concrete', 'lime_concrete')[(x + z) // 2 % 4] if y == 4 else 'white_wool' if y == 10 or (x * 7 + z * 5) % 23 < 5 and y in (8, 9) else 'light_blue_wool' if (x + y + z) % 2 else 'light_blue_concrete_powder', coffer, None, 'cherry')          # small masters, sky with clouds
    b.fill(1, G, 46, 28, 11, 47, 'white_concrete')
    b.room(2, 48, 27, 57, G, 10, cyc('dark_oak_planks', 'cherry_planks'), damask(('dark_oak_planks', 'stripped_dark_oak_log'), 'cherry_planks', 'pink_terracotta', ('stripped_cherry_log[axis=x]', 'white_terracotta'), 4, 10), lambda x, y, z: 'dark_oak_planks' if x % 4 == 2 else 'birch_planks', None, 'dark_oak')             # shop
    b.room(30, 40, 57, 57, G, 20, lambda x, y, z: 'polished_andesite' if (x // 2 + z // 2) % 2 else 'smooth_quartz', stonewall, None)          # hall
    b.room(30, 18, 57, 37, G, 20, lambda x, y, z: 'smooth_stone' if (x + z) % 4 else 'polished_andesite', stonewall, None)    # court
    b.room(60, 18, 85, 37, G, 20, cyc('spruce_planks', 'dark_oak_planks', 'spruce_planks'), lambda x, y, z: 'dark_oak_planks' if y in (4, 12) else 'stripped_dark_oak_log' if (x + 1) % 9 == 0 and z in (17, 38) or z % 7 == 0 and x in (59, 86) else 'green_terracotta' if y < 8 else 'smooth_sandstone', None)                # history
    b.room(60, 40, 85, 57, G, 10, lambda x, y, z: 'white_concrete' if (x + z) % 2 else 'black_concrete', lambda x, y, z: 'white_terracotta' if y > 6 else 'dark_prismarine' if y < 6 else 'smooth_quartz', lambda x, y, z: 'dark_prismarine' if x % 5 == 2 or z % 5 == 0 else 'white_concrete')  # café
    b.room(30, 2, 43, 15, G, 10, 'smooth_stone', lambda x, y, z: 'white_concrete' if y > 6 else 'orange_concrete' if y == 6 else 'light_blue_terracotta', lambda x, y, z: 'spruce_planks' if x % 5 == 0 else 'white_concrete')         # workshop
    b.room(46, 2, 63, 15, G, 10, lambda x, y, z: 'gray_concrete' if 8 <= z <= 9 else 'smooth_stone', lambda x, y, z: 'cyan_concrete' if y < 6 else 'yellow_concrete' if y == 6 else 'bricks', lambda x, y, z: 'spruce_planks' if x % 5 == 0 else 'white_concrete')          # depot
    b.room(66, 2, 85, 15, G, 10, lambda x, y, z: 'smooth_stone' if (x + z) % 7 else 'polished_andesite', lambda x, y, z: 'white_concrete' if y > 5 else 'yellow_concrete' if (x + z + y) % 4 < 2 else 'black_concrete', 'light_gray_concrete')          # dock
    for a in ((22, G, 16, 25, 7, 17), (4, G, 38, 7, 7, 39), (28, G, 26, 29, 7, 29), (28, G, 7, 29, 7, 10), (28, G, 41, 29, 7, 44), (40, G, 38, 47, 8, 39), (58, G, 26, 59, 7, 29), (34, G, 16, 37, 7, 17), (50, G, 16, 53, 7, 17), (44, G, 10, 45, 7, 13),
              (78, G, 38, 81, 7, 39), (58, G, 41, 59, 7, 44), (40, G, 58, 47, 8, 59), (12, G, 58, 15, 7, 59), (64, G, 58, 67, 7, 59), (8, G, 46, 11, 7, 47), (21, G, 46, 24, 7, 47)): b.opening(*a)

def upper(b):
    b.fill(1, 12, 17, 28, 12, 58, 'smooth_stone')
    b.room(2, 40, 27, 57, U, 20, cyc('jungle_planks', 'jungle_planks', 'stripped_jungle_log[axis=z]'), lambda x, y, z: 'yellow_terracotta' if (x + z) % 2 else 'ochre' if False else 'stripped_bamboo_block', coffer, 'dark_oak_planks', 'dark_oak')     # mustard
    b.room(2, 18, 27, 37, U, 20, lambda x, y, z: 'white_concrete' if (x // 2 + z // 2) % 2 else 'smooth_quartz', 'white_concrete', 'white_concrete')         # modern
    # hall balcony round the void x34..53, z44..57
    b.fill(30, 12, 40, 57, 12, 43, 'smooth_stone'); 
    for x in (30, 54): b.fill(x, 12, 44, x + 3, 12, 47, 'smooth_stone')
    # twin stairs
    for x in (30, 54): b.walk(x, 56, 0, -1, 4, 9, G, 'quartz', lambda x, y, z: 'polished_andesite' if y == 4 else 'quartz_bricks')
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
    b.fill(60, 21, 18, 85, 21, 37, 'spruce_planks'); b.fill(63, 21, 21, 82, 21, 32, 'glass'); [b.fill(x, 21, 21, x, 21, 32, 'dark_oak_log[axis=z]') for x in (66, 70, 74, 78)]
    for x in (5, 17): [b.fill(x, 21, z, x + 7, 21, z + 3, 'glass') for z in (21, 31)]
    b.fill(9, 21, 46, 20, 21, 51, 'glass'); b.fill(14, 21, 46, 15, 21, 51, 'dark_oak_planks')
    # parapets
    for a in ((0, 0, 29, 59), (58, 16, 87, 39)): b.walls(a[0], 22, max(a[1], 16), a[2], 22, a[3], 'cut_sandstone')

def fronts(b):
    """Outside only: pilaster strips, cornices, blind windows upstairs where pictures hang inside."""
    for x in (1, 9, 17, 27): b.fill(x, G, 60, x, 20, 60, 'cut_sandstone'); b.set(x, G, 60, 'chiseled_sandstone'); b.set(x, 20, 60, 'chiseled_sandstone')
    for x in (59, 69 - 1, 87): b.fill(x, G, 60, x, 14, 60, 'cut_sandstone')
    for x in range(0, 60):
        if (x, 21, 60) not in b.b: b.set(x, 21, 60, stair('sandstone', 'north', True)); b.set(x, 22, 60, 'smooth_sandstone_slab')
        if not 33 < x < 54 and (x, 12, 60) not in b.b: b.set(x, 12, 60, stair('sandstone', 'north', True))
    for x in range(60, 73): b.set(x, 12, 60, stair('sandstone', 'north', True))
    for x in (4, 12, 21):
        b.fill(x, 14, 59, x + 2, 18, 59, 'light_blue_stained_glass'); b.fill(x, 13, 60, x + 2, 13, 60, 'smooth_sandstone_slab[type=top]'); b.fill(x - 1, 19, 60, x + 3, 19, 60, stair('sandstone', 'north', True)); [b.set(x + i, 14, 60, pick(*FLOWERS)) for i in (0, 2)]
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

def floors(b):
    inlay(b, 2, 18, 27, 37, G, 'warped_planks', 'gold_block', 'dark_oak_planks'); inlay(b, 2, 2, 27, 15, G, 'red_nether_bricks', 'gold_block', 'mangrove_planks')
    inlay(b, 2, 40, 27, 57, U, 'yellow_glazed_terracotta', 'gold_block', 'dark_oak_planks'); inlay(b, 2, 18, 27, 37, U, 'light_gray_concrete', 'red_concrete')
    inlay(b, 60, 18, 85, 37, G, 'green_terracotta', 'emerald_block', 'dark_oak_planks'); inlay(b, 30, 18, 57, 37, G, 'dark_prismarine', 'waxed_oxidized_copper', None, (44, 33.5, 3)) 
    inlay(b, 2, 48, 27, 57, G, 'pink_terracotta', 'cherry_planks'); inlay(b, 30, 40, 57, 57, G, 'polished_deepslate', 'gold_block', None, (44, 49, 5.6))
    for a, m in (((22, 16, 25, 17), 'red_nether_bricks'), ((28, 7, 29, 10), 'red_nether_bricks'), ((28, 26, 29, 29), 'warped_planks'), ((4, 38, 7, 39), 'warped_planks'), ((28, 41, 29, 44), 'light_blue_terracotta'), ((58, 26, 59, 29), 'green_terracotta'), ((78, 38, 81, 39), 'green_terracotta'), ((58, 41, 59, 44), 'dark_prismarine'), ((40, 38, 47, 39), 'dark_prismarine')): b.fill(a[0], 3, a[1], a[2], 3, a[3], m) # thresholds announce the next wing
    for a, m in (((28, 41, 29, 44), 'yellow_glazed_terracotta'), ((14, 38, 17, 39), 'yellow_glazed_terracotta'), ((28, 26, 29, 29), 'red_concrete'), ((58, 26, 59, 29), 'green_terracotta'), ((58, 41, 59, 44), 'terracotta')): b.fill(a[0], 12, a[1], a[2], 12, a[3], m)
def pictures(b):
    floors(b)
    r, h, p = b.rope, b.hang, b.pilaster
    # teal: x 2..27, z 18..37
    p(20, 18, G, 10); p(27, 18, G, 10); r('south', 18, 2, 20, G); h('harbour', 'south', 18, 3, 4.5); h('mountain', 'south', 18, 13, 5)
    p(2, 21, G, 10); p(2, 34, G, 10); r('east', 2, 22, 34, G); h('committee', 'east', 2, 22, 4.5); h('untitled_teal', 'east', 2, 31, 5, 'white')
    p(9, 37, G, 10); r('north', 38, 10, 28, G); h('cake_lady', 'north', 38, 12, 5); h('late_gentleman', 'north', 38, 17, 5); h('general', 'north', 38, 22, 5)
    b.fill(9, G, 27, 20, 10, 28, damask(('stripped_dark_oak_log', 'dark_oak_planks'), 'warped_planks', 'stripped_warped_stem', ('dark_prismarine',), 4, 10)); pass
    for x in (8, 21): b.fill(x, G, 26, x, 10, 29, 'dark_prismarine'); b.fill(x, G, 26, x, G, 29, 'chiseled_quartz_block')
    r('north', 27, 9, 21, G); h('cows', 'north', 27, 11, 4.5); r('south', 29, 9, 21, G); h('audience', 'south', 29, 11, 4.5)
    # oxblood: x 2..27, z 2..15
    r('south', 2, 2, 28, G); h('breakfast', 'south', 2, 3, 5, 'oak'); h('market', 'south', 2, 9, 4.5); h('melon', 'south', 2, 22, 4.5)
    b.fill(8, 10, 2, 21, 10, 2, None) # the cornice makes room for the market
    r('east', 2, 3.5, 14.5, G) if False else None
    p(20, 15, G, 10); p(27, 15, G, 10); r('north', 16, 2, 20, G); h('storm', 'north', 16, 3, 5); h('untitled_ox', 'north', 16, 12, 5, 'white')
    p(2, 4, G, 10) if False else None; r('east', 2, 3, 15, G); h('shelf', 'east', 2, 6, 5, 'oak')
    # small masters
    p(9, 40, G, 10, 'birch_log', 'birch_planks'); r('south', 40, 10, 28, G); h('family', 'south', 40, 11, 5, 'tape'); h('dragon', 'south', 40, 17, 5, 'tape'); h('rocket', 'south', 40, 24, 5, 'tape')
    # hall balcony
    p(35, 40, U, 20); p(52, 40, U, 20); r('south', 40, 36, 52, U); h('balloons', 'south', 40, 39, 14)
    # court
    p(38, 18, G, 11); p(49, 18, G, 11); r('south', 18, 39, 49, G); h('sea', 'south', 18, 39, 4.5, 'tile')
    # history diorama
    p(85, 19, G, 11, 'stripped_dark_oak_log', 'dark_oak_planks'); p(85, 33, G, 11, 'stripped_dark_oak_log', 'dark_oak_planks'); r('west', 86, 20, 33, G); h('savannah', 'west', 86, 20, 4.5, 'black') if False else h('savannah', 'west', 86, 20, 5, 'black')
    # café
    p(77, 40, G, 10); r('south', 40, 60, 77, G); h('soup', 'south', 40, 61, 5, 'oak'); h('night_train', 'south', 40, 66, 4.75, 'black')
    # workshop, depot
    r('south', 2, 30, 44, G); h('repair', 'south', 2, 34, 4.5, 'none'); r('south', 2, 46, 64, G); h('parcel', 'south', 2, 57, 4.5, 'none')
    # mustard: x 2..27, z 40..57
    p(2, 42, U, 20); p(2, 54, U, 20); r('east', 2, 43, 54, U); h('city', 'east', 2, 43, 13.5)
    r('north', 58, 2, 28, U); h('jigsaw', 'north', 58, 4, 13.5); h('quilt', 'north', 58, 13, 14, 'oak'); h('untitled_mustard', 'north', 58, 22, 14, 'white')
    p(12, 40, U, 20); p(19, 40, U, 20); r('south', 40, 2, 12, U); h('tiles', 'south', 40, 4, 15, 'black'); r('south', 40, 20, 28, U); h('birches', 'south', 40, 21, 13.5)
    # modern: x 2..27, z 18..37
    r('south', 18, 2, 28, U); h('sneeze', 'south', 18, 4, 14, 'white'); h('argument', 'south', 18, 18, 14, 'black')
    r('east', 2, 18, 36, U); h('stairs', 'east', 2, 20, 13.5, 'none'); h('white', 'east', 2, 29, 14, 'white')
    p(12, 37, U, 20, 'white_concrete', 'white_concrete'); p(19, 37, U, 20, 'white_concrete', 'white_concrete'); r('north', 38, 2, 12, U); h('sunset_bands', 'north', 38, 4, 14, 'none'); r('north', 38, 20, 28, U); h('buttons', 'north', 38, 21, 14.5, 'white')
    b.fill(10, U, 27, 21, 20, 28, 'white_concrete')
    for x in (9, 22): b.fill(x, U, 26, x, 20, 29, 'white_concrete')
    r('north', 27, 10, 22, U); h('face', 'north', 27, 13, 13.5, 'none'); r('south', 29, 10, 22, U); h('untitled_modern', 'south', 29, 13, 14, 'white')

def doors(b):
    for x in range(72, 78): b.fill(x, G, 16, x, 8, 17, 'yellow_concrete' if x % 2 else 'black_concrete') if False else b.fill(x, G, 16, x, 7, 17, 'light_gray_concrete' if (x % 2) else 'iron_block')
    b.fill(71, G, 16, 71, 8, 17, 'polished_andesite'); b.fill(78, G, 16, 78, 8, 17, 'polished_andesite'); b.fill(71, 8, 16, 78, 8, 17, 'polished_andesite')
    b.fill(64, G, 6, 65, 7, 9, lambda x, y, z: 'light_gray_concrete' if z % 2 else 'iron_block'); b.fill(64, G, 5, 65, 8, 5, 'polished_andesite'); b.fill(64, G, 10, 65, 8, 10, 'polished_andesite'); b.fill(64, 8, 5, 65, 8, 10, 'polished_andesite')

# ---------------------------------------------------------------- dressing: everything below is meant to be copied
DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'light_gray']
FLOWERS = ['potted_poppy', 'potted_blue_orchid', 'potted_allium', 'potted_azure_bluet', 'potted_red_tulip', 'potted_orange_tulip', 'potted_white_tulip', 'potted_pink_tulip', 'potted_oxeye_daisy', 'potted_cornflower', 'potted_lily_of_the_valley', 'potted_dandelion']
GREENS = ['potted_fern', 'potted_azalea_bush', 'potted_flowering_azalea_bush', 'potted_bamboo', 'potted_cactus']
def put(b, l): # [(x, y, z, state), ...]
    for x, y, z, s in l: b.set(x, y, z, s)
def plinth(b, x, z, what, y=G, m='chiseled_quartz_block', h=1):
    b.fill(x, y, z, x, y + h - 1, z, m); b.set(x, y + h, z, what) if what else None
def bench(b, x, z, n, d, y=G, m='dark_oak'):
    """Seats in a row; d is where people look."""
    for i in range(n): b.set(x + (i if d in ('north', 'south') else 0), y, z + (i if d in ('east', 'west') else 0), stair(m, OPP[d]))
def table(b, x, z, top, y=G, leg='birch_fence', w=1, d=1):
    for i in range(w):
        for k in range(d):
            if (i in (0, w - 1)) and (k in (0, d - 1)): b.set(x + i, y, z + k, leg)
            b.set(x + i, y + 1, z + k, top)
def tub(b, x, z, y=G, leaves='azalea', pot='polished_andesite', h=2, trunk='oak_log'):
    b.set(x, y, z, pot)
    if h > 2: b.set(x, y + 1, z, trunk); [b.set(x + i, y + 2 + j, z + k, leaf(leaves)) for i in (-1, 0, 1) for k in (-1, 0, 1) for j in range(h - 1) if (abs(i) + abs(k) < 2 if j else abs(i) + abs(k) < 3)]
    else: b.fill(x, y + 1, z, x, y + h - 1, z, leaf(leaves))
def carpet(b, x0, z0, x1, z1, c, edge=None, y=G):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, y, z) not in b.b: b.set(x, y, z, (edge if edge and (x in (x0, x1) or z in (z0, z1)) else c) + '_carpet')
def lamp(b, x, y, z, n=1, soul=False):
    """Lantern on a chain from a ceiling at y + n + 1."""
    b.fill(x, y + 1, z, x, y + n, z, 'chain'); b.set(x, y, z, ('soul_' if soul else '') + 'lantern[hanging=true]')

def hall(b):
    for x in (34, 39, 48, 53): b.fill(x, G, 44, x, 11, 44, 'quartz_pillar'); b.set(x, G, 44, 'chiseled_quartz_block'); b.set(x, 11, 44, 'chiseled_quartz_block')
    # balcony rail
    for x in range(34, 54): b.set(x, U, 43, 'chiseled_quartz_block' if x in (34, 39, 44, 48, 53) else 'iron_bars'); x in (34, 39, 48, 53) and b.set(x, U + 1, 43, 'lantern')
    for z in range(44, 48):
        for x in (33, 54): b.set(x, U, z, 'iron_bars' if z < 47 else 'chiseled_quartz_block')
    for x in (33, 54): b.set(x, U + 1, 47, pick(*GREENS)); b.set(x, U, 43, 'chiseled_quartz_block')
    # desk under the whale, open at the back
    for x in range(42, 46):
        for z in range(47, 51):
            if x in (42, 45) or z in (47, 50): b.set(x, G, z, 'smooth_quartz' if (x + z) % 2 else 'quartz_bricks'); 
    b.fill(43, G, 47, 44, G, 47, None); carpet(b, 43, 48, 44, 49, 'red')
    put(b, [(42, G + 1, 50, 'lantern'), (45, G + 1, 50, 'potted_red_tulip'), (43, G + 1, 50, 'bell[attachment=floor,facing=south]'), (42, G + 1, 47, 'lectern[facing=west]'), (45, G + 1, 48, 'decorated_pot[facing=east]'), (45, G + 1, 47, 'candle[candles=3,lit=true]')])
    # runner from the portal to the court
    carpet(b, 42, 52, 45, 57, 'red', 'yellow'); carpet(b, 42, 40, 45, 45, 'red', 'yellow')
    for x in (37, 50):
        tub(b, x, 55, leaves='flowering_azalea', h=4); bench(b, x - 1, 52, 3, 'north'); b.set(x - 2, G, 52, 'potted_fern'); b.set(x + 2, G, 52, 'potted_fern')
    for x in (35, 52): tub(b, x, 46, leaves='azalea', h=4)
    for x, z in ((36, 41), (37, 41), (50, 41), (51, 41)): b.set(x, G, z, 'barrel[facing=up]'); b.set(x, G + 1, z, R.choice(FLOWERS))
    b.mesh('coat_rack', 34.5, G, 41.2); b.mesh('clock', 44, 10.6, 57.98, 180, scale=.9)
    # niches below the stairs
    for x, o in ((33, 'east'), (54, 'west')):
        for z in (50, 51): b.fill(x, G, z, x, G + 1, z, None)
        b.set(x, G, 50, 'chest[facing=%s]' % o); b.set(x, G + 1, 50, 'flower_pot')
    for x in (30, 57): b.set(x, G + 9, 40, 'decorated_pot[facing=south]'); tub(b, x, 46, U, 'azalea', h=2)
    b.mesh('whale', 43.6, 19.6, 49, -12, motion=dict(type='bob', height=.25, seconds=9)); [b.mesh('chandelier', x, 8.6, 42) for x in (37, 51)]
    b.set(47, U, 42, 'potted_bamboo') if False else None; bench(b, 41, 42, 2, 'north', U, 'birch'); bench(b, 45, 42, 2, 'north', U, 'birch')

def court(b):
    for x in (37, 50):
        for z in (27, 28): b.fill(x, G, z, x, 11, z, 'quartz_pillar')
        for z, q in ((26, 'azalea'), (29, 'azalea')): b.set(x, G, z, 'moss_block'); b.set(x, G + 1, z, q)
        b.set(x - 1, G, 27, 'moss_block'); b.set(x - 1, G + 1, 27, 'flowering_azalea'); b.set(x + 1, G, 28, 'moss_block'); b.set(x + 1, G + 1, 28, 'flowering_azalea')
    # heroes on their steps
    for cx, n, yaw in ((35, 'head', -28), (52, 'hand', 20)):
        r = 2 if n == 'head' else 1
        for x in range(cx - r - 1, cx + r + 2):
            for z in range(33 - r - 1, 33 + r + 2):
                e = max(abs(x - cx), abs(z - 33))
                if e <= r: b.set(x, G, z, 'polished_andesite')
                elif abs(x - cx) != abs(z - 33): b.set(x, G, z, stair('polished_andesite', 'east' if x == cx - r - 1 else 'west' if x == cx + r + 1 else 'south' if z == 33 - r - 1 else 'north'))
                else: b.set(x, G, z, 'polished_andesite_slab')
        b.mesh(n, cx + .5, G + 1, 33.5, 180, scale=1. if n == 'head' else 1.15)
    # smaller works: everyday things taken seriously
    works = ['anvil[facing=east]', 'bell[attachment=floor,facing=south]', 'carved_pumpkin[facing=south]', 'waxed_copper_bulb[lit=true]', 'grindstone[face=floor,facing=south]', 'amethyst_cluster[facing=up]', 'brewing_stand', 'waxed_oxidized_copper_grate']
    for i, w in enumerate(works): x = 33 + i % 4 * 7; z = 22 if i < 4 else 24; plinth(b, x + (0 if i < 4 else 2), z, w, m=('chiseled_quartz_block', 'quartz_pillar')[i % 2])
    # block sculptures
    for i, m in enumerate(('waxed_copper_block', 'waxed_exposed_copper', 'waxed_weathered_copper', 'waxed_oxidized_copper')): b.set(31, G + i, 35 - i, m); b.set(31, G + 3 - i + 0, 32 - i, m)
    for y, m in enumerate(('red_concrete', 'white_concrete', 'blue_concrete', 'yellow_concrete')): b.set(56, G + y, 34, m)
    b.set(56, G, 33, 'yellow_concrete'); b.set(56, G, 35, 'white_concrete'); b.set(55, G, 35, 'blue_concrete')
    for x, z, m in ((41, 34, 'red_glazed_terracotta'), (46, 34, 'blue_glazed_terracotta'), (41, 36, 'yellow_glazed_terracotta'), (46, 36, 'green_glazed_terracotta')): b.set(x, G, z, m); b.set(x, G + 1, z, 'quartz_slab')
    for x in (31, 56): tub(b, x, 19, leaves='oak', h=4, pot='terracotta'); 
    bench(b, 40, 30, 3, 'south', m='birch'); bench(b, 45, 30, 3, 'south', m='birch'); bench(b, 41, 23, 2, 'north', m='birch'); bench(b, 45, 23, 2, 'north', m='birch')
    for x, z in ((39, 22), (48, 22), (31, 24), (56, 24), (31, 30), (56, 30), (39, 36), (48, 36)): b.set(x, G, z, 'polished_andesite'); b.set(x, G + 1, z, 'lantern')
    for x in (39, 48): b.set(x, G, 37, 'decorated_pot[facing=north]'); b.set(x - 1 if x < 44 else x + 1, G, 37, 'moss_block'); b.set(x - 1 if x < 44 else x + 1, G + 1, 37, 'fern')
    # upper walls: pilasters, tapestries, niches with pots
    for z, o in ((18, 1), (37, -1)):
        for x in (33, 40, 47, 54): b.fill(x, 13, z, x, 20, z, 'quartz_pillar'); b.set(x, 12, z, 'chiseled_quartz_block'); b.set(x, 20, z, 'chiseled_quartz_block')
        for i, x in enumerate((37, 51)): b.mesh('tapestry_' + ('teal', 'red')[(i + (z > 20)) % 2], x, 19.7, 18.12 if z == 18 else 37.88, 0 if z == 18 else 180)
        for x in (43, 44) if o > 0 else (): b.fill(x, 14, z - o, x, 17, z - o, None); b.set(x, 13, z - o, 'chiseled_quartz_block'); b.set(x, 14, z - o, 'decorated_pot[facing=%s]' % ('south' if o > 0 else 'north') if x == 43 else pick(*GREENS)); b.set(x, 18, z - o, stair('quartz', 'north' if o > 0 else 'south', True))
    # ivy down the walls, bridge rails
    for x in range(30, 58):
        for z in (26, 29): b.set(x, U, z, 'smooth_quartz' if x % 7 == 2 else 'iron_bars'); x % 7 == 2 and b.set(x, U + 1, z, pick(*GREENS, 'lantern', *FLOWERS))
        n = R.choice((0, 0, 1, 2, 3, 5)) if x % 9 < 6 else 0
        for y in range(20, 20 - n, -1): b.set(x, y, 37, 'vine[south=true]')
    for x in (33, 41, 46, 54): lamp(b, x, 9, 27, 2)

def teal(b):
    for x, z, d in ((12, 22, 'north'), (16, 22, 'north'), (12, 33, 'south'), (16, 33, 'south')): bench(b, x, z, 2, d); b.set(x + 1 if x > 14 and False else x, G, z + (1 if d == 'north' else -1), 'dark_oak_slab') if False else None
    for x in (11, 14, 15, 18):
        for z in (22, 33): b.set(x, G, z, R.choice(GREENS) if x in (11, 18) else 'dark_oak_slab')
    # busts and heads along the east wall
    for z, q in ((19, 'skeleton_skull[rotation=12]'), (21, 'piglin_head[rotation=11]'), (23, 'creeper_head[rotation=12]'), (31, 'zombie_head[rotation=13]'), (33, 'player_head[rotation=12]'), (35, 'wither_skeleton_skull[rotation=12]')): plinth(b, 26, z, q, m='quartz_pillar')
    for z in (20, 22, 32, 34): b.set(27, G, z, 'decorated_pot[facing=west]')
    b.mesh('bust', 6.5, G + 1, 27.9, -90); b.set(6, G, 27, 'chiseled_quartz_block'); b.set(23, G, 27, 'chiseled_quartz_block'); b.mesh('bust', 23.5, G + 1, 27.5, 90); b.set(23, G, 28, 'potted_fern'); b.set(6, G, 28, 'potted_fern')
    carpet(b, 5, 23, 24, 24, 'yellow', None); carpet(b, 5, 31, 24, 32, 'yellow', None)
    for v, z, y in (('sunset', 19, 7), ('courbet', 21, 7), ('sea', 23, 7), ('creebet', 31, 7), ('pool', 33, 7), ('plant', 35, 7)): b.painting(v, 27, y, z, 'west')
    b.set(5, G, 36, 'barrel[facing=up]'); b.set(26, G, 36, 'barrel[facing=up]'); b.set(26, G + 1, 36, 'potted_white_tulip')
    [b.mesh('chandelier', x, 8.6, z) for x in (8.5, 20.5) for z in (24, 32.5)]

def oxblood(b):
    # the still life in the flesh: a banquet nobody may touch
    table(b, 7, 8, 'dark_oak_slab[type=top]', leg='dark_oak_fence', w=14, d=2)
    things = ['melon', 'cake', 'lantern', 'pumpkin', 'decorated_pot[facing=south]', 'white_candle[candles=4,lit=true]', 'potted_red_tulip', 'melon', 'carved_pumpkin[facing=south]', 'cake', 'flower_pot', 'lantern', 'decorated_pot[facing=north]', 'red_candle[candles=3,lit=true]', 'pumpkin', 'candle_cake[lit=true]', 'potted_allium', 'melon', 'turtle_egg[eggs=3]', 'hay_block']
    for x in range(7, 21):
        for z in (8, 9):
            if (x * 5 + z * 3) % 7 < 5: b.set(x, G + 2, z, things[(x * 7 + z * 11) % len(things)])
    for x in (8, 11, 14, 17): b.set(x, G, 10, stair('dark_oak', 'south')) if False else b.set(x, G, 10, stair('dark_oak', 'south')); b.set(x + 1, G, 7, stair('dark_oak', 'north'))
    # pantry corner
    put(b, [(26, G, 4, 'barrel[facing=up]'), (27, G, 4, 'barrel[facing=west]'), (27, G + 1, 4, 'barrel[facing=up]'), (27, G, 5, 'hay_block'), (26, G + 1, 4, 'melon'), (27, G, 12, 'composter[level=7]'), (27, G, 13, 'barrel[facing=up]'), (27, G, 14, 'barrel[facing=up]'), (27, G + 1, 14, 'pumpkin'), (27, G + 1, 13, 'potted_brown_mushroom'), (26, G, 13, 'pumpkin'), (27, G, 6, 'melon')])
    for x, w in ((23, 'melon'), (25, 'cake')): plinth(b, x - 1, 12, w, m='quartz_pillar')
    for x in (5, 22): b.set(x, G, 8, 'polished_blackstone'); b.set(x, G + 1, 8, 'lantern'); b.set(x, G, 9, 'potted_red_mushroom' if x == 5 else 'potted_brown_mushroom')
    carpet(b, 5, 6, 22, 11, 'red', 'orange')
    [b.mesh('chandelier', x, 7.7, 9) for x in (9, 18)]
    for v, z in (('aztec', 3), ('bomb', 5), ('wasteland', 12)): b.painting(v, 27, 7, z, 'west')

def masters(b):
    # cloakroom: lockers and coats; play corner: a heap of building blocks
    for x in range(12, 21): 
        for y in range(3): b.set(x, G + y, 45, 'barrel[facing=north]' if (x + y) % 3 else pick('red', 'yellow', 'light_blue', 'lime') + '_wool')
    for x in range(12, 21): x % 2 and b.set(x, G + 3, 45, pick('chest[facing=north]', 'potted_cactus', 'lantern', 'white_wool'))
    b.mesh('coat_rack', 13.6, G, 43.6, 15); b.mesh('coat_rack', 18.4, G, 43.7, 70)
    b.set(4, G, 44, 'red_concrete')
    for x, z, h, c in ((3, 44, 3, 'yblr'), (4, 45, 2, 'lo'), (3, 43, 1, 'w'), (5, 44, 1, 'b'), (2, 42, 2, 'ry'), (5, 45, 1, 'y'), (2, 44, 2, 'gb'), (6, 45, 1, 'r'), (3, 41, 1, 'g'), (26, 45, 2, 'yr'), (27, 45, 1, 'b')):
        for i in range(h): b.set(x, G + i, z, dict(y='yellow_concrete', b='blue_concrete', l='light_blue_concrete', r='red_concrete', o='orange_concrete', w='white_concrete', g='lime_concrete')[c[i % len(c)]])
    table(b, 14, 42, 'birch_slab[type=top]', leg='birch_fence', w=2) if False else None
    put(b, [(21, G, 43, 'birch_slab'), (22, G, 43, 'birch_slab'), (21, G + 0, 42, stair('birch', 'north')), (26, G, 44, 'lectern[facing=north]'), (25, G, 45, 'potted_dandelion')])
    for x in (5, 14, 23): lamp(b, x, 9, 43, 1)
    carpet(b, 6, 42, 9, 44, 'light_blue', 'white')

def shop(b):
    shelf = lambda s: lambda i, y: s[(i * 3 + y * 5) % len(s)]
    rows = {5: ['bookshelf', 'bookshelf', 'chiseled_bookshelf[facing=east,slot_0_occupied=true,slot_1_occupied=true,slot_4_occupied=true]', 'bookshelf'], 9: ['decorated_pot[facing=east]', 'barrel[facing=east]', 'decorated_pot[facing=west]'], 18: ['blue_glazed_terracotta', 'yellow_glazed_terracotta', 'lime_glazed_terracotta', 'magenta_glazed_terracotta', 'orange_glazed_terracotta'], 22: ['white_wool', 'red_wool', 'light_blue_wool', 'yellow_wool', 'pink_wool']}
    tops = {5: ['potted_fern', 'candle[candles=2,lit=true]', 'lantern', 'flower_pot'], 9: FLOWERS, 18: ['decorated_pot[facing=west]', 'lantern', 'potted_cactus'], 22: ['white_carpet', 'potted_pink_tulip', 'yellow_candle[candles=3]', 'red_carpet']}
    for x, s in rows.items():
        for i, z in enumerate(range(50, 55)):
            b.set(x, G, z, 'barrel[facing=up]' if x == 9 else s[(i * 3) % len(s)]); b.set(x, G + 1, z, s[(i * 3 + 2) % len(s)])
            if R.random() < .75: b.set(x, G + 2, z, R.choice(tops[x]))
    # wall shelves
    for z in range(48, 58):
        if z not in (48, 57): b.set(2, G, z, 'bookshelf' if z % 3 else 'barrel[facing=east]'); z % 2 and b.set(2, G + 1, z, pick('lantern', 'potted_bamboo', 'candle[candles=4]', 'cake', 'flower_pot'))
    for x in (17, 18, 19, 20, 25, 26): b.set(x, G, 48, 'birch_slab[type=top]') if x < 21 else None
    for i, x in enumerate(range(13, 21)): b.set(x, G, 48, pick('chest[facing=south]', 'barrel[facing=south]')); b.set(x, G + 1, 48, pick(*FLOWERS, 'lantern', 'cake', 'bell[attachment=floor,facing=south]'))
    for x in rows:
        for z in (50, 52, 54): b.set(x, G + 2, z, rows[x][(z + x) % len(rows[x])]); b.set(x, G + 3, z, R.choice(tops[x]))
    for x in (6, 7): b.set(x, G, 48, 'bookshelf' if x % 2 else 'decorated_pot[facing=south]'); b.set(x, G + 1, 48, pick('candle[candles=2]', 'cake', 'potted_cactus', 'lantern', 'decorated_pot[facing=south]'))
    for i, (x, z, q) in enumerate(((16, 50, 'pumpkin'), (15, 50, 'melon'), (16, 51, 'hay_block'), (14, 53, 'white_wool'), (14, 52, 'light_blue_wool'), (7, 56, 'barrel[facing=up]'), (20, 57, 'chest[facing=north]'), (21, 57, 'barrel[facing=north]'), (22, 57, 'barrel[facing=up]'), (24, 57, 'red_glazed_terracotta'), (25, 57, 'green_glazed_terracotta'), (6, 57, 'potted_bamboo'), (5, 56, 'loom[facing=north]'))): b.set(x, G, z, q)
    put(b, [(7, G + 1, 56, 'potted_poppy'), (21, G + 1, 57, 'lantern'), (5, G + 1, 56, 'candle[candles=3,lit=true]'), (24, G + 1, 57, 'cyan_glazed_terracotta'), (22, G + 1, 57, 'decorated_pot[facing=north]')])
    # till
    b.fill(26, G, 50, 26, G, 54, 'birch_planks'); put(b, [(26, G + 1, 50, 'lantern'), (26, G + 1, 52, 'bell[attachment=floor,facing=east]'), (26, G + 1, 54, 'cake'), (27, G, 57, 'chest[facing=west]'), (27, G, 56, 'chest[facing=west]'), (27, G + 1, 56, 'potted_fern'), (26, G + 1, 53, 'lectern[facing=west]')])
    b.mesh('postcards', 13.0, G, 51.5); b.mesh('postcards', 15.4, G, 54.2, 25); b.mesh('globe', 25, G, 47.0) if False else None
    for v, z in (('kebab', 49), ('alban', 51), ('bust', 53), ('match', 55)): b.painting(v, 27, 8, z, 'west')
    for x in (7, 14, 20, 24):
        for z in (50, 55): lamp(b, x, 9, z, 1)
    carpet(b, 12, 55, 15, 57, 'brown')

def cafe(b):
    # bar on the west side
    for z in range(47, 57): b.set(63, G, z, 'dark_prismarine' if z % 3 else 'smooth_quartz')
    for z, q in ((47, 'potted_red_tulip'), (48, 'cake'), (50, 'candle_cake[lit=true]'), (51, 'lantern'), (53, 'cake'), (54, 'flower_pot'), (56, 'decorated_pot[facing=east]')): b.set(63, G + 1, z, q)
    for z, q in zip(range(47, 57), ('smoker[facing=east,lit=true]', 'furnace[facing=east]', 'barrel[facing=east]', 'water_cauldron[level=3]', 'smooth_quartz', 'blast_furnace[facing=east]', 'barrel[facing=up]', 'barrel[facing=east]', 'smoker[facing=east]', 'chest[facing=east]')): b.set(60, G, z, q)
    for z in range(47, 57): b.set(60, G + 2, z, 'birch_slab[type=top]'); z % 2 and b.set(60, G + 3, z, pick('flower_pot', 'decorated_pot[facing=east]', 'candle[candles=3]', 'potted_fern', 'lantern'))
    put(b, [(60, G + 1, 49, 'brewing_stand'), (60, G + 1, 53, 'melon'), (60, G + 1, 55, 'lantern')])
    # tables
    for i, (x, z) in enumerate(((70, 44), (75, 45), (71, 49), (76, 50), (81, 46), (82, 51), (70, 54), (76, 55), (81, 55))):
        b.set(x, G, z, 'dark_oak_fence'); b.set(x, G + 1, z, pick('red', 'white', 'yellow', 'cyan') + '_carpet'); 
        if i % 3 == 0: b.set(x + 1, G, z, 'dark_oak_fence'); b.set(x + 1, G + 1, z, 'white_carpet')
        w = 1 if i % 3 == 0 else 0; b.set(x - 1, G, z, stair('birch', 'west')); b.set(x + 1 + w, G, z, stair('birch', 'east'))
        if i % 2: b.set(x, G, z - 1, stair('birch', 'north')); 
        else: b.set(x, G, z + 1, stair('birch', 'south')) if (x, G, z + 1) not in b.b else None
        b.mesh('pendant_teal' if i % 2 else 'pendant_red', x + .5, 8.4, z + .5)
    for z in (41, 45, 49, 53, 57): b.set(85, G, z, 'moss_block'); b.set(85, G + 1, z, pick('azalea', 'flowering_azalea', 'fern'))
    for x in (75, 79, 80): b.set(x, G, 57, 'barrel[facing=up]'); b.set(x, G + 1, 57, R.choice(FLOWERS))
    for x, z in ((66, 46), (73, 47), (79, 49), (73, 53), (84, 48), (66, 54), (79, 43), (84, 55)): lamp(b, x, 9, z, 1)
    tub(b, 61, 44, leaves='azalea', h=3) if False else None

def history(b):
    # the beast on its island
    for x in range(65, 80):
        for z in range(23, 30):
            e = x in (65, 79) or z in (23, 29); c = x in (65, 79) and z in (23, 29)
            if not c: b.set(x, G, z, 'dark_oak_slab' if e else pick('moss_block', 'podzol', 'moss_block', 'coarse_dirt', 'gravel'))
    for _ in range(34):
        x, z = R.randint(66, 78), R.randint(24, 28); b.get(x, G + 1, z)[0] == 'minecraft:air' and b.set(x, G + 1, z, pick('fern', 'short_grass', 'fern', 'bone_block[axis=x]' if x in (67, 77) else 'fern', 'brown_mushroom', 'skeleton_skull[rotation=%d]' % R.randint(0, 15) if x == 70 else 'short_grass'))
    b.mesh('skeleton', 72.2, G + 1, 26.5, 0); b.mesh('moose', 74.9, 14.2, 18.02, 0, scale=1.3)
    # mineral and shell collection on the north wall
    col = ['diamond_ore', 'amethyst_block', 'gold_ore', 'tube_coral_block', 'redstone_ore', 'brain_coral_block', 'emerald_ore', 'fire_coral_block', 'copper_ore', 'bone_block[axis=y]', 'lapis_ore', 'horn_coral_block']
    for i, x in enumerate(range(60, 71)):
        b.set(x, G, 18, 'dark_oak_planks'); b.set(x, G + 1, 18, col[i % 12]) if i % 4 != 3 else b.set(x, G + 1, 18, 'lantern')
        if i % 3 == 0: b.set(x, G + 2, 18, 'dark_oak_slab[type=top]') if False else None
    for i, (x, q) in enumerate(((79, 'sponge'), (80, 'turtle_egg[eggs=4]'), (81, 'sniffer_egg'), (82, 'dried_kelp_block'), (83, 'honeycomb_block'), (84, 'bee_nest[facing=south]'))): b.set(x, G, 18, 'dark_oak_planks'); b.set(x, G + 1, 18, q)
    # diorama in front of the painted savannah
    for z in range(20, 33):
        for x in (84, 85): b.set(x, 3, z, pick('coarse_dirt', 'red_sand', 'packed_mud', 'grass_block'))
        if z % 3 == 0: b.set(84, G, z, pick('dead_bush', 'short_grass'))
    b.set(85, G, 32, 'acacia_log'); b.set(85, G + 1, 32, leaf('acacia')); b.set(84, G, 32, 'hay_block')
    # cave under the balcony: two ways in, a crawl through the back
    st = lambda x, y, z: pick('stone', 'stone', 'andesite', 'cobblestone', 'coal_ore', 'iron_ore', 'tuff')
    b.fill(60, G, 34, 66, 7, 37, st); b.fill(61, G, 34, 63, 6, 36, None); b.fill(61, G, 37, 66, G, 37, None); b.fill(64, G, 35, 66, G, 35, None); b.fill(66, G, 35, 66, G, 37, None)
    for x in range(60, 67):
        for z in range(34, 38):
            if R.random() < .45 or (x == 66 and z == 34): b.set(x, 7, z, pick(None, 'moss_carpet', 'stone_slab', 'cobblestone_slab', None))
        if x in (60, 62, 65): b.set(x, 6 if x != 62 else 7, 33, 'glow_lichen[south=true]')
    for z in (34, 36): b.set(67, 5, z, 'glow_lichen[west=true]')
    b.set(65, G, 33, 'mossy_cobblestone'); b.set(66, G, 33, 'cobblestone_slab'); b.set(67, G, 34, 'mossy_cobblestone_slab'); b.set(64, G, 33, 'brown_mushroom')
    put(b, [(61, 6, 36, 'pointed_dripstone[vertical_direction=down]'), (63, 6, 35, 'lantern[hanging=true]'), (61, G, 36, 'amethyst_cluster[facing=up]'), (63, G, 36, 'red_mushroom'), (61, G, 34, 'brown_mushroom')])
    # under the stair
    for x in range(69, 72): b.fill(x, G, 34, x, G + (1 if x == 71 else 2), 37, None)
    put(b, [(69, G, 37, 'chest[facing=north]'), (70, G, 37, 'barrel[facing=up]'), (71, G, 37, 'bone_block'), (69, G, 36, 'bone_block[axis=x]'), (69, G + 2, 35, 'lantern[hanging=true]')])
    for x in (82, 84): b.set(x, G, 36, 'dark_oak_planks'); b.set(x, G + 1, 36, pick('decorated_pot[facing=north]', 'potted_bamboo'))
    b.set(83, G, 36, 'dark_oak_planks'); b.set(83, G + 1, 36, 'lantern'); b.set(76, G, 32, 'polished_andesite') if False else None
    for x, z in ((62, 20), (62, 32), (81, 21), (81, 31), (70, 32)): b.set(x, G, z, 'dark_oak_log'); b.set(x, G + 1, z, 'lantern')
    # balcony
    for z in range(18, 34): b.set(63, U, z, 'dark_oak_fence')
    for x in range(64, 68): b.set(x, U, 33 + 1, 'dark_oak_fence') if x < 67 else None
    for z in (18, 21, 24, 32): b.set(60, U, z, 'bookshelf'); b.set(60, U + 1, z, 'bookshelf'); b.set(60, U + 2, z, pick('skeleton_skull[rotation=4]', 'decorated_pot[facing=east]', 'lantern', 'potted_fern'))
    for z in (19, 20, 22, 23): b.set(60, U, z, 'chiseled_bookshelf[facing=east,slot_0_occupied=true,slot_3_occupied=true,slot_5_occupied=true]')
    b.mesh('globe', 61.6, U, 34.2) if False else b.mesh('globe', 60.9, U, 36.9); lamp(b, 61, 17, 22, 3); lamp(b, 61, 17, 33, 3); lamp(b, 66, 17, 36, 3)
    N = lambda t, x, y, z, yaw, **n: b.npcs.append(dict(type='minecraft:' + t, pos=[x + .5, y, z + .5], yaw=yaw, behavior='still', nbt=n))
    N('sheep', 82, G, 22, 90); N('goat', 67, G, 21, 160); N('turtle', 82, G, 34, 120); N('polar_bear', 62, G, 24, -60) if False else None; N('fox', 64, G, 31, 30); N('cow', 70, G, 31, 20)

def workshop(b):
    for i, c in enumerate(('red', 'orange', 'yellow', 'lime', 'light_blue', 'blue', 'purple', 'magenta', 'white')): b.set(30, G + i % 3, 5 + i // 3 * 1 + 0, c + '_concrete_powder') if False else None
    for i in range(9): c = ['red', 'orange', 'yellow', 'lime', 'cyan', 'light_blue', 'blue', 'purple', 'magenta'][i]; b.set(43, G, 2 + i if i < 8 else 14, c + '_concrete_powder'); i % 2 and b.set(43, G + 1, 2 + i, c + '_concrete')
    for x0, z0 in ((33, 7), (37, 11)): table(b, x0, z0, 'spruce_slab[type=top]', leg='spruce_fence', w=4, d=2)
    put(b, [(33, G + 2, 7, 'lantern'), (34, G + 2, 8, 'red_candle[candles=3]'), (35, G + 2, 7, 'flower_pot'), (36, G + 2, 8, 'decorated_pot[facing=north]'), (37, G + 2, 11, 'white_wool'), (39, G + 2, 12, 'cyan_candle[candles=4]'), (40, G + 2, 11, 'lantern'), (38, G + 2, 12, 'yellow_glazed_terracotta'), (31, G, 13, 'loom[facing=east]'), (30, G, 13, 'loom[facing=east]'), (30, G, 12, 'cartography_table'), (30, G + 1, 12, 'potted_blue_orchid'), (30, G, 14, 'water_cauldron[level=2]'), (30, G, 15, 'water_cauldron[level=3]'), (31, G, 15, 'smithing_table'), (39, G, 15, 'fletching_table'), (40, G, 15, 'barrel[facing=up]'), (41, G, 15, 'barrel[facing=north]'), (41, G + 1, 15, 'barrel[facing=up]'), (40, G + 1, 15, 'white_concrete'), (42, G, 15, 'white_concrete'), (43, G, 15, 'stonecutter[facing=north]')])
    for i, x in enumerate(range(35, 40)): b.set(x, G, 4, pick('white_concrete_powder', 'barrel[facing=up]', 'white_wool')) if False else None
    for i, x in enumerate((31, 32, 33)): b.set(x, G, 9, ('red', 'yellow', 'blue')[i] + '_concrete'); i != 1 and b.set(x, G + 1, 9, ('red', 'yellow', 'blue')[i] + '_candle[candles=4]')
    for x in (39, 40, 41): b.set(x, G + 2, 15, 'spruce_slab[type=top]') if (x, G + 2, 15) not in b.b else None; b.set(x, G + 3, 15, pick('flower_pot', 'candle[candles=3]', 'decorated_pot[facing=north]', 'lantern'))
    for z in (12, 13, 14): b.set(33, G, z, 'white_wool' if z % 2 else 'light_gray_wool'); b.set(34, G, z, 'white_concrete') if z == 14 else None
    b.set(33, G + 1, 13, 'white_wool'); b.set(36, G, 15, 'cauldron'); b.set(35, G, 15, 'water_cauldron[level=1]') if False else None
    b.mesh('magnifier', 34.6, G + 2, 7.5); b.mesh('magnifier', 38.5, G + 2, 11.6, 180); b.mesh('easel', 41.2, G, 6.2, 60); b.mesh('easel', 32.3, G, 10.4, -70)
    for x in (31, 32): b.fill(x, G, 4 - 2 + 0, x, G + 2, 2, 'scaffolding[distance=0]'); 
    for x, z, c in ((36, 5, 'red'), (37, 6, 'yellow'), (39, 8, 'light_blue'), (35, 10, 'white'), (40, 7, 'magenta'), (32, 5, 'orange'), (41, 9, 'lime'), (36, 13, 'cyan'), (34, 6, 'cyan'), (38, 10, 'red'), (39, 13, 'yellow'), (42, 13, 'white')): (x, G, z) not in b.b and b.set(x, G, z, c + '_carpet')
    for x, z in ((33, 5), (39, 5), (33, 12), (40, 9)): lamp(b, x, 8, z, 2)

def depot(b):
    crates = ['oak_planks', 'spruce_planks', 'birch_planks', 'barrel[facing=up]', 'barrel[facing=south]', 'oak_planks', 'chest[facing=south]', 'jungle_planks']
    for z0, xs in ((4, range(48, 62)), (12, range(47, 60))): 
        for x in xs:
            if x in (52, 57) and z0 == 4 or x in (50, 51, 52, 53, 56) and z0 == 12: continue
            for dz in (0, 1):
                h = R.choice((1, 2, 2, 3, 3)); 
                for y in range(h): q = R.choice(crates); b.set(x, G + y, z0 + dz, q if y == h - 1 or 'chest' not in q else 'oak_planks')
                if h < 3 and R.random() < .3: b.set(x, G + h, z0 + dz, pick('lantern', 'potted_fern', 'white_wool', 'decorated_pot[facing=south]', 'hay_block'))
    for x, z, y, q in ((50, 11, 0, 'red_wool'), (51, 11, 0, 'orange_wool'), (50, 12, 0, 'light_blue_wool'), (50, 12, 1, 'yellow_wool'), (59, 11, 0, 'magenta_glazed_terracotta'), (60, 11, 0, 'cyan_glazed_terracotta'), (60, 11, 1, 'yellow_glazed_terracotta'), (52, 4, 0, 'barrel[facing=up,open=true]'), (57, 4, 0, 'barrel[facing=up,open=true]'), (57, 4, 1, 'red_carpet'), (52, 6, 0, 'hay_block'), (58, 7, 0, 'carved_pumpkin[facing=south]'), (48, 14, 0, 'red_concrete'), (48, 15, 0, 'yellow_concrete'), (47, 15, 0, 'blue_concrete')): b.set(x, G + y, z, q)
    for x, z in ((53, 14), (57, 6)): # a crate of trapdoors, stuffed
        b.set(x, G, z, 'hay_block')
        for dx, dz, f in ((1, 0, 'east'), (-1, 0, 'west'), (0, 1, 'south'), (0, -1, 'north')): (x + dx, G, z + dz) not in b.b and b.set(x + dx, G, z + dz, 'spruce_trapdoor[facing=%s,open=true]' % f)
    b.mesh('frame_stack', 48.2, G, 7.3, 0); b.mesh('frame_stack', 60.5, G, 14.6, 180) if False else None; b.mesh('open_crate', 52.4, G, 8.0, 90) if False else b.mesh('open_crate', 55.5, G, 14.6, 180); b.mesh('open_crate', 60.6, G, 7.6, 25 * 0); b.mesh('wrapped', 47.6, G, 10.6, 0); b.mesh('wrapped', 62.4, G, 10.6, 90)
    # crawl under the rack
    b.fill(48, G, 5, 51, G, 5, None); b.fill(48, G + 1, 5, 51, G + 1, 5, 'spruce_slab[type=bottom]'); b.fill(53, G, 5, 56, G, 5, None); b.fill(53, G + 1, 5, 56, G + 1, 5, 'spruce_slab[type=bottom]')
    # wrapped statues, bales, pallets
    for x, z, h in ((61, 12, 3), (62, 13, 2), (62, 4, 3)): b.fill(x, G, z, x, G + h - 1, z, 'white_wool')
    put(b, [(63, G, 12, 'light_gray_wool'), (62, G, 12, 'white_wool'), (63, G, 4, 'white_wool'), (55, G, 9, 'spruce_slab'), (56, G, 9, 'spruce_slab'), (55, G, 8, 'spruce_slab') if False else (57, G, 9, 'hay_block'), (54, G, 9, 'oak_planks'), (54, G + 1, 9, 'barrel[facing=up]'), (61, G, 14, 'anvil'), (63, G, 14, 'chest[facing=west]'), (63, G, 15, 'barrel[facing=up]'), (46, G, 14, 'lectern[facing=east]'), (46, G, 15, 'cobweb'), (46, G, 4, 'barrel[facing=east]'), (46, G, 5, 'barrel[facing=up]'), (46, G + 1, 5, 'lantern'), (46, G, 6, 'oak_planks')])
    for x in (49, 55, 61):
        for z in (8,): lamp(b, x, 8, z, 2)
    for x in (48, 58): lamp(b, x, 9, 14 if x == 48 else 15, 1)

def dock(b):
    b.mesh('van', 82, G, 8.2, 0)
    b.fill(86, G, 5, 86, 7, 11, lambda x, y, z: 'light_gray_concrete' if z % 2 else 'iron_block')
    for x, z, h in ((66, 2, 3), (67, 2, 2), (66, 3, 2), (68, 2, 1), (66, 15, 2), (67, 15, 1), (69, 3, 1), (77, 2, 2), (78, 2, 3), (79, 2, 1), (78, 3, 1)):
        for y in range(h): b.set(x, G + y, z, pick('oak_planks', 'barrel[facing=up]', 'spruce_planks', 'birch_planks'))
    put(b, [(70, G, 15, 'chest[facing=north]'), (66, G + 1, 14, 'lantern') if False else (66, G + 2, 15, 'lantern'), (84, G, 15, 'barrel[facing=up]'), (85, G, 15, 'barrel[facing=up]'), (85, G + 1, 15, 'cake'), (72, G, 3, 'white_wool'), (72, G + 1, 3, 'white_wool'), (74, G, 2, stair('spruce', 'north')), (75, G, 2, stair('spruce', 'north')), (76, G, 2, 'crafting_table')])
    for x in (69, 74, 79, 84):
        for z in (5, 11): x < 80 and lamp(b, x, 8, z, 2) or b.set(x, 11, z, 'sea_lantern') if x > 80 else lamp(b, x, 8, z, 2)
    for x in range(68, 86, 3):
        for z in (3, 8, 13): (x, 9, z) not in b.b and b.set(x, 9, z, 'light[level=13]')
    for x in range(70, 80, 3): b.set(x, 11, 8, 'sea_lantern'); b.set(x + 1, 11, 8, 'sea_lantern')
    b.mesh('clock', 75, 8.2, 2.02, 0, scale=.8) if False else None

def mustard(b):
    # round sofa with a tree, rug, pattern samples on low plinths
    for x in range(12, 18):
        for z in range(47, 53):
            d = max(abs(x - 14.5), abs(z - 49.5))
            if d == 2.5 and abs(abs(x - 14.5) - abs(z - 49.5)) > 0: b.set(x, U, z, stair('jungle', 'east' if x == 12 else 'west' if x == 17 else 'south' if z == 47 else 'north'))
            elif d == 1.5: b.set(x, U, z, 'yellow_wool' if (x + z) % 2 else 'orange_wool')
            elif d == .5: b.set(x, U, z, 'moss_block'); b.fill(x, U + 1, z, x, U + 2, z, leaf('flowering_azalea' if (x + z) % 2 else 'azalea'))
    carpet(b, 10, 45, 19, 54, 'orange', 'red', U)
    gl = ['yellow', 'orange', 'red', 'blue', 'cyan', 'purple', 'green', 'white']
    for i, (x, z) in enumerate(((7, 45), (7, 48), (7, 51), (7, 54), (22, 46), (22, 49), (22, 52), (22, 55))): plinth(b, x, z, gl[i] + '_glazed_terracotta', U, 'smooth_sandstone' if i % 2 else 'chiseled_sandstone')
    for z, q in ((46, 'potted_oxeye_daisy'), (49, 'lantern'), (52, 'potted_dandelion'), (55, 'lantern')): b.set(27, U, z, 'barrel[facing=up]'); b.set(27, U + 1, z, q)
    for z in (47, 48, 50, 51, 53, 54): b.set(27, U, z, 'loom[facing=west]' if z % 2 else 'bee_nest[facing=west,honey_level=5]')
    for v, z, y in (('fighters', 48, 17), ('graham', 51, 17), ('wanderer', 53, 17), ('skeleton', 55, 17)): b.painting(v, 27, y, z, 'west') if v != 'skeleton' else None
    for x in (6, 23): lamp(b, x, 18, 44 if x > 9 else 56 - 1, 2); lamp(b, x, 18, 53 if x > 9 else 46, 2)
    [b.mesh('chandelier', x, 17.7, 50) for x in (8.5, 20.5)]

def modern(b):
    art = [(6, 23, 'furnace[facing=north]'), (9, 23, 'melon'), (12, 23, 'crafting_table'), (15, 23, 'sponge'), (18, 23, 'jukebox'), (21, 23, 'dirt'), (24, 23, 'cake'), (6, 32, 'target'), (9, 32, 'cobblestone'), (24, 32, 'beehive[facing=west]'), (21, 32, 'note_block'), (24, 26, 'dispenser[facing=west]'), (6, 27, 'pumpkin')]
    for x, z, q in art: plinth(b, x, z, q, U, 'white_concrete')
    # "Nine Chairs, None for You"
    for i in range(3):
        for k in range(3): b.set(12 + i * 3, U, 32 + k * 1, stair('birch', 'north')) if k != 1 else None
    # "Untidy, on Loan": a heap of cubes in the corner
    for x, y, z, c in ((26, 0, 35, 'red'), (27, 0, 35, 'yellow'), (27, 0, 34, 'blue'), (27, 1, 35, 'white'), (26, 0, 34, 'white'), (27, 0, 33, 'black'), (25, 0, 35, 'light_blue'), (27, 1, 34, 'orange')): b.set(x, U + y, z, c + '_concrete')
    # "Forty Candles, Thirty-Nine Paid For", "Pots (Empty, Like Us)", "Bale, Bale, Bale"
    for x in range(24, 28):
        for z in (26, 27, 28, 29):
            if x > 25 and z in (27, 28): b.set(x, U, z, None)
    for i in range(5): plinth(b, 11 + i * 2, 24, None, U, 'smooth_quartz_slab'); b.set(11 + i * 2, U, 24, 'white_candle[candles=%d,lit=true]' % (1 + i % 4))
    for i in range(6): b.set(10 + i * 2, U, 35, 'flower_pot' if i % 3 != 1 else 'potted_dead_bush')
    for x, y, z in ((5, 0, 33), (5, 0, 32), (5, 1, 33)): b.set(x, U + y, z, 'hay_block[axis=x]')
    for i, x in enumerate((10, 13, 17, 20)): b.set(x, U, 22, 'black_carpet'); b.set(x + 1, U, 22, 'red_carpet' if i % 2 else 'white_carpet')
    # "Ladder to Nowhere", fire bucket, cushions
    for z in (20, 21, 22): b.set(27, U, z, ['white_wool', 'red_wool', 'white_wool'][z - 20])
    put(b, [(27, U + 1, 21, 'red_wool'), (27, U, 24, 'polished_andesite'), (27, U + 1, 24, 'lantern'), (27, U, 31, 'polished_andesite'), (27, U + 1, 31, 'lantern'), (4 + 1, U, 35, 'potted_cactus')])
    for v, z in (('earth', 19), ('water', 21), ('fire', 32), ('wind', 34)): b.painting(v, 27, 17, z, 'west')
    b.mesh('mobile', 15.5, 19.4, 23.2, 0, scale=.85, motion=dict(type='spin', axis='y', degrees_per_second=9))
    for x, z in ((8, 21), (20, 21), (8, 31), (20, 31)): pass
    for x in (4, 14, 15, 25):
        for z in (27, 34): z == 34 and b.set(x, 21, z - 6, 'sea_lantern')

def terrace(b):
    F = lambda x0, y0, z0, x1, y1, z1, l: b.fill(x0, U + y0, z0, x1, U + y1, z1, leaf(l))
    # topiary: spiral cone, ball, cube on cube, a whale of box hedge
    def cone(cx, cz, l):
        for y in range(6):
            r = 2.3 - y * .4
            for x in range(cx - 3, cx + 4):
                for z in range(cz - 3, cz + 4):
                    if math.hypot(x - cx, z - cz) <= r and not (y % 2 and math.hypot(x - cx, z - cz) > r - .8): b.set(x, U + y, z, leaf(l))
    def ball(cx, cz, r, l, y0=2):
        b.fill(cx, U, cz, cx, U + y0, cz, 'oak_log')
        for x in range(cx - 3, cx + 4):
            for y in range(-3, 4):
                for z in range(cz - 3, cz + 4):
                    if math.sqrt((x - cx) ** 2 + y * y + (z - cz) ** 2) <= r: b.set(x, U + y0 + 2 + y, z, leaf(l))
    cone(65, 48, 'spruce'); ball(82, 44, 2.3, 'flowering_azalea', 1); cone(83, 51, 'spruce') if False else ball(66, 55, 2.3, 'azalea', 1)
    # leaf whale
    for x in range(70, 79):
        h = [1, 1, 2, 3, 3, 3, 3, 2, 1][x - 70]; w = [0, 0, 1, 1, 1, 1, 1, 1, 0][x - 70]
        for z in range(48 - w, 48 + w + 1): b.fill(x, U, z, x, U + h - 1, z, leaf('oak'))
    b.fill(69, U + 1, 47, 69, U + 1, 49, leaf('oak')); b.set(70, U + 1, 48, leaf('oak')); b.set(76, U + 3, 48, leaf('azalea'))
    # hedges and beds
    for x0, z0, x1, z1 in ((69, 41, 74, 41), (77, 41, 77, 44), (80, 47, 84, 47), (60, 51, 62, 51), (69, 52, 73, 52), (78, 54, 78, 57), (81, 55, 81, 57)): F(x0, 0, z0, x1, 0, z1, pick('oak', 'azalea', 'flowering_azalea'))
    for x, z in ((68, 41), (75, 41), (77, 45), (79, 47), (85, 47), (63, 51), (68, 52), (74, 52), (78, 53), (81, 54)): b.set(x, U, z, 'terracotta'); b.set(x, U + 1, z, pick('azalea', 'flowering_azalea', *FLOWERS, *FLOWERS))
    for i, (x, z) in enumerate(((71, 44), (73, 55), (82, 49 + 1), (62, 47))):
        b.set(x, U, z, 'birch_fence'); b.set(x, U + 1, z, 'white_carpet'); b.set(x - 1, U, z, stair('birch', 'west')); b.set(x + 1, U, z, stair('birch', 'east')); i < 3 and b.mesh('parasol_red' if i % 2 else 'parasol_teal', x + .5, U + 1, z + .5)
    for x in range(61, 82, 4): b.set(x, U, 57, 'barrel[facing=up]'); b.set(x, U + 1, 57, pick(*FLOWERS)); 
    for z in (42, 45, 49, 53, 56): b.set(85, U, z, pick('bee_nest[facing=west]', 'composter[level=8]', 'barrel[facing=up]', 'moss_block')); b.set(85, U + 1, z, pick(*FLOWERS, 'lantern'))
    for x, z in ((60, 40), (85, 40), (60, 57), (77, 49 + 2), (67, 43)): b.set(x, U, z, 'chiseled_sandstone'); b.set(x, U + 1, z, 'lantern')
    b.mesh('telescope', 85.3, U, 54.6, -90); b.mesh('telescope', 70.5, U, 57.3, 0)

def forecourt(b):
    b.fill(0, 3, 60, 87, 3, 69, lambda x, y, z: 'polished_granite' if x % 8 == 4 or z in (60, 63) else 'polished_andesite' if (x % 8, z) in ((0, 61), (0, 62), (0, 66)) else pick('smooth_sandstone', 'smooth_sandstone', 'cut_sandstone', 'smooth_stone') if 36 <= x <= 51 else pick('sandstone', 'smooth_sandstone', 'cut_sandstone', 'end_stone_bricks'))
    # lawns
    for x0, x1 in ((2, 10), (17, 35), (54, 62)):
        for x in range(x0, x1 + 1):
            for z in range(64, 69): b.set(x, 3, z, 'grass_block')
        for x in range(x0, x1 + 1):
            for z in (64, 68): (x - x0) % 6 != 3 and b.set(x, G, z, leaf('oak') if x % 5 else leaf('flowering_azalea'))
        for x in range(x0 + 1, x1):
            for z in (65, 66, 67): R.random() < .55 and b.set(x, G, z, pick('pink_tulip', 'white_tulip', 'red_tulip', 'oxeye_daisy', 'short_grass', 'allium', 'cornflower'))
    # fountain
    cx, cz = 26, 66
    for x in range(cx - 4, cx + 5):
        for z in range(cz - 4, cz + 4):
            d = math.hypot(x - cx, z - cz)
            if d <= 3.6 and z <= 69: b.set(x, 3, z, 'dark_prismarine'); b.set(x, G, z, 'prismarine_bricks' if d > 2.6 else 'water'); b.set(x, G + 1, z, None)
    b.fill(cx, G, cz, cx, G + 2, cz, 'prismarine_wall') if False else b.fill(cx, G, cz, cx, G + 1, cz, 'prismarine_bricks'); b.set(cx, G + 2, cz, 'sea_lantern'); b.set(cx, G + 3, cz, 'decorated_pot[facing=south]')
    # portico: columns, entablature, pediment
    for x in (37, 39.4, 48.6, 51): b.mesh('column', x, G, 61.6)
    b.fill(35, 13, 60, 52, 13, 62, 'smooth_sandstone'); b.fill(35, 14, 60, 52, 14, 62, 'cut_sandstone')
    for i in range(9):
        y = 15 + i // 2; b.fill(35 + i, y, 60, 52 - i, y, 61, 'terracotta')
        for x, f in ((35 + i, 'east'), (52 - i, 'west')): b.set(x, y, 62, 'smooth_sandstone_slab[type=%s]' % ('top' if i % 2 else 'bottom')); b.set(x, y, 61, 'smooth_sandstone_slab[type=%s]' % ('top' if i % 2 else 'bottom')) ; b.set(x, y, 60, 'smooth_sandstone_slab[type=%s]' % ('top' if i % 2 else 'bottom'))
    b.text('DO NOT TOUCH', 44, 13.95, 63.05, 0, 1.15, 'bold', '#e8b83a', '#3a2a20', depth=.25)
    b.mesh('cat', 34.2, G + 1, 62.2, 0); b.mesh('cat', 53.8, G + 1, 62.2, 180); 
    for x in (33, 34, 35, 52, 53, 54): b.set(x, G, 61, 'polished_andesite'); b.set(x, G, 62, 'polished_andesite')
    for x, n in ((31.5, 'a'), (56.5, 'b')): b.mesh('banner_' + n, x, 19.4, 60.35)
    b.mesh('vane', 44, 38, 49, 20)
    # benches, lamps, bins, a flower stall, scooters of the stone kind
    for x in (5, 9, 18, 21, 32, 57, 60, 68): bench(b, x, 63, 2, 'north', m='spruce')
    for x in (3, 16, 36, 51, 63, 70): b.set(x, G, 63, 'polished_andesite'); b.fill(x, G + 1, 63, x, G + 2, 63, 'dark_oak_fence'); b.set(x, G + 3, 63, 'lantern')
    for x, q in ((69, 'potted_red_tulip'), (70, 'potted_blue_orchid'), (71, 'potted_dandelion'), (72, 'potted_allium'), (73, 'potted_white_tulip')): b.set(x, G, 67, 'barrel[facing=up]' if x % 2 else 'oak_planks'); b.set(x, G + 1, 67, q); b.set(x, G, 68, 'composter[level=%d]' % (x % 7))
    b.fill(69, G + 1, 68, 69, G + 2, 68, 'oak_fence'); b.fill(73, G + 1, 68, 73, G + 2, 68, 'oak_fence'); b.fill(68, G + 3, 67, 74, G + 3, 69, lambda x, y, z: ('red' if x % 2 else 'white') + '_wool')
    for x, z, h in ((78, 66, 2), (79, 66, 1), (80, 67, 3), (78, 67, 1), (81, 66, 1)): b.fill(x, G, z, x, G + h - 1, z, pick('hay_block', 'oak_planks', 'moss_block'))
    for x in (83, 85): tub(b, x, 66, leaves='oak', h=4, pot='terracotta')
    # nook below the outer stair landing
    for x in range(82, 86): b.set(x, G, 60, 'barrel[facing=up]' if x % 2 else 'pumpkin')
    b.fill(82, 5, 60, 82, 11, 60, 'smooth_sandstone') if False else None
    for x in (82, 85): b.fill(x, G, 63, x, 11, 63, 'sandstone_wall')
    b.set(84, 11, 62, 'lantern[hanging=true]')
    for x, q in ((2, 0), (6, 1), (24, 0), (28, 1), (31, 0), (55, 1), (61, 0), (70, 1)): b.set(x, G, 61, 'barrel[facing=up]' if q else 'terracotta'); b.set(x, G + 1, 61, pick(*FLOWERS, 'azalea', 'flowering_azalea'))
    for x in (12, 14, 15): b.set(x, G, 67, pick('hay_block', 'pumpkin', 'melon')); b.set(x, G, 68, 'spruce_planks')
    # border
    for x in range(0, 88):
        if not 40 <= x <= 47 or True: b.set(x, G, 70, 'polished_andesite' if x % 6 == 0 else 'stone_bricks'); b.set(x, G + 1, 70, 'stone_brick_slab' if x % 6 else 'polished_andesite'); x % 12 == 0 and b.set(x, G + 2, 70, 'lantern')
    for x in (0, 87):
        for z in range(60, 71): b.fill(x, G, z, x, G + 3, z, leaf('spruce'))
    for z in range(60, 71): b.set(1, G, z, None) if False else None

def city(b):
    """Seen only: trees, lamps and house fronts beyond the street."""
    from map import tree
    q = random.Random(4)
    for i, (x, z, h, r, l) in enumerate([(-8, 6, 7, 4, 'oak'), (-9, 22, 8, 4, 'birch'), (-7, 38, 7, 4, 'oak'), (-9, 54, 8, 4, 'oak'), (-8, 68, 6, 3, 'birch'), (95, 8, 7, 4, 'oak'), (96, 24, 8, 4, 'birch'), (94, 40, 7, 4, 'oak'), (96, 55, 8, 4, 'oak'), (95, 68, 6, 3, 'cherry'), (6, 74, 5, 2, 'cherry'), (22, 74, 5, 2, 'cherry'), (64, 74, 5, 2, 'cherry'), (80, 74, 5, 2, 'cherry')]):
        t = Build(); tree(t, x, 4, z, h, r, l + '_log', l + '_leaves', i + 1); [b.b.setdefault(p, v) for p, v in t.b.items() if -14 <= p[0] <= 101 and -8 <= p[2] <= 88 and not (0 <= p[0] <= 87 and 0 <= p[2] <= 70)]
    x = -14; cs = ['white_terracotta', 'yellow_terracotta', 'light_blue_terracotta', 'pink_terracotta', 'orange_terracotta', 'cyan_terracotta', 'red_terracotta', 'smooth_sandstone']; i = 0
    while x < 96:
        w = q.choice((9, 10, 11, 12)); h = q.choice((10, 13, 13, 16)); x1 = min(101, x + w - 1); c = cs[i % 8]; i += 1
        b.fill(x, 4, 84, x1, 3 + h, 86, c); b.fill(x, 4, 84, x1, 4, 84, 'stone_bricks'); b.fill(x, 4 + h, 83, x1, 4 + h, 86, 'dark_oak_slab[type=bottom]')
        for k in range(3): b.fill(x, 5 + h + k, 84 + k, x1, 5 + h + k, 84 + k, stair('brick' if i % 2 else 'deepslate_tile', 'south')); b.fill(x, 4 + h, 85, x1, 4 + h + k, 86, 'bricks') if k else None
        for wx in range(x + 1, x1 - 1, 3):
            for y in range(8, 3 + h, 3): b.fill(wx, y, 84, wx, y + 1, 84, 'glass_pane' if q.random() < .8 else 'ochre_froglight') if False else b.fill(wx, y, 84, wx, y + 1, 84, 'black_stained_glass' if q.random() < .7 else 'ochre_froglight'); b.set(wx, y - 1, 83, 'spruce_trapdoor[half=top,facing=north]')
        d = x + w // 2; b.fill(d, 4, 84, d, 5, 84, 'dark_oak_planks'); x = x1 + 1
    for x in range(-10, 100, 14): b.fill(x, 4, 82, x, 7, 82, 'dark_oak_fence'); b.set(x, 8, 82, 'lantern')

def labels(b):
    """Frames, rope posts, and a small sign with the title beside each picture."""
    face = {'south': (0, 0, 1), 'north': (180, 0, -1), 'east': (-90, 1, 0), 'west': (90, -1, 0)}
    for name, f, plane, at, y, w, h, fr in b.frames:
        yaw, ox, oz = face[f]; c = at + w / 2; b.mesh('frame_%s_%dx%d' % (fr, w, h), *((c, y, plane) if oz else (plane, y, c)), yaw)
        gap = 0 if fr == 'tape' else 1; right = 1 if f in ('south', 'west') else -1; q = plane if (ox + oz) > 0 else plane - 1; v = math.floor(y + .5) + (h > 3)
        t = A.PICS[name][2]; L = ['']
        for word in t.split(' '): L = L[:-1] + [L[-1] + (' ' if L[-1] else '') + word] if len(L[-1]) + len(word) < 14 else L + [word]
        for r in ((at + w + gap, at - 1 - gap) if right > 0 else (at - 1 - gap, at + w + gap)): # beside it, right hand first
            p, back = ((r, v, q), (r, v, q - oz)) if oz else ((q, v, r), (q - ox, v, r))
            if p not in b.b and back in b.b and not any(g == f and pl == plane and a2 - .6 < r + .5 < a2 + w2 + .6 and y2 - 1 < v < y2 + h2 + .5 for _, g, pl, a2, y2, w2, h2, _ in b.frames): b.set(*p, 'dark_oak_wall_sign[facing=%s]' % f, sign(*L[:4], colour='yellow')); break
        else: # no room on the wall: a little stand on the floor beside the frame
            gy = G if y < 12 else U; o = 0 if (ox + oz) > 0 else -1
            for r in ((at + w, at - 1) if right > 0 else (at - 1, at + w)):
                p = (r, gy, int(plane) + o) if oz else (int(plane) + o, gy, r)
                if p not in b.b and not any(g == f and pl == plane and a2 <= r < a2 + w2 and abs(y2 - y) < 6 for _, g, pl, a2, y2, w2, _, _ in b.frames): b.set(*p, 'birch_sign[rotation=%d]' % {'south': 0, 'west': 4, 'north': 8, 'east': 12}[f], sign(*L[:4])); break
            else: # between two pilasters: on the pilaster's side, facing the picture's viewers
                p = (at + w, gy + 1, int(plane) + 1) if f == 'south' else None
                if p and p not in b.b: b.set(*p, 'dark_oak_wall_sign[facing=south]', sign(*L[:4], colour='yellow'))
                else: print('no label for', name)
        top = y + h + .62 # brass lamps where the ceiling leaves room
        if fr != 'tape' and top + .4 < (10 if y < 12 else 20):
            n = max(1, round(w / 4))
            for k in range(n): u = at + (k + .5) * w / n; b.mesh('picture_lamp', *((u, top, plane) if oz else (plane, top, u)), yaw)
    for i, r in enumerate(b.ropes):
        yaw, ox, oz = face[r['face']]; d = r['plane'] + (ox + oz) * 1.5; a, c = r['a'], r['b']
        for o in b.ropes: # stop where another strip begins
            if o is r or o['y'] != r['y'] or (o['face'] in ('north', 'south')) == bool(oz): continue
            lo, hi = o['from'], o['to']; k, l = (0, 2) if oz else (2, 0)
            if lo[l] < d < hi[l]:
                if lo[k] <= a < hi[k]: a = hi[k]
                if lo[k] < c <= hi[k]: c = lo[k]
        n = c - a; y = r['y']; seg = [3] * int(n // 3); rest = n - 3 * len(seg)
        if rest >= 2: seg.insert(len(seg) // 2, 2); rest -= 2
        elif rest >= 1 and seg: seg[len(seg) // 2] = 4; rest -= 1
        q = a + rest / 2
        for l in seg: b.mesh('swag_%d' % l, *((q, y, d) if oz else (d, y, q + l)), 0 if oz else -90) if oz else b.mesh('swag_%d' % l, d, y, q + l, -90); q += l
        b.mesh('post', *((q, y, d) if oz else (d, y, a + rest / 2)))

def sign(*l, colour='black'):
    from map import text
    t = text(*l); t['front_text']['color'] = colour; return dict(id='minecraft:sign', **t)

def names(b):
    T = lambda s, x, y, z, yaw, size=.55, c='#f6e7c1': b.text(s, x, y, z, yaw, size, 'bold', c, '#2b2440', depth=.2, glow=True)
    T('FACES & COWS', 27.75 + 2.3, 9.2, 28, -90, .6); T('BONES', 57.7, 9.2, 28, 90, .8); T('RESTORATION', 36, 9.2, 18.2, 0, .55); T('DEPOT', 52, 9.2, 18.2, 0, .6); T('SCULPTURE', 44, 10.2, 57.7, 180, .01) if False else None
    T('SMALL MASTERS & SHOP', 30.2, 9.3, 43, -90, .4); T('CAFE', 57.8, 9.3, 43, 90, .8); T('SCULPTURE', 44, 10.3, 40.2, 0, .8); T('LUNCH & WEATHER', 24, 9.1, 18.2, 0, .4); T('SHOP', 14, 9.1, 60.2, 0, .8, '#e8b83a'); T('CAFE', 66, 9.1, 60.2, 0, .8, '#e8b83a')
    T('PATTERNS', 30.2, 18.1, 43, -90, .55); T('GARDEN', 57.8, 18.1, 43, 90, .55); T('MODERN (SORRY)', 30.2, 18.1, 28, -90, .4); T('BONES, UPPER HALF', 57.8, 18.1, 28, 90, .36); T('MODERN (SORRY)', 16, 18.1, 40.2, 0, .4)
    T('PLEASE DO NOT TOUCH', 14.5, 8.6, 10, 0, .01) if False else None; b.text('EXIT THROUGH THE SHOP', 7.7, 9.1, 40.2, 0, .26, 'hand', '#fff3d6', '#2b2440', depth=.05); b.text('no it does not', 0, 0, 0) if False else None
    b.text('NIGHT SHIFT', 75, 9.4, 15.8, 180, .8, 'marker', '#f2c230', '#22222c', depth=.12); b.text('one of us is art', 26.9, 19.6, 23, 90, .4, 'hand', '#d8503a', None, depth=.04) if False else None

def lights(b, want=9):
    """Unseen fill light: every floor a player can stand on gets at least this much."""
    import build as B, numpy as np
    lo, hi = (-1, 2, -1), (89, 24, 71); S = [hi[i] - lo[i] + 1 for i in range(3)]; op = np.zeros(S, bool); L = np.zeros(S, np.int16)
    for (x, y, z), (n, p) in b.b.items():
        if all(lo[i] <= v <= hi[i] for i, v in enumerate((x, y, z))):
            q = (x - lo[0], y - lo[1], z - lo[2]); op[q] = B.opaque(n, p); L[q] = B.light(n, p)
    for x in range(S[0]): # sky
        for z in range(S[2]):
            if any(B.opaque(*b.get(x + lo[0], y, z + lo[2])) for y in range(25, 41)): continue
            for y in range(S[1] - 1, -1, -1):
                if op[x, y, z]: break
                L[x, y, z] = 15
    def flood(L):
        while True:
            m = L.copy(); 
            for ax in range(3):
                for s in (1, -1): r = np.roll(L, s, ax) - 1; m = np.maximum(m, r)
            m[op & (L < 1)] = 0; m = np.maximum(m, L)
            if (m == L).all(): return L
            L = m
    for x0, z0, x1, z1, y in ((2, 18, 27, 37, 9), (2, 2, 27, 15, 9), (2, 40, 27, 45, 9), (2, 48, 27, 57, 9), (30, 2, 43, 15, 9), (46, 2, 63, 15, 9), (60, 40, 85, 57, 9), (2, 40, 27, 57, 18), (2, 18, 27, 37, 18), (30, 40, 57, 44, 10)): # ceilings stay bright
        for x in range(x0 + 2, x1, 6):
            for z in range(z0 + 2, z1, 6):
                if (x, y, z) not in b.b: b.set(x, y, z, 'light[level=15]'); L[x - lo[0], y - lo[1], z - lo[2]] = 15
    for name, f, plane, at, y, w, h, fr in b.frames: # and every picture gets its own light, two blocks in front
        o = {'south': 1, 'north': -2, 'east': 1, 'west': -2}[f]
        for k in range(int(w / 4 + .75)):
            c = int(at + (k + .5) * w / int(w / 4 + .75)); q = int(plane + o); p = (c, int(y + h * .55), q) if f in ('south', 'north') else (q, int(y + h * .55), c)
            if p not in b.b: b.set(*p, 'light[level=15]'); L[p[0] - lo[0], p[1] - lo[1], p[2] - lo[2]] = 15
    L = flood(L); n = 0
    spots = sorted({(int(math.floor(x)), int(math.floor(f + .01)), int(math.floor(z))) for x, z, f in reachable(b, .45, .9)})
    for lvl in range(0, want):
        for x, y, z in spots:
            q = (x - lo[0], y - lo[1], z - lo[2])
            if not (0 <= q[1] < S[1]) or L[q] > lvl: continue
            h = next((k for k in (3, 4, 2, 1, 0) if (x, y + k, z) not in b.b and all(not op[q[0], min(q[1] + j, S[1] - 1), q[2]] for j in range(k + 1))), None)
            if h is None: continue
            v = 13 if h > 1 else 9; b.set(x, y + h, z, 'light[level=%d]' % v); L[q[0], q[1] + h, q[2]] = v; n += 1
            lo2 = [max(0, q[i] - 15) for i in range(3)]; hi2 = [min(S[i], q[i] + 16) for i in range(3)]; w = tuple(slice(a, c) for a, c in zip(lo2, hi2)); sub, ob = L[w], op[w]
            while True:
                m = sub.copy()
                for ax in range(3):
                    a = np.take(sub, range(sub.shape[ax] - 1), ax) - 1; c = np.take(sub, range(1, sub.shape[ax]), ax) - 1; i1 = [slice(None)] * 3; i0 = [slice(None)] * 3; i1[ax] = slice(1, None); i0[ax] = slice(None, -1); m[tuple(i1)] = np.maximum(m[tuple(i1)], a); m[tuple(i0)] = np.maximum(m[tuple(i0)], c)
                m[ob & (sub < 1)] = 0; m = np.maximum(m, sub)
                if (m == sub).all(): break
                sub = m
            L[w] = sub
    b.lit = (n, min(int(L[x - lo[0], y - lo[1], z - lo[2]]) for x, y, z in spots if y - lo[1] < S[1]))

MAN = {
    'format': 1, 'id': 'paintedprophunt:museum', 'name': 'Do Not Touch', 'description': "The museum is closed. The pictures are not empty.", 'players': {'min': 4, 'max': 16}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(-14, 0, -8, 101, 41, 88), 'time': 10500, 'weather': 'clear', 'safe': spot(44.5, 4, 27.5, 180),
    'spawns': {'hiders': [], 'seekers': [spot(x + .5, 4, z + .5, 0) for z in (12, 9) for x in (74, 72, 76, 70)], 'conversions': [spot(74.5, 4, 20.5, 0), spot(72.5, 4, 20.5, 0), spot(76.5, 4, 20.5, 0), spot(51.5, 4, 8.5, 90), spot(57.5, 4, 10.5, 90)]},
    'waiting': box(64, 3, 0, 87, 11, 17),
    'doors': [{'id': 'south_shutter', 'region': box(72, 4, 16, 77, 7, 17), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.iron_door.open'},
              {'id': 'west_shutter', 'region': box(64, 4, 6, 65, 7, 9), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.iron_door.open'}],
    'play': box(1, 3, 1, 86, 24, 69), 'spectate': box(-4, 3, -4, 91, 34, 74), 'protected': []}
HSPAWN = [(44.5, 4, 49.5, 180), (40.5, 4, 48.5, 135), (47.5, 4, 48.5, 225), (44.5, 4, 28.5, 0), (39.5, 4, 25, 0), (48.5, 4, 25, 0), (24.5, 4, 24.5, 90), (14.5, 4, 32.5, 90), (24.5, 4, 9.5, 90), (16.5, 4, 55.5, 90), (66.5, 4, 48.5, -90), (73.5, 4, 31.5, 0), (44, 13, 28.5, 0), (24.5, 13, 48.5, 90), (24.5, 13, 20.5, 90), (62.5, 13, 43.5, -90), (44.5, 4, 63.5, 180), (20.5, 4, 64.5, 180)]

def museum():
    R.seed(11); b = Museum(); shell(b); ground(b); upper(b); roofs(b); windows(b); fronts(b); doors(b); pictures(b)
    for f in (hall, court, teal, oxblood, masters, shop, cafe, history, workshop, depot, dock, mustard, modern, terrace, forecourt, city, labels, names): f(b)
    b.fill(58, 4, 4, 61, 9, 5, None); b.set(58, 4, 6, None) # room to look at the parcel from behind its rope
    b.set(4, 5, 45, None) # a way out from between the blocks
    for x, y, z, s in ((30, 7, 18, 'oak_leaves[persistent=true]'), (57, 7, 18, 'oak_leaves[persistent=true]'), (65, 7, 36, 'cobblestone'), (64, 7, 37, 'stone'), (61, 7, 37, 'stone'), (85, 4, 18, 'dark_oak_planks')): b.set(x, y, z, s) # corners no bullet reaches
    b.connect(); lights(b); return b

def standing(b, s):
    """A spot lifted onto the carpet that may lie there."""
    import build as B
    x, y, z = s['pos']; n, p = b.get(math.floor(x), math.floor(y), math.floor(z)); t = max((c[4] for c in B.boxes(n, p)), default=0) if n != 'minecraft:air' else 0; assert t < .2, 'spawn in a block: %s %s' % (s, n); return dict(s, pos=[x, y + t, z])
def manifest(b):
    m = json.loads(json.dumps(MAN)); m['spawns']['hiders'] = [standing(b, spot(*s)) for s in HSPAWN]; m['spawns']['seekers'] = [standing(b, s) for s in m['spawns']['seekers']]; m['spawns']['conversions'] = [standing(b, s) for s in m['spawns']['conversions']]; m['safe'] = standing(b, m['safe']); m['dressing'] = {'mobs': b.mobs, 'npcs': b.npcs, 'props': b.props}
    m['scenery'] = b.scenery; m['texts'] = b.texts; m['canvases'] = b.canvases; m['ropes'] = [{'from': r['from'], 'to': r['to']} for r in b.ropes]; return m

VIEWS = {'ox2': (24.5, 6.7, 10.5, 12, 6.8, 2, 80), 'teal5': (5, 6.7, 24.5, 19, 7, 28.5, 85), 'masters2': (12.5, 6.6, 44.4, 23, 6.6, 40, 85), 'city': (17, 15.7, 45, 2, 16, 49.5, 80), 'depot2': (62, 6.7, 9.2, 48, 5.6, 10, 85), 'shop3': (26, 6.7, 55.6, 8, 5.6, 50, 85), 'preview': (54.4, 16.1, 47.4, 39.5, 15.4, 42.2, 92), 'bridge': (31, 15.5, 27.5, 57, 13, 30, 85), 'teal4': (26.5, 6.5, 20, 8, 7, 25, 85), 'shop2': (3.5, 6.6, 56.5, 22, 5, 49, 85), 'stairs_up': (40, 6.5, 47, 31, 10, 54, 85), 'whale': (40, 15.5, 41.5, 47, 20, 54, 95), 'fore2': (80, 6.6, 64.5, 20, 7, 62, 80), 'cave': (69, 6.5, 32.5, 61, 5, 36, 85), 't': (44, 7, 45, 44, 10.3, 40, 60), 'overview': (120, 62, 118, 44, 6, 36, 42), 'overview_n': (-30, 60, -30, 44, 6, 34, 42), 'front': (38, 6.6, 79, 45, 14, 58, 80), 'hall': (44, 6.5, 56, 44, 9, 40, 85), 'hall_up': (46, 6.5, 41, 43, 14, 56, 90), 'balcony': (31, 15.5, 41, 50, 13, 52, 85), 'court': (44, 6.5, 36.5, 44, 8, 18, 95), 'court_up': (56, 15.5, 28, 30, 11, 24, 80),
         'teal': (26.5, 6.5, 36, 8, 7, 18, 85), 'teal2': (3.5, 6.5, 25, 20, 7, 27, 85), 'teal3': (26, 6.5, 31, 6, 7, 36, 85), 'oxblood': (26.5, 6.5, 14, 10, 7, 2, 85), 'masters': (27, 6.5, 44, 12, 6, 40, 85), 'shop': (26.5, 6.5, 49, 6, 5.5, 56, 85), 'cafe': (84, 6.5, 56, 64, 6, 41, 85), 'history': (61, 6.5, 19, 84, 8, 34, 85), 'history_up': (61.5, 15.5, 36, 82, 8, 24, 85),
         'workshop': (31, 6.5, 14.5, 40, 6, 3, 85), 'depot': (47.5, 6.6, 9.5, 62, 6, 7, 85), 'dock': (84.5, 6.5, 14.5, 68, 6, 4, 85), 'mustard': (26.5, 15.5, 42, 6, 16, 56, 85), 'mustard2': (4, 15.5, 54, 24, 16, 41, 85), 'modern': (26.5, 15.5, 36, 6, 16, 20, 85), 'modern2': (3.8, 15.5, 25, 20, 16, 19, 85), 'terrace': (61, 15.5, 41, 84, 13, 56, 85), 'forecourt': (4, 6.5, 68, 60, 9, 58, 80)}
def scene(b, people=True):
    import render; s = render.Scene().add(b)
    for e in b.props + b.mobs + b.npcs: s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {}))
    s.soup.all(dict(manifest(b), ropes=[])) # the posts and cords are meshes already
    return s
def look(d, views, size=(960, 540)):
    b = museum(); s = scene(b); s.shoot([('%s/%s.png' % (d, v), VIEWS[v], None) for v in views if v in VIEWS], size, MAN['time'])
    if 'plan' in views: s.plan(d + '/plan.png', 8, (1160, 970)); s.plan(d + '/plan_up.png', 17, (1160, 970))
def reachable(b, w, h, start=(44.5, 4., 27.5)):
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
    import mapdata
    try: ms = mapdata.solids(dict(scenery=b.scenery))
    except FileNotFoundError: ms = [] # meshes not written yet
    c.b = dict(c.b)
    for q in ms:
        for x in range(round(q[0]), max(round(q[0]) + 1, round(q[3]))):
            for z in range(round(q[2]), max(round(q[2]) + 1, round(q[5]))):
                for y in range(round(q[1]), max(round(q[1]) + 1, round(q[4]))): c.b.setdefault((x, y, z), B.parse('barrier'))
    return reach.reach(c, start, w, h, (1, 1, 87, 70))
def check(b):
    """Numbers for the design document: size, reach, families, quads, how each picture can be seen."""
    import build as B, mapdata, numpy as np
    from collections import Counter
    m = manifest(b); q = Counter(); box_ = mapdata.solids(m)
    for s in m['scenery']: q[s['mesh']] += sum(len(g['vertices']) // 32 for g in mapdata.mesh(s['mesh'])['groups'])
    print('scenery: %d pieces, %d kinds, %d quads, %d collision boxes, %d texts, %d pictures, %d ropes, fill lights %d, darkest floor %d' % (len(m['scenery']), len(q), sum(q.values()), len(box_), len(m['texts']), len(m['canvases']), len(m['ropes']), *b.lit)); print('  most quads:', q.most_common(6))
    R_ = {}
    for w, h in ((.45, .9), (.9, .9), (.9, 2.7)): r = R_[(w, h)] = reachable(b, w, h); print('reach %.2f x %.1f: %d spots, %d ground, %d upper' % (w, h, len(r), sum(f < 11 for _, _, f in r), sum(f >= 11 for _, _, f in r)))
    big = R_[(.9, 2.7)]; low = R_[(.9, .9)]
    miss = [s for s in b_spots(m) if min((math.dist((s[0], s[2]), (x, z)) for x, z, f in low if abs(f - s[1]) < 1.3), default=9) > 1]; print('spawns out of reach:', miss)
    ROOMS = dict(teal=(2, 18, 27, 37, 4), oxblood=(2, 2, 27, 15, 4), masters=(2, 40, 27, 45, 4), shop=(2, 48, 27, 57, 4), hall=(30, 40, 57, 57, 4), court=(30, 18, 57, 37, 4), history=(60, 18, 85, 37, 4), cafe=(60, 40, 85, 57, 4), workshop=(30, 2, 43, 15, 4), depot=(46, 2, 63, 15, 4), dock=(66, 2, 85, 15, 4), mustard=(2, 40, 27, 57, 13), modern=(2, 18, 27, 37, 13), terrace=(60, 40, 85, 57, 13), forecourt=(1, 60, 86, 69, 4))
    for n, (x0, z0, x1, z1, y) in ROOMS.items():
        c = Counter(); 
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for yy in range(y, y + 4):
                    k = b.get(x, yy, z)[0][10:]; k not in ('air', 'light') and c.update([k])
        f = [(k, v) for k, v in c.most_common() if v >= 3]; print('%-10s seeker floor %4d  props %4d  kinds %3d  families of 3+: %d  %s' % (n, sum(x0 <= x <= x1 + 1 and z0 <= z <= z1 + 1 and abs(ff - y) < 2 for x, z, ff in big), sum(c.values()), len(c), len(f), ', '.join('%s %d' % k for k in f[:6])))
    print('all block kinds in the play area:', len({n for (x, y, z), (n, p) in b.b.items() if 1 <= x <= 86 and 1 <= z <= 69 and 4 <= y <= 20}))
    for name, f, plane, at, y, w, h, _ in b.frames: # two solid blocks behind, clear air in front
        o = 1 if f in ('south', 'east') else -1; side = f in ('south', 'north')
        for u in range(w):
            for v in range(int(2 * h)):
                for d in (.5, -.5, -1.5):
                    q = math.floor(plane + o * d); c = (at + u, math.floor(y + v / 2 + .25), q) if side else (q, math.floor(y + v / 2 + .25), at + u); n, p = b.get(*c); full = n != 'minecraft:air' and any(k[:3] == (0, 0, 0) and k[3:] == (1, 1, 1) for k in B.boxes(n, p))
                    if d > 0 and n not in ('minecraft:air', 'minecraft:light') or d < 0 and not full: print('  picture', name, 'covered' if d > 0 else 'open wall', c, n)
    lo, hi = (-2, 0, -2), (92, 32, 74); S = [hi[i] - lo[i] for i in range(3)]; op = np.zeros(S, bool)
    for (x, y, z), (n, p) in b.b.items():
        i = (x - lo[0], y - lo[1], z - lo[2])
        if all(0 <= i[k] < S[k] for k in range(3)): op[i] = B.opaque(n, p)
    F = {'south': (0, 1), 'north': (0, -1), 'east': (1, 0), 'west': (-1, 0)}
    eyes = np.array([(x, f + 2.45, z) for x, z, f in big])
    for c in m['canvases']:
        o = np.array([F[c['facing']][0], 0, F[c['facing']][1]], float); r = np.array([o[2], 0, -o[0]]); k = np.array(c['corner'], float); best = np.zeros(len(eyes), bool); worst = None; flat = 90; near = 99
        for u in (.03, .5, .97):
            p = k + r * c['w'] * u + (0, c['h'] * .5, 0) + o * .05; d = eyes - p; dist = np.linalg.norm(d, axis=1); front = d @ o; ok = (front > .3) & (dist < 30); idx = np.where(ok)[0]; t = np.arange(.005, 1, .009)[:, None, None]
            P = np.floor(p + d[idx] * t).astype(int) - lo; hit = op[np.clip(P[..., 0], 0, S[0] - 1), np.clip(P[..., 1], 0, S[1] - 1), np.clip(P[..., 2], 0, S[2] - 1)] if len(idx) else np.zeros((1, 0), bool); see = idx[~hit.any(0)]
            if len(see): best[see] = True; ang = np.degrees(np.arcsin(front[see] / np.hypot(np.hypot(d[see] @ r, 0), front[see]))); j = see[ang.argmin()]; worst = eyes[j] if ang.min() < flat else worst; flat = min(flat, ang.min()); near = min(near, front[see].min())
        print('  picture %-18s seen from %4d spots, nearest eye %.2f in front, flattest look %2d degrees' % (c['id'], best.sum(), near, flat), '' if best.sum() > 40 and near >= 1.4 else '  <-- look at this, from %s' % worst)
def b_spots(m): return [tuple(s['pos']) for k in ('hiders', 'conversions') for s in m['spawns'][k]] + [tuple(m['safe']['pos'])]
def main():
    a = sys.argv[1:]
    if a and a[0] == 'look': return look(a[1], a[2:] or list(VIEWS))
    b = museum()
    if a and a[0] == 'check': return check(b)
    if a and a[0] == 'reach':
        for w, h in ((.45, .9), (.9, .9), (.9, 2.7)): r = reachable(b, w, h); print('%.2f x %.1f: %d spots, %d ground, %d upper' % (w, h, len(r), sum(f < 11 for _, _, f in r), sum(f >= 11 for _, _, f in r)))
        return
    os.makedirs(RES, exist_ok=True); write(pieces(b, manifest(b), RES), RES + '/map.json')
    from PIL import Image
    os.environ['VANILLA_LIGHT'] = '1'; s = scene(b); s.shoot([(RES + '/preview.png', VIEWS['preview'], None)], (1280, 720), MAN['time']); Image.open(RES + '/preview.png').resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(RES + '/preview.png', optimize=True)
if __name__ == '__main__': main()
