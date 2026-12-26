package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextUtils;
import android.view.View;

/** Un'app sulla home: icona (1x1 o grande 2x2) con nome facoltativo. */
class AppTile extends View {
    /** Dimensione delle icone scelta dall'utente (1 = normale). */
    static float SCALE = 1f;
    /** Misura dei nomi (1 = normale) e colore: 0 automatico, 1 accento, altrimenti il colore. */
    static float LABEL = 1f;
    static int labelColor = 0;

    interface Source {
        Bitmap iconFor(String key, int size);
        String labelFor(String key);

        /** Numero di notifiche dell'app (0 = nessun pallino). */
        int badge(String key);

        /** App in pausa (focus): icona attenuata. */
        boolean dimmed(String key);
    }

    final Item item;
    private final Source src;
    private final Theme th;
    private final boolean labels;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private String cacheLabel, cacheShort = "";
    private float cacheW;

    @Override
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(a11yText());
        info.setClassName(android.widget.Button.class.getName());
    }

    /** Cosa legge TalkBack: calcolato al momento, così dice sempre lo stato attuale. */
    CharSequence a11yText() {
        String l = src.labelFor(item.data);
        int n = src.badge(item.data);
        return n > 0 ? l + ", " + n + T.n(n, " notifica", " notifiche") : l;
    }

    AppTile(Context c, Item item, Source src, Theme th, boolean labels) {
        super(c);
        this.item = item;
        this.src = src;
        this.th = th;
        this.labels = labels;
    }

    /** L'icona è dentro la finestra dell'app che si sta chiudendo: qui resta solo il nome. */
    private boolean away;

    void away(boolean on) {
        away = on;
        invalidate();
    }

    /** Posizione dell'icona (senza nome) dentro la vista; null se non è ancora stata disegnata. */
    RectF iconRect() {
        return rf.isEmpty() ? null : rf;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent e) {
        Press.react(this, e.getActionMasked());
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas cv) {
        float W = getWidth(), H = getHeight();
        float m = Math.min(W, H);
        boolean showLabel = labels && item.w == 1;
        float size = m * Math.min(0.98f, (showLabel ? 0.68f : (item.w == 1 ? 0.86f : 0.9f)) * SCALE);
        float cx = W / 2f;
        // icona e nome come un blocco unico centrato: nelle righe più alte non si allontanano
        float fs = Math.max(0.85f, Math.min(1.3f, getResources().getConfiguration().fontScale));
        float ts = m * 0.13f * fs * LABEL;
        float top = (H - (size + m * 0.08f + ts)) / 2f;
        float cy = showLabel ? top + size / 2f : H / 2f;
        Bitmap b = src.iconFor(item.data, Math.round(size));
        if (away) {
            b = null;
        } else if (b != null) {
            rf.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
            boolean dim = src.dimmed(item.data);
            if (dim) p.setAlpha(90);
            cv.drawBitmap(b, null, rf, p);
            p.setAlpha(255);
            int nb = dim ? 0 : src.badge(item.data);
            if (nb > 0) BadgeDrawable.draw(cv, p, cx, cy, size, th.accent, th.bg, nb);
        } else {
            p.setColor(th.tile);
            cv.drawCircle(cx, cy, size / 2f, p);
        }
        if (showLabel) {
            String l = src.labelFor(item.data);
            if (l == null) l = "";
            p.setTypeface(th.bodyFace);
            // segue la dimensione del testo scelta nelle impostazioni di Android (entro un limite, per starci)
            p.setTextSize(ts);
            int lc = labelColor == 1 ? (th.wall ? th.palette.tone(Palette.A1, th.darkOnWall ? 35 : 80) : th.accentText) : labelColor;
            p.setColor(lc != 0 ? lc : th.wall ? 0xFFFFFFFF : th.onTile);
            // ombra scura sotto i nomi chiari, chiara sotto quelli scuri
            if (th.wall) p.setShadowLayer(m * 0.03f, 0, 0, android.graphics.Color.luminance(p.getColor()) < 0.25f ? 0x99FFFFFF : 0x99000000);
            // il nome accorciato si calcola una volta sola per nome e larghezza
            if (!l.equals(cacheLabel) || W != cacheW) {
                cacheLabel = l;
                cacheW = W;
                cacheShort = TextUtils.ellipsize(l, new android.text.TextPaint(p), W * 0.95f,
                        TextUtils.TruncateAt.END).toString();
            }
            String s = cacheShort;
            p.setTextAlign(Paint.Align.CENTER);
            cv.drawText(s, cx, Math.min(H - ts * 0.2f, top + size + m * 0.08f + ts * 0.8f), p);
            p.setTextAlign(Paint.Align.LEFT);
            p.clearShadowLayer();
        }
    }
}
