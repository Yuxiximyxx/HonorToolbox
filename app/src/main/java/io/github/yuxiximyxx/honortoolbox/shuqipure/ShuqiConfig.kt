package io.github.yuxiximyxx.honortoolbox.shuqipure

import android.content.Context
import android.net.Uri
import android.os.Bundle

/**
 * 开关表与跨进程通道（v1.11.20 随 ShuqiPure 合入魔方，
 * v1.11.23 升到独立版 v1.0.7 的配置水平：新增章末推广与
 * 夜间自定义颜色两开关、启动页与夜间皮肤名两项字符串
 * 配置及夜间记录双通道落盘；独立版 PureConfig 的移植，
 * 仅包名与 Provider authority 换到工具箱名下。通道范式
 * 为荣耀工具箱 v1.6.5 起的已验范式，SearchAlias 同款）：
 *
 * - 设置 App 侧：开关存本应用 SharedPreferences（镜像）；
 * - [ShuqiConfigProvider] 在本应用进程内读同一份镜像，经
 *   call("get") 把全部开关以 boolean 供出；
 * - hook 侧（书旗进程）：[fetch] 现读并带 3 秒缓存——各 hook 的
 *   决策点都不是逐帧热路径，3 秒足够让「改开关免强停书旗」成立，
 *   又不会每次决策都发 binder 调用。
 *
 * 开关清单（key / 默认值）：
 * - 去广告类默认开：[KEY_AD_SPLASH_COLD]、[KEY_AD_SPLASH_HOT]、
 *   [KEY_AD_READER_INSERT]、[KEY_AD_READER_BANNER]、
 *   [KEY_AD_BOOKSHELF_BANNER]、[KEY_AD_BOOKSHELF_PROMO]
 * - 跟随系统默认开：[KEY_FOLLOW_SYSTEM_NIGHT]
 * - 精简类：[KEY_CLEAN_TAB_BADGES] 默认关；
 *   v1.0.1 新增的点名精简项默认开：[KEY_CLEAN_HIDE_DRAMA_TAB]、
 *   [KEY_CLEAN_HIDE_GUESS_LIKE]、[KEY_CLEAN_HIDE_READER_VIP_BAR]、
 *   [KEY_CLEAN_READER_NAV_BAR]；v1.0.2 再加
 *   [KEY_CLEAN_HIDE_HISTORY_CARD]（默认开）
 * - 底栏页签隐藏默认关（=不隐藏）：[KEY_HIDE_TAB_BOOKSTORE]、
 *   [KEY_HIDE_TAB_WELFARE]、[KEY_HIDE_TAB_CATEGORY]、
 *   [KEY_HIDE_TAB_PERSONAL]
 * - v1.0.3 新增：[KEY_AD_CHAPTER_END_PROMO]（屏蔽章末推广，
 *   默认开，归去广告组）、[KEY_CLEAN_NIGHT_CUSTOM_COLOR]
 *   （夜间可自定义颜色，默认开）
 *
 * 字符串配置（v1.0.3）：启动页 [KEY_STARTUP_TAB] 存目标页签
 * tag（默认 [DEFAULT_STARTUP_TAB] = 书架），与布尔表走同一
 * Bundle 供出，hook 侧用 [fetchStartupTab] 读（同样 3 秒缓存）。
 * - v1.0.5 再加 [KEY_NIGHT_CUSTOM_SKIN]：夜间自定义颜色
 *   选定的皮肤名，由 hook 侧经 Provider 的 set 方法回写
 *   落盘（见 [persistNightCustomSkin]），进程重启后 hook
 *   侧用 [fetchNightCustomSkin] 读回重建快表；空串=无记录。
 */
object ShuqiConfig {

    const val PREFS_NAME = "shuqipure_settings"

    const val KEY_AD_SPLASH_COLD = "ad_splash_cold"
    const val KEY_AD_SPLASH_HOT = "ad_splash_hot"
    const val KEY_AD_READER_INSERT = "ad_reader_insert"
    const val KEY_AD_READER_BANNER = "ad_reader_banner"
    const val KEY_AD_BOOKSHELF_BANNER = "ad_bookshelf_banner"
    const val KEY_AD_BOOKSHELF_PROMO = "ad_bookshelf_promo"
    const val KEY_AD_CHAPTER_END_PROMO = "ad_chapter_end_promo"
    const val KEY_FOLLOW_SYSTEM_NIGHT = "follow_system_night"
    const val KEY_CLEAN_TAB_BADGES = "clean_tab_badges"
    const val KEY_CLEAN_HIDE_DRAMA_TAB = "clean_hide_drama_tab"
    const val KEY_CLEAN_HIDE_GUESS_LIKE = "clean_hide_guess_like"
    const val KEY_CLEAN_HIDE_HISTORY_CARD = "clean_hide_history_card"
    const val KEY_CLEAN_HIDE_READER_VIP_BAR = "clean_hide_reader_vip_bar"
    const val KEY_CLEAN_READER_NAV_BAR = "clean_reader_nav_bar"
    const val KEY_CLEAN_NIGHT_CUSTOM_COLOR = "clean_night_custom_color"

    /** 夜间自定义颜色选定的皮肤名（字符串配置，hook 回写落盘）；空串 = 无记录。 */
    const val KEY_NIGHT_CUSTOM_SKIN = "night_custom_skin"

    /** 启动页（字符串配置）：值为底栏页签 tag，默认书架。 */
    const val KEY_STARTUP_TAB = "startup_tab"
    const val DEFAULT_STARTUP_TAB = "tag_bookshelf"
    const val KEY_HIDE_TAB_BOOKSTORE = "hide_tab_bookstore"
    const val KEY_HIDE_TAB_WELFARE = "hide_tab_welfare"
    const val KEY_HIDE_TAB_CATEGORY = "hide_tab_category"
    const val KEY_HIDE_TAB_PERSONAL = "hide_tab_personal"

    /** 全部开关与默认值（顺序即设置页展示顺序）。 */
    val DEFAULTS: Map<String, Boolean> = linkedMapOf(
        KEY_AD_SPLASH_COLD to true,
        KEY_AD_SPLASH_HOT to true,
        KEY_AD_READER_INSERT to true,
        KEY_AD_READER_BANNER to true,
        KEY_AD_BOOKSHELF_BANNER to true,
        KEY_AD_BOOKSHELF_PROMO to true,
        KEY_AD_CHAPTER_END_PROMO to true,
        KEY_FOLLOW_SYSTEM_NIGHT to true,
        KEY_CLEAN_TAB_BADGES to false,
        KEY_CLEAN_HIDE_DRAMA_TAB to true,
        KEY_CLEAN_HIDE_GUESS_LIKE to true,
        KEY_CLEAN_HIDE_HISTORY_CARD to true,
        KEY_CLEAN_HIDE_READER_VIP_BAR to true,
        KEY_CLEAN_READER_NAV_BAR to true,
        KEY_CLEAN_NIGHT_CUSTOM_COLOR to true,
        KEY_HIDE_TAB_BOOKSTORE to false,
        KEY_HIDE_TAB_WELFARE to false,
        KEY_HIDE_TAB_CATEGORY to false,
        KEY_HIDE_TAB_PERSONAL to false,
    )

    const val PROVIDER_AUTHORITY = "io.github.yuxiximyxx.honortoolbox.shuqipure"
    const val PROVIDER_METHOD_GET = "get"
    const val PROVIDER_METHOD_SET_NIGHT_SKIN = "set_night_skin"

    private val PROVIDER_URI: Uri = Uri.parse("content://$PROVIDER_AUTHORITY")

    private const val CACHE_TTL_MS = 3000L

    // ---------- 设置 App 侧（镜像偏好） ----------

    fun readAll(context: Context): Map<String, Boolean> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val out = LinkedHashMap<String, Boolean>(DEFAULTS.size)
        for ((key, def) in DEFAULTS) out[key] = prefs.getBoolean(key, def)
        return out
    }

    fun write(context: Context, key: String, value: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(key, value).apply()
    }

    /** 设置 App 侧读启动页 tag（设置页与 Provider 共用）。 */
    fun readStartupTab(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_STARTUP_TAB, DEFAULT_STARTUP_TAB)
            ?: DEFAULT_STARTUP_TAB
    }

    fun writeStartupTab(context: Context, tag: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_STARTUP_TAB, tag).apply()
    }

    /** 设置 App / Provider 侧读夜间自定义皮肤记录（无记录返回空串）。 */
    fun readNightCustomSkin(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_NIGHT_CUSTOM_SKIN, "") ?: ""
    }

    /** 落盘夜间自定义皮肤记录；skin 为 null 或空串即清除记录。 */
    fun writeNightCustomSkin(context: Context, skin: String?) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (skin.isNullOrEmpty()) editor.remove(KEY_NIGHT_CUSTOM_SKIN)
        else editor.putString(KEY_NIGHT_CUSTOM_SKIN, skin)
        // v1.0.6：apply() 的异步刷盘在 Provider 进程被回收时有
        // 丢失窗口，改 commit() 同步落盘——这条写不在热路径。
        editor.commit()
    }

    // ---------- hook 侧（Provider 现读 + 缓存） ----------

    @Volatile
    private var cache: Map<String, Boolean>? = null

    @Volatile
    private var cacheAtMs: Long = 0L

    /** 取当前开关表；Provider 读不到时用默认值（与设置页首屏一致）。 */
    fun fetch(context: Context): Map<String, Boolean> {
        val now = System.currentTimeMillis()
        val hit = cache
        if (hit != null && now - cacheAtMs < CACHE_TTL_MS) return hit
        val fresh = readFromProvider(context) ?: DEFAULTS
        cache = fresh
        cacheAtMs = now
        return fresh
    }

    fun enabled(context: Context, key: String): Boolean =
        fetch(context)[key] ?: DEFAULTS[key] ?: false

    @Volatile
    private var startupTabCache: String? = null

    @Volatile
    private var startupTabCacheAtMs: Long = 0L

    /** hook 侧读启动页 tag；与布尔表同一 Bundle、同一 3 秒缓存口径。 */
    fun fetchStartupTab(context: Context): String {
        val now = System.currentTimeMillis()
        val hit = startupTabCache
        if (hit != null && now - startupTabCacheAtMs < CACHE_TTL_MS) return hit
        val fresh = try {
            val bundle: Bundle? = context.contentResolver.call(
                PROVIDER_URI, PROVIDER_METHOD_GET, null, null,
            )
            bundle?.getString(KEY_STARTUP_TAB) ?: DEFAULT_STARTUP_TAB
        } catch (t: Throwable) {
            DEFAULT_STARTUP_TAB
        }
        startupTabCache = fresh
        startupTabCacheAtMs = now
        return fresh
    }

    @Volatile
    private var nightSkinCache: String? = null

    @Volatile
    private var nightSkinCacheAtMs: Long = 0L

    // ---------- 夜间皮肤记录双通道（v1.0.6） ----------
    //
    // v1.0.5 只走 Provider 一条通道且写后不校验，真机恢复
    // 失败后无从分辨断在写、读还是触发。本版双写双读：
    // 通道一仍是 Provider（镜像偏好）；通道二是宿主私有
    // 文件——hook 就跑在宿主进程里（宿主 UID），可对宿主
    // filesDir 同步写读，不经任何 IPC，进程重启后仍在。
    // persist 时两路都写、写完立刻两路读回比对（由调用方
    // 打日志）；fetch 时文件优先（本地同步读、无缓存过期
    // 问题）、文件空再走 Provider（3 秒缓存）。

    private fun nightSkinFile(context: Context): java.io.File =
        java.io.File(context.filesDir, "shuqipure_night_skin.txt")

    /** 同步写宿主私有文件通道；skin 空 = 删文件。返回写后读回值（失败返回 null）。 */
    private fun writeNightSkinFile(context: Context, skin: String?): String? {
        return try {
            val file = nightSkinFile(context)
            if (skin.isNullOrEmpty()) {
                if (file.exists()) file.delete()
                ""
            } else {
                file.writeText(skin)
                file.readText().trim()
            }
        } catch (t: Throwable) {
            null
        }
    }

    /** 读宿主私有文件通道；无记录/失败返回空串。 */
    private fun readNightSkinFile(context: Context): String {
        return try {
            val file = nightSkinFile(context)
            if (file.exists()) file.readText().trim() else ""
        } catch (t: Throwable) {
            ""
        }
    }

    /** 无缓存直读 Provider 供出的记录（写后读回校验专用）。失败返回 null。 */
    fun readNightCustomSkinDirect(context: Context): String? {
        return try {
            val bundle: Bundle? = context.contentResolver.call(
                PROVIDER_URI, PROVIDER_METHOD_GET, null, null,
            )
            bundle?.getString(KEY_NIGHT_CUSTOM_SKIN) ?: ""
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * hook 侧读夜间自定义皮肤记录；无记录返回 null。
     * 文件通道优先（同步本地读），文件空再走 Provider
     * （与布尔表同一 Bundle、同一 3 秒缓存口径）。
     */
    fun fetchNightCustomSkin(context: Context): String? {
        val fileVal = readNightSkinFile(context)
        if (fileVal.isNotEmpty()) return fileVal
        val now = System.currentTimeMillis()
        val hit = nightSkinCache
        if (hit != null && now - nightSkinCacheAtMs < CACHE_TTL_MS) {
            return hit.takeIf { it.isNotEmpty() }
        }
        val fresh = try {
            val bundle: Bundle? = context.contentResolver.call(
                PROVIDER_URI, PROVIDER_METHOD_GET, null, null,
            )
            bundle?.getString(KEY_NIGHT_CUSTOM_SKIN) ?: ""
        } catch (t: Throwable) {
            ""
        }
        nightSkinCache = fresh
        nightSkinCacheAtMs = now
        return fresh.takeIf { it.isNotEmpty() }
    }

    /**
     * hook 侧回写落盘夜间皮肤记录（skin = null 即清除）：
     * Provider 与宿主私有文件双写，写完两路读回，返回
     * (provider 读回, 文件读回) 供调用方打校验日志——
     * 任一路读回与写入一致即视为落盘成功（恢复侧双读、
     * 任一命中即用）。同时更新本进程缓存。
     */
    fun persistNightCustomSkin(context: Context, skin: String?): Pair<String?, String?> {
        try {
            context.contentResolver.call(
                PROVIDER_URI, PROVIDER_METHOD_SET_NIGHT_SKIN, skin ?: "", null,
            )
        } catch (t: Throwable) {
            // Provider 写失败不单独致命：文件通道兜底
        }
        val fileReadback = writeNightSkinFile(context, skin)
        val providerReadback = readNightCustomSkinDirect(context)
        nightSkinCache = skin ?: ""
        nightSkinCacheAtMs = System.currentTimeMillis()
        return providerReadback to fileReadback
    }

    private fun readFromProvider(context: Context): Map<String, Boolean>? {
        return try {
            val bundle: Bundle? = context.contentResolver.call(
                PROVIDER_URI, PROVIDER_METHOD_GET, null, null,
            )
            if (bundle == null) return null
            val out = LinkedHashMap<String, Boolean>(DEFAULTS.size)
            for ((key, def) in DEFAULTS) out[key] = bundle.getBoolean(key, def)
            out
        } catch (t: Throwable) {
            null
        }
    }
}
