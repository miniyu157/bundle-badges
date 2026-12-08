package dev.bundlebadges.client;

import static dev.bundlebadges.test.TestSupport.check;
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_LSHIFT;
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_RSHIFT;
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_SHIFT;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;

public final class BundleKeyActionsTest {
    private BundleKeyActionsTest() {
    }

    public static void run() {
        check(!dump(InputConstants.KEY_G, 0), "The base key alone gathers");
        check(dump(InputConstants.KEY_G, SDL_KMOD_LSHIFT), "Left Shift with the base key dumps");
        check(dump(InputConstants.KEY_G, SDL_KMOD_RSHIFT), "Right Shift with the base key dumps");
        check(!dump(InputConstants.KEY_LSHIFT, SDL_KMOD_LSHIFT), "A left Shift binding can gather on its own");
        check(!dump(InputConstants.KEY_RSHIFT, SDL_KMOD_RSHIFT), "A right Shift binding can gather on its own");
        check(dump(InputConstants.KEY_LSHIFT, SDL_KMOD_SHIFT), "Right Shift modifies a left Shift binding");
        check(dump(InputConstants.KEY_RSHIFT, SDL_KMOD_SHIFT), "Left Shift modifies a right Shift binding");
    }

    private static boolean dump(int key, int modifiers) {
        return BundleKeyAction.hasAdditionalShift(new KeyEvent(key, 0, modifiers));
    }
}
