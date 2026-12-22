package galaxian.sim;

/** Headless port of {@code galaxian.object.enemy.PurpleEnemy} (score 40, shoots, never re-arms). */
public final class PurpleEnemy extends Enemy {
    public PurpleEnemy(GalaxianSim sim, int x, int y, int initialImg, int index) {
        super(sim, EnemyType.PURPLE, x, y, initialImg, index);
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
        if (offScreen()) {
            exitScreen(false);
        }
    }

    @Override
    protected void reload() {
        returnToConvoy();
    }
}
