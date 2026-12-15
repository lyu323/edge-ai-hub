package com.lyu323.aihub;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.util.*;

/** 运行端：前台常驻 + OpenAI / Ollama 双兼容 API，由内置 llama.cpp 引擎回答。 */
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
        startForeground(1, b.setContentTitle("端侧AI中枢 · 本地模型服务")
            .setContentText("端口 " + port + "　" + lanHint())
            .setSmallIcon(android.R.drawable.ic_dialog_info).setOngoing(true).build());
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
            if ("OPTIONS".equals(method)) write(s, 204, "text/plain", "");
            else if ("POST".equals(method) && "/v1/chat/completions".equals(p)) chat(s, payload, false, false);
            else if ("POST".equals(method) && "/v1/completions".equals(p)) chat(s, payload, true, false);
            else if ("POST".equals(method) && "/api/chat".equals(p)) chat(s, payload, false, true);
            else if ("POST".equals(method) && "/api/generate".equals(p)) chat(s, payload, true, true);
            else if ("POST".equals(method) && "/v1/tools/execute".equals(p)) {
                String n = Tools.field(payload, "name"), a = Tools.field(payload, "args");
                write(s, 200, "application/json; charset=utf-8",
                    "{\"tool\":" + Router.json(n) + ",\"result\":" + Router.json(Tools.execute(this, n, a)) + "}");
            }
            else if ("/v1/models".equals(p)) write(s, 200, "application/json; charset=utf-8", modelsJson());
            else if ("/v1/tools".equals(p)) write(s, 200, "application/json; charset=utf-8", Tools.schemaJson());
            else if ("/v1/projects".equals(p)) write(s, 200, "application/json; charset=utf-8", projectsJson());
            else if ("/v1/sources".equals(p)) write(s, 200, "application/json; charset=utf-8", sourcesJson());
            else if ("/v1/engine/status".equals(p)) write(s, 200, "application/json; charset=utf-8", statusJson());
            else if ("/api/tags".equals(p)) write(s, 200, "application/json; charset=utf-8", tagsJson());
            else if ("/api/version".equals(p)) write(s, 200, "application/json; charset=utf-8", "{\"version\":\"aihub-4.0\"}");
            else if ("/health".equals(p)) write(s, 200, "application/json; charset=utf-8", healthJson());
            else if ("/metrics".equals(p)) write(s, 200, "text/plain; version=0.0.4; charset=utf-8", metricsText());
            else if ("/v1/knowledge".equals(p)) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&]q=([^&]*)").matcher(path);
                String q = m.find() ? URLDecoder.decode(m.group(1), "UTF-8") : "";
                StringBuilder b = new StringBuilder("{\"count\":0,\"fragments\":[");
                List<String> r = Knowledge.search(this, q, 3);
                for (int i=0;i<r.size();i++) { if (i>0) b.append(','); b.append(Router.json(r.get(i))); }
                b.append("],\"count\":").append(r.size()).append('}');
                write(s, 200, "application/json; charset=utf-8", b.toString());
            }
            else if ("/".equals(p) || "/help".equals(p)) write(s, 200, "text/html; charset=utf-8", helpHtml());
            else write(s, 404, "application/json; charset=utf-8", "{\"error\":\"未知接口\"}");
        } catch (Exception e) { log("连接异常：" + e.getMessage()); }
        finally { try { s.close(); } catch (Exception ignored) {} }
    }

    private void chat(final Socket s, String payload, final boolean rawMode, final boolean ollama) throws IOException {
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
        if (payload.contains("\"tools\"") || payload.contains("\"tool_choice\""))
            prompt += Tools.toolInstruction();
        prompt = Security.sanitize(prompt);

        int maxT = 128;
        int mi = payload.indexOf(ollama ? "\"num_predict\":" : "\"max_tokens\":");
        if (mi > 0) {
            StringBuilder d = new StringBuilder();
            int st = mi + (ollama ? 14 : 13);
            for (int i = st; i < payload.length(); i++) {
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
        if (stream && !ollama) {
            final OutputStream os = s.getOutputStream();
            os.write(("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\n"
                + "Cache-Control: no-cache\r\nConnection: close\r\n"
                + "Access-Control-Allow-Origin: *\r\n\r\n").getBytes("UTF-8"));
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
            os.write(("data: {\"id\":\"" + id + "\",\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}],"
                + "\"usage\":{\"completion_tokens\":" + st.tokens + "}}\n\n").getBytes("UTF-8"));
            os.write("data: [DONE]\n\n".getBytes("UTF-8")); os.flush(); os.close();
            tokenCount += st.tokens;
            log("流式完成 " + st.tokens + " token，" + String.format(Locale.CHINA,"%.1f",st.tokPerSec) + " tok/s");
        } else if (stream && ollama) {
            final OutputStream os = s.getOutputStream();
            os.write(("HTTP/1.1 200 OK\r\nContent-Type: application/x-ndjson; charset=utf-8\r\n"
                + "Connection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n").getBytes("UTF-8"));
            final String[] acc = { "" };
            LlamaEngine.Stat st = LlamaEngine.generate(prompt, c, new LlamaEngine.Callback() {
                public void onToken(String p) {
                    try {
                        acc[0] += p;
                        String line = "{\"model\":\"aihub-local\",\"created_at\":\"" + iso() + "\",\"message\":"
                            + "{\"role\":\"assistant\",\"content\":" + Router.json(p) + "},\"done\":false}\n";
                        os.write(line.getBytes("UTF-8")); os.flush();
                    } catch (Exception ignored) {}
                }
            });
            os.write(("{\"model\":\"aihub-local\",\"created_at\":\"" + iso() + "\",\"done\":true,"
                + "\"eval_count\":" + st.tokens + ",\"total_duration\":" + (st.prefillMs+st.decodeMs)*1000000L
                + "}\n").getBytes("UTF-8"));
            os.flush(); os.close();
            tokenCount += st.tokens;
            log("Ollama 流式完成 " + st.tokens + " token");
        } else {
            final StringBuilder ans = new StringBuilder();
            LlamaEngine.Stat st = LlamaEngine.generate(prompt, c, new LlamaEngine.Callback() {
                public void onToken(String p) { ans.append(p); }
            });
            String extra = Tools.resolve(this, ans.toString());
            String content = ans.toString() + extra;
            String json;
            if (ollama) {
                json = "{\"model\":\"aihub-local\",\"created_at\":\"" + iso() + "\",\"message\":{\"role\":\"assistant\","
                    + "\"content\":" + Router.json(content) + "},\"done\":true,\"eval_count\":" + st.tokens
                    + ",\"prompt_eval_count\":0,\"total_duration\":" + (st.prefillMs+st.decodeMs)*1000000L + "}";
            } else {
                json = "{\"id\":\"" + id + "\",\"object\":\"chat.completion\",\"created\":" + ts
                    + ",\"model\":\"aihub-local\",\"engine\":\"内置 llama.cpp\""
                    + ",\"usage\":{\"completion_tokens\":" + st.tokens + ",\"prefill_ms\":" + st.prefillMs
                    + ",\"decode_ms\":" + st.decodeMs + "}"
                    + ",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":"
                    + Router.json(content) + "},\"finish_reason\":\"stop\"}]}";
            }
            write(s, 200, "application/json; charset=utf-8", json);
            tokenCount += st.tokens;
            log("回复完成 " + st.tokens + " token，" + String.format(Locale.CHINA,"%.1f",st.tokPerSec) + " tok/s");
        }
    }

    private static String iso() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(new Date());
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
    private String tagsJson() {
        StringBuilder b = new StringBuilder("{\"models\":[");
        List<java.io.File> fs = Downloader.local(this);
        for (int i=0;i<fs.size();i++) {
            if (i>0) b.append(',');
            b.append("{\"name\":").append(Router.json(fs.get(i).getName()))
             .append(",\"model\":").append(Router.json(fs.get(i).getName()))
             .append(",\"size\":").append(fs.get(i).length())
             .append(",\"details\":{\"family\":\"gguf\",\"format\":\"gguf\"}}");
        }
        return b.append("]}").toString();
    }
    private String sourcesJson() {
        StringBuilder b = new StringBuilder("{\"count\":").append(Sources.ALL.length).append(",\"sources\":[");
        for (int i=0;i<Sources.ALL.length;i++) {
            if (i>0) b.append(',');
            Sources.S x = Sources.ALL[i];
            b.append("{\"name\":").append(Router.json(x.name))
             .append(",\"repo\":").append(Router.json(x.repo))
             .append(",\"license\":").append(Router.json(x.license))
             .append(",\"format\":").append(Router.json(x.format)).append('}');
        }
        return b.append("]}").toString();
    }
    private String projectsJson() {
        StringBuilder b = new StringBuilder("{\"count\":").append(Projects.ALL.length).append(",\"projects\":[");
        for (int i=0;i<Projects.ALL.length;i++) {
            if (i>0) b.append(',');
            b.append("{\"name\":").append(Router.json(Projects.ALL[i].name))
             .append(",\"repo\":").append(Router.json(Projects.ALL[i].repo)).append('}');
        }
        return b.append("]}").toString();
    }
    private String statusJson() {
        return "{\"service\":\"端侧AI中枢\",\"version\":\"4.0\",\"running\":" + running + ",\"port\":" + port
            + ",\"model_loaded\":" + LlamaEngine.loaded
            + ",\"model\":" + Router.json(new File(LlamaEngine.loadedPath).getName())
            + ",\"engine\":\"内置 llama.cpp（" + Build.SUPPORTED_ABIS[0] + "）"
            + "\",\"integrated_sources\":" + Sources.ALL.length
            + ",\"tools\":" + Tools.ALL.size()
            + ",\"downloadable_models\":" + Catalog.PICK.length
            + ",\"requests\":" + requestCount + ",\"generated_tokens\":" + tokenCount + "}";
    }
    private String healthJson() {
        return "{\"status\":\"" + (LlamaEngine.loaded ? "ok" : "no_model") + "\",\"service\":\"aihub\""
            + ",\"port\":" + port + ",\"uptime_requests\":" + requestCount + "}";
    }
    private String metricsText() {
        return "# HELP aihub_requests_total 处理的 API 请求数\n"
            + "# TYPE aihub_requests_total counter\naihub_requests_total " + requestCount + "\n"
            + "# HELP aihub_tokens_generated_total 生成的 token 数\n"
            + "# TYPE aihub_tokens_generated_total counter\naihub_tokens_generated_total " + tokenCount + "\n"
            + "# HELP aihub_model_loaded 模型是否加载\n"
            + "# TYPE aihub_model_loaded gauge\naihub_model_loaded " + (LlamaEngine.loaded ? 1 : 0) + "\n"
            + "# HELP aihub_up 服务是否运行\n"
            + "# TYPE aihub_up gauge\naihub_up " + (running ? 1 : 0) + "\n";
    }
    private String helpHtml() {
        return "<html><head><meta charset='utf-8'><title>端侧AI中枢</title></head>"
            + "<body style='font-family:sans-serif;padding:24px;background:#10141c;color:#e8eef7;line-height:1.7'>"
            + "<h2>端侧 AI 中枢 v4.0 · 九项目整合版</h2>"
            + "<p>内置 llama.cpp 引擎，OpenAI / Ollama 双兼容，局域网内任意设备可直接调用。</p>"
            + "<pre>POST /v1/chat/completions   OpenAI 对话（stream / tools）\n"
            + "POST /v1/completions        原始补全\n"
            + "POST /api/chat              Ollama 对话（stream 为 NDJSON）\n"
            + "POST /api/generate          Ollama 生成\n"
            + "POST /v1/tools/execute      执行本地工具 {\"name\",\"args\"}\n"
            + "GET  /v1/models  /v1/tools  /v1/sources  /v1/projects\n"
            + "GET  /v1/engine/status  /api/tags  /api/version\n"
            + "GET  /health  /metrics  /v1/knowledge?q=关键词</pre>"
            + "<p>支持 CORS 预检、Bearer 令牌、SSE 流式、usage 统计、Prometheus 指标。</p></body></html>";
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
