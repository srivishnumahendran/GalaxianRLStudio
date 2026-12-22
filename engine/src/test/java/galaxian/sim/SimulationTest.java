package galaxian.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import galaxian.policy.RandomPolicy;
import galaxian.policy.ScriptedPolicy;
import galaxian.rl.EpisodeRunner;
import galaxian.rl.GalaxianEnv;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimulationTest {

    // ---------------------------------------------------------------- determinism and isolation

    @Test
    void sameSeedAndControlsGiveIdenticalTrace() {
        int[] controls = SimTestSupport.randomControls(11, 6000);
        String a = SimTestSupport.trace(new GalaxianSim(42), controls);
        String b = SimTestSupport.trace(new GalaxianSim(42), controls);
        assertEquals(a, b);
    }

    @Test
    void differentSeedsDiverge() {
        int[] controls = SimTestSupport.randomControls(11, 3000);
        assertNotEquals(SimTestSupport.trace(new GalaxianSim(1), controls),
                SimTestSupport.trace(new GalaxianSim(2), controls));
    }

    @Test
    void resetClearsAllEpisodeState() {
        int[] controls = SimTestSupport.randomControls(5, 5000);
        GalaxianSim used = new GalaxianSim(99);
        SimTestSupport.trace(used, SimTestSupport.randomControls(6, 7000)); // dirty it, possibly past game over
        used.reset(7);
        GalaxianSim fresh = new GalaxianSim(7);
        assertEquals(SimTestSupport.trace(fresh, controls), SimTestSupport.trace(used, controls));
        assertEquals(used.getMetrics().toMap(), fresh.getMetrics().toMap());
    }

    @Test
    void interleavedInstancesAreIndependent() {
        int[] ca = SimTestSupport.randomControls(1, 4000);
        int[] cb = SimTestSupport.randomControls(2, 4000);
        String aloneA = SimTestSupport.trace(new GalaxianSim(10), ca);
        String aloneB = SimTestSupport.trace(new GalaxianSim(20), cb);
        GalaxianSim a = new GalaxianSim(10);
        GalaxianSim b = new GalaxianSim(20);
        StringBuilder ta = new StringBuilder();
        StringBuilder tb = new StringBuilder();
        for (int i = 0; i < 4000; i++) {
            a.step(ca[i]);
            Snapshot.append(a, ta);
            ta.append('\n');
            b.step(cb[i]);
            Snapshot.append(b, tb);
            tb.append('\n');
        }
        assertEquals(aloneA, ta.toString());
        assertEquals(aloneB, tb.toString());
    }

    @Test
    void parallelThreadsMatchSequentialResults() throws Exception {
        List<Thread> threads = new ArrayList<>();
        String[] results = new String[8];
        for (int t = 0; t < 8; t++) {
            final int k = t;
            Thread th = new Thread(() -> results[k] = EpisodeRunner.run(new RandomPolicy(), 500 + k, 4, 18000).actions
                    + EpisodeRunner.run(new RandomPolicy(), 500 + k, 4, 18000).metrics.toMap());
            threads.add(th);
            th.start();
        }
        for (Thread th : threads) {
            th.join();
        }
        for (int k = 0; k < 8; k++) {
            EpisodeRunner.Result r = EpisodeRunner.run(new RandomPolicy(), 500 + k, 4, 18000);
            assertEquals(r.actions + r.metrics.toMap(), results[k]);
        }
    }

    // ---------------------------------------------------------------- controls

    @Test
    void shipMovesThreePixelsPerFrameWithinOriginalBounds() {
        GalaxianSim sim = new GalaxianSim(3);
        sim.step(Action.LEFT);
        assertEquals(397, sim.getPlayer().getPosX());
        for (int i = 0; i < 200; i++) {
            sim.step(Action.LEFT);
        }
        // original: moves while posX > 50, so it stops at 49
        assertEquals(49, sim.getPlayer().getPosX());
        for (int i = 0; i < 300; i++) {
            sim.step(Action.RIGHT);
        }
        if (sim.getPlayer() != null) {
            assertEquals(751, sim.getPlayer().getPosX()); // moves while posX < 750
        }
    }

    @Test
    void leftAndRightTogetherCancel() {
        GalaxianSim sim = new GalaxianSim(3);
        for (int i = 0; i < 50; i++) {
            sim.step(Action.LEFT | Action.RIGHT);
        }
        assertEquals(400, sim.getPlayer().getPosX());
    }

    @Test
    void invalidControlBitsAreRejected() {
        GalaxianSim sim = new GalaxianSim(3);
        assertThrows(IllegalArgumentException.class, () -> sim.step(8));
        assertThrows(IllegalArgumentException.class, () -> sim.step(-1));
        assertThrows(IllegalArgumentException.class, () -> Action.toMask(6));
    }

    // ---------------------------------------------------------------- shooting

    @Test
    void onlyOneShotInFlightAndMissPeriodIs65Frames() {
        GalaxianSim sim = new GalaxianSim(8);
        for (int i = 0; i < 120; i++) {
            sim.step(Action.LEFT); // park at x=49, left of the convoy's reach
        }
        List<Integer> fireFrames = new ArrayList<>();
        List<Integer> killFrames = new ArrayList<>();
        for (int i = 0; i < 1000 && sim.getPlayer() != null; i++) {
            sim.step(Action.FIRE);
            for (SimEvent e : sim.getEvents()) {
                if (e.type == SimEvent.Type.PLAYER_FIRE) fireFrames.add(sim.getFrame());
                if (e.type == SimEvent.Type.ENEMY_KILLED) killFrames.add(sim.getFrame());
            }
        }
        assertTrue(fireFrames.size() >= 3, "expected several shots, got " + fireFrames);
        for (int k = 1; k < fireFrames.size(); k++) {
            int prev = fireFrames.get(k - 1);
            int next = fireFrames.get(k);
            boolean hitBetween = killFrames.stream().anyMatch(f -> f >= prev && f < next);
            if (hitBetween) {
                assertTrue(next - prev < 65);
            } else {
                // 64 updates at 15 px/frame from y=932 to below -20, then one frame to clear
                assertEquals(65, next - prev, "miss period");
            }
        }
    }

    // ---------------------------------------------------------------- scoring and collisions

    @Test
    void killInFormationScoresBaseValue() {
        GalaxianSim sim = new GalaxianSim(1);
        sim.step(Action.FIRE);
        SimEvent kill = null;
        for (int i = 0; i < 60 && kill == null; i++) {
            sim.step(Action.NOOP);
            for (SimEvent e : sim.getEvents()) {
                if (e.type == SimEvent.Type.ENEMY_KILLED) kill = e;
            }
        }
        assertNotNull(kill, "a shot from the spawn point should hit the lowest convoy row");
        assertEquals(EnemyType.BLUE, kill.enemyType);
        assertFalse(kill.diving);
        assertEquals(30, kill.value);
        assertEquals(30, sim.getScore());
        assertEquals(45, sim.getNumberOfEnemies());
    }

    @Test
    void everyKillFollowsOriginalScoringRule() {
        int kills = 0;
        int divingKills = 0;
        int flagshipBonuses = 0;
        for (long seed = 0; seed < 4; seed++) {
            GalaxianSim sim = new GalaxianSim(seed);
            ScriptedPolicy p = new ScriptedPolicy();
            int bonus = 0;
            float lastX = 400;
            while (!sim.isTerminated() && sim.getFrame() < 18000) {
                if (sim.getPlayer() != null) lastX = sim.getPlayer().getPosX();
                int mask = Action.toMask(p.act(Observation.build(sim, lastX)));
                for (int k = 0; k < 4 && !sim.isTerminated(); k++) {
                    int before = sim.getScore();
                    sim.step(mask);
                    int gained = 0;
                    for (SimEvent e : sim.getEvents()) {
                        if (e.type == SimEvent.Type.FLAGSHIP_BONUS) {
                            assertTrue(e.value == 150 || e.value == 200 || e.value == 300 || e.value == 800);
                            bonus = e.value;
                            flagshipBonuses++;
                        }
                        if (e.type == SimEvent.Type.ENEMY_KILLED) {
                            int base = e.enemyType.score;
                            int expected = e.diving
                                    ? 2 * base + (e.enemyType == EnemyType.FLAGSHIP ? bonus : 0) : base;
                            assertEquals(expected, e.value, "points for " + e.enemyType + " diving=" + e.diving);
                            gained += e.value;
                            kills++;
                            if (e.diving) divingKills++;
                        }
                    }
                    assertEquals(gained, sim.getScore() - before, "score changes only through kills");
                }
            }
        }
        assertTrue(kills > 100 && divingKills > 0 && flagshipBonuses > 0,
                "kills=" + kills + " diving=" + divingKills + " bonuses=" + flagshipBonuses);
    }

    @Test
    void levelOneEnemiesStartWithoutAmmunition() {
        GalaxianSim sim = new GalaxianSim(5);
        for (int i = 0; i < GalaxianSim.ENEMY_SLOTS; i++) {
            Enemy e = sim.getEnemy(i);
            if (e != null) {
                assertEquals(0, e.getBulletsRemained()); // original: rd.nextInt(level) with level 1
            }
        }
        assertNull(sim.getEnemy(45));
        assertNull(sim.getEnemy(46));
        assertEquals(46, sim.getNumberOfEnemies());
    }

    // ---------------------------------------------------------------- lives, respawn, termination

    @Test
    void deathRespawnAndTermination() {
        GalaxianSim sim = new GalaxianSim(12);
        java.util.Random controls = new java.util.Random(3);
        int deaths = 0;
        int deathFrame = -1;
        boolean sawRespawn = false;
        while (!sim.isTerminated() && sim.getFrame() < 200000) {
            sim.step(controls.nextInt(8));
            for (SimEvent e : sim.getEvents()) {
                if (e.type == SimEvent.Type.PLAYER_HIT_BY_BULLET || e.type == SimEvent.Type.PLAYER_HIT_BY_ENEMY) {
                    deaths++;
                    deathFrame = sim.getFrame();
                    assertNull(sim.getPlayer());
                    assertEquals(GalaxianSim.START_LIVES - deaths, sim.getLives());
                }
                if (e.type == SimEvent.Type.PLAYER_RESPAWN) {
                    sawRespawn = true;
                    assertEquals(301, sim.getFrame() - deathFrame); // "more than 5000 ms"
                    // respawn happens before this frame's Player.update, so the ship may already have moved 3 px
                    assertTrue(Math.abs(Player.SPAWN_X - sim.getPlayer().getPosX()) <= 3);
                    assertEquals(Player.SPAWN_Y, sim.getPlayer().getPosY());
                }
            }
        }
        assertTrue(sim.isTerminated());
        assertTrue(sawRespawn);
        assertEquals(3, deaths);
        assertEquals(0, sim.getLives());
        assertEquals(GalaxianSim.Phase.PLAYING, sim.getPhase());
        int terminatedAt = sim.getFrame();
        int score = sim.getScore();
        while (sim.getPhase() != GalaxianSim.Phase.GAME_OVER) {
            sim.step(Action.FIRE);
            assertNull(sim.getPlayer());
        }
        assertEquals(241, sim.getFrame() - terminatedAt);
        assertEquals(score, sim.getScore());
        int frame = sim.getFrame();
        sim.step(Action.FIRE);
        assertEquals(frame, sim.getFrame(), "stepping after game over is a no-op");
        assertEquals(terminatedAt, sim.getMetrics().frames);
    }

    /**
     * Inactivity check. Under the original rules a ship that never moves from the spawn point is
     * never hit at level 1 (attackers overshoot the centre and level-1 enemies start unarmed).
     * The fidelity harness confirms the original code behaves the same. Its shaped reward is 0,
     * so survival alone is not rewarded; evaluation reports this "do nothing" reference too.
     */
    @Test
    void idleShipAtSpawnSurvivesButEarnsNothing() {
        for (long seed = 0; seed < 5; seed++) {
            GalaxianEnv env = new GalaxianEnv(4, 18000);
            env.reset(seed);
            GalaxianEnv.StepResult r = new GalaxianEnv.StepResult();
            double ret = 0;
            while (!env.isDone()) {
                env.step(Action.NOOP, r);
                ret += r.reward;
            }
            assertTrue(r.truncated, "idle ship survived to the time limit");
            assertEquals(0, env.sim().getScore());
            assertEquals(0.0, ret, 0.0);
        }
    }

    @Test
    void levelProgressionKeepsScoreAndLivesAndAddsFlagships() {
        GalaxianSim sim = new GalaxianSim(4);
        ScriptedPolicy p = new ScriptedPolicy();
        float lastX = 400;
        int clearedAt = -1;
        while (!sim.isTerminated() && sim.getLevel() < 3 && sim.getFrame() < 100000) {
            if (sim.getPlayer() != null) lastX = sim.getPlayer().getPosX();
            int mask = Action.toMask(p.act(Observation.build(sim, lastX)));
            for (int k = 0; k < 4; k++) {
                int level = sim.getLevel();
                sim.step(mask);
                for (SimEvent e : sim.getEvents()) {
                    if (e.type == SimEvent.Type.LEVEL_CLEARED) {
                        clearedAt = sim.getFrame();
                        assertEquals(0, sim.getNumberOfEnemies());
                        assertTrue(sim.isLevelTransition());
                    }
                    if (e.type == SimEvent.Type.LEVEL_START && sim.getLevel() > 1) {
                        assertEquals(level + 1, sim.getLevel());
                        assertEquals(301, sim.getFrame() - clearedAt);
                        assertTrue(sim.getEnemyBullets().isEmpty());
                    }
                }
            }
        }
        assertEquals(3, sim.getLevel(), "scripted policy should reach level 3 on this seed");
        assertEquals(48, sim.getNumberOfEnemies());
        assertNotNull(sim.getEnemy(45));
        assertNotNull(sim.getEnemy(46));
        assertTrue(sim.getScore() > 0);
    }

    // ---------------------------------------------------------------- observations

    @Test
    void observationsAreFiniteBoundedAndConsistent() {
        for (long seed = 0; seed < 4; seed++) {
            GalaxianEnv env = new GalaxianEnv(4, 18000);
            float[] o = env.reset(seed);
            RandomPolicy p = new RandomPolicy();
            p.reset(seed);
            GalaxianEnv.StepResult r = new GalaxianEnv.StepResult();
            while (true) {
                assertEquals(Observation.DIM, o.length);
                for (float v : o) {
                    assertTrue(Float.isFinite(v) && Math.abs(v) <= Observation.CLIP, "value " + v);
                }
                GalaxianSim sim = env.sim();
                assertEquals(sim.getPlayer() != null ? 1f : 0f, o[1]);
                assertEquals(sim.getLives() / 3f, o[6], 1e-6);
                if (env.isDone()) break;
                env.step(p.act(o), r);
                o = r.obs;
            }
        }
    }

    @Test
    void rewardIsScoreDeltaMinusLifePenalty() {
        GalaxianEnv env = new GalaxianEnv(4, 18000);
        float[] o = env.reset(21);
        RandomPolicy p = new RandomPolicy();
        p.reset(21);
        GalaxianEnv.StepResult r = new GalaxianEnv.StepResult();
        double total = 0;
        while (!env.isDone()) {
            env.step(p.act(o), r);
            o = r.obs;
            total += r.reward;
        }
        EpisodeMetrics m = env.sim().getMetrics();
        assertEquals(m.score * GalaxianEnv.SCORE_SCALE - GalaxianEnv.LIFE_PENALTY * m.livesLost, total, 1e-6);
    }

    @Test
    void truncationAtFrameLimit() {
        GalaxianEnv env = new GalaxianEnv(4, 1000);
        env.reset(3);
        GalaxianEnv.StepResult r = new GalaxianEnv.StepResult();
        int steps = 0;
        while (!env.isDone()) {
            env.step(galaxian.sim.Action.NOOP, r);
            steps++;
        }
        assertTrue(r.truncated || r.terminated);
        if (r.truncated) {
            assertEquals(1000, env.sim().getFrame());
            assertEquals(250, steps);
        }
        assertThrows(IllegalStateException.class, () -> env.step(0, r));
    }

    @Test
    void replayReproducesRecordedEpisode() {
        EpisodeRunner.Result r = EpisodeRunner.run(new ScriptedPolicy(), 77, 4, 18000);
        EpisodeMetrics m = EpisodeRunner.replay(77, r.actions, 4, 18000);
        assertEquals(r.metrics.toMap(), m.toMap());
    }
}
