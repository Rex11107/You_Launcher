package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Cartella sulla home.
 * 1x1: cerchio con l'anteprima di 4 app. 2x2 ("cartella grande"): 4 icone toccabili direttamente,
 * la quarta diventa "+N" se le app sono più di quattro.
 */
class FolderTile extends View {
    final Item item;
    private final AppTile.Source src;
    private final Theme th;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    float lastX, lastY;
    /** Sta nel cassetto: il fondo tonale si stacca dalle schede invece di seguire i widget della home. */
    boolean drawer;
    private String lookData;
    private org.json.JSONObject lookBase;
    private FolderLook look;

    /** Aspetto scelto, riletto solo quando cambia. */
    FolderLook look() {
        if (look == null || lookData != item.data || lookBase != FolderLook.base) {
            lookData = item.data;
            lookBase = FolderLook.base;
            look = FolderLook.of(item.data);
        }
        return look;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(a11yText());
        info.setClassName(android.widget.Button.class.getName());
    }

    /** Cosa legge TalkBack: calcolato al momento, così dice sempre lo stato attuale. */
    CharSequence a11yText() {
        int n = apps(item).size();
        String base = T.t("Cartella") + " " + name(item) + ", " + n + T.n(n, " app", " app");
        String open = coverApp(item);
        if (open.isEmpty()) return base;
        return base + ". " + T.t("Tocca per aprire ") + src.labelFor(open) + T.t(", scorri in su per la cartella");
    }

    FolderTile(Context c, Item item, AppTile.Source src, Theme th) {
        super(c);
        this.item = item;
        this.src = src;
        this.th = th;
    }

    // ---------- dati della cartella (in Item.data come JSON) ----------

    static String name(Item it) {
        try {
            return T.t(new JSONObject(it.data).optString("n", "Cartella"));
        } catch (Exception e) {
            return T.t("Cartella");
        }
    }

    static List<String> apps(Item it) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(it.data).optJSONArray("a");
            if (a != null) for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (Exception ignored) {
        }
        return out;
    }

    /** App scelta come copertina (vuoto = anteprima delle prime app). */
    static String cover(Item it) {
        try {
            String c = new JSONObject(it.data).optString("c", "");
            return apps(it).contains(c) ? c : "";
        } catch (Exception e) {
            return "";
        }
    }

    static void setCover(Item it, String key) {
        setCover(it, key, false);
    }

    /**
     * Copertina con un'app. Con {@code opens} il tocco apre l'app di copertina
     * e la cartella si apre scorrendo in su (o dal menu); senza, il tocco apre la cartella.
     */
    static void setCover(Item it, String key, boolean opens) {
        try {
            JSONObject o = new JSONObject(it.data == null || it.data.isEmpty() ? "{}" : it.data);
            if (key == null || key.isEmpty()) {
                o.remove("c");
                o.remove("co");
            } else {
                o.put("c", key);
                if (opens) o.put("co", true);
                else o.remove("co");
            }
            it.data = o.toString();
        } catch (Exception ignored) {
        }
    }

    /** App che si apre toccando la cartella (copertina che apre l'app), oppure "" se il tocco apre la cartella. */
    static String coverApp(Item it) {
        String c = cover(it);
        if (c.isEmpty()) return "";
        try {
            return new JSONObject(it.data).optBoolean("co", false) ? c : "";
        } catch (Exception e) {
            return "";
        }
    }

    static void set(Item it, String name, List<String> apps) {
        try {
            // si tengono le altre impostazioni (es. la copertina)
            JSONObject o;
            try {
                o = new JSONObject(it.data == null || it.data.isEmpty() ? "{}" : it.data);
            } catch (Exception e) {
                o = new JSONObject();
            }
            o.put("n", name);
            JSONArray a = new JSONArray();
            for (String k : apps) a.put(k);
            o.put("a", a);
            it.data = o.toString();
        } catch (Exception ignored) {
        }
    }

    /** Griglia della cartella larga: {colonne, righe, lato della cella, x iniziale, y iniziale}. */
    private float[] grid(float W, float H) {
        int cols = Math.max(2, item.w), rows = Math.max(1, item.h);
        float cellS = Math.min(W * 0.94f / cols, H * 0.9f / rows);
        return new float[]{cols, rows, cellS, (W - cellS * cols) / 2f, (H - cellS * rows) / 2f};
    }

    /** Nella cartella grande: indice dell'app toccata, oppure -1 per "apri la cartella". */
    int tappedIndex() {
        if (item.w < 2 || !cover(item).isEmpty()) return -1;
        List<String> a = apps(item);
        if (!(item.w == 2 && item.h == 2)) {
            float[] g = grid(getWidth(), getHeight());
            int cols = (int) g[0], rows = (int) g[1], cap = cols * rows;
            int c = (int) Math.floor((lastX - g[3]) / g[2]), r = (int) Math.floor((lastY - g[4]) / g[2]);
            if (c < 0 || c >= cols || r < 0 || r >= rows) return -1;
            int i = r * cols + c;
            if (a.size() > cap && i == cap - 1) return -1; // "+N": apre la cartella
            return i < a.size() ? i : -1;
        }
        int col = lastX < getWidth() / 2f ? 0 : 1;
        int row = lastY < getHeight() / 2f ? 0 : 1;
        int idx = row * 2 + col;
        if (a.size() > 4 && idx == 3) return -1;
        return idx < a.size() ? idx : -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        Press.react(this, ev.getActionMasked());
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            lastX = ev.getX();
            lastY = ev.getY();
        }
        return super.onTouchEvent(ev);
    }

    private int bg() {
        if (own()) return look().color(th);
        return item.tone == 1 ? th.tileAlt : item.tone == 2 ? th.accent : th.tile;
    }

    /** Il fondo viene dall'aspetto del contenitore e non dal tono generale dei widget. */
    private boolean own() {
        return drawer || look().tint != FolderLook.TONAL;
    }

    private int ink() {
        return own() ? look().ink(th) : item.tone == 1 ? th.onTileAlt : item.tone == 2 ? th.onAccent : th.onTile;
    }

    private final android.graphics.Path clip = new android.graphics.Path();
    private final android.graphics.Rect srcR = new android.graphics.Rect();
    private final int[] loc = new int[2];

    /** Vetro smerigliato dello stile Moderno, come nei widget. */
    private void drawGlass(Canvas cv, float x, float y, float W, float H, float rad) {
        Bitmap g = th.glassBmp;
        View root = getRootView();
        if (g == null || root == null || root.getWidth() == 0 || !isAttachedToWindow()) return;
        getLocationOnScreen(loc);
        float sx = g.getWidth() / (float) root.getWidth(), sy = g.getHeight() / (float) root.getHeight();
        srcR.set(Math.round((loc[0] + x) * sx), Math.round((loc[1] + y) * sy), Math.round((loc[0] + x + W) * sx), Math.round((loc[1] + y + H) * sy));
        clip.reset();
        clip.addRoundRect(x, y, x + W, y + H, rad, rad, android.graphics.Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        rf.set(x, y, x + W, y + H);
        cv.drawBitmap(g, srcR, rf, p);
        cv.restore();
    }

    private void icon(Canvas cv, String key, float cx, float cy, float size) {
        Bitmap b = src.iconFor(key, Math.round(size));
        if (b == null) return;
        rf.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
        cv.drawBitmap(b, null, rf, p);
    }

    /** Anteprima delle app nella cartella 1×1, dentro un quadrato di lato s. Con poche app le icone crescono. */
    private void preview(Canvas cv, List<String> a, float cx, float cy, float s, FolderLook lk) {
        int n = a.size();
        if (n == 0) return;
        if (n == 1) {
            icon(cv, a.get(0), cx, cy, s * 0.82f);
        } else if (lk.view == FolderLook.FAN) {
            // fino a tre icone sovrapposte: la prima davanti, con un bordo del colore del fondo che le stacca
            int k = Math.min(3, n);
            float d = s * (k == 2 ? 0.7f : 0.62f), step = (s * 1.08f - d) / (k - 1), x0 = cx - step * (k - 1) / 2f;
            int bg = bg();
            for (int i = k - 1; i >= 0; i--) {
                float x = x0 + step * i;
                if (bg != 0) {
                    p.setColor(0xFF000000 | bg);
                    cv.drawCircle(x, cy, d * 0.5f + s * 0.035f, p);
                    p.setColor(0xFFFFFFFF);
                }
                icon(cv, a.get(i), x, cy, d);
            }
        } else if (lk.view == FolderLook.FIRST) {
            // la prima app grande, le altre piccole intorno all'angolo
            float big = s * 0.66f, sm = s * 0.33f, l = cx - s / 2f, t = cy - s / 2f;
            icon(cv, a.get(0), l + big / 2f, t + big / 2f, big);
            float[][] at = {{0.85f, 0.85f}, {0.87f, 0.46f}, {0.46f, 0.87f}};
            for (int i = 1; i < Math.min(4, n); i++) icon(cv, a.get(i), l + s * at[i - 1][0], t + s * at[i - 1][1], sm);
        } else if (n == 2) {
            float d = s * 0.56f, o = s * 0.235f;
            icon(cv, a.get(0), cx - o, cy - o, d);
            icon(cv, a.get(1), cx + o, cy + o, d);
        } else if (n == 3) {
            float d = s * 0.49f;
            icon(cv, a.get(0), cx, cy - s * 0.25f, d);
            icon(cv, a.get(1), cx - s * 0.265f, cy + s * 0.21f, d);
            icon(cv, a.get(2), cx + s * 0.265f, cy + s * 0.21f, d);
        } else {
            int cols = lk.view == FolderLook.NINE && n > 4 ? 3 : 2, cap = cols * cols;
            float cell = s / cols;
            for (int i = 0; i < Math.min(cap, n); i++)
                icon(cv, a.get(i), cx - s / 2f + (i % cols + 0.5f) * cell, cy - s / 2f + (i / cols + 0.5f) * cell, cell * 0.88f);
        }
    }

    private final java.util.Set<String> seenPkgs = new java.util.HashSet<>(); // riusato a ogni disegno

    @Override
    protected void onDraw(Canvas cv) {
        float W = getWidth(), H = getHeight(), m = Math.min(W, H);
        p.setColorFilter(null);
        p.setStyle(Paint.Style.FILL);
        boolean circle = item.w == 1 && item.h == 1;
        float rad = circle ? m / 2f : Theme.radius(m, getResources().getDisplayMetrics().density);
        float ox = circle ? (W - m) / 2f : 0, oy = circle ? (H - m) / 2f : 0; // la cella non è quadrata: il cerchio sta al centro
        FolderLook lk = look();
        float dp = getResources().getDisplayMetrics().density;
        boolean own = own();
        android.graphics.Path face = null;
        if (lk.shape >= 0) (face = Shapes.path(lk.shape, W - 2 * ox, H - 2 * oy, 0)).offset(ox, oy);
        if (th.glass && item.tone == 0 && !own && face == null) drawGlass(cv, ox, oy, W - 2 * ox, H - 2 * oy, rad);
        rf.set(ox, oy, W - ox, H - oy);
        int bg = bg();
        p.setColor(bg);
        if (bg != 0) {
            if (face != null) cv.drawPath(face, p);
            else cv.drawRoundRect(rf, rad, rad, p);
        }
        boolean line = lk.tint == FolderLook.OUTLINE;
        if (line) {
            float sw = Math.max(1f, dp * 1.5f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setColor(Theme.alpha(th.onTile, 0.45f));
            if (face != null) {
                android.graphics.Path edge = Shapes.path(lk.shape, W - 2 * ox, H - 2 * oy, sw / 2f);
                edge.offset(ox, oy);
                cv.drawPath(edge, p);
            }
            else {
                rf.set(ox + sw / 2f, oy + sw / 2f, W - ox - sw / 2f, H - oy - sw / 2f);
                cv.drawRoundRect(rf, rad, rad, p);
            }
            p.setStyle(Paint.Style.FILL);
        }
        p.setColor(0xFFFFFFFF);
        // quanto spazio resta dentro la forma
        float room = lk.shape >= 0 ? Math.max(0.56f, 0.84f - Shapes.inset(lk.shape)) : circle ? 0.62f : 0.84f;

        List<String> a = apps(item);
        String cov = cover(item);
        if (!cov.isEmpty()) {
            // copertina: l'icona dell'app scelta, grande, con il numero di app in un angolo
            float icon = m * (circle ? 0.62f : 0.6f);
            Bitmap b = src.iconFor(cov, Math.round(icon));
            if (b != null) {
                rf.set(W / 2f - icon / 2f, H / 2f - icon / 2f, W / 2f + icon / 2f, H / 2f + icon / 2f);
                cv.drawBitmap(b, null, rf, p);
            }
            int fg = ink();
            float cs = m * (circle ? 0.13f : 0.1f);
            float ccx = circle ? W / 2f + m * 0.33f : W - m * 0.14f, ccy = circle ? H / 2f + m * 0.33f : H - m * 0.14f;
            boolean strong = item.tone == 2 || lk.tint == FolderLook.ACCENT;
            p.setColor(strong ? th.onAccent : th.accent);
            cv.drawCircle(ccx, ccy, cs, p);
            Draw.big(cv, th, String.valueOf(a.size()), ccx, ccy, cs * 0.9f, cs * 1.6f,
                    strong ? th.accent : th.onAccent, "", fg, 0, p);
            p.setColor(0xFFFFFFFF);
        } else if (lk.view == FolderLook.SYMBOL && (circle || item.w == item.h)) {
            Draw.icon(cv, SectionIcons.get(lk.icon), W / 2f, H / 2f, m * room * (circle ? 0.86f : 0.6f), p, ink(), ink(), false);
        } else if (circle) preview(cv, a, W / 2f, H / 2f, m * room, lk);
        else {
            // cartella larga: una griglia di app tutte toccabili (fino a 16 con 4 colonne);
            // cartella normale: 4 icone in un quadrato 2×2. L'ultima casella mostra "+N" se non ci stanno tutte.
            int cols, cap;
            float cell, x0, y0, icon;
            boolean more;
            if (item.w >= 2 && !(item.w == 2 && item.h == 2)) {
                float[] g = grid(W, H);
                cols = (int) g[0];
                cap = cols * (int) g[1];
                cell = g[2];
                x0 = g[3];
                y0 = g[4];
                icon = cell * 0.72f;
                more = true;
            } else {
                float area = m * room;
                cols = 2;
                cap = 4;
                cell = area / 2f;
                x0 = (W - area) / 2f;
                y0 = (H - area) / 2f;
                icon = cell * 0.82f;
                more = true;
            }
            for (int i = 0; i < Math.min(cap, a.size()); i++) {
                float cx = x0 + (i % cols) * cell + cell / 2f;
                float cy = y0 + (i / cols) * cell + cell / 2f; // i / cols intero: è la riga
                if (more && i == cap - 1 && a.size() > cap) {
                    int fg = ink();
                    Draw.big(cv, th, "+" + (a.size() - cap + 1), cx, cy, icon * 0.32f, icon, fg, "+",
                            item.tone == 2 ? th.onAccent : th.accent, 0, p);
                    continue;
                }
                Bitmap b = src.iconFor(a.get(i), Math.round(icon));
                if (b == null) continue;
                rf.set(cx - icon / 2f, cy - icon / 2f, cx + icon / 2f, cy + icon / 2f);
                cv.drawBitmap(b, null, rf, p);
            }
        }
        // un pallino sulla cartella se almeno un'app dentro ha notifiche
        // le notifiche sono per pacchetto: due icone della stessa app non si contano due volte
        int total = 0;
        java.util.Set<String> seen = seenPkgs;
        seen.clear();
        for (String k : a) {
            int slash = k == null ? -1 : k.indexOf('/');
            if (seen.add(slash > 0 ? k.substring(0, slash) : String.valueOf(k))) total += Math.max(0, src.badge(k));
        }
        if (total > 0) {
            float cs = circle ? m : m * 0.9f;
            BadgeDrawable.draw(cv, p, W / 2f, H / 2f, cs, th.accent, th.bg, total);
        }
    }
}
