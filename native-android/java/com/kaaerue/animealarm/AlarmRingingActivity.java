package com.kaaerue.animealarm;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;

public class AlarmRingingActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Nyalakan layar dan tampilkan di atas lockscreen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) {
                km.requestDismissKeyguard(this, null);
            }
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                            | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            );
        }

        renderFromIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        renderFromIntent(intent);
    }

    private void renderFromIntent(Intent intent) {
        String alarmId = intent != null ? intent.getStringExtra("alarmId") : null;
        String time = intent != null ? intent.getStringExtra("time") : null;
        String label = intent != null ? intent.getStringExtra("label") : null;
        String charName = intent != null ? intent.getStringExtra("charName") : null;
        String charQuote = intent != null ? intent.getStringExtra("charQuote") : null;

        if (alarmId == null) alarmId = "default";
        if (time == null) time = "00:00";
        if (label == null) label = "Alarm";
        if (charName == null) charName = "Assistant";
        if (charQuote == null) charQuote = "Waktunya bangun!";

        buildRingingUI(alarmId, time, label, charName, charQuote);
    }

    private void buildRingingUI(String alarmId, String time, String label, String charName, String charQuote) {
        int bgDark = Color.parseColor("#13111C");
        int surfaceColor = Color.parseColor("#1E1B2E");
        int accentPink = Color.parseColor("#FF6B9D");
        int textLight = Color.parseColor("#F4F2FF");
        int textMuted = Color.parseColor("#A6A0C2");
        int dangerRed = Color.parseColor("#FF4757");
        int btnSecondary = Color.parseColor("#28243D");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(bgDark);
        int pad = dp(24);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        int cardPad = dp(28);
        card.setPadding(cardPad, cardPad, cardPad, cardPad);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(surfaceColor);
        cardBg.setCornerRadius(dp(24));
        cardBg.setStroke(dp(2), accentPink);
        card.setBackground(cardBg);

        // Avatar karakter bulat
        ImageView avatarView = new ImageView(this);
        int avatarSize = dp(132);
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(avatarSize, avatarSize);
        avatarParams.bottomMargin = dp(14);
        avatarView.setLayoutParams(avatarParams);

        Bitmap avatarBmp = loadCircularAvatar(alarmId, avatarSize, accentPink);
        avatarView.setImageBitmap(avatarBmp);
        card.addView(avatarView);

        // Badge Nama Karakter
        TextView badgeView = new TextView(this);
        badgeView.setText(charName);
        badgeView.setTextColor(Color.parseColor("#111111"));
        badgeView.setTextSize(13f);
        badgeView.setTypeface(null, Typeface.BOLD);
        badgeView.setPadding(dp(14), dp(4), dp(14), dp(4));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(accentPink);
        badgeBg.setCornerRadius(dp(99));
        badgeView.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        badgeParams.bottomMargin = dp(10);
        badgeView.setLayoutParams(badgeParams);
        card.addView(badgeView);

        // Jam Alarm Besar
        TextView timeView = new TextView(this);
        timeView.setText(time);
        timeView.setTextColor(textLight);
        timeView.setTextSize(48f);
        timeView.setTypeface(null, Typeface.BOLD);
        timeView.setGravity(Gravity.CENTER);
        card.addView(timeView);

        // Label Alarm
        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextColor(textLight);
        labelView.setTextSize(20f);
        labelView.setTypeface(null, Typeface.BOLD);
        labelView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        labelParams.topMargin = dp(4);
        labelView.setLayoutParams(labelParams);
        card.addView(labelView);

        // Dialog Karakter
        TextView quoteView = new TextView(this);
        quoteView.setText("\"" + charQuote + "\"");
        quoteView.setTextColor(textMuted);
        quoteView.setTextSize(15f);
        quoteView.setTypeface(null, Typeface.ITALIC);
        quoteView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams quoteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        quoteParams.topMargin = dp(12);
        quoteParams.bottomMargin = dp(26);
        quoteView.setLayoutParams(quoteParams);
        card.addView(quoteView);

        // Tombol Snooze & Matikan
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.VERTICAL);
        btnRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        btnRow.setLayoutParams(rowParams);

        Button dismissBtn = new Button(this);
        dismissBtn.setText("Matikan Alarm");
        dismissBtn.setTextColor(Color.WHITE);
        dismissBtn.setTextSize(16f);
        dismissBtn.setTypeface(null, Typeface.BOLD);
        dismissBtn.setAllCaps(false);
        GradientDrawable dismissBg = new GradientDrawable();
        dismissBg.setColor(dangerRed);
        dismissBg.setCornerRadius(dp(14));
        dismissBtn.setBackground(dismissBg);
        LinearLayout.LayoutParams dismissParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52)
        );
        dismissParams.bottomMargin = dp(12);
        dismissBtn.setLayoutParams(dismissParams);
        dismissBtn.setOnClickListener(v -> {
            Intent stopIntent = new Intent(this, AlarmRingingService.class);
            stopIntent.setAction(AlarmRingingService.ACTION_DISMISS);
            startService(stopIntent);
            finish();
        });

        Button snoozeBtn = new Button(this);
        snoozeBtn.setText("Snooze (5 Menit)");
        snoozeBtn.setTextColor(textLight);
        snoozeBtn.setTextSize(15f);
        snoozeBtn.setTypeface(null, Typeface.BOLD);
        snoozeBtn.setAllCaps(false);
        GradientDrawable snoozeBg = new GradientDrawable();
        snoozeBg.setColor(btnSecondary);
        snoozeBg.setCornerRadius(dp(14));
        snoozeBtn.setBackground(snoozeBg);
        LinearLayout.LayoutParams snoozeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
        );
        snoozeBtn.setLayoutParams(snoozeParams);
        snoozeBtn.setOnClickListener(v -> {
            Intent snoozeIntent = new Intent(this, AlarmRingingService.class);
            snoozeIntent.setAction(AlarmRingingService.ACTION_SNOOZE);
            snoozeIntent.putExtra("alarmId", alarmId);
            snoozeIntent.putExtra("label", label);
            snoozeIntent.putExtra("charName", charName);
            snoozeIntent.putExtra("charQuote", charQuote);
            startService(snoozeIntent);
            finish();
        });

        btnRow.addView(dismissBtn);
        btnRow.addView(snoozeBtn);
        card.addView(btnRow);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        root.addView(card, cardParams);

        setContentView(root);
    }

    private Bitmap loadCircularAvatar(String alarmId, int sizePx, int borderColor) {
        Bitmap source = null;
        File imgFile = new File(new File(getFilesDir(), "alarms"), "img_" + alarmId);
        if (imgFile.exists() && imgFile.length() > 0) {
            source = BitmapFactory.decodeFile(imgFile.getAbsolutePath());
        }

        Bitmap output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float radius = sizePx / 2f;

        if (source != null) {
            Bitmap scaled = Bitmap.createScaledBitmap(source, sizePx, sizePx, true);
            canvas.drawCircle(radius, radius, radius - dp(3), paint);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            canvas.drawBitmap(scaled, new Rect(0, 0, sizePx, sizePx), new Rect(0, 0, sizePx, sizePx), paint);
            paint.setXfermode(null);
        } else {
            paint.setColor(Color.parseColor("#28243D"));
            canvas.drawCircle(radius, radius, radius - dp(3), paint);
            paint.setColor(borderColor);
            paint.setTextSize(sizePx * 0.42f);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("♪", radius, radius + (sizePx * 0.14f), paint);
        }

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(3));
        borderPaint.setColor(borderColor);
        canvas.drawCircle(radius, radius, radius - dp(2), borderPaint);

        return output;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
