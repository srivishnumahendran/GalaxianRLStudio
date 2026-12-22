package galaxian.sim;

/**
 * Headless port of {@code galaxian.object.enemy.RedEnemy} (score 60, shoots, never re-arms; can
 * escort a flagship by copying its velocity).
 */
public final class RedEnemy extends Enemy {
    public RedEnemy(GalaxianSim sim, int x, int y, int initialImg, int index) {
        super(sim, EnemyType.RED, x, y, initialImg, index);
        this.withFlag = false;
    }

    @Override
    public void activate() {
        shootBullet();
        if (!withFlag) {
            posX += speedX;
            posY += speedY;
            hitBox.setLocation(posX - 15, posY - 12);
            if (posY <= initialY) {
                rotation = calculateRotationFirst();
                loopOut(index <= 18);
            } else if (posY < 700) {
                rotation = calculateRotationFacePlayer();
                Player player = sim.getPlayer();
                if (player != null) {
                    speedX += (player.getPosX() - posX) / 2000;
                }
            } else {
                rotation = calculateRotationFacePlayer();
                speedX -= (speedX - 0) / 30;
                speedY += 0.02f;
            }
        } else {
            Enemy flag = sim.getEnemy(flagIndex);
            if (flag != null) {
                speedX = flag.speedX;
                speedY = flag.speedY;
                rotation = flag.getRotation();
            } else {
                rotation = calculateRotationFacePlayer();
            }
            posX += speedX;
            posY += speedY;
            hitBox.setLocation(posX - 15, posY - 12);
        }
        if (offScreen()) {
            exitScreen(false);
            withFlag = false;
        }
    }

    @Override
    protected void reload() {
        returnToConvoy();
    }
}
