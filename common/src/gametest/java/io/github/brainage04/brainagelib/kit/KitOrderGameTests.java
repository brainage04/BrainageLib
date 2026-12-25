package io.github.brainage04.brainagelib.kit;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/// The slot of every stack of a kit. It needs a running server, because tags load with the world.
public final class KitOrderGameTests {
    private static final int ABOVE = 3 * Inventory.SELECTION_SIZE;
    private static final int NONE = Inventory.NOT_FOUND_INDEX;

    private KitOrderGameTests() {}

    public static void everyKitFillsTheHotbarInOneOrder(final GameTestHelper helper) {
        final Map<List<ItemStack>, int[]> kits = new LinkedHashMap<>();
        // Every slot of the order once, given the wrong way round.
        kits.put(
                kit(
                        Items.WATER_BUCKET,
                        Items.COBBLESTONE,
                        Items.LAVA_BUCKET,
                        Items.GOLDEN_APPLE,
                        Items.COOKED_BEEF,
                        Items.IRON_PICKAXE,
                        Items.IRON_SHOVEL,
                        Items.IRON_AXE,
                        Items.IRON_SWORD,
                        Items.SHIELD),
                new int[] {8, 7, 6, 5, 4, 3, 2, 1, 0, Inventory.SLOT_OFFHAND});
        // The rod and the bow keep their slot, and the axe takes the free pickaxe slot.
        kits.put(
                kit(Items.IRON_AXE, Items.IRON_SWORD, Items.FISHING_ROD, Items.BOW),
                new int[] {3, 0, 1, 2});
        // Not the slot of the pearls or the shovel, which is their own.
        kits.put(
                kit(
                        Items.IRON_SWORD,
                        Items.FISHING_ROD,
                        Items.BOW,
                        Items.IRON_AXE,
                        Items.ENDER_PEARL),
                new int[] {0, 1, 2, 1 + ABOVE, 3});
        kits.put(
                kit(
                        Items.IRON_SWORD,
                        Items.FISHING_ROD,
                        Items.IRON_AXE,
                        Items.IRON_SHOVEL,
                        Items.IRON_PICKAXE),
                new int[] {0, 1, 1 + ABOVE, 2, 3});
        // A second stack goes above, and leaves the free slots to other weapons.
        kits.put(
                kit(Items.IRON_SWORD, Items.ENDER_PEARL, Items.ENDER_PEARL, Items.CROSSBOW),
                new int[] {0, 3, 3 + ABOVE, 1});
        // Without a free slot the axe, the shovel and the pearls go above their own.
        kits.put(
                kit(
                        Items.IRON_AXE,
                        Items.IRON_SHOVEL,
                        Items.ENDER_PEARL,
                        Items.IRON_SWORD,
                        Items.FISHING_ROD,
                        Items.BOW,
                        Items.IRON_PICKAXE),
                new int[] {1 + ABOVE, 2 + ABOVE, 3 + ABOVE, 0, 1, 2, 3});
        // Weapons without a slot of their own fill the free ones, and arrows and armour stay out.
        kits.put(
                kit(Items.ARROW, Items.IRON_HELMET, Items.BOW, Items.CROSSBOW, Items.TRIDENT),
                new int[] {9, 10, 2, 0, 1});
        // The only food takes the better slot, and further kinds go above the second best.
        kits.put(kit(Items.BREAD), new int[] {5});
        kits.put(
                kit(
                        Items.BREAD,
                        Items.COOKED_BEEF,
                        Items.GOLDEN_APPLE,
                        Items.ENCHANTED_GOLDEN_APPLE),
                new int[] {4 + ABOVE - Inventory.SELECTION_SIZE, 4 + ABOVE, 4, 5});
        // Rockets take the pickaxe's slot, then the free ones, and leave a pickaxe where it is.
        kits.put(
                kit(Items.CROSSBOW, Items.FIREWORK_ROCKET, Items.FIREWORK_ROCKET),
                new int[] {0, 3, 1});
        kits.put(kit(Items.FIREWORK_ROCKET, Items.IRON_PICKAXE), new int[] {0, 3});
        // Further stacks go up the same column, and anvils and bookshelves are no such blocks.
        kits.put(
                List.of(
                        new ItemStack(Items.ANVIL),
                        new ItemStack(Items.BOOKSHELF, 15),
                        new ItemStack(Items.OAK_LOG, 32),
                        new ItemStack(Items.COBBLESTONE, 64),
                        new ItemStack(Items.WATER_BUCKET),
                        new ItemStack(Items.WATER_BUCKET),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.LAVA_BUCKET)),
                new int[] {0, 1, 7 + ABOVE, 7, 8, 8 + ABOVE, 6, 6 + ABOVE});
        kits.forEach(
                (kit, expected) -> {
                    final int[] slots = KitOrder.slots(kit);
                    check(
                            Arrays.equals(expected, slots),
                            kit
                                    + " belongs in "
                                    + Arrays.toString(expected)
                                    + ", not in "
                                    + Arrays.toString(slots));
                });
        helper.succeed();
    }

    public static void aKitLargerThanTheInventoryKeepsWhatFits(final GameTestHelper helper) {
        final int tooMany = 2;
        final int[] slots =
                KitOrder.slots(
                        Stream.generate(() -> new ItemStack(Items.IRON_SWORD))
                                .limit(Inventory.INVENTORY_SIZE + tooMany)
                                .toList());
        check(
                Arrays.stream(slots).filter(slot -> slot == NONE).count() == tooMany,
                "Expected " + tooMany + " swords without a slot: " + Arrays.toString(slots));
        check(
                Arrays.stream(slots).filter(slot -> slot != NONE).distinct().count()
                        == Inventory.INVENTORY_SIZE,
                "Expected one sword in each slot: " + Arrays.toString(slots));
        helper.succeed();
    }

    private static List<ItemStack> kit(final Item... items) {
        return Arrays.stream(items).map(ItemStack::new).toList();
    }

    private static void check(final boolean value, final String message) {
        if (!value) {
            throw new AssertionError(message);
        }
    }
}
