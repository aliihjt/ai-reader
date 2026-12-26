package io.github.aliihjt.aireader;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.function.Consumer;

/** Cafe Bazaar updates this edition, so it never looks for, downloads or installs anything itself. */
final class Update {
    static final class Release {
        final String name = "", notes = "";
    }

    interface Progress {
        void on(int percent, String text);
    }

    private Update() {
    }

    @SuppressWarnings("deprecation")
    static long installed(Context c) {
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    static void checkDaily(Context c, Consumer<Release> newer) {
    }

    static void run(Context c, Progress p) {
    }
}
