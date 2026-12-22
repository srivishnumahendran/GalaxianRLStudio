package galaxian.util.updater;

import galaxian.main.Main;
import galaxian.util.initializer.GameInitializer;
import galaxian.util.musicPlayer.MusicPlayer;
import org.newdawn.slick.GameContainer;
import org.newdawn.slick.Input;
import org.newdawn.slick.SlickException;
/**
 * Class that handles input on the death screen.
 * Updates the model like all other updater classes
 */
public class DeathUpdater {

    public static void updateDeathPage(GameContainer gc) throws SlickException {
    	//If the Enter key is input
        if(gc.getInput().isKeyPressed(Input.KEY_ENTER)){
        	//set booleans in Model object
            Main.model.setGameOver(false);
            Main.model.setInGame(true);
            //initialise game with given parameters
            GameInitializer.initGame(gc, 3, 1, 0);
            //play start music
            MusicPlayer.playStartMusic();
            MusicPlayer.playBGM();
        }
        //updating background
        Main.model.getBackground().update();
    }
}
