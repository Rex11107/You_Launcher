package it.rex.youlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Copie automatiche della home: una al giorno, le ultime sette, solo su questo telefono (cartella esclusa da ogni backup).
 * Contengono aspetto e disposizione; note, attività e app nascoste non ci sono, quindi tornare indietro non le tocca.
 * Se la home salvata è illeggibile, all'avvio si riprende da sola l'ultima copia buona.
 */
final class HomeCopies {
    static final int KEEP = 7;
    /** Quello che serve per rimettere in piedi la disposizione. */
    private static final String[] LAYOUT_KEYS = {"layout", "pages", "cols", "rows", "gridBase"};

    private HomeCopies() {
    }

    private static File dir(Context c) {
        return new File(c.getNoBackupFilesDir(), "home");
    }

    /** Le copie, dalla più recente. */
    static List<File> list(Context c) {
        return list(dir(c));
    }

    static List<File> list(File dir) {
        List<File> out = new ArrayList<>();
        File[] all = dir.listFiles();
        if (all != null) for (File f : all) if (f.getName().matches("\\d{4}-\\d{2}-\\d{2}\\.json")) out.add(f);
        Collections.sort(out, (a, b) -> b.getName().compareTo(a.getName()));
        return out;
    }

    /** Copia di oggi, se manca e se qualcosa è cambiato dall'ultima. */
    static void daily(Context c, SharedPreferences prefs) {
        try {
            if (!prefs.contains("dockInit")) return;              // primissimo avvio: la home non è ancora pronta
            String today = String.format(Locale.US, "%tF", System.currentTimeMillis());
            // si passa di qui a ogni ritorno sulla home: se la copia di oggi c'è già non si prepara niente
            if (new File(dir(c), today + ".json").exists()) return;
            save(dir(c), today, prefs.getString("layout", null), Backup.homeCopy(prefs).toString());
        } catch (Exception ignored) {
        }
    }

    /** Vero se ha scritto una copia nuova. */
    static boolean save(File dir, String day, String layout, String copy) throws Exception {
        if (!Item.readable(layout)) return false;                 // mai al posto di una copia buona
        List<File> old = list(dir);
        if (!old.isEmpty() && (old.get(0).getName().equals(day + ".json") || copy.equals(read(old.get(0))))) return false;
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        // si scrive a parte e poi si rinomina: un'interruzione a metà non lascia una copia rotta
        File tmp = new File(dir, "tmp"), f = new File(dir, day + ".json");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(copy.getBytes(StandardCharsets.UTF_8));
        }
        if (!tmp.renameTo(f)) return false;
        old = list(dir);
        for (int i = KEEP; i < old.size(); i++) {
            //noinspection ResultOfMethodCallIgnored
            old.get(i).delete();
        }
        return true;
    }

    static String read(File f) throws Exception {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
        }
        return new String(b, StandardCharsets.UTF_8);
    }

    /** L'ultima copia con una disposizione leggibile, o null. */
    static File lastGood(File dir) {
        for (File f : list(dir)) {
            try {
                JSONObject o = new JSONObject(read(f)).getJSONObject("prefs").getJSONObject("layout");
                if (Item.readable(o.getString("v"))) return f;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /**
     * Da chiamare all'avvio, prima di leggere la home. Restituisce null se è tutto a posto, il giorno della copia ripresa,
     * o "" se non c'era nessuna copia (la home riparte da quella di base). Il testo rovinato si conserva per le verifiche.
     */
    static String rescue(Context c, SharedPreferences prefs) {
        String now;
        try {
            if (!prefs.contains("layout")) return null;
            now = prefs.getString("layout", "");
        } catch (ClassCastException e) {
            now = "";
        }
        if (Item.readable(now)) return null;
        SharedPreferences.Editor ed = prefs.edit().putString("layoutBad", now).remove("layout");
        File f = lastGood(dir(c));
        String day = "";
        if (f != null) try {
            JSONObject all = new JSONObject(read(f)).getJSONObject("prefs");
            for (String k : LAYOUT_KEYS) {
                JSONObject o = all.optJSONObject(k);
                if (o == null) ed.remove(k);
                else if ("i".equals(o.getString("t"))) ed.putInt(k, o.getInt("v"));
                else ed.putString(k, o.getString("v"));
            }
            day = day(f);
        } catch (Exception ignored) {
        }
        ed.commit();
        return day;
    }

    static String day(File f) {
        return f.getName().replace(".json", "");
    }
}
