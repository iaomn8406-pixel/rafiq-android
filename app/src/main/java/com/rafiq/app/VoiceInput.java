package com.rafiq.app;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Locale;

/** إدخال صوتي بالمايك: يسمع بس لما المستخدم يفتح رفيق أو يدوس البالونة. */
public class VoiceInput implements RecognitionListener {

    public interface Listener {
        void onReadyForSpeech();

        void onPartial(String text);

        void onFinal(String text);

        void onError(String message);

        void onEnd();
    }

    private SpeechRecognizer sr;
    private Context ctx;
    private Listener listener;
    private boolean listening;

    public static boolean available(Context c) {
        try {
            return SpeechRecognizer.isRecognitionAvailable(c);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isListening() {
        return listening;
    }

    public void start(Context c, Listener l) {
        this.ctx = c.getApplicationContext();
        this.listener = l;
        if (!available(ctx)) {
            l.onError("مفيش محرك تعرّف صوت على الجهاز. نزّل تطبيق Google أو اكتب بالكلام.");
            return;
        }
        if (sr == null) {
            sr = SpeechRecognizer.createSpeechRecognizer(ctx);
            sr.setRecognitionListener(this);
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName());
        if (Build.VERSION.SDK_INT >= 23) {
            i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        }
        try {
            sr.startListening(i);
            listening = true;
        } catch (Exception e) {
            listening = false;
            l.onError("مش قادر أفتح المايك: " + e.getClass().getSimpleName());
        }
    }

    public void stop() {
        listening = false;
        if (sr != null) {
            try {
                sr.stopListening();
            } catch (Exception ignored) {
            }
        }
    }

    public void cancel() {
        listening = false;
        if (sr != null) {
            try {
                sr.cancel();
            } catch (Exception ignored) {
            }
        }
    }

    public void destroy() {
        listening = false;
        if (sr != null) {
            try {
                sr.destroy();
            } catch (Exception ignored) {
            }
            sr = null;
        }
    }

    private static String errText(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "مشكلة في تسجيل الصوت.";
            case SpeechRecognizer.ERROR_CLIENT:
                return "المحرك اتوقف.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "محتاج صلاحية المايك من إعدادات رفيق.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "التعرّف على الصوت محتاج نت.";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "مسمعتش كلام واضح. جرب تاني.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "محرك الصوت مشغول، استنى ثانية.";
            case SpeechRecognizer.ERROR_SERVER:
                return "سيرفر التعرّف على الصوت رد بخطأ.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "مفيش كلام مسموع.";
            default:
                return "التعرّف على الصوت وقف (كود " + code + ").";
        }
    }

    // ---------------------------------------------------- RecognitionListener

    @Override
    public void onReadyForSpeech(Bundle params) {
        if (listener != null) listener.onReadyForSpeech();
    }

    @Override
    public void onBeginningOfSpeech() {
    }

    @Override
    public void onRmsChanged(float rmsdB) {
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
    }

    @Override
    public void onEndOfSpeech() {
    }

    @Override
    public void onError(int error) {
        listening = false;
        if (listener != null) listener.onError(errText(error));
    }

    @Override
    public void onResults(Bundle results) {
        listening = false;
        ArrayList<String> list = results == null ? null
                : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (listener != null) {
            if (list != null && !list.isEmpty()) listener.onFinal(list.get(0));
            else listener.onError("مسمعتش حاجة. جرب تاني.");
            listener.onEnd();
        }
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        ArrayList<String> list = partialResults == null ? null
                : partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (listener != null && list != null && !list.isEmpty()) listener.onPartial(list.get(0));
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
    }
}
