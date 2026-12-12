package com.rafiq.app;

import java.util.ArrayList;
import java.util.List;

/**
 * سجل القدرات: كل أداة في المخطط وطريقة تأكيدها.
 * kind: SELF = الفحص الذاتي بيقدر يجربها، DEVICE = محتاجة استخدام حقيقي، MODEL = محتاجة موديل.
 */
public class Capabilities {

    public static final String SELF = "SELF";
    public static final String DEVICE = "DEVICE";

    public static class Cap {
        public final String id;
        public final String label;
        public final String how;
        public final String kind;

        Cap(String id, String label, String how, String kind) {
            this.id = id;
            this.label = label;
            this.how = how;
            this.kind = kind;
        }
    }

    private static final List<Cap> ALL = new ArrayList<>();

    private static void add(String id, String label, String how, String kind) {
        ALL.add(new Cap(id, label, how, kind));
    }

    static {
        // فحص ذاتي
        add("acc_service", "خدمة الوصول", "الخدمة مفعّلة والقراءة بترجع عناصر", SELF);
        add("read_screen", "قراءة الشاشة", "بنعدّ العناصر اللي اتقرت (لازم > 0)", SELF);
        add("list_apps", "قائمة التطبيقات", "بنعدّ التطبيقات المثبتة (لازم > 0)", SELF);
        add("open_app", "فتح تطبيق والرجوع", "بنفتح الإعدادات ونتأكد إنها بقت قدامنا، وبعدين نرجع", SELF);
        add("screenshot", "تصوير الشاشة", "بنصوّر ونتأكد إن حجم الملف > 0", SELF);
        add("notifications", "قراءة الإشعارات", "بنقرا آخر إشعار من أي تطبيق", SELF);
        add("tts", "النطق", "محرك الصوت جاهز وفيه صوت عربي", SELF);
        add("model", "الاتصال بالموديل", "بنضرب /models ونتأكد من الرد", SELF);
        add("settings_open", "فتح إعدادات النظام", "بنفتح شاشة إعدادات ونتأكد إن الحزمة اتغيرت", SELF);

        // محتاجة استخدام حقيقي على الشاشة
        add("click", "الدوس على عنصر", "بنقارن الشاشة قبل وبعد الدوس", DEVICE);
        add("type_text", "الكتابة في خانة", "بنقرا خانة الكتابة ونتأكد إن النص وصل", DEVICE);
        add("scroll", "السكرول", "بنقارن الشاشة قبل وبعد السكرول", DEVICE);
        add("press_key", "أزرار النظام (رجوع/رئيسية)", "بنشوف الحزمة/الشاشة اتغيرت ولا لأ", DEVICE);
        add("find_and_open", "البحث جوه تطبيق", "خانة/أيقونة/قائمة ⋮/سحب + أول نتيجة", DEVICE);
        add("play_item", "تشغيل أغنية/فيديو", "علامة تشغيل (Pause/now playing) على الشاشة", DEVICE);
        add("send_message", "إرسال رسالة", "خانة الكتابة فضيت + النص ظاهر في الشات", DEVICE);
        add("clipboard_get", "قراءة الكليبورد", "بننسخ نص وبعدين نقراه ونقارن", DEVICE);
        add("clipboard_set", "النسخ للكليبورد", "بننسخ ونقرا للتأكد", DEVICE);
        add("open_url", "فتح لينك", "بنشوف الحزمة بقت المتصفح", DEVICE);
        add("device_info", "معلومات الجهاز", "قراءة مباشرة (مفيش تنفيذ)", DEVICE);
        add("timers", "المؤقتات (ضبط/عرض/إلغاء)", "الحالة بتتخزن محليًا وبتتقري تاني", DEVICE);
        add("uninstall_app", "إزالة تطبيق", "بتفتح شاشة النظام — التأكيد بإيد المستخدم", DEVICE);
        add("wait_for", "الانتظار لنص", "بيفحص الشاشة كل 100 مللي ويرجع الوقت", DEVICE);
        add("run_steps", "سلسلة خطوات", "كل خطوة بترجع نتيجتها لوحدها", DEVICE);
    }

    public static List<Cap> all() {
        return ALL;
    }

    public static Cap byId(String id) {
        for (Cap c : ALL) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    public static int count() {
        return ALL.size();
    }

    /** ربط اسم الأداة في المخطط بالقدرة اللي بتغطيها. */
    public static String capIdForTool(String tool) {
        if (tool == null) return null;
        if ("open_app".equals(tool) || "list_apps".equals(tool) || "open_url".equals(tool)
                || "read_screen".equals(tool) || "click".equals(tool) || "type_text".equals(tool)
                || "send_message".equals(tool) || "press_key".equals(tool) || "scroll".equals(tool)
                || "screenshot".equals(tool) || "clipboard_get".equals(tool)
                || "clipboard_set".equals(tool) || "device_info".equals(tool)
                || "uninstall_app".equals(tool) || "play_item".equals(tool)
                || "run_steps".equals(tool)
                || "wait_for".equals(tool) || "find_and_open".equals(tool)) return tool;
        if ("speak".equals(tool)) return "tts";
        if ("read_notifications".equals(tool)) return "notifications";
        if ("set_timer".equals(tool) || "list_timers".equals(tool) || "cancel_timer".equals(tool)) return "timers";
        if ("open_settings".equals(tool)) return "settings_open";
        return null;
    }

    public static List<Cap> selfCheckable() {
        List<Cap> out = new ArrayList<>();
        for (Cap c : ALL) if (SELF.equals(c.kind)) out.add(c);
        return out;
    }
}
