package io.github.aliihjt.aireader;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * What the reader remembers besides the page: minutes read per day (goal and
 * streak), highlights with notes, and saved words.
 */
final class ReadingData {
    static final String MINUTES = "read_minutes";   // {"2026-10-31": seconds}
    private static final String GOAL = "read_goal";         // minutes a day
    private static final String HIGHLIGHTS = "highlights";
    private static final String WORDS = "vocab";
    private static final String BOOKMARKS = "bookmarks";
    static final String[] COLORS = {"yellow", "green", "blue", "pink"};
    static final int[] PAINT = {0xFFFFE066, 0xFF9BE58F, 0xFF8FC8FF, 0xFFFFA3C2};

    private ReadingData() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
    }

    private static String day(Calendar cal) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    private static JSONObject obj(Context c, String key) {
        try {
            return new JSONObject(prefs(c).getString(key, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static JSONArray arr(Context c, String key) {
        try {
            return new JSONArray(prefs(c).getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    // ---- time and goal ----

    /** Adds reading time to today (ignores silly amounts: a reader left open overnight). */
    static void addSeconds(Context c, long seconds) {
        if (seconds < 5) return;
        seconds = Math.min(seconds, 2 * 60 * 60);
        JSONObject all = obj(c, MINUTES);
        String today = day(Calendar.getInstance());
        try {
            all.put(today, all.optLong(today) + seconds);
            // keep a year
            Calendar old = Calendar.getInstance();
            old.add(Calendar.DAY_OF_YEAR, -370);
            String cut = day(old);
            List<String> drop = new ArrayList<>();
            for (java.util.Iterator<String> it = all.keys(); it.hasNext(); ) {
                String k = it.next();
                if (k.compareTo(cut) < 0) drop.add(k);
            }
            for (String k : drop) all.remove(k);
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString(MINUTES, all.toString()).apply();
    }

    static int goal(Context c) {
        return prefs(c).getInt(GOAL, 20);
    }

    static void setGoal(Context c, int minutes) {
        prefs(c).edit().putInt(GOAL, Math.max(5, Math.min(240, minutes))).apply();
    }

    /** Minutes read on a day, 0 = today, 1 = yesterday… */
    static int minutes(Context c, int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return (int) (obj(c, MINUTES).optLong(day(cal)) / 60);
    }

    static String today() {
        return day(Calendar.getInstance());
    }

    /** Minutes of each remembered day (about a year), in no order. */
    static List<Integer> year(Context c) {
        List<Integer> out = new ArrayList<>();
        JSONObject all = obj(c, MINUTES);
        for (java.util.Iterator<String> it = all.keys(); it.hasNext(); ) out.add((int) (all.optLong(it.next()) / 60));
        return out;
    }

    /** Whole days since the last reading (0 = today), or -1 when there is none. */
    static int daysAway(Context c) {
        for (int d = 0; d < 370; d++) if (minutes(c, d) > 0) return d;
        return -1;
    }

    /** Days in a row the goal was met, counting today only once it is met. */
    static int streak(Context c) {
        int goal = goal(c), n = 0;
        for (int d = minutes(c, 0) >= goal ? 0 : 1; d < 370 && minutes(c, d) >= goal; d++) n++;
        return n;
    }

    /** The last 7 days, oldest first. */
    static int[] week(Context c) {
        int[] w = new int[7];
        for (int i = 0; i < 7; i++) w[i] = minutes(c, 6 - i);
        return w;
    }

    static String weekdayLetter(int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("EEEEE", L.locale()).format(cal.getTime());
    }

    // ---- stats ----

    /** The calendar shown on screen: the Iranian (Solar Hijri) one in Persian. */
    static android.icu.util.ULocale calendarLocale() {
        return L.fa ? new android.icu.util.ULocale("fa_IR@calendar=persian") : android.icu.util.ULocale.forLocale(L.locale());
    }

    static android.icu.util.Calendar calendar() {
        return android.icu.util.Calendar.getInstance(calendarLocale());
    }

    /** Minutes read in each of the last n calendar months, oldest first; their names go in labels. */
    static int[] months(Context c, int n, String[] labels) {
        android.icu.util.Calendar cal = calendar();
        int now = cal.get(android.icu.util.Calendar.YEAR) * 12 + cal.get(android.icu.util.Calendar.MONTH);
        android.icu.text.SimpleDateFormat name = new android.icu.text.SimpleDateFormat("MMM", calendarLocale());
        long[] secs = new long[n];
        SimpleDateFormat key = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        JSONObject all = obj(c, MINUTES);
        for (java.util.Iterator<String> it = all.keys(); it.hasNext(); ) {
            String k = it.next();
            try {
                Date d = key.parse(k);
                if (d == null) continue;
                cal.setTime(d);
                int ago = now - (cal.get(android.icu.util.Calendar.YEAR) * 12 + cal.get(android.icu.util.Calendar.MONTH));
                if (ago >= 0 && ago < n) secs[n - 1 - ago] += all.optLong(k);
            } catch (java.text.ParseException ignored) {
            }
        }
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            out[i] = (int) (secs[i] / 60);
            cal.setTimeInMillis(System.currentTimeMillis());
            cal.set(android.icu.util.Calendar.DAY_OF_MONTH, 1);
            cal.add(android.icu.util.Calendar.MONTH, -(n - 1 - i));
            if (labels != null) labels[i] = name.format(cal.getTime());
        }
        return out;
    }

    /** "45 min", "2 h 5 min". */
    static String duration(int minutes) {
        if (minutes < 60) return L.t("{0} min", minutes);
        return minutes % 60 == 0 ? L.t("{0} h", minutes / 60) : L.t("{0} h {1} min", minutes / 60, minutes % 60);
    }

    /** Minutes read in the last n days, today included. */
    static int lastDays(Context c, int n) {
        int m = 0;
        for (int d = 0; d < n; d++) m += minutes(c, d);
        return m;
    }

    /** Days with any reading in the last year. */
    static int daysRead(Context c) {
        int n = 0;
        for (int d = 0; d < 365; d++) if (minutes(c, d) > 0) n++;
        return n;
    }

    /** The longest run of days that met the goal, in the last year. */
    static int bestStreak(Context c) {
        int goal = goal(c), best = 0, run = 0;
        for (int d = 0; d < 370; d++) {
            run = minutes(c, d) >= goal ? run + 1 : 0;
            best = Math.max(best, run);
        }
        return best;
    }

    // ---- bookmarks ----

    static final class Bookmark {
        final String book, title, text;
        final int part, pos;
        final long time;

        Bookmark(JSONObject o) {
            book = o.optString("book");
            title = o.optString("title");
            text = o.optString("text");
            part = o.optInt("part");
            pos = o.optInt("pos");
            time = o.optLong("time");
        }
    }

    static void addBookmark(Context c, String book, String title, int part, int pos, String text) {
        JSONArray all = arr(c, BOOKMARKS);
        try {
            all.put(new JSONObject().put("book", book).put("title", title).put("part", part).put("pos", pos)
                    .put("text", text == null ? "" : text).put("time", System.currentTimeMillis()));
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString(BOOKMARKS, all.toString()).apply();
    }

    static void removeBookmark(Context c, long time) {
        JSONArray all = arr(c, BOOKMARKS), kept = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && o.optLong("time") != time) kept.put(o);
        }
        prefs(c).edit().putString(BOOKMARKS, kept.toString()).apply();
    }

    /** One book's bookmarks, in reading order. */
    static List<Bookmark> bookmarks(Context c, String book) {
        List<Bookmark> out = new ArrayList<>();
        JSONArray all = arr(c, BOOKMARKS);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && book.equals(o.optString("book"))) out.add(new Bookmark(o));
        }
        out.sort((a, b) -> a.part != b.part ? Integer.compare(a.part, b.part) : Integer.compare(a.pos, b.pos));
        return out;
    }

    // ---- highlights ----

    static final class Highlight {
        final String book, title, text, color, note;
        final int part;
        final long time;

        Highlight(JSONObject o) {
            book = o.optString("book");
            title = o.optString("title");
            text = o.optString("text");
            color = o.optString("color", "yellow");
            note = o.optString("note");
            part = o.optInt("part");
            time = o.optLong("time");
        }
    }

    static void addHighlight(Context c, String book, String title, int part, String text, String color, String note) {
        JSONArray all = arr(c, HIGHLIGHTS);
        try {
            all.put(new JSONObject().put("book", book).put("title", title).put("part", part).put("text", text)
                    .put("color", color).put("note", note == null ? "" : note).put("time", System.currentTimeMillis()));
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString(HIGHLIGHTS, all.toString()).apply();
    }

    static void removeHighlight(Context c, long time) {
        JSONArray all = arr(c, HIGHLIGHTS), kept = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && o.optLong("time") != time) kept.put(o);
        }
        prefs(c).edit().putString(HIGHLIGHTS, kept.toString()).apply();
    }

    /** All highlights (book = null) or one book's, oldest first. */
    static List<Highlight> highlights(Context c, String book) {
        List<Highlight> out = new ArrayList<>();
        JSONArray all = arr(c, HIGHLIGHTS);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && (book == null || book.equals(o.optString("book")))) out.add(new Highlight(o));
        }
        return out;
    }

    static int paint(String color) {
        for (int i = 0; i < COLORS.length; i++) if (COLORS[i].equals(color)) return PAINT[i];
        return PAINT[0];
    }

    /** One book's highlights and notes as Markdown, ready for Notes, Obsidian or a computer. */
    static String markdown(Context c, String book, String title) {
        StringBuilder md = new StringBuilder("# ").append(title).append("\n\n");
        String date = L.fa  // the Iranian (Solar Hijri) calendar in Persian
                ? android.icu.text.DateFormat.getDateInstance(android.icu.text.DateFormat.LONG,
                        new android.icu.util.ULocale("fa_IR@calendar=persian")).format(new Date())
                : new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(new Date());
        md.append("_").append(L.t("Highlights from AI Reader, {0}", date)).append("_\n\n");
        int part = -1;
        for (Highlight h : highlights(c, book)) {
            if (h.part != part) {
                part = h.part;
                md.append("## ").append(L.t("Part {0}", part + 1)).append("\n\n");
            }
            md.append("> ").append(h.text.replace("\n", "\n> ")).append("\n");
            if (!h.note.isEmpty()) md.append("\n").append(h.note).append("\n");
            md.append("\n");
        }
        return md.toString();
    }

    // ---- saved words ----

    static final class Word {
        final String word, sentence, book;
        final long time;

        Word(JSONObject o) {
            word = o.optString("word");
            sentence = o.optString("sentence");
            book = o.optString("book");
            time = o.optLong("time");
        }
    }

    static boolean addWord(Context c, String word, String sentence, String book) {
        JSONArray all = arr(c, WORDS);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && o.optString("word").equalsIgnoreCase(word)) return false;
        }
        try {
            all.put(new JSONObject().put("word", word).put("sentence", sentence == null ? "" : sentence)
                    .put("book", book == null ? "" : book).put("time", System.currentTimeMillis()));
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString(WORDS, all.toString()).apply();
        return true;
    }

    static void removeWord(Context c, long time) {
        JSONArray all = arr(c, WORDS), kept = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && o.optLong("time") != time) kept.put(o);
        }
        prefs(c).edit().putString(WORDS, kept.toString()).apply();
    }

    /** Newest first. */
    static List<Word> words(Context c) {
        List<Word> out = new ArrayList<>();
        JSONArray all = arr(c, WORDS);
        for (int i = all.length() - 1; i >= 0; i--) {
            JSONObject o = all.optJSONObject(i);
            if (o != null) out.add(new Word(o));
        }
        return out;
    }

    /** True when the text is mostly Persian / Arabic script. */
    static boolean persian(String s) {
        int fa = 0, latin = 0;
        for (int i = 0; i < s.length() && i < 2000; i++) {
            char ch = s.charAt(i);
            if (ch >= 0x0600 && ch <= 0x06FF || ch >= 0xFB50 && ch <= 0xFEFF) fa++;
            else if (Character.isLetter(ch)) latin++;
        }
        return fa > latin;
    }
}
