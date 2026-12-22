package galaxian.accessory;

import galaxian.main.Main;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
/**
 * Class responsible for handling player explosion images on death.
 */
public class PlayerExplosion {
	//array of explosion images, there are four images.
    private Image[] images;
    //x and y position of explosion
    private float posX;
    private float posY;
    //time when last image was the set
    private long lastUpdate;
    //used to count the stages of the animation
    private int animationCount;
    private int stage;

    public PlayerExplosion(float posX, float posY, int animationCount) throws SlickException {
    	//setting member variables.
        this.animationCount = animationCount;

        this.images = new Image[animationCount];
        for(int i = 0; i < animationCount; i ++) {
            images[i] = new Image("images/PlayerExplosion" + i + ".png");
        }

        this.posX = posX;
        this.posY = posY;

        this.lastUpdate = System.currentTimeMillis();

        this.stage = 0;
    }
    /**
     * Function responsible for updating the stage that the animation is currently in.
     */
    public void update(){

        if(System.currentTimeMillis() - lastUpdate > 50){
            stage ++;
            lastUpdate = System.currentTimeMillis();
        }

        if(stage >= animationCount){
            Main.model.setPlayerExplosion(null);
        }
    }
    //getter functions
    public Image getImages() {

        if(stage >= animationCount){
            return images[animationCount - 1];
        }

        return images[stage];
    }

    public float getPosX() {
        return posX;
    }

    public float getPosY() {
        return posY;
    }
}
