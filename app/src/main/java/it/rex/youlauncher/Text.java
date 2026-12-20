package it.rex.youlauncher;

import java.text.Normalizer;
import java.util.Locale;

/** Testo per le ricerche: senza accenti e in maiuscolo, così "città" trova anche "CITTA". */
final class Text {
    static String normalize(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT);
    }

    private Text() {}
}
