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
| Living room 46 x 34 | The cat asleep in the red armchair, across an empty floor | twelve toy bricks in one corner, books on the long shelf, the armchair itself | fire, standard lamp |
| Kitchen 46 x 28 | The teapot on the long table | six tins, jars on the counter, table and chairs | counter with sink and window |
| Hall 24 x 36 | The grandfather clock, pendulum swinging. Seekers wait behind its door | six parcels by the front door | runner, one portrait |
| Sewing room 24 x 26 | The sewing machine under the window | wool in a low shelf, three spools on the table | a ball of yarn |
| Bathroom 34 x 26 | The tub with the duck | folded towels on a bench, soap dishes | bath mat |
| Bedroom 34 x 36 | The bed with the patchwork quilt | shoe boxes under the bed, quilt, pillows | wardrobe, bedside lamp |

**Surfaces.** One oak floor in the whole house (bathroom: plain stone), white dado and ceiling, one wall colour per room. Rugs lie flush in the floor. Pattern exists only on the quilt.
**Up.** One idea everywhere: Grandma built low birch steps for the old cat, to the armchair, the table, the sewing table, the bed and the tub.
**Small.** Two mouse holes through walls, dark space under armchair, bed, wardrobe and shelves.
**Gone.** Striped wallpaper, patchwork floors, ladders, stairs of books and wool, dishes, labels, garlands, dust sheets, train and village, about seventy meshes.

## 3. Built
Generator `tools/assets/map_grandma.py` (shell, light, package), `grandma_rooms.py` (furniture, spawns, views), `grandma_props.py` (24 meshes, one text), `tools/mesh/grandma.py` (16 meshes), `grandma_plan.py`.
Rebuild: `tools/mesh/grandma.py`, then `map_grandma.py`. Time is a wet late afternoon, so windows are bright; hidden lights stand one block off every surface, where nothing locks.
Seekers wait in the clock's case and the hollow behind the chimney; one door, five wide and five high, opens into the hall, from which three rooms lead off. The four main hours of the dial light up.
Renders: `docs/design/maps/grandmas_house/` (plain game light).

## 4. Measured
```
== open paintedprophunt:grandmas_house   against d8c105f
PASS loose props   0.7 per 100 m2 (2.0.0: 13.7 per 100 m2); 47 (2.0.0: 631) props (rule: half of before)
PASS open floor    86% (2.0.0: 33%) of what the walls allow has 2 free blocks on every side (rule: 55); of all floor 62% (2.0.0: 17%), empty rooms would have 72% (2.0.0: 52%)
PASS ceiling       21.2 (2.0.0: 11.8) mean height indoors (rule: 6); 100% (2.0.0: 100%) of the floor is indoors
PASS meshes        24 placed, 16 kinds  (2.0.0: 93, 44) (rule: fewer)
PASS low lamps     0 (2.0.0: 3) lamps, bells, garlands hang lower than 4.5
PASS size          7260 m2, standing floor 5.3 x the test arena (rules: 4104 and 3)
INFO piers         20 (2.0.0: 52) free-standing piers and shelves from floor to ceiling height
INFO kinds         39 (2.0.0: 208) different blocks to be seen in the whole map
PASS rooms         6 of 6 rooms keep their rules
     room                   kind      floor   open  (all) ceiling  loose kinds  sets piers   low  mesh   before: open loose kinds
     kitchen                main       1118    72%    54%    21.5    0.9    14     2    11     0     6     29%  11.8  82
     living                 main       1406    94%    68%    22.6    1.1    14     7     2     0     3     40%  12.7  80
     sewing                 main        623    77%    53%    21.4    0.8    10     2     3     0     3     31%  15.3  64
     hall                   main        853    99%    74%    23.6    0.1    13     1     0     0     5     68%   9.5  57
     bathroom               main        842    83%    49%    22.3    1.2    10     3     1     0     2     10%  13.6  40
     bedroom                main       1410    87%    69%    17.8    0.4    13     4     3     0     5     38%  13.6  55
all rules pass
== fit paintedprophunt:grandmas_house: 24 meshes of 16 kinds, 3 texts, 0 pictures
PASS: nothing overlaps, flickers or floats
PASS footprint     7260 m2 (rule: 4200)
PASS floor         6527 m2 for standing seekers, 5.3 x the test arena (rule: 3); crawling 6918, hiders 6926
PASS spawns        all connected with open doors
PASS hiders only   no place out of seekers' reach
PASS light         darkest floor 5, spots per level 0-4:0 5-7:72 8-11:1448 12-15:5406
PASS dead ends     no part of 20 spots or more hangs on a single passage
PASS empty walk    longest 8.8 s with nothing within 3 blocks (a view or a goal should fill more than 14) around 42.5,8,63.5; empty floor 73%
PASS in sight      every hider spot is seen from somewhere legal; 0 spots from fewer than 6 places
PASS quads         7655 in 24 meshes of 16 kinds (rule: 150000), up to 3503 in view at 117.5,15,62.5 (rule: 40000)
PASS blocks        98% of the surface in reach is ordinary blocks (rule: 85)
PASS files         0.4 MB (rule: 6)
all rules pass
```
