package galaxian.sim;

/**
 * Player controls.
 *
 * <p>The simulation consumes a bitmask of held controls each frame, equivalent to the original
 * game's {@code input.isKeyDown(LEFT/A)}, {@code RIGHT/D} and {@code SPACE} checks in
 * {@code Player.update}. Holding left and right together cancels out, as in the original.
 *
 * <p>Agents choose one of {@link #COUNT} discrete actions, each mapped to a bitmask.
 */
public final class Action {
    public static final int LEFT = 1;
    public static final int RIGHT = 2;
    public static final int FIRE = 4;
    /** Mask of all valid control bits. */
    public static final int VALID_MASK = LEFT | RIGHT | FIRE;

    public static final int NOOP = 0;
    public static final int A_LEFT = 1;
    public static final int A_RIGHT = 2;
    public static final int A_FIRE = 3;
    public static final int A_LEFT_FIRE = 4;
    public static final int A_RIGHT_FIRE = 5;
    public static final int COUNT = 6;

    private static final int[] MASKS = {0, LEFT, RIGHT, FIRE, LEFT | FIRE, RIGHT | FIRE};
    private static final String[] NAMES = {"NOOP", "LEFT", "RIGHT", "FIRE", "LEFT+FIRE", "RIGHT+FIRE"};

    private Action() {}

    /** Control bitmask for a discrete agent action. */
    public static int toMask(int discreteAction) {
        if (discreteAction < 0 || discreteAction >= COUNT) {
            throw new IllegalArgumentException("invalid discrete action " + discreteAction);
        }
        return MASKS[discreteAction];
    }

    public static String name(int discreteAction) {
        return NAMES[discreteAction];
    }
}
