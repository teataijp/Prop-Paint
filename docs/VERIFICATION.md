# Verification report, version 2.0.0

What was run, on what, and what came out. Details per acceptance item: table at the end of [TESTING.md](TESTING.md). Requirement by requirement: [COMPLIANCE.md](COMPLIANCE.md).

## Environment

Minecraft 1.21.1, NeoForge 21.1.268, Java 21, Ragdollified 1.2.2 and Zarith 0.4.0 (the real jars, checked by SHA-256). Optional flavour: Sodium 0.8.15 and Iris 1.8.14.

| Kind | Command | Result |
|---|---|---|
| Build | `./gradlew build` on GitHub Actions | passes; the jar holds no developer classes and no third-party code |
| Logic without the game | `tools/unit.sh` | 28 of 28 suites pass |
| Real dedicated server with bots | `tools/all_servers.sh` | 113 of 113 fixtures in 16 groups pass |
| Real clients on a real dedicated server, and one integrated server | GitHub workflow `client`, run 51775878664 | 20 of 20 jobs pass: every map, the lobby, the pictures, the seeker, a whole round, spectating, reconnecting; five of the jobs also with Sodium and Iris |
| Stopping the server at bad moments | `tools/stop_test.sh` | no hang; vanilla could hang here, the mod guards against it |

The real clients were driven through Minecraft's own keyboard and mouse handlers and photographed. They used software rendering.

## The five large maps

Measured with one method (`tools/preview/audit.py`). The floor counts where a standing seeker can be with the doors open.

| Map | Play area | Compared with the test arena | Seeker floor | Compared |
|---|---|---|---|---|
| Test Arena | 1368 m² | 1 | 1223 | 1 |
| Closing Time | 4704 | 3.4 | 8739 | 7.1 |
| Grandma's House | 5673 | 4.1 | 5501 | 4.5 |
| Do Not Touch | 5934 | 4.3 | 6622 | 5.4 |
| Detention | 6336 | 4.6 | 9456 | 7.7 |
| Last Ride | 7395 | 5.4 | 7157 | 5.9 |

`match/<map>` plays a whole match on each of them with bots and loads the next map after it: 0.8 to 3 seconds from Start to the spawns, slowest server tick 75 ms (first load on a cold
server) and otherwise 10 to 12 ms. `roam/<map>` let 14 bots wander for about 900 player-minutes per map; nobody ended up outside the limits. `tools/preview/nooks.py` finds no
block-sized hiding place that a seeker can neither see nor hit.

**Pictures** (`tour/museum-play`): a hider sinks into three pictures, paints and disappears; the seeker was stopped at all 39 pictures with the eyes 1.95 blocks away, and can still shoot the hider.
Known: seen from 3 to 6 blocks, texel borders of a perfectly painted hider lie up to two screen pixels beside those of the picture. With a shader pack a faint outline remains.

Small open points: the high striker hides the T of LAST RIDE from the middle of the midway; bullets pass through thin overhead decoration (lamps, garlands, awnings); two posters in the
school overlap a window and a shelf.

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
