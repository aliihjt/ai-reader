package io.github.aliihjt.aireader;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * AI in the reader is the AI's own app: Claude, ChatGPT or Gemini. AI Reader hands
 * it a question (and a picture of a page) through Android's share sheet; without
 * the app it opens the AI's website. The question is also copied, so it can be pasted.
 * Settings › Main AI picks the usual one; "Ask another AI…" picks one for a single question.
 */
final class AiApp {
    /** key, name, app package, website (%s = the question, when the site takes it), colour. */
    static final String[][] AIS = {
            {"claude", "Claude", "com.anthropic.claude", "https://claude.ai/new?q=%s"},
            {"chatgpt", "ChatGPT", "com.openai.chatgpt", "https://chatgpt.com/?q=%s"},
            {"gemini", "Gemini", "com.google.android.apps.bard", "https://gemini.google.com/app"}};
    static final int[] COLORS = {Theme.ORANGE, Theme.GREEN, Theme.BLUE};
    private static final String LAST_PICTURE = "claude_picture";

    private AiApp() {
    }

    private static String[] find(String key) {
        for (String[] ai : AIS) if (ai[0].equals(key)) return ai;
        return AIS[0];
    }

    /** The main AI's key, from Settings (Claude until changed). */
    static String main(Context c) {
        return find(c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getString("ai", "claude"))[0];
    }

    static void setMain(Context c, String key) {
        c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().putString("ai", key).apply();
    }

    static String name(Context c) {
        return name(main(c));
    }

    static String name(String key) {
        return find(key)[1];
    }

    static int color(String key) {
        for (int i = 0; i < AIS.length; i++) if (AIS[i][0].equals(key)) return COLORS[i];
        return COLORS[0];
    }

    static boolean installed(Context c, String key) {
        return c.getPackageManager().getLaunchIntentForPackage(find(key)[2]) != null;
    }

    /** Opens the AI's app, or its store page when it isn't installed yet. */
    static void open(Context c, String key) {
        String[] ai = find(key);
        Intent i = c.getPackageManager().getLaunchIntentForPackage(ai[2]);
        if (i == null) {
            L.toast(c, L.t("Install the {0} app (free), then come back", ai[1]), Toast.LENGTH_LONG).show();
            openStore(c, ai[2]);
            return;
        }
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** The app's store page: an app store on the device if there is one, else the web page. */
    static void openStore(Context c, String pkg) {
        try {
            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    /** "Ask another AI…": a sheet with Claude, ChatGPT and Gemini for this one question. */
    static void choose(Activity a, Consumer<String> then) {
        String main = main(a);
        List<Sheet.Item> items = new ArrayList<>();
        for (String[] ai : AIS) {
            items.add(new Sheet.Item(ai[1] + (ai[0].equals(main) ? L.tr(" · main") : "")
                    + (installed(a, ai[0]) ? "" : L.tr(" · website")), "sparkles", () -> then.accept(ai[0])));
        }
        Sheet.menu(a, "Ask with", items);
    }

    /** The "Ask another AI…" row for a menu. */
    static Sheet.Item other(Activity a, Consumer<String> then) {
        return new Sheet.Item("Ask another AI…", "more", () -> choose(a, then));
    }

    /** Sends a question to the main AI, with an optional picture. */
    static void ask(Context c, String question, Bitmap picture) {
        ask(c, main(c), question, picture);
    }

    /** Sends a question to one AI: its app through the share sheet, else its website. */
    static void ask(Context c, String key, String question, Bitmap picture) {
        String[] ai = find(key);
        c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Question", question));
        Uri image = picture == null ? null : savePicture(c, picture);
        String pictureNote = image != null ? L.tr(" The page picture is in Gallery › AI Reader.") : "";
        if (!installed(c, ai[0])) {
            String q = Passage.forAddress(question);
            boolean cut = ai[3].contains("%s") && !q.equals(question);
            try {
                c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ai[3].replace("%s", Uri.encode(q))))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                L.toast(c, L.t(cut ? "Opening {0}. The text is long, so only its start is there. The whole question is copied: paste it instead."
                        : ai[3].contains("%s") ? "Opening {0} in the browser. The question is copied, in case you need to paste it."
                        : "Opening {0} in the browser. The question is copied: paste it there.", ai[1]) + pictureNote
                        + ("gemini".equals(ai[0]) ? L.tr(" Gemini needs a VPN where Google is blocked.") : ""), Toast.LENGTH_LONG).show();
            } catch (ActivityNotFoundException e) {
                open(c, ai[0]);
            }
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND).setPackage(ai[2])
                .putExtra(Intent.EXTRA_TEXT, question)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (image != null) {
            send.setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, image)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri("page", image));
        } else {
            send.setType("text/plain");
        }
        try {
            c.startActivity(send);
            L.toast(c, L.t("Sent to {0}. The question is also copied, in case you need to paste it.", ai[1]),
                    Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException | SecurityException e) {
            // this app version takes no shares: open it, the question is on the clipboard
            open(c, ai[0]);
            L.toast(c, L.t("Question copied: paste it in {0}.", ai[1]) + pictureNote, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Android shares pictures by content link; without extra libraries the
     * simplest one is the Gallery. Only the newest question picture is kept.
     */
    private static Uri savePicture(Context c, Bitmap picture) {
        if (Build.VERSION.SDK_INT < 29) return null;  // older Android needs a storage permission
        SharedPreferences prefs = c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        String old = prefs.getString(LAST_PICTURE, null);
        if (old != null) {
            try {
                c.getContentResolver().delete(Uri.parse(old), null, null);
            } catch (RuntimeException ignored) {
            }
        }
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, "Question for AI.jpg");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AI Reader");
        try {
            Uri u = c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return null;
            float k = Math.min(1f, 1568f / Math.max(picture.getWidth(), picture.getHeight()));
            Bitmap small = k < 1f ? Bitmap.createScaledBitmap(picture, Math.round(picture.getWidth() * k),
                    Math.round(picture.getHeight() * k), true) : picture;
            try (OutputStream out = c.getContentResolver().openOutputStream(u)) {
                small.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            prefs.edit().putString(LAST_PICTURE, u.toString()).apply();
            return u;
        } catch (Exception e) {
            return null;
        }
    }
}
