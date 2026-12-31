package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/**
 * Una pagina della home: griglia di 4 o 5 colonne a celle quadrate.
 * Il trascinamento è gestito da HomeActivity; qui si disegna solo l'anteprima della posizione.
 */
class TileGrid extends ViewGroup {
    interface Host {
        boolean canPlace(Item it, int page, int col, int row, int w, int h);
        void onEmptyLongPress(int page, int col, int row);
    }

    static boolean anyDragging;
    /** Colonne della griglia: 4 (predefinito) o 5, dalle impostazioni. */
    static int COLS = 4;

    static final int PREVIEW_NONE = 0;
    static final int PREVIEW_OK = 1;     // posto libero
    static final int PREVIEW_MERGE = 2;  // sopra un'app o una cartella: cartella
    static final int PREVIEW_BAD = 3;    // non c'è spazio

    final int page;
    private final Host host;
    private final float basePadH, padTop, gap;
    private float padH;
    /** Righe scelte dall'utente (0 = quante ne entrano con celle quadrate). */
    static int ROWS = 0;
    /**
     * Righe automatiche già decise per questo schermo (0 = da decidere). Restano queste anche se dock, barra di
     * ricerca o tema cambiano lo spazio: si adatta l'altezza delle celle e i widget non si spostano mai da soli.
     */
    static int KEPT = 0;
    /** Le righe si allungano per riempire l'altezza dello schermo (spento = celle sempre quadrate). */
    static boolean FILL = true;
    /** Righe che entrano davvero nella home adesso (0 = non ancora misurata). */
    static int ROWS_NOW = 0;
    private float cell;
    /** Altezza delle righe: le righe si allargano per riempire lo schermo, come sui Pixel (celle rettangolari). */
    private float cellH;
    private int rows = 6;
    private float downX, downY;

    private int pMode = PREVIEW_NONE, pCol, pRow, pW, pH;
    private int accent = Theme.RED, neutral = 0x66FFFFFF;
    private final Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private DashPathEffect dashBad, dashGuide; // creati una volta, non a ogni fotogramma del trascinamento
    private final RectF pr = new RectF();
    private final float dp;

    TileGrid(Context c, int page, Host host) {
        super(c);
        setDefaultFocusHighlightEnabled(false); // con una tastiera fisica Android velerebbe di grigio tutta la pagina
        this.page = page;
        this.host = host;
        dp = c.getResources().getDisplayMetrics().density;
        padH = basePadH = 16 * dp;
        padTop = 10 * dp;
        gap = 12 * dp;
        setClipChildren(false);
        setWillNotDraw(false);
        setClickable(true);
        setLongClickable(true);
        setOnLongClickListener(v -> {
            int col = (int) Math.floor((downX - padH) / (cell + gap));
            int row = (int) Math.floor((downY - padTop) / (cellH + gap));
            host.onEmptyLongPress(page, Math.max(0, Math.min(COLS - 1, col)), Math.max(0, Math.min(rows - 1, row)));
            return true;
        });
    }

    void setColors(int accent, int neutral) {
        this.accent = accent;
        this.neutral = neutral;
    }

    int getRows() {
        return rows;
    }

    /** Righe che avrebbe questa pagina con altre colonne o un'altra scelta di righe (0 = automatiche). */
    int rowsFor(int cols, int rowsPref) {
        if (rowsPref > 0) return rowsPref;
        float c = (getWidth() - basePadH * 2 - gap * (cols - 1)) / cols;
        if (getWidth() == 0 || getHeight() == 0 || c <= 0) return rows;
        return Math.max(1, (int) ((getHeight() - padTop + gap) / (c + gap)));
    }

    float getCell() {
        return cell;
    }

    /** Altezza di una riga (uguale alla larghezza della cella se le righe non si allargano). */
    float getCellH() {
        return cellH > 0 ? cellH : cell;
    }

    float getGap() {
        return gap;
    }

    float getPadH() {
        return padH;
    }

    float getPadTop() {
        return padTop;
    }

    /** Cella il cui angolo in alto a sinistra è più vicino al punto (coordinate locali). */
    int[] nearestCell(float x, float y) {
        int c = Math.round((x - padH) / (cell + gap));
        int r = Math.round((y - padTop) / (cellH + gap));
        return new int[]{c, r};
    }

    /** Cella che contiene il punto (coordinate locali). */
    int[] cellUnder(float x, float y) {
        int c = (int) Math.floor((x - padH + gap / 2f) / (cell + gap));
        int r = (int) Math.floor((y - padTop + gap / 2f) / (cellH + gap));
        return new int[]{c, r};
    }

    void setPreview(int mode, int col, int row, int w, int h) {
        if (mode == pMode && col == pCol && row == pRow && w == pW && h == pH) return;
        pMode = mode;
        pCol = col;
        pRow = row;
        pW = w;
        pH = h;
        invalidate();
    }

    void clearPreview() {
        setPreview(PREVIEW_NONE, 0, 0, 0, 0);
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
        padH = basePadH;
        cell = (W - padH * 2 - gap * (COLS - 1)) / COLS;
        cellH = cell;
        if (cell > 0) {
            int auto = Math.max(1, (int) ((H - padTop + gap) / (cell + gap)));
            rows = ROWS > 0 ? ROWS : KEPT > 0 ? KEPT : auto;
            float fill = (H - padTop + gap) / rows - gap;
            if (fill < cell * 0.72f) {
                // troppe righe per lo schermo: celle più piccole e griglia centrata, come prima
                cell = fill;
                padH = (W - cell * COLS - gap * (COLS - 1)) / 2f;
                cellH = cell;
            } else {
                // le righe riempiono l'altezza dello schermo (al massimo 1,3 volte la larghezza)
                cellH = Math.min(fill, FILL ? cell * 1.3f : cell);
            }
            ROWS_NOW = rows;
        }
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            Item it = (Item) v.getTag();
            if (it == null) continue;
            int w = Math.round(it.w * cell + (it.w - 1) * gap);
            int h = Math.round(it.h * cellH + (it.h - 1) * gap);
            v.measure(MeasureSpec.makeMeasureSpec(Math.max(w, 1), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(h, 1), MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(W, H);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            Item it = (Item) v.getTag();
            if (it == null) continue;
            if (it.row + it.h > rows) {
                v.layout(0, 0, 0, 0); // non c'è spazio su questo schermo
                continue;
            }
            int x = Math.round(padH + it.col * (cell + gap));
            int y = Math.round(padTop + it.row * (cellH + gap));
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }

    /** Anteprima disegnata sotto gli elementi: cella di arrivo durante il trascinamento. */
    @Override
    protected void onDraw(Canvas cv) {
        if (pMode == PREVIEW_NONE || cell <= 0) return;
        float x = padH + pCol * (cell + gap), y = padTop + pRow * (cellH + gap);
        float w = pW * cell + (pW - 1) * gap, h = pH * cellH + (pH - 1) * gap;
        drawGuides(cv, x, y, w, h);
        pr.set(x, y, x + w, y + h);
        float m = Math.min(w, h);
        float rad = pW == 1 || pH == 1 ? m / 2f : Theme.radius(m, dp);
        int col = pMode == PREVIEW_BAD ? neutral : accent;
        pp.setStyle(Paint.Style.FILL);
        pp.setPathEffect(null);
        pp.setColor(Theme.alpha(col, pMode == PREVIEW_MERGE ? 0.35f : 0.18f));
        cv.drawRoundRect(pr, rad, rad, pp);
        pp.setStyle(Paint.Style.STROKE);
        pp.setStrokeWidth(2 * dp);
        pp.setColor(col);
        if (dashBad == null) dashBad = new DashPathEffect(new float[]{6 * dp, 6 * dp}, 0);
        pp.setPathEffect(pMode == PREVIEW_BAD ? dashBad : null);
        pr.inset(dp, dp);
        cv.drawRoundRect(pr, rad, rad, pp);
    }

    /**
     * Guide di allineamento mentre si sposta qualcosa: le celle della pagina appena accennate
     * e due linee tratteggiate che prolungano i bordi della posizione di arrivo fino ai lati.
     */
    private void drawGuides(Canvas cv, float x, float y, float w, float h) {
        pp.setPathEffect(null);
        pp.setStyle(Paint.Style.STROKE);
        pp.setStrokeWidth(Math.max(1f, dp));
        pp.setColor(Theme.alpha(neutral, 0.35f));
        float rad = cell / 2f;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < COLS; c++) {
                float cx = padH + c * (cell + gap), cy = padTop + r * (cellH + gap) + (cellH - cell) / 2f;
                pr.set(cx + dp, cy + dp, cx + cell - dp, cy + cell - dp);
                cv.drawRoundRect(pr, rad, rad, pp);
            }
        }
        if (pMode == PREVIEW_BAD) return;
        pp.setColor(Theme.alpha(accent, 0.45f));
        if (dashGuide == null) dashGuide = new DashPathEffect(new float[]{4 * dp, 5 * dp}, 0);
        pp.setPathEffect(dashGuide);
        float left = padH * 0.5f, right = getWidth() - padH * 0.5f;
        float top = padTop * 0.5f, bottom = padTop + rows * (cellH + gap) - gap * 0.5f;
        cv.drawLine(left, y, right, y, pp);
        cv.drawLine(left, y + h, right, y + h, pp);
        cv.drawLine(x, top, x, bottom, pp);
        cv.drawLine(x + w, top, x + w, bottom, pp);
        pp.setPathEffect(null);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
            downY = ev.getY();
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
            downY = ev.getY();
        }
        return super.onTouchEvent(ev);
    }
}
