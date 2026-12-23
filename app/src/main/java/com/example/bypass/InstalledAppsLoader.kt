package com.example.bypass

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads installed Android applications and lazily caches resized app icons off the main thread
 * so the App Bypass list scrolls smoothly even with hundreds of packages installed.
 */
object InstalledAppsLoader {

    private const val ICON_SIZE_PX = 96
    private val iconCache = LruCache<String, ImageBitmap>(180)

    suspend fun loadAllInstalledApps(context: Context): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val selfPackage = context.packageName

            val launcherPackages = runCatching {
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(mainIntent, 0)
                }
                resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
            }.getOrDefault(emptySet())

            val installed = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledApplications(
                        PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(PackageManager.GET_META_DATA)
                }
            }.getOrDefault(emptyList())

            val byPackage = linkedMapOf<String, InstalledAppInfo>()
            installed.forEach { info ->
                val pkg = info.packageName ?: return@forEach
                if (pkg == selfPackage) return@forEach
                val label = runCatching { pm.getApplicationLabel(info)?.toString()?.trim() }
                    .getOrNull()
                    .orEmpty()
                    .ifBlank { pkg }
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                byPackage[pkg] = InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isSystemApp = isSystem,
                    hasLauncherActivity = pkg in launcherPackages
                )
            }

            // Ensure launcher apps are always included even if restricted visibility affected metadata query
            launcherPackages.forEach { pkg ->
                if (pkg != selfPackage && pkg !in byPackage) {
                    runCatching {
                        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getApplicationInfo(pkg, 0)
                        }
                        val label = pm.getApplicationLabel(info)?.toString()?.trim().orEmpty().ifBlank { pkg }
                        val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                            (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                        byPackage[pkg] = InstalledAppInfo(
                            packageName = pkg,
                            label = label,
                            isSystemApp = isSystem,
                            hasLauncherActivity = true
                        )
                    }
                }
            }

            byPackage.values.sortedWith(
                compareBy<InstalledAppInfo> { it.isSystemApp }
                    .thenBy { it.label.lowercase() }
            )
        }

    suspend fun loadAppIcon(context: Context, packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = drawableToBitmap(drawable, ICON_SIZE_PX).asImageBitmap()
                iconCache.put(packageName, bitmap)
                bitmap
            }.getOrNull()
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            return if (src.width == sizePx && src.height == sizePx) src
            else Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
