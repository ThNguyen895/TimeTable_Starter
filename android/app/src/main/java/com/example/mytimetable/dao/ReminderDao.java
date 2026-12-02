package com.example.mytimetable.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.mytimetable.model.Reminder;

import java.util.List;

@Dao
public interface ReminderDao {
    @Insert
    long insert(Reminder reminder);

    @Update
    void update(Reminder reminder);

    @Delete
    void delete(Reminder reminder);

    @Query("SELECT * FROM reminders ORDER BY remindTimeMillis ASC, id ASC")
    List<Reminder> getAllReminders();

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    Reminder getById(int id);

    @Query("UPDATE reminders SET enabled = :enabled WHERE id = :id AND notified = 0"
            + " AND remindTimeMillis = :time AND enabled != :enabled")
    int setEnabled(int id, boolean enabled, long time);

    @Query("UPDATE reminders SET notified = 1 WHERE id = :id AND enabled = 1"
            + " AND notified = 0 AND remindTimeMillis = :time")
    int markNotified(int id, long time);

    @Query("SELECT * FROM reminders WHERE enabled = 1 AND notified = 0 AND remindTimeMillis > :now")
    List<Reminder> getPendingReminders(long now);

    @Query("SELECT * FROM reminders WHERE scheduleId = :scheduleId")
    List<Reminder> getByScheduleId(int scheduleId);
}
