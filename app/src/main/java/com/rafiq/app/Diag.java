package com.rafiq.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** سجل تشخيص لآخر 20 طلب للموديل: كود الحالة، نوع الخطأ، وأول 200 حرف من الرد. */
public class Diag {

    private static final String FILE = "rafiq_diag";
    private static final String KEY = "entries";
    private static final int MAX = 20;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static void record(Context c, String model, int status, String error, String snippet, long ms) {
        try {
            SharedPreferences p = sp(c);
            JSONArray arr = new JSONArray(p.getString(KEY, "[]"));
            JSONObject o = new JSONObject();
            o.put("t", new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(new Date()));
            o.put("model", model == null ? "" : model);
            o.put("status", status);
            o.put("ms", ms);
            if (error != null && !error.isEmpty()) o.put("err", cut(error, 200));
            if (snippet != null && !snippet.isEmpty()) o.put("snip", cut(snippet, 200));
            arr.put(o);
            JSONArray out = new JSONArray();
            int start = Math.max(0, arr.length() - MAX);
            for (int i = start; i < arr.length(); i++) out.put(arr.getJSONObject(i));
            p.edit().putString(KEY, out.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** خطوة أداة: الاسم + نجحت/فشلت + الزمن + الخطأ. */
    public static void step(Context c, String tool, boolean ok, long ms, String err) {
        try {
            SharedPreferences p = sp(c);
            JSONArray arr = new JSONArray(p.getString(KEY, "[]"));
            JSONObject o = new JSONObject();
            o.put("t", new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(new Date()));
            o.put("model", "أداة:" + tool);
            o.put("status", ok ? 200 : 500);
            o.put("ms", ms);
            if (err != null && !err.isEmpty()) o.put("err", cut(err, 200));
            arr.put(o);
            JSONArray out = new JSONArray();
            int start = Math.max(0, arr.length() - MAX);
            for (int i = start; i < arr.length(); i++) out.put(arr.getJSONObject(i));
            p.edit().putString(KEY, out.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private static String cut(String s, int n) {
        String v = s.replace('\n', ' ').trim();
        return v.length() <= n ? v : v.substring(0, n) + "…";
    }

    public static List<String> lines(Context c) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString(KEY, "[]"));
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                StringBuilder sb = new StringBuilder();
                sb.append(o.optString("t")).append(" · ").append(o.optString("model"));
                sb.append(" · status=").append(o.optInt("status", -1));
                sb.append(" · ").append(o.optLong("ms", 0)).append("ms");
                String err = o.optString("err", "");
                if (!err.isEmpty()) sb.append("\n  خطأ: ").append(err);
                String snip = o.optString("snip", "");
                if (!snip.isEmpty()) sb.append("\n  رد: ").append(snip);
                out.add(sb.toString());
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static String dump(Context c) {
        List<String> l = lines(c);
        if (l.isEmpty()) return "مفيش طلبات مسجلة لسه.";
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append(s).append("\n\n");
        return sb.toString().trim();
    }

    public static void clear(Context c) {
        sp(c).edit().remove(KEY).apply();
    }
}
