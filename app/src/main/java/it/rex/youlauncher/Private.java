package it.rex.youlauncher;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.LauncherUserInfo;
import android.os.Build;
import android.os.UserHandle;
import android.os.UserManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Lo Spazio privato di Android 15 e successivi. Le sue app non si mescolano mai alle altre: niente cassetto, ricerca, sezioni,
 * suggerimenti o preferenze salvate. Si vedono solo aprendo lo spazio, dopo lo sblocco chiesto da Android.
 */
final class Private {
    private Private() {}

    /** I profili normali: quello principale e, se c'è, quello di lavoro. */
    static List<UserHandle> profiles(LauncherApps la) {
        List<UserHandle> l = new ArrayList<>();
        for (UserHandle u : la.getProfiles()) if (!is(la, u)) l.add(u);
        return l;
    }

    static boolean is(LauncherApps la, UserHandle u) {
        if (Build.VERSION.SDK_INT < 35 || u.equals(android.os.Process.myUserHandle())) return false;
        try {
            LauncherUserInfo i = la.getLauncherUserInfo(u);
            return i != null && UserManager.USER_TYPE_PROFILE_PRIVATE.equals(i.getUserType());
        } catch (RuntimeException e) {
            return true; // non si sa di chi è: meglio non mostrarlo che mostrare app private
        }
    }

    /** Il profilo dello Spazio privato, null se non è stato creato (o se non siamo il launcher predefinito). */
    static UserHandle user(LauncherApps la) {
        if (Build.VERSION.SDK_INT < 35) return null;
        try {
            for (UserHandle u : la.getProfiles()) if (!u.equals(android.os.Process.myUserHandle()) && UserManager.USER_TYPE_PROFILE_PRIVATE.equals(type(la, u))) return u;
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private static String type(LauncherApps la, UserHandle u) {
        LauncherUserInfo i = Build.VERSION.SDK_INT < 35 ? null : la.getLauncherUserInfo(u);
        return i == null ? "" : i.getUserType();
    }

    static boolean locked(Context c, UserHandle u) {
        return ((UserManager) c.getSystemService(Context.USER_SERVICE)).isQuietModeEnabled(u);
    }
}
