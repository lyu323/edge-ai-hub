package com.lyu323.aihub;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.util.*;

/** 把手机变成「运行端」：前台服务常驻 + OpenAI 兼容本地 API，由内置 llama.cpp 引擎回答。 */
public class AiService extends Service {
    public static volatile boolean running = false;
    public static volatile int port = 8080;
    public static volatile String serviceKey = "";
    public static volatile String lastLog = "";
    public static volatile Listener listener;
    public interface Listener { void onLog(String s); }

    private ServerSocket server;
    private Thread acceptThread;
    public static volatile int requestCount = 0;
    public static volatile long tokenCount = 0;
    public static volatile StringBuilder accessLog = new StringBuilder();
    private static final String CH = "aihub_service";

    public static void log(String s) {
        lastLog = s;
        synchronized (accessLog) {
            accessLog.append("\n").append(s);
            if (accessLog.length() > 16000) accessLog.delete(0, accessLog.length() - 16000);
        }
        if (listener != null) listener.onLog(s);
        Log.i("AiHub", s);
    }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CH, "端侧AI中枢服务",
                NotificationManager.IMPORTANCE_LOW);
            c.setDescription("本地大模型 API 服务常驻通知");
            nm.createNotificationChannel(c);
        }
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null) {
            port = i.getIntExtra("port", 8080);
            serviceKey = i.getStringExtra("key");
            if (serviceKey == null) serviceKey = "";
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        Notification n = b.setContentTitle("端侧AI中枢 · 本地模型服务")
            .setContentText("端口 " + port + "　" + lanHint())
            .setSmallIcon(android.R.drawable.ic_dialog_info).setOngoing(true).build();
        startForeground(1, n);
        start();
        return START_STICKY;
    }

    private void start() {
        stop();
        try {
            server = new ServerSocket(port, 32, InetAddress.getByName("0.0.0.0"));
            running = true;
            log("服务已启动：0.0.0.0:" + port + "　" + lanHint());
        } catch (Exception e) { log("启动失败：" + e.getMessage()); return; }
        acceptThread = new Thread(new Runnable() { public void run() {
            while (running && server != null && !server.isClosed()) {
                try {
                    final Socket s = server.accept();
                    new Thread(new Runnable() { public void run() { handle(s); } }).start();
                } catch (Exception e) { if (running) log("accept：" + e.getMessage()); }
            }
        }}, "aihub-accept");
        acceptThread.start();
    }
    private void stop() {
        running = false;
        if (server != null) { try { server.close(); } catch (Exception ignored) {} server = null; }
        if (acceptThread != null) { try { acceptThread.interrupt(); } catch (Exception ignored) {} }
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(15000);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            String line = in.readLine();
            if (line == null) { s.close(); return; }
            String method = "GET", path = "/";
            String[] parts = line.split(" ");
            if (parts.length >= 2) { method = parts[0]; path = parts[1]; }
            int len = 0; String auth = ""; String h;
            while ((h = in.readLine()) != null && h.length() > 0) {
                String low = h.toLowerCase(Locale.ROOT);
                if (low.startsWith("content-length:")) {
                    try { len = Integer.parseInt(h.substring(15).trim()); } catch (Exception ignored) {}
                }
                if (low.startsWith("authorization:")) auth = h.substring(14).trim();
            }
            char[] body = new char[len]; int got = 0;
            while (got < len) { int r = in.read(body, got, len - got); if (r < 0) break; got += r; }
            String payload = new String(body, 0, got);
            if (serviceKey.length() > 0 && !("Bearer " + serviceKey).equals(auth)) {
                write(s, 401, "application/json; charset=utf-8", "{\"error\":\"令牌无效\"}");
                log("拒绝未授权请求 " + method + " " + path); return;
            }
            requestCount++;
            log(method + " " + path + "　来自 " + s.getInetAddress().getHostAddress());
            String p = path.split("\\?")[0];
            if ("OPTIONS".equals(method)) {
                write(s, 204, "text/plain", "");
            } else if ("POST".equals(method) && "/v1/completions".equals(p)) {
                chat(s, payload, true);
            } else if ("POST".equals(method) && "/v1/chat/completions".equals(p)) chat(s, payload, false);
            else if ("/v1/models".equals(p)) write(s, 200, "application/json; charset=utf-8", modelsJson());
            else if ("/v1/projects".equals(p)) write(s, 200, "application/json; charset=utf-8", projectsJson());
            else if ("/v1/engine/status".equals(p)) write(s, 200, "application/json; charset=utf-8", statusJson());
            else if ("/".equals(p) || "/help".equals(p)) {
                String html = "<html><head><meta charset='utf-8'><title>端侧AI中枢</title></head>"
                    + "<body style='font-family:sans-serif;padding:24px;background:#10141c;color:#e8eef7'>"
                    + "<h2>端侧AI中枢 · 本地大模型 API</h2><p>内置 llama.cpp 引擎，局域网设备可直接调用。</p>"
                    + "<pre>GET  /v1/models\nGET  /v1/projects\nGET  /v1/engine/status\n"
                    + "POST /v1/chat/completions  {\"messages\":[{\"role\":\"user\",\"content\":\"...\"}],\"stream\":false}</pre>"
                    + "<p>OpenAI 兼容，支持 stream=true 的 SSE 流式输出。</p></body></html>";
                write(s, 200, "text/html; charset=utf-8", html);
            } else write(s, 404, "application/json; charset=utf-8", "{\"error\":\"未知接口\"}");
        } catch (Exception e) { log("连接异常：" + e.getMessage()); }
        finally { try { s.close(); } catch (Exception ignored) {} }
    }

    private void chat(final Socket s, String payload, final boolean rawMode) throws IOException {
        String prompt;
        if (rawMode) {
            int pi = payload.indexOf("\"prompt\":");
            String pv = pi < 0 ? null : extractQuoted(payload, pi + 9);
            prompt = pv == null ? "" : Router.unescape(pv);
        } else {
            StringBuilder msgs = new StringBuilder();
            java.util.regex.Matcher mm = java.util.regex.Pattern
                .compile("\"role\"\\s*:\\s*\"(system|user|assistant)\"\\s*,\\s*\"content\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
                .matcher(payload);
            while (mm.find()) {
                String role = mm.group(1), txt = Router.unescape(mm.group(2));
                if ("system".equals(role)) msgs.append("系统：").append(txt).append("\n");
                else if ("user".equals(role)) msgs.append("用户：").append(txt).append("\n\n助手：");
                else msgs.append(txt).append("\n\n用户：");
            }
            if (msgs.length() == 0) {
                String pv = extractQuoted(payload, payload.lastIndexOf("\"content\":") + 10);
                prompt = pv == null ? "" : Router.unescape(pv);
            } else prompt = msgs.toString();
        }
        if (prompt.length() == 0) prompt = "介绍一下端侧大模型";
        if (!rawMode && !prompt.startsWith("系统：")) prompt = MainActivity.cfg().system + "\n\n" + prompt;
        int maxT = 128;
        int mi = payload.indexOf("\"max_tokens\":");
        if (mi > 0) {
            StringBuilder d = new StringBuilder();
            for (int i = mi + 13; i < payload.length(); i++) {
                char c = payload.charAt(i);
                if (Character.isDigit(c)) d.append(c); else break;
            }
            try { maxT = Math.min(1024, Math.max(8, Integer.parseInt(d.toString()))); } catch (Exception ignored) {}
        }
        boolean stream = payload.contains("\"stream\":true") || payload.contains("\"stream\": true");
        if (!LlamaEngine.loaded) {
            write(s, 503, "application/json; charset=utf-8",
                "{\"error\":\"尚未加载模型，请先在 App 的模型中心加载一个 GGUF 模型\"}");
            log("请求被拒：引擎未加载模型"); return;
        }
        LlamaEngine.Cfg c = MainActivity.cfg();
        c.maxTokens = maxT;
        long ts = System.currentTimeMillis() / 1000;
        String id = "chatcmpl-" + ts;
        if (stream) {
            final OutputStream os = s.getOutputStream();
            os.write(("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\n"
                + "Cache-Control: no-cache\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n")
                .getBytes("UTF-8"));
            LlamaEngine.streamCb = new LlamaEngine.Callback() {
                public void onToken(String piece) {
                    try {
                        String chunk = "{\"id\":\"" + id + "\",\"object\":\"chat.completion.chunk\""
                            + ",\"model\":\"aihub-local\",\"choices\":[{\"index\":0,\"delta\":{\"content\":"
                            + Router.json(piece) + "},\"finish_reason\":null}]}";
                        os.write(("data: " + chunk + "\n\n").getBytes("UTF-8")); os.flush();
                    } catch (Exception ignored) {}
                }
            };
            LlamaEngine.Stat st = LlamaEngine.generate(prompt, c, new LlamaEngine.Callback() {
                public void onToken(String p) {}
            });
            LlamaEngine.streamCb = null;
            os.write(("data: {\"id\":\"" + id + "\",\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n")
                .getBytes("UTF-8"));
            os.write("data: [DONE]\n\n".getBytes("UTF-8")); os.flush(); os.close();
            tokenCount += st.tokens;
            log("流式完成 " + st.tokens + " token，" + String.format(Locale.CHINA,"%.1f",st.tokPerSec) + " tok/s");
        } else {
            final StringBuilder ans = new StringBuilder();
            LlamaEngine.Stat st = LlamaEngine.generate(prompt, c, new LlamaEngine.Callback() {
                public void onToken(String p) { ans.append(p); }
            });
            String json = "{\"id\":\"" + id + "\",\"object\":\"chat.completion\",\"created\":" + ts
                + ",\"model\":\"aihub-local\",\"engine\":\"内置 llama.cpp\""
                + ",\"usage\":{\"completion_tokens\":" + st.tokens + ",\"prefill_ms\":" + st.prefillMs
                + ",\"decode_ms\":" + st.decodeMs + "}"
                + ",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":"
                + Router.json(ans.toString()) + "},\"finish_reason\":\"stop\"}]}";
            write(s, 200, "application/json; charset=utf-8", json);
            tokenCount += st.tokens;
            log("回复完成 " + st.tokens + " token，" + String.format(Locale.CHINA,"%.1f",st.tokPerSec) + " tok/s");
        }
    }

    private static String extractQuoted(String src, int from) {
        int q = src.indexOf('"', from);
        if (q < 0) return null;
        StringBuilder b = new StringBuilder();
        for (int i = q + 1; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '\\' && i + 1 < src.length()) { b.append(c).append(src.charAt(++i)); continue; }
            if (c == '"') break;
            b.append(c);
        }
        return b.toString();
    }
    private String modelsJson() {
        StringBuilder b = new StringBuilder("{\"object\":\"list\",\"data\":[");
        for (int i = 0; i < Catalog.PICK.length; i++) {
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(Router.json(Catalog.PICK[i].name))
             .append(",\"object\":\"model\",\"size\":").append(Router.json(Catalog.PICK[i].size))
             .append(",\"ram\":").append(Router.json(Catalog.PICK[i].ram)).append('}');
        }
        return b.append("]}").toString();
    }
    private String projectsJson() {
        StringBuilder b = new StringBuilder("{\"count\":").append(Projects.ALL.length).append(",\"projects\":[");
        for (int i = 0; i < Projects.ALL.length; i++) {
            if (i > 0) b.append(',');
            b.append("{\"name\":").append(Router.json(Projects.ALL[i].name))
             .append(",\"repo\":").append(Router.json(Projects.ALL[i].repo)).append('}');
        }
        return b.append("]}").toString();
    }
    private String statusJson() {
        return "{\"service\":\"端侧AI中枢\",\"running\":" + running + ",\"port\":" + port
            + ",\"model_loaded\":" + LlamaEngine.loaded
            + ",\"model\":" + Router.json(new File(LlamaEngine.loadedPath).getName())
            + ",\"engine\":\"内置 llama.cpp" + "（" + Build.SUPPORTED_ABIS[0] + "）"
            + "\",\"project_count\":" + Projects.ALL.length
            + ",\"downloadable_models\":" + Catalog.PICK.length
            + ",\"requests\":" + requestCount + ",\"generated_tokens\":" + tokenCount + "}";
    }
    private String lanHint() {
        try {
            for (Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces(); e.hasMoreElements();) {
                for (Enumeration<InetAddress> a = e.nextElement().getInetAddresses(); a.hasMoreElements();) {
                    InetAddress ip = a.nextElement();
                    if (!ip.isLoopbackAddress() && ip instanceof Inet4Address)
                        return "局域网 http://" + ip.getHostAddress() + ":" + port;
                }
            }
        } catch (Exception ignored) {}
        return "本机 http://127.0.0.1:" + port;
    }
    private void write(Socket s, int code, String type, String body) throws IOException {
        byte[] d = body.getBytes("UTF-8");
        OutputStream os = s.getOutputStream();
        os.write(("HTTP/1.1 " + code + " " + (code==200?"OK":code==204?"No Content":code==401?"Unauthorized":code==503?"Service Unavailable":"Not Found")
            + "\r\nContent-Type: " + type + "\r\nContent-Length: " + d.length
            + "\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\n"
            + "Access-Control-Allow-Methods: GET,POST,OPTIONS\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
        os.write(d); os.flush(); os.close();
    }
    @Override public void onDestroy() { stop(); log("服务已停止"); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
