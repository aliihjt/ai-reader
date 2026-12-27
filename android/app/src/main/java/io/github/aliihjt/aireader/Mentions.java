package io.github.aliihjt.aireader;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * "Who is this character again?": where a name comes up in the text read so far, and the question for the AI.
 * The same as mentions() and whoQuestion() in web/index.html. No Android classes, so tests can run it.
 */
final class Mentions {
    /** A paragraph up to this long goes to the AI whole; from a longer one, the text around the name. */
    private static final int WHOLE = 600;
    /** About how much of the book is sent. */
    private static final int BUDGET = 6_000;

    final String name;
    int count;
    /** Passages in book order: how the character came in, then the latest ones. */
    final List<String> passages = new ArrayList<>();
    String first = "", last = "";

    /** @param read the paragraphs the reader has already seen, and nothing after them */
    Mentions(String name, List<String> read) {
        this.name = tidy(name);
        String want = fold(this.name);
        if (want.isEmpty()) return;
        boolean anyCase = want.equals(lower(want)) || want.equals(want.toUpperCase(java.util.Locale.ROOT));  // typed as "alice", or picked from a heading
        if (anyCase) want = lower(want);
        String caps = want.toUpperCase(java.util.Locale.ROOT);
        List<String> all = new ArrayList<>();
        for (String block : read) {
            String text = block.replaceAll("\\s+", " ").trim(), low = fold(text);
            if (anyCase) low = lower(low);
            int end = -1;
            for (int at = next(low, want, caps, 0); at >= 0; at = next(low, want, caps, at + want.length())) {
                count++;
                if (first.isEmpty()) first = around(text, at, want.length(), 60, 110);
                last = around(text, at, want.length(), 60, 110);
                if (text.length() <= WHOLE) {
                    if (end < 0) all.add(text);
                    end = text.length();
                } else if (at >= end) {
                    all.add(around(text, at, want.length(), 200, 400));
                    end = at + 400;
                }
            }
        }
        TreeSet<Integer> pick = new TreeSet<>();
        int size = 0;
        for (int i = 0; i < all.size() && i < 3; i++) {
            pick.add(i);
            size += all.get(i).length();
        }
        for (int i = all.size() - 1; i >= 3 && size + all.get(i).length() <= BUDGET; i--) {
            pick.add(i);
            size += all.get(i).length();
        }
        for (int i : pick) passages.add(all.get(i));
    }

    /** A name as it was selected, without the marks around it: “Alice’s” is Alice. */
    static String tidy(String s) {
        return s.replaceAll("\\s+", " ").replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", "").replaceAll("['’]s$", "");
    }

    /** A few words, so it can be a name. */
    static boolean canBeName(String s) {
        String n = tidy(s);
        return n.length() > 1 && n.length() <= 40 && n.split(" ").length <= 4;
    }

    /** Arabic and Persian forms of the same letter count as one; the length stays the same. */
    private static String fold(String s) {
        return s.replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک').replace('’', '\'').replace('‘', '\'');
    }

    private static String lower(String s) {  // letter by letter: the length must stay the same
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) c[i] = Character.toLowerCase(c[i]);
        return new String(c);
    }

    /** The next whole-word match ("Ann" is not in "Anna"), also in capitals as in a heading. */
    private static int next(String text, String want, String caps, int from) {
        for (int at = from; ; at++) {
            int a = text.indexOf(want, at), b = caps.equals(want) ? -1 : text.indexOf(caps, at);
            at = a < 0 ? b : b < 0 ? a : Math.min(a, b);
            if (at < 0) return -1;
            int end = at + want.length();
            if ((at == 0 || !Character.isLetterOrDigit(text.charAt(at - 1)))
                    && (end >= text.length() || !Character.isLetterOrDigit(text.charAt(end)))) return at;
        }
    }

    private static String around(String text, int at, int length, int before, int after) {
        int a = Math.max(0, at - before), b = Math.min(text.length(), at + length + after);
        if (a > 0) {
            int space = text.indexOf(' ', a);
            if (space >= 0 && space < at) a = space + 1;
        }
        if (b < text.length()) {
            int space = text.lastIndexOf(' ', b);
            if (space > at + length) b = space;
        }
        return (a > 0 ? "… " : "") + text.substring(a, b) + (b < text.length() ? " …" : "");
    }

    String question(String title, boolean persian) {
        return "Who is “" + name + "” in “" + title + "”? I am in the middle of this book and forgot. "
                + "Below are passages with this name, all from the part I have already read. Use only these passages. "
                + "Do not tell me anything that happens later, even if you know the book. "
                + "In a few short sentences: who they are, how they are connected to the others, and what they have done so far. "
                + "If the passages don't say, tell me that." + (persian ? "\n\nAnswer in Persian (فارسی)." : "")
                + "\n\n---\n" + String.join("\n\n", passages);
    }
}
