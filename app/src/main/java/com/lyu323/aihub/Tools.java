package com.lyu323.aihub;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import java.io.File;
import java.util.*;

/** 本地工具调用框架：对应 IRIDIS 的 8 步智能体 / Gallery 的 Agent Skills / MLC 的 OpenAI tool 契约。 */
public final class Tools {
    public interface Runner { String run(Context c, String args); }

    public static final class T {
        public final String name, desc, schema; public final Runner r;
        T(String n, String d, String s, Runner x) { name=n; desc=d; schema=s; r=x; }
    }

    public static final List<T> ALL = new ArrayList<T>();
    static {
        ALL.add(new T("calc", "四则运算计算器", "{\"name\":\"calc\",\"args\":\"1+2*3\"}", new Runner() {
            public String run(Context c, String a) { return calc(a); }
        }));
        ALL.add(new T("time", "当前日期与时间", "{\"name\":\"time\",\"args\":\"\"}", new Runner() {
            public String run(Context c, String a) {
                return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss E", Locale.CHINA).format(new Date());
            }
        }));
        ALL.add(new T("device", "设备与内存状态", "{\"name\":\"device\",\"args\":\"\"}", new Runner() {
            public String run(Context c, String a) {
                ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
                return Build.MANUFACTURER + " " + Build.MODEL + " / Android " + Build.VERSION.RELEASE
                    + " / " + Arrays.toString(Build.SUPPORTED_ABIS) + " / "
                    + Runtime.getRuntime().availableProcessors() + " 核 / 可用内存 "
                    + (mi.availMem/1048576) + "MB";
            }
        }));
        ALL.add(new T("models", "本机 GGUF 模型列表", "{\"name\":\"models\",\"args\":\"\"}", new Runner() {
            public String run(Context c, String a) {
                List<File> fs = Downloader.local(c);
                if (fs.isEmpty()) return "本机没有 GGUF 模型";
                StringBuilder b = new StringBuilder();
                for (File f : fs) b.append(f.getName()).append(" ").append(Downloader.fmt(f.length())).append('\n');
                return b.toString();
            }
        }));
        ALL.add(new T("gguf", "GGUF 元数据（args 填文件名关键字）", "{\"name\":\"gguf\",\"args\":\"qwen\"}", new Runner() {
            public String run(Context c, String a) {
                for (File f : Downloader.local(c))
                    if (a.length()==0 || f.getName().toLowerCase(Locale.ROOT).contains(a.toLowerCase(Locale.ROOT)))
                        return GgufInfo.read(f);
                return "没有匹配的模型文件";
            }
        }));
        ALL.add(new T("knowledge", "本地知识库检索", "{\"name\":\"knowledge\",\"args\":\"关键词\"}", new Runner() {
            public String run(Context c, String a) {
                List<String> r = Knowledge.search(c, a, 3);
                return r.isEmpty() ? "知识库没有相关内容" : join(r, "\n---\n");
            }
        }));
        ALL.add(new T("engine", "当前推理引擎状态", "{\"name\":\"engine\",\"args\":\"\"}", new Runner() {
            public String run(Context c, String a) {
                return LlamaEngine.info() + "\n已加载：" + (LlamaEngine.loaded ? new File(LlamaEngine.loadedPath).getName() : "无");
            }
        }));
        ALL.add(new T("api", "本地 API 服务统计", "{\"name\":\"api\",\"args\":\"\"}", new Runner() {
            public String run(Context c, String a) {
                return "运行=" + AiService.running + " 端口=" + AiService.port
                    + " 请求=" + AiService.requestCount + " 生成token=" + AiService.tokenCount;
            }
        }));
        ALL.add(new T("sources", "收录项目档案检索", "{\"name\":\"sources\",\"args\":\"IRIDIS\"}", new Runner() {
            public String run(Context c, String a) {
                StringBuilder b = new StringBuilder();
                for (Sources.S s : Sources.ALL)
                    if (a.length()==0 || s.name.toLowerCase(Locale.ROOT).contains(a.toLowerCase(Locale.ROOT)))
                        b.append(s.name).append(" | ").append(s.repo).append(" | ").append(s.license).append('\n');
                return b.length()==0 ? "没有匹配项目" : b.toString();
            }
        }));
    }

    public static T find(String n) {
        for (T t : ALL) if (t.name.equals(n)) return t;
        return null;
    }
    public static String execute(Context c, String name, String args) {
        T t = find(name);
        if (t == null) return "未知工具：" + name + "。可用：" + names();
        try { return t.r.run(c, args == null ? "" : args); }
        catch (Exception e) { return "工具执行失败：" + e.getClass().getSimpleName(); }
    }
    public static String names() {
        StringBuilder b = new StringBuilder();
        for (T t : ALL) { if (b.length()>0) b.append(", "); b.append(t.name); }
        return b.toString();
    }
    /** OpenAI tools 数组的 JSON，供 /v1/chat/completions 的 tools 字段对外声明。 */
    public static String schemaJson() {
        StringBuilder b = new StringBuilder("[");
        for (int i=0;i<ALL.size();i++) {
            if (i>0) b.append(',');
            T t = ALL.get(i);
            b.append("{\"type\":\"function\",\"function\":{\"name\":").append(Router.json(t.name))
             .append(",\"description\":").append(Router.json(t.desc))
             .append(",\"parameters\":{\"type\":\"object\",\"properties\":{\"args\":{\"type\":\"string\"}}}}}");
        }
        return b.append(']').toString();
    }
    /** 解析生成文本里的 <tool>{...}</tool> 标记并执行，返回追加的结果段。 */
    public static String resolve(Context c, String text) {
        StringBuilder b = new StringBuilder();
        int p = 0;
        while (true) {
            int s = text.indexOf("<tool>", p);
            if (s < 0) break;
            int e = text.indexOf("</tool>", s);
            if (e < 0) break;
            String body = text.substring(s + 6, e).trim();
            String n = field(body, "name"), a = field(body, "args");
            b.append("\n\n🔧 工具 ").append(n).append("(").append(a).append(")：\n")
             .append(execute(c, n, a)).append('\n');
            p = e + 7;
        }
        return b.toString();
    }
    public static String field(String json, String key) {
        int i = json.indexOf("\"" + key + "\"");
        if (i < 0) return "";
        int q = json.indexOf('"', i + key.length() + 2);
        if (q < 0) return "";
        StringBuilder b = new StringBuilder();
        for (int j = q + 1; j < json.length(); j++) {
            char c = json.charAt(j);
            if (c == '\\' && j+1 < json.length()) { b.append(c).append(json.charAt(++j)); continue; }
            if (c == '"') break;
            b.append(c);
        }
        return Router.unescape(b.toString());
    }
    public static String toolInstruction() {
        return "\n\n【可用工具】需要查资料/算数/看设备时，输出 <tool>{\"name\":\"工具名\",\"args\":\"参数\"}</tool>，"
            + "系统会自动执行并把结果附在回复后。可用工具：" + names() + "。";
    }
    private static String join(List<String> l, String sep) {
        StringBuilder b = new StringBuilder();
        for (String s : l) { if (b.length()>0) b.append(sep); b.append(s); }
        return b.toString();
    }
    /** 极简四则运算（支持 + - * / 与括号，无第三方库）。 */
    static final class CalcParser {
        int i; String t;
        double parse(String x) { t = x; i = 0; return expr(); }
        double expr() { double r = term();
            while (i < t.length() && (t.charAt(i)=='+' || t.charAt(i)=='-')) {
                char o = t.charAt(i++); double b = term(); r = o=='+' ? r+b : r-b; }
            return r; }
        double term() { double r = fac();
            while (i < t.length() && (t.charAt(i)=='*' || t.charAt(i)=='/')) {
                char o = t.charAt(i++); double b = fac(); r = o=='*' ? r*b : r/b; }
            return r; }
        double fac() {
            if (i < t.length() && t.charAt(i)=='(') {
                i++; double r = expr();
                if (i < t.length() && t.charAt(i)==')') i++;
                return r;
            }
            int st = i;
            while (i < t.length() && ((t.charAt(i)>='0' && t.charAt(i)<='9') || t.charAt(i)=='.')) i++;
            if (st == i) return 0;
            return Double.parseDouble(t.substring(st, i));
        }
    }
    public static String calc(String s) {
        try {
            s = s.replaceAll("\\s+", "");
            if (!s.matches("[0-9.+\\-*/()]+")) return "表达式含不支持的字符";
            return String.format(Locale.CHINA, "%.6g", new CalcParser().parse(s));
        } catch (Exception e) { return "计算失败：" + s; }
    }
    private Tools() {}
}
