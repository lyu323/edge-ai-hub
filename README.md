# 端侧 AI 中枢 · 完整版（自包含 APK）

**一个 APK 内置 llama.cpp 原生推理引擎 + 完整大模型下载 + 全中文功能界面**，把 14 个手机本地大模型项目的核心能力重构成一个自包含应用。

## 核心能力
- **内置引擎**：NDK 交叉编译 llama.cpp（arm64-v8a，CPU/NEON/DotProd），JNI 桥 `libaihub.so` 打进 APK，不依赖任何外部 App
- **大模型下载**：6 个精选 GGUF 一键下载，HuggingFace 官方源 + hf-mirror 国内镜像自动测速/回退，断点续传 Range、暂停续传、进度与速度、失败换源；支持 HF 仓库文件浏览与自定义直链
- **模型管理**：本机 GGUF 列表、加载/切换、删除、导入目录
- **对话**：逐 token 流式输出、停止生成、角色卡/系统提示词、复制与清空、tok/s 统计
- **参数**：上下文、线程、批处理、GPU 层数、最大 token、温度、top-p、top-k、min-p、种子
- **本地服务**：前台服务常驻，OpenAI 兼容 `/v1/chat/completions`（含 SSE 流式）、`/v1/models`、`/v1/projects`、`/v1/engine/status`，端口与令牌可配
- **跑分与设备**：prefill/decode 毫秒与 tok/s、ABI、内存、核心数
- **项目资料**：14 个来源项目的中文资料卡

## 收录来源
PocketPal AI、ChatterUI、Maid、OfflineLLM、local-llms-on-android、IRIDIS、ServLlama、OlliteRT、bako、BigMoeOnEdge、阿里 MNN/MNN-LLM、Google LiteRT-LM/AI Edge Gallery、NobodyWho、OneBox。

## 构建
GitHub Actions 用 Android NDK 27 + CMake + build-tools (aapt2/d8/zipalign/apksigner) 全自动编译签名，纯 Java + C，零第三方库。

## 说明
模型权重不打包进 APK（几百 MB 到数 GB），由应用内下载器获取；各来源项目技术栈与许可证不同（AGPL/EUPL/非商业等），本 APK 是能力整合的独立实现，不内嵌它们的二进制。
