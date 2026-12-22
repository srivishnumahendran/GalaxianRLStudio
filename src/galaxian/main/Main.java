package galaxian.main;

import java.util.logging.Level;
import java.util.logging.Logger;
import galaxian.accessory.Background;
import galaxian.util.renderer.DeathRenderer;
import galaxian.util.updater.DeathUpdater;
import galaxian.util.renderer.GameRenderer;
import galaxian.util.renderer.StartRenderer;
import galaxian.util.updater.StartUpdater;
import org.newdawn.slick.*;
/**
 * Main class responsible for launching the game and aggregating all "big" classes
 */
public class Main extends BasicGame {
	//Model member variable to store the game's data
    public static Model model;
    
    public Main(String gameName) {
    	//setting the name of the main and linking model to this object
        super(gameName);
        model = new Model(this);
    }
    /**
     * Function responsible for initialising the game, 
     * in this case, it creates and adds a new background object to the model
     */
    @Override
    public void init(GameContainer gc) {

        model.setBackground(new Background(70));
    }
    /**
     * Function responsible for calling the proper methods of other objects
     * to UPDATE what needs to be drawn on screen, specifically, the Updater classes
     */
    @Override
    public void update(GameContainer gc, int i) throws SlickException {
    	//if the game has not yet started
        if(model.isStartPage()){
        	//update intro sequence
            StartUpdater.updateStartPage(gc, System.currentTimeMillis());
        }
        //if the game has started
        if(model.isInGame()) {
        	//update game loop
            model.getGameUpdater().updateGame();
        }
        //if the game is over - the player has lost all lives.
        if(model.isGameOver()){
        	//update death sequence
            DeathUpdater.updateDeathPage(gc);
        }
    }
    /**
     * Function responsible for calling the proper methods of other objects
     * to DRAW what needs to be drawn on screen, specifically, the Updater classes
     */
    @Override
    public void render(GameContainer gc, Graphics g) throws SlickException {
    	//if the game has not yet started
        if(model.isStartPage()){
        	//draw intro sequence
            StartRenderer.renderStartPage(g, System.currentTimeMillis());
        }
        //if the game has started
        if(model.isInGame()) {
        	//draw game loop
            GameRenderer.RenderGame(g);
        }
        //if the game is over - the player has lost all lives.
        if(model.isGameOver()){
        	//draw death sequence
            DeathRenderer.deathRenderer(g);
        }
    }
    /**
     * Function responsible for starting the game
     */
    public static void main(String[] args) {
    	
        try {
        	//Crete AppGameContainer and ScalableGame which take this class' objects as parameters
        	//then set the AppGameContainer's member variables, then call its start function
            AppGameContainer app;
            ScalableGame g = new ScalableGame(new Main("Galaxian"), model.getWindowWidth(), model.getWindowHeight());
            app = new AppGameContainer(g);
            app.setDisplayMode(480, 640, false);
            app.setTargetFrameRate(60);
            app.setVSync(true);
            app.getAlwaysRender();
            app.start();

        }
        //Catch in case something goes wrong with the initialisation of the game.
        catch (SlickException ex) {
            Logger.getLogger(Main.class.getName()).log(Level.SEVERE, null, ex);
        }
    }
}