package it.rex.youlauncher;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraManager;
import android.os.BatteryManager;
import android.os.Build;
import android.service.notification.StatusBarNotification;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Disegno e gesti della copertina di blocco: ora grande, data, meteo, notifiche a schede, musica, torcia e fotocamera.
 * Il segno dell'impronta sta sulla zona scoperta: a leggere il dito pensa Android.
 * Le schede stanno raccolte in una pila; scorrendo in su si aprono e l'ora si fa piccola. Dal fondo si sblocca.
 */
final class LockFace extends View {
    interface Host {
        void unlock(PendingIntent then);
        void camera();
        void shade();
        void done();
    }

    /** Sfondo: 0 quello del telefono sfocato, 1 colori del tema, 2 foto, 3 quello del telefono com'è (anche animato). */
    static final int BLUR = 0, THEME = 1, PHOTO = 2, WALL = 3;
    private Bitmap wall;
    /** Spazio lasciato intorno al segno dell'impronta (dp dal centro). */
    private static final int ROOM = LockCover.HOLE + 2;

    private static final class Card {
        StatusBarNotification n;
        PendingIntent open;
        Bitmap icon;
        String app, title, text, when;
        int count = 1;
        float dx;       // spostamento di lato mentre la si scarta
        float gone;     // 0 presente, 1 tolta
    }

    /** Centro della zona dell'impronta, in parti dell'altezza; 0 = nessuna. */
    float finger;
    /** Dalle impostazioni: il dito sposta la zona dell'impronta. */
    boolean adjust;
    /** Ultimo dito appoggiato sulla copertina (non sul sensore). */
    long lastDown;

    private final Host host;
    private final SharedPreferences prefs;
    private final Theme th;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();
    private final float dp;
    private final int slop, bg, clockStyle;
    private final boolean h24, sensor;
    private final int fg, sub, acc, card, onCard, subCard;
    private final Typeface bold, clockFace;
    private final List<Card> cards = new ArrayList<>();
    private final Map<String, Bitmap> icons = new HashMap<>();
    private String time = "", date = "", alarm = "";
    private int battery = -1, wCode = -1, wTemp;
    private boolean charging, torch;
    private Bitmap back;

    // movimento: 0 → 1
    private float in, out, open, lift, scroll;
    private ValueAnimator inA, openA, liftA;

    LockFace(Context c, SharedPreferences prefs, Host host) {
        super(c);
        this.host = host;
        this.prefs = prefs;
        th = Theme.build(c, prefs);
        dp = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        h24 = prefs.getBoolean("h24", true);
        clockStyle = prefs.getInt("lockClock", 0);
        int b = prefs.getInt("lockBg", WALL);
        if (b == PHOTO && prefs.getString("lockPhoto", "").isEmpty()) b = WALL;
        // la copertina deve coprire tutto: lo sfondo si ridisegna, e se non è disponibile valgono i colori del tema
        if (b == WALL || b == BLUR) {
            wall = LockWall.get(c, prefs, b == BLUR);
            if (wall == null) b = THEME;
        }
        bg = b;
        sensor = fingerprint(c);
        finger = sensor && prefs.getBoolean("lockFpOn", true) ? prefs.getFloat("lockY", spot(c)) : 0;
        boolean dark = b != THEME || !th.light;
        Palette q = th.palette;
        fg = dark ? q.tone(Palette.A1, 95) : q.tone(Palette.A1, 15);
        sub = Theme.alpha(fg, 0.78f);
        acc = q.tone(Palette.A1, dark ? 80 : 40);
        card = Theme.alpha(Theme.blend(q.tone(Palette.N2, dark ? 13 : 98), q.tone(Palette.A1, dark ? 15 : 95), 0.5f), b == THEME ? 0.8f : b == BLUR ? 0.6f : 0.74f);
        onCard = q.tone(Palette.N1, dark ? 93 : 12);
        subCard = q.tone(Palette.N2, dark ? 78 : 35);
        Typeface base = Fonts.custom != null ? Fonts.custom : Fonts.light;
        clockFace = Build.VERSION.SDK_INT >= 28 ? Typeface.create(base, 500, false) : base;
        bold = th.labelFace;
        refresh();
    }

    @SuppressWarnings("deprecation")
    @SuppressLint("MissingPermission")
    static boolean fingerprint(Context c) {
        try {
            android.hardware.fingerprint.FingerprintManager f = (android.hardware.fingerprint.FingerprintManager) c.getSystemService(Context.FINGERPRINT_SERVICE);
            return f != null && f.isHardwareDetected() && f.hasEnrolledFingerprints();
        } catch (Exception e) {
            return false;
        }
    }

    /** Dove sta il sensore sotto lo schermo: dal telefono, se lo dichiara; altrimenti un punto tipico, da regolare a mano. */
    static float spot(Context c) {
        try {
            android.content.res.Resources r = android.content.res.Resources.getSystem();
            @SuppressLint("DiscouragedApi") int id = r.getIdentifier("config_udfps_sensor_props", "array", "android");
            int[] v = id == 0 ? null : r.getIntArray(id);
            float h = Math.max(r.getDisplayMetrics().heightPixels, r.getDisplayMetrics().widthPixels);
            if (v != null && v.length >= 3 && v[1] > h * 0.4f && v[1] < h) return v[1] / h;
        } catch (Exception ignored) {
        }
        // Pixel 9a e 10a non lo dichiarano alle app: l'icona sta tra il 69 e il 78% dell'altezza
        return "tegu".equals(Build.DEVICE) || "stallion".equals(Build.DEVICE) ? 0.735f : 0.76f;
    }

    // ---------- dati ----------

    void refresh() {
        Date now = new Date();
        time = new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", T.loc()).format(now);
        String d = new SimpleDateFormat("EEEE d MMMM", T.loc()).format(now);
        date = d.substring(0, 1).toUpperCase(T.loc()) + d.substring(1);
        try {
            Intent b = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                battery = Math.round(100f * b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)));
                charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            }
        } catch (Exception ignored) {
        }
        alarm = "";
        AlarmManager am = (AlarmManager) getContext().getSystemService(Context.ALARM_SERVICE);
        AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
        // solo se suona entro un giorno: più in là non serve saperlo qui
        if (a != null && a.getTriggerTime() - now.getTime() < 86400000L) alarm = new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", T.loc()).format(new Date(a.getTriggerTime()));
        weather(now.getTime());
        notifications();
    }

    /** Il meteo già scaricato dal launcher, se non è vecchio. */
    private void weather(long now) {
        if (!State.wOk) State.parseWeather(prefs.getString("wjson", ""), prefs.getString("wcity", ""));
        if (!State.wOk || State.hTime.length == 0) return;
        for (int i = 0; i < State.hTime.length; i++) {
            if (now >= State.hTime[i] && now < State.hTime[i] + 3600000L) {
                wCode = State.hCode[i];
                wTemp = State.hTemp[i];
                return;
            }
        }
        wCode = -1;
    }

    private boolean showText() {
        return prefs.getBoolean("lockText", false);
    }

    void notifications() {
        Map<String, Card> old = new HashMap<>();
        for (Card c : cards) old.put(c.n.getPackageName(), c);
        cards.clear();
        List<StatusBarNotification> all = DotNotifications.all();
        Collections.sort(all, (x, y) -> Long.compare(y.getPostTime(), x.getPostTime()));
        Map<String, Card> by = new HashMap<>();
        for (StatusBarNotification n : all) {
            Notification no = n.getNotification();
            if (no.visibility == Notification.VISIBILITY_SECRET || no.extras == null) continue;
            if (Notification.CATEGORY_TRANSPORT.equals(no.category) || n.getPackageName().equals(DotNotifications.mPkg)) continue;
            Card c = by.get(n.getPackageName());
            if (c != null) {
                c.count++;
                continue;
            }
            c = new Card();
            c.n = n;
            c.open = no.contentIntent;
            fill(c, no);
            Card o = old.get(n.getPackageName());
            if (o != null && o.gone == 0) c.dx = o.dx;
            by.put(n.getPackageName(), c);
            cards.add(c);
            if (cards.size() >= 12) break;
        }
        if (cards.isEmpty()) open = 0;
        invalidate();
    }

    private void fill(Card c, Notification no) {
        String pkg = c.n.getPackageName();
        android.content.pm.PackageManager pm = getContext().getPackageManager();
        try {
            c.app = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            c.app = pkg;
        }
        c.icon = icon(pkg);
        long ago = Math.max(0, System.currentTimeMillis() - c.n.getPostTime()) / 60000;
        c.when = ago < 1 ? T.t("ora") : ago < 60 ? ago + " min" : ago < 1440 ? ago / 60 + " h" : ago / 1440 + T.n((int) (ago / 1440), " giorno", " giorni");
        // il testo compare solo se scelto, oppure se l'app lo dichiara pubblico
        boolean text = showText() || no.visibility == Notification.VISIBILITY_PUBLIC;
        CharSequence t = text ? no.extras.getCharSequence(Notification.EXTRA_TITLE) : null, x = text ? no.extras.getCharSequence(Notification.EXTRA_TEXT) : null;
        c.title = t == null || t.length() == 0 ? c.app : t.toString();
        c.text = x == null || x.length() == 0 ? "" : x.toString().replace('\n', ' ');
    }

    private Bitmap icon(String pkg) {
        Bitmap b = icons.get(pkg);
        if (b != null) return b;
        int s = Math.round(40 * dp);
        try {
            Drawable d = getContext().getPackageManager().getApplicationIcon(pkg);
            b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Path m = new Path();
            m.addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW);
            c.clipPath(m);
            d.setBounds(0, 0, s, s);
            d.draw(c);
        } catch (Exception e) {
            return null;
        }
        icons.put(pkg, b);
        return b;
    }

    // ---------- entrata e uscita ----------

    private final CameraManager.TorchCallback torchCb = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String id, boolean on) {
            if (id.equals(torchId())) {
                torch = on;
                invalidate();
            }
        }
    };

    private String torchId;

    private String torchId() {
        if (torchId != null) return torchId;
        torchId = "";
        try {
            CameraManager cm = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean f = cm.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(f)) {
                    torchId = id;
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        return torchId;
    }

    private boolean live;
    /** Il PIN di Android non è ancora comparso: la copertina resta davanti e lo dice. */
    boolean waiting;
    private long waitAt, againAt;

    void enter() {
        refresh();
        waiting = false;
        waitAt = againAt = 0;
        out = lift = open = scroll = 0;
        zoom = false;
        if (!live) {
            live = true;
            DotNotifications.lock = new DotNotifications.Listener() {
                @Override public void onNotificationsChanged() { notifications(); }
                @Override public void onMediaChanged() { notifications(); }
            };
            try {
                ((CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE)).registerTorchCallback(torchCb, getHandler());
            } catch (Exception ignored) {
            }
        }
        cancel(inA);
        if (!Motion.systemOn()) {
            in = 1;
            invalidate();
            return;
        }
        in = 0;
        inA = ValueAnimator.ofFloat(0, 1);
        inA.setDuration(Math.round(720 * Motion.factor));
        inA.setInterpolator(null);
        inA.addUpdateListener(a -> {
            in = (float) a.getAnimatedValue();
            invalidate();
        });
        inA.start();
    }

    private boolean zoom;

    /** opens = sbloccato: tutto si avvicina e svanisce; altrimenti una dissolvenza breve. */
    void leave(boolean opens, Runnable end) {
        cancel(inA);
        cancel(liftA);
        rest();
        zoom = opens;
        if (!Motion.systemOn()) {
            end.run();
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.setDuration(opens ? 240 : 130);
        a.setInterpolator(Motion.STANDARD);
        a.addUpdateListener(x -> {
            out = (float) x.getAnimatedValue();
            invalidate();
        });
        inA = a;
        a.start();
        // non ci si affida alla fine dell'animazione: la copertina deve andarsene comunque
        postDelayed(end, opens ? 260 : 150);
    }

    void rest() {
        if (!live) return;
        live = false;
        DotNotifications.lock = null;
        try {
            ((CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE)).unregisterTorchCallback(torchCb);
        } catch (Exception ignored) {
        }
    }

    private static void cancel(ValueAnimator a) {
        if (a != null) a.cancel();
    }

    private void animateOpen(float to) {
        cancel(openA);
        final float from = open, s0 = scroll;
        openA = ValueAnimator.ofFloat(0, 1);
        openA.setDuration(Math.round(460 * Motion.factor));
        openA.setInterpolator(Motion.spring(0.78f));
        openA.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            open = from + (to - from) * f;
            if (to == 0) scroll = s0 * (1 - Math.min(1, f));
            invalidate();
        });
        openA.start();
    }

    private void animateLift(float to) {
        cancel(liftA);
        liftA = ValueAnimator.ofFloat(lift, to);
        liftA.setDuration(Math.round((to == 0 ? 480 : 220) * Motion.factor));
        liftA.setInterpolator(to == 0 ? Motion.spring(0.6f) : Motion.STANDARD);
        liftA.addUpdateListener(a -> {
            lift = (float) a.getAnimatedValue();
            invalidate();
        });
        liftA.start();
    }

    // ---------- misure ----------

    private boolean media() {
        return DotNotifications.mActive && !DotNotifications.mTitle.isEmpty();
    }

    private float cardH() {
        return 70 * dp;
    }

    /** Bordo inferiore della zona delle schede: sopra il sensore, o sopra i pulsanti. */
    private float floor() {
        float H = getHeight();
        return finger > 0 ? Math.min(H - 116 * dp, finger * H - (ROOM) * dp) : H - 128 * dp;
    }

    private float mediaTop() {
        return floor() - (media() ? 88 * dp : 0);
    }

    /** Schede intere nella pila chiusa. */
    private int whole() {
        return media() ? 1 : 2;
    }

    private float listTop() {
        return getHeight() * 0.235f;
    }

    /** Bordo inferiore delle schede (sopra la musica). */
    private float listBottom() {
        return mediaTop() - (media() ? 10 * dp : 0);
    }

    private float fullHeight() {
        return cards.size() * (cardH() + 8 * dp) - 8 * dp;
    }

    private float maxScroll() {
        return Math.max(0, fullHeight() - (listBottom() - listTop()));
    }

    /** Dove sta la scheda i nella pila (e = 0) o nell'elenco aperto (e = 1). */
    private float cardY(int i) {
        float ch = cardH(), gap = 8 * dp, bottom = listBottom();
        int n = cards.size(), w = Math.min(whole(), n), peek = Math.min(2, n - w);
        float base = bottom - peek * 9 * dp - w * ch - (w - 1) * gap;
        float closed = i < w ? base + i * (ch + gap) : base + (w - 1) * (ch + gap) + Math.min(peek, i - w + 1) * 9 * dp;
        float top = Math.max(listTop(), bottom - fullHeight());
        return closed + (top + i * (ch + gap) - scroll - closed) * open;
    }

    // ---------- disegno ----------

    /** Tratto dell'entrata per l'elemento k: gli elementi arrivano uno dopo l'altro. */
    private float stage(int k) {
        float t = (in - k * 0.07f) / 0.62f;
        return t <= 0 ? 0 : t >= 1 ? 1 : Motion.EASE_OUT.getInterpolation(t);
    }

    @Override
    protected void onDraw(Canvas cv) {
        float W = getWidth(), H = getHeight(), gone = 1 - out;
        if (W == 0 || gone <= 0) return;
        background(cv, W, H, gone);
        int save = cv.save();
        if (zoom) cv.scale(1 + out * 0.14f, 1 + out * 0.14f, W / 2f, H * 0.4f);
        float up = Math.min(1, lift);
        clock(cv, W, H, stage(0) * gone * (1 - up * (waiting ? 1 : 0.9f)), up);
        cv.translate(0, -up * H * 0.16f);
        float a = gone * (1 - up);
        for (int i = cards.size() - 1; i >= 0 && !adjust; i--) drawCard(cv, i, W, a);
        if (media() && !adjust) drawMedia(cv, W, a * stage(1));
        cv.restoreToCount(save);
        buttons(cv, W, H, stage(2) * a);
        if (finger > 0) finger(cv, W / 2f, finger * H, stage(1) * gone * (1 - up));
        if (finger > 0) again(cv, W, finger * H + 60 * dp, gone * (1 - up));
        if (adjust) panel(cv, W, H);
        if (waiting && up >= 1) waiting(cv, W, H, gone);
    }

    private void background(Canvas cv, float W, float H, float a) {
        p.setStyle(Paint.Style.FILL);
        if (bg == BLUR || bg == WALL) {
            cover(cv, wall, W, H, a);
            // un velo, più scuro in alto e in basso, fa leggere il testo
            float k = bg == BLUR ? 0.22f : 0;
            int d = th.palette.tone(Palette.N1, 4);
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, 0, 0, H, new int[]{Theme.alpha(d, (0.42f + k * 0.5f) * a), Theme.alpha(d, (0.1f + k) * a), Theme.alpha(d, (0.5f + k * 0.5f) * a)},
                    new float[]{0, 0.52f, 1}, Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, W, H, p);
            p.setShader(null);
            return;
        }
        if (bg == PHOTO) {
            Bitmap b = Photos.get(getContext(), prefs.getString("lockPhoto", ""), Math.round(H * 0.6f), this);
            if (b != null) {
                cover(cv, b, W, H, a);
                p.setShader(new LinearGradient(0, 0, 0, H, new int[]{Theme.alpha(0xFF000000, 0.45f * a), Theme.alpha(0xFF000000, 0.12f * a), Theme.alpha(0xFF000000, 0.5f * a)},
                        new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, W, H, p);
                p.setShader(null);
                return;
            }
        }
        if (back == null) back = mesh();
        rf.set(0, 0, W, H);
        p.setColor(0xFFFFFFFF);
        p.setAlpha(Math.round(255 * a));
        cv.drawBitmap(back, null, rf, p);
        p.setAlpha(255);
    }

    private void cover(Canvas cv, Bitmap b, float W, float H, float a) {
        float k = Math.max(W / b.getWidth(), H / b.getHeight()), w = b.getWidth() * k, h = b.getHeight() * k;
        rf.set((W - w) / 2f, (H - h) / 2f, (W + w) / 2f, (H + h) / 2f);
        p.setColor(0xFFFFFFFF);
        p.setAlpha(Math.round(255 * a));
        cv.drawBitmap(b, null, rf, p);
        p.setAlpha(255);
    }

    /** Tre macchie morbide nei colori del tema, disegnate in piccolo e poi allargate. */
    private Bitmap mesh() {
        int w = 108, h = 240;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Palette q = th.palette;
        boolean l = th.light && bg == THEME;
        c.drawColor(q.tone(Palette.N1, l ? 95 : 8));
        float[][] s = {{0.1f, 0.12f, 1.1f}, {1f, 0.45f, 0.95f}, {0.2f, 0.95f, 1.1f}};
        int[] fam = {Palette.A1, Palette.A3, Palette.A2};
        for (int i = 0; i < 3; i++) {
            int col = q.tone(fam[i], l ? 85 : 32);
            p.setShader(new RadialGradient(s[i][0] * w, s[i][1] * h, s[i][2] * w, col, col & 0xFFFFFF, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
        }
        p.setShader(null);
        return b;
    }

    private float text(Canvas cv, String s, float x, float y, float size, Typeface tf, int color, int align, float maxW) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(color);
        String t = s;
        if (maxW > 0 && p.measureText(t) > maxW) t = android.text.TextUtils.ellipsize(t, new android.text.TextPaint(p), maxW, android.text.TextUtils.TruncateAt.END).toString();
        float w = p.measureText(t);
        cv.drawText(t, align < 0 ? x : align > 0 ? x - w : x - w / 2f, y, p);
        return w;
    }

    private void clock(Canvas cv, float W, float H, float a, float up) {
        if (a <= 0) return;
        float e = Math.max(0, Math.min(1, open)), y0 = -(1 - stage(0)) * 26 * dp - up * H * 0.05f;
        // riga alta: sveglia e batteria ai lati della fotocamera
        float ty = 27 * dp;
        if (!alarm.isEmpty()) {
            Draw.icon(cv, Draw.BELL, 34 * dp, ty, 15 * dp, p, Theme.alpha(sub, a), Theme.alpha(sub, a));
            text(cv, alarm, 46 * dp, ty + 5 * dp, 14 * dp, bold, Theme.alpha(sub, a), -1, 0);
        }
        if (battery >= 0) {
            String s = battery + "%";
            float w = text(cv, s, W - 26 * dp, ty + 5 * dp, 14 * dp, bold, Theme.alpha(charging ? acc : sub, a), 1, 0);
            if (charging) Draw.icon(cv, Draw.BOLT, W - 26 * dp - w - 11 * dp, ty, 15 * dp, p, Theme.alpha(acc, a), Theme.alpha(acc, a));
        }
        // data e meteo
        float dy = H * 0.118f + y0, ds = 19 * dp;
        String w = wCode < 0 ? "" : wTemp + "°";
        p.setTypeface(bold);
        p.setTextSize(ds);
        float dw = p.measureText(date), ww = w.isEmpty() ? 0 : 16 * dp + 22 * dp + p.measureText(w), x = (W - dw - ww) / 2f;
        text(cv, date, x, dy, ds, bold, Theme.alpha(fg, a), -1, 0);
        if (!w.isEmpty()) {
            Draw.icon(cv, Draw.weatherIcon(wCode), x + dw + 16 * dp + 8 * dp, dy - ds * 0.35f, 20 * dp, p, Theme.alpha(fg, a), Theme.alpha(acc, a));
            text(cv, w, x + dw + 16 * dp + 22 * dp, dy, ds, bold, Theme.alpha(fg, a), -1, 0);
        }
        // ora: grande da sola, piccola quando le schede sono aperte
        String[] hm = time.split(":");
        boolean two = clockStyle == 1 && hm.length == 2;
        float small = 58 * dp, one = Math.min(W * 0.29f, 124 * dp);
        if (two) {
            float s = Math.min(W * 0.43f, 184 * dp), k = 1 - Math.min(1, e * 1.8f);
            if (k > 0) {
                text(cv, hm[0], W / 2f, dy + s * 0.88f, s, clockFace, Theme.alpha(fg, a * k), 0, 0);
                text(cv, hm[1], W / 2f, dy + s * 1.68f, s, clockFace, Theme.alpha(acc, a * k), 0, 0);
            }
            if (k < 1) text(cv, time, W / 2f, dy + small * 1.02f, small, clockFace, Theme.alpha(fg, a * (1 - k)), 0, 0);
        } else {
            float s = one + (small - one) * e;
            text(cv, time, W / 2f, dy + s * (0.95f + 0.07f * e), s, clockFace, Theme.alpha(fg, a), 0, 0);
        }
    }

    private void plate(Canvas cv, float l, float t, float r, float b, float rad, float a) {
        rf.set(l, t, r, b);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.alpha(card, a));
        cv.drawRoundRect(rf, rad, rad, p);
    }

    private void drawCard(Canvas cv, int i, float W, float a) {
        Card c = cards.get(i);
        int w = Math.min(whole(), cards.size()), deep = Math.max(0, i - w + 1);
        float ch = cardH(), y = cardY(i), side = 16 * dp, st = stage(1 + Math.min(i, 3));
        float depth = deep * (1 - Math.min(1, Math.max(0, open)));
        if (depth > 2.01f) return;
        a *= st * (1 - c.gone) * (depth > 0 ? 1 - depth * 0.28f : 1);
        // vicino al bordo alto dell'elenco le schede svaniscono invece di finire sull'ora
        if (open > 0.5f) a *= Math.max(0, Math.min(1, (y + ch * 0.7f - listTop()) / (ch * 0.5f)));
        float bottom = listBottom();
        if (open > 0.5f && y + ch > bottom) a *= Math.max(0, Math.min(1, (bottom - y) / ch));
        if (a <= 0.01f) return;
        int save = cv.save();
        float k = 1 - depth * 0.05f;
        cv.translate(c.dx, (1 - st) * 46 * dp);
        cv.scale(k, k, W / 2f, y + ch);
        a *= Math.max(0, 1 - Math.abs(c.dx) / (W * 0.8f));
        plate(cv, side, y, W - side, y + ch, 26 * dp, a);
        float ta = a * Math.max(0, 1 - depth);
        if (ta > 0.01f) {
            float ix = side + 14 * dp, is = 40 * dp, tx = ix + is + 12 * dp, cy = y + ch / 2f;
            if (c.icon != null) {
                rf.set(ix, cy - is / 2f, ix + is, cy + is / 2f);
                p.setColor(0xFFFFFFFF);
                p.setAlpha(Math.round(255 * ta));
                cv.drawBitmap(c.icon, null, rf, p);
                p.setAlpha(255);
            } else {
                p.setColor(Theme.alpha(acc, 0.25f * ta));
                cv.drawCircle(ix + is / 2f, cy, is / 2f, p);
                Draw.icon(cv, Draw.BELL, ix + is / 2f, cy, is * 0.5f, p, Theme.alpha(acc, ta), Theme.alpha(acc, ta));
            }
            float right = W - side - 16 * dp;
            float ww = text(cv, c.when, right, cy - 7 * dp, 12 * dp, th.bodyFace, Theme.alpha(subCard, ta), 1, 0);
            String s = c.text.isEmpty() ? c.count == 1 ? T.t("1 notifica") : c.count + T.t(" notifiche") : c.text;
            text(cv, c.title, tx, cy - 5 * dp, 15 * dp, bold, Theme.alpha(onCard, ta), -1, right - ww - 10 * dp - tx);
            float cw = 0;
            if (c.count > 1 && !c.text.isEmpty()) cw = text(cv, "+" + (c.count - 1), right, cy + 15 * dp, 12 * dp, bold, Theme.alpha(acc, ta), 1, 0) + 8 * dp;
            text(cv, s, tx, cy + 15 * dp, 13.5f * dp, th.bodyFace, Theme.alpha(subCard, ta), -1, right - cw - tx);
        }
        cv.restoreToCount(save);
    }

    private void drawMedia(Canvas cv, float W, float a) {
        if (a <= 0.01f) return;
        float t = mediaTop(), h = 88 * dp, side = 16 * dp, pad = 12 * dp, s = h - pad * 2;
        plate(cv, side, t, W - side, t + h, 30 * dp, a);
        Bitmap art = DotNotifications.mArt;
        rf.set(side + pad, t + pad, side + pad + s, t + pad + s);
        path.reset();
        path.addRoundRect(rf, 18 * dp, 18 * dp, Path.Direction.CW);
        if (art != null && !art.isRecycled()) {
            int save = cv.save();
            cv.clipPath(path);
            int m = Math.min(art.getWidth(), art.getHeight());
            Rect src = new Rect((art.getWidth() - m) / 2, (art.getHeight() - m) / 2, (art.getWidth() + m) / 2, (art.getHeight() + m) / 2);
            p.setColor(0xFFFFFFFF);
            p.setAlpha(Math.round(255 * a));
            cv.drawBitmap(art, src, rf, p);
            p.setAlpha(255);
            cv.restoreToCount(save);
        } else {
            p.setColor(Theme.alpha(acc, 0.25f * a));
            cv.drawPath(path, p);
            Draw.icon(cv, SectionIcons.MUSIC, rf.centerX(), rf.centerY(), s * 0.44f, p, Theme.alpha(acc, a), Theme.alpha(acc, a));
        }
        float cy = t + h / 2f, tx = side + pad + s + 14 * dp, bx = W - side - 30 * dp;
        // pulsante di riproduzione tondo se fermo, più quadrato mentre suona, come in Material
        float pr = 23 * dp, px = bx - 48 * dp;
        rf.set(px - pr, cy - pr, px + pr, cy + pr);
        p.setColor(Theme.alpha(acc, a));
        cv.drawRoundRect(rf, DotNotifications.mPlaying ? 15 * dp : pr, DotNotifications.mPlaying ? 15 * dp : pr, p);
        int on = th.palette.tone(Palette.A1, th.light && bg == THEME ? 100 : 20);
        p.setColor(Theme.alpha(on, a));
        if (DotNotifications.mPlaying) {
            for (int d = -1; d <= 1; d += 2) {
                rf.set(px + d * 5 * dp - 2.2f * dp, cy - 8 * dp, px + d * 5 * dp + 2.2f * dp, cy + 8 * dp);
                cv.drawRoundRect(rf, 2 * dp, 2 * dp, p);
            }
        } else {
            path.reset();
            path.moveTo(px - 4.5f * dp, cy - 7 * dp);
            path.lineTo(px + 7.5f * dp, cy);
            path.lineTo(px - 4.5f * dp, cy + 7 * dp);
            path.close();
            p.setStyle(Paint.Style.FILL_AND_STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(2.4f * dp);
            cv.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        }
        skip(cv, bx, cy, 1, a);
        skip(cv, px - 48 * dp, cy, -1, a);
        float maxW = px - 48 * dp - 20 * dp - tx;
        text(cv, DotNotifications.mTitle, tx, cy - 3 * dp, 15 * dp, bold, Theme.alpha(onCard, a), -1, maxW);
        if (!DotNotifications.mArtist.isEmpty()) text(cv, DotNotifications.mArtist, tx, cy + 16 * dp, 13 * dp, th.bodyFace, Theme.alpha(subCard, a), -1, maxW);
    }

    /** Freccia "brano avanti/indietro": triangolo e barretta arrotondati. */
    private void skip(Canvas cv, float x, float y, int dir, float a) {
        float s = 7.5f * dp;
        path.reset();
        path.moveTo(x - dir * s, y - s);
        path.lineTo(x + dir * s * 0.45f, y);
        path.lineTo(x - dir * s, y + s);
        path.close();
        p.setColor(Theme.alpha(onCard, a));
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeWidth(2.4f * dp);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        cv.drawPath(path, p);
        cv.drawLine(x + dir * s, y - s, x + dir * s, y + s, p);
        p.setStyle(Paint.Style.FILL);
    }

    private float btnY() {
        return getHeight() - 64 * dp;
    }

    private void buttons(Canvas cv, float W, float H, float a) {
        if (a <= 0.01f) return;
        float y = btnY() + (1 - stage(2)) * 30 * dp, r = 27 * dp;
        for (int i = 0; i < 2; i++) {
            if (i == 0 && torchId().isEmpty()) continue;
            boolean on = i == 0 && torch;
            float x = i == 0 ? 54 * dp : W - 54 * dp, k = pressed == i ? 1.12f : 1f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(on ? acc : card, a));
            cv.drawCircle(x, y, r * k, p);
            int c = Theme.alpha(on ? th.palette.tone(Palette.A1, th.light && bg == THEME ? 100 : 20) : onCard, a);
            Draw.icon(cv, i == 0 ? WidgetTile.BULB : SectionIcons.CAMERA, x, y, 24 * dp * k, p, c, c);
        }
        text(cv, T.t("Scorri in su per sbloccare"), W / 2f, y + 4 * dp, 13 * dp, th.bodyFace, Theme.alpha(sub, a), 0, W - 190 * dp);
        p.setColor(Theme.alpha(fg, a * 0.85f));
        rf.set(W / 2f - 56 * dp, H - 13 * dp, W / 2f + 56 * dp, H - 9 * dp);
        cv.drawRoundRect(rf, 2 * dp, 2 * dp, p);
    }

    /** Il sensore non ha letto: si chiede di riappoggiare il dito, senza cambiare schermata. */
    void again() {
        againAt = android.os.SystemClock.uptimeMillis();
        invalidate();
    }

    private void again(Canvas cv, float W, float y, float a) {
        float t = (android.os.SystemClock.uptimeMillis() - againAt) / 1000f;
        if (againAt == 0 || t > 2.6f) return;
        float k = Math.max(0, Math.min(1, Math.min(t / 0.18f, (2.6f - t) / 0.3f)));
        text(cv, T.t("Solleva il dito e riappoggialo"), W / 2f, y, 14 * dp, bold, Theme.alpha(fg, a * k), 0, W - 60 * dp);
        postInvalidateOnAnimation();
    }

    /** Tre punti che respirano uno dopo l'altro; compaiono solo se l'attesa si nota. */
    private void waiting(Canvas cv, float W, float H, float a) {
        long now = android.os.SystemClock.uptimeMillis();
        if (waitAt == 0) waitAt = now;
        float t = (now - waitAt) / 1000f, in = Math.max(0, Math.min(1, (t - 0.1f) / 0.2f));
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {
            float k = Motion.systemOn() ? 0.5f + 0.5f * (float) Math.sin(t * 7 - i * 0.9f) : 0.5f;
            p.setColor(Theme.alpha(i == 1 ? acc : fg, a * in * (0.55f + 0.45f * k)));
            cv.drawCircle(W / 2f + (i - 1) * 22 * dp, H * 0.44f, (4.5f + 2.5f * k) * dp, p);
        }
        text(cv, T.t("Apro il PIN…"), W / 2f, H * 0.44f + 40 * dp, 15 * dp, bold, Theme.alpha(fg, a * in), 0, W - 60 * dp);
        postInvalidateOnAnimation();
    }

    /** Segno dell'impronta: archi concentrici dentro un cerchio tenue. */
    private void finger(Canvas cv, float x, float y, float a) {
        if (a <= 0.01f) return;
        float r = 32 * dp;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.alpha(card, a * 0.8f));
        cv.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.3f * dp);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Theme.alpha(adjust ? acc : onCard, a));
        float[][] arcs = {{4.5f, 150, 240}, {9f, 165, 215}, {13.5f, 185, 170}, {18f, 215, 110}};
        for (float[] c : arcs) {
            float q = c[0] * dp;
            path.reset();
            rf.set(x - q, y - q, x + q, y + q);
            path.addArc(rf, c[1], c[2]);
            // i tre archi interni scendono, come le creste di un'impronta
            if (q < 14 * dp) path.rLineTo(-1.2f * dp, (15 * dp - q) * 0.85f);
            cv.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Regolazione del segno: si trascina ovunque, senza coprirlo col dito, oppure un passo alla volta. */
    private void panel(Canvas cv, float W, float H) {
        float t = panelTop(), l = 24 * dp;
        plate(cv, l, t, W - l, t + 176 * dp, 28 * dp, 1);
        text(cv, T.t("Segno dell'impronta"), W / 2f, t + 32 * dp, 18 * dp, bold, onCard, 0, W - 80 * dp);
        text(cv, T.t("Trascina in un punto qualsiasi, o usa i pulsanti"), W / 2f, t + 56 * dp, 13.5f * dp, th.bodyFace, subCard, 0, W - 80 * dp);
        int on = th.palette.tone(Palette.A1, th.light && bg == THEME ? 100 : 20);
        for (int i = 0; i < 4; i++) {
            float x = panelX(i), y = t + (i < 2 ? 92 : 144) * dp, w = 64 * dp;
            rf.set(x - w, y - 20 * dp, x + w, y + 20 * dp);
            p.setColor(i == 3 ? acc : Theme.alpha(acc, 0.2f));
            cv.drawRoundRect(rf, 20 * dp, 20 * dp, p);
            text(cv, i == 0 ? T.t("Più su") : i == 1 ? T.t("Più giù") : i == 2 ? T.t("Automatica") : T.t("Fatto"), x, y + 5 * dp, 14.5f * dp, bold, i == 3 ? on : onCard, 0, w * 2 - 16 * dp);
        }
    }

    private float panelTop() {
        return getHeight() * 0.34f;
    }

    private float panelX(int i) {
        return getWidth() / 2f + (i % 2 == 0 ? -70 : 70) * dp;
    }

    private void panelTap(float x, float y) {
        for (int i = 0; i < 4; i++) {
            if (Math.abs(x - panelX(i)) > 66 * dp || Math.abs(y - panelTop() - (i < 2 ? 92 : 144) * dp) > 23 * dp) continue;
            if (i == 3) {
                host.done();
                return;
            }
            if (i == 2) {
                finger = spot(getContext());
                prefs.edit().remove("lockY").apply();
            } else moveFinger(finger + (i == 0 ? -2f : 2f) * dp / getHeight());
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            invalidate();
            return;
        }
    }

    private void moveFinger(float y) {
        finger = Math.max(0.5f, Math.min(0.92f, y));
        prefs.edit().putFloat("lockY", finger).apply();
    }

    // ---------- gesti ----------

    private static final int IDLE = 0, UNLOCK = 1, LIST = 2, SIDE = 3, SHADE = 4, RING = 5;
    private int mode, pressed = -1;
    private float x0, y0, s0, o0, f0;
    private Card held;
    private VelocityTracker vt;

    private Card at(float x, float y) {
        float ch = cardH();
        for (int i = 0; i < cards.size(); i++) {
            float t = cardY(i);
            if (y >= t && y <= t + ch && y <= listBottom() && x > 16 * dp && x < getWidth() - 16 * dp) return cards.get(i);
        }
        return null;
    }

    private int button(float x, float y) {
        if (Math.hypot(x - 54 * dp, y - btnY()) < 38 * dp) return 0;
        if (Math.hypot(x - (getWidth() - 54 * dp), y - btnY()) < 38 * dp) return 1;
        return -1;
    }

    /** Tutti i tocchi della schermata. */
    void touch(MotionEvent e) {
        float x = e.getX(), y = e.getY(), H = getHeight(), W = getWidth();
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastDown = android.os.SystemClock.uptimeMillis();
                x0 = x;
                y0 = y;
                s0 = scroll;
                o0 = open;
                cancel(liftA);
                mode = IDLE;
                f0 = finger;
                held = at(x, y);
                pressed = button(x, y);
                invalidate();
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = x - x0, dy = y - y0;
                if (adjust) {
                    if (mode != RING && Math.abs(dy) < slop) return;
                    mode = RING;
                    // il segno segue il dito a metà velocità: più preciso
                    moveFinger(f0 + dy * 0.5f / H);
                    invalidate();
                    return;
                }
                if (mode == IDLE) {
                    if (Math.hypot(dx, dy) < slop) return;
                    pressed = -1;
                    boolean list = cards.size() > whole() || open > 0;
                    if (Math.abs(dx) > Math.abs(dy) * 1.2f && held != null) mode = SIDE;
                    else if (y0 < H * 0.1f && dy > 0) mode = SHADE;
                    // dal fondo si sblocca sempre; più su, se ci sono altre schede, si apre l'elenco
                    else if (list && y0 < H * 0.84f) mode = LIST;
                    else if (dy < 0) mode = UNLOCK;
                    else return;
                }
                if (mode == UNLOCK) lift = Math.max(0, -dy / (H * 0.42f));
                else if (mode == SIDE) held.dx = dx;
                else if (mode == LIST) {
                    cancel(openA);
                    if (o0 < 0.5f) open = Math.max(0, Math.min(1.06f, -dy / (H * 0.22f)));
                    else {
                        float s = s0 - dy;
                        scroll = Math.max(0, Math.min(maxScroll(), s));
                        // in cima, tirando ancora in giù, l'elenco si richiude
                        open = s < 0 ? Math.max(0, 1 + s / (H * 0.3f)) : 1;
                    }
                }
                invalidate();
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    // un tocco rapidissimo può arrivare senza passi intermedi: conta anche l'ultimo punto
                    MotionEvent m = MotionEvent.obtain(e);
                    m.setAction(MotionEvent.ACTION_MOVE);
                    touch(m);
                    m.recycle();
                }
                vt.computeCurrentVelocity(1000);
                float vx = vt.getXVelocity(), vy = vt.getYVelocity();
                vt.recycle();
                vt = null;
                boolean up = e.getActionMasked() == MotionEvent.ACTION_UP;
                int was = mode, btn = pressed;
                mode = IDLE;
                pressed = -1;
                invalidate();
                if (adjust) {
                    if (up && was != RING) panelTap(x, y);
                } else if (was == UNLOCK) {
                    // il sistema può prendersi il gesto partito dal bordo: se si stava già salendo, vale come sblocco
                    if (lift > (up ? 0.22f : 0.05f) || up && vy < -700 * dp) go(null);
                    else animateLift(0);
                } else if (was == SHADE) {
                    if (up && y - y0 > 60 * dp) host.shade();
                } else if (was == LIST) {
                    if (o0 < 0.5f) animateOpen(up && (open > 0.35f || vy < -500 * dp) ? 1 : 0);
                    else if (open < 1) animateOpen(open < 0.75f || vy > 1200 * dp ? 0 : 1);
                    else fling(-vy);
                } else if (was == SIDE) {
                    if (up && held.n.isClearable() && (Math.abs(held.dx) > W * 0.35f || Math.abs(vx) > 900 * dp)) dismiss(held);
                    else slide(held, 0, null);
                } else if (up) tap(x, y, btn);
                held = null;
                break;
            }
            default:
        }
    }

    private void fling(float v) {
        cancel(openA);
        final float from = scroll, to = Math.max(0, Math.min(maxScroll(), scroll + v * 0.22f));
        if (Math.abs(to - from) < 1) return;
        openA = ValueAnimator.ofFloat(from, to);
        openA.setDuration(520);
        openA.setInterpolator(Motion.EASE_OUT);
        openA.addUpdateListener(a -> {
            scroll = (float) a.getAnimatedValue();
            invalidate();
        });
        openA.start();
    }

    private void slide(Card c, float to, Runnable end) {
        ValueAnimator a = ValueAnimator.ofFloat(c.dx, to);
        a.setDuration(to == 0 ? Math.round(420 * Motion.factor) : 180);
        a.setInterpolator(to == 0 ? Motion.spring(0.62f) : Motion.STANDARD);
        a.addUpdateListener(x -> {
            c.dx = (float) x.getAnimatedValue();
            invalidate();
        });
        a.start();
        if (end != null) postDelayed(end, 190);
    }

    private void dismiss(Card c) {
        slide(c, Math.signum(c.dx) * getWidth(), () -> {
            c.gone = 1;
            String pkg = c.n.getPackageName();
            cards.remove(c);
            if (cards.size() <= whole() && open > 0) animateOpen(0);
            scroll = Math.min(scroll, maxScroll());
            invalidate();
            DotNotifications.dismissAll(pkg);
        });
    }

    private void tap(float x, float y, int btn) {
        if (btn == 0 && !torchId().isEmpty()) {
            performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            try {
                ((CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE)).setTorchMode(torchId(), !torch);
            } catch (Exception ignored) {
            }
            return;
        }
        if (btn == 1) {
            host.camera();
            return;
        }
        float mt = mediaTop();
        if (media() && y > mt && y < mt + 88 * dp) {
            float bx = getWidth() - 46 * dp;
            if (x > bx - 24 * dp) DotNotifications.control(3);
            else if (x > bx - 72 * dp) DotNotifications.control(2);
            else if (x > bx - 120 * dp) DotNotifications.control(1);
            return;
        }
        Card c = at(x, y);
        if (c == null) {
            if (open > 0.5f) animateOpen(0);
            return;
        }
        // una scheda che spunta sotto la pila apre l'elenco; le altre aprono la notifica dopo lo sblocco
        if (open < 0.5f && cards.indexOf(c) >= whole()) animateOpen(1);
        else go(c.open);
    }

    private void go(PendingIntent then) {
        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        animateLift(1);
        host.unlock(then);
    }
}
