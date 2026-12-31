package it.rex.youlauncher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * L'isola disegnata dentro alle impostazioni, con contenuti finti: segue ogni scelta. Si vede in due posti, perché sono due
 * cose diverse: dentro un'app (nera, solo quando c'è qualcosa) e sulla home (la barra sempre visibile, con i widget sotto).
 */
@SuppressLint("ViewConstructor")
final class IsolaPreview extends LinearLayout {
    /** Cosa si vede: piccola con le bolle, avviso, musica aperta, ricarica su una riga, notifica aperta. */
    static final int SMALL = 0, NOTE = 1, MUSIC = 2, LINE = 3, READ = 4, HOME = 5;
    /** Nata per la barra sulla home: passando alle pagine delle app (o viceversa) ne serve un'altra. */
    final boolean forBar;
    /** Sulla home, con la barra. */
    private boolean home;
    private final Scene scene;
    private final LinearLayout chips;
    private final java.util.List<Runnable> marks = new java.util.ArrayList<>();
    private final Theme th;
    private final SharedPreferences prefs;
    private IsolaView v;
    private int what;
    private final Bitmap cover, face;

    /** places = si può passare dall'app alla home; pick = sotto ci sono le forme da scegliere. */
    IsolaPreview(Context c, Theme th, SharedPreferences prefs, int what, boolean places, boolean pick) {
        super(c);
        this.th = th;
        this.prefs = prefs;
        home = forBar = what == HOME;
        this.what = home ? SMALL : what;
        cover = art(0xFFE4572E, 0xFFF3A712);
        face = art(0xFF3D5A80, 0xFF98C1D9);
        setOrientation(VERTICAL);
        scene = new Scene(c);
        addView(scene, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        chips = new LinearLayout(c);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        if (places) {
            chip(T.t("Nelle app"), true, () -> !home, () -> home = false);
            chip(T.t("Nella home"), true, () -> home, () -> home = true);
            View line = new View(c);
            line.setBackgroundColor(Theme.alpha(th.onTile, 0.25f));
            LayoutParams lp = new LayoutParams(Math.max(1, px(1)), px(20));
            lp.leftMargin = px(4);
            lp.rightMargin = px(10);
            chips.addView(line, lp);
        }
        if (pick) {
            chip(T.t("A riposo"), false, () -> this.what == SMALL, () -> this.what = SMALL);
            chip(T.t("Avviso"), false, () -> this.what == NOTE, () -> this.what = NOTE);
            chip(T.t("Musica"), false, () -> this.what == MUSIC, () -> this.what = MUSIC);
            chip(T.t("Ricarica"), false, () -> this.what == LINE, () -> this.what = LINE);
            chip(T.t("Aperta"), false, () -> this.what == READ, () -> this.what = READ);
            HorizontalScrollView row = new HorizontalScrollView(c);
            row.setHorizontalScrollBarEnabled(false);
            row.addView(chips);
            row.setPadding(0, px(8), 0, px(2));
            addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        mark();
    }

    /** where = dice dove siamo (pieno), le altre dicono cosa si vede. */
    private void chip(String name, boolean where, java.util.function.BooleanSupplier on, Runnable act) {
        TextView t = new TextView(getContext());
        t.setText(name);
        t.setTypeface(th.labelFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setPadding(px(12), px(8), px(12), px(8));
        marks.add(() -> {
            boolean x = on.getAsBoolean();
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(18));
            g.setColor(x ? where ? th.accent : th.secondaryContainer : Theme.alpha(th.onTile, 0.07f));
            t.setBackground(g);
            t.setTextColor(x ? where ? th.onAccent : th.onSecondaryContainer : th.onTile);
            t.setSelected(x);
        });
        t.setOnClickListener(v -> {
            act.run();
            scene.tall = 0;
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            update();
        });
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = px(6);
        chips.addView(t, lp);
    }

    private void mark() {
        for (Runnable m : marks) m.run();
    }

    /** Fa vedere la forma che sta cambiando: HOME la barra, le altre l'isola nelle app. */
    void show(int w) {
        home = w == HOME;
        what = home ? SMALL : w;
        update();
    }

    /** Rifà la vista con le scelte di adesso. */
    void update() {
        mark();
        scene.update();
    }

    private int px(float x) {
        return Math.round(x * getResources().getDisplayMetrics().density);
    }

    /** Sfumature disegnate qui, niente immagini. */
    private static Bitmap art(int a, int b) {
        Bitmap k = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(k);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 96, 96, a, b, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 96, 96, p);
        p.setShader(null);
        p.setColor(0x55FFFFFF);
        c.drawCircle(60, 40, 20, p);
        return k;
    }

    /** Lo sfondo della scena: una pagina qualunque, oppure la home con due widget nel loro colore vero. */
    private final class Back extends android.graphics.drawable.ColorDrawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Bitmap wall = Glass.get(getContext());

        @Override
        public void draw(Canvas c) {
            float w = getBounds().width(), h = getBounds().height();
            p.setShader(null);
            if (!home) {
                p.setColor(th.palette.tone(Palette.N1, th.light ? 99 : 22));
                c.drawRect(getBounds(), p);
                p.setColor(th.palette.tone(Palette.N1, th.light ? 88 : 32));
                for (int i = 0; i < 9; i++) { // righe di testo finte
                    float y = px(62 + i * 24);
                    c.drawRoundRect(px(18), y, w * (i % 3 == 2 ? 0.55f : 0.93f), y + px(10), px(5), px(5), p);
                }
                return;
            }
            if (wall != null) {
                int high = Math.max(1, Math.min(wall.getHeight(), Math.round(wall.getWidth() * h / Math.max(1, w))));
                c.drawBitmap(wall, new Rect(0, 0, wall.getWidth(), high), getBounds(), p);
            } else {
                p.setShader(new LinearGradient(0, 0, w, h, th.palette.tone(Palette.N2, 80), th.palette.tone(Palette.A1, th.light ? 80 : 60), Shader.TileMode.CLAMP));
                c.drawRect(getBounds(), p);
                p.setShader(null);
            }
            int own = prefs.getInt("isolaBarSeen", 0);
            p.setColor(own != 0 ? own : 0xFF000000 | th.tile);
            float y = scene.bar + px(9), m = px(13), z = px(44);
            c.drawRoundRect(m, y, w * 0.3f, y + z * 3, px(22), px(22), p);
            c.drawRoundRect(w * 0.3f + px(9), y, w - m, y + z, px(22), px(22), p);
            c.drawRoundRect(w * 0.3f + px(9), y + z + px(9), w - m, y + z * 3, px(22), px(22), p);
        }
    }

    private final class Scene extends FrameLayout {
        /** Fin dove arriva la barra, nelle misure della scena: i widget finti partono da lì. */
        private float bar;

        Scene(Context c) {
            super(c);
            setBackground(new Back());
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View x, Outline o) {
                    o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), px(28));
                }
            });
            setContentDescription(T.t("Anteprima dell'isola"));
        }

        void update() {
            if (getWidth() == 0) return;
            if (v != null) {
                v.stop();
                removeView(v);
            }
            IsolaView.Look look = IsolaView.Look.of(prefs);
            float cr = px(11) + px(prefs.getInt("isolaSize", 0)) / 2f;
            v = new IsolaView(getContext(), th, prefs, look, NONE, getResources().getDisplayMetrics().widthPixels / 2f, px(30), cr);
            v.sample = true;
            LayoutParams lp = new LayoutParams(getResources().getDisplayMetrics().widthPixels, px(HEIGHT));
            addView(v, lp);
            // la scheda è più stretta dello schermo: tutto in proporzione, così i bordi si vedono
            float k = getWidth() / (float) lp.width;
            v.setPivotX(lp.width / 2f);
            v.setPivotY(0);
            v.setScaleX(k);
            v.setScaleY(k);
            v.setTranslationX((getWidth() - lp.width) / 2f);
            IsolaItem m = new IsolaItem(IsolaItem.MEDIA, "media");
            m.icon = 0xe405;
            m.title = T.t("Brano di prova");
            m.text = T.t("Artista");
            m.cover = cover;
            m.color = 0xFFE4572E;
            IsolaItem n = new IsolaItem(IsolaItem.NOTE, "nota");
            n.icon = 0xe7f5;
            n.title = "Anna";
            n.text = T.t("Ci vediamo alle otto?");
            n.face = face;
            n.color = 0xFF3D5A80;
            n.note = new ShadeNote();
            n.note.app = T.t("Messaggi");
            n.note.title = n.title;
            n.note.text = n.note.big = n.text;
            n.note.when = System.currentTimeMillis() - 60000;
            IsolaItem t = new IsolaItem(IsolaItem.TIMER, "timer");
            t.icon = 0xe425;
            t.title = "Timer";
            t.when = System.currentTimeMillis() + 272000;
            t.down = true;
            IsolaItem c = new IsolaItem(IsolaItem.CHARGE, "carica");
            c.icon = 0xea0b;
            c.title = T.t("In carica");
            c.state = c.trail = "80%";
            c.tint = 0xFF2E7D32;
            int b = prefs.getInt("isolaBubbles", 2);
            if (home) {
                v.bar(IsolaBar.sample(prefs));
                v.still(new IsolaItem(IsolaItem.HOME, "home"), null, null, IsolaView.COMPACT);
                bar = v.touch().bottom * k;
            }
            switch (home && what == SMALL ? HOME : what) {
                case HOME: break;
                case NOTE: v.still(n, null, null, IsolaView.PEEK); break;
                case MUSIC: v.still(m, null, null, IsolaView.OPEN); break;
                case LINE: v.still(c, null, null, IsolaView.PEEK); break;
                case READ: v.still(n, null, null, IsolaView.OPEN); break;
                default: v.still(m, b > 0 ? n : null, b > 1 ? t : null, IsolaView.COMPACT); break;
            }
            int need = Math.min(px(HEIGHT), Math.round(v.touch().bottom * k) + px(58)); // mentre si regola cresce se serve, ma non si accorcia sotto al dito
            if (need > tall) {
                tall = need;
                post(this::requestLayout);
            }
            invalidate();
        }

        private int tall;
        private static final int HEIGHT = 320;

        @Override
        protected void onMeasure(int w, int h) {
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall == 0 ? px(92) : tall, MeasureSpec.EXACTLY));
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (w != ow) post(this::update);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            return true; // i tasti finti non si premono
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (v != null) v.stop();
        }
    }

    private static final IsolaView.Host NONE = new IsolaView.Host() {
        @Override public void bounds() {}
        @Override public void gone() {}
        @Override public void typing(boolean on) {}
        @Override public void dismiss(IsolaItem i) {}
        @Override public void open(IsolaItem i) {}
        @Override public void swap(IsolaItem i) {}
        @Override public void buzz(boolean strong) {}
    };
}
