package dev.bundlebadges.client;

import net.minecraft.client.input.KeyEvent;

final class KeyEvents {
    private KeyEvents() {
    }

    static KeyEvent press(int key, int modifiers) {
        //? if >=26.4 {
        return new KeyEvent(key, 0, modifiers, false);
        //? } else {
        /*return new KeyEvent(key, 0, modifiers);
        *///? }
    }
}
