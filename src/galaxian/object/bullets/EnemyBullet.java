package galaxian.object.bullets;

import galaxian.main.Main;
import galaxian.object.enemy.Enemy;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
import org.newdawn.slick.geom.Rectangle;
import org.newdawn.slick.geom.Shape;
/**
 * Class responsible for handling the data of the enemy's bullet
 */
public class EnemyBullet {
	//index of enemy in hashmap
    private int index;
    //speed of bullet in x and y axes
    private float speedX;
    private float speedY;
    //position of bullet in x and y axes
    private float posX;
    private float posY;
    //Shape object representing hitbox
    private Shape hitBox;
    //image of bullet
    private Image img;
    
    public EnemyBullet(Enemy enemy, int index) throws SlickException {
    	//setting member variables
        this.index = index;
        //setting bullet image.
        this.img = new Image("images/EnemyBullet.png");
        //bullet speed is set relative to enemy speed
        this.speedX = enemy.getSpeedX() / 5;
        this.speedY = enemy.getSpeedY();
        //bullet position is set relative to enemy position
        this.posX = enemy.getPosX();
        this.posY = enemy.getPosY() + 10;
        //hitbox is a rectangle, closest to visual size of bullet
        this.hitBox = new Rectangle(posX - 1, posY - 5, 2, 10);
    }
    /**
     * Function responsible for updating the position of the bullet and its hitbox
     * along with the values of the enemy bullet hashmap indices depending on the bullet's location
     */
    public void update(){
    	//increment position variables
        posX += speedX;
        posY += speedY;
        //change hitbox location too.
        hitBox.setLocation(posX - 1, posY - 5);
        //if the bullet is off screen
        if(posY > Main.model.getWindowHeight() + 50) {
        	//set value at index in bullet hashmap to null
            Enemy.bullets.put(index, null);
        }
    }
    //getter and setter functions
    public Image getImg() {
        return img;
    }

    public float getPosX() {
        return posX;
    }

    public float getPosY() {
        return posY;
    }

    public Shape getHitBox() {
        return hitBox;
    }
}
