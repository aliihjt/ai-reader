package io.github.aliihjt.aireader;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import java.util.HashMap;
import java.util.Map;

/**
 * The Home Screen widget: today's goal as a ring, the streak, and a button that opens the book you're reading.
 * Small sizes show the ring and the streak. It changes when you leave a screen of the app, and every half hour (a new day).
 */
public class GoalWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(c, m, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        draw(c, m, id);
    }

    /** Draws every placed widget again. */
    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;  // a device without widgets
        for (int id : m.getAppWidgetIds(new ComponentName(c, GoalWidget.class))) draw(c, m, id);
    }

    static boolean canPin(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        return m != null && m.isRequestPinAppWidgetSupported();
    }

    static void pin(Context c) {
        AppWidgetManager.getInstance(c).requestPinAppWidget(new ComponentName(c, GoalWidget.class), null, null);
    }

    private static void draw(Context c, AppWidgetManager m, int id) {
        L.init(c);
        RemoteViews v;
        if (Build.VERSION.SDK_INT >= 31) {  // Android picks the one that fits
            Map<SizeF, RemoteViews> sizes = new HashMap<>();
            sizes.put(new SizeF(100, 90), views(c, false));
            sizes.put(new SizeF(230, 100), views(c, true));
            v = new RemoteViews(sizes);
        } else {
            v = views(c, m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) >= 230);
        }
        m.updateAppWidget(id, v);
    }

    private static RemoteViews views(Context c, boolean wide) {
        int goal = ReadingData.goal(c), today = ReadingData.minutes(c, 0), streak = ReadingData.streak(c);
        boolean met = today >= goal, plain = Theme.blackAndWhite(c);
        int fg = plain ? 0xFF000000 : 0xFFFFFFFF;
        RemoteViews v = new RemoteViews(c.getPackageName(), wide ? R.layout.widget_wide : R.layout.widget_small);
        v.setInt(android.R.id.background, "setBackgroundResource",
                plain ? R.drawable.widget_plain : met ? R.drawable.widget_met : R.drawable.widget_goal);
        v.setInt(android.R.id.background, "setLayoutDirection", L.fa ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        v.setImageViewBitmap(R.id.widget_ring, ring(c, today, goal, fg));
        v.setContentDescription(R.id.widget_ring, L.t("{0} of {1} minutes today", today, goal));
        v.setTextColor(R.id.widget_streak, fg);
        v.setTextViewText(R.id.widget_streak, streak == 0 ? L.tr("Read today to start a streak")
                : wide ? L.t(streak == 1 ? "🔥 {0} day in a row" : "🔥 {0} days in a row", streak) : "🔥 " + L.num(streak));
        if (!wide && streak == 0) v.setTextViewText(R.id.widget_streak, L.t("of {0} min", goal));
        v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(c, 11,
                new Intent(c, BooksActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        if (wide) {
            BooksActivity.Book book = BooksActivity.reading(c);
            v.setTextColor(R.id.widget_left, fg);
            v.setTextViewText(R.id.widget_left, met ? L.tr("Goal reached. Well done!") : L.t("{0} minutes to reach your goal", goal - today));
            v.setTextViewText(R.id.widget_open, book == null ? L.tr("Get free books") : L.t("Continue “{0}”", book.title));
            v.setOnClickPendingIntent(R.id.widget_open, book == null
                    ? android.app.TaskStackBuilder.create(c).addNextIntent(new Intent(c, BooksActivity.class))
                    .addNextIntent(new Intent(c, GetBooksActivity.class))
                    .getPendingIntent(12, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)
                    : BooksActivity.stack(c, book).getPendingIntent(12, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        return v;
    }

    /** The ring with the minutes inside, as a picture (a widget can't draw by itself). */
    private static Bitmap ring(Context c, int today, int goal, int color) {
        int size = 320;
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(30);
        p.setStrokeCap(Paint.Cap.ROUND);
        RectF box = new RectF(18, 18, size - 18, size - 18);
        p.setColor(Theme.alpha(color, 0x40));
        g.drawArc(box, 0, 360, false, p);
        p.setColor(color);
        if (today > 0) g.drawArc(box, -90, Math.max(2, 360 * Math.min(1f, today / (float) goal)), false, p);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(color);
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(L.font(true, "sans-serif"));
        t.setTextSize(today > 99 ? 92 : 112);
        g.drawText(L.num(today), size / 2f, size / 2f + 26, t);
        t.setTypeface(L.font(false, "sans-serif"));
        t.setTextSize(36);
        g.drawText(L.t("of {0} min", goal), size / 2f, size / 2f + 78, t);
        return b;
    }
}
