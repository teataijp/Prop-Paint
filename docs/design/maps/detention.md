# Detention, version 3: open rooms

Replaces the version 2 building. Brief: `docs/design/Maps-V3-Open.md`. One floor, nine large rooms round a lawn, a hall you can breathe in. Cellar, attic, terrace, upper floor and all half-walls are gone.

## Plan (x east, z south, feet level 9 indoors, 8 outdoors)
```
x 4        24 31                              64 71        91
z 4 +--------+--+------------------------------+--+--------+
    | DETEN- |  | THEATRE  (11 high)   | stage |  | POOL   |   one floor everywhere
    | TION   |  |                              |  | glass  |   corridors 5 wide, 6 high,
 18 |        |  +------------------------------+  | roof   |   glass towards the lawn
 27 +--------+     corridor                       +--------+ 23
    | GYM    |  +------------------------------+  | LIBRARY|
    | 11 high|  | LAWN   great maple, slide    |  | 10 high|
 46 |        |  +--------- glass --------------+  +--------+
 53 +--------+-----corridor | HALL  |corridor     | ART    |
    | CANTEEN               | 12 hi | HEADMASTER  |        |
 67 +-----------------------+-door--+-------------+--------+
      front yard: lawn, path, bus        z 68..79
```

## Rooms and their one subject
| Room | Clear size | What I look at first | Sets a hider can join |
|---|---|---|---|
| Hall | 18 x 19, 12 high | the paper dinosaur, free in the middle on a low plinth | two long planters (12 quartz, 12 azaleas), plinth slabs |
| Headmaster (release) | 10 x 11, 7 high | the big desk with the bell | wall of books, desk blocks |
| Detention | 17 x 20, 8 high | eight equal desks in pairs before the board with the hundred lines, the globe in the free corner | desks, chairs, low row of six shelves at the back |
| Gym | 17 x 23, 11 high | the empty court with its blue circle | stand, mats, hay bales, bench of eight |
| Canteen | 30 x 11, 7 high | three long tables | tables, benches, counter with eight cakes |
| Theatre | 30 x 11, 11 high | the painted sunset on the stage | benches, stage crates, banners |
| Pool | 17 x 16, 8 high | a giant duck in a dry basin | bench of eight, bench of five, towels |
| Library | 17 x 20, 10 high | walls of books up to 7 high, planets above ONE table | five shelf walls |
| Art | 17 x 18, 7 high | the colour wall | row of eight easels, big table with four pots |
| Corridors | 5 wide, 6 high | the lawn behind big windows | niches with eight lockers each, prize pots, benches at the north ends |
| Lawn, yard | 32 x 20, 88 x 12 | the great maple; the yellow bus | pumpkins, benches, hay, planks |

## Surfaces and light
Walls smooth quartz, ceilings white, one plain floor per room; the dado carries the room's colour. Hidden light lies in whole planes two blocks below each ceiling (a second plane in rooms over 8 high), so walls and ceilings are even.

## Flow
Corridor ring, plus doors from room to room (detention - gym - canteen - hall, pool - library - art), every room has two ways out. Long views: gate - hall - lawn - north corridor. Vertical play: tree house with stair and slide, stage and the
crawlspace under it, gym stand, pool basin.

## Measured (open.py against 2.0.0, audit.py, fit.py, nooks.py)
| Measure | 2.0.0 | now | Rule |
|---|---|---|---|
| Loose props per 100 m2 | 21.9 | 3.5 | half |
| Open floor | 9 % | 58 % | 55 % |
| Mean ceiling indoors | 5.6 | 8.2 | 6 |
| Block kinds in the whole map | 239 | about 45 | 14 per room, kept |
| Meshes placed / kinds | 169 / 45 | 43 / 18 | fewer |
| Play area, standing floor | 6336 m2, 7.7 x arena | 6688 m2, 4.4 x arena | 4104 m2, 3 x |

fit.py: nothing overlaps, flickers or floats. inside.py: nobody can vanish inside a mesh. Two main rooms stay below 70 % open floor: the classroom (60 %, eight desks in pairs, a free side ten blocks wide) and the hall (68 %, the dinosaur stands free in its middle).
