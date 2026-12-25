# BrainageLib

BrainageLib is a server-side Fabric and NeoForge library for Minecraft 26.3 that provides consistent command feedback, one combined first-join help surface, a shared drop capture engine and a connected-block search for brainage04's server-side mods.

## Features

- **Consistent messages**: grey mod-name prefix, white/green/red body
- **Combined help**: player help and operator config command lists for all registered mods, with one-sentence descriptions
- **One-time hints**: a mod's one-sentence hint sent once per player across worlds (saved in `config/brainagelib-hints.json` and spaced apart so two mods never talk at once)
- **One first-join notice**: one notice per world on a player's first join, naming every registered mod (acknowledged per player UUID in `brainagelib-first-join-help.json` in the world folder)
- **Drop capture**: shared by Telekinesis and others - sends drops and experience to the responsible player (blocks they break, mobs they kill, item frames, glow item frames, paintings, cushions, armour stands, boats and minecarts with contents, their explosions including beds and respawn anchors, leaves of trees they fell, columns losing support), does nothing alone
- **Connected-block search**: shared by VeinMiner and others - connected blocks nearest first (loaded chunks only)
- **Kit order**: used by AdminToolkit - the hotbar slot of every item in a kit
- **Safe teleports**: shared by SimpleHomes and SpawnCommands - loads the destination off the server thread, refuses lava, the void and blocked spots
- **Name lookup and rate limits**: uncached player names asked of Mojang off the server thread, commands limited per player to 1/second, 20/minute, 400/hour

## Requirements

- Minecraft 26.3
- Java 25+
- Fabric Loader 0.19.5+ w/ [Fabric API](https://modrinth.com/mod/fabric-api) or NeoForge 26.3.0.99+

## Commands

- `/brainagelib [help]` - lists registered mods, their one-sentence descriptions and player help commands
- `/brainagelib config` - lists operator configuration commands for operators of level 2, single-player world owners and the console

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [API guide](docs/API.md) - dependency setup, loader platform, command feedback, help registration, saved files, access lists, the current server, confirmation windows, game rules, drop capture, kit order, name lookup and GameTest support
- [Development](docs/DEVELOPMENT.md) - what differs from the shared build docs
