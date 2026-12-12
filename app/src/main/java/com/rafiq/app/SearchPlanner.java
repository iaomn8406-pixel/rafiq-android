package com.rafiq.app;

/**
 * خطة البحث جوه أي تطبيق — منطق نقي (بيتختبر على JVM).
 * الترتيب: خانة بحث ظاهرة ← أيقونة بحث ← قائمة ⋮/More options ← سحب لتحت.
 * مفيش أي دوس على عنصر من غير هدف واضح.
 */
public class SearchPlanner {

    public static final int STEP_TYPE = 1;        // نكتب في خانة بحث ظاهرة
    public static final int STEP_TAP_SEARCH = 2;  // ندوس على أيقونة/عنصر بحث
    public static final int STEP_OPEN_MORE = 3;   // نفتح قائمة ⋮
    public static final int STEP_CLOSE_MENU = 4;  // القائمة اتفتحت ومفيش بحث → نقفلها
    public static final int STEP_SWIPE = 5;       // نسحب لتحت يمكن يظهر بحث
    public static final int STEP_NONE = 6;        // التطبيق مفيهوش بحث

    public static class Decision {
        public int step;
        public int index = -1;
        public String note = "";

        Decision(int step, int index, String note) {
            this.step = step;
            this.index = index;
            this.note = note;
        }

        public String toString() {
            return "step=" + step + " index=" + index + " (" + note + ")";
        }
    }

    /** خانة بحث ظاهرة، أو أيقونة بحث. */
    private static Decision directSearch(UiScreen s) {
        UiNode bestField = null;
        int bestFieldScore = -1;
        for (UiNode n : s.nodes) {
            if (!n.editable) continue;
            int sc = 0;
            String h = n.hay();
            if (Text.isSearchWord(h)) sc += 10;
            if (Text.has(n.viewId, new String[]{"search", "query", "searchbar", "search_src_text"})) sc += 6;
            if (n.top < 400) sc += 1;
            if (sc > bestFieldScore) {
                bestFieldScore = sc;
                bestField = n;
            }
        }
        if (bestField != null && bestFieldScore >= 10) {
            return new Decision(STEP_TYPE, bestField.index, "خانة بحث ظاهرة: " + one(bestField));
        }
        UiNode icon = null;
        int bestIcon = 0;
        for (UiNode n : s.nodes) {
            if (n.editable || !n.clickable) continue;
            if (!Text.isSearchWord(n.hay())) continue;
            int sc = 5 + (n.top < 400 ? 2 : 0);
            if (sc > bestIcon) {
                bestIcon = sc;
                icon = n;
            }
        }
        if (icon != null) {
            return new Decision(STEP_TAP_SEARCH, icon.index, "أيقونة بحث: " + one(icon));
        }
        return null;
    }

    private static Decision moreOptions(UiScreen s) {
        for (UiNode n : s.nodes) {
            if (!n.clickable || n.editable) continue;
            String h = n.hay();
            if (!Text.isMoreWord(h)) continue;
            if (Text.isSearchWord(h)) continue; // ده بحث مش قائمة
            return new Decision(STEP_OPEN_MORE, n.index, "قائمة المزيد: " + one(n));
        }
        return null;
    }

    /**
     * الخطوة الجاية للوصول لخانة البحث.
     * moreOpened: عدد مرات ما فتحنا قائمة ⋮ (0 = لسه، 1 = القائمة مفتوحة، 2 = جربنا وقفلناها).
     * swiped: جربنا السحب لتحت؟
     */
    public static Decision findSearch(UiScreen s, int moreOpened, boolean swiped) {
        Decision d = directSearch(s);
        if (d != null) return d;
        if (moreOpened == 0) {
            d = moreOptions(s);
            if (d != null) return d;
        }
        if (moreOpened == 1) {
            return new Decision(STEP_CLOSE_MENU, -1, "القائمة اتفتحت ومفيش بحث جواها — هقفلها");
        }
        if (!swiped) {
            return new Decision(STEP_SWIPE, -1, "هسحب الشاشة لتحت يمكن يظهر بحث");
        }
        return new Decision(STEP_NONE, -1, "التطبيق ده مفيهوش بحث واضح");
    }

    /** أول نتيجة بحث تحت خانة البحث. */
    public static Decision pickResult(UiScreen s, String query) {
        int minY = s.firstEditableTop();
        UiNode best = null;
        int bestScore = 0;
        for (UiNode n : s.nodes) {
            if (!n.clickable || n.editable) continue;
            String label = (n.text == null || n.text.trim().isEmpty()) ? n.desc : n.text;
            if (label == null || label.trim().isEmpty()) continue;
            if (minY > 0 && n.top <= minY) continue;
            if (Text.isSearchWord(n.hay()) || Text.isMoreWord(n.hay())) continue;
            int sc = Text.score(query, label);
            if (sc > bestScore) {
                bestScore = sc;
                best = n;
            }
        }
        if (best == null) return null;
        return new Decision(STEP_TAP_SEARCH, best.index, "أول نتيجة: " + one(best) + " (score " + bestScore + ")");
    }

    /** في عناصر قابلة للضغط تحت خانة البحث؟ (يعني البحث رجّع نتايج) */
    public static int resultCount(UiScreen s) {
        int minY = s.firstEditableTop();
        int n = 0;
        for (UiNode x : s.nodes) {
            if (!x.clickable || x.editable) continue;
            if (minY > 0 && x.top <= minY) continue;
            String label = (x.text == null || x.text.trim().isEmpty()) ? x.desc : x.text;
            if (label == null || label.trim().isEmpty()) continue;
            if (Text.isSearchWord(x.hay()) || Text.isMoreWord(x.hay())) continue;
            n++;
        }
        return n;
    }

    private static String one(UiNode n) {
        String t = (n.text == null ? "" : n.text).trim();
        if (t.isEmpty()) t = (n.desc == null ? "" : n.desc).trim();
        if (t.isEmpty()) t = n.viewId == null ? "" : n.viewId;
        return t.length() > 40 ? t.substring(0, 40) + "…" : t;
    }
}
