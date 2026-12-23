package it.rex.youlauncher;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Il gatto nero degli sfondi alla finestra. Non è un insieme di figure pronte ma un solo corpo snodato: ogni posa è un
 * elenco di punti (schiena, petto, zampe, coda, testa) nello stesso ordine, quindi per cambiare posa il gatto si muove
 * davvero. Sopra la posa si sommano i gesti: respiro, orecchie, coda, sguardi, con pause e scatti irregolari.
 * Unità: larghezza schermo = 100; origine sul davanzale; y negativa = verso l'alto; guarda a sinistra.
 */
final class CatArt {
    static final int SLEEP = 0, WAKE = 1, STRETCH = 2, GROOM = 3, WATCH = 4, EAT = 5, NAP = 6, PLAY = 7, REST = 8;

    /** Cosa fa il gatto a quest'ora (0-24). */
    static int pose(float h) {
        if (h < 5f) return SLEEP;
        if (h < 7f) return WAKE;
        if (h < 8f) return STRETCH;
        if (h < 10f) return GROOM;
        if (h < 12f) return WATCH;
        if (h < 14f) return EAT;
        if (h < 16f) return NAP;
        if (h < 18f) return PLAY;
        if (h < 20f) return WATCH;
        if (h < 22f) return REST;
        if (h < 23.5f) return WATCH;
        return SLEEP;
    }

    // ---------- pose: stessi punti, nello stesso ordine ----------

    // inizio di ogni gruppo nell'elenco
    private static final int HEAD = 32, NEAR = 37, FAR = 43, HIND = 49, HIND2 = 55, TAIL = 61, HAUNCH = 71, N = 77;
    /*
     * corpo: 16 punti in senso orario dalla nuca; testa: x, y, gradi, quanto è di fronte, quanto è di spalle;
     * zampe: spalla, gomito, piede (vicina e lontana, davanti e dietro); coda: 5 punti; coscia: arco.
     */
    private static final float[] SIT = {
            -3.4f, -26.6f, 0.9f, -23.0f, 4.6f, -16.6f, 8.2f, -9.6f, 9.8f, -4.4f, 9.0f, -0.5f, 6f, 0f, -1.5f, 0f,
            -3.4f, -1.4f, -3.6f, -5.4f, -4.4f, -8.6f, -6.0f, -9.6f, -7.6f, -12.4f, -8.7f, -17.4f, -8.3f, -22.2f, -7.4f, -25.4f,
            -7.6f, -28.8f, 0, 0, 0,
            -5.6f, -15.5f, -4.9f, -8.6f, -6.2f, -0.5f, -7f, -15.5f, -6.6f, -8.8f, -8.4f, -0.4f,
            5f, -5f, 2f, -2f, -3.4f, -0.5f, 5f, -5f, 1f, -2f, -4.4f, -0.5f,
            8.6f, -1.4f, 13.4f, -0.2f, 15.6f, -0.9f, 18.6f, -1.6f, 20.4f, -4.0f,
            -2.6f, -7.6f, 2.6f, -11.4f, 6.2f, -5.4f};
    private static final float[] BACK = {
            3.4f, -25.2f, 5.7f, -21.6f, 7.1f, -15.6f, 9.2f, -8.8f, 9.9f, -4.0f, 8.4f, -0.4f, 4.5f, 0f, -4.2f, 0f,
            -8.2f, -0.4f, -9.8f, -4.2f, -9.1f, -9.0f, -8.0f, -12.8f, -6.9f, -16.4f, -5.8f, -21.2f, -4.4f, -24.2f, -3.4f, -25.4f,
            -0.2f, -28.8f, 0, 0, 1,
            0f, -14f, 0f, -9f, 0f, -3f, 0f, -14f, 0f, -9f, 0f, -3f,
            4f, -5f, 4f, -3f, 6.4f, -0.6f, -4f, -5f, -4f, -3f, -6.4f, -0.6f,
            2.6f, -1.4f, 6.2f, 1.6f, 7.2f, 6.4f, 5.2f, 11.4f, 1.6f, 14.4f,
            5.4f, -9.6f, 8.0f, -6.6f, 7.0f, -2.2f};
    private static final float[] CURL = {
            -8.2f, -8.4f, -4.2f, -11.0f, 3.2f, -12.4f, 10.2f, -10.6f, 14.4f, -6.0f, 13.8f, -1.6f, 10f, 0f, -1.5f, 0f,
            -5f, 0f, -7f, -0.4f, -9f, -0.2f, -11f, 0f, -12.6f, -0.6f, -12.8f, -2.6f, -12f, -5.4f, -10.6f, -7.4f,
            -11.8f, -4.6f, -16, 0.18f, 0,
            -6f, -4f, -7f, -1.8f, -13.4f, -0.5f, -6f, -4f, -7f, -1.8f, -11.4f, -0.5f,
            8f, -5f, 3f, -2.4f, -2.4f, -0.7f, 8f, -5f, 3f, -2.4f, -1f, -0.7f,
            13.2f, -2.4f, 11.6f, 0.4f, 4.6f, 0.8f, -3.0f, 0.5f, -9.0f, -0.2f,
            1.6f, -3.4f, 5.2f, -10.2f, 11.6f, -5.6f};
    private static final float[] LOAF = {
            -7.2f, -15.2f, -3.6f, -13.6f, 3.4f, -12.9f, 9.8f, -11.0f, 13.6f, -6.2f, 13.2f, -1.4f, 10.4f, 0f, 0.8f, 0f,
            -1.6f, -0.6f, -2.8f, -2.4f, -5.4f, -2.2f, -8.4f, -2.0f, -10.8f, -3.6f, -12.2f, -7.6f, -12.0f, -12.0f, -11.0f, -14.6f,
            -11.4f, -18.0f, 0, 0, 0,
            -8.4f, -7f, -6f, -2.2f, -15f, -0.6f, -9f, -7f, -7f, -2.4f, -16.8f, -0.5f,
            8f, -5f, 5f, -2.4f, -0.6f, -0.6f, 8f, -5f, 4f, -2f, 0.6f, -0.6f,
            12.6f, -1.8f, 16.2f, -0.4f, 13f, 0.5f, 7.6f, 0.5f, 3f, 0f,
            1.4f, -4.0f, 5.4f, -11.0f, 11.0f, -5.2f};
    private static final float[] DOZE = {
            -8.4f, -9.4f, -4.4f, -11.8f, 3f, -12.4f, 9.8f, -10.8f, 13.8f, -6.2f, 13.4f, -1.4f, 10.4f, 0f, 0.8f, 0f,
            -1.6f, -0.6f, -2.8f, -2.2f, -5.4f, -1.4f, -8.4f, -1.0f, -11.2f, -1.4f, -12.8f, -3.6f, -12.6f, -6.4f, -11.0f, -8.4f,
            -14.2f, -5.4f, 4, 0, 0,
            -8.4f, -5.6f, -7f, -1.8f, -17.4f, -0.6f, -9f, -5.6f, -8f, -2f, -19.4f, -0.5f,
            8f, -5f, 5f, -2.4f, -0.6f, -0.6f, 8f, -5f, 4f, -2f, 0.6f, -0.6f,
            13f, -1.6f, 17.6f, 0f, 19.4f, 3.0f, 18.8f, 7.2f, 20.4f, 10.4f,
            1.4f, -4.0f, 5.4f, -10.6f, 11.0f, -5.2f};
    private static final float[] STAND = {
            -9.8f, -20.4f, -6.2f, -19.2f, 1f, -17.8f, 7f, -18.4f, 11.6f, -16.8f, 13.2f, -13.6f, 12.4f, -10.2f, 9f, -8.6f,
            5.6f, -10.2f, 1.4f, -9.6f, -2.4f, -8.8f, -6f, -8.4f, -9.4f, -9.6f, -11.6f, -13.2f, -12.2f, -17f, -11.4f, -19.6f,
            -14.8f, -21.8f, 4, 0, 0,
            -8f, -12.4f, -6.8f, -6.4f, -7.8f, -0.5f, -9f, -12.4f, -9.8f, -6.4f, -10.8f, -0.5f,
            9.6f, -12.4f, 12.8f, -5.6f, 10.8f, -0.5f, 8.6f, -12.4f, 9.2f, -5.8f, 6.6f, -0.5f,
            12.8f, -15.4f, 17.2f, -17.4f, 19.6f, -22f, 19.0f, -27f, 21.0f, -30.4f,
            6.0f, -10.6f, 7.4f, -16.0f, 12.0f, -14.4f};
    private static final float[] BOW = {
            -12.4f, -9.2f, -8.4f, -9.0f, -0.6f, -10.6f, 6.4f, -17.0f, 11.6f, -19.4f, 14.2f, -16.6f, 13.6f, -11.8f, 9.8f, -9.4f,
            6.2f, -10.6f, 2.6f, -7.6f, -2f, -4.8f, -6.4f, -3.4f, -10.4f, -3.0f, -13.2f, -4.0f, -14.4f, -6.2f, -13.8f, -8.4f,
            -17.0f, -8.8f, 10, 0, 0,
            -9.4f, -5.6f, -12.4f, -2.2f, -22.4f, -0.5f, -10f, -5.6f, -13.6f, -2.4f, -24.8f, -0.5f,
            10.4f, -13f, 13.6f, -6f, 11.4f, -0.5f, 9.4f, -13f, 10.4f, -6.2f, 7.6f, -0.5f,
            13.4f, -17.6f, 17.4f, -20.6f, 18.0f, -26.0f, 15.4f, -30.4f, 16.6f, -34.4f,
            6.8f, -11.6f, 8.4f, -17.2f, 12.8f, -15.6f};
    private static final float[] FEED = {
            -9.0f, -11.2f, -5.0f, -13.6f, 2.2f, -14.6f, 8.8f, -12.2f, 12.6f, -7.0f, 12.2f, -1.4f, 9.6f, 0f, -0.6f, 0f,
            -2.4f, -1.2f, -2.6f, -4.4f, -5f, -4.2f, -7.4f, -4.4f, -9.8f, -5.0f, -11.8f, -6.4f, -12.2f, -8.6f, -11.0f, -10.6f,
            -14.8f, -8.0f, -34, 0, 0,
            -7f, -8f, -5f, -4f, -8.2f, -0.5f, -8f, -8f, -6.6f, -4.2f, -10.4f, -0.5f,
            6f, -5f, 3f, -2.4f, -2.6f, -0.6f, 6f, -5f, 2f, -2f, -1f, -0.6f,
            12f, -1.6f, 16.4f, -0.2f, 20f, -0.6f, 23.2f, 0.2f, 26.4f, -1.0f,
            -0.6f, -5.4f, 4.0f, -12.0f, 9.6f, -5.6f};
    private static final float[] CROUCH = {
            -8.8f, -14.6f, -4.8f, -14.4f, 2.2f, -14.4f, 8.8f, -13.0f, 12.8f, -7.6f, 12.4f, -1.6f, 9.8f, 0f, -0.4f, 0f,
            -2.2f, -1.2f, -2.6f, -4.4f, -5f, -4.6f, -7.6f, -4.8f, -10.4f, -6.2f, -12.4f, -9.0f, -12.6f, -12.0f, -11.4f, -14.2f,
            -14.4f, -15.4f, -12, 0, 0,
            -8f, -9f, -7f, -4.4f, -10.6f, -0.5f, -8.6f, -8.6f, -6.4f, -4.2f, -9.0f, -0.5f,
            6f, -5f, 3f, -2.4f, -2.6f, -0.6f, 6f, -5f, 2f, -2f, -1f, -0.6f,
            12.2f, -2f, 16.6f, -1f, 20.2f, -2.4f, 23.2f, -5.6f, 24.0f, -9.6f,
            -0.6f, -5.4f, 4.0f, -12.4f, 9.8f, -6.0f};

    /** Testa: 14 punti dalla base dell'orecchio sinistro; di profilo, di fronte, di spalle. */
    private static final float[] SIDE = {-2.3f, -3.7f, -1.7f, -6.6f, 0.0f, -4.6f, 0.3f, -4.6f, 2.9f, -7.0f, 4.5f, -2.9f, 5.0f, -0.1f, 4.0f, 3.1f, 0.7f, 4.2f, -3.0f, 3.7f, -4.9f, 2.6f, -5.5f, 1.1f, -4.5f, -0.6f, -3.5f, -2.4f};
    private static final float[] FRONT = {-4.7f, -1.9f, -4.5f, -6.8f, -1.3f, -4.3f, 1.3f, -4.3f, 4.5f, -6.8f, 4.7f, -1.9f, 5.3f, 0.6f, 4.4f, 2.8f, 2.0f, 4.1f, 0f, 4.4f, -2.0f, 4.1f, -4.4f, 2.8f, -5.3f, 0.6f, -5.1f, -0.7f};
    private static final float[] NAPE = {-4.6f, -1.8f, -4.6f, -6.5f, -1.4f, -4.4f, 1.4f, -4.4f, 4.6f, -6.5f, 4.6f, -1.8f, 5.0f, 0.6f, 4.3f, 3.1f, 2.1f, 4.4f, 0f, 4.7f, -2.1f, 4.4f, -4.3f, 3.1f, -5.0f, 0.6f, -4.9f, -0.7f};

    // ---------- stato ----------

    private static final int INK = 0xFF0B0A0E, FOLD = 0xFF25232B;
    private final int iris;
    private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float[] k = new float[N], from = new float[N], skull = new float[28];
    private float[] key;
    private float start = -100f, pace = 1f;
    /** Quanto è buio, da 0 a 1 (pupille larghe). */
    float night;
    /** Luce che arriva dal sole o dalla luna: colore del bordo e lato (-1 sinistra, 1 destra). */
    int edge = FOLD;
    float side = 1f;
    /** Accelera i passaggi tra le pose (anteprima). */
    float hurry = 1f;

    CatArt(int iris) {
        this.iris = iris;
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeCap(Paint.Cap.ROUND);
        s.setStrokeJoin(Paint.Join.ROUND);
    }

    // ---------- tempo: pause e scatti, mai onde regolari ----------

    private static float ease(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3f - 2f * x);
    }

    /** Numero fisso ma imprevedibile tra 0 e 1. */
    private static float hash(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7FFFFFFF) / 2147483648f;
    }

    /** Un gesto breve ogni tanto: vale da 0 a 1 mentre accade (dura len secondi), 0 per il resto. */
    private static float gesture(float t, float every, float len, int seed) {
        int n = (int) (t / every);
        float at = hash(n * 7 + seed) * (every - len), x = (t - n * every - at) / len;
        return x <= 0f || x >= 1f ? 0f : x;
    }

    /** Sguardo che resta fermo, poi si sposta di scatto con una punta di rimbalzo: valori tra -1 e 1. */
    private static float glance(float t, float hold, int seed) {
        int n = (int) (t / hold);
        float a = hash(n * 3 + seed) * 2f - 1f, b = hash(n * 3 + 3 + seed) * 2f - 1f, x = (t - n * hold - hold * 0.8f) / 0.38f;
        float over = x > 0f && x < 1.6f ? 0.10f * (float) Math.sin(Math.min(1.6f, x) * Math.PI) * (x > 0.8f ? 1f : 0f) : 0f;
        return a + (b - a) * (ease(x) - over);
    }

    /** Respiro: si riempie in fretta, si svuota piano, poi una pausa. */
    private static float breath(float t, float period) {
        float x = t % period / period;
        return x < 0.36f ? ease(x / 0.36f) : x < 0.86f ? 1f - ease((x - 0.36f) / 0.5f) : 0f;
    }

    private static float bump(float x) {
        return x <= 0f || x >= 1f ? 0f : (float) Math.sin(Math.PI * x);
    }

    // ---------- regia ----------

    /** gx: dove sta la luce (-1 sinistra, 1 destra); poke: 1 appena toccato, poi scende a 0. */
    void draw(Canvas c, int pose, float t, float hour, float gx, float poke) {
        float[] want = SIT;
        float open = 1f, yawn = 0f, face = 0f, period = 3.4f, tailLife = 1f;
        float cyc;
        switch (pose) {
            case SLEEP:
                want = CURL;
                open = 0f;
                period = 4.6f;
                tailLife = 0.12f;
                break;
            case WAKE: {
                // all'inizio dorme quasi sempre, poi alza la testa sempre più a lungo
                float awake = Math.max(0.15f, Math.min(0.95f, (hour - 5f) / 1.7f));
                cyc = t % 34f / 34f;
                boolean up = cyc > 1f - awake;
                want = up ? LOAF : CURL;
                yawn = up ? bump((t % 34f - 34f * (1f - awake) - 2.4f) / 2.4f) : 0f;
                open = up ? 0.35f + 0.5f * awake * ease(glance(t, 5f, 3) + 0.6f) : 0f;
                tailLife = 0.3f;
                period = 4.2f;
                break;
            }
            case STRETCH:
                cyc = t % 30f;
                want = cyc < 3f ? STAND : cyc < 9.5f ? BOW : cyc < 13f ? STAND : SIT;
                yawn = bump((cyc - 5f) / 3f);
                open = want == BOW ? 0.15f : 1f;
                break;
            case GROOM: want = SIT; break;
            case EAT:
                cyc = t % 42f;
                want = cyc < 31f ? FEED : SIT;
                open = want == FEED ? 0.3f : 1f;
                tailLife = 0.45f;
                break;
            case NAP:
                want = DOZE;
                open = gesture(t, 17f, 3.2f, 5) > 0 ? 0.4f : 0f;
                period = 4.4f;
                tailLife = 0.4f;
                break;
            case PLAY: want = CROUCH; tailLife = 1.7f; break;
            case REST:
                want = LOAF;
                face = ease(glance(t, 9f, 11) * 3f);
                open = 0.72f + 0.28f * glance(t, 6f, 2);
                tailLife = 0.6f;
                break;
            default:
                want = BACK;
                // ogni tanto si volta a controllare chi c'è nella stanza
                face = window(gesture(t, 38f, 6f, 9));
                break;
        }
        shape(want, t);
        if (poke > 0) {                                                     // toccato: si gira verso di te e chiude piano gli occhi
            float e = ease(Math.min(1f, (1f - poke) * 6f)) * ease(poke * 5f);
            face = Math.max(face, pose == SLEEP || pose == NAP || pose == EAT ? 0.18f * e : e);
            open = Math.max(open, e * 0.9f) * (1f - 0.92f * bump((1f - poke - 0.42f) / 0.26f));
        }
        if (gesture(t, 5.2f, 0.17f, 21) > 0) open = 0f;                      // battito
        float air = breath(t, period);
        for (int i = 1; i <= 4; i++) k[i * 2 + 1] -= air * (i == 2 || i == 3 ? 0.42f : 0.2f);
        k[HEAD + 1] -= air * 0.14f;

        float look = glance(t, 4.7f, 31);
        if (pose == WATCH) {
            // la testa segue la luce, con piccoli scatti dietro a uccelli e auto
            float turn = Math.max(-1f, Math.min(1f, gx * 0.75f + 0.34f * look)) * (1f - face);
            k[HEAD] += turn * 1.1f;
            k[HEAD + 2] += turn * 7f;
            k[HEAD + 4] = (1f - face) * (1f - 0.34f * Math.max(0f, -turn));
        } else if (pose == REST || pose == WAKE || pose == STRETCH || pose == EAT && key == SIT) {
            k[HEAD + 2] += look * 6f * open;
            k[HEAD] += look * 0.3f;
        }
        k[HEAD + 3] = Math.max(k[HEAD + 3], face);
        k[HEAD + 4] = Math.min(k[HEAD + 4], 1f - face);

        float lick = 0f, ball = 0f;
        if (pose == GROOM) lick = groom(t);
        if (pose == EAT) feed(t);
        if (pose == PLAY) ball = play(t);
        if (yawn > 0) k[HEAD + 2] += 20f * yawn;
        tail(t, tailLife);

        shadow(c);
        if (pose == EAT) bowl(c);
        if (pose == PLAY) yarn(c, ball);
        paint(c, t, open * (1f - yawn), yawn, lick);
        if (pose == EAT && key == FEED) rim(c);
    }

    /** Entrata e uscita morbide per un gesto lungo. */
    private static float window(float x) {
        return x <= 0f ? 0f : ease(x * 8f) * ease((1f - x) * 8f);
    }

    /** Passaggio alla posa voluta: parte dai punti di adesso, con un po' di slancio e zampe leggermente in ritardo. */
    private void shape(float[] want, float t) {
        if (key == null || t < start) {
            key = want;
            start = t - 100f;
        }
        if (want != key) {
            blend(t);
            System.arraycopy(k, 0, from, 0, N);
            // più i punti sono lontani, più tempo serve
            float far = Math.abs(want[1] - from[1]) + Math.abs(want[HEAD] - from[HEAD]);
            pace = (0.7f + Math.min(1f, far / 24f)) * hurry;
            key = want;
            start = t;
        }
        blend(t);
    }

    private void blend(float t) {
        float x = (t - start) / pace;
        if (x >= 1.4f) {
            System.arraycopy(key, 0, k, 0, N);
            return;
        }
        float head = ease(x * 1.25f), body = ease(x), legs = ease((x - 0.10f) * 1.1f), end = ease((x - 0.25f) * 0.95f);
        for (int i = 0; i < N; i++) {
            float w = i < HEAD || i == TAIL || i == TAIL + 1 ? body : i < NEAR ? head : i < TAIL ? legs : i < TAIL + 4 ? (body + end) / 2f : i < HAUNCH ? end : body;
            k[i] = from[i] + (key[i] - from[i]) * w;
        }
        // a metà strada la schiena si alza appena: il peso passa sulle zampe
        float lift = 1.1f * bump(x);
        for (int i = 1; i <= 3; i++) k[i * 2 + 1] -= lift;
    }

    /** Si lecca la zampa a raffiche, se la passa due volte dietro l'orecchio, poi si ferma a guardare. */
    private float groom(float t) {
        float c = t % 16f;
        float raise = ease(c / 0.8f) * ease((12.4f - c) / 0.8f), wipe = 0f, lick = 0f;
        if (c > 7.2f && c < 11.6f) {
            float w = (c - 7.2f) % 2.2f / 2.2f;
            wipe = w < 0.35f ? ease(w / 0.35f) : 1f - ease((w - 0.35f) / 0.65f);
        }
        boolean licking = c > 0.9f && c < 3.6f || c > 4.3f && c < 6.9f;
        if (licking) lick = bump(c * 2.7f % 1f);
        // gomito fuori, piede davanti al muso; durante la passata sale dietro l'orecchio e scende sulla guancia
        put(NEAR + 2, -10.6f + 1.2f * wipe, -13.6f - 3.4f * wipe, raise);
        put(NEAR + 4, -13.6f + 7.6f * wipe, -21.4f - 0.5f * lick - 13.2f * wipe, raise);
        float down = raise * (1f - wipe);
        k[HEAD] += -1.2f * down + 0.2f * wipe;
        k[HEAD + 1] += 2.0f * down - 0.55f * lick + 1.6f * wipe;
        k[HEAD + 2] += -26f * down + 5f * lick - 20f * wipe;
        return licking ? lick : 0f;
    }

    private void feed(float t) {
        if (key != FEED) return;
        // mastica a gruppi, con brevi fermate
        float on = t % 5.4f < 4.2f ? 1f : 0f, bite = on * bump(t * 2.3f % 1f);
        k[HEAD + 1] += 0.75f * bite;
        k[HEAD] -= 0.3f * bite;
        k[HEAD + 2] += -5f * bite + (on == 0 ? 7f : 0f);
    }

    /** Agguato: fermo a fissare, sculetta, colpo secco, poi richiama il gomitolo. Restituisce dove sta il gomitolo. */
    private float play(float t) {
        float c = t % 11f, ball = 0f, hit = 0f, pull = 0f;
        if (c > 2.2f && c < 3.8f) {                                          // sculetta prima dello scatto
            float w = (float) Math.sin((c - 2.2f) * 17f) * 0.5f * bump((c - 2.2f) / 1.6f);
            for (int i = 3; i <= 6; i++) k[i * 2] += w;
            k[HEAD + 1] += 1.3f * ease((c - 2.2f) / 0.6f);
        }
        if (c >= 3.8f && c < 5f) hit = c < 3.95f ? (c - 3.8f) / 0.15f : 1f - ease((c - 4.15f) / 0.6f);
        if (c >= 3.9f) ball = -9f * (1f - (float) Math.exp(-(c - 3.9f) * 2.6f));
        if (c >= 7f) {
            pull = ease((c - 7f) / 0.7f) * ease((10.4f - c) / 0.6f);
            ball += 9f * ease((c - 7.8f) / 1.8f);
        }
        float px = -21.6f + ball * 0.9f;
        put(NEAR + 2, -13f, -9.6f, Math.max(hit, pull));
        put(NEAR + 4, hit > 0 ? -22.8f : Math.max(-27f, px + 3f), hit > 0 ? -3.6f : -5.2f, Math.max(hit, pull));
        k[HEAD] += -1.6f * hit - 1.2f * pull;
        k[HEAD + 1] += 1.2f * hit + 1.4f * pull;
        k[HEAD + 2] += -6f * hit - 0.5f * ball;
        for (int i = 0; i < 2; i++) k[i * 2] -= 0.8f * hit;
        return ball;
    }

    private void put(int i, float x, float y, float w) {
        k[i] += (x - k[i]) * w;
        k[i + 1] += (y - k[i + 1]) * w;
    }

    /** La coda parte dalla base e la punta arriva dopo: colpetti a gruppi, poi riposo. */
    private void tail(float t, float life) {
        for (int i = 1; i < 5; i++) {
            float q = t - i * 0.13f, burst = window(gesture(q, 6.3f, 2.6f, 41)), far = i * i / 16f;
            float slow = glance(q, 5.6f, 51) * 0.9f, flick = burst * (float) Math.sin(q * 6.2f) * (0.4f + far);
            // si muove di traverso rispetto a come sta la coda
            float dx = k[TAIL + i * 2] - k[TAIL + i * 2 - 2], dy = k[TAIL + i * 2 + 1] - k[TAIL + i * 2 - 1], l = Math.max(0.5f, (float) Math.hypot(dx, dy));
            float a = life * far * (slow + 1.5f * flick);
            k[TAIL + i * 2] += -dy / l * a;
            float y = k[TAIL + i * 2 + 1] + dx / l * a;
            // appoggiata sul davanzale non può entrarci
            k[TAIL + i * 2 + 1] = key != BACK && key != DOZE && k[TAIL + i * 2 + 1] < 1.5f ? Math.min(y, 1.4f) : y;
        }
    }

    // ---------- disegno ----------

    private Paint ink(int col) {
        f.setColor(col);
        return f;
    }

    private Paint pen(int col, float w) {
        s.setColor(col);
        s.setStrokeWidth(w);
        return s;
    }

    /** Sagoma morbida e chiusa che passa per i punti dati (x, y alternati). */
    static Path blob(float... p) {
        return smooth(p, 0, p.length / 2, -1, -1);
    }

    /** Come blob, con al più due punte vive (le orecchie). */
    private static Path smooth(float[] p, int at, int n, int tipA, int tipB) {
        Path out = new Path();
        out.moveTo(p[at], p[at + 1]);
        for (int i = 0; i < n; i++) {
            int a = at + (i + n - 1) % n * 2, b = at + i * 2, c = at + (i + 1) % n * 2, d = at + (i + 2) % n * 2;
            float in = i == tipA || i == tipB ? 0f : 1 / 6f, to = (i + 1) % n == tipA || (i + 1) % n == tipB ? 0f : 1 / 6f;
            out.cubicTo(p[b] + (p[c] - p[a]) * in, p[b + 1] + (p[c + 1] - p[a + 1]) * in, p[c] - (p[d] - p[b]) * to, p[c + 1] - (p[d + 1] - p[b + 1]) * to, p[c], p[c + 1]);
        }
        out.close();
        return out;
    }

    /** Arto o coda: segue i punti con spessore che cambia da w0 a w1. */
    private Path limb(int at, int n, float w0, float w1, boolean paw) {
        int m = (n - 1) * 6;
        float[] e = new float[(m + 1) * 4];
        for (int i = 0; i <= m; i++) {
            float u = i / 6f;
            int j = Math.min(n - 2, (int) u);
            float v = u - j, x = spot(at, n, j, v, 0), y = spot(at, n, j, v, 1);
            float dx = spot(at, n, j, v + 0.02f, 0) - spot(at, n, j, v - 0.02f, 0), dy = spot(at, n, j, v + 0.02f, 1) - spot(at, n, j, v - 0.02f, 1);
            float l = Math.max(1e-4f, (float) Math.hypot(dx, dy)), w = (w0 + (w1 - w0) * (float) Math.pow(i / (float) m, 0.7)) / 2f;
            e[i * 2] = x - dy / l * w;
            e[i * 2 + 1] = y + dx / l * w;
            int o = (2 * m + 1 - i) * 2;
            e[o] = x + dy / l * w;
            e[o + 1] = y - dx / l * w;
        }
        Path out = new Path();
        out.moveTo(e[0], e[1]);
        for (int i = 1; i <= 2 * m + 1; i++) out.lineTo(e[i * 2], e[i * 2 + 1]);
        out.close();
        // tondi nello stesso verso del contorno, altrimenti dove si sovrappongono resta un buco
        float area = 0;
        for (int i = 0; i <= 2 * m + 1; i++) {
            int o = (i + 1) % (2 * m + 2);
            area += e[i * 2] * e[o * 2 + 1] - e[o * 2] * e[i * 2 + 1];
        }
        Path.Direction way = area > 0 ? Path.Direction.CW : Path.Direction.CCW;
        float x = k[at + n * 2 - 2], y = k[at + n * 2 - 1];
        out.addCircle(x, y, w1 / 2f, way);
        out.addCircle(k[at], k[at + 1], w0 / 2f, way);
        if (paw) {                                                          // piede: allungato in avanti
            Path toe = new Path();
            r.set(x - w1 * 1.05f, y - w1 * 0.50f, x + w1 * 0.55f, y + w1 * 0.36f);
            toe.addOval(r, way);
            float a = (float) Math.toDegrees(Math.atan2(k[at + 3] - y, k[at + 2] - x));
            if (y < -3f) {                                                  // sollevato: segue la zampa
                Matrix m2 = new Matrix();
                m2.setRotate(a + 180f, x, y);
                toe.transform(m2);
            }
            out.addPath(toe);
        }
        return out;
    }

    /** Collo: dal garrese alla nuca, largo quanto il pelo del petto. */
    private Path neck() {
        float x0 = (k[2] + k[26]) / 2f, y0 = (k[3] + k[27]) / 2f, x1 = k[HEAD] + 0.5f, y1 = k[HEAD + 1] + 0.6f;
        float dx = x1 - x0, dy = y1 - y0, l = Math.max(0.01f, (float) Math.hypot(dx, dy)), nx = -dy / l, ny = dx / l;
        float a = Math.min(4.2f, 0.35f * (float) Math.hypot(k[2] - k[26], k[3] - k[27])), b = 3.5f;
        Path p = new Path();
        p.moveTo(x0 + nx * a, y0 + ny * a);
        p.lineTo(x1 + nx * b, y1 + ny * b);
        p.lineTo(x1 - nx * b, y1 - ny * b);
        p.lineTo(x0 - nx * a, y0 - ny * a);
        p.close();
        return p;
    }

    /** Punto sulla curva che passa per le articolazioni; axis 0 = x, 1 = y. */
    private float spot(int at, int n, int j, float v, int axis) {
        float a = k[at + Math.max(0, j - 1) * 2 + axis], b = k[at + j * 2 + axis], c = k[at + (j + 1) * 2 + axis], d = k[at + Math.min(n - 1, j + 2) * 2 + axis];
        float v2 = v * v, v3 = v2 * v;
        return 0.5f * (2 * b + (c - a) * v + (2 * a - 5 * b + 4 * c - d) * v2 + (3 * b - a - 3 * c + d) * v3);
    }

    private void paint(Canvas c, float t, float open, float yawn, float lick) {
        float front = k[HEAD + 3], back = k[HEAD + 4], prof = Math.max(0f, 1f - front - back);
        for (int i = 0; i < 28; i++) skull[i] = SIDE[i] * prof + FRONT[i] * front + NAPE[i] * back;
        // orecchie: ognuna per conto suo, uno scatto ogni tanto
        ear(1, gesture(t, 7.1f, 0.34f, 61), t);
        ear(4, gesture(t, 4.9f, 0.30f, 71), t);
        if (yawn > 0) for (int i = 8; i <= 10; i++) {                         // la mandibola scende
            skull[i * 2 + 1] += 1.9f * yawn * (prof + front);
            skull[i * 2] += 0.7f * yawn * prof;
        }
        Path head = smooth(skull, 0, 14, 1, 4);
        Matrix m = new Matrix();
        m.setRotate(k[HEAD + 2]);
        m.postTranslate(k[HEAD], k[HEAD + 1]);
        head.transform(m);

        Path[] all = {limb(TAIL, 5, 2.7f, 1.7f, false), limb(FAR, 3, 4f, 2f, true), limb(HIND2, 3, 6f, 2f, true),
                smooth(k, 0, 16, -1, -1), limb(HIND, 3, 7f, 2.2f, true), limb(NEAR, 3, 4.6f, 2.2f, true), neck(), head};
        // prima la luce, spostata verso il sole, poi il nero sopra: resta un filo solo dove il pelo la prende
        for (int pass = 0; pass < 2; pass++) {
            c.save();
            c.translate(pass == 0 ? -side * 0.16f : side * 0.40f, pass == 0 ? -0.10f : -0.30f);
            for (Path q : all) c.drawPath(q, ink(pass == 0 ? FOLD : edge));
            c.restore();
        }
        for (Path q : all) c.drawPath(q, ink(INK));

        // poche pieghe, solo dove servono a capire la forma
        Path arc = new Path();
        arc.moveTo(k[HAUNCH], k[HAUNCH + 1]);
        arc.quadTo(k[HAUNCH + 2], k[HAUNCH + 3], k[HAUNCH + 4], k[HAUNCH + 5]);
        if (back < 0.5f) c.drawPath(arc, pen(FOLD, 0.34f));
        if (back < 0.5f && k[NEAR + 5] > -3f) {
            float x = k[NEAR + 2] + 1.5f, y = k[NEAR + 3];
            c.drawLine(x, y - 1.6f, (x + k[NEAR + 4] + 1.2f) / 2f, (y + k[NEAR + 5]) / 2f, pen(FOLD, 0.30f));
        }

        c.save();
        c.concat(m);
        face(c, prof, front, back, open, yawn, lick);
        c.restore();
    }

    private void ear(int tip, float x, float t) {
        float a = bump(x) * (x < 0.5f ? 1f : 0.7f), turn = 0.45f * glance(t, 3.9f, 80 + tip);
        skull[tip * 2] += 1.3f * a + turn;
        skull[tip * 2 + 1] += 0.9f * a;
    }

    private void face(Canvas c, float prof, float front, float back, float open, float yawn, float lick) {
        if (front > 0.55f) {
            float a = ease((front - 0.55f) / 0.35f);
            for (int e = -1; e <= 1; e += 2) eye(c, e * 2.35f, -0.05f, e * 12f, 1.3f, open, a, e * 0.1f);
            Path nose = new Path();
            nose.moveTo(-0.55f, 1.55f);
            nose.lineTo(0.55f, 1.55f);
            nose.lineTo(0, 2.1f);
            nose.close();
            c.drawPath(nose, ink(Theme.alpha(0xFF3A353D, a)));
            for (int e = -1; e <= 1; e += 2) for (int i = 0; i < 2; i++)
                c.drawLine(e * 1.7f, 2.2f + 0.4f * i, e * (6.4f - 0.5f * i), 1.7f + 1.5f * i, pen(Theme.alpha(edge, 0.38f * a), 0.13f));
            if (yawn > 0.05f) mouth(c, 0, 3.4f, 1.1f, 1.8f * yawn);
        } else if (prof > 0.55f) {
            float a = ease((prof - 0.55f) / 0.35f);
            eye(c, -2.6f, -0.45f, -12f, 1.1f, open, a, -0.25f);
            for (int i = 0; i < 3; i++)
                c.drawLine(-4.2f, 1.7f + 0.3f * i, -5.4f + 1.2f * i, 4.0f + 0.5f * i, pen(Theme.alpha(edge, 0.42f * a), 0.13f));
            if (yawn > 0.05f) mouth(c, -3.6f, 2.9f, 0.9f, 1.7f * yawn);
            if (lick > 0.15f) {                                              // la lingua si vede appena
                r.set(-6.3f - 0.5f * lick, 1.9f, -4.4f, 2.8f);
                c.drawOval(r, ink(0xFFB4685F));
            }
        }
    }

    private void mouth(Canvas c, float x, float y, float w, float h) {
        r.set(x - w, y - h * 0.55f, x + w, y + h * 0.75f);
        c.drawOval(r, ink(0xFF5E2F35));
        r.set(x - w * 0.6f, y + h * 0.1f, x + w * 0.6f, y + h * 0.7f);
        c.drawOval(r, ink(0xFFA65F58));
    }

    /** Occhio a mandorla, piccolo: un taglio di colore con la pupilla verticale. */
    private void eye(Canvas c, float x, float y, float deg, float w, float open, float a, float look) {
        c.save();
        c.translate(x, y);
        c.rotate(deg);
        if (open < 0.12f) {
            Path lid = new Path();
            lid.moveTo(-w * 0.9f, 0);
            lid.quadTo(0, 0.55f, w * 0.9f, -0.05f);
            c.drawPath(lid, pen(Theme.alpha(0xFF4A4650, a), 0.24f));
        } else {
            float h = 1.45f * Math.min(1f, open);
            Path al = new Path();
            al.moveTo(-w, 0.12f);
            al.quadTo(-w * 0.1f, -h, w, -0.10f);
            al.quadTo(w * 0.1f, h * 0.95f, -w, 0.12f);
            al.close();
            c.drawPath(al, ink(Theme.alpha(iris, a)));
            c.save();
            c.clipPath(al);
            float q = 0.12f + 0.36f * night;
            r.set(look - q, -1f, look + q, 1f);
            c.drawOval(r, ink(Theme.alpha(INK, a)));
            c.restore();
        }
        c.restore();
    }

    // ---------- intorno al gatto ----------

    private void shadow(Canvas c) {
        float a = Math.min(k[NEAR + 4], k[FAR + 4]) - 1f, b = k[10] + 2f;
        r.set(a, -0.7f, b, 1.3f);
        c.drawOval(r, ink(0x3A000000));
    }

    /** Ciotola di coccio: il fondo sta dietro al muso, il bordo davanti. */
    private void bowl(Canvas c) {
        r.set(-24.4f, -4.3f, -13.6f, -2.3f);
        c.drawOval(r, ink(0xFF6B3F38));
        r.set(-23.4f, -4.0f, -14.6f, -2.6f);
        c.drawOval(r, ink(0xFF8A6048));
        if (key != FEED) rim(c);
    }

    private void rim(Canvas c) {
        Path b = new Path();
        b.moveTo(-24.4f, -3.3f);
        b.quadTo(-19f, -1.2f, -13.6f, -3.3f);
        b.quadTo(-14.2f, 0.2f, -16f, 1.0f);
        b.lineTo(-22f, 1.0f);
        b.quadTo(-23.8f, 0.2f, -24.4f, -3.3f);
        b.close();
        c.drawPath(b, ink(0xFFB0695A));
        Path hi = new Path();
        hi.moveTo(-24.2f, -3.2f);
        hi.quadTo(-19f, -1.1f, -13.8f, -3.2f);
        c.drawPath(hi, pen(0xFFCF8E7C, 0.4f));
    }

    private void yarn(Canvas c, float ball) {
        float x = -23.6f + ball, y = -2.9f, q = 2.9f;
        Path thread = new Path();
        thread.moveTo(x + 1f, -0.2f);
        thread.cubicTo(x + 5f, 1.2f, -18f, -0.6f, -9f, 0.9f);
        thread.quadTo(-3f, 1.8f, 1f, 1.0f);
        c.drawPath(thread, pen(0xFFB0695A, 0.32f));
        r.set(x - q, y - q, x + q, y + q);
        c.drawOval(r, ink(0xFFB0695A));
        c.save();
        c.rotate(ball * 20f, x, y);
        for (int i = -1; i <= 1; i++) {
            Path w = new Path();
            w.moveTo(x - 2.4f, y + i * 1.3f - 0.8f);
            w.quadTo(x + 0.2f, y + i * 1.7f + 0.9f, x + 2.5f, y + i * 1.2f - 0.4f);
            c.drawPath(w, pen(i == 0 ? 0xFFCF8E7C : 0xFF8C4C44, 0.30f));
        }
        c.restore();
    }
}
