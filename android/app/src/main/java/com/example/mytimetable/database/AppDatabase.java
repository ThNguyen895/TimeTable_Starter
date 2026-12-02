
package com.example.mytimetable.database;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.mytimetable.dao.CategoryDao;
import com.example.mytimetable.dao.ScheduleDao;
import com.example.mytimetable.dao.ReminderDao;
import com.example.mytimetable.model.Category;
import com.example.mytimetable.model.Schedule;
import com.example.mytimetable.model.Reminder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(
        entities = {Schedule.class, Reminder.class, Category.class},
        version = 4,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {

    public static final ExecutorService DATA_EXECUTOR = Executors.newSingleThreadExecutor();

    private static volatile AppDatabase INSTANCE;

    public abstract ScheduleDao scheduleDao();

    public abstract ReminderDao reminderDao();

    public abstract CategoryDao categoryDao();

    private static final String[][] DEFAULT_CATEGORIES = {
            {"Học chính", "#2563EB"},
            {"Thực hành / Lab", "#059669"},
            {"Ôn thi", "#D97706"},
            {"Ngoại khóa", "#7C3AED"},
            {"Cá nhân", "#E11D48"}
    };

    // Chuyển database từ phiên bản 1 lên phiên bản 2
    private static final Migration MIGRATION_1_2 =
            new Migration(1, 2) {
                @Override
                public void migrate(@NonNull SupportSQLiteDatabase database) {

                    database.execSQL(
                            "CREATE TABLE IF NOT EXISTS `reminders` (" +
                                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                    "`title` TEXT, " +
                                    "`description` TEXT, " +
                                    "`scheduleId` INTEGER, " +
                                    "`eventTimeMillis` INTEGER NOT NULL, " +
                                    "`remindTimeMillis` INTEGER NOT NULL, " +
                                    "`notified` INTEGER NOT NULL)"
                    );
                }
            };

    private static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE reminders ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1");
        }
    };

    private static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL(
                    "CREATE TABLE IF NOT EXISTS categories (" +
                            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "name TEXT NOT NULL, " +
                            "colorHex TEXT NOT NULL, " +
                            "sortOrder INTEGER NOT NULL DEFAULT 0)"
            );
            database.execSQL("ALTER TABLE schedules ADD COLUMN categoryId INTEGER");
            seedDefaultCategoriesSql(database);
        }
    };

    private static final RoomDatabase.Callback PREPOPULATE_CALLBACK = new RoomDatabase.Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            super.onCreate(db);
            seedDefaultCategoriesSql(db);
        }
    };

    private static void seedDefaultCategoriesSql(@NonNull SupportSQLiteDatabase database) {
        int count = 0;
        Cursor cursor = database.query("SELECT COUNT(*) FROM categories");
        try {
            if (cursor != null && cursor.moveToFirst()) {
                count = cursor.getInt(0);
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        if (count == 0) {
            for (int i = 0; i < DEFAULT_CATEGORIES.length; i++) {
                database.execSQL(
                        "INSERT INTO categories (name, colorHex, sortOrder) VALUES (?, ?, ?)",
                        new Object[]{DEFAULT_CATEGORIES[i][0], DEFAULT_CATEGORIES[i][1], i}
                );
            }
        }
    }

    public static void seedDefaultCategoriesIfEmpty(@NonNull AppDatabase db) {
        CategoryDao categoryDao = db.categoryDao();
        if (categoryDao.count() == 0) {
            for (int i = 0; i < DEFAULT_CATEGORIES.length; i++) {
                categoryDao.insert(new Category(DEFAULT_CATEGORIES[i][0], DEFAULT_CATEGORIES[i][1], i));
            }
        }
    }

    public static AppDatabase getInstance(Context context) {

        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {

                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    "smart_timetable.db"
                            )
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                            .addCallback(PREPOPULATE_CALLBACK)
                            .build();
                }
            }
        }

        return INSTANCE;
    }
}
