import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** قياس فرق الـkeep-alive في زمن الطلب (مش جزء من التطبيق). */
public class Bench {

    static final int SERVER_DELAY_MS = 50;
    static final int N = 10;

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                readAll(ex.getRequestBody());
                try {
                    Thread.sleep(SERVER_DELAY_MS);
                } catch (InterruptedException ignored) {
                }
                byte[] b = ("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"تمام\"}}]}")
                        .getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(200, b.length);
                ex.getResponseBody().write(b);
                ex.close();
            }
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";

        JSONArray msgs = new JSONArray();
        JSONObject m = new JSONObject();
        m.put("role", "user");
        m.put("content", "اختبار");
        msgs.put(m);

        // تسخين
        com.rafiq.app.OpenAiClient.chat(base, "k", "model", msgs, null, 0);
        oldStyle(base, msgs);

        long t0 = System.nanoTime();
        for (int i = 0; i < N; i++) {
            com.rafiq.app.OpenAiClient.chat(base, "k", "model", msgs, null, 0);
        }
        double keepAlive = (System.nanoTime() - t0) / 1e6 / N;

        t0 = System.nanoTime();
        for (int i = 0; i < N; i++) {
            oldStyle(base, msgs);
        }
        double disconnect = (System.nanoTime() - t0) / 1e6 / N;

        System.out.printf("خادم بياخد %dms لكل رد%n", SERVER_DELAY_MS);
        System.out.printf("keep-alive (0.6) : %.1f ms/طلب%n", keepAlive);
        System.out.printf("disconnect (0.5) : %.1f ms/طلب%n", disconnect);
        System.out.printf("الفرق لكل طلب  : %.1f ms%n", disconnect - keepAlive);
        server.stop(0);

        handshakeBench();
    }

    /** نفس منطق 0.5: قفل الاتصال بعد كل طلب. */
    static void oldStyle(String base, JSONArray msgs) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", "model");
        body.put("messages", msgs);
        HttpURLConnection c = (HttpURLConnection) new URL(base + "/chat/completions").openConnection();
        try {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Connection", "close");
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(payload.length);
            OutputStream os = c.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
            readAll(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    /**
     * محاكاة شبكة موبايل: كل اتصال جديد بيدفع 100ms مصافحة (TCP/TLS).
     */
    static void handshakeBench() throws Exception {
        final int HS = 100;
        final java.net.ServerSocket ss = new java.net.ServerSocket(0, 50,
                java.net.InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                while (!ss.isClosed()) {
                    try {
                        final java.net.Socket sock = ss.accept();
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    Thread.sleep(HS);
                                    java.io.BufferedReader br = new java.io.BufferedReader(
                                            new java.io.InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                                    java.io.OutputStream os = sock.getOutputStream();
                                    String line;
                                    while ((line = br.readLine()) != null) {
                                        os.write(("OK " + line + "\n").getBytes(StandardCharsets.UTF_8));
                                        os.flush();
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                        }).start();
                    } catch (Exception e) {
                        return;
                    }
                }
            }
        });
        t.setDaemon(true);
        t.start();
        int port = ss.getLocalPort();
        int rounds = 4;

        long t0 = System.nanoTime();
        java.net.Socket one = new java.net.Socket("127.0.0.1", port);
        java.io.BufferedReader r1 = new java.io.BufferedReader(
                new java.io.InputStreamReader(one.getInputStream(), StandardCharsets.UTF_8));
        java.io.OutputStream w1 = one.getOutputStream();
        for (int i = 0; i < rounds; i++) {
            w1.write(("req" + i + "\n").getBytes(StandardCharsets.UTF_8));
            w1.flush();
            r1.readLine();
        }
        one.close();
        double reuse = (System.nanoTime() - t0) / 1e6;

        t0 = System.nanoTime();
        for (int i = 0; i < rounds; i++) {
            java.net.Socket s2 = new java.net.Socket("127.0.0.1", port);
            java.io.BufferedReader r2 = new java.io.BufferedReader(
                    new java.io.InputStreamReader(s2.getInputStream(), StandardCharsets.UTF_8));
            java.io.OutputStream w2 = s2.getOutputStream();
            w2.write(("req" + i + "\n").getBytes(StandardCharsets.UTF_8));
            w2.flush();
            r2.readLine();
            s2.close();
        }
        double fresh = (System.nanoTime() - t0) / 1e6;

        System.out.printf("%nمحاكاة موبايل (مصافحة %dms لكل اتصال جديد، %d لفات):%n", HS, rounds);
        System.out.printf("اتصال واحد (keep-alive): %.0f ms%n", reuse);
        System.out.printf("اتصال جديد كل لفة      : %.0f ms%n", fresh);
        System.out.printf("الوفر الكلي            : %.0f ms%n", fresh - reuse);
        ss.close();
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }
}
