package com.rafiq.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * خدمة أمامية: بتخلي رفيق جاهز في الخلفية (إشعار دائم) وبتشيل البالونة العايمة لو مفعّلة.
 * مفيش أي استماع للميكروفون هنا — الاستماع بيبدأ بس من شاشة رفيق.
 */
public class RafiqService extends Service {

    public static final String ACTION_START = "com.rafiq.app.START";
    public static final String ACTION_STOP = "com.rafiq.app.STOP";
    public static final String ACTION_BUBBLE_ON = "com.rafiq.app.BUBBLE_ON";
    public static final String ACTION_BUBBLE_OFF = "com.rafiq.app.BUBBLE_OFF";

    private static final String CHANNEL = "rafiq_bg";
    private static final int NOTIF_ID = 1001;

    public static volatile boolean running = false;

    private WindowManager wm;
    private View bubble;
    private WindowManager.LayoutParams bubbleParams;

    public static void start(Context c, boolean withBubble) {
        Intent i = new Intent(c, RafiqService.class);
        i.setAction(withBubble ? ACTION_BUBBLE_ON : ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    public static void stop(Context c) {
        Intent i = new Intent(c, RafiqService.class);
        i.setAction(ACTION_STOP);
        try {
            c.startService(i);
        } catch (Exception ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : (intent.getAction() == null ? ACTION_START : intent.getAction());
        if (ACTION_STOP.equals(action)) {
            removeBubble();
            Prefs p = new Prefs(this);
            p.setBgService(false);
            p.setBubble(false);
            running = false;
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        startInForeground();

        if (ACTION_BUBBLE_ON.equals(action)) {
            new Prefs(this).setBubble(true);
            showBubble();
        } else if (ACTION_BUBBLE_OFF.equals(action)) {
            new Prefs(this).setBubble(false);
            removeBubble();
        } else if (new Prefs(this).bubble()) {
            showBubble();
        }
        running = true;
        return START_STICKY;
    }

    private void startInForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "رفيق في الخلفية", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra(MainActivity.EXTRA_AUTO_LISTEN, true);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, RafiqService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("رفيق جاهز")
                .setContentText("دوس تتكلم، أو استخدم البالونة/زرار الإشعارات السريعة.")
                .setOngoing(true)
                .setContentIntent(pi)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_btn_speak_now, "اتكلم", pi).build())
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopPi).build());

        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, b.build());
            }
        } catch (Exception e) {
            MovementLog.add(this, "الخدمة الأمامية فشلت: " + e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------- البالونة

    public static boolean canDrawOverlay(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return Settings.canDrawOverlays(c);
    }

    private void showBubble() {
        if (bubble != null) return;
        if (!canDrawOverlay(this)) {
            MovementLog.add(this, "البالونة محتاجة صلاحية الظهور فوق التطبيقات");
            return;
        }
        try {
            wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            TextView v = new TextView(this);
            v.setText("🎤");
            v.setTextSize(22f);
            v.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(0xF21F6FEB);
            bg.setStroke(2, 0xFF2DD4BF);
            v.setBackground(bg);
            v.setElevation(8f);

            int type = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
            bubbleParams = new WindowManager.LayoutParams(
                    dp(56), dp(56), type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            bubbleParams.gravity = Gravity.TOP | Gravity.START;
            bubbleParams.x = dp(8);
            bubbleParams.y = dp(180);

            final int slop = dp(8);
            final float[] down = new float[4];
            final boolean[] moved = new boolean[1];
            v.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View view, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            down[0] = e.getRawX();
                            down[1] = e.getRawY();
                            down[2] = bubbleParams.x;
                            down[3] = bubbleParams.y;
                            moved[0] = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float dx = e.getRawX() - down[0];
                            float dy = e.getRawY() - down[1];
                            if (Math.abs(dx) > slop || Math.abs(dy) > slop) moved[0] = true;
                            bubbleParams.x = (int) (down[2] + dx);
                            bubbleParams.y = (int) (down[3] + dy);
                            try {
                                wm.updateViewLayout(bubble, bubbleParams);
                            } catch (Exception ignored) {
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (!moved[0]) openAssistant();
                            return true;
                        default:
                            return false;
                    }
                }
            });

            wm.addView(v, bubbleParams);
            bubble = v;
            MovementLog.add(this, "البالونة العايمة اتفعّلت");
        } catch (Exception e) {
            MovementLog.add(this, "مش قادر أعرض البالونة: " + e.getClass().getSimpleName());
        }
    }

    private void openAssistant() {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra(MainActivity.EXTRA_AUTO_LISTEN, true);
        try {
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private void removeBubble() {
        if (bubble != null && wm != null) {
            try {
                wm.removeView(bubble);
            } catch (Exception ignored) {
            }
        }
        bubble = null;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        removeBubble();
        running = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
