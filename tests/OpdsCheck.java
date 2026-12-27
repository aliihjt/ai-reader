package io.github.aliihjt.aireader;

import java.io.InputStream;
import java.io.PrintStream;
import java.net.HttpURLConnection;

/** Runs Opds.java from tests/test_opds.py: a command, then its arguments. Prints one line for each thing found. */
public final class OpdsCheck {
    public static void main(String[] a) throws Exception {
        PrintStream out = new PrintStream(System.out, true, "UTF-8");
        try {
            switch (a[0]) {
                case "address":
                    for (int i = 1; i < a.length; i++) out.println(Opds.address(a[i]));
                    break;
                case "digest":
                    out.println(Opds.digest(Opds.challenge(a[1]), a[2], a[3], "GET", a[4], a[5]));
                    break;
                case "find":
                    out.println(new Opds.Server(a[1], a[2], a[3]).find());
                    break;
                case "feed":
                    print(out, new Opds.Server(a[1], a[2], a[3]).feed(a[4]));
                    break;
                case "search": {
                    Opds.Server s = new Opds.Server(a[1], a[2], a[3]);
                    print(out, s.search(s.feed(a[1]), a[4]));
                    break;
                }
                case "get": {
                    HttpURLConnection c = new Opds.Server(a[1], a[2], a[3]).open(a[4]);
                    byte[] b = new byte[4096];
                    try (InputStream in = c.getInputStream()) {
                        out.println(Opds.looksRight(b, in.read(b), a[5]));
                    }
                    break;
                }
                default:
                    throw new IllegalArgumentException(a[0]);
            }
        } catch (java.io.IOException e) {
            out.println("ERROR " + e.getClass().getSimpleName() + (e instanceof Opds.LoginNeeded ? " " + ((Opds.LoginNeeded) e).refused : ""));
        }
    }

    private static void print(PrintStream out, Opds.Feed f) {
        out.println("feed|" + f.title + "|" + f.next);
        for (Opds.Entry e : f.entries) {
            out.println((e.isBook() ? "book|" : "folder|") + e.title + "|" + e.author + "|" + (e.isBook() ? e.type + "|" + e.file : e.open)
                    + "|" + e.other + "|" + e.thumb + "|" + e.about.replace("\n", "/"));
        }
    }
}
