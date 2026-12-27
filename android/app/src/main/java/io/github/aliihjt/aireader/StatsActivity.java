package io.github.aliihjt.aireader;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Reading Stats: minutes per day and per month as bars, streaks, and the books finished this year. */
public class StatsActivity extends Page {

    @Override
    protected String title() {
        return "Reading Stats";
    }

    @Override
    protected String backLabel() {
        return "Home";
    }

    @Override
    protected void build() {
        int goal = ReadingData.goal(this);
        List<BooksActivity.Book> finished = finishedThisYear();

        LinearLayout top = new LinearLayout(this);
        top.addView(tile("This week", ReadingData.duration(ReadingData.lastDays(this, 7))), th.weighted(0));
        String[] names = new String[12];
        int[] months = ReadingData.months(this, 12, names);
        top.addView(tile("This month", ReadingData.duration(months[11])), th.weighted(12));
        top.addView(tile("Finished this year", L.num(finished.size())), th.weighted(12));
        add(top, 4);

        add(heading("Last 7 days", null), 0);
        int[] week = ReadingData.week(this);
        String[] days = new String[7];
        boolean[] met = new boolean[7];
        for (int i = 0; i < 7; i++) {
            days[i] = ReadingData.weekdayLetter(6 - i);
            met[i] = week[i] >= goal;
        }
        LinearLayout weekCard = th.card();
        weekCard.setPadding(th.dp(16), th.dp(14), th.dp(16), th.dp(14));
        weekCard.addView(bars(week, days, met));
        weekCard.addView(th.caption(L.t("Darker bars met your goal of {0} minutes.", goal)), th.fullWidth(10));
        add(weekCard, 0);

        add(heading("Last 12 months", null), 0);
        LinearLayout monthCard = th.card();
        monthCard.setPadding(th.dp(16), th.dp(14), th.dp(16), th.dp(14));
        monthCard.addView(bars(months, names, null));
        int year = 0;
        for (int m : months) year += m;
        monthCard.addView(th.caption(L.t("{0} in the last 12 months", ReadingData.duration(year))), th.fullWidth(10));
        add(monthCard, 0);

        add(heading("Streaks", null), 0);
        int streak = ReadingData.streak(this), best = ReadingData.bestStreak(this);
        add(th.group(
                th.row("target", Theme.ORANGE, "Current streak", null, value(L.t(streak == 1 ? "{0} day" : "{0} days", streak))),
                th.row("star", Theme.YELLOW, "Best streak", null, value(L.t(best == 1 ? "{0} day" : "{0} days", best))),
                th.row("chart", Theme.BLUE, "Days you read", "In the last year", value(L.num(ReadingData.daysRead(this)))),
                badges()), 0);

        add(heading("Finished this year", null), 0);
        if (finished.isEmpty()) {
            add(th.caption("Books you finish appear here."), 0);
        } else {
            android.icu.text.DateFormat when = android.icu.text.DateFormat.getDateInstance(android.icu.text.DateFormat.MEDIUM,
                    ReadingData.calendarLocale());
            LinearLayout[] rows = new LinearLayout[finished.size()];
            for (int i = 0; i < rows.length; i++) {
                BooksActivity.Book b = finished.get(i);
                rows[i] = th.row("book", Theme.GREEN, b.title, when.format(new java.util.Date(b.done)), th.chevron());
                rows[i].setBackground(th.pressable(0, 0));
                th.click(rows[i], v -> BooksActivity.open(this, b));
            }
            add(th.group(rows), 0);
        }
    }

    private View badges() {
        LinearLayout r = th.row("star", Theme.PINK, "Badges",
                L.t("{0} of {1} earned", Achievements.earned(this).length(), Achievements.ALL.length), th.chevron());
        r.setBackground(th.pressable(0, 0));
        th.click(r, v -> startActivity(new android.content.Intent(this, AchievementsActivity.class)));
        return r;
    }

    private List<BooksActivity.Book> finishedThisYear() {
        android.icu.util.Calendar cal = ReadingData.calendar();
        int year = cal.get(android.icu.util.Calendar.YEAR);
        List<BooksActivity.Book> out = new ArrayList<>();
        for (BooksActivity.Book b : BooksActivity.library(this)) {
            if (b.done <= 0) continue;
            cal.setTimeInMillis(b.done);
            if (cal.get(android.icu.util.Calendar.YEAR) == year) out.add(b);
        }
        out.sort((a, b) -> Long.compare(b.done, a.done));
        return out;
    }

    private TextView value(String s) {
        return th.text(s, 16, th.secondary, false);
    }

    private View tile(String label, String value) {
        LinearLayout t = th.card();
        t.setPadding(th.dp(14), th.dp(14), th.dp(14), th.dp(14));
        TextView l = th.text(label, 13, th.secondary, false);
        fit(l, 13);
        t.addView(l, new LinearLayout.LayoutParams(-1, th.dp(19)));
        TextView v = th.text(value, 22, th.text, false);
        v.setTypeface(L.font(true, "sans-serif"));
        fit(v, 22);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, th.dp(32));
        p.topMargin = th.dp(3);
        t.addView(v, p);
        return t;
    }

    /** One line that gets smaller instead of being cut off ("۳ ساعت و ۲ دقیقه" in a narrow tile). */
    private static void fit(TextView t, int sp) {
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(8, sp, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    /** A bar per value, labels underneath; strong[i] (or the last bar when null) in the full accent colour. */
    private View bars(int[] values, String[] labels, boolean[] strong) {
        LinearLayout chart = new LinearLayout(this);
        chart.setGravity(Gravity.BOTTOM);
        int max = 1;
        for (int v : values) max = Math.max(max, v);
        for (int i = 0; i < values.length; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView n = th.text(values[i] > 0 ? L.num(values[i]) : "", 10, th.secondary, false);
            n.setSingleLine(true);
            col.addView(n);
            FrameLayout area = new FrameLayout(this);
            View bar = new View(this);
            boolean on = strong == null ? i == values.length - 1 : strong[i];
            int color = th.mono ? (on ? th.text : th.secondary) : on ? th.accent : Theme.alpha(th.accent, 0x66);
            bar.setBackground(Theme.round(values[i] > 0 ? color : (th.mono ? th.fill : Theme.alpha(th.secondary, 0x22)), th.dp(4)));
            int h = values[i] > 0 ? Math.max(th.dp(4), th.dp(120) * values[i] / max) : th.dp(3);
            area.addView(bar, new FrameLayout.LayoutParams(-1, h, Gravity.BOTTOM));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(th.dp(values.length > 7 ? 18 : 26), th.dp(120));
            alp.topMargin = th.dp(3);
            col.addView(area, alp);
            TextView l = th.text(labels[i], 10.5f, th.secondary, false);
            l.setSingleLine(true);
            l.setPadding(0, th.dp(5), 0, 0);
            col.addView(l);
            col.setContentDescription(labels[i] + ": " + ReadingData.duration(values[i]));
            chart.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        return chart;
    }
}
