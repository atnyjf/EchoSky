# EchoSky

Synced 3D lyrics in your Minecraft world, and skies that match your music. For Fabric, client side.

Play a song and the words light up one by one around you. Press **K** in game to change everything.

## Good to know

Song detection works on Windows only. The skies work on any system.

To read the current song, the mod runs a hidden PowerShell process while the game is open. That code is in [Media.java](echosky-1.2.1-source/src/echosky/Media.java).

The song title and artist are sent to lrclib.net to find lyrics. Nothing else is sent. That code is in [Lyrics.java](echosky-1.2.1-source/src/echosky/Lyrics.java).

This mod's code was written with AI (Claude).

## Code

Everything is in [echosky-1.2.1-source](echosky-1.2.1-source), with build steps in its README. The code is MIT licensed. The fonts have their own open licenses, included next to them.
