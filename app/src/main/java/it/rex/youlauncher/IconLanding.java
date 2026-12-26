package it.rex.youlauncher;

import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.UserHandle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Tornando alla home con il gesto, l'app rimpicciolisce fin dentro la sua icona. Con un launcher esterno è il sistema a
 * muovere la finestra: nell'intent di ritorno chiede dove si trova l'icona e, se vuole, una superficie con il suo disegno
 * da portarsi dietro. È il protocollo "GestureNavContract" di Android (Launcher3, dal 2020): c'è sui Pixel e su chi usa
 * la stessa navigazione; altrove la richiesta non arriva e non cambia niente.
 */
final class IconLanding implements SurfaceHolder.Callback2 {
    static final String REQUEST = "gesture_nav_contract_v1";
    private static final String CALLBACK = "android.intent.extra.REMOTE_CALLBACK";
    private static final String POSITION = "gesture_nav_contract_icon_position";
    private static final String SURFACE = "gesture_nav_contract_surface_control";
    private static final String FINISHED = "gesture_nav_contract_finish_callback";

    /** Trova l'icona di un'app fra quelle in vista; riempie r con la sua posizione nella finestra. */
    interface Finder {
        View find(ComponentName app, UserHandle user, RectF r);
    }

    /** Com'è andato l'ultimo ritorno, per dirlo nelle impostazioni. */
    static final int NONE = 0, NOT_ASKED = 1, NOT_SEEN = 2, SENT = 3, DONE = 4, IGNORED = 5;
    static int last = NONE;

    static boolean active() {
        return now != null;
    }

    /** Quello in corso: ce n'è al massimo uno. */
    private static IconLanding now;
    private static int count;
    private final int id = ++count;
    private static final Handler MAIN = new Handler(Looper.getMainLooper(), m -> {
        if (now != null && now.id == m.what) { // un avviso in ritardo di un ritorno precedente non conta
            last = m.arg1 == 1 ? DONE : IGNORED;
            end();
        }
        return true;
    });

    private final Message reply;
    private final RectF at = new RectF();
    private final Picture art = new Picture();
    private View icon;
    private SurfaceView carrier;
    private boolean drawn;

    private IconLanding(Message reply) {
        this.reply = reply;
    }

    /** Legge la richiesta dall'intent e risponde. Vero se un'icona c'è e l'app ci sta tornando dentro. */
    @SuppressWarnings("deprecation")
    static boolean answer(Intent i, FrameLayout root, boolean allowed, Finder f) {
        if (i == null || !i.hasExtra(REQUEST)) return false;
        IconLanding l;
        ComponentName app;
        UserHandle user;
        try {
            Bundle b = i.getBundleExtra(REQUEST);
            i.removeExtra(REQUEST);
            if (b == null || !allowed || android.os.Build.VERSION.SDK_INT < 30 || !Motion.systemOn()) return false;
            app = b.getParcelable(Intent.EXTRA_COMPONENT_NAME);
            user = b.getParcelable(Intent.EXTRA_USER);
            Message cb = b.getParcelable(CALLBACK);
            if (app == null || user == null || cb == null || cb.replyTo == null) return false;
            l = new IconLanding(cb);
        } catch (Exception e) {
            return false; // un intent malformato non deve fermare la home
        }
        end();
        last = NOT_SEEN;
        l.icon = f.find(app, user, l.at);
        if (l.icon == null || l.at.width() < 1 || l.at.height() < 1) return false;
        l.begin(root);
        return true;
    }

    private void begin(FrameLayout root) {
        now = this;
        last = SENT;
        send(null);
        int w = Math.round(at.width()), h = Math.round(at.height());
        // il disegno dell'icona, preso prima di nasconderla
        Canvas c = art.beginRecording(w, h);
        int[] rl = new int[2];
        root.getLocationInWindow(rl);
        RectF in = icon instanceof AppTile ? ((AppTile) icon).iconRect() : null;
        if (in != null) c.translate(-in.left, -in.top);
        else c.scale(at.width() / icon.getWidth(), at.height() / icon.getHeight()); // nel carosello le icone hanno misure diverse
        icon.draw(c);
        art.endRecording();
        carrier = new SurfaceView(root.getContext());
        carrier.setZOrderOnTop(true);
        carrier.getHolder().setFormat(PixelFormat.TRANSPARENT);
        carrier.getHolder().addCallback(this);
        carrier.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.leftMargin = Math.round(at.left) - rl[0];
        lp.topMargin = Math.round(at.top) - rl[1];
        root.addView(carrier, lp);
        // se il sistema non avvisa della fine, l'icona torna comunque
        MAIN.sendEmptyMessageDelayed(id, 1200);
    }

    private void send(android.view.SurfaceControl s) {
        try {
            Bundle b = new Bundle();
            b.putParcelable(POSITION, at);
            if (s != null) b.putParcelable(SURFACE, s);
            Message done = Message.obtain();
            done.what = id;
            done.arg1 = 1;
            done.replyTo = new Messenger(MAIN);
            b.putParcelable(FINISHED, done);
            Message m = Message.obtain();
            m.copyFrom(reply);
            m.setData(b);
            reply.replyTo.send(m);
        } catch (Exception ignored) {
        }
    }

    private void paint(SurfaceHolder h) {
        try {
            Canvas c = h.lockHardwareCanvas();
            if (c == null) return;
            c.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
            art.draw(c);
            h.unlockCanvasAndPost(c);
            if (!drawn) {
                drawn = true;
                hide(true); // da qui l'icona la porta il sistema, dentro la finestra che si chiude
            }
        } catch (Exception ignored) {
        }
    }

    private void hide(boolean on) {
        if (icon instanceof AppTile) ((AppTile) icon).away(on);
        else icon.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
    }

    @Override
    public void surfaceCreated(SurfaceHolder h) {
        if (now != this) return;
        paint(h);
        send(carrier.getSurfaceControl());
    }

    @Override
    public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {
        if (now == this) paint(h);
    }

    @Override
    public void surfaceRedrawNeeded(SurfaceHolder h) {
        if (now == this) paint(h);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder h) {
    }

    /** L'icona torna al suo posto; il disegno prestato al sistema sparisce un attimo dopo, così non c'è un vuoto. */
    static void end() {
        IconLanding l = now;
        now = null;
        MAIN.removeCallbacksAndMessages(null);
        if (l == null || l.carrier == null) return;
        l.hide(false);
        final View c = l.carrier;
        c.postDelayed(() -> {
            if (c.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) c.getParent()).removeView(c);
        }, 24);
    }
}
