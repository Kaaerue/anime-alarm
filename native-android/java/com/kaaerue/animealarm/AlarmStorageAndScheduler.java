package com.kaaerue.animealarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

public class AlarmStorageAndScheduler {
    private static final String STORE_FILE = "alarms_native.json";

    public static synchronized JSONArray loadAlarms(Context ctx) {
        try {
            File file = new File(ctx.getFilesDir(), STORE_FILE);
            if (!file.exists()) {
                return new JSONArray();
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
            }
            return new JSONArray(sb.toString());
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static synchronized void saveAlarms(Context ctx, JSONArray alarms) {
        try {
            File file = new File(ctx.getFilesDir(), STORE_FILE);
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(alarms.toString().getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
        } catch (Exception ignored) {
        }
    }

    public static synchronized void upsertAlarm(Context ctx, JSONObject alarmObj) {
        JSONArray list = loadAlarms(ctx);
        JSONArray updated = new JSONArray();
        String targetId = alarmObj.optString("id");
        boolean replaced = false;

        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null && targetId.equals(item.optString("id"))) {
                updated.put(alarmObj);
                replaced = true;
            } else if (item != null) {
                updated.put(item);
            }
        }
        if (!replaced) {
            updated.put(alarmObj);
        }
        saveAlarms(ctx, updated);
    }

    public static synchronized void setAlarmEnabled(Context ctx, String id, boolean enabled) {
        JSONArray list = loadAlarms(ctx);
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null && id.equals(item.optString("id"))) {
                try {
                    item.put("enabled", enabled);
                } catch (Exception ignored) {
                }
            }
        }
        saveAlarms(ctx, list);
    }

    public static synchronized void removeAlarm(Context ctx, String id) {
        JSONArray list = loadAlarms(ctx);
        JSONArray updated = new JSONArray();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null && !id.equals(item.optString("id"))) {
                updated.put(item);
            }
        }
        saveAlarms(ctx, updated);
    }

    public static synchronized JSONObject findAlarmById(Context ctx, String id) {
        JSONArray list = loadAlarms(ctx);
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null && id.equals(item.optString("id"))) {
                return item;
            }
        }
        return null;
    }

    public static void scheduleExactAlarm(Context ctx, JSONObject alarmObj) {
        String id = alarmObj.optString("id");
        String timeStr = alarmObj.optString("time", "07:00");
        JSONArray days = alarmObj.optJSONArray("days");

        long triggerAtMillis = computeNextTriggerMillis(timeStr, days);
        scheduleAtTimestamp(
                ctx,
                id,
                triggerAtMillis,
                alarmObj.optString("time", "07:00"),
                alarmObj.optString("label", "Alarm"),
                alarmObj.optString("charName", "Assistant"),
                alarmObj.optString("charQuote", "Waktunya bangun!"),
                false
        );
    }

    public static void scheduleSnooze(
            Context ctx,
            String baseAlarmId,
            String label,
            String charName,
            String charQuote,
            int minutes
    ) {
        long triggerAtMillis = System.currentTimeMillis() + (minutes * 60L * 1000L);
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(triggerAtMillis);
        String timeStr = String.format(
                Locale.US,
                "%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE)
        );

        scheduleAtTimestamp(
                ctx,
                baseAlarmId,
                triggerAtMillis,
                timeStr,
                label + " (Snooze)",
                charName,
                charQuote,
                true
        );
    }

    private static void scheduleAtTimestamp(
            Context ctx,
            String alarmId,
            long triggerAtMillis,
            String timeStr,
            String label,
            String charName,
            String charQuote,
            boolean isSnooze
    ) {
        AlarmManager alarmManager = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        Intent receiverIntent = new Intent(ctx, AlarmReceiver.class);
        receiverIntent.putExtra("alarmId", alarmId);
        receiverIntent.putExtra("time", timeStr);
        receiverIntent.putExtra("label", label);
        receiverIntent.putExtra("charName", charName);
        receiverIntent.putExtra("charQuote", charQuote);
        receiverIntent.putExtra("isSnooze", isSnooze);

        int reqCode = (isSnooze ? "snooze_" + alarmId : alarmId).hashCode();
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        PendingIntent pendingIntent = PendingIntent.getBroadcast(ctx, reqCode, receiverIntent, flags);

        Intent openAppIntent = new Intent(ctx, MainActivity.class);
        PendingIntent showIntent = PendingIntent.getActivity(ctx, reqCode + 1, openAppIntent, flags);

        boolean canExact = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            canExact = alarmManager.canScheduleExactAlarms();
        }

        if (canExact) {
            AlarmManager.AlarmClockInfo info = new AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent);
            alarmManager.setAlarmClock(info, pendingIntent);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
        }
    }

    public static void cancelExactAlarm(Context ctx, String alarmId) {
        AlarmManager alarmManager = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        Intent mainIntent = new Intent(ctx, AlarmReceiver.class);
        PendingIntent mainPending = PendingIntent.getBroadcast(ctx, alarmId.hashCode(), mainIntent, flags);
        alarmManager.cancel(mainPending);

        Intent snoozeIntent = new Intent(ctx, AlarmReceiver.class);
        PendingIntent snoozePending = PendingIntent.getBroadcast(ctx, ("snooze_" + alarmId).hashCode(), snoozeIntent, flags);
        alarmManager.cancel(snoozePending);
    }

    public static void rescheduleAll(Context ctx) {
        JSONArray list = loadAlarms(ctx);
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null && item.optBoolean("enabled", false)) {
                scheduleExactAlarm(ctx, item);
            }
        }
    }

    public static long computeNextTriggerMillis(String timeStr, JSONArray days) {
        String[] parts = timeStr.split(":");
        int hour = Integer.parseInt(parts[0]);
        int minute = Integer.parseInt(parts[1]);

        Calendar now = Calendar.getInstance();
        Calendar candidate = Calendar.getInstance();
        candidate.set(Calendar.HOUR_OF_DAY, hour);
        candidate.set(Calendar.MINUTE, minute);
        candidate.set(Calendar.SECOND, 0);
        candidate.set(Calendar.MILLISECOND, 0);

        // Jika tidak ada hari pengulangan (sekali jalan)
        if (days == null || days.length() == 0) {
            if (candidate.getTimeInMillis() <= now.getTimeInMillis()) {
                candidate.add(Calendar.DAY_OF_YEAR, 1);
            }
            return candidate.getTimeInMillis();
        }

        // JS getDay(): 0 = Minggu ... 6 = Sabtu
        // Calendar.DAY_OF_WEEK: 1 = Minggu ... 7 = Sabtu
        Set<Integer> allowedCalendarDays = new HashSet<>();
        for (int i = 0; i < days.length(); i++) {
            int jsDay = days.optInt(i, -1);
            if (jsDay >= 0 && jsDay <= 6) {
                allowedCalendarDays.add(jsDay + 1);
            }
        }

        if (allowedCalendarDays.isEmpty()) {
            if (candidate.getTimeInMillis() <= now.getTimeInMillis()) {
                candidate.add(Calendar.DAY_OF_YEAR, 1);
            }
            return candidate.getTimeInMillis();
        }

        for (int offset = 0; offset <= 7; offset++) {
            Calendar check = (Calendar) candidate.clone();
            check.add(Calendar.DAY_OF_YEAR, offset);
            int dow = check.get(Calendar.DAY_OF_WEEK);
            if (allowedCalendarDays.contains(dow) && check.getTimeInMillis() > now.getTimeInMillis()) {
                return check.getTimeInMillis();
            }
        }

        candidate.add(Calendar.DAY_OF_YEAR, 1);
        return candidate.getTimeInMillis();
    }
}
