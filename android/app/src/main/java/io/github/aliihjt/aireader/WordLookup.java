package io.github.aliihjt.aireader;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * A word you tapped: translate or look it up with the apps on the tablet
 * (Google Translate, a dictionary…), Wiktionary, the AI (Claude, ChatGPT or Gemini), or keep it in Words.
 */
final class WordLookup {
    private WordLookup() {
    }

    static void show(Activity a, String word, String sentence, String book) {
        word = word.trim().replaceAll("^[\\p{Punct}«»“”‘’]+|[\\p{Punct}«»“”‘’،؛؟]+$", "");
        if (word.isEmpty()) return;
        String w = word;
        boolean fa = ReadingData.persian(w);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        List<String> icons = new ArrayList<>();

        // apps that offer "Translate" / "Define" in Android's text menu
        Intent process = new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, w).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true);
        for (ResolveInfo r : a.getPackageManager().queryIntentActivities(process, 0)) {
            if (r.activityInfo.packageName.equals(a.getPackageName())) continue;
            String name = String.valueOf(r.loadLabel(a.getPackageManager()));
            labels.add(name);
            icons.add("globe");
            actions.add(() -> a.startActivity(new Intent(process)
                    .setClassName(r.activityInfo.packageName, r.activityInfo.name)));
        }
        icons.add("sparkles");
        String question = fa
                ? "What does the Persian word «" + w + "» mean? Give the English meaning, a short explanation and an example."
                + (sentence.isEmpty() ? "" : "\n\nIt appears here: " + sentence)
                : "Explain the word \"" + w + "\" simply, give its Persian (فارسی) translation and one example sentence."
                + (sentence.isEmpty() ? "" : "\n\nIt appears here: " + sentence);
        labels.add("Ask " + AiApp.name(a) + ": meaning " + (fa ? "in English" : "in Persian"));
        actions.add(() -> AiApp.ask(a, question, null));
        icons.add("more");
        labels.add("Ask another AI…");
        actions.add(() -> AiApp.choose(a, ai -> AiApp.ask(a, ai, question, null)));
        icons.add("book");
        labels.add("Wiktionary");
        actions.add(() -> a.startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://" + (fa ? "fa" : "en") + ".wiktionary.org/wiki/" + Uri.encode(w)))));
        icons.add("star");
        labels.add("Save to Words");
        actions.add(() -> {
            boolean added = ReadingData.addWord(a, w, sentence, book);
            Toast.makeText(a, added ? "Saved in Words" : "Already in Words", Toast.LENGTH_SHORT).show();
        });
        icons.add("copy");
        labels.add("Copy");
        actions.add(() -> {
            android.content.ClipboardManager cm = a.getSystemService(android.content.ClipboardManager.class);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("word", w));
            Toast.makeText(a, "Copied", Toast.LENGTH_SHORT).show();
        });
        List<Sheet.Item> items = new ArrayList<>();
        for (int i = 0; i < labels.size(); i++) items.add(new Sheet.Item(labels.get(i), icons.get(i), actions.get(i)));
        Sheet.menu(a, w, items);
    }
}
