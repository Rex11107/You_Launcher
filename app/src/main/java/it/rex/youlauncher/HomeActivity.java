package it.rex.youlauncher;

import android.annotation.SuppressLint;
import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlarmManager;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HomeActivity extends Activity implements TileGrid.Host, AppTile.Source, AppSections.Host,
        UniversalSearch.Host, DotNotifications.Listener, StackTile.Host, Onboarding.Host {
    private static final int REQ_BIND = 1;
    private static final int REQ_CONFIG = 2;
    private static final int REQ_LOC = 3;
    private static final int REQ_EXPORT = 4;
    private static final int REQ_IMPORT = 5;
    private static final int REQ_PHOTO = 6;
    private static final int REQ_STEPS = 7;
    private static final int REQ_CAL = 8;
    private static final int REQ_CONTACTS = 9;
    private static final int REQ_ICON = 10;
    private static final int REQ_FONT = 11;
    private static final int REQ_ROLE = 12;
    private static final int REQ_AUTH = 13;
    private static final int REQ_POP_BIND = 14;
    private static final int REQ_FILES = 16;
    private static final int REQ_POP_CONFIG = 15;
    private static final int REQ_RECONF = 17;
    private static final int REQ_BT = 19;
    private static final int REQ_LINK = 20;
    static final int HOST_ID = 0x0D07;

    private SharedPreferences prefs;
    private Theme th;
    private String themeSig;
    private float dp;
    private boolean h24;

    private FrameLayout root;
    private LinearLayout homeBox;
    private SystemBars.Scrim scrim;
    private Pager pager;
    private int gestureBottom;
    private IndicatorView indicator;
    private DockLayout dock;
    /** Dock a carosello nell'angolo (null = dock a barra). */
    private ArcDock arc;
    private LinearLayout searchBar;
    private final List<TileGrid> grids = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private int pages = 2;

    private LinearLayout drawer;
    private EditText search;
    private UniversalSearch grid; // risultati della ricerca universale
    private boolean drawerOpen;
    private LinearLayout searchRow;
    private boolean searchMode;
    private Sections sections;
    private AppSections secView;
    private boolean drawerDirty = true;

    private final List<AppEntry> allApps = new ArrayList<>();
    private final Map<String, AppEntry> appsByKey = new HashMap<>();
    /** Icone pronte: limitate a un ottavo della memoria dell'app (telefoni con poca RAM). */
    private final android.util.LruCache<String, Bitmap> iconCache = new android.util.LruCache<String, Bitmap>(
            (int) Math.max(4L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 8)) {
        @Override
        protected int sizeOf(String k, Bitmap b) {
            return b.getByteCount();
        }
    };
    private LauncherApps launcherApps;
    private AppWidgetManager awm;
    private WidgetHost host;
    private int pendingWidgetId = -1;
    private volatile IconPacks iconPack;
    private int pendingPage, pendingCol, pendingRow;

    private final ExecutorService appExec = Executors.newSingleThreadExecutor();
    private final ExecutorService netExec = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private GestureDetector gestures;
    private boolean receiversOn;
    private boolean fitted;
    private SensorHub sensors;
    private LeftPanel panel;
    private boolean panelOpen;
    private boolean started;
    private Item pendingPhoto;

    static class AppEntry {
        String label;
        String key;
        ComponentName component;
        UserHandle user;
        Drawable icon;
        int cat = -1;     // categoria dichiarata dall'app (ApplicationInfo.CATEGORY_*)
        String origLabel; // nome originale (se l'utente l'ha rinominata)
        boolean game;
        boolean paused; // messa in pausa dal Benessere digitale o da chi gestisce il telefono: l'icona è grigia
    }

    // ---------- ricevitori ----------

    private final BroadcastReceiver timeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (homeResumed && !settingsOpen && autoTheme(getResources().getConfiguration())) return;
            updateAlarm();
            refreshTiles(null);
            refreshGlance(false);
            if (System.currentTimeMillis() - Usage.computedAt > 5 * 60000L) refreshUsage();
            else updateWellbeing();
        }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            if (level >= 0 && scale > 0) State.battery = Math.round(level * 100f / scale);
            State.charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            refreshTiles("battery");
        }
    };

    private final LauncherApps.Callback appsCallback = new LauncherApps.Callback() {
        // più eventi ravvicinati (es. aggiornamenti in blocco) producono un solo ricaricamento
        @Override public void onPackageRemoved(String p, UserHandle u) { reloadAppsSoon(); }
        @Override public void onPackageAdded(String p, UserHandle u) { if (!Private.is(launcherApps, u)) markNewApp(p); reloadAppsSoon(); }
        @Override public void onPackageChanged(String p, UserHandle u) { reloadAppsSoon(); }
        @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { reloadAppsSoon(); }
        @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { reloadAppsSoon(); }
        @Override public void onPackagesSuspended(String[] p, UserHandle u) { reloadAppsSoon(); }
        @Override public void onPackagesUnsuspended(String[] p, UserHandle u) { reloadAppsSoon(); }
    };

    // ---------- ciclo di vita ----------

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        dp = getResources().getDisplayMetrics().density;
        Configuration cfg = getResources().getConfiguration();
        cfgDpi = cfg.densityDpi;
        cfgFont = cfg.fontScale;
        WidgetTile.bigText = Math.max(1f, Math.min(1.3f, cfg.fontScale));
        cfgWidth = cfg.screenWidthDp;
        cfgNight = cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        prefs = getSharedPreferences("dot", MODE_PRIVATE);
        self = new java.lang.ref.WeakReference<>(this);
        ensureLayout();
        if (prefs.contains("lockCover")) forgetLockCover();
        final String rescued = HomeCopies.rescue(this, prefs);
        if (rescued != null) ui.postDelayed(() -> tellRescue(rescued), 900);
        TileGrid.COLS = Math.max(3, Math.min(6, prefs.getInt("cols", 4)));
        readDrawerLook();
        TileGrid.ROWS = Math.max(0, Math.min(9, prefs.getInt("rows", 0)));
        TileGrid.FILL = prefs.getBoolean("rowsFill", true);
        TileGrid.KEPT = keptRows();
        IconFactory.shape = Shapes.clamp(prefs.getInt("iconShape", 0));
        WidgetTile.globalFont = prefs.getString("widgetFont", "");
        WidgetTile.globalColor = prefs.getString("widgetColor", "");
        AppTile.LABEL = Math.max(0.8f, Math.min(1.4f, prefs.getFloat("labelSize", 1f)));
        AppTile.labelColor = prefs.getInt("labelColor", 0);
        WidgetTile.globalSkin = prefs.getString("widgetSkin", "you");
        WidgetTile.press = Math.max(0, Math.min(3, prefs.getInt("widgetPress", 0)));
        WidgetTile.globalHue = Math.max(0, Math.min(4, prefs.getInt("widgetHue", 0)));
        WidgetTile.globalShape = Math.max(Shapes.AUTO, Math.min(Shapes.COUNT - 1, prefs.getInt("widgetShape", Shapes.AUTO)));
        WidgetTile.categoryShapes = jsonMap(prefs.getString("widgetCatShapes", "{}"));
        AppTile.SCALE = Math.max(0.7f, Math.min(1.25f, prefs.getFloat("iconScale", 1f)));
        // le animazioni a punti seguono anche la "Scala animazione" di sistema (spente = niente animazioni)
        Draw.anim = prefs.getBoolean("anim", true) && Motion.systemOn();
        Motion.setSpeed(prefs.getInt("animSpeed", 1));
        Motion.bounce = Math.max(0, Math.min(2, prefs.getInt("animBounce", 1)));
        Motion.menu = Math.max(0, Math.min(2, prefs.getInt("menuAnim", 0)));
        Pager.transition = Math.max(0, Math.min(3, prefs.getInt("pageAnim", 0)));
        BadgeDrawable.configure(prefs);
        Freq.on = "freq".equals(prefs.getString("drawerOrder", "alpha"));
        th = Theme.build(this, prefs);
        Isola.themed(Theme.signature(prefs) + "|" + WidgetTile.globalColor + "|" + WidgetTile.globalFont + "|" + th.paletteKey);
        Sheet.glass = th.glassUi;
        themeSig = Theme.signature(prefs);
        h24 = prefs.getBoolean("h24", DateFormat.is24HourFormat(this));
        if (saved != null) {
            pendingWidgetId = saved.getInt("pw", -1);
            pendingPage = saved.getInt("pp");
            pendingCol = saved.getInt("pc");
            pendingRow = saved.getInt("pr");
        }

        launcherApps = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
        awm = AppWidgetManager.getInstance(this);
        host = new WidgetHost(getApplicationContext(), HOST_ID);

        State.parseWeather(prefs.getString("wjson", ""), prefs.getString("wcity", ""));
        // prima installazione (nessuna home salvata): si mostra la configurazione guidata
        boolean firstRun = !prefs.contains("layout");
        if (!prefs.getBoolean("onboarded", false) && !firstRun && !prefs.contains("onboardPage")) {
            prefs.edit().putBoolean("onboarded", true).apply(); // chi aggiorna da una versione precedente
        }
        loadLayout();
        if (saved != null) {
            int pi = saved.getInt("pph", -1);
            if (pi >= 0 && pi < items.size()) pendingPhoto = items.get(pi);
        }
        State.stepGoal = prefs.getInt("stepGoal", 8000);
        sensors = new SensorHub(this, prefs, this::refreshTiles);

        buildUi();
        setContentView(root);
        applyWindow();
        registerBack();
        if (!prefs.getBoolean("onboarded", false)) showOnboarding(prefs.getInt("onboardPage", 0));

        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                // la lista del cassetto era già in cima quando il dito è sceso?
                drawerTopOnDown = drawerOpen && !(searchMode ? grid.canScrollVertically(-1) : secView.canScrollUp());
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                // tocco su uno spazio vuoto: lo sfondo animato fa un'increspatura (come fa Launcher3 con COMMAND_TAP)
                if (!liveWall || drawerOpen || panelOpen || settingsOpen || TileGrid.anyDragging) return false;
                if (!emptyHomeAt(e.getRawX(), e.getRawY())) return false;
                try {
                    android.os.IBinder tok = getWindow().getDecorView().getWindowToken();
                    if (tok != null) android.app.WallpaperManager.getInstance(HomeActivity.this).sendWallpaperCommand(tok,
                            android.app.WallpaperManager.COMMAND_TAP, Math.round(e.getRawX()), Math.round(e.getRawY()), 0, null);
                } catch (Exception ignored) {
                }
                return false;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (drawerOpen || TileGrid.anyDragging || !emptyHomeAt(e.getRawX(), e.getRawY())) return false;
                runGesture("g_dbl");
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || TileGrid.anyDragging) return false;
                // la striscia in basso appartiene alla gesture "home" del sistema
                if (root != null && e1.getY() > root.getHeight() - gestureBottom - px(12)) return false;
                float dy = e2.getY() - e1.getY();
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dy) < Math.abs(dx) * 1.3f) return false;
                float min = 70 * dp;
                if (!drawerOpen) {
                    // un widget con una lista che scorre si tiene il suo gesto
                    if (scrollableWidgetAt(e1.getRawX(), e1.getRawY(), dy)) return false;
                    if (dy < -min) {
                        runGesture("g_up");
                        flingTook = true;
                    } else if (dy > min) {
                        runGesture("g_down");
                        flingTook = true;
                    }
                } else if (dy > min && drawerTopOnDown
                        && !(searchMode ? grid.canScrollVertically(-1) : secView.canScrollUp())) {
                    closeDrawer();
                    flingTook = true;
                }
                return false;
            }
        });

        launcherApps.registerCallback(appsCallback, ui);
        if (Build.VERSION.SDK_INT >= 27) {
            android.app.WallpaperManager.getInstance(this)
                    .addOnColorsChangedListener((android.app.WallpaperManager.OnColorsChangedListener) wallListener, ui);
        }
        loadApps();
        if (getIntent() != null && getIntent().hasExtra("blocked")) {
            final Intent bi = getIntent();
            ui.postDelayed(() -> handleBlocked(bi), 900);
        }
        if (getIntent() != null && getIntent().hasExtra(ImportActivity.EXTRA_FILE)) {
            final boolean ok = getIntent().getBooleanExtra(ImportActivity.EXTRA_FILE, false);
            getIntent().removeExtra(ImportActivity.EXTRA_FILE);
            ui.postDelayed(() -> offerSharedLayout(ok), 700);
        }
        // riavvio della home per una modifica: si resta sulla stessa pagina e, se erano aperte, nelle impostazioni
        long away = saved == null ? Long.MAX_VALUE : android.os.SystemClock.elapsedRealtime() - saved.getLong("at", 0);
        startPage = away >= 0 && away < 10000 ? saved.getInt("page", 0) : 0;
        buildPages();
        root.post(this::fitToScreen);
        if (saved != null && saved.getBoolean("set", false)) {
            settingsAtRest(saved.getInt("setPage", SP_MAIN), saved.getInt("setY", 0), saved.getString("setQ", ""));
        }
        if (themeSnack != null) {
            final Runnable undo = themeSnack;
            final String what = themeSnackText;
            themeSnack = null;
            root.post(() -> snack(what, T.undo(), undo));
        }
    }

    /** Pagina della home da cui ripartire dopo un riavvio. */
    private int startPage;

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("pw", pendingWidgetId);
        out.putInt("pp", pendingPage);
        out.putInt("pc", pendingCol);
        out.putInt("pr", pendingRow);
        out.putInt("pph", pendingPhoto == null ? -1 : items.indexOf(pendingPhoto));
        out.putBoolean("set", settingsOpen);
        out.putInt("setPage", settingsPage);
        if (settings != null) out.putInt("setY", settings.scrollY());
        out.putString("setQ", settingsQuery);
        out.putLong("at", android.os.SystemClock.elapsedRealtime());
        if (pager != null) out.putInt("page", pager.getCurrent());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!themeSig.equals(Theme.signature(prefs))) {
            recreate();
            return;
        }
        if (!settingsOpen && autoTheme(getResources().getConfiguration())) return;
        if (wallColorsChanged()) {
            recreate();
            return;
        }
        try {
            host.startListening();
        } catch (Exception ignored) {
        }
        if (!receiversOn) {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_TIME_CHANGED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            f.addAction(Intent.ACTION_DATE_CHANGED);
            f.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
            registerReceiver(timeReceiver, f);
            registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            IntentFilter pf = new IntentFilter();
            pf.addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE);
            pf.addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE);
            pf.addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED);
            if (Build.VERSION.SDK_INT >= 34) {
                pf.addAction(Intent.ACTION_PROFILE_AVAILABLE);
                pf.addAction(Intent.ACTION_PROFILE_UNAVAILABLE);
            }
            registerReceiver(profileReceiver, pf);
            receiversOn = true;
        }
        started = true;
        homeComing();
        Draw.anim = prefs.getBoolean("anim", true) && Motion.systemOn();
        DotNotifications.setListener(this);
        // Il resto aspetta che il gesto del sistema sia finito. Con un launcher diverso da quello di serie,
        // scorrendo in su da un'app (Home o app recenti) la home viene riavviata proprio mentre il sistema
        // anima il gesto: tutto il lavoro fatto qui rubava fotogrammi e il gesto a volte "non prendeva".
        // Se si passa solo di qui per arrivare alle app recenti, onStop annulla tutto e non si fa nulla.
        ui.removeCallbacks(wakeWork);
        ui.postDelayed(wakeWork, WAKE_DELAY_MS);
        if (prefs.getBoolean("crashNew", false) && onboarding == null) {
            prefs.edit().putBoolean("crashNew", false).apply();
            Sheet.confirm(this, th, T.t("Il launcher si è chiuso"),
                    T.t("Si è verificato un errore e You Launcher si è riavviato. Il motivo è salvato solo sul telefono: "
                            + "puoi vederlo e inviarmelo da Impostazioni → Informazioni → Segnala un problema."),
                    T.t("Vedi"), this::reportProblem);
        }
    }

    private static final long WAKE_DELAY_MS = 350;

    /** I colori dello sfondo sono cambiati dopo che la home è stata disegnata? (Solo con i colori automatici.) */
    private boolean wallColorsChanged() {
        int own = prefs.getInt("accentC", 0);
        return Palette.dynamic(own) && Palette.of(this, own).tone(Palette.A1, 40) != th.paletteKey;
    }

    private final Runnable recolor = this::recolorNow;

    private void recolorNow() {
        // con qualcosa di aperto sopra la home si aspetta: ci pensa il prossimo ritorno
        if (destroyed || !started || settingsOpen || drawerOpen || panelOpen || dragSrc >= 0 || resizer != null) return;
        if (wallColorsChanged()) recreate();
    }

    /** Android avvisa subito, ma prepara la palette un attimo dopo: si guarda due volte. */
    private final Object wallListener = Build.VERSION.SDK_INT < 27 ? null
            : (android.app.WallpaperManager.OnColorsChangedListener) (colors, which) -> {
        ui.removeCallbacks(recolor);
        ui.postDelayed(recolor, 500);
        ui.postDelayed(recolor, 2500);
    };

    /** Lavoro al ritorno sulla home, rimandato a gesto finito (vedi onStart). */
    private final Runnable wakeWork = new Runnable() {
        @Override
        public void run() {
            if (!started || destroyed) return;
            readQuiet();
            onNotificationsChanged();
            startSensors();
            watchTorch(true);
            updateAlarm();
            refreshTiles(null);
            maybeRefreshWeather();
            refreshGlance(true); // tornando alla home l'evento potrebbe essere cambiato
            consumePendingShortcuts();
            checkUpdate(false);
            refreshUsage();
            refreshFreq();
            HomeCopies.daily(HomeActivity.this, prefs);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        homeResumed = shown = true;
        applyStatus();
        leftAt = 0;
        Isola.home();
        autoStacks();
        if (th.wall) {
            // lo sfondo può essere cambiato fuori dal launcher: si ricontrolla se è animato
            try {
                liveWall = android.app.WallpaperManager.getInstance(this).getWallpaperInfo() != null;
            } catch (Exception e) {
                liveWall = false;
            }
            root.post(() -> wallpaperOffset(pager.getChildCount() > 1
                    ? pager.getCurrent() / (float) (pager.getChildCount() - 1) : 0f));
        }
        updateLiveCover();
        root.post(this::islandLook);
        consumePendingShortcuts();
        if (onboarding == null) Reminders.ask(this, prefs);
        if (onboarding != null) onboarding.refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        homeResumed = shown = false;
        Isola.home();
        updateTiltLight();
        updateLiveCover();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        updateTiltLight();
        // tornando sulla home (anche da un'altra app che ha toccato lo sfondo) la posizione si ripete
        if (hasFocus && th != null && th.wall && pager != null) {
            wallpaperOffset(pager.getChildCount() > 1 ? pager.getCurrent() / (float) (pager.getChildCount() - 1) : 0f);
        }
        super.onWindowFocusChanged(hasFocus);
        homeFocused = focused = hasFocus;
        if (!hasFocus) unfocusedAt = android.os.SystemClock.uptimeMillis();
        updateLiveCover();
        if (Isola.bar()) Isola.home();
    }

    /** La finestra della home riceve i tocchi: aprendo la tendina non più. */
    static boolean focused = true;
    static long unfocusedAt;
    private static java.lang.ref.WeakReference<HomeActivity> me;

    /** L'isola ha preso o lasciato il posto della barra di stato. */
    static void statusBar() {
        HomeActivity h = me == null ? null : me.get();
        if (h != null && !h.destroyed && h.root != null) h.applyStatus();
    }

    private boolean statusGone, noScrim;
    private static int topSeen, topFor;

    /** La sfumatura in alto serve a leggere la barra di Android: con l'isola al suo posto sporcherebbe solo lo sfondo. */
    private boolean coversTop() {
        return Isola.bar() && prefs.getInt("isolaBarFill", IsolaBar.FILL) != 3;
    }

    private void applyStatus() {
        if (noScrim != coversTop()) root.requestApplyInsets();
        boolean gone = prefs.getBoolean("hideStatus", false) || Isola.bar();
        if (gone == statusGone) return;
        statusGone = gone;
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) {
                statusGone = !gone; // finestra non ancora pronta: si riprova al prossimo giro
                return;
            }
            c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (gone) c.hide(android.view.WindowInsets.Type.statusBars());
            else c.show(android.view.WindowInsets.Type.statusBars());
        } else if (gone) getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
    }

    /** Con l'isola al posto della barra lo spazio in alto resta quello di prima: i widget non si devono spostare. */
    private int topInset(android.view.WindowInsets in, int top) {
        if (Build.VERSION.SDK_INT < 30 || prefs.getBoolean("hideStatus", false)) return top;
        int now = Math.max(top, in.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars()).top), w = getResources().getConfiguration().screenWidthDp;
        if (w != topFor) topSeen = 0; // schermo girato o aperto: la misura di prima non vale più
        topFor = w;
        // mentre la finestra si rifà, Android per un attimo può dire zero: la home salterebbe in su e poi giù
        return topSeen = Isola.bar() || statusGone ? Math.max(now, topSeen) : now;
    }

    private boolean homeResumed, homeFocused = true;
    /** La home è davanti: serve all'isola, che vive nello stesso processo. */
    static boolean shown;
    /** Quando si è usciti verso un'altra app, 0 se siamo qui. */
    private long leftAt;

    /**
     * Lo sfondo animato si muove solo quando la home è davvero in vista: niente pannelli aperti, nessuna
     * tendina delle notifiche e nessuna schermata delle app recenti sopra. Quelle schermate sfocano lo sfondo:
     * se lo sfondo cambiasse a ogni fotogramma, il telefono dovrebbe rifare la sfocatura di continuo (forte lag).
     */
    private void updateLiveCover() {
        LiveQuiet.setCovered(!homeResumed || !homeFocused || drawerOpen || panelOpen || settingsOpen);
    }

    @Override
    protected void onStop() {
        super.onStop();
        flushRemoved();
        IconLanding.end();
        wasStopped = true;
        leftAt = android.os.SystemClock.elapsedRealtime();
        if (settingsOpen) keepPlace();
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            wasLocked = pm != null && !pm.isInteractive() || km != null && km.isKeyguardLocked();
        } catch (Exception e) {
            wasLocked = false;
        }
        if (homeAway) { // coperta dall'app: torna a misura senza che si veda
            Move.stop(homeBox);
            homeBox.setScaleX(1f);
            homeBox.setScaleY(1f);
        }
        if (probe != null) probe.stop();
        ui.removeCallbacks(wakeWork); // passati di qui solo per le app recenti: niente lavoro inutile
        try {
            host.stopListening();
        } catch (Exception ignored) {
        }
        if (receiversOn) {
            unregisterReceiver(timeReceiver);
            unregisterReceiver(batteryReceiver);
            unregisterReceiver(profileReceiver);
            receiversOn = false;
        }
        started = false;
        if (pendingAuth == null) authUntil = 0; // uscendo dalla home le app nascoste tornano protette
        DotNotifications.setListener(null);
        if (sensors != null) sensors.stop();
        stopShake();
        watchTorch(false);
        if (dragSrc >= 0) finishDrag(false);
        exitResize();
        // uscendo verso un'app il cassetto si chiude subito: al ritorno la home è pulita
        if (drawerOpen) hideDrawerNow();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        destroyed = true;
        TiltLight.get().setRunning(this, false);
        TiltLight.get().clearViews();
        launcherApps.unregisterCallback(appsCallback);
        if (Build.VERSION.SDK_INT >= 27) {
            android.app.WallpaperManager.getInstance(this)
                    .removeOnColorsChangedListener((android.app.WallpaperManager.OnColorsChangedListener) wallListener);
        }
        ui.removeCallbacksAndMessages(null);
        if (locCancel != null) locCancel.cancel();
        StepsPopup.release();
        appExec.shutdownNow();
        netExec.shutdownNow();
        if (panel != null) panel.shutdown();
        if (grid != null) grid.shutdown();
    }

    private boolean destroyed;
    private android.os.CancellationSignal locCancel;

    /** Lavoro in background che non fa crollare nulla se la home è già stata chiusa (es. dopo recreate). */
    private void bg(ExecutorService ex, Runnable r) {
        if (destroyed || ex.isShutdown()) return;
        try {
            ex.execute(r);
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        // le icone si rifanno al volo: si svuota la cache solo quando la home è in secondo piano da un po'
        // o Android ha davvero bisogno di memoria
        if (level >= TRIM_MEMORY_BACKGROUND || level >= TRIM_MEMORY_RUNNING_CRITICAL) iconCache.evictAll();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        // un'app in primo piano ha girato lo schermo: la home resta verticale, non si ricostruisce
        // (ricostruirla in orizzontale spostava i widget ognuno in una pagina)
        if (c.orientation == Configuration.ORIENTATION_LANDSCAPE) return;
        if (autoTheme(c)) return;
        // dimensioni dello schermo, densità o grandezza del testo cambiate: tutte le misure vanno ricalcolate
        boolean sizes = c.densityDpi != cfgDpi || c.fontScale != cfgFont || c.screenWidthDp != cfgWidth;
        int night = c.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        // solo se è cambiato il tema: ricostruirsi a ogni rotazione fatta in un'altra app rallentava il ritorno
        if (sizes || night != cfgNight && "auto".equals(prefs.getString("mode", "auto"))) recreate();
    }

    private int cfgDpi, cfgWidth, cfgNight;
    private float cfgFont;

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && Intent.ACTION_MAIN.equals(intent.getAction())) Isola.close();
        // si torna da un'app con il gesto: il sistema chiede in quale icona farla rientrare
        if (intent != null && intent.hasExtra(IconLanding.REQUEST)) asked = true;
        if (root != null) IconLanding.answer(intent, root, prefs.getBoolean("landIcon", true) && onboarding == null, this::landingSpot);
        if (intent != null && intent.hasExtra(ImportActivity.EXTRA_FILE)) {
            final boolean ok = intent.getBooleanExtra(ImportActivity.EXTRA_FILE, false);
            if (settingsOpen) closeSettings();
            ui.postDelayed(() -> offerSharedLayout(ok), 300);
            return;
        }
        if (intent != null && intent.hasExtra("blocked") && intent.getLongExtra("tok", 0) == DotAccessibility.TOKEN) {
            // riportati qui dal blocco rigido: si chiude ciò che era aperto e si spiega perché
            if (dragSrc >= 0) finishDrag(false);
            exitResize();
            if (settingsOpen) closeSettings();
            if (panelOpen) hidePanelNow();
            if (drawerOpen) hideDrawerNow();
            ui.postDelayed(() -> handleBlocked(intent), 250);
            return;
        }
        // Solo se eravamo già sulla home (Home premuto di nuovo): chiudi il cassetto o torna alla prima pagina.
        // Se invece si sta tornando da un'app, la home resta com'era, senza animazioni.
        // con un pannello (menù) aperto la finestra non ha il focus, ma siamo comunque sulla home
        // le impostazioni invece si comportano come un'app: uscendo per una notifica o un'altra app si ritrovano dov'erano
        if (settingsOpen && leftAt > 0 && android.os.SystemClock.elapsedRealtime() - leftAt < PLACE_MS) return;
        boolean alreadyHome = hasWindowFocus() | Sheet.dismissOpen();
        if (dragSrc >= 0) finishDrag(false);
        exitResize();
        if (settingsOpen) closeSettings();
        if (panelOpen) {
            if (alreadyHome) closePanel();
            else hidePanelNow();
        } else if (drawerOpen) {
            if (alreadyHome) closeDrawer();
            else hideDrawerNow();
        } else if (alreadyHome && pager != null && pager.getCurrent() != 0) {
            pager.snapTo(0);
        }
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (onboarding != null) return; // la configurazione guidata si chiude con "Salta" o "Inizia"
        if (StepsPopup.dismiss()) return;
        if (resizer != null) exitResize();
        else if (settingsOpen) settingsBack();
        else if (panelOpen) closePanel();
        else if (drawerOpen) {
            if (searchMode) exitSearch();
            else closeDrawer();
        }
    }

    // ---------- gesto indietro predittivo (Android 13 e successivi) ----------

    /** Il pannello che il gesto indietro chiuderebbe (per l'anteprima mentre si trascina). */
    private View backTarget() {
        if (onboarding != null || resizer != null) return null;
        if (settingsOpen) return settings;
        if (panelOpen) return panel;
        if (drawerOpen && !searchMode) return drawer;
        return null;
    }

    private void registerBack() {
        if (Build.VERSION.SDK_INT >= 34) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, new android.window.OnBackAnimationCallback() {
                        View target;

                        @Override
                        public void onBackStarted(android.window.BackEvent e) {
                            target = backTarget();
                            if (target != null) target.animate().cancel();
                        }

                        @Override
                        public void onBackProgressed(android.window.BackEvent e) {
                            if (target == null) return;
                            // il pannello si rimpicciolisce un po' e si sposta verso il bordo da cui parte il gesto
                            float p = e.getProgress();
                            target.setScaleX(1f - 0.08f * p);
                            target.setScaleY(1f - 0.08f * p);
                            float dir = e.getSwipeEdge() == android.window.BackEvent.EDGE_LEFT ? 1f : -1f;
                            target.setTranslationX(dir * px(24) * p);
                        }

                        @Override
                        public void onBackInvoked() {
                            View t = target;
                            target = null;
                            handleBack();
                            // se il pannello resta aperto (es. da una categoria all'elenco) torna alla misura piena
                            if (t != null && t == backTarget()) {
                                t.animate().scaleX(1f).scaleY(1f).translationX(0).setDuration(Motion.FADE)
                                        .setInterpolator(Motion.STANDARD).start();
                            }
                        }

                        @Override
                        public void onBackCancelled() {
                            if (target != null) {
                                target.animate().scaleX(1f).scaleY(1f).translationX(0).setDuration(Motion.FADE)
                                        .setInterpolator(Motion.STANDARD).start();
                            }
                            target = null;
                        }
                    });
        } else if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        // sfondo animato in pausa mentre il dito è sullo schermo: le animazioni della home restano fluide
        if (th.wall) LiveQuiet.hush();
        if (action == MotionEvent.ACTION_DOWN) {
            IconLanding.end();
            if (probe != null) probe.stop();
            fingerDown = true;
            flingTook = false;
            // il riconoscitore dei gesti segue solo i tocchi iniziati senza pannelli aperti sopra la home
            gestureArmed = resizer == null && !panelOpen && !settingsOpen && onboarding == null;
            // un tocco sulla fascia del carosello è tutto suo: niente cassetto, notifiche o cambi di pagina
            if (gestureArmed && !drawerOpen && arc != null && arc.hit(ev.getRawX(), ev.getRawY(), px(4))) gestureArmed = false;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            fingerDown = false;
        }
        if (dragSrc >= 0) {
            // con due dita si segue solo la prima
            if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) return true;
            lastRawX = ev.getRawX();
            lastRawY = ev.getRawY();
            onDragEvent(ev);
            return true;
        }
        lastRawX = ev.getRawX();
        lastRawY = ev.getRawY();
        // cassetto che segue il dito: scorrendo in su dalla home si tira fuori un po' alla volta
        if (pulling) {
            onPull(ev);
            return true;
        }
        if (shading) {
            onShade(ev);
            return true;
        }
        if (swallow) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) swallow = false;
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            pullDownX = ev.getRawX();
            pullDownY = ev.getRawY();
        } else if (action == MotionEvent.ACTION_MOVE && swipeOnIcon(ev)) {
            return true;
        } else if (action == MotionEvent.ACTION_MOVE && canPull(ev)) {
            beginPull(ev, false);
            return true;
        } else if (action == MotionEvent.ACTION_MOVE && canShade(ev)) {
            return true;
        } else if (action == MotionEvent.ACTION_MOVE && canPush(ev)) {
            beginPull(ev, true);
            return true;
        }
        if (gestureArmed && (resizer != null || panelOpen || settingsOpen)) {
            // si è aperto qualcosa a metà gesto: il riconoscitore riparte da zero
            MotionEvent c = MotionEvent.obtain(ev);
            c.setAction(MotionEvent.ACTION_CANCEL);
            if (gestures != null) gestures.onTouchEvent(c);
            c.recycle();
            gestureArmed = false;
        }
        if (gestures != null && gestureArmed) gestures.onTouchEvent(ev);
        if (gestureArmed && ev.getPointerCount() >= 2) twoFinger(ev);
        if (flingTook && action == MotionEvent.ACTION_UP) {
            // il gesto ha già aperto il cassetto o le notifiche: la tessera sotto il dito non deve anche aprirsi
            MotionEvent c = MotionEvent.obtain(ev);
            c.setAction(MotionEvent.ACTION_CANCEL);
            boolean r = super.dispatchTouchEvent(c);
            c.recycle();
            return r;
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean fingerDown, flingTook, gestureArmed, drawerTopOnDown;
    /** Chiave per ritrovare l'app di un'icona del dock (setTag con chiave). */
    private static final int R_KEY = 0x7f0d0001;
    /** Dopo un'azione scorrendo su un'icona, il resto del tocco viene ignorato. */
    private boolean swallow;
    private boolean pulling;
    private float pullDownX, pullDownY, pullStartY, pullLastY, pullSpeed;
    private long pullLastT;

    // ---------- tendina che segue il dito dalla home ----------

    private boolean shading;
    private float shadeY;
    private android.view.VelocityTracker shadeVt;

    /** Scorrendo in giù sulla home la tendina di You Launcher scende insieme al dito. */
    private boolean canShade(MotionEvent ev) {
        if (!gestureArmed || drawerOpen || panelOpen || settingsOpen || resizer != null || onboarding != null) return false;
        if (ev.getPointerCount() != 1 || TileGrid.anyDragging || !Shade.ready()) return false;
        String act = gestureAction("g_down");
        if (!"notif".equals(act) && !"qs".equals(act)) return false;
        float dx = ev.getRawX() - pullDownX, dy = ev.getRawY() - pullDownY;
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        if (dy < slop * 1.5f || dy < Math.abs(dx) * 1.3f || scrollableWidgetAt(pullDownX, pullDownY, dy)) return false;
        if (!Shade.pull(pullDownX)) return false;
        shading = true;
        flingTook = true;
        shadeY = ev.getRawY();
        shadeVt = android.view.VelocityTracker.obtain();
        MotionEvent c = MotionEvent.obtain(ev);
        c.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(c);
        if (gestures != null) gestures.onTouchEvent(c);
        c.recycle();
        return true;
    }

    private void onShade(MotionEvent ev) {
        int a = ev.getActionMasked();
        shadeVt.addMovement(ev);
        if (a == MotionEvent.ACTION_MOVE) {
            Shade.pullTo(ev.getRawY() - shadeY);
            return;
        }
        boolean two = a == MotionEvent.ACTION_POINTER_DOWN;
        if (!two && a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL) return;
        shadeVt.computeCurrentVelocity(1000);
        Shade.pullEnd(shadeVt.getYVelocity(), two || a == MotionEvent.ACTION_CANCEL);
        shadeVt.recycle();
        shadeVt = null;
        shading = false;
        if (two && gestureArmed) twoFinger(ev); // era un gesto a due dita
    }

    /** Scorrimento in su partito da un'icona con un'azione: la esegue e ignora il resto del tocco. */
    private boolean swipeOnIcon(MotionEvent ev) {
        if (!gestureArmed || drawerOpen || panelOpen || settingsOpen || resizer != null || onboarding != null) return false;
        if (ev.getPointerCount() != 1 || TileGrid.anyDragging) return false;
        float dx = ev.getRawX() - pullDownX, dy = ev.getRawY() - pullDownY;
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        if (dy > -slop * 2.5f || Math.abs(dy) < Math.abs(dx) * 1.5f) return false;
        // una cartella con la copertina che apre l'app si apre scorrendo in su
        final Item coverFolder = coverFolderAt(pullDownX, pullDownY);
        final String act = coverFolder != null ? null : swipeActionAt(pullDownX, pullDownY);
        if (coverFolder == null && act == null) return false;
        swallow = true;
        flingTook = true;
        MotionEvent c = MotionEvent.obtain(ev);
        c.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(c);
        if (gestures != null) gestures.onTouchEvent(c);
        c.recycle();
        View root = getWindow().getDecorView();
        root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (coverFolder != null) openFolder(coverFolder);
        else runAction(act);
        return true;
    }

    /** Cartella della pagina corrente sotto il punto, se la sua copertina apre un'app; altrimenti null. */
    private Item coverFolderAt(float rx, float ry) {
        int page = pager.getCurrent();
        if (page >= grids.size()) return null;
        TileGrid g = grids.get(page);
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c instanceof FolderTile && inside(c, rx, ry)) {
                Item f = ((FolderTile) c).item;
                return FolderTile.coverApp(f).isEmpty() ? null : f;
            }
        }
        return null;
    }

    private boolean canPull(MotionEvent ev) {
        if (!gestureArmed || drawerOpen || panelOpen || settingsOpen || resizer != null || onboarding != null) return false;
        if (ev.getPointerCount() != 1 || TileGrid.anyDragging || !"drawer".equals(gestureAction("g_up"))) return false;
        float dx = ev.getRawX() - pullDownX, dy = ev.getRawY() - pullDownY;
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        if (dy > -slop * 1.5f || Math.abs(dy) < Math.abs(dx) * 1.3f) return false;
        int[] rl = new int[2];
        root.getLocationOnScreen(rl);
        // la striscia in basso appartiene alla gesture "home" del sistema
        if (pullDownY - rl[1] > root.getHeight() - gestureBottom - px(12)) return false;
        return !scrollableWidgetAt(pullDownX, pullDownY, dy);
    }

    /** Cassetto aperto e in cima: trascinando in giù segue il dito e si chiude. */
    private boolean canPush(MotionEvent ev) {
        if (!gestureArmed || !drawerOpen || !drawerTopOnDown || searchMode || panelOpen || settingsOpen) return false;
        if (ev.getPointerCount() != 1 || TileGrid.anyDragging || secView.canScrollUp()) return false;
        float dx = ev.getRawX() - pullDownX, dy = ev.getRawY() - pullDownY;
        return dy > ViewConfiguration.get(this).getScaledTouchSlop() * 1.5f && dy > Math.abs(dx) * 1.5f;
    }

    /** Il trascinamento è partito dal cassetto aperto. */
    private boolean pullClosing;
    /** Velocità del dito al rilascio del cassetto, px al secondo. */
    private float pullOut;

    private void beginPull(MotionEvent ev, boolean closing) {
        pulling = true;
        pullClosing = closing;
        flingTook = true;
        pullStartY = pullLastY = ev.getRawY();
        pullLastT = ev.getEventTime();
        pullSpeed = 0;
        // la tessera sotto il dito e il riconoscitore dei gesti lasciano perdere questo tocco
        MotionEvent c = MotionEvent.obtain(ev);
        c.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(c);
        if (gestures != null) gestures.onTouchEvent(c);
        c.recycle();
        boolean seen = drawer.getVisibility() == View.VISIBLE;
        float ty = drawer.getTranslationY();
        Move.stop(drawer);
        Move.stop(homeBox);
        homeBox.setVisibility(View.VISIBLE);
        if (seen) {
            // aperto, o ripreso mentre si stava ancora muovendo: il dito lo prende da dov'è
            drawerOpen = false;
            pullStartY += pullRange() - Math.max(0, Math.min(pullRange(), ty));
            return;
        }
        if (drawerDirty) rebuildDrawer();
        exitSearch();
        menuRest(drawer);
        drawer.setAlpha(0f);
        drawer.setTranslationY(pullRange());
        drawer.setVisibility(View.VISIBLE);
    }

    private float pullRange() {
        return Math.max(px(120), root.getHeight() * 0.32f);
    }

    private void onPull(MotionEvent ev) {
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_POINTER_DOWN) {
            // è arrivato un secondo dito: era un gesto a due dita, non il cassetto
            pulling = false;
            pullSpeed = 0;
            Move.stop(drawer);
            drawer.setVisibility(View.GONE);
            menuRest(drawer);
            restoreHome(false);
            if (gestureArmed) twoFinger(ev);
            return;
        }
        if (a == MotionEvent.ACTION_MOVE) {
            long dt = ev.getEventTime() - pullLastT;
            if (dt > 0) pullSpeed = pullSpeed * 0.4f + (ev.getRawY() - pullLastY) / dt * 0.6f;
            pullLastY = ev.getRawY();
            pullLastT = ev.getEventTime();
            float range = pullRange();
            float dist = Math.max(0, Math.min(range, pullStartY - ev.getRawY()));
            float p = dist / range;
            drawer.setTranslationY(range - dist);
            drawer.setAlpha(Math.min(1f, p * 1.3f));
            homeBox.setAlpha(1f - (blurOn ? 1f : 0.6f) * p);
            homeBox.setScaleX(1f - 0.06f * p);
            homeBox.setScaleY(1f - 0.06f * p);
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            pulling = false;
            float p = 1f - drawer.getTranslationY() / pullRange();
            float fast = 0.5f * getResources().getDisplayMetrics().density; // px/ms
            boolean open = pullSpeed < fast && (p > (pullClosing ? 0.75f : 0.4f) || pullSpeed < -fast);
            if (a == MotionEvent.ACTION_CANCEL) open = pullClosing;
            pullOut = pullSpeed * 1000f;
            pullSpeed = 0;
            if (open) {
                openDrawer(false);
            } else {
                Move.of(drawer).spring(500f, 1f).to(0f, 0, pullRange(), 1f).velocity(0, pullOut).withLayer().out(pullRange())
                        .withEndAction(() -> {
                            if (drawerOpen || pulling) return;
                            drawer.setVisibility(View.GONE);
                            exitSearch();
                        }).start();
                restoreHome(true);
            }
            pullOut = 0;
        }
    }
    private int insTop, insBottom;
    private Onboarding onboarding;

    /** C'è un widget di sistema sotto il dito che può ancora scorrere in quella direzione? */
    private boolean scrollableWidgetAt(float rx, float ry, float dy) {
        int page = pager.getCurrent();
        if (page >= grids.size()) return false;
        TileGrid g = grids.get(page);
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            boolean stack = v instanceof StackTile && ((StackTile) v).getChildCount() > 1;
            if (!(v instanceof AppWidgetHostView) && !stack) continue;
            int[] l = new int[2];
            v.getLocationOnScreen(l);
            if (rx < l[0] || rx > l[0] + v.getWidth() || ry < l[1] || ry > l[1] + v.getHeight()) continue;
            if (stack) return true; // la pila si scorre in verticale
            return canScrollDeep(v, dy > 0 ? -1 : 1);
        }
        return false;
    }

    private static boolean canScrollDeep(View v, int dir) {
        if (v.canScrollVertically(dir)) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (canScrollDeep(g.getChildAt(i), dir)) return true;
        }
        return false;
    }

    // ---------- interfaccia ----------

    private int px(float v) {
        return Math.round(v * dp);
    }

    private void buildUi() {
        root = new FrameLayout(this);
        scrim = new SystemBars.Scrim(this);
        root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        homeBox = new ArcDock.Box(this);
        LinearLayout home = homeBox;
        home.setOrientation(LinearLayout.VERTICAL);
        home.setPadding(0, px(32), 0, px(6));

        pager = new Pager(this);
        if (th.wall) {
            pager.scrollHook = pos -> {
                LiveQuiet.hush(); // anche lo scorrimento che continua da solo dopo il dito
                wallpaperOffset(pos);
            };
        }
        pager.setListener(p -> {
            indicator.setCurrent(p);
            updateSearchBar(p);
            ui.postDelayed(() -> refreshTiles("battery"), 450);
            // il vetro smerigliato dipende dalla posizione sullo schermo: si ridisegna a pagina ferma
            if (hasGlass()) ui.postDelayed(() -> refreshTiles(null), 450);
        });
        home.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        indicator = new IndicatorView(this);
        indicator.setOnClickListener(v -> openDrawer(false));
        home.addView(indicator, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(22)));

        dock = new DockLayout(this);
        dock.setGravity(Gravity.CENTER);
        // stesso margine laterale dei widget (16dp): la pillola del dock non tocca i bordi dello schermo
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                px(dockRows() == 2 ? 140 : 76));
        dockLp.leftMargin = px(16);
        dockLp.rightMargin = px(16);
        if (dockMax() == 0 || arcMode()) dock.setVisibility(View.GONE);
        home.addView(dock, dockLp);

        searchBar = buildSearchBar();
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(52));
        sbLp.leftMargin = px(20);
        sbLp.rightMargin = px(20);
        sbLp.topMargin = px(4);
        sbLp.bottomMargin = px(6);
        home.addView(searchBar, sbLp);
        updateSearchBar(0);
        arc = null;
        if (arcMode()) {
            arc = new ArcDock(this, th);
            ((ArcDock.Box) homeBox).below = searchBar;
            ((ArcDock.Box) homeBox).setArc(arc);
            arc.addOnLayoutChangeListener((v, l, t, rr, b, ol, ot, or, ob) -> indicator.invalidate()); // i punti gli fanno posto
        }

        root.addView(home, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        if (prefs.getBoolean("panel", true)) {
            panel = new LeftPanel(this, th, prefs, h24, new LeftPanel.Host() {
                @Override public int background() { return screenBg("panelBgL"); }
                @Override public void lookSettings() {
                    HomeActivity.this.closePanel();
                    showSettings();
                    openSettingsPage(SP_HOME);
                }
                @Override public void closePanel() { HomeActivity.this.closePanel(); }
                @Override public void startSafe(Intent i) { safeStart(i); }
                @Override public void toast(String s) { HomeActivity.this.toast(s); }
                @Override public void undo(String s, Runnable run) { snack(s, T.undo(), run); }
                @Override public void requestCalendar() {
                    requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ_CAL);
                }
                @Override public boolean privatePkg(String pkg) {
                    if (pkgLocked(pkg)) return true;
                    for (String k : hidden()) if (k.startsWith(pkg + "/")) return true;
                    return false;
                }
                @Override public void openPkg(String pkg) {
                    for (AppEntry e : allApps) {
                        if (e.component.getPackageName().equals(pkg)) {
                            launch(e, null);
                            return;
                        }
                    }
                }
                @Override public Bitmap pkgIcon(String pkg, int size) {
                    for (AppEntry e : allApps) if (e.component.getPackageName().equals(pkg)) return iconFor(e.key, size);
                    return null;
                }
                @Override public String pkgLabel(String pkg) {
                    return labelForPkg(pkg);
                }
                @Override public void aiTransparency() {
                    HomeActivity.this.closePanel();
                    ui.postDelayed(() -> {
                        if (destroyed) return;
                        showSettings();
                        openSettingsPage(SP_AI);
                    }, Motion.EXIT);
                }
            });
            panel.setVisibility(View.GONE);
            root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            pager.setEdgeListener(new Pager.EdgeListener() {
                @Override
                public boolean onPull(float px) {
                    return pullPanel(px);
                }

                @Override
                public void onRelease(float v) {
                    releasePanel(v);
                }

                @Override
                public void onPullBeforeFirst() {
                    openPanel();
                }
            });
        }

        buildDrawer();
        root.addView(drawer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        buildDropBar();
    }

    // ---------- sfondo fermo o che segue le pagine ----------

    /** Lo sfondo attuale è animato (un servizio di sfondo), non un'immagine. */
    private boolean liveWall;

    /**
     * Un'immagine resta ferma al centro mentre si cambia pagina, a meno che l'utente non scelga
     * di farla scorrere. Uno sfondo animato sa sempre a che punto delle pagine si è, per la sua parallasse.
     */
    private void wallpaperOffset(float pos) {
        try {
            android.os.IBinder tok = getWindow().getDecorView().getWindowToken();
            if (tok == null) return;
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(this);
            if (liveWall || prefs.getBoolean("wallScroll", false)) {
                int n = Math.max(2, pager.getChildCount());
                wm.setWallpaperOffsetSteps(1f / (n - 1), 1f);
                wm.setWallpaperOffsets(tok, pos, 0.5f);
            } else {
                // un passo valido (non zero) e la posizione al centro: alcune versioni di Android con passo zero
                // mostrano il bordo sinistro dell'immagine
                wm.setWallpaperOffsetSteps(1f, 1f);
                wm.setWallpaperOffsets(tok, 0.5f, 0.5f);
            }
        } catch (Exception ignored) {
        }
    }

    // ---------- barra di ricerca in basso, come sui Pixel ----------

    private String searchBarMode() {
        String m = prefs.getString("searchBar", "all");
        return "first".equals(m) || "off".equals(m) ? m : "all";
    }

    private String searchBarLabel() {
        switch (searchBarMode()) {
            case "first": return T.t("In basso, solo sulla prima pagina");
            case "off": return T.t("Nascosta");
            default: return T.t("In basso, su tutte le pagine");
        }
    }

    private void chooseSearchBar() {
        choose(T.t("Barra di ricerca"),
                new String[]{T.t("In basso, su tutte le pagine"), T.t("In basso, solo sulla prima pagina"), T.t("Nascosta")},
                new String[]{"all", "first", "off"}, "searchBar", searchBarMode());
    }

    /** Si vede su tutte le pagine, solo sulla prima o mai, secondo l'impostazione. */
    private void updateSearchBar(int page) {
        if (searchBar == null) return;
        String m = searchBarMode();
        searchBar.setVisibility("off".equals(m) || ("first".equals(m) && page != 0) ? View.GONE : View.VISIBLE);
    }

    /** Pillola con la lente a sinistra e il microfono a destra: un tocco apre la ricerca universale. */
    private LinearLayout buildSearchBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(18), 0, px(6), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(th.glassUi ? Theme.alpha(0xFF000000 | th.surfaceHigh, 0.62f)
                : th.wall ? Theme.alpha(0xFF000000 | th.surfaceHigh, 0.94f) : th.surfaceHigh);
        bg.setCornerRadius(px(26));
        bar.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), bg, null));
        bar.setContentDescription(T.t("Cerca app, contatti, impostazioni e web"));
        bar.setOnClickListener(v -> openDrawer(true));
        if (prefs.getBoolean("tiltLight", true)) {
            bar.setForeground(new TiltLight.Glow(px(26), th.light ? 70 : 45));
            TiltLight.get().attach(bar);
        }

        ImageView lens = new ImageView(this);
        lens.setImageBitmap(symbolBitmap(Symbols.of(Draw.SEARCH), px(24), th.accent));
        bar.addView(lens, new LinearLayout.LayoutParams(px(24), px(24)));

        TextView hint = new TextView(this);
        hint.setText(T.t("Cerca"));
        hint.setTextColor(th.sub);
        hint.setTypeface(th.bodyFace);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        hint.setPadding(px(14), 0, 0, 0);
        bar.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView mic = new ImageView(this);
        mic.setImageBitmap(symbolBitmap(Symbols.MIC, px(24), th.onTile));
        mic.setScaleType(ImageView.ScaleType.CENTER);
        mic.setContentDescription(T.t("Ricerca vocale"));
        GradientDrawable micBg = new GradientDrawable();
        micBg.setShape(GradientDrawable.OVAL);
        micBg.setColor(0);
        mic.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.16f)), null, micBg));
        mic.setOnClickListener(v -> voiceSearch());
        bar.addView(mic, new LinearLayout.LayoutParams(px(44), px(44)));
        return bar;
    }

    private Bitmap symbolBitmap(int codepoint, int size, int color) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Symbols.draw(new Canvas(b), codepoint, size / 2f, size / 2f, size, new Paint(Paint.ANTI_ALIAS_FLAG), color, false);
        return b;
    }

    /** Ricerca vocale con l'assistente o l'app di ricerca del telefono. */
    private void voiceSearch() {
        Intent[] tries = {
                new Intent(android.speech.RecognizerIntent.ACTION_VOICE_SEARCH_HANDS_FREE),
                new Intent(Intent.ACTION_VOICE_COMMAND),
                new Intent(android.speech.RecognizerIntent.ACTION_WEB_SEARCH)
        };
        for (Intent i : tries) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        toast(T.t("Ricerca vocale non disponibile"));
    }

    private void applyWindow() {
        me = new java.lang.ref.WeakReference<>(this);
        applyStatus(); // nascosta riappare scorrendo dal bordo in alto
        if (th.wall) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            root.setBackgroundColor(wallScrim());
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new ColorDrawable(th.bg));
            root.setBackgroundColor(th.bg);
        }
        // Barre trasparenti: sotto si vede il colore del tema o lo sfondo
        SystemBars.edgeToEdge(getWindow(), th.darkIcons);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int[] r = SystemBars.read(in);
            r[1] = topInset(in, r[1]);
            noScrim = coversTop();
            if (th.wall) scrim.set(noScrim ? 0 : r[1], r[3], th.light ? 0x99FFFFFF : 0x80000000);
            homeBox.setPadding(r[0], r[1] + px(8), r[2], r[3] + px(6));
            drawer.setPadding(px(16) + r[0], Math.max(r[1] + px(20), drawerOpen ? drawer.getPaddingTop() : 0), px(16) + r[2], r[7]);
            grid.setPadding(0, 0, 0, px(24) + (r[7] > 0 ? 0 : r[3]));
            secView.setPadding(0, 0, 0, r[7] > 0 ? 0 : r[3]);
            secView.setEdgeGuard(r[4], r[5]);
            int pageTop = Math.max(r[1], Isola.barBottom());
            if (panel != null) panel.setInsets(pageTop, Math.max(r[3], r[7]));
            if (settings != null) settings.setInsets(pageTop, r[3]);
            gestureBottom = r[6];
            insTop = r[1];
            insBottom = Math.max(r[3], r[7]);
            if (onboarding != null) onboarding.setInsets(insTop, insBottom);
            dropBar.setPadding(0, r[1] + px(8), 0, px(8));
            pager.setEdgeGuard(r[4], r[5]);
            return in;
        });
        root.requestApplyInsets();
    }

    private void buildDrawer() {
        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(screenBg("drawerBgL"));
        drawer.setPadding(px(16), px(28), px(16), 0);
        drawer.setVisibility(View.GONE);
        drawer.setClickable(true);

        search = new EditText(this);
        search.setHint(T.t("Cerca"));
        search.setHintTextColor(th.sub);
        search.setTextColor(th.onTile);
        search.setTypeface(th.bodyFace);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_GO);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(th.tile);
        sb.setCornerRadius(px(26));
        search.setBackground(sb);
        search.setPadding(px(20), px(13), px(20), px(13));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { grid.setQuery(s.toString()); }
        });
        search.setOnEditorActionListener((v, actionId, ev) -> grid.openFirst());
        searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView closeSearch = new ImageView(this);
        closeSearch.setImageBitmap(SectionIcons.bitmap(SectionIcons.CLOSE, px(44), th.onTile, th.accent,
                Theme.alpha(th.onTile, th.light ? 0.08f : 0.12f)));
        closeSearch.setPadding(px(4), px(4), px(4), px(4));
        closeSearch.setContentDescription(T.t("Chiudi la ricerca"));
        closeSearch.setOnClickListener(v -> exitSearch());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(px(48), px(48));
        cl.leftMargin = px(8);
        searchRow.addView(closeSearch, cl);
        searchRow.setVisibility(View.GONE);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = px(16);
        slp.bottomMargin = px(16);
        // uso a una mano: campo di ricerca in basso (sopra la tastiera) e risultati che partono dal basso
        final boolean oneHand = prefs.getBoolean("oneHand", false);
        if (!oneHand) drawer.addView(searchRow, slp);

        grid = new UniversalSearch(this, this);
        grid.setPadding(0, 0, 0, px(oneHand ? 8 : 24));
        grid.setVisibility(View.GONE);
        if (oneHand) grid.setBottomAligned();
        drawer.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (oneHand) drawer.addView(searchRow, slp);

        // sezioni del cassetto
        sections = new Sections(prefs);
        secView = new AppSections(this, this);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        // a una mano le app partono più in basso, dove arriva il pollice
        if (oneHand) sl.topMargin = Math.round(getResources().getDisplayMetrics().heightPixels * 0.22f);
        drawer.addView(secView, sl);
    }

    // ---------- cassetto a sezioni ----------

    private boolean drawerFree() {
        return "free".equals(prefs.getString("drawerOrder", "alpha"));
    }

    /** Rilegge l'aspetto del cassetto dalle impostazioni. */
    private void readDrawerLook() {
        DrawerLook d = DrawerLook.now = DrawerLook.read(prefs);
        AppSections.COLS = d.cols;
        AppSections.ICON = d.icon;
        AppSections.NAMES = d.names;
        FolderLook.base = FolderLook.parse(prefs.getString("folderLook", ""));
    }

    @Override
    public void openSectionApps(String title, List<String> keys, View from) {
        int how = DrawerLook.now.open;
        if (how == DrawerLook.ZOOM || how == DrawerLook.FULL) {
            FolderPopup.show(this, th, from, title, keys, new FolderPopup.Host() {
                @Override public Bitmap icon(String key, int size) { return iconFor(key, size); }
                @Override public String label(String key) { return labelFor(key); }
                @Override public boolean isNew(String key) { return isNewApp(key); }
                @Override public void open(String key, View icon) { launchKey(key, null); }
                @Override public void longPress(String key) {
                    AppEntry a = appsByKey.get(key);
                    if (a != null) showAppMenu(a, null);
                }
                @Override public void rename() {}
                @Override public void addApps() {}
                @Override public boolean editable() { return false; }
                @Override public int where() { return how == DrawerLook.FULL ? FolderLook.FULL : FolderLook.CENTER; }
            });
            return;
        }
        Sheet.grid(this, th, title, keys.size(), i -> iconFor(keys.get(i), px(54)), i -> labelFor(keys.get(i)),
                i -> launchKey(keys.get(i), null), i -> {
                    AppEntry a = appsByKey.get(keys.get(i));
                    if (a != null) showAppMenu(a, null);
                },
                T.t("Tocca per aprire · tieni premuta per le opzioni"));
    }

    /** Elenco app cambiato (installazioni, app nascoste, icone): riallinea ricerca e sezioni. */
    private void refreshDrawer() {
        if (searchMode) grid.setQuery(search.getText().toString());
        AppClassifier.refreshRoles(this); // ruoli delle app (browser, telefono, fotocamera…) per smistare le nuove
        if (sections != null && sections.sync(allApps)) sections.save();
        drawerDirty = true;
        if (drawerOpen) rebuildDrawer();
        else ui.post(() -> {
            // pronto prima dell'apertura: niente scatti al primo fotogramma
            if (drawerDirty && !drawerOpen) rebuildDrawer();
        });
    }

    private void rebuildDrawer() {
        syncShapes();
        if (secView == null) return;
        drawerDirty = false;
        secView.setModel(sections, !drawerFree(), prefs.getBoolean("drawerAll", true), DrawerLook.now.style);
        secView.rebuild();
    }

    private void saveSections(int page) {
        sections.save();
        rebuildDrawer();
        secView.setPageNow(page);
    }

    private void enterSearch() {
        searchMode = true;
        secView.setVisibility(View.GONE);
        searchRow.setVisibility(View.VISIBLE);
        grid.setVisibility(View.VISIBLE);
        searchRow.setAlpha(0f);
        grid.setAlpha(0f);
        searchRow.animate().alpha(1f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).start();
        grid.animate().alpha(1f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).withLayer().start();
        grid.prepare();
        search.setText("");
        grid.setQuery("");
        grid.scrollTo(0, 0);
        ui.postDelayed(() -> {
            search.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT);
        }, 150);
    }

    private void exitSearch() {
        searchMode = false;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        boolean was = searchRow.getVisibility() == View.VISIBLE;
        searchRow.setVisibility(View.GONE);
        grid.setVisibility(View.GONE);
        secView.setVisibility(View.VISIBLE);
        if (was && drawerOpen) {
            secView.setAlpha(0f);
            secView.animate().alpha(1f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).withLayer().start();
        } else secView.setAlpha(1f);
    }

    @Override
    public Theme theme() {
        return th;
    }

    @Override
    public boolean isNewApp(String key) {
        if (key == null || !prefs.getBoolean("newDot", true)) return false;
        AppEntry a = appsByKey.get(key);
        if (a == null) return false;
        String pkg = a.component.getPackageName() + "@";
        long now = System.currentTimeMillis();
        for (String s : prefs.getStringSet("newApps", Collections.emptySet())) {
            if (!s.startsWith(pkg)) continue;
            try {
                return now - Long.parseLong(s.substring(pkg.length())) < 7L * 86400000L;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return false;
    }

    /** Ricorda un'app appena installata (non gli aggiornamenti): il punto resta finché non la apri, al massimo una settimana. */
    private void markNewApp(String pkg) {
        if (pkg == null || pkg.equals(getPackageName())) return;
        Set<String> set = new HashSet<>();
        long now = System.currentTimeMillis();
        for (String s : prefs.getStringSet("newApps", Collections.emptySet())) {
            int at = s.lastIndexOf('@');
            try {
                if (at > 0 && !s.startsWith(pkg + "@") && now - Long.parseLong(s.substring(at + 1)) < 7L * 86400000L) set.add(s);
            } catch (NumberFormatException ignored) {
            }
        }
        set.add(pkg + "@" + now);
        prefs.edit().putStringSet("newApps", set).apply();
    }

    private boolean clearNewApp(String pkg) {
        Set<String> old = prefs.getStringSet("newApps", Collections.emptySet());
        Set<String> set = new HashSet<>();
        for (String s : old) if (!s.startsWith(pkg + "@")) set.add(s);
        if (set.size() == old.size()) return false;
        prefs.edit().putStringSet("newApps", set).apply();
        return true;
    }

    /** Velo sopra lo sfondo del telefono: più scuro con il tema scuro, se l'utente lo vuole. */
    private int wallScrim() {
        return !th.light && prefs.getBoolean("wallDim", false) ? 0x73000000 : th.scrim;
    }

    /** Nome proposto per una cartella nuova: la sezione comune delle sue app, se ne hanno una. */
    private String folderNameFor(List<String> keys) {
        String cat = null;
        for (String k : keys) {
            AppEntry a = appsByKey.get(k);
            if (a == null) return T.t("Cartella");
            String c = AppClassifier.classify(a).cat;
            if (c == null || "misc".equals(c) || (cat != null && !cat.equals(c))) return T.t("Cartella");
            cat = c;
        }
        if (cat != null) {
            for (Sections.Section s : sections.list) if (cat.equals(s.cat)) return T.t(s.name);
        }
        return T.t("Cartella");
    }

    public int badge(String key) {
        if (key == null || !prefs.getBoolean("badges", true) || !DotNotifications.active()) return 0;
        AppEntry a = appsByKey.get(key);
        return a == null ? 0 : DotNotifications.count(a.component.getPackageName());
    }

    @Override
    public void onNotificationsChanged() {
        if (destroyed) return;
        if (panel != null) panel.refreshInbox();
        refreshAppViews();
        buildDock();
        if (secView != null) secView.updateBadges();
        refreshTiles("smartspace"); // attività in corso in At a Glance
        autoStacks();
    }

    private boolean wasPlaying;

    @Override
    public void onMediaChanged() {
        if (destroyed) return;
        refreshTiles("media");
        // pila "intelligente": quando parte la musica si mostra il widget della musica
        boolean began = DotNotifications.mPlaying && !wasPlaying;
        wasPlaying = DotNotifications.mPlaying;
        if (began) {
            for (Item st : items) {
                if (!st.isStack() || !(st.view instanceof StackTile)) continue;
                List<Item> kids = st.kids();
                for (int i = 0; i < kids.size(); i++) {
                    if ("media".equals(kids.get(i).type) && st.current != i) ((StackTile) st.view).show(i, 1);
                }
            }
        }
    }

    @Override
    public Set<String> hiddenKeys() {
        return hidden();
    }

    @Override
    public boolean hiddenSearch() {
        return prefs.getBoolean("hiddenSearch", false);
    }

    @Override
    public boolean hiddenOpen() {
        return !prefs.getBoolean("hiddenLock", false) || System.currentTimeMillis() < authUntil;
    }

    @Override
    public void unlockHidden(Runnable ok) {
        withAuth(ok);
    }

    @Override
    public List<AppEntry> apps() {
        return allApps;
    }

    @Override
    public void launchKey(String key, View v) {
        launch(appsByKey.get(key), v);
    }

    @Override
    public void appLongPress(String key, View icon) {
        beginDrag(SRC_DRAWER, null, key, icon);
    }

    @Override
    public void search() {
        enterSearch();
    }

    @Override
    public void openBrowser() {
        Intent i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER);
        try {
            startActivity(i);
        } catch (Exception e) {
            safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")));
        }
    }

    private AppEntry storeApp(boolean fdroid) {
        String[] pk = fdroid
                ? new String[]{"org.fdroid.fdroid", "org.fdroid.basic", "com.looker.droidify", "com.machiav3lli.fdroid"}
                : new String[]{"com.android.vending"};
        for (String p : pk) {
            for (AppEntry a : allApps) if (a.component.getPackageName().equals(p)) return a;
        }
        return null;
    }

    @Override
    public void openStore(boolean fdroid) {
        AppEntry a = storeApp(fdroid);
        if (a == null) toast(fdroid ? T.t("F-Droid non è installato") : T.t("Play Store non disponibile"));
        else launch(a, null);
    }

    @Override
    public Bitmap storeIcon(boolean fdroid, int size) {
        AppEntry a = storeApp(fdroid);
        return a == null ? null : iconFor(a.key, size);
    }

    @Override
    public void sectionMenu(int idx) {
        if (idx < 0 || idx >= sections.list.size()) return;
        Sections.Section s = sections.list.get(idx);
        boolean work = "work".equals(s.cat) && hasWorkProfile();
        String[] base = {T.t("Rinomina"), T.t("Cambia icona"), T.t("Sposta a sinistra"), T.t("Sposta a destra"), T.t("Nuova sezione"), T.t("Elimina sezione"),
                T.t("Forma delle icone"), T.t("Nuovo contenitore")};
        String[] opts = base;
        if (work) {
            opts = Arrays.copyOf(base, base.length + 1);
            opts[base.length] = workPaused() ? T.t("Riattiva le app di lavoro") : T.t("Metti in pausa le app di lavoro");
        }
        Sheet.list(this, th, T.t(s.name), opts, -1, w -> {
            switch (w) {
                case 7:
                    newEntry(s);
                    break;
                case 8:
                    setWorkPaused(!workPaused());
                    break;
                case 6:
                    chooseSectionShape(s);
                    break;
                case 0:
                    Sheet.input(this, th, T.t("Nome della sezione"), T.t("es. Lavoro"), s.name, n -> {
                        if (n.isEmpty()) return;
                        s.name = n;
                        saveSections(idx);
                    });
                    break;
                case 1:
                    pickSectionIcon(ic -> {
                        s.icon = ic;
                        saveSections(idx);
                    });
                    break;
                case 2:
                    if (idx > 0) {
                        sections.swap(idx, idx - 1);
                        saveSections(idx - 1);
                    }
                    break;
                case 3:
                    if (idx < sections.list.size() - 1) {
                        sections.swap(idx, idx + 1);
                        saveSections(idx + 1);
                    }
                    break;
                case 4:
                    newSection();
                    break;
                default:
                    Sheet.confirm(this, th, T.t("Elimina sezione"),
                            T.t("Le app di \"") + s.name + T.t("\" passano nella sezione Varie (o nell'ultima rimasta)."),
                            T.t("Elimina"), () -> {
                                if (sections.remove(s)) saveSections(Math.max(0, idx - 1));
                                else toast(T.t("Serve almeno una sezione"));
                            });
            }
        });
    }

    @Override
    public void allMenu() {
        String[] opts = {T.t("Nascondi \"Tutte le app\""), T.t("Nuova sezione"), T.t("Riordina le app automaticamente")};
        Sheet.list(this, th, T.t("Tutte le app"), opts, -1, w -> {
            if (w == 0) {
                prefs.edit().putBoolean("drawerAll", false).apply();
                refreshDrawer();
                toast(T.t("Si riattiva dalle impostazioni"));
            } else if (w == 1) newSection();
            else reorganizeSections();
        });
    }

    /** Spiega perché l'app è nella sua sezione; se l'aveva spostata l'utente, si può tornare alla scelta automatica. */
    private void explainSection(AppEntry a) {
        Sections.Section cur = sections.sectionOf(a.key);
        String title = cur == null ? a.label : a.label + " · " + T.t(cur.name);
        if (sections.hasRule(a.key)) {
            Sheet.confirm(this, th, title, sections.reason(a) + ". "
                    + T.t("Vuoi lasciarla scegliere alle regole automatiche?"), T.t("Scelta automatica"), () -> {
                sections.forget(a.key);
                sections.reorganize(java.util.Collections.singletonList(a));
                sections.save();
                    rebuildDrawer();
                Sections.Section now = sections.sectionOf(a.key);
                toast(a.label + " → " + (now == null ? "" : T.t(now.name)));
            });
        } else {
            Sheet.confirm(this, th, title, sections.reason(a) + ". "
                    + T.t("Se la sposti in un'altra sezione, il launcher se lo ricorda."), T.t("Sposta"), () -> moveAppToSection(a));
        }
    }

    /** Rimette le app nelle sezioni suggerite dalle regole (non tocca quelle spostate a mano né i contenitori). */
    private void reorganizeSections() {
        int manual = sections.ruleCount();
        Sheet.confirm(this, th, T.t("Riordina le app automaticamente"),
                T.t("Le app tornano nella sezione suggerita dalle regole. Restano dove sono quelle che hai spostato tu")
                        + (manual > 0 ? " (" + manual + ")" : "") + T.t(" e quelle nei contenitori."),
                T.t("Riordina"), () -> {
                    AppClassifier.refreshRoles(this);
                    int n = sections.reorganize(allApps);
                    sections.save();
                    rebuildDrawer();
                    toast(n == 0 ? T.t("Era già tutto in ordine") : n + T.t(" app spostate"));
                });
    }

    @Override
    public void newSection() {
        Sheet.input(this, th, T.t("Nuova sezione"), T.t("es. Lavoro"), "", n -> {
            if (n.isEmpty()) return;
            pickSectionIcon(ic -> {
                sections.add(n, ic);
                saveSections(sections.list.size() - 1);
                toast(T.t("Trascina le app sull'icona della nuova sezione"));
            });
        });
    }

    /** Crea sulla home una cartella con le stesse app del contenitore. */
    private void copyFolderToHome(Sections.Entry f) {
        if (f == null || !f.isFolder()) return;
        int page = pager.getCurrent();
        Item it = new Item("folder", 0, 0, 1, 1, 0, page);
        if (f.look != null) it.data = f.look.toString(); // la copia tiene anche l'aspetto
        FolderTile.set(it, f.name, new ArrayList<>(f.apps));
        closeDrawer();
        addItem(it, page, 0, 0);
        toast("\"" + f.name + T.t("\" copiato sulla home"));
    }

    /** Passa all'ordine libero tenendo l'ordine alfabetico attuale come punto di partenza. */
    private void ensureFreeOrder() {
        if (drawerFree()) return;
        sections.sortAll(this);
        prefs.edit().putString("drawerOrder", "free").apply();
        toast(T.t("Ordine libero attivato: ora puoi disporre app e contenitori"));
    }

    private void pickSectionIcon(java.util.function.Consumer<String> cb) {
        final String[][] ch = SectionIcons.CHOICES;
        final int s = px(54);
        final int circle = Theme.alpha(th.onTile, th.light ? 0.08f : 0.12f);
        Sheet.grid(this, th, T.t("Icona"), ch.length,
                i -> SectionIcons.bitmap(SectionIcons.get(ch[i][0]), s, th.onTile, th.accent, circle),
                i -> ch[i][1], i -> cb.accept(ch[i][0]), i -> cb.accept(ch[i][0]),
                T.t("Scegli l'icona della sezione"));
    }

    private void pickSection(String title, java.util.function.Consumer<Sections.Section> cb) {
        pickSection(title, null, cb);
    }

    /** Elenco delle sezioni; quella attuale è evidenziata. */
    private void pickSection(String title, Sections.Section current, java.util.function.Consumer<Sections.Section> cb) {
        String[] names = new String[sections.list.size()];
        Bitmap[] icons = new Bitmap[names.length];
        int circle = Theme.alpha(th.onTile, th.light ? 0.08f : 0.12f);
        for (int i = 0; i < names.length; i++) {
            Sections.Section s = sections.list.get(i);
            names[i] = s.name;
            icons[i] = SectionIcons.bitmap(SectionIcons.get(s.icon), px(36), th.onTile, th.accent, circle);
        }
        Sheet.list(this, th, title, names, icons, current == null ? -1 : sections.list.indexOf(current),
                w -> cb.accept(sections.list.get(w)), null);
    }

    private void moveAppToSection(AppEntry a) {
        final Sections.Section cur = sections.sectionOf(a.key);
        pickSection(T.t("Cambia sezione"), cur, s -> {
            if (s == cur) return;
            sections.moveTo(a.key, s, null, false);
            saveSections(secView.current());
            toast(a.label + " → " + s.name);
        });
    }

    @Override
    public void folderClick(Sections.Entry f, View icon) {
        openEntry(f, icon);
    }

    /** Apre un contenitore del cassetto. */
    private void openEntry(Sections.Entry f, View icon) {
        if (!f.isFolder()) return;
        final List<String> keys = new ArrayList<>();
        Set<String> hid = hidden();
        for (String k : f.apps) if (appsByKey.containsKey(k) && !hid.contains(k)) keys.add(k);
        final FolderLook lk = FolderLook.of(f.look);
        FolderPopup.show(this, th, icon, T.t(f.name), lk.sorted(keys, drawerFree(), this), new FolderPopup.Host() {
            @Override public Bitmap icon(String key, int size) { return iconFor(key, size); }
            @Override public String label(String key) { return labelFor(key); }
            @Override public boolean isNew(String key) { return isNewApp(key); }
            @Override public void open(String key, View icon) { launch(appsByKey.get(key), null); }
            @Override public void rename() { renameEntry(f); }
            @Override public void addApps() { editEntryApps(f); }
            @Override public int where() { return lk.open; }
            @Override public int color() { return lk.tint == FolderLook.TONAL ? 0 : lk.sheet(th); }
            @Override public void menu() { folderMenu(f, null); }
            @Override public void look() { folderEditor(entryRef(f)); }
            @Override public void longPress(String key) {
                AppEntry a = appsByKey.get(key);
                if (a != null) folderAppMenu(f, a);
            }
            @Override public void takeOut(String key) { takeOutOfEntry(f, key); }
            @Override public void reorder(List<String> next) {
                // le app nascoste restano nel contenitore, in fondo
                for (String k : f.apps) if (!next.contains(k)) next.add(k);
                f.apps = next;
                putLook(f, FolderLook.ORDER, FolderLook.HAND);
                saveSections(secView.current());
            }
        });
    }

    private static void putLook(Sections.Entry f, String k, Object v) {
        try {
            if (f.look == null) f.look = new JSONObject();
            f.look.put(k, v);
        } catch (Exception ignored) {
        }
    }

    private void takeOutOfEntry(Sections.Entry f, String key) {
        Sections.Section s = sections.sectionOfEntry(f);
        if (s == null) return;
        sections.moveTo(key, s, f, true);
        saveSections(secView.current());
        toast(labelFor(key) + T.t(" tolta dal contenitore"));
    }

    private void renameEntry(Sections.Entry f) {
        Sheet.input(this, th, T.t("Nome del contenitore"), T.t("es. Social"), T.t(f.name), n -> {
            f.name = n.isEmpty() ? "Contenitore" : n;
            saveSections(secView.current());
        });
    }

    /** Sceglie le app del contenitore: quelle nuove arrivano dalle altre sezioni, quelle tolte tornano accanto. */
    private void editEntryApps(Sections.Entry f) {
        if (!f.isFolder()) return;
        final List<String> cur = new ArrayList<>(f.apps);
        final Set<String> pkgs = new HashSet<>();
        for (String k : cur) pkgs.add(Sections.pkgOf(k));
        pickApps(T.t("App nel contenitore"), pkgs, sel -> {
            Sections.Section s = sections.sectionOfEntry(f);
            if (s == null || !f.isFolder()) return;
            boolean any = false;
            for (AppEntry a : allApps) {
                String p = a.component.getPackageName();
                if (!sel.contains(p) || pkgs.contains(p) || f.apps.contains(a.key)) continue;
                pkgs.add(p);
                sections.removeKey(a.key);
                sections.remember(a.key, s);
                f.apps.add(a.key);
                any = true;
            }
            for (String k : cur) {
                if (sel.contains(Sections.pkgOf(k))) continue;
                sections.moveTo(k, s, f, true);
                any = true;
            }
            if (any) saveSections(secView.current());
        });
    }

    /** Nuovo contenitore: si scelgono le app, poi il nome. */
    private void newEntry(Sections.Section s) {
        pickApps(T.t("Nuovo contenitore"), new HashSet<>(), sel -> {
            final List<String> keys = new ArrayList<>();
            Set<String> done = new HashSet<>();
            for (AppEntry a : allApps) if (sel.contains(a.component.getPackageName()) && done.add(a.component.getPackageName())) keys.add(a.key);
            if (keys.isEmpty()) return;
            if (keys.size() == 1) {
                toast(T.t("Servono almeno due app"));
                return;
            }
            Sheet.input(this, th, T.t("Nome del contenitore"), T.t("es. Social"), "", n -> {
                Sections.Entry e = new Sections.Entry();
                e.name = n.isEmpty() ? "Contenitore" : n;
                e.apps = keys;
                for (String k : keys) {
                    sections.removeKey(k);
                    sections.remember(k, s);
                }
                s.entries.add(e);
                saveSections(secView.current());
            });
        });
    }

    private void folderAppMenu(Sections.Entry f, AppEntry a) {
        String[] opts = {T.t("Togli dal contenitore"), T.t("Cambia sezione"), T.t("Aggiungi alla home"), T.t("Info app"), T.t("Disinstalla")};
        Sheet.list(this, th, a.label, opts, -1, w -> {
            switch (w) {
                case 0: takeOutOfEntry(f, a.key); break;
                case 1: moveAppToSection(a); break;
                case 2:
                    closeDrawer();
                    addAppToHome(a, pager.getCurrent(), 0, 0);
                    break;
                case 3: appInfo(a); break;
                default: uninstall(a);
            }
        });
    }

    @Override
    public void folderDrag(Sections.Entry f, View icon) {
        dragEntry = f;
        beginDrag(SRC_DFOLDER, null, null, icon);
        if (dragSrc != SRC_DFOLDER) dragEntry = null;
    }

    @Override
    public void folderLongPress(Sections.Entry f) {
        folderMenu(f, null);
    }

    private Bitmap menuIcon(String[] icon) {
        return SectionIcons.bitmap(icon, px(26), th.onTile, th.accent, 0);
    }

    private Dialog folderMenu(Sections.Entry f, View icon) {
        final List<String> names = new ArrayList<>();
        final List<Bitmap> icons = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        names.add(T.t("Apri il contenitore"));
        icons.add(menuIcon(SectionIcons.GRID));
        acts.add(() -> openEntry(f, icon));
        names.add(T.t("Rinomina"));
        icons.add(menuIcon(SectionIcons.FONT));
        acts.add(() -> renameEntry(f));
        names.add(T.t("Aspetto e apertura"));
        icons.add(menuIcon(SectionIcons.PALETTE));
        acts.add(() -> folderEditor(entryRef(f)));
        names.add(T.t("Aggiungi o togli app"));
        icons.add(menuIcon(SectionIcons.PLUS));
        acts.add(() -> editEntryApps(f));
        names.add(T.t("Cambia sezione"));
        icons.add(menuIcon(SectionIcons.PAGES));
        acts.add(() -> {
            final Sections.Section from = sections.sectionOfEntry(f);
            pickSection(T.t("Cambia sezione"), from, to -> {
                if (from != null) sections.moveEntry(f, from, to);
                saveSections(secView.current());
            });
        });
        names.add(T.t("Copia sulla home"));
        icons.add(menuIcon(SectionIcons.HOME));
        acts.add(() -> copyFolderToHome(f));
        names.add(T.t("Sciogli contenitore"));
        icons.add(menuIcon(SectionIcons.CLOSE));
        acts.add(() -> {
            Sections.Section s = sections.sectionOfEntry(f);
            if (s == null) return;
            sections.dissolve(s, f);
            saveSections(secView.current());
        });
        return Sheet.list(this, th, T.t(f.name), names.toArray(new String[0]), icons.toArray(new Bitmap[0]), -1, w -> acts.get(w).run(), null);
    }

    // ---------- aspetto dei contenitori e delle cartelle ----------

    /** Ciò che l'editor modifica: un contenitore del cassetto, una cartella della home o l'aspetto generale. */
    private interface FolderRef {
        JSONObject data();
        void save(JSONObject o);
        List<String> apps();
        String title();
        /** 0 cassetto, 1 home, 2 aspetto generale. */
        int kind();
    }

    private FolderRef entryRef(Sections.Entry f) {
        return new FolderRef() {
            @Override public JSONObject data() { return f.look == null ? new JSONObject() : f.look; }
            @Override public void save(JSONObject o) {
                f.look = o.length() == 0 ? null : o;
                saveSections(secView.current());
            }
            @Override public List<String> apps() { return f.isFolder() ? f.apps : new ArrayList<>(); }
            @Override public String title() { return T.t(f.name); }
            @Override public int kind() { return 0; }
        };
    }

    private FolderRef itemRef(Item it) {
        return new FolderRef() {
            @Override public JSONObject data() { return FolderLook.parse(it.data); }
            @Override public void save(JSONObject o) {
                it.data = o.toString();
                saveLayout();
                if (it.view != null) it.view.invalidate();
            }
            @Override public List<String> apps() { return FolderTile.apps(it); }
            @Override public String title() { return FolderTile.name(it); }
            @Override public int kind() { return 1; }
        };
    }

    private FolderRef baseRef() {
        return new FolderRef() {
            @Override public JSONObject data() { return FolderLook.parse(prefs.getString("folderLook", "")); }
            @Override public void save(JSONObject o) {
                prefs.edit().putString("folderLook", o.toString()).apply();
                foldersChanged();
            }
            @Override public List<String> apps() {
                List<String> l = new ArrayList<>();
                for (AppEntry a : allApps) if (l.size() < 9) l.add(a.key);
                return l;
            }
            @Override public String title() { return T.t("Aspetto dei contenitori"); }
            @Override public int kind() { return 2; }
        };
    }

    private void foldersChanged() {
        FolderLook.base = FolderLook.parse(prefs.getString("folderLook", ""));
        for (Item it : items) if ("folder".equals(it.type) && it.view != null) it.view.invalidate();
        rebuildDrawer();
    }

    /** Porta l'aspetto scelto a tutti: diventa quello generale e i singoli perdono le loro scelte (non la copertina). */
    private void lookForAll(JSONObject from) {
        JSONObject b = new JSONObject();
        FolderLook now = FolderLook.of(from);
        try {
            b.put(FolderLook.VIEW, now.view).put(FolderLook.SHAPE, now.shape).put(FolderLook.TINT, now.tint).put(FolderLook.SIZE, now.size)
                    .put(FolderLook.OPEN, now.open).put(FolderLook.ORDER, FolderLook.of(new JSONObject()).order).put(FolderLook.ICON, now.icon);
        } catch (Exception ignored) {
        }
        prefs.edit().putString("folderLook", b.toString()).apply();
        for (Sections.Section s : sections.list) for (Sections.Entry e : s.entries) if (e.look != null) dropLook(e.look);
        sections.save();
        for (Item it : items) {
            if (!"folder".equals(it.type)) continue;
            JSONObject o = FolderLook.parse(it.data);
            dropLook(o);
            it.data = o.toString();
        }
        saveLayout();
        foldersChanged();
        toast(T.t("Aspetto applicato a tutti i contenitori"));
    }

    /** Il simbolo e l'ordine deciso a mano restano del singolo contenitore. */
    private static void dropLook(JSONObject o) {
        for (String k : FolderLook.KEYS) if (!k.equals(FolderLook.ICON) && !k.equals(FolderLook.ORDER)) o.remove(k);
    }

    private void folderEditor(FolderRef ref) {
        final JSONObject o = FolderLook.parse(ref.data().toString());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, px(12));
        final FrameLayout stage = new FrameLayout(this);
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, th.light
                ? new int[]{th.palette.tone(Palette.A1, 95), th.palette.tone(Palette.A3, 95)}
                : new int[]{th.palette.tone(Palette.A1, 20), th.palette.tone(Palette.A3, 14)});
        back.setCornerRadius(px(28));
        stage.setBackground(back);
        box.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(168)));
        LinearLayout strips = new LinearLayout(this);
        strips.setOrientation(LinearLayout.VERTICAL);
        box.addView(strips);
        final List<Runnable> marks = new ArrayList<>();
        final Dialog[] d = new Dialog[1];
        final Runnable[] fill = new Runnable[1];
        final Runnable show = () -> {
            // anteprima vera, con le app e la misura scelte
            stage.removeAllViews();
            FolderLook lk = FolderLook.of(o);
            int size = ref.kind() == 1 ? FolderLook.NORMAL : lk.size;
            Item it = new Item("folder", 0, 0, size == FolderLook.BIG ? 2 : size == FolderLook.BAND ? 4 : 1, size == FolderLook.BIG ? 2 : 1, 0, 0);
            it.data = o.toString();
            FolderTile.set(it, ref.title(), lk.sorted(ref.apps(), ref.kind() == 1 || drawerFree(), this));
            FolderTile ft = new FolderTile(this, it, this, th);
            ft.drawer = ref.kind() != 1;
            stage.addView(ft, new FrameLayout.LayoutParams(px(size == FolderLook.BAND ? 296 : size == FolderLook.BIG ? 136 : 104),
                    px(size == FolderLook.BAND ? 84 : size == FolderLook.BIG ? 136 : 104), Gravity.CENTER));
            ft.setScaleX(0.9f);
            ft.setScaleY(0.9f);
            ft.animate().scaleX(1f).scaleY(1f).setDuration(Motion.POP).setInterpolator(Motion.pop()).start();
        };
        final Runnable changed = () -> {
            ref.save(FolderLook.parse(o.toString()));
            show.run();
            for (Runnable m : marks) m.run();
        };
        final Runnable refill = () -> {
            changed.run();
            fill[0].run();
        };
        fill[0] = () -> {
            strips.removeAllViews();
            marks.clear();
            FolderLook lk = FolderLook.of(o);
            boolean cover = ref.kind() != 2 && !o.optString("c", "").isEmpty();
            LinearLayout r = strip(strips, T.t("A prima vista"));
            String[] vn = FolderLook.viewNames();
            for (int i = 0; i < vn.length; i++) {
                final int v = i;
                stripChip(r, vn[i], null, () -> o.optString("c", "").isEmpty() && FolderLook.of(o).view == v, marks, () -> {
                    o.remove("c");
                    o.remove("co");
                    setLook(o, FolderLook.VIEW, v);
                    refill.run();
                });
            }
            if (ref.kind() != 2 && !ref.apps().isEmpty()) stripChip(r, T.t("Copertina con un'app"), null, () -> !o.optString("c", "").isEmpty(), marks, () -> {
                if (o.optString("c", "").isEmpty()) setLook(o, "c", ref.apps().get(0));
                refill.run();
            });
            if (cover) {
                r = strip(strips, T.t("App di copertina"));
                for (String k : ref.apps()) stripDot(r, iconFor(k, px(36)), labelFor(k), () -> k.equals(o.optString("c", "")), marks, () -> {
                    setLook(o, "c", k);
                    changed.run();
                });
                r = strip(strips, T.t("Al tocco"));
                stripChip(r, T.t("Apre il contenitore"), null, () -> !o.optBoolean("co", false), marks, () -> {
                    o.remove("co");
                    changed.run();
                });
                stripChip(r, T.t("Apre l'app"), null, () -> o.optBoolean("co", false), marks, () -> {
                    setLook(o, "co", true);
                    changed.run();
                    toast(ref.kind() == 1 ? T.t("Per aprire la cartella scorri in su sull'icona") : T.t("Per aprire il contenitore tienilo premuto"));
                });
            } else if (lk.view == FolderLook.SYMBOL) {
                r = strip(strips, T.t("Simbolo"));
                for (String[] ch : SectionIcons.CHOICES) {
                    final String id = ch[0];
                    stripDot(r, SectionIcons.bitmap(SectionIcons.get(id), px(36), th.onTile, th.accent, 0), ch[1], () -> id.equals(FolderLook.of(o).icon), marks, () -> {
                        setLook(o, FolderLook.ICON, id);
                        changed.run();
                    });
                }
            }
            r = strip(strips, T.t("Forma"));
            for (int i = Shapes.AUTO; i < Shapes.COUNT; i++) {
                final int v = i;
                if (i == Shapes.AUTO) stripChip(r, T.t("Automatica"), null, () -> FolderLook.of(o).shape == v, marks, () -> {
                    setLook(o, FolderLook.SHAPE, v);
                    changed.run();
                });
                else stripDot(r, Shapes.sample(i, px(36), th.accent), Shapes.name(i), () -> FolderLook.of(o).shape == v, marks, () -> {
                    setLook(o, FolderLook.SHAPE, v);
                    changed.run();
                });
            }
            r = strip(strips, T.t("Colore"));
            String[] tn = {ref.kind() == 1 ? T.t("Come i widget") : T.t("Tonale"), T.t("Primario"), T.t("Secondario"), T.t("Terziario"), T.t("Trasparente"), T.t("Solo il bordo"), T.t("Accento")};
            for (int v : new int[]{FolderLook.TONAL, FolderLook.PRIMARY, FolderLook.SECONDARY, FolderLook.TERTIARY, FolderLook.ACCENT, FolderLook.OUTLINE, FolderLook.CLEAR}) {
                Runnable tap = () -> {
                    setLook(o, FolderLook.TINT, v);
                    changed.run();
                };
                JSONObject t = new JSONObject();
                setLook(t, FolderLook.TINT, v);
                int c = FolderLook.of(t).color(th);
                if (c == 0 || v == FolderLook.TONAL) stripChip(r, tn[v], null, () -> FolderLook.of(o).tint == v, marks, tap);
                else stripDot(r, colorDot(c), tn[v], () -> FolderLook.of(o).tint == v, marks, tap);
            }
            if (ref.kind() != 1) lookStrip(strips, T.t("Misura nelle sezioni"), o, FolderLook.SIZE, new String[]{T.t("Normale"), T.t("Grande: app toccabili"), T.t("Fascia a tutta larghezza")}, marks, changed);
            lookStrip(strips, T.t("Si apre"), o, FolderLook.OPEN, new String[]{T.t("Al centro, dall'icona"), T.t("Dal basso"), T.t("A tutto schermo")}, marks, changed);
            if (ref.kind() != 1) lookStrip(strips, T.t("Ordine delle app"), o, FolderLook.ORDER, new String[]{T.t("Come il cassetto"), T.t("A mano"), T.t("Più usate")}, marks, changed);
            r = strip(strips, T.t("Altro"));
            if (ref.kind() == 2) stripChip(r, T.t("Ripristina"), null, () -> false, marks, () -> {
                FolderLook.clear(o);
                refill.run();
            });
            else {
                stripChip(r, T.t("Applica a tutti"), null, () -> false, marks, () -> {
                    if (d[0] != null) d[0].dismiss();
                    lookForAll(o);
                });
                if (FolderLook.own(o)) stripChip(r, T.t("Torna all'aspetto generale"), null, () -> false, marks, () -> {
                    FolderLook.clear(o);
                    refill.run();
                });
            }
        };
        show.run();
        fill[0].run();
        d[0] = Sheet.custom(this, th, ref.title(), box);
    }

    private static void setLook(JSONObject o, String k, Object v) {
        try {
            o.put(k, v);
        } catch (Exception ignored) {
        }
    }

    private void lookStrip(LinearLayout box, String title, JSONObject o, String key, String[] names, List<Runnable> marks, Runnable changed) {
        LinearLayout r = strip(box, title);
        for (int i = 0; i < names.length; i++) {
            final int v = i;
            stripChip(r, names[i], null, () -> {
                FolderLook l = FolderLook.of(o);
                return v == (key.equals(FolderLook.SIZE) ? l.size : key.equals(FolderLook.OPEN) ? l.open : l.order);
            }, marks, () -> {
                setLook(o, key, v);
                changed.run();
            });
        }
    }

    // ---------- pagina a sinistra ----------

    private boolean pullingPanel;

    /** La pagina a sinistra entra seguendo il dito, e la home arretra con lei. */
    private boolean pullPanel(float px) {
        if (panel == null || panelOpen || drawerOpen || Motion.menu != 0) return false;
        float W = Math.max(1, root.getWidth()), p = Math.min(1f, px / W);
        if (!pullingPanel) {
            pullingPanel = true;
            underBar(panel);
            Move.stop(panel);
            Move.stop(homeBox);
            menuRest(panel);
            panel.setVisibility(View.VISIBLE);
            homeBox.setVisibility(View.VISIBLE);
        }
        panel.setTranslationX(-W + p * W);
        homeBox.setTranslationX(W * 0.18f * p);
        homeBox.setAlpha(1f - (seeThrough() ? 1f : 0.6f) * p);
        homeBox.setScaleX(1f - 0.03f * p);
        homeBox.setScaleY(1f - 0.03f * p);
        return true;
    }

    private void releasePanel(float v) {
        if (!pullingPanel) return;
        pullingPanel = false;
        float W = Math.max(1, root.getWidth()), p = 1f + panel.getTranslationX() / W, fast = px(400);
        if (v > fast || (p > 0.3f && v > -fast)) {
            panelSpeed = v;
            openPanel();
            panelSpeed = 0;
        } else {
            Move.of(panel).spring(500f, 1f).to(1f, -W, 0, 1f).velocity(Math.max(-14000f, v), 0).withLayer().out(W).withEndAction(() -> {
                if (!panelOpen && !pullingPanel) panel.setVisibility(View.GONE);
            }).start();
            restoreHome(true);
        }
    }

    private float panelSpeed;

    /** Le pagine a schermo intero cominciano sotto alla barra dell'isola, che può scendere più della barra di stato. */
    private void underBar(View page) {
        int top = Math.max(insTop, Isola.barBottom());
        if (page.getPaddingTop() != top) page.setPadding(page.getPaddingLeft(), top, page.getPaddingRight(), page.getPaddingBottom());
    }

    private void openPanel() {
        if (panel == null || panelOpen || drawerOpen) return;
        underBar(panel);
        panelOpen = true;
        if (panel.getVisibility() != View.VISIBLE) {
            menuFrom(panel, -Math.max(1, root.getWidth()), 0);
            panel.setVisibility(View.VISIBLE);
        }
        menuIn(panel).velocity(panelSpeed, 0).start();
        recedeHome(0.97f, root.getWidth() * 0.18f);
        panel.onShown();
    }

    private void closePanel() {
        if (panel == null || !panelOpen) return;
        panelOpen = false;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(panel.getWindowToken(), 0);
        menuOut(panel, -Math.max(1, root.getWidth()), 0).velocity(panel.exitSpeed, 0).withEndAction(() -> {
            if (!panelOpen) panel.setVisibility(View.GONE);
        }).start();
        if (!drawerOpen && !settingsOpen) restoreHome(true);
    }

    private void hidePanelNow() {
        if (panel == null) return;
        panelOpen = pullingPanel = false;
        Move.stop(panel);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(panel.getWindowToken(), 0);
        panel.setVisibility(View.GONE);
        menuRest(panel);
        if (!drawerOpen && !settingsOpen) restoreHome(false);
    }

    private void openDrawer(boolean keyboard) {
        if (drawerOpen) return;
        drawerOpen = true;
        int top = Math.max(insTop + px(20), Isola.barBottom() + px(8));
        if (top != drawer.getPaddingTop()) drawer.setPadding(drawer.getPaddingLeft(), top, drawer.getPaddingRight(), drawer.getPaddingBottom());
        if (drawerDirty) rebuildDrawer();
        if (keyboard) enterSearch();
        else exitSearch();
        if (drawer.getVisibility() != View.VISIBLE) {
            int en = DrawerLook.now.enter;
            withDrawerMotion(() -> menuFrom(drawer, 0, en == 1 ? Math.max(1, root.getHeight()) : px(60)));
            if (en == 1) drawer.setAlpha(1f);
            if (en == 4) drawer.setTranslationY(0);
            drawer.setVisibility(View.VISIBLE);
            if (en == 4 && !keyboard) secView.cascade();
        }
        menuIn(drawer).velocity(0, pullOut).start();
        recedeHome(0.94f, 0);
    }

    /** Esegue con il movimento scelto per il cassetto, se è diverso da quello degli altri menu. */
    private void withDrawerMotion(Runnable r) {
        int keep = Motion.menu, en = DrawerLook.now.enter;
        if (en > 0) Motion.menu = en == 2 ? 1 : en == 3 ? 2 : 0;
        r.run();
        Motion.menu = keep;
    }

    // ---------- la home arretra dietro cassetto, pagina a sinistra e impostazioni ----------


    // ---------- stile di apertura dei menu (Impostazioni → Animazioni) ----------

    /** Posizione di partenza di un pannello che sta per entrare. dx/dy = da dove arriva nello stile "scorrimento". */
    private void menuFrom(View v, float dx, float dy) {
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setTranslationX(0);
        v.setTranslationY(0);
        switch (Motion.menu) {
            case 1: // zoom
                v.setScaleX(0.9f);
                v.setScaleY(0.9f);
                v.setAlpha(0f);
                break;
            case 2: // dissolvenza
                v.setAlpha(0f);
                break;
            default: // scorrimento
                v.setTranslationX(dx);
                v.setTranslationY(dy);
                v.setAlpha(dy != 0 ? 0f : 1f);
        }
    }

    private Move menuIn(View v) {
        // withLayer: il pannello si muove come un'immagine già pronta, senza ridisegnarlo a ogni fotogramma
        // molla di Material 3 Expressive: arriva in fretta e si assesta con un accenno di rimbalzo
        return Move.of(v).spring(300f, 0.86f).to(1f, 0, 0, 1f).withLayer();
    }

    private Move menuOut(View v, float dx, float dy) {
        Move m = Move.of(v).spring(520f, 1f);
        if (dx == 0 && (v.getTranslationX() != 0 || v.getScaleX() < 1f)) {
            // spostato dal gesto indietro: prosegue da lì nella stessa direzione, senza ripassare dal centro
            return m.to(0f, v.getTranslationX() * 1.6f, 0, v.getScaleX() * 0.95f).withLayer().out(px(40));
        }
        switch (Motion.menu) {
            case 1:
                return m.to(0f, 0, 0, 0.92f).withLayer().out(px(40));
            case 2:
                return m.to(0f, 0, 0, 1f).withLayer().out(px(40));
            default:
                return m.to(dy != 0 ? 0f : 1f, dx, dy, 1f).withLayer().out(Math.abs(dx) + Math.abs(dy));
        }
    }

    private static void menuRest(View v) {
        v.setAlpha(1f);
        v.setTranslationX(0);
        v.setTranslationY(0);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

    private void recedeHome(float scale, float dx) {
        updateLiveCover(); // sfondo animato fermo mentre un pannello lo copre
        homeBox.setVisibility(View.VISIBLE);
        // withLayer: la home viene disegnata una volta in un'immagine e poi solo spostata e sfumata.
        // Senza, a ogni fotogramma la trasparenza costringe a ridisegnare tutte le tessere.
        // vetro tonale: la home sparisce e dietro al pannello resta lo sfondo sfocato (Android 12+)
        final boolean see = seeThrough();
        windowBlur(see);
        TiltLight.get().setRunning(this, false);
        Move.of(homeBox).spring(300f, 1f).fade(500f).to(see ? 0f : 0.4f, dx, 0, scale).withLayer().withEndAction(() -> {
                    // coperta del tutto: smette di disegnare (anche le animazioni dei widget)
                    if (drawerOpen || panelOpen || settingsOpen) homeBox.setVisibility(View.INVISIBLE);
                }).start();
    }

    private void restoreHome(boolean animated) {
        updateLiveCover();
        windowBlur(false);
        homeBox.post(this::updateTiltLight);
        homeBox.setVisibility(View.VISIBLE);
        if (animated) {
            Move.of(homeBox).spring(320f, 0.85f).fade(500f).to(1f, 0, 0, 1f).withLayer().start();
        } else {
            Move.stop(homeBox);
            homeBox.setAlpha(1f);
            homeBox.setScaleX(1f);
            homeBox.setScaleY(1f);
            homeBox.setTranslationX(0);
        }
        refreshTiles(null);
    }

    /** Sfoca (o smette di sfocare) ciò che sta dietro la finestra del launcher, cioè lo sfondo. Android 12+. */
    private boolean blurOn;

    /** Il sensore della luce resta acceso solo con la home in vista e libera da pannelli. */
    private void updateTiltLight() {
        boolean want = prefs.getBoolean("tiltLight", true) && homeResumed && hasWindowFocus()
                && !drawerOpen && !panelOpen && !settingsOpen;
        TiltLight.get().setRunning(this, want);
        if (searchBar != null) searchBar.invalidate();
        if (dock != null) dock.invalidate();
    }

    private void windowBlur(boolean on) {
        if (Build.VERSION.SDK_INT < 31 || on == blurOn) return;
        try {
            WindowManager wmgr = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (on && (wmgr == null || !wmgr.isCrossWindowBlurEnabled())) return;
        } catch (Exception e) {
            return;
        }
        blurOn = on;
        ui.removeCallbacks(blurStep);
        blurStep.run();
    }

    /** Quanto è sfocato adesso lo sfondo, da 0 a 4: cresce e cala in pochi passi, insieme al pannello, invece che di colpo. */
    private int blurNow;
    private final Runnable blurStep = this::stepBlur;

    private void stepBlur() {
        if (destroyed || Build.VERSION.SDK_INT < 31) return;
        int goal = blurOn ? 4 : 0;
        if (blurNow == goal) return;
        blurNow = Motion.systemOn() ? blurNow + (goal > blurNow ? 1 : -1) : goal;
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (blurNow > 0) lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            else lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lp.setBlurBehindRadius(px(10) * blurNow);
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
        if (blurNow != goal) ui.postDelayed(blurStep, 28);
    }

    private void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        withDrawerMotion(() -> menuOut(drawer, 0, DrawerLook.now.enter == 1 ? root.getHeight() * 0.6f : px(60))
                .withEndAction(() -> {
                    if (drawerOpen) return;
                    drawer.setVisibility(View.GONE);
                    exitSearch();
                }).start());
        if (!panelOpen && !settingsOpen) restoreHome(true);
    }

    private void hideDrawerNow() {
        drawerOpen = false;
        Move.stop(drawer);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        drawer.setVisibility(View.GONE);
        menuRest(drawer);
        exitSearch();
        if (!panelOpen && !settingsOpen) restoreHome(false);
    }

    private void expandQuickSettings() {
        if (Shade.show(2)) return;
        try {
            @SuppressLint("WrongConstant") // servizio nascosto di Android, voluto: non c'è un'alternativa pubblica
            Object sb = getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandSettingsPanel").invoke(sb);
        } catch (Exception e) {
            expandNotifications();
        }
    }

    // =====================================================================
    // Gesti configurabili
    // =====================================================================

    /** {chiave, nome, azione predefinita} */
    static final String[][] GESTURES = {
            {"g_up", T.t("Scorri in su"), "drawer"},
            {"g_down", T.t("Scorri in giù"), "notif"},
            {"g_dbl", T.t("Doppio tocco"), "lock"},
            {"g_two_down", T.t("Due dita in giù"), "qs"},
            {"g_two_up", T.t("Due dita in su"), "search"},
            {"g_pinch", T.t("Pizzica (avvicina le dita)"), "settings"},
            {"g_shake", T.t("Scuoti il telefono"), "none"},
    };

    private static String[] gestureIcon(String key) {
        switch (key) {
            case "g_up": return SectionIcons.SWIPE_UP;
            case "g_down": return SectionIcons.SWIPE_DOWN;
            case "g_dbl": return SectionIcons.DOUBLE_TAP;
            case "g_two_down": return SectionIcons.TWO_DOWN;
            case "g_two_up": return SectionIcons.TWO_UP;
            case "g_pinch": return SectionIcons.PINCH;
            case "g_shake": return SectionIcons.WAVE;
            default: return SectionIcons.STAR;
        }
    }

    /** {azione, nome} */
    static final String[][] ACTIONS = {
            {"none", T.t("Niente")},
            {"drawer", T.t("Apri il cassetto delle app")},
            {"search", T.t("Cerca")},
            {"notif", T.t("Notifiche")},
            {"qs", T.t("Impostazioni rapide")},
            {"lock", T.t("Blocca lo schermo")},
            {"screenshot", "Screenshot"},
            {"recents", T.t("App recenti")},
            {"power", T.t("Menu di spegnimento")},
            {"panel", T.t("Pagina a sinistra")},
            {"settings", T.t("Impostazioni del launcher")},
            {"theme", T.t("Tema successivo")},
            {"themes", T.t("Scegli un tema")},
            {"torch", T.t("Torcia")},
            {"focus", T.t("Modalità focus")},
            {"usage", T.t("Tempo di utilizzo")},
            {"app", T.t("Apri un'app…")},
    };

    private String gestureAction(String g) {
        for (String[] x : GESTURES) if (x[0].equals(g)) return prefs.getString(g, x[2]);
        return "none";
    }

    static String actionName(String a) {
        if (a.startsWith("app:")) return T.t("Apri un'app");
        for (String[] x : ACTIONS) if (x[0].equals(a)) return x[1];
        return T.t("Niente");
    }

    private String actionLabel(String a) {
        if (a.startsWith("app:")) return T.t("Apri ") + labelFor(a.substring(4));
        if (a.startsWith("widget:")) return T.t("mostra il suo widget");
        return actionName(a);
    }

    private void runGesture(String g) {
        runAction(gestureAction(g));
    }

    private void runAction(String a) {
        if (a.startsWith("widget:")) {
            try {
                showPopupWidget(Integer.parseInt(a.substring(7)));
            } catch (Exception e) {
                toast(T.t("Il widget di questa icona non è più disponibile"));
            }
            return;
        }
        if (a.startsWith("app:")) {
            AppEntry e = appsByKey.get(a.substring(4));
            if (e != null) launch(e, null);
            else toast(T.t("L'app di questo gesto non è più installata"));
            return;
        }
        switch (a) {
            case "drawer": openDrawer(false); break;
            case "search": openDrawer(true); break;
            case "notif": expandNotifications(); break;
            case "qs": expandQuickSettings(); break;
            case "panel": openPanel(); break;
            case "settings": showSettings(); break;
            case "theme": nextTheme(); break;
            case "themes": themesSheet(); break;
            case "torch": toggleTorch(); break;
            case "focus":
                if (Usage.focusOn(prefs)) {
                    stopFocus();
                    toast(T.t("Focus terminato"));
                } else focusMenu();
                break;
            case "usage": showUsage(); break;
            case "lock":
                if (Build.VERSION.SDK_INT >= 28) globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
                else toast(T.t("Bloccare lo schermo richiede Android 9 o successivo"));
                break;
            case "screenshot":
                if (Build.VERSION.SDK_INT >= 28) globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT);
                else toast(T.t("Lo screenshot richiede Android 9 o successivo"));
                break;
            case "recents": globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS); break;
            case "power": globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG); break;
            default: break;
        }
    }

    /** Azioni che passano dal servizio di accessibilità: se non è attivo si spiega come attivarlo. */
    private void globalAction(int action) {
        if (DotAccessibility.perform(action)) return;
        askAccessibility(T.t("Attiva i gesti di sistema"),
                T.t("Per bloccare lo schermo, fare screenshot o aprire le app recenti serve il servizio ")
                        + T.t("\"Gesti di You Launcher\" in Accessibilità. Non legge lo schermo e non raccoglie dati.\n\n"));
    }

    /** Spiega a cosa serve il servizio di accessibilità e apre la pagina per attivarlo. */
    private void askAccessibility(String title, String why) {
        Sheet.confirm(this, th, title, why + restrictedHint(),
                T.t("Apri Accessibilità"), () -> safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    }

    /** Android 13+ blocca alcune impostazioni per le app installate fuori dallo store: come sbloccarle. */
    private static String restrictedHint() {
        return T.t("Se Android dice che è un'impostazione con restrizioni: Impostazioni → App → You Launcher → ")
                + T.t("menu ⋮ → \"Consenti impostazioni con restrizioni\", poi riprova.");
    }

    /** Il punto è su uno spazio vuoto della home (non su un'app, un widget, il dock)? */
    private boolean emptyHomeAt(float rx, float ry) {
        if (panelOpen || settingsOpen || resizer != null) return false;
        int page = pager.getCurrent();
        if (page >= grids.size()) return false;
        int[] dl = new int[2];
        if (arc != null && arc.hit(rx, ry, 0)) return false;
        dock.getLocationOnScreen(dl);
        if (dock.isShown() && ry >= dl[1]) return false;
        TileGrid g = grids.get(page);
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            int[] l = new int[2];
            v.getLocationOnScreen(l);
            if (rx >= l[0] && rx < l[0] + v.getWidth() && ry >= l[1] && ry < l[1] + v.getHeight()) return false;
        }
        return true;
    }

    interface OnAction {
        void set(String action);
    }

    private void chooseGesture(String g, String title) {
        chooseAction(title, gestureAction(g), a -> {
            prefs.edit().putString(g, a).apply();
            if ("g_shake".equals(g)) {
                stopShake(); // l'accelerometro si accende solo se il gesto ha un'azione
                if (started) startShake();
            }
            refillSettings();
        });
    }

    /** Scelta di un'azione (quelle dei gesti, oppure aprire un'app). */
    private void chooseAction(String title, String cur, OnAction store) {
        String[] names = new String[ACTIONS.length];
        int sel = -1;
        for (int i = 0; i < ACTIONS.length; i++) {
            names[i] = ACTIONS[i][1];
            if (ACTIONS[i][0].equals(cur) || (cur.startsWith("app:") && "app".equals(ACTIONS[i][0]))) sel = i;
        }
        Sheet.list(this, th, title, names, sel, w -> {
            String a = ACTIONS[w][0];
            if ("app".equals(a)) {
                String[] labels = new String[allApps.size()];
                for (int i = 0; i < labels.length; i++) labels[i] = allApps.get(i).label;
                Sheet.list(this, th, T.t("Quale app?"), labels, -1, k -> store.set("app:" + allApps.get(k).key));
                return;
            }
            store.set(a);
            if (("lock".equals(a) || "screenshot".equals(a) || "recents".equals(a) || "power".equals(a))
                    && !DotAccessibility.active()) {
                globalAction(-1);
            }
        });
    }

    // ---------- gesti a due dita (scorrimento e pizzico) ----------

    private float twoStartY, pinchStartDist;
    private boolean twoDone;

    private void twoFinger(MotionEvent ev) {
        if (drawerOpen || panelOpen || settingsOpen || resizer != null || dragSrc >= 0) return;
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_POINTER_DOWN && ev.getPointerCount() == 2) {
            twoStartY = (ev.getY(0) + ev.getY(1)) / 2f;
            pinchStartDist = dist(ev);
            twoDone = false;
        } else if (a == MotionEvent.ACTION_MOVE && ev.getPointerCount() == 2 && !twoDone) {
            float y = (ev.getY(0) + ev.getY(1)) / 2f;
            float d = dist(ev);
            if (pinchStartDist > 0 && d < pinchStartDist * 0.6f) {
                twoDone = true;
                flingTook = true;
                runGesture("g_pinch");
            } else if (Math.abs(d - pinchStartDist) < pinchStartDist * 0.25f) {
                if (y - twoStartY > 110 * dp) {
                    twoDone = true;
                    flingTook = true;
                    runGesture("g_two_down");
                } else if (twoStartY - y > 110 * dp) {
                    twoDone = true;
                    flingTook = true;
                    runGesture("g_two_up");
                }
            }
        }
    }

    private static float dist(MotionEvent ev) {
        if (ev.getPointerCount() < 2) return 0;
        return (float) Math.hypot(ev.getX(0) - ev.getX(1), ev.getY(0) - ev.getY(1));
    }

    private void expandNotifications() {
        if (Shade.show(1)) return;
        try {
            @SuppressLint("WrongConstant") // servizio nascosto di Android, voluto: non c'è un'alternativa pubblica
            Object sb = getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb);
        } catch (Exception ignored) {
        }
    }

    /** Puntini delle pagine sotto la griglia. */
    private class IndicatorView extends View {
        private int current;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        IndicatorView(Context c) {
            super(c);
        }

        void setCurrent(int c) {
            current = c;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            int n = Math.max(1, pages), st = prefs.getInt("indicator", 0);
            if (st == 3) return;
            // con il carosello nell'angolo i punti stanno al centro dello spazio libero, non sotto la fascia
            if (arc != null) {
                float taken = Math.min(arc.reach(), getWidth() - 48 * dp) / 2f;
                cv.translate(arc.onRight() ? -taken : taken, 0);
            }
            float r = 3.2f * dp, gap = 12 * dp;
            if (st > 0) {
                // 1: il punto della pagina attuale si allunga; 2: trattini
                float on = st == 1 ? 18 * dp : 16 * dp, off = st == 1 ? r * 2 : 16 * dp, h2 = st == 1 ? r : 1.6f * dp, sp = 6 * dp;
                float x0 = (getWidth() - on - (n - 1) * (off + sp)) / 2f, cy = getHeight() / 2f;
                for (int i = 0; i < n; i++) {
                    float w = i == current ? on : off;
                    p.setColor(i == current ? th.accent : Theme.alpha(th.wall ? 0xFFFFFFFF : th.onTile, 0.35f));
                    cv.drawRoundRect(x0, cy - h2, x0 + w, cy + h2, h2, h2, p);
                    x0 += w + sp;
                }
                return;
            }
            float x = getWidth() / 2f - (n - 1) * gap / 2f;
            for (int i = 0; i < n; i++) {
                p.setColor(i == current ? th.accent : Theme.alpha(th.wall ? 0xFFFFFFFF : th.onTile, 0.3f));
                cv.drawCircle(x + i * gap, getHeight() / 2f, r, p);
            }
        }
    }

    // ---------- layout della home ----------

    /** Primo avvio: la home predefinita. */
    /** La copertina della schermata di blocco non c'è più dalla 1.0.52: si tolgono le sue scelte e la sua immagine. */
    private void forgetLockCover() {
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : new String[]{"lockCover", "lockRun", "lockPhoto", "lockWallId", "lockText", "lockFpOn", "lockClock", "lockBg", "lockWait", "lockY"}) ed.remove(k);
        ed.apply();
        //noinspection ResultOfMethodCallIgnored
        new java.io.File(getFilesDir(), "wall_lock.jpg").delete();
    }

    private void tellRescue(String day) {
        if (destroyed) return;
        Sheet.confirm(this, th, T.t("La home salvata era rovinata"),
                day.isEmpty() ? T.t("Non c'era ancora una copia da cui riprenderla, quindi riparte da quella di base. Le app sono tutte nel cassetto.")
                        : T.t("L'ho ripresa dalla copia automatica del ") + dayName(day) + ".",
                "OK", () -> { });
    }

    /** "2026-12-25" nella lingua dell'app. */
    private static String dayName(String iso) {
        try {
            return java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG, T.loc())
                    .format(new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso));
        } catch (Exception e) {
            return iso;
        }
    }

    /** Le copie automatiche della home, dalla più recente: si sceglie il giorno a cui tornare. */
    private void chooseHomeCopy() {
        final List<java.io.File> l = HomeCopies.list(this);
        if (l.isEmpty()) {
            toast(T.t("La prima copia si fa da sola entro oggi"));
            return;
        }
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = dayName(HomeCopies.day(l.get(i)));
        Sheet.list(this, th, T.t("Copie automatiche della home"), n, -1, w -> Sheet.confirm(this, th, n[w],
                T.t("Tornano home, dock, cassetto e aspetto di quel giorno. Note e attività della pagina a sinistra, app nascoste e chiavi restano come sono adesso; le note scritte nei widget tornano a quel giorno."),
                T.t("Ripristina"), () -> {
                    try {
                        Backup.restore(this, prefs, Uri.fromFile(l.get(w)), true);
                        RestartActivity.restart(this);
                    } catch (Exception e) {
                        toast(T.t("File di configurazione non valido"));
                    }
                }));
    }

    // ---------- prova della batteria ----------

    private BatteryProbe probe;
    private TextView probeBar;

    private void askBatteryTest() {
        boolean live;
        try {
            android.app.WallpaperInfo i = android.app.WallpaperManager.getInstance(this).getWallpaperInfo();
            live = i != null && getPackageName().equals(i.getPackageName());
        } catch (Exception e) {
            live = false;
        }
        if (!live) {
            toast(T.t("Metti prima uno sfondo animato di You Launcher sulla home"));
            return;
        }
        Sheet.confirm(this, th, T.t("Prova della batteria"),
                T.t("Dura 3 minuti e confronta lo sfondo di adesso in tre modi: fluido, a risparmio e fermo.\n\nScollega il caricatore, chiudi le altre app, tieni la luminosità fissa e lascia il telefono appoggiato, senza toccarlo. Un tocco la interrompe."),
                T.t("Inizia"), this::startBatteryTest);
    }

    private void startBatteryTest() {
        if (BatteryProbe.plugged(this)) {
            toast(T.t("Scollega prima il caricatore"));
            return;
        }
        if (LiveSaver.powerSaving(this)) {
            toast(T.t("Spegni prima il risparmio energetico del telefono"));
            return;
        }
        if (BatteryProbe.current((android.os.BatteryManager) getSystemService(BATTERY_SERVICE)) <= 0) {
            toast(T.t("Questo telefono non dice quanta corrente usa"));
            return;
        }
        closeSettings();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        probeBar = new TextView(this);
        probeBar.setTypeface(th.labelFace);
        probeBar.setTextColor(th.onTile);
        probeBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        probeBar.setPadding(px(20), px(12), px(20), px(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(28));
        g.setColor(0xFF000000 | th.tile);
        probeBar.setBackground(g);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        root.addView(probeBar, lp);
        probe = new BatteryProbe(this, new BatteryProbe.Listener() {
            @Override
            public void tick(int left) {
                if (probeBar != null) probeBar.setText(T.t("Prova della batteria") + String.format(Locale.US, " · %d:%02d", left / 60, left % 60));
            }

            @Override
            public void done(float[] ma, float margin) {
                probe = null;
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (probeBar != null) root.removeView(probeBar);
                probeBar = null;
                if (destroyed) return;
                if (ma == null) {
                    toast(T.t("Prova della batteria interrotta"));
                    return;
                }
                String res = batteryResult(ma, margin, BatteryProbe.capacity(HomeActivity.this));
                prefs.edit().putString("batTest", res).apply();
                Sheet.info(HomeActivity.this, th, T.t("Prova della batteria"), res);
            }
        });
        ui.postDelayed(() -> {
            if (probe != null) probe.start();
        }, 1200);
    }

    static String batteryResult(float[] ma, float margin, float mah) {
        int a = Math.round(ma[0]), b = Math.round(ma[1]), s = Math.round(ma[2]);
        String r = T.t("Fluido: ") + a + " mA\n" + T.t("Risparmio: ") + b + " mA\n" + T.t("Sfondo fermo: ") + s + " mA\n\n";
        if (Math.abs(ma[0] - ma[2]) <= margin) {
            return r + T.t("La differenza è più piccola delle oscillazioni della misura (") + Math.round(margin)
                    + T.t(" mA): non si può dire che lo sfondo pesi. Ripeti la prova per conferma.");
        }
        return r + T.t("Con la home aperta lo sfondo fluido usa ") + (a - s) + T.t(" mA in più di uno fermo, a risparmio ") + (b - s)
                + T.t(" mA in più. Oscillazione della misura: ") + Math.round(margin) + " mA."
                + (mah <= 0 ? "" : "\n\n" + T.t("In batteria, per ogni ora passata sulla home: fluido circa ") + perHour(ma[0] - ma[2], mah)
                + T.t(" in più, risparmio circa ") + perHour(ma[1] - ma[2], mah) + ".");
    }

    private static String perHour(float ma, float mah) {
        return String.format(T.en ? Locale.ENGLISH : Locale.ITALIAN, "%.1f%%", Math.max(0, ma) * 100 / mah);
    }

    private void ensureLayout() {
        if (prefs.contains("layout")) return;
        prefs.edit().putString("layout", Item.listToJson(defaultLayout())).apply();
    }

    /** Come un Pixel appena acceso: At a Glance in alto, il resto libero per le app. */
    private List<Item> defaultLayout() {
        List<Item> l = new ArrayList<>();
        l.add(new Item("smartspace", 0, 0, TileGrid.COLS, 1, 0, 0));
        return l;
    }

    private void loadLayout() {
        items.clear();
        items.addAll(Item.listFromJson(prefs.getString("layout", "")));
        pages = Math.max(1, prefs.getInt("pages", 1));
        for (Item it : items) pages = Math.max(pages, it.page + 1);
    }

    private void saveLayout() {
        prefs.edit().putString("layout", Item.listToJson(items)).putInt("pages", pages).apply();
    }

    /** Prepara lo sfondo sfocato se almeno un widget è di vetro. */
    private void syncGlass() {
        boolean any = false;
        for (Item it : Item.leaves(items)) if (it.tone == 4) any = true;
        WidgetTile.ownGlass = any && th.glassBmp == null && th.wall ? Glass.get(this) : null;
    }

    /**
     * Segna com'è il widget più rappresentativo della home, per la barra dell'isola "Come i widget": ogni widget può avere
     * colore, trasparenza e carattere suoi. Non la media (darebbe un colore che non c'è) ma quello più vicino a tutti gli altri, contando la grandezza.
     */
    private void islandLook() {
        if (!prefs.getBoolean(IsolaBar.PREF, false)) return;
        Bitmap wall = Glass.get(this);
        int back = wall == null ? th.darkOnWall ? 0xFFC8C4BC : 0xFF2E2E2C : Glass.mean(wall);
        List<WidgetTile> tiles = new ArrayList<>();
        List<Integer> cols = new ArrayList<>(), size = new ArrayList<>();
        Map<String, Integer> fonts = new HashMap<>();
        for (Item it : Item.leaves(items)) {
            if (it.page != 0 || !(it.view instanceof WidgetTile)) continue;
            WidgetTile w = (WidgetTile) it.view;
            int c = w.seen(back), area = Math.max(1, it.w * it.h);
            if (c == 0) continue;
            tiles.add(w);
            cols.add(c);
            size.add(area);
            fonts.merge(w.seenFont(), area, Integer::sum);
        }
        int best = -1;
        double low = Double.MAX_VALUE;
        for (int i = 0; i < cols.size(); i++) {
            double far = 0;
            for (int k = 0; k < cols.size(); k++) far += size.get(k) * Palette.distance(cols.get(i), cols.get(k));
            if (far < low) {
                low = far;
                best = i;
            }
        }
        String font = "";
        int top = 0;
        for (Map.Entry<String, Integer> e : fonts.entrySet()) if (e.getValue() > top) {
            top = e.getValue();
            font = e.getKey();
        }
        int seen = best < 0 ? 0 : cols.get(best), acc = best < 0 ? 0 : tiles.get(best).seenAccent();
        if (best < 0) font = WidgetTile.globalFont;
        if (seen == prefs.getInt("isolaBarSeen", 0) && acc == prefs.getInt("isolaBarSeenAcc", 0) && font.equals(prefs.getString("isolaBarSeenFont", null))) return;
        prefs.edit().putInt("isolaBarSeen", seen).putInt("isolaBarSeenAcc", acc).putString("isolaBarSeenFont", font).apply();
        Isola.sync();
    }

    private boolean hasGlass() {
        return th.glass || WidgetTile.ownGlass != null;
    }

    private void buildPages() {
        syncGlass();
        int cur = Math.max(startPage, pager.getCurrent());
        startPage = 0;
        pager.removeAllViews();
        grids.clear();
        for (int p = 0; p < pages; p++) {
            TileGrid g = new TileGrid(this, p, this);
            g.setColors(th.accent, Theme.alpha(th.onTile, 0.45f));
            grids.add(g);
            pager.addView(g);
        }
        List<Item> dead = new ArrayList<>();
        for (Item it : items) {
            if (it.page >= pages) it.page = pages - 1;
            View v = createView(it);
            if (v == null) {
                dead.add(it);
                continue;
            }
            grids.get(it.page).addView(v);
        }
        if (!dead.isEmpty()) {
            items.removeAll(dead);
            saveLayout();
        }
        indicator.invalidate();
        islandLook();
        final int target = Math.min(cur, pages - 1);
        if (pager.getWidth() == 0) { // prima misura: la pagina è già quella giusta al primo fotogramma
            pager.setPageNow(target);
            indicator.setCurrent(target);
            updateSearchBar(target);
        }
        pager.post(() -> {
            pager.setPageNow(target);
            indicator.setCurrent(target);
            updateSysWidgetSizes();
            if (hasGlass()) pager.postDelayed(() -> refreshTiles(null), 300);
        });
        startSensors();
    }

    /** Accende bussola e contapassi solo se sulla home c'è il widget relativo. */
    // ---------- scuotimento ----------

    private android.hardware.SensorEventListener shake;
    private long shakeFirst, shakeLast;

    /** L'accelerometro si ascolta solo con la home davanti e solo se al gesto è assegnata un'azione. */
    private void startShake() {
        if (shake != null || "none".equals(gestureAction("g_shake"))) return;
        android.hardware.SensorManager sm = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        android.hardware.Sensor acc = sm == null ? null : sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
        if (acc == null) return;
        shake = new android.hardware.SensorEventListener() {
            @Override
            public void onSensorChanged(android.hardware.SensorEvent e) {
                float x = e.values[0], y = e.values[1], z = e.values[2];
                double g = Math.sqrt(x * x + y * y + z * z) / android.hardware.SensorManager.GRAVITY_EARTH;
                if (g < 2.3) return; // un movimento normale non arriva a 2,3 g
                long now = System.currentTimeMillis();
                if (now - shakeLast < 1500) return; // un gesto alla volta
                // servono due scosse vicine: così non parte se il telefono urta qualcosa una volta
                if (now - shakeFirst > 700) {
                    shakeFirst = now;
                    return;
                }
                shakeFirst = 0;
                shakeLast = now;
                if (destroyed || !hasWindowFocus() || drawerOpen || settingsOpen || panelOpen || resizer != null) return;
                getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                runAction(gestureAction("g_shake"));
            }

            @Override
            public void onAccuracyChanged(android.hardware.Sensor s, int a) {}
        };
        sm.registerListener(shake, acc, android.hardware.SensorManager.SENSOR_DELAY_UI);
    }

    private void stopShake() {
        if (shake == null) return;
        android.hardware.SensorManager sm = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm != null) sm.unregisterListener(shake);
        shake = null;
    }

    private void startSensors() {
        if (started) startShake();
        if (!started || sensors == null) return;
        boolean compass = false, steps = false;
        for (Item it : Item.leaves(items)) {
            if ("compass".equals(it.type)) compass = true;
            if ("steps".equals(it.type)) steps = true;
        }
        sensors.start(this, compass, steps);
    }

    /** Schermo e colonne per cui valgono le righe decise: se cambiano (altro telefono, zoom) si ricalcolano. */
    private String rowsKey(int cols) {
        Configuration c = getResources().getConfiguration();
        return c.smallestScreenWidthDp + ":" + c.densityDpi + ":" + cols + ":";
    }

    private int keptRows() {
        String s = prefs.getString("rowsKept", ""), k = rowsKey(TileGrid.COLS);
        if (!s.startsWith(k)) return 0;
        try {
            return Math.max(0, Math.min(16, Integer.parseInt(s.substring(k.length()))));
        } catch (Exception e) {
            return 0;
        }
    }

    private void keepRows(int cols, int rows) {
        TileGrid.KEPT = rows;
        prefs.edit().putString("rowsKept", rowsKey(cols) + rows).apply();
    }

    /** Dopo la prima misura: sposta gli elementi che non entrano nello schermo. */
    private int fitTries;

    /**
     * All'avvio, i widget che non entrano nella griglia vengono spostati. Solo con la home misurata in verticale:
     * se il telefono è in orizzontale (rientrando da un video, per esempio) la griglia sembra piccolissima e
     * prima tutti i widget finivano ognuno in una pagina, salvati così. Prima di spostare qualcosa si tiene una
     * copia della disposizione, che si può ripristinare da Impostazioni › Sistema.
     */
    private void fitToScreen() {
        if (fitted || grids.isEmpty()) return;
        int rw = root.getWidth(), rh = root.getHeight();
        boolean portrait = getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if (rw == 0 || rh == 0 || rw > rh || !portrait || grids.get(0).getRows() < 4) {
            if (++fitTries < 20) root.postDelayed(this::fitToScreen, 500); // si riprova quando torna verticale
            return;
        }
        fitted = true;
        int rows = grids.get(0).getRows();
        if (TileGrid.ROWS == 0 && TileGrid.KEPT == 0) {
            // prima volta su questo schermo: da qui in poi le righe restano queste. Se la home ne usa già una in più
            // (disposta quando c'era più spazio) si tiene la sua, con celle appena più basse
            int used = 0;
            for (Item it : items) used = Math.max(used, it.row + it.h);
            if (used == rows + 1) rows = used;
            keepRows(TileGrid.COLS, rows);
            for (TileGrid t : grids) t.requestLayout();
        }
        String before = Item.listToJson(items);
        int pagesBefore = pages;
        boolean changed = false;
        for (Item it : new ArrayList<>(items)) {
            if (it.row + it.h <= rows && it.col + it.w <= TileGrid.COLS) continue;
            it.h = Math.min(it.h, rows);
            it.w = Math.min(it.w, TileGrid.COLS);
            int[] spot = findSpot(it, it.page, 0, 0, true);
            it.page = spot[0];
            it.col = spot[1];
            it.row = spot[2];
            changed = true;
        }
        if (changed) {
            prefs.edit().putString("layoutBeforeFit", before).putInt("pagesBeforeFit", pagesBefore).apply();
            saveLayout();
            buildPages();
        }
    }

    /** Rimette la disposizione com'era prima dell'ultimo adattamento automatico. */
    private void restoreBeforeFit() {
        String l = prefs.getString("layoutBeforeFit", "");
        if (l.isEmpty()) return;
        Sheet.confirm(this, th, T.t("Ripristina la disposizione"),
                T.t("La home torna com'era prima dell'ultimo spostamento automatico dei widget."), T.t("Ripristina"), () -> {
                    prefs.edit().putString("layout", l).putInt("pages", prefs.getInt("pagesBeforeFit", pages))
                            .remove("layoutBeforeFit").remove("pagesBeforeFit").remove("rowsKept").apply();
                    RestartActivity.restart(this);
                });
    }

    private View createView(Item it) {
        View v;
        if (it.isApp()) {
            v = new AppTile(this, it, this, th, prefs.getBoolean("labels", true));
            v.setOnClickListener(x -> {
                AppEntry a = appsByKey.get(it.data);
                if (a != null) launch(a, x);
            });
        } else if ("shortcut".equals(it.type)) {
            v = new AppTile(this, it, this, th, prefs.getBoolean("labels", true));
            v.setOnClickListener(x -> launchShortcut(it.data, x));
        } else if ("folder".equals(it.type)) {
            FolderTile ft = new FolderTile(this, it, this, th);
            if (prefs.getBoolean("tiltLight", true) && it.w == 1 && it.h == 1) {
                ft.setForeground(new TiltLight.Glow(-1, th.light ? 70 : 45));
                TiltLight.get().attach(ft);
            }
            ft.setOnClickListener(x -> {
                String coverApp = FolderTile.coverApp(it);
                AppEntry ca = coverApp.isEmpty() ? null : appsByKey.get(coverApp);
                if (ca != null) {
                    // copertina che apre l'app: la cartella si apre scorrendo in su o dal menu
                    launch(ca, x);
                    return;
                }
                int idx = ft.tappedIndex();
                List<String> apps = FolderTile.apps(it);
                if (idx >= 0) {
                    AppEntry a = appsByKey.get(apps.get(idx));
                    if (a != null) launch(a, x);
                } else {
                    openFolder(it);
                }
            });
            v = ft;
        } else if (it.isSys()) {
            int id;
            try {
                id = Integer.parseInt(it.data);
            } catch (NumberFormatException e) {
                return null;
            }
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
            if (info == null) {
                // app del widget disattivata, aggiornata o non raggiungibile: si tiene il posto invece di perderlo
                v = missingWidget();
            } else {
                v = host.createView(getApplicationContext(), id, info);
            }
        } else if (it.isStack()) {
            if (it.kids().isEmpty()) return null;
            v = new StackTile(this, it, th, this);
        } else {
            v = new WidgetTile(this, it, th, h24);
            v.setOnClickListener(x -> onTileClick(it));
            if ("glance".equals(it.type) || "smartspace".equals(it.type) || "agenda".equals(it.type)
                    || "event_vertical".equals(it.type)) refreshGlance(false);
        }
        v.setTag(it);
        it.view = v;
        v.setOnLongClickListener(x -> {
            startHomeDrag(it, x);
            return true;
        });
        return v;
    }

    private View missingWidget() {
        TextView t = new TextView(this);
        t.setText(T.t("Widget non disponibile\ntieni premuto per toglierlo"));
        t.setGravity(Gravity.CENTER);
        t.setTextColor(th.sub);
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.alpha(th.tile, 0.6f));
        bg.setCornerRadius(px(24));
        bg.setStroke(Math.max(1, px(1)), Theme.alpha(th.onTile, 0.15f));
        t.setBackground(bg);
        return t;
    }

    /** Prossimo evento per i widget Riepilogo: si legge solo se ce n'è almeno uno sulla home. */
    private void refreshGlance(boolean force) {
        boolean any = false;
        for (Item it : Item.leaves(items)) {
            if ("glance".equals(it.type) || "smartspace".equals(it.type) || "agenda".equals(it.type)
                    || "event_vertical".equals(it.type)) any = true;
        }
        if (!any && !Isola.on()) return;
        NextEvent.refreshIfNeeded(this, force, () -> {
            refreshTiles("glance");
            refreshTiles("agenda");
            refreshTiles("event_vertical");
            refreshTiles("smartspace");
        });
    }

    private void refreshTiles(String prefix) {
        for (Item it : Item.leaves(items)) {
            // At a Glance mostra musica, meteo, ricarica ed eventi: si aggiorna con tutti
            if (it.view instanceof WidgetTile && (prefix == null || it.type.startsWith(prefix) || "smartspace".equals(it.type))) {
                it.view.invalidate();
            }
        }
    }

    // =====================================================================
    // Pila di widget
    // =====================================================================

    @Override
    public View createKidView(Item kid) {
        View v;
        if (kid.isSys()) {
            // widget di un'altra app dentro la pila
            AppWidgetProviderInfo info = null;
            int id = -1;
            try {
                id = Integer.parseInt(kid.data);
                info = awm.getAppWidgetInfo(id);
            } catch (Exception ignored) {
            }
            v = info == null ? missingWidget() : host.createView(getApplicationContext(), id, info);
        } else {
            v = new WidgetTile(this, kid, th, h24);
            v.setOnClickListener(x -> onTileClick(kid));
            if ("glance".equals(kid.type) || "smartspace".equals(kid.type)) refreshGlance(false);
        }
        kid.view = v;
        v.setTag(kid);
        v.setOnLongClickListener(x -> {
            Item st = kid.parent;
            if (st != null && st.view != null) startHomeDrag(st, st.view);
            return true;
        });
        return v;
    }

    @Override
    public void onStackChanged(Item stack) {
        saveLayout();
    }

    /** Widget e pile si ridimensionano a piacere; app, cartelle e scorciatoie no. */
    private static boolean free(Item it) {
        return it.isStack() || it.isSys() || Widgets.free(it.type);
    }

    /** Misure consentite: per una pila solo quelle valide per tutti i suoi widget. */
    private int[][] sizesOf(Item it) {
        if (!it.isStack()) return Widgets.sizes(it.type);
        List<int[]> ok = new ArrayList<>();
        List<Item> kids = it.kids();
        if (kids.isEmpty()) return new int[][]{{it.w, it.h}};
        for (int[] z : Widgets.sizes(kids.get(0).type)) {
            boolean all = true;
            for (Item k : kids) if (!hasSize(Widgets.sizes(k.type), z[0], z[1])) all = false;
            if (all) ok.add(z);
        }
        if (ok.isEmpty()) ok.add(new int[]{it.w, it.h});
        return ok.toArray(new int[0][]);
    }

    /** I widget Dot (non app, cartelle, scorciatoie, widget di sistema o pile) possono entrare in una pila. */
    /** Widget Dot e widget di sistema possono entrare in una pila (non app, cartelle, scorciatoie o altre pile). */
    private static boolean stackable(Item it) {
        return it != null && !it.isApp() && !it.isStack() && !"folder".equals(it.type)
                && !"shortcut".equals(it.type);
    }

    /** Libera gli identificativi dei widget di sistema dell'elemento (anche quelli dentro una pila). */
    private void releaseWidgets(Item it) {
        List<Item> all = it.isStack() ? it.kids() : java.util.Collections.singletonList(it);
        for (Item k : all) {
            if (!k.isSys()) continue;
            try {
                host.deleteAppWidgetId(Integer.parseInt(k.data));
            } catch (Exception ignored) {
            }
        }
    }

    /** Mette {@code add} nella pila {@code target} (se target è un widget singolo, la pila nasce adesso). */
    private void mergeIntoStack(Item target, Item add) {
        Item stack;
        if (target.isStack()) {
            stack = target;
        } else {
            stack = new Item("stack", target.col, target.row, target.w, target.h, 0, target.page);
            stack.data = "";
            int idx = items.indexOf(target);
            items.remove(target);
            if (idx >= 0) items.add(idx, stack);
            else items.add(stack);
            stack.kids().add(target);
            toast(T.t("Pila creata: scorri in verticale per cambiare widget"));
        }
        List<Item> kids = stack.kids();
        if (add.isStack()) kids.addAll(add.kids());
        else kids.add(add);
        stack.current = kids.size() - 1;
        stack.kids();
        saveLayout();
        buildPages();
        startSensors();
        watchTorch(true);
    }

    /** Toglie un widget dalla pila e lo rimette sulla home (se c'è posto) o lo elimina. */
    private void takeOutOfStack(Item stack, int idx, boolean keep) {
        List<Item> kids = stack.kids();
        if (idx < 0 || idx >= kids.size()) return;
        Item k = kids.remove(idx);
        k.parent = null;
        if (!keep) releaseWidgets(k);
        if (stack.current >= kids.size()) stack.current = Math.max(0, kids.size() - 1);
        if (kids.size() == 1) {
            // una pila con un solo widget torna un widget normale
            Item only = kids.get(0);
            only.parent = null;
            int i = items.indexOf(stack);
            items.remove(stack);
            if (i >= 0) items.add(i, only);
            else items.add(only);
            stack = only;
        }
        if (keep) {
            int[] spot = findSpot(k, stack.page, 0, 0, true);
            k.page = spot[0];
            k.col = spot[1];
            k.row = spot[2];
            items.add(k);
            if (k.page != stack.page) toast(T.t("Messo in un'altra pagina: qui non c'era posto"));
        }
        saveLayout();
        buildPages();
    }

    /** Nome di un widget della pila: per quelli di sistema, il nome dato dall'app. */
    private String kidName(Item k) {
        if (k.isSys()) {
            try {
                AppWidgetProviderInfo info = awm.getAppWidgetInfo(Integer.parseInt(k.data));
                if (info != null) return info.loadLabel(getPackageManager());
            } catch (Exception ignored) {
            }
        }
        return Widgets.name(k.type);
    }

    private void manageStack(Item stack) {
        List<Item> kids = stack.kids();
        String[] names = new String[kids.size()];
        for (int i = 0; i < kids.size(); i++) names[i] = (i + 1) + ". " + kidName(kids.get(i));
        Sheet.list(this, th, T.t("Widget nella pila"), names, stack.current, w -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            l.add(T.t("Mostra"));
            a.add(() -> {
                if (stack.view instanceof StackTile) ((StackTile) stack.view).show(w, 1);
            });
            if (w > 0) {
                l.add(T.t("Sposta su"));
                a.add(() -> moveKid(stack, w, w - 1));
            }
            if (w < kids.size() - 1) {
                l.add(T.t("Sposta giù"));
                a.add(() -> moveKid(stack, w, w + 1));
            }
            l.add(T.t("Togli dalla pila e mettilo sulla home"));
            a.add(() -> takeOutOfStack(stack, w, true));
            l.add(T.t("Elimina dalla pila"));
            a.add(() -> takeOutOfStack(stack, w, false));
            Sheet.list(this, th, kidName(kids.get(w)), l.toArray(new String[0]), -1, x -> a.get(x).run());
        });
    }

    // ---------- pila intelligente (come la Smart Stack di iOS) ----------

    /** Punteggio di un widget adesso: più alto = più utile da mostrare in questo momento. */
    private int stackScore(Item k) {
        String t = k.type == null ? "" : k.type;
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if ("media".equals(t)) return DotNotifications.mPlaying ? 100 : 5;
        if (t.startsWith("battery")) return State.charging ? 80 : 10;
        if ("calendar".equals(t) || "glance".equals(t) || "week".equals(t) || "smartspace".equals(t) || "agenda".equals(t) || "event_vertical".equals(t)) {
            NextEvent.Ev e = NextEvent.current;
            if (e != null && e.begin - System.currentTimeMillis() < 2 * 3600 * 1000L) return 90;
            return h >= 7 && h < 10 ? 50 : 20;
        }
        if (t.startsWith("weather") || "sun".equals(t)) return h >= 6 && h < 10 ? 60 : h >= 18 && h < 22 ? 40 : 25;
        if ("alarm".equals(t) || "moon".equals(t)) return h >= 21 || h < 5 ? 55 : 10;
        if ("steps".equals(t)) return h >= 17 && h < 22 ? 45 : 15;
        if ("usage".equals(t) || "focus".equals(t)) return h >= 20 ? 35 : 10;
        if (t.startsWith("clock")) return 15;
        return 12;
    }

    /** Le pile con la rotazione intelligente mostrano il widget più utile adesso (solo se diverso). */
    private void autoStacks() {
        for (Item it : items) {
            if (!it.isStack() || !"1".equals(WData.get(it, "auto", ""))) continue;
            if (!(it.view instanceof StackTile)) continue;
            List<Item> kids = it.kids();
            int best = it.current, bestScore = Integer.MIN_VALUE;
            for (int i = 0; i < kids.size(); i++) {
                int s = stackScore(kids.get(i));
                if (s > bestScore) {
                    bestScore = s;
                    best = i;
                }
            }
            if (best != it.current && best >= 0 && best < kids.size()) {
                ((StackTile) it.view).show(best, best > it.current ? 1 : -1);
            }
        }
    }

    private void moveKid(Item stack, int from, int to) {
        List<Item> kids = stack.kids();
        Item k = kids.remove(from);
        kids.add(to, k);
        stack.current = to;
        saveLayout();
        buildPages();
    }

    private void onTileClick(Item it) {
        switch (it.type) {
            case "clock_dots":
            case "clock_analog":
            case "clock_pill":
            case "clock_ring":
            case "world_clock":
            case "clock_bare":
            case "clock_stack":
            case "clock_vertical":
                safeStart(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
                break;
            case "alarm":
                safeStart(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
                break;
            case "agenda":
            case "event_vertical":
                if (!NextEvent.permitted(this)) requestCalendar();
                else safeStart(calendarIntent());
                break;
            case "smartspace":
            case "glance": {
                NextEvent.Ev e = NextEvent.current;
                if (!NextEvent.permitted(this)) {
                    requestCalendar();
                } else if (e != null) {
                    Intent i = new Intent(Intent.ACTION_VIEW,
                            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id));
                    i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin);
                    i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end);
                    safeStart(i);
                } else {
                    safeStart(calendarIntent());
                }
                break;
            }
            case "date_big":
            case "date_dot":
            case "date_vertical":
            case "date_poster":
            case "calendar":
            case "year":
            case "day":
            case "week":
                safeStart(calendarIntent());
                break;
            case "weather":
            case "weather_week":
            case "sun":
            case "weather_hours":
            case "weather_vertical":
                refreshWeather(true);
                toast(T.t("Aggiorno il meteo…"));
                break;
            case "battery_ring":
            case "battery_pill":
            case "battery_dots":
            case "battery_vertical":
                safeStart(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY));
                break;
            case "search":
                openDrawer(true);
                break;
            case "compass":
                toast(State.compassAccuracy <= 1
                        ? T.t("Bussola imprecisa: muovi il telefono disegnando un 8")
                        : T.t("Se la bussola sbaglia, muovi il telefono disegnando un 8"));
                break;
            case "countdown":
                editCountdown(it);
                break;
            case "steps":
                if (!SensorHub.stepPermission(this)) askStepPermission();
                else if (it.view != null) StepsPopup.show(this, root, it.view, th, prefs, this::editStepGoal, this::editStride);
                else editStepGoal();
                break;
            case "photo": {
                String u = WData.get(it, "u", "");
                if (u.isEmpty() || Photos.failed(u)) pickPhoto(it);
                else {
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(Uri.parse(u), "image/*");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    safeStart(i);
                }
                break;
            }
            case "moon": {
                double age = WidgetTile.moonAge();
                int next = (int) Math.round((WidgetTile.SYNODIC / 2 - age + WidgetTile.SYNODIC) % WidgetTile.SYNODIC);
                toast(WidgetTile.moonName(age) + T.t(" · luna piena tra ") + next + T.n(next, " giorno", " giorni"));
                break;
            }
            case "counter":
                WData.put(it, "n", String.valueOf(WData.getLong(it, "n", 0) + 1));
                saveLayout();
                if (it.view != null) it.view.invalidate();
                if (it.view != null) it.view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                break;
            case "proverb":
                WData.put(it, "o", String.valueOf(WData.getLong(it, "o", 0) + 1));
                saveLayout();
                if (it.view != null) it.view.invalidate();
                break;
            case "dice":
                if (it.view instanceof WidgetTile) {
                    ((WidgetTile) it.view).roll();
                    it.view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    saveLayout();
                }
                break;
            case "storage":
                safeStart(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
                break;
            case "note":
                editNote(it);
                break;
            case "torch":
                toggleTorch();
                break;
            case "usage":
                showUsage();
                break;
            case "focus":
                focusMenu();
                break;
            case "media": {
                if (!DotNotifications.active()) {
                    askNotificationAccess();
                    break;
                }
                int hit = it.view instanceof WidgetTile ? ((WidgetTile) it.view).mediaHit() : 0;
                if (hit > 0 && DotNotifications.mActive) {
                    DotNotifications.control(hit);
                    if (it.view != null) it.view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } else if (!DotNotifications.mPkg.isEmpty()) {
                    final String mp = DotNotifications.mPkg;
                    Intent li = getPackageManager().getLaunchIntentForPackage(mp);
                    if (li != null) unlockedPkg(mp, () -> safeStart(li));
                } else toast("Nessuna musica in riproduzione");
                break;
            }
        }
    }

    /** Apre il calendario del telefono su oggi. */
    static Intent calendarIntent() {
        Uri.Builder b = CalendarContract.CONTENT_URI.buildUpon().appendPath("time");
        ContentUris.appendId(b, System.currentTimeMillis());
        return new Intent(Intent.ACTION_VIEW).setData(b.build());
    }

    public void askNotificationAccess() {
        Sheet.confirm(this, th, T.t("Accesso alle notifiche"),
                T.t("Serve per i pallini sulle icone, l'anteprima delle notifiche nel menu delle app e il widget ")
                        + T.t("della musica. Le notifiche restano sul telefono: non vengono salvate né inviate.\n\n")
                        + restrictedHint(),
                T.t("Apri le impostazioni"), () -> {
                    Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                    if (Build.VERSION.SDK_INT >= 30) {
                        Intent d = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
                        d.putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                new ComponentName(this, DotNotifications.class).flattenToString());
                        try {
                            startActivity(d);
                            return;
                        } catch (Exception ignored) {
                        }
                    }
                    safeStart(i);
                });
    }

    // ---------- nome e icona personalizzati ----------

    private void renameApp(AppEntry a) {
        String orig = a.origLabel != null ? a.origLabel : a.label;
        Sheet.input(this, th, T.t("Nome dell'app"), orig, a.label, n -> {
            String v = n.trim();
            putJson("customLabels", a.key, v.isEmpty() || v.equals(orig) ? null : v);
            toast(v.isEmpty() || v.equals(orig) ? T.t("Nome originale ripristinato") : T.t("Rinominata in ") + v);
            loadApps();
        });
    }

    private void changeIcon(AppEntry a) {
        String[] opts = {T.t("Immagine dalla galleria"), T.t("Icona di un'altra app"), T.t("Ripristina l'icona")};
        Sheet.list(this, th, T.t("Icona di ") + a.label, opts, -1, w -> {
            if (w == 0) {
                prefs.edit().putString("pendIcon", a.key).apply();
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                try {
                    startActivityForResult(i, REQ_ICON);
                } catch (Exception e) {
                    toast("Impossibile aprire la galleria");
                }
            } else if (w == 1) {
                String[] labels = new String[allApps.size()];
                Bitmap[] icons = new Bitmap[allApps.size()];
                for (int i = 0; i < labels.length; i++) {
                    labels[i] = allApps.get(i).label;
                    icons[i] = iconFor(allApps.get(i).key, px(36));
                }
                Sheet.list(this, th, "Usa l'icona di…", labels, icons, -1,
                        k -> setCustomIcon(a, "app:" + allApps.get(k).key), null);
            } else {
                setCustomIcon(a, null);
            }
        });
    }

    private void setCustomIcon(AppEntry a, String value) {
        String old = customIcons().get(a.key);
        if (old != null && old.startsWith("file:") && (value == null || !value.equals(old))) {
            //noinspection ResultOfMethodCallIgnored
            new java.io.File(getFilesDir(), "icons/" + old.substring(5)).delete();
        }
        putJson("customIcons", a.key, value);
        customIcons = null;
        iconCache.evictAll();
        refreshDrawer();
        buildDock();
        refreshAppViews();
    }

    private void saveIconImage(Uri uri) {
        String key = prefs.getString("pendIcon", "");
        prefs.edit().remove("pendIcon").apply();
        AppEntry a = appsByKey.get(key);
        if (a == null) return;
        bg(appExec, () -> {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, o);
                }
                int sample = 1;
                while (Math.min(o.outWidth, o.outHeight) / (sample * 2) >= 512) sample *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                Bitmap b;
                try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                    b = BitmapFactory.decodeStream(in, null, o2);
                }
                if (b == null) throw new Exception("decode");
                java.io.File dir = new java.io.File(getFilesDir(), "icons");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                String name = Integer.toHexString(key.hashCode()) + "_" + System.currentTimeMillis() + ".png";
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name))) {
                    b.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                ui.post(() -> setCustomIcon(a, "file:" + name));
            } catch (Exception | OutOfMemoryError e) {
                ui.post(() -> toast("Immagine non leggibile"));
            }
        });
    }

    private void pickFont() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"font/ttf", "font/otf", "application/x-font-ttf",
                "application/x-font-otf", "application/octet-stream", "font/*"});
        try {
            startActivityForResult(i, REQ_FONT);
        } catch (Exception e) {
            toast("Impossibile aprire i file");
        }
    }

    private void saveFont(Uri uri) {
        bg(appExec, () -> {
            try {
                java.io.File dir = new java.io.File(getFilesDir(), "fonts");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                String name = "custom_" + System.currentTimeMillis() + ".ttf";
                java.io.File f = new java.io.File(dir, name);
                try (java.io.InputStream in = getContentResolver().openInputStream(uri);
                     java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
                    if (in == null) throw new Exception("stream");
                    byte[] buf = new byte[16384];
                    int n;
                    long total = 0;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        total += n;
                        if (total > 20L * 1024 * 1024) throw new Exception("too big");
                    }
                }
                // prova a caricarlo: se non è un carattere valido si scarta
                android.graphics.Typeface.createFromFile(f);
                String old = prefs.getString("font", "");
                ui.post(() -> {
                    if (!old.isEmpty() && !old.startsWith("@")) {
                        //noinspection ResultOfMethodCallIgnored
                        new java.io.File(dir, old).delete();
                    }
                    prefs.edit().putString("font", name).apply();
                    recreate();
                });
            } catch (Exception e) {
                ui.post(() -> toast("Il file non è un carattere valido (.ttf o .otf)"));
            }
        });
    }

    private void editNote(Item it) {
        Sheet.input(this, th, "Nota", "Scrivi qui…", WData.get(it, "t", ""), true, t -> {
            WData.put(it, "t", t);
            saveLayout();
            if (it.view != null) it.view.invalidate();
        });
    }

    // ---------- torcia ----------

    private android.hardware.camera2.CameraManager.TorchCallback torchCb;
    private String torchId;

    private String torchCamera() {
        if (torchId != null) return torchId;
        try {
            android.hardware.camera2.CameraManager cm =
                    (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean f = cm.getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(f)) {
                    torchId = id;
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        return torchId;
    }

    private void toggleTorch() {
        String id = torchCamera();
        if (id == null) {
            toast("Questo telefono non ha il flash");
            return;
        }
        try {
            android.hardware.camera2.CameraManager cm =
                    (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
            cm.setTorchMode(id, !State.torchOn);
        } catch (Exception e) {
            toast("Torcia non disponibile in questo momento");
        }
    }

    private void watchTorch(boolean on) {
        android.hardware.camera2.CameraManager cm =
                (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
        if (cm == null) return;
        boolean any = false;
        for (Item it : Item.leaves(items)) if ("torch".equals(it.type)) any = true;
        try {
            if (on && any && torchCb == null) {
                torchCb = new android.hardware.camera2.CameraManager.TorchCallback() {
                    @Override
                    public void onTorchModeChanged(String cameraId, boolean enabled) {
                        if (!cameraId.equals(torchCamera())) return;
                        State.torchOn = enabled;
                        refreshTiles("torch");
                    }
                };
                cm.registerTorchCallback(torchCb, ui);
            } else if (!on && torchCb != null) {
                cm.unregisterTorchCallback(torchCb);
                torchCb = null;
            }
        } catch (Exception ignored) {
        }
    }

    // ---------- impostazioni dei nuovi widget ----------

    /** Dopo aver aggiunto un widget che ha bisogno di essere impostato. */
    private void configureNew(Item it) {
        switch (it.type) {
            case "countdown": editCountdown(it); break;
            case "photo": pickPhoto(it); break;
            case "steps":
                if (!SensorHub.stepPermission(this)) askStepPermission();
                break;
            case "note": editNote(it); break;
            case "torch": watchTorch(true); break;
            case "media": if (!DotNotifications.active()) askNotificationAccess(); break;
            case "usage":
                if (!Usage.granted(this)) askUsageAccess();
                else refreshUsage();
                break;
            case "world_clock":
                if (it.data == null || it.data.isEmpty()) {
                    WData.put(it, "z", WData.DEFAULT_ZONES);
                    saveLayout();
                }
                break;
        }
    }

    private void editCountdown(Item it) {
        Sheet.input(this, th, T.t("Nome dell'evento"), T.t("es. Vacanze"), WData.get(it, "t", ""), t -> {
            Calendar c = Calendar.getInstance();
            long cur = WData.getLong(it, "d", 0);
            if (cur > 0) c.setTimeInMillis(cur);
            else c.add(Calendar.DAY_OF_MONTH, 30);
            DatePickerDialog picker = new DatePickerDialog(this,
                    th.light ? android.R.style.Theme_DeviceDefault_Light_Dialog : android.R.style.Theme_DeviceDefault_Dialog,
                    (v, y, m, d) -> {
                        Calendar sel = Calendar.getInstance();
                        sel.set(y, m, d, 12, 0, 0);
                        sel.set(Calendar.MILLISECOND, 0);
                        WData.put(it, "t", t.isEmpty() ? T.t("Evento") : t);
                        WData.put(it, "d", String.valueOf(sel.getTimeInMillis()));
                        saveLayout();
                        if (it.view != null) it.view.invalidate();
                    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            picker.setTitle(T.t("Data dell'evento"));
            picker.show();
        });
    }

    private void pickPhoto(Item it) {
        pendingPhoto = it;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try {
            startActivityForResult(i, REQ_PHOTO);
        } catch (Exception e) {
            pendingPhoto = null;
            toast("Impossibile aprire la galleria");
        }
    }

    private void chooseCities(Item it) {
        List<String[]> cur = WData.zones(it);
        String[] labels = new String[WData.CITIES.length];
        for (int i = 0; i < labels.length; i++) {
            boolean on = false;
            for (String[] z : cur) if (z[1].equals(WData.CITIES[i][1])) on = true;
            labels[i] = (on ? "✓  " : "      ") + WData.CITIES[i][0] + "  ·  " + WData.offsetLabel(WData.CITIES[i][1]);
        }
        Sheet.list(this, th, "Città (max 5)", labels, -1, w -> {
            String[] c = WData.CITIES[w];
            String[] found = null;
            for (String[] z : cur) if (z[1].equals(c[1])) found = z;
            if (found != null) {
                if (cur.size() == 1) {
                    toast("Lascia almeno una città");
                } else cur.remove(found);
            } else if (cur.size() >= 5) {
                toast("Al massimo 5 città");
            } else {
                cur.add(new String[]{c[0], c[1]});
            }
            WData.setZones(it, cur);
            saveLayout();
            if (it.view != null) it.view.invalidate();
            chooseCities(it);
        });
    }

    private void askStepPermission() {
        if (Build.VERSION.SDK_INT >= 29) {
            requestPermissions(new String[]{"android.permission.ACTIVITY_RECOGNITION"}, REQ_STEPS);
        }
    }

    /** Lunghezza del passo (dall'altezza o in cm) e unità della distanza. */
    private void editStride() {
        String unit = prefs.getString("distUnit", "auto");
        String[] opts = {T.t("Calcola dalla mia altezza…"), T.t("Lunghezza del passo: ") + Math.round(StepsPopup.stride(prefs) * 100) + " cm…",
                T.t("Unità: ") + ("km".equals(unit) ? T.t("chilometri") : "mi".equals(unit) ? T.t("miglia") : T.t("automatica"))};
        Sheet.list(this, th, T.t("Distanza"), opts, -1, w -> {
            if (w == 0) {
                Sheet.input(this, th, T.t("Altezza in cm"), T.t("es. 175"), "", v -> {
                    try {
                        int h = Integer.parseInt(v.replaceAll("[^0-9]", ""));
                        if (h < 100 || h > 230) throw new NumberFormatException();
                        float st = Math.round(h * 0.415f) / 100f; // regola comune: passo ≈ 41,5% dell'altezza
                        prefs.edit().putFloat("stride", st).apply();
                        toast(T.t("Passo stimato: ") + Math.round(st * 100) + " cm");
                    } catch (NumberFormatException e) {
                        toast(T.t("Scrivi l'altezza in centimetri, es. 175"));
                    }
                });
            } else if (w == 1) {
                Sheet.input(this, th, T.t("Lunghezza del passo in cm"), T.t("es. 75"),
                        String.valueOf(Math.round(StepsPopup.stride(prefs) * 100)), v -> {
                    try {
                        int cm = Integer.parseInt(v.replaceAll("[^0-9]", ""));
                        if (cm < 30 || cm > 150) throw new NumberFormatException();
                        prefs.edit().putFloat("stride", cm / 100f).apply();
                    } catch (NumberFormatException e) {
                        toast(T.t("Scrivi un numero tra 30 e 150"));
                    }
                });
            } else {
                String[] u = {T.t("Automatica (dalla lingua del telefono)"), T.t("Chilometri"), T.t("Miglia")};
                String[] keys = {"auto", "km", "mi"};
                int sel = "km".equals(unit) ? 1 : "mi".equals(unit) ? 2 : 0;
                Sheet.list(this, th, T.t("Unità della distanza"), u, sel, k -> prefs.edit().putString("distUnit", keys[k]).apply());
            }
        });
    }

    private void editStepGoal() {
        Sheet.input(this, th, "Obiettivo di passi", "es. 8000", String.valueOf(State.stepGoal), v -> {
            try {
                int g = Integer.parseInt(v.replaceAll("[^0-9]", ""));
                g = Math.max(500, Math.min(100000, g));
                prefs.edit().putInt("stepGoal", g).apply();
                State.stepGoal = g;
                refreshTiles("steps");
            } catch (NumberFormatException e) {
                toast("Scrivi un numero, es. 8000");
            }
        });
    }

    private void updateAlarm() {
        try {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            AlarmManager.AlarmClockInfo info = am == null ? null : am.getNextAlarmClock();
            long when = info == null ? -1 : info.getTriggerTime();
            State.nextAlarm = when < 0 ? "" : new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", T.loc())
                    .format(new Date(when));
        } catch (Exception e) {
            State.nextAlarm = "";
        }
    }

    // ---------- posizionamento (TileGrid.Host) ----------

    private int rows() {
        return grids.isEmpty() ? 6 : Math.max(1, grids.get(0).getRows());
    }

    @Override
    public boolean canPlace(Item self, int page, int col, int row, int w, int h) {
        if (col < 0 || row < 0 || col + w > TileGrid.COLS || row + h > rows()) return false;
        for (Item o : items) {
            if (o == self || o.page != page) continue;
            if (col < o.col + o.w && o.col < col + w && row < o.row + o.h && o.row < row + h) return false;
        }
        return true;
    }

    private boolean underArc(int c, int r, int w, int h) {
        TileGrid g = grids.get(Math.min(pager.getCurrent(), grids.size() - 1));
        int[] l = new int[2];
        pager.getLocationOnScreen(l);
        float cw = g.getCell() + g.getGap(), ch = g.getCellH() + g.getGap(), x = l[0] + g.getPadH() + c * cw, y = l[1] + g.getPadTop() + r * ch;
        return arc.covers(x, y, x + w * cw - g.getGap(), y + h * ch - g.getGap());
    }

    /** Trova un posto libero: prima la cella indicata, poi la stessa pagina, poi le altre (o una nuova). */
    private int[] findSpot(Item it, int page, int prefCol, int prefRow, boolean allowNewPage) {
        if (canPlace(it, page, prefCol, prefRow, it.w, it.h)) return new int[]{page, prefCol, prefRow};
        // prima i posti liberi che il dock a carosello non copre, poi gli altri
        for (int pass = arc == null ? 1 : 0; pass < 2; pass++) {
            for (int pg = 0; pg < pages; pg++) {
                int p = (page + pg) % pages;
                for (int r = 0; r < rows(); r++) {
                    for (int c = 0; c < TileGrid.COLS; c++) {
                        if (canPlace(it, p, c, r, it.w, it.h) && (pass == 1 || !underArc(c, r, it.w, it.h))) return new int[]{p, c, r};
                    }
                }
            }
        }
        if (!allowNewPage) return null;
        pages++;
        return new int[]{pages - 1, 0, 0};
    }

    private void addItem(Item it, int page, int col, int row) {
        int[] spot = findSpot(it, page, col, row, true);
        it.page = spot[0];
        it.col = spot[1];
        it.row = spot[2];
        items.add(it);
        saveLayout();
        buildPages();
        if (it.page != pager.getCurrent()) {
            final int target = it.page;
            pager.postDelayed(() -> pager.snapTo(target), 120);
        }
    }

    private void openFolder(Item folder) {
        List<String> keys = new ArrayList<>();
        for (String k : FolderTile.apps(folder)) if (appsByKey.containsKey(k)) keys.add(k);
        final FolderLook lk = FolderLook.of(folder.data);
        FolderPopup.show(this, th, folder.view, FolderTile.name(folder), keys, new FolderPopup.Host() {
            @Override public Bitmap icon(String key, int size) { return iconFor(key, size); }
            @Override public String label(String key) { return labelFor(key); }
            @Override public boolean isNew(String key) { return isNewApp(key); }
            @Override public void open(String key, View icon) { launch(appsByKey.get(key), icon); }
            @Override public void rename() { renameFolder(folder); }
            @Override public void addApps() { editFolderApps(folder); }
            @Override public int where() { return lk.open; }
            @Override public int color() { return lk.tint == FolderLook.TONAL ? 0 : lk.sheet(th); }
            @Override public void menu() { onItemMenu(folder); }
            @Override public void look() { folderEditor(itemRef(folder)); }
            @Override public void takeOut(String key) { takeOutOfFolder(folder, key); }
            @Override public void reorder(List<String> next) {
                for (String k : FolderTile.apps(folder)) if (!next.contains(k)) next.add(k);
                FolderTile.set(folder, FolderTile.name(folder), next);
                saveLayout();
                if (folder.view != null) folder.view.invalidate();
            }
            @Override public void longPress(String key) {
                AppEntry a = appsByKey.get(key);
                if (a == null) return;
                String[] opts = {T.t("Togli dalla cartella"), T.t("Altre opzioni dell'app")};
                Sheet.list(HomeActivity.this, th, a.label, opts, -1, w -> {
                    if (w == 0) takeOutOfFolder(folder, key);
                    else showAppMenu(a, null);
                });
            }
        });
    }

    /** Toglie un'app dalla cartella e la rimette sulla home; con una sola app rimasta la cartella si scioglie. */
    private void takeOutOfFolder(Item folder, String key) {
        AppEntry a = appsByKey.get(key);
        List<String> left = FolderTile.apps(folder);
        left.remove(key);
        if (left.size() <= 1) {
            items.remove(folder);
            for (String k : left) {
                Item it = new Item("app", folder.col, folder.row, 1, 1, 0, folder.page);
                it.data = k;
                items.add(it);
            }
        } else {
            FolderTile.set(folder, FolderTile.name(folder), left);
        }
        Item out = new Item("app", 0, 0, 1, 1, 0, folder.page);
        out.data = key;
        saveLayout();
        addItem(out, folder.page, 0, 0);
        if (a != null) toast(a.label + T.t(" tolta dalla cartella"));
    }

    /** Sceglie quali app stanno nella cartella (aggiunge e toglie in un colpo). */
    private void editFolderApps(Item folder) {
        final List<String> cur = FolderTile.apps(folder);
        Set<String> pkgs = new HashSet<>();
        for (String k : cur) {
            AppEntry a = appsByKey.get(k);
            if (a != null) pkgs.add(a.component.getPackageName());
        }
        pickApps(T.t("App nella cartella"), pkgs, sel -> {
            List<String> next = new ArrayList<>();
            Set<String> done = new HashSet<>();
            for (String k : cur) {
                AppEntry a = appsByKey.get(k);
                if (a != null && sel.contains(a.component.getPackageName())) {
                    next.add(k);
                    done.add(a.component.getPackageName());
                }
            }
            for (AppEntry a : allApps) {
                String p = a.component.getPackageName();
                if (sel.contains(p) && done.add(p)) next.add(a.key);
            }
            if (next.equals(cur)) return;
            if (next.size() <= 1) {
                items.remove(folder);
                for (String k : next) {
                    Item it = new Item("app", folder.col, folder.row, 1, 1, 0, folder.page);
                    it.data = k;
                    items.add(it);
                }
                toast(T.t("Cartella sciolta"));
            } else {
                FolderTile.set(folder, FolderTile.name(folder), next);
            }
            saveLayout();
            buildPages();
        });
    }

    private void renameFolder(Item folder) {
        Sheet.input(this, th, T.t("Nome della cartella"), T.t("es. Social"), FolderTile.name(folder), n -> {
            FolderTile.set(folder, n.isEmpty() ? T.t("Cartella") : n, FolderTile.apps(folder));
            saveLayout();
            if (folder.view != null) folder.view.invalidate();
        });
    }

    private void addToFolder(AppEntry a) {
        final List<Item> folders = new ArrayList<>();
        for (Item it : items) if ("folder".equals(it.type)) folders.add(it);
        if (folders.isEmpty()) {
            toast(T.t("Nessuna cartella: trascina un'app sopra un'altra per crearne una"));
            return;
        }
        String[] names = new String[folders.size()];
        for (int i = 0; i < names.length; i++) names[i] = FolderTile.name(folders.get(i));
        Sheet.list(this, th, T.t("Aggiungi a una cartella"), names, -1, w -> {
            Item f = folders.get(w);
            List<String> apps = FolderTile.apps(f);
            if (!apps.contains(a.key)) apps.add(a.key);
            FolderTile.set(f, FolderTile.name(f), apps);
            saveLayout();
            if (f.view != null) f.view.invalidate();
            closeDrawer();
        });
    }

    public void onItemMenu(Item it) {
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        int[][] sizes = sizesOf(it);
        final boolean lk = locked();
        if ((free(it) || sizes.length > 1) && !lk) {
            labels.add(T.t("Ridimensiona"));
            acts.add(() -> startResize(it));
        }
        final Item cur = it.isStack() ? (it.view instanceof StackTile ? ((StackTile) it.view).currentKid() : null) : it;
        if (!it.isSys() && !it.isApp() && cur != null && !cur.isSys()) {
            if (Widgets.free(cur.type)) {
                labels.add(it.isStack() ? T.t("Personalizza questo widget") : T.t("Personalizza"));
                acts.add(() -> widgetEditor(cur));
            } else {
                labels.add(T.t("Colore"));
                acts.add(() -> chooseTone(cur));
            }
        }
        if (cur != null && cur.isSys()) configureItem(cur, labels, acts);
        final String[] fam = it.isStack() ? null : Widgets.family(it.type);
        if (fam != null) {
            labels.add(T.t("Cambia variante"));
            acts.add(() -> chooseVariant(it, fam));
        }
        if (cur != null) widgetActions(cur, labels, acts);
        if (it.isStack()) {
            labels.add(T.t("Widget nella pila…"));
            acts.add(() -> manageStack(it));
            final boolean auto = "1".equals(WData.get(it, "auto", ""));
            labels.add(auto ? T.t("Pila intelligente: attiva") : T.t("Pila intelligente: spenta"));
            acts.add(() -> {
                WData.put(it, "auto", auto ? "" : "1");
                saveLayout();
                if (!auto) {
                    toast(T.t("La pila mostrerà da sola il widget più utile"));
                    autoStacks();
                }
            });
            if (!lk) {
                labels.add(T.t("Aggiungi un widget alla pila"));
                acts.add(() -> pickForStack(it));
            }
        } else if (stackable(it) && !lk) {
            labels.add(T.t("Crea una pila con un altro widget"));
            acts.add(() -> pickForStack(it));
        }
        if (it.isApp()) {
            AppEntry a = appsByKey.get(it.data);
            if (a != null) {
                appLookItems(a, labels, acts);
                appMoreItems(a, labels, acts);
            }
        }
        if (lk) {
            labels.add(T.t("Sblocca la home"));
            acts.add(() -> setLocked(false));
            String title = itemTitle(it);
            showMenuWithShortcuts(title, it.isApp() ? appsByKey.get(it.data) : null, labels, acts);
            return;
        }
        if (it.page < pages - 1) {
            labels.add(T.t("Sposta alla pagina successiva"));
            acts.add(() -> moveToPage(it, it.page + 1));
        }
        if (it.page > 0) {
            labels.add(T.t("Sposta alla pagina precedente"));
            acts.add(() -> moveToPage(it, it.page - 1));
        }
        if ("folder".equals(it.type)) {
            labels.add(T.t("Rinomina"));
            acts.add(() -> renameFolder(it));
        }
        labels.add(T.t("Rimuovi"));
        acts.add(() -> removeItem(it));
        String title = itemTitle(it);
        showMenuWithShortcuts(title, it.isApp() ? appsByKey.get(it.data) : null, labels, acts);
    }

    // ---------- azioni scorrendo in su su un'icona ----------

    private String swipeAction(String key) {
        if (key == null) return "";
        try {
            return new org.json.JSONObject(prefs.getString("swipeActs", "{}")).optString(key, "");
        } catch (Exception e) {
            return "";
        }
    }

    private void chooseSwipeAction(AppEntry a) {
        String cur = swipeAction(a.key);
        List<AppWidgetProviderInfo> ws = appWidgets(a);
        if (ws.isEmpty()) {
            chooseSwipeActionList(a, cur);
            return;
        }
        // l'app ha dei widget: si può scegliere di mostrarne uno scorrendo in su sull'icona
        Sheet.list(this, th, T.t("Scorrendo in su sull'icona"),
                new String[]{T.t("Un'azione…"), T.t("Un widget di ") + a.label + "…"},
                cur.startsWith("widget:") ? 1 : -1, w -> {
                    if (w == 0) chooseSwipeActionList(a, cur);
                    else pickPopupWidget(a, ws);
                });
    }

    private void chooseSwipeActionList(AppEntry a, String cur) {
        chooseAction(T.t("Scorrendo in su sull'icona"), cur.isEmpty() || cur.startsWith("widget:") ? "none" : cur,
                act -> setSwipeAction(a, "none".equals(act) ? null : act));
    }

    /** Salva l'azione di un'icona (null = nessuna); il widget mostrato prima, se c'era, viene liberato. */
    private void setSwipeAction(AppEntry a, String act) {
        try {
            String old = swipeAction(a.key);
            org.json.JSONObject o = new org.json.JSONObject(prefs.getString("swipeActs", "{}"));
            if (act == null) o.remove(a.key);
            else o.put(a.key, act);
            prefs.edit().putString("swipeActs", o.toString()).apply();
            if (old.startsWith("widget:") && !old.equals(act)) {
                try {
                    host.deleteAppWidgetId(Integer.parseInt(old.substring(7)));
                } catch (Exception ignored) {
                }
            }
            toast(act == null ? T.t("Azione tolta") : T.t("Scorri in su sull'icona di ") + a.label + ": " + actionLabel(act));
        } catch (Exception ignored) {
        }
    }

    // ---------- widget che si apre da un'icona ----------

    private List<AppWidgetProviderInfo> appWidgets(AppEntry a) {
        try {
            return awm.getInstalledProvidersForPackage(a.component.getPackageName(), a.user);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private String popKey;
    private int popId = -1;

    /** Scelta del widget con l'anteprima di ognuno (come nell'elenco dei widget di sistema). */
    private void pickPopupWidget(AppEntry a, List<AppWidgetProviderInfo> ws) {
        final Dialog[] dlg = new Dialog[1];
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(4), 0, px(4), px(8));
        for (AppWidgetProviderInfo info : ws) {
            LinearLayout card = previewCard(info, String.valueOf(info.loadLabel(getPackageManager())));
            card.setOnClickListener(v -> {
                if (dlg[0] != null) dlg[0].dismiss();
                bindPopupWidget(a, info);
            });
            list.addView(card);
        }
        dlg[0] = Sheet.custom(this, th, T.t("Widget di ") + a.label, list);
    }

    private void bindPopupWidget(AppEntry a, AppWidgetProviderInfo info) {
        int id = host.allocateAppWidgetId();
        popKey = a.key;
        popId = id;
        prefs.edit().putString("pendPop", a.key + "|" + id).apply(); // se la home si riavvia nel frattempo
        boolean ok;
        try {
            ok = awm.bindAppWidgetIdIfAllowed(id, info.getProfile(), info.provider, null);
        } catch (Exception e) {
            ok = false;
        }
        if (ok) {
            configurePopup(id);
            return;
        }
        Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile());
        try {
            startActivityForResult(i, REQ_POP_BIND);
        } catch (Exception e) {
            cancelPopup();
            toast(T.t("Impossibile aggiungere il widget"));
        }
    }

    private void configurePopup(int id) {
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
        if (info == null) {
            cancelPopup();
            return;
        }
        if (mustConfigure(info)) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_POP_CONFIG, null);
                return;
            } catch (Exception ignored) {
            }
        }
        finishPopup(id);
    }

    private void finishPopup(int id) {
        String key = popKey;
        prefs.edit().remove("pendPop").apply();
        popKey = null;
        popId = -1;
        AppEntry a = key == null ? null : appsByKey.get(key);
        if (a == null) {
            try {
                host.deleteAppWidgetId(id);
            } catch (Exception ignored) {
            }
            return;
        }
        setSwipeAction(a, "widget:" + id);
        showPopupWidget(id); // si vede subito com'è
        toast(T.t("Scorri in su sull'icona nella home o nel dock, oppure tienila premuta → Mostra il widget"));
    }

    private void cancelPopup() {
        prefs.edit().remove("pendPop").apply();
        if (popId != -1) {
            try {
                host.deleteAppWidgetId(popId);
            } catch (Exception ignored) {
            }
        }
        popKey = null;
        popId = -1;
    }

    /** Recupera il widget in preparazione se la home è stata ricreata durante la scelta. */
    private void restorePendingPopup(Intent data) {
        if (popKey != null) return;
        String pp = prefs.getString("pendPop", "");
        int bar = pp.indexOf('|');
        if (bar <= 0) return;
        popKey = pp.substring(0, bar);
        try {
            popId = Integer.parseInt(pp.substring(bar + 1));
        } catch (Exception e) {
            popId = -1;
        }
        if (data != null) {
            int id = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
            if (id != -1) popId = id;
        }
    }

    /** Mostra il widget di un'icona in un riquadro, largo quanto lo schermo e alto quanto chiede il widget. */
    private void showPopupWidget(int id) {
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
        if (info == null) {
            toast(T.t("Il widget di questa icona non è più disponibile"));
            return;
        }
        int w = getResources().getDisplayMetrics().widthPixels - px(64);
        int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.6f);
        int h = Math.max(px(120), Math.min(maxH, Math.max(info.minHeight, info.minResizeHeight) + px(24)));
        android.appwidget.AppWidgetHostView v = host.createView(this, id, info);
        v.setPadding(0, 0, 0, 0);
        if (Build.VERSION.SDK_INT >= 31) {
            java.util.List<android.util.SizeF> sizes = new ArrayList<>();
            sizes.add(new android.util.SizeF(w / dp, h / dp));
            v.updateAppWidgetSize(new Bundle(), sizes);
        } else {
            //noinspection deprecation
            v.updateAppWidgetSize(null, Math.round(w / dp), Math.round(h / dp), Math.round(w / dp), Math.round(h / dp));
        }
        FrameLayout box = new FrameLayout(this);
        box.addView(v, new FrameLayout.LayoutParams(w, h));
        Sheet.custom(this, th, String.valueOf(info.loadLabel(getPackageManager())), box);
    }

    /** Azione dell'icona sotto il punto (home o dock), oppure null. */
    private String swipeActionAt(float rx, float ry) {
        String key = null;
        if (dock != null && dock.isShown()) {
            for (int i = 0; i < dock.getChildCount() && key == null; i++) {
                View c = dock.getChildAt(i);
                if (c.getTag(R_KEY) instanceof String && inside(c, rx, ry)) key = (String) c.getTag(R_KEY);
            }
        }
        int page = pager.getCurrent();
        if (key == null && page < grids.size()) {
            TileGrid g = grids.get(page);
            for (int i = 0; i < g.getChildCount() && key == null; i++) {
                View c = g.getChildAt(i);
                if (c instanceof AppTile && inside(c, rx, ry)) key = ((AppTile) c).item.data;
            }
        }
        String a = swipeAction(key);
        return a.isEmpty() ? null : a;
    }

    private static boolean inside(View v, float rx, float ry) {
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        return rx >= l[0] && rx < l[0] + v.getWidth() && ry >= l[1] && ry < l[1] + v.getHeight();
    }

    private String itemTitle(Item it) {
        if (it.isApp() || "shortcut".equals(it.type)) return labelFor(it.data);
        if (it.isSys()) {
            try {
                AppWidgetProviderInfo info = awm.getAppWidgetInfo(Integer.parseInt(it.data));
                if (info != null) return info.loadLabel(getPackageManager());
            } catch (NumberFormatException ignored) {
            }
            return "Widget";
        }
        if ("folder".equals(it.type)) return FolderTile.name(it);
        if (it.isStack() && it.view instanceof StackTile) {
            Item k = ((StackTile) it.view).currentKid();
            if (k != null) return T.t("Pila · ") + kidName(k);
        }
        return Widgets.name(it.type);
    }

    /** Voci del menu specifiche di un widget Dot (anche quando è dentro una pila). */
    private void widgetActions(Item it, List<String> labels, List<Runnable> acts) {
        switch (it.type) {
            case "folder":
                if (!FolderTile.coverApp(it).isEmpty()) {
                    labels.add(T.t("Apri la cartella"));
                    acts.add(() -> openFolder(it));
                }
                labels.add(T.t("Aspetto e apertura"));
                acts.add(() -> folderEditor(itemRef(it)));
                break;
            case "photo": {
                labels.add(T.t("Cambia foto"));
                acts.add(() -> pickPhoto(it));
                break;
            }
            case "countdown":
                labels.add(T.t("Modifica evento"));
                acts.add(() -> editCountdown(it));
                break;
            case "world_clock":
                labels.add(T.t("Scegli le città"));
                acts.add(() -> chooseCities(it));
                break;
            case "steps":
                labels.add(T.t("Obiettivo di passi"));
                acts.add(this::editStepGoal);
                break;
            case "counter":
                labels.add(T.t("Togli uno (−1)"));
                acts.add(() -> {
                    WData.put(it, "n", String.valueOf(Math.max(0, WData.getLong(it, "n", 0) - 1)));
                    saveLayout();
                    if (it.view != null) it.view.invalidate();
                });
                labels.add(T.t("Azzera"));
                acts.add(() -> {
                    WData.put(it, "n", "0");
                    saveLayout();
                    if (it.view != null) it.view.invalidate();
                });
                labels.add(T.t("Dai un nome"));
                acts.add(() -> Sheet.input(this, th, T.t("Nome del contatore"), T.t("es. Caffè"), WData.get(it, "t", ""), t -> {
                    WData.put(it, "t", t);
                    saveLayout();
                    if (it.view != null) it.view.invalidate();
                }));
                break;
            case "note":
                labels.add(T.t("Modifica la nota"));
                acts.add(() -> editNote(it));
                break;
            case "proverb":
                labels.add(T.t("Copia il proverbio"));
                acts.add(() -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("proverbio", WidgetTile.proverb(it)));
                    toast(T.t("Copiato"));
                });
                break;
        }
    }

    @Override
    public void onEmptyLongPress(int page, int col, int row) {
        if (locked()) {
            Sheet.list(this, th, T.t("Home bloccata"), new String[]{T.t("Sblocca la home"), T.t("Impostazioni"), T.t("Sfondi")}, -1, w -> {
                if (w == 0) setLocked(false);
                else if (w == 1) showSettings();
                else startActivity(new Intent(this, WallpaperActivity.class));
            });
            return;
        }
        // come sui Pixel: un piccolo menu vicino al dito con sfondo e stile, widget e impostazioni della home
        TileGrid g = page < grids.size() ? grids.get(page) : null;
        if (g != null) {
            int[] at = new int[2];
            g.getLocationOnScreen(at);
            int x = Math.round(at[0] + g.getPadH() + col * (g.getCell() + g.getGap()) + g.getCell() / 2f);
            int y = Math.round(at[1] + g.getPadTop() + row * (g.getCellH() + g.getGap()) + g.getCellH() / 2f);
            PixelPopup.show(this, th, root, x, y,
                    new String[][]{SectionIcons.PALETTE, SectionIcons.WIDGETS, SectionIcons.GEAR, SectionIcons.STAR, SectionIcons.MORE},
                    new String[]{T.t("Sfondo e stile"), T.t("Widget"), T.t("Impostazioni della home"), T.t("Temi"), T.t("Altro")}, w -> {
                        switch (w) {
                            case 3: themesSheet(); break;
                            case 0: startActivity(new Intent(this, WallpaperActivity.class)); break;
                            case 1:
                                widgetHub(page, col, row, 0);
                                break;
                            case 2:
                                boolean back = place() != null; // usciti da poco da una pagina: si ritrova quella
                                showSettings();
                                if (!back) openSettingsPage(SP_HOME);
                                break;
                            default: homeMenu(page, col, row); break;
                        }
                    });
            return;
        }
        homeMenu(page, col, row);
    }

    /** Il menu completo della home: aggiungere widget, app e pagine, sfondi, impostazioni, rimuovere la pagina. */
    private void homeMenu(int page, int col, int row) {
        // prima ciò che si aggiunge, poi aspetto e impostazioni; la rimozione in fondo, in rosso
        List<String> opts = new ArrayList<>(Arrays.asList(T.t("Widget di You Launcher"), T.t("Widget di sistema"),
                T.t("Aggiungi app"), T.t("Aggiungi pagina"), T.t("Sfondi"), T.t("Impostazioni"), T.t("Launcher predefinito")));
        List<String[]> icons = new ArrayList<>(Arrays.asList(SectionIcons.WIDGETS, SectionIcons.PHONE, SectionIcons.PLUS,
                SectionIcons.PAGE_ADD, Draw.PHOTO, SectionIcons.GEAR, SectionIcons.HOME));
        if (pages > 1) {
            opts.add(Sheet.DANGER + T.t("Rimuovi questa pagina"));
            icons.add(SectionIcons.CLOSE);
        }
        Bitmap[] bm = new Bitmap[icons.size()];
        for (int i = 0; i < bm.length; i++) {
            boolean danger = i == 7;
            int col0 = danger ? (th.light ? 0xFFC0161D : 0xFFFF6B6B) : th.onTile;
            bm[i] = SectionIcons.bitmap(icons.get(i), px(26), col0, danger ? col0 : th.accent, 0);
        }
        Sheet.list(this, th, "Home", opts.toArray(new String[0]), bm, -1, w -> {
            switch (w) {
                case 0: pickYouWidget(page, col, row); break;
                case 1: pickSysWidget(page, col, row); break;
                case 2: pickAppForHome(page, col, row); break;
                case 3:
                    pages++;
                    saveLayout();
                    buildPages();
                    pager.postDelayed(() -> pager.snapTo(pages - 1), 120);
                    break;
                case 4: startActivity(new Intent(this, WallpaperActivity.class)); break;
                case 5: showSettings(); break;
                case 6: safeStart(new Intent(Settings.ACTION_HOME_SETTINGS)); break;
                default: removePage(page); break;
            }
        }, null);
    }

    private void chooseTone(Item it) {
        String[] labels = {"Standard", T.t("Contrasto"), T.t("Colore d'accento"), T.t("Trasparente")};
        Sheet.list(this, th, T.t("Colore"), labels, it.tone, w -> {
            it.tone = w;
            saveLayout();
            if (it.view != null) it.view.invalidate();
        });
    }

    private void moveToPage(Item it, int page) {
        int[] spot = null;
        for (int r = 0; r < rows() && spot == null; r++) {
            for (int c = 0; c < TileGrid.COLS; c++) {
                if (canPlace(it, page, c, r, it.w, it.h)) {
                    spot = new int[]{c, r};
                    break;
                }
            }
        }
        if (spot == null) {
            toast(T.t("La pagina è piena"));
            return;
        }
        it.page = page;
        it.col = spot[0];
        it.row = spot[1];
        saveLayout();
        buildPages();
        pager.postDelayed(() -> pager.snapTo(page), 120);
    }

    private void removeItem(Item it) {
        flushRemoved();
        items.remove(it);
        saveLayout();
        buildPages();
        removed = it; // widget e scorciatoia si lasciano andare solo quando non si può più tornare indietro
        ui.postDelayed(freeRemoved, SNACK + 500);
        snack(T.t("Tolto dalla home"), T.undo(), () -> {
            if (removed != it) return;
            removed = null;
            ui.removeCallbacks(freeRemoved);
            addItem(it, Math.min(it.page, pages - 1), it.col, it.row);
        });
    }

    /** L'ultimo elemento tolto dalla home, finché si può rimettere. */
    private Item removed;
    private final Runnable freeRemoved = this::flushRemoved;

    private void flushRemoved() {
        Item it = removed;
        removed = null;
        ui.removeCallbacks(freeRemoved);
        if (it == null) return;
        if ("shortcut".equals(it.type)) {
            String[] sp = scParts(it.data);
            try {
                repinShortcuts(sp[0], Long.parseLong(sp[2]), null);
            } catch (NumberFormatException ignored) {
            }
        }
        releaseWidgets(it);
    }

    private void removePage(int page) {
        if (pages <= 1) {
            toast(T.t("Serve almeno una pagina"));
            return;
        }
        Sheet.confirm(this, th, T.t("Rimuovere la pagina?"),
                T.t("Gli elementi presenti su questa pagina verranno tolti dalla home."), T.t("Rimuovi"), () -> {
                    for (Item it : new ArrayList<>(items)) {
                        if (it.page == page) {
                            items.remove(it);
                            releaseWidgets(it);
                        } else if (it.page > page) {
                            it.page--;
                        }
                    }
                    pages--;
                    saveLayout();
                    buildPages();
                });
    }

    interface WidgetChoice {
        void pick(String type, int[] size);
    }

    private void pickYouWidget(int page, int col, int row) {
        widgetHub(page, col, row, 1);
    }

    /**
     * Tutti i widget in un solo pannello, come sui Pixel: ricerca in alto (per nome, app o parola, es. "pioggia"),
     * filtri Tutti / You Launcher / Delle app, poi i widget di You Launcher per categoria e quelli delle app per app.
     * scope: 0 tutti, 1 You Launcher, 2 delle app.
     */
    private void widgetHub(int page, int col, int row, int scope) {
        final Dialog[] dlg = new Dialog[1];
        final List<View[]> groups = new ArrayList<>();   // {intestazione, schede…}
        final List<String[]> keys = new ArrayList<>();   // testo di ricerca di ogni scheda, gruppo per gruppo
        final List<Integer> kinds = new ArrayList<>();   // 1 You Launcher, 2 delle app
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(4), 0, px(4), px(8));
        int maxW = getResources().getDisplayMetrics().widthPixels - px(72);
        WidgetChoice choice = (type, sz) -> addYouWidget(type, sz, page, col, row);

        final List<boolean[]> open = new ArrayList<>();  // categoria aperta (menu a tendina)
        final Runnable[] filter = new Runnable[1];
        pickerTone = -1;
        previewRefresh.clear();
        for (String[] cat : Widgets.PICKER) {
            View[] g = new View[cat.length];
            String[] k = new String[cat.length];
            final boolean[] op = {false};
            open.add(op);
            g[0] = accordionHeader(cat[0], cat.length - 1, Widgets.categoryIcon(cat[0]), null, op, () -> filter[0].run());
            list.addView(g[0]);
            for (int i = 1; i < cat.length; i++) {
                String[] fam = cat[i].split("\\|");
                g[i] = familyCard(fam, null, maxW, dlg, choice);
                list.addView(g[i]);
                StringBuilder w = new StringBuilder(cat[0]);
                for (String type : fam) w.append(' ').append(Widgets.name(type)).append(' ').append(Widgets.keywords(type));
                k[i] = Text.normalize(w + " you launcher");
            }
            groups.add(g);
            keys.add(k);
            kinds.add(1);
        }
        // spazio tra le categorie chiuse e la parte delle app
        View sp = new View(this);
        list.addView(sp, new LinearLayout.LayoutParams(1, px(6)));

        final PackageManager pm = getPackageManager();
        List<AppWidgetProviderInfo> providers = new ArrayList<>();
        try {
            providers.addAll(awm.getInstalledProviders());
        } catch (Exception ignored) {
        }
        final Map<String, String> appNames = new HashMap<>();
        for (AppWidgetProviderInfo p : providers) {
            String pkg = p.provider.getPackageName();
            if (appNames.containsKey(pkg)) continue;
            String app;
            try {
                app = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
            } catch (Exception e) {
                app = pkg;
            }
            appNames.put(pkg, app);
        }
        final Map<AppWidgetProviderInfo, String> labels = new HashMap<>();
        for (AppWidgetProviderInfo p : providers) labels.put(p, String.valueOf(p.loadLabel(pm)));
        final Collator col2 = Collator.getInstance(T.loc());
        Collections.sort(providers, (x, y) -> {
            int c = col2.compare(appNames.get(x.provider.getPackageName()), appNames.get(y.provider.getPackageName()));
            return c != 0 ? c : col2.compare(labels.get(x), labels.get(y));
        });
        float cell = grids.isEmpty() ? px(80) : Math.max(1f, grids.get(0).getCell());
        float cellH = grids.isEmpty() ? px(80) : Math.max(1f, grids.get(0).getCellH());
        float gap = grids.isEmpty() ? px(12) : grids.get(0).getGap();
        int dpi = getResources().getDisplayMetrics().densityDpi;
        if (!providers.isEmpty()) {
            TextView big = pickerHeader(T.t("Widget delle app"));
            big.setTextColor(th.accent);
            big.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            list.addView(big);
            groups.add(new View[]{big});
            keys.add(new String[]{null});
            open.add(new boolean[]{true});
            kinds.add(-2); // intestazione della parte "delle app": visibile se c'è almeno un widget delle app
        }
        int i = 0;
        while (i < providers.size()) {
            String pkg = providers.get(i).provider.getPackageName();
            int j = i;
            while (j < providers.size() && providers.get(j).provider.getPackageName().equals(pkg)) j++;
            View[] g = new View[j - i + 1];
            String[] k = new String[g.length];
            final boolean[] op = {false};
            open.add(op);
            android.graphics.drawable.Drawable appIcon = null;
            try {
                appIcon = pm.getApplicationIcon(pkg);
            } catch (Exception ignored) {
            }
            g[0] = accordionHeader(appNames.get(pkg), j - i, null, appIcon, op, () -> filter[0].run());
            list.addView(g[0]);
            for (int q = i; q < j; q++) {
                AppWidgetProviderInfo info = providers.get(q);
                g[q - i + 1] = sysCard(info, pm, cell, cellH, gap, dlg, page, col, row);
                list.addView(g[q - i + 1]);
                k[q - i + 1] = Text.normalize(labels.get(info) + " " + appNames.get(pkg) + " " + pkg);
            }
            groups.add(g);
            keys.add(k);
            kinds.add(2);
            i = j;
        }
        TextView empty = new TextView(this);
        empty.setTextColor(th.sub);
        empty.setTypeface(th.bodyFace);
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(px(16), px(40), px(16), px(40));
        empty.setVisibility(View.GONE);
        list.addView(empty);

        // parte fissa in alto: ricerca e filtri
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(px(4), 0, px(4), px(6));
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(px(16), 0, px(12), 0);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(0xFF000000 | th.surfaceHigh);
        pb.setCornerRadius(px(28));
        pill.setBackground(pb);
        ImageView lens = new ImageView(this);
        lens.setImageBitmap(SectionIcons.bitmap(SectionIcons.SEARCH, px(22), th.onTile, th.accent, 0));
        pill.addView(lens, new LinearLayout.LayoutParams(px(22), px(22)));
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setHint(T.t("Cerca widget, app o parole (es. pioggia)"));
        et.setHintTextColor(th.sub);
        et.setTextColor(th.onTile);
        et.setTypeface(th.bodyFace);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        et.setSingleLine(true);
        et.setBackground(null);
        et.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        et.setPadding(px(12), 0, px(4), 0);
        pill.addView(et, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        ImageView clear = new ImageView(this);
        clear.setImageBitmap(SectionIcons.bitmap(SectionIcons.CLOSE, px(20), th.sub, th.sub, 0));
        clear.setContentDescription(T.t("Cancella"));
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> et.setText(""));
        pill.addView(clear, new LinearLayout.LayoutParams(px(32), px(32)));
        header.addView(pill, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(52)));

        final int[] sc = {scope};
        final TextView[] chips = new TextView[3];
        filter[0] = () -> {
            String q = Text.normalize(et.getText().toString().trim());
            String[] words = q.isEmpty() ? new String[0] : q.split("\\s+");
            int shown = 0, shownApps = 0;
            for (int gi = 0; gi < groups.size(); gi++) {
                int kind = kinds.get(gi);
                if (kind < 0) continue;
                View[] g = groups.get(gi);
                String[] k = keys.get(gi);
                boolean scopeOk = sc[0] == 0 || sc[0] == kind;
                // cercando, i gruppi con risultati si aprono da soli
                boolean expanded = open.get(gi)[0] || words.length > 0;
                int vis = 0;
                for (int c = 1; c < g.length; c++) {
                    boolean ok = scopeOk;
                    for (String w : words) if (ok && !k[c].contains(w)) ok = false;
                    g[c].setVisibility(ok && expanded ? View.VISIBLE : View.GONE);
                    if (ok) vis++;
                }
                g[0].setVisibility(vis > 0 ? View.VISIBLE : View.GONE);
                setAccordion(g[0], expanded, words.length > 0 ? vis : -1);
                shown += vis;
                if (kind == 2) shownApps += vis;
            }
            for (int gi = 0; gi < groups.size(); gi++) {
                if (kinds.get(gi) == -2) groups.get(gi)[0].setVisibility(shownApps > 0 && sc[0] == 0 ? View.VISIBLE : View.GONE);
            }
            clear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
            empty.setText(T.t("Nessun widget trovato per") + " «" + et.getText().toString().trim() + "»");
            empty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
            for (int c = 0; c < 3; c++) styleChip(chips[c], c == sc[0]);
        };
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(0, px(10), 0, px(2));
        String[] cl = {T.t("Tutti"), "You Launcher", T.t("Delle app")};
        for (int c = 0; c < 3; c++) {
            final int fc = c;
            TextView chip = new TextView(this);
            chip.setText(cl[c]);
            chip.setTypeface(th.bodyFace);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(px(36));
            chip.setPadding(px(16), 0, px(16), 0);
            chip.setOnClickListener(v -> {
                sc[0] = fc;
                filter[0].run();
                ViewGroup p2 = (ViewGroup) list.getParent();
                if (p2 instanceof android.widget.ScrollView) ((android.widget.ScrollView) p2).scrollTo(0, 0);
            });
            chips[c] = chip;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = px(8);
            chipRow.addView(chip, lp);
        }
        // menu a tendina dello stile: le anteprime di You Launcher si ridisegnano con lo stile scelto
        final String[] toneL = {T.t("Predefinito"), T.t("Tonale"), T.t("Contrasto"), T.t("Accento"), T.t("Trasparente"), T.t("Vetro")};
        final TextView styleBtn = new TextView(this);
        styleBtn.setTypeface(th.bodyFace);
        styleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        styleBtn.setGravity(Gravity.CENTER_VERTICAL);
        styleBtn.setMinHeight(px(36));
        styleBtn.setPadding(px(14), 0, px(10), 0);
        styleBtn.setCompoundDrawablePadding(px(4));
        final Runnable styleLabel = () -> {
            styleBtn.setText(T.t("Stile: ") + toneL[pickerTone + 1]);
            styleChip(styleBtn, pickerTone >= 0);
            android.graphics.drawable.BitmapDrawable ch = new android.graphics.drawable.BitmapDrawable(getResources(),
                    SectionIcons.bitmap(SectionIcons.ARROW_DOWN, px(18), styleBtn.getCurrentTextColor(), styleBtn.getCurrentTextColor(), 0));
            ch.setBounds(0, 0, px(18), px(18));
            styleBtn.setCompoundDrawables(null, null, ch, null);
        };
        styleLabel.run();
        styleBtn.setOnClickListener(v -> {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            String[][] icons = {SectionIcons.WIDGETS, SectionIcons.PALETTE, SectionIcons.BLOCK, SectionIcons.STAR, SectionIcons.WALL, SectionIcons.DROP};
            PixelPopup.show(this, th, v, loc[0] + v.getWidth() / 2, loc[1] + v.getHeight(), icons, toneL, w -> {
                pickerTone = w - 1;
                styleLabel.run();
                for (Runnable r : previewRefresh) r.run();
            });
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chipRow.addView(styleBtn, sl);
        header.removeView(chipRow);
        hs.addView(chipRow);
        header.addView(hs);
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) { filter[0].run(); }
        });
        filter[0].run();
        dlg[0] = Sheet.customWithHeader(this, th, T.t("Widget"), header, list);
        if (dlg[0].getWindow() != null) {
            dlg[0].getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }
    }

    /** Stile scelto nel pannello dei widget (-1 = quello predefinito di ogni widget). */
    private int pickerTone = -1;
    private final List<Runnable> previewRefresh = new ArrayList<>();

    /** Intestazione a tendina: icona, nome, quanti widget contiene e freccia che si gira. */
    private LinearLayout accordionHeader(String title, int count, String[] icon, android.graphics.drawable.Drawable appIcon,
                                         boolean[] open, Runnable changed) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(14), 0, px(12), 0);
        row.setMinimumHeight(px(64));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(24));
        bg.setColor(Theme.alpha(th.onTile, th.light ? 0.05f : 0.07f));
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), bg, null));
        FrameLayout badge = new FrameLayout(this);
        GradientDrawable bb = new GradientDrawable();
        bb.setShape(GradientDrawable.OVAL);
        bb.setColor(Theme.alpha(th.accent, 0.18f));
        badge.setBackground(appIcon == null ? bb : null);
        ImageView iv = new ImageView(this);
        if (appIcon != null) iv.setImageDrawable(appIcon);
        else iv.setImageBitmap(SectionIcons.bitmap(icon, px(22), th.accent, th.accent, 0));
        badge.addView(iv, new FrameLayout.LayoutParams(appIcon != null ? px(40) : px(22), appIcon != null ? px(40) : px(22), Gravity.CENTER));
        row.addView(badge, new LinearLayout.LayoutParams(px(40), px(40)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(px(14), 0, px(8), 0);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(th.onTile);
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setText(count + T.n(count, " widget", " widget"));
        s.setTextColor(th.sub);
        s.setTypeface(th.bodyFace);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        s.setTag(count);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = new ImageView(this);
        chev.setImageBitmap(SectionIcons.bitmap(SectionIcons.ARROW_DOWN, px(22), th.sub, th.sub, 0));
        row.addView(chev, new LinearLayout.LayoutParams(px(22), px(22)));
        row.setTag(new Object[]{chev, s});
        row.setOnClickListener(v -> {
            open[0] = !open[0];
            changed.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(6);
        row.setLayoutParams(lp);
        return row;
    }

    /** Aggiorna freccia, descrizione per l'accessibilità e numero (con la ricerca: quanti risultati). */
    private void setAccordion(View header, boolean expanded, int matches) {
        if (!(header.getTag() instanceof Object[])) return;
        Object[] o = (Object[]) header.getTag();
        View chev = (View) o[0];
        TextView s = (TextView) o[1];
        float target = expanded ? 180f : 0f;
        if (chev.getRotation() != target) chev.animate().rotation(target).setDuration(Motion.QUICK).start();
        int n = matches >= 0 ? matches : (Integer) s.getTag();
        s.setText(n + T.n(n, " widget", " widget"));
        if (Build.VERSION.SDK_INT >= 30) header.setStateDescription(expanded ? T.t("aperto") : T.t("chiuso"));
    }

    /** Filtro a pillola di Material 3: pieno se scelto, a contorno se no. */
    private void styleChip(TextView chip, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(18));
        if (on) {
            g.setColor(th.accent);
            chip.setTextColor(th.onAccent);
        } else {
            g.setColor(Color.TRANSPARENT);
            g.setStroke(Math.max(1, px(1)), Theme.alpha(th.onTile, 0.3f));
            chip.setTextColor(th.onTile);
        }
        chip.setBackground(g);
    }

    /** Scelta di un widget Dot; con {@code only} si mostrano solo quelli disponibili in quella misura. */
    private void widgetPicker(String title, int[] only, WidgetChoice choice) {
        pickerTone = -1;
        previewRefresh.clear();
        final Dialog[] dlg = new Dialog[1];
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(4), 0, px(4), px(8));
        int maxW = getResources().getDisplayMetrics().widthPixels - px(72);
        if (only == null) {
            TextView tip = new TextView(this);
            tip.setText(T.t("Suggerimento: trascina un widget sopra un altro della stessa misura per creare una pila ")
                    + T.t("da scorrere in verticale."));
            tip.setTextColor(th.sub);
            tip.setTypeface(th.bodyFace);
            tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tip.setPadding(px(10), px(4), px(10), 0);
            list.addView(tip);
        }
        // fila di categorie in cima: un tocco porta alla sezione (come le sezioni del cassetto delle app)
        final Map<String, View> heads = new HashMap<>();
        LinearLayout chipsRow = null;
        if (only == null) {
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            chipsRow = new LinearLayout(this);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            chipsRow.setPadding(px(6), px(10), px(6), px(2));
            hs.addView(chipsRow);
            list.addView(hs);
        }
        for (String[] cat : Widgets.PICKER) {
            boolean header = false;
            for (int k = 1; k < cat.length; k++) {
                if (!header) {
                    View h = pickerHeader(cat[0]);
                    list.addView(h);
                    heads.put(cat[0], h);
                    header = true;
                    if (chipsRow != null) {
                        TextView chip = new TextView(this);
                        chip.setText(cat[0]);
                        chip.setTextColor(th.onTile);
                        chip.setTypeface(th.bodyFace);
                        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                        chip.setGravity(Gravity.CENTER);
                        chip.setMinHeight(px(40));
                        chip.setPadding(px(14), 0, px(14), 0);
                        GradientDrawable cg = new GradientDrawable();
                        cg.setCornerRadius(px(20));
                        cg.setColor(Theme.alpha(th.onTile, th.light ? 0.08f : 0.12f));
                        chip.setBackground(cg);
                        chip.setOnClickListener(v -> {
                            // il riquadro scorre fino all'intestazione della categoria
                            View hv = heads.get(cat[0]);
                            ViewGroup p2 = (ViewGroup) list.getParent();
                            if (hv != null && p2 instanceof android.widget.ScrollView) ((android.widget.ScrollView) p2).smoothScrollTo(0, hv.getTop());
                        });
                        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                        cl.rightMargin = px(8);
                        chipsRow.addView(chip, cl);
                    }
                }
                list.addView(familyCard(cat[k].split("\\|"), only, maxW, dlg, choice));
            }
        }
        dlg[0] = Sheet.custom(this, th, title, list);
    }

    /** Widget che dicono la stessa cosa in forme diverse: una scheda sola, con le varianti da scegliere in cima. */
    private View familyCard(String[] types, int[] only, int maxW, Dialog[] dlg, WidgetChoice choice) {
        if (types.length == 1) return youCard(types[0], only == null ? Widgets.sizes(types[0]) : new int[][]{only}, maxW, dlg, choice);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final int[] at = {0};
        final Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            box.removeAllViews();
            LinearLayout card = youCard(types[at[0]], only == null ? Widgets.sizes(types[at[0]]) : new int[][]{only}, maxW, dlg, choice);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < types.length; i++) {
                final int w = i;
                TextView c = new TextView(this);
                c.setText(Widgets.variant(types[i]));
                c.setTypeface(th.bodyFace);
                c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                c.setGravity(Gravity.CENTER);
                c.setMinHeight(px(40));
                c.setPadding(px(14), 0, px(14), 0);
                styleChip(c, i == at[0]);
                c.setSelected(i == at[0]);
                c.setContentDescription(Widgets.name(types[i]));
                c.setOnClickListener(v -> {
                    if (at[0] == w) return;
                    at[0] = w;
                    fill[0].run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = px(8);
                row.addView(c, lp);
            }
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(row);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hl.bottomMargin = px(12);
            card.addView(hs, 0, hl);
            box.addView(card);
            // la variante scelta resta in vista anche se sta in fondo alla fila
            hs.post(() -> hs.scrollTo(Math.max(0, row.getChildAt(at[0]).getLeft() - px(40)), 0));
        };
        fill[0].run();
        return box;
    }

    /** Un widget già sulla home prende un'altra forma della stessa famiglia; posto e misura non cambiano. */
    private void chooseVariant(Item it, String[] fam) {
        String[] n = new String[fam.length];
        for (int i = 0; i < n.length; i++) n[i] = Widgets.name(fam[i]);
        Sheet.list(this, th, T.t("Cambia variante"), n, Arrays.asList(fam).indexOf(it.type), w -> {
            if (fam[w].equals(it.type)) return;
            if (it.tone == Widgets.defaultTone(it.type)) it.tone = Widgets.defaultTone(fam[w]);
            it.type = fam[w];
            saveLayout();
            buildPages();
        });
    }

    /** Scheda di un widget di You Launcher: anteprima, nome e misure da toccare. */
    private LinearLayout youCard(String type, int[][] sizes, int maxW, Dialog[] dlg, WidgetChoice choice) {
        final int[][] fsizes = sizes;
        LinearLayout card = pickerCard();
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setImageBitmap(widgetPreview(type, sizes[0], maxW, px(150)));
        previewRefresh.add(() -> iv.setImageBitmap(widgetPreview(type, fsizes[0], maxW, px(150))));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        il.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(iv, il);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        row2.setPadding(0, px(10), 0, 0);
        TextView name = new TextView(this);
        name.setText(Widgets.name(type));
        name.setTextColor(th.onTile);
        name.setTypeface(th.bodyFace);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        // con più di due misure il nome sta sopra e le misure sotto: niente nomi spezzati su due righe
        LinearLayout chips = row2;
        if (sizes.length > 2) {
            row2.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            row2.setOrientation(LinearLayout.VERTICAL);
            row2.setGravity(Gravity.START);
            chips = new LinearLayout(this);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            chips.setPadding(0, px(8), 0, 0);
            // tante misure su uno schermo stretto: la riga scorre
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(chips);
            row2.addView(hs);
        } else {
            row2.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        // misure sempre dalla più piccola alla più grande; quella predefinita (tocco sulla scheda) è evidenziata
        final int[] def = sizes[0];
        int[][] ordered = sizes.clone();
        java.util.Arrays.sort(ordered, (x, y) -> x[0] * x[1] != y[0] * y[1]
                ? Integer.compare(x[0] * x[1], y[0] * y[1]) : Integer.compare(x[0], y[0]));
        boolean firstChip = true;
        for (int[] sz : ordered) {
            TextView chip = new TextView(this);
            chip.setText(sz[0] + "×" + sz[1]);
            chip.setTypeface(th.labelFace);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTextColor(th.onTile);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(px(40));
            chip.setMinWidth(px(48));
            chip.setPadding(px(10), px(8), px(10), px(8));
            GradientDrawable cb = new GradientDrawable();
            cb.setCornerRadius(px(20));
            cb.setColor(Theme.alpha(th.onTile, th.light ? 0.08f : 0.12f));
            if (sz == def) cb.setStroke(Math.max(1, px(1.5f)), th.accent);
            chip.setBackground(cb);
            chip.setContentDescription(Widgets.name(type) + " " + sz[0] + " × " + sz[1]);
            chip.setOnClickListener(v -> {
                if (dlg[0] != null) dlg[0].dismiss();
                choice.pick(type, sz);
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.leftMargin = chips == row2 || !firstChip ? px(6) : 0;
            firstChip = false;
            chips.addView(chip, cl);
        }
        card.addView(row2);
        card.setOnClickListener(v -> {
            if (dlg[0] != null) dlg[0].dismiss();
            choice.pick(type, fsizes[0]);
        });
        return card;
    }

    static boolean hasSize(int[][] sizes, int w, int h) {
        for (int[] z : sizes) if (z[0] == w && z[1] == h) return true;
        return false;
    }

    private void addYouWidget(String type, int[] s, int page, int col, int row) {
        int tone = pickerTone >= 0 ? pickerTone : Widgets.defaultTone(type);
        Item it = new Item(type, col, row, s[0], s[1], tone, page);
        addItem(it, page, col, row);
        configureNew(it);
    }

    private TextView pickerHeader(String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTypeface(th.labelFace);
        t.setTextColor(th.accentText);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setPadding(px(10), px(16), px(10), px(8));
        return t;
    }

    private LinearLayout pickerCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(14), px(14), px(14), px(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(24));
        bg.setColor(Theme.alpha(th.onTile, th.light ? 0.05f : 0.06f));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(10);
        card.setLayoutParams(lp);
        return card;
    }

    private static Object[] savedWeather;

    /**
     * Meteo d'esempio solo per disegnare le anteprime quando il meteo vero non è ancora attivo:
     * così si vede com'è il widget invece di "Tocca per il meteo". on = false rimette i valori veri.
     */
    private static void demoWeather(boolean on) {
        if (on) {
            savedWeather = new Object[]{State.wOk, State.wTemp, State.wCode, State.wMax, State.wMin, State.wCity,
                    State.dCode, State.dMax, State.dMin, State.dName, State.hTemp, State.hCode, State.hLabel, State.hTime,
                    State.sunrise, State.sunset, State.sunriseMs, State.sunsetMs, State.uvMax};
            State.wOk = true;
            State.wTemp = 14;
            State.wCode = 2;
            State.wMax = 16;
            State.wMin = 8;
            State.wCity = "";
            State.dCode = new int[]{2, 3, 61, 0, 1, 2, 3};
            State.dMax = new int[]{16, 15, 12, 17, 18, 16, 14};
            State.dMin = new int[]{8, 9, 7, 6, 8, 9, 8};
            String[] dn = new String[7];
            Calendar c = Calendar.getInstance();
            for (int i = 0; i < 7; i++) {
                dn[i] = new java.text.SimpleDateFormat("EEE", T.loc()).format(c.getTime()).replace(".", "");
                c.add(Calendar.DAY_OF_YEAR, 1);
            }
            State.dName = dn;
            int n = 8;
            State.hTemp = new int[n];
            State.hCode = new int[n];
            State.hLabel = new String[n];
            State.hTime = new long[n];
            Calendar h = Calendar.getInstance();
            h.set(Calendar.MINUTE, 0);
            int[] tt = {14, 15, 15, 13, 12, 11, 10, 10}, cc = {2, 2, 3, 3, 61, 61, 3, 2};
            for (int i = 0; i < n; i++) {
                State.hTemp[i] = tt[i];
                State.hCode[i] = cc[i];
                State.hTime[i] = h.getTimeInMillis();
                State.hLabel[i] = String.valueOf(h.get(Calendar.HOUR_OF_DAY));
                h.add(Calendar.HOUR_OF_DAY, 1);
            }
            State.sunrise = "07:58";
            State.sunset = "16:42";
            State.sunriseMs = (7 * 60 + 58) * 60000L;
            State.sunsetMs = (16 * 60 + 42) * 60000L;
            State.uvMax = 1;
        } else if (savedWeather != null) {
            Object[] o = savedWeather;
            State.wOk = (Boolean) o[0];
            State.wTemp = (Integer) o[1];
            State.wCode = (Integer) o[2];
            State.wMax = (Integer) o[3];
            State.wMin = (Integer) o[4];
            State.wCity = (String) o[5];
            State.dCode = (int[]) o[6];
            State.dMax = (int[]) o[7];
            State.dMin = (int[]) o[8];
            State.dName = (String[]) o[9];
            State.hTemp = (int[]) o[10];
            State.hCode = (int[]) o[11];
            State.hLabel = (String[]) o[12];
            State.hTime = (long[]) o[13];
            State.sunrise = (String) o[14];
            State.sunset = (String) o[15];
            State.sunriseMs = (Long) o[16];
            State.sunsetMs = (Long) o[17];
            State.uvMax = (Integer) o[18];
            savedWeather = null;
        }
    }

    /** Anteprima di un widget Dot disegnata alla misura reale e poi rimpicciolita. */
    private Bitmap widgetPreview(String type, int[] size, int maxW, int maxH) {
        float cell = grids.isEmpty() ? 0 : grids.get(0).getCell();
        float cellH = grids.isEmpty() ? 0 : grids.get(0).getCellH();
        float gap = grids.isEmpty() ? px(12) : grids.get(0).getGap();
        if (cell <= 0) cell = (getResources().getDisplayMetrics().widthPixels - px(32) - gap * (TileGrid.COLS - 1)) / TileGrid.COLS;
        if (cellH <= 0) cellH = cell;
        int w = Math.max(1, Math.round(size[0] * cell + (size[0] - 1) * gap));
        int h = Math.max(1, Math.round(size[1] * cellH + (size[1] - 1) * gap));
        Item it = new Item(type, 0, 0, size[0], size[1], pickerTone >= 0 ? pickerTone : Widgets.defaultTone(type), 0);
        switch (type) {
            case "countdown":
                WData.put(it, "t", T.t("Vacanze"));
                WData.put(it, "d", String.valueOf(System.currentTimeMillis() + 12L * 86400000L));
                break;
            case "note": WData.put(it, "t", T.t("Comprare il pane e ritirare il pacco")); break;
            case "counter":
                WData.put(it, "n", "3");
                WData.put(it, "t", T.t("Caffè"));
                break;
            case "world_clock": WData.put(it, "z", WData.DEFAULT_ZONES); break;
        }
        return renderWidget(it, w, h, maxW, maxH);
    }

    /** Disegna un widget alla misura w × h e lo rimpicciolisce per stare in maxW × maxH. */
    private Bitmap renderWidget(Item it, int w, int h, int maxW, int maxH) {
        String type = it.type;
        WidgetTile v = new WidgetTile(this, it, th, h24);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        boolean demo = !State.wOk && (type.startsWith("weather") || "sun".equals(type));
        if (demo) demoWeather(true);
        try {
            v.draw(new Canvas(b));
        } finally {
            if (demo) demoWeather(false);
        }
        float sc = Math.min(1f, Math.min(maxW / (float) w, maxH / (float) h));
        if (sc < 1f) {
            Bitmap s2 = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * sc)), Math.max(1, Math.round(h * sc)), true);
            b.recycle();
            b = s2;
        }
        return b;
    }

    private void pickAppForHome(int page, int col, int row) {
        if (allApps.isEmpty()) return;
        String[] labels = new String[allApps.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = allApps.get(i).label;
        Sheet.list(this, th, T.t("Aggiungi app"), labels, -1, w -> addAppToHome(allApps.get(w), page, col, row));
    }

    private void addAppToHome(AppEntry a, int page, int col, int row) {
        Item it = new Item("app", col, row, 1, 1, 0, page);
        it.data = a.key;
        addItem(it, page, col, row);
    }

    // ---------- widget di sistema ----------

    private void pickSysWidget(int page, int col, int row) {
        widgetHub(page, col, row, 2);
    }

    /** Anteprima di un widget di sistema, caricata in sottofondo, con il testo sotto. */
    private LinearLayout previewCard(AppWidgetProviderInfo info, String text) {
        final int dpi = getResources().getDisplayMetrics().densityDpi;
        LinearLayout card = pickerCard();
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(px(140));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        card.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(110)));
        bg(appExec, () -> {
            android.graphics.drawable.Drawable d = null;
            try {
                d = info.loadPreviewImage(this, dpi);
                if (d == null) d = info.loadIcon(this, dpi);
            } catch (Exception ignored) {
            }
            final android.graphics.drawable.Drawable fd = d;
            if (fd != null) ui.post(() -> iv.setImageDrawable(fd));
        });
        TextView name = isolaText(text, 14);
        name.setPadding(0, px(8), 0, 0);
        card.addView(name);
        return card;
    }

    /** Scheda di un widget di sistema: anteprima caricata in sottofondo, nome e misura. */
    private LinearLayout sysCard(AppWidgetProviderInfo info, PackageManager pm, float cell, float cellH, float gap,
                                 Dialog[] dlg, int page, int col, int row) {
        int w = Math.max(1, Math.min(TileGrid.COLS, (int) Math.ceil((info.minWidth + gap) / (cell + gap))));
        int h = Math.max(1, (int) Math.ceil((info.minHeight + gap) / (cellH + gap)));
        LinearLayout card = previewCard(info, info.loadLabel(pm) + "   ·   " + w + "×" + h);
        card.setOnClickListener(v -> {
            if (dlg[0] != null) dlg[0].dismiss();
            pendingPage = page;
            pendingCol = col;
            pendingRow = row;
            bindWidget(info);
        });
        return card;
    }

    private void bindWidget(AppWidgetProviderInfo info) {
        bindWidget(info, host.allocateAppWidgetId());
    }

    private void bindWidget(AppWidgetProviderInfo info, int id) {
        prefs.edit().putString("pendPos", pendingPage + "," + pendingCol + "," + pendingRow).apply();
        pendingWidgetId = id;
        boolean ok;
        try {
            ok = awm.bindAppWidgetIdIfAllowed(id, info.getProfile(), info.provider, null);
        } catch (Exception e) {
            ok = false;
        }
        if (ok) {
            configureOrAdd(id);
        } else {
            Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile());
            try {
                startActivityForResult(i, REQ_BIND);
            } catch (Exception e) {
                cancelPending();
                toast(T.t("Impossibile aggiungere il widget"));
            }
        }
    }

    private void configureOrAdd(int id) {
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
        if (info == null) {
            cancelPending();
            return;
        }
        if (mustConfigure(info)) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null);
                return;
            } catch (Exception ignored) {
            }
        }
        finishAdd(id);
    }

    /** Vero se il widget va regolato prima di aggiungerlo: da Android 12 molti dicono che si può fare anche dopo. */
    private static boolean mustConfigure(AppWidgetProviderInfo info) {
        if (info.configure == null) return false;
        return Build.VERSION.SDK_INT < 31 || !canReconfigure(info) || (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) == 0;
    }

    private static boolean canReconfigure(AppWidgetProviderInfo info) {
        return Build.VERSION.SDK_INT >= 28 && info != null && info.configure != null && (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0;
    }

    /** "Configura" nel menu di un widget di sistema, se la sua app lo permette. */
    private void configureItem(Item w, List<String> labels, List<Runnable> acts) {
        final int id;
        try {
            id = Integer.parseInt(w.data);
        } catch (NumberFormatException e) {
            return;
        }
        if (!canReconfigure(awm.getAppWidgetInfo(id))) return;
        labels.add(T.t("Configura"));
        acts.add(() -> {
            try {
                host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_RECONF, null);
            } catch (Exception e) {
                toast(T.t("L'app non permette di configurarlo"));
            }
        });
    }

    /** Widget chiesti da un'altra app con "Aggiungi alla schermata Home": qui si collegano, si configurano se serve e trovano posto. */
    private void consumePendingWidgets() {
        Set<String> pend = prefs.getStringSet("pendingWid", null);
        if (pend == null || pend.isEmpty() || grids.isEmpty() || pendingWidgetId != -1) return;
        String next = pend.iterator().next();
        Set<String> rest = new HashSet<>(pend);
        rest.remove(next);
        prefs.edit().putStringSet("pendingWid", rest).apply(); // uno alla volta: ognuno può chiedere di essere configurato
        String[] w = next.split("\\|"); // numero, profilo, chi lo disegna
        pendingPage = pager.getCurrent();
        pendingCol = pendingRow = 0;
        try {
            for (AppWidgetProviderInfo info : awm.getInstalledProvidersForProfile(userManager().getUserForSerialNumber(Long.parseLong(w[1])))) {
                if (!info.provider.flattenToString().equals(w[2])) continue;
                bindWidget(info, Integer.parseInt(w[0]));
                return;
            }
            host.deleteAppWidgetId(Integer.parseInt(w[0])); // l'app è stata tolta nel frattempo
        } catch (Exception e) {
            toast(T.t("Impossibile aggiungere il widget"));
        }
    }

    private void finishAdd(int id) {
        prefs.edit().remove("pendPos").apply();
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
        if (info == null) {
            cancelPending();
            return;
        }
        float cell = grids.isEmpty() ? 80 * dp : grids.get(0).getCell();
        float cellH = grids.isEmpty() ? 80 * dp : grids.get(0).getCellH();
        float gap = grids.isEmpty() ? 12 * dp : grids.get(0).getGap();
        int w = Math.max(1, Math.min(TileGrid.COLS, (int) Math.ceil((info.minWidth + gap) / (cell + gap))));
        int h = Math.max(1, Math.min(rows(), (int) Math.ceil((info.minHeight + gap) / (cellH + gap))));
        if (Build.VERSION.SDK_INT >= 31) { // la misura in celle che l'app consiglia, se la dice
            if (info.targetCellWidth > 0) w = Math.min(TileGrid.COLS, Math.max(w, info.targetCellWidth));
            if (info.targetCellHeight > 0) h = Math.min(rows(), Math.max(h, info.targetCellHeight));
        }
        Item it = new Item("sys", pendingCol, pendingRow, w, h, 0, pendingPage);
        it.data = String.valueOf(id);
        pendingWidgetId = -1;
        addItem(it, pendingPage, pendingCol, pendingRow);
    }

    private void cancelPending() {
        prefs.edit().remove("pendPos").apply();
        if (pendingWidgetId != -1) {
            try {
                host.deleteAppWidgetId(pendingWidgetId);
            } catch (Exception ignored) {
            }
        }
        pendingWidgetId = -1;
    }

    private void updateSysWidgetSizes() {
        if (grids.isEmpty()) return;
        float cell = grids.get(0).getCell(), cellH = grids.get(0).getCellH(), gap = grids.get(0).getGap();
        if (cell <= 0) return;
        for (Item it : Item.leaves(items)) {
            if (!it.isSys()) continue;
            try {
                int id = Integer.parseInt(it.data);
                int wdp = Math.round((it.w * cell + (it.w - 1) * gap) / dp);
                int hdp = Math.round((it.h * cellH + (it.h - 1) * gap) / dp);
                Bundle o = new Bundle();
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wdp);
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wdp);
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hdp);
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hdp);
                awm.updateAppWidgetOptions(id, o);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_AUTH) {
            Runnable ok = pendingAuth;
            pendingAuth = null;
            if (res == RESULT_OK && ok != null) {
                authUntil = System.currentTimeMillis() + 60000;
                ok.run();
            }
            return;
        }
        if (req == REQ_EXPORT || req == REQ_IMPORT) {
            if (res != RESULT_OK || data == null || data.getData() == null) return;
            Uri uri = data.getData();
            try {
                if (req == REQ_EXPORT) {
                    Backup.export(this, prefs, uri);
                    toast(T.t("Configurazione esportata"));
                } else {
                    int dropped = Backup.restore(this, prefs, uri);
                    toast(dropped > 0
                            ? T.t("Configurazione importata. ") + dropped + T.n(dropped, " widget di sistema va riaggiunto", " widget di sistema vanno riaggiunti")
                            : T.t("Configurazione importata"));
                    recreate();
                }
            } catch (Backup.NewerVersion e) {
                toast(T.t("Il file viene da una versione più recente di You Launcher: aggiorna l'app"));
            } catch (Exception e) {
                toast(req == REQ_EXPORT ? T.t("Esportazione non riuscita") : T.t("File di configurazione non valido"));
            }
            return;
        }
        if (req == REQ_ICON || req == REQ_FONT) {
            if (res != RESULT_OK || data == null || data.getData() == null) return;
            if (req == REQ_ICON) saveIconImage(data.getData());
            else saveFont(data.getData());
            return;
        }
        if (req == REQ_PHOTO) {
            Item it = pendingPhoto;
            pendingPhoto = null;
            if (res != RESULT_OK || data == null || data.getData() == null || it == null) return;
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            Photos.forget(uri.toString());
            WData.put(it, "u", uri.toString());
            saveLayout();
            if (it.view != null) it.view.invalidate();
            return;
        }
        if (req == REQ_POP_BIND || req == REQ_POP_CONFIG) {
            restorePendingPopup(data);
            if (res != RESULT_OK || popId == -1) cancelPopup();
            else if (req == REQ_POP_BIND) configurePopup(popId);
            else finishPopup(popId);
            return;
        }
        if ((req == REQ_BIND || req == REQ_CONFIG) && data != null) {
            // se il launcher è stato chiuso nel frattempo, l'id e la posizione si recuperano qui
            int id = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
            if (id != -1) pendingWidgetId = id;
        }
        if ((req == REQ_BIND || req == REQ_CONFIG) && pendingWidgetId != -1 && prefs.contains("pendPos")) {
            String[] pp = prefs.getString("pendPos", "0,0,0").split(",");
            try {
                pendingPage = Integer.parseInt(pp[0]);
                pendingCol = Integer.parseInt(pp[1]);
                pendingRow = Integer.parseInt(pp[2]);
            } catch (Exception ignored) {
            }
        }
        if (req == REQ_BIND) {
            if (res == RESULT_OK && pendingWidgetId != -1) configureOrAdd(pendingWidgetId);
            else cancelPending();
        } else if (req == REQ_CONFIG) {
            if (res == RESULT_OK && pendingWidgetId != -1) finishAdd(pendingWidgetId);
            else cancelPending();
        }
    }

    // ---------- app ----------

    private final Runnable reloadApps = this::loadApps;

    private void reloadAppsSoon() {
        ui.removeCallbacks(reloadApps);
        ui.postDelayed(reloadApps, 400);
    }

    private void loadApps() {
        syncShapes(); // le icone preparate in background nascono già con la forma giusta
        bg(appExec, () -> {
            List<AppEntry> list = new ArrayList<>();
            try {
                final UserHandle me = android.os.Process.myUserHandle();
                final android.os.UserManager um = (android.os.UserManager) getSystemService(USER_SERVICE);
                for (UserHandle u : Private.profiles(launcherApps)) {
                    for (LauncherActivityInfo i : launcherApps.getActivityList(null, u)) {
                        ComponentName cn = i.getComponentName();
                        if (cn.getPackageName().equals(getPackageName())) continue;
                        AppEntry a = new AppEntry();
                        a.label = String.valueOf(i.getLabel());
                        a.component = cn;
                        a.user = u;
                        // le app del profilo di lavoro hanno una chiave distinta (stessa app, utente diverso)
                        a.key = u.equals(me) ? cn.flattenToString()
                                : cn.flattenToString() + "#" + (um != null ? um.getSerialNumberForUser(u) : u.hashCode());
                        try {
                            ApplicationInfo ai = i.getApplicationInfo();
                            a.cat = ai.category;
                            a.game = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
                            a.paused = (ai.flags & ApplicationInfo.FLAG_SUSPENDED) != 0;
                        } catch (Exception ignored) {
                        }
                        try {
                            a.icon = i.getIcon(0);
                        } catch (Exception ignored) {
                        }
                        list.add(a);
                    }
                }
            } catch (Exception ignored) {
            }
            // nomi scelti dall'utente
            Map<String, String> names = jsonMap(prefs.getString("customLabels", "{}"));
            for (AppEntry a : list) {
                a.origLabel = a.label;
                String n = names.get(a.key);
                if (n != null && !n.isEmpty()) a.label = n;
            }
            final Collator col = Collator.getInstance(T.loc());
            Collections.sort(list, (x, y) -> col.compare(x.label, y.label));
            Map<String, AppEntry> lookup = new HashMap<>();
            for (AppEntry a : list) lookup.put(a.key, a);
            iconLookup = lookup;
            // icone del cassetto e del dock preparate in background: il cassetto si apre senza scatti
            final Map<String, Bitmap> pre = new HashMap<>();
            final int size = px(54 * AppTile.SCALE);
            final String style = prefs.getString("icons", IconFactory.AUTO);
            final Set<String> reds = new HashSet<>(prefs.getStringSet("redApps", new HashSet<>()));
            final Set<String> origs = new HashSet<>(prefs.getStringSet("origApps", new HashSet<>()));
            final Set<String> glyphs = new HashSet<>(prefs.getStringSet("glyphApps", new HashSet<>()));
            final IconPacks pack = IconPacks.load(this, prefs.getString("iconPack", ""));
            for (AppEntry a : list) {
                if (a.icon == null) continue;
                try {
                    int mode = origs.contains(a.key) ? IconFactory.MODE_ORIGINAL
                            : glyphs.contains(a.key) ? IconFactory.MODE_GLYPH : IconFactory.MODE_AUTO;
                    pre.put(a.key + "@" + size, makeIcon(a, size, style, reds.contains(a.key), mode, pack));
                } catch (Exception | OutOfMemoryError ignored) {
                    // memoria finita: le icone mancanti si creano più tardi, quando servono
                }
            }
            ui.post(() -> {
                iconPack = pack;
                allApps.clear();
                allApps.addAll(list);
                appsByKey.clear();
                Map<String, String> pkgNames = new HashMap<>();
                for (AppEntry a : list) {
                    appsByKey.put(a.key, a);
                    if (!pkgNames.containsKey(a.component.getPackageName())) pkgNames.put(a.component.getPackageName(), a.label);
                }
                Usage.names = pkgNames;
                iconCache.evictAll();
                for (Map.Entry<String, Bitmap> e : pre.entrySet()) iconCache.put(e.getKey(), e.getValue());
                refreshDrawer();
                buildDock();
                refreshAppViews();
            });
        });
    }

    private volatile Map<String, AppEntry> iconLookup = new HashMap<>();
    private volatile Map<String, String> customIcons;

    private Map<String, String> customIcons() {
        Map<String, String> m = customIcons;
        if (m == null) customIcons = m = jsonMap(prefs.getString("customIcons", "{}"));
        return m;
    }

    static Map<String, String> jsonMap(String json) {
        Map<String, String> out = new HashMap<>();
        try {
            JSONObject o = new JSONObject(json);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                out.put(k, o.optString(k));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void putJson(String pref, String key, String value) {
        try {
            JSONObject o = new JSONObject(prefs.getString(pref, "{}"));
            if (value == null) o.remove(key);
            else o.put(key, value);
            prefs.edit().putString(pref, o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** Forma scelta per le singole app o per la loro sezione (chiave dell'app → forma); si legge anche in background. */
    private volatile Map<String, Integer> shapeMap = new HashMap<>();

    /** Ricalcola le forme (prima la scelta della sezione, poi quella dell'app) e rifà solo le icone cambiate. */
    private void syncShapes() {
        Map<String, Integer> m = new HashMap<>();
        if (sections != null) {
            for (Sections.Section s : sections.list) {
                if (s.shape < 0) continue;
                for (Sections.Entry e : s.entries) {
                    if (e.isFolder()) for (String k : e.apps) m.put(k, s.shape);
                    else m.put(e.app, s.shape);
                }
            }
        }
        for (Map.Entry<String, String> e : jsonMap(prefs.getString("iconShapes", "{}")).entrySet()) {
            int v = Shapes.parse(e.getValue(), Shapes.INHERIT);
            if (v >= 0) m.put(e.getKey(), v);
        }
        Map<String, Integer> old = shapeMap;
        if (m.equals(old)) return;
        shapeMap = m;
        if (allApps.isEmpty()) return;
        for (String ck : iconCache.snapshot().keySet()) {
            int at = ck.lastIndexOf('@');
            String k = at > 0 ? ck.substring(0, at) : ck;
            if (!java.util.Objects.equals(m.get(k), old.get(k))) iconCache.remove(ck);
        }
        buildDock();
        refreshAppViews();
    }

    private Bitmap makeIcon(AppEntry a, int size, String style, boolean red, int mode, IconPacks pack) {
        return shapedIcon(a, size, style, red, mode, pack, shapeMap.get(a.key));
    }

    private Bitmap shapedIcon(AppEntry a, int size, String style, boolean red, int mode, IconPacks pack, Integer shape) {
        IconFactory.own.set(shape);
        try {
            Bitmap b = plainIcon(a, size, style, red, mode, pack);
            return a.paused ? IconFactory.grey(b) : b;
        } finally {
            IconFactory.own.remove();
        }
    }

    private Bitmap plainIcon(AppEntry a, int size, String style, boolean red, int mode, IconPacks pack) {
        String ci = customIcons().get(a.key);
        if (ci != null) {
            if (ci.startsWith("file:")) {
                Bitmap src = BitmapFactory.decodeFile(new java.io.File(getFilesDir(), "icons/" + ci.substring(5)).getPath());
                if (src != null) return IconFactory.custom(src, size);
            } else if (ci.startsWith("app:")) {
                AppEntry o = iconLookup.get(ci.substring(4));
                if (o != null && o != a && !o.key.equals(a.key)) {
                    return plainIcon(o, size, style, red, mode, pack);
                }
            }
        }
        if (pack != null && !red && mode == IconFactory.MODE_AUTO) {
            Drawable pd = pack.iconFor(a.component);
            if (pd != null) return IconFactory.fromPack(pd, size, th);
        }
        return IconFactory.make(a.icon, size, style, red, mode, th);
    }

    private int iconMode(String key) {
        if (prefs.getStringSet("origApps", new HashSet<>()).contains(key)) return IconFactory.MODE_ORIGINAL;
        if (prefs.getStringSet("glyphApps", new HashSet<>()).contains(key)) return IconFactory.MODE_GLYPH;
        return IconFactory.MODE_AUTO;
    }

    // ---------- forme di icone e widget ----------

    private interface ShapePreview {
        Bitmap of(int shape, int size);
    }

    /** Griglia di esempi da toccare; first = scelte in più prima delle forme (Come il tema, Automatica). */
    private void shapePicker(String title, int[] first, int cur, ShapePreview pv, java.util.function.IntConsumer cb) {
        final Dialog[] d = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(4), px(4), px(4), px(12));
        int n = first.length + Shapes.COUNT, cols = 4, ps = px(56);
        LinearLayout row = null;
        for (int i = 0; i < (n + cols - 1) / cols * cols; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                box.addView(row);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(px(3), px(3), px(3), px(3));
            if (i >= n) {
                row.addView(new View(this), lp);
                continue;
            }
            final int id = i < first.length ? first[i] : i - first.length;
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setPadding(px(4), px(12), px(4), px(10));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(px(20));
            bg.setColor(Theme.alpha(id == cur ? th.accent : th.onTile, id == cur ? 0.22f : 0.06f));
            if (id == cur) bg.setStroke(px(2), th.accent);
            c.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), bg, bg));
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(pv.of(id, ps));
            c.addView(iv, new LinearLayout.LayoutParams(ps, ps));
            TextView t = new TextView(this);
            t.setText(Shapes.name(id));
            t.setTextColor(th.onTile);
            t.setTypeface(th.bodyFace);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(2);
            t.setPadding(0, px(8), 0, 0);
            c.addView(t);
            c.setOnClickListener(v -> {
                if (d[0] != null) d[0].dismiss();
                if (id != cur) cb.accept(id);
            });
            row.addView(c, lp);
        }
        d[0] = Sheet.custom(this, th, title, box);
    }

    /** L'icona vera di un'app con ogni forma; INHERIT = come sarebbe senza la scelta. */
    private ShapePreview iconPreview(AppEntry a, int inherited) {
        return (id, size) -> {
            int s = id < 0 ? inherited : id;
            if (a == null || a.icon == null) return Shapes.sample(s, size, th.accent);
            try {
                return shapedIcon(a, size, prefs.getString("icons", IconFactory.AUTO), isRed(a.key), iconMode(a.key), iconPack, s);
            } catch (Exception | OutOfMemoryError e) {
                return Shapes.sample(s, size, th.accent);
            }
        };
    }

    private void iconShapeMenu() {
        String[] opts = {T.t("Tutte le icone"), T.t("Le app di una sezione"), T.t("Una singola app"), T.t("Togli le scelte a parte")};
        Sheet.list(this, th, T.t("Forma delle icone"), opts, -1, w -> {
            if (w == 0) {
                AppEntry a = allApps.isEmpty() ? null : allApps.get(0);
                shapePicker(T.t("Tutte le icone"), new int[0], IconFactory.shape, iconPreview(a, IconFactory.shape), id -> {
                    prefs.edit().putInt("iconShape", id).apply();
                    recreate();
                });
            } else if (w == 1) {
                pickSection(T.t("Le app di una sezione"), this::chooseSectionShape);
            } else if (w == 2) {
                String[] names = new String[allApps.size()];
                Bitmap[] icons = new Bitmap[names.length];
                for (int i = 0; i < names.length; i++) {
                    names[i] = allApps.get(i).label;
                    icons[i] = iconFor(allApps.get(i).key, px(54 * AppTile.SCALE));
                }
                Sheet.list(this, th, T.t("Una singola app"), names, icons, -1, x -> {
                    if (x < allApps.size()) chooseAppShape(allApps.get(x));
                }, null);
            } else {
                for (Sections.Section s : sections.list) s.shape = Shapes.INHERIT;
                sections.save();
                prefs.edit().remove("iconShapes").apply();
                rebuildDrawer();
                toast(T.t("Tutte le icone hanno la forma generale"));
            }
        });
    }

    private void chooseSectionShape(Sections.Section s) {
        AppEntry a = null;
        for (Sections.Entry e : s.entries) {
            if (a == null) a = appsByKey.get(e.isFolder() ? (e.apps.isEmpty() ? "" : e.apps.get(0)) : e.app);
        }
        shapePicker(T.t("Forma delle icone") + " · " + T.t(s.name), new int[]{Shapes.INHERIT}, s.shape,
                iconPreview(a, IconFactory.shape), id -> {
                    s.shape = id;
                    sections.save();
                    rebuildDrawer();
                });
    }

    private void chooseAppShape(AppEntry a) {
        Sections.Section s = sections.sectionOf(a.key);
        int cur = Shapes.parse(jsonMap(prefs.getString("iconShapes", "{}")).get(a.key), Shapes.INHERIT);
        shapePicker(a.label, new int[]{Shapes.INHERIT}, cur,
                iconPreview(a, s != null && s.shape >= 0 ? s.shape : IconFactory.shape), id -> {
                    putJson("iconShapes", a.key, id < 0 ? null : String.valueOf(id));
                    rebuildDrawer();
                });
    }

    private static boolean hasOwnShape(Item it) {
        return !it.isSys() && Widgets.free(it.type) && !WData.get(it, "shape", "").isEmpty();
    }

    private void widgetShapeMenu() {
        final ShapePreview pv = (id, size) -> Shapes.sample(id == Shapes.INHERIT ? WidgetTile.globalShape : id, size, th.accent);
        String[] opts = {T.t("Tutti i widget"), T.t("Una categoria di widget"), T.t("Togli le scelte a parte")};
        Sheet.list(this, th, T.t("Forma dei widget"), opts, -1, w -> {
            if (w == 0) {
                shapePicker(T.t("Tutti i widget"), new int[]{Shapes.AUTO}, WidgetTile.globalShape, pv, id -> {
                    WidgetTile.globalShape = id;
                    prefs.edit().putInt("widgetShape", id).apply();
                    refreshTiles(null);
                });
            } else if (w == 1) {
                String[] names = new String[Widgets.CATEGORIES.length];
                for (int i = 0; i < names.length; i++) names[i] = Widgets.CATEGORIES[i][0];
                Sheet.list(this, th, T.t("Una categoria di widget"), names, -1, c -> {
                    String key = Widgets.CAT_KEYS[c];
                    shapePicker(names[c], new int[]{Shapes.INHERIT, Shapes.AUTO},
                            Shapes.parse(WidgetTile.categoryShapes.get(key), Shapes.INHERIT), pv, id -> {
                                putJson("widgetCatShapes", key, id == Shapes.INHERIT ? null : String.valueOf(id));
                                WidgetTile.categoryShapes = jsonMap(prefs.getString("widgetCatShapes", "{}"));
                                refreshTiles(null);
                            });
                });
            } else {
                prefs.edit().remove("widgetCatShapes").apply();
                WidgetTile.categoryShapes = new HashMap<>();
                for (Item it : Item.leaves(items)) if (hasOwnShape(it)) WData.put(it, "shape", "");
                saveLayout();
                refreshTiles(null);
                toast(T.t("Tutti i widget hanno la forma generale"));
            }
        });
    }

    // =====================================================================
    // Temi salvati
    // =====================================================================

    private JSONArray savedThemes() {
        try {
            return new JSONArray(prefs.getString("themes", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Temi salvati dall'utente, poi quelli pronti. */
    private List<JSONObject> allThemes() {
        List<JSONObject> l = new ArrayList<>();
        JSONArray a = savedThemes();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) l.add(a.optJSONObject(i));
        l.addAll(Arrays.asList(Looks.ready()));
        return l;
    }

    private JSONObject themeById(String id) {
        for (JSONObject o : allThemes()) if (id.equals(o.optString("id"))) return o;
        return null;
    }

    /** Aggiunge, sostituisce (stesso id) o toglie (look null) un tema salvato. */
    private void storeTheme(String id, JSONObject look) {
        JSONArray a = savedThemes(), out = new JSONArray();
        boolean done = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (!id.equals(o.optString("id"))) out.put(o);
            else if (look != null) {
                out.put(look);
                done = true;
            }
        }
        if (look != null && !done) out.put(look);
        prefs.edit().putString("themes", out.toString()).apply();
    }

    private JSONObject currentLook() {
        return Looks.capture(prefs, Item.leaves(items), true);
    }

    /** L'aspetto di adesso, da confrontare con un altro (spostare un widget non è un cambio d'aspetto). */
    private String lookSig() {
        return Looks.capture(prefs, Item.leaves(items), false).toString();
    }

    /** Applica un tema; l'aspetto di prima si può riavere, se non era già un tema intatto. */
    private void applyTheme(JSONObject look) {
        String before = currentLook().toString();
        SharedPreferences.Editor e = prefs.edit();
        if (!lookSig().equals(prefs.getString("themeApplied", ""))) e.putString("themeUndo", before);
        e.commit();
        Looks.apply(prefs, Item.leaves(items), look);
        Isola.sync();
        saveLayout();
        prefs.edit().putString("themeNow", look.optString("id", "")).putString("themeApplied", lookSig()).commit();
        recreate();
    }

    private void nextTheme() {
        List<JSONObject> l = new ArrayList<>();
        JSONArray a = savedThemes();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) l.add(a.optJSONObject(i));
        if (l.size() < 2) { // con meno di due temi salvati si passa anche per quelli pronti
            l = allThemes();
        }
        int cur = -1;
        for (int i = 0; i < l.size(); i++) if (l.get(i).optString("id").equals(prefs.getString("themeNow", ""))) cur = i;
        JSONObject n = l.get((cur + 1) % l.size());
        pickTheme(n);
    }

    /** Barretta da mostrare dopo il riavvio che applica un tema (static: la home di prima non c'è più). */
    private static Runnable themeSnack;
    private static String themeSnackText;

    /** Tema scelto a mano: dopo si può annullare e torna esattamente l'aspetto di prima. */
    private void pickTheme(JSONObject look) {
        final String before = currentLook().toString();
        final String[] keys = {"themeNow", "themeApplied", "themeUndo"};
        final String[] was = new String[keys.length];
        for (int i = 0; i < keys.length; i++) was[i] = prefs.getString(keys[i], null);
        themeSnackText = T.t("Tema applicato: ") + look.optString("name");
        themeSnack = () -> {
            HomeActivity h = self == null ? null : self.get();
            if (h == null || h.destroyed) return;
            try {
                Looks.apply(h.prefs, Item.leaves(h.items), new JSONObject(before));
                Isola.sync();
                h.saveLayout();
                SharedPreferences.Editor e = h.prefs.edit();
                for (int i = 0; i < keys.length; i++) {
                    if (was[i] == null) e.remove(keys[i]);
                    else e.putString(keys[i], was[i]);
                }
                e.commit();
                h.recreate();
            } catch (Exception ignored) {
            }
        };
        applyTheme(look);
    }

    private static java.lang.ref.WeakReference<HomeActivity> self;
    private View snackBar;

    /** Barretta in basso con un'azione, come gli snackbar di Material 3; sparisce da sola. */
    private void snack(String text, String action, Runnable run) {
        if (destroyed) return;
        if (snackBar != null) root.removeView(snackBar);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(20), px(4), px(8), px(4));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(28));
        g.setColor(th.palette.tone(Palette.N1, th.light ? 20 : 90)); // superficie inversa
        bar.setBackground(g);
        bar.setElevation(px(6));
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(th.palette.tone(Palette.N1, th.light ? 95 : 20));
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView b = new TextView(this);
        b.setText(action);
        b.setTextColor(th.palette.tone(Palette.A1, th.light ? 80 : 40)); // primario inverso
        b.setTypeface(th.labelFace);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(px(48));
        b.setPadding(px(14), 0, px(14), 0);
        bar.addView(b);
        final Runnable hide = () -> {
            if (snackBar != bar) return;
            snackBar = null;
            bar.animate().alpha(0f).translationY(px(16)).setDuration(Motion.EXIT).withEndAction(() -> root.removeView(bar)).start();
        };
        b.setOnClickListener(v -> {
            ui.removeCallbacks(hide);
            hide.run();
            run.run();
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.setMargins(px(16), 0, px(16), insBottom + px(20));
        root.addView(bar, lp);
        snackBar = bar;
        bar.setAlpha(0f);
        bar.setTranslationY(px(24));
        bar.animate().alpha(1f).translationY(0).setDuration(Motion.ENTER).setInterpolator(Motion.EASE_OUT).start();
        bar.announceForAccessibility(text);
        ui.postDelayed(hide, SNACK);
    }

    /** Quanto resta un avviso con un'azione. */
    private static final long SNACK = 8000;

    private int iconStyleWait;

    /** Scelta dello stile delle icone, con le app vere di chi guarda: prima quelle del dock. */
    private void chooseIconStyle() {
        if (allApps.isEmpty() && iconStyleWait++ < 20) { // home appena riavviata: le app stanno arrivando
            ui.postDelayed(() -> {
                if (!destroyed && settingsOpen) chooseIconStyle();
            }, 100);
            return;
        }
        iconStyleWait = 0;
        final String cur = prefs.getString("icons", IconFactory.AUTO);
        final String[] ids = {IconFactory.AUTO, IconFactory.INVERSE, IconFactory.COLOR, IconFactory.TINTED, IconFactory.CLEAR};
        final String[] names = {T.t("A tema"), T.t("Invertite"), T.t("A colori"), T.t("Tinte"), T.t("Trasparenti")};
        final List<AppEntry> apps = new ArrayList<>();
        for (String k : prefs.getString("dock", "").split("\\|")) {
            AppEntry a = appsByKey.get(k);
            if (a != null && a.icon != null && !apps.contains(a)) apps.add(a);
        }
        for (AppEntry a : allApps) if (a.icon != null && !apps.contains(a)) apps.add(a);
        final int show = Math.min(4, apps.size());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, px(12));
        TextView hint = new TextView(this);
        hint.setText(iconPack != null ? T.t("Hai un pacchetto di icone: lo stile vale solo per le app che il pacchetto non ha.")
                : T.t("Le app senza un simbolo pulito restano a colori in ogni stile."));
        hint.setTextColor(th.sub);
        hint.setTypeface(th.bodyFace);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setPadding(px(14), 0, px(14), px(8));
        box.addView(hint);
        final Dialog[] d = new Dialog[1];
        final int size = px(46);
        final ImageView[][] cells = new ImageView[ids.length][show];
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            boolean on = id.equals(cur);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(px(16), px(12), px(16), px(14));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(px(24));
            bg.setColor(on ? Theme.alpha(th.accent, 0.18f) : Theme.alpha(th.onTile, 0.06f));
            if (on) bg.setStroke(px(2), th.accent);
            card.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), bg, bg));
            TextView n = new TextView(this);
            n.setText(names[i]);
            n.setTextColor(th.onTile);
            n.setTypeface(on ? th.labelFace : th.bodyFace);
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            n.setPadding(0, 0, 0, px(10));
            card.addView(n);
            LinearLayout row = new LinearLayout(this);
            for (int k = 0; k < show; k++) {
                cells[i][k] = new ImageView(this);
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(size, size);
                il.rightMargin = px(14);
                row.addView(cells[i][k], il);
            }
            card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size));
            card.setContentDescription(names[i] + (on ? ", " + T.t("in uso") : ""));
            card.setOnClickListener(v -> {
                if (d[0] != null) d[0].dismiss();
                if (on) return;
                prefs.edit().putString("icons", id).apply();
                recreate();
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.setMargins(px(4), 0, px(4), px(8));
            box.addView(card, cl);
        }
        d[0] = Sheet.custom(this, th, T.t("Stile delle icone"), box);
        // venti icone: si preparano fuori dal filo principale e compaiono man mano
        final IconPacks pack = iconPack;
        bg(appExec, () -> {
            // negli esempi vanno per prime le app che cambiano davvero da uno stile all'altro
            List<AppEntry> pick = new ArrayList<>();
            for (AppEntry a : apps.subList(0, Math.min(24, apps.size()))) {
                if (destroyed || pick.size() == show) break;
                try {
                    Bitmap x = shapedIcon(a, px(24), IconFactory.COLOR, false, IconFactory.MODE_AUTO, pack, null);
                    if (!x.sameAs(shapedIcon(a, px(24), IconFactory.TINTED, false, IconFactory.MODE_AUTO, pack, null))) pick.add(a);
                } catch (Exception | OutOfMemoryError ignored) {
                }
            }
            for (AppEntry a : apps) if (pick.size() < show && !pick.contains(a)) pick.add(a);
            for (int i = 0; i < ids.length; i++) for (int k = 0; k < show; k++) {
                if (destroyed) return;
                AppEntry a = pick.get(k);
                Bitmap b;
                try {
                    b = shapedIcon(a, size, ids[i], isRed(a.key), iconMode(a.key), pack, shapeMap.get(a.key));
                } catch (Exception | OutOfMemoryError e) {
                    continue;
                }
                final ImageView iv = cells[i][k];
                ui.post(() -> iv.setImageBitmap(b));
            }
        });
    }

    /** Miniatura di un tema: fondo, ora nel suo carattere e forma delle icone nel suo colore. */
    private Bitmap themeThumb(JSONObject look) {
        int s = px(56);
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        JSONObject d = look.optJSONObject("prefs");
        java.util.function.BiFunction<String, String, String> get = (k, def) -> {
            JSONObject o = d == null ? null : d.optJSONObject(k);
            return o == null ? def : o.optString("v", def);
        };
        String mode = get.apply("mode", "auto"), font = get.apply("font", "");
        int seed = 0, shape = 0;
        try {
            seed = (int) Long.parseLong(get.apply("accentC", "0"));
            shape = Shapes.clamp(Integer.parseInt(get.apply("iconShape", "0")));
        } catch (Exception ignored) {
        }
        boolean light = "light".equals(mode) || ("auto".equals(mode) && th.light);
        Palette pal = Palette.of(this, seed);
        if ("glass".equals(get.apply("material", "tonal"))) {
            // vetro: si vede qualcosa dietro, e sopra una lastra traslucida
            p.setShader(new android.graphics.LinearGradient(0, 0, s, s, pal.tone(Palette.A1, light ? 70 : 50), pal.tone(Palette.A3, light ? 80 : 30),
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawRoundRect(0, 0, s, s, px(16), px(16), p);
            p.setShader(null);
            p.setColor(Theme.alpha(pal.tone(Palette.N2, light ? 94 : 12), 0.6f));
            c.drawRoundRect(px(5), px(5), s - px(5), s - px(5), px(12), px(12), p);
        } else {
            p.setColor(pal.tone(Palette.N2, light ? 92 : 14));
            c.drawRoundRect(0, 0, s, s, px(16), px(16), p);
        }
        android.graphics.Typeface f = font.startsWith("@") ? Fonts.face(this, font.substring(1)) : Fonts.regular;
        p.setTypeface(f != null ? f : Fonts.regular);
        p.setTextSize(px(18));
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(pal.tone(Palette.N1, light ? 10 : 90));
        c.drawText("12", s / 2f, px(25), p);
        int q = px(16);
        int[] fam = {Palette.A1, Palette.A2, Palette.A3};
        for (int i = 0; i < 2; i++) {
            c.save();
            c.translate(s / 2f - q - px(2) + i * (q + px(4)), px(32));
            p.setColor(pal.tone(fam[i * 2], light ? 40 : 80));
            c.drawPath(Shapes.path(shape, q, q, 0), p);
            c.restore();
        }
        return b;
    }

    private String autoThemeLabel() {
        switch (prefs.getString("themeAuto", "")) {
            case "system": return T.t("Con il tema scuro del telefono");
            case "sun": return T.t("All'alba e al tramonto");
            case "hours": return T.t("A orari fissi") + " · " + hm(prefs.getInt("themeFrom", 420)) + " / " + hm(prefs.getInt("themeTo", 1200));
            default: return T.t("Spento");
        }
    }

    private static String hm(int min) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", min / 60, min % 60);
    }

    private void themesSheet() {
        final Dialog[] d = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, px(12));
        String now = prefs.getString("themeNow", ""), auto = prefs.getString("themeAuto", "");
        boolean intact = lookSig().equals(prefs.getString("themeApplied", ""));
        int saved = savedThemes().length(), i = 0;
        for (JSONObject o : allThemes()) {
            if (i == 0 && saved > 0) themeHead(box, T.t("I tuoi temi"));
            if (i == saved) {
                themeHead(box, T.t("Temi pronti"));
                TextView what = new TextView(this);
                what.setText(T.t("Cambiano colori, carattere, forme e dock, e tolgono l'aspetto scelto per i singoli widget. Posizioni, pacchetto di icone e cassetto restano i tuoi."));
                what.setTextColor(th.sub);
                what.setTypeface(th.bodyFace);
                what.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                what.setPadding(px(12), 0, px(12), px(6));
                box.addView(what);
            }
            final boolean mine = i++ < saved;
            final String id = o.optString("id");
            List<String> sub = new ArrayList<>();
            if (id.equals(now)) sub.add(intact ? T.t("In uso") : T.t("In uso, con modifiche"));
            if (!auto.isEmpty() && id.equals(prefs.getString("themeDay", ""))) sub.add(T.t("Di giorno"));
            if (!auto.isEmpty() && id.equals(prefs.getString("themeNight", ""))) sub.add(T.t("Di notte"));
            if (!mine) sub.add(0, o.optString("info"));
            LinearLayout row = themeRow(themeThumb(o), o.optString("name"), android.text.TextUtils.join(" · ", sub), id.equals(now), () -> {
                d[0].dismiss();
                pickTheme(o);
            });
            if (mine) {
                ImageView more = new ImageView(this);
                more.setImageBitmap(SectionIcons.bitmap(SectionIcons.MORE, px(24), th.onTile, th.accent, 0));
                more.setPadding(px(12), px(12), px(12), px(12));
                more.setContentDescription(T.t("Altro") + ": " + o.optString("name"));
                more.setOnClickListener(v -> {
                    d[0].dismiss();
                    themeOptions(o);
                });
                row.addView(more, new LinearLayout.LayoutParams(px(48), px(48)));
            }
            box.addView(row);
        }
        themeHead(box, T.t("Azioni"));
        box.addView(themeRow(actionIcon(SectionIcons.PLUS), T.t("Salva l'aspetto attuale"), T.t("Colori, caratteri, icone, forme, dock e widget"), false, () -> {
            d[0].dismiss();
            saveThemeAs();
        }));
        box.addView(themeRow(actionIcon(SectionIcons.MOON), T.t("Cambio automatico"), autoThemeLabel(), false, () -> {
            d[0].dismiss();
            chooseAutoTheme();
        }));
        if (!prefs.getString("themeUndo", "").isEmpty()) {
            box.addView(themeRow(actionIcon(SectionIcons.ARROW_DOWN), T.t("Torna all'aspetto di prima"), T.t("Quello che avevi prima dell'ultimo tema"), false, () -> {
                d[0].dismiss();
                try {
                    applyTheme(new JSONObject(prefs.getString("themeUndo", "{}")));
                } catch (Exception ignored) {
                }
            }));
        }
        d[0] = Sheet.custom(this, th, T.t("Temi"), box);
    }

    private Bitmap actionIcon(String[] icon) {
        return SectionIcons.bitmap(icon, px(56), th.onSecondaryContainer, th.accent, th.secondaryContainer);
    }

    private void themeHead(LinearLayout box, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(th.accentText);
        t.setTypeface(th.labelFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setPadding(px(12), px(14), px(12), px(6));
        box.addView(t);
    }

    private LinearLayout themeRow(Bitmap thumb, String name, String sub, boolean on, Runnable tap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(10), px(8), px(4), px(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(24));
        bg.setColor(on ? Theme.alpha(th.accent, 0.18f) : Color.TRANSPARENT);
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), bg, bg));
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(thumb);
        row.addView(iv, new LinearLayout.LayoutParams(px(56), px(56)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(16), 0, px(8), 0);
        TextView n = new TextView(this);
        n.setText(name);
        n.setTextColor(th.onTile);
        n.setTypeface(th.bodyFace);
        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        col.addView(n);
        if (!sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextColor(th.sub);
            s.setTypeface(th.bodyFace);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(v -> tap.run());
        return row;
    }

    private void saveThemeAs() {
        Sheet.input(this, th, T.t("Nome del tema"), T.t("es. Lavoro"), "", n -> {
            String name = n.trim().isEmpty() ? T.t("Tema") + " " + (savedThemes().length() + 1) : n.trim();
            JSONObject look = currentLook();
            String id = "t" + System.currentTimeMillis();
            try {
                look.put("id", id).put("name", name);
            } catch (Exception ignored) {
            }
            storeTheme(id, look);
            prefs.edit().putString("themeNow", id).putString("themeApplied", lookSig()).apply();
            toast(T.t("Tema salvato: ") + name);
        });
    }

    private void themeOptions(JSONObject o) {
        final String id = o.optString("id");
        String[] opts = {T.t("Aggiorna con l'aspetto attuale"), T.t("Rinomina"), Sheet.DANGER + T.t("Elimina")};
        Sheet.list(this, th, o.optString("name"), opts, -1, w -> {
            if (w == 0) {
                JSONObject look = currentLook();
                try {
                    look.put("id", id).put("name", o.optString("name"));
                } catch (Exception ignored) {
                }
                storeTheme(id, look);
                prefs.edit().putString("themeNow", id).putString("themeApplied", lookSig()).apply();
                toast(T.t("Tema aggiornato"));
            } else if (w == 1) {
                Sheet.input(this, th, T.t("Nome del tema"), "", o.optString("name"), n -> {
                    if (n.trim().isEmpty()) return;
                    try {
                        o.put("name", n.trim());
                    } catch (Exception ignored) {
                    }
                    storeTheme(id, o);
                    themesSheet();
                });
            } else {
                Sheet.confirm(this, th, T.t("Elimina"), "«" + o.optString("name") + "»: " + T.t("il tema salvato si elimina, l'aspetto attuale non cambia."),
                        T.t("Elimina"), () -> {
                            storeTheme(id, null);
                            if (id.equals(prefs.getString("themeDay", "")) || id.equals(prefs.getString("themeNight", ""))) {
                                prefs.edit().remove("themeAuto").apply(); // manca uno dei due: niente cambio automatico
                            }
                            themesSheet();
                        });
            }
        });
    }

    private void chooseAutoTheme() {
        final String[] keys = {"", "system", "sun", "hours"};
        String[] names = {T.t("Spento"), T.t("Con il tema scuro del telefono"), T.t("All'alba e al tramonto"), T.t("A orari fissi")};
        int cur = Math.max(0, Arrays.asList(keys).indexOf(prefs.getString("themeAuto", "")));
        Sheet.list(this, th, T.t("Cambio automatico"), names, cur, w -> {
            if (w == 0) {
                prefs.edit().remove("themeAuto").apply();
                return;
            }
            pickTheme(T.t("Tema di giorno"), day -> pickTheme(T.t("Tema di notte"), night -> {
                Runnable save = () -> {
                    prefs.edit().putString("themeDay", day).putString("themeNight", night).putString("themeAuto", keys[w])
                            .remove("themeSlot").apply();
                    if (!autoTheme(getResources().getConfiguration())) toast(T.t("Cambio automatico attivo"));
                };
                if (w == 3) {
                    askTime(T.t("Inizio del giorno"), "themeFrom", 420, () -> askTime(T.t("Inizio della notte"), "themeTo", 1200, save));
                } else save.run();
            }));
        });
    }

    private void pickTheme(String title, java.util.function.Consumer<String> cb) {
        List<JSONObject> l = allThemes();
        String[] n = new String[l.size()];
        Bitmap[] t = new Bitmap[n.length];
        for (int i = 0; i < n.length; i++) {
            n[i] = l.get(i).optString("name");
            t[i] = themeThumb(l.get(i));
        }
        Sheet.list(this, th, title, n, t, -1, w -> cb.accept(l.get(w).optString("id")), null);
    }

    private void askTime(String title, String pref, int def, Runnable next) {
        int v = prefs.getInt(pref, def);
        android.app.TimePickerDialog d = new android.app.TimePickerDialog(this, th.light
                ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert, (tp, h, m) -> {
            prefs.edit().putInt(pref, h * 60 + m).apply();
            next.run();
        }, v / 60, v % 60, h24);
        d.setTitle(title);
        d.show();
    }

    /** Minuti dalla mezzanotte locale di un orario del meteo (istante o millisecondi del giorno); def se manca. */
    private static int dayMinutes(long ms, int def) {
        if (ms <= 0) return def;
        if (ms < 86400000L) return (int) (ms / 60000L);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /**
     * Passa al tema di giorno o di notte quando è il momento. Lo fa solo al cambio (non a ogni controllo),
     * così un tema scelto a mano resta fino al cambio successivo. Restituisce true se la home si sta ricreando.
     */
    private boolean autoTheme(Configuration conf) {
        String auto = prefs.getString("themeAuto", "");
        if (auto.isEmpty() || drawerOpen || panelOpen || resizer != null) return false;
        boolean night;
        if ("system".equals(auto)) {
            night = (conf.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        } else {
            boolean sun = "sun".equals(auto);
            int from = sun ? dayMinutes(State.sunriseMs, 420) : prefs.getInt("themeFrom", 420);
            int to = sun ? dayMinutes(State.sunsetMs, 1200) : prefs.getInt("themeTo", 1200);
            Calendar c = Calendar.getInstance();
            int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
            night = from <= to ? m < from || m >= to : m >= to && m < from;
        }
        String slot = night ? "night" : "day";
        if (slot.equals(prefs.getString("themeSlot", ""))) return false;
        JSONObject look = themeById(prefs.getString(night ? "themeNight" : "themeDay", ""));
        if (look == null) return false;
        prefs.edit().putString("themeSlot", slot).commit();
        applyTheme(look);
        return true;
    }

    // ---------- editor di un widget ----------

    /** Colori da scegliere per un widget: "" tema, a1/a2/a3 colori presi dallo sfondo, poi colori fissi. */
    private static final String[] WCOLORS = {"", "a1", "a2", "a3", "#FFFFFF", "#101014", "#B3261E", "#E8732A", "#FFB067", "#C9A227",
            "#3F8F4F", "#1F8A8A", "#3D63C9", "#6750A4", "#B0407A", "#7A7A85"};

    private int swatch(String c) {
        int t = th.light ? 40 : 80;
        switch (c) {
            case "": return WidgetTile.globalColor.isEmpty() ? th.accent : swatch(WidgetTile.globalColor);
            case "a1": return th.palette.tone(Palette.A1, t);
            case "a2": return th.palette.tone(Palette.A2, t);
            case "a3": return th.palette.tone(Palette.A3, t);
            default:
                try {
                    return Color.parseColor(c);
                } catch (Exception e) {
                    return th.accent;
                }
        }
    }

    private static boolean ownColor(String c) {
        return Arrays.asList(WCOLORS).indexOf(c) < 0;
    }

    private static String hex(int c) {
        return String.format(java.util.Locale.ROOT, "#%06X", c & 0xFFFFFF);
    }

    private String colorName(String c) {
        int i = Arrays.asList(WCOLORS).indexOf(c);
        String[] n = {T.t("Come il tema"), T.t("Primario"), T.t("Secondario"), T.t("Terziario"), T.t("Bianco"), T.t("Nero"), T.t("Rosso"),
                T.t("Arancio"), T.t("Pesca"), T.t("Ambra"), T.t("Verde"), T.t("Acqua"), T.t("Blu"), T.t("Viola"), T.t("Rosa"), T.t("Grigio")};
        return i < 0 ? T.t("Personalizzato") : n[i];
    }

    /** Striscia di scelte che scorre in orizzontale, con un titolo. */
    private LinearLayout strip(LinearLayout box, String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(th.accentText);
        t.setTypeface(th.labelFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setPadding(px(8), px(16), px(8), px(8));
        box.addView(t);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setPadding(px(4), 0, px(4), 0);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(row);
        box.addView(hs);
        return row;
    }

    /** Pillola di una striscia; on dice se è la scelta attuale (si ricontrolla dopo ogni tocco). */
    private void stripChip(LinearLayout row, String label, android.graphics.Typeface face, java.util.function.BooleanSupplier on,
                           List<Runnable> marks, Runnable tap) {
        TextView c = new TextView(this);
        c.setText(label);
        c.setTypeface(face != null ? face : th.bodyFace);
        c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        c.setGravity(Gravity.CENTER);
        c.setMinHeight(px(44));
        c.setPadding(px(16), 0, px(16), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = px(8);
        row.addView(c, lp);
        Runnable m = () -> {
            styleChip(c, on.getAsBoolean());
            c.setSelected(on.getAsBoolean());
        };
        m.run();
        marks.add(m);
        c.setOnClickListener(v -> tap.run());
    }

    /** Pastiglia (colore o forma) di una striscia, con un anello se è la scelta attuale. */
    private void stripDot(LinearLayout row, Bitmap b, String desc, java.util.function.BooleanSupplier on, List<Runnable> marks, Runnable tap) {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(b);
        iv.setPadding(px(8), px(8), px(8), px(8));
        iv.setContentDescription(desc);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(52), px(52));
        lp.rightMargin = px(4);
        row.addView(iv, lp);
        Runnable m = () -> {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(18));
            g.setColor(Color.TRANSPARENT);
            if (on.getAsBoolean()) g.setStroke(px(2.5f), th.accent);
            iv.setBackground(g);
            iv.setSelected(on.getAsBoolean());
        };
        m.run();
        marks.add(m);
        iv.setOnClickListener(v -> tap.run());
    }

    private Bitmap colorDot(int color) {
        int s = px(36);
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF000000 | color);
        c.drawCircle(s / 2f, s / 2f, s / 2f - px(1), p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(px(1));
        p.setColor(Theme.alpha(th.onTile, 0.25f)); // bianco e nero restano visibili
        c.drawCircle(s / 2f, s / 2f, s / 2f - px(1), p);
        return b;
    }

    private static final String[] LOOK_KEYS = {"skin", "style", "color", "font", "shape", "size"};

    /** Tutto l'aspetto di un widget in un pannello: ogni tocco si vede subito nell'anteprima e sulla home. */
    private void widgetEditor(Item it) {
        final Dialog[] d = new Dialog[1];
        final List<Runnable> marks = new ArrayList<>();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, px(12));

        // anteprima sui colori dello sfondo, così si giudicano anche i widget trasparenti
        ImageView prev = new ImageView(this);
        prev.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, th.darkOnWall
                ? new int[]{th.palette.tone(Palette.A1, 90), th.palette.tone(Palette.A2, 80)}
                : new int[]{th.palette.tone(Palette.A1, 30), th.palette.tone(Palette.N1, 10)});
        back.setCornerRadius(px(28));
        prev.setBackground(back);
        int ph = px(190), pw = getResources().getDisplayMetrics().widthPixels - px(96);
        box.addView(prev, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ph));
        Runnable draw = () -> {
            int w = it.view != null && it.view.getWidth() > 0 ? it.view.getWidth() : px(160);
            int hh = it.view != null && it.view.getHeight() > 0 ? it.view.getHeight() : px(160);
            Item c = new Item(it.type, 0, 0, it.w, it.h, it.tone, 0);
            c.data = it.data;
            try {
                prev.setImageBitmap(renderWidget(c, w, hh, pw, ph - px(24)));
            } catch (Exception | OutOfMemoryError ignored) {
            }
        };
        draw.run();
        Runnable changed = () -> {
            saveLayout();
            syncGlass();
            if (it.view != null) it.view.invalidate();
            draw.run();
            // il cambio si sente: l'anteprima rimbalza
            prev.setScaleX(0.95f);
            prev.setScaleY(0.95f);
            prev.animate().scaleX(1f).scaleY(1f).setDuration(Motion.POP).setInterpolator(Motion.pop()).start();
            for (Runnable m : marks) m.run();
        };
        java.util.function.BiConsumer<String, String> put = (k, v) -> {
            WData.put(it, k, v);
            changed.run();
        };

        if (!"smartspace".equals(it.type)) {
            LinearLayout r = strip(box, "Look");
            stripChip(r, T.t("Come il tema"), null, () -> WData.get(it, "skin", "").isEmpty(), marks, () -> put.accept("skin", ""));
            for (String[] k : WidgetTile.skins()) stripChip(r, k[1], null, () -> k[0].equals(WData.get(it, "skin", "")), marks, () -> put.accept("skin", k[0]));
        }
        String[][] st = WidgetTile.styles(it.type);
        if (st.length > 0) {
            LinearLayout r = strip(box, T.t("Stile"));
            for (String[] s : st) {
                stripChip(r, s[1], null, () -> s[0].equals(WData.get(it, "style", "")), marks, () -> put.accept("style", s[0]));
            }
        }
        boolean space = "smartspace".equals(it.type);
        if (!space) {
            LinearLayout r = strip(box, T.t("Fondo"));
            String[] tl = {T.t("Tonale"), T.t("Contrasto"), T.t("Accento"), T.t("Trasparente"), T.t("Vetro")};
            for (int i = 0; i < tl.length; i++) {
                final int tone = i;
                stripChip(r, tl[i], null, () -> it.tone == tone, marks, () -> {
                    it.tone = tone;
                    changed.run();
                });
            }
        }
        LinearLayout rc = strip(box, T.t("Colore"));
        for (String c : WCOLORS) {
            stripDot(rc, colorDot(swatch(c)), colorName(c), () -> c.equals(WData.get(it, "color", "")), marks, () -> put.accept("color", c));
        }
        stripChip(rc, T.t("Altro…"), null, () -> ownColor(WData.get(it, "color", "")), marks,
                () -> colorPicker(swatch(WData.get(it, "color", "")), c -> put.accept("color", hex(c))));
        LinearLayout rf = strip(box, T.t("Carattere"));
        stripChip(rf, T.t("Come il tema"), null, () -> WData.get(it, "font", "").isEmpty(), marks, () -> put.accept("font", ""));
        List<String> fonts = new ArrayList<>(Arrays.asList(Fonts.KEYS));
        fonts.add(0, "system");
        for (String f : fonts) {
            stripChip(rf, Fonts.name(f), Fonts.face(this, f), () -> f.equals(WData.get(it, "font", "")), marks, () -> put.accept("font", f));
        }
        if (!space) {
            LinearLayout rs = strip(box, T.t("Forma"));
            stripChip(rs, T.t("Come il tema"), null, () -> WData.get(it, "shape", "").isEmpty(), marks, () -> put.accept("shape", ""));
            for (int i = Shapes.AUTO; i < Shapes.COUNT; i++) {
                final String id = String.valueOf(i);
                stripDot(rs, Shapes.sample(i, px(36), th.accent), Shapes.name(i), () -> id.equals(WData.get(it, "shape", "")), marks,
                        () -> put.accept("shape", id));
            }
        }
        if (!space && !"photo".equals(it.type)) {
            LinearLayout rz = strip(box, T.t("Misura del contenuto"));
            String[] zv = {"0.75", "0.87", "", "1.12", "1.25"}, zl = {"75%", "87%", "100%", "112%", "125%"};
            for (int i = 0; i < zv.length; i++) {
                final String v = zv[i];
                stripChip(rz, zl[i], null, () -> v.equals(WData.get(it, "size", "")), marks, () -> put.accept("size", v));
            }
        }
        LinearLayout end = strip(box, T.t("Altro"));
        stripChip(end, T.t("Usa per tutti i widget"), null, () -> false, marks, () -> {
            if (d[0] != null) d[0].dismiss();
            Sheet.confirm(this, th, T.t("Usa per tutti i widget"),
                    T.t("Fondo, colore, carattere e forma di questo widget passano a tutti gli altri, al posto delle loro scelte."),
                    T.t("Applica"), () -> lookForAll(it));
        });
        stripChip(end, T.t("Ripristina"), null, () -> false, marks, () -> {
            for (String k : LOOK_KEYS) WData.put(it, k, "");
            it.tone = Widgets.defaultTone(it.type);
            changed.run();
        });
        d[0] = Sheet.custom(this, th, Widgets.name(it.type), box);
    }

    /** Toglie le scelte d'aspetto dei singoli widget: seguono tutti quelle generali. */
    private void uniformWidgets() {
        for (Item it : Item.leaves(items)) {
            if (it.isSys() || !Widgets.free(it.type)) continue;
            for (String k : new String[]{"skin", "color", "font", "shape"}) if (!WData.get(it, k, "").isEmpty()) WData.put(it, k, "");
            it.tone = Widgets.defaultTone(it.type);
        }
        saveLayout();
        syncGlass();
        refreshTiles(null);
        toast(T.t("Fatto: i widget hanno tutti lo stesso look"));
    }

    /** L'aspetto di un widget diventa quello generale; le scelte dei singoli widget si tolgono. */
    private void lookForAll(Item src) {
        String color = WData.get(src, "color", ""), font = WData.get(src, "font", "");
        int shape = Shapes.parse(WData.get(src, "shape", ""), Shapes.INHERIT);
        SharedPreferences.Editor e = prefs.edit();
        if (!color.isEmpty()) {
            WidgetTile.globalColor = "a1".equals(color) ? "" : color;
            e.putString("widgetColor", WidgetTile.globalColor);
        }
        if (!font.isEmpty()) {
            WidgetTile.globalFont = font;
            e.putString("widgetFont", font);
        }
        if (shape != Shapes.INHERIT) {
            WidgetTile.globalShape = shape;
            WidgetTile.categoryShapes = new HashMap<>();
            e.putInt("widgetShape", shape).remove("widgetCatShapes");
        }
        e.apply();
        for (Item it : Item.leaves(items)) {
            if (it.isSys() || !Widgets.free(it.type)) continue;
            for (String k : new String[]{"color", "font", "shape"}) if (!WData.get(it, k, "").isEmpty()) WData.put(it, k, "");
            if (!"smartspace".equals(it.type)) it.tone = src.tone;
        }
        saveLayout();
        syncGlass();
        refreshTiles(null);
    }

    private static boolean near(float[] a, float[] b) {
        float h = Math.abs(a[0] - b[0]);
        return (Math.min(h, 360 - h) < 1.2f || a[1] < 0.02f && b[1] < 0.02f || a[2] < 0.02f && b[2] < 0.02f) && Math.abs(a[1] - b[1]) < 0.012f && Math.abs(a[2] - b[2]) < 0.012f;
    }

    /** Nome del colore pronto con la tinta più vicina. */
    private static String hueName(int c) {
        float[] k = Palette.hsl(c);
        if (k[1] < 0.1f) return k[2] > 0.9f ? T.t("Bianco") : k[2] < 0.12f ? T.t("Nero") : T.t("Grigio");
        int best = 1;
        float gap = 999;
        for (int i = 1; i < ACCENTS.length - 1; i++) {
            float d = Math.abs(Palette.hsl(ACCENTS[i])[0] - k[0]);
            d = Math.min(d, 360 - d);
            if (d < gap) {
                gap = d;
                best = i;
            }
        }
        return ACCENT_NAMES[best];
    }

    /** Un colore tra quelli pronti (sfondo, fissi, ultimi scelti) o regolato a mano: tinta, intensità e luminosità. */
    @SuppressWarnings("unchecked")
    private void colorPicker(int start, java.util.function.IntConsumer cb) {
        final float[] hsv = new float[3];
        Color.colorToHSV(start, hsv);
        final Dialog[] d = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(8), px(4), px(8), px(16));
        final List<Runnable> marks = new ArrayList<>();
        final android.widget.SeekBar[] bars = new android.widget.SeekBar[3];
        final Runnable[] paint = new Runnable[1];
        java.util.function.IntConsumer pick = c -> {
            Color.colorToHSV(c, hsv);
            for (int i = 0; i < 3; i++) bars[i].setProgress(Math.round(i == 0 ? hsv[0] : hsv[i] * 100));
            paint[0].run();
        };
        // le stesse scelte pronte dei widget: colori dello sfondo, colori fissi e gli ultimi scelti a mano
        final int first = 0xFF000000 | start;
        java.util.LinkedHashSet<Integer> wall = new java.util.LinkedHashSet<>(), ready = new java.util.LinkedHashSet<>(), last = new java.util.LinkedHashSet<>();
        for (String k : new String[]{"a1", "a2", "a3"}) wall.add(0xFF000000 | swatch(k));
        for (int c : Glass.colors(this)) wall.add(c);
        for (String k : WCOLORS) if (k.startsWith("#")) ready.add(Color.parseColor(k));
        for (String k : prefs.getString("colorsLast", "").split(",")) if (k.startsWith("#")) last.add(Color.parseColor(k));
        Object[][] groups = {{T.t("Dallo sfondo"), wall}, {T.t("Pronti"), ready}, {T.t("Ultimi scelti"), last}};
        for (Object[] g : groups) {
            java.util.Set<Integer> set = (java.util.Set<Integer>) g[1];
            if (set.isEmpty()) continue;
            LinearLayout r = strip(box, (String) g[0]);
            for (int c : set) {
                float[] at = new float[3];
                Color.colorToHSV(c, at);
                stripDot(r, colorDot(c), hueName(c), () -> near(at, hsv), marks, () -> pick.accept(c));
            }
        }
        TextView free = new TextView(this);
        free.setText(T.t("Oppure regolalo tu"));
        free.setTextColor(th.accentText);
        free.setTypeface(th.labelFace);
        free.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        free.setPadding(px(8), px(16), px(8), px(8));
        box.addView(free);
        View sample = new View(this);
        box.addView(sample, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(72)));
        final GradientDrawable[] tracks = new GradientDrawable[3];
        paint[0] = () -> {
            for (Runnable m : marks) m.run();
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(24));
            g.setColor(Color.HSVToColor(hsv));
            g.setStroke(px(1), Theme.alpha(th.onTile, 0.25f));
            sample.setBackground(g);
            int[] hue = new int[7];
            for (int i = 0; i < 7; i++) hue[i] = Color.HSVToColor(new float[]{i * 60f % 360f, 1f, 1f});
            tracks[0].setColors(hue);
            tracks[1].setColors(new int[]{Color.HSVToColor(new float[]{hsv[0], 0f, hsv[2]}), Color.HSVToColor(new float[]{hsv[0], 1f, hsv[2]})});
            tracks[2].setColors(new int[]{0xFF000000, Color.HSVToColor(new float[]{hsv[0], hsv[1], 1f})});
        };
        String[] names = {T.t("Tinta"), T.t("Intensità"), T.t("Luminosità")};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            TextView t = new TextView(this);
            t.setText(names[i]);
            t.setTextColor(th.sub);
            t.setTypeface(th.bodyFace);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setPadding(px(8), px(14), 0, px(2));
            box.addView(t);
            tracks[i] = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0, 0});
            tracks[i].setCornerRadius(px(10));
            android.widget.SeekBar b = new android.widget.SeekBar(this);
            bars[k] = b;
            b.setMax(k == 0 ? 359 : 100);
            // la barra non può superare l'altezza massima del cursore (48 pixel di base): niente margini interni, che la farebbero sparire
            b.setProgressDrawable(tracks[i]);
            if (Build.VERSION.SDK_INT >= 29) b.setMaxHeight(px(18));
            b.setPadding(px(16), 0, px(16), 0);
            b.setProgress(Math.round(k == 0 ? hsv[0] : hsv[k] * 100));
            b.setSplitTrack(false);
            GradientDrawable thumb = new GradientDrawable();
            thumb.setShape(GradientDrawable.OVAL);
            thumb.setSize(px(28), px(28));
            thumb.setColor(0xFFFFFFFF);
            thumb.setStroke(px(3), 0xFF44474F);
            b.setThumb(thumb);
            b.setContentDescription(names[i]);
            b.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(android.widget.SeekBar s, int v, boolean user) {
                    if (!user) return;
                    hsv[k] = k == 0 ? v : v / 100f;
                    paint[0].run();
                }
                @Override public void onStartTrackingTouch(android.widget.SeekBar s) {}
                @Override public void onStopTrackingTouch(android.widget.SeekBar s) {}
            });
            box.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(44)));
        }
        paint[0].run();
        TextView ok = pillButton(T.t("Usa questo colore"));
        ok.setOnClickListener(v -> {
            if (d[0] != null) d[0].dismiss();
            float[] at = new float[3];
            Color.colorToHSV(first, at);
            int c = near(at, hsv) ? first : Color.HSVToColor(hsv); // non toccato: resta identico
            for (java.util.Set<Integer> s : Arrays.asList(wall, ready)) for (int k : s) {
                Color.colorToHSV(k, at);
                if (near(at, hsv)) c = k;
            }
            if (!wall.contains(c) && !ready.contains(c)) {
                StringBuilder l = new StringBuilder(hex(c));
                int n = 1;
                for (int k : last) if (k != c && n++ < 8) l.append(",").append(hex(k));
                prefs.edit().putString("colorsLast", l.toString()).apply();
            }
            cb.accept(c);
        });
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(48));
        ol.topMargin = px(18);
        box.addView(ok, ol);
        d[0] = Sheet.custom(this, th, T.t("Scegli un colore"), box);
    }

    /** Elenco dei caratteri, ognuno scritto con sé stesso; "" = quello di partenza, "file" = un file dell'utente. */
    private void fontPicker(String title, String cur, boolean widgets, java.util.function.Consumer<String> cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] d = new Dialog[1];
        List<String> keys = new ArrayList<>(Arrays.asList(Fonts.KEYS));
        keys.add(0, "");
        if (!widgets) keys.add("file");
        for (String k : keys) {
            boolean file = "file".equals(k), base = k.isEmpty() && !widgets, on = k.equals(cur);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(px(60));
            row.setPadding(px(16), 0, px(16), 0);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(px(20));
            bg.setColor(on ? Theme.alpha(th.accent, 0.2f) : Color.TRANSPARENT);
            row.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(Theme.alpha(th.onTile, 0.12f)), bg, bg));
            android.graphics.Typeface f = file ? null : Fonts.face(this, base ? "system" : k);
            if (f == null) f = th.bodyFace;
            TextView n = new TextView(this);
            n.setText(file ? T.t("Scegli un file .ttf o .otf…") : Fonts.name(base ? "system" : k));
            n.setTextColor(th.onTile);
            n.setTypeface(f);
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            row.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (!file) {
                TextView s = new TextView(this);
                s.setText("12:45");
                s.setTextColor(th.accentText);
                s.setTypeface(f);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
                row.addView(s);
            }
            row.setOnClickListener(v -> {
                if (d[0] != null) d[0].dismiss();
                if (!on) cb.accept(k);
            });
            box.addView(row);
        }
        d[0] = Sheet.custom(this, th, title, box);
    }

    // ---------- aspetto di home, cassetto e pagina a sinistra ----------

    private static final int[] BG_LEVELS = {0, 97, 80, 60};

    private static String[] bgLevelNames() {
        return new String[]{T.t("Come il materiale"), T.t("Pieno"), T.t("Velato"), T.t("Vetro: si vede lo sfondo sfocato")};
    }

    /** Colore di fondo di una schermata con l'opacità scelta (0 = quella del materiale). */
    private int screenBg(String pref) {
        int v = prefs.getInt(pref, 0);
        return v <= 0 ? th.drawerBg : Theme.alpha(0xFF000000 | th.drawerBg, Math.max(50, Math.min(100, v)) / 100f);
    }

    /** La schermata aperta lascia vedere lo sfondo: allora lo si sfoca e la home sparisce. */
    private boolean seeThrough() {
        int v = drawerOpen ? prefs.getInt("drawerBgL", 0) : panelOpen ? prefs.getInt("panelBgL", 0) : 0;
        return v <= 0 ? th.glassUi : th.wall && v < 95;
    }

    private void bgLevelRow(SettingsScreen st, String pref, String title) {
        intRow(st, SectionIcons.WALL, title, pref, 0, bgLevelNames(), BG_LEVELS);
    }

    /** Riga con un elenco di misure decimali. */
    private void floatRow(SettingsScreen st, String[] icon, String title, String pref, String[] names, float[] vals) {
        float now = prefs.getFloat(pref, 1f);
        int cur = 0;
        for (int i = 0; i < vals.length; i++) if (Math.abs(vals[i] - now) < 0.01f) cur = i;
        final int sel = cur;
        st.row(icon, title, names[sel], () -> Sheet.list(this, th, title, names, sel, w -> {
            prefs.edit().putFloat(pref, vals[w]).apply();
            recreate();
        }));
    }

    /** Riga con un elenco di valori interi. */
    private void intRow(SettingsScreen st, String[] icon, String title, String pref, int def, String[] names, int[] vals) {
        int now = prefs.getInt(pref, def), cur = 0;
        for (int i = 0; i < vals.length; i++) if (vals[i] == now) cur = i;
        final int sel = cur;
        st.row(icon, title, names[sel], () -> Sheet.list(this, th, title, names, sel, w -> {
            prefs.edit().putInt(pref, vals[w]).apply();
            recreate();
        }));
    }

    private void chooseLabelColor() {
        String[] n = {T.t("Automatico"), T.t("Accento"), T.t("Bianco"), T.t("Nero"), T.t("Altro…")};
        int c = prefs.getInt("labelColor", 0);
        int sel = c == 0 ? 0 : c == 1 ? 1 : c == 0xFFFFFFFF ? 2 : c == 0xFF101014 ? 3 : 4;
        java.util.function.IntConsumer set = v -> {
            prefs.edit().putInt("labelColor", v).apply();
            recreate();
        };
        Sheet.list(this, th, T.t("Colore dei nomi"), n, sel, w -> {
            if (w == 4) colorPicker(c == 0 || c == 1 ? th.accent : c, set);
            else set.accept(w == 0 ? 0 : w == 1 ? 1 : w == 2 ? 0xFFFFFFFF : 0xFF101014);
        });
    }

    /** Righe delle impostazioni per la pagina a sinistra. */
    private void panelLookRows(SettingsScreen st) {
        st.section(T.t("Pagina a sinistra"));
        bgLevelRow(st, "panelBgL", T.t("Sfondo della pagina a sinistra"));
        intRow(st, SectionIcons.PANEL, T.t("Schede della pagina"), "panelCard", 0,
                new String[]{T.t("Tonali"), T.t("Nel colore d'accento"), T.t("Solo contorno"), T.t("Senza scheda")}, new int[]{0, 1, 2, 3});
        intRow(st, SectionIcons.SHAPES, T.t("Angoli delle schede"), "panelRadius", 28,
                new String[]{T.t("Molto arrotondati"), T.t("Arrotondati"), T.t("Appena arrotondati"), T.t("Squadrati")}, new int[]{28, 20, 12, 4});
        floatRow(st, SectionIcons.FONT, T.t("Testo della pagina"), "panelText",
                new String[]{T.t("Piccolo"), T.t("Normale"), T.t("Grande"), T.t("Molto grande")}, new float[]{0.9f, 1f, 1.12f, 1.25f});
        final int pt = Math.max(0, Math.min(2, prefs.getInt("panelTitle", 0)));
        final String[] ptl = {T.t("Data"), T.t("Saluto (buongiorno, buonasera…)"), T.t("Testo a scelta")};
        st.row(SectionIcons.STAR, T.t("Titolo della pagina"), pt == 2 ? prefs.getString("panelTitleText", "") : ptl[pt],
                () -> Sheet.list(this, th, T.t("Titolo della pagina"), ptl, pt, w -> {
                    if (w < 2) {
                        prefs.edit().putInt("panelTitle", w).apply();
                        recreate();
                    } else Sheet.input(this, th, T.t("Titolo della pagina"), T.t("es. Ciao!"), prefs.getString("panelTitleText", ""), n -> {
                        prefs.edit().putInt("panelTitle", n.trim().isEmpty() ? 0 : 2).putString("panelTitleText", n.trim()).apply();
                        recreate();
                    });
                }));
    }

    private void widgetLookRows(SettingsScreen st) {
        st.row(SectionIcons.PALETTE, T.t("Colore dei widget"), colorName(WidgetTile.globalColor), () -> {
            String[] n = new String[WCOLORS.length + 1];
            Bitmap[] dots = new Bitmap[n.length];
            for (int i = 0; i < WCOLORS.length; i++) {
                n[i] = colorName(WCOLORS[i]);
                dots[i] = colorDot(i == 0 ? th.accent : swatch(WCOLORS[i]));
            }
            n[WCOLORS.length] = T.t("Altro…");
            int cur = Arrays.asList(WCOLORS).indexOf(WidgetTile.globalColor);
            java.util.function.Consumer<String> set = c -> {
                prefs.edit().putString("widgetColor", c).apply();
                recreate();
            };
            Sheet.list(this, th, T.t("Colore dei widget"), n, dots, cur < 0 ? WCOLORS.length : cur, w -> {
                if (w < WCOLORS.length) set.accept(WCOLORS[w]);
                else colorPicker(swatch(WidgetTile.globalColor), c -> set.accept(hex(c)));
            }, null);
        });
        st.row(SectionIcons.FONT, T.t("Carattere dei widget"), Fonts.name(WidgetTile.globalFont),
                () -> fontPicker(T.t("Carattere dei widget"), WidgetTile.globalFont, true, f -> {
                    prefs.edit().putString("widgetFont", f).apply();
                    recreate();
                }));
    }

    /** Scelta per singola app: automatica, sempre originale, sempre a simbolo, simbolo nel colore d'accento. */
    private void chooseIconMode(AppEntry a) {
        String[] labels = {T.t("Automatica"), T.t("Originale (non modificata)"), T.t("Simbolo (forzato)"), T.t("Simbolo nel colore d'accento")};
        int cur = isRed(a.key) ? 3 : iconMode(a.key);
        Sheet.list(this, th, T.t("Stile icona"), labels, cur, w -> {
            Set<String> o = new HashSet<>(prefs.getStringSet("origApps", new HashSet<>()));
            Set<String> g = new HashSet<>(prefs.getStringSet("glyphApps", new HashSet<>()));
            Set<String> r = new HashSet<>(prefs.getStringSet("redApps", new HashSet<>()));
            o.remove(a.key);
            g.remove(a.key);
            r.remove(a.key);
            if (w == 1) o.add(a.key);
            else if (w == 2) g.add(a.key);
            else if (w == 3) r.add(a.key);
            prefs.edit().putStringSet("origApps", o).putStringSet("glyphApps", g).putStringSet("redApps", r).apply();
            iconCache.evictAll();
            refreshDrawer();
            buildDock();
            refreshAppViews();
        });
    }

    private void refreshAppViews() {
        for (Item it : items) {
            if (it.view instanceof AppTile || it.view instanceof FolderTile) it.view.invalidate();
        }
    }

    private boolean isRed(String key) {
        return prefs.getStringSet("redApps", new HashSet<>()).contains(key);
    }

    @Override
    public Bitmap iconFor(String key, int size) {
        if (size <= 0 || key == null) return null;
        String ck = key + "@" + size;
        Bitmap b = iconCache.get(ck);
        if (b != null) return b;
        if (key.startsWith("sc:")) {
            b = shortcutIcon(key, size);
            if (b != null) iconCache.put(ck, b);
            return b;
        }
        AppEntry a = appsByKey.get(key);
        if (a == null || a.icon == null) return null;
        try {
            b = makeIcon(a, size, prefs.getString("icons", IconFactory.AUTO), isRed(key), iconMode(key), iconPack);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
        iconCache.put(ck, b);
        return b;
    }

    @Override
    public String labelFor(String key) {
        if (key != null && key.startsWith("sc:")) return scParts(key)[3];
        AppEntry a = appsByKey.get(key);
        return a == null ? "" : a.label;
    }

    /** Apre un'app passando prima dal benessere digitale (focus, limiti, pausa). */
    private void launch(AppEntry a, View v) {
        if (a == null) return;
        if (appLocked(a.key) && System.currentTimeMillis() >= authUntil) {
            // app bloccata: si apre solo dopo impronta, volto o PIN
            authenticate(a.label, T.t("Sblocca per aprire l'app"), () -> launchUnlocked(a, v));
            return;
        }
        launchUnlocked(a, v);
    }

    // ---------- app bloccate ----------

    private boolean appLocked(String key) {
        return AppLock.locked(prefs.getStringSet(AppLock.PREF, null), key);
    }

    /** Un'app del pacchetto è bloccata (per scorciatoie e widget che aprono l'app senza passare dall'icona). */
    private boolean pkgLocked(String pkg) {
        return AppLock.pkgLocked(prefs.getStringSet(AppLock.PREF, null), pkg);
    }

    /** Esegue {@code ok} subito, o dopo lo sblocco se l'app del pacchetto è bloccata. */
    @Override
    public void unlockedPkg(String pkg, Runnable ok) {
        if (pkgLocked(pkg) && System.currentTimeMillis() >= authUntil) {
            authenticate(labelForPkg(pkg), T.t("Sblocca per aprire l'app"), ok);
        } else ok.run();
    }

    private String labelForPkg(String pkg) {
        for (AppEntry e : allApps) if (e.component.getPackageName().equals(pkg)) return e.label;
        return pkg;
    }

    private void toggleAppLock(AppEntry a) {
        Set<String> s = new HashSet<>(prefs.getStringSet(AppLock.PREF, new HashSet<>()));
        if (s.contains(a.key)) {
            // anche per togliere il blocco serve sbloccare: altrimenti basterebbe la pressione prolungata
            authenticate(a.label, T.t("Sblocca per togliere il blocco"), () -> {
                Set<String> n = new HashSet<>(prefs.getStringSet(AppLock.PREF, new HashSet<>()));
                n.remove(a.key);
                prefs.edit().putStringSet(AppLock.PREF, n).apply();
                toast(a.label + T.t(" non è più bloccata"));
            });
            return;
        }
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) {
            Sheet.confirm(this, th, T.t("Serve un blocco schermo"),
                    T.t("Per bloccare un'app imposta prima un'impronta, un PIN o una sequenza nelle impostazioni di sicurezza del telefono."),
                    T.t("Apri le impostazioni"), () -> safeStart(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)));
            return;
        }
        s.add(a.key);
        prefs.edit().putStringSet(AppLock.PREF, s).apply();
        toast(a.label + T.t(" si aprirà solo con impronta, volto o PIN"));
    }

    private void launchUnlocked(AppEntry a, View v) {
        String pkg = a.component.getPackageName();
        if (clearNewApp(pkg)) drawerDirty = true;
        if (Usage.paused(prefs, pkg)) {
            focusSheet(a, v);
            return;
        }
        int lim = Usage.limit(prefs, pkg);
        if (lim > 0 && !Usage.inGrace(pkg) && Usage.granted(this)) {
            bg(appExec, () -> {
                long ms = Usage.todayMs(this, pkg);
                ui.post(() -> {
                    if (destroyed) return;
                    if (ms >= lim * 60000L) limitSheet(a, v, ms, lim);
                    else mindfulThenLaunch(a, v);
                });
            });
            return;
        }
        mindfulThenLaunch(a, v);
    }

    // ---------- andare e tornare dalle app ----------

    /** Ultima icona toccata per aprire un'app: è il posto più naturale in cui farla rientrare. */
    private java.lang.ref.WeakReference<View> lastFrom;
    private boolean homeAway, wasStopped, wasLocked;

    /** L'icona di quest'app fra quelle in vista sulla home: prima quella da cui è partita, poi pagina, dock e cartelle. */
    private View landingSpot(ComponentName app, UserHandle user, RectF r) {
        if (pager == null || pager.getCurrent() >= grids.size()) return null;
        View from = lastFrom == null ? null : lastFrom.get(), spot = null;
        TileGrid g = grids.get(pager.getCurrent());
        List<View> all = new ArrayList<>();
        if (arc == null && dock.getVisibility() == View.VISIBLE) for (int i = 0; i < dock.getChildCount(); i++) all.add(dock.getChildAt(i));
        if (arc != null) for (int i = 0; i < arc.getChildCount(); i++) if (arc.getChildAt(i).getAlpha() > 0.6f) all.add(arc.getChildAt(i));
        for (int i = 0; i < g.getChildCount(); i++) all.add(g.getChildAt(i));
        for (View v : all) {
            String key = v instanceof AppTile ? ((AppTile) v).item.data : v.getTag(R_KEY) instanceof String ? (String) v.getTag(R_KEY) : null;
            boolean mine = key != null && opens(key, app, user);
            if (!mine && v instanceof FolderTile) for (String k : FolderTile.apps(((FolderTile) v).item)) mine |= opens(k, app, user);
            if (!mine || !v.isShown() || v.getWidth() == 0) continue;
            if (v == from) {
                spot = v;
                break;
            }
            // un'icona vera vale più di una cartella che contiene l'app
            if (spot == null || spot instanceof FolderTile && !(v instanceof FolderTile)) spot = v;
        }
        if (spot == null) return null;
        // la posizione che conta è quella a riposo: la home può essere ancora un po' arretrata
        float k = homeBox.getScaleX();
        homeBox.setScaleX(1f);
        homeBox.setScaleY(1f);
        int[] l = new int[2];
        spot.getLocationInWindow(l);
        homeBox.setScaleX(k);
        homeBox.setScaleY(k);
        RectF in = spot instanceof AppTile ? ((AppTile) spot).iconRect() : null;
        if (in != null) r.set(l[0] + in.left, l[1] + in.top, l[0] + in.right, l[1] + in.bottom);
        else r.set(l[0], l[1], l[0] + spot.getWidth() * spot.getScaleX(), l[1] + spot.getHeight() * spot.getScaleY());
        return spot;
    }

    private boolean opens(String key, ComponentName app, UserHandle user) {
        AppEntry a = appsByKey.get(key);
        return a != null && a.component.getPackageName().equals(app.getPackageName()) && user.equals(a.user);
    }

    /** Aprendo un'app la home arretra di poco: l'app viene avanti, la home resta dietro. */
    private void homeBack() {
        if (drawerOpen || panelOpen || settingsOpen || !prefs.getBoolean("homeDepth", true) || prefs.getInt("openAnim", 0) == 3) return;
        homeAway = true;
        Move.of(homeBox).spring(150f, 1f).to(1f, 0, 0, 0.93f).start();
        // se ciò che si è aperto non copre la home (una finestrella), la home torna avanti da sola
        ui.postDelayed(() -> {
            if (homeAway && !destroyed && started) {
                homeAway = false;
                if (!drawerOpen && !panelOpen && !settingsOpen) Move.of(homeBox).spring(300f, 0.9f).to(1f, 0, 0, 1f).start();
            }
        }, 1100);
    }

    /** La home torna in vista: dopo un'app avanza con una molla, dopo lo sblocco le icone arrivano dal centro. */
    private void homeComing() {
        boolean stopped = wasStopped, locked = wasLocked;
        wasStopped = wasLocked = homeAway = false;
        if (!stopped || drawerOpen || panelOpen || settingsOpen || onboarding != null || !Motion.systemOn()) return;
        if (locked) {
            if (prefs.getBoolean("unlockIn", true)) cascade();
        } else if (prefs.getBoolean("homeDepth", true)) {
            Move.stop(homeBox);
            menuRest(homeBox);
            homeBox.setScaleX(0.93f);
            homeBox.setScaleY(0.93f);
            Move.of(homeBox).spring(240f, 0.8f).to(1f, 0, 0, 1f).start();
        }
        if (!locked) ui.postDelayed(this::arrive, 90);
    }

    /**
     * Se Android non ha chiesto dove far rientrare l'app (con Indietro non lo fa mai), non possiamo muovere la sua finestra:
     * è l'icona ad accoglierla, stringendosi al suo posto mentre l'app svanisce.
     */
    private void arrive() {
        if (destroyed || !started) return;
        if (IconLanding.active()) return;
        if (IconLanding.last == IconLanding.NONE || asked == null) IconLanding.last = IconLanding.NOT_ASKED;
        asked = null;
        View v = lastFrom == null ? null : lastFrom.get();
        lastFrom = null;
        if (v == null || !prefs.getBoolean("landIcon", true) || !v.isShown() || drawerOpen || panelOpen || settingsOpen) return;
        boolean icon = v instanceof AppTile || v instanceof FolderTile || v.getParent() == dock;
        if (!icon) return;
        final float alpha = v.getAlpha();
        Move.stop(v);
        v.setScaleX(1.45f);
        v.setScaleY(1.45f);
        v.setAlpha(alpha * 0.25f);
        Move.of(v).spring(300f, 0.72f).fade(300f).to(alpha, 0, 0, 1f).start();
    }

    /** Presente se nell'ultimo ritorno Android ha chiesto dell'icona. */
    private Boolean asked;

    private String landingState() {
        switch (IconLanding.last) {
            case IconLanding.NOT_ASKED: return T.t("Ultimo ritorno: Android non ha chiesto dell'icona (con Indietro non lo fa mai)");
            case IconLanding.NOT_SEEN: return T.t("Ultimo ritorno: l'icona di quell'app non era in vista");
            case IconLanding.SENT: return T.t("Ultimo ritorno: interrotto a metà");
            case IconLanding.DONE: return T.t("Ultimo ritorno: riuscito");
            case IconLanding.IGNORED: return T.t("Ultimo ritorno: Android ha chiesto dell'icona ma non l'ha usata");
            default: return T.t("Tornando alla home con il gesto, l'app rimpicciolisce nella sua icona. Dipende dal telefono");
        }
    }

    private void cascade() {
        if (pager == null || pager.getCurrent() >= grids.size() || root.getHeight() == 0) return;
        List<View> all = new ArrayList<>();
        TileGrid g = grids.get(pager.getCurrent());
        for (int i = 0; i < g.getChildCount(); i++) all.add(g.getChildAt(i));
        if (arc == null) for (int i = 0; i < dock.getChildCount(); i++) all.add(dock.getChildAt(i));
        float cx = root.getWidth() / 2f, cy = root.getHeight() / 2f, far = (float) Math.hypot(cx, cy);
        int[] l = new int[2];
        for (View v : all) {
            if (Move.of(v).running()) continue; // sta già arrivando
            v.getLocationInWindow(l);
            final float alpha = v.getAlpha(), d = (float) Math.hypot(l[0] + v.getWidth() / 2f - cx, l[1] + v.getHeight() / 2f - cy) / far;
            if (v.getVisibility() != View.VISIBLE || alpha == 0) continue;
            v.setAlpha(0f);
            v.setScaleX(0.8f);
            v.setScaleY(0.8f);
            ui.postDelayed(() -> Move.of(v).spring(260f, 0.74f).fade(420f).to(alpha, 0, 0, 1f).start(), Math.round(d * 130 * Motion.factor));
        }
    }

    /** Animazione di apertura scelta nelle impostazioni: 0 zoom, 1 rivelazione circolare, 2 dissolvenza, 3 nessuna. */
    private Bundle openAnim(View v) {
        switch (Math.max(0, Math.min(3, prefs.getInt("openAnim", 0)))) {
            case 1:
                return ActivityOptions.makeClipRevealAnimation(v, 0, 0, v.getWidth(), v.getHeight()).toBundle();
            case 2:
                return ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, android.R.anim.fade_out).toBundle();
            case 3:
                return ActivityOptions.makeCustomAnimation(this, R.anim.dot_open_none, R.anim.dot_open_none).toBundle();
            default:
                RectF in = v instanceof AppTile ? ((AppTile) v).iconRect() : null; // dall'icona, non da tutta la casella
                if (in != null) return ActivityOptions.makeScaleUpAnimation(v, Math.round(in.left), Math.round(in.top),
                        Math.round(in.width()), Math.round(in.height())).toBundle();
                return ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.getWidth(), v.getHeight()).toBundle();
        }
    }

    private void launchNow(AppEntry a, View v) {
        if (a == null) return;
        if (v != null && !v.isAttachedToWindow()) v = null;
        try {
            Rect r = null;
            Bundle opts = null;
            if (v != null && v.getWidth() > 0) {
                r = new Rect();
                v.getGlobalVisibleRect(r);
                opts = openAnim(v);
            }
            launcherApps.startMainActivity(a.component, a.user, r, opts);
            lastFrom = v == null ? null : new java.lang.ref.WeakReference<>(v);
            homeBack();
        } catch (Exception e) {
            toast(T.t("Impossibile aprire ") + a.label);
        }
    }

    // =====================================================================
    // Benessere digitale: tempo di utilizzo, limiti, pausa prima di aprire, focus
    // =====================================================================

    private void mindfulThenLaunch(AppEntry a, View v) {
        String pkg = a.component.getPackageName();
        if (!Usage.mindful(prefs).contains(pkg) || Usage.inGrace(pkg)) {
            launchNow(a, v);
            return;
        }
        String msg = T.t("Stai per aprire ") + a.label + T.t(". Prenditi qualche secondo: ti serve davvero adesso?");
        Sheet.pause(this, th, T.t("Un respiro"), msg, 5, new String[]{T.t("Lascia stare"), T.t("Apri ") + a.label}, w -> {
            Usage.grant(pkg, 3);
            launchNow(a, v);
        });
    }

    private void focusSheet(AppEntry a, View v) {
        String pkg = a.component.getPackageName();
        long until = prefs.getLong("focusUntil", 0);
        String when = until == Long.MAX_VALUE ? T.t("finché non lo spegni") : T.t("fino alle ") + hhmm(until);
        Sheet.pause(this, th, T.t("Focus attivo"),
                a.label + T.t(" è in pausa ") + when + T.t(". L'hai scelta tu come distrazione da tenere lontana."), 10,
                new String[]{T.t("Torna a concentrarti"), T.t("Apri per 5 minuti"), T.t("Termina il focus")}, w -> {
                    if (w == 1) Usage.grant(pkg, 5);
                    else stopFocus();
                    DotAccessibility.reset();
                    launchNow(a, v);
                });
    }

    private void limitSheet(AppEntry a, View v, long ms, int lim) {
        String pkg = a.component.getPackageName();
        Sheet.pause(this, th, T.t("Limite raggiunto"),
                T.t("Oggi hai usato ") + a.label + T.t(" per ") + Usage.fmt(ms) + T.t(". Il limite che hai scelto è ")
                        + Usage.fmt(lim * 60000L) + ".", 10,
                new String[]{T.t("Va bene, basta così"), T.t("Ancora 5 minuti"), T.t("Ancora 15 minuti"), T.t("Ignora il limite per oggi")},
                w -> {
                    long mins = w == 1 ? 5 : w == 2 ? 15 : (Usage.startOfToday() + 86400000L - System.currentTimeMillis()) / 60000 + 1;
                    Usage.grant(pkg, mins);
                    DotAccessibility.reset();
                    launchNow(a, v);
                });
    }

    /** Il servizio di accessibilità ha riportato alla home da un'app in pausa. */
    private void handleBlocked(Intent intent) {
        if (intent == null) return;
        String pkg = intent.getStringExtra("blocked");
        if (pkg == null) return;
        // la home è aperta a tutte le app: si accetta solo la richiesta del nostro servizio
        if (intent.getLongExtra("tok", 0) != DotAccessibility.TOKEN) {
            intent.removeExtra("blocked");
            return;
        }
        String why = intent.getStringExtra("why");
        intent.removeExtra("blocked");
        AppEntry a = null;
        for (AppEntry e : allApps) {
            if (e.component.getPackageName().equals(pkg)) {
                a = e;
                if (e.user == null || e.user.equals(android.os.Process.myUserHandle())) break;
            }
        }
        if (a == null) return;
        final AppEntry fa = a;
        Sheet.dismissOpen();
        if ("limit".equals(why)) {
            int lim = Usage.limit(prefs, pkg);
            bg(appExec, () -> {
                long ms = Usage.todayMs(this, pkg);
                ui.post(() -> {
                    if (!destroyed) limitSheet(fa, null, ms, lim);
                });
            });
        } else focusSheet(fa, null);
    }

    private String hhmm(long t) {
        return new java.text.SimpleDateFormat(h24 ? "HH:mm" : "h:mm a", T.loc()).format(new java.util.Date(t));
    }

    // ---------- focus ----------

    private void focusMenu() {
        if (Usage.focusOn(prefs)) {
            long until = prefs.getLong("focusUntil", 0);
            String[] o = {T.t("Termina il focus"), T.t("Aggiungi 30 minuti"), T.t("Scegli le app che distraggono")};
            Sheet.list(this, th, T.t("Focus ") + (until == Long.MAX_VALUE ? T.t("attivo") : T.t("fino alle ") + hhmm(until)), o, -1, w -> {
                if (w == 0) stopFocus();
                else if (w == 1) startFocus(until == Long.MAX_VALUE ? Long.MAX_VALUE : until + 30 * 60000L);
                else pickFocusApps(null);
            });
            return;
        }
        if (Usage.focusApps(prefs).isEmpty()) {
            pickFocusApps(this::focusMenu);
            return;
        }
        String[] o = {T.t("25 minuti"), T.t("50 minuti"), T.t("1 ora"), T.t("2 ore"), T.t("Finché non lo spengo"), T.t("Scegli le app che distraggono")};
        long[] mins = {25, 50, 60, 120, -1};
        Sheet.list(this, th, T.t("Inizia il focus"), o, -1, w -> {
            if (w == 5) pickFocusApps(null);
            else startFocus(mins[w] < 0 ? Long.MAX_VALUE : System.currentTimeMillis() + mins[w] * 60000L);
        });
    }

    private void startFocus(long until) {
        prefs.edit().putLong("focusUntil", until).apply();
        if (prefs.getBoolean("focusDnd", false)) {
            if (DotNotifications.setDnd(true)) prefs.edit().putBoolean("focusDndSet", true).apply();
            else toast(T.t("Per attivare Non disturbare serve l'accesso alle notifiche"));
        }
        Usage.GRACE.clear();
        DotAccessibility.reset();
        int n = Usage.focusApps(prefs).size();
        toast(T.t("Focus attivo: ") + n + T.n(n, " app in pausa", " app in pausa"));
        updateWellbeing();
        if (settingsOpen) refillSettings();
    }

    private void stopFocus() {
        prefs.edit().putLong("focusUntil", 0).apply();
        if (prefs.getBoolean("focusDndSet", false)) {
            DotNotifications.setDnd(false);
            prefs.edit().putBoolean("focusDndSet", false).apply();
        }
        DotAccessibility.reset();
        updateWellbeing();
        if (settingsOpen) refillSettings();
    }

    /** Stato del focus per i widget e il cassetto; chiude il focus scaduto. */
    private void updateWellbeing() {
        long until = prefs.getLong("focusUntil", 0);
        if (until != 0 && until <= System.currentTimeMillis()) {
            prefs.edit().putLong("focusUntil", 0).apply();
            if (prefs.getBoolean("focusDndSet", false)) {
                DotNotifications.setDnd(false);
                prefs.edit().putBoolean("focusDndSet", false).apply();
            }
            until = 0;
        }
        boolean was = Usage.focusActive;
        Usage.focusActive = until > System.currentTimeMillis();
        Usage.focusUntil = until;
        Usage.permitted = Usage.granted(this);
        refreshTiles("focus");
        if (was != Usage.focusActive) onNotificationsChanged();
    }

    private void refreshUsage() {
        updateWellbeing();
        if (!Usage.permitted) return;
        boolean any = false;
        for (Item it : Item.leaves(items)) if ("usage".equals(it.type)) any = true;
        if (!any && !settingsOpen) return;
        bg(appExec, () -> {
            Usage.refreshToday(getApplicationContext());
            ui.post(() -> {
                if (!destroyed) refreshTiles("usage");
            });
        });
    }

    /** Ordine "Più usate": ricalcola le aperture recenti al massimo ogni mezz'ora, mai mentre il cassetto è aperto. */
    private void refreshFreq() {
        if (!Freq.on && !arcFreq() || !Freq.stale() || !Usage.granted(this)) return;
        bg(appExec, () -> {
            boolean changed = Freq.compute(getApplicationContext());
            ui.post(() -> {
                if (destroyed || !changed) return;
                if (Freq.on) drawerDirty = true; // si riordina alla prossima apertura, non sotto il dito
                if (arcFreq()) buildDock();
            });
        });
    }

    /** L'app è in pausa (focus o profilo di lavoro sospeso)? Icona attenuata nel cassetto, nel dock e sulla home. */
    public boolean dimmed(String key) {
        if (key == null) return false;
        AppEntry a = appsByKey.get(key);
        if (a == null) return false;
        if (a.user != null && quietUsers.contains(a.user)) return true;
        return Usage.focusActive && Usage.focusApps(prefs).contains(a.component.getPackageName());
    }

    // ---------- profilo di lavoro ----------

    /** Profili (di lavoro) attualmente in pausa. */
    private final Set<android.os.UserHandle> quietUsers = new HashSet<>();

    private boolean hasWorkProfile() {
        try {
            return Private.profiles(launcherApps).size() > 1;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean workPaused() {
        return !quietUsers.isEmpty();
    }

    /** Rilegge quali profili sono in pausa; true se è cambiato qualcosa. */
    private boolean readQuiet() {
        Set<android.os.UserHandle> now = new HashSet<>();
        try {
            android.os.UserManager um = userManager();
            android.os.UserHandle me = android.os.Process.myUserHandle();
            for (android.os.UserHandle u : Private.profiles(launcherApps)) {
                if (!u.equals(me) && um.isQuietModeEnabled(u)) now.add(u);
            }
        } catch (Exception ignored) {
        }
        if (now.equals(quietUsers)) return false;
        quietUsers.clear();
        quietUsers.addAll(now);
        return true;
    }

    private void setWorkPaused(boolean pause) {
        if (Build.VERSION.SDK_INT < 28) {
            toast(T.t("Mettere in pausa le app di lavoro richiede Android 9 o successivo"));
            return;
        }
        android.os.UserHandle me = android.os.Process.myUserHandle();
        try {
            for (android.os.UserHandle u : Private.profiles(launcherApps)) {
                if (!u.equals(me)) userManager().requestQuietModeEnabled(pause, u);
            }
        } catch (SecurityException e) {
            toast(T.t("Serve che You Launcher sia il launcher predefinito"));
            return;
        } catch (Exception e) {
            toast(T.t("Impossibile cambiare lo stato delle app di lavoro"));
            return;
        }
        ui.postDelayed(this::onWorkProfileChanged, 600);
    }

    private void onWorkProfileChanged() {
        if (destroyed) return;
        if (readQuiet()) onNotificationsChanged();
    }

    private final BroadcastReceiver profileReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            onPrivateChanged();
            onWorkProfileChanged();
        }
    };

    // ---------- Spazio privato ----------

    /** Chiesto lo sblocco: appena Android conferma, le app si mostrano. */
    private long privateAsked;
    private Dialog privateSheet;

    @Override
    public boolean hasPrivate() {
        return Private.user(launcherApps) != null;
    }

    @Override
    public void openPrivate() {
        UserHandle u = Private.user(launcherApps);
        if (u == null) {
            toast(T.t("Prima crealo nelle impostazioni di Android, in Sicurezza e privacy"));
            return;
        }
        if (!Private.locked(this, u)) {
            showPrivate(u);
            return;
        }
        privateAsked = android.os.SystemClock.elapsedRealtime();
        lockPrivate(u, false);
    }

    private void lockPrivate(UserHandle u, boolean lock) {
        if (Build.VERSION.SDK_INT < 28) return;
        try {
            userManager().requestQuietModeEnabled(lock, u); // per aprirlo è Android a chiedere impronta, volto o PIN
        } catch (RuntimeException e) {
            toast(T.t("Serve che You Launcher sia il launcher predefinito"));
        }
    }

    private void onPrivateChanged() {
        UserHandle u = Private.user(launcherApps);
        if (u == null || Private.locked(this, u)) {
            if (privateSheet != null && privateSheet.isShowing()) privateSheet.dismiss();
            privateSheet = null;
        } else if (privateAsked > 0 && android.os.SystemClock.elapsedRealtime() - privateAsked < 120000) {
            privateAsked = 0;
            showPrivate(u);
        }
    }

    private void showPrivate(UserHandle u) {
        bg(appExec, () -> {
            final List<AppEntry> l = new ArrayList<>();
            final List<Bitmap> icons = new ArrayList<>();
            String style = prefs.getString("icons", IconFactory.AUTO);
            try {
                for (LauncherActivityInfo i : launcherApps.getActivityList(null, u)) {
                    AppEntry a = new AppEntry();
                    a.label = String.valueOf(i.getLabel());
                    a.component = i.getComponentName();
                    a.user = u;
                    a.key = "";
                    a.icon = i.getIcon(0);
                    l.add(a);
                }
            } catch (RuntimeException ignored) { // richiuso nel frattempo
            }
            final Collator col = Collator.getInstance(T.loc());
            Collections.sort(l, (x, y) -> col.compare(x.label, y.label));
            for (AppEntry a : l) icons.add(makeIcon(a, px(54), style, false, IconFactory.MODE_AUTO, null));
            ui.post(() -> {
                if (destroyed || Private.locked(this, u)) return;
                final Bitmap lock = SectionIcons.bitmap(SectionIcons.LOCK, px(54), th.onSecondaryContainer, th.accent, th.secondaryContainer);
                privateSheet = Sheet.grid(this, th, T.t("Spazio privato"), l.size() + 1, i -> i < l.size() ? icons.get(i) : lock, i -> i < l.size() ? l.get(i).label : T.t("Blocca"), i -> {
                    if (i == l.size()) lockPrivate(u, true);
                    else openPrivateApp(l.get(i));
                }, i -> {
                    if (i < l.size()) appInfo(l.get(i));
                }, T.t("Tocca per aprire · tieni premuta per le informazioni"));
            });
        });
    }

    private void openPrivateApp(AppEntry a) {
        try {
            launcherApps.startMainActivity(a.component, a.user, null, null);
        } catch (RuntimeException e) {
            toast(T.t("Impossibile aprire l'app"));
        }
    }

    private void pickFocusApps(Runnable after) {
        pickApps(T.t("App che distraggono"), Usage.focusApps(prefs), sel -> {
            prefs.edit().putStringSet("focusApps", sel).apply();
            DotAccessibility.reset();
            if (Usage.focusActive) {
                refreshDrawer();
                refreshAppViews();
                buildDock();
            }
            if (settingsOpen) refillSettings();
            if (after != null && !sel.isEmpty()) after.run();
        });
    }

    interface OnApps {
        void picked(Set<String> pkgs);
    }

    /** Scelta multipla di app (per pacchetto): si tocca per selezionare, si conferma chiudendo. */
    private void pickApps(String title, Set<String> selected, OnApps done) {
        final Set<String> sel = new HashSet<>(selected);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView hint = new TextView(this);
        hint.setText(T.t("Tocca le app per sceglierle, poi chiudi il pannello."));
        hint.setTextColor(th.sub);
        hint.setTypeface(th.bodyFace);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setPadding(px(14), 0, px(14), px(8));
        list.addView(hint);
        Set<String> seen = new HashSet<>();
        for (AppEntry a : allApps) {
            String pkg = a.component.getPackageName();
            if (!seen.add(pkg)) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(12), px(8), px(14), px(8));
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(iconFor(a.key, px(36)));
            row.addView(iv, new LinearLayout.LayoutParams(px(36), px(36)));
            TextView t = new TextView(this);
            t.setText(a.label);
            t.setTextColor(th.onTile);
            t.setTypeface(th.bodyFace);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            t.setPadding(px(14), 0, px(8), 0);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            View check = new View(this);
            Runnable paint = () -> {
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                if (sel.contains(pkg)) g.setColor(th.accent);
                else g.setStroke(px(2), Theme.alpha(th.onTile, 0.35f));
                check.setBackground(g);
            };
            paint.run();
            row.addView(check, new LinearLayout.LayoutParams(px(20), px(20)));
            row.setOnClickListener(x -> {
                if (!sel.remove(pkg)) sel.add(pkg);
                paint.run();
                x.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            });
            list.addView(row);
        }
        Dialog d = Sheet.custom(this, th, title, list);
        d.setOnDismissListener(x -> done.picked(sel));
    }

    // ---------- tempo di utilizzo e limiti ----------

    @Override
    public boolean gesturesOn() {
        return DotAccessibility.active();
    }

    @Override
    public void askGestures() {
        askAccessibility(T.t("Attiva i gesti di sistema"),
                T.t("Il doppio tocco su uno spazio vuoto spegne e blocca lo schermo. Per farlo serve il servizio ")
                        + T.t("\"Gesti di You Launcher\" in Accessibilità. Non legge lo schermo e non raccoglie dati.\n\n"));
    }

    @Override
    public void askUsageAccess() {
        Sheet.confirm(this, th, T.t("Tempo di utilizzo"),
                T.t("Per sapere quanto usi ogni app, You Launcher ha bisogno dell'accesso ai dati di utilizzo. ")
                        + T.t("I dati vengono letti solo sul telefono, quando servono, e non vengono salvati né inviati.\n\n")
                        + T.t("Nell'elenco che si apre scegli You Launcher e attiva \"Consenti accesso\"."),
                T.t("Apri le impostazioni"), () -> {
                    Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                    if (Build.VERSION.SDK_INT >= 29) i.setData(Uri.fromParts("package", getPackageName(), null));
                    try {
                        startActivity(i);
                    } catch (Exception e) {
                        safeStart(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                    }
                });
    }

    /** Tempo di utilizzo di oggi: ogni app con la sua barra, in proporzione alla più usata. Tocco = limiti e pause. */
    private void usageSheet(List<Usage.App> l) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(4), 0, px(4), px(8));
        final Dialog[] dlg = new Dialog[1];
        long max = 1;
        for (Usage.App u : l) max = Math.max(max, u.ms);
        int shown = 0;
        for (Usage.App u : l) {
            AppEntry a = entryForPkg(u.pkg);
            if (a == null) continue;
            int lim = Usage.limit(prefs, u.pkg);
            boolean over = lim > 0 && u.ms >= lim * 60000L;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(10), px(10), px(10), px(10));
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(iconFor(a.key, px(40)));
            row.addView(iv, new LinearLayout.LayoutParams(px(40), px(40)));
            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.addView(usageText(a.label, 16, th.onTile), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(usageText(Usage.fmt(u.ms), 14, over ? th.accentText : th.sub));
            tx.addView(top);
            // barra: parte piena e parte vuota in proporzione, dentro un binario arrotondato
            LinearLayout track = new LinearLayout(this);
            GradientDrawable tb = new GradientDrawable();
            tb.setCornerRadius(px(3));
            tb.setColor(Theme.alpha(th.accent, 0.18f));
            track.setBackground(tb);
            View fill = new View(this);
            GradientDrawable fb = new GradientDrawable();
            fb.setCornerRadius(px(3));
            fb.setColor(shown == 0 ? th.accent : Theme.alpha(th.accent, 0.65f));
            fill.setBackground(fb);
            float part = Math.max(0.02f, u.ms / (float) max);
            track.addView(fill, new LinearLayout.LayoutParams(0, px(6), part));
            track.addView(new View(this), new LinearLayout.LayoutParams(0, px(6), 1f - part));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(6));
            bl.topMargin = px(5);
            bl.bottomMargin = px(4);
            tx.addView(track, bl);
            tx.addView(usageText(u.opens + T.n(u.opens, " apertura", " aperture")
                    + (lim > 0 ? T.t(" · limite ") + Usage.fmt(lim * 60000L) : ""), 12, th.sub));
            LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            xl.leftMargin = px(14);
            row.addView(tx, xl);
            row.setOnClickListener(v -> {
                if (dlg[0] != null) dlg[0].dismiss();
                appWellbeing(a);
            });
            box.addView(row);
            shown++;
        }
        if (shown == 0) {
            toast(T.t("Oggi non hai ancora usato nessuna app"));
            return;
        }
        dlg[0] = Sheet.custom(this, th, T.t("Oggi · ") + Usage.fmt(Usage.total), box);
    }

    private TextView usageText(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private void showUsage() {
        if (!Usage.granted(this)) {
            askUsageAccess();
            return;
        }
        bg(appExec, () -> {
            Usage.refreshToday(getApplicationContext());
            ui.post(() -> {
                if (destroyed) return;
                refreshTiles("usage");
                usageSheet(Usage.today);
            });
        });
    }

    private AppEntry entryForPkg(String pkg) {
        AppEntry found = null;
        for (AppEntry e : allApps) {
            if (!e.component.getPackageName().equals(pkg)) continue;
            if (found == null || e.user == null || e.user.equals(android.os.Process.myUserHandle())) found = e;
        }
        return found;
    }

    /** Impostazioni di benessere di una singola app. */
    private void appWellbeing(AppEntry a) {
        String pkg = a.component.getPackageName();
        int lim = Usage.limit(prefs, pkg);
        boolean mind = Usage.mindful(prefs).contains(pkg);
        boolean dist = Usage.focusApps(prefs).contains(pkg);
        String[] o = {
                lim > 0 ? T.t("Limite giornaliero: ") + Usage.fmt(lim * 60000L) : T.t("Imposta un limite giornaliero"),
                mind ? T.t("Pausa prima di aprire: attiva") : T.t("Pausa prima di aprire: spenta"),
                dist ? T.t("Distrae (in pausa durante il focus): sì") : T.t("Distrae (in pausa durante il focus): no"),
                T.t("Tempo di utilizzo di oggi")
        };
        Sheet.list(this, th, a.label, o, -1, w -> {
            if (w == 0) chooseLimit(a);
            else if (w == 1) {
                Set<String> s = Usage.mindful(prefs);
                if (mind) s.remove(pkg);
                else s.add(pkg);
                prefs.edit().putStringSet("mindful", s).apply();
                toast(mind ? T.t("Pausa tolta") : T.t("Prima di aprire ") + a.label + T.t(" ci sarà un respiro di 5 secondi"));
                if (settingsOpen) refillSettings();
            } else if (w == 2) {
                Set<String> s = Usage.focusApps(prefs);
                if (dist) s.remove(pkg);
                else s.add(pkg);
                prefs.edit().putStringSet("focusApps", s).apply();
                DotAccessibility.reset();
                if (Usage.focusActive) onNotificationsChanged();
                if (settingsOpen) refillSettings();
            } else {
                if (!Usage.granted(this)) {
                    askUsageAccess();
                    return;
                }
                bg(appExec, () -> {
                    List<Usage.App> l = Usage.compute(getApplicationContext(), Usage.startOfToday());
                    long ms = 0;
                    int opens = 0;
                    for (Usage.App u : l) {
                        if (u.pkg.equals(pkg)) {
                            ms = u.ms;
                            opens = u.opens;
                        }
                    }
                    final long fms = ms;
                    final int fo = opens;
                    ui.post(() -> {
                        if (!destroyed) toast(a.label + T.t(" oggi: ") + Usage.fmt(fms) + ", " + fo + T.n(fo, " apertura", " aperture"));
                    });
                });
            }
        });
    }

    private void chooseLimit(AppEntry a) {
        String pkg = a.component.getPackageName();
        if (!Usage.granted(this)) {
            askUsageAccess();
            return;
        }
        String[] o = {T.t("Nessun limite"), T.t("15 minuti"), T.t("30 minuti"), T.t("45 minuti"), T.t("1 ora"), T.t("1 ora e mezza"), T.t("2 ore"), T.t("3 ore")};
        int[] m = {0, 15, 30, 45, 60, 90, 120, 180};
        int cur = Usage.limit(prefs, pkg), sel = 0;
        for (int i = 0; i < m.length; i++) if (m[i] == cur) sel = i;
        Sheet.list(this, th, T.t("Limite per ") + a.label, o, sel, w -> {
            Usage.setLimit(prefs, pkg, m[w]);
            Usage.GRACE.remove(pkg);
            DotAccessibility.reset();
            toast(m[w] == 0 ? T.t("Limite tolto") : T.t("Limite: ") + o[w] + T.t(" al giorno"));
            if (settingsOpen) refillSettings();
        });
    }

    private void limitsMenu() {
        if (!Usage.granted(this)) {
            askUsageAccess();
            return;
        }
        List<AppEntry> with = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (String pkg : Usage.limited(prefs)) {
            AppEntry a = entryForPkg(pkg);
            if (a == null) continue;
            with.add(a);
            labels.add(a.label + " · " + Usage.fmt(Usage.limit(prefs, pkg) * 60000L));
        }
        labels.add(T.t("+ Aggiungi un limite"));
        Sheet.list(this, th, T.t("Limiti giornalieri"), labels.toArray(new String[0]), -1, w -> {
            if (w < with.size()) chooseLimit(with.get(w));
            else {
                String[] names = new String[allApps.size()];
                for (int i = 0; i < names.length; i++) names[i] = allApps.get(i).label;
                Sheet.list(this, th, T.t("Scegli l'app"), names, -1, x -> chooseLimit(allApps.get(x)));
            }
        });
    }

    private void wellbeingSettings(SettingsScreen st) {
        st.section(T.t("Benessere digitale"));
        boolean granted = Usage.granted(this);
        st.row(WidgetTile.HOURGLASS, T.t("Tempo di utilizzo"), granted
                ? (Usage.computedAt > 0 ? T.t("Oggi: ") + Usage.fmt(Usage.total) : T.t("Tocca per vedere le app di oggi"))
                : T.t("Tocca per consentire l'accesso ai dati di utilizzo"), this::showUsage);
        long until = prefs.getLong("focusUntil", 0);
        st.row(WidgetTile.TARGET, T.t("Modalità focus"), Usage.focusOn(prefs)
                ? (until == Long.MAX_VALUE ? T.t("Attiva") : T.t("Attiva fino alle ") + hhmm(until)) : T.t("Spenta: tocca per iniziare"),
                this::focusMenu);
        int nf = Usage.focusApps(prefs).size();
        st.row(SectionIcons.BLOCK, T.t("App che distraggono"), nf == 0 ? T.t("Nessuna: scegli quali mettere in pausa nel focus")
                : nf + T.n(nf, " app in pausa durante il focus", " app in pausa durante il focus"), () -> pickFocusApps(null));
        st.toggle(SectionIcons.DND, T.t("Non disturbare durante il focus"), T.t("Silenzia le notifiche (serve l'accesso alle notifiche)"),
                prefs.getBoolean("focusDnd", false), on -> {
                    prefs.edit().putBoolean("focusDnd", on).apply();
                    if (on && !DotNotifications.active()) askNotificationAccess();
                });
        int nl = Usage.limited(prefs).size();
        st.row(SectionIcons.TIMER, T.t("Limiti giornalieri"), nl == 0 ? T.t("Nessuno") : nl + T.n(nl, " app con limite", " app con limite"),
                this::limitsMenu);
        int nm = Usage.mindful(prefs).size();
        st.row(SectionIcons.PAUSE, T.t("Pausa prima di aprire"), nm == 0 ? T.t("Un respiro di 5 secondi prima delle app che scegli")
                : nm + T.n(nm, " app", " app") + T.t(" con un respiro prima di aprirsi"),
                () -> pickApps(T.t("Pausa prima di aprire"), Usage.mindful(prefs), sel -> {
                    prefs.edit().putStringSet("mindful", sel).apply();
                    if (settingsOpen) refillSettings();
                }));
        st.toggle(SectionIcons.LOCK, T.t("Blocco rigido"),
                T.t("Riporta alla home anche se apri l'app dalle notifiche o dalle recenti (usa il servizio di accessibilità)"),
                prefs.getBoolean("hardBlock", false), on -> {
                    prefs.edit().putBoolean("hardBlock", on).apply();
                    DotAccessibility.reset();
                    if (on && !DotAccessibility.active()) {
                        askAccessibility(T.t("Attiva il servizio"),
                                T.t("Il blocco rigido usa il servizio \"Gesti di You Launcher\" in Accessibilità: guarda solo ")
                                        + T.t("quale app è in primo piano, mai il contenuto dello schermo.\n\n"));
                    }
                });
    }

    // =====================================================================
    // Guida: dove si trova ogni funzione
    // =====================================================================

    private void showGuide() {
        final Dialog[] dlg = new Dialog[1];
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(4), 0, px(4), px(12));
        final Runnable openSet = this::showSettings;
        final Runnable openLook = () -> {
            showSettings();
            openSettingsPage(SP_LOOK);
        };
        final Runnable openGest = () -> {
            showSettings();
            openSettingsPage(SP_ANIM);
        };
        final Runnable openHome = () -> {
            showSettings();
            openSettingsPage(SP_HOME);
        };
        final Runnable openApps = () -> {
            showSettings();
            openSettingsPage(SP_APPS);
        };
        Object[][] g = {
                {"Home"},
                {"Aggiungere un widget", "Tieni premuto uno spazio vuoto della home → Widget. Puoi cercarli per nome o per parola.",
                        (Runnable) () -> pickYouWidget(pager.getCurrent(), 0, 0)},
                {"Widget delle altre app", "Nello stesso pannello, scegli Delle app in alto.",
                        (Runnable) () -> pickSysWidget(pager.getCurrent(), 0, 0)},
                {"Pila di widget", "Trascina un widget sopra un altro della stessa misura, poi scorri in verticale per cambiarlo.", null},
                {"Cartelle", "Trascina un'app sopra un'altra. Tieni premuta la cartella per rinominarla o cambiarne l'aspetto.", null},
                {"Modificare un widget", "Tieni premuto il widget → Personalizza: stile, fondo, colore, carattere, forma e misura del contenuto.", null},
                {"Sfondi", "Sfondi generati, animati o le tue foto: i colori di tutto il launcher seguono lo sfondo.",
                        (Runnable) () -> startActivity(new Intent(this, WallpaperActivity.class))},
                {"Dock a barra o a carosello", "Impostazioni → Home e dock → Tipo di dock. Il carosello sta in un angolo e può mostrare da solo le app più usate.", openHome},
                {"Cassetto e ricerca"},
                {"Aprire il cassetto", "Scorri in su dalla home: il cassetto segue il dito.", (Runnable) () -> openDrawer(false)},
                {"Ricerca universale", "App, impostazioni del telefono, contatti, eventi, calcoli e conversioni (es. \"10 km in mi\").",
                        (Runnable) () -> openDrawer(true)},
                {"Stile del cassetto", "Alfabetico come sui Pixel, a pagine, Libreria o a sezioni: Impostazioni → App → Stile del cassetto.", openApps},
                {"Sezioni del cassetto", "Con lo stile a sezioni: tieni premuta l'icona di una sezione nella barra in basso per rinominarla, spostarla o eliminarla. Trascina un'app su un'icona per spostarla lì.", null},
                {"App nascoste", "Tieni premuta un'app → Nascondi dal cassetto. Puoi proteggerle con impronta o PIN.",
                        (Runnable) () -> withAuth(this::manageHidden)},
                {"Profilo di lavoro", "Se il telefono ha un profilo di lavoro compare la sezione Lavoro: tieni premuta la sua icona per mettere in pausa le app.", null},
                {"Pagina a sinistra"},
                {"IA, notizie, calendario, attività e note", "Scorri a destra dalla prima pagina. Tocca ⋮ in alto per scegliere e ordinare i blocchi.",
                        (Runnable) this::openPanel},
                {"Personalizzazione"},
                {"Temi salvati", "Salva l'aspetto completo e cambialo con un tocco, anche da solo tra giorno e notte.", (Runnable) this::themesSheet},
                {"Nome e icona di un'app", "Tieni premuta l'app → Nome e icona.", null},
                {"Colori, forme, caratteri e animazioni", "Impostazioni → Aspetto e icone, e Animazioni e gesti.", openLook},
                {"Gesti", "Impostazioni → Animazioni e gesti: scegli cosa fanno scorrimenti, doppio tocco, due dita e pizzico.", openGest},
                {"Indietro trascinando di lato", "Nelle impostazioni trascina di lato per tornare indietro.", null},
                {"Benessere digitale"},
                {"Tempo di utilizzo", "Quanto usi ogni app oggi, con il numero di aperture.", (Runnable) this::showUsage},
                {"Modalità focus", "Metti in pausa le app che distraggono per un po' di tempo.", (Runnable) this::focusMenu},
                {"Limiti giornalieri", "Un tempo massimo al giorno per le app che scegli.", (Runnable) this::limitsMenu},
                {"Pausa prima di aprire", "Tieni premuta un'app → Benessere digitale… → Pausa prima di aprire.", null},
                {"Aiuto"},
                {"Configurazione guidata", "Rivedi lingua, tema, icone e permessi.", (Runnable) () -> {
                    closeSettings();
                    prefs.edit().putBoolean("onboarded", false).apply();
                    showOnboarding(0);
                }},
                {"Segnala un problema", "Copia il registro degli errori e aprilo su GitHub.", (Runnable) this::reportProblem},
        };
        for (Object[] e : g) {
            if (e.length == 1) {
                list.addView(pickerHeader(T.t((String) e[0])));
                continue;
            }
            final Runnable act = (Runnable) e[2];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(12), px(10), px(10), px(10));
            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            TextView t = new TextView(this);
            t.setText(T.t((String) e[0]));
            t.setTypeface(Fonts.medium);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            t.setTextColor(th.onTile);
            tx.addView(t);
            TextView d = new TextView(this);
            d.setText(T.t((String) e[1]));
            d.setTypeface(th.bodyFace);
            d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            d.setTextColor(th.sub);
            d.setPadding(0, px(2), 0, 0);
            tx.addView(d);
            row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (act != null) {
                TextView go = new TextView(this);
                go.setText("›");
                go.setTextColor(th.accentText);
                go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
                go.setPadding(px(10), 0, px(4), 0);
                row.addView(go);
                row.setOnClickListener(v -> {
                    if (dlg[0] != null) dlg[0].dismiss();
                    if (act == openSet || act == openLook || act == openGest || act == openHome || act == openApps || !settingsOpen) {
                        act.run();
                        return;
                    }
                    // la funzione si apre sopra la home: prima si chiudono le impostazioni
                    closeSettings();
                    ui.postDelayed(() -> {
                        if (!destroyed) act.run();
                    }, Motion.EXIT + 80);
                });
                GradientDrawable on = new GradientDrawable();
                on.setColor(Theme.alpha(th.onTile, 0.08f));
                on.setCornerRadius(px(18));
                android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
                sl.addState(new int[]{android.R.attr.state_pressed}, on);
                row.setBackground(sl);
            }
            list.addView(row);
        }
        dlg[0] = Sheet.custom(this, th, T.t("Guida"), list);
    }

    // =====================================================================
    // Registro degli errori
    // =====================================================================

    private static final String ISSUES = "https://github.com/Rex11107/You_Launcher/issues";

    private void reportProblem() {
        String log = CrashLog.read(this);
        if (log.isEmpty()) {
            Sheet.confirm(this, th, T.t("Segnala un problema"),
                    T.t("Non ci sono errori registrati. Se qualcosa non funziona come dovrebbe, descrivilo in una "
                            + "segnalazione su GitHub: indica il telefono, la versione e cosa stavi facendo."),
                    T.t("Apri GitHub"), () -> safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse(ISSUES))));
            return;
        }
        String[] o = {T.t("Copia il registro"), T.t("Condividi il registro"), T.t("Apri le segnalazioni su GitHub"),
                T.t("Cancella il registro")};
        Sheet.list(this, th, T.t("Segnala un problema"), o, -1, w -> {
            switch (w) {
                case 0: {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("You Launcher", log));
                    toast(T.t("Registro copiato: incollalo nella segnalazione"));
                    break;
                }
                case 1: {
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "You Launcher " + versionName())
                            .putExtra(Intent.EXTRA_TEXT, log);
                    safeStart(Intent.createChooser(i, T.t("Condividi il registro")));
                    break;
                }
                case 2:
                    safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse(ISSUES)));
                    break;
                default:
                    CrashLog.clear(this);
                    toast(T.t("Registro cancellato"));
                    refillSettings();
            }
        });
    }

    // =====================================================================
    // Configurazione guidata
    // =====================================================================

    private void showOnboarding(int page) {
        if (onboarding != null) return;
        onboarding = new Onboarding(this, th, prefs, this, page);
        root.addView(onboarding, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        onboarding.setInsets(insTop, insBottom);
    }

    @Override
    public void onboardLanguage(String lang) {
        prefs.edit().putString("lang", lang).putInt("onboardPage", 1).commit();
        RestartActivity.restart(this);
    }

    @Override
    public void onboardDone(boolean lookChanged) {
        if (onboarding != null) {
            Onboarding o = onboarding;
            onboarding = null;
            o.animate().alpha(0f).setDuration(Motion.EXIT).setInterpolator(Motion.EASE_IN).withEndAction(() -> root.removeView(o)).start();
        }
        if ("free".equals(prefs.getString("drawerOrder", "alpha"))) {
            sections.sortAll(this);
            sections.save();
        }
        if (lookChanged) ui.postDelayed(this::recreate, 240);
        else refreshDrawer();
    }

    @Override
    public boolean notificationsOn() {
        return DotNotifications.active();
    }

    @Override
    public boolean usageOn() {
        return Usage.granted(this);
    }

    @Override
    public boolean locationOn() {
        return prefs.contains("mlat")
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void askLocation() {
        requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
    }

    @Override
    public boolean isDefaultLauncher() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            return r != null && r.activityInfo != null && getPackageName().equals(r.activityInfo.packageName);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void requestDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                android.app.role.RoleManager rm = getSystemService(android.app.role.RoleManager.class);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)
                        && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), REQ_ROLE);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        safeStart(new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    private void appInfo(AppEntry a) {
        try {
            launcherApps.startAppDetailsActivity(a.component, a.user, null, null);
        } catch (Exception e) {
            toast(T.t("Impossibile aprire le informazioni"));
        }
    }

    private Set<String> hidden() {
        return new HashSet<>(prefs.getStringSet("hidden", new HashSet<>()));
    }

    private List<String> dockKeys() {
        String s = prefs.getString("dock", "");
        List<String> out = new ArrayList<>();
        if (!TextUtils.isEmpty(s)) out.addAll(Arrays.asList(s.split("\\|")));
        return out;
    }

    private void saveDock(List<String> keys) {
        prefs.edit().putString("dock", TextUtils.join("|", keys)).apply();
    }

    private List<String> defaultDock() {
        List<Intent> intents = new ArrayList<>();
        intents.add(new Intent(Intent.ACTION_DIAL));
        intents.add(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING));
        intents.add(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER));
        intents.add(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
        List<String> keys = new ArrayList<>();
        PackageManager pm = getPackageManager();
        for (Intent i : intents) {
            try {
                ResolveInfo ri = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
                if (ri == null || ri.activityInfo == null) continue;
                for (AppEntry a : allApps) {
                    if (a.component.getPackageName().equals(ri.activityInfo.packageName)) {
                        if (!keys.contains(a.key)) keys.add(a.key);
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return keys;
    }

    /** App per riga del dock (0 = dock nascosto). */
    private int dockMax() {
        return Math.max(0, Math.min(7, prefs.getInt("dockMax", 5)));
    }

    private int dockRows() {
        return prefs.getInt("dockRows", 1) == 2 ? 2 : 1;
    }

    /** Dock a carosello nell'angolo in basso (dockStyle "right" o "left")? */
    private boolean arcMode() {
        return dockMax() > 0 && !"bar".equals(prefs.getString("dockStyle", "bar"));
    }

    /** Miniatura di un tipo di dock: uno schermo con le app disposte come saranno. */
    private Bitmap dockThumb(String style) {
        int s = px(44);
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        android.graphics.Path screen = new android.graphics.Path();
        screen.addRoundRect(0, 0, s, s, px(12), px(12), android.graphics.Path.Direction.CW);
        c.clipPath(screen);
        c.drawColor(Theme.alpha(th.onTile, 0.1f));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if ("bar".equals(style)) {
            p.setColor(th.accent);
            for (int i = 0; i < 4; i++) c.drawCircle(s * (0.2f + 0.2f * i), s * 0.8f, s * 0.07f, p);
        } else if (!"none".equals(style)) {
            boolean right = "right".equals(style);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s * 0.24f);
            p.setColor(Theme.alpha(th.accent, 0.3f));
            c.drawCircle(right ? s : 0, s, s * 0.62f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(th.accent);
            for (int i = 0; i < 3; i++) {
                double a = Math.toRadians(20 + 25 * i);
                c.drawCircle((float) (right ? s - Math.cos(a) * s * 0.62 : Math.cos(a) * s * 0.62), (float) (s - Math.sin(a) * s * 0.62), s * 0.075f, p);
            }
        }
        return b;
    }

    /** Barra, carosello a destra o a sinistra, nascosto: la home si adatta allo spazio che cambia in basso (righe comprese: vedi keepRows). */
    private void setDockStyle(String style) {
        boolean hide = "none".equals(style);
        SharedPreferences.Editor e = prefs.edit();
        if (hide) e.putInt("dockMax", 0);
        else {
            if (dockMax() == 0) e.putInt("dockMax", 5);
            e.putString("dockStyle", style);
        }
        e.apply();
        recreate();
    }

    /** Quante app entrano nel dock in tutto (per riga × righe; il carosello ne scorre fino a 20). */
    private int dockCap() {
        if (arcMode()) return 20;
        return dockMax() * dockRows();
    }

    /** Icona di un'app del dock (a barra o a carosello): tocco, pressione lunga, pallino e attenuazione. */
    private ImageView dockIcon(AppEntry a, int size) {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(iconFor(a.key, size));
        if (dimmed(a.key)) iv.setAlpha(0.35f);
        else if (badge(a.key) > 0) iv.setForeground(new BadgeDrawable(th.accent, th.bg, badge(a.key)));
        iv.setContentDescription(a.label);
        iv.setTag(R_KEY, a.key);
        if (!arcMode()) Press.on(iv, iv);
        iv.setOnClickListener(v -> launch(a, v));
        iv.setOnLongClickListener(v -> {
            if (locked() || arcFreq()) showAppMenu(a, Boolean.TRUE);
            else beginDrag(SRC_DOCK, null, a.key, v);
            return true;
        });
        return iv;
    }

    /** Il carosello mostra da solo le app più usate, invece di quelle scelte a mano. */
    private boolean arcFreq() {
        return arcMode() && "freq".equals(prefs.getString("arcContent", "mine")) && Usage.granted(this);
    }

    /** Le app più aperte negli ultimi 14 giorni (senza le nascoste); vuoto se i dati non ci sono ancora. */
    private List<String> mostUsed(int max) {
        List<AppEntry> l = new ArrayList<>();
        Set<String> hide = hidden();
        for (AppEntry a : allApps) if (Freq.score(a.key) > 0 && !hide.contains(a.key)) l.add(a);
        java.util.Collections.sort(l, (x, y) -> Integer.compare(Freq.score(y.key), Freq.score(x.key)));
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>(); // una sola icona per pacchetto: il conteggio è unico
        for (AppEntry a : l) if (out.size() < max && seen.add(Freq.pkg(a.key))) out.add(a.key);
        return out;
    }

    private void chooseArcContent() {
        String[] n = {T.t("Le app che scelgo io"), T.t("Le più usate, da sole")};
        boolean freq = "freq".equals(prefs.getString("arcContent", "mine"));
        Sheet.list(this, th, T.t("App nel carosello"), n, freq ? 1 : 0, w -> {
            if (w == 1 && !Usage.granted(this)) {
                askUsageAccess();
                return;
            }
            prefs.edit().putString("arcContent", w == 1 ? "freq" : "mine").apply();
            recreate();
        });
    }

    private void buildArc(List<String> keys) {
        if (arcFreq()) {
            refreshFreq();
            List<String> most = mostUsed(12);
            if (!most.isEmpty()) keys = most;
        }
        int size = Math.round(px(54) * AppTile.SCALE * Math.max(0.7f, Math.min(1.4f, prefs.getFloat("arcIcon", 1f))));
        int da = prefs.getInt("dockAlpha", 0), band = 0;
        if (prefs.getBoolean("dockBg", false)) {
            band = da > 0 ? Theme.alpha(0xFF000000 | th.tile, da / 100f)
                    : Theme.alpha(th.tile, th.glassUi ? 0.7f : th.wall ? 0.75f : 1f);
        }
        arc.setup(!"left".equals(prefs.getString("dockStyle", "right")), px(Math.max(120, Math.min(420, prefs.getInt("arcRadius", 215)))),
                size, band, prefs.getInt("arcSpeed", 2), T.t("Trascina qui un'app dal cassetto"));
        List<View> icons = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String k : keys) {
            AppEntry a = appsByKey.get(k);
            if (a == null) continue;
            // l'icona al centro è più grande: si prepara già a quella misura, così resta nitida
            ImageView iv = dockIcon(a, Math.round(size * 1.14f));
            if (dimmed(k)) iv.setTag(ArcDock.DIM, true);
            icons.add(iv);
            names.add(a.label);
        }
        arc.setApps(icons, names);
    }

    private void buildDock() {
        dock.removeAllViews();
        dock.setVisibility(dockMax() == 0 || arc != null ? View.GONE : View.VISIBLE);
        if (prefs.getBoolean("dockBg", false)) {
            GradientDrawable db = new GradientDrawable();
            int da = prefs.getInt("dockAlpha", 0), dr = px(prefs.getInt("dockRadius", 36));
            db.setColor(da > 0 ? Theme.alpha(0xFF000000 | th.tile, da / 100f)
                    : Theme.alpha(th.tile, th.glassUi ? 0.7f : th.wall ? 0.75f : 1f));
            db.setCornerRadius(dr);
            dock.setBackground(db);
            if (prefs.getBoolean("tiltLight", true)) {
                dock.setForeground(new TiltLight.Glow(dr, th.light ? 70 : 45));
                TiltLight.get().attach(dock);
            } else dock.setForeground(null);
        } else {
            dock.setBackground(null);
            dock.setForeground(null);
        }
        dock.rows = dockRows();
        dock.perRow = Math.max(1, dockMax());
        List<String> keys = dockKeys();
        if (keys.size() > dockCap()) keys = new ArrayList<>(keys.subList(0, dockCap()));
        if (keys.isEmpty() && !prefs.getBoolean("dockInit", false) && !allApps.isEmpty()) {
            keys = defaultDock();
            saveDock(keys);
            prefs.edit().putBoolean("dockInit", true).apply();
        }
        if (arc != null) {
            buildArc(keys);
            return;
        }
        // su schermi stretti (o con "dimensione display" grande) le icone si rimpiccioliscono per starci tutte
        int avail = getResources().getDisplayMetrics().widthPixels - px(16 * 2 + 16);
        int perRow = Math.min(keys.size(), dockMax());
        // la seconda riga occupa spazio solo quando serve davvero
        ViewGroup.LayoutParams dlp = dock.getLayoutParams();
        int wantH = px(keys.size() > dockMax() && dockRows() == 2 ? 140 : 76);
        if (dlp != null && dlp.height != wantH) {
            dlp.height = wantH;
            dock.setLayoutParams(dlp);
        }
        int size = Math.max(px(36), Math.min(px(54 * AppTile.SCALE), avail / Math.max(1, perRow) - px(18)));
        for (String k : keys) {
            AppEntry a = appsByKey.get(k);
            if (a == null) continue;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.leftMargin = px(9);
            lp.rightMargin = px(9);
            dock.addView(dockIcon(a, size), lp);
        }
        if (dock.getChildCount() == 0) {
            TextView t = new TextView(this);
            t.setText(T.t("Trascina qui un'app dal cassetto"));
            t.setTextColor(th.sub);
            t.setTypeface(th.bodyFace);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            t.setGravity(Gravity.CENTER);
            dock.addView(t);
        }
    }

    private Dialog showAppMenu(AppEntry a, Boolean fromDock) {
        final List<String> dk = dockKeys();
        final boolean inDock = dk.contains(a.key);
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (fromDock == null) {
            // in cima: è l'azione più usata per riordinare, anche dai risultati della ricerca
            Sections.Section cur = sections.sectionOf(a.key);
            labels.add(T.t("Cambia sezione") + (cur != null ? " · " + cur.name : ""));
            acts.add(() -> moveAppToSection(a));
            labels.add(T.t("Aggiungi alla home"));
            acts.add(() -> {
                closeDrawer();
                addAppToHome(a, pager.getCurrent(), 0, 0);
            });
        }
        labels.add(inDock ? T.t("Rimuovi dal dock") : T.t("Aggiungi al dock"));
        acts.add(() -> {
            if (inDock) dk.remove(a.key);
            else if (dk.size() >= dockCap()) {
                toast(T.t("Il dock contiene al massimo ") + dockCap() + T.n(dockCap(), " app", " app"));
                return;
            } else dk.add(a.key);
            prefs.edit().putBoolean("dockInit", true).apply();
            saveDock(dk);
            buildDock();
        });
        appLookItems(a, labels, acts);
        if (fromDock == null) {
            labels.add(T.t("Perché è in questa sezione?"));
            acts.add(() -> explainSection(a));
            labels.add(T.t("Aggiungi a una cartella"));
            acts.add(() -> addToFolder(a));
            labels.add(T.t("Nascondi dal cassetto"));
            acts.add(() -> {
                Set<String> h = hidden();
                h.add(a.key);
                prefs.edit().putStringSet("hidden", h).apply();
                refreshDrawer();
            });
        }
        appMoreItems(a, labels, acts);
        labels.add(T.t("Disinstalla"));
        acts.add(() -> safeStart(new Intent(Intent.ACTION_DELETE,
                Uri.fromParts("package", a.component.getPackageName(), null))));
        return showMenuWithShortcuts(a.label, a, labels, acts);
    }


    /** Voci di aspetto di un'app, uguali nel menu della home e in quello del cassetto. */
    private void appLookItems(AppEntry a, List<String> labels, List<Runnable> acts) {
        labels.add(T.t("Nome e icona…"));
        acts.add(() -> {
            String[] n = {T.t("Rinomina"), T.t("Cambia icona"), T.t("Stile icona"), T.t("Forma dell'icona")};
            Bitmap[] pics = new Bitmap[n.length];
            for (int i = 0; i < n.length; i++) pics[i] = menuIcon(n[i]);
            Sheet.list(this, th, a.label, n, pics, -1, w -> {
                switch (w) {
                    case 0: renameApp(a); break;
                    case 1: changeIcon(a); break;
                    case 2: chooseIconMode(a); break;
                    default: chooseAppShape(a); break;
                }
            }, null);
        });
    }

    /** Simbolo di una voce dei menu di app e widget, riconosciuta dal suo testo. */
    private Bitmap menuIcon(String label) {
        Object[][] m = {
                {"Cambia sezione", SectionIcons.GRID}, {"Aggiungi alla home", SectionIcons.HOME}, {"Aggiungi al dock", SectionIcons.DOCK},
                {"Rimuovi dal dock", SectionIcons.DOCK}, {"Nome e icona…", SectionIcons.PALETTE}, {"Rinomina", SectionIcons.FONT},
                {"Cambia icona", Draw.PHOTO}, {"Stile icona", SectionIcons.PALETTE}, {"Forma dell'icona", SectionIcons.SHAPES},
                {"Perché è in questa sezione?", SectionIcons.INFO}, {"Aggiungi a una cartella", SectionIcons.PLUS},
                {"Nascondi dal cassetto", SectionIcons.EYE_OFF}, {"Azione scorrendo in su…", SectionIcons.SWIPE_UP},
                {"Mostra il widget", SectionIcons.WIDGETS}, {"Ridimensiona", SectionIcons.RESIZE}, {"Configura", SectionIcons.SLIDERS}, {"Personalizza", SectionIcons.PALETTE},
                {"Colore", SectionIcons.PALETTE}, {"Widget nella pila…", SectionIcons.WIDGETS}, {"Pila intelligente", SectionIcons.STAR},
                {"Aggiungi un widget alla pila", SectionIcons.PLUS}, {"Crea una pila con un altro widget", SectionIcons.WIDGETS},
                {"Sblocca la home", SectionIcons.LOCK}, {"Sposta alla pagina successiva", SectionIcons.PAGES},
                {"Sposta alla pagina precedente", SectionIcons.PAGES}, {"Rimuovi", SectionIcons.CLOSE}, {"Cancella le notifiche (", SectionIcons.CLOSE},
                {"●", SectionIcons.BADGE}, {"↩", SectionIcons.CHAT}};
        String[] pat = SectionIcons.SLIDERS;
        for (Object[] e : m) {
            if (label.startsWith(T.t((String) e[0]))) {
                pat = (String[]) e[1];
                break;
            }
        }
        int col = label.equals(T.t("Rimuovi")) ? (th.light ? 0xFFC0161D : 0xFFFF6B6B) : th.onTile;
        return SectionIcons.bitmap(pat, px(26), col, col, 0);
    }

    /** Altre voci di un'app (widget, gesto, benessere, blocco, info), uguali nella home e nel cassetto. */
    private void appMoreItems(AppEntry a, List<String> labels, List<Runnable> acts) {
        if (swipeAction(a.key).startsWith("widget:")) {
            labels.add(T.t("Mostra il widget"));
            acts.add(() -> runAction(swipeAction(a.key)));
        }
        labels.add(T.t("Azione scorrendo in su…"));
        acts.add(() -> chooseSwipeAction(a));
        labels.add(T.t("Benessere digitale…"));
        acts.add(() -> appWellbeing(a));
        labels.add(appLocked(a.key) ? T.t("Togli il blocco") : T.t("Blocca con impronta o PIN"));
        acts.add(() -> toggleAppLock(a));
        labels.add(T.t("Info app"));
        acts.add(() -> appInfo(a));
    }

    /** Sceglie un widget da aggiungere alla pila (o da unire al widget per crearne una). */
    private void pickForStack(Item it) {
        widgetPicker(T.t("Aggiungi alla pila"), new int[]{it.w, it.h}, (type, sz) -> {
            Item n = new Item(type, it.col, it.row, sz[0], sz[1], 0, it.page);
            mergeIntoStack(it, n);
            configureNew(n);
        });
    }

    // =====================================================================
    // Trascinamento: dal cassetto, dalla home e dal dock verso home, dock, cartelle e barra in alto
    // =====================================================================

    private static final int SRC_HOME = 0, SRC_DOCK = 1, SRC_DRAWER = 2, SRC_DFOLDER = 3;
    private Sections.Entry dragEntry; // contenitore del cassetto trascinato
    private static final int T_NONE = 0, T_BAR = 1, T_DOCK = 2, T_CELL = 3, T_MERGE = 4, T_BAD = 5, T_STACK = 10;
    // destinazioni dentro il cassetto a sezioni
    private static final int T_DTAB = 6, T_DMERGE = 7, T_DPOS = 8, T_DSEC = 9;
    private boolean drawerDrag; // trascinamento che resta nel cassetto
    private int tSec = -1;
    private Sections.Entry tEntry;
    private boolean tAfter;
    private Runnable hoverRun;
    private int hoverCode = Integer.MIN_VALUE;

    private int dragSrc = -1;
    private Item dragItem;
    private String dragKey;
    private View dragSourceView;
    private ImageView dragShadow;
    private int shadowW, shadowH, dragW = 1, dragH = 1;
    private float touchOffX, touchOffY, lastRawX, lastRawY, dragStartX, dragStartY;
    private boolean dragMoved;
    private Dialog dragMenu; // menù aperto subito alla pressione prolungata nel cassetto
    private LinearLayout dropBar;
    private TextView dropLeft, dropRight;
    private int tKind = T_NONE, tCol, tRow, tZone, tDockIndex;
    private Item tTarget;
    private int edgeDir;
    private final Runnable edgeRun = this::edgeTick;

    private TextView dropPill() {
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(th.labelFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        return t;
    }

    private void styleDropPill(TextView t, boolean hot) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(24));
        g.setColor(hot ? th.accent : th.sheetBg);
        if (!hot && th.light) g.setStroke(Math.max(1, px(1)), 0x22000000);
        t.setBackground(g);
        t.setTextColor(hot ? th.onAccent : th.onTile);
    }

    private void buildDropBar() {
        dropBar = new LinearLayout(this);
        dropBar.setOrientation(LinearLayout.HORIZONTAL);
        dropBar.setGravity(Gravity.CENTER);
        dropBar.setVisibility(View.GONE);
        dropLeft = dropPill();
        dropRight = dropPill();
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, px(48), 1f);
        l.leftMargin = px(16);
        l.rightMargin = px(6);
        LinearLayout.LayoutParams r = new LinearLayout.LayoutParams(0, px(48), 1f);
        r.leftMargin = px(6);
        r.rightMargin = px(16);
        dropBar.addView(dropLeft, l);
        dropBar.addView(dropRight, r);
        dropBar.setPadding(0, px(40), 0, px(8));
        root.addView(dropBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
    }


    private int iconCellPx() {
        float c = grids.isEmpty() ? 0 : grids.get(0).getCell();
        return c > 0 ? Math.round(c * 0.86f) : px(62);
    }

    private void startHomeDrag(Item it, View v) {
        if (locked()) {
            // home bloccata: niente trascinamenti, solo il menu (senza spostare o togliere)
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            onItemMenu(it);
            return;
        }
        beginDrag(SRC_HOME, it, it.isApp() ? it.data : null, v);
    }

    private boolean locked() {
        return prefs.getBoolean("locked", false);
    }

    private void setLocked(boolean on) {
        prefs.edit().putBoolean("locked", on).apply();
        toast(on ? T.t("Home bloccata: niente spostamenti accidentali") : T.t("Home sbloccata"));
        refillSettings();
    }

    private void beginDrag(int src, Item it, String key, View v) {
        if (dragSrc >= 0 || v == null || resizer != null || !fingerDown) return;
        dragSrc = src;
        dragItem = it;
        dragKey = key;
        dragSourceView = v;
        dragMoved = false;
        dragStartX = lastRawX;
        dragStartY = lastRawY;
        dragW = it != null ? it.w : 1;
        dragH = it != null ? it.h : 1;
        tKind = T_NONE;

        Bitmap snap;
        if ((src == SRC_HOME || src == SRC_DFOLDER) && v.getWidth() > 0) {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            snap = Bitmap.createBitmap(v.getWidth(), Math.max(1, v.getHeight()), Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(snap));
            shadowW = v.getWidth();
            shadowH = v.getHeight();
            touchOffX = lastRawX - loc[0];
            touchOffY = lastRawY - loc[1];
        } else {
            int s = iconCellPx();
            snap = key == null ? null : iconFor(key, s);
            shadowW = shadowH = s;
            touchOffX = s / 2f;
            touchOffY = s / 2f;
        }
        dragShadow = new ImageView(this);
        if (snap != null) dragShadow.setImageBitmap(snap);
        dragShadow.setElevation(px(10));
        dragShadow.setVisibility(src == SRC_DRAWER || src == SRC_DFOLDER ? View.INVISIBLE : View.VISIBLE);
        root.addView(dragShadow, new FrameLayout.LayoutParams(shadowW, shadowH));
        positionShadow();
        dragShadow.animate().scaleX(1.06f).scaleY(1.06f).setDuration(Motion.QUICK).setInterpolator(Motion.STANDARD).start();
        if (src != SRC_DRAWER && src != SRC_DFOLDER) v.setAlpha(0.25f);

        TileGrid.anyDragging = true;
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        // il tocco in corso non deve più arrivare alle altre viste (cassetto, pagine, widget)
        long now = android.os.SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        super.dispatchTouchEvent(cancel);
        if (gestures != null) gestures.onTouchEvent(cancel);
        cancel.recycle();
        // nel cassetto il menù compare subito; se il dito si sposta si chiude e parte il trascinamento
        if (src == SRC_DFOLDER && dragEntry != null) {
            dragMenu = folderMenu(dragEntry, dragSourceView);
        }
        if (src == SRC_DRAWER && key != null) {
            AppEntry a = appsByKey.get(key);
            if (a != null) dragMenu = showAppMenu(a, null);
        }
    }

    private void positionShadow() {
        if (dragShadow == null) return;
        int[] rl = new int[2];
        root.getLocationOnScreen(rl);
        dragShadow.setTranslationX(lastRawX - touchOffX - rl[0]);
        dragShadow.setTranslationY(lastRawY - touchOffY - rl[1]);
    }

    private void onDragEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (!dragMoved && Math.hypot(lastRawX - dragStartX, lastRawY - dragStartY) > px(10)) {
                    dragMoved = true;
                    if (dragMenu != null) {
                        dragMenu.dismiss();
                        dragMenu = null;
                    }
                    // dal cassetto a sezioni il trascinamento resta nel cassetto (sezioni, contenitori, ordine);
                    // per portare l'app sulla home si passa sopra "Sulla home" in alto
                    drawerDrag = (dragSrc == SRC_DRAWER || dragSrc == SRC_DFOLDER) && drawerOpen && !searchMode;
                    if (dragSrc == SRC_DRAWER && !drawerDrag) hideDrawerNow();
                    if (drawerDrag && dragSourceView != null) dragSourceView.setAlpha(0.3f);
                    if (dragSourceView != null && dragSrc != SRC_DRAWER && dragSrc != SRC_DFOLDER)
                        dragSourceView.setVisibility(View.INVISIBLE);
                    dragShadow.setVisibility(View.VISIBLE);
                    showDropBar();
                    if (!drawerDrag) {
                        // la home si rimpicciolisce verso il basso per fare spazio alla barra in alto
                        pager.setPivotX(pager.getWidth() / 2f);
                        pager.setPivotY(pager.getHeight());
                        pager.animate().scaleX(0.88f).scaleY(0.88f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).start();
                    }
                }
                if (dragMoved) {
                    positionShadow();
                    updateTarget();
                }
                break;
            case MotionEvent.ACTION_UP:
                finishDrag(true);
                break;
            case MotionEvent.ACTION_CANCEL:
                finishDrag(false);
                break;
        }
    }

    private void showDropBar() {
        boolean app = dragKey != null && !dragKey.startsWith("sc:") && appsByKey.containsKey(dragKey);
        dropLeft.setText(drawerDrag ? T.t("Sulla home") : dragSrc == SRC_DRAWER ? T.t("Info app")
                : dragSrc == SRC_DOCK ? T.t("Togli dal dock") : T.t("Rimuovi"));
        dropRight.setText(T.t("Disinstalla"));
        dropRight.setVisibility(app ? View.VISIBLE : View.GONE);
        if (dragSrc == SRC_DRAWER && !app) dropLeft.setVisibility(View.GONE);
        else dropLeft.setVisibility(View.VISIBLE);
        styleDropPill(dropLeft, false);
        styleDropPill(dropRight, false);
        dropBar.animate().cancel();
        dropBar.setAlpha(0f);
        dropBar.setVisibility(View.VISIBLE);
        dropBar.animate().alpha(1f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).start();
    }

    private void clearTargets() {
        for (TileGrid g : grids) g.clearPreview();
        if (arc != null) arc.setHot(0);
        dock.setBackground(null);
        if (dropBar.getVisibility() == View.VISIBLE) {
            styleDropPill(dropLeft, false);
            styleDropPill(dropRight, false);
        }
    }

    private boolean dockAccepts() {
        return dockMax() > 0 && !arcFreq() && dragKey != null && !dragKey.startsWith("sc:") && (dragItem == null || dragItem.isApp());
    }

    private Item itemAt(int page, int c, int r) {
        for (Item o : items) {
            if (o.page != page) continue;
            if (c >= o.col && c < o.col + o.w && r >= o.row && r < o.row + o.h) return o;
        }
        return null;
    }

    private void updateTarget() {
        if (drawerDrag) {
            updateDrawerTarget();
            return;
        }
        clearTargets();
        tKind = T_NONE;
        tTarget = null;

        // 1) barra in alto (Rimuovi / Disinstalla / Info app)
        int[] bl = new int[2];
        dropBar.getLocationOnScreen(bl);
        if (lastRawY < bl[1] + dropBar.getHeight()) {
            boolean right = dropRight.getVisibility() == View.VISIBLE
                    && (dropLeft.getVisibility() != View.VISIBLE || lastRawX > root.getWidth() / 2f);
            tKind = T_BAR;
            tZone = right ? 2 : 1;
            styleDropPill(right ? dropRight : dropLeft, true);
            setEdge(0);
            return;
        }

        // 2) dock
        if (arc != null && dockAccepts() && arc.hit(lastRawX, lastRawY, px(6))) {
            tKind = T_DOCK;
            tDockIndex = arc.dropIndex(lastRawX, lastRawY, dragSrc == SRC_DOCK ? dragSourceView : null);
            List<String> ak = dockKeys();
            boolean full = ak.size() >= dockCap() && !ak.contains(dragKey);
            arc.setHot(Theme.alpha(full ? th.sub : th.accent, 0.4f));
            setEdge(0);
            return;
        }
        int[] dl = new int[2];
        dock.getLocationOnScreen(dl);
        if (arc == null && lastRawY >= dl[1] - px(6) && dockAccepts()) {
            tKind = T_DOCK;
            tDockIndex = dock.dropIndex(lastRawX, lastRawY, dragSourceView);
            List<String> dk = dockKeys();
            boolean full = dk.size() >= dockCap() && !dk.contains(dragKey);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(38));
            g.setColor(Theme.alpha(full ? th.sub : th.accent, 0.18f));
            g.setStroke(px(2), full ? th.sub : th.accent);
            dock.setBackground(g);
            setEdge(0);
            return;
        }

        // 3) griglia della pagina corrente
        int page = pager.getCurrent();
        if (page >= grids.size()) return;
        TileGrid g = grids.get(page);
        int[] gl = new int[2];
        g.getLocationOnScreen(gl);
        // coordinate locali della griglia (che durante il trascinamento è rimpicciolita)
        float sc = pager.getScaleX() > 0 ? pager.getScaleX() : 1f;
        float sx = (lastRawX - touchOffX - gl[0]) / sc, sy = (lastRawY - touchOffY - gl[1]) / sc;
        float cx = (lastRawX - touchOffX + shadowW / 2f - gl[0]) / sc;
        float cy = (lastRawY - touchOffY + shadowH / 2f - gl[1]) / sc;
        int rows = g.getRows();

        if (dragSrc == SRC_HOME && dragItem != null && (stackable(dragItem) || dragItem.isStack())) {
            // widget sopra un altro widget della stessa misura: pila
            int[] cu = g.cellUnder(cx, cy);
            Item o = itemAt(page, cu[0], cu[1]);
            if (o != null && o != dragItem && (stackable(o) || o.isStack()) && o.w == dragW && o.h == dragH) {
                tKind = T_STACK;
                tTarget = o;
                g.setPreview(TileGrid.PREVIEW_MERGE, o.col, o.row, o.w, o.h);
                setEdge(edgeDirAt());
                return;
            }
        }
        if (dragKey != null && !dragKey.startsWith("sc:") && (dragItem == null || dragItem.isApp())) {
            int[] cu = g.cellUnder(cx, cy);
            Item o = itemAt(page, cu[0], cu[1]);
            if (o != null && o != dragItem && (o.isApp() || "folder".equals(o.type))) {
                tKind = T_MERGE;
                tTarget = o;
                g.setPreview(TileGrid.PREVIEW_MERGE, o.col, o.row, o.w, o.h);
                setEdge(edgeDirAt());
                return;
            }
        }
        int col, row;
        if (dragW == 1 && dragH == 1) {
            int[] cu = g.cellUnder(cx, cy);
            col = cu[0];
            row = cu[1];
        } else {
            int[] nc = g.nearestCell(sx, sy);
            col = nc[0];
            row = nc[1];
        }
        col = Math.max(0, Math.min(TileGrid.COLS - dragW, col));
        row = Math.max(0, Math.min(rows - dragH, row));
        boolean ok = row >= 0 && canPlace(dragItem, page, col, row, dragW, dragH);
        tKind = ok ? T_CELL : T_BAD;
        tCol = col;
        tRow = row;
        g.setPreview(ok ? TileGrid.PREVIEW_OK : TileGrid.PREVIEW_BAD, col, row, dragW, dragH);
        setEdge(edgeDirAt());
    }

    private void hover(int code, Runnable r, long delay) {
        if (code == hoverCode) return;
        clearHover();
        hoverCode = code;
        if (r != null) {
            hoverRun = r;
            ui.postDelayed(r, delay);
        }
    }

    private void clearHover() {
        if (hoverRun != null) ui.removeCallbacks(hoverRun);
        hoverRun = null;
        hoverCode = Integer.MIN_VALUE;
    }

    /** Destinazioni mentre si trascina un'app dentro il cassetto a sezioni. */
    private void updateDrawerTarget() {
        clearTargets();
        tKind = T_NONE;
        tEntry = null;
        tSec = -1;
        // 1) barra in alto: "Sulla home" (passandoci sopra si va alla home) o "Disinstalla"
        int[] bl = new int[2];
        dropBar.getLocationOnScreen(bl);
        if (lastRawY < bl[1] + dropBar.getHeight()) {
            boolean right = dropRight.getVisibility() == View.VISIBLE && lastRawX > root.getWidth() / 2f;
            tKind = T_BAR;
            tZone = right ? 2 : 1;
            styleDropPill(right ? dropRight : dropLeft, true);
            secView.clearHighlight();
            setEdge(0);
            hover(right ? -2 : -1, right || dragSrc != SRC_DRAWER ? null : this::switchDragToHome, 450);
            return;
        }
        // 2) barra delle sezioni: lasciando l'app su un'icona la si sposta in quella sezione
        int tab = secView.tabAt(lastRawX, lastRawY);
        if (tab != -2) {
            secView.mark(null, 0);
            setEdge(0);
            if (tab >= 0) {
                secView.highlightTab(tab);
                if (tab < sections.list.size()) {
                    tKind = T_DTAB;
                    tSec = tab;
                }
                final int page = tab;
                hover(1000 + tab, () -> secView.snapTo(page), 700);
            } else {
                secView.highlightTab(-1);
                clearHover();
            }
            return;
        }
        secView.highlightTab(-1);
        clearHover();
        setEdge(edgeDirAt());
        // 3) la pagina della sezione: sopra un'app = contenitore; di lato = posizione (ordine libero)
        int sec = secView.currentSection();
        if (sec < 0) {
            secView.mark(null, 0);
            return;
        }
        tSec = sec;
        AppSections.Hit h = secView.hit(lastRawX, lastRawY);
        boolean folder = dragSrc == SRC_DFOLDER;
        boolean self = h != null && h.entry != null
                && (folder ? h.entry == dragEntry : dragKey != null && dragKey.equals(h.entry.app));
        if (h != null && h.entry != null && !self) {
            if (h.center && !folder) {
                tKind = T_DMERGE;
                tEntry = h.entry;
                secView.mark(h.cell, 1);
                return;
            }
            // di lato: posizione (in ordine alfabetico si passa all'ordine libero)
            tKind = T_DPOS;
            tEntry = h.entry;
            tAfter = h.after;
            secView.mark(h.cell, h.after ? 3 : 2);
            return;
        }
        secView.mark(null, 0);
        tKind = T_DSEC;
    }

    /** Dal cassetto alla home senza lasciare l'app. */
    private void switchDragToHome() {
        if (!drawerDrag || dragSrc < 0) return;
        drawerDrag = false;
        clearHover();
        secView.clearHighlight();
        hideDrawerNow();
        showDropBar();
        pager.setPivotX(pager.getWidth() / 2f);
        pager.setPivotY(pager.getHeight());
        pager.animate().scaleX(0.88f).scaleY(0.88f).setDuration(Motion.FADE).setInterpolator(Motion.STANDARD).start();
        root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        updateTarget();
    }

    private int edgeDirAt() {
        int edge = px(28);
        return lastRawX < edge ? -1 : lastRawX > root.getWidth() - edge ? 1 : 0;
    }

    private void setEdge(int dir) {
        if (dir == edgeDir) return;
        ui.removeCallbacks(edgeRun);
        edgeDir = dir;
        if (dir != 0) ui.postDelayed(edgeRun, 600);
    }

    /** Dito fermo al bordo: si passa alla pagina accanto (e se serve se ne crea una nuova). */
    private void edgeTick() {
        if (dragSrc < 0 || edgeDir == 0) return;
        if (drawerDrag) {
            int t = secView.current() + edgeDir;
            if (t >= 0 && t < secView.realPages()) {
                secView.mark(null, 0);
                tKind = T_NONE;
                secView.snapTo(t);
                root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                ui.postDelayed(retarget, 450);
            }
            ui.postDelayed(edgeRun, 900);
            return;
        }
        int target = pager.getCurrent() + edgeDir;
        if (target < 0) return;
        if (target >= pages) {
            boolean lastHasItems = false;
            for (Item o : items) if (o.page == pages - 1 && o != dragItem) lastHasItems = true;
            if (!lastHasItems) return;
            addEmptyPage();
        }
        for (TileGrid g : grids) g.clearPreview();
        tKind = T_NONE;
        pager.snapTo(target);
        root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        ui.postDelayed(retarget, 450);
        ui.postDelayed(edgeRun, 900);
    }

    /** Dopo il cambio di pagina automatico la destinazione va ricalcolata sulla pagina nuova. */
    private final Runnable retarget = () -> {
        if (dragSrc >= 0 && dragMoved) updateTarget();
    };

    private void addEmptyPage() {
        pages++;
        TileGrid g = new TileGrid(this, pages - 1, this);
        g.setColors(th.accent, Theme.alpha(th.onTile, 0.45f));
        grids.add(g);
        pager.addView(g);
        indicator.invalidate();
    }

    private void finishDrag(boolean commit) {
        ui.removeCallbacks(edgeRun);
        ui.removeCallbacks(retarget);
        edgeDir = 0;
        TileGrid.anyDragging = false;
        clearTargets();
        if (dropBar.getVisibility() == View.VISIBLE) {
            dropBar.animate().cancel();
            dropBar.animate().alpha(0f).setDuration(Motion.QUICK).setInterpolator(Motion.STANDARD).withEndAction(() -> {
                if (dragSrc < 0) dropBar.setVisibility(View.GONE);
            }).start();
        }
        pager.animate().scaleX(1f).scaleY(1f).setDuration(Motion.ENTER).setInterpolator(Motion.EASE_OUT).start();
        if (dragShadow != null) root.removeView(dragShadow);
        dragShadow = null;
        if (dragSourceView != null) {
            dragSourceView.setVisibility(View.VISIBLE);
            dragSourceView.setAlpha(1f);
        }
        int src = dragSrc;
        Item it = dragItem;
        String key = dragKey;
        boolean moved = dragMoved;
        int kind = tKind;
        boolean menuShown = dragMenu != null;
        dragMenu = null;
        boolean wasDrawer = drawerDrag;
        drawerDrag = false;
        Sections.Entry dEntry = dragEntry;
        dragEntry = null;
        clearHover();
        if (secView != null) secView.clearHighlight();
        dragSrc = -1;
        dragItem = null;
        dragKey = null;
        dragSourceView = null;
        if (!commit) return;
        if (!moved) {
            if (!menuShown) showMenuFor(src, it, key);
            return;
        }
        if (wasDrawer && src == SRC_DFOLDER) dropFolderInDrawer(dEntry, kind);
        else if (wasDrawer) dropInDrawer(key, kind);
        else performDrop(src, it, key, kind);
    }

    private void dropFolderInDrawer(Sections.Entry e, int kind) {
        if (e == null) return;
        Sections.Section from = sections.sectionOfEntry(e);
        if (from == null) return;
        switch (kind) {
            case T_BAR:
                if (tZone == 1) copyFolderToHome(e);
                return;
            case T_DTAB:
            case T_DSEC: {
                if (tSec < 0 || tSec >= sections.list.size()) return;
                Sections.Section to = sections.list.get(tSec);
                if (to == from) return;
                sections.moveEntry(e, from, to);
                if (kind == T_DTAB) toast("\"" + e.name + "\" → " + to.name);
                break;
            }
            case T_DPOS:
                if (tEntry == null || tSec < 0 || tSec >= sections.list.size()) return;
                ensureFreeOrder();
                sections.moveEntryNear(e, sections.list.get(tSec), tEntry, tAfter);
                break;
            default:
                return;
        }
        saveSections(secView.current());
    }

    private void dropInDrawer(String key, int kind) {
        AppEntry a = key == null ? null : appsByKey.get(key);
        if (key == null) return;
        switch (kind) {
            case T_BAR:
                if (tZone == 2 && a != null) uninstall(a);
                else if (tZone == 1 && a != null) {
                    closeDrawer();
                    addAppToHome(a, pager.getCurrent(), 0, 0);
                    toast(a.label + T.t(" aggiunta alla home"));
                }
                return;
            case T_DTAB: {
                if (tSec < 0 || tSec >= sections.list.size()) return;
                Sections.Section s = sections.list.get(tSec);
                if (sections.sectionOf(key) == s) return;
                sections.moveTo(key, s, null, false);
                toast((a != null ? a.label : "App") + " → " + s.name);
                break;
            }
            case T_DMERGE:
                if (tEntry == null || !sections.merge(key, tEntry)) return;
                break;
            case T_DPOS:
                if (tEntry == null || tSec < 0) return;
                ensureFreeOrder();
                sections.moveTo(key, sections.list.get(tSec), tEntry, tAfter);
                break;
            case T_DSEC: {
                if (tSec < 0 || tSec >= sections.list.size()) return;
                Sections.Section s = sections.list.get(tSec);
                if (sections.sectionOf(key) == s) return;
                sections.moveTo(key, s, null, false);
                break;
            }
            default:
                return;
        }
        saveSections(secView.current());
    }

    private void showMenuFor(int src, Item it, String key) {
        if (src == SRC_HOME && it != null) {
            onItemMenu(it);
            return;
        }
        AppEntry a = key == null ? null : appsByKey.get(key);
        if (a != null) showAppMenu(a, src == SRC_DOCK ? Boolean.TRUE : null);
    }

    private void performDrop(int src, Item it, String key, int kind) {
        AppEntry a = key == null ? null : appsByKey.get(key);
        int page = pager.getCurrent();
        switch (kind) {
            case T_BAR:
                if (tZone == 2 && a != null) {
                    uninstall(a);
                } else if (tZone == 1) {
                    if (src == SRC_HOME && it != null) removeItem(it);
                    else if (src == SRC_DOCK) {
                        final List<String> was = dockKeys();
                        removeFromDock(key);
                        snack(T.t("Tolta dal dock"), T.undo(), () -> {
                            saveDock(was);
                            buildDock();
                        });
                    } else if (a != null) appInfo(a);
                }
                return;
            case T_DOCK: {
                List<String> dk = dockKeys();
                int idx = tDockIndex;
                int old = dk.indexOf(key);
                if (old < 0 && dk.size() >= dockCap()) {
                    toast(T.t("Il dock contiene al massimo ") + dockCap() + T.n(dockCap(), " app", " app"));
                    return;
                }
                if (old >= 0) {
                    dk.remove(old);
                    // trascinata dal dock stesso: l'indice è già calcolato senza di lei
                    if (old < idx && src != SRC_DOCK) idx--;
                }
                dk.add(Math.max(0, Math.min(dk.size(), idx)), key);
                prefs.edit().putBoolean("dockInit", true).apply();
                saveDock(dk);
                if (src == SRC_HOME && it != null) {
                    items.remove(it);
                    saveLayout();
                    buildPages();
                }
                buildDock();
                return;
            }
            case T_STACK: {
                Item target = tTarget;
                if (target == null || it == null || src != SRC_HOME || !items.contains(target)) return;
                items.remove(it);
                mergeIntoStack(target, it);
                return;
            }
            case T_MERGE: {
                Item target = tTarget;
                if (target == null) return;
                if ("folder".equals(target.type)) {
                    List<String> apps = FolderTile.apps(target);
                    if (!apps.contains(key)) apps.add(key);
                    FolderTile.set(target, FolderTile.name(target), apps);
                } else {
                    int fs = target.w >= 2 && target.h >= 2 ? 2 : 1;
                    Item f = new Item("folder", target.col, target.row, fs, fs, 0, target.page);
                    List<String> apps = new ArrayList<>();
                    apps.add(target.data);
                    if (!apps.contains(key)) apps.add(key);
                    FolderTile.set(f, folderNameFor(apps), apps);
                    items.remove(target);
                    items.add(f);
                    toast(T.t("Cartella creata"));
                }
                if (src == SRC_HOME && it != null) items.remove(it);
                if (src == SRC_DOCK) removeFromDock(key);
                saveLayout();
                buildPages();
                return;
            }
            case T_CELL:
                // posizione non più valida (es. dopo il cambio di pagina): l'elemento resta dov'era
                if (!canPlace(it, page, tCol, tRow, dragW, dragH)) return;
                if (src == SRC_HOME && it != null) {
                    int oldPage = it.page;
                    it.page = page;
                    it.col = tCol;
                    it.row = tRow;
                    saveLayout();
                    if (moveView(it, oldPage)) return;
                } else if (key != null) {
                    Item n = new Item("app", tCol, tRow, 1, 1, 0, page);
                    n.data = key;
                    items.add(n);
                    if (src == SRC_DOCK) removeFromDock(key);
                    saveLayout();
                    View v = page < grids.size() ? createView(n) : null;
                    if (v != null) {
                        grids.get(page).addView(v);
                        popIn(v);
                        return;
                    }
                }
                saveLayout();
                buildPages();
                return;
            default:
                // posizione non valida: finishDrag ha già rimesso l'elemento al suo posto
                break;
        }
    }

    /** Sposta la vista già esistente nella nuova cella (o pagina) senza ricostruire la home. */
    private boolean moveView(Item it, int oldPage) {
        if (it.view == null || oldPage >= grids.size() || it.page >= grids.size()) return false;
        if (oldPage != it.page) {
            ViewGroup parent = (ViewGroup) it.view.getParent();
            if (parent != null) parent.removeView(it.view);
            grids.get(it.page).addView(it.view);
        } else {
            grids.get(it.page).requestLayout();
        }
        popIn(it.view);
        if (it.isSys()) ui.postDelayed(this::updateSysWidgetSizes, 60);
        if (hasGlass()) ui.postDelayed(() -> refreshTiles(null), 120);
        return true;
    }

    /** Piccolo "assestamento" dell'elemento appena lasciato. */
    private void popIn(View v) {
        v.setScaleX(0.9f);
        v.setScaleY(0.9f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.POP).setInterpolator(Motion.pop()).start();
    }

    private void removeFromDock(String key) {
        List<String> dk = dockKeys();
        dk.remove(key);
        prefs.edit().putBoolean("dockInit", true).apply();
        saveDock(dk);
        buildDock();
    }

    private void uninstall(AppEntry a) {
        safeStart(new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.component.getPackageName(), null)));
    }

    // =====================================================================
    // Ridimensionamento con la maniglia
    // =====================================================================

    private ResizeOverlay resizer;

    private void startResize(Item it) {
        if (it.view == null || it.page >= grids.size()) return;
        exitResize();
        resizer = new ResizeOverlay(this, it);
        root.addView(resizer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        toast(T.t("Trascina il pallino per ridimensionare · tocca fuori per finire"));
    }

    private void exitResize() {
        if (resizer == null) return;
        root.removeView(resizer);
        resizer = null;
    }

    private class ResizeOverlay extends View {
        private final Item it;
        private final int[][] allowed;
        private int nw, nh, nc, nr;
        /** Angolo trascinato: destra/sinistra e basso/alto. */
        private boolean right = true, bottom = true;
        private boolean active, valid = true;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();
        private final int[] gl = new int[2], ol = new int[2];

        ResizeOverlay(Context c, Item it) {
            super(c);
            this.it = it;
            this.allowed = free(it) ? null : sizesOf(it);
            reset();
        }

        private void reset() {
            nw = it.w;
            nh = it.h;
            nc = it.col;
            nr = it.row;
            valid = true;
        }

        private TileGrid grid() {
            return grids.get(Math.min(it.page, grids.size() - 1));
        }

        /** Rettangolo dell'elemento con posizione e misura provvisorie, in coordinate di questa vista. */
        private void rect() {
            TileGrid g = grid();
            g.getLocationOnScreen(gl);
            getLocationOnScreen(ol);
            float cell = g.getCell(), cellH = g.getCellH(), gap = g.getGap();
            float x = gl[0] - ol[0] + g.getPadH() + nc * (cell + gap);
            float y = gl[1] - ol[1] + g.getPadTop() + nr * (cellH + gap);
            r.set(x, y, x + nw * cell + (nw - 1) * gap, y + nh * cellH + (nh - 1) * gap);
        }

        @Override
        protected void onDraw(Canvas c) {
            rect();
            float m = Math.min(r.width(), r.height());
            float rad = (nw == 1 || nh == 1) ? m / 2f : Theme.radius(m, dp);
            int col = valid ? th.accent : th.sub;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(col, 0.12f));
            c.drawRoundRect(r, rad, rad, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(px(2));
            p.setColor(col);
            c.drawRoundRect(r, rad, rad, p);
            p.setStyle(Paint.Style.FILL);
            // una maniglia per angolo: si allunga in ogni direzione
            for (int i = 0; i < 4; i++) {
                float x = i % 2 == 0 ? r.left : r.right, y = i < 2 ? r.top : r.bottom;
                p.setColor(col);
                c.drawCircle(x, y, px(12), p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(x, y, px(4), p);
            }
            // misura attuale al centro
            String s = nw + "×" + nh;
            p.setTypeface(th.bodyFace);
            p.setTextSize(px(16));
            p.setTextAlign(Paint.Align.CENTER);
            float tw = p.measureText(s) / 2f + px(12);
            p.setColor(col);
            c.drawRoundRect(r.centerX() - tw, r.centerY() - px(16), r.centerX() + tw, r.centerY() + px(16), px(16), px(16), p);
            p.setColor(valid ? th.onAccent : 0xFFFFFFFF);
            c.drawText(s, r.centerX(), r.centerY() + px(6), p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    rect();
                    right = Math.abs(ev.getX() - r.right) <= Math.abs(ev.getX() - r.left);
                    bottom = Math.abs(ev.getY() - r.bottom) <= Math.abs(ev.getY() - r.top);
                    if (Math.hypot(ev.getX() - (right ? r.right : r.left), ev.getY() - (bottom ? r.bottom : r.top)) < px(44)) {
                        active = true;
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    } else {
                        exitResize();
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (!active) return true;
                    TileGrid g = grid();
                    float cell = g.getCell(), cellH = g.getCellH(), gap = g.getGap();
                    rect();
                    // l'angolo opposto resta fermo
                    int maxW = right ? TileGrid.COLS - it.col : it.col + it.w, maxH = bottom ? g.getRows() - it.row : it.row + it.h;
                    int w = Math.round(((right ? ev.getX() - r.left : r.right - ev.getX()) + gap) / (cell + gap));
                    int h = Math.round(((bottom ? ev.getY() - r.top : r.bottom - ev.getY()) + gap) / (cellH + gap));
                    w = Math.max(1, Math.min(maxW, w));
                    h = Math.max(1, Math.min(maxH, h));
                    if (allowed != null) {
                        int best = -1, bestD = Integer.MAX_VALUE;
                        for (int i = 0; i < allowed.length; i++) {
                            int[] s = allowed[i];
                            if (s[0] > maxW || s[1] > maxH) continue;
                            int d = Math.abs(s[0] - w) + Math.abs(s[1] - h);
                            if (d < bestD) {
                                bestD = d;
                                best = i;
                            }
                        }
                        if (best >= 0) {
                            w = allowed[best][0];
                            h = allowed[best][1];
                        }
                    }
                    if (w != nw || h != nh) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    nw = w;
                    nh = h;
                    nc = right ? it.col : it.col + it.w - w;
                    nr = bottom ? it.row : it.row + it.h - h;
                    valid = canPlace(it, it.page, nc, nr, nw, nh);
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (!active) return true;
                    active = false;
                    if (valid && (nw != it.w || nh != it.h)) {
                        it.w = nw;
                        it.h = nh;
                        it.col = nc;
                        it.row = nr;
                        saveLayout();
                        // stessa vista, nuova misura: niente ricostruzione (i widget di sistema non lampeggiano)
                        if (it.view != null && it.page < grids.size()) {
                            if (it.isStack()) it.kids(); // i widget della pila prendono la misura nuova
                            grids.get(it.page).requestLayout();
                            if (it.isSys() || it.isStack()) ui.postDelayed(HomeActivity.this::updateSysWidgetSizes, 60);
                            it.view.invalidate();
                            if (it.isStack()) refreshTiles(null);
                        } else buildPages();
                        postDelayed(this::invalidate, 80);
                    } else {
                        reset();
                        invalidate();
                    }
                    return true;
            }
            return true;
        }
    }

    // =====================================================================
    // Scorciatoie delle app: "Aggiungi alla schermata Home" e azioni rapide
    // =====================================================================

    private final Map<String, ShortcutInfo> scCache = new HashMap<>();

    private UserManager userManager() {
        return (UserManager) getSystemService(Context.USER_SERVICE);
    }

    private static String[] scParts(String key) {
        if (key == null || !key.startsWith("sc:")) return new String[]{"", "", "0", ""};
        String[] p = key.substring(3).split("\\|", 4);
        return p.length == 4 ? p : new String[]{"", "", "0", ""};
    }

    private ShortcutInfo scInfo(String key) {
        if (scCache.containsKey(key)) return scCache.get(key);
        ShortcutInfo r = null;
        try {
            String[] p = scParts(key);
            UserHandle u = userManager().getUserForSerialNumber(Long.parseLong(p[2]));
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery()
                    .setPackage(p[0])
                    .setShortcutIds(Collections.singletonList(p[1]))
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
            List<ShortcutInfo> l = launcherApps.getShortcuts(q, u);
            if (l != null && !l.isEmpty()) r = l.get(0);
        } catch (Exception ignored) {
        }
        scCache.put(key, r);
        return r;
    }

    private Bitmap shortcutIcon(String key, int size) {
        ShortcutInfo si = scInfo(key);
        Drawable d = null;
        try {
            if (si != null) d = launcherApps.getShortcutIconDrawable(si, getResources().getDisplayMetrics().densityDpi);
        } catch (Exception ignored) {
        }
        if (d == null) {
            String pkg = scParts(key)[0];
            for (AppEntry a : allApps) {
                if (a.component.getPackageName().equals(pkg)) {
                    d = a.icon;
                    break;
                }
            }
        }
        if (d == null) return null;
        return IconFactory.make(d, size, prefs.getString("icons", IconFactory.AUTO), false, IconFactory.MODE_AUTO, th);
    }

    private void launchShortcut(String key, View v) {
        String[] parts;
        try {
            parts = scParts(key);
        } catch (Exception e) {
            toast(T.t("Scorciatoia non disponibile"));
            return;
        }
        unlockedPkg(parts[0], () -> launchShortcutNow(key, v));
    }

    private void launchShortcutNow(String key, View v) {
        try {
            String[] p = scParts(key);
            UserHandle u = userManager().getUserForSerialNumber(Long.parseLong(p[2]));
            Rect r = null;
            Bundle opts = null;
            if (v != null && v.getWidth() > 0) {
                r = new Rect();
                v.getGlobalVisibleRect(r);
                opts = openAnim(v);
            }
            launcherApps.startShortcut(p[0], p[1], r, opts, u);
        } catch (Exception e) {
            toast(T.t("Scorciatoia non disponibile"));
        }
    }

    /** Riaggiorna l'elenco delle scorciatoie fissate di un'app (dopo un'aggiunta o una rimozione). */
    private void repinShortcuts(String pkg, long serial, String extraId) {
        List<String> ids = new ArrayList<>();
        for (Item o : items) {
            if (!"shortcut".equals(o.type)) continue;
            String[] p = scParts(o.data);
            if (p[0].equals(pkg) && p[2].equals(String.valueOf(serial)) && !ids.contains(p[1])) ids.add(p[1]);
        }
        if (extraId != null && !ids.contains(extraId)) ids.add(extraId);
        try {
            launcherApps.pinShortcuts(pkg, ids, userManager().getUserForSerialNumber(serial));
        } catch (Exception ignored) {
        }
    }

    /** Scorciatoie arrivate da "Aggiungi alla schermata Home" mentre la home non era aperta. */
    private void consumePendingShortcuts() {
        ui.post(this::consumePendingWidgets);
        Set<String> pend = prefs.getStringSet("pendingSc", null);
        if (pend == null || pend.isEmpty()) return;
        List<String> keys = new ArrayList<>(pend);
        prefs.edit().remove("pendingSc").apply();
        boolean added = false;
        for (String k : keys) {
            boolean exists = false;
            for (Item o : items) if (k.equals(o.data)) exists = true;
            if (exists) continue;
            scCache.remove(k);
            Item it = new Item("shortcut", 0, 0, 1, 1, 0, pager.getCurrent());
            it.data = k;
            int[] spot = findSpot(it, pager.getCurrent(), 0, 0, true);
            it.page = spot[0];
            it.col = spot[1];
            it.row = spot[2];
            items.add(it);
            added = true;
        }
        if (added) {
            saveLayout();
            buildPages();
        }
    }

    /** Azioni rapide dell'app (le stesse che mostrano gli altri launcher tenendo premuta l'icona). */
    private List<ShortcutInfo> appShortcuts(AppEntry a) {
        List<ShortcutInfo> out = new ArrayList<>();
        try {
            if (!launcherApps.hasShortcutHostPermission()) return out;
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery()
                    .setPackage(a.component.getPackageName())
                    .setActivity(a.component)
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
            List<ShortcutInfo> l = launcherApps.getShortcuts(q, a.user);
            if (l == null) return out;
            List<ShortcutInfo> sorted = new ArrayList<>(l);
            Collections.sort(sorted, (x, y) -> {
                if (x.isDeclaredInManifest() != y.isDeclaredInManifest()) return x.isDeclaredInManifest() ? -1 : 1;
                return Integer.compare(x.getRank(), y.getRank());
            });
            for (ShortcutInfo si : sorted) {
                if (out.size() >= 4) break;
                if (si.isEnabled()) out.add(si);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private String shortcutLabel(ShortcutInfo si) {
        CharSequence l = si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel();
        return l == null ? "" : l.toString();
    }

    private Bitmap shortcutRowIcon(ShortcutInfo si) {
        try {
            Drawable d = launcherApps.getShortcutIconDrawable(si, getResources().getDisplayMetrics().densityDpi);
            return d == null ? null : IconFactory.original(d, px(26));
        } catch (Exception e) {
            return null;
        }
    }

    private void pinShortcutToHome(ShortcutInfo si) {
        long serial = userManager().getSerialNumberForUser(si.getUserHandle());
        String key = AddItemActivity.key(si.getPackage(), si.getId(), serial, shortcutLabel(si));
        for (Item o : items) {
            if (key.equals(o.data)) {
                toast(T.t("È già sulla home"));
                return;
            }
        }
        repinShortcuts(si.getPackage(), serial, si.getId());
        scCache.remove(key);
        Item it = new Item("shortcut", 0, 0, 1, 1, 0, pager.getCurrent());
        it.data = key;
        closeDrawer();
        addItem(it, pager.getCurrent(), 0, 0);
        toast(T.t("Scorciatoia aggiunta alla home"));
    }

    /** Azione di risposta diretta di una notifica (con campo di testo libero), oppure null. */
    static android.app.Notification.Action replyAction(android.app.Notification no) {
        if (no.actions == null) return null;
        android.app.Notification.Action any = null;
        for (android.app.Notification.Action ac : no.actions) {
            android.app.RemoteInput[] ins = ac.getRemoteInputs();
            if (ins == null || ac.actionIntent == null) continue;
            boolean free = false;
            for (android.app.RemoteInput ri : ins) if (ri.getAllowFreeFormInput()) free = true;
            if (!free) continue;
            if (Build.VERSION.SDK_INT >= 28 && ac.getSemanticAction() == android.app.Notification.Action.SEMANTIC_ACTION_REPLY) return ac;
            if (any == null) any = ac;
        }
        return any;
    }

    /** Invia il testo all'app come se si rispondesse dalla tendina delle notifiche. */
    private void sendReply(android.app.Notification.Action ac, String text) {
        if (text == null || text.trim().isEmpty()) return;
        try {
            android.app.RemoteInput[] ins = ac.getRemoteInputs();
            Bundle res = new Bundle();
            for (android.app.RemoteInput ri : ins) if (ri.getAllowFreeFormInput()) res.putCharSequence(ri.getResultKey(), text.trim());
            Intent fill = new Intent();
            android.app.RemoteInput.addResultsToIntent(ins, fill, res);
            ac.actionIntent.send(this, 0, fill);
            toast(T.t("Risposta inviata"));
        } catch (Exception e) {
            toast(T.t("Risposta non inviata: apri l'app per rispondere"));
        }
    }

    /** Mostra il menu di un'app con le azioni rapide in cima. */
    private Dialog showMenuWithShortcuts(String title, AppEntry a, List<String> labels, List<Runnable> acts) {
        // notifiche dell'app in cima al menu (se l'accesso alle notifiche è attivo)
        if (a != null && DotNotifications.active()) {
            final String pkg = a.component.getPackageName();
            List<android.service.notification.StatusBarNotification> ns = DotNotifications.of(pkg);
            int i = 0;
            if (!ns.isEmpty() && pkgLocked(pkg) && System.currentTimeMillis() >= authUntil) {
                // app bloccata: niente testo dei messaggi, e il tocco chiede prima lo sblocco
                labels.add(i, "●  " + ns.size() + T.n(ns.size(), " notifica", " notifiche"));
                acts.add(i, () -> unlockedPkg(pkg, () -> launchUnlocked(a, null)));
                i++;
                ns = new ArrayList<>(); // le singole notifiche non si mostrano
            }
            int shown = 0; // le righe "Rispondi" non contano tra le 3 notifiche mostrate
            for (android.service.notification.StatusBarNotification n : ns) {
                if (shown++ >= 3) break;
                android.os.Bundle ex = n.getNotification().extras;
                CharSequence t = ex.getCharSequence(android.app.Notification.EXTRA_TITLE);
                CharSequence x = ex.getCharSequence(android.app.Notification.EXTRA_TEXT);
                String line = "●  " + (t == null ? a.label : t) + (x == null ? "" : ": " + x);
                if (line.length() > 90) line = line.substring(0, 88) + "…";
                labels.add(i, line);
                acts.add(i, () -> {
                    try {
                        if (n.getNotification().contentIntent != null) n.getNotification().contentIntent.send();
                        else launch(a, null);
                    } catch (Exception e) {
                        launch(a, null);
                    }
                });
                i++;
                // risposta diretta, se l'app la offre (messaggi, email…)
                final android.app.Notification.Action reply = replyAction(n.getNotification());
                if (reply != null) {
                    final String who = t == null ? a.label : t.toString();
                    labels.add(i, "↩  " + T.t("Rispondi a ") + who);
                    acts.add(i, () -> Sheet.input(this, th, T.t("Rispondi a ") + who, T.t("Scrivi la risposta"), "", true,
                            txt -> sendReply(reply, txt)));
                    i++;
                }
            }
            if (!ns.isEmpty()) {
                labels.add(i, T.t("Cancella le notifiche (") + ns.size() + ")");
                acts.add(i, () -> DotNotifications.dismissAll(pkg));
            }
        }
        // come sui Pixel: le azioni di sistema dell'app in una riga di pulsanti rapidi sotto il titolo
        View quick = null;
        if (a != null) {
            String[][] qi = {SectionIcons.INFO, WidgetTile.HOURGLASS, SectionIcons.LOCK, SectionIcons.DELETE};
            String[] ql = {T.t("Info app"), T.t("Benessere digitale…"),
                    appLocked(a.key) ? T.t("Togli il blocco") : T.t("Blocca con impronta o PIN"), T.t("Disinstalla")};
            String[] qs = {T.t("Info app"), T.t("Benessere"), appLocked(a.key) ? T.t("Sblocca") : T.t("Blocca"), T.t("Disinstalla")};
            LinearLayout qr = new LinearLayout(this);
            qr.setOrientation(LinearLayout.HORIZONTAL);
            for (int q = 0; q < ql.length; q++) {
                int idx = labels.indexOf(ql[q]);
                if (idx < 0) continue;
                final Runnable r = acts.remove(idx);
                labels.remove(idx);
                qr.addView(Sheet.quickButton(this, th, qi[q], qs[q], r),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            if (qr.getChildCount() > 0) quick = qr;
        }
        List<ShortcutInfo> scs = a == null ? new ArrayList<>() : appShortcuts(a);
        int n = scs.size();
        String[] all = new String[n + labels.size()];
        Bitmap[] icons = new Bitmap[all.length];
        for (int i = 0; i < n; i++) {
            all[i] = shortcutLabel(scs.get(i));
            icons[i] = shortcutRowIcon(scs.get(i));
        }
        for (int i = 0; i < labels.size(); i++) {
            String l = labels.get(i);
            icons[n + i] = menuIcon(l);
            all[n + i] = l.equals(T.t("Rimuovi")) ? Sheet.DANGER + l : l;
        }
        Dialog d = Sheet.list(this, th, title, all, icons, -1, w -> {
            if (w < n) {
                ShortcutInfo si = scs.get(w);
                unlockedPkg(si.getPackage(), () -> {
                    try {
                        launcherApps.startShortcut(si.getPackage(), si.getId(), null, null, si.getUserHandle());
                    } catch (Exception e) {
                        toast(T.t("Azione non disponibile"));
                    }
                });
            } else {
                acts.get(w - n).run();
            }
        }, w -> {
            if (w < n) pinShortcutToHome(scs.get(w));
        }, quick);
        if (n > 0 && !prefs.getBoolean("scHint", false)) {
            prefs.edit().putBoolean("scHint", true).apply();
            toast(T.t("Tieni premuta un'azione per metterla sulla home"));
        }
        return d;
    }

    // =====================================================================
    // Aggiornamenti: controllo dell'ultima versione su GitHub
    // =====================================================================

    static final String UPDATE_URL = "https://github.com/Rex11107/You_Launcher/releases/latest/download/YouLauncher.apk";

    @SuppressWarnings("deprecation")
    private long versionCode() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private void checkUpdate(boolean manual) {
        // una build di prova ha un altro nome di pacchetto: l'APK ufficiale non si installerebbe sopra
        if (getPackageName().endsWith(".prova")) {
            if (manual) toast(T.t("Build di prova: gli aggiornamenti arrivano da GitHub Actions"));
            return;
        }
        long now = System.currentTimeMillis();
        if (!manual && now - prefs.getLong("updCheck", 0) < 6 * 60 * 60 * 1000L) return;
        prefs.edit().putLong("updCheck", now).apply();
        if (manual) toast(T.t("Controllo gli aggiornamenti…"));
        bg(netExec, () -> {
            try {
                JSONObject j = new JSONObject(http("https://api.github.com/repos/Rex11107/You_Launcher/releases/latest"));
                String tag = j.optString("tag_name", "");
                long n = Long.parseLong(tag.substring(tag.lastIndexOf('.') + 1));
                if (n > versionCode()) {
                    if (!manual && tag.equals(prefs.getString("updSeen", ""))) return;
                    prefs.edit().putString("updSeen", tag).apply();
                    ui.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        Sheet.confirm(this, th, T.t("Aggiornamento"),
                                T.t("È pronta la versione ") + tag.replace("v", "") + T.t(" (hai la ") + versionName()
                                        + T.t("). Si installa sopra quella attuale: home e impostazioni restano."),
                                T.t("Installa l'aggiornamento"), this::startUpdate);
                    });
                } else if (manual) {
                    ui.post(() -> toast(T.t("Hai già l'ultima versione (") + versionName() + ")"));
                }
            } catch (Exception e) {
                if (manual) ui.post(() -> toast(T.t("Impossibile controllare gli aggiornamenti")));
            }
        });
    }

    /** Scarica e installa la nuova versione senza passare dal browser. */
    private void startUpdate() {
        if (!getPackageManager().canRequestPackageInstalls()) {
            Sheet.confirm(this, th, T.t("Consenti gli aggiornamenti"),
                    T.t("Per installare la nuova versione da qui, Android deve permettere a You Launcher di installare app. "
                            + "Attiva \"Consenti da questa fonte\", poi torna qui e tocca di nuovo Installa l'aggiornamento."),
                    T.t("Apri le impostazioni"), () -> safeStart(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()))));
            return;
        }
        final TextView[] tv = new TextView[1];
        final Dialog d = Sheet.progress(this, th, T.t("Aggiornamento"), tv);
        tv[0].setText(T.t("Scarico…"));
        bg(netExec, () -> {
            try {
                java.io.File f = Updater.download(getApplicationContext(), UPDATE_URL, pct -> ui.post(() ->
                        tv[0].setText(pct < 0 ? T.t("Scarico…") : T.t("Scarico… ") + pct + "%")));
                ui.post(() -> tv[0].setText(T.t("Apro l'installazione…")));
                Updater.install(getApplicationContext(), f);
                ui.postDelayed(() -> {
                    try {
                        d.dismiss();
                    } catch (Exception ignored) {
                    }
                }, 800);
            } catch (Exception e) {
                ui.post(() -> {
                    if (destroyed) return;
                    try {
                        d.dismiss();
                    } catch (Exception ignored) {
                    }
                    Sheet.confirm(this, th, T.t("Aggiornamento non riuscito"),
                            T.t("Non sono riuscito a scaricare o installare la nuova versione. Puoi scaricarla dal browser."),
                            T.t("Scarica dal browser"), () -> safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse(UPDATE_URL))));
                });
            }
        });
    }

    // ---------- impostazioni (pagina a schermo intero) ----------

    private SettingsScreen settings;
    private boolean settingsOpen;

    /** Le impostazioni com'erano prima del riavvio della home, già ferme al loro posto dal primo fotogramma. */
    private void settingsAtRest(int page, int y, String query) {
        mountSettings();
        settingsPage = page;
        settingsQuery = query == null ? "" : query;
        fillSettings();
        if (!settingsQuery.isEmpty()) settingsSearch.setText(settingsQuery);
        settingsOpen = true;
        settings.setVisibility(View.VISIBLE);
        settings.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                settings.getViewTreeObserver().removeOnPreDrawListener(this);
                settings.scrollNow(y);
                return true;
            }
        });
        updateLiveCover();
        windowBlur(seeThrough());
        homeBox.setAlpha(seeThrough() ? 0f : 0.4f);
        homeBox.setScaleX(0.95f);
        homeBox.setScaleY(0.95f);
        homeBox.setVisibility(View.INVISIBLE);
    }

    private static final long PLACE_MS = 15 * 60000;

    /** Pagina e punto in cui si è, per ritrovarli anche se Android chiude la home nel frattempo. */
    private void keepPlace() {
        if (settings == null) return;
        prefs.edit().putString("setPlace", settingsPage + "|" + settings.scrollY() + "|" + System.currentTimeMillis()).apply();
    }

    private long[] place() {
        try {
            String[] p = prefs.getString("setPlace", "").split("\\|");
            long ago = System.currentTimeMillis() - Long.parseLong(p[2]);
            int page = Integer.parseInt(p[0]);
            return page == SP_MAIN || pageTitle(page) == null || ago < 0 || ago > PLACE_MS ? null : new long[]{page, Integer.parseInt(p[1])};
        } catch (RuntimeException e) {
            return null; // mai salvato
        }
    }

    private void mountSettings() {
        if (settings == null) {
            settings = new SettingsScreen(this, th, this::settingsBack);
            settings.enableSwipeBack(); // sopra la home il gesto indietro del sistema spesso non arriva
            settings.setVisibility(View.GONE);
            root.addView(settings, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            root.requestApplyInsets();
        }
    }

    private void showSettings() {
        mountSettings();
        underBar(settings);
        settings.leaving = false;
        if (settingsOpen) { // una modifica: si ridisegna la pagina restando dove si è
            int y = settings.scrollY();
            fillSettings();
            settings.scrollTo(y);
            return;
        }
        // chi ne è uscito da poco senza volerlo ritrova la pagina e il punto; altrimenti si parte dall'elenco
        long[] place = place();
        settingsPage = place == null ? SP_MAIN : (int) place[0];
        settingsQuery = "";
        if (settingsSearch != null) settingsSearch.setText("");
        fillSettings();
        settings.scrollTo(place == null ? 0 : (int) place[1]);
        settingsOpen = true;

        settings.bringToFront();
        if (settings.getVisibility() != View.VISIBLE) {
            menuFrom(settings, 0, px(40));
            settings.setVisibility(View.VISIBLE);
        }
        menuIn(settings).start();
        recedeHome(0.95f, 0);
    }

    private void closeSettings() {
        if (settings == null || !settingsOpen) return;
        keepPlace();
        settingsOpen = false;
        settings.leaving = true;
        hideSettingsKeyboard();
        menuOut(settings, 0, px(40)).velocity(settings.speed, 0)
                .withEndAction(() -> {
                    if (!settingsOpen) settings.setVisibility(View.GONE);
                }).start();
        if (!drawerOpen && !panelOpen) restoreHome(true);
    }

    /** Ricostruisce le voci (dopo una modifica che non riavvia la home). */
    private void refillSettings() {
        if (settings == null || !settingsOpen) return;
        int y = settings.scrollY();
        fillSettings();
        settings.scrollTo(y);
    }

    // ---------- categorie ----------

    static final int SP_MAIN = -1, SP_LOOK = 1, SP_ANIM = 2, SP_HOME = 3, SP_WIDGETS = 4, SP_APPS = 5,
            SP_NOTIF = 6, SP_WELL = 7, SP_SYSTEM = 8, SP_INFO = 9, SP_AI = 10, SP_ISOLA = 11,
            SP_ISO_STYLE = 12, SP_ISO_FORM = 13, SP_ISO_COLOR = 14, SP_ISO_MOVE = 15, SP_ISO_SHOW = 16, SP_ISO_GEST = 17, SP_ISO_TOOLS = 18, SP_ISO_BAR = 19;
    /** Categoria aperta nelle impostazioni (SP_MAIN = elenco delle categorie). */
    private int settingsPage = SP_MAIN;
    /** Testo cercato nella pagina principale ("" = nessuna ricerca). */
    private String settingsQuery = "";
    private android.widget.EditText settingsSearch;

    private static String pageTitle(int page) {
        switch (page) {
            case SP_LOOK: return T.t("Aspetto e icone");
            case SP_ANIM: return T.t("Animazioni e gesti");
            case SP_HOME: return T.t("Home e dock");
            case SP_WIDGETS: return T.t("Widget");
            case SP_APPS: return T.t("App");
            case SP_NOTIF: return T.t("Notifiche");
            case SP_WELL: return T.t("Benessere digitale");
            case SP_SYSTEM: return T.t("Sistema");
            case SP_INFO: return T.t("Informazioni");
            case SP_ISOLA: return T.t("Isola");
            case SP_ISO_STYLE: return T.t("Stili pronti");
            case SP_ISO_FORM: return T.t("Forma e misure");
            case SP_ISO_COLOR: return T.t("Colori e luce");
            case SP_ISO_MOVE: return T.t("Musica e animazioni");
            case SP_ISO_SHOW: return T.t("Contenuto e durata");
            case SP_ISO_GEST: return T.t("Gesti dell'isola");
            case SP_ISO_TOOLS: return T.t("Pannello dell'isola");
            case SP_ISO_BAR: return T.t("Barra sulla home");
            case SP_AI: return T.t("Trasparenza sull'IA");
            default: return null;
        }
    }

    private void hideSettingsKeyboard() {
        if (settingsSearch == null) return;
        android.view.inputmethod.InputMethodManager im =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(settingsSearch.getWindowToken(), 0);
        settingsSearch.clearFocus();
        settingsSearch.setFocusableInTouchMode(false);
    }

    private void openSettingsPage(int page) {
        hideSettingsKeyboard();
        boolean forward = page != SP_MAIN;
        settingsPage = page;
        fillSettings();
        settings.scrollTo(0);
        settings.slideContent(forward);
    }

    /** Indietro dalle impostazioni: da una categoria (o da una ricerca) si torna all'elenco, poi si chiude. */
    private void settingsBack() {
        if (settingsSearch != null && settingsSearch.hasFocus()) hideSettingsKeyboard();
        if (settingsPage >= SP_ISO_STYLE && settingsPage <= SP_ISO_BAR) {
            openSettingsPage(SP_ISOLA);
        } else if (settingsPage == SP_ISOLA) {
            openSettingsPage(SP_NOTIF);
        } else if (settingsPage == SP_AI) {
            openSettingsPage(SP_SYSTEM); // la pagina dell'IA sta dentro Sistema
        } else if (settingsPage != SP_MAIN) {
            openSettingsPage(SP_MAIN);
        } else if (!settingsQuery.isEmpty() && settingsSearch != null) {
            settingsSearch.setText(""); // svuota la ricerca e ricostruisce l'elenco
        } else {
            closeSettings();
        }
    }

    /** Campo di ricerca fisso sopra l'elenco delle categorie. */
    private android.widget.EditText settingsSearchField() {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(T.t("Cerca nelle impostazioni"));
        e.setHintTextColor(th.sub);
        e.setTextColor(th.onTile);
        e.setTypeface(th.bodyFace);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setSingleLine(true);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        e.setPadding(px(18), px(12), px(18), px(12));
        e.setMinHeight(px(48));
        GradientDrawable g = new GradientDrawable();
        g.setColor(th.tile);
        g.setCornerRadius(px(24));
        e.setBackground(g);
        // il campo prende il focus solo quando lo si tocca: aprendo le impostazioni la tastiera resta chiusa
        // e il gesto indietro arriva sempre alla home
        e.setFocusableInTouchMode(false);
        e.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP && !v.isFocusableInTouchMode()) {
                v.setFocusableInTouchMode(true);
                v.requestFocus();
                android.view.inputmethod.InputMethodManager im =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (im != null) im.showSoftInput(v, 0);
            }
            return false;
        });
        e.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int n) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int n) {}
            @Override public void afterTextChanged(android.text.Editable ed) {
                String q = ed.toString().trim();
                if (q.equals(settingsQuery)) return;
                settingsQuery = q;
                if (settingsOpen && settingsPage == SP_MAIN) {
                    fillSettings();
                    settings.scrollTo(0);
                }
            }
        });
        return e;
    }

    private void fillSettings() {
        SettingsScreen st = settings;
        st.clear();
        if (settingsSearch == null) {
            settingsSearch = settingsSearchField();
            st.setHeader(settingsSearch);
        }
        st.setTitle(pageTitle(settingsPage));
        // l'anteprima resta la stessa passando da una pagina all'altra e mentre si cambia: rifarla ogni volta lampeggia
        if (settingsPage >= SP_ISO_STYLE && settingsPage <= SP_ISO_MOVE || settingsPage == SP_ISO_BAR) {
            boolean onHome = settingsPage == SP_ISO_BAR;
            if (isolaView == null || isolaView.forBar != onHome) st.setPin(isolaView = new IsolaPreview(this, th, prefs, onHome ? IsolaPreview.HOME : IsolaPreview.SMALL,
                    !onHome && prefs.getBoolean(IsolaBar.PREF, false), true));
            else isolaView.update();
        } else if (isolaView != null) {
            st.setPin(null);
            isolaView = null;
        }
        st.showHeader(settingsPage == SP_MAIN);
        final boolean searching = settingsPage == SP_MAIN && !settingsQuery.isEmpty();
        if (settingsPage == SP_MAIN && !searching) {
            settingsMain(st);
            return;
        }
        // una categoria, oppure (cercando) tutte le voci filtrate
        st.setFilter(searching ? settingsQuery : null);
        final int pg = searching ? 0 : settingsPage;

        if (pg == 0 || pg == SP_LOOK) settingsLook(st);
        if (pg == 0 || pg == SP_ANIM) settingsAnim(st);
        if (pg == 0 || pg == SP_HOME) settingsHome(st);
        if (pg == 0 || pg == SP_WIDGETS) settingsWidgets(st);
        if (pg == 0 || pg == SP_APPS) settingsApps(st);
        if (pg == 0 || pg == SP_NOTIF) settingsNotif(st);
        if (pg == 0 || pg == SP_ISOLA) settingsIsola(st);
        if (prefs.getBoolean(Isola.PREF, false)) {
            if (pg == SP_ISO_STYLE) isolaStyles(st);
            if (pg == 0 || pg == SP_ISO_FORM) isolaForm(st);
            if (pg == 0 || pg == SP_ISO_COLOR) isolaColor(st);
            if (pg == 0 || pg == SP_ISO_MOVE) isolaMove(st);
            if (pg == 0 || pg == SP_ISO_SHOW) isolaShow(st);
            if (pg == 0 || pg == SP_ISO_GEST) isolaGest(st);
            if (pg == 0 || pg == SP_ISO_TOOLS) isolaTools(st);
            if (pg == 0 || pg == SP_ISO_BAR) isolaBar(st);
        }
        if (pg == 0 || pg == SP_WELL) wellbeingSettings(st);
        if (pg == 0 || pg == SP_SYSTEM) settingsSystem(st);
        if (pg == 0 || pg == SP_INFO) settingsInfo(st);
        if (pg == SP_AI) aiTransparencyPage(st);
        if (searching) {
            boolean none = st.matches() == 0;
            st.setFilter(null);
            if (none) st.note(T.t("Nessuna impostazione trovata per «") + settingsQuery + "»");
        }
    }

    private void settingsLook(SettingsScreen st) {
        String mode = prefs.getString("mode", "auto");
        String icons = prefs.getString("icons", IconFactory.AUTO);
        st.section(T.t("Temi"));
        JSONObject tNow = themeById(prefs.getString("themeNow", ""));
        st.row(SectionIcons.STAR, T.t("Temi salvati"), tNow != null ? T.t("In uso: ") + tNow.optString("name")
                : T.t("Salva l'aspetto completo e cambialo con un tocco"), this::themesSheet);
        st.row(SectionIcons.TIMER, T.t("Cambio automatico"), autoThemeLabel(), this::chooseAutoTheme);
        st.section(T.t("Aspetto"));
        st.row(SectionIcons.MOON, T.t("Tema"), "light".equals(mode) ? T.t("Chiaro") : "dark".equals(mode) || "grey".equals(mode)
                ? T.t("Scuro") : T.t("Automatico (segue il sistema)"), () -> choose(T.t("Tema"),
                new String[]{T.t("Automatico"), T.t("Chiaro"), T.t("Scuro")},
                new String[]{"auto", "light", "dark"}, "mode", mode));
        final int accC = prefs.getInt("accentC", 0);
        st.row(SectionIcons.PALETTE, T.t("Colori"), accC == 0 ? T.t("Dinamici, presi dallo sfondo") : accentName(accC),
                this::chooseAccent);
        final boolean glassM = "glass".equals(prefs.getString("material", "tonal"));
        st.row(SectionIcons.WALL, T.t("Materiale"), glassM ? T.t("Vetro tonale: superfici traslucide, lo sfondo si vede sfocato")
                        : T.t("Tonale: superfici piene nei colori dello sfondo"),
                () -> choose(T.t("Materiale"), new String[]{T.t("Tonale"), T.t("Vetro tonale")},
                        new String[]{"tonal", "glass"}, "material", glassM ? "glass" : "tonal"));
        String font = prefs.getString("font", "");
        final String fontKey = font.startsWith("@") ? font.substring(1) : font.isEmpty() ? "" : "file";
        st.row(SectionIcons.FONT, T.t("Carattere"), font.isEmpty() ? T.t("Predefinito (carattere di sistema)")
                : font.startsWith("@") ? Fonts.name(fontKey) : T.t("Personalizzato"),
                () -> fontPicker(T.t("Carattere"), "file".equals(fontKey) ? "?" : fontKey, false, f -> {
                    if ("file".equals(f)) {
                        pickFont();
                        return;
                    }
                    if (!font.isEmpty() && !font.startsWith("@")) {
                        //noinspection ResultOfMethodCallIgnored
                        new java.io.File(new java.io.File(getFilesDir(), "fonts"), font).delete();
                    }
                    prefs.edit().putString("font", f.isEmpty() ? "" : "@" + f).apply();
                    recreate();
                }));
        st.row(Draw.PHOTO, T.t("Sfondi"), T.t("Sfondi generati, animati o le tue foto: i colori del launcher li seguono"),
                () -> startActivity(new Intent(this, WallpaperActivity.class)));
        st.toggle(SectionIcons.WALL, T.t("Usa lo sfondo del telefono"), T.t("Altrimenti tinta unita del tema"),
                prefs.getBoolean("wall", true), on -> toggle("wall", !on));
        int save = prefs.getInt(LiveSaver.PREF, 0) == 1 ? 1 : 0;
        String[] pace = {T.t("Fluido"), T.t("Risparmio")};
        st.row(SectionIcons.PLAY, T.t("Movimento degli sfondi animati"),
                save == 0 && LiveSaver.powerSaving(this) ? T.t("Fluido. Ora a risparmio: è attivo il risparmio energetico") : pace[save],
                () -> Sheet.list(this, th, T.t("Movimento degli sfondi animati"),
                        new String[]{T.t("Fluido: movimento più morbido"), T.t("Risparmio: meno fotogrammi, meno batteria")}, save, w -> {
                            prefs.edit().putInt(LiveSaver.PREF, w).apply(); // lo sfondo se ne accorge da solo
                            refillSettings();
                        }));
        st.section(T.t("Icone"));
        st.row(SectionIcons.SHAPES, T.t("Stile delle icone"), IconFactory.INVERSE.equals(icons) ? T.t("Invertite")
                : IconFactory.COLOR.equals(icons) ? T.t("A colori (originali)")
                : IconFactory.TINTED.equals(icons) ? T.t("Tinte: simbolo nel colore d'accento")
                : IconFactory.CLEAR.equals(icons) ? T.t("Trasparenti: solo il simbolo e un bordo sottile")
                : T.t("A tema"), this::chooseIconStyle);
        st.row(SectionIcons.BAG, T.t("Pacchetto di icone"), packLabel(), this::pickIconPack);
        int own = 0;
        for (Sections.Section s : sections.list) if (s.shape >= 0) own++;
        own += jsonMap(prefs.getString("iconShapes", "{}")).size();
        st.row(SectionIcons.SHAPES, T.t("Forma delle icone"), Shapes.name(IconFactory.shape)
                + (own > 0 ? " · " + own + T.t(" scelte a parte") : ""), this::iconShapeMenu);
        int ownW = WidgetTile.categoryShapes.size();
        for (Item it : Item.leaves(items)) if (hasOwnShape(it)) ownW++;
        st.row(SectionIcons.WIDGETS, T.t("Forma dei widget"), Shapes.name(WidgetTile.globalShape)
                + (ownW > 0 ? " · " + ownW + T.t(" scelte a parte") : ""), this::widgetShapeMenu);
        final String[] scales = {T.t("Piccole"), T.t("Normali"), T.t("Grandi"), T.t("Molto grandi")};
        final float[] scaleV = {0.85f, 1f, 1.12f, 1.22f};
        int sIdx = 1;
        for (int i = 0; i < scaleV.length; i++) if (Math.abs(scaleV[i] - AppTile.SCALE) < 0.02f) sIdx = i;
        final int curScale = sIdx;
        st.row(SectionIcons.RESIZE, T.t("Dimensione delle icone"), scales[curScale], () ->
                Sheet.list(this, th, T.t("Dimensione delle icone"), scales, curScale, w -> {
                    prefs.edit().putFloat("iconScale", scaleV[w]).apply();
                    recreate();
                }));
        st.toggle(SectionIcons.NEWS, T.t("Nomi delle app"), T.t("Mostra il nome sotto le icone della home"),
                prefs.getBoolean("labels", true), on -> toggle("labels", !on));
        advanced(st, SP_LOOK, T.t("Angoli, sfondo che scorre, luce, barra di stato, prova della batteria"), () -> {
            st.toggle(SectionIcons.SHAPES, T.t("Angoli continui"), T.t("Widget con angoli morbidi senza scatti (squircle)"),
                    prefs.getBoolean("smoothCorners", true), on -> toggle("smoothCorners", !on));
            st.toggle(SectionIcons.PAGES, T.t("Lo sfondo scorre con le pagine"),
                    T.t("Spento: l'immagine resta ferma al centro. Gli sfondi animati si spostano comunque un po' con le pagine"),
                    prefs.getBoolean("wallScroll", false), on -> {
                        prefs.edit().putBoolean("wallScroll", on).apply();
                        wallpaperOffset(pager.getChildCount() > 1 ? pager.getCurrent() / (float) (pager.getChildCount() - 1) : 0f);
                    });
            st.toggle(SectionIcons.MOON, T.t("Il tema scuro scurisce lo sfondo"),
                    T.t("Come sui Pixel: con il tema scuro l'immagine è meno luminosa e le icone si leggono meglio"),
                    prefs.getBoolean("wallDim", false), on -> {
                        prefs.edit().putBoolean("wallDim", on).apply();
                        if (th.wall) root.setBackgroundColor(wallScrim());
                    });
            st.toggle(SectionIcons.DROP, T.t("Increspature al tocco"), T.t("Sugli sfondi animati, toccando uno spazio vuoto"),
                    prefs.getBoolean("wallRipple", true), on -> prefs.edit().putBoolean("wallRipple", on).apply());
            st.toggle(SectionIcons.STAR, T.t("Luce che segue il telefono"),
                    T.t("Un riflesso su barra di ricerca, dock e cartelle quando inclini il telefono. Si spegne con il risparmio energetico"),
                    prefs.getBoolean("tiltLight", true), on -> {
                        prefs.edit().putBoolean("tiltLight", on).apply();
                        updateTiltLight();
                    });
            st.toggle(SectionIcons.STATUS, T.t("Nascondi la barra di stato"), T.t("Riappare scorrendo dal bordo in alto"),
                    prefs.getBoolean("hideStatus", false), on -> toggle("hideStatus", !on));
            st.toggle(SectionIcons.MOON, T.t("Icone scure con il tema scuro"), T.t("Le icone a colori si abbassano di luminosità"),
                    prefs.getBoolean("dimIcons", true), on -> toggle("dimIcons", !on));
            final String bat = prefs.getString("batTest", "");
            st.row(SectionIcons.BATTERY, T.t("Prova della batteria"), bat.isEmpty() ? T.t("Misura quanto consuma lo sfondo animato, in 3 minuti") : bat.split("\n\n")[0].replace("\n", " · "),
                    this::askBatteryTest);
        });
    }

    /** "Avanzate" in fondo a una pagina: resta aperto finché la home non si riavvia. */
    private void advanced(SettingsScreen st, int pageId, String what, Runnable rows) {
        st.advanced(advOpen.contains(pageId), what, () -> {
            if (!advOpen.remove(pageId)) advOpen.add(pageId);
            refillSettings();
        }, rows);
    }

    private static final Set<Integer> advOpen = new HashSet<>();

    /** Interruttore che vale da subito, senza riavviare la home. */
    private void flip(String key, boolean was) {
        prefs.edit().putBoolean(key, !was).apply();
        refillSettings();
    }

    private void settingsAnim(SettingsScreen st) {
        st.section(T.t("Animazioni"));
        final String[] pageNames = {T.t("Scorrimento"), T.t("Profondità"), T.t("Cubo"), T.t("Dissolvenza")};
        final String[] pageDesc = {T.t("Le pagine scorrono una accanto all'altra"),
                T.t("La pagina nuova cresce da dietro quella che se ne va"),
                T.t("Le pagine ruotano come le facce di un cubo"),
                T.t("Le pagine restano ferme e si sostituiscono sfumando")};
        st.row(SectionIcons.PAGES, T.t("Passaggio tra le pagine"), pageNames[Pager.transition] + " · " + pageDesc[Pager.transition],
                () -> Sheet.list(this, th, T.t("Passaggio tra le pagine"), pageNames, Pager.transition, w -> {
                    prefs.edit().putInt("pageAnim", w).apply();
                    Pager.transition = w;
                    pager.applyTransition();
                    if (secView != null) secView.applyTransition();
                    refillSettings();
                    toast(T.t("Vale per la home e per il cassetto delle app"));
                }));
        final String[] speeds = {T.t("Lenta"), T.t("Normale"), T.t("Rapida")};
        final int speed = Math.max(0, Math.min(2, prefs.getInt("animSpeed", 1)));
        st.row(Draw.BOLT, T.t("Velocità delle animazioni"), speeds[speed],
                () -> Sheet.list(this, th, T.t("Velocità delle animazioni"), speeds, speed, w -> {
                    prefs.edit().putInt("animSpeed", w).apply();
                    Motion.setSpeed(w);
                    refillSettings();
                }));
        final String[] bounces = {T.t("Nessuno"), T.t("Leggero"), T.t("Vivace")};
        st.row(SectionIcons.WAVE, T.t("Rimbalzo"), bounces[Motion.bounce] + " · " + T.t("Quanto le molle superano il punto d'arrivo"),
                () -> Sheet.list(this, th, T.t("Rimbalzo"), bounces, Motion.bounce, w -> {
                    prefs.edit().putInt("animBounce", w).apply();
                    Motion.bounce = w;
                    refillSettings();
                }));
        if (!Motion.systemOn()) {
            st.row(SectionIcons.A11Y, T.t("Animazioni ridotte"),
                    T.t("Android chiede meno movimento e il launcher lo rispetta. Si cambia nell'accessibilità del telefono"),
                    () -> safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        }
        st.section(T.t("Gesti"));
        for (String[] g : GESTURES) {
            final String key = g[0], name = g[1];
            st.row(gestureIcon(key), name, actionLabel(gestureAction(key)), () -> chooseGesture(key, name));
        }
        st.row(SectionIcons.A11Y, T.t("Servizio per i gesti di sistema"), DotAccessibility.active()
                        ? T.t("Attivo: blocco schermo, screenshot, recenti") : T.t("Spento: serve per bloccare lo schermo e altro"),
                () -> safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        advanced(st, SP_ANIM, T.t("Apertura di menu e app, animazioni dei widget"), () -> {
            final String[] menuNames = {T.t("Scorrimento"), T.t("Zoom"), T.t("Dissolvenza")};
            final String[] menuDesc = {T.t("Cassetto e impostazioni salgono dal basso, la pagina a sinistra arriva di lato"),
                    T.t("I pannelli si ingrandiscono dal centro"), T.t("I pannelli compaiono sfumando, senza movimento")};
            st.row(SectionIcons.SLIDERS, T.t("Apertura dei menu"), menuNames[Motion.menu] + " · " + menuDesc[Motion.menu],
                    () -> Sheet.list(this, th, T.t("Apertura dei menu"), menuNames, Motion.menu, w -> {
                        prefs.edit().putInt("menuAnim", w).apply();
                        Motion.menu = w;
                        // piccola anteprima: le impostazioni si richiudono e si riaprono con il nuovo stile
                        closeSettings();
                        ui.postDelayed(() -> {
                            if (destroyed) return;
                            showSettings();
                            openSettingsPage(SP_ANIM); // si torna dove si era
                        }, Motion.EXIT + 220);
                    }));
            final String[] openNames = {T.t("Zoom"), T.t("Rivelazione"), T.t("Dissolvenza"), T.t("Nessuna")};
            final String[] openDesc = {T.t("L'app si ingrandisce dalla sua icona"),
                    T.t("L'app si apre come una finestra che si allarga dall'icona"),
                    T.t("L'app compare sfumando"), T.t("L'app compare subito, senza movimento")};
            final int openA = Math.max(0, Math.min(3, prefs.getInt("openAnim", 0)));
            st.row(SectionIcons.RESIZE, T.t("Apertura delle app"), openNames[openA] + " · " + openDesc[openA],
                    () -> Sheet.list(this, th, T.t("Apertura delle app"), openNames, openA, w -> {
                        prefs.edit().putInt("openAnim", w).apply();
                        refillSettings();
                        toast(T.t("Su alcuni telefoni Android usa comunque la sua animazione"));
                    }));
            st.toggle(SectionIcons.HOME, T.t("Rientro nell'icona"), landingState(),
                    prefs.getBoolean("landIcon", true), on -> flip("landIcon", !on));
            st.toggle(SectionIcons.PAGES, T.t("Profondità della home"), T.t("La home arretra quando apri un'app e torna avanti al rientro"),
                    prefs.getBoolean("homeDepth", true), on -> flip("homeDepth", !on));
            st.toggle(SectionIcons.GRID, T.t("Ingresso allo sblocco"), T.t("Icone e widget arrivano dal centro quando sblocchi il telefono"),
                    prefs.getBoolean("unlockIn", true), on -> flip("unlockIn", !on));
            st.toggle(SectionIcons.WAVE, T.t("Animazioni dei widget"), T.t("Lancette, ricarica e cambi di stato si muovono"),
                    prefs.getBoolean("anim", true), on -> toggle("anim", !on));
        });
    }

    private void settingsHome(SettingsScreen st) {
        st.section(T.t("Home"));
        st.row(SectionIcons.HOME, T.t("Svuota la home"), T.t("Una pagina con In breve in alto, il resto libero per le app"),
                () -> Sheet.confirm(this, th, T.t("Svuota la home"),
                        T.t("I widget e le app della home vengono tolti (le app restano nel cassetto e il dock non cambia). "
                                + "Rimane una pagina con In breve in alto."),
                        T.t("Svuota"), () -> {
                            prefs.edit().putString("layout", Item.listToJson(defaultLayout())).putInt("pages", 1).apply();
                            RestartActivity.restart(this);
                        }));
        st.row(SectionIcons.SEARCH, T.t("Barra di ricerca"), searchBarLabel(), this::chooseSearchBar);
        st.row(SectionIcons.GRID, T.t("Griglia"), TileGrid.COLS + T.t(" colonne"), () -> Sheet.list(this, th, T.t("Griglia della home"),
                new String[]{T.t("3 colonne"), T.t("4 colonne"), T.t("5 colonne"), T.t("6 colonne")}, TileGrid.COLS - 3,
                w -> setColumns(w + 3)));
        final String[] rowsL = {T.t("Automatiche"), T.t("4 righe"), T.t("5 righe"), T.t("6 righe"), T.t("7 righe"), T.t("8 righe"),
                T.t("9 righe")};
        final int rowsCur = TileGrid.ROWS == 0 ? 0 : Math.max(0, Math.min(6, TileGrid.ROWS - 3));
        st.row(SectionIcons.ROWS, T.t("Righe della home"), rowsL[rowsCur], () ->
                Sheet.list(this, th, T.t("Righe della home"), rowsL, rowsCur, w -> setRows(w == 0 ? 0 : w + 3)));
        st.toggle(SectionIcons.PANEL, T.t("Pagina a sinistra"), T.t("IA, notizie, calendario, attività e note"),
                prefs.getBoolean("panel", true), on -> toggle("panel", !on));
        st.toggle(SectionIcons.PUSHPIN, T.t("Blocca la home"), T.t("Niente spostamenti o rimozioni per errore"),
                locked(), this::setLocked);
        st.section(T.t("Dock"));
        final String[] dockL = {T.t("Nascosto"), "3 app", "4 app", "5 app", "6 app"};
        final int dockCur = dockMax() == 0 ? 0 : Math.max(1, Math.min(4, dockMax() - 2));
        final String[] dsk = {"bar", "right", "left", "none"};
        final String[] dsn = {T.t("Barra"), T.t("Carosello nell'angolo a destra"), T.t("Carosello nell'angolo a sinistra"), T.t("Nascosto")};
        final int dsc = dockMax() == 0 ? 3 : Math.max(0, Arrays.asList(dsk).indexOf(prefs.getString("dockStyle", "bar")));
        st.row(SectionIcons.DOCK, T.t("Tipo di dock"), dsn[dsc], () -> {
            Bitmap[] pics = new Bitmap[dsk.length];
            for (int i = 0; i < pics.length; i++) pics[i] = dockThumb(dsk[i]);
            Sheet.list(this, th, T.t("Tipo di dock"), dsn, pics, dsc, w -> {
                if (w != dsc) setDockStyle(dsk[w]);
            }, null);
        });
        final boolean arcOn = arcMode();
        if (arcOn) {
            st.row(SectionIcons.GRID, T.t("App nel carosello"), arcFreq() ? T.t("Le più usate, da sole") : T.t("Le app che scelgo io"), this::chooseArcContent);
            intRow(st, SectionIcons.RESIZE, T.t("Distanza dall'angolo"), "arcRadius", 215,
                    new String[]{T.t("Molto vicino"), T.t("Vicino"), T.t("Normale"), T.t("Lontano"), T.t("Molto lontano")}, new int[]{140, 175, 215, 265, 320});
            intRow(st, SectionIcons.SWIPE_UP, T.t("Velocità di rotazione"), "arcSpeed", 2,
                    new String[]{T.t("1 · Lenta"), T.t("2 · Normale"), T.t("3 · Veloce"), T.t("4 · Molto veloce")}, new int[]{1, 2, 3, 4});
            floatRow(st, SectionIcons.SHAPES, T.t("Icone del carosello"), "arcIcon",
                    new String[]{T.t("Piccole"), T.t("Normali"), T.t("Grandi")}, new float[]{0.85f, 1f, 1.18f});
        }
        if (!arcOn && dockMax() > 0) st.row(SectionIcons.DOCK, T.t("App nel dock"), dockL[dockCur] + (dockRows() == 2 && dockMax() > 0 ? T.t(" per riga") : ""),
                () -> Sheet.list(this, th, T.t("App nel dock"), dockL, dockCur, w -> {
            prefs.edit().putInt("dockMax", w == 0 ? 0 : w + 2).apply();
            recreate();
        }));
        if (dockMax() > 0 && !arcOn) {
            st.row(SectionIcons.ROWS, T.t("Righe del dock"), dockRows() == 2 ? T.t("Due righe: fino a ") + dockCap() + T.n(dockCap(), " app", " app") : T.t("Una riga"),
                    () -> Sheet.list(this, th, T.t("Righe del dock"), new String[]{T.t("Una riga"), T.t("Due righe")}, dockRows() - 1, w -> {
                        prefs.edit().putInt("dockRows", w + 1).apply();
                        recreate();
                    }));
        }
        st.toggle(SectionIcons.DOCK, T.t("Sfondo del dock"), arcOn ? T.t("Una fascia curva dietro le app") : T.t("Una pillola dietro le app del dock"),
                prefs.getBoolean("dockBg", false), on -> toggle("dockBg", !on));
        st.section(T.t("Widget sulla home"));
        st.row(SectionIcons.WIDGETS, T.t("Aggiungi un widget di You Launcher"), Widgets.pickable() + T.t(" widget con anteprima"), () -> {
            closeSettings();
            pickYouWidget(pager.getCurrent(), 0, 0);
        });
        st.row(SectionIcons.PHONE, T.t("Aggiungi un widget di sistema"), T.t("Widget delle app installate"), () -> {
            closeSettings();
            pickSysWidget(pager.getCurrent(), 0, 0);
        });
        advanced(st, SP_HOME, T.t("Righe, nomi delle app, indicatore, dock e aspetto della pagina a sinistra"), () -> {
            st.toggle(SectionIcons.RESIZE, T.t("Righe a tutta altezza"),
                    T.t("Come sui Pixel: le righe si allungano fino in fondo e widget e app usano tutto lo spazio. Spento: celle quadrate"),
                    TileGrid.FILL, on -> {
                        prefs.edit().putBoolean("rowsFill", on).apply();
                        recreate();
                    });
            if (prefs.getBoolean("labels", true)) {
                floatRow(st, SectionIcons.FONT, T.t("Misura dei nomi delle app"), "labelSize",
                        new String[]{T.t("Piccolo"), T.t("Normale"), T.t("Grande"), T.t("Molto grande")}, new float[]{0.86f, 1f, 1.15f, 1.3f});
                int lc = prefs.getInt("labelColor", 0);
                st.row(SectionIcons.PALETTE, T.t("Colore dei nomi"), lc == 0 ? T.t("Automatico") : lc == 1 ? T.t("Accento")
                        : lc == 0xFFFFFFFF ? T.t("Bianco") : lc == 0xFF101014 ? T.t("Nero") : T.t("Personalizzato"), this::chooseLabelColor);
            }
            intRow(st, SectionIcons.PAGES, T.t("Indicatore delle pagine"), "indicator", 0,
                    new String[]{T.t("Punti"), T.t("Punto che si allunga"), T.t("Trattini"), T.t("Nascosto")}, new int[]{0, 1, 2, 3});
            if (dockMax() > 0 && prefs.getBoolean("dockBg", false)) {
                intRow(st, SectionIcons.WALL, T.t("Opacità del dock"), "dockAlpha", 0,
                        new String[]{T.t("Come il materiale"), "20%", "40%", "60%", "80%", T.t("Pieno")}, new int[]{0, 20, 40, 60, 80, 100});
                if (!arcOn) intRow(st, SectionIcons.SHAPES, T.t("Angoli del dock"), "dockRadius", 36,
                        new String[]{T.t("Pillola"), T.t("Arrotondati"), T.t("Appena arrotondati"), T.t("Squadrati")}, new int[]{36, 24, 14, 4});
            }
            if (prefs.getBoolean("panel", true)) panelLookRows(st);
        });
    }

    private void settingsWidgets(SettingsScreen st) {
        String city = prefs.getString("city", "");
        st.section(T.t("Look dei widget"));
        st.custom(widgetSkins());
        if (!WidgetTile.globalColor.isEmpty()) {
            // con un colore unico questa scelta non avrebbe effetto: lo si dice, e si può tornare indietro da qui
            st.row(SectionIcons.DROP, T.t("Colori tra i widget"), T.t("Non attivo: tutti usano il colore scelto in «Colore dei widget»"), () ->
                    Sheet.confirm(this, th, T.t("Colori tra i widget"), T.t("Per usare colori diversi va tolto il colore unico dei widget."), T.t("Togli il colore"), () -> {
                        prefs.edit().remove("widgetColor").apply();
                        recreate();
                    }));
        } else intRow(st, SectionIcons.DROP, T.t("Colori tra i widget"), "widgetHue", 0, new String[]{T.t("Diversi per tipo"), T.t("Tutti nel colore primario"),
                T.t("Tutti nel secondario"), T.t("Tutti nel terziario"), T.t("Tutti neutri")}, new int[]{0, 1, 2, 3, 4});
        st.row(SectionIcons.WIDGETS, T.t("Uniforma tutti i widget"), T.t("Toglie look, colore, carattere e fondo scelti per i singoli widget"), () ->
                Sheet.confirm(this, th, T.t("Uniforma tutti i widget"), T.t("Tutti i widget seguiranno le scelte di questa pagina. Contenuti, posizioni e misure non cambiano."),
                        T.t("Applica"), this::uniformWidgets));
        st.section(T.t("Aspetto dei widget"));
        final float[] wsV = {0.8f, 0.9f, 1f, 1.1f, 1.2f};
        final String[] wsL = {"80%", "90%", "100%", "110%", "120%"};
        int wsI = 2;
        for (int i = 0; i < wsV.length; i++) if (Math.abs(wsV[i] - th.widgetScale) < 0.01f) wsI = i;
        final int wsCur = wsI;
        st.row(SectionIcons.RESIZE, T.t("Misura del contenuto"), wsL[wsCur] + (WidgetTile.bigText > 1f ? T.t(" · più il testo grande di Android") : T.t(" · testi e simboli dentro i widget")),
                () -> Sheet.list(this, th, T.t("Misura del contenuto"), wsL, wsCur, w -> {
                    prefs.edit().putFloat("widgetScale", wsV[w]).apply();
                    recreate();
                }));
        widgetLookRows(st);
        st.section(T.t("Orologio"));
        st.toggle(SettingsScreen.CLOCK, T.t("Orologio a 24 ore"), h24 ? "14:30" : "2:30",
                h24, on -> toggle("h24", !on));
        st.section(T.t("Meteo e passi"));
        st.row(Draw.SUN, T.t("Città per il meteo"), city.isEmpty() ? T.t("Posizione automatica") : city, this::askCity);
        st.row(Draw.STEPS, T.t("Obiettivo di passi"), State.stepGoal + T.t(" passi al giorno"), this::editStepGoal);
        advanced(st, SP_WIDGETS, T.t("Nomi, risposta al tocco, lunghezza del passo"), () -> {
            st.toggle(SectionIcons.NEWS, T.t("Nomi dei widget"), T.t("Il nome sotto ogni widget, come le app"),
                    prefs.getBoolean("widgetLabels", false), on -> toggle("widgetLabels", !on));
            intRow(st, SectionIcons.DOUBLE_TAP, T.t("Risposta al tocco"), "widgetPress", 0,
                    new String[]{T.t("Leggera: si abbassa appena"), T.t("Morbida: scende e torna piano"), T.t("Elastica: rimbalza a lungo"), T.t("Spenta")}, new int[]{3, 0, 1, 2});
            st.row(Draw.STEPS, T.t("Distanza"), T.t("Passo di ") + Math.round(StepsPopup.stride(prefs) * 100) + " cm · "
                    + (StepsPopup.miles(prefs) ? T.t("miglia") : T.t("chilometri")), this::editStride);
        });
    }

    private void settingsApps(SettingsScreen st) {
        st.section(T.t("Cassetto delle app"));
        st.custom(drawerStyles());
        st.row(SectionIcons.PALETTE, T.t("Personalizza il cassetto"), T.t("Riquadri, forma, colori, colonne, icone, nomi e modo di apertura"),
                () -> drawerEditor(-1));
        st.row(SectionIcons.GRID, T.t("Aspetto dei contenitori"), T.t("Forma, colore, cosa mostrano, misura e apertura di contenitori e cartelle"),
                () -> folderEditor(baseRef()));
        final boolean free = drawerFree();
        final int order = free ? 2 : Freq.on ? 1 : 0;
        st.row(SectionIcons.CHART, T.t("Ordine delle app"), free ? T.t("Libero: le disponi trascinandole")
                        : Freq.on ? T.t("Più usate prima, poi alfabetico") : T.t("Alfabetico"), () ->
                Sheet.list(this, th, T.t("Ordine delle app"),
                        new String[]{T.t("Alfabetico"), T.t("Più usate"), T.t("Libero")}, order, w -> {
                    if (w == order) return;
                    if (w == 2) {
                        // si parte dall'ordine che si vede adesso, poi lo si cambia trascinando
                        sections.sortAll(this);
                        sections.save();
                    }
                    prefs.edit().putString("drawerOrder", w == 2 ? "free" : w == 1 ? "freq" : "alpha").apply();
                    Freq.on = w == 1; // dopo sortAll: passando da "Più usate" a "Libero" si tiene l'ordine visto
                    if (w == 1) {
                        if (Usage.granted(this)) {
                            bg(appExec, () -> {
                                Freq.compute(getApplicationContext());
                                ui.post(() -> {
                                    if (!destroyed) refreshDrawer();
                                });
                            });
                        } else askUsageAccess();
                    }
                    refreshDrawer();
                    refillSettings();
                }));
        st.toggle(SectionIcons.SWIPE_DOWN, T.t("Cassetto a una mano"),
                T.t("Le app partono più in basso e la ricerca sta in fondo, vicino al pollice"),
                prefs.getBoolean("oneHand", false), on -> {
                    prefs.edit().putBoolean("oneHand", on).apply();
                    recreate();
                });
        st.section(T.t("App nascoste"));
        final int nHidden = hidden().size();
        st.row(SectionIcons.EYE_OFF, T.t("App nascoste"), nHidden == 0 ? T.t("Nessuna") : nHidden + T.n(nHidden, " app nascosta", " app nascoste"),
                () -> withAuth(this::manageHidden));
        if (Build.VERSION.SDK_INT >= 35) st.row(SectionIcons.LOCK, T.t("Spazio privato"), hasPrivate() ? T.t("Le app che Android tiene separate: si aprono da qui o dal lucchetto nel cassetto") : T.t("Non creato: si attiva nelle impostazioni di Android, in Sicurezza e privacy"),
                this::openPrivate);
        st.toggle(SectionIcons.SHIELD, T.t("Proteggi le app nascoste"), T.t("Chiedi impronta, volto o PIN per vederle"),
                prefs.getBoolean("hiddenLock", false), on -> {
                    if (!on) {
                        // per spegnerla bisogna sbloccare: altrimenti chiunque potrebbe toglierla
                        withAuth(() -> {
                            prefs.edit().putBoolean("hiddenLock", false).apply();
                            refillSettings();
                        });
                        refillSettings();
                        return;
                    }
                    android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
                    if (km == null || !km.isDeviceSecure()) {
                        toast(T.t("Imposta prima un blocco schermo (PIN, sequenza o password)"));
                        refillSettings();
                        return;
                    }
                    prefs.edit().putBoolean("hiddenLock", true).apply();
                    authUntil = System.currentTimeMillis() + 60000;
                    refillSettings();
                });
        st.toggle(SectionIcons.SEARCH, T.t("Trova le app nascoste cercandole"),
                T.t("Compaiono solo scrivendo il nome; se sono protette chiede prima lo sblocco"),
                prefs.getBoolean("hiddenSearch", false), on -> {
                    // con la protezione attiva i risultati restano dietro lo sblocco, quindi non serve chiederlo qui
                    prefs.edit().putBoolean("hiddenSearch", on).apply();
                });
        st.section(T.t("Ricerca"));
        st.row(SectionIcons.GLOBE, T.t("Motore di ricerca web"), UniversalSearch.engineName(searchEngine()), () -> {
            String[] names = new String[UniversalSearch.ENGINES.length];
            int sel = 0;
            for (int i = 0; i < names.length; i++) {
                names[i] = UniversalSearch.ENGINES[i][1];
                if (UniversalSearch.ENGINES[i][0].equals(searchEngine())) sel = i;
            }
            Sheet.list(this, th, T.t("Motore di ricerca"), names, sel, w -> {
                prefs.edit().putString("engine", UniversalSearch.ENGINES[w][0]).apply();
                refillSettings();
            });
        });
        st.row(SectionIcons.PEOPLE, T.t("Contatti nella ricerca"),
                checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                        ? T.t("Attivi") : T.t("Tocca per consentire l'accesso"), this::requestContacts);
        advanced(st, SP_APPS, T.t("App nuove, sezione con tutte le app, file nella ricerca"), () -> {
            st.toggle(SectionIcons.BADGE, T.t("Segna le app nuove"),
                    T.t("Un punto accanto al nome delle app installate da poco, finché non le apri"),
                    prefs.getBoolean("newDot", true), on -> {
                        prefs.edit().putBoolean("newDot", on).apply();
                        rebuildDrawer();
                    });
            st.toggle(SectionIcons.GRID, T.t("Sezione \"Tutte le app\""), T.t("In fondo alle sezioni, in ordine alfabetico"),
                    prefs.getBoolean("drawerAll", true), on -> {
                        prefs.edit().putBoolean("drawerAll", on).apply();
                        refreshDrawer();
                    });
            st.row(Draw.PHOTO, T.t("File nella ricerca"), UniversalSearch.filesGranted(this)
                            ? T.t("Foto, video e audio: attivi") : T.t("Foto, video e audio: tocca per consentire l'accesso"),
                    () -> {
                        if (UniversalSearch.filesGranted(this)) {
                            // si toglie dalle impostazioni di Android: da qui si può solo chiedere
                            safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
                        } else requestPermissions(UniversalSearch.filePermissions(), REQ_FILES);
                    });
        });
    }

    // ---------- stili del cassetto ----------

    /** Icona di esempio numero i per le miniature del cassetto. */
    private Bitmap sampleIcon(int i) {
        return allApps.isEmpty() ? null : iconFor(allApps.get(i % allApps.size()).key, px(22));
    }

    /** Gli stili da scegliere: i quattro pronti, quelli salvati e la voce per crearne uno. */
    private View drawerStyles() {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(row);
        JSONArray saved = DrawerLook.saved(prefs);
        JSONObject cur = DrawerLook.capture(prefs);
        int hit = -1;
        for (int i = 0; i < saved.length(); i++) {
            JSONObject v = saved.optJSONObject(i) == null ? null : saved.optJSONObject(i).optJSONObject("v");
            if (hit < 0 && v != null && DrawerLook.same(v, cur)) hit = i;
        }
        String[] names = DrawerLook.styleNames();
        for (int i = 0; i < DrawerLook.STYLES.length; i++) {
            final String id = DrawerLook.STYLES[i];
            boolean on = hit < 0 && id.equals(DrawerLook.now.style);
            // lo stile in uso si mostra con le modifiche fatte
            styleCard(row, names[i], on ? DrawerLook.now : DrawerLook.ready(id), on, () -> {
                if (on) {
                    drawerEditor(-1);
                    return;
                }
                JSONObject v = new JSONObject();
                try {
                    v.put("drawerStyle", id);
                } catch (Exception ignored) {
                }
                useDrawer(v);
            }, null);
        }
        for (int i = 0; i < saved.length(); i++) {
            JSONObject o = saved.optJSONObject(i);
            JSONObject v = o == null ? null : o.optJSONObject("v");
            if (v == null) continue;
            final int n = i;
            boolean on = i == hit;
            styleCard(row, o.optString("n"), DrawerLook.read(v), on, () -> {
                if (on) drawerMenu(n);
                else useDrawer(v);
            }, () -> drawerMenu(n));
        }
        // crea: si parte da com'è adesso
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ImageView plus = new ImageView(this);
        plus.setScaleType(ImageView.ScaleType.CENTER);
        plus.setImageBitmap(SectionIcons.bitmap(SectionIcons.PLUS, px(32), th.onSecondaryContainer, th.accent, 0));
        GradientDrawable g = new GradientDrawable();
        g.setColor(th.secondaryContainer);
        g.setCornerRadius(px(14));
        plus.setBackground(g);
        box.addView(plus, new LinearLayout.LayoutParams(px(104), px(176)));
        box.addView(styleName(T.t("Crea"), false));
        box.setContentDescription(T.t("Crea uno stile del cassetto"));
        box.setOnClickListener(v -> nameDrawer(T.t("Il mio cassetto"), n -> {
            addDrawer(n, DrawerLook.capture(prefs));
            drawerEditor(DrawerLook.saved(prefs).length() - 1);
        }));
        row.addView(box);
        return hs;
    }

    private TextView styleName(String s, boolean on) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(on ? th.accentText : th.onTile);
        t.setTypeface(on ? th.labelFace : th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, px(8), 0, px(4));
        t.setLayoutParams(new LinearLayout.LayoutParams(px(104), ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private void styleCard(LinearLayout row, String name, DrawerLook look, boolean on, Runnable tap, Runnable hold) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        DrawerLook.Thumb v = new DrawerLook.Thumb(this, th, look, this::sampleIcon);
        v.on = on;
        box.addView(v, new LinearLayout.LayoutParams(px(104), px(176)));
        box.addView(styleName(name, on));
        box.setContentDescription(name + (on ? ", " + T.t("in uso") : ""));
        box.setOnClickListener(x -> tap.run());
        if (hold != null) box.setOnLongClickListener(x -> {
            hold.run();
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = px(12);
        row.addView(box, lp);
    }

    private void useDrawer(JSONObject v) {
        DrawerLook.apply(prefs, v);
        drawerChanged();
        refillSettings();
    }

    /** L'aspetto del cassetto è cambiato: si ricostruisce alla prossima apertura, senza riavviare la home. */
    private void drawerChanged() {
        readDrawerLook();
        themeSig = Theme.signature(prefs);
        if (drawer != null) drawer.setBackgroundColor(screenBg("drawerBgL"));
        drawerDirty = true;
    }

    private void nameDrawer(String start, java.util.function.Consumer<String> cb) {
        Sheet.input(this, th, T.t("Nome dello stile"), T.t("es. Compatto"), start, n -> {
            if (!n.trim().isEmpty()) cb.accept(n.trim());
        });
    }

    private void addDrawer(String name, JSONObject v) {
        JSONArray a = DrawerLook.saved(prefs);
        try {
            a.put(new JSONObject().put("n", name).put("v", v));
            prefs.edit().putString("drawerSaved", a.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void drawerMenu(int i) {
        JSONArray a = DrawerLook.saved(prefs);
        JSONObject o = a.optJSONObject(i);
        if (o == null) return;
        String name = o.optString("n");
        Sheet.list(this, th, name, new String[]{T.t("Modifica"), T.t("Rinomina"), T.t("Duplica"), Sheet.DANGER + T.t("Elimina")}, -1, w -> {
            JSONObject v = o.optJSONObject("v");
            if (w == 0) {
                if (v != null) useDrawer(v);
                drawerEditor(i);
            } else if (w == 1) nameDrawer(name, n -> {
                try {
                    o.put("n", n);
                } catch (Exception ignored) {
                }
                prefs.edit().putString("drawerSaved", a.toString()).apply();
                refillSettings();
            });
            else if (w == 2) {
                addDrawer(name + " 2", v);
                refillSettings();
            } else {
                a.remove(i);
                prefs.edit().putString("drawerSaved", a.toString()).apply();
                refillSettings();
            }
        });
    }

    /** Editor del cassetto con anteprima; idx = stile salvato che si sta modificando, -1 = solo quello in uso. */
    private void drawerEditor(int idx) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, px(12));
        FrameLayout stage = new FrameLayout(this);
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, th.light
                ? new int[]{th.palette.tone(Palette.A1, 90), th.palette.tone(Palette.A3, 90)}
                : new int[]{th.palette.tone(Palette.A1, 30), th.palette.tone(Palette.A3, 20)});
        back.setCornerRadius(px(28));
        stage.setBackground(back);
        DrawerLook.Thumb prev = new DrawerLook.Thumb(this, th, DrawerLook.now, this::sampleIcon);
        stage.addView(prev, new FrameLayout.LayoutParams(px(132), px(224), Gravity.CENTER));
        LinearLayout strips = new LinearLayout(this);
        strips.setOrientation(LinearLayout.VERTICAL);
        box.addView(strips);
        final List<Runnable> marks = new ArrayList<>();
        final Runnable[] fill = new Runnable[1];
        final Dialog[] d = new Dialog[1];
        Runnable changed = () -> {
            drawerChanged();
            if (idx >= 0) {
                // le modifiche a uno stile salvato si salvano da sole
                JSONArray a = DrawerLook.saved(prefs);
                try {
                    a.getJSONObject(idx).put("v", DrawerLook.capture(prefs));
                    prefs.edit().putString("drawerSaved", a.toString()).apply();
                } catch (Exception ignored) {
                }
            }
            prev.look = DrawerLook.now;
            prev.invalidate();
            prev.setScaleX(0.96f);
            prev.setScaleY(0.96f);
            prev.animate().scaleX(1f).scaleY(1f).setDuration(Motion.POP).setInterpolator(Motion.pop()).start();
            for (Runnable m : marks) m.run();
        };
        fill[0] = () -> {
            strips.removeAllViews();
            marks.clear();
            DrawerLook lk = DrawerLook.now;
            boolean lib = "library".equals(lk.style), sec = "sections".equals(lk.style);
            LinearLayout r = strip(strips, T.t("Disposizione"));
            for (int i = 0; i < DrawerLook.STYLES.length; i++) {
                final String id = DrawerLook.STYLES[i];
                stripChip(r, DrawerLook.styleNames()[i], null, () -> id.equals(DrawerLook.now.style), marks, () -> {
                    prefs.edit().putString("drawerStyle", id).apply();
                    changed.run();
                    fill[0].run();
                });
            }
            if (lib) {
                intStrip(strips, T.t("A prima vista"), "drawerGlance", 0, DrawerLook.glanceNames(), null, marks, changed);
                intStrip(strips, T.t("Apertura delle sezioni"), "drawerSecOpen", 0, DrawerLook.openNames(), null, marks, changed);
                intStrip(strips, T.t("Riquadri per riga"), "drawerCards", 2, new String[]{"1", "2", "3"}, new int[]{1, 2, 3}, marks, changed);
            }
            if (sec) intStrip(strips, T.t("Barra delle sezioni"), "drawerBar", 0, new String[]{T.t("Simboli e nomi"), T.t("Solo simboli"), T.t("Solo nomi")}, null, marks, changed);
            if ("pixel".equals(lk.style)) intStrip(strips, T.t("A prima vista"), "drawerTop", 0, new String[]{T.t("App suggerite in cima"), T.t("Solo l'elenco")}, null, marks, changed);
            if (!lib && !sec) intStrip(strips, T.t("Contenitori di app"), "drawerFolders", 0, new String[]{T.t("Nascosti: solo app"), T.t("Mostrati tra le app")}, null, marks, changed);
            intStrip(strips, T.t("Riquadri"), "drawerBox", 0, DrawerLook.boxNames(lk.style), null, marks, changed);
            r = strip(strips, T.t("Forma dei riquadri"));
            for (int i = 0; i <= DrawerLook.CUSTOM; i++) {
                final int id = i;
                stripDot(r, drawerShape(i), DrawerLook.shapeNames()[i], () -> prefs.getInt("drawerShape", 0) == id, marks, () -> {
                    boolean fresh = (id == DrawerLook.CUSTOM) != (prefs.getInt("drawerShape", 0) == DrawerLook.CUSTOM);
                    prefs.edit().putInt("drawerShape", id).apply();
                    changed.run();
                    if (fresh) fill[0].run();
                });
            }
            if (prefs.getInt("drawerShape", 0) == DrawerLook.CUSTOM) {
                int[] rv = {0, 8, 16, 28, 40, 60};
                String[] rn = {T.t("Vivi"), "8", "16", "28", "40", T.t("Tondi")};
                intStrip(strips, T.t("Angoli in alto"), "drawerTopR", 40, rn, rv, marks, changed);
                intStrip(strips, T.t("Angoli in basso"), "drawerBotR", 16, rn, rv, marks, changed);
            }
            intStrip(strips, T.t("Colore dei riquadri"), "drawerTint", 0, new String[]{T.t("Tonale"), T.t("Tre colori del tema"), T.t("Trasparente"), T.t("Solo il bordo")}, null, marks, changed);
            intStrip(strips, T.t("Spazio tra i riquadri"), "drawerGap", 0, new String[]{T.t("Normale"), T.t("Stretto"), T.t("Ampio")}, null, marks, changed);
            intStrip(strips, T.t("Apertura del cassetto"), "drawerEnter", 0, DrawerLook.enterNames(), null, marks, changed);
            intStrip(strips, T.t("Colonne"), "drawerCols", 0, new String[]{T.t("Come la home"), "4", "5", "6", "7"}, new int[]{0, 4, 5, 6, 7}, marks, changed);
            r = strip(strips, T.t("Icone"));
            String[] in = {T.t("Piccole"), T.t("Normali"), T.t("Grandi"), T.t("Molto grandi")};
            float[] iv = {0.85f, 1f, 1.15f, 1.3f};
            for (int i = 0; i < iv.length; i++) {
                final float v = iv[i];
                stripChip(r, in[i], null, () -> Math.abs(DrawerLook.now.icon - v) < 0.01f, marks, () -> {
                    prefs.edit().putFloat("drawerIcon", v).apply();
                    changed.run();
                });
            }
            intStrip(strips, T.t("Nomi"), "drawerNames", 2, new String[]{T.t("Fino a due righe"), T.t("Una riga"), T.t("Nascosti")}, new int[]{2, 1, 0}, marks, changed);
            intStrip(strips, T.t("Sfondo"), "drawerBgL", 0, bgLevelNames(), BG_LEVELS, marks, changed);
            LinearLayout end = strip(strips, T.t("Altro"));
            stripChip(end, T.t("Prova"), null, () -> false, marks, () -> {
                if (d[0] != null) d[0].dismiss();
                closeSettings();
                ui.postDelayed(() -> openDrawer(false), Motion.EXIT + 120);
            });
            if (idx < 0) stripChip(end, T.t("Salva come stile"), null, () -> false, marks, () -> nameDrawer(T.t("Il mio cassetto"), n -> {
                addDrawer(n, DrawerLook.capture(prefs));
                if (d[0] != null) d[0].dismiss();
                toast(T.t("Stile salvato: lo trovi tra gli stili del cassetto"));
            }));
            stripChip(end, T.t("Ripristina"), null, () -> false, marks, () -> {
                JSONObject v = new JSONObject();
                try {
                    v.put("drawerStyle", DrawerLook.now.style);
                } catch (Exception ignored) {
                }
                DrawerLook.apply(prefs, v);
                changed.run();
            });
        };
        fill[0].run();
        JSONObject o = idx < 0 ? null : DrawerLook.saved(prefs).optJSONObject(idx);
        d[0] = Sheet.custom(this, th, o == null ? T.t("Personalizza il cassetto") : o.optString("n"), stage, px(248), box);
        if (d[0] != null) d[0].setOnDismissListener(x -> refillSettings());
    }

    /** Striscia di pillole legata a un'impostazione intera; vals nullo = 0, 1, 2… */
    private void intStrip(LinearLayout box, String title, String pref, int def, String[] names, int[] vals, List<Runnable> marks, Runnable changed) {
        LinearLayout r = strip(box, title);
        for (int i = 0; i < names.length; i++) {
            final int v = vals == null ? i : vals[i];
            stripChip(r, names[i], null, () -> prefs.getInt(pref, def) == v, marks, () -> {
                prefs.edit().putInt(pref, v).apply();
                changed.run();
            });
        }
    }

    private Bitmap drawerShape(int shape) {
        int s = px(36);
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(th.accent);
        new Canvas(b).drawPath(DrawerLook.path(shape == DrawerLook.CUSTOM ? 100 * (1 + prefs.getInt("drawerTopR", 40)) + prefs.getInt("drawerBotR", 16) : shape, 0, 0, s, s, s / 92f, true), p);
        return b;
    }

    // ---------- look dei widget ----------

    /** Tre anteprime vere (meteo e batteria) per scegliere il look di tutti i widget. */
    private View widgetSkins() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String[] k : WidgetTile.skins()) {
            boolean on = k[0].equals(WidgetTile.globalSkin);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setPadding(px(10), px(12), px(10), px(6));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(24));
            g.setColor(on ? th.surfaceHigh : th.tile);
            if (on) g.setStroke(px(2.5f), th.accent);
            box.setBackground(g);
            for (String type : new String[]{"weather", "battery_ring"}) {
                Item it = new Item(type, 0, 0, 2, 2, 0, 0);
                WData.put(it, "skin", k[0]);
                ImageView iv = new ImageView(this);
                try {
                    iv.setImageBitmap(renderWidget(it, px(150), px(150), px(88), px(88)));
                } catch (Exception | OutOfMemoryError ignored) {
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(88), px(88));
                lp.bottomMargin = px(8);
                box.addView(iv, lp);
            }
            TextView t = styleName(k[1], on);
            t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(t);
            box.setContentDescription(k[1] + (on ? ", " + T.t("in uso") : ""));
            box.setOnClickListener(v -> {
                if (on) return;
                prefs.edit().putString("widgetSkin", k[0]).apply();
                recreate();
            });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            bl.setMargins(px(3), 0, px(3), 0);
            row.addView(box, bl);
        }
        return row;
    }

    private void settingsNotif(SettingsScreen st) {
        st.section(T.t("Notifiche"));
        st.row(Draw.BELL, T.t("Accesso alle notifiche"), DotNotifications.active()
                ? T.t("Attivo: pallini, anteprime e musica") : T.t("Spento: tocca per attivarlo"), this::askNotificationAccess);
        st.toggle(SectionIcons.BADGE, T.t("Pallini di notifica"), T.t("Un punto sulle icone delle app con notifiche"),
                prefs.getBoolean("badges", true), on -> {
                    prefs.edit().putBoolean("badges", on).apply();
                    onNotificationsChanged();
                });
        st.row(SectionIcons.BADGE, T.t("Aspetto dei pallini"), badgeSummary(), this::chooseBadgeLook);
        st.section(T.t("Isola"));
        st.row(SectionIcons.STATUS, T.t("Isola attorno alla fotocamera"), prefs.getBoolean(Isola.PREF, false) ? T.t("Accesa: aspetto, avvisi e gesti") : T.t("Musica, chiamate, timer, navigazione e avvisi, sopra a tutte le app"),
                () -> openSettingsPage(SP_ISOLA));
        if (Shade.AVAILABLE) settingsShade(st);
    }

    // ---------- isola ----------

    private void settingsIsola(SettingsScreen st) {
        final boolean on = prefs.getBoolean(Isola.PREF, false);
        st.section(T.t("Isola"));
        st.toggle(SectionIcons.STATUS, T.t("Isola attorno alla fotocamera"), T.t("Musica, chiamate, timer, navigazione e avvisi, sopra a tutte le app"), on, v -> {
            prefs.edit().putBoolean(Isola.PREF, v).apply();
            Isola.sync();
            showSettings();
            if (v) isolaNeeds();
        });
        if (!on) return;
        if (!DotAccessibility.active()) st.row(SectionIcons.A11Y, T.t("Manca il servizio di accessibilità"), T.t("Serve per stare sopra alle altre app: tocca per attivarlo"), this::isolaNeeds);
        if (!DotNotifications.active()) st.row(Draw.BELL, T.t("Manca l'accesso alle notifiche"), T.t("Serve per musica, timer e avvisi: tocca per attivarlo"), this::askNotificationAccess);
        if (Isola.on()) {
            st.row(SectionIcons.PLAY, T.t("Prova l'isola"), T.t("Mostra un avviso di esempio"), Isola::demo);
            st.row(SectionIcons.PANEL, T.t("Apri il pannello"), T.t("Timer, torcia, screenshot e attività: si aprono anche toccando la fotocamera"), Isola::tools);
        }
        final boolean bar = prefs.getBoolean(IsolaBar.PREF, false);
        st.section(T.t("Barra sulla home"));
        if (bar) st.custom(new IsolaPreview(this, th, prefs, IsolaPreview.HOME, false, false));
        st.row(SectionIcons.STATUS, T.t("Barra sulla home"), bar ? T.t("Sempre visibile al posto della barra di stato: contenuto, colore, forma e tocchi") : T.t("Spenta. Mette ora, meteo, notifiche, rete e batteria al posto della barra di stato"),
                () -> openSettingsPage(SP_ISO_BAR));

        st.section(T.t("Isola nelle app"));
        st.custom(new IsolaPreview(this, th, prefs, IsolaPreview.NOTE, false, false));
        st.row(SectionIcons.PALETTE, T.t("Stili pronti"), T.t("Sei aspetti da provare, e il tuo da salvare"), () -> openSettingsPage(SP_ISO_STYLE));
        st.row(SectionIcons.RESIZE, T.t("Forma e misure"), T.t("Icone, altezza, larghezza, angoli, testi, posizione"), () -> openSettingsPage(SP_ISO_FORM));
        st.row(SectionIcons.DROP, T.t("Colori e luce"), T.t("Fondo, accento, trasparenza, bordo, alone"), () -> openSettingsPage(SP_ISO_COLOR));

        st.section(T.t("Per tutte e due"));
        st.row(SectionIcons.SLIDERS, T.t("Contenuto e durata"), T.t("Cosa compare, per quanto tempo, con quali app"), () -> openSettingsPage(SP_ISO_SHOW));
        st.row(SectionIcons.MUSIC, T.t("Musica e animazioni"), T.t("Barre o onda, copertina, tasti, velocità, rimbalzo"), () -> openSettingsPage(SP_ISO_MOVE));
        st.row(SectionIcons.SWIPE_UP, T.t("Gesti dell'isola"), T.t("Tocco, doppio tocco, pressione, trascinamenti, anche da vuota"), () -> openSettingsPage(SP_ISO_GEST));
        st.row(SectionIcons.TIMER, T.t("Pannello dell'isola"), T.t("Pagine, tasti e app che trovi toccandola quando è vuota"), () -> openSettingsPage(SP_ISO_TOOLS));
        st.row(SectionIcons.INFO, T.t("Diagnosi dell'isola"), T.t("Perché compare o no, da copiare se qualcosa non va"), this::isolaReport);
        st.note(T.t("Da aperta: tira in su per chiudere. Nella musica tira ancora in giù per volume e prossimi brani, di lato per cambiare brano. In orizzontale, a schermo intero e sulla schermata di blocco non compare."));
    }

    private IsolaPreview isolaView;

    private void isolaStyles(SettingsScreen st) {
        final String[] names = {T.t("Originale"), T.t("Tema"), T.t("Essenziale"), T.t("Vivace"), T.t("Fumo"), T.t("Grande")};
        final String[] what = {T.t("Nera con la luce della copertina"), T.t("Tutta nei colori dello sfondo, copertina a biscotto"), T.t("Piccola, nera, senza luci e con poco movimento"),
                T.t("Bordo colorato, alone forte e tanto rimbalzo"), T.t("Un po' trasparente, con un filo chiaro attorno"), T.t("Più alta e larga, con testi grandi")};
        // solo ciò che cambia rispetto all'originale
        final Object[][] sets = {{}, {"isolaStyle", 2, "isolaInk", 1, "isolaMusic", 1, "isolaCover", 2, "isolaKeys", 1, "isolaBounce", 120},
                {"isolaStyle", 0, "isolaGlow", false, "isolaInk", 1, "isolaIcons", 1, "isolaOpenW", 340, "isolaRound", 30, "isolaBounce", 30, "isolaSpeed", 130, "isolaTall", -3},
                {"isolaEdge", 2, "isolaHalo", 170, "isolaBounce", 165, "isolaCover", 2, "isolaMusic", 1, "isolaKeys", 1, "isolaGap", 12},
                {"isolaAlpha", 78, "isolaEdge", 1, "isolaEdgeInk", 1, "isolaLight", 70, "isolaCover", 1},
                {"isolaTall", 8, "isolaSideW", 14, "isolaText", 115, "isolaOpenW", 440, "isolaRound", 44, "isolaGap", 12}};
        isolaElse(st);
        st.section(T.t("Stili pronti"));
        for (int i = 0; i < names.length; i++) {
            final Object[] set = sets[i];
            boolean on = isolaIs(IsolaView.Look.KEYS, set);
            st.row(SectionIcons.PALETTE, names[i], on ? T.t("In uso: ") + what[i].substring(0, 1).toLowerCase(T.loc()) + what[i].substring(1) : what[i], () -> {
                if (!on) isolaWear(IsolaView.Look.KEYS, set, "isolaUndo", true);
            });
        }
        if (prefs.contains("isolaUndo")) st.row(SectionIcons.ARROW_DOWN, T.t("Torna a com'era prima"), T.t("L'aspetto che avevi prima dell'ultimo stile"),
                () -> isolaBack(IsolaView.Look.KEYS, prefs.getString("isolaUndo", "{}"), "isolaUndo", true));
        st.section(T.t("Il tuo stile"));
        st.row(SectionIcons.DOWNLOAD, T.t("Salva l'aspetto di adesso"), T.t("Per ritrovarlo dopo aver provato gli altri"), () -> {
            prefs.edit().putString("isolaMine", isolaNow(IsolaView.Look.KEYS)).apply();
            toast(T.t("Stile salvato"));
            showSettings();
        });
        final String mine = prefs.getString("isolaMine", "");
        if (!mine.isEmpty()) st.row(SectionIcons.STAR, T.t("Rimetti il tuo"), T.t("Quello salvato"), () -> isolaBack(IsolaView.Look.KEYS, mine, "isolaUndo", true));
    }

    /** Chi arriva qui cercando la barra della home trova subito la strada. */
    private void isolaElse(SettingsScreen st) {
        if (prefs.getBoolean(IsolaBar.PREF, false)) st.row(SectionIcons.STATUS, T.t("Queste scelte sono per l'isola nelle app"),
                prefs.getInt("isolaBarFill", IsolaBar.FILL) == 0 ? T.t("La barra sulla home ne prende i colori; forma e misure ha le sue: tocca per aprirle") : T.t("La barra sulla home ha colori e misure suoi: tocca per aprirli"),
                () -> openSettingsPage(SP_ISO_BAR));
    }

    private void isolaForm(SettingsScreen st) {
        isolaElse(st);
        st.section(T.t("Disposizione"));
        isolaPick(st, SectionIcons.PANEL, T.t("Icona, nomi e numeri"), "isolaHead", 0, new String[]{T.t("Ai lati della fotocamera"), T.t("Sotto la fotocamera")});
        if (prefs.getInt("isolaHead", 0) == 0) isolaPick(st, Draw.BELL, T.t("Avvisi delle notifiche"), "isolaRows", 0, new String[]{T.t("Una riga: app e nome"), T.t("Con il messaggio sotto")});
        st.section(T.t("Da piccola"));
        isolaSlide(st, SectionIcons.RESIZE, T.t("Grandezza delle icone"), "isolaIcon", 55, 110, IsolaView.Look.ICON, "%", IsolaPreview.SMALL);
        isolaSlide(st, SectionIcons.RESIZE, T.t("Altezza"), "isolaTall", -4, 16, 0, " dp", IsolaPreview.SMALL);
        isolaSlide(st, SectionIcons.RESIZE, T.t("Spazio ai lati"), "isolaSideW", 0, 60, 0, " dp", IsolaPreview.SMALL);
        isolaSlide(st, SectionIcons.RESIZE, T.t("Angoli da piccola"), "isolaRoundC", 20, 100, 100, "%", IsolaPreview.SMALL);
        isolaPick(st, SectionIcons.BADGE, T.t("Più attività insieme"), "isolaBubbles", 2, new String[]{T.t("Solo la principale"), T.t("Una bolla a destra"), T.t("Una bolla per lato")});
        if (prefs.getInt("isolaBubbles", 2) > 0) isolaSlide(st, SectionIcons.BADGE, T.t("Distanza delle bolle"), "isolaGap", 3, 28, 8, " dp", IsolaPreview.SMALL);
        st.section(T.t("Da aperta"));
        int room = Math.min(480, getResources().getConfiguration().screenWidthDp - 16); // oltre lo schermo non cambierebbe niente
        isolaSlide(st, SectionIcons.RESIZE, T.t("Larghezza"), "isolaOpenW", 280, room, Math.min(420, room), " dp", IsolaPreview.MUSIC);
        isolaSlide(st, SectionIcons.RESIZE, T.t("Angoli da aperta"), "isolaRound", 8, 48, 38, " dp", IsolaPreview.MUSIC);
        st.section(T.t("Sempre"));
        isolaSlide(st, SectionIcons.FONT, T.t("Grandezza dei testi"), "isolaText", 85, 125, 100, "%", IsolaPreview.READ);
        st.section(T.t("Posizione"));
        st.row(SectionIcons.PANEL, T.t("Allinea alla fotocamera"), T.t("Sposta o ridimensiona di un punto alla volta"), this::isolaAlign);
    }

    private void isolaColor(SettingsScreen st) {
        isolaElse(st);
        st.section(T.t("Colori"));
        isolaPick(st, SectionIcons.DROP, T.t("Quando si colora"), "isolaStyle", 3, new String[]{T.t("Sempre del colore di fondo"),
                T.t("Di fondo, del tema quando si apre"), T.t("Sempre del colore del tema"), T.t("Di fondo, con la luce della copertina o dell'app")});
        final int back = prefs.getInt("isolaBack", 0);
        st.row(SectionIcons.DROP, T.t("Colore di fondo"), back == 0 ? T.t("Nero, come la fotocamera") : hex(back), () ->
                Sheet.list(this, th, T.t("Colore di fondo"), new String[]{T.t("Nero, come la fotocamera"), T.t("Scegli un colore")}, back == 0 ? 0 : 1, w -> {
                    if (w == 0) isolaPut("isolaBack", 0);
                    else colorPicker(back == 0 ? 0xFF1F2937 : back, c -> isolaPut("isolaBack", 0xFF000000 | c));
                }));
        final int ink = prefs.getInt("isolaInk", 0);
        final String[] inks = {T.t("Della copertina o dell'app"), T.t("Del tema"), T.t("Scegli un colore")};
        st.row(SectionIcons.DROP, T.t("Colore di icone e accenti"), ink == 2 ? hex(prefs.getInt("isolaInkColor", 0)) : inks[Math.max(0, Math.min(1, ink))], () ->
                Sheet.list(this, th, T.t("Colore di icone e accenti"), inks, ink, w -> {
                    if (w < 2) isolaPut("isolaInk", w);
                    else colorPicker(prefs.getInt("isolaInkColor", th.accent), c -> {
                        prefs.edit().putInt("isolaInkColor", 0xFF000000 | c).apply();
                        isolaPut("isolaInk", 2);
                    });
                }));
        isolaSlide(st, SectionIcons.DROP, T.t("Opacità"), "isolaAlpha", 50, 100, 100, "%", IsolaPreview.SMALL);
        isolaPick(st, SectionIcons.BADGE, T.t("Icone"), "isolaIcons", 0, new String[]{T.t("Quelle vere delle app"), T.t("Simboli colorati")});
        st.section(T.t("Bordo"));
        isolaPick(st, SectionIcons.PANEL, T.t("Spessore del bordo"), "isolaEdge", 0, new String[]{T.t("Nessuno"), T.t("Sottile"), T.t("Medio"), T.t("Spesso")});
        if (prefs.getInt("isolaEdge", 0) > 0) isolaPick(st, SectionIcons.PANEL, T.t("Colore del bordo"), "isolaEdgeInk", 0, new String[]{T.t("Come gli accenti"), T.t("Chiaro e trasparente")});
        st.section(T.t("Luce"));
        if (prefs.getInt("isolaStyle", 3) == 3) isolaSlide(st, SectionIcons.STATUS, T.t("Luce sul fondo"), "isolaLight", 0, 100, 100, "%", IsolaPreview.MUSIC);
        final boolean glow = prefs.getBoolean("isolaGlow", true);
        st.toggle(SectionIcons.STATUS, T.t("Luce attorno agli avvisi"), T.t("Un alone del colore dell'app quando arriva qualcosa"), glow, v -> {
            prefs.edit().putBoolean("isolaGlow", v).apply();
            isolaChanged(false);
        });
        if (glow) isolaSlide(st, SectionIcons.STATUS, T.t("Forza dell'alone"), "isolaHalo", 30, 200, 100, "%", IsolaPreview.NOTE);
    }

    private void isolaMove(SettingsScreen st) {
        st.section(T.t("Musica"));
        isolaPick(st, SectionIcons.MUSIC, T.t("Accanto alla copertina"), "isolaMusic", 0, new String[]{T.t("Barre"), T.t("Onda"), T.t("Tempo che manca"), T.t("Titolo"), T.t("Niente")});
        isolaPick(st, SectionIcons.SHAPES, T.t("Forma della copertina"), "isolaCover", 0, new String[]{T.t("Tonda"), T.t("Quadrata"), T.t("A biscotto, che gira")});
        isolaPick(st, SectionIcons.PLAY, T.t("Tasti della musica"), "isolaKeys", 0, new String[]{T.t("Collegati"), T.t("A biscotto")});
        st.section(T.t("Animazioni"));
        isolaSlide(st, SectionIcons.PLAY, T.t("Velocità"), "isolaSpeed", 50, 200, 100, "%", -1);
        isolaSlide(st, SectionIcons.PLAY, T.t("Rimbalzo"), "isolaBounce", 0, 200, 100, "%", -1);
        isolaToggle(st, SectionIcons.PLAY, T.t("Ferma le animazioni a riposo"), T.t("Dopo qualche secondo le barre della musica si fermano: consuma meno"), "isolaStill", true);
    }

    private void isolaShow(SettingsScreen st) {
        st.section(T.t("Cosa mostrare"));
        st.row(SectionIcons.SLIDERS, T.t("Cosa mostrare"), T.t("Musica, chiamate, cuffie, ricarica e altro"), this::isolaWhat);
        isolaPick(st, Draw.BELL, T.t("Avvisi nell'isola"), "isolaNotes", 0, new String[]{T.t("Solo quelli senza il banner di Android"),
                HeadsUp.off(this) ? T.t("Tutti") : T.t("Tutti (con alcuni vedrai anche il banner)"), T.t("Nessuno")});
        boolean debug = HeadsUp.granted(this), only = prefs.getBoolean(HeadsUp.PREF, false) && (debug || HeadsUp.linked(this));
        st.row(Draw.BELL, T.t("Solo l'isola, senza il riquadro di Android"), only ? debug ? T.t("Attivo: il riquadro torna quando l'isola non può comparire") : T.t("Attivo: ogni avviso nuovo mostra il riquadro una volta sola") : T.t("Evita di vedere due volte la stessa notifica"), this::isolaOnly);
        isolaToggle(st, SectionIcons.STATUS, T.t("Ricarica sempre visibile"), T.t("Finché il cavo è attaccato; aperta mostra tempo, watt e temperatura"), "isolaCharge", false);
        st.section(T.t("Per quanto tempo"));
        isolaSlide(st, SectionIcons.TIMER, T.t("Durata degli avvisi"), "isolaSec", 2, 15, 5, " s", -1);
        isolaSlide(st, SectionIcons.TIMER, T.t("Musica in pausa"), "isolaPause", 0, 60, 5, " s", -1);
        isolaSlide(st, SectionIcons.TIMER, T.t("Si richiude da sola dopo"), "isolaIdle", 4, 30, 9, " s", -1);
        st.section(T.t("App"));
        isolaToggle(st, SectionIcons.PLAY, T.t("Musica anche nella sua app"), T.t("Mostra l'isola pure mentre guardi il lettore che sta suonando"), "isolaSelf", true);
        isolaApps(st, T.t("Non mostrare nulla di queste app"), Isola.MUTE, T.t(" app ignorate"));
        isolaApps(st, T.t("Nascondi l'isola in queste app"), Isola.SKIP, T.t(" app escluse"));
    }

    /** Togliere il riquadro di Android: con un accessorio abbinato, con un permesso di debug, oppure a mano. */
    private void isolaOnly() {
        boolean debug = HeadsUp.granted(this);
        if (debug || HeadsUp.linked(this)) {
            isolaOnlySet(!prefs.getBoolean(HeadsUp.PREF, false), debug);
            return;
        }
        List<String> names = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (HeadsUp.canLink()) {
            names.add(T.t("Con un tuo dispositivo Bluetooth (consigliato)"));
            acts.add(this::isolaLink);
        }
        names.add(T.t("Con il debug, solo dal telefono"));
        acts.add(() -> isolaGrant(false));
        names.add(T.t("Con il debug, da un computer"));
        acts.add(() -> isolaGrant(true));
        names.add(T.t("A mano, un avviso alla volta"));
        acts.add(this::isolaTwice);
        Sheet.list(this, th, T.t("Solo l'isola, senza il riquadro di Android"), names.toArray(new String[0]), -1, w -> acts.get(w).run());
    }

    private void isolaOnlySet(boolean on, boolean debug) {
        prefs.edit().putBoolean(HeadsUp.PREF, on).apply();
        if (!on) DotNotifications.bannersBack(prefs);
        Isola.sync();
        toast(!on ? T.t("Il riquadro di Android è tornato") : debug ? T.t("Ora gli avvisi compaiono solo nell'isola") : T.t("Fatto: ogni tipo di avviso mostra il riquadro un'ultima volta"));
        showSettings();
    }

    private void isolaLink() {
        Sheet.confirm(this, th, T.t("Con un tuo dispositivo Bluetooth"), T.t("Android lascia cambiare gli avvisi delle altre app solo a chi è abbinato a un accessorio. Scegli un dispositivo già associato al telefono, per esempio le cuffie: You Launcher non lo usa e non lo collega.\n\nOgni tipo di avviso mostra il riquadro un'ultima volta, poi compare solo nell'isola. Suoni e tendina restano uguali. Chiamate e sveglie non cambiano.\n\nIn orizzontale e a schermo intero, dove l'isola non c'è, questi avvisi si sentono ma non si vedono. Spegnendo la voce torna tutto com'era."), T.t("Scegli il dispositivo"), () -> {
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
            else isolaDevice();
        });
    }

    @android.annotation.SuppressLint("MissingPermission") // chiesto appena prima
    private void isolaDevice() {
        List<String> names = new ArrayList<>(), macs = new ArrayList<>();
        try {
            android.bluetooth.BluetoothManager bm = (android.bluetooth.BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            if (bm == null || bm.getAdapter() == null || !bm.getAdapter().isEnabled()) {
                toast(T.t("Accendi il Bluetooth e riprova"));
                return;
            }
            for (android.bluetooth.BluetoothDevice d : bm.getAdapter().getBondedDevices()) {
                names.add(d.getName() == null ? d.getAddress() : d.getName());
                macs.add(d.getAddress());
            }
        } catch (RuntimeException e) {
            toast(T.t("Serve il permesso per i dispositivi vicini"));
            return;
        }
        if (names.isEmpty()) {
            toast(T.t("Nessun dispositivo associato: collegane prima uno dalle impostazioni Bluetooth"));
            return;
        }
        Sheet.list(this, th, T.t("Scegli il dispositivo"), names.toArray(new String[0]), -1, w ->
                HeadsUp.link(this, macs.get(w), REQ_LINK, () -> isolaOnlySet(true, false), () -> toast(T.t("Abbinamento non riuscito"))));
    }

    private void isolaTwice() {
        final Map<String, Intent> l = HeadsUp.twice();
        if (l.isEmpty()) {
            Sheet.info(this, th, T.t("A mano, un avviso alla volta"), T.t("Qui compaiono gli avvisi arrivati con il riquadro di Android. Ora non ce ne sono: torna dopo averne ricevuto uno."));
            return;
        }
        final String[] names = l.keySet().toArray(new String[0]);
        Sheet.list(this, th, T.t("Tocca un avviso e spegni \"Visualizza sullo schermo\""), names, -1, w -> {
            try {
                startActivity(new Intent(l.get(names[w])).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception e) {
                toast(T.t("Impossibile aprire le impostazioni"));
            }
        });
    }

    private void isolaGrant(boolean pc) {
        final String cmd = (pc ? "adb shell " : "") + HeadsUp.command(this);
        String how = pc ? T.t("1. Sul telefono attiva Opzioni sviluppatore e Debug USB.\n2. Collega il telefono al computer, dove serve ADB di Google.\n3. Sul computer scrivi il comando qui sotto.\n4. Spegni il Debug USB: non serve più.")
                : T.t("1. Installa aShell You, gratuita e open source, da F-Droid o GitHub. Se usi già Shizuku, va bene anche con quello.\n2. Con il Wi-Fi acceso, attiva Opzioni sviluppatore e Debug wireless.\n3. In aShell You scegli il debug wireless e associa questo telefono con il codice.\n4. Incolla ed esegui il comando qui sotto.\n5. Spegni il Debug wireless: non serve più, e puoi togliere aShell You.");
        Sheet.confirm(this, th, pc ? T.t("Con il debug, da un computer") : T.t("Con il debug, solo dal telefono"), T.t("Si fa una volta sola e resta anche dopo riavvii e aggiornamenti.") + "\n\n" + how + "\n\n"
                + cmd + T.t("\n\nPoi torna qui e tocca di nuovo la voce. Prima di disinstallare You Launcher spegnila, altrimenti il riquadro resta spento."), T.t("Copia il comando"), () -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("You Launcher", cmd));
            toast(T.t("Comando copiato"));
        });
    }

    private void isolaGest(SettingsScreen st) {
        boolean side = prefs.getInt("isolaSide", 0) == 1; // la scelta della 1.0.58
        st.section(T.t("Quando mostra qualcosa"));
        isolaAct(st, T.t("Tocco"), "isoTap", "open", IsolaActs.ON);
        isolaAct(st, T.t("Doppio tocco"), "isoDouble", "none", IsolaActs.ON);
        isolaAct(st, T.t("Pressione lunga"), "isoHold", "app", IsolaActs.ON);
        isolaAct(st, T.t("Tira in giù"), "isoDown", "open", IsolaActs.ON);
        isolaAct(st, T.t("Tira in su"), "isoUp", "none", IsolaActs.ON);
        isolaAct(st, T.t("Verso sinistra"), "isoLeft", "away", IsolaActs.ON);
        isolaAct(st, T.t("Verso destra"), "isoRight", "away", IsolaActs.ON);
        st.section(T.t("Quando c'è la musica"));
        isolaAct(st, T.t("Musica, verso sinistra"), "isoMLeft", side ? "next" : "away", IsolaActs.ON);
        isolaAct(st, T.t("Musica, verso destra"), "isoMRight", side ? "prev" : "away", IsolaActs.ON);
        st.section(prefs.getBoolean(IsolaBar.PREF, false) ? T.t("Sulla fotocamera nelle app, e sulla barra della home") : T.t("Sulla fotocamera, quando è vuota"));
        isolaAct(st, T.t("Tocco sulla fotocamera"), "isoETap", "tools", IsolaActs.EMPTY);
        isolaAct(st, T.t("Doppio tocco sulla fotocamera"), "isoEDouble", "none", IsolaActs.EMPTY);
        isolaAct(st, T.t("Pressione lunga sulla fotocamera"), "isoEHold", "none", IsolaActs.EMPTY);
        isolaAct(st, T.t("Dalla fotocamera verso sinistra"), "isoELeft", "none", IsolaActs.EMPTY);
        isolaAct(st, T.t("Dalla fotocamera verso destra"), "isoERight", "none", IsolaActs.EMPTY);
        st.note(T.t("Con un doppio tocco scelto, il tocco singolo aspetta un attimo prima di partire. Tirando in giù dalla fotocamera vuota si apre la tendina di Android."));
    }

    private void isolaTools(SettingsScreen st) {
        st.section(T.t("Pannello"));
        if (Isola.on()) st.row(SectionIcons.PLAY, T.t("Apri il pannello"), T.t("Si apre anche toccando la fotocamera"), Isola::tools);
        st.row(SectionIcons.PAGES, T.t("Pagine"), isolaNames("isolaPages", IsolaActs.PAGES), () -> isolaOrder(T.t("Pagine"), "isolaPages", IsolaActs.PAGES, IsolaActs.ALL_PAGES, 7));
        st.row(SectionIcons.SLIDERS, T.t("Tasti"), isolaNames("isolaBtns", IsolaActs.BTNS), () -> isolaOrder(T.t("Tasti"), "isolaBtns", IsolaActs.BTNS, IsolaActs.ALL_BTNS, 5));
        final List<String> apps = IsolaActs.split(prefs.getString("isolaApps", ""));
        st.row(SectionIcons.GRID, T.t("Le tue app"), apps.isEmpty() ? T.t("Nessuna: scegline fino a otto") : apps.size() + T.t(" app scelte"), () ->
                pickApps(T.t("Le tue app"), new HashSet<>(apps), sel -> {
                    List<String> out = new ArrayList<>(apps); // chi c'era già resta al suo posto
                    out.retainAll(sel);
                    for (String x : sel) if (!out.contains(x) && out.size() < 8) out.add(x);
                    List<String> pages = IsolaActs.split(prefs.getString("isolaPages", IsolaActs.PAGES));
                    if (!out.isEmpty() && !pages.contains("apps")) pages.add("apps"); // sceglierle senza vederle non avrebbe senso
                    prefs.edit().putString("isolaApps", String.join(",", out)).putString("isolaPages", String.join(",", pages)).apply();
                    Isola.sync();
                    showSettings();
                }));
        st.note(T.t("Le pagine si scorrono di lato o toccando i simboli in basso. Volume regola musica, suoneria e sveglia."));
    }

    /** Le misure della barra restano chiuse finché non servono. */
    private boolean isolaMore;

    private void isolaBar(SettingsScreen st) {
        final boolean on = prefs.getBoolean(IsolaBar.PREF, false);
        st.section(T.t("Schermata home"));
        st.toggle(SectionIcons.STATUS, T.t("Barra sulla home"), T.t("La barra di Android si nasconde e l'isola resta sempre visibile. Nelle altre app torna tutto normale"), on, v -> {
            prefs.edit().putBoolean(IsolaBar.PREF, v).apply();
            Isola.sync();
            showSettings();
            if (v) isolaNeeds();
        });
        if (!on) return;
        final int form = prefs.getInt("isolaBarShape", 0), fill = prefs.getInt("isolaBarFill", IsolaBar.FILL);
        final List<String> in = new ArrayList<>(Arrays.asList(IsolaActs.list(prefs, IsolaBar.LEFT, IsolaBar.ON_LEFT)));
        in.addAll(Arrays.asList(IsolaActs.list(prefs, IsolaBar.RIGHT, IsolaBar.ON_RIGHT)));
        st.row(SectionIcons.PALETTE, T.t("Stili della barra"), T.t("Sette aspetti da provare: gli elementi scelti restano"), this::isolaBarStyles);

        st.section(T.t("Cosa contiene"));
        st.row(SectionIcons.ROWS, T.t("A sinistra della fotocamera"), isolaNames(IsolaBar.LEFT, IsolaBar.ON_LEFT), () -> isolaOrder(T.t("A sinistra della fotocamera"), IsolaBar.LEFT, IsolaBar.ON_LEFT, IsolaBar.ALL, 4));
        st.row(SectionIcons.ROWS, T.t("A destra della fotocamera"), isolaNames(IsolaBar.RIGHT, IsolaBar.ON_RIGHT), () -> isolaOrder(T.t("A destra della fotocamera"), IsolaBar.RIGHT, IsolaBar.ON_RIGHT, IsolaBar.ALL, 4));
        st.note(T.t("Se qualcosa non ci sta, sparisce prima ciò che è più vicino alla fotocamera."));

        st.section(T.t("Come si mostrano"));
        if (in.contains("time")) isolaPick(st, SectionIcons.TIMER, T.t("Orologio"), "isolaBarClock", 0, new String[]{T.t("Come gli altri testi"), T.t("Grande")});
        if (in.contains("weather")) isolaPick(st, SectionIcons.DROP, T.t("Meteo"), "isolaBarSky", 0, new String[]{T.t("Simbolo e gradi"), T.t("Solo i gradi"), T.t("Solo il simbolo")});
        if (in.contains("notes")) {
            isolaPick(st, Draw.BELL, T.t("Notifiche"), "isolaBarNotes", 0, new String[]{T.t("Icone delle app"), T.t("Quante sono"), T.t("Un punto")});
            if (prefs.getInt("isolaBarNotes", 0) == 0) isolaSlide(st, Draw.BELL, T.t("Quante icone al massimo"), "isolaBarIcons", 1, 5, IsolaBar.ICONI, "", IsolaPreview.HOME);
        }
        if (in.contains("batt")) isolaPick(st, SectionIcons.BATTERY, T.t("Batteria"), "isolaBarBatt", 0, new String[]{T.t("Pastiglia con il numero"), T.t("Solo la percentuale"), T.t("Solo il disegno"), T.t("Anello")});
        if (fill == 1) isolaPick(st, SectionIcons.FONT, T.t("Carattere"), "isolaBarFont", prefs.getInt("isolaBarOwn", 0), new String[]{T.t("Quello dei widget"), T.t("Quello del launcher")});
        else st.toggle(SectionIcons.PALETTE, T.t("Elementi nel colore degli accenti"), T.t("Tutti dello stesso colore, invece che chiari o scuri"), prefs.getBoolean("isolaBarTint", false), v -> {
            prefs.edit().putBoolean("isolaBarTint", v).apply();
            isolaChanged(false);
        });

        st.section(T.t("Forma e fondo"));
        isolaPick(st, SectionIcons.RESIZE, T.t("Forma"), "isolaBarShape", 0, new String[]{T.t("Fascia attaccata al bordo"), T.t("Pillola, larga quanto serve"), T.t("Pillola, larga quanto lo schermo")});
        final int[] fills = form == 0 ? new int[]{0, 1, 2, 3} : new int[]{0, 1, 3};
        final String[] names = {T.t("Come l'isola"), T.t("Come i widget"), T.t("Sfumato verso lo sfondo"), T.t("Nessuno, solo gli elementi")};
        String[] some = new String[fills.length];
        int at = 0;
        for (int i = 0; i < fills.length; i++) {
            some[i] = names[fills[i]];
            if (fills[i] == fill) at = i;
        }
        final int pick = at;
        st.row(SectionIcons.DROP, T.t("Fondo"), some[at], () -> Sheet.list(this, th, T.t("Fondo"), some, pick, w -> isolaPut("isolaBarFill", fills[w])));
        if (fill == 1) {
            isolaPick(st, SectionIcons.PALETTE, T.t("Colore"), "isolaBarOwn", 0, new String[]{T.t("Quello dei widget che hai sulla home"), T.t("Quello del tema, più spento")});
            isolaSlide(st, SectionIcons.DROP, T.t("Più scura o più chiara"), "isolaBarShade", -20, 20, 0, "", IsolaPreview.HOME);
        }
        if (form == 0 && prefs.getInt("isolaHead", 0) == 0) isolaPick(st, SectionIcons.PANEL, T.t("Quando si apre"), "isolaBarOpen", 0, new String[]{T.t("Si allunga verso il basso"), T.t("Si stacca e diventa un riquadro")});
        if (!isolaMore) st.row(SectionIcons.SLIDERS, T.t("Misure precise"), T.t("Grandezza, spazi, curva e distanza dai lati"), () -> {
            isolaMore = true;
            showSettings();
        });
        else {
            isolaSlide(st, SectionIcons.FONT, T.t("Grandezza degli elementi"), "isolaBarText", 85, 130, 100, "%", IsolaPreview.HOME);
            isolaSlide(st, SectionIcons.RESIZE, T.t("Spazio tra gli elementi"), "isolaBarGap", 5, 20, 9, " dp", IsolaPreview.HOME);
        }
        if (form == 0 && isolaMore) {
            isolaSlide(st, SectionIcons.RESIZE, T.t("Spazio sotto"), "isolaBarTall", -4, 24, IsolaBar.TALL, " dp", IsolaPreview.HOME);
            if (fill < 2) isolaSlide(st, SectionIcons.RESIZE, T.t("Curva degli angoli"), "isolaBarCurve", 0, 160, IsolaBar.CURVE, "%", IsolaPreview.HOME);
            isolaSlide(st, SectionIcons.RESIZE, T.t("Distanza dai lati"), "isolaBarEdge", 0, 40, IsolaBar.EDGE, " dp", IsolaPreview.HOME);
        }

        st.section(T.t("Toccando"));
        isolaAct(st, T.t("Ora, data, eventi e sveglia"), "isoBTime", "today", IsolaActs.EMPTY);
        isolaAct(st, T.t("Tocco sul meteo"), "isoBWeather", "weather", IsolaActs.EMPTY);
        isolaAct(st, T.t("Tocco sulle notifiche"), "isoBNotes", "inbox", IsolaActs.EMPTY);
        isolaAct(st, T.t("Rete, batteria e suoneria"), "isoBStatus", "today", IsolaActs.EMPTY);
        isolaAct(st, T.t("Dove non c'è niente"), "isoBRest", prefs.getString("isoETap", "tools").equals("tools") ? "today" : prefs.getString("isoETap", "tools"), IsolaActs.EMPTY);
        isolaAct(st, T.t("Tirando in giù"), "isoBDown", "shade", IsolaActs.EMPTY);
        st.note(T.t("Valgono anche con musica, timer o chiamate: toccando il resto si apre ciò che è in corso. Doppio tocco e pressione lunga si scelgono in Gesti dell'isola."));
    }

    private void isolaBarStyles() {
        final String[] names = {T.t("Come i widget"), T.t("Come l'isola"), T.t("Sfumata"), T.t("Solo gli elementi"), T.t("Fascia alta"), T.t("Minima"), T.t("Pillola")};
        final Object[][] sets = {{}, {"isolaBarFill", 0, "isolaBarTall", 5, "isolaBarCurve", 100, "isolaBarEdge", 12, "isolaBarIcons", 3}, {"isolaBarFill", 2, "isolaBarTall", 5}, {"isolaBarFill", 3, "isolaBarBatt", 1},
                {"isolaBarTall", 20, "isolaBarText", 112, "isolaBarClock", 1}, {"isolaBarTall", 0, "isolaBarText", 92, "isolaBarNotes", 2, "isolaBarBatt", 3, "isolaBarSky", 1, "isolaBarCurve", 60},
                {"isolaBarShape", 1}};
        int on = -1;
        for (int i = 0; i < sets.length; i++) if (isolaIs(IsolaBar.KEYS, sets[i])) on = i;
        final int now = on;
        List<String> all = new ArrayList<>(Arrays.asList(names));
        if (prefs.contains("isolaBarUndo")) all.add(T.t("Torna a com'era prima"));
        Sheet.list(this, th, T.t("Stili della barra"), all.toArray(new String[0]), on < 0 ? all.size() : on, w -> {
            if (w == names.length) isolaBack(IsolaBar.KEYS, prefs.getString("isolaBarUndo", "{}"), "isolaBarUndo", false);
            else if (w != now) isolaWear(IsolaBar.KEYS, sets[w], "isolaBarUndo", false);
        });
    }

    /** Le scelte di adesso tra quelle in keys, da rimettere dopo. */
    private String isolaNow(String[] keys) {
        JSONObject o = new JSONObject();
        Map<String, ?> all = prefs.getAll();
        try {
            for (String k : keys) if (all.get(k) != null) o.put(k, all.get(k));
        } catch (org.json.JSONException ignored) {
        }
        return o.toString();
    }

    /** L'aspetto è proprio quello di uno stile pronto: set = nome, valore, nome, valore… (il resto di partenza). */
    private boolean isolaIs(String[] keys, Object[] set) {
        Map<String, ?> all = prefs.getAll();
        for (String k : keys) {
            int i = Arrays.asList(set).indexOf(k);
            if (!java.util.Objects.equals(all.get(k), i < 0 ? null : set[i + 1])) return false;
        }
        return true;
    }

    private void isolaWear(String[] keys, Object[] set, String undo, boolean demo) {
        JSONObject o = new JSONObject();
        try {
            for (int k = 0; k < set.length; k += 2) o.put((String) set[k], set[k + 1]);
        } catch (org.json.JSONException ignored) {
        }
        isolaBack(keys, o.toString(), undo, demo);
    }

    /** Mette le scelte salvate in json; quelle di adesso finiscono in undo, così si può sempre tornare indietro. */
    private void isolaBack(String[] keys, String json, String undo, boolean demo) {
        JSONObject o;
        try {
            o = new JSONObject(json);
        } catch (org.json.JSONException ignored) {
            return;
        }
        SharedPreferences.Editor e = prefs.edit().putString(undo, isolaNow(keys));
        if (keys == IsolaView.Look.KEYS) e.remove("isolaWide");
        for (String k : keys) {
            Object x = o.opt(k);
            if (x instanceof Boolean) e.putBoolean(k, (Boolean) x);
            else if (x instanceof Number) e.putInt(k, ((Number) x).intValue());
            else e.remove(k);
        }
        e.apply();
        isolaChanged(demo);
    }

    private String isolaNames(String key, String def) {
        StringBuilder b = new StringBuilder();
        for (String x : IsolaActs.list(prefs, key, def)) b.append(b.length() == 0 ? "" : ", ").append(IsolaActs.name(x));
        return b.toString();
    }

    private void isolaAct(SettingsScreen st, String title, String key, String def, String[] ids) {
        final String now = prefs.getString(key, def);
        final List<String> l = new ArrayList<>(Arrays.asList(ids));
        String[] names = new String[l.size() + 1];
        for (int i = 0; i < l.size(); i++) names[i] = IsolaActs.name(l.get(i));
        names[l.size()] = T.t("Apri un'app…");
        boolean app = now.startsWith("app:");
        st.row(SectionIcons.SWIPE_UP, title, app ? T.t("Apre ") + ShadeNote.label(this, now.substring(4)) : IsolaActs.name(now), () ->
                Sheet.list(this, th, title, names, app ? l.size() : Math.max(0, l.indexOf(now)), w -> {
                    if (w < l.size()) {
                        prefs.edit().putString(key, l.get(w)).apply();
                        Isola.sync();
                        showSettings();
                    } else pickApps(title, app ? new HashSet<>(Collections.singleton(now.substring(4))) : new HashSet<>(), sel -> {
                        String pick = "";
                        for (String x : sel) if (pick.isEmpty() || !now.equals("app:" + x)) pick = x; // se ne sceglie più d'una vale la nuova
                        if (!pick.isEmpty()) prefs.edit().putString(key, "app:" + pick).apply();
                        Isola.sync();
                        showSettings();
                    });
                }));
    }

    private void isolaOrder(String title, String key, String def, String[] ids, int max) {
        final List<String> sel = new ArrayList<>(Arrays.asList(IsolaActs.list(prefs, key, def)));
        orderSheet(title, T.t("Il numero è la posizione: tocca per togliere, tocca di nuovo per mettere in fondo. Al massimo ") + max + ".", ids, IsolaActs::name, sel, max, () -> {
            prefs.edit().putString(key, sel.isEmpty() ? def : String.join(",", sel)).apply();
            Isola.sync();
            showSettings();
        });
    }

    /** Elenco in cui il numero è la posizione: si tocca nell'ordine voluto. sel cambia a ogni tocco; done alla chiusura. */
    private void orderSheet(String title, String help, String[] ids, java.util.function.Function<String, String> name, List<String> sel, int max, Runnable done) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView hint = isolaText(help, 13);
        hint.setTextColor(th.sub);
        hint.setPadding(px(14), 0, px(14), px(8));
        list.addView(hint);
        final List<Runnable> paints = new ArrayList<>();
        for (final String id : ids) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(14), px(10), px(14), px(10));
            row.addView(isolaText(name.apply(id), 15), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView num = isolaText("", 13);
            num.setGravity(Gravity.CENTER);
            num.setTypeface(th.labelFace);
            row.addView(num, new LinearLayout.LayoutParams(px(30), px(30)));
            paints.add(() -> {
                int i = sel.indexOf(id);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                if (i >= 0) g.setColor(th.accent);
                else g.setStroke(px(2), Theme.alpha(th.onTile, 0.35f));
                num.setBackground(g);
                num.setTextColor(th.onAccent);
                num.setText(i >= 0 ? String.valueOf(i + 1) : "");
                row.setContentDescription(name.apply(id) + (i >= 0 ? ", " + (i + 1) : T.t(", spento")));
            });
            row.setOnClickListener(v -> {
                if (!sel.remove(id) && sel.size() < max) sel.add(id);
                for (Runnable x : paints) x.run();
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            });
            list.addView(row);
        }
        for (Runnable x : paints) x.run();
        Sheet.custom(this, th, title, list).setOnDismissListener(x -> done.run());
    }

    /** show = forma dell'anteprima che fa vedere il cambiamento, -1 per nessuna. */
    private void isolaSlide(SettingsScreen st, String[] icon, String title, String key, int min, int max, int def, String unit, int show) {
        int old = key.equals("isolaSec") ? Isola.seconds(prefs) : key.equals("isolaOpenW") ? IsolaView.Look.of(prefs).wide : prefs.getInt(key, def);
        st.slider(icon, title, min, max, def, old, unit, (v, end) -> {
            prefs.edit().putInt(key, v).apply();
            if (isolaView != null && show >= 0) isolaView.show(show);
            if (!end) return;
            Isola.sync(); // quella vera si rifà solo alla fine
            if (key.equals("isolaSpeed") || key.equals("isolaBounce")) Isola.demo();
        });
    }

    private void isolaPut(String key, int v) {
        prefs.edit().putInt(key, v).apply();
        isolaChanged(false);
    }

    private void isolaChanged(boolean demo) {
        Isola.sync();
        showSettings();
        if (demo) Isola.demo();
    }

    private void isolaReport() {
        final String log = Isola.report();
        TextView v = new TextView(this);
        v.setText(log);
        v.setTextColor(th.sub);
        v.setTypeface(th.bodyFace);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        v.setPadding(px(4), px(4), px(4), px(4));
        TextView copy = pillButton(T.t("Copia"));
        copy.setOnClickListener(x -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("You Launcher", log));
            toast(T.t("Diagnosi copiata: contiene nomi di app, non testi né titoli"));
        });
        Sheet.custom(this, th, T.t("Diagnosi dell'isola"), copy, px(48), v);
    }

    private void isolaToggle(SettingsScreen st, String[] icon, String title, String what, String key, boolean def) {
        st.toggle(icon, title, what, prefs.getBoolean(key, def), v -> {
            prefs.edit().putBoolean(key, v).apply();
            Isola.sync();
            if (isolaView != null) isolaView.update();
        });
    }

    private void isolaApps(SettingsScreen st, String title, String key, String count) {
        final Set<String> set = new HashSet<>(prefs.getStringSet(key, new HashSet<>()));
        st.row(SectionIcons.BLOCK, title, set.isEmpty() ? T.t("Nessuna") : set.size() + count, () -> pickApps(title, set, sel -> {
            prefs.edit().putStringSet(key, new HashSet<>(sel)).apply();
            Isola.sync();
            showSettings();
        }));
    }

    private void isolaPick(SettingsScreen st, String[] icon, String title, String key, int def, String[] names) {
        final int v = Math.max(0, Math.min(names.length - 1, prefs.getInt(key, def)));
        st.row(icon, title, names[v], () -> Sheet.list(this, th, title, names, v, w -> {
            prefs.edit().putInt(key, w).apply();
            Isola.sync();
            showSettings();
        }));
    }

    private void isolaNeeds() {
        if (!DotAccessibility.active()) askAccessibility(T.t("Isola attorno alla fotocamera"),
                T.t("Per stare sopra alle altre app serve il servizio \"Gesti di You Launcher\" in Accessibilità: è l'unico modo che Android concede. ")
                        + T.t("Non legge lo schermo e non raccoglie dati.\n\n"));
        else if (!DotNotifications.active()) askNotificationAccess();
    }

    /** Righe con un segno di spunta: si tocca per accendere o spegnere. */
    private void isolaWhat() {
        final String[] names = {T.t("Chiamate"), T.t("Navigazione"), T.t("Timer e cronometro"), T.t("Torcia"), T.t("Download e avanzamenti"), T.t("Musica"), T.t("Notifiche"), T.t("Ricarica e batteria scarica"), T.t("Cambio di suoneria"), T.t("Cuffie e casse"), T.t("Wi-Fi e VPN"), T.t("Dispositivi USB"), T.t("Strumenti rapidi toccando la fotocamera")};
        final Set<String> off = new HashSet<>(prefs.getStringSet(Isola.OFF, new HashSet<>()));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; i++) {
            final String id = Isola.ids().get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(14), px(11), px(14), px(11));
            row.addView(isolaText(names[i], 15), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final View dot = new View(this);
            row.addView(dot, new LinearLayout.LayoutParams(px(24), px(24)));
            final Runnable paint = () -> {
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                if (!off.contains(id)) g.setColor(th.accent);
                else g.setStroke(px(2), Theme.alpha(th.onTile, 0.35f));
                dot.setBackground(g);
                row.setContentDescription(names[Isola.ids().indexOf(id)] + (off.contains(id) ? T.t(", spento") : T.t(", acceso")));
            };
            paint.run();
            row.setOnClickListener(v -> {
                if (!off.remove(id)) off.add(id);
                paint.run();
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                prefs.edit().putStringSet(Isola.OFF, new HashSet<>(off)).apply();
                Isola.sync();
            });
            list.addView(row);
        }
        Sheet.custom(this, th, T.t("Cosa mostrare"), list);
    }

    /** Pulsante pieno del colore d'accento, per l'azione principale di un pannello. */
    private TextView pillButton(String s) {
        TextView t = isolaText(s, 15);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(th.onAccent);
        t.setTypeface(th.labelFace);
        GradientDrawable g = new GradientDrawable();
        g.setColor(th.accent);
        g.setCornerRadius(px(24));
        t.setBackground(g);
        return t;
    }

    private TextView isolaText(String s, float sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(th.onTile);
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return t;
    }

    /** Meno e più per posizione e misura; l'isola resta visibile mentre si regola. */
    private void isolaAlign() {
        final String[] names = {T.t("Destra e sinistra"), T.t("Su e giù"), T.t("Misura")}, keys = {"isolaX", "isolaY", "isolaSize"};
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 3; i++) {
            final String key = keys[i];
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(14), px(6), px(14), px(6));
            row.addView(isolaText(names[i], 15), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView val = isolaText(String.valueOf(prefs.getInt(key, 0)), 15);
            val.setGravity(Gravity.CENTER);
            for (int step = -1; step <= 1; step += 2) {
                final int d = step;
                TextView b = isolaText(d < 0 ? "−" : "+", 22);
                b.setGravity(Gravity.CENTER);
                b.setContentDescription(names[i] + (d < 0 ? T.t(", meno") : T.t(", più")));
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(px(22));
                g.setColor(th.surfaceHigh);
                b.setBackground(g);
                b.setOnClickListener(v -> {
                    int n = Math.max(-24, Math.min(24, prefs.getInt(key, 0) + d));
                    prefs.edit().putInt(key, n).apply();
                    val.setText(String.valueOf(n));
                    Isola.sync();
                    Isola.demo();
                });
                row.addView(b, new LinearLayout.LayoutParams(px(44), px(44)));
                if (d < 0) row.addView(val, new LinearLayout.LayoutParams(px(48), ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            list.addView(row);
        }
        Sheet.custom(this, th, T.t("Allinea alla fotocamera"), list);
        Isola.demo();
    }

    // ---------- tendina di You Launcher ----------

    private void settingsShade(SettingsScreen st) {
        final boolean on = prefs.getBoolean(Shade.PREF, false);
        st.section(T.t("Tendina"));
        st.toggle(SectionIcons.STATUS, T.t("Tendina di You Launcher"),
                T.t("Notifiche e controlli nel tuo stile, sopra a tutte le app al posto di quelli di Android"), on, v -> {
                    prefs.edit().putBoolean(Shade.PREF, v).apply();
                    Shade.sync();
                    showSettings();
                    if (v) shadeNeeds();
                });
        if (!on) return;
        if (!DotAccessibility.active()) st.row(SectionIcons.A11Y, T.t("Manca il servizio di accessibilità"), T.t("Senza, resta la tendina di Android: tocca per attivarlo"), this::shadeNeeds);
        else if (!DotNotifications.active()) st.row(Draw.BELL, T.t("Manca l'accesso alle notifiche"), T.t("Senza, la tendina mostra solo i controlli: tocca per attivarlo"), this::askNotificationAccess);
        if (!Settings.System.canWrite(this)) st.row(Draw.SUN, T.t("Luminosità e rotazione"), T.t("Serve il permesso di modificare le impostazioni di sistema: tocca per darlo"),
                () -> ShadeTiles.start(this, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName()))));
        if (Shade.ready()) st.row(SectionIcons.PLAY, T.t("Prova la tendina"), T.t("La apre adesso"), () -> Shade.show(1));
        final String[] split = {T.t("Tutto insieme"), T.t("Divisa: notifiche a sinistra, controlli a destra")};
        final int sp = Math.max(0, Math.min(1, prefs.getInt("shadeSplit", 0)));
        st.row(SectionIcons.PANEL, T.t("Notifiche e controlli"), split[sp], () -> Sheet.list(this, th, T.t("Notifiche e controlli"), split, sp, w -> {
            prefs.edit().putInt("shadeSplit", w).apply();
            showSettings();
        }));
        final String[] dims = {T.t("Leggero: si vede lo sfondo sfocato"), T.t("Medio"), T.t("Pieno: il più leggibile")};
        final int dm = Math.max(0, Math.min(2, prefs.getInt("shadeDim", 1)));
        st.row(SectionIcons.DROP, T.t("Fondo della tendina"), dims[dm], () -> Sheet.list(this, th, T.t("Fondo della tendina"), dims, dm, w -> {
            prefs.edit().putInt("shadeDim", w).apply();
            showSettings();
        }));
        st.row(SectionIcons.SLIDERS, T.t("Controlli mostrati"), ShadeTiles.chosen(prefs).size() + T.t(" controlli, nell'ordine che vuoi"), this::chooseTiles);
        final Set<String> skip = new HashSet<>(prefs.getStringSet(Shade.SKIP, new HashSet<>()));
        st.row(SectionIcons.BLOCK, T.t("App con la tendina di Android"), skip.isEmpty() ? T.t("Nessuna: aggiungi banca e pagamenti se danno problemi")
                : skip.size() + T.t(" app escluse"), () -> pickApps(T.t("App con la tendina di Android"), skip, sel -> {
            prefs.edit().putStringSet(Shade.SKIP, new HashSet<>(sel)).apply();
            Shade.sync();
            showSettings();
        }));
        if (DotAccessibility.active()) st.row(SectionIcons.LOCK, T.t("Spegni il servizio"), T.t("Se un'app di banca non si apre finché è attivo"), () ->
                Sheet.confirm(this, th, T.t("Spegni il servizio"), T.t("Si spengono la tendina, il blocco con doppio tocco e gli altri gesti di sistema. Per riaccenderli servirà di nuovo Impostazioni → Accessibilità → \"Gesti di You Launcher\"."),
                        T.t("Spegni"), () -> {
                            DotAccessibility.turnOff();
                            ui.postDelayed(this::showSettings, 400);
                        }));
        st.note(T.t("Dal bordo in alto la tendina scende da sola: Android si riprende il dito dopo pochi millimetri. Dalla home invece segue il dito. Sulla schermata di blocco, in orizzontale e a schermo intero resta quella di Android."));
    }

    private void shadeNeeds() {
        if (!DotAccessibility.active()) askAccessibility(T.t("Tendina di You Launcher"),
                T.t("Per stare sopra alle altre app serve il servizio \"Gesti di You Launcher\" in Accessibilità: è l'unico modo che Android concede. ")
                        + T.t("Non legge lo schermo e non raccoglie dati.\n\n"));
        else if (!DotNotifications.active()) askNotificationAccess();
    }

    /** Controlli della tendina: si toccano nell'ordine in cui devono comparire. */
    private void chooseTiles() {
        final List<String> sel = ShadeTiles.ids(prefs);
        Map<String, String> names = new java.util.LinkedHashMap<>();
        for (ShadeTiles.Tile x : ShadeTiles.ALL) names.put(x.id, x.opens ? x.name + T.t(" (apre Android)") : x.name);
        orderSheet(T.t("Controlli mostrati"), T.t("Il numero è la posizione: tocca per togliere un controllo, toccalo di nuovo per metterlo in fondo. I primi quattro sono grandi."),
                names.keySet().toArray(new String[0]), names::get, sel, names.size(), () -> {
            prefs.edit().putString("shadeTiles", sel.isEmpty() ? ShadeTiles.DEFAULT : ShadeTiles.join(sel)).apply();
            showSettings();
        });
    }

    private void settingsSystem(SettingsScreen st) {
        st.section(T.t("Sistema"));
        String lang = prefs.getString("lang", "auto");
        st.row(SectionIcons.LANG, T.t("Lingua"), "it".equals(lang) ? "Italiano" : "en".equals(lang) ? "English"
                : T.t("Automatica (lingua del telefono)"), () -> {
            String[] vals = {"auto", "it", "en"};
            Sheet.list(this, th, T.t("Lingua"), new String[]{T.t("Automatica (lingua del telefono)"), "Italiano", "English"},
                    Arrays.asList(vals).indexOf(lang), w -> {
                        if (vals[w].equals(lang)) return;
                        prefs.edit().putString("lang", vals[w]).commit();
                        RestartActivity.restart(this);
                    });
        });
        st.row(SectionIcons.HOME, T.t("Launcher predefinito"), T.t("Scegli You Launcher come schermata Home"),
                this::requestDefaultLauncher);
        if (!prefs.getString("layoutBeforeFit", "").isEmpty()) {
            st.row(SectionIcons.PAGES, T.t("Ripristina la disposizione"),
                    T.t("Com'era prima che la home spostasse da sola i widget"), this::restoreBeforeFit);
        }
        st.row(SectionIcons.STAR, T.t("Configurazione guidata"), T.t("Rivedi lingua, stile, icone e permessi"), () -> {
            closeSettings();
            prefs.edit().putBoolean("onboarded", false).apply();
            showOnboarding(0);
        });
        st.section(T.t("Privacy"));
        st.row(SectionIcons.SHIELD, T.t("Trasparenza sull'IA"), T.t("Cosa viene inviato all'assistente e a chi"),
                () -> openSettingsPage(SP_AI));
        final boolean cloudAll = prefs.getBoolean(YouBackupAgent.PREF, true);
        st.row(Draw.CLOUD, T.t("Note e app nascoste nel backup Google"), cloudAll ? T.t("Salvate: le ritrovi se perdi o azzeri il telefono")
                : T.t("Non salvate: restano solo su questo telefono"), this::chooseCloud);
        st.section(T.t("Backup e condivisione"));
        final int nCopies = HomeCopies.list(this).size();
        st.row(SectionIcons.TIMER, T.t("Copie automatiche della home"), nCopies == 0 ? T.t("Una al giorno, le ultime sette")
                : nCopies + T.n(nCopies, " copia: tocca per tornare a quel giorno", " copie: tocca per tornare a un giorno"), this::chooseHomeCopy);
        st.row(SectionIcons.DOWNLOAD, T.t("Esporta la configurazione"), T.t("Home, cassetto, impostazioni (senza chiavi API)"),
                this::exportBackup);
        st.row(Draw.CLOUD, T.t("Importa una configurazione"), T.t("Da un file esportato in precedenza"), this::importBackup);
        st.row(SectionIcons.PEOPLE, T.t("Condividi il layout"), T.t("Solo aspetto e disposizione: niente note, posizione o app nascoste"),
                this::shareLayout);
        if (beforeShared().exists()) {
            st.row(SectionIcons.ARROW_DOWN, T.t("Torna al layout di prima"), T.t("Annulla l'ultimo layout ricevuto"),
                    this::restoreBeforeShared);
        }
    }

    /** Cosa finisce nel backup di Android sull'account Google: le due scelte, con quello che comporta ognuna. */
    private void chooseCloud() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(4), 0, px(4), px(8));
        final Dialog[] dlg = new Dialog[1];
        final boolean all = prefs.getBoolean(YouBackupAgent.PREF, true);
        cloudCard(box, dlg, true, all);
        cloudCard(box, dlg, false, !all);
        TextView t = new TextView(this);
        t.setText(T.t("Vale solo se il backup è attivo in Android (Impostazioni → Sistema → Backup) e dal prossimo backup in poi. Le chiavi API non vengono mai salvate."));
        t.setTextColor(th.sub);
        t.setTypeface(th.bodyFace);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setPadding(px(10), px(12), px(10), px(4));
        box.addView(t);
        dlg[0] = Sheet.custom(this, th, T.t("Note e app nascoste nel backup Google"), box);
    }

    private void cloudCard(LinearLayout box, Dialog[] dlg, boolean all, boolean on) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(px(18), px(16), px(18), px(16));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(24));
        g.setColor(0xFF000000 | (on ? th.secondaryContainer : th.surfaceHigh));
        if (on) g.setStroke(px(2), th.accent);
        c.setBackground(g);
        int fg = on ? th.onSecondaryContainer : th.onTile;
        String title = all ? T.t("Salva tutto") : T.t("Solo l'aspetto");
        String text = cloudText(all);
        TextView t = new TextView(this);
        t.setText(title + (on ? " · " + T.t("in uso") : ""));
        t.setTextColor(fg);
        t.setTypeface(Fonts.medium);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        c.addView(t);
        TextView d = new TextView(this);
        d.setText(text);
        d.setTextColor(on ? fg : th.sub);
        d.setTypeface(th.bodyFace);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        d.setPadding(0, px(6), 0, 0);
        c.addView(d);
        c.setOnClickListener(v -> {
            prefs.edit().putBoolean(YouBackupAgent.PREF, all).apply();
            if (dlg[0] != null) dlg[0].dismiss();
            refillSettings();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(8);
        box.addView(c, lp);
    }

    static String cloudText(boolean all) {
        return all ? T.t("Nel tuo account Google vanno anche note, attività, app nascoste e bloccate, limiti e città.\n\nPermette di ritrovare tutto se perdi, rompi o azzeri il telefono. In cambio una copia di questi dati esce dal telefono.")
                : T.t("Nel tuo account Google vanno solo home, dock, colori e gesti. Note, attività, app nascoste e bloccate, limiti e città restano qui.\n\nPermette di tenere privati quei dati. In cambio, se perdi o azzeri il telefono non si recuperano. Nel passaggio diretto da un telefono all'altro si copiano comunque.");
    }

    private void settingsInfo(SettingsScreen st) {
        st.section(T.t("Informazioni"));
        st.row(SectionIcons.INFO, T.t("Versione ") + versionName(), T.t("Tocca per cercare aggiornamenti"), () -> checkUpdate(true));
        int nCrash = CrashLog.count(CrashLog.read(this));
        st.row(SectionIcons.MORE, T.t("Segnala un problema"), nCrash == 0 ? T.t("Nessun errore registrato")
                : nCrash + T.n(nCrash, " errore registrato", " errori registrati"), this::reportProblem);
        st.row(SectionIcons.CODE, T.t("Codice sorgente"), "github.com/Rex11107/You_Launcher · GPL-3.0",
                () -> safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Rex11107/You_Launcher"))));
        st.note(T.t("Caratteri con licenza SIL Open Font License, simboli Material Symbols (Apache 2.0). Meteo: Open-Meteo. ")
                + T.t("Il launcher non ha server: nessun dato viene raccolto.") + "\n\n"
                + T.t("Progetto indipendente, non collegato a Google né ad altre aziende. Nomi e marchi citati sono dei rispettivi proprietari."));
    }

    /** Cosa parte verso l'IA, a quale indirizzo e cosa non parte mai. Solo da leggere. */
    private void aiTransparencyPage(SettingsScreen st) {
        String p = prefs.getString("aiProvider", "claude");
        if (!Arrays.asList(AiClient.PROVIDERS).contains(p)) p = "claude";
        String key = Vault.get(this, "aiKey_" + p);
        boolean api = "api".equals(prefs.getString("aiMode_" + p, "app")) && !key.isEmpty();
        String model = prefs.getString("aiModel_" + p, "");
        if (model.isEmpty()) model = AiClient.defaultModel(p);
        String url = AiClient.endpoint(p, model, prefs.getString("aiBase_" + p, ""));

        st.section(T.t("Servizio scelto"));
        st.info(SectionIcons.CHAT, AiClient.label(p), api ? T.t("Risposte nella pagina a sinistra, con la tua chiave API")
                : T.t("La domanda si apre nell'app o nel sito del servizio"));
        if (api) {
            st.info(SectionIcons.GLOBE, T.t("Indirizzo"), url.isEmpty() ? T.t("da impostare") : url);
            st.info(SectionIcons.CHIP, T.t("Modello"), model);
        }

        st.section(T.t("Cosa viene inviato"));
        if (api) {
            st.info(SectionIcons.CHAT, T.t("La tua domanda"),
                    T.t("Con le domande e le risposte precedenti della stessa conversazione. Si azzera cambiando servizio o cancellando la conversazione."));
            st.info(SectionIcons.BOOK, T.t("Un'istruzione fissa"), "«" + AiClient.SYSTEM.trim() + "»");
            st.info(SectionIcons.LOCK, T.t("La chiave API"), T.t("Nell'intestazione, solo a questo indirizzo e solo in https."));
        } else {
            st.info(SectionIcons.CHAT, T.t("Niente, dal launcher"),
                    T.t("La domanda viene passata all'app o al sito, preceduta da: «") + AiClient.PREFIX.trim()
                            + T.t("». Da lì in poi decide il servizio, con il tuo account."));
        }

        st.section(T.t("Cosa non viene mai inviato"));
        st.info(SectionIcons.SHIELD, T.t("Dati del telefono"),
                T.t("App installate, notifiche, posizione, contatti, calendario, note, attività, foto e tempo di utilizzo."));
        st.info(SectionIcons.LOCK, T.t("Dove sta la chiave"), key.isEmpty() ? T.t("Nessuna chiave salvata.")
                : T.t("Solo su questo telefono. Esclusa dai backup e dai layout condivisi."));

        st.section(T.t("Ultima richiesta"));
        if (AiClient.lastAt == 0) {
            st.info(SectionIcons.TIMER, T.t("Nessuna"), T.t("Da quando la home è stata avviata non è partita nessuna richiesta."));
        } else {
            st.info(SectionIcons.TIMER, hhmm(AiClient.lastAt), AiClient.lastMsgs + T.n(AiClient.lastMsgs, " messaggio", " messaggi")
                    + " · " + AiClient.lastChars + T.t(" caratteri") + " · " + AiClient.lastUrl);
        }
    }

    /** Pagina principale: la guida e le categorie, ognuna con un riepilogo dello stato. */
    private void settingsMain(SettingsScreen st) {
        st.colorful = true;
        st.section("");
        st.row(SectionIcons.BOOK, T.t("Guida"), T.t("Dove trovare ogni funzione, con scorciatoie"), this::showGuide);
        st.section("");
        String mode = prefs.getString("mode", "auto");
        int accC = prefs.getInt("accentC", 0);
        st.row(SectionIcons.PALETTE, T.t("Aspetto e icone"), ("light".equals(mode) ? T.t("Chiaro") : "auto".equals(mode)
                ? T.t("Automatico") : T.t("Scuro")) + " · " + (accC == 0 ? T.t("colori dallo sfondo") : accentName(accC).toLowerCase(T.loc())),
                () -> openSettingsPage(SP_LOOK));
        st.row(SectionIcons.SWIPE_UP, T.t("Animazioni e gesti"), T.t("Pagine, menu, apertura delle app e gesti"),
                () -> openSettingsPage(SP_ANIM));
        st.row(SectionIcons.HOME, T.t("Home e dock"), TileGrid.COLS + T.t(" colonne") + " · "
                + (dockMax() == 0 ? T.t("dock nascosto") : arcMode() ? T.t("dock a carosello") : T.t("dock con ") + dockCap() + T.n(dockCap(), " app", " app")), () -> openSettingsPage(SP_HOME));
        st.row(SectionIcons.WIDGETS, T.t("Widget"), T.t("Aspetto, orologio, meteo e passi"), () -> openSettingsPage(SP_WIDGETS));
        int nh = hidden().size();
        st.row(SectionIcons.GRID, T.t("App"), (drawerFree() ? T.t("Ordine libero") : Freq.on ? T.t("Più usate prima") : T.t("Ordine alfabetico"))
                + (nh == 0 ? "" : " · " + nh + T.n(nh, " app nascosta", " app nascoste")), () -> openSettingsPage(SP_APPS));
        st.row(Draw.BELL, T.t("Notifiche"), DotNotifications.active() ? T.t("Pallini: ") + badgeSummary()
                : T.t("Accesso alle notifiche spento"), () -> openSettingsPage(SP_NOTIF));
        st.row(WidgetTile.HOURGLASS, T.t("Benessere digitale"), Usage.focusOn(prefs) ? T.t("Focus attivo")
                : T.t("Tempo di utilizzo, focus e limiti"), () -> openSettingsPage(SP_WELL));
        st.row(SectionIcons.GEAR, T.t("Sistema"), T.t("Lingua, launcher predefinito, backup e privacy"), () -> openSettingsPage(SP_SYSTEM));
        st.row(SectionIcons.INFO, T.t("Informazioni"), T.t("Versione ") + versionName(), () -> openSettingsPage(SP_INFO));
        st.colorful = false;
    }

    /** Colori di partenza della palette: 0 = dinamici dallo sfondo, gli altri come i "colori di base" di Android. */
    static final int[] ACCENTS = {0, 0xFFB3261E, 0xFFE8732A, 0xFFC9A227, 0xFF3F8F4F, 0xFF1F8A8A, 0xFF3D63C9,
            0xFF6750A4, 0xFFB0407A, 0xFF7A7A85};
    static final String[] ACCENT_NAMES = {T.t("Predefinito"), T.t("Rosso"), T.t("Arancio"), T.t("Ambra"), T.t("Verde"), T.t("Acqua"), T.t("Blu"),
            T.t("Viola"), T.t("Rosa"), T.t("Grigio")};

    private String accentName(int c) {
        if (c == Palette.ANDROID) return T.t("Quelli scelti da Android");
        for (int i = 0; i < ACCENTS.length; i++) if (ACCENTS[i] == c) return ACCENT_NAMES[i];
        return hueName(c) + " · " + hex(c);
    }

    private void chooseAccent() {
        final int cur = prefs.getInt("accentC", 0), tone = th.light ? 40 : 80;
        final List<Integer> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<Bitmap> dots = new ArrayList<>();
        ids.add(0);
        names.add(T.t("Dinamici, presi dallo sfondo"));
        dots.add(colorDot(Palette.of(this, 0).tone(Palette.A1, tone))); // il colore che si avrebbe tornando allo sfondo
        int[] wall = Glass.colors(this);
        for (int i = 1; i < wall.length; i++) { // il primo è già quello dinamico
            ids.add(wall[i]);
            names.add(T.t("Dallo sfondo: ") + hueName(wall[i]).toLowerCase(T.loc()));
            dots.add(colorDot(Palette.from(wall[i]).tone(Palette.A1, tone)));
        }
        if (Build.VERSION.SDK_INT >= 31) {
            ids.add(Palette.ANDROID);
            names.add(T.t("Quelli scelti da Android"));
            dots.add(colorDot(Palette.of(this, Palette.ANDROID).tone(Palette.A1, tone)));
        }
        for (int i = 1; i < ACCENTS.length; i++) {
            ids.add(ACCENTS[i]);
            names.add(ACCENT_NAMES[i]);
            dots.add(colorDot(ACCENTS[i]));
        }
        names.add(T.t("Altro…"));
        dots.add(ids.contains(cur) ? null : colorDot(cur));
        int at = ids.indexOf(cur);
        java.util.function.IntConsumer set = c -> {
            if (c == 0) prefs.edit().remove("accentC").apply();
            else prefs.edit().putInt("accentC", c).apply();
            recreate();
        };
        Sheet.list(this, th, T.t("Colori"), names.toArray(new String[0]), dots.toArray(new Bitmap[0]), at < 0 ? ids.size() : at, w -> {
            if (w < ids.size()) set.accept(ids.get(w));
            else colorPicker(Palette.dynamic(cur) ? th.accent : cur, c -> set.accept(0xFF000000 | c));
        }, null);
    }

    // ---------- aspetto dei pallini di notifica ----------

    // testi costruiti al momento: la lingua si può cambiare senza riavviare l'app
    private static String[] badgeStyles() {
        return new String[]{T.t("Punto"), T.t("Numero delle notifiche")};
    }

    private static String[] badgeSizes() {
        return new String[]{T.t("Piccolo"), T.t("Medio"), T.t("Grande")};
    }

    private static String[] badgeCorners() {
        return new String[]{T.t("In alto a destra"), T.t("In alto a sinistra"), T.t("In basso a destra"), T.t("In basso a sinistra")};
    }

    private static String[] badgeColorNames() {
        return new String[]{T.t("Colore d'accento"), T.t("Rosso"), T.t("Arancio"), T.t("Verde"), T.t("Blu"),
                T.t("Viola"), T.t("Bianco"), T.t("Nero")};
    }

    private String badgeColorName(int c) {
        for (int i = 0; i < BadgeDrawable.COLORS.length; i++) if (BadgeDrawable.COLORS[i] == c) return badgeColorNames()[i];
        return T.t("Personalizzato");
    }

    private String badgeSummary() {
        return badgeStyles()[BadgeDrawable.style] + " · " + badgeSizes()[BadgeDrawable.sizeIdx].toLowerCase(T.loc()) + " · "
                + badgeCorners()[BadgeDrawable.corner].toLowerCase(T.loc()) + " · " + badgeColorName(BadgeDrawable.color).toLowerCase(T.loc());
    }

    private void saveBadge(String key, int v) {
        prefs.edit().putInt(key, v).apply();
        recreate();
    }

    private void chooseBadgeLook() {
        String[] items = {
                T.t("Mostra: ") + badgeStyles()[BadgeDrawable.style],
                T.t("Dimensione: ") + badgeSizes()[BadgeDrawable.sizeIdx],
                T.t("Angolo: ") + badgeCorners()[BadgeDrawable.corner],
                T.t("Colore: ") + badgeColorName(BadgeDrawable.color)};
        Sheet.list(this, th, T.t("Aspetto dei pallini"), items, -1, w -> {
            switch (w) {
                case 0:
                    Sheet.list(this, th, T.t("Mostra"), badgeStyles(), BadgeDrawable.style, x -> saveBadge("badgeStyle", x));
                    break;
                case 1:
                    Sheet.list(this, th, T.t("Dimensione"), badgeSizes(), BadgeDrawable.sizeIdx, x -> saveBadge("badgeSize", x));
                    break;
                case 2:
                    Sheet.list(this, th, T.t("Angolo"), badgeCorners(), BadgeDrawable.corner, x -> saveBadge("badgePos", x));
                    break;
                default: {
                    int n = BadgeDrawable.COLORS.length;
                    Bitmap[] dots = new Bitmap[n];
                    int sel = -1;
                    for (int i = 0; i < n; i++) {
                        int c = BadgeDrawable.COLORS[i] == 0 ? th.accent : BadgeDrawable.COLORS[i];
                        Bitmap b = Bitmap.createBitmap(px(28), px(28), Bitmap.Config.ARGB_8888);
                        Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG);
                        Canvas cv = new Canvas(b);
                        pp.setColor(0x33888888); // bordo: il bianco e il nero restano visibili
                        cv.drawCircle(px(14), px(14), px(13), pp);
                        pp.setColor(c);
                        cv.drawCircle(px(14), px(14), px(11), pp);
                        dots[i] = b;
                        if (BadgeDrawable.COLORS[i] == BadgeDrawable.color) sel = i;
                    }
                    Sheet.list(this, th, T.t("Colore"), badgeColorNames(), dots, sel,
                            x -> saveBadge("badgeColor", BadgeDrawable.COLORS[x]), null);
                }
            }
        });
    }

    private void toggle(String key, boolean cur) {
        prefs.edit().putBoolean(key, !cur).apply();
        recreate();
    }

    /** Cambia il numero di colonne: widget, app e cartelle si riscalano sulla griglia nuova. */
    private void setColumns(int n) {
        if (n == TileGrid.COLS) return;
        rescaleHome(n, TileGrid.ROWS);
        prefs.edit().putInt("cols", n).apply();
        recreate();
    }

    /** Cambia il numero di righe (0 = automatiche), riscalando la home. */
    private void setRows(int n) {
        if (n == TileGrid.ROWS) return;
        rescaleHome(TileGrid.COLS, n);
        prefs.edit().putInt("rows", n).apply();
        recreate();
    }

    /** Posizioni e misure di tutti gli elementi in una riga di testo, per sapere se la home è stata toccata. */
    private static String geometry(List<Item> l) {
        StringBuilder sb = new StringBuilder();
        for (Item it : l) {
            sb.append(it.page).append(',').append(it.col).append(',').append(it.row).append(',')
                    .append(it.w).append(',').append(it.h).append(';');
        }
        return sb.toString();
    }

    /**
     * Porta la home sulla griglia nuova tenendo la stessa porzione di schermo per ogni elemento (vedi GridScaler).
     * La disposizione di partenza resta in "gridBase": finché non si sposta niente, provare altre griglie parte
     * sempre da quella, così gli arrotondamenti non si sommano e tornando indietro la home è identica.
     */
    private void rescaleHome(int nc, int rowsPref) {
        if (grids.isEmpty()) return;
        int oc = TileGrid.COLS, or = rows();
        int nr = Math.max(1, grids.get(0).rowsFor(nc, rowsPref));
        String geo = geometry(items), base = geo;
        int basePages = pages;
        try {
            org.json.JSONObject o = new org.json.JSONObject(prefs.getString("gridBase", "{}"));
            if (geo.equals(o.optString("now")) && o.getString("g").split(";").length == items.size()) {
                base = o.getString("g");
                oc = o.getInt("c");
                or = o.getInt("r");
                basePages = o.getInt("p");
            }
        } catch (Exception ignored) {
        }
        TileGrid.COLS = nc;
        TileGrid.ROWS_NOW = nr;
        if (rowsPref == 0) keepRows(nc, nr);
        String[] parts = base.split(";");
        List<GridScaler.Box> boxes = new ArrayList<>();
        float dpW = grids.get(0).getWidth(), gap = grids.get(0).getGap();
        float cw = Math.max(1f, (dpW - grids.get(0).getPadH() * 2 - gap * (nc - 1)) / nc);
        float ch = Math.max(1f, (grids.get(0).getHeight() - grids.get(0).getPadTop() + gap) / nr - gap);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            String[] v = parts[i].split(",");
            int w = Integer.parseInt(v[3]), h = Integer.parseInt(v[4]);
            int[][] allowed;
            if (free(it)) allowed = null;
            else if (w == 1 && h == 1 && (it.isApp() || "folder".equals(it.type) || "shortcut".equals(it.type))) {
                allowed = new int[][]{{1, 1}}; // icone: sempre una cella
            } else allowed = sizesOf(it);
            GridScaler.Box b = new GridScaler.Box(Integer.parseInt(v[0]), Integer.parseInt(v[1]), Integer.parseInt(v[2]),
                    w, h, allowed);
            if (it.isSys()) {
                try {
                    AppWidgetProviderInfo info = awm.getAppWidgetInfo(Integer.parseInt(it.data));
                    if (info != null) {
                        int mw = info.minResizeWidth > 0 ? Math.min(info.minWidth, info.minResizeWidth) : info.minWidth;
                        int mh = info.minResizeHeight > 0 ? Math.min(info.minHeight, info.minResizeHeight) : info.minHeight;
                        b.minW = Math.max(1, (int) Math.ceil((mw + gap) / (cw + gap)));
                        b.minH = Math.max(1, (int) Math.ceil((mh + gap) / (ch + gap)));
                    }
                } catch (Exception ignored) {
                }
            }
            boxes.add(b);
        }
        // tornati alla griglia di partenza: disposizione identica, senza ricalcoli
        List<GridScaler.Box> out = nc == oc && nr == or ? boxes : GridScaler.scale(boxes, oc, or, nc, nr);
        pages = Math.max(1, basePages);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            GridScaler.Box b = out.get(i);
            it.page = b.page;
            it.col = b.col;
            it.row = b.row;
            it.w = b.w;
            it.h = b.h;
            pages = Math.max(pages, b.page + 1);
        }
        saveLayout();
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("g", base).put("c", oc).put("r", or).put("p", basePages).put("now", geometry(items));
            prefs.edit().putString("gridBase", o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void choose(String title, String[] labels, String[] values, String key, String cur) {
        int sel = Arrays.asList(values).indexOf(cur);
        Sheet.list(this, th, title, labels, sel, w -> {
            if (values[w].equals(cur)) return;
            prefs.edit().putString(key, values[w]).apply();
            recreate();
        });
    }

    private String packLabel() {
        String pkg = prefs.getString("iconPack", "");
        if (pkg.isEmpty()) return T.t("Nessuno");
        String name = IconPacks.installed(this).get(pkg);
        return name == null ? T.t("non più installato") : name;
    }

    private void pickIconPack() {
        final Map<String, String> packs = IconPacks.installed(this);
        final List<String> pkgs = new ArrayList<>(packs.keySet());
        String[] labels = new String[pkgs.size() + 1];
        labels[0] = T.t("Nessuno (conversione automatica)");
        String cur = prefs.getString("iconPack", "");
        int sel = 0;
        for (int i = 0; i < pkgs.size(); i++) {
            labels[i + 1] = packs.get(pkgs.get(i));
            if (pkgs.get(i).equals(cur)) sel = i + 1;
        }
        if (pkgs.isEmpty()) toast(T.t("Nessun pacchetto di icone installato"));
        Sheet.list(this, th, T.t("Pacchetto di icone"), labels, sel, w -> {
            String v = w == 0 ? "" : pkgs.get(w - 1);
            if (v.equals(cur)) return;
            if (!v.isEmpty() && IconPacks.load(this, v) == null) {
                toast(T.t("Questo pacchetto non è leggibile"));
                return;
            }
            prefs.edit().putString("iconPack", v).apply();
            recreate();
        });
    }

    // ---------- layout condivisi ----------

    /** Copia della configurazione presa prima di applicare un layout ricevuto. */
    private java.io.File beforeShared() {
        return new java.io.File(getFilesDir(), "before-shared-layout.json");
    }

    /** Prepara il file del layout (solo aspetto e disposizione) e lo passa al foglio di condivisione di Android. */
    private void shareLayout() {
        try {
            Backup.exportShare(prefs, ShareProvider.file(this));
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_STREAM, ShareProvider.uri(this))
                    .putExtra(Intent.EXTRA_SUBJECT, T.t("Il mio layout di You Launcher"))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri(ShareProvider.NAME, ShareProvider.uri(this)));
            startActivity(Intent.createChooser(send, T.t("Condividi il layout")));
        } catch (Exception e) {
            toast(T.t("Condivisione non riuscita"));
        }
    }

    /** Un layout ricevuto da un'altra app: si applica solo dopo conferma, tenendo una copia di quello attuale. */
    private void offerSharedLayout(boolean ok) {
        if (destroyed) return;
        final java.io.File in = new java.io.File(getCacheDir(), "incoming-layout.json");
        if (!ok || !in.exists()) {
            toast(T.t("File di configurazione non valido"));
            return;
        }
        Sheet.confirm(this, th, T.t("Applicare il layout ricevuto?"),
                T.t("Cambiano aspetto, home, dock, cassetto e gesti. Note, attività, app nascoste, sveglie e impostazioni dell'IA restano come sono. ")
                        + T.t("Il layout di adesso viene salvato: puoi tornarci da Impostazioni › Sistema."),
                T.t("Applica"), () -> {
                    try {
                        Backup.export(this, prefs, Uri.fromFile(beforeShared()));
                        int dropped = Backup.restore(this, prefs, Uri.fromFile(in));
                        //noinspection ResultOfMethodCallIgnored
                        in.delete();
                        toast(dropped > 0
                                ? T.t("Layout applicato. ") + dropped + T.n(dropped, " widget di sistema va riaggiunto", " widget di sistema vanno riaggiunti")
                                : T.t("Layout applicato"));
                        recreate();
                    } catch (Backup.NewerVersion e) {
                        toast(T.t("Il file viene da una versione più recente di You Launcher: aggiorna l'app"));
                    } catch (Exception e) {
                        toast(T.t("File di configurazione non valido"));
                    }
                });
    }

    /** Torna alla configurazione salvata prima dell'ultimo layout ricevuto. */
    private void restoreBeforeShared() {
        final java.io.File f = beforeShared();
        if (!f.exists()) return;
        Sheet.confirm(this, th, T.t("Tornare al layout di prima?"),
                T.t("Torna la configurazione che avevi prima di applicare il layout ricevuto."), T.t("Ripristina"), () -> {
                    try {
                        Backup.restore(this, prefs, Uri.fromFile(f));
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                        toast(T.t("Layout di prima ripristinato"));
                        recreate();
                    } catch (Exception e) {
                        toast(T.t("File di configurazione non valido"));
                    }
                });
    }

    private void exportBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "youlauncher-backup.json");
        try {
            startActivityForResult(i, REQ_EXPORT);
        } catch (Exception e) {
            toast(T.t("Impossibile aprire il selettore di file"));
        }
    }

    private void importBackup() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            toast(T.t("Impossibile aprire il selettore di file"));
        }
    }

    // ---------- sblocco con impronta o PIN ----------

    private long authUntil;
    private Runnable pendingAuth;

    /** Esegue {@code ok} solo dopo lo sblocco (se la protezione è attiva). Vale un minuto. */
    private void withAuth(Runnable ok) {
        if (!prefs.getBoolean("hiddenLock", false) || System.currentTimeMillis() < authUntil) {
            ok.run();
            return;
        }
        authenticate(T.t("App nascoste"), T.t("Sblocca per vederle"), ok);
    }

    /** Chiede impronta, volto o PIN e poi esegue {@code ok}; senza blocco schermo lo esegue subito. */
    private void authenticate(String title, String subtitle, Runnable ok) {
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) {
            ok.run(); // nessun blocco schermo impostato: non c'è niente con cui verificare
            return;
        }
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                android.hardware.biometrics.BiometricPrompt.Builder b = new android.hardware.biometrics.BiometricPrompt.Builder(this)
                        .setTitle(title)
                        .setSubtitle(subtitle);
                if (Build.VERSION.SDK_INT >= 30) {
                    b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
                            | android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                } else if (Build.VERSION.SDK_INT >= 29) {
                    b.setDeviceCredentialAllowed(true);
                } else {
                    b.setNegativeButton(T.t("Usa il PIN"), getMainExecutor(), (d, w) -> confirmCredential(title, subtitle, ok));
                }
                b.build().authenticate(new android.os.CancellationSignal(), getMainExecutor(),
                        new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) {
                                authUntil = System.currentTimeMillis() + 60000;
                                ok.run();
                            }

                            @Override
                            public void onAuthenticationError(int code, CharSequence msg) {
                                // annullato o troppi tentativi: non si apre nulla
                            }
                        });
                return;
            } catch (Exception ignored) {
                // alcuni telefoni non hanno il riconoscimento biometrico: si passa al PIN
            }
        }
        confirmCredential(title, subtitle, ok);
    }

    @SuppressWarnings("deprecation")
    private void confirmCredential(String title, String subtitle, Runnable ok) {
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        Intent i = km == null ? null : km.createConfirmDeviceCredentialIntent(title, subtitle);
        if (i == null) {
            ok.run();
            return;
        }
        pendingAuth = ok;
        try {
            startActivityForResult(i, REQ_AUTH);
        } catch (Exception e) {
            pendingAuth = null;
        }
    }

    private void manageHidden() {
        final List<AppEntry> hiddenApps = new ArrayList<>();
        Set<String> h = hidden();
        for (AppEntry a : allApps) if (h.contains(a.key)) hiddenApps.add(a);
        if (hiddenApps.isEmpty()) {
            toast(T.t("Nessuna app nascosta"));
            return;
        }
        Sheet.grid(this, th, T.t("App nascoste"), hiddenApps.size(),
                i -> iconFor(hiddenApps.get(i).key, px(54)), i -> hiddenApps.get(i).label,
                i -> launch(hiddenApps.get(i), null),
                i -> hiddenAppMenu(hiddenApps.get(i)),
                T.t("Tocca per aprire · tieni premuto per mostrarla o disinstallarla"));
    }

    private void hiddenAppMenu(AppEntry a) {
        String[] opts = {T.t("Mostra nel cassetto"), T.t("Info app"), T.t("Disinstalla")};
        Sheet.list(this, th, a.label, opts, -1, w -> {
            switch (w) {
                case 0:
                    Set<String> s = hidden();
                    s.remove(a.key);
                    prefs.edit().putStringSet("hidden", s).apply();
                    refreshDrawer();
                    toast(a.label + T.t(" di nuovo nel cassetto"));
                    if (!s.isEmpty()) manageHidden();
                    break;
                case 1: appInfo(a); break;
                default: uninstall(a); break;
            }
        });
    }

    private void askCity() {
        Sheet.input(this, th, T.t("Città per il meteo"), T.t("es. Milano (vuoto = posizione automatica)"),
                prefs.getString("city", ""), c -> {
                    if (c.isEmpty()) {
                        prefs.edit().remove("city").remove("mlat").remove("mlon").apply();
                        refreshWeather(true);
                    } else {
                        geocode(c);
                    }
                });
    }

    // ---------- meteo (Open-Meteo, gratuito e senza chiave) ----------

    private void maybeRefreshWeather() {
        if (!State.wOk && !prefs.contains("mlat") && !prefs.getBoolean("askedLoc", false)) {
            prefs.edit().putBoolean("askedLoc", true).apply();
            ui.postDelayed(() -> refreshWeather(true), 800);
            return;
        }
        long age = System.currentTimeMillis() - prefs.getLong("wt", 0);
        if (age > 30 * 60 * 1000L) refreshWeather(false);
    }

    private void refreshWeather(boolean byUser) {
        if (prefs.contains("mlat")) {
            fetchWeather(Double.longBitsToDouble(prefs.getLong("mlat", 0)),
                    Double.longBitsToDouble(prefs.getLong("mlon", 0)), prefs.getString("city", ""));
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            locateAndFetch();
        } else if (byUser) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (onboarding != null) onboarding.refresh();
        if (req == REQ_FILES) {
            if (settingsOpen) refillSettings();
            if (searchMode) grid.setQuery(search.getText().toString());
            return;
        }
        if (req == REQ_BT) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) isolaDevice();
            else toast(T.t("Serve il permesso per i dispositivi vicini"));
            return;
        }
        if (req == REQ_CAL || req == REQ_CONTACTS) {
            if (panel != null) panel.refreshCalendar();
            if (req == REQ_CAL) refreshGlance(true);
            if (searchMode) grid.setQuery(search.getText().toString());
            return;
        }
        if (req == REQ_STEPS) {
            State.stepPerm = SensorHub.stepPermission(this);
            if (!State.stepPerm) toast(T.t("Senza il permesso \"Attività fisica\" il contapassi non può contare"));
            startSensors();
            refreshTiles("steps");
            return;
        }
        if (req != REQ_LOC) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) locateAndFetch();
        else askCity();
    }

    private void locateAndFetch() {
        // il permesso si può revocare in qualsiasi momento dalle impostazioni: senza, si chiede la città
        if (checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            askCity();
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) return;
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {
        }
        if (best != null) {
            fetchWeather(best.getLatitude(), best.getLongitude(), null);
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                        ? LocationManager.NETWORK_PROVIDER : LocationManager.PASSIVE_PROVIDER;
                if (locCancel != null) locCancel.cancel();
                locCancel = new android.os.CancellationSignal();
                lm.getCurrentLocation(provider, locCancel, getMainExecutor(), loc -> {
                    if (destroyed) return;
                    if (loc != null) fetchWeather(loc.getLatitude(), loc.getLongitude(), null);
                    else toast(T.t("Posizione non disponibile: imposta una città"));
                });
            } catch (Exception ignored) {
            }
        } else {
            // Android 8-10: una sola lettura della posizione dalla rete (anche senza servizi Google)
            try {
                String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                        ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
                @SuppressWarnings("deprecation")
                android.location.LocationListener l = new android.location.LocationListener() {
                    @Override public void onLocationChanged(Location loc) {
                        if (!destroyed && loc != null) fetchWeather(loc.getLatitude(), loc.getLongitude(), null);
                    }
                    @Override public void onStatusChanged(String p, int st, Bundle b) {}
                    @Override public void onProviderEnabled(String p) {}
                    @Override public void onProviderDisabled(String p) {}
                };
                lm.requestSingleUpdate(provider, l, Looper.getMainLooper());
            } catch (Exception ignored) {
            }
        }
    }

    private void fetchWeather(double lat, double lon, String knownCity) {
        bg(netExec, () -> {
            try {
                String url = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                                + "&current=temperature_2m,weather_code"
                                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max"
                                + "&hourly=temperature_2m,weather_code"
                                + "&forecast_days=6&timezone=auto", lat, lon);
                String json = http(url);
                String city = knownCity;
                if (city == null || city.isEmpty()) city = reverseCity(lat, lon);
                prefs.edit().putString("wjson", json).putString("wcity", city)
                        .putLong("wt", System.currentTimeMillis()).apply();
                // i dati condivisi dai widget si aggiornano sul thread dell'interfaccia, mai durante un disegno
                final String fc = city;
                ui.post(() -> {
                    State.parseWeather(json, fc);
                    refreshTiles(null);
                });
            } catch (Exception ignored) {
            }
        });
    }

    private String reverseCity(double lat, double lon) {
        try {
            if (!Geocoder.isPresent()) return "";
            @SuppressWarnings("deprecation")
            List<Address> res = new Geocoder(this, T.loc()).getFromLocation(lat, lon, 1);
            if (res != null && !res.isEmpty() && res.get(0).getLocality() != null) return res.get(0).getLocality();
        } catch (Exception ignored) {
        }
        return "";
    }

    private void geocode(String city) {
        bg(netExec, () -> {
            try {
                String url = "https://geocoding-api.open-meteo.com/v1/search?count=1&language=it&name="
                        + URLEncoder.encode(city, "UTF-8");
                JSONArray res = new JSONObject(http(url)).optJSONArray("results");
                if (res == null || res.length() == 0) throw new Exception("not found");
                JSONObject r = res.getJSONObject(0);
                double lat = r.getDouble("latitude");
                double lon = r.getDouble("longitude");
                String name = r.optString("name", city);
                prefs.edit().putString("city", name)
                        .putLong("mlat", Double.doubleToLongBits(lat))
                        .putLong("mlon", Double.doubleToLongBits(lon)).apply();
                fetchWeather(lat, lon, name);
            } catch (Exception e) {
                ui.post(() -> toast(T.t("Città non trovata")));
            }
        });
    }

    private static String http(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    // ---------- utilità ----------

    @Override
    public void startSafe(Intent i) {
        safeStart(i);
    }

    @Override
    public void requestContacts() {
        requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_CONTACTS);
    }

    @Override
    public void requestCalendar() {
        requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ_CAL);
    }

    @Override
    public String searchEngine() {
        return prefs.getString("engine", "ddg");
    }

    private void safeStart(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast(T.t("Nessuna app disponibile"));
        }
    }

    public void toast(String s) {
        Toast.makeText(this, T.t(s), Toast.LENGTH_SHORT).show();
    }
}
