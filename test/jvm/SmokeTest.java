import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.util.HashSet;
import java.util.Set;

/** اختبار JVM لطبقة الموديل + مخطط الأدوات (مش جزء من التطبيق). */
public class SmokeTest {

    static int fails = 0;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + what);
        if (!ok) fails++;
    }

    public static void main(String[] args) throws Exception {
        JSONArray tools = com.rafiq.app.Tools.schema();
        check(tools.length() >= 18, "عدد الأدوات = " + tools.length());
        Set<String> names = new HashSet<>();
        boolean shape = true;
        for (int i = 0; i < tools.length(); i++) {
            JSONObject t = tools.getJSONObject(i);
            JSONObject fn = t.getJSONObject("function");
            names.add(fn.getString("name"));
            if (!"function".equals(t.getString("type"))) shape = false;
            if (fn.getString("description").trim().isEmpty()) shape = false;
            JSONObject p = fn.getJSONObject("parameters");
            if (!"object".equals(p.getString("type"))) shape = false;
            if (!p.has("properties")) shape = false;
        }
        check(shape, "كل أداة ليها type/function/name/description/parameters");
        check(names.size() == tools.length(), "أسماء الأدوات فريدة (" + names.size() + ")");
        check(names.contains("read_screen") && names.contains("open_app") && names.contains("click")
                && names.contains("type_text") && names.contains("screenshot") && names.contains("set_timer"),
                "الأدوات الأساسية موجودة");

        final String[] captured = new String[2];
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/models", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                String auth = ex.getRequestHeaders().getFirst("Authorization");
                if (auth == null || !auth.contains("good-key")) {
                    send(ex, 401, "{\"error\":{\"message\":\"invalid api key\"}}");
                    return;
                }
                send(ex, 200, "{\"data\":[{\"id\":\"zeta-model\"},{\"id\":\"alpha-model\"}]}");
            }
        });
        server.createContext("/v1/chat/completions", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                captured[0] = ex.getRequestMethod();
                captured[1] = new String(readAll(ex.getRequestBody()), "UTF-8");
                String auth = ex.getRequestHeaders().getFirst("Authorization");
                if (auth == null || !auth.contains("good-key")) {
                    send(ex, 401, "{\"error\":{\"message\":\"invalid api key\"}}");
                    return;
                }
                JSONObject req = new JSONObject(captured[1]);
                JSONArray msgs = req.getJSONArray("messages");
                String last = msgs.getJSONObject(msgs.length() - 1).optString("content", "");
                if (last.contains("tool_result_present")) {
                    send(ex, 200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"تمام، قريت الشاشة.\"}}]}");
                } else {
                    send(ex, 200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":null,"
                            + "\"tool_calls\":[{\"id\":\"call_1\",\"type\":\"function\",\"function\":"
                            + "{\"name\":\"read_screen\",\"arguments\":\"{}\"}}]}}]}");
                }
            }
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";

        JSONArray msgs = new JSONArray();
        JSONObject m = new JSONObject();
        m.put("role", "user");
        m.put("content", "اقرا الشاشة يا رفيق");
        msgs.put(m);

        com.rafiq.app.OpenAiClient.Reply r =
                com.rafiq.app.OpenAiClient.chat(base, "good-key", "test-model", msgs, tools, 0);
        check("POST".equals(captured[0]), "الطلب POST");
        JSONObject sent = new JSONObject(captured[1]);
        check("test-model".equals(sent.getString("model")), "اسم الموديل اتبعت");
        check(sent.getJSONArray("tools").length() == tools.length(), "الأدوات اتبعتت في الطلب");
        check("اقرا الشاشة يا رفيق".equals(sent.getJSONArray("messages").getJSONObject(0).getString("content")),
                "العربي رجع زي ما هو (UTF-8 سليم)");
        check(r.toolCalls != null && r.toolCalls.length() == 1, "اتقرا tool_call واحد");
        check("read_screen".equals(r.toolCalls.getJSONObject(0).getJSONObject("function").getString("name")),
                "اسم الأداة اللي رجعت صح");

        try {
            com.rafiq.app.OpenAiClient.chat(base, "bad", "m", msgs, null, 0);
            check(false, "المفروض المفتاح الغلط يفشل");
        } catch (IOException e) {
            check(e.getMessage().contains("401"), "خطأ 401 اترجم لرسالة عربية: " + e.getMessage());
        }

        JSONArray msgs2 = new JSONArray();
        JSONObject u = new JSONObject();
        u.put("role", "user");
        u.put("content", "tool_result_present");
        msgs2.put(u);
        com.rafiq.app.OpenAiClient.Reply r2 =
                com.rafiq.app.OpenAiClient.chat(base, "good-key", "test-model", msgs2, tools, 0);
        check(r2.toolCalls == null && "تمام، قريت الشاشة.".equals(r2.content), "رد نصي عادي اتقرا صح");

        // قايمة الموديلات
        java.util.List<String> models = com.rafiq.app.OpenAiClient.listModels(base, "good-key");
        check(models.size() == 2 && models.get(0).equals("alpha-model") && models.get(1).equals("zeta-model"),
                "/models اترتبت صح: " + models);
        try {
            com.rafiq.app.OpenAiClient.listModels(base, "bad");
            check(false, "المفروض /models بمفتاح غلط يفشل");
        } catch (IOException e) {
            check(e.getMessage().contains("401"), "/models خطأ 401 اترجم: " + e.getMessage());
        }

        // المزودون
        com.rafiq.app.Providers.P[] provs = com.rafiq.app.Providers.ALL;
        java.util.Set<String> ids = new HashSet<>();
        boolean provOk = true;
        for (com.rafiq.app.Providers.P p : provs) {
            ids.add(p.id);
            if (p.custom) {
                if (p.baseUrl != null && !p.baseUrl.isEmpty()) provOk = false;
            } else {
                if (p.baseUrl == null || !p.baseUrl.startsWith("http")) provOk = false;
                if (p.fallback == null || p.fallback.length == 0) provOk = false;
            }
        }
        check(provs.length >= 9 && ids.size() == provs.length, "المزودون: " + provs.length + " مزود بأسماء فريدة");
        check(provOk, "كل مزود ليه رابط جاهز وقايمة احتياطية (والمخصص رابط فاضي)");

        // تقدير عدد الخطوات
        check(com.rafiq.app.PlanSplit.count("افتح الواتساب") == 1, "خطوة واحدة: افتح الواتساب");
        check(com.rafiq.app.PlanSplit.count("اقرا الشاشة") == 1, "خطوة واحدة: اقرا الشاشة");
        check(com.rafiq.app.PlanSplit.count("ظبط مؤقت 10 دقايق") == 1, "خطوة واحدة: ظبط مؤقت");
        check(com.rafiq.app.PlanSplit.count("افتح الواتساب وفي شات كذا ابعت رقم كذا") >= 2,
                "متعدد: افتح + ابعت = " + com.rafiq.app.PlanSplit.count("افتح الواتساب وفي شات كذا ابعت رقم كذا"));
        check(com.rafiq.app.PlanSplit.count("افتح يوتيوب بعدين ابحث عن اغاني") >= 2,
                "متعدد: بعدين = " + com.rafiq.app.PlanSplit.count("افتح يوتيوب بعدين ابحث عن اغاني"));
        check(com.rafiq.app.Tools.compactSpec().contains("open_app") && com.rafiq.app.Tools.compactSpec().length() > 200,
                "وصف الأدوات المختصر (لمسار خطة JSON) اتولد");

        // مزود بأسرع موديل + أدوات السرعة
        boolean fastOk = true;
        for (com.rafiq.app.Providers.P p : provs) {
            if (p.custom) continue;
            if (p.fast == null || p.fast.isEmpty()) fastOk = false;
            boolean inFallback = false;
            for (String fm : p.fallback) if (fm.equals(p.fast)) inFallback = true;
            if (!inFallback) fastOk = false;
        }
        check(fastOk, "كل مزود ليه «أسرع موديل» موجود في القايمة");
        boolean hasRunSteps = false, hasWaitFor = false;
        for (int i = 0; i < tools.length(); i++) {
            String n = tools.getJSONObject(i).getJSONObject("function").getString("name");
            if ("run_steps".equals(n)) hasRunSteps = true;
            if ("wait_for".equals(n)) hasWaitFor = true;
        }
        check(hasRunSteps && hasWaitFor, "أدوات السرعة (run_steps + wait_for) موجودة");

        // روتين البحث: صياغات ومطابقة
        java.util.List<String> vars = com.rafiq.app.Tools.variants("مسلسل الهروب الكبير");
        check(vars.size() >= 2 && vars.get(0).equals("مسلسل الهروب الكبير"), "صياغات البحث: " + vars);
        check(vars.contains("مسلسل الهروب"), "الصياغة المختصرة (أول كلمتين) موجودة");
        check(com.rafiq.app.Tools.score("واتساب", "واتساب") == 100, "تطابق تام = 100");
        check(com.rafiq.app.Tools.score("الهروب", "مسلسل الهروب الكبير") > 0, "تطابق جزئي > 0");
        check(com.rafiq.app.Tools.score("فيلم", "اغنية جديدة") == 0, "مفيش تطابق = 0 (مفيش دوس عشوائي)");

        // تصنيف نتيجة الأداة
        check(!com.rafiq.app.Agent.looksFailure("فتحت واتساب (com.whatsapp)"), "نتيجة ناجحة مش فشل");
        check(com.rafiq.app.Agent.looksFailure("خطأ في click: NPE"), "الخطأ بيتصنف فشل");
        check(com.rafiq.app.Agent.looksFailure("مش لاقي \"كذا\" بعد 3 محاولات"), "فشل البحث بيتصنف فشل");

        // ---------- اختيار زرار الإرسال والتحقق من الإرسال (منطق نقي)
        check(com.rafiq.app.Tools.looksLikeSendButton("", "Send", "com.whatsapp:id/send"),
                "زرار إرسال بالوصف الإنجليزي");
        check(com.rafiq.app.Tools.looksLikeSendButton("إرسال", "", ""), "زرار إرسال بالعربي");
        check(com.rafiq.app.Tools.looksLikeSendButton("", "", "com.x.telegram:id/ic_send"),
                "زرار إرسال من الـid");
        check(!com.rafiq.app.Tools.looksLikeSendButton("رجوع", "Back", "com.x:id/back"),
                "زرار الرجوع مش إرسال");
        check(!com.rafiq.app.Tools.looksLikeSendButton("", "", "com.x:id/sendLater"),
                "sendLater مش إرسال (مش بنضغط عشوائي)");
        check(com.rafiq.app.Tools.verifiedSend("", true, "سلام يا محمد"), "خانة فضيت + النص ظاهر = إرسال متأكد");
        check(!com.rafiq.app.Tools.verifiedSend("سلام يا محمد", false, "سلام يا محمد"),
                "النص لسه في الخانة = مش إرسال");
        check(!com.rafiq.app.Tools.verifiedSend("", false, "سلام يا محمد"),
                "مفيش النص في الشات = مش إرسال");
        check(!com.rafiq.app.Tools.verifiedSend("", true, "  "), "نص فاضي = مش إرسال");

        // ---------- streaming: تنفيذ الأداة أول ما تكتمل أثناء الستريم
        server.createContext("/sse/v1/chat/completions", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                readAll(ex.getRequestBody());
                String sse = "data: {\"choices\":[{\"delta\":{\"content\":\"بح\"}}]}\n\n"
                        + "data: {\"choices\":[{\"delta\":{\"content\":\"ث عنك\"}}]}\n\n"
                        + "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_s1\","
                        + "\"function\":{\"name\":\"read_screen\",\"arguments\":\"{\\\"a\\\"\"}}]}}]}\n\n"
                        + "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,"
                        + "\"function\":{\"arguments\":\":1}\"}}]}}]}\n\n"
                        + "data: [DONE]\n\n";
                byte[] b = sse.getBytes("UTF-8");
                ex.getResponseHeaders().add("Content-Type", "text/event-stream");
                ex.sendResponseHeaders(200, b.length);
                ex.getResponseBody().write(b);
                ex.close();
            }
        });
        final String[] sinkGot = new String[2];
        final int[] sinkCount = {0};
        String sseBase = "http://127.0.0.1:" + server.getAddress().getPort() + "/sse/v1";
        com.rafiq.app.OpenAiClient.Reply sr = com.rafiq.app.OpenAiClient.chatStream(
                sseBase, "good-key", "test-model", msgs, tools, 0, new com.rafiq.app.OpenAiClient.ToolSink() {
                    @Override
                    public void onToolCall(String id, String name, String argsJson) {
                        sinkCount[0]++;
                        sinkGot[0] = id + "|" + name + "|" + argsJson;
                    }
                });
        check(sinkCount[0] == 1, "الستريم نفذ الأداة مرة واحدة بالظبط (" + sinkCount[0] + ")");
        check("call_s1|read_screen|{\"a\":1}".equals(sinkGot[0]), "الـtool_call اتجمع صح: " + sinkGot[0]);
        check("بحث عنك".equals(sr.content), "النص المتقطع اتجمع: " + sr.content);
        check(sr.toolCalls != null && sr.toolCalls.length() == 1, "الرد النهائي فيه tool_call واحد");
        check(sr.firedIds.size() == 1, "اتسجل إن الأداة اتنفذت بدري (مش هتتنفذ تاني)");

        // نفس الطلب على سيرفر مش بيدعم الستريم → يرجع للرد الكامل
        final int[] fallbackSink = {0};
        com.rafiq.app.OpenAiClient.Reply fr = com.rafiq.app.OpenAiClient.chatStream(
                base, "good-key", "test-model", msgs, tools, 0, new com.rafiq.app.OpenAiClient.ToolSink() {
                    @Override
                    public void onToolCall(String id, String name, String argsJson) {
                        fallbackSink[0]++;
                    }
                });
        check(fallbackSink[0] == 1, "لو مفيش ستريم: الأداة اتنفذت من الرد الكامل");
        check(fr.toolCalls != null && fr.toolCalls.length() == 1, "الرد الكامل رجع tool_call");

        // ---------- فهم الطلب كوحدة واحدة
        com.rafiq.app.RequestParser.Parsed p1 = com.rafiq.app.RequestParser.parse(
                "ادخل لـ samsung music واعمل الجهاز عشان اغني after party");
        check(p1.app.toLowerCase().contains("samsung music"), "التطبيق اتقرا: " + p1.app);
        check(com.rafiq.app.RequestParser.PLAY.equals(p1.action), "الفعل تشغيل: " + p1.action);
        check("after party".equals(p1.item), "اسم الأغنية اتقرا: " + p1.item);
        check(p1.unclear.contains("اعمل"), "الجزء المش مفهوم اتفصل: " + p1.unclear);
        check(p1.needsQuestion(), "لازم يسأل سؤال واحد");
        check(p1.understoodAr.contains("after party"), "صياغة الفهم: " + p1.understoodAr);

        com.rafiq.app.RequestParser.Parsed p2 = com.rafiq.app.RequestParser.parse(
                "شغل أغنية بعد الفرح على سبوتيفاي");
        check(p2.app.contains("سبوتيفاي"), "تطبيق عربي: " + p2.app);
        check(com.rafiq.app.RequestParser.PLAY.equals(p2.action), "فعل عربي = تشغيل");
        check(p2.item.contains("بعد الفرح"), "اسم الأغنية العربي: " + p2.item);
        check(!p2.needsQuestion(), "طلب واضح ميسألش: " + p2.unclear);

        com.rafiq.app.RequestParser.Parsed p3 = com.rafiq.app.RequestParser.parse("افتح يوتيوب");
        check(p3.app.contains("يوتيوب") || p3.app.toLowerCase().contains("youtube"), "فتح تطبيق: " + p3.app);
        check(!p3.needsQuestion(), "طلب بسيط ميسألش");

        com.rafiq.app.RequestParser.Parsed p4 = com.rafiq.app.RequestParser.parse("ابعت رسالة لماما");
        check(com.rafiq.app.RequestParser.SEND.equals(p4.action), "فعل إرسال");
        check(!p4.needsQuestion(), "إرسال واضح ميسألش: " + p4.unclear);

        // ---------- خطة البحث جوه التطبيق
        com.rafiq.app.UiScreen scr = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode top = new com.rafiq.app.UiNode(1);
        top.text = "Samsung Music";
        top.top = 10;
        scr.add(top);
        com.rafiq.app.SearchPlanner.Decision d0 = com.rafiq.app.SearchPlanner.findSearch(scr, 0, false);
        check(d0.step == com.rafiq.app.SearchPlanner.STEP_NONE || d0.step == com.rafiq.app.SearchPlanner.STEP_SWIPE,
                "شاشة من غير بحث: مش بندوس عشوائي (" + d0.step + ")");

        com.rafiq.app.UiNode field = new com.rafiq.app.UiNode(2);
        field.editable = true;
        field.desc = "ابحث في المكتبة";
        field.top = 60;
        scr.add(field);
        com.rafiq.app.SearchPlanner.Decision d1 = com.rafiq.app.SearchPlanner.findSearch(scr, 0, false);
        check(d1.step == com.rafiq.app.SearchPlanner.STEP_TYPE && d1.index == 2,
                "خانة بحث ظاهرة → نكتب فيها (" + d1.step + ")");

        com.rafiq.app.UiScreen scr2 = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode icon = new com.rafiq.app.UiNode(3);
        icon.clickable = true;
        icon.desc = "Search";
        icon.top = 30;
        scr2.add(icon);
        com.rafiq.app.SearchPlanner.Decision d2 = com.rafiq.app.SearchPlanner.findSearch(scr2, 0, false);
        check(d2.step == com.rafiq.app.SearchPlanner.STEP_TAP_SEARCH && d2.index == 3,
                "أيقونة بحث → ندوسها (" + d2.step + ")");

        com.rafiq.app.UiScreen scr3 = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode more = new com.rafiq.app.UiNode(4);
        more.clickable = true;
        more.desc = "More options";
        more.top = 30;
        scr3.add(more);
        com.rafiq.app.SearchPlanner.Decision d3 = com.rafiq.app.SearchPlanner.findSearch(scr3, 0, false);
        check(d3.step == com.rafiq.app.SearchPlanner.STEP_OPEN_MORE && d3.index == 4,
                "قائمة ⋮ → بنفتحها بس للبحث (" + d3.step + ")");
        com.rafiq.app.UiNode menuSearch = new com.rafiq.app.UiNode(5);
        menuSearch.clickable = true;
        menuSearch.text = "Search";
        menuSearch.top = 200;
        scr3.add(menuSearch);
        com.rafiq.app.SearchPlanner.Decision d4 = com.rafiq.app.SearchPlanner.findSearch(scr3, 1, false);
        check(d4.step == com.rafiq.app.SearchPlanner.STEP_TAP_SEARCH && d4.index == 5,
                "جوه القائمة فيه بحث → بنختاره (" + d4.step + ")");
        com.rafiq.app.UiScreen scr4 = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode more2 = new com.rafiq.app.UiNode(6);
        more2.clickable = true;
        more2.desc = "More options";
        more2.top = 30;
        scr4.add(more2);
        com.rafiq.app.SearchPlanner.Decision d5 = com.rafiq.app.SearchPlanner.findSearch(scr4, 1, false);
        check(d5.step == com.rafiq.app.SearchPlanner.STEP_CLOSE_MENU,
                "قائمة من غير بحث → بنقفلها (" + d5.step + ")");
        com.rafiq.app.SearchPlanner.Decision d6 = com.rafiq.app.SearchPlanner.findSearch(scr4, 2, false);
        check(d6.step == com.rafiq.app.SearchPlanner.STEP_SWIPE, "بعد كده سحب لتحت (" + d6.step + ")");
        com.rafiq.app.SearchPlanner.Decision d7 = com.rafiq.app.SearchPlanner.findSearch(scr4, 2, true);
        check(d7.step == com.rafiq.app.SearchPlanner.STEP_NONE, "مفيش بحث خالص → نقول كده (" + d7.step + ")");

        // نتيجة البحث: أول نتيجة تحت الخانة
        com.rafiq.app.UiScreen res = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode f2 = new com.rafiq.app.UiNode(10);
        f2.editable = true;
        f2.desc = "Search";
        f2.top = 50;
        res.add(f2);
        com.rafiq.app.UiNode chip = new com.rafiq.app.UiNode(11);
        chip.clickable = true;
        chip.text = "Songs";
        chip.top = 80;
        res.add(chip);
        com.rafiq.app.UiNode song = new com.rafiq.app.UiNode(12);
        song.clickable = true;
        song.text = "After Party";
        song.top = 200;
        res.add(song);
        com.rafiq.app.SearchPlanner.Decision pick = com.rafiq.app.SearchPlanner.pickResult(res, "after party");
        check(pick != null && pick.index == 12, "اختار النتيجة المطابقة: " + (pick == null ? "null" : pick.note));

        // ---------- التحقق من التشغيل
        com.rafiq.app.UiScreen playing = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode pauseBtn = new com.rafiq.app.UiNode(20);
        pauseBtn.clickable = true;
        pauseBtn.desc = "Pause";
        playing.add(pauseBtn);
        com.rafiq.app.UiNode title = new com.rafiq.app.UiNode(21);
        title.text = "After Party";
        playing.add(title);
        check(com.rafiq.app.PlaybackCheck.verdict(playing) == com.rafiq.app.PlaybackCheck.PLAYING,
                "علامة الإيقاف المؤقت = بيشتغل");
        check(com.rafiq.app.PlaybackCheck.showsTrack(playing, "after party"), "الاسم ظاهر على الشاشة");

        com.rafiq.app.UiScreen paused = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode playBtn = new com.rafiq.app.UiNode(22);
        playBtn.clickable = true;
        playBtn.desc = "Play";
        paused.add(playBtn);
        check(com.rafiq.app.PlaybackCheck.verdict(paused) == com.rafiq.app.PlaybackCheck.PAUSED,
                "زرار تشغيل = واقف");
        check(com.rafiq.app.PlaybackCheck.verdict(new com.rafiq.app.UiScreen())
                == com.rafiq.app.PlaybackCheck.UNKNOWN, "شاشة فاضية = مش معروف");

        // ---------- مفيش تكرار لنفس المحاولة الفاشلة
        com.rafiq.app.RepeatGuard g = new com.rafiq.app.RepeatGuard(2);
        String sig = com.rafiq.app.RepeatGuard.sig("click", "{\"text\":\"More options\"}");
        check(!g.fail(sig), "أول فشل: لسه بنجرب");
        check(g.fail(sig), "تاني فشل: وقف");
        check(g.blocked(sig), "الخطوة بقت ممنوعة");
        check(!g.blocked(com.rafiq.app.RepeatGuard.sig("click", "{\"text\":\"Search\"}")),
                "خطوة تانية مش ممنوعة");
        g.ok(sig);
        check(!g.blocked(sig), "نجاح بيمسح الفشل");

        // ---------- كل أداة في المخطط ليها قدرة مسجلة (مراجعة التغطية)
        int unmapped = 0;
        StringBuilder unmappedNames = new StringBuilder();
        for (int i = 0; i < tools.length(); i++) {
            String nm = tools.getJSONObject(i).getJSONObject("function").getString("name");
            String capId = com.rafiq.app.Capabilities.capIdForTool(nm);
            if (capId == null || com.rafiq.app.Capabilities.byId(capId) == null) {
                unmapped++;
                unmappedNames.append(nm).append(' ');
            }
        }
        check(unmapped == 0, "كل أداة ليها قدرة مسجلة (" + tools.length() + " أداة) ناقص: " + unmappedNames);
        check(com.rafiq.app.Capabilities.count() >= tools.length(),
                "عدد القدرات " + com.rafiq.app.Capabilities.count());
        check(com.rafiq.app.Capabilities.selfCheckable().size() >= 8,
                "قدرات بتتفحص لوحدها: " + com.rafiq.app.Capabilities.selfCheckable().size());

        // ---------- التحقق من إن الحركة عملت حاجة
        com.rafiq.app.UiScreen a1 = new com.rafiq.app.UiScreen();
        a1.pkg = "com.whatsapp";
        com.rafiq.app.UiNode n1 = new com.rafiq.app.UiNode(1);
        n1.text = "المحادثات";
        a1.add(n1);
        com.rafiq.app.UiScreen a2 = new com.rafiq.app.UiScreen();
        a2.pkg = "com.whatsapp";
        com.rafiq.app.UiNode n2 = new com.rafiq.app.UiNode(1);
        n2.text = "أحمد";
        a2.add(n2);
        check(com.rafiq.app.Verify.changed(a1, a2), "الشاشة اتغيرت = تأكيد");
        check(!com.rafiq.app.Verify.changed(a1, a1), "نفس الشاشة = مش متأكد");
        check(com.rafiq.app.Verify.inForeground(a1, "com.whatsapp"), "الحزمة قدامنا");
        check(!com.rafiq.app.Verify.inForeground(a1, "com.android.settings"), "حزمة تانية مش قدامنا");
        check(com.rafiq.app.Verify.hasText(a2, "أحمد"), "النص ظاهر");
        check(!com.rafiq.app.Verify.hasText(a2, "محمد"), "نص مش موجود");
        com.rafiq.app.UiScreen a3 = new com.rafiq.app.UiScreen();
        com.rafiq.app.UiNode ed = new com.rafiq.app.UiNode(2);
        ed.editable = true;
        ed.text = "أنا جاي";
        a3.add(ed);
        check(com.rafiq.app.Verify.fieldHas(a3, "أنا جاي"), "النص وصل للخانة");
        check(!com.rafiq.app.Verify.fieldHas(a3, "حاجة تانية"), "نص تاني مش في الخانة");

        server.stop(0);
        System.out.println(fails == 0 ? "== ALL PASS" : ("== FAILS: " + fails));
        if (fails > 0) System.exit(1);
    }

    static void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body.getBytes("UTF-8");
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }
}
