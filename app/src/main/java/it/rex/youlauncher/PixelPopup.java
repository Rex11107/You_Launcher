package it.rex.youlauncher;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

/**
 * Menu a comparsa come sulla home dei Pixel: una scheda arrotondata che si apre vicino al dito,
 * con poche voci (simbolo e testo). Si chiude toccando fuori o scegliendo una voce.
 */
final class PixelPopup {
    interface OnPick {
        void pick(int which);
    }

    /** Mostra il menu con il centro in alto vicino a (x, y), coordinate dello schermo. */
    static PopupWindow show(Activity a, Theme th, View anchor, int x, int y, String[][] icons, String[] labels, OnPick cb) {
        float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(dp, 6), px(dp, 6), px(dp, 6), px(dp, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF000000 | th.surfaceHigh);
        bg.setCornerRadius(px(dp, 24));
        box.setBackground(bg);
        box.setElevation(8 * dp);
        final PopupWindow[] pw = new PopupWindow[1];
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(dp, 14), 0, px(dp, 20), 0);
            row.setMinimumHeight(px(dp, 52));
            GradientDrawable rb = new GradientDrawable();
            rb.setCornerRadius(px(dp, 18));
            rb.setColor(0xFFFFFFFF);
            row.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), null, rb));
            ImageView iv = new ImageView(a);
            Bitmap b = SectionIcons.bitmap(icons[i], px(dp, 24), th.onTile, th.accent, 0);
            iv.setImageBitmap(b);
            row.addView(iv, new LinearLayout.LayoutParams(px(dp, 24), px(dp, 24)));
            TextView t = new TextView(a);
            t.setText(labels[i]);
            t.setTextColor(th.onTile);
            t.setTypeface(th.bodyFace);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            t.setPadding(px(dp, 14), 0, 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOnClickListener(v -> {
                if (pw[0] != null) pw[0].dismiss();
                cb.pick(which);
            });
            box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = box.getMeasuredWidth(), h = box.getMeasuredHeight();
        int sw = a.getResources().getDisplayMetrics().widthPixels, sh = a.getResources().getDisplayMetrics().heightPixels;
        int m = px(dp, 12);
        int left = Math.max(m, Math.min(sw - w - m, x - w / 2));
        // sotto il dito se c'è posto, altrimenti sopra
        int top = y + px(dp, 12);
        if (top + h > sh - m) top = Math.max(m, y - h - px(dp, 12));
        PopupWindow p = new PopupWindow(box, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        p.setBackgroundDrawable(new ColorDrawable(0));
        p.setOutsideTouchable(true);
        p.setAnimationStyle(android.R.style.Animation_Dialog);
        p.setElevation(8 * dp);
        pw[0] = p;
        try {
            p.showAtLocation(anchor, Gravity.TOP | Gravity.START, left, top);
        } catch (Exception e) {
            return null;
        }
        return p;
    }

    private static int px(float dp, float v) {
        return Math.round(v * dp);
    }

    private PixelPopup() {}
}
