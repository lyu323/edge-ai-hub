package com.lyu323.aihub;

/** 本次整合的九个项目 / 模型档案：真实仓库、许可证、技术栈、能力落点与边界。 */
public final class Sources {
    public static final class S {
        public final String name, repo, kind, license, stack, format, backend, feature, landing, limit;
        S(String name, String repo, String kind, String license, String stack,
          String format, String backend, String feature, String landing, String limit) {
            this.name=name; this.repo=repo; this.kind=kind; this.license=license;
            this.stack=stack; this.format=format; this.backend=backend;
            this.feature=feature; this.landing=landing; this.limit=limit;
        }
        public String card() {
            return "【" + name + "】\n"
                + "仓库：" + repo + "\n"
                + "类型：" + kind + "　许可：" + license + "\n"
                + "技术栈：" + stack + "\n"
                + "模型格式：" + format + "　后端：" + backend + "\n"
                + "代表能力：" + feature + "\n"
                + "本 APK 落点：" + landing + "\n"
                + "边界：" + limit + "\n"
                + "https://github.com/" + repo + "\n";
        }
    }

    public static final S[] ALL = new S[] {
        new S("PocketPal AI", "a-ghorbani/pocketpal-ai", "成品 App", "MIT",
            "React Native / llama.cpp / whisper.cpp", "GGUF", "CPU / Adreno OpenCL / Hexagon NPU",
            "HF 直接搜任意 GGUF 下载、Pals 角色卡、跑分榜、端侧语音、Plus 内置本地接口服务",
            "模型中心的 HF 搜索 / 22 款下载 / 自定义直链；角色卡 10 套；跑分页；本地服务页",
            "Plus 曾为内购，v1.23.0 后 Releases APK 含全部功能；iOS/Android 跨端"),
        new S("Google AI Edge Gallery", "google-ai-edge/gallery", "成品 App", "Apache-2.0",
            "Kotlin / Jetpack Compose / LiteRT-LM", ".litertlm / .task", "CPU / GPU / NPU(零拷贝)",
            "零配置模型下载、AI Chat、图像问答、音频转录、Prompt Lab、Agent Skills、Thinking Mode、内置基准",
            "任务中心的提示词实验室与基准；参数页；引擎矩阵的 LiteRT-LM 行；项目档案",
            "官方标注实验性 Beta；Android 12+；只认 LiteRT 格式，不吃 GGUF"),
        new S("MNN Chat / MNN-LLM", "alibaba/MNN", "引擎 + 示例 App", "Apache-2.0",
            "C++ / Kotlin / MNN-LLM / OpenCL", "MNN 模型文件夹", "CPU(ARM82) / OpenCL /  Diffusion",
            "多模态全链路（文/图/音/生图）、ModelScope 国内下载 + 断点续传、官方称 CPU prefill 比 llama.cpp 快 8.6×",
            "模型中心三源里的 ModelScope 通道与断点续传；引擎矩阵的 MNN 行；多模态状态标注",
            "README 明确只在 OnePlus 13 / Xiaomi 14 Ultra 测过，低配机不保证稳定"),
        new S("ChatterUI", "Vali-98/ChatterUI", "成品 App", "AGPL-3.0",
            "React Native / llama.cpp", "GGUF / 远程 API", "CPU + Ollama/koboldcpp/OpenAI/Claude/OpenRouter",
            "角色卡与聊天模板编辑、SillyTavern 风味、本地与远程双模式切换",
            "会话管理 + 角色卡 + 本地服务（远程端由本 APK 充当，反过来也可连别的 Ollama）",
            "AGPL-3.0 有传染性；Android 专属；仅 GitHub Releases 装 APK"),
        new S("llama.cpp Android example", "ggml-org/llama.cpp", "官方绑定 / 地基", "MIT",
            "C++ JNI (ai_chat.cpp) + Kotlin 门面", "GGUF", "CPU 自动内核分派(Arm SME2 / x86 AMX)",
            "AiChat / InferenceEngine / GgufMetadataReader 三层 API、GGUF 元数据解析、流式生成",
            "本 APK 真正内置的推理地基：NDK 交叉编译 libaihub.so + JNI 桥；GGUF 元数据解析页",
            "只是最小演示前端，不是成品聊天 App；需自己写界面"),
        new S("MLC LLM", "mlc-ai/mlc-llm", "编译型引擎", "Apache-2.0",
            "Python / Apache TVM / MLCEngine", "预编译 MLC 权重 (q4f16_1)", "Adreno/Mali OpenCL、Vulkan、CUDA、Metal、WebGPU",
            "一次编译处处运行、OpenAI 兼容 REST + Python/JS/iOS/Android 绑定、连续批处理与投机解码",
            "引擎矩阵的编译型路线说明；本地服务的 OpenAI 兼容契约；项目档案",
            "手机端最不灵活：模型必须编译、加模型要改配置重编 App、需真机 GPU，模拟器不行"),
        new S("OlliteRT", "NightMean/OlliteRT", "本地服务器 App", "Apache-2.0",
            "Kotlin / LiteRT-LM", ".litertlm", "GPU / CPU",
            "手机变 OpenAI 兼容服务器、默认 8000 端口、SSE 流式 / tool calling / CORS / Prometheus / Home Assistant REST、活动日志与请求记录",
            "本地服务页全端点（OpenAI + Ollama 兼容 + /health + /metrics + CORS + 请求统计）、服务日志",
            "最低 6GB RAM，多模态建议 8GB+；beta 与 stable 包名不同、数据不共享"),
        new S("IRIDIS", "WWRJ3321/IRIDIS", "本地 AI 平台", "开源(部分组件非商业)",
            "Kotlin / JDK17 / NDK r27c+ / CMake", "GGUF / .litertlm / MNN 文件夹 / Edge0",
            "llama.cpp + LiteRT-LM + MNN + GenieX(QNN NPU)",
            "EngineManager 按 ModelFormat 自动分派四引擎、8 步智能体、MCP、GUI Agent、USER.md/MEMORY.md 双文件记忆、知识库 FTS、mmproj 让文字模型看图、8686 端口 OpenAI/Ollama API",
            "引擎矩阵的自动分派视图；智能体/工具页；知识库页；会话与记忆；本地服务的 Ollama 兼容",
            "Android 12+ / arm64 / 建议骁龙 8 Gen 1 起；4B+ 要 12GB；QNN 运行库需应用内另下且不随源码分发"),
        new S("Box", "jegly/Box", "成品 App (Gallery fork)", "自定义许可证 (NOASSERTION)",
            "Kotlin / Compose / Hilt / Room+SQLCipher", "GGUF / .litertlm / .tflite",
            "llama.cpp + LiteRT-LM + QNN QAIRT 2.47 + stable-diffusion.cpp + whisper.cpp",
            "对话/语音/生图/文档分析全离线；SQLCipher AES-256 静态加密、BiometricPrompt 每次前台重验、OfflineMode 拦下载、FLAG_SECURE 防截屏、防点劫持",
            "安全页（PIN 锁 / AES 加密 / 防截屏 / 提示词净化）；工具箱；引擎矩阵；项目档案",
            "自定义许可证不是标准开源许可，商用前必须读原文；首次编译三套 native 库需 15–25 分钟"),
        new S("MNN-Pocket-0.3B", "taobao-mnn/MNN-Pocket-0.3B", "模型权重", "Apache-2.0",
            "MNN / GGUF 双导出", "MNN 文件夹 / GGUF", "CPU INT4 / KleidiAI",
            "INT4 约 173MB、32K 上下文、骁龙 8 Gen 5 上 CPU 解码 251 tok/s，低内存手机首选中文小模型",
            "模型中心的入门推荐位与 22 款清单；GGUF 元数据解析可直接读其架构/参数量",
            "是权重不是 App；需 MNN-LLM 或 llama.cpp 引擎才能跑；另有 -MNN / -GGUF 导出版仓库")
    };

    public static final String[] ENGINE_ROWS = new String[] {
        "GGUF → llama.cpp（本 APK 内置 libaihub.so，CPU/NEON/DotProd，真实可用）",
        ".litertlm → LiteRT-LM（需 Google AI Edge Gallery / OlliteRT / IRIDIS，本 APK 提供资料与接口兼容）",
        "MNN 文件夹 → MNN-LLM（需 MNN Chat / IRIDIS，本 APK 提供 ModelScope 下载通道）",
        "MLC 预编译权重 → MLCEngine（需自编译 App，本 APK 提供编译型路线说明）",
        "GenieX / QNN → 高通 Hexagon NPU（需骁龙 8 系 + 应用内另下 QNN 运行库）",
        "mmproj 视觉投影 → llama.cpp 多模态（本 APK 未内置视觉投影二进制）",
        "Edge0 → 实验性 MoE 运行时（IRIDIS 专属，本 APK 仅收录资料）"
    };
    private Sources() {}
}
