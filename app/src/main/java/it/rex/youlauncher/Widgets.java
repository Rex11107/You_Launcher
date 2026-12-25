package it.rex.youlauncher;

/** Catalogo dei widget integrati: nome e misure consentite (colonne x righe). */
final class Widgets {
    /** Categorie per la scelta dei widget: {titolo, tipi…}. */
    static final String[][] CATEGORIES = {
            {T.t("Moderni e trasparenti"), "clock_bare", "clock_stack", "clock_vertical", "date_poster",
                    "date_vertical", "weather_vertical", "battery_vertical", "event_vertical"},
            {T.t("Orologi"), "clock_dots", "clock_analog", "clock_pill", "clock_ring", "world_clock", "alarm"},
            {T.t("Data e tempo"), "smartspace", "glance", "agenda", "date_big", "date_dot", "calendar", "week", "year", "day", "countdown"},
            {T.t("Meteo e cielo"), "weather", "weather_week", "weather_hours", "sun", "moon"},
            {T.t("Batteria e sistema"), "battery_ring", "battery_pill", "storage", "torch"},
            {T.t("Musica e strumenti"), "media", "search", "compass", "steps", "counter"},
            {T.t("Foto e note"), "photo", "note"},
            {T.t("Benessere digitale"), "usage", "focus"}
    };

    /**
     * Come si presentano da scegliere: "a|b" = stessa informazione in forme diverse, una scheda sola con le varianti.
     * CATEGORIES resta com'è: serve alle forme salvate per categoria.
     */
    static final String[][] PICKER = {
            {T.t("Orologi"), "clock_dots|clock_analog|clock_pill|clock_ring|clock_bare|clock_stack|clock_vertical", "world_clock", "alarm"},
            {T.t("Data e tempo"), "smartspace", "glance", "date_big|date_dot|date_poster|date_vertical", "agenda|event_vertical", "calendar|week",
                    "year|day", "countdown"},
            {T.t("Meteo e cielo"), "weather|weather_vertical", "weather_week", "weather_hours", "sun", "moon"},
            {T.t("Batteria e sistema"), "battery_ring|battery_pill|battery_vertical", "storage", "torch"},
            {T.t("Musica e strumenti"), "media", "search", "compass", "steps", "counter"},
            {T.t("Foto e note"), "photo", "note"},
            {T.t("Benessere digitale"), "usage", "focus"}
    };

    /** Le varianti di un widget, o null se è uno solo. */
    static String[] family(String type) {
        for (String[] cat : PICKER) for (int i = 1; i < cat.length; i++) {
            String[] f = cat[i].split("\\|");
            if (f.length > 1 && java.util.Arrays.asList(f).contains(type)) return f;
        }
        return null;
    }

    /** Nome breve della variante, per i pulsanti in cima alla scheda. */
    static String variant(String type) {
        switch (type) {
            case "clock_dots": return T.t("Digitale");
            case "clock_analog": return T.t("Analogico");
            case "clock_pill": case "battery_pill": return T.t("Pillola");
            case "clock_ring": case "battery_ring": return T.t("Anello");
            case "clock_bare": return T.t("Trasparente");
            case "clock_stack": return T.t("Su due righe");
            case "clock_vertical": case "date_vertical": case "event_vertical": case "weather_vertical": case "battery_vertical": return T.t("Verticale");
            case "date_big": return T.t("Grande");
            case "date_dot": return T.t("Cerchio");
            case "date_poster": return T.t("Manifesto");
            case "agenda": return T.t("Elenco");
            case "calendar": return T.t("Mese");
            case "week": return T.t("Settimana");
            case "year": return T.t("Anno");
            case "day": return T.t("Giorno");
            case "weather": return T.t("Scheda");
            default: return name(type);
        }
    }

    /** Icona della categoria nel pannello dei widget. */
    static String[] categoryIcon(String cat) {
        if (cat.equals(T.t("Moderni e trasparenti"))) return SectionIcons.PALETTE;
        if (cat.equals(T.t("Orologi"))) return SectionIcons.TIMER;
        if (cat.equals(T.t("Data e tempo"))) return SectionIcons.CALENDAR;
        if (cat.equals(T.t("Meteo e cielo"))) return SectionIcons.DROP;
        if (cat.equals(T.t("Batteria e sistema"))) return SectionIcons.BATTERY;
        if (cat.equals(T.t("Musica e strumenti"))) return SectionIcons.MUSIC;
        if (cat.equals(T.t("Foto e note"))) return SectionIcons.CAMERA;
        if (cat.equals(T.t("Benessere digitale"))) return SectionIcons.LEAF;
        return SectionIcons.WIDGETS;
    }

    /** Stile con cui nasce un widget: 0 tonale, 1 contrasto, 2 accento, 3 trasparente. */
    static int defaultTone(String type) {
        switch (type) {
            case "alarm": return 2;
            case "clock_bare": case "date_vertical": case "weather_vertical":
            case "clock_vertical": case "battery_vertical": case "event_vertical": case "date_poster": return 3;
            default: return 0;
        }
    }

    /** Quanti widget si possono scegliere (quelli nelle categorie). */
    static int pickable() {
        int n = 0;
        for (String[] c : CATEGORIES) n += c.length - 1;
        return n;
    }

    static String name(String type) {
        switch (type) {
            case "clock_dots": return T.t("Orologio digitale");
            case "clock_analog": return T.t("Orologio analogico");
            case "clock_pill": return T.t("Orologio a pillola");
            case "date_big": return T.t("Data grande");
            case "date_dot": return T.t("Data (cerchio)");
            case "calendar": return T.t("Calendario del mese");
            case "weather": return T.t("Meteo");
            case "weather_week": return T.t("Meteo settimana");
            case "battery_ring": return T.t("Batteria (anello)");
            case "battery_pill": return T.t("Batteria (pillola)");
            case "battery_dots": return T.t("Batteria (segmenti)");
            case "alarm": return T.t("Sveglia");
            case "search": return T.t("Barra di ricerca");
            case "world_clock": return T.t("Fusi orari");
            case "countdown": return T.t("Conto alla rovescia");
            case "photo": return T.t("Foto");
            case "compass": return T.t("Bussola");
            case "steps": return T.t("Contapassi");
            case "year": return T.t("Anno in giorni");
            case "day": return T.t("Giornata");
            case "clock_ring": return T.t("Orologio ad anello");
            case "moon": return T.t("Fase lunare");
            case "sun": return T.t("Alba e tramonto");
            case "weather_hours": return T.t("Meteo delle prossime ore");
            case "counter": return T.t("Contatore");
            case "proverb": return T.t("Proverbio del giorno");
            case "dice": return T.t("Dado");
            case "week": return T.t("Settimana");
            case "storage": return T.t("Memoria");
            case "note": return T.t("Nota");
            case "torch": return T.t("Torcia");
            case "media": return T.t("Musica");
            case "usage": return T.t("Tempo di utilizzo");
            case "focus": return "Focus";
            case "glance": return T.t("Riepilogo");
            case "agenda": return T.t("Agenda");
            case "clock_bare": return T.t("Ora essenziale");
            case "clock_stack": return T.t("Ora impilata");
            case "date_vertical": return T.t("Data verticale");
            case "weather_vertical": return T.t("Meteo verticale");
            case "clock_vertical": return T.t("Ora verticale");
            case "battery_vertical": return T.t("Batteria verticale");
            case "event_vertical": return T.t("Prossimo evento verticale");
            case "date_poster": return T.t("Data manifesto");
            case "smartspace": return T.t("In breve");
            case "stack": return T.t("Pila di widget");
            case "app": return "App";
            case "folder": return T.t("Cartella");
            case "shortcut": return T.t("Scorciatoia");
            default: return "Widget";
        }
    }

    /** Parole con cui si trova un widget nella ricerca, oltre al nome e alla categoria (italiano e inglese). */
    static String keywords(String type) {
        switch (type) {
            case "clock_dots": case "clock_analog": case "clock_pill": case "clock_ring":
                return "ora orario tempo clock time hour watch lancette";
            case "world_clock": return "ora fuso orario città mondo world time zone clock";
            case "alarm": return "sveglia allarme mattina alarm wake";
            case "date_big": case "date_dot": return "data giorno oggi date day today";
            case "calendar": return "calendario mese eventi appuntamenti calendar month events agenda";
            case "week": return "settimana giorni calendario week days";
            case "year": return "anno giorni progresso year progress";
            case "day": return "giornata ore progresso day progress hours";
            case "countdown": return "conto alla rovescia evento vacanze compleanno countdown event days";
            case "weather": case "weather_week": case "weather_hours":
                return "meteo tempo pioggia sole temperatura previsioni weather rain forecast temperature";
            case "sun": return "alba tramonto sole luce sunrise sunset sun";
            case "moon": return "luna fase notte moon phase night";
            case "battery_ring": case "battery_pill": case "battery_dots":
                return "batteria carica energia battery charge power";
            case "storage": return "memoria spazio archiviazione storage space disk";
            case "torch": return "torcia luce flash torch flashlight light";
            case "media": return "musica brano canzone player audio podcast music song";
            case "search": return "cerca ricerca google search find";
            case "compass": return "bussola nord direzione compass north direction";
            case "steps": return "passi contapassi camminare salute fitness steps walk health";
            case "counter": return "contatore conta numero counter tally";
            case "dice": return "dado gioco caso dice random game";
            case "photo": return "foto immagine galleria ricordi photo picture gallery";
            case "note": return "nota appunti promemoria testo note memo text";
            case "proverb": return "proverbio frase citazione quote saying";
            case "usage": return "tempo di utilizzo schermo benessere screen time usage wellbeing";
            case "focus": return "concentrazione focus pausa distrazioni wellbeing";
            case "clock_bare": return "ora orologio grande trasparente minimal essenziale clock time big";
            case "clock_stack": return "ora orologio impilato grande ore minuti clock stacked big";
            case "clock_vertical": return "ora orologio verticale ruotato trasparente minimal clock time vertical";
            case "battery_vertical": return "batteria carica verticale ruotato trasparente battery charge vertical";
            case "event_vertical": return "evento prossimo appuntamento calendario agenda verticale ruotato event next calendar vertical";
            case "date_poster": return "data giorno mese grande manifesto poster numero date day big";
            case "date_vertical": return "data verticale giorno ruotato trasparente minimal date vertical";
            case "weather_vertical": return "meteo temperatura verticale ruotato trasparente weather vertical";
            case "agenda": return "agenda eventi appuntamenti calendario impegni oggi domani events schedule";
            case "glance": case "smartspace": return "riepilogo at a glance data meteo eventi summary pixel";
            default: return "";
        }
    }

    /**
     * Misure consentite: le versioni orizzontale e verticale di un widget restano speculari (2×1 e 1×2),
     * così hanno la stessa area; con 3 colonne nessuna misura supera la larghezza.
     */
    static int[][] sizes(String type) {
        int[][] base = baseSizes(type);
        java.util.List<int[]> out = new java.util.ArrayList<>();
        for (int[] s : base) {
            int[] z = {Math.min(s[0], TileGrid.COLS), s[1]};
            boolean dup = false;
            for (int[] o : out) if (o[0] == z[0] && o[1] == z[1]) dup = true;
            // misure più alte della home: non proponibili
            if (TileGrid.ROWS_NOW > 0 && z[1] > TileGrid.ROWS_NOW) continue;
            if (!dup) out.add(z);
        }
        // chi ha la misura 2×2 si trova già pronto anche 3×3, 4×4 e 5×5
        if (free(type) && has(base, 2, 2)) {
            for (int n = 3; n <= Math.min(5, TileGrid.COLS); n++) {
                if ((TileGrid.ROWS_NOW <= 0 || n <= TileGrid.ROWS_NOW) && !has(out.toArray(new int[0][]), n, n)) out.add(new int[]{n, n});
            }
        }
        if (out.isEmpty()) out.add(new int[]{Math.min(base[0][0], TileGrid.COLS), base[0][1]});
        return out.toArray(new int[0][]);
    }

    private static boolean has(int[][] l, int w, int h) {
        for (int[] z : l) if (z[0] == w && z[1] == h) return true;
        return false;
    }

    /** I widget si ridimensionano a piacere; app, cartelle e scorciatoie hanno misure fisse. */
    static boolean free(String type) {
        return !"app".equals(type) && !"folder".equals(type) && !"shortcut".equals(type);
    }

    /** Nome fisso della categoria di un widget (per la forma scelta per categoria). */
    static String category(String type) {
        for (int i = 0; i < CATEGORIES.length; i++) {
            for (int k = 1; k < CATEGORIES[i].length; k++) if (CATEGORIES[i][k].equals(type)) return CAT_KEYS[i];
        }
        return "";
    }

    static final String[] CAT_KEYS = {"modern", "clock", "date", "weather", "system", "tools", "notes", "wellbeing"};

    /** Misure per cui ogni widget è impaginato; F = larghezza piena. */
    static int[][] baseSizes(String type) {
        final int F = TileGrid.COLS;
        switch (type) {
            case "clock_dots": return new int[][]{{F, 1}, {2, 1}, {F, 2}};
            case "clock_analog": return new int[][]{{2, 2}, {1, 1}};
            case "clock_pill": return new int[][]{{1, 2}, {2, 1}};
            case "date_big": return new int[][]{{2, 2}};
            case "date_dot": return new int[][]{{1, 1}};
            case "calendar": return new int[][]{{F, 2}, {2, 2}, {F, 3}};
            case "weather": return new int[][]{{2, 2}, {2, 1}, {1, 1}};
            case "weather_week": return new int[][]{{F, 2}};
            case "battery_ring": return new int[][]{{2, 2}, {1, 1}};
            case "battery_pill": return new int[][]{{2, 1}, {F, 1}};
            case "battery_dots": return new int[][]{{2, 2}};
            case "alarm": return new int[][]{{1, 1}, {2, 1}};
            case "search": return new int[][]{{F, 1}};
            case "world_clock": return new int[][]{{F, 1}, {2, 1}, {2, 2}, {F, 2}, {1, 1}};
            case "countdown": return new int[][]{{2, 2}, {2, 1}, {1, 1}};
            case "photo": return new int[][]{{2, 2}, {1, 1}, {2, 1}, {3, 3}, {F, 2}, {F, 3}};
            case "compass": return new int[][]{{2, 2}, {1, 1}};
            case "steps": return new int[][]{{2, 2}, {2, 1}, {1, 1}};
            case "year": return new int[][]{{F, 2}, {2, 2}, {F, 3}};
            case "day": return new int[][]{{F, 1}, {2, 1}};
            case "clock_ring": return new int[][]{{2, 2}, {1, 1}};
            case "moon": return new int[][]{{2, 2}, {1, 1}};
            case "sun": return new int[][]{{2, 2}, {2, 1}, {F, 1}};
            case "weather_hours": return new int[][]{{F, 2}, {F, 1}, {2, 2}};
            case "counter": return new int[][]{{2, 1}, {1, 1}};
            case "proverb": return new int[][]{{F, 2}, {2, 2}};
            case "dice": return new int[][]{{1, 1}, {2, 2}};
            case "week": return new int[][]{{F, 1}};
            case "storage": return new int[][]{{2, 2}, {2, 1}};
            case "note": return new int[][]{{2, 2}, {2, 1}, {F, 2}};
            case "torch": return new int[][]{{1, 1}};
            case "media": return new int[][]{{F, 1}, {2, 2}, {F, 2}};
            case "usage": return new int[][]{{2, 2}, {F, 2}, {2, 1}, {F, 1}};
            case "focus": return new int[][]{{1, 1}, {2, 1}};
            case "glance": return new int[][]{{F, 1}, {F, 2}, {2, 2}};
            case "agenda": return new int[][]{{F, 2}, {2, 2}, {F, 3}, {2, 3}};
            case "clock_bare": return new int[][]{{F, 1}, {2, 1}, {F, 2}, {2, 2}};
            case "clock_stack": return new int[][]{{2, 2}, {1, 2}, {2, 3}};
            case "date_vertical": return new int[][]{{1, 3}, {1, 2}, {1, 4}, {1, 5}, {1, 6}};
            case "weather_vertical": return new int[][]{{1, 2}, {1, 3}, {1, 4}};
            case "clock_vertical": return new int[][]{{1, 2}, {1, 3}, {1, 4}};
            case "battery_vertical": return new int[][]{{1, 2}, {1, 3}, {1, 4}};
            case "event_vertical": return new int[][]{{1, 4}, {1, 3}, {1, 5}, {1, 6}};
            case "date_poster": return new int[][]{{2, 2}, {2, 3}};
            case "smartspace": return new int[][]{{F, 1}, {F, 2}};
            case "app": return new int[][]{{1, 1}, {2, 2}};
            case "folder": return new int[][]{{1, 1}, {2, 2}, {F, 1}, {F, 2}, {F, 4}}; // le larghe: app tutte toccabili
            case "shortcut": return new int[][]{{1, 1}};
            default: return new int[][]{{1, 1}, {2, 1}, {2, 2}, {F, 1}, {F, 2}, {F, 3}, {F, 4}};
        }
    }

    private Widgets() {}
}
