package it.rex.youlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class ShadeTest {
    private static ShadeNote note(String pkg, boolean silent) {
        ShadeNote n = new ShadeNote();
        n.pkg = pkg;
        n.silent = silent;
        return n;
    }

    @Test
    public void groupsKeepOrderAndPutSilentLast() {
        List<List<ShadeNote>> g = ShadeNote.groups(Arrays.asList(note("a", false), note("m", true), note("b", false), note("a", false), note("a", true)));
        assertEquals(4, g.size());
        assertEquals("a", g.get(0).get(0).pkg);
        assertEquals(2, g.get(0).size());
        assertEquals("b", g.get(1).get(0).pkg);
        assertTrue(g.get(2).get(0).silent && g.get(3).get(0).silent);
    }

    @Test
    public void brightnessGoesBackAndForth() {
        assertEquals(1, ShadeTiles.toBright(-1f));
        assertEquals(1, ShadeTiles.toBright(0f));
        assertEquals(255, ShadeTiles.toBright(1f));
        assertEquals(255, ShadeTiles.toBright(2f));
        for (int v = 1; v <= 255; v++) assertEquals(v, ShadeTiles.toBright(ShadeTiles.fromBright(v)));
    }

    @Test
    public void everyDefaultControlExists() {
        for (String s : ShadeTiles.DEFAULT.split(",")) assertEquals(s, ShadeTiles.byId(s).id);
        assertNull(ShadeTiles.byId("boh"));
    }

    @Test
    public void agoIsShort() {
        assertEquals("5 min", ShadeNote.ago(0, 5 * 60000L));
        assertEquals("3 h", ShadeNote.ago(0, 3 * 3600000L + 60000L));
    }
}
