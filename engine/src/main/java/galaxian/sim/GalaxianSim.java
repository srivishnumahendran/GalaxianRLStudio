package galaxian.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The authoritative, headless Galaxian simulation.
 *
 * <p>This is a port of the original game's rules ({@code GameUpdater}, {@code GameInitializer},
 * {@code Model} and the object classes) with presentation removed. One instance holds all
 * episode state; there is no static mutable state, so instances are independent.
 *
 * <p>Fidelity: tools/fidelity/run.sh runs the original classes (clock and RNG rewritten, display
 * stubbed) beside this port and compares the full state every frame.
 *
 * <p>Time is a frame counter: one {@link #step(int)} is one frame of the original 60 FPS loop.
 * Millisecond timers in the original are converted at 60 frames per second keeping the original
 * strict {@code >} comparisons (e.g. "more than 5000 ms" becomes "more than 300 frames").
 *
 * <p>Randomness: like the original, the game updater and every enemy own a generator; here they
 * are seeded from the episode seed ({@link SeedMix}) instead of the system clock.
 *
 * <p>Deliberate rule changes (documented in docs/SIMULATION.md):
 * <ol>
 *   <li>The game ends (terminated) on the frame the last life is lost. The original kept
 *       simulating for 4 s before showing the restart screen; nothing can score in that window,
 *       except in the edge case below.</li>
 *   <li>If a level transition completes while the ship is destroyed, the original's
 *       {@code levelUpHandler} would dereference the missing ship (NullPointerException by code
 *       inspection; not observed in the fidelity runs). Here the new level starts with a fresh
 *       ship at the spawn point, which the original initialiser creates before copying.</li>
 *   <li>Because of (1), a level transition never starts a new level with zero lives (the
 *       original could, for up to 4 s, before switching to the restart screen).</li>
 * </ol>
 */
public final class GalaxianSim {
    public static final int WORLD_WIDTH = 800;
    public static final int WORLD_HEIGHT = 1100;
    public static final int FPS = 60;
    public static final int ENEMY_SLOTS = 48;
    public static final int START_LIVES = 3;

    // Original millisecond timers converted to frames at 60 FPS.
    static final int ATTACK_WAVE_INTERVAL = 300;    // 5000 ms between attack waves
    static final int ATTACK_INITIAL_OFFSET = 180;   // lastUpdate = now - 3000 ms
    static final int DIVE_INTERVAL = 90;            // 1500 ms between divers in a wave
    static final int FLAGSHIP_INTERVAL = 420;       // 7000 ms between flagship/red attacks
    static final int RESPAWN_DELAY = 300;           // 5000 ms
    static final int LEVEL_TRANSITION_DELAY = 300;  // 5000 ms
    static final int GAME_OVER_DELAY = 240;         // 4000 ms (presentation only)

    public enum Phase { PLAYING, GAME_OVER }

    /** Generator of the current level's game updater (original: GameUpdater.random). */
    private Random rng = new Random();
    /** Number of generators created so far in this episode (see {@link SeedMix}). */
    private long streams;
    private long seed;
    private int frame;

    private int level;
    private int score;
    private int lives;
    private int numberOfEnemies;

    private Player player;
    private final Enemy[] enemies = new Enemy[ENEMY_SLOTS];
    private final List<EnemyBullet> enemyBullets = new ArrayList<>();

    // GameUpdater state
    private int lastUpdate;
    private int lastActivate;
    private int lastFlagship;
    private int deathTime;
    private int endLevelTime;
    private int gameOverTime;
    private int numberLimit;
    private int activeNumber;
    private boolean inProgress;
    private boolean hasNormalEnemy;
    private boolean hasFlagship;
    private boolean hasRedEnemy;
    private boolean playerDeath;

    private boolean terminated;
    private Phase phase = Phase.PLAYING;
    private int levelStartFrame;

    private final List<SimEvent> events = new ArrayList<>();
    private final List<Effect> effects = new ArrayList<>();
    private EpisodeMetrics metrics = new EpisodeMetrics();

    /** Visual effect (explosion or flagship bonus popup); never affects the rules. */
    public static final class Effect {
        public enum Kind { ENEMY_EXPLOSION, PLAYER_EXPLOSION, BONUS }
        public final Kind kind;
        public final float x;
        public final float y;
        public final int startFrame;
        public final int value;

        Effect(Kind kind, float x, float y, int startFrame, int value) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.startFrame = startFrame;
            this.value = value;
        }

        int lifetime() {
            return kind == Kind.BONUS ? 30 : 16;
        }
    }

    public GalaxianSim() {
        reset(0L);
    }

    public GalaxianSim(long seed) {
        reset(seed);
    }

    /** Starts a new game (original: Enter on the start screen, {@code initGame(gc, 3, 1, 0)}). */
    public void reset(long seed) {
        this.seed = seed;
        streams = 0;
        frame = 0;
        terminated = false;
        phase = Phase.PLAYING;
        events.clear();
        effects.clear();
        metrics = new EpisodeMetrics();
        metrics.seed = seed;
        initLevel(START_LIVES, 1, 0);
    }

    // ------------------------------------------------------------------ level setup

    /** Port of {@code GameInitializer.initGame} plus the {@code GameUpdater} constructor. */
    private void initLevel(int lives, int level, int score) {
        this.score = score;
        this.level = level;
        this.lives = lives;
        this.numberOfEnemies = level < 3 ? 46 : 48;
        this.levelStartFrame = frame;

        player = new Player(this, Player.SPAWN_X, Player.SPAWN_Y);
        enemyBullets.clear(); // original: each Enemy constructor reset the static bullet map
        for (int i = 0; i < ENEMY_SLOTS; i++) {
            enemies[i] = null;
        }

        // GameUpdater constructor (created before the enemies in the original initGame)
        rng = newStream();
        lastUpdate = frame - ATTACK_INITIAL_OFFSET;
        lastFlagship = frame - ATTACK_INITIAL_OFFSET;
        numberLimit = 0;
        activeNumber = 0;
        inProgress = false;
        hasFlagship = true;
        hasNormalEnemy = true;
        hasRedEnemy = true;
        playerDeath = false;

        put(0, new BlueEnemy(this, 130, 355, 0, 0));
        put(1, new BlueEnemy(this, 130, 400, 0, 1));
        put(2, new BlueEnemy(this, 130, 445, 0, 2));

        put(3, new PurpleEnemy(this, 190, 310, 1, 3));
        put(4, new BlueEnemy(this, 190, 355, 1, 4));
        put(5, new BlueEnemy(this, 190, 400, 1, 5));
        put(6, new BlueEnemy(this, 190, 445, 1, 6));

        put(7, new PurpleEnemy(this, 250, 310, 0, 7));
        put(8, new BlueEnemy(this, 250, 355, 0, 8));
        put(9, new BlueEnemy(this, 250, 400, 0, 9));
        put(10, new BlueEnemy(this, 250, 445, 0, 10));

        put(11, new PurpleEnemy(this, 310, 310, 2, 11));
        put(12, new BlueEnemy(this, 310, 355, 2, 12));
        put(13, new BlueEnemy(this, 310, 400, 2, 13));
        put(14, new BlueEnemy(this, 310, 445, 2, 14));

        put(15, new PurpleEnemy(this, 370, 310, 0, 15));
        put(16, new BlueEnemy(this, 370, 355, 0, 16));
        put(17, new BlueEnemy(this, 370, 400, 0, 17));
        put(18, new BlueEnemy(this, 370, 445, 0, 18));

        put(19, new BlueEnemy(this, 430, 445, 0, 19));
        put(20, new BlueEnemy(this, 430, 400, 0, 20));
        put(21, new BlueEnemy(this, 430, 355, 0, 21));
        put(22, new PurpleEnemy(this, 430, 310, 0, 22));

        put(23, new BlueEnemy(this, 490, 445, 1, 23));
        put(24, new BlueEnemy(this, 490, 400, 1, 24));
        put(25, new BlueEnemy(this, 490, 355, 1, 25));
        put(26, new PurpleEnemy(this, 490, 310, 1, 26));

        put(27, new BlueEnemy(this, 550, 445, 0, 27));
        put(28, new BlueEnemy(this, 550, 400, 0, 28));
        put(29, new BlueEnemy(this, 550, 355, 0, 29));
        put(30, new PurpleEnemy(this, 550, 310, 0, 30));

        put(31, new BlueEnemy(this, 610, 445, 2, 31));
        put(32, new BlueEnemy(this, 610, 400, 2, 32));
        put(33, new BlueEnemy(this, 610, 355, 2, 33));
        put(34, new PurpleEnemy(this, 610, 310, 2, 34));

        put(35, new BlueEnemy(this, 670, 445, 0, 35));
        put(36, new BlueEnemy(this, 670, 400, 0, 36));
        put(37, new BlueEnemy(this, 670, 355, 0, 37));

        put(38, new RedEnemy(this, 250, 265, 0, 38));
        put(39, new RedEnemy(this, 310, 265, 2, 39));
        put(40, new RedEnemy(this, 370, 265, 0, 40));
        put(41, new RedEnemy(this, 430, 265, 0, 41));
        put(42, new RedEnemy(this, 490, 265, 1, 42));
        put(43, new RedEnemy(this, 550, 265, 0, 43));

        put(44, new FlagShip(this, 310, 215, 2, 44));
        put(47, new FlagShip(this, 490, 215, 1, 47));
        if (level > 2) {
            put(45, new FlagShip(this, 370, 215, 2, 45));
            put(46, new FlagShip(this, 430, 215, 1, 46));
        }
        metrics.levelReached = Math.max(metrics.levelReached, level);
        emit(new SimEvent(SimEvent.Type.LEVEL_START, 0, 0, level, null, false));
    }

    private void put(int index, Enemy enemy) {
        enemies[index] = enemy;
    }

    // ------------------------------------------------------------------ main loop

    /**
     * Advances one frame with the given held controls ({@link Action} bitmask). Invalid bits are
     * rejected. After {@link #isTerminated()} becomes true the ship is gone and controls are
     * ignored; stepping further only plays out the presentation delay until {@link Phase#GAME_OVER}.
     */
    public void step(int controls) {
        if ((controls & ~Action.VALID_MASK) != 0) {
            throw new IllegalArgumentException("invalid control mask " + controls);
        }
        events.clear();
        if (phase == Phase.GAME_OVER) {
            return;
        }
        frame++;
        pruneEffects();

        updateEnemy();
        if (!playerDeath) {
            awakeEnemy();
        } else {
            deathHandler();
        }
        if (player != null) {
            int beforeX = player.getPosX();
            player.update(controls);
            metrics.framesAlive++;
            boolean moved = player.getPosX() != beforeX;
            if (moved) {
                metrics.framesMoving++;
            } else if ((controls & Action.FIRE) == 0) {
                metrics.framesIdle++;
            }
            detectCollision();
        }
        if (lives == 0) {
            gameOverHandler();
        } else if (numberOfEnemies == 0) {
            levelUpHandler();
        }
        if (!terminated) {
            metrics.frames = frame;
        }
        metrics.score = score;
    }

    private void gameOverHandler() {
        if (!terminated) {
            terminated = true;
            metrics.terminated = true;
            metrics.frames = frame;
            emit(SimEvent.of(SimEvent.Type.GAME_OVER));
        }
        if (frame - gameOverTime > GAME_OVER_DELAY) {
            phase = Phase.GAME_OVER;
        }
    }

    private void levelUpHandler() {
        if (frame - endLevelTime > LEVEL_TRANSITION_DELAY) {
            Player temp = player;
            initLevel(lives, level + 1, score);
            if (temp != null) {
                player.setPosX(temp.getPosX());
                player.setPosY(temp.getPosY());
                player.setHasShot(temp.isHasShot());
                player.setBullet(temp.getBullet());
                if (player.getBullet() != null) {
                    player.getBullet().setPlayer(player);
                }
                // The copied ship keeps its old hit box position until its next update, exactly
                // as in the original (the new Player's polygon is built at the spawn point and
                // re-centred horizontally on the next Player.update).
            }
        }
    }

    private void deathHandler() {
        if (frame - deathTime > RESPAWN_DELAY) {
            playerDeath = false;
            lastUpdate = frame - ATTACK_INITIAL_OFFSET;
            lastFlagship = frame - ATTACK_INITIAL_OFFSET;
            numberLimit = 0;
            activeNumber = 0;
            inProgress = false;
            player = new Player(this, Player.SPAWN_X, Player.SPAWN_Y);
            emit(SimEvent.of(SimEvent.Type.PLAYER_RESPAWN));
        }
    }

    private void detectCollision() {
        // player bullet vs enemies
        if (player.isHasShot()) {
            for (int j = 0; j < ENEMY_SLOTS; j++) {
                Enemy enemy = enemies[j];
                if (enemy == null) {
                    continue;
                }
                if (player.getBullet().getHitBox().intersects(enemy.getHitBox())) {
                    player.setHasShot(false);
                    int points;
                    boolean diving = enemy.isActivated();
                    if (diving) {
                        points = 0;
                        if ((j > 43) && (j < 48)) {
                            int choice = rng.nextInt(4);
                            int bonus = 150;
                            if (choice == 0) {
                                bonus = 200;
                            } else if (choice == 1) {
                                bonus = 300;
                            } else if (choice == 2) {
                                bonus = 800;
                            }
                            score += bonus;
                            points += bonus;
                            metrics.flagshipBonusPoints += bonus;
                            effects.add(new Effect(Effect.Kind.BONUS, enemy.getPosX(), enemy.getPosY(), frame, bonus));
                            emit(new SimEvent(SimEvent.Type.FLAGSHIP_BONUS, enemy.getPosX(), enemy.getPosY(), bonus,
                                    enemy.getType(), true));
                        }
                        score += enemy.getScore() * 2;
                        points += enemy.getScore() * 2;
                    } else {
                        score += enemy.getScore();
                        points = enemy.getScore();
                    }
                    effects.add(new Effect(Effect.Kind.ENEMY_EXPLOSION, enemy.getPosX(), enemy.getPosY(), frame, 0));
                    emit(new SimEvent(SimEvent.Type.ENEMY_KILLED, enemy.getPosX(), enemy.getPosY(), points,
                            enemy.getType(), diving));
                    metrics.recordKill(enemy.getType(), diving);
                    enemies[j] = null;
                    player.setBullet(null);
                    numberOfEnemies--;
                    if (numberOfEnemies == 0) {
                        endLevelTime = frame;
                        metrics.levelsCleared++;
                        emit(new SimEvent(SimEvent.Type.LEVEL_CLEARED, 0, 0, level, null, false));
                    }
                    break;
                }
            }
            if (player.isHasShot()) {
                player.getBullet().update();
            }
        }

        // enemy vs player
        for (int j = 0; j < ENEMY_SLOTS; j++) {
            Enemy enemy = enemies[j];
            if (enemy == null) {
                continue;
            }
            if (enemy.getHitBox().intersects(player.getHitBox())) {
                lives--;
                gameOverTime = frame;
                deathTime = frame;
                playerDeath = true;
                metrics.livesLost++;
                metrics.deathsByCollision++;
                effects.add(new Effect(Effect.Kind.ENEMY_EXPLOSION, enemy.getPosX(), enemy.getPosY(), frame, 0));
                effects.add(new Effect(Effect.Kind.PLAYER_EXPLOSION, player.getPosX(), player.getPosY(), frame, 0));
                emit(new SimEvent(SimEvent.Type.PLAYER_HIT_BY_ENEMY, player.getPosX(), player.getPosY(), 0,
                        enemy.getType(), enemy.isActivated()));
                enemies[j] = null;
                player = null;
                numberOfEnemies--;
                if (numberOfEnemies == 0) {
                    endLevelTime = frame;
                    metrics.levelsCleared++;
                    emit(new SimEvent(SimEvent.Type.LEVEL_CLEARED, 0, 0, level, null, false));
                }
                break;
            }
        }

        // enemy bullets vs player
        if (player != null) {
            for (EnemyBullet bullet : enemyBullets) {
                if (bullet.isRemoved()) {
                    continue;
                }
                if (bullet.getHitBox().intersects(player.getHitBox())) {
                    bullet.remove();
                    lives--;
                    gameOverTime = frame;
                    deathTime = frame;
                    playerDeath = true;
                    metrics.livesLost++;
                    metrics.deathsByBullet++;
                    effects.add(new Effect(Effect.Kind.PLAYER_EXPLOSION, player.getPosX(), player.getPosY(), frame, 0));
                    emit(new SimEvent(SimEvent.Type.PLAYER_HIT_BY_BULLET, player.getPosX(), player.getPosY(), 0,
                            null, false));
                    player = null;
                    break;
                }
            }
            removeDeadBullets();
        }
    }

    private void updateEnemy() {
        boolean checkAllActive = true;
        for (int i = 0; i < ENEMY_SLOTS; i++) {
            if (enemies[i] != null && !enemies[i].isActivated()) {
                checkAllActive = false;
            }
        }
        if (checkAllActive) {
            // Kept for fidelity: the flag is set in the original but its use is commented out.
            for (int i = 0; i < ENEMY_SLOTS; i++) {
                if (enemies[i] != null) {
                    enemies[i].setLastEnemies(true);
                }
            }
        }
        for (int j = 0; j < ENEMY_SLOTS; j++) {
            Enemy enemy = enemies[j];
            if (enemy != null) {
                enemy.update();
            }
        }
        // Index-based loop: bullets fired during this frame's enemy updates are moved this frame too.
        for (int i = 0; i < enemyBullets.size(); i++) {
            EnemyBullet bullet = enemyBullets.get(i);
            if (!bullet.isRemoved()) {
                bullet.update();
            }
        }
        removeDeadBullets();
    }

    private void removeDeadBullets() {
        enemyBullets.removeIf(EnemyBullet::isRemoved);
    }

    private void awakeEnemy() {
        int time = frame;
        if ((time - lastUpdate > ATTACK_WAVE_INTERVAL) && (!inProgress)) {
            int choice = rng.nextInt(10);
            if (choice < 10) {
                inProgress = true;
                numberLimit = rng.nextInt(6 + level);
                lastActivate = frame;
            }
        }
        if (inProgress) {
            if (activeNumber >= numberLimit) {
                inProgress = false;
                lastUpdate = frame;
                activeNumber = 0;
            } else if (frame - lastActivate > DIVE_INTERVAL) {
                if (hasNormalEnemy) {
                    activateEnemy();
                    activeNumber++;
                    lastActivate = frame;
                }
            }
        }
        if (frame - lastFlagship > FLAGSHIP_INTERVAL) {
            if (hasFlagship) {
                activateFlagship();
            } else if (hasRedEnemy) {
                activateRedEnemy();
            }
            lastFlagship = frame;
        }
    }

    private void launch(Enemy enemy) {
        enemy.setSpeedX(0);
        enemy.setSpeedY(-4);
        enemy.setInGroup(false);
        enemy.setInitialTime(frame);
        enemy.setActivated(true);
        emit(new SimEvent(SimEvent.Type.ENEMY_DIVE, enemy.getPosX(), enemy.getPosY(), 0, enemy.getType(), true));
    }

    private boolean available(int i) {
        return enemies[i] != null && enemies[i].isInGroup();
    }

    private void activateRedEnemy() {
        int direction = rng.nextInt(100);
        int index;
        if (direction % 2 == 1) {
            int i = 38;
            while (true) {
                if (i > 43) {
                    hasRedEnemy = false;
                    break;
                }
                if (!available(i)) {
                    i++;
                } else {
                    break;
                }
            }
            index = i;
        } else {
            // Original scans down to 0 here (not 38), so it can launch a blue/purple enemy.
            int i = 43;
            while (true) {
                if (i < 0) {
                    hasRedEnemy = false;
                    break;
                }
                if (!available(i)) {
                    i--;
                } else {
                    break;
                }
            }
            index = i;
        }
        if (hasRedEnemy) {
            launch(enemies[index]);
        }
    }

    private void activateFlagship() {
        int direction = rng.nextInt(100);
        int index;
        if (direction % 2 == 1) {
            int i = 44;
            while (true) {
                if (i > 47) {
                    hasFlagship = false;
                    break;
                }
                if (!available(i)) {
                    i++;
                } else {
                    break;
                }
            }
            index = i;
        } else {
            int i = 47;
            while (true) {
                if (i < 44) {
                    hasFlagship = false;
                    break;
                }
                if (!available(i)) {
                    i--;
                } else {
                    break;
                }
            }
            index = i;
        }
        if (hasFlagship) {
            int[] range;
            if (index < 46) {
                range = new int[] {index - 6, index - 5, index - 4};
            } else {
                range = new int[] {index - 4, index - 5, index - 6};
            }
            int numberOfRed = 0;
            int j = 0;
            launch(enemies[index]);
            while ((j < 3) && (numberOfRed < 2)) {
                Enemy escort = enemies[range[j]];
                if (escort != null) {
                    numberOfRed++;
                    escort.setSpeedX(0);
                    escort.setSpeedY(-4);
                    escort.setInGroup(false);
                    escort.setInitialTime(frame);
                    escort.setActivated(true);
                    escort.setWithFlag(true);
                    escort.setFlagIndex(index);
                    emit(new SimEvent(SimEvent.Type.ENEMY_DIVE, escort.getPosX(), escort.getPosY(), 0,
                            escort.getType(), true));
                }
                j++;
            }
        }
    }

    private void activateEnemy() {
        int direction = rng.nextInt(100);
        int index;
        if (direction % 2 == 1) {
            int i = 0;
            while (true) {
                if (i > 37) {
                    hasNormalEnemy = false;
                    break;
                }
                if (!available(i)) {
                    i++;
                } else {
                    break;
                }
            }
            index = i;
        } else {
            int i = 37;
            while (true) {
                if (i < 0) {
                    hasNormalEnemy = false;
                    break;
                }
                if (!available(i)) {
                    i--;
                } else {
                    break;
                }
            }
            index = i;
        }
        if (hasNormalEnemy) {
            launch(enemies[index]);
        }
    }

    private void pruneEffects() {
        effects.removeIf(e -> frame - e.startFrame >= e.lifetime());
    }

    // ------------------------------------------------------------------ package helpers

    /** A new generator, as the original's {@code new Random()} calls, seeded via {@link SeedMix}. */
    Random newStream() {
        return new Random(SeedMix.stream(seed, streams++));
    }

    void addEnemyBullet(EnemyBullet bullet) {
        enemyBullets.add(bullet);
    }

    void emit(SimEvent event) {
        events.add(event);
    }

    EpisodeMetrics metrics() {
        return metrics;
    }

    // ------------------------------------------------------------------ read-only accessors

    public long getSeed() { return seed; }
    public int getFrame() { return frame; }
    public int getLevel() { return level; }
    public int getScore() { return score; }
    public int getLives() { return lives; }
    public int getNumberOfEnemies() { return numberOfEnemies; }
    public Player getPlayer() { return player; }
    public Enemy getEnemy(int index) { return enemies[index]; }
    public List<EnemyBullet> getEnemyBullets() { return Collections.unmodifiableList(enemyBullets); }
    public List<SimEvent> getEvents() { return Collections.unmodifiableList(events); }
    public List<Effect> getEffects() { return Collections.unmodifiableList(effects); }
    public EpisodeMetrics getMetrics() { return metrics; }
    /** True from the frame the last life is lost. */
    public boolean isTerminated() { return terminated; }
    public Phase getPhase() { return phase; }
    /** True while the ship is destroyed and waiting to respawn. */
    public boolean isAwaitingRespawn() { return playerDeath && !terminated; }
    /** Frames until respawn while {@link #isAwaitingRespawn()}, else 0. */
    public int respawnFramesLeft() {
        return isAwaitingRespawn() ? Math.max(0, RESPAWN_DELAY + 1 - (frame - deathTime)) : 0;
    }
    /** True during the pause between clearing a level and the next level starting. */
    public boolean isLevelTransition() { return numberOfEnemies == 0 && !terminated; }
    public int getLevelStartFrame() { return levelStartFrame; }
}
