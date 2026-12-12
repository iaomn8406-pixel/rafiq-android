package com.rafiq.app;

import java.util.HashMap;
import java.util.Map;

/** مفيش نفس المحاولة الفاشلة أكتر من مرتين — منطق نقي. */
public class RepeatGuard {

    private final int limit;
    private final Map<String, Integer> fails = new HashMap<>();

    public RepeatGuard(int limit) {
        this.limit = limit < 1 ? 1 : limit;
    }

    public static String sig(String tool, String argsJson) {
        String a = Text.norm(argsJson == null ? "" : argsJson);
        if (a.length() > 90) a = a.substring(0, 90);
        return Text.norm(tool) + "|" + a;
    }

    /** سجّل فشل. بيرجع true لو خلاص ممنوع نكرر. */
    public boolean fail(String sig) {
        int n = failsOf(sig) + 1;
        fails.put(sig, n);
        return n >= limit;
    }

    public boolean ok(String sig) {
        fails.remove(sig);
        return true;
    }

    public int failsOf(String sig) {
        Integer n = fails.get(sig);
        return n == null ? 0 : n;
    }

    public boolean blocked(String sig) {
        return failsOf(sig) >= limit;
    }

    public void reset() {
        fails.clear();
    }
}
