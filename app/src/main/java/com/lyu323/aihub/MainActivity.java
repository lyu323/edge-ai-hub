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
    private final MiniLM mini = new MiniLM();
    private final int[] BG = { 0xFF0E1420 }, CARD = { 0xFF182233 };
    private EditText etChat, etPort, etKey, etUpstream;
    private TextView tvChatOut, tvLog, tvScan;
    private final String[] TABS = { "总览", "模型库", "对话", "本地服务", "全部项目" };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        mini.init();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG[0]);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(0xFF132038);
        head.setPadding(dp(16), dp(18), dp(16), dp(12));
        TextView title = new TextView(this);
        title.setText("端侧 AI 中枢");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title);
        TextView sub = new TextView(this);
        sub.setText("十四项目整合 · 全中文 · 手机本地大模型控制台");
        sub.setTextColor(0xFF8FB4E8);
        sub.setTextSize(12);
        head.addView(sub);
        status = new TextView(this);
        status.setTextColor(0xFF7FE3B0);
        status.setTextSize(12);
        status.setPadding(0, dp(6), 0, 0);
        head.addView(status);
        root.addView(head);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(12), dp(14), dp(12));
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(content);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(sv, lp);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(0xFF132038);
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            Button t = new Button(this);
            t.setText(TABS[i]);
            t.setTextSize(12);
            t.setTextColor(0xFFB9CCE8);
            t.setBackgroundColor(0x00132038);
            t.setAllCaps(false);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { page = idx; showPage(); }
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0, dp(48), 1f));
        }
        root.addView(tabs);
        setContentView(root);
        AiService.listener = new AiService.Listener() {
            public void onLog(final String s) {
                runOnUiThread(new Runnable() { public void run() {
                    if (tvLog != null) tvLog.setText(tvLog.getText() + "\n" + s);
                    refreshStatus();
                }});
            }
        };
        showPage();
    }

    @Override protected void onResume() { super.onResume(); refreshStatus(); }

    private void refreshStatus() {
        status.setText("服务：" + (AiService.running ? "运行中 :" + AiService.port : "未启动")
            + "　上游：" + (Router.upstream.length() > 0 ? Router.upstream : "内置内核")
            + "　收录项目：" + Projects.ALL.length + " 个");
    }

    private void showPage() {
        content.removeAllViews();
        switch (page) {
            case 0: pageHome(); break;
            case 1: pageModels(); break;
            case 2: pageChat(); break;
            case 3: pageService(); break;
            default: pageProjects(); break;
        }
        refreshStatus();
    }

    private void pageHome() {
        cardTitle("设备与能力");
        StringBuilder d = new StringBuilder();
        d.append("系统：Android ").append(Build.VERSION.RELEASE).append("（API ").append(Build.VERSION.SDK_INT).append("）\n");
        d.append("机型：").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        d.append("架构：").append(join(Build.SUPPORTED_ABIS)).append("\n");
        d.append("核心数：").append(Runtime.getRuntime().availableProcessors()).append("\n");
        d.append("可用内存：约 ").append(memMb()).append(" MB\n");
        d.append("内置微型内核：").append(mini.corpusChars()).append(" 字语料 / ")
         .append(mini.gramCount()).append(" 组三元组，可离线逐字生成");
        cardText(d.toString());

        cardTitle("引擎自动发现");
        cardText("扫描本机常见端口的 OpenAI 兼容接口，找到 ServLlama、OlliteRT、PocketPal、bako 等运行端后自动设为上游。\n当前：" + Router.discovered);
        Button b1 = button("扫描本机引擎", new View.OnClickListener() {
            public void onClick(View v) { discover(); }
        });
        content.addView(b1);

        cardTitle("三种模型格式 · 自动路由");
        cardText("GGUF → llama.cpp（PocketPal / ChatterUI / ServLlama / OfflineLLM / Maid）\n"
               + ".litertlm → LiteRT-LM（AI Edge Gallery / OlliteRT / OneBox）\n"
               + "MNN 目录 → MNN-LLM（MNN Chat / IRIDIS / bako）\n"
               + "GenieX → 高通 NPU 专用（IRIDIS）");
        cardTitle("使用建议");
        cardText("6–8GB 内存：0.3B～1.5B 的 Q4 量化；12GB+ 再试 4B 级。\n"
               + "首次下模型务必连 WiFi（约 300MB～3.6GB），之后飞行模式也能跑。\n"
               + "GPU 不一定比 CPU 快，Vulkan 整模型卸载变慢就关掉。\n"
               + "长时间高负载会发热降频，属正常现象。");
        cardTitle("这个应用做了什么");
        cardText("把 14 个端侧大模型项目整合成一个中文入口：模型库、对话、本地 API 服务、引擎路由与全部项目资料。\n"
               + "本地服务开启后，手机就是「运行端」，电脑 / NAS / 另一台手机可通过局域网调用，与你之前那套双端架构一致。\n"
               + "说明：各引擎本身是独立应用，本控制台通过本地 API 统一调度，不重复内置它们的二进制。");
    }

    private void pageModels() {
        cardTitle("推荐模型清单（" + Models.RECOMMEND.length + " 个）");
        for (Models.M m : Models.RECOMMEND) {
            cardText(m.name + "\n格式 " + m.format + "　体积 " + m.size
                + "　建议 " + m.ram + "\n引擎 " + m.engine + "　来源 " + m.source);
        }
        cardTitle("本机模型扫描");
        cardText("扫描 Download / Documents / models / AI / gguf 等目录下的 .gguf、.litertlm、.mnn、.onnx、.bin 文件，并自动识别应走哪个引擎。");
        content.addView(button("扫描本机模型文件", new View.OnClickListener() {
            public void onClick(View v) { scan(); }
        }));
        tvScan = cardText("尚未扫描");
    }

    private void pageChat() {
        cardTitle("本地对话");
        cardText("优先把请求转发到已发现的上游引擎（真·大模型）；没有上游时回退到内置微型中文语言模型，真实自回归逐字生成，用于离线演示，不是大模型。");
        etChat = new EditText(this);
        etChat.setHint("输入问题，例如：什么是 GGUF 量化？");
        etChat.setHintTextColor(0xFF7A8BA6);
        etChat.setTextColor(0xFFEAF2FF);
        etChat.setBackgroundColor(CARD[0]);
        etChat.setPadding(dp(12), dp(12), dp(12), dp(12));
        etChat.setTextSize(15);
        content.addView(etChat);
        content.addView(button("生成回复", new View.OnClickListener() {
            public void onClick(View v) { doChat(); }
        }));
        content.addView(button("复制回复", new View.OnClickListener() {
            public void onClick(View v) {
                if (tvChatOut != null) copy("回复", tvChatOut.getText().toString());
            }
        }));
        tvChatOut = cardText("回复会显示在这里");
    }

    private void pageService() {
        cardTitle("本地 API 服务（运行端）");
        cardText("开启后手机常驻一个 OpenAI 兼容服务，局域网内其他设备可调用：\n"
               + "GET  /v1/models　模型清单\n"
               + "GET  /v1/projects　14 个项目资料\n"
               + "GET  /v1/engine/status　引擎状态\n"
               + "POST /v1/chat/completions　对话（支持 stream=true 流式）\n"
               + "GET  /　中文说明页");
        etPort = input("端口", "8080", InputType.TYPE_CLASS_NUMBER);
        etKey = input("访问令牌（可留空）", "", InputType.TYPE_CLASS_TEXT);
        etUpstream = input("上游引擎地址，如 127.0.0.1:8080", Router.upstream, InputType.TYPE_CLASS_TEXT);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(button("启动服务", new View.OnClickListener() {
            public void onClick(View v) { startSvc(); }
        }), new LinearLayout.LayoutParams(0, dp(46), 1f));
        row.addView(button("停止服务", new View.OnClickListener() {
            public void onClick(View v) { stopService(new Intent(MainActivity.this, AiService.class));
                AiService.running = false; toast("服务已停止"); refreshStatus(); }
        }), new LinearLayout.LayoutParams(0, dp(46), 1f));
        content.addView(row);
        content.addView(button("自动发现本机引擎", new View.OnClickListener() {
            public void onClick(View v) { discover(); }
        }));
        content.addView(button("复制局域网地址", new View.OnClickListener() {
            public void onClick(View v) {
                String p = etPort.getText().toString().trim();
                if (p.length() == 0) p = "8080";
                copy("接口地址", "http://127.0.0.1:" + p + "/v1/chat/completions（局域网请把 127.0.0.1 换成手机 IP，见下方日志）");
            }
        }));
        tvLog = cardText("服务日志：\n" + (AiService.lastLog.length() > 0 ? AiService.lastLog : "尚无日志"));
    }

    private void pageProjects() {
        cardTitle("收录的全部 " + Projects.ALL.length + " 个项目");
        cardText("点卡片可复制 GitHub 地址。许可证与格式各不相同，二次分发前请留意 AGPL / EUPL / 非商业许可。");
        for (final Projects.Item it : Projects.ALL) {
            TextView t = cardText(Projects.card(it));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { copy(it.name, it.url); }
            });
        }
    }

    // ---------- 行为 ----------
    private void doChat() {
        final String q = etChat.getText().toString().trim();
        if (q.length() == 0) { toast("先输入问题"); return; }
        tvChatOut.setText("生成中…");
        new Thread(new Runnable() { public void run() {
            final StringBuilder r = new StringBuilder();
            long t0 = System.currentTimeMillis();
            Router.Resp up = Router.chat(q, 160);
            String engine;
            int tokens;
            if (up.ok) {
                r.append(up.text); engine = "上游引擎 " + Router.upstream; tokens = up.text.length();
            } else {
                MiniLM.Result m = mini.generate(q, 160);
                r.append(m.text); engine = "内置微型内核（" + up.err + "）"; tokens = m.tokens;
                r.append("\n\n［说明：当前没有可用的上游大模型引擎，以上由内置微型中文语言模型离线生成。］");
            }
            long ms = Math.max(1, System.currentTimeMillis() - t0);
            final String out = r.toString();
            final String stat = "\n\n—— 引擎 " + engine + "　" + tokens + " 字　耗时 "
                + ms + " ms　" + String.format(Locale.CHINA, "%.1f", tokens * 1000.0 / ms) + " 字/秒";
            runOnUiThread(new Runnable() { public void run() {
                tvChatOut.setText(out + stat);
            }});
        }}).start();
    }

    private void discover() {
        toast("正在扫描常见端口…");
        new Thread(new Runnable() { public void run() {
            final String s = Router.autoDiscover();
            runOnUiThread(new Runnable() { public void run() {
                toast(s);
                if (etUpstream != null) etUpstream.setText(Router.upstream);
                if (tvLog != null) tvLog.setText(tvLog.getText() + "\n" + s);
                refreshStatus(); showPage();
            }});
        }}).start();
    }

    private void scan() {
        tvScan.setText("扫描中…");
        new Thread(new Runnable() { public void run() {
            final List<String> r = Models.scanLocal();
            final StringBuilder b = new StringBuilder("找到 " + r.size() + " 个模型文件：\n");
            for (String s : r) b.append("· ").append(s).append('\n');
            if (r.isEmpty()) b.append("未找到模型文件。可在本页上方查看推荐清单，用 WiFi 下载后放到 Download 目录。");
            runOnUiThread(new Runnable() { public void run() { tvScan.setText(b.toString()); }});
        }}).start();
    }

    private void startSvc() {
        String p = etPort.getText().toString().trim();
        if (p.length() == 0) p = "8080";
        int port;
        try { port = Integer.parseInt(p); } catch (Exception e) { toast("端口无效"); return; }
        if (port < 1024 || port > 65535) { toast("端口需在 1024–65535"); return; }
        AiService.port = port;
        Router.upstream = etUpstream.getText().toString().trim();
        Router.apiKey = etKey.getText().toString().trim();
        Intent i = new Intent(this, AiService.class);
        i.putExtra("port", port);
        i.putExtra("key", Router.apiKey);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        toast("已启动 :" + port);
        if (tvLog != null) tvLog.setText(tvLog.getText() + "\n启动服务 :" + port
            + "　上游=" + (Router.upstream.length() > 0 ? Router.upstream : "内置内核"));
        refreshStatus();
    }

    // ---------- UI 工具 ----------
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private void cardTitle(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFF6FB6FF);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(14), 0, dp(6));
        content.addView(t);
    }
    private TextView cardText(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFFD6E2F2);
        t.setTextSize(13);
        t.setLineSpacing(dp(4), 1f);
        t.setBackgroundColor(CARD[0]);
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        t.setLayoutParams(lp);
        content.addView(t);
        return t;
    }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(14);
        b.setBackgroundColor(0xFF2A6FD6);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }
    private EditText input(String hint, String val, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF7A8BA6);
        e.setText(val);
        e.setTextColor(0xFFEAF2FF);
        e.setBackgroundColor(CARD[0]);
        e.setInputType(type);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        e.setLayoutParams(lp);
        content.addView(e);
        return e;
    }
    private void copy(String label, String s) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText(label, s));
        toast("已复制：" + label);
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (String s : a) { if (b.length() > 0) b.append(", "); b.append(s); }
        return b.toString();
    }
    private long memMb() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem / 1048576;
    }
}
