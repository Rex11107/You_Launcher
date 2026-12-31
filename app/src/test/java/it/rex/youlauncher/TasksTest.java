package it.rex.youlauncher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.junit.Test;

import java.lang.reflect.Proxy;

public class TasksTest {
    private String kept = "[]";

    /** Preferenze finte con una sola voce. */
    private final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{SharedPreferences.class}, (p, m, a) ->
            m.getName().equals("getString") ? kept : Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{SharedPreferences.Editor.class}, (e, n, b) -> {
                if (n.getName().equals("putString")) kept = (String) b[1];
                return n.getName().equals("putString") ? e : null;
            }));

    private String seen() {
        JSONArray a = Tasks.all(prefs);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length(); i++) s.append(Tasks.text(a, i)).append(Tasks.done(a, i) ? "* " : " ");
        return s.toString().trim();
    }

    @Test
    public void siEliminaESiRimette() {
        for (String x : new String[]{"a", "b", "c", "d"}) Tasks.add(prefs, x);
        Tasks.check(prefs, 1, "b");
        Tasks.check(prefs, 3, "d");
        assertArrayEquals(new int[]{0, 2, 1, 3}, Tasks.order(Tasks.all(prefs)));
        Tasks.clearDone(prefs);
        assertEquals("a c", seen());
        Tasks.add(prefs, "e"); // aggiunta prima di annullare: non si perde
        Tasks.undo(prefs);
        assertEquals("a b* c d* e", seen());
        Tasks.remove(prefs, 0, "a");
        assertEquals("b* c d* e", seen());
        Tasks.undo(prefs);
        assertEquals("a b* c d* e", seen());
        assertFalse(Tasks.canUndo());
    }

    @Test
    public void seLElencoECambiatoNonSiToccaUnaltraVoce() {
        for (String x : new String[]{"a", "b", "c"}) Tasks.add(prefs, x);
        Tasks.remove(prefs, 0, "a");
        Tasks.remove(prefs, 1, "b"); // chi guardava l'elenco vecchio vedeva b al secondo posto
        assertEquals("c", seen());
        Tasks.remove(prefs, 0, "sparita");
        assertEquals("c", seen());
    }
}
