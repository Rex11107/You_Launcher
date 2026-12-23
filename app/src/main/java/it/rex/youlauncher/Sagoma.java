package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Path;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sagome ricalcate da disegni liberi (CC0 o pubblico dominio, vedi CREDITI.md) con poche "ossa": ogni punto sa quanto
 * segue testa, orecchio, zampa e coda, così la figura si piega solo lì e il resto resta com'è stato disegnato.
 */
final class Sagoma {
    /** Tipi di parte: o contorno, f pelo in luce, c taglio (linea), e occhio. */
    static final class Part {
        char kind;
        float[] x, y, px, py;
        float[][] w;
    }

    private static final Map<String, Sagoma> ALL = new HashMap<>();
    private static final Map<String, Bitmap> PEOPLE = new HashMap<>();
    private static final String[] NAMES = {"rame", "bimba", "velo", "scialle", "uomo"};

    private final List<String> bones = new ArrayList<>();
    private final List<float[]> pivots = new ArrayList<>();
    final List<Part> parts = new ArrayList<>();
    private float[] angle;

    static synchronized void load(Context c) {
        if (!ALL.isEmpty()) return;
        try {
            read(c.getAssets().open("figure/sagome.txt"));
            for (String n : NAMES) PEOPLE.put(n, BitmapFactory.decodeStream(c.getAssets().open("figure/" + n + ".png")));
        } catch (Exception e) {
            ALL.clear();
        }
    }

    static void read(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        Sagoma s = null;
        for (String l; (l = r.readLine()) != null; ) {
            String[] f = l.split(" ");
            if (f[0].equals("#")) {
                ALL.put(f[1], s = new Sagoma());
                s.angle = new float[Integer.parseInt(f[2])];
            } else if (f[0].equals("b")) {
                s.bones.add(f[1]);
                s.pivots.add(new float[]{Float.parseFloat(f[2]), Float.parseFloat(f[3])});
            } else {
                Part p = new Part();
                int n = f.length - 1;
                p.kind = f[0].charAt(0);
                p.x = new float[n];
                p.y = new float[n];
                p.w = new float[n][];
                for (int i = 0; i < n; i++) {
                    String[] v = f[i + 1].split(",");
                    p.x[i] = Float.parseFloat(v[0]);
                    p.y[i] = Float.parseFloat(v[1]);
                    p.w[i] = new float[v.length - 2];
                    for (int k = 2; k < v.length; k++) p.w[i][k - 2] = Integer.parseInt(v[k]) / 99f;
                }
                p.px = p.x.clone();
                p.py = p.y.clone();
                s.parts.add(p);
            }
        }
        r.close();
    }

    static Sagoma get(String name) {
        return ALL.get(name);
    }

    static Bitmap person(String name) {
        return PEOPLE.get(name);
    }

    static void person(String name, Bitmap b) {
        PEOPLE.put(name, b);
    }

    void rest() {
        java.util.Arrays.fill(angle, 0f);
    }

    /** Gradi in senso orario attorno all'articolazione; senza effetto se la figura non ha quell'osso. */
    void turn(String bone, float deg) {
        int i = bones.indexOf(bone);
        if (i >= 0) angle[i] = deg;
    }

    /** Calcola i punti nella posa; tall e wide allargano appena la figura (respiro, stiracchiata). */
    void pose(float tall, float wide) {
        int n = angle.length;
        for (Part p : parts) {
            for (int i = 0; i < p.x.length; i++) {
                float x = p.x[i], y = p.y[i];
                // dalla punta verso la radice: ogni osso trascina quelli che vengono dopo
                for (int b = 0; b < n; b++) {
                    float a = angle[b] * p.w[i][b];
                    if (a == 0f) continue;
                    float[] o = pivots.get(b);
                    double q = Math.toRadians(a);
                    float cs = (float) Math.cos(q), sn = (float) Math.sin(q), dx = x - o[0], dy = y - o[1];
                    x = o[0] + dx * cs - dy * sn;
                    y = o[1] + dx * sn + dy * cs;
                }
                p.px[i] = x * wide;
                p.py[i] = y < 0 ? y * tall : y;
            }
        }
    }

    /** Contorno della parte, ammorbidito tra un punto e l'altro. */
    static void trace(Part p, Path out) {
        int n = p.px.length;
        out.moveTo((p.px[n - 1] + p.px[0]) / 2f, (p.py[n - 1] + p.py[0]) / 2f);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            out.quadTo(p.px[i], p.py[i], (p.px[i] + p.px[j]) / 2f, (p.py[i] + p.py[j]) / 2f);
        }
        out.close();
    }

    Path path(char kind) {
        Path out = new Path();
        out.setFillType(Path.FillType.EVEN_ODD);
        for (Part p : parts) if (p.kind == kind) trace(p, out);
        return out;
    }
}
