package galaxian.accessory;

import galaxian.main.Main;

import java.util.Random;
/**
 * This class is responsible for drawing the background of moving stars
 */
public class Background {
	/*arrays with the length equal to the number of stars to store x,y, coordinates and their "stage"
	The stage is the size of the star, starts from a random number and increases until 5, then is reset.
	lastUpdate stores the last time the star was changed, if it is greater than a given time, change star.
	*/
    private int[] posX;
    private int[] posY;
    private int[] stage;
    private long[] lastUpdate;
    //number of stars set by constructor
    private int numberOfStars;
    //vertical speed set in constructor
    private float speedY;
    
    public Background(int numberOfStars) {
    	//setting member variables
        this.numberOfStars = numberOfStars;

        this.speedY = 2;

        posX = new int[numberOfStars];
        posY = new int[numberOfStars];
        lastUpdate = new long[numberOfStars];
        stage = new int[numberOfStars];
        //random object used to randomise location and size of stars
        Random rd = new Random();
        //place all stars at random location w/ random size.
        for(int i = 0; i < numberOfStars; i ++){
            posX[i] = rd.nextInt(Main.model.getWindowWidth());
            posY[i] = rd.nextInt(Main.model.getWindowHeight());
            lastUpdate[i] = System.currentTimeMillis();
            stage[i] = rd.nextInt(7);
        }
    }
   /**
    * Function responsible for updating the location of stars
    */
    public void update(){

        for(int i = 0; i < numberOfStars; i ++){

            posY[i] += speedY;
            if(posY[i] > Main.model.getWindowHeight()){
                posY[i] = 0;
            }
        }
    }
    /**
     * Function responsible for changing star size
     */
    public int getStage(int index){
    	// if enough time has passed, do
        if(System.currentTimeMillis() - lastUpdate[index] > 100){

            if(stage[index] == 6){
                stage[index] = 0;
            }
            else {
                stage[index]++;
            }

            lastUpdate[index] = System.currentTimeMillis();
        }

        return stage[index];
    }
    //getter functions
    public int getX(int index){
        return posX[index];
    }

    public int getY(int index){
        return posY[index];
    }

    public int getNumberOfStars() {
        return this.numberOfStars;
    }
}
