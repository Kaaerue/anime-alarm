package com.kaaerue.animealarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import androidx.core.app.NotificationCompat;
import java.io.File;

public class AlarmRingingService extends Service {
    public static final String ACTION_START = "com.kaaerue.animealarm.ACTION_START";
    public static final String ACTION_DISMISS = "com.kaaerue.animealarm.ACTION_DISMISS";
    public static final String ACTION_SNOOZE = "com.kaaerue.animealarm.ACTION_SNOOZE";

    private static final String CHANNEL_ID = "anime_alarm_ringing_channel";
    private static final int NOTIFICATION_ID = 4201;

    private MediaPlayer mediaPlayer;
    private Vibrator vibrator;

    private String currentAlarmId = "";
    private String currentLabel = "Alarm";
    private String currentCharName = "Assistant";
    private String currentCharQuote = "Waktunya bangun!";

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            return START_NOT_STICKY;
        }

        String action = intent.getAction();
        if (ACTION_DISMISS.equals(action)) {
            stopAlarmAndSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_SNOOZE.equals(action)) {
            String snoozeId = intent.getStringExtra("alarmId");
            String snoozeLabel = intent.getStringExtra("label");
            String snoozeCharName = intent.getStringExtra("charName");
            String snoozeCharQuote = intent.getStringExtra("charQuote");

            AlarmStorageAndScheduler.scheduleSnooze(
                    this,
                    snoozeId != null ? snoozeId : currentAlarmId,
                    snoozeLabel != null ? snoozeLabel : currentLabel,
                    snoozeCharName != null ? snoozeCharName : currentCharName,
                    snoozeCharQuote != null ? snoozeCharQuote : currentCharQuote,
                    5
            );
            stopAlarmAndSelf();
            return START_NOT_STICKY;
        }

        currentAlarmId = intent.getStringExtra("alarmId");
        String time = intent.getStringExtra("time");
        currentLabel = intent.getStringExtra("label");
        currentCharName = intent.getStringExtra("charName");
        currentCharQuote = intent.getStringExtra("charQuote");

        if (currentAlarmId == null) currentAlarmId = "default";
        if (time == null) time = "00:00";
        if (currentLabel == null) currentLabel = "Alarm";
        if (currentCharName == null) currentCharName = "Assistant";
        if (currentCharQuote == null) currentCharQuote = "Waktunya bangun!";

        Notification notification = buildNotification(time, currentLabel, currentCharName, currentCharQuote);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        startAudioPlayback(currentAlarmId);
        startVibration();

        return START_STICKY;
    }

    private Notification buildNotification(String time, String label, String charName, String charQuote) {
        createNotificationChannel();

        int immutableFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0;

        Intent fullScreenIntent = new Intent(this, AlarmRingingActivity.class);
        fullScreenIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        fullScreenIntent.putExtra("alarmId", currentAlarmId);
        fullScreenIntent.putExtra("time", time);
        fullScreenIntent.putExtra("label", label);
        fullScreenIntent.putExtra("charName", charName);
        fullScreenIntent.putExtra("charQuote", charQuote);

        PendingIntent fullScreenPending = PendingIntent.getActivity(
                this,
                101,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag
        );

        Intent dismissIntent = new Intent(this, AlarmRingingService.class);
        dismissIntent.setAction(ACTION_DISMISS);
        PendingIntent dismissPending = PendingIntent.getService(
                this,
                102,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag
        );

        Intent snoozeIntent = new Intent(this, AlarmRingingService.class);
        snoozeIntent.setAction(ACTION_SNOOZE);
        snoozeIntent.putExtra("alarmId", currentAlarmId);
        snoozeIntent.putExtra("label", label);
        snoozeIntent.putExtra("charName", charName);
        snoozeIntent.putExtra("charQuote", charQuote);
        PendingIntent snoozePending = PendingIntent.getService(
                this,
                103,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(time + " • " + charName)
                .setContentText(label + " — \"" + charQuote + "\"")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setFullScreenIntent(fullScreenPending, true)
                .addAction(android.R.drawable.ic_menu_recent_history, "Snooze 5m", snoozePending)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Matikan", dismissPending)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Anime Alarm Alert",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Notifikasi layar penuh saat alarm anime berbunyi");
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            channel.setSound(null, null);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    private void startAudioPlayback(String alarmId) {
        stopAudioPlayback();
        try {
            mediaPlayer = new MediaPlayer();
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            mediaPlayer.setAudioAttributes(attrs);

            File customAudio = new File(new File(getFilesDir(), "alarms"), "audio_" + alarmId);
            if (customAudio.exists() && customAudio.length() > 0) {
                mediaPlayer.setDataSource(customAudio.getAbsolutePath());
            } else {
                Uri defaultAlarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (defaultAlarmUri == null) {
                    defaultAlarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                }
                mediaPlayer.setDataSource(this, defaultAlarmUri);
            }

            mediaPlayer.setLooping(true);
            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void stopAudioPlayback() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }

    private void startVibration() {
        long[] pattern = new long[]{0, 600, 400, 600};
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (vm != null) {
                vibrator = vm.getDefaultVibrator();
            }
        } else {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        }

        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
            } else {
                vibrator.vibrate(pattern, 0);
            }
        }
    }

    private void stopVibration() {
        if (vibrator != null) {
            try {
                vibrator.cancel();
            } catch (Exception ignored) {
            }
        }
    }

    private void stopAlarmAndSelf() {
        stopAudioPlayback();
        stopVibration();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopAudioPlayback();
        stopVibration();
        super.onDestroy();
    }
}
