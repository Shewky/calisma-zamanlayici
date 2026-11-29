package com.calismazamanlayici.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class StudyDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "calisma_zamanlayici_takvim.db";
    private static final int DB_VERSION = 4;

    public static final String TABLE_SESSIONS = "study_sessions";
    public static final String COL_ID = "_id";
    public static final String COL_DATE = "study_date"; // YYYY-MM-DD
    public static final String COL_TIME = "study_time"; // HH:mm
    public static final String COL_MODE = "study_mode"; // "Ödev", "Test Çözümü", "Kitap Okuma", "Oyun"
    public static final String COL_SUBJECT = "subject_name";
    public static final String COL_DURATION = "duration_seconds";

    private static final String PREFS_NAME = "CalismaZamanlayiciPrefs";
    private static final String KEY_ONBOARDED = "user_onboarded";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_USER_GENDER = "user_gender";
    private static final String KEY_GRADE_LEVEL = "user_grade_level"; // 1..8
    private static final String KEY_THEME_COLOR = "theme_color_key";
    private static final String KEY_CARRIED_SECONDS = "carried_cycle_seconds";
    private static final String KEY_CARRIED_DATE = "carried_cycle_date";
    private static final String KEY_LAST_SUBJECT = "last_studied_subject";
    private static final String KEY_LAST_MODE = "last_studied_mode";
    private static final String KEY_GITHUB_REPO = "custom_github_repo";
    private static final String KEY_CHILD_DEVICE_ID = "child_unique_device_id";
    private static final String KEY_SUBJECTS_PREFIX = "custom_subjects_grade_";
    private static final String KEY_PARENT_IP_PREFIX = "paired_parent_ip_";

    // Eğlence (Oyun) 40 dk çalışma kilidi ve 11 dk uyarı / 12 dk yeniden kilitlenme hafızası
    private static final String KEY_ENT_DATE = "entertainment_track_date";
    private static final String KEY_CONSUMED_STUDY_FOR_ENT = "consumed_study_seconds_for_ent";
    private static final String KEY_CURRENT_ENT_SPENT = "current_ent_spent_seconds";
    private static final String KEY_PARENT_BONUS_ENT_UNLOCKED = "parent_bonus_ent_unlocked";

    public static final int FULL_STUDY_CYCLE_SECONDS = 40 * 60; // 40 Dakika
    public static final int FULL_BREAK_CYCLE_SECONDS = 10 * 60; // 10 Dakika
    public static final int BREAK_WARNING_REMAINING_SECONDS = 60;

    public static final int ENTERTAINMENT_WARNING_SECONDS = 9 * 60; // 9. dakikada son 1 dakika sesli anons ve uyarı
    public static final int ENTERTAINMENT_MAX_LIMIT_SECONDS = 10 * 60; // 10. dakikada otomatik çıkış ve eğlence kilidi

    public static final String MODE_HOMEWORK = "Ödev";
    public static final String MODE_TEST = "Test Çözümü";
    public static final String MODE_BOOK = "Kitap Okuma";
    public static final String MODE_GAME = "Oyun";

    public static final String[] DEFAULT_FOURTH_GRADE_SUBJECTS = new String[]{
            "Türkçe",
            "Matematik",
            "Fen Bilimleri",
            "Sosyal Bilgiler",
            "İngilizce",
            "Din Kültürü",
            "Trafik Güvenliği",
            "İnsan Hakları"
    };

    public static final String[] GRADE_LABELS = new String[]{
            "1. Sınıf", "2. Sınıf", "3. Sınıf", "4. Sınıf",
            "5. Sınıf", "6. Sınıf", "7. Sınıf", "8. Sınıf"
    };

    private static final String[] RANDOM_WELCOME_WISHES = new String[]{
            "Sana derslerinde üstün başarılar dilerim, bugün harika işler başaracaksın!",
            "Zihin açıklığı ve bol başarılı bir gün seninle olsun!",
            "Hedeflerine adım adım ilerlediğin çok başarılı bir gün dilerim!",
            "Çalışmalarında kolaylıklar ve nice güzel başarılar dilerim!",
            "Azminle ve çalışkanlığınla parlayacağın harika bir gün olsun!"
    };

    public static class SessionRecord {
        public long id;
        public String date;
        public String time;
        public String mode;
        public String subject;
        public int durationSeconds;
    }

    public static class WeeklyStats {
        public int totalHomeworkCount;
        public int totalTestCount;
        public int totalBookCount;
        public int totalGameCount;
        public int totalHomeworkSeconds;
        public int totalTestSeconds;
        public int totalBookSeconds;
        public int totalGameSeconds;
        public int activeDaysCount;
        public int distinctSubjectsCount;

        public int getTotalSeconds() {
            return totalHomeworkSeconds + totalTestSeconds + totalBookSeconds;
        }

        public int getTotalSessionsCount() {
            return totalHomeworkCount + totalTestCount + totalBookCount;
        }
    }

    private final Context appContext;

    public StudyDatabaseHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String sql = "CREATE TABLE " + TABLE_SESSIONS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_DATE + " TEXT NOT NULL, "
                + COL_TIME + " TEXT NOT NULL, "
                + COL_MODE + " TEXT NOT NULL, "
                + COL_SUBJECT + " TEXT NOT NULL, "
                + COL_DURATION + " INTEGER NOT NULL)";
        db.execSQL(sql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public static String getChildDeviceId(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String id = prefs.getString(KEY_CHILD_DEVICE_ID, "");
        if (id == null || id.isEmpty()) {
            id = "CZ" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.US);
            prefs.edit().putString(KEY_CHILD_DEVICE_ID, id).apply();
        }
        return id;
    }

    public static void setPairedParentIp(Context context, String role, String ip) {
        if (role == null || ip == null || ip.isEmpty()) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_PARENT_IP_PREFIX + role.toUpperCase(Locale.US), ip.trim()).apply();
    }

    public static String getPairedParentIp(Context context, String role) {
        if (role == null) return "";
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_PARENT_IP_PREFIX + role.toUpperCase(Locale.US), "");
    }

    public static boolean isUserOnboarded(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ONBOARDED, false);
    }

    public static void saveOnboardingProfile(Context context, String userName, int gradeLevel, boolean isGirl) {
        String cleanName = (userName != null && !userName.trim().isEmpty()) ? userName.trim() : "Öğrenci";
        if (gradeLevel < 1 || gradeLevel > 8) gradeLevel = 4;
        String gender = isGirl ? "GIRL" : "BOY";
        String defaultTheme = isGirl ? ThemeHelper.THEME_PINK : ThemeHelper.THEME_BLUE;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_ONBOARDED, true)
                .putString(KEY_USER_NAME, cleanName)
                .putInt(KEY_GRADE_LEVEL, gradeLevel)
                .putString(KEY_USER_GENDER, gender)
                .putString(KEY_THEME_COLOR, defaultTheme)
                .apply();
        BackupManager.saveStudentBackupAsync(context);
    }

    public static String getUserName(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String name = prefs.getString(KEY_USER_NAME, "");
        if (name == null || name.trim().isEmpty()) {
            return "Öğrenci";
        }
        return name.trim();
    }

    public static void setUserName(Context context, String userName) {
        if (userName == null || userName.trim().isEmpty()) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_USER_NAME, userName.trim()).apply();
        BackupManager.saveStudentBackupAsync(context);
    }

    public static int getGradeLevel(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int g = prefs.getInt(KEY_GRADE_LEVEL, 4);
        if (g < 1 || g > 8) g = 4;
        return g;
    }

    public static void setGradeLevel(Context context, int gradeLevel) {
        if (gradeLevel < 1 || gradeLevel > 8) gradeLevel = 4;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putInt(KEY_GRADE_LEVEL, gradeLevel).apply();
        BackupManager.saveStudentBackupAsync(context);
    }

    public static List<String> getSubjectsForCurrentGrade(Context context) {
        int grade = getGradeLevel(context);
        return getSubjectsForGrade(context, grade);
    }

    public static List<String> getSubjectsForGrade(Context context, int grade) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String key = KEY_SUBJECTS_PREFIX + grade;
        String jsonStr = prefs.getString(key, null);

        List<String> list = new ArrayList<>();
        if (jsonStr != null) {
            try {
                JSONArray arr = new JSONArray(jsonStr);
                for (int i = 0; i < arr.length(); i++) {
                    String s = arr.optString(i, "").trim();
                    if (!s.isEmpty()) list.add(s);
                }
                return list;
            } catch (Exception ignored) {
            }
        }

        if (grade == 4) {
            for (String s : DEFAULT_FOURTH_GRADE_SUBJECTS) {
                list.add(s);
            }
            saveSubjectsForGrade(context, grade, list);
        }
        return list;
    }

    public static void saveSubjectsForGrade(Context context, int grade, List<String> subjects) {
        JSONArray arr = new JSONArray();
        for (String s : subjects) {
            if (s != null && !s.trim().isEmpty()) {
                arr.put(s.trim());
            }
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_SUBJECTS_PREFIX + grade, arr.toString()).apply();
        BackupManager.saveStudentBackupAsync(context);
    }

    public static void addSubjectToCurrentGrade(Context context, String newSubject) {
        if (newSubject == null || newSubject.trim().isEmpty()) return;
        String clean = newSubject.trim();
        int grade = getGradeLevel(context);
        List<String> current = getSubjectsForCurrentGrade(context);
        for (String existing : current) {
            if (existing.equalsIgnoreCase(clean)) {
                return;
            }
        }
        current.add(clean);
        saveSubjectsForGrade(context, grade, current);
    }

    public static void removeSubjectFromCurrentGrade(Context context, int index) {
        int grade = getGradeLevel(context);
        List<String> current = getSubjectsForCurrentGrade(context);
        if (index >= 0 && index < current.size()) {
            current.remove(index);
            saveSubjectsForGrade(context, grade, current);
        }
    }

    public static String getThemeKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_THEME_COLOR, ThemeHelper.THEME_BLUE);
    }

    public static void setThemeKey(Context context, String themeKey) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_THEME_COLOR, themeKey).apply();
        BackupManager.saveStudentBackupAsync(context);
    }

    public static String buildRandomWelcomeAnnouncement(String userName) {
        Random rnd = new Random();
        String wish = RANDOM_WELCOME_WISHES[rnd.nextInt(RANDOM_WELCOME_WISHES.length)];
        return "Hoş geldin " + userName + "! " + wish;
    }

    public static void saveLastStudiedSubject(Context context, String mode, String subject) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_LAST_MODE, mode)
                .putString(KEY_LAST_SUBJECT, subject)
                .apply();
    }

    public static String getLastStudiedSubject(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_LAST_SUBJECT, "Türkçe");
    }

    public static String getLastStudiedMode(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_LAST_MODE, MODE_HOMEWORK);
    }

    public static String getTodayDateString() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static String getNowTimeString() {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
    }

    public void insertSession(String mode, String subject, int durationSeconds) {
        if (durationSeconds <= 0) {
            durationSeconds = 1;
        }
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_DATE, getTodayDateString());
        cv.put(COL_TIME, getNowTimeString());
        cv.put(COL_MODE, mode);
        cv.put(COL_SUBJECT, subject);
        cv.put(COL_DURATION, durationSeconds);
        db.insert(TABLE_SESSIONS, null, cv);

        // Yeni kayıt eklendiğinde yedeği otomatik güncelle
        BackupManager.saveStudentBackupAsync(appContext);
    }

    public List<SessionRecord> getSessionsForDate(String dateString) {
        List<SessionRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                COL_DATE + " = ?",
                new String[]{dateString},
                null,
                null,
                COL_ID + " DESC"
        );
        if (cursor != null) {
            while (cursor.moveToNext()) {
                SessionRecord rec = new SessionRecord();
                rec.id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID));
                rec.date = cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE));
                rec.time = cursor.getString(cursor.getColumnIndexOrThrow(COL_TIME));
                rec.mode = cursor.getString(cursor.getColumnIndexOrThrow(COL_MODE));
                rec.subject = cursor.getString(cursor.getColumnIndexOrThrow(COL_SUBJECT));
                rec.durationSeconds = cursor.getInt(cursor.getColumnIndexOrThrow(COL_DURATION));
                list.add(rec);
            }
            cursor.close();
        }
        return list;
    }

    public List<SessionRecord> getRecentSessions(int limit) {
        List<SessionRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                null,
                null,
                null,
                null,
                COL_ID + " DESC",
                String.valueOf(limit)
        );
        if (cursor != null) {
            while (cursor.moveToNext()) {
                SessionRecord rec = new SessionRecord();
                rec.id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID));
                rec.date = cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE));
                rec.time = cursor.getString(cursor.getColumnIndexOrThrow(COL_TIME));
                rec.mode = cursor.getString(cursor.getColumnIndexOrThrow(COL_MODE));
                rec.subject = cursor.getString(cursor.getColumnIndexOrThrow(COL_SUBJECT));
                rec.durationSeconds = cursor.getInt(cursor.getColumnIndexOrThrow(COL_DURATION));
                list.add(rec);
            }
            cursor.close();
        }
        return list;
    }

    /**
     * Sadece gerçek çalışmaları (Ödev, Test Çözümü, Kitap Okuma) sayar; oynanan oyunları çalışma saymaz!
     */
    public int getStudySessionCountForDate(String dateString) {
        List<SessionRecord> records = getSessionsForDate(dateString);
        int count = 0;
        for (SessionRecord r : records) {
            if (!MODE_GAME.equals(r.mode)) {
                count++;
            }
        }
        return count;
    }

    public int getTotalSecondsForDate(String dateString) {
        List<SessionRecord> records = getSessionsForDate(dateString);
        int sum = 0;
        for (SessionRecord r : records) {
            if (!MODE_GAME.equals(r.mode)) {
                sum += r.durationSeconds;
            }
        }
        return sum;
    }

    /**
     * Bugün yapılan toplam çalışma süresini (Ödev + Test + Kitap Okuma; Oyun hariç) döndürür.
     */
    public int getTodayStudySecondsExcludingGames() {
        return getTotalSecondsForDate(getTodayDateString());
    }

    private static void ensureEntDateCurrent(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String savedDate = prefs.getString(KEY_ENT_DATE, "");
        String today = getTodayDateString();
        if (!today.equals(savedDate)) {
            prefs.edit()
                    .putString(KEY_ENT_DATE, today)
                    .putInt(KEY_CONSUMED_STUDY_FOR_ENT, 0)
                    .putInt(KEY_CURRENT_ENT_SPENT, 0)
                    .apply();
        }
    }

    public static int getConsumedStudyForEntSeconds(Context context) {
        ensureEntDateCurrent(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_CONSUMED_STUDY_FOR_ENT, 0);
    }

    public static int getCurrentEntElapsedSafe(Context context) {
        return getCurrentEntSpentSeconds(context);
    }

    public static int getCurrentEntSpentSeconds(Context context) {
        ensureEntDateCurrent(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_CURRENT_ENT_SPENT, 0);
    }

    public static void setCurrentEntSpentSeconds(Context context, int seconds) {
        ensureEntDateCurrent(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putInt(KEY_CURRENT_ENT_SPENT, Math.max(0, seconds)).apply();
    }

    /**
     * Eğlence özelliğinin açık olup olmadığını kontrol eder:
     * Günlük kullanılabilir çalışma süresi en az 40 dakika (2400 sn) olmalıdır.
     */
    public boolean isEntertainmentUnlocked(Context context) {
        ensureEntDateCurrent(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_PARENT_BONUS_ENT_UNLOCKED, false)) {
            return true;
        }
        int todayStudy = getTodayStudySecondsExcludingGames();
        int consumed = getConsumedStudyForEntSeconds(context);
        return (todayStudy - consumed) >= FULL_STUDY_CYCLE_SECONDS;
    }

    public void grantParentBonusBreak10Min(Context context) {
        ensureEntDateCurrent(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_PARENT_BONUS_ENT_UNLOCKED, true)
                .putInt(KEY_CURRENT_ENT_SPENT, 0)
                .apply();
    }

    public int getRemainingStudySecondsToUnlockEntertainment(Context context) {
        int todayStudy = getTodayStudySecondsExcludingGames();
        int consumed = getConsumedStudyForEntSeconds(context);
        int available = todayStudy - consumed;
        if (available >= FULL_STUDY_CYCLE_SECONDS) return 0;
        return FULL_STUDY_CYCLE_SECONDS - Math.max(0, available);
    }

    /**
     * Eğlence ekranında 12 dakika dolduğunda (11. dakika uyarısından 1 dk sonra):
     * Eğlence özelliğini yeniden kilitler ve tekrar açılması için 40 dakika yeni çalışma gerektirir!
     */
    public void relockEntertainmentAfterLimit(Context context) {
        ensureEntDateCurrent(context);
        int todayStudy = getTodayStudySecondsExcludingGames();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putInt(KEY_CONSUMED_STUDY_FOR_ENT, todayStudy)
                .putInt(KEY_CURRENT_ENT_SPENT, 0)
                .putBoolean(KEY_PARENT_BONUS_ENT_UNLOCKED, false)
                .apply();
    }

    public Set<String> getStudiedDatesSet() {
        Set<String> dates = new HashSet<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT DISTINCT " + COL_DATE + " FROM " + TABLE_SESSIONS + " WHERE " + COL_MODE + " != ?",
                new String[]{MODE_GAME}
        );
        if (cursor != null) {
            while (cursor.moveToNext()) {
                String d = cursor.getString(0);
                if (d != null && !d.isEmpty()) dates.add(d);
            }
            cursor.close();
        }
        return dates;
    }

    public WeeklyStats getWeeklyStats() {
        WeeklyStats stats = new WeeklyStats();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar cal = Calendar.getInstance();
        String endDate = sdf.format(cal.getTime());
        cal.add(Calendar.DAY_OF_YEAR, -6);
        String startDate = sdf.format(cal.getTime());

        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                COL_DATE + " >= ? AND " + COL_DATE + " <= ?",
                new String[]{startDate, endDate},
                null,
                null,
                null
        );

        Set<String> activeDays = new HashSet<>();
        Set<String> subjects = new HashSet<>();

        if (cursor != null) {
            while (cursor.moveToNext()) {
                String date = cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE));
                String mode = cursor.getString(cursor.getColumnIndexOrThrow(COL_MODE));
                String subject = cursor.getString(cursor.getColumnIndexOrThrow(COL_SUBJECT));
                int duration = cursor.getInt(cursor.getColumnIndexOrThrow(COL_DURATION));

                if (MODE_GAME.equals(mode)) {
                    stats.totalGameCount++;
                    stats.totalGameSeconds += duration;
                } else {
                    activeDays.add(date);
                    subjects.add(subject);
                    if (MODE_TEST.equals(mode)) {
                        stats.totalTestCount++;
                        stats.totalTestSeconds += duration;
                    } else if (MODE_BOOK.equals(mode)) {
                        stats.totalBookCount++;
                        stats.totalBookSeconds += duration;
                    } else {
                        stats.totalHomeworkCount++;
                        stats.totalHomeworkSeconds += duration;
                    }
                }
            }
            cursor.close();
        }
        stats.activeDaysCount = activeDays.size();
        stats.distinctSubjectsCount = subjects.size();
        return stats;
    }

    private static final String KEY_CYCLE_RESET_LOCKED = "cycle_reset_or_break_done";

    /**
     * Önceki dersten kalan çalışma süresini döndürür.
     * Uygulama güncellense veya yeniden başlatılsa bile bugünün Takvim (SQLite) kayıtlarından
     * 40 dakikalık döngü içindeki önceki çalışma süresini otomatik hesaplar ve korur.
     */
    public static int getCarriedCycleSeconds(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String savedDate = prefs.getString(KEY_CARRIED_DATE, "");
        String today = getTodayDateString();
        if (!today.equals(savedDate)) {
            prefs.edit()
                    .putString(KEY_CARRIED_DATE, today)
                    .putInt(KEY_CARRIED_SECONDS, 0)
                    .putBoolean(KEY_CYCLE_RESET_LOCKED, false)
                    .commit();
            return 0;
        }
        int carried = prefs.getInt(KEY_CARRIED_SECONDS, 0);
        boolean resetLocked = prefs.getBoolean(KEY_CYCLE_RESET_LOCKED, false);

        // Eğer güncelleme veya yeniden başlatma sonrası hafızadaki değer 0 ise
        // ve kullanıcı manuel sıfırlama yapmadıysa, bugünkü Takvim kayıtlarından kalan döngüyü otomatik al!
        if (carried == 0 && !resetLocked) {
            try {
                StudyDatabaseHelper db = new StudyDatabaseHelper(context);
                int todayStudyTotal = db.getTodayStudySecondsExcludingGames();
                int remainder = todayStudyTotal % FULL_STUDY_CYCLE_SECONDS;
                if (remainder > 0) {
                    carried = remainder;
                    prefs.edit().putInt(KEY_CARRIED_SECONDS, carried).commit();
                }
            } catch (Exception ignored) {
            }
        }

        if (carried < 0 || carried >= FULL_STUDY_CYCLE_SECONDS) {
            return 0;
        }
        return carried;
    }

    public static void setCarriedCycleSeconds(Context context, int seconds) {
        int normalized = seconds;
        if (normalized < 0 || normalized >= FULL_STUDY_CYCLE_SECONDS) {
            normalized = 0;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_CARRIED_DATE, getTodayDateString())
                .putInt(KEY_CARRIED_SECONDS, normalized)
                .putBoolean(KEY_CYCLE_RESET_LOCKED, normalized == 0)
                .commit();
    }

    public static void resetCarriedCycleSeconds(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_CARRIED_DATE, getTodayDateString())
                .putInt(KEY_CARRIED_SECONDS, 0)
                .putBoolean(KEY_CYCLE_RESET_LOCKED, true)
                .commit();
    }

    public static String getGitHubRepo(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String custom = prefs.getString(KEY_GITHUB_REPO, "");
        if (custom != null && !custom.trim().isEmpty()) {
            return custom.trim();
        }
        return BuildConfig.DEFAULT_GITHUB_REPO;
    }

    public static void setGitHubRepo(Context context, String repo) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_GITHUB_REPO, repo.trim()).apply();
    }

    public static String formatDurationTr(int totalSeconds) {
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        if (mins > 0 && secs > 0) {
            return mins + " dk " + secs + " sn";
        } else if (mins > 0) {
            return mins + " dakika";
        } else {
            return secs + " saniye";
        }
    }

    public static String formatClock(int totalSeconds) {
        if (totalSeconds < 0) totalSeconds = 0;
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    /**
     * Öğrenci uygulamasının tüm profil, ayar ve takvim geçmişini tek bir JSON nesnesine aktarır.
     */
    public JSONObject exportFullBackupJson(Context context) throws Exception {
        JSONObject root = new JSONObject();
        String nowStr = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(new Date());
        root.put("backupType", "STUDENT");
        root.put("backupDate", nowStr);
        root.put("childId", getChildDeviceId(context));
        root.put("userName", getUserName(context));
        root.put("gradeLevel", getGradeLevel(context));
        root.put("themeKey", getThemeKey(context));
        root.put("anneIp", getPairedParentIp(context, "ANNE"));
        root.put("babaIp", getPairedParentIp(context, "BABA"));
        root.put("carriedCycleSeconds", getCarriedCycleSeconds(context));
        root.put("githubRepo", getGitHubRepo(context));
        root.put("allowOtherPhoneFeatures", isParentAlwaysAllowOtherFeatures(context));

        JSONObject gradesObj = new JSONObject();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        for (int g = 1; g <= 8; g++) {
            String raw = prefs.getString(KEY_SUBJECTS_PREFIX + g, null);
            if (raw != null) {
                gradesObj.put(String.valueOf(g), new JSONArray(raw));
            }
        }
        root.put("customSubjectsByGrade", gradesObj);

        List<SessionRecord> allSessions = getRecentSessions(2000);
        JSONArray sessArr = new JSONArray();
        for (int i = allSessions.size() - 1; i >= 0; i--) {
            SessionRecord r = allSessions.get(i);
            JSONObject item = new JSONObject();
            item.put("date", r.date);
            item.put("time", r.time);
            item.put("mode", r.mode);
            item.put("subject", r.subject);
            item.put("durationSeconds", r.durationSeconds);
            sessArr.put(item);
        }
        root.put("sessions", sessArr);
        root.put("gameProgress", exportGameProgressJson(context));
        return root;
    }

    /**
     * Yedek JSON verisinden tüm profil, ayar ve takvim kayıtlarını geri yükler.
     */
    public void restoreFromBackupJson(Context context, JSONObject root) throws Exception {
        String childId = root.optString("childId", "");
        String userName = root.optString("userName", "Öğrenci");
        int gradeLevel = root.optInt("gradeLevel", 4);
        String themeKey = root.optString("themeKey", ThemeHelper.THEME_BLUE);
        String anneIp = root.optString("anneIp", "");
        String babaIp = root.optString("babaIp", "");

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        ed.putBoolean(KEY_ONBOARDED, true);
        if (!childId.isEmpty()) ed.putString(KEY_CHILD_DEVICE_ID, childId);
        ed.putString(KEY_USER_NAME, userName);
        ed.putInt(KEY_GRADE_LEVEL, gradeLevel);
        ed.putString(KEY_THEME_COLOR, themeKey);
        if (!anneIp.isEmpty()) ed.putString(KEY_PARENT_IP_PREFIX + "ANNE", anneIp);
        if (!babaIp.isEmpty()) ed.putString(KEY_PARENT_IP_PREFIX + "BABA", babaIp);
        ed.putBoolean(KEY_PARENT_ALWAYS_ALLOW_PHONE, root.optBoolean("allowOtherPhoneFeatures", false));
        String backedRepo = root.optString("githubRepo", "");
        if (!backedRepo.isEmpty() && !backedRepo.equals("kullanici/calisma-zamanlayici")) {
            ed.putString(KEY_GITHUB_REPO, backedRepo);
        }
        int backedCarried = root.optInt("carriedCycleSeconds", 0);
        if (backedCarried > 0 && backedCarried < FULL_STUDY_CYCLE_SECONDS) {
            ed.putString(KEY_CARRIED_DATE, getTodayDateString());
            ed.putInt(KEY_CARRIED_SECONDS, backedCarried);
        }

        JSONObject gradesObj = root.optJSONObject("customSubjectsByGrade");
        if (gradesObj != null) {
            for (int g = 1; g <= 8; g++) {
                JSONArray arr = gradesObj.optJSONArray(String.valueOf(g));
                if (arr != null) {
                    ed.putString(KEY_SUBJECTS_PREFIX + g, arr.toString());
                }
            }
        }
        ed.apply();

        restoreGameProgressJson(context, root.optJSONObject("gameProgress"));
        JSONArray sessArr = root.optJSONArray("sessions");
        if (sessArr != null) {
            SQLiteDatabase db = getWritableDatabase();
            db.delete(TABLE_SESSIONS, null, null);
            for (int i = 0; i < sessArr.length(); i++) {
                JSONObject item = sessArr.getJSONObject(i);
                ContentValues cv = new ContentValues();
                cv.put(COL_DATE, item.optString("date", getTodayDateString()));
                cv.put(COL_TIME, item.optString("time", "12:00"));
                cv.put(COL_MODE, item.optString("mode", MODE_HOMEWORK));
                cv.put(COL_SUBJECT, item.optString("subject", "Türkçe"));
                cv.put(COL_DURATION, item.optInt("durationSeconds", 60));
                db.insert(TABLE_SESSIONS, null, cv);
            }
        }
    }

    // =========================================================================
    // KALICI OYUN SEVİYESİ HAFIZASI VE YEDEKTEN GERİ YÜKLEME SİSTEMİ
    // =========================================================================
    private static final String KEY_GAME_LEVEL_PREFIX = "saved_game_level_";
    private static final String PREFS_TOWER = "BulmacaKulesiSavePrefs";

    public static int getSavedGameLevel(Context context, String gameKey, int defaultLevel) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int lvl = prefs.getInt(KEY_GAME_LEVEL_PREFIX + gameKey, defaultLevel);
        return Math.max(1, lvl);
    }

    public static void saveGameLevel(Context context, String gameKey, int level) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putInt(KEY_GAME_LEVEL_PREFIX + gameKey, Math.max(1, level)).apply();
        BackupManager.saveStudentBackupAsync(context);
    }

    public static JSONObject exportGameProgressJson(Context context) {
        JSONObject gp = new JSONObject();
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String[] keys = new String[]{
                    "jump_current_stage", "jump_max_stage", "jump_high_score",
                    "car_race_level", "car_race_high_score",
                    "xox_level", "xox_wins",
                    "checkers_level", "checkers_wins",
                    "quiz_level_0", "quiz_level_1", "quiz_level_2", "quiz_level_3",
                    "quiz_level_4", "quiz_level_5", "quiz_level_6", "quiz_level_7"
            };
            for (String k : keys) {
                gp.put(k, prefs.getInt(KEY_GAME_LEVEL_PREFIX + k, 1));
            }
            SharedPreferences towerPrefs = context.getSharedPreferences(PREFS_TOWER, Context.MODE_PRIVATE);
            gp.put("tower_unlockedMaxFloor", towerPrefs.getInt("unlockedMaxFloor", 1));
            gp.put("tower_currentFloor", towerPrefs.getInt("currentFloor", 1));
            gp.put("tower_totalGoldenScrews", towerPrefs.getInt("totalGoldenScrews", 6));
            gp.put("tower_totalCrystalsCollected", towerPrefs.getInt("totalCrystalsCollected", 0));
            gp.put("tower_equippedHat", towerPrefs.getInt("equippedHat", 0));
            gp.put("tower_equippedCape", towerPrefs.getInt("equippedCape", 0));
            gp.put("tower_equippedBag", towerPrefs.getInt("equippedBag", 0));
            gp.put("tower_ownedMask", towerPrefs.getInt("ownedMask", 1));
        } catch (Exception ignored) {
        }
        return gp;
    }

    public static void restoreGameProgressJson(Context context, JSONObject gp) {
        if (gp == null) return;
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            String[] keys = new String[]{
                    "jump_current_stage", "jump_max_stage", "jump_high_score",
                    "car_race_level", "car_race_high_score",
                    "xox_level", "xox_wins",
                    "checkers_level", "checkers_wins",
                    "quiz_level_0", "quiz_level_1", "quiz_level_2", "quiz_level_3",
                    "quiz_level_4", "quiz_level_5", "quiz_level_6", "quiz_level_7"
            };
            for (String k : keys) {
                if (gp.has(k)) {
                    ed.putInt(KEY_GAME_LEVEL_PREFIX + k, gp.optInt(k, 1));
                }
            }
            ed.apply();

            SharedPreferences towerPrefs = context.getSharedPreferences(PREFS_TOWER, Context.MODE_PRIVATE);
            towerPrefs.edit()
                    .putInt("unlockedMaxFloor", gp.optInt("tower_unlockedMaxFloor", 1))
                    .putInt("currentFloor", gp.optInt("tower_currentFloor", 1))
                    .putInt("totalGoldenScrews", gp.optInt("tower_totalGoldenScrews", 6))
                    .putInt("totalCrystalsCollected", gp.optInt("tower_totalCrystalsCollected", 0))
                    .putInt("equippedHat", gp.optInt("tower_equippedHat", 0))
                    .putInt("equippedCape", gp.optInt("tower_equippedCape", 0))
                    .putInt("equippedBag", gp.optInt("tower_equippedBag", 0))
                    .putInt("ownedMask", gp.optInt("tower_ownedMask", 1))
                    .apply();
        } catch (Exception ignored) {
        }
    }


    // =========================================================================
    // LAUNCHER KİLİDİ VE MOLADA TELEFONUN DİĞER ÖZELLİKLERİNİ KULLANMA İZİNLERİ
    // =========================================================================
    private static final String KEY_PARENT_ALWAYS_ALLOW_PHONE = "parent_always_allow_other_features";
    private static final String KEY_ONE_TIME_BREAK_PHONE_GRANTED = "one_time_break_phone_granted";
    private static final String KEY_BREAK_PERMISSION_BUTTON_UNLOCKED = "break_permission_btn_unlocked";
    private static final String KEY_BREAK_PERMISSION_PENDING = "break_permission_request_pending";

    public static boolean isParentAlwaysAllowOtherFeatures(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_PARENT_ALWAYS_ALLOW_PHONE, false);
    }

    public static void setParentAlwaysAllowOtherFeatures(Context context, boolean allow) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_PARENT_ALWAYS_ALLOW_PHONE, allow).apply();
        BackupManager.saveStudentBackupAsync(context);
    }

    public static boolean isOneTimeBreakPhoneGranted(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ONE_TIME_BREAK_PHONE_GRANTED, false);
    }

    public static void setOneTimeBreakPhoneGranted(Context context, boolean granted) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_ONE_TIME_BREAK_PHONE_GRANTED, granted)
                .putBoolean(KEY_BREAK_PERMISSION_PENDING, false)
                .apply();
    }

    public static boolean isBreakPermissionButtonUnlocked(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_BREAK_PERMISSION_BUTTON_UNLOCKED, false);
    }

    public static void setBreakPermissionButtonUnlocked(Context context, boolean unlocked) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_BREAK_PERMISSION_BUTTON_UNLOCKED, unlocked).apply();
    }

    public static boolean isBreakPermissionPending(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_BREAK_PERMISSION_PENDING, false);
    }

    public static void setBreakPermissionPending(Context context, boolean pending) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_BREAK_PERMISSION_PENDING, pending).apply();
    }

    public static void clearOneTimeBreakPermissions(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_ONE_TIME_BREAK_PHONE_GRANTED, false)
                .putBoolean(KEY_BREAK_PERMISSION_BUTTON_UNLOCKED, false)
                .putBoolean(KEY_BREAK_PERMISSION_PENDING, false)
                .apply();
    }

}
