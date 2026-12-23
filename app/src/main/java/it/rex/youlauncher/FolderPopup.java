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
        /** A tutto schermo invece che in una scheda al centro. */
        default boolean full() { return false; }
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
        final boolean full = h.full(), edit = h.editable();
        int cardW = full ? sw - px(dp, 16) : Math.min(sw - px(dp, 40), px(dp, 420));
        final int n = keys.size();
        final int cols = full ? AppSections.cols() : n <= 4 ? Math.max(2, n) : n <= 9 ? 3 : 4;

        final LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setPadding(px(dp, 16), px(dp, 22), px(dp, 16), px(dp, 16));
        int color = th.glassUi ? Theme.alpha(0xFF000000 | th.surfaceHigh, 0.88f) : 0xFF000000 | th.surfaceHigh;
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
        sub.setText(n + T.n(n, " app", " app") + (edit ? " · " + T.t("tocca il nome per rinominare") : ""));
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
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        int cellW = (cardW - px(dp, 32)) / cols;
        int iconS = Math.min(Math.round(px(dp, 58) * AppTile.SCALE), Math.round(cellW * 0.74f));
        LinearLayout row = null;
        for (int i = 0; i < n; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                rows.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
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
                close(d, card, () -> h.longPress(key));
                return true;
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        if (row != null) {
            for (int i = n % cols; i != 0 && i < cols; i++) {
                row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(rows);
        int rowsN = (n + cols - 1) / cols;
        int estimate = rowsN * (iconS + px(dp, 50));
        int maxH = Math.round(sh * (full ? 0.76f : 0.52f));
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                full || estimate > maxH ? maxH : ViewGroup.LayoutParams.WRAP_CONTENT));

        // pulsante tonale "Aggiungi app"
        LinearLayout add = new LinearLayout(a);
        add.setOrientation(LinearLayout.HORIZONTAL);
        add.setGravity(Gravity.CENTER);
        add.setPadding(px(dp, 18), 0, px(dp, 22), 0);
        GradientDrawable ab = new GradientDrawable();
        ab.setColor(0xFF000000 | th.secondaryContainer);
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
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(dp, 48));
        al.gravity = Gravity.CENTER_HORIZONTAL;
        al.topMargin = px(dp, 10);
        if (edit) card.addView(add, al);

        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(card, cl);
        root.setOnClickListener(v -> close(d, card, null));

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setWindowAnimations(0);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.4f;
            if (Sheet.glass && android.os.Build.VERSION.SDK_INT >= 31) {
                lp.dimAmount = 0.22f;
                lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius(px(dp, 28));
            }
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }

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
                card.setPivotX(px);
                card.setPivotY(py);
                card.setScaleX(0.25f);
                card.setScaleY(0.25f);
                card.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(Math.round(Motion.ENTER * 1.3f))
                        .setInterpolator(Motion.spring(0.72f)).start();
                return true;
            }
        });
        d.show();
        return d;
    }

    private static void close(Dialog d, View card, Runnable after) {
        card.animate().cancel();
        card.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f)
                .setDuration(Motion.EXIT).setInterpolator(Motion.EASE_IN)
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
