
package com.example.mytimetable;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.mytimetable.model.Schedule;

import java.util.Calendar;

public class ReminderScheduler {

    private static final String TAG = "ReminderScheduler";

    // Nhắc trước 24 giờ
    private static final long ONE_DAY =
            24L * 60L * 60L * 1000L;

    public static void setReminder(
            Context context,
            Schedule schedule
    ) {

        if (context == null || schedule == null
                || schedule.startTime == null) {
            return;
        }

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE
                );

        if (alarmManager == null) {
            return;
        }

        Intent intent = new Intent(
                context,
                ReminderReceiver.class
        );

        intent.putExtra("schedule_id", schedule.id);
        intent.putExtra("subject_name", schedule.subjectName);
        intent.putExtra("room", schedule.room);
        intent.putExtra("class_name", schedule.className);
        intent.putExtra("start_time", schedule.startTime);

        PendingIntent pendingIntent =
                PendingIntent.getBroadcast(
                        context,
                        schedule.id,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE
                );

        Calendar calendar = Calendar.getInstance();

        try {

            String[] parts = schedule.startTime.split(":");

            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);

            // Tính ngày học tiếp theo
            calendar.set(Calendar.HOUR_OF_DAY, hour);
            calendar.set(Calendar.MINUTE, minute);
            calendar.set(Calendar.SECOND, 0);
            calendar.set(Calendar.MILLISECOND, 0);

            int currentDay =
                    calendar.get(Calendar.DAY_OF_WEEK);

            int daysUntil =
                    (schedule.dayOfWeek - currentDay + 7) % 7;

            if (daysUntil == 0
                    && calendar.getTimeInMillis()
                    <= System.currentTimeMillis()) {

                daysUntil = 7;
            }

            calendar.add(Calendar.DAY_OF_YEAR, daysUntil);

            // Lùi lại 24 giờ để nhắc trước buổi học
            calendar.add(Calendar.MILLISECOND, (int) -ONE_DAY);

            if (calendar.getTimeInMillis() <= System.currentTimeMillis()) {
                calendar.add(Calendar.DAY_OF_YEAR, 7);
            }
            long reminderTime = calendar.getTimeInMillis();

            // Đặt thông báo lặp lại hàng tuần
            alarmManager.setRepeating(
                    AlarmManager.RTC_WAKEUP,
                    reminderTime,
                    AlarmManager.INTERVAL_DAY * 7,
                    pendingIntent
            );

            Log.d(TAG,
                    "Đã đặt nhắc lịch: "
                            + schedule.subjectName
                            + " - "
                            + calendar.getTime()
            );

        } catch (Exception e) {

            Log.e(TAG, "Lỗi đặt thông báo", e);
        }
    }

    // Hủy thông báo theo ID lịch học
    public static void cancelReminder(
            Context context,
            int scheduleId
    ) {

        if (context == null) {
            return;
        }

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE
                );

        if (alarmManager == null) {
            return;
        }

        Intent intent = new Intent(
                context,
                ReminderReceiver.class
        );

        PendingIntent pendingIntent =
                PendingIntent.getBroadcast(
                        context,
                        scheduleId,
                        intent,
                        PendingIntent.FLAG_NO_CREATE
                                | PendingIntent.FLAG_IMMUTABLE
                );

        if (pendingIntent != null) {

            alarmManager.cancel(pendingIntent);

            pendingIntent.cancel();

            Log.d(TAG,
                    "Đã hủy thông báo lịch ID: " + scheduleId
            );
        }
    }
}
