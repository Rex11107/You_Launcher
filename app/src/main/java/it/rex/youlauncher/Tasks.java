package it.rex.youlauncher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Le attività da fare: un elenco solo, visto dalla pagina a sinistra e dal pannello dell'isola. Ogni modifica dice posizione e
 * testo: se nel frattempo l'altra parte ha cambiato l'elenco, si tocca comunque la voce giusta o nessuna.
 */
final class Tasks {
    private static final String KEY = "tasks";
    /** Le ultime eliminate, con il posto che avevano: si possono rimettere. */
    private static final List<Object[]> GONE = new ArrayList<>();

    private Tasks() {}

    static JSONArray all(SharedPreferences p) {
        try {
            return new JSONArray(p.getString(KEY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void save(SharedPreferences p, JSONArray a) {
        p.edit().putString(KEY, a.toString()).apply();
        Reminders.update();
    }

    static String text(JSONArray a, int i) {
        JSONObject o = a.optJSONObject(i);
        return o == null ? "" : o.optString("t");
    }

    static boolean done(JSONArray a, int i) {
        JSONObject o = a.optJSONObject(i);
        return o != null && o.optBoolean("d");
    }

    /** La scadenza, 0 se non c'è. */
    static long when(JSONArray a, int i) {
        JSONObject o = a.optJSONObject(i);
        return o == null ? 0 : o.optLong("w");
    }

    /** Vero se l'avviso di questa scadenza c'è già stato. */
    static boolean told(JSONArray a, int i) {
        JSONObject o = a.optJSONObject(i);
        return o != null && o.optBoolean("n");
    }

    static void tell(SharedPreferences p, int i, String text) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        put(a.optJSONObject(k), "n", true);
        save(p, a);
    }

    /** Mette o cambia la scadenza; 0 la toglie. */
    static void due(SharedPreferences p, int i, String text, long when) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        date(a.optJSONObject(k), when);
        Reminders.hide(text);
        save(p, a);
    }

    private static void date(JSONObject o, long when) {
        o.remove("n");
        if (when == 0) o.remove("w");
        else put(o, "w", when);
    }

    static int count(JSONArray a, boolean done) {
        int n = 0;
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null && done(a, i) == done) n++;
        return n;
    }

    /** L'ordine in cui si vedono: prima quelle da fare, con le scadenze davanti dalla più vicina, in fondo quelle fatte. */
    static int[] order(JSONArray a) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) l.add(i);
        l.sort((x, y) -> done(a, x) != done(a, y) ? (done(a, x) ? 1 : -1) : done(a, x) ? 0 : Long.compare(rank(a, x), rank(a, y)));
        int[] o = new int[l.size()];
        for (int i = 0; i < o.length; i++) o[i] = l.get(i);
        return o;
    }

    private static long rank(JSONArray a, int i) {
        long w = when(a, i);
        return w == 0 ? Long.MAX_VALUE : w;
    }

    /** Dov'è adesso la voce vista in quella posizione; -1 se non c'è più. */
    static int find(JSONArray a, int i, String text) {
        if (a.optJSONObject(i) != null && text(a, i).equals(text)) return i;
        for (int k = 0; k < a.length(); k++) if (a.optJSONObject(k) != null && text(a, k).equals(text)) return k;
        return -1;
    }

    static void add(SharedPreferences p, String text) {
        JSONArray a = all(p);
        TaskDate d = TaskDate.read(text, System.currentTimeMillis());
        JSONObject o = entry(d.text);
        date(o, d.when);
        a.put(o);
        save(p, a);
    }

    private static JSONObject entry(String text) {
        JSONObject o = new JSONObject();
        put(o, "t", text);
        put(o, "d", false);
        return o;
    }

    private static void put(JSONObject o, String k, Object v) {
        try {
            o.put(k, v);
        } catch (org.json.JSONException ignored) { // solo per numeri non validi
        }
    }

    static void check(SharedPreferences p, int i, String text) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        put(a.optJSONObject(k), "d", !done(a, k));
        Reminders.hide(text);
        save(p, a);
    }

    static void rename(SharedPreferences p, int i, String text, String now) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        TaskDate d = TaskDate.read(now, System.currentTimeMillis());
        put(a.optJSONObject(k), "t", d.text);
        if (d.when > 0) date(a.optJSONObject(k), d.when);
        Reminders.hide(text);
        save(p, a);
    }

    static void remove(SharedPreferences p, int i, String text) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        GONE.clear();
        GONE.add(new Object[]{k, a.optJSONObject(k)});
        a.remove(k);
        Reminders.hide(text);
        save(p, a);
    }

    static void clearDone(SharedPreferences p) {
        JSONArray a = all(p), keep = new JSONArray();
        GONE.clear();
        for (int i = 0; i < a.length(); i++) {
            if (a.optJSONObject(i) == null) continue;
            if (done(a, i)) GONE.add(new Object[]{i, a.optJSONObject(i)});
            else keep.put(a.optJSONObject(i));
        }
        save(p, keep);
    }

    static boolean canUndo() {
        return !GONE.isEmpty();
    }

    static void forget() {
        GONE.clear();
    }

    /** Rimette le ultime eliminate dov'erano. */
    static void undo(SharedPreferences p) {
        List<Object> l = new ArrayList<>();
        JSONArray a = all(p), b = new JSONArray();
        for (int i = 0; i < a.length(); i++) l.add(a.opt(i));
        for (Object[] g : GONE) l.add(Math.min((Integer) g[0], l.size()), g[1]);
        for (Object o : l) b.put(o);
        GONE.clear();
        save(p, b);
    }
}
