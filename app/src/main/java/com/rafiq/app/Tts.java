package com.rafiq.app;

import android.content.Context;
import android.os.Build;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** كل التعامل مع الصوت في مكان واحد (TTS). */
public class Tts implements TextToSpeech.OnInitListener {

    public interface Listener {
        void onReady(boolean ok, String error);

        void onSpeaking(boolean speaking);
    }

    public static volatile Tts shared;

    private TextToSpeech tts;
    private boolean ready;
    private boolean failed;
    private boolean arabicOk;
    private Listener listener;
    private String voiceName = "";
    private float speed = 1.0f;
    private boolean muted;
    private String pending;
    private int utt = 0;

    public void init(Context ctx, Listener l) {
        this.listener = l;
        if (shared == null) shared = this;
        tts = new TextToSpeech(ctx.getApplicationContext(), this);
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) {
            failed = true;
            if (listener != null) listener.onReady(false, "محرك الصوت مش متاح على الجهاز.");
            return;
        }
        ready = true;
        arabicOk = hasArabicVoice(tts);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                if (listener != null) listener.onSpeaking(true);
            }

            @Override
            public void onDone(String utteranceId) {
                if (listener != null) listener.onSpeaking(false);
            }

            @Override
            public void onError(String utteranceId) {
                if (listener != null) listener.onSpeaking(false);
            }
        });
        applyVoice();
        if (listener != null) listener.onReady(true, null);
        if (pending != null) {
            String p = pending;
            pending = null;
            speak(p);
        }
    }

    public void applySettings(String voiceName, float speed, boolean muted) {
        this.voiceName = voiceName == null ? "" : voiceName;
        this.speed = speed <= 0 ? 1.0f : speed;
        this.muted = muted;
        applyVoice();
    }

    private void applyVoice() {
        if (!ready || tts == null) return;
        tts.setSpeechRate(speed);
        tts.setPitch(1.0f);
        Voice chosen = null;
        if (!voiceName.isEmpty()) {
            try {
                Set<Voice> vs = tts.getVoices();
                if (vs != null) {
                    for (Voice v : vs) {
                        if (v.getName().equals(voiceName)) {
                            chosen = v;
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (chosen != null) {
            try {
                tts.setVoice(chosen);
            } catch (Exception ignored) {
            }
            return;
        }
        Locale ar = new Locale("ar", "EG");
        int res = tts.setLanguage(ar);
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            // مفيش عربي: نسيب اللغة زي ما هي بدل ما نرد بإنجليزي من غير ما المستخدم يختار
            tts.setLanguage(Locale.getDefault());
        }
    }

    public void speak(String text) {
        if (text == null) return;
        String clean = text.trim();
        if (clean.isEmpty()) return;
        if (muted) return;
        // لو مفيش صوت عربي على الجهاز ومفيش صوت متختار: منردّش بإنجليزي من غير ما المستخدم يختار
        if (ready && !arabicOk && voiceName.isEmpty()) return;
        if (!ready) {
            pending = clean;
            return;
        }
        applyVoice();
        utt++;
        tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "rafiq-" + utt);
    }

    public void stop() {
        pending = null;
        if (ready && tts != null) {
            try {
                tts.stop();
            } catch (Exception ignored) {
            }
        }
    }

    public void shutdown() {
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {
            }
        }
        if (shared == this) shared = null;
    }

    public boolean ready() {
        return ready && !failed;
    }

    public boolean arabicOk() {
        return arabicOk;
    }

    /** أصوات الجهاز: {name, label}. */
    public static List<String[]> voices(TextToSpeech t) {
        List<String[]> out = new ArrayList<>();
        if (t == null) return out;
        try {
            Set<Voice> vs = t.getVoices();
            if (vs == null) return out;
            for (Voice v : vs) {
                if (Build.VERSION.SDK_INT >= 21) {
                    try {
                        if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
                            continue;
                    } catch (Exception ignored) {
                    }
                }
                Locale l = v.getLocale();
                String label = l.getDisplayName() + " — " + v.getName();
                out.add(new String[]{v.getName(), label});
            }
        } catch (Exception ignored) {
        }
        Collections.sort(out, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                boolean aa = isArabicName(a[0]), bb = isArabicName(b[0]);
                if (aa != bb) return aa ? -1 : 1;
                return a[1].compareToIgnoreCase(b[1]);
            }
        });
        return out;
    }

    public static boolean isArabicName(String voiceName) {
        if (voiceName == null) return false;
        String n = voiceName.toLowerCase(Locale.US);
        return n.startsWith("ar") || n.contains("ar-") || n.contains("_ar");
    }

    public static boolean hasArabicVoice(TextToSpeech t) {
        try {
            Set<Voice> vs = t.getVoices();
            if (vs == null) return false;
            for (Voice v : vs) {
                if (v.getLocale() != null && "ar".equals(v.getLocale().getLanguage())) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }
}
