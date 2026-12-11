package com.rafiq.app;

import android.content.Context;
import android.content.SharedPreferences;

/** تخزين إعدادات رفيق على الجهاز فقط. */
public class Prefs {
    private static final String FILE = "rafiq_prefs";
    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String baseUrl() {
        return sp.getString("base_url", "https://api.openai.com/v1");
    }

    public void setBaseUrl(String v) {
        sp.edit().putString("base_url", v.trim()).apply();
    }

    public String apiKey() {
        return sp.getString("api_key", "");
    }

    public void setApiKey(String v) {
        sp.edit().putString("api_key", v.trim()).apply();
    }

    public String model() {
        return sp.getString("model", "gpt-4o-mini");
    }

    public void setModel(String v) {
        sp.edit().putString("model", v.trim()).apply();
    }

    public boolean vision() {
        return sp.getBoolean("vision", true);
    }

    public void setVision(boolean v) {
        sp.edit().putBoolean("vision", v).apply();
    }

    public boolean muted() {
        return sp.getBoolean("muted", false);
    }

    public void setMuted(boolean v) {
        sp.edit().putBoolean("muted", v).apply();
    }

    public String voice() {
        return sp.getString("voice", "");
    }

    public void setVoice(String v) {
        sp.edit().putString("voice", v == null ? "" : v).apply();
    }

    public float speed() {
        return sp.getFloat("speed", 1.0f);
    }

    public void setSpeed(float v) {
        sp.edit().putFloat("speed", v).apply();
    }

    public String history() {
        return sp.getString("history", "[]");
    }

    public void setHistory(String json) {
        sp.edit().putString("history", json).apply();
    }

    public boolean welcomed() {
        return sp.getBoolean("welcomed", false);
    }

    public void setWelcomed() {
        sp.edit().putBoolean("welcomed", true).apply();
    }

    public String timers() {
        return sp.getString("timers", "[]");
    }

    public void setTimers(String json) {
        sp.edit().putString("timers", json).apply();
    }

    public boolean configured() {
        return !apiKey().isEmpty() && !model().isEmpty() && !baseUrl().isEmpty();
    }
}
