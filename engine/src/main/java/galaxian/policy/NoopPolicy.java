package galaxian.policy;

import galaxian.sim.Action;

/**
 * "Do nothing" reference: never moves or fires. Not a baseline to beat; it exists to show that
 * survival time alone is not success (an idle ship at the spawn point is rarely hit at level 1).
 */
public final class NoopPolicy implements Policy {
    private final float[] probs = new float[Action.COUNT];

    public NoopPolicy() {
        probs[Action.NOOP] = 1f;
    }

    @Override public String id() { return "noop"; }
    @Override public String label() { return "Do-nothing reference"; }
    @Override public boolean trained() { return false; }
    @Override public void reset(long episodeSeed) { }
    @Override public int act(float[] obs) { return Action.NOOP; }
    @Override public float[] lastActionProbabilities() { return probs.clone(); }
}
