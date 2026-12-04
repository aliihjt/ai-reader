package io.github.aliihjt.aireader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.List;

/** The top of the library: the book you're reading, and today's goal, streak and week. */
final class HomeCards {
    private final Activity a;
    private final Theme th;
    private final Runnable resume;

    HomeCards(Activity a, Theme th, Runnable resume) {
        this.a = a;
        this.th = th;
        this.resume = resume;
    }

    // ---- continue reading ----

    View continueCard() {
        LinearLayout card = th.card();
        card.setPadding(th.dp(16), th.dp(16), th.dp(16), th.dp(16));
        List<BooksActivity.Book> books = BooksActivity.library(a);
        if (books.isEmpty()) {
            card.addView(th.text("Start a book", 20, th.text, true));
            card.addView(th.caption("Add your PDFs and EPUBs, or download free classics and Persian poetry."), th.fullWidth(6));
            LinearLayout b = new LinearLayout(a);
            b.addView(th.primaryButton("＋ Add books", v -> a.startActivity(new Intent(a, BooksActivity.class))), th.weighted(0));
            b.addView(th.secondaryButton("📚 Get free books", v -> a.startActivity(new Intent(a, GetBooksActivity.class))),
                    th.weighted(10));
            card.addView(b, th.fullWidth(14));
            return card;
        }
        BooksActivity.Book book = books.get(0);  // the most recently read
        LinearLayout row = new LinearLayout(a);
        FrameLayout cover = new FrameLayout(a);
        int color = book.type.equals("pdf") ? Theme.RED : book.type.equals("epub") ? Theme.INDIGO : Theme.GRAY;
        cover.setBackground(th.mono ? th.surface(th.card, th.dp(8)) : Theme.round(color, th.dp(8)));
        cover.setClipToOutline(true);
        cover.setElevation(th.dp(3));
        TextView name = th.text(book.title, 12, th.mono ? th.text : Color.WHITE, true);
        name.setPadding(th.dp(8), th.dp(8), th.dp(8), th.dp(8));
        name.setMaxLines(5);
        cover.addView(name);
        ImageView page = new ImageView(a);
        page.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.addView(page, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        if (book.type.equals("pdf")) BooksActivity.pdfCover(a, book, th.dp(92), page);
        row.addView(cover, new LinearLayout.LayoutParams(th.dp(92), th.dp(130)));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(th.dp(16), 0, 0, 0);
        texts.addView(th.caption("CONTINUE READING"));
        TextView title = th.text(book.title, 20, th.text, true);
        title.setMaxLines(2);
        texts.addView(title, th.fullWidth(4));
        String where = book.total > 0 ? (book.type.equals("pdf") ? "Page " : "Part ") + (book.position + 1)
                + " of " + book.total : "Not started";
        texts.addView(th.caption(where), th.fullWidth(4));
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress(book.total > 0 ? (book.position + 1) * 1000 / book.total : 0);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(th.accent));
        texts.addView(bar, th.fullWidth(8));
        texts.addView(th.primaryButton("📖  Continue", v -> BooksActivity.open(a, book)), th.fullWidth(10));
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
        th.click(cover, v -> BooksActivity.open(a, book));
        return card;
    }

    // ---- today's goal, streak, week ----

    View todayCard() {
        LinearLayout card = th.card();
        card.setPadding(th.dp(16), th.dp(16), th.dp(16), th.dp(16));
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int goal = ReadingData.goal(a), today = ReadingData.minutes(a, 0), streak = ReadingData.streak(a);
        Ring ring = new Ring(a, Math.min(1f, today / (float) goal), th.accent, th.fill);
        row.addView(ring, new LinearLayout.LayoutParams(th.dp(84), th.dp(84)));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(th.dp(16), 0, 0, 0);
        texts.addView(th.caption("TODAY"));
        texts.addView(th.text(today + " of " + goal + " min", 20, th.text, true), th.fullWidth(2));
        texts.addView(th.caption(today >= goal ? "🎉 Goal reached!" : (goal - today) + " min to go"), th.fullWidth(2));
        texts.addView(th.text(streak > 0 ? "🔥 " + streak + "-day streak" : "Read today to start a streak",
                15, streak > 0 ? Theme.ORANGE : th.secondary, true), th.fullWidth(6));
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(week(goal));
        card.addView(row);
        th.click(card, v -> chooseGoal());
        return card;
    }

    /** Seven small bars, today on the right; full colour when the goal was met. */
    private View week(int goal) {
        LinearLayout bars = new LinearLayout(a);
        bars.setGravity(Gravity.BOTTOM);
        int[] w = ReadingData.week(a);
        for (int i = 0; i < 7; i++) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            View bar = new View(a);
            float f = Math.min(1f, w[i] / (float) goal);
            bar.setBackground(Theme.round(w[i] >= goal ? th.accent : w[i] > 0 ? 0x8C0A84FF : th.fill, th.dp(3)));
            col.addView(bar, new LinearLayout.LayoutParams(th.dp(10), Math.max(th.dp(4), Math.round(th.dp(56) * f))));
            TextView day = th.caption(ReadingData.weekdayLetter(6 - i));
            day.setTextSize(11);
            col.addView(day);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(th.dp(16), th.dp(76));
            lp.leftMargin = th.dp(2);
            bars.addView(col, lp);
        }
        return bars;
    }

    private void chooseGoal() {
        int[] options = {10, 15, 20, 30, 45, 60, 90};
        String[] names = new String[options.length];
        for (int i = 0; i < options.length; i++) names[i] = options[i] + " minutes a day";
        new AlertDialog.Builder(a).setTitle("Daily reading goal")
                .setItems(names, (d, w) -> {
                    ReadingData.setGoal(a, options[w]);
                    resume.run();
                }).show();
    }

    static final class Ring extends View {
        private final float done;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        Ring(Context c, float done, int color, int trackColor) {
            super(c);
            this.done = done;
            float w = c.getResources().getDisplayMetrics().density * 10;
            for (Paint p : new Paint[]{track, arc}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            track.setColor(trackColor);
            arc.setColor(color);
        }

        @Override
        protected void onDraw(Canvas c) {
            float pad = arc.getStrokeWidth() / 2 + 1;
            box.set(pad, pad, getWidth() - pad, getHeight() - pad);
            c.drawArc(box, 0, 360, false, track);
            if (done > 0) c.drawArc(box, -90, Math.max(2, 360 * done), false, arc);
        }
    }

}
