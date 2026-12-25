# Making a map for Painted Prop Hunt

A map is a folder: `map.json`, one or more vanilla structure files, and a preview picture. No code, no map editor. `examples/maps/test_arena` is a complete, playable sample in exactly this format.

```
my_map/
  map.json
  preview.png          16 to 1024 pixels per side, at most 512 KB, 16:9 looks best
  pieces/west.nbt      saved with structure blocks
  pieces/east.nbt
```

**Where it goes**
- Server folder: `<server folder>/paintedprophunt/maps/my_map/` (single player: `<game folder>/paintedprophunt/maps/my_map/`). Only the server needs it.
- Inside a mod or data pack: `data/<namespace>/paintedprophunt_maps/my_map/`. The id must then be unique like any other.

Go to the lobby and run `/paint reload`. It lists every problem in plain words. A broken map stays in the map browser with its first problem and cannot be started. A running match keeps the version it began with. After changing a data pack run `/reload` first. A server folder with the id of a packaged map replaces that map, as long as it has no problems.

## Quick start
1. Build in any world. Build the waiting room closed, with its doors shut.
2. Write down the lowest corner of your build (F3, "Block"). Use your world's own coordinates everywhere in `map.json`; the mod moves the whole map.
3. Cut the build into boxes of at most 48x48x48. For each box place a structure block in **Save** mode, set the size, turn **Include entities** on if you hung paintings or item frames, and press SAVE. The file is written to `<world>/generated/minecraft/structures/<name>.nbt`. Copy it to `pieces/`.
4. The `origin` of a piece is the lowest corner of the saved box (structure block position plus its offset), not the position of the structure block.
5. Copy the sample `map.json`, change it, reload, and walk the map with `/paint test`.

Structure void leaves a cell alone, so pieces may overlap. Files from older Minecraft versions are upgraded; files from newer ones are refused.

## map.json, format 1
Positions are `[x, y, z]`. Regions are block boxes `{ "from": [x,y,z], "to": [x,y,z] }` **including both corners**. A spot is `{ "pos": [x,y,z], "yaw": 0 }`, where pos is the middle of the feet (use .5) and yaw 0 looks south, 90 west, 180 north, -90 east. Unknown fields are errors, so typing mistakes are found; start a key with `_` for a comment.

| Field | Meaning |
|---|---|
| `format` | `1` |
| `id` | `author:my_map`. Never change it later, the host's choice is stored with it |
| `name`, `description` | Up to 48 and 400 characters |
| `players` | Recommended `{ "min": 2, "max": 12 }` |
| `preview` | Path of the picture, required. A PNG of 16 to 1024 pixels per side |
| `pieces` | `[{ "file": "pieces/west.nbt", "origin": [0,64,0] }]`, up to 256. Later pieces win where they overlap |
| `bounds` | Box around every block. At most 256 x 240 x 256 and 6 million blocks |
| `time` | Fixed time of day, 0 to 23999 (noon 6000, sunset 12500, midnight 18000) |
| `weather` | `clear`, `rain` or `thunder` |
| `safe` | Spot used when a hider has to be put back. Room for 2.7 blocks of height |
| `spawns.hiders` | At least one, better one per hider. Outside the waiting room |
| `spawns.seekers` | Inside the waiting room |
| `spawns.conversions` | Where infected players appear as seekers. Away from good hiding places |
| `waiting` | Box around the seekers' room including its walls and doors |
| `doors` | At least one, see Motions. All open together at release |
| `play` | Where players may be. Air just outside its sides and top becomes an invisible wall |
| `spectate` | Where free spectators may fly. Contains `play`, up to 32 blocks beyond `bounds`. Default: same as `play` |
| `protected` | `[{ "name": "roof", "region": ... }]` parts of `play` nobody may enter |
| `dressing` | Mobs, NPCs, props, moving features. Optional |

Players who get out of `play` or into a protected region return to their last footing, and to a safe spot if that does not hold.

### Motions (doors and moving features)
| `motion` | What happens |
|---|---|
| `{ "type": "slide", "direction": "up", "distance": 4, "ticks": 50 }` | The blocks glide. Default distance: the size of the region. Blocks that end in air land there, blocks that end in a wall vanish into it |
| `{ "type": "toggle", "property": "open" }` | Flips an on/off block property of every block that has it: `open`, `lit`, `powered` |
| `{ "type": "replace", "piece": "pieces/door_open.nbt" }` | Swaps the region for another structure whose corner is the region's lowest corner |

The state in the build is always the closed state. A region holds at most 512 blocks.

- Door: `{ "id": "gate", "region": ..., "motion": ..., "sound": "minecraft:block.iron_door.open" }`
- Moving feature, in `dressing.moving`: the same plus `delay`, `open_for`, `closed_for` in ticks (20 = one second). It starts closed at the start of preparation, waits while a player stands in its way, stops during a pause and starts over in the next match.

### Dressing
- `mobs` wander: `{ "type": "minecraft:cow", "pos": ..., "yaw": 0, "area": region, "nbt": {} }`. The area is required; its lowest layer is the floor they walk on. Fence it in as well.
- `npcs` stand and look around, for example a villager with `"nbt": { "VillagerData": { "type": "minecraft:plains", "profession": "minecraft:mason", "level": 1 } }`.
- `behavior` overrides this: `wander`, `stand`, or `still` (frozen).
- `props`: `item_frame`, `glow_item_frame`, `painting`, `armor_stand`, `item` (a loose item), `block_display`, `item_display`, `text_display`, each with `pos`, `yaw`, `nbt`. Frames need `"Facing"` (2 north, 3 south, 4 west, 5 east), paintings `"facing"` (0 south, 1 west, 2 north, 3 east).

Everything is invulnerable, harmless and ignores players. `name` is a note for you: names are never shown in the game, because a name on the real villager would expose every painted copy.

### What the game switches off
Natural spawning, day and weather changes, fire, flowing water, falling sand, growth, leaf decay, redstone, block entity ticks, neighbour updates, block use, item pickup, hunger and damage. Decorations therefore never break, and floating or otherwise impossible builds are fine. A furnace built lit stays lit. Water stays where you put it. Redstone machines do not run; use a motion.

## Messages
| Message | Fix |
|---|---|
| `missing piece ...`, `missing preview ...` | Name in `map.json` and file differ. Lower case only |
| `... is not allowed, use a path inside the map folder` | No `..`, no absolute paths, no links that leave the folder |
| `format N is not supported` | The map was made for another version of the mod |
| `... is not a known field here` | Typing mistake |
| `... was saved by a newer Minecraft version` | Save it again in 1.21.1 |
| `... uses unknown blocks` | The build needs a mod the server does not have |
| `... contains blocks that are not allowed` | Command, structure and jigsaw blocks, portals, spawners, TNT |
| `... has N blocks outside bounds` | Wrong `origin`, or `bounds` too small |
| `hider spawn at ... is inside a block` / `floats` / `is outside the play area` | Move the spot. Seekers, conversions and the safe point need 0.9 x 2.7 blocks |
| `the waiting room is not closed: seekers can leave it at ...` | The position is the first cell outside. Close the hole or fix the `waiting` box |
| `the waiting room has a view into the play area through ...` | Glass, slabs, stairs, vanilla doors let light and eyes through. Use full opaque blocks, also for the door |
| `opening the doors does not connect ...` | The door region is wrong or something stands behind the door |
| `door ... is 2 blocks high` | Seekers are 2.7 blocks tall |
| `... has no blocks in its region` | Region off by one, or the door was saved open |

## Checklist
- Standing seekers are 0.9 wide and 2.7 tall, lying down 0.9 tall. Every route needs an opening 3 blocks high: no vanilla doors, no low lanterns on a path.
- Every room has two ways out. Give each loop a corner that hides what is behind it.
- Low places are seen from the floor: tables on fence legs, 1 block crawlspaces with two entrances, gaps below furniture.
- Small forms need angles too. Check buttons, pots and flowers from where a seeker can stand.
- Repeat blocks on purpose. A painted cube needs crates, bales or coloured blocks around it; one more must not stand out.
- Keep bright and dark areas, and look at white shapes in each.
- Loose items and item frames cannot be copied. The placed block can.
- Test with `/paint test`: both roles, the release, every moving feature, two starts in a row.

## Tools in this repository
- `tools/preview/render.py out.png --map my_map --cam ex,ey,ez,tx,ty,tz,fov` renders a package offline with the real block models; `--plan 8` gives a floor plan cut at y=8, `--iso` an overview, `--nbt piece.nbt@x,y,z` single pieces. See `--help`. Needs Python with numpy and Pillow, gcc, a JDK and the toolchain folder (`MCDEV`). Signs show no text, and unknown entities appear as white boxes.
- `tools/preview/build.py` builds structures from Python, with fence, pane, wall and stair connections. `tools/preview/reach.py` lists where a body of a given size can get to. `tools/assets/map.py` uses both for the test arena (`map.py look DIR` renders its views).
- The desk (`data/paintedprophunt/desk/desk.json`) uses the same format with only `format`, `pieces`, `bounds`, `time`, `weather`, `dressing`, `practice` (regions whose blocks may be copied in the lobby) and `markers` (`spawn` is required; the lobby uses `panel`, `practice`, `trial_taunts`, `map_display`, `settings_board`, `exhibit_0` to `exhibit_11`). A sketchbook page is three markers: its middle, and with `_right` and `_top` the points one block further along its edges.

## The three planned maps
These are separate projects and not part of this repository. Notes for whoever builds them:
- **Grandma's House**: suggested id `paintedprophunt:grandmas_house`. An oversized home gives crawl room under sofas and beds. Watch ceilings: keep 3 clear blocks under lamps. The garage or cellar suits the waiting room.
- **Closing Time**: suggested id `paintedprophunt:closing_time`. Shelves repeat, so small forms hide well; break long aisles with displays so one glance does not clear a row. Roller shutters are `slide` doors. Use `time` 13000 or later with plenty of placed light.
- **Detention**: suggested id `paintedprophunt:detention`. Corridors need side doors for loops. Lockers and desks repeat; vents make crawlspaces. Vanilla doors are too low, use 3 high openings or `slide` doors.
