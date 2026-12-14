package com.lyu323.aihub;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.util.*;

/** 把手机变成「运行端」：前台服务常驻 + OpenAI 兼容本地 API。 */
public class AiService extends Service {
    public static volatile boolean running = false;
    public static volatile int port = 8080;
    public static volatile String serviceKey = "";
    public static volatile String lastLog = "";
    public static volatile Listener listener;
    public interface Listener { void onLog(String s); }

    private ServerSocket server;
    private Thread acceptThread;
    private final MiniLM mini = new MiniLM();
    private static final String CH = "aihub_service";

    public static void log(String s) {
        lastLog = s;
        if (listener != null) listener.onLog(s);
        Log.i("AiHub", s);
    }

    @Override public void onCreate() {
        super.onCreate();
        mini.init();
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
            ? new Notification.Builder(this, CH)
            : new Notification.Builder(this);
        Notification n = b.setContentTitle("端侧AI中枢 · 本地服务运行中")
            .setContentText("端口 " + port + "　" + lanHint())
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true).build();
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
        } catch (Exception e) {
            log("启动失败：" + e.getMessage());
            return;
        }
        acceptThread = new Thread(new Runnable() {
            public void run() {
                while (running && server != null && !server.isClosed()) {
                    try {
                        final Socket s = server.accept();
                        new Thread(new Runnable() { public void run() { handle(s); } }).start();
                    } catch (Exception e) {
                        if (running) log("accept：" + e.getMessage());
                    }
                }
            }
        }, "aihub-accept");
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
            int len = 0; String auth = "";
            String h;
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
                write(s, 401, "application/json; charset=utf-8",
                    "{\"error\":\"令牌无效，请在请求头带 Authorization: Bearer <令牌>\"}");
                log("拒绝未授权请求 " + method + " " + path);
                return;
            }
            log(method + " " + path + "　来自 " + s.getInetAddress().getHostAddress());
            String p = path.split("\\?")[0];
            if ("POST".equals(method) && "/v1/chat/completions".equals(p)) {
                chat(s, payload);
            } else if ("/v1/models".equals(p)) {
                write(s, 200, "application/json; charset=utf-8", modelsJson());
            } else if ("/v1/projects".equals(p)) {
                write(s, 200, "application/json; charset=utf-8", projectsJson());
            } else if ("/v1/engine/status".equals(p)) {
                write(s, 200, "application/json; charset=utf-8", statusJson());
            } else if ("/".equals(p) || "/help".equals(p)) {
                String html = "<html><head><meta charset='utf-8'><title>端侧AI中枢</title></head>"
                    + "<body style='font-family:sans-serif;padding:24px;background:#10141c;color:#e8eef7'>"
                    + "<h2>端侧AI中枢 · 本地 API</h2><p>把手机当运行端，局域网内其他设备可直接调用。</p>"
                    + "<pre>GET  /v1/models\nGET  /v1/projects\nGET  /v1/engine/status\n"
                    + "POST /v1/chat/completions   {\"messages\":[{\"role\":\"user\",\"content\":\"...\"}],\"stream\":false}\n"
                    + "GET  /   本说明页</pre><p>OpenAI 兼容，支持 stream=true 的 SSE 流式输出。</p></body></html>";
                write(s, 200, "text/html; charset=utf-8", html);
            } else {
                write(s, 404, "application/json; charset=utf-8", "{\"error\":\"未知接口\"}");
            }
        } catch (Exception e) {
            log("连接异常：" + e.getMessage());
        } finally { try { s.close(); } catch (Exception ignored) {} }
    }

    private void chat(Socket s, String payload) throws IOException {
        String prompt = "";
        int idx = payload.lastIndexOf("\"content\":");
        if (idx >= 0) {
            String raw = Router.unescape(extractQuoted(payload, idx + 10));
            prompt = raw == null ? "" : raw;
        }
        if (prompt.length() == 0) prompt = "介绍一下端侧大模型";
        int maxT = 96;
        int mi = payload.indexOf("\"max_tokens\":");
        if (mi > 0) {
            StringBuilder d = new StringBuilder();
            for (int i = mi + 13; i < payload.length(); i++) {
                char c = payload.charAt(i);
                if (Character.isDigit(c)) d.append(c); else break;
            }
            try { maxT = Math.min(512, Math.max(8, Integer.parseInt(d.toString()))); } catch (Exception ignored) {}
        }
        boolean stream = payload.contains("\"stream\":true") || payload.contains("\"stream\": true");
        String engine = "内置微型内核";
        String answer;
        Router.Resp up = Router.chat(prompt, maxT);
        if (up.ok) { answer = up.text; engine = "上游引擎 " + Router.upstream; }
        else { answer = mini.generate(prompt, maxT).text; engine = "内置微型内核（" + up.err + "）"; }
        long ts = System.currentTimeMillis() / 1000;
        String id = "chatcmpl-" + ts;
        if (stream) {
            OutputStream os = s.getOutputStream();
            StringBuilder head = new StringBuilder("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\n")
                .append("Cache-Control: no-cache\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n");
            os.write(head.toString().getBytes("UTF-8"));
            int step = 4;
            for (int i = 0; i < answer.length(); i += step) {
                String piece = answer.substring(i, Math.min(answer.length(), i + step));
                String chunk = "{\"id\":\"" + id + "\",\"object\":\"chat.completion.chunk\",\"created\":" + ts
                    + ",\"model\":\"aihub-local\",\"choices\":[{\"index\":0,\"delta\":{\"content\":"
                    + Router.json(piece) + "},\"finish_reason\":null}]}";
                os.write(("data: " + chunk + "\n\n").getBytes("UTF-8")); os.flush();
                try { Thread.sleep(12); } catch (Exception ignored) {}
            }
            os.write(("data: {\"id\":\"" + id + "\",\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n")
                .getBytes("UTF-8"));
            os.write("data: [DONE]\n\n".getBytes("UTF-8"));
            os.flush(); os.close();
            log("流式回复完成，引擎=" + engine + "，字数=" + answer.length());
        } else {
            String json = "{\"id\":\"" + id + "\",\"object\":\"chat.completion\",\"created\":" + ts
                + ",\"model\":\"aihub-local\",\"engine\":" + Router.json(engine)
                + ",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":"
                + Router.json(answer) + "},\"finish_reason\":\"stop\"}]}";
            write(s, 200, "application/json; charset=utf-8", json);
            log("回复完成，引擎=" + engine + "，字数=" + answer.length());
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
        for (int i = 0; i < Models.RECOMMEND.length; i++) {
            Models.M m = Models.RECOMMEND[i];
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(Router.json(m.name)).append(",\"object\":\"model\"")
             .append(",\"format\":").append(Router.json(m.format))
             .append(",\"engine\":").append(Router.json(m.engine))
             .append(",\"size\":").append(Router.json(m.size)).append('}');
        }
        return b.append("]}").toString();
    }
    private String projectsJson() {
        StringBuilder b = new StringBuilder("{\"count\":").append(Projects.ALL.length).append(",\"projects\":[");
        for (int i = 0; i < Projects.ALL.length; i++) {
            Projects.Item it = Projects.ALL[i];
            if (i > 0) b.append(',');
            b.append("{\"name\":").append(Router.json(it.name))
             .append(",\"repo\":").append(Router.json(it.repo))
             .append(",\"engine\":").append(Router.json(it.engine))
             .append(",\"format\":").append(Router.json(it.format))
             .append(",\"license\":").append(Router.json(it.license)).append('}');
        }
        return b.append("]}").toString();
    }
    private String statusJson() {
        return "{\"service\":\"端侧AI中枢\",\"running\":" + running + ",\"port\":" + port
            + ",\"upstream\":" + Router.json(Router.upstream)
            + ",\"discovered\":" + Router.json(Router.discovered)
            + ",\"engine_count\":14,\"model_count\":" + Models.RECOMMEND.length
            + ",\"mini_corpus_chars\":" + mini.corpusChars()
            + ",\"mini_grams\":" + mini.gramCount() + "}";
    }
    private String lanHint() {
        try {
            for (Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces(); e.hasMoreElements();) {
                NetworkInterface ni = e.nextElement();
                for (Enumeration<InetAddress> a = ni.getInetAddresses(); a.hasMoreElements();) {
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
        os.write(("HTTP/1.1 " + code + " " + (code == 200 ? "OK" : code == 401 ? "Unauthorized" : "Not Found")
            + "\r\nContent-Type: " + type + "\r\nContent-Length: " + d.length
            + "\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
        os.write(d); os.flush(); os.close();
    }

    @Override public void onDestroy() { stop(); log("服务已停止"); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
