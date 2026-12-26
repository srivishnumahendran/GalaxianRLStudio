package galaxian.policy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Compares the Java forward pass with PyTorch test vectors written by rl/export_policy.py
 * (one JSON object per line: obs, logits, action).
 */
public final class PolicyCheck {
    public final int vectors;
    public final int argmaxMismatches;
    /** Mismatches where PyTorch's top two logits differ by more than {@link #TIE_MARGIN}. */
    public final int decisiveMismatches;
    public final double maxAbsLogitError;
    public static final double TIE_MARGIN = 1e-4;

    private PolicyCheck(int vectors, int argmaxMismatches, int decisiveMismatches, double maxAbsLogitError) {
        this.vectors = vectors;
        this.argmaxMismatches = argmaxMismatches;
        this.decisiveMismatches = decisiveMismatches;
        this.maxAbsLogitError = maxAbsLogitError;
    }

    public static PolicyCheck run(MlpPolicy policy, Path vectorFile) throws IOException {
        int n = 0;
        int mism = 0;
        int decisive = 0;
        double maxErr = 0;
        for (String line : Files.readAllLines(vectorFile, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            MiniJson.Obj o = MiniJson.parse(line).asObj();
            float[] obs = o.floats("obs");
            float[] ref = o.floats("logits");
            float[] z = policy.logits(obs);
            int best = 0;
            for (int i = 0; i < z.length; i++) {
                maxErr = Math.max(maxErr, Math.abs(z[i] - ref[i]));
                if (z[i] > z[best]) {
                    best = i;
                }
            }
            int refAction = (int) o.num("action");
            if (best != refAction) {
                mism++;
                if (Math.abs(ref[refAction] - ref[best]) > TIE_MARGIN) {
                    decisive++;
                }
            }
            n++;
        }
        return new PolicyCheck(n, mism, decisive, maxErr);
    }

    public boolean passed(double tolerance) {
        return vectors > 0 && decisiveMismatches == 0 && maxAbsLogitError <= tolerance;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%d vectors, max |logit error| %.3g, argmax mismatches %d (decisive %d)",
                vectors, maxAbsLogitError, argmaxMismatches, decisiveMismatches);
    }
}
