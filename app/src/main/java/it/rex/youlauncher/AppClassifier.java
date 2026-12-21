package it.rex.youlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Decide in quale sezione va un'app, con regole in ordine di affidabilità. Ogni risposta ha il suo motivo,
 * così il launcher può spiegarlo ("Perché è qui?").
 *
 * 1. scelta dell'utente (l'app era stata spostata a mano: vince sempre, anche dopo una reinstallazione);
 * 2. profilo di lavoro;
 * 3. app conosciute (tabella di pacchetti);
 * 4. ruolo nel sistema: browser, telefono, SMS, email, fotocamera, galleria, musica, mappe, calendario…;
 * 5. parole del nome e del pacchetto, con punteggi (parole intere, non pezzi di parola);
 * 6. categoria dichiarata dallo sviluppatore (Play Store) e segnale "è un gioco".
 *
 * Categorie: com, web, media, fun, games, edu, fin, tools, misc, work.
 */
final class AppClassifier {
    static final class Result {
        final String cat;
        final String why;

        Result(String cat, String why) {
            this.cat = cat;
            this.why = why;
        }
    }

    // =====================================================================
    // 3. app conosciute
    // =====================================================================

    private static final Map<String, String> KNOWN = new HashMap<>();

    private static void known(String cat, String... pkgs) {
        for (String p : pkgs) KNOWN.put(p, cat);
    }

    static {
        known("com", "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.plus", "org.thunderdog.challegram",
                "org.thoughtcrime.securesms", "com.facebook.orca", "com.google.android.gm", "com.google.android.apps.messaging",
                "com.google.android.dialer", "com.google.android.contacts", "com.samsung.android.messaging",
                "com.samsung.android.dialer", "com.android.contacts", "com.android.dialer", "com.android.mms",
                "com.microsoft.teams", "us.zoom.videomeetings", "com.skype.raider", "com.google.android.apps.tachyon",
                "com.google.android.apps.meetings", "com.viber.voip", "ch.threema.app", "im.vector.app",
                "com.microsoft.office.outlook", "com.fsck.k9", "net.thunderbird.android", "eu.faircode.email",
                "ch.protonmail.android", "com.yahoo.mobile.client.android.mail", "com.discord", "com.slack",
                "com.google.android.apps.dynamite", "com.snapchat.android", "com.instagram.barcelona.direct");
        known("web", "com.android.chrome", "org.mozilla.firefox", "org.mozilla.focus", "com.brave.browser",
                "com.opera.browser", "com.opera.gx", "com.duckduckgo.mobile.android", "com.vivaldi.browser",
                "com.microsoft.emmx", "com.sec.android.app.sbrowser", "app.vanadium.browser", "org.mozilla.fennec_fdroid",
                "com.google.android.googlequicksearchbox", "com.google.android.apps.maps", "com.waze", "net.osmand",
                "app.organicmaps", "com.moovitapp.android", "com.ubercab", "com.trenitalia.mobile", "it.italotreno.app",
                "com.flixbus.app", "com.booking", "com.airbnb.android", "com.ryanair.cheapflights", "com.skyscanner.android.main",
                "net.skyscanner.android.main", "com.amazon.mshop.android.shopping", "com.ebay.mobile", "fr.vinted",
                "it.subito", "com.alibaba.aliexpresshd", "com.einnovation.temu", "com.zzkko", "com.google.android.apps.translate",
                "com.deepl.mobiletranslator", "com.openai.chatgpt", "com.anthropic.claude", "com.google.android.apps.bard",
                "com.github.android", "com.google.android.apps.magazines", "flipboard.app", "com.reddit.frontpage",
                "com.glovoapp", "com.deliveroo.orderapp", "com.justeat.app.it", "com.ubercab.eats", "it.mytrip.android");
        known("media", "com.google.android.GoogleCamera", "com.android.camera", "com.android.camera2",
                "com.sec.android.app.camera", "com.google.android.apps.photos", "com.sec.android.gallery3d",
                "com.android.gallery3d", "deckers.thibault.aves", "app.immich", "com.niksoftware.snapseed",
                "com.adobe.lrmobile", "com.picsart.studio", "com.spotify.music", "com.google.android.apps.youtube.music",
                "com.amazon.mp3", "com.apple.android.music", "deezer.android.app", "com.aspiro.tidal", "com.soundcloud.android",
                "com.shazam.android", "com.google.android.apps.podcasts", "au.com.shiftyjelly.pocketcasts",
                "com.google.android.apps.recorder", "com.sec.android.app.voicenote", "org.videolan.vlc",
                "com.canva.editor", "com.capcut.capcut", "com.lemon.lvoverseas");
        known("fun", "com.google.android.youtube", "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient",
                "com.disney.disneyplus", "tv.twitch.android.app", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
                "com.instagram.android", "com.facebook.katana", "com.twitter.android", "com.pinterest", "com.tumblr",
                "xyz.blueskyweb.app", "org.joinmastodon.android", "com.instagram.barcelona", "com.crunchyroll.crunchyroid",
                "com.dazn", "it.mediaset.mediasetplay", "it.rainet.raiplay", "com.plexapp.android", "org.jellyfin.mobile",
                "com.libretube", "org.schabi.newpipe", "com.hbo.hbonow", "com.wbd.stream", "it.sky.anywhere", "it.sky.go",
                "com.nowtv.it", "com.paramountplus.android", "com.audible.application", "com.google.android.videos",
                "com.webtoons.android", "com.wattpad", "com.goodreads");
        known("edu", "com.duolingo", "com.google.android.apps.classroom", "com.babbel.mobile.android.en",
                "com.ankiweb.ankidroid", "org.khanacademy.android", "org.coursera.android", "com.udemy.android",
                "com.microblink.photomath", "com.wolfram.android.alpha", "it.spaggiari.classevivastudents",
                "it.argosoft.didup.famiglia", "com.moodle.moodlemobile", "com.quizlet.quizletandroid", "com.busuu.android.enc",
                "org.wikipedia", "com.memrise.android.memrisecompanion", "com.google.android.apps.books");
        known("fin", "com.paypal.android.p2pmobile", "posteitaliane.posteapp.appbpol", "posteitaliane.posteapp.apppostepay",
                "posteitaliane.posteapp.appposteid", "com.revolut.revolut", "it.satispay.app", 
                "com.latuabancaperandroid", "eu.unicredit.unicreditbanking", "it.bnl.apps.banking",
                "com.fineco.it", "it.mediolanum.mobile", "de.number26.android", "it.hype.app", "it.bper.smartmobile",
                "com.credem.mobilebanking", "com.binance.dev", "com.coinbase.android", "it.nexi.yap", "com.americanexpress.android.acctsvcs.it",
                "it.isybank.app", "it.widiba.app", "it.webank.mobile", "com.klarna.android", "it.scalapay.app",
                "com.transferwise.android", "de.traderepublic.app", "it.directa.directa", "com.degiro.android", "com.etoro.openbook",
                "com.google.android.apps.walletnfcrel", "com.samsung.android.spay", "it.bancomat.pay", "it.mooney.app",
                "it.poste.postepay", "it.agenziaentrate.mobile", "it.pagopa.io.app", "it.ipzs.cieid");
        known("tools", "com.android.settings", "com.google.android.calculator", "com.sec.android.app.popupcalculator",
                "com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.google.android.apps.nbu.files",
                "com.google.android.documentsui", "com.sec.android.app.myfiles", "com.google.android.calendar",
                "com.samsung.android.calendar", "com.google.android.keep", "com.samsung.android.app.notes",
                "com.google.android.apps.docs", "com.google.android.apps.docs.editors.docs",
                "com.google.android.apps.docs.editors.sheets", "com.google.android.apps.docs.editors.slides",
                "com.microsoft.office.officehubrow", "com.microsoft.office.word", "com.microsoft.office.excel",
                "com.microsoft.todos", "com.todoist", "notion.id", "md.obsidian", "com.google.android.apps.authenticator2",
                "com.azure.authenticator", "com.x8bit.bitwarden", "com.onepassword.android", "com.nextcloud.client",
                "com.android.vending", "org.fdroid.fdroid", "com.looker.droidify", "com.aurora.store", "com.termux",
                "com.google.android.apps.fitness", "com.samsung.android.app.health", "com.strava", "com.fitbit.FitbitMobile",
                "com.google.android.apps.wellbeing", "com.google.android.apps.youtube.kids", "com.google.android.apps.healthdata",
                "com.google.android.apps.chromecast.app", "com.google.android.apps.pixel.support",
                "com.samsung.android.app.smartcapture", "com.google.ar.lens", "com.adobe.reader", "com.google.android.apps.scanner",
                "com.dropbox.android", "com.microsoft.skydrive");
        known("fin", "com.google.android.apps.nbu.paisa.user");
        known("web", "com.lynxspa.prontotreno");
    }

    // =====================================================================
    // 4. ruolo nel sistema (pacchetti che rispondono a certe azioni)
    // =====================================================================

    private static volatile Map<String, String[]> roles = new HashMap<>();

    /** Legge una volta i ruoli delle app installate (pochi millisecondi). Da chiamare quando cambia l'elenco delle app. */
    static void refreshRoles(Context c) {
        Map<String, String[]> m = new HashMap<>();
        PackageManager pm = c.getPackageManager();
        role(pm, m, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE), "web", "browser");
        role(pm, m, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:123")), "com", "app del telefono");
        role(pm, m, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:123")), "com", "app per gli SMS");
        role(pm, m, new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:a@b.c")), "com", "app per le email");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS), "com", "rubrica");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING), "com", "app per i messaggi");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL), "com", "app per le email");
        role(pm, m, new Intent(MediaStore.ACTION_IMAGE_CAPTURE), "media", "fotocamera");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY), "media", "galleria");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC), "media", "lettore musicale");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS), "web", "app di mappe");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER), "web", "browser");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), "tools", "calendario");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR), "tools", "calcolatrice");
        role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MARKET), "tools", "negozio di app");
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FILES), "tools", "gestore dei file");
            role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_WEATHER), "tools", "app del meteo");
            role(pm, m, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FITNESS), "tools", "app per lo sport");
        }
        role(pm, m, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), "tools", "launcher");
        roles = m;
    }

    private static void role(PackageManager pm, Map<String, String[]> m, Intent i, String cat, String why) {
        try {
            for (ResolveInfo r : pm.queryIntentActivities(i, PackageManager.MATCH_ALL)) {
                String p = r.activityInfo.packageName;
                if (!m.containsKey(p)) m.put(p, new String[]{cat, why});
            }
        } catch (Exception ignored) {
        }
    }

    // =====================================================================
    // 5. parole, con punteggio (parole intere di nome e pacchetto)
    // =====================================================================

    private static final Map<String, String> WORD = new HashMap<>();
    private static final Map<String, Integer> WEIGHT = new HashMap<>();

    private static void words(String cat, int weight, String... ws) {
        for (String w : ws) {
            WORD.put(w, cat);
            WEIGHT.put(w, weight);
        }
    }

    static {
        // 3 = parola che da sola basta, 2 = indizio forte, 1 = indizio debole
        words("fin", 3, "bank", "banca", "banco", "banking", "paypal", "bancoposta", "postepay", "wallet", "crypto",
                "bitcoin", "trading", "trade", "broker", "invest", "investimenti", "finance", "finanza", "carte", "cards",
                "pay", "payments", "pagamenti", "money", "soldi", "assicurazioni", "insurance", "mutuo", "credito", "credit");
        words("com", 3, "messenger", "messages", "messaggi", "sms", "mms", "mail", "email", "posta", "chat",
                "dialer", "phone", "telefono", "contacts", "contatti", "rubrica", "meet", "call", "chiamate", "voip");
        words("edu", 3, "school", "scuola", "classroom", "learn", "learning", "impara", "study", "studio", "quiz",
                "university", "universita", "dizionario", "dictionary", "lingue", "language", "corso", "course",
                "patente", "registro", "flashcards", "math", "matematica");
        words("games", 3, "game", "games", "gioco", "giochi", "puzzle", "solitaire", "solitario", "chess", "scacchi",
                "sudoku", "arcade", "racing", "rpg", "casino", "poker", "craft", "clash", "legends", "battle");
        words("web", 3, "browser", "maps", "mappe", "navigator", "travel", "viaggi", "treni", "train", "trains",
                "bus", "flights", "voli", "hotel", "booking", "taxi", "translate", "traduttore", "vpn", "shop",
                "shopping", "store", "news", "notizie", "giornale", "meteo", "weather", "delivery", "food");
        words("fun", 3, "video", "tv", "movies", "film", "cinema", "stream", "streaming", "anime", "manga",
                "comics", "fumetti", "social", "dating", "reels", "series", "serie");
        words("media", 3, "camera", "fotocamera", "gallery", "galleria", "photo", "photos", "foto", "music",
                "musica", "player", "radio", "podcast", "podcasts", "recorder", "registratore", "editor", "audio",
                "sound", "songs", "lyrics", "wallpapers", "sfondi");
        words("tools", 3, "settings", "impostazioni", "calculator", "calcolatrice", "clock", "orologio", "alarm",
                "sveglia", "files", "file", "notes", "note", "calendar", "calendario", "scanner", "torch", "torcia",
                "flashlight", "compass", "bussola", "backup", "launcher", "authenticator", "password", "passwords",
                "vault", "cleaner", "battery", "batteria", "keyboard", "tastiera", "office", "docs", "documenti",
                "pdf", "drive", "cloud", "todo", "tasks", "fitness", "health", "salute", "sport", "workout",
                "steps", "remote", "telecomando", "smart", "home");
        // indizi deboli: parole generiche che spostano solo se non c'è altro
        words("tools", 1, "manager", "tool", "tools", "utility", "utilities", "pro", "lite");
        words("fun", 1, "fun", "live", "show");
        words("media", 1, "studio", "edit");
    }

    /** Parole del nome e del pacchetto: minuscole, senza accenti, separate da punti, trattini e spazi. */
    private static String[] tokens(HomeActivity.AppEntry a) {
        String s = (a.label + " " + a.component.getPackageName()).toLowerCase(Locale.ROOT);
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return s.split("[^a-z0-9]+");
    }

    // =====================================================================
    // classificazione
    // =====================================================================

    /** Categoria per un'app nuova (le scelte dell'utente le guarda Sections prima di chiamare qui). */
    static Result classify(HomeActivity.AppEntry a) {
        if (Sections.isWork(a)) return new Result("work", T.t("È un'app del profilo di lavoro"));
        String pkg = a.component.getPackageName();
        String k = KNOWN.get(pkg);
        if (k != null) return new Result(k, T.t("È un'app conosciuta"));
        if (a.game) return new Result("games", T.t("Android la segna come gioco"));

        // parole con punteggio: una parola da 3 punti vince sui ruoli generici (es. un'app di banca che apre link)
        Map<String, Integer> score = new HashMap<>();
        String bestWord = null;
        for (String t : tokens(a)) {
            if (t.length() < 2) continue;
            String c = WORD.get(t);
            if (c == null) continue;
            int w = WEIGHT.get(t);
            int s = (score.containsKey(c) ? score.get(c) : 0) + w;
            score.put(c, s);
            if (w >= 3 && bestWord == null) bestWord = t;
        }
        String best = null;
        int bs = 0;
        for (Map.Entry<String, Integer> e : score.entrySet()) {
            if (e.getValue() > bs) {
                bs = e.getValue();
                best = e.getKey();
            }
        }
        String[] r = roles.get(pkg);
        if (best != null && bs >= 3 && (r == null || bs >= 5)) {
            return new Result(best, T.t("Il nome contiene") + " \"" + bestWord + "\"");
        }
        if (r != null) return new Result(r[0], T.t("Il sistema la usa come") + " " + T.t(r[1]));
        if (best != null && bs >= 3) return new Result(best, T.t("Il nome contiene") + " \"" + bestWord + "\"");

        // categoria dichiarata dallo sviluppatore
        String why = T.t("Categoria indicata dallo sviluppatore");
        switch (a.cat) {
            case ApplicationInfo.CATEGORY_GAME: return new Result("games", why);
            case ApplicationInfo.CATEGORY_AUDIO:
            case ApplicationInfo.CATEGORY_IMAGE: return new Result("media", why);
            case ApplicationInfo.CATEGORY_VIDEO:
            case ApplicationInfo.CATEGORY_SOCIAL: return new Result("fun", why);
            case ApplicationInfo.CATEGORY_NEWS:
            case ApplicationInfo.CATEGORY_MAPS: return new Result("web", why);
            case ApplicationInfo.CATEGORY_PRODUCTIVITY:
            case ApplicationInfo.CATEGORY_ACCESSIBILITY: return new Result("tools", why);
            default: break;
        }
        if (best != null) return new Result(best, T.t("Indizio debole nel nome:") + " \"" + firstWord(a, best) + "\"");
        return new Result("misc", T.t("Nessun indizio: finisce in Varie"));
    }

    private static String firstWord(HomeActivity.AppEntry a, String cat) {
        for (String t : tokens(a)) if (cat.equals(WORD.get(t))) return t;
        return "";
    }

    private AppClassifier() {}
}
