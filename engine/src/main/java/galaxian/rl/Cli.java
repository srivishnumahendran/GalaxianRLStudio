package galaxian.rl;

import galaxian.policy.MlpPolicy;
import galaxian.policy.Policy;
import galaxian.policy.RandomPolicy;
import galaxian.policy.ScriptedPolicy;
import galaxian.sim.Action;
import galaxian.sim.EpisodeMetrics;
import galaxian.sim.GalaxianSim;
import java.io.IOException;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Command-line entry point of the engine jar.
 *
 * <pre>
 * envserver --num-envs N --frame-skip K --max-frames F     binary env host for Python (stdin/stdout)
 * evaluate  --policy random|scripted|ppo [--model policy.json] --seed-start S --count N
 *           --frame-skip K --max-frames F --out results.jsonl [--threads T]
 * replay-check --in results.jsonl [--frame-skip K --max-frames F]
 *           re-simulates every record's "seed" + "actions" and checks score/frames/lives_lost match
 * policy-check --model policy.json --vectors vectors.jsonl     Java forward pass vs PyTorch logits
 * bench     [--frames N]                                     raw simulation throughput
 * </pre>
 */
public final class Cli {
    private Cli() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            usage();
            return;
        }
        Map<String, String> opt = options(args);
        switch (args[0]) {
            case "envserver":
                EnvServer.serve(intOpt(opt, "num-envs", 8), intOpt(opt, "frame-skip", GalaxianEnv.DEFAULT_FRAME_SKIP),
                        intOpt(opt, "max-frames", 18000), System.in, System.out);
                break;
            case "evaluate":
                evaluate(opt);
                break;
            case "replay-check":
                System.exit(replayCheck(req(opt, "in"), intOpt(opt, "frame-skip", GalaxianEnv.DEFAULT_FRAME_SKIP),
                        intOpt(opt, "max-frames", 18000)) ? 0 : 1);
                break;
            case "policy-check": {
                galaxian.policy.PolicyCheck pc = galaxian.policy.PolicyCheck.run(
                        MlpPolicy.load(Paths.get(req(opt, "model"))), Paths.get(req(opt, "vectors")));
                System.out.println("policy-check: " + pc);
                if (!pc.passed(1e-4)) {
                    System.exit(1);
                }
                break;
            }
            case "bench":
                bench(intOpt(opt, "frames", 2_000_000));
                break;
            default:
                usage();
        }
    }

    private static void usage() {
        System.err.println("usage: envserver|evaluate|bench [options]  (see galaxian.rl.Cli javadoc)");
    }

    static Policy createPolicy(String id, String model) throws IOException {
        switch (id) {
            case "random": return new RandomPolicy();
            case "scripted": return new ScriptedPolicy();
            case "noop": return new galaxian.policy.NoopPolicy();
            case "ppo":
                if (model == null) {
                    throw new IllegalArgumentException("--model is required for ppo");
                }
                return MlpPolicy.load(Paths.get(model));
            default: throw new IllegalArgumentException("unknown policy " + id);
        }
    }

    private static void evaluate(Map<String, String> opt) throws Exception {
        String policyId = req(opt, "policy");
        String model = opt.get("model");
        long seedStart = Long.parseLong(req(opt, "seed-start"));
        int count = intOpt(opt, "count", 10);
        int frameSkip = intOpt(opt, "frame-skip", GalaxianEnv.DEFAULT_FRAME_SKIP);
        int maxFrames = intOpt(opt, "max-frames", 18000);
        int threads = intOpt(opt, "threads", Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
        Path out = Paths.get(req(opt, "out"));
        boolean withActions = Boolean.parseBoolean(opt.getOrDefault("actions", "true"));

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        @SuppressWarnings("unchecked")
        Future<String>[] futures = new Future[count];
        long t0 = System.nanoTime();
        for (int k = 0; k < count; k++) {
            final long seed = seedStart + k;
            futures[k] = pool.submit(() -> {
                Policy policy = createPolicy(policyId, model); // one instance per episode: no shared state
                long e0 = System.nanoTime();
                EpisodeRunner.Result r = EpisodeRunner.run(policy, seed, frameSkip, maxFrames);
                double ms = (System.nanoTime() - e0) / 1e6;
                StringBuilder sb = new StringBuilder();
                sb.append("{\"policy\":\"").append(policyId).append("\",\"trained\":").append(policy.trained());
                for (Map.Entry<String, Object> en : r.metrics.toMap().entrySet()) {
                    sb.append(",\"").append(en.getKey()).append("\":").append(en.getValue());
                }
                sb.append(",\"agent_steps\":").append(r.agentSteps)
                  .append(",\"shaped_return\":").append(String.format(Locale.ROOT, "%.4f", r.shapedReturn))
                  .append(",\"wall_ms\":").append(String.format(Locale.ROOT, "%.2f", ms));
                if (withActions) {
                    sb.append(",\"actions\":\"").append(r.actions).append('"');
                }
                sb.append('}');
                return sb.toString();
            });
        }
        if (out.getParent() != null) {
            Files.createDirectories(out.getParent());
        }
        try (Writer w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            for (Future<String> f : futures) {
                w.write(f.get());
                w.write('\n');
            }
        }
        pool.shutdown();
        System.err.printf(Locale.ROOT, "evaluated %d episodes of %s in %.1f s (%d threads) -> %s%n", count, policyId,
                (System.nanoTime() - t0) / 1e9, threads, out);
    }

    /** Verifies recorded episodes by deterministic re-simulation. Reads seed/actions/score/frames/lives_lost. */
    private static boolean replayCheck(String file, int frameSkip, int maxFrames) throws IOException {
        int ok = 0;
        int bad = 0;
        for (String line : Files.readAllLines(Paths.get(file), StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            long seed = (long) Double.parseDouble(jsonField(line, "seed"));
            String actions = jsonField(line, "actions");
            int score = (int) Double.parseDouble(jsonField(line, "score"));
            int frames = (int) Double.parseDouble(jsonField(line, "frames"));
            int livesLost = (int) Double.parseDouble(jsonField(line, "lives_lost"));
            EpisodeMetrics m = EpisodeRunner.replay(seed, actions, frameSkip, maxFrames);
            if (m.score == score && m.frames == frames && m.livesLost == livesLost) {
                ok++;
            } else {
                bad++;
                System.err.printf(Locale.ROOT, "MISMATCH seed=%d recorded score/frames/lives_lost=%d/%d/%d replay=%d/%d/%d%n",
                        seed, score, frames, livesLost, m.score, m.frames, m.livesLost);
            }
        }
        System.err.printf(Locale.ROOT, "replay-check %s: %d match, %d mismatch%n", file, ok, bad);
        return bad == 0 && ok > 0;
    }

    /** Extracts a top-level scalar or string field from one flat JSON object line. */
    static String jsonField(String line, String key) {
        String k = "\"" + key + "\":";
        int i = line.indexOf(k);
        if (i < 0) {
            throw new IllegalArgumentException("field " + key + " missing");
        }
        i += k.length();
        while (line.charAt(i) == ' ') i++;
        if (line.charAt(i) == '"') {
            return line.substring(i + 1, line.indexOf('"', i + 1));
        }
        int j = i;
        while (j < line.length() && ",} ".indexOf(line.charAt(j)) < 0) j++;
        return line.substring(i, j);
    }

    private static void bench(int frames) {
        PrintStream o = System.out;
        GalaxianSim sim = new GalaxianSim(1);
        java.util.Random r = new java.util.Random(7);
        long t0 = System.nanoTime();
        int episodes = 0;
        for (int i = 0; i < frames; i++) {
            if (sim.isTerminated()) {
                sim.reset(++episodes + 1);
            }
            sim.step(Action.toMask(r.nextInt(Action.COUNT)));
        }
        double s = (System.nanoTime() - t0) / 1e9;
        o.printf(Locale.ROOT, "raw simulation: %d frames in %.2f s = %.0f frames/s (single thread)%n", frames, s, frames / s);
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> m = new HashMap<>();
        for (int i = 1; i < args.length; i++) {
            if (args[i].startsWith("--") && i + 1 < args.length) {
                m.put(args[i].substring(2), args[++i]);
            } else {
                throw new IllegalArgumentException("bad argument " + args[i]);
            }
        }
        return m;
    }

    private static String req(Map<String, String> m, String k) {
        String v = m.get(k);
        if (v == null) {
            throw new IllegalArgumentException("--" + k + " is required");
        }
        return v;
    }

    private static int intOpt(Map<String, String> m, String k, int def) {
        return m.containsKey(k) ? Integer.parseInt(m.get(k)) : def;
    }

    /** Exposed for tests. */
    static EpisodeMetrics runOne(String policy, long seed, int frameSkip, int maxFrames) throws IOException {
        return EpisodeRunner.run(createPolicy(policy, null), seed, frameSkip, maxFrames).metrics;
    }
}
