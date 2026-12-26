package io.github.aliihjt.aireader;

import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Run by test_passage.py. */
public class PassageCheck {
    static void is(String what, Object got, Object want) {
        if (!got.equals(want)) throw new AssertionError(what + "\n got: " + got + "\nwant: " + want);
    }

    public static void main(String[] a) throws Exception {
        String fa = "می‌خواهم بدانم این جمله یعنی چه؟ کتاب‌ها را دوست دارم.";
        is("utf-8", Passage.decode(fa.getBytes(StandardCharsets.UTF_8)), fa);
        is("bom", Passage.decode(("\uFEFF" + fa).getBytes(StandardCharsets.UTF_8)), fa);
        is("utf-16", Passage.decode(fa.getBytes(StandardCharsets.UTF_16)), fa);
        String old = "سلام دنيا، گچپژ";
        is("windows-1256", Passage.decode(old.getBytes(Charset.forName("windows-1256"))), old);
        is("windows-1252", Passage.decode("café naïve".getBytes(Charset.forName("windows-1252"))), "café naïve");
        byte[] b = fa.getBytes(StandardCharsets.UTF_8);
        is("cut inside a letter", fa.startsWith(Passage.decode(Arrays.copyOf(b, 7))), true);
        is("letter shapes", Passage.clean("\uFEB3\uFEFC\uFEE1"), "سلام");
        is("half-space stays", Passage.clean("می\u200Cشود\u00AD"), "می\u200Cشود");
        is("short", Passage.forAddress(fa), fa);
        String shorter = Passage.forAddress(("Explain this.\n\n---\n" + fa + " ").repeat(80));
        is("fits", URLEncoder.encode(shorter, "UTF-8").replace("+", "%20").length() <= Passage.ADDRESS + 20, true);
        is("ends at a sentence", shorter.matches("(?s).*[.؟?\\-] …"), true);
        System.out.println(a.length > 0 ? Passage.script(Integer.parseInt(a[0]), Integer.parseInt(a[1])) : "ok");
    }
}
