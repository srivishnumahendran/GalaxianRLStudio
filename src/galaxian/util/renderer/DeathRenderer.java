package galaxian.util.renderer;

import org.newdawn.slick.Graphics;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
/**
 * Class responsible for drawing the restart screen upon all lives being lost
 */
public class DeathRenderer extends Renderer{

    public DeathRenderer(){}

    public static void deathRenderer(Graphics g) throws SlickException {
    	//using inherited methods
        renderBackGround(g);

        renderGameInfo();
        //getting and drawing the restart image.
        Image restart = new Image("images/Restart.png");
        restart.drawCentered(400, 550);
    }
}
