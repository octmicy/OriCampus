package cn.edu.xyc.campus.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutLayoutTest {
    @Test fun emptyAndShortSelectionsNeverCreateExtraColumns() {
        assertEquals(0, shortcutColumns(320f, 1f, 0))
        assertEquals(1, shortcutColumns(320f, 1f, 1))
        assertEquals(3, shortcutColumns(320f, 1f, 3))
    }

    @Test fun allElevenWrapAtFiveOrFewerColumnsInsteadOfShrinkingTheLastIcon() {
        assertEquals(5, shortcutColumns(720f, 1f, 11))
        assertEquals(5, shortcutColumns(320f, 1f, 11))
        assertEquals(4, shortcutColumns(319f, 1f, 11))
        assertEquals(4, shortcutColumns(280f, 1f, 11))
        assertEquals(3, shortcutColumns(320f, 1.5f, 11))
        assertEquals(2, shortcutColumns(280f, 2f, 11))
        assertEquals(1, shortcutColumns(96f, 2f, 11))
    }

    @Test fun splitScreenAndLargeFontsPreserveTouchTargets() {
        for (width in 48..640 step 8) for (scale in listOf(.85f, 1f, 1.3f, 1.5f, 2f)) {
            for (count in 1..11) {
                val columns = shortcutColumns(width.toFloat(), scale, count)
                assertTrue(columns in 1..minOf(5, count))
                assertTrue(width.toFloat() / columns >= 48f)
            }
        }
    }
}
