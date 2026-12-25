#!/usr/bin/env python3
"""Generates the Test Arena package and the plain functional desk: structure files, manifests, preview picture.
  map.py            writes src/main/resources/... and examples/maps/test_arena
  map.py look DIR   renders the design views into DIR
The yard: x runs east, z south. Yard feet level is y=4, the house floor and its porch are one step higher."""
import json, os, random, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path.insert(0, ROOT + '/tools/preview')
from build import Build, HOR, DIR
import nbt
RES = ROOT + '/src/main/resources/data/paintedprophunt'
R = random.Random(7)
pick = lambda *s: R.choice(s)
def text(*lines): m = [json.dumps(l) for l in (list(lines) + [''] * 4)[:4]]; t = {'messages': m, 'color': 'black', 'has_glowing_text': nbt.Byte(0)}; return {'front_text': t, 'back_text': {'messages': ['""'] * 4, 'color': 'black', 'has_glowing_text': nbt.Byte(0)}, 'is_waxed': nbt.Byte(1)}

W, D = 46, 42        # last block of the scenery
RAINBOW = ['red', 'orange', 'yellow', 'lime', 'light_blue', 'blue', 'purple', 'magenta']

def ground(b):
    b.fill(0, 0, 0, W, 2, D, 'dirt'); b.fill(0, 3, 0, W, 3, D, 'grass_block')
    lane = lambda x, y, z: pick('stone_bricks', 'andesite', 'stone_bricks', 'cobblestone', 'cracked_stone_bricks', 'polished_andesite')
    b.fill(32, 3, 15, 40, 3, 38, lane); b.fill(28, 3, 3, 30, 3, 16, lane)
    for z in range(15, 39): # ragged lane edge
        if R.random() < .5: b.set(31, 3, z, lane(0, 0, 0))
    path = [(x, z) for z in range(21, 24) for x in range(12, 32)] + [(x, z) for x in range(18, 21) for z in range(20, 32)] + [(x, z) for z in range(29, 32) for x in range(13, 32)] + [(x, z) for x in range(5, 8) for z in range(5, 18)] + [(x, z) for x in range(10, 13) for z in range(20, 26)]
    for x, z in path:
        inner = sum((x + i, z + j) in path for i in (-1, 0, 1) for j in (-1, 0, 1)) == 9
        if inner or R.random() < .72: b.set(x, 3, z, 'dirt_path' if inner or R.random() < .7 else 'coarse_dirt')
    for x in range(4, 28):
        for z in (3, 4):
            if R.random() < .7: b.set(x, 3, z, pick('coarse_dirt', 'gravel', 'podzol', 'gravel'))

def tree(b, x, y, z, h, r, log, leaf, seed=0, big=False):
    q = random.Random(seed); s = 1 if big else 0
    b.fill(x, y, z, x + s, y + h, z + s, log + '[axis=y]')
    c = (x + s / 2, y + h, z + s / 2)
    for dx in range(-r - 1, r + 2 + s):
        for dy in range(-r, r + 1):
            for dz in range(-r - 1, r + 2 + s):
                p = (x + dx, y + h + dy, z + dz); d = ((p[0] - c[0]) ** 2 + ((p[1] - c[1]) * 1.45) ** 2 + (p[2] - c[2]) ** 2) ** .5
                if d < r + .25 - q.random() * .9 and p not in b.b: b.set(*p, leaf + '[persistent=true,distance=1]')

def perimeter(b):
    """Garden wall, three high with a hedge on top, murals where the lane and the garden look at it."""
    br = lambda x, y, z: 'bricks' if y > 4 else pick('stone_bricks', 'stone_bricks', 'mossy_stone_bricks', 'cracked_stone_bricks')
    for x0, z0, x1, z1 in ((3, 2, 42, 2), (3, 39, 42, 39), (3, 2, 3, 39), (42, 2, 42, 39)):
        b.fill(x0, 4, z0, x1, 7, z1, br); b.fill(x0, 8, z0, x1, 8, z1, 'brick_slab')
    for x in range(3, 43, 6):
        for z in (2, 39): b.fill(x, 4, z, x, 8, z, 'stone_bricks'); b.set(x, 9, z, 'stone_brick_slab')
    for z in range(2, 40, 6):
        for x in (3, 42): b.fill(x, 4, z, x, 8, z, 'stone_bricks'); b.set(x, 9, z, 'stone_brick_slab')
    # lane mural: a sunset in solid colours, the best place for a painted cube
    art = ['LLLLLLLL', 'LLOYYOLL', 'OOYYYYOO', 'BBBBBBBB']; col = {'L': 'light_blue_concrete', 'O': 'orange_concrete', 'Y': 'yellow_concrete', 'B': 'blue_concrete'}
    for r, l in enumerate(art):
        for i, c in enumerate(l): b.set(33 + i, 7 - r, 39, col[c])
    # garden mural: a row of paint swatches climbing the west wall
    for i, c in enumerate(RAINBOW): b.fill(3, 5, 26 + i, 3, 5 + (i % 3 == 1), 26 + i, c + '_terracotta')
    for i, (x, z, h, r_, lg, lf, big) in enumerate([(1, 8, 7, 3, 'birch_log', 'birch_leaves', 0), (1, 22, 6, 3, 'oak_log', 'oak_leaves', 0), (1, 36, 8, 3, 'birch_log', 'birch_leaves', 0), (12, 0, 7, 3, 'oak_log', 'oak_leaves', 0), (24, 0, 8, 3, 'spruce_log', 'spruce_leaves', 0), (45, 20, 7, 3, 'oak_log', 'oak_leaves', 0), (45, 33, 8, 3, 'birch_log', 'birch_leaves', 0),
                                                     (10, 41, 7, 3, 'oak_log', 'oak_leaves', 0), (22, 41, 6, 3, 'birch_log', 'birch_leaves', 0), (38, 41, 7, 3, 'oak_log', 'oak_leaves', 0), (37, 0, 7, 3, 'birch_log', 'birch_leaves', 0)]):
        t = Build(); tree(t, x, 4, z, h, r_, lg, lf, i + 1)
        for p, v in t.b.items(): # crowns stay outside the yard and may lean over the wall top
            if 0 <= p[0] <= W and 0 <= p[2] <= D and p not in b.b and (not (4 <= p[0] <= 41 and 3 <= p[2] <= 38) or p[1] >= 9): b.b[p] = v

def house(b):
    X0, X1, Z0, Z1 = 8, 27, 5, 16
    b.fill(X0, 3, Z0, X1, 3, Z1, 'dirt')
    floor = lambda x, y, z: 'white_terracotta' if x <= 15 and (x + z) % 2 else 'light_gray_terracotta' if x <= 15 else 'spruce_planks'
    b.fill(X0, 4, Z0, X1, 4, Z1, 'stone_bricks'); b.fill(X0 + 1, 4, Z0 + 1, X1 - 1, 4, Z1 - 1, floor)
    # walls: brick skirting, warm plaster, timber frame
    b.walls(X0, 5, Z0, X1, 5, Z1, 'bricks'); b.walls(X0, 6, Z0, X1, 11, Z1, 'white_terracotta'); b.walls(X0, 9, Z0, X1, 9, Z1, 'stripped_spruce_log[axis=x]')
    for z in (Z0, Z1):
        for x in (8, 12, 16, 20, 24, 27): b.fill(x, 5, z, x, 11, z, 'stripped_spruce_log')
    for x in (X0, X1):
        for z in range(Z0 + 1, Z1): b.set(x, 9, z, 'stripped_spruce_log[axis=z]')
        for z in (Z0, 9, 12, Z1): b.fill(x, 5, z, x, 11, z, 'stripped_spruce_log')
    # gables and roof
    for i in range(7):
        y = 12 + i; a, c = Z0 - 1 + i, Z1 + 1 - i
        if a + 1 <= c - 1:
            for x in (X0, X1): b.fill(x, y, a + 1, x, y, c - 1, 'white_terracotta' if i < 5 else 'stripped_spruce_log[axis=z]')
        for x in range(X0 - 1, X1 + 2):
            rf = 'oxidized_cut_copper_stairs' if (x * 7 + i * 3) % 11 else 'weathered_cut_copper_stairs'
            b.set(x, y, a, 'waxed_%s[facing=south]' % rf); b.set(x, y, c, 'waxed_%s[facing=north]' % rf)
            if i and x in (X0 - 1, X1 + 1): b.set(x, y - 1, a, 'waxed_oxidized_cut_copper_stairs[facing=north,half=top]'); b.set(x, y - 1, c, 'waxed_oxidized_cut_copper_stairs[facing=south,half=top]')
            if i == 6: b.set(x, y + 1, a, 'waxed_oxidized_cut_copper_slab'); b.set(x, y + 1, c, 'waxed_oxidized_cut_copper_slab')
    for x in (X0, X1):
        for z in (10, 11): b.fill(x, 13, z, x, 14, z, 'glass_pane')
    # skylights over the atelier
    for x in (19, 20, 23, 24):
        for i in (2, 3): b.set(x, 12 + i, Z0 - 1 + i, None); b.set(x, 12 + i, Z0 - 1 + i, 'glass')
    # chimney over the kitchen range
    b.fill(10, 12, 6, 11, 19, 6, 'bricks'); b.fill(10, 20, 6, 11, 20, 6, 'brick_wall')
    # openings, three high for seekers
    b.fill(17, 5, Z1, 19, 7, Z1, None); b.fill(X0, 5, 10, X0, 7, 11, None); b.fill(X1, 5, 10, X1, 7, 11, None)
    for x in (17, 18, 19): b.set(x, 8, Z1, 'stripped_spruce_log[axis=x]')
    # windows with ledges
    for x0, x1, y0 in ((21, 23, 6), (9, 11, 6), (13, 15, 6), (25, 26, 6)): b.fill(x0, y0, Z1, x1, 8, Z1, 'glass_pane')
    for x in list(range(9, 12)) + list(range(13, 16)) + list(range(21, 24)): b.set(x, 5, Z1 + 1, 'spruce_trapdoor[facing=south,half=top]')
    for x0, x1 in ((17, 19), (21, 23)): b.fill(x0, 6, Z0, x1, 8, Z0, 'glass_pane')
    b.fill(13, 6, Z0, 14, 7, Z0, 'glass_pane'); b.fill(X1, 6, 6, X1, 8, 8, 'glass_pane'); b.fill(X1, 6, 13, X1, 8, 15, 'glass_pane'); b.fill(X0, 6, 13, X0, 7, 14, 'glass_pane')
    for x0, x1 in ((9, 11), (13, 15), (21, 23)): b.fill(x0, 10, Z1, x1, 10, Z1, 'glass_pane')
    # loft with a stair from the atelier, a gap in the rail leads onto the one block beam
    b.fill(9, 9, 6, 15, 9, 15, 'spruce_planks')
    for i in range(5):
        for z in (6, 7):
            b.set(20 - i, 5 + i, z, 'spruce_stairs[facing=west]')
            if i: b.set(20 - i, 4 + i, z, 'spruce_stairs[facing=east,half=top]')
    for z in range(8, 16):
        if z != 11: b.set(15, 10, z, 'spruce_fence')
    b.fill(16, 9, 11, 26, 9, 11, 'stripped_spruce_log[axis=x]')
    for x in (18, 22, 25): b.set(x, 8, 11, 'chain[axis=y]'); b.set(x, 7, 11, 'lantern[hanging=true]')
    b.fill(9, 12, 10, 26, 12, 10, 'stripped_spruce_log[axis=x]')

def kitchen(b):
    b.set(10, 5, 6, 'furnace[facing=south,lit=true]'); b.set(11, 5, 6, 'smoker[facing=south]'); b.fill(10, 8, 6, 11, 8, 6, 'bricks'); b.fill(10, 6, 6, 11, 7, 6, 'bricks'); b.set(10, 9, 6, 'bricks'); b.set(11, 9, 6, 'bricks'); b.fill(10, 10, 6, 11, 11, 6, 'bricks')
    b.set(9, 5, 6, 'barrel[facing=up]'); b.set(9, 6, 6, 'potted_fern'); b.set(12, 5, 6, 'smooth_quartz'); b.set(13, 5, 6, 'water_cauldron[level=3]'); b.set(14, 5, 6, 'smooth_quartz'); b.set(13, 6, 5, 'glass_pane'); b.set(12, 6, 6, 'lever[face=floor,facing=south]')
    b.set(14, 6, 6, 'potted_azalea_bush'); b.set(12, 8, 6, 'spruce_slab[type=top]'); b.set(13, 8, 6, 'spruce_slab[type=top]'); b.set(14, 8, 6, 'spruce_slab[type=top]')
    for z in (7, 8): b.set(9, 5, z, 'smooth_quartz' if z == 7 else 'crafting_table'); b.set(9, 7, z, 'spruce_slab[type=bottom]')
    b.set(9, 6, 7, 'cake'); b.set(9, 8, 7, 'flower_pot'); b.set(9, 8, 8, 'potted_cactus'); b.set(9, 6, 8, 'stone_button[face=wall,facing=east]')
    b.set(9, 5, 9, 'composter[level=4]')
    # breakfast table: prone sightline under it
    for x, z in ((11, 12), (13, 12), (11, 14), (13, 14)): b.set(x, 5, z, 'spruce_fence')
    b.fill(11, 6, 12, 13, 6, 14, 'spruce_slab[type=bottom]'); b.set(12, 7, 13, 'potted_red_tulip'); b.set(11, 7, 14, 'candle[candles=2,lit=true]')
    b.set(10, 5, 13, 'spruce_stairs[facing=west]'); b.set(14, 5, 13, 'spruce_stairs[facing=east]'); b.set(12, 5, 15, 'spruce_stairs[facing=south]')
    b.set(12, 8, 13, 'lantern[hanging=true]'); b.set(9, 5, 15, 'chest[facing=east]'); b.set(9, 5, 14, 'barrel[facing=east]')
    b.set(15, 5, 6, 'bookshelf'); b.set(15, 6, 6, 'bookshelf'); b.set(15, 7, 6, 'bookshelf'); b.set(15, 8, 6, 'bookshelf')
    # loft: the archive, wool bales and bookshelves
    b.fill(9, 10, 14, 10, 11, 15, lambda x, y, z: pick('bookshelf', 'chiseled_bookshelf[facing=east,slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]')); b.set(11, 10, 15, 'bookshelf')
    b.set(9, 10, 8, 'white_wool'); b.set(9, 10, 9, 'white_wool'); b.set(9, 11, 8, 'light_gray_wool'); b.set(10, 10, 8, 'yellow_wool'); b.set(9, 10, 10, 'light_blue_wool')
    b.fill(11, 10, 11, 13, 10, 12, 'yellow_carpet'); b.set(12, 10, 14, 'barrel[facing=up]'); b.set(12, 11, 14, 'lantern'); b.set(13, 10, 15, 'spruce_stairs[facing=south]')
    b.set(14, 10, 14, 'decorated_pot[facing=north]')

def easel(b, x, y, z, wool, facing='south'):
    b.set(x, y, z, 'spruce_fence'); b.set(x, y + 1, z, wool)
    d = DIR[facing]; b.set(x + d[0], y + 1, z + d[2], 'spruce_wall_sign[facing=%s]' % facing) if False else None

def atelier(b):
    # shelf wall of paint blocks under the stair and the north windows
    for i, x in enumerate(range(21, 27)): b.set(x, 5, 6, ['red', 'orange', 'yellow', 'lime', 'light_blue', 'purple'][i] + '_concrete')
    for i, x in enumerate((21, 23, 24, 26)): b.set(x, 6, 6, ['white_concrete', 'potted_blue_orchid', 'magenta_concrete_powder', 'flower_pot'][i])
    b.set(17, 5, 6, 'barrel[facing=south]'); b.set(17, 5, 7, 'barrel[facing=south]')
    # big work table: crawl room below, still life on top
    for x, z in ((21, 13), (24, 13), (21, 14), (24, 14)): b.set(x, 5, z, 'dark_oak_fence')
    b.fill(21, 6, 13, 24, 6, 14, 'dark_oak_slab[type=bottom]')
    b.set(21, 7, 14, 'lantern'); b.set(24, 7, 13, 'potted_oxeye_daisy'); b.set(23, 7, 14, 'candle[candles=3]')
    # still life plinths: a placed block beside its loose twin
    b.set(26, 5, 13, 'chiseled_quartz_block'); b.set(26, 6, 13, 'lantern'); b.set(26, 5, 14, 'smooth_quartz'); b.set(26, 5, 15, 'smooth_quartz'); b.set(26, 6, 15, 'oak_planks')
    # easels
    easel(b, 19, 5, 9, 'light_blue_glazed_terracotta[facing=south]'); easel(b, 23, 5, 9, 'white_wool'); easel(b, 25, 5, 8, 'yellow_glazed_terracotta[facing=west]')
    b.fill(18, 5, 13, 19, 5, 14, 'magenta_carpet'); b.set(18, 5, 13, 'white_carpet'); b.set(22, 5, 10, 'orange_carpet'); b.set(20, 5, 11, 'light_blue_carpet'); b.set(24, 5, 11, 'lime_carpet')
    b.set(16, 5, 15, 'white_concrete'); b.set(16, 6, 15, 'white_concrete'); b.set(16, 5, 14, 'white_concrete')
    b.set(20, 6, 15, 'polished_blackstone_button[face=wall,facing=north]'); b.set(24, 7, 15, 'stone_button[face=wall,facing=north]')

def porch(b):
    """Deck on a crawlspace, pergola above."""
    b.fill(9, 4, 17, 26, 4, 19, lambda x, y, z: 'stripped_oak_log[axis=x]' if z == 19 else 'oak_planks')
    # crawlspace one block high: in at the west pit, under the deck, a branch below the house up to the hatch, out at the east pit
    b.fill(7, 3, 18, 28, 3, 18, None); b.fill(7, 3, 17, 8, 3, 18, None); b.fill(27, 3, 17, 28, 3, 18, None); b.fill(20, 3, 12, 20, 3, 18, None); b.fill(14, 3, 17, 15, 3, 18, None); b.fill(20, 3, 12, 21, 3, 12, None)
    for x in range(7, 29): b.set(x, 2, 18, pick('coarse_dirt', 'gravel', 'packed_mud'))
    b.set(14, 3, 17, 'red_wool'); b.set(24, 3, 17, None); b.set(25, 3, 17, 'cobweb'); b.set(24, 3, 17, 'jack_o_lantern[facing=south]'); b.set(12, 3, 17, 'mushroom_stem'); b.set(11, 3, 17, 'red_mushroom')
    b.set(21, 4, 12, None); b.set(20, 4, 12, None); b.set(20, 5, 12, 'spruce_trapdoor[facing=west,open=true,half=bottom]') if False else b.set(21, 4, 12, 'spruce_trapdoor[facing=west,open=true,half=top]')
    for z in (17, 19): b.set(7, 4, z, 'spruce_fence') if z == 19 else None
    # posts, rail, pergola
    for x in (9, 14, 22, 26): b.fill(x, 5, 19, x, 7, 19, 'spruce_fence'); b.set(x, 8, 19, 'stripped_oak_log[axis=z]')
    b.fill(8, 8, 19, 27, 8, 19, 'stripped_oak_log[axis=x]')
    for x in range(8, 28, 2): b.fill(x, 9, 17, x, 9, 20, 'oak_slab[type=bottom]')
    for x in range(9, 27):
        if R.random() < .42: b.set(x, 9 if x % 2 else 10, 18, 'flowering_azalea_leaves[persistent=true]' if R.random() < .5 else 'azalea_leaves[persistent=true]')
    for x in list(range(10, 14)) + list(range(23, 26)): b.set(x, 5, 19, 'spruce_fence')
    for x in (12, 24): b.set(x, 7, 19, 'lantern[hanging=true]')
    b.set(16, 7, 19, 'lantern[hanging=true]')
    for x in range(16, 21): b.set(x, 4, 20, 'oak_stairs[facing=north]')
    b.set(15, 4, 20, 'mossy_stone_bricks'); b.set(21, 4, 20, 'mossy_stone_bricks'); b.set(15, 5, 20, 'potted_allium'); b.set(21, 5, 20, 'potted_white_tulip')
    b.set(9, 5, 17, 'barrel[facing=up]'); b.set(9, 6, 17, 'potted_dandelion'); b.set(12, 5, 18, 'oak_stairs[facing=north]'); b.set(13, 5, 18, 'oak_stairs[facing=north]')
    b.set(25, 5, 17, 'loom[facing=south]'); b.set(24, 5, 17, 'yellow_wool'); b.set(26, 5, 17, 'cartography_table'); b.set(20, 7, 17, 'spruce_wall_sign[facing=south,waterlogged=false]', dict(id='minecraft:sign', **text('', 'WET PAINT', 'mind the walls')))
    b.set(20, 6, 17, 'stone_button[face=wall,facing=south]')

def garage(b):
    """Seekers wait here. Full cubes on every side, the roller door is the only way out."""
    br = lambda x, y, z: 'polished_andesite' if y == 4 else 'bricks'
    b.fill(31, 3, 5, 41, 3, 14, 'smooth_stone'); b.walls(31, 4, 5, 41, 11, 14, br); b.fill(32, 9, 6, 40, 9, 13, 'spruce_planks'); b.fill(32, 10, 6, 40, 11, 13, 'bricks')
    b.walls(31, 12, 5, 41, 12, 14, 'stone_bricks'); b.fill(32, 12, 6, 40, 12, 13, 'gray_concrete'); b.walls(31, 13, 5, 41, 13, 14, 'stone_brick_slab')
    for x in (31, 41):
        for z in (5, 14): b.fill(x, 4, z, x, 12, z, 'stone_bricks'); b.set(x, 13, z, 'stone_bricks'); b.set(x, 14, z, 'stone_brick_slab')
    # the painted roller door
    art = ['WWYYYWW', 'WYYYYYW', 'WYKYKYW', 'WWYYYWW']; col = {'W': 'white_concrete', 'Y': 'yellow_concrete', 'K': 'black_concrete'}
    for r, l in enumerate(art):
        for i, c in enumerate(l): b.set(33 + i, 7 - r, 14, col[c])
    b.fill(33, 8, 14, 39, 8, 14, 'polished_andesite')
    b.fill(32, 4, 14, 32, 7, 14, 'polished_andesite'); b.fill(40, 4, 14, 40, 7, 14, 'polished_andesite')
    b.set(32, 9, 15, 'lantern[hanging=false]') if False else None
    for x in (32, 40): b.set(x, 7, 15, 'wall_torch[facing=south]')
    b.set(36, 9, 15, 'spruce_wall_sign[facing=south]', dict(id='minecraft:sign', **text('GARAGE', '', 'stand clear', 'of the door')))
    # inside
    for x, z in ((34, 7), (38, 7), (34, 11), (38, 11)): b.set(x, 8, z, 'lantern[hanging=true]')
    for i, c in enumerate(('red', 'yellow', 'blue')): b.set(33 + i, 4, 6, c + '_concrete')
    b.set(32, 4, 6, 'barrel[facing=up]'); b.set(32, 5, 6, 'barrel[facing=up]'); b.set(32, 4, 7, 'barrel[facing=east]'); b.set(34, 5, 6, 'white_concrete')
    b.fill(38, 4, 6, 40, 4, 6, 'spruce_stairs[facing=north]'); b.fill(40, 4, 9, 40, 4, 11, 'spruce_slab[type=bottom]'); b.set(40, 4, 13, 'cartography_table'); b.set(32, 4, 13, 'anvil[facing=south]'); b.set(32, 4, 12, 'smithing_table'); b.set(32, 5, 12, 'potted_cactus')
    b.fill(34, 4, 9, 38, 4, 11, 'light_gray_carpet'); b.fill(35, 4, 10, 37, 4, 10, 'yellow_carpet')
    # behind the garage: a dead end full of leftovers
    b.set(33, 4, 3, 'composter'); b.set(34, 4, 3, 'composter[level=6]'); b.set(38, 4, 3, 'oak_planks'); b.set(39, 4, 3, 'oak_planks'); b.set(39, 5, 3, 'spruce_planks'); b.set(40, 4, 3, 'white_wool'); b.set(41, 4, 3, 'barrel[facing=up]'); b.set(41, 4, 4, 'cobweb') if False else None
    b.set(36, 4, 4, 'iron_trapdoor[half=bottom]'); b.set(37, 5, 4, 'stone_button[face=wall,facing=north]')

def passage(b):
    # clothes line of canvases drying between house and garage
    b.fill(28, 9, 8, 30, 9, 8, 'chain[axis=x]'); b.fill(28, 9, 12, 30, 9, 12, 'chain[axis=x]')
    b.set(29, 8, 8, 'lantern[hanging=true]')
    b.set(28, 4, 13, 'spruce_stairs[facing=west]'); b.set(28, 4, 9, 'stone_brick_stairs[facing=west]'); b.set(28, 4, 10, 'stone_brick_stairs[facing=west]'); b.set(28, 4, 11, 'stone_brick_stairs[facing=west]'); b.set(28, 4, 12, 'potted_fern') if False else None
    b.set(30, 4, 6, 'barrel[facing=west]'); b.set(30, 4, 7, 'barrel[facing=up]'); b.set(30, 5, 6, 'potted_brown_mushroom'); b.set(30, 6, 12, 'red_wall_banner[facing=west]'); b.set(30, 6, 10, 'yellow_wall_banner[facing=west]')
    b.set(7, 4, 10, 'stone_brick_stairs[facing=east]'); b.set(7, 4, 11, 'stone_brick_stairs[facing=east]')

def pen(b):
    for x in range(4, 11):
        for z in (19, 25): b.set(x, 4, z, 'oak_fence')
    for z in range(19, 26): b.set(10, 4, z, 'oak_fence')
    b.set(10, 4, 22, 'oak_fence_gate[facing=east,open=true]'); b.fill(4, 3, 20, 9, 3, 24, lambda x, y, z: pick('grass_block', 'grass_block', 'dirt_path', 'coarse_dirt'))
    b.set(4, 4, 20, 'hay_block[axis=x]'); b.set(5, 4, 20, 'hay_block'); b.set(4, 5, 20, 'hay_block[axis=z]'); b.set(4, 4, 21, 'hay_block'); b.set(4, 4, 24, 'water_cauldron[level=3]')
    # the pit into the crawlspace sits in front of the pen
    b.set(8, 4, 19, 'oak_fence'); b.set(7, 4, 19, 'oak_fence')

def greenhouse(b):
    X0, X1, Z0, Z1 = 4, 12, 27, 35
    b.fill(X0, 3, Z0, X1, 3, Z1, 'packed_mud'); b.walls(X0, 4, Z0, X1, 4, Z1, 'mud_bricks'); b.walls(X0, 5, Z0, X1, 7, Z1, 'glass')
    for x in (X0, 8, X1):
        for z in (Z0, Z1): b.fill(x, 5, z, x, 7, z, 'stripped_birch_log')
    for z in (31,):
        for x in (X0, X1): b.fill(x, 5, z, x, 7, z, 'stripped_birch_log')
    b.walls(X0, 8, Z0, X1, 8, Z1, 'stripped_birch_log[axis=x]')
    for z in range(Z0 + 1, Z1): b.set(X0, 8, z, 'stripped_birch_log[axis=z]'); b.set(X1, 8, z, 'stripped_birch_log[axis=z]')
    for z in range(Z0, Z1 + 1):
        f = z in (Z0, 31, Z1); g = 'stripped_birch_log[axis=x]' if f else 'glass'
        for x in (5, 6, 10, 11): b.set(x, 9, z, g)
        for x in (7, 8, 9): b.set(x, 10, z, g)
        if f and z != 31: b.fill(7, 9, z, 9, 9, z, 'glass'); b.set(8, 9, z, 'stripped_birch_log')
    # roof vents, moved by the map script
    for z in (29, 33):
        for x in (6, 10): b.set(x, 9, z, 'birch_trapdoor[facing=%s,half=bottom]' % ('east' if x == 6 else 'west'))
    # entrances
    b.fill(X1, 4, 29, X1, 6, 30, None); b.fill(6, 4, Z0, 7, 6, Z0, None) ; b.set(X1, 7, 29, 'glass'); b.set(X1, 7, 30, 'glass')
    # beds and benches
    b.fill(5, 4, 28, 5, 4, 34, lambda x, y, z: 'farmland[moisture=7]'); 
    for z, c in zip(range(28, 35), ('carrots[age=7]', 'carrots[age=5]', 'beetroots[age=3]', 'beetroots[age=3]', 'wheat[age=7]', 'wheat[age=6]', 'potatoes[age=7]')): b.set(5, 5, z, c)
    b.fill(8, 5, 30, 8, 5, 33, 'birch_slab[type=bottom]'); b.set(8, 4, 30, 'birch_fence'); b.set(8, 4, 33, 'birch_fence')
    for z, p in ((30, 'potted_pink_tulip'), (31, 'potted_cornflower'), (32, 'potted_bamboo'), (33, 'potted_flowering_azalea_bush')): b.set(8, 5, z, 'birch_slab[type=bottom]'); b.set(8, 6, z, p)
    b.set(11, 4, 34, 'composter[level=7]'); b.set(11, 4, 33, 'melon'); b.set(10, 4, 34, 'pumpkin'); b.set(11, 5, 34, 'potted_fern'); b.set(11, 4, 28, 'moss_block'); b.set(11, 5, 28, 'azalea')
    b.set(8, 9, 31, 'chain'); b.set(8, 8, 31, 'lantern[hanging=true]')

def shed(b):
    """Tool shed. The two wide gap behind it bends round the corner of the lane."""
    X0, X1, Z0, Z1 = 22, 29, 32, 36
    b.fill(X0, 3, Z0, X1, 3, Z1, 'spruce_planks'); b.walls(X0, 4, Z0, X1, 7, Z1, lambda x, y, z: 'spruce_log' if (x in (X0, X1) and z in (Z0, Z1)) else 'dark_oak_planks' if y in (4, 7) else 'spruce_planks')
    b.fill(24, 4, Z0, 26, 6, Z0, None); b.fill(X1, 4, 34, X1, 6, 34, None)
    b.fill(X0 + 1, 8, Z0 + 1, X1 - 1, 8, Z1 - 1, 'dark_oak_planks')
    for x in range(X0 - 1, X1 + 2): # shallow roof
        for z, h, t in ((Z0 - 1, 7, 'top'), (Z0, 8, 'bottom'), (Z0 + 1, 8, 'top'), (Z0 + 2, 9, 'bottom'), (Z0 + 3, 8, 'top'), (Z1, 8, 'bottom'), (Z1 + 1, 7, 'top')):
            b.set(x, h, z, 'dark_oak_slab[type=%s]' % t)
    b.fill(X0, 8, Z0 + 1, X0, 8, Z1 - 1, 'dark_oak_planks'); b.fill(X1, 8, Z0 + 1, X1, 8, Z1 - 1, 'dark_oak_planks'); b.fill(X0 + 1, 8, Z0 + 1, X1 - 1, 8, Z1 - 1, 'dark_oak_slab[type=top]')
    b.set(X0, 5, 34, 'glass_pane'); b.set(23, 4, 35, 'barrel[facing=up]'); b.set(23, 5, 35, 'barrel[facing=north]'); b.set(24, 4, 35, 'grindstone[face=floor,facing=north]'); b.set(23, 4, 33, 'white_concrete_powder'); b.set(23, 4, 34, 'sand'); b.set(28, 4, 35, 'cauldron'); b.set(27, 4, 35, 'stonecutter[facing=north]')
    b.fill(25, 6, 35, 27, 6, 35, 'spruce_slab[type=top]'); b.set(25, 7, 35, 'red_candle[candles=3]'); b.set(26, 7, 35, 'flower_pot'); b.set(25, 7, 33, 'lantern[hanging=true]')
    # behind: ladder of junk in the blind corner
    b.set(30, 4, 38, 'cobblestone'); b.set(22, 4, 38, 'spruce_log[axis=x]'); b.set(23, 4, 38, 'spruce_log[axis=x]'); b.set(24, 4, 38, 'spruce_log[axis=x]'); b.set(23, 5, 38, 'spruce_log[axis=x]'); b.set(27, 5, 37, 'spruce_button[face=wall,facing=south]'); b.set(28, 4, 38, 'dead_bush') if False else None
    b.set(26, 4, 38, 'mossy_cobblestone'); b.set(26, 5, 38, 'moss_carpet')

def cubes(b):
    """Cube garden: crates and colour cubes in loose stacks. One more painted cube is never out of place."""
    st = [(14, 33, ['oak_planks', 'oak_planks', 'yellow_concrete']), (15, 33, ['oak_planks', 'red_concrete']), (14, 34, ['birch_planks']), (17, 34, ['light_blue_concrete', 'white_concrete']), (18, 34, ['white_concrete']), (18, 35, ['lime_concrete', 'orange_concrete', 'light_blue_concrete']), (15, 36, ['magenta_concrete']), (16, 37, ['oak_planks', 'oak_planks']), (15, 37, ['spruce_planks']),
          (19, 37, ['yellow_concrete', 'white_concrete']), (20, 37, ['oak_planks']), (20, 33, ['red_concrete']), (13, 37, ['hay_block', 'hay_block']), (13, 36, ['hay_block'])]
    for x, z, s in st:
        for i, t in enumerate(s): b.set(x, 4 + i, z, t)
    b.fill(13, 3, 32, 21, 3, 38, lambda x, y, z: pick('smooth_sandstone', 'smooth_sandstone', 'cut_sandstone', 'grass_block'))
    # crane: the map script lifts the crate to the hook
    b.fill(19, 4, 35, 19, 8, 35, 'spruce_fence'); b.fill(19, 9, 35, 20, 9, 35, 'stripped_spruce_log[axis=x]'); b.set(20, 8, 35, 'chain'); b.set(20, 4, 35, 'barrel[facing=up]'); b.set(20, 3, 35, 'smooth_sandstone')

def garden(b):
    # old oak in the middle of the garden with a bench round it and lanterns below
    t = Build(); tree(t, 25, 4, 25, 8, 5, 'oak_log', 'oak_leaves', 42, True)
    for p, v in t.b.items():
        if p[1] >= 8 or v[0].endswith('_log'): b.b[p] = v
    for x, z in ((24, 25), (27, 26), (25, 27), (26, 24)): b.set(x, 4, z, 'oak_wood')
    for p, dirs in (((27, 6, 25), 'x'), ((24, 7, 26), 'x'), ((26, 7, 27), 'z')): b.set(*p, 'oak_log[axis=%s]' % dirs)
    b.set(28, 6, 25, 'oak_log[axis=x]'); b.set(28, 5, 25, 'lantern[hanging=true]'); b.set(23, 7, 26, 'oak_log[axis=x]'); b.set(23, 6, 26, 'chain'); b.set(23, 5, 26, 'soul_lantern[hanging=true]'); b.set(26, 7, 28, 'oak_log[axis=z]'); b.set(26, 6, 28, 'oak_leaves[persistent=true]')
    # pond with stepping stones
    for x in range(13, 18):
        for z in range(24, 29):
            if (x - 15) ** 2 + (z - 26) ** 2 <= 5: b.set(x, 3, z, 'water'); b.set(x, 2, z, pick('sand', 'gravel', 'clay'))
    for x, z in ((15, 28), (15, 26), (15, 24)): b.set(x, 3, z, 'stone_brick_slab[type=top,waterlogged=true]')
    b.set(14, 4, 26, 'lily_pad'); b.set(16, 4, 27, 'lily_pad'); b.set(13, 4, 28, 'mossy_cobblestone'); b.set(17, 4, 24, 'stone_brick_slab'); b.set(18, 4, 28, 'moss_carpet')
    # low wall along the lane: one block ledge, corner to peek round
    for z in list(range(20, 24)) + list(range(26, 30)): b.set(30, 4, z, 'stone_bricks'); b.set(30, 5, z, 'stone_brick_slab')
    b.set(30, 5, 20, 'potted_white_tulip') if False else None; b.set(30, 6, 23, None)
    b.fill(30, 4, 24, 30, 5, 24, None); b.set(30, 5, 23, 'stone_bricks'); b.set(30, 6, 23, 'lantern'); b.set(30, 5, 26, 'stone_bricks'); b.set(30, 6, 26, 'lantern')
    # wagon on the lane
    b.fill(36, 5, 23, 38, 5, 27, 'spruce_slab[type=bottom]')
    for z in range(23, 28): b.set(36, 6, z, 'spruce_trapdoor[facing=east,open=true]'); b.set(38, 6, z, 'spruce_trapdoor[facing=west,open=true]')
    for z in (24, 26):
        for x, f in ((35, 'west'), (39, 'east')): b.set(x, 4, z, 'dark_oak_trapdoor[facing=%s,open=true]' % f); b.set(x, 5, z, 'dark_oak_trapdoor[facing=%s,open=true]' % f) if z == 26 else None
        b.set(37, 4, z, 'stripped_dark_oak_log[axis=x]')
    b.set(37, 6, 27, 'spruce_trapdoor[facing=north,open=true]'); b.set(37, 5, 22, 'spruce_fence'); b.set(37, 5, 21, 'spruce_fence'); b.set(36, 6, 25, 'light_blue_wool')
    b.set(37, 6, 24, 'hay_block[axis=x]'); b.set(37, 6, 25, 'orange_wool'); b.set(37, 6, 26, 'barrel[facing=up]'); b.set(37, 7, 24, 'white_wool')
    # lane furniture
    b.set(41, 4, 17, 'barrel[facing=up]'); b.set(41, 4, 18, 'barrel[facing=west]'); b.set(41, 5, 17, 'potted_poppy'); b.set(41, 4, 30, 'spruce_stairs[facing=east]'); b.set(41, 4, 31, 'spruce_stairs[facing=east]'); b.set(41, 4, 32, 'spruce_stairs[facing=east]')
    b.set(41, 4, 36, 'oak_planks'); b.set(41, 5, 36, 'oak_planks'); b.set(41, 4, 37, 'oak_planks'); b.set(41, 4, 38, 'blue_concrete'); b.set(40, 4, 38, 'orange_concrete'); b.set(33, 4, 38, 'blue_concrete')
    b.set(31, 4, 17, 'oak_fence'); b.set(31, 5, 17, 'oak_fence'); b.set(31, 6, 17, 'lantern')
    # picnic table in the grass, a top slab bench beside it
    # planting
    beds = [(x, 20) for x in list(range(12, 15)) + list(range(22, 27))] + [(x, 24) for x in range(20, 23)] + [(41, z) for z in list(range(19, 29)) + [34]] + [(4, z) for z in range(5, 18)] + [(x, 28) for x in range(27, 30)] + [(13, z) for z in (22, 23, 30, 31)] + [(x, 38) for x in range(4, 13)] + [(x, 37) for x in range(4, 12)] + [(x, 36) for x in range(5, 12)]
    fl = ['poppy', 'dandelion', 'cornflower', 'oxeye_daisy', 'allium', 'pink_tulip', 'orange_tulip', 'azure_bluet', 'short_grass', 'short_grass', 'fern']
    for x, z in beds:
        if (x, 4, z) not in b.b and R.random() < .72:
            b.set(x, 3, z, 'grass_block')
            r = R.random()
            if r < .13: b.tall(x, 4, z, pick('peony', 'lilac', 'rose_bush'))
            else: b.set(x, 4, z, pick(*fl))
    for x in range(4, 42):
        for z in range(18, 39):
            if (x, 4, z) not in b.b and b.get(x, 3, z)[0] == 'minecraft:grass_block' and not (4 <= x <= 9 and 19 <= z <= 25) and R.random() < .2: b.set(x, 4, z, pick('short_grass', 'short_grass', 'short_grass', 'fern', 'dandelion', 'azure_bluet'))
    # ivy on the outside of the house
    for x in (9, 10, 13, 14, 25, 26):
        for y in range(6, 11):
            if (x, y, 4) not in b.b and b.get(x, y, 5)[0].endswith('terracotta') and R.random() < .6: b.set(x, y, 4, 'vine[south=true]')
    for x, z, d, f in [(x, 3, 'north', 1) for x in range(5, 41)] + [(x, 38, 'south', 1) for x in range(4, 32)] + [(4, z, 'west', 1) for z in range(5, 26)] + [(41, z, 'east', 1) for z in range(17, 38)]:
        n = R.choice((0, 0, 0, 1, 2, 3)) if (x + z) % 7 < 4 else 0
        for y in range(7, 7 - n, -1):
            if (x, y, z) not in b.b: b.set(x, y, z, 'vine[%s=true]' % d)
            else: break
    # north alley: bins, gas bottles, logs
    b.set(10, 4, 4, 'barrel[facing=up]'); b.set(11, 4, 4, 'barrel[facing=north]'); b.set(18, 4, 3, 'spruce_log[axis=z]'); b.set(19, 4, 3, 'spruce_log[axis=z]'); b.set(18, 5, 3, 'spruce_log[axis=z]'); b.set(24, 4, 4, 'white_concrete'); b.set(24, 5, 4, 'flower_pot'); b.set(15, 4, 3, 'cauldron'); b.set(22, 4, 3, 'mossy_cobblestone')
    b.set(4, 4, 3, 'oak_leaves[persistent=true]'); b.set(4, 5, 3, 'oak_leaves[persistent=true]'); b.set(5, 4, 3, 'oak_leaves[persistent=true]')

def arena():
    R.seed(7); b = Build(); ground(b); perimeter(b); house(b); kitchen(b); atelier(b); garage(b); porch(b); passage(b); pen(b); greenhouse(b); cubes(b); garden(b); shed(b)
    b.connect(); return b

def frame(item, facing, x, y, z): return {'type': 'minecraft:item_frame', 'pos': [x + .5, y + .5, z + .5], 'nbt': {'Facing': 'down up north south west east'.split().index(facing), 'Item': {'id': 'minecraft:' + item, 'count': 1}}}
def spot(x, y, z, yaw): return {'pos': [x, y, z], 'yaw': yaw}
def box(*a): return {'from': list(a[:3]), 'to': list(a[3:])}

ARENA = {
    'format': 1, 'id': 'paintedprophunt:test_arena', 'name': 'Test Arena', 'description': "A painter's back yard: studio, kitchen, greenhouse, garage. Small, bright, and full of things that could be you.", 'players': {'min': 2, 'max': 12}, 'preview': 'preview.png',
    'pieces': [], 'bounds': box(0, 0, 0, W, 21, D), 'time': 3200, 'weather': 'clear', 'safe': spot(19.5, 4, 22.5, 180),
    'spawns': {
        'hiders': [spot(19.5, 4, 22.5, 0), spot(17.5, 4, 22.5, 45), spot(21.5, 4, 22.5, -45), spot(12.5, 4, 22.5, 90), spot(19.5, 4, 26.5, 0), spot(16.5, 4, 30.5, 45), spot(22.5, 4, 30.5, -45), spot(27.5, 4, 22.5, -90), spot(18.5, 5, 18.5, 180), spot(18.5, 5, 11.5, 180), spot(28.5, 4, 30.5, -90), spot(12.5, 4, 24.5, 180)],
        'seekers': [spot(x + .5, 4, z + .5, 0) for z in (12, 8) for x in (36, 34, 38)],
        'conversions': [spot(36.5, 4, 17.5, 0), spot(33.5, 4, 17.5, 0), spot(39.5, 4, 17.5, 0), spot(34.5, 4, 35.5, 180), spot(6.5, 4, 15.5, 0)]},
    'waiting': box(31, 3, 5, 41, 9, 14),
    'doors': [{'id': 'garage', 'region': box(33, 4, 14, 39, 7, 14), 'motion': {'type': 'slide', 'direction': 'up', 'ticks': 50}, 'sound': 'minecraft:block.iron_door.open'}],
    'play': box(4, 2, 3, 41, 19, 38), 'spectate': box(1, 2, 1, 45, 21, 41),
    'protected': [{'name': 'garage roof', 'region': box(31, 12, 5, 41, 19, 14)}],
    'dressing': {
        'mobs': [{'type': 'minecraft:cow', 'pos': [7.5, 4, 22.5], 'yaw': 30, 'area': box(6, 4, 20, 9, 5, 24)}, {'type': 'minecraft:chicken', 'pos': [6.5, 4, 16.5], 'yaw': -90, 'area': box(5, 4, 12, 7, 5, 16)},
                 {'type': 'minecraft:cat', 'pos': [12.5, 10, 11.5], 'yaw': -90, 'behavior': 'stand', 'nbt': {'variant': 'minecraft:calico'}}],
        'npcs': [{'type': 'minecraft:villager', 'name': 'The Critic', 'pos': [23.5, 5, 11.5], 'yaw': 180, 'nbt': {'VillagerData': {'type': 'minecraft:plains', 'profession': 'minecraft:librarian', 'level': 1}}}],
        'props': [frame('lantern', 'west', 26, 7, 14), {'type': 'minecraft:item', 'pos': [26.5, 6, 14.5], 'nbt': {'Item': {'id': 'minecraft:lantern', 'count': 1}}}, frame('oak_planks', 'west', 26, 7, 15), {'type': 'minecraft:armor_stand', 'pos': [17.5, 5, 9.5], 'yaw': -40, 'nbt': {'ShowArms': True}}],
        'moving': [{'id': 'vents', 'region': box(6, 9, 29, 10, 9, 33), 'motion': {'type': 'toggle', 'property': 'open'}, 'delay': 200, 'open_for': 300, 'closed_for': 300, 'sound': 'minecraft:block.wooden_trapdoor.open'},
                   {'id': 'hoist', 'region': box(20, 4, 35, 20, 4, 35), 'motion': {'type': 'slide', 'direction': 'up', 'distance': 3, 'ticks': 60}, 'delay': 400, 'open_for': 260, 'closed_for': 340}]}}

def desk():
    """Plain functional desk until the lobby art replaces it: a wooden table top with the marked places."""
    R.seed(3); b = Build(); b.fill(0, 3, 0, 48, 3, 32, lambda x, y, z: pick('spruce_planks', 'spruce_planks', 'spruce_planks', 'stripped_spruce_log[axis=x]')); b.fill(0, 2, 0, 48, 2, 32, 'dark_oak_planks'); b.fill(1, 1, 1, 47, 1, 31, 'dark_oak_planks')
    for x in range(0, 49): b.set(x, 4, 0, 'dark_oak_slab'); b.set(x, 4, 32, 'dark_oak_slab')
    for z in range(0, 33): b.set(0, 4, z, 'dark_oak_slab'); b.set(48, 4, z, 'dark_oak_slab')
    b.fill(17, 4, 11, 31, 4, 19, lambda x, y, z: 'light_blue_carpet' if (x - 17) % 7 == 0 else 'white_carpet')              # paper sheet at the spawn
    b.fill(20, 4, 4, 28, 4, 5, 'white_concrete'); b.fill(20, 5, 4, 28, 8, 4, 'white_concrete'); b.fill(19, 4, 4, 19, 8, 4, 'red_concrete')                                             # panel pad
    b.fill(4, 4, 6, 12, 4, 14, 'yellow_carpet'); s = ['furnace[facing=east]', 'oak_stairs[facing=west]', 'lantern', 'oak_planks', 'potted_red_tulip', 'birch_planks', 'chest[facing=east]', 'poppy']
    b.fill(4, 3, 6, 4, 3, 14, 'grass_block'); [b.set(4, 4, 6 + i, q) for i, q in enumerate(s)]; b.fill(12, 4, 6, 12, 6, 6, 'bricks'); b.set(12, 5, 7, 'stone_button[face=wall,facing=south]')
    b.fill(38, 4, 8, 42, 4, 12, 'magenta_carpet'); b.set(40, 4, 10, 'note_block'); b.fill(43, 4, 18, 43, 8, 24, 'stripped_oak_log'); b.fill(4, 4, 18, 4, 8, 24, 'dark_oak_planks')
    m = {'spawn': spot(24.5, 4.0625, 15.5, 180), 'panel': spot(24.5, 5.5, 5.5, 0), 'practice': spot(8.5, 4.0625, 10.5, 90), 'trial_taunts': spot(40.5, 5, 10.5, 0), 'map_display': spot(43, 6.5, 21.5, 90), 'settings_board': spot(5, 6.5, 21.5, -90)}
    for i in range(12): x = 8 + (i % 6) * 6 + 1; z = 27 if i < 6 else 30; b.fill(x, 4, z, x, 4 + i // 6, z, 'chiseled_quartz_block'); m['exhibit_%d' % i] = spot(x + .5, 5 + i // 6, z + .5, 180)
    b.connect(); return b, {'format': 1, 'pieces': [], 'bounds': box(0, 0, 0, 48, 14, 32), 'time': 5000, 'weather': 'clear', 'practice': [{'name': 'samples', 'region': box(4, 3, 6, 12, 7, 14)}], 'markers': m}

def pieces(b, man, folder, cut=48):
    lo, hi = man['bounds']['from'], man['bounds']['to']; shutil.rmtree(folder + '/pieces', ignore_errors=True); man = dict(man, pieces=[])
    for x in range(lo[0], hi[0] + 1, cut):
        for z in range(lo[2], hi[2] + 1, cut): n = 'pieces/part_%d_%d.nbt' % (x // cut, z // cut); b.save('%s/%s' % (folder, n), (x, lo[1], z), (min(x + cut - 1, hi[0]), hi[1], min(z + cut - 1, hi[2]))); man['pieces'].append({'file': n, 'origin': [x, lo[1], z]})
    return man
def write(man, p):
    """Readable JSON: short values stay on one line."""
    def f(v, ind):
        s = json.dumps(v, ensure_ascii=False)
        if not isinstance(v, (dict, list)) or len(s) + ind < 150 and ind: return s
        pad = '\n' + ' ' * (ind + 2)
        return ('{' + ','.join(pad + json.dumps(k) + ': ' + f(x, ind + 2) for k, x in v.items()) + '\n' + ' ' * ind + '}') if isinstance(v, dict) else '[' + ','.join(pad + f(x, ind + 2) for x in v) + '\n' + ' ' * ind + ']'
    open(p, 'w', encoding='utf8').write(f(man, 0) + '\n')

VIEWS = {'overview': (52, 34, 58, 21, 3, 20, 42), 'overview2': (-6, 32, 58, 22, 4, 20, 42), 'overview3': (48, 30, -14, 22, 4, 20, 44), 'garden': (13.5, 6.4, 31.5, 25, 6.5, 19, 75), 'porch': (11, 6.8, 26, 21, 6.6, 15, 75), 'atelier': (17.2, 7.2, 15.5, 25, 6.2, 8, 85), 'atelier2': (26.2, 7.4, 6.6, 18, 6, 14, 85), 'kitchen': (15.6, 7.3, 10.6, 9, 6, 9, 85), 'loft': (14.6, 11.8, 6.8, 20, 9, 12, 85), 'lane': (36.5, 6.5, 16, 36.5, 5.5, 38, 75),
         'lane_back': (36, 6.5, 37.5, 35, 6, 10, 75), 'garage': (40.3, 7.4, 13.4, 34, 5, 7, 88), 'greenhouse': (12, 6.5, 28, 6, 5, 33, 85), 'cubes': (22, 6.6, 31, 15, 5, 37, 75), 'shed_corner': (30.8, 6.4, 37.6, 22, 5, 38, 80), 'alley': (4.6, 6.4, 5, 20, 5.2, 3.6, 75), 'crawl': (8.5, 3.6, 18.5, 20, 3.5, 18.5, 80), 'pit': (4.6, 5.8, 15.5, 10, 4, 19, 75), 'passage': (29.5, 6.5, 17, 29.5, 6, 6, 78), 'prone': (18, 5.5, 15.2, 25, 5.4, 12, 75), 'tree': (20, 6.2, 31, 27, 7, 23, 80)}
def scene(b, man, people=True):
    import render; s = render.Scene().add(b)
    d = man.get('dressing', {}); [s.entity(e['type'], *e['pos'], e.get('yaw', 0), **e.get('nbt', {})) for k in ('mobs', 'npcs', 'props') for e in d.get(k, [])]
    if people: s.entity('player', 33.5, 4, 19.5, 160, scale=1.5); s.entity('player', 21.5, 4, 27.5, 60, scale=.5); s.entity('player', 22.5, 5, 7.6, 150, scale=1.5); s.entity('player', 14.5, 5, 9.5, 60, scale=1.5)
    return s

def main():
    a, (dk, dm) = arena(), desk()
    if len(sys.argv) > 2 and sys.argv[1] == 'look':
        s = scene(a, ARENA); want = sys.argv[3:] or list(VIEWS); s.shoot([('%s/%s.png' % (sys.argv[2], v), VIEWS[v], None) for v in want if v in VIEWS], (1100, 620), ARENA['time'])
        if 'plan' in want: s.plan(sys.argv[2] + '/plan.png', 8, (1200, 1100)); s.plan(sys.argv[2] + '/plan_low.png', 4, (1200, 1100))
        if 'desk' in want: t = scene(dk, dm, False); t.shoot([(sys.argv[2] + '/desk.png', (24, 24, 52, 24, 2, 14, 55), None), (sys.argv[2] + '/desk_eye.png', (24.5, 5.7, 17, 24.5, 5.5, 4, 80), None)], (1100, 620), 5000)
        return
    out = RES + '/paintedprophunt_maps/test_arena'; os.makedirs(out, exist_ok=True); write(pieces(a, ARENA, out), out + '/map.json')
    from PIL import Image
    s = scene(a, ARENA, False); s.shoot([(out + '/preview.png', (49, 27, 53, 22, 4.5, 21, 40), None)], (1024, 576), ARENA['time']); Image.open(out + '/preview.png').resize((640, 360), Image.LANCZOS).convert('RGB').quantize(255, dither=Image.Dither.FLOYDSTEINBERG).save(out + '/preview.png', optimize=True)
    ex = ROOT + '/examples/maps/test_arena'; shutil.rmtree(ex, ignore_errors=True); shutil.copytree(out, ex)
    out = RES + '/desk'
    if not os.path.exists(out + '/desk.json') or json.load(open(out + '/desk.json')).get('generator') == 'tools/assets/map.py': os.makedirs(out, exist_ok=True); write(dict(pieces(dk, dm, out, 64), generator='tools/assets/map.py'), out + '/desk.json') # never overwrites the lobby artist's desk
if __name__ == '__main__': main()
