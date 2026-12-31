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

    /** Giovedì 31 dicembre 2026, 21:00. */
    private static final long NOW = at(2026, 11, 31, 21, 0);

    private static long at(int y, int m, int d, int h, int min) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.clear();
        c.set(y, m, d, h, min);
        return c.getTimeInMillis();
    }

    private static void reads(String raw, String text, long when) {
        TaskDate d = TaskDate.read(raw, NOW);
        assertEquals(raw, text, d.text);
        assertEquals(raw, when, d.when);
    }

    @Test
    public void leDateSiCapiscono() {
        reads("Chiamare Anna domani alle 18", "Chiamare Anna", at(2027, 0, 1, 18, 0));
        reads("Pane domani", "Pane", at(2027, 0, 1, 9, 0));
        reads("Cena domani sera", "Cena", at(2027, 0, 1, 20, 0));
        reads("Cena domani sera alle 8", "Cena", at(2027, 0, 1, 20, 0));
        reads("Bollette entro venerdì", "Bollette", at(2027, 0, 1, 9, 0));
        reads("Palestra giovedi alle 7:30", "Palestra", at(2027, 0, 7, 7, 30));
        reads("Treno alle 6", "Treno", at(2027, 0, 1, 6, 0));
        reads("Film alle 22.15", "Film", at(2026, 11, 31, 22, 15));
        reads("Pizza tra 20 minuti", "Pizza", NOW + 20 * 60000L);
        reads("Forno tra un'ora", "Forno", NOW + 3600000L);
        reads("Dentista 15/1 alle 10", "Dentista", at(2027, 0, 15, 10, 0));
        reads("Buy milk tomorrow at 6 pm", "Buy milk", at(2027, 0, 1, 18, 0));
        reads("Call Tom on Monday", "Call Tom", at(2027, 0, 4, 9, 0));
        reads("Spumante stasera alle 23:30", "Spumante", at(2026, 11, 31, 23, 30));
        reads("Auguri dopodomani mattina", "Auguri", at(2027, 0, 2, 9, 0));
    }

    @Test
    public void ilRestoRestaCome() {
        for (String x : new String[]{"Compleanno di Domenica", "Comprare 3 uova", "domani", "Leggere capitolo 7", "Montare la parte 31/2", "Giornale di oggi", "Regalo per Anna", "Pagina 25:99", "Film tra amici"}) reads(x, x, 0);
    }

    @Test
    public void leScadenzeVengonoPrima() {
        for (String x : new String[]{"a", "b dopodomani", "c domani", "d"}) Tasks.add(prefs, x);
        assertArrayEquals(new int[]{2, 1, 0, 3}, Tasks.order(Tasks.all(prefs)));
        Tasks.due(prefs, 2, "c", 0);
        assertArrayEquals(new int[]{1, 0, 2, 3}, Tasks.order(Tasks.all(prefs)));
    }
}
