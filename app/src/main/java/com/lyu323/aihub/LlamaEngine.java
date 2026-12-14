package com.lyu323.aihub;

import android.os.*;
import java.util.*;

/** 内置 llama.cpp 原生推理引擎（libaihub.so，arm64-v8a）。 */
public final class LlamaEngine {
    static { System.loadLibrary("aihub"); }
    public interface Callback { void onToken(String piece); }
    public static final class Stat {
        public final int tokens; public final long prefillMs, decodeMs; public final String why;
        public final double tokPerSec;
        Stat(int t, long p, long d, String w) {
            tokens=t; prefillMs=p; decodeMs=d; why=w;
            tokPerSec = d>0 ? t*1000.0/d : 0;
        }
    }
    public static volatile boolean loaded = false;
    public static volatile String loadedPath = "";
    public static volatile Callback streamCb = null;   // 供本地服务 SSE 使用
    private static volatile boolean busy = false;

    private static native boolean nativeLoad(String path, int nCtx, int nThreads, int nGpuLayers, int nBatch);
    private static native void nativeUnload();
    private static native void nativeStop();
    private static native String nativeInfo();
    private static native String nativeGenerate(String prompt, int maxTok, float temp, float topP,
                                                int topK, float minP, int seed, Callback cb);

    public static boolean load(String path, Cfg c) {
        nativeUnload(); loaded = false;
        boolean ok = nativeLoad(path, c.ctx, c.threads, c.gpuLayers, c.batch);
        if (ok) { loaded = true; loadedPath = path; }
        return ok;
    }
    public static void unload() { nativeUnload(); loaded = false; loadedPath = ""; }
    public static void stop() { nativeStop(); }
    public static String info() { return nativeInfo(); }
    public static boolean isBusy() { return busy; }

    public static Stat generate(String prompt, Cfg c, Callback cb) {
        if (busy) return new Stat(0,0,0,"引擎正忙");
        busy = true;
        try {
            Callback both = cb == null ? null : new Callback() {
                public void onToken(String p) {
                    cb.onToken(p);
                    if (streamCb != null) streamCb.onToken(p);
                }
            };
            String r = nativeGenerate(prompt, c.maxTokens, c.temp, c.topP, c.topK, c.minP, c.seed, both);
            String[] a = r.split("\\|", 4);
            int t = a.length>0 ? parseInt(a[0]) : 0;
            long p = a.length>1 ? parseLong(a[1]) : 0;
            long d = a.length>2 ? parseLong(a[2]) : 0;
            return new Stat(t, p, d, a.length>3 ? a[3] : "完成");
        } finally { busy = false; }
    }
    private static int parseInt(String s){ try { return Integer.parseInt(s.trim()); } catch(Exception e){ return 0; } }
    private static long parseLong(String s){ try { return Long.parseLong(s.trim()); } catch(Exception e){ return 0; } }

    /** 全部可调推理参数，中文界面一一对应。 */
    public static final class Cfg {
        public int ctx = 2048, threads = Math.max(2, Runtime.getRuntime().availableProcessors()),
                   gpuLayers = 0, batch = 512, maxTokens = 256, topK = 40, seed = 1234;
        public float temp = 0.7f, topP = 0.9f, minP = 0.05f;
        public String system = "你是一个运行在手机本地的中文AI助手，回答简洁、准确、友好。";
        public String person = "通用助手";
    }
    private LlamaEngine() {}
}
