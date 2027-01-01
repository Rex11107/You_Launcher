package it.rex.youlauncher;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Pannelli e menu nello stile del launcher, con i caratteri del launcher (non quelli di sistema). */
final class Sheet {
    interface OnPick {
        void pick(int which);
    }

    interface OnText {
        void text(String value);
    }

    /** Prefisso per le voci che cancellano qualcosa: si mostrano in rosso. */
    static final String DANGER = "!!";

    /** Elenco di scelte. selected >= 0 mostra il pallino rosso sulla scelta attuale. */
    static Dialog list(Activity a, Theme th, String title, String[] items, int selected, OnPick cb) {
        return list(a, th, title, items, null, selected, cb, null);
    }

    /** Elenco con icone facoltative (null = nessuna) e pressione prolungata facoltativa. */
    static Dialog list(Activity a, Theme th, String title, String[] items, android.graphics.Bitmap[] icons,
                       int selected, OnPick cb, OnPick longCb) {
        return list(a, th, title, items, icons, selected, cb, longCb, null);
    }

    /** Pulsante rapido per la riga in cima a un menu: cerchio tonale con il simbolo e il nome sotto. */
    static View quickButton(Activity a, Theme th, String[] icon, String label, Runnable run) {
        float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout b = new LinearLayout(a);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.setPadding(0, px(dp, 6), 0, px(dp, 6));
        android.widget.ImageView iv = new android.widget.ImageView(a);
        iv.setImageBitmap(SectionIcons.bitmap(icon, px(dp, 52), th.onSecondaryContainer, th.accent, th.secondaryContainer));
        b.addView(iv, new LinearLayout.LayoutParams(px(dp, 52), px(dp, 52)));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextColor(th.onTile);
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setPadding(px(dp, 2), px(dp, 6), px(dp, 2), 0);
        b.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        b.setBackground(pressed(th, dp));
        b.setContentDescription(label);
        b.setOnClickListener(v -> {
            dismissOpen();
            run.run();
        });
        return b;
    }

    /** Come sopra, con una vista fissa (es. la riga dei pulsanti rapidi) tra il titolo e le voci. */
    static Dialog list(Activity a, Theme th, String title, String[] items, android.graphics.Bitmap[] icons,
                       int selected, OnPick cb, OnPick longCb, View header) {
        float dp = a.getResources().getDisplayMetrics().density;
        Dialog d = base(a);
        LinearLayout box = panel(a, th, title);
        if (header != null) {
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            hl.bottomMargin = px(dp, 8);
            box.addView(header, hl);
        }
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(dp, 14), px(dp, 13), px(dp, 14), px(dp, 13));
            row.setBackground(pressed(th, dp));
            if (icons != null && i < icons.length && icons[i] != null) {
                android.widget.ImageView iv = new android.widget.ImageView(a);
                iv.setImageBitmap(icons[i]);
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(px(dp, 26), px(dp, 26));
                il.rightMargin = px(dp, 14);
                row.addView(iv, il);
            }
            boolean danger = items[i].startsWith(DANGER);
            TextView tv = new TextView(a);
            tv.setText(T.t(danger ? items[i].substring(DANGER.length()) : items[i]));
            tv.setTypeface(Fonts.regular);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            tv.setTextColor(danger ? (th.light ? 0xFFC0161D : 0xFFFF6B6B) : th.onTile);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (selected >= 0) {
                // pulsante di opzione di Material 3: anello di 20dp, con il punto pieno se è la scelta attuale
                View dot = new View(a);
                GradientDrawable ring = new GradientDrawable();
                ring.setShape(GradientDrawable.OVAL);
                ring.setStroke(Math.max(1, px(dp, 2)), i == selected ? th.accent : th.sub);
                if (i == selected) {
                    GradientDrawable inner = new GradientDrawable();
                    inner.setShape(GradientDrawable.OVAL);
                    inner.setColor(th.accent);
                    android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                            new android.graphics.drawable.Drawable[]{ring, inner});
                    ld.setLayerInset(1, px(dp, 5), px(dp, 5), px(dp, 5), px(dp, 5));
                    dot.setBackground(ld);
                } else dot.setBackground(ring);
                row.addView(dot, new LinearLayout.LayoutParams(px(dp, 20), px(dp, 20)));
            }
            row.setOnClickListener(v -> {
                d.dismiss();
                cb.pick(which);
            });
            if (longCb != null) {
                row.setOnLongClickListener(v -> {
                    d.dismiss();
                    longCb.pick(which);
                    return true;
                });
            }
            rows.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(rows);
        int screenH = a.getResources().getDisplayMetrics().heightPixels;
        int estimate = items.length * px(dp, 50);
        int h = estimate > screenH * 0.6f ? (int) (screenH * 0.6f) : ViewGroup.LayoutParams.WRAP_CONTENT;
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        show(d, box, dp);
        return d;
    }

    /** Griglia di app (contenuto di una cartella): tocco = apri, pressione prolungata = azione secondaria. */
    static Dialog grid(Activity a, Theme th, String title, int count,
                       java.util.function.IntFunction<android.graphics.Bitmap> icon,
                       java.util.function.IntFunction<String> label,
                       java.util.function.IntConsumer click,
                       java.util.function.IntConsumer longClick) {
        return grid(a, th, title, count, icon, label, click, longClick,
                T.t("Tieni premuta un'app per toglierla dalla cartella"));
    }

    static Dialog grid(Activity a, Theme th, String title, int count,
                       java.util.function.IntFunction<android.graphics.Bitmap> icon,
                       java.util.function.IntFunction<String> label,
                       java.util.function.IntConsumer click,
                       java.util.function.IntConsumer longClick, String hintText) {
        float dp = a.getResources().getDisplayMetrics().density;
        Dialog d = base(a);
        LinearLayout box = panel(a, th, title);
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < count; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                rows.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            final int which = i;
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, px(dp, 10), 0, px(dp, 10));
            cell.setBackground(pressed(th, dp));
            android.widget.ImageView iv = new android.widget.ImageView(a);
            iv.setImageBitmap(icon.apply(i));
            cell.addView(iv, new LinearLayout.LayoutParams(px(dp, 54), px(dp, 54)));
            TextView tv = new TextView(a);
            tv.setText(label.apply(i));
            tv.setTypeface(Fonts.regular);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tv.setTextColor(th.onTile);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.topMargin = px(dp, 6);
            cell.addView(tv, tl);
            cell.setOnClickListener(v -> {
                d.dismiss();
                click.accept(which);
            });
            cell.setOnLongClickListener(v -> {
                d.dismiss();
                longClick.accept(which);
                return true;
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        // celle vuote per allineare l'ultima riga
        if (row != null) {
            for (int i = count % 4; i != 0 && i < 4; i++) {
                row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
        TextView hint = new TextView(a);
        hint.setText(hintText);
        hint.setTypeface(Fonts.regular);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setTextColor(th.sub);
        hint.setPadding(px(dp, 14), px(dp, 8), px(dp, 14), 0);
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(rows);
        int screenH = a.getResources().getDisplayMetrics().heightPixels;
        int estimate = ((count + 3) / 4) * px(dp, 100);
        int h = estimate > screenH * 0.55f ? (int) (screenH * 0.55f) : ViewGroup.LayoutParams.WRAP_CONTENT;
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        box.addView(hint);
        show(d, box, dp);
        return d;
    }

    static Dialog confirm(Activity a, Theme th, String title, String message, String ok, Runnable onOk) {
        return message(a, th, title, message, ok, true, onOk);
    }

    /** Solo da leggere: un pulsante per chiudere, niente da annullare. */
    static Dialog info(Activity a, Theme th, String title, String message) {
        return message(a, th, title, message, "OK", false, () -> { });
    }

    private static Dialog message(Activity a, Theme th, String title, String message, String ok, boolean cancel, Runnable onOk) {
        Dialog d = base(a);
        show(d, letter(a, th, title, message, ok, cancel ? d : null, () -> {
            d.dismiss();
            onOk.run();
        }), a.getResources().getDisplayMetrics().density);
        return d;
    }

    /** Titolo, testo e pulsanti. Un testo lungo scorre, e i pulsanti restano sempre a portata. */
    static LinearLayout letter(Context a, Theme th, String title, String message, String ok, Dialog cancel, Runnable onOk) {
        float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout box = panel(a, th, title);
        TextView msg = new TextView(a);
        msg.setText(T.t(message));
        msg.setTypeface(Fonts.regular);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        msg.setTextColor(th.sub);
        msg.setPadding(px(dp, 14), 0, px(dp, 14), px(dp, 8));
        ScrollView sv = new ScrollView(a);
        sv.addView(msg);
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(buttons(a, th, dp, cancel, ok, onOk));
        return box;
    }

    /** Pannello con un testo che si aggiorna (es. avanzamento di un download). out[0] riceve il testo. */
    static Dialog progress(Activity a, Theme th, String title, TextView[] out) {
        float dp = a.getResources().getDisplayMetrics().density;
        Dialog d = base(a);
        LinearLayout box = panel(a, th, title);
        TextView msg = new TextView(a);
        msg.setTypeface(Fonts.regular);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        msg.setTextColor(th.sub);
        msg.setPadding(px(dp, 14), 0, px(dp, 14), px(dp, 14));
        box.addView(msg);
        out[0] = msg;
        show(d, box, dp);
        return d;
    }

    static Dialog input(Activity a, Theme th, String title, String hint, String value, OnText cb) {
        return input(a, th, title, hint, value, false, cb);
    }

    /** multi = testo su più righe (note), con la maiuscola a inizio frase. */
    static Dialog input(Activity a, Theme th, String title, String hint, String value, boolean multi, OnText cb) {
        float dp = a.getResources().getDisplayMetrics().density;
        Dialog d = base(a);
        LinearLayout box = panel(a, th, title);
        EditText et = new EditText(a);
        et.setText(value);
        et.setHint(T.t(hint));
        if (multi) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            et.setMinLines(3);
            et.setMaxLines(8);
            et.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        } else {
            et.setSingleLine(true);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        }
        et.setTypeface(Fonts.regular);
        et.setTextColor(th.onTile);
        et.setHintTextColor(th.sub);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(th.surfaceHigh);
        bg.setCornerRadius(px(dp, 16));
        bg.setStroke(Math.max(1, px(dp, 2)), th.accent); // campo attivo: bordo nel primario
        et.setBackground(bg);
        et.setPadding(px(dp, 18), px(dp, 12), px(dp, 18), px(dp, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = px(dp, 6);
        lp.rightMargin = px(dp, 6);
        box.addView(et, lp);
        box.addView(buttons(a, th, dp, d, "OK", () -> {
            d.dismiss();
            cb.text(et.getText().toString().trim());
        }));
        show(d, box, dp);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        et.requestFocus();
        return d;
    }

    /**
     * Un respiro prima di aprire un'app: cerchio a puntini che "respira", messaggio e scelte.
     * La prima scelta chiude il pannello senza aprire nulla; le altre si attivano dopo {@code waitSec} secondi.
     */
    static Dialog pause(Activity a, Theme th, String title, String message, int waitSec, String[] opts, OnPick cb) {
        float dp = a.getResources().getDisplayMetrics().density;
        Dialog d = base(a);
        LinearLayout box = panel(a, th, title);
        Breath br = new Breath(a, th);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(dp, 150));
        box.addView(br, bl);
        TextView msg = new TextView(a);
        msg.setText(T.t(message));
        msg.setTypeface(Fonts.regular);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        msg.setTextColor(th.sub);
        msg.setGravity(Gravity.CENTER_HORIZONTAL);
        msg.setPadding(px(dp, 14), px(dp, 6), px(dp, 14), px(dp, 10));
        box.addView(msg);
        TextView[] later = new TextView[opts.length];
        for (int i = 0; i < opts.length; i++) {
            final int w = i;
            TextView b = pill(a, th, dp, opts[i], i == 0, v -> {
                if (w > 0 && !v.isEnabled()) return;
                d.dismiss();
                if (w > 0) cb.pick(w);
            });
            b.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = px(dp, 8);
            lp.leftMargin = px(dp, 6);
            lp.rightMargin = px(dp, 6);
            box.addView(b, lp);
            if (i > 0) {
                later[i] = b;
                if (waitSec > 0) {
                    b.setEnabled(false);
                    b.setAlpha(0.4f);
                }
            }
        }
        if (waitSec > 0) {
            final int[] left = {waitSec};
            final String[] base = opts.clone();
            Runnable tick = new Runnable() {
                @Override
                public void run() {
                    if (!d.isShowing()) return;
                    for (int i = 1; i < later.length; i++) {
                        if (later[i] == null) continue;
                        if (left[0] > 0) later[i].setText(base[i] + " · " + left[0]);
                        else {
                            later[i].setText(base[i]);
                            later[i].setEnabled(true);
                            later[i].animate().alpha(1f).setDuration(Motion.FADE).start();
                        }
                    }
                    if (left[0]-- > 0) box.postDelayed(this, 1000);
                }
            };
            tick.run();
        }
        show(d, box, dp);
        return d;
    }

    /** Cerchio di puntini che si espande e si contrae lentamente (4 s inspira, 4 s espira). */
    private static final class Breath extends View {
        private final Theme th;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final long t0 = android.os.SystemClock.uptimeMillis();

        Breath(android.content.Context c, Theme th) {
            super(c);
            this.th = th;
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float W = getWidth(), H = getHeight();
            // con le animazioni spente il cerchio resta fermo a metà respiro
            float t = Draw.anim ? ((android.os.SystemClock.uptimeMillis() - t0) % 8000) / 8000f : 0.25f;
            float k = (float) (0.5 - 0.5 * Math.cos(t * Math.PI * 2)); // 0..1..0
            float R = Math.min(W, H) * (0.15f + 0.2f * k);
            float cx = W / 2f, cy = H / 2f;
            float dot = Math.min(W, H) * 0.022f;
            int rings = 4;
            for (int r = 1; r <= rings; r++) {
                float rr = R * r / rings;
                int n = Math.max(6, Math.round(rr * 2 * (float) Math.PI / (dot * 3.2f)));
                p.setColor(Theme.alpha(r == rings ? th.accent : th.onTile, 0.25f + 0.6f * (r / (float) rings) * (0.4f + 0.6f * k)));
                for (int i = 0; i < n; i++) {
                    double ang = Math.PI * 2 * i / n + t * Math.PI * 0.5;
                    cv.drawCircle(cx + (float) Math.cos(ang) * rr, cy + (float) Math.sin(ang) * rr, dot, p);
                }
            }
            p.setColor(th.accent);
            cv.drawCircle(cx, cy, dot * 1.4f, p);
            p.setColor(th.sub);
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            p.setTextSize(Math.min(W, H) * 0.075f);
            p.setTypeface(Fonts.regular);
            if (H > 0 && Draw.anim) cv.drawText(t < 0.5f ? T.t("inspira") : T.t("espira"), cx, H - p.getTextSize() * 0.3f, p);
            if (Draw.anim && isShown()) postInvalidateOnAnimation();
        }
    }

    // ---------- interni ----------

    private static int px(float dp, float v) {
        return Math.round(v * dp);
    }

    private static java.lang.ref.WeakReference<Dialog> last;
    /** Vetro tonale: i fogli sono appena traslucidi e sfocano ciò che sta dietro (Android 12+). */
    static boolean glass;

    private static Dialog base(Activity a) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        last = new java.lang.ref.WeakReference<>(d);
        return d;
    }

    /** Registra un pannello costruito altrove, perché dismissOpen() possa chiuderlo. */
    static void track(Dialog d) {
        last = new java.lang.ref.WeakReference<>(d);
    }

    /** Chiude il pannello aperto (se c'è). Restituisce true se ce n'era uno. */
    static boolean dismissOpen() {
        Dialog d = last == null ? null : last.get();
        if (d != null && d.isShowing()) {
            try {
                d.dismiss();
            } catch (Exception ignored) {
            }
            return true;
        }
        return false;
    }

    private static LinearLayout panel(Context a, Theme th, String title) {
        title = T.t(title);
        float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(glass ? Theme.alpha(0xFF000000 | th.sheetBg, 0.86f) : th.sheetBg);
        bg.setCornerRadius(px(dp, 28)); // forma "extra large" dei fogli di Material 3
        box.setBackground(bg);
        box.setPadding(px(dp, 10), px(dp, 20), px(dp, 10), px(dp, 12));
        if (title != null && !title.isEmpty()) {
            // titolo del foglio, "headline small" di Material 3
            TextView t = new TextView(a);
            t.setText(title);
            t.setTypeface(th.titleFace);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
            t.setTextColor(th.onTile);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = px(dp, 14);
            lp.rightMargin = px(dp, 14);
            lp.bottomMargin = px(dp, 12);
            box.addView(t, lp);
        }
        return box;
    }

    private static View buttons(Context a, Theme th, float dp, Dialog d, String ok, Runnable onOk) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, px(dp, 14), px(dp, 4), 0);
        if (d != null) row.addView(pill(a, th, dp, T.t("Annulla"), false, v -> d.dismiss()));
        View okv = pill(a, th, dp, ok, true, v -> onOk.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = px(dp, 10);
        row.addView(okv, lp);
        return row;
    }

    private static TextView pill(Context a, Theme th, float dp, String text, boolean primary, View.OnClickListener l) {
        TextView b = new TextView(a);
        b.setText(T.t(text));
        b.setTypeface(Fonts.medium);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        // pulsante pieno (primario) o pulsante di testo, come nei dialoghi di Material 3
        b.setTextColor(primary ? th.onAccent : th.accentText);
        b.setPadding(px(dp, 24), px(dp, 10), px(dp, 24), px(dp, 10));
        b.setMinHeight(px(dp, 40));
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(dp, 20));
        g.setColor(primary ? th.accent : Color.TRANSPARENT);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(primary ? th.onAccent : th.accent, 0.16f)), g, g));
        b.setOnClickListener(l);
        return b;
    }

    private static StateListDrawable pressed(Theme th, float dp) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(Theme.alpha(th.onTile, 0.08f));
        on.setCornerRadius(px(dp, 18));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    /** Pannello con una parte fissa in alto (es. la ricerca) e il contenuto che scorre sotto. */
    static Dialog customWithHeader(Activity a, Theme th, String title, View header, View content) {
        float dp = a.getResources().getDisplayMetrics().density;
        Dialog d = base(a);
        LinearLayout box = panel(a, th, title);
        box.addView(header);
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content);
        int screenH = a.getResources().getDisplayMetrics().heightPixels;
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (screenH * 0.66f)));
        show(d, box, dp);
        return d;
    }

    /** Pannello con contenuto libero, scorrevole: alto quanto serve, al massimo il 72% dello schermo. */
    static Dialog custom(Activity a, Theme th, String title, View content) {
        return custom(a, th, title, null, 0, content);
    }

    /** Come sopra, con una parte alta fixedH che resta ferma mentre il resto scorre (es. un'anteprima). */
    static Dialog custom(Activity a, Theme th, String title, View fixed, int fixedH, View content) {
        float dp = a.getResources().getDisplayMetrics().density;
        Dialog d = base(a);
        LinearLayout box = panel(a, th, title);
        int all = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.72f);
        if (fixed != null && all - fixedH < px(dp, 200)) {
            // schermo basso: ferma ruberebbe tutto lo spazio, quindi scorre anche lei
            LinearLayout both = new LinearLayout(a);
            both.setOrientation(LinearLayout.VERTICAL);
            both.addView(fixed, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, fixedH));
            both.addView(content);
            content = both;
        } else if (fixed != null) {
            box.addView(fixed, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, fixedH));
            all -= fixedH;
        }
        final int max = all;
        ScrollView sv = new ScrollView(a) {
            @Override
            protected void onMeasure(int w, int h) {
                int room = MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED ? max : Math.min(max, MeasureSpec.getSize(h));
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST));
            }
        };
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content);
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        show(d, box, dp);
        return d;
    }

    private static void show(Dialog d, View content, float dp) {
        d.setContentView(content);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int sw = d.getContext().getResources().getDisplayMetrics().widthPixels;
            // su tablet e schermi larghi il pannello non si allarga oltre 560dp
            w.setLayout(Math.min(sw - px(dp, 24), px(dp, 560)), ViewGroup.LayoutParams.WRAP_CONTENT);
            // stesso stile scelto per i menu: sale dal basso, zoom o dissolvenza
            w.setWindowAnimations(Motion.menu == 1 ? android.R.style.Animation_Dialog
                    : Motion.menu == 2 ? android.R.style.Animation_Toast : android.R.style.Animation_InputMethod);
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.y = px(dp, 20);
            lp.dimAmount = 0.45f;
            if (glass && android.os.Build.VERSION.SDK_INT >= 31) {
                lp.dimAmount = 0.2f;
                lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius(px(dp, 24));
            }
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
    }

    private Sheet() {}
}
