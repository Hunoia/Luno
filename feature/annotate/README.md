# :feature:annotate — 图片标注

规范里没有标注的专属章节：它遵守通用契约（`docs/architecture.md` §8.3 硬禁令、§8.4 页面状态契约；`docs/ui-guidelines.md` §1、§2.5「菜单、按钮与工具条」一族的标注页工具卡预算、§4.6「锁屏收口」）。历史记录见 `docs/archive.md` §3「图片标注」。

## 职责

截图 / 图片的标注：模型（`annotate/model`）、渲染（`annotate/render`）、页面与手势（`annotate/ui`）、截图来源（`annotate/screenshot`）与存储接入（`annotate/store`）。

## 公开入口（签名以源码为准）

| 入口 | 作用 |
|---|---|
| 标注页 Activity（`annotate`） | 宿主入口，透明 Activity 形态的弹层契约见 ui-guidelines §3.2 第 7 条 |
| `annotate/model` | 标注元素模型（纯模型，可 JVM 测试） |
| `annotate/render` | 标注绘制 |

依赖：`core:common` / `domain` / `bridge` / `data`、`:ui:design`。本模块内置主体分割（`capability.cutout`，挖孔避让）
与内容感知填充（`capability.inpaint`，内容感知消除）引擎。

## 消除（去物 / 去线 / 克隆）

背景擦除工具的第四种模式 `REMOVE`（`BackgroundEraseMode.REMOVE`），不新增工具卡：

- **物体 / 线条消除**（`RemoveMode.OBJECT`）：在画布涂抹（写入消除掩膜，红色半透明预览），
  也可单击复用魔法擦的泛洪容差整片选物；点工具条「消除」后引擎合成
  [InpaintPatchElement]（一步撤销，随文档导出）。掩膜是 UI 瞬态（`AnnotateDocument.removeMask`，
  ALPHA_8、最长边 ≤ 2048），不进撤销 / 导出。
- **克隆图章**（`RemoveMode.CLONE`）：先点一下画布设源点（白圈十字标记），再沿轨迹盖章，
  抬起提交 `CloneStampElement`（存轨迹 + 源偏移，绘制时实时从底图取样，不存位图）。
- 线条消除不单列模式：掩膜细长时本模块的 `capability.inpaint` 自动走方向插值快速路径。
- 次级模式 / 克隆源点在切走工具时复位；「清除掩膜 / 清除源点」在样式卡里。

宿主接线：图片编辑页与屏幕标注浮层都把「消除」按钮接到 `AnnotateDocument.applyRemove`
（内部走引擎默认调度器）；失败（空掩膜 / 区域过大）只提示，不改文档。

## 相关门禁

无专属门禁；受 `UiFrameworkTest` / `UiBoundaryTest` / `ConfigBoundaryTest` 等通用门禁约束。
消除功能的模型语义由 `RemoveOpsTest` 覆盖（模式复位 / 克隆源点 / 新元素撤销与变换），
算法由 `PatchMatchCoreTest` 覆盖。

## 已知债务

- 没有模块专属门禁，也没有规范章节；若标注规则需要跨页面成立，先在 ui-guidelines 立规则并登记门禁，再写进本页。
- 桌面部件 / 面板内的标注入口与标注页的交接口径未在文档登记。

## 主体分割（`capability.cutout`）

给图片编辑页提供「一键抠图」：分割显著主体，把背景作为一块区域擦除元素交给本模块（可撤销，导出透明 PNG）。

- 模型：**U²-Net-lite（u2netp）fp32 TFLite**，输入 320×320（NHWC RGB），约 **4.36 MB**（4,575,464 B），
  Apache-2.0；来源 `huggingface.co/wasi-master/u2netp-tflite` 的 `u2netp.tflite`。模型不随 APK 打包，
  按需下载到 `filesDir/models/cutout/`（`CutoutModelStore`，下载器为 `:core:common` 的 `ModelDownloader`）。
- `CutoutEngine` / `CutoutMask`：契约（纯数据，不泄漏 LiteRT 类型）；
  `LiteRtCutoutEngine`：LiteRT 实现（GPU 优先、CPU 兜底）；`CutoutEngineProvider`：惰性单例。
- 模型未下载 / 缺失时 `CutoutEngineProvider.isAvailable()` 为 false，UI 隐藏入口。
- 换模型（输入尺寸 / 归一化 / 输出布局）只需改 `LiteRtCutoutEngine` 顶部常量与后处理；
  推理在后台线程，调用方负责 busy 态与把结果转成擦除元素。

## 内容感知填充（`capability.inpaint`）

给标注页的「消除」提供掩膜驱动的内容感知填充：掩膜（alpha > 阈值为洞）交给引擎，
返回一块洞区已被周围内容补好的位图补丁（`InpaintPatch`），作为可撤销的 `InpaintPatchElement` 叠回底图。

- `InpaintEngine` / `InpaintPatch`：契约；`PatchMatchInpaintEngine`：Android 位图外壳；
  `PatchMatchCore`：纯 JVM 算法（细掩膜 / 小洞走 4 方向射线插值，大面积洞走 PatchMatch-lite 金字塔）；
  `InpaintEngineProvider`：惰性单例。无模型资产、无 GPU / LiteRT 依赖。
- 同一时刻只跑一个填充任务（引擎内 `Mutex`）；取消通过协程取消传播。
- 空掩膜 / 掩膜即全图 / 位图已回收 / 尺寸非法 → 返回 null（调用方提示失败）。
- 工作尺度封顶（长边 ≤ 512）；返回位图外圈 alpha 已羽化，调用方直接叠绘即可。
- 门禁：`PatchMatchCoreTest`（平底细线 / 纵线 / 小洞 / 大洞 / 梯度 / 确定性 / 取消）。
