# Configuration

`config/paintedprophunt.toml` on the server (for singleplayer and LAN: in the game folder of whoever hosts). It is created at the first start, with a comment and the allowed range above every value.

The values are read when a server starts and by `/paint reload`, which works in the lobby only, so a running match keeps what it began with. Saving the file alone changes nothing. A number beyond its range takes the nearest
allowed one, any other bad value its default; `/paint reload` names each of them. A file with broken syntax is ignored as a whole and the earlier values stay.

## `[lobby]`: first settings of a new session

They fill the host panel when a session is opened that was not open before: a new preset world, or `/paint lobby` after `/paint close`. After that the host's choices are kept with the world, and this section is not used.

| Key | Default | Range | Meaning |
|---|---|---|---|
| `map` | `paintedprophunt:test_arena` | up to 128 characters | Id of the map |
| `seekers` | 1 | 1 to 64 | Seekers per match |
| `preparation` | 180 | 5 to 600 | Seconds |
| `hunt` | 600 | 10 to 3600 | Seconds |
| `ammo` | 0 | 0 to 999 | Shots per seeker, 0 is infinite |
| `forced_taunts` | true | | All hiders taunt together |
| `taunt_interval` | 60 | 15 to 600 | Seconds |
| `taunt_radius` | 32 | 4 to 128 | Blocks |
| `elimination` | `FOLLOW` | `FOLLOW`, `FREE`, `INFECTION` | What a found hider does next |
| `hider_identification` | `OFF` | `OFF`, `LOOK`, `NAMES`, `OUTLINE` | What hiders see of each other |
| `copy_and_paste` | false | | Selection tools in the editor |
| `painting_teammates` | false | | Hiders may paint each other after asking |

## `[session]`

| Key | Default | Range | Meaning |
|---|---|---|---|
| `open_preset_worlds` | true | | Worlds made with the "Painted Prop Hunt" preset open the desk by themselves |
| `arrive_at_login` | true | | While a session is open, everybody who joins the server arrives on the desk. Off: they stay where they are and use `/paint join`; people who were in the session still return to it. Always on in preset worlds |
| `disconnect_grace` | 60 | 10 to 600 | Seconds a disconnected player keeps their place |
| `results` | 30 | 5 to 300 | Seconds until the results close by themselves |

## `[taunts]`

Custom clips are described in [TAUNTS.md](TAUNTS.md). The defaults are also the upper limits, because every player downloads the clips.

| Key | Default | Range | Meaning |
|---|---|---|---|
| `manual_gap` | 1.5 | 0.5 to 30 | Seconds between two taunts of the same hider by key. Forced taunts ignore it |
| `max_clips` | 48 | 0 to 48 | Number of custom clips, 0 for built-in sounds only |
| `max_clip_kb` | 512 | 16 to 512 | Size of one clip |
| `max_total_kb` | 4096 | 16 to 4096 | Size of all clips together |
| `max_clip_seconds` | 6.0 | 0.5 to 6.0 | Length of one clip |
