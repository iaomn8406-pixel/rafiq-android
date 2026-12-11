package com.rafiq.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity implements Tools.Confirmer {

    public static final String EXTRA_AUTO_LISTEN = "com.rafiq.app.AUTO_LISTEN";

    private static final int REQ_NOTIF = 102;
    private static final int REQ_MIC = 103;

    private Prefs prefs;
    private Tts tts;
    private Tools tools;
    private Agent agent;
    private VoiceInput voice;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private LinearLayout chat;
    private ScrollView scroll;
    private EditText input;
    private Button btnSend, btnStop, btnLog, btnSettings, btnMic;
    private TextView status, logText;
    private ScrollView logScroll;
    private boolean logOpen;
    private boolean voiceHintShown;
    private boolean listening;
    private boolean autoListenPending;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        prefs = new Prefs(this);
        chat = (LinearLayout) findViewById(R.id.chat);
        scroll = (ScrollView) findViewById(R.id.scroll);
        input = (EditText) findViewById(R.id.input);
        btnSend = (Button) findViewById(R.id.btnSend);
        btnStop = (Button) findViewById(R.id.btnStop);
        btnLog = (Button) findViewById(R.id.btnLog);
        btnSettings = (Button) findViewById(R.id.btnSettings);
        btnMic = (Button) findViewById(R.id.btnMic);
        status = (TextView) findViewById(R.id.status);
        logText = (TextView) findViewById(R.id.logText);
        logScroll = (ScrollView) findViewById(R.id.logScroll);

        voice = new VoiceInput();

        tts = new Tts();
        tts.init(this, new Tts.Listener() {
            @Override
            public void onReady(boolean ok, String error) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        updateStatus();
                    }
                });
            }

            @Override
            public void onSpeaking(boolean speaking) {
            }
        });
        tts.applySettings(prefs.voice(), prefs.speed(), prefs.muted());

        tools = new Tools(this, prefs, tts, this);
        agent = new Agent();

        btnSend.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                send();
            }
        });
        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopListening();
                agent.cancel();
                tts.stop();
                addBubble("وقفت.", false);
            }
        });
        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        btnMic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listening) stopListening();
                else startListening();
            }
        });
        btnLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                logOpen = !logOpen;
                logScroll.setVisibility(logOpen ? View.VISIBLE : View.GONE);
                if (logOpen) refreshLog();
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    send();
                    return true;
                }
                return false;
            }
        });
        status.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, PermissionsActivity.class));
            }
        });

        if (!prefs.welcomed()) {
            addBubble(getString(R.string.welcome), false);
            prefs.setWelcomed();
        }
        if (!prefs.configured()) {
            startActivity(new Intent(this, SettingsActivity.class));
        }
        askNotificationPermission();

        if (prefs.bgService() && !RafiqService.running) {
            try {
                RafiqService.start(this, prefs.bubble());
            } catch (Exception ignored) {
            }
        }
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    /** لو اتفتح كمساعد (ضغط مطول على الهوم) أو من البالونة/الزرار: يسمع على طول. */
    private void handleIntent(Intent i) {
        if (i == null) return;
        boolean viaAssistant = Intent.ACTION_ASSIST.equals(i.getAction())
                || "android.intent.action.VOICE_COMMAND".equals(i.getAction());
        boolean auto = i.getBooleanExtra(EXTRA_AUTO_LISTEN, false) || viaAssistant;
        if (auto && prefs.autoListen()) autoListenPending = true;
        i.removeExtra(EXTRA_AUTO_LISTEN);
    }

    @Override
    protected void onResume() {
        super.onResume();
        tts.applySettings(prefs.voice(), prefs.speed(), prefs.muted());
        updateStatus();
        if (autoListenPending) {
            autoListenPending = false;
            ui.postDelayed(new Runnable() {
                @Override
                public void run() {
                    startListening();
                }
            }, 350);
        }
    }

    @Override
    protected void onPause() {
        if (listening) stopListening();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        try {
            agent.cancel();
        } catch (Exception ignored) {
        }
        if (voice != null) voice.destroy();
        tts.shutdown();
        super.onDestroy();
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
            }
        }
    }

    private boolean hasMic() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    // ---------------------------------------------------------------- الصوت

    private void startListening() {
        if (agentBusy) {
            Toast.makeText(this, "استنى الرد يخلص الأول.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!hasMic()) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        if (!VoiceInput.available(this)) {
            Toast.makeText(this, "مفيش محرك تعرّف صوت على الجهاز.", Toast.LENGTH_LONG).show();
            return;
        }
        listening = true;
        setListeningUi(true);
        voice.start(this, new VoiceInput.Listener() {
            @Override
            public void onReadyForSpeech() {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        status.setText("بسمع…");
                    }
                });
            }

            @Override
            public void onPartial(String text) {
                final String t = text;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        input.setText(t);
                        input.setSelection(input.getText().length());
                    }
                });
            }

            @Override
            public void onFinal(String text) {
                final String t = text;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        listening = false;
                        setListeningUi(false);
                        input.setText(t);
                        send();
                    }
                });
            }

            @Override
            public void onError(final String message) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        listening = false;
                        setListeningUi(false);
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onEnd() {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        listening = false;
                        setListeningUi(false);
                    }
                });
            }
        });
    }

    private void stopListening() {
        listening = false;
        if (voice != null) voice.stop();
        setListeningUi(false);
    }

    private void setListeningUi(boolean on) {
        btnMic.setText(on ? "⏹" : getString(R.string.mic));
        btnMic.setBackgroundTintList(android.content.res.ColorStateList.valueOf(on ? 0xFFF85149 : 0xFF1F2630));
        if (!on) updateStatus();
        else status.setText("بسمع… اتكلم");
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_MIC && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            startListening();
        }
    }

    // ----------------------------------------------------------------- الواجهة

    private boolean agentBusy;

    private void updateStatus() {
        boolean acc = RafiqAccessibilityService.INSTANCE != null;
        String voice;
        if (prefs.muted()) voice = "مكتوم";
        else voice = tts.ready() ? "شغال" : "…";
        String bg = RafiqService.running ? " · الخلفية: شغال" : "";
        status.setText("الوصول: " + (acc ? "مفعّلة" : "مقفولة") + " · الصوت: " + voice + bg);
        status.setTextColor(acc ? 0xFF3FB950 : 0xFFF85149);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void addBubble(String text, boolean user) {
        if (text == null || text.trim().isEmpty()) return;
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(15f);
        tv.setTextColor(user ? Color.WHITE : 0xFFE6EDF3);
        tv.setTextDirection(View.TEXT_DIRECTION_RTL);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(user ? 0xFF1F6FEB : 0xFF1F2630);
        tv.setBackground(g);
        int pad = dp(12);
        tv.setPadding(pad, dp(9), pad, dp(9));
        tv.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.85));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = user ? Gravity.START : Gravity.END;
        lp.setMargins(0, dp(4), 0, dp(4));
        chat.addView(tv, lp);
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private void refreshLog() {
        List<String> lines = MovementLog.recent(this, 60);
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        logText.setText(sb.length() == 0 ? "مفيش حركات لسه." : sb.toString());
    }

    private void addLog(final String line) {
        MovementLog.add(this, line);
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (logOpen) refreshLog();
            }
        });
    }

    private void send() {
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        addBubble(text, true);
        // حالة فورية قبل أي شبكة
        status.setText("بشتغل…");
        btnSend.setVisibility(View.GONE);
        btnStop.setVisibility(View.VISIBLE);
        MovementLog.add(this, "طلب: " + (text.length() > 80 ? text.substring(0, 80) + "…" : text));
        agent.start(this, prefs, tts, tools, text, new Agent.Listener() {
            @Override
            public void onAssistant(final String t) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        addBubble(t, false);
                        if (!prefs.muted() && tts.ready() && !tts.arabicOk() && !voiceHintShown) {
                            voiceHintShown = true;
                            addBubble(getString(R.string.no_arabic_voice), false);
                        }
                    }
                });
            }

            @Override
            public void onTool(final String name, final String result) {
                String first = result == null ? "" : result.split("\n")[0];
                if (first.length() > 70) first = first.substring(0, 70) + "…";
                addLog("أداة " + name + ": " + first);
            }

            @Override
            public void onProgress(final String text) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        status.setText(text);
                    }
                });
            }

            @Override
            public void onError(final String message) {
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        addBubble("مشكلة: " + message, false);
                        updateStatus();
                    }
                });
            }

            @Override
            public void onBusy(final boolean busy) {
                agentBusy = busy;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        btnSend.setVisibility(busy ? View.GONE : View.VISIBLE);
                        btnStop.setVisibility(busy ? View.VISIBLE : View.GONE);
                        if (!busy) updateStatus();
                    }
                });
            }
        });
    }

    /** تأكيد الحركات الخطيرة: بيوقف الوكيل لحد ما المستخدم يرد. */
    @Override
    public boolean confirm(final String title, final String detail) {
        if (Looper.myLooper() == Looper.getMainLooper()) return false;
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] answer = {false};
        ui.post(new Runnable() {
            @Override
            public void run() {
                try {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(title)
                            .setMessage(detail)
                            .setCancelable(false)
                            .setPositiveButton("نفّذ", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    answer[0] = true;
                                    latch.countDown();
                                }
                            })
                            .setNegativeButton("إلغاء", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    answer[0] = false;
                                    latch.countDown();
                                }
                            })
                            .show();
                } catch (Exception e) {
                    latch.countDown();
                }
            }
        });
        try {
            latch.await(120, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
        return answer[0];
    }
}
