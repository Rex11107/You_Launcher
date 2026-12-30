package it.rex.youlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.service.notification.StatusBarNotification;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ciò che l'isola mostra sulla home al posto della barra di stato: letto una volta, poi solo disegnato. */
final class IsolaBar {
    static final String PREF = "isolaBar", LEFT = "isolaBarL", RIGHT = "isolaBarR", ON_LEFT = "time,weather", ON_RIGHT = "notes,net,batt";
    static final String[] ALL = {"time", "date", "weather", "event", "alarm", "notes", "ring", "net", "batt"};
    static final int NONE = 0, WIFI = 1, MOBILE = 2, PLANE = 3;

    String time = "", date = "", temp = "", event = "", alarm = "";
    int sky, count, net, level = 4, ring, battery;
    boolean charging, wide, band;
    final List<Drawable> icons = new ArrayList<>();
    String[] left, right;

    static IsolaBar read(Context c, SharedPreferences p) {
        IsolaBar b = new IsolaBar();
        long now = System.currentTimeMillis();
        b.scelte(p);
        b.time = IsolaPhone.hour(c, now);
        b.date = date(now);
        if (State.wOk) {
            b.temp = State.wTemp + "°";
            b.sky = Symbols.of(Draw.weatherIcon(State.wCode));
        }
        NextEvent.Ev e = NextEvent.pick(NextEvent.upcoming, now);
        if (e != null && !e.allDay && e.begin - now < 6 * 3600000L) b.event = e.begin <= now ? e.title : IsolaPhone.hour(c, e.begin) + " " + e.title;
        String[] wake = IsolaPhone.alarm(c);
        if (wake != null) b.alarm = wake[0];
        b.battery = IsolaPhone.level(c);
        b.charging = IsolaPhone.charging(c);
        int r = ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getRingerMode();
        b.ring = r == AudioManager.RINGER_MODE_VIBRATE ? 0xe62d : r == AudioManager.RINGER_MODE_SILENT ? 0xe04f : 0;
        b.network(c);
        b.notes(c);
        return b;
    }

    /** Dati finti per l'anteprima nelle impostazioni. */
    static IsolaBar sample(SharedPreferences p) {
        IsolaBar b = new IsolaBar();
        b.scelte(p);
        b.time = "9:41";
        b.date = date(System.currentTimeMillis());
        b.temp = "21°";
        b.sky = Symbols.of(Draw.PARTLY);
        b.event = "10:30 " + T.t("Riunione");
        b.alarm = "7:15";
        b.battery = 82;
        b.ring = 0xe62d;
        b.net = WIFI;
        b.count = 2;
        return b;
    }

    private void scelte(SharedPreferences p) {
        left = IsolaActs.list(p, LEFT, ON_LEFT);
        right = IsolaActs.list(p, RIGHT, ON_RIGHT);
        int form = p.getInt("isolaBarShape", 0);
        band = form == 0;
        wide = form == 2;
    }

    static String date(long at) {
        return new java.text.SimpleDateFormat("EEE d MMM", T.loc()).format(new Date(at)).replace(".", "");
    }

    @SuppressWarnings("deprecation")
    private void network(Context c) {
        try {
            if (android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) == 1) net = PLANE;
            ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = m.getActiveNetwork();
            NetworkCapabilities k = n == null ? null : m.getNetworkCapabilities(n);
            if (k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                net = WIFI; // anche in modalità aereo, se è acceso
                int rssi = Build.VERSION.SDK_INT >= 29 ? k.getSignalStrength() : Integer.MIN_VALUE;
                level = rssi == Integer.MIN_VALUE ? 4 : bars(rssi);
                return;
            }
            if (net == PLANE) return;
            TelephonyManager t = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
            if (t == null || t.getSimState() != TelephonyManager.SIM_STATE_READY) return;
            SignalStrength g = Build.VERSION.SDK_INT >= 28 ? t.getSignalStrength() : null;
            net = MOBILE;
            level = g == null ? 4 : Math.max(0, Math.min(4, g.getLevel()));
        } catch (RuntimeException ignored) { // qualche telefono non lo dice senza altri permessi: meglio niente che un dato inventato
        }
    }

    /** Tacche del Wi-Fi dalla potenza in dBm, da 0 a 4. */
    static int bars(int rssi) {
        return rssi >= -55 ? 4 : rssi >= -66 ? 3 : rssi >= -77 ? 2 : rssi >= -88 ? 1 : 0;
    }

    private static final Map<String, Drawable> ICONS = new HashMap<>();

    /** Un'icona per app, le più recenti per prime. */
    private void notes(Context c) {
        Set<String> seen = new HashSet<>();
        for (StatusBarNotification n : recent()) {
            String pkg = n.getPackageName();
            if (pkg.equals(c.getPackageName()) || !seen.add(pkg)) continue;
            count++;
            if (icons.size() == 3) continue;
            android.graphics.drawable.Icon i = n.getNotification().getSmallIcon();
            String key = pkg + i;
            Drawable d = ICONS.get(key);
            if (d == null && i != null) try {
                if (ICONS.size() > 40) ICONS.clear();
                d = i.loadDrawable(c);
                if (d != null) ICONS.put(key, d = d.mutate());
            } catch (RuntimeException ignored) {
            }
            if (d != null) icons.add(d);
        }
    }

    /** Notifiche che si possono leggere e togliere, dalla più recente. */
    static List<StatusBarNotification> recent() {
        List<StatusBarNotification> l = DotNotifications.all();
        java.util.Collections.sort(l, (x, y) -> Long.compare(y.getPostTime(), x.getPostTime()));
        return l;
    }

    /**
     * Quali elementi ci stanno: si tolgono i meno importanti finché la somma non entra. A sinistra il primo scelto resta
     * per ultimo, a destra resta l'ultimo: sono quelli ai bordi, dove l'occhio li cerca. gap = spazio tra uno e l'altro.
     */
    static List<Integer> fit(float[] w, float gap, float room, boolean right) {
        List<Integer> out = new ArrayList<>();
        float sum = 0;
        for (int k = 0; k < w.length; k++) {
            int i = right ? w.length - 1 - k : k;
            if (w[i] <= 0) continue;
            float more = w[i] + (out.isEmpty() ? 0 : gap);
            if (sum + more > room) break;
            sum += more;
            out.add(right ? 0 : out.size(), i);
        }
        return out;
    }
}
