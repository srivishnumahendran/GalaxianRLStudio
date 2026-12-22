package galaxian.sim;

import org.newdawn.slick.geom.Polygon;
import org.newdawn.slick.geom.Shape;

/**
 * Headless port of {@code galaxian.object.player.Player}. Controls arrive as an {@link Action}
 * bitmask instead of being read from Slick's {@code Input}; no images or sounds are loaded.
 */
public final class Player {
    public static final int SPAWN_X = 400;
    public static final int SPAWN_Y = 970;
    public static final int MIN_X = 50;
    public static final int MAX_X = 750;

    private final GalaxianSim sim;
    private boolean hasShot;
    private int posX;
    private int posY;
    private final int speedX;
    private final Shape hitBox;
    private PlayerBullet bullet;

    Player(GalaxianSim sim, int x, int y) {
        this.sim = sim;
        this.speedX = 3;
        this.posX = x;
        this.posY = y;
        float[] boundary = new float[] {x, y - 38, x - 15, y, x - 15, y + 20, x + 13, y + 20, x + 13, y};
        this.hitBox = new Polygon(boundary);
        this.hasShot = false;
        this.bullet = null;
    }

    /** Original {@code update(Input)}: move left/right within bounds and fire if no shot is in flight. */
    void update(int controls) {
        if ((controls & Action.LEFT) != 0) {
            if (posX > MIN_X) {
                posX -= speedX;
            }
        }
        if ((controls & Action.RIGHT) != 0) {
            if (posX < MAX_X) {
                posX += speedX;
            }
        }
        if ((controls & Action.FIRE) != 0 && !hasShot) {
            hasShot = true;
            bullet = new PlayerBullet(this);
            sim.emit(SimEvent.of(SimEvent.Type.PLAYER_FIRE));
            sim.metrics().shotsFired++;
        }
        hitBox.setCenterX(posX);
    }

    public int getPosX() { return posX; }
    public int getPosY() { return posY; }
    void setPosX(int posX) { this.posX = posX; }
    void setPosY(int posY) { this.posY = posY; }
    public Shape getHitBox() { return hitBox; }
    public boolean isHasShot() { return hasShot; }
    void setHasShot(boolean hasShot) { this.hasShot = hasShot; }
    public PlayerBullet getBullet() { return bullet; }
    void setBullet(PlayerBullet bullet) { this.bullet = bullet; }
}
