# Verification report, version 1.0.0

What was run, on what, and what came out. Details per acceptance item: table at the end of [TESTING.md](TESTING.md). Requirement by requirement: [COMPLIANCE.md](COMPLIANCE.md).

## Environment

Minecraft 1.21.1, NeoForge 21.1.268, Java 21, Ragdollified 1.2.2 and Zarith 0.4.0 (the real jars, checked by SHA-256). Optional flavour: Sodium 0.8.15 and Iris 1.8.14.

| Kind | Command | Result |
|---|---|---|
| Build | `./gradlew build` on GitHub Actions | passes; the jar holds no developer classes and no third-party code |
| Logic without the game | `tools/unit.sh` | 23 of 23 suites pass |
| Real dedicated server with bots | `tools/all_servers.sh` | 89 of 89 fixtures in 13 groups pass |
| Real clients on a real dedicated server, and one integrated server | GitHub workflow `client`, run 51734598668 | 12 of 12 jobs pass, no step failed or skipped |
| Stopping the server at bad moments | `tools/stop_test.sh` | no hang; vanilla could hang here, the mod guards against it |

The real clients were driven through Minecraft's own keyboard and mouse handlers and photographed. They used software rendering.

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
