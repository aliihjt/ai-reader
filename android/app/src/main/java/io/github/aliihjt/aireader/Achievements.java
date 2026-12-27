package io.github.aliihjt.aireader;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Badges for reading, worked out from what the app already remembers (minutes, finished books, highlights, words).
 * A badge stays once it is earned. The web app has the same list (BADGES in web/index.html; a test compares them).
 */
final class Achievements {
    private static final String EARNED = "achievements";  // {"streak7": when}
    private static final String CELEBRATED = "goal_day";  // the last day the goal was celebrated

    private Achievements() {
    }

    static final class Badge {
        final String id, emoji, title, how, kind;
        final int target;

        Badge(String id, String emoji, String title, String how, String kind, int target) {
            this.id = id;
            this.emoji = emoji;
            this.title = title;
            this.how = how;
            this.kind = kind;
            this.target = target;
        }

        String howTo() {
            return L.t(how, target);
        }
    }

    static final Badge[] ALL = {
            new Badge("streak3", "🔥", "Warming up", "Meet your goal {0} days in a row", "streak", 3),
            new Badge("streak7", "🔥", "One full week", "Meet your goal {0} days in a row", "streak", 7),
            new Badge("streak30", "🔥", "A whole month", "Meet your goal {0} days in a row", "streak", 30),
            new Badge("streak100", "🔥", "Unstoppable", "Meet your goal {0} days in a row", "streak", 100),
            new Badge("hour1", "⏰", "First hour", "Read for {0} hour in total", "hours", 1),
            new Badge("hour10", "⏰", "Ten hours in", "Read for {0} hours in total", "hours", 10),
            new Badge("hour50", "⏰", "Bookworm", "Read for {0} hours in total", "hours", 50),
            new Badge("hour100", "⏰", "Master reader", "Read for {0} hours in total", "hours", 100),
            new Badge("day60", "🌊", "Deep dive", "Read {0} minutes in one day", "day", 60),
            new Badge("book1", "📖", "First book", "Finish {0} book", "books", 1),
            new Badge("book5", "📚", "A small shelf", "Finish {0} books", "books", 5),
            new Badge("book10", "📚", "A full shelf", "Finish {0} books", "books", 10),
            new Badge("book25", "📚", "Your own library", "Finish {0} books", "books", 25),
            new Badge("high10", "✏️", "Sharp eye", "Save {0} highlights", "highlights", 10),
            new Badge("high50", "✏️", "Quote hunter", "Save {0} highlights", "highlights", 50),
            new Badge("word20", "💬", "Word collector", "Save {0} words", "words", 20),
            new Badge("word100", "💬", "Walking dictionary", "Save {0} words", "words", 100)};

    /** How far the reader is, for each kind of badge. */
    static final class Progress {
        final int streak, hours, day, books, highlights, words;

        Progress(Context c) {
            streak = ReadingData.bestStreak(c);
            int total = 0, most = 0;
            for (int m : ReadingData.year(c)) {
                total += m;
                most = Math.max(most, m);
            }
            hours = total / 60;
            day = most;
            int done = 0;
            for (BooksActivity.Book b : BooksActivity.library(c)) if (b.done > 0) done++;
            books = done;
            highlights = ReadingData.highlights(c, null).size();
            words = ReadingData.words(c).size();
        }

        int of(Badge b) {
            switch (b.kind) {
                case "streak":
                    return streak;
                case "hours":
                    return hours;
                case "day":
                    return day;
                case "books":
                    return books;
                case "highlights":
                    return highlights;
                default:
                    return words;
            }
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
    }

    static JSONObject earned(Context c) {
        try {
            return new JSONObject(prefs(c).getString(EARNED, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    /** Badges reached since the last time; they are remembered as earned now. */
    static List<Badge> fresh(Context c) {
        JSONObject have = earned(c);
        Progress p = new Progress(c);
        List<Badge> out = new ArrayList<>();
        try {
            for (Badge b : ALL) {
                if (have.has(b.id) || p.of(b) < b.target) continue;
                have.put(b.id, System.currentTimeMillis());
                out.add(b);
            }
        } catch (JSONException e) {
            return out;
        }
        if (!out.isEmpty()) prefs(c).edit().putString(EARNED, have.toString()).apply();
        return out;
    }

    /** The badge that is nearest to being earned, or null when all are. */
    static Badge next(JSONObject have, Progress p) {
        Badge best = null;
        for (Badge b : ALL) {
            if (have.has(b.id) || p.of(b) >= b.target) continue;
            if (best == null || p.of(b) / (float) b.target > p.of(best) / (float) best.target) best = b;
        }
        return best;
    }

    /** On Home: a sheet when today's goal was reached or a badge was earned, once each. */
    static void celebrate(Activity a) {
        List<Badge> fresh = fresh(a);
        String today = ReadingData.today();
        boolean goal = ReadingData.minutes(a, 0) >= ReadingData.goal(a) && !today.equals(prefs(a).getString(CELEBRATED, ""));
        if (goal) prefs(a).edit().putString(CELEBRATED, today).apply();
        if (!goal && fresh.isEmpty()) return;
        Sheet s = Sheet.titled(a, goal ? "Goal reached!" : fresh.size() == 1 ? "New badge" : "New badges");
        TextView big = s.th.text(goal ? "🎉" : fresh.get(0).emoji, 64, s.th.text, false);
        big.setGravity(Gravity.CENTER);
        s.add(big, 4);
        if (goal) {
            int streak = ReadingData.streak(a);
            TextView t = s.th.text(L.t("You read {0} minutes today.", ReadingData.minutes(a, 0)), 20, s.th.text, true);
            t.setGravity(Gravity.CENTER);
            s.add(t, 12);
            TextView st = s.th.text(L.t(streak == 1 ? "🔥 {0} day in a row" : "🔥 {0} days in a row", streak), 16,
                    s.th.mono ? s.th.text : Theme.ORANGE, true);
            st.setGravity(Gravity.CENTER);
            s.add(st, 6);
        }
        if (!fresh.isEmpty()) {
            View[] rows = new View[fresh.size()];
            for (int i = 0; i < rows.length; i++) {
                Badge b = fresh.get(i);
                LinearLayout r = s.th.row(null, 0, b.title, b.howTo(), null);
                TextView e = s.th.text(b.emoji, 26, s.th.text, false);
                e.setPaddingRelative(0, 0, s.th.dp(14), 0);
                r.addView(e, 0);
                rows[i] = r;
            }
            s.add(s.th.group(rows), 18);
        }
        s.add(s.th.primaryButton("Keep going", v -> s.dismiss()), 18);
        s.show();
    }
}
