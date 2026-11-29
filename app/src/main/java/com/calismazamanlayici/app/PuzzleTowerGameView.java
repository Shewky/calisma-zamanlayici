package com.calismazamanlayici.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * 🏰 BULMACA KULESİ (Puzzle Tower) - 20 Benzersiz, Mantık Tabanlı Kat:
 * - 4 Bölge (Atölye, Mutfak, Sera, Gözlemevi), 20 farklı bulmaca mekaniği (tekrar yok).
 * - Bilge Baykuş Puhu (60 sn otomatik ipucu), 3 gizli altın vida, Karakter Dolabı ve Kule Müzesi.
 */
public class PuzzleTowerGameView extends View {

    public interface PuzzleTowerListener {
        void onTowerActionSound(boolean success);
        void onCountdownTick(boolean isGo);
        void onExitRequested();
    }

    private static final String PREFS_TOWER = "BulmacaKulesiSavePrefs";
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final PuzzleTowerListener listener;

    private final float dp;
    private final float sp;

    private boolean running = false;
    private boolean frameScheduled = false;

    private boolean inCountdown = false;
    private long countdownStartMs = 0L;
    private int lastAnnouncedCountdown = -1;

    private int currentFloor = 1;
    private int unlockedMaxFloor = 1;
    private int totalGoldenScrews = 6;
    private int totalCrystalsCollected = 0;
    private int equippedHat = 0;
    private int equippedCape = 0;
    private int equippedBag = 0;
    private int ownedMask = 1;

    // 0: Bulmaca, 1: Dolap, 2: Müze
    private int subScreenMode = 0;

    private final float[] hiddenScrewX = new float[3];
    private final float[] hiddenScrewY = new float[3];
    private final boolean[] hiddenScrewFound = new boolean[3];

    private long floorStartRealtimeMs = 0L;
    private boolean autoHintTriggered = false;
    private String owlSpeechText = "🦉 Puhu: Merhaba Kaşif! Büyük Kristal parçasını almak için bulmacayı çözelim!";

    private int funnySmokeFrames = 0;
    private String funnySmokeMessage = "";
    private int floorClearFrames = 0;
    private float animTick = 0f;

    private int activePuzzleType = 0;

    // 0: Dişli Çark
    private final float[] gearX = new float[3];
    private final float[] gearY = new float[3];
    private final float[] slotX = new float[3];
    private final float[] slotY = new float[3];
    private final boolean[] gearPlaced = new boolean[3];
    private int draggingIdx = -1;

    // 1: Renkli Kablo
    private final boolean[] wireConnected = new boolean[3];
    private int activeWireDrag = -1;
    private float wireDragCurX = 0f, wireDragCurY = 0f;

    // 2: Denge Terazisi
    private int scaleTargetWeight = 7;
    private final int[] scaleBlockValues = new int[]{2, 3, 4, 5};
    private final boolean[] scaleBlockOnPan = new boolean[4];

    // 3: Tarif Sırası
    private int recipeStep = 0;

    // 4: Boru Döndürme
    private final int[] pipeAngles = new int[]{1, 2, 3, 1};

    // 5: Gizli Şekerleme Dolapları
    private final boolean[] candyFound = new boolean[4];

    // 6: Güneş Aynaları
    private final int[] mirrorStates = new int[]{1, 2, 1};

    // 7: Bağlantılı Su Vanaları (Etkileşimli Mantık)
    private final int[] valveLevels = new int[]{0, 1, 0};

    // 8: Hayvan Ayak İzi Şifresi
    private int trackStep = 0;
    private final int[] trackPattern = new int[]{1, 0, 2, 1};

    // 9: Takımyıldızı
    private int starConnectCount = 1;
    private final float[] constStarX = new float[5];
    private final float[] constStarY = new float[5];

    // 10: Gezegen Yörüngesi
    private final int[] planetSlots = new int[]{2, 1, 3};

    // 11: Gölge Diskleri
    private final int[] shadowPieces = new int[]{1, 3, 2};

    // 12..19: Mantıksal Kat Bulmacaları
    private int clockStartHour = 4;
    private int clockDeltaHours = 5;
    private int clockHour = 4;
    private int clockTargetHour = 9;
    private int vaultPatternIdx = 0;
    private int cakeBuiltLayers = 0;
    private final int[] ovenDials = new int[]{0, 0, 0};
    private final int[] ovenStepValues = new int[]{40, 60, 80, 100};
    private int ovenTargetSum = 220;
    private final int[] butterflyMatches = new int[]{2, 0, 1};
    private int selectedButterflySwap = -1;
    private final boolean[] honeycombLit = new boolean[]{false, true, false, true, false};
    private final int[] lensRings = new int[]{1, 2, 1};
    private int finalCrystalPieces = 0;
    private final int[] finalCrystalOrder = new int[]{2, 0, 3, 1};

    private int museumDanceTimer = 0;
    private int activeMuseumItem = -1;

    private final RectF btnExitRect = new RectF();
    private final RectF btnPrevFloorRect = new RectF();
    private final RectF btnNextFloorRect = new RectF();
    private final RectF btnWardrobeTabRect = new RectF();
    private final RectF btnMuseumTabRect = new RectF();
    private final RectF btnPuzzleTabRect = new RectF();
    private final RectF btnOwlHintRect = new RectF();
    private final RectF playAreaRect = new RectF();

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (running) {
                invalidate();
                postDelayed(this, 24L);
            } else {
                frameScheduled = false;
            }
        }
    };

    public PuzzleTowerGameView(Context context, PuzzleTowerListener listener) {
        super(context);
        this.listener = listener;
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        this.dp = dm.density;
        this.sp = dm.scaledDensity;
        loadProgressFromPrefs();
        setupFloorPuzzle(currentFloor, true);
    }

    private void scheduleTick() {
        if (!frameScheduled && running) {
            frameScheduled = true;
            removeCallbacks(tickRunnable);
            postDelayed(tickRunnable, 24L);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (running) {
            scheduleTick();
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopGame();
        super.onDetachedFromWindow();
    }

    public void startGame() {
        running = true;
        frameScheduled = false;
        removeCallbacks(tickRunnable);
        inCountdown = true;
        countdownStartMs = SystemClock.elapsedRealtime();
        lastAnnouncedCountdown = -1;
        scheduleTick();
        invalidate();
    }

    public void stopGame() {
        running = false;
        removeCallbacks(tickRunnable);
        frameScheduled = false;
    }

    private void loadProgressFromPrefs() {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_TOWER, Context.MODE_PRIVATE);
        unlockedMaxFloor = prefs.getInt("unlockedMaxFloor", 1);
        currentFloor = prefs.getInt("currentFloor", 1);
        totalGoldenScrews = prefs.getInt("totalGoldenScrews", 6);
        totalCrystalsCollected = prefs.getInt("totalCrystalsCollected", 0);
        equippedHat = prefs.getInt("equippedHat", 0);
        equippedCape = prefs.getInt("equippedCape", 0);
        equippedBag = prefs.getInt("equippedBag", 0);
        ownedMask = prefs.getInt("ownedMask", 1);
    }

    private void saveProgressToPrefs() {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_TOWER, Context.MODE_PRIVATE);
        prefs.edit()
                .putInt("unlockedMaxFloor", unlockedMaxFloor)
                .putInt("currentFloor", currentFloor)
                .putInt("totalGoldenScrews", totalGoldenScrews)
                .putInt("totalCrystalsCollected", totalCrystalsCollected)
                .putInt("equippedHat", equippedHat)
                .putInt("equippedCape", equippedCape)
                .putInt("equippedBag", equippedBag)
                .putInt("ownedMask", ownedMask)
                .apply();
        BackupManager.saveStudentBackupAsync(getContext());
    }

    private int getZoneIndexForFloor(int floor) {
        if (floor <= 5) return 0;
        if (floor <= 10) return 1;
        if (floor <= 15) return 2;
        return 3;
    }

    private String getZoneTitle(int zone) {
        if (zone == 0) return "⚙️ 1. Bölge: Oyuncak ve Saat Atölyesi";
        if (zone == 1) return "🍭 2. Bölge: Dev Mutfak ve Şekerleme Katı";
        if (zone == 2) return "🌿 3. Bölge: Sera ve Doğa Katı";
        return "🔭 4. Bölge: Gözlemevi ve Yıldız Katı";
    }

    private void setupFloorPuzzle(int floor, boolean withCountdown) {
        if (floor < 1) floor = 1;
        if (floor > 20) floor = 20;
        this.currentFloor = floor;
        this.floorStartRealtimeMs = SystemClock.elapsedRealtime();
        this.autoHintTriggered = false;
        this.funnySmokeFrames = 0;
        this.floorClearFrames = 0;
        this.draggingIdx = -1;
        this.activeWireDrag = -1;

        int[] floorToUniquePuzzle = new int[]{
                0, 1, 2, 12, 13,
                3, 4, 5, 14, 15,
                6, 7, 8, 16, 17,
                9, 10, 11, 18, 19
        };
        this.activePuzzleType = floorToUniquePuzzle[(floor - 1) % 20];

        for (int i = 0; i < 3; i++) {
            hiddenScrewFound[i] = false;
            hiddenScrewX[i] = 0.14f + i * 0.34f + (random.nextFloat() * 0.08f);
            hiddenScrewY[i] = (i == 1) ? 0.18f : 0.86f;
        }

        if (activePuzzleType == 0) {
            for (int i = 0; i < 3; i++) {
                gearPlaced[i] = false;
                gearX[i] = 0.22f + i * 0.28f;
                gearY[i] = 0.72f;
                slotX[i] = 0.22f + i * 0.28f;
                slotY[i] = 0.38f;
            }
            owlSpeechText = "🦉 Puhu: Alt sıradaki 3 altın dişli çarkı yukarıdaki yuvalarına sürükle!";
        } else if (activePuzzleType == 1) {
            for (int i = 0; i < 3; i++) wireConnected[i] = false;
            owlSpeechText = "🦉 Puhu: Soldaki renkli kabloları sağdaki aynı renkli soketlere sürükleyip bağla!";
        } else if (activePuzzleType == 2) {
            int[] targets = new int[]{7, 8, 9, 10};
            scaleTargetWeight = targets[random.nextInt(targets.length)];
            for (int i = 0; i < 4; i++) scaleBlockOnPan[i] = false;
            owlSpeechText = "🦉 Puhu: Terazinin dengelenmesi için toplamı " + scaleTargetWeight + " kg olan ağırlıklara dokun!";
        } else if (activePuzzleType == 3) {
            recipeStep = 0;
            owlSpeechText = "🦉 Puhu: Dev Şekerleme Kazanı için malzemeleri tarif sırasıyla (1➔2➔3➔4) ekle!";
        } else if (activePuzzleType == 4) {
            pipeAngles[0] = 1; pipeAngles[1] = 2; pipeAngles[2] = 3; pipeAngles[3] = 1;
            owlSpeechText = "🦉 Puhu: Borulara dokunarak döndür ve meyve suyunu bardağa akıt!";
        } else if (activePuzzleType == 5) {
            for (int i = 0; i < 4; i++) candyFound[i] = false;
            owlSpeechText = "🦉 Puhu: Mutfak dolaplarına dokunarak gizli 4 Kristal Şeker Kavanozunu bul!";
        } else if (activePuzzleType == 6) {
            mirrorStates[0] = 1; mirrorStates[1] = 2; mirrorStates[2] = 1;
            owlSpeechText = "🦉 Puhu: 3 aynaya dokunarak doğru açıya çevir ve güneş ışığını Çiçeğe yansıt!";
        } else if (activePuzzleType == 7) {
            valveLevels[0] = 0; valveLevels[1] = 1; valveLevels[2] = 0;
            owlSpeechText = "🦉 Puhu: Her vana 2 kanalı birden açıp kapatır! Mantığınla 3 su kanalını da AÇIK yap!";
        } else if (activePuzzleType == 8) {
            trackStep = 0;
            owlSpeechText = "🦉 Puhu: Hayvan ayak izi şifresini (🦌 ➔ 🐾 ➔ 🐻 ➔ 🦌) sırasıyla takip et!";
        } else if (activePuzzleType == 9) {
            starConnectCount = 1;
            constStarX[0] = 0.20f; constStarY[0] = 0.66f;
            constStarX[1] = 0.35f; constStarY[1] = 0.36f;
            constStarX[2] = 0.55f; constStarY[2] = 0.58f;
            constStarX[3] = 0.72f; constStarY[3] = 0.34f;
            constStarX[4] = 0.84f; constStarY[4] = 0.62f;
            owlSpeechText = "🦉 Puhu: Takımyıldızını 1'den 5'e kadar sırayla dokunarak birleştir!";
        } else if (activePuzzleType == 10) {
            planetSlots[0] = 2; planetSlots[1] = 1; planetSlots[2] = 3;
            owlSpeechText = "🦉 Puhu: 3 gezegene dokunarak hepsini Altın Tutulma Çizgisinde (⭐) hizala!";
        } else if (activePuzzleType == 11) {
            shadowPieces[0] = 1; shadowPieces[1] = 2; shadowPieces[2] = 3;
            owlSpeechText = "🦉 Puhu: Gölge disklerine dokunarak Sihirli Kule Anahtarının gölgesini tamamla!";
        } else if (activePuzzleType == 12) {
            clockStartHour = 3 + random.nextInt(4);
            clockDeltaHours = 4 + random.nextInt(4);
            clockHour = clockStartHour;
            clockTargetHour = ((clockStartHour + clockDeltaHours - 1) % 12) + 1;
            owlSpeechText = "🦉 Puhu: Saat " + clockStartHour + ":00! " + clockDeltaHours + " saat ileri gidersek kaç olur? Saate dokunup ayarla!";
        } else if (activePuzzleType == 13) {
            vaultPatternIdx = random.nextInt(5);
            owlSpeechText = "🦉 Puhu: Şifreli Oyuncak Kasa! Sayı örüntüsündeki kuralı çöz ve doğru sayıyı seç!";
        } else if (activePuzzleType == 14) {
            cakeBuiltLayers = 0;
            owlSpeechText = "🦉 Puhu: Dev Pastayı 1. Büyük Taban ➔ 2. Orta Kat ➔ 3. Çilekli Zirve sırasıyla diz!";
        } else if (activePuzzleType == 15) {
            ovenDials[0] = 0; ovenDials[1] = 0; ovenDials[2] = 0;
            int[] targetSums = new int[]{200, 220, 240, 260};
            ovenTargetSum = targetSums[random.nextInt(targetSums.length)];
            owlSpeechText = "🦉 Puhu: 3 fırın düğmesinin TOPLAM sıcaklığı tam " + ovenTargetSum + "°C olmalı! Zihinden toplayıp ayarla!";
        } else if (activePuzzleType == 16) {
            butterflyMatches[0] = 2; butterflyMatches[1] = 0; butterflyMatches[2] = 1;
            selectedButterflySwap = -1;
            owlSpeechText = "🦉 Puhu: İki kelebeğe sırayla dokunup YERLERİNİ DEĞİŞTİR! Her kelebek kendi çiçeğine geçsin!";
        } else if (activePuzzleType == 17) {
            honeycombLit[0] = false; honeycombLit[1] = true; honeycombLit[2] = false; honeycombLit[3] = true; honeycombLit[4] = false;
            owlSpeechText = "🦉 Puhu: Sihirli Petek! Bir peteğe dokununca KENDİSİ VE YANINDAKİLER tersine döner. Hepsini 🍯 yap!";
        } else if (activePuzzleType == 18) {
            lensRings[0] = 1; lensRings[1] = 2; lensRings[2] = 1;
            owlSpeechText = "🦉 Puhu: Çift Etkili Teleskop! Her halka yanındaki halkayı da döndürür. Üçünü birden 🔭 NET yap!";
        } else {
            finalCrystalPieces = 0;
            owlSpeechText = "🦉 Puhu: FİNAL ŞİFRESİ! Kuleyi 1. Bölgeden 4. Bölgeye doğru aç: ⚙️ ➔ 🍭 ➔ 🌿 ➔ 🔭!";
        }

        if (withCountdown) {
            inCountdown = true;
            countdownStartMs = SystemClock.elapsedRealtime();
            lastAnnouncedCountdown = -1;
        }
        saveProgressToPrefs();
        invalidate();
    }

    private void triggerFunnyMistakeSmoke(String msg) {
        funnySmokeFrames = 45;
        funnySmokeMessage = msg;
        owlSpeechText = "🦉 Puhu: Haha! Makine gıdıklanıp duman çıkardı 💨 Hiç sorun değil, tekrar dene!";
        if (listener != null) listener.onTowerActionSound(false);
        invalidate();
    }

    private void onPuzzleSolved() {
        if (floorClearFrames > 0) return;
        floorClearFrames = 70;
        totalCrystalsCollected++;
        totalGoldenScrews += 3;
        if (currentFloor >= unlockedMaxFloor && currentFloor < 20) {
            unlockedMaxFloor = currentFloor + 1;
        }
        owlSpeechText = "🦉 Puhu: HARİKASIN! Kat " + currentFloor + " Büyük Kristal parçası kurtarıldı! (+3 🔩)";
        if (listener != null) listener.onTowerActionSound(true);
        saveProgressToPrefs();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        animTick += 0.14f;
        if (museumDanceTimer > 0) museumDanceTimer--;
        if (funnySmokeFrames > 0) funnySmokeFrames--;

        int zone = getZoneIndexForFloor(currentFloor);
        int[] zoneBg = new int[]{0xFFFEF3C7, 0xFFFCE7F3, 0xFFDCFCE7, 0xFFE0E7FF};
        canvas.drawColor(zoneBg[zone]);

        // 60 sn takılınca otomatik Baykuş Puhu ipucu
        long nowMs = SystemClock.elapsedRealtime();
        if (!inCountdown && subScreenMode == 0 && floorClearFrames == 0 && !autoHintTriggered
                && (nowMs - floorStartRealtimeMs > 60000L)) {
            autoHintTriggered = true;
            owlSpeechText = "🦉 Puhu İpucu: Acele etme! Yukarıdaki kuralı adım adım uygularsan kristal hemen açılacak!";
        }

        // Üst HUD
        float hudH = 82f * dp;
        paint.setColor(0xFF1E1B4B);
        canvas.drawRect(0, 0, w, hudH, paint);

        btnExitRect.set(8f * dp, 14f * dp, 76f * dp, 66f * dp);
        paint.setColor(0xFFDC2626);
        canvas.drawRoundRect(btnExitRect, 10f * dp, 10f * dp, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(12.5f * sp);
        paint.setFakeBoldText(true);
        canvas.drawText("⬅️ Lobi", btnExitRect.centerX(), 45f * dp, paint);

        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(13.5f * sp);
        canvas.drawText("🏰 KAT " + currentFloor + "/20  •  🔩 " + totalGoldenScrews + "  •  💎 " + totalCrystalsCollected, 84f * dp, 34f * dp, paint);
        paint.setColor(0xFFC7D2FE);
        paint.setTextSize(11.5f * sp);
        canvas.drawText(getZoneTitle(zone), 84f * dp, 58f * dp, paint);

        // Sekme barı (Bulmaca | Dolap | Müze | ◀️ ▶️)
        float tabTop = hudH + 6f * dp;
        float tabBot = tabTop + 40f * dp;
        btnPuzzleTabRect.set(8f * dp, tabTop, w * 0.28f, tabBot);
        btnWardrobeTabRect.set(w * 0.29f, tabTop, w * 0.54f, tabBot);
        btnMuseumTabRect.set(w * 0.55f, tabTop, w * 0.78f, tabBot);
        btnPrevFloorRect.set(w * 0.79f, tabTop, w * 0.89f, tabBot);
        btnNextFloorRect.set(w * 0.90f, tabTop, w - 8f * dp, tabBot);

        drawTabBtn(canvas, btnPuzzleTabRect, "🧩 Bulmaca", subScreenMode == 0);
        drawTabBtn(canvas, btnWardrobeTabRect, "🎩 Dolap", subScreenMode == 1);
        drawTabBtn(canvas, btnMuseumTabRect, "🏛️ Müze", subScreenMode == 2);
        drawTabBtn(canvas, btnPrevFloorRect, "◀", false);
        drawTabBtn(canvas, btnNextFloorRect, "▶", false);

        // Baykuş Puhu konuşma balonu
        float owlTop = tabBot + 8f * dp;
        float owlBot = owlTop + 62f * dp;
        btnOwlHintRect.set(10f * dp, owlTop, w - 10f * dp, owlBot);
        paint.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(btnOwlHintRect, 14f * dp, 14f * dp, paint);
        paint.setColor(0xFF1E293B);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(12.2f * sp);
        drawWrappedText(canvas, owlSpeechText, btnOwlHintRect.left + 12f * dp, btnOwlHintRect.top + 22f * dp, btnOwlHintRect.width() - 24f * dp, 17f * dp);

        // Ana oyun alanı
        playAreaRect.set(10f * dp, owlBot + 8f * dp, w - 10f * dp, h - 12f * dp);
        paint.setColor(0xEEFFFFFF);
        canvas.drawRoundRect(playAreaRect, 18f * dp, 18f * dp, paint);

        if (subScreenMode == 1) {
            drawWardrobeScreen(canvas);
        } else if (subScreenMode == 2) {
            drawMuseumScreen(canvas);
        } else {
            drawActivePuzzle(canvas);
            drawHiddenScrews(canvas);
        }

        if (funnySmokeFrames > 0) {
            paint.setColor(0xCC334155);
            canvas.drawRoundRect(new RectF(w * 0.12f, h * 0.45f, w * 0.88f, h * 0.58f), 16f * dp, 16f * dp, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(15f * sp);
            canvas.drawText("💨 " + funnySmokeMessage, w * 0.5f, h * 0.525f, paint);
        }

        if (floorClearFrames > 0) {
            floorClearFrames--;
            paint.setColor(0xDD15803D);
            canvas.drawRoundRect(new RectF(w * 0.10f, h * 0.42f, w * 0.90f, h * 0.60f), 18f * dp, 18f * dp, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(20f * sp);
            canvas.drawText("💎 KAT " + currentFloor + " TAMAMLANDI!", w * 0.5f, h * 0.50f, paint);
            paint.setTextSize(14f * sp);
            canvas.drawText("Sıradaki kata çıkılıyor... (+3 🔩)", w * 0.5f, h * 0.555f, paint);
            if (floorClearFrames == 0) {
                int nextF = (currentFloor < 20) ? (currentFloor + 1) : 1;
                setupFloorPuzzle(nextF, true);
            }
        }

        if (inCountdown) {
            long el = nowMs - countdownStartMs;
            int step = 0;
            if (el < 750L) step = 3;
            else if (el < 1500L) step = 2;
            else if (el < 2250L) step = 1;
            else if (el < 2800L) step = 0;
            else {
                inCountdown = false;
                floorStartRealtimeMs = nowMs;
            }
            if (inCountdown && step != lastAnnouncedCountdown) {
                lastAnnouncedCountdown = step;
                if (listener != null) listener.onCountdownTick(step == 0);
            }
            if (inCountdown) {
                paint.setColor(0xAA0F172A);
                canvas.drawRect(0, 0, w, h, paint);
                paint.setColor(0xFF1E293B);
                canvas.drawRoundRect(new RectF(w * 0.15f, h * 0.36f, w * 0.85f, h * 0.62f), 20f * dp, 20f * dp, paint);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setColor(0xFF38BDF8);
                paint.setTextSize(17f * sp);
                canvas.drawText("🏰 KAT " + currentFloor + " HAZIR OL!", w * 0.5f, h * 0.43f, paint);
                paint.setColor(step > 0 ? 0xFFFFD600 : 0xFF00E676);
                paint.setTextSize(step > 0 ? 54f * sp : 36f * sp);
                canvas.drawText(step > 0 ? String.valueOf(step) : "BAŞLA! 🚀", w * 0.5f, h * 0.55f, paint);
            }
        }
    }

    private void drawTabBtn(Canvas canvas, RectF rect, String label, boolean active) {
        paint.setColor(active ? 0xFF4F46E5 : 0xFF334155);
        canvas.drawRoundRect(rect, 10f * dp, 10f * dp, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(12f * sp);
        canvas.drawText(label, rect.centerX(), rect.centerY() + 4.5f * dp, paint);
    }

    private void drawWrappedText(Canvas canvas, String text, float x, float y, float maxW, float lineH) {
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        float curY = y;
        for (String w : words) {
            String test = line.length() == 0 ? w : (line + " " + w);
            if (paint.measureText(test) > maxW && line.length() > 0) {
                canvas.drawText(line.toString(), x, curY, paint);
                line = new StringBuilder(w);
                curY += lineH;
            } else {
                line = new StringBuilder(test);
            }
        }
        if (line.length() > 0) canvas.drawText(line.toString(), x, curY, paint);
    }

    private void drawHiddenScrews(Canvas canvas) {
        float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(18f * sp);
        for (int i = 0; i < 3; i++) {
            if (!hiddenScrewFound[i]) {
                float sx = left + hiddenScrewX[i] * pw;
                float sy = top + hiddenScrewY[i] * ph;
                canvas.drawText("🔩", sx, sy, paint);
            }
        }
    }

    private void drawActivePuzzle(Canvas canvas) {
        float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);

        if (activePuzzleType == 0) {
            paint.setColor(0xFF1E293B);
            paint.setTextSize(14f * sp);
            canvas.drawText("⚙️ 3 Dişli Çarkı Yukarıdaki Yuvalarına Sürükle!", playAreaRect.centerX(), top + 0.22f * ph, paint);
            for (int i = 0; i < 3; i++) {
                float sx = left + slotX[i] * pw, sy = top + slotY[i] * ph;
                paint.setColor(gearPlaced[i] ? 0xFF16A34A : 0xFFCBD5E1);
                canvas.drawCircle(sx, sy, 32f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(22f * sp);
                canvas.drawText(gearPlaced[i] ? "⚙️" : "⭕", sx, sy + 8f * dp, paint);
                if (!gearPlaced[i]) {
                    float gx = left + gearX[i] * pw, gy = top + gearY[i] * ph;
                    paint.setColor(0xFFF59E0B);
                    canvas.drawCircle(gx, gy, 30f * dp, paint);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawText("⚙️", gx, gy + 8f * dp, paint);
                }
            }
        } else if (activePuzzleType == 1) {
            int[] cols = new int[]{0xFFEF4444, 0xFF3B82F6, 0xFF22C55E};
            paint.setColor(0xFF1E293B);
            paint.setTextSize(14f * sp);
            canvas.drawText("🔌 Soldaki Kabloyu Sağdaki Aynı Renk Sokete Sürükle!", playAreaRect.centerX(), top + 0.18f * ph, paint);
            for (int i = 0; i < 3; i++) {
                float ly = top + (0.35f + i * 0.20f) * ph;
                float ry = top + (0.35f + ((i + 1) % 3) * 0.20f) * ph;
                float lx = left + 0.20f * pw, rx = left + 0.80f * pw;
                paint.setColor(cols[i]);
                canvas.drawCircle(lx, ly, 24f * dp, paint);
                canvas.drawCircle(rx, ry, 24f * dp, paint);
                if (wireConnected[i]) {
                    paint.setStrokeWidth(7f * dp);
                    canvas.drawLine(lx, ly, rx, ry, paint);
                } else if (activeWireDrag == i) {
                    paint.setStrokeWidth(7f * dp);
                    canvas.drawLine(lx, ly, wireDragCurX, wireDragCurY, paint);
                }
            }
        } else if (activePuzzleType == 2) {
            int curSum = 0;
            for (int i = 0; i < 4; i++) if (scaleBlockOnPan[i]) curSum += scaleBlockValues[i];
            paint.setColor(0xFF1E293B);
            paint.setTextSize(15f * sp);
            canvas.drawText("⚖️ Hedef: " + scaleTargetWeight + " kg  •  Kefedeki: " + curSum + " kg", playAreaRect.centerX(), top + 0.26f * ph, paint);
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.60f * ph;
                paint.setColor(scaleBlockOnPan[i] ? 0xFF16A34A : 0xFF475569);
                canvas.drawRoundRect(new RectF(bx - 32f * dp, by - 32f * dp, bx + 32f * dp, by + 32f * dp), 12f * dp, 12f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(16f * sp);
                canvas.drawText(scaleBlockValues[i] + " kg", bx, by + 6f * dp, paint);
            }
        } else if (activePuzzleType == 3) {
            String[] ing = new String[]{"1.🍓", "2.🥛", "3.🍯", "4.🍫"};
            paint.setColor(0xFF831843);
            paint.setTextSize(14f * sp);
            canvas.drawText("🍬 Malzemeleri Sırayla Ekle (" + recipeStep + "/4): 🍓 ➔ 🥛 ➔ 🍯 ➔ 🍫", playAreaRect.centerX(), top + 0.26f * ph, paint);
            int[] orderPos = new int[]{2, 0, 3, 1};
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                int id = orderPos[i];
                paint.setColor(id < recipeStep ? 0xFF16A34A : 0xFFEC4899);
                canvas.drawCircle(bx, by, 32f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(18f * sp);
                canvas.drawText(ing[id], bx, by + 6f * dp, paint);
            }
        } else if (activePuzzleType == 4) {
            paint.setColor(0xFF831843);
            paint.setTextSize(14f * sp);
            canvas.drawText("🧃 4 Boruya Dokunarak Hepsini Yatay (═) Akışa Getir!", playAreaRect.centerX(), top + 0.26f * ph, paint);
            String[] syms = new String[]{"═", "║", "╔", "╝"};
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                paint.setColor(pipeAngles[i] % 4 == 0 ? 0xFF16A34A : 0xFF0284C7);
                canvas.drawRoundRect(new RectF(bx - 30f * dp, by - 30f * dp, bx + 30f * dp, by + 30f * dp), 10f * dp, 10f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(24f * sp);
                canvas.drawText(syms[pipeAngles[i] % 4], bx, by + 8f * dp, paint);
            }
        } else if (activePuzzleType == 5) {
            paint.setColor(0xFF831843);
            paint.setTextSize(14f * sp);
            canvas.drawText("🍭 Mutfak Dolaplarını Aç ve 4 Şeker Kavanozunu Bul!", playAreaRect.centerX(), top + 0.24f * ph, paint);
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                paint.setColor(candyFound[i] ? 0xFF16A34A : 0xFFB45309);
                canvas.drawRoundRect(new RectF(bx - 32f * dp, by - 36f * dp, bx + 32f * dp, by + 36f * dp), 10f * dp, 10f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(22f * sp);
                canvas.drawText(candyFound[i] ? "🍬" : "🚪", bx, by + 8f * dp, paint);
            }
        } else if (activePuzzleType == 6) {
            paint.setColor(0xFF065F46);
            paint.setTextSize(14f * sp);
            canvas.drawText("☀️ 3 Aynayı 45° (✨) Konumuna Çevirip Işığı Çiçeğe Yansıt!", playAreaRect.centerX(), top + 0.26f * ph, paint);
            String[] mLbl = new String[]{"✨ 45°", "📐 90°", "📐 135°"};
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                paint.setColor(mirrorStates[i] % 3 == 0 ? 0xFF16A34A : 0xFF0284C7);
                canvas.drawCircle(bx, by, 38f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(14f * sp);
                canvas.drawText(mLbl[mirrorStates[i] % 3], bx, by + 5f * dp, paint);
            }
        } else if (activePuzzleType == 7) {
            paint.setColor(0xFF065F46);
            paint.setTextSize(13.5f * sp);
            canvas.drawText("💧 Her Vana Yanındaki Kanalı da Açar/Kapatır! 3 Kanalı da AÇIK Yap!", playAreaRect.centerX(), top + 0.26f * ph, paint);
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                boolean open = (valveLevels[i] % 2 == 1);
                paint.setColor(open ? 0xFF0284C7 : 0xFF64748B);
                canvas.drawCircle(bx, by, 38f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(13.5f * sp);
                canvas.drawText(open ? "💧 AÇIK" : "🔒 KAPALI", bx, by + 5f * dp, paint);
            }
        } else if (activePuzzleType == 8) {
            String[] ani = new String[]{"🐾", "🦌", "🐻"};
            paint.setColor(0xFF065F46);
            paint.setTextSize(14f * sp);
            canvas.drawText("🐾 Şifre (" + trackStep + "/4): 🦌 ➔ 🐾 ➔ 🐻 ➔ 🦌", playAreaRect.centerX(), top + 0.26f * ph, paint);
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.60f * ph;
                paint.setColor(0xFF0F766E);
                canvas.drawCircle(bx, by, 36f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(26f * sp);
                canvas.drawText(ani[i], bx, by + 9f * dp, paint);
            }
        } else if (activePuzzleType == 9) {
            paint.setColor(0xFF1E3A8A);
            paint.setTextSize(14f * sp);
            canvas.drawText("✨ Yıldızları 1'den 5'e Sırayla Birleştir! (" + starConnectCount + "/5)", playAreaRect.centerX(), top + 0.18f * ph, paint);
            paint.setColor(0xFFFACC15);
            paint.setStrokeWidth(4f * dp);
            for (int i = 0; i < starConnectCount - 1; i++) {
                canvas.drawLine(left + constStarX[i] * pw, top + constStarY[i] * ph,
                        left + constStarX[i + 1] * pw, top + constStarY[i + 1] * ph, paint);
            }
            for (int i = 0; i < 5; i++) {
                float sx = left + constStarX[i] * pw, sy = top + constStarY[i] * ph;
                paint.setColor(i < starConnectCount ? 0xFFF59E0B : 0xFF334155);
                canvas.drawCircle(sx, sy, 22f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(15f * sp);
                canvas.drawText(String.valueOf(i + 1), sx, sy + 5f * dp, paint);
            }
        } else if (activePuzzleType == 10) {
            paint.setColor(0xFF1E3A8A);
            paint.setTextSize(14f * sp);
            canvas.drawText("🪐 3 Gezegeni Altın Tutulma Çizgisinde (⭐) Hizala!", playAreaRect.centerX(), top + 0.24f * ph, paint);
            String[] pNames = new String[]{"⭐ HİZADA", "⬆️ Yukarı", "⬇️ Aşağı", "↪️ Kayık"};
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                paint.setColor(planetSlots[i] % 4 == 0 ? 0xFF16A34A : 0xFF4F46E5);
                canvas.drawCircle(bx, by, 38f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(12.5f * sp);
                canvas.drawText(pNames[planetSlots[i] % 4], bx, by + 5f * dp, paint);
            }
        } else if (activePuzzleType == 11) {
            paint.setColor(0xFF1E3A8A);
            paint.setTextSize(14f * sp);
            canvas.drawText("🌗 3 Gölge Diskini Döndürüp Anahtarı (🔑) Tamamla!", playAreaRect.centerX(), top + 0.26f * ph, paint);
            String[] sh = new String[]{"🔑 TAM", "🌓 90°", "🌗 180°", "🌘 270°"};
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                paint.setColor(shadowPieces[i] % 4 == 0 ? 0xFF16A34A : 0xFF334155);
                canvas.drawCircle(bx, by, 38f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(13f * sp);
                canvas.drawText(sh[shadowPieces[i] % 4], bx, by + 5f * dp, paint);
            }
        } else if (activePuzzleType == 12) {
            paint.setColor(0xFF1E293B);
            paint.setTextSize(14f * sp);
            canvas.drawText("🕰️ Saat " + clockStartHour + ":00 + " + clockDeltaHours + " Saat = Kaç Olur? Dokunarak Ayarla!", playAreaRect.centerX(), top + 0.26f * ph, paint);
            float cx = playAreaRect.centerX(), cy = top + 0.58f * ph;
            paint.setColor(0xFFFDE68A);
            canvas.drawCircle(cx, cy, 56f * dp, paint);
            paint.setColor(0xFF0F172A);
            paint.setTextSize(22f * sp);
            canvas.drawText("🕒 " + clockHour + ":00", cx, cy + 8f * dp, paint);
        } else if (activePuzzleType == 13) {
            String[] seqTexts = new String[]{
                    "2  ➔  4  ➔  8  ➔  16  ➔  [ ? ]",
                    "3  ➔  6  ➔  12  ➔  24  ➔  [ ? ]",
                    "5  ➔  9  ➔  13  ➔  17  ➔  [ ? ]",
                    "1  ➔  4  ➔  9  ➔  16  ➔  [ ? ]",
                    "2  ➔  5  ➔  9  ➔  14  ➔  [ ? ]"
            };
            int[][] opts = new int[][]{
                    {24, 32, 20, 36},
                    {36, 42, 48, 30},
                    {21, 19, 23, 25},
                    {20, 25, 24, 30},
                    {18, 20, 21, 19}
            };
            paint.setColor(0xFF1E293B);
            paint.setTextSize(14f * sp);
            canvas.drawText("🔐 Şifreli Kasa Örüntüsünü Çöz:", playAreaRect.centerX(), top + 0.24f * ph, paint);
            paint.setColor(0xFF0F172A);
            canvas.drawRoundRect(new RectF(left + 0.08f * pw, top + 0.30f * ph, left + 0.92f * pw, top + 0.46f * ph), 12f * dp, 12f * dp, paint);
            paint.setColor(0xFFFACC15);
            paint.setTextSize(17f * sp);
            canvas.drawText(seqTexts[vaultPatternIdx % seqTexts.length], playAreaRect.centerX(), top + 0.40f * ph, paint);
            int[] curOpts = opts[vaultPatternIdx % opts.length];
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.66f * ph;
                paint.setColor(0xFF2563EB);
                canvas.drawRoundRect(new RectF(bx - 32f * dp, by - 30f * dp, bx + 32f * dp, by + 30f * dp), 12f * dp, 12f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(19f * sp);
                canvas.drawText(String.valueOf(curOpts[i]), bx, by + 7f * dp, paint);
            }
        } else if (activePuzzleType == 14) {
            paint.setColor(0xFF831843);
            paint.setTextSize(14f * sp);
            canvas.drawText("🎂 Pastayı Diz: 1.Büyük Taban ➔ 2.Orta Kat ➔ 3.Çilekli Zirve (" + cakeBuiltLayers + "/3)", playAreaRect.centerX(), top + 0.28f * ph, paint);
            String[] cLayers = new String[]{"1. Taban", "2. Orta", "3. Zirve"};
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.62f * ph;
                paint.setColor(i < cakeBuiltLayers ? 0xFF16A34A : 0xFFEC4899);
                canvas.drawRoundRect(new RectF(bx - 40f * dp, by - 34f * dp, bx + 40f * dp, by + 34f * dp), 12f * dp, 12f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(13f * sp);
                canvas.drawText(cLayers[i], bx, by + 5f * dp, paint);
            }
        } else if (activePuzzleType == 15) {
            int curSum = ovenStepValues[ovenDials[0] % 4] + ovenStepValues[ovenDials[1] % 4] + ovenStepValues[ovenDials[2] % 4];
            paint.setColor(0xFF831843);
            paint.setTextSize(14.5f * sp);
            canvas.drawText("🧮 Fırın Toplamı: " + curSum + "°C  /  Hedef: " + ovenTargetSum + "°C", playAreaRect.centerX(), top + 0.28f * ph, paint);
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                paint.setColor(curSum == ovenTargetSum ? 0xFF16A34A : 0xFFEA580C);
                canvas.drawCircle(bx, by, 38f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(15f * sp);
                canvas.drawText(ovenStepValues[ovenDials[i] % 4] + "°", bx, by + 6f * dp, paint);
            }
        } else if (activePuzzleType == 16) {
            paint.setColor(0xFF065F46);
            paint.setTextSize(13.5f * sp);
            canvas.drawText("🦋 İki Kelebeğe Dokunup Yer Değiştir! Her Biri Kendi Çiçeğine Geçsin!", playAreaRect.centerX(), top + 0.24f * ph, paint);
            String[] flowers = new String[]{"🌸 Pembe", "🌻 Sarı", "🌺 Mor"};
            int[] fColors = new int[]{0xFFEC4899, 0xFFEAB308, 0xFF9333EA};
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.48f * ph;
                int bfColIdx = butterflyMatches[i] % 3;
                if (selectedButterflySwap == i) {
                    paint.setColor(0xFFFACC15);
                    canvas.drawCircle(bx, by, 40f * dp, paint);
                }
                paint.setColor(fColors[bfColIdx]);
                canvas.drawCircle(bx, by, 34f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(13f * sp);
                canvas.drawText("🦋 " + (bfColIdx == 0 ? "Pembe" : (bfColIdx == 1 ? "Sarı" : "Mor")), bx, by + 5f * dp, paint);
                float fy = top + 0.78f * ph;
                paint.setColor(bfColIdx == i ? 0xFF16A34A : 0xFF334155);
                canvas.drawRoundRect(new RectF(bx - 38f * dp, fy - 20f * dp, bx + 38f * dp, fy + 20f * dp), 10f * dp, 10f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                canvas.drawText(flowers[i], bx, fy + 5f * dp, paint);
            }
        } else if (activePuzzleType == 17) {
            paint.setColor(0xFF065F46);
            paint.setTextSize(13.5f * sp);
            canvas.drawText("🐝 Dokunduğun Petek + Yanındakiler Tersine Döner! 5 Peteği 🍯 Yap!", playAreaRect.centerX(), top + 0.28f * ph, paint);
            for (int i = 0; i < 5; i++) {
                float bx = left + (0.16f + i * 0.17f) * pw;
                float by = top + (i % 2 == 0 ? 0.52f : 0.66f) * ph;
                paint.setColor(honeycombLit[i] ? 0xFFF59E0B : 0xFF64748B);
                canvas.drawCircle(bx, by, 28f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(16f * sp);
                canvas.drawText(honeycombLit[i] ? "🍯" : "⬡", bx, by + 6f * dp, paint);
            }
        } else if (activePuzzleType == 18) {
            paint.setColor(0xFF1E3A8A);
            paint.setTextSize(13.5f * sp);
            canvas.drawText("🔭 Her Mercek Yanındakini de Döndürür! Üçünü Birden 🔭 NET Yap!", playAreaRect.centerX(), top + 0.28f * ph, paint);
            String[] focusLbl = new String[]{"🔭 NET", "🌫️ +1", "🌀 +2", "🌑 +3"};
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                paint.setColor(lensRings[i] % 4 == 0 ? 0xFF16A34A : 0xFF1D4ED8);
                canvas.drawCircle(bx, by, 38f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(13.5f * sp);
                canvas.drawText(focusLbl[lensRings[i] % 4], bx, by + 5f * dp, paint);
            }
        } else {
            paint.setColor(0xFF1E3A8A);
            paint.setTextSize(13.5f * sp);
            canvas.drawText("💎 FİNAL: 1.Atölye(⚙️) ➔ 2.Mutfak(🍭) ➔ 3.Sera(🌿) ➔ 4.Gözlemevi(🔭)", playAreaRect.centerX(), top + 0.26f * ph, paint);
            String[] zIcons = new String[]{"⚙️", "🍭", "🌿", "🔭"};
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                int zId = finalCrystalOrder[i];
                boolean lit = (zId < finalCrystalPieces);
                paint.setColor(lit ? 0xFF16A34A : 0xFF6366F1);
                canvas.drawCircle(bx, by, 34f * dp, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(22f * sp);
                canvas.drawText(lit ? "💎" : zIcons[zId], bx, by + 8f * dp, paint);
            }
        }
    }

    private void drawWardrobeScreen(Canvas canvas) {
        float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xFF1E293B);
        paint.setTextSize(16f * sp);
        canvas.drawText("🎩 Kaşif Robot Dolabı (🔩 " + totalGoldenScrews + " Altın Vida)", playAreaRect.centerX(), top + 34f * dp, paint);

        String hat = equippedHat == 1 ? "🎩" : (equippedHat == 2 ? "🧢" : (equippedHat == 3 ? "👑" : ""));
        String cape = equippedCape == 1 ? "🧣" : (equippedCape == 2 ? "🌟" : "");
        String bag = equippedBag == 1 ? "🎒" : (equippedBag == 2 ? "🔋" : "");
        paint.setTextSize(42f * sp);
        canvas.drawText(hat + " 🤖 " + cape + bag, playAreaRect.centerX(), top + 0.34f * ph, paint);

        String[] items = new String[]{"🎩 Sihirbaz (4🔩)", "👑 Kral Tacı (6🔩)", "🧣 Pelerin (5🔩)", "🎒 Roket Çanta (5🔩)"};
        for (int i = 0; i < 4; i++) {
            float bx = left + (i % 2 == 0 ? 0.27f : 0.73f) * pw;
            float by = top + (i < 2 ? 0.58f : 0.78f) * ph;
            boolean owned = ((ownedMask & (1 << (i + 1))) != 0);
            paint.setColor(owned ? 0xFF16A34A : 0xFF4F46E5);
            canvas.drawRoundRect(new RectF(bx - 0.21f * pw, by - 26f * dp, bx + 0.21f * pw, by + 26f * dp), 12f * dp, 12f * dp, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(13f * sp);
            canvas.drawText(owned ? ("✅ " + items[i].split(" ")[0] + " Tak") : items[i], bx, by + 5f * dp, paint);
        }
    }

    private void drawMuseumScreen(Canvas canvas) {
        float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xFF1E293B);
        paint.setTextSize(16f * sp);
        canvas.drawText("🏛️ Kule Müzesi (Dokun ve Dans Ettir!)", playAreaRect.centerX(), top + 34f * dp, paint);

        String[] relics = new String[]{"🕰️ Guguklu Saat", "🫖 Dans Eden Çaydanlık", "🪴 Şarkı Söyleyen Çiçek", "🔭 Altın Teleskop"};
        int[] reqFloors = new int[]{1, 6, 11, 16};
        for (int i = 0; i < 4; i++) {
            float bx = left + (i % 2 == 0 ? 0.27f : 0.73f) * pw;
            float by = top + (i < 2 ? 0.42f : 0.72f) * ph;
            boolean unlocked = unlockedMaxFloor >= reqFloors[i];
            float bounce = (activeMuseumItem == i && museumDanceTimer > 0) ? (float) Math.sin(animTick * 4f) * 10f * dp : 0f;
            paint.setColor(unlocked ? 0xFF0F766E : 0xFF94A3B8);
            canvas.drawRoundRect(new RectF(bx - 0.21f * pw, by - 42f * dp + bounce, bx + 0.21f * pw, by + 42f * dp + bounce), 14f * dp, 14f * dp, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(13f * sp);
            canvas.drawText(unlocked ? relics[i] : ("🔒 Kat " + reqFloors[i]), bx, by + 5f * dp + bounce, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float tx = event.getX();
        float ty = event.getY();
        int action = event.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            if (btnExitRect.contains(tx, ty)) {
                if (listener != null) listener.onExitRequested();
                return true;
            }
            if (inCountdown || floorClearFrames > 0) return true;

            if (btnPuzzleTabRect.contains(tx, ty)) { subScreenMode = 0; invalidate(); return true; }
            if (btnWardrobeTabRect.contains(tx, ty)) { subScreenMode = 1; invalidate(); return true; }
            if (btnMuseumTabRect.contains(tx, ty)) { subScreenMode = 2; invalidate(); return true; }
            if (btnPrevFloorRect.contains(tx, ty) && currentFloor > 1) {
                setupFloorPuzzle(currentFloor - 1, true);
                return true;
            }
            if (btnNextFloorRect.contains(tx, ty) && currentFloor < unlockedMaxFloor) {
                setupFloorPuzzle(currentFloor + 1, true);
                return true;
            }

            if (subScreenMode == 1) {
                handleWardrobeTouch(tx, ty);
                return true;
            }
            if (subScreenMode == 2) {
                handleMuseumTouch(tx, ty);
                return true;
            }

            // Gizli vidaları topla
            float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
            for (int i = 0; i < 3; i++) {
                if (!hiddenScrewFound[i]) {
                    float sx = left + hiddenScrewX[i] * pw;
                    float sy = top + hiddenScrewY[i] * ph;
                    if (Math.hypot(tx - sx, ty - sy) < 30f * dp) {
                        hiddenScrewFound[i] = true;
                        totalGoldenScrews++;
                        saveProgressToPrefs();
                        if (listener != null) listener.onTowerActionSound(true);
                        invalidate();
                        return true;
                    }
                }
            }

            handlePuzzleDown(tx, ty, left, top, pw, ph);
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
            if (activePuzzleType == 0 && draggingIdx >= 0) {
                gearX[draggingIdx] = Math.max(0.08f, Math.min(0.92f, (tx - left) / pw));
                gearY[draggingIdx] = Math.max(0.15f, Math.min(0.90f, (ty - top) / ph));
                invalidate();
                return true;
            } else if (activePuzzleType == 1 && activeWireDrag >= 0) {
                wireDragCurX = tx;
                wireDragCurY = ty;
                invalidate();
                return true;
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
            if (activePuzzleType == 0 && draggingIdx >= 0) {
                float sx = left + slotX[draggingIdx] * pw, sy = top + slotY[draggingIdx] * ph;
                float gx = left + gearX[draggingIdx] * pw, gy = top + gearY[draggingIdx] * ph;
                if (Math.hypot(gx - sx, gy - sy) < 52f * dp) {
                    gearPlaced[draggingIdx] = true;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (gearPlaced[0] && gearPlaced[1] && gearPlaced[2]) onPuzzleSolved();
                } else {
                    gearX[draggingIdx] = 0.22f + draggingIdx * 0.28f;
                    gearY[draggingIdx] = 0.72f;
                    triggerFunnyMistakeSmoke("Çark Yaylanıp Yerine Zıpladı!");
                }
                draggingIdx = -1;
                invalidate();
                return true;
            } else if (activePuzzleType == 1 && activeWireDrag >= 0) {
                float rx = left + 0.80f * pw;
                float ry = top + (0.35f + ((activeWireDrag + 1) % 3) * 0.20f) * ph;
                if (Math.hypot(tx - rx, ty - ry) < 48f * dp) {
                    wireConnected[activeWireDrag] = true;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (wireConnected[0] && wireConnected[1] && wireConnected[2]) onPuzzleSolved();
                } else {
                    triggerFunnyMistakeSmoke("Kablo Kıvılcım Çıkarıp Geri Sarıldı!");
                }
                activeWireDrag = -1;
                invalidate();
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    private void handleWardrobeTouch(float tx, float ty) {
        float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
        int[] costs = new int[]{4, 6, 5, 5};
        for (int i = 0; i < 4; i++) {
            float bx = left + (i % 2 == 0 ? 0.27f : 0.73f) * pw;
            float by = top + (i < 2 ? 0.58f : 0.78f) * ph;
            if (Math.abs(tx - bx) < 0.21f * pw && Math.abs(ty - by) < 28f * dp) {
                int bit = 1 << (i + 1);
                if ((ownedMask & bit) == 0) {
                    if (totalGoldenScrews >= costs[i]) {
                        totalGoldenScrews -= costs[i];
                        ownedMask |= bit;
                    } else {
                        triggerFunnyMistakeSmoke("Yeterli Altın Vida (🔩) Yok!");
                        return;
                    }
                }
                if (i == 0) equippedHat = 1;
                else if (i == 1) equippedHat = 3;
                else if (i == 2) equippedCape = 1;
                else equippedBag = 1;
                saveProgressToPrefs();
                if (listener != null) listener.onTowerActionSound(true);
                invalidate();
                return;
            }
        }
    }

    private void handleMuseumTouch(float tx, float ty) {
        float left = playAreaRect.left, top = playAreaRect.top, pw = playAreaRect.width(), ph = playAreaRect.height();
        int[] reqFloors = new int[]{1, 6, 11, 16};
        for (int i = 0; i < 4; i++) {
            float bx = left + (i % 2 == 0 ? 0.27f : 0.73f) * pw;
            float by = top + (i < 2 ? 0.42f : 0.72f) * ph;
            if (Math.abs(tx - bx) < 0.21f * pw && Math.abs(ty - by) < 42f * dp && unlockedMaxFloor >= reqFloors[i]) {
                activeMuseumItem = i;
                museumDanceTimer = 35;
                if (listener != null) listener.onTowerActionSound(true);
                invalidate();
                return;
            }
        }
    }

    private void handlePuzzleDown(float tx, float ty, float left, float top, float pw, float ph) {
        if (activePuzzleType == 0) {
            for (int i = 0; i < 3; i++) {
                if (!gearPlaced[i]) {
                    float gx = left + gearX[i] * pw, gy = top + gearY[i] * ph;
                    if (Math.hypot(tx - gx, ty - gy) < 38f * dp) {
                        draggingIdx = i;
                        return;
                    }
                }
            }
        } else if (activePuzzleType == 1) {
            for (int i = 0; i < 3; i++) {
                if (!wireConnected[i]) {
                    float lx = left + 0.20f * pw, ly = top + (0.35f + i * 0.20f) * ph;
                    if (Math.hypot(tx - lx, ty - ly) < 36f * dp) {
                        activeWireDrag = i;
                        wireDragCurX = tx;
                        wireDragCurY = ty;
                        return;
                    }
                }
            }
        } else if (activePuzzleType == 2) {
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.60f * ph;
                if (Math.hypot(tx - bx, ty - by) < 38f * dp) {
                    scaleBlockOnPan[i] = !scaleBlockOnPan[i];
                    if (listener != null) listener.onTowerActionSound(true);
                    int sum = 0;
                    for (int k = 0; k < 4; k++) if (scaleBlockOnPan[k]) sum += scaleBlockValues[k];
                    if (sum == scaleTargetWeight) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 3) {
            int[] orderPos = new int[]{2, 0, 3, 1};
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 38f * dp) {
                    int id = orderPos[i];
                    if (id == recipeStep) {
                        recipeStep++;
                        if (listener != null) listener.onTowerActionSound(true);
                        if (recipeStep >= 4) onPuzzleSolved();
                    } else if (id > recipeStep) {
                        recipeStep = 0;
                        triggerFunnyMistakeSmoke("Kazan Köpürdü! Tarifi Sırayla Ekle!");
                    }
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 4) {
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 38f * dp) {
                    pipeAngles[i] = (pipeAngles[i] + 1) % 4;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (pipeAngles[0] == 0 && pipeAngles[1] == 0 && pipeAngles[2] == 0 && pipeAngles[3] == 0) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 5) {
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 38f * dp) {
                    candyFound[i] = true;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (candyFound[0] && candyFound[1] && candyFound[2] && candyFound[3]) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 6) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 42f * dp) {
                    mirrorStates[i] = (mirrorStates[i] + 1) % 3;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (mirrorStates[0] == 0 && mirrorStates[1] == 0 && mirrorStates[2] == 0) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 7) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 45f * dp) {
                    valveLevels[i] = 1 - (valveLevels[i] % 2);
                    int next = (i + 1) % 3;
                    valveLevels[next] = 1 - (valveLevels[next] % 2);
                    if (listener != null) listener.onTowerActionSound(true);
                    if (valveLevels[0] == 1 && valveLevels[1] == 1 && valveLevels[2] == 1) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 8) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.60f * ph;
                if (Math.hypot(tx - bx, ty - by) < 42f * dp) {
                    if (i == trackPattern[trackStep]) {
                        trackStep++;
                        if (listener != null) listener.onTowerActionSound(true);
                        if (trackStep >= 4) onPuzzleSolved();
                    } else {
                        trackStep = 0;
                        triggerFunnyMistakeSmoke("Yapraklar Havaya Uçuştu!");
                    }
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 9) {
            if (starConnectCount < 5) {
                float sx = left + constStarX[starConnectCount] * pw;
                float sy = top + constStarY[starConnectCount] * ph;
                if (Math.hypot(tx - sx, ty - sy) < 38f * dp) {
                    starConnectCount++;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (starConnectCount >= 5) onPuzzleSolved();
                    invalidate();
                }
            }
        } else if (activePuzzleType == 10) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 44f * dp) {
                    planetSlots[i] = (planetSlots[i] + 1) % 4;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (planetSlots[0] == 0 && planetSlots[1] == 0 && planetSlots[2] == 0) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 11) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 44f * dp) {
                    shadowPieces[i] = (shadowPieces[i] + 1) % 4;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (shadowPieces[0] == 0 && shadowPieces[1] == 0 && shadowPieces[2] == 0) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 12) {
            float cx = playAreaRect.centerX(), cy = top + 0.58f * ph;
            if (Math.hypot(tx - cx, ty - cy) < 68f * dp) {
                clockHour = (clockHour % 12) + 1;
                if (listener != null) listener.onTowerActionSound(true);
                if (clockHour == clockTargetHour) onPuzzleSolved();
                invalidate();
            }
        } else if (activePuzzleType == 13) {
            int[] correctIdx = new int[]{1, 2, 0, 1, 1};
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.66f * ph;
                if (Math.hypot(tx - bx, ty - by) < 38f * dp) {
                    if (i == correctIdx[vaultPatternIdx % correctIdx.length]) {
                        onPuzzleSolved();
                    } else {
                        triggerFunnyMistakeSmoke("Kasa Şifresi Yanlış! Örüntü Kuralını Tekrar İncele!");
                    }
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 14) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.62f * ph;
                if (Math.hypot(tx - bx, ty - by) < 44f * dp) {
                    if (i == cakeBuiltLayers) {
                        cakeBuiltLayers++;
                        if (listener != null) listener.onTowerActionSound(true);
                        if (cakeBuiltLayers >= 3) onPuzzleSolved();
                    } else {
                        cakeBuiltLayers = 0;
                        triggerFunnyMistakeSmoke("Pasta Kreması Kaydı!");
                    }
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 15) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 42f * dp) {
                    ovenDials[i] = (ovenDials[i] + 1) % 4;
                    if (listener != null) listener.onTowerActionSound(true);
                    int curSum = ovenStepValues[ovenDials[0] % 4] + ovenStepValues[ovenDials[1] % 4] + ovenStepValues[ovenDials[2] % 4];
                    if (curSum == ovenTargetSum) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 16) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.48f * ph;
                if (Math.hypot(tx - bx, ty - by) < 42f * dp) {
                    if (selectedButterflySwap == -1) {
                        selectedButterflySwap = i;
                        if (listener != null) listener.onTowerActionSound(true);
                    } else if (selectedButterflySwap == i) {
                        selectedButterflySwap = -1;
                    } else {
                        int tmp = butterflyMatches[selectedButterflySwap];
                        butterflyMatches[selectedButterflySwap] = butterflyMatches[i];
                        butterflyMatches[i] = tmp;
                        selectedButterflySwap = -1;
                        if (listener != null) listener.onTowerActionSound(true);
                        if (butterflyMatches[0] == 0 && butterflyMatches[1] == 1 && butterflyMatches[2] == 2) {
                            onPuzzleSolved();
                        }
                    }
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 17) {
            for (int i = 0; i < 5; i++) {
                float bx = left + (0.16f + i * 0.17f) * pw;
                float by = top + (i % 2 == 0 ? 0.52f : 0.66f) * ph;
                if (Math.hypot(tx - bx, ty - by) < 34f * dp) {
                    honeycombLit[i] = !honeycombLit[i];
                    if (i > 0) honeycombLit[i - 1] = !honeycombLit[i - 1];
                    if (i < 4) honeycombLit[i + 1] = !honeycombLit[i + 1];
                    if (listener != null) listener.onTowerActionSound(true);
                    boolean all = true;
                    for (int k = 0; k < 5; k++) if (!honeycombLit[k]) all = false;
                    if (all) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else if (activePuzzleType == 18) {
            for (int i = 0; i < 3; i++) {
                float bx = left + (0.22f + i * 0.28f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 42f * dp) {
                    lensRings[i] = (lensRings[i] + 1) % 4;
                    int next = (i + 1) % 3;
                    lensRings[next] = (lensRings[next] + 1) % 4;
                    if (listener != null) listener.onTowerActionSound(true);
                    if (lensRings[0] == 0 && lensRings[1] == 0 && lensRings[2] == 0) onPuzzleSolved();
                    invalidate();
                    return;
                }
            }
        } else {
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw, by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 38f * dp) {
                    int zId = finalCrystalOrder[i];
                    if (zId == finalCrystalPieces) {
                        finalCrystalPieces++;
                        if (listener != null) listener.onTowerActionSound(true);
                        if (finalCrystalPieces >= 4) onPuzzleSolved();
                    } else if (zId > finalCrystalPieces) {
                        finalCrystalPieces = 0;
                        triggerFunnyMistakeSmoke("Bölge Sırası Karıştı! ⚙️ ➔ 🍭 ➔ 🌿 ➔ 🔭");
                    }
                    invalidate();
                    return;
                }
            }
        }
    }
}
