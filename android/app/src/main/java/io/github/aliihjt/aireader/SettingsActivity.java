package io.github.aliihjt.aireader;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings, like iPad Settings: a short first page (your reading, then one row for each group, with what is chosen now),
 * and a page for each group. Extras: page = look, reading, ai, data or update; ask = reminder opens that question.
 */
public class SettingsActivity extends Page {
    static final String REPO = "https://github.com/aliihjt/ai-reader";
    private SharedPreferences prefs;

    private String page() {
        String p = getIntent().getStringExtra("page");
        return p == null ? "" : p;
    }

    @Override
    protected String title() {
        switch (page()) {
            case "look":
                return "Language and look";
            case "reading":
                return "Books and voice";
            case "ai":
                return "AI";
            case "data":
                return "Your data";
            case "update":
                return "App update";
            default:
                return "Settings";
        }
    }

    @Override
    protected String backLabel() {
        return page().isEmpty() ? "Home" : "Settings";
    }

    @Override
    protected void build() {
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
        switch (page()) {
            case "look":
                look();
                break;
            case "reading":
                reading();
                break;
            case "ai":
                ai();
                break;
            case "data":
                data();
                break;
            case "update":
                update();
                break;
            default:
                first();
        }
        if ("reminder".equals(getIntent().getStringExtra("ask"))) {
            getIntent().removeExtra("ask");
            content.post(this::chooseReminder);
        }
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (page().isEmpty()) recreate();  // the rows show what was chosen on the other pages
    }

    // ---- the first page ----

    private void first() {
        add(you(), 0);

        section("Reading habit");
        List<View> habit = new ArrayList<>();
        habit.add(link(th.row("target", Theme.ORANGE, "Daily goal", null, value(L.t("{0} min", ReadingData.goal(this)))), this::chooseGoal));
        habit.add(link(th.row("bell", Theme.RED, "Daily reminder", null, value(Reminder.on(this) ? Reminder.time(this) : L.tr("Off"))),
                this::chooseReminder));
        if (Reminder.on(this) && Reminder.late(Reminder.at(this)) >= 0) {
            habit.add(th.row("quote", Theme.PINK, "Save my streak", "A second reminder, only when your streak would end tonight",
                    th.toggle(prefs.getBoolean(Reminder.STREAK, true), on -> {
                        prefs.edit().putBoolean(Reminder.STREAK, on).apply();
                        Reminder.schedule(this);
                    })));
        }
        habit.add(link(th.row("star", Theme.YELLOW, "Badges", null, value(L.t("{0} of {1}", Achievements.earned(this).length(),
                Achievements.ALL.length))), () -> startActivity(new Intent(this, AchievementsActivity.class))));
        if (GoalWidget.canPin(this)) {
            habit.add(link(th.row("home", Theme.INDIGO, "Home Screen widget", "Your goal, streak and book", th.chevron()), () -> GoalWidget.pin(this)));
        }
        add(th.group(habit.toArray(new View[0])));

        section("App");
        String lang = L.choice(this), theme = prefs.getString("theme", "auto");
        List<View> app = new ArrayList<>();
        app.add(open("globe", Theme.BLUE, "Language and look", L.tr("fa".equals(lang) ? "فارسی" : "en".equals(lang) ? "English" : "Automatic")
                + " · " + L.tr("dark".equals(theme) ? "Dark" : "light".equals(theme) ? "Light" : "Automatic"), "look"));
        app.add(open("book", Theme.INDIGO, "Books and voice", L.tr("Page turning, fonts, read-aloud speed"), "reading"));
        app.add(open("sparkles", AiApp.color(AiApp.main(this)), "AI", AiApp.name(AiApp.main(this)), "ai"));
        app.add(open("backup", Theme.GREEN, "Your data", L.tr("Back up and restore"), "data"));
        if (Store.SELF_UPDATE) app.add(open("download", Theme.TEAL, "App update", L.t("Version {0}", version()), "update"));
        add(th.group(app.toArray(new View[0])));

        section("About");
        List<View> more = new ArrayList<>();
        more.add(link(th.row("play", Theme.INDIGO, "Welcome tour", "See it again", th.chevron()),
                () -> startActivityForResult(new Intent(this, WelcomeActivity.class), 9)));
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

    /** Your reading at a glance; opens Reading Stats. */
    private View you() {
        int goal = ReadingData.goal(this), today = ReadingData.minutes(this, 0), streak = ReadingData.streak(this);
        LinearLayout c = th.card();
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(android.view.Gravity.CENTER_VERTICAL);
        c.setPadding(th.dp(16), th.dp(16), th.dp(16), th.dp(16));
        android.widget.FrameLayout ring = new android.widget.FrameLayout(this);
        ring.addView(new HomeCards.Ring(this, Math.min(1f, today / (float) goal), th.accent,
                th.mono ? th.fill : Theme.alpha(th.secondary, 0x33), 6), new android.widget.FrameLayout.LayoutParams(-1, -1));
        TextView n = th.text(L.num(today), 19, th.text, true);
        n.setGravity(android.view.Gravity.CENTER);
        ring.addView(n, new android.widget.FrameLayout.LayoutParams(-1, -1));
        c.addView(ring, new LinearLayout.LayoutParams(th.dp(64), th.dp(64)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPaddingRelative(th.dp(16), 0, th.dp(8), 0);
        texts.addView(th.text(L.t("{0} of {1} minutes today", today, goal), 18, th.text, true));
        texts.addView(th.text(streak > 0 ? L.t(streak == 1 ? "🔥 {0} day in a row" : "🔥 {0} days in a row", streak)
                : L.tr("Read today to start a streak"), 15, th.secondary, false), th.fullWidth(4));
        texts.addView(th.text("Reading stats", 15, th.accent, true), th.fullWidth(6));
        c.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(th.chevron());
        th.click(c, v -> startActivity(new Intent(this, StatsActivity.class)));
        return c;
    }

    private LinearLayout open(String icon, int color, String title, String now, String page) {
        return link(th.row(icon, color, title, now, th.chevron()),
                () -> startActivity(new Intent(this, SettingsActivity.class).putExtra("page", page)));
    }

    /** What is chosen now, and a chevron, at the end of a row. */
    private View value(String now) {
        LinearLayout v = new LinearLayout(this);
        v.setGravity(android.view.Gravity.CENTER_VERTICAL);
        v.addView(th.text(now, 16, th.secondary, false));
        v.addView(th.chevron());
        return v;
    }

    // ---- the pages ----

    private void look() {
        section("Language");
        add(th.segmented(new String[][]{{"auto", "Automatic"}, {"en", "English"}, {"fa", "فارسی"}},
                L.choice(this), v -> {
                    prefs.edit().putString(L.PREF, v).apply();
                    // every open screen is rebuilt in the new language (and direction)
                    android.app.TaskStackBuilder.create(this)
                            .addNextIntent(new android.content.Intent(this, BooksActivity.class))
                            .addNextIntent(new android.content.Intent(this, SettingsActivity.class))
                            .addNextIntent(new android.content.Intent(this, SettingsActivity.class).putExtra("page", "look"))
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

        add(th.group(pref("settings", Theme.GRAY, "Vibrate on tap", null, "haptics", true)), 22);
    }

    private void reading() {
        String[] speeds = {"0.8×", "1×", "1.25×", "1.5×", "2×"};
        int rate = Math.max(0, Math.min(speeds.length - 1, prefs.getInt("tts_rate", 1)));
        section("Pages");
        add(th.group(
                pref("book", Theme.INDIGO, "Volume buttons turn pages", null, "reader_volume_keys", true),
                pref("page", Theme.GRAY, "Bold text in books", "Easier on black & white screens", "reader_bold", th.mono),
                pref("ف", Theme.GREEN, "Persian font: Vazirmatn", "Built in, no download", "reader_vazir", true)));
        section("Voice");
        add(th.group(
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
                        })));
    }

    private void ai() {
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
    }

    private void data() {
        add(th.group(
                link(th.row("backup", Theme.GREEN, "Back up", "Highlights, words, notes and reading time", th.chevron()),
                        () -> Backup.save(this)),
                link(th.row("restore", Theme.TEAL, "Restore from a backup", "Adds what's in the file; nothing is deleted",
                        th.chevron()), () -> Backup.open(this))));
        add(footnote("The same file works in the iPhone version, so it also moves your data between devices. "
                + "Books themselves stay on each device."), 6);
    }

    private void update() {
        TextView status = th.text("", 13, th.secondary, false);
        status.setPadding(th.dp(16), 0, th.dp(16), 0);
        add(th.group(
                link(th.row("download", Theme.BLUE, "Check for updates", L.t("Version {0}", version()), th.chevron()),
                        () -> Update.run(this, (pct, text) -> status.setText(L.tr(text)))),
                pref("restore", Theme.GRAY, "Check automatically", "Once a day; shows a note on Home", "update_check", true)));
        add(status, 6);
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        if (request == 9 && data != null && data.getStringExtra(WelcomeActivity.THEN) != null) {
            openTab(this, "pick".equals(data.getStringExtra(WelcomeActivity.THEN)) ? "library" : "discover");
        }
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
