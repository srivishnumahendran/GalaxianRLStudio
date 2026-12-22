package galaxian.sim;

import java.nio.file.Path;
import java.nio.file.Paths;

final class SimTestSupport {
    private SimTestSupport() {}

    static Path repoRoot() {
        String p = System.getProperty("repo.root");
        return p != null ? Paths.get(p).toAbsolutePath().normalize() : Paths.get("..").toAbsolutePath().normalize();
    }

    /** Runs frames with a fixed control mask and returns the concatenated snapshots (trace). */
    static String trace(GalaxianSim sim, int[] controls) {
        StringBuilder sb = new StringBuilder();
        for (int c : controls) {
            sim.step(c);
            Snapshot.append(sim, sb);
            sb.append('\n');
        }
        return sb.toString();
    }

    static int[] randomControls(long seed, int n) {
        java.util.Random r = new java.util.Random(seed);
        int[] c = new int[n];
        for (int i = 0; i < n; i++) {
            c[i] = r.nextInt(8);
        }
        return c;
    }
}
