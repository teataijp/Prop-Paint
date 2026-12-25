# Last Ride (`paintedprophunt:last_ride`)

## 1. Concept
**Pitch.** The last evening of the season on an old seaside pier. The sun sits on the water, the first bulbs glow, and nobody has told the rides to stop. The seekers wait in the showman's wagon; its painted side
goes up like a stage curtain, and the first thing they see is a giant ticket-booth face laughing at them. Every way into the fair goes past that face, or right through its mouth.

**Palette.** Dominant: red and paper white stripes over honey-coloured boards. Support: teal (oxidized copper, warped wood, cyan terracotta). Accent: mustard and bulb gold. Sea and dusk sky do the rest.
**Hour.** 12200, clear: low golden sun in the west behind the ferris wheel, lamps already matter in corners, tents and under the pier.

**Landmarks** (seen over the roofs, one per direction): ferris wheel SW, big top E, LAST RIDE letters on the arcade roof S, laughing face N, balloon at the pier head; the coaster track ties them together overhead.

| Area | Purpose | Block families (3 to 6 each) | The joke |
|---|---|---|---|
| Ticket plaza | release view, first choice of four ways | ticket booths of concrete, barrels as bins, flower pots, lanterns, queue fences, wool bunting | The face laughs in front and sleeps behind |
| Storage yard and workshop | dense, tall cover | crates (planks), barrels, hay, logs, wool bales, copper bulbs, anvils and tool blocks | Rejected letters, a carousel animal on holiday |
| Food row | stalls and a raised terrace | cakes, pumpkins and melons, pink and white wool (candy floss), mushroom blocks, cauldrons, barrels | A pie shop whose tables are all cake |
| Carousel square | open centre with an island in it | striped panels, benches (stairs), potted plants, lanterns, carpets | Photo wall: put your head in the hole |
| Midway | long sightline broken by kiosks, 6 stalls, back lanes | wool prizes, heads, decorated pots, glazed terracotta, targets and hay, cauldrons | Every stall is rigged and says so |
| Hall of mirrors | dense colour maze, cubes everywhere | coloured concrete, terracotta, glass, wool | Mirrors that make you short |
| Big top | ring, stands, crawl room under the seats | stairs, wool cubes, barrels, hay, drums (note blocks), carpets | The clown cannon is aimed at the food row |
| Ferris square | queue maze and machinery | fences, crates, copper, buttons, lanterns | |
| Arcade, station on its roof | repeated machines below, vertical play above | cabinets of concrete, glass and buttons, note blocks, jukeboxes, carpets | All machines are out of order |
| Ghost train | moderately dim, funny | pumpkins, skulls, coffins (barrels), candles, bookshelves, bone blocks | The ghost is afraid of the visitors |
| Pier head | sea view, huts, balloon, boat dock | barrels, crates, dried kelp, wool sacks, lanterns, trapdoors | A telescope that looks at the arcade |
| Under the pier | low route by the water | logs, barrels, mossy stone, crates, sponges, lanterns | Lost-property heap: everything ever dropped through the boards |

**Hero meshes.** Laughing face arch, ferris wheel (turns), carousel with original animals (revolves), coaster track and train, big top roof, hot-air balloon. **Supporting.** High striker, wonky mirrors, stall awnings, shop
figures (ice cream, ghost, fish), lamp posts with bulbs, bunting, ghost cars, wagon wheels, rowing boats, clown cannon, telescope, gulls.

## 2. Plan
Two pictures: `last_ride/plan_top.png` (roofs, boards), `last_ride/plan_low.png` (the route by the water). Cyan dots are hider spawns, red squares conversions, magenta lines the main loops. Regenerate with `tools/assets/map_ride.py plans`.

**Levels.** Water 3.9, low route 5, quay and boards 9, food terrace 10, station and ghost roof 14. Four ways between low and boards (beach steps, shaft beside the big top, two dock stairs), five between boards and
roofs (queue ramp, back stairs, wheel stairs, ghost stairs, bridge). The bridge joins both roofs, so the upper level is a loop too.

**Loops.** Plaza - mouth of the face - midway - lane by the big top. Plaza - carousel - promenade behind the mirrors - wheel. Food row - straight through the big top - ghost train. Yard - beach - cellar - dock - pier head.
Every stall is open at both sides, so each back lane joins the midway every nine blocks. All rooms have two to four exits.

**Sightlines.** The only long ones are intended: midway (26, cut by three islands), food street (27, cut by lamp and trolley), promenade along the sea (30) and the roofs, which look down on everything but are exposed themselves.
The plaza is cleared by no single glance: booths, clock planter, stage wall and queue fences each hide a quarter of it.

**Seekers.** Routes are 3 high. Crawl: tide tunnel below the midway (1 high, side entrances), under the big top stands (2 high), under the workbench and crates. The sea is a protected region: whoever falls in is back on his last footing at once.

**Release.** The wagon's flank (11 x 4, painted as a sunset) slides up over 3 seconds and stops above the roof as the wagon's billboard, 13 blocks from the laughing face.

## 3. Blockout
Generator `tools/assets/map_ride.py` (blocks, manifest, views, `reach`, `plans`, `preview`), coaster numbers `map_ride_track.py`, meshes `tools/mesh/last_ride.py`. Order after a change of the track: map, meshes, map.

## 4. What changed on the way
- The arch first frowned; the mouth is now a grin whose lower jaw is the passage. In front it laughs, HA on either side; behind it sleeps.
- The wheel hangs 1.2 higher, so its lowest cabin clears every head. The coaster keeps 3 blocks above every floor a seeker reaches (`reach` prints the lowest value). The carousel platform is a show: rail round it, protected inside, because its animals pass there.
- Trestles span the streets as portals instead of standing in them.
- Evening: time 12200. A dithered pixel sunset, clouds, sun glitter, hills, lighthouse and open sea are meshes round the blocks, so nobody sees an edge. The preview's low sun at 11600 to 12600 is a look of the offline renderer; the plain game has no cast shadows.

## 5. Audit (`tools/preview/audit.py --map last_ride`)
```
== paintedprophunt:last_ride  87x24x85
PASS footprint     7395 m2 (rule: 4200)
PASS floor         7166 m2 for standing seekers, 5.9 x the test arena (rule: 3); crawling 7648, hiders 7675
PASS spawns        all connected with open doors
PASS hiders only   no place out of seekers' reach
INFO crawlspaces   131 spots only on hands and knees: 72 @ 46.5,5,59.5; 13 @ 18.5,10.5,80.5; 6 @ 59.5,5,34.5; 3 @ 75.5,9,69.5; 2 @ 60.5,7,35.5; 2 @ 68.5,9,79.5 ...
PASS light         darkest floor 7, spots per level 0-4:0 5-7:24 8-11:1422 12-15:6229
PASS dead ends     no part of 20 spots or more hangs on a single passage
PASS empty walk    longest 0.0 s without props around (rule: 6); empty floor 0%
PASS families      5766 props of 183 kinds, 86 kinds with 8 or more; most: stripped_dark_oak_log 618, spruce_fence 480, dark_oak_fence 316, white_wool 233, dark_oak_slab 194, red_wool 170, lantern 163, barrel 160
     props / families per 16 x 16 area (north on top, x from 6, z from 6), . = no floor
        237/19  164/16  150/19  186/16  210/20   76/10
        145/15  155/19  126/16  196/24  197/17   84/11
        245/24  218/25  199/18  256/20  186/11   91/8 
        246/20  264/25  276/23  268/25  192/18   99/9 
        200/16  193/20  215/15  256/22  208/18   77/7 
          .      23/2    86/5    42/2     .       .   
PASS in sight      every hider spot is seen from somewhere legal; 1 spots from fewer than 6 places
PASS quads         38193 in 132 meshes of 66 kinds (rule: 150000), up to 25144 in view at 44.5,9,15.5 (rule: 40000)
PASS blocks        97% of the surface in reach is ordinary blocks (rule: 85)
PASS files         5.8 MB (rule: 6)
all rules pass
```
Fixtures `map/ride_info` and `map/ride_play` (`MapRideTests`) pass on a dedicated server: loads, spawns fit, wagon holds until release, flank rises, seeker walks out, pig stays in the ring.
