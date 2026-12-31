package it.rex.youlauncher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;

import java.util.List;
import java.util.function.Supplier;

/**
 * La zona che riceve il dito. L'isola è tutta disegnata, quindi per i comandi vocali e gli interruttori (Voice Access,
 * Switch Access) non ci sarebbe niente da premere: qui si dichiarano l'isola e i suoi tasti, ognuno con nome e posto.
 */
@SuppressLint("ViewConstructor")
final class IsolaPad extends View {
    private final Supplier<IsolaView> isola;

    IsolaPad(Context c, Supplier<IsolaView> isola) {
        super(c);
        this.isola = isola;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    @Override
    public AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return nodes;
    }

    private final AccessibilityNodeProvider nodes = new AccessibilityNodeProvider() {
        @Override
        public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
            IsolaView v = isola.get();
            if (id == HOST_VIEW_ID) {
                AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain(IsolaPad.this);
                onInitializeAccessibilityNodeInfo(n);
                if (v == null) return n;
                n.setContentDescription(v.said());
                if (v.stage() != IsolaView.OPEN) click(n);
                for (int i = 0; i < v.spots().size(); i++) n.addChild(IsolaPad.this, i);
                return n;
            }
            List<RectF> l = v == null ? null : v.spots();
            if (l == null || id < 0 || id >= l.size()) return null;
            AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain(IsolaPad.this, id);
            n.setParent(IsolaPad.this);
            n.setPackageName(getContext().getPackageName());
            n.setClassName(android.widget.Button.class.getName());
            n.setContentDescription(v.said(id));
            Rect r = new Rect();
            l.get(id).roundOut(r); // la finestra che disegna parte dall'angolo dello schermo: le misure sono già quelle
            n.setBoundsInScreen(r);
            n.setVisibleToUser(true);
            n.setEnabled(true);
            click(n);
            return n;
        }

        @Override
        public boolean performAction(int id, int action, Bundle args) {
            IsolaView v = isola.get();
            if (v == null || action != AccessibilityNodeInfo.ACTION_CLICK) return false;
            if (id != HOST_VIEW_ID) return v.press(id);
            v.go(IsolaView.OPEN);
            return true;
        }
    };

    private static void click(AccessibilityNodeInfo n) {
        n.setClickable(true);
        n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
    }
}
