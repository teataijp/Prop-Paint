# Closing Time

`paintedprophunt:closing_time`, 6 to 16 players. Generator `tools/assets/map_closing_time.py`.

## 1. Concept
**Pitch.** Pumpernickel's, a grand old department store, eight minutes after the last customer. The street outside is blue dusk, inside every lamp is still on. The night guard's shutter rattles up, and somewhere among
nine hundred identical boxes stands one that was not on the delivery note.

**Mood.** Cosy, glamorous, a little ridiculous. Time 13000 (dusk), clear sky.
**Palette.** Dominant cream (sandstone, white terracotta, birch, quartz), support teal (waxed oxidised copper, dark prismarine), accents red and gold. Each department adds two colours of its own.

**Landmarks** (seen from afar)
1. *Gerald*, a balloon giraffe three storeys tall, in the middle of the atrium. His feet are on the ground floor, his head is level with the second floor and looks at the front doors.
2. The double helix: four quarter turn escalators wound around Gerald, two starting on each floor.
3. The perfume bottle clock over the beauty hall, turning slowly, stopped at closing time.
4. The patchwork rabbit filling the end of the toy department.
5. The neon roof sign PUMPERNICKEL'S over the car park, and the greenhouse roof glowing against the sky.

**What is funny.** The store takes itself seriously and nothing else does. Prices: "1 PEBBLE 9.99", "HALF A CAKE, FULL PRICE", "SALE: WAS 5, NOW 6". The fish counter has a fish in a bow tie. The bathroom showroom begs people
not to use the display toilets. The show flats each belong to a very specific imaginary customer. All brands are invented.

## 2. Departments
Feet levels: ground 5, first 13, second 21 (six clear blocks on every floor). Building 84 x 56 inside (x 4..87, z 4..59, south is the street). Two storeys of rooms above the centre only; the food hall's roof is the car park.

| Floor | Department | Purpose in play | Block families (three or more, only here) | Colours |
|---|---|---|---|---|
| G west | FOOD HALL: five aisles, produce, bakery, fish, checkouts | dense rows broken by displays, loops round every shelf | hay, melon, pumpkin, honeycomb, sponge, barrels, ice, cakes, mushroom blocks, powders as fruit | white, lime, yellow |
| G south | BEAUTY and main doors, shop windows | bright glass counters, raised window stages with a view of the street | amethyst, candles, brewing stands, pink and magenta glass, end rods, froglights | pink, magenta, gold |
| G centre | ATRIUM | open lane, landmark, vertical sightlines | flower pots, leaves, benches of stairs, lanterns | cream, teal |
| G north west | RUGS & CLOTH | bolts of wool in long rainbow rows, crawl behind them | wool in 16 colours, carpets in stacks, looms, banners | all, in order |
| G north east | KITCHENS | the furnace joke, lit and unlit | furnaces, smokers, blast furnaces, cauldrons, crafting tables, pots | brick, copper |
| G west gallery | WORDS (books) | tall cases, narrow | bookshelves, chiseled shelves, lecterns, cartography tables | brown, green |
| G east gallery | LUGGAGE | first room after the release | chests, barrels, trapped chests, shulker boxes | brown, red |
| G east wing | Security office, staff corridor, stock room, loading bay | release; pallets, belt, lorry to crawl under | crates (planks), barrels, scaffolding, white concrete | grey, hazard yellow |
| 1 north | TOYS | rabbit, castle, block towers, ball pit | solid concrete cubes, note blocks, target, pistons, slime, heads | primary colours |
| 1 south | LIVING: six show flats | strongly patterned walls to paint on to | glazed terracotta, beds, stairs as chairs, flower pots, shelves | one pair per flat |
| 1 west | LAMPS | bright and busy at head height | lanterns, sea lanterns, froglights, redstone lamps, candles, end rods | gold |
| 1 east | FASHION and fitting rooms | curtains, cabins with two ways out | wool stacks, banners, armour stands, chests | red, white |
| 1 roof west | CAR PARK under the evening sky | open, long, cars to crawl under | concrete cars, gray concrete, barrels, leaves in planters | asphalt, neon |
| 2 north | GARDEN under glass | plants, sheds, compost | pots, flowers, leaves, melon, bee hives, moss, composters | green |
| 2 south | SCREENS | walls of repeating square things | observers, dispensers, droppers, redstone lamps, daylight detectors, jukeboxes | black, blue |
| 2 west | CAFE CRUMBS | view over car park and atrium | cakes, stools, tables, candles | cream, red |
| 2 east | BATHS | tiled bays | quartz, prismarine, cauldrons, sponge, tiles of glazed terracotta | white, aqua |

**Hero meshes**: Gerald, escalator quarter (one mesh, four times), perfume clock (turns), patchwork rabbit, sorting carousel (turns), roof neon with blinking arrow.
**Supporting meshes**: mannequins, trolley, till, handbags and hats, pendant lamps, clouds and a toy plane on a string (orbits), fish on ice, loaves, bath, parasol, forklift, hanging price tags, screens.
**Letters**: one department name over each entrance, SALE, six prices.

## 3. Plan and routes
Pictures: `closing_time/plan_ground.png`, `plan_first.png`, `plan_second.png`.

- **Release.** The security office is a closed box between luggage and stock. The big shutter (8 wide, 4 high) opens west: luggage, and behind it Gerald. The small one opens north into the stock room. Hunters may split at once.
- **Vertical.** Ground to first: escalators south east and north west, back stairs north east, food hall stairs to the car park. First to second: escalators north east and south west, back stairs, stairs behind LIVING.
- **Loops.** Ground: ring round the atrium; outer ring food hall, beauty, luggage, stock, kitchens, rugs. First and second: ring of galleries, each department with at least two entrances into the ring and one to its neighbour.
- **Crawlspaces.** The service tunnel under the floor (stock room, luggage, atrium, books, food hall), with a branch to the loading bay. The air duct behind TOYS. The void behind the fitting rooms. Under every car, lorry and show bed.
- **No safe rooms.** Hiders fit behind cloth, under racks and into the duct, but every such spot can be reached or seen by a hunter (audit: hiders only, in sight).
- **Sightlines.** Long: beauty to rugs through the atrium, the car park, gallery to gallery across the void. Everything else is broken after 8 to 12 blocks by a display or a corner.
- **Hider spawns** ring the atrium on the ground floor and the first gallery, all outside the shutter's view.
- **Rule check.** Footprint 84 x 56 = 4704 m2 (rule: 4200). No room with a single exit except the cold corner by the fish, which ends in the food hall stairs. Clear height 6 on all floors.

## 4. Result
Measured with `tools/preview/audit.py --map closing_time` (all rules pass) and `tools/server.sh map/closing` (three fixtures pass).

| | Closing Time | Test Arena | Rule |
|---|---|---|---|
| Footprint | 4704 m2 | 1368 m2 | 4200 m2 |
| Floor for standing hunters | 8737 | 1110 | 3 x (audit: 7.1 x) |
| Floor crawling / hiders | 9398 / 9337 | | |
| Props, kinds, kinds with 8 or more | 5199, 273, 142 | | |
| Darkest floor | light 5 | | 5 |
| Longest walk without props | 2.8 s | | 6 s |
| Scenery | 92 pieces of 32 kinds, 23,652 quads, at most 10,558 in view | | 150,000 / 40,000 |
| Ordinary blocks in reach | 95 % | | 85 % |
| Files | 2.8 MB | | 6 MB |

The escalators are walked by the fixture at scale 1.5 and 0.5, both storeys, up and down. Their body is a ramp of steps of an eighth of a block, so nobody catches on a tread.
Known soft spots (audit warnings, accepted): the lobby under the back stairs, the corridor between the flats and the bay behind the rug racks each narrow to one passage.

Views (`map_closing_time.py look DIR [names]`): `atrium.jpg`, `helix.jpg`, `release.jpg`, `toys.jpg`, `screens.jpg`, `car_park.jpg`, `beauty.jpg`, `food_hall.jpg`, `checkouts.jpg`, `garden.jpg`, `living.jpg`, `under_the_helix.jpg`.
