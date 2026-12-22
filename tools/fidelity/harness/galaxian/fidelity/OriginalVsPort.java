package galaxian.fidelity;

import galaxian.accessory.Background;
import galaxian.main.Main;
import galaxian.main.Model;
import galaxian.policy.ScriptedPolicy;
import galaxian.sim.Action;
import galaxian.sim.GalaxianSim;
import galaxian.sim.Observation;
import galaxian.util.initializer.GameInitializer;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Locale;
import java.util.Random;
import org.newdawn.slick.GameContainer;

/**
 * Differential test: runs the ORIGINAL game classes (src/galaxian, with clock/RNG calls rewritten
 * and display/audio stubbed) side by side with the headless port, feeding both the same controls,
 * and compares the full game state after every frame.
 *
 * Usage: OriginalVsPort <seeds> <maxFrames>
 * Exit code 0 when every compared frame matched.
 */
public final class OriginalVsPort {
    private static final String[] ENEMY_FIELDS = {
        "posX", "posY", "speedX", "speedY", "inGroupX", "inGroup", "activated", "reload", "withFlag", "bulletsRemained",
        "rotation"};

    public static void main(String[] args) throws Exception {
        int seeds = args.length > 0 ? Integer.parseInt(args[0]) : 10;
        int maxFrames = args.length > 1 ? Integer.parseInt(args[1]) : 18000;
        int mismatches = 0;
        long frames = 0;
        int originalCrashes = 0;
        int levelsSeen = 0;
        for (int s = 0; s < seeds; s++) {
            for (String mode : new String[] {"random", "scripted", "idle"}) {
                Result r = run(1000 + s, mode, maxFrames);
                frames += r.frames;
                levelsSeen = Math.max(levelsSeen, r.level);
                if (r.originalCrashed) {
                    originalCrashes++;
                }
                if (r.mismatch != null) {
                    mismatches++;
                    System.out.println("MISMATCH seed=" + (1000 + s) + " mode=" + mode + " frame=" + r.frames + "\n" + r.mismatch);
                }
                System.out.printf(Locale.ROOT, "seed=%d mode=%-8s frames=%6d level=%d score=%6d lives=%d %s%n", 1000 + s, mode,
                        r.frames, r.level, r.score, r.lives,
                        r.mismatch != null ? "MISMATCH" : r.originalCrashed ? "original crashed (NullPointerException at " + r.crashSite + "); compared up to crash" : "identical");
            }
        }
        System.out.printf(Locale.ROOT, "SUMMARY runs=%d frames_compared=%d mismatching_runs=%d original_crashes=%d max_level=%d%n",
                seeds * 3, frames, mismatches, originalCrashes, levelsSeen);
        System.exit(mismatches == 0 ? 0 : 1);
    }

    static final class Result {
        int frames;
        int level;
        int score;
        int lives;
        boolean originalCrashed;
        String crashSite;
        String mismatch;
    }

    static Result run(long seed, String mode, int maxFrames) throws Exception {
        FakeRuntime.seed = seed;
        FakeRuntime.streams = 0;
        FakeRuntime.frame = 0;
        Main.model = new Model(null);
        Main.model.setBackground(new Background(70));
        GameContainer gc = new GameContainer();
        Main.model.setStartPage(false);
        Main.model.setInGame(true);
        GameInitializer.initGame(gc, 3, 1, 0);
        galaxian.util.musicPlayer.MusicPlayer.playStartMusic(); // as StartUpdater does (stubbed, silent)
        galaxian.util.musicPlayer.MusicPlayer.playBGM();

        GalaxianSim port = new GalaxianSim(seed);
        ScriptedPolicy scripted = new ScriptedPolicy();
        Random controls = new Random(seed * 31 + 7);
        Result res = new Result();
        int mask = 0;
        float lastX = 400;
        String a = original();
        String b = ported(port);
        if (!a.equals(b)) {
            res.mismatch = diff(a, b);
            return res;
        }
        for (int f = 1; f <= maxFrames; f++) {
            if ((f - 1) % 4 == 0) {
                if (mode.equals("random")) {
                    mask = controls.nextInt(8);
                } else if (mode.equals("scripted")) {
                    if (port.getPlayer() != null) lastX = port.getPlayer().getPosX();
                    mask = Action.toMask(scripted.act(Observation.build(port, lastX)));
                } else {
                    mask = 0;
                }
            }
            FakeRuntime.frame = f;
            gc.getInput().held = mask;
            try {
                Main.model.getGameUpdater().updateGame();
            } catch (NullPointerException e) {
                res.originalCrashed = true;
                res.crashSite = e.getStackTrace().length > 0 ? e.getStackTrace()[0].toString() : "?";
                break;
            }
            port.step(mask);
            res.frames = f;
            res.level = port.getLevel();
            res.score = port.getScore();
            res.lives = port.getLives();
            if (port.isTerminated()) {
                // The port ends the game here; the original also has lives == 0 and stops scoring.
                if (Main.model.getLives() != 0 || Main.model.getScore() != port.getScore()) {
                    res.mismatch = "termination: original lives/score " + Main.model.getLives() + "/" + Main.model.getScore();
                }
                break;
            }
            a = original();
            b = ported(port);
            if (!a.equals(b)) {
                res.mismatch = diff(a, b);
                break;
            }
        }
        return res;
    }

    // ------------------------------------------------------------------ state dumps

    static String original() throws Exception {
        Model m = Main.model;
        StringBuilder sb = new StringBuilder();
        sb.append("score=").append(m.getScore()).append(" lives=").append(m.getLives())
          .append(" enemies=").append(m.getNumberOfEnemies()).append(" level=").append(m.getLevel()).append('\n');
        galaxian.object.player.Player p = m.getPlayer();
        if (p == null) {
            sb.append("player=null\n");
        } else {
            sb.append("player=").append(p.getPosX()).append(',').append(p.getPosY()).append(" shot=").append(p.isHasShot());
            if (p.isHasShot() && p.getBullet() != null) {
                sb.append(" bullet=").append(p.getBullet().getPosX()).append(',').append(p.getBullet().getPosY());
            }
            sb.append(" hit=").append(p.getHitBox().getMinX()).append(',').append(p.getHitBox().getMinY()).append('\n');
        }
        HashMap<Integer, galaxian.object.enemy.Enemy> enemies = m.getEnemies();
        for (int i = 0; i < 48; i++) {
            galaxian.object.enemy.Enemy e = enemies.get(i);
            sb.append(i).append(':');
            if (e == null) {
                sb.append("null");
            } else {
                for (String f : ENEMY_FIELDS) {
                    sb.append(f).append('=').append(field(e, galaxian.object.enemy.Enemy.class, f)).append(' ');
                }
                sb.append("hb=").append(e.getHitBox().getX()).append(',').append(e.getHitBox().getY());
            }
            sb.append('\n');
        }
        HashMap<Integer, galaxian.object.bullets.EnemyBullet> bullets = galaxian.object.enemy.Enemy.bullets;
        sb.append("bullets:");
        for (int i = 0; i < bullets.size(); i++) {
            galaxian.object.bullets.EnemyBullet bl = bullets.get(i);
            if (bl != null) {
                sb.append(' ').append(bl.getPosX()).append(',').append(bl.getPosY());
            }
        }
        return sb.append('\n').toString();
    }

    static String ported(GalaxianSim s) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("score=").append(s.getScore()).append(" lives=").append(s.getLives())
          .append(" enemies=").append(s.getNumberOfEnemies()).append(" level=").append(s.getLevel()).append('\n');
        galaxian.sim.Player p = s.getPlayer();
        if (p == null) {
            sb.append("player=null\n");
        } else {
            sb.append("player=").append(p.getPosX()).append(',').append(p.getPosY()).append(" shot=").append(p.isHasShot());
            if (p.isHasShot() && p.getBullet() != null) {
                sb.append(" bullet=").append(p.getBullet().getPosX()).append(',').append(p.getBullet().getPosY());
            }
            sb.append(" hit=").append(p.getHitBox().getMinX()).append(',').append(p.getHitBox().getMinY()).append('\n');
        }
        for (int i = 0; i < 48; i++) {
            galaxian.sim.Enemy e = s.getEnemy(i);
            sb.append(i).append(':');
            if (e == null) {
                sb.append("null");
            } else {
                for (String f : ENEMY_FIELDS) {
                    sb.append(f).append('=').append(field(e, galaxian.sim.Enemy.class, f)).append(' ');
                }
                sb.append("hb=").append(e.getHitBox().getX()).append(',').append(e.getHitBox().getY());
            }
            sb.append('\n');
        }
        sb.append("bullets:");
        for (galaxian.sim.EnemyBullet bl : s.getEnemyBullets()) {
            sb.append(' ').append(bl.getPosX()).append(',').append(bl.getPosY());
        }
        return sb.append('\n').toString();
    }

    private static Object field(Object o, Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private static String diff(String a, String b) {
        String[] la = a.split("\n");
        String[] lb = b.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.max(la.length, lb.length); i++) {
            String x = i < la.length ? la[i] : "<none>";
            String y = i < lb.length ? lb[i] : "<none>";
            if (!x.equals(y)) {
                sb.append("  original: ").append(x).append("\n  port:     ").append(y).append('\n');
            }
        }
        return sb.toString();
    }
}
