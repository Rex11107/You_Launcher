package it.rex.youlauncher;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Riconosce la scadenza scritta in fondo a un'attività, in italiano o in inglese: "Chiamare Anna domani alle 18",
 * "Bollette entro venerdì", "Pizza tra 20 minuti". Se non è chiaro che sia una data, il testo resta com'è.
 */
final class TaskDate {
    final String text;
    /** Quando, in millisecondi; 0 = nessuna scadenza. */
    final long when;

    private TaskDate(String text, long when) {
        this.text = text;
        this.when = when;
    }

    // i giorni in italiano solo in minuscolo: "Compleanno di Domenica" è un nome
    private static final String[][] WEEK = {{"domenica", "sunday"}, {"luned[iì]", "monday"}, {"marted[iì]", "tuesday"}, {"mercoled[iì]", "wednesday"},
            {"gioved[iì]", "thursday"}, {"venerd[iì]", "friday"}, {"sabato", "saturday"}};
    private static final String DAY = "(?:(?i:oggi|stamattina|stamani|stasera|domani|dopodomani|today|tonight|tomorrow)|" + week() + "|\\d{1,2}/\\d{1,2})(?:\\s+(?i:mattina|pomeriggio|sera|morning|afternoon|evening))?";
    private static final String TIME = "(?i:(?:alle|all['’]|ore|at)\\s*(?:\\d{1,2})(?:[:.]\\d{2})?\\s*(?:am|pm)?|\\d{1,2}[:.]\\d{2}\\s*(?:am|pm)?)";
    private static final Pattern FULL = Pattern.compile("^(.+?)[,\\s]+(?:(?i:entro|per|by|on)\\s+)?(?:(" + DAY + ")(?:[,\\s]+(" + TIME + "))?|(" + TIME + ")(?:[,\\s]+(" + DAY + "))?)[.!]?$");
    private static final Pattern IN = Pattern.compile("^(.+?)[,\\s]+(?i:(?:tra|fra|in)\\s+(\\d{1,3}|un|una|uno|a|an)['’\\s]\\s*(minut[oi]|min|ora|ore|giorn[oi]|minutes?|hours?|days?))[.!]?$");

    private static String week() {
        StringBuilder b = new StringBuilder();
        for (String[] d : WEEK) b.append(b.length() == 0 ? "" : "|").append(d[0]).append("|[").append(Character.toUpperCase(d[1].charAt(0))).append(d[1].charAt(0)).append(']').append(d[1].substring(1));
        return b.toString();
    }

    static TaskDate read(String raw, long now) {
        String x = raw.trim();
        Matcher m = IN.matcher(x);
        if (m.matches()) {
            String n = m.group(2), u = m.group(3).toLowerCase(Locale.ROOT);
            long k = Character.isDigit(n.charAt(0)) ? Integer.parseInt(n) : 1;
            long ms = u.startsWith("m") ? 60000L : u.startsWith("g") || u.startsWith("d") ? 86400000L : 3600000L;
            if (k > 0) return new TaskDate(m.group(1).trim(), now + k * ms);
        }
        m = FULL.matcher(x);
        if (!m.matches()) return new TaskDate(x, 0);
        String text = m.group(1).trim(), day = m.group(2) != null ? m.group(2) : m.group(5), time = m.group(3) != null ? m.group(3) : m.group(4);
        if (text.isEmpty() || text.matches("(?i).*\\s(?:di|del|della|dalle|dal|of|from)$")) return new TaskDate(x, 0);
        long at = resolve(day == null ? "" : day.toLowerCase(Locale.ROOT), time == null ? "" : time.toLowerCase(Locale.ROOT), now);
        return at == 0 ? new TaskDate(x, 0) : new TaskDate(text, at);
    }

    private static long resolve(String day, String time, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        boolean today = day.matches("(?:oggi|stamattina|stamani|stasera|today|tonight).*"), evening = day.matches("(?:stasera|tonight).*|.*(?:sera|evening)$"),
                afternoon = day.matches(".*(?:pomeriggio|afternoon)$");
        if (day.startsWith("domani") || day.startsWith("tomorrow")) c.add(Calendar.DATE, 1);
        else if (day.startsWith("dopodomani")) c.add(Calendar.DATE, 2);
        else if (!day.isEmpty() && Character.isDigit(day.charAt(0))) {
            String[] p = day.split("\\s")[0].split("/");
            int d = Integer.parseInt(p[0]), mo = Integer.parseInt(p[1]);
            if (T.en && Locale.getDefault().getCountry().equals("US")) {
                int k = d;
                d = mo;
                mo = k;
            }
            if (mo < 1 || mo > 12 || d < 1 || d > 31) return 0;
            c.set(Calendar.DATE, 1);
            c.set(Calendar.MONTH, mo - 1);
            if (d > c.getActualMaximum(Calendar.DATE)) return 0;
            c.set(Calendar.DATE, d);
            Calendar t = Calendar.getInstance();
            t.setTimeInMillis(now);
            if (c.get(Calendar.DAY_OF_YEAR) < t.get(Calendar.DAY_OF_YEAR)) c.add(Calendar.YEAR, 1); // già passato: il prossimo anno
        } else if (!day.isEmpty() && !today) {
            for (int i = 0; i < 7; i++) {
                if (!day.matches("(?:" + WEEK[i][0] + "|" + WEEK[i][1] + ").*")) continue;
                int ahead = (i + 1 - c.get(Calendar.DAY_OF_WEEK) + 7) % 7;
                c.add(Calendar.DATE, ahead == 0 ? 7 : ahead);
                break;
            }
        }
        int h = evening ? 20 : afternoon ? 15 : 9, min = 0;
        if (!time.isEmpty()) {
            Matcher m = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?$").matcher(time);
            if (!m.find()) return 0;
            h = Integer.parseInt(m.group(1));
            min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (h > 23 || min > 59) return 0;
            if (m.group(3) != null) h = h % 12 + ("pm".equals(m.group(3)) ? 12 : 0);
            else if ((evening || afternoon) && h < 12) h += 12;
        } else if (day.isEmpty()) return 0;
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, min);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) {
            if (day.isEmpty()) c.add(Calendar.DATE, 1); // solo l'ora, già passata: domani
            else if (!time.isEmpty() && h < 12 && c.getTimeInMillis() + 12 * 3600000L > now) c.add(Calendar.HOUR_OF_DAY, 12); // "oggi alle 6" detto di pomeriggio
            else if (time.isEmpty()) return now + 3600000L; // "oggi" e basta
            else return 0;
        }
        return c.getTimeInMillis();
    }
}
