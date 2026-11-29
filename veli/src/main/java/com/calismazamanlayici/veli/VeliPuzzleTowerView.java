package com.calismazamanlayici.veli;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * 🏰 BULMACA KULESİ (Puzzle Tower) - 20 Katlı, 4 Bölgeli, Etkileşimli Hikaye & Bulmaca Oyunu:
 * - Hikaye: Kulenin enerjisini sağlayan "Büyük Kristal" parçalanmış ve her kata bir parça dağılmıştır.
 *   Sevimli Kaşif Robot (🤖) ve sakar ama sevimli yardımcı "Bilge Baykuş Puhu" (🦉) birlikte 20 katı tırmanır!
 * - 4 Bölge ve 12 Farklı Bulmaca Mekanikleri:
 *   1. Bölge (Kat 1-5): Oyuncak ve Saat Atölyesi (Dişli Çark Yerleştirme, Renkli Kablo Birleştirme, Denge Terazisi)
 *   2. Bölge (Kat 6-10): Dev Mutfak ve Şekerleme Katı (Tarif Sırası Karıştırma, Meyve Suyu Borusu Döndürme, Gizli Şekerleme Bulma)
 *   3. Bölge (Kat 11-15): Sera ve Doğa Katı (Ayna ile Güneş Işığı Yansıtma, Su Kanalı Açma, Hayvan Ayak İzi Şifresi)
 *   4. Bölge (Kat 16-20): Gözlemevi ve Yıldız Katı (Takımyıldızı Çizerek Birleştirme, Gezegen Yörüngesi Hizalama, Gölge Oyunu Kapısı)
 * - 9-10 Yaş Ödül & İlerleme Sistemi:
 *   - Her katta gizlenmiş 3 adet "🔩 Altın Vida / ✨ Yıldız Tozu" (Dokunarak toplanır).
 *   - Karakter Özelleştirme Dolabı (🎩 Pervane Şapka, 👑 Kral Tacı, 🦸 Süper Pelerin, 🎒 Roket Çanta).
 *   - Kule Müzesi (Koleksiyon): Her bölge ve kat geçildikçe müzeye hareketli ve dokununca dans eden hatıra eşyaları
 *     (🫖 Dans Eden Çaydanlık, 🕰️ Guguklu Saat, 🪴 Şarkı Söyleyen Çiçek, 🔭 Altın Teleskop) eklenir!
 *   - 1 Dakika İpucu Sistemi: Oyuncu bir katta 60 saniye takılırsa Bilge Baykuş Puhu otomatik olarak çözümü fısıldar.
 *   - Hatasız Deneyim: Yanlış hamlede "Oyun Bitti" ekranı ÇIKMAZ; makine komik duman ("💨 PUF! Gıdıklandı!") çıkarıp
 *     sıfırlanır ve tekrar denemeyi teşvik eder.
 */
public class VeliPuzzleTowerView extends View {

    public interface PuzzleTowerListener {
        void onTowerActionSound(boolean success);
        void onCountdownTick(boolean isGo);
        void onExitRequested();
    }

    private static final String PREFS_TOWER = "BulmacaKulesiSavePrefs";
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Random random = new Random();
    private final PuzzleTowerListener listener;

    private final float dp;
    private final float sp;

    private boolean running = false;
    private boolean frameScheduled = false;

    // 3-2-1-BAŞLA Geri sayımı
    private boolean inCountdown = false;
    private long countdownStartMs = 0L;
    private int lastAnnouncedCountdown = -1;

    // İlerleme ve Ödül Verileri (Kalıcı Kaydedilir)
    private int currentFloor = 1; // 1..20
    private int unlockedMaxFloor = 1;
    private int totalGoldenScrews = 0; // 🔩 Altın Vida & Yıldız Tozu
    private int totalCrystalsCollected = 0; // 💎 Büyük Kristal Parçaları
    private int equippedHat = 0;   // 0: Yok, 1: 🎩 Sihirbaz, 2: 🧢 Pervane, 3: 👑 Taç
    private int equippedCape = 0;  // 0: Yok, 1: 🧣 Kırmızı Pelerin, 2: 🌟 Yıldız Pelerin
    private int equippedBag = 0;   // 0: Yok, 1: 🎒 Roket Çanta, 2: 🔋 Kristal Çanta
    private int ownedMask = 1;     // Bitmask

    // Alt Ekran Modları: 0 = Kule Bulmaca Sahnesi, 1 = 🎩 Karakter Özelleştirme Dolabı, 2 = 🏛️ Kule Müzesi
    private int subScreenMode = 0;

    // Her katta gizlenmiş 3 Altın Vida / Yıldız Tozu
    private final float[] hiddenScrewX = new float[3];
    private final float[] hiddenScrewY = new float[3];
    private final boolean[] hiddenScrewFound = new boolean[3];

    // Baykuş Puhu İpucu ve 60 Saniye Zamanlayıcısı
    private long floorStartRealtimeMs = 0L;
    private boolean autoHintTriggered = false;
    private String owlSpeechText = "🦉 Puhu: Merhaba Kaşif! Büyük Kristal parçasını almak için bulmacayı çözelim!";

    // Komik Duman / Hatasız Deneyim Animasyonu ("Oyun Bitti" yerine komik makine dumanı!)
    private int funnySmokeFrames = 0;
    private String funnySmokeMessage = "";

    // Kat Tamamlandı Kutlama Animasyonu
    private int floorClearFrames = 0;
    private float animTick = 0f;

    // Bulmaca Durum Değişkenleri (Sürükle-Bırak ve Dokunma destekli)
    private int activePuzzleType = 0; // 0..11 (12 farklı bulmaca mekaniği)

    // 0: Dişli Çark (3 çarkı sürükleyip 3 yuvaya yerleştir)
    private final float[] gearX = new float[3];
    private final float[] gearY = new float[3];
    private final float[] slotX = new float[3];
    private final float[] slotY = new float[3];
    private final boolean[] gearPlaced = new boolean[3];
    private int draggingIdx = -1;

    // 1: Renkli Kablo Birleştirme (Sol 3 fişi sağdaki aynı renk sokete sürükle)
    private final boolean[] wireConnected = new boolean[3];
    private int activeWireDrag = -1;
    private float wireDragCurX = 0f, wireDragCurY = 0f;

    // 2: Denge Terazisi (Sol kefedeki ağırlığa eşit olacak şekilde sağ kefeye ağırlıkları ekle/çıkar)
    private int scaleTargetWeight = 7;
    private final int[] scaleBlockValues = new int[]{2, 3, 4, 5};
    private final boolean[] scaleBlockOnPan = new boolean[4];

    // 3: Tarif Sırası Karıştırma (Kazana sırayla 4 tatlı malzemeyi dokunarak at)
    private int recipeStep = 0;
    private final int[] recipeOrder = new int[]{0, 1, 2, 3};

    // 4: Meyve Suyu Borusu Döndürme (4 boru parçasını dokunarak doğru yöne çevir)
    private final int[] pipeAngles = new int[]{1, 2, 3, 1}; // 0 olunca düz bağlanır

    // 5: Gizli Şekerleme Bulma (Mutfak dolaplarının arkasına saklanmış 4 kavanozu bul)
    private final boolean[] candyFound = new boolean[4];
    private final int[] candyCupboardPos = new int[]{0, 2, 4, 5};

    // 6: Ayna ile Güneş Işığı Yansıtma (3 aynayı dokunarak çevirip güneş ışığını çiçeğe ulaştır)
    private final int[] mirrorStates = new int[]{1, 2, 1}; // Hepsi 0 olunca ışık çiçeği açtırır

    // 7: Su Kanalı Kapaklarını Açma (3 su vanasını doğru basınç seviyesine getir)
    private final int[] valveLevels = new int[]{0, 2, 1};
    private final int[] valveTargets = new int[]{2, 1, 2};

    // 8: Hayvan Ayak İzi Şifresi (Ormandaki ayak izi sırasını takip et)
    private int trackStep = 0;
    private final int[] trackPattern = new int[]{1, 0, 2, 1};

    // 9: Takımyıldızı Çizerek Birleştirme (Yıldızları 1 -> 2 -> 3 -> 4 -> 5 sırasıyla parmağınla birleştir)
    private int starConnectCount = 1;
    private final float[] constStarX = new float[5];
    private final float[] constStarY = new float[5];

    // 10: Gezegen Yörüngesi Hizalama (3 gezegeni dokunarak/sürükleyerek altın hizalama çizgisine getir)
    private final int[] planetSlots = new int[]{2, 1, 3}; // Hepsi 0 (Üst hiza) olunca kapı açılır

    // 11: Gölge Oyunu Kapısı (3 gölge parçasını döndürerek anahtar şeklini oluştur)
    private final int[] shadowPieces = new int[]{1, 3, 2};

    // 12..19 Yeni Benzersiz Kat Bulmacaları (Hiçbir kat tekrar etmez!)
    // 12 (Kat 4): Guguklu Saat Akrep-Yelkovan Ayarı
    private int clockHour = 6;
    private int clockTargetHour = 9;
    // 13 (Kat 5): Oyuncak Tren Rayı Döndürme
    private final int[] railTiles = new int[]{1, 2, 1, 3};
    // 14 (Kat 9): 3 Katlı Düğün Pastası Kulesi Dizme
    private int cakeBuiltLayers = 0;
    // 15 (Kat 10): Şeker Fırını Derece Ayarı
    private final int[] ovenDials = new int[]{0, 2, 1};
    private final int[] ovenTargets = new int[]{2, 2, 2};
    // 16 (Kat 14): Renkli Kelebekleri Çiçeklerine Eşleştirme
    private final int[] butterflyMatches = new int[]{1, 2, 0};
    // 17 (Kat 15): Arı Peteği Altıgen Bal Yolu
    private final boolean[] honeycombLit = new boolean[]{false, true, false, false, true};
    // 18 (Kat 19): Teleskop Merceği Odaklama Halkaları
    private final int[] lensRings = new int[]{2, 1, 3};
    // 19 (Kat 20): Büyük Kule Kristali 4 Parça Final Birleştirme
    private int finalCrystalPieces = 0;
    private int vaultPatternIdx = 0;
    private int selectedButterflySwap = -1;
    private int ovenTargetSum = 220;
    private final int[] ovenStepValues = new int[]{40, 60, 80, 100};
    private final int[] finalCrystalOrder = new int[]{2, 0, 3, 1};
    private int clockStartHour = 4;
    private int clockDeltaHours = 5;

    // Kule Müzesi Etkileşimi
    private int museumDanceTimer = 0;
    private int activeMuseumItem = -1;

    // UI Buton Alanları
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
            frameScheduled = false;
            if (running) {
                invalidate();
            }
        }
    };

    public VeliPuzzleTowerView(Context context, PuzzleTowerListener listener) {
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
            postDelayed(tickRunnable, 20L);
        }
    }

    public void startGame() {
        running = true;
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
        VeliBackupManager.saveVeliBackupAsync(getContext());
    }

    private int getZoneIndexForFloor(int floor) {
        if (floor <= 5) return 0;  // 1. Bölge: Oyuncak ve Saat Atölyesi (Kat 1-5)
        if (floor <= 10) return 1; // 2. Bölge: Dev Mutfak ve Şekerleme Katı (Kat 6-10)
        if (floor <= 15) return 2; // 3. Bölge: Sera ve Doğa Katı (Kat 11-15)
        return 3;                  // 4. Bölge: Gözlemevi ve Yıldız Katı (Kat 16-20)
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

        int zone = getZoneIndexForFloor(floor);
        int[] floorToUniquePuzzle = new int[]{
                0, 1, 2, 12, 13,   // Kat 1-5 (1. Bölge: 5 farklı oyuncak & saat bulmacası)
                3, 4, 5, 14, 15,   // Kat 6-10 (2. Bölge: 5 farklı dev mutfak & şekerleme bulmacası)
                6, 7, 8, 16, 17,   // Kat 11-15 (3. Bölge: 5 farklı sera & doğa bulmacası)
                9, 10, 11, 18, 19  // Kat 16-20 (4. Bölge: 5 farklı gözlemevi & yıldız bulmacası)
        };
        this.activePuzzleType = floorToUniquePuzzle[(floor - 1) % 20];

        // Her katta gizlenmiş 3 Altın Vida / Yıldız Tozu rastgele köşelere yerleştirilir
        for (int i = 0; i < 3; i++) {
            hiddenScrewFound[i] = false;
            hiddenScrewX[i] = 0.14f + i * 0.34f + (random.nextFloat() * 0.08f);
            hiddenScrewY[i] = (i == 1) ? 0.18f : 0.84f;
        }

        // Bulmaca türüne göre başlangıç durumu ve Bilge Baykuş Puhu mesajı
        if (activePuzzleType == 0) {
            for (int i = 0; i < 3; i++) {
                gearPlaced[i] = false;
                gearX[i] = 0.22f + i * 0.28f;
                gearY[i] = 0.72f;
                slotX[i] = 0.22f + i * 0.28f;
                slotY[i] = 0.38f;
            }
            owlSpeechText = "🦉 Puhu: Alt sıradaki 3 altın dişli çarkı parmağınla yukarıdaki yuvalarına sürükle!";
        } else if (activePuzzleType == 1) {
            for (int i = 0; i < 3; i++) wireConnected[i] = false;
            owlSpeechText = "🦉 Puhu: Soldaki renkli enerji kablolarını sağdaki aynı renkli soketlere sürükleyip birleştir!";
        } else if (activePuzzleType == 2) {
            scaleTargetWeight = (floor == 3) ? 7 : 9;
            for (int i = 0; i < 4; i++) scaleBlockOnPan[i] = false;
            owlSpeechText = "🦉 Puhu: Terazinin dengelenmesi için toplamı " + scaleTargetWeight + " kg olan ağırlıklara dokun!";
        } else if (activePuzzleType == 3) {
            recipeStep = 0;
            owlSpeechText = "🦉 Puhu: Dev Şekerleme Kazanı için yukarıdaki tarif sırasına göre malzemelere sırayla dokun!";
        } else if (activePuzzleType == 4) {
            pipeAngles[0] = 1;
            pipeAngles[1] = 2;
            pipeAngles[2] = 3;
            pipeAngles[3] = 1;
            owlSpeechText = "🦉 Puhu: Borulara dokunarak döndür ve çilek suyunu bardağa akıt!";
        } else if (activePuzzleType == 5) {
            for (int i = 0; i < 4; i++) candyFound[i] = false;
            owlSpeechText = "🦉 Puhu: Mutfak dolaplarına dokunarak gizlenmiş 4 Kristal Şeker Kavanozunu bul!";
        } else if (activePuzzleType == 6) {
            mirrorStates[0] = 1;
            mirrorStates[1] = 2;
            mirrorStates[2] = 1;
            owlSpeechText = "🦉 Puhu: 3 aynaya dokunarak doğru açıya çevir ve güneş ışığını Sihirli Çiçeğe yansıt!";
        } else if (activePuzzleType == 7) {
            valveLevels[0] = 0;
            valveLevels[1] = 1;
            valveLevels[2] = 0;
            valveTargets[0] = 1;
            valveTargets[1] = 1;
            valveTargets[2] = 1;
            owlSpeechText = "🦉 Puhu: Her vana 2 kanalı birden açıp kapatır! Mantığını kullanıp 3 su kanalını da AÇIK yap!";
        } else if (activePuzzleType == 8) {
            trackStep = 0;
            owlSpeechText = "🦉 Puhu: Yukarıdaki hayvan ayak izi şifresini (🐾 -> 🦌 -> 🐻 -> 🐾) sırasıyla takip et!";
        } else if (activePuzzleType == 9) {
            starConnectCount = 1;
            constStarX[0] = 0.20f; constStarY[0] = 0.65f;
            constStarX[1] = 0.35f; constStarY[1] = 0.38f;
            constStarX[2] = 0.55f; constStarY[2] = 0.58f;
            constStarX[3] = 0.72f; constStarY[3] = 0.34f;
            constStarX[4] = 0.84f; constStarY[4] = 0.62f;
            owlSpeechText = "🦉 Puhu: Gökyüzündeki takımyıldızını 1'den 5'e kadar sırayla dokunarak veya çizerek birleştir!";
        } else if (activePuzzleType == 10) {
            planetSlots[0] = 2;
            planetSlots[1] = 1;
            planetSlots[2] = 3;
            owlSpeechText = "🦉 Puhu: 3 gezegene dokunarak hepsini ortadaki Altın Tutulma Çizgisinde (⭐) hizala!";
        } else if (activePuzzleType == 11) {
            shadowPieces[0] = 1;
            shadowPieces[1] = 2;
            shadowPieces[2] = 3;
            owlSpeechText = "🦉 Puhu: Gölge disklerine dokunarak döndür ve Sihirli Kule Anahtarının gölgesini tamamla!";
        } else if (activePuzzleType == 12) {
            clockStartHour = 3 + random.nextInt(4);
            clockDeltaHours = 4 + random.nextInt(4);
            clockHour = clockStartHour;
            clockTargetHour = ((clockStartHour + clockDeltaHours - 1) % 12) + 1;
            owlSpeechText = "🦉 Puhu: Saat " + clockStartHour + ":00! " + clockDeltaHours + " saat ileri gidersek kaç olur? Saati hesaplayıp çevir!";
        } else if (activePuzzleType == 13) {
            int[] correctIdx = new int[]{1, 2, 0, 1, 1};
            for (int i = 0; i < 4; i++) {
                float bx = left + (0.17f + i * 0.22f) * pw;
                float by = top + 0.66f * ph;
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
                float bx = left + (0.22f + i * 0.28f) * pw;
                float by = top + 0.62f * ph;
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
                float bx = left + (0.22f + i * 0.28f) * pw;
                float by = top + 0.58f * ph;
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
                float bx = left + (0.22f + i * 0.28f) * pw;
                float by = top + 0.48f * ph;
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
                float bx = left + (0.22f + i * 0.28f) * pw;
                float by = top + 0.58f * ph;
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
                float bx = left + (0.17f + i * 0.22f) * pw;
                float by = top + 0.58f * ph;
                if (Math.hypot(tx - bx, ty - by) < 38f * dp) {
                    int zId = finalCrystalOrder[i];
                    if (zId == finalCrystalPieces) {
                        finalCrystalPieces++;
                        if (listener != null) listener.onTowerActionSound(true);
                        if (finalCrystalPieces >= 4) onPuzzleSolved();
                    } else if (zId > finalCrystalPieces) {
                        finalCrystalPieces = 0;
                        triggerFunnyMistakeSmoke("Bölge Sırası Karıştı! 1.Atölye ➔ 2.Mutfak ➔ 3.Sera ➔ 4.Gözlemevi");
                    }
                    invalidate();
                    return;
                }
            }
        }
    }

    private void checkConstellationTouch(float tx, float ty, float left, float top, float pw, float ph) {
        if (starConnectCount >= 5) return;
        float sx = left + constStarX[starConnectCount] * pw;
        float sy = top + constStarY[starConnectCount] * ph;
        if (Math.hypot(tx - sx, ty - sy) < 38f * dp) {
            starConnectCount++;
            if (listener != null) listener.onTowerActionSound(true);
            if (starConnectCount >= 5) {
                onPuzzleSolved();
            }
            invalidate();
        }
    }

    private void handlePuzzleTouchMove(float tx, float ty, float left, float top, float pw, float ph) {
        if (activePuzzleType == 0 && draggingIdx >= 0) {
            gearX[draggingIdx] = Math.max(0.10f, Math.min(0.90f, (tx - left) / pw));
            gearY[draggingIdx] = Math.max(0.18f, Math.min(0.86f, (ty - top) / ph));
            invalidate();
        } else if (activePuzzleType == 1 && activeWireDrag >= 0) {
            wireDragCurX = tx;
            wireDragCurY = ty;
            invalidate();
        } else if (activePuzzleType == 9) {
            checkConstellationTouch(tx, ty, left, top, pw, ph);
        }
    }

    private void handlePuzzleTouchUp(float tx, float ty, float left, float top, float pw, float ph) {
        if (activePuzzleType == 0 && draggingIdx >= 0) {
            int i = draggingIdx;
            draggingIdx = -1;
            float sx = left + slotX[i] * pw;
            float sy = top + slotY[i] * ph;
            float gx = left + gearX[i] * pw;
            float gy = top + gearY[i] * ph;
            if (Math.hypot(gx - sx, gy - sy) < 48f * dp) {
                gearX[i] = slotX[i];
                gearY[i] = slotY[i];
                gearPlaced[i] = true;
                if (listener != null) listener.onTowerActionSound(true);
                if (gearPlaced[0] && gearPlaced[1] && gearPlaced[2]) {
                    onPuzzleSolved();
                }
            } else {
                gearX[i] = 0.22f + i * 0.28f;
                gearY[i] = 0.72f;
                triggerFunnyMistakeSmoke("Çark Yaylanıp Yerine Zıpladı!");
            }
            invalidate();
        } else if (activePuzzleType == 1 && activeWireDrag >= 0) {
            int i = activeWireDrag;
            activeWireDrag = -1;
            float rx = left + 0.80f * pw;
            float ry = top + (0.30f + i * 0.22f) * ph;
            if (Math.hypot(tx - rx, ty - ry) < 48f * dp) {
                wireConnected[i] = true;
                if (listener != null) listener.onTowerActionSound(true);
                if (wireConnected[0] && wireConnected[1] && wireConnected[2]) {
                    onPuzzleSolved();
                }
            } else {
                triggerFunnyMistakeSmoke("Kablo Kıvılcım Çıkarıp Geri Sarıldı!");
            }
            invalidate();
        }
    }
}
