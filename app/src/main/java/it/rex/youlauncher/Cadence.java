package it.rex.youlauncher;

/**
 * Ritmo degli sfondi animati. Si misura ogni quanto lo schermo si aggiorna davvero, perché molti telefoni passano da soli
 * da 120 a 60 Hz e indietro, e si disegna ogni N aggiornamenti: intervalli tutti uguali, quindi niente scatti.
 */
final class Cadence {
    private float period = 1e9f / 60;
    private long last, drawn;
    private int misses;

    void reset() {
        last = drawn = 0;
        misses = 0;
    }

    /** t: istante dell'aggiornamento dello schermo (nanosecondi). Vero se tocca disegnare. */
    boolean due(long t, int fps) {
        if (last != 0) {
            float d = t - last;
            if (d > 3e6f && d < 1.5f * period) {
                // un cambio netto di frequenza si segue subito, le piccole variazioni con calma
                period += (d - period) * (Math.abs(d - period) > 0.2f * period ? 1f : 0.1f);
                misses = 0;
            } else if (d >= 1.5f * period && d < 6e7f && ++misses >= 6) {
                period = d;                                      // non sono fotogrammi persi: lo schermo è più lento
                misses = 0;
            }
        }
        last = t;
        // a metà strada (60 su uno schermo da 90) si sceglie sempre lo stesso passo, senza alternare
        int step = Math.max(1, (int) Math.ceil(1e9f / fps / period - 0.35f));
        return drawn == 0 || t - drawn > (step - 0.5f) * period;
    }

    void drew(long t) {
        drawn = t;
    }
}
