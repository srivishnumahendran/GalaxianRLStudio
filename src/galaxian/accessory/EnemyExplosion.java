package galaxian.accessory;

import galaxian.main.Main;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
/**
 * This is the class responsible for handling enemy explosion images on death.
 * */
public class EnemyExplosion {
	//array of explosion images, there are four images.
    private Image[] images;
    //x and y position of explosion
    private float posX;
    private float posY;
    //time when last image was set
    private long lastUpdate;
    //used to count the stages of the animation
    private int animationCount;
    private int stage;
    private int index;
    
    public EnemyExplosion(float posX, float posY, int animationCount, int index) throws SlickException {
    	//setting member vars
        this.images = new Image[animationCount];
        for(int i = 0; i < animationCount; i ++) {
            images[i] = new Image("images/EnemyExplosion" + i + ".png");
        }

        this.posX = posX;
        this.posY = posY;

        this.lastUpdate = System.currentTimeMillis();

        this.animationCount = animationCount;
        this.stage = 0;
        this.index = index;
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
            Main.model.setEnemyExplosion(null, index);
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
