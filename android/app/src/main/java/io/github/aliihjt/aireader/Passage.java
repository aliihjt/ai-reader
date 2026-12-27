package io.github.aliihjt.aireader;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/** Book text on its way to the AI: the right part of the book, whole and readable. No Android classes, so tests can run it. */
final class Passage {
    /** A chapter up to this long is sent whole. */
    static final int WHOLE = 12_000;
    /** The longest question in a web address, counted after encoding: a Persian letter takes 6, an English one 1. */
    static final int ADDRESS = 8_000;

    private Passage() {
    }

    /**
     * JavaScript for the text the reader is at: a short chapter whole; in a long one (a text book is one
     * long part) the paragraphs from the top of the screen on, `after` characters, and `before` from above it.
     */
    static String script(int before, int after) {
        return "(function(before,after){var all=(document.body.innerText||'').trim();if(all.length<=" + WHOLE + ")return all;"
                + "var q='p,h1,h2,h3,h4,h5,h6,li,blockquote,pre,dd,dt,td,figcaption,div',b=[],at=-1;"
                + "document.body.querySelectorAll(q).forEach(function(e){if(e.querySelector(q))return;var t=(e.innerText||'').trim();"
                + "if(!t)return;if(at<0&&e.getBoundingClientRect().bottom>4)at=b.length;b.push(t);});"
                + "if(!b.length)return all.substring(0,after);if(at<0)at=b.length-1;"
                + "var out=[],n=0,i=at;for(;i<b.length&&n<after;i++){out.push(b[i]);n+=b[i].length;}"
                + "if(n<2000)before=Math.max(before,4000);"
                + "for(i=at-1,n=0;i>=0&&n<before;i--){out.unshift(b[i]);n+=b[i].length;}"
                + "return out.join('\\n\\n').substring(0,20000);})(" + before + "," + after + ")";
    }

    /**
     * JavaScript for the paragraphs of this part down to the bottom of the screen, as a JSON list; one that runs off
     * the screen is cut there. The same as readSoFar() in web/index.html.
     */
    static final String READ_SO_FAR = "JSON.stringify((function readSoFar(root, limit) {var q = \"p,h1,h2,h3,h4,h5,h6,li,blockquote,pre,dd,dt,td,figcaption,di"
            + "v\", out = [];var list = [...root.querySelectorAll(q)].filter(e => !e.querySelector(q) && e.textContent.trim());for (va"
            + "r e of list.length ? list : [root]) {var box = e.getBoundingClientRect();if (!box.height) continue;if (box.top >= limi"
            + "t) break;if (box.bottom <= limit) { out.push(e.textContent); continue; }var walk = document.createTreeWalker(e, NodeFi"
            + "lter.SHOW_TEXT), r = document.createRange();var s = \"\";while (walk.nextNode()) {var n = walk.currentNode, to = k => { "
            + "r.setStart(n, 0); r.setEnd(n, k); return r.getBoundingClientRect().bottom <= limit; };var lo = 0, hi = n.length;while "
            + "(lo < hi) { var mid = (lo + hi + 1) >> 1; if (to(mid)) lo = mid; else hi = mid - 1; }s += n.nodeValue.slice(0, lo);if "
            + "(lo < n.length) break;}out.push(s); break;}return out;})(document.body,innerHeight))";

    /** Joined-up Persian letters some old e-books store as separate shapes become normal letters; hidden marks go. */
    static String clean(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0xFB50 && c <= 0xFDFF || c >= 0xFE70 && c <= 0xFEFC) out.append(Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFKC));
            else if (c == 0x00A0) out.append(' ');
            else if (c != 0x00AD && c != 0xFEFF && c != 0xFFFC) out.append(c);
        }
        return out.toString().replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
    }

    /** The question, or as much of it as a web address can hold, ending at a sentence or a word. */
    static String forAddress(String q) {
        int cost = 0, i = 0;
        while (i < q.length()) {
            int cp = q.codePointAt(i);
            boolean plain = cp < 128 && (Character.isLetterOrDigit(cp) || "_-!.~'()*".indexOf(cp) >= 0);
            cost += plain ? 1 : cp < 0x80 ? 3 : cp < 0x800 ? 6 : cp < 0x10000 ? 9 : 12;
            if (cost > ADDRESS) break;
            i += Character.charCount(cp);
        }
        if (i >= q.length()) return q;
        int cut = i;
        for (int j = i - 1; j > i - 400 && j > 0; j--) {
            if (".!?؟\n".indexOf(q.charAt(j)) >= 0) return q.substring(0, j + 1).trim() + " …";
            if (cut == i && q.charAt(j) == ' ') cut = j;
        }
        return q.substring(0, cut).trim() + " …";
    }

    /** A text file's words: UTF-8, UTF-16, or the old Windows Persian/Arabic encoding. */
    static String decode(byte[] b) {
        if (b.length >= 2 && (b[0] == (byte) 0xFF && b[1] == (byte) 0xFE || b[0] == (byte) 0xFE && b[1] == (byte) 0xFF)) {
            return new String(b, StandardCharsets.UTF_16);
        }
        int n = b.length;  // a very big file may be cut inside a letter
        for (int k = 1; k <= 3 && k < b.length; k++) {
            int c = b[b.length - k] & 0xFF;
            if (c < 0x80) break;
            if (c >= 0xC0) {
                if (k < (c >= 0xF0 ? 4 : c >= 0xE0 ? 3 : 2)) n = b.length - k;
                break;
            }
        }
        try {
            String s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b, 0, n)).toString();
            return s.startsWith("\uFEFF") ? s.substring(1) : s;
        } catch (CharacterCodingException e) {
            String old = new String(b, Charset.forName("windows-1256"));
            int arabic = 0, latin = 0;
            for (int i = 0; i < old.length(); i++) {
                char c = old.charAt(i);
                if (c >= 0x0600 && c <= 0x06FF) arabic++;
                else if (c < 128 && Character.isLetter(c)) latin++;
            }
            return arabic > latin ? old : new String(b, Charset.forName("windows-1252"));
        }
    }
}
