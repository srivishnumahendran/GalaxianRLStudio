package galaxian.sim;

/** Headless port of {@code galaxian.object.enemy.FlagShip} (score 60; does not shoot). */
public final class FlagShip extends Enemy {
    public FlagShip(GalaxianSim sim, int x, int y, int initialImg, int index) {
        super(sim, EnemyType.FLAGSHIP, x, y, initialImg, index);
    }

    @Override
    public void activate() {
        posX += speedX;
        posY += speedY;
        hitBox.setLocation(posX - 15, posY - 12);
        if (posY <= initialY) {
            rotation = calculateRotationFirst();
            loopOut(index < 46);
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
            exitScreen(true);
        }
    }

    @Override
    protected void reload() {
        returnToConvoy();
    }
}
