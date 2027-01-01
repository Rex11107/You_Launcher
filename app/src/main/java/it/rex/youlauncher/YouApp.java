package it.rex.youlauncher;

import android.app.Application;

/** Avvio dell'app: sceglie la lingua prima che si apra qualsiasi schermata. */
public class YouApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        T.init(this);
        Reminders.init(this);
        // il servizio dell'isola non è ripartito (spento, o tolto il permesso): il riquadro di Android torna
        new android.os.Handler(getMainLooper()).postDelayed(() -> {
            if (!Isola.on()) HeadsUp.sync(this, getSharedPreferences("dot", MODE_PRIVATE), false);
        }, 30000);
    }

    /** L'app non è più visibile o la memoria è poca: si svuotano le cache che si possono rifare. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_RUNNING_CRITICAL) {
            NewsFeed.trimMemory();
            Photos.trimMemory();
        }
    }
}
