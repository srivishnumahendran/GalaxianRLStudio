package galaxian.sim;


/**
 * Compact JSON encoding of the visible simulation state for renderers (browser, replays).
 *
 * <pre>
 * {"f":frame,"s":score,"l":lives,"lv":level,"ph":"PLAYING|GAME_OVER","term":bool,
 *  "tr":levelTransition,"rs":respawnFramesLeft,
 *  "p":[x,y,hasShot] | null,          ship
 *  "b":[x,y] | null,                  ship's bullet
 *  "e":[[slot,type,x,y,rot,img,dive],...]  type 0 blue 1 purple 2 red 3 flagship
 *  "eb":[[x,y],...],                  enemy bullets
 *  "fx":[[kind,x,y,age,value],...],   kind 0 enemy explosion 1 ship explosion 2 bonus popup
 *  "ev":["FIRE","KILL",...]}          sound/visual cues from this frame
 * </pre>
 */
public final class Snapshot {
    private Snapshot() {}

    public static String json(GalaxianSim sim) {
        StringBuilder sb = new StringBuilder(1600);
        append(sim, sb);
        return sb.toString();
    }

    public static void append(GalaxianSim sim, StringBuilder sb) {
        sb.append("{\"f\":").append(sim.getFrame())
          .append(",\"s\":").append(sim.getScore())
          .append(",\"l\":").append(sim.getLives())
          .append(",\"lv\":").append(sim.getLevel())
          .append(",\"ph\":\"").append(sim.getPhase().name()).append('"')
          .append(",\"term\":").append(sim.isTerminated())
          .append(",\"tr\":").append(sim.isLevelTransition())
          .append(",\"rs\":").append(sim.respawnFramesLeft());
        Player p = sim.getPlayer();
        if (p != null) {
            sb.append(",\"p\":[").append(p.getPosX()).append(',').append(p.getPosY()).append(',')
              .append(p.isHasShot() ? 1 : 0).append(']');
            PlayerBullet b = p.getBullet();
            if (p.isHasShot() && b != null) {
                sb.append(",\"b\":[").append(b.getPosX()).append(',').append(b.getPosY()).append(']');
            } else {
                sb.append(",\"b\":null");
            }
        } else {
            sb.append(",\"p\":null,\"b\":null");
        }
        sb.append(",\"e\":[");
        boolean first = true;
        for (int i = 0; i < GalaxianSim.ENEMY_SLOTS; i++) {
            Enemy e = sim.getEnemy(i);
            if (e == null) {
                continue;
            }
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('[').append(i).append(',').append(e.getType().ordinal()).append(',');
            num(sb, e.getPosX());
            sb.append(',');
            num(sb, e.getPosY());
            sb.append(',');
            num(sb, e.getRotation());
            sb.append(',').append(e.getImageIndex()).append(',').append(e.isActivated() ? 1 : 0).append(']');
        }
        sb.append("],\"eb\":[");
        first = true;
        for (EnemyBullet b : sim.getEnemyBullets()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('[');
            num(sb, b.getPosX());
            sb.append(',');
            num(sb, b.getPosY());
            sb.append(']');
        }
        sb.append("],\"fx\":[");
        first = true;
        for (GalaxianSim.Effect fx : sim.getEffects()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('[').append(fx.kind.ordinal()).append(',');
            num(sb, fx.x);
            sb.append(',');
            num(sb, fx.y);
            sb.append(',').append(sim.getFrame() - fx.startFrame).append(',').append(fx.value).append(']');
        }
        sb.append("],\"ev\":[");
        first = true;
        for (SimEvent ev : sim.getEvents()) {
            String code = cue(ev);
            if (code == null) {
                continue;
            }
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(code).append('"');
        }
        sb.append("]}");
    }

    private static String cue(SimEvent ev) {
        switch (ev.type) {
            case PLAYER_FIRE: return "FIRE";
            case ENEMY_KILLED: return ev.diving && ev.enemyType == EnemyType.FLAGSHIP ? "KILL_FLAG" : "KILL";
            case ENEMY_DIVE: return "DIVE";
            case PLAYER_HIT_BY_BULLET:
            case PLAYER_HIT_BY_ENEMY: return "DEATH";
            case LEVEL_CLEARED: return "CLEAR";
            case LEVEL_START: return "LEVEL";
            case GAME_OVER: return "GAMEOVER";
            case PLAYER_RESPAWN: return "RESPAWN";
            default: return null;
        }
    }

    private static void num(StringBuilder sb, float v) {
        // one decimal place is ample for rendering at 800x1100 world units
        int tenths = Math.round(v * 10f);
        if (tenths < 0) {
            sb.append('-');
            tenths = -tenths;
        }
        sb.append(tenths / 10);
        if (tenths % 10 != 0) {
            sb.append('.').append(tenths % 10);
        }
    }
}
