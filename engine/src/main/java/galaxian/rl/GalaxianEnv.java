package galaxian.rl;

import galaxian.sim.Action;
import galaxian.sim.GalaxianSim;
import galaxian.sim.Observation;

/**
 * Reinforcement-learning view of one {@link GalaxianSim} (environment contract v1, frozen in
 * evaluation/protocol.json).
 *
 * <ul>
 *   <li>Action: one of {@link Action#COUNT} discrete actions, held for {@link #frameSkip} frames.</li>
 *   <li>Observation: {@link Observation} (structured state, {@link Observation#DIM} floats).</li>
 *   <li>Reward: {@code (score gained) * SCORE_SCALE - LIFE_PENALTY * (lives lost)} over the held
 *       frames. No survival bonus; game score is reported separately in the metrics.</li>
 *   <li>terminated: the last life was lost. truncated: {@link #maxFrames} frames elapsed first.</li>
 * </ul>
 */
public final class GalaxianEnv {
    public static final int CONTRACT_VERSION = 1;
    public static final int DEFAULT_FRAME_SKIP = 4;
    public static final double SCORE_SCALE = 0.01;
    public static final double LIFE_PENALTY = 2.0;

    private final GalaxianSim sim = new GalaxianSim();
    private final int frameSkip;
    private final int maxFrames;
    private final float[] obs = new float[Observation.DIM];
    private float lastShipX = 400;
    private int agentSteps;
    private boolean done = true;

    public GalaxianEnv(int frameSkip, int maxFrames) {
        if (frameSkip < 1 || maxFrames < 1) {
            throw new IllegalArgumentException("frameSkip and maxFrames must be positive");
        }
        this.frameSkip = frameSkip;
        this.maxFrames = maxFrames;
    }

    public float[] reset(long seed) {
        sim.reset(seed);
        lastShipX = 400;
        agentSteps = 0;
        done = false;
        return observe();
    }

    /** Result of one agent step. Arrays are reused between calls. */
    public static final class StepResult {
        public float[] obs;
        public double reward;
        public boolean terminated;
        public boolean truncated;
    }

    public StepResult step(int action, StepResult out) {
        if (done) {
            throw new IllegalStateException("step() after episode end; call reset()");
        }
        int mask = Action.toMask(action);
        int scoreBefore = sim.getScore();
        int livesBefore = sim.getLives();
        for (int i = 0; i < frameSkip && !sim.isTerminated() && sim.getFrame() < maxFrames; i++) {
            sim.step(mask);
        }
        agentSteps++;
        out.reward = (sim.getScore() - scoreBefore) * SCORE_SCALE - LIFE_PENALTY * (livesBefore - sim.getLives());
        out.terminated = sim.isTerminated();
        out.truncated = !out.terminated && sim.getFrame() >= maxFrames;
        if (out.truncated) {
            sim.getMetrics().truncated = true;
            sim.getMetrics().frames = sim.getFrame();
        }
        done = out.terminated || out.truncated;
        out.obs = observe();
        return out;
    }

    private float[] observe() {
        if (sim.getPlayer() != null) {
            lastShipX = sim.getPlayer().getPosX();
        }
        Observation.write(sim, lastShipX, obs);
        return obs;
    }

    public GalaxianSim sim() { return sim; }
    public int frameSkip() { return frameSkip; }
    public int maxFrames() { return maxFrames; }
    public int agentSteps() { return agentSteps; }
    public boolean isDone() { return done; }
    public float lastShipX() { return lastShipX; }
}
