
package com.example.mytimetable;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

public class ReminderReceiver extends BroadcastReceiver {

    private static final String TAG = "ReminderReceiver";

    private static final String CHANNEL_ID =
            "smart_timetable_reminders";

    @Override
    public void onReceive(Context context, Intent intent) {

        if (intent == null) {
            return;
        }

        int scheduleId =
                intent.getIntExtra("schedule_id", -1);

        String subjectName =
                intent.getStringExtra("subject_name");

        String room =
                intent.getStringExtra("room");

        String className =
                intent.getStringExtra("class_name");

        String startTime =
                intent.getStringExtra("start_time");

        if (scheduleId <= 0) {
            Log.e(TAG, "Schedule ID không hợp lệ");
            return;
        }

        showNotification(
                context,
                scheduleId,
                subjectName,
                room,
                className,
                startTime
        );
    }

    private void showNotification(
            Context context,
            int scheduleId,
            String subjectName,
            String room,
            String className,
            String startTime
    ) {

        NotificationManager manager =
                (NotificationManager) context.getSystemService(
                        Context.NOTIFICATION_SERVICE
                );

        if (manager == null) {
            return;
        }

        // Tạo kênh thông báo Android 8 trở lên
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            "Nhắc lịch học",
                            NotificationManager.IMPORTANCE_HIGH
                    );

            channel.setDescription(
                    "Nhắc nhở lịch học trước 24 giờ"
            );

            manager.createNotificationChannel(channel);
        }

        // Khi nhấn thông báo sẽ mở ứng dụng
        Intent openApp = new Intent(
                context,
                MainActivity.class
        );

        openApp.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
        );

        PendingIntent contentIntent =
                PendingIntent.getActivity(
                        context,
                        scheduleId,
                        openApp,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE
                );

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            builder = new Notification.Builder(
                    context,
                    CHANNEL_ID
            );

        } else {

            builder = new Notification.Builder(context);

            builder.setPriority(Notification.PRIORITY_HIGH);
        }

        builder.setSmallIcon(
                android.R.drawable.ic_dialog_info
        );

        builder.setContentTitle(
                "Smart Timetable - Nhắc lịch học"
        );

        builder.setContentText(
                "Ngày mai bạn có môn: " + subjectName
        );

        builder.setStyle(
                new Notification.BigTextStyle()
                        .bigText(
                                "Bạn có lịch học vào ngày mai!\n\n"
                                        + "Môn học: " + subjectName
                                        + "\nThời gian: " + startTime
                                        + "\nPhòng: " + room
                                        + "\nLớp: " + className
                        )
        );

        builder.setContentIntent(contentIntent);
        builder.setAutoCancel(true);

        Notification notification = builder.build();

        try {

            manager.notify(scheduleId, notification);

            Log.d(TAG, "Đã hiển thị thông báo lịch học");

        } catch (SecurityException e) {

            Log.e(TAG, "Chưa được cấp quyền thông báo", e);
        }
    }
}
