package com.rafiq.app;

import android.app.Activity;
import android.os.Build;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** حلقة الوكيل: موديل ← أدوات ← رد. */
public class Agent {

    public interface Listener {
        void onAssistant(String text);

        void onTool(String name, String result);

        void onError(String message);

        void onBusy(boolean busy);
    }

    private static final int MAX_ROUNDS = 8;
    private static final int MAX_HISTORY = 20;

    private volatile boolean cancelled;

    public void cancel() {
        cancelled = true;
        OpenAiClient.cancelCurrent();
    }

    private String systemPrompt(Prefs prefs) {
        boolean acc = RafiqAccessibilityService.INSTANCE != null;
        return "انت \"رفيق\"، مساعد شخصي شغال جوّه موبايل أندرويد المستخدم.\n"
                + "بتتكلم مصري بسيط وقصير جدًا، من غير ماركداون ولا رموز ولا نجوم (الكلام بيتقرا بصوت).\n"
                + "\nقواعدك:\n"
                + "1) نفّذ فعلًا بالأدوات. متقولش إنك عملت حاجة إلا لو نتيجة الأداة قالت كده.\n"
                + "2) قبل أي خطوة كبيرة (أكتر من حركتين على الشاشة) قول في سطر واحد إيه اللي هتعمله.\n"
                + "3) لو الطلب فيه أكتر من احتمال، اسأل سؤال واحد بس.\n"
                + "4) الشاشة بتتقرا بأداة read_screen، والعناصر بتيجي بأرقام. اقرا الشاشة قبل أي ضغط أو كتابة، وبعد كل خطوة اقراها تاني لو محتاج تتأكد.\n"
                + "5) لو الأداة رجعت خطأ، قول الخطأ ببساطة واقترح بديل. متلفش وتعيد نفس المحاولة أكتر من مرة.\n"
                + "6) مفيش عندك روت، ومش بتقدر تفتح شاشة القفل ولا تقرا كلمات السر، ومش بتنفذ أوامر شل.\n"
                + "7) الحاجات الخطيرة (زي إزالة تطبيق أو الكتابة في خانة سرية) بتظهر للمستخدم نافذة تأكيد، استنى نتيجتها.\n"
                + "\nحالة الجهاز: أندرويد " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")، "
                + "خدمة الوصول " + (acc ? "مفعّلة" : "مقفولة") + ".\n"
                + (acc ? "" : "لو الأداة محتاجة خدمة الوصول، قول للمستخدم يفعّلها من الإعدادات جوّه رفيق.\n")
                + "الرد المثالي سطر أو سطرين: إيه اللي عملته، أو سؤال واحد.";
    }

    public void start(final Activity act, final Prefs prefs, final Tts tts, final Tools tools,
                      final String userText, final Listener l) {
        cancelled = false;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    loop(act, prefs, tts, tools, userText, l);
                } catch (Throwable e) {
                    l.onError(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                } finally {
                    l.onBusy(false);
                }
            }
        }, "rafiq-agent");
        t.start();
    }

    private void loop(Activity act, Prefs prefs, Tts tts, Tools tools, String userText, Listener l) {
        if (!prefs.configured()) {
            l.onError("لسه محتاج تحط مفتاح الـAPI واسم الموديل من الإعدادات.");
            return;
        }
        l.onBusy(true);
        JSONArray messages = new JSONArray();
        try {
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", systemPrompt(prefs));
            messages.put(sys);

            JSONArray hist = new JSONArray(prefs.history());
            for (int i = 0; i < hist.length(); i++) messages.put(hist.getJSONObject(i));

            JSONObject um = new JSONObject();
            um.put("role", "user");
            um.put("content", userText);
            messages.put(um);
        } catch (JSONException e) {
            l.onError("مشكلة في تجهيز الرسائل: " + e.getMessage());
            return;
        }

        String finalText = null;
        String lastError = null;

        for (int round = 0; round < MAX_ROUNDS; round++) {
            if (cancelled) break;
            OpenAiClient.Reply r;
            try {
                r = OpenAiClient.chat(prefs.baseUrl(), prefs.apiKey(), prefs.model(),
                        messages, Tools.schema(), 0);
            } catch (Exception e) {
                lastError = e.getMessage() == null ? "فشل الاتصال بالموديل." : e.getMessage();
                break;
            }
            if (r.toolCalls != null && r.toolCalls.length() > 0) {
                try {
                    messages.put(r.message);
                } catch (Exception e) {
                    lastError = "رد الموديل مش سليم.";
                    break;
                }
                for (int i = 0; i < r.toolCalls.length(); i++) {
                    if (cancelled) break;
                    String name = "";
                    String argsRaw = "{}";
                    String callId = "";
                    try {
                        JSONObject tc = r.toolCalls.getJSONObject(i);
                        callId = tc.optString("id", "call_" + i);
                        JSONObject fn = tc.getJSONObject("function");
                        name = fn.optString("name", "");
                        argsRaw = fn.optString("arguments", "{}");
                    } catch (JSONException e) {
                        continue;
                    }
                    JSONObject args;
                    try {
                        args = argsRaw.trim().isEmpty() ? new JSONObject() : new JSONObject(argsRaw);
                    } catch (JSONException e) {
                        args = new JSONObject();
                    }
                    String result = tools.run(name, args);
                    l.onTool(name, result);
                    try {
                        JSONObject tm = new JSONObject();
                        tm.put("role", "tool");
                        tm.put("tool_call_id", callId);
                        tm.put("content", trim(result, 4000));
                        messages.put(tm);
                    } catch (JSONException ignored) {
                    }
                    if ("screenshot".equals(name) && prefs.vision() && !cancelled) {
                        attachScreenshot(messages, result);
                    }
                }
                continue;
            }
            finalText = r.content;
            break;
        }

        if (cancelled) {
            l.onAssistant("وقفت.");
            l.onBusy(false);
            return;
        }
        if (finalText == null || finalText.trim().isEmpty()) {
            if (lastError != null) l.onError(lastError);
            else l.onError("الموديل مارجّعش رد. جرب تاني أو غيّر الموديل من الإعدادات.");
            l.onBusy(false);
            return;
        }
        finalText = stripMarkdown(finalText).trim();
        l.onAssistant(finalText);
        if (tts != null) tts.speak(finalText);
        saveHistory(prefs, userText, finalText);
        l.onBusy(false);
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…(الباقي متقص)";
    }

    private static String stripMarkdown(String s) {
        return s.replace("**", "").replace("__", "").replace("###", "").replace("##", "")
                .replaceAll("(?m)^[-*]\\s+", "- ")
                .replace("`", "");
    }

    private static final Pattern PNG = Pattern.compile("(/[^\\s]+\\.png)");

    private void attachScreenshot(JSONArray messages, String result) {
        try {
            Matcher m = PNG.matcher(result);
            if (!m.find()) return;
            File f = new File(m.group(1));
            if (!f.exists() || f.length() > 4 * 1024 * 1024) return;
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            FileInputStream fis = new FileInputStream(f);
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            fis.close();
            String b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
            JSONArray content = new JSONArray();
            JSONObject t = new JSONObject();
            t.put("type", "text");
            t.put("text", "دي صورة الشاشة اللي صوّرتها دلوقتي.");
            content.put(t);
            JSONObject img = new JSONObject();
            img.put("type", "image_url");
            JSONObject url = new JSONObject();
            url.put("url", "data:image/png;base64," + b64);
            img.put("image_url", url);
            content.put(img);
            JSONObject um = new JSONObject();
            um.put("role", "user");
            um.put("content", content);
            messages.put(um);
        } catch (Exception ignored) {
        }
    }

    private void saveHistory(Prefs prefs, String user, String assistant) {
        try {
            JSONArray old = new JSONArray(prefs.history());
            JSONArray out = new JSONArray();
            int start = Math.max(0, old.length() - (MAX_HISTORY - 2));
            for (int i = start; i < old.length(); i++) out.put(old.getJSONObject(i));
            JSONObject u = new JSONObject();
            u.put("role", "user");
            u.put("content", trim(user, 1500));
            out.put(u);
            JSONObject a = new JSONObject();
            a.put("role", "assistant");
            a.put("content", trim(assistant, 1500));
            out.put(a);
            prefs.setHistory(out.toString());
        } catch (Exception ignored) {
        }
    }
}
