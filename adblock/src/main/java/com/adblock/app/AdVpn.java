package com.adblock.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.service.quicksettings.TileService;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * VPN lokal yang hanya menangkap lalu lintas DNS. Domain iklan dijawab 0.0.0.0,
 * selebihnya diteruskan ke server DNS asli. Lalu lintas lain tidak melewati VPN.
 */
public class AdVpn extends VpnService {
    static final String ACTION_STOP = "STOP", ACTION_RESTART = "RESTART";
    private static final String DNS = "10.111.222.2", CLIENT = "10.111.222.1";
    private static final byte[] DNS_BYTES = {10, 111, (byte) 222, 2};

    static volatile boolean running;
    static final AtomicLong total = new AtomicLong(), blocked = new AtomicLong();
    static final ConcurrentLinkedDeque<String> recent = new ConcurrentLinkedDeque<>();

    private ParcelFileDescriptor tun;
    private Thread worker;
    private volatile boolean stop;
    private ExecutorService pool;
    private FileOutputStream out;

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        String a = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(a)) {
            Cfg.p(this).edit().putBoolean("want", false).apply();
            stopVpn();
            return START_NOT_STICKY;
        }
        foreground();
        if (ACTION_RESTART.equals(a)) stopTunnel();
        startVpn();
        return START_STICKY;
    }

    private void foreground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("vpn", "Pemblokir iklan", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stopIntent = PendingIntent.getService(this, 1,
                new Intent(this, AdVpn.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "vpn")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Pemblokir iklan aktif")
                .setContentText(blocked.get() + " permintaan iklan diblokir")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Matikan", stopIntent).build())
                .setOnlyAlertOnce(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    private void startVpn() {
        if (running) return;
        Builder b = new Builder().setSession("Blok Iklan")
                .addAddress(CLIENT, 24)
                .addDnsServer(DNS)
                .addRoute(DNS, 32)
                .setMtu(1500);
        if ("selected".equals(Cfg.p(this).getString("mode", "all"))) {
            Set<String> apps = Cfg.p(this).getStringSet("apps", new java.util.HashSet<>());
            for (String pkg : apps) {
                try {
                    b.addAllowedApplication(pkg);
                } catch (Exception ignored) {
                    // aplikasi sudah dihapus
                }
            }
        }
        try {
            tun = b.establish();
        } catch (Exception e) {
            tun = null;
        }
        if (tun == null) {
            running = false;
            stopSelf();
            return;
        }
        Cfg.p(this).edit().putBoolean("want", true).apply();
        stop = false;
        running = true;
        pool = Executors.newFixedThreadPool(6);
        out = new FileOutputStream(tun.getFileDescriptor());
        worker = new Thread(this::loop, "dns-loop");
        worker.start();
        tile();
    }

    private void loop() {
        if (!Blocklist.loaded()) Blocklist.reload(this);
        FileInputStream in = new FileInputStream(tun.getFileDescriptor());
        byte[] buf = new byte[32767];
        long lastNote = System.currentTimeMillis();
        while (!stop) {
            int n;
            try {
                n = in.read(buf);
            } catch (IOException e) {
                break;
            }
            if (n <= 0) {
                try { Thread.sleep(5); } catch (InterruptedException ie) { break; }
                continue;
            }
            handle(buf, n);
            long now = System.currentTimeMillis();
            if (now - lastNote > 30000) {
                lastNote = now;
                try { foreground(); } catch (Exception ignored) { /* layanan berhenti */ }
            }
        }
    }

    private void handle(byte[] buf, int n) {
        if (n < 28 || (buf[0] >> 4) != 4) return;
        int ihl = (buf[0] & 0x0F) * 4;
        if (buf[9] != 17 || n < ihl + 8) return;
        for (int i = 0; i < 4; i++) if (buf[16 + i] != DNS_BYTES[i]) return;
        int srcPort = ((buf[ihl] & 0xFF) << 8) | (buf[ihl + 1] & 0xFF);
        int dstPort = ((buf[ihl + 2] & 0xFF) << 8) | (buf[ihl + 3] & 0xFF);
        if (dstPort != 53) return;
        int udpLen = ((buf[ihl + 4] & 0xFF) << 8) | (buf[ihl + 5] & 0xFF);
        int qlen = Math.min(udpLen - 8, n - ihl - 8);
        if (qlen < 12) return;
        final byte[] q = Arrays.copyOfRange(buf, ihl + 8, ihl + 8 + qlen);
        final byte[] clientIp = Arrays.copyOfRange(buf, 12, 16);
        final int port = srcPort;
        try {
            pool.execute(() -> answer(q, clientIp, port));
        } catch (Exception ignored) {
            // layanan sedang berhenti
        }
    }

    private void answer(byte[] q, byte[] clientIp, int clientPort) {
        try {
            total.incrementAndGet();
            byte[] reply = null;
            int qd = ((q[4] & 0xFF) << 8) | (q[5] & 0xFF);
            if (qd == 1) {
                StringBuilder name = new StringBuilder();
                int o = 12;
                while (o < q.length && q[o] != 0) {
                    int l = q[o] & 0xFF;
                    if (l >= 0xC0 || o + 1 + l > q.length) { o = -1; break; }
                    if (name.length() > 0) name.append('.');
                    name.append(new String(q, o + 1, l, java.nio.charset.StandardCharsets.ISO_8859_1));
                    o += 1 + l;
                }
                if (o > 0 && o + 5 <= q.length) {
                    int qtype = ((q[o + 1] & 0xFF) << 8) | (q[o + 2] & 0xFF);
                    String host = name.toString();
                    if (Blocklist.isBlocked(host)) {
                        reply = blockedReply(q, o + 5, qtype);
                        long b = blocked.incrementAndGet();
                        recent.addFirst(host);
                        while (recent.size() > 30) recent.pollLast();
                        if (b % 25 == 0) Cfg.p(this).edit().putLong("blockedAll", Cfg.p(this).getLong("blockedAll", 0) + 25).apply();
                    }
                }
            }
            if (reply == null) reply = forward(q);
            if (reply != null) send(reply, clientIp, clientPort);
        } catch (Exception ignored) {
            // satu permintaan gagal tidak boleh mematikan yang lain
        }
    }

    /** Balasan DNS: A = 0.0.0.0, AAAA = ::, jenis lain dijawab kosong. */
    private static byte[] blockedReply(byte[] q, int qEnd, int qtype) {
        boolean ans = qtype == 1 || qtype == 28;
        int rdlen = qtype == 1 ? 4 : 16;
        byte[] r = new byte[qEnd + (ans ? 12 + rdlen : 0)];
        System.arraycopy(q, 0, r, 0, qEnd);
        r[2] = (byte) (0x80 | (q[2] & 0x79));
        r[3] = (byte) 0x80;
        r[6] = 0;
        r[7] = (byte) (ans ? 1 : 0);
        r[8] = r[9] = r[10] = r[11] = 0;
        if (ans) {
            int o = qEnd;
            r[o++] = (byte) 0xC0;
            r[o++] = 0x0C;
            r[o++] = 0;
            r[o++] = (byte) qtype;
            r[o++] = 0;
            r[o++] = 1;
            r[o++] = 0;
            r[o++] = 0;
            r[o++] = 0;
            r[o++] = 60;
            r[o++] = 0;
            r[o] = (byte) rdlen;
        }
        return r;
    }

    private byte[] forward(byte[] q) {
        int idx = Math.min(Cfg.p(this).getInt("dns", 0), Cfg.DNS.length - 1);
        for (int i = 1; i <= 2; i++) {
            try (DatagramSocket s = new DatagramSocket()) {
                protect(s);
                s.setSoTimeout(3000);
                s.send(new DatagramPacket(q, q.length, InetAddress.getByName(Cfg.DNS[idx][i]), 53));
                byte[] rb = new byte[4096];
                DatagramPacket p = new DatagramPacket(rb, rb.length);
                s.receive(p);
                return Arrays.copyOf(rb, p.getLength());
            } catch (Exception ignored) {
                // coba server berikutnya
            }
        }
        return null;
    }

    private void send(byte[] payload, byte[] clientIp, int clientPort) throws IOException {
        int len = 28 + payload.length;
        byte[] p = new byte[len];
        p[0] = 0x45;
        p[2] = (byte) (len >> 8);
        p[3] = (byte) len;
        p[8] = 64;
        p[9] = 17;
        System.arraycopy(DNS_BYTES, 0, p, 12, 4);
        System.arraycopy(clientIp, 0, p, 16, 4);
        int sum = 0;
        for (int i = 0; i < 20; i += 2) sum += ((p[i] & 0xFF) << 8) | (p[i + 1] & 0xFF);
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        sum = ~sum & 0xFFFF;
        p[10] = (byte) (sum >> 8);
        p[11] = (byte) sum;
        p[20] = 0;
        p[21] = 53;
        p[22] = (byte) (clientPort >> 8);
        p[23] = (byte) clientPort;
        int ul = 8 + payload.length;
        p[24] = (byte) (ul >> 8);
        p[25] = (byte) ul;
        System.arraycopy(payload, 0, p, 28, payload.length);
        synchronized (this) {
            if (out != null) out.write(p);
        }
    }

    private void stopTunnel() {
        stop = true;
        running = false;
        try {
            if (tun != null) tun.close();
        } catch (IOException ignored) {
            // sudah tertutup
        }
        tun = null;
        out = null;
        if (pool != null) pool.shutdownNow();
    }

    private void stopVpn() {
        stopTunnel();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        tile();
    }

    private void tile() {
        try {
            TileService.requestListeningState(this, new ComponentName(this, AdTile.class));
        } catch (Exception ignored) {
            // tile belum dipasang
        }
    }

    @Override public void onRevoke() {
        Cfg.p(this).edit().putBoolean("want", false).apply();
        stopVpn();
    }

    @Override public void onDestroy() {
        stopTunnel();
        tile();
        super.onDestroy();
    }
}
