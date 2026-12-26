package galaxian.rl;

import galaxian.policy.Policy;
import galaxian.sim.Action;
import galaxian.sim.GalaxianSim;
import galaxian.sim.Observation;

/**
 * Runs an agent episode one frame at a time (for streaming to a browser), with exactly the same
 * decision timing as {@link GalaxianEnv#step}: a decision every {@code frameSkip} frames, the
 * action held in between, the episode ending when terminated or at {@code maxFrames}.
 *
 * <p>The source of decisions is either a live {@link Policy} or a recorded action string (replay).
 * EngineParityTest checks that both produce the same episodes as {@link EpisodeRunner}.
 */
public final class FrameDriver {
    private final GalaxianSim sim = new GalaxianSim();
    private final int frameSkip;
    private final int maxFrames;
    private final Policy policy;
    private final String recorded;
    private final float[] obs = new float[Observation.DIM];
    private final StringBuilder actions = new StringBuilder();
    private float lastShipX;
    private int phase;
    private int mask;
    private int lastAction = -1;
    private float[] lastProbs;
    private boolean replayDiverged;

    private FrameDriver(Policy policy, String recorded, int frameSkip, int maxFrames) {
        this.policy = policy;
        this.recorded = recorded;
        this.frameSkip = frameSkip;
        this.maxFrames = maxFrames;
    }

    public static FrameDriver live(Policy policy, int frameSkip, int maxFrames) {
        return new FrameDriver(policy, null, frameSkip, maxFrames);
    }

    /** Replays recorded decisions; if a policy is given, it is also queried (for its probabilities). */
    public static FrameDriver replay(String actions, Policy explainer, int frameSkip, int maxFrames) {
        return new FrameDriver(explainer, actions, frameSkip, maxFrames);
    }

    public void reset(long seed) {
        sim.reset(seed);
        if (policy != null) {
            policy.reset(seed);
        }
        actions.setLength(0);
        lastShipX = 400;
        phase = 0;
        mask = 0;
        lastAction = -1;
        lastProbs = null;
        replayDiverged = false;
    }

    /** True once the episode has ended (terminated or truncated). */
    public boolean episodeOver() {
        return sim.isTerminated() || sim.getFrame() >= maxFrames;
    }

    /** Advances one frame; returns true if a new decision was taken on this frame. */
    public boolean stepFrame() {
        if (episodeOver()) {
            if (sim.isTerminated()) {
                sim.step(0); // play out the game-over presentation delay
            }
            return false;
        }
        boolean decided = false;
        if (phase == 0) {
            if (sim.getPlayer() != null) {
                lastShipX = sim.getPlayer().getPosX();
            }
            Observation.write(sim, lastShipX, obs);
            int a;
            if (recorded != null) {
                int i = actions.length();
                a = i < recorded.length() ? recorded.charAt(i) - '0' : Action.NOOP;
                if (policy != null) {
                    int p = policy.act(obs);
                    lastProbs = policy.lastActionProbabilities();
                    if (p != a && policy.trained()) {
                        replayDiverged = true;
                    }
                }
            } else {
                a = policy.act(obs);
                lastProbs = policy.lastActionProbabilities();
            }
            lastAction = a;
            mask = Action.toMask(a);
            actions.append((char) ('0' + a));
            decided = true;
        }
        sim.step(mask);
        phase = (phase + 1) % frameSkip;
        if (sim.getFrame() >= maxFrames && !sim.isTerminated()) {
            sim.getMetrics().truncated = true;
            sim.getMetrics().frames = sim.getFrame();
        }
        return decided;
    }

    public GalaxianSim sim() { return sim; }
    public int decisions() { return actions.length(); }
    public String actions() { return actions.toString(); }
    public int lastAction() { return lastAction; }
    public float[] lastProbabilities() { return lastProbs; }
    /** For replays of a trained policy: true if the live policy disagreed with a recorded action. */
    public boolean replayDiverged() { return replayDiverged; }
    public boolean truncated() { return !sim.isTerminated() && sim.getFrame() >= maxFrames; }
}
