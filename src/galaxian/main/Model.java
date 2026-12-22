package galaxian.main;

import galaxian.accessory.Background;
import galaxian.accessory.EnemyExplosion;
import galaxian.accessory.PlayerExplosion;
import galaxian.object.enemy.Enemy;
import galaxian.object.player.Player;
import galaxian.util.updater.GameUpdater;
import java.util.HashMap;
/**
 * Class responsible for holding all the data about the running game, regardless of the current game stage
 */
public class Model {
	//booleans pertaining to the stage of the game, intro, main loop, finished, or paused.
    private boolean startPage;
    private boolean inGame;
    private boolean gameOver;
    private boolean paused;
    /*ints pertaining to the game, level number, enemies, player score, number of lives
    window width and height, and a highscore.*/
    private int level;
    private int numberOfEnemies;
    private int score;
    private int lives;
    private int windowWidth;
    private int windowHeight;
    public static int highScore;
    /*Objects/object arrays that store significant objects, the player, the background of the game
     * the arrangement of enemies, enemy/player explosions, updater object and the main object*/
    private Player player;
    private Background background;
    //hashmap is used because it is faster than an array
    private HashMap<Integer, Enemy> enemies;
    private PlayerExplosion playerExplosion;
    private EnemyExplosion[] enemyExplosion;
    private GameUpdater gameUpdater;
    private Main mainApp;

    public Model(Main mainApp){
    	//setting member variables.
        this.startPage = true;
        this.inGame = false;
        this.gameOver = false;
        this.paused = false;

        this.level = 1;
        this.numberOfEnemies = 46;
        this.score = 0;
        this.lives = 3;
        this.windowHeight = 1100;
        this.windowWidth = 800;
        highScore = 0;
        //at initialisation, many of these objects do not exist yet
        this.player = null;
        this.enemies = null;
        this.playerExplosion = null;
        this.enemyExplosion = new EnemyExplosion[2];
        this.mainApp = mainApp;
    }
    //getter and setter functions
    public boolean isStartPage() {
        return startPage;
    }

    public void setStartPage(boolean startPage) {
        this.startPage = startPage;
    }

    public boolean isInGame() {
        return inGame;
    }

    public void setInGame(boolean inGame) {
        this.inGame = inGame;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public void setGameOver(boolean gameOver) {
        this.gameOver = gameOver;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public int getNumberOfEnemies() {
        return numberOfEnemies;
    }

    public void setNumberOfEnemies(int numberOfEnemies) {
        this.numberOfEnemies = numberOfEnemies;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public int getLives() {
        return lives;
    }

    public void setLives(int lives) {
        this.lives = lives;
    }

    public int getWindowWidth() {
        return windowWidth;
    }

    public int getWindowHeight() {
        return windowHeight;
    }

    public Player getPlayer() {
        return player;
    }

    public void setPlayer(Player player) {
        this.player = player;
    }

    public Background getBackground() {
        return background;
    }

    public void setBackground(Background background) {
        this.background = background;
    }

    public HashMap<Integer, Enemy> getEnemies() {
        return enemies;
    }

    public void setEnemies(HashMap<Integer, Enemy> enemies) {
        this.enemies = enemies;
    }

    public PlayerExplosion getPlayerExplosion() {
        return playerExplosion;
    }

    public void setPlayerExplosion(PlayerExplosion playerExplosion) {
        this.playerExplosion = playerExplosion;
    }

    public EnemyExplosion[] getEnemyExplosion() {
        return enemyExplosion;
    }

    public void setEnemyExplosion(EnemyExplosion enemyExplosion, int index) {
        this.enemyExplosion[index] = enemyExplosion;
    }

    public GameUpdater getGameUpdater() {
        return gameUpdater;
    }

    public void setGameUpdater(GameUpdater gameUpdater){
        this.gameUpdater = gameUpdater;
    }

    public Main getMain() {
        return mainApp;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }
}
