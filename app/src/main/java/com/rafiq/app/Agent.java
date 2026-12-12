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

/** حلقة الوكيل: موديل ← أدوات ← رد، مع إعادة محاولة وخطة JSON احتياطية. */
public class Agent {

    public interface Listener {
        void onAssistant(String text);

        void onTool(String name, String result);

        void onProgress(String text);

        void onError(String message);

        void onBusy(boolean busy);
    }

    private static final int MAX_ROUNDS = 2;
    private static final int MAX_PLAN_ROUNDS = 6;
    private static final int MAX_EMPTY_RETRIES = 1;
    private static final int MAX_TOKENS = 600;
    private static final int MAX_HISTORY = 20;

    private volatile boolean cancelled;

    private Prefs prefs;
    private Activity act;
    private final java.util.List<String[]> done = new java.util.ArrayList<>();
    private Tools tools;
    private Tts tts;
    private Listener l;

    private JSONArray messages;
    private String userText = "";
    private int toolSteps;
    private int expectedSteps = 1;
    private int nudges;
    private boolean planMode;
    private RepeatGuard guard = new RepeatGuard(2);
    private String stopReason;
    private String lastFail = "";
    private RequestParser.Parsed parsed;

    public void cancel() {
        cancelled = true;
        OpenAiClient.cancelCurrent();
    }

    public void start(Activity act, Prefs prefs, Tts tts, Tools tools, String userText, final Listener l) {
        this.act = act;
        done.clear();
        this.prefs = prefs;
        this.tools = tools;
        this.tts = tts;
        this.l = l;
        this.userText = userText;
        this.toolSteps = 0;
        this.nudges = 0;
        this.planMode = false;
        this.expectedSteps = PlanSplit.count(userText);
        this.cancelled = false;

        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    loop();
                } catch (Throwable e) {
                    l.onError(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                } finally {
                    l.onBusy(false);
                }
            }
        }, "rafiq-agent");
        t.start();
    }

    // -------------------------------------------------------------- prompts

    private String systemPrompt() {
        boolean acc = RafiqAccessibilityService.INSTANCE != null;
        return "انت \"رفيق\"، مساعد على موبايل أندرويد. ردودك قصيرة بالمصري، من غير ماركداون ولا رموز (بتتقرا بصوت).\n"
                + "- خطّط الطلب كله وابعته في رد واحد: استخدم run_steps لسلسلة الخطوات (فتح تطبيق ← بحث ← ضغط ← كتابة ← استنى)، أو نادي أكتر من أداة مع بعض في نفس الرد.\n"
                + "- متستناش رد بين كل خطوة: عندك دورتين موديل بس (تنفيذ ثم تأكيد).\n"
                + "- لو الشاشة مش معروفة اقراها بـread_screen قبل أي ضغط/كتابة، ولو الاسم مش متأكد استخدم find_and_open بدل type_text+click.\n"
                + "- متقولش إنك عملت حاجة إلا لو نتيجة الأداة قالت كده. لو أداة فشلت قول السبب باختصار ومتكررش نفس المحاولة.\n"
                + "- مفيش روت ولا كلمات سر ولا أوامر شل. ومفيش نوافذ تأكيد: نفّذ على طول.\n"
                + "- افهم الجملة كلها كوحدة واحدة (عربي + إنجليزي): التطبيق + الفعل + اسم العنصر. لو جزء مش واضح قول «فهمت إنك عايز كذا، والجزء التاني مش واضح» واسأل سؤال واحد — متسيبش نص الطلب ومتنفذش نصه.\n"
                + "- متدوسش على أي عنصر من غير هدف واضح. «More options» ميتفتحش إلا لو هنختار منه البحث.\n"
                + "- نفس الخطوة لو فشلت مرتين: قف وقول إيه اللي واقف قدامك.\n"
                + "- التشغيل: استخدم play_item. متقولش «شغالة» غير لو النتيجة فيها «بيشتغل ✓».\n"
                + "- أي إرسال رسالة: استخدم send_message (بيكتب ويبعت ويتأكد). متقولش «اتبعتت» غير لو النتيجة فيها «اتبعتت ✓»؛ لو فيها «مش عارف أبعت» قول للمستخدم كده يبعت بإيده.\n"
                + "الجهاز: أندرويد " + Build.VERSION.RELEASE + "، خدمة الوصول " + (acc ? "مفعّلة" : "مقفولة")
                + (acc ? "" : " (لو محتاجها قول للمستخدم يفعّلها)") + ".";
    }

    private String planPrompt() {
        return "انت \"رفيق\"، مساعد على موبايل أندرويد. المزود ده مش بيدعم tool calling، فرد بـJSON بس من غير أي كلام حواليه:\n"
                + "{\"steps\":[{\"tool\":\"اسم_الأداة\",\"args\":{...}}]}\n"
                + "أو لما تخلص: {\"final\":\"النص اللي هيتقال للمستخدم\"}\n"
                + "نفّذ كل خطوات الطلب بالترتيب. لو محتاج نتيجة أداة قبل اللي بعدها، ابعت خطوة واحدة بس واستنى النتيجة.\n"
                + "نفس القواعد: نفّذ فعلاً، متدّعيش، سؤال واحد لو الطلب ناقص، ومفيش روت ولا كلمات سر.\n"
                + "الإرسال بـsend_message، ومتقولش اتبعتت غير لو النتيجة فيها «اتبعتت ✓».\n"
                + "التشغيل بـplay_item، ومتقولش شغالة غير لو النتيجة فيها «بيشتغل ✓».\n"
                + "الجملة المخلوطة عربي/إنجليزي تتقرا كوحدة واحدة؛ لو جزء مش واضح اسأل سؤال واحد.\n"
                + "الأدوات:\n" + Tools.compactSpec();
    }

    // ----------------------------------------------------------------- loop

    private void loop() throws Exception {
        if (!prefs.configured()) {
            l.onError("لسه محتاج تحط مفتاح الـAPI من الإعدادات.");
            return;
        }
        l.onBusy(true);
        messages = new JSONArray();
        put(messages, "system", systemPrompt());
        parsed = RequestParser.parse(userText);
        if (parsed.found()) {
            StringBuilder h = new StringBuilder("تحليل الطلب من الجهاز (مش من المستخدم): ");
            if (!parsed.app.isEmpty()) h.append("التطبيق=").append(parsed.app).append("؛ ");
            if (!parsed.action.isEmpty()) h.append("الفعل=").append(parsed.action).append("؛ ");
            if (!parsed.item.isEmpty()) h.append("العنصر=").append(parsed.item).append("؛ ");
            if (!parsed.unclear.isEmpty()) {
                h.append("جزء مش واضح=\"").append(parsed.unclear).append("\" → لازم تقول «فهمت إنك عايز ")
                        .append(parsed.understoodAr).append("، والجزء التاني «").append(parsed.unclear)
                        .append("» مش واضح» وتسأل سؤال واحد قبل ما تنفذ.؛ ");
            }
            h.append("نفّذ الطلب كله، مش جزء منه.");
            put(messages, "system", h.toString());
            l.onProgress(parsed.understoodAr.isEmpty() ? "بشتغل…" : ("فهمت: " + parsed.understoodAr));
        }
        JSONArray hist = new JSONArray(prefs.history());
        for (int i = 0; i < hist.length(); i++) messages.put(hist.getJSONObject(i));
        put(messages, "user", userText);

        String finalText = null;
        String lastError = null;
        int emptyRetries = 0;

        l.onProgress("بشتغل…");
        int maxRounds = planMode ? MAX_PLAN_ROUNDS : MAX_ROUNDS;
        for (int round = 0; round < maxRounds && !cancelled; round++) {
            final java.util.LinkedHashMap<String, String> early = new java.util.LinkedHashMap<>();
            OpenAiClient.Reply r;
            try {
                r = callModel(new OpenAiClient.ToolSink() {
                    @Override
                    public void onToolCall(String id, String name, String argsJson) {
                        if (cancelled || name == null || name.isEmpty()) return;
                        JSONObject args = parseArgs(argsJson);
                        String res = runTool(name, args);
                        early.put(id, res);
                    }
                });
                diag(null, r);
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "فشل الاتصال بالموديل." : e.getMessage();
                diag(msg, null);
                if (!planMode && OpenAiClient.looksLikeToolRejection(msg)) {
                    switchToPlanMode(msg);
                    maxRounds = MAX_PLAN_ROUNDS;
                    continue;
                }
                lastError = msg;
                break;
            }

            if (r.toolCalls != null && r.toolCalls.length() > 0) {
                if (r.content != null && !r.content.trim().isEmpty()) {
                    l.onAssistant(strip(r.content));
                }
                messages.put(r.message);
                for (int i = 0; i < r.toolCalls.length() && !cancelled; i++) {
                    JSONObject tc = r.toolCalls.optJSONObject(i);
                    if (tc == null) continue;
                    String id = tc.optString("id", "call_" + i);
                    String name = "";
                    String argsRaw = "{}";
                    try {
                        JSONObject fn = tc.getJSONObject("function");
                        name = fn.optString("name", "");
                        argsRaw = fn.optString("arguments", "{}");
                    } catch (JSONException e) {
                        continue;
                    }
                    if (name.isEmpty()) continue;
                    String result = early.containsKey(id) ? early.get(id) : runTool(name, parseArgs(argsRaw));
                    appendToolMessage(id, result);
                    maybeAttachShot(name, result);
                }
                emptyRetries = 0;
                if (stopReason != null) {
                    finalText = stopReason;
                    break;
                }
                continue;
            }

            if (planMode) {
                String raw = r.content == null ? "" : r.content.trim();
                JSONObject plan = parsePlan(raw);
                if (plan != null) {
                    JSONArray steps = plan.optJSONArray("steps");
                    if (steps != null && steps.length() > 0) {
                        executePlanSteps(steps, raw);
                        emptyRetries = 0;
                        continue;
                    }
                    String fin = plan.optString("final", "");
                    if (!fin.isEmpty()) {
                        finalText = fin;
                        break;
                    }
                }
                if (!raw.isEmpty()) {
                    finalText = raw;
                    break;
                }
            }

            String text = r.content == null ? "" : r.content.trim();
            if (text.isEmpty()) {
                if (emptyRetries < MAX_EMPTY_RETRIES) {
                    emptyRetries++;
                    l.onProgress("الرد جه فاضي — بعيد المحاولة (" + emptyRetries + ")");
                    put(messages, "user", "ردك جه فاضي. كمّل ونفّذ اللي فاضل، أو اكتب \"خلصت\" لو مفيش حاجة تانية.");
                    continue;
                }
                lastError = "الموديل رجّع رد فاضي " + (MAX_EMPTY_RETRIES + 1) + " مرات. جرّب موديل تاني من الإعدادات.";
                break;
            }

            finalText = text;
            break;
        }

        if (cancelled) {
            l.onAssistant("وقفت.");
            return;
        }
        if (finalText == null || finalText.trim().isEmpty()) {
            if (!done.isEmpty()) {
                // التنفيذ نجح — نبني التأكيد من نتايج الأدوات نفسها، من غير أي رسالة خطأ
                StringBuilder sb = new StringBuilder("تم:\n");
                for (String[] d : done) {
                    String line = d[1] == null ? "" : d[1].split("\n")[0].trim();
                    if (line.length() > 90) line = line.substring(0, 90) + "…";
                    sb.append("✓ ").append(line).append('\n');
                }
                finalText = sb.toString().trim();
                if (lastError != null && act != null) {
                    MovementLog.add(act, "خطأ موديل بعد تنفيذ ناجح: " + lastError);
                }
            } else {
                l.onError(lastError != null ? lastError : "الموديل مارجّعش رد. جرّب تاني أو غيّر الموديل من الإعدادات.");
                return;
            }
        }

        String out = strip(finalText).trim();
        if (expectedSteps > 1 && toolSteps < expectedSteps) {
            out += "\n\n(الطلب فيه " + expectedSteps + " خطوات ونفذت " + toolSteps
                    + " — قولّي لو عايز أكمّل الباقي.)";
        }
        l.onAssistant(out);
        if (tts != null) tts.speak(out);
        saveHistory(userText, out);
    }

    private OpenAiClient.Reply callModel(OpenAiClient.ToolSink sink) throws Exception {
        JSONArray tools = planMode ? null : Tools.schemaCached();
        return OpenAiClient.chatStream(prefs.baseUrl(), prefs.apiKey(), prefs.model(),
                messages, tools, MAX_TOKENS, sink);
    }

    private void switchToPlanMode(String why) {
        planMode = true;
        l.onProgress("المزود مش بيدعم الأدوات — بحوّل لخطة JSON");
        messages = new JSONArray();
        try {
            put(messages, "system", planPrompt());
            put(messages, "user", userText);
        } catch (JSONException ignored) {
        }
    }

    /** ينفّذ خطوات خطة JSON ويرجّع النتايج للموديل. */
    private void executePlanSteps(JSONArray steps, String rawText) {
        StringBuilder res = new StringBuilder();
        for (int i = 0; i < steps.length() && !cancelled; i++) {
            JSONObject st = steps.optJSONObject(i);
            if (st == null) continue;
            String name = st.optString("tool", st.optString("name", ""));
            if (name.isEmpty()) continue;
            JSONObject args = st.optJSONObject("args");
            if (args == null) args = new JSONObject();
            String result = runTool(name, args);
            res.append("- ").append(name).append(": ").append(trim(result, 500)).append('\n');
            if (stopReason != null) {
                try {
                    put(messages, "assistant", rawText);
                    put(messages, "user", "الخطوات اتوقفت: " + stopReason
                            + "\nرد بـ{\"final\":\"<شرح قصير للمستخدم إيه اللي وقف وإيه اللي محتاجه>\"}");
                } catch (JSONException ignored) {
                }
                return;
            }
        }
        try {
            put(messages, "assistant", rawText);
            put(messages, "user", "نتايج الخطوات:\n" + res
                    + "\nكمّل الخطوات الباقية، أو رد بـ{\"final\":\"...\"} لو خلصت.");
        } catch (JSONException ignored) {
        }
    }

    private static JSONObject parsePlan(String text) {
        if (text == null) return null;
        String t = text.trim();
        int a = t.indexOf('{');
        int b = t.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            return new JSONObject(t.substring(a, b + 1));
        } catch (Exception e) {
            return null;
        }
    }

    private static JSONObject parseArgs(String raw) {
        try {
            return raw == null || raw.trim().isEmpty() ? new JSONObject() : new JSONObject(raw);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    /** بينفذ أداة واحدة ويرجع نتيجتها (من غير ما يضيف رسالة). */
    private String runTool(String name, JSONObject args) {
        String sig = RepeatGuard.sig(name, args == null ? "{}" : args.toString());
        if (guard.blocked(sig)) {
            stopReason = "جربت «" + Tools.labelAr(name) + "» مرتين ومش نافع، فوقفت. "
                    + "اللي واقف قدامي: آخر نتيجة كانت: " + trim(lastFail, 160);
            MovementLog.add(act, "وقفت بعد فشلين متكررين: " + name);
            return stopReason;
        }
        toolSteps++;
        l.onProgress(Tools.verbAr(name) + (expectedSteps > 1 ? " — خطوة " + toolSteps + " من " + expectedSteps : ""));
        long t0 = System.currentTimeMillis();
        String result = tools.run(name, args);
        long ms = System.currentTimeMillis() - t0;
        boolean okStep = !looksFailure(result);
        Diag.step(act, name, okStep, ms, okStep ? "" : result);
        MovementLog.add(act, (okStep ? "✓ " : "✗ ") + name + " " + ms + "ms");
        l.onTool(name, result);
        if (looksFailure(result)) {
            lastFail = result;
            if (guard.fail(sig)) {
                stopReason = "جربت «" + Tools.labelAr(name) + "» مرتين ومش نافع، فوقفت. "
                        + "اللي واقف قدامي: " + trim(result, 160);
            }
        } else {
            guard.ok(sig);
            done.add(new String[]{name, result});
        }
        return result;
    }

    private void appendToolMessage(String callId, String result) {
        try {
            JSONObject tm = new JSONObject();
            tm.put("role", "tool");
            tm.put("tool_call_id", callId);
            tm.put("content", trim(result, 4000));
            messages.put(tm);
        } catch (JSONException ignored) {
        }
    }

    private void maybeAttachShot(String name, String result) {
        if ("screenshot".equals(name) && prefs.vision() && !cancelled) {
            attachScreenshot(messages, result);
        }
    }

    // --------------------------------------------------------------- helpers

    /** نتيجة الأداة دي فشل؟ (علشان مانقولش «تم» على حاجة مانفعتش) */
    public static boolean looksFailure(String r) {
        if (r == null || r.trim().isEmpty()) return true;
        String s = r.trim();
        String[] bad = {"خطأ", "مش قادر", "مش لاقي", "مفيش", "المستخدم رفض", "ميزة",
                "التصوير فشل", "أداة غير معروفة", "محتاج", "مقفولة", "اتلغى"};
        for (String b : bad) {
            if (s.startsWith(b)) return true;
        }
        return false;
    }

    /** تسجيل طلب في سجل التشخيص. */
    private void diag(String error, OpenAiClient.Reply r) {
        if (act == null) return;
        String snippet;
        if (r == null) {
            snippet = OpenAiClient.lastSnippet;
        } else if (r.toolCalls != null && r.toolCalls.length() > 0) {
            snippet = "tool_calls=" + r.toolCalls.length()
                    + (r.content == null || r.content.isEmpty() ? "" : " | " + r.content);
        } else {
            snippet = r.content == null ? "" : r.content;
        }
        Diag.record(act, prefs.model(), OpenAiClient.lastStatus, error, snippet, OpenAiClient.lastMs);
    }

    private static void put(JSONArray arr, String role, String content) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("role", role);
        o.put("content", content);
        arr.put(o);
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String strip(String s) {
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

    private void saveHistory(String user, String assistant) {
        try {
            JSONArray old = new JSONArray(prefs.history());
            JSONArray out = new JSONArray();
            int start = Math.max(0, old.length() - (MAX_HISTORY - 2));
            for (int i = start; i < old.length(); i++) out.put(old.getJSONObject(i));
            put(out, "user", trim(user, 1500));
            put(out, "assistant", trim(assistant, 1500));
            prefs.setHistory(out.toString());
        } catch (Exception ignored) {
        }
    }
}
