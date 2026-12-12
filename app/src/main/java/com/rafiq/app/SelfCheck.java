package com.rafiq.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.io.File;
import java.util.List;

/**
 * فحص ذاتي: بيعيد نفس الخطوات اللي بتعملها الأدوات على الجهاز فعلاً،
 * ويسجل لكل قدرة نجحت ولا فشلت وليه.
 */
public class SelfCheck {

    public interface Listener {
        void onItem(String id, boolean ok, long ms, String err);

        void onDone(int ok, int failed);
    }

    public static void run(final Activity act, final Prefs prefs, final Listener l) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                int okCount = 0;
                int failCount = 0;
                CapabilityStore.clear(act);
                for (Capabilities.Cap c : Capabilities.selfCheckable()) {
                    long t0 = System.currentTimeMillis();
                    boolean ok = false;
                    String err = "";
                    try {
                        err = runOne(act, prefs, c.id);
                        ok = err == null || err.isEmpty();
                        if (err == null) err = "";
                    } catch (Throwable t) {
                        err = t.getClass().getSimpleName() + ": " + (t.getMessage() == null ? "" : t.getMessage());
                    }
                    long ms = System.currentTimeMillis() - t0;
                    CapabilityStore.put(act, c.id, ok, ms, err);
                    MovementLog.add(act, "فحص " + c.label + ": " + (ok ? "نجح" : "فشل " + err) + " (" + ms + "ms)");
                    if (ok) okCount++;
                    else failCount++;
                    if (l != null) l.onItem(c.id, ok, ms, err);
                }
                if (l != null) l.onDone(okCount, failCount);
            }
        }, "rafiq-selfcheck").start();
    }

    /** بيرجع "" لو نجح، أو سبب الفشل. */
    private static String runOne(Activity act, Prefs prefs, String id) throws Exception {
        RafiqAccessibilityService s = RafiqAccessibilityService.INSTANCE;
        if ("acc_service".equals(id)) {
            return s == null ? "خدمة الوصول مقفولة (الإعدادات ← إمكانية الوصول ← رفيق)" : "";
        }
        if ("read_screen".equals(id)) {
            if (s == null) return "خدمة الوصول مقفولة";
            s.describeScreen();
            int n = s.toScreen().nodes.size();
            return n > 0 ? "" : "الشاشة رجعت صفر عناصر";
        }
        if ("list_apps".equals(id)) {
            PackageManager pm = act.getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(i, 0);
            return ris.size() > 0 ? "" : "قايمة التطبيقات فاضية";
        }
        if ("open_app".equals(id)) {
            if (s == null) return "خدمة الوصول مقفولة";
            Intent i = act.getPackageManager().getLaunchIntentForPackage("com.android.settings");
            if (i == null) return "تطبيق الإعدادات مش موجود";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            boolean ok = waitForeground(s, "settings", 3500);
            s.globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
            sleep(400);
            return ok ? "" : "الإعدادات مفتحتش (قدامنا: " + s.currentPackage() + ")";
        }
        if ("screenshot".equals(id)) {
            if (s == null) return "خدمة الوصول مقفولة";
            File dir = new File(act.getCacheDir(), "shots");
            File f = s.screenshot(dir);
            boolean ok = f != null && f.length() > 0;
            if (f != null) f.delete();
            return ok ? "" : "ملف الصورة فاضي";
        }
        if ("notifications".equals(id)) {
            return RafiqNotificationService.isEnabled(act) ? "" : "إذن قراءة الإشعارات مقفول";
        }
        if ("tts".equals(id)) {
            Tts t = Tts.shared;
            if (t == null) return "محرك الصوت مش متظبط";
            if (!t.ready()) return "محرك الصوت مش جاهز";
            return t.arabicOk() ? "" : "مفيش صوت عربي على الجهاز";
        }
        if ("model".equals(id)) {
            if (!prefs.configured()) return "مفيش مفتاح API";
            String e = OpenAiClient.ping(prefs.baseUrl(), prefs.apiKey());
            return e == null ? "" : e;
        }
        if ("settings_open".equals(id)) {
            if (s == null) return "خدمة الوصول مقفولة";
            Intent i = new Intent(Settings.ACTION_WIFI_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            boolean ok = waitForeground(s, "settings", 3500);
            s.globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
            sleep(400);
            return ok ? "" : "شاشة الواي فاي مفتحتش";
        }
        return "قدرة مش معروفة للفحص: " + id;
    }

    private static boolean waitForeground(RafiqAccessibilityService s, String pkgPart, long ms) {
        long deadline = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < deadline) {
            sleep(150);
            s.describeScreen();
            String p = s.currentPackage();
            if (p != null && p.contains(pkgPart)) return true;
        }
        return false;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }
}
