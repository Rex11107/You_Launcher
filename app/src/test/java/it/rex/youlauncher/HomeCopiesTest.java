package it.rex.youlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

/** La home non si perde: copie automatiche, disposizioni rovinate, contenuti personali e conti della batteria. */
public class HomeCopiesTest {
    private static final String ONE = "[{\"t\":\"app\",\"d\":\"a/b\",\"p\":0,\"c\":1,\"r\":2,\"w\":1,\"h\":1,\"o\":0}]";
    private File dir;

    @Before
    public void folder() throws Exception {
        dir = new File(Files.createTempDirectory("copie").toFile(), "home");
    }

    private static String copy(String layout) {
        return "{\"prefs\":{\"layout\":{\"t\":\"s\",\"v\":" + org.json.JSONObject.quote(layout) + "}}}";
    }

    @Test
    public void disposizioneLeggibile() {
        assertTrue(Item.readable(ONE));
        assertTrue("una home svuotata è valida", Item.readable("[]"));
        assertFalse(Item.readable(null));
        assertFalse(Item.readable(""));
        assertFalse(Item.readable(ONE.substring(0, ONE.length() - 9)));
        assertFalse(Item.readable("[1,2,3]"));
    }

    @Test
    public void unElementoRovinatoNonFaPerdereGliAltri() {
        List<Item> l = Item.listFromJson("[{\"senza\":\"tipo\"}," + ONE.substring(1));
        assertEquals(1, l.size());
        assertEquals("a/b", l.get(0).data);
        assertEquals(2, l.get(0).row);
    }

    @Test
    public void andataERitorno() {
        assertEquals(Item.listToJson(Item.listFromJson(ONE)), Item.listToJson(Item.listFromJson(Item.listToJson(Item.listFromJson(ONE)))));
    }

    @Test
    public void unaCopiaAlGiornoSoloSeCambia() throws Exception {
        assertTrue(HomeCopies.save(dir, "2026-12-20", ONE, copy(ONE)));
        assertFalse("stesso giorno", HomeCopies.save(dir, "2026-12-20", ONE, copy("[]")));
        assertFalse("niente di nuovo", HomeCopies.save(dir, "2026-12-21", ONE, copy(ONE)));
        assertTrue(HomeCopies.save(dir, "2026-12-22", "[]", copy("[]")));
        assertEquals(2, HomeCopies.list(dir).size());
        assertEquals("2026-12-22", HomeCopies.day(HomeCopies.list(dir).get(0)));
    }

    @Test
    public void unaHomeRovinataNonDiventaUnaCopia() throws Exception {
        assertFalse(HomeCopies.save(dir, "2026-12-20", "[{", copy("[{")));
        assertTrue(HomeCopies.list(dir).isEmpty());
    }

    @Test
    public void restanoLeUltimeSette() throws Exception {
        for (int d = 10; d < 20; d++) assertTrue(HomeCopies.save(dir, "2026-12-" + d, ONE, copy(ONE) + " " + d));
        List<File> l = HomeCopies.list(dir);
        assertEquals(HomeCopies.KEEP, l.size());
        assertEquals("2026-12-19", HomeCopies.day(l.get(0)));
        assertEquals("2026-12-13", HomeCopies.day(l.get(6)));
    }

    @Test
    public void siRiprendeLUltimaBuona() throws Exception {
        assertNull(HomeCopies.lastGood(dir));
        HomeCopies.save(dir, "2026-12-20", ONE, copy(ONE));
        HomeCopies.save(dir, "2026-12-21", ONE, "{ tagliata a met");
        HomeCopies.save(dir, "2026-12-22", ONE, copy("[{"));
        assertEquals("2026-12-20", HomeCopies.day(HomeCopies.lastGood(dir)));
    }

    @Test
    public void nelBackupSoloAspettoNienteContenutiPersonali() throws Exception {
        String l = "[{\"t\":\"note\",\"d\":\"segreto\"},{\"t\":\"stack\",\"d\":\"{\\\"k\\\":[{\\\"t\\\":\\\"note\\\",\\\"d\\\":\\\"segreto\\\"}]}\"},{\"t\":\"clock_dots\",\"d\":\"resta\"}]";
        String c = (String) Backup.cleaned("layout", l);
        assertFalse(c.contains("segreto"));
        assertTrue(c.contains("resta"));
        for (String k : new String[]{"notes", "tasks", "hidden", AppLock.PREF, "limits", "mindful", "focusApps", "city", "mlat", "mlon", "aiProvider"})
            assertFalse(k, Backup.shareKey(k));
    }

    @Test
    public void mediaDellaBatteria() {
        // fluido 300 e 320, risparmio 250 e 250, fermo 200 e 210 (ordine: 0 1 2 2 1 0)
        float[] sum = {300 * 5, 250 * 5, 200 * 5, 210 * 5, 250 * 5, 320 * 5};
        int[] n = {5, 5, 5, 5, 5, 5};
        float[] m = BatteryProbe.means(sum, n);
        assertEquals(310, m[0], 0.1);
        assertEquals(250, m[1], 0.1);
        assertEquals(205, m[2], 0.1);
        assertEquals(20, BatteryProbe.margin(sum, n), 0.1);
        assertNull(BatteryProbe.means(sum, new int[]{5, 5, 0, 5, 5, 5}));
    }

    @Test
    public void ilTestoGrandeRestaNellaScheda() {
        int n = 40;
        int[] card = new int[n * n], small = new int[n * n], full = new int[n * n];
        java.util.Arrays.fill(card, 0xFF000000);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            if (x >= 12 && x < 28 && y >= 12 && y < 28) small[y * n + x] = 0xFFFFFFFF;
            if (x >= 2 && x < 38 && y >= 2 && y < 38) full[y * n + x] = 0xFFFFFFFF;
        }
        assertEquals("c'è posto: tutto l'ingrandimento", 1.3f, WidgetBox.fits(small, card, n, n, 1.3f), 0.001);
        assertTrue("pieno: quasi niente", WidgetBox.fits(full, card, n, n, 1.3f) < 1.08f);
    }
}
