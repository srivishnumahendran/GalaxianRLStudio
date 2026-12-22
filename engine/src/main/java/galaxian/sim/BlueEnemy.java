package galaxian.sim;

/** Headless port of {@code galaxian.object.enemy.BlueEnemy} (score 30, shoots, re-arms after a dive). */
public final class BlueEnemy extends Enemy {
    public BlueEnemy(GalaxianSim sim, int x, int y, int initialImg, int index) {
        super(sim, EnemyType.BLUE, x, y, initialImg, index);
    }

    @Override
    public void activate() {
        shootBullet();
        posX += speedX;
        posY += speedY;
        hitBox.setLocation(posX - 15, posY - 12);
        if (posY <= initialY) {
            rotation = calculateRotationFirst();
            loopOut(index <= 18);
        } else if (posY < 800) {
            rotation = calculateRotationFacePlayer();
            Player player = sim.getPlayer();
            if (player != null) {
                speedX += (player.getPosX() - posX) / 2000;
            }
            speedX += (400 - posX) / 3000;
        } else {
            rotation = calculateRotationFacePlayer();
            speedX -= (speedX - 0) / 30;
            speedY += 0.02f;
        }
        if (offScreen()) {
            exitScreen(true);
        }
    }

    @Override
    protected void reload() {
        returnToConvoy();
    }
}
