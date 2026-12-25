# Last Ride (`paintedprophunt:last_ride`), version 3: the open promenade

**Pitch.** The last evening of the season on a wide, swept seaside pier. The sun sits on the water, a few big old rides turn against the sky, and there is a lot of floor between them.
**Palette.** Honey boards and pale stone, one red walk, red and white canvas, teal iron, bulb gold. **Hour.** 12200, clear.

## 1. Plan (`last_ride/plan_v3.png`)
One red walk, five wide, leads from the theatre through the mouth of the face, over the plaza and the avenue to the wheel at the head of the pier. Everything else lies left and right of it with air around it.

| Place | Size | What do I look at first? | Sets (hiding places) |
|---|---|---|---|
| Theatre (release room) | 13 x 6, 7 high | The red curtain that is about to rise | bench, bales |
| Entrance court | 32 x 18 | The laughing face, alone against the sky | two equal ticket booths, a stack of bales |
| Hut green | 24 x 22 | Four beach huts in a row | the huts, a barrel pile, crates by the quay |
| Stall promenade | 28 x 20 | One tidy row of five prize stalls | shelves of eight equal prizes per stall |
| Grand plaza | 30 x 24 | The golden sun in the floor, and all rides at once | four equal planters with benches at the corners |
| Carousel | 22 x 24 | Eight original animals going round | the drum, two benches |
| Big top | 26 across, open to the canvas | The empty ring under a huge canvas | two arcs of benches, six podiums, hay outside |
| Avenue | 12 wide | The wheel at its end | lamps |
| Pier head | 39 x 23 | The ferris wheel, you walk under it | crates, benches to the sea |
| Coaster quay | 21 x 17 | The train beside the quay like a boat, its track out over the open sea | crates, baggage |
| Beach | 27 x 23, four lower | The sunset | boats, parasols, deck chairs, one sand castle, barrels, crates |

**What goes.** Storage yard and workshop, food row and terrace, midway, hall of mirrors, arcade and station roof, ghost train and its roof, fishing huts, balloon, boat dock, engine cellar, lost property, tide tunnel, all bridges,
all railings except the ring round the carousel, trestles on the pier, two thirds of the custom meshes and nearly all signs. The coaster leaves the pier completely.

**Loops.** Plaza - avenue - pier head - coaster quay - plaza. Pier head - beach - plaza. Court - huts - carousel - plaza. Court - stalls - straight through the big top - plaza.
**Levels.** 9 everywhere, beach 5, reached by two stairs seven wide.

## 2. As built (`last_ride/plan.png`, cut at the canopies)
Generator `tools/assets/map_ride.py`, coaster numbers `map_ride_track.py`, meshes `tools/mesh/last_ride.py`; run the mesh script first after a change of the track. Changes against the plan:
- **Big top**: no king poles. The canvas stands on short poles on the ring wall; benches, six podiums and the cannon's stage stand at the wall, hay lies outside round the tent.
- **Tidy sets** stand at the edges only: crates, barrels in a row, logs, bales, planters in pairs, prize boxes beside the stalls. Avenue and plaza stay free, which is why the audit's `families` line warns there.
- **Light**: whole layers of hidden light in the theatre, stalls, huts, tent and under the carousel canopy, a sheet of it on either side of the face. Darkest floor 8.
- **Meshes that fit**: the wheel is wider than its cabins and each cabin has its own axle; track in one piece, carried beside the quay by a ledge and over the sea by trestles that stand on the sea bed; awning in one piece; the body of the face follows its outline.
- **Sizes**: carousel animals about 1.2 at the back, cabins 2.1 wide and 2.4 high (two to four people), deck chair 1.1, boat 3.4 long, coaster car 2.3 long. The lowest cabin passes 3.2 above the boards.
- The carousel platform is a show: the only railing on the map, protected inside, because its animals pass there.

## 3. Checks
```
== open paintedprophunt:last_ride   against d8c105f
PASS loose props   2.4 per 100 m2 (2.0.0: 23.1 per 100 m2); 131 (2.0.0: 1464) props (rule: half of before)
PASS open floor    62% (2.0.0: 7%) of what the walls allow has 2 free blocks on every side (rule: 55); of all floor 57% (2.0.0: 6%), empty rooms would have 91% (2.0.0: 86%)
PASS ceiling       5.4 (2.0.0: 3.5) mean height indoors (rule: 6); 5% (2.0.0: 37%) of the floor is indoors
PASS meshes        42 placed, 29 kinds  (2.0.0: 132, 66) (rule: fewer)
PASS low lamps     0 (2.0.0: 35) lamps, bells, garlands hang lower than 4.5
PASS size          7395 m2, standing floor 4.6 x the test arena (rules: 4104 and 3)
INFO piers         39 (2.0.0: 247) free-standing piers and shelves from floor to ceiling height
INFO kinds         48 (2.0.0: 184) different blocks to be seen in the whole map
PASS rooms         10 of 10 rooms keep their rules
     room                   kind      floor   open  (all) ceiling  loose kinds  sets piers   low  mesh   before: open loose kinds
     theatre                side         72    75%    33%     6.0    2.8     7     0     0     0     0   -
     court                  outdoor     474    61%    58%     sky    1.5    13     0    12     0     2   -
     huts                   outdoor     615    57%    54%     sky    1.0    14     2     5     0     0   -
     stalls                 outdoor     613    79%    70%     sky    1.1    14     2     9     0     1   -
     plaza                  outdoor     702    73%    73%     sky    2.8    13     8     0     0     0   -
     carousel               outdoor     369    36%    36%     sky    9.8    13     6     2     0     2   -
     big top                main        344    70%    62%     sky    2.3     6     2     2     0     1   -
     pier head              outdoor     844    63%    63%     sky    0.8     8     4     4     0     1   -
     coaster quay           outdoor     337    64%    63%     sky    1.2     8     3     2     0     0   -
     beach                  outdoor     486    59%    51%     sky    5.6    14     5     1     0     9   -
all rules pass
PASS: nothing overlaps, flickers or floats
PASS footprint     7395 m2 (rule: 4200)
PASS floor         5662 m2 for standing seekers, 4.6 x the test arena (rule: 3); crawling 5675, hiders 5706
PASS spawns        all connected with open doors
PASS hiders only   1 spots no seeker comes near: 1 @ 86.5,10,44.5
PASS light         darkest floor 8, spots per level 0-4:0 5-7:0 8-11:105 12-15:5601
PASS dead ends     no part of 20 spots or more hangs on a single passage
PASS empty walk    longest 5.6 s with nothing within 3 blocks (a view or a goal should fill more than 14) around 46.5,9,27.5; empty floor 41%
WARN families      1401 props of 37 kinds, 27 kinds with 8 or more; most: stripped_dark_oak_log 253, red_wool 118, spruce_stairs 115, white_wool 113, white_terracotta 72, dark_oak_slab 70, birch_fence
PASS in sight      every hider spot is seen from somewhere legal; 0 spots from fewer than 6 places
PASS quads         23555 in 42 meshes of 29 kinds (rule: 150000), up to 20680 in view at 9.5,5,77.5 (rule: 40000)
PASS blocks        98% of the surface in reach is ordinary blocks (rule: 85)
PASS files         4.6 MB (rule: 6)
```
Fixtures `map/ride_info`, `map/ride_play` and `match/last_ride` pass on a dedicated server.

## 4. The kerb
One plain dark oak beam (`kerb`, `kerb_beach`) runs along every edge above the sea, 0.66 high, with a body. A step climbs 0.6, so walking and sprinting end at it and a jump goes over. A hider's eye is at 0.8: sky, sun and ships stay in view, the water near the pier is hidden from far back.
The beach is a plain rectangle now, benches stand clear of the beam. The limits of the carousel follow its round platform; before, its corners were open and its boxes reached outside.

`roam/last_ride`, 14 random walkers, times put back per minute of walking:

| | before | with kerb |
|---|---|---|
| walking only (`-Droam.walk=true`) | 1.52 | 0.07 |
| jumping at random, a quarter of all turns | 1.37 | 1.00 |
