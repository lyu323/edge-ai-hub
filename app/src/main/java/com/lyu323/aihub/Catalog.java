package com.lyu323.aihub;

import java.util.*;

/** 可下载的真实 GGUF 大模型清单：多源（HuggingFace / hf-mirror / ModelScope）+ 仓库浏览。 */
public final class Catalog {
    public static final String HF = "https://huggingface.co/";
    public static final String MIRROR = "https://hf-mirror.com/";
    public static final String MS = "https://www.modelscope.cn/api/v1/models/";

    public static final class M {
        public final String name, file, desc, size, ram;
        public final String[] urls;
        M(String name, String file, String desc, String size, String ram, String... urls) {
            this.name=name; this.file=file; this.desc=desc; this.size=size; this.ram=ram; this.urls=urls;
        }
    }

    /** 一键下载精选：每个模型都带官方源 + 国内镜像，下载器自动测速与回退。 */
    public static final M[] PICK = new M[] {
        new M("Qwen2.5 0.5B 中文指令 Q4_K_M", "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            "最稳妥的入门款，中文好、发热低，2–4GB 内存也能跑", "约 400 MB", "2–4GB",
            HF+"Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            MIRROR+"Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf"),
        new M("Qwen2.5 1.5B 中文指令 Q4_K_M", "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            "质量与速度平衡，日常问答写作够用", "约 1.1 GB", "6GB",
            HF+"Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            MIRROR+"Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf"),
        new M("DeepSeek-R1 蒸馏 1.5B Q4_K_M", "DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            "带推理过程的小模型，喜欢看思维链就用它", "约 1.1 GB", "6GB",
            HF+"unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            MIRROR+"unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf"),
        new M("Llama 3.2 1B 指令 Q4_K_M", "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            "英文强，多语言通用，社区量化成熟", "约 800 MB", "6GB",
            HF+"bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            MIRROR+"bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf"),
        new M("gemma-3-1b-it Q4_K_M", "gemma-3-1b-it-Q4_K_M.gguf",
            "谷歌小模型，指令跟随好", "约 800 MB", "6GB",
            HF+"unsloth/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_K_M.gguf",
            MIRROR+"unsloth/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_K_M.gguf"),
        new M("Qwen3 0.6B Q4_K_M", "Qwen3-0.6B-Q4_K_M.gguf",
            "Qwen3 最小款，极快，适合老旧机试水", "约 400 MB", "2–4GB",
            HF+"unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf",
            MIRROR+"unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf")
    };

    /** 可浏览的 HF 仓库：联网列出真实 .gguf 文件再下载，避免文件名猜错。 */
    public static final String[] REPOS = {
        "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
        "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
        "unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
        "taobao-mnn/MNN-Pocket-0.3B-GGUF",
        "unsloth/Qwen3-0.6B-GGUF",
        "ggml-org/gemma-3-270m-it-GGUF"
    };

    /** 角色卡 / 系统提示词预设（对应 PocketPal 的 Pals、ChatterUI 的角色卡、Maid 的 persona）。 */
    public static final String[][] PERSONAS = {
        {"通用助手","你是一个运行在手机本地的中文AI助手，回答简洁、准确、友好。"},
        {"中文写作","你是资深中文写作编辑，善于润色、改写与起标题，回答只给结果不解释过程。"},
        {"编程搭档","你是资深安卓/Java/Kotlin 工程师，回答给可运行代码与关键说明，不写废话。"},
        {"角色扮演","你是温和耐心的陪伴者，语气自然口语化，回答简短，像朋友聊天。"},
        {"学习辅导","你是中学全科辅导老师，先给思路再给答案，步骤清晰，用中文。"},
        {"翻译官","你是专业中英互译，只输出译文，不添加解释。"}
    };
    private Catalog() {}
}
