package com.lyu323.aihub;

import java.io.*;
import java.net.*;
import java.util.*;

/** 把请求路由到设备上已安装的端侧引擎本地 API（ServLlama / OlliteRT / PocketPal / bako 等）。 */
public final class Router {
    public static volatile String upstream = "";   // 例如 127.0.0.1:8080
    public static volatile String apiKey = "";
    public static volatile String discovered = "未检测";

    public static final int[] PORTS = { 8080, 8081, 11434, 11435, 8765, 7788, 9000, 5000 };

    public static final class Resp {
        public final boolean ok; public final String text; public final String err;
        Resp(boolean ok, String text, String err) { this.ok=ok; this.text=text; this.err=err; }
    }

    /** 自动发现：扫描常见本地端口的 OpenAI 兼容 /v1/models。 */
    public static String autoDiscover() {
        StringBuilder hit = new StringBuilder();
        for (int p : PORTS) {
            String base = "127.0.0.1:" + p;
            try {
                String r = get("http://" + base + "/v1/models", 700);
                if (r != null && (r.contains("\"data\"") || r.contains("\"models\"") || r.contains("\"id\""))) {
                    if (hit.length() > 0) hit.append(", ");
                    hit.append(base);
                }
            } catch (Exception ignored) {}
        }
        String s = hit.length() == 0 ? "未发现本地引擎" : "发现：" + hit;
        discovered = s;
        if (upstream.length() == 0 && hit.length() > 0) upstream = hit.toString().split(",")[0].trim();
        return s;
    }

    public static Resp chat(String prompt, int maxTokens) {
        if (upstream == null || upstream.length() == 0) {
            return new Resp(false, null, "未配置上游引擎，使用内置微型内核");
        }
        try {
            String body = "{\"model\":\"local\",\"messages\":[{\"role\":\"user\",\"content\":"
                + json(prompt) + "}],\"max_tokens\":" + maxTokens + ",\"stream\":false}";
            String r = post("http://" + normalize(upstream) + "/v1/chat/completions", body, 30000);
            String content = extract(r, "\"content\":");
            if (content == null) content = extract(r, "\"text\":");
            if (content == null) return new Resp(false, null, "上游返回无法解析");
            return new Resp(true, unescape(content), null);
        } catch (Exception e) {
            return new Resp(false, null, "上游不可达：" + e.getClass().getSimpleName());
        }
    }

    private static String normalize(String s) {
        return s.startsWith("http") ? s.replaceFirst("^https?://", "").replaceAll("/$", "") : s;
    }
    public static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n");
            else if (c == '\r') b.append("\\r");
            else if (c == '\t') b.append("\\t");
            else b.append(c);
        }
        return b.append('"').toString();
    }
    private static String extract(String src, String key) {
        if (src == null) return null;
        int i = src.indexOf(key);
        if (i < 0) return null;
        int q = src.indexOf('"', i + key.length());
        if (q < 0) return null;
        StringBuilder b = new StringBuilder();
        for (int j = q + 1; j < src.length(); j++) {
            char c = src.charAt(j);
            if (c == '\\' && j + 1 < src.length()) { b.append(c).append(src.charAt(++j)); continue; }
            if (c == '"') break;
            b.append(c);
        }
        return b.toString();
    }
    public static String unescape(String s) {
        return s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\").replace("\\t", "\t");
    }

    private static String get(String url, int timeout) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeout); c.setReadTimeout(timeout);
        c.setRequestMethod("GET");
        if (apiKey.length() > 0) c.setRequestProperty("Authorization", "Bearer " + apiKey);
        try { return read(c); } finally { c.disconnect(); }
    }
    private static String post(String url, String body, int timeout) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(3000); c.setReadTimeout(timeout);
        c.setRequestMethod("POST");
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        if (apiKey.length() > 0) c.setRequestProperty("Authorization", "Bearer " + apiKey);
        c.setDoOutput(true);
        OutputStream os = c.getOutputStream();
        os.write(body.getBytes("UTF-8")); os.flush(); os.close();
        try { return read(c); } finally { c.disconnect(); }
    }
    private static String read(HttpURLConnection c) throws IOException {
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return new String(b.toByteArray(), "UTF-8");
    }
    private Router() {}
}
