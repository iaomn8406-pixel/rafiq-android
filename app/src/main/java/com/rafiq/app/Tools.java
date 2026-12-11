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

    public interface Confirmer {
        boolean confirm(String title, String detail);
    }

    private final Activity act;
    private final Prefs prefs;
    private final Tts tts;
    private final Confirmer confirmer;
    private String lastTyped = "";

    public Tools(Activity act, Prefs prefs, Tts tts, Confirmer confirmer) {
        this.act = act;
        this.prefs = prefs;
        this.tts = tts;
        this.confirmer = confirmer;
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
            arr.put(tool("open_app", "يفتح تطبيق على الموبايل بالاسم (عربي أو إنجليزي).",
                    new JSONObject().put("name", p("string", "اسم التطبيق زي ما المستخدم قاله")),
                    new String[]{"name"}));
            arr.put(tool("list_apps", "يعرض التطبيقات المتاحة على الجهاز (لما الاسم مش واضح).",
                    new JSONObject().put("filter", p("string", "جزء من الاسم للفلترة (اختياري)")),
                    null));
            arr.put(tool("open_url", "يفتح لينك في المتصفح.",
                    new JSONObject().put("url", p("string", "اللينك كامل ويبدأ بـ http أو https")),
                    new String[]{"url"}));
            arr.put(tool("read_screen", "يقرا اللي على الشاشة دلوقتي ويرجع العناصر بأرقامها. استخدمه قبل أي ضغط.",
                    null, null));
            arr.put(tool("click", "يدوس على عنصر في الشاشة. استخدم رقم العنصر من read_screen، أو النص.",
                    new JSONObject()
                            .put("index", p("integer", "رقم العنصر من read_screen"))
                            .put("text", p("string", "نص العنصر لو الرقم مش متاح")),
                    null));
            arr.put(tool("type_text", "يكتب نص في خانة الكتابة النشطة.",
                    new JSONObject()
                            .put("text", p("string", "النص اللي هيتكتب"))
                            .put("submit", p("boolean", "لو true يدوس زرار البحث/الإرسال بعد الكتابة (اختياري)")),
                    new String[]{"text"}));
            arr.put(tool("press_key", "يدوس زرار نظام.",
                    new JSONObject().put("key", p("string", "back أو home أو recents أو notifications")),
                    new String[]{"key"}));
            arr.put(tool("scroll", "يعمل سكرول في الشاشة.",
                    new JSONObject().put("direction", p("string", "down أو up")),
                    new String[]{"direction"}));
            arr.put(tool("screenshot", "يصوّر الشاشة ويرجع مسار الصورة (وبيشوفها الموديل لو الخيار مفعّل).",
                    null, null));
            arr.put(tool("clipboard_get", "يقرا اللي متنسخ في الكليبورد.", null, null));
            arr.put(tool("clipboard_set", "يحط نص في الكليبورد.",
                    new JSONObject().put("text", p("string", "النص")), new String[]{"text"}));
            arr.put(tool("speak", "ينطق نص بصوت رفيق (لما تحب تقرا حاجة للمستخدم).",
                    new JSONObject().put("text", p("string", "النص")), new String[]{"text"}));
            arr.put(tool("device_info", "معلومات الجهاز: الموديل، النسخة، البطارية، المساحة، الشبكة.", null, null));
            arr.put(tool("set_timer", "يظبط مؤقت/منبه بعد عدد دقايق.",
                    new JSONObject()
                            .put("minutes", p("number", "عدد الدقايق (يقدر يكون كسر زي 0.5)"))
                            .put("label", p("string", "اسم المؤقت")),
                    new String[]{"minutes", "label"}));
            arr.put(tool("list_timers", "يعرض المؤقتات الشغالة.", null, null));
            arr.put(tool("cancel_timer", "يلغي مؤقت.",
                    new JSONObject().put("id", p("integer", "رقم المؤقت من list_timers")), new String[]{"id"}));
            arr.put(tool("uninstall_app", "يشيل تطبيق من الجهاز (خطير — بياخد تأكيد من المستخدم).",
                    new JSONObject().put("app", p("string", "اسم التطبيق أو اسم الحزمة")), new String[]{"app"}));
            arr.put(tool("open_settings", "يفتح شاشة إعدادات في النظام.",
                    new JSONObject()
                            .put("screen", p("string", "accessibility أو wifi أو bluetooth أو battery أو sound أو display أو tts أو notifications"))
                            .put("package", p("string", "اسم الحزمة لو عايز صفحة تطبيق معين (اختياري)")),
                    new String[]{"screen"}));
            arr.put(tool("read_notifications", "يقرا آخر الإشعارات اللي وصلت على الموبايل من أي تطبيق.",
                    new JSONObject()
                            .put("limit", p("integer", "عدد الإشعارات (1-30، الافتراضي 10)"))
                            .put("app", p("string", "فلترة باسم تطبيق أو جزء منه (اختياري)")),
                    null));
            JSONObject stepsProp = new JSONObject();
            stepsProp.put("type", "array");
            stepsProp.put("description", "مصفوفة خطوات بالشكل: [{\"tool\":\"open_app\",\"args\":{\"name\":\"يوتيوب\"}}]");
            JSONObject items = new JSONObject();
            items.put("type", "object");
            stepsProp.put("items", items);
            arr.put(tool("run_steps", "ينفذ سلسلة خطوات ورا بعض في نفس الدورة من غير رجوع للموديل بينهم (فتح تطبيق، بحث، ضغط، كتابة، استنى عنصر). استخدمه بدل ما تطلب أداة كل مرة.",
                    new JSONObject().put("steps", stepsProp), new String[]{"steps"}));
            arr.put(tool("wait_for", "يستنى نص/عنصر يظهر على الشاشة (بيفحص كل ~120 مللي) ويرجع أول ما يظهر بدل الانتظار الثابت.",
                    new JSONObject()
                            .put("text", p("string", "النص المطلوب ظهوره"))
                            .put("timeout_ms", p("integer", "أقصى وقت بالمللي (افتراضي 4000، وأقصى 15000)")),
                    new String[]{"text"}));
            arr.put(tool("find_and_open", "يدور على حاجة جوّه التطبيق ويفتحها: يكتب الكلمة في خانة البحث، يقرا النتايج، ويفتح أقرب واحد. استخدمه بدل type_text+click لما الاسم مش متأكد منه.",
                    new JSONObject()
                            .put("query", p("string", "الكلمة المفتاحية اللي هتتكتب في البحث"))
                            .put("what", p("string", "الحاجة المطلوبة بكلام المستخدم (اختياري)")),
                    new String[]{"query"}));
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
            if ("press_key".equals(name)) return pressKey(a.optString("key", ""));
            if ("scroll".equals(name)) return scroll(a.optString("direction", "down"));
            if ("screenshot".equals(name)) return screenshot();
            if ("clipboard_get".equals(name)) return clipGet();
            if ("clipboard_set".equals(name)) return clipSet(a.optString("text", ""));
            if ("speak".equals(name)) {
                tts.speak(a.optString("text", ""));
                return "نطقت النص.";
            }
            if ("device_info".equals(name)) return deviceInfo();
            if ("set_timer".equals(name)) return setTimer(a.optDouble("minutes", 0), a.optString("label", "مؤقت"));
            if ("list_timers".equals(name)) return listTimers();
            if ("cancel_timer".equals(name)) return cancelTimer(a.optInt("id", -1));
            if ("uninstall_app".equals(name)) return uninstall(a.optString("app", ""));
            if ("open_settings".equals(name)) return openSettings(a.optString("screen", ""), a.optString("package", ""));
            if ("read_notifications".equals(name)) return readNotifications(a);
            if ("find_and_open".equals(name)) return findAndOpen(a);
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
        return "فتحت " + best[0] + " (" + best[1] + ")";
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
        act.startActivity(i);
        MovementLog.add(act, "فتح لينك: " + u);
        return "فتحت اللينك: " + u;
    }

    // ---------------------------------------------------------- screen work

    private RafiqAccessibilityService acc() {
        return RafiqAccessibilityService.INSTANCE;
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
        if (looksLikeSend(target) && prefs.confirmBeforeSend()) {
            String stop = guardSend(target);
            if (stop != null) return stop;
        }
        if (!text.isEmpty()) {
            String r = s.clickText(text);
            MovementLog.add(act, "ضغط على نص: " + text);
            return r;
        }
        if (!a.has("index")) return "محتاج index من read_screen أو text.";
        String r = s.clickIndex(idx);
        MovementLog.add(act, "ضغط على عنصر #" + idx);
        if (looksLikeSend(target)) lastTyped = "";
        return r;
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
        if (a.optBoolean("submit", false)) {
            if (prefs.confirmBeforeSend()) {
                String stop = guardSend("إرسال");
                if (stop != null) return r + " | " + stop;
            }
            r += " | " + s.submit();
            lastTyped = "";
        }
        return r;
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
     * تأكيد إلزامي قبل أي إرسال باسم المستخدم.
     * بيرجع null لو المستخدم وافق، أو رسالة الاعتذار لو رفض.
     */
    private String guardSend(String target) {
        RafiqAccessibilityService s = acc();
        String pkg = s == null ? "" : s.currentPackage();
        String where = pkg.isEmpty() ? "التطبيق الحالي" : appLabelOf(pkg) + " (" + pkg + ")";
        String draft = lastTyped == null ? "" : lastTyped.trim();
        StringBuilder d = new StringBuilder();
        d.append("هيتبعت باسمك من ").append(where).append(":\n\n");
        if (draft.isEmpty()) {
            d.append("«").append(target).append("»\n\n");
        } else {
            d.append("«").append(draft.length() > 300 ? draft.substring(0, 300) + "…" : draft).append("»\n\n");
            d.append("الزرار: ").append(target).append("\n\n");
        }
        d.append("تبعت ولا ألغي؟");
        boolean ok = confirmer.confirm("تأكيد إرسال", d.toString());
        MovementLog.add(act, (ok ? "المستخدم وافق على الإرسال في " : "المستخدم رفض الإرسال في ") + where);
        if (!ok) return "المستخدم رفض الإرسال، ومبعتش حاجة. اسأله عايز يعدّل النص ولا يلغي.";
        return null;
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
     * روتين «دوّر وافتح»: خانة بحث → كتابة → نتايج → أقرب عنصر.
     * ممنوع يدوس على حاجة من غير تطابق.
     */
    private String findAndOpen(JSONObject a) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        if (!prefs.actOnBehalf()) return gateMsg();
        String query = a.optString("query", "").trim();
        if (query.isEmpty()) return "محتاج كلمة بحث.";

        s.describeScreen();
        int field = s.findSearchFieldIndex();
        if (field < 0) return "مفيش خانة بحث على الشاشة. اقرا الشاشة، أو اطلب من المستخدم يفتح شاشة البحث.";
        int fieldTop = s.boundsTopOf(field);

        List<String> tries = variants(query);
        List<String[]> lastCands = new ArrayList<>();

        for (int i = 0; i < tries.size(); i++) {
            String q = tries.get(i);
            s.clickIndex(field);
            s.setTextOn(field, q);
            s.submit();
            long deadline = System.currentTimeMillis() + 3500;
            List<String[]> cands = new ArrayList<>();
            while (System.currentTimeMillis() < deadline) {
                s.describeScreen();
                cands = s.clickableTexts(fieldTop);
                if (!cands.isEmpty() && bestScoreOf(q, cands) > 0) break;
                try {
                    Thread.sleep(120);
                } catch (InterruptedException e) {
                    return "اتلغى البحث.";
                }
            }
            lastCands = cands;
            int bestIdx = -1;
            int bestScore = 0;
            String bestText = "";
            for (String[] c : cands) {
                int sc = score(q, c[1]);
                if (sc > bestScore) {
                    bestScore = sc;
                    bestIdx = Integer.parseInt(c[0]);
                    bestText = c[1];
                }
            }
            if (bestScore > 0 && bestIdx >= 0) {
                String r = s.clickIndex(bestIdx);
                MovementLog.add(act, "بحث: " + q + " → " + bestText);
                return "فتحت «" + bestText + "» (نتيجة البحث عن \"" + q + "\"). " + r;
            }
            MovementLog.add(act, "بحث بدون نتيجة: " + q);
        }

        StringBuilder sb = new StringBuilder("مش لاقي \"" + query + "\" بعد " + tries.size() + " محاولات بحث. ");
        if (!lastCands.isEmpty()) {
            sb.append("أقرب اللي موجود على الشاشة: ");
            int n = 0;
            for (String[] c : lastCands) {
                if (n++ >= 5) break;
                sb.append(c[1]).append("، ");
            }
            sb.append("\nمدوستش على حاجة. اسأل المستخدم يختار.");
        } else {
            sb.append("ومفيش نتايج ظاهرة على الشاشة.");
        }
        return sb.toString();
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
        List<String> out = new ArrayList<>();
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return out;
        out.add(q);
        String[] parts = q.split("\\s+");
        if (parts.length > 2) {
            String two = parts[0] + " " + parts[1];
            if (!out.contains(two)) out.add(two);
        }
        StringBuilder noAl = new StringBuilder();
        for (String p : parts) {
            String w = p.startsWith("ال") && p.length() > 3 ? p.substring(2) : p;
            if (noAl.length() > 0) noAl.append(' ');
            noAl.append(w);
        }
        if (!out.contains(noAl.toString())) out.add(noAl.toString());
        return out;
    }

    /** تطابق نص نتيجة البحث مع الكلمة. */
    public static int score(String query, String candidate) {
        String c = norm(candidate);
        String q = norm(query);
        if (c.isEmpty() || q.isEmpty()) return 0;
        if (c.equals(q)) return 100;
        int sc = 0;
        if (c.startsWith(q)) sc += 10;
        for (String w : q.split("\\s+")) {
            if (w.length() < 2) continue;
            if (c.contains(w)) sc += 5;
        }
        return sc;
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
        String r = s.globalAction(action);
        MovementLog.add(act, "زرار: " + k);
        return r;
    }

    private String scroll(String dir) {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        boolean down = !"up".equalsIgnoreCase(dir);
        String r = s.scroll(down);
        MovementLog.add(act, "سكرول " + (down ? "لتحت" : "لفوق"));
        return r;
    }

    private String screenshot() {
        RafiqAccessibilityService s = acc();
        if (s == null) return noAcc();
        try {
            File dir = new File(act.getCacheDir(), "shots");
            File f = s.screenshot(dir);
            MovementLog.add(act, "تصوير الشاشة");
            return "صوّرت الشاشة: " + f.getAbsolutePath() + " (" + (f.length() / 1024) + "KB)";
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
        return Boolean.TRUE.equals(ok) ? "نسخت النص في الكليبورد." : "مش قادر أوصل للكليبورد.";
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
        return "ظبطت مؤقت \"" + label + "\" بعد " + (minutes < 1 ? (int) (minutes * 60) + " ثانية" : (int) minutes + " دقيقة")
                + " (رقمه " + id + ").";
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
        act.startActivity(i);
        MovementLog.add(act, "فتح إعدادات: " + (pkg.isEmpty() ? s : pkg));
        return "فتحت إعدادات " + (pkg.isEmpty() ? screen : pkg) + ".";
    }
}
