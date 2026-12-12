package com.rafiq.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** نتيجة آخر فحص لكل قدرة (بتتخزن على الجهاز). */
public class CapabilityStore {

    private static final String FILE = "rafiq_caps";
    private static final String KEY = "results";

    public static class Result {
        public boolean ran;
        public boolean ok;
        public long ms;
        public String err = "";
        public String at = "";
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private static JSONObject all(Context c) {
        try {
            return new JSONObject(sp(c).getString(KEY, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static void put(Context c, String id, boolean ok, long ms, String err) {
        try {
            JSONObject o = all(c);
            JSONObject e = new JSONObject();
            e.put("ok", ok);
            e.put("ms", ms);
            e.put("err", err == null ? "" : cut(err, 200));
            e.put("at", new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new Date()));
            o.put(id, e);
            sp(c).edit().putString(KEY, o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static Result get(Context c, String id) {
        Result r = new Result();
        JSONObject e = all(c).optJSONObject(id);
        if (e == null) return r;
        r.ran = true;
        r.ok = e.optBoolean("ok", false);
        r.ms = e.optLong("ms", 0);
        r.err = e.optString("err", "");
        r.at = e.optString("at", "");
        return r;
    }

    public static void clear(Context c) {
        sp(c).edit().remove(KEY).apply();
    }

    public static String statusAr(Result r) {
        if (!r.ran) return "مش متجربة";
        return r.ok ? "نجحت" : "فشلت";
    }

    private static String cut(String s, int n) {
        String v = s.replace('\n', ' ').trim();
        return v.length() <= n ? v : v.substring(0, n) + "…";
    }
}
