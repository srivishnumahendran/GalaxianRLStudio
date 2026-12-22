package galaxian.policy;

import galaxian.sim.Action;
import galaxian.sim.Observation;

/**
 * Hand-written baseline that reads only the shared {@link Observation} vector.
 *
 * <p>Behaviour, in priority order:
 * <ol>
 *   <li><b>Dodge.</b> For each visible enemy bullet and attacking enemy, extrapolate its straight-line
 *       motion to the ship's height. For each of the three movements (left, stay, right) held at
 *       3 px/frame, count predicted near-misses within the next {@value #HORIZON} frames, and choose
 *       the movement with the fewest (ties go to the movement towards the target).</li>
 *   <li><b>Target.</b> Aim under the nearest convoy column that still has enemies, leading the
 *       convoy's sway by its direction of travel; while an attacker is well above the ship, aim at it.</li>
 *   <li><b>Fire</b> whenever no shot is in flight and the target is within {@value #FIRE_WINDOW} px.</li>
 * </ol>
 * It is deterministic and has no hidden information: it decodes the same normalised features a
 * trained policy receives.
 */
public final class ScriptedPolicy implements Policy {
    static final int HORIZON = 60;
    static final float BULLET_MARGIN = 24f;
    static final float DIVER_MARGIN = 44f;
    static final float FIRE_WINDOW = 14f;
    static final float LEAD = 30f;

    private final float[] probs = new float[Action.COUNT];

    @Override public String id() { return "scripted"; }
    @Override public String label() { return "Scripted baseline"; }
    @Override public boolean trained() { return false; }
    @Override public void reset(long episodeSeed) { }

    @Override
    public int act(float[] o) {
        int action = decide(o);
        java.util.Arrays.fill(probs, 0f);
        probs[action] = 1f;
        return action;
    }

    @Override
    public float[] lastActionProbabilities() {
        return probs.clone();
    }

    private int decide(float[] o) {
        if (o[1] < 0.5f) {
            return Action.NOOP; // ship destroyed: nothing to control
        }
        float px = o[0] * 800f;
        boolean canFire = o[2] > 0.5f;

        float targetDx = target(o);

        // danger for moves -1 (left), 0, +1 (right)
        int bestMove = 0;
        int bestDanger = Integer.MAX_VALUE;
        int preferred = targetDx < -3 ? -1 : (targetDx > 3 ? 1 : 0);
        int[] order = preferred == 0 ? new int[] {0, -1, 1} : new int[] {preferred, 0, -preferred};
        for (int move : order) {
            int danger = danger(o, px, move);
            if (danger < bestDanger) {
                bestDanger = danger;
                bestMove = move;
            }
        }
        boolean fire = canFire && Math.abs(targetDx) <= FIRE_WINDOW;
        if (bestMove < 0) {
            return fire ? Action.A_LEFT_FIRE : Action.A_LEFT;
        }
        if (bestMove > 0) {
            return fire ? Action.A_RIGHT_FIRE : Action.A_RIGHT;
        }
        return fire ? Action.A_FIRE : Action.NOOP;
    }

    /** Horizontal offset from the ship to the point it should be under. */
    private float target(float[] o) {
        // an attacker well above the ship and roughly in reach
        float best = Float.MAX_VALUE;
        for (int k = 0; k < Observation.DIVER_SLOTS; k++) {
            int b = Observation.DIVER_OFFSET + k * Observation.SLOT_FEATURES;
            if (o[b] < 0.5f) {
                continue;
            }
            float dx = o[b + 1] * 400f;
            float dy = o[b + 2] * 1100f;
            float vx = o[b + 3] * 8f;
            if (dy < -250f && dy > -650f && Math.abs(dx) < 200f) {
                float t = -dy / 15f; // frames for our shot to climb that far
                float lead = dx + vx * t;
                if (Math.abs(lead) < Math.abs(best)) {
                    best = lead;
                }
            }
        }
        if (best != Float.MAX_VALUE) {
            return best;
        }
        float direction = o[9];
        float nearest = Float.MAX_VALUE;
        for (int c = 0; c < Observation.COLUMNS; c++) {
            int b = Observation.COLUMN_OFFSET + c * Observation.COLUMN_FEATURES;
            if (o[b] <= 0f) {
                continue;
            }
            float dx = o[b + 1] * 800f + direction * LEAD;
            if (Math.abs(dx) < Math.abs(nearest)) {
                nearest = dx;
            }
        }
        return nearest == Float.MAX_VALUE ? (400f - o[0] * 800f) : nearest;
    }

    private int danger(float[] o, float px, int move) {
        int danger = 0;
        for (int k = 0; k < Observation.BULLET_SLOTS; k++) {
            int b = Observation.BULLET_OFFSET + k * Observation.SLOT_FEATURES;
            if (o[b] < 0.5f) {
                continue;
            }
            danger += threat(o[b + 1] * 400f, o[b + 2] * 1100f, o[b + 3] * 4f, o[b + 4] * 8f, px, move, BULLET_MARGIN);
        }
        for (int k = 0; k < Observation.DIVER_SLOTS; k++) {
            int b = Observation.DIVER_OFFSET + k * Observation.SLOT_FEATURES;
            if (o[b] < 0.5f) {
                continue;
            }
            danger += 2 * threat(o[b + 1] * 400f, o[b + 2] * 1100f, o[b + 3] * 8f, o[b + 4] * 8f, px, move, DIVER_MARGIN);
        }
        // walls: avoid pinning against an edge
        float edge = px + move * 3f * 20f;
        if (edge < 50f || edge > 750f) {
            danger += 1;
        }
        return danger;
    }

    /** 1 if the object, moving in a straight line, passes within margin of the moving ship soon. */
    private static int threat(float dx, float dy, float vx, float vy, float px, int move, float margin) {
        for (int t = 0; t <= HORIZON; t += 4) {
            float oy = dy + vy * t;
            if (oy < -40f || oy > 30f) {
                continue; // not at ship height at time t
            }
            float shipX = Math.max(50f, Math.min(750f, px + move * 3f * t));
            float ox = px + dx + vx * t;
            if (Math.abs(ox - shipX) < margin) {
                return 1;
            }
        }
        return 0;
    }
}
