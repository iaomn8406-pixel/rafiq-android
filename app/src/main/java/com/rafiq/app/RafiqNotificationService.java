package com.rafiq.app;

import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * قراءة الإشعارات: رفيق بيقرا الإشعارات اللي المستخدم شايفها في شريط الإشعارات
 * عشان يعرف إيه اللي وصل في أي تطبيق. مفيش أي كتابة أو إرسال من هنا.
 */
public class RafiqNotificationService extends NotificationListenerService {

    public static volatile RafiqNotificationService INSTANCE;

    public static class Item {
        public String pkg;
        public String app;
        public String title;
        public String text;
        public long posted;
        public String key;
    }

    private static final int MAX = 50;
    private static final LinkedList<Item> CACHE = new LinkedList<>();

    public static boolean isEnabled(Context c) {
        try {
            String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            if (flat == null) return false;
            return flat.contains(c.getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        INSTANCE = this;
        MovementLog.add(this, "قراءة الإشعارات اتفعّلت");
    }

    @Override
    public void onListenerDisconnected() {
        INSTANCE = null;
        super.onListenerDisconnected();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        if (sbn.getPackageName() != null && sbn.getPackageName().equals(getPackageName())) return;
        Item it = new Item();
        it.pkg = sbn.getPackageName();
        it.key = sbn.getKey();
        it.posted = sbn.getPostTime();
        Notification n = sbn.getNotification();
        Bundle ex = n.extras;
        CharSequence t = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence tx = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TEXT);
        if (tx == null && ex != null) tx = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
        it.title = t == null ? "" : t.toString().trim();
        it.text = tx == null ? "" : tx.toString().trim();
        it.app = appLabel(it.pkg);
        synchronized (CACHE) {
            for (int i = 0; i < CACHE.size(); i++) {
                if (CACHE.get(i).key != null && CACHE.get(i).key.equals(it.key)) {
                    CACHE.remove(i);
                    break;
                }
            }
            CACHE.addFirst(it);
            while (CACHE.size() > MAX) CACHE.removeLast();
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        synchronized (CACHE) {
            for (int i = 0; i < CACHE.size(); i++) {
                if (CACHE.get(i).key != null && CACHE.get(i).key.equals(sbn.getKey())) {
                    CACHE.remove(i);
                    break;
                }
            }
        }
    }

    private String appLabel(String pkg) {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg == null ? "" : pkg;
        }
    }

    public static List<Item> recent(int limit) {
        List<Item> out = new ArrayList<>();
        synchronized (CACHE) {
            for (int i = 0; i < CACHE.size() && out.size() < limit; i++) out.add(CACHE.get(i));
        }
        return out;
    }

    /** نص منظم للموديل. */
    public static String format(int limit, String appFilter) {
        List<Item> items = recent(limit);
        if (items.isEmpty()) {
            return "مفيش إشعارات مسجلة. (لو المستخدم لسه مسمحش بقراءة الإشعارات، قوله يفعّلها من الإعداد والصلاحيات.)";
        }
        String f = appFilter == null ? "" : appFilter.trim().toLowerCase(Locale.ROOT);
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.US);
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (!f.isEmpty()) {
                String hay = (it.app + " " + it.pkg + " " + it.title + " " + it.text).toLowerCase(Locale.ROOT);
                if (!hay.contains(f)) continue;
            }
            n++;
            sb.append(n).append(". ").append(it.app).append(" (").append(it.pkg).append(") — ")
                    .append(fmt.format(new Date(it.posted))).append('\n');
            if (!TextUtils.isEmpty(it.title)) sb.append("   ").append(it.title).append('\n');
            if (!TextUtils.isEmpty(it.text)) sb.append("   ").append(it.text).append('\n');
        }
        if (n == 0) return "مفيش إشعارات مطابقة لـ\"" + appFilter + "\".";
        return "آخر " + n + " إشعار:\n" + sb;
    }
}
