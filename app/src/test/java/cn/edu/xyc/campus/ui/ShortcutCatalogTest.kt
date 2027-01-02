package cn.edu.xyc.campus.ui

import cn.edu.xyc.campus.R
import cn.edu.xyc.campus.data.model.ThirdApp
import cn.edu.xyc.campus.data.remote.CredentialLauncher
import cn.edu.xyc.campus.data.remote.CredentialTarget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ShortcutCatalogTest {
    private fun shortcuts(vararg keys: String) = AppCatalog.visibleHome(keys.toSet())
    private fun entry(key: String) = shortcuts(key).single()

    @Test fun missingPreferencesUseThreeDefaultsButExplicitlyHidingEverythingSurvives() {
        assertEquals(listOf("library", "leave", "jwxt"), AppCatalog.visibleHome(null).map { it.key })
        assertTrue(shortcuts().isEmpty())
        assertTrue(shortcuts("removed").isEmpty())
        assertEquals(listOf("library", "jwxt", "xg", "online"),
            shortcuts("online", "xg", "jwxt", "removed", "library").map { it.key })
    }

    @Test fun allShortcutsKeepTheirHomeOrderAndActualLandingPage() {
        val expected = listOf(
            "library" to AppDestination.LIBRARY, "leave" to AppDestination.LEAVE,
            "jwxt" to AppDestination.PORTAL, "xg" to AppDestination.PORTAL, "online" to AppDestination.PORTAL,
            "study" to AppDestination.STUDY, "grades" to AppDestination.GRADES, "zongce" to AppDestination.ZONGCE,
            "food" to AppDestination.FOOD, "career" to AppDestination.PORTAL, "graduate" to AppDestination.PORTAL,
        )
        val all = AppCatalog.visibleHome(expected.map { it.first }.reversed().toSet())
        assertEquals(expected, all.map { it.key to it.destination })
        assertEquals(all, AppCatalog.home)
        assertEquals(all.filterNot { it.key == "leave" }.toSet(), AppCatalog.grid.toSet())
        assertEquals(listOf("成绩查询", "综测计算", "今天吃什么", "教务系统", "我的图书馆", "学习足迹", "就业系统",
            "毕业生离校系统", "学工系统", "网络教学系统"), AppCatalog.grid.map { it.portalName })
    }

    @Test fun nativeAndCredentialEntriesRemainAvailableWithoutThePortalList() {
        val offline = AppCatalog.availableGrid(emptyList())
        assertEquals(listOf("grades", "zongce", "food", "library", "study"), offline.map { it.key })
        assertEquals(listOf("career", "graduate"), shortcuts("graduate", "career").map { it.key })
        assertFalse(offline.any { it.destination == AppDestination.LEAVE })
    }

    @Test fun homeUsesShortLabelsButTheEditorAndAccessibilityHaveFullNames() {
        val labels = shortcuts("library", "online", "graduate").map { it.homeLabel to it.label }
        assertEquals(listOf("电子证" to "图书馆电子证", "网络教学" to "网络教学系统", "毕业离校" to "毕业生离校系统"), labels)
        val study = entry("study")
        assertEquals(R.drawable.app_study, study.icon(false))
        assertEquals(R.drawable.app_study_dark, study.icon(true))
        assertEquals(R.drawable.nav_leave_dark, entry("leave").icon(true))
        assertEquals(R.drawable.app_graduate, entry("graduate").icon(false))
        assertEquals(R.drawable.app_career_dark, entry("career").icon(true))
    }

    @Test fun studyNeverRequestsACredentialOrTelemetryAndNativeEntriesSkipPortalLookup() = runBlocking {
        assertNull(entry("study").destination.telemetryKind)
        for (key in listOf("study", "grades", "zongce", "food", "leave")) {
            val shortcut = entry(key)
            val fake = ThirdApp(shortcut.portalName, "https://example.invalid/unexpected", 5)
            assertNull(shortcut.resolveWeb(listOf(fake), { error("unexpected credential") }, { error("unexpected refresh") }))
        }
    }

    @Test fun libraryIgnoresPortalMatchesAndKeepsDistinctActiveOpenings() = runBlocking {
        val library = entry("library")
        val cached = listOf(ThirdApp("我的图书馆", "https://example.invalid/not-a-credential", 5))
        suspend fun open() = library.resolveWeb(cached, {
            CredentialTarget("图书馆电子证", "https://example.invalid/library", CredentialLauncher.LIBRARY_ROUTE)
        }, { error("library must not refresh portal list") })!!
        val first = open()
        assertEquals(CredentialLauncher.LIBRARY_ROUTE, first.finalHash)
        assertNotNull(first.openingId)
        assertNotEquals(first.openingId, open().openingId)
        assertNull(library.resolveWeb(cached, { null }, { error("no generic fallback") }))
    }

    @Test fun portalUsesTheRightNonblankMatchAndPrefersTheExistingSingleSignOnRoute() = runBlocking {
        val preferred = "https://example.invalid/xyoauthlogin"
        val cached = listOf(
            ThirdApp("学工系统", "https://example.invalid/wrong", 5),
            ThirdApp("毕业生离校系统", "   ", 5),
            ThirdApp("教务系统", "https://example.invalid/other", 5),
            ThirdApp("教务系统", preferred, 5),
        )
        val grid = AppCatalog.availableGrid(cached)
        assertEquals(1, grid.count { it.key == "jwxt" })
        assertFalse(grid.any { it.key == "graduate" })
        val target = entry("jwxt").resolveWeb(cached, { error("credential") }, { error("cache hit") })!!
        assertEquals(preferred, target.url)
        assertNull(target.openingId)
        assertNull(target.finalHash)
    }

    @Test fun cacheMissRefreshesOnceAndUsesTheRequestedApplicationNotTheFirstResult() = runBlocking {
        val cached = listOf(ThirdApp("就业系统", " ", 5))
        var refreshes = 0
        val target = entry("career").resolveWeb(cached, { error("credential") }) {
            refreshes++
            listOf(ThirdApp("教务系统", "https://example.invalid/other", 5),
                ThirdApp("就业系统", "https://example.invalid/jobs", 5))
        }
        assertEquals(1, refreshes)
        assertEquals("https://example.invalid/jobs", target?.url)
        assertEquals("就业系统", target?.name)
    }

    @Test fun offlineOrMissingPermissionDoesNotOpenAnotherAppOrDropTheChoice() = runBlocking {
        val unavailable = entry("graduate")
        for (response in listOf(null, emptyList(), listOf(ThirdApp("毕业生离校系统", "", 5)))) {
            var attempts = 0
            assertNull(unavailable.resolveWeb(emptyList(), { error("credential") }) { attempts++; response })
            assertEquals(1, attempts)
        }
        assertEquals(unavailable, entry("graduate"))
    }
}
