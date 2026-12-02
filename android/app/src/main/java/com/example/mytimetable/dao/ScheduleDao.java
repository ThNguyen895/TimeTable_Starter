
package com.example.mytimetable.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.mytimetable.model.Schedule;

import java.util.List;

@Dao
public interface ScheduleDao {

    @Insert
    long insert(Schedule schedule);

    @Update
    void update(Schedule schedule);

    @Delete
    void delete(Schedule schedule);

    @Query("SELECT * FROM schedules ORDER BY dayOfWeek ASC, startTime ASC")
    List<Schedule> getAllSchedules();

    @Query("SELECT * FROM schedules WHERE id = :id LIMIT 1")
    Schedule getById(int id);

    @Query("SELECT * FROM schedules WHERE dayOfWeek = :day")
    List<Schedule> getByDay(int day);

    @Query("UPDATE schedules SET categoryId = NULL WHERE categoryId = :categoryId")
    void clearCategory(int categoryId);
}
