# AI 使用说明 / AI Usage Disclosure

> 本文件与 Modrinth 项目页的内容披露保持一致；如两处表述有差异，以本文件为准并会同步修正。
> This file mirrors the content disclosures on our Modrinth page; if the two ever differ, this file is updated first.

## 中文

### 项目来源

MCvoice 是 **FlooferLand 的 Text to Voice（ttvoice-mod）** 的派生作品，原项目：<https://github.com/FlooferLand/ttvoice-mod>，许可证 **GPL-3.0**，原项目版权归 FlooferLand 所有。本项目保留原署名与许可证，并以 GPL-3.0 发布（见 `NOTICE.md` / `LICENSE`）。

### 作者本人完成的工作

- **产品设计与需求取舍**：功能范围、界面语义、声线选择、发布节奏；
- **全部版本的实测与验收**：在真实 Minecraft 客户端逐项测试，提供现象、日志与复现步骤；
- **问题定位的实测设计**：例如"piper 与 sherpa 同名 `onnxruntime.dll` 冲突"的崩/不崩四格矩阵、"中文目录下 Sherpa 全部无声"的路径对照实验等；
- **项目图标与试听素材**：本人制作，未使用 AI 图像生成。

### AI 参与的部分

- **改造阶段的代码**：移植到多条版本线、TTS/音频链路改造、界面移植、模型管理、翻译模块等，有 AI 助手协助编写；作者负责需求、审核与最终验收；
- **项目文档与更新说明**：README、CHANGELOG、交接文档、本文件，有 AI 助手协助撰写或整理。

### 运行时不依赖生成式 AI

- 内置语音合成：本地 ONNX 模型（Piper / sherpa-onnx / Kokoro）与 Windows SAPI，离线运行；
- "朗读前翻译"（0.3.0，默认关闭）：调用微软 Bing / 百度的**机器翻译**接口，不涉及生成式 AI；
- 模组本身不包含聊天机器人、不生成贴图、不训练模型。

### 与 Modrinth 内容披露的对应关系

| Modrinth 披露项 | 状态 | 说明 |
| --- | --- | --- |
| Contains AI-generated content | 开 | — |
| └ AI-generated code | 勾选 | 改造阶段部分代码由 AI 协助 |
| └ AI-generated text | 勾选 | 文档、更新说明、部分双语文案由 AI 协助 |
| └ AI-generated assets | 不勾 | 图标与试听素材由作者制作 |
| Contains generative AI functionality | 不勾 | 运行时不依赖生成式 AI |
| Contains derivative content | 开 | Text to Voice (ttvoice-mod) by FlooferLand，GPL-3.0 |

## English

### Origin

MCvoice is a derivative work of **FlooferLand's Text to Voice (ttvoice-mod)**, <https://github.com/FlooferLand/ttvoice-mod>, licensed **GPL-3.0**; the original copyright belongs to FlooferLand. We keep the original attribution and license, and release under GPL-3.0 (see `NOTICE.md` / `LICENSE`).

### Done by the author

- **Product design and scope decisions**: features, UI semantics, voice selection, release cadence;
- **In-game testing and acceptance for every version**, in a real Minecraft client, including logs and reproduction steps;
- **Designing the experiments used to locate bugs**, e.g. the crash/no-crash matrix for the duplicate `onnxruntime.dll` between piper and sherpa, and the path comparison that isolated the "no Sherpa voice works under a non-ASCII folder" issue;
- **Project icon and voice samples**: made by the author, not AI-generated.

### Assisted by AI

- **Code added during the port**: multi-version port, TTS/audio pipeline changes, UI port, model management, translation module — written with AI assistance, reviewed and accepted by the author;
- **Documentation and changelogs**: README, CHANGELOG, hand-off docs and this file — drafted or organised with AI assistance.

### No generative AI at runtime

- Built-in synthesis: local ONNX models (Piper / sherpa-onnx / Kokoro) and Windows SAPI, running offline;
- "Translate before speaking" (0.3.0, off by default): calls **machine translation** services (Microsoft Bing / Baidu), not generative AI;
- The mod contains no chatbot, generates no textures and trains no models.

### Mapping to Modrinth disclosures

| Modrinth disclosure | State | Note |
| --- | --- | --- |
| Contains AI-generated content | On | — |
| └ AI-generated code | Ticked | Part of the code added during the port |
| └ AI-generated text | Ticked | Docs, changelogs, parts of the bilingual text |
| └ AI-generated assets | Not ticked | Icon and voice samples made by the author |
| Contains generative AI functionality | Off | No generative AI at runtime |
| Contains derivative content | On | Text to Voice (ttvoice-mod) by FlooferLand, GPL-3.0 |
