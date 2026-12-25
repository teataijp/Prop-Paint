# Performance

## Paint

Measured with `tools/server.sh paint/bandwidth,paint/sync,paint/overload` and `tools/unit.sh` on the 2-core build machine while other builds were running (load average 6 to 8), so times are pessimistic. Clients were
simulated: bots running the real client replica, every payload passed through its real codec. Bytes are payload plus channel name, without TCP/IP framing and before Minecraft's own packet compression.
Not measured: real clients, real network latency, texture uploads.

| Situation | Client to server | Server to each client | Server thread |
|---|---|---|---|
| 1 painter, 3 mouse samples per tick (60 fps) | 53 B/tick, 1.0 KiB/s | 52 B/tick, 1.0 KiB/s | |
| 16 painters at once, 7 samples per tick (144 fps) | 59 B/tick each, 1.2 KiB/s | 524 B/tick, 10.2 KiB/s, largest packet 1.1 KB | 0.65 ms/tick for all |
| Newcomer, 16 players with 6 photo-like faces each | | 343 KiB in about 21 ticks, largest packet 18 KB | 12 ms spread over those ticks |
| Newcomer, one 512x512 face of pure noise (incompressible) | | 766 KiB, largest packet 25 KB | |
| Flood of 5120 whole-face 512x512 fills in one tick | cut off, session closed | | 73 ms once |
| 1000 Hz mouse for 10 s, 400 ms round trip | at most 90 B/tick | | at most 7 actions unconfirmed |

About half of the small packets is the channel name. One tick of all painters is one shared packet, encoded once.

Limits: op 256 points, 4096 pixels of path, brush 32; pixel blocks 64x64; live and snapshot packets below 40 kB; edit packets about 14 kB. A painter may cause 131072 pixel writes per tick with one tick in reserve,
the rest waits in a queue (2048 actions, 1 MB). Honest clients keep at most 400 actions or 200 kB unconfirmed and hold the rest back, already visible to the painter. Snapshots are compressed on the worker pool.

Memory: a painted 64x64 face takes 32 KiB on the server (colour and last writer per pixel) and 16 KiB on each client, twice that while its own edits are unconfirmed. Undo keeps changed 16x16 tiles only: 50 ordinary drags
took 525 KiB, 50 repaints of a whole noisy 64x64 face 929 KiB. Limits: 50 steps and 4 MiB per artist and form, 16 MiB per artist, 4M pixels per form, 8M pixels per player. Over a limit the oldest undo steps go; pixels never do.
Everything is released on reset (`paint/forms-reset` checks this over two rounds).

## Whole server with 16 players

Measured on 2026-12-24 with `tools/server.sh perf/painting-16` and `tools/server.sh perf/two-matches`: one real dedicated server on the 2-core build machine, maximum heap 1700 MB, Java 21.0.13, view distance 8, all modules real, the bundled Test Arena.
Other builds were running at times (load average 1 to 6), so the maxima are pessimistic. The players are bots: real join, payload handlers and paint operations, but no real clients, no latency and no frame times.
Tick time covers all of Minecraft and the mod without the bots' own movement; handling of incoming packets is separate. "On the wire" is after Minecraft's compression, without TCP/IP framing. Heap is after a garbage collection.

| Situation | Tick average / p95 / max | Incoming, average / max | Allocated per tick | To one client | To all 16 |
|---|---|---|---|---|---|
| Preparation, nobody does anything | 2.4 / 3.5 / 6.0 ms | | 110 KB | 0.1 KB/s | 1.7 KB/s |
| Preparation, all 16 paint without a break, 7 samples per tick, 30 s | 2.0 / 2.9 / 11.5 ms | 0.20 / 15.3 ms | 100 KB | 4.8 KB/s | 78 KB/s |

All 9600 strokes sent in the second row were accepted. Painting costs so little that the difference to the idle row is noise.

Two matches in a row in one session (`perf/two-matches`). In each, 16 players paint for 15 s of preparation and 15 s of hunt, 7 of 15 hiders are hit, then results, reset and gallery:

| Window | Match 1: tick average / p95 / max | Match 2 | To one client, match 1 / 2 |
|---|---|---|---|
| Preparation, 15 s | 3.7 / 9.7 / 23.9 ms | 2.6 / 6.6 / 17.2 ms | 4.9 / 5.0 KB/s |
| Hunt with 7 hits, 15 s | 3.5 / 12.0 / 17.3 ms | 2.4 / 6.1 / 11.0 ms | 3.8 / 3.8 KB/s |
| End of the hunt, all results sent, 5 s | 2.6 / 5.9 / 16.8 ms | 2.1 / 5.7 / 14.7 ms | 2.0 / 2.1 KB/s |
| Reset, desk, new gallery, 10 s | 2.3 / 8.5 / 23.3 ms | 3.0 / 10.3 / 54.8 ms | 1.3 / 1.2 KB/s |

| Heap | Before the first match | After match 1 | After match 2 |
|---|---|---|---|
| At the desk | 243 MB | 230 MB | 231 MB |

So nothing piles up from match to match (an earlier run gave 241, 229 and 228 MB). One tick of the second reset took 54.8 ms, a little over the 50 ms a tick has; it happens while everybody is moved to the desk. Every painting here is one painted
32x32 face; larger ones raise the two sending rows, see the newcomer rows above for their size. The server holds no ragdolls, so their cost is on the clients and is not in these numbers.

Still not measured: frame times, texture uploads, active ragdolls and many mob or multipart forms on real clients.

## Scenery

`tour/scenery`, step `cost`: 1,520 arches, 103,663 quads in view, 10 draw calls, 1280x720 on software OpenGL (llvmpipe, GitHub runner), run 51753655291. No hardware graphics card was measured.

| Clients | Frame without | Frame with | Added |
|---|---|---|---|
| plain | 36.2 ms | 64.7 ms | 28.5 ms |
| Sodium and Iris, no pack | 33.3 ms | 59.8 ms | 26.5 ms |
| Sodium and Iris, shader pack | 342 ms | 381 ms | 38 ms (13 and 26 frames only) |

Nearly all of it is the software renderer working on vertices inside the draw calls. Static scenery is not touched by the processor again until light or blocks near it change; baking is limited to 2 ms per frame (8 ms while something is missing).
Collision on a busy development machine: a body's box among 800 mesh boxes 0.3 µs, a 60-block line 0.9 µs; among 5,000 boxes 0.9 and 1.4 µs.
