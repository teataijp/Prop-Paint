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
