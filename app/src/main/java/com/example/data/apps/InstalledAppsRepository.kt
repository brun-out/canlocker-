package com.example.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val icon: ImageBitmap?
)

/**
 * Loads launchable applications asynchronously off the main thread and caches
 * bounded 96x96 ImageBitmaps in memory for smooth LazyColumn scrolling.
 */
class InstalledAppsRepository(
    private val context: Context
) {
    private val packageManager: PackageManager = context.packageManager
    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()
    private val labelCache = ConcurrentHashMap<String, String>()
    private val loadMutex = Mutex()
    @Volatile
    private var cachedApps: List<InstalledAppItem>? = null

    suspend fun getLaunchableApps(forceRefresh: Boolean = false): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            loadMutex.withLock {
                if (!forceRefresh) {
                    cachedApps?.let { return@withLock it }
                }

                val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }

                val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.queryIntentActivities(
                        launcherIntent,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
                }

                val ownPackage = context.packageName
                val seenPackages = HashSet<String>(resolveInfos.size)
                val items = ArrayList<InstalledAppItem>(resolveInfos.size)

                for (info in resolveInfos) {
                    val activityInfo = info.activityInfo ?: continue
                    val pkg = activityInfo.packageName ?: continue
                    if (pkg == ownPackage || !seenPackages.add(pkg)) continue

                    val appInfo = activityInfo.applicationInfo
                    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val label = info.loadLabel(packageManager)?.toString()?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: pkg

                    labelCache[pkg] = label
                    val iconBitmap = iconCache[pkg] ?: runCatching {
                        val drawable = info.loadIcon(packageManager)
                        drawableToImageBitmap(drawable, ICON_SIZE_PX)
                    }.getOrNull()?.also { iconCache[pkg] = it }

                    items.add(
                        InstalledAppItem(
                            packageName = pkg,
                            appName = label,
                            isSystemApp = isSystem,
                            icon = iconBitmap
                        )
                    )
                }

                val sorted = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.appName })
                cachedApps = sorted
                sorted
            }
        }

    fun getAppLabel(packageName: String): String {
        labelCache[packageName]?.let { return it }
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            val label = packageManager.getApplicationLabel(appInfo).toString()
            labelCache[packageName] = label
            label
        }.getOrDefault(packageName)
    }

    fun getCachedIcon(packageName: String): ImageBitmap? {
        iconCache[packageName]?.let { return it }
        return runCatching {
            val drawable = packageManager.getApplicationIcon(packageName)
            drawableToImageBitmap(drawable, ICON_SIZE_PX).also { iconCache[packageName] = it }
        }.getOrNull()
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width <= sizePx * 2 && bmp.height <= sizePx * 2) {
                return bmp.asImageBitmap()
            }
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }

    companion object {
        private const val ICON_SIZE_PX = 96
    }
}
