package hunoia.luno.capability.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OcrModelStoreTest {
    @Test
    fun supportsThreeRecWidths() {
        assertEquals(listOf(320, 640, 960), OcrModelStore.ALL_REC_WIDTHS)
    }

    @Test
    fun recFilenameParsing() {
        assertTrue(OcrModelStore.isRecFile("ppocrv6_small_rec_640_fp32.tflite"))
        assertEquals(640, OcrModelStore.recWidth("ppocrv6_small_rec_640_fp32.tflite"))
        assertEquals(320, OcrModelStore.recWidth("ppocrv6_small_rec_320_fp32.tflite"))
        assertEquals(960, OcrModelStore.recWidth("ppocrv6_small_rec_960_fp32.tflite"))
        assertFalse(OcrModelStore.isRecFile("ppocrv6_small_det_640_fp32.tflite"))
        assertEquals("ppocrv6_small_rec_640_fp32.tflite", OcrModelStore.recFileName(640))
    }

    @Test
    fun specsCoverDetDictAndRequestedRecs() {
        val specs = OcrModelStore.specsFor(setOf(320, 640))
        assertEquals(4, specs.size) // det + dict + 2 rec
        val names = specs.map { it.name }.toSet()
        assertTrue(OcrModelStore.DET_MODEL in names)
        assertTrue(OcrModelStore.DICT in names)
        assertTrue(OcrModelStore.recFileName(320) in names)
        assertTrue(OcrModelStore.recFileName(640) in names)
        // 校验值必须是 64 位小写 hex，且字节数 > 0（下载后据此校验）。
        specs.forEach { spec ->
            assertEquals(64, spec.sha256.length)
            assertTrue(spec.sha256.all { it in "0123456789abcdef" })
            assertTrue(spec.bytes > 0L)
            // 每个文件都有镜像 + 官方两个候选，且都以文件名结尾。
            assertTrue(spec.urls.size >= 2)
            assertTrue(spec.urls.all { it.endsWith(spec.name) })
        }
    }

    @Test
    fun sha256MatchesKnownVector() {
        val tmp = File.createTempFile("ocr-sha", ".bin")
        try {
            tmp.writeText("abc")
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                OcrModelDownloader.sha256(tmp),
            )
        } finally {
            tmp.delete()
        }
    }
}
