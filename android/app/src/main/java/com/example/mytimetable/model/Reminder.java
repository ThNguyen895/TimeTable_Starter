
package com.example.mytimetable.model;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "reminders")
public class Reminder {

    @PrimaryKey(autoGenerate = true)
    public int id;

    // Tiêu đề nhắc hẹn
    public String title;

    // Nội dung ghi chú
    public String description;

    // ID môn học; null nếu là nhắc hẹn độc lập
    public Integer scheduleId;

    // Thời điểm diễn ra sự kiện
    public long eventTimeMillis;

    // Thời điểm cần gửi thông báo
    public long remindTimeMillis;

    // Trạng thái đã thông báo hay chưa
    public boolean notified;

    @ColumnInfo(defaultValue = "1")
    public boolean enabled = true;

    public Reminder() {
    }
}
