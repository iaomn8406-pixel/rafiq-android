package com.rafiq.app;

/** تأكيد إن الحركة عملت حاجة فعلاً — منطق نقي (بيتختبر على JVM). */
public class Verify {

    /** بصمة الشاشة: الحزمة + كل النصوص الظاهرة. */
    public static String signature(UiScreen s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.pkg == null ? "" : s.pkg);
        for (UiNode n : s.nodes) {
            String t = (n.text == null ? "" : n.text).trim();
            String d = (n.desc == null ? "" : n.desc).trim();
            if (t.isEmpty() && d.isEmpty()) continue;
            sb.append('|').append(t).append('/').append(d);
            if (sb.length() > 4000) break;
        }
        return sb.toString();
    }

    /** الشاشة اتغيرت؟ */
    public static boolean changed(UiScreen before, UiScreen after) {
        if (after == null || after.nodes.isEmpty()) return false;
        if (before == null) return true;
        return !signature(before).equals(signature(after));
    }

    /** التطبيق ده هو اللي قدام المستخدم دلوقتي؟ */
    public static boolean inForeground(UiScreen s, String pkg) {
        if (s == null || pkg == null || pkg.trim().isEmpty()) return false;
        return s.pkg != null && s.pkg.equalsIgnoreCase(pkg.trim());
    }

    /** نص معين ظاهر على الشاشة؟ */
    public static boolean hasText(UiScreen s, String text) {
        if (s == null || text == null || text.trim().isEmpty()) return false;
        for (UiNode n : s.nodes) {
            if (Text.score(text, n.text) > 0 || Text.score(text, n.desc) > 0) return true;
        }
        return false;
    }

    /** خانة الكتابة فيها النص فعلاً؟ */
    public static boolean fieldHas(UiScreen s, String text) {
        if (s == null || text == null || text.trim().isEmpty()) return false;
        String probe = Text.norm(text);
        if (probe.length() > 24) probe = probe.substring(0, 24);
        for (UiNode n : s.nodes) {
            if (!n.editable) continue;
            if (Text.norm(n.text).contains(probe)) return true;
        }
        return false;
    }
}
