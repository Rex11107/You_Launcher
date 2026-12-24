package it.rex.youlauncher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.os.Build;
import android.os.Bundle;

/** Chiede ad Android di sbloccare (PIN, impronta o volto) quando si scorre sulla copertina, poi apre la notifica toccata. */
public class UnlockActivity extends Activity {
    /** Notifica da aprire dopo lo sblocco; null = solo sbloccare. */
    static PendingIntent next;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (!km.isKeyguardLocked()) {
            open();
            return;
        }
        km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override
            public void onDismissSucceeded() {
                open();
            }

            @Override
            public void onDismissCancelled() {
                next = null;
                quit();
                LockCover.back();
            }

            @Override
            public void onDismissError() {
                next = null;
                quit();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        LockCover.giveWay();
    }

    private void open() {
        PendingIntent p = next;
        next = null;
        if (p != null) {
            try {
                ActivityOptions o = ActivityOptions.makeBasic();
                if (Build.VERSION.SDK_INT >= 34) o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                p.send(this, 0, null, null, null, null, o.toBundle());
            } catch (Exception ignored) {
            }
        }
        quit();
    }

    @SuppressWarnings("deprecation")
    private void quit() {
        finish();
        overridePendingTransition(0, 0);
    }
}
