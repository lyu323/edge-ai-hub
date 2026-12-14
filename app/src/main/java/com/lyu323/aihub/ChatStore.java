package com.lyu323.aihub;

import android.content.Context;
import java.io.*;
import java.util.*;

/** 多会话持久化：JSON 轻量自实现，存到应用私有目录，无需权限。 */
public final class ChatStore {
    public static final class Session {
        public String title;
        public final List<String[]> turns = new ArrayList<String[]>();  // {问, 答}
        public String persona;
        public long time;
    }
    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "chats"); if (!d.exists()) d.mkdirs(); return d;
    }
    public static List<File> list(Context c) {
        List<File> out = new ArrayList<File>();
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f:fs) if (f.getName().endsWith(".json")) out.add(f);
        Collections.sort(out, new Comparator<File>() {
            public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        return out;
    }
    public static Session create(String title, String persona) {
        Session s = new Session(); s.title = title; s.persona = persona; s.time = System.currentTimeMillis();
        return s;
    }
    public static String save(Context c, Session s) {
        String fn = "chat_" + s.time + ".json";
        StringBuilder b = new StringBuilder("{\"title\":").append(q(s.title))
            .append(",\"persona\":").append(q(s.persona))
            .append(",\"time\":").append(s.time).append(",\"turns\":[");
        for (int i=0;i<s.turns.size();i++) {
            if (i>0) b.append(',');
            b.append("{\"q\":").append(q(s.turns.get(i)[0]))
             .append(",\"a\":").append(q(s.turns.get(i)[1])).append('}');
        }
        b.append("]}");
        try { write(new File(dir(c), fn), b.toString()); } catch (IOException e) { return ""; }
        return fn;
    }
    public static Session load(File f) {
        try {
            String s = read(f);
            Session t = new Session();
            java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\"title\":\"((?:\\\\.|[^\"\\\\])*)\"").matcher(s);
            if (m.find()) t.title = unesc(m.group(1)); else t.title = f.getName();
            m = java.util.regex.Pattern.compile("\"persona\":\"((?:\\\\.|[^\"\\\\])*)\"").matcher(s);
            if (m.find()) t.persona = unesc(m.group(1));
            m = java.util.regex.Pattern.compile("\"time\":(\\d+)").matcher(s);
            if (m.find()) t.time = Long.parseLong(m.group(1)); else t.time = f.lastModified();
            java.util.regex.Matcher tm = java.util.regex.Pattern
                .compile("\\{\"q\":\"((?:\\\\.|[^\"\\\\])*)\",\"a\":\"((?:\\\\.|[^\"\\\\])*)\"\\}").matcher(s);
            while (tm.find()) t.turns.add(new String[]{ unesc(tm.group(1)), unesc(tm.group(2)) });
            return t;
        } catch (Exception e) { return null; }
    }
    public static String toTxt(Session s) {
        StringBuilder b = new StringBuilder("端侧AI中枢 · 会话记录\n标题：").append(s.title).append('\n')
            .append("角色：").append(s.persona == null ? "" : s.persona).append("\n\n");
        int i = 1;
        for (String[] t : s.turns) {
            b.append("【").append(i++).append(" 问】\n").append(t[0])
             .append("\n\n【答】\n").append(t[1]).append("\n\n");
        }
        return b.toString();
    }
    public static String toJson(Session s) {
        StringBuilder b = new StringBuilder("{\"title\":").append(q(s.title)).append(",\"turns\":[");
        for (int i=0;i<s.turns.size();i++) {
            if (i>0) b.append(',');
            b.append("{\"q\":").append(q(s.turns.get(i)[0]))
             .append(",\"a\":").append(q(s.turns.get(i)[1])).append('}');
        }
        return b.append("]}").toString();
    }
    static String q(String s) {
        if (s == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int)c)); else b.append(c);
            }
        }
        return b.append('"').toString();
    }
    static String unesc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i=0;i<s.length();i++) {
            char c = s.charAt(i);
            if (c=='\\' && i+1<s.length()) {
                char n = s.charAt(++i);
                switch (n) { case 'n': b.append('\n'); break; case 'r': b.append('\r'); break;
                    case 't': b.append('\t'); break; case '\\': b.append('\\'); break;
                    case '"': b.append('"'); break; default: b.append(n); }
            } else b.append(c);
        }
        return b.toString();
    }
    static void write(File f, String s) throws IOException {
        OutputStream o = new FileOutputStream(f); o.write(s.getBytes("UTF-8")); o.close();
    }
    static String read(File f) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        InputStream in = new FileInputStream(f); byte[] buf = new byte[8192]; int n;
        while ((n=in.read(buf))>0) b.write(buf,0,n);
        in.close(); return new String(b.toByteArray(), "UTF-8");
    }
    private ChatStore() {}
}
