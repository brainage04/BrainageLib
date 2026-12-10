# BrainageLib

BrainageLib is a server-side Fabric and NeoForge library for Minecraft 26.3 that provides consistent command feedback, one combined first-join help surface, a shared drop capture engine and a connected-block search for brainage04's server mods.

## Features

- **Consistent messages**: messages receive a grey mod-name prefix and a consistent yellow, green or red body
- **Combined help**: combined player help and operator configuration command lists for registered mods
- **One first-join notice**: on a player's first join to a world, BrainageLib sends one combined notice naming every registered server mod instead of a separate message from each, and the acknowledgement is stored by player UUID in `brainagelib-first-join-help.json` in that world's folder, so it persists across restarts and remains independent between worlds
- **Drop capture**: shared by Telekinesis and Skyport Minigames, drops and experience from blocks a player breaks, mobs the game credits them with killing, item frames, glow item frames, paintings, cushions and armour stands they break, boats and minecarts they break with their contents, explosions they cause (including beds and respawn anchors they use), the decaying leaves of trees they fell and the columns that break a tick after their support goes go to that player, as the installed mods' rules decide, and on its own BrainageLib delivers nothing
- **Connected-block search**: shared by VeinMiner and Skyport Minigames, the blocks connected to a broken block, nearest first, read from loaded chunks only
- **Name lookup and rate limits**: for mods that take a player name, a name the server has not cached is asked of Mojang off the server thread, and one player's command use is bounded to once a second, 20 a minute and 400 an hour
- **Server only**: vanilla clients do not install it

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
