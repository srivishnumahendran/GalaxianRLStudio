package galaxian.sim;

/** Enemy kinds and their base score values (from the original subclasses). */
public enum EnemyType {
    BLUE(30, "BlueEnemy"),
    PURPLE(40, "PurpleEnemy"),
    RED(60, "RedEnemy"),
    FLAGSHIP(60, "FlagShip");

    public final int score;
    /** Sprite prefix in resources/images (frames 0..2). */
    public final String sprite;

    EnemyType(int score, String sprite) {
        this.score = score;
        this.sprite = sprite;
    }
}
