#!/usr/bin/env python3
"""Draws the mod's own lettering and writes it as TrueType: hand (text), hand_bold (labels), marker (headings and numbers).

Every letter is a skeleton on Minecraft's 5x7 pixel grid (0,0 = bottom left pixel centre), stroked with a round pen. Stems therefore sit
exactly on whole pixels at every GUI scale. One em is 10 GUI pixels; 1 GUI pixel = 100 font units.
Usage: python3 tools/assets/ui_font.py            needs: shapely, fonttools
"""
import math, os, json
from shapely.geometry import LineString, Point
from shapely.ops import unary_union
from shapely import affinity
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import newTable

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
OUT = os.path.join(ROOT, 'src/main/resources/assets/paintedprophunt/font')

# strokes split by |, points "x,y" or "x,y,cornerRadius" (default 2), trailing z closes the stroke, a lone point is a dot
G = {
'A': '0,0 0,4 2,6.2,1 4,4 4,0|0,2.2 4,2.2', 'B': '0,0,.3 0,6,.3 3.6,6,1.4 3.6,3.2,1.4 0,3.2|3,3.2 4,3.2,1.4 4,0,1.5 0,0,.3', 'C': '4,4.8 4,6 0,6 0,0 4,0 4,1.2',
'D': '0,0,.3 0,6,.3 4,6,2.6 4,0,2.6z', 'E': '4,6 0,6,.5 0,0,.5 4,0|0,3.2 3.2,3.2', 'F': '4,6 0,6,.5 0,0|0,3 3.2,3', 'G': '4,4.8 4,6 0,6 0,0 4,0 4,2.8,.3 2.4,2.8',
'H': '0,0 0,6|4,0 4,6|0,3 4,3', 'I': '0,6 2,6|1,6 1,0|0,0 2,0', 'J': '1.4,6 4,6,.3 4,0 0,0 0,1.4', 'K': '0,0 0,6|4,6 0.2,2.6|1.5,3.7 4,0', 'L': '0,6 0,0,.5 3.6,0',
'M': '0,0 0,6,.3 2.5,2.6,.3 5,6,.3 5,0', 'N': '0,0 0,6,.2 4,0,.2 4,6', 'O': '0,0 0,6 4,6 4,0z', 'P': '0,0 0,6,.3 4,6,1.7 4,2.6,1.7 0,2.6', 'Q': '0,0 0,6 4,6 4,0z|2.4,1.6 4.4,-.6',
'R': '0,0 0,6,.3 4,6,1.7 4,2.8,1.7 0,2.8|2,2.8 4,0', 'S': '4,5 4,6,1.5 0,6,1.7 0,3.2,1.5 4,3.2,1.5 4,0,1.7 0,0,1.5 0,1', 'T': '0,6 4,6|2,6 2,0', 'U': '0,6 0,0 4,0 4,6',
'V': '0,6 2,0,.3 4,6', 'W': '0,6 1.2,0,.3 2.5,4.2,.3 3.8,0,.3 5,6', 'X': '0,6 4,0|4,6 0,0', 'Y': '0,6 2,3,.5 4,6|2,3 2,0', 'Z': '0,6 4,6,.3 0,0,.3 4,0',
'a': '.4,4 4,4,1.8 4,0|4,2.3 0,2.3,1.1 0,0,1.1 4,0,1.4', 'b': '0,6.4 0,0,.3 4,0 4,4 0,4,1.7', 'c': '3.6,3.2 3.6,4,1.4 0,4 0,0 3.6,0,1.4 3.6,.8', 'd': '4,6.4 4,0,.3 0,0 0,4 4,4,1.7',
'e': '0,2.1 4,2.1,.3 4,4 0,4 0,0 3.7,0,1', 'f': '3,6.2 1,6.2,1.5 1,0|0,4 2.8,4', 'g': '4,0 0,0 0,4 4,4,.3 4,-2 .5,-2', 'h': '0,6.4 0,0|0,3 0,4,.8 4,4 4,0', 'i': '0,4 0,0|0,6.2',
'j': '2,4 2,-2,1.6 0,-2|2,6.2', 'k': '0,6.4 0,0|3.4,4 0.2,1.6|1.3,2.4 3.6,0', 'l': '0,6.4 0,0,1.2 1.2,0', 'm': '0,4 0,0|0,3 0,4,.8 2.5,4,1.4 2.5,0|2.5,3 2.5,4,.8 5,4,1.4 5,0', 'n': '0,4 0,0|0,3 0,4,.8 4,4 4,0',
'o': '0,0 0,4 4,4 4,0z', 'p': '0,-2 0,4,.3 4,4 4,0 0,0,1.7', 'q': '4,-2 4,4,.3 0,4 0,0 4,0,1.7', 'r': '0,4 0,0|0,2.6 0,4,1.4 2.8,4', 's': '3.7,4 0,4,1.1 0,2.1,1.1 4,2.1,1.1 4,0,1.1 .1,0',
't': '1,6 1,0,1.4 3,0|0,4 2.8,4', 'u': '0,4 0,0 4,0,1.7 4,4|4,1 4,0', 'v': '0,4 2,0,.3 4,4', 'w': '0,4 1.2,0,.3 2.5,3,.3 3.8,0,.3 5,4', 'x': '0,4 4,0|4,4 0,0', 'y': '0,4 0,0 4,0,.8|4,4 4,-2 .5,-2', 'z': '0,4 4,4,.3 0,0,.3 4,0',
'0': '0,0 0,6 4,6 4,0z|2,2.6 2,3.4', '1': '0,4.8 1.8,6,.3 1.8,0|.2,0 3.4,0', '2': '0,4.8 0,6 4,6 4,3.4,1.4 0,0,.3 4,0', '3': '0,6 4,6,.3 1.8,3.6,.3 4,3.6,1.8 4,0 0,0,1.8 0,1', '4': '3,0 3,6,.3 0,2,.4 4.2,2',
'5': '3.8,6 0.2,6,.3 0,3.5,.3 4,3.8,2 4,0 0,0,1.6 0,.8', '6': '3.6,6 0,6 0,0 4,0 4,3.6,1.8 0,3.6,1.6', '7': '0,6 4,6,.3 1.4,0', '8': '.2,3.3 .2,6,1.4 3.8,6,1.4 3.8,3.3,1.4 0,3.3,1.4 0,0,1.5 4,0,1.5 4,3.3,1.4 .2,3.3,1.4z', '9': '.4,0 4,0 4,6 0,6 0,2.4,1.8 4,2.4,1.6',
'.': '0,0', ',': '.6,.2 0,-1.4', ':': '0,3.6|0,.4', ';': '.6,3.6|.6,.2 0,-1.4', '!': '0,6.2 0,2.2|0,0', '?': '0,5 0,6 3.8,6 3.8,3.2,1.6 1.9,3.2,1.2 1.9,1.9|1.9,0', "'": '0,6.4 0,4.8', '"': '0,6.4 0,4.8|2,6.4 2,4.8',
'(': '1.6,7 0,5.4,3 0,.6,3 1.6,-1', ')': '0,7 1.6,5.4,3 1.6,.6,3 0,-1', '[': '1.6,7 0,7,.2 0,-1,.2 1.6,-1', ']': '0,7 1.6,7,.2 1.6,-1,.2 0,-1', '{': '2,7 1,7,1 1,3,.8 0,3|0,3 1,3,.8 1,-1,1 2,-1', '}': '0,7 1,7,1 1,3,.8 2,3|2,3 1,3,.8 1,-1,1 0,-1',
'-': '0,2.6 3,2.6', '_': '0,-1 4,-1', '+': '0,2.8 4,2.8|2,.8 2,4.8', '=': '0,3.8 4,3.8|0,1.8 4,1.8', '/': '0,-.6 3.4,6.6', '\\': '0,6.6 3.4,-.6', '|': '0,7 0,-1', '*': '2,6.4 2,3.2|.6,5.6 3.4,4|3.4,5.6 .6,4',
'#': '1.4,0 1.8,6|3.6,0 4,6|0,4 5,4|0,2 5,2', '$': '4,4.9 4,5.4,1.4 0,5.4,1.6 0,3,1.4 4,3,1.4 4,.6,1.6 0,.6,1.4 0,1.1|2,6.6 2,-.6', '%': '0,6 0,4.4 1.6,4.4 1.6,6z|4,0 4,1.6 5.6,1.6 5.6,0z|4.8,6 .8,0', '&': '4.6,0 .6,4.4,1.4 .6,6,1.4 3,6,1.4 3,4.2,1.4 0,2.4,1.4 0,0,1.6 3,0,1.6 4.6,2.6',
'@': '4,1.6 4,3.6,1 2,3.6,1 2,1.6,1 5.6,1.6,1 5.6,5.4,2.4 0,5.4,2.4 0,0,2.4 5,0', '<': '3,5 0,2.8,.3 3,.6', '>': '0,5 3,2.8,.3 0,.6', '^': '0,4.4 1.6,6.4,.3 3.2,4.4', '`': '0,6.6 1,5.4', '~': '0,2.4 0,3.4,1 2,3.4,1 2,2.2,1 4,2.2,1 4,3.2',
'\u00d7': '0,4.4 3.4,1|3.4,4.4 0,1', '\u221e': '3.5,2.8,.6 2.2,4.6,1.8 0,4.6,1.8 0,1,1.8 2.2,1,1.8 3.5,2.8,.6 4.8,4.6,1.8 7,4.6,1.8 7,1,1.8 4.8,1,1.8z', '\u2026': '0,0|2.4,0|4.8,0', '\u2013': '0,2.6 4,2.6', '\u2014': '0,2.6 6.4,2.6', '\u2212': '0,2.8 4,2.8',
'\u2018': '.5,6.6 0,5.2', '\u2019': '.5,6.6 0,5.2', '\u201c': '.5,6.6 0,5.2|2.5,6.6 2,5.2', '\u201d': '.5,6.6 0,5.2|2.5,6.6 2,5.2', '\u00b0': '0,4.6 0,6.4 1.8,6.4 1.8,4.6z', '\u00b7': '0,2.8', '\u2022': '0,2.8', '\u00a1': '0,4 0,0|0,6.2', '\u00bf': '3.8,1 3.8,0 0,0 0,2.8,1.6 1.9,2.8,1.2 1.9,4.1|1.9,6',
'\u00df': '0,0 0,6 3.4,6,1.6 3.4,3.4,1.2 1.6,3.4|2.4,3.4 4,3.4,1.5 4,0,1.7 1.8,0', '\u00e6': '0,4 2.7,4,1.2 2.7,0,1.2 0,0,1.1 0,2.2,1.1 5.6,2.2,.2 5.6,4,1.4 2.7,4,1.4 2.7,0,1.4 5.4,0', '\u00c6': '0,0 0,4 1.8,6,1 6,6|3,6 3,0,.3 6,0|0,2.6 5.6,2.6', '\u0153': '3,0 0,0 0,4 3,4,1.4 3,0,1.4 5.8,0|3,2.2 6,2.2,.2 6,4,1.4 3,4,1.4',
}
ACC = {'\u0300': ('0,1.6 1.2,.4', 1.2), '\u0301': ('0,.4 1.2,1.6', 1.2), '\u0302': ('0,.4 1.4,1.7,.2 2.8,.4', 2.8), '\u0303': ('0,.6 0,1.5,.8 1.5,1.5,.6 1.5,.7,.6 3,.7,.8 3,1.5', 3), '\u0308': ('0,1|2.2,1', 2.2), '\u030a': ('0,.3 0,1.7 1.5,1.7 1.5,.3z', 1.5), '\u030c': ('0,1.7 1.4,.4,.2 2.8,1.7', 2.8)}

import unicodedata

def corner(pts, closed):
    """polyline with rounded corners as dense points"""
    n = len(pts); out = []
    for i, (x, y, r) in enumerate(pts):
        if not closed and i in (0, n - 1): out.append((x, y)); continue
        ax, ay, ar = pts[i - 1]; bx, by, br = pts[(i + 1) % n]
        da, db = math.hypot(ax - x, ay - y), math.hypot(bx - x, by - y)
        enda, endb = (not closed and i - 1 == 0), (not closed and i + 1 == n - 1)
        # a corner may use the part of a side its neighbour leaves
        la = da if enda else da * r / max(r + ar, 1e-6) if r + ar > da else r
        lb = db if endb else db * r / max(r + br, 1e-6) if r + br > db else r
        d = min(r, la, lb)
        if d < .05: out.append((x, y)); continue
        px, py = x + (ax - x) / da * d, y + (ay - y) / da * d; qx, qy = x + (bx - x) / db * d, y + (by - y) / db * d
        k = .45                                             # close to a circle, a touch squarer
        for j in range(13):
            t = j / 12; c1 = (px + (x - px) * (1 - k), py + (y - py) * (1 - k)); c2 = (qx + (x - qx) * (1 - k), qy + (y - qy) * (1 - k))
            f = ((1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3)
            out.append((f[0] * px + f[1] * c1[0] + f[2] * c2[0] + f[3] * qx, f[0] * py + f[1] * c1[1] + f[2] * c2[1] + f[3] * qy))
    if closed: out.append(out[0])
    return out

def shape(spec, pen, dx=0, dy=0, sx=1, sy=1):
    parts = []
    for s in spec.split('|'):
        closed = s.endswith('z'); s = s.rstrip('z')
        p = [tuple(float(v) for v in q.split(',')) for q in s.split()]
        p = [(x * sx + dx, y * sy + dy, (r[0] if r else 2) * min(sx, sy)) for x, y, *r in p]
        parts.append(Point(p[0][:2]).buffer(pen * .62, 12) if len(p) == 1 else LineString(corner(p, closed)).buffer(pen / 2, 10))
    return unary_union(parts)

def build(name, family, pen, grid=1.0, bounce=0.0, gap=1.0, unit=100):
    """grid: size of a skeleton pixel in GUI pixels."""
    glyphs, widths, cmap = {'.notdef': TTGlyphPen(None).glyph()}, {'.notdef': 500}, {}
    # a stem centre lies half a pen inside, so its left edge is on the pixel line
    off = max(pen, round(pen)) / 2 if grid > 1 else .5
    def put(ch, geo, w):
        n = 'uni%04X' % ord(ch); pen_ = TTGlyphPen(None)
        if geo is not None:
            geo = geo.simplify(.012)
            for poly in getattr(geo, 'geoms', [geo]):
                for ring, cw in [(poly.exterior, True)] + [(r, False) for r in poly.interiors]:
                    c = list(ring.coords)[:-1]
                    if ring.is_ccw == cw: c.reverse()
                    pen_.moveTo((round(c[0][0] * unit), round(c[0][1] * unit)))
                    for q in c[1:]: pen_.lineTo((round(q[0] * unit), round(q[1] * unit)))
                    pen_.closePath()
        glyphs[n] = pen_.glyph(); widths[n] = round(w * unit); cmap[ord(ch)] = n
    def width(spec): return max(float(q.split(',')[0]) for s in spec.split('|') for q in s.rstrip('z').split())
    def one(ch, spec, extra=None):
        w = width(spec); full = math.ceil(w * grid + 2 * off - 1e-6)
        geo = shape(spec, pen, off, off, grid, grid)
        if extra: geo = geo.union(extra)
        if bounce and ch.isalpha():
            h = (ord(ch) * 7919) % 13 / 6 - 1
            geo = affinity.rotate(geo, h * bounce * 2.6, origin=(full / 2, 3 * grid)); geo = affinity.translate(geo, 0, ((ord(ch) * 31) % 7 / 3 - 1) * bounce * .45)
        put(ch, geo, full + gap)
    for ch, spec in G.items(): one(ch, spec)
    for cp in range(0xc0, 0x17f):
        ch = chr(cp); d = unicodedata.normalize('NFD', ch)
        if len(d) != 2 or d[0] not in G: continue
        base = G[d[0]]; w = width(base)
        if d[1] == '\u0327':
            one(ch, base, shape('.6,0 .6,-1.6,.6 -.4,-1.6', pen, off + w / 2 * grid - .3, off, grid, grid)); continue
        if d[1] not in ACC: continue
        spec, aw = ACC[d[1]]
        if d[0] in 'ij': base = base.split('|')[0]
        top = 7.2 if d[0].isupper() else 5.2
        one(ch, base, shape(spec, pen * .9, off + (w - aw) / 2 * grid, off + top * grid, grid, grid))
    put(' ', None, round(3 * grid) + gap); put('\u00a0', None, round(3 * grid) + gap)
    fb = FontBuilder(1000, isTTF=True)
    fb.setupGlyphOrder(list(glyphs)); fb.setupCharacterMap(cmap); fb.setupGlyf(glyphs)
    glyf = fb.font['glyf']
    fb.setupHorizontalMetrics({n: (widths[n], getattr(glyf[n], 'xMin', 0) or 0) for n in glyphs})
    fb.setupHorizontalHeader(ascent=900, descent=-300)
    fb.setupNameTable({'familyName': family, 'styleName': 'Regular', 'fullName': family, 'uniqueFontIdentifier': family, 'version': 'Version 1.0', 'psName': family.replace(' ', ''), 'copyright': 'Drawn by tools/assets/ui_font.py of Painted Prop Hunt'})
    fb.setupOS2(sTypoAscender=900, sTypoDescender=-300, usWinAscent=1100, usWinDescent=400); fb.setupPost()
    # A control program of its own keeps FreeType's autohinter away; the letters are already on the pixel grid.
    prep = newTable('prep'); from fontTools.ttLib.tables.ttProgram import Program
    prep.program = Program(); prep.program.fromBytecode(bytes([0xb8, 1, 0xff, 0x85, 0xb0, 4, 0x8d, 0xb0, 0, 0x21, 0xb0, 0, 0x21])); fb.font['prep'] = prep
    fb.font['maxp'].maxStackElements = 8
    fb.font['head'].modified = fb.font['head'].created = 3800000000
    fb.font.recalcTimestamp = False
    fb.save(os.path.join(OUT, name + '.ttf'))

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    build('hand', 'Prop Hand', 1.0)
    build('hand_bold', 'Prop Hand Bold', 1.5)
    build('marker', 'Prop Marker', 2.7, grid=1.9, bounce=1, gap=1.0)
    # One definition per GUI scale: glyphs are rasterised at the size they are shown, so no scale is ever resampled.
    for face, shift in (('hand', 0), ('hand_bold', 0), ('marker', 0)):
        for s in range(1, 11):
            json.dump({'providers': [{'type': 'ttf', 'file': 'paintedprophunt:%s.ttf' % face, 'size': 10, 'oversample': s, 'shift': [0, shift]}, {'type': 'reference', 'id': 'minecraft:include/space'}, {'type': 'reference', 'id': 'minecraft:include/default', 'filter': {'uniform': False}}, {'type': 'reference', 'id': 'minecraft:include/unifont'}]},
                      open(os.path.join(OUT, '%s_%d.json' % (face, s)), 'w'))
