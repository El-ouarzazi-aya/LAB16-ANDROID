package com.example.servicechronometrejava;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {

    private TextView      tvDisplay;
    private TextView      tvStatus;
    private Button        btnAction;
    private Button        btnReset;
    private View          ringPulse;

    private ChronometreService service;
    private boolean            bound    = false;
    private boolean            paused   = false;

    private ValueAnimator pulseAnimator;

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName n, IBinder b) {
            ChronometreService.PulseBinder pb = (ChronometreService.PulseBinder) b;
            service = pb.getService();
            bound   = true;
            syncUiState();
        }
        @Override
        public void onServiceDisconnected(ComponentName n) {
            bound = false;
        }
    };

    private final BroadcastReceiver tickReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent i) {
            long ms = i.getLongExtra(ChronometreService.EXTRA_ELAPSED, 0);
            tvDisplay.setText(ChronometreService.formatMillis(ms));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        getWindow().setStatusBarColor(Color.parseColor("#0A0A0F"));
        getWindow().setNavigationBarColor(Color.parseColor("#0A0A0F"));

        tvDisplay = findViewById(R.id.tvDisplay);
        tvStatus  = findViewById(R.id.tvStatus);
        btnAction = findViewById(R.id.btnAction);
        btnReset  = findViewById(R.id.btnReset);
        ringPulse = findViewById(R.id.ringPulse);

        requestNotifPermission();
        setupPulseAnimation();

        btnAction.setOnClickListener(v -> handleActionButton());
        btnReset.setOnClickListener(v -> handleReset());
    }

    private void handleActionButton() {
        if (!bound) {
            // Premier démarrage
            launchService();
            paused = false;
            updateUiRunning();
        } else if (service.isRunning()) {
            // En cours → Pause
            sendServiceAction(ChronometreService.ACTION_PAUSE);
            paused = true;
            updateUiPaused();
        } else {
            // En pause → Reprendre
            sendServiceAction(ChronometreService.ACTION_RESUME);
            paused = false;
            updateUiRunning();
        }
    }

    private void handleReset() {
        if (bound) {
            unbindService(conn);
            bound = false;
        }
        sendServiceAction(ChronometreService.ACTION_STOP);
        paused = false;
        tvDisplay.setText("00:00.00");
        updateUiIdle();
    }

    private void launchService() {
        Intent intent = new Intent(this, ChronometreService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        bindService(intent, conn, Context.BIND_AUTO_CREATE);
    }

    private void sendServiceAction(String action) {
        Intent i = new Intent(this, ChronometreService.class);
        i.setAction(action);
        startService(i);
    }

    private void syncUiState() {
        if (service.isRunning()) {
            updateUiRunning();
        } else {
            tvDisplay.setText(ChronometreService.formatMillis(service.getElapsedMs()));
            updateUiPaused();
        }
    }

    private void updateUiRunning() {
        btnAction.setText("PAUSE");
        tvStatus.setText("EN COURS");
        tvStatus.setTextColor(Color.parseColor("#00FFD4"));
        startPulse();
        btnReset.setVisibility(View.VISIBLE);
    }

    private void updateUiPaused() {
        btnAction.setText("REPRENDRE");
        tvStatus.setText("PAUSE");
        tvStatus.setTextColor(Color.parseColor("#FFB830"));
        stopPulse();
        btnReset.setVisibility(View.VISIBLE);
    }

    private void updateUiIdle() {
        btnAction.setText("DÉMARRER");
        tvStatus.setText("PRÊT");
        tvStatus.setTextColor(Color.parseColor("#555577"));
        stopPulse();
        btnReset.setVisibility(View.GONE);
    }

    private void setupPulseAnimation() {
        pulseAnimator = ValueAnimator.ofFloat(1f, 1.18f, 1f);
        pulseAnimator.setDuration(1000);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        pulseAnimator.addUpdateListener(anim -> {
            float scale = (float) anim.getAnimatedValue();
            ringPulse.setScaleX(scale);
            ringPulse.setScaleY(scale);
            ringPulse.setAlpha(2f - scale);
        });
    }

    private void startPulse() {
        if (!pulseAnimator.isRunning()) pulseAnimator.start();
    }

    private void stopPulse() {
        pulseAnimator.cancel();
        ringPulse.setScaleX(1f);
        ringPulse.setScaleY(1f);
        ringPulse.setAlpha(0.4f);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(ChronometreService.BROADCAST_TICK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(tickReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(tickReceiver, f);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(tickReceiver);
    }

    @Override
    protected void onDestroy() {
        pulseAnimator.cancel();
        if (bound) unbindService(conn);
        super.onDestroy();
    }

    private void requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 99);
            }
        }
    }
}