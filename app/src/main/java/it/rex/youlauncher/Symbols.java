package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;

import java.util.IdentityHashMap;

/**
 * Icone Material Symbols (Google, licenza Apache 2.0), dal carattere ridotto in assets/fonts/MaterialSymbols.ttf.
 * Ogni vecchio disegno a puntini (gli array di Draw, SectionIcons e degli altri) ha qui il suo simbolo:
 * chi chiama continua a passare l'array, e al suo posto si disegna il simbolo.
 */
final class Symbols {
    private static final IdentityHashMap<String[], Integer> MAP = new IdentityHashMap<>();
    static Typeface outlined, filled;

    static final int PARTLY_CLOUDY_NIGHT = 0xf174;
    static final int CLEAR_NIGHT = 0xf159;
    static final int BATTERY_CHARGING_FULL = 0xe1a3;
    static final int ARROW_FORWARD = 0xe5c8;
    static final int CHECK = 0xe668;
    static final int DELETE = 0xe92e;
    static final int EDIT = 0xf097;
    static final int REFRESH = 0xe5d5;
    static final int KEYBOARD_ARROW_DOWN = 0xe313;
    static final int CHEVRON_RIGHT = 0xe5cc;
    static final int MIC = 0xe31d;
    static final int AUTO_AWESOME = 0xe65f;
    static final int ALARM = 0xe855;
    static final int MUSIC_NOTE = 0xe405;
    static final int SKIP_NEXT = 0xe044;
    static final int SKIP_PREVIOUS = 0xe045;
    static final int PLAY_ARROW = 0xe037;
    static final int PAUSE = 0xe034;
    static final int PUBLIC = 0xe80b;
    static final int DIRECTIONS_WALK = 0xe536;
    static final int EXPLORE = 0xe87a;
    static final int WATER_DROP = 0xe798;
    static final int AIR = 0xefd8;
    static final int THERMOSTAT = 0xf076;
    static final int TODAY = 0xe8df;
    static final int EVENT = 0xe878;
    static final int CHECKLIST = 0xe6b1;
    static final int NOTE_ADD = 0xe89c;
    static final int SMS = 0xe625;
    static final int CALL = 0xf0d4;
    static final int PERSON = 0xf0d3;

    private static void put(String[] pattern, int codepoint) {
        if (!MAP.containsKey(pattern)) MAP.put(pattern, codepoint);
    }

    static {
        put(Draw.SUN, 0xe81a); // sunny
        put(Draw.PARTLY, 0xf172); // partly_cloudy_day
        put(Draw.CLOUD, 0xf15c); // cloud
        put(Draw.RAIN, 0xf176); // rainy
        put(Draw.SNOW, 0xe2cd); // weather_snowy
        put(Draw.FOG, 0xe818); // foggy
        put(Draw.STORM, 0xebdb); // thunderstorm
        put(Draw.BELL, 0xe7f5); // notifications
        put(Draw.BOLT, 0xea0b); // bolt
        put(Draw.SEARCH, 0xef7a); // search
        put(Draw.STEPS, 0xf87d); // footprint
        put(Draw.PHOTO, 0xe3f4); // image
        put(Draw.PLUS, 0xe145); // add
        put(WidgetTile.BULB, 0xf00b); // flashlight_on
        put(WidgetTile.NOTE, 0xf1fc); // sticky_note_2
        put(WidgetTile.HOURGLASS, 0xea5b); // hourglass_top
        put(WidgetTile.TARGET, 0xe719); // target
        put(LeftPanel.SEND, 0xe163); // send
        put(SettingsScreen.CLOCK, 0xefd6); // schedule
        put(SettingsScreen.BACK, 0xe5c4); // arrow_back
        put(SectionIcons.CHAT, 0xe0c9); // chat
        put(SectionIcons.GLOBE, 0xea07); // language
        put(SectionIcons.TV, 0xe63b); // tv
        put(SectionIcons.PAD, 0xea28); // sports_esports
        put(SectionIcons.CAP, 0xe80c); // school
        put(SectionIcons.MONEY, 0xea15); // euro
        put(SectionIcons.GEAR, 0xe8b8); // settings
        put(SectionIcons.SHAPES, 0xe72c); // category
        put(SectionIcons.VOLUME, 0xe050); // volume_up
        put(SectionIcons.MUSIC, 0xe405); // music_note
        put(SectionIcons.HEART, 0xe87e); // favorite
        put(SectionIcons.STAR, 0xf09a); // star
        put(SectionIcons.BAG, 0xf1cc); // shopping_bag
        put(SectionIcons.BOOK, 0xea19); // menu_book
        put(SectionIcons.WORK, 0xe943); // work
        put(SectionIcons.HEALTH, 0xf109); // medical_services
        put(SectionIcons.HOME, 0xe9b2); // home
        put(SectionIcons.CAR, 0xeff7); // directions_car
        put(SectionIcons.CODE, 0xe86f); // code
        put(SectionIcons.GRID, 0xe5c3); // apps
        put(SectionIcons.MORE, 0xe5d3); // more_horiz
        put(SectionIcons.SLIDERS, 0xe429); // tune
        put(SectionIcons.PHONE, 0xe7ba); // smartphone
        put(SectionIcons.CHIP, 0xe322); // memory
        put(SectionIcons.WIFI, 0xe63e); // wifi
        put(SectionIcons.CAMERA, 0xe412); // photo_camera
        put(SectionIcons.PIN, 0xf1db); // location_on
        put(SectionIcons.CALENDAR, 0xebcc); // calendar_month
        put(SectionIcons.MAIL, 0xe159); // mail
        put(SectionIcons.SWIPE_UP, 0xeb2e); // swipe_up
        put(SectionIcons.SWIPE_DOWN, 0xeb53); // swipe_down
        put(SectionIcons.DOUBLE_TAP, 0xf38b); // touch_double
        put(SectionIcons.TWO_DOWN, 0xead0); // keyboard_double_arrow_down
        put(SectionIcons.TWO_UP, 0xeacf); // keyboard_double_arrow_up
        put(SectionIcons.PINCH, 0xeb38); // pinch
        put(SectionIcons.BLOCK, 0xf08c); // block
        put(SectionIcons.PAUSE, 0xe1a2); // pause_circle
        put(SectionIcons.WAVE, 0xe71c); // animation
        put(SectionIcons.WIDGETS, 0xe1bd); // widgets
        put(SectionIcons.DOCK, 0xf7e6); // dock_to_bottom
        put(SectionIcons.PANEL, 0xf716); // left_panel_open
        put(SectionIcons.PAGE_ADD, 0xe146); // add_box
        put(SectionIcons.ARROW_UP, 0xe5d8); // arrow_upward
        put(SectionIcons.ARROW_DOWN, 0xe5db); // arrow_downward
        put(SectionIcons.DROP, 0xe798); // water_drop
        put(SectionIcons.FONT, 0xe262); // text_fields
        put(SectionIcons.RESIZE, 0xf1ce); // open_in_full
        put(SectionIcons.PAGES, 0xe8eb); // view_carousel
        put(SectionIcons.STATUS, 0xf732); // top_panel_open
        put(SectionIcons.EYE_OFF, 0xe8f5); // visibility_off
        put(SectionIcons.ROWS, 0xf101); // table_rows
        put(SectionIcons.INFO, 0xe88e); // info
        put(SectionIcons.BADGE, 0xe994); // circle_notifications
        put(SectionIcons.TIMER, 0xe425); // timer
        put(SectionIcons.LANG, 0xe8e2); // translate
        put(SectionIcons.SHIELD, 0xe9e0); // shield
        put(SectionIcons.A11Y, 0xe92c); // accessibility_new
        put(SectionIcons.DND, 0xf08f); // do_not_disturb_on
        put(SectionIcons.WALL, 0xe1bc); // wallpaper
        put(SectionIcons.PUSHPIN, 0xf10d); // push_pin
        put(SectionIcons.BATTERY, 0xe1a5); // battery_full
        put(SectionIcons.DOLLAR, 0xe227); // attach_money
        put(SectionIcons.POUND, 0xeaf1); // currency_pound
        put(SectionIcons.WARN, 0xf083); // warning
        put(SectionIcons.LOCK, 0xe899); // lock
        put(SectionIcons.COFFEE, 0xefef); // coffee
        put(SectionIcons.BALL, 0xea2f); // sports_soccer
        put(SectionIcons.PLANE, 0xe539); // flight
        put(SectionIcons.CART, 0xe8cc); // shopping_cart
        put(SectionIcons.PALETTE, 0xe40a); // palette
        put(SectionIcons.MOON, 0xe51c); // dark_mode
        put(SectionIcons.WRENCH, 0xf8cd); // build
        put(SectionIcons.DOWNLOAD, 0xf090); // download
        put(SectionIcons.LEAF, 0xea35); // eco
        put(SectionIcons.PAW, 0xe91d); // pets
        put(SectionIcons.FILM, 0xe404); // movie
        put(SectionIcons.NEWS, 0xeb81); // newspaper
        put(SectionIcons.CHART, 0xe26b); // bar_chart
        put(SectionIcons.PEOPLE, 0xea21); // group
        put(SectionIcons.CLOSE, 0xe5cd); // close
        put(SectionIcons.PLUS, 0xe145); // add
        put(SectionIcons.FDROID, 0xe859); // android
        put(SectionIcons.PLAY, 0xe8c9); // shop
    }

    static {
        put(SectionIcons.DELETE, DELETE);
    }

    static void init(Context c) {
        if (outlined != null) return;
        outlined = face(c, 0, 400);
        filled = face(c, 1, 400);
    }

    private static Typeface face(Context c, int fill, int weight) {
        try {
            Typeface t = new Typeface.Builder(c.getAssets(), "fonts/MaterialSymbols.ttf")
                    .setFontVariationSettings("'FILL' " + fill + ", 'wght' " + weight)
                    .build();
            if (t != null) return t;
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Il simbolo di un disegno, oppure 0 se non ne ha uno. */
    static int of(String[] pattern) {
        Integer v = pattern == null ? null : MAP.get(pattern);
        return v == null ? 0 : v;
    }

    /** Disegna il simbolo centrato in (cx, cy), alto circa size. false se il carattere non è disponibile. */
    static boolean draw(Canvas cv, int codepoint, float cx, float cy, float size, Paint p, int color, boolean fill) {
        Typeface tf = fill ? filled : outlined;
        if (tf == null || codepoint == 0) return false;
        String s = new String(Character.toChars(codepoint));
        Typeface oldTf = p.getTypeface();
        float oldSize = p.getTextSize();
        Paint.Align oldAlign = p.getTextAlign();
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(color);
        Rect r = new Rect();
        p.getTextBounds(s, 0, s.length(), r);
        cv.drawText(s, cx, cy - r.exactCenterY(), p);
        p.setTypeface(oldTf);
        p.setTextSize(oldSize);
        p.setTextAlign(oldAlign);
        return true;
    }

    private Symbols() {}
}
