package io.github.brainage04.brainagelib.drops;

import io.github.brainage04.brainagelib.mixin.ExperienceOrbInvokerMixin;
import java.util.ArrayList;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class DropCapture {
    private static final ThreadLocal<ArrayList<@Nullable ServerPlayer>> RECIPIENTS =
            new ThreadLocal<>();

    private static final ThreadLocal<ServerPlayer> CLICK = new ThreadLocal<>();

    private DropCapture() {}

    public static void begin(@Nullable final ServerPlayer player) {
        ArrayList<@Nullable ServerPlayer> recipients = RECIPIENTS.get();
        if (recipients == null) {
            recipients = new ArrayList<>();
            RECIPIENTS.set(recipients);
        }
        recipients.add(player);
    }

    public static void end() {
        final ArrayList<@Nullable ServerPlayer> recipients = RECIPIENTS.get();
        recipients.removeLast();
        if (recipients.isEmpty()) {
            RECIPIENTS.remove();
        }
    }

    public static <T> T credited(final ServerPlayer player, final Supplier<T> body) {
        final ServerPlayer previous = CLICK.get();
        CLICK.set(player);
        try {
            return body.get();
        } finally {
            if (previous == null) {
                CLICK.remove();
            } else {
                CLICK.set(previous);
            }
        }
    }

    public static @Nullable ServerPlayer mobKiller(final LivingEntity victim) {
        return victim.getKillCredit() instanceof ServerPlayer player ? player : null;
    }

    public static @Nullable ServerPlayer explosionCause(final ServerExplosion explosion) {
        if (explosion.getIndirectSourceEntity() instanceof ServerPlayer player) {
            return player;
        }
        if (explosion.getDamageSource().getEntity() instanceof ServerPlayer player) {
            return player;
        }
        final ServerPlayer clicked = CLICK.get();
        if (clicked == null || clicked.level() != explosion.level()) {
            return null;
        }
        CLICK.remove();
        return clicked;
    }

    public static boolean capture(final ServerLevel level, final ItemEntity itemEntity) {
        final ServerPlayer player = activePlayer(level);
        if (player == null) {
            return false;
        }

        final ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty() || !DropPolicies.accepts(player, stack)) {
            return false;
        }

        final Item item = stack.getItem();
        final int originalCount = stack.getCount();
        final Inventory inventory = player.getInventory();
        if (player.hasInfiniteMaterials()) {
            // Inventory.add clears the remainder on a stalled creative insert, even after a
            // partial merge. Only the inventory delta represents a real pickup.
            final int before = inventory.countItem(item);
            inventory.add(stack);
            stack.setCount(originalCount - (inventory.countItem(item) - before));
        } else {
            inventory.add(stack);
        }

        final int insertedCount = originalCount - stack.getCount();
        if (insertedCount > 0) {
            player.awardStat(Stats.ITEM_PICKED_UP.get(item), insertedCount);
        }
        if (stack.isEmpty()) {
            return true;
        }

        itemEntity.setPos(player.getX(), player.getY(), player.getZ());
        itemEntity.setDeltaMovement(Vec3.ZERO);
        return false;
    }

    public static boolean captureExperience(final ServerLevel level, final int amount) {
        final ServerPlayer player = activePlayer(level);
        if (player == null || amount <= 0) {
            return false;
        }

        final ExperienceOrb orb = new ExperienceOrb(level, player.position(), Vec3.ZERO, amount);
        final int remaining =
                ((ExperienceOrbInvokerMixin) orb).brainagelib$repairPlayerItems(player, amount);
        if (remaining > 0) {
            player.giveExperiencePoints(remaining);
        }
        return true;
    }

    private static @Nullable ServerPlayer activePlayer(final ServerLevel level) {
        final ArrayList<@Nullable ServerPlayer> recipients = RECIPIENTS.get();
        if (recipients == null) {
            return null;
        }

        final ServerPlayer player = recipients.getLast();
        if (player == null
                || !player.isAlive()
                || player.level() != level
                || !DropPolicies.delivers(player)) {
            return null;
        }
        return player;
    }
}
