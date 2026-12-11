package com.rafiq.app;

import java.util.Locale;

/**
 * تقدير سريع لعدد الخطوات في طلب المستخدم (بالعربي المصري).
 * مش محلل لغوي — بس عشان نعرف لو الطلب فيه أكتر من أمر، فنكمّل بدل ما نوقف عند أول خطوة.
 */
public class PlanSplit {

    private static final String[] VERBS = {
            "افتح", "شغل", "ابعت", "ارسل", "أرسل", "اكتب", "دوس", "اضغط", "اقرا", "اقرأ",
            "صور", "ظبط", "امسح", "نزل", "سجل", "كلم", "اتصل", "ابحث", "دور", "رن",
            "انسخ", "الصق", "اقفل", "حول", "خلي", "اضف", "أضف", "احذف", "شيل", "رد",
            "قول", "سيب", "سجل", "اعمل", "جيب", "هات", "كمل", "افتحلي"
    };

    private static final String[] SEPARATORS = {
            "وبعدين", "بعدين", "بعد كده", "بعد ذلك", "، ثم", " ثم ", "وكمان", "و كمان", "; "
    };

    /** الأفعال بعد التطبيع ومن غير تكرار (اقرا/اقرأ بقة واحدة). */
    private static final String[] VERBS_N = uniqueVerbs();

    private static String[] uniqueVerbs() {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        for (String v : VERBS) set.add(norm(v));
        return set.toArray(new String[0]);
    }

    static String norm(String s) {
        if (s == null) return "";
        String v = s.replaceAll("[\\u064B-\\u0652\\u0670]", "");
        v = v.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه');
        return v.toLowerCase(Locale.ROOT);
    }

    /** عدد الخطوات المتوقع (1 إلى 5). */
    public static int count(String text) {
        if (text == null) return 1;
        String t = norm(text).trim();
        if (t.isEmpty()) return 1;

        int verbs = 0;
        for (String v : VERBS_N) {
            int found = 0;
            int p = 0;
            int idx;
            while ((idx = t.indexOf(v, p)) >= 0) {
                found++;
                p = idx + v.length();
                if (found >= 2) break;
            }
            if (found > 0) verbs += found;
        }
        // "افتحلي" فيها "افتح" — متتحسبش مرتين
        if (t.contains("افتحلي")) verbs = Math.max(1, verbs - 1);

        int seps = 0;
        for (String s : SEPARATORS) {
            int p = 0;
            while ((p = t.indexOf(norm(s), p)) >= 0) {
                seps++;
                p += s.length();
            }
        }

        int n = Math.max(verbs, seps + 1);
        if (n < 1) n = 1;
        if (n > 5) n = 5;
        return n;
    }

    /** هل الطلب فيه أكتر من أمر؟ */
    public static boolean multiStep(String text) {
        return count(text) > 1;
    }
}
