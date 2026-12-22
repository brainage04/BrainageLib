package io.github.brainage04.brainagelib.teleport;

import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Teleports a player to a saved spot unless it is in lava, over the void or built over. The answer
 * goes to the player through the mod's {@link ModFeedback}. Server thread only.
 */
public final class SafeTeleport {
    /**
     * How many pending teleports hold a ticket on each chunk. Tickets of one type and level are a
     * single entry (TicketStorage.java:147-156, 223-240), so giving back the ticket when one
     * teleport ends would take it away from another teleport still waiting on the same chunk. A
     * level that is gone takes its counts with it.
     */
    private static final Map<ServerLevel, Map<ChunkPos, Integer>> TICKETS = new WeakHashMap<>();

    /** How many times a teleport loads its chunks before it gives up on them staying loaded. */
    private static final int LOAD_ATTEMPTS = 3;

    private SafeTeleport() {}

    /**
     * Teleports {@code player} to {@code target}, called {@code label} in the messages. A target in
     * a chunk that is not loaded is loaded off the server thread first, and the player arrives or
     * is told why not a few ticks later.
     *
     * @return 1 when the player arrived or the chunk is loading, 0 when the target was refused
     */
    public static int teleport(
            final ModFeedback feedback,
            final ServerPlayer player,
            final TeleportTarget target,
            final String label) {
        final Vec3 nearby = target.withoutWorld();
        if (isLoaded(target.level(), chunksUnder(player, nearby))) {
            return arrive(feedback, player, target, label, true);
        }
        // The checks in arrive read blocks, which would generate the chunk on the server thread. A
        // ticket loads it off the server thread, as vanilla's own spawn search does for a chunk it
        // must inspect (PlayerSpawnFinder.java:114-121).
        feedback.neutral(player, "Loading %s...", label);
        loadThenArrive(
                feedback,
                player,
                target.level(),
                nearby,
                label,
                1,
                () -> arrive(feedback, player, target, label, true));
        return 1;
    }

    /**
     * Teleports {@code player} to a spot in a loaded chunk where vanilla already found room to
     * stand, such as a respawn position. Only lava and the void are refused.
     *
     * @return 1 when the player arrived, 0 when the target was refused
     */
    public static int teleportToRespawn(
            final ModFeedback feedback,
            final ServerPlayer player,
            final TeleportTarget target,
            final String label) {
        return arrive(feedback, player, target, label, false);
    }

    private static int arrive(
            final ModFeedback feedback,
            final ServerPlayer player,
            final TeleportTarget target,
            final String label,
            final boolean checkRoom) {
        final Vec3 landing = target.landing();
        String refusal = dangerAt(target.level(), player, landing);
        if (refusal == null && checkRoom && !fits(target.level(), player, landing)) {
            refusal = "obstructed";
        }
        if (refusal != null) {
            feedback.error(player, "Could not teleport to %s because it is %s.", label, refusal);
            return 0;
        }
        if (!player.teleportTo(
                target.level(),
                landing.x(),
                landing.y(),
                landing.z(),
                Set.of(),
                target.yaw(),
                target.pitch(),
                false)) {
            feedback.error(player, "Could not teleport to %s.", label);
            return 0;
        }
        feedback.success(player, "Teleported to %s.", label);
        return 1;
    }

    /**
     * Loads every chunk under the standing box at {@code nearby}, then runs {@code arrive} once
     * they are all full, unless the player has left by then. Package private for the GameTests.
     */
    static void loadThenArrive(
            final ModFeedback feedback,
            final ServerPlayer player,
            final ServerLevel level,
            final Vec3 nearby,
            final String label,
            final int attempt,
            final Runnable arrive) {
        final List<ChunkPos> chunks = chunksUnder(player, nearby);
        load(level, chunks)
                .whenCompleteAsync(
                        (ignored, failure) -> {
                            try {
                                if (failure != null) {
                                    feedback.error(player, "Could not teleport to %s.", label);
                                } else if (player.hasDisconnected()) {
                                    return;
                                } else if (isLoaded(level, chunks)) {
                                    arrive.run();
                                } else if (attempt < LOAD_ATTEMPTS) {
                                    // Another mod that adds and removes a PLAYER_LOADING ticket on
                                    // the same chunk shares the one ticket
                                    // (TicketStorage.java:147-156) and can take it away before this
                                    // load is done, which completes the load with an unloaded chunk
                                    // (GenerationChunkHolder.java:83-91, 164-167). The next attempt
                                    // loads every chunk again, not only the missing ones: the
                                    // release below would otherwise take the ticket off a chunk
                                    // that is still there.
                                    loadThenArrive(
                                            feedback,
                                            player,
                                            level,
                                            nearby,
                                            label,
                                            attempt + 1,
                                            arrive);
                                } else {
                                    feedback.error(
                                            player,
                                            "Could not teleport to %s because its chunk would not"
                                                    + " stay loaded.",
                                            label);
                                }
                            } catch (Throwable thrown) {
                                BrainageLib.LOGGER.error(
                                        "Could not teleport {} to {} at {} in {}",
                                        player.getScoreboardName(),
                                        label,
                                        nearby,
                                        level.dimension().identifier(),
                                        thrown);
                                feedback.error(player, "Could not teleport to %s.", label);
                            } finally {
                                release(level, chunks);
                            }
                        },
                        // Queued, never run at once: the server's executor runs a task at once on
                        // the server thread (BlockableEventLoop.java:98-105), and a load that loses
                        // its ticket completes inside DistanceManager.runAllUpdates
                        // (DistanceManager.java:76-85), which loading again would re-enter.
                        task -> level.getServer().schedule(level.getServer().wrapRunnable(task)));
    }

    private static List<ChunkPos> chunksUnder(final ServerPlayer player, final Vec3 position) {
        final AABB standing = player.getLocalBoundsForPose(Pose.STANDING).move(position);
        return ChunkPos.rangeClosed(
                        ChunkPos.containing(
                                BlockPos.containing(standing.minX, standing.minY, standing.minZ)),
                        ChunkPos.containing(
                                BlockPos.containing(standing.maxX, standing.minY, standing.maxZ)))
                .toList();
    }

    private static boolean isLoaded(final ServerLevel level, final List<ChunkPos> chunks) {
        // Not hasChunk: it is already true while another teleport's ticket is still loading the
        // chunk (ServerChunkCache.java:257-262), and reading a block there waits for the load on
        // the server thread (ServerChunkCache.java:143-172). getChunkNow answers only once the
        // chunk is full (ServerChunkCache.java:175-203).
        return chunks.stream()
                .allMatch(
                        chunk -> level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null);
    }

    /**
     * Loads {@code chunks} to full without blocking the server thread
     * (ServerChunkCache.addTicketAndLoadWithRadius, ServerChunkCache.java:479-495). PLAYER_LOADING
     * is the ticket type a player's own chunk position uses and never expires (TicketType.java:20),
     * so the load cannot be abandoned half way. SPAWN_SEARCH expires after one tick
     * (TicketType.java:18) and a chunk that is ready for saving then loses it
     * (TicketStorage.java:291-300) long before a cold chunk has generated, which leaves the future
     * pending forever. {@link #release} gives the tickets back.
     */
    static CompletableFuture<?> load(final ServerLevel level, final List<ChunkPos> chunks) {
        final Map<ChunkPos, Integer> held =
                TICKETS.computeIfAbsent(level, ignored -> new HashMap<>());
        return CompletableFuture.allOf(
                chunks.stream()
                        .map(
                                chunk -> {
                                    held.merge(chunk, 1, Integer::sum);
                                    return level.getChunkSource()
                                            .addTicketAndLoadWithRadius(
                                                    TicketType.PLAYER_LOADING, chunk, 0);
                                })
                        .toArray(CompletableFuture<?>[]::new));
    }

    /** Gives back the tickets of one {@link #load} that no other pending teleport still needs. */
    static void release(final ServerLevel level, final List<ChunkPos> chunks) {
        final Map<ChunkPos, Integer> held = TICKETS.get(level);
        for (ChunkPos chunk : chunks) {
            if (held.merge(chunk, -1, Integer::sum) == 0) {
                held.remove(chunk);
                level.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, chunk, 0);
            }
        }
    }

    /**
     * Whether the player fits at {@code landing}: vanilla's check for a passenger getting off a
     * mount (DismountHelper.canDismountTo, DismountHelper.java:42-50), block collisions and the
     * world border in any of the player's dismount poses. Liquids do not count, as in that check.
     */
    private static boolean fits(
            final ServerLevel level, final ServerPlayer player, final Vec3 landing) {
        // canDismountTo uses the player's own collision context, which shapes scaffolding and
        // powder snow by where the player stands now (ScaffoldingBlock.java:130-139,
        // PowderSnowBlock.java:116-131). A dismount happens at about that height and a teleport
        // does not, so this context judges them at the landing height. It has no entity, so powder
        // snow never collides, whatever boots the player wears.
        final CollisionContext atLanding = CollisionContext.positionContext(landing.y());
        return player.getDismountPoses().stream()
                .map(pose -> player.getLocalBoundsForPose(pose).move(landing))
                .anyMatch(
                        box ->
                                noBlockCollision(level, atLanding, box)
                                        && level.getWorldBorder().isWithinBounds(box));
    }

    private static boolean noBlockCollision(
            final ServerLevel level, final CollisionContext context, final AABB box) {
        for (VoxelShape collision : level.getBlockCollisionsFromContext(context, box)) {
            if (!collision.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * What would kill the player at {@code landing}: lava they touch there or fall into, or the
     * void when nothing holds them down to the minimum build height, or null. Vanilla's
     * /spreadplayers asks the same of the one column under a destination
     * (SpreadPlayersCommand.java:344-368). Water and climbable blocks hold a player.
     */
    private static @Nullable String dangerAt(
            final ServerLevel level, final ServerPlayer player, final Vec3 landing) {
        // Lava beside the block they stand on burns them too, so every block the body is in counts.
        final AABB body =
                player.getLocalBoundsForPose(Pose.STANDING).move(landing).deflate(Shapes.EPSILON);
        for (BlockPos pos : BlockPos.betweenClosed(body)) {
            final FluidState fluid = level.getFluidState(pos);
            if (fluid.is(FluidTags.LAVA) && pos.getY() + fluid.getHeight(level, pos) > body.minY) {
                return "in lava";
            }
        }
        // Falls with the player's full width until something holds them. A block without collision,
        // such as a cobweb or a torch, does not.
        final CollisionContext falling = CollisionContext.positionContext(landing.y());
        for (int y = Mth.floor(body.minY); y >= level.getMinY(); y--) {
            final AABB row =
                    new AABB(
                            body.minX,
                            y,
                            body.minZ,
                            body.maxX,
                            Math.min(y + 1, body.minY),
                            body.maxZ);
            if (!noBlockCollision(level, falling, row)) {
                return null;
            }
            boolean lava = false;
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            Mth.floor(body.minX),
                            y,
                            Mth.floor(body.minZ),
                            Mth.floor(body.maxX),
                            y,
                            Mth.floor(body.maxZ))) {
                final BlockState state = level.getBlockState(pos);
                if (state.getFluidState().is(FluidTags.LAVA)) {
                    lava = true;
                } else if (!state.getFluidState().isEmpty() || state.is(BlockTags.CLIMBABLE)) {
                    return null;
                }
            }
            if (lava) {
                return "in lava";
            }
        }
        return "over the void";
    }
}
