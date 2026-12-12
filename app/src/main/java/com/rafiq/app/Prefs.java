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

    public String provider() {
        return sp.getString("provider", "openai");
    }

    public void setProvider(String v) {
        sp.edit().putString("provider", v == null ? "openai" : v).apply();
    }

    /** الرابط بيتحدد من المزود؛ وبيتكتب يدوي في حالة "مخصص" بس. */
    public String baseUrl() {
        Providers.P p = Providers.get(provider());
        if (p.custom) {
            String custom = sp.getString("custom_base_url", "").trim();
            return custom.isEmpty() ? "http://localhost:11434/v1" : custom;
        }
        return p.baseUrl;
    }

    public String customBaseUrl() {
        return sp.getString("custom_base_url", "");
    }

    public void setCustomBaseUrl(String v) {
        sp.edit().putString("custom_base_url", v == null ? "" : v.trim()).apply();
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

    /** «اسألني قبل ما تبعت لحد تاني» — مقفول افتراضيًا. */
    /** تنبيه «مفيش صوت عربي» بيظهر مرة واحدة بس. */
    public boolean voiceHintShown() {
        return sp.getBoolean("voice_hint_shown", false);
    }

    public void setVoiceHintShown(boolean v) {
        sp.edit().putBoolean("voice_hint_shown", v).apply();
    }

    public boolean confirmBeforeSend() {
        return sp.getBoolean("confirm_before_send", false);
    }

    public void setConfirmBeforeSend(boolean v) {
        sp.edit().putBoolean("confirm_before_send", v).apply();
    }

    public boolean bgService() {
        return sp.getBoolean("bg_service", false);
    }

    public void setBgService(boolean v) {
        sp.edit().putBoolean("bg_service", v).apply();
    }

    public boolean bubble() {
        return sp.getBoolean("bubble", false);
    }

    public void setBubble(boolean v) {
        sp.edit().putBoolean("bubble", v).apply();
    }

    public boolean autoListen() {
        return sp.getBoolean("auto_listen", true);
    }

    public void setAutoListen(boolean v) {
        sp.edit().putBoolean("auto_listen", v).apply();
    }

    /** «ينفذ نيابة عني»: بيسمح للأدوات اللي بتضغط/تكتب في تطبيقات تانية. */
    public boolean actOnBehalf() {
        return sp.getBoolean("act_on_behalf", true);
    }

    public void setActOnBehalf(boolean v) {
        sp.edit().putBoolean("act_on_behalf", v).apply();
    }

    public void setTimers(String json) {
        sp.edit().putString("timers", json).apply();
    }

    public boolean configured() {
        return !apiKey().isEmpty() && !model().isEmpty() && !baseUrl().isEmpty();
    }
}
