package com.rafiq.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * يفهم الطلب كوحدة واحدة: التطبيق + الفعل + العنصر، ويفصل الجزء اللي مش واضح.
 * منطق نقي — بيتختبر على JVM. الجملة المخلوطة عربي/إنجليزي بتتقري زي ما هي.
 */
public class RequestParser {

    public static final String PLAY = "PLAY";
    public static final String SEARCH = "SEARCH";
    public static final String OPEN = "OPEN";
    public static final String SEND = "SEND";

    public static class Parsed {
        public String app = "";
        public String action = "";
        public String item = "";
        public String unclear = "";
        public String understoodAr = "";

        public boolean needsQuestion() {
            return !unclear.isEmpty();
        }

        public boolean found() {
            return !app.isEmpty() || !action.isEmpty() || !item.isEmpty();
        }
    }

    /** أسماء تطبيقات شايعة (بالإنجليزي والعربي) — بتتقرا من نص المستخدم. */
    private static final String[] KNOWN_APPS = {
            "samsung music", "samsung notes", "samsung internet", "samsung", "whatsapp", "واتساب",
            "telegram", "تليجرام", "youtube", "يوتيوب", "spotify", "سبوتيفاي", "instagram", "انستجرام",
            "facebook", "فيسبوك", "tiktok", "تيك توك", "chrome", "كروم", "gmail", "جيميل",
            "google maps", "maps", "خرايط", "الخرايط", "camera", "كاميرا", "gallery", "المعرض",
            "settings", "الاعدادات", "clock", "الساعه", "calculator", "الاله الحاسبه",
            "phone", "التليفون", "messages", "الرسايل", "netflix", "نتفليكس", "soundcloud",
            "shazam", "انا غلطان", "voicenotes"
    };

    private static final String[] PLAY_KEYS = {
            "شغل", "شغلي", "اغني", "اغنيه", "أغنية", "اغنية", "سمع", "سمعني", "play", "song",
            "track", "شيله", "شيلة", "موسيقي", "موسيقى"
    };

    private static final String[] SEARCH_KEYS = {
            "دور", "ابحث", "بحث", "هات", "جيب", "search", "find", "لاقي"
    };

    private static final String[] OPEN_KEYS = {
            "افتح", "افتحلي", "ادخل", "open", "launch"
    };

    private static final String[] SEND_KEYS = {
            "ابعت", "ارسل", "أرسل", "send", "message", "كلم"
    };

    private static final String[] ITEM_LEAD = {
            "اغنية", "اغنيه", "أغنية", "song", "track", "فيديو", "video", "مقطع", "شيله", "شيلة",
            "اسمها", "اسمه", "بتاعة", "بتاع", "عن", "على", "ل"
    };

    /** كلمات بتخص الفعل نفسه (مش جزء من الاسم) — متتحسبش «جزء مش واضح». */
    private static final String[] NEUTRAL = {
            "رساله", "رسالة", "message", "messages", "sms", "شات", "chat", "مكالمه", "مكالمة", "call"
    };

    /** أفعال لو ظهرت في الجزء الفاضل يبقى فيه طلب تاني مش مفهوم. */
    private static final String[] VERBISH = {
            "اعمل", "اعملي", "ظبط", "ظبطلي", "خلي", "كمل", "رتب", "نضف", "جرب", "حاول", "شوف", "بص"
    };

    private static final String[] FILLER = {
            "عشان", "علشان", "عايز", "عاوز", "عايزه", "من", "في", "ف", "على", "علي", "الى", "إلى",
            "ل", "يا", "رفيق", "كده", "دلوقتي", "بليز", "please", "now", "المهم", "وكمان", "و",
            "بعدين", "ثم", "بعد", "كمان", "لو", "سمحت", "ممكن", "لي", "عندي", "عندك", "ال"
    };

    public static Parsed parse(String text) {
        return parse(text, null);
    }

    /** appNames: أسماء تطبيقات الجهاز الفعلية (اختياري). */
    public static Parsed parse(String text, List<String> appNames) {
        Parsed p = new Parsed();
        if (text == null || text.trim().isEmpty()) return p;
        String raw = text.trim();
        String n = Text.norm(raw);

        // 1) التطبيق: أطول تطابق من القايمة المعروفة + تطبيقات الجهاز
        List<String> apps = new ArrayList<>(Arrays.asList(KNOWN_APPS));
        if (appNames != null) {
            for (String a : appNames) {
                if (a != null && a.trim().length() > 1) apps.add(a.trim());
            }
        }
        String bestApp = "";
        for (String a : apps) {
            String na = Text.norm(a);
            if (na.length() < 3) continue;
            if (n.contains(na) && na.length() > Text.norm(bestApp).length()) bestApp = a;
        }
        p.app = titleCase(bestApp);

        // 2) العنصر: بين علامات تنصيص، أو بعد كلمة «أغنية/عن/على»، أو كلمات إنجليزي متتالية
        p.item = findItem(raw, n, p.app);

        // 3) الفعل
        boolean play = Text.has(n, PLAY_KEYS);
        boolean send = Text.has(n, SEND_KEYS);
        boolean search = Text.has(n, SEARCH_KEYS);
        boolean open = Text.has(n, OPEN_KEYS);
        if (play && !p.item.isEmpty()) p.action = PLAY;
        else if (play) p.action = PLAY;
        else if (send) p.action = SEND;
        else if (search) p.action = SEARCH;
        else if (open) p.action = OPEN;

        // 4) الجزء اللي مش واضح = اللي فضل بعد شيل التطبيق والفعل والعنصر والحشو
        p.unclear = leftover(n, p, play, send, search, open);

        // 5) صياغة «فهمت»
        StringBuilder u = new StringBuilder();
        if (!p.app.isEmpty()) u.append("تفتح ").append(p.app);
        if (PLAY.equals(p.action) && !p.item.isEmpty()) {
            u.append(u.length() > 0 ? " وتشغل " : "تشغل ").append("«").append(p.item).append("»");
        } else if (!p.item.isEmpty()) {
            u.append(u.length() > 0 ? " وتدور على " : "تدور على ").append("«").append(p.item).append("»");
        }
        if (u.length() == 0 && !p.action.isEmpty()) u.append("تنفذ طلب ").append(p.action);
        p.understoodAr = u.toString();
        return p;
    }

    private static String findItem(String raw, String n, String app) {
        // 1) بين علامات تنصيص
        String[] pairs = {"«", "»", "\"", "\"", "'", "'", "\u201c", "\u201d"};
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            int a = raw.indexOf(pairs[i]);
            int b = a < 0 ? -1 : raw.indexOf(pairs[i + 1], a + 1);
            if (a >= 0 && b > a + 1) return raw.substring(a + 1, b).trim();
        }
        String na = Text.norm(app);
        // 2) كلمات إنجليزي متتالية (مش جزء من اسم التطبيق) — زي «after party»
        java.util.List<String> latin = new java.util.ArrayList<>();
        for (String w : n.split("\\s+")) {
            if (w.matches("[a-z0-9'&-]+") && w.length() > 1) latin.add(w);
        }
        if (!na.isEmpty()) {
            java.util.List<String> appWords = java.util.Arrays.asList(na.split("\\s+"));
            while (!latin.isEmpty() && appWords.contains(latin.get(0))) latin.remove(0);
        }
        java.util.List<String> cleaned = new java.util.ArrayList<>();
        for (String w : latin) {
            if (isActionWord(w)) continue;
            cleaned.add(w);
        }
        if (!cleaned.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String w : cleaned) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(w);
            }
            String cand = sb.toString().trim();
            if (cand.length() > 1) return cand;
        }
        // 3) بعد كلمة دلالة عربي: «اغنية بعد الفرح» / «عن كذا» / «ل ماما»
        String[] tokens = n.split("\\s+");
        java.util.List<String> appWords = na.isEmpty()
                ? new java.util.ArrayList<String>()
                : java.util.Arrays.asList(na.split("\\s+"));
        for (int i = 0; i < tokens.length - 1; i++) {
            String t = tokens[i];
            boolean lead = false;
            for (String k : ITEM_LEAD) {
                if (Text.norm(t).equals(Text.norm(k)) || Text.norm(t).equals(Text.norm(k) + "ة")) {
                    lead = true;
                    break;
                }
            }
            if (!lead) continue;
            StringBuilder sb = new StringBuilder();
            for (int j = i + 1; j < tokens.length && j <= i + 4; j++) {
                String w = tokens[j];
                if (appWords.contains(w)) break;
                if (isActionWord(w)) break;
                if (sb.length() > 0) sb.append(' ');
                sb.append(w);
            }
            String cand = sb.toString().trim();
            if (cand.length() > 1) return cand;
        }
        return "";
    }

    private static String leftover(String n, Parsed p, boolean play, boolean send, boolean search, boolean open) {
        List<String> words = new ArrayList<>(Arrays.asList(n.split("\\s+")));
        List<String> appWords = new ArrayList<>();
        if (!p.app.isEmpty()) appWords.addAll(Arrays.asList(Text.norm(p.app).split("\\s+")));
        List<String> itemWords = new ArrayList<>();
        if (!p.item.isEmpty()) itemWords.addAll(Arrays.asList(Text.norm(p.item).split("\\s+")));
        List<String> rest = new ArrayList<>();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (appWords.contains(w) || itemWords.contains(w)) continue;
            if (isFiller(w)) continue;
            if (Text.has(w, NEUTRAL)) continue;
            if (isActionWord(w)) continue;
            if (w.matches("\\d+")) continue;
            rest.add(w);
        }
        if (rest.isEmpty()) return "";
        boolean verbish = false;
        for (String w : rest) {
            if (Text.has(w, VERBISH)) verbish = true;
        }
        if (rest.size() < 2 && !verbish) return "";
        StringBuilder sb = new StringBuilder();
        for (String w : rest) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
        }
        String out = sb.toString().trim();
        return out.length() > 60 ? out.substring(0, 60) + "…" : out;
    }

    private static boolean isActionWord(String w) {
        String x = Text.norm(w);
        if (x.isEmpty()) return false;
        for (String k : PLAY_KEYS) if (x.contains(Text.norm(k))) return true;
        for (String k : SEARCH_KEYS) if (x.contains(Text.norm(k))) return true;
        for (String k : OPEN_KEYS) if (x.contains(Text.norm(k))) return true;
        for (String k : SEND_KEYS) if (x.contains(Text.norm(k))) return true;
        return false;
    }

    private static boolean isFiller(String w) {
        String x = Text.norm(w);
        if (x.isEmpty()) return true;
        for (String f : FILLER) if (x.equals(Text.norm(f))) return true;
        return false;
    }

    private static String titleCase(String s) {
        if (s == null || s.isEmpty()) return "";
        if (s.matches("[a-z ]+")) {
            StringBuilder sb = new StringBuilder();
            for (String w : s.split(" ")) {
                if (w.isEmpty()) continue;
                if (sb.length() > 0) sb.append(' ');
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
            return sb.toString();
        }
        return s;
    }
}
