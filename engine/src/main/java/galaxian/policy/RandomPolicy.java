package galaxian.policy;

import galaxian.sim.Action;
import java.util.Arrays;
import java.util.Random;

/** Uniformly random action at every decision, seeded from the episode seed (reproducible). */
public final class RandomPolicy implements Policy {
    /** Mixed into the episode seed so the policy's stream differs from the game's own RNG. */
    static final long SEED_SALT = 0x52414E444F4DL; // "RANDOM"
    private final Random rng = new Random();
    private final float[] probs = new float[Action.COUNT];

    public RandomPolicy() {
        Arrays.fill(probs, 1f / Action.COUNT);
    }

    @Override public String id() { return "random"; }
    @Override public String label() { return "Random baseline"; }
    @Override public boolean trained() { return false; }

    @Override
    public void reset(long episodeSeed) {
        rng.setSeed(episodeSeed ^ SEED_SALT);
    }

    @Override
    public int act(float[] obs) {
        return rng.nextInt(Action.COUNT);
    }

    @Override
    public float[] lastActionProbabilities() {
        return probs.clone();
    }
}
