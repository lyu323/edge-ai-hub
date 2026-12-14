package com.lyu323.aihub;

import android.os.Environment;
import java.io.File;
import java.util.*;

/** 内置推荐模型清单 + 本机模型文件扫描与格式识别。 */
public final class Models {
    public static final class M {
        public final String name, format, size, ram, engine, source;
        M(String name, String format, String size, String ram, String engine, String source) {
            this.name=name; this.format=format; this.size=size; this.ram=ram;
            this.engine=engine; this.source=source;
        }
    }
    /** 全部引擎格式的推荐模型，中文标注。 */
    public static final M[] RECOMMEND = new M[] {
        new M("MNN-Pocket-0.3B INT4", "MNN", "173 MB", "2–4GB", "MNN-LLM", "taobao-mnn/MNN-Pocket-0.3B-MNN"),
        new M("gemma-3-270m-it Q4_K_M", "GGUF", "约 300 MB", "2–4GB", "llama.cpp", "HuggingFace 搜模型名 + GGUF"),
        new M("MNN-Pocket-0.3B GGUF", "GGUF", "Q4_1 量化", "2–4GB", "llama.cpp", "taobao-mnn/MNN-Pocket-0.3B-GGUF"),
        new M("Qwen3.5 0.8B Q4_K_M", "GGUF", "约 530 MB", "4–6GB", "llama.cpp", "HuggingFace / ModelScope"),
        new M("Qwen2.5 1.5B / DeepSeek-R1 1.5B", ".litertlm", "约 1 GB", "6GB", "LiteRT-LM", "OlliteRT 内置模型列表"),
        new M("gemma-4-E2B-it Q4_K_M", "GGUF", "约 1.3 GB", "6–8GB", "llama.cpp", "HuggingFace 搜模型名 + GGUF"),
        new M("Gemma 4 E2B litertlm", ".litertlm", "2.58 GB", "8GB", "LiteRT-LM", "litert-community/gemma-4-E2B-it-litert-lm"),
        new M("Gemma 4 E4B litertlm", ".litertlm", "3.65 GB", "12GB+", "LiteRT-LM", "litert-community/gemma-4-E4B-it-litert-lm"),
        new M("gemma-4-E4B-it Q4_K_M", "GGUF", "约 2.5 GB", "8GB", "llama.cpp", "HuggingFace 搜模型名 + GGUF"),
        new M("Qwen3.5 / 6 2–4B Q4_K_M", "GGUF", "约 2.5 GB", "12GB+", "llama.cpp", "HuggingFace / ModelScope"),
        new M("大型 MoE GGUF", "GGUF MoE", "大于内存", "8GB+", "BigMoeOnEdge", "自适应流式加载，现货 llama.cpp")
    };

    public static String engineOf(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".litertlm")) return "LiteRT-LM";
        if (n.endsWith(".gguf")) return "llama.cpp";
        if (n.endsWith(".mnn") || n.endsWith(".weight") || n.contains("mnn")) return "MNN-LLM";
        if (n.endsWith(".onnx")) return "ONNX Runtime";
        if (n.endsWith(".bin")) return "GenieX / 自备";
        return "未知格式";
    }

    public static List<String> scanLocal() {
        List<String> out = new ArrayList<String>();
        File root = Environment.getExternalStorageDirectory();
        File[] dirs = new File[] {
            root, new File(root, "Download"), new File(root, "Documents"),
            new File(root, "models"), new File(root, "AI"), new File(root, "gguf")
        };
        for (File d : dirs) walk(d, out, 0);
        return out;
    }
    private static void walk(File f, List<String> out, int depth) {
        if (f == null || !f.exists() || !f.isDirectory() || depth > 2 || out.size() > 200) return;
        File[] fs = f.listFiles();
        if (fs == null) return;
        for (File x : fs) {
            if (x.isFile()) {
                String n = x.getName().toLowerCase(Locale.ROOT);
                if (n.endsWith(".gguf") || n.endsWith(".litertlm") || n.endsWith(".mnn")
                    || n.endsWith(".onnx") || n.endsWith(".bin")) {
                    out.add(x.getAbsolutePath() + "  [" + engineOf(x.getName()) + "]  "
                        + String.format(Locale.CHINA, "%.1f MB", x.length() / 1048576.0));
                }
            } else if (depth < 2 && !x.getName().startsWith(".") && !x.getName().equals("Android")) {
                walk(x, out, depth + 1);
            }
        }
    }
    private Models() {}
}
