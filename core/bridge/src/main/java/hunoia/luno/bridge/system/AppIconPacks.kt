package hunoia.luno.bridge.system

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.util.Xml
import androidx.core.content.res.ResourcesCompat
import hunoia.luno.config.model.appearance.AppIconPackSettings
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.ConcurrentHashMap

/**
 * 应用图标包（ADW / Nova / GO / Apex 兼容格式）的唯一平台出口。
 *
 * 只读系统里已安装的图标包 APK：按已知 theme category 发现包，从 `appfilter.xml`
 * 解析 `ComponentInfo{pkg/cls} → drawableName`，再按 drawable 名取包内资源。
 * 不导入本地文件、不修改系统桌面图标。
 *
 * 解析与资源查询都在后台线程消费（调用方是 `AppIcons.drawable`，由图标加载链路在 IO 上调用）；
 * 映射表 / Resources / launcher activity 各自缓存，包变更广播统一失效。
 */
object AppIconPacks {

    /** 已安装的图标包（设置页展示用）。 */
    data class PackInfo(
        val packageName: String,
        val label: String,
        val icon: Drawable?,
    )

    /** 一个包的 appfilter 解析结果。 */
    data class Mapping(
        val packPackage: String,
        val components: Map<String, String>,
    ) {
        /** 包内所有 drawable 名（去重、稳定排序；单 App 覆盖选择器用）。 */
        val drawableNames: List<String> by lazy { components.values.distinct().sorted() }
    }

    /**
     * 已知图标包 category。不同桌面系的包只声明自己那一套，取并集后按包名去重。
     * 这些都是第三方桌面的公开约定，不属于某个具体桌面。
     */
    private val packCategories =
        listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme",
            "com.anddoes.launcher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.smartlauncher.THEME",
        )

    /**
     * 当前生效的图标包设置；由 `:app` 的配置订阅写入（两进程各自写自己那份）。
     * 值变化时清缓存并推进 [AppIcons.iconPackRevision]，让上层图标缓存 / Coil 重新取图。
     */
    @Volatile
    var settings: AppIconPackSettings = AppIconPackSettings()
        set(value) {
            if (field == value) return
            field = value
            AppIcons.iconPackRevision++
            clearCaches()
        }

    private val resourcesCache = LruCache<String, Resources>(4)
    private val mappingCache = LruCache<String, Mapping>(4)
    private val drawableIds = LruCache<String, Int>(256)
    private val launcherComponents = ConcurrentHashMap<String, String>()

    @Volatile
    private var packageObserverRegistered = false

    /** 进程启动时调用一次：包安装 / 更新 / 卸载后让缓存失效。 */
    fun init(context: Context) {
        if (packageObserverRegistered) return
        packageObserverRegistered = true
        runCatching {
            PackageChangeReceiver.register(context.applicationContext) {
                clearCaches()
                AppIcons.iconPackRevision++
            }
        }
    }

    fun clearCaches() {
        resourcesCache.evictAll()
        mappingCache.evictAll()
        drawableIds.evictAll()
        launcherComponents.clear()
    }

    /** 系统里所有可用的图标包（按名称排序，排除 Luno 自己）。 */
    fun installed(context: Context): List<PackInfo> {
        val pm = context.packageManager
        val result = LinkedHashMap<String, PackInfo>()
        for (category in packCategories) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull().orEmpty()
            for (info in resolved) {
                val activity = info.activityInfo ?: continue
                val packageName = activity.packageName ?: continue
                if (packageName == context.packageName || packageName in result) continue
                val label = runCatching { activity.loadLabel(pm).toString() }.getOrDefault(packageName)
                val icon = runCatching { activity.loadIcon(pm) }.getOrNull()
                result[packageName] = PackInfo(packageName, label, icon)
            }
        }
        return result.values.sortedBy { it.label.lowercase() }
    }

    /** 解析（并缓存）某个包的 appfilter；读不到返回 null。 */
    fun mapping(context: Context, packPackage: String): Mapping? {
        mappingCache.get(packPackage)?.let { return it }
        val resources = resourcesFor(context, packPackage) ?: return null
        val parsed = parse(resources, packPackage) ?: return null
        mappingCache.put(packPackage, parsed)
        return parsed
    }

    /** 按 drawable 名从包内取图标；先 drawable 再 mipmap（部分包把图标放 mipmap）。 */
    fun drawable(
        context: Context,
        packPackage: String,
        drawableName: String,
    ): Drawable? {
        val resources = resourcesFor(context, packPackage) ?: return null
        val cacheKey = "$packPackage/$drawableName"
        var id = drawableIds.get(cacheKey) ?: 0
        if (id == 0) {
            id = resources.getIdentifier(drawableName, "drawable", packPackage)
            if (id == 0) id = resources.getIdentifier(drawableName, "mipmap", packPackage)
            if (id == 0) return null
            drawableIds.put(cacheKey, id)
        }
        return runCatching { ResourcesCompat.getDrawable(resources, id, null) }.getOrNull()
    }

    /**
     * 应用图标解析：单 App 覆盖优先 → 全局包 → null（调用方回退系统图标）。
     *
     * [className] 为空时按包解析启动 Activity（appfilter 是 component 级映射）；
     * 分身按 [userId] 走 LauncherApps 取启动 Activity。
     */
    fun resolve(
        context: Context,
        packageName: String,
        className: String,
        userId: Int,
    ): Drawable? {
        val current = settings
        val override = current.overrides[packageName]
        if (override != null) {
            // 显式「系统图标」：不再走全局包。
            val overridePack = override.packPackage
            if (overridePack == null) return null
            override.drawableName?.let { name ->
                drawable(context, overridePack, name)?.let { return it }
            }
            // 覆盖包已卸载 / drawable 失效：继续走全局包，再回退系统图标。
        }
        val packPackage = current.packPackage ?: return null
        val mapping = mapping(context, packPackage) ?: return null
        val cls = className.ifBlank { launcherClassName(context, packageName, userId) } ?: return null
        val drawableName = mapping.components["$packageName/$cls"] ?: return null
        return drawable(context, packPackage, drawableName)
    }

    private fun resourcesFor(
        context: Context,
        packPackage: String,
    ): Resources? {
        resourcesCache.get(packPackage)?.let { return it }
        val resources =
            runCatching { context.packageManager.getResourcesForApplication(packPackage) }
                .getOrNull() ?: return null
        resourcesCache.put(packPackage, resources)
        return resources
    }

    private fun launcherClassName(
        context: Context,
        packageName: String,
        userId: Int,
    ): String? {
        val key = "$packageName@$userId"
        launcherComponents[key]?.let { return it }
        val className =
            runCatching {
                if (userId == 0) {
                    context.packageManager.getLaunchIntentForPackage(packageName)?.component?.className
                } else {
                    null
                }
            }.getOrNull() ?: runCatching {
                val launcherApps =
                    context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
                        ?: return@runCatching null
                val user = AppIcons.userHandle(userId) ?: return@runCatching null
                launcherApps.getActivityList(packageName, user).firstOrNull()?.componentName?.className
            }.getOrNull()
        if (className != null) launcherComponents[key] = className
        return className
    }

    private fun parse(
        resources: Resources,
        packPackage: String,
    ): Mapping? {
        val components = parseComponents(resources, packPackage) ?: return null
        return if (components.isNotEmpty()) Mapping(packPackage, components) else null
    }

    /**
     * 两种来源都要支持：
     * - `res/xml/appfilter.xml` 被 AAPT 编译成二进制 XML，必须走 [Resources.getXml]；
     * - `assets/appfilter.xml` 是原样文本，走 `XmlPullParser.setInput`。
     */
    private fun parseComponents(
        resources: Resources,
        packPackage: String,
    ): Map<String, String>? {
        val xmlId = resources.getIdentifier("appfilter", "xml", packPackage)
        if (xmlId != 0) {
            return runCatching { readItems(resources.getXml(xmlId)) }.getOrNull()
        }
        val stream =
            runCatching { resources.assets.open("appfilter.xml") }
                .getOrElse { runCatching { resources.assets.open("appfilter") }.getOrNull() }
                ?: return null
        return runCatching {
            stream.use { input ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(input, null)
                readItems(parser)
            }
        }.getOrNull()
    }

    private fun readItems(parser: XmlPullParser): Map<String, String> {
        val components = HashMap<String, String>(256)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    normalizeComponent(component)?.let { components[it] = drawable }
                }
            }
            event = parser.next()
        }
        return components
    }

    /** `ComponentInfo{pkg/.Cls}` / `pkg/pkg.Cls` / `pkg/.Cls` → 统一 `pkg/full.Cls`。 */
    internal fun normalizeComponent(raw: String): String? {
        var value = raw.trim()
        if (value.startsWith("ComponentInfo{")) value = value.removePrefix("ComponentInfo{")
        if (value.endsWith("}")) value = value.removeSuffix("}")
        val slash = value.indexOf('/')
        if (slash <= 0 || slash >= value.lastIndex) return null
        val packageName = value.substring(0, slash).trim()
        var className = value.substring(slash + 1).trim()
        if (packageName.isEmpty() || className.isEmpty()) return null
        if (className.startsWith(".")) className = packageName + className
        return "$packageName/$className"
    }
}
