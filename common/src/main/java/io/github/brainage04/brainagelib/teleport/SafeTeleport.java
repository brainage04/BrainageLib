package io.github.brainage04.brainagelib.teleport;

import com.mojang.datafixers.util.Either;
import io.github.brainage04.brainagelib.BrainageLib;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.FluidIds;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Refuses lava, the void, harmful drops and blocked destinations. The answer goes to the player
 * through the mod's {@link ModFeedback}. A player who asks for the same refused spot again within
 * {@link #FORCE_SECONDS} seconds is taken there anyway. Server thread only.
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

    /** How long a player may answer a warning by asking for the same spot again. */
    private static final int FORCE_SECONDS = 30;

    private static final Map<MinecraftServer, Map<Request, Warning>> WARNINGS = new WeakHashMap<>();

    // These fallOn overrides expose no damage getters (HayBlock.java:18, HoneyBlock.java:51,
    // PointedDripstoneBlock.java:54-58).
    private static final float SOFT_LANDING = 0.2F;
    private static final double TIP_EXTRA_DISTANCE = 2.5D;
    private static final float TIP_DAMAGE = 2.0F;
    private static final double SLOW_FALLING_GRAVITY_CAP = 0.01;

    // Entity.java:708 and 1081-1082 use different depths for support and fallOn.
    private static final double SUPPORT_DEPTH = 1.0E-6D;
    private static final float EFFECT_DEPTH = 0.2F;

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
        return teleport(feedback, player, target, label, true);
    }

    /** Set {@code resetFall} to false to keep the player's fall as /tp does. */
    public static int teleport(
            final ModFeedback feedback,
            final ServerPlayer player,
            final TeleportTarget target,
            final String label,
            final boolean resetFall) {
        final String accepted = takeWarning(player, target, label);
        final Vec3 nearby = target.withoutWorld();
        if (isLoaded(target.level(), chunksUnder(player, nearby))) {
            return arrive(feedback, player, target, label, true, resetFall, accepted);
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
                () -> arrive(feedback, player, target, label, true, resetFall, accepted));
        return 1;
    }

    /**
     * Teleports {@code player} to a spot in a loaded chunk where vanilla already found room to
     * stand, such as a respawn position. This skips only the room check.
     *
     * @return 1 when the player arrived, 0 when the target was refused
     */
    public static int teleportToRespawn(
            final ModFeedback feedback,
            final ServerPlayer player,
            final TeleportTarget target,
            final String label) {
        return teleportToRespawn(feedback, player, target, label, true);
    }

    /** Set {@code resetFall} to false to keep the player's fall as /tp does. */
    public static int teleportToRespawn(
            final ModFeedback feedback,
            final ServerPlayer player,
            final TeleportTarget target,
            final String label,
            final boolean resetFall) {
        return arrive(
                feedback,
                player,
                target,
                label,
                false,
                resetFall,
                takeWarning(player, target, label));
    }

    private static int arrive(
            final ModFeedback feedback,
            final ServerPlayer player,
            final TeleportTarget target,
            final String label,
            final boolean checkRoom,
            final boolean resetFall,
            final @Nullable String accepted) {
        final Vec3 landing = target.landing();
        final String refusal =
                checkRoom && !fits(target.level(), player, landing)
                        ? "obstructed"
                        : dangerAt(target.level(), player, landing);
        if (refusal != null) {
            final String outside = notForceable(target.level(), player, landing);
            if (outside != null) {
                feedback.error(
                        player, "Could not teleport to %s because it is %s.", label, outside);
                return 0;
            }
            if (!refusal.equals(accepted)) {
                warn(player, target, label, refusal);
                feedback.error(
                        player,
                        "Could not teleport to %s because it is %s. Run the command again within %d"
                                + " seconds to teleport anyway.",
                        label,
                        refusal,
                        FORCE_SECONDS);
                return 0;
            }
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
        if (resetFall) {
            resetFall(player);
        }
        feedback.success(player, "Teleported to %s.", label);
        return 1;
    }

    /** Clears the previous fall and its impulse protection after a successful arrival. */
    public static void resetFall(final ServerPlayer player) {
        player.resetFallDistance();
        player.resetCurrentImpulseContext();
    }

    /**
     * Takes back the warning this request answers, so that it counts once, and returns the danger
     * it named. It is taken when the player asks and not after the chunk has loaded: an answer sent
     * before the warning was shown is none.
     */
    private static @Nullable String takeWarning(
            final ServerPlayer player, final TeleportTarget target, final String label) {
        final MinecraftServer server = target.level().getServer();
        final Map<Request, Warning> warnings = WARNINGS.get(server);
        final Warning warning =
                warnings == null ? null : warnings.remove(Request.of(player, target, label));
        return warning == null || warning.isOver(server.getTickCount()) ? null : warning.danger();
    }

    private static void warn(
            final ServerPlayer player,
            final TeleportTarget target,
            final String label,
            final String danger) {
        final MinecraftServer server = target.level().getServer();
        final int now = server.getTickCount();
        final Map<Request, Warning> warnings =
                WARNINGS.computeIfAbsent(server, ignored -> new HashMap<>());
        warnings.values().removeIf(warning -> warning.isOver(now));
        warnings.put(Request.of(player, target, label), new Warning(danger, now));
    }

    /**
     * Why a refused {@code landing} cannot be forced, or null. A safe one needs no force: a player
     * may stand on the highest block, which is just above the build height.
     */
    private static @Nullable String notForceable(
            final ServerLevel level, final ServerPlayer player, final Vec3 landing) {
        if (!level.getWorldBorder()
                .isWithinBounds(player.getLocalBoundsForPose(Pose.STANDING).move(landing))) {
            return "outside the world border";
        }
        return level.isInsideBuildHeight(Mth.floor(landing.y()))
                ? null
                : "outside the build height";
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
                                } else if (player.hasDisconnected()
                                        || level.getServer()
                                                        .getPlayerList()
                                                        .getPlayer(player.getUUID())
                                                != player) {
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

    private static @Nullable String dangerAt(
            final ServerLevel level, final ServerPlayer player, final Vec3 landing) {
        final AABB arrival = player.getLocalBoundsForPose(Pose.STANDING).move(landing);
        final AABB body = arrival.deflate(Shapes.EPSILON);
        final double toVoid = level.getMinY() - body.minY;
        if (toVoid > 0.0D) {
            return "over the void";
        }
        final CollisionContext context = CollisionContext.positionContext(landing.y());
        final double fall =
                Shapes.collide(
                        Direction.Axis.Y,
                        body,
                        level.getBlockCollisionsFromContext(
                                context, body.expandTowards(0.0D, toVoid, 0.0D)),
                        toVoid);
        final double floor = body.minY + fall;
        boolean water = false;
        for (BlockPos pos : BlockPos.betweenClosed(body.expandTowards(0.0D, fall, 0.0D))) {
            final BlockState state = level.getBlockState(pos);
            final FluidState fluid = state.getFluidState();
            if (fluid.is(FluidIds.LAVA) && pos.getY() + fluid.getHeight(level, pos) > floor) {
                return "in lava";
            }
            water |= fluid.is(FluidIds.WATER) && pos.getY() + fluid.getHeight(level, pos) > floor;
        }
        if (fall <= toVoid) {
            return water ? null : "over the void";
        }
        // Saved spots are judged from rest, even if the caller elects to keep the previous fall.
        return dropHurts(level, player, arrival, floor, true, context)
                ? "above a dangerous drop"
                : null;
    }

    /**
     * Checks fall damage without moving or messaging the player. Supply their destination bounds
     * and the height of the first support below them, which may be an entity. A floor below the
     * world's minimum means a drop into the void. The caller checks other hazards and loads chunks.
     * Set {@code resetFall} to false to include the player's current fall distance.
     */
    public static boolean dropHurts(
            final ServerLevel level,
            final ServerPlayer player,
            final AABB arrival,
            final double floor,
            final boolean resetFall) {
        return dropHurts(level, player, arrival, floor, resetFall, CollisionContext.of(player));
    }

    // Use the same collision context that found the floor. A player in leather boots can
    // stand on powder snow, but a position-only search for a saved spot sees no support there.
    private static boolean dropHurts(
            final ServerLevel level,
            final ServerPlayer player,
            final AABB arrival,
            final double floor,
            final boolean resetFall,
            final CollisionContext context) {
        final MobEffectInstance levitation = player.getEffect(MobEffects.LEVITATION);
        if (levitation != null && levitation.isInfiniteDuration()) {
            return false;
        }
        if (floor < level.getMinY()) {
            return true;
        }
        final MobEffectInstance slow = player.getEffect(MobEffects.SLOW_FALLING);
        if (player.getAbilities().mayfly
                || player.is(EntityTypeTags.FALL_DAMAGE_IMMUNE)
                || !level.getGameRules().get(GameRules.FALL_DAMAGE)
                || (slow != null && slow.isInfiniteDuration())) {
            return false;
        }
        final double drop = arrival.minY - floor;
        double distance = drop + (resetFall ? 0.0 : player.fallDistance);
        if (distance <= 0.0) {
            return false;
        }
        final Vec3 landing = arrival.getBottomCenter();
        // Only the fall below the lowest reset counts. The movement ray ends at the floor,
        // so a tagged block we stand on rather than fall through must not reset the fall.
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(floor + Shapes.EPSILON); y < arrival.minY; y++) {
            pos.set(landing.x(), y, landing.z());
            final BlockState state = level.getBlockState(pos);
            final FluidState fluid = state.getFluidState();
            if (state.is(BlockTags.FALL_DAMAGE_RESETTING)
                    || state.getBlock() instanceof PowderSnowBlock
                    || fluid.is(FluidIds.WATER) && y + fluid.getHeight(level, pos) > floor) {
                distance = y - floor;
                break;
            }
        }
        if (slow != null) {
            distance = Math.min(distance, countedFall(player, slow, drop));
        }
        return distance > 0.0
                && hurts(
                        player,
                        supportAt(level, arrival.deflate(Shapes.EPSILON), context, floor),
                        distance);
    }

    /**
     * Slow Falling resets the fall each tick. Starting at rest, count only the distance left when
     * it expires, allowing one uncertain tick and counting its last step in full. This models game
     * ticks, not network delay (LivingEntity.java:518-520, 2409, 2450-2476, 3119).
     */
    private static double countedFall(
            final ServerPlayer player, final MobEffectInstance slow, final double drop) {
        final double gravity = player.getAttributeValue(Attributes.GRAVITY);
        if (gravity <= 0.0) {
            return drop;
        }
        final float drag =
                Math.clamp(
                        1.0F
                                - (1.0F - LivingEntity.BASE_VERTICAL_AIR_DRAG)
                                        * (float)
                                                player.getAttributeValue(
                                                        Attributes.AIR_DRAG_MODIFIER),
                        0.0F,
                        1.0F);
        final int slowTicks = slow.getDuration() - 1;
        double fallen = 0.0;
        double speed = 0.0;
        for (int tick = 0; tick < slowTicks - 1 && fallen + speed < drop; tick++) {
            fallen += speed;
            speed = (speed + Math.min(gravity, SLOW_FALLING_GRAVITY_CAP)) * drag;
        }
        return drop - fallen;
    }

    // CollisionGetter.findSupportingBlock ranks ties from the player's old position
    // (CollisionGetter.java:138-153). Rank them from the destination instead.
    private static BlockState supportAt(
            final ServerLevel level,
            final AABB body,
            final CollisionContext context,
            final double floor) {
        final AABB face = body.setMinY(floor - SUPPORT_DEPTH).setMaxY(floor);
        final BlockCollisions<BlockPos> supports =
                new BlockCollisions<>(level, context, face, false, (pos, shape) -> pos);
        final Vec3 feet = body.getBottomCenter().with(Direction.Axis.Y, floor);
        BlockPos nearest = null;
        double best = Double.POSITIVE_INFINITY;
        while (supports.hasNext()) {
            final BlockPos pos = supports.next();
            final double distance = pos.distToCenterSqr(feet);
            if (nearest == null
                    || distance < best
                    || distance == best && pos.compareTo(nearest) > 0) {
                nearest = pos.immutable();
                best = distance;
            }
        }
        return nearest == null
                ? Blocks.AIR.defaultBlockState()
                : level.getBlockState(nearest.atY(Mth.floor(floor - EFFECT_DEPTH)));
    }

    private static boolean hurts(
            final ServerPlayer player, final BlockState state, final double distance) {
        final Block block = state.getBlock();
        if (block instanceof SlimeBlock || block instanceof PowderSnowBlock) {
            return false;
        }
        if (block instanceof PointedDripstoneBlock
                && state.getValue(SpeleothemBlock.TIP_DIRECTION) == Direction.UP
                && state.getValue(SpeleothemBlock.THICKNESS) == SpeleothemThickness.TIP) {
            return player.calculateFallDamage(distance + TIP_EXTRA_DISTANCE, TIP_DAMAGE) > 0;
        }
        if (block instanceof HayBlock || block instanceof HoneyBlock) {
            return player.calculateFallDamage(distance, SOFT_LANDING) > 0;
        }
        return player.calculateFallDamage(
                        distance * (1.0F - block.getFallDistanceReduction()), 1.0F)
                > 0;
    }

    /** One player's request for one spot. The level is named, since keeping it would leak it. */
    private record Request(
            UUID player,
            ResourceKey<Level> dimension,
            Either<Vec3, BlockPos> position,
            float yaw,
            float pitch,
            String label) {
        private static Request of(
                final ServerPlayer player, final TeleportTarget target, final String label) {
            return new Request(
                    player.getUUID(),
                    target.level().dimension(),
                    target.position(),
                    target.yaw(),
                    target.pitch(),
                    label);
        }
    }

    private record Warning(String danger, int tick) {
        private boolean isOver(final int now) {
            return now - this.tick > FORCE_SECONDS * SharedConstants.TICKS_PER_SECOND;
        }
    }
}
