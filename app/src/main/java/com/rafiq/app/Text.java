package com.rafiq.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** أدوات نص عربية/إنجليزية مشتركة (من غير أي اعتماد على أندرويد — بتتختبر على JVM). */
public class Text {

    public static String norm(String s) {
        if (s == null) return "";
        String v = s.replaceAll("[\\u064B-\\u0652\\u0670]", "");
        v = v.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه');
        return v.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    public static boolean has(String hay, String[] keys) {
        if (hay == null) return false;
        String h = norm(hay);
        for (String k : keys) {
            if (h.contains(norm(k))) return true;
        }
        return false;
    }

    /** كلمات البحث جوه التطبيقات. */
    private static final String[] SEARCH = {
            "search", "find", "بحث", "ابحث", "دور", "لاقي", "استعلام", "query"
    };

    /** قوائم «المزيد/⋮». */
    private static final String[] MORE = {
            "more options", "more", "المزيد", "خيارات اضافيه", "خيارات إضافية", "overflower", "overflow"
    };

    public static boolean isSearchWord(String s) {
        return has(s, SEARCH);
    }

    public static boolean isMoreWord(String s) {
        return has(s, MORE);
    }

    /** تطابق نص نتيجة البحث مع الكلمة (0 = مفيش). */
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

    /** صياغات بديلة للبحث (الاسم كامل، أول كلمتين، من غير «ال»). */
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
}
