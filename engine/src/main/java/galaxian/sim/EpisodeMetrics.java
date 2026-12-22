package galaxian.sim;

import java.util.LinkedHashMap;
import java.util.Map;

/** Per-episode counters. Collected by the simulation; never used by the rules. */
public final class EpisodeMetrics {
    public long seed;
    public int frames;
    public int score;
    public int levelReached = 1;
    public int levelsCleared;
    public int livesLost;
    public int deathsByBullet;
    public int deathsByCollision;
    public int kills;
    public int killsBlue;
    public int killsPurple;
    public int killsRed;
    public int killsFlagship;
    public int divingKills;
    public int flagshipBonusPoints;
    public int shotsFired;
    public int shotsHit;
    /** Frames in which the ship existed (not exploded / awaiting respawn). */
    public int framesAlive;
    /** Alive frames in which the controls actually moved the ship. */
    public int framesMoving;
    /** Alive frames with no movement and no fire control held. */
    public int framesIdle;
    public boolean terminated;
    public boolean truncated;

    public double accuracy() {
        return shotsFired == 0 ? 0.0 : (double) shotsHit / shotsFired;
    }

    public double idleFraction() {
        return framesAlive == 0 ? 0.0 : (double) framesIdle / framesAlive;
    }

    void recordKill(EnemyType type, boolean diving) {
        kills++;
        shotsHit++;
        if (diving) {
            divingKills++;
        }
        switch (type) {
            case BLUE: killsBlue++; break;
            case PURPLE: killsPurple++; break;
            case RED: killsRed++; break;
            case FLAGSHIP: killsFlagship++; break;
            default: break;
        }
    }

    /** Ordered field map used for CSV/JSON output; keys are stable. */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("seed", seed);
        m.put("score", score);
        m.put("frames", frames);
        m.put("seconds", frames / (double) GalaxianSim.FPS);
        m.put("level_reached", levelReached);
        m.put("levels_cleared", levelsCleared);
        m.put("lives_lost", livesLost);
        m.put("deaths_by_bullet", deathsByBullet);
        m.put("deaths_by_collision", deathsByCollision);
        m.put("kills", kills);
        m.put("kills_blue", killsBlue);
        m.put("kills_purple", killsPurple);
        m.put("kills_red", killsRed);
        m.put("kills_flagship", killsFlagship);
        m.put("diving_kills", divingKills);
        m.put("flagship_bonus_points", flagshipBonusPoints);
        m.put("shots_fired", shotsFired);
        m.put("shots_hit", shotsHit);
        m.put("accuracy", round4(accuracy()));
        m.put("frames_alive", framesAlive);
        m.put("frames_moving", framesMoving);
        m.put("idle_fraction", round4(idleFraction()));
        m.put("terminated", terminated);
        m.put("truncated", truncated);
        return m;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
