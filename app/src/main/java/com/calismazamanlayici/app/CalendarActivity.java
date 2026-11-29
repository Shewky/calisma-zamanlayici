package com.calismazamanlayici.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class CalendarActivity extends Activity {

    private static final String[] TR_MONTHS = new String[]{
            "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
            "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
    };
    private static final String[] TR_WEEKDAYS = new String[]{"Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz"};

    private TextView tvSelectedDateTitle;
    private TextView tvSelectedDateSummary;
    private LinearLayout layoutDateRecordsList;
    private LinearLayout layoutCustomCalendarContainer;
    private StudyDatabaseHelper dbHelper;

    private final Calendar displayedMonth = Calendar.getInstance();
    private String selectedDateStr = "";
    private String todayDateStr = "";
    private Set<String> studiedDates;

    @Override
    protected void onResume() {
        super.onResume();
        TimerForegroundService.setStudentActivityInForeground(true);
        studiedDates = dbHelper.getStudiedDatesSet();
        renderMonthGrid();
    }

    @Override
    protected void onPause() {
        TimerForegroundService.setStudentActivityInForeground(false);
        super.onPause();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calendar);

        dbHelper = new StudyDatabaseHelper(this);
        ScrollView scrollRootCalendar = findViewById(R.id.scrollRootCalendar);
        LinearLayout layoutCalendarHeaderCard = findViewById(R.id.layoutCalendarHeaderCard);
        TextView tvCalendarHeaderTitle = findViewById(R.id.tvCalendarHeaderTitle);
        layoutCustomCalendarContainer = findViewById(R.id.layoutCustomCalendarContainer);
        tvSelectedDateTitle = findViewById(R.id.tvSelectedDateTitle);
        tvSelectedDateSummary = findViewById(R.id.tvSelectedDateSummary);
        layoutDateRecordsList = findViewById(R.id.layoutDateRecordsList);
        Button btnBack = findViewById(R.id.btnBackFromCalendar);

        ThemeHelper.applyWindowAndSurface(this, scrollRootCalendar);
        ThemeHelper.styleHeader(this, layoutCalendarHeaderCard);
        ThemeHelper.stylePrimaryButton(this, btnBack);

        String userName = StudyDatabaseHelper.getUserName(this);
        tvCalendarHeaderTitle.setText("📅 " + userName + " • Çalışma ve Etkinlik Takvimi");

        todayDateStr = StudyDatabaseHelper.getTodayDateString();
        selectedDateStr = todayDateStr;
        studiedDates = dbHelper.getStudiedDatesSet();

        renderMonthGrid();
        loadRecordsForDate(selectedDateStr);

        btnBack.setOnClickListener(v -> finish());
    }

    private void renderMonthGrid() {
        if (layoutCustomCalendarContainer == null) return;
        layoutCustomCalendarContainer.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;

        int year = displayedMonth.get(Calendar.YEAR);
        int month = displayedMonth.get(Calendar.MONTH);

        // Ay navigasyon satırı (◀️ Ay Yıl ▶️)
        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        navRow.setGravity(Gravity.CENTER_VERTICAL);
        navRow.setPadding(0, (int) (4 * dp), 0, (int) (8 * dp));

        Button btnPrev = new Button(this);
        btnPrev.setText("◀️");
        btnPrev.setTextSize(15f);
        btnPrev.setAllCaps(false);
        LinearLayout.LayoutParams navBtnLp = new LinearLayout.LayoutParams((int) (48 * dp), (int) (40 * dp));
        btnPrev.setLayoutParams(navBtnLp);
        btnPrev.setOnClickListener(v -> {
            displayedMonth.add(Calendar.MONTH, -1);
            renderMonthGrid();
        });

        TextView tvMonthTitle = new TextView(this);
        tvMonthTitle.setText(TR_MONTHS[month] + " " + year);
        tvMonthTitle.setTextSize(17f);
        tvMonthTitle.setTypeface(null, Typeface.BOLD);
        tvMonthTitle.setTextColor(0xFF0F172A);
        tvMonthTitle.setGravity(Gravity.CENTER);
        tvMonthTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button btnNext = new Button(this);
        btnNext.setText("▶️");
        btnNext.setTextSize(15f);
        btnNext.setAllCaps(false);
        btnNext.setLayoutParams(navBtnLp);
        btnNext.setOnClickListener(v -> {
            displayedMonth.add(Calendar.MONTH, 1);
            renderMonthGrid();
        });

        navRow.addView(btnPrev);
        navRow.addView(tvMonthTitle);
        navRow.addView(btnNext);
        layoutCustomCalendarContainer.addView(navRow);

        // Açıklama (Legend) satırı
        TextView tvLegend = new TextView(this);
        tvLegend.setText("🟢 Çalışma Yapılan Gün   •   ⚪ Çalışma Olmayan Gün   •   🔵 Seçili");
        tvLegend.setTextSize(11.5f);
        tvLegend.setTextColor(0xFF475569);
        tvLegend.setGravity(Gravity.CENTER);
        tvLegend.setPadding(0, 0, 0, (int) (8 * dp));
        layoutCustomCalendarContainer.addView(tvLegend);

        // Haftanın günleri başlığı (Pzt .. Paz)
        LinearLayout weekRow = new LinearLayout(this);
        weekRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String wd : TR_WEEKDAYS) {
            TextView tvWd = new TextView(this);
            tvWd.setText(wd);
            tvWd.setTextSize(12f);
            tvWd.setTypeface(null, Typeface.BOLD);
            tvWd.setTextColor(0xFF64748B);
            tvWd.setGravity(Gravity.CENTER);
            tvWd.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            weekRow.addView(tvWd);
        }
        layoutCustomCalendarContainer.addView(weekRow);

        Calendar firstDay = (Calendar) displayedMonth.clone();
        firstDay.set(Calendar.DAY_OF_MONTH, 1);
        int dow = firstDay.get(Calendar.DAY_OF_WEEK); // Sun=1, Mon=2 .. Sat=7
        int leadingBlanks = (dow == Calendar.SUNDAY) ? 6 : (dow - Calendar.MONDAY);
        int daysInMonth = firstDay.getActualMaximum(Calendar.DAY_OF_MONTH);

        int dayNum = 1;
        for (int row = 0; row < 6 && dayNum <= daysInMonth; row++) {
            LinearLayout dayRow = new LinearLayout(this);
            dayRow.setOrientation(LinearLayout.HORIZONTAL);
            dayRow.setPadding(0, (int) (3 * dp), 0, (int) (3 * dp));

            for (int col = 0; col < 7; col++) {
                int cellIdx = row * 7 + col;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, (int) (46 * dp), 1f);
                cellLp.setMargins((int) (2 * dp), (int) (2 * dp), (int) (2 * dp), (int) (2 * dp));

                if (cellIdx < leadingBlanks || dayNum > daysInMonth) {
                    TextView blank = new TextView(this);
                    blank.setLayoutParams(cellLp);
                    dayRow.addView(blank);
                } else {
                    final int d = dayNum;
                    final String dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, d);
                    boolean hasStudy = (studiedDates != null && studiedDates.contains(dateKey));
                    boolean isSelected = dateKey.equals(selectedDateStr);
                    boolean isFuture = dateKey.compareTo(todayDateStr) > 0;

                    TextView cell = new TextView(this);
                    cell.setLayoutParams(cellLp);
                    cell.setGravity(Gravity.CENTER);
                    cell.setTextSize(12.5f);
                    cell.setLineSpacing(0f, 0.92f);

                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(10f * dp);

                    if (hasStudy) {
                        cell.setText(d + "\n✓");
                        cell.setTypeface(null, Typeface.BOLD);
                        cell.setTextColor(0xFF14532D);
                        bg.setColor(0xFFDCFCE7);
                        bg.setStroke((int) ((isSelected ? 2.5f : 1.2f) * dp), isSelected ? 0xFF2563EB : 0xFF16A34A);
                    } else if (!isFuture) {
                        cell.setText(d + "\n—");
                        cell.setTypeface(null, isSelected ? Typeface.BOLD : Typeface.NORMAL);
                        cell.setTextColor(0xFF94A3B8);
                        bg.setColor(0xFFF1F5F9);
                        bg.setStroke((int) ((isSelected ? 2.5f : 1.0f) * dp), isSelected ? 0xFF2563EB : 0xFFCBD5E1);
                    } else {
                        cell.setText(String.valueOf(d));
                        cell.setTextColor(0xFFCBD5E1);
                        bg.setColor(0xFFFFFFFF);
                        if (isSelected) {
                            bg.setStroke((int) (2.5f * dp), 0xFF2563EB);
                        }
                    }

                    cell.setBackground(bg);
                    cell.setOnClickListener(v -> {
                        selectedDateStr = dateKey;
                        renderMonthGrid();
                        loadRecordsForDate(dateKey);
                    });
                    dayRow.addView(cell);
                    dayNum++;
                }
            }
            layoutCustomCalendarContainer.addView(dayRow);
        }
    }

    private void loadRecordsForDate(String dateString) {
        boolean hasStudy = (studiedDates != null && studiedDates.contains(dateString));
        tvSelectedDateTitle.setText("📌 Seçilen Gün: " + dateString + (hasStudy ? "  (🟢 Çalışma Yapıldı)" : "  (⚪ Çalışma Yok)"));
        List<StudyDatabaseHelper.SessionRecord> records = dbHelper.getSessionsForDate(dateString);

        int hwSeconds = 0;
        int testSeconds = 0;
        int bookSeconds = 0;
        int gameSeconds = 0;
        for (StudyDatabaseHelper.SessionRecord r : records) {
            if (StudyDatabaseHelper.MODE_TEST.equals(r.mode)) {
                testSeconds += r.durationSeconds;
            } else if (StudyDatabaseHelper.MODE_BOOK.equals(r.mode)) {
                bookSeconds += r.durationSeconds;
            } else if (StudyDatabaseHelper.MODE_GAME.equals(r.mode)) {
                gameSeconds += r.durationSeconds;
            } else {
                hwSeconds += r.durationSeconds;
            }
        }

        tvSelectedDateSummary.setText("📚 Ödev: " + StudyDatabaseHelper.formatDurationTr(hwSeconds)
                + " • 📝 Test: " + StudyDatabaseHelper.formatDurationTr(testSeconds)
                + "\n📖 Kitap: " + StudyDatabaseHelper.formatDurationTr(bookSeconds)
                + " • 🎮 Oyun: " + StudyDatabaseHelper.formatDurationTr(gameSeconds));

        layoutDateRecordsList.removeAllViews();
        int pad = (int) (10 * getResources().getDisplayMetrics().density);

        if (records.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("Bu tarihte henüz kaydedilmiş bir ödev, test çözümü, kitap okuma veya oyun kaydı bulunmuyor.");
            emptyTv.setTextColor(0xFF4B5563);
            emptyTv.setTextSize(14f);
            emptyTv.setPadding(0, pad, 0, pad);
            layoutDateRecordsList.addView(emptyTv);
            return;
        }

        for (StudyDatabaseHelper.SessionRecord rec : records) {
            TextView itemTv = new TextView(this);
            String icon;
            if (StudyDatabaseHelper.MODE_TEST.equals(rec.mode)) {
                icon = "📝 [Test Çözümü] ";
            } else if (StudyDatabaseHelper.MODE_BOOK.equals(rec.mode)) {
                icon = "📖 [Kitap Okuma] ";
            } else if (StudyDatabaseHelper.MODE_GAME.equals(rec.mode)) {
                icon = "🎮 [Eğlence / Oyun] ";
            } else {
                icon = "📚 [Ödev] ";
            }
            itemTv.setText(icon + rec.subject + " — " + StudyDatabaseHelper.formatDurationTr(rec.durationSeconds)
                    + " (Saat: " + rec.time + ")");
            itemTv.setTextColor(0xFF1F2937);
            itemTv.setTextSize(15f);
            itemTv.setPadding(0, pad / 2, 0, pad / 2);
            layoutDateRecordsList.addView(itemTv);
        }
    }
}
