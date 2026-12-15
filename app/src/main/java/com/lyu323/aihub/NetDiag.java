package com.lyu323.aihub;

import java.io.*;
import java.net.*;
import java.util.*;

/** 内网穿透 / 局域网自检：分四步定位是穿透、服务还是引擎的问题。 */
public final class NetDiag {
    public interface Callback { void onStep(String s); }
    public static volatile boolean busy = false;

    public static void run(final String base, final String key, final Callback cb) {
        if (busy) { cb.onStep("已有自检在进行"); return; }
        busy = true;
        new Thread(new Runnable() { public void run() {
            try {
                String b = normalize(base);
                cb.onStep("目标：" + b + "\n");
                step("① 本机端口", "127.0.0.1:" + AiService.port, "/health", key, cb);
                step("② 局域网地址", lan(), "/health", key, cb);
                step("③ 穿透域名探活", b, "/health", key, cb);
                step("④ 穿透域名带路径", b, "/v1/engine/status", key, cb);
                cb.onStep("\n判定：\n"
                    + "· ①②通③不通 → 穿透客户端没连上 / 映射端口填错 / 手机后台被杀\n"
                    + "· ③通④不通 → 穿透平台改写了路径或请求行，看服务日志的「目标」\n"
                    + "· 全 401 → 填了访问令牌但请求没带，改用 X-Api-Key 或 ?key=\n"
                    + "· 全通但对话无回复 → 引擎未加载模型或模型不兼容，去「引擎自检」\n"
                    + "· 全不通且服务日志无新请求 → 服务没启动，回本地服务页点启动");
            } finally { busy = false; }
        }}, "aihub-netdiag").start();
    }

    public static String normalize(String s) {
        s = s == null ? "" : s.trim();
        if (s.length() == 0) return "";
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://" + s;
        while (s.endsWith("/")) s = s.substring(0, s.length()-1);
        return s;
    }
    private static String lan() {
        try {
            for (Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces(); e.hasMoreElements();) {
                for (Enumeration<InetAddress> a = e.nextElement().getInetAddresses(); a.hasMoreElements();) {
                    InetAddress ip = a.nextElement();
                    if (!ip.isLoopbackAddress() && ip instanceof Inet4Address)
                        return "http://" + ip.getHostAddress() + ":" + AiService.port;
                }
            }
        } catch (Exception ignored) {}
        return "http://127.0.0.1:" + AiService.port;
    }
    private static void step(String label, String base, String path, String key, Callback cb) {
        HttpURLConnection c = null;
        long t0 = System.currentTimeMillis();
        try {
            URL u = new URL(base + path);
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(5000); c.setReadTimeout(8000);
            c.setRequestMethod("GET");
            c.setRequestProperty("User-Agent", "AiHub-Diag/4.1");
            if (key != null && key.length() > 0) {
                c.setRequestProperty("Authorization", "Bearer " + key);
                c.setRequestProperty("X-Api-Key", key);
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[4096]; int n;
                while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); if (o.size() > 2048) break; }
                in.close();
            }
            String body = new String(o.toByteArray(), "UTF-8").replaceAll("\\s+", " ");
            cb.onStep(label + " → HTTP " + code + "（" + (System.currentTimeMillis()-t0) + "ms）\n"
                + "  " + (body.length() > 180 ? body.substring(0,180) + "…" : body) + "\n");
        } catch (Exception e) {
            cb.onStep(label + " → 失败 " + e.getClass().getSimpleName() + ": " + e.getMessage()
                + "（" + (System.currentTimeMillis()-t0) + "ms）\n");
        } finally { if (c != null) c.disconnect(); }
    }

    /** 直接对某个地址发一次 POST 对话，验证「发送对话没有回复」到底卡在哪。 */
    public static void chatTest(final String base, final String key, final Callback cb) {
        new Thread(new Runnable() { public void run() {
            HttpURLConnection c = null;
            long t0 = System.currentTimeMillis();
            try {
                String body = "{\"model\":\"aihub-local\",\"stream\":false,\"max_tokens\":24,"
                    + "\"messages\":[{\"role\":\"user\",\"content\":\"用一句话介绍你自己\"}]}";
                byte[] d = body.getBytes("UTF-8");
                URL u = new URL(normalize(base) + "/v1/chat/completions");
                c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(6000); c.setReadTimeout(120000);
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setRequestProperty("User-Agent", "AiHub-Diag/4.1");
                if (key != null && key.length() > 0) c.setRequestProperty("Authorization", "Bearer " + key);
                c.setDoOutput(true);
                OutputStream os = c.getOutputStream(); os.write(d); os.flush(); os.close();
                int code = c.getResponseCode();
                InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                if (in != null) {
                    byte[] buf = new byte[4096]; int n;
                    while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); if (o.size() > 4096) break; }
                    in.close();
                }
                String r = new String(o.toByteArray(), "UTF-8").replaceAll("\\s+", " ");
                cb.onStep("对话测试 → HTTP " + code + "（" + (System.currentTimeMillis()-t0) + "ms）\n"
                    + (r.length() > 600 ? r.substring(0,600) + "…" : r) + "\n");
            } catch (Exception e) {
                cb.onStep("对话测试 → 失败 " + e.getClass().getSimpleName() + ": " + e.getMessage()
                    + "（" + (System.currentTimeMillis()-t0) + "ms）\n");
            } finally { if (c != null) c.disconnect(); }
        }}, "aihub-chattest").start();
    }
    private NetDiag() {}
}
