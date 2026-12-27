package io.github.aliihjt.aireader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

/** Run by test_mentions.py: a file with the name on the first line and one paragraph on each other line. */
public class MentionsCheck {
    public static void main(String[] a) throws Exception {
        String[] in = new String(Files.readAllBytes(Paths.get(a[0])), StandardCharsets.UTF_8).split("\n");
        Mentions m = new Mentions(in[0], Arrays.asList(in).subList(1, in.length));
        StringBuilder out = new StringBuilder(m.name + "\n" + m.count + "\n" + m.first + "\n" + m.last);
        for (String p : m.passages) out.append("\n").append(p);
        System.out.write(out.toString().getBytes(StandardCharsets.UTF_8));
        System.out.flush();
    }
}
