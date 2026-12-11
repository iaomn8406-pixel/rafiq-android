package com.rafiq.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** عميل لأي مزود متوافق مع OpenAI (chat completions + tools). */
public class OpenAiClient {

    private static volatile HttpURLConnection current;

    /** لتشخيص آخر طلب: كود الحالة، مقتطف من الرد، والمدة. */
    public static volatile int lastStatus = -1;
    public static volatile String lastSnippet = "";
    public static volatile long lastMs = 0;

    public static class Reply {
        public JSONObject message;
        public String content = "";
        public JSONArray toolCalls;
    }

    public static void cancelCurrent() {
        HttpURLConnection c = current;
        current = null;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Exception ignored) {
            }
        }
    }

    private static String trimSlash(String s) {
        String v = s == null ? "" : s.trim();
        while (v.endsWith("/")) v = v.substring(0, v.length() - 1);
        return v;
    }

    public static Reply chat(String baseUrl, String key, String model, JSONArray messages,
                             JSONArray tools, int maxTokens) throws IOException {
        try {
            return chatOnce(baseUrl, key, model, messages, tools, maxTokens);
        } catch (IOException e) {
            String m = e.getMessage() == null ? "" : e.getMessage();
            // بعض الموديلات (o-series) بترفض max_tokens — نعيد مرة واحدة من غيره
            if (maxTokens > 0 && m.toLowerCase(java.util.Locale.ROOT).contains("max_tokens")) {
                return chatOnce(baseUrl, key, model, messages, tools, 0);
            }
            throw e;
        }
    }

    private static Reply chatOnce(String baseUrl, String key, String model, JSONArray messages,
                                  JSONArray tools, int maxTokens) throws IOException {
        String url = trimSlash(baseUrl) + "/chat/completions";
        JSONObject body = new JSONObject();
        try {
            body.put("model", model);
            body.put("messages", messages);
            if (tools != null && tools.length() > 0) {
                body.put("tools", tools);
                body.put("tool_choice", "auto");
            }
            if (maxTokens > 0) body.put("max_tokens", maxTokens);
        } catch (Exception e) {
            throw new IOException("مشكلة في تجهيز الطلب: " + e.getMessage());
        }

        HttpURLConnection c;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
        } catch (Exception e) {
            throw new IOException("الرابط غلط: " + url);
        }
        current = c;
        long t0 = System.currentTimeMillis();
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(12000);
            c.setReadTimeout(60000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Authorization", "Bearer " + key);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Connection", "keep-alive");
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(payload.length);
            OutputStream os = c.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();

            int code = c.getResponseCode();
            String text = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            lastStatus = code;
            lastSnippet = text == null ? "" : text;
            if (code >= 400) throw new IOException(errorFor(code, text));
            if (text == null || text.trim().isEmpty()) throw new IOException("رد فاضي من السيرفر.");

            JSONObject json = new JSONObject(text);
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0)
                throw new IOException("الرد مافيهوش choices. اتأكد إن الرابط بيوصل لـ /chat/completions.");
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            if (msg == null) throw new IOException("الرد مش مفهوم (مفيش message).");

            Reply r = new Reply();
            r.message = msg;
            String content = msg.optString("content", "");
            if ("null".equals(content)) content = "";
            r.content = content;
            r.toolCalls = msg.optJSONArray("tool_calls");
            return r;
        } catch (org.json.JSONException e) {
            throw new IOException("الرد مش JSON صالح: " + e.getMessage());
        } finally {
            current = null;
            lastMs = System.currentTimeMillis() - t0;
            // النجاح: مانقفلش الاتصال عشان يفضل في الـkeep-alive pool
            if (lastStatus < 200 || lastStatus >= 300) {
                try {
                    c.disconnect();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static String test(String baseUrl, String key, String model) throws IOException {
        JSONArray msgs = new JSONArray();
        JSONObject m = new JSONObject();
        try {
            m.put("role", "user");
            m.put("content", "اكتب كلمة: تمام");
            msgs.put(m);
        } catch (Exception e) {
            throw new IOException(e.getMessage());
        }
        Reply r = chat(baseUrl, key, model, msgs, null, 24);
        String t = r.content == null ? "" : r.content.trim();
        return t.isEmpty() ? "الاتصال شغال (رد فاضي)." : "الاتصال شغال. الموديل رد: " + t;
    }

    /** بجيب قايمة الموديلات من /models عند المزود. */
    public static java.util.List<String> listModels(String baseUrl, String key) throws IOException {
        String url = trimSlash(baseUrl) + "/models";
        HttpURLConnection c;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
        } catch (Exception e) {
            throw new IOException("الرابط غلط: " + url);
        }
        current = c;
        try {
            c.setRequestMethod("GET");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Authorization", "Bearer " + key);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            String text = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            lastStatus = code;
            lastSnippet = text == null ? "" : text;
            if (code >= 400) throw new IOException(errorFor(code, text));
            JSONObject json = new JSONObject(text);
            JSONArray data = json.optJSONArray("data");
            if (data == null) data = json.optJSONArray("models");
            java.util.List<String> out = new java.util.ArrayList<>();
            if (data != null) {
                for (int i = 0; i < data.length(); i++) {
                    JSONObject o = data.optJSONObject(i);
                    if (o == null) continue;
                    String id = o.optString("id", o.optString("name", ""));
                    if (!id.isEmpty()) out.add(id);
                }
            }
            java.util.Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
            if (out.isEmpty()) throw new IOException("المزود رجّع قايمة فاضية.");
            return out;
        } catch (org.json.JSONException e) {
            throw new IOException("رد /models مش JSON صالح: " + e.getMessage());
        } finally {
            current = null;
            try {
                c.disconnect();
            } catch (Exception ignored) {
            }
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }

    private static String errorFor(int code, String body) {
        String detail = detailOf(body);
        String hint;
        if (code == 401) hint = "المفتاح مرفوض (401).";
        else if (code == 403) hint = "ممنوع (403) — المفتاح مش عنده صلاحية على الموديل ده.";
        else if (code == 404) hint = "مش لاقي المسار أو الموديل (404).";
        else if (code == 429) hint = "حد الاستخدام أو الرصيد (429).";
        else if (code >= 500) hint = "السيرفر عنده مشكلة (";
        else if (code == 400) hint = "المزود رفض الطلب (400).";
        else hint = "خطأ ";
        if (code >= 500) return hint + code + "). جرب تاني." + (detail.isEmpty() ? "" : " | " + detail);
        if (code == 401 || code == 403 || code == 404 || code == 429) {
            return hint + (detail.isEmpty() ? "" : " | " + detail);
        }
        return hint + " " + code + (detail.isEmpty() ? "" : " | " + detail);
    }

    /** يطلع رسالة/كود الخطأ من جسم رد المزود. */
    private static String detailOf(String body) {
        if (body == null) return "";
        try {
            JSONObject j = new JSONObject(body.trim());
            JSONObject e = j.optJSONObject("error");
            if (e == null) {
                String m = j.optString("message", "");
                return m.length() > 300 ? m.substring(0, 300) : m;
            }
            StringBuilder sb = new StringBuilder();
            String m = e.optString("message", "");
            if (!m.isEmpty()) sb.append(m.length() > 300 ? m.substring(0, 300) : m);
            String type = e.optString("type", "");
            String ec = e.optString("code", "");
            if (!type.isEmpty()) sb.append(" [type=").append(type).append(']');
            if (!ec.isEmpty()) sb.append(" [code=").append(ec).append(']');
            return sb.toString();
        } catch (Exception ignored) {
        }
        String s = body.trim().replace('\n', ' ');
        return s.length() > 300 ? s.substring(0, 300) : s;
    }

    /** المزود بيرفض tool calling؟ */
    public static boolean looksLikeToolRejection(String message) {
        if (message == null) return false;
        String m = message.toLowerCase(java.util.Locale.ROOT);
        return (m.contains("400") || m.contains("422") || m.contains("404"))
                && (m.contains("tool") || m.contains("function") || m.contains("unsupported")
                || m.contains("not support") || m.contains("invalid"));
    }
}
