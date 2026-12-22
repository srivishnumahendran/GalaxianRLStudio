package galaxian.util.musicPlayer;

import org.newdawn.slick.SlickException;
import org.newdawn.slick.Sound;
/**
 * Class responsible for playing music/sounds in the game
 */
public class MusicPlayer {
	//static member variables for the intro music, bg music and enemy attack music
    static Sound startMusic;
    static Sound backgroundMusic;
    static Sound enemyFallingMusic;
    /**
     * Function responsible for playing intro music
     */
    public static void playStartMusic() throws SlickException {

        startMusic = new Sound("audio/Galaxian_start.wav");
        startMusic.play(1, 0.1f);
    }
    /**
     * Function responsible for playing background music
     */
    public static void playBGM() throws SlickException {

        backgroundMusic = new Sound("audio/Galaxian_Background.ogg");
        backgroundMusic.loop(1, 0.1f);
    }
    /**
     * Function responsible for playing enemy killed music
     */
    public static void playEnemyDeathMusic() throws SlickException {

        Sound sound = new Sound("audio/enemyDeath.ogg");
        sound.play(1, 20);
    }
    /**
     * Function responsible for playing a sound when you have beaten your high score
     */
    public static void playHighScoreEnemyMusic() throws SlickException{
        Sound sound = new Sound("audio/highscoredeath.ogg");
        sound.play(1, 20);
    }
    /**
     * Function responsible for playing a sound when an enemy is attacking
     */
    public static void playEnemyFallingMusic() throws SlickException {
    	//if music is currently playing
        if(enemyFallingMusic != null) {
        	//stop music
            enemyFallingMusic.stop();
        }
        //play music
        enemyFallingMusic = new Sound("audio/enemyFalling.ogg");
        enemyFallingMusic.play();
    }
    /**
     * Function responsible for playing shooting sound
     */
    public static void playFireMusic() throws SlickException {

        Sound fireSound = new Sound("audio/playerFire.wav");
        fireSound.play(1, 0.1f);
    }
    /**
     * Function responsible for playing death sound
     */
    public static void playDeathMusic() throws SlickException {

        Sound deathSound = new Sound("audio/deathSound.ogg");
        deathSound.play();
    }

    /**
     * Function responsible for stopping the background music
     */
    public static void stopBGM() throws SlickException{

        backgroundMusic.stop();
    }



}
