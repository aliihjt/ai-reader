package io.github.aliihjt.aireader;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Updates AI Reader from inside the app. It reads the newest stable release on GitHub
 * (releases/latest: version.txt = build number and version, notes.txt = what's new),
 * downloads AIReader.apk and hands it to Android's installer. Android asks to confirm
 * and only accepts an update signed with the same key as the installed app.
 */
final class Update {
    static final String BASE = SettingsActivity.REPO + "/releases/latest/download/";

    /** The newest release: build number, version name and what's new. */
    static final class Release {
        final long code;
        final String name, notes;

        Release(long code, String name, String notes) {
            this.code = code;
            this.name = name;
            this.notes = notes;
        }
    }

    interface Progress {
        /** percent -1 = not downloading; text = what to show */
        void on(int percent, String text);
    }

    private Update() {
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(android.content.pm.PackageInfo info) {
        return info.versionCode;
    }

    static long installed(Context c) {
        try {
            android.content.pm.PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : versionCode(info);
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        c.setRequestProperty("User-Agent", "AIReader");
        c.setInstanceFollowRedirects(true);
        return c;
    }

    private static String text(String url, int max) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < max) out.write(buf, 0, n);
            return out.toString("UTF-8").trim();
        } finally {
            c.disconnect();
        }
    }

    /** The newest stable release, or null when GitHub can't be reached. Call off the main thread. */
    static Release latest() {
        try {
            String[] v = text(BASE + "version.txt", 200).split("\\s+");
            long code = Long.parseLong(v[0]);
            String notes;
            try {
                notes = text(BASE + "notes.txt", 4000);
            } catch (IOException e) {
                notes = "";
            }
            return new Release(code, v.length > 1 ? v[1] : String.valueOf(code), notes);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** At most once a day, in the background: tells `newer` (on the main thread) about a newer release. */
    static void checkDaily(Context ctx, Consumer<Release> newer) {
        Context c = ctx.getApplicationContext();
        SharedPreferences p = c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        if (!p.getBoolean("update_check", true)) return;
        long now = System.currentTimeMillis();
        if (now - p.getLong("update_checked", 0) < 20 * 3600_000L) {
            long code = p.getLong("update_code", 0);
            if (code > installed(c)) newer.accept(new Release(code, p.getString("update_name", ""), p.getString("update_notes", "")));
            return;
        }
        p.edit().putLong("update_checked", now).apply();
        Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Release r = latest();
            if (r == null) return;
            p.edit().putLong("update_code", r.code).putString("update_name", r.name).putString("update_notes", r.notes).apply();
            if (r.code > installed(c)) ui.post(() -> newer.accept(r));
        }, "update-check").start();
    }

    /** Checks, downloads and installs, reporting along the way on the main thread. */
    static void run(Context ctx, Progress p) {
        Context c = ctx.getApplicationContext();
        Handler ui = new Handler(Looper.getMainLooper());
        if (!c.getPackageManager().canRequestPackageInstalls()) {
            p.on(-1, "Allow AI Reader to install updates, then tap Update again.");
            ctx.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + c.getPackageName())));
            return;
        }
        p.on(0, "Checking…");
        new Thread(() -> {
            long have = installed(c);
            Release r = latest();
            if (r == null) {
                ui.post(() -> p.on(-1, "Couldn't reach GitHub. Check the internet and try again."));
                return;
            }
            if (r.code <= have) {
                ui.post(() -> p.on(-1, "Up to date"));
                return;
            }
            File apk = new File(c.getCacheDir(), "update.apk");
            try {
                HttpURLConnection conn = open(BASE + "AIReader.apk");
                long size = conn.getContentLengthLong();
                try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(apk)) {
                    byte[] buf = new byte[64 * 1024];
                    long got = 0;
                    int n, shown = -1;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        got += n;
                        int pct = size > 0 ? (int) (got * 100 / size) : 0;
                        if (pct != shown) {
                            shown = pct;
                            String mb = String.format(L.locale(), "%.1f / %.1f MB", got / 1e6, size / 1e6);
                            ui.post(() -> p.on(pct, L.t("Downloading {0}…  {1}%  ({2})", r.name, pct, mb)));
                        }
                    }
                } finally {
                    conn.disconnect();
                }
                install(c, apk);
                ui.post(() -> p.on(-1, L.t("Installing {0}: confirm on the screen.", r.name)));
            } catch (IOException e) {
                //noinspection ResultOfMethodCallIgnored
                apk.delete();
                ui.post(() -> p.on(-1, L.t("Download failed: {0}", e.getMessage())));
            }
        }, "app-update").start();
    }

    private static void install(Context c, File apk) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int id = pi.createSession(params);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("app.apk", 0, apk.length())) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                s.fsync(out);
            }
            Intent done = new Intent(c, Done.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, done, flags).getIntentSender());
        }
        //noinspection ResultOfMethodCallIgnored
        apk.delete();
    }

    /** Android's answer: show its "Install?" screen, or say what went wrong. */
    public static final class Done extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            L.init(c);
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
                L.toast(c, "Update not installed: this copy of AI Reader was signed with a different key. "
                        + "Back up (Settings › Your data), uninstall, then install the new version from GitHub.", Toast.LENGTH_LONG).show();
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                L.toast(c, L.tr("Update not installed") + (msg == null ? "" : ": " + msg), Toast.LENGTH_LONG).show();
            }
        }
    }
}
