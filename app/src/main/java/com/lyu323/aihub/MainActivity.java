package com.lyu323.aihub;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    private LinearLayout content;
    private TextView status;
    private int page = 0;
    private static final LlamaEngine.Cfg CFG = new LlamaEngine.Cfg();
    public static LlamaEngine.Cfg cfg() { return CFG; }
    private final String[] TABS = { "对话", "模型中心", "参数", "本地服务", "跑分设备", "项目资料" };

    private EditText etChat, etPort, etKey, etRepo, etCustom;
    private TextView tvChat, tvChatStat, tvDown, tvLocal, tvRepoList, tvLog, tvBench, tvCfg;
    private Button btnSend, btnStop, btnDownPause;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0E1420);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(0xFF132038);
        head.setPadding(dp(16), dp(18), dp(16), dp(10));
        TextView title = new TextView(this);
        title.setText("端侧 AI 中枢"); title.setTextColor(0xFFFFFFFF);
        title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title);
        TextView sub = new TextView(this);
        sub.setText("内置 llama.cpp 引擎 · 14 项目能力整合 · 全中文");
        sub.setTextColor(0xFF8FB4E8); sub.setTextSize(12);
        head.addView(sub);
        status = new TextView(this);
        status.setTextColor(0xFF7FE3B0); status.setTextSize(12);
        status.setPadding(0, dp(6), 0, 0);
        head.addView(status);
        root.addView(head);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(10), dp(14), dp(10));
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true); sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(0xFF132038);
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            Button t = new Button(this);
            t.setText(TABS[i]); t.setTextSize(11); t.setTextColor(0xFFB9CCE8);
            t.setBackgroundColor(0x00132038); t.setAllCaps(false);
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { page = idx; showPage(); }});
            tabs.addView(t, new LinearLayout.LayoutParams(0, dp(46), 1f));
        }
        root.addView(tabs);
        setContentView(root);
        AiService.listener = new AiService.Listener() {
            public void onLog(final String s) { runOnUiThread(new Runnable() { public void run() {
                if (tvLog != null) tvLog.setText(tvLog.getText() + "\n" + s);
            }}); }
        };
        showPage();
    }
    @Override protected void onResume() { super.onResume(); refreshStatus(); }

    private void refreshStatus() {
        String m = LlamaEngine.loaded ? new File(LlamaEngine.loadedPath).getName() : "未加载";
        status.setText("模型：" + m + "　服务：" + (AiService.running ? ":" + AiService.port : "未启动")
            + "　下载：" + Downloader.state.substring(0, Math.min(22, Downloader.state.length())));
    }

    private void showPage() {
        content.removeAllViews();
        switch (page) {
            case 0: pageChat(); break;
            case 1: pageModels(); break;
            case 2: pageCfg(); break;
            case 3: pageService(); break;
            case 4: pageBench(); break;
            default: pageProjects(); break;
        }
        refreshStatus();
    }

    // ---------------- 对话 ----------------
    private void pageChat() {
        cardTitle("本地大模型对话（完全离线）");
        cardText("由 APK 内置的 llama.cpp 原生引擎直接运行 GGUF 模型，逐 token 流式输出，提示词不离开手机。\n"
            + "先在「模型中心」下载并加载一个 GGUF；没模型时对话页会提示。");
        cardText("当前角色：" + CFG.person);
        content.addView(button("切换角色卡 / 系统提示词", new View.OnClickListener() {
            public void onClick(View v) { pickPersona(); }
        }));
        etChat = new EditText(this);
        etChat.setHint("输入问题，例如：用一句话解释量化"); etChat.setHintTextColor(0xFF7A8BA6);
        etChat.setTextColor(0xFFEAF2FF); etChat.setBackgroundColor(0xFF182233);
        etChat.setPadding(dp(12), dp(12), dp(12), dp(12)); etChat.setTextSize(15);
        etChat.setMinLines(2); etChat.setGravity(Gravity.TOP);
        content.addView(etChat);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        btnSend = button("发送", new View.OnClickListener() { public void onClick(View v) { doChat(); }});
        btnStop = button("停止生成", new View.OnClickListener() { public void onClick(View v) {
            LlamaEngine.stop(); toast("已请求停止"); }});
        row.addView(btnSend, new LinearLayout.LayoutParams(0, dp(46), 1f));
        row.addView(btnStop, new LinearLayout.LayoutParams(0, dp(46), 1f));
        content.addView(row);
        content.addView(button("复制回复 / 清空对话", new View.OnClickListener() {
            public void onClick(View v) {
                String s = tvChat.getText().toString();
                if (s.length() > 0 && !s.startsWith("回复会显示")) {
                    copy("对话回复", s); tvChat.setText("回复会显示在这里"); tvChatStat.setText("");
                }
            }
        }));
        tvChat = cardText("回复会显示在这里");
        tvChatStat = cardText("");
    }

    private void doChat() {
        final String q = etChat.getText().toString().trim();
        if (q.length() == 0) { toast("先输入问题"); return; }
        if (!LlamaEngine.loaded) { toast("请先在模型中心加载一个 GGUF 模型"); page = 1; showPage(); return; }
        final String full = CFG.system + "\n\n用户：" + q + "\n\n助手：";
        tvChat.setText(""); tvChatStat.setText("生成中…");
        btnSend.setEnabled(false);
        new Thread(new Runnable() { public void run() {
            final StringBuilder acc = new StringBuilder();
            final LlamaEngine.Stat st = LlamaEngine.generate(full, CFG, new LlamaEngine.Callback() {
                public void onToken(final String p) { runOnUiThread(new Runnable() { public void run() {
                    acc.append(p); tvChat.setText(acc.toString());
                }}); }
            });
            runOnUiThread(new Runnable() { public void run() {
                tvChatStat.setText("引擎：内置 llama.cpp　" + st.tokens + " token　预填充 " + st.prefillMs
                    + " ms　解码 " + st.decodeMs + " ms　" + String.format(Locale.CHINA, "%.1f", st.tokPerSec)
                    + " tok/s　" + st.why);
                btnSend.setEnabled(true); refreshStatus();
            }});
        }}).start();
    }

    private void pickPersona() {
        final String[][] p = Catalog.PERSONAS;
        String[] names = new String[p.length];
        for (int i = 0; i < p.length; i++) names[i] = p[i][0];
        new AlertDialog.Builder(this).setTitle("选择角色卡（系统提示词）")
            .setItems(names, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    CFG.person = p[w][0]; CFG.system = p[w][1];
                    toast("已切换：" + CFG.person); showPage();
                }
            }).show();
    }

    // ---------------- 模型中心 ----------------
    private void pageModels() {
        cardTitle("① 一键下载精选大模型（" + Catalog.PICK.length + " 个）");
        cardText("每个模型自带 HuggingFace 官方源与国内 hf-mirror 镜像，自动测速选源、断点续传、失败回退。\n"
            + "下载目录：Android/data/com.lyu323.aihub/files/models（免存储权限）\n"
            + "首次下载建议连 WiFi，几百 MB 到 1GB 多。");
        tvDown = cardText("下载状态：" + Downloader.state);
        btnDownPause = button("暂停 / 继续当前下载", new View.OnClickListener() {
            public void onClick(View v) {
                if (Downloader.isBusy()) { Downloader.cancel(); toast("已暂停，再点下载自动续传"); }
                else toast("当前没有进行中的下载");
            }
        });
        content.addView(btnDownPause);
        for (final Catalog.M m : Catalog.PICK) {
            TextView t = cardText(m.name + "\n" + m.desc + "\n体积 " + m.size + "　建议内存 " + m.ram
                + "\n文件 " + m.file);
            t.setBackgroundColor(0xFF1B2C46);
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { download(m.file, m.urls); }});
            content.addView(button("下载 " + m.name, new View.OnClickListener() {
                public void onClick(View v) { download(m.file, m.urls); }
            }), content.indexOfChild(t) + 1);
        }

        cardTitle("② 浏览 HuggingFace 仓库真实文件");
        cardText("输入仓库 ID，联网读取文件列表（自动切换官方 API / hf-mirror），点文件即下载，避免文件名猜错。");
        etRepo = input("仓库 ID，如 Qwen/Qwen2.5-0.5B-Instruct-GGUF", "Qwen/Qwen2.5-0.5B-Instruct-GGUF", InputType.TYPE_CLASS_TEXT);
        content.addView(button("列出 .gguf 文件", new View.OnClickListener() {
            public void onClick(View v) { listRepo(); }
        }));
        tvRepoList = cardText("尚未浏览");
        final String[] quick = Catalog.REPOS;
        content.addView(button("快速切换内置仓库", new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("选择仓库").setItems(quick,
                    new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                        etRepo.setText(quick[w]); listRepo();
                    }}).show();
            }
        }));

        cardTitle("③ 自定义直链下载");
        etCustom = input("粘贴任意 .gguf 直链（HF / 镜像 / 魔搭 / 自建）", "", InputType.TYPE_CLASS_TEXT);
        content.addView(button("下载自定义直链", new View.OnClickListener() {
            public void onClick(View v) {
                String u = etCustom.getText().toString().trim();
                if (!u.startsWith("http")) { toast("请填完整 http(s) 链接"); return; }
                String fn = u.substring(u.lastIndexOf('/') + 1).split("\\?")[0];
                if (!fn.toLowerCase(Locale.ROOT).endsWith(".gguf")) fn += ".gguf";
                download(fn, new String[]{ u, u.replace("huggingface.co", "hf-mirror.com") });
            }
        }));

        cardTitle("④ 本机模型（加载 / 删除 / 导入）");
        content.addView(button("复制导入目录路径", new View.OnClickListener() {
            public void onClick(View v) { copy("模型目录", Downloader.dir(MainActivity.this).getAbsolutePath()); }
        }));
        tvLocal = cardText("");
        refreshLocal();
    }

    private void refreshLocal() {
        final List<File> fs = Downloader.local(this);
        StringBuilder b = new StringBuilder("本机 GGUF：" + fs.size() + " 个\n");
        if (fs.isEmpty()) b.append("还没有模型。用上方一键下载，或把 .gguf 放进导入目录。");
        for (final File f : fs) {
            b.append("· ").append(f.getName()).append("　").append(Downloader.fmt(f.length()))
             .append(LlamaEngine.loadedPath.equals(f.getAbsolutePath()) ? "　［已加载］" : "").append('\n');
        }
        final String txt = b.toString();
        if (tvLocal != null) tvLocal.setText(txt);
        if (page == 1) {
            content.addView(button("加载 / 切换模型", new View.OnClickListener() {
                public void onClick(View v) { pickModel(fs); }
            }));
            content.addView(button("删除一个模型", new View.OnClickListener() {
                public void onClick(View v) { pickDelete(fs); }
            }));
        }
    }
    private void pickModel(final List<File> fs) {
        if (fs.isEmpty()) { toast("先下载一个模型"); return; }
        String[] n = new String[fs.size()];
        for (int i = 0; i < fs.size(); i++) n[i] = fs.get(i).getName() + "  " + Downloader.fmt(fs.get(i).length());
        new AlertDialog.Builder(this).setTitle("选择要加载的 GGUF").setItems(n,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { loadModel(fs.get(w)); }}).show();
    }
    private void loadModel(final File f) {
        toast("正在加载 " + f.getName() + "…");
        new Thread(new Runnable() { public void run() {
            final boolean ok = LlamaEngine.load(f.getAbsolutePath(), CFG);
            runOnUiThread(new Runnable() { public void run() {
                toast(ok ? "模型加载成功，可以对话了" : "加载失败：文件损坏、格式不支持或内存不足");
                if (ok) { page = 0; showPage(); } else refreshStatus();
            }});
        }}).start();
    }
    private void pickDelete(final List<File> fs) {
        if (fs.isEmpty()) { toast("没有可删除的模型"); return; }
        String[] n = new String[fs.size()];
        for (int i = 0; i < fs.size(); i++) n[i] = fs.get(i).getName();
        new AlertDialog.Builder(this).setTitle("删除模型文件").setItems(n,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, final int w) {
                new AlertDialog.Builder(MainActivity.this).setTitle("确认删除 " + n[w] + "？")
                    .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dd, int x) {
                            if (LlamaEngine.loadedPath.equals(fs.get(w).getAbsolutePath())) LlamaEngine.unload();
                            fs.get(w).delete(); toast("已删除"); showPage();
                        }}).setNegativeButton("取消", null).show();
            }}).show();
    }

    private void download(String name, String[] urls) {
        if (Downloader.isBusy()) { toast("已有下载在进行，可先暂停"); return; }
        toast("开始下载 " + name);
        Downloader.start(this, name, urls, new Downloader.Listener() {
            public void onProgress(final String s, final long d, final long t, final double k) {
                runOnUiThread(new Runnable() { public void run() {
                    if (tvDown != null) tvDown.setText("下载状态：" + s + "\n进度 "
                        + Downloader.fmt(d) + (t>0 ? " / " + Downloader.fmt(t) : "")
                        + (t>0 ? "　" + String.format(Locale.CHINA,"%.0f%%", d*100.0/t) : "")
                        + (k>0 ? "　" + String.format(Locale.CHINA,"%.0f", k) + " KB/s" : ""));
                    refreshStatus();
                }});
            }
            public void onDone(final String path) { runOnUiThread(new Runnable() { public void run() {
                toast("下载完成：" + new File(path).getName()); showPage();
                new AlertDialog.Builder(MainActivity.this).setTitle("下载完成")
                    .setMessage("是否立即加载 " + new File(path).getName() + "？")
                    .setPositiveButton("加载", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { loadModel(new File(path)); }})
                    .setNegativeButton("稍后", null).show();
            }}); }
            public void onError(final String m) { runOnUiThread(new Runnable() { public void run() {
                toast(m); if (tvDown != null) tvDown.setText("下载状态：" + m); }}); }
        });
    }

    private void listRepo() {
        final String repo = etRepo.getText().toString().trim().replace("https://huggingface.co/", "");
        if (repo.length() == 0) { toast("填仓库 ID"); return; }
        tvRepoList.setText("正在读取 " + repo + " 文件列表…");
        new Thread(new Runnable() { public void run() {
            final List<String> r = Downloader.listRepo(repo, true);
            runOnUiThread(new Runnable() { public void run() {
                if (r.isEmpty()) { tvRepoList.setText("未读到文件。检查网络或仓库 ID。"); return; }
                final String[] items = r.toArray(new String[0]);
                tvRepoList.setText("找到 " + r.size() + " 个 .gguf，点下面的按钮下载：");
                for (int i = 0; i < items.length && i < 24; i++) {
                    final String path = items[i].split("　")[0];
                    Button b = button("· " + items[i], new View.OnClickListener() {
                        public void onClick(View v) {
                            String file = path.contains("/") ? path.substring(path.lastIndexOf('/')+1) : path;
                            String a = Catalog.MIRROR + repo + "/resolve/main/" + path;
                            String b2 = Catalog.HF + repo + "/resolve/main/" + path;
                            download(file, new String[]{ a, b2 });
                        }
                    });
                    b.setTextSize(11);
                    content.addView(b, content.indexOfChild(tvRepoList) + 1);
                }
            }});
        }}).start();
    }

    // ---------------- 参数 ----------------
    private void pageCfg() {
        cardTitle("推理参数（对应各项目的采样/性能设置）");
        cardText("改动后立即生效，无需重载模型（上下文与线程数在下次加载时生效更稳）。");
        final EditText[] e = new EditText[10];
        String[][] def = {
            {"上下文长度 n_ctx", String.valueOf(CFG.ctx), "1"},
            {"CPU 线程数", String.valueOf(CFG.threads), "1"},
            {"批处理 n_batch", String.valueOf(CFG.batch), "1"},
            {"GPU 卸载层数（无 GPU 后端时填 0）", String.valueOf(CFG.gpuLayers), "1"},
            {"单次最大生成 token", String.valueOf(CFG.maxTokens), "1"},
            {"温度 temperature", String.valueOf(CFG.temp), "2"},
            {"top-p", String.valueOf(CFG.topP), "2"},
            {"top-k", String.valueOf(CFG.topK), "1"},
            {"min-p", String.valueOf(CFG.minP), "2"},
            {"随机种子 seed", String.valueOf(CFG.seed), "1"}
        };
        for (int i = 0; i < def.length; i++) {
            e[i] = input(def[i][0], def[i][1], def[i][2].equals("1")
                ? InputType.TYPE_CLASS_NUMBER : InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        final EditText etSys = input("系统提示词（角色卡内容）", CFG.system, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        content.addView(button("保存参数", new View.OnClickListener() { public void onClick(View v) {
            try {
                CFG.ctx = i(e[0], CFG.ctx); CFG.threads = i(e[1], CFG.threads);
                CFG.batch = i(e[2], CFG.batch); CFG.gpuLayers = i(e[3], CFG.gpuLayers);
                CFG.maxTokens = i(e[4], CFG.maxTokens); CFG.temp = f(e[5], CFG.temp);
                CFG.topP = f(e[6], CFG.topP); CFG.topK = i(e[7], CFG.topK);
                CFG.minP = f(e[8], CFG.minP); CFG.seed = i(e[9], CFG.seed);
                CFG.system = etSys.getText().toString();
                CFG.ctx = Math.max(256, Math.min(32768, CFG.ctx));
                CFG.threads = Math.max(1, Math.min(16, CFG.threads));
                CFG.maxTokens = Math.max(16, Math.min(2048, CFG.maxTokens));
                toast("参数已保存");
            } catch (Exception ex) { toast("参数格式有误"); }
        }}));
        content.addView(button("恢复默认", new View.OnClickListener() { public void onClick(View v) {
            LlamaEngine.Cfg d = new LlamaEngine.Cfg();
            CFG.ctx=d.ctx; CFG.threads=d.threads; CFG.batch=d.batch; CFG.gpuLayers=d.gpuLayers;
            CFG.maxTokens=d.maxTokens; CFG.temp=d.temp; CFG.topP=d.topP; CFG.topK=d.topK;
            CFG.minP=d.minP; CFG.seed=d.seed; CFG.system=d.system; CFG.person=d.person;
            toast("已恢复默认"); showPage();
        }}));
        tvCfg = cardText("当前：ctx=" + CFG.ctx + "　线程=" + CFG.threads + "　batch=" + CFG.batch
            + "\ntemp=" + CFG.temp + "　top-p=" + CFG.topP + "　top-k=" + CFG.topK
            + "　min-p=" + CFG.minP + "　最大=" + CFG.maxTokens + " token");
    }
    private int i(EditText e, int d) { try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return d; } }
    private float f(EditText e, float d) { try { return Float.parseFloat(e.getText().toString().trim()); } catch (Exception x) { return d; } }

    // ---------------- 本地服务 ----------------
    private void pageService() {
        cardTitle("本地 API 服务（手机当运行端）");
        cardText("开启后常驻 OpenAI 兼容接口，由内置引擎回答。局域网内电脑 / NAS / 另一台手机可直接调用：\n"
            + "GET  /v1/models　可下载模型清单\nGET  /v1/projects　14 项目资料\n"
            + "GET  /v1/engine/status　引擎状态\nPOST /v1/chat/completions　对话（支持 stream=true）\nGET  /　中文说明页");
        etPort = input("端口", String.valueOf(AiService.port), InputType.TYPE_CLASS_NUMBER);
        etKey = input("访问令牌（可留空）", AiService.serviceKey, InputType.TYPE_CLASS_TEXT);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(button("启动服务", new View.OnClickListener() { public void onClick(View v) { startSvc(); }}),
            new LinearLayout.LayoutParams(0, dp(46), 1f));
        row.addView(button("停止服务", new View.OnClickListener() { public void onClick(View v) {
            stopService(new Intent(MainActivity.this, AiService.class)); AiService.running = false;
            toast("服务已停止"); refreshStatus();
        }}), new LinearLayout.LayoutParams(0, dp(46), 1f));
        content.addView(row);
        content.addView(button("复制接口地址", new View.OnClickListener() { public void onClick(View v) {
            String p = etPort.getText().toString().trim(); if (p.length()==0) p="8080";
            copy("接口地址", "http://127.0.0.1:" + p + "/v1/chat/completions（局域网把 127.0.0.1 换成手机 IP，见下方日志）");
        }}));
        tvLog = cardText("服务日志：\n" + (AiService.lastLog.length()>0 ? AiService.lastLog : "尚无日志"));
    }
    private void startSvc() {
        String p = etPort.getText().toString().trim(); if (p.length()==0) p="8080";
        int port; try { port=Integer.parseInt(p); } catch (Exception e) { toast("端口无效"); return; }
        if (port<1024 || port>65535) { toast("端口需 1024–65535"); return; }
        AiService.port = port; AiService.serviceKey = etKey.getText().toString().trim();
        Intent in = new Intent(this, AiService.class); in.putExtra("port", port); in.putExtra("key", AiService.serviceKey);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(in); else startService(in);
        toast("已启动 :" + port); refreshStatus();
    }

    // ---------------- 跑分与设备 ----------------
    private void pageBench() {
        cardTitle("设备信息");
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
        cardText("Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）\n"
            + Build.MANUFACTURER + " " + Build.MODEL + "\n"
            + "架构 " + join(Build.SUPPORTED_ABIS) + "　核心 " + Runtime.getRuntime().availableProcessors() + "\n"
            + "可用内存 " + (mi.availMem/1048576) + " MB / 总 " + (mi.totalMem/1048576) + " MB");
        cardTitle("引擎信息");
        cardText(LlamaEngine.info());
        cardTitle("性能跑分");
        cardText("用当前加载的模型跑一轮固定提示词，测 prefill 与 decode 速度（tok/s），对应 PocketPal 的 Benchmark 与 OlliteRT 的测速。");
        content.addView(button("跑 64 token", new View.OnClickListener() { public void onClick(View v) { bench(64); }}));
        content.addView(button("跑 128 token", new View.OnClickListener() { public void onClick(View v) { bench(128); }}));
        tvBench = cardText("尚未跑分");
    }
    private void bench(final int n) {
        if (!LlamaEngine.loaded) { toast("先加载模型"); page=1; showPage(); return; }
        tvBench.setText("跑分中…");
        new Thread(new Runnable() { public void run() {
            LlamaEngine.Cfg c = new LlamaEngine.Cfg();
            c.ctx=CFG.ctx; c.threads=CFG.threads; c.batch=CFG.batch; c.maxTokens=n;
            final LlamaEngine.Stat s = LlamaEngine.generate("请用中文简要介绍端侧大模型推理。", c, null);
            runOnUiThread(new Runnable() { public void run() {
                tvBench.setText("生成 " + s.tokens + " token\n预填充 " + s.prefillMs + " ms\n解码 " + s.decodeMs
                    + " ms\n解码速度 " + String.format(Locale.CHINA,"%.2f",s.tokPerSec) + " tok/s\n结果：" + s.why);
            }});
        }}).start();
    }

    // ---------------- 项目资料 ----------------
    private void pageProjects() {
        cardTitle("整合的 " + Projects.ALL.length + " 个项目能力来源");
        cardText("本 APK 以自包含方式实现它们的核心能力：llama.cpp 推理、GGUF 下载与管理、流式对话、角色卡/系统提示词、"
            + "采样参数、跑分、OpenAI 兼容本地服务、多格式资料库。点卡片复制仓库地址。");
        for (final Projects.Item it : Projects.ALL) {
            TextView t = cardText(Projects.card(it));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { copy(it.name, it.url); }});
        }
    }

    // ---------------- UI 工具 ----------------
    private int dp(int v) { return (int)(v*getResources().getDisplayMetrics().density); }
    private void cardTitle(String s) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(0xFF6FB6FF);
        t.setTextSize(16); t.setTypeface(Typeface.DEFAULT_BOLD); t.setPadding(0, dp(14), 0, dp(5));
        content.addView(t);
    }
    private TextView cardText(String s) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(0xFFD6E2F2); t.setTextSize(13);
        t.setLineSpacing(dp(4), 1f); t.setBackgroundColor(0xFF182233);
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6)); t.setLayoutParams(lp);
        content.addView(t); return t;
    }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13); b.setBackgroundColor(0xFF2A6FD6); b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        lp.setMargins(0, dp(5), 0, dp(5)); b.setLayoutParams(lp); return b;
    }
    private EditText input(String hint, String val, int type) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(0xFF7A8BA6);
        e.setText(val); e.setTextColor(0xFFEAF2FF); e.setBackgroundColor(0xFF182233);
        e.setInputType(type); e.setPadding(dp(12), dp(10), dp(12), dp(10)); e.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5)); e.setLayoutParams(lp);
        content.addView(e); return e;
    }
    private void copy(String label, String s) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText(label, s)); toast("已复制：" + label);
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (String s : a) { if (b.length()>0) b.append(", "); b.append(s); }
        return b.toString();
    }
}
