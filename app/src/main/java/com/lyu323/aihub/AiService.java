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
    private PowerManager.WakeLock wake;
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
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (wake == null) wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AiHub::ApiService");
            if (!wake.isHeld()) wake.acquire();
            log("已获取 CPU 唤醒锁（息屏后服务不被冻结）");
        } catch (Exception e) { log("唤醒锁获取失败：" + e.getMessage()); }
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
            lastError = "启动失败：" + e.getMessage();
            log(lastError + "（端口可能被占用，换 1024–65535 里的其他端口）"); return;
        }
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

    public static volatile String lastError = "";
    public static volatile String lastPeer = "";
    public static volatile String lastTarget = "";

    /** 字节级 HTTP 请求解析，避免 BufferedReader 的 UTF-8 字符缓冲把 body 读错位。 */
    private static final class Req {
        String method = "GET", target = "/", path = "/", query = "", body = "", auth = "", apiKey = "", host = "", ua = "";
        int len = 0; boolean chunked = false, head = false;
        final Map<String,String> headers = new HashMap<String,String>();
    }

    /** 从原始 InputStream 读一行（支持 \r\n 与 \n），返回不含换行符的 ISO-8859-1 字符串。 */
    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c == '\r') continue;
            b.write(c);
            if (b.size() > 65536) break;
        }
        if (c < 0 && b.size() == 0) return null;
        return new String(b.toByteArray(), "ISO-8859-1");
    }
    private static byte[] readBytes(InputStream in, int n) throws IOException {
        byte[] out = new byte[n]; int got = 0;
        while (got < n) {
            int r = in.read(out, got, n - got);
            if (r < 0) break;
            got += r;
        }
        if (got < n) return Arrays.copyOf(out, got);
        return out;
    }
    /** 简易 chunked 解析（穿透代理常把 POST 改成分块传输）。 */
    private static byte[] readChunked(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            String line = readLine(in);
            if (line == null) break;
            int sz;
            try { sz = Integer.parseInt(line.split(";")[0].trim(), 16); }
            catch (Exception e) { break; }
            if (sz == 0) { readLine(in); break; }
            out.write(readBytes(in, sz));
            readLine(in);
        }
        return out.toByteArray();
    }

    private Req parse(Socket s) throws IOException {
        InputStream in = s.getInputStream();
        Req q = new Req();
        String line = readLine(in);
        if (line == null || line.length() == 0) return null;
        String[] parts = line.split(" ");
        if (parts.length >= 1) q.method = parts[0].toUpperCase(Locale.ROOT);
        if (parts.length >= 2) q.target = parts[1];
        q.head = "HEAD".equals(q.method);
        String h;
        while ((h = readLine(in)) != null && h.length() > 0) {
            int c = h.indexOf(':');
            if (c < 0) continue;
            String k = h.substring(0, c).trim().toLowerCase(Locale.ROOT);
            String v = h.substring(c + 1).trim();
            q.headers.put(k, v);
            if (k.equals("content-length")) { try { q.len = Integer.parseInt(v); } catch (Exception ignored) {} }
            if (k.equals("transfer-encoding") && v.toLowerCase(Locale.ROOT).contains("chunked")) q.chunked = true;
            if (k.equals("authorization")) q.auth = v;
            if (k.equals("x-api-key")) q.apiKey = v;
            if (k.equals("host")) q.host = v;
            if (k.equals("user-agent")) q.ua = v;
        }
        if (q.len > 50 * 1024 * 1024) q.len = 50 * 1024 * 1024;
        byte[] raw;
        if (q.chunked) raw = readChunked(in);
        else if (q.len > 0) raw = readBytes(in, q.len);
        else raw = new byte[0];
        q.body = new String(raw, "UTF-8");

        // 穿透代理常把请求行保留为绝对 URI：POST http://xxx.vip/v1/chat/completions HTTP/1.1
        String t = q.target;
        if (t.startsWith("http://") || t.startsWith("https://")) {
            int i = t.indexOf('/', t.indexOf("://") + 3);
            t = i < 0 ? "/" : t.substring(i);
        }
        if (!t.startsWith("/")) t = "/" + t;
        int qm = t.indexOf('?');
        q.path = qm < 0 ? t : t.substring(0, qm);
        q.query = qm < 0 ? "" : t.substring(qm + 1);
        // 去掉路径尾部斜杠，避免 /health/ 404
        if (q.path.length() > 1 && q.path.endsWith("/")) q.path = q.path.substring(0, q.path.length() - 1);
        return q;
    }

    private void handle(Socket s) {
        Req q = null;
        try {
            s.setSoTimeout(60000);
            q = parse(s);
            if (q == null) { s.close(); return; }
            lastPeer = s.getInetAddress().getHostAddress();
            lastTarget = q.method + " " + q.target;

            // 穿透平台的健康检查 / CORS 预检一律放行，不带令牌也能探活
            final boolean probe = "OPTIONS".equals(q.method) || "/health".equals(q.path)
                || "/ping".equals(q.path) || "/".equals(q.path) || "/help".equals(q.path)
                || "/api/version".equals(q.path);
            if (!probe && serviceKey.length() > 0) {
                String key = null;
                if (q.auth.startsWith("Bearer ")) key = q.auth.substring(7).trim();
                else if (q.apiKey.length() > 0) key = q.apiKey;
                else {
                    java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("(?:^|&)key=([^&]*)").matcher(q.query);
                    if (m.find()) key = URLDecoder.decode(m.group(1), "UTF-8");
                }
                if (!serviceKey.equals(key)) {
                    write(s, 401, "application/json; charset=utf-8",
                        "{\"error\":{\"message\":\"令牌无效\",\"type\":\"invalid_request_error\",\"param\":null}}");
                    log("拒绝未授权 " + q.method + " " + q.path + "　Host=" + q.host); return;
                }
            }
            requestCount++;
            log(q.method + " " + q.path + (q.query.length()>0 ? "?"+q.query : "")
                + "　来自 " + lastPeer + "　Host=" + q.host + "　UA=" + q.ua);

            final String p = q.path;
            final String payload = q.body;
            if (q.head) { write(s, 200, "application/json; charset=utf-8", ""); return; }
            if ("OPTIONS".equals(q.method)) write(s, 204, "text/plain", "");
            else if ("POST".equals(q.method) && "/v1/chat/completions".equals(p)) chat(s, payload, false, false);
            else if ("POST".equals(q.method) && "/v1/completions".equals(p)) chat(s, payload, true, false);
            else if ("POST".equals(q.method) && "/api/chat".equals(p)) chat(s, payload, false, true);
            else if ("POST".equals(q.method) && "/api/generate".equals(p)) chat(s, payload, true, true);
            else if ("POST".equals(q.method) && "/v1/tools/execute".equals(p)) {
                String n = Tools.field(payload, "name"), a = Tools.field(payload, "args");
                write(s, 200, "application/json; charset=utf-8",
                    "{\"tool\":" + Router.json(n) + ",\"result\":" + Router.json(Tools.execute(this, n, a)) + "}");
            }
            else if ("/v1/models".equals(p)) write(s, 200, "application/json; charset=utf-8", modelsJson());
            else if ("/v1/tools".equals(p)) write(s, 200, "application/json; charset=utf-8", Tools.schemaJson());
            else if ("/v1/projects".equals(p)) write(s, 200, "application/json; charset=utf-8", projectsJson());
            else if ("/v1/sources".equals(p)) write(s, 200, "application/json; charset=utf-8", sourcesJson());
            else if ("/v1/engine/status".equals(p)) write(s, 200, "application/json; charset=utf-8", statusJson());
            else if ("/v1/diag".equals(p)) write(s, 200, "application/json; charset=utf-8", diagJson());
            else if ("/api/tags".equals(p)) write(s, 200, "application/json; charset=utf-8", tagsJson());
            else if ("/api/version".equals(p)) write(s, 200, "application/json; charset=utf-8", "{\"version\":\"aihub-4.1\"}");
            else if ("/health".equals(p)) write(s, 200, "application/json; charset=utf-8", healthJson());
            else if ("/ping".equals(p)) write(s, 200, "text/plain; charset=utf-8", "pong");
            else if ("/metrics".equals(p)) write(s, 200, "text/plain; version=0.0.4; charset=utf-8", metricsText());
            else if ("/v1/knowledge".equals(p)) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:^|&)q=([^&]*)").matcher(q.query);
                String kw = m.find() ? URLDecoder.decode(m.group(1), "UTF-8") : "";
                StringBuilder b = new StringBuilder("{\"fragments\":[");
                List<String> r = Knowledge.search(this, kw, 3);
                for (int i=0;i<r.size();i++) { if (i>0) b.append(','); b.append(Router.json(r.get(i))); }
                b.append("],\"count\":").append(r.size()).append('}');
                write(s, 200, "application/json; charset=utf-8", b.toString());
            }
            else if ("/".equals(p) || "/help".equals(p)) write(s, 200, "text/html; charset=utf-8", helpHtml());
            else {
                lastError = "未知接口 " + q.method + " " + p + "（原始 " + q.target + "）";
                log(lastError);
                write(s, 404, "application/json; charset=utf-8",
                    "{\"error\":{\"message\":\"未知接口 " + Router.json(p) + "\",\"type\":\"invalid_request_error\"}}");
            }
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            log("连接异常：" + lastError + (q == null ? "" : "　目标 " + q.target));
            try {
                write(s, 500, "application/json; charset=utf-8",
                    "{\"error\":{\"message\":" + Router.json(lastError) + "}}");
            } catch (Exception ignored) {}
        } finally { try { s.close(); } catch (Exception ignored) {} }
    }

    private String diagJson() {
        return "{\"bind\":\"0.0.0.0:" + port + "\",\"lan\":\"" + lanHint() + "\""
            + ",\"running\":" + running + ",\"model_loaded\":" + LlamaEngine.loaded
            + ",\"model\":" + Router.json(new File(LlamaEngine.loadedPath).getName())
            + ",\"last_peer\":" + Router.json(lastPeer)
            + ",\"last_target\":" + Router.json(lastTarget)
            + ",\"last_error\":" + Router.json(lastError)
            + ",\"last_log\":" + Router.json(lastLog)
            + ",\"key_required\":" + (serviceKey.length() > 0)
            + ",\"requests\":" + requestCount + "}";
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
                int ci = payload.lastIndexOf("\"content\":");
                String pv = ci < 0 ? null : extractQuoted(payload, ci + 10);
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
                "{\"error\":{\"message\":\"引擎未加载模型：请在 App 的模型中心下载并加载一个 GGUF\",\"type\":\"engine_not_ready\"}}");
            log("请求被拒：引擎未加载模型"); return;
        }
        if (LlamaEngine.isBusy()) {
            write(s, 429, "application/json; charset=utf-8",
                "{\"error\":{\"message\":\"引擎正在生成，请稍后重试\",\"type\":\"engine_busy\"}}");
            log("请求被拒：引擎正忙"); return;
        }
        LlamaEngine.Cfg c = new LlamaEngine.Cfg();
        LlamaEngine.Cfg g = MainActivity.cfg();
        c.ctx=g.ctx; c.threads=g.threads; c.batch=g.batch; c.gpuLayers=g.gpuLayers;
        c.temp=g.temp; c.topP=g.topP; c.topK=g.topK; c.minP=g.minP; c.seed=g.seed;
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
            + "<h2>端侧 AI 中枢 v4.1 · 九项目整合版</h2>"
            + "<p>内置 llama.cpp 引擎，OpenAI / Ollama 双兼容，局域网内任意设备可直接调用。</p>"
            + "<pre>POST /v1/chat/completions   OpenAI 对话（stream / tools）\n"
            + "POST /v1/completions        原始补全\n"
            + "POST /api/chat              Ollama 对话（stream 为 NDJSON）\n"
            + "POST /api/generate          Ollama 生成\n"
            + "POST /v1/tools/execute      执行本地工具 {\"name\",\"args\"}\n"
            + "GET  /v1/models  /v1/tools  /v1/sources  /v1/projects\n"
            + "GET  /v1/engine/status  /api/tags  /api/version\n"
            + "GET  /health  /ping  /v1/diag  /metrics  /v1/knowledge?q=关键词</pre>"
            + "<p>支持 CORS 预检、Bearer/X-Api-Key/?key= 令牌、SSE 流式、usage 统计、Prometheus 指标、"
            + "绝对 URI 请求行、chunked 传输、中文 UTF-8 请求体。</p></body></html>";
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
    @Override public void onDestroy() {
        stop();
        if (wake != null && wake.isHeld()) { try { wake.release(); } catch (Exception ignored) {} }
        log("服务已停止"); super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
