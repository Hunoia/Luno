package hunoia.luno.capability.cutout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CutoutModelStoreTest {
    @Test
    fun specHasDownloadChecksum() {
        val spec = CutoutModelStore.SPEC
        assertEquals(CutoutModelStore.MODEL, spec.name)
        assertTrue(spec.urls.all { it.contains("u2netp") })
        assertEquals(64, spec.sha256.length)
        assertTrue(spec.sha256.all { it in "0123456789abcdef" })
        assertTrue(spec.bytes > 0L)
    }
}
