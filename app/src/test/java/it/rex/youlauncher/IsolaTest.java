package it.rex.youlauncher;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class IsolaTest {
    private static IsolaItem item(int kind, long until) {
        IsolaItem i = new IsolaItem(kind, "k" + kind);
        i.until = until;
        return i;
    }

    @Test
    public void newsGoesFirstThenImportance() {
        List<IsolaItem> l = IsolaItem.sort(Arrays.asList(item(IsolaItem.MEDIA, 0), item(IsolaItem.CALL, 0), item(IsolaItem.CHARGE, 200)), 100);
        assertEquals(IsolaItem.CHARGE, l.get(0).kind);
        assertEquals(IsolaItem.CALL, l.get(1).kind);
        assertEquals(IsolaItem.MEDIA, l.get(2).kind);
    }

    @Test
    public void chiChiamaPassaDavantiAgliAvvisi() {
        IsolaItem call = item(IsolaItem.CALL, 0);
        call.ringing = true;
        assertEquals(call, IsolaItem.sort(Arrays.asList(item(IsolaItem.NOTE, 200), call), 100).get(0));
        call.ringing = false; // già in corso: un messaggio appena arrivato si vede
        assertEquals(IsolaItem.NOTE, IsolaItem.sort(Arrays.asList(call, item(IsolaItem.NOTE, 200)), 100).get(0).kind);
    }

    @Test
    public void traDueAvvisiVienePrimaLUltimo() {
        IsolaItem old = item(IsolaItem.NOTE, 900), last = item(IsolaItem.NOTE, 200), plug = item(IsolaItem.CHARGE, 200);
        old.born = 1;
        last.born = 2;
        plug.born = 3;
        assertEquals(Arrays.asList(plug, last, old), IsolaItem.sort(Arrays.asList(old, plug, last), 100));
    }

    @Test
    public void momentaryThingsExpire() {
        assertEquals(1, IsolaItem.sort(Arrays.asList(item(IsolaItem.NOTE, 50), item(IsolaItem.TIMER, 50)), 100).size());
    }

    @Test
    public void clockAndBriefText() {
        assertEquals("4:05", IsolaItem.clock(245000));
        assertEquals("1:00:09", IsolaItem.clock(3609000));
        assertEquals("0:00", IsolaItem.clock(-5));
        assertEquals("200 m", IsolaItem.brief("200 m · Via Roma"));
        assertEquals("", IsolaItem.brief("Continua dritto sempre"));
    }

    @Test
    public void countdownAndStopwatch() {
        IsolaItem i = item(IsolaItem.TIMER, 0);
        i.when = 60000;
        i.down = true;
        assertEquals("0:50", i.trail(10000));
        i.down = false;
        assertEquals("0:10", i.trail(70000));
        assertEquals(IsolaItem.IDS.length, IsolaItem.HOME + 1);
    }

    @Test
    public void findsCodesOnlyWhereTheyAreCodes() {
        assertEquals("482913", IsolaItem.code("Il tuo codice di verifica è 482913. Non condividerlo."));
        assertEquals("123456", IsolaItem.code("Your code: 123 456"));
        assertEquals("482913", IsolaItem.code("G-482913 is your verification code"));
        assertEquals("", IsolaItem.code("Ci vediamo alle 1830"));
        assertEquals("", IsolaItem.code("Codice sconto del 2026"));
        assertEquals("", IsolaItem.code("Codice ordine, totale 1250,00 €"));
        assertEquals("", IsolaItem.code(null));
    }

    @Test
    public void readsMinutesOnlyFromDeliveries() {
        assertEquals("12 min", IsolaItem.eta("Il rider arriva tra 12 minuti"));
        assertEquals("4 min", IsolaItem.eta("Your driver is 4 mins away"));
        assertEquals("", IsolaItem.eta("Registrazione in corso da 12 minuti"));
    }

    @Test
    public void vividIgnoresGreys() {
        assertEquals(0, IsolaItem.vivid(new int[]{0xFF000000, 0xFF888888, 0xFFFFFFFF}));
        assertEquals(0xFF1A73E8, IsolaItem.vivid(new int[]{0xFF1A73E8}));
    }

    @Test
    public void currentInMicroOrMilliAmps() {
        assertEquals(1.5f, IsolaPhone.amps(1500000), 0.001f);
        assertEquals(1.5f, IsolaPhone.amps(-1500), 0.001f);
        assertEquals(0f, IsolaPhone.amps(Integer.MIN_VALUE), 0f);
    }

    @Test
    public void chargerFlappingIsNotNews() {
        assertEquals(false, IsolaItem.samePlug(-1, 100)); // mai staccato da quando si guarda
        assertEquals(true, IsolaItem.samePlug(4000, 80));
        assertEquals(true, IsolaItem.samePlug(10 * 60000, 100));
        assertEquals(false, IsolaItem.samePlug(60000, 60));
        assertEquals(false, IsolaItem.samePlug(3 * 3600000L, 99));
    }

    @Test
    public void clockAppsTimes() {
        long[] run = IsolaItem.zero(500000, -1, true, 1000000, 200000);
        assertEquals(1300000, run[0]);
        assertEquals(1, run[2]);
        long[] stop = IsolaItem.zero(-1, 65000, true, 1000000, 200000);
        assertEquals(0, stop[0]);
        assertEquals("1:05", IsolaItem.clock(stop[1]));
        assertEquals(null, IsolaItem.zero(-1, -1, true, 1, 1));
        assertEquals(true, IsolaItem.clockApp("com.google.android.deskclock"));
        assertEquals(false, IsolaItem.clockApp("com.spotify.music"));
    }

    @Test
    public void tastiDalPiuCortoAlPiuLungo() {
        org.junit.Assert.assertArrayEquals(new int[]{1, 2, 0}, IsolaView.order(new float[]{130, 70, 71}));
        org.junit.Assert.assertArrayEquals(new int[]{0, 1}, IsolaView.order(new float[]{70, 70}));
        org.junit.Assert.assertArrayEquals(new int[0], IsolaView.order(new float[0]));
    }

    @Test
    public void testoLungoSiSpezzaAMeta() {
        org.junit.Assert.assertEquals(10, IsolaView.half("Segna come già letto"));
        org.junit.Assert.assertEquals(-1, IsolaView.half("Rispondi"));
        org.junit.Assert.assertEquals(5, IsolaView.half("Copia codice"));
    }

    @Test
    public void nellaBarraResistonoGliElementiAiBordi() {
        float[] w = {40, 0, 50, 30};
        org.junit.Assert.assertEquals(java.util.Arrays.asList(0, 2, 3), IsolaBar.fit(w, 10, 140, false));
        org.junit.Assert.assertEquals(java.util.Arrays.asList(0, 2), IsolaBar.fit(w, 10, 120, false));
        org.junit.Assert.assertEquals(java.util.Arrays.asList(2, 3), IsolaBar.fit(w, 10, 100, true));
        org.junit.Assert.assertTrue(IsolaBar.fit(w, 10, 20, true).isEmpty());
    }

    @Test
    public void taccheDelWifi() {
        org.junit.Assert.assertEquals(4, IsolaBar.bars(-40));
        org.junit.Assert.assertEquals(2, IsolaBar.bars(-70));
        org.junit.Assert.assertEquals(0, IsolaBar.bars(-95));
    }

    @Test
    public void lePagineNuoveSiAggiungonoAQuelleScelte() {
        assertEquals("today,inbox,weather,tools,tasks", IsolaActs.merge("tools,tasks"));
        assertEquals("inbox,weather,tools,today", IsolaActs.merge("tools,today"));
    }

    @Test
    public void ogniElementoDellaBarraHaIlSuoTocco() {
        for (String x : IsolaBar.ALL) org.junit.Assert.assertNotEquals(x, "isoBRest", IsolaBar.key(x));
        assertEquals("isoBRest", IsolaBar.key(""));
        assertEquals("weather", IsolaBar.def(IsolaBar.key("weather")));
        assertEquals("inbox", IsolaBar.def(IsolaBar.key("notes")));
        assertEquals("today", IsolaBar.def(IsolaBar.key("time")));
    }

    @Test
    public void ritaglioDelleIconeConTroppoVuoto() {
        int[] px = new int[16];
        org.junit.Assert.assertNull(IsolaBar.bounds(px, 4));
        px[5] = px[10] = 0xFF000000;
        px[0] = 0x10FFFFFF; // quasi invisibile: non conta
        org.junit.Assert.assertArrayEquals(new int[]{1, 1, 2, 2}, IsolaBar.bounds(px, 4));
    }
}
