import com.sun.net.httpserver.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.InetSocketAddress;

/** قياس: الأداة بتتنفذ امتى في الستريم مقارنة بالرد الكامل (سيرفر محلي صناعي). */
public class StreamBench {
    public static void main(String[] a) throws Exception {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/v1/chat/completions", new HttpHandler() {
            public void handle(HttpExchange ex) throws IOException {
                new BufferedReader(new InputStreamReader(ex.getRequestBody(), "UTF-8")).readLine();
                StringBuilder sb = new StringBuilder();
                sb.append("data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"c1\",\"function\":")
                  .append("{\"name\":\"read_screen\",\"arguments\":\"{}\"}}]}}]}\n\n");
                for (int i = 0; i < 4; i++) {
                    sb.append("data: {\"choices\":[{\"delta\":{\"content\":\"كلمة \"}}]}\n\n");
                }
                sb.append("data: [DONE]\n\n");
                byte[] b = sb.toString().getBytes("UTF-8");
                ex.getResponseHeaders().add("Content-Type", "text/event-stream");
                ex.sendResponseHeaders(200, b.length);
                OutputStream os = ex.getResponseBody();
                // كل chunk بيتكتب لوحده بفاصل 150ms (زي موديل بيولّد)
                String[] parts = sb.toString().split("\n\n");
                for (String p : parts) {
                    os.write((p + "\n\n").getBytes("UTF-8"));
                    os.flush();
                    try { Thread.sleep(150); } catch (InterruptedException e) { }
                }
                os.close();
            }
        });
        s.start();
        String base = "http://127.0.0.1:" + s.getAddress().getPort() + "/v1";
        JSONArray msgs = new JSONArray();
        JSONObject m = new JSONObject();
        m.put("role", "user");
        m.put("content", "اقرا الشاشة");
        msgs.put(m);
        final long[] firedAt = {0};
        long t0 = System.currentTimeMillis();
        com.rafiq.app.OpenAiClient.Reply r = com.rafiq.app.OpenAiClient.chatStream(
                base, "k", "m", msgs, null, 0, new com.rafiq.app.OpenAiClient.ToolSink() {
                    public void onToolCall(String id, String name, String args) {
                        if (firedAt[0] == 0) firedAt[0] = System.currentTimeMillis() - t0;
                    }
                });
        long total = System.currentTimeMillis() - t0;
        System.out.println("أول أداة اتنفذت بعد: " + firedAt[0] + " ms");
        System.out.println("الرد خلص بعد:      " + total + " ms");
        System.out.println("المكسب:            " + (total - firedAt[0]) + " ms (الشغل بيبدأ قبل ما الموديل يخلص)");
        System.out.println("نص الرد: " + r.content.trim());
        s.stop(0);
    }
}
