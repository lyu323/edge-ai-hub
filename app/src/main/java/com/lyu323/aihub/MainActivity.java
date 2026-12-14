package com.lyu323.aihub;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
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
    private static final String[] TABS = { "对话", "模型中心", "会话", "参数", "工具箱", "本地服务", "跑分设备", "项目资料", "设置" };
    private static final int[][] THEMES = {
        { 0xFF0E1420, 0xFF132038, 0xFF182233, 0xFFD6E2F2, 0xFF2A6FD6, 0xFF6FB6FF },
        { 0xFF000000, 0xFF0A0A0A, 0xFF121212, 0xFFE4E4E4, 0xFF1565C0, 0xFF64B5F6 },
        { 0xFFF2F5FA, 0xFFDCE6F5, 0xFFFFFFFF, 0xFF1A2433, 0xFF2A6FD6, 0xFF1558B0 }
    };
    private static int theme = 0;
    private int bg() { return THEMES[theme][0]; }
    private int headBg() { return THEMES[theme][1]; }
    private int cardBg() { return THEMES[theme][2]; }
    private int txt() { return THEMES[theme][3]; }
    private int btnBg() { return THEMES[theme][4]; }
    private int accent() { return THEMES[theme][5]; }

    private EditText etChat, etPort, etKey, etRepo, etCustom, etSearch;
    private TextView tvChat, tvChatStat, tvDown, tvLocal, tvRepoList, tvLog, tvBench, tvCfg, tvTool, tvSessions;
    private Button btnSend;
    private static ChatStore.Session CURRENT = null;
    private static final int REQ_IMPORT = 1001;
    private SharedPreferences pref;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        pref = getSharedPreferences("aihub", MODE_PRIVATE);
        theme = pref.getInt("theme", 0);
        Downloader.wifiOnly = pref.getBoolean("wifiOnly", false);
        Downloader.verify = pref.getBoolean("verify", true);
        if (CURRENT == null) CURRENT = ChatStore.create("新会话", CFG.person);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg());
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(headBg());
        head.setPadding(dp(16), dp(16), dp(16), dp(9));
        TextView title = new TextView(this);
        title.setText("端侧 AI 中枢"); title.setTextColor(txt());
        title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title);
        TextView sub = new TextView(this);
        sub.setText("内置 llama.cpp · 22 款大模型可下载 · 全中文");
        sub.setTextColor(theme==2 ? 0xFF1558B0 : 0xFF8FB4E8); sub.setTextSize(12);
        head.addView(sub);
        status = new TextView(this);
        status.setTextColor(theme==2 ? 0xFF0B7A4B : 0xFF7FE3B0); status.setTextSize(12);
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
        tabs.setBackgroundColor(headBg());
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            Button t = new Button(this);
            t.setText(TABS[i]); t.setTextSize(11); t.setTextColor(txt());
            t.setBackgroundColor(0x00000000); t.setAllCaps(false);
            t.setPadding(dp(4), 0, dp(4), 0);
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { page = idx; showPage(); }});
            tabs.addView(t, new LinearLayout.LayoutParams(dp(70), dp(46)));
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setBackgroundColor(headBg());
        hs.addView(tabs);
        root.addView(hs, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        AiService.listener = new AiService.Listener() {
            public void onLog(final String s) { runOnUiThread(new Runnable() { public void run() {
                if (tvLog != null) tvLog.setText(tvLog.getText() + "\n" + s);
            }}); }
        };
        if (pref.getBoolean("autoLoad", false)) autoLoadLast();
        showPage();
    }
    @Override protected void onResume() { super.onResume(); refreshStatus(); }

    private void autoLoadLast() {
        final String p = pref.getString("lastModel", "");
        if (p.length() == 0 || !new File(p).exists()) return;
        new Thread(new Runnable() { public void run() {
            final boolean ok = LlamaEngine.load(p, CFG);
            runOnUiThread(new Runnable() { public void run() { refreshStatus(); }});
        }}).start();
    }
    private void refreshStatus() {
        String m = LlamaEngine.loaded ? new File(LlamaEngine.loadedPath).getName() : "未加载";
        String d = Downloader.state.length() > 20 ? Downloader.state.substring(0,20) : Downloader.state;
        status.setText("模型：" + m + "　服务：" + (AiService.running ? ":" + AiService.port : "关")
            + "　队列：" + Downloader.queueSize() + "　" + d);
    }
    private void showPage() {
        content.removeAllViews();
        switch (page) {
            case 0: pageChat(); break;
            case 1: pageModels(); break;
            case 2: pageSessions(); break;
            case 3: pageCfg(); break;
            case 4: pageTools(); break;
            case 5: pageService(); break;
            case 6: pageBench(); break;
            case 7: pageProjects(); break;
            default: pageSettings(); break;
        }
        refreshStatus();
    }

    // ---------------- 0 对话 ----------------
    private void pageChat() {
        cardTitle("本地大模型对话（完全离线）");
        cardText("APK 内置 llama.cpp 原生引擎直接运行 GGUF，逐 token 流式输出，提示词不离开手机。\n"
            + "当前会话：" + CURRENT.title + "　角色：" + CFG.person);
        content.addView(button("切换角色卡 / 系统提示词", new View.OnClickListener() {
            public void onClick(View v) { pickPersona(); }
        }));
        content.addView(button("插入提示词模板", new View.OnClickListener() {
            public void onClick(View v) { pickPrompt(); }
        }));
        etChat = new EditText(this);
        etChat.setHint("输入问题，例如：用一句话解释量化"); etChat.setHintTextColor(0xFF7A8BA6);
        etChat.setTextColor(txt()); etChat.setBackgroundColor(cardBg());
        etChat.setPadding(dp(12), dp(12), dp(12), dp(12)); etChat.setTextSize(15);
        etChat.setMinLines(2); etChat.setGravity(Gravity.TOP);
        content.addView(etChat);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        btnSend = button("发送", new View.OnClickListener() { public void onClick(View v) { doChat(); }});
        Button b2 = button("停止生成", new View.OnClickListener() { public void onClick(View v) {
            LlamaEngine.stop(); toast("已请求停止"); }});
        row.addView(btnSend, new LinearLayout.LayoutParams(0, dp(46), 1f));
        row.addView(b2, new LinearLayout.LayoutParams(0, dp(46), 1f));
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
        if (CURRENT != null && !CURRENT.turns.isEmpty()) {
            StringBuilder h = new StringBuilder("最近会话回顾：\n");
            int st = Math.max(0, CURRENT.turns.size()-3);
            for (int i=st;i<CURRENT.turns.size();i++)
                h.append("问：").append(CURRENT.turns.get(i)[0]).append("\n答：")
                 .append(CURRENT.turns.get(i)[1]).append("\n\n");
            cardText(h.toString());
        }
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
                btnSend.setEnabled(true);
                if (acc.length() > 0 && CURRENT != null) {
                    CURRENT.turns.add(new String[]{ q, acc.toString() });
                    ChatStore.save(MainActivity.this, CURRENT);
                }
                refreshStatus();
            }});
        }}).start();
    }
    private void pickPersona() {
        final String[][] p = Catalog.PERSONAS;
        String[] names = new String[p.length];
        for (int i=0;i<p.length;i++) names[i]=p[i][0];
        new AlertDialog.Builder(this).setTitle("角色卡 / 系统提示词").setItems(names,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                CFG.person=p[w][0]; CFG.system=p[w][1];
                if (CURRENT != null) CURRENT.persona = CFG.person;
                toast("已切换：" + CFG.person); showPage();
            }}).show();
    }
    private void pickPrompt() {
        final String[][] p = Catalog.PROMPTS;
        String[] names = new String[p.length];
        for (int i=0;i<p.length;i++) names[i]=p[i][0];
        new AlertDialog.Builder(this).setTitle("提示词模板（把输入内容套进模板）").setItems(names,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                String s = etChat.getText().toString().trim();
                etChat.setText(p[w][1].replace("{q}", s.length()>0 ? s : "（在此填入内容）"));
                toast("已套用：" + p[w][0]);
            }}).show();
    }

    // ---------------- 1 模型中心 ----------------
    private void pageModels() {
        cardTitle("① 一键下载大模型（" + Catalog.PICK.length + " 款）");
        cardText("每款自带 hf-mirror 国内镜像 + HuggingFace 官方源 + ModelScope 源，自动测速/回退、断点续传、失败换源、GGUF 魔数校验、下载队列。\n"
            + "下载目录：Android/data/com.lyu323.aihub/files/models（免存储权限）\n"
            + "状态：" + Downloader.state + "　排队：" + Downloader.queueSize());
        tvDown = cardText("下载状态：" + Downloader.state);
        content.addView(button("暂停 / 继续当前下载", new View.OnClickListener() {
            public void onClick(View v) {
                if (Downloader.isBusy()) { Downloader.cancel(); toast("已暂停，再点下载自动续传"); }
                else toast("当前没有进行中的下载");
            }
        }));
        for (int i=0;i<Catalog.PICK.length;i++) {
            final Catalog.M m = Catalog.PICK[i];
            TextView t = cardText((i+1) + ". " + m.name + "\n" + m.desc
                + "\n体积 " + m.size + "　建议内存 " + m.ram + "\n仓库 " + m.repo);
            t.setBackgroundColor(theme==2 ? 0xFFE8F0FC : 0xFF1B2C46);
            final int pos = content.indexOfChild(t);
            Button b = button("下载 " + m.name, new View.OnClickListener() {
                public void onClick(View v) { download(m); }
            });
            b.setTextSize(11);
            content.addView(b, pos + 1);
        }
        cardTitle("② 浏览仓库真实文件");
        cardText("联网读取仓库里的 .gguf 文件列表再下载，避免文件名猜错；一键下载若提示 404，用这里挑真实文件。");
        etRepo = input("仓库 ID", "Qwen/Qwen2.5-0.5B-Instruct-GGUF", InputType.TYPE_CLASS_TEXT);
        content.addView(button("列出 .gguf 文件", new View.OnClickListener() { public void onClick(View v) { listRepo(); }}));
        content.addView(button("快速切换内置 " + Catalog.REPOS.length + " 个仓库", new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("选择仓库").setItems(Catalog.REPOS,
                    new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                        etRepo.setText(Catalog.REPOS[w]); listRepo();
                    }}).show();
            }
        }));
        tvRepoList = cardText("尚未浏览");
        cardTitle("③ 自定义直链下载");
        etCustom = input("粘贴任意 .gguf 直链", "", InputType.TYPE_CLASS_TEXT);
        content.addView(button("下载自定义直链", new View.OnClickListener() { public void onClick(View v) {
            String u = etCustom.getText().toString().trim();
            if (!u.startsWith("http")) { toast("请填完整 http(s) 链接"); return; }
            String fn = u.substring(u.lastIndexOf('/')+1).split("\\?")[0];
            if (!fn.toLowerCase(Locale.ROOT).endsWith(".gguf")) fn += ".gguf";
            download(null, fn, new String[]{ u, u.replace("huggingface.co", "hf-mirror.com") });
        }}));
        cardTitle("④ 本机模型（加载 / 删除 / 导入 / 信息）");
        content.addView(button("复制导入目录路径", new View.OnClickListener() {
            public void onClick(View v) { copy("模型目录", Downloader.dir(MainActivity.this).getAbsolutePath()); }
        }));
        content.addView(button("从文件管理器导入 .gguf", new View.OnClickListener() {
            public void onClick(View v) { importModel(); }
        }));
        tvLocal = cardText("");
        refreshLocal();
    }
    private void refreshLocal() {
        final List<File> fs = Downloader.local(this);
        StringBuilder b = new StringBuilder("本机 GGUF：" + fs.size() + " 个\n");
        if (fs.isEmpty()) b.append("还没有模型。用上方一键下载或导入。");
        for (File f : fs) b.append("· ").append(f.getName()).append("　").append(Downloader.fmt(f.length()))
            .append(LlamaEngine.loadedPath.equals(f.getAbsolutePath()) ? "　［已加载］" : "").append('\n');
        tvLocal.setText(b.toString());
        content.addView(button("加载 / 切换模型", new View.OnClickListener() { public void onClick(View v) { pickModel(fs); }}));
        content.addView(button("查看 GGUF 元数据", new View.OnClickListener() { public void onClick(View v) { pickInfo(fs); }}));
        content.addView(button("删除一个模型", new View.OnClickListener() { public void onClick(View v) { pickDelete(fs); }}));
    }
    private void pickModel(final List<File> fs) {
        if (fs.isEmpty()) { toast("先下载一个模型"); return; }
        String[] n = new String[fs.size()];
        for (int i=0;i<fs.size();i++) n[i]=fs.get(i).getName()+"  "+Downloader.fmt(fs.get(i).length());
        new AlertDialog.Builder(this).setTitle("选择要加载的 GGUF").setItems(n,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { loadModel(fs.get(w)); }}).show();
    }
    private void pickInfo(final List<File> fs) {
        if (fs.isEmpty()) { toast("没有模型文件"); return; }
        String[] n = new String[fs.size()];
        for (int i=0;i<fs.size();i++) n[i]=fs.get(i).getName();
        new AlertDialog.Builder(this).setTitle("查看 GGUF 元数据").setItems(n,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                final String info = GgufInfo.read(fs.get(w));
                new AlertDialog.Builder(MainActivity.this).setTitle(fs.get(w).getName())
                    .setMessage(info).setPositiveButton("复制", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dd, int x) { copy("GGUF 元数据", info); }
                    }).setNegativeButton("关闭", null).show();
            }}).show();
    }
    private void loadModel(final File f) {
        toast("正在加载 " + f.getName() + "…");
        new Thread(new Runnable() { public void run() {
            final boolean ok = LlamaEngine.load(f.getAbsolutePath(), CFG);
            runOnUiThread(new Runnable() { public void run() {
                toast(ok ? "模型加载成功，可以对话了" : "加载失败：文件损坏、格式不支持或内存不足");
                if (ok) {
                    pref.edit().putString("lastModel", f.getAbsolutePath()).apply();
                    page = 0; showPage();
                } else refreshStatus();
            }});
        }}).start();
    }
    private void pickDelete(final List<File> fs) {
        if (fs.isEmpty()) { toast("没有可删除的模型"); return; }
        String[] n = new String[fs.size()];
        for (int i=0;i<fs.size();i++) n[i]=fs.get(i).getName();
        new AlertDialog.Builder(this).setTitle("删除模型文件").setItems(n,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, final int w) {
                new AlertDialog.Builder(MainActivity.this).setTitle("确认删除 " + n[w] + "？")
                    .setPositiveButton("删除", new DialogInterface.OnClickListener() { public void onClick(DialogInterface dd, int x) {
                        if (LlamaEngine.loadedPath.equals(fs.get(w).getAbsolutePath())) LlamaEngine.unload();
                        fs.get(w).delete(); toast("已删除"); showPage();
                    }}).setNegativeButton("取消", null).show();
            }}).show();
    }
    private void download(Catalog.M m) { download(m, m.file, m.urls); }
    private void download(final Catalog.M m, String name, String[] urls) {
        if (Downloader.isBusy() && Downloader.queueSize() >= 5) { toast("队列已满，先等前面的下完"); return; }
        toast("已加入下载：" + name);
        Downloader.start(this, name, urls, new Downloader.Listener() {
            public void onProgress(final String s, final long d, final long t, final double k) {
                runOnUiThread(new Runnable() { public void run() {
                    if (tvDown != null) tvDown.setText("下载状态：" + s + "\n进度 "
                        + Downloader.fmt(d) + (t>0 ? " / " + Downloader.fmt(t) : "")
                        + (t>0 ? "　" + String.format(Locale.CHINA,"%.0f%%", d*100.0/t) : "")
                        + (k>0 ? "　" + String.format(Locale.CHINA,"%.0f", k) + " KB/s" : "")
                        + "\n排队 " + Downloader.queueSize() + " 个");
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
            public void onError(final String msg) { runOnUiThread(new Runnable() { public void run() {
                toast(msg);
                String hint = m != null ? "\n可到「② 浏览仓库」选 " + m.repo + " 里的真实文件名。" : "";
                if (tvDown != null) tvDown.setText("下载状态：" + msg + hint);
            }}); }
        });
    }
    private void listRepo() {
        final String repo = etRepo.getText().toString().trim()
            .replace("https://huggingface.co/", "").replace("https://hf-mirror.com/", "");
        if (repo.length()==0) { toast("填仓库 ID"); return; }
        tvRepoList.setText("正在读取 " + repo + " 文件列表…");
        new Thread(new Runnable() { public void run() {
            final List<String> r = Downloader.listRepo(repo, true);
            runOnUiThread(new Runnable() { public void run() {
                if (r.isEmpty()) { tvRepoList.setText("未读到文件。检查网络、仓库 ID，或换用镜像。"); return; }
                final String[] items = r.toArray(new String[0]);
                tvRepoList.setText("找到 " + r.size() + " 个 .gguf，点条目即下载：");
                int base = content.indexOfChild(tvRepoList) + 1;
                for (int i=0;i<items.length && i<30;i++) {
                    final String path = items[i].split("　")[0];
                    Button b = button("· " + items[i], new View.OnClickListener() { public void onClick(View v) {
                        String file = path.contains("/") ? path.substring(path.lastIndexOf('/')+1) : path;
                        download(null, file, new String[]{
                            Catalog.MIRROR + repo + "/resolve/main/" + path,
                            Catalog.HF + repo + "/resolve/main/" + path,
                            Catalog.MS + repo + "/resolve/master/" + path });
                    }});
                    b.setTextSize(11);
                    content.addView(b, base + i);
                }
            }});
        }}).start();
    }
    private void importModel() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) { toast("无法打开文件选择器：" + e.getMessage()); }
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_IMPORT && res == RESULT_OK && data != null) {
            final Uri u = data.getData();
            String n = "imported_" + System.currentTimeMillis() + ".gguf";
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            final File out = new File(Downloader.dir(this), n);
            new Thread(new Runnable() { public void run() {
                try {
                    InputStream in = getContentResolver().openInputStream(u);
                    OutputStream os = new FileOutputStream(out);
                    byte[] buf = new byte[65536]; int k;
                    while ((k=in.read(buf))>0) os.write(buf,0,k);
                    os.close(); in.close();
                    if (!Downloader.validGguf(out)) { out.delete(); throw new Exception("不是 GGUF 文件"); }
                    runOnUiThread(new Runnable() { public void run() { toast("导入成功"); showPage(); }});
                } catch (Exception e) {
                    runOnUiThread(new Runnable() { public void run() { toast("导入失败：文件不是有效 GGUF 或无法读取"); }});
                }
            }}).start();
        }
    }

    // ---------------- 2 会话 ----------------
    private void pageSessions() {
        cardTitle("会话管理");
        cardText("对话自动存入当前会话，可切换、新建、删除、导出 TXT / JSON。数据存在应用私有目录，不联网。\n"
            + "当前：" + CURRENT.title + "（" + CURRENT.turns.size() + " 轮）");
        content.addView(button("新建会话", new View.OnClickListener() { public void onClick(View v) {
            if (CURRENT != null && !CURRENT.turns.isEmpty()) ChatStore.save(MainActivity.this, CURRENT);
            CURRENT = ChatStore.create("会话 " + new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                .format(new Date()), CFG.person);
            ChatStore.save(MainActivity.this, CURRENT);
            toast("已新建会话"); showPage();
        }}));
        final List<File> fs = ChatStore.list(this);
        tvSessions = cardText("已保存 " + fs.size() + " 个会话：\n"
            + (fs.isEmpty() ? "还没有历史会话" : "点下方按钮切换/导出"));
        for (final File f : fs) {
            final ChatStore.Session s = ChatStore.load(f);
            if (s == null) continue;
            Button b = button("· " + s.title + "　" + s.turns.size() + " 轮"
                + (CURRENT != null && CURRENT.time == s.time ? "　［当前］" : ""),
                new View.OnClickListener() { public void onClick(View v) { sessionMenu(f, s); }});
            b.setTextSize(11); content.addView(b);
        }
    }
    private void sessionMenu(final File f, final ChatStore.Session s) {
        String[] opts = { "切换到此会话", "导出 TXT", "导出 JSON", "删除会话" };
        new AlertDialog.Builder(this).setTitle(s.title).setItems(opts,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                switch (w) {
                    case 0:
                        if (CURRENT != null && !CURRENT.turns.isEmpty()) ChatStore.save(MainActivity.this, CURRENT);
                        CURRENT = s; toast("已切换：" + s.title); showPage(); break;
                    case 1: copy("会话 TXT", ChatStore.toTxt(s)); break;
                    case 2: copy("会话 JSON", ChatStore.toJson(s)); break;
                    case 3:
                        new AlertDialog.Builder(MainActivity.this).setTitle("删除 " + s.title + "？")
                            .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface dd, int x) {
                                    f.delete(); if (CURRENT != null && CURRENT.time == s.time)
                                        CURRENT = ChatStore.create("新会话", CFG.person);
                                    toast("已删除"); showPage();
                                }}).setNegativeButton("取消", null).show();
                        break;
                }
            }}).show();
    }

    // ---------------- 3 参数 ----------------
    private void pageCfg() {
        cardTitle("推理参数");
        cardText("改动后即时生效；上下文、线程、batch 在下次加载模型时生效更稳。\n"
            + "当前角色：" + CFG.person);
        content.addView(button("套用参数预设", new View.OnClickListener() { public void onClick(View v) { pickPreset(); }}));
        final EditText[] e = new EditText[10];
        String[][] def = {
            {"上下文长度 n_ctx", String.valueOf(CFG.ctx)}, {"CPU 线程数", String.valueOf(CFG.threads)},
            {"批处理 n_batch", String.valueOf(CFG.batch)}, {"GPU 卸载层数（无 GPU 后端填 0）", String.valueOf(CFG.gpuLayers)},
            {"单次最大生成 token", String.valueOf(CFG.maxTokens)}, {"温度 temperature", String.valueOf(CFG.temp)},
            {"top-p", String.valueOf(CFG.topP)}, {"top-k", String.valueOf(CFG.topK)},
            {"min-p", String.valueOf(CFG.minP)}, {"随机种子 seed", String.valueOf(CFG.seed)}
        };
        for (int i=0;i<def.length;i++) e[i]=input(def[i][0], def[i][1],
            (i==5||i==6||i==8) ? InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL : InputType.TYPE_CLASS_NUMBER);
        final EditText etSys = input("系统提示词", CFG.system, InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        content.addView(button("保存参数", new View.OnClickListener() { public void onClick(View v) {
            CFG.ctx=i(e[0],CFG.ctx); CFG.threads=i(e[1],CFG.threads); CFG.batch=i(e[2],CFG.batch);
            CFG.gpuLayers=i(e[3],CFG.gpuLayers); CFG.maxTokens=i(e[4],CFG.maxTokens);
            CFG.temp=f(e[5],CFG.temp); CFG.topP=f(e[6],CFG.topP); CFG.topK=i(e[7],CFG.topK);
            CFG.minP=f(e[8],CFG.minP); CFG.seed=i(e[9],CFG.seed);
            CFG.system=etSys.getText().toString();
            CFG.ctx=Math.max(256,Math.min(32768,CFG.ctx));
            CFG.threads=Math.max(1,Math.min(16,CFG.threads));
            CFG.batch=Math.max(32,Math.min(2048,CFG.batch));
            CFG.maxTokens=Math.max(16,Math.min(2048,CFG.maxTokens));
            toast("参数已保存"); showPage();
        }}));
        content.addView(button("恢复默认", new View.OnClickListener() { public void onClick(View v) {
            LlamaEngine.Cfg d = new LlamaEngine.Cfg();
            CFG.ctx=d.ctx; CFG.threads=d.threads; CFG.batch=d.batch; CFG.gpuLayers=d.gpuLayers;
            CFG.maxTokens=d.maxTokens; CFG.temp=d.temp; CFG.topP=d.topP; CFG.topK=d.topK;
            CFG.minP=d.minP; CFG.seed=d.seed; CFG.system=d.system; CFG.person=d.person;
            toast("已恢复默认"); showPage();
        }}));
        tvCfg = cardText("ctx=" + CFG.ctx + "　线程=" + CFG.threads + "　batch=" + CFG.batch
            + "\ntemp=" + CFG.temp + "　top-p=" + CFG.topP + "　top-k=" + CFG.topK
            + "　min-p=" + CFG.minP + "　最大=" + CFG.maxTokens + " token");
    }
    private void pickPreset() {
        final Object[][] p = Catalog.PRESETS;
        String[] n = new String[p.length];
        for (int i=0;i<p.length;i++) n[i]=p[i][0] + "  ctx" + p[i][1] + " / " + p[i][2] + "线程 / temp" + p[i][5];
        new AlertDialog.Builder(this).setTitle("参数预设").setItems(n,
            new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                Object[] a = p[w];
                CFG.ctx=(Integer)a[1]; CFG.threads=Math.min((Integer)a[2],Runtime.getRuntime().availableProcessors());
                CFG.batch=(Integer)a[3]; CFG.maxTokens=(Integer)a[4]; CFG.temp=(Float)a[5];
                CFG.topP=(Float)a[6]; CFG.topK=(Integer)a[7]; CFG.minP=(Float)a[8];
                toast("已套用：" + a[0]); showPage();
            }}).show();
    }
    private int i(EditText e, int d) { try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return d; } }
    private float f(EditText e, float d) { try { return Float.parseFloat(e.getText().toString().trim()); } catch (Exception x) { return d; } }

    // ---------------- 4 工具箱 ----------------
    private void pageTools() {
        cardTitle("工具箱");
        cardText("在线搜索 HuggingFace 上任意 GGUF 模型仓库（不限于内置 22 款），搜到即可浏览其真实文件并下载。");
        etSearch = input("搜索关键词，如 Qwen3 / gemma / DeepSeek", "Qwen3 GGUF", InputType.TYPE_CLASS_TEXT);
        content.addView(button("搜索更多大模型", new View.OnClickListener() { public void onClick(View v) { search(); }}));
        tvTool = cardText("搜索结果会显示在这里，点条目自动填入仓库并跳到模型中心浏览。");
        cardTitle("其他工具");
        content.addView(button("查看本机 GGUF 元数据", new View.OnClickListener() {
            public void onClick(View v) { pickInfo(Downloader.local(MainActivity.this)); }
        }));
        content.addView(button("导入本地 .gguf 文件", new View.OnClickListener() { public void onClick(View v) { importModel(); }}));
        content.addView(button("复制服务日志", new View.OnClickListener() {
            public void onClick(View v) { copy("服务日志", AiService.accessLog.toString()); }
        }));
        content.addView(button("清空服务日志显示", new View.OnClickListener() {
            public void onClick(View v) { AiService.accessLog.setLength(0); toast("已清空"); }
        }));
        content.addView(button("复制当前引擎信息", new View.OnClickListener() {
            public void onClick(View v) { copy("引擎信息", LlamaEngine.info()); }
        }));
        cardText("引擎信息：\n" + LlamaEngine.info());
    }
    private void search() {
        final String q = etSearch.getText().toString().trim();
        if (q.length()==0) { toast("填关键词"); return; }
        tvTool.setText("正在搜索 " + q + "…");
        new Thread(new Runnable() { public void run() {
            final List<String> r = Downloader.searchModels(q, 30);
            runOnUiThread(new Runnable() { public void run() {
                if (r.isEmpty()) { tvTool.setText("没搜到结果。换个关键词，或直接用模型中心的仓库浏览。"); return; }
                tvTool.setText("搜到 " + r.size() + " 个仓库，点条目跳到浏览：");
                int base = content.indexOfChild(tvTool) + 1;
                for (int i=0;i<r.size() && i<30;i++) {
                    final String id = r.get(i);
                    Button b = button("· " + id, new View.OnClickListener() { public void onClick(View v) {
                        page=1; showPage(); etRepo.setText(id); listRepo();
                    }});
                    b.setTextSize(11); content.addView(b, base+i);
                }
            }});
        }}).start();
    }

    // ---------------- 5 本地服务 ----------------
    private void pageService() {
        cardTitle("本地 API 服务（手机当运行端）");
        cardText("前台常驻 OpenAI 兼容接口，由内置引擎回答。局域网内电脑 / NAS / 另一台手机可直接调用：\n"
            + "GET  /v1/models　" + Catalog.PICK.length + " 款可下载模型\nGET  /v1/projects　14 项目资料\n"
            + "GET  /v1/engine/status　引擎/请求统计\nPOST /v1/chat/completions　对话（支持 stream=true、多轮 messages）\n"
            + "POST /v1/completions　原始 prompt 补全\nGET  /　中文说明页　OPTIONS 跨域预检\n"
            + "已处理 " + AiService.requestCount + " 请求，生成 " + AiService.tokenCount + " token");
        etPort = input("端口", String.valueOf(AiService.port), InputType.TYPE_CLASS_NUMBER);
        etKey = input("访问令牌（可留空）", AiService.serviceKey, InputType.TYPE_CLASS_TEXT);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(button("启动服务", new View.OnClickListener() { public void onClick(View v) { startSvc(); }}),
            new LinearLayout.LayoutParams(0, dp(46), 1f));
        row.addView(button("停止服务", new View.OnClickListener() { public void onClick(View v) {
            stopService(new Intent(MainActivity.this, AiService.class)); AiService.running=false;
            toast("服务已停止"); refreshStatus();
        }}), new LinearLayout.LayoutParams(0, dp(46), 1f));
        content.addView(row);
        content.addView(button("复制接口地址", new View.OnClickListener() { public void onClick(View v) {
            String p = etPort.getText().toString().trim(); if (p.length()==0) p="8080";
            copy("接口地址", "http://127.0.0.1:" + p + "/v1/chat/completions（局域网把 127.0.0.1 换成手机 IP，见下方日志）");
        }}));
        content.addView(button("复制 curl 调用示例", new View.OnClickListener() {
            public void onClick(View v) {
                String p = etPort.getText().toString().trim(); if (p.length()==0) p="8080";
                copy("curl 示例", "curl -s http://127.0.0.1:" + p + "/v1/chat/completions -H 'Content-Type: application/json' "
                    + "-d '{\"messages\":[{\"role\":\"user\",\"content\":\"你好，自我介绍\"}],\"stream\":false}'");
            }
        }));
        tvLog = cardText("服务日志：\n" + (AiService.lastLog.length()>0 ? AiService.lastLog : "尚无日志"));
    }
    private void startSvc() {
        String p = etPort.getText().toString().trim(); if (p.length()==0) p="8080";
        int port; try { port=Integer.parseInt(p); } catch (Exception e) { toast("端口无效"); return; }
        if (port<1024 || port>65535) { toast("端口需 1024–65535"); return; }
        AiService.port=port; AiService.serviceKey=etKey.getText().toString().trim();
        Intent in = new Intent(this, AiService.class); in.putExtra("port", port); in.putExtra("key", AiService.serviceKey);
        if (Build.VERSION.SDK_INT>=26) startForegroundService(in); else startService(in);
        toast("已启动 :" + port); refreshStatus();
    }

    // ---------------- 6 跑分设备 ----------------
    private void pageBench() {
        cardTitle("设备信息");
        ActivityManager am = (ActivityManager)getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
        cardText("Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）\n"
            + Build.MANUFACTURER + " " + Build.MODEL + "\n架构 " + join(Build.SUPPORTED_ABIS)
            + "　核心 " + Runtime.getRuntime().availableProcessors() + "\n可用内存 "
            + (mi.availMem/1048576) + " MB / 总 " + (mi.totalMem/1048576) + " MB");
        cardTitle("引擎信息"); cardText(LlamaEngine.info());
        cardTitle("性能跑分");
        cardText("用当前模型跑固定提示词，测 prefill 与 decode 速度（tok/s），自动记录历史并对比上次。");
        content.addView(button("跑 64 token", new View.OnClickListener() { public void onClick(View v) { bench(64); }}));
        content.addView(button("跑 128 token", new View.OnClickListener() { public void onClick(View v) { bench(128); }}));
        content.addView(button("跑 256 token", new View.OnClickListener() { public void onClick(View v) { bench(256); }}));
        content.addView(button("清空跑分历史", new View.OnClickListener() { public void onClick(View v) {
            pref.edit().remove("bench").apply(); toast("已清空"); showPage();
        }}));
        tvBench = cardText("尚未跑分");
        String h = pref.getString("bench", "");
        if (h.length()>0) cardText("历史成绩（新→旧）：\n" + h);
    }
    private void bench(final int n) {
        if (!LlamaEngine.loaded) { toast("先加载模型"); page=1; showPage(); return; }
        tvBench.setText("跑分中…");
        new Thread(new Runnable() { public void run() {
            LlamaEngine.Cfg c = new LlamaEngine.Cfg();
            c.ctx=CFG.ctx; c.threads=CFG.threads; c.batch=CFG.batch; c.maxTokens=n;
            final LlamaEngine.Stat s = LlamaEngine.generate("请用中文简要介绍端侧大模型推理。", c, null);
            runOnUiThread(new Runnable() { public void run() {
                String line = String.format(Locale.CHINA,"%.2f",s.tokPerSec) + " tok/s　"
                    + new File(LlamaEngine.loadedPath).getName() + "　" + s.tokens + " tok　prefill "
                    + s.prefillMs + "ms　" + new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date());
                String old = pref.getString("bench", "");
                String first = old.isEmpty() ? "" : old.split("\n")[0];
                String cmp = "";
                try {
                    if (first.length()>0) {
                        double prev = Double.parseDouble(first.split(" ")[0]);
                        if (prev > 0) cmp = "\n对比上次：" + String.format(Locale.CHINA, "%+.1f%%", (s.tokPerSec-prev)*100/prev);
                    }
                } catch (Exception ignored) {}
                tvBench.setText("生成 " + s.tokens + " token\n预填充 " + s.prefillMs + " ms\n解码 " + s.decodeMs
                    + " ms\n解码速度 " + String.format(Locale.CHINA,"%.2f",s.tokPerSec) + " tok/s\n结果：" + s.why + cmp);
                pref.edit().putString("bench", line + (old.isEmpty() ? "" : "\n" + old)).apply();
            }});
        }}).start();
    }

    // ---------------- 7 项目资料 ----------------
    private void pageProjects() {
        cardTitle("整合的 " + Projects.ALL.length + " 个项目能力来源");
        cardText("以自包含方式实现核心能力：llama.cpp 推理、GGUF 下载与管理、流式对话、角色卡、采样参数、跑分、OpenAI 兼容本地服务、多格式资料库。点卡片复制仓库地址。");
        for (final Projects.Item it : Projects.ALL) {
            TextView t = cardText(Projects.card(it));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { copy(it.name, it.url); }});
        }
    }

    // ---------------- 8 设置 ----------------
    private void pageSettings() {
        cardTitle("下载与加载设置");
        final CheckBox cbWifi = new CheckBox(this); cbWifi.setText("仅 WiFi 下载大模型");
        cbWifi.setChecked(Downloader.wifiOnly); cbWifi.setTextColor(txt()); content.addView(cbWifi);
        final CheckBox cbVerify = new CheckBox(this); cbVerify.setText("下载后校验 GGUF 文件头（防 404 页面）");
        cbVerify.setChecked(Downloader.verify); cbVerify.setTextColor(txt()); content.addView(cbVerify);
        final CheckBox cbAuto = new CheckBox(this); cbAuto.setText("启动时自动加载上次模型");
        cbAuto.setChecked(pref.getBoolean("autoLoad", false)); cbAuto.setTextColor(txt()); content.addView(cbAuto);
        content.addView(button("保存设置", new View.OnClickListener() { public void onClick(View v) {
            Downloader.wifiOnly=cbWifi.isChecked(); Downloader.verify=cbVerify.isChecked();
            pref.edit().putBoolean("wifiOnly", Downloader.wifiOnly)
                .putBoolean("verify", Downloader.verify).putBoolean("autoLoad", cbAuto.isChecked()).apply();
            toast("设置已保存");
        }}));
        cardTitle("界面外观");
        String[] th = { "深蓝（默认）", "纯黑 AMOLED", "浅色" };
        content.addView(button("切换主题：当前 " + th[theme], new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("选择主题").setItems(th,
                    new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                        theme=w; pref.edit().putInt("theme", theme).apply(); recreate();
                    }}).show();
            }
        }));
        cardTitle("关于与帮助");
        cardText("端侧 AI 中枢 v3.0\n"
            + "内置 llama.cpp 原生引擎（arm64-v8a，CPU/NEON/DotProd），纯 Java + C，零第三方库。\n\n"
            + "三步上手：\n① 模型中心下载一款 GGUF（建议 WiFi，先从 0.5B 试起）\n"
            + "② 下完点加载 → 回对话页直接聊，飞行模式也能用\n③ 想给别的设备供算力，去本地服务页启动并复制地址\n\n"
            + "内存参考：2–4GB 用 270M/0.5B/0.6B；6GB 用 1.5B 级；8GB 用 3B 级；12GB+ 再试 7B/8B。\n"
            + "模型权重不打包进 APK（数百 MB 到数 GB），由应用内下载器获取。\n"
            + "14 个来源项目技术栈与许可证不同（AGPL/EUPL/非商业等），本 APK 是能力整合的独立实现，不内嵌它们的二进制。");
        content.addView(button("复制 GitHub 仓库地址", new View.OnClickListener() {
            public void onClick(View v) { copy("仓库", "https://github.com/lyu323/edge-ai-hub"); }
        }));
    }

    // ---------------- UI 工具 ----------------
    private int dp(int v) { return (int)(v*getResources().getDisplayMetrics().density); }
    private void cardTitle(String s) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(accent());
        t.setTextSize(16); t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(14), 0, dp(5)); content.addView(t);
    }
    private TextView cardText(String s) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(txt()); t.setTextSize(13);
        t.setLineSpacing(dp(4), 1f); t.setBackgroundColor(cardBg());
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6)); t.setLayoutParams(lp);
        content.addView(t); return t;
    }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13); b.setBackgroundColor(btnBg()); b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        lp.setMargins(0, dp(5), 0, dp(5)); b.setLayoutParams(lp); return b;
    }
    private EditText input(String hint, String val, int type) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(0xFF7A8BA6);
        e.setText(val); e.setTextColor(txt()); e.setBackgroundColor(cardBg());
        e.setInputType(type); e.setPadding(dp(12), dp(10), dp(12), dp(10)); e.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5)); e.setLayoutParams(lp);
        content.addView(e); return e;
    }
    private void copy(String label, String s) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText(label, s)); toast("已复制：" + label);
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (String s:a) { if (b.length()>0) b.append(", "); b.append(s); }
        return b.toString();
    }
}
