package it.rex.youlauncher;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Il contenuto della tendina: ora, controlli, musica e notifiche, con i colori e le forme di You Launcher. */
@SuppressLint("ViewConstructor")
final class ShadeView extends FrameLayout {
    interface Host {
        void close();

        /** Trascinata col dito: 1 = aperta, 0 = chiusa. */
        void drag(float p);

        void release(float v, boolean stay);

        boolean perform(int action);

        List<ShadeNote> notes();

        void dismiss(List<ShadeNote> notes);
    }

    private final Host host;
    private final SharedPreferences prefs;
    private final Theme th;
    private final float dp;
    private final ScrollView scroll;
    private final LinearLayout col;
    private final Set<String> openNotes = new HashSet<>();
    private final int dim;
    private int side;
    private boolean full, typing, stale, swiping;
    boolean blurred;
    private float p;
    private TextView clock, status;
    private LinearLayout tiles, notes;
    private FrameLayout media;
    private Slider light, volume;
    private Runnable after;

    ShadeView(Context c, SharedPreferences prefs, Host host, int side) {
        super(c);
        this.host = host;
        this.prefs = prefs;
        this.side = side;
        th = Theme.build(c, prefs);
        Symbols.init(c);
        dp = getResources().getDisplayMetrics().density;
        dim = prefs.getInt("shadeDim", 1);
        setWillNotDraw(false);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false); // con una tastiera fisica Android scurirebbe tutto il pannello
        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        scroll.addView(col, new LayoutParams(-1, -2));
        LayoutParams lp = new LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels, px(480)), -1, Gravity.CENTER_HORIZONTAL);
        addView(scroll, lp);
        pad(barHeight(), px(24));
        col.setOnClickListener(v -> host.close()); // tocco nel vuoto
        setOnApplyWindowInsetsListener((v, in) -> {
            int bottom = in.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 30) bottom = in.getInsets(WindowInsets.Type.ime() | WindowInsets.Type.navigationBars()).bottom;
            pad(barHeight(), bottom + px(16));
            return in;
        });
        build();
    }

    private int barHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : px(24);
    }

    private void pad(int top, int bottom) {
        if (col.getPaddingTop() == top + px(10) && scroll.getPaddingBottom() == bottom) return;
        col.setPadding(px(14), top + px(10), px(14), 0);
        scroll.setPadding(0, 0, 0, bottom);
    }

    // ---------- composizione ----------

    void side(int s) {
        if (s == side) return;
        side = s;
        full = false;
        build();
    }

    private void build() {
        col.removeAllViews();
        col.addView(header(), new LinearLayout.LayoutParams(-1, -2));
        tiles = null;
        notes = null;
        media = null;
        light = volume = null;
        if (side != 1) {
            tiles = vertical();
            col.addView(tiles, below(14));
            fillTiles();
        }
        if (side != 2) {
            media = new FrameLayout(getContext());
            col.addView(media, below(0));
            fillMedia();
            notes = vertical();
            col.addView(notes, below(0));
            fillNotes();
        }
        progress(p);
    }

    private View header() {
        LinearLayout h = new LinearLayout(getContext());
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(px(6), 0, 0, 0);
        LinearLayout t = vertical();
        clock = one(text("", th.titleFace, 40, th.onTile));
        clock.setIncludeFontPadding(false);
        status = text("", th.labelFace, 13, th.sub);
        t.addView(clock);
        t.addView(status);
        h.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (prefs.getInt("shadeSplit", 0) != 0) {
            LinearLayout sw = new LinearLayout(getContext());
            sw.setBackground(shape(th.surfaceHigh, 24));
            sw.addView(half(0xe7f5, 1, T.t("Notifiche")), new LinearLayout.LayoutParams(px(48), px(48)));
            sw.addView(half(0xe429, 2, T.t("Controlli")), new LinearLayout.LayoutParams(px(48), px(48)));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
            l.rightMargin = px(8);
            h.addView(sw, l);
        }
        h.addView(round(0xe8b8, T.t("Impostazioni"), () -> closeThen(() -> ShadeTiles.start(getContext(), new Intent(Settings.ACTION_SETTINGS)))),
                new LinearLayout.LayoutParams(px(48), px(48)));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(48), px(48));
        l.leftMargin = px(8);
        h.addView(round(0xf8c7, T.t("Spegni o riavvia"), () -> closeThen(() -> host.perform(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG))), l);
        time();
        return h;
    }

    private View half(int icon, int which, String name) {
        boolean on = side == which;
        Glyph g = new Glyph(icon, on ? th.onAccent : th.sub, 22, on);
        g.setBackground(ripple(on ? th.accent : 0, 24));
        g.setContentDescription(name);
        g.setOnClickListener(v -> {
            tick(v);
            side(which);
        });
        return g;
    }

    private View round(int icon, String name, Runnable r) {
        Glyph g = new Glyph(icon, th.onTile, 22, false);
        g.setBackground(ripple(th.surfaceHigh, 24));
        g.setContentDescription(name);
        g.setOnClickListener(v -> {
            tick(v);
            r.run();
        });
        Press.on(g, g);
        return g;
    }

    private final Runnable time = this::time;

    private void time() {
        long now = System.currentTimeMillis();
        boolean h24 = prefs.getBoolean("h24", android.text.format.DateFormat.is24HourFormat(getContext()));
        clock.setText(new java.text.SimpleDateFormat(h24 ? "HH:mm" : "h:mm", T.loc()).format(new Date(now)));
        String day = new java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(T.loc(), "EEEEdMMMM"),
                T.loc()).format(new Date(now));
        day = day.substring(0, 1).toUpperCase(T.loc()) + day.substring(1);
        BatteryManager bm = (BatteryManager) getContext().getSystemService(Context.BATTERY_SERVICE);
        int b = bm == null ? 0 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        status.setText(b > 0 && b <= 100 ? day + "  ·  " + b + "%" : day);
        removeCallbacks(time);
        postDelayed(time, 60000 - now % 60000 + 50);
    }

    // ---------- controlli ----------

    private void fillTiles() {
        if (tiles == null) return;
        tiles.removeAllViews();
        final List<ShadeTiles.Tile> all = ShadeTiles.chosen(prefs);
        final boolean open = full || side == 2;
        int big = Math.min(4, all.size());
        for (int i = 0; i < big; i += 2) {
            LinearLayout r = new LinearLayout(getContext());
            for (int k = i; k < i + 2; k++) {
                View v = k < big ? wide(all.get(k)) : new View(getContext());
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, px(64), 1f);
                if (k > i) l.leftMargin = px(8);
                r.addView(v, l);
            }
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) l.topMargin = px(8);
            tiles.addView(r, l);
        }
        int n = all.size() - big, cols = 5, shown = open ? n : Math.min(n, cols);
        for (int i = 0; i < shown; i += cols) {
            LinearLayout r = new LinearLayout(getContext());
            for (int k = i; k < i + cols; k++) {
                View v = k < shown ? small(all.get(big + k), open) : new View(getContext());
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, open ? -2 : px(56), 1f);
                if (k > i) l.leftMargin = px(8);
                r.addView(v, l);
            }
            tiles.addView(r, below(i == 0 ? 8 : 12));
        }
        light = new Slider(ShadeTiles.fromBright(brightness()), 0xe518, T.t("Luminosità"), auto()) {
            @Override
            void moved(float v, boolean end) {
                setBrightness(v);
            }

            @Override
            void icon() {
                if (!ShadeTiles.canWrite(getContext(), env)) return;
                Settings.System.putInt(getContext().getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, auto() ? 0 : 1);
                mark(auto());
                Toast.makeText(getContext(), auto() ? T.t("Luminosità automatica") : T.t("Luminosità manuale"), Toast.LENGTH_SHORT).show();
            }
        };
        tiles.addView(light, below(12, px(52)));
        if (open) {
            final AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            final int max = am == null ? 1 : Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            float now = am == null ? 0.5f : am.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max;
            volume = new Slider(now, now == 0 ? 0xe04f : 0xe050, T.t("Volume multimediale"), false) {
                private float before = now > 0 ? now : 0.4f;

                @Override
                void moved(float v, boolean end) {
                    if (am != null) am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * max), 0);
                    glyph(v == 0 ? 0xe04f : 0xe050);
                    if (end && v > 0) before = v;
                }

                @Override
                void icon() {
                    set(value > 0 ? 0 : before);
                    moved(value, false);
                }
            };
            tiles.addView(volume, below(8, px(52)));
        }
        if (side == 0) {
            Glyph g = new Glyph(open ? 0xe5ce : 0xe5cf, th.sub, 24, false);
            g.setContentDescription(open ? T.t("Meno controlli") : T.t("Altri controlli"));
            g.setBackground(ripple(0, 16));
            g.setOnClickListener(v -> {
                tick(v);
                full = !full;
                fillTiles();
                enter(tiles, big > 0 ? 2 : 0);
            });
            tiles.addView(g, below(0, px(36)));
        }
    }

    /** Le righe comparse da poco scendono al loro posto con una molla. */
    private void enter(ViewGroup g, int from) {
        for (int i = from; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(-px(18));
            Move.of(v).spring(420f, 0.8f).to(1f, 0, 0, 1f).start();
        }
    }

    private final ShadeTiles.Env env = new ShadeTiles.Env() {
        @Override
        public boolean perform(int action) {
            return host.perform(action);
        }

        @Override
        public void closeThen(Runnable r) {
            ShadeView.this.closeThen(r);
        }

        @Override
        public void toast(String s) {
            Toast.makeText(getContext(), s, Toast.LENGTH_SHORT).show();
        }
    };

    private void tap(View v, ShadeTiles.Tile t) {
        tick(v);
        if (ShadeTiles.tap(getContext(), t, env)) v.postDelayed(this::paintTiles, 120);
    }

    private boolean hold(ShadeTiles.Tile t) {
        closeThen(() -> ShadeTiles.start(getContext(), ShadeTiles.page(t.id)));
        return true;
    }

    private void paintTiles() {
        if (tiles != null) paint(tiles);
    }

    private void paint(View v) {
        if (v.getTag() instanceof Runnable) ((Runnable) v.getTag()).run();
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) paint(((ViewGroup) v).getChildAt(i));
    }

    /** Controllo largo: icona, nome e stato. Acceso cambia colore e diventa più squadrato, come in Material 3. */
    private View wide(ShadeTiles.Tile t) {
        LinearLayout r = new LinearLayout(getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(8), 0, px(12), 0);
        Glyph g = new Glyph(t.icon, th.onTile, 24, true);
        r.addView(g, new LinearLayout.LayoutParams(px(48), px(48)));
        LinearLayout x = vertical();
        x.setPadding(px(10), 0, 0, 0);
        TextView a = text(t.name, th.labelFace, 15, th.onTile), b = text("", th.bodyFace, 12, th.sub);
        one(a);
        one(b);
        x.addView(a);
        x.addView(b);
        r.addView(x, new LinearLayout.LayoutParams(0, -2, 1f));
        Runnable paint = () -> {
            boolean on = ShadeTiles.on(getContext(), t.id);
            int fg = on ? th.onAccent : th.onTile;
            r.setBackground(ripple(on ? th.accent : tileColor(), on ? 22 : 32));
            g.setBackground(shape(on ? Theme.alpha(th.onAccent, 0.16f) : Theme.alpha(th.onTile, 0.08f), on ? 16 : 24));
            g.set(ShadeTiles.icon(getContext(), t), fg);
            a.setTextColor(fg);
            b.setTextColor(on ? Theme.alpha(th.onAccent, 0.82f) : th.sub);
            b.setText(ShadeTiles.state(getContext(), t));
            r.setContentDescription(t.name + ", " + b.getText());
        };
        paint.run();
        r.setTag(paint);
        r.setOnClickListener(v -> tap(v, t));
        r.setOnLongClickListener(v -> hold(t));
        Press.on(r, r);
        return r;
    }

    private View small(ShadeTiles.Tile t, boolean name) {
        LinearLayout r = vertical();
        r.setGravity(Gravity.CENTER_HORIZONTAL);
        Glyph g = new Glyph(t.icon, th.onTile, 24, true);
        r.addView(g, new LinearLayout.LayoutParams(-1, px(56)));
        if (name) {
            TextView a = text(t.name, th.bodyFace, 11, th.sub);
            a.setGravity(Gravity.CENTER_HORIZONTAL);
            a.setMaxLines(2);
            a.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
            l.topMargin = px(4);
            r.addView(a, l);
        }
        Runnable paint = () -> {
            boolean on = ShadeTiles.on(getContext(), t.id);
            g.setBackground(ripple(on ? th.accent : tileColor(), on ? 18 : 28));
            g.set(ShadeTiles.icon(getContext(), t), on ? th.onAccent : th.onTile);
            r.setContentDescription(t.name + ", " + ShadeTiles.state(getContext(), t));
        };
        paint.run();
        r.setTag(paint);
        r.setOnClickListener(v -> tap(v, t));
        r.setOnLongClickListener(v -> hold(t));
        Press.on(r, g);
        return r;
    }

    private int brightness() {
        return Settings.System.getInt(getContext().getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
    }

    private boolean auto() {
        return Settings.System.getInt(getContext().getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1;
    }

    private void setBrightness(float v) {
        if (!ShadeTiles.canWrite(getContext(), env)) return;
        Settings.System.putInt(getContext().getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, ShadeTiles.toBright(v));
    }

    // ---------- musica ----------

    void mediaChanged() {
        fillMedia();
    }

    private void fillMedia() {
        if (media == null) return;
        media.removeAllViews();
        LinearLayout.LayoutParams ml = (LinearLayout.LayoutParams) media.getLayoutParams();
        boolean show = DotNotifications.mActive && !DotNotifications.mTitle.isEmpty();
        ml.topMargin = show ? px(12) : 0;
        media.setLayoutParams(ml);
        if (!show) return;
        LinearLayout r = new LinearLayout(getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(12), px(12), px(8), px(12));
        r.setBackground(ripple(card(th.secondaryContainer), 28));
        Bitmap art = DotNotifications.mArt;
        View cover = art != null ? picture(art, 18) : new Glyph(0xe405, th.onSecondaryContainer, 28, true);
        if (art == null) cover.setBackground(shape(Theme.alpha(th.onSecondaryContainer, 0.1f), 18));
        r.addView(cover, new LinearLayout.LayoutParams(px(60), px(60)));
        LinearLayout x = vertical();
        x.setPadding(px(12), 0, px(4), 0);
        x.addView(one(text(DotNotifications.mTitle, th.labelFace, 15, th.onSecondaryContainer)));
        x.addView(one(text(DotNotifications.mArtist, th.bodyFace, 13, Theme.alpha(th.onSecondaryContainer, 0.8f))));
        r.addView(x, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(key(0xe045, 1, T.t("Precedente")), new LinearLayout.LayoutParams(px(44), px(48)));
        r.addView(key(DotNotifications.mPlaying ? 0xe034 : 0xe037, 2, DotNotifications.mPlaying ? T.t("Pausa") : T.t("Riproduci")),
                new LinearLayout.LayoutParams(px(52), px(52)));
        r.addView(key(0xe044, 3, T.t("Successivo")), new LinearLayout.LayoutParams(px(44), px(48)));
        r.setOnClickListener(v -> {
            Intent i = getContext().getPackageManager().getLaunchIntentForPackage(DotNotifications.mPkg);
            if (i != null) closeThen(() -> ShadeTiles.start(getContext(), i));
        });
        media.addView(r, new LayoutParams(-1, -2));
    }

    private View key(int icon, int what, String name) {
        boolean main = what == 2;
        Glyph g = new Glyph(icon, main ? th.onAccent : th.onSecondaryContainer, 26, true);
        g.setBackground(ripple(main ? th.accent : 0, main ? DotNotifications.mPlaying ? 18 : 26 : 22));
        g.setContentDescription(name);
        g.setOnClickListener(v -> {
            tick(v);
            DotNotifications.control(what);
        });
        Press.on(g, g);
        return g;
    }

    // ---------- notifiche ----------

    /** Nuove notifiche: se si sta scrivendo o trascinando si aspetta la fine, per non togliere il testo da sotto le dita. */
    void notesChanged() {
        if (typing || swiping) stale = true;
        else {
            stale = false;
            fillNotes();
        }
    }

    private void fillNotes() {
        if (notes == null) return;
        notes.removeAllViews();
        if (!DotNotifications.active() && host.notes().isEmpty()) {
            notes.addView(empty(T.t("Serve l'accesso alle notifiche"), T.t("Tocca per attivarlo"),
                    () -> closeThen(() -> ShadeTiles.start(getContext(), new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))), below(12));
            return;
        }
        final List<List<ShadeNote>> gs = ShadeNote.groups(host.notes());
        boolean clear = false, quiet = false;
        for (List<ShadeNote> g : gs) {
            if (g.get(0).silent && !quiet) {
                quiet = true;
                TextView t = text(T.t("Silenziose"), th.labelFace, 13, th.sub);
                t.setPadding(px(14), px(16), 0, 0);
                notes.addView(t);
            }
            for (ShadeNote n : g) clear |= n.clearable;
            notes.addView(group(g), below(8));
        }
        if (gs.isEmpty()) notes.addView(empty(T.t("Nessuna notifica"), "", host::close), below(12));
        if (clear) {
            LinearLayout r = new LinearLayout(getContext());
            r.setGravity(Gravity.CENTER);
            TextView b = chip(T.t("Cancella tutto"), th.surfaceHigh, th.onTile);
            b.setOnClickListener(v -> {
                tick(v);
                clearAll(gs);
            });
            r.addView(b, new LinearLayout.LayoutParams(-2, px(44)));
            notes.addView(r, below(14));
        }
    }

    private View empty(String a, String b, Runnable r) {
        LinearLayout x = vertical();
        x.setGravity(Gravity.CENTER);
        x.setPadding(px(16), px(26), px(16), px(26));
        x.setBackground(ripple(card(th.tile), 28));
        TextView t = text(a, th.labelFace, 15, th.onTile);
        t.setGravity(Gravity.CENTER);
        x.addView(t);
        if (!b.isEmpty()) {
            TextView u = text(b, th.bodyFace, 13, th.sub);
            u.setGravity(Gravity.CENTER);
            x.addView(u);
        }
        x.setOnClickListener(v -> r.run());
        return x;
    }

    /** Escono una dopo l'altra, poi si cancellano davvero. */
    private void clearAll(List<List<ShadeNote>> gs) {
        final java.util.ArrayList<ShadeNote> gone = new java.util.ArrayList<>();
        for (List<ShadeNote> g : gs) for (ShadeNote n : g) if (n.clearable) gone.add(n);
        swiping = true;
        int k = 0;
        for (int i = 0; i < notes.getChildCount(); i++) {
            final View v = notes.getChildAt(i);
            if (!(v instanceof Swipe) || !((Swipe) v).can) continue;
            v.postDelayed(() -> Move.of(v).spring(300f, 1f).to(0f, getWidth(), 0, 1f).start(), 40L * k++);
        }
        postDelayed(() -> {
            swiping = false;
            host.dismiss(gone);
            boolean left = false;
            for (List<ShadeNote> g : gs) for (ShadeNote n : g) left |= !n.clearable;
            if (!left && side != 2) host.close();
        }, 260 + 40L * k);
    }

    private View group(List<ShadeNote> g) {
        final ShadeNote first = g.get(0);
        final String gk = "g:" + first.pkg + first.silent;
        final boolean all = g.size() == 1 || openNotes.contains(gk);
        LinearLayout box = vertical();
        box.setBackground(shape(card(th.tile), 28));
        box.setClipToOutline(true);
        int max = all ? g.size() : 1;
        for (int i = 0; i < max; i++) {
            if (i > 0) {
                View line = new View(getContext());
                line.setBackgroundColor(Theme.alpha(th.outline, 0.22f));
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, Math.max(1, px(1)));
                l.leftMargin = px(66);
                l.rightMargin = px(16);
                box.addView(line, l);
            }
            View one = note(g.get(i), i == 0, g.size() == 1 || all && i == 0);
            if (g.size() > 1 && i == max - 1) one.setPadding(px(14), px(12), px(14), px(2));
            box.addView(one);
        }
        if (g.size() > 1) {
            int more = g.size() - 1;
            TextView t = text(all ? T.t("Mostra meno") : more == 1 ? T.t("Un'altra") : T.t("Altre ") + more, th.labelFace, 13, th.accentText);
            t.setPadding(px(66), px(4), px(16), px(14));
            t.setBackground(ripple(0, 0));
            t.setOnClickListener(v -> {
                tick(v);
                if (!openNotes.remove(gk)) openNotes.add(gk);
                fillNotes();
            });
            box.addView(t);
        }
        boolean can = false;
        for (ShadeNote n : g) can |= n.clearable;
        Swipe s = new Swipe(can, () -> host.dismiss(g));
        s.addView(box, new LayoutParams(-1, -2));
        return s;
    }

    private View note(ShadeNote n, boolean head, boolean acts) {
        final boolean open = openNotes.contains(n.key);
        LinearLayout v = vertical();
        v.setPadding(px(14), px(12), px(14), px(12));
        LinearLayout r = new LinearLayout(getContext());
        r.setGravity(Gravity.TOP);
        View ic;
        if (!head) ic = new View(getContext());
        else if (n.small == null) ic = new Glyph(0xe7f5, th.onAccent, 22, true); // icona di un pacchetto che non si può leggere
        else {
            ImageView iv = new ImageView(getContext());
            iv.setPadding(px(9), px(9), px(9), px(9));
            iv.setImageDrawable(n.small);
            iv.setImageTintList(ColorStateList.valueOf(th.onAccent));
            ic = iv;
        }
        if (head) ic.setBackground(shape(th.accent, 20));
        r.addView(ic, new LinearLayout.LayoutParams(px(40), head ? px(40) : 1));
        LinearLayout x = vertical();
        x.setPadding(px(12), 0, 0, 0);
        String when = n.chrono ? "" : ShadeNote.ago(n.when, System.currentTimeMillis());
        TextView top = one(text(head ? n.app + (when.isEmpty() ? "" : "  ·  " + when) : when, th.bodyFace, 12, th.sub));
        x.addView(top);
        if (!n.title.isEmpty()) x.addView(one(text(n.title, th.labelFace, 15, th.onTile)));
        if (!n.text.isEmpty()) {
            TextView t = text(open ? n.big : n.text, th.bodyFace, 14, th.sub);
            t.setMaxLines(open ? 14 : 2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            x.addView(t);
        }
        if (n.bar) x.addView(new Bar(n.part, n.busy), below(8, px(6)));
        r.addView(x, new LinearLayout.LayoutParams(0, -2, 1f));
        if (n.large != null) {
            Bitmap b = bitmap(n.large, px(40));
            if (b != null) {
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(40), px(40));
                l.leftMargin = px(10);
                r.addView(picture(b, 14), l);
            }
        }
        boolean more = n.big.length() > n.text.length() || n.picture != null || n.actions.length > 0 && !acts || n.text.length() > 80;
        if (more) {
            Glyph g = new Glyph(open ? 0xe5ce : 0xe5cf, th.sub, 20, false);
            g.setBackground(ripple(Theme.alpha(th.onTile, 0.06f), 14));
            g.setContentDescription(open ? T.t("Riduci") : T.t("Espandi"));
            g.setOnClickListener(k -> {
                tick(k);
                if (!openNotes.remove(n.key)) openNotes.add(n.key);
                fillNotes();
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(36), px(28));
            l.leftMargin = px(8);
            r.addView(g, l);
        }
        v.addView(r);
        if (open && n.picture != null) {
            View im = picture(n.picture, 18);
            int w = Math.min(getResources().getDisplayMetrics().widthPixels, px(480)) - px(28 + 28 + 52);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1,
                    Math.min(px(220), Math.round(w * n.picture.getHeight() / (float) Math.max(1, n.picture.getWidth()))));
            l.leftMargin = px(52);
            l.topMargin = px(10);
            v.addView(im, l);
        }
        if ((acts || open) && n.actions.length > 0) v.addView(actions(n, v));
        v.setBackground(ripple(0, 0));
        v.setOnClickListener(k -> closeThen(() -> {
            if (!ShadeNote.fire(getContext(), n.open)) {
                Intent i = n.open == null ? getContext().getPackageManager().getLaunchIntentForPackage(n.pkg) : null;
                if (i != null) ShadeTiles.start(getContext(), i);
            }
            if (n.autoCancel && n.clearable) host.dismiss(java.util.Collections.singletonList(n));
        }));
        v.setOnLongClickListener(k -> {
            closeThen(() -> ShadeTiles.start(getContext(), new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, n.pkg)));
            return true;
        });
        return v;
    }

    private View actions(ShadeNote n, LinearLayout card) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(getContext());
        r.setPadding(px(52), px(10), 0, 0);
        for (final Notification.Action a : n.actions) {
            if (a == null || a.title == null) continue;
            final boolean reply = ShadeNote.replies(a);
            TextView b = chip(a.title.toString(), reply ? th.secondaryContainer : Theme.alpha(th.onTile, 0.08f), reply ? th.onSecondaryContainer : th.onTile);
            b.setOnClickListener(v -> {
                tick(v);
                if (reply) answer(card, a);
                else ShadeNote.fire(getContext(), a.actionIntent);
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, px(40));
            l.rightMargin = px(8);
            r.addView(b, l);
        }
        hs.addView(r);
        return hs;
    }

    /** Riga per rispondere senza aprire l'app. */
    private void answer(LinearLayout card, Notification.Action a) {
        if (typing) return;
        typing = true;
        LinearLayout r = new LinearLayout(getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        final EditText e = new EditText(getContext());
        e.setHint(a.title);
        e.setHintTextColor(th.sub);
        e.setTextColor(th.onTile);
        e.setTypeface(th.bodyFace);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        e.setMaxLines(4);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setImeOptions(EditorInfo.IME_ACTION_SEND);
        e.setPadding(px(16), px(10), px(16), px(10));
        e.setBackground(shape(th.surfaceHigh, 22));
        r.addView(e, new LinearLayout.LayoutParams(0, -2, 1f));
        Glyph send = new Glyph(0xe163, th.onAccent, 22, true);
        send.setBackground(ripple(th.accent, 22));
        send.setContentDescription(T.t("Invia"));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(44), px(44));
        l.leftMargin = px(8);
        r.addView(send, l);
        final Runnable go = () -> {
            if (e.getText().toString().trim().isEmpty()) return;
            boolean ok = DotNotifications.reply(getContext(), a, e.getText().toString());
            if (!ok) Toast.makeText(getContext(), T.t("Risposta non inviata: apri l'app"), Toast.LENGTH_SHORT).show();
            endTyping();
        };
        send.setOnClickListener(v -> go.run());
        e.setOnEditorActionListener((v, id, ev) -> {
            go.run();
            return true;
        });
        LinearLayout.LayoutParams rl = below(10);
        card.addView(r, rl);
        e.requestFocus();
        e.postDelayed(() -> {
            InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(e, 0);
        }, 80);
    }

    private void endTyping() {
        InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
        typing = false;
        requestFocus();
        fillNotes();
    }

    // ---------- movimento ----------

    /** 0 chiusa, 1 aperta: le schede scendono una dopo l'altra e il velo si riempie. */
    void progress(float v) {
        p = v;
        for (int i = 0; i < col.getChildCount(); i++) {
            View c = col.getChildAt(i);
            float in = Math.max(0f, Math.min(1f, v * 1.5f - 0.12f * i));
            // chi sta più in alto parte da più lontano: scendendo le schede si raccolgono e non si coprono mai
            c.setTranslationY((v - 1f) * px(Math.max(30, 96 - 15 * i)));
            c.setAlpha(in);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float[] with = {th.light ? 0.62f : 0.45f, th.light ? 0.84f : 0.68f, 0.97f}, without = {0.86f, 0.92f, 1f};
        int d = Math.max(0, Math.min(2, dim));
        c.drawColor(Theme.alpha(0xFF000000 | th.bg, (blurred ? with : without)[d] * Math.max(0f, Math.min(1f, p * 1.25f))));
    }

    private Object back;

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (Build.VERSION.SDK_INT >= 33) {
            android.window.OnBackInvokedDispatcher d = findOnBackInvokedDispatcher();
            if (d != null) {
                android.window.OnBackInvokedCallback cb = this::goBack;
                d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
                back = cb;
            }
        }
    }

    private void goBack() {
        if (typing) endTyping();
        else host.close();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) goBack();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** Aperta: da qui in poi si può toccare. */
    void opened() {
        ShadeTiles.watch(getContext(), this::paintTiles);
        requestFocus();
    }

    void closing() {
        if (typing) {
            InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
        }
    }

    /** Tolta dallo schermo. */
    void gone() {
        ShadeTiles.unwatch();
        removeCallbacks(time);
        Runnable r = after;
        after = null;
        if (r != null) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r, 60);
    }

    /** Chiude e, quando non c'è più, esegue (una pagina nuova o uno screenshot non devono trovarla davanti). */
    private void closeThen(Runnable r) {
        after = r;
        host.close();
    }

    private float x0, y0;
    private boolean pulling;
    private VelocityTracker vt;

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getX();
                y0 = e.getY();
                pulling = false;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                break;
            case MotionEvent.ACTION_MOVE:
                if (vt != null) vt.addMovement(e);
                float up = y0 - e.getY();
                boolean end = !scroll.canScrollVertically(1) || y0 > getHeight() - px(40);
                if (!swiping && !typing && end && up > ViewConfiguration.get(getContext()).getScaledTouchSlop() * 1.5f && up > Math.abs(e.getX() - x0) * 1.2f) {
                    y0 = e.getY();
                    pulling = true;
                    return true;
                }
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    @SuppressLint("ClickableViewAccessibility") // il tocco nel vuoto è già un clic della colonna
    public boolean onTouchEvent(MotionEvent e) {
        if (!pulling) return super.onTouchEvent(e);
        if (vt != null) vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                host.drag(Math.min(1f, 1f + (e.getY() - y0) / px(420)));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                pulling = false;
                float v = 0;
                if (vt != null) {
                    vt.computeCurrentVelocity(1000);
                    v = vt.getYVelocity();
                    vt.recycle();
                    vt = null;
                }
                host.release(v, e.getActionMasked() == MotionEvent.ACTION_CANCEL || v > px(100) || v > -px(300) && p > 0.72f);
                break;
            default:
                break;
        }
        return true;
    }

    /** Scheda che si butta via di lato; se non si può cancellare resiste e torna. */
    private final class Swipe extends FrameLayout {
        final boolean can;
        private final Runnable gone;
        private float sx, sy, from;
        private boolean on;
        private VelocityTracker tr;

        Swipe(boolean can, Runnable gone) {
            super(ShadeView.this.getContext());
            this.can = can;
            this.gone = gone;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                sx = e.getRawX();
                sy = e.getRawY();
                on = false;
                if (tr != null) tr.recycle();
                tr = VelocityTracker.obtain();
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && !typing) {
                float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                if (Math.abs(dx) > ViewConfiguration.get(getContext()).getScaledTouchSlop() && Math.abs(dx) > Math.abs(dy) * 1.4f && !overActions(e)) {
                    on = swiping = true;
                    Move.stop(this);
                    from = getTranslationX() - dx;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
            }
            return false;
        }

        /** I tasti di una notifica possono scorrere: lì il gesto è loro. */
        private boolean overActions(MotionEvent e) {
            return scrolls(this, e.getRawX(), e.getRawY(), e.getRawX() < sx ? 1 : -1);
        }

        private boolean scrolls(View v, float x, float y, int dir) {
            if (v instanceof android.widget.HorizontalScrollView) {
                int[] l = new int[2];
                v.getLocationOnScreen(l);
                return y >= l[1] && y < l[1] + v.getHeight() && v.canScrollHorizontally(dir);
            }
            if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (scrolls(((ViewGroup) v).getChildAt(i), x, y, dir)) return true;
            return false;
        }

        @Override
        @SuppressLint("ClickableViewAccessibility")
        public boolean onTouchEvent(MotionEvent e) {
            if (!on) return false;
            MotionEvent raw = MotionEvent.obtain(e);
            raw.setLocation(e.getRawX(), e.getRawY()); // la scheda si sposta: la velocità va presa sullo schermo
            tr.addMovement(raw);
            raw.recycle();
            float w = Math.max(1, getWidth());
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    float d = from + e.getRawX() - sx;
                    setTranslationX(can ? d : Spring.rubber(d, w * 0.3f));
                    if (can) setAlpha(1f - 0.6f * Math.min(1f, Math.abs(d) / w));
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    on = false;
                    tr.computeCurrentVelocity(1000);
                    float v = tr.getXVelocity(), x = getTranslationX();
                    boolean away = can && e.getActionMasked() == MotionEvent.ACTION_UP
                            && (Math.abs(x) > w * 0.45f || Math.abs(v) > px(500) && Math.signum(v) == Math.signum(x));
                    if (away) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        Move.of(this).spring(320f, 1f).to(0f, Math.signum(x) * w * 1.1f, 0, 1f).velocity(v, 0).withEndAction(this::collapse).start();
                    } else {
                        Move.of(this).spring(420f, 0.72f).to(1f, 0, 0, 1f).velocity(v, 0).withEndAction(ShadeView.this::settled).start();
                    }
                    break;
                default:
                    break;
            }
            return true;
        }

        /** Lo spazio si chiude con una molla, poi la notifica viene cancellata davvero. */
        private void collapse() {
            final int h = getHeight();
            final ViewGroup.LayoutParams l = getLayoutParams();
            Spring s = new Spring(x -> {
                l.height = Math.max(0, Math.round(x));
                setLayoutParams(l);
            });
            s.tune(420f, 1f, 1f);
            s.value = h;
            s.to(0, () -> {
                swiping = false;
                gone.run();
                notesChanged();
            });
        }
    }

    private void settled() {
        swiping = false;
        if (stale) notesChanged();
    }

    // ---------- mattoni ----------

    /** Un simbolo centrato. */
    private final class Glyph extends View {
        private int icon, color;
        private final float size;
        private final boolean fill;
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

        Glyph(int icon, int color, float size, boolean fill) {
            super(ShadeView.this.getContext());
            this.icon = icon;
            this.color = color;
            this.size = size;
            this.fill = fill;
        }

        void set(int icon, int color) {
            this.icon = icon;
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            Symbols.draw(c, icon, getWidth() / 2f, getHeight() / 2f, size * dp, pt, color, fill);
        }
    }

    /** Cursore di Material 3 Expressive: traccia spessa, stanghetta che si stringe sotto il dito, icona dentro. */
    private abstract class Slider extends View {
        float value;
        private int icon;
        private boolean mark, held, active;
        private float dx, dy, start;
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Slider(float value, int icon, String name, boolean mark) {
            super(ShadeView.this.getContext());
            this.value = value;
            this.icon = icon;
            this.mark = mark;
            setContentDescription(name);
            setFocusable(true);
        }

        abstract void moved(float v, boolean end);

        abstract void icon();

        void set(float v) {
            value = Math.max(0f, Math.min(1f, v));
            invalidate();
        }

        void mark(boolean on) {
            mark = on;
            invalidate();
        }

        void glyph(int i) {
            icon = i;
            invalidate();
        }

        @Override
        @SuppressLint("ClickableViewAccessibility")
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dx = e.getX();
                    dy = e.getY();
                    start = value;
                    held = true;
                    active = false;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!active && Math.abs(e.getX() - dx) > px(4) && Math.abs(e.getX() - dx) > Math.abs(e.getY() - dy)) {
                        active = true;
                        dx = e.getX();
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (active) {
                        float old = value;
                        set(start + (e.getX() - dx) / Math.max(1, getWidth() - px(12)));
                        if (value != old) moved(value, false);
                        if ((value == 0 || value == 1) && old != value) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (active) moved(value, true);
                    else if (dx < getHeight()) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        icon();
                    } else {
                        set((e.getX() - px(6)) / Math.max(1, getWidth() - px(12)));
                        moved(value, true);
                    }
                    held = false;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    held = false;
                    invalidate();
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo i) {
            super.onInitializeAccessibilityNodeInfo(i);
            i.setClassName(android.widget.SeekBar.class.getName());
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), t = 4 * dp, gap = 5 * dp, R = 16 * dp, in = 4 * dp;
            float x = 6 * dp + (w - 12 * dp) * value;
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(tileColor());
            r.set(x + gap, t, w, h - t);
            if (r.width() > 1) bar(c, in, R);
            pt.setColor(th.accent);
            r.set(0, t, x - gap, h - t);
            if (r.width() > in) bar(c, R, in);
            float s = (held ? 1.4f : 2.4f) * dp;
            r.set(x - s, 0, x + s, h);
            c.drawRoundRect(r, s, s, pt);
            // l'icona resta a sinistra: cambia colore quando la traccia piena non la copre più
            boolean over = x - gap > h * 0.85f;
            Symbols.draw(c, icon, h * 0.5f + (over ? 0 : Math.max(0, x + gap - h * 0.2f)), h / 2f, 24 * dp, pt, over ? th.onAccent : th.onTile, true);
            if (mark && x < w - h) {
                pt.setTypeface(th.labelFace);
                pt.setTextSize(12 * dp);
                pt.setTextAlign(Paint.Align.RIGHT);
                pt.setColor(th.sub);
                c.drawText("Auto", w - 16 * dp, h / 2f + 4 * dp, pt);
                pt.setTextAlign(Paint.Align.LEFT);
            }
        }

        private void bar(Canvas c, float left, float right) {
            android.graphics.Path q = new android.graphics.Path();
            float m = Math.min(r.width() / 2f, r.height() / 2f);
            float a = Math.min(left, m), b = Math.min(right, m);
            q.addRoundRect(r, new float[]{a, a, b, b, b, b, a, a}, android.graphics.Path.Direction.CW);
            c.drawPath(q, pt);
        }
    }

    /** Avanzamento di una notifica. */
    private final class Bar extends View {
        private final float part;
        private final boolean busy;
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

        Bar(float part, boolean busy) {
            super(ShadeView.this.getContext());
            this.part = part;
            this.busy = busy;
        }

        @Override
        protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), a = 0, b = Math.max(h, w * part);
            pt.setColor(Theme.alpha(th.onTile, 0.12f));
            c.drawRoundRect(0, 0, w, h, h / 2, h / 2, pt);
            if (busy) {
                float t = (android.os.SystemClock.uptimeMillis() % 1400) / 1400f;
                a = w * (t * 1.4f - 0.4f);
                b = Math.min(w, a + w * 0.4f);
                a = Math.max(0, a);
                postInvalidateDelayed(32);
            }
            pt.setColor(th.accent);
            if (b > a) c.drawRoundRect(a, 0, b, h, h / 2, h / 2, pt);
        }
    }

    private View picture(Bitmap b, float radius) {
        final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // le immagini nella memoria grafica non si possono riempire in uno shader software: qui si disegna sempre con la GPU
        final BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        pt.setShader(sh);
        return new View(getContext()) {
            @Override
            protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight(), s = Math.max(w / b.getWidth(), h / b.getHeight());
                Matrix m = new Matrix();
                m.setScale(s, s);
                m.postTranslate((w - b.getWidth() * s) / 2f, (h - b.getHeight() * s) / 2f);
                sh.setLocalMatrix(m);
                c.drawRoundRect(0, 0, w, h, radius * dp, radius * dp, pt);
            }
        };
    }

    private static Bitmap bitmap(android.graphics.drawable.Drawable d, int size) {
        if (d instanceof android.graphics.drawable.BitmapDrawable) return ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
        try {
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(b));
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    /** Colore di una scheda: con il velo leggero lascia passare un po' di sfondo sfocato. */
    private int card(int c) {
        return blurred && dim == 0 ? Theme.alpha(0xFF000000 | c, 0.82f) : 0xFF000000 | c;
    }

    private int tileColor() {
        return card(th.surfaceHigh);
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams below(float top) {
        return below(top, -2);
    }

    private LinearLayout.LayoutParams below(float top, int height) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, height);
        l.topMargin = px(top);
        return l;
    }

    private TextView text(String s, Typeface f, float sp, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTypeface(f);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    private static TextView one(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private TextView chip(String s, int bg, int fg) {
        TextView t = one(text(s, th.labelFace, 13, fg));
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(16), 0, px(16), 0);
        t.setBackground(ripple(bg, 22));
        Press.on(t, t);
        return t;
    }

    private GradientDrawable shape(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius * dp);
        return g;
    }

    private RippleDrawable ripple(int color, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(Theme.alpha(th.onTile, 0.14f)), color == 0 ? null : shape(color, radius),
                shape(0xFFFFFFFF, radius));
    }

    private void tick(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private int px(float v) {
        return Math.round(v * dp);
    }
}
