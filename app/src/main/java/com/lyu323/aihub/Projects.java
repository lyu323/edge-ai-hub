package com.lyu323.aihub;

/** 收录的全部端侧 AI 大模型项目资料，中文界面直接展示。 */
public final class Projects {
    public static final class Item {
        public final String name, repo, engine, format, license, ram, note, url;
        public Item(String name, String repo, String engine, String format,
                    String license, String ram, String note) {
            this.name = name; this.repo = repo; this.engine = engine;
            this.format = format; this.license = license; this.ram = ram;
            this.note = note; this.url = "https://github.com/" + repo;
        }
    }
    public static final Item[] ALL = new Item[] {
        new Item("PocketPal AI", "a-ghorbani/pocketpal-ai",
            "llama.cpp + whisper.cpp + ONNX", "GGUF", "MIT", "6–8GB",
            "最主流的手机离线助手：CPU / Adreno OpenCL / 高通 Hexagon NPU 三路回退，端侧语音输入输出、工具调用、HF 下模型、跑分榜；Releases 的 APK 含全部 Plus 功能"),
        new Item("ChatterUI", "Vali-98/ChatterUI",
            "llama.cpp", "GGUF", "AGPL-3.0", "6GB",
            "角色卡与可改聊天模板，SillyTavern 风格；也可连局域网模型服务器，v0.10.0"),
        new Item("Maid", "Mobile-Artificial-Intelligence/maid",
            "llama.cpp", "GGUF", "MIT", "6GB",
            "本地 GGUF + 远端 Anthropic/DeepSeek/Ollama/OpenAI 双模式，Material You，无遥测无广告"),
        new Item("OfflineLLM", "jegly/OfflineLLM",
            "llama.cpp（ARM SIMD）", "GGUF", "开源", "2–8GB",
            "零网络权限的偏执隐私派：Vulkan GPU 加速、加密设置、生物识别锁、篡改检测、后量子签名发版"),
        new Item("local-llms-on-android", "dineshsoudagar/local-llms-on-android",
            "ONNX Runtime + LiteRT", "ONNX / LiteRT", "开源", "6GB",
            "APK 直接 294MB 打包好，支持 ONNX 版 Qwen 与 LiteRT 版 Qwen3 / Gemma 4"),
        new Item("IRIDIS", "IRIDIS/IRIDIS",
            "llama.cpp + MNN + LiteRT-LM + GenieX", "GGUF / .litertlm / MNN", "Apache-2.0", "6–8GB",
            "四引擎合一，魔搭 / hf-mirror / HuggingFace 自动测速选源；开无障碍后本地模型可当屏幕 Agent"),
        new Item("ServLlama", "arkanefans/servllama",
            "llama.cpp + MNN 双引擎", "GGUF / MNN", "开源", "6–8GB",
            "把手机变成本地 LLM 服务器：OpenAI 兼容 /v1/chat/completions 流式接口、前台服务常驻、HF + ModelScope 断点续传"),
        new Item("OlliteRT", "OlliteRT/OlliteRT",
            "LiteRT-LM", ".litertlm", "开源", "8GB",
            "安卓版 Ollama，局域网开 API 给电脑/NAS 用；内置 Benchmark 先测速、IP 白名单、Bearer token"),
        new Item("bako（原 Omni Pocket）", "tiggy-chan/omni-pocket",
            "MNN + llama.cpp（Hexagon HTP / Vulkan）", "GGUF / MNN", "PolyForm-非商业", "12GB+",
            "八模态全端侧：对话 / 生图 / 音乐 / 视频 / TTS / ASR / OCR；自带 MCP 与 OpenAI 兼容端点，手机之间可共享算力"),
        new Item("BigMoeOnEdge", "Helldez/BigMoeOnEdge",
            "llama.cpp（自适应流式加载）", "GGUF MoE", "Apache-2.0", "8GB+",
            "专门跑比 RAM 还大的 MoE 模型，无损、现货 llama.cpp，对外提供本地 OpenAI 兼容服务器"),
        new Item("阿里 MNN / MNN-LLM", "alibaba/MNN",
            "MNN 引擎 + MNN-LLM", "MNN / GGUF", "Apache-2.0", "4GB",
            "手淘等 30+ App 在用的端侧引擎；MNN-Pocket-0.3B INT4 仅 173MB、32K 上下文，骁龙 8 Gen 5 CPU 解码 251 tok/s"),
        new Item("Google LiteRT-LM / AI Edge Gallery", "google-ai-edge/LiteRT-LM",
            "LiteRT-LM（XNNPACK / MLDrift）", ".litertlm", "Apache-2.0", "8GB",
            "Gemma 4 E2B 2.58GB / E4B 3.65GB，128K 上下文、MTP 投机解码最高 2.2 倍提速；Gallery 1.0.16+ 可从 HF 导入模型"),
        new Item("NobodyWho", "nobodywho-ooo/nobodywho",
            "Rust + llama.cpp", "GGUF", "EUPL-1.2", "6GB",
            "给开发者嵌应用的引擎：Kotlin/Flutter/React Native 等六种绑定，Vulkan 加速、类型安全工具调用、决策模型"),
        new Item("OneBox 万宝盒", "OneBox/OneBox",
            "LiteRT-LM", ".litertlm", "开源", "6GB",
            "90+ 工具的安卓 AI 工具箱，Gemma 3 1B / Qwen3 0.6B 断网可用，数据留在本地")
    };

    public static String card(Item i) {
        return "【" + i.name + "】\n"
             + "引擎：" + i.engine + "\n"
             + "格式：" + i.format + "　许可：" + i.license + "\n"
             + "建议内存：" + i.ram + "\n"
             + i.note + "\n"
             + i.url + "\n";
    }
    private Projects() {}
}
