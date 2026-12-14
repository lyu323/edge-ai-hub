package com.lyu323.aihub;

import android.app.*;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import java.io.*;
import java.net.*;
import java.util.*;

/** 真实大模型下载器：多源测速、断点续传、进度/速度、暂停取消、文件校验。 */
public final class Downloader {
    public interface Listener {
        void onProgress(String status, long done, long total, double kbps);
        void onDone(String path);
        void onError(String msg);
    }
    public static volatile boolean cancelled = false;
    private static volatile boolean busy = false;
    private static Listener listener;
    public static volatile String state = "空闲";
    public static volatile boolean wifiOnly = false;
    public static volatile boolean verify = true;
    private static final List<Object[]> QUEUE = new ArrayList<Object[]>();
    private static Context appCtx;

    public static boolean isBusy() { return busy; }
    public static int queueSize() { return QUEUE.size(); }
    public static void cancel() { cancelled = true; state = "已暂停（可续传）"; }

    public static boolean isWifi(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo n = cm.getActiveNetworkInfo();
            return n != null && n.isConnected() && n.getType() == ConnectivityManager.TYPE_WIFI;
        } catch (Exception e) { return false; }
    }

    public static File dir(Context c) {
        File d = new File(c.getExternalFilesDir(null), "models");
        if (!d.exists()) d.mkdirs();
        return d;
    }
    public static List<File> local(Context c) {
        List<File> out = new ArrayList<File>();
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs)
            if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".gguf")) out.add(f);
        Collections.sort(out, new Comparator<File>() {
            public int compare(File a, File b) { return b.getName().compareTo(a.getName()); }
        });
        return out;
    }

    public static void start(final Context c, final String name, final String[] urls, final Listener l) {
        appCtx = c.getApplicationContext();
        if (wifiOnly && !isWifi(c)) { l.onError("已开启「仅 WiFi 下载」，请先连接 WiFi"); return; }
        if (busy) {
            synchronized (QUEUE) { QUEUE.add(new Object[]{ name, urls, l }); }
            state = "排队中（" + QUEUE.size() + " 个）";
            l.onProgress("已加入下载队列，前面还有 " + QUEUE.size() + " 个任务", 0, 0, 0);
            return;
        }
        listener = l; cancelled = false; busy = true;
        new Thread(new Runnable() { public void run() { runTask(appCtx, name, urls); pump(); } }, "aihub-download").start();
    }
    private static void pump() {
        Object[] next;
        synchronized (QUEUE) { next = QUEUE.isEmpty() ? null : QUEUE.remove(0); }
        if (next == null) return;
        final String n = (String) next[0];
        final String[] u = (String[]) next[1];
        listener = (Listener) next[2];
        cancelled = false; busy = true;
        new Thread(new Runnable() { public void run() { runTask(appCtx, n, u); pump(); } }, "aihub-download").start();
    }

    private static void runTask(Context c, String name, String[] urls) {
        final File out = new File(dir(c), name);
        try {
            state = "测速选源中…";
            prog("正在选择最快的下载源…", 0, 0, 0);
            String best = null; long bestLat = Long.MAX_VALUE; long total = 0; boolean supportRange = false;
            for (String u : urls) {
                if (cancelled) break;
                try {
                    long t0 = System.currentTimeMillis();
                    HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
                    h.setConnectTimeout(6000); h.setReadTimeout(6000);
                    h.setRequestMethod("GET"); h.setRequestProperty("Range", "bytes=0-0");
                    h.setRequestProperty("User-Agent", "AiHub/2.0 (Android)");
                    int code = h.getResponseCode();
                    String cr = h.getHeaderField("Content-Range");
                    long len = parseLen(cr, h.getHeaderField("Content-Length"), code);
                    long lat = System.currentTimeMillis() - t0;
                    boolean range = (code == 206 || cr != null);
                    h.disconnect();
                    if (code >= 200 && code < 400) {
                        prog("可用源 " + host(u) + "　" + lat + "ms" + (range ? "　支持续传" : ""), 0, len, 0);
                        if (lat < bestLat) { bestLat = lat; best = u; total = len; supportRange = range; }
                    }
                } catch (Exception e) { prog("源不可用 " + host(u) + "：" + e.getClass().getSimpleName(), 0, 0, 0); }
            }
            if (best == null) { fail("所有源都不可达。检查网络，或用「自定义直链」粘贴可下载地址。"); return; }
            if (total <= 0) total = out.exists() ? out.length() : 0;

            for (String u : urls) {
                if (cancelled) break;
                if (u != best && bestLat < 3000) continue;   // 首选源够快就跳过回退；慢则全试
                long done = out.exists() ? out.length() : 0;
                if (total > 0 && done >= total && out.length() >= 16) { ok(out); return; }
                state = "下载中";
                if (fetch(u, out, done, total, supportRange)) {
                    if (verify && !validGguf(out)) {
                        prog("文件头不是 GGUF（可能是 404 页面），已删除，请改用仓库浏览选文件", 0, 0, 0);
                        out.delete(); fail("下载内容不是 GGUF 模型文件，建议用「浏览仓库」挑选真实文件名"); return;
                    }
                    ok(out); return;
                }
            }
            if (cancelled) { state = "已暂停"; prog("已暂停，进度 " + fmt(out.length()) + "，再点一次继续", out.length(), total, 0); }
            else fail("下载未完成，已保留部分文件，可重试自动续传");
        } catch (Exception e) { fail("下载异常：" + e.getMessage()); }
        finally { busy = false; }
    }

    /** 返回 true 表示完整下载完成 */
    private static boolean fetch(String url, File out, long done, long total, boolean range) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "AiHub/2.0 (Android)");
            c.setRequestProperty("Accept-Encoding", "identity");
            if (range && done > 0) c.setRequestProperty("Range", "bytes=" + done + "-");
            int code = c.getResponseCode();
            if (code != 200 && code != 206) {
                prog("源返回 HTTP " + code + "，尝试下一个源", done, total, 0);
                return false;
            }
            if (code == 200) done = 0;                    // 服务端不支持续传，从头写
            long clen = c.getHeaderFieldLong("Content-Length", -1);
            long t = (code == 206 && total > 0) ? total : (clen > 0 ? done + clen : total);
            InputStream in = c.getInputStream();
            RandomAccessFile raf = new RandomAccessFile(out, "rw");
            raf.seek(done);
            byte[] buf = new byte[64 * 1024];
            long t0 = System.currentTimeMillis(), last = done, lastT = t0;
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancelled) break;
                raf.write(buf, 0, n); done += n;
                long now = System.currentTimeMillis();
                double kbps = now > lastT ? (done - last) * 1000.0 / (now - lastT) / 1024 : 0;
                if (now - lastT > 400) { last = done; lastT = now; }
                prog(host(url) + "　" + fmt(done) + (t > 0 ? " / " + fmt(t) : ""), done, t, kbps);
            }
            raf.close(); in.close(); c.disconnect();
            if (t > 0 && done >= t) return true;
            if (done > 0 && t <= 0) return true;          // 分块传输，无法预知长度
            prog("源文件中断于 " + fmt(done) + "，尝试下一个源续传", done, t, 0);
            return false;
        } catch (Exception e) {
            if (c != null) c.disconnect();
            prog("源出错 " + e.getClass().getSimpleName() + "，可续传重试", done, total, 0);
            return false;
        }
    }

    /** 列出 HF 仓库里的 .gguf 文件（API 返回 JSON，简易解析，不引入第三方库）。 */
    public static List<String> listRepo(String repo, boolean mirror) {
        List<String> out = new ArrayList<String>();
        String[] apis = mirror
            ? new String[]{ "https://hf-mirror.com/api/models/" + repo + "/tree/main" }
            : new String[]{ "https://huggingface.co/api/models/" + repo + "/tree/main",
                            "https://hf-mirror.com/api/models/" + repo + "/tree/main" };
        for (String api : apis) {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(api).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "AiHub/2.0 (Android)");
                if (c.getResponseCode() != 200) { c.disconnect(); continue; }
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n; InputStream in = c.getInputStream();
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                in.close(); c.disconnect();
                String s = new String(b.toByteArray(), "UTF-8");
                java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\\{[^}]*\"path\"\\s*:\\s*\"([^\"]+\\.gguf)\"[^}]*\\}").matcher(s);
                while (m.find()) {
                    String p = m.group(1);
                    String sz = "";
                    java.util.regex.Matcher sm = java.util.regex.Pattern
                        .compile("\"size\"\\s*:\\s*(\\d+)").matcher(m.group(0));
                    if (sm.find()) sz = "　" + fmt(Long.parseLong(sm.group(1)));
                    out.add(p + sz);
                }
                if (!out.isEmpty()) break;
            } catch (Exception ignored) {}
        }
        return out;
    }

    public static boolean validGguf(File f) {
        try {
            RandomAccessFile r = new RandomAccessFile(f, "r");
            byte[] m = new byte[4]; r.readFully(m); r.close();
            return m[0]=='G' && m[1]=='G' && m[2]=='U' && m[3]=='F';
        } catch (Exception e) { return false; }
    }

    /** 在线搜索 HF 上的 GGUF 模型仓库，返回 id 列表（官方 API / 镜像 API 双通道）。 */
    public static List<String> searchModels(String query, int limit) {
        List<String> out = new ArrayList<String>();
        String[] apis = {
            Catalog.MIRROR_API + "?search=" + enc(query) + "&limit=" + limit + "&sort=downloads&direction=-1",
            Catalog.HF_API + "?search=" + enc(query) + "&limit=" + limit + "&sort=downloads&direction=-1"
        };
        for (String api : apis) {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(api).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "AiHub/3.0 (Android)");
                if (c.getResponseCode() != 200) { c.disconnect(); continue; }
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n; InputStream in = c.getInputStream();
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                in.close(); c.disconnect();
                String s = new String(b.toByteArray(), "UTF-8");
                java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"(?:id|modelId)\"\\s*:\\s*\"([^\"]+)\"").matcher(s);
                while (m.find() && out.size() < limit * 2) {
                    String id = m.group(1);
                    if (!out.contains(id)) out.add(id);
                }
                if (!out.isEmpty()) break;
            } catch (Exception ignored) {}
        }
        return out;
    }
    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static long parseLen(String cr, String cl, int code) {
        if (cr != null) {
            int i = cr.lastIndexOf('/');
            if (i > 0) { try { return Long.parseLong(cr.substring(i+1).trim()); } catch (Exception ignored) {} }
        }
        if (code == 206 && cl != null) { try { return Long.parseLong(cl); } catch (Exception ignored) {} }
        try { return cl == null ? 0 : Long.parseLong(cl); } catch (Exception e) { return 0; }
    }
    public static String fmt(long b) {
        if (b <= 0) return "0 B";
        if (b < 1048576) return String.format(Locale.CHINA, "%.0f KB", b/1024.0);
        if (b < 1073741824L) return String.format(Locale.CHINA, "%.1f MB", b/1048576.0);
        return String.format(Locale.CHINA, "%.2f GB", b/1073741824.0);
    }
    private static String host(String u) {
        try { return new URL(u).getHost().replace("www.",""); } catch (Exception e) { return "源"; }
    }
    private static void prog(String s, long d, long t, double k) {
        state = s; if (listener != null) listener.onProgress(s, d, t, k);
    }
    private static void ok(File f) {
        state = "完成：" + f.getName(); if (listener != null) listener.onDone(f.getAbsolutePath());
    }
    private static void fail(String m) {
        state = "失败：" + m; if (listener != null) listener.onError(m);
    }
    private Downloader() {}
}
