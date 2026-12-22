package galaxian.object.player;

import galaxian.object.bullets.PlayerBullet;
import galaxian.util.musicPlayer.MusicPlayer;
import org.newdawn.slick.Image;
import org.newdawn.slick.Input;
import org.newdawn.slick.SlickException;
import org.newdawn.slick.geom.Polygon;
import org.newdawn.slick.geom.Shape;
/**
 * Class responsible for handling the input for the player and updating
 * position data when input occurs.
 */
public class Player {
	//boolean indicating whether the player has fired
    private boolean hasShot;
    //position and speed variables
    private int posX;
    private int posY;
    private int speedX;
    //Shape object which serves as a hitbox
    private Shape hitBox;
    //Image array which stores images of player
    protected Image[] img;
    //PlayerBullet object to represent fired bullet
    private PlayerBullet bullet;
    
    public Player(int x, int y) throws SlickException {
    	//setting member variables
        speedX = 3;

        this.img = new Image[2];
        img[0] = new Image("images/player0.png");
        img[1] = new Image("images/player1.png");

        this.posX = x;
        this.posY = y;
        //local variable used to create a polygon which serves as the hitbox
        float[] boundary = new float[]{x, y - 38, x - 15, y, x - 15, y + 20, x + 13, y + 20, x + 13, y};
        this.hitBox = new Polygon(boundary);

        this.hasShot = false;

        this.bullet = null;
    }
    /**
     * Function which constantly updates the member variables if 
     * it detects user input from the correct keys
     */
    public void update(Input input) throws SlickException {
    	//if left or A is pressed
        if(input.isKeyDown(Input.KEY_LEFT) || input.isKeyDown(Input.KEY_A)){
        	//if the player is not at the edge of the screen
            if(posX > 50){
            	//change position
                posX -= speedX;
            }
        }
        //if right or D is pressed
        if(input.isKeyDown(Input.KEY_RIGHT) || input.isKeyDown(Input.KEY_D)){
        	//if the player is not at the edge of the screen
            if(posX < 750) {
            	//change position
                posX += speedX;
            }
        }
        //if space is pressed and the player has not shot
        if(input.isKeyDown(Input.KEY_SPACE) && !hasShot){
        	//set boolean, initialise PlayerBullet object and play sound
            hasShot = true;
            bullet = new PlayerBullet();
            MusicPlayer.playFireMusic();
        }
        //adjust hitbox location
        hitBox.setCenterX(posX);
    }
    //getter and setter functions
    public Image getImg() {

        if(!hasShot) {
            return img[0];
        }
        else{
            return img[1];
        }
    }

    public int getPosX() {
        return posX;
    }

    public int getPosY() {
        return posY;
    }

    public void setPosX(int posX) {
        this.posX = posX;
    }

    public void setPosY(int posY) {
        this.posY = posY;
    }

    public Shape getHitBox() {
        return hitBox;
    }

    public boolean isHasShot() {
        return hasShot;
    }

    public void setHasShot(boolean hasShot) {
        this.hasShot = hasShot;
    }

    public PlayerBullet getBullet() {
        return bullet;
    }

    public void setBullet(PlayerBullet bullet) {
        this.bullet = bullet;
    }

}
