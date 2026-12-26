package galaxian.rl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import galaxian.policy.NoopPolicy;
import galaxian.policy.Policy;
import galaxian.policy.RandomPolicy;
import galaxian.policy.ScriptedPolicy;
import galaxian.sim.EpisodeMetrics;
import galaxian.sim.GalaxianSim;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

/** The streaming (browser) path, batch evaluation and the Python bridge must agree exactly. */
class EngineParityTest {

    private static EpisodeMetrics drive(FrameDriver d, long seed) {
        d.reset(seed);
        while (!d.episodeOver()) {
            d.stepFrame();
        }
        return d.sim().getMetrics();
    }

    @Test
    void frameDriverMatchesEpisodeRunnerForEveryBaseline() {
        Policy[] live = {new RandomPolicy(), new ScriptedPolicy(), new NoopPolicy()};
        Policy[] batch = {new RandomPolicy(), new ScriptedPolicy(), new NoopPolicy()};
        for (int k = 0; k < live.length; k++) {
            for (long seed = 40; seed < 43; seed++) {
                EpisodeRunner.Result r = EpisodeRunner.run(batch[k], seed, 4, 18000);
                FrameDriver d = FrameDriver.live(live[k], 4, 18000);
                EpisodeMetrics m = drive(d, seed);
                assertEquals(r.actions, d.actions(), live[k].id() + " seed " + seed);
                assertEquals(r.metrics.toMap(), m.toMap(), live[k].id() + " seed " + seed);
            }
        }
    }

    @Test
    void replayDriverReproducesRecordedEpisode() {
        EpisodeRunner.Result r = EpisodeRunner.run(new ScriptedPolicy(), 9, 4, 18000);
        FrameDriver d = FrameDriver.replay(r.actions, new ScriptedPolicy(), 4, 18000);
        EpisodeMetrics m = drive(d, 9);
        assertEquals(r.metrics.toMap(), m.toMap());
        assertEquals(r.actions, d.actions());
        // after a terminated episode the driver plays out the presentation delay to GAME_OVER
        if (m.terminated) {
            while (d.sim().getPhase() != GalaxianSim.Phase.GAME_OVER) {
                assertFalse(d.stepFrame());
            }
            assertEquals(r.metrics.toMap(), d.sim().getMetrics().toMap());
        }
    }

    @Test
    void envServerProtocolRoundTrip() throws Exception {
        ByteArrayOutputStream cmd = new ByteArrayOutputStream();
        ByteBuffer b = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        b.put((byte) 'R').putInt(0).putLong(123L);
        cmd.write(b.array());
        cmd.write(new byte[] {'S', 3});
        cmd.write('Q');
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EnvServer.serve(1, 4, 18000, new ByteArrayInputStream(cmd.toByteArray()), out);
        ByteBuffer o = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(EnvServer.MAGIC, o.getInt());
        assertEquals(GalaxianEnv.CONTRACT_VERSION, o.getInt());
        int dim = o.getInt();
        assertEquals(galaxian.sim.Observation.DIM, dim);
        assertEquals(6, o.getInt());
        assertEquals(1, o.getInt());
        assertEquals(4, o.getInt());
        assertEquals(18000, o.getInt());
        int nMetrics = o.getInt();
        byte[] names = new byte[o.getInt()];
        o.get(names);
        assertTrue(new String(names).startsWith("score,frames"));
        // reset observation equals the Java env's
        GalaxianEnv ref = new GalaxianEnv(4, 18000);
        float[] expected = ref.reset(123L);
        for (int i = 0; i < dim; i++) {
            assertEquals(expected[i], o.getFloat(), 0f);
        }
        GalaxianEnv.StepResult sr = ref.step(3, new GalaxianEnv.StepResult());
        for (int i = 0; i < dim; i++) {
            assertEquals(sr.obs[i], o.getFloat(), 0f);
        }
        assertEquals((float) sr.reward, o.getFloat(), 0f);
        assertEquals(0, o.get());
        assertEquals(0, o.get());
        o.get();
        o.get();
        assertEquals(nMetrics * 4, o.remaining());
    }
}
