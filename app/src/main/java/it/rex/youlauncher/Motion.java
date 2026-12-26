package it.rex.youlauncher;

import android.animation.ValueAnimator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/**
 * Tempi e curve delle animazioni, uguali in tutto il launcher: le curve "emphasized" e "standard"
 * di Material 3, con durate vicine a quelle di Material 3 Expressive.
 * Entrate più lunghe e decise, uscite più brevi: ciò che si chiude non deve far aspettare.
 */
final class Motion {
    /** Pannelli che entrano (cassetto, pagina a sinistra, impostazioni, pagine della guida). */
    static long ENTER = 340;
    /** Pannelli che escono. */
    static long EXIT = 200;
    /** Dissolvenze e cambi di contenuto sul posto. */
    static long FADE = 160;
    /** Risposta al tocco (sollevare un'icona, rimbalzo indietro). */
    static long QUICK = 120;
    /** Comparsa con rimbalzo (nuovo elemento sulla home). */
    static long POP = 360;

    /** Velocità scelta nelle impostazioni: 0 lenta, 1 normale, 2 rapida. */
    static float factor = 1f;

    static void setSpeed(int s) {
        factor = s == 0 ? 1.45f : s == 2 ? 0.7f : 1f;
        ENTER = Math.round(340 * factor);
        EXIT = Math.round(200 * factor);
        FADE = Math.round(160 * factor);
        QUICK = Math.round(120 * factor);
        POP = Math.round(360 * factor);
    }

    /** Rimbalzo delle molle: 0 nessuno, 1 leggero, 2 vivace. */
    static int bounce = 1;

    /** Smorzamento secondo il rimbalzo scelto (1 = nessun rimbalzo). */
    static float damp(float z) {
        return bounce == 0 ? 1f : bounce == 2 ? Math.max(0.42f, z - 0.2f) : z;
    }

    /** Apertura dei menu: 0 scorrimento, 1 zoom, 2 dissolvenza. */
    static int menu;

    /** Decelerazione marcata: per ciò che entra. */
    static final Interpolator EASE_OUT = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    /** Accelerazione marcata: per ciò che esce. */
    static final Interpolator EASE_IN = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    /** Curva standard: per spostamenti e cambi sul posto. */
    static final Interpolator STANDARD = new PathInterpolator(0.2f, 0f, 0f, 1f);

    /** Rimbalzo morbido: molla di Material 3 Expressive con smorzamento basso (si vede il rimbalzo). */
    static Interpolator pop() {
        return spring(damp(0.55f));
    }

    /** Molla per i movimenti nello spazio (pannelli, cassetto): smorzamento alto, solo un accenno di rimbalzo. */
    static Interpolator spatial() {
        return spring(damp(0.85f));
    }

    /**
     * Molla smorzata vera, compressa nella durata dell'animazione: rapporto di smorzamento damping (0-1),
     * frequenza scelta perché a t = 1 la molla sia ferma. Nessun fotogramma in più rispetto a una curva.
     */
    static Interpolator spring(float damping) {
        final float z = Math.max(0.2f, Math.min(0.99f, damping));
        final float w = 7.5f / z; // e^(-z·w) ≈ 0,0006: ferma alla fine
        final float wd = w * (float) Math.sqrt(1 - z * z);
        return t -> {
            if (t >= 1f) return 1f;
            double e = Math.exp(-z * w * t);
            return (float) (1 - e * (Math.cos(wd * t) + (z * w / wd) * Math.sin(wd * t)));
        };
    }

    /** Le animazioni di sistema sono attive? (Opzioni sviluppatore → Scala animazione) */
    static boolean systemOn() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    private Motion() {}
}
