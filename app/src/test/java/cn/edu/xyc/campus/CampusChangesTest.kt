package cn.edu.xyc.campus

import cn.edu.xyc.campus.data.local.shouldRecommend
import cn.edu.xyc.campus.ui.theme.OrbitDark
import cn.edu.xyc.campus.ui.theme.OrbitLight
import cn.edu.xyc.campus.ui.theme.withAccent
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class CampusChangesTest {
    @Test fun reminderOnlyAtMilestones() {
        assertEquals(listOf(50, 100, 150), (0..151).filter { shouldRecommend(it, false) })
        assertFalse(shouldRecommend(100, true))
    }

    @Test fun themeChangesBothPalettesAndPreservesStatusColors() {
        for (palette in listOf(OrbitLight, OrbitDark)) {
            val custom = palette.withAccent(Color(0xFFC2551B))
            assertNotEquals(palette.accentStart, custom.accentStart)
            assertNotEquals(palette.bgTop, custom.bgTop)
            assertEquals(palette.danger, custom.danger)
            assertSame(palette, palette.withAccent(null))
        }
    }
}
