package com.vivossl.connect.vpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.TrafficStats;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.Process;

import androidx.core.app.NotificationCompat;

import com.vivossl.connect.R;
import com.vivossl.connect.data.HistoryManager;
import com.vivossl.connect.data.ProfileStore;
import com.vivossl.connect.model.HistoryEntry;
import com.vivossl.connect.model.ServerProfile;
import com.vivossl.connect.ui.MainActivity;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

public class VivoVpnService extends VpnService {
    public static final String ACTION_CONNECT = "com.vivossl.connect.ACTION_CONNECT";
    public static final String ACTION_DISCONNECT = "com.vivossl.connect.ACTION_DISCONNECT";

    public static final String BROADCAST_STATE = "com.vivossl.connect.STATE";
    public static final String BROADCAST_LOG = "com.vivossl.connect.LOG";
    public static final String BROADCAST_STATS = "com.vivossl.connect.STATS";

    public static final String EXTRA_STATE = "state";
    public static final String EXTRA_MESSAGE = "message";
    public static final String EXTRA_RX_SPEED = "rx_speed";
    public static final String EXTRA_TX_SPEED = "tx_speed";
    public static final String EXTRA_RX_TOTAL = "rx_total";
    public static final String EXTRA_TX_TOTAL = "tx_total";

    public static final String STATE_DISCONNECTED = "DISCONNECTED";
    public static final String STATE_CONNECTING = "CONNECTING";
    public static final String STATE_CONNECTED = "CONNECTED";
    public static final String STATE_ERROR = "ERROR";

    private static final String CHANNEL_ID = "vivo_ssl_vpn_channel";
    private static final int NOTIFICATION_ID = 1001;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private ParcelFileDescriptor tunInterface;
    private TunnelConnector connector;
    private Thread workerThread;
    private Thread statsThread;
    private ServerProfile activeProfile;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            return START_NOT_STICKY;
        }
        String action = intent.getAction();
        if (ACTION_DISCONNECT.equals(action)) {
            disconnect("Desconectado pelo usuario.");
            return START_NOT_STICKY;
        }
        if (ACTION_CONNECT.equals(action)) {
            startForegroundNotification("Conectando...");
            startConnection();
        }
        return START_STICKY;
    }

    private void startConnection() {
        if (running.getAndSet(true)) {
            emitLog("Ja existe uma conexao em andamento.");
            return;
        }

        activeProfile = new ProfileStore(this).getActiveOrFirst();
        emitState(STATE_CONNECTING, "Iniciando tunel para " + activeProfile.getEffectiveHost());
        emitLog("Perfil selecionado: " + activeProfile.name + " [" + activeProfile.mode + "]");

        workerThread = new Thread(() -> {
            long startedAt = System.currentTimeMillis();
            try {
                connector = new TunnelConnector(this, this::emitLog);
                connector.connect(activeProfile);

                emitLog("Configurando interface Android VpnService (TUN)...");
                String dns1 = (activeProfile.primaryDns != null && !activeProfile.primaryDns.trim().isEmpty())
                        ? activeProfile.primaryDns.trim() : "8.8.8.8";
                String dns2 = (activeProfile.secondaryDns != null && !activeProfile.secondaryDns.trim().isEmpty())
                        ? activeProfile.secondaryDns.trim() : "8.8.4.4";

                Builder builder = new Builder()
                        .setSession("VIVO SSL CONNECT")
                        .setMtu(1500)
                        .addAddress("10.8.0.2", 32)
                        .addRoute("0.0.0.0", 0)
                        .addDnsServer(dns1)
                        .addDnsServer(dns2)
                        .addDisallowedApplication(getPackageName());

                tunInterface = builder.establish();
                if (tunInterface == null) {
                    throw new IOException("Permissao VPN negada ou interface TUN indisponivel.");
                }

                long elapsed = System.currentTimeMillis() - startedAt;
                emitState(STATE_CONNECTED, "Conectado a " + activeProfile.getEffectiveHost() + ":" + activeProfile.getEffectivePort());
                emitLog("Interface TUN estabelecida em " + elapsed + " ms.");
                emitLog("Nota: para roteamento completo L3 IP->SOCKS5, integre hev-socks5-tunnel (NDK) neste modulo.");
                updateNotification("Conectado · " + activeProfile.name);

                new HistoryManager(this).add(
                        HistoryEntry.create(activeProfile, "CONNECT", true, "Tunel e TUN ativos", elapsed, 0, 0)
                );

                startStatsLoop();

                while (running.get()) {
                    Thread.sleep(500);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                String err = e.getClass().getSimpleName() + ": " + e.getMessage();
                emitLog("Erro: " + err);
                emitState(STATE_ERROR, err);
                new HistoryManager(this).add(
                        HistoryEntry.create(activeProfile, "CONNECT", false, err, -1, 0, 0)
                );
                cleanup();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }, "vivo-vpn-worker");
        workerThread.start();
    }

    private void startStatsLoop() {
        final int uid = Process.myUid();
        final long baseRx = Math.max(0, TrafficStats.getUidRxBytes(uid));
        final long baseTx = Math.max(0, TrafficStats.getUidTxBytes(uid));
        statsThread = new Thread(() -> {
            long prevRx = baseRx;
            long prevTx = baseTx;
            while (running.get()) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    break;
                }
                long curRx = Math.max(baseRx, TrafficStats.getUidRxBytes(uid));
                long curTx = Math.max(baseTx, TrafficStats.getUidTxBytes(uid));
                long rxSpeed = Math.max(0, curRx - prevRx);
                long txSpeed = Math.max(0, curTx - prevTx);
                long totalRx = (curRx - baseRx) + (connector != null ? connector.bytesIn.get() : 0);
                long totalTx = (curTx - baseTx) + (connector != null ? connector.bytesOut.get() : 0);
                prevRx = curRx;
                prevTx = curTx;

                Intent stats = new Intent(BROADCAST_STATS);
                stats.setPackage(getPackageName());
                stats.putExtra(EXTRA_RX_SPEED, rxSpeed);
                stats.putExtra(EXTRA_TX_SPEED, txSpeed);
                stats.putExtra(EXTRA_RX_TOTAL, totalRx);
                stats.putExtra(EXTRA_TX_TOTAL, totalTx);
                sendBroadcast(stats);
            }
        }, "vivo-vpn-stats");
        statsThread.setDaemon(true);
        statsThread.start();
    }

    private void disconnect(String reason) {
        long rx = connector != null ? connector.bytesIn.get() : 0;
        long tx = connector != null ? connector.bytesOut.get() : 0;
        cleanup();
        if (activeProfile != null) {
            new HistoryManager(this).add(
                    HistoryEntry.create(activeProfile, "DISCONNECT", true, reason, -1, rx, tx)
            );
        }
        emitLog(reason);
        emitState(STATE_DISCONNECTED, reason);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void cleanup() {
        running.set(false);
        if (statsThread != null) statsThread.interrupt();
        if (workerThread != null) workerThread.interrupt();
        if (connector != null) {
            connector.close();
            connector = null;
        }
        if (tunInterface != null) {
            try { tunInterface.close(); } catch (IOException ignored) {}
            tunInterface = null;
        }
    }

    private void emitState(String state, String message) {
        Intent i = new Intent(BROADCAST_STATE);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_STATE, state);
        i.putExtra(EXTRA_MESSAGE, message);
        sendBroadcast(i);
    }

    private void emitLog(String message) {
        Intent i = new Intent(BROADCAST_LOG);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_MESSAGE, message);
        sendBroadcast(i);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Status da VPN",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Notificacao persistente da conexao VIVO SSL CONNECT");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startForegroundNotification(String statusText) {
        Notification notification = buildNotification(statusText);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void updateNotification(String statusText) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(statusText));
        }
    }

    private Notification buildNotification(String statusText) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingOpen = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
        Intent stopIntent = new Intent(this, VivoVpnService.class).setAction(ACTION_DISCONNECT);
        PendingIntent pendingStop = PendingIntent.getService(
                this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(statusText)
                .setOngoing(true)
                .setContentIntent(pendingOpen)
                .addAction(0, "Desconectar", pendingStop)
                .build();
    }

    @Override
    public void onRevoke() {
        disconnect("Permissao VPN revogada pelo sistema.");
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        cleanup();
        super.onDestroy();
    }
}
