package it.rex.youlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Aspetto del cassetto delle app: disposizione, forma e colore dei riquadri, cosa si vede prima di aprire una sezione
 * e come si apre. Un insieme di scelte si può salvare con un nome e riprendere, modificare o duplicare.
 */
final class DrawerLook {
    /** Tutte le impostazioni che fanno parte di uno stile: chiave e tipo (s testo, i intero, f decimale). */
    static final String[][] KEYS = {{"drawerStyle", "s"}, {"drawerCols", "i"}, {"drawerIcon", "f"}, {"drawerNames", "i"}, {"drawerBgL", "i"}, {"drawerShape", "i"},
            {"drawerGlance", "i"}, {"drawerCards", "i"}, {"drawerSecOpen", "i"}, {"drawerTint", "i"}, {"drawerEnter", "i"}, {"drawerTop", "i"}, {"drawerBar", "i"},
            {"drawerBox", "i"}, {"drawerGap", "i"}, {"drawerTopR", "i"}, {"drawerBotR", "i"}, {"drawerFolders", "i"}};
    static final String[] STYLES = {"pixel", "pages", "library", "sections"};

    // a prima vista: cosa mostra il riquadro di una sezione chiusa (0 = quattro app)
    static final int NINE = 1, ROW = 2, SYMBOL = 3, WORDS = 4;
    // contenitori: come si raccolgono le app (0 = il modo tipico di ogni disposizione)
    static final int NONE = 1, SINGLE = 2, PER_ROW = 3, PER_APP = 4, PER_LETTER = 5;
    /** Forma con gli angoli scelti a mano. */
    static final int CUSTOM = 7;
    // apertura di una sezione (0 = scheda al centro)
    static final int ZOOM = 1, INLINE = 2, FULL = 3;

    String style = "pixel";
    int cols, names = 2, shape, glance, cards = 2, open, tint, enter, top, bar, box, gap;
    /** 1 = i contenitori di app compaiono anche in ordine alfabetico e a pagine. */
    int folders;
    float icon = 1f;

    /** Aspetto in uso. */
    static DrawerLook now = new DrawerLook();

    static String[] styleNames() {
        return new String[]{T.t("Alfabetico"), T.t("A pagine"), T.t("Libreria"), T.t("A sezioni")};
    }

    static String[] shapeNames() {
        return new String[]{T.t("Arrotondata"), "Squircle", T.t("Morbida"), T.t("Squadrata"), T.t("Foglia"), T.t("Goccia"), T.t("Arco"), T.t("Su misura")};
    }

    /** Modi di raccogliere le app per una disposizione; il numero della voce è il valore dell'impostazione. */
    static String[] boxNames(String style) {
        if ("library".equals(style)) return new String[]{T.t("Un riquadro per sezione"), T.t("Senza riquadri"), T.t("Un riquadro unico"), T.t("Uno per riga"), T.t("Riquadri con il nome dentro")};
        String[] n = {T.t("Automatici"), T.t("Senza riquadri"), T.t("Un riquadro unico"), T.t("Uno per riga"), T.t("Uno per app")};
        if (!"pixel".equals(style)) return n;
        n = java.util.Arrays.copyOf(n, 6);
        n[5] = T.t("Uno per lettera");
        return n;
    }

    /** Come si raccolgono le app adesso. */
    int boxes() {
        if (box == 0) return "sections".equals(style) ? SINGLE : "library".equals(style) ? 0 : NONE;
        if (box == PER_LETTER && !"pixel".equals(style)) return "library".equals(style) ? 0 : SINGLE;
        return box;
    }

    /** Spazio tra un contenitore e l'altro (dp). */
    int gap() {
        return gap == 1 ? 3 : gap == 2 ? 14 : 8;
    }

    static String[] glanceNames() {
        return new String[]{T.t("Quattro app"), T.t("Nove app"), T.t("Una fila di app"), T.t("Solo il simbolo"), T.t("I nomi delle app")};
    }

    static String[] openNames() {
        return new String[]{T.t("Scheda al centro"), T.t("Si espande dal riquadro"), T.t("Dentro la pagina"), T.t("A schermo intero")};
    }

    static String[] enterNames() {
        return new String[]{T.t("Come gli altri menu"), T.t("Sale dal basso"), T.t("Zoom"), T.t("Dissolvenza"), T.t("A cascata")};
    }

    private static int in(int v, int max) {
        return Math.max(0, Math.min(max, v));
    }

    private static String styleOf(String s) {
        return java.util.Arrays.asList(STYLES).contains(s) ? s : "pixel";
    }

    static DrawerLook read(SharedPreferences p) {
        DrawerLook d = new DrawerLook();
        d.style = styleOf(p.getString("drawerStyle", "pixel"));
        d.set(p.getInt("drawerCols", 0), p.getFloat("drawerIcon", 1f), p.getInt("drawerNames", 2), p.getInt("drawerShape", 0), p.getInt("drawerGlance", 0),
                p.getInt("drawerCards", 2), p.getInt("drawerSecOpen", 0), p.getInt("drawerTint", 0), p.getInt("drawerEnter", 0), p.getInt("drawerTop", 0), p.getInt("drawerBar", 0),
                p.getInt("drawerBox", 0), p.getInt("drawerGap", 0), p.getInt("drawerTopR", 40), p.getInt("drawerBotR", 16), p.getInt("drawerFolders", 0));
        return d;
    }

    static DrawerLook read(JSONObject v) {
        DrawerLook d = new DrawerLook();
        d.style = styleOf(v.optString("drawerStyle", "pixel"));
        d.set(v.optInt("drawerCols", 0), (float) v.optDouble("drawerIcon", 1), v.optInt("drawerNames", 2), v.optInt("drawerShape", 0), v.optInt("drawerGlance", 0),
                v.optInt("drawerCards", 2), v.optInt("drawerSecOpen", 0), v.optInt("drawerTint", 0), v.optInt("drawerEnter", 0), v.optInt("drawerTop", 0), v.optInt("drawerBar", 0),
                v.optInt("drawerBox", 0), v.optInt("drawerGap", 0), v.optInt("drawerTopR", 40), v.optInt("drawerBotR", 16), v.optInt("drawerFolders", 0));
        return d;
    }

    static DrawerLook ready(String style) {
        DrawerLook d = new DrawerLook();
        d.style = style;
        return d;
    }

    private void set(int cols, float icon, int names, int shape, int glance, int cards, int open, int tint, int enter, int top, int bar,
                     int box, int gap, int topR, int botR, int folders) {
        this.cols = in(cols, 7);
        this.icon = Math.max(0.75f, Math.min(1.4f, icon));
        this.names = in(names, 2);
        // gli angoli su misura viaggiano dentro il numero della forma: 100 e più
        this.shape = in(shape, CUSTOM) == CUSTOM ? 100 * (1 + in(topR, 90)) + in(botR, 90) : in(shape, CUSTOM);
        this.glance = in(glance, 4);
        this.cards = Math.max(1, in(cards, 3));
        this.open = in(open, 3);
        this.tint = in(tint, 3);
        this.enter = in(enter, 4);
        this.top = in(top, 1);
        this.bar = in(bar, 2);
        this.box = in(box, 5);
        this.folders = in(folders, 1);
        this.gap = in(gap, 2);
    }

    // ---------- stili salvati ----------

    static JSONArray saved(SharedPreferences p) {
        try {
            return new JSONArray(p.getString("drawerSaved", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Le scelte di adesso; quelle lasciate al valore di partenza non si scrivono. */
    static JSONObject capture(SharedPreferences p) {
        JSONObject o = new JSONObject();
        try {
            java.util.Map<String, ?> all = p.getAll();
            for (String[] k : KEYS) {
                Object v = all.get(k[0]);
                if (v instanceof Float) o.put(k[0], (double) (Float) v);
                else if (v != null) o.put(k[0], v);
            }
        } catch (Exception ignored) {
        }
        return o;
    }

    static void apply(SharedPreferences p, JSONObject v) {
        SharedPreferences.Editor e = p.edit();
        for (String[] k : KEYS) {
            if (!v.has(k[0])) e.remove(k[0]);
            else if ("s".equals(k[1])) e.putString(k[0], v.optString(k[0]));
            else if ("i".equals(k[1])) e.putInt(k[0], v.optInt(k[0]));
            else e.putFloat(k[0], (float) v.optDouble(k[0], 1));
        }
        e.apply();
    }

    /** Vero se le due serie di scelte danno lo stesso cassetto. */
    static boolean same(JSONObject a, JSONObject b) {
        DrawerLook x = read(a), y = read(b);
        return x.sign().equals(y.sign()) && a.optInt("drawerBgL", 0) == b.optInt("drawerBgL", 0);
    }

    private String sign() {
        return style + cols + "," + Math.round(icon * 100) + "," + names + "," + shape + "," + glance + cards + open + tint + enter + top + bar + box + gap + folders;
    }

    // ---------- forme e colori ----------

    /** Contorno di un riquadro largo w e alto h. */
    static Path path(int shape, float l, float t, float r, float b, float dp, boolean smooth) {
        float m = Math.min(r - l, b - t) / 2f;
        if (shape == 1) return Theme.smoothRect(l, t, r, b, Math.min(m, 46 * dp));
        if (shape == 0 && smooth) return Theme.smoothRect(l, t, r, b, Math.min(m, 28 * dp));
        float[] c;
        if (shape >= 100) {
            float a = shape / 100 - 1, z = shape % 100;
            c = new float[]{a, a, z, z};
        } else switch (shape) {
            case 2: c = new float[]{16, 16, 16, 16}; break;
            case 3: c = new float[]{5, 5, 5, 5}; break;
            case 4: c = new float[]{44, 10, 44, 10}; break;
            case 5: c = new float[]{40, 40, 8, 40}; break;
            case 6: c = new float[]{72, 72, 14, 14}; break;
            default: c = new float[]{28, 28, 28, 28};
        }
        float[] q = new float[8];
        for (int i = 0; i < 4; i++) q[i * 2] = q[i * 2 + 1] = Math.min(m, c[i] * dp);
        Path p = new Path();
        p.addRoundRect(new RectF(l, t, r, b), q, Path.Direction.CW);
        return p;
    }

    static float pill(int shape) {
        return shape >= 100 ? Math.min(28, shape / 100 - 1) : shape == 3 ? 8 : shape == 2 ? 18 : 28;
    }

    /** Colore del riquadro numero i. */
    int color(Theme th, int i) {
        if (tint >= 2) return 0;
        if (tint == 1) {
            // con il tema chiaro un tono più scuro dei contenitori: le icone a tema hanno proprio quel colore e sparirebbero
            int[] c = th.light ? new int[]{th.palette.tone(Palette.A1, 80), th.palette.tone(Palette.A2, 80), th.palette.tone(Palette.A3, 80)}
                    : new int[]{th.tileAlt, th.secondaryContainer, th.tertiaryContainer};
            return th.glassUi ? Theme.alpha(0xFF000000 | c[i % 3], 0.75f) : 0xFF000000 | c[i % 3];
        }
        return th.glassUi ? Theme.alpha(0xFF000000 | th.surfaceHigh, 0.7f) : th.surfaceHigh;
    }

    int ink(Theme th, int i) {
        if (tint != 1) return th.onTile;
        return i % 3 == 0 ? th.onTileAlt : i % 3 == 1 ? th.onSecondaryContainer : th.palette.tone(Palette.A3, th.light ? 10 : 90);
    }

    /** Solo il bordo del riquadro. */
    private static void edge(Canvas c, Theme th, Paint p, Path path, float dp) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * dp);
        p.setColor(Theme.alpha(th.onTile, 0.32f));
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    Drawable card(Theme th, int color, float dp) {
        final int sh = shape;
        final boolean line = tint == 3;
        return new Drawable() {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                p.setColor(color);
                if (color != 0) c.drawPath(path(sh, b.left, b.top, b.right, b.bottom, dp, th.smooth), p);
                else if (line) edge(c, th, p, path(sh, b.left + dp, b.top + dp, b.right - dp, b.bottom - dp, dp, th.smooth), dp);
            }

            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Righe e colonne di app nel riquadro chiuso. */
    int[] grid() {
        if (glance == NINE) return cards == 1 ? new int[]{2, 5} : new int[]{3, 3};
        if (glance == ROW) return new int[]{1, cards == 1 ? 5 : cards == 2 ? 3 : 2};
        return cards == 1 ? new int[]{1, 4} : new int[]{2, 2};
    }

    // ---------- miniatura ----------

    /** Disegno in piccolo del cassetto, con le icone vere: serve nelle impostazioni e nell'editor. */
    static final class Thumb extends View {
        private final Theme th;
        private final java.util.function.IntFunction<Bitmap> icons;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        DrawerLook look;
        boolean on;

        Thumb(Context c, Theme th, DrawerLook look, java.util.function.IntFunction<Bitmap> icons) {
            super(c);
            this.th = th;
            this.look = look;
            this.icons = icons;
        }

        private void box(Canvas c, float l, float t, float rr, float b, float q, int col) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            r.set(l, t, rr, b);
            c.drawRoundRect(r, q, q, p);
        }

        private void app(Canvas c, int i, float cx, float cy, float s) {
            Bitmap b = icons.apply(i);
            r.set(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f);
            p.setColor(0xFFFFFFFF);
            if (b != null) c.drawBitmap(b, null, r, p);
            else {
                p.setColor(th.secondaryContainer);
                c.drawOval(r, p);
            }
        }

        /** Un riquadro della miniatura, con la forma, il colore o il solo bordo scelti. */
        private void face(Canvas c, int n, float l, float t, float rr, float b, float k) {
            int col = look.color(th, n);
            Path q = path(look.shape, l, t, rr, b, k, th.smooth);
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            if (col != 0) c.drawPath(q, p);
            else if (look.tint == 3) edge(c, th, p, q, k * 1.4f);
        }

        /** Griglia di app nei contenitori scelti; restituisce la y sotto l'ultima riga. */
        private float apps(Canvas c, float l, float t, float w, float bottom, int first, int max, int mode, float k) {
            int n = look.cols > 0 ? look.cols : AppSections.cols();
            float gap = look.gap() * k * 1.1f, in = mode == NONE ? 0 : mode == PER_APP ? gap * 0.35f : 4 * k;
            float cell = (w - in * 2) / n, s = cell * 0.62f * Math.min(1.25f, look.icon), h = s + (look.names == 0 ? cell * 0.3f : cell * 0.52f);
            int[] letters = {2, n + 1, 1, n, 3, n + 2, 2, 1, n};
            float y = t;
            for (int i = 0, g = 0; i < max && y + s < bottom; g++) {
                int count = mode == PER_LETTER ? letters[g % letters.length] : mode == PER_ROW || mode == PER_APP ? n : max;
                count = Math.min(count, max - i);
                int rows = (count + n - 1) / n;
                if (mode > NONE && mode != PER_APP) {
                    float head = cell * 0.24f;
                    face(c, g, l, y, l + w, Math.min(bottom + (mode == SINGLE ? 0 : h), y + rows * h + head), k);
                    y += head;
                }
                for (int q = 0; q < count && y + s < bottom; q++) {
                    float cx = l + in + cell * (q % n + 0.5f);
                    if (mode == PER_APP) face(c, q % n, cx - cell / 2f + in, y, cx + cell / 2f - in, y + h + cell * 0.1f, k * 0.7f);
                    app(c, first + i + q, cx, y + s / 2f + (mode == PER_APP ? cell * 0.14f : 0), s);
                    if (look.names > 0) {
                        float ny = y + s + (mode == PER_APP ? cell * 0.24f : cell * 0.12f);
                        box(c, cx - cell * 0.28f, ny, cx + cell * 0.28f, ny + cell * 0.08f, cell * 0.04f, Theme.alpha(th.onTile, 0.4f));
                    }
                    if (q % n == n - 1 || q == count - 1) y += h;
                }
                if (mode == PER_APP) y += cell * 0.1f + gap * 0.6f;
                else if (mode > NONE) y += gap;
                i += count;
            }
            return y;
        }

        @Override
        protected void onDraw(Canvas c) {
            float W = getWidth(), H = getHeight(), dp = getResources().getDisplayMetrics().density, u = W / 100f, k = u / 3.6f;
            c.save();
            Path clip = new Path();
            clip.addRoundRect(0, 0, W, H, u * 13, u * 13, Path.Direction.CW);
            c.clipPath(clip);
            c.drawColor(0xFF000000 | th.bg);
            float pad = u * 7, w = W - pad * 2, y = u * 9;
            if (!"sections".equals(look.style)) {
                float ph = u * 13;
                box(c, pad, y, W - pad, y + ph, Math.min(ph / 2f, pill(look.shape) * k), th.surfaceHigh);
                p.setColor(th.sub);
                c.drawCircle(pad + u * 8, y + ph / 2f, u * 2, p);
                y += ph + u * 6;
            }
            switch (look.style) {
                case "library": {
                    int n = look.cards;
                    float gap = look.gap() * u * 0.62f, cw = (w - gap * (n - 1)) / n;
                    int[] g = look.grid();
                    boolean flat = look.glance >= SYMBOL;
                    float cell = (cw - u * 5) / g[1], ch = flat ? (n == 1 ? u * 20 : cw * (look.glance == WORDS ? 0.86f : 0.66f)) : cell * g[0] + u * 5;
                    int bx = look.boxes();
                    if (bx == SINGLE) face(c, 0, pad - u * 3, y - u * 3, W - pad + u * 3, H + u * 20, k);
                    for (int i = 0; y < H && i < 12; i++) {
                        float x = pad + (i % n) * (cw + gap);
                        if (bx == PER_ROW && i % n == 0) face(c, i / n, pad - u * 2, y - u * 2, W - pad + u * 2, y + ch + u * 6.4f, k);
                        if (bx == 0 || bx == PER_APP) face(c, i, x, y, x + cw, y + ch + (bx == PER_APP ? u * 6.8f : 0), k);
                        if (look.glance == SYMBOL) {
                            p.setColor(look.ink(th, i));
                            String[][] sy = {SectionIcons.PEOPLE, SectionIcons.GLOBE, SectionIcons.MUSIC, SectionIcons.CAMERA, SectionIcons.STAR, SectionIcons.LEAF};
                            Draw.icon(c, sy[i % sy.length], x + cw / 2f, y + ch / 2f, Math.min(ch, cw) * 0.5f, p, look.ink(th, i), look.ink(th, i));
                        } else if (look.glance == WORDS) {
                            for (int q = 0; q < 3; q++) box(c, x + cw * 0.14f, y + ch * (0.22f + q * 0.24f), x + cw * (0.7f - q * 0.1f), y + ch * (0.22f + q * 0.24f) + u * 2.4f, u, Theme.alpha(look.ink(th, i), 0.7f));
                        } else for (int q = 0; q < g[0] * g[1]; q++) app(c, i * 3 + q, x + u * 2.5f + cell * (q % g[1] + 0.5f), y + u * 2.5f + cell * (q / g[1] + 0.5f), cell * 0.76f);
                        box(c, x + cw * 0.28f, y + ch + u * 2.6f, x + cw * 0.72f, y + ch + u * 4.6f, u, Theme.alpha(th.onTile, 0.45f));
                        if (i % n == n - 1) y += ch + u * 5 + gap * 0.8f + (bx == PER_APP ? u * 2 : 0);
                    }
                    break;
                }
                case "sections": {
                    float bh = u * 19, by = H - bh - u * 6, top = H * 0.42f;
                    box(c, pad + u * 3, top - u * 15, pad + u * 50, top - u * 8, u * 2, Theme.alpha(th.onTile, 0.85f));
                    if (look.boxes() == SINGLE) {
                        face(c, 0, pad, top, W - pad, by - u * 4, k);
                        apps(c, pad + u * 2, top + u * 5, w - u * 4, by - u * 5, 0, 40, NONE, k);
                    } else apps(c, pad, top, w, by - u * 10, 0, 40, look.boxes(), k);
                    box(c, pad, by, W - pad, by + bh, look.shape == 3 ? u * 3 : bh / 2f, th.surfaceHigh);
                    for (int i = 0; i < 4; i++) {
                        float x = pad + w * (i + 0.5f) / 4f;
                        if (i == 0) box(c, x - u * 8, by + u * (look.bar == 0 ? 3 : 5), x + u * 8, by + u * (look.bar == 0 ? 11.5f : 14), u * 4.5f, th.secondaryContainer);
                        if (look.bar != 2) {
                            p.setColor(i == 0 ? th.onSecondaryContainer : th.sub);
                            c.drawCircle(x, by + (look.bar == 0 ? u * 7.2f : bh / 2f), u * 2.3f, p);
                        }
                        if (look.bar != 1) box(c, x - u * 6, by + (look.bar == 0 ? u * 13.6f : bh / 2f - u), x + u * 6, by + (look.bar == 0 ? u * 15.4f : bh / 2f + u), u, Theme.alpha(th.onTile, i == 0 ? 0.9f : 0.5f));
                    }
                    break;
                }
                case "pages":
                    apps(c, pad, y, w, H - u * 14, 0, 60, look.boxes(), k);
                    for (int i = 0; i < 3; i++) {
                        p.setColor(i == 0 ? th.accent : Theme.alpha(th.onTile, 0.3f));
                        c.drawCircle(W / 2f + (i - 1) * u * 6, H - u * 8, u * 1.6f, p);
                    }
                    break;
                default:
                    if (look.top == 0) {
                        y = apps(c, pad, y, w, H, 4, look.cols > 0 ? look.cols : AppSections.cols(), look.boxes() == PER_LETTER ? PER_ROW : look.boxes(), k);
                        if (look.boxes() == NONE) {
                            box(c, pad + u * 3, y, W - pad - u * 3, y + Math.max(1, u * 0.7f), 0, Theme.alpha(th.onTile, 0.2f));
                            y += u * 5;
                        }
                    }
                    apps(c, pad, y, w, H + u * 20, 0, 60, look.boxes(), k);
            }
            c.restore();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(on ? 3 * dp : dp);
            p.setColor(on ? th.accent : Theme.alpha(th.onTile, 0.16f));
            float in = p.getStrokeWidth() / 2f;
            r.set(in, in, W - in, H - in);
            c.drawRoundRect(r, u * 13 - in, u * 13 - in, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    private DrawerLook() {}
}
