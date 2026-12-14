# 端侧 AI 中枢（中文整合版）

把 14 个「手机运行 AI 大模型」的开源项目整合成一个全中文安卓控制台，并自带可对外服务的本地 API 运行端。

## 收录项目
PocketPal AI、ChatterUI、Maid、OfflineLLM、local-llms-on-android、IRIDIS、ServLlama、OlliteRT、bako、BigMoeOnEdge、阿里 MNN / MNN-LLM、Google LiteRT-LM / AI Edge Gallery、NobodyWho、OneBox 万宝盒。

## 功能
- 全中文五个页签：总览 / 模型库 / 对话 / 本地服务 / 全部项目
- 模型库：11 个推荐模型（GGUF / .litertlm / MNN / ONNX / MoE）与本机模型文件扫描、格式自动识别
- 对话：优先路由到设备上已装引擎的本地 API，无上游时回退内置微型中文语言模型（真实自回归逐字生成）
- 本地服务：前台服务常驻，OpenAI 兼容 `/v1/models`、`/v1/projects`、`/v1/engine/status`、`/v1/chat/completions`（支持 stream=true 流式），可设端口、令牌与上游地址
- 引擎自动发现：扫描常见端口的 OpenAI 兼容接口
- 全部项目资料卡，点击复制 GitHub 地址

## 构建
GitHub Actions 自动用 build-tools 的 aapt2 / d8 / zipalign / apksigner 编译签名，零第三方依赖、纯 Android SDK + Java。

## 说明
各引擎本身是独立应用（不同技术栈与许可证），本控制台通过本地 API 统一调度与收录资料，不重复内置它们的二进制；内置微型内核用于离线演示，不是大语言模型。
