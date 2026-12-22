package galaxian.util.renderer;

import galaxian.accessory.EnemyExplosion;
import galaxian.accessory.PlayerExplosion;
import galaxian.main.Main;
import galaxian.object.bullets.EnemyBullet;
import galaxian.object.bullets.PlayerBullet;
import galaxian.object.enemy.Enemy;
import org.newdawn.slick.Graphics;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
import java.util.HashMap;
/**
 * Class responsible for rendering in the main game loop
 * Renders enemies, explosions, the player & the paused icon.
 */
public class GameRenderer extends Renderer{
	//member variables for displaying flagship point value when hit
    private static long hitTime;
    private static boolean hitFlagShip;
    private static float posX;
    private static float posY;
    private static int score;

    public GameRenderer(){}
    /**
     * Function responsible for rendering the main game loop.
     */
    public static void RenderGame(Graphics g) throws SlickException {
    	/*
    	 * Code block handling if a flagship is hit
    	 * and dispalying the correct score value to award
    	 * to the player on screen*/
        if((hitFlagShip) && (System.currentTimeMillis() - hitTime < 500)){
            if(score == 200){
                Image score = new Image("images/GalaxianArcTitle10.png");
                score.drawCentered(posX, posY);
            }
            if(score == 150){
                Image score = new Image("images/GalaxianArcTitle11.png");
                score.drawCentered(posX, posY);
            }
            if(score == 800){
                Image score = new Image("images/GalaxianArcTitle12.png");
                score.drawCentered(posX, posY);
            }
            if(score == 300){
                Image score = new Image("images/GalaxianArcTitle14.png");
                score.drawCentered(posX, posY);
            }
        }
        //if it has been a long time since the flagship was hit, set member boolean to false
        else if((hitFlagShip) && (System.currentTimeMillis() - hitTime > 500)){
            hitFlagShip = false;
        }
        //Inherited methods from abstract class
        renderBackGround(g);

        renderGameInfo();
        //get EnemyExplosion data from Model and render them if available
        EnemyExplosion[] enemyExplosion = Main.model.getEnemyExplosion();
        for (EnemyExplosion explosion : enemyExplosion) {
            if (explosion != null) {
                explosion.getImages().drawCentered(explosion.getPosX(), explosion.getPosY());
            }
        }
        //get PlayerExplosion data from Model and render if available
        PlayerExplosion playerExplosion = Main.model.getPlayerExplosion();
        if(playerExplosion != null){
            playerExplosion.getImages().drawCentered(playerExplosion.getPosX(), playerExplosion.getPosY());
        }
        //Get enemy hashmap from Model and render all enemies in hashmap
        HashMap<Integer, Enemy> enemies = Main.model.getEnemies();
        for (int i = 0; i < 48; i ++){
            Enemy enemy = enemies.get(i);
            if(enemy != null){
                enemy.getImg().drawCentered(enemy.getPosX(), enemy.getPosY());
                enemy.getImg().setRotation(enemy.getRotation());
                for(int j = 0; j < Enemy.bullets.size(); j ++){
                    if(Enemy.bullets.get(j) != null){
                        EnemyBullet bullet = Enemy.bullets.get(j);
                        bullet.getImg().drawCentered(bullet.getPosX(), bullet.getPosY());
                    }
                }
            }
        }
        /*
         * If the Model object has a player, draw the player,
         * if the player has shot, draw the bullet*/
        if(Main.model.getPlayer() != null) {
            Main.model.getPlayer().getImg().drawCentered(Main.model.getPlayer().getPosX(), Main.model.getPlayer().getPosY());
            if (Main.model.getPlayer().isHasShot()) {
                PlayerBullet bullet = Main.model.getPlayer().getBullet();
                bullet.getImg().drawCentered(bullet.getPosX(), bullet.getPosY());
            }
        }
        //If the game is paused, draw paused image.
        if(Main.model.isPaused()){
            Image pause = new Image("images/paused.png");
            pause.drawCentered(400, 750);
        }
    }
    /**
     * Function responsible for setting member variables
     */
    public static void hitFlagShip(float x, float y, int enemyScore, long time){
    	
        hitFlagShip = true;
        hitTime = time;
        posX = x;
        posY = y;
        score = enemyScore;
    }
}
