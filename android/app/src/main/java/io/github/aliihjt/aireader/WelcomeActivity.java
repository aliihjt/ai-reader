package io.github.aliihjt.aireader;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The welcome tour, on the first start (and from Settings › About): language, asking the AI, a daily goal,
 * the reminder, and the first book. Every step can be skipped. The web app has the same one (PAGES.welcome).
 */
public class WelcomeActivity extends Page {
    static final String DONE = "welcome_done";
    /** What the person chose at the end: pick (add a file) or discover. */
    static final String THEN = "then";
    private static final int STEPS = 5;
    private int step;
    private LinearLayout pane;
    private LinearLayout dots;

    /** Only for someone new: nothing read and no books yet. */
    static boolean wanted(android.content.Context c) {
        return !c.getSharedPreferences(Prefs.NAME, MODE_PRIVATE).getBoolean(DONE, false)
                && BooksActivity.library(c).isEmpty() && ReadingData.daysAway(c) < 0;
    }

    @Override
    protected void onCreate(Bundle state) {
        step = state == null ? getIntent().getIntExtra("step", 0) : state.getInt("step");
        super.onCreate(state);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("step", step);
    }

    @Override
    protected String title() {
        return "";
    }

    @Override
    protected boolean fullScreen() {
        return true;
    }

    @Override
    protected boolean root() {
        return true;
    }

    @Override
    protected boolean plain() {
        return true;
    }

    @Override
    protected View navButtons() {
        TextView skip = th.text("Skip", 17, th.accent, false);
        skip.setPadding(th.dp(14), th.dp(12), th.dp(14), th.dp(12));
        th.click(skip, v -> finishWith(null));
        return skip;
    }

    @Override
    protected void build() {
        pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setGravity(Gravity.CENTER);
        pane.setPadding(th.dp(24), th.dp(8), th.dp(24), th.dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        FrameLayout center = new FrameLayout(this);
        int width = Math.min(th.dp(520), getResources().getDisplayMetrics().widthPixels);
        center.addView(pane, new FrameLayout.LayoutParams(width, -1, Gravity.CENTER_HORIZONTAL));
        scroll.addView(center);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, th.dp(8), 0, th.dp(20));
        content.addView(dots, new LinearLayout.LayoutParams(-1, -2));
        draw();
    }

    @Override
    public void onBackPressed() {
        if (step > 0) go(step - 1);
        else finishWith(null);
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
    }

    private void go(int to) {
        step = to;
        draw();
    }

    private void finishWith(String then) {
        prefs().edit().putBoolean(DONE, true).apply();
        setResult(RESULT_OK, new Intent().putExtra(THEN, then));
        finish();
    }

    private void draw() {
        pane.removeAllViews();
        dots.removeAllViews();
        for (int i = 0; i < STEPS; i++) {
            View d = new View(this);
            d.setBackground(Theme.round(i == step ? th.accent : th.mono ? th.separator : Theme.alpha(th.secondary, 0x44), th.dp(4)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(th.dp(i == step ? 22 : 8), th.dp(8));
            lp.setMargins(th.dp(4), 0, th.dp(4), 0);
            dots.addView(d, lp);
        }
        dots.setContentDescription(L.t("{0} of {1}", step + 1, STEPS));
        switch (step) {
            case 0:
                hello();
                break;
            case 1:
                ask();
                break;
            case 2:
                goal();
                break;
            case 3:
                reminder();
                break;
            default:
                firstBook();
        }
    }

    private void head(String icon, int from, int to, String title, String text) {
        android.widget.ImageView i = th.icon(icon, th.mono ? th.text : 0xFFFFFFFF, 104);
        i.setPadding(th.dp(27), th.dp(27), th.dp(27), th.dp(27));
        if (th.mono) {
            i.setBackground(th.surface(th.card, th.dp(28)));
        } else {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
            g.setCornerRadius(th.dp(28));
            i.setBackground(g);
        }
        pane.addView(i);
        TextView t = th.text(title, 28, th.text, false);
        t.setTypeface(L.font(true, "sans-serif"));
        t.setGravity(Gravity.CENTER);
        pane.addView(t, th.fullWidth(24));
        TextView s = th.text(text, 17, th.secondary, false);
        s.setGravity(Gravity.CENTER);
        s.setLineSpacing(0, 1.3f);
        pane.addView(s, th.fullWidth(10));
    }

    private void next(String label) {
        pane.addView(th.primaryButton(label, v -> go(step + 1)), th.fullWidth(26));
    }

    private void hello() {
        head("book", 0xFF5A4FD6, 0xFF8A3FC4, "Welcome to AI Reader", "Your books, a daily reading habit, and an AI to ask when something isn't clear.");
        pane.addView(th.segmented(new String[][]{{"en", "English"}, {"fa", "فارسی"}}, L.fa ? "fa" : "en", v -> {
            prefs().edit().putString(L.PREF, v).apply();
            recreate();
        }), th.fullWidth(26));
        next("Continue");
    }

    private void ask() {
        head("sparkles", 0xFFFF9F0A, 0xFFFF5E3A, "Stuck on a sentence?",
                "Select it and ask. Your question opens in the AI app you already use, with no API key. Which one is yours?");
        String[][] all = new String[AiApp.AIS.length][];
        for (int i = 0; i < all.length; i++) all[i] = new String[]{AiApp.AIS[i][0], AiApp.AIS[i][1]};
        pane.addView(th.segmented(all, AiApp.main(this), v -> AiApp.setMain(this, v)), th.fullWidth(26));
        next("Continue");
    }

    private void goal() {
        head("target", 0xFF34C759, 0xFF176B73, "A little every day",
                "Pick a small goal. Days in a row build a streak 🔥 and earn badges 🏆");
        int now = ReadingData.goal(this);
        String[][] all = {{"10", L.t("{0} min", 10)}, {"20", L.t("{0} min", 20)}, {"30", L.t("{0} min", 30)}, {"45", L.t("{0} min", 45)}};
        pane.addView(th.segmented(all, String.valueOf(now), v -> ReadingData.setGoal(this, Integer.parseInt(v))), th.fullWidth(26));
        next("Continue");
    }

    private void reminder() {
        head("bell", 0xFFFF2D55, 0xFFB04BD8, "A nudge at the right time",
                "One reminder a day, only when you haven't met your goal. It names your book and opens it.");
        if (Reminder.on(this)) {
            TextView t = th.text(L.t("Reminder set for {0}", Reminder.time(this)), 17, th.text, true);
            t.setGravity(Gravity.CENTER);
            pane.addView(t, th.fullWidth(22));
            next("Continue");
            return;
        }
        pane.addView(th.primaryButton("Choose a time", v -> {
            int at = Reminder.at(this);
            new android.app.TimePickerDialog(this, (picker, h, m) -> {
                Reminder.set(this, true, h * 60 + m);
                if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 8);
                }
                draw();
            }, at / 60, at % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
        }), th.fullWidth(26));
        pane.addView(th.secondaryButton("Not now", v -> {
            prefs().edit().putBoolean("remind_offer_off", true).apply();
            go(step + 1);
        }), th.fullWidth(10));
    }

    private void firstBook() {
        head("library", 0xFF30B0C7, 0xFF2E7DD6, "Your first book", "Open an EPUB, PDF or text file you have, or get a free one. You can also connect your own book server in Discover.");
        pane.addView(th.primaryButton("plus", "Add books", v -> finishWith("pick")), th.fullWidth(26));
        pane.addView(th.secondaryButton("discover", "Get free books", v -> finishWith("discover")), th.fullWidth(10));
    }
}
