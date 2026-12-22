package galaxian.object.bullets;

import galaxian.main.Main;
import galaxian.object.player.Player;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
import org.newdawn.slick.geom.Rectangle;
import org.newdawn.slick.geom.Shape;
/**
 * Class responsible for handling the data of the player's bullet
 */
public class PlayerBullet {
	//player object
    private Player player;
    //image of bullet
    private Image img;
    //speed of bullet, just straight up
    private int speed;
    //position of bullet on screen
    private int posX;
    private int posY;
    //shape object for the hitbox
    private Shape hitBox;
    
    public PlayerBullet() throws SlickException {
    	//setting member variables
    	//setting player object
        this.player = Main.model.getPlayer();
        //setting image of bullet
        this.img = new Image("images/playerBullet.png");

        this.speed = 15;
        //position set relative to player position
        this.posX = player.getPosX();
        this.posY = player.getPosY() - 38;
        //hitbox is a rectangle, closest to visual size of bullet
        this.hitBox = new Rectangle(posX - 2, posY, 4, 12);
    }
    /**
     * Function responsible for updating the position of the bullet and its hitbox
     * along with the status of the player depending on the bullet's location
     */
    public void update(){
    	//if bullet on screen
        if(posY > -20) {
        	//update bullet and hitbox position
            posY -= speed;
            hitBox.setCenterY(posY);
        }
        else{
        	//update player's shooting and bullet status
            player.setHasShot(false);
            player.setBullet(null);
        }
    }
    //getter and setter functions
    public Image getImg() {
        return img;
    }

    public int getPosX() {
        return posX;
    }

    public int getPosY() {
        return posY;
    }

    public Shape getHitBox() {
        return hitBox;
    }

    public void setPlayer(Player player) {
        this.player = player;
    }
}
