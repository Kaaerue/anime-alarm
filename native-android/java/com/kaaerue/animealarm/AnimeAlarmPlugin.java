package com.kaaerue.animealarm;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

@CapacitorPlugin(name = "AnimeAlarm")
public class AnimeAlarmPlugin extends Plugin {

    @PluginMethod
    public void scheduleAlarm(PluginCall call) {
        try {
            Context ctx = getContext();
            String id = call.getString("id");
            String time = call.getString("time");
            String label = call.getString("label", "Alarm");
            String charName = call.getString("charName", "Assistant");
            String charQuote = call.getString("charQuote", "Waktunya bangun!");
            boolean enabled = call.getBoolean("enabled", true);
            JSArray daysJs = call.getArray("days", new JSArray());

            if (id == null || time == null) {
                call.reject("id dan time wajib diisi");
                return;
            }

            File mediaDir = new File(ctx.getFilesDir(), "alarms");
            if (!mediaDir.exists()) {
                mediaDir.mkdirs();
            }

            // Simpan file audio kustom jika ada base64 baru dari WebView
            String audioBase64 = call.getString("audioBase64");
            if (audioBase64 != null && !audioBase64.isEmpty()) {
                saveBase64ToFile(audioBase64, new File(mediaDir, "audio_" + id));
            }

            // Simpan file avatar kustom jika ada base64 baru dari WebView
            String imageBase64 = call.getString("imageBase64");
            if (imageBase64 != null && !imageBase64.isEmpty()) {
                saveBase64ToFile(imageBase64, new File(mediaDir, "img_" + id));
            }

            JSONArray daysJson = new JSONArray();
            for (int i = 0; i < daysJs.length(); i++) {
                daysJson.put(daysJs.getInt(i));
            }

            JSONObject alarmObj = new JSONObject();
            alarmObj.put("id", id);
            alarmObj.put("time", time);
            alarmObj.put("label", label);
            alarmObj.put("charName", charName);
            alarmObj.put("charQuote", charQuote);
            alarmObj.put("days", daysJson);
            alarmObj.put("enabled", enabled);

            AlarmStorageAndScheduler.upsertAlarm(ctx, alarmObj);

            if (enabled) {
                AlarmStorageAndScheduler.scheduleExactAlarm(ctx, alarmObj);
            } else {
                AlarmStorageAndScheduler.cancelExactAlarm(ctx, id);
            }

            JSObject ret = new JSObject();
            ret.put("success", true);
            ret.put("canExact", canScheduleExact(ctx));
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Gagal menjadwalkan alarm native: " + e.getMessage(), e);
        }
    }

    @PluginMethod
    public void cancelAlarm(PluginCall call) {
        try {
            String id = call.getString("id");
            if (id == null) {
                call.reject("id wajib diisi");
                return;
            }
            Context ctx = getContext();
            AlarmStorageAndScheduler.cancelExactAlarm(ctx, id);
            AlarmStorageAndScheduler.setAlarmEnabled(ctx, id, false);

            JSObject ret = new JSObject();
            ret.put("success", true);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Gagal membatalkan alarm: " + e.getMessage(), e);
        }
    }

    @PluginMethod
    public void deleteAlarm(PluginCall call) {
        try {
            String id = call.getString("id");
            if (id == null) {
                call.reject("id wajib diisi");
                return;
            }
            Context ctx = getContext();
            AlarmStorageAndScheduler.cancelExactAlarm(ctx, id);
            AlarmStorageAndScheduler.removeAlarm(ctx, id);

            File mediaDir = new File(ctx.getFilesDir(), "alarms");
            File audioFile = new File(mediaDir, "audio_" + id);
            File imgFile = new File(mediaDir, "img_" + id);
            if (audioFile.exists()) audioFile.delete();
            if (imgFile.exists()) imgFile.delete();

            JSObject ret = new JSObject();
            ret.put("success", true);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Gagal menghapus alarm: " + e.getMessage(), e);
        }
    }

    @PluginMethod
    public void syncState(PluginCall call) {
        try {
            Context ctx = getContext();
            JSONArray list = AlarmStorageAndScheduler.loadAlarms(ctx);
            JSArray jsList = new JSArray();
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.getJSONObject(i);
                JSObject jsItem = new JSObject();
                jsItem.put("id", item.optString("id"));
                jsItem.put("enabled", item.optBoolean("enabled", false));
                jsList.put(jsItem);
            }
            JSObject ret = new JSObject();
            ret.put("alarms", jsList);
            ret.put("canExact", canScheduleExact(ctx));
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Gagal sinkronisasi status native: " + e.getMessage(), e);
        }
    }

    @PluginMethod
    public void requestExactAlarmPermission(PluginCall call) {
        Context ctx = getContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                intent.setData(Uri.parse("package:" + ctx.getPackageName()));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(intent);
            }
        }
        JSObject ret = new JSObject();
        ret.put("canExact", canScheduleExact(ctx));
        call.resolve(ret);
    }

    private boolean canScheduleExact(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            return am != null && am.canScheduleExactAlarms();
        }
        return true;
    }

    private void saveBase64ToFile(String dataUrlOrBase64, File outFile) throws Exception {
        String pureBase64 = dataUrlOrBase64;
        int commaIndex = dataUrlOrBase64.indexOf(",");
        if (commaIndex != -1) {
            pureBase64 = dataUrlOrBase64.substring(commaIndex + 1);
        }
        byte[] decoded = Base64.decode(pureBase64, Base64.DEFAULT);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(decoded);
            fos.flush();
        }
    }
}
