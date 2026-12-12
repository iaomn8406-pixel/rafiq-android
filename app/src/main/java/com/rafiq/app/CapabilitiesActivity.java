package com.rafiq.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Map;

/** شاشة «فحص القدرات»: كل قدرة، نتيجتها، وزر فحص ذاتي + سيناريوهات جاهزة. */
public class CapabilitiesActivity extends Activity {

    public static final String EXTRA_PROMPT = "prompt";

    private final Map<String, TextView> statusViews = new HashMap<>();
    private LinearLayout list;
    private TextView summary;
    private Prefs prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.bg));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        list.setPadding(pad, pad, pad, pad);
        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("فحص القدرات");
        title.setTextSize(20);
        title.setTextColor(getColor(R.color.text));
        list.addView(title);

        TextView hint = new TextView(this);
        hint.setText("كل قدرة ونتيجة آخر فحص. «مش متجربة» يعني محتاجة تجربة حقيقية على شاشتك.");
        hint.setTextSize(12);
        hint.setTextColor(getColor(R.color.muted));
        hint.setPadding(0, dp(6), 0, dp(10));
        list.addView(hint);

        Button run = new Button(this);
        run.setText("افحص الآن");
        run.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runSelfCheck();
            }
        });
        list.addView(run);

        summary = new TextView(this);
        summary.setTextSize(13);
        summary.setTextColor(getColor(R.color.text));
        summary.setPadding(0, dp(8), 0, dp(8));
        list.addView(summary);

        for (Capabilities.Cap c : Capabilities.all()) {
            list.addView(row(c));
        }

        TextView scenTitle = new TextView(this);
        scenTitle.setText("سيناريوهات كاملة");
        scenTitle.setTextSize(16);
        scenTitle.setTextColor(getColor(R.color.text));
        scenTitle.setPadding(0, dp(18), 0, dp(6));
        list.addView(scenTitle);

        addScenario("١. واتساب: ابعت لأحمد «أنا جاي»",
                "افتح واتساب وابعت لأحمد: أنا جاي");
        addScenario("٢. سامسونج ميوزك: شغّل after party",
                "شغل after party على سامسونج ميوزك");
        addScenario("٣. يوتيوب: دور على أغاني عربية وشغّل أول فيديو",
                "افتح يوتيوب ودور على أغاني عربية وشغل أول فيديو");
        addScenario("٤. الإعدادات: شغّل الواي فاي",
                "روح للإعدادات وشغل الواي فاي");
        addScenario("٥. الكاميرا: صوّر",
                "افتح الكاميرا وصور");

        Button copy = new Button(this);
        copy.setText("انسخ اللوج (آخر الحركات + خطوات الأدوات)");
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyLog();
            }
        });
        list.addView(copy);

        setContentView(scroll);
        refreshStatuses();
    }

    private View row(Capabilities.Cap c) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(10), 0, dp(10));

        TextView name = new TextView(this);
        name.setText(c.label);
        name.setTextSize(15);
        name.setTextColor(getColor(R.color.text));
        box.addView(name);

        TextView how = new TextView(this);
        how.setText("التأكيد: " + c.how);
        how.setTextSize(11);
        how.setTextColor(getColor(R.color.muted));
        box.addView(how);

        TextView st = new TextView(this);
        st.setTextSize(12);
        st.setPadding(0, dp(3), 0, 0);
        box.addView(st);
        statusViews.put(c.id, st);
        return box;
    }

    private void refreshStatuses() {
        int ok = 0;
        int fail = 0;
        int untested = 0;
        for (Capabilities.Cap c : Capabilities.all()) {
            CapabilityStore.Result r = CapabilityStore.get(this, c.id);
            TextView st = statusViews.get(c.id);
            if (st == null) continue;
            String s = CapabilityStore.statusAr(r);
            if (!r.ran) {
                untested++;
                st.setText("● " + s + " — " + (Capabilities.DEVICE.equals(c.kind)
                        ? "محتاجة تجربة على الشاشة" : "دوس «افحص الآن»"));
                st.setTextColor(getColor(R.color.muted));
            } else if (r.ok) {
                ok++;
                st.setText("● نجحت · " + r.ms + "ms · " + r.at);
                st.setTextColor(Color.parseColor("#4CAF50"));
            } else {
                fail++;
                st.setText("● فشلت · " + r.err + " · " + r.at);
                st.setTextColor(Color.parseColor("#E53935"));
            }
        }
        summary.setText("نجحت " + ok + " · فشلت " + fail + " · مش متجربة " + untested
                + " (إجمالي " + Capabilities.count() + " قدرة)");
    }

    private void runSelfCheck() {
        summary.setText("بيفحص…");
        SelfCheck.run(this, prefs, new SelfCheck.Listener() {
            @Override
            public void onItem(String id, boolean ok, long ms, String err) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshStatuses();
                    }
                });
            }

            @Override
            public void onDone(final int ok, final int failed) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshStatuses();
                        Toast.makeText(CapabilitiesActivity.this,
                                "خلص الفحص: نجح " + ok + " وفشل " + failed, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private void addScenario(String label, final String prompt) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(CapabilitiesActivity.this, MainActivity.class);
                i.putExtra(EXTRA_PROMPT, prompt);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(i);
                finish();
            }
        });
        list.addView(b);
    }

    private void copyLog() {
        StringBuilder sb = new StringBuilder("== قدرات رفيق ==\n");
        for (Capabilities.Cap c : Capabilities.all()) {
            CapabilityStore.Result r = CapabilityStore.get(this, c.id);
            sb.append("- ").append(c.label).append(": ").append(CapabilityStore.statusAr(r));
            if (r.ran && !r.ok) sb.append(" (").append(r.err).append(")");
            sb.append('\n');
        }
        sb.append("\n== حركات ==\n");
        for (String line : MovementLog.recent(this, 80)) sb.append(line).append('\n');
        sb.append("\n== تشخيص الموديل والخطوات ==\n").append(Diag.dump(this));
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("rafiq-log", sb.toString()));
        Toast.makeText(this, "اللوج اتنسخ (" + sb.length() + " حرف) — ابعته لمحمد", Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
