# Painted Prop Hunt: engineering contract

Spec: `docs/design/Master-Prompt.md` (binding, cite its § numbers). Text under "Explicit implementation defaults" may be tuned, the rest is a requirement.
Never silently change a rule to make a test pass; report the conflict instead. The core joke must work live: copy a furnace, paint the front, a seeker walks around to the white back.

## Workflow
- (V2 map teams: you own your map folder, its scenery, generator, design document and fixture; see docs/design/Maps-V2.md.)
- You own ONE module: package `com.paintedprophunt.<module>` (client code in `<module>/client`, mixins in `<module>/mixin`, registered in `paintedprophunt.<module>.mixins.json`), `src/main/lang/<module>.json`
  (flat key/value, all player-facing text is translatable), fixtures `src/dev/java/com/paintedprophunt/dev/<Module>Tests.java` (`public static void register()`), pure tests `src/test/java/com/paintedprophunt/<module>/*Test.java`
  (plain `main` that throws), asset script `tools/assets/<module>.py`. Do not edit other modules, `api/`, `client/` or build scripts. In `core/` only the files your brief names. `accesstransformer.cfg`: append only.
  If a shared contract is missing something, add the smallest compatible addition (a default method, a new field at the end) in a separate commit titled `api: ...` and say so in your report.
- `tools/build.sh` compiles everything against real NeoForge 21.1.268 classes and makes the jars. `tools/unit.sh` pure tests. `tools/server.sh <fixture-prefix> [seconds]` boots a real dedicated server with bots
  (read `SmokeTests`, `TestCtx`, `Bot`, `DevMod`), log in `run/out.log`. Two servers at most run on this machine (it queues): use a 600000 ms Bash timeout, filter to your own fixtures, batch your checks.
- Real Minecraft source, never guess: `/home/claude/mcdev/src.sh net.minecraft.client.Camera` prints the path of the decompiled class (under 2 s). Other jars: `ROOT=x/ragdollified`, `x/zarith`, `x/sodium_mod`, `x/iris` before the command.
  Vanilla assets (models, textures, structures) are inside `/home/claude/mcdev/mc-dev.jar`. Descriptors for mixins and ATs: `javap -p -s -cp /home/claude/mcdev/mc-dev.jar <class>`.
- Reference code by the same owner, free to reuse: `/home/claude/teataijp/dont-move` (NeoForge 1.21.1 mod with ragdolls, guns, HUD, mixins, tours).
- No game client can start on this machine. Client code must compile and be careful; check your mixin targets against the decompiled source, every injection point by hand. Real clients with screenshots run on GitHub Actions; only the lead pushes.
  For 2D or 3D art, render previews yourself (Pillow, cairo, a small C or Java rasteriser) and LOOK at them with Read before you call them good.
- Commit often on your branch with `git add` of your own files. Never push, never switch branches, never touch other worktrees or `/home/claude/mcdev`. No sub-agents.
- Quality: this is played live by a YouTube group. No TODO, no placeholder behaviour, no log spam, no per-frame or per-tick allocation storms, no blocking the server thread. Compact readable code, comments only for what is not obvious.

## Runtime rules
- Everything is gated by an open session and `Services.maps.isGameLevel(level)`. Ordinary worlds and players outside the session must be completely untouched, in rendering and input too.
- The server is authoritative. Cross-module calls go through `Services.*` (server) and `ClientServices.*` (client), whose defaults are inert. Install your implementation in `init`. Never import another module's internals.
  React to the match through `Services.game.listen(...)` during common setup or `init` order-independently: the game module keeps a static listener list that works before it is installed (see `GameListener`; register in `FMLCommonSetupEvent`).
- Participants are `Participant`; a disconnected one keeps a stand-in body. Always work with `Participant.body()` and `BodyView.of(entity)`, so stand-ins behave like players. BodyView works the same on both sides.
- Payload ids `paintedprophunt:<module>/<name>`, registered by your module on `RegisterPayloadHandlersEvent` with version "1". Send with `Net.*`. Every client payload is untrusted: check session, matchId, phase, pause, life, role, ownership, reach, rate, sizes.
  Client handlers sit in `<module>/client` and are only referenced behind a dist check, so a dedicated server never loads them.
- Time is counted in unpaused server ticks (`Services.game.huntTicks()`), never client clocks.
- Fairness (§5): nothing you draw, play, spawn or send may reveal a hider to seekers. No identity in packets to seekers beyond BodyView.
- The owner's real installation has Sodium 0.8.15, Iris 1.8.14 and Essential besides Ragdollified 1.2.2 and Zarith 0.4.0. Rendering must work with and without Sodium and Iris (shader packs off is the reference; with one on it must look sane).
- Style (§7): warm paper, pencil edges, tape strips, saturated accents, playful readable lettering, model and world first. Shared helpers for it are `client/ui` kit classes of the ui module (`com.paintedprophunt.client.Ui` once it exists).

## Rulings
1. World scope: a session lives in two datapack dimensions, `paintedprophunt:desk` and `paintedprophunt:arena`. A world made with the "Painted Prop Hunt" world preset opens the session by itself; in any other world an operator opens it with `/paint lobby`. Players in the session are moved to the desk; pre-game position, inventory, game mode, health, xp and effects are stored and given back by `/paint leave` or when the session closes.
2. Server side geometry: a dedicated server has no models. Surface ids and canvas sizes come from the painting client, the server bounds them (Canvas, Painting limits) and fixes a face's size at first use. Hit tests on blocks use the block's own outline shape; humanoids use posed part boxes; mobs their natural hitbox (documented).
3. Everything a client draws of a participant goes through FormMesh, so drawing, painting, sampling and visibility agree.
4. No existing item or vanilla damage is part of the game: vanilla damage, hunger, pickup, block edits are off in game levels.
