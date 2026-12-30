package it.rex.youlauncher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/** L'isola disegnata dentro alle impostazioni, con contenuti finti: segue ogni scelta. Toccandola cambia forma. */
@SuppressLint("ViewConstructor")
final class IsolaPreview extends FrameLayout {
    /** Cosa si vede: piccola con le bolle, avviso, musica aperta, ricarica su una riga, notifica aperta. */
    static final int SMALL = 0, NOTE = 1, MUSIC = 2, LINE = 3, READ = 4, HOME = 5;
    private final Theme th;
    private final SharedPreferences prefs;
    private IsolaView v;
    private int what;
    private final Bitmap cover, face;

    IsolaPreview(Context c, Theme th, SharedPreferences prefs, int what) {
        super(c);
        this.th = th;
        this.prefs = prefs;
        this.what = what;
        cover = art(0xFFE4572E, 0xFFF3A712);
        face = art(0xFF3D5A80, 0xFF98C1D9);
        setBackground(new Back());
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View x, Outline o) {
                o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), px(28));
            }
        });
        setContentDescription(T.t("Anteprima dell'isola: tocca per cambiare forma"));
        setOnClickListener(x -> {
            this.what = (this.what + 1) % (this.prefs.getBoolean(IsolaBar.PREF, false) ? 6 : 5);
            tall = 0;
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            update();
        });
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

    private final class Back extends android.graphics.drawable.ColorDrawable {
        private final Paint p = new Paint();

        @Override
        public void draw(Canvas c) {
            p.setShader(new LinearGradient(0, 0, getBounds().width(), getBounds().height(), th.palette.tone(Palette.A1, th.light ? 85 : 40), th.palette.tone(Palette.A3, th.light ? 80 : 30), Shader.TileMode.CLAMP));
            c.drawRect(getBounds(), p);
        }
    }

    void show(int w) {
        what = w;
        update();
    }

    /** Rifà la vista con le scelte di adesso. */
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
        if (what == HOME) v.bar(IsolaBar.sample(prefs));
        switch (what) {
            case HOME: v.still(new IsolaItem(IsolaItem.HOME, "home"), null, null, IsolaView.COMPACT); break;
            case NOTE: v.still(n, null, null, IsolaView.PEEK); break;
            case MUSIC: v.still(m, null, null, IsolaView.OPEN); break;
            case LINE: v.still(c, null, null, IsolaView.PEEK); break;
            case READ: v.still(n, null, null, IsolaView.OPEN); break;
            default: v.still(m, b > 0 ? n : null, b > 1 ? t : null, IsolaView.COMPACT); break;
        }
        int need = Math.min(px(HEIGHT), Math.round(v.touch().bottom * k) + px(22)); // mentre si regola cresce se serve, ma non si accorcia sotto al dito
        if (need > tall) {
            tall = need;
            post(this::requestLayout);
        }
    }

    private int tall;
    private static final int HEIGHT = 300;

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
