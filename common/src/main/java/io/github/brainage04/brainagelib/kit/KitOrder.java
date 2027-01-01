package io.github.brainage04.brainagelib.kit;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/// The order in which every kit fills an empty inventory: sword, axe or fishing rod, shovel or bow,
/// pickaxe, ender pearls or firework rockets, food, better food, lava, blocks, water.
public final class KitOrder {
    private static final int SWORD = 0;
    private static final int AXE_OR_ROD = 1;
    private static final int SHOVEL_OR_BOW = 2;
    private static final int PICKAXE_OR_PEARLS = 3;
    private static final int FOOD = 4;
    private static final int BEST_FOOD = 5;
    private static final int LAVA = 6;
    private static final int BLOCKS = 7;
    private static final int WATER = 8;

    /// What takes its hotbar slot only when the rod, the bow or the pickaxe leaves it free.
    private static final List<Sharing> SHARING =
            List.of(
                    new Sharing(stack -> stack.is(ItemTags.AXES), AXE_OR_ROD),
                    new Sharing(stack -> stack.is(ItemTags.SHOVELS), SHOVEL_OR_BOW),
                    new Sharing(stack -> stack.is(Items.ENDER_PEARL), PICKAXE_OR_PEARLS));

    private static final int[] FIRST_FOUR = {SWORD, AXE_OR_ROD, SHOVEL_OR_BOW, PICKAXE_OR_PEARLS};
    private static final int[] HOTBAR_FIRST =
            IntStream.range(0, Inventory.INVENTORY_SIZE).toArray();
    private static final int[] HOTBAR_LAST =
            IntStream.concat(
                            IntStream.range(Inventory.SELECTION_SIZE, Inventory.INVENTORY_SIZE),
                            IntStream.range(0, Inventory.SELECTION_SIZE))
                    .toArray();

    private static final Comparator<ItemStack> KIT_ORDER = (first, second) -> 0;
    private static final Comparator<ItemStack> LARGEST_FIRST =
            Comparator.comparingInt(ItemStack::getCount).reversed();
    private static final Comparator<ItemStack> BEST_FOOD_FIRST =
            Comparator.comparingInt(KitOrder::goodEffects)
                    .thenComparingDouble(KitOrder::saturation)
                    .reversed();

    private record Sharing(Predicate<ItemStack> wanted, int hotbarSlot) {}

    private final List<ItemStack> kit;
    private final int[] slots;
    private final boolean[] taken = new boolean[Inventory.SLOT_OFFHAND + 1];

    private KitOrder(final List<ItemStack> kit) {
        this.kit = kit;
        this.slots = new int[kit.size()];
        Arrays.fill(this.slots, Inventory.NOT_FOUND_INDEX);
    }

    /// The [Inventory] slot of each stack, or [Inventory#NOT_FOUND_INDEX] for a stack that no
    /// longer fits. The stacks themselves stay as they are.
    ///
    /// Where a kit has both, the fishing rod, the bow and the pickaxe keep their slot. The axe, the
    /// shovel and the ender pearls then take a free one of the first four, or the slot above. The
    /// first firework rockets take the pickaxe's slot when it is free.
    public static int[] slots(final List<ItemStack> kit) {
        final KitOrder order = new KitOrder(kit);
        order.place(stack -> goesIn(stack, EquipmentSlot.Type.HAND), Inventory.SLOT_OFFHAND);
        order.place(stack -> stack.is(ItemTags.SWORDS), column(SWORD));
        order.place(stack -> stack.is(Items.FISHING_ROD), column(AXE_OR_ROD));
        order.place(stack -> stack.is(Items.BOW), column(SHOVEL_OR_BOW));
        order.place(stack -> stack.is(ItemTags.PICKAXES), column(PICKAXE_OR_PEARLS));
        final List<Sharing> displaced =
                SHARING.stream()
                        .filter(sharing -> !order.placeFirst(sharing.wanted, sharing.hotbarSlot))
                        .toList();
        order.placeFirst(stack -> stack.is(Items.FIREWORK_ROCKET), PICKAXE_OR_PEARLS);
        displaced.forEach(sharing -> order.placeFirst(sharing.wanted, FIRST_FOUR));
        SHARING.forEach(sharing -> order.place(sharing.wanted, column(sharing.hotbarSlot)));
        order.placeFood();
        order.place(stack -> stack.is(Items.LAVA_BUCKET), column(LAVA));
        order.place(KitOrder::isBuildingBlock, LARGEST_FIRST, column(BLOCKS));
        order.place(stack -> stack.is(Items.WATER_BUCKET), column(WATER));
        order.place(KitOrder::staysInInventory, HOTBAR_LAST);
        order.place(stack -> true, HOTBAR_FIRST);
        return order.slots;
    }

    private void placeFood() {
        this.kit.stream()
                .filter(KitOrder::isFood)
                .min(BEST_FOOD_FIRST)
                .ifPresent(
                        best ->
                                this.place(
                                        stack -> ItemStack.isSameItemSameComponents(stack, best),
                                        column(BEST_FOOD)));
        this.place(KitOrder::isFood, BEST_FOOD_FIRST, column(FOOD));
    }

    private void place(final Predicate<ItemStack> wanted, final int... candidates) {
        this.place(wanted, KIT_ORDER, candidates);
    }

    /// Gives each stack without a slot the first free candidate, and leaves it when none is free.
    private void place(
            final Predicate<ItemStack> wanted,
            final Comparator<ItemStack> first,
            final int... candidates) {
        IntStream.range(0, this.slots.length)
                .filter(index -> this.slots[index] == Inventory.NOT_FOUND_INDEX)
                .filter(index -> wanted.test(this.kit.get(index)))
                .boxed()
                .sorted(Comparator.comparing(this.kit::get, first))
                .forEach(index -> this.slots[index] = this.take(candidates));
    }

    private boolean placeFirst(final Predicate<ItemStack> wanted, final int... candidates) {
        for (int index = 0; index < this.slots.length; index++) {
            if (this.slots[index] == Inventory.NOT_FOUND_INDEX
                    && wanted.test(this.kit.get(index))) {
                this.slots[index] = this.take(candidates);
                return this.slots[index] != Inventory.NOT_FOUND_INDEX;
            }
        }
        return false;
    }

    private int take(final int[] candidates) {
        for (final int slot : candidates) {
            if (!this.taken[slot]) {
                this.taken[slot] = true;
                return slot;
            }
        }
        return Inventory.NOT_FOUND_INDEX;
    }

    /// The hotbar slot, then the slots above it from the bottom row of the inventory up.
    private static int[] column(final int hotbarSlot) {
        final int bottomRow = Inventory.INVENTORY_SIZE - Inventory.SELECTION_SIZE;
        return IntStream.concat(
                        IntStream.of(hotbarSlot),
                        IntStream.iterate(
                                bottomRow + hotbarSlot,
                                slot -> slot >= Inventory.SELECTION_SIZE,
                                slot -> slot - Inventory.SELECTION_SIZE))
                .toArray();
    }

    private static boolean staysInInventory(final ItemStack stack) {
        return stack.is(ItemTags.ARROWS) || goesIn(stack, EquipmentSlot.Type.HUMANOID_ARMOR);
    }

    private static boolean goesIn(final ItemStack stack, final EquipmentSlot.Type type) {
        final Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        return equippable != null && equippable.slot().getType() == type;
    }

    /// A full block, except bookshelves, which stay with the enchanting table.
    private static boolean isBuildingBlock(final ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) {
            return false;
        }
        final BlockState state = item.getBlock().defaultBlockState();
        return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                && !state.is(BlockTags.ENCHANTMENT_POWER_PROVIDER);
    }

    private static boolean isFood(final ItemStack stack) {
        return stack.has(DataComponents.FOOD);
    }

    private static double saturation(final ItemStack food) {
        final FoodProperties properties = food.get(DataComponents.FOOD);
        return properties == null ? 0.0D : properties.saturation();
    }

    private static int goodEffects(final ItemStack food) {
        final Consumable consumable = food.get(DataComponents.CONSUMABLE);
        if (consumable == null) {
            return 0;
        }
        int count = 0;
        for (final ConsumeEffect effect : consumable.onConsumeEffects()) {
            if (effect instanceof ApplyStatusEffectsConsumeEffect applied) {
                for (final MobEffectInstance instance : applied.effects()) {
                    count += instance.getEffect().value().isBeneficial() ? 1 : 0;
                }
            }
        }
        return count;
    }
}
