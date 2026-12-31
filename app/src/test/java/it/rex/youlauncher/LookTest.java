package it.rex.youlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Colori leggibili con ogni tinta di partenza, temi pronti che lasciano stare icone e cassetto, conti della batteria. */
public class LookTest {
    // colori da scegliere nelle impostazioni e tinte degli sfondi animati
    private static final int[] SEEDS = {0xFFB3261E, 0xFFE8732A, 0xFFC9A227, 0xFF3F8F4F, 0xFF1F8A8A, 0xFF3D63C9, 0xFF6750A4, 0xFFB0407A, 0xFF7A7A85,
            0xFF6A68B4, 0xFFC27A6B, 0xFF6F8F72, 0xFFCF8A62, 0xFF6C909A, 0xFFFFFF00, 0xFF0000FF, 0xFF00FF00};

    private static double contrast(int a, int b) {
        double x = y(a), z = y(b);
        return (Math.max(x, z) + 0.05) / (Math.min(x, z) + 0.05);
    }

    private static double y(int c) {
        double l = Palette.lstar(c);
        return l > 8 ? Math.pow((l + 16) / 116, 3) : l / 903.3;
    }

    @Test
    public void iTestiSiLeggonoConOgniColore() {
        for (int s : SEEDS) {
            Palette p = Palette.from(s);
            String n = Integer.toHexString(s);
            for (int f : new int[]{Palette.A1, Palette.A2, Palette.A3}) {
                assertTrue(n + " chiaro " + f, contrast(p.tone(f, 40), p.tone(f, 100)) >= 4.5);
                assertTrue(n + " scuro " + f, contrast(p.tone(f, 80), p.tone(f, 20)) >= 4.5);
                assertTrue(n + " contenitore chiaro " + f, contrast(p.tone(f, 90), p.tone(f, 10)) >= 7);
                assertTrue(n + " contenitore scuro " + f, contrast(p.tone(f, 30), p.tone(f, 90)) >= 4.5);
            }
        }
    }

    @Test
    public void iToniSonoInOrdineEPrecisi() {
        for (int s : SEEDS) {
            Palette p = Palette.from(s);
            for (int f : new int[]{Palette.A1, Palette.A2, Palette.A3}) for (int t = 10; t <= 95; t += 5)
                assertEquals(Integer.toHexString(s) + " " + t, t, Palette.lstar(p.tone(f, t)), 1.0);
        }
    }

    @Test
    public void ilGrigioRestaGrigio() {
        Palette p = Palette.from(0xFF7A7A85);
        for (int f = 0; f < 5; f++) for (int t : new int[]{10, 30, 40, 80, 90}) {
            int c = p.tone(f, t), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            int gap = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            assertTrue("famiglia " + f + " tono " + t + ": " + gap, gap <= 26);
        }
        int blue = Palette.from(0xFF3D63C9).tone(Palette.A1, 40);
        assertTrue("il blu resta blu", (blue & 255) - (blue >> 16 & 255) > 60);
    }

    @Test
    public void iTemiProntiLascianoIconeECassetto() {
        int kept = 0;
        for (String k : Looks.KEYS) if (Looks.kept(k)) kept++;
        assertTrue(Looks.kept("iconPack") && Looks.kept("drawerStyle") && Looks.kept("drawerNames"));
        assertFalse(Looks.kept("accentC") || Looks.kept("iconShape") || Looks.kept("dockBg"));
        assertTrue(kept > 10);
        for (org.json.JSONObject o : Looks.ready()) {
            assertFalse(o.optString("info").isEmpty());
            java.util.Iterator<String> it = o.optJSONObject("prefs").keys();
            while (it.hasNext()) assertFalse(o.optString("id"), Looks.kept(it.next()));
        }
    }

    @Test
    public void capacitaDellaBatteria() {
        assertEquals(5100, BatteryProbe.capacity(4029000, 79), 1);
        assertEquals("il telefono non lo dice", 0, BatteryProbe.capacity(Integer.MIN_VALUE, 79), 0);
        assertEquals("valore in un'altra unità", 0, BatteryProbe.capacity(4029, 79), 0);
        assertEquals("troppo scarica per un conto preciso", 0, BatteryProbe.capacity(100000, 2), 0);
    }

    @Test
    public void ilFondoBeigeNonDecideIlColore() {
        int[] px = new int[1000];
        java.util.Arrays.fill(px, 0xFFEFE8D8);                       // molto fondo
        java.util.Arrays.fill(px, 0, 90, 0xFFA08D6E);               // foglie marroni
        java.util.Arrays.fill(px, 90, 190, 0xFF3F5E4B);             // foglie verdi
        int[] k = Palette.seeds(px);
        float hue = Palette.hsl(k[0])[0];
        org.junit.Assert.assertTrue("tinta " + hue, hue > 90 && hue < 170);
        org.junit.Assert.assertEquals(2, k.length);                  // il marrone resta tra le scelte
        java.util.Arrays.fill(px, 0xFF808080);
        org.junit.Assert.assertEquals(0, Palette.seeds(px).length);  // grigio: nessun colore inventato
        java.util.Arrays.fill(px, 0xFF9A7B4F);
        org.junit.Assert.assertEquals(1, Palette.seeds(px).length);  // tutto marrone: marrone va bene
    }

    @Test
    public void ilSecondarioMarroneNonVaColVerde() {
        org.junit.Assert.assertTrue(Palette.clash(0xFF36673D, 0xFF75584A));   // il caso visto sul telefono
        org.junit.Assert.assertFalse(Palette.clash(0xFF36673D, 0xFF506352));  // verde spento: va bene
        org.junit.Assert.assertFalse(Palette.clash(0xFF36673D, 0xFF5E5E5E));  // grigio: va bene
    }

    /** La barra "Come i widget" segue il loro colore ma i testi piccoli si leggono sempre. */
    @Test
    public void laBarraSiLeggeConOgniColore() {
        for (int c : new int[]{0xFF486C59, 0xFF628366, 0xFF3E4F40, 0xFF808080, 0xFFC6B8E8, 0xFFEFE8D8, 0xFF101510, 0xFFB03A2E})
            for (int shade = -20; shade <= 20; shade += 10) {
                float l = Palette.lstar(IsolaView.cloth(c, shade));
                org.junit.Assert.assertTrue(Integer.toHexString(c) + " " + l, l < 46 || l > 65);
            }
        float l = Palette.lstar(IsolaView.cloth(0xFF486C59, 0));
        org.junit.Assert.assertEquals(Palette.lstar(0xFF486C59), l, 1.5f); // il verde visto sul telefono resta com'è
    }
}
