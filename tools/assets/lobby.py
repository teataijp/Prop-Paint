#!/usr/bin/env python3
"""The artist's desk: a giant's drawing table in the corner of a studio, seen by players the size of a pencil eraser.
  lobby.py                      writes src/main/resources/data/paintedprophunt/desk (structure pieces and desk.json)
  lobby.py look DIR [view ...]  renders design views into DIR (all without names). --half = half the size, --sun = with cast shadows, --boards=DIR = with the lettering BoardsTest wrote
x runs east, z south. The desk top is the block layer y = 20, feet stand at y = 21, the room's floor is y = 0. North and west the desk
touches the studio walls; south and east it ends in the pencil railing. The walk: book stack (spawn) > ribbon > ruler > gallery, panel, practice."""
import functools, json, math, os, random, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path.insert(0, ROOT + '/tools/preview'); sys.path.insert(0, HERE)
from build import Build, DIR, parse
OUT = ROOT + '/src/main/resources/data/paintedprophunt/desk'
R = random.Random(11)
X1, Z1, TOP = 103, 69, 20             # last column, row and layer of the desk top
RX0, RX1, RZ0, RZ1, RY = -3, 124, -3, 100, 72   # room, walls included
F = TOP + 1                           # feet level

# ---------------------------------------------------------------- tools
class Art(Build):
    """Build that takes functions of the position as material and remembers parsed states."""
    seen = {}
    def set(self, x, y, z, s, nbt=None):
        if callable(s): s = s(x, y, z)
        if s is None: self.b.pop((x, y, z), None); return
        if s not in self.seen: self.seen[s] = parse(s)
        self.b[(x, y, z)] = self.seen[s]
@functools.lru_cache(None)
def h3(x, y, z, s=0):
    n = (x * 374761393 + y * 668265263 + z * 2147483647 + s * 1274126177) & 0xffffffff; n = (n ^ (n >> 13)) * 1274126177 & 0xffffffff; return ((n ^ (n >> 16)) & 0xffff) / 65535
def noise(x, y, z=0., s=0):
    """Smooth value noise, 0..1."""
    a, b, c = math.floor(x), math.floor(y), math.floor(z); f = [t * t * (3 - 2 * t) for t in (x - a, y - b, z - c)]; v = 0
    for i in (0, 1):
        for j in (0, 1):
            for k in (0, 1): v += h3(a + i, b + j, c + k, s) * (f[0] if i else 1 - f[0]) * (f[1] if j else 1 - f[1]) * (f[2] if k else 1 - f[2])
    return v
def ramp(v, *blocks):
    """v 0..1 picks from a gradient of blocks."""
    return blocks[max(0, min(len(blocks) - 1, int(v * len(blocks))))]
def dither(v, x, y, z, *blocks, amount=.9):
    """Gradient with broken edges, so tones melt into each other."""
    return ramp(v + (h3(x, y, z, 5) - .5) * amount / len(blocks), *blocks)
def solid(b, lo, hi, inside, mat, keep=False):
    for x in range(math.floor(lo[0]), math.ceil(hi[0]) + 1):
        for y in range(math.floor(lo[1]), math.ceil(hi[1]) + 1):
            for z in range(math.floor(lo[2]), math.ceil(hi[2]) + 1):
                if (not keep or (x, y, z) not in b.b) and inside(x, y, z):
                    m = mat(x, y, z) if callable(mat) else mat
                    b.set(x, y, z, m)
def tube(b, p, q, r, mat, r2=None):
    """Round bar from p to q."""
    d = [q[i] - p[i] for i in range(3)]; L = sum(v * v for v in d); r2 = r if r2 is None else r2; m = max(r, r2) + 1
    def ins(x, y, z):
        t = sum((c - p[i]) * d[i] for i, c in enumerate((x, y, z))) / L
        if t < -.001 or t > 1.001: return False
        return sum((c - p[i] - d[i] * t) ** 2 for i, c in enumerate((x, y, z))) <= (r + (r2 - r) * t) ** 2
    solid(b, [min(p[i], q[i]) - m for i in range(3)], [max(p[i], q[i]) + m for i in range(3)], ins, mat)
def pixels(b, art, colours, at):
    """Rows of letters; at(column, row) gives the block position. A blank keeps what is there."""
    for r, l in enumerate(art):
        for c, k in enumerate(l):
            if k in colours: b.set(*at(c, r), colours[k])
DIGITS = {'0': ['###', '#.#', '#.#', '#.#', '###'], '1': ['.#.', '##.', '.#.', '.#.', '###'], '2': ['###', '..#', '###', '#..', '###'], '3': ['###', '..#', '.##', '..#', '###'], '4': ['#.#', '#.#', '###', '..#', '..#'],
          '5': ['###', '#..', '###', '..#', '###'], '6': ['###', '#..', '###', '#.#', '###'], '7': ['###', '..#', '.#.', '.#.', '.#.']}
PAPER = lambda x, y, z: 'smooth_quartz' if h3(x, y, z) > .15 else 'quartz_block'
CORAL = ['red_concrete', 'red_concrete_powder', 'red_terracotta']
METAL = lambda x, y, z: ramp(noise(x / 3, y / 3, z / 3, 4), 'light_gray_concrete', 'light_gray_concrete_powder', 'light_gray_wool', 'clay', 'light_gray_concrete_powder')

# ---------------------------------------------------------------- room and desk
def room(b):
    def wall(u, y, depth):
        """Teal wallpaper with pale sprigs over a dark dado, u along the wall."""
        if y >= RY - 1: return 'stripped_birch_log[axis=x]' if y == RY else 'smooth_sandstone'
        if y == RY - 2: return 'stripped_birch_log[axis=x]'
        if y < 3: return 'dark_oak_planks'
        if y in (16, 17): return 'stripped_spruce_log[axis=x]' if y == 17 else 'dark_oak_planks'
        if y < 16: return 'spruce_planks' if u % 8 else 'dark_oak_planks'
        k, r = u % 10, (y + (5 if (u // 10) % 2 else 0)) % 10
        if (k, r) in ((5, 5),): return 'yellow_terracotta'
        if (k, r) in ((5, 6), (5, 4), (4, 5), (6, 5)): return 'cyan_concrete_powder'
        return 'cyan_concrete' if k in (0, 9) or h3(u, y, depth) > .97 else 'cyan_wool'
    ax = lambda s, a: s.replace('axis=x', 'axis=' + a)
    for x in range(RX0, RX1 + 1):
        for y in range(0, RY + 1): b.set(x, y, RZ0 + 1, wall(x + 3, y, 0)); b.set(x, y, RZ1, wall(x + 3, y, 7))
    for z in range(RZ0 + 1, RZ1 + 1):
        for y in range(0, RY + 1): b.set(RX0 + 1, y, z, ax(wall(z + 3, y, 11), 'z')); b.set(RX1, y, z, ax(wall(z + 3, y, 19), 'z'))
    # floor boards run north to south, a round rug under the chair
    for x in range(RX0 + 1, RX1 + 1):
        for z in range(RZ0 + 1, RZ1 + 1):
            if x < X1 - 6 and z < Z1 - 6 and x > 6: continue                       # hidden under the drawers
            d = math.hypot(x - 52, z - 84); s = 'spruce_planks' if (x // 5) % 2 else 'stripped_spruce_log[axis=z]'
            if x % 5 == 0: s = 'dark_oak_planks'
            if d < 34: s = ramp((d % 9) / 9, 'white_terracotta', 'white_terracotta', 'white_terracotta', 'yellow_terracotta', 'orange_terracotta', 'red_terracotta', 'red_terracotta', 'orange_terracotta', 'white_terracotta')
            b.set(x, 0, z, s)

def roof(b):
    """Glazing bars of the studio's glass roof; the panes are left out."""
    for x in range(18, RX1, 21): b.fill(x, RY - 1, RZ0 + 1, x + 1, RY, RZ1, 'stripped_birch_log[axis=z]')
    for z in range(16, RZ1, 21): b.fill(RX0 + 1, RY, z, RX1, RY, z, 'stripped_birch_log[axis=x]')
def clock(b, cx=100, cy=46, z=RZ1 - 1):
    d = lambda x, y: math.hypot(x - cx, y - cy)
    solid(b, (cx - 12, cy - 12, z), (cx + 12, cy + 12, z), lambda x, y, q: d(x, y) < 11.4, lambda x, y, q: 'red_concrete' if d(x, y) > 9.6 else 'white_concrete' if d(x, y) > 8.9 else 'smooth_quartz')
    for i in range(12): a = i * math.pi / 6; b.set(round(cx + math.sin(a) * 8), round(cy + math.cos(a) * 8), z, 'gray_concrete')
    for l, a, c in ((5, -.95, 'gray_concrete'), (7, .1, 'black_concrete')): # hands, as seen from the desk east is on the left
        for k in range(l * 2): b.set(round(cx - math.sin(a) * k / 2), round(cy + math.cos(a) * k / 2), z - 1, c)
    b.set(cx, cy, z - 1, 'red_concrete')

def grain(x, z, seed):
    """Tone of the giant's board at a place: long streaks, a few knots."""
    v = noise(x / 17, z / 1.4, seed, 1) * .62 + noise(x / 6, z / 1.1, seed, 2) * .38
    return v
def desk(b):
    W = ('stripped_spruce_log[axis=x]', 'oak_planks', 'stripped_jungle_log[axis=x]', 'stripped_jungle_log[axis=x]', 'stripped_jungle_log[axis=x]', 'stripped_oak_log[axis=x]', 'stripped_oak_log[axis=x]')
    def top(x, y, z):
        i, f = divmod(z, 14); joint = {0: 41, 1: 77, 2: 25, 3: 63, 4: 90}.get(i, 50)
        if f == 0 or x == joint: return 'spruce_planks'
        v = grain(x + i * 31, z, i * 7) + (.04 if x > joint else -.02)
        return dither((v - .24) / .5, x, 0, z, *W, amount=.25)
    b.fill(0, TOP, 0, X1, TOP, Z1, top)
    b.fill(0, TOP - 3, Z1, X1, TOP - 1, Z1, 'jungle_planks'); b.fill(X1, TOP - 3, 0, X1, TOP - 1, Z1, 'jungle_planks')
    b.fill(0, TOP - 1, 0, X1, TOP - 1, Z1, 'spruce_planks', True)
    b.fill(-1, TOP, -1, X1, TOP, -1, 'spruce_planks'); b.fill(-1, TOP, 0, -1, TOP, Z1, 'spruce_planks')   # up to the walls
    for x in range(X1 + 1): b.set(x, TOP - 4, Z1, 'spruce_stairs[facing=north,half=top]')
    for z in range(Z1 + 1): b.set(X1, TOP - 4, z, 'spruce_stairs[facing=west,half=top]')
    # drawers with brass knobs under the front edge, a leg at the right
    b.walls(6, 1, 6, X1 - 6, TOP - 4, Z1 - 3, lambda x, y, z: 'spruce_planks')
    for i in range(3):
        a = 9 + i * 30; b.fill(a, 5, Z1 - 2, a + 25, 14, Z1 - 2, lambda x, y, z: 'stripped_jungle_log[axis=x]' if (y + x // 9) % 4 else 'jungle_planks')
        solid(b, (a + 10, 7, Z1 - 1), (a + 15, 12, Z1), lambda x, y, z: math.hypot(x - a - 12.5, y - 9.5) < (2.6 if z == Z1 - 1 else 1.6), 'waxed_copper_block' if False else 'yellow_terracotta')

def window(b):
    """Tall studio window in the north wall, a deep sill with a plant, sky behind."""
    x0, x1, y0, y1, z = 6, 45, 34, 66, RZ0 + 1
    b.fill(x0 - 2, y0 - 2, z, x1 + 2, y1 + 2, z, 'white_concrete'); b.fill(x0, y0, z, x1, y1, z, None)
    for x in (x0 + 12, x0 + 13, x0 + 26, x0 + 27): b.fill(x, y0, z, x, y1, z, 'white_concrete')
    for y in (y0 + 11, y0 + 22): b.fill(x0, y, z, x1, y, z, 'white_concrete')
    b.fill(x0 - 3, y1 + 1, z + 1, x1 + 3, y1 + 2, z + 1, 'smooth_quartz'); b.fill(x0 - 3, y0 - 2, z + 1, x1 + 3, y0 - 2, z + 2, 'smooth_quartz'); b.fill(x0 - 3, y0 - 1, z + 1, x1 + 3, y0 - 1, z + 3, 'smooth_quartz_slab')
    for i in list(range(x0 - 7, x0 + 2)) + list(range(x1 - 1, x1 + 8)):   # curtains
        for y in range(y0 - 5, y1 + 4): b.set(i, y, z + 1 + (i // 2) % 2, 'white_wool' if (i % 4) < 2 else 'yellow_terracotta' if False else 'white_terracotta')
    b.fill(x0 - 9, y1 + 4, z + 2, x1 + 9, y1 + 4, z + 2, 'stripped_dark_oak_log[axis=x]')
    # outside: hills and the crowns of two trees
    for x in range(x0 - 14, x1 + 26):
        t = 37 + 5 * math.sin(x / 9) + 2 * math.sin(x / 3.7); u = 45 + 4 * math.sin(x / 13 + 2)
        for y in range(28, int(t)): b.set(x, y, z - 6, dither((y - 28) / 14, x, y, 0, 'green_concrete_powder', 'lime_terracotta', 'lime_concrete_powder'))
        for y in range(28, int(u)): b.set(x, y, z - 10, dither((y - 34) / 12, x, y, 0, 'cyan_concrete_powder', 'light_blue_concrete_powder', 'light_blue_concrete_powder'))
    for cx, cy, r, i in ((x0 + 5, 47, 7, 1), (x0 + 10, 42, 6, 2), (x1 + 1, 43, 8, 3), (x1 + 8, 50, 8, 4)):
        solid(b, (cx - r - 1, cy - r - 1, z - 5), (cx + r + 1, cy + r + 1, z - 3), lambda x, y, q: math.hypot(x - cx, y - cy) + (z - 3 - q) * -.8 < r - 1 + noise(x / 2, y / 2, q, i) * 2, lambda x, y, q: 'flowering_azalea_leaves[persistent=true]' if h3(x, y, q) > .86 else 'azalea_leaves[persistent=true]' if noise(x / 2, y / 2, 0, i) > .45 else 'moss_block')
    # flower pot on the sill
    px = 39; solid(b, (px - 4, y0, z + 1), (px + 4, y0 + 7, z + 3), lambda x, y, q: abs(x - px) <= 2 + (y - y0) // 3 or y >= y0 + 6 and abs(x - px) <= 4, lambda x, y, q: 'orange_terracotta' if y < y0 + 6 else 'terracotta')
    for a, l in ((-.9, 11), (-.35, 15), (.2, 13), (.75, 14), (1.2, 9)):
        for k in range(l * 2):
            t = k / l / 2; x, y = px + math.sin(a) * l * t * (1 + t * .5), y0 + 8 + math.cos(a * .8) * l * t
            for w in range(-1 if .2 < t < .85 else 0, 2 if .15 < t < .9 else 1): b.set(round(x + w), round(y), z + 2 + (k // 5) % 2, 'lime_concrete' if w == 0 else 'green_concrete_powder' if w > 0 else 'lime_concrete_powder')

# ---------------------------------------------------------------- props on the desk
def book(b, x0, y0, z0, x1, z1, h, cover, dark, band=None, spine='west'):
    """Closed book lying flat: cover boards, page block set in on three sides, a rounded spine."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(y0, y0 + h):
                edge_n, edge_s, e, w = z == z0, z == z1, x == x1, x == x0
                board = y in (y0, y0 + h - 1); sp = {'west': w, 'east': e, 'north': edge_n, 'south': edge_s}[spine]
                if board or sp: b.set(x, y, z, cover if not (band and spine in ('west', 'east') and (z - z0) % 9 in (3, 4) and sp) else band)
                elif not (edge_n or edge_s or e or w): b.set(x, y, z, 'smooth_quartz' if (y - y0) % 2 else 'quartz_bricks')
    for x in range(x0 + 2, x1 - 1):
        for z in range(z0 + 2, z1 - 1):
            if x in (x0 + 3, x1 - 3) and z0 + 3 <= z <= z1 - 3 or z in (z0 + 3, z1 - 3) and x0 + 3 <= x <= x1 - 3: b.set(x, y0 + h - 1, z, dark)

def books(b):
    book(b, -1, F, 44, 29, 67, 4, 'blue_concrete', 'blue_concrete_powder', 'yellow_concrete')
    book(b, -1, F + 4, 48, 23, 67, 4, 'orange_concrete', 'orange_concrete_powder', 'white_concrete')
    # ribbon: a bookmark hanging out of the stack, the way down
    for i, (x, y) in enumerate([(24, F + 7), (25, F + 6), (26, F + 5), (27, F + 4), (30, F + 3), (31, F + 2), (32, F + 1), (33, F)]):
        for z in range(52, 57): b.set(x, y, z, 'mangrove_stairs[facing=west]')
        if x < 30: b.fill(x, F + 4, 52, x, y - 1, 56, 'red_terracotta')
        else: b.fill(x, F, 52, x, y - 1, 56, 'red_terracotta')
    for x in range(16, 24): b.fill(x, F + 7, 52, x, F + 7, 56, 'red_concrete')
    b.fill(28, F + 3, 52, 29, F + 3, 56, 'red_concrete')

def ruler(b):
    x0, x1, z0, z1 = 35, 100, 49, 58
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if z in (z0, z1): b.set(x, F, z, 'birch_slab'); continue
            n = x - x0; s = 'birch_planks' if noise(x / 9, z / 1.5, 2, 6) < .3 else 'stripped_birch_log[axis=x]'
            if n % 10 == 5 and z >= z1 - 5 or n % 5 == 0 and z >= z1 - 3 or n % 2 == 1 and z == z1 - 1: s = 'dark_oak_planks'
            b.set(x, F, z, s)
    for i in range(6): pixels(b, DIGITS[str(i + 1)], {'#': 'black_terracotta'}, lambda c, r, i=i: (x0 + 12 + i * 10 - r, F, z0 + 2 + c))   # read while walking east
    for z in range(z0 + 1, z1): b.set(x0 - 1, F, z, 'birch_slab'); b.set(x1 + 1, F, z, 'birch_slab')

GALLERY = 12
LIDS = ['red', 'orange', 'yellow', 'lime', 'cyan', 'light_blue', 'blue', 'purple', 'magenta', 'pink', 'red', 'orange']
def gallery_x(i): return 39 + i * 5
def gallery(b):
    """Paint pots along the edge, one work on every lid."""
    for i in range(GALLERY):
        x = gallery_x(i); b.fill(x - 1, F, 61, x + 1, F, 63, 'smooth_quartz'); b.fill(x - 1, F + 1, 61, x + 1, F + 1, 63, LIDS[i] + '_concrete')

PAGE = {'page_next': (97, 'lime'), 'page_prev': (99, 'light_blue')}   # seen from the ruler, looking south
def turners(b):
    for x, c in PAGE.values(): b.set(x, F, 62, 'smooth_quartz'); b.set(x, F + 1, 62, c + '_concrete')

def pencil(b, a, z, n, col, dark, axis='x', flip=False):
    """Lying pencil, 2 x 2: eraser, ferrule, painted body, cut wood, lead. a..a+n along the axis."""
    for i in range(n):
        k = n - 1 - i if flip else i
        s = 'pink_concrete' if k < 2 else METAL if k < 4 else None if k < n - 4 else 'stripped_birch_log[axis=%s]' % axis if k < n - 1 else 'black_concrete'
        for u in (0, 1):
            for y in (0, 1):
                if k >= n - 2 and (u, y) != (0, 0): continue
                if k == n - 3 and (u, y) == (1, 1): continue
                m = s or (col if y else dark); p = (a + i, F + y, z + u) if axis == 'x' else (z + u, F + y, a + i)
                b.set(*p, m(*p) if callable(m) else m)

def railing(b):
    for a, n, c, d, f in ((1, 27, 'yellow_concrete', 'yellow_terracotta', False), (30, 24, 'red_concrete', 'red_terracotta', True), (56, 24, 'lime_concrete', 'green_concrete_powder', False), (82, 20, 'light_blue_concrete', 'blue_concrete_powder', True)): pencil(b, a, 67, n, c, d, 'x', f)
    for a, n, c, d, f in ((2, 21, 'orange_concrete', 'orange_terracotta', True), (24, 21, 'magenta_concrete', 'purple_concrete_powder', False), (46, 20, 'yellow_concrete', 'yellow_terracotta', True)): pencil(b, a, 101, n, c, d, 'z', f)

SX, SZ = 58, 18            # spine of the standing sketchbook
def sketchbook(b):
    """Open sketchbook standing like a screen: the left leaf faces south, the right leaf west. The round button at its foot opens the host panel."""
    h = 23
    for x in range(SX - 21, SX):
        for y in range(F, F + h):
            b.set(x, y, SZ - 1, 'blue_concrete' if (x + y) % 7 else 'blue_concrete_powder')
            if x > SX - 21 and y < F + h - 1: b.set(x, y, SZ, PAPER if y > F else 'blue_concrete')
    for z in range(SZ + 1, SZ + 22):
        for y in range(F, F + h):
            b.set(SX + 1, y, z, 'blue_concrete' if (z + y) % 7 else 'blue_concrete_powder')
            if z < SZ + 21 and y < F + h - 1: b.set(SX, y, z, PAPER if y > F else 'blue_concrete')
    for y in range(F, F + h):
        b.set(SX, y, SZ, 'gray_concrete' if y % 3 else 'light_gray_concrete')
        if y % 3 == 1: b.set(SX + 1, y, SZ - 1, 'light_gray_concrete'); b.set(SX, y, SZ - 1, 'light_gray_concrete'); b.set(SX + 1, y, SZ, 'light_gray_concrete'); b.set(SX - 1, y, SZ, 'light_gray_concrete'); b.set(SX, y, SZ + 1, 'light_gray_concrete')
    # the button
    cx, cz = 47, 29
    solid(b, (cx - 5, F, cz - 5), (cx + 5, F, cz + 5), lambda x, y, z: math.hypot(x - cx, z - cz) < 4.7, lambda x, y, z: 'yellow_concrete' if math.hypot(x - cx, z - cz) < 3.6 else 'smooth_stone_slab')
    solid(b, (cx - 3, F + 1, cz - 3), (cx + 3, F + 1, cz + 3), lambda x, y, z: math.hypot(x - cx, z - cz) < 2.6, 'red_concrete')

def tin(b, cx=22, cz=11):
    """Open paint tin, pink paint running down the front, a loaded brush across the rim."""
    r, h = 7.4, 15; d = lambda x, z: math.hypot(x - cx, z - cz)
    def side(x, y, z):
        k = y - F
        if k in (0, h - 1): return 'light_gray_concrete'
        if k in (1, h - 2): return 'gray_concrete'
        if 3 <= k <= h - 5: return 'white_concrete' if not 5 <= k <= h - 7 else 'orange_concrete'
        return METAL(x, y, z)
    solid(b, (cx - 9, F, cz - 9), (cx + 9, F + h - 1, cz + 9), lambda x, y, z: r - 1.2 < d(x, z) <= r or (y == F or y == F + h - 3) and d(x, z) <= r, lambda x, y, z: side(x, y, z) if d(x, z) > r - 1.2 else 'pink_concrete' if noise(x / 3, z / 3, 0, 8) > .4 else 'pink_concrete_powder')
    solid(b, (cx - 9, F, cz - 9), (cx + 9, F + h - 4, cz + 9), lambda x, y, z: d(x, z) <= r - 1.2, 'pink_concrete', True)
    P = lambda x, y, z: 'pink_concrete' if x % 4 != 1 or y > 11 else 'pink_concrete_powder'
    for x in range(cx - 5, cx + 6):   # the run
        n = [2, 6, 3, 1, 4, 11, 15, 15, 8, 2, 6][x - cx + 5]; z = max(q for q in range(cz, cz + 9) if d(x, q) <= r)
        b.set(x, F + h, z, 'pink_carpet'); [b.set(x, F + h - 1 - k, z + (1 if k else 0), P(x, k, z)) for k in range(n)]; b.set(x, F + h - 1, z, P(x, 0, z))
    solid(b, (cx - 9, TOP, cz + 6), (cx + 9, TOP, cz + 15), lambda x, y, z: ((x - cx - 1) / 7.5) ** 2 + ((z - cz - 9) / 4.6) ** 2 < 1 + noise(x / 2, z / 2, 0, 2) * .7 - .35, lambda x, y, z: 'pink_concrete_powder' if noise(x / 2, z / 1.2, 3, 2) > .72 else 'pink_concrete')
    # brush
    y = F + h
    for x in range(cx - 13, cx + 22):
        k = x - cx
        for dy in (0, 1):
            for dz in (-1, 0, 1):
                if k < -6:
                    if abs(dz) + dy < (2.5 if k > -11 else 1.5): b.set(x, y + dy, cz + dz, 'pink_concrete' if k < -8 + dy else 'white_terracotta')
                elif k < 0: b.set(x, y + dy, cz + dz, METAL(x, y, dz))
                elif (abs(dz) + dy < 2 if 3 < k < 15 else dz == 0 and dy == 0 or k < 4 and dy == 0): b.set(x, y + dy, cz + dz, 'red_concrete' if k < 17 else 'yellow_concrete')

def mug(b, cx=87, cz=21):
    r, h = 8.4, 16; d = lambda x, z: math.hypot(x - cx, z - cz)
    def glaze(x, y, z):
        k = y - F; a = math.atan2(z - cz, x - cx)
        if k > h - 5 + 1.3 * math.sin(a * 5) + .8 * math.sin(a * 3 + 1): return 'white_concrete'
        return dither(k / h, x, y, z, 'light_blue_concrete', 'light_blue_concrete', 'light_blue_concrete', 'light_blue_concrete_powder')
    solid(b, (cx - 9, F, cz - 9), (cx + 9, F + h - 1, cz + 9), lambda x, y, z: r - 1.4 < d(x, z) <= r - (.5 if y == F else 0) or y == F and d(x, z) < r - .5, glaze)
    solid(b, (cx - 9, F + h - 4, cz - 9), (cx + 9, F + h - 4, cz + 9), lambda x, y, z: d(x, z) <= r - 1.4, lambda x, y, z: ramp((math.sin(d(x, z) * 1.3 + math.atan2(z - cz, x - cx)) + 1) / 2 * .99, 'brown_terracotta', 'brown_terracotta', 'brown_concrete', 'brown_concrete_powder', 'brown_mushroom_block'))
    solid(b, (cx - 9, F, cz - 9), (cx + 9, F + h - 5, cz + 9), lambda x, y, z: d(x, z) <= r - 1.4, 'brown_terracotta', True)
    # handle towards the walk
    solid(b, (cx - 1, F + 2, cz + 7), (cx + 1, F + 13, cz + 15), lambda x, y, z: 3.1 < math.hypot((y - F - 7.5), (z - cz - 8.2)) <= 5.4 and z > cz + 7.5 and abs(x - cx) <= 1, 'light_blue_concrete')
    ring(b, 74, 24, 7.6)
def ring(b, cx, cz, r):
    for x in range(cx - 9, cx + 10):
        for z in range(cz - 9, cz + 10):
            q = abs(math.hypot(x - cx, z - cz) - r); a = noise(x / 3, z / 3, 1, 4)
            if q < .55 + a * .5 - .2 and a > .18 and 0 <= x <= X1: b.set(x, TOP, z, 'brown_concrete' if q < .4 else 'spruce_planks')

PANS = ['red', 'orange', 'yellow', 'lime', 'cyan', 'blue', 'purple', 'magenta']
def tray(b):
    """Watercolour box: black tin, white enamel, eight wells in two rows, the lid open behind with trial strokes."""
    x0, x1, z0, z1 = 64, 98, 35, 46
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            rim = x in (x0, x1) or z in (z0, z1); b.set(x, F, z, 'gray_concrete' if rim else 'white_concrete')
            if rim: b.set(x, F + 1, z, 'smooth_stone_slab' if False else 'polished_blackstone_slab')
    for i, c in enumerate(PANS):
        a, z = x0 + 2 + (i % 4) * 8, z0 + 2 + (i // 4) * 5
        for x in range(a, a + 7):
            for q in range(z, z + 4):
                e = x in (a, a + 6) or q in (z, z + 3)
                b.set(x, F, q, 'smooth_quartz' if e else c + ('_concrete' if noise(x / 1.7, q / 1.7, i, 6) > .42 else '_concrete_powder'))
                if e: b.set(x, F + 1, q, 'smooth_quartz_slab')
    for x in range(x0, x1 + 1):                        # lid
        for y in range(F, F + 9):
            rim = x in (x0, x1) or y == F + 8; b.set(x, y, z0 - 1, 'gray_concrete' if rim else 'white_concrete')
    for i, c in enumerate(['cyan', 'light_blue', 'magenta', 'orange', 'yellow', 'lime']):
        px, py = x0 + 4 + i * 5, F + 3 + (i * 2) % 3
        solid(b, (px - 4, F + 1, z0 - 1), (px + 4, F + 7, z0 - 1), lambda x, y, z: ((x - px) / 2.9) ** 2 + ((y - py) / 1.8) ** 2 < .75 + noise(x / 1.5, y / 1.5, i, 7) * .6 and x0 < x < x1, lambda x, y, z: c + ('_concrete_powder' if h3(x, y, i) > .3 else '_wool'))

def cup(b, cx=73, cz=8):
    """Pencil cup, a skyline of tall pencils behind the sketchbook."""
    r, h = 6.4, 14; d = lambda x, z: math.hypot(x - cx, z - cz)
    solid(b, (cx - 7, F, cz - 7), (cx + 7, F + h - 1, cz + 7), lambda x, y, z: r - 1.3 < d(x, z) <= r or y == F and d(x, z) <= r, lambda x, y, z: 'white_terracotta' if (y - F + (x + z) // 3) % 6 < 2 else 'light_blue_terracotta')
    solid(b, (cx - 7, F, cz - 7), (cx + 7, F + h - 4, cz + 7), lambda x, y, z: d(x, z) <= r - 1.3, 'gray_concrete', True)
    for dx, dz, top, c, k in ((-3, -2, 36, 'yellow', 0), (0, 2, 31, 'red', 0), (3, -2, 40, 'lime', 0), (0, -3, 27, 'light_blue', 1), (-3, 2, 24, 'magenta', 1), (3, 2, 29, 'white', 2)):
        x, z = cx + dx, cz + dz
        for y in range(F + 1, F + top):
            q = F + top - 1 - y
            for u in (0, 1):
                for v in (0, 1):
                    if k == 0:
                        if q == 0 and (u or v): continue
                        s = 'black_concrete' if q < 2 else 'stripped_birch_log' if q < 5 else c + ('_concrete' if u == v else '_terracotta' if c != 'light_blue' else '_concrete_powder')
                        if q < 3 and (u and v): continue
                    elif k == 1: s = 'pink_concrete' if q < 2 else METAL(x, y, z) if q < 4 else c + '_concrete'
                    else: s = 'white_terracotta' if 0 < q < 6 else 'brown_terracotta' if q == 0 else METAL(x, y, z) if q < 9 else 'oak_planks'
                    b.set(x + u, y, z + v, s)

def lamp(b):
    """Red desk lamp in the corner, its head over the sketchbook."""
    bx, bz = 96, 8; red = lambda x, y, z: 'red_concrete' if noise(x / 4, y / 4, z / 4, 3) > .3 else 'red_concrete_powder'; steel = lambda x, y, z: 'light_gray_concrete' if (x + y + z) % 5 else 'white_concrete'
    solid(b, (bx - 7, F, bz - 7), (bx + 7, F + 2, bz + 7), lambda x, y, z: math.hypot(x - bx, z - bz) <= (6.6, 6.0, 4.2)[y - F], red)
    tube(b, (bx, F + 2, bz), (91, 51, 8), 1.1, steel); tube(b, (91, 51, 8), (59, 61, 17), 1.1, steel); solid(b, (89, 49, 6), (93, 53, 10), lambda x, y, z: math.dist((x, y, z), (91, 51, 8)) < 2.4, red)
    hx, hy, hz = 53, 50, 21
    def cone(x, y, z):
        r = 9.2 - (y - hy) * .62; q = math.hypot(x - hx, z - hz); return r - 1.35 < q <= r if y < hy + 11 else q <= r
    solid(b, (hx - 10, hy, hz - 10), (hx + 10, hy + 12, hz + 10), cone, red)
    tube(b, (58, 61, 18), (hx, hy + 11, hz), 1.6, steel)
    solid(b, (hx - 4, hy + 2, hz - 4), (hx + 4, hy + 8, hz + 4), lambda x, y, z: math.dist((x, y, z), (hx, hy + 5, hz)) < 3.3, lambda x, y, z: 'ochre_froglight')
    for y in (F + 2, F + 8, F + 14, F + 20): b.set(54, y, 22, 'light[level=15]')
    solid(b, (hx - 2, hy + 8, hz - 2), (hx + 2, hy + 11, hz + 2), lambda x, y, z: math.hypot(x - hx, z - hz) < 1.6, 'light_gray_concrete')

def tape(b, cx=42, cz=8):
    """Roll of masking tape on its edge, the end stuck to the desk."""
    r = 7.2
    solid(b, (cx - 8, F, cz - 2), (cx + 8, F + 15, cz + 2), lambda x, y, z: 4.2 < math.hypot(x - cx, y - F - 6.7) <= r + .3, lambda x, y, z: 'brown_mushroom_block' if math.hypot(x - cx, y - F - 6.7) < 5.3 else 'cyan_concrete' if abs(z - cz) == 1 else 'white_concrete')

def crumple(b, cx, cy, cz, r, s):
    solid(b, (cx - r - 1, cy, cz - r - 1), (cx + r + 1, cy + 2 * r + 1, cz + r + 1), lambda x, y, z: math.dist((x, y, z), (cx, cy + r - .6, cz)) < r - 1 + noise(x / 1.6, y / 1.6, z / 1.6, s) * 1.9, lambda x, y, z: ramp(noise(x / 1.3, y / 1.3, z / 1.3, s + 1), 'light_gray_wool', 'white_wool', 'white_concrete', 'snow_block', 'white_concrete', 'white_wool'))

def bell(b, cx=38, cz=43):
    """Reception bell for the trial taunts, on a yellow sticky note."""
    for x in range(cx - 5, cx + 6):
        for z in range(cz - 5, cz + 5): b.set(x, TOP, z, 'yellow_concrete' if not (x > cx + 2 and z > cz + 1 and x + z > cx + cz + 8) else 'yellow_terracotta')
    d = lambda x, z: math.hypot(x - cx, z - cz)
    solid(b, (cx - 5, F, cz - 5), (cx + 5, F, cz + 5), lambda x, y, z: d(x, z) < 4.3, 'gray_concrete')
    for y, r in ((F + 1, 3.7), (F + 2, 3.2), (F + 3, 2.3)): solid(b, (cx - 5, y, cz - 5), (cx + 5, y, cz + 5), lambda x, y, z: d(x, z) < r, lambda x, y, z: 'bone_block' if (x, z) == (cx - 2, cz - 2) and y == F + 2 else ('yellow_terracotta', 'yellow_concrete', 'yellow_concrete_powder')[y - F - 1])
    b.set(cx, F + 4, cz, 'polished_blackstone_slab')

# ---------------------------------------------------------------- practice
def practice(b):
    """Green cutting mat with a still life of things to copy and a toy farm."""
    x0, x1, z0, z1 = 4, 33, 21, 39
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            e = x in (x0, x1) or z in (z0, z1); b.set(x, TOP, z, 'lime_concrete' if e else 'lime_concrete_powder' if (x - x0) % 5 == 0 or (z - z0) % 5 == 0 else 'green_concrete_powder' if h3(x, 0, z) > .12 else 'lime_terracotta')
    y = F
    # toy farm
    b.fill(5, TOP, 22, 13, TOP, 31, lambda x, y, z: ramp(h3(x, 1, z), 'grass_block', 'grass_block', 'grass_block', 'moss_block', 'coarse_dirt', 'grass_block')); b.walls(5, y, 22, 13, y, 31, 'oak_fence'); b.set(13, y, 27, 'oak_fence_gate[facing=east]')
    b.set(6, y, 23, 'hay_block'); b.set(7, y, 23, 'hay_block[axis=x]'); b.set(6, y + 1, 23, 'hay_block[axis=z]'); b.set(12, y, 23, 'water_cauldron[level=3]'); b.set(6, y, 30, 'short_grass'); b.set(12, y, 30, 'dandelion')
    # wall of four materials; one cube is missing beside the furnace
    b.fill(17, y, 22, 20, y + 3, 22, 'oak_planks'); b.fill(21, y, 22, 24, y + 3, 22, 'bricks'); b.fill(25, y, 22, 28, y + 2, 22, 'bookshelf'); b.fill(29, y, 22, 32, y + 2, 22, 'stone_bricks'); b.fill(21, y, 21, 24, y + 1, 21, 'bricks')
    b.set(22, y, 22, 'furnace[facing=south,lit=true]'); b.set(23, y, 22, None); b.fill(17, y + 4, 22, 20, y + 4, 22, 'oak_slab'); b.fill(25, y + 3, 22, 28, y + 3, 22, 'spruce_slab'); b.set(30, y + 3, 22, 'stone_brick_slab'); b.set(32, y + 3, 22, 'stone_brick_slab')
    b.set(18, y + 1, 23, 'oak_trapdoor[facing=south,open=true]'); b.set(20, y + 1, 23, 'oak_button[face=wall,facing=south]'); b.set(31, y + 1, 23, 'stone_button[face=wall,facing=south]'); b.set(26, y + 3, 22, 'potted_fern'); b.set(27, y + 3, 22, 'candle[candles=3]'); b.set(30, y + 2, 22, 'chiseled_stone_bricks'); b.set(29, y + 3, 22, 'lantern')
    # stall
    for x, z in ((17, 28), (21, 28), (17, 31), (21, 31)): b.fill(x, y, z, x, y + 2, z, 'spruce_fence')
    for x in range(16, 23):
        for z, h in ((27, 'bottom'), (28, 'top'), (29, 'top'), (30, 'top'), (31, 'top'), (32, 'bottom')): b.set(x, y + 3, z, ('red_wool' if x % 2 else 'white_wool'))
    b.set(19, y + 2, 29, 'lantern[hanging=true]'); b.set(18, y, 30, 'barrel[facing=up]'); b.set(19, y, 30, 'barrel[facing=south]'); b.set(18, y + 1, 30, 'potted_red_tulip'); b.set(20, y, 30, 'crafting_table'); b.set(20, y + 1, 30, 'cake')
    # stairs, slabs and fence, crates and flowers
    b.set(26, y, 28, 'oak_stairs[facing=east]'); b.set(27, y, 28, 'oak_planks'); b.set(27, y + 1, 28, 'oak_stairs[facing=east]'); b.fill(28, y, 28, 28, y + 1, 28, 'oak_planks'); b.set(28, y, 29, 'oak_planks'); b.set(29, y, 28, 'oak_slab'); b.set(27, y, 29, 'oak_slab'); b.set(28, y + 2, 28, 'pumpkin')
    b.fill(26, y, 34, 30, y, 34, 'spruce_fence'); b.set(26, y + 1, 34, 'lantern'); b.set(31, y, 34, 'spruce_trapdoor[facing=east,half=bottom]')
    for i, (x, z, t) in enumerate([(31, 26, 'yellow_concrete'), (32, 26, 'light_blue_concrete'), (32, 27, 'red_concrete'), (16, 36, 'birch_planks'), (17, 36, 'birch_planks'), (16, 35, 'white_wool')]): b.set(x, y, z, t)
    b.set(32, y + 1, 26, 'white_concrete'); b.set(16, y + 1, 36, 'yellow_wool')
    b.fill(21, TOP, 35, 24, TOP, 37, 'grass_block')
    for x, z, t in ((21, 35, 'poppy'), (23, 35, 'cornflower'), (22, 36, 'oxeye_daisy'), (24, 37, 'dandelion'), (21, 37, 'short_grass'), (24, 35, 'allium')): b.set(x, y, z, t)
MOBS = [('cow', 9, 26, 40), ('sheep', 11, 29, 200), ('pig', 8, 29, 100), ('chicken', 10, 24, 300)]

# ---------------------------------------------------------------- the rest of the studio
FURNACE = ['################', '#kkkkkkkk      #', '#kkkkkkkk      #', '#kkDDDDDD####  #', '#kDDDDDDD   #  #', '#kDDDDDDD   #  #', '#kDDDDDDD   #  #', '#kkkkkkkk      #', '#kddddddd####  #', '#kkkkkkkk      #', '#kDDDDDDD####  #', '#kDOoOoOo   #  #', '#kDoYOYOo   #  #', '#kDOYYoYO   #  #', '#kkkkkkkk      #', '################']
HEN = ['                ', '     wwww       ', '    wwwwww      ', '    wKwwKw      ', '    wwYYww      ', '    wwYYww      ', '     wRRw       ', '  wwwwRRwwwww   ', '  wgwwwwwwwgw   ', '  wgwwwwwwwgw   ', '  wggwwwwwggw   ', '   wwwwwwwww    ', '    wwwwwww     ', '     Y   Y      ', '     Y   Y      ', '    YY  YY      ']
ASK = ['    ######      ', '   ##    ##     ', '   #      ##    ', '          ##    ', '         ##     ', '       ##       ', '      ##        ', '      ##        ', '                ', '      ##        ', '      ##        ']
CUBE = ['      ##        ', '    ##RR##      ', '  ##RRRRRR##    ', ' #RRRRRRRRRR#   ', ' ##RRRRRRRR##   ', ' #OO##RR##  #   ', ' #OOOO##    #   ', ' #OOOO#     #   ', ' #OOOO#     #   ', ' #OOOO#     #   ', '  #OOO#    #    ', '    #O#  #      ', '      ##        ']
INK = {'#': 'gray_concrete', 'k': 'light_gray_concrete_powder', 'D': 'gray_concrete_powder', 'd': 'light_gray_concrete', 'O': 'orange_concrete', 'o': 'orange_concrete_powder', 'Y': 'yellow_concrete', 'w': 'white_concrete', 'K': 'black_concrete', 'R': 'red_concrete', 'g': 'light_gray_wool', 'B': 'light_blue_concrete', 'P': 'pink_concrete'}
def pinned(b, at, w, h, art, ox, oy, pin, paper='smooth_quartz'):
    """Sheet on a wall; at(column, row) from its upper left corner."""
    for c in range(w):
        for r in range(h):
            if not (c > w - 4 and r > h - 4 and c + r > w + h - 5): b.set(*at(c, r), paper)
    pixels(b, art, INK, lambda c, r: at(c + ox, r + oy))
    for c in (w // 2 - 1, w // 2): b.set(*at(c, 0), pin)
def walls(b):
    # cork board right of the window
    z = RZ0 + 2; x0, x1, y0, y1 = 58, 118, 36, 64
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1): e = x in (x0, x1) or y in (y0, y1); b.set(x, y, z, 'stripped_birch_log[axis=%s]' % ('y' if x in (x0, x1) else 'x') if e else ramp(noise(x / 1.4, y / 1.4, 1, 12), 'packed_mud', 'terracotta', 'brown_mushroom_block', 'packed_mud', 'brown_mushroom_block'))
    N = lambda x, y: (lambda c, r: (x + c, y - r, z + 1))
    pinned(b, N(61, 62), 20, 21, FURNACE, 2, 3, 'red_concrete'); pinned(b, N(83, 60), 16, 19, HEN, 0, 2, 'light_blue_concrete', 'light_blue_concrete_powder'); pinned(b, N(101, 62), 15, 17, CUBE, 1, 2, 'yellow_concrete')
    pinned(b, N(103, 43), 9, 6, [], 0, 0, 'red_concrete', 'yellow_concrete'); pinned(b, N(84, 40), 11, 3, [], 0, 0, 'lime_concrete', 'pink_concrete')
    # west wall: a shelf of paint jars, framed pictures below
    x = RX0 + 2
    b.fill(x, 44, 6, x + 5, 44, 62, 'stripped_spruce_log[axis=z]'); b.fill(x, 43, 6, x + 5, 43, 62, 'dark_oak_planks')
    for q in (12, 34, 56): b.fill(x, 39, q, x, 42, q + 1, 'dark_oak_planks'); b.fill(x + 1, 41, q, x + 2, 42, q + 1, 'dark_oak_planks')
    for i, (q, c, h) in enumerate([(11, 'magenta', 6), (18, 'cyan', 8), (25, 'yellow', 6), (39, 'red', 9), (46, 'lime', 6), (53, 'orange', 7), (59, 'blue', 5)]):
        solid(b, (x, 45, q - 3), (x + 4, 45 + h, q + 3), lambda X, y, Z: math.hypot(X - x - 2, Z - q) < 2.6 - (y == 45 + h) * .3, lambda X, y, Z: c + '_concrete' if y < 45 + h - 2 and y > 45 else 'white_concrete' if y < 45 + h else 'gray_concrete')
    W = lambda z_, y: (lambda c, r: (RX0 + 2, y - r, z_ - c))
    def frame(z_, y, w, h, art, ox, oy, paper):
        for c in range(-1, w + 1):
            for r in range(-1, h + 1):
                if c in (-1, w) or r in (-1, h): b.set(*W(z_, y)(c, r), 'stripped_birch_log[axis=%s]' % ('y' if c in (-1, w) else 'z'))
        pinned(b, W(z_, y), w, h, [], 0, 0, paper, paper); b.fill(RX0 + 2, y - h + 1, z_ - w + 1, RX0 + 2, y, z_, paper); pixels(b, art, INK, lambda c, r: W(z_, y)(c + ox, r + oy))
    frame(31, 40, 17, 14, ASK, 2, 1, 'yellow_concrete'); frame(61, 40, 20, 13, [], 0, 0, 'light_blue_concrete')
    for i in range(20):
        for r in range(13):
            y, z_ = 40 - r, 61 - i; t = 6 + 2.5 * math.sin(i / 3.); s = 'yellow_concrete' if math.hypot(i - 14, r - 3.5) < 2.4 else 'lime_concrete' if r > t + 2 else 'green_concrete_powder' if r > t else None
            if s: b.set(RX0 + 2, y, z_, s)

SPINES = ['red', 'blue', 'yellow', 'cyan', 'orange', 'white', 'purple', 'green', 'light_blue', 'magenta', 'brown', 'lime']
def far(b):
    """Beyond the desk: bookcase at the east wall, a chair on the rug, a waste paper basket."""
    x0, x1, z0, z1, top = RX1 - 9, RX1 - 1, 2, 58, 58
    b.fill(x1, 0, z0, x1, top, z1, 'spruce_planks')
    for y in (1, 14, 28, 42, 56): b.fill(x0, y, z0, x1, y + 1, z1, 'stripped_spruce_log[axis=z]')
    for z in (z0, z0 + 1, 30, 31, z1 - 1, z1): b.fill(x0, 1, z, x1, 57, z, 'stripped_spruce_log')
    b.fill(x0 - 1, 58, z0 - 1, x1, 58, z1 + 1, 'spruce_planks')
    q = random.Random(4)
    for y in (3, 16, 30, 44):
        for a, e in ((z0 + 2, 29), (32, z1 - 2)):
            z = a
            while z <= e:
                w = min(q.choice((2, 2, 3, 3, 4)), e - z + 1); h = q.randint(7, 10); c = q.choice(SPINES); d = q.choice((0, 0, 1))
                if q.random() < .1: z += 2; continue
                for u in range(w):
                    for k in range(h): b.set(x0 + 1 + d, y + k, z + u, ('yellow_concrete' if c != 'yellow' else 'red_concrete') if k in (2, h - 3) and w > 2 else c + ('_concrete' if h3(z, y, k) > .2 or w == 2 else '_concrete_powder'))
                    b.fill(x0 + 2 + d, y + h - 1, z + u, x0 + 5, y + h - 1, z + u, 'smooth_quartz')
                z += w
    # chair
    cx, cz = 52, 82; wood = lambda x, y, z: 'stripped_acacia_log' if (x + z) % 5 else 'acacia_planks'
    for x in (cx - 15, cx + 14):
        b.fill(x, 1, cz - 9, x + 1, 13, cz - 8, wood); b.fill(x, 1, cz + 10, x + 1, 50, cz + 11, wood)
    b.fill(cx - 16, 14, cz - 10, cx + 16, 15, cz + 12, 'acacia_planks'); b.fill(cx - 14, 16, cz - 8, cx + 14, 17, cz + 8, lambda x, y, z: 'cyan_wool' if (x + z) % 6 else 'light_blue_wool')
    for y, h in ((46, 7), (34, 5), (24, 4)):
        for x in range(cx - 13, cx + 14): b.fill(x, y - (abs(x - cx) > 9 and y == 46), cz + 10 + (abs(x - cx) < 9), x, y + h - (abs(x - cx) > 10), cz + 10 + (abs(x - cx) < 9), 'stripped_acacia_log[axis=x]')
    solid(b, (cx - 3, 48, cz + 9), (cx + 3, 53, cz + 12), lambda x, y, z: abs(x - cx) + abs(y - 49.5) < 3 and z == cz + 11, 'yellow_concrete')
    # basket
    bx, bz = 86, 82
    solid(b, (bx - 10, 1, bz - 10), (bx + 10, 17, bz + 10), lambda x, y, z: 7.2 + y * .12 - 1.2 < math.hypot(x - bx, z - bz) <= 7.2 + y * .12, lambda x, y, z: 'stripped_birch_log' if (x + z) % 3 and y % 4 else 'birch_planks')
    for x, y, z, r, i in ((86, 11, 82, 5, 1), (82, 13, 79, 4, 2), (90, 14, 84, 4, 3), (102, 1, 78, 4, 4), (74, 1, 92, 3, 5), (110, 1, 90, 5, 6)): crumple(b, x, y, z, r, i)

CARDS = {'practice': (24, 41, 'south', 9, 'lime'), 'gallery': (36, 63, 'west', 7, 'yellow'), 'taunts': (48, 43, 'south', 7, 'orange')}
def cards(b):
    """Folded place cards; the client letters them."""
    for x, z, f, w, c in CARDS.values():
        for i in range(w):
            u = i - w // 2
            for y in range(4):
                p = (x + u, F + y, z) if f == 'south' else (x, F + y, z + u); b.set(*p, 'smooth_quartz' if y < 3 else c + '_concrete')
def eraser(b):
    x0, x1, z0, z1 = 53, 62, 41, 45
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(F, F + 3):
                if x in (x0, x1) and z in (z0, z1) or x == x0 and y == F + 2: continue
                b.set(x, y, z, 'pink_concrete' if x < x0 + 5 else 'light_blue_concrete' if x == x0 + 5 or x > x1 - 1 else 'white_concrete' if z not in (z0 + 2,) or y < F + 2 else 'light_blue_concrete')
    for z in range(z0 + 1, z1): b.set(x0, F + 2, z, 'cherry_slab')

def limits(b):
    """Invisible walls on the two open edges and in the window."""
    for y in range(F, F + 34):
        for x in range(-1, X1 + 1): b.b.setdefault((x, y, Z1), parse('barrier'))
        for z in range(-1, Z1 + 1): b.b.setdefault((X1, y, z), parse('barrier'))
    for x in range(6, 46):
        for y in range(34, 67): b.b.setdefault((x, y, RZ0 + 1), parse('barrier'))

def studio():
    b = Art(); room(b); roof(b); clock(b); desk(b); window(b); books(b); ruler(b); gallery(b); railing(b); sketchbook(b); tin(b); mug(b); tray(b); cup(b); lamp(b); tape(b); practice(b); bell(b); turners(b); eraser(b); cards(b); walls(b); far(b)
    crumple(b, 8, F, 14, 4, 1); [b.set(0, F + (1 if z < 44 else 9), z, 'light[level=15]') for z in (8, 14, 20, 26, 32, 38, 42, 50, 57, 64) if (0, F + (1 if z < 44 else 9), z) not in b.b]; b.set(56, F + 1, 20, 'light[level=15]'); b.set(50, F + 1, 20, 'light[level=14]'); limits(b); b.connect(); return b

def manifest(b):
    """desk.json. A marker's yaw is the way the thing looks: 0 south, 90 west, 180 north. *_from and *_to are opposite corners of a volume."""
    lo, hi = b.bounds(); spot = lambda x, y, z, yaw=0: {'pos': [x, y, z], 'yaw': yaw}
    m = {'spawn': spot(22, F + 8, 49.7, -130), 'panel': spot(47.5, F + 2, 29.5), 'practice': spot(24.5, F, 33.5, 180), 'trial_taunts': spot(38.5, F, 47.3, 180),
         'map_display': spot(47.5, 34.5, SZ + 1, 0), 'settings_board': spot(SX, 34, SZ + 11, 90),
         'practice_from': spot(4, F - .5, 21), 'practice_to': spot(34, F + 7, 40), 'taunt_from': spot(33, F, 38), 'taunt_to': spot(44, F + 6, 48), 'steam': spot(87.5, F + 13.2, 21.5)}
    for n, lo_, hi_ in (('panel', (42, F, 24), (53, F + 2, 35)), ('panel_left', (SX - 21, F, SZ - 1), (SX + 2, F + 23, SZ + 1)), ('panel_right', (SX, F, SZ), (SX + 2, F + 23, SZ + 22))): m[n + '_from'] = spot(*lo_); m[n + '_to'] = spot(*hi_)
    for n, (x, z, f, w, c) in CARDS.items(): m['card_' + n] = spot(x + .5, F + 1.5, z + 1, 0) if f == 'south' else spot(x, F + 1.5, z + .5, 90)
    for n, (x, c) in PAGE.items(): m[n] = spot(x + .5, F + 2, 62.5, 180)
    for i in range(GALLERY): m['exhibit_%d' % i] = spot(gallery_x(i) + .5, F + 2, 62.5, 180)
    box = lambda *v: {'from': list(v[:3]), 'to': list(v[3:])}
    return {'format': 1, 'pieces': [], 'bounds': box(*lo, *hi), 'time': 5000, 'weather': 'clear', 'practice': [{'name': 'still life', 'region': box(4, F - 1, 21, 33, F + 5, 39)}], 'markers': m,
            'dressing': {'mobs': [{'type': 'minecraft:' + t, 'pos': [x + .5, F, z + .5], 'yaw': w, 'area': box(7, F, 24, 12, F + 1, 29)} for t, x, z, w in MOBS]}, 'generator': 'tools/assets/lobby.py'}

# ---------------------------------------------------------------- checks
def walk(b, start, size=(.6, 1.8), jump=1.25):
    """Places a player can stand on, found by walking, jumping up and across gaps, and dropping. {(x, z, feet): places it is reached from}; feet None = a fall."""
    import build; solid_ = {}
    def spans(x, z):
        """Collision boxes that touch a body standing in the middle of a column."""
        if (x, z) not in solid_:
            o = []; r = size[0] / 2
            for y in range(F - 4, F + 45):
                v = b.b.get((x, y, z))
                if v: o += [(y + q[1], y + q[4]) for q in build.boxes(*v) if q[0] < .5 + r and q[3] > .5 - r and q[2] < .5 + r and q[5] > .5 - r]
            solid_[(x, z)] = o
        return solid_[(x, z)]
    def free(x, z, a, e): return not any(p < e - 1e-3 and q > a + 1e-3 for p, q in spans(x, z))
    def floors(x, z, top): return [q for p, q in spans(x, z) if q <= top + 1e-3 and free(x, z, q, q + size[1])]
    seen = {start: set()}; todo = [start]
    while todo:
        x, z, y = n = todo.pop()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
            for k in range(1, 5):
                X, Z = x + dx * k, z + dz * k; up = jump if k < 4 else .2
                f = floors(X, Z, y + up)
                if f:
                    t = max(f)
                    if not all(free(x + dx * i, z + dz * i, max(y, t) + .01, max(y, t) + size[1]) for i in range(1, k + 1)): continue
                    if (X, Z, t) not in seen: seen[(X, Z, t)] = set(); todo.append((X, Z, t))
                    seen[(X, Z, t)].add(n)
                elif not free(X, Z, y + jump, y + jump + size[1]): break
                elif not spans(X, Z): seen.setdefault((X, Z, None), {n})
    return seen
def check(b, m):
    q = m['markers']['spawn']['pos']; start = (int(q[0]), int(q[2]), q[1]); bad = []
    for size in ((.6, 1.8), (.3, .9)):
        s = walk(b, start, size); at = {(x, z) for x, z, y in s if y is not None}; tops = [y for x, z, y in s if y is not None]
        pits = [n for n in s if n[2] is None]; print('body %s: %d places, highest %.1f' % (size, len(at), max(tops)))
        if pits: bad.append('fall at %s from %s' % (pits[0], s[pits[0]]))
        if min(tops) < F: bad.append('below the desk')
        if max(tops) > F + 28: bad.append('climbs too high: %s' % max(tops))
        for n in ('panel', 'practice', 'trial_taunts', 'page_next', 'exhibit_0', 'exhibit_11'):
            p = m['markers'][n]['pos']
            if min(math.hypot(x + .5 - p[0], z + .5 - p[2]) for x, z in at) > 3: bad.append('no way to ' + n)
        # nobody gets stuck: the way back to the panel exists from every place
        home = next(k for k in s if k[2] == F and (k[0], k[1]) == (44, 38)); back = {home}; todo = [home]
        while todo:
            for n in s[todo.pop()]:
                if n not in back: back.add(n); todo.append(n)
        stuck = sorted(k for k in s if k[2] is not None and k not in back)
        if stuck: bad.append('%d places without a way back: %s' % (len(stuck), stuck[:6]))
    dark = [k for k in ()]
    # light: every standing place must be bright by day, without help from a shader
    import build, collections
    lo, hi = b.bounds(); L = {}; q = collections.deque(); clear = lambda p: p not in b.b or not build.opaque(*b.b[p])
    for x in range(lo[0], hi[0] + 1):
        for z in range(lo[2], hi[2] + 1):
            y = hi[1]
            while y >= TOP and clear((x, y, z)): L[(x, y, z)] = 15; y -= 1
    for p in list(L): q.append(p)
    for p, v in b.b.items():
        if build.light(*v): L[p] = max(L.get(p, 0), build.light(*v)); q.append(p)
    while q:
        p = q.popleft(); l = L[p] - 1
        if l < 1: continue
        for d in DIR.values():
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if n[1] >= TOP and lo[0] <= n[0] <= hi[0] and lo[2] <= n[2] <= hi[2] and L.get(n, 0) < l and clear(n): L[n] = l; q.append(n)
    dim = sorted((max(L.get((x, math.floor(y) + k, z), 0) for k in (0, 1)), x, y, z) for x, z, y in s if y is not None); print('darkest standing places', dim[:3], 'below 11:', sum(q[0] < 11 for q in dim)); '--dim' in sys.argv and print(sorted({(q[1] // 4 * 4, q[3] // 4 * 4) for q in dim if q[0] < 11}))
    if dim[0][0] < 9: bad.append('dark spot %s' % (dim[0],))
    return bad

EYE = 1.62
VIEWS = {'spawn': (22, F + 8 + EYE, 49.7, 52, F + 8 + EYE, 24, 70), 'plan': None, 'iso': (150, 105, 135, 52, 22, 34, 38), 'panel': (38.5, F + EYE, 40, 53, 29, 22, 70), 'practice': (31, F + EYE, 41, 14, 24, 22, 70), 'tin': (24, F + EYE, 33, 22, 30, 11, 75), 'gallery': (37, F + 1 + EYE, 56, 70, 23, 62, 70), 'gallery_s': (60, F + 1 + EYE, 54, 60, 23.5, 66, 70),
         'east': (62, F + EYE, 40.5, 90, 27, 22, 70), 'back': (95, F + 1 + EYE, 54, 30, 34, 20, 70), 'corner': (100, F + EYE, 32, 60, 34, 6, 75), 'south': (30, F + 2.6, 50, 60, 24, 100, 75), 'ramp': (31, F + 4.4 + EYE, 54.5, 60, F + 1, 47, 70), 'cupside': (66, F + EYE, 14, 90, 30, 14, 75), 'west': (56, F + EYE, 47, 12, 30, 36, 70), 'walk': (92, F + EYE, 65.5, 40, 23, 63, 70), 'half': (30, F + .81, 38, 12, 23, 24, 75)}

MOCK = ['furnace', 'white_concrete', 'barrel', 'bricks', 'oak_stairs', 'bookshelf', 'oak_slab', 'crafting_table', 'melon', 'jukebox', 'loom', 'hay_block']
def scene(b, m, boards=None):
    """The build with animals and three people. boards = folder written by BoardsTest (-Dlobby.out): the client's lettering, and ordinary blocks standing in for painted works."""
    import render, numpy as np
    from PIL import Image
    class Baker(render.Baker):
        def entity(self, e):
            if e['type'] == 'work': return self.item(e['nbt']['id'], (e['pos'][0], e['pos'][1] + 1, e['pos'][2]), e['yaw'], 2)   # full blocks are shown at twice their size
            if e['type'] != 'minecraft:decal' and e['type'] != 'decal': return super().entity(e)
            g = e['nbt']; k = g['file']
            if k not in self.tex.id: self.tex.id[k] = len(self.tex.im); self.tex.im.append(Image.open(k).convert('RGBA') if not g.get('over') else over(k, g['over']))
            a = math.radians(e['yaw']); r = (math.cos(a), math.sin(a)); n = (-math.sin(a), 0, math.cos(a)); x, y, z = e['pos']; w, h = g['w'] / 2, g['h'] / 2
            P = [(x + r[0] * u + n[0] * .03, y + v, z + r[1] * u + n[2] * .03) for u, v in ((-w, h), (w, h), (-w, -h))]
            return [render.quad(P, [(0, 0), (1, 0), (0, 1)], self.tex.id[k], 2 | 4, -1, n)]
    def over(f, pic):
        im = Image.open(f).convert('RGBA'); q = Image.open(pic).convert('RGBA').resize((1056, 594)); im.paste(q, (80, 80)); return im
    render.Baker = Baker; s = render.Scene().add(b); [s.entity(t, x + .5, F, z + .5, w) for t, x, z, w in MOBS]
    s.entity('player', 44.5, F, 36.5, 200, scale=1); s.entity('player', 28.5, F, 31.5, 60, scale=.5); s.entity('player', 57.5, F + 1, 56.5, 0, scale=1)
    if boards:
        k = m['markers']; put = lambda n, f, w, h, dy=0, off=0, turn=0, **g: s.entity('decal', *(lambda q, a: (q['pos'][0] - math.sin(a) * off, q['pos'][1] + dy, q['pos'][2] + math.cos(a) * off))(k[n], math.radians(k[n]['yaw'] + turn)), k[n]['yaw'] + turn, file='%s/%s.png' % (boards, f), w=w, h=h, **g)
        put('map_display', 'map', 19, 19, over=ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/test_arena/preview.png'); put('settings_board', 'settings', 19, 19)
        for n, w in (('practice', 9), ('taunts', 7), ('gallery', 7)): put('card_' + n, 'card_%s.text' % n, w, 3)
        for i in range(GALLERY): put('exhibit_%d' % i, 'plate_win' if i == 3 else 'plate', 3, 2.25, -1, 1.5); put('exhibit_%d' % i, 'back', 3, 2.25, -1, 1.5, 180)
        for i in range(GALLERY):
            x, y, z = k['exhibit_%d' % i]['pos']; s.entity('work', x, y, z, 180 + i * 40, id=MOCK[i])
        for n in PAGE: put(n, n[5:], 1, 1, -.5, .5)
    return s
def look(b, m, folder, names, size=(1100, 620), sun=False, boards=None):
    s = scene(b, m, boards)
    if not sun: os.environ['VANILLA_LIGHT'] = '1'
    if 'plan' in names or not names: s.plan(folder + '/plan.png', 46, (1300, 1050))
    l = [(folder + '/%s.png' % n, VIEWS[n], None) for n in (names or VIEWS) if VIEWS.get(n)]
    if l: s.shoot(l, size, 5000)

def sheet():
    """Marks for the lettered boards: textures/lobby/sheet.png. Places are listed in lobby/client/Pen.java."""
    from PIL import Image, ImageDraw, ImageFilter
    K = 4; im = Image.new('RGBA', (512 * K, 512 * K), (255, 255, 255, 0)); d = ImageDraw.Draw(im); q = random.Random(5); W = (255, 255, 255, 255)
    def box(x, y, w, h, fill=W): d.rectangle((x * K, y * K, (x + w) * K - 1, (y + h) * K - 1), fill=fill)
    box(0, 0, 14, 14)
    def pencil_line(n, at):   # wobbly, drawn twice like by hand
        for o in (0, 1.6):
            y = 4 + o
            for i in range(n * 2):
                y += (4 + o - y) * .04 + q.uniform(-.22, .22); r = 1.15 + .45 * math.sin(i / 23 + o) + q.uniform(-.25, .25); X, Y = at(i / 2, y); d.ellipse(((X - r) * K, (Y - r) * K, (X + r) * K, (Y + r) * K), fill=(255, 255, 255, 235))
    pencil_line(498, lambda u, v: (u + 1, 16 + v)); pencil_line(468, lambda u, v: (500 + v, 33 + u))
    # tape with torn ends
    e = lambda x: [(x + q.uniform(-3, 3), 34 + i * 40 / 8) for i in range(9)]
    d.polygon([(x * K, y * K) for x, y in e(5) + e(155)[::-1]], fill=(255, 255, 255, 215))
    for i in range(6): d.line((8 * K, (40 + i * 6) * K, 152 * K, (40 + i * 6 + q.uniform(-1, 1)) * K), fill=(255, 255, 255, 235), width=K)
    # one stroke of a broad brush, dry at the end
    for i in range(46):
        y = 86 + i * 52 / 45; x0 = 10 + 9 * abs(i / 45 - .5) + q.uniform(0, 6); x1 = 300 - 14 * abs(i / 45 - .5) + q.uniform(-34, 14); d.line((x0 * K, (y + q.uniform(-1, 1)) * K, x1 * K, (y + 1.5 * math.sin(i)) * K), fill=W, width=int(2.3 * K))
    P = lambda pts, ox, oy: d.polygon([((ox + x) * K, (oy + y) * K) for x, y in pts], fill=W)
    P([(8, 34), (50, 32), (48, 8), (91, 49), (49, 89), (51, 64), (7, 62)], 0, 150)
    ring = lambda x, y, r, w: d.ellipse(((x - r) * K, (y - r) * K, (x + r) * K, (y + r) * K), outline=W, width=int(w * K)); dot = lambda x, y, r: d.ellipse(((x - r) * K, (y - r) * K, (x + r) * K, (y + r) * K), fill=W)
    ring(124, 174, 20, 5); d.line((124 * K, 174 * K, 124 * K, 161 * K), fill=W, width=5 * K); d.line((124 * K, 174 * K, 134 * K, 179 * K), fill=W, width=5 * K)
    lid = lambda s: [(24 + 22 * math.cos(math.pi * i / 16) * -1, 24 - s * 14 * math.sin(math.pi * i / 16)) for i in range(17)]
    d.line([((150 + x) * K, (150 + y) * K) for x, y in lid(1) + lid(-1)[::-1]], fill=W, width=int(4.5 * K), joint='curve'); dot(174, 174, 7.5)
    P([(24 + (22 if i % 2 == 0 else 9.5) * math.sin(math.pi * i / 5), 25 - (22 if i % 2 == 0 else 9.5) * math.cos(math.pi * i / 5)) for i in range(10)], 200, 150)
    for x, s in ((264, 1.), (284, 1.)): dot(x, 162, 7.5); d.pieslice(((x - 11) * K, 173 * K, (x + 11) * K, 208 * K), 180, 360, fill=W)
    im = im.resize((512, 512), Image.LANCZOS); a = im.getchannel('A'); out = Image.new('RGBA', im.size, (255, 255, 255, 0)); out.putalpha(a)
    f = ROOT + '/src/main/resources/assets/paintedprophunt/textures/lobby/sheet.png'; os.makedirs(os.path.dirname(f), exist_ok=True); out.save(f, optimize=True)

def main():
    a = [v for v in sys.argv[1:] if not v.startswith('--')]; b = studio(); m = manifest(b)
    if a and a[0] == 'look': look(b, m, a[1], a[2:], (640, 360) if '--half' in sys.argv else (1100, 620), '--sun' in sys.argv, next((v[9:] for v in sys.argv if v.startswith('--boards=')), None)); return
    bad = check(b, m)
    if bad: sys.exit('\n'.join(bad))
    if a and a[0] == 'check': return
    sheet()
    import map as maps
    os.makedirs(OUT, exist_ok=True); maps.write(maps.pieces(b, m, OUT), OUT + '/desk.json')
    n = {}
    for v, _ in b.b.values(): n[v] = n.get(v, 0) + 1
    print('%d blocks, %d kinds, bounds %s, %d bytes' % (len(b.b), len(n), m['bounds'], sum(os.path.getsize(OUT + '/pieces/' + f) for f in os.listdir(OUT + '/pieces'))))
if __name__ == '__main__': main()
