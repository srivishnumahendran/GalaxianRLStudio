package galaxian.policy;

import galaxian.sim.Action;
import galaxian.sim.Observation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java forward pass of an exported PPO actor network (MLP, tanh hidden layers, linear logits).
 * Acts greedily (argmax of logits), as in the frozen evaluation protocol.
 *
 * <p>Export format (written by rl/export_policy.py), minimal JSON:
 * <pre>{"format":"galaxian-mlp-v1","obs_dim":103,"n_actions":6,"activation":"tanh",
 *  "layers":[{"in":103,"out":128,"w":[...row-major out x in...],"b":[...]}, ...],
 *  "id":"ppo","label":"...","checkpoint":"...","checkpoint_sha256":"..."}</pre>
 */
public final class MlpPolicy implements Policy {
    private final String id;
    private final String label;
    private final String checkpoint;
    private final float[][] weights;
    private final float[][] biases;
    private final int[] inSizes;
    private final int[] outSizes;
    private final float[] probs = new float[Action.COUNT];
    private final float[] logits = new float[Action.COUNT];

    private MlpPolicy(String id, String label, String checkpoint, List<float[]> w, List<float[]> b,
                      List<int[]> shapes) {
        this.id = id;
        this.label = label;
        this.checkpoint = checkpoint;
        int n = w.size();
        weights = new float[n][];
        biases = new float[n][];
        inSizes = new int[n];
        outSizes = new int[n];
        for (int i = 0; i < n; i++) {
            weights[i] = w.get(i);
            biases[i] = b.get(i);
            inSizes[i] = shapes.get(i)[0];
            outSizes[i] = shapes.get(i)[1];
            if (weights[i].length != inSizes[i] * outSizes[i] || biases[i].length != outSizes[i]) {
                throw new IllegalArgumentException("layer " + i + " has inconsistent sizes");
            }
            if (i > 0 && inSizes[i] != outSizes[i - 1]) {
                throw new IllegalArgumentException("layer " + i + " input does not match previous output");
            }
        }
        if (inSizes[0] != Observation.DIM) {
            throw new IllegalArgumentException("policy expects " + inSizes[0] + " inputs, observation has " + Observation.DIM);
        }
        if (outSizes[n - 1] != Action.COUNT) {
            throw new IllegalArgumentException("policy has " + outSizes[n - 1] + " outputs, expected " + Action.COUNT);
        }
    }

    public static MlpPolicy load(Path file) throws IOException {
        return parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), file.toString());
    }

    /** Parses an exported policy document; {@code source} is only used in error messages. */
    public static MlpPolicy parse(String text, String source) throws IOException {
        MiniJson.Obj root;
        try {
            root = MiniJson.parse(text).asObj();
        } catch (IllegalArgumentException e) {
            throw new IOException("invalid policy JSON in " + source + ": " + e.getMessage());
        }
        if (!"galaxian-mlp-v1".equals(root.str("format"))) {
            throw new IOException("unsupported policy format in " + source);
        }
        if (!"tanh".equals(root.str("activation"))) {
            throw new IOException("unsupported activation " + root.str("activation"));
        }
        List<float[]> w = new ArrayList<>();
        List<float[]> b = new ArrayList<>();
        List<int[]> shapes = new ArrayList<>();
        for (MiniJson.Value layer : root.arr("layers")) {
            MiniJson.Obj l = layer.asObj();
            shapes.add(new int[] {(int) l.num("in"), (int) l.num("out")});
            w.add(l.floats("w"));
            b.add(l.floats("b"));
        }
        return new MlpPolicy(root.str("id"), root.str("label"), root.str("checkpoint"), w, b, shapes);
    }

    /** A new instance sharing the (immutable) weights, with its own scratch state. */
    public MlpPolicy copy() {
        return new MlpPolicy(this);
    }

    private MlpPolicy(MlpPolicy o) {
        this.id = o.id;
        this.label = o.label;
        this.checkpoint = o.checkpoint;
        this.weights = o.weights;
        this.biases = o.biases;
        this.inSizes = o.inSizes;
        this.outSizes = o.outSizes;
    }

    @Override public String id() { return id; }
    @Override public String label() { return label; }
    @Override public boolean trained() { return true; }
    @Override public void reset(long episodeSeed) { }
    public String checkpoint() { return checkpoint; }

    /** Raw logits for an observation (used by parity tests against PyTorch). */
    public float[] logits(float[] obs) {
        float[] x = obs;
        for (int layer = 0; layer < weights.length; layer++) {
            int in = inSizes[layer];
            int out = outSizes[layer];
            float[] w = weights[layer];
            float[] y = new float[out];
            for (int r = 0; r < out; r++) {
                double acc = biases[layer][r];
                int base = r * in;
                for (int c = 0; c < in; c++) {
                    acc += (double) w[base + c] * x[c];
                }
                y[r] = layer < weights.length - 1 ? (float) Math.tanh(acc) : (float) acc;
            }
            x = y;
        }
        return x;
    }

    @Override
    public int act(float[] obs) {
        float[] z = logits(obs);
        System.arraycopy(z, 0, logits, 0, Action.COUNT);
        int best = 0;
        double max = z[0];
        for (int i = 1; i < z.length; i++) {
            if (z[i] > max) {
                max = z[i];
                best = i;
            }
        }
        double sum = 0;
        for (int i = 0; i < z.length; i++) {
            sum += Math.exp(z[i] - max);
        }
        for (int i = 0; i < z.length; i++) {
            probs[i] = (float) (Math.exp(z[i] - max) / sum);
        }
        return best;
    }

    @Override
    public float[] lastActionProbabilities() {
        return probs.clone();
    }
}
