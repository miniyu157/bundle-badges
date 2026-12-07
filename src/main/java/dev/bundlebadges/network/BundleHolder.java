package dev.bundlebadges.network;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Where the bundle of a request sits, either in a menu slot or on the cursor. */
record BundleHolder(ItemStack stack, Predicate<ItemStack> accepts, Consumer<ItemStack> replace) {
    static BundleHolder of(Slot slot) {
        ItemStack stack = slot.getItem();
        return new BundleHolder(stack, slot::mayPlace, result -> slot.setByPlayer(result, stack));
    }

    static BundleHolder carried(AbstractContainerMenu menu) {
        return new BundleHolder(menu.getCarried(), result -> true, menu::setCarried);
    }
}
