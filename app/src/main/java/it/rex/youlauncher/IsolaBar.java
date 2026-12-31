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
    /** Aspetto di partenza, "Come i widget": stesso margine, stesso raggio e stesso stacco delle schede della home. */
    static final int FILL = 1, EDGE = 2, TALL = 12, CURVE = 81, ICONI = 2;
    static final int NONE = 0, WIFI = 1, MOBILE = 2, PLANE = 3;

    String time = "", date = "", temp = "", event = "", alarm = "";
    int sky, count, net, level = 4, ring, battery;
    boolean charging, wide, band;
    final List<Drawable> icons = new ArrayList<>();
    String[] left, right;
    /** Aspetto: fondo (0 come l'isola, 1 del tema, 2 sfumato, 3 nessuno) e come si mostrano gli elementi. */
    int fill, edge, tall, curve, size, gap, clock, weather, notes, batt;
    boolean tint, stay, fake;
    /** Simboli al posto delle icone che non si leggono: i primi tre solo nell'anteprima. */
    static final int[] STAND = {0xe0c9, 0xe405, 0xebcc, 0xe7f5};
    /** Ciò che cambia con uno stile pronto della barra. */
    static final String[] KEYS = {"isolaBarShape", "isolaBarFill", "isolaBarEdge", "isolaBarTall", "isolaBarCurve", "isolaBarText", "isolaBarGap", "isolaBarClock", "isolaBarSky", "isolaBarNotes", "isolaBarIcons", "isolaBarBatt", "isolaBarTint", "isolaBarOpen", "isolaBarOwn", "isolaBarFont", "isolaBarShade"};

    /** Il gesto che vale per un elemento. */
    static String key(String part) {
        switch (part) {
            case "time": case "date": case "event": case "alarm": return "isoBTime";
            case "weather": return "isoBWeather";
            case "notes": return "isoBNotes";
            case "ring": case "net": case "batt": return "isoBStatus";
            default: return "isoBRest";
        }
    }

    static String def(String key) {
        return key.equals("isoBWeather") ? "weather" : key.equals("isoBNotes") ? "inbox" : "today";
    }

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
        b.count = 5;
        b.fake = true;
        for (int i = 0; i < Math.min(b.most, 5); i++) b.icons.add(null);
        return b;
    }

    private void scelte(SharedPreferences p) {
        left = IsolaActs.list(p, LEFT, ON_LEFT);
        right = IsolaActs.list(p, RIGHT, ON_RIGHT);
        int form = p.getInt("isolaBarShape", 0);
        band = form == 0;
        wide = form == 2;
        fill = p.getInt("isolaBarFill", FILL);
        edge = p.getInt("isolaBarEdge", EDGE);
        tall = p.getInt("isolaBarTall", TALL);
        curve = p.getInt("isolaBarCurve", CURVE);
        size = p.getInt("isolaBarText", 100);
        gap = p.getInt("isolaBarGap", 9);
        clock = p.getInt("isolaBarClock", 0);
        weather = p.getInt("isolaBarSky", 0);
        notes = p.getInt("isolaBarNotes", 0);
        most = p.getInt("isolaBarIcons", ICONI);
        batt = p.getInt("isolaBarBatt", 0);
        tint = p.getBoolean("isolaBarTint", false);
        stay = p.getInt("isolaBarOpen", 0) == 0;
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

    private int most = ICONI;
    private static final Map<String, Drawable> ICONS = new HashMap<>();

    /** Un'icona per app, le più recenti per prime. */
    private void notes(Context c) {
        Set<String> seen = new HashSet<>();
        for (StatusBarNotification n : recent()) {
            String pkg = n.getPackageName();
            if (pkg.equals(c.getPackageName()) || DotNotifications.minor(n) || !seen.add(pkg)) continue;
            count++;
            if (icons.size() == most) continue;
            android.graphics.drawable.Icon i = n.getNotification().getSmallIcon();
            String key = pkg + i;
            Drawable d = ICONS.get(key);
            if (d == null && i != null) try {
                if (ICONS.size() > 40) ICONS.clear();
                d = i.loadDrawable(c);
                if (d != null) ICONS.put(key, d = trim(c, d.mutate()));
            } catch (RuntimeException ignored) {
            }
            icons.add(d); // null: ci pensa un simbolo, altrimenti resterebbe un "+1" senza spiegazione
        }
    }

    /** Alcune app lasciano molto vuoto attorno al simbolo: si toglie, così le icone hanno tutte la stessa grandezza. */
    private static Drawable trim(Context c, Drawable d) {
        int z = 96;
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(z, z, android.graphics.Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, z, z);
        d.draw(new android.graphics.Canvas(b));
        int[] px = new int[z * z];
        b.getPixels(px, 0, z, 0, 0, z, z);
        int[] r = bounds(px, z);
        if (r == null) return d;
        int side = Math.max(r[2] - r[0], r[3] - r[1]) + 1;
        if (side >= z * 0.86f || side < z * 0.2f) return d;
        int x = Math.max(0, Math.min(z - side, (r[0] + r[2] + 1 - side) / 2)), y = Math.max(0, Math.min(z - side, (r[1] + r[3] + 1 - side) / 2));
        return new android.graphics.drawable.BitmapDrawable(c.getResources(), android.graphics.Bitmap.createBitmap(b, x, y, side, side)).mutate();
    }

    /** Primo e ultimo pixel visibile: sinistra, alto, destra, basso. */
    static int[] bounds(int[] px, int w) {
        int l = w, t = w, r = -1, b = -1;
        for (int i = 0; i < px.length; i++) {
            if (px[i] >>> 24 < 40) continue;
            l = Math.min(l, i % w);
            r = Math.max(r, i % w);
            t = Math.min(t, i / w);
            b = Math.max(b, i / w);
        }
        return r < 0 ? null : new int[]{l, t, r, b};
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
