package it.rex.youlauncher;

import android.app.backup.BackupAgent;
import android.app.backup.BackupDataInput;
import android.app.backup.BackupDataOutput;
import android.app.backup.FullBackupDataOutput;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Cosa entra nel backup di Android (quello sull'account Google, se è attivo sul telefono). Le chiavi API non ci entrano mai.
 * Con "Solo l'aspetto" si copia una versione delle impostazioni senza note, attività, app nascoste o bloccate, limiti e città.
 * Il passaggio diretto da un telefono all'altro copia sempre tutto: i dati non passano da Internet.
 */
public class YouBackupAgent extends BackupAgent {
    /** Vero (di partenza) = nel backup entra tutto; falso = solo l'aspetto. */
    static final String PREF = "cloudAll";
    private static final String CLOUD = "dot_cloud";

    @Override
    public void onFullBackup(FullBackupDataOutput data) throws IOException {
        SharedPreferences all = getSharedPreferences("dot", Context.MODE_PRIVATE);
        boolean direct = Build.VERSION.SDK_INT >= 28 && (data.getTransportFlags() & FLAG_DEVICE_TO_DEVICE_TRANSFER) != 0;
        if (direct || all.getBoolean(PREF, true)) {
            super.onFullBackup(data);
            return;
        }
        SharedPreferences.Editor ed = getSharedPreferences(CLOUD, Context.MODE_PRIVATE).edit().clear();
        copy(all.getAll(), ed, true);
        ed.commit();
        File f = new File(new File(getApplicationInfo().dataDir, "shared_prefs"), CLOUD + ".xml");
        fullBackupFile(f, data);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    /** Il backup "solo aspetto" torna in un file a parte: qui diventa quello vero. */
    @Override
    public void onRestoreFinished() {
        SharedPreferences part = getSharedPreferences(CLOUD, Context.MODE_PRIVATE);
        if (part.getAll().isEmpty()) return;
        SharedPreferences all = getSharedPreferences("dot", Context.MODE_PRIVATE);
        if (!all.contains("layout")) {
            SharedPreferences.Editor ed = all.edit();
            copy(part.getAll(), ed, false);
            ed.commit();
        }
        part.edit().clear().commit();
    }

    @SuppressWarnings("unchecked")
    static void copy(Map<String, ?> from, SharedPreferences.Editor to, boolean clean) {
        for (Map.Entry<String, ?> e : from.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (clean) {
                if (!Backup.shareKey(k) && !"lang".equals(k) && !"onboarded".equals(k) && !PREF.equals(k)) continue;
                try {
                    v = Backup.cleaned(k, v);
                } catch (Exception x) {
                    continue;                                     // se non si può ripulire, non esce
                }
            }
            if (v instanceof String) to.putString(k, (String) v);
            else if (v instanceof Boolean) to.putBoolean(k, (Boolean) v);
            else if (v instanceof Integer) to.putInt(k, (Integer) v);
            else if (v instanceof Long) to.putLong(k, (Long) v);
            else if (v instanceof Float) to.putFloat(k, (Float) v);
            else if (v instanceof Set) to.putStringSet(k, (Set<String>) v);
        }
    }

    @Override
    public void onBackup(ParcelFileDescriptor a, BackupDataOutput b, ParcelFileDescriptor c) {
    }

    @Override
    public void onRestore(BackupDataInput a, int v, ParcelFileDescriptor c) {
    }
}
