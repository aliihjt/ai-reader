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
 * skipped on days the reading goal is already met. Set again after a restart or an update.
 */
public class Reminder extends BroadcastReceiver {
    static final String ON = "remind_on", AT = "remind_at";  // AT: minutes after midnight
    private static final String REMIND = "io.github.aliihjt.aireader.REMIND", CHANNEL = "reminder";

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

    /** (Re)sets the daily alarm, or cancels it when the reminder is off. */
    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, Reminder.class).setAction(REMIND),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(pi);
        if (!on(c)) return;
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, at(c) / 60);
        next.set(Calendar.MINUTE, at(c) % 60);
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
        if (!REMIND.equals(action) || !on(c)) return;
        L.init(c);
        int goal = ReadingData.goal(c), today = ReadingData.minutes(c, 0);
        if (today >= goal) return;  // already done today
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, L.tr("Daily reminder"), NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, BooksActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String text = today == 0 ? L.t("{0} minutes today keeps your streak going.", goal)
                : L.t("{0} minutes to reach your goal", goal - today);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_book)
                .setContentTitle(L.tr("Time to read 📖"))
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build();
        try {
            nm.notify(7, n);
        } catch (SecurityException ignored) {  // notifications turned off for the app
        }
    }
}
