package it.rex.youlauncher;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Controlli rapidi della tendina. Android lascia cambiare direttamente solo alcune cose (torcia, rotazione, suoneria,
 * Non disturbare); Wi-Fi, Bluetooth, dati e simili si possono solo mostrare: il tasto apre il pannello di sistema.
 */
final class ShadeTiles {
    static final class Tile {
        final String id, name;
        final int icon;
        /** Vero se apre una pagina di Android invece di cambiare subito. */
        final boolean opens;

        Tile(String id, String name, int icon, boolean opens) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.opens = opens;
        }
    }

    static final Tile[] ALL = {
            new Tile("net", "Internet", 0xe63e, true),
            new Tile("bt", "Bluetooth", 0xe1a7, true),
            new Tile("torch", T.t("Torcia"), 0xf00b, false),
            new Tile("dnd", T.t("Non disturbare"), 0xf08f, false),
            new Tile("rot", T.t("Rotazione"), 0xe1c1, false),
            new Tile("ring", T.t("Suoneria"), 0xe7f5, false),
            new Tile("plane", T.t("Modalità aereo"), 0xe539, true),
            new Tile("saver", T.t("Risparmio batteria"), 0xefde, true),
            new Tile("shot", "Screenshot", 0xf056, false),
            new Tile("hot", "Hotspot", 0xe1e2, true),
            new Tile("nfc", "NFC", 0xe1bb, true),
            new Tile("cast", T.t("Trasmetti"), 0xe307, true),
            new Tile("dark", T.t("Tema scuro"), 0xe51c, true),
            new Tile("alarm", T.t("Sveglie"), 0xe855, true),
            new Tile("lock", T.t("Blocca"), 0xe899, false),
            new Tile("stock", T.t("Quelli di Android"), 0xe429, true),
    };

    static final String DEFAULT = "net,bt,torch,dnd,rot,ring,plane,saver,shot,hot,cast,dark,lock,stock";

    static Tile byId(String id) {
        for (Tile t : ALL) if (t.id.equals(id)) return t;
        return null;
    }

    /** I controlli scelti, nell'ordine scelto. */
    static List<Tile> chosen(SharedPreferences p) {
        List<Tile> out = new ArrayList<>();
        for (String s : p.getString("shadeTiles", DEFAULT).split(",")) {
            Tile t = byId(s);
            if (t != null && !out.contains(t)) out.add(t);
        }
        if (out.isEmpty()) for (String s : DEFAULT.split(",")) out.add(byId(s));
        return out;
    }

    static String join(List<String> ids) {
        StringBuilder b = new StringBuilder();
        for (String s : ids) b.append(b.length() > 0 ? "," : "").append(s);
        return b.toString();
    }

    static List<String> ids(SharedPreferences p) {
        List<String> out = new ArrayList<>();
        for (Tile t : chosen(p)) out.add(t.id);
        return out;
    }

    // ---------- stato ----------

    private static boolean global(Context c, String key) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), key, 0) != 0;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean on(Context c, String id) {
        try {
            switch (id) {
                case "net": return net(c) != 0;
                case "bt": return global(c, "bluetooth_on");
                case "torch": return torch;
                case "dnd":
                    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                    return nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
                case "rot": return Settings.System.getInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
                case "ring": return ringer(c) == AudioManager.RINGER_MODE_NORMAL;
                case "plane": return global(c, Settings.Global.AIRPLANE_MODE_ON);
                case "saver": return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isPowerSaveMode();
                case "nfc":
                    android.nfc.NfcAdapter a = android.nfc.NfcAdapter.getDefaultAdapter(c);
                    return a != null && a.isEnabled();
                case "dark": return (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                default: return false;
            }
        } catch (Exception e) {
            return false;
        }
    }

    /** 0 nessuna rete, 1 Wi-Fi, 2 dati, 3 altro. */
    private static int net(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities n = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (n == null) return 0;
        return n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? 1 : n.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? 2 : 3;
    }

    private static int ringer(Context c) {
        return ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getRingerMode();
    }

    static int icon(Context c, Tile t) {
        try {
            if ("net".equals(t.id) && net(c) == 2) return 0xe202;
            if ("ring".equals(t.id)) {
                int r = ringer(c);
                return r == AudioManager.RINGER_MODE_NORMAL ? t.icon : r == AudioManager.RINGER_MODE_VIBRATE ? 0xe62d : 0xe04f;
            }
            if ("rot".equals(t.id) && !on(c, t.id)) return 0xf2be;
        } catch (Exception ignored) {
        }
        return t.icon;
    }

    /** Riga piccola sotto il nome. */
    static String state(Context c, Tile t) {
        try {
            switch (t.id) {
                case "net":
                    int n = net(c);
                    return n == 0 ? T.t("Nessuna rete") : n == 1 ? "Wi-Fi" : n == 2 ? T.t("Dati mobili") : T.t("Connesso");
                case "ring":
                    int r = ringer(c);
                    return r == AudioManager.RINGER_MODE_NORMAL ? T.t("Suona") : r == AudioManager.RINGER_MODE_VIBRATE ? T.t("Vibra") : T.t("Muta");
                case "rot": return on(c, t.id) ? T.t("Automatica") : T.t("Bloccata");
                case "shot": case "hot": case "cast": case "alarm": case "stock": return T.t("Apri");
                case "lock": return T.t("Schermo");
                case "torch": case "plane": return on(c, t.id) ? T.t("Accesa") : T.t("Spenta");
                default: return on(c, t.id) ? T.t("Attivo") : T.t("Spento");
            }
        } catch (Exception e) {
            return "";
        }
    }

    // ---------- tocco ----------

    interface Env {
        boolean perform(int action);

        /** Chiude la tendina e poi esegue. */
        void closeThen(Runnable r);

        void toast(String s);
    }

    /** Vero se lo stato è cambiato subito e la tendina va solo ridisegnata. */
    static boolean tap(Context c, Tile t, Env env) {
        switch (t.id) {
            case "torch":
                toggleTorch(c, env);
                return true;
            case "dnd":
                if (!DotNotifications.setDnd(!on(c, "dnd"))) env.closeThen(() -> start(c, new Intent("android.settings.ZEN_MODE_SETTINGS")));
                return true;
            case "rot":
                if (!canWrite(c, env)) return false;
                Settings.System.putInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, on(c, "rot") ? 0 : 1);
                return true;
            case "ring":
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                try {
                    // il silenzio completo lo decide Non disturbare: qui si alternano suono e vibrazione
                    am.setRingerMode(am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL);
                } catch (SecurityException e) {
                    env.toast(T.t("Prima spegni Non disturbare"));
                }
                return true;
            case "shot":
                if (Build.VERSION.SDK_INT >= 28) env.closeThen(() -> env.perform(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT));
                return false;
            case "lock":
                if (Build.VERSION.SDK_INT >= 28) env.closeThen(() -> env.perform(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN));
                return false;
            case "stock":
                env.closeThen(() -> env.perform(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS));
                return false;
            default:
                env.closeThen(() -> start(c, page(t.id)));
                return false;
        }
    }

    /** Pagina di Android di un controllo (anche tenendo premuto). */
    static Intent page(String id) {
        switch (id) {
            case "net": return new Intent(Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_INTERNET_CONNECTIVITY : Settings.ACTION_WIFI_SETTINGS);
            case "bt": return new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
            case "dnd": return new Intent("android.settings.ZEN_MODE_SETTINGS");
            case "ring": return new Intent(Settings.ACTION_SOUND_SETTINGS);
            case "plane": return new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
            case "saver": return new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS);
            case "hot": return new Intent("android.settings.TETHER_SETTINGS");
            case "nfc": return new Intent(Settings.ACTION_NFC_SETTINGS);
            case "cast": return new Intent(Settings.ACTION_CAST_SETTINGS);
            case "alarm": return new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS);
            case "rot": case "dark": return new Intent(Settings.ACTION_DISPLAY_SETTINGS);
            default: return new Intent(Settings.ACTION_SETTINGS);
        }
    }

    static void start(Context c, Intent i) {
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            try {
                c.startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) {
            }
        }
    }

    /** Luminosità e rotazione chiedono il permesso "Modifica impostazioni di sistema": se manca apre la pagina. */
    static boolean canWrite(Context c, Env env) {
        if (Settings.System.canWrite(c)) return true;
        env.toast(T.t("Consenti a You Launcher di modificare le impostazioni di sistema"));
        env.closeThen(() -> start(c, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:" + c.getPackageName()))));
        return false;
    }

    // ---------- torcia ----------

    static boolean torch;
    @SuppressLint("StaticFieldLeak") // il servizio della fotocamera è dell'app, non di una schermata
    private static CameraManager cams;
    private static CameraManager.TorchCallback torchCb;

    /** Segue la torcia mentre la tendina è aperta (può accenderla anche un'altra app). */
    static void watch(Context c, Runnable changed) {
        unwatch();
        try {
            cams = (CameraManager) c.getApplicationContext().getSystemService(Context.CAMERA_SERVICE);
            final String id = flash();
            if (id == null) return;
            torchCb = new CameraManager.TorchCallback() {
                @Override
                public void onTorchModeChanged(String cam, boolean on) {
                    if (!cam.equals(id) || on == torch) return;
                    torch = on;
                    changed.run();
                }
            };
            cams.registerTorchCallback(torchCb, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Exception ignored) {
        }
    }

    static void unwatch() {
        try {
            if (cams != null && torchCb != null) cams.unregisterTorchCallback(torchCb);
        } catch (Exception ignored) {
        }
        torchCb = null;
    }

    private static String flash() throws Exception {
        for (String id : cams.getCameraIdList()) {
            if (Boolean.TRUE.equals(cams.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) return id;
        }
        return null;
    }

    private static void toggleTorch(Context c, Env env) {
        try {
            if (cams == null) cams = (CameraManager) c.getApplicationContext().getSystemService(Context.CAMERA_SERVICE);
            cams.setTorchMode(flash(), !torch);
        } catch (Exception e) {
            env.toast(T.t("Torcia non disponibile in questo momento"));
        }
    }

    // ---------- luminosità ----------

    /** Dalla posizione del cursore (0..1) al valore di Android (1..255): l'occhio non vede in modo lineare. */
    static int toBright(float t) {
        t = Math.max(0f, Math.min(1f, t));
        // curva HLG (ITU-R BT.2100), la stessa del cursore di Android: così le due posizioni coincidono
        double x = t <= 0.5f ? t * t / 3.0 : (Math.exp((t - 0.55991073) / 0.17883277) + 0.28466892) / 12;
        return Math.max(1, Math.min(255, (int) Math.round(1 + x * 254)));
    }

    static float fromBright(int v) {
        double x = Math.max(0, Math.min(254, v - 1)) / 254.0;
        return (float) Math.max(0, Math.min(1, x <= 1 / 12.0 ? Math.sqrt(3 * x) : 0.17883277 * Math.log(12 * x - 0.28466892) + 0.55991073));
    }

    private ShadeTiles() {}
}
