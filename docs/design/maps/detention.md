# Detention (`paintedprophunt:detention`)

## Concept
A big old school on a bright autumn afternoon, ten minutes after the last bell. Low golden light, leaves in the yard, and nobody has tidied up: the ball pit leaks, the skeleton wears a scarf, the papier-mache dinosaur has eaten the
school rules. The seekers sit in the headmaster's office. The bell rings, the double doors slide apart, and the hall with the dinosaur opens in front of them.

- **Palette**: dominant warm brick, cream and oak; support school teal (copper lockers, warped wainscot, slate roofs); accent bus yellow and red.
- **Time**: 9600, clear. Every room has tall windows or lamps, the cellar is warm and dim, never below light 5.
- **Landmarks**: clock tower (yard, terrace, attic), the maple with its tree house (courtyard, seen from every corridor of the ring), dinosaur (hall), dome of the library, yellow bus (front yard).

### Rooms
| Level | Room | Purpose in play | Block families |
|---|---|---|---|
| G | Entrance hall | hub, two storeys, two flights | benches, potted plants, quartz plinths, banners, carpets |
| G | Headmaster's office | release room | bookshelves, barrels, lectern, clocks |
| G | Gym | big open room with galleries, ball pit | coloured wool and concrete, hay (vaulting), slabs, trapdoors, ladders |
| G | Cafeteria, kitchen | dense pockets between tables | cakes, barrels, smokers, cauldrons, melons, pumpkins, slabs, stairs |
| G | Theatre, backstage, under stage | painted backdrops, crawl | concrete colours, carpets, red wool, stairs, jack o'lanterns |
| G | Music, staff room | tight pair with loop | note blocks, jukeboxes, bells, drums (scaffold, wool); cakes, pots, sofas |
| G/U | Library with gallery | vertical room | bookshelves (3 kinds), lecterns, candles, globes |
| G | Art room | paint everywhere | concrete, powder, glazed terracotta, candles, pots, carpets |
| G | School museum | trophies, exhibits | decorated pots, gold, heads, copper, amethyst |
| U | Maths, geography, detention | desk grids, each with other wood and props | block towers; biomes in crates, terracotta; dark oak, books |
| U | Chemistry, biology, computers | benches in islands | brewing stands, glass, candles; plants, skulls, coral; observers, lamps |
| U | Lost and found, costumes, corridor | side rooms with stairs | shulker boxes, beds, wool, chests |
| A | Attic, roof terrace | long views, second way across | chests, crates, hay; flower pots, beehives, glass, barrels |
| C | Boiler room, tunnel, old pool, archive | dim loop under everything | copper, barrels, furnaces, coal, bookshelves, prismarine |
| Out | Courtyard, tree house, front yard | long lines, colour spots | leaves as carpets, pumpkins, hay, logs, sand, planters |

### Hero meshes
Papier-mache dinosaur; slowly spinning globe (geography, small ones elsewhere); clock faces and turning gears (tower, attic); school bus; giant rubber duck in the dry pool; maple crown with slide.
Supporting: flask set, piano, tuba, drum kit, easel, hanging skeleton, microscope, bicycle, swing, basketball hoop, trophy cups, pendant lamps, leaf drifts, paper planes, light shafts, chalk boards.

### What is funny
A chalkboard with "I must not paint the furniture" a hundred times. A cake that has been "confiscated until further notice". The pool: "closed since 1987", with the duck still on duty. Missing posters for a chair.

## Plan
x runs east, z south. Feet levels: cellar 3, yard 8, ground 9, upper 15, attic and terrace 21.
```
ground (x 4..91, z 4..63)                              upper
+--------+--+------------+--+---------+  z4   +--------+--+---------+--+---------+
| GYM    |st| THEATRE  ##|bk| MUSIC   |       | gym    |st|bal      |co| CHEMIS- |
| (2 fl) |  | (2 fl) ##  |st| STAFF   |       | gallery|  | theatre |st| TRY     |
+--------+--+------------+--+---------+  z19  +--------+--+---------+--+---------+
| stairs |  corridor ring   | stairs  |       | stairs |   corridor ring | stairs |
+--------+  +------------+  +---------+  z28  +--------+  +---------+  +---------+
| CAFE-  |  | COURTYARD  |  | LIBRARY |       | MATHS  |==|tree hse |  | library |
| TERIA  |  | maple      |  |         |       | GEOGRA.|  |         |  | gallery |
|        +--+------------+--+---------+  z47  |        +--+---------+--+---------+
+--------+  corridor        | ART     |       +--------+  corridor    | BIOLOGY |
| KITCHEN|MUSEUM| HALL|OFFICE|        |  z63  | DETENT.|LOST | hall |COMP.|     |
+--------+------+-----+------+--------+       +--------+-----+------+-----+-----+
front yard with the bus, z 64..75            attic over the south front, terrace over library and biology
```
Loops: corridor ring on two floors; cellar loop boiler - tunnel - pool - archive with four ways up; roof loop attic - terrace - east stairs; tree house bridges between west and north corridor.
Sightlines: each corridor arm is cut by an arch and an island; the longest free view is the hall to the courtyard door.
Crawlspaces: under the stage, below the gym stand, bus underside, attic eaves, serving hatch.
Release: office at the east side of the hall; door faces the dinosaur, seekers see nothing before.

## Result
Generator `tools/assets/map_detention.py`, meshes `tools/mesh/detention.py`, fixture `map/detention` (`MapDetentionTests`).

| Measure (`tools/preview/audit.py --map detention`) | Value |
|---|---|
| Play box | 88 x 72, 6336 m2 (rule 4200), four levels |
| Floor for standing seekers 0.9 x 2.7 | 9463 spots, 7.7 x the test arena (rule 3) |
| Crawling 0.9 x 0.9 / hiders 0.45 x 0.9 | 9928 / 10038 |
| Darkest floor in reach | light 7; routes are filled to 9, the cellar to 8 |
| Block kinds in reach | 229, of them 111 with 8 or more copies |
| Meshes | 45 kinds, 169 placed, 32966 quads, up to 9785 in view |
| Ordinary blocks | 95 % of the surface in reach |

- The roofs are protected regions. The attic and terrace are ordinary routes with three ways up: two attic stairs and the east stair.
- Crawl-only places: under the stage (two front gaps, one at the back), under the bus, the serving hatch, the eaves of the attic. All are seen from legal spots.
- Soft fill light comes from invisible `light` blocks placed by `brighten()`, only where a route would be darker than the target.
- Left as they are: 28 spots on the wall bars of the gym that only hiders climb to (in plain sight), and the foot of the archive stair, which hangs on one passage.
