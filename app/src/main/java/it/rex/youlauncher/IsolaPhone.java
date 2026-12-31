package it.rex.youlauncher;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.AlarmClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Ciò che l'isola chiede al telefono: batteria in diretta, torcia, volume, sveglia, attività, icone delle app. */
final class IsolaPhone {
    // ---------- batteria ----------

    /** Tempo alla carica completa, livello, tensione, temperatura, corrente, potenza. */
    static String[] charge(Context c) {
        String[] o = {"–", "–", "–", "–", "–", "–"};
        try {
            Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            BatteryManager b = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            if (i == null || b == null) return o;
            float volt = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f, amp = amps(b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
            long left = Build.VERSION.SDK_INT >= 28 ? b.computeChargeTimeRemaining() : -1;
            if (left > 0) o[0] = left >= 3600000 ? left / 3600000 + " h " + left / 60000 % 60 : left / 60000 + " min";
            else if (level(c) == 100) o[0] = T.t("Completa");
            o[1] = level(c) + "%";
            if (volt > 0) o[2] = String.format(T.loc(), "%.1f V", volt);
            o[3] = String.format(T.loc(), "%.0f °C", i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f);
            if (amp > 0) {
                o[4] = String.format(T.loc(), "%.1f A", amp);
                o[5] = String.format(T.loc(), "%.1f W", amp * volt);
            }
        } catch (Exception ignored) {
        }
        return o;
    }

    /** Android chiede i microampere, ma alcuni telefoni rispondono in milliampere. */
    static float amps(int raw) {
        if (raw == Integer.MIN_VALUE) return 0;
        float a = Math.abs((float) raw);
        return a > 20000 ? a / 1000000f : a / 1000f;
    }

    private static int level;
    private static long levelAt;

    /** Il disegno la chiede a ogni fotogramma: al telefono una volta al secondo basta. */
    static int level(Context c) {
        long now = android.os.SystemClock.uptimeMillis();
        if (levelAt != 0 && now - levelAt < 1000) return level;
        BatteryManager b = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        levelAt = now;
        return level = b == null ? 0 : Math.max(0, Math.min(100, b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)));
    }

    static boolean charging(Context c) {
        BatteryManager b = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        return b != null && b.isCharging();
    }

    // ---------- volume ----------

    static float volume(Context c) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return a == null ? 0 : a.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) Math.max(1, a.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    static void volume(Context c, float v) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try {
            if (a != null) a.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0);
        } catch (Exception ignored) {
        }
    }

    /** Suona, vibra, suona… Il silenzio completo lo decide Non disturbare. */
    static void ringer(Context c) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try {
            a.setRingerMode(a.getRingerMode() == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL);
        } catch (Exception ignored) {
        }
    }

    static boolean sounds(Context c) {
        return ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
    }

    /** Musica, suoneria, sveglia. */
    static final int[] STREAMS = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING, AudioManager.STREAM_ALARM};

    static float volume(Context c, int stream) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int lo = Build.VERSION.SDK_INT >= 28 ? a.getStreamMinVolume(stream) : 0;
        return (a.getStreamVolume(stream) - lo) / (float) Math.max(1, a.getStreamMaxVolume(stream) - lo);
    }

    static void volume(Context c, int stream, float v) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try {
            int lo = Build.VERSION.SDK_INT >= 28 ? a.getStreamMinVolume(stream) : 0;
            a.setStreamVolume(stream, lo + Math.round(v * (a.getStreamMaxVolume(stream) - lo)), 0);
        } catch (Exception ignored) { // con Non disturbare attivo Android può rifiutare la suoneria
        }
    }

    // ---------- luminosità ----------

    static float light(Context c) {
        return ShadeTiles.fromBright(android.provider.Settings.System.getInt(c.getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 128));
    }

    /** Falso se manca il permesso, che si dà a mano: allora si apre la pagina di Android. */
    static boolean light(Context c, float v) {
        try {
            if (android.provider.Settings.System.canWrite(c)) {
                android.provider.Settings.System.putInt(c.getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, ShadeTiles.toBright(v));
                return true;
            }
        } catch (RuntimeException ignored) {
        }
        android.widget.Toast.makeText(c, T.t("Consenti a You Launcher di modificare le impostazioni di sistema"), android.widget.Toast.LENGTH_LONG).show();
        ShadeTiles.start(c, new Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:" + c.getPackageName())));
        return false;
    }

    // ---------- torcia ----------

    /** Quanti livelli ha la torcia (1 = solo accesa o spenta). */
    static int torchSteps(Context c) {
        if (Build.VERSION.SDK_INT < 33) return 1;
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            Integer n = m.getCameraCharacteristics(flash(m)).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);
            return n == null ? 1 : Math.max(1, n);
        } catch (Exception e) {
            return 1;
        }
    }

    static float torch(Context c) {
        if (Build.VERSION.SDK_INT < 33) return 1f;
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            return m.getTorchStrengthLevel(flash(m)) / (float) torchSteps(c);
        } catch (Exception e) {
            return 1f;
        }
    }

    static void torch(Context c, float v) {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            int n = torchSteps(c);
            m.turnOnTorchWithStrengthLevel(flash(m), Math.max(1, Math.min(n, Math.round(v * n))));
        } catch (Exception ignored) {
        }
    }

    static void torchTo(Context c, boolean on) {
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            m.setTorchMode(flash(m), on);
        } catch (Exception ignored) {
        }
    }

    private static String flash(CameraManager m) throws Exception {
        for (String id : m.getCameraIdList()) {
            if (Boolean.TRUE.equals(m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) return id;
        }
        throw new IllegalStateException();
    }

    // ---------- sveglia e timer ----------

    /** Ora della prossima sveglia e quanto manca; null se non ce n'è. */
    private static String[] wake;
    private static long wakeAt;

    static String[] alarm(Context c) {
        long now = android.os.SystemClock.uptimeMillis();
        if (wakeAt == 0 || now - wakeAt >= 1000) {
            wake = nextAlarm(c);
            wakeAt = now;
        }
        return wake;
    }

    private static String[] nextAlarm(Context c) {
        try {
            AlarmManager.AlarmClockInfo a = ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).getNextAlarmClock();
            if (a == null) return null;
            long left = a.getTriggerTime() - System.currentTimeMillis();
            if (left <= 0 || left > 24 * 3600000L) return null;
            return new String[]{hour(c, a.getTriggerTime()), left(left)};
        } catch (Exception e) {
            return null;
        }
    }

    static String left(long ms) {
        long m = Math.max(1, ms / 60000);
        return m >= 60 ? m / 60 + " h " + (m % 60 > 0 ? m % 60 + " min" : "") : m + " min";
    }

    static boolean h24(Context c) {
        return c.getSharedPreferences("dot", Context.MODE_PRIVATE).getBoolean("h24", android.text.format.DateFormat.is24HourFormat(c));
    }

    static String hour(Context c, long at) {
        return new java.text.SimpleDateFormat(h24(c) ? "HH:mm" : "h:mm", Locale.getDefault()).format(new Date(at));
    }

    /** Il timer parte nell'app Orologio, senza aprirla: è lei a suonare, e l'isola ne mostra il tempo. */
    static boolean timer(Context c, int minutes) {
        try {
            c.startActivity(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** L'app Orologio che riceverà il timer; "" se Android farà scegliere. */
    static String clock(Context c) {
        try {
            android.content.pm.ResolveInfo i = c.getPackageManager().resolveActivity(new Intent(AlarmClock.ACTION_SET_TIMER), 0);
            return i == null || "android".equals(i.activityInfo.packageName) ? "" : i.activityInfo.packageName;
        } catch (Exception e) {
            return "";
        }
    }

    /** Apre la pagina dei timer. */
    static void timers(Context c) {
        try {
            c.startActivity(new Intent(AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }

    // ---------- attività (le stesse della pagina a sinistra) ----------

    static JSONArray tasks(SharedPreferences p) {
        try {
            return new JSONArray(p.getString("tasks", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static void check(SharedPreferences p, int i) {
        JSONArray a = tasks(p);
        JSONObject o = a.optJSONObject(i);
        if (o == null) return;
        try {
            o.put("d", !o.optBoolean("d"));
        } catch (Exception ignored) {
        }
        p.edit().putString("tasks", a.toString()).apply();
    }

    static void addTask(SharedPreferences p, String text) {
        JSONArray a = tasks(p);
        try {
            a.put(new JSONObject().put("t", text).put("d", false));
        } catch (Exception ignored) {
        }
        p.edit().putString("tasks", a.toString()).apply();
    }

    // ---------- icone e colori delle app ----------

    private static final Map<String, Bitmap> ICONS = new HashMap<>();
    private static final Map<String, Integer> COLORS = new HashMap<>();

    static Bitmap icon(Context c, String pkg) {
        if (pkg.isEmpty()) return null;
        if (!ICONS.containsKey(pkg)) {
            if (ICONS.size() > 40) ICONS.clear();
            Bitmap b = null;
            try {
                b = ShadeNote.bitmap(c.getPackageManager().getApplicationIcon(pkg), 128);
            } catch (Exception ignored) {
            }
            ICONS.put(pkg, b);
            COLORS.put(pkg, IsolaItem.vivid(b));
        }
        return ICONS.get(pkg);
    }

    private static final Map<String, String> NAMES = new HashMap<>();

    static String label(Context c, String pkg) {
        String n = NAMES.get(pkg);
        if (n == null) NAMES.put(pkg, n = ShadeNote.label(c, pkg));
        return n;
    }

    static int color(Context c, String pkg) {
        icon(c, pkg);
        Integer k = COLORS.get(pkg);
        return k == null ? 0 : k;
    }

    private IsolaPhone() {}
}
