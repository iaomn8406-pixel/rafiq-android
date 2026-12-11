package com.rafiq.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** شاشة الإعداد: كل صلاحية وليه رفيق محتاجها، وحالتها. */
public class PermissionsActivity extends Activity {

    private static final int REQ_MIC = 201;
    private static final int REQ_NOTIF = 202;
    private static final int REQ_ROLE = 203;

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF0E1116);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        list.setPadding(pad, pad, pad, pad);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);

        TextView head = new TextView(this);
        head.setText("إعداد رفيق");
        head.setTextSize(22f);
        head.setTextColor(0xFF2DD4BF);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        list.addView(head);

        TextView sub = new TextView(this);
        sub.setText("كل حاجة هنا اختيارية بالترتيب ده. اللي تحتها بالعربي بتقول ليه رفيق محتاجها، وإيه اللي بيقف من غيرها.");
        sub.setTextSize(12f);
        sub.setTextColor(0xFF8B949E);
        sub.setPadding(0, dp(6), 0, dp(10));
        list.addView(sub);

        buildRows();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void buildRows() {
        list.removeViews(2, Math.max(0, list.getChildCount() - 2));

        addRow("١. المايك (تسجيل الصوت)",
                "عشان تسمعك لما تفتح رفيق أو تدوس البالونة. مفيش استماع في الخلفية: المايك بيفتح بس في اللحظة اللي انت طالبها، وأندرويد نفسه بيمنع أي تطبيق طرف تالت يسمع دايمًا في الخلفية.",
                hasPerm(Manifest.permission.RECORD_AUDIO),
                new Runnable() {
                    @Override
                    public void run() {
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                    }
                });

        addRow("٢. الإشعارات",
                "عشان الإشعار الدائم اللي بيخلي رفيق جاهز، وإشعارات المؤقتات. من غيرها الخدمة بتشتغل بس الإشعار مش بيظهر.",
                notifGranted(),
                new Runnable() {
                    @Override
                    public void run() {
                        if (Build.VERSION.SDK_INT >= 33) {
                            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                        } else {
                            openAppNotificationSettings();
                        }
                    }
                });

        addRow("٣. الظهور فوق التطبيقات (البالونة)",
                "عشان البالونة العايمة اللي تفتح رفيق من أي شاشة. لو مش عايزها، سيبها مقفولة — زرار الإشعارات السريعة شغال من غيرها.",
                RafiqService.canDrawOverlay(this),
                new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            Toast.makeText(PermissionsActivity.this, "مش قادر أفتح الإعداد.", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        addRow("٤. خدمة الوصول (Accessibility)",
                "عشان يقرا الشاشة ويضغط ويكتب بدالك. الخدمة مش بتشتغل لوحدها — بس لما تطلب منه حاجة على الشاشة، وكل حركة بتتسجل في السجل.",
                RafiqAccessibilityService.INSTANCE != null,
                new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Exception e) {
                            Toast.makeText(PermissionsActivity.this, "مش قادر أفتح الإعداد.", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        addRow("٥. المساعد الافتراضي (الضغط المطول على الهوم)",
                "عشان يبقى بديل جوجل أسيستنت. على أندرويد 10+ بندوس هنا ونطلب الدور، وبعدها الضغط المطول على زرار الهوم يفتح رفيق ويسمع على طول. على سامسونج مفيش ضغط مطول على الهوم: استخدم ضغطتين على الزرار الجانبي (تحت).",
                assistantHeld(),
                new Runnable() {
                    @Override
                    public void run() {
                        requestAssistantRole();
                    }
                });

        addRow("٦. البطارية (اختياري)",
                "أندرويد بيقفل خدمات الخلفية لتطبيقات كتير توفيرًا للبطارية. استثناء رفيق بيخلي الإشعار الدائم والبالونة يفضلوا شغالين.",
                batteryIgnored(),
                new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Exception e) {
                            try {
                                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                });

        addRow("٧. قراءة الإشعارات",
                "عشان رفيق يعرف إيه اللي وصل في أي تطبيق (رسالة، طلب، تنبيه) ويقدر يتصرف. قراءة بس من هنا — مفيش رد ولا إرسال من الإشعار، وأي إرسال بياخد تأكيد منك.",
                RafiqNotificationService.isEnabled(this),
                new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                        } catch (Exception e) {
                            try {
                                startActivity(new Intent(Settings.ACTION_SETTINGS));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                });

        addRow("سامسونج: الزرار الجانبي",
                "على أجهزة سامسونج: الإعدادات ← الميزات المتقدمة ← الزرار الجانبي ← ضغطتان ← «فتح رفيق». ده بيشتغل بدل الضغط المطول على الهوم.",
                true,
                new Runnable() {
                    @Override
                    public void run() {
                        openSamsungSideKey();
                    }
                });

        TextView foot = new TextView(this);
        foot.setText("بعد ما تخلص، افتح رفيق ودوس 🎤 أو الضغط المطول على الهوم، وقول طلبك.");
        foot.setTextSize(12f);
        foot.setTextColor(0xFF8B949E);
        foot.setPadding(0, dp(14), 0, dp(8));
        list.addView(foot);
    }

    private void addRow(String title, String why, boolean granted, final Runnable action) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(0xFF161B22);
        box.setBackground(bg);
        int p = dp(12);
        box.setPadding(p, p, p, p);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14f);
        t.setTextColor(0xFFE6EDF3);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(t);

        TextView st = new TextView(this);
        st.setText(granted ? "✓" : "✗");
        st.setTextSize(15f);
        st.setTextColor(granted ? 0xFF3FB950 : 0xFFF85149);
        head.addView(st);
        box.addView(head);

        TextView w = new TextView(this);
        w.setText(why);
        w.setTextSize(11.5f);
        w.setTextColor(0xFF8B949E);
        w.setPadding(0, dp(6), 0, dp(8));
        box.addView(w);

        Button btn = new Button(this);
        btn.setText(granted ? "افتح الإعداد (اختياري)" : "افتح الإعداد");
        btn.setTextSize(12f);
        btn.setAllCaps(false);
        btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF1F2630));
        btn.setTextColor(0xFFE6EDF3);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        box.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        list.addView(box, lp);
    }

    // ------------------------------------------------------------- الحالات

    private boolean hasPerm(String p) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean notifGranted() {
        if (Build.VERSION.SDK_INT < 33) return true;
        return hasPerm("android.permission.POST_NOTIFICATIONS");
    }

    private boolean batteryIgnored() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private boolean assistantHeld() {
        if (Build.VERSION.SDK_INT < 29) return false;
        try {
            RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
            return rm != null && rm.isRoleHeld(RoleManager.ROLE_ASSISTANT);
        } catch (Exception e) {
            return false;
        }
    }

    private void requestAssistantRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                    Intent i = rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT);
                    startActivityForResult(i, REQ_ROLE);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        // أندرويد أقدم أو الجهاز مش بيدعم الدور
        new AlertDialog.Builder(this)
                .setTitle("اختار رفيق كمساعد افتراضي")
                .setMessage("جهازك مش بيدعم طلب الدور من جوّه التطبيق. افتح:\n"
                        + "الإعدادات ← التطبيقات ← التطبيقات الافتراضية ← تطبيق المساعد الرقمي ← رفيق.\n\n"
                        + "ولو الجهاز مش عنده الخيار ده، استخدم البالونة العايمة أو زرار الإشعارات السريعة.")
                .setPositiveButton("افتح إعدادات المساعد", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new Intent("android.settings.VOICE_INPUT_SETTINGS"));
                        } catch (ActivityNotFoundException e) {
                            try {
                                startActivity(new Intent(Settings.ACTION_SETTINGS));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                })
                .setNegativeButton("تمام", null)
                .show();
    }

    private void openAppNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "مش قادر أفتح إعداد الإشعارات.", Toast.LENGTH_SHORT).show();
        }
    }

    private void openSamsungSideKey() {
        String[] candidates = new String[]{
                "com.samsung.android.settings.SIDE_KEY_SETTINGS",
                "com.samsung.android.settings.advancedfeatures.SideKeySettingsActivity",
                "com.samsung.android.settings.SIDE_KEY"
        };
        for (String c : candidates) {
            try {
                Intent i = new Intent(c);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(this, "مش لاقي شاشة الزرار الجانبي على الجهاز ده. افتحها من: الإعدادات ← الميزات المتقدمة ← الزرار الجانبي.", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        buildRows();
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildRows();
    }
}
