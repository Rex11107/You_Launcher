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
        assertEquals(IsolaItem.IDS.length, IsolaItem.RINGER + 1);
    }
}
