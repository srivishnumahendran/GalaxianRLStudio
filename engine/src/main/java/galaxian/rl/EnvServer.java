package galaxian.rl;

import galaxian.sim.Action;
import galaxian.sim.EpisodeMetrics;
import galaxian.sim.Observation;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Batched environment host for the Python training/evaluation adapter.
 *
 * <p>One long-lived JVM process hosts N independent {@link GalaxianEnv} instances (no shared
 * mutable state) and talks over stdin/stdout with a little-endian binary protocol, so one
 * message steps all N environments. Nothing else is written to stdout.
 *
 * <pre>
 * handshake (server -> client): int32 magic 'GALX', int32 contract, int32 obs_dim, int32 n_actions,
 *                                int32 num_envs, int32 frame_skip, int32 max_frames, int32 n_metrics,
 *                                int32 len + UTF-8 comma-separated metric names
 * 'R' int32 env int64 seed  -> obs float32[obs_dim]
 * 'S' uint8[num_envs] actions -> per env: obs float32[obs_dim], float32 reward, uint8 terminated,
 *                                uint8 truncated, uint8[2] pad, float32[n_metrics] (zeros unless done)
 * 'Q'                        -> exit
 * </pre>
 */
public final class EnvServer {
    public static final int MAGIC = 0x584C4147; // "GALX" little-endian
    public static final String[] METRICS = {
        "score", "frames", "level_reached", "levels_cleared", "lives_lost", "kills", "shots_fired",
        "shots_hit", "deaths_by_bullet", "deaths_by_collision", "frames_idle", "frames_alive", "agent_steps"
    };

    private EnvServer() {}

    public static void serve(int numEnvs, int frameSkip, int maxFrames, InputStream rawIn, OutputStream rawOut)
            throws IOException {
        if (numEnvs < 1 || numEnvs > 256) {
            throw new IllegalArgumentException("num_envs must be 1..256");
        }
        DataInputStream in = new DataInputStream(new BufferedInputStream(rawIn, 1 << 16));
        OutputStream out = new BufferedOutputStream(rawOut, 1 << 16);
        GalaxianEnv[] envs = new GalaxianEnv[numEnvs];
        for (int i = 0; i < numEnvs; i++) {
            envs[i] = new GalaxianEnv(frameSkip, maxFrames);
        }
        byte[] names = String.join(",", METRICS).getBytes(StandardCharsets.UTF_8);
        ByteBuffer hs = ByteBuffer.allocate(36 + names.length).order(ByteOrder.LITTLE_ENDIAN);
        hs.putInt(MAGIC).putInt(GalaxianEnv.CONTRACT_VERSION).putInt(Observation.DIM).putInt(Action.COUNT)
          .putInt(numEnvs).putInt(frameSkip).putInt(maxFrames).putInt(METRICS.length).putInt(names.length).put(names);
        out.write(hs.array());
        out.flush();

        int record = Observation.DIM * 4 + 8 + METRICS.length * 4;
        ByteBuffer stepBuf = ByteBuffer.allocate(record * numEnvs).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer obsBuf = ByteBuffer.allocate(Observation.DIM * 4).order(ByteOrder.LITTLE_ENDIAN);
        byte[] actions = new byte[numEnvs];
        byte[] header = new byte[12];
        GalaxianEnv.StepResult r = new GalaxianEnv.StepResult();

        while (true) {
            int cmd;
            try {
                cmd = in.readUnsignedByte();
            } catch (EOFException e) {
                return; // client went away
            }
            if (cmd == 'Q') {
                return;
            } else if (cmd == 'R') {
                in.readFully(header);
                ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
                int env = h.getInt();
                long seed = h.getLong();
                if (env < 0 || env >= numEnvs) {
                    throw new IOException("bad env index " + env);
                }
                float[] obs = envs[env].reset(seed);
                obsBuf.clear();
                for (float v : obs) {
                    obsBuf.putFloat(v);
                }
                out.write(obsBuf.array());
                out.flush();
            } else if (cmd == 'S') {
                in.readFully(actions);
                stepBuf.clear();
                for (int i = 0; i < numEnvs; i++) {
                    int a = actions[i];
                    if (a < 0 || a >= Action.COUNT) {
                        throw new IOException("bad action " + a + " for env " + i);
                    }
                    envs[i].step(a, r);
                    for (float v : r.obs) {
                        stepBuf.putFloat(v);
                    }
                    stepBuf.putFloat((float) r.reward);
                    stepBuf.put((byte) (r.terminated ? 1 : 0)).put((byte) (r.truncated ? 1 : 0)).put((byte) 0).put((byte) 0);
                    if (r.terminated || r.truncated) {
                        EpisodeMetrics m = envs[i].sim().getMetrics();
                        float[] vals = {m.score, m.frames, m.levelReached, m.levelsCleared, m.livesLost, m.kills,
                            m.shotsFired, m.shotsHit, m.deathsByBullet, m.deathsByCollision, m.framesIdle,
                            m.framesAlive, envs[i].agentSteps()};
                        for (float v : vals) {
                            stepBuf.putFloat(v);
                        }
                    } else {
                        for (int k = 0; k < METRICS.length; k++) {
                            stepBuf.putFloat(0f);
                        }
                    }
                }
                out.write(stepBuf.array(), 0, stepBuf.position());
                out.flush();
            } else {
                throw new IOException("unknown command " + cmd);
            }
        }
    }
}
