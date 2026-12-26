package it.rex.youlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Molle e pagine: stessa corsa a ogni frequenza dello schermo, velocità del dito conservata, pagina giusta. */
public class MotionTest {
    private static float[] run(float x, float v, float k, float z, float hz, float time) {
        float[] s = {x, v};
        for (int i = 0; i < Math.round(time * hz); i++) s = Spring.advance(s[0], s[1], k, z, 1 / hz);
        return s;
    }

    @Test
    public void stessaCorsaA60eA120() {
        for (float z : new float[]{0.55f, 0.92f, 1f}) for (float t : new float[]{0.05f, 0.1f, 0.3f}) {
            float a = run(-800, 3000, 320, z, 60, t)[0], b = run(-800, 3000, 320, z, 120, t)[0];
            assertEquals("z " + z + " t " + t, a, b, 1f);
        }
    }

    @Test
    public void partePropriaDallaVelocitaDelDito() {
        // il primo fotogramma si muove quanto il dito, non parte da fermo
        float[] s = Spring.advance(-800, 3000, 320, 0.92f, 1 / 120f);
        assertTrue("spostamento " + (s[0] + 800), s[0] + 800 > 24 && s[0] + 800 < 34);
    }

    @Test
    public void siFermaSenzaSfarfallare() {
        assertTrue(Math.abs(run(-1080, 0, 320, 0.92f, 120, 0.6f)[0]) < 1f);
        float over = 0;
        float[] s = {-1080, 0};
        for (int i = 0; i < 120; i++) over = Math.max(over, (s = Spring.advance(s[0], s[1], 320, 0.92f, 1 / 120f))[0]);
        assertTrue("oltre di " + over, over < 1080 * 0.01f);
    }

    @Test
    public void elasticoAlBordo() {
        assertTrue(Spring.rubber(100, 380) < 100);
        assertTrue("sempre più duro", Spring.rubber(200, 380) - Spring.rubber(100, 380) > Spring.rubber(900, 380) - Spring.rubber(800, 380));
        assertTrue(Spring.rubber(1e6f, 380) <= 380);
        assertEquals(-140, Spring.unrubber(Spring.rubber(-140, 380), 380), 0.1);
    }

    @Test
    public void paginaDiArrivo() {
        float f = 400;
        assertEquals("lento: la più vicina", 1, Pager.landing(0.6f, 0, f, -1));
        assertEquals("lento indietro", 0, Pager.landing(0.4f, 100, f, -1));
        assertEquals("colpo in avanti", 1, Pager.landing(0.1f, -2000, f, -1));
        assertEquals("colpo indietro", 0, Pager.landing(0.9f, 2000, f, -1));
        assertEquals("tirata indietro e poi avanti: resta la sua", 1, Pager.landing(0.6f, -2000, f, -1));
        assertEquals("due colpi veloci si sommano", 2, Pager.landing(0.7f, -2000, f, 1));
        assertEquals("due colpi veloci indietro", 0, Pager.landing(1.3f, 2000, f, 1));
        assertEquals("ripensamento a metà", 1, Pager.landing(1.4f, 2000, f, 2));
    }
}
