# Last Ride (`paintedprophunt:last_ride`)

## 1. Concept
**Pitch.** The last evening of the season on an old seaside pier. The sun sits on the water, the first bulbs glow, and nobody has told the rides to stop. The seekers wait in the showman's wagon; its painted side
goes up like a stage curtain, and the first thing they see is a giant ticket-booth face laughing at them. Every way into the fair goes past that face, or right through its mouth.

**Palette.** Dominant: red and paper white stripes over honey-coloured boards. Support: teal (oxidized copper, warped wood, cyan terracotta). Accent: mustard and bulb gold. Sea and dusk sky do the rest.
**Hour.** 12200, clear: low golden sun in the west behind the ferris wheel, lamps already matter in corners, tents and under the pier.

**Landmarks** (seen over the roofs, one per direction): ferris wheel SW, big top E, LAST RIDE letters on the arcade roof S, laughing face N, balloon at the pier head; the coaster track ties them together overhead.

| Area | Purpose | Block families (3 to 6 each) | The joke |
|---|---|---|---|
| Ticket plaza | release view, first choice of four ways | ticket booths of concrete, barrels as bins, flower pots, lanterns, queue fences, wool bunting | The face laughs in front and yawns behind |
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

**Seekers.** Routes are 3 high. Crawl: tide tunnel below the midway (1 high, four entrances), under the big top stands (2 high), under the workbench and crates. The sea is a protected region: whoever falls in is back on his last footing at once.

**Release.** The wagon's flank (11 x 4, painted as a sunset) slides up over 3 seconds and stops above the roof as the wagon's billboard, 13 blocks from the laughing face.

## 3. Blockout
