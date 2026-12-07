package hunoia.luno.capability.ocr

import android.content.Context
import java.io.File

/**
 * PP-OCRv6 模型文件名、下载来源与本地路径（唯一事实源）。
 *
 * 模型**不再随 APK 打包**，改为首次使用时按需下载到应用私有目录
 * （`filesDir/models/ppocrv6_gpu/`）。这里同时给出：
 * - 文件名与 rec 档位解析（320 / 640 / 960）；
 * - 各文件的下载来源（HuggingFace `litert-community/PP-OCRv6-Small-LiteRT`）、
 *   sha256 与服务端字节数（与 `scripts/fetch-models.sh` 同源，下载后校验）；
 * - 本地路径、就绪判定与已下载档位列表。
 */
object OcrModelStore {
    const val DET_MODEL = "ppocrv6_small_det_640_fp32.tflite"
    const val DICT = "characters.json"

    /**
     * rec 模型文件名前缀；文件名自带输入宽度档位：
     * `ppocrv6_small_rec_<宽度>_fp32.tflite`（320 / 640 / 960）。
     */
    const val REC_PREFIX = "ppocrv6_small_rec_"
    val REC_NAME = Regex("""^${Regex.escape(REC_PREFIX)}\d+_fp32\.tflite$""")

    /** 支持的三档输入宽度：三档权重相同、文件都 ≈21.5MB，差别只在速度 / 宽行切段。 */
    val ALL_REC_WIDTHS: List<Int> = listOf(320, 640, 960)

    fun isRecFile(name: String): Boolean = REC_NAME.matches(name)

    /** 从 rec 文件名解析输入宽度；不是合法 rec 名时返回 null。 */
    fun recWidth(name: String): Int? = if (!isRecFile(name)) {
        null
    } else {
        name.removePrefix(REC_PREFIX).substringBefore('_').toIntOrNull()
    }

    /** rec 文件名（按输入宽度）。 */
    fun recFileName(width: Int): String = "${REC_PREFIX}${width}_fp32.tflite"

    // ---- 下载来源（与 scripts/fetch-models.sh 同源）----
    // 同一文件给两个候选：国内镜像 hf-mirror.com 优先，官方 huggingface.co 兜底（按顺序重试）。

    private const val OFFICIAL_BASE =
        "https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main"
    private const val MIRROR_BASE =
        "https://hf-mirror.com/litert-community/PP-OCRv6-Small-LiteRT/resolve/main"

    private fun urlsFor(name: String): List<String> = listOf("$MIRROR_BASE/$name", "$OFFICIAL_BASE/$name")

    /** 一个待下载模型文件：文件名、候选 URL（镜像优先）、sha256、服务端字节数。 */
    data class ModelSpec(
        val name: String,
        val urls: List<String>,
        val sha256: String,
        val bytes: Long,
    )

    val DET_SPEC: ModelSpec = ModelSpec(
        name = DET_MODEL,
        urls = urlsFor(DET_MODEL),
        sha256 = "ec9430b6e592ffb28e83b6bab539262a30d267d2475c136b193926ad83835768",
        bytes = 12_380_664L,
    )

    val DICT_SPEC: ModelSpec = ModelSpec(
        name = DICT,
        urls = urlsFor(DICT),
        sha256 = "9c89db8aa95ad30c83ee305d53d366c6bba3f85ff2eab0375ef345fd50b0674a",
        bytes = 168_510L,
    )

    private fun recSpec(width: Int): ModelSpec = when (width) {
        320 -> ModelSpec(
            name = recFileName(320),
            urls = urlsFor(recFileName(320)),
            sha256 = "569bae77214a57476106ae66996f4ba4ef3ac66f81d150966c44e31a8fb0ae36",
            bytes = 21_477_068L,
        )

        640 -> ModelSpec(
            name = recFileName(640),
            urls = urlsFor(recFileName(640)),
            sha256 = "904c9a589763123d8a4c01d205c78669cfe3723b2a23b2221bdeb26fccc66a5d",
            bytes = 21_477_068L,
        )

        960 -> ModelSpec(
            name = recFileName(960),
            urls = urlsFor(recFileName(960)),
            sha256 = "cc72f0f41729e0e5d66194ff657d25cdd10646a2066a780e01b13357135e553e",
            bytes = 21_476_976L,
        )

        else -> error("不支持的 rec 档位：$width")
    }

    /** 指定档位集合对应的全部待下载文件（det + dict + 所选 rec）。 */
    fun specsFor(recWidths: Collection<Int>): List<ModelSpec> = listOf(DET_SPEC, DICT_SPEC) + recWidths.map { recSpec(it) }

    // ---- 本地路径 ----

    private const val DIR = "ppocrv6_gpu"

    fun dir(context: Context): File = File(context.filesDir, "models/$DIR")

    fun detFile(context: Context): File = File(dir(context), DET_MODEL)

    fun recFile(context: Context, width: Int): File = File(dir(context), recFileName(width))

    fun dictFile(context: Context): File = File(dir(context), DICT)

    /** 已下载（存在且非空）的 rec 档位，按 [ALL_REC_WIDTHS] 顺序。 */
    fun downloadedRecWidths(context: Context): List<Int> = ALL_REC_WIDTHS.filter { recFile(context, it).let { f -> f.isFile && f.length() > 0L } }

    /** det + dict + 至少一档 rec 都在，才算可用。 */
    fun isReady(context: Context): Boolean = detFile(context).let { it.isFile && it.length() > 0L } &&
        dictFile(context).let { it.isFile && it.length() > 0L } &&
        downloadedRecWidths(context).isNotEmpty()

    /** 已下载文件的字节合计（设置页展示用）。 */
    fun downloadedBytes(context: Context): Long {
        val files = buildList {
            add(detFile(context))
            add(dictFile(context))
            downloadedRecWidths(context).forEach { add(recFile(context, it)) }
        }
        return files.sumOf { if (it.isFile) it.length() else 0L }
    }
}
