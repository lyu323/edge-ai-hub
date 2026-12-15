package com.lyu323.aihub;

import android.content.Context;
import java.io.*;
import java.util.*;

/** 本地知识库：对应 IRIDIS 的 knowledge/ 与 Box 的文档分析，关键词打分检索后拼进系统提示词。 */
public final class Knowledge {
    public static final class Doc { public String name, text; public long time; }
    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "knowledge"); if (!d.exists()) d.mkdirs(); return d;
    }
    public static List<File> files(Context c) {
        List<File> out = new ArrayList<File>();
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) if (f.isFile() && f.getName().endsWith(".txt")) out.add(f);
        Collections.sort(out, new Comparator<File>() {
            public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        return out;
    }
    public static String add(Context c, String name, String text) {
        String safe = name.replaceAll("[^\\w\\u4e00-\\u9fff.-]", "_");
        if (safe.length() == 0) safe = "资料";
        File f = new File(dir(c), safe + "_" + System.currentTimeMillis() + ".txt");
        try { ChatStore.write(f, Security.sanitize(text)); return f.getName(); }
        catch (IOException e) { return ""; }
    }
    public static String read(Context c, File f) {
        try { return ChatStore.read(f); } catch (Exception e) { return ""; }
    }
    /** 简易倒排：按查询词命中次数 + 覆盖率打分，返回最相关的若干片段。 */
    public static List<String> search(Context c, String q, int maxFrag) {
        List<String> out = new ArrayList<String>();
        Set<String> terms = new HashSet<String>();
        for (String t : q.split("[\\s，。！？、,.!?;；:：]+")) {
            String s = t.trim();
            if (s.length() >= 2) terms.add(s);
            else if (s.length() == 1 && s.charAt(0) > 0x4e00) terms.add(s);
        }
        if (terms.isEmpty()) return out;
        List<int[]> scored = new ArrayList<int[]>();   // {fileIdx, score}
        final List<File> fs = files(c);
        final List<String> texts = new ArrayList<String>();
        for (File f : fs) texts.add(read(c, f));
        for (int i = 0; i < texts.size(); i++) {
            String t = texts.get(i); int sc = 0;
            for (String k : terms) {
                int n = 0, p = 0;
                while ((p = t.indexOf(k, p)) >= 0) { n++; p += k.length(); }
                sc += Math.min(n, 8);
            }
            if (sc > 0) scored.add(new int[]{ i, sc });
        }
        Collections.sort(scored, new Comparator<int[]>() {
            public int compare(int[] a, int[] b) { return b[1] - a[1]; }
        });
        for (int[] e : scored) {
            if (out.size() >= maxFrag) break;
            String t = texts.get(e[0]);
            int best = -1, bestSc = 0;
            for (int p = 0; p + 220 < Math.max(221, t.length()); p += 120) {
                String seg = t.substring(p, Math.min(t.length(), p + 220));
                int s = 0; for (String k : terms) if (seg.contains(k)) s++;
                if (s > bestSc) { bestSc = s; best = p; }
            }
            if (best < 0) best = 0;
            out.add("［" + fs.get(e[0]).getName() + "］\n"
                + t.substring(best, Math.min(t.length(), best + 220)));
        }
        return out;
    }
    /** 拼进系统提示词的参考段。 */
    public static String context(Context c, String q) {
        List<String> r = search(c, q, 3);
        if (r.isEmpty()) return "";
        StringBuilder b = new StringBuilder("\n\n【本机知识库参考，回答时优先依据】\n");
        for (String s : r) b.append("---\n").append(s).append('\n');
        return b.toString();
    }
    private Knowledge() {}
}
