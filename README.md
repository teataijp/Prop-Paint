# Painted Prop Hunt

Copy the shape of a furnace, paint a convincing front, then watch a seeker walk around to the completely white back.

Multiplayer prop hunt for **Minecraft Java 1.21.1** on **NeoForge**. Hiders copy blocks and mobs, but only the shape: every surface starts white and
has to be painted by hand, one face at a time. Seekers hunt with a pencil-barrelled bolt-action rifle.

## Install

Everything goes on the server **and** on every player's client, in this order:

1. 64-bit Java 21 (the Minecraft launcher and CurseForge bring their own).
2. NeoForge for 1.21.1, version **21.1.209 or newer**. Built and tested with 21.1.268.
3. `zarith-neoforge-1.21.1-0.4.0.jar` (0.1.0 or newer), the physics engine.
4. `ragdollified-neoforge-1.21.1-1.2.2.jar`.
5. `painted-prop-hunt` jar from this project.

Put the three jars into the `mods` folder. Zarith and Ragdollified are separate downloads by their author and are not included here.
Sodium 0.8.15 and Iris 1.8.14 work and are optional.

**World.** Create a world with the world type **Painted Prop Hunt**, or set `level-type=paintedprophunt\:painted_prop_hunt` in `server.properties`:
the game opens by itself and everybody arrives on the desk. In any other world an operator types `/paint lobby`; positions, inventories and game
modes are stored and given back by `/paint leave` or `/paint close`. Worlds without a session are left alone.

**Removing the mod.** Type `/paint close` first; that gives everybody who is online their things back (whoever is offline gets them at the next
login, so keep the mod until they have been back). If the mod was removed with a session open, each player's belongings are still in
`<world>/paintedprophunt/backup/<uuid>.dat`, a complete ordinary player file. Stop the server and copy it over `<world>/playerdata/<uuid>.dat`.
In single player the owner's data is in `level.dat` instead: put the mod back, open the world and type `/paint close`, or replace `Data.Player` there
with an NBT editor. The file disappears as soon as the things have been given back; a `.old.dat` is an earlier copy that was never collected.

## First match

1. The first player to join is the host. Press **H** or the big red button in front of the sketchbook.
2. Pick a map with *Change map*, adjust the settings, press *Start Game*. You need at least two players. The panel says what is missing.
3. **Prepare (3 minutes).** Hiders start as a small white figure. Right-click a placed block or an animal to copy its shape. Press **F** to paint.
4. Walk to your spot, look at the floor, wall or ceiling and hold **Shift** for two seconds to attach to the grid. **A** and **D** turn you, moving lets go.
5. 3, 2, 1: the doors open and the **hunt (10 minutes)** begins. All hiders taunt together every minute; you get a ten second warning.
6. Hiders win if one of them survives, or if limited shots run out. Seekers win when nobody is left.
7. The results show every disguise with its survival time and its time in the seekers' view. The last match stays on show along the edge of the desk.

Alone? `/paint test` gives you the whole round without victory checks. On the desk, the green cutting mat lets everybody try shapes and paint.

## Maps

| Map | Where you are | Players |
|---|---|---|
| **Do Not Touch** | A calm art museum: four large galleries under skylights, a great hall with a whale, a sculpture court. Hiders can climb into the pictures | 4 to 16 |
| **Grandma's House** | You are as tall as a teacup. Six huge, quiet rooms: crawl under the bed, climb the armchair, mind the cat | 4 to 16 |
| **Closing Time** | A bright department store after hours, two floors round a balloon giraffe, with escalators | 6 to 16 |
| **Detention** | An airy old school on one floor round a lawn, with a dinosaur in the hall | 4 to 16 |
| **Last Ride** | A wide seaside promenade at sunset, with a big wheel, a coaster and a tent | 6 to 16 |
| **Test Arena** | The small painter's yard for quick rounds | 2 to 12 |

**Inside the pictures.** Stand before a picture in the museum and hold **Shift**: you sink into it until less than one pixel is left outside. **W A S D** move you pixel by
pixel, **Q** and **E** turn you, **F** paints you in front of the picture, **Space** steps out. When the preparation ends, ropes keep seekers at least one block away
from every picture, so nobody can look along the wall. They can still shoot. Minecraft's own paintings can be copied like a block and make an empty canvas of their size.

## Controls

| Who | Key | Action |
|---|---|---|
| Hider | Right-click | copy a placed block or mob |
| Hider | R / G | back to the white figure / taunt |
| Hider | hold Shift 2 s, then A / D | attach, then turn by a quarter |
| Attached hider | left / right click | watch the previous / next player; **Shift** or letting go leads back to your own view. Not in Infection |
| Hider | hold Left Alt | free camera: W A S D, Space and Shift fly, the body stays. It cannot pass through blocks |
| Hider in a picture | W A S D / Q, E / Space | move by a pixel / turn / step out |
| Everyone in a round | F | open or close the paint editor |
| Hider | mouse wheel | zoom, all the way in is first person (seekers are always in first person, except while painting) |
| Seeker | left-click / hold Shift | fire / crawl |
| Spectator | left / right click | previous / next player |
| Lobby | H | match settings |
| Any | J | fewer hints on the screen |

**Editor:** left drag paints (it stays on the face where it began), right drag looks around, Shift + right drag turns the model so you can reach the
back and the underside, middle drag moves the view, wheel zooms, Alt + click picks a colour from the world, `[` and `]` change the brush, Ctrl+Z / Ctrl+Y
undo and redo, hold Space to check the disguise, F or Escape closes. Everything is kept; there is no save button.
All keys can be changed in Minecraft's controls menu.

## Host and operators

| Command | Effect |
|---|---|
| `/paint start`, `stop`, `lobby` | start with the lobby settings, abort safely, back to the lobby |
| `/paint pause`, `resume`, `skip` | freeze and continue, or go to the next phase |
| `/paint time add\|set <seconds>` | change the running phase within its limits |
| `/paint role <player> <role>` | switch a player's role |
| `/paint host <player>` | hand over the host's rights |
| `/paint set <setting> <value>` | the panel's settings as commands |
| `/paint reload` | check and reload maps, taunts and configuration (lobby only) |
| `/paint test` | solo test session |
| `/paint join`, `leave`, `close` | enter or leave the session, close it (operators) |

If the host leaves, the longest connected player takes over. A player who loses the connection keeps the body for 60 seconds; when the only seeker
drops, the match pauses. Settings, limits and defaults: [docs/CONFIGURATION.md](docs/CONFIGURATION.md).

## Own maps and taunts

- **Maps:** a folder with `map.json`, vanilla structure files and `preview.png` in `<server>/paintedprophunt/maps/<name>/`, then `/paint reload`. Start from
  [examples/maps/test_arena](examples/maps/test_arena) and read [docs/MAP_AUTHORING.md](docs/MAP_AUTHORING.md). Custom
  meshes, floating letters, pictures and ropes are described in [docs/SCENERY.md](docs/SCENERY.md).
- **Taunts:** `.ogg` clips of up to six seconds in `<server>/paintedprophunt/taunts/`, see [docs/TAUNTS.md](docs/TAUNTS.md). Players get them automatically.

## What has been tested, and known limits

[docs/VERIFICATION.md](docs/VERIFICATION.md) has the results for every acceptance item, [docs/COMPLIANCE.md](docs/COMPLIANCE.md) goes through the design requirement by requirement.

## Building

`tools/fetch_deps.sh && ./gradlew build` (Java 21, internet). The jar is in `build/libs`. Every push is built and tested on GitHub Actions, and the newest
build of `main` is on the branch `builds`. Tests: [docs/TESTING.md](docs/TESTING.md). Code conventions: [TEAM.md](TEAM.md).
