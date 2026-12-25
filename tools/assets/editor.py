#!/usr/bin/env python3
"""Generates src/main/java/com/paintedprophunt/editor/Swatches.java: 32 ramps of 8 colours, dark to light.
The first 16 ramps are exact texel colours of vanilla textures (foliage with its plains tint), chosen for even steps in OKLab; the rest are hues evenly
spaced in OKLCH. Usage: python3 -I tools/assets/editor.py [preview.png]   Reads /home/claude/mcdev/mc-dev.jar (or MC_JAR)."""
import io, math, os, sys, zipfile
from collections import Counter
from PIL import Image, ImageDraw
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
JAR = zipfile.ZipFile(os.environ.get('MC_JAR', '/home/claude/mcdev/mc-dev.jar'))
GRASS, FOLIAGE, SPRUCE, BIRCH = 0x91BD59, 0x77AB2F, 0x619961, 0x80A755
MATERIALS = [
    ('Birch', 'birch_planks birch_log birch_log_top stripped_birch_log stripped_birch_log_top birch_trapdoor birch_door_bottom'),
    ('Oak', 'oak_planks oak_log oak_log_top stripped_oak_log stripped_oak_log_top bookshelf crafting_table_side composter_side oak_trapdoor'),
    ('Spruce', 'spruce_planks spruce_log spruce_log_top stripped_spruce_log barrel_side barrel_top spruce_trapdoor spruce_door_bottom'),
    ('Dark oak', 'dark_oak_planks dark_oak_log dark_oak_log_top stripped_dark_oak_log dark_oak_trapdoor dark_oak_door_bottom'),
    ('Acacia', 'acacia_planks acacia_log_top stripped_acacia_log stripped_acacia_log_top acacia_trapdoor acacia_door_bottom'),
    ('Mangrove', 'mangrove_planks mangrove_log_top stripped_mangrove_log mangrove_trapdoor mangrove_door_bottom'),
    ('Cherry', 'cherry_planks cherry_log_top cherry_log stripped_cherry_log cherry_door_bottom'),
    ('Stone', 'stone cobblestone stone_bricks smooth_stone andesite furnace_side furnace_front furnace_top gravel'),
    ('Deepslate', 'deepslate deepslate_top cobbled_deepslate deepslate_bricks deepslate_tiles polished_deepslate blackstone basalt_side coal_block'),
    ('Sandstone', 'sand sandstone sandstone_top cut_sandstone sandstone_bottom chiseled_sandstone birch_planks'),
    ('Iron and quartz', 'iron_block quartz_block_side quartz_pillar calcite polished_diorite diorite iron_trapdoor iron_door_bottom anvil anvil_top'),
    ('Copper', 'copper_block cut_copper raw_copper_block copper_bulb chiseled_copper copper_grate copper_trapdoor'),
    ('Gold', 'gold_block raw_gold_block hay_block_side honeycomb_block honey_block_top bell_side'),
    ('Bricks and terracotta', 'bricks terracotta red_terracotta orange_terracotta granite polished_granite brown_terracotta flower_pot'),
    ('Earth', 'dirt coarse_dirt podzol_top rooted_dirt packed_mud mud farmland brown_mushroom_block soul_sand'),
    ('Leaves', ('grass_block_top', GRASS, 'oak_leaves', FOLIAGE, 'spruce_leaves', SPRUCE, 'birch_leaves', BIRCH, 'moss_block', 0xFFFFFF, 'vine', FOLIAGE, 'fern', GRASS)),
]
HUES = [('Red', 24), ('Vermilion', 41), ('Orange', 58), ('Amber', 77), ('Yellow', 101), ('Lime', 124), ('Green', 145), ('Emerald', 162), ('Teal', 184), ('Cyan', 214), ('Azure', 244), ('Blue', 264), ('Violet', 293), ('Magenta', 327), ('Pink', 1)]

lin = lambda c: c / 12.92 if c <= .04045 else ((c + .055) / 1.055) ** 2.4
gam = lambda c: 12.92 * c if c <= .0031308 else 1.055 * c ** (1 / 2.4) - .055
def lab(rgb):
    r, g, b = (lin((rgb >> s & 255) / 255) for s in (16, 8, 0)); q = lambda v: math.copysign(abs(v) ** (1 / 3), v)
    l, m, s = q(.4122214708 * r + .5363325363 * g + .0514459929 * b), q(.2119034982 * r + .6806995451 * g + .1073969566 * b), q(.0883024619 * r + .2817188376 * g + .6299787005 * b)
    return .2104542553 * l + .7936177850 * m - .0040720468 * s, 1.9779984951 * l - 2.4285922050 * m + .4505937099 * s, .0259040371 * l + .7827717662 * m - .8086757660 * s
def raw(L, C, h):
    a, b = C * math.cos(math.radians(h)), C * math.sin(math.radians(h))
    l, m, s = (L + .3963377774 * a + .2158037573 * b) ** 3, (L - .1055613458 * a - .0638541728 * b) ** 3, (L - .0894841775 * a - 1.2914855480 * b) ** 3
    return 4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.7076147010 * s
def rgb(L, C, h):
    """Nearest colour of this lightness and hue that a screen can show, with at most chroma C."""
    lo, hi = 0, C
    fits = lambda c: all(-1e-4 <= v <= 1.0001 for v in raw(L, c, h))
    if not fits(C):
        for _ in range(30): mid = (lo + hi) / 2; lo, hi = (mid, hi) if fits(mid) else (lo, mid)
        C = lo
    return sum(round(gam(min(1, max(0, v))) * 255) << s for v, s in zip(raw(L, C, h), (16, 8, 0)))
dist = lambda a, b: math.dist(lab(a), lab(b))

def texels(spec):
    out = Counter(); names = [(n, 0xFFFFFF) for n in spec.split()] if isinstance(spec, str) else list(zip(spec[::2], spec[1::2]))
    for i, (n, tint) in enumerate(names):
        im = Image.open(io.BytesIO(JAR.read('assets/minecraft/textures/block/%s.png' % n))).convert('RGBA'); weight = 3 if i == 0 else 1
        px = im.crop((0, 0, 16, 16)).tobytes()
        for r, g, b, a in zip(px[::4], px[1::4], px[2::4], px[3::4]):
            if a > 200: out[(r * (tint >> 16) // 255) << 16 | (g * (tint >> 8 & 255) // 255) << 8 | b * (tint & 255) // 255] += weight
    return out

def material(spec, used):
    """Eight real texel colours: even lightness steps, common colours preferred, close to the material's own hue at that lightness."""
    c = {k: n for k, n in texels(spec).items() if n >= 3 and all(dist(k, u) > .008 for u in used)}
    total = sum(c.values()); order = sorted(c, key=lambda k: lab(k)[0]); acc, lo, hi = 0, None, None
    for k in order:
        acc += c[k]
        if lo is None and acc > total * .015: lo = lab(k)[0]
        if hi is None and acc >= total * .99: hi = lab(k)[0]
    # hue line: weighted mean of a and b, as the outliers (a label on a barrel) should lose
    a0, b0 = (sum(lab(k)[i] * n for k, n in c.items()) / total for i in (1, 2)); pick = []
    for i in range(8):
        want = lo + (hi - lo) * i / 7
        free = [k for k in order if k not in pick and all(dist(k, p) > .014 for p in pick) and (not pick or lab(k)[0] > lab(pick[-1])[0] + .004)]
        pick.append(min(free, key=lambda k: abs(lab(k)[0] - want) * 3 + math.hypot(lab(k)[1] - a0, lab(k)[2] - b0) * 2 - .012 * math.log(c[k])))
    return pick

def main():
    colours = [('Grey', [0 if i == 0 else round(255 * gam(l ** 3)) * 0x10101 for i, l in enumerate((0, .22, .33, .45, .58, .72, .86, 1))])]
    for name, h in HUES: colours.append((name, [rgb(.27 + .68 * i / 7, C, h) for i, C in enumerate((.10, .145, .19, .225, .235, .19, .125, .065))]))
    ramps, used = [], [c for _, r in colours for c in r]
    for name, spec in MATERIALS: r = material(spec, used); ramps.append((name, r)); used += r
    ramps += colours
    flat = [c for _, r in ramps for c in r]
    assert len(flat) == 256 and len(set(flat)) == 256, len(set(flat))
    near = min((dist(a, b), a, b) for i, a in enumerate(flat) for b in flat[:i]); print('closest pair %.4f #%06x #%06x' % near)
    for n, r in ramps: print('%-22s' % n, ' '.join('%06x' % c for c in r))
    rows = ',\n'.join('        ' + ', '.join('0x%06X' % c for c in r) for _, r in ramps)
    open(os.path.join(ROOT, 'src/main/java/com/paintedprophunt/editor/Swatches.java'), 'w').write('''package com.paintedprophunt.editor;

/**
 * Generated by tools/assets/editor.py. 32 ramps of 8 colours, dark to light, 0xRRGGBB, all different. The first 16 ramps are exact texel
 * colours measured from vanilla textures, so painted planks can match real ones; then greys and 15 hues with even steps in OKLab.
 */
public final class Swatches {
    private Swatches() {}
    public static final int RAMPS = 32, STEPS = 8, MATERIALS = 16;
    public static final int[] RGB = {
%s
    };
    /** Language keys are editor.paintedprophunt.ramp.NAME. */
    public static final String[] NAMES = {%s};
    public static int of(int ramp, int step) { return RGB[ramp * STEPS + step]; }
    /** Index of a colour, or -1 when it is not on the palette. */
    public static int index(int rgb) { for (int i = 0; i < RGB.length; i++) if (RGB[i] == rgb) return i; return -1; }
}
''' % (rows, ', '.join('"%s"' % n.lower().replace(' ', '_') for n, _ in ramps)))
    if len(sys.argv) > 1:
        s = 40; im = Image.new('RGB', (s * 16 + 12 + 300, s * 16), '#FBEBC8'); d = ImageDraw.Draw(im)
        for i, (n, r) in enumerate(ramps):
            x0, y = (i // 16) * (s * 8 + 12), (i % 16) * s; d.text((s * 16 + 20 + (i // 16) * 150, y + 14), n, fill='#35293F')
            for k, c in enumerate(r): d.rectangle((x0 + k * s, y, x0 + k * s + s - 2, y + s - 2), fill='#%06x' % c)
        im.save(sys.argv[1])

if __name__ == '__main__': main()
