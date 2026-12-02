package com.example.mytimetable.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

@Entity(tableName = "categories")
public class Category {

    @PrimaryKey(autoGenerate = true)
    public int id;

    @NonNull
    public String name;

    @NonNull
    public String colorHex;

    public int sortOrder;

    public Category() {
        this.name = "";
        this.colorHex = "#2563EB";
        this.sortOrder = 0;
    }

    @Ignore
    public Category(@NonNull String name, @NonNull String colorHex, int sortOrder) {
        this.name = name;
        this.colorHex = colorHex;
        this.sortOrder = sortOrder;
    }
}
