package com.kaaerue.animealarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;
import org.json.JSONArray;
import org.json.JSONObject;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "AnimeAlarm:AlarmWakeLock"
            );
            wakeLock.acquire(15 * 1000L);
        }

        try {
            String alarmId = intent.getStringExtra("alarmId");
            String time = intent.getStringExtra("time");
            String label = intent.getStringExtra("label");
            String charName = intent.getStringExtra("charName");
            String charQuote = intent.getStringExtra("charQuote");
            boolean isSnooze = intent.getBooleanExtra("isSnooze", false);

            // Atur ulang alarm berikutnya jika berulang, atau matikan jika sekali jalan
            if (!isSnooze && alarmId != null) {
                JSONObject stored = AlarmStorageAndScheduler.findAlarmById(context, alarmId);
                if (stored != null && stored.optBoolean("enabled", false)) {
                    JSONArray days = stored.optJSONArray("days");
                    if (days != null && days.length() > 0) {
                        AlarmStorageAndScheduler.scheduleExactAlarm(context, stored);
                    } else {
                        AlarmStorageAndScheduler.setAlarmEnabled(context, alarmId, false);
                    }
                }
            }

            // Jalankan Foreground Service untuk memutar audio alarm di background
            Intent serviceIntent = new Intent(context, AlarmRingingService.class);
            serviceIntent.setAction(AlarmRingingService.ACTION_START);
            serviceIntent.putExtra("alarmId", alarmId);
            serviceIntent.putExtra("time", time);
            serviceIntent.putExtra("label", label);
            serviceIntent.putExtra("charName", charName);
            serviceIntent.putExtra("charQuote", charQuote);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }

            // Buka tampilan layar penuh saat alarm berbunyi
            Intent activityIntent = new Intent(context, AlarmRingingActivity.class);
            activityIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
            );
            activityIntent.putExtra("alarmId", alarmId);
            activityIntent.putExtra("time", time);
            activityIntent.putExtra("label", label);
            activityIntent.putExtra("charName", charName);
            activityIntent.putExtra("charQuote", charQuote);
            context.startActivity(activityIntent);
        } finally {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        }
    }
}
