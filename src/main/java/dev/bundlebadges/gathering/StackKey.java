package dev.bundlebadges.gathering;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

record StackKey(Holder<Item> item, DataComponentPatch components) {
    static StackKey of(ItemStack stack) {
        return new StackKey(stack.typeHolder(), stack.getComponentsPatch());
    }

    StackKey withoutDamage() {
        return new StackKey(item, components.forget(type -> type == DataComponents.DAMAGE));
    }
}
