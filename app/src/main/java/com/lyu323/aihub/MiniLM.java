package com.lyu323.aihub;

import java.util.*;

/** 内置微型中文字符级 n-gram 语言模型：真实自回归逐字生成，用于无上游引擎时的离线演示。
 *  明确说明：这不是大语言模型，真正的 GGUF/.litertlm/MNN 大模型由引擎路由调用。 */
public final class MiniLM {
    private static final String CORPUS =
        "端侧大模型把推理过程放在手机本地完成，提示词和回复都不离开设备，飞行模式也能继续对话。" +
        "llama.cpp 是最常用的本地推理引擎，读取 GGUF 量化权重，在 CPU 上用 SIMD 与量化矩阵乘加速。" +
        "量化格式里 Q4_K_M 通常是质量与速度的平衡点，Q8_0 更准但更占内存，INT4 适合小内存手机。" +
        "MNN 引擎由阿里开源，针对移动 ARM 做了深度优化，支持 CPU、OpenCL、Vulkan 与 NPU 后端。" +
        "LiteRT-LM 是谷歌的端侧编排层，模型打包成单个 litertlm 文件，内含权重、分词器与量化信息。" +
        "手机内存是硬门槛，六到八GB 内存建议跑零点三B到一点五B的量化小模型，十二GB 以上再考虑四B级。" +
        "模型体积与峰值内存不只取决于参数量，还受词表规模、上下文长度和 KV 缓存影响。" +
        "上下文越长，KV 缓存占用越大，量化 KV 缓存可以减半但可能影响质量。" +
        "GPU 后端在 Adreno 与 Mali 上表现不同，Vulkan 卸载整模型有时反而比 CPU 慢，建议实测。" +
        "投机解码用小草稿模型先预测多个 token，再由主模型一次性验证，可显著提升解码速度。" +
        "把手机变成运行端时，前台服务常驻并开放局域网接口，电脑与 NAS 就能像调用云端一样调用本地模型。" +
        "OpenAI 兼容接口包含模型列表与流式对话补全，现有应用不用改代码就能接入。" +
        "本地服务要设置监听范围、客户端白名单与令牌校验，避免同一 WiFi 下被别人蹭算力。" +
        "模型下载建议连 WiFi 一次完成，之后断开网络也能正常加载与推理。" +
        "不同客户端只认自家格式：GGUF 走 llama.cpp，litertlm 走 LiteRT-LM，MNN 目录走 MNN 引擎。" +
        "多引擎整合的思路是把格式识别、后端路由与接口协议放在统一控制台里，用户不必反复换应用。" +
        "推理速度用每秒生成 token 数衡量，首 token 延迟取决于 prefill 阶段处理提示词的长度。" +
        "长时间高负载会让手机发热并触发温控降频，稳定性测试要看峰值下降幅度。" +
        "角色卡与系统提示词可以保存在本地，会话记录导出成 JSON 便于备份与迁移。" +
        "语音输入用端侧 Whisper 转写，语音合成用端侧神经声码器，整条链路都不需要联网。" +
        "工具调用让模型在对话循环里使用计算器、时间、网页读取，约束解码保证输出结构可解析。" +
        "决策模型不生成文本，而是对给定选项返回概率，适合分类、路由与内容审核。" +
        "MoE 模型通过自适应流式加载，可以让比内存更大的模型在手机上运行，只把活跃专家调进内存。" +
        "旧手机改成常驻推理节点是个好玩法：装一个本地服务器应用，插电放着，全家设备共用。" +
        "开源许可证要留意，AGPL 与欧盟 EUPL 有传染性，非商业许可不能拿去商用分发。" +
        "隐私优先的应用会直接不申请网络权限，用生物识别锁和加密设置保护本地会话。" +
        "本项目把这些思路收进一个中文控制台：模型库、对话、本地服务、引擎路由与全部项目资料。" ;

    private final Map<String, Map<Character, Integer>> tri = new HashMap<String, Map<Character, Integer>>();
    private final Map<Character, Map<Character, Integer>> bi = new HashMap<Character, Map<Character, Integer>>();
    private final List<String> sentences = new ArrayList<String>();
    private final Random rnd = new Random();
    private boolean ready = false;

    public static final class Result {
        public final String text; public final int tokens; public final long ms;
        Result(String t, int n, long m) { text = t; tokens = n; ms = m; }
    }

    public synchronized void init() {
        if (ready) return;
        String s = CORPUS.replaceAll("\\s+", "");
        for (int i = 0; i + 2 < s.length(); i++) {
            char a = s.charAt(i), b = s.charAt(i + 1), c = s.charAt(i + 2);
            Map<Character, Integer> m = tri.get("" + a + b);
            if (m == null) { m = new HashMap<Character, Integer>(); tri.put("" + a + b, m); }
            m.put(c, (m.containsKey(c) ? m.get(c) : 0) + 1);
            Map<Character, Integer> m2 = bi.get(b);
            if (m2 == null) { m2 = new HashMap<Character, Integer>(); bi.put(b, m2); }
            m2.put(c, (m2.containsKey(c) ? m2.get(c) : 0) + 1);
        }
        for (String part : CORPUS.split("[。！？；]")) {
            if (part.trim().length() > 4) sentences.add(part.trim() + "。");
        }
        ready = true;
    }

    private char sample(Map<Character, Integer> m, char prev, Map<Character, Integer> recent) {
        if (m == null || m.isEmpty()) return '。';
        List<Character> keys = new ArrayList<Character>(m.keySet());
        double[] w = new double[keys.size()];
        double sum = 0;
        for (int i = 0; i < keys.size(); i++) {
            char c = keys.get(i);
            double v = m.get(c) + 0.35;
            if (c == prev) v *= 0.45;
            Integer r = recent.get(c);
            if (r != null) v /= (1.0 + 0.6 * r);
            if (c == '，' || c == '。') v *= 0.55;
            w[i] = v; sum += v;
        }
        double x = rnd.nextDouble() * sum;
        for (int i = 0; i < w.length; i++) { x -= w[i]; if (x <= 0) return keys.get(i); }
        return keys.get(keys.size() - 1);
    }

    /** 检索式起始 + 自回归续写。 */
    public Result generate(String prompt, int maxTokens) {
        init();
        long t0 = System.currentTimeMillis();
        String seed = pickSentence(prompt);
        StringBuilder out = new StringBuilder(seed);
        String ctx = seed.length() >= 2 ? seed.substring(seed.length() - 2) : "模型";
        char prev = ctx.length() > 0 ? ctx.charAt(ctx.length() - 1) : '型';
        Map<Character, Integer> recent = new HashMap<Character, Integer>();
        int n = 0;
        for (int i = 0; i < maxTokens; i++) {
            Map<Character, Integer> m = tri.get(ctx);
            if (m == null || m.isEmpty()) m = bi.get(ctx.charAt(ctx.length() - 1));
            char c = sample(m, prev, recent);
            out.append(c); n++;
            recent.put(c, recent.containsKey(c) ? recent.get(c) + 1 : 1);
            ctx = (ctx.length() > 0 ? ctx.substring(1) : "") + c;
            prev = c;
            if (c == '。' || c == '！' || c == '？') {
                if (n >= 12) break;
            }
        }
        return new Result(out.toString(), n, Math.max(1, System.currentTimeMillis() - t0));
    }

    private String pickSentence(String prompt) {
        Set<Character> q = new HashSet<Character>();
        for (char c : prompt.toCharArray()) if (c > 0x4e00 && c < 0x9fff) q.add(c);
        String best = sentences.isEmpty() ? "端侧大模型把推理过程放在手机本地完成。" : sentences.get(0);
        int bestScore = -1;
        for (String s : sentences) {
            int sc = 0;
            for (char c : s.toCharArray()) if (q.contains(c)) sc++;
            if (sc > bestScore) { bestScore = sc; best = s; }
        }
        return best;
    }
    public int corpusChars() { init(); return CORPUS.length(); }
    public int gramCount() { init(); return tri.size(); }
}
