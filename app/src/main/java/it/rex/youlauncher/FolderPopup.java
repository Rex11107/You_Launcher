package it.rex.youlauncher;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Cartella aperta in stile Material 3 Expressive: una scheda grande al centro dello schermo che si
 * espande dall'icona della cartella con una molla, con il nome in alto (tocco = rinomina), le app in
 * una griglia ariosa e un pulsante per aggiungerne altre.
 */
final class FolderPopup {
    interface Host {
        Bitmap icon(String key, int size);
        String label(String key);
        boolean isNew(String key);
        void open(String key, View icon);
        void longPress(String key);
        void rename();
        void addApps();
        /** Falso per le sezioni del cassetto: niente nome da cambiare e niente app da aggiungere. */
        default boolean editable() { return true; }
        /** Dove si apre: al centro, dal basso o a tutto schermo (vedi FolderLook). */
        default int where() { return FolderLook.CENTER; }
        /** Colore della scheda; 0 = quello normale. */
        default int color() { return 0; }
        /** Menu del contenitore e suo aspetto. */
        default void menu() {}
        default void look() {}
        /** Nuovo ordine deciso trascinando. */
        default void reorder(List<String> keys) {}
        /** App trascinata fuori dalla scheda. */
        default void takeOut(String key) {}
    }

    static Dialog show(Activity a, Theme th, View anchor, String title, List<String> keys, Host h) {
        final float dp = a.getResources().getDisplayMetrics().density;
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Sheet.track(d);

        FrameLayout root = new FrameLayout(a);
        root.setClickable(true);

        int sw = a.getResources().getDisplayMetrics().widthPixels;
        int sh = a.getResources().getDisplayMetrics().heightPixels;
        final boolean full = h.where() == FolderLook.FULL, low = h.where() == FolderLook.BOTTOM, edit = h.editable();
        int cardW = full ? sw - px(dp, 16) : low ? Math.min(sw - px(dp, 24), px(dp, 560)) : Math.min(sw - px(dp, 40), px(dp, 420));
        final int n = keys.size();
        final int cols = full ? AppSections.cols() : low ? 4 : n <= 4 ? Math.max(2, n) : n <= 9 ? 3 : 4;

        final LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setClipChildren(false);
        card.setPadding(px(dp, 16), px(dp, 22), px(dp, 16), px(dp, 16));
        int solid = h.color() != 0 ? h.color() : 0xFF000000 | th.surfaceHigh, color = th.glassUi ? Theme.alpha(solid, 0.88f) : solid;
        card.setBackground(cardBg(th, color, px(dp, 36)));
        card.setElevation(px(dp, 6));

        // nome della cartella: grande, al centro, si rinomina toccandolo
        TextView name = new TextView(a);
        name.setText(title);
        name.setTextColor(th.onTile);
        name.setTypeface(th.titleFace);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        if (edit) {
            name.setContentDescription(title + ", " + T.t("tocca per rinominare"));
            name.setOnClickListener(v -> close(d, card, () -> h.rename()));
        }
        card.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView sub = new TextView(a);
        sub.setText(n + T.n(n, " app", " app") + (edit ? " · " + T.t("trascina per riordinare") : ""));
        sub.setTextColor(th.sub);
        sub.setTypeface(th.bodyFace);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = px(dp, 2);
        sl.bottomMargin = px(dp, 14);
        card.addView(sub, sl);

        // griglia delle app
        int cellW = (cardW - px(dp, 32)) / cols;
        int iconS = Math.min(Math.round(px(dp, 58) * AppTile.SCALE), Math.round(cellW * 0.74f));
        final String subText = sub.getText().toString();
        final Grid rows = new Grid(a, cols, edit);
        rows.keys.addAll(keys);
        rows.drag = new Grid.Drag() {
            private boolean out(float rawY) {
                int[] l = new int[2];
                card.getLocationOnScreen(l);
                return rawY < l[1] - px(dp, 12) || rawY > l[1] + card.getHeight() + px(dp, 12);
            }

            @Override
            public void move(float rawY) {
                sub.setText(out(rawY) ? T.t("Rilascia per toglierla dal contenitore") : T.t("Lasciala dove vuoi, o trascinala fuori"));
            }

            @Override
            public void end(String key, boolean moved, boolean changed, float rawY) {
                sub.setText(subText);
                if (!moved) close(d, card, () -> h.longPress(key));
                else if (out(rawY)) close(d, card, () -> h.takeOut(key));
                else if (changed) h.reorder(new java.util.ArrayList<>(rows.keys));
            }
        };
        for (int i = 0; i < n; i++) {
            final String key = keys.get(i);
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, px(dp, 10), 0, px(dp, 10));
            GradientDrawable pr = new GradientDrawable();
            pr.setColor(Color.TRANSPARENT);
            pr.setCornerRadius(px(dp, 20));
            cell.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), pr, pr));
            final ImageView iv = new ImageView(a);
            iv.setImageBitmap(h.icon(key, iconS));
            iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(iv, new LinearLayout.LayoutParams(iconS, iconS));
            TextView tv = new TextView(a);
            String lbl = h.label(key);
            if (h.isNew(key)) {
                android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder("\u25CF " + lbl);
                sb.setSpan(new android.text.style.ForegroundColorSpan(th.accent), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new android.text.style.RelativeSizeSpan(0.75f), 0, 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                tv.setText(sb);
            } else {
                tv.setText(lbl);
            }
            tv.setTextColor(th.onTile);
            tv.setTypeface(th.bodyFace);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.topMargin = px(dp, 6);
            tl.leftMargin = px(dp, 2);
            tl.rightMargin = px(dp, 2);
            cell.addView(tv, tl);
            cell.setContentDescription(lbl);
            cell.setOnClickListener(v -> {
                d.dismiss();
                h.open(key, iv);
            });
            cell.setOnLongClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                // col dito giù si trascina; dal menu di TalkBack si aprono subito le opzioni
                if (!rows.lift(cell)) close(d, card, () -> h.longPress(key));
                return true;
            });
            rows.addView(cell);
        }
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(rows);
        sv.setClipChildren(false);        // un'app trascinata può uscire dalla scheda
        int rowsN = (n + cols - 1) / cols;
        int estimate = rowsN * (iconS + px(dp, 50));
        int maxH = Math.round(sh * (full ? 0.76f : 0.52f));
        if (estimate > maxH) sv.setClipChildren(true);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                full || estimate > maxH ? maxH : ViewGroup.LayoutParams.WRAP_CONTENT));

        // pulsante tonale "Aggiungi app"
        LinearLayout add = new LinearLayout(a);
        add.setOrientation(LinearLayout.HORIZONTAL);
        add.setGravity(Gravity.CENTER);
        add.setPadding(px(dp, 18), 0, px(dp, 22), 0);
        GradientDrawable ab = new GradientDrawable();
        ab.setColor(h.color() != 0 ? Theme.alpha(th.onTile, 0.18f) : 0xFF000000 | th.secondaryContainer);
        ab.setCornerRadius(px(dp, 24));
        add.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.onSecondaryContainer, 0.16f)), ab, null));
        ImageView plus = new ImageView(a);
        plus.setImageBitmap(SectionIcons.bitmap(SectionIcons.PLUS, px(dp, 20), th.onSecondaryContainer, th.onSecondaryContainer, 0));
        add.addView(plus, new LinearLayout.LayoutParams(px(dp, 20), px(dp, 20)));
        TextView at = new TextView(a);
        at.setText(T.t("Aggiungi app"));
        at.setTextColor(th.onSecondaryContainer);
        at.setTypeface(th.bodyFace, android.graphics.Typeface.BOLD);
        at.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        at.setPadding(px(dp, 8), 0, 0, 0);
        add.addView(at);
        add.setOnClickListener(v -> close(d, card, () -> h.addApps()));
        LinearLayout foot = new LinearLayout(a);
        foot.setGravity(Gravity.CENTER);
        foot.addView(round(a, th, dp, SectionIcons.PALETTE, T.t("Aspetto del contenitore"), () -> close(d, card, h::look)));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(dp, 48));
        al.leftMargin = al.rightMargin = px(dp, 8);
        foot.addView(add, al);
        foot.addView(round(a, th, dp, SectionIcons.MORE, T.t("Altre opzioni"), () -> close(d, card, h::menu)));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fl.topMargin = px(dp, 10);
        if (edit) card.addView(foot, fl);

        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, low ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : Gravity.CENTER);
        if (low) cl.bottomMargin = px(dp, 28);
        root.addView(card, cl);
        root.setOnClickListener(v -> close(d, card, null));

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setWindowAnimations(0);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0f; // il velo lo fa la radice, che sfuma insieme alla scheda
            if (Sheet.glass && android.os.Build.VERSION.SDK_INT >= 31) {
                lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius(px(dp, 28));
            }
            w.setAttributes(lp);
        }
        final ColorDrawable veil = new ColorDrawable(Color.BLACK);
        veil.setAlpha(0);
        root.setBackground(veil);
        final int dark = Sheet.glass && android.os.Build.VERSION.SDK_INT >= 31 ? 56 : 102;
        final Spring shade = new Spring(x -> veil.setAlpha(Math.max(0, Math.min(255, Math.round(x)))));
        shade.tune(500f, 1f, 1f);
        root.setTag(shade);

        // si espande dall'icona della cartella
        card.setAlpha(0f);
        card.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                card.getViewTreeObserver().removeOnPreDrawListener(this);
                float px = card.getWidth() / 2f, py = card.getHeight() / 2f;
                if (anchor != null && anchor.isAttachedToWindow()) {
                    int[] an = new int[2], cn = new int[2];
                    anchor.getLocationOnScreen(an);
                    card.getLocationOnScreen(cn);
                    px = an[0] + anchor.getWidth() / 2f - cn[0];
                    py = an[1] + anchor.getHeight() / 2f - cn[1];
                }
                if (low) {
                    // sale dal basso, a portata di pollice
                    card.setTranslationY(card.getHeight() * 0.6f);
                    shade.to(dark, null);
                    Move.of(card).spring(320f, 0.82f).to(1f, 0, 0, 1f).start();
                    return true;
                }
                card.setPivotX(px);
                card.setPivotY(py);
                card.setScaleX(0.25f);
                card.setScaleY(0.25f);
                shade.to(dark, null);
                Move.of(card).spring(340f, 0.76f).to(1f, 0, 0, 1f).start();
                return true;
            }
        });
        d.show();
        return d;
    }

    private static View round(Activity a, Theme th, float dp, String[] icon, String desc, Runnable run) {
        ImageView b = new ImageView(a);
        b.setImageBitmap(SectionIcons.bitmap(icon, px(dp, 22), th.onTile, th.onTile, 0));
        b.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Theme.alpha(th.onTile, 0.1f));
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.16f)), g, null));
        b.setContentDescription(desc);
        b.setOnClickListener(v -> run.run());
        b.setLayoutParams(new LinearLayout.LayoutParams(px(dp, 48), px(dp, 48)));
        return b;
    }

    /** Griglia in cui le app si spostano trascinandole: le altre scorrono al nuovo posto. */
    static final class Grid extends ViewGroup {
        interface Drag {
            void move(float rawY);
            void end(String key, boolean moved, boolean changed, float rawY);
        }

        /** Le app nell'ordine attuale. */
        final List<String> keys = new java.util.ArrayList<>();
        Drag drag;
        private final List<View> order = new java.util.ArrayList<>();
        private final int cols, slop;
        private final boolean movable;
        private int rowH;
        private View lifted;
        private boolean down, moved, changed;
        private float x0, y0, rawX, rawY;

        Grid(android.content.Context c, int cols, boolean movable) {
            super(c);
            this.cols = cols;
            this.movable = movable;
            slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
            setClipChildren(false);
        }

        @Override
        public void onViewAdded(View v) {
            super.onViewAdded(v);
            order.add(v);
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), n = getChildCount();
            rowH = 0;
            for (int i = 0; i < n; i++) {
                View c = getChildAt(i);
                c.measure(MeasureSpec.makeMeasureSpec(w / cols, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                rowH = Math.max(rowH, c.getMeasuredHeight());
            }
            setMeasuredDimension(w, rowH * ((n + cols - 1) / cols));
        }

        /** Una riga con poche app si centra, così due app non restano appoggiate a sinistra. */
        private float slotX(int i) {
            int n = getChildCount(), cw = getWidth() / cols;
            return i % cols * cw + (n < cols ? (cols - n) * cw / 2f : 0);
        }

        @Override
        protected void onLayout(boolean ch, int l, int t, int r, int b) {
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                int x = Math.round(slotX(i)), y = i / cols * rowH;
                c.layout(x, y, x + c.getMeasuredWidth(), y + c.getMeasuredHeight());
            }
        }

        /** Alza un'app sotto il dito; falso se non c'è un dito sullo schermo. */
        boolean lift(View v) {
            if (!down || !movable) return false;
            lifted = v;
            moved = changed = false;
            getParent().requestDisallowInterceptTouchEvent(true);
            v.setElevation(12);
            v.animate().scaleX(1.14f).scaleY(1.14f).setDuration(Motion.POP).setInterpolator(Motion.pop()).start();
            return true;
        }

        @Override
        public boolean dispatchTouchEvent(android.view.MotionEvent e) {
            int a = e.getActionMasked();
            rawX = e.getRawX();
            rawY = e.getRawY();
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                down = true;
                x0 = rawX;
                y0 = rawY;
            }
            if (lifted != null) {
                if (a == android.view.MotionEvent.ACTION_MOVE) follow();
                else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                    // al figlio arriva un annullamento: il dito che si alza non deve aprire l'app
                    android.view.MotionEvent c = android.view.MotionEvent.obtain(e);
                    c.setAction(android.view.MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(c);
                    c.recycle();
                    down = false;
                    drop(a == android.view.MotionEvent.ACTION_UP);
                }
                return true;
            }
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) down = false;
            return super.dispatchTouchEvent(e) || a == android.view.MotionEvent.ACTION_DOWN;
        }

        private void follow() {
            if (!moved && Math.hypot(rawX - x0, rawY - y0) < slop) return;
            moved = true;
            // lo spostamento parte dal posto in cui l'app era stata disposta all'inizio
            lifted.setTranslationX(startX() + rawX - x0);
            lifted.setTranslationY(startY() + rawY - y0);
            drag.move(rawY);
            float cx = lifted.getX() + lifted.getWidth() / 2f, cy = lifted.getY() + rowH / 2f;
            if (cy < -rowH * 0.4f || cy > getHeight() + rowH * 0.4f) return;
            int c = Math.max(0, Math.min(cols - 1, (int) ((cx - slotX(0)) / (getWidth() / cols)))), r = Math.max(0, (int) (cy / rowH));
            int to = Math.min(order.size() - 1, r * cols + c), from = order.indexOf(lifted);
            if (to == from) return;
            order.remove(from);
            order.add(to, lifted);
            keys.add(to, keys.remove(from));
            changed = true;
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            for (int i = 0; i < order.size(); i++) if (order.get(i) != lifted) settle(order.get(i), i);
        }

        private float sx, sy;
        private View startOf;

        private float startX() {
            if (startOf != lifted) {
                startOf = lifted;
                sx = lifted.getTranslationX();
                sy = lifted.getTranslationY();
            }
            return sx;
        }

        private float startY() {
            return sy;
        }

        private void settle(View v, int slot) {
            v.animate().translationX(slotX(slot) - v.getLeft()).translationY(slot / cols * rowH - v.getTop())
                    .setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).start();
        }

        private void drop(boolean commit) {
            View v = lifted;
            lifted = null;
            startOf = null;
            int i = order.indexOf(v);
            v.setElevation(0);
            v.animate().scaleX(1f).scaleY(1f).translationX(slotX(i) - v.getLeft()).translationY(i / cols * rowH - v.getTop())
                    .setDuration(Motion.POP).setInterpolator(Motion.pop()).start();
            getParent().requestDisallowInterceptTouchEvent(false);
            if (commit) drag.end(keys.get(i), moved, changed, rawY);
            else if (changed) drag.end(keys.get(i), true, true, y0);
        }
    }

    private static void close(Dialog d, View card, Runnable after) {
        // torna nell'icona da cui è uscita; se si stava ancora aprendo, inverte da dov'è
        Object shade = card.getParent() instanceof View ? ((View) card.getParent()).getTag() : null;
        if (shade instanceof Spring) ((Spring) shade).to(0, null);
        boolean low = card.getTranslationY() != 0 || card.getLayoutParams() instanceof FrameLayout.LayoutParams
                && (((FrameLayout.LayoutParams) card.getLayoutParams()).gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM;
        Move.of(card).spring(480f, 1f).fade(520f).to(0f, 0, low ? card.getHeight() * 0.6f : 0, low ? 1f : 0.3f).out(card.getHeight())
                .withEndAction(() -> {
                    try {
                        d.dismiss();
                    } catch (Exception ignored) {
                    }
                    if (after != null) after.run();
                }).start();
    }

    private static Drawable cardBg(Theme th, int color, float r) {
        if (!th.smooth) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(color);
            g.setCornerRadius(r);
            return g;
        }
        return new Drawable() {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas c) {
                android.graphics.Rect b = getBounds();
                p.setColor(color);
                c.drawPath(Theme.smoothRect(b.left, b.top, b.right, b.bottom, r), p);
            }

            @Override
            public void getOutline(android.graphics.Outline o) {
                o.setRoundRect(getBounds(), r);
            }

            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }

    private static int px(float dp, float v) {
        return Math.round(v * dp);
    }

    private FolderPopup() {}
}
