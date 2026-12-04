package io.github.aliihjt.aireader;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.LinearLayout;

/** Look and reading options, grouped like iPad Settings. */
public class SettingsActivity extends Page {
    static final String REPO = "https://github.com/aliihjt/ai-reader";
    private SharedPreferences prefs;

    @Override
    protected String title() {
        return "Settings";
    }

    @Override
    protected void build() {
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);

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
        add(th.caption("For a tablet or e-ink screen set to greyscale: plain pages, black outlines and black icons, "
                + "so nothing depends on colour. Automatic follows Android's greyscale setting"
                + (Theme.systemGrayscale(this) ? " (on now)." : "; if it doesn't switch by itself, choose On.")), 6);

        section("Reading");
        String[] speeds = {"0.8×", "1×", "1.25×", "1.5×", "2×"};
        int rate = Math.max(0, Math.min(speeds.length - 1, prefs.getInt("tts_rate", 1)));
        add(th.group(
                link(th.row("🎯", Theme.ORANGE, "Daily goal", ReadingData.goal(this) + " minutes a day", th.chevron()),
                        this::chooseGoal),
                link(th.row("🔊", Theme.BLUE, "Read-aloud speed", speeds[rate], th.chevron()), () ->
                        new android.app.AlertDialog.Builder(this).setTitle("Read-aloud speed")
                                .setItems(speeds, (d, w) -> {
                                    prefs.edit().putInt("tts_rate", w).apply();
                                    recreate();
                                }).show()),
                pref("📖", Theme.INDIGO, "Volume buttons turn pages", null, "reader_volume_keys", true),
                pref("🅱️", Theme.GRAY, "Bold text in books", "Easier on black & white screens", "reader_bold", th.mono),
                pref("ف", Theme.GREEN, "Persian font: Vazirmatn", "Built in, no download", "reader_vazir", true)));

        section("AI (Claude)");
        boolean claude = ClaudeApp.installed(this);
        add(th.group(
                pref("🇮🇷", Theme.PURPLE, "AI answers in Persian", "The reading helper asks Claude to answer in فارسی",
                        "ai_persian", false),
                link(th.row("✨", Theme.ORANGE, claude ? "Claude app: installed" : "Install the Claude app (free)",
                        "The reading helper sends your questions and pages to it", th.chevron()), () -> ClaudeApp.open(this))));

        section("More");
        add(th.group(
                pref("📳", Theme.GRAY, "Vibrate on tap", null, "haptics", true),
                link(th.row("ℹ️", Theme.BLUE, "About AI Reader", "Version " + version() + " · updates on GitHub",
                        th.chevron()), () -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO + "/releases"))))));
    }

    private void chooseGoal() {
        int[] options = {10, 15, 20, 30, 45, 60, 90};
        String[] names = new String[options.length];
        for (int i = 0; i < options.length; i++) names[i] = options[i] + " minutes a day";
        new android.app.AlertDialog.Builder(this).setTitle("Daily reading goal")
                .setItems(names, (d, w) -> {
                    ReadingData.setGoal(this, options[w]);
                    recreate();
                }).show();
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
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
