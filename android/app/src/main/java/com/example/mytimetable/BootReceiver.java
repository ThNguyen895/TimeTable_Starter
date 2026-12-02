package com.example.mytimetable;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.mytimetable.database.AppDatabase;
import com.example.mytimetable.model.Schedule;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction());
        if (!boot && !AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
                .equals(intent.getAction())) return;

        PendingResult result = goAsync();
        Context appContext = context.getApplicationContext();
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            try {
                AppDatabase db = AppDatabase.getInstance(appContext);
                if (boot) {
                    for (Schedule schedule : db.scheduleDao().getAllSchedules()) {
                        ReminderScheduler.setReminder(appContext, schedule);
                    }
                }
                OneTimeReminderScheduler.restorePending(appContext, db.reminderDao());
            } catch (RuntimeException error) {
                Log.e("BootReceiver", "Lỗi khôi phục lịch nhắc", error);
            } finally {
                result.finish();
            }
        });
    }
}
