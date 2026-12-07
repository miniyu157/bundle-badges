package dev.bundlebadges.client.mixin;

import dev.bundlebadges.client.BadgeInput;
import dev.bundlebadges.client.BundleKeyActions;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void bundleBadges$onButton(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
        if (BadgeInput.onButton(window, button, action)
                || BundleKeyActions.onButton(window, button, action)) {
            ci.cancel();
        }
    }
}
