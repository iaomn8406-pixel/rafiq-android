package com.rafiq.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends Activity {

    private Prefs prefs;
    private EditText baseUrl, apiKey, model;
    private TextView testResult, voiceWarning, accStatus;
    private Spinner voiceSpinner;
    private SeekBar speed;
    private CheckBox vision;
    private Button btnMute, btnTest;

    private TextToSpeech tts;
    private boolean ttsReady;
    private final List<String[]> voices = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        prefs = new Prefs(this);

        baseUrl = (EditText) findViewById(R.id.baseUrl);
        apiKey = (EditText) findViewById(R.id.apiKey);
        model = (EditText) findViewById(R.id.model);
        testResult = (TextView) findViewById(R.id.testResult);
        voiceSpinner = (Spinner) findViewById(R.id.voiceSpinner);
        voiceWarning = (TextView) findViewById(R.id.voiceWarning);
        speed = (SeekBar) findViewById(R.id.speed);
        vision = (CheckBox) findViewById(R.id.vision);
        btnMute = (Button) findViewById(R.id.btnMute);
        btnTest = (Button) findViewById(R.id.btnTest);
        accStatus = (TextView) findViewById(R.id.accStatus);

        baseUrl.setText(prefs.baseUrl());
        apiKey.setText(prefs.apiKey());
        model.setText(prefs.model());
        vision.setChecked(prefs.vision());

        float sp = prefs.speed();
        int prog = Math.round((sp - 0.5f) / 0.1f);
        if (prog < 0) prog = 0;
        if (prog > 15) prog = 15;
        speed.setProgress(prog);

        updateMuteLabel();

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                ttsReady = status == TextToSpeech.SUCCESS;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        fillVoices();
                    }
                });
            }
        });

        findViewById(R.id.btnSave).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
                Toast.makeText(SettingsActivity.this, "اتحفظ.", Toast.LENGTH_SHORT).show();
                finish();
            }
        });

        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testConnection();
            }
        });

        findViewById(R.id.btnSample).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speakSample();
            }
        });

        btnMute.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setMuted(!prefs.muted());
                updateMuteLabel();
                if (prefs.muted() && ttsReady) {
                    try {
                        tts.stop();
                    } catch (Exception ignored) {
                    }
                }
            }
        });

        findViewById(R.id.btnAccSettings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAccessibilityGuide();
            }
        });

        findViewById(R.id.btnClearHistory).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this)
                        .setTitle("مسح المحادثة")
                        .setMessage("هتمسح تاريخ المحادثة من الجهاز. تكمل؟")
                        .setPositiveButton("امسح", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                prefs.setHistory("[]");
                                MovementLog.clear(SettingsActivity.this);
                                Toast.makeText(SettingsActivity.this, "اتمسحت.", Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton("إلغاء", null)
                        .show();
            }
        });
    }

    private void updateMuteLabel() {
        btnMute.setText(prefs.muted() ? "الصوت مكتوم — دوس للتشغيل" : "كتم الصوت");
    }

    private void fillVoices() {
        voices.clear();
        voices.add(new String[]{"", "تلقائي (عربي مصر)"});
        if (ttsReady) {
            voices.addAll(Tts.voices(tts));
        }
        List<String> labels = new ArrayList<>();
        for (String[] v : voices) labels.add(v[1]);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        voiceSpinner.setAdapter(ad);

        String cur = prefs.voice();
        int sel = 0;
        for (int i = 0; i < voices.size(); i++) {
            if (voices.get(i)[0].equals(cur)) {
                sel = i;
                break;
            }
        }
        voiceSpinner.setSelection(sel);

        boolean ar = false;
        if (ttsReady) ar = Tts.hasArabicVoice(tts);
        else {
            for (String[] v : voices) if (Tts.isArabicName(v[0])) ar = true;
        }
        if (!ar) {
            voiceWarning.setText(getString(R.string.no_arabic_voice));
            voiceWarning.setVisibility(View.VISIBLE);
        } else {
            voiceWarning.setVisibility(View.GONE);
        }
    }

    private String selectedVoice() {
        int p = voiceSpinner.getSelectedItemPosition();
        if (p < 0 || p >= voices.size()) return "";
        return voices.get(p)[0];
    }

    private void speakSample() {
        if (!ttsReady) {
            Toast.makeText(this, "محرك الصوت لسه بيجهز.", Toast.LENGTH_SHORT).show();
            return;
        }
        String name = selectedVoice();
        if (!name.isEmpty()) {
            try {
                if (tts.getVoices() != null) {
                    for (android.speech.tts.Voice v : tts.getVoices()) {
                        if (v.getName().equals(name)) {
                            tts.setVoice(v);
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        } else {
            tts.setLanguage(new Locale("ar", "EG"));
        }
        tts.setSpeechRate(0.5f + speed.getProgress() * 0.1f);
        tts.speak("أهلاً، أنا رفيق، مساعدك على الموبايل. قول عايز إيه وأنا أنفذه.",
                TextToSpeech.QUEUE_FLUSH, null, "rafiq-sample");
    }

    private void testConnection() {
        final String url = baseUrl.getText().toString().trim();
        final String key = apiKey.getText().toString().trim();
        final String mod = model.getText().toString().trim();
        if (url.isEmpty() || key.isEmpty() || mod.isEmpty()) {
            testResult.setTextColor(0xFFF85149);
            testResult.setText("كمّل الرابط والمفتاح واسم الموديل الأول.");
            return;
        }
        testResult.setTextColor(0xFF8B949E);
        testResult.setText("بجرّب الاتصال…");
        btnTest.setEnabled(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg;
                boolean ok;
                try {
                    msg = OpenAiClient.test(url, key, mod);
                    ok = true;
                } catch (Exception e) {
                    msg = e.getMessage() == null ? "فشل الاتصال." : e.getMessage();
                    ok = false;
                }
                final String m = msg;
                final boolean good = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnTest.setEnabled(true);
                        testResult.setTextColor(good ? 0xFF3FB950 : 0xFFF85149);
                        testResult.setText(m);
                    }
                });
            }
        }).start();
    }

    private void save() {
        prefs.setBaseUrl(baseUrl.getText().toString());
        prefs.setApiKey(apiKey.getText().toString());
        prefs.setModel(model.getText().toString());
        prefs.setVoice(selectedVoice());
        prefs.setSpeed(0.5f + speed.getProgress() * 0.1f);
        prefs.setVision(vision.isChecked());
        Tts t = Tts.shared;
        if (t != null) t.applySettings(prefs.voice(), prefs.speed(), prefs.muted());
    }

    private void showAccessibilityGuide() {
        new AlertDialog.Builder(this)
                .setTitle("تفعيل خدمة الوصول")
                .setMessage("١. دوس \"افتح الإعدادات\" تحت.\n"
                        + "٢. اختار \"رفيق\" من قايمة التطبيقات.\n"
                        + "٣. شغّل \"استخدام الخدمة\" ووافق على التحذير.\n\n"
                        + "ليه محتاجها؟ عشان يقرا الشاشة ويضغط ويكتب بدالك لما تطلب منه. "
                        + "الخدمة مش بتشتغل لوحدها، وكل حركة بتتسجل في السجل جوّه التطبيق.")
                .setPositiveButton("افتح الإعدادات", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Exception e) {
                            Toast.makeText(SettingsActivity.this, "مش قادر أفتح الإعدادات.", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("بعدين", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean acc = RafiqAccessibilityService.INSTANCE != null;
        accStatus.setText(acc ? "الحالة: مفعّلة ✓" : "الحالة: مقفولة — رفيق مش هيقدر يقرا الشاشة أو يضغط.");
        accStatus.setTextColor(acc ? 0xFF3FB950 : 0xFFF85149);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }
}
