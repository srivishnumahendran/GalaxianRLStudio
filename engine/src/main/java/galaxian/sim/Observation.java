package galaxian.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * Structured game-state observation (version {@value #VERSION}), the only input any policy
 * (random, scripted or trained) receives. It is built from simulation state, not pixels.
 *
 * <p>Layout ({@value #DIM} floats, all finite and within [-{@value #CLIP}, {@value #CLIP}]):
 * <pre>
 *  [0..12]   globals (13)
 *     0 ship x / 800                    7 enemies remaining / 48
 *     1 ship present (0/1)              8 formation offset / 50  (convoy sways +-50 px)
 *     2 can fire (ship present, no shot) 9 formation direction (+1 right, -1 left)
 *     3 own shot in flight (0/1)       10 level transition (0/1)
 *     4 own shot dx / 400              11 respawn wait remaining / 300
 *     5 own shot y / 1100              12 min(level, 5) / 5
 *     6 lives / 3
 *  [13..42]  10 convoy columns x 3: in-formation count / 6, column dx / 800, lowest in-formation y / 1100
 *  [43..72]  6 nearest out-of-formation enemies x 5: present, dx / 400, dy / 1100, vx / 8, vy / 8
 *  [73..102] 6 nearest enemy bullets x 5:          present, dx / 400, dy / 1100, vx / 4, vy / 8
 * </pre>
 * dx/dy are relative to the ship (or to its last position while it is destroyed). Slots are
 * ordered nearest first by Euclidean distance; empty slots are all zero.
 */
public final class Observation {
    public static final int VERSION = 1;
    public static final int GLOBALS = 13;
    public static final int COLUMNS = 10;
    public static final int COLUMN_FEATURES = 3;
    public static final int DIVER_SLOTS = 6;
    public static final int BULLET_SLOTS = 6;
    public static final int SLOT_FEATURES = 5;
    public static final int COLUMN_OFFSET = GLOBALS;
    public static final int DIVER_OFFSET = COLUMN_OFFSET + COLUMNS * COLUMN_FEATURES;
    public static final int BULLET_OFFSET = DIVER_OFFSET + DIVER_SLOTS * SLOT_FEATURES;
    public static final int DIM = BULLET_OFFSET + BULLET_SLOTS * SLOT_FEATURES;
    public static final float CLIP = 5f;

    /** Convoy column x positions at formation offset 0. */
    public static final int FIRST_COLUMN_X = 130;
    public static final int COLUMN_SPACING = 60;

    private Observation() {}

    /** Reference point for relative features; the last ship position is remembered by the caller. */
    public static float[] build(GalaxianSim sim, float refX) {
        float[] o = new float[DIM];
        write(sim, refX, o);
        return o;
    }

    public static void write(GalaxianSim sim, float refX, float[] o) {
        java.util.Arrays.fill(o, 0f);
        Player p = sim.getPlayer();
        float px = p != null ? p.getPosX() : refX;
        float py = Player.SPAWN_Y;

        o[0] = px / GalaxianSim.WORLD_WIDTH;
        o[1] = p != null ? 1f : 0f;
        o[2] = (p != null && !p.isHasShot()) ? 1f : 0f;
        if (p != null && p.isHasShot() && p.getBullet() != null) {
            o[3] = 1f;
            o[4] = (p.getBullet().getPosX() - px) / 400f;
            o[5] = p.getBullet().getPosY() / (float) GalaxianSim.WORLD_HEIGHT;
        }
        o[6] = sim.getLives() / 3f;
        o[7] = sim.getNumberOfEnemies() / 48f;

        float offset = 0f;
        float direction = 0f;
        for (int i = 0; i < GalaxianSim.ENEMY_SLOTS; i++) {
            Enemy e = sim.getEnemy(i);
            if (e != null) {
                offset = e.getInGroupX() - e.getInitialX();
                direction = Math.signum(e.getFormationDirection());
                break;
            }
        }
        o[8] = offset / 50f;
        o[9] = direction;
        o[10] = sim.isLevelTransition() ? 1f : 0f;
        o[11] = sim.respawnFramesLeft() / 300f;
        o[12] = Math.min(sim.getLevel(), 5) / 5f;

        // convoy columns
        int[] counts = new int[COLUMNS];
        float[] lowest = new float[COLUMNS];
        List<Enemy> divers = new ArrayList<>();
        for (int i = 0; i < GalaxianSim.ENEMY_SLOTS; i++) {
            Enemy e = sim.getEnemy(i);
            if (e == null) {
                continue;
            }
            if (e.isInGroup()) {
                int col = Math.round((e.getInitialX() - FIRST_COLUMN_X) / COLUMN_SPACING);
                if (col >= 0 && col < COLUMNS) {
                    counts[col]++;
                    lowest[col] = Math.max(lowest[col], e.getPosY());
                }
            } else {
                divers.add(e);
            }
        }
        for (int c = 0; c < COLUMNS; c++) {
            int base = COLUMN_OFFSET + c * COLUMN_FEATURES;
            float colX = FIRST_COLUMN_X + c * COLUMN_SPACING + offset;
            o[base] = counts[c] / 6f;
            o[base + 1] = (colX - px) / 800f;
            o[base + 2] = lowest[c] / GalaxianSim.WORLD_HEIGHT;
        }

        // out-of-formation enemies, nearest first
        final float fx = px;
        divers.sort((a, b) -> Float.compare(dist2(a.getPosX(), a.getPosY(), fx, py), dist2(b.getPosX(), b.getPosY(), fx, py)));
        for (int k = 0; k < Math.min(DIVER_SLOTS, divers.size()); k++) {
            Enemy e = divers.get(k);
            int base = DIVER_OFFSET + k * SLOT_FEATURES;
            float vx = e.isActivated() ? e.getSpeedX() : 0f;
            float vy = e.isActivated() ? e.getSpeedY() : 5f; // returning enemies drop 5 px/frame
            o[base] = 1f;
            o[base + 1] = (e.getPosX() - px) / 400f;
            o[base + 2] = (e.getPosY() - py) / GalaxianSim.WORLD_HEIGHT;
            o[base + 3] = vx / 8f;
            o[base + 4] = vy / 8f;
        }

        // enemy bullets, nearest first
        List<EnemyBullet> bullets = new ArrayList<>(sim.getEnemyBullets());
        bullets.sort((a, b) -> Float.compare(dist2(a.getPosX(), a.getPosY(), fx, py), dist2(b.getPosX(), b.getPosY(), fx, py)));
        for (int k = 0; k < Math.min(BULLET_SLOTS, bullets.size()); k++) {
            EnemyBullet b = bullets.get(k);
            int base = BULLET_OFFSET + k * SLOT_FEATURES;
            o[base] = 1f;
            o[base + 1] = (b.getPosX() - px) / 400f;
            o[base + 2] = (b.getPosY() - py) / GalaxianSim.WORLD_HEIGHT;
            o[base + 3] = b.getSpeedX() / 4f;
            o[base + 4] = b.getSpeedY() / 8f;
        }

        for (int i = 0; i < DIM; i++) {
            float v = o[i];
            if (Float.isNaN(v)) {
                throw new IllegalStateException("NaN in observation index " + i);
            }
            o[i] = Math.max(-CLIP, Math.min(CLIP, v));
        }
    }

    private static float dist2(float x, float y, float px, float py) {
        float dx = x - px;
        float dy = y - py;
        return dx * dx + dy * dy;
    }
}
