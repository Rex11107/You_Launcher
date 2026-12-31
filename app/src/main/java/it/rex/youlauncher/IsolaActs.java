package it.rex.youlauncher;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Azioni che si possono dare ai gesti dell'isola e ai tasti degli strumenti rapidi. */
final class IsolaActs {
    static final String PAGES = "today,tools,inbox,weather,tasks", BTNS = "torch,ring,shot,lock";
    /** Le pagine scelte, precedute da quelle nuove che mancano. */
    static String merge(String had) {
        java.util.List<String> l = new java.util.ArrayList<>(), old = split(had);
        for (String x : new String[]{"today", "inbox", "weather"}) if (!old.contains(x)) l.add(x);
        l.addAll(old);
        return String.join(",", l);
    }

    static final String[] ALL_PAGES = {"today", "tools", "inbox", "weather", "tasks", "apps", "volumes"};
    /** Tasti possibili negli strumenti rapidi. */
    static final String[] ALL_BTNS = {"torch", "ring", "shot", "lock", "shade", "quick", "recents", "power", "clock"};
    /** Gesti sull'isola con qualcosa dentro: le prime sette riguardano ciò che mostra. */
    static final String[] ON = {"open", "app", "away", "play", "next", "prev", "tools", "shade", "quick", "recents", "shot", "lock", "torch", "ring", "power", "clock", "today", "inbox", "weather", "none"};
    /** Gesti sulla fotocamera quando è vuota. */
    static final String[] EMPTY = {"tools", "today", "inbox", "weather", "play", "next", "prev", "shade", "quick", "recents", "shot", "lock", "torch", "ring", "power", "clock", "none"};

    static String name(String id) {
        switch (id) {
            case "open": return T.t("Apri l'isola");
            case "app": return T.t("Vai all'app");
            case "away": return T.t("Mandala via");
            case "play": return T.t("Riproduci o metti in pausa");
            case "next": return T.t("Brano successivo");
            case "prev": return T.t("Brano precedente");
            case "tools": return T.t("Strumenti rapidi");
            case "shade": return T.t("Tendina di Android");
            case "quick": return T.t("Impostazioni rapide");
            case "recents": return T.t("App recenti");
            case "shot": return "Screenshot";
            case "lock": return T.t("Blocca");
            case "torch": return T.t("Torcia");
            case "ring": return T.t("Suoneria");
            case "power": return T.t("Menu di spegnimento");
            case "clock": return T.t("Orologio");
            case "tasks": return T.t("Attività");
            case "apps": return T.t("Le tue app");
            case "volumes": return T.t("Volume e luminosità");
            case "today": return T.t("Oggi");
            case "inbox": return T.t("Notifiche");
            case "weather": return T.t("Meteo");
            case "time": return T.t("Orologio");
            case "date": return T.t("Data");
            case "event": return T.t("Prossimo evento");
            case "alarm": return T.t("Prossima sveglia");
            case "notes": return T.t("Icone delle notifiche");
            case "net": return T.t("Wi-Fi o rete mobile");
            case "batt": return T.t("Batteria");
            default: return T.t("Niente");
        }
    }

    static int icon(String id) {
        switch (id) {
            case "torch": return 0xf00b;
            case "ring": return 0xe7f5;
            case "shot": return 0xf7d2;
            case "lock": return 0xe899;
            case "shade": return 0xe5cf;
            case "quick": return 0xe429;
            case "recents": return 0xe03d;
            case "power": return 0xe63c;
            case "tools": return 0xe429;
            case "today": return 0xe8df;
            case "inbox": return 0xe7f5;
            case "weather": return 0xf172;
            case "tasks": return 0xe9de;
            case "apps": return 0xf09a;
            case "volumes": return 0xe050;
            default: return 0xe425;
        }
    }

    /** Elenco separato da virgole, nell'ordine scelto; mai vuoto se c'è un valore di partenza. */
    static String[] list(SharedPreferences p, String key, String def) {
        List<String> out = split(p.getString(key, def));
        if (out.isEmpty()) out = split(def);
        return out.toArray(new String[0]);
    }

    static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        for (String x : s.split(",")) if (!x.trim().isEmpty() && !out.contains(x.trim())) out.add(x.trim());
        return out;
    }

    private IsolaActs() {}
}
