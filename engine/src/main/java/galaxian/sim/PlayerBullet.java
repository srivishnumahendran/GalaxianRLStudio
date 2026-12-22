package galaxian.sim;

import org.newdawn.slick.geom.Rectangle;

/** Headless port of {@code galaxian.object.bullets.PlayerBullet}: one shot in flight, 15 px/frame upwards. */
public final class PlayerBullet {
    private Player player;
    private final int speed;
    private final int posX;
    private int posY;
    private final Rectangle hitBox;

    PlayerBullet(Player player) {
        this.player = player;
        this.speed = 15;
        this.posX = player.getPosX();
        this.posY = player.getPosY() - 38;
        this.hitBox = new Rectangle(posX - 2, posY, 4, 12);
    }

    void update() {
        if (posY > -20) {
            posY -= speed;
            hitBox.setCenterY(posY);
        } else {
            player.setHasShot(false);
            player.setBullet(null);
        }
    }

    public int getPosX() { return posX; }
    public int getPosY() { return posY; }
    public Rectangle getHitBox() { return hitBox; }
    void setPlayer(Player player) { this.player = player; }
}
