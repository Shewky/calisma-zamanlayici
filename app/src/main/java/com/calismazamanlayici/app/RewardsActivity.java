package com.calismazamanlayici.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class RewardsActivity extends Activity {

    private StudyDatabaseHelper dbHelper;
    private TextView tvWeeklySummaryStats;
    private LinearLayout layoutBadgesContainer;
    private boolean togglePraise = false;

    @Override
    protected void onResume() {
        super.onResume();
        TimerForegroundService.setStudentActivityInForeground(true);
    }

    @Override
    protected void onPause() {
        TimerForegroundService.setStudentActivityInForeground(false);
        super.onPause();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rewards);

        dbHelper = new StudyDatabaseHelper(this);
        ScrollView scrollRootRewards = findViewById(R.id.scrollRootRewards);
        LinearLayout layoutRewardsHeaderCard = findViewById(R.id.layoutRewardsHeaderCard);
        TextView tvRewardsHeaderTitle = findViewById(R.id.tvRewardsHeaderTitle);
        tvWeeklySummaryStats = findViewById(R.id.tvWeeklySummaryStats);
        layoutBadgesContainer = findViewById(R.id.layoutBadgesContainer);
        Button btnPlayPraiseVoice = findViewById(R.id.btnPlayPraiseVoice);
        Button btnBack = findViewById(R.id.btnBackFromRewards);

        ThemeHelper.applyWindowAndSurface(this, scrollRootRewards);
        ThemeHelper.styleHeader(this, layoutRewardsHeaderCard);
        ThemeHelper.styleAccentButton(this, btnPlayPraiseVoice);
        ThemeHelper.stylePrimaryButton(this, btnBack);

        final String userName = StudyDatabaseHelper.getUserName(this);
        tvRewardsHeaderTitle.setText("🏆 " + userName + " • Başarı Ödülleri");
        btnPlayPraiseVoice.setText("🎉 Başarı Anonsunu Dinle (Aferin " + userName + "!)");

        StudyDatabaseHelper.WeeklyStats stats = dbHelper.getWeeklyStats();
        renderBadges(userName, stats);

        if (stats.getTotalSessionsCount() > 0) {
            triggerPraiseSpeech("Aferin " + userName + ", çalışmaya devam et");
        }

        btnPlayPraiseVoice.setOnClickListener(v -> {
            togglePraise = !togglePraise;
            if (togglePraise) {
                triggerPraiseSpeech("Aferin " + userName + ", çalışmaya devam et");
            } else {
                triggerPraiseSpeech("Aferin " + userName + ", nice başarılı günlere");
            }
        });

        btnBack.setOnClickListener(v -> finish());
    }

    private void triggerPraiseSpeech(String text) {
        Intent i = new Intent(this, TimerForegroundService.class);
        i.setAction(TimerForegroundService.ACTION_SPEAK_CUSTOM);
        i.putExtra(TimerForegroundService.EXTRA_CUSTOM_SPEECH, text);
        startService(i);
    }

    private void renderBadges(String userName, StudyDatabaseHelper.WeeklyStats stats) {
        tvWeeklySummaryStats.setText("Son 7 Günde: " + stats.totalHomeworkCount + " Ödev, "
                + stats.totalTestCount + " Test, "
                + stats.totalBookCount + " Kitap Okuma ("
                + StudyDatabaseHelper.formatDurationTr(stats.getTotalSeconds()) + ")");

        layoutBadgesContainer.removeAllViews();

        int grade = StudyDatabaseHelper.getGradeLevel(this);

        addBadgeCard(
                "🌟 İlk Adım Yıldızı",
                "Haftada ilk ödev, test veya kitap okuma çalışmasını başarıyla tamamlama ödülü!",
                stats.getTotalSessionsCount() >= 1
        );
        addBadgeCard(
                "🐝 Çalışkan Arı Ödülü",
                "Haftada en az 3 çalışmayı bitirme ödülü! Aferin " + userName + "!",
                stats.getTotalSessionsCount() >= 3
        );
        addBadgeCard(
                "🔥 Azimli Öğrenci Rozeti",
                "Haftada en az 7 farklı çalışma oturumu tamamlayarak harika bir tempo yakalama ödülü!",
                stats.getTotalSessionsCount() >= 7
        );
        addBadgeCard(
                "🚀 Süper Maratoncu",
                "Haftada 12 ve üzeri çalışma tamamlayarak zirveye çıkma ödülü!",
                stats.getTotalSessionsCount() >= 12
        );
        addBadgeCard(
                "📖 Kitap Kurdu Madalyası",
                "Haftada en az 1 kitap okuma oturumu tamamlayarak okuma alışkanlığını sürdürme ödülü!",
                stats.totalBookCount >= 1
        );
        addBadgeCard(
                "📚 Kütüphane Kaşifi",
                "Haftada en az 3 kitap okuma oturumu veya toplam 60 dakika kitap okuma ödülü!",
                stats.totalBookCount >= 3 || stats.totalBookSeconds >= 60 * 60
        );
        addBadgeCard(
                "✏️ " + grade + ". Sınıf Ödev Kahramanı",
                "Haftalık toplam 40 dakika ve üzeri ödev çalışma ödülü!",
                stats.totalHomeworkSeconds >= 40 * 60
        );
        addBadgeCard(
                "🏅 Altın Defter Ödülü",
                "Haftalık toplam 120 dakika (2 saat) ve üzeri ödev tamamlayarak disiplin gösterme ödülü!",
                stats.totalHomeworkSeconds >= 120 * 60
        );
        addBadgeCard(
                "🎯 Süper Test Ustası",
                "Haftada en az 2 test çözümünü başarıyla tamamlama ödülü!",
                stats.totalTestCount >= 2
        );
        addBadgeCard(
                "🧠 Soru Avcısı Kupası",
                "Haftada en az 5 test çözümü tamamlayarak sınavlara güçlü hazırlanma kupası!",
                stats.totalTestCount >= 5
        );
        addBadgeCard(
                "📅 İstikrar Yıldızı (3 Gün)",
                "Son 7 günde en az 3 farklı günde düzenli çalışma yapma ödülü!",
                stats.activeDaysCount >= 3
        );
        addBadgeCard(
                "💎 Düzenli Şampiyon (5+ Gün)",
                "Son 7 günde en az 5 farklı günde çalışma yaparak süper alışkanlık kazanma ödülü!",
                stats.activeDaysCount >= 5
        );
        addBadgeCard(
                "🌈 Çok Yönlü Bilgin",
                "Haftada en az 4 farklı dersten çalışma yaparak tüm derslerde denge kurma ödülü!",
                stats.distinctSubjectsCount >= 4
        );
        addBadgeCard(
                "👑 Haftanın Büyük Şampiyonu",
                "Haftalık toplam 3 saat (180 dk) ve üzeri çalışma yaparak büyük şampiyonluk kupasını kazanma!",
                stats.getTotalSeconds() >= 180 * 60
        );
    }

    private void addBadgeCard(String title, String desc, boolean unlocked) {
        ThemeHelper.Palette p = ThemeHelper.getPalette(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_white_card);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        int margin = (int) (12 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 0, margin);
        card.setLayoutParams(lp);
        card.setPadding(pad, pad, pad, pad);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title + (unlocked ? "  ✅ KAZANILDI!" : "  🔒 (Hedef)"));
        tvTitle.setTextSize(17f);
        tvTitle.setTextColor(unlocked ? p.primaryDark : 0xFF4B5563);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView tvDesc = new TextView(this);
        tvDesc.setText(desc);
        tvDesc.setTextSize(14f);
        tvDesc.setTextColor(0xFF1F2937);
        tvDesc.setPadding(0, pad / 3, 0, 0);

        card.addView(tvTitle);
        card.addView(tvDesc);
        layoutBadgesContainer.addView(card);
    }
}
