package dev.bundlebadges.mixin;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.ShulkerBadgeAccess;
import dev.bundlebadges.badge.ShulkerBadgePlacement;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShulkerBoxBlockEntity.class)
public abstract class ShulkerBoxBlockEntityMixin implements ShulkerBadgeAccess {
    @Unique
    private ShulkerBadgePlacement bundleBadges$badgePlacement;

    @Override
    public ShulkerBadgePlacement bundleBadges$getBadgePlacement() {
        return this.bundleBadges$badgePlacement;
    }

    @Override
    public void bundleBadges$setBadgePlacement(ShulkerBadgePlacement placement) {
        this.bundleBadges$badgePlacement = placement;
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void bundleBadges$savePlacement(ValueOutput output, CallbackInfo ci) {
        if (((BlockEntity) (Object) this).components().has(BadgeData.COMPONENT)
                && this.bundleBadges$badgePlacement != null) {
            ShulkerBadgePlacement.save(output, this.bundleBadges$badgePlacement);
        }
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void bundleBadges$loadPlacement(ValueInput input, CallbackInfo ci) {
        this.bundleBadges$badgePlacement = ShulkerBadgePlacement.load(input);
    }
}
