package galaxian.sim;

import org.newdawn.slick.geom.Rectangle;

/**
 * Headless port of {@code galaxian.object.enemy.Enemy}.
 *
 * <p>Changes from the original, none of which alter movement, shooting or collision rules:
 * <ul>
 *   <li>No images are loaded; the sprite frame index is kept as data for renderers.</li>
 *   <li>Timers use the simulation frame counter (1 frame = 1/60 s) instead of
 *       {@code System.currentTimeMillis()/nanoTime()}: 200 ms = 12 frames, 700 ms = 42 frames.</li>
 *   <li>Randomness comes from the episode's seeded generator instead of {@code new Random()}.</li>
 *   <li>Enemy bullets live in the owning {@link GalaxianSim} instead of a static map.</li>
 * </ul>
 */
public abstract class Enemy {
    static final int IMAGE_FRAMES = 12;      // original: 200 ms
    static final int SHOOT_INTERVAL = 42;    // original: 700 ms

    protected final GalaxianSim sim;
    protected final EnemyType type;

    private int imageIndex;
    private int lastImageFrame;

    protected int bulletsRemained;
    protected int initialTime;

    protected boolean inGroup;
    protected boolean activated;
    protected boolean reload;
    protected boolean withFlag;
    protected boolean lastEnemies;

    protected float initialX;
    protected float initialY;
    protected float inGroupX;
    protected float inGroupY;
    protected float posX;
    protected float posY;
    protected float distanceX;
    protected float distanceY;

    protected float initialSpeed;
    protected float speedX;
    protected float speedY;

    protected int score;
    protected int index;
    protected int flagIndex;

    protected final Rectangle hitBox;
    protected float rotation;
    /** Original: {@code rd = new Random()} per enemy. */
    protected final java.util.Random rd;

    protected Enemy(GalaxianSim sim, EnemyType type, int x, int y, int initialImg, int index) {
        this.sim = sim;
        this.type = type;
        this.rd = sim.newStream();
        this.bulletsRemained = rd.nextInt(sim.getLevel());

        this.initialX = x;
        this.initialY = y;
        this.inGroupX = x;
        this.inGroupY = y;
        this.posX = x;
        this.posY = y;

        this.initialSpeed = 1;
        this.speedX = 0;
        this.speedY = 0;

        this.inGroup = true;
        this.activated = false;
        this.reload = false;

        this.imageIndex = initialImg;
        this.lastImageFrame = sim.getFrame();
        this.hitBox = new Rectangle(posX - 15, posY - 12, 32, 30);

        // values set by every original subclass constructor
        this.speedX = 0;
        this.speedY = -4;
        this.score = type.score;
        this.rotation = 0;
        this.index = index;
    }

    public void update() {
        int currentTime = sim.getFrame();
        if (currentTime - lastImageFrame > IMAGE_FRAMES) {
            if (imageIndex == 2) {
                imageIndex = 0;
            } else {
                imageIndex++;
            }
            lastImageFrame = currentTime;
        }
        if (initialSpeed > 0) {
            if (inGroupX - initialX < 50) {
                inGroupX += initialSpeed;
            } else {
                initialSpeed = -initialSpeed;
            }
        }
        if (initialSpeed < 0) {
            if (initialX - inGroupX < 50) {
                inGroupX += initialSpeed;
            } else {
                initialSpeed = -initialSpeed;
            }
        }
        if (inGroup) {
            moveInGroup();
        }
        if (activated) {
            activate();
        }
        if (reload) {
            reload();
        }
    }

    public void moveInGroup() {
        posX = inGroupX;
        hitBox.setX(posX - 15);
    }

    public void shootBullet() {
        if ((sim.getFrame() - initialTime > SHOOT_INTERVAL) && (bulletsRemained > 0)) {
            boolean choice = rd.nextBoolean();
            if (choice) {
                sim.addEnemyBullet(new EnemyBullet(sim, this));
            }
            bulletsRemained--;
            initialTime = sim.getFrame();
        }
    }

    public abstract void activate();

    protected abstract void reload();

    /** Moves the enemy back to the top of the screen to return to the convoy (shared exit code). */
    protected void exitScreen(boolean resetBullets) {
        posY = -40;
        posX = initialX;
        rotation = 0;
        if (resetBullets) {
            bulletsRemained = 2;
        }
        activated = false;
        reload = true;
    }

    protected boolean offScreen() {
        return (posY > 1200) || (posX < -40) || (posX > 840);
    }

    /** Shared by all original subclasses' reload(). */
    protected void returnToConvoy() {
        posX = inGroupX;
        posY += 5;
        hitBox.setLocation(posX - 15, posY - 12);
        if (initialY - posY < 1) {
            posY = initialY;
            reload = false;
            inGroup = true;
        }
    }

    /** First phase of a dive: loop out of the convoy (shared by all original subclasses). */
    protected void loopOut(boolean curlLeftFirst) {
        if (curlLeftFirst) {
            if (speedY <= 0) {
                speedY += 0.2f;
                speedX -= 0.2f;
            }
            if ((speedY <= 4) && (speedY > 0)) {
                speedY += 0.2f;
                speedX += 0.2f;
            }
        } else {
            if (speedY <= 0) {
                speedY += 0.2f;
                speedX += 0.2f;
            }
            if ((speedY <= 4) && (speedY > 0)) {
                speedY += 0.2f;
                speedX -= 0.2f;
            }
        }
    }

    public float calculateRotationFirst() {
        if (!activated) {
            return 0;
        }
        if ((speedX > 0) && (speedY == 0)) {
            return 90;
        }
        if ((speedX < 0) && (speedY == 0)) {
            return 270;
        }
        if ((speedX == 0) && (speedY > 0)) {
            return 180;
        }
        if ((speedX == 0) && (speedY < 0)) {
            return 0;
        }
        if ((speedX > 0) && (speedY < 0)) {
            return (float) (Math.toDegrees(Math.atan2(speedX, -speedY)));
        }
        if ((speedX < 0) && (speedY > 0)) {
            return (float) (180 + Math.toDegrees(Math.atan2(-speedX, speedY)));
        }
        if ((speedX < 0) && (speedY < 0)) {
            return (float) (360 - Math.toDegrees(Math.atan2(-speedX, -speedY)));
        }
        if ((speedX > 0) && (speedY > 0)) {
            return (float) (180 - Math.toDegrees(Math.atan2(speedX, speedY)));
        }
        return 0;
    }

    public float calculateRotationFacePlayer() {
        Player player = sim.getPlayer();
        if (player != null) {
            distanceX = posX - player.getPosX();
            distanceY = posY - player.getPosY();
        }
        if ((distanceX > 0) && (distanceY < 0)) {
            return (float) (270 - Math.toDegrees(Math.atan2(-distanceY, distanceX)));
        }
        if ((distanceX < 0) && (distanceY > 0)) {
            return (float) (90 - Math.toDegrees(Math.atan2(distanceY, -distanceX)));
        }
        if ((distanceX < 0) && (distanceY < 0)) {
            return (float) (90 + Math.toDegrees(Math.atan2(-distanceY, -distanceX)));
        }
        if ((distanceX > 0) && (distanceY > 0)) {
            return (float) (Math.toDegrees(Math.atan2(distanceY, distanceX)) - 90);
        }
        return 0;
    }

    /** Sprite frame; attacking enemies always show frame 0 (original getImg()). */
    public int getImageIndex() {
        return activated ? 0 : imageIndex;
    }

    public EnemyType getType() { return type; }
    public int getIndex() { return index; }
    public float getPosX() { return posX; }
    public float getPosY() { return posY; }
    public float getSpeedX() { return speedX; }
    public float getSpeedY() { return speedY; }
    public void setSpeedX(float speedX) { this.speedX = speedX; }
    public void setSpeedY(float speedY) { this.speedY = speedY; }
    public Rectangle getHitBox() { return hitBox; }
    public boolean isInGroup() { return inGroup; }
    public void setInGroup(boolean inGroup) { this.inGroup = inGroup; }
    public boolean isActivated() { return activated; }
    public void setActivated(boolean activated) { this.activated = activated; }
    public boolean isReloading() { return reload; }
    public void setReload(boolean reload) { this.reload = reload; }
    public float getRotation() { return rotation; }
    public void setInitialTime(int frame) { this.initialTime = frame; }
    public int getScore() { return score; }
    public void setWithFlag(boolean withFlag) { this.withFlag = withFlag; }
    public void setFlagIndex(int flagIndex) { this.flagIndex = flagIndex; }
    public void setLastEnemies(boolean lastEnemies) { this.lastEnemies = lastEnemies; }
    public float getInGroupX() { return inGroupX; }
    public float getInitialX() { return initialX; }
    public float getInitialY() { return initialY; }
    public float getFormationDirection() { return initialSpeed; }
    public int getBulletsRemained() { return bulletsRemained; }
}
