package dev.bundlebadges.client;

import static dev.bundlebadges.test.TestSupport.check;
//? if >=26.3 {
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_LSHIFT;
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_RSHIFT;
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_SHIFT;
//? } else {
/*import static org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT;
*///? }

import com.mojang.blaze3d.platform.InputConstants;

public final class BundleKeyActionsTest {
    //? if >=26.3 {
    private static final int LEFT = SDL_KMOD_LSHIFT;
    private static final int RIGHT = SDL_KMOD_RSHIFT;
    private static final int BOTH = SDL_KMOD_SHIFT;
    //? } else {
    /*private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int BOTH = LEFT | RIGHT;
    *///? }
    private BundleKeyActionsTest() {
    }

    public static void run() {
        check(!dump(InputConstants.KEY_G, 0), "The base key alone gathers");
        check(dump(InputConstants.KEY_G, LEFT), "Left Shift with the base key dumps");
        check(dump(InputConstants.KEY_G, RIGHT), "Right Shift with the base key dumps");
        check(!dump(InputConstants.KEY_LSHIFT, LEFT), "A left Shift binding can gather on its own");
        check(!dump(InputConstants.KEY_RSHIFT, RIGHT), "A right Shift binding can gather on its own");
        check(dump(InputConstants.KEY_LSHIFT, BOTH), "Right Shift modifies a left Shift binding");
        check(dump(InputConstants.KEY_RSHIFT, BOTH), "Left Shift modifies a right Shift binding");
    }

    private static boolean dump(int key, int modifiers) {
        //? if >=26.3 {
        return BundleKeyAction.hasAdditionalShift(KeyEvents.press(key, modifiers));
        //? } else {
        /*return BundleKeyAction.hasAdditionalShift(KeyEvents.press(key, modifiers == 0 ? 0 : GLFW_MOD_SHIFT),
                code -> (modifiers & (code == InputConstants.KEY_LSHIFT ? LEFT : RIGHT)) != 0);
        *///? }
    }
}
