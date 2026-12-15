package com.lyu323.aihub;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.security.MessageDigest;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.util.*;

/** 对应 Box 的安全架构：PIN 锁、AES 加解密、防截屏开关、提示词净化。 */
public final class Security {
    private static final String P = "aihub_sec";
    public static volatile boolean locked = false;
    public static volatile boolean secureFlag = false;

    public static SharedPreferences p(Context c) { return c.getSharedPreferences(P, Context.MODE_PRIVATE); }
    public static String pinHash(Context c) { return p(c).getString("pin", ""); }
    public static boolean hasPin(Context c) { return pinHash(c).length() > 0; }

    public static String hash(String s) {
        try {
            MessageDigest m = MessageDigest.getInstance("SHA-256");
            byte[] d = m.digest(("aihub$" + s).getBytes("UTF-8"));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x & 0xff));
            return b.toString();
        } catch (Exception e) { return ""; }
    }
    public static void setPin(Context c, String pin) {
        p(c).edit().putString("pin", pin == null || pin.length()==0 ? "" : hash(pin)).apply();
    }
    public static boolean checkPin(Context c, String pin) {
        String h = pinHash(c);
        return h.length() > 0 && h.equals(hash(pin));
    }

    /** 用 PIN 派生 AES 密钥，加密/解密会话与知识库文本。 */
    private static SecretKeySpec key(String pin) throws Exception {
        MessageDigest m = MessageDigest.getInstance("SHA-256");
        return new SecretKeySpec(m.digest(("AiHubKey$" + pin).getBytes("UTF-8")), "AES");
    }
    public static String encrypt(String plain, String pin) {
        try {
            Cipher c = Cipher.getInstance("AES/ECB/PKCS5Padding");
            c.init(Cipher.ENCRYPT_MODE, key(pin));
            return b64(c.doFinal(plain.getBytes("UTF-8")));
        } catch (Exception e) { return ""; }
    }
    public static String decrypt(String enc, String pin) {
        try {
            Cipher c = Cipher.getInstance("AES/ECB/PKCS5Padding");
            c.init(Cipher.DECRYPT_MODE, key(pin));
            return new String(c.doFinal(unb64(enc)), "UTF-8");
        } catch (Exception e) { return ""; }
    }
    private static String b64(byte[] d) {
        return Base64.getEncoder().encodeToString(d);
    }
    private static byte[] unb64(String s) { return Base64.getDecoder().decode(s); }

    /** 去掉控制字符，防止提示词注入到日志/持久化层（Box 的 SecurityUtils.sanitizePrompt 思路）。 */
    public static String sanitize(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '\n' || c == '\t' || c >= 0x20) b.append(c);
        }
        return b.toString();
    }
    /** 支付/删除/发送类敏感词提示，对应 IRIDIS 的 GUI Agent 拦截红线。 */
    public static String riskHint(String s) {
        String[] w = { "支付", "转账", "删除", "发送", "安装", "密码", "银行卡" };
        List<String> hit = new ArrayList<String>();
        for (String x : w) if (s.contains(x)) hit.add(x);
        return hit.isEmpty() ? "" : "检测到敏感词：" + hit.toString() + "，执行前请自行确认";
    }
    private Security() {}
}
