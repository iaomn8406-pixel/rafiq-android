package com.rafiq.app;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Looper;
import android.os.StatFs;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** أدوات رفيق على الأندرويد. */
public class Tools {

    private final Activity act;
    private final Prefs prefs;
    private final Tts tts;
    private String lastTyped = "";

    public Tools(Activity act, Prefs prefs, Tts tts) {
        this.act = act;
        this.prefs = prefs;
        this.tts = tts;
    }

    // ---------------------------------------------------------------- schema

    private static JSONObject p(String type, String desc) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("type", type);
        o.put("description", desc);
        return o;
    }

    private static JSONObject tool(String name, String desc, JSONObject props, String[] required) throws JSONException {
        JSONObject fn = new JSONObject();
        fn.put("name", name);
        fn.put("description", desc);
        JSONObject params = new JSONObject();
        params.put("type", "object");
        params.put("properties", props == null ? new JSONObject() : props);
        if (required != null && required.length > 0) {
            JSONArray a = new JSONArray();
            for (String r : required) a.put(r);
            params.put("required", a);
        }
        fn.put("parameters", params);
        JSONObject t = new JSONObject();
        t.put("type", "function");
        t.put("function", fn);
        return t;
    }

    private static JSONArray CACHE;

    /** مخطط الأدوات بيتجهز مرة واحدة. */
    public static JSONArray schemaCached() {
        if (CACHE == null) CACHE = schema();
        return CACHE;
    }

    /**
     * العنصر ده زرار إرسال؟ كلمات لاتينية بتتقارن كلمة كاملة (علشان sendLater
     * أو resend مش يتحسبوا إرسال)، والكلمات العربي بجزء من النص.
     */
    public static boolean looksLikeSendButton(String text, String desc, String viewId) {
        String hay = ((desc == null ? "" : desc) + " " + (viewId == null ? "" : viewId)
                + " " + (text == null ? "" : text)).toLowerCase(Locale.ROOT);
        String ar = hay.replace('إ', 'ا').replace('أ', 'ا').replace('آ', 'ا');
        String[] arKeys = {"ارسال", "ارسل", "بعث", "سهم"};
        for (String k : arKeys) {
            if (ar.contains(k)) return true;
        }
        String[] latinKeys = {"send", "submit", "arrow"};
        for (String tok : hay.split("[^a-z0-9]+")) {
            if (tok.isEmpty()) continue;
            for (String k : latinKeys) {
                if (tok.equals(k)) return true;
            }
        }
        return false;
    }

    /** تحقق الإرسال: الخانة فضيت + النص ظاهر في الشات. */
    public static boolean verifiedSend(String fieldText, boolean textVisible, String sentText) {
        if (sentText == null || sentText.trim().isEmpty()) return false;
        String probe = sentText.length() > 24 ? sentText.substring(0, 24) : sentText;
        boolean cleared = !norm(fieldText).contains(norm(probe));
        return cleared && textVisible;
    }

    /** فعل بالعربي للعرض في شريط الحالة («بفتح تطبيق»، «بكتب»…). */
    public static String verbAr(String tool) {
        if (tool == null) return "بشتغل";
        switch (tool) {
            case "open_app": return "بفتح تطبيق";
            case "open_url": return "بفتح لينك";
            case "read_screen": return "بقرا الشاشة";
            case "click": return "بدوس";
            case "type_text": return "بكتب";
            case "send_message": return "ببعت الرسالة";
            case "find_and_open": return "بدوّر ويفتح";
            case "wait_for": return "بستنى العنصر";
            case "scroll": return "بسكرول";
            case "screenshot": return "بصور الشاشة";
            case "run_steps": return "بنفذ خطوات";
            case "read_notifications": return "بقرا الإشعارات";
            case "press_key": return "بدوس زرار";
            default: return labelAr(tool);
        }
    }

    /** اسم الأداة بالعربي للعرض في شريط الحالة. */
    public static String labelAr(String tool) {
        if (tool == null) return "خطوة";
        switch (tool) {
            case "open_app": return "فتح تطبيق";
            case "list_apps": return "عرض التطبيقات";
            case "open_url": return "فتح لينك";
            case "read_screen": return "قراءة الشاشة";
            case "click": return "ضغط";
            case "type_text": return "كتابة";
            case "press_key": return "زرار نظام";
            case "scroll": return "سكرول";
            case "screenshot": return "تصوير الشاشة";
            case "clipboard_get": return "قراءة الكليبورد";
            case "clipboard_set": return "نسخ للكليبورد";
            case "speak": return "نطق";
            case "device_info": return "معلومات الجهاز";
            case "set_timer": return "ظبط مؤقت";
            case "list_timers": return "المؤقتات";
            case "cancel_timer": return "إلغاء مؤقت";
            case "uninstall_app": return "إزالة تطبيق";
            case "open_settings": return "فتح إعدادات";
            case "play_item": return "تشغيل";
            default: return tool;
        }
    }

    /** وصف مختصر للأدوات — للمسار الاحتياطي (خطة JSON). */
    public static String compactSpec() {
        StringBuilder sb = new StringBuilder();
        JSONArray arr = schemaCached();
        for (int i = 0; i < arr.length(); i++) {
            try {
                JSONObject fn = arr.getJSONObject(i).getJSONObject("function");
                String name = fn.getString("name");
                StringBuilder args = new StringBuilder();
                JSONObject props = fn.getJSONObject("parameters").optJSONObject("properties");
                if (props != null) {
                    java.util.Iterator<String> it = props.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        if (args.length() > 0) args.append(",");
                        args.append(k);
                    }
                }
                sb.append("- ").append(name).append('(').append(args).append("): ")
                        .append(fn.optString("description", "")).append('\n');
            } catch (Exception ignored) {
            }
        }
        return sb.toString();
    }

    public static JSONArray schema() {
        JSONArray arr = new JSONArray();
        try {
            arr.put(tool("open_app", "يفتح تطبيق بالاسم.",
                    new JSONObject().put("name", p("string", "اسم التطبيق")), new String[]{"name"}));
            arr.put(tool("list_apps", "التطبيقات المتاحة.",
                    new JSONObject().put("filter", p("string", "جزء من الاسم")), null));
            arr.put(tool("open_url", "يفتح لينك.",
                    new JSONObject().put("url", p("string", "http(s)")), new String[]{"url"}));
            arr.put(tool("read_screen", "يقرا الشاشة بأرقام العناصر. استخدمه قبل أي ضغط/كتابة.", null, null));
            arr.put(tool("click", "يدوس على عنصر برقمه أو بنصه.",
                    new JSONObject().put("index", p("integer", "رقم العنصر"))
                            .put("text", p("string", "نص العنصر")), null));
            arr.put(tool("type_text", "يكتب في خانة الكتابة النشطة.",
                    new JSONObject().put("text", p("string", "النص"))
                            .put("submit", p("boolean", "يبعت بعد الكتابة")), new String[]{"text"}));
            arr.put(tool("send_message", "يكتب رسالة ويبعتها ويتأكد إنها ظهرت في الشات. لو مش قادر يبعت ميقولش تم.",
                    new JSONObject().put("text", p("string", "نص الرسالة")), new String[]{"text"}));
            arr.put(tool("press_key", "زرار نظام: back/home/recents/notifications.",
                    new JSONObject().put("key", p("string", "back أو home أو recents أو notifications")),
                    new String[]{"key"}));
            arr.put(tool("scroll", "سكرول.", new JSONObject().put("direction", p("string", "down أو up")),
                    new String[]{"direction"}));
            arr.put(tool("screenshot", "تصوير الشاشة.", null, null));
            arr.put(tool("clipboard_get", "قراءة الكليبورد.", null, null));
            arr.put(tool("clipboard_set", "نسخ نص.", new JSONObject().put("text", p("string", "النص")),
                    new String[]{"text"}));
            arr.put(tool("speak", "ينطق نص.", new JSONObject().put("text", p("string", "النص")),
                    new String[]{"text"}));
            arr.put(tool("device_info", "معلومات الجهاز.", null, null));
            arr.put(tool("set_timer", "مؤقت بعد دقايق.",
                    new JSONObject().put("minutes", p("number", "الدقايق"))
                            .put("label", p("string", "الاسم")), new String[]{"minutes", "label"}));
            arr.put(tool("list_timers", "المؤقتات.", null, null));
            arr.put(tool("cancel_timer", "إلغاء مؤقت.", new JSONObject().put("id", p("integer", "رقمه")),
                    new String[]{"id"}));
            arr.put(tool("uninstall_app", "إزالة تطبيق.",
                    new JSONObject().put("app", p("string", "الاسم أو الحزمة")), new String[]{"app"}));
            arr.put(tool("open_settings", "إعدادات النظام.",
                    new JSONObject().put("screen", p("string", "accessibility/wifi/bluetooth/battery/sound/display/tts/notifications"))
                            .put("package", p("string", "حزمة معينة (اختياري)")), new String[]{"screen"}));
            arr.put(tool("play_item", "يشغل أغنية/فيديو بالاسم ويتأكد إن التشغيل بدأ.",
                    new JSONObject().put("query", p("string", "اسم الأغنية/العنصر"))
                            .put("app", p("string", "التطبيق (اختياري)")), new String[]{"query"}));
            arr.put(tool("read_notifications", "آخر الإشعارات من أي تطبيق.",
                    new JSONObject().put("limit", p("integer", "1-30"))
                            .put("app", p("string", "فلترة باسم تطبيق")), null));
            JSONObject stepsProp = new JSONObject();
            stepsProp.put("type", "array");
            stepsProp.put("description", "[{\"tool\":\"open_app\",\"args\":{\"name\":\"يوتيوب\"}}]");
            JSONObject items = new JSONObject();
            items.put("type", "object");
            stepsProp.put("items", items);
            arr.put(tool("run_steps", "سلسلة خطوات في نفس الدورة من غير رجوع للموديل.",
                    new JSONObject().put("steps", stepsProp), new String[]{"steps"}));
            arr.put(tool("wait_for", "يستنى نص يظهر على الشاشة (فحص كل 100 مللي).",
                    new JSONObject().put("text", p("string", "النص"))
                            .put("timeout_ms", p("integer", "افتراضي 4000")), new String[]{"text"}));
            arr.put(tool("find_and_open", "يدور بكلمة في خانة البحث ويفتح أقرب نتيجة.",
                    new JSONObject().put("query", p("string", "الكلمة"))
                            .put("what", p("string", "المطلوب (اختياري)")), new String[]{"query"}));
        } catch (JSONException e) {
            return new JSONArray();
        }
        return arr;
    }

    // ------------------------------------------------------------- dispatch

    public String run(String name, JSONObject a) {
        try {
            if ("open_app".equals(name)) return openApp(a.optString("name", ""));
            if ("list_apps".equals(name)) return listApps(a.optString("filter", ""));
            if ("open_url".equals(name)) return openUrl(a.optString("url", ""));
            if ("read_screen".equals(name)) return readScreen();
            if ("click".equals(name)) return click(a);
            if ("type_text".equals(name)) return typeText(a);
            if ("send_message".equals(name)) return sendMessage(a);
            if ("press_key".equals(name)) return pressKey(a.optString("key", ""));
            if ("scroll".equals(name)) return scroll(a.optString("direction", "down"));
            if ("screenshot".equals(name)) return screenshot();
            if ("clipboard_get".equals(name)) return clipGet();
            if ("clipboard_set".equals(name)) return clipSet(a.optString("text", ""));
            if ("speak".equals(name)) {
                String txt = a.optString("text", "");
                if (!tts.ready()) return "محرك الصوت مش جاهز، فمفيش نطق.";
                tts.speak(txt);
                return "بعتت النص لمحرك الصوت (" + txt.length() + " حرف) — مش متأكد إنك سمعته.";
            }
            if ("device_info".equals(name)) return deviceInfo();
            if ("set_timer".equals(name)) return setTimer(a.optDouble("minutes", 0), a.optString("label", "مؤقت"));
            if ("list_timers".equals(name)) return listTimers();
            if ("cancel_timer".equals(name)) return cancelTimer(a.optInt("id", -1));
            if ("uninstall_app".equals(name)) return uninstall(a.optString("app", ""));
            if ("open_settings".equals(name)) return openSettings(a.optString("screen", ""), a.optString("package", ""));
            if ("read_notifications".equals(name)) return readNotifications(a);
            if ("find_and_open".equals(name)) return findAndOpen(a);
            if ("play_item".equals(name)) return playItem(a);
            if ("wait_for".equals(name)) return waitFor(a);
            if ("run_steps".equals(name)) return runSteps(a);
            return "أداة غير معروفة: " + name;
        } catch (Throwable t) {
            return "خطأ في " + name + ": " + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage());
        }
    }

    // ---------------------------------------------------------------- apps

    private static String norm(String s) {
        if (s == null) return "";
        String v = s.replaceAll("[\\u064B-\\u0652\\u0670]", "");
        v = v.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه');
        return v.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static List<String[]> APPS_CACHE;
    private static long APPS_AT;

    /** قايمة التطبيقات بتتقرا مرة وتتخزن (10 دقايق) بدل كل طلب. */
    private List<String[]> apps() {
        if (APPS_CACHE != null && System.currentTimeMillis() - APPS_AT < 10 * 60 * 1000L) {
            return APPS_CACHE;
        }
        List<String[]> out = new ArrayList<>();
        PackageManager pm = act.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(i, 0);
        for (ResolveInfo ri : ris) {
            if (ri.activityInfo == null) continue;
            String label = ri.loadLabel(pm) == null ? ri.activityInfo.packageName : ri.loadLabel(pm).toString();
            out.add(new String[]{label, ri.activityInfo.packageName});
        }
        Collections.sort(out, new Comparator<String[]>() {
            @Override
            public int compare(String[] x, String[] y) {
                return x[0].compareToIgnoreCase(y[0]);
            }
        });
        APPS_CACHE = out;
        APPS_AT = System.currentTimeMillis();
        return out;
    }

    private String openApp(String name) {
        if (name.trim().isEmpty()) return "اكتب اسم التطبيق.";
        List<String[]> all = apps();
        String q = norm(name);
        String[] best = null;
        int bestScore = 0;
        for (String[] app : all) {
            String l = norm(app[0]);
            String pk = norm(app[1]);
            int score = 0;
            if (l.equals(q) || pk.equals(q)) score = 100;
            else if (l.startsWith(q)) score = 80;
            else if (l.contains(q)) score = 60;
            else if (q.contains(l) && l.length() > 2) score = 50;
            else if (pk.contains(q)) score = 40;
            if (score > bestScore) {
                bestScore = score;
                best = app;
            }
        }
        if (best == null || bestScore < 40) {
            StringBuilder sb = new StringBuilder("مفيش تطبيق بالاسم ده. المتاح: ");
            for (int i = 0; i < Math.min(25, all.size()); i++) sb.append(all.get(i)[0]).append(i == 24 ? "" : "، ");
            return sb.toString();
        }
        Intent li = act.getPackageManager().getLaunchIntentForPackage(best[1]);
        if (li == null) return "التطبيق " + best[0] + " ملوش شاشة رئيسية.";
        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        act.startActivity(li);
        MovementLog.add(act, "فتح تطبيق: " + best[0]);
        RafiqAccessibilityService s = acc();
        if (s == null) return "طلبت فتح " + best[0] + " (" + best[1] + ") بس خدمة الوصول مقفولة، فمش متأكد إنه فتح.";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sleepQuiet(150);
            s.describeScreen();
            if (Verify.inForeground(s.toScreen(), best[1])) {
                return "فتحت " + best[0] + " ✓ (" + best[1] + ")";
            }
        }
        String now = s.currentPackage();
        return "طلبت فتح " + best[0] + " (" + best[1] + ") بس اللي قدامنا دلوقتي " + now + " — مش متأكد إنه فتح.";
    }

    private String listApps(String filter) {
        String q = norm(filter);
        List<String[]> all = apps();
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String[] app : all) {
            if (!q.isEmpty() && !norm(app[0]).contains(q) && !norm(app[1]).contains(q)) continue;
            sb.append("- ").append(app[0]).append(" (").append(app[1]).append(")\n");
            if (++n >= 60) break;
        }
        if (n == 0) return "مفيش تطبيقات مطابقة.";
        return "التطبيقات (" + n + "):\n" + sb;
    }

    private String openUrl(String url) {
        String u = url.trim();
        if (u.isEmpty()) return "اكتب اللينك.";
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        UiScreen before = snap();
        try {
            act.startActivity(i);
        } catch (Exception e) {
            return "مفيش تطبيق يفتح اللينك ده: " + e.getMessage();
        }
        MovementLog.add(act, "فتح لينك: " + u);
        return confirmChanged(before, 2500, "فتحت اللينك ✓: " + u,
                "طلبت فتح اللينك بس الشاشة مغيرتش — مش متأكد: " + u);
    }

    // ---------------------------------------------------------- screen work

    private RafiqAccessibilityService acc() {
        return RafiqAccessibilityService.INSTANCE;
    }

    /** بيتأكد إن الشاشة اتغيرت، وبيرجع رسالة صادقة (مش «تم» على العميان). */
    private String confirmChanged(UiScreen before, int waitMs, String okMsg, String unsureMsg) {
        RafiqAccessibilityService s = acc();
        if (s == null) return unsureMsg;
        long deadline = System.currentTimeMillis() + waitMs;
        while (System.currentTimeMillis() < deadline) {
            sleepQuiet(120);
            s.describeScreen();
            if (Verify.changed(before, s.toScreen())) return okMsg;
        }
        return unsureMsg;
    }

    /** بصمة الشاشة الحالية قبل أي حركة. */
    private UiScreen snap() {
        RafiqAccessibilityService s = acc();
        if (s == null) return null;
        s.describeScreen();
        return s.toScreen();
    }

    private String noAcc() {
        return "خدمة الوصول مقفولة، ومش أقدر أقرا الشاشة أو أضغط من غيرها. "
                + "المستخدم لازم يفعّلها من: الإعدادات ← إمكانية الوصول ← رفيق. قوله كده.";
    }

    private String readScreen() {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        MovementLog.add(act, "قراءة الشاشة");
        return s.describeScreen();
    }

    private String click(JSONObject a) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        if (!prefs.actOnBehalf()) return gateMsg();
        String text = a.optString("text", "");
        int idx = a.optInt("index", -1);
        String target = text.isEmpty() ? s.textOf(idx) : text;
        if (looksLikeSend(target) && prefs.confirmBeforeSend() && !a.optBoolean("confirm", false)) {
            return askBeforeSend(target);
        }
        UiScreen before = s.toScreen();
        if (!text.isEmpty()) {
            String r = s.clickText(text);
            MovementLog.add(act, "ضغط على نص: " + text);
            if (r.contains("مش لاقي") || r.contains("مش قادر")) return r;
            return confirmChanged(before, 1500, "دوست على \"" + text + "\" ✓ (الشاشة اتغيرت)",
                    "دوست على \"" + text + "\" بس الشاشة مغيرتش — مش متأكد إنه اتنفذ");
        }
        if (!a.has("index")) return "محتاج index من read_screen أو text.";
        String r = s.clickIndex(idx);
        MovementLog.add(act, "ضغط على عنصر #" + idx);
        if (looksLikeSend(target)) lastTyped = "";
        if (r.contains("مش")) return r;
        return confirmChanged(before, 1500, "دوست على عنصر #" + idx + " ✓ (الشاشة اتغيرت)",
                "دوست على عنصر #" + idx + " بس الشاشة مغيرتش — مش متأكد إنه اتنفذ");
    }

    private String typeText(JSONObject a) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        if (!prefs.actOnBehalf()) return gateMsg();
        String text = a.optString("text", "");
        if (s.focusedIsPassword()) {
            MovementLog.add(act, "كتابة في خانة سرية (بدون تأكيد — الإعداد مقفول)");
        }
        String r = s.typeText(text);
        lastTyped = text;
        MovementLog.add(act, "كتابة نص (" + text.length() + " حرف)");
        if (!r.contains("مش")) {
            boolean ok = false;
            long deadline = System.currentTimeMillis() + 1200;
            while (System.currentTimeMillis() < deadline && !ok) {
                sleepQuiet(100);
                s.describeScreen();
                ok = Verify.fieldHas(s.toScreen(), text);
            }
            r = ok ? "كتبت النص ✓ (اتأكدت إنه في الخانة)" : "بعتت الكتابة بس مش متأكد إن النص وصل للخانة";
        }
        if (a.optBoolean("submit", false)) {
            r += " | " + pressSendAndVerify(s, text);
            lastTyped = "";
        }
        return r;
    }

    /** يكتب رسالة ويبعتها، ويتأكد إنها ظهرت في الشات. */
    private String sendMessage(JSONObject a) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        if (!prefs.actOnBehalf()) return gateMsg();
        String text = a.optString("text", "").trim();
        if (text.isEmpty()) return "محتاج نص الرسالة.";
        if (prefs.confirmBeforeSend() && !a.optBoolean("confirm", false)) {
            lastTyped = text;
            return askBeforeSend("إرسال");
        }
        s.describeScreen();
        int field = s.findEditableIndex();
        if (field < 0) return "مفيش خانة كتابة على الشاشة.";
        s.clickIndex(field);
        s.setTextOn(field, text);
        lastTyped = text;
        MovementLog.add(act, "كتابة رسالة (" + text.length() + " حرف)");
        return pressSendAndVerify(s, text);
    }

    /**
     * ٣ طرق إرسال + تحقق فعلي: خانة الكتابة فضيت + النص ظاهر في الشات.
     * لو مفيش تحقق، ميقولش «تم».
     */
    private String pressSendAndVerify(RafiqAccessibilityService s, String text) {
        for (int attempt = 1; attempt <= 3; attempt++) {
            boolean pressed = false;
            if (attempt == 1) {
                int idx = s.findSendButtonIndex();
                if (idx >= 0) {
                    s.clickIndex(idx);
                    pressed = true;
                }
            } else if (attempt == 2) {
                s.submit();
                pressed = true;
            } else {
                int idx = s.findSendButtonIndex();
                if (idx >= 0) pressed = s.tapIndex(idx);
            }
            if (!pressed) continue;
            long deadline = System.currentTimeMillis() + 1500;
            boolean cleared = false;
            boolean visible = false;
            while (System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    break;
                }
                s.describeScreen();
                String now = s.focusedEditableText();
                visible = s.textInChat(text);
                cleared = verifiedSend(now, visible, text);
                if (cleared) break;
            }
            if (cleared) {
                MovementLog.add(act, "رسالة اتبعتت واتأكدت (طريقة " + attempt + ")");
                return "اتبعتت ✓ — الرسالة ظاهرة في الشات وخانة الكتابة فضيت (طريقة " + attempt + ").";
            }
            MovementLog.add(act, "محاولة إرسال " + attempt + " مفيهاش تحقق (cleared=" + cleared + ", visible=" + visible + ")");
        }
        return "كتبت الرسالة بس مش عارف أبعت، افتح الشاشة. جربت زرار الإرسال وIME والضغط على الزرار، والنص لسه في الخانة أو مش ظاهر في الشات.";
    }

    /** ميزة «ينفذ نيابة عني» مقفولة؟ */
    private String gateMsg() {
        return "ميزة «ينفذ نيابة عني» مقفولة من إعدادات رفيق، فمش مسموح لي أضغط أو أكتب في تطبيقات تانية. "
                + "قول للمستخدم يفعّلها من الإعدادات لو عايز.";
    }

    /** نص الزرار ده يبان زي إرسال/رد؟ */
    private static boolean looksLikeSend(String target) {
        if (target == null) return false;
        String t = norm(target).replace("أ", "ا").replace("إ", "ا");
        if (t.isEmpty() || t.length() > 30) return false;
        String[] keys = {"ارسال", "ارسل", "ابعت", "send", "reply", "رد", "نشر", "post",
                "تغريد", "submit", "بعث", "اجابه", "answer", "share", "مشاركه"};
        for (String k : keys) {
            if (t.contains(k)) return true;
        }
        return false;
    }

    /**
     * الإعداد «اسألني قبل ما تبعت لحد تاني»: من غير أي ديالوج —
     * بنرجّع رسالة للموديل يسأل بيها المستخدم في الشات، ولما يوافق يبعت بـconfirm=true.
     */
    private String askBeforeSend(String target) {
        RafiqAccessibilityService s = acc();
        String pkg = s == null ? "" : s.currentPackage();
        String where = pkg.isEmpty() ? "التطبيق الحالي" : appLabelOf(pkg);
        String draft = lastTyped == null ? "" : lastTyped.trim();
        MovementLog.add(act, "محتاج موافقة قبل الإرسال في " + where);
        StringBuilder d = new StringBuilder();
        d.append("الرسالة جاهزة في ").append(where).append(" بس محتاج موافقة المستخدم قبل الإرسال (الإعداد «اسألني قبل ما تبعت لحد تاني» شغال). ");
        if (!draft.isEmpty()) d.append("النص: «").append(trim(draft, 300)).append("». ");
        d.append("الزرار: «").append(target).append("». ");
        d.append("اسأل المستخدم في الشات: أبعت ولا لأ؟ لما يقول أيوه، نادي send_message تاني بـconfirm=true.");
        return d.toString();
    }

    private String appLabelOf(String pkg) {
        try {
            PackageManager pm = act.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg == null ? "" : pkg;
        }
    }

    private static String trim(String s, int n) {
        if (s == null) return "";
        String v = s.replace('\n', ' ').trim();
        return v.length() <= n ? v : v.substring(0, n) + "…";
    }

    /** نتيجة الأداة فشل؟ */
    private static boolean toolFailed(String r) {
        if (r == null || r.trim().isEmpty()) return true;
        String s = r.trim();
        String[] bad = {"خطأ", "مش قادر", "مش لاقي", "مفيش", "المستخدم رفض", "ميزة",
                "التصوير فشل", "أداة غير معروفة", "محتاج", "مقفولة", "اتلغى"};
        for (String b : bad) {
            if (s.startsWith(b)) return true;
        }
        return false;
    }

    /** سلسلة خطوات في نفس الدورة. */
    private String runSteps(JSONObject a) {
        JSONArray steps = a.optJSONArray("steps");
        if (steps == null || steps.length() == 0) return "محتاج steps.";
        if (steps.length() > 12) return "أقصى عدد خطوات 12.";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.length(); i++) {
            JSONObject st = steps.optJSONObject(i);
            if (st == null) continue;
            String name = st.optString("tool", st.optString("name", ""));
            if (name.isEmpty() || "run_steps".equals(name)) continue;
            JSONObject args = st.optJSONObject("args");
            if (args == null) args = new JSONObject();
            String res = run(name, args);
            sb.append(i + 1).append(") ").append(name).append(": ").append(trim(res, 300)).append('\n');
            if (toolFailed(res) && !"read_screen".equals(name)) {
                sb.append("وقفت هنا لأن الخطوة دي فشلت.");
                break;
            }
        }
        return sb.length() == 0 ? "مفيش خطوات صالحة." : sb.toString().trim();
    }

    /** استنى ظهور نص على الشاشة بفحص سريع بدل النوم الثابت. */
    private String waitFor(JSONObject a) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        String text = a.optString("text", "").trim();
        if (text.isEmpty()) return "محتاج نص.";
        int timeout = a.optInt("timeout_ms", 4000);
        if (timeout < 300) timeout = 300;
        if (timeout > 15000) timeout = 15000;
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < timeout) {
            s.describeScreen();
            if (s.screenContains(text)) {
                long ms = System.currentTimeMillis() - start;
                MovementLog.add(act, "ظهر «" + text + "» بعد " + ms + "ms");
                return "ظهر «" + text + "» بعد " + ms + "ms.";
            }
            try {
                Thread.sleep(120);
            } catch (InterruptedException e) {
                return "اتلغى الانتظار.";
            }
        }
        return "«" + text + "» مظهرش خلال " + timeout + "ms.";
    }

    /**
     * البحث جوه التطبيق بترتيب واضح: خانة بحث ← أيقونة بحث ← قائمة ⋮ ← سحب لتحت.
     * مفيش دوس على أي عنصر من غير هدف. بيرجع "OK:اسم" لو فتح نتيجة، أو رسالة فشل.
     */
    private String searchAndOpen(RafiqAccessibilityService s, String query) {
        int moreOpened = 0;
        boolean swiped = false;
        for (int step = 0; step < 8; step++) {
            s.describeScreen();
            UiScreen sc = s.toScreen();
            SearchPlanner.Decision d = SearchPlanner.findSearch(sc, moreOpened, swiped);

            if (d.step == SearchPlanner.STEP_NONE) {
                String where = appLabelOf(sc.pkg);
                MovementLog.add(act, "مفيش بحث في " + where);
                return "مفيش خانة بحث ولا أيقونة بحث ولا بحث جوه قائمة ⋮ في " + where
                        + ". مدوستش على أي عنصر تاني. قول للمستخدم كده واقترح يفتح شاشة البحث بإيده.";
            }
            if (d.step == SearchPlanner.STEP_TYPE) {
                MovementLog.add(act, "خانة بحث: " + d.note);
                s.clickIndex(d.index);
                String q = query;
                s.setTextOn(d.index, q);
                s.submit();
                SearchPlanner.Decision pick = waitForResult(s, q);
                if (pick == null) {
                    for (String alt : variants(query)) {
                        if (alt.equals(q)) continue;
                        // نقرا الشاشة من جديد قبل أي كتابة (مفيش ضغط على رقم عنصر قديم)
                        s.describeScreen();
                        SearchPlanner.Decision again = SearchPlanner.findSearch(s.toScreen(), 2, true);
                        if (again.step != SearchPlanner.STEP_TYPE) break;
                        s.clickIndex(again.index);
                        s.setTextOn(again.index, alt);
                        s.submit();
                        pick = waitForResult(s, alt);
                        if (pick != null) break;
                    }
                }
                if (pick == null) {
                    MovementLog.add(act, "بحث بدون نتيجة: " + query);
                    return "بحثت عن \"" + query + "\" في " + appLabelOf(sc.pkg)
                            + " ومفيش نتيجة ظاهرة. مدوستش على أي حاجة.";
                }
                String label = s.textOf(pick.index);
                if (label == null || label.trim().isEmpty()) label = pick.note;
                s.clickIndex(pick.index);
                MovementLog.add(act, "بحث: " + query + " → " + label);
                return "OK:" + label;
            }
            if (d.step == SearchPlanner.STEP_TAP_SEARCH) {
                MovementLog.add(act, "دوس على بحث: " + d.note);
                s.tapIndex(d.index);
                sleepQuiet(450);
                continue;
            }
            if (d.step == SearchPlanner.STEP_OPEN_MORE) {
                // بنفتح القائمة بس عشان نلاقي جواها «بحث» — لو مفيش نقفلها
                MovementLog.add(act, "فتح قائمة المزيد للبحث: " + d.note);
                s.tapIndex(d.index);
                moreOpened = 1;
                sleepQuiet(450);
                continue;
            }
            if (d.step == SearchPlanner.STEP_CLOSE_MENU) {
                MovementLog.add(act, "قفل قائمة المزيد (مفيش بحث جواها)");
                s.globalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
                moreOpened = 2;
                sleepQuiet(350);
                continue;
            }
            if (d.step == SearchPlanner.STEP_SWIPE) {
                MovementLog.add(act, "سحب لتحت للبحث");
                s.swipe(540, 500, 540, 1400);
                swiped = true;
                sleepQuiet(450);
            }
        }
        return "جربت ألاقي خانة البحث بكل الطرق (خانة، أيقونة، قائمة ⋮، سحب) ومنفعش. مش هدوس عشوائي.";
    }

    /** استنى نتيجة بحث جاهزة (حد أقصى 3.5 ثانية). */
    private SearchPlanner.Decision waitForResult(RafiqAccessibilityService s, String q) {
        long deadline = System.currentTimeMillis() + 3500;
        while (System.currentTimeMillis() < deadline) {
            sleepQuiet(120);
            s.describeScreen();
            UiScreen sc = s.toScreen();
            SearchPlanner.Decision pick = SearchPlanner.pickResult(sc, q);
            if (pick != null) return pick;
        }
        return null;
    }

    private void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private String findAndOpen(JSONObject a) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        if (!prefs.actOnBehalf()) return gateMsg();
        String query = a.optString("query", "").trim();
        if (query.isEmpty()) return "محتاج كلمة بحث.";
        String r = searchAndOpen(s, query);
        if (r.startsWith("OK:")) return "فتحت «" + r.substring(3) + "» (نتيجة البحث عن \"" + query + "\").";
        return r;
    }

    /** يشغل أغنية/عنصر ويتأكد إن التشغيل بدأ فعلاً. */
    private String playItem(JSONObject a) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        if (!prefs.actOnBehalf()) return gateMsg();
        String q = a.optString("query", "").trim();
        if (q.isEmpty()) return "محتاج اسم الأغنية أو العنصر.";
        String app = a.optString("app", "").trim();
        if (!app.isEmpty()) {
            String cur = s.currentPackage();
            if (!appLabelOf(cur).toLowerCase(Locale.ROOT).contains(app.toLowerCase(Locale.ROOT))) {
                String opened = openApp(app);
                MovementLog.add(act, "تجهيز التشغيل في " + app);
                sleepQuiet(900);
                if (opened.startsWith("مش لاقي")) return opened;
            }
        }
        String r = searchAndOpen(s, q);
        if (!r.startsWith("OK:")) return r;
        String label = r.substring(3);
        int verdict = PlaybackCheck.UNKNOWN;
        boolean shows = false;
        long deadline = System.currentTimeMillis() + 3500;
        while (System.currentTimeMillis() < deadline) {
            sleepQuiet(150);
            s.describeScreen();
            UiScreen sc = s.toScreen();
            verdict = PlaybackCheck.verdict(sc);
            shows = PlaybackCheck.showsTrack(sc, q);
            if (verdict == PlaybackCheck.PLAYING) break;
        }
        if (verdict == PlaybackCheck.PLAYING) {
            MovementLog.add(act, "بيشتغل: " + label);
            return "بيشتغل ✓ — «" + label + "» شغالة دلوقتي (شفت علامة التشغيل على الشاشة).";
        }
        if (verdict == PlaybackCheck.PAUSED) {
            MovementLog.add(act, "واقف: " + label);
            return "فتحت «" + label + "» بس التشغيل واقف (شفت زرار تشغيل مش إيقاف). مش هقول إنها شغالة.";
        }
        MovementLog.add(act, "تشغيل غير مؤكد: " + label);
        return "دوست على «" + label + "» بس مش متأكد إنها شغالة"
                + (shows ? " (الاسم ظاهر على الشاشة، مفيش علامة تشغيل واضحة)." : " (الشاشة مش باينة إنها مشغل).");
    }

    private static int bestScoreOf(String q, List<String[]> cands) {
        int best = 0;
        for (String[] c : cands) {
            int sc = score(q, c[1]);
            if (sc > best) best = sc;
        }
        return best;
    }

    /** صياغات بديلة للبحث (زي ما هو، أول كلمتين، ومن غير «ال»). */
    public static List<String> variants(String query) {
        return Text.variants(query);
    }

    /** تطابق نص نتيجة البحث مع الكلمة. */
    public static int score(String query, String candidate) {
        return Text.score(query, candidate);
    }

    private String readNotifications(JSONObject a) {
        if (!RafiqNotificationService.isEnabled(act)) {
            return "قراءة الإشعارات مش مفعّلة. المستخدم يفعّلها من: الإعداد والصلاحيات ← «قراءة الإشعارات» ← رفيق.";
        }
        int limit = a.optInt("limit", 10);
        if (limit < 1) limit = 10;
        if (limit > 30) limit = 30;
        MovementLog.add(act, "قراءة الإشعارات (" + limit + ")");
        return RafiqNotificationService.format(limit, a.optString("app", ""));
    }

    private String pressKey(String key) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        String k = key.toLowerCase(Locale.US);
        int action;
        if (k.equals("back")) action = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK;
        else if (k.equals("home")) action = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME;
        else if (k.equals("recents")) action = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS;
        else if (k.equals("notifications")) action = android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS;
        else return "زرار غير معروف: " + key;
        UiScreen before = s.toScreen();
        String r = s.globalAction(action);
        MovementLog.add(act, "زرار: " + k);
        if (r.contains("مش")) return r;
        return confirmChanged(before, 1500, "نفذت زرار «" + k + "» ✓ (الشاشة اتغيرت)",
                "طلبت زرار «" + k + "» بس الشاشة مغيرتش — مش متأكد");
    }

    private String scroll(String dir) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        boolean down = !"up".equalsIgnoreCase(dir);
        UiScreen before = s.toScreen();
        String r = s.scroll(down);
        MovementLog.add(act, "سكرول " + (down ? "لتحت" : "لفوق"));
        if (r.contains("مش")) return r;
        return confirmChanged(before, 1200, "عملت سكرول " + (down ? "لتحت" : "لفوق") + " ✓ (المحتوى اتغير)",
                "عملت سكرول بس المحتوى مغيرش — يمكن الشاشة خلصت");
    }

    private String screenshot() {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        try {
            File dir = new File(act.getCacheDir(), "shots");
            File f = s.screenshot(dir);
            MovementLog.add(act, "تصوير الشاشة");
            if (f == null || f.length() == 0) return "التصوير رجع ملف فاضي — مش متأكد إنه نجح.";
            return "صوّرت الشاشة ✓: " + f.getAbsolutePath() + " (" + (f.length() / 1024) + "KB)";
        } catch (Exception e) {
            return "التصوير فشل: " + e.getMessage();
        }
    }

    // -------------------------------------------------------------- system

    private <T> T onMain(final Callable<T> c, T fallback) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return c.call();
            } catch (Exception e) {
                return fallback;
            }
        }
        final AtomicReference<T> ref = new AtomicReference<>(fallback);
        final CountDownLatch latch = new CountDownLatch(1);
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    ref.set(c.call());
                } catch (Exception ignored) {
                }
                latch.countDown();
            }
        });
        try {
            latch.await(8, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
        return ref.get();
    }

    private String clipGet() {
        final ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        String v = onMain(new Callable<String>() {
            @Override
            public String call() {
                ClipData d = cm.getPrimaryClip();
                if (d == null || d.getItemCount() == 0) return "";
                CharSequence cs = d.getItemAt(0).coerceToText(act);
                return cs == null ? "" : cs.toString();
            }
        }, "");
        MovementLog.add(act, "قراءة الكليبورد");
        return v.isEmpty() ? "الكليبورد فاضي (أو أندرويد مش سامح بالقراءة وهو في الخلفية)." : "الكليبورد فيه:\n" + v;
    }

    private String clipSet(final String text) {
        final ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        Boolean ok = onMain(new Callable<Boolean>() {
            @Override
            public Boolean call() {
                cm.setPrimaryClip(ClipData.newPlainText("rafiq", text));
                return true;
            }
        }, false);
        MovementLog.add(act, "نسخ للكليبورد");
        if (!Boolean.TRUE.equals(ok)) return "مش قادر أوصل للكليبورد.";
        String back = clipGet();
        return back.contains(text) ? "نسخت النص ✓ (اتأكدت من الكليبورد)" : "نسخت النص بس مش متأكد إنه اتخزن.";
    }

    private String deviceInfo() {
        StringBuilder sb = new StringBuilder();
        sb.append("الجهاز: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        sb.append("أندرويد: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        try {
            IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent b = act.registerReceiver(null, f);
            if (b != null) {
                int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int pct = (scale > 0) ? (level * 100 / scale) : -1;
                int st = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                String state = st == BatteryManager.BATTERY_STATUS_CHARGING ? "بتشحن"
                        : st == BatteryManager.BATTERY_STATUS_FULL ? "مليانة" : "مش بتشحن";
                sb.append("البطارية: ").append(pct).append("% — ").append(state).append("\n");
            }
        } catch (Exception ignored) {
        }
        try {
            StatFs st = new StatFs(act.getFilesDir().getAbsolutePath());
            long freeGb = (long) st.getAvailableBytes() / (1024L * 1024L * 1024L);
            sb.append("مساحة فاضية: ").append(freeGb).append(" جيجا\n");
        } catch (Exception ignored) {
        }
        try {
            android.util.DisplayMetrics dm = act.getResources().getDisplayMetrics();
            sb.append("الشاشة: ").append(dm.widthPixels).append("×").append(dm.heightPixels).append("\n");
        } catch (Exception ignored) {
        }
        sb.append("الوقت: ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new java.util.Date()));
        return sb.toString();
    }

    // -------------------------------------------------------------- timers

    private String setTimer(double minutes, String label) {
        if (minutes <= 0) return "عدد الدقايق لازم يكون أكبر من صفر.";
        long ms = (long) (minutes * 60000L);
        long at = System.currentTimeMillis() + ms;
        int id = (int) (at % 100000);
        Intent i = new Intent(act, TimerReceiver.class);
        i.putExtra("label", label);
        i.putExtra("id", id);
        PendingIntent pi = PendingIntent.getBroadcast(act, id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) act.getSystemService(Context.ALARM_SERVICE);
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                exact = am.canScheduleExactAlarms();
            } catch (Exception e) {
                exact = false;
            }
        }
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        saveTimer(id, label, at);
        MovementLog.add(act, "مؤقت: " + label + " بعد " + minutes + " دقيقة");
        boolean saved = prefs.timers().contains("\"id\":" + id);
        String msg = "مؤقت \"" + label + "\" بعد " + (minutes < 1 ? (int) (minutes * 60) + " ثانية" : (int) minutes + " دقيقة")
                + " (رقمه " + id + ")";
        return saved ? ("ظبطت " + msg + " ✓ (متسجل عندي)") : ("بعتت أمر المؤقت " + msg + " بس مش متأكد إنه اتسجل.");
    }

    private void saveTimer(int id, String label, long at) {
        try {
            JSONArray arr = new JSONArray(prefs.timers());
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("label", label);
            o.put("at", at);
            arr.put(o);
            prefs.setTimers(arr.toString());
        } catch (Exception ignored) {
        }
    }

    private String listTimers() {
        try {
            JSONArray arr = new JSONArray(prefs.timers());
            long now = System.currentTimeMillis();
            StringBuilder sb = new StringBuilder();
            int n = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                long at = o.optLong("at", 0);
                if (at < now) continue;
                long left = (at - now) / 60000L;
                sb.append("- #").append(o.optInt("id")).append("  ").append(o.optString("label"))
                        .append("  (فاضل ~").append(left).append(" دقيقة)\n");
                n++;
            }
            if (n == 0) return "مفيش مؤقتات شغالة.";
            return "المؤقتات:\n" + sb;
        } catch (Exception e) {
            return "مفيش مؤقتات شغالة.";
        }
    }

    private String cancelTimer(int id) {
        try {
            JSONArray arr = new JSONArray(prefs.timers());
            JSONArray out = new JSONArray();
            boolean found = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (o.optInt("id") == id) {
                    found = true;
                    Intent i2 = new Intent(act, TimerReceiver.class);
                    PendingIntent pi = PendingIntent.getBroadcast(act, id, i2,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager am = (AlarmManager) act.getSystemService(Context.ALARM_SERVICE);
                    am.cancel(pi);
                } else {
                    out.put(o);
                }
            }
            prefs.setTimers(out.toString());
            MovementLog.add(act, "إلغاء مؤقت #" + id);
            boolean gone = !prefs.timers().contains("\"id\":" + id);
            if (found && gone) return "اتلغى المؤقت #" + id + " ✓ (شلت من القايمة).";
            return found ? "لغيت المؤقت #" + id : "مفيش مؤقت بالرقم ده.";
        } catch (Exception e) {
            return "مش قادر ألغي المؤقت.";
        }
    }

    // ------------------------------------------------------------- settings

    private String uninstall(String app) {
        String pkg = app.trim();
        if (pkg.isEmpty()) return "اكتب اسم التطبيق.";
        if (!pkg.contains(".")) {
            for (String[] a : apps()) {
                if (norm(a[0]).equals(norm(pkg))) {
                    pkg = a[1];
                    break;
                }
            }
        }
        Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        act.startActivity(i);
        MovementLog.add(act, "طلب إزالة تطبيق: " + pkg);
        return "فتحت شاشة إزالة " + pkg + " — المستخدم يكمّل التأكيد في النظام.";
    }

    private String openSettings(String screen, String pkg) {
        String s = screen.toLowerCase(Locale.US);
        Intent i;
        if (!pkg.isEmpty()) {
            i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        } else if (s.equals("wifi")) i = new Intent(Settings.ACTION_WIFI_SETTINGS);
        else if (s.equals("bluetooth")) i = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        else if (s.equals("battery")) i = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);
        else if (s.equals("sound")) i = new Intent(Settings.ACTION_SOUND_SETTINGS);
        else if (s.equals("display")) i = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
        else if (s.equals("tts")) i = new Intent("com.android.settings.TTS_SETTINGS");
        else if (s.equals("notifications")) i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        else i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        UiScreen before = snap();
        try {
            act.startActivity(i);
        } catch (Exception e) {
            return "مش قادر أفتح الشاشة دي: " + e.getMessage();
        }
        MovementLog.add(act, "فتح إعدادات: " + (pkg.isEmpty() ? s : pkg));
        RafiqAccessibilityService acc = acc();
        String where = (pkg.isEmpty() ? screen : pkg);
        if (acc == null) return "طلبت فتح إعدادات " + where + " بس خدمة الوصول مقفولة، فمش متأكد.";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sleepQuiet(150);
            acc.describeScreen();
            UiScreen now = acc.toScreen();
            if (now.pkg != null && now.pkg.contains("settings")) {
                return "فتحت إعدادات " + where + " ✓ (" + now.pkg + ")";
            }
        }
        return confirmChanged(before, 400, "فتحت إعدادات " + where + " ✓", "طلبت فتح إعدادات " + where + " بس مش متأكد إنها فتحت.");
    }
}
