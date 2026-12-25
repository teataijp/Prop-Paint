# Taunts

Hiders taunt with G (rebindable). When forced taunts are on, all living hiders also taunt together at every full interval of hunt time.
A taunt is a random pick from one pool: 21 sounds of the game itself plus the host's own clips.

## Adding your own clips

1. Make the folder `paintedprophunt/taunts` in the server's root directory, next to `server.properties`. In singleplayer and for "Open to LAN" it is
   `paintedprophunt/taunts` in the game directory, next to `mods` and `saves`.
2. Put `.ogg` files into it. `samples/taunts` in this project has two to try.
3. Restart, or run `/paint reload` in the lobby. It says in plain words which files it could not use and why.

Players do nothing. Their game downloads the clips while they are in the lobby and keeps them in `paintedprophunt/cache/taunts` for next time.

| Rule | Limit |
|---|---|
| Format | Ogg **Vorbis** (`.ogg`). MP3, WAV and Ogg Opus do not work |
| Length | 6 seconds |
| Size | 512 KB per file, 48 files and 4 MB together. The server's owner can lower these, see [CONFIGURATION.md](CONFIGURATION.md) |
| Channels | mono is best; stereo is mixed down so that it still has a direction |
| Sample rate | 8000 to 96000 Hz |

Keep them short and spoken or silly; no music. A file whose sound is already in the folder is skipped, whatever its name. Only use clips you may share: every
participant receives a copy.

Converting anything with ffmpeg: `ffmpeg -i input.mp3 -t 6 -ac 1 -c:a libvorbis -q:a 4 output.ogg`

## Good to know

- The radius setting is where a taunt fades to silence, for built-in sounds and clips alike. They play on the *Players* volume slider.
- Somebody who has no copy of a clip yet, for example a late joiner, hears a built-in sound at the same moment and place. Nothing waits for a download.
- Manual taunts have a pause of 1.5 seconds. They never move the forced schedule, and it never blocks them.
- Pausing the match stops the schedule. There is no forced taunt at the moment the hunt ends, and no warning for one.
