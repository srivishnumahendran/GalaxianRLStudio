package galaxian.util.initializer;

import galaxian.main.Main;
import galaxian.object.enemy.*;
import galaxian.object.player.Player;
import galaxian.util.updater.GameUpdater;
import org.newdawn.slick.GameContainer;
import org.newdawn.slick.SlickException;
import java.util.HashMap;
/**
 * Class responsible for initialising each level
 */
public class GameInitializer {

    private static  long time;
    /**
     * Function that takes parameters to set levels, and updates the model accordingly
     */
    public static void initGame(GameContainer gc, int lives, int level, int score) throws SlickException {
    	//updating model
        Main.model.setScore(score);
        Main.model.setLevel(level);
        Main.model.setLives(lives);
        //if player is on level 2 or lower
        if(level  < 3){
        	//tell model there are 46 enemies
            Main.model.setNumberOfEnemies(46);
        }
        //higher number of enemies if the player is on higher levels
        else{
        	//tell model there are 48 enemies
            Main.model.setNumberOfEnemies(48);
        }
        //code to null out player and enemy explosions
        for(int i = 0; i < Main.model.getEnemyExplosion().length; i ++) {
            Main.model.setEnemyExplosion(null, i);
        }
        Main.model.setPlayerExplosion(null);
        //creating player
        Main.model.setPlayer(new Player(400, 970));
        //creating enemy hash map and populating it
        Main.model.setEnemies(new HashMap<>());
        HashMap<Integer, Enemy> enemies = Main.model.getEnemies();

        Main.model.setGameUpdater(new GameUpdater(gc));

        enemies.put(0, new BlueEnemy(130, 355, 0, 0));
        enemies.put(1, new BlueEnemy(130, 400, 0, 1));
        enemies.put(2, new BlueEnemy(130, 445, 0, 2));

        enemies.put(3, new PurpleEnemy(190, 310, 1, 3));
        enemies.put(4, new BlueEnemy(190, 355, 1, 4));
        enemies.put(5, new BlueEnemy(190, 400, 1, 5));
        enemies.put(6, new BlueEnemy(190, 445, 1, 6));

        enemies.put(7, new PurpleEnemy(250, 310, 0, 7));
        enemies.put(8, new BlueEnemy(250, 355, 0, 8));
        enemies.put(9, new BlueEnemy(250, 400, 0, 9));
        enemies.put(10, new BlueEnemy(250, 445, 0, 10));

        enemies.put(11, new PurpleEnemy(310, 310, 2, 11));
        enemies.put(12, new BlueEnemy(310, 355, 2, 12));
        enemies.put(13, new BlueEnemy(310, 400, 2, 13));
        enemies.put(14, new BlueEnemy(310, 445, 2, 14));

        enemies.put(15, new PurpleEnemy(370, 310, 0, 15));
        enemies.put(16, new BlueEnemy(370, 355, 0, 16));
        enemies.put(17, new BlueEnemy(370, 400, 0, 17));
        enemies.put(18, new BlueEnemy(370, 445, 0, 18));

        enemies.put(19, new BlueEnemy(430, 445, 0, 19));
        enemies.put(20, new BlueEnemy(430, 400, 0, 20));
        enemies.put(21, new BlueEnemy(430, 355, 0, 21));
        enemies.put(22, new PurpleEnemy(430, 310, 0, 22));

        enemies.put(23, new BlueEnemy(490, 445, 1, 23));
        enemies.put(24, new BlueEnemy(490, 400, 1, 24));
        enemies.put(25, new BlueEnemy(490, 355, 1, 25));
        enemies.put(26, new PurpleEnemy(490, 310, 1, 26));

        enemies.put(27, new BlueEnemy(550, 445, 0, 27));
        enemies.put(28, new BlueEnemy(550, 400, 0, 28));
        enemies.put(29, new BlueEnemy(550, 355, 0, 29));
        enemies.put(30, new PurpleEnemy(550, 310, 0, 30));

        enemies.put(31, new BlueEnemy(610, 445, 2, 31));
        enemies.put(32, new BlueEnemy(610, 400, 2, 32));
        enemies.put(33, new BlueEnemy(610, 355, 2, 33));
        enemies.put(34, new PurpleEnemy(610, 310, 2, 34));

        enemies.put(35, new BlueEnemy(670, 445, 0, 35));
        enemies.put(36, new BlueEnemy(670, 400, 0, 36));
        enemies.put(37, new BlueEnemy(670, 355, 0, 37));

        //Red enemies
        enemies.put(38, new RedEnemy(250, 265, 0, 38));
        enemies.put(39, new RedEnemy(310, 265, 2, 39));
        enemies.put(40, new RedEnemy(370, 265, 0, 40));
        enemies.put(41, new RedEnemy(430, 265, 0, 41));
        enemies.put(42, new RedEnemy(490, 265, 1, 42));
        enemies.put(43, new RedEnemy(550, 265, 0, 43));

        //Flag ships
        enemies.put(44, new FlagShip(310, 215, 2, 44));
        enemies.put(47, new FlagShip(490, 215, 1, 47));
        //if on level three or higher, place two extra flagships
        if(level > 2){
            enemies.put(45, new FlagShip(370, 215, 2, 45));
            enemies.put(46, new FlagShip(430, 215, 1, 46));
        }
        //if not, null entries
        else{
            enemies.put(45, null);
            enemies.put(46, null);
        }
    }
}
