package galaxian.util.renderer;

import galaxian.accessory.Background;
import galaxian.main.Main;
import galaxian.main.Model;
import org.newdawn.slick.Graphics;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
import org.newdawn.slick.geom.Rectangle;
/**
 * Abstract class providing methods for subclasses to render the background
 * and the game information constantly.
 * Inherited by all other classes in this package
 */
public abstract class Renderer {
	
    public Renderer(){}
    /**
     * Function responsible for rendering the background of stars
     */
    static void renderBackGround(Graphics g){
    	//get background from Model object.
        Background background = Main.model.getBackground();
        //drawing the stars based on data obtained from background object in Model object
        for(int i = 0; i < background.getNumberOfStars(); i ++){
            int stage = background.getStage(i);
            if(stage == 5){
                g.draw(new Rectangle(background.getX(i), background.getY(i), 3f, 3f));
            }
            else if(stage == 4){
                g.draw(new Rectangle(background.getX(i), background.getY(i), 2.5f, 2.5f));
            }
            else if(stage == 3) {
                g.draw(new Rectangle(background.getX(i), background.getY(i), 2f, 2f));
            }
            else if(stage == 2){
                g.draw(new Rectangle(background.getX(i), background.getY(i), 1.5f, 1.5f));
            }
            else if(stage == 1){
                g.draw(new Rectangle(background.getX(i), background.getY(i), 1f, 1f));
            }
            else if(stage == 0) {
                g.draw(new Rectangle(background.getX(i), background.getY(i), 0.5f, 0.5f));
            }
        }
    }
    /**
     * Function responsible for drawing game info text
     * such as Level, Lives, Score, etc.
     */
    static void renderGameInfo() throws SlickException {
    	//getting data from Model object
        int level = Main.model.getLevel();
        int lives = Main.model.getLives();
        int score = Main.model.getScore();
        //drawing level text and the correct number of flags for the level
        Image levelMark = new Image("images/Level.png");
        levelMark.draw(500, 1050);
        for(int i = 0; i < level; i ++){
            Image levelFlag = new Image("images/LevelFlag.png");
            levelFlag.draw(630 + 20 * i, 1043);
        }
        //drawing the lives text and the correct number of lives left
        Image liveMark = new Image("images/Lives.png");
        liveMark.draw(50, 1050);
        for(int i = 0; i < lives - 1; i ++){
            Image liveFlag = new Image("images/LiveFlag.png");
            liveFlag.draw(180 + 30 * i, 1043);
        }
        //drawing points text and the correct number of points
        Image pointsMark = new Image("images/points.png");
        pointsMark.draw(50, 50);
        int length = ("" + score).length();
        for(int i = 0; i < length; i ++){
            int temp = score;
            temp = (int) (temp / (Math.pow(10, (length - 1 - i))));
            Image digits = new Image("images/" + temp + ".png");
            digits.draw(160 + 20 * i, 50);
            score = (int) (score % (Math.pow(10, (length - 1 - i))));
        }
        //drawing highscore text and the correct high score
        Image highPointsMark = new Image("images/highScore.png");
        highPointsMark.draw(400, 50);
        if(Model.highScore < Main.model.getScore()){
            Model.highScore = Main.model.getScore();
        }
        score = Model.highScore;
        length = ("" + Model.highScore).length();
        for(int i = 0; i < length; i ++){
            int temp = score;
            temp = (int) (temp / (Math.pow(10, (length - 1 - i))));
            Image digits = new Image("images/" + temp + ".png");
            digits.draw(650 + 20 * i, 50);
            score = (int) (score % (Math.pow(10, (length - 1 - i))));
        }
    }
}
