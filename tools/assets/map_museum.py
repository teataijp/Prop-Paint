#!/usr/bin/env python3
"""Generates the museum "Do Not Touch", version 3: large calm galleries (docs/design/maps/museum.md).
  map_museum.py              writes the map package
  map_museum.py look DIR [views]   renders design views
  map_museum.py check        numbers, reach, and how each picture can be seen
x runs east, z south. Feet level 4 on the ground, 13 on the terrace. Inner walls are two blocks thick, one layer per room."""
import json, math, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [ROOT + '/tools/preview', HERE]
from build import Build, HOR, DIR, CW, CCW, OPP
import museum_art as A
from map import frame, spot, box, pieces, write
RES = ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/museum'
G, U = 4, 13
R = random.Random(11); pick = lambda *s: R.choice(s)
def stair(m, f, top=False): return '%s_stairs[facing=%s,half=%s]' % (m, f, 'top' if top else 'bottom')
def leaf(n): return n + '_leaves[persistent=true,distance=1]'
WHITE = 'smooth_quartz'

class Museum(Build):
    def __init__(s): super().__init__(); s.canvases, s.ropes, s.texts, s.scenery, s.props, s.mobs, s.npcs, s.frames = [], [], [], [], [], [], [], []
    def mesh(s, n, x, y, z, yaw=0, **k): s.scenery.append(dict(mesh='museum/' + n, pos=[round(x, 3), round(y, 3), round(z, 3)], yaw=yaw, **k))
    def text(s, t, x, y, z, yaw=0, size=1., style='bold', color='#fff3d6', outline='#2b2440', **k): s.texts.append(dict(text=t, pos=[round(x, 3), round(y, 3), round(z, 3)], yaw=yaw, size=size, style=style, color=color, **({'outline': outline} if outline else {}), **k))
    def painting(s, v, x, y, z, d): s.props.append({'type': 'minecraft:painting', 'pos': [x + .5, y + .5, z + .5], 'nbt': {'facing': ('south', 'west', 'north', 'east').index(d), 'variant': 'minecraft:' + v}})
    def room(s, x0, z0, x1, z1, top, floor, wall, foot=WHITE, sky=0):
        """One floor, one wall colour with a plain foot, a white ceiling; sky = distance of the glass from the walls."""
        s.fill(x0, G, z0, x1, top, z1, None); s.fill(x0, G - 1, z0, x1, G - 1, z1, floor); s.walls(x0 - 1, G, z0 - 1, x1 + 1, top, z1 + 1, wall); s.walls(x0 - 1, G, z0 - 1, x1 + 1, G, z1 + 1, foot); s.fill(x0 - 1, top + 1, z0 - 1, x1 + 1, top + 1, z1 + 1, 'white_concrete')
        if sky:
            for x in range(x0 + sky, x1 - sky + 1):
                for z in range(z0 + sky, z1 - sky + 1): s.set(x, top + 1, z, 'glass')
    def portal(s, x0, z0, x1, z1, h=5, proud=1, floor='smooth_stone'):
        """A passage through a wall; its white frame stands one block proud on both sides, so nobody in it can look flat along a picture."""
        ax = 'x' if x1 - x0 > z1 - z0 else 'z'; y1 = G + h - 1
        if ax == 'x': s.fill(x0 - 1, G, z0 - proud, x1 + 1, y1 + 1, z1 + proud, WHITE); s.fill(x0, G, z0 - proud, x1, y1, z1 + proud, None)
        else: s.fill(x0 - proud, G, z0 - 1, x1 + proud, y1 + 1, z1 + 1, WHITE); s.fill(x0 - proud, G, z0, x1 + proud, y1, z1, None)
        s.fill(x0, G - 1, z0, x1, G - 1, z1, floor)
    def hang(s, name, face, plane, at, y=4.5, frame='oak'):
        """A picture on a wall. at = lowest x or z it covers, y = its lower edge."""
        w, h = A.PICS[name][:2]; c = {'south': (at, y, plane), 'north': (at + w, y, plane), 'east': (plane, y, at + w), 'west': (plane, y, at)}[face]
        s.canvases.append(dict(id=name, corner=list(c), facing=face, w=w, h=h, texture='museum/' + name)); s.frames.append((name, face, plane, at, y, w, h, frame))
    def rope(s, face, plane, a, b, line='dark_oak_planks', depth=1.5, h=7):
        """Keeps seekers off a picture wall from a to b (block edges), up to 7 high or somebody climbs along the top. One dark line in the floor below it."""
        o = {'south': (0, 1), 'north': (0, -1), 'east': (1, 0), 'west': (-1, 0)}[face]; p = plane + (o[0] + o[1]) * depth; lo, hi = min(plane, p), max(plane, p)
        s.ropes.append(dict(face=face, plane=plane, a=a, b=b, y=G, **({'from': [a, G, lo], 'to': [b, G + h, hi]} if o[1] else {'from': [lo, G, a], 'to': [hi, G + h, b]})))
        for i in range(int(a), int(b)): q = plane + (1 if o[0] + o[1] > 0 else -2); s.set(*((i, G - 1, int(q)) if o[1] else (int(q), G - 1, i)), line)
    def walk(s, x0, z0, dx, dz, w, n, y, m, under=None):
        """n steps up from (x0, y, z0) towards (dx, dz), w wide to the right hand positive side; solid or arched below."""
        f = {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]
        for i in range(n):
            for k in range(w):
                x, z = (x0 + dx * i, z0 + k) if dx else (x0 + k, z0 + dz * i); s.set(x, y + i, z, stair(m, f)); s.fill(x, y + i + 1, z, x, y + i + 4, z, None)
                if i and not under: s.set(x, y + i - 1, z, stair(m, OPP[f], True))
                if under and i: s.fill(x, y, z, x, y + i - 1, z, under)


def facade(x, y, z): return 'cut_sandstone' if y in (4, 12, 13, 20) else 'smooth_sandstone'
def shell(b):
    b.fill(-14, 0, -8, 101, 2, 88, 'dirt'); b.fill(-14, 3, -8, 101, 3, 88, lambda x, y, z: 'grass_block' if z < 72 else 'smooth_stone' if z < 76 or z > 83 else 'gray_concrete')
    b.fill(0, 3, 0, 87, 3, 59, 'smooth_stone')
    for x0, z0, x1, z1, y in ((0, 0, 29, 59, 13), (28, 0, 87, 17, 11), (28, 16, 59, 39, 15), (28, 38, 59, 59, 21), (58, 16, 87, 39, 13), (58, 38, 87, 59, 12)): b.fill(x0, 4, z0, x1, y, z1, facade)

def rooms(b):
    O = 'birch_planks'; S = 'smooth_stone'
    b.room(2, 18, 27, 37, 12, O, 'cyan_concrete', sky=5); b.room(2, 40, 27, 57, 12, O, 'red_terracotta', sky=5); b.room(2, 2, 27, 15, 12, O, 'yellow_terracotta', sky=4); b.room(60, 18, 85, 37, 12, O, 'white_concrete', sky=5)
    b.room(30, 40, 57, 57, 20, S, WHITE, 'polished_andesite'); b.room(30, 18, 57, 37, 15, S, WHITE, 'polished_andesite'); b.room(60, 40, 85, 57, 10, S, 'white_terracotta'); b.room(30, 2, 57, 15, 10, S, 'white_concrete', 'light_gray_concrete')
    b.room(60, 2, 85, 15, 10, S, 'white_concrete', 'yellow_concrete')
    # outer skins again, then the passages
    for a in ((28, 47, 29, 50), (58, 47, 59, 50), (28, 26, 29, 29), (58, 26, 59, 29), (28, 7, 29, 10)): b.portal(*a)
    for a in ((23, 16, 26, 17), (23, 38, 26, 39), (31, 16, 34, 17), (53, 16, 56, 17), (62, 38, 65, 39), (62, 58, 65, 59)): b.portal(*a)
    b.portal(40, 38, 47, 39, 7, 0); b.portal(40, 58, 47, 59, 6, 0)

def roofs(b):
    cx, cz = 44., 49.
    for x in range(29, 59):
        for z in range(39, 59): b.set(x, 21, z, 'white_concrete' if math.hypot(x + .5 - cx, z + .5 - cz) > 8.6 else None)
    for x in range(33, 55):
        for z in range(38, 60):
            d = math.hypot(x + .5 - cx, z + .5 - cz); a = math.degrees(math.atan2(z + .5 - cz, x + .5 - cx)) % 45
            if 8.6 < d <= 9.8:
                for y in range(22, 26): b.set(x, y, z, 'glass' if 12 < a < 33 and y < 25 else 'smooth_sandstone' if y < 25 else 'cut_sandstone')
            for y in range(26, 36):
                if 8.7 < math.hypot(d, y - 25.5) <= 9.9: b.set(x, y, z, 'glass' if 14 < a < 31 and y < 33 else 'waxed_oxidized_cut_copper')
    b.fill(43, 35, 48, 44, 36, 49, 'waxed_oxidized_cut_copper')
    for a in ((28, 38, 59, 59),): b.walls(a[0], 22, a[1], a[2], 22, a[3], 'cut_sandstone')
    # the court: a flat glass vault
    H = {}
    for z in range(17, 39): H[z] = 16 + (round(3.2 * math.sin(math.pi * (z - 16.5) / 21.5) ** .7) if 17 < z < 38 else 0)
    b.fill(30, 16, 18, 57, 16, 37, None)
    for z in range(18, 38):
        for x in range(30, 58): b.set(x, H[z], z, 'white_concrete' if x % 7 == 1 else 'glass')
        for x in (28, 29, 58, 59): b.fill(x, 16, z, x, H[z], z, 'smooth_sandstone')
    for z in range(17, 38):
        a, c = H[z], H[z + 1]
        for x in range(30, 58):
            for y in range(min(a, c) + 1, max(a, c)): b.set(x, y, z if a > c else z + 1, 'glass')
    b.fill(28, 16, 16, 59, 16, 17, 'cut_sandstone'); b.fill(28, 16, 38, 59, 16, 38, 'cut_sandstone')
    # parapets; the wall behind the terrace is high enough to end it
    b.walls(0, 14, 0, 29, 14, 59, 'cut_sandstone'); b.fill(58, 13, 38, 87, 17, 39, facade); b.fill(60, 14, 16, 87, 14, 17, 'cut_sandstone'); b.fill(86, 14, 16, 87, 14, 39, 'cut_sandstone')
    b.fill(58, 12, 0, 87, 12, 0, 'cut_sandstone'); b.fill(30, 12, 0, 57, 12, 0, 'cut_sandstone'); b.fill(87, 12, 0, 87, 12, 15, 'cut_sandstone')
    b.fill(60, 13, 40, 85, 40, 57, None); b.fill(60, 12, 40, 85, 12, 57, 'smooth_sandstone'); b.fill(86, 12, 40, 87, 14, 59, 'cut_sandstone'); b.fill(60, 12, 58, 87, 14, 59, 'cut_sandstone')
    b.fill(86, 15, 40, 87, 15, 59, 'smooth_sandstone_slab'); b.fill(60, 15, 58, 87, 15, 59, 'smooth_sandstone_slab')

def windows(b):
    P = 'glass_pane'
    for x in (33, 50): b.fill(x, 5, 58, x + 4, 11, 58, None); b.fill(x, 5, 59, x + 4, 11, 59, P)
    for x in (33, 41, 50): b.fill(x, 14, 58, x + 4 + (x == 41), 19, 58, None); b.fill(x, 14, 59, x + 4 + (x == 41), 19, 59, P)
    for x0, x1 in ((28, 29), (58, 59)): # over the roofs of the galleries: evening light from the west, the terrace to the east
        for z in (42, 47, 52): b.fill(x0, 15, z, x1, 19, z + 3, None); b.fill(29 if x0 == 28 else 58, 15, z, 29 if x0 == 28 else 58, 19, z + 3, P)
    for z in (42, 47, 52): b.fill(86, 5, z, 86, 9, z + 3, None); b.fill(87, 5, z, 87, 9, z + 3, P)

def pictures(b):
    r, h = b.rope, b.hang
    # teal: the audience at the end of the long axis
    r('east', 2, 18, 38); h('audience', 'east', 2, 22, frame='gold'); r('south', 18, 2, 22); h('harbour', 'south', 18, 3, frame='oak'); h('storm', 'south', 18, 15, frame='oak')
    r('north', 38, 2, 22); h('cows', 'north', 38, 3, frame='oak'); h('mountain', 'north', 38, 15, frame='oak'); r('west', 28, 18, 25); h('cake_lady', 'west', 28, 20, frame='gold'); r('west', 28, 31, 38); h('untitled_teal', 'west', 28, 33, frame='white')
    # oxblood: the market across the whole end
    r('east', 2, 40, 58); h('market', 'east', 2, 42, frame='gold'); r('south', 40, 2, 22); h('savannah', 'south', 40, 6, frame='oak'); r('north', 58, 2, 28); h('balloons', 'north', 58, 4, frame='oak'); h('melon', 'north', 58, 19, 5, 'gold'); r('west', 28, 51, 58); h('untitled_ox', 'west', 28, 53, frame='white')
    # mustard: town and pattern
    r('east', 2, 2, 16); h('city', 'east', 2, 4, frame='black'); r('south', 2, 2, 28); h('night_train', 'south', 2, 4, 5.5, 'black'); h('birches', 'south', 2, 19, frame='oak'); r('north', 16, 2, 22); h('jigsaw', 'north', 16, 4, frame='oak'); h('quilt', 'north', 16, 15, frame='oak')
    # white: the other end of the axis
    r('west', 86, 18, 38); h('sneeze', 'west', 86, 21, frame='black'); r('south', 18, 60, 71); h('argument', 'south', 18, 61, frame='black'); r('south', 18, 79, 86); h('sunset_bands', 'south', 18, 80, frame='white'); r('north', 38, 67, 86); h('white', 'north', 38, 69, frame='black'); h('stairs', 'north', 38, 79, frame='white'); r('east', 60, 18, 25); h('untitled_modern', 'east', 60, 20, frame='white')
    # court: straight ahead from the street
    r('south', 18, 36, 52, 'polished_andesite'); h('sea', 'south', 18, 37, frame='white')
    # two founders in the hall
    r('east', 30, 40, 46, 'polished_andesite'); h('late_gentleman', 'east', 30, 41, frame='gold'); r('east', 30, 52, 58, 'polished_andesite'); h('general', 'east', 30, 54, frame='gold')
    # the children have the best wall of the café
    r('south', 40, 67, 86, 'polished_andesite'); h('family', 'south', 40, 69, 5, 'tape'); h('dragon', 'south', 40, 78, 5, 'tape'); r('east', 60, 41, 46, 'polished_andesite'); h('rocket', 'east', 60, 42, 5, 'tape'); r('east', 60, 52, 57, 'polished_andesite'); h('soup', 'east', 60, 53, 5, 'oak')
    r('south', 2, 30, 58, 'polished_andesite'); h('repair', 'south', 2, 34, frame='oak'); h('parcel', 'south', 2, 47, frame='white')

def doors(b):
    for x in range(72, 78): b.fill(x, G, 16, x, 8, 17, 'iron_block' if x % 2 else 'light_gray_concrete')
    for z in range(7, 11): b.fill(58, G, z, 59, 8, z, 'iron_block' if z % 2 else 'light_gray_concrete')
    for x in (71, 78): b.fill(x, G, 15, x, 9, 18, WHITE)
    b.fill(71, 9, 15, 78, 9, 18, WHITE); b.fill(72, G, 18, 77, 8, 18, None); b.fill(72, G, 15, 77, 8, 15, None)

# ---------------------------------------------------------------- furniture: few sets of equal things
def bench(b, x, z, n, d, m='birch'):
    for i in range(n): b.set(x + (i if d in ('north', 'south') else 0), G, z + (i if d in ('east', 'west') else 0), stair(m, OPP[d]))
def rows(b, x0, z0, x1, z1, hs, m, y=G):
    """A wall of equal blocks, heights in turn along its length."""
    for i, x in enumerate(range(x0, x1 + 1)):
        for z in range(z0, z1 + 1): b.fill(x, y, z, x, y + hs[i % len(hs)] - 1, z, m)
def hall(b):
    b.mesh('mural', 44, 12.1, 40.012); b.mesh('whale', 43.6, 15.2, 49, 0, motion=dict(type='swing', axis='y', degrees=3, seconds=14))
    b.fill(50, G, 54, 55, G, 54, 'quartz_bricks'); b.set(55, G, 55, 'quartz_bricks'); b.set(50, G + 1, 54, 'bell[attachment=floor,facing=south]') # tickets
    bench(b, 57, 40, 6, 'west'); bench(b, 57, 52, 6, 'west'); b.fill(33, G, 40, 38, G + 1, 40, 'barrel[facing=south]') # two benches, lockers
    for x in range(49, 55): b.set(x, G, 40, 'decorated_pot[facing=south]')
def galleries(b): # one bench each, before the great picture
    for x, z in ((13, 26), (13, 47)): bench(b, x, z, 4, 'west', 'dark_oak')
    bench(b, 73, 26, 4, 'east', 'dark_oak')
def court(b): # five works round an empty floor
    b.mesh('head', 33.0, G + .01, 22.6, -90)
    b.fill(55, G, 21, 56, G + 1, 22, 'waxed_oxidized_copper')                                                     # Eight of the Same
    b.fill(31, G, 36, 38, G, 36, 'yellow_concrete')                                                               # Eight, Waiting
    for i in range(3): b.fill(49 + i, G, 36, 49 + i, G + i, 36, 'blue_concrete')                                  # One, Two, Three
    b.fill(55, G, 31, 55, G + 3, 31, 'red_concrete'); b.fill(55, G, 34, 55, G + 3, 34, 'red_concrete'); b.fill(55, G + 4, 31, 55, G + 4, 34, 'red_concrete') # Gate, Shut
def cafe(b):
    b.fill(83, G, 44, 83, G, 51, 'quartz_bricks'); b.fill(85, G, 44, 85, G, 51, 'barrel[facing=up]')
    for x, z in ((68, 50), (73, 50), (78, 50)): b.set(x, G, z, 'birch_fence'); b.set(x, G + 1, z, 'birch_pressure_plate') if False else b.set(x, G + 1, z, 'white_carpet'); b.set(x - 1, G, z, stair('birch', 'west')); b.set(x + 1, G, z, stair('birch', 'east'))
    b.fill(67, G, 57, 71, G + 1, 57, 'bookshelf')
    for x, v in ((68, 'sea'), (70, 'pool')): b.painting(v, x, 7, 57, 'north')
    b.walk(72, 54, 1, 0, 4, 9, G, 'quartz', WHITE)
    for x in range(75, 81): b.set(x, U, 53, 'iron_bars')
    for z in range(53, 58): b.set(74, U, z, 'iron_bars')
def depot(b):
    rows(b, 37, 14, 41, 15, (2, 3, 3), 'oak_planks'); rows(b, 42, 14, 45, 15, (2, 2, 1, 1), 'barrel[facing=up]'); rows(b, 46, 14, 48, 15, (2, 1, 1), 'white_wool'); b.fill(38, G, 14, 40, G, 14, None); b.fill(38, G, 15, 40, G, 15, None) # a crawl through the crates
    b.mesh('wrapped', 50.4, G + .01, 14.7); b.mesh('frame_stack', 31.3, G + .01, 13.4, 90) if False else None
def dock(b):
    b.mesh('van', 81.5, G + .01, 8.2); rows(b, 61, 13, 66, 14, (1, 2, 2), 'oak_planks')
def terrace(b):
    b.fill(66, U, 40, 80, U, 40, leaf('oak'))
    for z in (43, 47, 51, 55): b.fill(61, U, z, 62, U + 1, z + 1, leaf('azalea'))
    for x in (68, 74, 80): b.set(x, U, 47, 'birch_fence'); b.set(x, U + 1, 47, 'white_carpet'); b.set(x - 1, U, 47, stair('birch', 'west')); b.set(x + 1, U, 47, stair('birch', 'east')); b.mesh('parasol_red' if x == 74 else 'parasol_teal', x + .5, U + 1.08, 47.5)
def forecourt(b):
    b.fill(0, 3, 60, 87, 3, 70, 'smooth_sandstone')
    for x0, x1 in ((3, 12), (24, 33), (54, 63)):
        b.fill(x0, 3, 65, x1, 3, 68, 'grass_block')
        for x in range(x0, x1 + 1): b.set(x, G, 68, leaf('oak')); b.set(x, G, 65, 'red_tulip')
    cx, cz = 18, 66
    for x in range(cx - 4, cx + 5):
        for z in range(cz - 3, cz + 4):
            d = math.hypot(x - cx, z - cz)
            if d <= 3.5: b.set(x, 3, z, 'stone_bricks'); b.set(x, G, z, 'stone_bricks' if d > 2.5 else 'water')
    b.fill(cx, G, cz, cx, G + 1, cz, 'stone_bricks')
    for x in (37, 39.4, 48.6, 51): b.mesh('column', x, G + .01, 61.4)
    b.fill(35, 13, 60, 52, 13, 62, 'smooth_sandstone'); b.fill(35, 14, 60, 52, 14, 62, 'cut_sandstone')
    for i in range(9): y = 15 + i // 2; b.fill(35 + i, y, 60, 52 - i, y, 60, 'smooth_sandstone')
    b.text('DO NOT TOUCH', 44, 13.95, 63.1, 0, 1.15, 'bold', '#e8b83a', '#3a2a20', depth=.16)
    for x, n in ((7.5, 'a'), (19.5, 'b')): b.mesh('banner_' + n, x, 11.6, 60.065)
    for x in (6, 27, 55, 68): bench(b, x, 61, 4, 'south', 'dark_oak')
    for x in (2, 14, 22, 34, 53, 65): b.fill(x, G, 63, x, G + 3, 63, 'dark_oak_fence'); b.set(x, G + 4, 63, 'lantern')
    b.walk(73, 60, 1, 0, 4, 9, G, 'sandstone', 'smooth_sandstone'); b.fill(82, G, 60, 85, 12, 63, 'smooth_sandstone'); b.fill(82, 13, 58, 85, 17, 59, None); b.fill(82, 12, 58, 85, 12, 59, 'smooth_sandstone')
    for z in range(60, 64): b.set(86, U, z, 'smooth_sandstone'); 
    for x in range(82, 87): b.set(x, U, 63, 'smooth_sandstone')
    b.set(86, 12, 63, 'smooth_sandstone'); b.fill(86, G, 60, 86, 12, 63, 'smooth_sandstone')
    for x in range(0, 88): b.set(x, G, 70, 'stone_bricks'); b.set(x, G + 1, 70, 'stone_brick_slab')
    for x in (0, 87): b.fill(x, G, 60, x, G + 3, 70, leaf('spruce'))
    for x in (1, 10, 19, 28): b.fill(x, G, 60, x, 13, 60, 'cut_sandstone') if x not in (19, 10) else None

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
    """Frames, a small title sign beside each picture, posts and cords of the ropes at even distances."""
    face = {'south': (0, 0, 1), 'north': (180, 0, -1), 'east': (-90, 1, 0), 'west': (90, -1, 0)}
    for name, f, plane, at, y, w, h, fr in b.frames:
        yaw, ox, oz = face[f]; c = at + w / 2; e = .012 * (ox + oz); b.mesh('frame_%s_%dx%d' % (fr, w, h), *((c, y, plane + e) if oz else (plane + e, y, c)), yaw)
        right = 1 if f in ('south', 'west') else -1; q = plane if (ox + oz) > 0 else plane - 1; t = A.PICS[name][2]; L = ['']
        for word in t.split(' '): L = L[:-1] + [L[-1] + (' ' if L[-1] else '') + word] if len(L[-1]) + len(word) < 14 else L + [word]
        for r in ((at + w + 1, at - 2, at + w, at - 1) if right > 0 else (at - 2, at + w + 1, at - 1, at + w)):
            p, back = ((r, 6, q), (r, 6, q - oz)) if oz else ((q, 6, r), (q - ox, 6, r))
            if p not in b.b and back in b.b and not any(g == f and pl == plane and a2 - .5 < r + 1 and r < a2 + w2 + .5 for n2, g, pl, a2, _, w2, _, k2 in b.frames if n2 != name or k2 == 'gold' or r in (at + w, at - 1) and k2 != 'tape'): b.set(*p, 'birch_wall_sign[facing=%s]' % f, sign(*L[:4])); break
        else: print('no label for', name)
    nodes = set(); cords = []
    for r in b.ropes:
        yaw, ox, oz = face[r['face']]; d = r['plane'] + (ox + oz) * 1.5; a, c = r['a'] + .35, r['b'] - .35
        for o in b.ropes: # meet the strip round the corner in one post
            if o is r or (o['face'] in ('north', 'south')) == bool(oz): continue
            lo, hi = o['from'], o['to']; k, l = (0, 2) if oz else (2, 0)
            if lo[l] < d < hi[l]:
                if lo[k] <= a < hi[k]: a = hi[k]
                if lo[k] < c <= hi[k]: c = lo[k]
        n = max(1, round((c - a) / 7.2)); l = (c - a) / n
        for i in range(n + 1): q = a + i * l; nodes.add((round(q, 2), G + .01, round(d, 2)) if oz else (round(d, 2), G + .01, round(q, 2)))
        for i in range(n): q = a + i * l; cords.append(((q, G + .01, d) if oz else (d, G + .01, q + l), 0 if oz else 90 * -1, round(l * 100)))
    b.cords = sorted({l for _, _, l in cords})
    for p in sorted(nodes): b.mesh('post', *p)
    for p, yaw, l in cords: b.mesh('cord_%d' % l, *p, yaw)
def sign(*l, colour='black'):
    from map import text
    t = text(*l); t['front_text']['color'] = colour; return dict(id='minecraft:sign', **t)


def names(b):
    T = lambda s, x, y, z, yaw, size=.6: b.text(s, x, y, z, yaw, size, 'bold', '#3a3448', None, depth=.12)
    # on the lintels of the portals
    T('BIG DAYS', 31.08, 9.5, 49, -90, .5); T('CAFE', 56.92, 9.5, 49, 90); T('FACES & FIELDS', 31.08, 9.5, 28, -90, .4); T('MODERN', 56.92, 9.5, 28, 90, .55); T('TOWN & PATTERN', 25, 9.5, 19.08, 0, .36)
    b.text('CAFE', 64, 9.5, 61.08, 0, .6, 'bold', '#3a3448', None, depth=.12); b.text('NIGHT SHIFT', 75, 9.5, 14.92, 180, .55, 'marker', '#c8402f', None, depth=.12)

def lights(b, want=8):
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
    for x0, z0, x1, z1, ys in ((2, 18, 27, 37, (7, 10)), (2, 40, 27, 57, (7, 10)), (2, 2, 27, 15, (7, 10)), (60, 18, 85, 37, (7, 10)), (30, 2, 57, 15, (6, 8)), (60, 2, 85, 15, (6, 8)), (60, 40, 85, 57, (6, 8)), (30, 18, 57, 37, (7, 11)), (30, 40, 57, 57, (7, 11, 15, 18))): # whole planes: no spots on walls and ceilings
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for y in ys:
                    v = 14 if ys == (6, 8) else 13
                    if (x, y, z) not in b.b: b.set(x, y, z, 'light[level=%d]' % v); L[x - lo[0], y - lo[1], z - lo[2]] = v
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
    'spawns': {'hiders': [], 'seekers': [spot(x + .5, 4, z + .5, 0) for z in (12, 9) for x in (74, 72, 76, 70)], 'conversions': [spot(74.5, 4, 21.5, 0), spot(71.5, 4, 21.5, 0), spot(77.5, 4, 21.5, 0), spot(55.5, 4, 8.5, 90), spot(53.5, 4, 9.5, 90)]},
    'waiting': box(58, 3, 0, 87, 11, 17),
    'doors': [{'id': 'south_shutter', 'region': box(72, 4, 16, 77, 8, 17), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.iron_door.open'},
              {'id': 'west_shutter', 'region': box(58, 4, 7, 59, 8, 10), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.iron_door.open'}],
    'play': box(1, 3, 1, 86, 24, 69), 'spectate': box(-4, 3, -4, 91, 34, 74), 'protected': []}
HSPAWN = [(44.5, 4, 49.5, 180), (40.5, 4, 48.5, 135), (48.5, 4, 48.5, 225), (44.5, 4, 25.5, 180), (39.5, 4, 30.5, 90), (49.5, 4, 30.5, -90), (20.5, 4, 27.5, 90), (20.5, 4, 24.5, 90), (20.5, 4, 48.5, 90), (20.5, 4, 52.5, 90), (18.5, 4, 8.5, 90), (24.5, 4, 8.5, 90),
          (66.5, 4, 27.5, -90), (69.5, 4, 32.5, -90), (72.5, 4, 48.5, 0), (40.5, 4, 8.5, 90), (44.5, 4, 64.5, 180), (72.5, 13, 44.5, 0)]
def museum():
    R.seed(11); b = Museum()
    for f in (shell, rooms, roofs, windows, doors, pictures, hall, galleries, court, cafe, depot, dock, forecourt, terrace, city, labels, names): f(b)
    b.connect(); lights(b); return b
ROOMS = dict(teal=(2, 18, 27, 37, 4, 12, 'gallery'), oxblood=(2, 40, 27, 57, 4, 12, 'gallery'), mustard=(2, 2, 27, 15, 4, 12, 'gallery'), white=(60, 18, 85, 37, 4, 12, 'gallery'), hall=(30, 40, 57, 57, 4, 20, 'main'), court=(30, 18, 57, 37, 4, 15, 'main'), cafe=(60, 40, 85, 57, 4, 10, 'side'),
             depot=(30, 2, 57, 15, 4, 10, 'main'), dock=(60, 2, 85, 15, 4, 10, 'side'), terrace=(60, 40, 85, 57, 13, 20, 'outdoor'), forecourt=(1, 60, 86, 69, 4, 11, 'outdoor'))
def standing(b, s):
    """A spot lifted onto the carpet that may lie there."""
    import build as B
    x, y, z = s['pos']; n, p = b.get(math.floor(x), math.floor(y), math.floor(z)); t = max((c[4] for c in B.boxes(n, p)), default=0) if n != 'minecraft:air' else 0; assert t < .2, 'spawn in a block: %s %s' % (s, n); return dict(s, pos=[x, y + t, z])
def manifest(b):
    m = json.loads(json.dumps(MAN)); m['spawns']['hiders'] = [standing(b, spot(*s)) for s in HSPAWN]; m['spawns']['seekers'] = [standing(b, s) for s in m['spawns']['seekers']]; m['spawns']['conversions'] = [standing(b, s) for s in m['spawns']['conversions']]; m['safe'] = standing(b, m['safe']); m['dressing'] = {'mobs': b.mobs, 'npcs': b.npcs, 'props': b.props}
    m['_rooms'] = {k: dict(box=[x0, y, z0, x1, t, z1], kind=q) for k, (x0, z0, x1, z1, y, t, q) in ROOMS.items()}; m['scenery'] = b.scenery; m['texts'] = b.texts; m['canvases'] = b.canvases; m['ropes'] = [{'from': r['from'], 'to': r['to']} for r in b.ropes]; return m

VIEWS = {'preview': (26.4, 6.6, 48.9, 2, 8.6, 48.9, 78), 'hall': (44, 6.5, 57, 44, 9.5, 40, 85), 'hall_back': (44, 6.5, 41, 44, 11, 58, 90), 'axis': (84.5, 6.6, 28, 40, 6.6, 28, 60), 'teal': (26.5, 6.6, 28, 2, 7, 28, 80), 'teal_back': (4, 6.6, 22, 27, 6.6, 34, 85), 'teal_side': (24, 6.6, 34, 8, 6.8, 18, 80),
         'oxblood': (26.5, 6.6, 49, 2, 7.6, 49, 80), 'oxblood_back': (4, 6.6, 44, 26, 6.6, 55, 85), 'mustard': (26.5, 6.6, 9, 2, 7, 9, 80), 'mustard_back': (4.2, 6.6, 12, 24, 6.8, 4, 85), 'white': (61.5, 6.6, 28, 86, 7.4, 28, 80), 'white_back': (83.5, 6.6, 22, 64, 6.6, 36, 85), 'court': (44, 6.6, 37, 44, 8, 18, 85), 'court_back': (36, 6.6, 20.5, 52, 6.6, 37, 85),
         'cafe': (61.5, 6.6, 48.5, 84, 6.4, 46, 85), 'cafe_back': (84, 6.6, 42.5, 62, 6, 56, 85), 'depot': (31, 6.6, 8.5, 57, 6.2, 10, 85), 'depot_back': (56, 6.6, 6, 31, 6.4, 9, 85), 'dock': (62, 6.6, 5, 80, 5.6, 12, 85), 'terrace': (83.5, 15.6, 52, 62, 14, 44, 85), 'forecourt': (4, 6.6, 62.5, 60, 7.5, 63, 80), 'front': (44, 6.6, 82, 44, 12, 58, 80), 'overview': (120, 62, 118, 44, 6, 36, 42)}
def scene(b, people=True):
    import render; s = render.Scene().add(b)
    for e in b.props + b.mobs + b.npcs: s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {}))
    s.soup.all(dict(manifest(b), ropes=[])) # the posts and cords are meshes already
    return s
def look(d, views, size=(960, 540)):
    b = museum(); s = scene(b); s.shoot([('%s/%s.png' % (d, v), VIEWS[v], None) for v in views if v in VIEWS], size, MAN['time'])
    if 'plan' in views: s.plan(d + '/plan.png', 8, (1160, 970)); s.plan(d + '/plan_up.png', 17, (1160, 970))
def reachable(b, w, h, start=(44.5, 4., 48.5)):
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
    for n, (x0, z0, x1, z1, y, _, _) in ROOMS.items():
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
