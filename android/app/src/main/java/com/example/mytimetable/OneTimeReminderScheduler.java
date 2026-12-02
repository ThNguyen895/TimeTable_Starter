package com.example.mytimetable;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import com.example.mytimetable.model.Reminder;
import com.example.mytimetable.dao.ReminderDao;

public final class OneTimeReminderScheduler {
    private OneTimeReminderScheduler() {}

    private static PendingIntent pendingIntent(Context context, int id, long time, int flags) {
        Intent intent = new Intent(context, OneTimeReminderReceiver.class);
        intent.putExtra("reminder_id", id);
        intent.putExtra("reminder_time", time);
        return PendingIntent.getBroadcast(context, id, intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    public static boolean schedule(Context context, Reminder reminder) {
        if (!reminder.enabled || reminder.notified
                || reminder.remindTimeMillis <= System.currentTimeMillis()) return false;
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return false;
        PendingIntent alarm = pendingIntent(context, reminder.id, reminder.remindTimeMillis, PendingIntent.FLAG_UPDATE_CURRENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.remindTimeMillis, alarm);
            return false;
        }
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.remindTimeMillis, alarm);
            return true;
        } catch (SecurityException exception) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.remindTimeMillis, alarm);
            return false;
        }
    }

    public static void restorePending(Context context, ReminderDao dao) {
        for (Reminder reminder : dao.getPendingReminders(System.currentTimeMillis())) {
            schedule(context, reminder);
        }
    }

    public static void cancel(Context context, int id) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent alarm = pendingIntent(context, id, 0L, PendingIntent.FLAG_NO_CREATE);
        if (manager != null && alarm != null) {
            manager.cancel(alarm);
            alarm.cancel();
        }
    }
}
