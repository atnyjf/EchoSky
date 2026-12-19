# EchoSky

Synced 3D lyrics in your Minecraft world, and skies that match your music. Client side, Fabric, no other mods required.

- Detects the current song through Windows media controls (Spotify, browsers and most players)
- Lyrics float in the world, follow you, form a karaoke wall or hang in the sky
- Words light up one by one as they are sung, with a three-dot countdown after long breaks
- 5 effects, 8 fonts and 8 color styles, including one that matches the song's cover art
- Eight custom skies, including one that takes its colors from the song's cover art
- Three on-screen widgets and an in-game menu (press K)

## Good to know
- Windows only for music detection. Skies work anywhere.
- The mod starts a hidden PowerShell process while the game runs, to read the current song from Windows.
- Song title and artist are sent to lrclib.net to look up lyrics. Nothing else is sent.
- This mod's code was written with AI (Claude).

## Building
Needs JDK 25. Put your own copy of the game jar and its libraries in `../lib` (26.4.1) and `../lib263` (26.3), then run `build.sh`.

Word timing inside a line is estimated from the length of each word, because lrclib.net gives times per line.

Fonts: DM Sans, Fredoka, Archivo Black, Caveat Brush, Lilita One, Bebas Neue, Silkscreen and Cinzel. Licenses are in `res/echosky/fonts/`.

The code is MIT licensed, see `LICENSE`.
