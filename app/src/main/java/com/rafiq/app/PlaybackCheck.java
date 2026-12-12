package com.rafiq.app;

/**
 * هل التشغيل بدأ فعلاً؟ منطق نقي.
 * علامة التشغيل: زرار «إيقاف مؤقت/Pause» أو نص «بيشتغل/now playing».
 * علامة الوقوف: زرار «تشغيل/Play» بس من غير علامة تشغيل.
 */
public class PlaybackCheck {

    public static final int PLAYING = 1;
    public static final int PAUSED = 2;
    public static final int UNKNOWN = 0;

    private static final String[] PLAYING_KEYS = {
            "pause", "ايقاف مؤقت", "إيقاف مؤقت", "ايقاف موقت", "now playing", "بيشتغل",
            "شغال دلوقتي", "playing", "isPlaying"
    };

    private static final String[] PAUSED_KEYS = {
            "play", "تشغيل", "شغل"
    };

    public static int verdict(UiScreen s) {
        boolean paused = false;
        for (UiNode n : s.nodes) {
            String h = n.hay();
            if (Text.has(h, PLAYING_KEYS)) return PLAYING;
            if (Text.has(h, PAUSED_KEYS)) paused = true;
        }
        return paused ? PAUSED : UNKNOWN;
    }

    /** هل اسم العنصر ظاهر على الشاشة؟ */
    public static boolean showsTrack(UiScreen s, String track) {
        if (track == null || track.trim().isEmpty()) return false;
        for (UiNode n : s.nodes) {
            if (Text.score(track, n.text) > 0 || Text.score(track, n.desc) > 0) return true;
        }
        return false;
    }

    public static String wordAr(int verdict) {
        if (verdict == PLAYING) return "بيشتغل";
        if (verdict == PAUSED) return "واقف";
        return "مش معروف";
    }
}
