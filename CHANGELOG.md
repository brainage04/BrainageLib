# Changelog

## 3.4.0

- `ServerModHelpEntry` requires `helpCommand` to be null or `/<command> help` and `adminConfigCommand` to be null or `/<command> config`, so a bare `/veinminer` is refused when the mod registers it. `ServerModHelpEntry.descriptionOnly(...)` adds a mod to `/brainagelib help` without a command
- `ServerModHelpRegistry.validateCommands` checks every registered help and config command against the server's Brigadier tree when the server starts, and fails with the mod id and missing command
- `/brainagelib help` rows show a mod's one-sentence description and link only the mods that have a help command
- `HelpPage.line` refuses text that starts with `/`, so add every command with `command(...)` or `operatorCommand(...)`
- `ModFeedback.hintOnce` shows a mod's one-sentence hint to a player for the first time only, with the grey mod prefix and white body. Seen hints are saved per player UUID in `config/brainagelib-hints.json`, so a hint is not repeated in another world or after a restart. Hints for one player are at least `PlayerHints.SPACING_TICKS` apart, hints of the same mod on the same tick share one line, and `ModFeedback.markHintSeen` records a hint the player already performed
- `/brainagelib config` and the operator link in the first-join notice follow `ConfigCommand.mayChangeSettings`: operators of level 2, the owner of a single-player world and the console, never command blocks or functions
- Removed the deprecated `ModFeedback.click`. Answers to commands click by themselves and `ModFeedback.notificationSound` is for messages a player did not run a command for

## 3.3.0

- `KitOrder.slots` gives the inventory slot of each stack of a kit, so that every kit fills the hotbar in one order: sword, axe or fishing rod, shovel or bow, pickaxe, ender pearls or firework rockets, food, better food, lava, blocks, water
- `ModFeedback.rows` also takes a player, for rows that answer no command. It does not click
- `ModFeedback.neutral` writes white instead of yellow, and a player's first join shows two clickable words under the list of mods instead of a yellow sentence with commands
- `CommandAnswers.check` refuses every line that starts yellow, and a sentence such as `Vein Mining is enabled.` that is not written with `AnswerRows.nowOnOff`
- `AnswerRows.change` writes a line such as `Dirt → Stone`, with the old side grey and the new side white. A change that is too long for one line puts the new side below, and `AnswerRows.names` breaks a long list between two names, because the game starts what it wraps with a space

## 3.2.0

- Every answer that `ModFeedback` sends to a command source clicks once for the player who ran the command: success, neutral and failure, however many lines it has. Messages to a player and output of the console, functions and command blocks stay silent
- `ModFeedback.notificationSound(player)` plays the click for something that happens to a player without a command of their own, such as a request from somebody else
- `ModFeedback.click` is deprecated. It goes once every mod that uses BrainageLib builds on 3.2.0
- `ModFeedback.exception` makes an error to throw from a command, so that the game counts the command as failed. It answers and clicks like `failure`
- `AnswerRows` with `ModFeedback.rows` writes answers of several lines, or of names and values, in the same colours for every mod: names grey, values white, On green, Off red and clickable text aqua. `ConfigCommand`, `HelpPage` and `/brainagelib` use it, and a click on a setting or a command puts it in the chat box
- After a change `ConfigCommand` says `Test Switch is now Off.`, in the words and colours of the list, and `AnswerRows.nowOnOff` writes the same sentence for a mod's own switches
- `HelpPage.command` keeps a command on one line and puts longer details in its hover text, and `HelpPage.operatorCommand` shows a command only to those who may use it. `ChatFit` in the GameTest artifact checks that an answer fits the chat
- `CommandAnswers.check` in the GameTest artifact runs every command of a mod once and fails unless each clicks once and shows its names and values through `AnswerRows`. `GameTestPlayer.clicks()` counts the clicks
- `ConfigCommand` also refuses functions on a server that sets `function-permission-level` to 4

## 3.1.0

BrainageLib 3.1.0 adds the teleport and name lookup code that SimpleHomes and SpawnCommands each carried, and the config command that SimpleTPA, SimpleHomes and AdminToolkit each carried.

- `SafeTeleport` and `TeleportTarget` load a destination off the server thread, refuse lava, the void and blocked spots, and answer the player through `ModFeedback`. Teleports of all mods now share one count of chunk tickets, so one mod no longer unloads a chunk another mod's teleport is waiting for
- A player who asks for the same refused spot again within 30 seconds is teleported there anyway, once. A refused spot outside the world border or build height is never forced
- `IServerPlatform.onPlayerJoined` runs a listener when a player joins, on every loader
- `CachedPlayerArgument` resolves and suggests offline players from the server's name cache, never through Mojang
- `ConfigCommand` builds the `/<mod> config` commands that show, change, save and reload a `ConfigFile`, for operators (level 2 or higher), the owner of a single-player world and the server console
- Chat shows each setting by its name, `config.<mod id>.<key>` in the mod's en_us.json, and a setting without a name does not register
- `ModFeedback.neutralLines` and `ModFeedback.withoutPrefix` name the mod only on the first line of an answer, and `HelpPage` does the same
- `ConfigFile.reloadOrCreate` reloads a config, recreates a missing one, and keeps the values in effect when either fails
- `ConfigFile.readBoolean` reads an on/off setting and refuses any value but true or false
- A file that fails to load is logged on one line with the reason, without a stack trace

## 3.0.0

BrainageLib 3.0.0 renames public types to follow the project's Java conventions. Mods using these types must update their source and rebuild against 3.0.0.

### Public type renames

- `ConnectedBlocks.Adjacency` → `ConnectedBlocks.EnumAdjacency`
- `ConfirmationWindow.Boundary` → `ConfirmationWindow.EnumBoundary`
- `ConfirmationWindow.Outcome` → `ConfirmationWindow.EnumOutcome`
- `NameLookup.Status` → `NameLookup.EnumStatus`
- `NameLookup.Repository` → `NameLookup.IRepository`
- `JsonFile.FailedLoadPolicy` → `JsonFile.EnumFailedLoadPolicy`
- `JsonFile.SaveResult` → `JsonFile.EnumSaveResult`
- `JsonFile.Decoder` → `JsonFile.IDecoder`
- `JsonFile.LoadResult` → `JsonFile.ILoadResult`, including its nested result records
- `DropPolicy` → `IDropPolicy`
- `ServerPlatform` → `IServerPlatform`
- `ServerPlatform.CommandRegistrar` → `IServerPlatform.ICommandRegistrar`
- `ExperienceOrbAccessor` → `ExperienceOrbInvokerMixin`
- `ServerModsCommand` → `BrainageLibCommand`

### Command and messages

- The combined help command is `/brainagelib` (previously `/servermods`), with no alias for the old name
- BrainageLib chat messages use the `[BrainageLib]` prefix (previously `[Server Mods]`) and name `/brainagelib` in the first-join notice

### Build

- Builds require MinecraftModConventions 3.8.5 and enforce style findings as errors.
- Consumers use `">=3.0.0 <4.0.0"` on Fabric or `versionRange="[3.0.0,4.0.0)"` on NeoForge.

## 2.2.0

BrainageLib 2.2.0 adds new API for the mods that use it, and one fix to drop capture that players see.

### Drop capture

- A player who breaks the bottom of a sugar cane, cactus, bamboo, kelp, twisting or weeping vine,
  chorus plant, big dripleaf or scaffolding column now gets the whole column. Those blocks break a
  tick after their support goes, through `level.destroyBlock(pos, true)` with no breaker, so their
  drops used to land on the ground. A support the game removes with no player behind it, such as a
  piston, an explosion or flowing water, still leaves those drops in the world, and so does a
  creative player's break.

### New API

- `OwnerAccessList<K>`: which guests an owner lets use something of theirs (a spawn, a named home), with `grant` and `revoke` returning how many guests changed, `allows` answering whether a player may use it, `guests` giving a key's guests, and a callback that runs only when something changed. The mod's own codec saves it through `snapshot()` and `load(...)`.
- `CurrentServer.get()`: the server running in this game instance, or `null`, for code the game gives no server or level to. A server is current from before it loads its levels until after its stopped listeners. Use it from server code only: in a client it is the singleplayer server while one runs and `null` on a remote server. On NeoForge that is the dedicated, integrated and GameTest servers only.
- `ServerPlatform.get()`: the config directory, command registration, server starting, started, stopping and stopped, and the end of every server tick, from common code with the same meaning on Fabric and NeoForge. Command registrars get the server's command selection, and stopping listeners run on every stop, also after a crash or a failed start. "Starting" is before the server loads its levels on both loaders, which on NeoForge is `ServerAboutToStartEvent`, not `ServerStartingEvent`.
- `GameRuleSet`: one mod's boolean and integer game rules with their ids, built in common code and registered once from each loader (`registerAll`). Rules built this way behave like the game's own under `/gamerule`, in the world's saved rules and in the edit-game-rules screen.
- `GameRuleFactory.bool(...)` and `GameRuleFactory.integer(...)` build the same rules without an id.
- `NameLookup` (`io.github.brainage04.brainagelib.lookup`): asks Mojang for the account behind a name the server has not cached, off the server thread, and hands the answer back on the server thread. `of(server, threadName, logger)` gives the server's one lookup, `lookup(name, callback)` starts one and answers on the server thread, except a name that cannot be a player name, which is answered at once on the calling thread; `install`/`reset` replace the server's lookup for a test. `Answer.status()` is `FOUND`, `NOT_FOUND`, `FAILED`, `TOO_MANY` or `STALE`; a `FOUND` answer older than 30 s arrives as `STALE`, so a command can cache the name and ask the player to run it again. The server's share of Mojang's limit is 100 requests per 2 minutes, charged on the lookup thread just before the request.
- `CommandRateLimit` (`io.github.brainage04.brainagelib.lookup`): how often one player may use a command, once a second, 20 a minute and 400 an hour. `of(server)` is the server's main allowance and `of(server, name)` a further one kept apart from it, for a command that also prints a candidate list; the name is shared by every mod on the server, so prefix it with the mod id. `refuse(player)` returns the wait in nanoseconds, or zero when the use is allowed and counted; `describe(nanos)` words it for a message.

### Build and publishing

- A mod that calls `OwnerAccessList` needs `">=2.2.0 <3.0.0"` in `fabric.mod.json` and `versionRange="[2.2.0,3.0.0)"` in `neoforge.mods.toml`.
- A mod that calls `CurrentServer` needs `">=2.2.0 <3.0.0"` in `fabric.mod.json` and `versionRange="[2.2.0,3.0.0)"` in `neoforge.mods.toml`.
- A mod that calls `ServerPlatform` needs `">=2.2.0 <3.0.0"` in `fabric.mod.json` and `versionRange="[2.2.0,3.0.0)"` in `neoforge.mods.toml`.
- A mod that calls `GameRuleSet` or `GameRuleFactory` needs `">=2.2.0 <3.0.0"` in `fabric.mod.json` and `versionRange="[2.2.0,3.0.0)"` in `neoforge.mods.toml`.
- A mod that calls `NameLookup` or `CommandRateLimit` needs `">=2.2.0 <3.0.0"` in `fabric.mod.json` and `versionRange="[2.2.0,3.0.0)"` in `neoforge.mods.toml`.

## 2.1.0

BrainageLib 2.1.0 adds one API and changes nothing players see.

### New API

- `ConnectedBlocks` (`io.github.brainage04.brainagelib.blocks`): the breadth-first search a vein miner or tree feller runs from a broken block. `find(origin, limit, adjacency, member)` returns up to `limit` connected positions, nearest first, `origin` left out, visiting neighbours in one fixed order and asking `member` about each position once. `Adjacency` picks face (6), face and edge (18) or all 26 neighbours. `loaded(level, statePredicate)` reads only chunks already loaded and rejects positions outside the build height, so a walk never loads a chunk.

### Build and publishing

- A mod that calls `ConnectedBlocks` needs `">=2.1.0 <3.0.0"` in `fabric.mod.json` and `versionRange="[2.1.0,3.0.0)"` in `neoforge.mods.toml`.

## 2.0.0

BrainageLib 2.0.0 is a major release: it removes public API, so mods built against 1.x may need changes. Telekinesis 1.2.0 uses none of the removed members and keeps working.

### What players see without updating their other mods

Every mod that hands drops to the player through BrainageLib (Telekinesis, and BrainageMinigames during a match) now covers more than blocks, mobs, explosions and leaves:

- An item frame, glow item frame, painting, cushion or armour stand a player breaks now goes to that player: the decoration's own item and the item it held, or the stand and its equipment. A blast the player caused counts too.
- A boat, raft or minecart a player breaks now goes to that player, with a chest boat's, chest minecart's or hopper minecart's contents.
- A mob's loot and experience go to the player the game credits with the kill (`LivingEntity#getKillCredit()`), so a kill the game credits to a player without a recorded player hit now counts too. A kill the game credits to a mob stays in the world.
- In a BrainageMinigames match, this applies to every player the Mined Drops setting or the Telekinesis perk covers.

A blast that names no player (a creeper's), a fire, lava, a mob, a decoration that lost its support and a creative break still leave the drops in the world.

### Removed API

- `BrainageLib.initialize()`
- `ConfirmationWindow.windowTicks()` and `ConfirmationWindow.isPending(key, tick)`
- `WorldPlayerStore.isOpen()`
- `JsonFile.savesAllowed()` (now private)
- `ModFeedback.decorate(...)` (now package-private)
- `AtomicFiles.write`, `writeText`, `replace`, `stagingPath` and `AtomicFiles.IOConsumer` (now package-private). `AtomicFiles.writeString` stays public.

### New API

- `ConfigFile<T>`: a mod's own JSON config with a default value, `loadOrCreate()`, `reload()` and `save()`. `save()` writes nothing before the first load or after a failed one, changing the value never changes the default, and saved files end with a line break.
- `HelpPage`: a mod's `/<mod>` and `/<mod> help` page in the shared feedback style.
- `ModFeedback.requirePlayer(source)` and `ModFeedback.PLAYERS_ONLY_MESSAGE`: bind the player who ran a command, or tell any other source that the command is for players.
- `GameTestPlayer.mock(helper)` and `mock(helper, gameMode)` in `brainagelib-gametest`: the supported replacement for `GameTestHelper.makeMockServerPlayerInLevel()`.
- `GameTestPlayer.join(level, profile)` in `brainagelib-gametest`: joins a player in a given level without a `GameTestHelper`, for example a second player in a client GameTest.

### Build and publishing

- MinecraftModConventions 3.1.2.
- Maven Central gets `brainagelib` (Fabric) and `brainagelib-neoforge` in one deployment. The test-only `brainagelib-gametest` is published only to the local repository for sibling builds.
- Consumers should cap the dependency below the next major version: `">=2.0.0 <3.0.0"` in `fabric.mod.json` and `versionRange="[2.0.0,3.0.0)"` in `neoforge.mods.toml`.
