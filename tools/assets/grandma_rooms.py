"""Furniture of Grandma's House, V3. One subject per room, sets instead of litter, true sizes at 1 block = 10 cm."""
import json
import nbt
from build import DIR
F = 8
def sign(b, x, y, z, facing, *lines, wood='birch'):
    m = [json.dumps(l) for l in (list(lines) + [''] * 4)[:4]]; t = {'messages': m, 'color': 'black', 'has_glowing_text': nbt.Byte(0)}
    b.set(x, y, z, '%s_wall_sign[facing=%s]' % (wood, facing), dict(id='minecraft:sign', front_text=t, back_text={'messages': ['""'] * 4, 'color': 'black', 'has_glowing_text': nbt.Byte(0)}, is_waxed=nbt.Byte(1)))
def steps(b, x, z, up, n, w=3):
    """Birch steps for the old cat: n risers from x, z towards up, w wide to the south or east."""
    d = DIR[up]; o = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}[up]
    for i in range(n):
        for k in range(w):
            X, Z = x + d[0] * i + (k if d[2] else 0), z + d[2] * i + (k if d[0] else 0); b.set(X, F + i, Z, 'birch_stairs[facing=%s]' % up)
            if i: b.set(X, F + i - 1, Z, 'birch_stairs[facing=%s,half=top]' % o)
def rug(b, name, inner, border):
    x0, z0, x1, z1 = RUGS[name]; b.fill(x0, F - 1, z0, x1, F - 1, z1, lambda x, y, z: border if x in (x0, x1) or z in (z0, z1) else inner)
def table(b, x0, z0, x1, z1):
    """Seven high: legs two thick, top one thick."""
    b.fill(x0, F + 6, z0, x1, F + 6, z1, 'birch_planks')
    for x in (x0, x1 - 1):
        for z in (z0, z1 - 1): b.fill(x, F, z, x + 1, F + 5, z + 1, 'stripped_birch_wood')
def chair(b, x, z):
    """Seat 4.5, back 9, looking north. x, z is the north west corner of the 4 x 4 seat."""
    b.fill(x, F + 4, z, x + 3, F + 4, z + 3, 'birch_slab')
    b.fill(x + 1, F + 4, z + 1, x + 2, F + 4, z + 2, 'red_wool')
    for i in (0, 3): b.fill(x + i, F, z, x + i, F + 3, z, 'birch_fence'); b.fill(x + i, F, z + 3, x + i, F + 3, z + 3, 'birch_fence'); b.fill(x + i, F + 4, z + 3, x + i, F + 8, z + 3, 'stripped_birch_wood')
    for y in (6, 8): b.fill(x, F + y, z + 3, x + 3, F + y, z + 3, 'stripped_birch_wood')
def pyramid(b, x, z, kinds, n=3):
    """n in the lowest row, one less in each row above."""
    k = 0
    for y in range(n):
        for i in range(n - y): b.set(x + i + y // 2, F + y, z, kinds[k % len(kinds)]); k += 1

def living(b):
    import map_grandma as M
    # the armchair, opposite the door
    r = 'red_wool'
    for x in (14, 22):
        for z in (60, 69): b.set(x, 8, z, 'birch_planks')
    b.fill(14, 9, 60, 22, 10, 69, r); b.fill(16, 11, 62, 22, 11, 67, 'white_wool')
    for z in (60, 68): b.fill(14, 11, z, 22, 13, z + 1, r)
    b.fill(14, 11, 60, 15, 18, 69, r)
    for z in (60, 69): b.set(14, 18, z, None); b.set(15, 18, z, None)
    for z in (60, 69): b.fill(16, 13, z, 22, 13, z, PIPE); b.fill(22, 9, z, 22, 13, z, PIPE)      # piping
    b.fill(15, 18, 61, 15, 18, 68, PIPE); b.fill(22, 9, 60, 22, 9, 69, PIPE)
    for y in (14, 16):
        for z in (62, 64, 65, 67): b.set(16, y, z, 'crimson_button[face=wall,facing=east]')
    b.fill(18, 12, 63, 20, 12, 66, 'barrier'); b.fill(19, 13, 64, 20, 13, 66, 'barrier') # the cat breathes, so its mesh has no body: nobody walks through it or hides inside
    b.fill(26, 9, 68, 30, 9, 72, 'white_wool'); b.fill(26, 10, 68, 30, 10, 72, 'cyan_wool'); [b.set(x, 8, z, 'birch_planks') for x in (26, 30) for z in (68, 72)]   # footstool
    steps(b, 22, 57, 'west', 5)
    b.fill(15, 8, 72, 15, 22, 72, 'birch_fence')
    M.window(b, 'west', 60, 69, 21, 29, 'white_wool'); M.window(b, 'south', 30, 43, 17, 29, 'white_wool')
    # chimney breast; behind the fire, unseen, is the seekers' room
    b.fill(52, 8, 42, 57, 31, 56, 'bricks'); b.fill(52, 8, 46, 53, 13, 53, None); b.fill(49, 7, 43, 51, 7, 56, 'bricks'); b.fill(50, 20, 42, 51, 20, 56, 'birch_planks')
    b.fill(52, 22, 45, 52, 29, 54, 'white_wool')
    for z in (48, 49, 50, 51): b.set(53, 8, z, 'campfire[lit=true]')
    # one long shelf of books
    b.fill(13, 8, 42, 34, 27, 44, 'birch_planks')
    for k, y in enumerate((8, 12, 16, 20, 24)):
        b.fill(14, y, 43, 33, y + 2, 44, None); b.fill(23, y, 43, 23, y + 2, 44, 'birch_planks')
        for x in range(14, 34):
            if x != 23 and not (k == 0 and x % 10 in (7, 8, 9, 0)) and not (k == 2 and x > 29): b.fill(x, y, 43, x, y + 1, 43, ('red_terracotta', 'yellow_terracotta')[(x // 3 + k) % 2])
    pyramid(b, 52, 75, ('red_wool', 'white_wool', 'cyan_wool'), 5)
    rug(b, 'living', 'white_wool', 'cyan_wool')

def kitchen(b):
    import map_grandma as M
    # counter nine high under the window
    b.fill(14, 8, 12, 45, 8, 16, 'birch_planks'); b.fill(14, 9, 12, 45, 15, 17, lambda x, y, z: 'birch_planks' if (x - 14) % 8 in (0, 7) or y in (9, 13, 15) else 'stripped_warped_hyphae'); b.fill(14, 16, 12, 45, 16, 17, 'smooth_stone')
    b.fill(18, 16, 13, 25, 16, 16, 'water'); b.fill(18, 15, 13, 25, 15, 16, 'smooth_stone')
    b.fill(30, 9, 17, 37, 15, 17, 'smooth_quartz'); b.fill(31, 10, 17, 36, 13, 17, 'smooth_stone')
    M.window(b, 'north', 16, 27, 20, 29, 'red_wool')
    for k in (0, 1, 3):                                       # knobs on doors and drawers
        for x in (17, 18): b.set(x + 8 * k, 14, 18, 'birch_button[face=wall,facing=south]') if x == 17 else b.set(x + 8 * k, 11, 18, 'birch_button[face=wall,facing=south]')
    for x in range(38, 45): b.set(x, 17, 13, 'decorated_pot[facing=south]')
    b.fill(27, 17, 13, 28, 19, 14, 'quartz_slab[type=double]')                                                 # stack of plates
    b.walls(55, 8, 33, 57, 9, 39, 'stripped_birch_wood')                                                       # crate of potatoes
    b.fill(56, 8, 34, 56, 8, 38, 'packed_mud'); [b.set(56, 9, z, 'packed_mud') for z in (34, 35, 37)]
    b.fill(46, 8, 12, 52, 25, 17, 'smooth_quartz'); b.fill(47, 21, 18, 47, 23, 18, 'birch_trapdoor[facing=south,open=true]'); b.fill(47, 14, 18, 47, 18, 18, 'birch_trapdoor[facing=south,open=true]'); b.fill(46, 20, 17, 52, 20, 17, 'smooth_stone')
    table(b, 18, 25, 31, 32); steps(b, 12, 27, 'east', 6); chair(b, 20, 30); chair(b, 26, 30)
    pyramid(b, 51, 39, ('barrel[facing=north]',), 3)

def sewing(b):
    import map_grandma as M
    M.window(b, 'north', 66, 77, 19, 29, 'white_wool')
    table(b, 66, 13, 77, 19); steps(b, 60, 15, 'east', 6); b.fill(73, 8, 13, 77, 13, 19, 'birch_planks')
    for y in (10, 12): b.fill(73, y, 19, 77, y, 19, 'stripped_birch_wood')
    for y in (9, 11, 13): b.set(75, y, 20, 'birch_button[face=wall,facing=south]')
    # wool in a low shelf, one colour to a board
    b.fill(81, 8, 30, 83, 19, 37, 'birch_planks')
    for k, y in enumerate((8, 12, 16)): b.fill(81, y, 31, 82, y + 2, 36, None); b.fill(82, y, 31, 82, y, 35 - k, ('red_wool', 'white_wool', 'cyan_wool')[k])
    for y in (11, 15): b.fill(81, y, 31, 83, y, 36, 'birch_planks')
    for x in range(60, 66): b.set(x, 8, 37, 'barrel[facing=up]')
    rug(b, 'sewing', 'white_wool', 'red_wool')

def hall(b):
    P, L = 'mangrove_planks', 'stripped_dark_oak_wood'
    b.fill(60, 8, 47, 63, 30, 53, P)
    for z in (47, 53): b.fill(63, 8, z, 63, 30, z, L)
    for y in (8, 13, 17, 24, 30): b.fill(63, y, 47, 63, y, 53, L)
    b.fill(55, 8, 47, 59, 13, 53, None); b.fill(60, 8, 48, 62, 13, 52, None); b.fill(55, 7, 47, 63, 7, 53, P)
    b.fill(63, 8, 48, 63, 12, 52, lambda x, y, z: L if z in (48, 52) or y in (8, 12) else P)                       # the door, slides up at release
    b.fill(63, 18, 48, 63, 23, 52, 'glass'); b.fill(60, 18, 48, 62, 23, 52, None); [b.set(x, 18, z, LAMP) for x in (60, 62) for z in (48, 52)]
    b.fill(63, 25, 48, 63, 29, 52, 'white_concrete')
    for y, z in ((29, 50), (27, 52), (25, 50), (27, 48)): b.set(63, y, z, 'redstone_lamp')
    sign(b, 55, 10, 50, 'east', 'WAITING ROOM', '', 'quiet please,', 'it is ticking')
    # front door
    b.fill(66, 8, 76, 76, 28, 76, 'birch_planks'); b.fill(67, 8, 76, 75, 27, 76, 'red_terracotta')
    pyramid(b, 80, 75, ('packed_mud',), 3)
    for i, z in enumerate((41, 43, 46, 48, 51, 53)):
        c = ('red_terracotta', 'packed_mud', 'yellow_terracotta')[i // 2]; b.fill(80, 8, z, 83, 8, z, c); b.fill(82, 9, z, 83, 11, z, c)
    for y0, y1 in ((9, 16), (18, 26)):
        for x0 in (68, 72): b.walls(x0, y0, 76, x0 + 2, y1, 76, 'mangrove_planks'); b.fill(x0 + 1, y0 + 1, 76, x0 + 1, y1 - 1, 76, 'red_terracotta')
    rug(b, 'hall', 'red_wool', 'white_wool')

def bathroom(b):
    import map_grandma as M
    M.window(b, 'north', 97, 109, 19, 29, 'white_wool')
    w = 'white_concrete'
    for x in (97, 109):
        for z in (17, 22): b.set(x, 8, z, 'gold_block')
    b.fill(96, 9, 17, 110, 9, 22, w); b.fill(95, 10, 16, 111, 13, 23, w); b.fill(95, 13, 16, 111, 13, 23, 'smooth_quartz'); b.fill(96, 10, 17, 110, 13, 22, None); b.fill(96, 10, 17, 110, 11, 22, w); b.fill(98, 12, 17, 110, 12, 22, 'water'); b.fill(96, 12, 17, 97, 12, 22, w)
    for x in (95, 111):
        for z in (16, 23): b.fill(x, 10, z, x, 13, z, None)
    for x, z in ((96, 17), (96, 22), (110, 17), (110, 22)): b.fill(x, 9, z, x, 12, z, w); b.set(x, 13, z, 'smooth_quartz')
    b.fill(111, 14, 19, 111, 16, 19, 'gold_block'); b.set(110, 16, 19, 'gold_block')
    steps(b, 97, 24, 'east', 5)
    # bench with towels above and below
    b.fill(88, 11, 34, 99, 11, 37, 'birch_planks')
    for x in (88, 99): b.fill(x, 8, 34, x, 10, 37, 'birch_planks')
    for x in range(90, 98): c = ('white_wool', 'cyan_wool')[(x - 90) // 2 % 2]; b.set(x, 8, 36, c); b.set(x, 12, 36, c); b.set(x, 13, 36, c)
    pyramid(b, 115, 37, ('white_wool',), 3)
    rug(b, 'bathroom', 'cyan_wool', 'white_wool')

LAMP = 'light[level=15]'; PIPE = 'red_terracotta'
QUILT = ('red_wool', 'white_wool', 'cyan_wool', 'yellow_wool')
def bedroom(b):
    import map_grandma as M
    D_ = 'dark_oak_planks'; q = lambda x, y, z: QUILT[(x // 3 + 2 * (z // 3) + y // 14) % 4]
    for x in (99, 118):
        for z in (50, 63): b.fill(x, 8, z, x, 10, z, D_)
    b.fill(99, 11, 50, 118, 11, 63, D_); b.fill(99, 12, 50, 118, 13, 63, 'white_wool'); b.fill(119, 8, 49, 119, 21, 64, D_)
    b.fill(98, 11, 49, 112, 13, 64, lambda x, y, z: q(x, y, z) if y == 13 or x == 98 or z in (49, 64) else 'white_wool'); b.fill(99, 11, 50, 112, 11, 63, D_)
    for z in (51, 58): b.fill(114, 14, z, 117, 14, z + 4, 'white_wool')
    steps(b, 104, 65, 'east', 5)
    for x in range(104, 110): b.set(x, 8, 57, 'chest[facing=west]')
    pyramid(b, 87, 75, ('barrel[facing=north]',), 3)
    # bedside table, wardrobe
    b.fill(115, 8, 42, 119, 13, 46, D_); b.fill(115, 9, 43, 118, 11, 45, None)
    b.fill(87, 9, 40, 98, 27, 45, lambda x, y, z: 'stripped_dark_oak_wood' if z == 45 and (x in (87, 92, 93, 98) or y in (9, 27)) else D_)
    for x in (87, 98):
        for z in (40, 45): b.set(x, 8, z, D_)
    for x in (91, 94): b.set(x, 17, 46, 'dark_oak_button[face=wall,facing=south]'); b.set(x, 18, 46, 'dark_oak_button[face=wall,facing=south]')
    b.fill(89, 11, 45, 90, 25, 45, 'stripped_dark_oak_wood'); b.fill(95, 11, 45, 96, 25, 45, 'stripped_dark_oak_wood')
    M.window(b, 'south', 97, 110, 17, 29, 'white_wool')
    rug(b, 'bedroom', 'white_wool', 'cyan_wool')

def furnish(b):
    for f in (living, kitchen, sewing, hall, bathroom, bedroom): f(b)

# ---- plan data: rugs lie flush in the floor
RUGS = {'living': (24, 57, 45, 72), 'sewing': (66, 25, 77, 33), 'hall': (68, 43, 74, 73), 'bathroom': (98, 29, 108, 34), 'bedroom': (88, 50, 95, 65)}
PIECES = [('ARMCHAIR + CAT', (14, 60, 22, 69), 'hero'), ('stool', (26, 68, 30, 72), 'calm'), ('steps', (18, 57, 22, 59), 'calm'), ('books', (13, 42, 34, 44), 'set'), ('fire', (52, 43, 57, 56), 'calm'), ('bricks', (52, 74, 56, 75), 'set'), ('TEAPOT TABLE', (18, 25, 31, 32), 'hero'), ('counter, sink, stove, jars', (14, 12, 45, 17), 'calm'), ('fridge', (46, 12, 52, 17), 'calm'), ('potatoes', (55, 33, 57, 39), 'set'), ('tins', (50, 38, 53, 39), 'set'),
          ('SEWING MACHINE', (66, 13, 77, 19), 'hero'), ('wool', (81, 30, 83, 37), 'set'), ('CLOCK', (60, 47, 63, 53), 'hero'), ('boots', (80, 41, 83, 53), 'set'), ('spools', (60, 36, 65, 37), 'set'), ('parcels', (80, 74, 82, 75), 'set'), ('TUB + DUCK', (95, 16, 111, 23), 'hero'), ('towels', (88, 34, 99, 37), 'set'), ('BED', (99, 50, 119, 63), 'hero'), ('wardrobe', (87, 40, 98, 45), 'calm'), ('hats', (87, 74, 89, 75), 'set'), ('laundry', (115, 36, 117, 37), 'set'), ('lamp', (115, 42, 119, 46), 'calm')]

def spot(x, y, z, yaw=0): return {'pos': [x, y, z], 'yaw': yaw}
def box(*a): return {'from': list(a[:3]), 'to': list(a[3:])}
SPAWNS = {
    'hiders': [spot(71.5, 8, 57.5, 180), spot(77.5, 8, 66.5, 90), spot(66.5, 8, 43.5, 0), spot(50.5, 8, 64.5, 90), spot(37.5, 8, 52.5, 90), spot(37.5, 8, 74.5, 180), spot(26.5, 8, 50.5, 0), spot(43.5, 8, 36.5, 180), spot(48.5, 8, 24.5, 90), spot(20.5, 8, 21.5, -90), spot(17.5, 8, 36.5, -90), spot(71.5, 8, 35.5, 180), spot(79.5, 8, 24.5, 90), spot(90.5, 8, 24.5, -90), spot(107.5, 8, 31.5, 180), spot(116.5, 8, 30.5, 90), spot(91.5, 8, 58.5, -90), spot(107.5, 8, 46.5, 0), spot(115.5, 8, 71.5, 90)],
    'seekers': [spot(x + .5, 8, z + .5, -90) for x, z in ((61, 50), (59, 48), (59, 52), (57, 50), (61, 48), (61, 52), (57, 48), (57, 52))],
    'conversions': [spot(71.5, 8, 48.5, 0), spot(38.5, 8, 64.5, 180), spot(50.5, 8, 32.5, 90), spot(91.5, 8, 57.5, 0), spot(103.5, 8, 31.5, 180)]}
BELL = 'minecraft:block.bell.use'
RELEASE = [{'id': 'clock_door', 'region': box(63, 8, 48, 63, 12, 52), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': BELL}, {'id': 'clock_dial', 'region': box(63, 25, 48, 63, 29, 52), 'motion': {'type': 'toggle', 'property': 'lit'}, 'sound': BELL}]
# floor below big furniture that would otherwise be black
SHADE = [(14, 61, 22, 68), (95, 17, 111, 22), (87, 40, 98, 45), (99, 50, 118, 63), (89, 35, 98, 37), (19, 26, 30, 31), (67, 14, 76, 18), (116, 44, 118, 45), (14, 17, 45, 17)]
DRESSING = {'mobs': [], 'npcs': [], 'props': []}
PEOPLE = [(30.5, 8, 66.5, 80, 1.5), (28.5, 8, 62.5, 80, .5), (38.5, 8, 29.5, 90, 1.5), (66.5, 8, 24.5, 200, 1.5), (68.5, 8, 23.5, 180, .5), (76.5, 8, 50.5, 90, 1.5), (99.5, 8, 30.5, 180, 1.5), (96.5, 8, 67.5, -140, 1.5), (95.5, 8, 60.5, -90, .5)]
VIEWS = {'living': (57.5, 10.4, 64.5, 20, 13, 64.5, 70), 'kitchen': (46.5, 10.4, 41.5, 28, 14.5, 25, 66), 'hall': (72, 10.4, 74, 64, 17, 48, 70), 'bedroom': (84.5, 10.4, 58.5, 108, 13, 57, 70), 'bathroom': (107, 10.4, 39, 103, 12, 18, 70), 'sewing': (71.5, 10.4, 39, 71.5, 15, 16, 70),
         'living2': (43.5, 10.4, 42.5, 28, 13, 72, 70), 'living_fire': (22, 14.4, 58.4, 53, 14, 50, 70), 'kitchen2': (58, 10.4, 26, 24, 14, 26, 70), 'tabletop': (15.5, 17.2, 28.4, 30, 15, 29, 70), 'hall2': (72, 10.4, 41, 71, 16, 76, 70), 'through': (113, 10.4, 47.5, 60, 12, 58, 70), 'bed_under': (97, 8.7, 54, 112, 9.4, 59, 70), 'tub': (100, 15.6, 25, 104, 12, 18, 75), 'cat': (30, 12.6, 61, 18, 13.5, 65, 55),
         'preview': (47, 14.5, 58, 17, 13.5, 66, 62), 'top': (65.5, 112, 44.01, 65.5, 0, 44, 46)}
CUTS = {'top': 31}
