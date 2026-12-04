package io.github.yuxiximyxx.honortoolbox.shuqipure

import android.content.Context
import android.net.Uri
import android.os.Bundle

/**
 * 开关表与跨进程通道（v1.11.20 随 ShuqiPure 合入；独立版
 * PureConfig 的逐字移植，仅包名与 Provider authority 换到
 * 工具箱名下。通道范式为荣耀工具箱 v1.6.5 起的已验范式，
 * SearchAlias 同款）：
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
 *   [KEY_CLEAN_HIDE_HISTORY_CARD]（默认开）。
 *   v1.11.22 起 [KEY_CLEAN_READER_NAV_BAR] 键名不变、
 *   语义扩权为全应用导航条沉浸（全局层 + 阅读页强化层
 *   共用此开关），设置页文案改为「导航条沉浸（全局）」。
 * - 底栏页签隐藏默认关（=不隐藏）：[KEY_HIDE_TAB_BOOKSTORE]、
 *   [KEY_HIDE_TAB_WELFARE]、[KEY_HIDE_TAB_CATEGORY]、
 *   [KEY_HIDE_TAB_PERSONAL]
 */
object ShuqiConfig {

    const val PREFS_NAME = "shuqipure_settings"

    const val KEY_AD_SPLASH_COLD = "ad_splash_cold"
    const val KEY_AD_SPLASH_HOT = "ad_splash_hot"
    const val KEY_AD_READER_INSERT = "ad_reader_insert"
    const val KEY_AD_READER_BANNER = "ad_reader_banner"
    const val KEY_AD_BOOKSHELF_BANNER = "ad_bookshelf_banner"
    const val KEY_AD_BOOKSHELF_PROMO = "ad_bookshelf_promo"
    const val KEY_FOLLOW_SYSTEM_NIGHT = "follow_system_night"
    const val KEY_CLEAN_TAB_BADGES = "clean_tab_badges"
    const val KEY_CLEAN_HIDE_DRAMA_TAB = "clean_hide_drama_tab"
    const val KEY_CLEAN_HIDE_GUESS_LIKE = "clean_hide_guess_like"
    const val KEY_CLEAN_HIDE_HISTORY_CARD = "clean_hide_history_card"
    const val KEY_CLEAN_HIDE_READER_VIP_BAR = "clean_hide_reader_vip_bar"
    const val KEY_CLEAN_READER_NAV_BAR = "clean_reader_nav_bar"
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
        KEY_FOLLOW_SYSTEM_NIGHT to true,
        KEY_CLEAN_TAB_BADGES to false,
        KEY_CLEAN_HIDE_DRAMA_TAB to true,
        KEY_CLEAN_HIDE_GUESS_LIKE to true,
        KEY_CLEAN_HIDE_HISTORY_CARD to true,
        KEY_CLEAN_HIDE_READER_VIP_BAR to true,
        KEY_CLEAN_READER_NAV_BAR to true,
        KEY_HIDE_TAB_BOOKSTORE to false,
        KEY_HIDE_TAB_WELFARE to false,
        KEY_HIDE_TAB_CATEGORY to false,
        KEY_HIDE_TAB_PERSONAL to false,
    )

    const val PROVIDER_AUTHORITY = "io.github.yuxiximyxx.honortoolbox.shuqipure"
    const val PROVIDER_METHOD_GET = "get"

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
