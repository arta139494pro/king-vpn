package com.example.bypass

/**
 * Lightweight metadata for an installed Android application shown in App Bypass.
 */
data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val hasLauncherActivity: Boolean
)

/**
 * Pure filtering and sorting helpers for the App Bypass list.
 * Keeps selected apps pinned at the top, followed by user apps, then system apps.
 */
object AppBypassListHelper {

    fun filterAndSort(
        apps: List<InstalledAppInfo>,
        query: String,
        selectedPackages: Set<String>,
        includeSystemApps: Boolean = true
    ): List<InstalledAppInfo> {
        val normalizedQuery = query.trim().lowercase()
        return apps
            .filter { app ->
                val matchesCategory = includeSystemApps || !app.isSystemApp || app.packageName in selectedPackages
                val matchesQuery = normalizedQuery.isEmpty() ||
                    app.label.lowercase().contains(normalizedQuery) ||
                    app.packageName.lowercase().contains(normalizedQuery)
                matchesCategory && matchesQuery
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in selectedPackages }
                    .thenBy { it.isSystemApp }
                    .thenBy { it.label.lowercase() }
                    .thenBy { it.packageName.lowercase() }
            )
    }

    /**
     * Merges a "Select All" action for only the currently visible filtered rows without
     * unintentionally wiping already-selected hidden apps.
     */
    fun selectAllVisible(
        currentSelection: Set<String>,
        visibleApps: List<InstalledAppInfo>
    ): Set<String> = currentSelection + visibleApps.map { it.packageName }

    /**
     * Removes only the currently visible filtered rows from selection.
     */
    fun deselectAllVisible(
        currentSelection: Set<String>,
        visibleApps: List<InstalledAppInfo>
    ): Set<String> = currentSelection - visibleApps.map { it.packageName }.toSet()
}
