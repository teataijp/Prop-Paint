# Verification report, version 2.3.1

What was run, on what, and what came out. Details per acceptance item: table at the end of [TESTING.md](TESTING.md). Requirement by requirement: [COMPLIANCE.md](COMPLIANCE.md).

## Environment

Minecraft 1.21.1, NeoForge 21.1.268, Java 21, Ragdollified 1.2.2 and Zarith 0.4.0 (the real jars, checked by SHA-256). Optional flavour: Sodium 0.8.15 and Iris 1.8.14.

| Kind | Command | Result |
|---|---|---|
| Build | `./gradlew build` on GitHub Actions | passes; the jar holds no developer classes and no third-party code |
| Logic without the game | `tools/unit.sh` | 28 of 28 suites pass |
| Real dedicated server with bots | `tools/all_servers.sh` | 113 of 113 fixtures in 16 groups pass |
| Real clients on a real dedicated server, and one integrated server | GitHub workflow `client`, run 51858738765 | 25 of 25 jobs pass: every map, the lobby, the pictures, the seeker, a whole round, spectating, reconnecting; eight of the jobs with Sodium and Iris |
| Stopping the server at bad moments | `tools/stop_test.sh` | no hang; vanilla could hang here, the mod guards against it |

The real clients were driven through Minecraft's own keyboard and mouse handlers and photographed. They used software rendering.

## The maps

Version 2.1.0 redesigned all maps to be open and calm ([design/Maps-V3-Open.md](design/Maps-V3-Open.md)). Measured with `tools/preview/audit.py`, `open.py` and `fit.py`; version 2.0.0 in brackets.

| Map | Play area, compared with the test arena | Seeker floor, compared | Loose props per 100 m² | Open floor | Meshes overlapping, flickering or floating |
|---|---|---|---|---|---|
| Do Not Touch | 5934 m², 4.3 x | 4.5 x | 2.7 (17.3) | 69 % (29) | 0 (246) |
| Grandma's House | 7260 m², 5.3 x | 5.3 x | 1.1 (13.5) | 85 % (33) | 0 (105) |
| Closing Time | 4704 m², 3.4 x | 6.5 x | 1.6 (20.8) | 72 % (13) | 0 (99) |
| Detention | 6688 m², 4.9 x | 4.4 x | 3.5 (21.9) | 58 % (9) | 0 (142) |
| Last Ride | 7395 m², 5.4 x | 4.7 x | 2.5 (22.9) | 63 % (7) | 0 (143) |
| Test Arena | 1368 m², 1 | 1 | 7.4 (22.6) | 50 % (22) | 0 (0) |

`match/<map>` plays a whole match on each large map with bots and loads the next map after it. `roam/<map>` let bots wander for about 1100 player-minutes per map; nobody was trapped.
`nooks.py` and `inside.py` find no block-sized hiding place on the five large maps that a seeker can neither see nor hit.

**Pictures** (`tour/museum-play`): a hider sinks into three pictures, paints and disappears; the seeker was stopped at every picture and can still shoot the hider.
Known: seen from 3 to 6 blocks, texel borders of a perfectly painted hider lie up to two screen pixels beside those of the picture. With a shader pack a faint outline remains.

Below the design goal: open floor in the Test Arena (50 %, goal 55), in Detention's classroom (60 %, goal 70) and hall (68 %). From a good spot a seeker overlooks most of a room, so
hiding depends on the painting more than on cover. Bullets pass through some thin decoration.

## Watching and the free camera

`tour/watch` (also with Sodium and Iris), walking and attached: in Infection Tab watches nobody, is not offered on screen and shows the player list as usual. In the default mode Tab goes round the other living hiders and never to a seeker; W, A, S, D, Space and Shift each lead
back to the own view; the body stands still meanwhile and an attached body stays attached. Holding Tab does not bring up the player list; seekers keep it. The free camera flew 85 sampled places per
run, locked and walking: none lay in a block and no line between two of them crossed one. `RigTest` flies 24,000 frames at 10 to 240 frames a second against walls, a thin wall and a shelf.

## Acceptance checklist

All 25 items pass. **03, 12 and 13** were proved by bots on a real server only, as were these parts: refusing invalid external maps (04), limited ammunition (15), reload during two matches (24).

## Not tested

- A real graphics card, a real monitor and real frame times. Performance numbers exist for the server only ([PERFORMANCE.md](PERFORMANCE.md)).
- More than three real clients at once, and real internet latency. Sixteen players were simulated by bots.
- The Essential mod, and every other mod in a pack apart from Sodium, Iris, Ragdollified and Zarith.
- How it feels and sounds to people. Sound was recorded from a client and exists; nobody has judged it.

## Known limits

- **Shader packs.** The game runs and disguises are drawn, but with a shader pack on, a disguise can be lit differently from the real block beside it (most for lit furnaces). Play without a shader pack if you want fair hiding.
- **Mob disguises** are hit by the mob's normal hitbox, so the empty corner beside a cow's legs counts.
- **Changing shape within a block type** (a straight stair becoming a corner stair) keeps matching faces; faces that did not exist start white.
- **Resource packs that change block models** change the paintable faces. All players should use the same ones.
- **Ragdolls** are simulated by every client, so a body can lie slightly differently from player to player.
- **Modified clients** can always learn more than the screen shows (see the end of [VISIBILITY.md](VISIBILITY.md)). With copy/paste on, one could paste a prepared picture.
- Time in view misses slivers below about half a percent of a disguise.
