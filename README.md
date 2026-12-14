# 端侧 AI 中枢 v3.0（自包含完整 APK）

**一个 APK 内置 llama.cpp 原生推理引擎 + 22 款大模型下载 + 全中文完整功能界面**，把 14 个手机本地大模型项目的核心能力重构成一个自包含应用。

## 模型下载
- **22 款精选 GGUF** 一键下载：Qwen2.5 0.5B/1.5B/3B/7B、Qwen3 0.6B/1.7B/4B/8B、DeepSeek-R1 蒸馏 1.5B/7B/8B、Llama 3.2 1B/3B、gemma-3 270M/1B/4B、Phi-4-mini、Mistral 7B、SmolLM2、TinyLlama、高精度 Q8_0 变体等
- 三源自动测速回退：hf-mirror 国内镜像 / HuggingFace 官方 / ModelScope
- 断点续传 Range、暂停继续、下载队列（最多 5 个排队）、进度百分比与速度、GGUF 魔数校验防 404 页面
- **在线搜索 HuggingFace 任意 GGUF 仓库**（不止内置清单）、16 个内置仓库浏览真实文件列表、自定义直链、SAF 导入本地 .gguf

## 完整功能
- 对话：逐 token 流式、停止生成、10 套角色卡/系统提示词、10 套提示词模板、tok/s 统计
- 会话：多会话持久化（私有目录 JSON）、新建/切换/删除、导出 TXT/JSON
- 参数：上下文/线程/batch/GPU 层数/最大 token/温度/top-p/top-k/min-p/种子，6 组预设
- 工具箱：GGUF 元数据解析（架构/参数量/训练上下文/层数/分词器）、在线搜模型、日志复制
- 本地服务：OpenAI 兼容 `/v1/chat/completions`（多轮 messages + SSE 流式）、`/v1/completions`、`/v1/models`、`/v1/projects`、`/v1/engine/status`、OPTIONS 跨域预检、端口/令牌/请求统计
- 跑分设备：64/128/256 token 三档、prefill/decode 毫秒与 tok/s、历史成绩与上次对比、设备与引擎信息
- 设置：仅 WiFi 下载、下载校验、启动自动加载上次模型、三套主题（深蓝/纯黑/浅色）、关于帮助

## 收录来源
PocketPal AI、ChatterUI、Maid、OfflineLLM、local-llms-on-android、IRIDIS、ServLlama、OlliteRT、bako、BigMoeOnEdge、阿里 MNN/MNN-LLM、Google LiteRT-LM/AI Edge Gallery、NobodyWho、OneBox。

## 构建
GitHub Actions 用 Android NDK 27 + CMake + build-tools (aapt2/d8/zipalign/apksigner) 全自动编译签名，纯 Java + C，零第三方库。

模型权重不打包进 APK（数百 MB 到数 GB），由应用内下载器获取；各来源项目技术栈与许可证不同（AGPL/EUPL/非商业等），本 APK 是能力整合的独立实现，不内嵌它们的二进制。
