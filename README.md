# 端侧 AI 中枢 v4.0 · 九项目整合版

把讨论过的 9 个项目 / 模型（PocketPal AI、Google AI Edge Gallery、MNN Chat/MNN-LLM、ChatterUI、llama.cpp Android example、MLC LLM、OlliteRT、IRIDIS、Box、MNN-Pocket-0.3B）的能力整合进**一个自包含中文 APK**。

## 整合方式
各项目技术栈（React Native / Jetpack Compose / C++ / TVM / Python）与许可证（MIT / Apache-2.0 / AGPL-3.0 / 自定义 NOASSERTION）互不相同，二进制无法整体合并，也涉及许可证传染。本 APK 采用**自包含内核 + 能力整合 + 接口兼容 + 完整档案**的独立实现：
- 真实内置 `llama.cpp`（NDK 交叉编译 `libaihub.so`，arm64-v8a，CPU/NEON/DotProd）+ JNI 桥
- 把其余项目的核心能力逐项落地为可运行模块，并在「项目档案」「引擎矩阵」里写清仓库、许可证、落点与边界

## 能力清单（14 个中文页签）
- 对话：流式生成、停止、10 套角色卡、10 套提示词模板、tok/s 统计、知识库引用、自动工具调用
- 模型中心：22 款 GGUF 一键下载（hf-mirror / HF / ModelScope 三源测速回退）、断点续传、队列、GGUF 魔数校验、在线搜 HF 仓库、16 个内置仓库浏览、自定义直链、SAF 导入、GGUF 元数据解析
- 会话：多会话持久化、切换/新建/删除、导出 TXT / JSON
- 参数：ctx/线程/batch/GPU 层数/最大 token/温度/top-p/top-k/min-p/种子，6 组预设
- 引擎矩阵：7 条格式自动分派规则、10 个项目 × 引擎 × 许可证矩阵
- 任务中心：Gallery 式能力状态（内置 / 兼容 / 需引擎）、提示词实验室真实调引擎
- 智能体：9 个真实本地工具（计算器、时间、设备、模型列表、GGUF 元数据、知识库检索、引擎状态、API 统计、项目档案）、`<tool>` 标记自动执行、OpenAI tools schema
- 知识库：本地文本倒排检索、自动拼进系统提示词、增删查、API 检索
- 工具箱：在线搜模型、日志、引擎信息
- 本地服务：**OpenAI + Ollama 双兼容**（`/v1/chat/completions` SSE、`/v1/completions`、`/api/chat` NDJSON、`/api/generate`、`/api/tags`、`/v1/tools/execute`）、`/health`、`/metrics` Prometheus、`/v1/sources`、CORS、Bearer 令牌、usage 与请求统计
- 跑分设备：三档跑分、历史对比、设备与引擎信息
- 安全：PIN 锁（SHA-256 摘要）、AES 加密导出/解密、FLAG_SECURE 防截屏、提示词净化、敏感词红线
- 项目档案：10 张来源卡片，含仓库、许可证、技术栈、代表能力、本 APK 落点、边界
- 设置：仅 WiFi 下载、下载校验、自动加载、知识库/工具开关、三套主题

## 构建
GitHub Actions：Android NDK 27 + CMake + build-tools（aapt2 / d8 / zipalign / apksigner）全自动编译签名，纯 Java + C，零第三方库。

模型权重不打包进 APK（数百 MB 到数 GB），由应用内下载器获取。本 APK 是能力整合的独立实现，不内嵌上述项目的二进制；各项目许可证与商用限制请以其仓库原文为准。

## v4.1 修复（2026-12-15）
1. **签名冲突**：构建流程原本每次 `keytool -genkeypair` 新生成 keystore，导致同包名 APK 证书不一致、vivo 报「软件包冲突 / 开发者签名有异常」。现把固定密钥 `signing/aihub.jks` 提交进仓库，所有构建共用，并在 CI 打印证书 SHA-256 指纹；版本升至 4.1.0 (versionCode 5)。**已装旧版的用户需卸载一次**，之后可永久覆盖升级。
2. **内网穿透无法访问**：HTTP 请求解析从 `BufferedReader`(char/UTF-8 缓冲) 改为纯 `InputStream` 字节级解析；支持穿透代理常见的绝对 URI 请求行、`Transfer-Encoding: chunked`、HEAD 与 OPTIONS 预检；`/health`、`/ping`、`/`、`/api/version` 免令牌放行；令牌额外支持 `X-Api-Key` 与 `?key=`；新增 `/v1/diag` 诊断接口与逐请求 Host/UA/绝对路径日志；服务持有 PARTIAL_WAKE_LOCK，App 内可一键跳电池优化白名单。
3. **发送对话没有回复**：修复 `Content-Length` 按字节数却用 `read(char[])` 读字符导致中文请求体永远读不满、卡到超时；API 请求不再污染全局推理参数；对话加 20 秒无输出看门狗、0 token 时的完整诊断信息与「引擎自检」按钮（512 ctx / 8 token 最小参数快速验活）。
4. **穿透自检工具**：本地服务页可填穿透域名，四步探测本机 / 局域网 / 穿透域名 / 带路径接口，另有中文 POST 对话测试、curl 示例复制、诊断接口地址。
