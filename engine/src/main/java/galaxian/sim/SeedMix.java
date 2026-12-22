package galaxian.sim;

/**
 * Derives the seed of each random generator in an episode.
 *
 * <p>The original game created an unseeded {@code new Random()} for the game updater (one per
 * level) and for every enemy. The simulation keeps that structure, so random draws happen in the
 * same streams and order as the original, but seeds the k-th generator of an episode with
 * {@code stream(episodeSeed, k)}. The fidelity harness (tools/fidelity) uses the same function.
 */
public final class SeedMix {
    private SeedMix() {}

    public static long stream(long episodeSeed, long k) {
        long z = episodeSeed * 0x9E3779B97F4A7C15L + (k + 1) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
