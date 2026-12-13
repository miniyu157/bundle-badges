package dev.bundlebadges.gathering;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

record StackKey(Holder<Item> item, DataComponentPatch components) {
    static StackKey of(ItemStack stack) {
        return new StackKey(stack.typeHolder(), stack.getComponentsPatch());
    }

    StackKey forTransfer(boolean ignoreDurability) {
        boolean stew = item.value() == Items.SUSPICIOUS_STEW;
        if (components.isEmpty() || (!stew && !ignoreDurability)) {
            return this;
        }
        return new StackKey(item, components.forget(type -> (stew && type == DataComponents.SUSPICIOUS_STEW_EFFECTS)
                || (ignoreDurability && type == DataComponents.DAMAGE)));
    }
}
