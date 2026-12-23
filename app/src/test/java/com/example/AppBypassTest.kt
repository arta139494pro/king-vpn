package com.example

import com.example.bypass.AppBypassListHelper
import com.example.bypass.InstalledAppInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppBypassTest {

    private val sampleApps = listOf(
        InstalledAppInfo("com.android.settings", "Settings", isSystemApp = true, hasLauncherActivity = true),
        InstalledAppInfo("com.android.systemui", "System UI", isSystemApp = true, hasLauncherActivity = false),
        InstalledAppInfo("com.example.bank", "My Bank", isSystemApp = false, hasLauncherActivity = true),
        InstalledAppInfo("org.telegram.messenger", "Telegram", isSystemApp = false, hasLauncherActivity = true),
        InstalledAppInfo("com.google.android.youtube", "YouTube", isSystemApp = false, hasLauncherActivity = true)
    )

    @Test
    fun filterAndSortPinsSelectedFirstThenUserThenSystem() {
        val result = AppBypassListHelper.filterAndSort(
            apps = sampleApps,
            query = "",
            selectedPackages = setOf("com.android.systemui", "com.google.android.youtube"),
            includeSystemApps = true
        )
        assertEquals(
            listOf(
                "com.google.android.youtube",
                "com.android.systemui",
                "com.example.bank",
                "org.telegram.messenger",
                "com.android.settings"
            ),
            result.map { it.packageName }
        )
    }

    @Test
    fun filterMatchesLabelAndPackageCaseInsensitively() {
        val byLabel = AppBypassListHelper.filterAndSort(sampleApps, "tele", emptySet())
        assertEquals(listOf("org.telegram.messenger"), byLabel.map { it.packageName })

        val byPkg = AppBypassListHelper.filterAndSort(sampleApps, "BANK", emptySet())
        assertEquals(listOf("com.example.bank"), byPkg.map { it.packageName })
    }

    @Test
    fun hideSystemAppsStillKeepsAlreadySelectedSystemAppVisible() {
        val result = AppBypassListHelper.filterAndSort(
            apps = sampleApps,
            query = "",
            selectedPackages = setOf("com.android.settings"),
            includeSystemApps = false
        )
        assertEquals(
            listOf(
                "com.android.settings",
                "com.example.bank",
                "org.telegram.messenger",
                "com.google.android.youtube"
            ),
            result.map { it.packageName }
        )
    }

    @Test
    fun selectAndDeselectAllVisiblePreserveHiddenSelections() {
        val initialSelection = setOf("com.android.settings")
        val visible = AppBypassListHelper.filterAndSort(
            apps = sampleApps,
            query = "bank",
            selectedPackages = initialSelection,
            includeSystemApps = true
        )
        val afterSelectAll = AppBypassListHelper.selectAllVisible(initialSelection, visible)
        assertEquals(setOf("com.android.settings", "com.example.bank"), afterSelectAll)

        val afterDeselectAll = AppBypassListHelper.deselectAllVisible(afterSelectAll, visible)
        assertEquals(setOf("com.android.settings"), afterDeselectAll)
    }
}
