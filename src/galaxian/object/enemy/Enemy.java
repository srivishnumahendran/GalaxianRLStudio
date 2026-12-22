package galaxian.object.enemy;

import galaxian.main.Main;
import galaxian.object.bullets.EnemyBullet;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
import org.newdawn.slick.geom.Rectangle;
import org.newdawn.slick.geom.Shape;
import java.util.HashMap;
import java.util.Random;
/**
 * Abstract class that provides member variables and methods for all enemy types to inherit
 * Inherited by all other classes in this package
 */
public abstract class Enemy {
	//image array of enemy, there may be more than one image of an enemy
    protected Image[] img;
    //index of image in img array to use
    private int imageIndex;
    //hashmap, ints and longs related to bullets & their firing
    public static HashMap<Integer, EnemyBullet> bullets;
    private static int bulletIndex = 0;
    protected int bulletsRemained;
    protected  long initialTime;
    protected long lastUpdateTime;
    //booleans related to the status of an enemy, is it in convoy, returning to convoy etc.
    protected boolean inGroup;
    protected boolean activated;
    protected boolean reload;
    protected boolean withFlag;
    protected boolean lastEnemies;
    //floats related to the position of the enemy on screen, in convoy, moving, distance from player etc.
    protected float initialX;
    protected float initialY;
    protected float inGroupX;
    protected float inGroupY;
    protected float posX;
    protected float posY;
    protected float distanceX;
    protected float distanceY;
    //floats related to the speed of the enemy.
    protected float initialSpeed;
    protected float speedX;
    protected float speedY;
    //miscellaneous variables, the score value of the enemy, its index in the hashmap etc.
    protected int score;
    protected int index;
    protected int flagIndex;
    //Shape object representing the hitbox of the enemy
    protected Shape hitBox;
    //Rotation of the enemy's image.
    protected float rotation;
    //random variable used to determine when to shoot a bullet.
    protected Random rd;
    
    public Enemy(String imgName, int x, int y, int initialImg) throws SlickException {
    	//initialising & setting member variables
        rd = new Random();

        bullets = new HashMap<>();
        bulletIndex = 0;
        this.bulletsRemained = rd.nextInt(Main.model.getLevel());

        this.initialX = x;
        this.initialY = y;
        this.inGroupX = x;
        this.inGroupY = y;
        this.posX = x;
        this.posY = y;

        this.initialSpeed = 1;
        this.speedX = 0;
        this.speedY = 0;

        this.inGroup = true;
        this.activated = false;
        this.reload = false;

        this.img = new Image[3];
        img[0] = new Image("images/" + imgName + "0.png");
        img[1] = new Image("images/" + imgName + "1.png");
        img[2] = new Image("images/" + imgName + "2.png");

        this.imageIndex = initialImg;

        this.lastUpdateTime = System.nanoTime();
        //setting hitbox to a rectangle, closest to the visual image representation.
        this.hitBox = new Rectangle(posX - 15, posY - 12, 32, 30);
    }
    /**
     * Function responsible for updating member variables based on game state
     */
    public void update() throws SlickException {

        long currentTime = System.nanoTime();
        //changing image based on the last time the image was changed
        if (currentTime - lastUpdateTime > 200000000) {
            if (imageIndex == 2) {
                imageIndex = 0;
            } else {
                imageIndex++;
            }
            lastUpdateTime = currentTime;
        }
        /*code blocks responsible for inverting the enemy's speed based on 
        * position relative to position in convoy */
        if(initialSpeed > 0){
            if(inGroupX - initialX < 50){
                inGroupX += initialSpeed;
            }
            else{
                initialSpeed = -initialSpeed;
            }
        }
        if(initialSpeed < 0){
            if(initialX - inGroupX < 50){
                inGroupX += initialSpeed;
            }
            else{
                initialSpeed = -initialSpeed;
            }
        }

//        if(lastEnemies){
//            withoutReload();
//        }
//        else {
        	//if enemy in convoy, call func
            if (inGroup) {
                moveInGroup();
            }
            //if enemy is moving towards player, call func
            if (activated) {
                activate();
            }
            //if enemy returning to convoy, call func
            if (reload) {
                reload();
            }
//        }
    }
    /**
     * Function responsible for updating member variables
     *  for the enemy towards the player
     * the enemy DOES NOT return to the convoy after exiting
     * the screen
     */
    public void withoutReload(){
    	//incrementing speed
        posX += speedX;
        posY += speedY;
        hitBox.setLocation(posX - 15, posY - 12);
        rotation = calculateRotationFacePlayer();


    }
    /**
     * Function responsible for updating member variables for when
     * the enemy is in convoy
     */
    public void moveInGroup(){
    	//updating x position and hitbox
        posX = inGroupX;
        hitBox.setX(posX - 15);
    }
    /**
     * Function responsible for updating member variables for when
     * the enemy can shoot a bullet
     */
    public void shootBullet() throws SlickException{
    	//if enough time has elapsed and the enemy can shoot a bullet
        if((System.currentTimeMillis() - initialTime > 700) && (bulletsRemained > 0)){
            boolean choice = rd.nextBoolean();
            //random chance
            if(choice) {
            	//create a bullet and place it in hashmap, increment empty index
                bullets.put(bulletIndex, new EnemyBullet(this, bulletIndex));
                bulletIndex++;
            }
            //decrement bullets available to shoot
            bulletsRemained--;
            //reset variable used to evaluate time since last bullet fired.
            initialTime = System.currentTimeMillis();
        }
    }
    //abstract functions for the subclasses to implement,
    //since some enemies have different behaviours
  
    abstract public void activate() throws SlickException;

    protected abstract void reload();
    /**
     * Function responsible for calculating the rotation of the image
     * required to properly orient the enemy image based on its
     * speed
     */
    public float calculateRotationFirst(){
    	//if the enemy is not out of convoy
        if(!activated){
            return 0;
        }
        //moving only to the right
        if((speedX > 0) && (speedY == 0)){
            return 90;
        }
        //moving only to the left
        if((speedX < 0) && (speedY == 0)){
            return 270;
        }
        //moving only up
        if((speedX == 0) && (speedY > 0)){
            return 180;
        }
        //moving only down
        if((speedX == 0) && (speedY < 0)){
            return 0;
        }
        //moving up to the right
        if((speedX > 0) && (speedY < 0)){
            return (float) (Math.toDegrees(Math.atan2(speedX, -speedY)));
        }
        //moving down to the left
        if((speedX < 0) && (speedY > 0)){
            return (float) (180 + Math.toDegrees(Math.atan2(-speedX, speedY)));
        }
        //moving up to the left
        if((speedX < 0) && (speedY < 0)){
            return (float) (360 - Math.toDegrees(Math.atan2(-speedX, -speedY)));
        }
        //moving down to the right
        if((speedX > 0) && (speedY > 0)){
            return (float) (180 - Math.toDegrees(Math.atan2(speedX, speedY)));
        }

        return 0;
    }
    /**
     * Function responsible for calculating the rotation that 
     * the enemy image needs to have in order to be
     * properly oriented towards the player
     */
    public float calculateRotationFacePlayer(){
    	//if player exists, calculate x and y distance from enemy
        if(Main.model.getPlayer() != null) {
            distanceX = posX - Main.model.getPlayer().getPosX();

            distanceY = posY - Main.model.getPlayer().getPosY();
        }
        //based on distance variables, use math functions to get orientation
        if((distanceX > 0) && (distanceY < 0)){
            return (float) (270 - Math.toDegrees(Math.atan2(-distanceY, distanceX)));
        }
        if((distanceX < 0) && (distanceY > 0)){
            return (float) (90 - Math.toDegrees(Math.atan2(distanceY, -distanceX)));
        }
        if((distanceX < 0) && (distanceY < 0)){
            return (float) (90 + Math.toDegrees(Math.atan2(-distanceY, -distanceX)));
        }
        if((distanceX > 0) && (distanceY > 0)){
            return (float) (Math.toDegrees(Math.atan2(distanceY, distanceX)) - 90);
        }

        return 0;
    }
    //setter and getter functions
    public Image getImg() {
        if(activated) {
            return img[0];
        }
        return img[imageIndex];
    }

    public float getPosX() {
        return posX;
    }

    public float getPosY() {
        return posY;
    }

    public void setSpeedX(float speedX) {
        this.speedX = speedX;
    }

    public float getSpeedX(){
        return this.speedX;
    }

    public void setSpeedY(float speedY) {
        this.speedY = speedY;
    }

    public float getSpeedY(){
        return this.speedY;
    }

    public Shape getHitBox() {
        return hitBox;
    }

    public boolean isInGroup() {
        return inGroup;
    }

    public void setInGroup(boolean inGroup) {
        this.inGroup = inGroup;
    }

    public boolean isActivated() {
        return activated;
    }

    public void setActivated(boolean activated) {
        this.activated = activated;
    }

    public void setReload(boolean reload) {
        this.reload = reload;
    }

    public float getRotation() {
        return rotation;
    }

    public void setInitialTime(long lastShoot) {
        this.initialTime = lastShoot;
    }

    public int getScore() {
        return score;
    }

    public void setWithFlag(boolean withFlag) {
        this.withFlag = withFlag;
    }

    public void setFlagIndex(int flagIndex) {
        this.flagIndex = flagIndex;
    }

    public void setLastEnemies(boolean lastEnemies) {
        this.lastEnemies = lastEnemies;
    }
}
