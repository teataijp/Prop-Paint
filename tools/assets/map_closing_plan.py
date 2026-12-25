#!/usr/bin/env python3
"""Draws the floor plans of Closing Time from the room table: map_closing_plan.py OUTDIR"""
import sys
from PIL import Image, ImageDraw, ImageFont
F = lambda s: ImageFont.load_default(size=s)
K, PAD = 11, 40
G = [('FOOD HALL', 4, 11, 24, 59, '#e9f2c4'), ('BAKERY', 4, 4, 13, 10, '#f4d9a8'), ('FISH', 15, 4, 24, 10, '#c2e2ee'), ('RUGS & CLOTH', 26, 4, 47, 21, '#f1c9b8'), ('KITCHENS', 49, 4, 62, 21, '#e0b9a0'), ('WORDS', 26, 22, 37, 41, '#d9c39c'), ('ATRIUM', 38, 22, 57, 41, '#fff6dc'), ('LUGGAGE', 58, 22, 69, 41, '#e7cf9f'),
     ('BEAUTY', 26, 42, 69, 56, '#f7cfe0'), ('SHOP WINDOWS', 26, 57, 69, 59, '#a9c4e8'), ('BACK STAIRS', 64, 4, 69, 14, '#cfcfcf'), ('STOCK ROOM', 71, 4, 87, 25, '#dcd5c5'), ('SECURITY', 71, 27, 81, 36, '#f4a7a0'), ('STAFF', 83, 26, 87, 37, '#c9c9c9'), ('LOADING BAY', 71, 38, 87, 59, '#d5d0c4')]
O = [('CAR PARK (open)', 4, 4, 24, 59, '#b9bccb'), ('TOYS', 26, 4, 62, 21, '#ffe08a'), ('LAMPS', 26, 22, 37, 41, '#ffe9b0'), ('void', 38, 22, 57, 41, '#ffffff'), ('FASHION', 58, 22, 69, 41, '#f3b4b4'), ('LIVING, six show flats', 26, 42, 69, 59, '#c9dfd8'), ('BACK STAIRS', 64, 4, 69, 14, '#cfcfcf')]
T = [('GARDEN', 26, 4, 62, 21, '#bfe0a8'), ('CAFE', 26, 22, 37, 41, '#f6e3c8'), ('void', 38, 22, 57, 41, '#ffffff'), ('BATHS', 58, 22, 69, 41, '#c4ebe6'), ('SCREENS', 26, 42, 69, 59, '#b8c1da'), ('BACK STAIRS', 64, 4, 69, 14, '#cfcfcf')]
import math
def arc(d, q, c, lab):
    X = lambda x, z: (PAD + (x - 3) * K, PAD + (z - 3) * K); a = [q * 90 + i * 6 for i in range(16)]
    pts = [X(48 + 8 * math.cos(math.radians(t)), 32 + 8 * math.sin(math.radians(t))) for t in a]; d.line(pts, fill=c, width=26); m = pts[8]; d.text(m, lab, fill='white', font=F(11), anchor='mm')
def draw(rooms, out, title, arcs, arrows, note):
    im = Image.new('RGB', (PAD * 2 + 86 * K, PAD * 2 + 58 * K + 26), '#fbf7ec'); d = ImageDraw.Draw(im); X = lambda x, z: (PAD + (x - 3) * K, PAD + (z - 3) * K)
    d.text((PAD, 10), title, fill='#2b2440', font=F(20))
    for n, x0, z0, x1, z1, c in rooms:
        d.rectangle([X(x0, z0), X(x1 + 1, z1 + 1)], fill=c, outline='#2b2440', width=2); a, b = X((x0 + x1 + 1) / 2, (z0 + z1 + 1) / 2); s = 15 if x1 - x0 > 12 else 11; d.text((a, b), n, fill='#2b2440', font=F(s), anchor='mm')
    for q, c, l in arcs: arc(d, q, c, l)
    if 'ground' in out: x, y = X(48, 32); d.ellipse([x - 34, y - 34, x + 34, y + 34], fill='#f5b72e', outline='#2b2440', width=2); d.text((x, y), 'GERALD', fill='#2b2440', font=F(11), anchor='mm')
    for pts, c, w in arrows:
        p = [X(*q) for q in pts]; d.line(p, fill=c, width=w, joint='curve')
        for (ax, ay), (bx, by) in ((p[-2], p[-1]),): t = math.atan2(by - ay, bx - ax); d.polygon([(bx, by), (bx - 10 * math.cos(t - .5), by - 10 * math.sin(t - .5)), (bx - 10 * math.cos(t + .5), by - 10 * math.sin(t + .5))], fill=c)
    d.text((PAD, im.height - 34), note, fill='#2b2440', font=F(13)); im.save(out)
R, B, V = '#d2362f', '#2a7f86', '#8a5bb5'
def main(o):
    draw(G, o + '/plan_ground.png', 'Closing Time: ground, feet 5', [(0, B, 'UP'), (2, B, 'UP')], [([(76, 32), (64, 32), (59, 32)], R, 4), ([(76, 30), (76, 20)], R, 4), ([(42, 44), (34, 46), (24, 46), (14, 40), (14, 14), (24, 14), (36, 12), (54, 12), (63, 18), (74, 18), (85, 22), (85, 42), (72, 48), (52, 48)], B, 2), ([(80, 12), (80, 24), (64, 24), (36, 24), (22, 26)], V, 2), ([(6, 16), (6, 5)], B, 3)], 'red: release   teal: outer loop and stairs   violet: service tunnel (crawl)   thick: escalators')
    draw(O, o + '/plan_first.png', 'Closing Time: first floor, feet 12', [(3, B, 'UP'), (1, B, 'UP')], [([(60, 40), (60, 24), (36, 24), (36, 40), (60, 40)], B, 2), ([(34, 30), (24, 30), (12, 30), (12, 10), (24, 14), (30, 14)], B, 2), ([(27, 5), (60, 5)], V, 2), ([(28, 46), (28, 57)], B, 3)], 'violet: air duct behind the toys   teal: gallery loop, roof loop, stairs up behind LIVING')
    draw(T, o + '/plan_second.png', 'Closing Time: second floor, feet 19', [], [([(60, 40), (60, 24), (36, 24), (36, 40), (60, 40)], B, 2)], 'greenhouse roof over GARDEN and the atrium')
main(sys.argv[1])
