package io.github.aliihjt.aireader;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.Calendar;

/**
 * The daily reminder (Settings › Daily reminder): a notification at the chosen time,
 * skipped on days the reading goal is already met. It names the book you're reading and opens it. When a streak of
 * two days or more would end tonight, a second one comes later (Settings › Save my streak). Set again after a restart.
 */
public class Reminder extends BroadcastReceiver {
    static final String ON = "remind_on", AT = "remind_at", STREAK = "remind_streak";  // AT: minutes after midnight
    private static final String REMIND = "io.github.aliihjt.aireader.REMIND", LATE = "io.github.aliihjt.aireader.STREAK", CHANNEL = "reminder";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
    }

    static boolean on(Context c) {
        return prefs(c).getBoolean(ON, false);
    }

    static int at(Context c) {
        return prefs(c).getInt(AT, 21 * 60);
    }

    /** "9:00 PM" in the interface language. */
    static String time(Context c) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, at(c) / 60);
        cal.set(Calendar.MINUTE, at(c) % 60);
        return java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, L.locale()).format(cal.getTime());
    }

    static void set(Context c, boolean on, int minutes) {
        prefs(c).edit().putBoolean(ON, on).putInt(AT, minutes).apply();
        schedule(c);
    }

    /** The second reminder: two hours after the first, 23:00 at the latest; -1 when that is too close to the first. */
    static int late(int at) {
        int t = Math.min(at + 120, 23 * 60);
        return t >= at + 30 ? t : -1;
    }

    /** (Re)sets the daily alarms, or cancels them when the reminder is off. */
    static void schedule(Context c) {
        alarm(c, 0, REMIND, on(c) ? at(c) : -1);
        alarm(c, 1, LATE, on(c) && prefs(c).getBoolean(STREAK, true) ? late(at(c)) : -1);
    }

    private static void alarm(Context c, int code, String action, int at) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, code, new Intent(c, Reminder.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(pi);
        if (at < 0) return;
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, at / 60);
        next.set(Calendar.MINUTE, at % 60);
        next.set(Calendar.SECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis() + 30_000) next.add(Calendar.DAY_OF_YEAR, 1);
        // inexact: Android may move it by a few minutes to save battery, which is fine for a reminder
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), AlarmManager.INTERVAL_DAY, pi);
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            schedule(c);
            return;
        }
        boolean late = LATE.equals(action);
        if (!late && !REMIND.equals(action) || !on(c)) return;
        L.init(c);
        int goal = ReadingData.goal(c), today = ReadingData.minutes(c, 0), streak = ReadingData.streak(c);
        if (today >= goal || late && streak < 2) return;  // already done today, or no streak to save
        BooksActivity.Book book = null;
        for (BooksActivity.Book b : BooksActivity.library(c)) {
            if (!b.finished() && b.opened > 0) {
                book = b;
                break;
            }
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, L.tr("Daily reminder"), NotificationManager.IMPORTANCE_DEFAULT));
        String[] say = words(goal - today, today > 0, streak, ReadingData.daysAway(c), late, book);
        android.app.TaskStackBuilder open = android.app.TaskStackBuilder.create(c).addNextIntent(new Intent(c, BooksActivity.class));
        if (book != null) {
            open.addNextIntent(new Intent(c, ReaderActivity.class).putExtra("uri", book.uri).putExtra("title", book.title)
                    .putExtra("type", book.type).putExtra("pos", book.position));
        }
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_book)
                .setContentTitle(say[0])
                .setContentText(say[1])
                .setStyle(new Notification.BigTextStyle().bigText(say[1]))
                .setAutoCancel(true)
                .setContentIntent(open.getPendingIntent(0, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build();
        try {
            nm.notify(7, n);
        } catch (SecurityException ignored) {  // notifications turned off for the app
        }
    }

    /** The title and text, for how things stand: a streak to keep, a goal nearly met, a few days away, or an ordinary day. */
    private static String[] words(int left, boolean started, int streak, int away, boolean late, BooksActivity.Book book) {
        String minutes = L.t(left == 1 ? "{0} more minute reaches today's goal." : "{0} more minutes reach today's goal.", left);
        String goOn = book == null ? "" : L.t("Continue “{0}” ({1}).", book.title, book.progressText()) + " ";
        if (late) return new String[]{L.t("🔥 Your {0}-day streak ends tonight", streak), goOn + minutes};
        if (started) return new String[]{L.tr("You're almost there 🎯"), goOn + minutes};
        if (away >= 3 && book != null) {
            return new String[]{L.t("“{0}” is waiting for you", book.title), L.t("You're at {0}. Even five minutes counts.", book.progressText())};
        }
        if (streak >= 2) return new String[]{L.t("🔥 Day {0} of your streak?", streak + 1), goOn + minutes};
        return new String[]{L.tr("Time to read 📖"), goOn + minutes};
    }
}
