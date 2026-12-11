package com.rafiq.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** مستقبل المؤقتات: إشعار + نطق. */
public class TimerReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent intent) {
        String label = intent.getStringExtra("label");
        int id = intent.getIntExtra("id", 0);
        if (label == null || label.isEmpty()) label = "المؤقت خلص";

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        String ch = "rafiq_timers";
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel nc = new NotificationChannel(ch, "مؤقتات رفيق", NotificationManager.IMPORTANCE_HIGH);
                nm.createNotificationChannel(nc);
            }
            Intent open = new Intent(c, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, id, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, ch) : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("رفيق")
                    .setContentText(label)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .setDefaults(Notification.DEFAULT_ALL);
            nm.notify(id, b.build());
        } catch (Exception ignored) {
        }

        MovementLog.add(c, "المؤقت خلص: " + label);
        Tts t = Tts.shared;
        if (t != null) t.speak("المؤقت خلص: " + label);

        try {
            Prefs p = new Prefs(c);
            JSONArray arr = new JSONArray(p.timers());
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (o.optInt("id") != id) out.put(o);
            }
            p.setTimers(out.toString());
        } catch (Exception ignored) {
        }
    }
}
