package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Il cassetto delle app diviso in sezioni: pagine orizzontali (una per sezione, poi "Tutte le app"
 * e la pagina "+") e la barra delle sezioni in basso.
 */
class AppSections extends LinearLayout {
    interface Host extends AppTile.Source, Sections.LabelSource {
        Theme theme();
        Set<String> hiddenKeys();
        List<HomeActivity.AppEntry> apps();
        void launchKey(String key, View v);
        void appLongPress(String key, View icon);
        void folderClick(Sections.Entry f, View icon);
        void folderLongPress(Sections.Entry f);
        void folderDrag(Sections.Entry f, View icon);
        void sectionMenu(int index);
        void allMenu();
        void newSection();
        void search();
        void openBrowser();
        void openStore(boolean fdroid);
        Bitmap storeIcon(boolean fdroid, int size);
        /** Apre l'elenco completo delle app di una sezione (stile Libreria). */
        void openSectionApps(String title, List<String> keys, View from);
        /** App installata da poco e mai aperta: ha un punto accanto al nome, come sui Pixel. */
        default boolean isNewApp(String key) { return false; }
        /** Lo Spazio privato di Android esiste: nel cassetto c'è il lucchetto che lo apre. */
        default boolean hasPrivate() { return false; }
        default void openPrivate() {}
    }

    /** Cella sotto il dito durante un trascinamento. */
    static final class Hit {
        Cell cell;
        Sections.Entry entry;
        boolean center, after;
    }

    private final Host host;
    private final Theme th;
    private final float dp;
    private final Pager pager;
    private final HorizontalScrollView barScroll;
    private final LinearLayout bar;
    private Sections model;
    private boolean alpha = true, showAll = true;
    /** Cassetto come sui Pixel: un solo elenco alfabetico, ricerca in alto e app suggerite, senza sezioni. */
    private boolean pixel;
    /** Stile del cassetto: "pixel", "pages" (alfabetico a pagine orizzontali), "library" (sezioni a riquadri) o "sections". */
    private String style = "sections";
    private int pagedCount = 1;
    private int current;
    private final List<List<Cell>> cells = new ArrayList<>();
    private final List<ScrollView> scrolls = new ArrayList<>();
    private Cell hiCell;
    private int hiTab = -1;

    AppSections(Context c, Host host) {
        super(c);
        this.host = host;
        this.th = host.theme();
        dp = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        pager = new Pager(c);
        pager.setListener(p -> {
            current = p;
            updateTabs();
        });
        addView(pager, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        barScroll = new HorizontalScrollView(c);
        barScroll.setHorizontalScrollBarEnabled(false);
        barScroll.setOverScrollMode(OVER_SCROLL_NEVER);
        bar = new LinearLayout(c);
        bar.setOrientation(HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        barScroll.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(BAR_H)));
        // barra di navigazione di Material 3: contenitore tonale a pillola
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF000000 | th.surfaceHigh);
        bg.setCornerRadius(px(BAR_H / 2f));
        barScroll.setBackground(bg);
        barScroll.setClipToOutline(true);
        LayoutParams bl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(BAR_H));
        bl.topMargin = px(8);
        bl.bottomMargin = px(12);
        addView(barScroll, bl);
    }

    /** Colonne del cassetto scelte nelle impostazioni; 0 = come la home. */
    static int COLS = 0;

    /** Misura delle icone del cassetto rispetto a quelle della home; righe del nome (0 = nascosto). */
    static float ICON = 1f;
    static int NAMES = 2;

    static int cols() {
        return COLS > 0 ? COLS : TileGrid.COLS;
    }

    /** Altezza della barra delle sezioni (dp): simbolo con indicatore e nome sotto. */
    private static final int BAR_H = 72;

    private static int barH() {
        return look().bar == 0 ? BAR_H : 56;
    }

    private int px(float v) {
        return Math.round(v * dp);
    }

    void setEdgeGuard(int l, int r) {
        pager.setEdgeGuard(l, r);
    }

    void setModel(Sections m, boolean alpha, boolean showAll) {
        setModel(m, alpha, showAll, false);
    }

    void setModel(Sections m, boolean alpha, boolean showAll, boolean pixel) {
        setModel(m, alpha, showAll, pixel ? "pixel" : "sections");
    }

    void setModel(Sections m, boolean alpha, boolean showAll, String style) {
        this.model = m;
        this.alpha = alpha;
        this.style = style;
        this.pixel = !"sections".equals(style); // tutti gli stili tranne "A sezioni" non hanno la barra in basso
        this.showAll = showAll || pixel;
        barScroll.setVisibility(pixel ? GONE : VISIBLE);
        barScroll.getLayoutParams().height = px(barH());
        barScroll.getBackground().mutate();
        ((GradientDrawable) barScroll.getBackground()).setCornerRadius(px(look().shape == 3 ? 10 : barH() / 2f));
    }

    int sectionCount() {
        return model == null || pixel ? 0 : model.list.size();
    }

    /** Pagine "vere" (sezioni + eventuale Tutte), senza la pagina "+". */
    int realPages() {
        if ("pages".equals(style)) return pagedCount;
        return sectionCount() + (showAll ? 1 : 0);
    }

    int current() {
        return current;
    }

    /** Indice della sezione mostrata, -1 se è "Tutte le app" o la pagina "+". */
    int currentSection() {
        return current < sectionCount() ? current : -1;
    }

    void snapTo(int page) {
        pager.snapTo(page);
    }

    void setPageNow(int page) {
        current = Math.max(0, Math.min(page, realPages()));
        pager.setPageNow(current);
        updateTabs();
    }

    boolean canScrollUp() {
        if (current >= scrolls.size()) return false;
        return scrolls.get(current).canScrollVertically(-1);
    }

    // =====================================================================
    // costruzione
    // =====================================================================

    void rebuild() {
        if (model == null) return;
        int keep = current;
        // si ricorda quanto ogni pagina era scorsa (dal fondo) per non farla saltare
        final int[] fromBottom = new int[scrolls.size()];
        for (int i = 0; i < scrolls.size(); i++) {
            ScrollView sv = scrolls.get(i);
            View ch = sv.getChildAt(0);
            fromBottom[i] = ch == null ? 0 : Math.max(0, ch.getHeight() - sv.getHeight() - sv.getScrollY());
        }
        final boolean visible = isShown() && getWidth() > 0;
        pager.removeAllViews();
        cells.clear();
        scrolls.clear();
        hiCell = null;
        Set<String> hidden = host.hiddenKeys();
        if (pixel) {
            if ("library".equals(style)) addLibraryPage(hidden);
            else if ("pages".equals(style)) addPagedPages(hidden);
            else addPixelPage(hidden);
            current = 0;
            pager.post(() -> pager.setPageNow(0));
            return;
        }
        for (int i = 0; i < model.list.size(); i++) {
            Sections.Section s = model.list.get(i);
            List<Sections.Entry> vis = Sections.visible(s, hidden, alpha, host);
            final int idx = i;
            addPage(T.t(s.name), vis, s, () -> host.sectionMenu(idx));
        }
        if (showAll) {
            List<Sections.Entry> all = new ArrayList<>();
            for (HomeActivity.AppEntry a : host.apps()) {
                if (hidden.contains(a.key)) continue;
                Sections.Entry e = new Sections.Entry();
                e.app = a.key;
                all.add(e);
            }
            addPage(T.t("Tutte le app"), all, null, host::allMenu);
        }
        addPlusPage();
        buildBar();
        current = Math.max(0, Math.min(keep, realPages()));
        pager.post(() -> {
            pager.setPageNow(current);
            updateTabs();
            for (int i = 0; i < Math.min(fromBottom.length, scrolls.size()); i++) {
                final ScrollView sv = scrolls.get(i);
                final int off = fromBottom[i];
                if (off > 0) sv.post(() -> {
                    View ch = sv.getChildAt(0);
                    if (ch != null) sv.scrollTo(0, Math.max(0, ch.getHeight() - sv.getHeight() - off));
                });
            }
        });
        if (visible) {
            pager.setAlpha(0.55f);
            pager.animate().alpha(1f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).withLayer().start();
        }
    }

    private void addPage(String title, List<Sections.Entry> entries, Sections.Section sec, Runnable menu) {
        ScrollView sv = new ScrollView(getContext());
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout col = new LinearLayout(getContext());
        col.setOrientation(VERTICAL);
        col.setGravity(Gravity.BOTTOM);
        col.setPadding(px(4), px(8), px(4), px(4));
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // in alto: titolo con il numero di app, poi i pulsanti a pillola; sotto, le app in una scheda tonale
        col.addView(titleRow(title, entries.size(), menu));
        col.addView(actionsRow());
        List<Cell> list = new ArrayList<>();
        LinearLayout card = entries.isEmpty() ? container(col, scrolls.size()) : null;
        fillApps(col, entries, sec, list, look().boxes(), scrolls.size());
        if (entries.isEmpty()) {
            TextView empty = new TextView(getContext());
            empty.setText(sec == null ? T.t("Nessuna app") : T.t("Sezione vuota: trascina un'app sull'icona di questa sezione nella barra in basso"));
            empty.setTextColor(th.sub);
            empty.setTypeface(th.bodyFace);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setPadding(px(16), px(16), px(16), px(20));
            card.addView(empty);
        }
        cells.add(list);
        scrolls.add(sv);
        pager.addView(sv);
        sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
    }

    /** Ricerca a pillola in cima al cassetto (tocco: ricerca universale; pressione: menu del cassetto). */
    private View searchPill() {
        LinearLayout pill = new LinearLayout(getContext());
        pill.setOrientation(HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(px(18), 0, px(18), 0);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(th.glassUi ? Theme.alpha(0xFF000000 | th.surfaceHigh, 0.7f) : th.surfaceHigh);
        pb.setCornerRadius(px(DrawerLook.pill(look().shape)));
        pill.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), pb, null));
        ImageView lens = new ImageView(getContext());
        lens.setImageBitmap(SectionIcons.bitmap(SectionIcons.SEARCH, px(24), th.onTile, th.accent, 0));
        pill.addView(lens, new LayoutParams(px(24), px(24)));
        TextView hint = new TextView(getContext());
        hint.setText(T.t("Cerca app, contatti, impostazioni e web"));
        hint.setTextColor(th.sub);
        hint.setTypeface(th.bodyFace);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setPadding(px(14), 0, 0, 0);
        pill.addView(hint, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (host.hasPrivate()) {
            ImageView lock = new ImageView(getContext());
            lock.setImageBitmap(SectionIcons.bitmap(SectionIcons.LOCK, px(24), th.onTile, th.accent, 0));
            lock.setPadding(px(12), px(12), px(12), px(12));
            lock.setContentDescription(T.t("Spazio privato"));
            lock.setOnClickListener(v -> host.openPrivate());
            pill.addView(lock, new LayoutParams(px(48), px(48)));
            pill.setPadding(px(18), 0, px(4), 0);
        }
        pill.setOnClickListener(v -> host.search());
        pill.setOnLongClickListener(v -> {
            host.allMenu();
            return true;
        });
        LayoutParams pl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56));
        pl.leftMargin = px(8);
        pl.rightMargin = px(8);
        pl.topMargin = px(8);
        pl.bottomMargin = px(16);
        pill.setLayoutParams(pl);
        return pill;
    }

    /** Tutte le app visibili, in ordine alfabetico. */
    private List<HomeActivity.AppEntry> sortedApps(Set<String> hidden) {
        List<HomeActivity.AppEntry> apps = new ArrayList<>();
        for (HomeActivity.AppEntry a : host.apps()) if (!hidden.contains(a.key)) apps.add(a);
        final Collator coll = Collator.getInstance(T.loc());
        Collections.sort(apps, (x, y) -> coll.compare(x.label, y.label));
        return apps;
    }

    /** Voci dell'elenco alfabetico: le app e, se scelto, i contenitori al posto delle app che raccolgono. */
    private List<Sections.Entry> mixed(Set<String> hidden) {
        List<HomeActivity.AppEntry> apps = sortedApps(hidden);
        if (look().folders == 0 || model == null) return entries(apps);
        Set<String> inside = new HashSet<>();
        List<Sections.Entry> out = new ArrayList<>();
        for (Sections.Section s : model.list) {
            for (Sections.Entry e : Sections.visible(s, hidden, false, host)) {
                if (!e.isFolder()) continue;
                out.add(e);
                inside.addAll(e.apps);
            }
        }
        for (Sections.Entry e : entries(apps)) if (!inside.contains(e.app)) out.add(e);
        final Collator coll = Collator.getInstance(T.loc());
        Collections.sort(out, (x, y) -> coll.compare(x.isFolder() ? T.t(x.name) : host.labelFor(x.app), y.isFolder() ? T.t(y.name) : host.labelFor(y.app)));
        return out;
    }

    /** Stile "A pagine": l'elenco alfabetico diviso in pagine da scorrere di lato, come su One UI. */
    private void addPagedPages(Set<String> hidden) {
        List<Sections.Entry> apps = mixed(hidden);
        int cols = cols();
        int avail = getHeight() > 0 ? getHeight() : Math.round(getResources().getDisplayMetrics().heightPixels * 0.7f);
        int cellH = Math.min(px(54 * AppTile.SCALE), Math.round((getResources().getDisplayMetrics().widthPixels - px(40))
                / (float) cols * 0.78f)) + px(54);
        final int mode = look().boxes();
        if (mode == DrawerLook.PER_ROW) cellH += px(12 + look().gap());
        else if (mode == DrawerLook.PER_APP) cellH += px(look().gap());
        int rowsPer = Math.max(3, (avail - px(mode == DrawerLook.SINGLE ? 100 : 80)) / Math.max(1, cellH));
        int per = rowsPer * cols;
        pagedCount = Math.max(1, (apps.size() + per - 1) / per);
        for (int pg = 0; pg < pagedCount; pg++) {
            ScrollView sv = new ScrollView(getContext());
            sv.setFillViewport(true);
            sv.setVerticalScrollBarEnabled(false);
            LinearLayout col = new LinearLayout(getContext());
            col.setOrientation(VERTICAL);
            col.setPadding(px(4), px(4), px(4), px(8));
            sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            col.addView(searchPill());
            List<Cell> list = new ArrayList<>();
            int from = pg * per, to = Math.min(apps.size(), from + per);
            fillApps(col, apps.subList(from, to), null, list, mode, pg);
            // numero di pagina in fondo
            TextView num = new TextView(getContext());
            num.setText((pg + 1) + " / " + pagedCount);
            num.setTextColor(th.sub);
            num.setTypeface(th.bodyFace);
            num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            num.setGravity(Gravity.CENTER);
            num.setPadding(0, px(8), 0, 0);
            col.addView(num, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            cells.add(list);
            scrolls.add(sv);
            pager.addView(sv);
        }
        if (getHeight() == 0) post(() -> {
            if (getHeight() > 0) rebuild(); // ora si sa quanto spazio c'è: si ricalcolano le righe per pagina
        });
    }

    /** Prepara una pagina che scorre, con la ricerca a pillola in cima; restituisce la colonna da riempire. */
    private LinearLayout searchPage(ScrollView sv) {
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(getContext());
        col.setOrientation(VERTICAL);
        col.setPadding(px(4), px(4), px(4), px(24));
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(searchPill());
        return col;
    }

    /** Stile "Libreria": ogni sezione è un riquadro; cosa mostra da chiuso e come si apre si sceglie nell'editor del cassetto. */
    private void addLibraryPage(Set<String> hidden) {
        ScrollView sv = new ScrollView(getContext());
        LinearLayout col = searchPage(sv);
        final int mode = look().boxes();
        LinearLayout row = null, to = mode == DrawerLook.SINGLE ? container(col, 0) : col;
        int n = 0, per = look().cards;
        for (int i = 0; i < model.list.size(); i++) {
            Sections.Section s = model.list.get(i);
            List<String> keys = new ArrayList<>();
            for (Sections.Entry e : Sections.visible(s, hidden, alpha, host)) {
                if (e.isFolder()) {
                    for (String k : e.apps) if (!hidden.contains(k)) keys.add(k);
                } else if (e.app != null) keys.add(e.app);
            }
            if (keys.isEmpty()) continue;
            if (n % per == 0) {
                row = new LinearLayout(getContext());
                row.setOrientation(HORIZONTAL);
                LayoutParams rl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (mode == DrawerLook.PER_ROW) {
                    row.setBackground(cardBg(n / per));
                    row.setPadding(0, px(6), 0, 0);
                    rl.setMargins(px(4), 0, px(4), px(look().gap()));
                }
                to.addView(row, rl);
            }
            row.addView(libraryCard(s, keys, n), new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            n++;
        }
        if (row != null) for (int i = n % per; i != 0 && i < per; i++) row.addView(new View(getContext()), new LayoutParams(0, 1, 1f));
        cells.add(new ArrayList<>());
        scrolls.add(sv);
        pager.addView(sv);
    }

    private static DrawerLook look() {
        return DrawerLook.now;
    }

    /** Riquadro chiuso di una sezione. */
    private View libraryCard(Sections.Section s, List<String> keys, int n) {
        final String title = T.t(s.name);
        final DrawerLook lk = look();
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        final int mode = lk.boxes();
        final boolean inside = mode == DrawerLook.PER_APP;     // il nome sta dentro il riquadro
        int side = px(lk.cards == 3 ? Math.max(2, lk.gap() * 0.62f) : lk.gap());
        box.setPadding(side, px(inside ? lk.gap() / 2f : 6), side, px(inside ? lk.gap() / 2f : 6 + lk.gap()));
        int sw = getResources().getDisplayMetrics().widthPixels;
        // margini del cassetto (16 per lato), della colonna (4) e del riquadro: più largo verrebbe tagliato ai lati
        int card = (sw - px(32) - px(8) - px(mode == DrawerLook.SINGLE ? 16 : mode == DrawerLook.PER_ROW ? 8 : 0)) / lk.cards - side * 2, pad = px(lk.cards == 3 ? 7 : 10);
        final int ink = lk.ink(th, n);
        FrameLayout face = new FrameLayout(getContext());
        if (mode == 0) face.setBackground(lk.card(th, lk.color(th, n), dp));
        final Runnable open = () -> openSection(box, face, title, keys, n);
        int h;
        if (lk.glance == DrawerLook.SYMBOL) {
            // solo il simbolo della sezione e quante app contiene
            h = lk.cards == 1 ? px(76) : Math.round(card * 0.66f);
            LinearLayout in = new LinearLayout(getContext());
            in.setOrientation(lk.cards == 1 ? HORIZONTAL : VERTICAL);
            in.setGravity(Gravity.CENTER);
            ImageView iv = new ImageView(getContext());
            int is = Math.min(px(44), Math.round(h * 0.46f));
            iv.setImageBitmap(SectionIcons.bitmap(SectionIcons.get(s.icon), is, ink, ink, 0));
            in.addView(iv, new LayoutParams(is, is));
            TextView c = smallText(keys.size() + T.n(keys.size(), " app", " app"), ink);
            c.setAlpha(0.75f);
            LayoutParams cl = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.topMargin = lk.cards == 1 ? 0 : px(4);
            cl.leftMargin = lk.cards == 1 ? px(12) : 0;
            in.addView(c, cl);
            face.addView(in, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (lk.glance == DrawerLook.WORDS) {
            // i nomi delle prime app
            int lines = 3;
            LinearLayout in = new LinearLayout(getContext());
            in.setOrientation(VERTICAL);
            in.setGravity(Gravity.CENTER_VERTICAL);
            in.setPadding(px(16), px(12), px(12), px(12));
            boolean over = keys.size() > lines;
            for (int i = 0; i < Math.min(lines, keys.size()); i++) in.addView(smallText(host.labelFor(keys.get(i)), ink));
            if (over) {
                TextView m = smallText("+" + (keys.size() - lines), ink);
                m.setAlpha(0.7f);
                in.addView(m);
            }
            h = Math.max(px(104), lk.cards == 1 ? 0 : Math.round(card * 0.7f));
            face.addView(in, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            int[] g = lk.grid();
            int cellS = (card - pad * 2) / g[1], slots = g[0] * g[1];
            int icon = Math.min(Math.round(cellS * 0.78f), px(62));
            int cellH = Math.min(cellS, icon + px(18));
            h = cellH * g[0] + pad * 2;
            boolean more = keys.size() > slots;
            LinearLayout grid = new LinearLayout(getContext());
            grid.setOrientation(VERTICAL);
            for (int r = 0; r < g[0]; r++) {
                LinearLayout line = new LinearLayout(getContext());
                line.setOrientation(HORIZONTAL);
                for (int c = 0; c < g[1]; c++) {
                    int idx = r * g[1] + c;
                    FrameLayout slot = new FrameLayout(getContext());
                    if (idx == slots - 1 && more) {
                        slot.addView(miniApps(keys, slots - 1, icon), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                        slot.setContentDescription(T.t("Tutte le app di ") + title);
                        slot.setOnClickListener(v -> open.run());
                    } else if (idx < keys.size()) {
                        final String key = keys.get(idx);
                        ImageView iv = new ImageView(getContext());
                        iv.setImageBitmap(host.iconFor(key, icon));
                        iv.setContentDescription(host.labelFor(key));
                        slot.addView(iv, new FrameLayout.LayoutParams(icon, icon, Gravity.CENTER));
                        slot.setOnClickListener(v -> host.launchKey(key, iv));
                        slot.setOnLongClickListener(v -> {
                            host.appLongPress(key, iv);
                            return true;
                        });
                    }
                    line.addView(slot, new LayoutParams(cellS, cellH));
                }
                grid.addView(line);
            }
            FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            face.addView(grid, gl);
        }
        face.setContentDescription(T.t("Tutte le app di ") + title);
        face.setOnClickListener(v -> open.run());
        TextView t = smallText(title, inside ? ink : th.onTile);
        t.setGravity(Gravity.CENTER);
        if (inside) {
            LinearLayout all = new LinearLayout(getContext());
            all.setOrientation(VERTICAL);
            all.setBackground(lk.card(th, lk.color(th, n), dp));
            all.addView(face, new LayoutParams(card, h));
            t.setPadding(px(10), 0, px(10), px(12));
            t.setTypeface(th.labelFace);
            t.setOnClickListener(v -> open.run());
            all.addView(t, new LayoutParams(card, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(all);
            return box;
        }
        box.addView(face, new LayoutParams(card, h));
        t.setPadding(0, px(6), 0, 0);
        t.setOnClickListener(v -> open.run());
        box.addView(t, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private TextView smallText(String s, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(color);
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** Le app che non entrano nel riquadro, in piccolo: due per riga. */
    private View miniApps(List<String> keys, int from, int icon) {
        LinearLayout mini = new LinearLayout(getContext());
        mini.setOrientation(VERTICAL);
        int ms = Math.round(icon * 0.46f);
        for (int mr = 0; mr < 2; mr++) {
            LinearLayout ml = new LinearLayout(getContext());
            ml.setOrientation(HORIZONTAL);
            for (int mc = 0; mc < 2; mc++) {
                int k = from + mr * 2 + mc;
                ImageView iv = new ImageView(getContext());
                if (k < keys.size()) iv.setImageBitmap(host.iconFor(keys.get(k), ms));
                LayoutParams il = new LayoutParams(ms, ms);
                il.setMargins(px(1), px(1), px(1), px(1));
                ml.addView(iv, il);
            }
            mini.addView(ml);
        }
        return mini;
    }

    /** Apre una sezione nel modo scelto: una scheda, dal riquadro, dentro la pagina o a schermo intero. */
    private void openSection(View box, View face, String title, List<String> keys, int n) {
        if (look().open != DrawerLook.INLINE || !(box.getParent() instanceof LinearLayout)) {
            host.openSectionApps(title, keys, face);
            return;
        }
        LinearLayout row = (LinearLayout) box.getParent(), col = (LinearLayout) row.getParent();
        int at = col.indexOfChild(row) + 1;
        View old = col.findViewWithTag("aperta");
        if (old != null) {
            boolean mine = title.contentEquals(old.getContentDescription());
            int oi = col.indexOfChild(old);
            col.removeView(old);
            if (mine) return;
            if (oi < at) at--;
        }
        LinearLayout in = new LinearLayout(getContext());
        in.setOrientation(VERTICAL);
        in.setTag("aperta");
        in.setContentDescription(title);
        in.setPadding(px(6), px(12), px(6), px(6));
        in.setBackground(look().card(th, look().tint >= 2 ? th.surfaceHigh : look().color(th, n), dp));
        TextView t = smallText(title, look().tint == 2 ? th.onTile : look().ink(th, n));
        t.setTypeface(th.labelFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setPadding(px(14), 0, px(14), px(4));
        in.addView(t);
        int cols = cols();
        LinearLayout line = null;
        for (int i = 0; i < keys.size(); i++) {
            if (i % cols == 0) {
                line = new LinearLayout(getContext());
                line.setOrientation(HORIZONTAL);
                in.addView(line, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            Sections.Entry e = new Sections.Entry();
            e.app = keys.get(i);
            line.addView(cell(e, null, 1), new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        for (int i = keys.size() % cols; i != 0 && i < cols; i++) line.addView(new View(getContext()), new LayoutParams(0, 1, 1f));
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(px(8), 0, px(8), px(16));
        col.addView(in, at, lp);
        // si apre dal bordo in alto, sotto il riquadro toccato
        in.setPivotY(0);
        in.setPivotX(row.getLeft() + box.getLeft() + box.getWidth() / 2f);
        in.setAlpha(0f);
        in.setScaleX(0.86f);
        in.setScaleY(0.6f);
        in.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Math.round(Motion.ENTER * 1.2f)).setInterpolator(Motion.spring(0.72f)).start();
        in.post(() -> in.requestRectangleOnScreen(new android.graphics.Rect(0, 0, in.getWidth(), in.getHeight()), false));
    }

    /** Entrata a cascata: le righe della pagina salgono una dopo l'altra. */
    void cascade() {
        if (current >= scrolls.size() || !(scrolls.get(current).getChildAt(0) instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) scrolls.get(current).getChildAt(0);
        int seen = 0;
        for (int i = 0; i < g.getChildCount() && seen < 14; i++) {
            View v = g.getChildAt(i);
            if (v.getBottom() < scrolls.get(current).getScrollY()) continue;
            v.animate().cancel();
            v.setAlpha(0f);
            v.setTranslationY(px(44));
            v.animate().alpha(1f).translationY(0).setStartDelay(Math.round(seen++ * 26 * Motion.factor)).setDuration(Math.round(Motion.ENTER * 1.3f))
                    .setInterpolator(Motion.spring(0.8f)).withEndAction(() -> v.animate().setStartDelay(0)).start();
        }
    }

    /** L'elenco di tutte le app in ordine alfabetico, con la ricerca a pillola e le app suggerite in alto. */
    private void addPixelPage(Set<String> hidden) {
        ScrollView sv = new ScrollView(getContext());
        LinearLayout col = searchPage(sv);

        List<HomeActivity.AppEntry> apps = sortedApps(hidden);
        final int mode = look().boxes(), few = mode == DrawerLook.PER_LETTER ? DrawerLook.PER_ROW : mode;

        // app suggerite: le più aperte negli ultimi giorni (servono i dati di utilizzo)
        int cols = cols();
        List<HomeActivity.AppEntry> sug = new ArrayList<>();
        for (HomeActivity.AppEntry a : apps) if (Freq.score(a.key) > 0) sug.add(a);
        Collections.sort(sug, (x, y) -> Integer.compare(Freq.score(y.key), Freq.score(x.key)));
        List<Cell> list = new ArrayList<>();
        if (sug.size() >= cols && look().top == 0) {
            fillApps(col, entries(sug.subList(0, cols)), null, list, few, 0);
            if (mode == DrawerLook.NONE) divider(col);
        }

        // installate di recente e mai aperte, come la riga "Nuove" dei Pixel
        List<HomeActivity.AppEntry> fresh = new ArrayList<>();
        for (HomeActivity.AppEntry a : apps) if (host.isNewApp(a.key)) fresh.add(a);
        if (!fresh.isEmpty()) {
            TextView h = new TextView(getContext());
            h.setText(T.t("Installate di recente"));
            h.setTextColor(th.accent);
            h.setTypeface(th.bodyFace, android.graphics.Typeface.BOLD);
            h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            h.setPadding(px(16), 0, px(16), px(4));
            col.addView(h);
            fillApps(col, entries(fresh.subList(0, Math.min(cols, fresh.size()))), null, list, few, 1);
            if (mode == DrawerLook.NONE) divider(col);
        }

        fillApps(col, mixed(hidden), null, list, mode, 2);
        cells.add(list);
        scrolls.add(sv);
        pager.addView(sv);
    }

    private void addPlusPage() {
        LinearLayout col = new LinearLayout(getContext());
        col.setOrientation(VERTICAL);
        col.setGravity(Gravity.CENTER);
        ImageView plus = new ImageView(getContext());
        plus.setImageBitmap(SectionIcons.bitmap(SectionIcons.PLUS, px(96), th.onTile, th.accent,
                Theme.alpha(th.onTile, th.light ? 0.08f : 0.12f)));
        plus.setOnClickListener(v -> host.newSection());
        // TalkBack legge una volta sola "Nuova sezione" (il testo qui sotto), non anche un pulsante senza nome
        plus.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        col.addView(plus, new LayoutParams(px(96), px(96)));
        TextView t = new TextView(getContext());
        t.setText(T.t("Nuova sezione"));
        t.setTextColor(th.onTile);
        t.setTypeface(th.titleFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        t.setPadding(0, px(14), 0, 0);
        t.setOnClickListener(v -> host.newSection());
        col.addView(t);
        cells.add(new ArrayList<>());
        pager.addView(col);
    }

    private void divider(LinearLayout col) {
        View div = new View(getContext());
        div.setBackgroundColor(Theme.alpha(th.onTile, 0.12f));
        LayoutParams dl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1)));
        dl.setMargins(px(16), px(4), px(16), px(12));
        col.addView(div, dl);
    }

    private static List<Sections.Entry> entries(List<HomeActivity.AppEntry> apps) {
        List<Sections.Entry> out = new ArrayList<>();
        for (HomeActivity.AppEntry a : apps) {
            Sections.Entry e = new Sections.Entry();
            e.app = a.key;
            out.add(e);
        }
        return out;
    }

    /** Contenitore vuoto in fondo alla colonna, con la forma e il colore scelti. */
    private LinearLayout container(LinearLayout col, int n) {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setPadding(px(4), px(8), px(4), px(4));
        card.setBackground(cardBg(n));
        LayoutParams cl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.setMargins(px(4), 0, px(4), px(look().gap()));
        col.addView(card, cl);
        return card;
    }

    /** Lettera sotto cui va un'app: accenti tolti, numeri e simboli insieme. */
    private String letter(Sections.Entry e) {
        String s = e.isFolder() ? T.t(e.name) : host.labelFor(e.app);
        s = java.text.Normalizer.normalize(s.trim(), java.text.Normalizer.Form.NFD);
        return s.isEmpty() || !Character.isLetter(s.charAt(0)) ? "#" : s.substring(0, 1).toUpperCase(T.loc());
    }

    /** Dispone le app in righe dentro i contenitori scelti: nessuno, uno solo, uno per riga, per app o per lettera. */
    private void fillApps(LinearLayout col, List<Sections.Entry> list, Sections.Section sec, List<Cell> out, int mode, int tone) {
        int cols = cols(), at = 0, group = 0;
        while (at < list.size()) {
            int end = list.size();
            LinearLayout to = col;
            if (mode == DrawerLook.PER_LETTER) {
                String l = letter(list.get(at));
                end = at + 1;
                while (end < list.size() && letter(list.get(end)).equals(l)) end++;
            }
            if (mode == DrawerLook.SINGLE || mode == DrawerLook.PER_LETTER) to = container(col, mode == DrawerLook.SINGLE ? tone : group++);
            if (mode == DrawerLook.PER_LETTER) {
                TextView h = smallText(letter(list.get(at)), look().tint == 1 ? look().ink(th, group - 1) : th.accent);
                h.setTypeface(th.labelFace);
                h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                h.setPadding(px(18), px(4), px(18), 0);
                to.addView(h);
            }
            List<Sections.Entry> left = new ArrayList<>(list.subList(at, end));
            while (!left.isEmpty()) {
                LinearLayout row = new LinearLayout(getContext());
                row.setOrientation(HORIZONTAL);
                LayoutParams rl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (mode == DrawerLook.PER_APP) rl.bottomMargin = px(look().gap());
                (mode == DrawerLook.PER_ROW ? container(col, group++) : to).addView(row, rl);
                int size = sec == null ? FolderLook.NORMAL : size(left.get(0));
                if (size == FolderLook.BAND) put(row, left.remove(0), sec, out, mode, 0, cols, cols);
                else if (size == FolderLook.BIG && cols > 2) bigRow(row, left, sec, out, mode, cols);
                else if (size == FolderLook.BIG) put(row, left.remove(0), sec, out, mode, 0, cols, 2);
                else smallRow(row, left, sec, out, mode, 0, cols);
            }
            at = end;
        }
    }

    private static int size(Sections.Entry e) {
        return e.isFolder() ? FolderLook.of(e.look).size : FolderLook.NORMAL;
    }

    /** Aggiunge alla riga una cella larga span colonne. first = colonna di partenza (per i colori). */
    private void put(LinearLayout row, Sections.Entry e, Sections.Section sec, List<Cell> out, int mode, int first, int span, int wide) {
        Cell cell = cell(e, sec, wide);
        out.add(cell);
        LayoutParams lp = new LayoutParams(0, mode == DrawerLook.PER_APP ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT, span);
        if (mode == DrawerLook.PER_APP) {
            cell.setBackground(cardBg(first));
            lp.leftMargin = lp.rightMargin = px(Math.max(1, look().gap() / 2f - 1));
        }
        row.addView(cell, lp);
    }

    /** Riempie una riga con le prossime voci di misura normale; quelle grandi aspettano la riga dopo, senza lasciare buchi. */
    private void smallRow(LinearLayout row, List<Sections.Entry> left, Sections.Section sec, List<Cell> out, int mode, int first, int cols) {
        int c = 0;
        for (int i = 0; i < left.size() && c < cols; ) {
            if (sec != null && size(left.get(i)) != FolderLook.NORMAL) i++;
            else put(row, left.remove(i), sec, out, mode, first + c++, 1, 1);
        }
        for (; c < cols; c++) {
            // Space e non View: con i riquadri alti quanto la riga, una View vuota la allungherebbe fino in fondo
            LayoutParams lp = new LayoutParams(0, mode == DrawerLook.PER_APP ? ViewGroup.LayoutParams.MATCH_PARENT : 1, 1f);
            if (mode == DrawerLook.PER_APP) lp.leftMargin = lp.rightMargin = px(Math.max(1, look().gap() / 2f - 1));
            row.addView(new android.widget.Space(getContext()), lp);
        }
    }

    /** Contenitore grande (2×2) con accanto due righe di app, o un altro contenitore grande. */
    private void bigRow(LinearLayout row, List<Sections.Entry> left, Sections.Section sec, List<Cell> out, int mode, int cols) {
        put(row, left.remove(0), sec, out, mode, 0, 2, 2);
        boolean small = false;
        for (Sections.Entry e : left) small |= size(e) == FolderLook.NORMAL;
        int at = 2;
        while (!small && at + 2 <= cols && !left.isEmpty() && size(left.get(0)) == FolderLook.BIG) {
            put(row, left.remove(0), sec, out, mode, at, 2, 2);
            at += 2;
        }
        if (at >= cols) return;
        LinearLayout side = new LinearLayout(getContext());
        side.setOrientation(VERTICAL);
        row.addView(side, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, cols - at));
        for (int r = 0; r < 2 && small; r++) {
            LinearLayout line = new LinearLayout(getContext());
            line.setOrientation(HORIZONTAL);
            LayoutParams ll = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (r == 0 && mode == DrawerLook.PER_APP) ll.bottomMargin = px(look().gap());
            side.addView(line, ll);
            smallRow(line, left, sec, out, mode, at, cols - at);
        }
    }

    /** Scheda dietro le app di una sezione, con la forma e il colore scelti. */
    private android.graphics.drawable.Drawable cardBg(int n) {
        int color = look().tint != 0 || !"sections".equals(style) ? look().color(th, n) : th.glassUi ? Theme.alpha(0xFF000000 | th.surfaceHigh, 0.62f) : Theme.alpha(0xFF000000 | th.tile, 0.92f);
        return look().card(th, color, dp);
    }

    /** Pulsante a pillola tonale con icona e testo (chip di Material 3). */
    private View chip(Bitmap icon, String label, boolean dim, Runnable run) {
        LinearLayout b = new LinearLayout(getContext());
        b.setOrientation(HORIZONTAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(px(6), 0, px(14), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(th.secondaryContainer);
        g.setCornerRadius(px(20));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.onSecondaryContainer, 0.14f)), g, null));
        ImageView iv = new ImageView(getContext());
        iv.setImageBitmap(icon);
        b.addView(iv, new LayoutParams(px(28), px(28)));
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setTextColor(th.onSecondaryContainer);
        t.setTypeface(th.labelFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setSingleLine(true);
        t.setPadding(px(6), 0, 0, 0);
        b.addView(t, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (dim) b.setAlpha(0.45f);
        b.setContentDescription(label);
        b.setOnClickListener(v -> run.run());
        return b;
    }

    private View actionsRow() {
        HorizontalScrollView hs = new HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(getContext());
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(10), 0, px(10), px(12));
        int s = px(28);
        r.addView(chip(SectionIcons.bitmap(SectionIcons.GLOBE, s, th.onSecondaryContainer, th.accent, 0), "Web", false,
                () -> host.openBrowser()), new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40)));
        for (int i = 0; i < 2; i++) {
            final boolean fd = i == 1;
            Bitmap ic = host.storeIcon(fd, s);
            boolean missing = ic == null;
            if (missing && fd) continue; // F-Droid solo se è installato
            if (missing) ic = SectionIcons.bitmap(SectionIcons.PLAY, s, th.onSecondaryContainer, th.accent, 0);
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40));
            lp.leftMargin = px(8);
            r.addView(chip(ic, fd ? "F-Droid" : "Play Store", false, () -> host.openStore(fd)), lp);
        }
        if (host.hasPrivate()) {
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40));
            lp.leftMargin = px(8);
            r.addView(chip(SectionIcons.bitmap(SectionIcons.LOCK, s, th.onSecondaryContainer, th.accent, 0), T.t("Spazio privato"), false, host::openPrivate), lp);
        }
        hs.addView(r);
        return hs;
    }

    /** Titolo della sezione ("headline") con il numero di app sotto, e i pulsanti cerca e menu. */
    private View titleRow(String title, int count, Runnable menu) {
        LinearLayout r = new LinearLayout(getContext());
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), px(10), px(4), px(12));
        LinearLayout texts = new LinearLayout(getContext());
        texts.setOrientation(VERTICAL);
        TextView t = new TextView(getContext());
        t.setText(title);
        t.setTextColor(th.onTile);
        // maxLines e non singleLine: con singleLine il testo non si rimpicciolisce e viene tagliato
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTypeface(th.titleFace);
        t.setAutoSizeTextTypeUniformWithConfiguration(18, 32, 1, TypedValue.COMPLEX_UNIT_SP);
        texts.addView(t, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(42)));
        if (count >= 0) {
            TextView n = new TextView(getContext());
            n.setText(count == 1 ? T.t("1 elemento") : count + T.t(" elementi"));
            n.setTextColor(th.sub);
            n.setTypeface(th.bodyFace);
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            texts.addView(n);
        }
        r.addView(texts, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int s = px(48); // area di tocco 48dp, pulsante tonale di 40dp
        ImageView search = new ImageView(getContext());
        search.setImageBitmap(SectionIcons.bitmap(SectionIcons.SEARCH, px(40), th.onTile, th.accent, 0xFF000000 | th.surfaceHigh));
        search.setPadding(px(4), px(4), px(4), px(4));
        search.setOnClickListener(v -> host.search());
        search.setContentDescription(T.t("Cerca"));
        r.addView(search, new LayoutParams(s, s));
        ImageView more = new ImageView(getContext());
        more.setImageBitmap(SectionIcons.bitmap(SectionIcons.MORE, px(40), th.onTile, th.accent, 0xFF000000 | th.surfaceHigh));
        more.setPadding(px(4), px(4), px(4), px(4));
        more.setOnClickListener(v -> menu.run());
        more.setContentDescription(T.t("Menu della sezione"));
        LayoutParams ml = new LayoutParams(s, s);
        ml.leftMargin = px(4);
        r.addView(more, ml);
        return r;
    }

    /** Cella di un'app o di un contenitore; wide = colonne occupate (2 = contenitore grande, tutte = fascia). */
    private Cell cell(Sections.Entry e, Sections.Section sec, int wide) {
        Cell c = new Cell(getContext(), e);
        c.setOrientation(VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, px(8), 0, px(12));
        View icon;
        // con molte colonne l'icona si rimpicciolisce per restare dentro la sua cella
        int maxS = Math.round((getResources().getDisplayMetrics().widthPixels - px(40)) / (float) cols() * 0.78f);
        int s = Math.min(px(54 * AppTile.SCALE * ICON), maxS);
        if (e.isFolder()) {
            Item fake = new Item("folder", 0, 0, wide, wide == 2 ? 2 : 1, 0, 0);
            List<String> vis = new ArrayList<>();
            Set<String> hidden = host.hiddenKeys();
            for (String k : e.apps) if (!hidden.contains(k)) vis.add(k);
            if (e.look != null) fake.data = e.look.toString();
            FolderTile.set(fake, e.name, FolderLook.of(e.look).sorted(vis, !alpha, host));
            final FolderTile ft = new FolderTile(getContext(), fake, host, th);
            ft.drawer = true;
            icon = ft;
            final Runnable tap = () -> {
                // le icone di un contenitore grande si aprono da sole; la copertina può aprire la sua app
                int i = wide > 1 ? ft.tappedIndex() : -1;
                List<String> in = FolderTile.apps(fake);
                String cover = FolderTile.coverApp(fake);
                if (i >= 0 && i < in.size()) host.launchKey(in.get(i), ft);
                else if (!cover.isEmpty()) host.launchKey(cover, ft);
                else host.folderClick(e, ft);
            };
            OnLongClickListener hold = v -> {
                if (sec == null) host.folderLongPress(e);
                else host.folderDrag(e, ft);
                return true;
            };
            icon.setClickable(false);
            if (wide > 1) {
                ft.setOnClickListener(v -> tap.run());
                ft.setOnLongClickListener(hold);
                c.setOnClickListener(v -> host.folderClick(e, ft));
            } else c.setOnClickListener(v -> tap.run());
            c.setOnLongClickListener(hold);
        } else {
            ImageView iv = new ImageView(getContext());
            iv.setImageBitmap(host.iconFor(e.app, s));
            iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // il nome sotto basta per TalkBack
            boolean dim = host.dimmed(e.app);
            int nb = dim ? 0 : host.badge(e.app);
            if (nb > 0) iv.setForeground(badge(nb));
            if (dim) iv.setAlpha(0.35f);
            icon = iv;
            Press.on(c, iv);
            c.setOnClickListener(v -> host.launchKey(e.app, iv));
            c.setOnLongClickListener(v -> {
                host.appLongPress(e.app, iv);
                return true;
            });
        }
        c.icon = icon;
        if (wide > 1) {
            float colW = (getResources().getDisplayMetrics().widthPixels - px(40)) / (float) cols();
            int w = Math.round(colW * wide) - px(20);
            // grande: quadrato, alto come due righe di app; fascia: una riga di icone a tutta larghezza
            c.addView(icon, wide == 2 ? new LayoutParams(Math.min(w, Math.round(s * 2.6f)), Math.min(w, Math.round(s * 2.6f))) : new LayoutParams(w, Math.round(s * 1.35f)));
        } else c.addView(icon, new LayoutParams(s, s));
        TextView tv = new TextView(getContext());
        if (!e.isFolder() && host.isNewApp(e.app)) {
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder("\u25CF " + host.labelFor(e.app));
            sb.setSpan(new android.text.style.ForegroundColorSpan(th.accent), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new android.text.style.RelativeSizeSpan(0.75f), 0, 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tv.setText(sb);
            tv.setContentDescription(T.t("Nuova app") + ", " + host.labelFor(e.app));
        } else {
            tv.setText(e.isFolder() ? T.t(e.name) : host.labelFor(e.app));
        }
        tv.setTextColor(th.onTile);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(th.bodyFace);
        tv.setMaxLines(2);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER);
        if (NAMES < 2) tv.setMaxLines(1);
        if (NAMES == 0 && !e.isFolder()) {
            c.setContentDescription(host.labelFor(e.app)); // TalkBack legge comunque il nome
            tv.setVisibility(View.GONE);
        }
        // le parole lunghe ("Aggiornamento") si dividono in sillabe con il trattino, non a caso
        tv.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_FULL);
        if (android.os.Build.VERSION.SDK_INT >= 29) tv.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(6);
        lp.leftMargin = px(2);
        lp.rightMargin = px(2);
        c.addView(tv, lp);
        return c;
    }

    private BadgeDrawable badge(int count) {
        return new BadgeDrawable(th.accent, th.drawerBg | 0xFF000000, count);
    }

    /** Riapplica l'effetto di passaggio tra le pagine (dopo averlo cambiato nelle impostazioni). */
    void applyTransition() {
        pager.applyTransition();
        pager.invalidate();
    }

    /** Aggiorna solo i pallini di notifica, senza ricostruire le pagine. */
    void updateBadges() {
        for (List<Cell> page : cells) {
            for (Cell c : page) {
                if (c.icon instanceof ImageView && c.entry.app != null) {
                    boolean dim = host.dimmed(c.entry.app);
                    int nb = dim ? 0 : host.badge(c.entry.app);
                    c.icon.setForeground(nb > 0 ? badge(nb) : null);
                    c.icon.setAlpha(dim ? 0.35f : 1f);
                } else if (c.icon != null) c.icon.invalidate();
            }
        }
    }

    // =====================================================================
    // barra delle sezioni
    // =====================================================================

    private void buildBar() {
        bar.removeAllViews();
        int n = realPages();
        int avail = getResources().getDisplayMetrics().widthPixels - px(32) - px(8);
        int w = Math.max(px(76), n == 0 ? avail : avail / n);
        bar.setPadding(px(4), 0, px(4), 0);
        for (int i = 0; i < n; i++) {
            String[] pat = i < sectionCount() ? SectionIcons.get(model.list.get(i).icon) : SectionIcons.GRID;
            Tab t = new Tab(getContext(), pat, i < sectionCount() ? T.t(model.list.get(i).name) : T.t("Tutte"));
            final int page = i;
            t.setOnClickListener(v -> {
                if (Math.abs(page - current) > 1) {
                    // salto lungo: dissolvenza invece di far scorrere tutte le pagine in mezzo
                    pager.animate().cancel();
                    pager.setAlpha(0f);
                    current = page;
                    pager.setPageNow(page);
                    updateTabs();
                    pager.animate().alpha(1f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).withLayer().start();
                } else pager.snapTo(page);
            });
            t.setContentDescription(i < sectionCount() ? T.t(model.list.get(i).name) : T.t("Tutte le app"));
            bar.addView(t, new LayoutParams(look().bar == 1 ? Math.max(px(60), n == 0 ? avail : avail / n) : w, px(barH())));
        }
        updateTabs();
    }

    private void updateTabs() {
        for (int i = 0; i < bar.getChildCount(); i++) {
            Tab t = (Tab) bar.getChildAt(i);
            t.active = i == current;
            t.hover = i == hiTab;
            t.invalidate();
        }
        if (current < bar.getChildCount()) {
            View a = bar.getChildAt(current);
            barScroll.post(() -> {
                int l = a.getLeft(), r = a.getRight();
                int sx = barScroll.getScrollX(), w = barScroll.getWidth();
                if (l < sx) barScroll.smoothScrollTo(l - px(8), 0);
                else if (r > sx + w) barScroll.smoothScrollTo(r - w + px(8), 0);
            });
        }
    }

    /**
     * Voce della barra come nella barra di navigazione di Material 3: indicatore a pillola dietro il simbolo
     * della sezione attiva (contenitore secondario), nome sotto. Durante un trascinamento l'indicatore
     * prende il colore primario.
     */
    private class Tab extends View {
        final String[] pat;
        final String name;
        boolean active, hover;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();

        Tab(Context c, String[] pat, String name) {
            super(c);
            this.pat = pat;
            this.name = name;
        }

        @Override
        protected void onDraw(Canvas cv) {
            float W = getWidth(), H = getHeight();
            int show = look().bar;   // 0 simbolo e nome, 1 solo simbolo, 2 solo nome
            float cy = show == 0 ? px(26) : H / 2f;
            if (active || hover) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(hover ? Theme.alpha(th.accent, 0.35f) : th.secondaryContainer);
                float hw = show == 2 ? W / 2f - px(3) : px(28), hh = px(show == 2 ? 18 : 16);
                r.set(W / 2f - hw, cy - hh, W / 2f + hw, cy + hh);
                cv.drawRoundRect(r, hh, hh, p);
            }
            int ic = active ? th.onSecondaryContainer : th.sub;
            if (show != 2) Draw.icon(cv, pat, W / 2f, cy, px(22), p, ic, ic, active);
            if (show == 1) return;
            p.setTypeface(active ? th.labelFace : th.bodyFace);
            p.setTextSize(px(12));
            p.setColor(active ? (show == 2 ? th.onSecondaryContainer : th.onTile) : th.sub);
            p.setTextAlign(Paint.Align.CENTER);
            String s = name;
            float max = W - px(6);
            // un nome lungo si rimpicciolisce un po' prima di essere abbreviato
            p.setTextSize(Math.max(px(9.5f), Math.min(px(12), px(12) * max / Math.max(1f, p.measureText(s)))));
            if (p.measureText(s) > max) {
                int n = s.length();
                while (n > 1 && p.measureText(s.substring(0, n) + "…") > max) n--;
                s = s.substring(0, n).trim() + "…";
            }
            cv.drawText(s, W / 2f, show == 2 ? H / 2f + px(4) : H - px(13), p);
            p.setTextAlign(Paint.Align.LEFT);
        }
    }

    /** Cella del cassetto: disegna l'evidenziazione durante il trascinamento. */
    static class Cell extends LinearLayout {
        final Sections.Entry entry;
        View icon;
        int mark; // 0 niente, 1 contenitore, 2 prima, 3 dopo
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        int accent;

        Cell(Context c, Sections.Entry e) {
            super(c);
            entry = e;
            setWillNotDraw(false);
        }

        @Override
        protected void dispatchDraw(Canvas cv) {
            float dp = getResources().getDisplayMetrics().density;
            if (mark == 1 && icon != null) {
                p.setColor(Theme.alpha(accent, 0.3f));
                float cx = icon.getLeft() + icon.getWidth() / 2f, cy = icon.getTop() + icon.getHeight() / 2f;
                cv.drawCircle(cx, cy, icon.getWidth() * 0.62f, p);
            }
            super.dispatchDraw(cv);
            if (mark == 2 || mark == 3) {
                p.setColor(accent);
                float x = mark == 2 ? dp * 2 : getWidth() - dp * 5;
                r.set(x, getHeight() * 0.12f, x + dp * 3, getHeight() * 0.6f);
                cv.drawRoundRect(r, dp * 2, dp * 2, p);
            }
        }
    }

    // =====================================================================
    // trascinamento
    // =====================================================================

    /** -2 se il dito non è sulla barra, -1 se è sulla barra ma non su un'icona, altrimenti la pagina. */
    int tabAt(float rawX, float rawY) {
        int[] l = new int[2];
        barScroll.getLocationOnScreen(l);
        if (rawY < l[1] - px(6) || rawY > l[1] + barScroll.getHeight() + px(10)) return -2;
        for (int i = 0; i < bar.getChildCount(); i++) {
            View t = bar.getChildAt(i);
            int[] tl = new int[2];
            t.getLocationOnScreen(tl);
            if (rawX >= tl[0] && rawX < tl[0] + t.getWidth()) return i;
        }
        return -1;
    }

    Hit hit(float rawX, float rawY) {
        if (current >= cells.size()) return null;
        for (Cell c : cells.get(current)) {
            int[] l = new int[2];
            c.getLocationOnScreen(l);
            if (rawX < l[0] || rawX >= l[0] + c.getWidth() || rawY < l[1] || rawY >= l[1] + c.getHeight()) continue;
            Hit h = new Hit();
            h.cell = c;
            h.entry = c.entry;
            float cx = l[0] + c.getWidth() / 2f;
            float iconCy = l[1] + (c.icon != null ? c.icon.getTop() + c.icon.getHeight() / 2f : c.getHeight() / 2f);
            float rad = (c.icon != null ? c.icon.getWidth() : px(54)) * 0.42f;
            h.center = Math.abs(rawX - cx) < rad && Math.abs(rawY - iconCy) < rad;
            h.after = rawX > cx;
            return h;
        }
        return null;
    }

    void mark(Cell c, int mark) {
        if (hiCell != null && hiCell != c) {
            hiCell.mark = 0;
            hiCell.invalidate();
        }
        hiCell = c;
        if (c != null) {
            c.accent = th.accent;
            c.mark = mark;
            c.invalidate();
        }
    }

    void highlightTab(int i) {
        if (hiTab == i) return;
        hiTab = i;
        updateTabs();
    }

    void clearHighlight() {
        mark(null, 0);
        highlightTab(-1);
    }
}
