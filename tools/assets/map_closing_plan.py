#!/usr/bin/env python3
"""Draws the floor plans of Closing Time from the room table: map_closing_plan.py OUTDIR"""
import math, sys
from PIL import Image, ImageDraw, ImageFont
F = lambda s: ImageFont.load_default(size=s)
K, PAD = 11, 40
G = [('FOOD HALL', 4, 4, 27, 59, '#f3e2a4'), ('CLOTH', 29, 4, 66, 18, '#ecd9c0'), ('PERFUME', 29, 45, 66, 59, '#f7cfe0'), ('', 29, 19, 66, 44, '#fbf6e6'), ('STOCK', 68, 4, 87, 25, '#d9cfc2'), ('SECURITY', 68, 26, 81, 37, '#f0a9a2'), ('', 82, 26, 87, 37, '#d9cfc2'), ('LOADING BAY', 68, 38, 87, 59, '#d9cfc2')]
O = [('CAR PARK (open sky)', 4, 4, 27, 59, '#b9bccb'), ('TOYS', 29, 4, 66, 18, '#bfe0f2'), ('FASHION', 29, 45, 66, 59, '#f3bdb6'), ('GALLERY', 29, 19, 34, 44, '#f3ead2'), ('GALLERY', 61, 19, 66, 44, '#f3ead2'), ('void', 35, 19, 60, 44, '#ffffff'), ('GARDEN under glass', 68, 4, 87, 30, '#c4e2ac'), ('LIVING', 68, 32, 87, 59, '#d6dcc2')]
# what stands free in the rooms: x0, z0, x1, z1 in blocks
GI = [(13, 26, 17, 30), (14, 35, 15, 39), (10, 50, 11, 53), (18, 50, 19, 53), (13, 7, 21, 7), (41, 52, 54, 52), (72, 13, 74, 15), (78, 46, 82, 58), (29, 21, 31, 23), (29, 40, 31, 42), (64, 21, 66, 23), (64, 40, 66, 42), (29, 15, 31, 17), (64, 15, 66, 17)]
OI = [(45, 4, 50, 9), (29, 4, 33, 7), (61, 4, 66, 5), (38, 46, 44, 46), (51, 46, 57, 46), (75, 16, 78, 19), (85, 34, 87, 40), (85, 43, 87, 49), (85, 52, 87, 58), (16, 10, 17, 18), (16, 46, 17, 54), (25, 30, 26, 33)]
def main(out):
    for rooms, isl, name, title, runs in ((G, GI, 'ground', 'ground, feet 5', [([(72, 33.5), (62, 33.5)], 'r'), ([(76, 28), (76, 20)], 'r'), ([(31, 32), (31, 21), (64, 21), (64, 43), (31, 43), (31, 32)], 'b'), ([(28, 10), (21, 14), (20, 46), (32, 47)], 'b'), ([(66, 10), (84, 10), (84, 40), (72, 48), (62, 47)], 'b'), ([(73, 22), (24, 22)], 'v')]),
                                          (O, OI, 'first', 'first floor, feet 14', [([(32, 32), (32, 16), (63, 16), (63, 47), (32, 47), (32, 32)], 'b'), ([(32, 24), (18, 24), (18, 40), (32, 40)], 'b'), ([(63, 24), (74, 24), (74, 45), (63, 40)], 'b')])):
        im = Image.new('RGB', (PAD * 2 + 86 * K, PAD * 2 + 58 * K + 24), '#fbf7ec'); d = ImageDraw.Draw(im); X = lambda x, z: (PAD + (x - 3) * K, PAD + (z - 3) * K); col = dict(r='#d2362f', b='#2a7f86', v='#8a5bb5')
        d.text((PAD, 10), 'Closing Time: ' + title, fill='#2b2440', font=F(20))
        for n, x0, z0, x1, z1, c in rooms: d.rectangle([X(x0, z0), X(x1 + 1, z1 + 1)], fill=c, outline='#2b2440', width=2)
        for x0, z0, x1, z1 in isl: d.rectangle([X(x0, z0), X(x1 + 1, z1 + 1)], fill='#8c7a66')
        for s in (-90, 90):
            p = [X(48 + 8.9 * math.cos(math.radians(a + s)), 32 + 8.9 * math.sin(math.radians(a + s))) for a in range(4, 86, 4)]; d.line(p, fill=col['b'], width=32); d.text(p[10], 'UP', fill='white', font=F(12), anchor='mm')
        a, b = X(48, 32); d.ellipse([a - 32, b - 32, a + 32, b + 32], fill='#f5b72e', outline='#2b2440', width=2); d.text((a, b), 'GERALD', fill='#2b2440', font=F(11), anchor='mm')
        for p, c in runs:
            p = [X(*q) for q in p]; d.line(p, fill=col[c], width=4 if c == 'r' else 2); (ax, ay), (bx, by) = p[-2:]; t = math.atan2(by - ay, bx - ax); d.polygon([(bx, by)] + [(bx - 10 * math.cos(t + k), by - 10 * math.sin(t + k)) for k in (-.5, .5)], fill=col[c])
        for n, x0, z0, x1, z1, c in rooms: d.text(X((x0 + x1 + 1) / 2, z0 + 1.4 if n not in ('GALLERY', 'void', 'SECURITY') else (z0 + z1) / 2 - 3), n, fill='#2b2440', font=F(10 if n == 'GALLERY' else 15), anchor='mm')
        d.text((PAD, im.height - 32), 'red: release   teal: loops, escalators   violet: service tunnel   brown: everything that stands free in a room', fill='#2b2440', font=F(13)); im.save('%s/plan_%s.png' % (out, name))
main(sys.argv[1])
