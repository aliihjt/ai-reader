package io.github.aliihjt.aireader;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** Badges: the earned ones in colour, the others with how far you are. */
public class AchievementsActivity extends Page {

    @Override
    protected String title() {
        return "Badges";
    }

    @Override
    protected void build() {
        Achievements.fresh(this);
        JSONObject have = Achievements.earned(this);
        Achievements.Progress p = new Achievements.Progress(this);
        add(th.caption(L.t("{0} of {1} earned", have.length(), Achievements.ALL.length)), 0);
        android.icu.text.DateFormat when = android.icu.text.DateFormat.getDateInstance(android.icu.text.DateFormat.MEDIUM,
                ReadingData.calendarLocale());
        int columns = getResources().getDisplayMetrics().widthPixels >= th.dp(560) ? 3 : 2;
        LinearLayout row = null;
        for (int i = 0; i < Achievements.ALL.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                add(row, 12);
            }
            Achievements.Badge b = Achievements.ALL[i];
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (i % columns > 0) lp.setMarginStart(th.dp(12));
            row.addView(card(b, have.has(b.id) ? when.format(new java.util.Date(have.optLong(b.id))) : null, p.of(b)), lp);
        }
        for (int i = Achievements.ALL.length; row != null && i % columns != 0; i++) {  // keeps the last row's cards the same width
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.setMarginStart(th.dp(12));
            row.addView(new View(this), lp);
        }
    }

    private View card(Achievements.Badge b, String date, int now) {
        LinearLayout c = th.card();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(th.dp(12), th.dp(16), th.dp(12), th.dp(14));
        TextView e = th.text(b.emoji, 32, th.text, false);
        e.setGravity(Gravity.CENTER);
        e.setBackground(Theme.round(th.mono ? th.fill : date != null ? Theme.alpha(Theme.ORANGE, 0x33) : Theme.alpha(th.secondary, 0x1A), th.dp(34)));
        if (date == null) e.setAlpha(0.45f);
        c.addView(e, new LinearLayout.LayoutParams(th.dp(68), th.dp(68)));
        TextView t = th.text(b.title, 16, th.text, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t, th.fullWidth(10));
        TextView how = th.caption(b.howTo());
        how.setGravity(Gravity.CENTER);
        c.addView(how, th.fullWidth(4));
        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        if (date != null) {
            TextView d = th.text("✓ " + date, 13, th.mono ? th.text : Theme.ORANGE, true);
            d.setGravity(Gravity.CENTER);
            c.addView(d, th.fullWidth(10));
        } else {
            LinearLayout.LayoutParams lp = th.fullWidth(10);
            lp.height = th.dp(5);
            c.addView(th.meter(now / (float) b.target), lp);
            TextView n = th.text(L.t("{0} of {1}", Math.min(now, b.target), b.target), 12, th.secondary, false);
            n.setGravity(Gravity.CENTER);
            c.addView(n, th.fullWidth(5));
        }
        return c;
    }
}
