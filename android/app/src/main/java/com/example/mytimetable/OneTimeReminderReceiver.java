
package com.example.mytimetable;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import com.example.mytimetable.database.AppDatabase;
import com.example.mytimetable.model.Reminder;
import com.example.mytimetable.dao.ReminderDao;

public class OneTimeReminderReceiver extends BroadcastReceiver {

    private static final String CHANNEL_ID = "one_time_reminders";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        int reminderId = intent.getIntExtra("reminder_id", -1);
        if (reminderId <= 0) return;
        long alarmTime = intent.getLongExtra("reminder_time", 0L);
        PendingResult result = goAsync();
        Context appContext = context.getApplicationContext();
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            try {
                ReminderDao dao = AppDatabase.getInstance(appContext).reminderDao();
                Reminder reminder = dao.getById(reminderId);
                if (reminder == null || !reminder.enabled || reminder.notified
                        || (alarmTime != 0L && alarmTime != reminder.remindTimeMillis)
                        || reminder.remindTimeMillis > System.currentTimeMillis()) return;
                if (showReminder(appContext, reminderId, reminder.title, reminder.description)) {
                    dao.markNotified(reminderId, reminder.remindTimeMillis);
                }
            } catch (Exception error) {
                Log.e("OneTimeReminder", "Không thể gửi thông báo", error);
            } finally {
                result.finish();
            }
        });
    }

    private boolean showReminder(Context context, int reminderId, String title, String description) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        createNotificationChannel(context);
        NotificationManagerCompat notifications = NotificationManagerCompat.from(context);
        if (!notifications.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = notifications.getNotificationChannel(CHANNEL_ID);
            if (channel == null || channel.getImportance() == NotificationManager.IMPORTANCE_NONE) return false;
        }

        if (title == null || title.trim().isEmpty()) {
            title = "Nhắc hẹn Smart Timetable";
        }



        Intent openIntent = new Intent(context, MainActivity.class);

        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                100000 + reminderId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(title)
                        .setContentText(
                                description == null || description.trim().isEmpty()
                                        ? "Đã đến giờ nhắc hẹn của bạn!"
                                        : description
                        )
                        .setStyle(new NotificationCompat.BigTextStyle()
                                .bigText(description == null
                                        ? "Đã đến giờ nhắc hẹn của bạn!"
                                        : description))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true)
                        .setContentIntent(contentIntent);

        notifications.notify("one_time", reminderId, builder.build());
        return true;
    }

    private void createNotificationChannel(Context context) {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Nhắc hẹn một lần",
                    NotificationManager.IMPORTANCE_HIGH
            );

            channel.setDescription("Thông báo cho các nhắc hẹn cá nhân");

            NotificationManager manager =
                    context.getSystemService(NotificationManager.class);

            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
