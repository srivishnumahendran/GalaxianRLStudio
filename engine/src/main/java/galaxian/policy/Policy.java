package galaxian.policy;

/**
 * A controller that maps a structured {@link galaxian.sim.Observation} to a discrete
 * {@link galaxian.sim.Action}. Every policy receives exactly the same observation vector.
 */
public interface Policy {
    /** Stable identifier used in APIs, files and results ("random", "scripted", "ppo"). */
    String id();

    /** Human-readable name. */
    String label();

    /** True only for a policy whose behaviour was learned by reinforcement learning. */
    boolean trained();

    /** Called at the start of every episode with that episode's seed. */
    void reset(long episodeSeed);

    /** Chooses an action; deterministic given the episode seed and observation sequence. */
    int act(float[] obs);

    /**
     * The policy's action distribution for the last {@link #act} call, for explanation overlays.
     * Random: uniform; scripted: one-hot on the chosen action; PPO: softmax of the logits.
     */
    float[] lastActionProbabilities();
}
