package io.github.brainage04.brainagelib.teleport;

import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class SafeTeleportGameTests {
    private static final ModFeedback FEEDBACK = ModFeedback.create("TeleportTest");
    private static final String ARRIVED = "[TeleportTest] Teleported to the test spot.";
    private static final String FORCE_HINT =
            " Run the command again within 30 seconds to teleport anyway.";

    private SafeTeleportGameTests() {}

    // The GameTest server runs its ticks as fast as it can, so a tick budget cannot bound a wait
    // for a chunk load: the load needs wall time, and the test itself checks that instead.
    private static final long LOAD_TIMEOUT_NANOS = 120_000_000_000L;

    private static void assertStillLoading(final GameTestHelper helper, final long started) {
        if (System.nanoTime() - started > LOAD_TIMEOUT_NANOS) {
            helper.fail("The chunk did not load or unload within 2 min of wall time");
        }
    }

    private static ChunkPos farChunk(final GameTestHelper helper, final int zOffset) {
        final BlockPos here = helper.absolutePos(new BlockPos(5, 1, 5));
        return new ChunkPos(
                SectionPos.blockToSectionCoord(here.getX() + 100_000),
                SectionPos.blockToSectionCoord(here.getZ() + zOffset));
    }

    private static Vec3 middleOf(final ChunkPos chunk) {
        return new Vec3(
                SectionPos.sectionToBlockCoord(chunk.x(), 8) + 0.5D,
                64.0D,
                SectionPos.sectionToBlockCoord(chunk.z(), 8) + 0.5D);
    }

    private static boolean holdsLoadingTicket(final ServerLevel level, final ChunkPos chunk) {
        final TicketStorage tickets = level.getDataStorage().computeIfAbsent(TicketStorage.TYPE);
        return tickets.getTickets(chunk.pack()).stream()
                .anyMatch(ticket -> ticket.getType() == TicketType.PLAYER_LOADING);
    }

    public static void aFinishedLoadLeavesTheTicketAnotherLoadStillNeeds(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ChunkPos far = farChunk(helper, 72_000);
        helper.assertTrue(
                level.getChunkSource().getChunkNow(far.x(), far.z()) == null,
                "The chunk must not be loaded before the test");
        // Two teleports wait on the same chunk, and the second one ends first, as one does whose
        // player left or whose other chunks were already there.
        final CompletableFuture<?> first = SafeTeleport.load(level, List.of(far));
        SafeTeleport.load(level, List.of(far));
        SafeTeleport.release(level, List.of(far));
        final long started = System.nanoTime();
        helper.startSequence()
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    first.isDone(), "The first teleport's load must finish");
                        })
                // Room for the distance manager to drop the chunk if its ticket had gone.
                .thenIdle(5)
                .thenExecute(
                        () -> {
                            helper.assertTrue(
                                    level.getChunkSource().getChunkNow(far.x(), far.z()) != null,
                                    "The chunk must stay loaded while the first teleport still"
                                            + " needs it");
                            SafeTeleport.release(level, List.of(far));
                        })
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    level.getChunkSource().getChunkNow(far.x(), far.z()) == null,
                                    "The last teleport to end must give the ticket back");
                        })
                .thenSucceed();
    }

    public static void aTicketAnotherModTookAwayIsTakenAgainBeforeArriving(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final steps, which run after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "TeleTicketTaken");
        final ChunkPos far = farChunk(helper, 216_000);
        helper.assertTrue(
                level.getChunkSource().getChunkNow(far.x(), far.z()) == null,
                "The chunk must not be loaded before the test");
        final boolean[] arrived = new boolean[1];
        final boolean[] loadedOnArrival = new boolean[1];
        SafeTeleport.loadThenArrive(
                FEEDBACK,
                joined.player(),
                level,
                middleOf(far),
                "the test spot",
                1,
                () -> {
                    arrived[0] = true;
                    loadedOnArrival[0] =
                            level.getChunkSource().getChunkNow(far.x(), far.z()) != null;
                });
        // Another mod's teleport waiting on the same chunk ends: tickets of one type and level are
        // one ticket, so its release removes the ticket this load took as well.
        level.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, far, 0);
        final long started = System.nanoTime();
        helper.startSequence()
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(arrived[0], "The teleport must arrive");
                        })
                .thenExecute(
                        () -> {
                            joined.close();
                            helper.assertTrue(
                                    loadedOnArrival[0],
                                    "The teleport must arrive only once its chunk is loaded again,"
                                            + " not on a chunk that lost its ticket");
                        })
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    !holdsLoadingTicket(level, far),
                                    "The ticket taken again must be given back");
                        })
                .thenSucceed();
    }

    public static void aFailedArrivalIsReportedAndGivesTheTicketBack(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final step, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "TeleArrivalFails");
        final ChunkPos far = farChunk(helper, 120_000);
        SafeTeleport.loadThenArrive(
                FEEDBACK,
                joined.player(),
                level,
                middleOf(far),
                "the test spot",
                1,
                () -> {
                    throw new IllegalStateException("A GameTest arrival that fails on purpose");
                });
        helper.assertTrue(holdsLoadingTicket(level, far), "The load must take a ticket");
        final long started = System.nanoTime();
        helper.startSequence()
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    joined.received(
                                            "[TeleportTest] Could not teleport to the test spot."),
                                    "A failed arrival must be reported to the player, got "
                                            + joined.messageTexts());
                        })
                .thenExecute(
                        () -> {
                            joined.close();
                            helper.assertTrue(
                                    !holdsLoadingTicket(level, far),
                                    "A failed arrival must still give the ticket back");
                        })
                .thenSucceed();
    }

    private static boolean isFull(final ServerLevel level, final ChunkPos chunk) {
        return level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null;
    }

    public static void aSpotOverTwoChunksLoadsBothAgainWhenAnotherModTakesOne(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final steps, which run after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "TeleTwoChunks");
        final ChunkPos west = farChunk(helper, 240_000);
        final ChunkPos east = new ChunkPos(west.x() + 1, west.z());
        // On the edge between the two chunks, so the standing box lies over both.
        final Vec3 edge =
                new Vec3(
                        SectionPos.sectionToBlockCoord(east.x()),
                        64.0D,
                        SectionPos.sectionToBlockCoord(west.z(), 8) + 0.5D);
        helper.assertTrue(
                !isFull(level, west) && !isFull(level, east),
                "The chunks must not be loaded before the test");
        final boolean[] arrived = new boolean[1];
        final boolean[] loadedOnArrival = new boolean[1];
        SafeTeleport.loadThenArrive(
                FEEDBACK,
                joined.player(),
                level,
                edge,
                "the test spot",
                1,
                () -> {
                    arrived[0] = true;
                    loadedOnArrival[0] = isFull(level, west) && isFull(level, east);
                });
        helper.assertTrue(
                holdsLoadingTicket(level, west) && holdsLoadingTicket(level, east),
                "The load must take a ticket on both chunks under the spot");
        // Another mod's teleport waiting on the east chunk only ends and takes the shared ticket.
        level.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, east, 0);
        final String refusal =
                "[TeleportTest] Could not teleport to the test spot because its chunk would not"
                        + " stay loaded.";
        final long started = System.nanoTime();
        final boolean[] westWithoutTicket = new boolean[1];
        helper.startSequence()
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            if (!arrived[0] && !holdsLoadingTicket(level, west)) {
                                westWithoutTicket[0] = true;
                            }
                            helper.assertTrue(
                                    arrived[0] || joined.received(refusal),
                                    "The teleport must arrive or give up");
                        })
                .thenExecute(
                        () -> {
                            final List<String> messages = joined.messageTexts();
                            joined.close();
                            helper.assertTrue(
                                    arrived[0],
                                    "Both chunks must be loaded again, not given up on, got "
                                            + messages);
                            helper.assertTrue(
                                    !westWithoutTicket[0],
                                    "The chunk that stayed loaded must keep its ticket while the"
                                            + " teleport waits for the other one");
                            helper.assertTrue(
                                    loadedOnArrival[0],
                                    "The teleport must arrive only once both chunks are loaded");
                        })
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    !holdsLoadingTicket(level, west)
                                            && !holdsLoadingTicket(level, east),
                                    "Both tickets must be given back");
                        })
                .thenSucceed();
    }

    public static void aPlayerWhoLeavesDuringTheLoadGivesTheTicketBack(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final GameTestPlayer joined = GameTestPlayer.join(helper, "TeleLeavesDuringLoad");
        final ChunkPos far = farChunk(helper, 144_000);
        final boolean[] arrived = new boolean[1];
        SafeTeleport.loadThenArrive(
                FEEDBACK,
                joined.player(),
                level,
                middleOf(far),
                "the test spot",
                1,
                () -> arrived[0] = true);
        helper.assertTrue(holdsLoadingTicket(level, far), "The load must take a ticket");
        joined.close();
        final long started = System.nanoTime();
        helper.startSequence()
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    !holdsLoadingTicket(level, far),
                                    "The ticket must be given back when the player has left");
                        })
                .thenExecute(
                        () ->
                                helper.assertTrue(
                                        !arrived[0],
                                        "A player who left during the load must not be teleported"))
                .thenSucceed();
    }

    public static void aBlockTargetLandsOnItsFloor(final GameTestHelper helper) {
        // The last two have no floor in reach (above a bottom slab, and in mid-air), so they land
        // on the block's bottom centre.
        final List<Block> blocks =
                List.of(
                        Blocks.STONE,
                        Blocks.STONE_SLAB,
                        Blocks.MOSS_CARPET,
                        Blocks.FARMLAND,
                        Blocks.SOUL_SAND,
                        Blocks.OAK_FENCE,
                        Blocks.STONE_SLAB,
                        Blocks.AIR);
        final List<Integer> blockAbove = List.of(1, 0, 0, 0, 0, 1, 1, 3);
        final List<Double> floors =
                List.of(0.0D, 0.5D, 1.0D / 16.0D, 15.0D / 16.0D, 14.0D / 16.0D, 0.5D, 0.0D, 0.0D);
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            for (int i = 0; i < blocks.size(); i++) {
                final BlockPos block = new BlockPos(1 + 2 * (i % 3), 1, 1 + 2 * (i / 3));
                helper.setBlock(block, blocks.get(i));
                final BlockPos target = helper.absolutePos(block.above(blockAbove.get(i)));
                final Vec3 expected = Vec3.upFromBottomCenterOf(target, floors.get(i));
                player.teleportTo(expected.x() + 20.0D, expected.y(), expected.z() + 20.0D);
                helper.assertTrue(
                        SafeTeleport.teleport(
                                        FEEDBACK,
                                        player,
                                        TeleportTarget.onFloorOf(
                                                helper.getLevel(), target, 0.0F, 0.0F),
                                        "the test spot")
                                == 1,
                        "A target on " + blocks.get(i) + " must work");
                helper.assertTrue(
                        player.position().equals(expected),
                        "The player must land on top of "
                                + blocks.get(i)
                                + ": expected "
                                + expected
                                + ", landed on "
                                + player.position());
            }
        }
        helper.succeed();
    }

    public static void scaffoldingAndPowderSnowAreJudgedAtTheTarget(final GameTestHelper helper) {
        final BlockState scaffolding =
                Blocks.SCAFFOLDING
                        .defaultBlockState()
                        .setValue(ScaffoldingBlock.DISTANCE, 0)
                        .setValue(ScaffoldingBlock.BOTTOM, false);
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(2, y, 2), scaffolding);
        }
        helper.setBlock(new BlockPos(4, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 2, 2), Blocks.POWDER_SNOW);
        final Vec3 climbing =
                Vec3.upFromBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)), 0.5D);
        final Vec3 sunk = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 2)));
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
            for (Vec3 standing : List.of(climbing, sunk)) {
                // From above, scaffolding and (in leather boots) powder snow are solid to the
                // player where they stand now, but not at the target.
                player.teleportTo(standing.x() + 20.0D, standing.y() + 10.0D, standing.z());
                helper.assertTrue(
                        teleport(helper, player, standing) == 1
                                && player.position().equals(standing),
                        "A target at "
                                + standing
                                + " must work from above it, landed on "
                                + player.position());
            }
        }
        helper.succeed();
    }

    public static void dangerousOrObstructedTargetsDoNotMoveThePlayer(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos lava = new BlockPos(2, 1, 2);
        helper.setBlock(lava, Blocks.LAVA);
        final BlockPos water = new BlockPos(2, 1, 5);
        helper.setBlock(water, Blocks.WATER);
        final BlockPos buried = new BlockPos(5, 1, 2);
        helper.setBlock(buried, Blocks.STONE);
        final BlockPos bottom = helper.absolutePos(new BlockPos(5, 1, 2)).atY(level.getMinY());
        final BlockPos gap = new BlockPos(5, 1, 5);
        helper.setBlock(gap.above(), Blocks.STONE);
        final BlockPos overVoid = helper.absolutePos(gap).offset(2_000, 0, 2_000);
        level.getChunk(overVoid);
        for (int y = level.getMinY(); y <= overVoid.getY(); y++) {
            level.setBlockAndUpdate(overVoid.atY(y), Blocks.AIR.defaultBlockState());
        }
        final Map<Vec3, String> refused =
                Map.of(
                        Vec3.atBottomCenterOf(helper.absolutePos(lava)), "in lava",
                        Vec3.atBottomCenterOf(overVoid), "over the void",
                        Vec3.atBottomCenterOf(helper.absolutePos(buried)), "obstructed",
                        Vec3.atBottomCenterOf(bottom), "obstructed",
                        Vec3.atBottomCenterOf(bottom.below(5)), "outside the build height");
        try (GameTestPlayer joined = GameTestPlayer.join(helper, "TeleDangerous")) {
            final ServerPlayer player = joined.player();
            joined.moveTo(helper, new BlockPos(7, 1, 7));
            final Vec3 before = player.position();
            refused.forEach(
                    (target, reason) -> {
                        joined.clearMessages();
                        helper.assertTrue(
                                teleport(helper, player, target) == 0
                                        && player.position().equals(before),
                                "A target that is " + reason + " must not move the player");
                        helper.assertTrue(
                                joined.messageTexts()
                                        .equals(
                                                List.of(
                                                        reason.startsWith("outside")
                                                                ? refused(reason)
                                                                : refused(reason) + FORCE_HINT)),
                                "The player must be told why, got " + joined.messageTexts());
                    });
            for (BlockPos allowed : List.of(water, gap)) {
                helper.assertTrue(
                        teleport(helper, player, Vec3.atBottomCenterOf(helper.absolutePos(allowed)))
                                == 1,
                        "Water and a gap the player can crawl into must work: " + allowed);
            }
        }
        helper.succeed();
    }

    public static void theSameRequestAgainForcesARefusedTargetOnce(final GameTestHelper helper) {
        final BlockPos lavaBlock = new BlockPos(2, 1, 2);
        helper.setBlock(lavaBlock, Blocks.LAVA);
        final BlockPos filledBlock = new BlockPos(5, 1, 2);
        helper.setBlock(filledBlock, Blocks.STONE);
        final Vec3 lava = Vec3.atBottomCenterOf(helper.absolutePos(lavaBlock));
        final Vec3 filled = Vec3.atBottomCenterOf(helper.absolutePos(filledBlock));
        try (GameTestPlayer first = GameTestPlayer.join(helper, "ForceFirst");
                GameTestPlayer second = GameTestPlayer.join(helper, "ForceSecond")) {
            first.moveTo(helper, new BlockPos(7, 1, 7));
            final Map<Vec3, String> reasons = Map.of(lava, "in lava", filled, "obstructed");
            reasons.forEach(
                    (target, reason) -> {
                        expect(helper, first, target, refused(reason) + FORCE_HINT);
                        expect(helper, second, target, refused(reason) + FORCE_HINT);
                        expect(helper, first, target, ARRIVED);
                        helper.assertTrue(
                                first.player().position().equals(target),
                                "A forced teleport must use the exact spot");
                        expect(helper, first, target, refused(reason) + FORCE_HINT);
                    });
            // The spot moved after the warning.
            expect(helper, second, lava.add(0.1D, 0.0D, 0.0D), refused("in lava") + FORCE_HINT);
            // The danger changed after the warning.
            helper.setBlock(filledBlock, Blocks.LAVA);
            expect(helper, second, filled, refused("in lava") + FORCE_HINT);

            final ServerLevel level = helper.getLevel();
            final double beyondBorder = level.getWorldBorder().getMaxX() + 10.0D;
            final Map<Vec3, String> never =
                    Map.of(
                            lava.with(Direction.Axis.Y, level.getMinY() - 5.0D),
                            "outside the build height",
                            lava.with(Direction.Axis.X, beyondBorder),
                            "outside the world border");
            level.getChunk(BlockPos.containing(lava.with(Direction.Axis.X, beyondBorder)));
            final BlockPos highest = helper.absolutePos(filledBlock).atY(level.getMaxY());
            level.setBlockAndUpdate(highest, Blocks.STONE.defaultBlockState());
            expect(helper, first, Vec3.atBottomCenterOf(highest.above()), ARRIVED);
            level.removeBlock(highest, false);
            never.forEach(
                    (target, reason) -> {
                        for (int request = 1; request <= 3; request++) {
                            expect(helper, first, target, refused(reason));
                        }
                    });
        }
        helper.succeed();
    }

    public static void aWarningIsOverAfterThirtySeconds(final GameTestHelper helper) {
        final BlockPos lavaBlock = new BlockPos(2, 1, 2);
        helper.setBlock(lavaBlock, Blocks.LAVA);
        final Vec3 early = Vec3.atBottomCenterOf(helper.absolutePos(lavaBlock));
        final Vec3 late = early.add(0.1D, 0.0D, 0.0D);
        // Closed at the end of the last step, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.mock(helper);
        joined.moveTo(helper, new BlockPos(7, 1, 7));
        for (Vec3 target : List.of(early, late)) {
            expect(helper, joined, target, refused("in lava") + FORCE_HINT);
        }
        helper.startSequence()
                .thenIdle(590)
                .thenExecute(() -> expect(helper, joined, early, ARRIVED))
                .thenIdle(20)
                .thenExecute(() -> expect(helper, joined, late, refused("in lava") + FORCE_HINT))
                .thenExecute(joined::close)
                .thenSucceed();
    }

    public static void anAnswerBeforeTheWarningForcesNothing(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final assertion, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "ForceEarly");
        final ServerPlayer player = joined.player();
        joined.moveTo(helper, new BlockPos(5, 1, 5));
        final ChunkPos far = farChunk(helper, 56_000);
        helper.assertTrue(!isFull(level, far), "The chunk must not be loaded before the test");
        // Inside the ground of the flat GameTest world.
        final Vec3 target = middleOf(far).with(Direction.Axis.Y, level.getMinY());
        final Vec3 before = player.position();
        joined.clearMessages();
        for (int request = 1; request <= 2; request++) {
            teleport(helper, player, target);
        }
        final long started = System.nanoTime();
        helper.succeedWhen(
                () -> {
                    assertStillLoading(helper, started);
                    helper.assertTrue(
                            joined.messageTexts().stream()
                                            .filter((refused("obstructed") + FORCE_HINT)::equals)
                                            .count()
                                    == 2,
                            "Both requests must be warned, got " + joined.messageTexts());
                    helper.assertTrue(
                            player.position().equals(before), "Neither request may force");
                    joined.close();
                });
    }

    private static String refused(final String reason) {
        return "[TeleportTest] Could not teleport to the test spot because it is " + reason + ".";
    }

    private static void expect(
            final GameTestHelper helper,
            final GameTestPlayer player,
            final Vec3 target,
            final String answer) {
        player.clearMessages();
        final int result = teleport(helper, player.player(), target);
        helper.assertTrue(
                player.messageTexts().equals(List.of(answer))
                        && result == (answer.equals(ARRIVED) ? 1 : 0),
                "Expected \"" + answer + "\", got " + result + " " + player.messageTexts());
    }

    public static void lavaTouchedOrFallenIntoIsRefused(final GameTestHelper helper) {
        helper.setBlock(new BlockPos(3, 1, 1), Blocks.LAVA);
        helper.setBlock(new BlockPos(1, 1, 4), Blocks.LAVA);
        helper.setBlock(new BlockPos(1, 3, 4), Blocks.COBWEB);
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.LAVA);
        helper.setBlock(new BlockPos(4, 1, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 2, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(6, 1, 1), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(7, 1, 1), Blocks.LAVA);
        helper.setBlock(new BlockPos(1, 1, 7), Blocks.LAVA);
        helper.setBlock(new BlockPos(1, 3, 7), Blocks.LADDER);
        helper.setBlock(new BlockPos(6, 1, 6), Blocks.WATER);
        helper.setBlock(new BlockPos(7, 1, 7), Blocks.LAVA);
        helper.setBlock(new BlockPos(6, 1, 7), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(7, 1, 6), Blocks.STONE_SLAB);
        final Map<Vec3, Integer> results =
                Map.of(
                        helper.absoluteVec(new Vec3(2.8D, 1.0D, 1.5D)), 0,
                        helper.absoluteVec(new Vec3(1.5D, 3.0D, 4.5D)), 0,
                        helper.absoluteVec(new Vec3(6.8D, 1.5D, 1.5D)), 0,
                        helper.absoluteVec(new Vec3(6.8D, 3.0D, 1.5D)), 0,
                        helper.absoluteVec(new Vec3(7.0D, 3.0D, 7.0D)), 0,
                        helper.absoluteVec(new Vec3(1.5D, 3.0D, 7.5D)), 0,
                        helper.absoluteVec(new Vec3(4.9D, 3.0D, 4.5D)), 1);
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            results.forEach(
                    (target, result) ->
                            helper.assertTrue(
                                    teleport(helper, mock.player(), target) == result,
                                    "Beside lava, on or above a slab beside it, in a cobweb or"
                                            + " ladder above it, and above water beside it must be"
                                            + " refused, the edge of a full block must not: "
                                            + target));
        }
        helper.succeed();
    }

    public static void aRespawnTargetIsRefusedOnlyForDanger(final GameTestHelper helper) {
        checkDrops(helper);
        final BlockPos lava = new BlockPos(2, 1, 2);
        helper.setBlock(lava, Blocks.LAVA);
        final BlockPos buried = new BlockPos(5, 1, 2);
        helper.setBlock(buried, Blocks.STONE);
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            for (BlockPos block : List.of(lava, buried)) {
                final Vec3 target = Vec3.atBottomCenterOf(helper.absolutePos(block));
                helper.assertTrue(
                        SafeTeleport.teleportToRespawn(
                                        FEEDBACK,
                                        player,
                                        TeleportTarget.at(helper.getLevel(), target, 0.0F, 0.0F),
                                        "the test spot")
                                == (block == lava ? 0 : 1),
                        "Vanilla's own respawn position is refused in lava and not for its room: "
                                + block);
            }
        }
        helper.succeed();
    }

    private static void checkDrops(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos base = new BlockPos(3, 0, 3);
        helper.setBlock(base, Blocks.STONE);
        final Vec3 ground = Vec3.atBottomCenterOf(helper.absolutePos(base.above()));
        final Vec3 high = ground.add(0, 5, 0);
        final TeleportTarget respawn = TeleportTarget.at(level, high, 0, 0);
        final boolean original = level.getGameRules().get(GameRules.FALL_DAMAGE);
        try (GameTestPlayer joined = GameTestPlayer.mock(helper, GameType.SURVIVAL)) {
            level.getGameRules().set(GameRules.FALL_DAMAGE, true, level.getServer());
            final ServerPlayer player = joined.player();
            final Vec3 before = player.position();
            player.fallDistance = 12;
            player.setIgnoreFallDamageFromCurrentImpulse(true, before);
            final var arrival = player.getBoundingBox().move(ground.subtract(before));
            helper.assertTrue(
                    !SafeTeleport.dropHurts(level, player, arrival, ground.y, true)
                            && SafeTeleport.dropHurts(level, player, arrival, ground.y, false)
                            && player.position().equals(before)
                            && player.fallDistance == 12
                            && player.isIgnoringFallDamageFromCurrentImpulse(),
                    "Checking the same floor with and without the previous fall must not move or reset the player");
            expect(helper, joined, high, refused("above a dangerous drop") + FORCE_HINT);
            helper.assertTrue(
                    player.position().equals(before) && player.fallDistance == 12,
                    "Refusal must leave the player and their fall alone");
            expect(helper, joined, high, ARRIVED);
            helper.assertTrue(
                    player.position().equals(high)
                            && player.fallDistance == 0
                            && !player.isIgnoringFallDamageFromCurrentImpulse(),
                    "Repeating must force the drop and reset the previous fall");
            player.fallDistance = 12;
            player.setIgnoreFallDamageFromCurrentImpulse(true, high);
            final TeleportTarget safe = TeleportTarget.at(level, ground, 0, 0);
            helper.assertTrue(
                    SafeTeleport.teleport(FEEDBACK, player, safe, "home", false) == 1
                            && player.fallDistance == 12
                            && player.isIgnoringFallDamageFromCurrentImpulse(),
                    "A mod can keep the previous fall");
            helper.assertTrue(
                    SafeTeleport.teleportToRespawn(FEEDBACK, player, respawn, "bed") == 0,
                    "A respawn above a harmful drop must be refused too");
            level.getGameRules().set(GameRules.FALL_DAMAGE, false, level.getServer());
            helper.assertTrue(
                    SafeTeleport.teleportToRespawn(FEEDBACK, player, respawn, "spawn", false) == 1
                            && player.fallDistance == 12,
                    "With damage off a respawn may keep the fall");
            level.getGameRules().set(GameRules.FALL_DAMAGE, true, level.getServer());
            expect(helper, joined, ground.add(0, 3, 0), ARRIVED);
            helper.setBlock(base, Blocks.SLIME_BLOCK);
            expect(helper, joined, high, ARRIVED);
            helper.setBlock(base.above(), Blocks.CARPET.pick(DyeColor.WHITE));
            expect(helper, joined, high, ARRIVED);
            helper.setBlock(base.above(), Blocks.AIR);
            helper.setBlock(base, Blocks.POWDER_SNOW);
            expect(helper, joined, high, ARRIVED);
            helper.setBlock(base.above(), Blocks.CARPET.pick(DyeColor.WHITE));
            expect(helper, joined, high, ARRIVED);
            helper.setBlock(base.above(), Blocks.AIR);
            helper.setBlock(base, Blocks.BED.pick(DyeColor.RED));
            expect(helper, joined, high, ARRIVED);
            helper.setBlock(base, Blocks.HAY_BLOCK);
            expect(helper, joined, high, ARRIVED);
            final Vec3 edge = high.add(0.5, 0, 0);
            helper.setBlock(base.east(), Blocks.STONE);
            expect(helper, joined, edge, refused("above a dangerous drop") + FORCE_HINT);
            helper.setBlock(base, Blocks.STONE);
            helper.setBlock(base.east(), Blocks.HAY_BLOCK);
            expect(
                    helper,
                    joined,
                    high.add(0.3, 0, 0),
                    refused("above a dangerous drop") + FORCE_HINT);
            expect(helper, joined, edge, ARRIVED);
            helper.setBlock(base.east(), Blocks.STONE);
            helper.setBlock(base.above(), Blocks.POINTED_DRIPSTONE);
            expect(
                    helper,
                    joined,
                    ground.add(0, 3, 0),
                    refused("above a dangerous drop") + FORCE_HINT);
            helper.setBlock(
                    base.above(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 7));
            helper.setBlock(base.above().east(), Blocks.STONE_SLAB);
            expect(
                    helper,
                    joined,
                    high.add(0.4, 0, 0),
                    refused("above a dangerous drop") + FORCE_HINT);
            helper.setBlock(base.above().east(), Blocks.AIR);
            helper.setBlock(base.above(), Blocks.AIR);
            helper.setBlock(base.above(5), Blocks.COBWEB);
            expect(helper, joined, high, refused("above a dangerous drop") + FORCE_HINT);
            helper.setBlock(base.above(5), Blocks.AIR);
            helper.setBlock(base.above(), Blocks.COBWEB);
            expect(helper, joined, high.add(0.1, 0, 0), ARRIVED);
            for (int y = 1; y <= 3; y++) {
                helper.setBlock(base.above(y), Blocks.WATER);
            }
            expect(helper, joined, high.add(-0.1, 0, 0), ARRIVED);
        } finally {
            level.getGameRules().set(GameRules.FALL_DAMAGE, original, level.getServer());
        }
    }

    public static void twoRequestsForAnUnloadedTargetBothWaitForTheLoad(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final assertion, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "TeleTwice");
        final ServerPlayer player = joined.player();
        joined.moveTo(helper, new BlockPos(5, 1, 5));
        final ChunkPos far = farChunk(helper, 48_000);
        helper.assertTrue(!isFull(level, far), "The chunk must not be loaded before the test");
        // The GameTest world is flat (WorldPresets.FLAT_ALL_DIMENSIONS, GameTestServer.java:122),
        // so the surface of a chunk far away is at the surface height here.
        final BlockPos here = player.blockPosition();
        final Vec3 target =
                middleOf(far)
                        .with(
                                Direction.Axis.Y,
                                level.getHeight(
                                        Heightmap.Types.MOTION_BLOCKING, here.getX(), here.getZ()));
        final Vec3 before = player.position();
        joined.clearMessages();
        for (int request = 1; request <= 2; request++) {
            helper.assertTrue(
                    teleport(helper, player, target) == 1,
                    "A target in a chunk nobody loaded must be accepted, request " + request);
            helper.assertTrue(
                    !isFull(level, far) && player.position().equals(before),
                    "Request "
                            + request
                            + " must neither load the chunk on the server thread nor"
                            + " move the player before it is loaded");
        }
        final String loading = "[TeleportTest] Loading the test spot...";
        helper.assertTrue(
                joined.messageTexts().equals(List.of(loading, loading)),
                "Each request must say once that it is loading, got " + joined.messageTexts());
        final long started = System.nanoTime();
        helper.succeedWhen(
                () -> {
                    final boolean arrived =
                            player.position().equals(target)
                                    && joined.received(
                                            "[TeleportTest] Teleported to the test spot.");
                    if (System.nanoTime() - started > LOAD_TIMEOUT_NANOS) {
                        helper.fail(
                                "Not arrived within 2 min: at %s instead of %s, chunk full %s, told %s"
                                        .formatted(
                                                player.position(),
                                                target,
                                                isFull(level, far),
                                                joined.messageTexts()));
                    }
                    helper.assertTrue(arrived, "The player must arrive and be told");
                    joined.close();
                });
    }

    private static int teleport(
            final GameTestHelper helper, final ServerPlayer player, final Vec3 target) {
        return SafeTeleport.teleport(
                FEEDBACK,
                player,
                TeleportTarget.at(helper.getLevel(), target, 0.0F, 0.0F),
                "the test spot");
    }
}
