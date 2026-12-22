package galaxian.sim;

import org.newdawn.slick.geom.Rectangle;

/** Headless port of {@code galaxian.object.bullets.EnemyBullet}: inherits the shooter's velocity. */
public final class EnemyBullet {
    private final float speedX;
    private final float speedY;
    private float posX;
    private float posY;
    private final Rectangle hitBox;
    private boolean removed;

    EnemyBullet(GalaxianSim sim, Enemy enemy) {
        this.speedX = enemy.getSpeedX() / 5;
        this.speedY = enemy.getSpeedY();
        this.posX = enemy.getPosX();
        this.posY = enemy.getPosY() + 10;
        this.hitBox = new Rectangle(posX - 1, posY - 5, 2, 10);
    }

    /** Moves the bullet; marks it removed once it is 50 px below the bottom of the world. */
    void update() {
        posX += speedX;
        posY += speedY;
        hitBox.setLocation(posX - 1, posY - 5);
        if (posY > GalaxianSim.WORLD_HEIGHT + 50) {
            removed = true;
        }
    }

    public float getPosX() { return posX; }
    public float getPosY() { return posY; }
    public float getSpeedX() { return speedX; }
    public float getSpeedY() { return speedY; }
    public Rectangle getHitBox() { return hitBox; }
    boolean isRemoved() { return removed; }
    void remove() { removed = true; }
}
