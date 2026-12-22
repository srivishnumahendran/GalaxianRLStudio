package galaxian.sim;

/**
 * Something that happened during one frame. Used for sound, visual effects and metrics; it never
 * feeds back into the rules.
 */
public final class SimEvent {
    public enum Type {
        PLAYER_FIRE,
        ENEMY_KILLED,
        FLAGSHIP_BONUS,
        ENEMY_DIVE,
        PLAYER_HIT_BY_BULLET,
        PLAYER_HIT_BY_ENEMY,
        PLAYER_RESPAWN,
        LEVEL_CLEARED,
        LEVEL_START,
        GAME_OVER
    }

    public final Type type;
    public final float x;
    public final float y;
    /** Points awarded (ENEMY_KILLED / FLAGSHIP_BONUS), level number (LEVEL_*), otherwise 0. */
    public final int value;
    /** Enemy type for ENEMY_KILLED / ENEMY_DIVE / PLAYER_HIT_BY_ENEMY, otherwise null. */
    public final EnemyType enemyType;
    /** True when the killed enemy was attacking (diving) at the time. */
    public final boolean diving;

    SimEvent(Type type, float x, float y, int value, EnemyType enemyType, boolean diving) {
        this.type = type;
        this.x = x;
        this.y = y;
        this.value = value;
        this.enemyType = enemyType;
        this.diving = diving;
    }

    static SimEvent of(Type type) {
        return new SimEvent(type, 0, 0, 0, null, false);
    }
}
