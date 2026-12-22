package pt.aguiarvieira.jellymusic.data.repository

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ItemMappersTest {

    @Test
    fun `jellyfin's empty date is no date`() {
        assertNull(LocalDateTime.of(1, 1, 1, 0, 0).toInstantOrNull())
        assertNull(LocalDateTime.of(0, 12, 31, 19, 0).toInstantOrNull())
        assertNotNull(LocalDateTime.of(2026, 7, 19, 0, 52).toInstantOrNull())
    }
}
