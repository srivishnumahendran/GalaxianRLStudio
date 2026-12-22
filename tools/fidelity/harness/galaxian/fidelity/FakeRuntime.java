package galaxian.fidelity;

import galaxian.sim.SeedMix;
import java.util.Random;

/**
 * Replaces the original's clock and unseeded generators (by source rewriting, see run.sh):
 * time advances exactly one 60 FPS frame per update, and the k-th {@code new Random()} of the
 * episode is seeded with {@link SeedMix#stream}.
 */
public final class FakeRuntime {
    public static long seed;
    public static long streams;
    public static long frame;

    private FakeRuntime() {}

    public static long millis() { return frame * 50L / 3L; }          // 1000/60 ms per frame
    public static long nanos() { return frame * 50_000_000L / 3L; }
    public static Random newRandom() { return new Random(SeedMix.stream(seed, streams++)); }
}
