package it.rex.youlauncher;

import android.view.MotionEvent;
import android.view.View;

/** L'icona cede subito sotto il dito e torna con una molla, senza aspettare che il tocco sia riconosciuto. */
final class Press {
    /** touch riceve il tocco, target è ciò che si muove. */
    static void on(View touch, View target) {
        touch.setOnTouchListener((v, e) -> {
            react(target, e.getActionMasked());
            return false;
        });
    }

    static void react(View v, int action) {
        if (WidgetTile.press == 2 || !Motion.systemOn()) return;
        if (action == MotionEvent.ACTION_DOWN) go(v, 900f, 1f, WidgetTile.press == 1 ? 0.86f : WidgetTile.press == 3 ? 0.96f : 0.91f);
        else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) go(v, 420f, WidgetTile.press == 1 ? 0.4f : 0.6f, 1f);
    }

    private static void go(View v, float k, float z, float scale) {
        Move m = Move.of(v);
        m.spring(k, z).to(m.running() ? m.alpha() : v.getAlpha(), 0, 0, scale).start();
    }

    private Press() {}
}
