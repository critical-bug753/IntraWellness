package com.intra.wellness.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class CheckinDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "intra_checkins_v3.db";
    private static final int DB_VERSION = 3;
    private static final String TABLE_CHECKINS = "daily_checkins";

    private static final String COL_ID = "id";
    private static final String COL_DATE = "checkin_date";
    private static final String COL_CSV = "csv_dimensions";
    private static final String COL_COLOR_HEX = "ai_color_hex";
    private static final String COL_MOOD_GIST = "ai_mood_gist";
    private static final String COL_SONG_TITLE = "ai_song_title";
    private static final String COL_TIMESTAMP = "created_at";

    private static CheckinDatabaseHelper instance;

    public static synchronized CheckinDatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new CheckinDatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private CheckinDatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String sql = "CREATE TABLE " + TABLE_CHECKINS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_DATE + " TEXT NOT NULL, "
                + COL_CSV + " TEXT NOT NULL, "
                + COL_COLOR_HEX + " TEXT DEFAULT '#10B981', "
                + COL_MOOD_GIST + " TEXT DEFAULT 'Calm Presence', "
                + COL_SONG_TITLE + " TEXT DEFAULT 'Ocean Breeze Lofi Drift', "
                + COL_TIMESTAMP + " INTEGER DEFAULT 0"
                + ");";
        db.execSQL(sql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_CHECKINS);
        onCreate(db);
    }

    public void saveCheckin(String csvDimensions, String colorHex, String moodGist, String songTitle) {
        SQLiteDatabase db = getWritableDatabase();
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

        ContentValues values = new ContentValues();
        values.put(COL_DATE, today);
        values.put(COL_CSV, csvDimensions);
        values.put(COL_COLOR_HEX, colorHex != null ? colorHex : "#10B981");
        values.put(COL_MOOD_GIST, moodGist != null ? moodGist : "Calm Presence");
        values.put(COL_SONG_TITLE, songTitle != null ? songTitle : "Ocean Breeze Lofi Drift");
        values.put(COL_TIMESTAMP, System.currentTimeMillis());

        Cursor cursor = db.rawQuery("SELECT " + COL_ID + " FROM " + TABLE_CHECKINS + " WHERE " + COL_DATE + " = ?", new String[]{today});
        if (cursor.moveToFirst()) {
            int existingId = cursor.getInt(0);
            db.update(TABLE_CHECKINS, values, COL_ID + " = ?", new String[]{String.valueOf(existingId)});
        } else {
            db.insert(TABLE_CHECKINS, null, values);
        }
        cursor.close();
    }

    public long getLastCheckinTimestamp() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT MAX(" + COL_TIMESTAMP + ") FROM " + TABLE_CHECKINS, null);
        long ts = 0;
        if (cursor.moveToFirst()) {
            ts = cursor.getLong(0);
        }
        cursor.close();
        return ts;
    }

    public boolean isCheckinAvailable() {
        // TEMPORARILY DISABLED FOR TESTING PURPOSES
        // long lastTs = getLastCheckinTimestamp();
        // if (lastTs == 0) return true;
        // long elapsedMs = System.currentTimeMillis() - lastTs;
        // long sixteenHoursMs = 16L * 60 * 60 * 1000;
        // return elapsedMs >= sixteenHoursMs;
        return true;
    }

    public long getHoursUntilNextCheckin() {
        // TEMPORARILY DISABLED FOR TESTING PURPOSES
        // long lastTs = getLastCheckinTimestamp();
        // if (lastTs == 0) return 0;
        // long elapsedMs = System.currentTimeMillis() - lastTs;
        // long sixteenHoursMs = 16L * 60 * 60 * 1000;
        // if (elapsedMs >= sixteenHoursMs) return 0;
        // return (sixteenHoursMs - elapsedMs) / (60 * 60 * 1000);
        return 0;
    }

    public Map<String, String> getCheckinColorsByYear(int year) {
        Map<String, String> result = new HashMap<>();
        SQLiteDatabase db = getReadableDatabase();

        String startDate = year + "-01-01";
        String endDate = year + "-12-31";

        Cursor cursor = db.rawQuery(
                "SELECT " + COL_DATE + ", " + COL_COLOR_HEX + " FROM " + TABLE_CHECKINS
                        + " WHERE " + COL_DATE + " >= ? AND " + COL_DATE + " <= ?"
                        + " ORDER BY " + COL_DATE + " ASC",
                new String[]{startDate, endDate});

        while (cursor.moveToNext()) {
            String date = cursor.getString(0);
            String colorHex = cursor.getString(1);
            result.put(date, colorHex);
        }
        cursor.close();
        return result;
    }

    public Map<String, String> getCheckinColorsByMonth(int year, int zeroBasedMonth) {
        Map<String, String> result = new HashMap<>();
        if (zeroBasedMonth < 0 || zeroBasedMonth > 11) return result;
        String startDate = String.format(Locale.US, "%04d-%02d-01", year, zeroBasedMonth + 1);
        java.util.Calendar end = java.util.Calendar.getInstance();
        end.clear();
        end.set(year, zeroBasedMonth, 1);
        String endDate = String.format(Locale.US, "%04d-%02d-%02d", year, zeroBasedMonth + 1,
                end.getActualMaximum(java.util.Calendar.DAY_OF_MONTH));
        Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT " + COL_DATE + ", " + COL_COLOR_HEX + " FROM " + TABLE_CHECKINS
                        + " WHERE " + COL_DATE + " >= ? AND " + COL_DATE + " <= ? ORDER BY " + COL_DATE + " ASC",
                new String[]{startDate, endDate});
        while (cursor.moveToNext()) result.put(cursor.getString(0), cursor.getString(1));
        cursor.close();
        return result;
    }

    public String getLatestSongTitle() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT " + COL_SONG_TITLE + " FROM " + TABLE_CHECKINS + " ORDER BY " + COL_TIMESTAMP + " DESC LIMIT 1", null);
        String song = "Ocean Breeze Lofi Drift";
        if (cursor.moveToFirst()) {
            song = cursor.getString(0);
        }
        cursor.close();
        return song;
    }

    public String getLatestMoodGist() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT " + COL_MOOD_GIST + " FROM " + TABLE_CHECKINS + " ORDER BY " + COL_TIMESTAMP + " DESC LIMIT 1", null);
        String gist = "Calm & Grounded Presence";
        if (cursor.moveToFirst()) {
            gist = cursor.getString(0);
        }
        cursor.close();
        return gist;
    }

    /** Returns the latest submitted metric vector for contextual features such as chat and voice. */
    public String getLatestCsvDimensions() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT " + COL_CSV + " FROM " + TABLE_CHECKINS
                + " ORDER BY " + COL_TIMESTAMP + " DESC LIMIT 1", null);
        String csv = null;
        if (cursor.moveToFirst()) csv = cursor.getString(0);
        cursor.close();
        return csv;
    }
}
