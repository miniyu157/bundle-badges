package dev.bundlebadges.client.mixin;

import dev.bundlebadges.client.BundleKeyActions;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyboardHandler.class, priority = 0)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true, order = 0)
    private void bundleBadges$onKeyPress(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (BundleKeyActions.onKeyPress(window, action, event)) {
            ci.cancel();
        }
    }
}
