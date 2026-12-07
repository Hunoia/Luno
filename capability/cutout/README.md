# :capability:cutout — 主体分割（一键抠图）

给图片编辑页提供「一键抠图」：分割显著主体，把背景作为一块区域擦除元素交给
`feature:annotate`（可撤销，导出透明 PNG）。

## 模型（按需下载，不入 git）

- 选定模型：**U²-Net-lite（u2netp）fp32 TFLite**，输入 320×320（NHWC RGB），
  预处理 = 除以图像最亮值 → ImageNet 均值/方差归一化；输出前景显著度（sigmoid 0..1）。
  文件约 **4.36 MB**（4,575,464 B），许可证 Apache-2.0（署名 Xuebin Qin 等，引用 U²-Net 论文）。
- 来源：`huggingface.co/wasi-master/u2netp-tflite` 的 `u2netp.tflite`
  （为 `abhimanyu666/u2nettflite` 经 onnx2tf 转换的未修改副本，与 rembg ONNX 输出误差 < 3e-5）。
  保持原 fp32 文件，不做二次量化（避免量化不确定性）。
- **下载**：模型不随 APK 打包。`CutoutModelStore` 给出下载来源（HuggingFace）、sha256、字节数
  与 `filesDir/models/cutout/` 路径；「模型管理」页（`ModelSettingsScreen`）按需下载，
  下载器为 `:core:common` 的 `ModelDownloader`（sha256 校验 + 原子落盘）。
- 默认文件名：`u2netp_320.tflite`（见 `CutoutModelStore`；上游 URL 文件名为 `u2netp.tflite`）。
- 模型未下载 / 缺失时 `CutoutEngineProvider.isAvailable()` 为 false，UI 隐藏入口。

## 结构

- `CutoutEngine` / `CutoutMask`：契约（纯数据，不泄漏 LiteRT 类型）。
- `LiteRtCutoutEngine`：LiteRT 实现（GPU 优先、CPU 兜底；预处理 / 后处理带保守兜底）。
- `CutoutEngineProvider`：惰性单例，供 `feature:annotate` 直接取用（避免依赖 `:app`）。

## 注意

- 换模型（输入尺寸 / 归一化 / 输出布局）只需改 `LiteRtCutoutEngine` 顶部常量与后处理。
- 推理在后台线程，调用方（图片编辑页）负责 busy 态与把结果转成擦除元素。
