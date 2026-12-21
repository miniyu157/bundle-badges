package dev.bundlebadges.gathering;

import static dev.bundlebadges.test.TestSupport.check;

import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class GatherScopeTest {
    private GatherScopeTest() {
    }

    public static void run() {
        inventoryIndices();
        lockMask();
        chestSourceOrderingAndDestinations();
        playerInventoryScopesAndLocks();
        unsupportedMenuAndSlotFiltering();
    }

    private static void inventoryIndices() {
        check(GatherScope.firstInventorySource(0).orElse(-1) == 0
                        && GatherScope.firstInventorySource(8).orElse(-1) == 0,
                "An anchor in the hotbar draws from the hotbar and main inventory");
        check(GatherScope.firstInventorySource(9).orElse(-1) == 9
                        && GatherScope.firstInventorySource(35).orElse(-1) == 9,
                "An anchor in the main inventory leaves the hotbar alone");
        check(GatherScope.firstInventorySource(36).isEmpty() && GatherScope.firstInventorySource(40).isEmpty(),
                "Equipment and offhand slots are unsupported");
    }

    private static void lockMask() {
        long mask = GatherScope.lockMask(List.of(0, 9, 35, 63, -1, 64));
        check(GatherScope.isLocked(mask, 0) && GatherScope.isLocked(mask, 9) && GatherScope.isLocked(mask, 35)
                        && GatherScope.isLocked(mask, 63),
                "Locked inventory indices are marked");
        check(!GatherScope.isLocked(mask, 1) && !GatherScope.isLocked(mask, 34), "Unlocked indices are not marked");
        check(mask == (1L | 1L << 9 | 1L << 35 | 1L << 63), "Indices outside the mask are ignored");
        check(!GatherScope.isLocked(-1L, -1) && !GatherScope.isLocked(-1L, 64), "Indices outside the mask are unlocked");
    }

    private static void chestSourceOrderingAndDestinations() {
        Inventory inventory = new Inventory(null, new EntityEquipment());
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(0, new ItemStack(Items.STONE, 64));
        chest.setItem(2, new ItemStack(Items.STONE, 5));
        chest.setItem(5, new ItemStack(Items.STONE, 64));
        chest.setItem(10, new ItemStack(Items.STONE, 12));
        inventory.setItem(0, new ItemStack(Items.STONE, 3));

        ChestMenu menu = ChestMenu.threeRows(0, inventory, chest);
        Slot chestAnchor = menu.getSlot(0);
        // Bit 0 in lockMask applies only to player inventory, never to storage containers.
        long lockSlot0 = GatherScope.lockMask(List.of(0));

        List<Slot> sources = GatherScope.sources(menu, chestAnchor, inventory, slot -> true, lockSlot0).orElseThrow();
        check(sources.stream().allMatch(slot -> slot.container == chest),
                "Chest anchor draws only from the chest");
        check(containerSlots(sources).equals(List.of(10, 2, 5, 0)),
                "Sources take partial stacks before full stacks, each from the end of the container");

        List<Slot> hoveredDestinations = GatherScope.destinations(menu, chestAnchor, inventory, slot -> true,
                lockSlot0, chestAnchor).orElseThrow();
        check(hoveredDestinations.size() == 26 && hoveredDestinations.stream().allMatch(slot -> slot.container == chest),
                "Destinations include empty chest slots and exclude the hovered bundle slot");
        check(hoveredDestinations.getFirst().getContainerSlot() == 1
                        && hoveredDestinations.getLast().getContainerSlot() == 26,
                "Destinations keep menu order");

        List<Slot> carriedDestinations = GatherScope.destinations(menu, chestAnchor, inventory, slot -> true,
                lockSlot0, null).orElseThrow();
        check(carriedDestinations.size() == 27 && carriedDestinations.getFirst().getContainerSlot() == 0,
                "Carried bundle destinations include the anchor slot");
    }

    private static void playerInventoryScopesAndLocks() {
        Inventory inventory = new Inventory(null, new EntityEquipment());
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(0, new ItemStack(Items.STONE, 4));
        inventory.setItem(0, new ItemStack(Items.STONE, 3));
        inventory.setItem(8, new ItemStack(Items.STONE, 64));
        inventory.setItem(9, new ItemStack(Items.STONE, 5));
        inventory.setItem(20, new ItemStack(Items.STONE, 64));
        inventory.setItem(35, new ItemStack(Items.STONE, 2));

        ChestMenu menu = ChestMenu.threeRows(0, inventory, chest);
        Slot hotbarAnchor = findSlot(menu, inventory, 0);
        Slot mainAnchor = findSlot(menu, inventory, 9);
        long locked = GatherScope.lockMask(List.of(8, 35));

        List<Slot> fromHotbar = GatherScope.sources(menu, hotbarAnchor, inventory, slot -> true, locked).orElseThrow();
        check(fromHotbar.stream().allMatch(slot -> slot.container == inventory),
                "Hotbar anchor ignores the open chest");
        check(containerSlots(fromHotbar).equals(List.of(9, 0, 20)),
                "Hotbar anchor draws from hotbar and main inventory while skipping locked slots");

        List<Slot> fromMain = GatherScope.sources(menu, mainAnchor, inventory, slot -> true, locked).orElseThrow();
        check(containerSlots(fromMain).equals(List.of(9, 20)),
                "Main inventory anchor leaves the hotbar untouched and skips locked slots");

        List<Slot> mainDestinations = GatherScope.destinations(menu, mainAnchor, inventory, slot -> true,
                locked, mainAnchor).orElseThrow();
        check(mainDestinations.stream().noneMatch(slot -> slot.getContainerSlot() < Inventory.SELECTION_SIZE),
                "Main inventory destinations leave the hotbar untouched");
        check(mainDestinations.stream().noneMatch(slot -> slot.getContainerSlot() == 9 || slot.getContainerSlot() == 35),
                "Main inventory destinations exclude the bundle slot and locked slots");
    }

    private static void unsupportedMenuAndSlotFiltering() {
        SimpleContainer playerInventory = new SimpleContainer(41);
        SimpleContainer nonStorage = new SimpleContainer(2);
        playerInventory.setItem(0, new ItemStack(Items.STONE, 4));
        playerInventory.setItem(1, new ItemStack(Items.STONE, 4));
        playerInventory.setItem(2, new ItemStack(Items.STONE, 4));
        playerInventory.setItem(3, new ItemStack(Items.STONE, 4));
        nonStorage.setItem(0, new ItemStack(Items.STONE, 4));

        Slot normal = new TestSlot(playerInventory, 0, true, false);
        Slot inactive = new TestSlot(playerInventory, 1, false, false);
        Slot fake = new TestSlot(playerInventory, 2, true, true);
        Slot unpickable = new TestSlot(playerInventory, 3, true, false);
        Slot offhand = new TestSlot(playerInventory, 40, true, false);
        Slot craftingSlot = new TestSlot(nonStorage, 0, true, false);

        AbstractContainerMenu menu = new AbstractContainerMenu(null, 0) {
            {
                addSlot(normal);
                addSlot(inactive);
                addSlot(fake);
                addSlot(unpickable);
                addSlot(offhand);
                addSlot(craftingSlot);
            }

            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };

        check(GatherScope.sources(menu, craftingSlot, playerInventory, slot -> true, 0L).isEmpty(),
                "Non-storage container slots are unsupported");
        check(GatherScope.sources(menu, offhand, playerInventory, slot -> true, 0L).isEmpty(),
                "Offhand slot is unsupported");

        List<Slot> filtered = GatherScope.sources(menu, normal, playerInventory, slot -> slot != unpickable, 0L)
                .orElseThrow();
        check(containerSlots(filtered).equals(List.of(0)),
                "Inactive, fake, and unpickable slots are excluded");
    }

    private static Slot findSlot(AbstractContainerMenu menu, Container container, int containerSlot) {
        return menu.slots.stream()
                .filter(slot -> slot.container == container && slot.getContainerSlot() == containerSlot)
                .findFirst()
                .orElseThrow();
    }

    private static List<Integer> containerSlots(List<Slot> slots) {
        return slots.stream().map(Slot::getContainerSlot).toList();
    }

    private static final class TestSlot extends Slot {
        private final boolean active;
        private final boolean fake;

        private TestSlot(Container container, int slot, boolean active, boolean fake) {
            //? if >=26.4 {
            super(container, slot, 0, 0, Slot.Section.INVENTORY);
            //?} else {
            /*super(container, slot, 0, 0);
            *///?}
            this.active = active;
            this.fake = fake;
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public boolean isFake() {
            return fake;
        }
    }
}
