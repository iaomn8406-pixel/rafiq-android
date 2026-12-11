package com.rafiq.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** سجل كل حركة بتحصل على الجهاز. */
public class MovementLog {
    private static final String KEY = "log";
    private static final int MAX = 200;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("rafiq_log", Context.MODE_PRIVATE);
    }

    public static void add(Context c, String line) {
        try {
            SharedPreferences p = sp(c);
            JSONArray arr = new JSONArray(p.getString(KEY, "[]"));
            String time = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
            arr.put(time + "  " + line);
            JSONArray out = new JSONArray();
            int start = Math.max(0, arr.length() - MAX);
            for (int i = start; i < arr.length(); i++) out.put(arr.getString(i));
            p.edit().putString(KEY, out.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static List<String> recent(Context c, int n) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString(KEY, "[]"));
            int start = Math.max(0, arr.length() - n);
            for (int i = start; i < arr.length(); i++) out.add(arr.getString(i));
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void clear(Context c) {
        sp(c).edit().remove(KEY).apply();
    }
}
