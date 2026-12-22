package galaxian.object.enemy;

import galaxian.main.Main;
import galaxian.object.bullets.EnemyBullet;
import org.newdawn.slick.SlickException;
/**
 * Class responsible for holding data representing blue enemies
 * Subclass of Enemy.
 */
public class BlueEnemy extends Enemy{

    public BlueEnemy(int x, int y, int initialImg, int index) throws SlickException {
    	//setting member variables inherited
        super("BlueEnemy", x, y, initialImg);

        speedX = 0;
        speedY = -4;

        score = 30;

        rotation = 0;

        this.index = index;
    }
    /**
     * Function responsible for updating member variables when 
     * the enemy is moving towards the player
     */
    @Override
    public void activate() throws SlickException {
    	//call the shoot bullet function
        shootBullet();
        //adjust position of image and hitbox location
        posX += speedX;
        posY += speedY;
        hitBox.setLocation(posX - 15, posY - 12);
        //setting speed based on position of enemy onscreen and index of enemy in hashmap
        if(posY <= initialY) {

            rotation = calculateRotationFirst();
            if (index <= 18) {

                if (speedY <= 0) {
                    speedY += 0.2f;
                    speedX -= 0.2f;
                }

                if ((speedY <= 4) && (speedY > 0)) {
                    speedY += 0.2f;
                    speedX += 0.2f;
                }
            }

            if (index > 18) {

                if (speedY <= 0) {
                    speedY += 0.2f;
                    speedX += 0.2f;
                }

                if ((speedY <= 4) && (speedY > 0)) {
                    speedY += 0.2f;
                    speedX -= 0.2f;
                }
            }
        }
        //if the enemy is beneath convoy
        else if(posY < 800){
        	//rotation calculated and speed adjusted
            rotation = calculateRotationFacePlayer();
            if(Main.model.getPlayer() != null) {
                speedX += (Main.model.getPlayer().getPosX() - posX) / 2000;
            }
            speedX += (400 - posX) / 3000;
        }
        //if enemy is elsewhere
        else{
            rotation = calculateRotationFacePlayer();
            speedX -= (speedX - 0) / 30;
            speedY += 0.02f;
        }
        //if the enemy is off the sides of the screens
        if((posY > 1200) || (posX < -40) || (posX > 840)) {
            posY = -40;
            posX = initialX;
            rotation = 0;
            bulletsRemained = 2;
            activated = false;
            reload = true;
        }
    }
    /**
     * Function responsible for updating member variables when
     * the enemy is returning to the convoy
     */
    @Override
    protected void reload() {
    	//update position variables and hitbox
        posX = inGroupX;
        posY += 5;
        hitBox.setLocation(posX - 15, posY - 12);
        //if the enemy has returned to its position, update booleans
        if(initialY - posY < 1){
            posY = initialY;
            reload = false;
            inGroup = true;
        }
    }

}
