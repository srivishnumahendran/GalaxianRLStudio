package galaxian.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.newdawn.slick.geom.Polygon;
import org.newdawn.slick.geom.Rectangle;
import org.newdawn.slick.geom.Shape;

/**
 * The simulation uses vendored copies of Slick's geometry classes. This test loads the original
 * bundled slick.jar in an isolated class loader and checks that both give the same intersection
 * results for the shapes and movements the game uses (rectangle hit boxes and the ship polygon).
 */
class SlickGeometryParityTest {

    @Test
    void vendoredGeometryMatchesBundledSlickJar() throws Exception {
        Path jar = SimTestSupport.repoRoot().resolve("slick2D/lib/slick.jar");
        Assumptions.assumeTrue(Files.exists(jar), "bundled slick.jar not present");
        try (URLClassLoader cl = new URLClassLoader(new URL[] {jar.toUri().toURL()}, null)) {
            Class<?> rectC = cl.loadClass("org.newdawn.slick.geom.Rectangle");
            Class<?> polyC = cl.loadClass("org.newdawn.slick.geom.Polygon");
            Class<?> shapeC = cl.loadClass("org.newdawn.slick.geom.Shape");
            Constructor<?> newRect = rectC.getConstructor(float.class, float.class, float.class, float.class);
            Constructor<?> newPoly = polyC.getConstructor(float[].class);
            Method intersects = shapeC.getMethod("intersects", shapeC);
            Method setLocation = shapeC.getMethod("setLocation", float.class, float.class);
            Method setCenterX = shapeC.getMethod("setCenterX", float.class);
            Method setCenterY = shapeC.getMethod("setCenterY", float.class);

            Random r = new Random(1234);
            int hits = 0;
            for (int trial = 0; trial < 20000; trial++) {
                // ship polygon built as in Player, then re-centred like Player.update
                int sx = 50 + r.nextInt(700);
                float[] pts = {400, 932, 385, 970, 385, 990, 413, 990, 413, 970};
                Polygon ours = new Polygon(pts.clone());
                Object theirs = newPoly.newInstance((Object) pts.clone());
                ours.setCenterX(sx);
                setCenterX.invoke(theirs, (float) sx);

                // enemy (32x30) or enemy bullet (2x10) rectangle near the ship, moved like the game does
                boolean bullet = r.nextBoolean();
                float w = bullet ? 2 : 32;
                float h = bullet ? 10 : 30;
                float x = sx - 40 + r.nextFloat() * 80;
                float y = 900 + r.nextFloat() * 120;
                Rectangle rect = new Rectangle(0, 0, w, h);
                Object rectT = newRect.newInstance(0f, 0f, w, h);
                rect.setLocation(x, y);
                setLocation.invoke(rectT, x, y);
                boolean a = rect.intersects(ours);
                boolean b = (Boolean) intersects.invoke(rectT, theirs);
                assertEquals(b, a, "rect-vs-ship mismatch at trial " + trial);
                if (a) hits++;

                // player shot (4x12, re-centred vertically) vs enemy rectangle
                Rectangle shot = new Rectangle(sx - 2, 500, 4, 12);
                Object shotT = newRect.newInstance((float) sx - 2, 500f, 4f, 12f);
                float cy = 300 + r.nextFloat() * 200;
                shot.setCenterY(cy);
                setCenterY.invoke(shotT, cy);
                Rectangle enemy = new Rectangle(0, 0, 32, 30);
                Object enemyT = newRect.newInstance(0f, 0f, 32f, 30f);
                float ex = sx - 40 + r.nextFloat() * 80;
                float ey = 280 + r.nextFloat() * 240;
                enemy.setLocation(ex, ey);
                setLocation.invoke(enemyT, ex, ey);
                assertEquals((Boolean) intersects.invoke(shotT, enemyT), shot.intersects(enemy));
                assertEquals((Boolean) intersects.invoke(enemyT, shotT), enemy.intersects(shot));
            }
            Assumptions.assumeTrue(hits > 100);
            Shape unused = null; // keep import of Shape meaningful for readers
        }
    }
}
