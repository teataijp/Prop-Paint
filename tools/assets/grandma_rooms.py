"""Furniture and stories of Grandma's House, room by room. Every route climbs one block at a time and leaves 3 blocks of height for seekers."""
import json, math, random
import nbt
from build import Build, DIR
F, A = 8, 24
R = random.Random(23)
pick = lambda *s: R.choice(s)
COL = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black']
GAY = ['red', 'orange', 'yellow', 'lime', 'cyan', 'light_blue', 'blue', 'purple', 'magenta', 'pink']
POTS = ['potted_red_tulip', 'potted_fern', 'potted_blue_orchid', 'potted_allium', 'potted_oxeye_daisy', 'potted_cornflower', 'potted_poppy', 'potted_white_tulip', 'potted_azalea_bush', 'potted_cactus', 'potted_pink_tulip', 'potted_dandelion']

# ---- small kit
def sign(b, x, y, z, facing, *lines, wood='birch'):
    m = [json.dumps(l) for l in (list(lines) + [''] * 4)[:4]]; t = {'messages': m, 'color': 'black', 'has_glowing_text': nbt.Byte(0)}
    b.set(x, y, z, '%s_wall_sign[facing=%s]' % (wood, facing), dict(id='minecraft:sign', front_text=t, back_text={'messages': ['""'] * 4, 'color': 'black', 'has_glowing_text': nbt.Byte(0)}, is_waxed=nbt.Byte(1)))
def pile(b, y, *cells):
    for x, z, *s in cells:
        for i, t in enumerate(s): b.set(x, y + i, z, t)
def lamp(b, *spots, level=15):
    for x, y, z in spots:
        if (x, y, z) not in b.b: b.set(x, y, z, 'light[level=%d]' % level)
def turned(b, o, f):
    """Pastes furniture built elsewhere, f maps x, z to the new x, z."""
    for (x, y, z), v in o.b.items(): X, Z = f(x, z); b.b[(X, y, Z)] = v
def trim(b, x0, y0, z0, x1, y1, z1, planks, log):
    """Frames furniture: planks on an open edge become a stripped log along that edge."""
    n = 'minecraft:' + planks; free = lambda p: b.get(*p)[0] in ('minecraft:air', 'minecraft:light') or not b.get(*p)[0].endswith(('planks', 'log', 'wood', 'concrete', 'granite')); todo = []
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                if b.get(x, y, z)[0] != n: continue
                ax = [any(free((x + s * i, y + s * j, z + s * k)) for s in (-1, 1)) for i, j, k in ((1, 0, 0), (0, 1, 0), (0, 0, 1))]
                if sum(ax) >= 2: todo.append((x, y, z, 'xyz'[ax.index(False)] if False in ax else 'y'))
    for x, y, z, a in todo: b.set(x, y, z, '%s[axis=%s]' % (log, a))
def disc(b, cx, y, cz, r, f):
    for x in range(int(cx - r - 1), int(cx + r + 2)):
        for z in range(int(cz - r - 1), int(cz + r + 2)):
            d = ((x + .5 - cx) ** 2 + (z + .5 - cz) ** 2) ** .5
            if d <= r: s = f(d, x, z); s and (x, y, z) not in b.b and b.set(x, y, z, s)
def rug(b, x0, z0, x1, z1, f, y=F):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, y, z) not in b.b: b.set(x, y, z, f(x - x0, z - z0, min(x - x0, x1 - x, z - z0, z1 - z)) + '_carpet')
def table(b, x0, z0, x1, z1, y, top, leg, edge=None, inset=1):
    """Top blocks at y, legs to the floor below it."""
    b.fill(x0, y, z0, x1, y, z1, lambda x, _, z: edge if edge and (x in (x0, x1) or z in (z0, z1)) else top)
    for x in (x0 + inset, x1 - inset):
        for z in (z0 + inset, z1 - inset): b.fill(x, F, z, x, y - 1, z, leg)
def chair(b, x, z, back, wood='dark_oak', seat='red_wool', y=10, tall=5):
    """Three wide, seat blocks at y, the back towards the given side."""
    d = DIR[back]; b.fill(x - 1, y, z - 1, x + 1, y, z + 1, seat)
    for i in (-1, 1):
        for j in (-1, 1): b.fill(x + i, F, z + j, x + i, y - 1, z + j, wood + '_fence')
    for i in (-1, 0, 1):
        bx, bz = x + (d[0] or i), z + (d[2] or i)
        for k in range(1, tall + 1): b.set(bx, y + k, bz, (wood + '_planks' if k == tall else '%s_fence' % wood) if i == 0 or k < tall else 'stripped_%s_log' % wood) if i == 0 else b.set(bx, y + k, bz, 'stripped_%s_log' % wood)
def book(b, x0, z0, x1, z1, y, colour, spine='z0', h=3):
    """Closed giant book lying flat: covers, paper between them, spine on one side."""
    for k in range(h):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                sp = {'z0': z == z0, 'z1': z == z1, 'x0': x == x0, 'x1': x == x1}[spine]; b.set(x, y + k, z, colour if k in (0, h - 1) or sp else 'bone_block[axis=%s]' % ('x' if spine[0] == 'z' else 'z'))
def jar(b, x, y, z, content, lid='red', h=1):
    for i in range(h): b.set(x, y + i, z, content)
    b.set(x, y + h, z, lid + '_carpet')
def granny(u, v):
    r = max(abs(u % 5 - 2), abs(v % 5 - 2)); return 'yellow_wool' if r == 0 else ['orange_wool', 'light_blue_wool', 'pink_wool', 'lime_wool', 'cyan_wool'][(u // 5 * 3 + v // 5 * 2) % 5] if r == 1 else 'white_wool'
PATCH = ['red_wool', 'white_wool', 'light_blue_glazed_terracotta', 'yellow_wool', 'pink_wool', 'blue_wool', 'white_glazed_terracotta', 'orange_wool', 'cyan_wool', 'yellow_glazed_terracotta', 'lime_wool', 'purple_wool', 'magenta_glazed_terracotta', 'pink_glazed_terracotta']
def patch(u, v): return PATCH[(u // 3 * 5 + v // 3 * 3 + (u // 3) * (v // 3)) % len(PATCH)]
def stripe(i, cols=('red', 'white', 'cyan', 'yellow', 'white', 'magenta')): return cols[i % len(cols)] + '_wool'
def window(b, wall, a0, a1, y0, y1, cloth=('white_wool', 'red_wool'), drop=None, every=4): import map_grandma as M; M.window(b, wall, a0, a1, y0, y1, True, cloth, drop, every)
def leaf(b, *a, **k): import map_grandma as M; M.leaf(b, *a, **k)
def shelf_life(b, x, y, z, kinds, p=.75):
    if (x, y, z) not in b.b and R.random() < p: b.set(x, y, z, pick(*kinds))

# ---- kitchen: terraces
def kitchen(b):
    tk = 'warped_planks'; pn = 'stripped_warped_hyphae'
    def unit(x0, z0, x1, z1, side):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = z == z1 if side == 's' else x == x1; u = x if side == 's' else z
                if not edge: b.set(x, 8, z, 'dark_oak_planks')
                for y in (9, 10, 11): b.set(x, y, z, tk if not edge or u % 4 == 0 else pn if y < 11 else 'stripped_warped_stem[axis=%s]' % ('x' if side == 's' else 'z'))
                b.set(x, 12, z, 'polished_andesite')
                if edge:
                    p = (x, z + 1) if side == 's' else (x + 1, z); b.set(p[0], 12, p[1], 'polished_andesite_slab[type=top]')
                    if u % 4 == 2: b.set(p[0], 10, p[1], 'stone_button[face=wall,facing=%s]' % ('south' if side == 's' else 'east'))
    unit(12, 12, 30, 16, 's'); unit(12, 17, 16, 23, 'e'); unit(12, 31, 16, 35, 'e')
    # sink with the cupboard below it left open
    b.fill(19, 8, 13, 23, 10, 17, None); b.fill(19, 11, 12, 23, 11, 16, 'iron_block'); b.fill(19, 12, 13, 23, 12, 15, 'water'); b.walls(18, 12, 12, 24, 12, 16, 'smooth_quartz'); b.fill(18, 9, 17, 18, 11, 20, tk); b.fill(18, 10, 18, 18, 10, 19, pn)
    pile(b, 8, (19, 13, 'cauldron', 'sponge'), (20, 13, 'lime_concrete', 'white_concrete'), (22, 13, 'wet_sponge'), (23, 13, 'barrel[facing=up]', 'potted_cactus'), (23, 14, 'water_cauldron[level=3]'), (19, 15, 'yellow_concrete'))
    b.fill(21, 13, 12, 21, 16, 12, 'light_gray_concrete'); b.fill(21, 16, 13, 21, 16, 14, 'light_gray_concrete'); b.set(21, 15, 14, 'lightning_rod[facing=down]')
    for x, c in ((20, 'red'), (22, 'light_blue')): b.set(x, 13, 12, c + '_glazed_terracotta')
    window(b, 'north', 16, 25, 14, 20, ('red_wool', 'white_wool'), 15)
    # drawers pulled out as steps
    for k, z in enumerate((21, 20, 19, 18)):
        b.fill(26, 8 + k, 17, 29, 8 + k, z, 'birch_planks'); b.fill(26, 8 + k, z, 29, 8 + k, z, tk); b.set(27, 8 + k, z + 1, 'stone_button[face=wall,facing=south]') if k < 3 else None
    for x in (27, 28): b.set(x, 11, 17, 'light_gray_wool')
    # stove
    b.fill(12, 8, 24, 16, 11, 30, 'white_concrete'); b.fill(12, 12, 24, 16, 12, 30, 'polished_blackstone'); b.fill(16, 8, 24, 16, 8, 30, 'black_concrete')
    b.fill(16, 9, 25, 16, 10, 29, 'orange_stained_glass'); b.fill(15, 9, 25, 15, 10, 29, 'shroomlight'); b.set(15, 9, 27, 'brown_mushroom_block'); b.set(15, 9, 26, 'brown_mushroom_block'); b.set(15, 9, 28, 'brown_mushroom_block')
    for z in range(24, 31, 2): b.set(17, 11, z, 'polished_blackstone_button[face=wall,facing=east]')
    b.fill(17, 10, 26, 17, 10, 28, 'iron_trapdoor[half=top,facing=west]')
    for x in range(12, 16):                                    # soup
        for z in range(24, 28):
            r = x in (12, 15) or z in (24, 27); b.fill(x, 13, z, x, 15, z, 'light_gray_concrete' if r else None); r or (b.set(x, 13, z, 'shroomlight'), b.set(x, 14, z, 'orange_stained_glass'))
    b.set(12, 15, 25, 'gray_concrete'); b.set(16, 15, 25, 'gray_concrete_powder'); b.set(16, 15, 26, 'gray_concrete_powder')
    b.fill(12, 18, 23, 15, 18, 31, 'cut_copper'); b.fill(12, 19, 24, 14, 20, 30, 'cut_copper'); b.fill(12, 21, 25, 13, 21, 29, 'cut_copper'); lamp(b, (14, 17, 25), (14, 17, 29), level=12)
    for z in (31, 32, 33, 34, 35): b.set(12, 13, z, pick('barrel[facing=up]', 'decorated_pot[facing=east]', 'white_concrete')) if z % 2 else None
    b.set(12, 14, 33, 'potted_fern'); b.set(14, 13, 34, 'cake'); b.set(15, 13, 32, 'cake[bites=2]'); b.set(13, 13, 32, 'brown_mushroom_block')
    # tea towel knitted, over the oven rail
    # bread bin and spice rack
    b.fill(12, 13, 17, 14, 13, 19, 'hay_block[axis=z]'); b.fill(12, 14, 17, 13, 14, 18, 'hay_block[axis=z]'); b.fill(15, 13, 17, 15, 13, 19, 'spruce_trapdoor[facing=west,open=true]'); b.set(12, 15, 17, 'hay_block[axis=x]')
    for y in (16, 19):
        b.fill(12, y - 1, 18, 13, y - 1, 23, 'birch_planks')
        for z in range(18, 24):
            for x in (12, 13):
                if R.random() < .72: b.set(x, y, z, pick('red_candle[candles=3]', 'flower_pot', 'potted_red_mushroom', 'potted_brown_mushroom', 'orange_concrete', 'green_concrete', 'yellow_candle[candles=2]', 'brown_terracotta', 'potted_dead_bush', 'decorated_pot'))
    sign(b, 14, 15, 20, 'east', 'PAPRIKA', 'MORE PAPRIKA', 'DUST'); sign(b, 14, 18, 21, 'east', '', 'NOT SPICE')
    # fridge, door open, shelves reached over the bottles in the door
    b.fill(32, 8, 12, 37, 20, 16, 'white_concrete'); b.fill(33, 9, 13, 36, 19, 16, None); b.fill(33, 9, 12, 36, 19, 12, 'light_blue_concrete'); b.fill(32, 21, 12, 37, 21, 16, 'smooth_quartz_slab')
    for y in (11, 15): b.fill(33, y, 13, 36, y, 15, 'light_blue_stained_glass')
    b.fill(33, 20, 13, 36, 20, 15, 'sea_lantern'); b.fill(31, 8, 17, 31, 20, 22, 'white_concrete'); b.fill(31, 12, 23, 31, 15, 23, 'iron_block')
    for i, z in enumerate((22, 21, 20, 19, 18)):               # steps in the door
        b.fill(32, 8, z, 32, 8 + min(i, 3), z, pick('white_concrete', 'lime_concrete', 'orange_concrete', 'white_wool'))
    b.set(32, 12, 18, None); b.set(32, 11, 17, 'red_concrete'); b.fill(32, 8, 17, 32, 10, 17, 'red_concrete')
    pile(b, 9, (33, 13, 'melon'), (34, 13, 'melon', None), (36, 13, 'pumpkin'), (36, 14, 'pumpkin'), (35, 13, 'slime_block')); pile(b, 12, (33, 13, 'cake'), (34, 13, 'yellow_concrete', 'yellow_concrete'), (36, 13, 'melon', 'melon'), (36, 14, 'honeycomb_block'), (33, 14, 'cake[bites=3]')); pile(b, 16, (33, 13, 'red_mushroom_block'), (34, 13, 'white_concrete', 'white_concrete'), (35, 13, 'white_concrete', 'light_blue_concrete'), (36, 13, 'cake'), (36, 15, 'honey_block'), (34, 14, 'white_concrete'))
    for y in (13, 14): b.set(37, y, 17, None)
    # magnets on the door and the shopping list
    for i, (y, z) in enumerate(((17, 18), (17, 20), (15, 19), (18, 21), (14, 21))): b.set(30, y, z, ('stone_button', 'polished_blackstone_button', 'oak_button', 'crimson_button', 'warped_button')[i] + '[face=wall,facing=west]')
    sign(b, 30, 15, 21, 'west', 'EGGS', 'WOOL', 'CAT FOOD', 'WOOL', wood='mangrove')
    for y in (13, 19): b.fill(31, y, 18, 31, y, 22, 'light_blue_concrete'); b.fill(32, y, 12, 32, y, 12, 'light_blue_concrete')
    b.fill(31, 8, 12, 31, 12, 12, 'ladder[facing=east]') # at the far end, or a seeker who falls in behind it stays there
    # table, two stools, steps of flour and tins
    table(b, 21, 23, 30, 30, 12, 'birch_planks', 'stripped_birch_log', 'birch_planks')
    for x, z in ((19, 26), (25, 32)):
        b.fill(x - 1, 10, z - 1, x, 10, z, 'red_wool'); b.fill(x - 1, 9, z - 1, x, 9, z, 'birch_fence'); b.fill(x - 1, 8, z - 1, x, 8, z, 'birch_fence')
    pile(b, 8, (31, 29, 'white_wool', 'white_wool', 'white_wool', 'white_wool'), (31, 30, 'white_wool', 'white_wool', 'white_wool'), (31, 31, 'barrel[facing=up]', 'barrel[facing=up]'), (30, 32, 'barrel[facing=east]'), (32, 31, 'white_wool'), (32, 30, 'white_wool', 'light_gray_wool'), (32, 29, 'light_gray_wool'))
    sign(b, 33, 9, 30, 'east', 'FLOUR', '', '(or dust)')
    pile(b, 13, (22, 24, 'cake'), (23, 23, 'cake'), (22, 26, 'cake[bites=1]'), (28, 24, 'melon'), (29, 24, 'melon'), (28, 28, 'white_wool', 'white_wool'), (29, 28, 'white_wool'), (26, 29, 'candle[candles=3,lit=true]'), (29, 26, 'pumpkin'), (26, 24, 'potted_red_tulip'), (21, 29, 'barrel[facing=up]'))
    rug(b, 20, 18, 25, 20, lambda u, v, e: ('red', 'white')[(u // 2) % 2] if e else 'cyan')
    for x in range(21, 32):
        for z in range(22, 32): (x, F, z) in b.b or R.random() < .06 and b.set(x, F, z, 'white_carpet')
    # corners: apples, cat's bowl, broom, bin, sacks
    pile(b, 8, (36, 33, 'barrel[facing=up]', 'red_wool'), (37, 33, 'barrel[facing=up]', 'lime_wool'), (37, 34, 'spruce_planks', 'spruce_planks', 'red_concrete'), (36, 34, 'spruce_planks', 'barrel[facing=west]'), (37, 35, 'spruce_planks', 'spruce_planks', 'spruce_planks'), (35, 35, 'melon'), (36, 35, 'pumpkin'), (37, 32, 'melon'), (34, 35, 'potted_azalea_bush'),
         (18, 34, 'packed_mud', 'packed_mud', 'packed_mud'), (19, 34, 'packed_mud', 'packed_mud'), (18, 35, 'packed_mud', 'packed_mud', 'packed_mud', 'hay_block[axis=x]'), (19, 35, 'packed_mud', 'melon'), (36, 19, 'water_cauldron[level=2]'), (36, 21, 'light_blue_concrete'), (36, 20, 'light_blue_concrete'), (37, 20, 'light_blue_concrete'), (37, 19, 'light_blue_concrete'), (37, 21, 'light_blue_concrete'))
    rug(b, 34, 18, 35, 22, lambda u, v, e: 'light_blue' if (u + v) % 2 else 'white'); sign(b, 35, 8, 20, 'west', '', 'CAT', '(ours)')
    # high shelf over the pantry door with preserving pots
    b.fill(35, 19, 25, 37, 19, 34, 'birch_slab[type=top]')
    for z in range(25, 35): b.set(37, 20, z, pick('cauldron', 'decorated_pot[facing=west]', 'copper_block', 'cut_copper', 'cauldron', 'waxed_exposed_copper')) if z % 2 else None
    lamp(b, (25, 19, 26), level=15); lamp(b, (18, 18, 20), (34, 18, 28), (28, 18, 18), (20, 16, 32), level=12)

# ---- pantry: dense pocket
def pantry(b):
    fill = ['orange_stained_glass', 'red_stained_glass', 'magenta_stained_glass', 'lime_stained_glass', 'yellow_stained_glass', 'purple_stained_glass', 'honey_block', 'packed_mud', 'white_concrete']
    def rack(x0, x1, z0, z1, face, tops=(10, 13, 16, 19)):
        for y in tops: b.fill(x0, y, z0, x1, y, z1, 'birch_planks')
        for z in (z0, z1): b.fill(x0, 8, z, x1, 21, z, 'stripped_birch_log')
        for y in (8,) + tuple(t + 1 for t in tops[:-1]):
            k = R.randrange(4)
            for z in range(z0 + 1, z1):
                for x in range(x0, x1 + 1):
                    r = R.random(); h = 2
                    if r < .2: continue
                    s = k if R.random() < .75 else R.randrange(4)
                    if s == 0: b.set(x, y, z, pick(*fill)); r > .45 and b.set(x, y + 1, z, pick('red', 'white', 'light_blue', 'yellow') + '_carpet')
                    elif s == 1: b.set(x, y, z, 'barrel[facing=%s]' % face); r > .6 and b.set(x, y + 1, z, 'barrel[facing=up]')
                    elif s == 2: b.set(x, y, z, pick('white_wool', 'light_gray_wool', 'brown_wool', 'white_wool')); r > .7 and b.set(x, y + 1, z, 'white_wool')
                    else: b.set(x, y, z, pick('melon', 'pumpkin', 'hay_block', 'decorated_pot[facing=%s]' % face, 'yellow_concrete', 'dried_kelp_block', 'cake'))
    rack(41, 42, 12, 25, 'east'); rack(49, 50, 12, 15, 'west'); rack(49, 50, 20, 31, 'west'); rack(45, 46, 15, 25, 'east', (10, 13))
    for z in (15, 25): b.fill(45, 14, z, 46, 21, z, None)
    for z in range(16, 25):
        for x in (45, 46): R.random() < .6 and b.set(x, 14, z, pick('barrel[facing=up]', 'red_stained_glass', 'orange_stained_glass', 'decorated_pot[facing=east]', 'cake', 'lime_stained_glass', 'white_wool'))
    for x, y, z, f, t in ((43, 12, 14, 'east', ('SUGAR',)), (43, 12, 18, 'east', ('', 'NOT SUGAR')), (43, 15, 22, 'east', ('PLUM', '1987')), (48, 12, 22, 'west', ('GOOD JAM',)), (48, 12, 26, 'west', ('SO-SO JAM',)), (48, 15, 14, 'west', ('PICKLED', 'PICKLES')), (44, 10, 20, 'west', ('SOUP', 'FOR CATS'))): sign(b, x, y - 2 if y == 12 else y - 2, z, f, *t, wood='spruce')
    # crates up to the shelf on the mouse's roof
    b.fill(41, 11, 32, 50, 11, 35, 'spruce_planks'); b.fill(41, 12, 32, 50, 21, 35, None); b.fill(41, 22, 32, 50, 22, 35, 'spruce_planks')
    pile(b, 8, (43, 31, 'barrel[facing=up]', 'spruce_planks', 'barrel[facing=up]'), (44, 31, 'spruce_planks', 'barrel[facing=north]', 'spruce_planks'), (43, 30, 'spruce_planks', 'barrel[facing=up]'), (44, 30, 'barrel[facing=up]', 'spruce_planks'), (43, 29, 'spruce_planks'), (44, 29, 'spruce_planks'), (45, 31, 'white_wool', 'white_wool'), (46, 31, 'white_wool'), (45, 30, 'white_wool'))
    pile(b, 12, (41, 35, 'yellow_concrete', 'yellow_concrete'), (42, 35, 'yellow_concrete', 'yellow_concrete'), (42, 34, 'yellow_concrete'), (41, 34, 'yellow_concrete', 'yellow_concrete'), (45, 35, 'barrel[facing=north]', 'barrel[facing=north]'), (46, 35, 'barrel[facing=north]', 'barrel[facing=up]'), (47, 35, 'barrel[facing=north]'), (49, 35, 'white_wool', 'white_wool'), (50, 35, 'white_wool', 'white_wool', 'light_gray_wool'), (50, 34, 'light_gray_wool'), (50, 32, 'pumpkin', 'pumpkin'), (49, 34, 'hay_block[axis=x]'))
    sign(b, 43, 13, 35, 'north', '', 'CHEESE', '(guarded)'); b.fill(41, 22, 32, 50, 22, 35, 'spruce_planks')
    b.set(47, 21, 18, 'chain'); b.set(47, 20, 18, 'lantern[hanging=true]'); b.set(44, 21, 27, 'chain'); b.set(44, 20, 27, 'lantern[hanging=true]'); b.set(46, 21, 33, 'lantern[hanging=true]'); b.set(47, 21, 13, 'lantern[hanging=true]')
    lamp(b, (43, 15, 20), (48, 12, 24), (44, 14, 13), level=10)
    # gingham edging on the shelves, a real chest and crafting table beside the giant racks
    for x, z0, z1 in ((43, 13, 24), (48, 21, 30)):
        for z in range(z0, z1 + 1): b.get(x, 13, z)[0] == 'minecraft:air' and b.set(x, 13, z, ('red', 'white')[z % 2] + '_wall_banner[facing=%s]' % ('east' if x == 43 else 'west'))
    b.set(44, 8, 13, 'chest[facing=south]'); b.set(45, 8, 13, 'crafting_table'); b.set(45, 9, 13, 'cake')

# ---- behind the skirting
def mouse(b):
    b.fill(41, 8, 33, 50, 10, 37, None); b.fill(41, 11, 33, 50, 11, 37, 'spruce_planks'); b.fill(41, 7, 33, 50, 7, 37, lambda x, y, z: 'birch_planks' if (x + z) % 3 else 'stripped_birch_log[axis=x]')
    for x in range(41, 51): b.set(x, 8, 33, None); b.fill(x, 8, 32, x, 10, 32, 'bricks')
    b.fill(42, 8, 38, 42, 8, 38, None); b.fill(47, 8, 38, 48, 8, 38, None); b.fill(44, 8, 38, 45, 9, 38, 'iron_bars')
    b.set(48, 8, 32, None)                                     # to the pantry
    b.fill(38, 8, 34, 40, 8, 34, None); b.fill(51, 8, 34, 53, 8, 34, None)   # straight through: kitchen, flat, dining room
    for x in (39, 52): b.set(x, 8, 34, 'spruce_trapdoor[facing=north,open=true]')
    b.set(41, 8, 36, 'spruce_stairs[facing=west]'); b.set(41, 8, 37, 'spruce_stairs[facing=west]'); b.bed(49, 8, 36, 'red_bed', 'east'); b.set(50, 8, 35, 'chest[facing=west]'); b.set(43, 8, 35, 'spruce_fence'); b.set(43, 9, 35, 'spruce_pressure_plate'); b.set(50, 9, 35, 'candle[candles=2,lit=true]'); b.set(41, 8, 33, 'yellow_concrete'); b.set(42, 8, 33, 'yellow_concrete'); b.set(41, 9, 33, 'yellow_concrete'); b.set(47, 10, 35, 'lantern[hanging=true]'); b.set(43, 10, 36, 'lantern[hanging=true]')
    b.set(45, 8, 33, 'bookshelf'); b.set(46, 8, 33, 'bookshelf'); b.set(45, 9, 33, 'potted_poppy'); b.fill(44, 8, 36, 45, 8, 36, 'red_carpet'); b.fill(44, 8, 35, 45, 8, 35, 'orange_carpet'); b.set(46, 9, 37, 'spruce_wall_sign[facing=north]') ; sign(b, 46, 9, 39, 'south', '', 'TENANT', '', '(rent: cheese)', wood='spruce')
    # sewing room to bathroom, bathroom to bedroom
    for zs, a, c in ((33, 79, 88), (48, 94, 99)):
        b.fill(a, 8, zs, c, 8, zs, None); b.set(a, 8, zs - 1, None); b.set(c, 8, zs + 1, None); b.set((a + c) // 2, 8, zs - 1 if zs == 33 else zs + 1, None); b.set(a + 3, 8, zs, 'spruce_trapdoor[facing=north,open=true]'); b.set(a + 7, 9, zs, 'lantern[hanging=true]')

# ---- dining room
def dining(b):
    table(b, 60, 17, 67, 28, 12, 'white_wool', 'stripped_oak_log')
    for x in range(60, 68):                                    # tablecloth with a scalloped hem
        for z in range(17, 29):
            edge = x in (60, 67) or z in (17, 28)
            if edge: b.set(x, 11, z, 'white_wool' if (x + z) % 3 else 'red_wool')
            else: b.set(x, 11, z, 'dark_oak_planks'); b.set(x, 12, z, 'red_wool' if x in (63, 64) else 'white_wool')
    for x in (61, 66):
        for z in (18, 27): b.fill(x, 8, z, x, 11, z, 'stripped_oak_log')
    for z in (19, 25): chair(b, 58, z, 'west', 'oak', seat='red_wool'); chair(b, 69, z, 'east', 'oak', seat='red_wool')
    chair(b, 63, 15, 'north', 'oak', seat='yellow_wool', tall=6); chair(b, 64, 30, 'south', 'oak', seat='cyan_wool', tall=6)
    # places: plate, cup, knife; the middle carries the feast
    for x, z in ((61, 19), (61, 25), (66, 19), (66, 25)):
        b.set(x, 13, z, pick('quartz_slab', 'smooth_quartz_slab')); b.set(x, 13, z + 1, 'white_candle[candles=1]') ; b.set(x, 13, z - 1, 'iron_trapdoor[half=bottom]')
    pile(b, 13, (63, 18, 'cake'), (64, 20, 'cake'), (63, 22, 'hay_block[axis=z]'), (63, 23, 'hay_block[axis=z]'), (64, 23, 'melon'), (64, 25, 'pumpkin'), (63, 26, 'cake'), (65, 22, 'red_concrete'), (62, 27, 'decorated_pot[facing=south]'), (65, 27, 'cake[bites=4]'), (66, 22, 'red_candle[candles=4,lit=true]'), (61, 22, 'red_candle[candles=4,lit=true]'), (64, 17, 'potted_pink_tulip'))
    pile(b, 8, (59, 31, 'bookshelf'), (60, 31, 'red_terracotta', 'bookshelf'), (61, 31, 'bookshelf', 'cyan_glazed_terracotta', None), (57, 22, 'red_wool'), (71, 22, 'yellow_wool'))
    b.set(62, 10, 31, None)
    for i, (x, z) in enumerate(((60, 30), (61, 30), (62, 30))): b.fill(x, 8, z, x, 8 + i, z, pick('bookshelf', 'chiseled_bookshelf[facing=south,slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]', 'red_terracotta'))
    # sideboard on the north wall with steps of tins
    b.fill(58, 8, 12, 69, 11, 13, lambda x, y, z: 'stripped_dark_oak_log[axis=x]' if y in (8, 11) else 'dark_oak_planks' if x % 4 else 'stripped_dark_oak_log'); b.fill(58, 12, 12, 69, 12, 13, 'polished_granite')
    for x in (60, 64, 67): b.set(x, 10, 14, 'warped_button[face=wall,facing=south]') if x != 64 else None
    pile(b, 8, (57, 12, 'barrel[facing=up]', 'cut_copper', 'barrel[facing=up]', 'cut_copper'), (56, 12, 'cut_copper', 'barrel[facing=up]', 'cut_copper'), (55, 12, 'barrel[facing=up]', 'red_concrete'), (54, 12, 'cut_copper'), (57, 13, 'cut_copper', 'barrel[facing=up]', 'red_concrete'), (56, 13, 'barrel[facing=up]', 'red_concrete'), (55, 13, 'cut_copper'))
    pile(b, 13, (59, 12, 'decorated_pot[facing=south]'), (60, 13, 'quartz_slab'), (68, 12, 'potted_blue_orchid'), (69, 12, 'decorated_pot[facing=south]'), (69, 13, 'candle[candles=3,lit=true]'), (61, 12, 'flower_pot'))
    window(b, 'north', 60, 68, 16, 20, ('yellow_wool', 'white_wool'), 14)
    # china cabinet on the east wall
    b.fill(72, 8, 27, 73, 20, 35, 'dark_oak_planks'); b.fill(72, 21, 27, 73, 21, 35, 'dark_oak_slab')
    for y0 in (9, 12, 15, 18):
        b.fill(72, y0, 28, 72, y0 + 1, 34, None)
        for z in range(28, 35): R.random() < .8 and b.set(72, y0, z, pick('white_glazed_terracotta', 'light_blue_glazed_terracotta', 'decorated_pot[facing=west]', 'quartz_block', 'blue_glazed_terracotta', 'flower_pot', 'white_candle[candles=3]', 'quartz_slab'))
    for i, z in enumerate((31, 32, 33)): b.fill(71, 8, z + 1, 71, 8 + i, z + 1, ('birch_planks', 'red_terracotta', 'bookshelf')[i])
    for y in (12, 13): b.fill(72, y, 33, 72, y, 34, None)
    # family portraits: glazed squares in dark frames on the west wall
    leaf(b, 60, 35, 'z', -1, 3, 10, 'dark_oak_planks', 'crimson_planks'); leaf(b, 67, 35, 'z', -1, 3, 10, 'dark_oak_planks', 'crimson_planks')
    trim(b, 57, 8, 12, 70, 12, 13, 'dark_oak_planks', 'stripped_oak_log'); trim(b, 72, 8, 27, 73, 20, 35, 'dark_oak_planks', 'stripped_oak_log')
    for x in (59, 62, 65, 68): b.set(x, 10, 14, 'warped_button[face=wall,facing=south]')
    b.fill(68, 8, 14, 68, 12, 14, 'ladder[facing=south]')
    # serving trolley in the corner, dropped napkins
    b.fill(55, 9, 33, 58, 9, 35, 'spruce_slab[type=top]'); [b.set(x, 8, z, 'spruce_fence') for x in (55, 58) for z in (33, 35)]; pile(b, 10, (55, 34, 'cake'), (56, 35, 'melon'), (57, 33, 'flower_pot'), (58, 35, 'water_cauldron[level=3]'))
    rug(b, 56, 14, 71, 31, lambda u, v, e: ('red', 'yellow', 'red', 'black', 'red')[min(e, 4)] if e < 4 else ('red', 'pink')[(u // 2 + v // 2) % 2])
    lamp(b, (63, 18, 22), level=15); lamp(b, (56, 17, 33), (56, 17, 14), (71, 17, 14), level=11)
    for x, z, c in ((58, 19, 'white'), (58, 25, 'white'), (69, 19, 'white'), (69, 25, 'white'), (63, 15, 'red'), (64, 30, 'white')): b.set(x, 10, z, c + '_wool')
    # a table and chairs of ordinary size, for the mouse, next to the real thing
    b.set(71, 8, 24, 'oak_fence'); b.set(71, 9, 24, 'oak_pressure_plate'); b.set(71, 8, 23, 'oak_stairs[facing=north]'); b.set(71, 8, 25, 'oak_stairs[facing=south]')

# ---- living room
def living(b):
    # chimney breast, hearth, mantel
    br = lambda x, y, z: pick('bricks', 'bricks', 'bricks', 'granite') if y < 23 else 'bricks'
    b.fill(12, 8, 46, 15, 23, 60, br); b.fill(12, 8, 50, 15, 13, 56, None); b.fill(11, 8, 50, 11, 13, 56, 'blackstone'); b.fill(12, 7, 49, 18, 7, 57, 'polished_granite'); b.fill(12, 14, 50, 15, 14, 56, 'polished_blackstone_bricks')
    b.fill(12, 15, 45, 17, 15, 61, 'stripped_dark_oak_log[axis=z]'); b.fill(16, 14, 46, 16, 14, 60, 'dark_oak_stairs[facing=west,half=top]')
    for z in (46, 60): b.fill(16, 8, z, 16, 13, z, 'stripped_dark_oak_log')
    for z in range(51, 56): b.set(13, 8, z, 'oak_log[axis=z]' if z % 2 else 'spruce_log[axis=x]'); b.set(12, 8, z, 'magma_block'); b.set(12, 9, z, 'campfire[lit=true]')
    b.set(13, 9, 52, 'campfire[lit=true]'); b.set(13, 9, 54, 'campfire[lit=true]'); b.set(13, 9, 53, 'stripped_oak_log[axis=z]')
    pile(b, 16, (13, 46, 'red_candle[candles=4,lit=true]'), (14, 47, 'candle[candles=3,lit=true]'), (13, 49, 'decorated_pot[facing=east]'), (13, 57, 'potted_blue_orchid'), (14, 59, 'candle[candles=4,lit=true]'))
    b.fill(16, 17, 49, 16, 22, 57, 'stripped_birch_log[axis=z]'); b.fill(16, 18, 50, 16, 21, 56, 'white_wool')      # the sampler
    for i, z in enumerate((50, 56)): [b.set(16, y, z, ('red_wool', 'lime_wool')[(y + i) % 2]) for y in range(18, 22)]
    # logs: a stair of firewood to the mantel
    for i, z in enumerate(range(69, 61, -1)):
        for x in range(12, 16):
            for y in range(8, 9 + min(i, 7)): b.set(x, y, z, pick('oak_log', 'birch_log', 'spruce_log', 'oak_log', 'stripped_oak_log') + '[axis=x]')
    b.fill(12, 8, 62, 15, 14, 62, lambda x, y, z: pick('oak_log', 'birch_log', 'spruce_log') + '[axis=x]'); b.fill(12, 15, 62, 15, 15, 62, None)
    # hearth tools and rug of the cat
    pile(b, 8, (17, 47, 'cauldron'), (17, 59, 'barrel[facing=up]', 'spruce_log'), (16, 58, None))
    # round braided rug
    ring = ['red', 'red', 'orange', 'yellow', 'white', 'cyan', 'cyan', 'white', 'red', 'orange', 'white', 'cyan']
    disc(b, 29, F, 50, 11.5, lambda d, x, z: x > 18 and ring[int(d)] + '_carpet')
    # sofa, built facing west and turned to face north, so the clock's back door shows the whole room
    house, b = b, Build()
    red = lambda x, y, z: 'red_wool' if (x + y + z) % 7 else 'red_terracotta'
    for x in (30, 38):
        for z in (45, 53, 62): b.set(x, 8, z, 'stripped_dark_oak_log')
    b.fill(30, 9, 45, 38, 9, 62, 'dark_oak_planks'); b.fill(30, 10, 47, 36, 10, 60, red); b.fill(36, 10, 45, 38, 15, 62, red); b.fill(37, 16, 46, 38, 16, 61, red)
    for z in (45, 46, 61, 62): b.fill(30, 10, z, 36, 12 if z in (45, 62) else 13, z, red)
    for z in (51, 56): b.fill(30, 10, z, 35, 10, z, 'red_terracotta')
    for p in [q for q, v in b.b.items() if v[0].endswith(('red_wool', 'red_terracotta')) and sum((q[0] + i, q[1] + j, q[2] + k) not in b.b for i, j, k in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, 0, 1), (0, 0, -1))) >= 2]: b.set(*p, 'pink_wool')   # piping
    for x in range(30, 39):
        for z in range(45, 63): (x in (30, 38) or z in (45, 62)) and b.set(x, 9, z, ('yellow_wool', 'orange_wool')[(x + z) % 2])   # fringe
    for x in range(30, 39):                                    # the granny blanket: over the back, the seat and down the front
        for z in range(50, 60):
            for y in (17, 16, 15, 14, 13, 12, 11, 10, 9, 8):
                p = (x, y, z)
                if p in b.b and b.b[p][0].endswith(('red_wool', 'red_terracotta', 'pink_wool', 'yellow_wool', 'orange_wool')) and ((x, y + 1, z) not in b.b or x in (30, 36, 38) and (x - 1 if x < 38 else x + 1, y, z) not in b.b): b.set(*p, granny(z, x + y if x < 38 else 47 - y))
    pile(b, 11, (34, 47, 'yellow_wool', 'yellow_wool'), (35, 47, 'yellow_wool', 'yellow_wool', 'yellow_wool'), (35, 48, 'cyan_wool', 'cyan_wool'), (34, 48, 'cyan_wool'), (35, 60, 'magenta_glazed_terracotta', 'magenta_glazed_terracotta'), (34, 60, 'magenta_glazed_terracotta')); pile(b, 14, (35, 46, 'red_wool'), (35, 61, 'red_wool')); b.set(35, 15, 61, 'red_wool')
    # way up: cushion, wool box, sofa
    pile(b, 8, (28, 46, 'yellow_wool'), (28, 47, 'yellow_wool'), (29, 46, 'yellow_wool', 'light_blue_wool'), (29, 47, 'yellow_wool', 'light_blue_wool'), (28, 61, 'barrel[facing=up]'), (29, 61, 'barrel[facing=up]', 'barrel[facing=up]'), (29, 62, 'barrel[facing=up]', 'lime_wool'), (28, 62, 'pink_wool'))
    pile(b, 8, (39, 47, 'barrel[facing=up]', 'barrel[facing=up]'), (39, 57, 'pink_wool', 'light_blue_wool'))
    sofa, b = b, house; turned(b, sofa, lambda x, z: (z - 22, x + 25)); b.fill(41, 8, 59, 41, 13, 59, 'ladder[facing=east]')
    # coffee table with tea, turned like the sofa
    b = Build()
    table(b, 21, 49, 26, 58, 11, 'spruce_planks', 'stripped_spruce_log', 'dark_oak_planks')
    pile(b, 12, (22, 50, 'cake'), (25, 50, 'candle[candles=2,lit=true]'), (22, 57, 'cake[bites=2]'), (22, 58, 'potted_oxeye_daisy'), (21, 55, 'quartz_slab')); book(b, 24, 55, 26, 57, 12, 'cyan_glazed_terracotta', 'x0', 2)
    tea, b = b, house; turned(b, tea, lambda x, z: (z - 24, x + 26))
    pile(b, 8, (24, 48, 'bookshelf', 'bookshelf', 'bookshelf'), (23, 48, 'bookshelf', 'red_terracotta'), (22, 48, 'cyan_glazed_terracotta'), (24, 49, 'bookshelf', 'cyan_glazed_terracotta', 'bookshelf'), (23, 49, 'bookshelf', 'bookshelf'), (22, 49, 'bookshelf'))
    # television with a test card, video tapes as steps
    b.fill(29, 8, 39, 41, 10, 43, lambda x, y, z: 'dark_oak_planks' if y in (8, 10) or x in (29, 35, 41) else None); b.fill(30, 9, 39, 40, 9, 40, 'dark_oak_planks')
    b.fill(30, 11, 39, 40, 18, 43, 'spruce_planks')
    bars = ['white', 'yellow', 'light_blue', 'lime', 'magenta', 'red', 'blue']
    for i, c in enumerate(bars): b.fill(31 + i, 14, 43, 31 + i, 17, 43, c + '_concrete'); b.set(31 + i, 13, 43, ['blue', 'black', 'magenta', 'black', 'light_blue', 'black', 'white'][i] + '_concrete'); b.set(31 + i, 12, 43, ['white', 'gray', 'light_gray', 'white', 'black', 'gray', 'black'][i] + '_concrete')
    b.fill(39, 12, 43, 39, 17, 43, 'dark_oak_planks'); b.set(39, 16, 44, 'polished_blackstone_button[face=wall,facing=south]'); b.set(39, 14, 44, 'stone_button[face=wall,facing=south]'); b.set(39, 12, 44, 'oak_button[face=wall,facing=south]')
    for x in (31, 33, 37, 39): b.set(x, 9, 41, pick('black_concrete', 'barrel[facing=south]', 'bookshelf')); b.set(x, 9, 42, 'black_concrete') if x != 33 else None
    pile(b, 8, (42, 42, 'black_concrete', 'black_concrete', 'black_concrete'), (43, 42, 'black_concrete', 'white_concrete'), (44, 42, 'black_concrete'), (42, 41, 'black_concrete', 'white_concrete', 'black_concrete')); pile(b, 11, (41, 42, 'cyan_wool'), (41, 41, 'cyan_wool', 'cyan_wool')); b.fill(41, 11, 39, 41, 13, 40, 'bookshelf'); b.fill(41, 14, 39, 41, 14, 39, 'bookshelf'); b.set(41, 13, 41, None)
    b.set(41, 12, 41, 'cyan_wool'); b.set(41, 13, 40, 'bookshelf'); b.fill(41, 14, 39, 41, 15, 39, 'bookshelf'); b.set(41, 14, 40, 'red_terracotta'); b.set(41, 13, 41, 'red_terracotta'); b.set(41, 11, 43, 'yellow_wool')
    pile(b, 19, (32, 40, 'potted_fern'), (35, 41, 'decorated_pot[facing=south]'), (38, 40, 'white_carpet')); rug(b, 31, 39, 39, 42, lambda u, v, e: 'white' if (u + v) % 2 else 'pink', 19)
    # south wall: window, bookcase that climbs to the curtain rail
    window(b, 'south', 18, 26, 11, 20, ('yellow_wool', 'yellow_wool', 'white_wool'), 8); window(b, 'west', 41, 43, 12, 19, ('yellow_wool', 'white_wool'), 11)
    b.fill(30, 8, 68, 39, 20, 70, 'dark_oak_planks')
    for k, y in enumerate((9, 12, 15, 18)):
        b.fill(31, y, 68, 38, y + 1, 69, None)
        for x in range(31, 39):
            r = R.random(); s = 'bookshelf' if r < .5 else 'chiseled_bookshelf[facing=north,slot_%d_occupied=true,slot_%d_occupied=true,slot_5_occupied=true]' % (R.randrange(3), 3 + R.randrange(2)) if r < .7 else None
            if s: b.set(x, y, 69, s); R.random() < .6 and b.set(x, y + 1, 69, 'bookshelf')
            elif r < .92: b.set(x, y, 69, pick('decorated_pot[facing=north]', 'potted_azalea_bush', 'lantern', 'red_terracotta', 'cyan_glazed_terracotta', 'yellow_terracotta'))
            if k and R.random() < .3: b.set(x, y, 68, pick('bookshelf', 'candle[candles=2]', 'flower_pot', 'cyan_glazed_terracotta'))
    b.fill(29, 21, 67, 40, 21, 70, 'dark_oak_slab')
    for i in range(12):                                        # fallen books beside it, one step per block
        x, z = ((29 - i, 67) if i < 1 else (0, 0))
    steps = [(26, 66), (27, 66), (28, 66), (29, 66), (29, 67)]
    for i, (x, z) in enumerate(steps): b.fill(x, 8, z, x, 8 + i, z, lambda a, y, c: ('bookshelf', 'red_terracotta', 'bookshelf', 'cyan_glazed_terracotta', 'bookshelf')[(y + a) % 5])
    b.fill(30, 11, 67, 38, 11, 67, 'dark_oak_slab[type=top]'); b.set(39, 11, 67, 'dark_oak_slab[type=top]')
    # rocking chair corner: basket of wool
    b.walls(18, 8, 66, 22, 10, 69, 'stripped_oak_log[axis=x]'); b.fill(19, 8, 67, 21, 9, 68, lambda x, y, z: pick(*GAY) + '_wool'); b.set(20, 10, 67, 'red_wool'); b.set(21, 10, 68, 'cyan_wool'); b.set(17, 8, 66, 'yellow_wool'); b.set(17, 8, 67, 'orange_wool'); b.set(17, 9, 67, 'pink_wool'); b.set(23, 8, 68, 'light_blue_wool')
    b.fill(20, 9, 66, 20, 10, 66, None)
    # toy village on a play mat, blocks around it
    disc(b, 45.5, F, 65.5, 5.2, lambda d, x, z: 'lime_carpet' if d > 1 else 'lime_carpet')
    for x, z, w, r in ((44, 64, 'white_concrete', 'red'), (46, 66, 'yellow_concrete', 'red'), (44, 67, 'light_blue_concrete', 'red')): b.set(x, 8, z, w); b.set(x, 9, z, 'brick_stairs[facing=%s]' % pick('north', 'east')); 
    pile(b, 8, (46, 63, 'azalea'), (43, 66, 'flowering_azalea'), (47, 64, 'quartz_block', 'quartz_block', 'cobblestone_wall'), (45, 65, 'torch'), (46, 68, 'oak_leaves[persistent=true]'))
    T = ['red_concrete', 'blue_concrete', 'yellow_concrete', 'lime_concrete', 'orange_concrete', 'magenta_glazed_terracotta', 'yellow_glazed_terracotta', 'light_blue_glazed_terracotta']
    pile(b, 8, (41, 70, T[0], T[2], T[1], T[5]), (42, 70, T[3], T[6]), (43, 70, T[1]), (50, 70, T[4], T[7], T[0]), (49, 70, T[2]), (50, 63, T[5], T[1]), (41, 62, T[2]), (40, 61, T[7]), (50, 69, T[3], T[4]))
    # behind the sofa: basket, side table with the standard lamp, parcels
    pile(b, 8, (48, 40, 'packed_mud', 'packed_mud'), (49, 40, 'packed_mud', 'packed_mud', 'white_wool'), (50, 40, 'packed_mud', 'barrel[facing=up]', 'barrel[facing=up]'), (49, 41, 'barrel[facing=south]'), (50, 52, 'potted_fern'), (50, 51, 'decorated_pot[facing=west]', None))
    table(b, 43, 55, 47, 58, 11, 'oak_planks', 'oak_fence', None, 0); pile(b, 12, (43, 57, 'potted_red_tulip'), (47, 58, 'candle[candles=3,lit=true]'), (47, 55, 'cake'))
    pile(b, 8, (43, 54, 'spruce_planks', 'barrel[facing=up]', 'spruce_planks'), (43, 53, 'barrel[facing=up]', 'spruce_planks'), (43, 52, 'spruce_planks'), (44, 54, 'barrel[facing=up]', 'spruce_planks'), (44, 53, 'spruce_planks'))
    b.fill(45, 12, 56, 45, 16, 56, 'stripped_oak_log'); lamp(b, (45, 18, 56)); rug(b, 42, 52, 48, 59, lambda u, v, e: 'cyan' if e else 'yellow'); leaf(b, 21, 39, 'z', 1, 4)
    # beams
    for x in range(17, 50, 8): b.fill(x, 23, 39, x, 23, 70, 'stripped_oak_log[axis=z]')
    trim(b, 29, 8, 39, 41, 18, 43, 'spruce_planks', 'stripped_oak_log'); trim(b, 29, 8, 66, 40, 21, 70, 'dark_oak_planks', 'stripped_oak_log'); trim(b, 29, 8, 39, 41, 10, 43, 'dark_oak_planks', 'stripped_oak_log')
    # the mouse's front door beside Grandma's: a real one, two blocks high
    b.door(46, 8, 39, 'warped_door', 'south'); b.set(45, 8, 39, 'potted_red_tulip')
    lamp(b, (24, 20, 44), (24, 18, 64), (45, 18, 64), (34, 20, 54), (46, 17, 42), (24, 17, 53), level=12)

# ---- hall with the clock
def clock(b):
    W0, W1 = 'mangrove_planks', 'stripped_oak_log'
    b.walls(54, 8, 39, 60, 34, 49, W0); b.fill(55, 8, 40, 59, 33, 48, None); b.fill(55, 14, 40, 59, 17, 48, W0); b.fill(54, 7, 39, 60, 7, 49, 'polished_blackstone')
    for z in (39, 49, 41, 47): b.fill(60, 8, z, 60, 34, z, W1 + '[axis=y]')
    for x in (54, 57, 60): b.fill(x, 8, 49, x, 34, 49, W1 + '[axis=y]')
    for y in (13, 17, 26, 34): b.fill(60, y, 39, 60, y, 49, W1 + '[axis=z]'); b.fill(54, y, 49, 60, y, 49, W1 + '[axis=x]')
    # release doors, an inlaid flower on each
    art = ['WWYWW', 'WYRYW', 'YRMRY', 'WYRYW', 'WWYWW']; col = {'W': 'stripped_mangrove_wood', 'Y': 'yellow_concrete', 'R': 'red_concrete', 'M': 'white_concrete'}
    for x in (60, 54):
        for r, l in enumerate(art):
            for i, c in enumerate(l): b.set(x, 12 - r, 42 + i, col[c])
    b.fill(51, 8, 42, 53, 12, 46, None); b.fill(51, 7, 42, 53, 7, 46, 'dark_oak_planks')
    for x in (51,):
        for y in range(8, 14): b.set(x, y, 41, 'calcite'); b.set(x, y, 47, 'calcite')
        for z in range(41, 48): b.set(x, 13, z, 'smooth_quartz')
    b.fill(60, 14, 42, 60, 16, 46, W0)
    # the clock's own scarf
    for z in range(39, 51):
        for y in (15, 16):
            if z <= 49: b.set(61, y, z, stripe(z)); 
    for x in range(54, 62): b.fill(x, 15, 50, x, 16, 50, stripe(x + 2))
    for i, y in enumerate(range(9, 15)): b.fill(61, y, 48, 61, y, 49, stripe(y + 3))
    # pendulum window
    b.fill(60, 18, 42, 60, 25, 46, 'glass'); b.fill(55, 18, 40, 55, 25, 48, 'crimson_planks'); b.fill(55, 18, 40, 59, 25, 40, 'crimson_planks'); b.fill(55, 18, 48, 59, 25, 48, 'crimson_planks'); lamp(b, (58, 24, 41), (58, 24, 47), (58, 19, 44)); b.set(59, 18, 41, 'lantern'); b.set(59, 18, 47, 'lantern')
    # dial, ring lights up at release
    for z in range(40, 49):
        for y in range(27, 34):
            d = ((z - 44) ** 2 + ((y - 30) * 1.12) ** 2) ** .5; b.set(60, y, z, 'white_concrete' if d < 4.3 else 'yellow_terracotta')
    for y, z in ((33, 44), (32, 46), (31, 47), (30, 47), (29, 47), (28, 46), (27, 44), (28, 42), (29, 41), (30, 41), (31, 41), (32, 42)): b.set(60, y, z, 'redstone_lamp')
    b.set(60, 30, 44, 'gold_block')
    b.fill(61, 26, 39, 61, 26, 49, 'dark_oak_slab[type=top]'); b.fill(61, 17, 39, 61, 17, 49, 'dark_oak_slab[type=top]')
    # inside: a waiting room for seekers
    for z in (41, 47): b.set(55, 13, z, 'lantern[hanging=true]'); b.set(59, 13, z, 'lantern[hanging=true]')
    b.fill(56, 8, 48, 58, 8, 48, 'spruce_stairs[facing=south]'); b.fill(56, 8, 40, 58, 8, 40, 'spruce_stairs[facing=north]'); b.set(55, 8, 48, 'barrel[facing=up]'); b.set(59, 8, 40, 'barrel[facing=up]'); b.set(55, 9, 48, 'potted_fern'); b.set(59, 8, 48, 'chiseled_copper'); b.set(55, 8, 40, 'bookshelf'); b.set(55, 9, 40, 'bell')
    for x in (55, 57, 59): b.fill(x, 11 + (x == 57), 40, x, 13, 40, 'chain'); b.set(x, 10 + (x == 57), 40, 'gold_block') if x == 57 else None
    b.fill(56, 8, 43, 58, 8, 45, 'red_carpet'); sign(b, 57, 10, 48, 'north', 'WAITING ROOM', '', 'quiet please,', 'it is ticking', wood='dark_oak')

def hall(b):
    clock(b)
    # stairs with a runner
    for i in range(15):
        z, y = 62 - i, 8 + i
        for x in range(68, 74): b.set(x, y, z, ('mangrove' if 69 < x < 73 else 'dark_oak') + '_stairs[facing=north]'); i and b.set(x, y - 1, z, 'dark_oak_stairs[facing=south,half=top]')
        b.set(68, y + 1, z, 'dark_oak_fence'); b.fill(68, 8, z, 68, y - 1, z, 'stripped_spruce_log' if z % 4 == 0 else 'spruce_planks') if i > 1 else None
    b.fill(68, 23, 47, 73, 23, 47, 'spruce_planks'); b.fill(68, 22, 47, 73, 22, 47, 'dark_oak_planks'); b.fill(69, 23, 47, 72, 23, 47, 'mangrove_planks'); b.set(68, 24, 47, 'dark_oak_fence')
    b.fill(68, 8, 62, 68, 13, 62, 'stripped_dark_oak_log'); b.set(68, 14, 62, 'lantern')
    # cupboard under the stairs: vacuum hose, hats, boots
    b.fill(68, 8, 49, 68, 11, 52, None); b.set(68, 8, 57, None)
    b.fill(69, 8, 47, 73, 21, 47, 'spruce_planks')
    pile(b, 8, (73, 48, 'barrel[facing=up]', 'barrel[facing=up]', 'black_wool'), (72, 48, 'brown_wool', 'brown_wool'), (73, 49, 'spruce_planks', 'packed_mud'), (73, 51, 'red_wool', 'red_concrete', 'black_concrete'), (73, 52, 'red_wool', 'red_wool'), (72, 52, 'red_wool'), (73, 54, 'black_concrete', 'black_concrete'), (73, 55, 'black_concrete'), (72, 55, 'yellow_concrete'), (70, 56, 'bookshelf'), (71, 56, 'white_wool'), (70, 48, 'cauldron')); b.set(71, 14, 50, 'lantern[hanging=true]') ; b.set(71, 15, 50, 'chain'); b.set(71, 11, 55, 'lantern[hanging=true]') ; sign(b, 67, 11, 48, 'west', 'HATS', '', 'and other', 'hats', wood='spruce')
    lamp(b, (71, 10, 52), level=9)
    # front door with a stained fan, mat, letters
    b.fill(58, 8, 71, 63, 18, 71, 'red_concrete'); b.fill(59, 13, 71, 62, 17, 71, 'red_terracotta'); b.fill(59, 9, 71, 62, 11, 71, 'red_terracotta'); b.fill(57, 8, 71, 57, 19, 71, 'smooth_quartz'); b.fill(64, 8, 71, 64, 19, 71, 'smooth_quartz'); b.fill(57, 19, 71, 64, 19, 71, 'smooth_quartz')
    for i, c in enumerate(('red', 'orange', 'yellow', 'yellow', 'orange', 'red')): b.set(58 + i, 20, 71, c + '_stained_glass'); b.set(58 + i, 20, 72, None); 1 <= i <= 4 and (b.set(58 + i, 21, 71, c + '_stained_glass'), b.set(58 + i, 21, 72, None))
    b.fill(60, 12, 71, 61, 12, 71, 'gold_block'); b.set(63, 13, 70, 'polished_blackstone_button[face=wall,facing=north]')
    rug(b, 58, 67, 63, 69, lambda u, v, e: 'brown' if e else 'black'); pile(b, 8, (62, 70, 'white_carpet'), (59, 70, 'white_carpet'))
    rug(b, 62, 50, 65, 66, lambda u, v, e: ('red', 'yellow')[e] if u in (0, 3) or v in (0, 16) else ('cyan', 'red')[(v // 2) % 2])
    # shoes: two wellies and a pair of shoes, umbrella stand, coats, console
    for z in (68, 70):
        b.fill(66, 8, z, 68, 8, z, 'lime_concrete' if z == 68 else 'lime_concrete'); b.fill(68, 8, z, 68, 11, z, 'lime_concrete'); b.set(67, 9, z, 'lime_concrete'); b.set(68, 12, z, 'white_wool')
    b.set(66, 8, 68, 'white_concrete'); b.set(66, 8, 70, 'white_concrete')
    b.walls(70, 8, 68, 73, 11, 70, 'cut_copper'); b.fill(71, 8, 69, 72, 11, 69, None); b.fill(71, 8, 69, 71, 14, 69, 'spruce_fence'); b.fill(71, 12, 69, 71, 16, 69, 'blue_wool'); b.set(71, 17, 69, 'spruce_fence'); b.fill(72, 8, 69, 72, 15, 69, 'yellow_wool')
    b.fill(54, 18, 70, 56, 18, 70, 'stripped_spruce_log[axis=x]'); b.fill(54, 9, 70, 55, 17, 70, 'green_wool'); b.fill(54, 11, 69, 55, 15, 69, 'green_wool'); b.fill(54, 16, 69, 55, 16, 69, 'yellow_wool')
    b.fill(66, 18, 70, 73, 18, 70, 'stripped_spruce_log[axis=x]'); b.fill(66, 14, 70, 67, 17, 70, 'light_blue_wool')
    table(b, 54, 63, 56, 67, 11, 'spruce_planks', 'spruce_fence', None, 0); pile(b, 12, (54, 63, 'potted_white_tulip'), (54, 65, 'lantern'), (55, 66, 'white_carpet'), (54, 67, 'red_wool', 'white_wool')); pile(b, 8, (57, 63, 'packed_mud'), (57, 64, 'packed_mud', 'packed_mud'), (55, 62, 'packed_mud', 'barrel[facing=up]', 'white_concrete'), (56, 62, 'barrel[facing=up]', 'packed_mud'), (57, 62, 'white_wool'))
    # parcels at the foot of the clock, plant, bench by the dining door
    pile(b, 8, (55, 51, 'barrel[facing=up]', 'white_wool'), (54, 51, 'packed_mud', 'packed_mud', 'red_wool'), (54, 52, 'packed_mud'), (56, 51, 'packed_mud'), (73, 39, 'terracotta', 'terracotta', 'flowering_azalea_leaves[persistent=true]'), (72, 39, 'terracotta', 'azalea_leaves[persistent=true]'), (70, 39, 'bookshelf', 'bookshelf'), (71, 39, 'bookshelf'), (67, 64, 'barrel[facing=up]'), (67, 65, 'barrel[facing=up]', 'potted_fern'))
    for x, y, z in ((64, 30, 56), (64, 24, 64), (57, 27, 58)): b.fill(x, y + 1, z, x, 24 + min(z - 10, 72 - z) // 2, z, 'chain'); b.set(x, y, z, 'lantern[hanging=true]')
    lamp(b, (64, 28, 56), (64, 22, 64), (57, 25, 58), (64, 16, 44), (64, 34, 46), level=14); lamp(b, (71, 18, 42), (65, 14, 64), (57, 15, 55), (71, 13, 65), level=11)

# ---- sewing room
def sewing(b):
    window(b, 'north', 84, 93, 14, 20, ('white_wool', 'pink_wool'), 13)
    # long table, machine
    table(b, 81, 12, 96, 17, 12, 'birch_planks', 'stripped_birch_log', 'birch_planks')
    b.fill(81, 13, 13, 84, 13, 15, 'light_blue_glazed_terracotta'); b.fill(81, 9, 18, 84, 12, 18, 'light_blue_glazed_terracotta'); b.fill(81, 13, 16, 84, 13, 17, 'light_blue_glazed_terracotta')
    pile(b, 13, (95, 16, 'barrel[facing=up]', 'yellow_wool'), (96, 16, 'barrel[facing=up]'), (86, 17, 'magenta_wool'), (94, 17, 'lime_candle[candles=3]'), (96, 13, 'red_wool', 'red_wool'), (95, 13, 'red_wool'), (91, 17, 'red_carpet'))
    # pincushion with pins
    for x, z in ((96, 13), (95, 13)): b.set(x, 15 if x == 96 else 14, z, 'end_rod[facing=up]')
    # stool
    b.fill(88, 10, 20, 91, 10, 22, 'pink_wool'); b.fill(89, 8, 21, 90, 9, 21, 'stripped_birch_log')
    pile(b, 8, (87, 22, 'barrel[facing=up]', 'yellow_wool'), (87, 23, 'orange_wool'), (92, 20, 'cyan_wool', 'cyan_wool'), (92, 19, 'cyan_wool', None))
    # fabric rolls stacked against the west wall climb to the table
    rolls = ['red', 'yellow', 'cyan', 'magenta', 'lime', 'orange', 'light_blue', 'purple', 'white', 'pink', 'blue', 'green']
    for i, (z, n) in enumerate(((21, 1), (20, 1), (19, 2), (18, 2), (17, 3), (16, 3), (15, 4), (14, 5), (13, 6), (12, 6))):
        for k in range(n): b.fill(77, 8 + k, z, 79, 8 + k, z, rolls[(i * 5 + k * 3) % 12] + '_wool'); b.set(80, 8 + k, z, ('stripped_birch_log[axis=x]' if (i + k) % 3 else rolls[(i * 5 + k * 3) % 12] + '_wool')) if z < 18 else None
    b.fill(80, 12, 12, 80, 13, 17, None); b.fill(80, 11, 15, 80, 11, 17, None)
    for z in (15, 16, 17): b.set(80, 11, z, 'white_wool')
    # peg wall of spools on the east wall
    for k, y in enumerate((10, 13, 16, 19)):
        b.fill(101, y, 14, 102, y, 26, 'birch_planks')
        for i, z in enumerate(range(14, 27)):
            if (i + k) % 5 != 4: b.set(102, y + 1, z, 'barrel[facing=up]' if (i * 3 + k) % 4 == 0 else COL[(i * 3 + k * 5) % 16] + '_wool')
            if R.random() < .5: b.set(101, y + 1, z, pick('barrel[facing=up]', 'loom[facing=west]', *[c + '_wool' for c in GAY]))
            if R.random() < .3 and (102, y + 1, z) in b.b: b.set(102, y + 2, z, pick(*GAY) + '_carpet')
    for i, z in enumerate((29, 28, 27)): b.fill(101, 8, z, 102, 8 + i, z, lambda x, y, c: pick('barrel[facing=up]', 'spruce_planks'))
    b.fill(101, 11, 26, 102, 11, 26, None); b.fill(101, 8, 14, 102, 9, 26, None)
    for z in range(14, 27): R.random() < .6 and b.set(102, 8, z, pick('barrel[facing=west]', 'chest[facing=west]', 'white_wool', 'loom[facing=west]'))
    # swatches on the south wall and a yellow tape measure across the floor
    G = ['red', 'orange', 'yellow', 'lime', 'cyan', 'light_blue', 'blue', 'purple', 'magenta', 'pink', 'white', 'green']
    for i in range(12): b.fill(78 + i % 6, 18 + 0 - i // 6 * 2, 32, 78 + i % 6, 18 - i // 6 * 2, 32, G[i] + '_glazed_terracotta')
    for i, x in enumerate(range(79, 100)):
        for z in ((24, 25) if x < 90 else (25, 26)): (x, 8, z) in b.b or b.set(x, 8, z, 'black_carpet' if i % 3 == 0 and z == 25 else 'yellow_carpet')
    # the scarf: falls through the ceiling, leans on a ladder
    b.fill(89, 22, 28, 96, 23, 30, None)
    for i in range(16):
        x, y = 80 + i, 8 + i
        for z in (28, 29, 30): b.set(x, y, z, stripe(i // 2)); y > 8 and b.set(x, y - 1, z, stripe(i // 2))
    for x in range(78, 80): b.fill(x, 8, 28, x, 8, 30, stripe(x // 2, ('white', 'red')) if x == 79 else 'white_carpet')
    b.fill(79, 8, 28, 79, 8, 30, 'white_carpet')
    pile(b, 8, (86, 31, 'white_wool', 'white_wool'), (87, 31, 'magenta_wool'), (87, 30, 'yellow_wool'), (88, 30, 'cyan_wool', 'lime_wool'), (90, 29, 'barrel[facing=up]', 'barrel[facing=up]', 'red_wool'), (91, 30, 'orange_wool'), (99, 31, 'chest[facing=north]'), (98, 31, 'barrel[facing=up]', 'barrel[facing=up]'), (97, 31, 'barrel[facing=up]'))
    # tins
    for (x, z), c, t in (((98, 17), 'cyan_glazed_terracotta', ('GOOD', 'BUTTONS')), ((98, 21), 'red_terracotta', ('BAD', 'BUTTONS'))):
        b.fill(x, 8, z, x + 1, 9, z + 1, c); b.fill(x, 10, z, x + 1, 10, z + 1, 'iron_trapdoor'); sign(b, x - 1, 9, z, 'west', '', *t)
    for i, (x, y, z) in enumerate(((93, 8, 24), (96, 8, 22), (95, 8, 18), (94, 8, 20), (82, 8, 22))): b.set(x, y, z, ('oak_button', 'crimson_button', 'warped_button', 'stone_button', 'mangrove_button')[i] + '[face=floor]')
    rug(b, 84, 18, 95, 24, lambda u, v, e: ('magenta', 'white', 'pink', 'yellow')[e % 4])
    lamp(b, (90, 19, 22), level=15); lamp(b, (81, 18, 18), (99, 18, 14), (99, 18, 28), (82, 17, 26), level=11)

# ---- bathroom
def bathroom(b):
    # claw foot tub
    for x, z in ((96, 37), (101, 37), (96, 44), (101, 44)): b.set(x, 8, z, 'gold_block')
    b.fill(96, 9, 36, 101, 9, 45, 'cyan_concrete'); b.walls(96, 10, 36, 101, 11, 45, 'cyan_concrete'); b.walls(96, 12, 36, 101, 12, 45, 'smooth_quartz'); b.fill(97, 10, 37, 100, 11, 44, 'water')
    for x, z in ((97, 37), (98, 37), (97, 38), (100, 44), (99, 44), (100, 43), (97, 44), (100, 37)): b.set(x, 12, z, 'white_wool')
    for x, z in ((97, 37), (100, 44), (97, 44), (100, 37)): b.fill(x, 10, z, x, 11, z, 'white_wool') # foam to climb out on
    b.set(97, 10, 38, 'white_wool'); b.set(100, 10, 43, 'white_wool')
    b.set(98, 13, 37, 'white_wool'); b.fill(98, 13, 45, 98, 15, 45, 'gold_block'); b.set(99, 13, 45, 'gold_block'); b.set(98, 15, 44, 'gold_block')
    for i, c in enumerate(('pink_wool', 'light_blue_wool', 'white_wool', 'yellow_wool')): b.fill(95, 8, 44 - i, 95, 8 + i, 44 - i, c) if i < 4 else None
    b.fill(95, 8, 45, 95, 8, 45, 'white_wool'); b.set(94, 8, 41, 'white_wool'); b.set(94, 8, 42, 'light_blue_wool')
    # toilet and its cosy
    b.fill(80, 8, 35, 83, 13, 36, 'white_concrete'); b.fill(80, 13, 35, 83, 13, 36, 'pink_wool'); b.fill(81, 8, 37, 82, 9, 39, 'white_concrete'); b.walls(80, 10, 37, 83, 10, 40, 'smooth_quartz'); b.fill(81, 10, 38, 82, 10, 39, 'water'); b.fill(80, 11, 37, 83, 14, 37, 'pink_wool'); b.fill(81, 12, 37, 82, 13, 37, 'white_wool')
    pile(b, 14, (80, 35, 'potted_pink_tulip'), (82, 35, 'white_wool', 'pink_carpet'))
    pile(b, 8, (84, 35, 'white_wool', 'white_wool', 'white_wool', 'white_wool'), (84, 36, 'white_wool', 'white_wool', 'white_wool'), (84, 37, 'white_wool', 'white_wool'), (84, 38, 'white_wool')); sign(b, 78, 10, 35, 'south', 'COUNT', 'YOUR', 'SHEETS')
    # wash basin with mirror
    b.fill(88, 8, 35, 88, 10, 36, 'quartz_pillar'); b.fill(86, 11, 35, 90, 11, 38, 'smooth_quartz'); b.walls(86, 12, 35, 90, 12, 38, 'white_concrete'); b.fill(87, 12, 36, 89, 12, 37, 'water'); b.set(88, 13, 35, 'gold_block'); b.set(88, 14, 35, 'gold_block'); b.set(88, 14, 36, 'gold_block')
    b.fill(86, 15, 34, 90, 20, 34, 'light_blue_stained_glass'); b.fill(86, 15, 33, 90, 20, 33, 'white_concrete')
    pile(b, 13, (86, 35, 'red_candle[candles=3]'), (90, 35, 'light_blue_concrete', 'lime_candle[candles=2]')); pile(b, 8, (91, 38, 'birch_planks', 'birch_planks', 'birch_planks', 'birch_planks'), (91, 39, 'birch_planks', 'birch_planks', 'birch_planks'), (91, 40, 'birch_planks', 'birch_planks'), (90, 40, 'birch_planks'))
    # laundry basket under the chute
    b.walls(77, 8, 44, 82, 11, 46, lambda x, y, z: 'stripped_bamboo_block' if (x + y) % 2 else 'bamboo_mosaic'); b.fill(78, 8, 45, 81, 8, 45, lambda x, y, z: pick('white_wool', 'red_wool', 'light_blue_wool')); b.fill(78, 9, 45, 79, 9, 45, 'white_wool'); b.set(78, 10, 45, 'pink_wool'); b.set(82, 9, 45, None); b.set(82, 10, 45, None); b.set(82, 11, 45, None)
    pile(b, 8, (83, 45, 'white_wool'), (83, 46, 'red_wool'), (83, 44, 'light_blue_wool')); sign(b, 80, 10, 43, 'north', 'WHITES', '', '(were)')
    b.fill(78, 22, 44, 81, 23, 46, None); b.walls(77, 20, 43, 82, 21, 46, 'cut_copper'); b.fill(78, 20, 44, 81, 21, 45, None)
    # shelf of towels, scales, cabinet, plants
    for y in (12, 16):
        b.fill(86, y, 45, 92, y, 46, 'quartz_slab[type=top]')
        for x in range(86, 93): R.random() < .85 and (b.set(x, y + 1, 46, pick('white_wool', 'light_blue_wool', 'pink_wool', 'white_wool', 'potted_fern', 'white_candle[candles=3]')), R.random() < .4 and b.set(x, y + 2, 46, pick('white_wool', 'light_blue_wool')))
    pile(b, 8, (86, 46, 'quartz_block'), (87, 46, 'quartz_block', 'quartz_block'), (88, 46, 'quartz_block', 'quartz_block', 'quartz_block'), (89, 46, 'quartz_block', 'quartz_block', 'quartz_block', 'quartz_block'), (91, 46, 'cauldron'), (92, 45, 'decorated_pot[facing=north]'), (93, 46, 'potted_bamboo'), (102, 46, 'sea_lantern'), (102, 35, 'sea_lantern'))
    rug(b, 85, 40, 93, 43, lambda u, v, e: 'light_blue' if e else 'white'); rug(b, 80, 41, 83, 42, lambda u, v, e: 'pink')
    window(b, 'east', 38, 43, 15, 19, ('white_wool', 'light_blue_wool'), 14)
    lamp(b, (90, 18, 41), level=15); lamp(b, (80, 16, 40), (99, 17, 41), level=12)

# ---- bedroom
def bedroom(b):
    # bed: three clear blocks below, quilt like hills on top
    for x in (88, 101):
        for z in (54, 65): b.fill(x, 8, z, x, 10, z, 'stripped_dark_oak_log')
    b.fill(88, 11, 54, 101, 11, 65, 'spruce_planks'); b.fill(102, 8, 53, 102, 19, 66, lambda x, y, z: 'stripped_dark_oak_log[axis=y]' if z in (53, 66) else 'dark_oak_planks' if y != 19 else 'stripped_dark_oak_log[axis=z]'); b.fill(102, 20, 57, 102, 20, 62, 'stripped_dark_oak_log[axis=z]')
    hills = [(91, 57, 3.6, 4.5), (95, 63, 3.2, 4), (96, 58, 2.6, 3.5), (90, 63, 1.6, 3)]
    for x in range(87, 100):
        for z in range(53, 67):
            h = sum(a * math.exp(-((x - cx) ** 2 + (z - cz) ** 2) / (2 * (r * .62) ** 2)) for cx, cz, a, r in hills); top = 13 + int(min(h, 4))
            if x == 87 or z in (53, 66): b.fill(x, 9 + ((x + z) % 5 == 0), z, x, 13, z, patch(x, z)); continue
            b.fill(x, 12, z, x, top, z, patch(x, z))
    b.fill(98, 12, 54, 101, 13, 65, 'white_wool'); b.fill(99, 14, 55, 101, 14, 59, 'white_wool'); b.fill(99, 14, 61, 101, 14, 64, 'white_wool'); b.fill(100, 15, 56, 101, 15, 58, 'pink_wool'); b.fill(98, 14, 54, 98, 14, 65, 'white_carpet')
    for i in range(5):                                         # the quilt has slid off the foot of the bed
        b.fill(82 + i, 8, 58, 82 + i, 8 + i, 61, lambda x, y, z: patch(x + y, z)); 
    # side tables, one tall with the lamp, one with the glass of teeth
    b.fill(98, 8, 68, 102, 11, 70, 'dark_oak_planks'); b.fill(99, 9, 68, 101, 10, 69, None); b.fill(98, 12, 68, 102, 12, 70, 'polished_granite'); b.set(99, 9, 69, 'bookshelf'); b.set(101, 9, 69, 'red_wool')
    pile(b, 8, (97, 70, 'bookshelf', 'bookshelf', 'bookshelf', 'bookshelf'), (96, 70, 'bookshelf', 'cyan_glazed_terracotta', 'bookshelf'), (95, 70, 'red_terracotta', 'bookshelf'), (94, 70, 'bookshelf')); pile(b, 13, (98, 70, 'light_blue_stained_glass', 'light_blue_stained_glass'), (102, 68, 'candle[candles=3,lit=true]')); b.set(100, 13, 69, 'stripped_birch_log'); lamp(b, (100, 16, 69))
    b.fill(99, 8, 50, 102, 11, 51, 'dark_oak_planks'); b.fill(99, 8, 50, 100, 9, 51, None); b.fill(99, 12, 50, 102, 12, 51, 'polished_granite'); pile(b, 13, (102, 50, 'bell'), (102, 51, 'candle[candles=1,lit=true]')); pile(b, 8, (98, 50, 'chest[facing=south]', 'red_concrete', 'barrel[facing=up]', 'yellow_wool'), (97, 50, 'red_concrete', 'barrel[facing=up]', 'white_wool'), (97, 51, 'barrel[facing=up]', 'pink_wool'), (96, 51, 'barrel[facing=up]'))
    # wardrobe, one door ajar
    b.fill(77, 8, 50, 80, 19, 60, 'birch_planks'); b.fill(77, 9, 51, 80, 18, 59, None); b.fill(80, 9, 56, 80, 18, 59, lambda x, y, z: 'stripped_birch_log' if y in (9, 18) or z in (56, 59) else 'birch_planks'); b.fill(81, 9, 51, 84, 18, 51, lambda x, y, z: 'stripped_birch_log' if y in (9, 18) or x in (81, 84) else 'light_blue_terracotta')
    b.fill(77, 20, 50, 80, 20, 60, 'birch_slab'); b.fill(78, 17, 51, 78, 17, 59, 'stripped_oak_log[axis=z]')
    for z, c in ((52, 'magenta'), (54, 'cyan'), (56, 'yellow'), (58, 'red')): b.fill(77, 12, z, 79, 16, z, c + '_wool'); b.set(78, 11, z, c + '_wool')
    pile(b, 9, (77, 53, 'chest[facing=east]'), (77, 55, 'chest[facing=east]', 'chest[facing=east]'), (77, 57, 'white_concrete'), (79, 58, 'brown_wool', 'brown_wool'), (77, 59, 'barrel[facing=up]')); b.set(81, 8, 54, 'white_concrete'); b.set(81, 8, 53, 'white_concrete')
    sign(b, 81, 12, 57, 'east', 'WINTER', '', '(all year)')
    trim(b, 77, 8, 50, 80, 19, 60, 'birch_planks', 'stripped_oak_log'); trim(b, 98, 8, 68, 102, 11, 70, 'dark_oak_planks', 'stripped_oak_log'); trim(b, 99, 8, 50, 102, 11, 51, 'dark_oak_planks', 'stripped_oak_log')
    b.set(97, 11, 69, 'warped_button[face=wall,facing=west]'); b.set(101, 9, 52, 'warped_button[face=wall,facing=south]'); b.set(81, 14, 57, 'warped_button[face=wall,facing=east]'); b.fill(102, 8, 52, 102, 11, 52, 'ladder[facing=south]')
    b.fill(77, 9, 61, 80, 9, 61, 'birch_trapdoor[facing=south,open=true]')
    # dressing table below the window
    window(b, 'south', 81, 90, 14, 20, ('light_blue_wool', 'white_wool'), 12)
    table(b, 80, 67, 88, 70, 11, 'birch_planks', 'stripped_birch_log', 'stripped_birch_log[axis=x]', 0)
    pile(b, 12, (81, 69, 'pink_stained_glass', 'gold_block'), (82, 70, 'magenta_stained_glass'), (84, 69, 'purple_candle[candles=3]'), (86, 69, 'light_blue_glazed_terracotta'), (87, 70, 'red_concrete', 'yellow_candle[candles=2]'), (88, 68, 'potted_white_tulip'), (80, 70, 'yellow_glazed_terracotta', 'yellow_glazed_terracotta')); pile(b, 8, (79, 70, 'pink_wool', 'pink_wool', 'pink_wool'), (79, 69, 'pink_wool', 'pink_wool'), (79, 68, 'white_wool'))
    b.fill(83, 10, 65, 85, 10, 66, 'pink_wool'); [b.fill(x, 8, z, x, 9, z, 'birch_fence') for x in (83, 85) for z in (65, 66)]; b.set(82, 8, 65, 'yellow_wool'); b.set(82, 8, 66, 'yellow_wool'); b.set(82, 9, 66, 'orange_wool')
    # shoeboxes, blanket chest, knitted things under the bed
    pile(b, 8, (90, 56, 'chest[facing=west]'), (93, 60, 'white_wool'), (94, 60, 'white_wool'), (96, 63, 'barrel[facing=west]'), (97, 57, 'packed_mud', 'packed_mud'), (97, 58, 'packed_mud'), (95, 62, 'gray_wool'), (91, 64, 'yellow_wool'), (99, 60, 'white_concrete'), (99, 61, 'white_concrete', 'white_concrete'), (93, 55, 'light_gray_carpet'))
    pile(b, 8, (89, 50, 'spruce_planks'), (90, 50, 'spruce_planks', 'red_wool'), (91, 50, 'spruce_planks', 'yellow_wool'), (92, 50, 'spruce_planks'), (81, 62, 'pink_wool'))
    rug(b, 79, 53, 87, 65, lambda u, v, e: ('blue', 'light_blue', 'white')[e] if e < 3 else ('light_blue', 'blue')[(u // 2 + v // 2) % 2])
    lamp(b, (92, 19, 60), level=14); lamp(b, (80, 18, 64), (79, 10, 54), (94, 10, 52), (95, 9, 59), (90, 18, 68), level=11)

# ---- attic
def attic(b):
    # true-scale doll's house: two floors a seeker can stand in, front removed
    X0, X1, Z0, Z1 = 87, 98, 42, 49; wl = 'white_concrete'
    b.fill(X0, 24, Z0, X1, 24, Z0, 'bricks'); b.fill(X0, 24, Z0, X0, 30, Z1, wl); b.fill(X1, 24, Z0, X1, 30, Z1, wl); b.fill(X0, 25, Z0, X1, 30, Z0, wl); b.fill(X0, 27, Z0, X1, 27, Z1, 'oak_planks')
    for y in range(24, 31):
        for x in (X0, X1): b.set(x, y, Z1, 'stripped_oak_log'); b.set(x, y, Z0, 'stripped_oak_log')
    for i in range(5):
        for x in range(X0 - 1, X1 + 2): b.set(x, 31 + i, Z0 - 1 + i, 'brick_stairs[facing=south]'); b.set(x, 31 + i, Z1 + 1 - i, 'brick_stairs[facing=north]')
        if i < 4: [b.fill(x, 31 + i, Z0 + i, x, 31 + i, Z1 - i, wl) for x in (X0, X1)]
    b.fill(X0 + 1, 31, Z0, X1 - 1, 31, Z1, 'oak_planks'); b.fill(X0, 25, 45, X0, 26, 46, 'glass_pane'); b.fill(X1, 28, 45, X1, 29, 46, 'glass_pane'); b.fill(X0, 28, 45, X0, 29, 46, 'glass_pane'); b.fill(90, 25, Z0, 91, 26, Z0, 'glass_pane'); b.fill(94, 28, Z0, 95, 29, Z0, 'glass_pane')
    b.fill(X1, 24, 45, X1, 26, 47, None); b.fill(92, 24, 43, 92, 26, 45, wl); b.fill(93, 28, 43, 93, 30, 44, wl)
    pile(b, 24, (88, 43, 'furnace[facing=south,lit=true]'), (89, 43, 'crafting_table'), (90, 43, 'smoker[facing=south]'), (88, 44, 'barrel[facing=up]', 'potted_poppy'), (91, 43, 'water_cauldron[level=3]'), (90, 47, 'oak_fence', 'oak_pressure_plate'), (89, 47, 'oak_stairs[facing=west]'), (91, 47, 'oak_stairs[facing=east]'), (93, 43, 'bookshelf', 'bookshelf'), (94, 43, 'bookshelf', 'lantern'), (95, 43, 'jukebox'))
    b.fill(94, 24, 46, 96, 24, 47, 'red_carpet')
    b.fill(88, 27, 45, 91, 27, 46, None) ; [b.fill(88 + i, 24 + i, 45, 88 + i, 24 + i, 46, 'oak_stairs[facing=east]') for i in range(4)]; b.set(88, 24, 44, None); b.fill(91, 26, 45, 91, 26, 46, 'oak_stairs[facing=west,half=top]')
    b.bed(96, 28, 44, 'yellow_bed', 'north'); b.bed(95, 28, 44, 'light_blue_bed', 'north'); pile(b, 28, (97, 43, 'chest[facing=west]'), (89, 43, 'chest[facing=south]'), (88, 43, 'bookshelf', 'bookshelf'), (91, 43, 'loom[facing=south]'), (94, 43, 'lantern')); b.fill(94, 28, 46, 96, 28, 48, 'light_blue_carpet'); b.set(90, 30, 47, 'lantern[hanging=true]'); b.set(90, 26, 48, 'lantern[hanging=true]'); b.set(96, 26, 44, 'lantern[hanging=true]')
    b.fill(99, 24, 50, 102, 30, 50, lambda x, y, z: 'stripped_oak_log' if x in (99, 102) else wl); b.set(100, 28, 50, 'glass_pane'); b.set(101, 28, 50, 'glass_pane'); b.fill(100, 24, 50, 100, 25, 50, 'red_concrete')   # the hinged front
    # trunks
    def trunk(x, z, w, d, c, open=True):
        b.walls(x, 24, z, x + w, 26, z + d, c); b.fill(x + 1, 24, z + 1, x + w - 1, 24, z + d - 1, 'spruce_planks'); [b.fill(x + i, 24, z + d, x + i, 26, z + d, 'cut_copper') for i in (1, w - 1)]
        if open: b.fill(x, 27, z, x + w, 29, z, c); [b.fill(x + i, 27, z, x + i, 29, z, 'cut_copper') for i in (1, w - 1)]
        else: b.fill(x, 27, z, x + w, 27, z + d, c)
    trunk(62, 27, 6, 4, 'brown_terracotta'); b.fill(63, 25, 28, 67, 25, 30, lambda x, y, z: pick('red_wool', 'white_wool', 'yellow_wool', 'cyan_wool')); b.set(64, 26, 28, 'magenta_wool'); pile(b, 24, (69, 30, 'barrel[facing=up]', 'barrel[facing=up]'), (70, 30, 'spruce_planks'), (69, 31, 'spruce_planks'))
    trunk(80, 54, 5, 2, 'dark_oak_planks', False); trunk(98, 27, 4, 3, 'red_terracotta', False)
    # dust sheets: white shapes, the best place to be nobody
    for x, z, w, d, h in ((57, 28, 2, 2, 3), (76, 28, 3, 2, 2), (83, 40, 1, 2, 3), (95, 53, 3, 2, 2)):
        b.fill(x, 24, z, x + w, 23 + h, z + d, lambda a, y, c: 'white_wool'); b.set(x + w // 2, 24 + h, z + d // 2, 'white_wool')
        for a in range(x - 1, x + w + 2):
            for c in range(z - 1, z + d + 2): (a, 24, c) in b.b or R.random() < .6 and b.set(a, 24, c, 'white_carpet')
    for x, z in ((60, 34), (73, 33), (86, 36), (79, 50), (92, 54), (101, 40)): b.set(x, 24, z, 'white_wool'); R.random() < .5 and b.set(x, 25, z, 'white_wool')
    # boxes, labelled
    def crate(x, z, w, h, c, *t, side='south'):
        b.fill(x, 24, z, x + w, 23 + h, z + w, c)
        if t: sign(b, x + w // 2, 25 if h > 1 else 24, z + w + 1, 'south', *t, wood='spruce')
    crate(72, 27, 2, 3, 'packed_mud', 'STRING,', 'TOO SHORT', 'TO USE'); crate(83, 27, 2, 2, 'barrel[facing=up]', 'TAX', '1962-1987'); crate(55, 33, 1, 2, 'packed_mud', '', 'DUST', '(spare)'); crate(76, 43, 1, 2, 'spruce_planks', 'LIDS', '(no jars)'); crate(100, 54, 1, 2, 'barrel[facing=up]'); crate(87, 53, 1, 2, 'packed_mud', 'JARS', '(no lids)'); crate(100, 34, 1, 3, 'packed_mud', 'DO NOT OPEN', '', 'wool')
    pile(b, 24, (85, 29, 'barrel[facing=up]', 'hay_block'), (86, 28, 'barrel[facing=east]'), (74, 30, 'packed_mud'), (70, 27, 'bookshelf', 'bookshelf', 'bookshelf'), (71, 27, 'bookshelf', 'bookshelf'), (69, 35, 'cauldron'), (78, 34, 'water_cauldron[level=2]'), (91, 37, 'cauldron'), (90, 52, 'hay_block'), (77, 45, 'spruce_planks'), (75, 55, 'carved_pumpkin[facing=east]', None), (76, 55, 'jack_o_lantern[facing=north]'), (75, 54, 'pumpkin'), (102, 38, 'decorated_pot[facing=west]'), (59, 33, 'decorated_pot[facing=south]'), (102, 45, 'anvil'), (101, 47, 'loom[facing=west]'), (82, 34, 'spruce_planks', 'barrel[facing=up]'), (83, 34, 'spruce_planks'))
    # washing line of quilts, suitcases, an old carpet down the middle
    b.fill(79, 31, 27, 79, 31, 38, 'chain[axis=z]')
    for z in range(28, 38):
        if z not in (31, 32): b.fill(79, 27, z, 79, 30, z, (lambda x, y, c: patch(c + 1, y)) if z > 32 else (lambda x, y, c: granny(c - 28, y - 27)))
    for x in range(58, 100):
        for z in (34, 35, 36): (x, 24, z) in b.b or b.set(x, 24, z, ('red' if z == 35 else 'yellow' if x % 4 < 2 else 'orange') + '_carpet')
    for x, z, h, c in ((68, 27, 2, 'red_terracotta'), (90, 33, 0, ''), (76, 47, 2, 'cyan_wool'), (76, 48, 1, 'yellow_terracotta'), (93, 27, 0, ''), (84, 55, 0, '')): h and b.fill(x, 24, z, x, 23 + h, z, c)
    # railings round the chute and the scarf hatch
    for x in range(77, 83): b.set(x, 24, 43, 'spruce_fence'); 
    for z in (44, 45, 46): b.set(82, 24, z, 'spruce_fence')
    b.set(80, 24, 43, None); b.set(79, 24, 43, None); sign(b, 78, 24, 42, 'north', 'LAUNDRY', '', 'mind the', 'drop', wood='spruce')
    for x in range(88, 97): b.set(x, 24, 27, 'spruce_fence'); b.set(x, 24, 31, 'spruce_fence')
    for z in range(27, 32): b.set(88, 24, z, 'spruce_fence')
    b.fill(96, 24, 28, 97, 24, 30, 'red_carpet'); b.fill(98, 24, 32, 99, 24, 34, 'white_carpet')
    for x, z in ((60, 32), (72, 36), (84, 32), (96, 36), (78, 48), (90, 55), (100, 44)): b.set(x, 23 + (24 + min(z - 10, 72 - z) // 2 - 23), z, 'chain') ; y = 24 + min(z - 10, 72 - z) // 2; b.fill(x, y - 4, z, x, y, z, 'chain'); b.set(x, y - 5, z, 'lantern[hanging=true]'); lamp(b, (x, y - 7, z), level=13)
    for x in range(58, 102, 9): b.set(x, 25, 24, 'lantern[hanging=true]')
    for x in range(79, 102, 9): b.set(x, 25, 59, 'lantern[hanging=true]')
    for x in range(56, 102, 5): R.random() < .8 and b.set(x, 24, pick(24, 25), pick('barrel[facing=up]', 'cobweb', 'hay_block', 'pink_wool', 'spruce_planks', 'bookshelf'))
    for x in range(77, 102, 6): b.set(x, 24, pick(58, 59), pick('barrel[facing=up]', 'pink_wool', 'spruce_planks', 'white_wool'))

def true_size(b):
    """One thing everybody knows the size of beside the giants."""
    put = b.set
    put(18, 8, 25, 'furnace[facing=east,lit=true]'); put(18, 8, 26, 'crafting_table')
    b.bed(81, 8, 56, 'red_bed', 'south'); put(82, 8, 56, 'chest[facing=south]')
    b.door(90, 8, 31, 'oak_door', 'north'); put(89, 8, 31, 'crafting_table')
    put(84, 8, 41, 'water_cauldron[level=3]')
def furnish(b):
    R.seed(23)
    for f in (kitchen, pantry, mouse, dining, living, hall, sewing, bathroom, bedroom, attic, true_size): f(b)
    # places behind other things where no bullet from any seeker's eye arrives (tools/preview/nooks.py), and a hole nobody climbs out of
    for x, y, z in ((41, 11, 24), (41, 14, 14), (41, 14, 17), (41, 17, 20), (41, 17, 21), (45, 14, 20), (50, 14, 13), (50, 14, 21), (50, 14, 22), (50, 14, 27), (50, 15, 14), (50, 17, 13), (50, 17, 24), (50, 17, 25), (50, 17, 27), (41, 18, 21), (50, 18, 13)): b.set(x, y, z, 'barrel[facing=up]')
    b.set(12, 19, 19, 'brown_terracotta'); b.set(102, 14, 17, 'magenta_wool'); b.set(102, 14, 22, 'orange_wool'); b.set(102, 17, 16, 'red_wool'); b.set(20, 9, 66, 'red_wool')
    # soft light on upper walls and ceilings
    for x0, z0, x1, z1, ys, v in ((14, 14, 36, 34, (13, 17, 20), 15), (55, 14, 72, 34, (13, 17, 20), 15), (79, 14, 100, 30, (13, 17, 20), 15), (79, 37, 100, 45, (13, 17, 20), 15), (79, 52, 100, 69, (13, 17, 20), 15), (14, 41, 49, 69, (13, 17, 20), 15), (62, 41, 72, 69, (14, 20, 26, 32), 15), (55, 52, 61, 69, (14, 20, 26, 31), 15), (56, 28, 101, 37, (29, 34), 14), (77, 41, 101, 55, (29, 35), 14)):
        nx, nz = max(1, round((x1 - x0) / 6)), max(1, round((z1 - z0) / 6))
        for i in range(nx + 1):
            for j in range(nz + 1):
                for y in ys: lamp(b, (round(x0 + (x1 - x0) * i / nx), y, round(z0 + (z1 - z0) * j / nz)), level=v)

# ---- the manifest's people and places
def spot(x, y, z, yaw=0): return {'pos': [x, y, z], 'yaw': yaw}
def box(*a): return {'from': list(a[:3]), 'to': list(a[3:])}
SPAWNS = {
    'hiders': [spot(63.5, 8, 57.5, 180), spot(65.5, 8, 52.5, 90), spot(48.5, 8, 57.5, 90), spot(20.5, 8, 46.5, -45), spot(27.5, 8, 64.5, 180), spot(47.5, 8, 48.5, 180), spot(24.5, 8, 33.5, 180), spot(18.5, 8, 22.5, 0), spot(47.5, 8, 28.5, 180), spot(55.5, 8, 23.5, -90), spot(71.5, 8, 16.5, 90), spot(82.5, 8, 26.5, -90), spot(97.5, 8, 24.5, 90), spot(85.5, 8, 41.5, -90), spot(82.5, 8, 63.5, -90), spot(92.5, 8, 52.5, 90), spot(71.5, 24, 34.5, -90), spot(85.5, 24, 47.5, 90)],
    'seekers': [spot(x + .5, 8, z + .5, -90) for x, z in ((58, 43), (58, 45), (56, 43), (56, 45), (58, 41), (58, 47), (56, 41), (56, 47))],
    'conversions': [spot(63.5, 8, 47.5, 0), spot(65.5, 8, 60.5, 180), spot(47.5, 8, 50.5, 90), spot(63.5, 8, 33.5, 180), spot(71.5, 24, 42.5, 180)]}
BELL = 'minecraft:block.bell.use'
RELEASE = [{'id': 'clock_front', 'region': box(60, 8, 42, 60, 12, 46), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': BELL}, {'id': 'clock_back', 'region': box(54, 8, 42, 54, 12, 46), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.wooden_door.open'},
           {'id': 'clock_dial', 'region': box(60, 27, 41, 60, 33, 47), 'motion': {'type': 'toggle', 'property': 'lit'}, 'sound': BELL}]
DRESSING = {'mobs': [], 'npcs': [], 'props': []}
PEOPLE = [(64.5, 8, 48.5, 40, 1.5), (66.5, 8, 54.5, 60, .5), (37.5, 8, 47.5, 70, 1.5), (36.3, 8, 49.5, 60, .5), (24.5, 8, 21.5, 160, 1.5), (56, 8, 24.5, -90, 1.5), (90.5, 8, 25.5, 180, 1.5), (92.5, 8, 41.5, 90, 1.5), (92.5, 8, 52.4, 100, 1.5), (74.5, 24, 34.5, -90, 1.5), (25, 13, 26, 20, .5)]
VIEWS = {'release': (50.6, 10.5, 43.6, 24, 11.6, 54, 76), 'living_top': (43.5, 19.5, 45.5, 25, 10, 55, 66), 'preview': (43.5, 19.5, 45.5, 25, 10, 55, 66), 'top': (57, 92, 41.01, 57, 0, 41, 50),
         'living_door': (24.6, 10.4, 40.2, 31, 11.8, 60, 72), 'living_fire': (33.4, 14.0, 48.2, 14, 13.2, 53, 70), 'living_cat': (28, 10.4, 46.5, 18, 9.3, 42.6, 60), 'living_village': (39.5, 10.4, 58.2, 46.5, 8.8, 66.5, 66), 'living_shelf': (36.5, 10.4, 45, 32, 12.5, 66, 72),
         'hall': (61.0, 10.4, 69.2, 64, 16, 44, 72), 'clock': (66.6, 10.4, 59.4, 59.6, 21, 44, 74), 'gallery': (67.2, 26.4, 37.5, 63, 12, 62, 70), 'front_door': (64, 10.4, 52, 61, 12.5, 70, 66),
         'kitchen': (29.6, 15.4, 13.0, 17, 10.5, 30, 74), 'kitchen_counter': (13.5, 15.4, 22.6, 30, 11.5, 20, 68), 'kitchen_floor': (22, 8.8, 34.4, 26, 10, 18, 70), 'pantry': (44, 12.6, 31.0, 45.6, 11, 14, 74), 'mezz': (43.5, 14.4, 33.2, 47.5, 11, 14, 70),
         'dining': (57.2, 15.4, 13.2, 66, 11.5, 27, 74), 'dining_table': (62.3, 13.9, 27.4, 65.5, 14.4, 13, 70), 'dining_under': (56, 8.6, 21.5, 72, 9, 24, 60),
         'sewing': (79, 10.4, 24.2, 94, 13, 15, 66), 'sewing_scarf': (96.6, 13.4, 16.5, 84, 13.5, 30, 70), 'bath': (91.6, 10.4, 45, 82, 11, 36, 70), 'bath_tub': (91, 13.4, 42.5, 100, 11.5, 40, 62), 'bed': (80.5, 10.4, 63.6, 97, 13, 57, 70), 'bed_top': (100.2, 17.4, 65.4, 82, 11, 54, 70), 'bed_under': (86, 8.6, 56, 101, 9, 62, 60),
         'attic_w': (100.5, 26.4, 33, 60, 26, 33, 62), 'attic_doll': (88.4, 26.4, 56.4, 94.4, 27.6, 44, 70), 'attic_horse': (71.5, 26.4, 36.8, 60, 26, 31, 66), 'mouse': (41.6, 9.2, 34.6, 50, 8.8, 36.6, 75)}
CUTS = {'top': 22}
# zones, wanted block light on every walkable cell, strength of the added lights
LIT = [((12, 8, 12, 37, 21, 35), 12, 15), ((41, 8, 12, 50, 21, 31), 11, 14), ((54, 8, 12, 73, 21, 35), 12, 15), ((77, 8, 12, 102, 21, 31), 12, 15), ((77, 8, 35, 102, 21, 46), 12, 15), ((77, 8, 50, 102, 21, 70), 12, 15), ((12, 8, 39, 50, 21, 70), 12, 15), ((61, 8, 39, 73, 21, 70), 12, 15), ((54, 8, 50, 60, 21, 70), 12, 15), ((54, 24, 27, 102, 34, 56), 10, 14), ((54, 24, 24, 102, 25, 59), 6, 9), ((38, 8, 32, 53, 21, 38), 6, 11)]
