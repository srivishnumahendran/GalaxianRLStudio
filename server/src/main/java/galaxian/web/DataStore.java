package galaxian.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import galaxian.policy.MlpPolicy;
import galaxian.policy.NoopPolicy;
import galaxian.policy.Policy;
import galaxian.policy.RandomPolicy;
import galaxian.policy.ScriptedPolicy;
import galaxian.rl.EpisodeRunner;
import galaxian.sim.EpisodeMetrics;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Read-only release data: the exported PPO policy, evaluation results and saved replays.
 * Loaded once at start-up from GRS_DATA_DIR, or from the copy bundled in the jar (/data).
 * Users can only choose among these fixed items; no path or model comes from a request.
 */
public final class DataStore {
    private static final Logger LOG = LoggerFactory.getLogger(DataStore.class);
    static final String POLICY_FILE = "policy.json";
    static final String RESULTS_FILE = "results.json";
    static final String REPLAYS_FILE = "replays.json";

    private final ObjectMapper json = new ObjectMapper();
    private final MlpPolicy ppo;
    private final String ppoError;
    private final byte[] resultsJson;
    private final Map<String, Replay> replays;
    private final List<Map<String, Object>> replayIndex;

    public static final class Replay {
        public final String id;
        public final String policy;
        public final String label;
        public final long seed;
        public final String actions;
        public final int frameSkip;
        public final int maxFrames;
        public final int score;
        public final int frames;
        public final String recorded;

        Replay(JsonNode n) {
            id = n.get("id").asText();
            policy = n.get("policy").asText();
            label = n.path("label").asText(policy);
            seed = n.get("seed").asLong();
            actions = n.get("actions").asText();
            frameSkip = n.get("frame_skip").asInt();
            maxFrames = n.get("max_frames").asInt();
            score = n.get("score").asInt();
            frames = n.get("frames").asInt();
            recorded = n.path("recorded").asText("");
        }
    }

    public DataStore(Path dir) {
        MlpPolicy p = null;
        String err = null;
        try {
            String text = read(dir, POLICY_FILE);
            if (text == null) {
                err = "no trained policy bundled";
            } else {
                p = MlpPolicy.parse(text, POLICY_FILE);
            }
        } catch (IOException | RuntimeException e) {
            err = "trained policy failed to load: " + e.getMessage();
        }
        ppo = p;
        ppoError = err;
        if (err != null) {
            LOG.warn(err);
        }

        byte[] results;
        try {
            String r = read(dir, RESULTS_FILE);
            results = (r != null ? r : "{\"available\":false}").getBytes(StandardCharsets.UTF_8);
        } catch (IOException e) {
            results = "{\"available\":false}".getBytes(StandardCharsets.UTF_8);
        }
        resultsJson = results;

        Map<String, Replay> map = new LinkedHashMap<>();
        List<Map<String, Object>> index = new ArrayList<>();
        try {
            String r = read(dir, REPLAYS_FILE);
            if (r != null) {
                for (JsonNode n : json.readTree(r).get("replays")) {
                    Replay rep = new Replay(n);
                    // Verify every replay by deterministic re-simulation before offering it.
                    EpisodeMetrics m = EpisodeRunner.replay(rep.seed, rep.actions, rep.frameSkip, rep.maxFrames);
                    if (m.score != rep.score || m.frames != rep.frames) {
                        LOG.warn("replay {} does not reproduce (score {} vs {}); skipped", rep.id, m.score, rep.score);
                        continue;
                    }
                    map.put(rep.id, rep);
                    Map<String, Object> meta = new LinkedHashMap<>();
                    meta.put("id", rep.id);
                    meta.put("policy", rep.policy);
                    meta.put("label", rep.label);
                    meta.put("seed", rep.seed);
                    meta.put("score", rep.score);
                    meta.put("frames", rep.frames);
                    meta.put("seconds", Math.round(rep.frames / 6.0) / 10.0);
                    meta.put("recorded", rep.recorded);
                    index.add(meta);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("replays failed to load: {}", e.getMessage());
        }
        replays = Collections.unmodifiableMap(map);
        replayIndex = Collections.unmodifiableList(index);
        LOG.info("data: ppo={}, replays={}, results={} bytes", ppo != null ? ppo.checkpoint() : "unavailable",
                replays.size(), resultsJson.length);
    }

    private static String read(Path dir, String name) throws IOException {
        if (dir != null) {
            Path f = dir.resolve(name);
            return Files.exists(f) ? new String(Files.readAllBytes(f), StandardCharsets.UTF_8) : null;
        }
        try (InputStream in = DataStore.class.getResourceAsStream("/data/" + name)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** New policy instance for one session, or null if the id is not offered. */
    public Policy newPolicy(String id) {
        switch (id) {
            case "random": return new RandomPolicy();
            case "scripted": return new ScriptedPolicy();
            case "noop": return new NoopPolicy();
            case "ppo": return ppo == null ? null : ppo.copy();
            default: return null;
        }
    }

    public List<Map<String, Object>> policies() {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(policyInfo("ppo", ppo != null ? ppo.label() : "PPO (trained)", true, ppo != null,
                ppo != null ? ppo.checkpoint() : ppoError));
        out.add(policyInfo("scripted", "Scripted baseline", false, true, "hand-written rules on the same observation"));
        out.add(policyInfo("random", "Random baseline", false, true, "uniform random actions, seeded"));
        out.add(policyInfo("noop", "Do-nothing reference", false, true, "never moves or fires"));
        return out;
    }

    private static Map<String, Object> policyInfo(String id, String label, boolean trained, boolean available, String note) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("label", label);
        m.put("trained", trained);
        m.put("available", available);
        m.put("note", note);
        return m;
    }

    public boolean ppoAvailable() { return ppo != null; }
    public byte[] resultsJson() { return resultsJson; }
    public Replay replay(String id) { return replays.get(id); }
    public List<Map<String, Object>> replayIndex() { return replayIndex; }
}
