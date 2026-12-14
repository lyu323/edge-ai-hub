package com.lyu323.aihub;

/** 大模型下载清单、HF 仓库、搜索源、角色卡、参数预设与提示词模板。 */
public final class Catalog {
    public static final String HF = "https://huggingface.co/";
    public static final String MIRROR = "https://hf-mirror.com/";
    public static final String MS = "https://www.modelscope.cn/models/";
    public static final String HF_API = "https://huggingface.co/api/models";
    public static final String MIRROR_API = "https://hf-mirror.com/api/models";

    public static final class M {
        public final String name, file, repo, desc, size, ram;
        public final String[] urls;
        M(String name, String repo, String file, String desc, String size, String ram) {
            this.name=name; this.repo=repo; this.file=file; this.desc=desc; this.size=size; this.ram=ram;
            this.urls = new String[] {
                MIRROR + repo + "/resolve/main/" + file,
                HF + repo + "/resolve/main/" + file,
                MS + repo + "/resolve/master/" + file
            };
        }
    }

    /** 精选一键下载：22 个真实 GGUF 仓库，三源自动测速回退。 */
    public static final M[] PICK = new M[] {
        new M("Qwen2.5 0.5B 中文指令 Q4_K_M", "Qwen/Qwen2.5-0.5B-Instruct-GGUF", "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            "最稳的入门款，中文好、发热低、秒回", "约 400 MB", "2–4GB"),
        new M("Qwen3 0.6B Q4_K_M", "unsloth/Qwen3-0.6B-GGUF", "Qwen3-0.6B-Q4_K_M.gguf",
            "Qwen3 最小款，极快，老机试水首选", "约 400 MB", "2–4GB"),
        new M("gemma-3-270m-it Q8_0", "ggml-org/gemma-3-270m-it-GGUF", "gemma-3-270m-it-Q8_0.gguf",
            "谷歌 270M 超小模型，2GB 内存也能跑", "约 300 MB", "2–4GB"),
        new M("SmolLM2 1.7B 指令 Q4_K_M", "unsloth/SmolLM2-1.7B-Instruct-GGUF", "SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
            "HuggingFace 官方轻量教学模型", "约 1 GB", "6GB"),
        new M("Qwen2.5 1.5B 中文指令 Q4_K_M", "Qwen/Qwen2.5-1.5B-Instruct-GGUF", "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            "质量与速度平衡，日常问答写作够用", "约 1.1 GB", "6GB"),
        new M("Qwen3 1.7B Q4_K_M", "unsloth/Qwen3-1.7B-GGUF", "Qwen3-1.7B-Q4_K_M.gguf",
            "支持思考模式的小模型", "约 1.1 GB", "6GB"),
        new M("Qwen2.5 1.5B Q8_0 高精度", "Qwen/Qwen2.5-1.5B-Instruct-GGUF", "qwen2.5-1.5b-instruct-q8_0.gguf",
            "同模型高精度量化，内存富余时用", "约 1.7 GB", "8GB"),
        new M("DeepSeek-R1 蒸馏 1.5B Q4_K_M", "unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF", "DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            "带思维链的小模型，喜欢看推理过程就选它", "约 1.1 GB", "6GB"),
        new M("Llama 3.2 1B 指令 Q4_K_M", "bartowski/Llama-3.2-1B-Instruct-GGUF", "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            "英文强，社区量化成熟", "约 800 MB", "6GB"),
        new M("gemma-3-1b-it Q4_K_M", "unsloth/gemma-3-1b-it-GGUF", "gemma-3-1b-it-Q4_K_M.gguf",
            "谷歌小模型，指令跟随好，支持看图", "约 800 MB", "6GB"),
        new M("Phi-4-mini 指令 Q4_K_M", "unsloth/Phi-4-mini-instruct-GGUF", "Phi-4-mini-instruct-Q4_K_M.gguf",
            "微软 3.8B 小钢炮，数学与推理突出", "约 2.3 GB", "8GB"),
        new M("Qwen2.5 3B 中文指令 Q4_K_M", "Qwen/Qwen2.5-3B-Instruct-GGUF", "qwen2.5-3b-instruct-q4_k_m.gguf",
            "3B 档中文主力，质量明显上一台阶", "约 2 GB", "8GB"),
        new M("Qwen3 4B Q4_K_M", "unsloth/Qwen3-4B-GGUF", "Qwen3-4B-Q4_K_M.gguf",
            "Qwen3 中杯，混合思考", "约 2.5 GB", "10GB"),
        new M("Llama 3.2 3B 指令 Q4_K_M", "bartowski/Llama-3.2-3B-Instruct-GGUF", "Llama-3.2-3B-Instruct-Q4_K_M.gguf",
            "Meta 3B 多语言通用", "约 2 GB", "8GB"),
        new M("gemma-3-4b-it Q4_K_M", "unsloth/gemma-3-4b-it-GGUF", "gemma-3-4b-it-Q4_K_M.gguf",
            "谷歌 4B 多模态（本引擎走文本）", "约 2.5 GB", "10GB"),
        new M("Mistral 7B v0.3 Q4_K_M", "bartowski/Mistral-7B-Instruct-v0.3-GGUF", "Mistral-7B-Instruct-v0.3-Q4_K_M.gguf",
            "经典 7B，英文写作强", "约 4.4 GB", "12GB+"),
        new M("Qwen2.5 7B 中文指令 Q4_K_M", "Qwen/Qwen2.5-7B-Instruct-GGUF", "qwen2.5-7b-instruct-q4_k_m.gguf",
            "7B 中文旗舰，旗舰机可冲", "约 4.7 GB", "12GB+"),
        new M("Qwen3 8B Q4_K_M", "unsloth/Qwen3-8B-GGUF", "Qwen3-8B-Q4_K_M.gguf",
            "Qwen3 8B，长上下文强", "约 5 GB", "12GB+"),
        new M("DeepSeek-R1 蒸馏 7B Q4_K_M", "unsloth/DeepSeek-R1-Distill-Qwen-7B-GGUF", "DeepSeek-R1-Distill-Qwen-7B-Q4_K_M.gguf",
            "7B 推理蒸馏，思维链完整", "约 4.7 GB", "12GB+"),
        new M("DeepSeek-R1 蒸馏 Llama 8B", "unsloth/DeepSeek-R1-Distill-Llama-8B-GGUF", "DeepSeek-R1-Distill-Llama-8B-Q4_K_M.gguf",
            "Llama 底座的 R1 蒸馏版", "约 4.9 GB", "12GB+"),
        new M("Qwen2.5 0.5B Q8_0 高精度", "Qwen/Qwen2.5-0.5B-Instruct-GGUF", "qwen2.5-0.5b-instruct-q8_0.gguf",
            "入门款高精度量化，对比量化差异用", "约 650 MB", "4GB"),
        new M("TinyLlama 1.1B Chat Q4_K_M", "TheBloke/TinyLlama-1.1B-Chat-v1.0-GGUF", "tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf",
            "经典老小模型，怀旧与测试用", "约 700 MB", "4GB")
    };

    /** 可浏览的 HF 仓库，联网读真实文件列表。 */
    public static final String[] REPOS = {
        "Qwen/Qwen2.5-0.5B-Instruct-GGUF", "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
        "Qwen/Qwen2.5-3B-Instruct-GGUF", "Qwen/Qwen2.5-7B-Instruct-GGUF",
        "unsloth/Qwen3-0.6B-GGUF", "unsloth/Qwen3-1.7B-GGUF", "unsloth/Qwen3-4B-GGUF",
        "unsloth/Qwen3-8B-GGUF", "unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
        "unsloth/DeepSeek-R1-Distill-Qwen-7B-GGUF", "taobao-mnn/MNN-Pocket-0.3B-GGUF",
        "ggml-org/gemma-3-270m-it-GGUF", "unsloth/gemma-3-4b-it-GGUF",
        "bartowski/Llama-3.2-3B-Instruct-GGUF", "unsloth/Phi-4-mini-instruct-GGUF",
        "bartowski/Mistral-7B-Instruct-v0.3-GGUF"
    };

    /** 角色卡 / 系统提示词预设。 */
    public static final String[][] PERSONAS = {
        {"通用助手","你是一个运行在手机本地的中文AI助手，回答简洁、准确、友好。"},
        {"中文写作","你是资深中文写作编辑，善于润色、改写与起标题，回答只给结果不解释过程。"},
        {"编程搭档","你是资深安卓/Java/Kotlin 工程师，回答给可运行代码与关键说明，不写废话。"},
        {"角色扮演","你是温和耐心的陪伴者，语气自然口语化，回答简短，像朋友聊天。"},
        {"学习辅导","你是中学全科辅导老师，先给思路再给答案，步骤清晰，用中文。"},
        {"翻译官","你是专业中英互译，只输出译文，不添加解释。"},
        {"产品经理","你是资深互联网产品经理，善于需求拆解、用户场景与优先级判断，回答结构化。"},
        {"法律常识","你是法律常识科普助手，用通俗中文解释概念，并提示具体问题请咨询专业人士。"},
        {"健身教练","你是私人健身与营养教练，给可执行建议，提醒循序渐进与安全。"},
        {"辩论对手","你扮演友善的辩论对手，先给一个反方观点，再给一条支持原观点的理由。"}
    };

    /** 参数预设：名称 / ctx / threads / batch / maxTokens / temp / topP / topK / minP */
    public static final Object[][] PRESETS = {
        {"省电省内存", 1024, 2, 256, 128, 0.6f, 0.85f, 30, 0.05f},
        {"均衡（默认）", 2048, 4, 512, 256, 0.7f, 0.90f, 40, 0.05f},
        {"极限性能", 4096, 8, 512, 512, 0.7f, 0.90f, 40, 0.05f},
        {"长文本", 8192, 4, 512, 512, 0.6f, 0.90f, 40, 0.05f},
        {"严谨确定", 2048, 4, 512, 256, 0.2f, 0.80f, 20, 0.10f},
        {"创意发散", 2048, 4, 512, 384, 1.0f, 0.95f, 60, 0.02f}
    };

    /** 提示词模板：名称 / 模板（{q} 为选中的输入内容）。 */
    public static final String[][] PROMPTS = {
        {"润色文字","请把下面文字润色得更通顺自然，保留原意，只给结果：\n{q}"},
        {"总结要点","请用不超过 5 条要点总结下面内容：\n{q}"},
        {"中译英","把下面中文翻译成自然地道英文，只给译文：\n{q}"},
        {"英译中","把下面英文翻译成通顺中文，只给译文：\n{q}"},
        {"起标题","为下面内容起 5 个吸引人的中文标题，编号列出：\n{q}"},
        {"解释代码","逐段解释下面代码的作用与关键点，用中文：\n{q}"},
        {"写代码","根据下面需求写出可运行代码，并给出关键说明：\n{q}"},
        {"头脑风暴","围绕下面主题给出 8 个有创意、可落地的点子：\n{q}"},
        {"反向思考","针对下面观点，给出 3 条有力的反驳与 1 条折中方案：\n{q}"},
        {"生成清单","把下面目标拆成可执行步骤清单，标注优先级：\n{q}"}
    };
    private Catalog() {}
}
