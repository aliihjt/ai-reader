package io.github.aliihjt.aireader;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Look and reading options, grouped like iPad Settings. */
public class SettingsActivity extends Page {
    static final String REPO = "https://github.com/aliihjt/ai-reader";
    private SharedPreferences prefs;

    @Override
    protected String title() {
        return "Settings";
    }

    @Override
    protected String backLabel() {
        return "Home";
    }

    @Override
    protected void build() {
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);

        section("Language");
        add(th.segmented(new String[][]{{"auto", "Automatic"}, {"en", "English"}, {"fa", "فارسی"}},
                L.choice(this), v -> {
                    prefs.edit().putString(L.PREF, v).apply();
                    // every open screen is rebuilt in the new language (and direction)
                    android.app.TaskStackBuilder.create(this)
                            .addNextIntent(new android.content.Intent(this, BooksActivity.class))
                            .addNextIntent(new android.content.Intent(this, SettingsActivity.class))
                            .startActivities();
                    finish();
                }));

        section("Text size");
        add(th.segmented(new String[][]{{"100", "Small"}, {"115", "Medium"}, {"135", "Large"}},
                String.valueOf(prefs.getInt("uiscale", 115)), v -> {
                    prefs.edit().putInt("uiscale", Integer.parseInt(v)).apply();
                    recreate();
                }));

        section("Appearance");
        add(th.segmented(new String[][]{{"auto", "Automatic"}, {"light", "Light"}, {"dark", "Dark"}},
                prefs.getString("theme", "auto"), v -> {
                    prefs.edit().putString("theme", v).apply();
                    recreate();
                }));

        section("Black & white screen");
        add(th.segmented(new String[][]{{"auto", "Automatic"}, {"on", "On"}, {"off", "Off"}},
                prefs.getString(Theme.BW, "auto"), v -> {
                    prefs.edit().putString(Theme.BW, v).apply();
                    recreate();
                }));
        add(th.caption(Theme.systemGrayscale(this)
                ? "For a tablet or e-ink screen set to greyscale: plain pages, black outlines and black icons, "
                + "so nothing depends on colour. Automatic follows Android's greyscale setting (on now)."
                : "For a tablet or e-ink screen set to greyscale: plain pages, black outlines and black icons, "
                + "so nothing depends on colour. Automatic follows Android's greyscale setting; "
                + "if it doesn't switch by itself, choose On."), 6);

        section("Reading");
        String[] speeds = {"0.8×", "1×", "1.25×", "1.5×", "2×"};
        int rate = Math.max(0, Math.min(speeds.length - 1, prefs.getInt("tts_rate", 1)));
        add(th.group(
                link(th.row("target", Theme.ORANGE, "Daily goal", L.t("{0} minutes a day", ReadingData.goal(this)), th.chevron()),
                        this::chooseGoal),
                link(th.row("bell", Theme.RED, "Daily reminder", Reminder.on(this)
                        ? L.t("Every day at {0}, unless you've met your goal", Reminder.time(this)) : L.tr("Off"), th.chevron()),
                        this::chooseReminder),
                link(th.row("chart", Theme.BLUE, "Reading stats", "Minutes per week and month, books finished", th.chevron()),
                        () -> startActivity(new Intent(this, StatsActivity.class))),
                link(th.row("speaker", Theme.BLUE, "Read-aloud speed", speeds[rate], th.chevron()), () ->
                        {
                            java.util.List<Sheet.Item> items = new java.util.ArrayList<>();
                            for (int i = 0; i < speeds.length; i++) {
                                int w = i;
                                items.add(new Sheet.Item(speeds[i], i == rate ? "speaker" : null, () -> {
                                    prefs.edit().putInt("tts_rate", w).apply();
                                    recreate();
                                }));
                            }
                            Sheet.menu(this, "Read-aloud speed", items);
                        }),
                pref("book", Theme.INDIGO, "Volume buttons turn pages", null, "reader_volume_keys", true),
                pref("page", Theme.GRAY, "Bold text in books", "Easier on black & white screens", "reader_bold", th.mono),
                pref("ف", Theme.GREEN, "Persian font: Vazirmatn", "Built in, no download", "reader_vazir", true)));

        section("AI");
        String ai = AiApp.main(this);
        boolean app = AiApp.installed(this, ai);
        List<View> rows = new ArrayList<>();
        rows.add(link(th.row("sparkles", AiApp.color(ai), "Main AI", AiApp.name(ai), th.chevron()), this::chooseAi));
        if (app || Store.APP_LINKS) {
            rows.add(link(th.row("download", Theme.TEAL, L.t(app ? "{0} app: installed" : "Get the {0} app (free)", AiApp.name(ai)),
                    app ? "Questions and PDF pages go to it" : "Until then, questions open its website",
                    th.chevron()), () -> AiApp.open(this, ai)));
        }
        rows.add(pref("globe", Theme.PURPLE, "AI answers in Persian", "The reading helper asks the AI to answer in فارسی",
                "ai_persian", false));
        add(th.group(rows.toArray(new View[0])));
        add(footnote(L.tr("Every AI menu also has “Ask another AI…” for Claude, ChatGPT or Gemini.")
                + ("gemini".equals(ai) ? L.tr(" Gemini is a Google service: it needs a VPN where Google is blocked.") : "")), 6);

        section("Your data");
        add(th.group(
                link(th.row("backup", Theme.GREEN, "Back up", "Highlights, words, notes and reading time", th.chevron()),
                        () -> Backup.save(this)),
                link(th.row("restore", Theme.TEAL, "Restore from a backup", "Adds what's in the file; nothing is deleted",
                        th.chevron()), () -> Backup.open(this))));
        add(footnote("The same file works in the iPhone version, so it also moves your data between devices. "
                + "Books themselves stay on each device."), 6);

        if (Store.SELF_UPDATE) {
            section("App update");
            TextView status = th.text("", 13, th.secondary, false);
            status.setPadding(th.dp(16), 0, th.dp(16), 0);
            add(th.group(
                    link(th.row("download", Theme.BLUE, "Check for updates", L.t("Version {0}", version()), th.chevron()),
                            () -> Update.run(this, (pct, text) -> status.setText(L.tr(text)))),
                    pref("restore", Theme.GRAY, "Check automatically", "Once a day; shows a note on Home", "update_check", true)));
            add(status, 6);
        }

        section("More");
        List<View> more = new ArrayList<>();
        more.add(pref("settings", Theme.GRAY, "Vibrate on tap", null, "haptics", true));
        more.add(link(th.row("info", Theme.BLUE, "About AI Reader", "Open source (GPL-3.0) · on GitHub",
                th.chevron()), () -> web(REPO)));
        more.add(link(th.row("target", Theme.PURPLE, "Privacy", "No accounts, no ads, no tracking",
                th.chevron()), () -> web(REPO + "/blob/main/PRIVACY.md")));
        if (Store.DONATE != null) {
            more.add(link(th.row("star", Theme.PINK, "Support AI Reader", "Donate with crypto · opens in your browser",
                    th.chevron()), () -> web(Store.DONATE)));
        }
        add(th.group(more.toArray(new View[0])));
        if (!Store.SELF_UPDATE) add(footnote(L.t("Version {0}", version())), 6);
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        if (!Backup.result(this, request, code, data)) super.onActivityResult(request, code, data);
    }

    private void web(String url) {
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

    private TextView footnote(String text) {
        TextView t = th.text(text, 13, th.secondary, false);
        t.setPadding(th.dp(16), 0, th.dp(16), 0);
        return t;
    }

    private void chooseAi() {
        java.util.List<Sheet.Item> items = new java.util.ArrayList<>();
        String main = AiApp.main(this);
        for (String[] ai : AiApp.AIS) {
            items.add(new Sheet.Item(ai[1] + (AiApp.installed(this, ai[0]) ? "" : L.tr(" · website")),
                    ai[0].equals(main) ? "sparkles" : null, () -> {
                AiApp.setMain(this, ai[0]);
                recreate();
            }));
        }
        Sheet.menu(this, "Main AI", items);
    }

    private void chooseReminder() {
        java.util.List<Sheet.Item> items = new java.util.ArrayList<>();
        items.add(new Sheet.Item(Reminder.on(this) ? "Change the time" : "Turn on", "bell", () -> {
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 8);
            }
            int at = Reminder.at(this);
            new android.app.TimePickerDialog(this, (picker, h, m) -> {
                Reminder.set(this, true, h * 60 + m);
                L.toast(this, L.t("Reminder set for {0}", Reminder.time(this)), android.widget.Toast.LENGTH_SHORT).show();
                recreate();
            }, at / 60, at % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
        }));
        if (Reminder.on(this)) {
            items.add(new Sheet.Item("Turn off", "close", true, () -> {
                Reminder.set(this, false, Reminder.at(this));
                recreate();
            }));
        }
        Sheet.menu(this, "Daily reminder", items);
    }

    private void chooseGoal() {
        int[] options = {10, 15, 20, 30, 45, 60, 90};
        java.util.List<Sheet.Item> items = new java.util.ArrayList<>();
        for (int m : options) {
            items.add(new Sheet.Item(L.t("{0} minutes a day", m), m == ReadingData.goal(this) ? "target" : null, () -> {
                ReadingData.setGoal(this, m);
                recreate();
            }));
        }
        Sheet.menu(this, "Daily reading goal", items);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName + L.t(" (build {0})", Update.installed(this));
        } catch (Exception e) {
            return "?";
        }
    }

    private LinearLayout pref(String symbol, int color, String title, String sub, String key, boolean def) {
        return th.row(symbol, color, title, sub, th.toggle(prefs.getBoolean(key, def), on -> {
            prefs.edit().putBoolean(key, on).apply();
            if (key.equals("haptics")) Ui.haptics = on;
        }));
    }

    private LinearLayout link(LinearLayout row, Runnable r) {
        row.setBackground(th.pressable(0, 0));
        th.click(row, v -> r.run());
        return row;
    }
}
