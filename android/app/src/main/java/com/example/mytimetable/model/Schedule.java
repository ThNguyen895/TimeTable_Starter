
package com.example.mytimetable.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "schedules")
public class Schedule {

    @PrimaryKey(autoGenerate = true)
    public int id;

    public String subjectName;

    // 1 = Chủ nhật, 2 = Thứ hai ... 7 = Thứ bảy
    public int dayOfWeek;

    // Định dạng HH:mm
    public String startTime;
    public String endTime;

    public String room;
    public String className;
    public Integer categoryId;

    public Schedule(
            String subjectName,
            int dayOfWeek,
            String startTime,
            String endTime,
            String room,
            String className
    ) {
        this.subjectName = subjectName;
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
        this.room = room;
        this.className = className;
        this.categoryId = null;
    }
}
