package galaxian.rl;

import galaxian.policy.Policy;
import galaxian.sim.Action;
import galaxian.sim.EpisodeMetrics;

/** Runs one complete, bounded episode of a policy and records its decisions for replay. */
public final class EpisodeRunner {
    private EpisodeRunner() {}

    public static final class Result {
        public final EpisodeMetrics metrics;
        /** One character '0'..'5' per agent decision. */
        public final String actions;
        public final int agentSteps;
        public final double shapedReturn;

        Result(EpisodeMetrics metrics, String actions, int agentSteps, double shapedReturn) {
            this.metrics = metrics;
            this.actions = actions;
            this.agentSteps = agentSteps;
            this.shapedReturn = shapedReturn;
        }
    }

    public static Result run(Policy policy, long seed, int frameSkip, int maxFrames) {
        GalaxianEnv env = new GalaxianEnv(frameSkip, maxFrames);
        float[] obs = env.reset(seed);
        policy.reset(seed);
        StringBuilder actions = new StringBuilder(maxFrames / frameSkip + 1);
        GalaxianEnv.StepResult r = new GalaxianEnv.StepResult();
        double ret = 0;
        while (!env.isDone()) {
            int a = policy.act(obs);
            if (a < 0 || a >= Action.COUNT) {
                throw new IllegalStateException("policy " + policy.id() + " returned invalid action " + a);
            }
            actions.append((char) ('0' + a));
            env.step(a, r);
            ret += r.reward;
            obs = r.obs;
        }
        return new Result(env.sim().getMetrics(), actions.toString(), env.agentSteps(), ret);
    }

    /** Re-simulates a recorded action string; returns the resulting metrics (for replay verification). */
    public static EpisodeMetrics replay(long seed, String actions, int frameSkip, int maxFrames) {
        GalaxianEnv env = new GalaxianEnv(frameSkip, maxFrames);
        env.reset(seed);
        GalaxianEnv.StepResult r = new GalaxianEnv.StepResult();
        for (int i = 0; i < actions.length() && !env.isDone(); i++) {
            env.step(actions.charAt(i) - '0', r);
        }
        if (!env.isDone()) {
            throw new IllegalStateException("replay ended before the episode did");
        }
        return env.sim().getMetrics();
    }
}
