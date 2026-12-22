package galaxian.util.updater;

import galaxian.accessory.EnemyExplosion;
import galaxian.accessory.PlayerExplosion;
import galaxian.main.Main;
import galaxian.object.enemy.Enemy;
import galaxian.object.enemy.FlagShip;
import galaxian.object.player.Player;
import galaxian.util.initializer.GameInitializer;
import galaxian.util.musicPlayer.MusicPlayer;
import galaxian.util.renderer.GameRenderer;
import org.newdawn.slick.GameContainer;
import org.newdawn.slick.Image;
import org.newdawn.slick.Input;
import org.newdawn.slick.SlickException;

import java.util.HashMap;
import java.util.Random;
/**
 * Class that handles input in the main game.
 * Updates the model like all other updater classes
 */
public class GameUpdater {
	//game container member variable - part of Slick2D
    private GameContainer gc;
    //enemy hashmap and player
    private HashMap<Integer, Enemy> enemies;
    private Player player;
    //random variable
    private Random random;
    //longs used to measure time
    private long lastUpdate;
    private long lastActivate;
    private long lastFlagship;
    private long deathTime;
    private long endLevelTime;
    private long gameOverTime;
    //ints used as limits
    private int numberLimit;
    private int activeNumber;
    //booleans to gauge state of aliens, the level, and the player
    private boolean inProgress;
    private boolean hasNormalEnemy;
    private boolean hasFlagship;
    private boolean hasRedEnemy;
    private boolean playerDeath;

    public GameUpdater(GameContainer gc) throws SlickException {
    	//setting member variables
        this.gc = gc;

        this.enemies = Main.model.getEnemies();
        this.player = Main.model.getPlayer();

        random = new Random();

        lastUpdate = System.currentTimeMillis() - 3000;
        lastFlagship = System.currentTimeMillis()- 3000;
        numberLimit = 0;
        activeNumber = 0;
        inProgress = false;
        hasFlagship = true;
        hasNormalEnemy = true;
        hasRedEnemy = true;
    }
    /**
     * Function responsible for receiving input & updating the model.
     */
    public void updateGame() throws SlickException {
    	//if P is pressed, update Model with paused info
        if(gc.getInput().isKeyPressed(Input.KEY_P)){
            Main.model.setPaused(!Main.model.isPaused());
        }
        //if the game is NOT paused.
        if(!Main.model.isPaused()) {
        	//update all enemies
            updateEnemy();
            //update background
            Main.model.getBackground().update();
            //if player is alive, activate enemies
            if (!playerDeath) {
                awakeEnemy();
            }
            //if player is dead, handle it
            else {
                deathHandler();
            }
            //if the player is present, update it and detect collision
            if (player != null) {
                player.update(gc.getInput());
                detectCollision();
            }
            //update all enemy explosions if present
            EnemyExplosion[] enemyExplosion = Main.model.getEnemyExplosion();
            for (int i = 0; i < enemyExplosion.length; i++) {
                if (enemyExplosion[i] != null) {
                    enemyExplosion[i].update();
                }
            }

            //update player explosion if present
            if (Main.model.getPlayerExplosion() != null) {
                Main.model.getPlayerExplosion().update();
            }
            //handle game over if there are no lives left
            if (Main.model.getLives() == 0) {
                gameOverHandler();
            }
            //handle level transition if all enemies killed.
            if (Main.model.getNumberOfEnemies() == 0) {
                levelUpHandler();
            }
        }
    }
    /**
     * Function handling the player losing the game
     */
    private void gameOverHandler() throws SlickException {
    	//stop the background music
        MusicPlayer.stopBGM();
        //if enough time has passed, set booleans in Model object
        if(System.currentTimeMillis() - gameOverTime > 4000) {
            Main.model.setInGame(false);
            Main.model.setGameOver(true);
        }
    }
    /**
     * Function handling the transition to the next level
     */
    private void levelUpHandler() throws SlickException {
    	
        if(System.currentTimeMillis() - endLevelTime > 5000) {
        	//copying the player, and redrawing everything
            Player temp = player;
            GameInitializer.initGame(gc, Main.model.getLives(), Main.model.getLevel() + 1, Main.model.getScore());
            enemies = Main.model.getEnemies();
            Main.model.getPlayer().setPosX(temp.getPosX());
            Main.model.getPlayer().setPosY(temp.getPosY());
            Main.model.getPlayer().setHasShot(temp.isHasShot());
            Main.model.getPlayer().setBullet(temp.getBullet());
            if(Main.model.getPlayer().getBullet() != null) {
                Main.model.getPlayer().getBullet().setPlayer(Main.model.getPlayer());
            }
            //setting member variable
            player = Main.model.getPlayer();
        }
    }
    /**
     * Function to handle the death of the player
     */
    private void deathHandler() throws SlickException {
    	//if enough time has elapsed since the player's death
        if(System.currentTimeMillis() - deathTime > 5000){
        	//player is no longer dead, change the difficulty of the game
        	//temporarily
            playerDeath = false;
            lastUpdate = System.currentTimeMillis() - 3000;
            lastFlagship = System.currentTimeMillis()- 3000;
            numberLimit = 0;
            activeNumber = 0;
            inProgress = false;
            //create new player
            Main.model.setPlayer(new Player(400, 970));
            //set player member variable again
            player = Main.model.getPlayer();
        }
    }
    /**
     * Function responsible for detecting bullet collision between
     * players and enemies and vice versa
     */
    private void detectCollision() throws SlickException {
    	//code handling player-enemy bullet collision, updates score
        if(player.isHasShot()){
            for(int j = 0; j < 48; j ++) {
                if(enemies.get(j) == null){
                    continue;
                }
                //if the bullet has hit an enemy
                if (player.getBullet().getHitBox().intersects(enemies.get(j).getHitBox())) {
                    player.setHasShot(false);
                    //if the enemy is attacking
                    if(enemies.get(j).isActivated()){
                    	//enemy is a flagship
                        if((j >43) && (j < 48)){
                            int choice = random.nextInt(4);
                            int score = 150;
                            if(choice == 0){
                                score = 200;
                            }
                            else if(choice == 1){
                                score = 300;
                            }
                            else if(choice == 2){
                                score = 800;
                            }
                            Main.model.setScore(Main.model.getScore() + score);
                            GameRenderer.hitFlagShip(enemies.get(j).getPosX(), enemies.get(j).getPosY(), score, System.currentTimeMillis());
                        }
                        Main.model.setScore(Main.model.getScore() + enemies.get(j).getScore() * 2);
                    }
                    //enemy was not attacking
                    else {
                        Main.model.setScore(Main.model.getScore() + enemies.get(j).getScore());
                    }
                    //add enemy explosion
                    Main.model.setEnemyExplosion(new EnemyExplosion(enemies.get(j).getPosX(), enemies.get(j).getPosY(), 4, 0), 0);
                    //if flagship was killed, play special sound, if not, play normal kill sound
                    if(enemies.get(j) != null){
                        if(enemies.get(j).isActivated() && enemies.get(j) instanceof FlagShip){
                            MusicPlayer.playHighScoreEnemyMusic();
                        }
                        else {
                            MusicPlayer.playEnemyDeathMusic();
                        }
                    }
                    //null out killed enemy, and null player bullet
                    enemies.put(j, null);
                    player.setBullet(null);
                    Main.model.setNumberOfEnemies(Main.model.getNumberOfEnemies() - 1);

                    //if there are no enemies, get the time at the end of the level
                    if(Main.model.getNumberOfEnemies() == 0){
                        endLevelTime = System.currentTimeMillis();
                    }
                    break;
                }
            }
            //if the player has shot, update the bullet
            if(player.isHasShot()) {
                player.getBullet().update();
            }
        }

        //code handling enemy-player collision here
        for (int j = 0; j < 48; j++) {
            if (enemies.get(j) == null) {
                continue;
            }
            //if enemy has hit player
            if (enemies.get(j).getHitBox().intersects(player.getHitBox())) {
            	//play death music, player loses lives, get time values, set booleans
                MusicPlayer.playDeathMusic();
                Main.model.setLives(Main.model.getLives() - 1);
                gameOverTime = System.currentTimeMillis();
                deathTime = System.currentTimeMillis();
                playerDeath = true;
                Main.model.setEnemyExplosion(new EnemyExplosion(enemies.get(j).getPosX(), enemies.get(j).getPosY(), 4, 1), 1);
                Main.model.setPlayerExplosion(new PlayerExplosion(player.getPosX(), player.getPosY(), 4));
                //if flagship was killed, play special sound, if not, play normal kill sound
                if(enemies.get(j) != null){
                    if(enemies.get(j).isActivated() && enemies.get(j) instanceof FlagShip){
                        MusicPlayer.playHighScoreEnemyMusic();
                    }
                    else {
                        MusicPlayer.playEnemyDeathMusic();
                    }
                }
                //null out enemy and player
                enemies.put(j, null);
                player = null;
                Main.model.setPlayer(null);
                Main.model.setNumberOfEnemies(Main.model.getNumberOfEnemies() - 1);
                if(Main.model.getNumberOfEnemies() == 0){
                    endLevelTime = System.currentTimeMillis();
                }
                break;
            }
        }
        //code handling enemy-player bullet collision
        //if player is not null
        if(player != null) {
            for (int i = 0; i < Enemy.bullets.size(); i++) {
                if (Enemy.bullets.get(i) == null) {
                    continue;
                }
                //if a bullet has hit the player
                //lose a life, play music, get times, set booleans
                if (Enemy.bullets.get(i).getHitBox().intersects(player.getHitBox())) {
                    Enemy.bullets.put(i, null);
                    Main.model.setLives(Main.model.getLives() - 1);
                    MusicPlayer.playDeathMusic();
                    gameOverTime = System.currentTimeMillis();
                    deathTime = System.currentTimeMillis();
                    playerDeath = true;
                    Main.model.setPlayerExplosion(new PlayerExplosion(player.getPosX(), player.getPosY(), 4));
                    player = null;
                    Main.model.setPlayer(null);
                    break;
                }
            }
        }
    }
    /**
     * Function responsible for updating all enemy information
     */
    private void updateEnemy() throws SlickException {
    	//boolean used to check if all enemies are active or not
        boolean checkAllActive = true;
        for(int i = 0; i < Main.model.getEnemies().size(); i ++){
            if(enemies.get(i) != null) {
                if (!enemies.get(i).isActivated()) {
                    checkAllActive = false;
                }
            }
        }
        //if all enemies are active, then all enemies will not return after attacking
        if(checkAllActive){
            for(int i = 0; i < Main.model.getEnemies().size(); i ++){
                if(enemies.get(i) != null) {
                    enemies.get(i).setLastEnemies(true);
                }
            }
        }
        //Update all non-null enemies
        for (int j = 0; j < 48; j ++){
            Enemy enemy = enemies.get(j);
            if(enemy != null){
                enemy.update();
            }
        }
        //Update all enemy bullets
        for(int i = 0; i < Enemy.bullets.size(); i ++){
            if(Enemy.bullets.get(i) != null){
                Enemy.bullets.get(i).update();
            }
        }
    }
    /**
     * Function responsible for activating enemies based on time
     * and other constraints
     */
    private void awakeEnemy() throws SlickException {
    	//get time
        long time = System.currentTimeMillis();
        //if enough time has elapsed and there is no attack in progress
        //roll a random chance to make an enemy attack, and get a time for
        //when the boolean was set
        if ((time - lastUpdate > 5000) && (!inProgress)) {
            int choice = random.nextInt(10);
            if(choice < 10){
                inProgress = true;
                numberLimit = random.nextInt(6 + Main.model.getLevel());
                lastActivate = System.currentTimeMillis();
            }
        }
        //if there is an attack in progress
        if(inProgress){
        	//if there are too many enemies active at once
            if(activeNumber >= numberLimit){
            	//reset in progress and time variables
                inProgress = false;
                lastUpdate = System.currentTimeMillis();
                activeNumber = 0;
            }
            //if enough time has passed, activate an enemy and increment the
            //counter variable
            else if(System.currentTimeMillis() - lastActivate > 1500){
                if(hasNormalEnemy) {
                    activateEnemy();
                    activeNumber++;
                    lastActivate = System.currentTimeMillis();
                }
            }
        }
        //if enough time has elapsed since the last flagship attack
        if(System.currentTimeMillis() - lastFlagship > 7000){
        	//if is a flagship left, activate one
            if(hasFlagship) {
                activateFlagship();
            }
            //if there are still red enemies left, activate them
            else if(hasRedEnemy) {
                activateRedEnemy();
            }
            //set time variable
            lastFlagship = System.currentTimeMillis();
        }
    }
    /**
     * Function responsible for activating red enemies
     */
    private void activateRedEnemy() throws SlickException {
    	//random direction
        int direction = random.nextInt(100);
        //code to determine from which side a red ship needs to be taken
        int index;
        if (direction % 2 == 1) {
            int i = 38;
            while (true) {
                if(i > 43) {
                    hasRedEnemy = false;
                    break;
                }
                if (enemies.get(i) == null) {
                    i++;
                } else if (!enemies.get(i).isInGroup()) {
                    i++;
                } else {
                    break;
                }
            }
            index = i;
        }
        else {
            int i = 43;
            while (true) {
                if(i < 0){
                    hasRedEnemy = false;
                    break;
                }
                if (enemies.get(i) == null) {
                    i--;
                } else if (!enemies.get(i).isInGroup()) {
                    i--;
                } else {
                    break;
                }
            }
            index = i;
        }
        //if red enemies have been found, let them fly in formation
        //play music, set values etc.
        if(hasRedEnemy) {
            enemies.get(index).setSpeedX(0);
            enemies.get(index).setSpeedY(-4);
            enemies.get(index).setInGroup(false);
            enemies.get(index).setInitialTime(System.currentTimeMillis());
            enemies.get(index).setActivated(true);
            MusicPlayer.playEnemyFallingMusic();
        }
    }
    /**
     * Function responsible for activating a flagship
     */
    private void activateFlagship() throws SlickException {
    	//random direction
        int direction = random.nextInt(100);
        //code to determine from which side a flagship needs to be taken
        int index;
        if (direction % 2 == 1) {
            int i = 44;
            while (true) {
                if(i > 47) {
                    hasFlagship = false;
                    break;
                }
                if (enemies.get(i) == null) {
                    i++;
                } else if (!enemies.get(i).isInGroup()) {
                    i++;
                } else {
                    break;
                }
            }
            index = i;
        } else {
            int i = 47;
            while (true) {
                if(i < 44) {
                    hasFlagship = false;
                    break;
                }
                if (enemies.get(i) == null) {
                    i--;
                } else if (!enemies.get(i).isInGroup()) {
                    i--;
                } else {
                    break;
                }
            }
            index = i;
        }


        //if a flagship is present, run the code below responsible for activating 
        //the flagship itself and up to two red enemies
        if(hasFlagship) {
            int[] range;

            if(index < 46) {
                range = new int[]{index - 6, index - 5, index - 4};
            }
            else{
                range = new int[]{index - 4, index - 5, index - 6};
            }

            int numberOfRed = 0;
            int j = 0;

            enemies.get(index).setSpeedX(0);
            enemies.get(index).setSpeedY(-4);
            enemies.get(index).setInGroup(false);
            enemies.get(index).setInitialTime(System.currentTimeMillis());
            enemies.get(index).setActivated(true);
            MusicPlayer.playEnemyFallingMusic();

            while((j < 3) && (numberOfRed < 2)){
                if(enemies.get(range[j]) != null){
                    numberOfRed ++;
                    enemies.get(range[j]).setSpeedX(0);
                    enemies.get(range[j]).setSpeedY(-4);
                    enemies.get(range[j]).setInGroup(false);
                    enemies.get(range[j]).setInitialTime(System.currentTimeMillis());
                    enemies.get(range[j]).setActivated(true);
                    enemies.get(range[j]).setWithFlag(true);
                    enemies.get(range[j]).setFlagIndex(index);
                    MusicPlayer.playEnemyFallingMusic();
                }
                j++;
            }
        }
    }
    /**
     * Function responsible for activating blue and purple enemies
     */
    public void activateEnemy() throws SlickException {
    	//random direction
        int direction = random.nextInt(100);
        int index;
        //code to determine which side the enemy will come from
        if (direction % 2 == 1) {
            int i = 0;
            while (true) {
                if(i > 37) {
                    hasNormalEnemy = false;
                    break;
                }
                if (enemies.get(i) == null) {
                    i++;
                } else if (!enemies.get(i).isInGroup()) {
                    i++;
                } else {
                    break;
                }
            }
            index = i;
        }
        else {
            int i = 37;
            while (true) {
                if(i < 0){
                    hasNormalEnemy = false;
                    break;
                }
                if (enemies.get(i) == null) {
                    i--;
                } else if (!enemies.get(i).isInGroup()) {
                    i--;
                } else {
                    break;
                }
            }
            index = i;
        }
        //if a purple or blue enemy that can attack is found, 
        //run code to attack and play sound
        if(hasNormalEnemy) {
            enemies.get(index).setSpeedX(0);
            enemies.get(index).setSpeedY(-4);
            enemies.get(index).setInGroup(false);
            enemies.get(index).setInitialTime(System.currentTimeMillis());
            enemies.get(index).setActivated(true);
            MusicPlayer.playEnemyFallingMusic();
        }
    }

}
