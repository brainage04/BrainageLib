# BrainageLib

BrainageLib is a server-side Fabric and NeoForge library for Minecraft 26.3 that provides consistent command feedback, one combined first-join help surface, a shared drop capture engine and a connected-block search for brainage04's server mods.

## Features

- **Consistent messages**: grey mod-name prefix, yellow/green/red body
- **Combined help**: player help and operator config command lists for all registered mods
- **One first-join notice**: one notice per world on a player's first join, naming every registered server mod (acknowledged per player UUID in `brainagelib-first-join-help.json` in the world folder)
- **Drop capture**: shared by Telekinesis and Skyport Minigames, sends drops and experience to the player responsible (blocks they break, mobs they kill, item frames, glow item frames, paintings, cushions, armour stands, boats and minecarts with contents, explosions they cause incl. beds and respawn anchors, decaying leaves of trees they fell, columns that break a tick after their support goes), delivers nothing without those mods
- **Connected-block search**: shared by VeinMiner and Skyport Minigames, connected blocks nearest first (loaded chunks only)
- **Name lookup and rate limits**: uncached player names asked of Mojang off the server thread, commands limited per player to 1/second, 20/minute, 400/hour

## Requirements

- Minecraft 26.3
- Java 25+
- Fabric Loader 0.19.5+ w/ [Fabric API](https://modrinth.com/mod/fabric-api) or NeoForge 26.3.0.99+

## Commands

- `/servermods`, `/servermods help` - lists registered mods, their descriptions and player help commands
- `/servermods config` - lists operator configuration commands, and requires operator permission level 2

## Compatibility

Use the Fabric or NeoForge JAR for your server's loader. A client that installs a mod requiring BrainageLib, such as Skyport Minigames, installs it too, so its Modrinth listing marks it required on the client as well.

Telekinesis before 1.2.0 carries its own drop capture on the same game hooks, and BrainageLib 2.0.0 refuses to load beside it (Fabric `breaks`, NeoForge `incompatible`), so update Telekinesis together with BrainageLib.

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [API guide](docs/API.md) - dependency setup, loader platform, command feedback, help registration, saved files, access lists, the current server, confirmation windows, game rules, drop capture, name lookup and GameTest support
- [Development](docs/DEVELOPMENT.md) - what differs from the shared build docs
