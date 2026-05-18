package com.example.servicechronometrejava;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.Timer;
import java.util.TimerTask;

public class ChronometreService extends Service {

    public static final String ACTION_STOP        = "ACTION_STOP";
    public static final String ACTION_PAUSE       = "ACTION_PAUSE";
    public static final String ACTION_RESUME      = "ACTION_RESUME";
    public static final String BROADCAST_TICK     = "CHRONO_TICK";
    public static final String EXTRA_ELAPSED      = "ELAPSED_MS";

    private static final int   NOTIF_ID           = 2024;
    private static final String CHANNEL_ID        = "pulse_channel";

    private final IBinder localBinder = new PulseBinder();

    private Timer     tickTimer;
    private long      startTimeMs   = 0;
    private long      accumulatedMs = 0;
    private boolean   running       = false;
    private NotificationManager notifManager;

    public class PulseBinder extends Binder {
        public ChronometreService getService() {
            return ChronometreService.this;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        notifManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        buildNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_STICKY;

        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            haltEverything();
            return START_NOT_STICKY;
        }
        if (ACTION_PAUSE.equals(action)) {
            pauseTimer();
            return START_STICKY;
        }
        if (ACTION_RESUME.equals(action)) {
            resumeTimer();
            return START_STICKY;
        }

        // Démarrage initial
        if (!running) {
            accumulatedMs = 0;
            startTimeMs   = System.currentTimeMillis();
            running       = true;
            startForeground(NOTIF_ID, buildNotification(0));
            launchTicker();
        }
        return START_STICKY;
    }

    private void launchTicker() {
        tickTimer = new Timer("PulseTicker", true);
        tickTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                long elapsed = accumulatedMs + (System.currentTimeMillis() - startTimeMs);
                refreshNotification(elapsed);
                broadcastTick(elapsed);
            }
        }, 0L, 100L); // 100ms pour fluidité
    }

    private void pauseTimer() {
        if (running) {
            accumulatedMs += System.currentTimeMillis() - startTimeMs;
            running = false;
            if (tickTimer != null) {
                tickTimer.cancel();
                tickTimer = null;
            }
        }
    }

    private void resumeTimer() {
        if (!running) {
            startTimeMs = System.currentTimeMillis();
            running     = true;
            launchTicker();
        }
    }

    private void haltEverything() {
        if (tickTimer != null) {
            tickTimer.cancel();
            tickTimer = null;
        }
        running       = false;
        accumulatedMs = 0;
        stopForeground(true);
        stopSelf();
    }

    private void broadcastTick(long elapsedMs) {
        Intent i = new Intent(BROADCAST_TICK);
        i.putExtra(EXTRA_ELAPSED, elapsedMs);
        sendBroadcast(i);
    }

    private void buildNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Pulse Chrono", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Chronomètre actif en arrière-plan");
            notifManager.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification(long elapsedMs) {
        Intent stopIntent = new Intent(this, ChronometreService.class);
        stopIntent.setAction(ACTION_STOP);
        int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent stopPi = PendingIntent.getService(this, 0, stopIntent, flags);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("⏱ PULSE — en cours")
                .setContentText(formatMillis(elapsedMs))
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(android.R.drawable.ic_media_pause, "Arrêter", stopPi)
                .build();
    }

    private void refreshNotification(long elapsedMs) {
        notifManager.notify(NOTIF_ID, buildNotification(elapsedMs));
    }

    public static String formatMillis(long ms) {
        long centis = (ms % 1000) / 10;
        long secs   = (ms / 1000) % 60;
        long mins   = (ms / 60000) % 60;
        long hrs    = ms / 3600000;
        if (hrs > 0) {
            return String.format("%02d:%02d:%02d.%02d", hrs, mins, secs, centis);
        }
        return String.format("%02d:%02d.%02d", mins, secs, centis);
    }

    public long getElapsedMs() {
        if (!running) return accumulatedMs;
        return accumulatedMs + (System.currentTimeMillis() - startTimeMs);
    }

    public boolean isRunning() {
        return running;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return localBinder;
    }

    @Override
    public void onDestroy() {
        if (tickTimer != null) tickTimer.cancel();
        stopForeground(true);
        super.onDestroy();
    }
}