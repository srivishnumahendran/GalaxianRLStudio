package galaxian.rl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import galaxian.policy.MlpPolicy;
import galaxian.policy.PolicyCheck;
import galaxian.sim.EpisodeMetrics;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Regression checks on the released policy and recorded held-out episodes (skipped if release/ is empty). */
class ReleasePolicyTest {
    private static Path release() {
        Path p = Paths.get("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("release"))) {
            p = p.getParent();
        }
        return p == null ? null : p.resolve("release");
    }

    @Test
    void exportedPolicyMatchesPyTorchLogits() throws Exception {
        Path r = release();
        assumeTrue(r != null && Files.exists(r.resolve("policy.json")) && Files.exists(r.resolve("policy_test_vectors.jsonl")));
        PolicyCheck pc = PolicyCheck.run(MlpPolicy.load(r.resolve("policy.json")), r.resolve("policy_test_vectors.jsonl"));
        assertTrue(pc.passed(1e-4), pc.toString());
    }

    @Test
    void recordedPpoEpisodesReproduceWithTheReleasedPolicy() throws Exception {
        Path r = release();
        assumeTrue(r != null && Files.exists(r.resolve("eval/heldout_ppo.jsonl")) && Files.exists(r.resolve("policy.json")));
        MlpPolicy policy = MlpPolicy.load(r.resolve("policy.json"));
        List<String> lines = Files.readAllLines(r.resolve("eval/heldout_ppo.jsonl"), StandardCharsets.UTF_8);
        for (String line : lines.subList(0, Math.min(10, lines.size()))) {
            long seed = (long) Double.parseDouble(Cli.jsonField(line, "seed"));
            EpisodeRunner.Result res = EpisodeRunner.run(policy.copy(), seed, 4, 18000);
            assertEquals(Cli.jsonField(line, "actions"), res.actions, "actions for seed " + seed);
            assertEquals((int) Double.parseDouble(Cli.jsonField(line, "score")), res.metrics.score, "score for seed " + seed);
            EpisodeMetrics m = EpisodeRunner.replay(seed, res.actions, 4, 18000);
            assertEquals(res.metrics.score, m.score);
        }
    }
}
