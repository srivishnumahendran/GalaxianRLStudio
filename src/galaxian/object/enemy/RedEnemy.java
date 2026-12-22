package galaxian.object.enemy;

import galaxian.main.Main;
import galaxian.object.bullets.EnemyBullet;
import org.newdawn.slick.SlickException;
/**
 * Class responsible for holding data representing red enemies
 * Subclass of Enemy.
 */
public class RedEnemy extends Enemy{

    public RedEnemy(int x, int y, int initialImg, int index) throws SlickException {
    	//setting member variables inherited
        super("RedEnemy", x, y, initialImg);

        this.withFlag = false;

        speedX = 0;
        speedY = -4;

        score = 60;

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
        //adjust position of image and hitbox location if not with flagship
        if(!withFlag) {
            posX += speedX;
            posY += speedY;
            hitBox.setLocation(posX - 15, posY - 12);
          //setting speed based on position of enemy onscreen and index of enemy in hashmap
            if (posY <= initialY) {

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
            else if (posY < 700) {
            	//rotation calculated and speed adjusted
                rotation = calculateRotationFacePlayer();
                if(Main.model.getPlayer() != null) {
                    speedX += (Main.model.getPlayer().getPosX() - posX) / 2000;
                }
            }
            //if enemy is elsewhere
            else {
                rotation = calculateRotationFacePlayer();
                speedX -= (speedX - 0) / 30;
                speedY += 0.02f;
            }
        }
        //code to handle moving in formation with a flagship
        else {
            if(Main.model.getEnemies().get(flagIndex) != null){
                speedX = Main.model.getEnemies().get(flagIndex).speedX;
                speedY = Main.model.getEnemies().get(flagIndex).speedY;
                rotation = Main.model.getEnemies().get(flagIndex).getRotation();
            }
            else{
                rotation = calculateRotationFacePlayer();
            }
            posX += speedX;
            posY += speedY;
            hitBox.setLocation(posX - 15, posY - 12);
        }
        //if the enemy is off the sides of the screens
        if ((posY > 1200) || (posX < -40) || (posX > 840)) {
            posY = -40;
            posX = initialX;
            rotation = 0;
            activated = false;
            reload = true;
            withFlag = false;
        }
    }
    /**
     * Function responsible for updating member variables when
     * the enemy is returning to the convoy
     */
    @Override
    protected void reload() {

        posX = inGroupX;
        posY += 5;
        hitBox.setLocation(posX - 15, posY - 12);

        if(initialY - posY < 1){
            posY = initialY;
            reload = false;
            inGroup = true;
        }
    }

}