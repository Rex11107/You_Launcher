package it.rex.youlauncher;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Bundle;
import android.os.UserManager;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

/**
 * Riceve le richieste "Aggiungi alla schermata Home" dalle altre app (es. Chrome, WhatsApp).
 * Chiede conferma, accetta la scorciatoia o il widget e li mette in coda: la home li posiziona appena torna in primo piano.
 */
public class AddItemActivity extends Activity {

    static String key(String pkg, String id, long serial, String label) {
        String l = label == null ? "" : label.replace("|", " ");
        return "sc:" + pkg + "|" + id + "|" + serial + "|" + l;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LauncherApps.PinItemRequest req = null;
        CharSequence name = null;
        try {
            req = ((LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE)).getPinItemRequest(getIntent());
            if (req != null && req.isValid()) {
                if (req.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) name = label(req.getShortcutInfo());
                else if (widget(req) != null) name = widget(req).loadLabel(getPackageManager());
            }
        } catch (Exception ignored) { // richiesta malformata: come se non fosse valida
        }
        if (name == null) {
            failed();
            return;
        }
        // qualunque app aperta può chiederlo: decide la persona
        final LauncherApps.PinItemRequest ask = req;
        SharedPreferences p = getSharedPreferences("dot", MODE_PRIVATE);
        Sheet.confirm(this, Theme.build(this, p), T.t("Aggiungere alla home?"), T.t("Un'app chiede di aggiungere: ") + name, T.t("Aggiungi"), () -> {
            try {
                if (ask.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) addShortcut(ask, p);
                else addWidget(ask, p);
            } catch (Exception e) {
                failed();
            }
        }).setOnDismissListener(d -> finish());
    }

    /** Chi se ne va senza rispondere ha detto di no: la domanda non resta tra le app recenti. */
    @Override
    protected void onStop() {
        super.onStop();
        Sheet.dismissOpen();
        finish();
    }

    private void failed() {
        Toast.makeText(this, T.t("Impossibile aggiungere alla home"), Toast.LENGTH_SHORT).show();
        finish();
    }

    private AppWidgetProviderInfo widget(LauncherApps.PinItemRequest req) {
        return req.getAppWidgetProviderInfo(this);
    }

    private static CharSequence label(ShortcutInfo si) {
        return si == null ? null : si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel() != null ? si.getLongLabel() : "";
    }

    private void addShortcut(LauncherApps.PinItemRequest req, SharedPreferences p) {
        ShortcutInfo si = req.getShortcutInfo();
        if (si == null || !req.accept()) {
            failed();
            return;
        }
        long serial = ((UserManager) getSystemService(Context.USER_SERVICE)).getSerialNumberForUser(si.getUserHandle());
        queue(p, "pendingSc", key(si.getPackage(), si.getId(), serial, String.valueOf(label(si))));
        Toast.makeText(this, T.t("Scorciatoia aggiunta alla home"), Toast.LENGTH_SHORT).show();
    }

    private void addWidget(LauncherApps.PinItemRequest req, SharedPreferences p) {
        AppWidgetProviderInfo info = widget(req);
        if (info == null) {
            failed();
            return;
        }
        AppWidgetHost host = new AppWidgetHost(getApplicationContext(), HomeActivity.HOST_ID);
        int id = host.allocateAppWidgetId();
        Bundle b = new Bundle();
        b.putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        if (!req.accept(b)) {
            host.deleteAppWidgetId(id);
            failed();
            return;
        }
        long serial = ((UserManager) getSystemService(Context.USER_SERVICE)).getSerialNumberForUser(info.getProfile());
        queue(p, "pendingWid", id + "|" + serial + "|" + info.provider.flattenToString());
        Toast.makeText(this, T.t("Widget aggiunto alla home"), Toast.LENGTH_SHORT).show();
    }

    private static void queue(SharedPreferences p, String pref, String what) {
        Set<String> pend = new HashSet<>(p.getStringSet(pref, new HashSet<>()));
        pend.add(what);
        p.edit().putStringSet(pref, pend).commit(); // subito: questa schermata si chiude e il processo può finire
    }
}
