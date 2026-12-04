package io.github.aliihjt.aireader;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;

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
                link(th.row("target", Theme.ORANGE, "Daily goal", ReadingData.goal(this) + " minutes a day", th.chevron()),
                        this::chooseGoal),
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
        add(th.group(
                link(th.row("sparkles", AiApp.color(ai), "Main AI", AiApp.name(ai), th.chevron()), this::chooseAi),
                link(th.row("download", Theme.TEAL, app ? AiApp.name(ai) + " app: installed" : "Get the " + AiApp.name(ai) + " app (free)",
                        app ? "Questions and PDF pages go to it" : "Until then, questions open its website",
                        th.chevron()), () -> AiApp.open(this, ai)),
                pref("globe", Theme.PURPLE, "AI answers in Persian", "The reading helper asks the AI to answer in فارسی",
                        "ai_persian", false)));
        TextView note = th.text("Every AI menu also has “Ask another AI…” for Claude, ChatGPT or Gemini."
                + ("gemini".equals(ai) ? " Gemini is a Google service: it needs a VPN where Google is blocked." : ""),
                13, th.secondary, false);
        note.setPadding(th.dp(16), 0, th.dp(16), 0);
        add(note, 6);

        section("More");
        add(th.group(
                pref("settings", Theme.GRAY, "Vibrate on tap", null, "haptics", true),
                link(th.row("info", Theme.BLUE, "About AI Reader", "Version " + version() + " · updates on GitHub",
                        th.chevron()), () -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO + "/releases"))))));
    }

    private void chooseAi() {
        java.util.List<Sheet.Item> items = new java.util.ArrayList<>();
        String main = AiApp.main(this);
        for (String[] ai : AiApp.AIS) {
            items.add(new Sheet.Item(ai[1] + (AiApp.installed(this, ai[0]) ? "" : " · website"),
                    ai[0].equals(main) ? "sparkles" : null, () -> {
                AiApp.setMain(this, ai[0]);
                recreate();
            }));
        }
        Sheet.menu(this, "Main AI", items);
    }

    private void chooseGoal() {
        int[] options = {10, 15, 20, 30, 45, 60, 90};
        java.util.List<Sheet.Item> items = new java.util.ArrayList<>();
        for (int m : options) {
            items.add(new Sheet.Item(m + " minutes a day", m == ReadingData.goal(this) ? "target" : null, () -> {
                ReadingData.setGoal(this, m);
                recreate();
            }));
        }
        Sheet.menu(this, "Daily reading goal", items);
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
