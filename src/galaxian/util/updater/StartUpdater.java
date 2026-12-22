package galaxian.util.updater;

import galaxian.main.Main;
import galaxian.util.initializer.GameInitializer;
import galaxian.util.musicPlayer.MusicPlayer;
import org.newdawn.slick.GameContainer;
import org.newdawn.slick.Input;
import org.newdawn.slick.SlickException;
/**
 * Class that handles input on the start screen.
 * Updates the model like all other updater classes
 */
public class StartUpdater {

    private static long startTime = 0;

    public StartUpdater(){}

    public static void updateStartPage(GameContainer gc, long time) throws SlickException {

        if(startTime == 0) {
            startTime = time;
        }
        //If the Enter key is input
        if(gc.getInput().isKeyPressed(Input.KEY_ENTER)){
        	//set booleans in Model object
            Main.model.setStartPage(false);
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
