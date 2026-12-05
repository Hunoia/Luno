# :capability:inpaint — 内容感知填充（去物）

给标注页的「消除」提供掩膜驱动的内容感知填充：掩膜（alpha > 阈值为洞）交给引擎，
返回一块洞区已被周围内容补好的位图补丁（[InpaintPatch]），由 `feature:annotate`
作为可撤销的 `InpaintPatchElement` 叠回底图。

纯算法实现，**无模型资产**、无 GPU / LiteRT 依赖；算法核心不碰 `android.graphics`，
可直接 JVM 单测。

## 结构

- `InpaintEngine` / `InpaintPatch`：契约（纯数据 + 位图；掩膜与底图尺寸可不等，按比例拉伸）。
- `PatchMatchInpaintEngine`：Android 位图外壳。掩膜扫描（≤ 1024 长边）找洞包围盒 → 扩 margin →
  原图与掩膜一起缩到工作尺度（长边 ≤ 512）→ 调核心 → 洞边缘 3×3 羽化 → 返回补丁。
- `PatchMatchCore`：纯 JVM 算法。按掩膜形态自动选路径：
  - **细掩膜 / 小洞（≤ 4096 像素或行/列连续洞 ≤ 8）**：4 方向射线插值，取最近已知像素按 1/d
    加权平均——线条 / 划痕 / 小杂物又快又不糊；
  - **大面积洞**：PatchMatch-lite。3~4 层金字塔粗到细；粗层洋葱剥皮扩散初始化；
    每层「传播 + 指数收缩随机搜索」求最近邻 patch，洞区按重叠 patch（1/(1+SSD) 加权）投票合成。
    固定 seed，输出可复现。
- `InpaintEngineProvider`：惰性单例，供 `feature:annotate` 直接取用（避免依赖 `:app`）。

## 契约与约束

- 同一时刻只跑一个填充任务（引擎内 `Mutex`）；取消通过协程取消传播（检查点抛
  `CancellationException`，不吞异常）。
- 空掩膜 / 掩膜即全图 / 位图已回收 / 尺寸非法 → 返回 null（调用方提示失败）。
- 工作尺度封顶（长边 ≤ 512）是性能与内存的一刀切：合成结果按目标矩形放大绘制；
  需要更高细节时先改 `WORK_MAX` 与 `PatchMatchCore` 的金字塔参数，再跑
  `:capability:inpaint:test`。
- 返回位图外圈 alpha 已羽化（洞边缘 0→255 过渡），调用方直接叠绘即可，不要再做裁剪 mask。

## 相关门禁

- `PatchMatchCoreTest`（JVM）：平底细线 / 纵线 / 小洞 / 大洞（patch 路径）/ 梯度 / 确定性 / 取消。
- 模块依赖由 `luno.arch` 构建期校验（`ModuleRules` 登记 `:capability:inpaint`）。
