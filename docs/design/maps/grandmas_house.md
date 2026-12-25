# Grandma's House · `paintedprophunt:grandmas_house` · V3, open

**You are as tall as a teacup, in a huge calm room.** A wet evening, warm lamps, wide wooden floors, one big thing in every room.

## 1. One scale: 1 block = 10 cm
Everything that belongs to Grandma is built ten times too large, no exceptions. Players and blocks that are only blocks (toy bricks, tins, spools) keep their size.
| Thing | Real | Here | | Thing | Real | Here |
|---|---|---|---|---|---|---|
| Egg | 6 cm | 0.6 | | Table top | 70 cm | 7 |
| Teacup | 9 cm high, saucer 19 cm | 0.9, 1.9 | | Armchair seat, back | 40, 110 cm | 4, 11 |
| Book | 3 x 17 x 24 cm | thickness 1 (a thick one), 2 high on the shelf | | Bed | 210 x 140, 60 high | 21 x 14, 6 |
| Teapot | 20 cm | 2 | | Tub | 170 x 80, 60 high | 17 x 8, 6 |
| Curled cat | 50 cm | 5 | | Door | 90 x 200 cm | 9 x 20 |
| Chair seat | 45 cm | 4.5 | | Room | 240 cm high | 24 |
Hider 0.9 = 9 cm, a teacup. Seeker 2.7 = 27 cm, the cat.

## 2. Plan
![plan](grandmas_house_plan.png)
Nine cluttered rooms on two floors become six on one: pantry, dining room, attic, mouse flat, gallery and stairs are gone. Six doorways nine wide and twenty high make two loops, and three lines of sight run through the whole house.

| Room | What do I look at first? | What to become | Beside it, quiet |
|---|---|---|---|
| Living room 46 x 34 | The cat asleep in the red armchair, across an empty floor | twelve toy bricks in one corner, books on the long shelf, the armchair itself | footstool with two balls of yarn, fire, standard lamp |
| Kitchen 46 x 28 | The teapot on the long table | six tins, a crate of potatoes, seven jars and a stack of plates on the counter, table and chairs | counter with sink and window |
| Hall 24 x 36 | The grandfather clock, pendulum swinging. Seekers wait behind its door | three pairs of boots, six parcels by the front door | runner, one portrait |
| Sewing room 24 x 26 | The sewing machine under the window | wool in a low shelf, six spools in a row | table drawers |
| Bathroom 34 x 26 | The tub with the duck | towels on and under a bench, a pile of laundry | bath mat |
| Bedroom 34 x 36 | The bed with the patchwork quilt | six boxes under the bed, six hat boxes, quilt, pillows | wardrobe, bedside lamp |

**Surfaces.** One oak floor in the whole house (bathroom: plain stone), white dado and ceiling, one wall colour per room. Rugs lie flush in the floor. Pattern exists only on the quilt.
**Up.** One idea everywhere: Grandma built low birch steps for the old cat, to the armchair, the table, the sewing table, the bed and the tub.
**Small.** Two mouse holes through walls, dark space under armchair, bed, wardrobe and shelves.
**The cat breathes**, so its mesh cannot have a body; barrier blocks inside keep players from walking through it and from hiding in it.
**Gone.** Striped wallpaper, patchwork floors, ladders, stairs of books and wool, dishes, labels, garlands, dust sheets, train and village, about seventy meshes.

## 3. Built
Generator `tools/assets/map_grandma.py` (shell, light, package), `grandma_rooms.py` (furniture, spawns, views), `grandma_props.py` (28 meshes, one text), `tools/mesh/grandma.py` (19 meshes), `grandma_plan.py`.
Rebuild: `tools/mesh/grandma.py`, then `map_grandma.py`. Time is a wet late afternoon, so windows are bright; hidden light fills complete planes three blocks apart from wall to wall, so no surface shows spots. The lock code treats light blocks as air.
Seekers wait in the clock's case and the hollow behind the chimney; one door, five wide and five high, opens into the hall, from which three rooms lead off. The four main hours of the dial light up.
Renders: `docs/design/maps/grandmas_house/` (plain game light).

## 4. Measured
```
== open paintedprophunt:grandmas_house   against d8c105f
PASS loose props   1.1 per 100 m2 (2.0.0: 13.5 per 100 m2); 70 (2.0.0: 625) props (rule: half of before)
PASS open floor    85% (2.0.0: 33%) of what the walls allow has 2 free blocks on every side (rule: 55); of all floor 61% (2.0.0: 17%), empty rooms would have 72% (2.0.0: 52%)
PASS ceiling       21.2 (2.0.0: 11.8) mean height indoors (rule: 6); 100% (2.0.0: 100%) of the floor is indoors
PASS meshes        28 placed, 19 kinds  (2.0.0: 93, 44) (rule: fewer)
PASS low lamps     0 (2.0.0: 3) lamps, bells, garlands hang lower than 4.5
PASS size          7260 m2, standing floor 5.3 x the test arena (rules: 4104 and 3)
INFO piers         21 (2.0.0: 52) free-standing piers and shelves from floor to ceiling height
INFO kinds         38 (2.0.0: 208) different blocks to be seen in the whole map
PASS rooms         6 of 6 rooms keep their rules
     room                   kind      floor   open  (all) ceiling  loose kinds  sets piers   low  mesh   before: open loose kinds
     kitchen                main       1097    71%    55%    21.6    1.0    14     4    11     0     7     29%  11.8  82
     living                 main       1374    90%    65%    22.5    2.3    14     9     3     0     6     40%  12.6  80
     sewing                 main        622    80%    55%    21.4    0.6     9     3     3     0     2     31%  15.3  64
     hall                   main        829    95%    69%    23.6    0.8    12     1     0     0     5     68%   9.5  57
     bathroom               main        842    83%    49%    22.3    1.4    10     5     1     0     2     10%  13.6  40
     bedroom                main       1410    87%    69%    17.8    0.4    13     4     3     0     6     38%  13.5  55
all rules pass
== fit paintedprophunt:grandmas_house: 28 meshes of 19 kinds, 3 texts, 0 pictures
PASS: nothing overlaps, flickers or floats
PASS footprint     7260 m2 (rule: 4200)
PASS floor         6461 m2 for standing seekers, 5.3 x the test arena (rule: 3); crawling 6857, hiders 6865
PASS spawns        all connected with open doors
PASS hiders only   no place out of seekers' reach
PASS light         darkest floor 7, spots per level 0-4:0 5-7:4 8-11:203 12-15:6658
PASS dead ends     no part of 20 spots or more hangs on a single passage
PASS empty walk    longest 7.9 s with nothing within 3 blocks (a view or a goal should fill more than 14) around 62.5,8,75.5; empty floor 70%
PASS in sight      every hider spot is seen from somewhere legal; 0 spots from fewer than 6 places
PASS quads         8526 in 28 meshes of 19 kinds (rule: 150000), up to 4697 in view at 116.5,14,57.5 (rule: 40000)
PASS blocks        98% of the surface in reach is ordinary blocks (rule: 85)
PASS files         0.5 MB (rule: 6)
all rules pass
```
