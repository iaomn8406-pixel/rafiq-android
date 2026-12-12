package com.rafiq.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends Activity {

    private static final String OTHER_MODEL = "— موديل آخر (اكتبه) —";

    private Prefs prefs;
    private Spinner providerSpinner, modelSpinner, voiceSpinner;
    private LinearLayout customUrlRow, manualModelRow;
    private EditText customBaseUrl, apiKey, manualModel;
    private TextView resolvedUrl, modelHint, testResult, voiceWarning, accStatus;
    private SeekBar speed;
    private CheckBox vision, bgService, bubble, autoListen, actOnBehalf, confirmSend;
    private Button btnMute, btnTest, btnFetchModels;

    private final List<String> modelItems = new ArrayList<>();
    private ArrayAdapter<String> modelAdapter;

    private TextToSpeech tts;
    private boolean ttsReady;
    private final List<String[]> voices = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        prefs = new Prefs(this);

        providerSpinner = (Spinner) findViewById(R.id.providerSpinner);
        modelSpinner = (Spinner) findViewById(R.id.modelSpinner);
        voiceSpinner = (Spinner) findViewById(R.id.voiceSpinner);
        customUrlRow = (LinearLayout) findViewById(R.id.customUrlRow);
        manualModelRow = (LinearLayout) findViewById(R.id.manualModelRow);
        customBaseUrl = (EditText) findViewById(R.id.customBaseUrl);
        apiKey = (EditText) findViewById(R.id.apiKey);
        manualModel = (EditText) findViewById(R.id.manualModel);
        resolvedUrl = (TextView) findViewById(R.id.resolvedUrl);
        modelHint = (TextView) findViewById(R.id.modelHint);
        testResult = (TextView) findViewById(R.id.testResult);
        voiceWarning = (TextView) findViewById(R.id.voiceWarning);
        accStatus = (TextView) findViewById(R.id.accStatus);
        speed = (SeekBar) findViewById(R.id.speed);
        vision = (CheckBox) findViewById(R.id.vision);
        bgService = (CheckBox) findViewById(R.id.bgService);
        bubble = (CheckBox) findViewById(R.id.bubble);
        autoListen = (CheckBox) findViewById(R.id.autoListen);
        actOnBehalf = (CheckBox) findViewById(R.id.actOnBehalf);
        confirmSend = (CheckBox) findViewById(R.id.confirmSend);
        confirmSend.setChecked(prefs.confirmBeforeSend());
        confirmSend.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                prefs.setConfirmBeforeSend(checked);
            }
        });
        actOnBehalf.setChecked(prefs.actOnBehalf());
        actOnBehalf.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                prefs.setActOnBehalf(checked);
            }
        });
        bgService.setChecked(prefs.bgService() || RafiqService.running);
        bubble.setChecked(prefs.bubble());
        autoListen.setChecked(prefs.autoListen());

        bgService.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                prefs.setBgService(checked);
                if (checked) {
                    RafiqService.start(SettingsActivity.this, prefs.bubble());
                } else {
                    bubble.setChecked(false);
                    RafiqService.stop(SettingsActivity.this);
                }
            }
        });

        bubble.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                if (checked) {
                    if (!RafiqService.canDrawOverlay(SettingsActivity.this)) {
                        b.setChecked(false);
                        Toast.makeText(SettingsActivity.this, "البالونة محتاجة صلاحية «الظهور فوق التطبيقات».", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(SettingsActivity.this, PermissionsActivity.class));
                        return;
                    }
                    prefs.setBubble(true);
                    prefs.setBgService(true);
                    bgService.setChecked(true);
                    RafiqService.start(SettingsActivity.this, true);
                } else {
                    prefs.setBubble(false);
                    Intent i = new Intent(SettingsActivity.this, RafiqService.class);
                    i.setAction(RafiqService.ACTION_BUBBLE_OFF);
                    startService(i);
                }
            }
        });

        autoListen.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                prefs.setAutoListen(checked);
            }
        });

        findViewById(R.id.btnPermissions).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, PermissionsActivity.class));
            }
        });

        findViewById(R.id.btnTtsSettings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
                } catch (Exception e) {
                    Toast.makeText(SettingsActivity.this, "مش لاقي إعدادات الصوت على الجهاز.", Toast.LENGTH_SHORT).show();
                }
            }
        });
        btnMute = (Button) findViewById(R.id.btnMute);
        btnTest = (Button) findViewById(R.id.btnTest);
        btnFetchModels = (Button) findViewById(R.id.btnFetchModels);

        // المزوّد
        ArrayAdapter<String> pa = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, Providers.names());
        pa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        providerSpinner.setAdapter(pa);
        providerSpinner.setSelection(Providers.indexOf(prefs.provider()));
        providerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                onProviderChanged(position, true);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        customBaseUrl.setText(prefs.customBaseUrl());
        apiKey.setText(prefs.apiKey());
        vision.setChecked(prefs.vision());

        float sp = prefs.speed();
        int prog = Math.round((sp - 0.5f) / 0.1f);
        if (prog < 0) prog = 0;
        if (prog > 15) prog = 15;
        speed.setProgress(prog);

        modelAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, modelItems);
        modelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modelSpinner.setAdapter(modelAdapter);
        modelSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                boolean other = position >= 0 && position < modelItems.size()
                        && OTHER_MODEL.equals(modelItems.get(position));
                manualModelRow.setVisibility(other ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        onProviderChanged(Providers.indexOf(prefs.provider()), false);
        selectStoredModel(prefs.model());

        updateMuteLabel();

        btnFetchModels.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchModels();
            }
        });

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
                if (save()) {
                    Toast.makeText(SettingsActivity.this, "اتحفظ.", Toast.LENGTH_SHORT).show();
                    finish();
                }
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

        findViewById(R.id.btnCaps).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, CapabilitiesActivity.class));
            }
        });
        findViewById(R.id.btnDiag).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiag();
            }
        });
    }

    private void onProviderChanged(int position, boolean resetModel) {
        if (position < 0 || position >= Providers.ALL.length) return;
        Providers.P p = Providers.ALL[position];
        customUrlRow.setVisibility(p.custom ? View.VISIBLE : View.GONE);
        String base = p.custom
                ? (customBaseUrl.getText().toString().trim().isEmpty()
                ? "http://localhost:11434/v1" : customBaseUrl.getText().toString().trim())
                : p.baseUrl;
        resolvedUrl.setText(base + "/chat/completions");
        fillFallbackModels(p);
        if (resetModel) {
            modelHint.setText(p.fast == null || p.fast.isEmpty()
                    ? "دوس «جيب الموديلات» بعد ما تحط المفتاح، أو اختار من القايمة."
                    : "الافتراضي المقترح: " + p.fast + " (أسرع موديل للمزود ده). تقدر تدوس «جيب الموديلات» وتغيّره.");
            manualModelRow.setVisibility(View.GONE);
            if (p.fast != null && !p.fast.isEmpty()) selectStoredModel(p.fast);
        }
    }

    private void fillFallbackModels(Providers.P p) {
        modelItems.clear();
        if (p.fallback != null) {
            for (String m : p.fallback) modelItems.add(m);
        }
        modelItems.add(OTHER_MODEL);
        if (modelAdapter != null) modelAdapter.notifyDataSetChanged();
    }

    private void selectStoredModel(String model) {
        if (model == null || model.isEmpty()) return;
        int idx = modelItems.indexOf(model);
        if (idx < 0) {
            modelItems.add(0, model);
            if (modelAdapter != null) modelAdapter.notifyDataSetChanged();
            idx = 0;
        }
        modelSpinner.setSelection(idx);
    }

    private String selectedProviderId() {
        int p = providerSpinner.getSelectedItemPosition();
        if (p < 0 || p >= Providers.ALL.length) return "openai";
        return Providers.ALL[p].id;
    }

    private String selectedModel() {
        int p = modelSpinner.getSelectedItemPosition();
        if (p < 0 || p >= modelItems.size()) return "";
        String v = modelItems.get(p);
        if (OTHER_MODEL.equals(v)) return manualModel.getText().toString().trim();
        return v;
    }

    private void fetchModels() {
        final String base = currentBaseUrl();
        final String key = apiKey.getText().toString().trim();
        if (key.isEmpty()) {
            modelHint.setTextColor(0xFFF85149);
            modelHint.setText("حط مفتاح الـAPI الأول.");
            return;
        }
        modelHint.setTextColor(0xFF8B949E);
        modelHint.setText("بجيب الموديلات…");
        btnFetchModels.setEnabled(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<String> got = new ArrayList<>();
                String errTmp = null;
                try {
                    got.addAll(OpenAiClient.listModels(base, key));
                } catch (Exception e) {
                    errTmp = e.getMessage() == null ? "فشل جلب الموديلات." : e.getMessage();
                }
                final String err = errTmp;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnFetchModels.setEnabled(true);
                        if (err == null && !got.isEmpty()) {
                            String keep = selectedModel();
                            modelItems.clear();
                            modelItems.addAll(got);
                            modelItems.add(OTHER_MODEL);
                            modelAdapter.notifyDataSetChanged();
                            if (keep != null && !keep.isEmpty()) selectStoredModel(keep);
                            modelHint.setTextColor(0xFF3FB950);
                            modelHint.setText("جبت " + got.size() + " موديل من المزود.");
                        } else {
                            modelHint.setTextColor(0xFFF85149);
                            modelHint.setText(err + " — القايمة الاحتياطية شغالة، اختار منها أو اكتب الموديل.");
                        }
                    }
                });
            }
        }).start();
    }

    private String currentBaseUrl() {
        int p = providerSpinner.getSelectedItemPosition();
        Providers.P prov = (p >= 0 && p < Providers.ALL.length) ? Providers.ALL[p] : Providers.ALL[0];
        if (prov.custom) {
            String v = customBaseUrl.getText().toString().trim();
            return v.isEmpty() ? "http://localhost:11434/v1" : v;
        }
        return prov.baseUrl;
    }

    private void showDiag() {
        final String dump = Diag.dump(this);
        new AlertDialog.Builder(this)
                .setTitle("سجل التشخيص")
                .setMessage(dump)
                .setPositiveButton("انسخ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("rafiq-diag", dump));
                            Toast.makeText(SettingsActivity.this, "اتنسخ — ابعته لمحمد.", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNeutralButton("امسح السجل", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Diag.clear(SettingsActivity.this);
                    }
                })
                .setNegativeButton("تمام", null)
                .show();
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
        final String url = currentBaseUrl();
        final String key = apiKey.getText().toString().trim();
        final String mod = selectedModel();
        if (key.isEmpty()) {
            testResult.setTextColor(0xFFF85149);
            testResult.setText("حط مفتاح الـAPI الأول.");
            return;
        }
        if (mod == null || mod.isEmpty()) {
            testResult.setTextColor(0xFFF85149);
            testResult.setText("اختار موديل من القايمة.");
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

    private boolean save() {
        String model = selectedModel();
        if (model == null || model.isEmpty()) {
            Toast.makeText(this, "اختار موديل الأول.", Toast.LENGTH_LONG).show();
            manualModelRow.setVisibility(View.VISIBLE);
            return false;
        }
        prefs.setProvider(selectedProviderId());
        prefs.setCustomBaseUrl(customBaseUrl.getText().toString());
        prefs.setApiKey(apiKey.getText().toString());
        prefs.setModel(model);
        prefs.setVoice(selectedVoice());
        prefs.setSpeed(0.5f + speed.getProgress() * 0.1f);
        prefs.setVision(vision.isChecked());
        prefs.setActOnBehalf(actOnBehalf.isChecked());
        prefs.setConfirmBeforeSend(confirmSend.isChecked());
        OpenAiClient.preconnect(prefs.baseUrl(), prefs.apiKey());
        Tts t = Tts.shared;
        if (t != null) t.applySettings(prefs.voice(), prefs.speed(), prefs.muted());
        return true;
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
