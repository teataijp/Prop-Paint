# Detention, version 3: open rooms

Replaces the version 2 building. Brief: `docs/design/Maps-V3-Open.md`. One floor, ten large rooms round a lawn, a hall you can breathe in. Cellar, attic, terrace, upper floor and all half-walls are gone.

## Plan (x east, z south, feet level 9 indoors, 8 outdoors)
```
x 4        24 31                              64 71        91
z 4 +--------+--+------------------------------+--+--------+
    | GEO-   |  | THEATRE  (10 high)   | stage |  | POOL   |   one floor everywhere
    | GRAPHY |  |                              |  | glass  |   corridors 5 wide, 6 high,
 18 +--------+  +------------------------------+  | roof   |   glass towards the lawn
    | DETEN- |     corridor                        +--------+
    | TION   |  +------------------------------+  | LIBRARY|
    |        |  | LAWN                         |  | 10 high|
 34 +--------+  |   great maple, slide         |  |        |
    | GYM    |  |                              |  |        |
 46 | 11 high|  +--------- glass --------------+  +--------+
    |        |      corridor| HALL    |corridor    | ART    |
 53 |        +--+-----------+ 12 high +------------+        |
    |        | CANTEEN      | dino    | HEADMASTER |        |
 67 +--------+--------------+--door---+------------+--------+
      front yard: lawn, path, bus        z 68..79
```

## Rooms and their one subject
| Room | Clear size | What I look at first | Sets beside it |
|---|---|---|---|
| Hall | 20 x 20, 12 high | the paper dinosaur, free in the middle, on a low plinth | two benches, two planters |
| Headmaster (release) | 11 x 11, 7 high | the big desk with the bell | one wall of books |
| Gym | 17 x 30, 11 high | the empty court with its blue circle | stand on the long side, a pile of mats |
| Canteen | 10 x 11, 7 high | a counter with a row of cakes | one long table |
| Geography | 17 x 12, 7 high | the turning globe | six desks, map on the wall |
| Detention | 17 x 12, 7 high | the board with the hundred lines | eight equal desks |
| Theatre | 30 x 11, 11 high | the painted sunset on the stage | four rows of benches, crawlspace below the stage |
| Pool | 17 x 12, 8 high | a giant duck in a dry basin | one bench, one pile of towels |
| Library | 17 x 24, 10 high | walls of books up to 7 high | ONE reading table, planets above it |
| Art | 17 x 18, 7 high | the colour wall | six easels with white canvases |
| Lawn | 32 x 20 | the great maple with its tree house | slide |
| Front yard | 88 x 12 | the yellow bus | goal, bicycles, pumpkins |

## What goes
Upper floor, attic, terrace, cellar, music, chemistry, biology, computers, lost and found, museum, staff room, kitchen, costumes; trophy walls, junction islands, posters, extinguishers, paper planes, bunting, leaf piles, loose cubes,
checkered floors, dark ceilings, stair flights in the hall.

## Surfaces
Walls smooth quartz, ceilings white, one plain floor per room; the dado (three blocks) carries the room's colour: teal in hall and corridors, lime geography, orange detention, blue gym, red theatre, light blue pool, green library, yellow canteen.

## Flow
Corridor ring, and a chain of doors from room to room on the west and east sides, so every room has two ways out. Long views: gate - hall - lawn - north corridor; corridor to corridor across the lawn. Vertical play: tree house with stair and slide,
stage and crawlspace, gym stand, pool basin.
