package io.github.aliihjt.aireader;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Home's cards: today's reading goal (ring, streak, week) and the More to Explore tiles. */
final class HomeCards {
    private final Activity a;
    private final Theme th;
    private final Runnable redraw;

    HomeCards(Activity a, Theme th, Runnable redraw) {
        this.a = a;
        this.th = th;
        this.redraw = redraw;
    }

    // ---- today's goal, streak, week ----

    /** The big card: ring, streak, the week, and a button that opens the book you're reading (now, or null). */
    View todayCard(BooksActivity.Book now) {
        int fg = th.mono ? th.text : 0xFFFFFFFF, soft = th.mono ? th.secondary : 0xD9FFFFFF;
        int goal = ReadingData.goal(a), today = ReadingData.minutes(a, 0), streak = ReadingData.streak(a);
        boolean met = today >= goal;
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(th.dp(18), th.dp(20), th.dp(18), th.dp(18));
        if (th.mono) {
            card.setBackground(th.surface(th.card, th.dp(20)));
        } else {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    met ? new int[]{0xFF1E8A5A, 0xFF176B73} : new int[]{0xFF5A4FD6, 0xFF8A3FC4});
            g.setCornerRadius(th.dp(20));
            card.setBackground(g);
        }

        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout ringBox = new FrameLayout(a);
        ringBox.addView(new Ring(a, Math.min(1f, today / (float) goal), fg, th.mono ? th.fill : 0x40FFFFFF, 11),
                new FrameLayout.LayoutParams(-1, -1));
        LinearLayout num = new LinearLayout(a);
        num.setOrientation(LinearLayout.VERTICAL);
        num.setGravity(Gravity.CENTER);
        TextView n = th.text(L.num(today), 34, fg, false);
        n.setTypeface(L.font(true, "sans-serif"));
        n.setGravity(Gravity.CENTER_HORIZONTAL);
        num.addView(n);
        TextView of = th.text(L.t("of {0} min", goal), 12.5f, soft, false);
        of.setGravity(Gravity.CENTER_HORIZONTAL);
        num.addView(of);
        ringBox.addView(num, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        row.addView(ringBox, new LinearLayout.LayoutParams(th.dp(124), th.dp(124)));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPaddingRelative(th.dp(18), 0, 0, 0);
        TextView head = th.text("Today’s Reading", 22, fg, false);
        head.setTypeface(L.font(true, "sans-serif"));
        texts.addView(head);
        texts.addView(th.text(met ? "Goal reached. Well done!" : L.t("{0} minutes to reach your goal", goal - today),
                15, soft, false), th.fullWidth(5));
        TextView st = th.text(streak > 0 ? L.t(streak == 1 ? "🔥 {0} day in a row" : "🔥 {0} days in a row", streak)
                : "Read today to start a streak", 14, fg, true);
        st.setPadding(th.dp(12), th.dp(7), th.dp(12), th.dp(7));
        st.setBackground(Theme.round(th.mono ? th.fill : 0x2EFFFFFF, th.dp(16)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.topMargin = th.dp(12);
        texts.addView(st, slp);
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);

        card.addView(week(goal, fg, soft), th.fullWidth(20));
        if (now != null) {
            TextView go = th.text(L.t(now.finished() ? "Open “{0}”" : now.total > 0 ? "Continue “{0}”" : "Start “{0}”", now.title),
                    16, th.mono ? th.onAccent : 0xFF3A2FA8, true);
            go.setGravity(Gravity.CENTER);
            go.setSingleLine(true);
            go.setEllipsize(android.text.TextUtils.TruncateAt.END);
            go.setPadding(th.dp(16), th.dp(15), th.dp(16), th.dp(15));
            go.setBackground(th.pressable(th.mono ? th.accent : 0xFFFFFFFF, th.dp(14)));
            th.click(go, v -> BooksActivity.open(a, now));
            card.addView(go, th.fullWidth(18));
        }
        card.setContentDescription(L.tr("Daily reading goal"));
        th.click(card, v -> chooseGoal());
        return card;
    }

    /** The last seven days as circles, today at the end: filled when the goal was met. */
    private View week(int goal, int fg, int soft) {
        LinearLayout days = new LinearLayout(a);
        int[] w = ReadingData.week(a);
        for (int i = 0; i < 7; i++) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            boolean met = w[i] >= goal, some = w[i] > 0;
            TextView dot = th.text(met ? "✓" : "", 14, th.mono ? th.background : 0xFF4A3FC0, true);
            dot.setGravity(Gravity.CENTER);
            dot.setBackground(Theme.round(met ? fg : th.mono ? (some ? th.secondary : th.fill) : some ? 0x80FFFFFF : 0x2EFFFFFF, th.dp(15)));
            col.addView(dot, new LinearLayout.LayoutParams(th.dp(30), th.dp(30)));
            TextView day = th.text(ReadingData.weekdayLetter(6 - i), 12, i == 6 ? fg : soft, i == 6);
            day.setPadding(0, th.dp(5), 0, 0);
            col.addView(day);
            days.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        return days;
    }

    /** Under the goal: the badge that is nearest, and an offer of the daily reminder while it is off. */
    View nextSteps() {
        List<View> rows = new ArrayList<>();
        org.json.JSONObject have = Achievements.earned(a);
        Achievements.Progress p = new Achievements.Progress(a);
        Achievements.Badge b = Achievements.next(have, p);
        LinearLayout r = th.row(null, 0, b == null ? "All badges earned" : L.t("Next badge: {0}", L.tr(b.title)),
                b == null ? null : b.howTo(), th.chevron());
        TextView e = th.text(b == null ? "🏆" : b.emoji, 26, th.text, false);
        e.setPaddingRelative(0, 0, th.dp(14), 0);
        r.addView(e, 0);
        if (b != null) {
            LinearLayout texts = (LinearLayout) r.getChildAt(1);
            LinearLayout.LayoutParams lp = th.fullWidth(8);
            lp.height = th.dp(5);
            texts.addView(th.meter(p.of(b) / (float) b.target), lp);
        }
        r.setPadding(th.dp(14), th.dp(12), th.dp(14), th.dp(12));
        th.click(r, v -> a.startActivity(new Intent(a, AchievementsActivity.class)));
        rows.add(r);
        android.content.SharedPreferences prefs = a.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        if (!Reminder.on(a) && !prefs.getBoolean("remind_offer_off", false)) {
            android.widget.ImageView x = th.icon("close", th.secondary, 20);
            x.setPadding(th.dp(12), th.dp(12), th.dp(12), th.dp(12));
            x.setLayoutParams(new LinearLayout.LayoutParams(th.dp(44), th.dp(44)));
            x.setContentDescription(L.tr("Not now"));
            th.click(x, v -> {
                prefs.edit().putBoolean("remind_offer_off", true).apply();
                redraw.run();
            });
            LinearLayout bell = th.row("bell", Theme.RED, "Turn on a daily reminder", "It names your book and skips days you've met your goal", x);
            th.click(bell, v -> a.startActivity(new Intent(a, SettingsActivity.class).putExtra("ask", "reminder")));
            rows.add(bell);
        }
        return th.group(rows.toArray(new View[0]));
    }

    private void chooseGoal() {
        int[] options = {10, 15, 20, 30, 45, 60, 90};
        int now = ReadingData.goal(a);
        List<Sheet.Item> items = new ArrayList<>();
        for (int m : options) {
            items.add(new Sheet.Item(L.t("{0} minutes a day", m), m == now ? "target" : null, () -> {
                ReadingData.setGoal(a, m);
                redraw.run();
            }));
        }
        Sheet.menu(a, "Daily reading goal", items);
    }

    // ---- More to Explore ----

    View tiles() {
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout r1 = new LinearLayout(a), r2 = new LinearLayout(a);
        r1.addView(tile("dice", "فال حافظ", "Make a wish, then tap", 0xFFB04BD8, 0xFF6A3FD1,
                () -> a.startActivity(new Intent(a, PoemActivity.class).putExtra("mode", "faal"))), th.weighted(0));
        r1.addView(tile("globe", "Free Classics", "75,000 books from Gutenberg", 0xFF3D7BF0, 0xFF5A4FD6,
                () -> Page.openTab(a, "discover")), th.weighted(12));
        r2.addView(tile("highlighter", "Highlights", L.t("{0} saved", ReadingData.highlights(a, null).size()), 0xFFFF9F0A, 0xFFFF5E3A,
                () -> saved("highlights")), th.weighted(0));
        r2.addView(tile("star", "Words", L.t("{0} to learn", ReadingData.words(a).size()), 0xFF30B0C7, 0xFF2E7DD6,
                () -> saved("words")), th.weighted(12));
        grid.addView(r1);
        grid.addView(r2, th.fullWidth(12));
        return grid;
    }

    private void saved(String which) {
        a.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putString("saved_tab", which).apply();
        Page.openTab(a, "saved");
    }

    private View tile(String icon, String title, String sub, int from, int to, Runnable go) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(th.dp(16), th.dp(16), th.dp(16), th.dp(14));
        t.setMinimumHeight(th.dp(132));
        int fg = th.mono ? th.text : 0xFFFFFFFF;
        if (th.mono) {
            t.setBackground(th.surface(th.card, th.dp(16)));
        } else {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
            g.setCornerRadius(th.dp(16));
            t.setBackground(g);
        }
        t.addView(th.icon(icon, fg, 30));
        t.addView(new View(a), new LinearLayout.LayoutParams(1, 0, 1f));
        TextView name = th.text(title, 18, fg, false);
        name.setTypeface(L.font(true, "sans-serif"));
        t.addView(name, th.fullWidth(14));
        TextView s = th.text(sub, 13, th.mono ? th.secondary : 0xD9FFFFFF, false);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(s, th.fullWidth(3));
        th.click(t, v -> go.run());
        return t;
    }

    static final class Ring extends View {
        private final float done;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        Ring(Context c, float done, int color, int trackColor, int widthDp) {
            super(c);
            this.done = done;
            float w = c.getResources().getDisplayMetrics().density * widthDp;
            for (Paint p : new Paint[]{track, arc}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            track.setColor(trackColor);
            arc.setColor(color);
        }

        @Override
        protected void onDraw(Canvas c) {
            float pad = arc.getStrokeWidth() / 2 + 1;
            box.set(pad, pad, getWidth() - pad, getHeight() - pad);
            c.drawArc(box, 0, 360, false, track);
            if (done > 0) c.drawArc(box, -90, Math.max(2, 360 * done), false, arc);
        }
    }
}
