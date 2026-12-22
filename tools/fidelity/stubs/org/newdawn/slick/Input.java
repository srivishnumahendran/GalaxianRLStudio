package org.newdawn.slick;
/** Fidelity-harness stub: keys held are set by the harness each frame. */
public class Input {
    public static final int KEY_LEFT = 203, KEY_RIGHT = 205, KEY_A = 30, KEY_D = 32, KEY_SPACE = 57, KEY_P = 25, KEY_ENTER = 28;
    public int held; // bit 1 left, 2 right, 4 fire (galaxian.sim.Action layout)
    public boolean isKeyDown(int key) {
        if (key == KEY_LEFT) return (held & 1) != 0;
        if (key == KEY_RIGHT) return (held & 2) != 0;
        if (key == KEY_SPACE) return (held & 4) != 0;
        return false; // A/D duplicates of the arrows are not pressed separately
    }
    public boolean isKeyPressed(int key) { return false; }
}
