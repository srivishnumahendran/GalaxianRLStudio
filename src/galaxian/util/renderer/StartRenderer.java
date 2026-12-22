package galaxian.util.renderer;

import org.newdawn.slick.Graphics;
import org.newdawn.slick.Image;
import org.newdawn.slick.SlickException;
/**
 * Class responsible for rendering the introduction text and score table
 */
public class StartRenderer extends Renderer{

    private static long startTime = 0;

    public StartRenderer(){}
    /**
     * Function responsible for rendering the intro
     */
    public static void renderStartPage(Graphics g, long time) throws SlickException {

        if(startTime == 0) {
            startTime = time;
        }
        //Inherited methods from abstract class
        renderBackGround(g);

        renderGameInfo();
        /*
         * All of the code below follows roughly the same format
         * If a certain time has elapsed, render an image.
         */
        if(System.currentTimeMillis() - startTime < 17000) {
            if (System.currentTimeMillis() - startTime < 2000) {
                Image death = new Image("images/Restart.png");
                death.drawCentered(400, 550);
            }

            if (System.currentTimeMillis() - startTime > 2000) {
                Image title0 = new Image("images/GalaxianArcTitle0.png");
                title0.drawCentered(400, 200);
            }

            if (System.currentTimeMillis() - startTime > 3000) {
                Image title1 = new Image("images/GalaxianArcTitle1.png");
                title1.drawCentered(400, 250);
            }

            if (System.currentTimeMillis() - startTime > 4000) {
                Image title2 = new Image("images/GalaxianArcTitle2.png");
                title2.drawCentered(400, 450);
            }

            if (System.currentTimeMillis() - startTime > 5000) {
                Image title3 = new Image("images/GalaxianArcTitle3.png");
                title3.drawCentered(400, 500);
            }

            if (System.currentTimeMillis() - startTime > 6000) {
                if (System.currentTimeMillis() - startTime < 8000) {
                    Image title4 = new Image("images/GalaxianArcTitle4.png");
                    title4.drawCentered(1050 - (650f / 2000) * (System.currentTimeMillis() - startTime - 6000), 550);
                } else {
                    Image title4 = new Image("images/GalaxianArcTitle4.png");
                    title4.drawCentered(400, 550);
                    if (((System.currentTimeMillis() - startTime) / 500) % 2 == 1) {
                        Image cover = new Image("images/GalaxianArcTitle9.png");
                        cover.drawCentered(500, 550);
                    }
                    if (((System.currentTimeMillis() - startTime) / 500) % 8 == 2) {
                        Image cover = new Image("images/GalaxianArcTitle10.png");
                        cover.drawCentered(500, 550);
                    }
                    if (((System.currentTimeMillis() - startTime) / 500) % 8 == 4) {
                        Image cover = new Image("images/GalaxianArcTitle11.png");
                        cover.drawCentered(500, 550);
                    }
                    if (((System.currentTimeMillis() - startTime) / 500) % 8 == 6) {
                        Image cover = new Image("images/GalaxianArcTitle12.png");
                        cover.drawCentered(500, 550);
                    }
                }
            }

            if (System.currentTimeMillis() - startTime > 8000) {
                if (System.currentTimeMillis() - startTime < 10000) {
                    Image title5 = new Image("images/GalaxianArcTitle5.png");
                    title5.drawCentered(1050 - (650f / 2000) * (System.currentTimeMillis() - startTime - 8000), 600);
                } else {
                    Image title5 = new Image("images/GalaxianArcTitle5.png");
                    title5.drawCentered(400, 600);
                    if (((System.currentTimeMillis() - startTime) / 500) % 2 == 1) {
                        Image cover = new Image("images/GalaxianArcTitle9.png");
                        cover.drawCentered(500, 600);
                    }
                }
            }

            if (System.currentTimeMillis() - startTime > 10000) {
                if (System.currentTimeMillis() - startTime < 12000) {
                    Image title6 = new Image("images/GalaxianArcTitle6.png");
                    title6.drawCentered(1050 - (650f / 2000) * (System.currentTimeMillis() - startTime - 10000), 650);
                } else {
                    Image title6 = new Image("images/GalaxianArcTitle6.png");
                    title6.drawCentered(400, 650);
                    if (((System.currentTimeMillis() - startTime) / 500) % 2 == 1) {
                        Image cover = new Image("images/GalaxianArcTitle9.png");
                        cover.drawCentered(500, 650);
                    }
                }
            }

            if (System.currentTimeMillis() - startTime > 12000) {
                if (System.currentTimeMillis() - startTime < 14000) {
                    Image title7 = new Image("images/GalaxianArcTitle7.png");
                    title7.drawCentered(1050 - (650f / 2000) * (System.currentTimeMillis() - startTime - 12000), 700);
                } else {
                    Image title7 = new Image("images/GalaxianArcTitle7.png");
                    title7.drawCentered(400, 700);
                    if (((System.currentTimeMillis() - startTime) / 500) % 2 == 1) {
                        Image cover = new Image("images/GalaxianArcTitle9.png");
                        cover.drawCentered(500, 700);
                    }
                }
            }

            if (System.currentTimeMillis() - startTime > 14000) {
                Image title8 = new Image("images/GalaxianArcTitle8.png");
                title8.drawCentered(400, 900);
            }
        }

        if(System.currentTimeMillis() - startTime > 17000){
            Image title9 = new Image("images/GalaxianArcTitle13.png");
            title9.drawCentered(400,500);
        }
    }
}
