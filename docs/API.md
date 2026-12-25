# API guide

## Dependency

BrainageLib is on Maven Central from 1.3.0 onward: `io.github.brainage04:brainagelib` for Fabric and `io.github.brainage04:brainagelib-neoforge` for NeoForge. The test-only `io.github.brainage04:brainagelib-gametest` is not on Maven Central, and consumers build it from a sibling checkout (see [GameTest support](#gametest-support)).

```groovy
dependencies {
    implementation "io.github.brainage04:brainagelib:3.4.0"
    productionRuntimeMods "io.github.brainage04:brainagelib:3.4.0"
}
```

For NeoForge, use the loader-specific artifact:

```groovy
dependencies {
    implementation "io.github.brainage04:brainagelib-neoforge:3.4.0"
}
```

Declare the runtime requirement in `fabric.mod.json`, capped below the next major version:

```json
{
  "depends": {
    "brainagelib": ">=3.4.0 <4.0.0"
  }
}
```

For NeoForge, declare `brainagelib` as a required dependency in `META-INF/neoforge.mods.toml` with the same cap:

```toml
[[dependencies.examplemod]]
modId="brainagelib"
type="required"
versionRange="[3.4.0,4.0.0)"
ordering="AFTER"
side="BOTH"
```

Use `side="BOTH"`: a client that installs a mod requiring BrainageLib installs BrainageLib too (see the README's Compatibility section), so NeoForge also checks the dependency on a client and shows its missing-dependency screen there.

A major release may remove public API, as 2.0.0 did. With the cap, the loader refuses to start a mod next to a BrainageLib it was not built for, instead of the mod failing with `NoSuchMethodError` during play.

For workspace development, MinecraftModConventions' `workspaceDependencies` component resolves BrainageLib from a sibling checkout's `build/local-repo` (written by `./gradlew --no-daemon publishAllPublicationsToLocalRepository` in `../BrainageLib`):

```groovy
workspaceDependencies {
    siblingMaven('BrainageLib') {
        coordinate.set("io.github.brainage04:brainagelib:3.4.0")
        siblingDirectory.set(rootProject.layout.projectDirectory.dir('../BrainageLib'))
    }
}
```

In CI, set `ci_prepare_siblings=BrainageLib` in `gradle.properties`, which the MinecraftModConventions reusable workflows read. They clone this repo into `../BrainageLib` and publish it to that local repo before building.

## Loader platform

`IServerPlatform.get()` (in `io.github.brainage04.brainagelib.platform`) gives common code the config directory, command registration and the server's lifecycle and tick, with the same meaning on Fabric and NeoForge, so a mod needs one implementation per loader only for the services this interface does not have:

A mod that calls `IServerPlatform` needs `">=3.0.0 <4.0.0"` in `fabric.mod.json` and `versionRange="[3.0.0,4.0.0)"` in `neoforge.mods.toml`. `onPlayerJoined` needs 3.1.0.

```java
public static void initialize() {
    IServerPlatform platform = IServerPlatform.get();
    config = ExampleConfig.load(platform.configDirectory().resolve("example.json"));
    platform.onRegisterCommands((dispatcher, context, selection) -> ExampleCommands.register(dispatcher, context));
    platform.onServerStarting(ExampleState::reset);
    platform.onEndServerTick(ExampleRequests::tick);
    platform.onServerStopping(ExampleRequests::clear);
}
```

Call it from each loader's entry point (Fabric `onInitialize`, the NeoForge mod constructor), so the listeners are in place before a server starts.

| Method | Runs | Fabric | NeoForge |
|---|---|---|---|
| `onRegisterCommands` | every time the server builds its command tree, with its command selection | `CommandRegistrationCallback` | `RegisterCommandsEvent` |
| `onServerStarting` | when a server starts, before it loads its levels | `SERVER_STARTING` | `ServerAboutToStartEvent` |
| `onServerStarted` | once the levels are loaded, before the first tick | `SERVER_STARTED` | `ServerStartedEvent` |
| `onServerStopping` | when the server stops, before it saves and shuts down: after the last tick, and also after a crash or a failed start | `SERVER_STOPPING` | `ServerStoppingEvent`, or the start of `stopServer` when NeoForge did not post it |
| `onServerStopped` | after the server has shut down | `SERVER_STOPPED` | `ServerStoppedEvent` |
| `onEndServerTick` | at the end of every server tick | `END_SERVER_TICK` | `ServerTickEvent.Post` |
| `onPlayerJoined` | when a player has joined, with that player | `ServerPlayConnectionEvents.JOIN` | `PlayerLoggedInEvent` |

The command selection says which kind of server the tree is for: add dedicated-only commands when `selection != Commands.CommandSelection.INTEGRATED`, singleplayer-only ones when `selection != Commands.CommandSelection.DEDICATED`. Those two comparisons are exactly the enum's own `includeDedicated` and `includeIntegrated` fields, which are private in vanilla and readable only through Fabric's command API, so comparing the enum is the form that compiles on both loaders. `ALL` counts as both, and in a development environment the game builds one `ALL` tree at startup to check the command syntax, which a mod's registrar also sees.

NeoForge posts `ServerStoppingEvent` only when the server stops normally, while Fabric's `SERVER_STOPPING` also runs after a crash or a failed start. On NeoForge BrainageLib therefore runs the stopping listeners itself when `stopServer` starts without that event, so a listener that clears the mod's state runs on every stop on both loaders. On both loaders a stopping listener that throws an `Exception`, checked ones included, is logged, and the other stopping listeners and the save still run.

NeoForge's `ServerStartingEvent` is not the counterpart of Fabric's `SERVER_STARTING`: NeoForge posts it after the levels have loaded, so state that world generation reads must be set in `onServerStarting`, and work that needs the levels belongs in `onServerStarted`.

`loaderName()` returns `"Fabric"` or `"NeoForge"`, and `configDirectory()` the loader's config directory. Each listener is added to the loader's event when it is registered, so listeners run in the order the loader runs that event's listeners.

## Command feedback

Create one `ModFeedback` instance per mod and reuse it for player and command-source output:

```java
private static final ModFeedback FEEDBACK = ModFeedback.create("Example Mod");

FEEDBACK.neutral(player, "Current mode: %s", mode);
FEEDBACK.success(source, "Configuration saved.", false);
FEEDBACK.failure(source, "Configuration could not be saved.");
```

Messages receive a grey `[Example Mod]` prefix and a white, green, or red body. The API accepts either components or formatted strings.

An answer to a command source also plays the UI click once for the player who ran the command, however many lines the answer has. A message to a player does not click, so use it for what one player's command tells another. `notificationSound(player)` plays the click for something that happens to a player without a command of their own, such as a request from somebody else.

Command-source failures keep the same grey prefix as player errors.

A player-only command binds its player with `requirePlayer`, which sends
`ModFeedback.PLAYERS_ONLY_MESSAGE` to any other source and plays the click sound for a player:

```java
ServerPlayer player = FEEDBACK.requirePlayer(source);
if (player == null) return 0;
```

An answer of several lines, or one with a name and its value, goes through `AnswerRows`, which gives every mod the same colours: names grey, values white, On green, Off red and clickable text aqua. Only the first line names the mod.

```java
FEEDBACK.rows(source, AnswerRows.create()
        .row(Cell.onOff(Component.literal("Vein Mining"), true).command("/example config enabled "))
        .row(Cell.of(oreLimit, 128).hint("Blocks per vein"), Cell.of(treeLimit, 256))
        .links(List.of(Link.run("Turn off", "/example disable"), Link.suggest("Change mode", "/example mode "))));
```

- `rows(player, rows)` shows the same rows to a player who ran no command, without a click
- `Cell.command(command)` puts the command in the chat box when a player clicks the value, and `Cell.hint(text)` explains the value when a player points at it. `Cell.note(text)` adds white text in brackets.
- `links` is a line of clickable words that only a player gets. The console gets the other lines.
- `heading`, `text`, `entry` and `command` write a title, a sentence, a list entry and a line of a help page.
- `change(before, after)` writes `before → after`, with the old side grey and the new side white. When both don't fit one line, the new side gets its own.
- `names(list)` writes a list of names in as many lines as it needs.

A mod colours none of this itself. Lines that differ in kind, such as a success and an error, go through `withoutPrefix()` from the second one on.

## Combined server help

Register each installed mod during initialization:

```java
ServerModHelpRegistry.register(new ServerModHelpEntry(
        MOD_ID,
        MOD_NAME,
        "Short player-facing description.",
        "/example help",
        "/example config"
));
```

The description says what the player does with the mod, in one sentence. `helpCommand` is null or `/<command> help`, and `adminConfigCommand` is null or `/<command> config`. Use `ServerModHelpEntry.playerOnly(...)` when the mod has no operator configuration command, or `ServerModHelpEntry.descriptionOnly(...)` when it has no help command either. The server checks that every registered command exists in its command tree when it starts and fails with the mod id and missing command.

`HelpPage` prints a mod's own `/<mod>` page in the same style and registers the root and its `help` child together:

```java
HelpPage.create(FEEDBACK, "example")
        .command("/example", "show this page")
        .command("/example <mode>", "switch to a mode", "Modes: safe and fast")
        .operatorCommand("/example config", "show the server settings")
        .register(dispatcher);
```

The third text shows when a player points at the command. An operator command appears, under its own heading, only for a source that the server's command tree lets use it. Chat shows ten lines of 320 pixels to a player who is not typing, so keep each command on one line. In a client GameTest, `ChatFit.check(ChatFit.answer(server, "example help"))` checks both, with `answer` on the server thread and `check` on the client thread.

The first line defaults to `Player commands:`, and `heading(...)` replaces it. `line(...)` adds plain text only and refuses a message that starts with `/`, so every command goes through `command(...)` or `operatorCommand(...)`. It throws `IllegalArgumentException` for a blank message too, so a bad page fails when the mod registers it. `show(source)` prints the page wherever it is called and returns 1.

Brigadier merges the page's `/example` root with the mod's own `/example` root. The root registered first keeps its `requires`, and the root registered last decides what `/example` alone runs. Put permission checks on the mod's subcommands, not on its `/example` root, so that they hold in either registration order.

## One-time hints

A mod shows a one-sentence hint to a player once, at the first moment it is useful:

```java
FEEDBACK.hintOnce(player, "reroll", "Sneak and right-click a villager with an emerald to reroll its trades.");
```

The message has the grey `[ModName]` prefix and a white body (or `Component` styled through `AnswerRows`), so vanilla clients see it as server chat. Seen hints are saved per player UUID in `brainagelib-hints.json` in the server's config folder, not the world folder, so a hint does not repeat in another world or after a restart. Hints for one player are at least `PlayerHints.SPACING_TICKS` ticks apart and same-tick hints from one mod share one line, so two mods never talk at once. Call `FEEDBACK.markHintSeen(player, "reroll")` when the player performs the action themselves, so a hint does not arrive after they already know it.

## Saved files

`io.github.brainage04.brainagelib.storage` holds the shared persistence pieces. Each mod keeps its own file format, validation and messages.

- `AtomicFiles.writeString(path, text)` writes `<name>.tmp` next to the target and moves it over the target atomically, with a plain replacing move where the file system has no atomic move. A failed write deletes the temporary file and leaves the target unchanged.
- `JsonFile<T>` reads and writes one JSON document. `load()` returns `Missing`, `Loaded(value)`, `Invalid(exception)` (not JSON, JSON `null`, or rejected by the decoder) or `IoError(exception)`. `lastLoad()` returns the most recent result. `save(value)` returns `SAVED`, `FAILED` or `KEPT_ORIGINAL`.
- `ConfigFile<T>` is a mod's own config: one document, one default value and the value in effect, without repeating the file setup.
- `WorldPlayerStore<P>` keeps UUID-keyed player preferences in a world-folder file shaped `{"schemaVersion": N, "players": {"<uuid>": {...}}}`. Call `load(server)` when the server starts (a missing file is created empty) and `close()` when it stops.

A file that failed to load is never overwritten by default (`EnumFailedLoadPolicy.KEEP_ORIGINAL`): changes stay in memory for the session, `save` returns `KEPT_ORIGINAL`, and the mod tells the player or console that the change was not saved. A later successful load allows saves again. Choose `ALLOW_OVERWRITE` only for files that are safe to replace.

```java
private static final WorldPlayerStore<Preference> PLAYERS = WorldPlayerStore
        .builder("example-players.json", Preference.class, Preference::new)
        .description("Example player settings")
        .logger(LOGGER)
        .build();

boolean saved = PLAYERS.save().saved();
```

`ConfigFile<T>` takes the file, the Gson, the type and the default value. A missing file is created by saving the default value, so the default is the whole document. The mod changes the value and calls `save()`:

```java
private static ConfigFile<ExampleConfig> file;

public static void initialize(Path configDirectory) {
    file = ConfigFile.builder(
                    configDirectory.resolve("example.json"), GSON, ExampleConfig.class, new ExampleConfig())
            .description("Example configuration")
            .logger(LOGGER)
            .build();
    file.loadOrCreate();
}

public static ExampleConfig config() {
    return file.value();
}

public static boolean save() {
    return file.save();
}

public static boolean reload() {
    return file.reload();
}
```

`loadOrCreate()` replaces the value when the document loads and writes the default document when the file is missing. `reload()` only replaces the value, so a deleted file stays deleted. Add `.decoder(...)` for validation, normalisation or migration.

Whenever the default becomes the value in effect (before the first load, and when `loadOrCreate()` finds the file missing), the value is a fresh copy of the default made with the Gson. Changing the value therefore never changes the default, and deleting the file and calling `loadOrCreate()` writes the original default again. Saved files end with a line break.

`save()` writes nothing and returns false in two cases, and the change then applies for the session only:

- Before the first `loadOrCreate()` or `reload()`, so an early save cannot replace the operator's file with the default.
- After a load that failed, so a file the mod could not read is never overwritten.

BrainageLib logs load problems, refused saves and write failures.

## Access lists

`OwnerAccessList<K>` (in `io.github.brainage04.brainagelib.access`) records which players an owner lets use something of theirs, such as a spawn or a named home. Each key names its owner: `OwnerAccessList.byOwner(onChange)` is keyed by the owner's UUID, `OwnerAccessList.create(Home::owner, onChange)` by a record of owner and home name.

- `allows(key, player)` is true for the key's owner and for every guest the owner granted.
- `guests(key)` gives the key's guests, without the owner, as an unmodifiable copy.
- `grant(key, players)` and `revoke(key, players)` return how many guests they added or removed. `grant` skips the owner and players already granted. A key whose last guest is revoked is removed.
- `onChange` (a saved data's `setDirty`) runs only when a grant or revoke changed something.
- The list does not save itself: `snapshot()` gives the saved data's codec every key with its guests, and `load(saved)` puts the decoded entries back without calling `onChange`. Keys without guests are never stored, and an owner listed as their own guest is left out.

Checks that belong to the mod stay there, for example refusing to share a home that does not exist. Use the list from the server thread.

A list that also stores something per guest, such as a display name, or a per-owner flag such as "accept everyone", keeps that part in the mod: the list holds only the guests' UUIDs.

The mod's codec keeps the mod's save format, so files saved before the mod used the list still load, and converts at the boundary. `load` takes any collection of guests, so a decoded list goes straight in, but `snapshot()` returns sets, so a codec that saves lists copies each set into a list. A format nested by owner and then by name, such as `owner -> home name -> guests`, regroups the list's `Map<Home, Set<UUID>>` into the nested map when saving and flattens it into `Home` keys when loading.

## Current server

`CurrentServer.get()` (in `io.github.brainage04.brainagelib.server`) returns the server running in this game instance, or `null` when none runs. It is for code the game gives no server, level or player to, such as a static item method or settings read on world generation threads. Code that has a level should use `level.getServer()`.

A server becomes current before it loads its levels and before any starting listener runs, and stops being current after every stopped listener has run. On Fabric a BrainageLib mixin makes it current when the server's thread starts and clears it when the thread ends, for every server. On NeoForge BrainageLib reads the loader's own `ServerLifecycleHooks.getCurrentServer()`, which NeoForge sets just before `ServerAboutToStartEvent` and clears just after `ServerStoppedEvent`, for the dedicated, integrated and GameTest servers only: a mod that starts a `MinecraftServer` subclass of its own gets `null` there.

Call it only from code that runs for the server: the server thread or the background executor it runs world generation on. Client code must not branch on it. In a client it returns the singleplayer server while one runs and `null` while the client plays on a remote server, so the same client code would behave differently in singleplayer and on a server.

## Confirmation windows

`ConfirmationWindow<K>` implements "run the command again to confirm" in server ticks. Use one instance per action, call `requestOrConfirm(key, server.getTickCount())` and act on `CONFIRMED`. Send the warning on `REQUESTED`. `EnumBoundary.INCLUSIVE` confirms exactly `windowTicks` after the request, and `EnumBoundary.EXCLUSIVE` does not. `cancel(key)` drops one request, `clear()` drops all of them (call it when the server stops), and `expire(tick, key -> ...)` drops closed requests so the mod can tell players.

## Game rules

`io.github.brainage04.brainagelib.gamerule` builds a mod's boolean and integer game rules in common code, the way the game builds its own, so `/gamerule`, the world's saved rules and the edit-game-rules screen treat them like vanilla rules on both loaders.

Create one `GameRuleSet` per mod, add every rule to it while the mod initializes, and register the set once from each loader:

```java
public static final GameRuleSet RULES = GameRuleSet.create(MOD_ID);
public static final GameRule<Boolean> ENABLED = RULES.bool("enabled", GameRuleCategory.PLAYER, true);
public static final GameRule<Integer> RADIUS = RULES.integer("radius", GameRuleCategory.MISC, 8, 1, 64);

// Fabric, in onInitialize():
RULES.registerAll((id, rule) -> Registry.register(BuiltInRegistries.GAME_RULE, id, rule));

// NeoForge, in the mod constructor:
modBus.addListener((RegisterEvent event) ->
        event.register(Registries.GAME_RULE, helper -> RULES.registerAll(helper::register)));
```

- `bool(path, category, default)` is a true/false rule. `/gamerule` returns 1 for true and 0 for false.
- `integer(path, category, default, min)` and `integer(path, category, default, min, max)` accept whole numbers in the range, both ends included, and `/gamerule` returns the value. A default outside the range, or `min` above `max`, throws `IllegalArgumentException` when the rule is built.
- `add(path, rule)` adds a rule built elsewhere, for example with `GameRuleFactory`, which builds the same rules without an id.
- Each rule's id is `<namespace>:<path>`. A path or rule added twice throws `IllegalArgumentException`.
- `registerAll` runs once. A rule added after it throws `IllegalStateException`, so a rule in a class that loads too late fails at once instead of silently missing from the registry.

A rule's name and description in the edit-game-rules screen come from the translation keys `gamerule.<namespace>.<path>` and `gamerule.<namespace>.<path>.description`, which the mod's own language file provides. Without the name key the screen shows the raw key. Without the description key the tooltip shows only the rule id and its default.

## Drop capture

`io.github.brainage04.brainagelib.drops` sends drops and experience to the player responsible for them, for every mod that installs a policy. BrainageLib's own mixins open a capture scope for:

- A block a player breaks (`ServerPlayerGameMode.destroyBlock`, and `Block.dropResources` with a player as breaker for mods that call `playerDestroy` or `Level.destroyBlock` themselves), including a broken container's contents and the block's experience.
- A mob's death loot and experience, for the player vanilla credits with the kill, which is what
  `LivingEntity#getKillCredit()` returns: the player who hurt it within the game's 100-tick memory
  (melee, an owned projectile, potion or firework, thorns from armour they wear, a tamed wolf, TNT
  they lit). A hit inside the 100 ticks keeps the credit for a death from anything else, such as a
  fall, lava, the void or another mob's blow. Once the game has forgotten the hit, or credits a
  mob instead, the loot and experience stay in the world. A killed player's own drops always stay
  in the world.
- The drops of an item frame, glow item frame, painting, cushion or armour stand a player breaks:
  the decoration's own item and the item it held, or the stand and its equipment. A blast the
  player caused counts too, through the player the blast names. A blast that names nobody (a
  creeper's), a fire and a decoration that lost its support leave the drops in the world, and a
  creative break drops nothing at all.
- A boat, raft or minecart a player breaks, with a chest boat's, chest minecart's or hopper
  minecart's contents. A furnace or TNT minecart has nothing else to hand over. A damage source
  that names no player (lava, a fire, a mob) leaves the item and contents in the world, and a
  creative break discards the vehicle the way it always did.
- The block drops of an explosion a player caused: lit TNT and its chain, an owned projectile or fireball, a crystal the player hit, and a bed or respawn anchor the player used where it explodes (vanilla names nobody there. The click is credited around the call, so damage, knockback and kill credit stay vanilla's).
- The blocks that break a tick after their support goes: sugar cane, cactus, bamboo, kelp, twisting
  and weeping vines, chorus plants, big dripleaf stems and scaffolding. Their `updateShape`
  schedules a tick and their `tick` then calls `level.destroyBlock(pos, true)` with no breaker
  (`SugarCaneBlock.java:37-38,74-75`, `CactusBlock.java:41-42,98-99`,
  `BambooStalkBlock.java:100-101,138-139`, `GrowingPlantBodyBlock.java:42-43` with
  `GrowingPlantBlock.java:55-56`, `ChorusPlantBlock.java:64-65,77-78`,
  `BigDripleafStemBlock.java:79-80,92-93`, `ScaffoldingBlock.java:103,115-117`). `SupportTicks`
  records a tick scheduled inside a player's break when the block at that position can no longer
  survive, and a `Level.destroyBlock` with no breaker at that position runs inside the player's
  scope, so a whole column or chorus tree carries the player up. A support the game removes with no
  player behind it, and a creative player's break, record nothing, so those drops stay in the
  world.
- The ender dragon's death-animation experience, for its killer.
- A decaying leaf of a tree a player felled: every log a player breaks is recorded by BrainageLib itself, and a mod that breaks more logs for a player (a whole tree at once) calls `LeafOwners.felled(player, level, logs)` with those. The record covers the leaves those logs held up (vanilla's six leaf steps, loaded chunks only) for one minute, is kept whatever the policies say (they decide where the drops go when the leaf decays), and is forgotten when the server stops.

Inside a scope, an item entity or experience about to spawn goes to the player instead. What fits goes into the inventory (with the `picked_up` statistic), the rest is moved to the player's feet. Experience repairs Mending items first. A dead player, or one in another dimension, gets nothing.

Whether a player gets anything is decided by `IDropPolicy` instances registered with `DropPolicies.register(priority, policy)`. For each player the highest-priority policy that `governs(player)` decides alone: `delivers(player)` says whether drops reach them and `accepts(player, stack)` may refuse single stacks, which then stay where the game spawned them. A player no policy governs keeps every drop in the world, so installing BrainageLib alone changes nothing. Use `DropPolicies.DEFAULT_PRIORITY` for a mod that covers everyone and `DropPolicies.MATCH_PRIORITY` for a minigame that owns its players during a match.

```java
DropPolicies.register(DropPolicies.DEFAULT_PRIORITY, new IDropPolicy() {
    @Override public boolean governs(ServerPlayer player) { return true; }
    @Override public boolean delivers(ServerPlayer player) { return settings.enabled(player); }
});
```

## Connected blocks

`io.github.brainage04.brainagelib.blocks.ConnectedBlocks` finds the blocks connected to one block, for a vein miner or a tree feller. `find(origin, limit, adjacency, member)` walks breadth-first from `origin` through the neighbours `member` accepts and returns up to `limit` of them, nearest first, `origin` left out. `EnumAdjacency` says which neighbours count: `FACES` (6), `FACES_EDGES` (18) or `FACES_EDGES_CORNERS` (26). Neighbours are visited in one fixed order (x, then y, then z offsets from -1 to 1), so a limit always cuts the same far end off, and `member` is asked about each position once. `member` reads the world itself. `ConnectedBlocks.loaded(level, statePredicate)` reads only chunks already loaded and rejects positions outside the build height, so a walk never loads a chunk. Call it on the server thread: off it, `getChunkNow` returns null and the walk finds nothing. Use one `loaded` predicate per walk: it remembers the last chunk it read.

```java
List<BlockPos> vein =
        ConnectedBlocks.find(origin, 63, EnumAdjacency.FACES_EDGES_CORNERS,
                ConnectedBlocks.loaded(level, state -> state.is(Blocks.IRON_ORE)));
```

## Kit order

`KitOrder.slots(kit)` (in `io.github.brainage04.brainagelib.kit`, since 3.3.0) gives the inventory slot of each stack of a kit, so that every kit fills the hotbar in one order. It moves nothing: the mod puts the stacks there and decides about what the player already carries.

| Hotbar slot | Holds |
|---|---|
| 1 | Sword |
| 2 | Fishing rod or axe |
| 3 | Bow or shovel |
| 4 | Pickaxe, ender pearls or firework rockets |
| 5 | Food |
| 6 | The best food |
| 7 | Lava buckets |
| 8 | Full blocks without bookshelves, the largest stack first |
| 9 | Water buckets |

- Further stacks of a slot go above it, in the same column of the inventory
- With both in one kit, the fishing rod, the bow and the pickaxe keep their slot. The axe, the shovel and the ender pearls take a free one of the first four, or the slot above
- Further firework rockets take the free slots of the hotbar
- A shield goes in the off hand, and arrows and armour stay out of the hotbar
- Everything else, such as a spear, a mace, a crossbow or a trident, takes the first free slot of the hotbar
- A stack that no longer fits gets `Inventory.NOT_FOUND_INDEX`

## Name lookup

`io.github.brainage04.brainagelib.lookup.NameLookup` asks Mojang for the account behind a name the server has not cached, off the server thread. The server's own `nameToIdCache().get(name)` asks Mojang on the calling thread, so one unknown name in a command freezes every player for up to 10 s (5 s to connect, 5 s to read).

```java
NameLookup.of(server, "Example Mod name lookup", LOGGER)
        .lookup(
                typed,
                answer -> {
                    switch (answer.status()) {
                        case FOUND -> {
                            server.services().nameToIdCache().add(answer.profile());
                            apply(answer.profile());
                        }
                        case NOT_FOUND -> FEEDBACK.failure(source, "Mojang has no player named '%s'.", typed);
                        case FAILED -> FEEDBACK.failure(source, "Could not look up '%s' right now.", typed);
                        case TOO_MANY -> FEEDBACK.failure(source, "Too many name lookups right now.");
                        case STALE -> FEEDBACK.failure(source, "Found '%s', but too late to act on. Run the command again.", typed);
                    }
                });
```

`of(server, threadName, logger)` gives the server's one lookup, so every mod on it shares one share of Mojang's limit: 100 requests per 2 minutes, half of Mojang's 200 per IP, charged on the lookup thread just before the request. The first caller's thread name and logger are the ones used. `lookup` answers on the server thread, except a name that cannot be a player name, which is answered `NOT_FOUND` at once on the calling thread without a request. A `FOUND` answer older than 30 s arrives as `STALE` with the profile, so the command can cache the name and ask the player to run it again. `install(server, lookup)` and `reset(server)` replace the server's lookup, which is how a GameTest stubs Mojang.

`io.github.brainage04.brainagelib.lookup.CommandRateLimit` bounds how often one player may use a command: once a second, 20 a minute, 400 an hour. `of(server)` is the server's main allowance. `of(server, name)` is a further one kept apart from it, for a command that also prints a candidate list, so the list cannot spend the click its own buttons need. The name is shared by every mod on the server, so prefix it with the mod id (`"example listing"`). A blank name is refused. `refuse(player)` returns the wait in nanoseconds, or zero when the use is allowed and counted, and `describe(nanos)` words it for a message. A refused use is not counted. `clear()` forgets one allowance's uses and `clearAll(server)` every allowance of a server. Both are for tests, since a reload must not hand a player a fresh allowance.

```java
long wait = CommandRateLimit.of(server).refuse(player.getUUID());
if (wait != 0) {
    FEEDBACK.error(player, "You can use /example again in %s.", CommandRateLimit.describe(wait));
    return 0;
}
```

## Offline players in commands

`CachedPlayerArgument` (in `io.github.brainage04.brainagelib.command`, since 3.1.0) reads a `GameProfileArgument` that names players the mod already knows by UUID, such as the guests of a home. A typed name is looked up only among those players, in the server's name cache, and never at Mojang.

```java
argument("player", GameProfileArgument.gameProfile())
        .suggests((context, builder) -> CachedPlayerArgument.suggest(context, builder, guests(context)))
        .executes(context -> revoke(context, CachedPlayerArgument.resolve(context, "player", guests(context))))
```

`CachedPlayerArgument.typed(context, "player")` returns the text as typed, for the message about a name nobody has.

## Config commands

`ConfigCommand` builds the `config` branch of `/<mod>` for one `ConfigFile`. Operators (level 2 or higher) can use it, and so can the owner of a single-player world, with cheats off too, and the server console. Command blocks, functions and LAN guests cannot. `ConfigCommand.mayChangeSettings` is that check, for a mod whose command is built another way:

```java
dispatcher.register(
        literal("example")
                .then(
                        ConfigCommand.create(FEEDBACK, MOD_ID, Example.class, file)
                                .toggle("enabled", () -> file.value().enabled, on -> file.value().enabled = on)
                                .wholeNumber("limit", 1, () -> file.value().limit, count -> file.value().limit = count)
                                .node()));
```

- `/example config [status]` shows every setting, and `/example config <key> [status]` shows one
- `/example config enabled <enable|disable|toggle>` and `/example config limit <count>` change a setting, save the file and report a failed save
- `/example config reload` reads the file again. A broken file keeps the current values and is not overwritten, and a missing one is recreated with the defaults. `alsoReload` adds another file of the mod, whose reload returns a `ConfigFile.EnumReloadResult`

`node()` returns a Brigadier builder, so a mod can add its own branches. Chat shows each setting by its name, never by its key: put `"config.<mod id>.<key>": "Readable Name"` in the mod's `en_us.json`. Players without the mod see the English name. A setting without a name throws when it is registered.

A decoder calls `ConfigFile.readBoolean(document, key, fallback)` to refuse a value that is not true or false.

## Teleports

`SafeTeleport` (in `io.github.brainage04.brainagelib.teleport`, since 3.1.0) sends a player to a saved spot and answers through the mod's `ModFeedback`. Call it on the server thread.

```java
SafeTeleport.teleport(FEEDBACK, player, TeleportTarget.at(level, position, yaw, pitch), "home 'base'");
SafeTeleport.teleport(FEEDBACK, player, TeleportTarget.onFloorOf(level, block, yaw, pitch), "world spawn");
```

A chunk that is not loaded is loaded off the server thread first. The method then returns 1 and the player arrives, or is told why not, a few ticks later. A spot is refused when the player would touch or fall into lava, fall into the void, or not fit. The answer says why, and the same request again within 30 seconds takes the player there anyway. That counts once, and another player, a moved spot, another label or a new danger gets its own warning. A refused spot outside the world border or the build height is never forced. `teleportToRespawn` skips the chunk load and the check for room, for a position vanilla's respawn search returned.

## GameTest support

`io.github.brainage04:brainagelib-gametest` is a test-only artifact. Never ship it or depend on it from main code. It is a small mod on both loaders, so GameTest runs load it next to the test mod:

```groovy
workspaceDependencies {
    siblingMaven('BrainageLibGameTest') {
        coordinate.set("io.github.brainage04:brainagelib-gametest:3.4.0")
        siblingDirectory.set(rootProject.layout.projectDirectory.dir('../BrainageLib'))
    }
}

dependencies {
    gametestImplementation "io.github.brainage04:brainagelib-gametest:3.4.0"
    productionRuntimeMods "io.github.brainage04:brainagelib-gametest:3.4.0"
}
```

Add both lines to the Fabric and the NeoForge project. `productionRuntimeMods` only feeds the production GameTest runs, not the release JAR.

- `GameTestPlayer.join(helper, name)` joins a real player through `PlayerList.placeNewPlayer` with a server packet listener on an in-memory connection. `command("...")` runs a command through the chat-command packet, `messages()`/`messageTexts()`/`received(text)` return the system chat messages the client was sent, and `gameMode`, `markLoaded` and `moveTo` set the player up. Use it with try-with-resources: `close()` removes the player, disconnects the listener and releases the channel.
- `GameTestPlayer.join(level, profile)` joins the same kind of player in a given `ServerLevel`, for tests without a `GameTestHelper`, such as a client GameTest that needs a second player.
- `GameTestPlayer.mock(helper)` and `mock(helper, gameMode)` join a mocked player in creative mode with the name `test-mock-player`, the supported replacement for `GameTestHelper.makeMockServerPlayerInLevel()`. Close it like any other fixture.
- `CommandAnswers.check(player, roots, commands)` runs each command once and fails unless each clicks once, shows names and values through `AnswerRows`, and the list holds every command below the root commands. `GameTestPlayer.clicks()` counts the clicks since `clearMessages()`.
- `CapturedCommandOutput` is a command source that keeps every message. `source(server)` gives a server command source that reports to it.
