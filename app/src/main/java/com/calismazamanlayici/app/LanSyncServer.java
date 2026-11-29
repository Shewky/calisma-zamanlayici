package com.calismazamanlayici.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * Öğrenci cihazında arka planda çalışan yerel ağ (LAN) sunucusu.
 * Hem HTTP (Port 45678) hem de hızlı UDP (Port 45677) üzerinden Veli uygulamasıyla haberleşir.
 */
public class LanSyncServer {

    public static final int DISCOVERY_UDP_PORT = 45677;
    public static final int STUDENT_HTTP_PORT = 45678;
    public static final int PARENT_HTTP_PORT = 45679;

    private final TimerForegroundService service;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean running = false;
    private ServerSocket httpServerSocket;
    private DatagramSocket udpSocket;
    private long lastPraiseTimeMs = 0L;

    public LanSyncServer(TimerForegroundService service) {
        this.service = service;
    }

    public void start() {
        if (running) return;
        running = true;
        startUdpDiscoveryResponder();
        startUdpPeriodicBeacon();
        startHttpServer();
    }

    public void stop() {
        running = false;
        try {
            if (httpServerSocket != null) httpServerSocket.close();
        } catch (Exception ignored) {
        }
        try {
            if (udpSocket != null) udpSocket.close();
        } catch (Exception ignored) {
        }
    }

    public static boolean isWifiEnabled(Context context) {
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return wm != null && wm.isWifiEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isWifiConnected(Context context) {
        if (!isWifiEnabled(context)) return false;
        String ip = getLocalIpAddress(context);
        return ip != null && !ip.equals("127.0.0.1") && !ip.equals("0.0.0.0");
    }

    public static String getLocalIpAddress(Context context) {
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                WifiInfo wi = wm.getConnectionInfo();
                int ipInt = wi != null ? wi.getIpAddress() : 0;
                if (ipInt != 0) {
                    return String.format(Locale.US, "%d.%d.%d.%d",
                            (ipInt & 0xff), (ipInt >> 8 & 0xff), (ipInt >> 16 & 0xff), (ipInt >> 24 & 0xff));
                }
            }
        } catch (Exception ignored) {
        }
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface nif = interfaces.nextElement();
                if (nif.isLoopback() || !nif.isUp()) continue;
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "127.0.0.1";
    }

    private String buildBeaconPayload() {
        String childId = StudyDatabaseHelper.getChildDeviceId(service);
        String userName = StudyDatabaseHelper.getUserName(service);
        int grade = StudyDatabaseHelper.getGradeLevel(service);
        String ip = getLocalIpAddress(service);
        return "CZ_CHILD_HERE|" + childId + "|" + userName + "|" + grade + "|" + ip + "|" + STUDENT_HTTP_PORT;
    }

    private void startUdpDiscoveryResponder() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    udpSocket = new DatagramSocket(null);
                    udpSocket.setReuseAddress(true);
                    udpSocket.bind(new InetSocketAddress(DISCOVERY_UDP_PORT));
                    udpSocket.setBroadcast(true);
                    byte[] buf = new byte[2048];
                    while (running && !udpSocket.isClosed()) {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        udpSocket.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), "UTF-8").trim();
                        String senderIp = pkt.getAddress().getHostAddress();

                        if (msg.startsWith("CZ_DISCOVER|")) {
                            String[] parts = msg.split("\\|");
                            if (parts.length >= 2) {
                                String role = parts[1];
                                if (senderIp != null && !senderIp.isEmpty()) {
                                    StudyDatabaseHelper.setPairedParentIp(service, role, senderIp);
                                }
                            }
                            byte[] replyBytes = buildBeaconPayload().getBytes("UTF-8");
                            DatagramPacket reply = new DatagramPacket(
                                    replyBytes, replyBytes.length, pkt.getAddress(), DISCOVERY_UDP_PORT);
                            udpSocket.send(reply);
                        } else if (msg.startsWith("CZ_PRAISE|")) {
                            String[] parts = msg.split("\\|", 3);
                            if (parts.length >= 3) {
                                triggerPraiseAnnouncement(parts[1], parts[2]);
                            }
                        } else if (msg.startsWith("CZ_DIRECT_CALL|")) {
                            String[] parts = msg.split("\\|");
                            String role = parts.length > 1 ? parts[1] : "ANNE";
                            String pIp = (senderIp != null && !senderIp.isEmpty())
                                    ? senderIp : (parts.length > 2 ? parts[2] : "");
                            triggerDirectCallFromParent(role, pIp);
                        } else if (msg.startsWith("CZ_CALL_ACCEPTED|")) {
                            String[] parts = msg.split("\\|");
                            String pIp = (senderIp != null && !senderIp.isEmpty())
                                    ? senderIp : (parts.length > 1 ? parts[1] : "");
                            triggerParentAcceptedCall(pIp);
                        } else if (msg.startsWith("CZ_GRANT_BONUS_BREAK|")) {
                            String[] parts = msg.split("\\|");
                            String targetId = (parts.length >= 2) ? parts[1].trim() : "";
                            String myChildId = StudyDatabaseHelper.getChildDeviceId(service);
                            if (targetId.isEmpty() || targetId.equals(myChildId)) {
                                handleGrantBonusTenMinBreak();
                            }
                        } else if (msg.startsWith("CZ_BREAK_PHONE_APPROVED|")) {
                            handleBreakPhonePermissionResponse(true);
                        } else if (msg.startsWith("CZ_BREAK_PHONE_DENIED|")) {
                            handleBreakPhonePermissionResponse(false);
                        } else if (msg.startsWith("CZ_SET_ALLOW_OTHER_FEATURES|")) {
                            String[] parts = msg.split("\\|");
                            boolean allow = parts.length > 1 && ("1".equals(parts[1]) || "true".equalsIgnoreCase(parts[1]));
                            handleSetAlwaysAllowOtherFeatures(allow);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }, "StudentUdpResponder").start();
    }

    private void startUdpPeriodicBeacon() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                while (running) {
                    try {
                        if (isWifiConnected(service)) {
                            String payload = buildBeaconPayload();
                            byte[] data = payload.getBytes("UTF-8");
                            DatagramSocket ds = new DatagramSocket();
                            ds.setBroadcast(true);
                            DatagramPacket pkt = new DatagramPacket(
                                    data, data.length, InetAddress.getByName("255.255.255.255"), DISCOVERY_UDP_PORT);
                            ds.send(pkt);
                            ds.close();
                        }
                    } catch (Exception ignored) {
                    }
                    try {
                        Thread.sleep(4000L);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        }, "StudentUdpBeacon").start();
    }

    private void startHttpServer() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    httpServerSocket = new ServerSocket();
                    httpServerSocket.setReuseAddress(true);
                    httpServerSocket.bind(new InetSocketAddress(STUDENT_HTTP_PORT));
                    while (running && !httpServerSocket.isClosed()) {
                        final Socket client = httpServerSocket.accept();
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                handleHttpClient(client);
                            }
                        }).start();
                    }
                } catch (Exception ignored) {
                }
            }
        }, "StudentHttpServer").start();
    }

    private void handleHttpClient(Socket client) {
        try {
            client.setSoTimeout(4000);
            client.setTcpNoDelay(true);
            String remoteIp = client.getInetAddress().getHostAddress();
            InputStream in = client.getInputStream();

            // HTTP basliklarini (CRLF CRLF) kadar ham byte olarak oku
            ByteArrayOutputStream headerBuf = new ByteArrayOutputStream();
            int b;
            int state = 0;
            while ((b = in.read()) != -1) {
                headerBuf.write(b);
                if ((state == 0 || state == 2) && b == 13) {
                    state++;
                } else if ((state == 1 || state == 3) && b == 10) {
                    state++;
                    if (state == 4) break;
                } else {
                    state = 0;
                }
                if (headerBuf.size() > 8192) break;
            }

            String headerStr = new String(headerBuf.toByteArray(), "UTF-8");
            String[] lines = headerStr.split("\r\n");
            if (lines.length == 0 || lines[0].isEmpty()) {
                client.close();
                return;
            }

            String[] reqParts = lines[0].split(" ");
            String fullUri = reqParts.length > 1 ? reqParts[1] : "/";
            Uri parsedUri = Uri.parse("http://localhost" + fullUri);
            String path = parsedUri.getPath() != null ? parsedUri.getPath() : "/";

            int contentLength = 0;
            for (int i = 1; i < lines.length; i++) {
                String h = lines[i];
                if (h.toLowerCase(Locale.US).startsWith("content-length:")) {
                    try {
                        contentLength = Integer.parseInt(h.substring(15).trim());
                    } catch (Exception ignored) {
                    }
                }
            }

            String body = "";
            if (contentLength > 0 && contentLength < 65536) {
                byte[] bodyBytes = new byte[contentLength];
                int totalRead = 0;
                while (totalRead < contentLength) {
                    int r = in.read(bodyBytes, totalRead, contentLength - totalRead);
                    if (r == -1) break;
                    totalRead += r;
                }
                body = new String(bodyBytes, 0, totalRead, "UTF-8");
            }

            JSONObject responseJson;
            if (path.startsWith("/ping") || path.startsWith("/status")) {
                responseJson = buildStatusJson();
            } else if (path.startsWith("/full_report")) {
                responseJson = buildFullReportJson();
            } else if (path.startsWith("/pair")) {
                JSONObject req = body.isEmpty() ? new JSONObject() : new JSONObject(body);
                String role = parsedUri.getQueryParameter("role");
                if (role == null || role.isEmpty()) role = req.optString("parentRole", "ANNE");
                String parentIp = parsedUri.getQueryParameter("ip");
                if (parentIp == null || parentIp.isEmpty()) parentIp = req.optString("parentIp", remoteIp);
                if (parentIp == null || parentIp.isEmpty()) parentIp = remoteIp;

                StudyDatabaseHelper.setPairedParentIp(service, role, parentIp);
                responseJson = buildStatusJson();
                responseJson.put("paired", true);
            } else if (path.startsWith("/praise")) {
                String role = parsedUri.getQueryParameter("role");
                String customPraise = parsedUri.getQueryParameter("text");
                if ((customPraise == null || customPraise.isEmpty()) && !body.isEmpty()) {
                    JSONObject req = new JSONObject(body);
                    role = req.optString("parentRole", "ANNE");
                    customPraise = req.optString("praiseText", "");
                }
                if (role == null || role.isEmpty()) role = "ANNE";
                if (customPraise != null) {
                    try {
                        customPraise = URLDecoder.decode(customPraise, "UTF-8");
                    } catch (Exception ignored) {
                    }
                }
                triggerPraiseAnnouncement(role, customPraise);
                responseJson = new JSONObject();
                responseJson.put("ok", true);
            } else if (path.startsWith("/direct_call_from_parent")) {
                String role = parsedUri.getQueryParameter("role");
                String pIp = parsedUri.getQueryParameter("ip");
                if ((pIp == null || pIp.isEmpty()) && !body.isEmpty()) {
                    JSONObject req = new JSONObject(body);
                    role = req.optString("parentRole", "ANNE");
                    pIp = req.optString("parentIp", remoteIp);
                }
                if (role == null || role.isEmpty()) role = "ANNE";
                if (pIp == null || pIp.isEmpty()) pIp = remoteIp;
                triggerDirectCallFromParent(role, pIp);
                responseJson = new JSONObject();
                responseJson.put("ok", true);
            } else if (path.startsWith("/parent_accepted_call")) {
                String pIp = parsedUri.getQueryParameter("ip");
                if ((pIp == null || pIp.isEmpty()) && !body.isEmpty()) {
                    JSONObject req = new JSONObject(body);
                    pIp = req.optString("parentIp", remoteIp);
                }
                if (pIp == null || pIp.isEmpty()) pIp = remoteIp;
                triggerParentAcceptedCall(pIp);
                responseJson = new JSONObject();
                responseJson.put("ok", true);
            } else if (path.startsWith("/save_veli_backup")) {
                if (!body.isEmpty()) {
                    BackupManager.saveMirroredVeliBackup(service, body);
                }
                responseJson = new JSONObject();
                responseJson.put("ok", true);
            } else if (path.startsWith("/get_veli_backup")) {
                String mirrored = BackupManager.getMirroredVeliBackup(service);
                if (mirrored != null && !mirrored.isEmpty()) {
                    responseJson = new JSONObject(mirrored);
                } else {
                    responseJson = new JSONObject();
                }
            } else if (path.startsWith("/grant_bonus_break")) {
                handleGrantBonusTenMinBreak();
                responseJson = new JSONObject();
                responseJson.put("ok", true);
            } else if (path.startsWith("/approve_break_phone")) {
                String appParam = parsedUri.getQueryParameter("approved");
                boolean approved = (appParam == null) || "1".equals(appParam) || "true".equalsIgnoreCase(appParam);
                handleBreakPhonePermissionResponse(approved);
                responseJson = new JSONObject();
                responseJson.put("ok", true);
                responseJson.put("approved", approved);
            } else if (path.startsWith("/set_phone_feature_policy")) {
                String allowParam = parsedUri.getQueryParameter("allow");
                boolean allow = "1".equals(allowParam) || "true".equalsIgnoreCase(allowParam);
                handleSetAlwaysAllowOtherFeatures(allow);
                responseJson = buildStatusJson();
                responseJson.put("ok", true);
            } else if (path.startsWith("/end_call")) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        VoiceCallManager.stopCall(service);
                        CallActivity.notifyCallEndedRemotely();
                        service.updateForegroundNotification();
                    }
                });
                responseJson = new JSONObject();
                responseJson.put("ok", true);
            } else {
                responseJson = buildStatusJson();
            }

            byte[] respBytes = responseJson.toString().getBytes("UTF-8");
            OutputStream out = client.getOutputStream();
            String headers = "HTTP/1.1 200 OK\r\n"
                    + "Content-Type: application/json; charset=utf-8\r\n"
                    + "Content-Length: " + respBytes.length + "\r\n"
                    + "Connection: close\r\n\r\n";
            out.write(headers.getBytes("UTF-8"));
            out.write(respBytes);
            out.flush();
            try {
                client.shutdownOutput();
            } catch (Exception ignored) {
            }
            client.close();
        } catch (Exception ignored) {
            try {
                client.close();
            } catch (Exception ignored2) {
            }
        }
    }

    private synchronized void triggerPraiseAnnouncement(final String role, final String customPraise) {
        long now = System.currentTimeMillis();
        if (now - lastPraiseTimeMs < 1500L) return;
        lastPraiseTimeMs = now;

        final String speech;
        if (customPraise != null && !customPraise.trim().isEmpty()) {
            speech = customPraise.trim();
        } else if ("BABA".equalsIgnoreCase(role)) {
            speech = "Babandan övgü aldın tebrikler! Aferin sana!";
        } else {
            speech = "Annenden övgü aldın tebrikler! Aferin sana!";
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                service.wakeScreenBriefly();
                service.announce(speech, true);
                Toast.makeText(service, "🎉 " + speech, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void triggerDirectCallFromParent(final String role, final String finalParentIp) {
        StudyDatabaseHelper.setPairedParentIp(service, role, finalParentIp);
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                service.wakeScreenBriefly();
                VoiceCallManager.startCall(service, finalParentIp);
                service.updateForegroundNotification();
                Intent callIntent = new Intent(service, CallActivity.class);
                callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                callIntent.putExtra("EXTRA_PARENT_ROLE", role);
                callIntent.putExtra("EXTRA_PARENT_IP", finalParentIp);
                callIntent.putExtra("EXTRA_DIRECT_CONNECTED", true);
                service.startActivity(callIntent);
            }
        });
    }

    private void triggerParentAcceptedCall(final String finalParentIp) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                VoiceCallManager.startCall(service, finalParentIp);
                service.updateForegroundNotification();
                CallActivity.notifyParentAccepted();
            }
        });
    }

    private JSONObject buildStatusJson() throws Exception {
        JSONObject obj = new JSONObject();
        StudyDatabaseHelper db = new StudyDatabaseHelper(service);
        String today = StudyDatabaseHelper.getTodayDateString();

        obj.put("childId", StudyDatabaseHelper.getChildDeviceId(service));
        obj.put("userName", StudyDatabaseHelper.getUserName(service));
        obj.put("gradeLevel", StudyDatabaseHelper.getGradeLevel(service));
        obj.put("ip", getLocalIpAddress(service));

        int phase = service.getCurrentPhase();
        boolean inEnt = TimerForegroundService.isInEntertainmentScreen();
        String activeGame = TimerForegroundService.getActiveGameName();
        int entRemSecs = TimerForegroundService.getEntertainmentRemainingSeconds();

        int reportedPhase = inEnt ? TimerForegroundService.PHASE_BREAK : phase;
        obj.put("phase", reportedPhase);
        obj.put("inEntertainment", inEnt);
        obj.put("activeGame", activeGame);

        String phaseText;
        if (inEnt) {
            if (!activeGame.isEmpty()) {
                phaseText = "☕ Molada • 🎮 Oyun: " + activeGame;
            } else {
                phaseText = "☕ Molada • 🎮 Eğlence Bölümünde";
            }
        } else if (phase == TimerForegroundService.PHASE_STUDY) {
            phaseText = "📚 Çalışıyor: " + service.getCurrentMode() + " - " + service.getCurrentSubject();
        } else if (phase == TimerForegroundService.PHASE_BREAK) {
            phaseText = "☕ 10 Dakikalık Molada";
        } else if (phase == TimerForegroundService.PHASE_READY_TO_START) {
            phaseText = "⏳ Hazır (Başlat Bekleniyor): " + service.getCurrentSubject();
        } else if (phase == TimerForegroundService.PHASE_POST_BREAK_PROMPT) {
            phaseText = "🔔 Mola Bitti (Devam Onayı Bekleniyor): " + service.getCurrentSubject();
        } else {
            phaseText = "🟢 Çevrimiçi (Beklemede)";
        }
        obj.put("phaseText", phaseText);
        obj.put("mode", inEnt ? StudyDatabaseHelper.MODE_GAME : service.getCurrentMode());
        obj.put("subject", (inEnt && !activeGame.isEmpty()) ? activeGame : service.getCurrentSubject());

        int effectiveRemSecs = service.getRemainingSeconds();
        if (inEnt) {
            effectiveRemSecs = (phase == TimerForegroundService.PHASE_BREAK)
                    ? Math.min(service.getRemainingSeconds(), entRemSecs)
                    : entRemSecs;
        }
        obj.put("remainingSeconds", effectiveRemSecs);
        obj.put("remainingFormatted", StudyDatabaseHelper.formatClock(effectiveRemSecs));
        obj.put("subjectElapsedSeconds", service.getSubjectElapsedSeconds());
        obj.put("subjectElapsedFormatted", StudyDatabaseHelper.formatDurationTr(service.getSubjectElapsedSeconds()));
        obj.put("todayTotalSeconds", db.getTotalSecondsForDate(today));
        obj.put("todayTotalFormatted", StudyDatabaseHelper.formatDurationTr(db.getTotalSecondsForDate(today)));
        obj.put("todaySessionCount", db.getStudySessionCountForDate(today));
        obj.put("allowOtherPhoneFeatures", StudyDatabaseHelper.isParentAlwaysAllowOtherFeatures(service));
        obj.put("oneTimeBreakPhoneGranted", StudyDatabaseHelper.isOneTimeBreakPhoneGranted(service));
        return obj;
    }

    private JSONObject buildFullReportJson() throws Exception {
        JSONObject obj = buildStatusJson();
        StudyDatabaseHelper db = new StudyDatabaseHelper(service);
        StudyDatabaseHelper.WeeklyStats stats = db.getWeeklyStats();

        JSONObject weekly = new JSONObject();
        weekly.put("homeworkCount", stats.totalHomeworkCount);
        weekly.put("testCount", stats.totalTestCount);
        weekly.put("bookCount", stats.totalBookCount);
        weekly.put("homeworkFormatted", StudyDatabaseHelper.formatDurationTr(stats.totalHomeworkSeconds));
        weekly.put("testFormatted", StudyDatabaseHelper.formatDurationTr(stats.totalTestSeconds));
        weekly.put("bookFormatted", StudyDatabaseHelper.formatDurationTr(stats.totalBookSeconds));
        weekly.put("totalFormatted", StudyDatabaseHelper.formatDurationTr(stats.getTotalSeconds()));
        obj.put("weeklyStats", weekly);

        JSONArray badges = new JSONArray();
        badges.put(makeBadge("🌟 İlk Adım Yıldızı (1+ Çalışma)", stats.getTotalSessionsCount() >= 1));
        badges.put(makeBadge("🐝 Çalışkan Arı Ödülü (3+ Çalışma)", stats.getTotalSessionsCount() >= 3));
        badges.put(makeBadge("🔥 Azimli Öğrenci Rozeti (7+ Çalışma)", stats.getTotalSessionsCount() >= 7));
        badges.put(makeBadge("🚀 Süper Maratoncu (12+ Çalışma)", stats.getTotalSessionsCount() >= 12));
        badges.put(makeBadge("📖 Kitap Kurdu Madalyası (1+ Kitap)", stats.totalBookCount >= 1));
        badges.put(makeBadge("📚 Kütüphane Kaşifi (3+ Kitap / 60+ dk)", stats.totalBookCount >= 3 || stats.totalBookSeconds >= 60 * 60));
        badges.put(makeBadge("✏️ Ödev Kahramanı (40+ dk Ödev)", stats.totalHomeworkSeconds >= 40 * 60));
        badges.put(makeBadge("🏅 Altın Defter Ödülü (120+ dk Ödev)", stats.totalHomeworkSeconds >= 120 * 60));
        badges.put(makeBadge("🎯 Süper Test Ustası (2+ Test)", stats.totalTestCount >= 2));
        badges.put(makeBadge("🧠 Soru Avcısı Kupası (5+ Test)", stats.totalTestCount >= 5));
        badges.put(makeBadge("📅 İstikrar Yıldızı (3+ Farklı Gün)", stats.activeDaysCount >= 3));
        badges.put(makeBadge("💎 Düzenli Şampiyon (5+ Farklı Gün)", stats.activeDaysCount >= 5));
        badges.put(makeBadge("🌈 Çok Yönlü Bilgin (4+ Farklı Ders)", stats.distinctSubjectsCount >= 4));
        badges.put(makeBadge("👑 Haftanın Büyük Şampiyonu (3+ Saat)", stats.getTotalSeconds() >= 180 * 60));
        obj.put("badges", badges);

        List<StudyDatabaseHelper.SessionRecord> recent = db.getRecentSessions(500);
        JSONArray calArr = new JSONArray();
        for (StudyDatabaseHelper.SessionRecord r : recent) {
            JSONObject item = new JSONObject();
            item.put("date", r.date);
            item.put("time", r.time);
            item.put("mode", r.mode);
            item.put("subject", r.subject);
            item.put("durationFormatted", StudyDatabaseHelper.formatDurationTr(r.durationSeconds));
            calArr.put(item);
        }
        obj.put("calendarRecords", calArr);
        return obj;
    }

    private JSONObject makeBadge(String title, boolean unlocked) throws Exception {
        JSONObject b = new JSONObject();
        b.put("title", title);
        b.put("unlocked", unlocked);
        return b;
    }

    private void handleGrantBonusTenMinBreak() {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                service.grantParentBonusBreak10Min();
            }
        });
    }

    private void handleBreakPhonePermissionResponse(final boolean approved) {
        StudyDatabaseHelper.setOneTimeBreakPhoneGranted(service, approved);
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                service.wakeScreenBriefly();
                if (approved) {
                    String msg = "Veli izni onaylandı. Mola süresince telefonun diğer özelliklerini kullanabilirsin";
                    service.announce(msg, false);
                    Toast.makeText(service, "✅ " + msg, Toast.LENGTH_LONG).show();
                } else {
                    String msg = "Telefonun diğer özelliklerini kullanma isteğin veli tarafından reddedildi";
                    service.announce(msg, false);
                    Toast.makeText(service, "❌ " + msg, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void handleSetAlwaysAllowOtherFeatures(final boolean allow) {
        StudyDatabaseHelper.setParentAlwaysAllowOtherFeatures(service, allow);
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (allow) {
                    Toast.makeText(service, "🔓 Veli ayarı: Telefonun diğer özelliklerini kullanma izni açıldı.", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(service, "🔒 Veli ayarı: Telefonun diğer özellikleri kilitlendi.", Toast.LENGTH_LONG).show();
                    if (!service.isBackgroundAllowedNow()) {
                        service.forceBringStudentAppToFront();
                    }
                }
            }
        });
    }

    public static void sendBreakPhonePermissionRequestToParents(final Context context) {
        StudyDatabaseHelper.setBreakPermissionPending(context, true);
        final String childId = StudyDatabaseHelper.getChildDeviceId(context);
        final String childName = StudyDatabaseHelper.getUserName(context);
        final String myIp = getLocalIpAddress(context);

        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean sentAny = false;
                String udpMsg = "CZ_BREAK_PHONE_REQ|" + childId + "|" + childName + "|" + myIp;
                try {
                    byte[] data = udpMsg.getBytes("UTF-8");
                    DatagramSocket ds = new DatagramSocket();
                    ds.setBroadcast(true);
                    for (String role : new String[]{"ANNE", "BABA"}) {
                        String pIp = StudyDatabaseHelper.getPairedParentIp(context, role);
                        if (pIp != null && !pIp.isEmpty()) {
                            ds.send(new DatagramPacket(data, data.length,
                                    InetAddress.getByName(pIp), DISCOVERY_UDP_PORT));
                            sentAny = true;
                        }
                    }
                    ds.send(new DatagramPacket(data, data.length,
                            InetAddress.getByName("255.255.255.255"), DISCOVERY_UDP_PORT));
                    ds.close();
                } catch (Exception ignored) {
                }

                for (String role : new String[]{"ANNE", "BABA"}) {
                    String pIp = StudyDatabaseHelper.getPairedParentIp(context, role);
                    if (pIp != null && !pIp.isEmpty()) {
                        try {
                            String q = "childId=" + java.net.URLEncoder.encode(childId, "UTF-8")
                                    + "&childName=" + java.net.URLEncoder.encode(childName, "UTF-8")
                                    + "&childIp=" + java.net.URLEncoder.encode(myIp, "UTF-8");
                            java.net.URL url = new java.net.URL("http://" + pIp + ":" + PARENT_HTTP_PORT + "/request_break_phone?" + q);
                            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                            conn.setRequestMethod("GET");
                            conn.setRequestProperty("Connection", "close");
                            conn.setConnectTimeout(1500);
                            conn.setReadTimeout(1500);
                            if (conn.getResponseCode() == 200) {
                                sentAny = true;
                            }
                            conn.disconnect();
                        } catch (Exception ignored) {
                        }
                    }
                }

                final boolean ok = sentAny;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        if (ok) {
                            Toast.makeText(context, "📩 Anne / Baba uygulamasına izin isteği gönderildi! Onay bekleniyor...", Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(context, "📩 Ağdaki veli cihazlarına izin isteği yayınlandı! Onay bekleniyor...", Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }
}
