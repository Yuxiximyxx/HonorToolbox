package io.github.yuxiximyxx.honortoolbox.shuqipure

import android.app.Activity
import android.app.AndroidAppHelper
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.TabHost
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 书旗净化（适配书旗 12.7.3.271 / vc350）：去广告 + 界面精简
 * + 跟随系统日夜模式。分析证据见仓内 docs/analysis.md。
 *
 * v1.0.1 新增五项（均为小乐框选点名，证据见 docs/analysis.md
 * 第 9~13 节，目标类/方法/字段均经 dexdump 核对 dex 真名）：
 * 隐藏追剧页签、隐藏猜你喜欢、隐藏阅读页会员横条、
 * 阅读页显示系统导航条并沉浸、底栏页签自定义隐藏。
 *
 * v1.0.2 两项（证据见 docs/analysis.md 第 14~15 节）：
 * 隐藏书架「去【历史】」入口卡（数据层摘除）；阅读页导航条
 * 改全路径覆盖（v1.0.1 只拦 ReadViewManager 一个视图、且没
 * 摘 IMMERSIVE 位、show 时机又赶在宿主 post 的重设 runnable
 * 之前，真机未生效）——本版按阅读窗口登记 + 任意承载视图的
 * flags 改写 + InsetsController.hide 拦截 + 获焦/恢复后
 * 延迟补设四路并行，每路日志带 path 标记。
 *
 * v1.0.3 五项（证据见 docs/analysis.md 第 17~21 节）：
 * 导航条沉浸扩到全局（12b 节，先法医后施工：补
 * FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS、段评窗口背景压透明、
 * 宿主 insets 监听给段评容器垫的 bottom padding 压回 0，
 * 另带 path=probe 回读打点）；启动页自定义（15 节，冷启
 * 落书城的根因是宿主 getDefaultTagName 缺省值）；屏蔽章末
 * 推广（16 节，拦短剧卡插入判定入口）；夜间可自定义颜色
 * （17 节，夜间选主题会被通用换肤入口切回日间——在换肤
 * 漏斗拦翻转、阅读色板在皮肤资源层按所选皮肤取值）；
 * 阅读路径开销自查修正并入 12 节（flags 快速路径、判定
 * 缓存、补设去重）。
 *
 * v1.0.6 两项（证据见 docs/analysis.md 第 25、26 节）：
 * 章末切章卡顿法医——两吞噬点加频次计数/耗时打点与章
 * 切换锚点（静态结论：章级事件触发、无重试放大）；夜间
 * 自定义颜色持久化真机失败重修——落盘改 Provider + 宿主
 * 私有文件双通道、写后读回校验，恢复加阅读页 onResume
 * 第二恢复点与全程 check 打点。
 *
 * 纪律（WeTypeEnterSend 教训）：
 * - 每条 hook 独立安装、独立 try/catch：某条目标类/方法解析失败
 *   只废它自己并打日志，绝不带崩其余 hook，更不许把宿主带崩；
 * - 全部 fail-open：hook 内的任何异常都吞掉放行宿主原行为，
 *   模块失效时书旗与原版完全一致；
 * - 开关经 [ShuqiConfig] 走 Provider 直供（3 秒缓存），改开关
 *   不用强停书旗（最迟 3 秒在下个决策点生效）。
 *
 * 作用域：仅 com.shuqi.controller。会员解锁由 HookVip 负责，
 * 本模块不碰任何会员逻辑。
 *
 * v1.11.20 合入魔方、v1.11.22 全局层先行移植；v1.11.23
 * （魔方）整体升到独立版 v1.0.7 水平：全局导航条法医修正
 * 版、启动页自定义、章末推广全堵、夜间可自定义颜色全套、
 * 卡顿节流与章末五入口打点随版带入。底座适配：入口改由
 * ToolboxHook 按宿主包名分发到 [install]、配置走工具箱
 * 侧 [ShuqiConfig] / [ShuqiConfigProvider]、日志走魔方
 * 双通道；无总开关、各功能开关即门控，不经 FeatureGate
 * （同 SearchAlias/BetterHeybox 合入口径）。证据见
 * ShuqiPure 仓 docs/analysis.md 第 17~28 节。独立版的
 * 配置不迁移，需在魔方书旗子页里重设；装后停用独立版
 * ShuqiPure 防双重 hook。
 */
object ShuqiPureHook {

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET_PACKAGE) return
        val cl = lpparam.classLoader
        log("hook loading in ${lpparam.packageName}")
        install("splash_cold") { hookSplashCold(cl) }
        install("splash_hot") { hookSplashHot(cl) }
        install("reader_insert") { hookReaderInsert(cl) }
        install("reader_banner") { hookReaderBanner(cl) }
        install("bookshelf_banner") { hookBookshelfBanner(cl) }
        install("bookshelf_promo") { hookBookshelfPromo(cl) }
        install("follow_night") { hookFollowNight(cl) }
        install("tab_badges") { hookTabBadges(cl) }
        install("drama_tab") { hookDramaTab(cl) }
        install("guess_like") { hookGuessLike(cl) }
        install("history_card") { hookHistoryCard(cl) }
        install("reader_vip_bar") { hookReaderVipBar(cl) }
        install("reader_nav_bar") { hookReaderNavBar(cl) }
        install("tab_hide") { hookTabHide(cl) }
        install("global_nav_bar") { hookGlobalNavBar(cl) }
        install("startup_tab") { hookStartupTab(cl) }
        install("chapter_end_promo") { hookChapterEndPromo(cl) }
        install("night_custom_color") { hookNightCustomColor(cl) }
    }

    // ---------- 基础设施 ----------

    private fun install(name: String, block: () -> Unit) {
        try {
            block()
            log("hook $name installed")
        } catch (t: Throwable) {
            log("hook $name FAILED: ${t.javaClass.name}: ${t.message}")
        }
    }

    private fun log(msg: String) {
        // 魔方双通道：logcat 与 LSPosed 日志各写一份，
        // [ShuqiPure] 标记与 path 打点与独立版一致保留。
        try {
            Log.i("ShuqiPure", msg)
        } catch (t: Throwable) {
            // ignore
        }
        try {
            XposedBridge.log("[ShuqiPure] $msg")
        } catch (t: Throwable) {
            // ignore
        }
    }

    /** 当前开关值；拿不到 Application 时回落默认值（与设置页首屏一致）。 */
    private fun cfg(key: String): Boolean {
        val ctx: Context? = try {
            AndroidAppHelper.currentApplication()
        } catch (t: Throwable) {
            null
        }
        return if (ctx != null) ShuqiConfig.enabled(ctx, key)
        else ShuqiConfig.DEFAULTS[key] ?: false
    }

    private fun appCtx(): Context? = try {
        AndroidAppHelper.currentApplication()
    } catch (t: Throwable) {
        null
    }

    /** 一次性日志去重表（同一 key 只打一行，防热路径刷屏）。 */
    private val onceLogged: MutableSet<String> =
        Collections.synchronizedSet(HashSet())

    private fun logOnce(key: String, msg: String) {
        if (onceLogged.add(key)) log(msg)
    }

    // ---------- 1. 冷启开屏广告 ----------

    /**
     * SplashPage#N() 仅凭 com.shuqi.splash.a#g()（策略数据就绪）
     * 决定是否展示冷启开屏；让它恒 false，宿主自己走无广告分支。
     */
    private fun hookSplashCold(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.splash.a", cl)
        XposedBridge.hookAllMethods(clazz, "g", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_AD_SPLASH_COLD)) param.setResult(false)
                } catch (t: Throwable) {
                    log("splash_cold decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 2. 热启/解锁开屏广告 ----------

    /** HotSplashActivity 进门即 finish（它自身的早退路径同款）。 */
    private fun hookSplashHot(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.splash.HotSplashActivity", cl)
        XposedHelpers.findAndHookMethod(
            clazz, "onCreate", Bundle::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_SPLASH_HOT)) {
                            (param.thisObject as? Activity)?.finish()
                            log("hot splash finished on create")
                        }
                    } catch (t: Throwable) {
                        log("splash_hot decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 3. 阅读器动态插页广告 ----------

    /**
     * com.shuqi.reader.ad.b#e0 是阅读器动态插页的拦截器闸门，
     * 恒返回 ACTION_NOT_INSERT（宿主自带的「替换成正文」分支）。
     */
    private fun hookReaderInsert(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.reader.ad.b", cl)
        val actionClass = XposedHelpers.findClass(
            "com.shuqi.reader.ad.DynamicInsertAdPageInterceptor\$InterceptAction", cl,
        )
        val notInsert = actionClass.enumConstants?.firstOrNull {
            (it as? Enum<*>)?.name == "ACTION_NOT_INSERT"
        } ?: throw IllegalStateException("ACTION_NOT_INSERT not found")
        XposedBridge.hookAllMethods(clazz, "e0", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_AD_READER_INSERT)) {
                        param.setResult(notInsert)
                    }
                } catch (t: Throwable) {
                    log("reader_insert decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 4. 阅读器横幅广告 ----------

    /** ReadBannerAdContainerView#h 是横幅绑定入口，跳过即不渲染。 */
    private fun hookReaderBanner(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.reader.ad.ReadBannerAdContainerView", cl,
        )
        val adDataClass = XposedHelpers.findClass(
            "com.aliwx.android.ad.data.NativeAdData", cl,
        )
        XposedHelpers.findAndHookMethod(
            clazz, "h", adDataClass, String::class.java,
            android.view.ViewGroup::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_READER_BANNER)) param.setResult(null)
                    } catch (t: Throwable) {
                        log("reader_banner decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 5. 书架横幅广告 ----------

    /** BsBannerAdContainer#w 是书架 header 广告的数据绑定入口。 */
    private fun hookBookshelfBanner(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.bookshelf.ad.ui.BsBannerAdContainer", cl,
        )
        val adDataClass = XposedHelpers.findClass(
            "com.aliwx.android.ad.data.NativeAdData", cl,
        )
        XposedHelpers.findAndHookMethod(
            clazz, "w", adDataClass,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_BOOKSHELF_BANNER)) param.setResult(null)
                    } catch (t: Throwable) {
                        log("bookshelf_banner decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 6. 书架推广横幅 ----------

    /** HomeBookShelfState#showGenerAndBannerInfo 是书架推广横幅的展示入口。 */
    private fun hookBookshelfPromo(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.bookshelf.home.HomeBookShelfState", cl,
        )
        XposedHelpers.findAndHookMethod(
            clazz, "showGenerAndBannerInfo",
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (cfg(ShuqiConfig.KEY_AD_BOOKSHELF_PROMO)) param.setResult(null)
                    } catch (t: Throwable) {
                        log("bookshelf_promo decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 7. 跟随系统日夜模式 ----------

    /**
     * 宿主自带跟随引擎（nf.a#b），门控是落盘键的读取口
     * com.shuqi.common.i#A()（默认 false）。模块开关开时让 A()
     * 恒 true，宿主引擎即在每个 Activity 创建时按系统状态对齐、
     * 系统切换时经 onConfigurationChanged 实时跟随——全程走宿主
     * 自己的切换入口（SkinHelper 皮肤切换），本模块不碰资源。
     * 另对 nf.a#b 前后做皮肤夜间态对比，变化时打一行跟随日志。
     */
    private fun hookFollowNight(cl: ClassLoader) {
        val settings = XposedHelpers.findClass("com.shuqi.common.i", cl)
        XposedBridge.hookAllMethods(settings, "A", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_FOLLOW_SYSTEM_NIGHT)) param.setResult(true)
                } catch (t: Throwable) {
                    log("follow_night gate failed: ${t.message}")
                }
            }
        })

        val skinHelper = XposedHelpers.findClass(
            "com.shuqi.platform.skin.SkinHelper", cl,
        )
        val engine = XposedHelpers.findClass("nf.a", cl)
        XposedBridge.hookAllMethods(engine, "b", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    val activity = param.args.getOrNull(0) as? Activity ?: return
                    val night = XposedHelpers.callStaticMethod(
                        skinHelper, "n0", activity,
                    ) as? Boolean
                    if (night != null) {
                        param.setObjectExtra(EXTRA_SKIN_NIGHT_BEFORE, night)
                    }
                } catch (t: Throwable) {
                    // 观测失败不影响跟随本身，静默
                }
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    if (!cfg(ShuqiConfig.KEY_FOLLOW_SYSTEM_NIGHT)) return
                    val before = param.getObjectExtra(EXTRA_SKIN_NIGHT_BEFORE)
                        as? Boolean ?: return
                    val activity = param.args.getOrNull(0) as? Activity ?: return
                    val config = param.args.getOrNull(1) as? Configuration ?: return
                    val after = XposedHelpers.callStaticMethod(
                        skinHelper, "n0", activity,
                    ) as? Boolean ?: return
                    if (before != after) {
                        val systemNight =
                            (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                                Configuration.UI_MODE_NIGHT_YES
                        log(
                            "follow system: system=${if (systemNight) "night" else "day"}" +
                                " -> applied (skin night=$after)",
                        )
                    }
                } catch (t: Throwable) {
                    // 观测失败不影响跟随本身，静默
                }
            }
        })
    }

    // ---------- 8. 底栏角标/红点精简 ----------

    /**
     * HomeTabHostView 的 T/U/V 分别驱动底栏「new」标记、数字角标、
     * 未读计数的显隐状态；开关开时把入参改成隐藏。
     */
    private fun hookTabBadges(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.home.HomeTabHostView", cl)
        val boolHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_CLEAN_TAB_BADGES) && param.args.size >= 2) {
                        param.args[1] = false
                    }
                } catch (t: Throwable) {
                    log("tab_badges decision failed: ${t.message}")
                }
            }
        }
        XposedBridge.hookAllMethods(clazz, "T", boolHook)
        XposedBridge.hookAllMethods(clazz, "U", boolHook)
        XposedBridge.hookAllMethods(clazz, "V", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_CLEAN_TAB_BADGES) && param.args.size >= 2) {
                        param.args[1] = 0
                    }
                } catch (t: Throwable) {
                    log("tab_badges(V) decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 9. 隐藏「追剧」页签（v1.0.1） ----------

    /**
     * 书架页顶部三页签（书架/历史/追剧）由
     * HomeBookShelfState#createTabInfos() 一处组装 TabInfo 列表，
     * ViewPager 页与页签条都从这张表派生。after 里把 id="drama"
     * 的条目从返回列表中摘除，页与页签同步少一个，索引由宿主
     * 按剩余条目重排，不会错位；默认选中走宿主自己的
     * lastTab/default 逻辑（drama 不在表内即不会被选中）。
     */
    private fun hookDramaTab(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass(
            "com.shuqi.bookshelf.home.HomeBookShelfState", cl,
        )
        XposedBridge.hookAllMethods(clazz, "createTabInfos", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    if (!cfg(ShuqiConfig.KEY_CLEAN_HIDE_DRAMA_TAB)) return
                    val list = param.result as? MutableList<*> ?: return
                    val iterator = list.iterator()
                    var removed = false
                    while (iterator.hasNext()) {
                        val item = iterator.next() ?: continue
                        val id = XposedHelpers.callMethod(item, "getId") as? String
                        if (id == "drama") {
                            iterator.remove()
                            removed = true
                        }
                    }
                    if (removed) log("drama tab removed from bookshelf tabs")
                } catch (t: Throwable) {
                    log("drama_tab decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 10. 隐藏「猜你喜欢」（v1.0.1） ----------

    /**
     * 书架书单下方的整块推荐区是 UC 模板流：宿主在
     * BookShelfDoubleColumnsLayout#C0() 里把模板视图（字段 C，
     * com.aliwx.android.template.core.d0）挂到列表下方，模板
     * 数据到达时内部监听器 $l#c(...) 把它置 VISIBLE 并把
     * 字段 F（有模板数据）置 true；无数据时宿主自己就置 GONE。
     * 本 hook 只做一件事：开关开时在这两个时机之后把 C 压回
     * GONE 并清 F，让宿主其余逻辑（编辑态显隐等）也以为没数据。
     * 视图不移除、数据不动，关掉开关后下个数据事件即恢复。
     */
    private fun hookGuessLike(cl: ClassLoader) {
        val layoutClass = XposedHelpers.findClass(
            "com.shuqi.bookshelf.ui.BookShelfDoubleColumnsLayout", cl,
        )
        XposedHelpers.findAndHookMethod(
            layoutClass, "C0",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    applyGuessLikeHidden(param.thisObject)
                }
            },
        )
        val listenerClass = XposedHelpers.findClass(
            "com.shuqi.bookshelf.ui.BookShelfDoubleColumnsLayout\$l", cl,
        )
        val stateClass = XposedHelpers.findClass(
            "com.aliwx.android.template.source.TemplateResource\$State", cl,
        )
        val resourceClass = XposedHelpers.findClass(
            "com.aliwx.android.template.source.TemplateResource", cl,
        )
        XposedHelpers.findAndHookMethod(
            listenerClass, "c", stateClass, resourceClass,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        val outer = XposedHelpers.getObjectField(param.thisObject, "a")
                        applyGuessLikeHidden(outer)
                    } catch (t: Throwable) {
                        log("guess_like state apply failed: ${t.message}")
                    }
                }
            },
        )
    }

    private fun applyGuessLikeHidden(layout: Any?) {
        try {
            if (layout == null) return
            if (!cfg(ShuqiConfig.KEY_CLEAN_HIDE_GUESS_LIKE)) return
            val templateView = XposedHelpers.getObjectField(layout, "C") as? View
                ?: return
            if (templateView.visibility != View.GONE) {
                templateView.visibility = View.GONE
                log("guess-like template view hidden")
            }
            XposedHelpers.setBooleanField(layout, "F", false)
        } catch (t: Throwable) {
            log("guess_like apply failed: ${t.message}")
        }
    }

    // ---------- 14. 隐藏书架「去【历史】」入口卡（v1.0.2） ----------

    /**
     * 书架书单末尾那张「去【历史】看更多书籍」卡是 RecyclerView
     * 的一个条目：适配器 com.shuqi.bookshelf.ui.c（dex 真名，
     * BookShelfStateAdapter）在 D(List, boolean, boolean,
     * boolean) 里组装数据，第 3 个 boolean 是「主书架（未过滤）
     * 时追加入口条目」的闸门（主书架调用点
     * BookShelfDoubleColumnsLayout$c#onExecute 传的是任务 d 的
     * z11=未过滤标志）——内部 i() 据此在书目后追加 type 13
     * （列表模式，AddBtnListModeViewHolder）/ type 3（格子模式）
     * 的入口条目。before 里把该参数压成 false，条目根本不进
     * 数据列表：不渲染、不占位，比视图层 GONE 更干净。
     * 另外两个调用点（书架过滤页、分组详情页）同过此闸，语义
     * 一致，一并受益。证据见 docs/analysis.md 第 14 节。
     */
    private fun hookHistoryCard(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.bookshelf.ui.c", cl)
        XposedHelpers.findAndHookMethod(
            clazz, "D",
            List::class.java,
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (!cfg(ShuqiConfig.KEY_CLEAN_HIDE_HISTORY_CARD)) return
                        if (param.args.getOrNull(2) == true) {
                            param.args[2] = false
                            log("history card suppressed at adapter data gate")
                        }
                    } catch (t: Throwable) {
                        log("history_card decision failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 11. 隐藏阅读页底部会员横条（v1.0.1） ----------

    /**
     * 阅读页底部信息行中间的运营文案（「会员全场免广告…>>」）
     * 来自 FooterTextPresenter（dex 真名 com.shuqi.reader.x）
     * 的 a(MarkInfo, boolean): BottomTip —— 宿主 ShuqiFooterView
     * 拿到 null 时自走空分支：中间容器 GONE、不占位，左侧
     * 电量/时间与右侧进度是独立视图不受影响（方法本身在无
     * 数据时也返回 null，null 是宿主的正常态）。
     */
    private fun hookReaderVipBar(cl: ClassLoader) {
        val clazz = XposedHelpers.findClass("com.shuqi.reader.x", cl)
        XposedBridge.hookAllMethods(clazz, "a", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    if (cfg(ShuqiConfig.KEY_CLEAN_HIDE_READER_VIP_BAR)) {
                        param.setResult(null)
                    }
                } catch (t: Throwable) {
                    log("reader_vip_bar decision failed: ${t.message}")
                }
            }
        })
    }

    // ---------- 12. 阅读页显示系统导航条并沉浸（v1.0.2 全路径覆盖） ----------

    /** 阅读窗口登记表（弱引用；供 flags/insets/window-flags 三路做作用域判定）。 */
    private val readerDecorViews: MutableSet<View> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<View, Boolean>()),
        )
    private val readerWindows: MutableSet<Window> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<Window, Boolean>()),
        )

    /** path 日志去重表：同一 key 的相同消息只打一次，防刷屏。 */
    private val lastPathLog = HashMap<String, String>()

    private fun logPath(key: String, msg: String) {
        val full = "reader nav bar: $msg"
        synchronized(lastPathLog) {
            if (lastPathLog[key] == full) return
            lastPathLog[key] = full
        }
        log(full)
    }

    /**
     * 导航条相关的 flags 改写：摘 HIDE_NAVIGATION / LOW_PROFILE /
     * IMMERSIVE / IMMERSIVE_STICKY，补 LAYOUT_HIDE_NAVIGATION
     * （条保持显示、正文铺到其下）。FULLSCREEN 位（状态栏）是
     * 宿主自己的全屏设置 territory，按 v1.0.1 口径不动。
     */
    private fun rewriteNavFlags(old: Int): Int =
        (old and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION.inv() and
            View.SYSTEM_UI_FLAG_LOW_PROFILE.inv() and
            View.SYSTEM_UI_FLAG_IMMERSIVE.inv() and
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY.inv()) or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

    /**
     * 「根视图是否阅读窗口」判定缓存（v1.0.3 卡顿自查修正）：
     * setSystemUiVisibility 在阅读滚动/翻页时可能被高频调用，
     * 原先每次都沿 context 链走一遍找阅读 Activity；根视图与
     * 窗口的归属在窗口生命周期内不变，按根视图缓存判定结果，
     * 热路径只剩一次弱表查询。窗口销毁后弱键自动回收。
     */
    private val readerRootVerdicts: MutableMap<View, Boolean> =
        Collections.synchronizedMap(WeakHashMap())

    /** 视图是否位于阅读窗口内：先查 decor 登记表，再查判定缓存，最后沿 context 链判定并回填。 */
    private fun isReaderWindowView(view: View, readActivityClass: Class<*>): Boolean {
        val root = view.rootView
        if (root != null && readerDecorViews.contains(root)) return true
        if (root != null) {
            readerRootVerdicts[root]?.let { return it }
        }
        var ctx: Context? = view.context
        var verdict = false
        while (ctx != null) {
            if (readActivityClass.isInstance(ctx)) {
                verdict = true
                break
            }
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        if (root != null) readerRootVerdicts[root] = verdict
        return verdict
    }

    private fun registerReaderWindow(activity: Activity) {
        try {
            val window = activity.window ?: return
            readerWindows.add(window)
            try {
                readerDecorViews.add(window.decorView)
            } catch (t: Throwable) {
                // decor 尚未生成时跳过，onResume 还会再登记
            }
        } catch (t: Throwable) {
            log("reader_nav_bar register failed: ${t.message}")
        }
    }

    /**
     * 获焦/恢复后的补设：立即一遍 + 延迟 400ms 一遍（宿主在
     * onWindowFocusChanged 里是把 F5/I5 以 runnable post 到
     * handler 上重设 flags 的，同步 show 会被它盖掉——v1.0.1
     * 就死在这里）。补设内容：decor flags 再改写、导航条颜色
     * 压透明、关对比度衬底、insetsController 显式 show，并把
     * 生效后的 decorVis 与 navVisible 打进日志供定案。
     */
    /** 每窗口待执行的延迟补设（v1.0.3 卡顿自查修正：去重用）。 */
    private val pendingReaderReapply: MutableMap<Window, Runnable> =
        Collections.synchronizedMap(WeakHashMap())

    private fun scheduleReaderNavReapply(activity: Activity, source: String) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            registerReaderWindow(activity)
            val window = activity.window ?: return
            val decor = window.decorView ?: return
            decor.post { applyReaderNavNow(activity, "reapply-$source") }
            // v1.0.3 修正：onResume 与获焦常成对触发，原先每次都
            // 新挂一份 400ms 延迟补设、反复堆积（每份都做一遍
            // 窗口属性写 + 回读）。改为同一窗口只保留一份：
            // 新调度先撤掉上一份未执行的延迟补设再挂。
            val delayed = Runnable {
                pendingReaderReapply.remove(window)
                applyReaderNavNow(activity, "reapply-$source-delayed")
            }
            synchronized(pendingReaderReapply) {
                pendingReaderReapply.put(window, delayed)?.let { old ->
                    decor.removeCallbacks(old)
                }
            }
            decor.postDelayed(delayed, 400L)
        } catch (t: Throwable) {
            log("reader_nav_bar reapply schedule failed: ${t.message}")
        }
    }

    private fun applyReaderNavNow(activity: Activity, tag: String) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            val window = activity.window ?: return
            val decor = window.decorView ?: return
            val before = decor.systemUiVisibility
            val after = rewriteNavFlags(before)
            if (after != before) decor.systemUiVisibility = after
            window.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            var navVisible = "unknown"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.show(WindowInsets.Type.navigationBars())
                navVisible = try {
                    decor.rootWindowInsets
                        ?.isVisible(WindowInsets.Type.navigationBars())
                        ?.toString() ?: "unknown"
                } catch (t: Throwable) {
                    "unknown"
                }
            }
            logPath(
                "reapply",
                "path=reapply tag=$tag decorVis=$after navVisible=$navVisible",
            )
        } catch (t: Throwable) {
            log("reader_nav_bar reapply failed: ${t.message}")
        }
    }

    /** 从 InsetsController 的 mHost（ViewRootImpl）解析其 decorView。 */
    private fun resolveInsetsHostDecor(controller: Any): View? {
        return try {
            val host = XposedHelpers.getObjectField(controller, "mHost")
                ?: return null
            XposedHelpers.callMethod(host, "getView") as? View
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * v1.0.2 全路径覆盖（审计证据见 docs/analysis.md 第 15 节）。
     * dex 全量枚举定案：阅读窗口里写 systemUiVisibility 的只有
     * ReadViewManager（经 j0.s/F、BaseReadActivity$16、Y4）与
     * decorView（SystemBarTintManager）；全仓没有任何
     * WindowInsetsController.hide(navigationBars/systemBars)
     * 调用点、阅读链也不设 FLAG_FULLSCREEN。但本机（Honor）
     * 上述 flags 里根本没有 HIDE_NAVIGATION，手势条照样消失，
     * 且 v1.0.1 的单点改写未生效——本版四路并行：
     * path=flags 阅读窗口内任意视图（含 decor）的 flags 改写；
     * path=insets-hide 框架 InsetsController.hide 拦截（保险）；
     * path=window-flags 阅读窗口的 FLAG_FULLSCREEN 仅观测打点；
     * path=reapply onResume/获焦后立即+延迟补设并回读生效状态。
     * 状态栏行为（宿主全屏设置）仍不动。
     */
    private fun hookReaderNavBar(cl: ClassLoader) {
        val readActivityClass = XposedHelpers.findClass(
            "com.shuqi.y4.activity.BaseReadActivity", cl,
        )

        // 登记与补设触发点（挂 Activity 基类，按实例过滤到阅读页）
        val registerHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val activity = param.thisObject as? Activity ?: return
                if (readActivityClass.isInstance(activity)) {
                    registerReaderWindow(activity)
                }
            }
        }
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onCreate", Bundle::class.java, registerHook,
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onResume",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (readActivityClass.isInstance(activity)) {
                        scheduleReaderNavReapply(activity, "resume")
                    }
                }
            },
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onWindowFocusChanged",
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args.getOrNull(0) != true) return
                    val activity = param.thisObject as? Activity ?: return
                    if (readActivityClass.isInstance(activity)) {
                        scheduleReaderNavReapply(activity, "focus")
                    }
                }
            },
        )

        // path=flags：阅读窗口内任意视图的 setSystemUiVisibility 改写
        XposedHelpers.findAndHookMethod(
            View::class.java, "setSystemUiVisibility",
            Int::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        // v1.0.3 卡顿自查修正：先做纯整数快速路径——
                        // 入参 flags 已合规（无需改写）时直接放行，
                        // 不查配置、不做窗口作用域判定；阅读器在
                        // 滚动/翻页时高频重复写同一组合规 flags，
                        // 绝大多数调用在这里零成本返回。
                        val old = param.args[0] as? Int ?: return
                        val rewritten = rewriteNavFlags(old)
                        if (rewritten == old) return
                        if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                        val view = param.thisObject as? View ?: return
                        if (!isReaderWindowView(view, readActivityClass)) return
                        param.args[0] = rewritten
                        logPath(
                            "flags-${view.javaClass.name}",
                            "path=flags carrier=${view.javaClass.simpleName}" +
                                " $old -> $rewritten",
                        )
                    } catch (t: Throwable) {
                        log("reader_nav_bar flags decision failed: ${t.message}")
                    }
                }
            },
        )

        // path=insets-hide：框架 InsetsController.hide 拦截（仅阅读窗口、仅导航条位）
        try {
            val insetsControllerClass = XposedHelpers.findClass(
                "android.view.InsetsController", cl,
            )
            XposedBridge.hookAllMethods(
                insetsControllerClass, "hide",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                            val mask = param.args.getOrNull(0) as? Int ?: return
                            val navType = WindowInsets.Type.navigationBars()
                            if (mask and navType == 0) return
                            val decor = resolveInsetsHostDecor(param.thisObject)
                            if (decor == null) {
                                logPath(
                                    "insets-unscoped",
                                    "path=insets-hide unscoped mask=$mask" +
                                        " (host decor unresolved, fail-open)",
                                )
                                return
                            }
                            if (!readerDecorViews.contains(decor)) return
                            val newMask = mask and navType.inv()
                            if (newMask == 0) {
                                param.setResult(null)
                                logPath(
                                    "insets-hide",
                                    "path=insets-hide blocked mask=$mask",
                                )
                            } else {
                                param.args[0] = newMask
                                logPath(
                                    "insets-hide",
                                    "path=insets-hide stripped nav mask=$mask -> $newMask",
                                )
                            }
                        } catch (t: Throwable) {
                            log("reader_nav_bar insets decision failed: ${t.message}")
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("reader_nav_bar insets hook unavailable: ${t.message}")
        }

        // path=insets-hide-compat：androidx Compat 的 hide 仅打点（实际拦截在框架层）
        try {
            val compatClass = XposedHelpers.findClass(
                "androidx.core.view.WindowInsetsControllerCompat", cl,
            )
            XposedBridge.hookAllMethods(
                compatClass, "hide",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val mask = param.args.getOrNull(0) as? Int ?: return
                            if (mask and WindowInsets.Type.navigationBars() != 0) {
                                logPath(
                                    "insets-compat",
                                    "path=insets-hide-compat mask=$mask (log only)",
                                )
                            }
                        } catch (t: Throwable) {
                            // 打点失败静默
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("reader_nav_bar insets-compat hook unavailable: ${t.message}")
        }

        // path=window-flags：阅读窗口的 FLAG_FULLSCREEN 仅观测（审计显示阅读链不设它）
        try {
            val fullscreenFlag = 0x00000400 // WindowManager.LayoutParams.FLAG_FULLSCREEN
            XposedHelpers.findAndHookMethod(
                Window::class.java, "setFlags",
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val window = param.thisObject as? Window ?: return
                            if (!readerWindows.contains(window)) return
                            val flags = param.args.getOrNull(0) as? Int ?: return
                            val mask = param.args.getOrNull(1) as? Int ?: return
                            if (mask and fullscreenFlag != 0 &&
                                flags and fullscreenFlag != 0
                            ) {
                                logPath(
                                    "winflags",
                                    "path=window-flags FLAG_FULLSCREEN set" +
                                        " on reader window (observed only)",
                                )
                            }
                        } catch (t: Throwable) {
                            // 观测失败静默
                        }
                    }
                },
            )
            XposedHelpers.findAndHookMethod(
                Window::class.java, "addFlags",
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val window = param.thisObject as? Window ?: return
                            if (!readerWindows.contains(window)) return
                            val flags = param.args.getOrNull(0) as? Int ?: return
                            if (flags and fullscreenFlag != 0) {
                                logPath(
                                    "winflags",
                                    "path=window-flags FLAG_FULLSCREEN added" +
                                        " on reader window (observed only)",
                                )
                            }
                        } catch (t: Throwable) {
                            // 观测失败静默
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("reader_nav_bar window-flags hook unavailable: ${t.message}")
        }
    }


    // ---------- 12b. 全局导航条沉浸（v1.0.3；开关 clean_reader_nav_bar 扩权） ----------

    /** 全局层登记表（弱引用）：非阅读页 Activity 窗口与宿主 Dialog 窗口。 */
    private val globalWindows: MutableSet<Window> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<Window, Boolean>()),
        )
    private val globalDecorViews: MutableSet<View> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<View, Boolean>()),
        )

    /** 全局层日志去重表（与阅读页 lastPathLog 分开）。 */
    private val lastGlobalLog = HashMap<String, String>()

    private fun logGlobal(key: String, msg: String) {
        val full = "global nav bar: $msg"
        synchronized(lastGlobalLog) {
            if (lastGlobalLog[key] == full) return
            lastGlobalLog[key] = full
        }
        log(full)
    }

    /** 沿 context 链找 Activity（找不到返回 null，调用方 fail-open 跳过）。 */
    private fun contextActivity(context: Context?): Activity? {
        var ctx = context
        while (ctx != null) {
            if (ctx is Activity) return ctx
            ctx = (ctx as? ContextWrapper)?.baseContext
        }
        return null
    }

    /** 窗口归属者简名（日志用）：decor 的 context 链上的 Activity 类简名。 */
    private fun ownerName(decor: View): String {
        val activity = contextActivity(decor.context) ?: return "unknown"
        return activity.javaClass.simpleName
    }

    private fun registerGlobalWindow(window: Window) {
        try {
            globalWindows.add(window)
            try {
                globalDecorViews.add(window.decorView)
            } catch (t: Throwable) {
                // decor 尚未生成时跳过，后续补设时机还会再登记
            }
        } catch (t: Throwable) {
            log("global_nav_bar register failed: ${t.message}")
        }
    }

    /** 每窗口待执行的延迟全局补设（同 12 节口径：去重防堆积）。 */
    private val pendingGlobalApply: MutableMap<Window, Runnable> =
        Collections.synchronizedMap(WeakHashMap())

    private fun scheduleGlobalDelayedApply(window: Window, tag: String, paragraph: Boolean) {
        try {
            val decor = window.decorView ?: return
            val delayed = Runnable {
                pendingGlobalApply.remove(window)
                applyGlobalNavToWindow(window, tag, paragraph)
            }
            synchronized(pendingGlobalApply) {
                pendingGlobalApply.put(window, delayed)?.let { old ->
                    decor.removeCallbacks(old)
                }
            }
            decor.postDelayed(delayed, 400L)
        } catch (t: Throwable) {
            log("global_nav_bar delayed schedule failed: ${t.message}")
        }
    }

    /**
     * 全局层单次应用。相对魔方 v1.11.22 版（真机未生效）的
     * 法医修正（证据见 docs/analysis.md 第 17 节）：
     * - 修正一：先给窗口补 FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS。
     *   段评是半透明对话框主题（Theme.ActivityDialogStyle2 /
     *   Translucent）窗口，这类窗口不带此 flag 时
     *   navigationBarColor 会被系统忽略——魔方版只压颜色不补
     *   flag，颜色根本没落到系统栏上；
     * - 修正二（仅段评）：窗口背景压透明。段评内容被宿主
     *   insets 监听垫起后，垫下区域露出的是窗口背景（主题
     *   兜底色），不处理背景时颜色压得再对也还是那条带；
     * - 其余同魔方版：导航条颜色/分隔线压透明、关对比度
     *   衬底、decor 只「补」LAYOUT_HIDE_NAVIGATION |
     *   LAYOUT_STABLE，不摘宿主任何既有位；阅读页的摘位
     *   强化仍由 12 节独占。
     */
    private fun applyGlobalNavToWindow(window: Window, tag: String, paragraph: Boolean = false) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            registerGlobalWindow(window)
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            val decor = window.decorView ?: return
            val before = decor.systemUiVisibility
            val after = before or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            if (after != before) decor.systemUiVisibility = after
            window.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.navigationBarDividerColor = Color.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            if (paragraph) {
                window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            }
            val draws = window.attributes.flags and
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS != 0
            val owner = ownerName(decor)
            logGlobal(
                "apply-$tag-$owner",
                "path=global tag=$tag owner=$owner draws=$draws" +
                    " decorVis=$after navColor=${window.navigationBarColor}",
            )
        } catch (t: Throwable) {
            log("global_nav_bar apply failed: ${t.message}")
        }
    }

    /** 获焦/恢复后的补设：立即一遍 + 延迟 400ms 一遍（去重）。 */
    private fun scheduleGlobalNavApply(activity: Activity, source: String) {
        try {
            if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
            val window = activity.window ?: return
            registerGlobalWindow(window)
            val decor = window.decorView ?: return
            decor.post { applyGlobalNavToWindow(window, "global-$source") }
            scheduleGlobalDelayedApply(window, "global-$source-delayed", false)
        } catch (t: Throwable) {
            log("global_nav_bar schedule failed: ${t.message}")
        }
    }

    /**
     * 段评窗口真实状态回读（path=probe）：把窗口 flags（DRAWS
     * 位）、navigationBarColor、decor flags、decor 背景、
     * BottomSheetLayout 与段评容器的背景/底边距/底边位置与
     * 屏幕高一并打出来——本版万一还不行，凭这一行就能定案
     * 白带到底是谁画的（高度是否恰等于导航条高度、垫距是否
     * 已清零、颜色是否已生效）。
     */
    private fun probeParagraphWindow(activity: Activity, tag: String) {
        try {
            val window = activity.window ?: return
            val decor = window.decorView ?: return
            val flags = window.attributes.flags
            val draws = flags and
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS != 0
            val sheet = try {
                XposedHelpers.getObjectField(activity, "b") as? View
            } catch (t: Throwable) {
                null
            }
            val container = (sheet as? android.view.ViewGroup)
                ?.takeIf { it.childCount > 0 }?.getChildAt(0)
            val loc = IntArray(2)
            var containerBottom = -1
            if (container != null) {
                container.getLocationOnScreen(loc)
                containerBottom = loc[1] + container.height
            }
            val sheetLoc = IntArray(2)
            var sheetBottom = -1
            if (sheet != null) {
                sheet.getLocationOnScreen(sheetLoc)
                sheetBottom = sheetLoc[1] + sheet.height
            }
            log(
                "global nav bar: path=probe tag=$tag" +
                    " flags=0x${Integer.toHexString(flags)} draws=$draws" +
                    " navColor=0x${Integer.toHexString(window.navigationBarColor)}" +
                    " decorVis=0x${Integer.toHexString(decor.systemUiVisibility)}" +
                    " decorBg=${decor.background?.javaClass?.simpleName}" +
                    " sheetBg=${sheet?.background?.javaClass?.simpleName}" +
                    " sheetBottom=$sheetBottom" +
                    " containerBg=${container?.background?.javaClass?.simpleName}" +
                    " containerPadB=${container?.paddingBottom}" +
                    " containerBottom=$containerBottom" +
                    " screenH=${decor.context.resources.displayMetrics.heightPixels}",
            )
        } catch (t: Throwable) {
            log("global nav bar: path=probe failed: ${t.message}")
        }
    }

    /**
     * v1.0.3 全局层（证据见 docs/analysis.md 第 17 节）。
     * 开关仍是 clean_reader_nav_bar（自 v1.0.2 起的键，不改
     * 名、免迁移），语义从「阅读页」扩到「全应用」，设置页
     * 文案已同步改「导航条沉浸（全局）」：
     * - path=global：宿主进程内全部非阅读页 Activity 的
     *   onCreate 登记 + onResume/获焦补设（立即+400ms）；
     * - path=global-flags：已登记窗口内 setSystemUiVisibility
     *   持久化，只补 LAYOUT_HIDE_NAVIGATION 防宿主后续写
     *   flags 把铺底位冲掉（阅读窗口主动跳过，两层不打架）；
     * - path=paragraph：段评弹层 CommentContainerDialog
     *   （Activity + 半透明对话框主题）专治：onCreate 后立即
     *   应用（赶在首帧前）+ 400ms 延迟再应用 + onResume 走
     *   段评专用应用；另有 insets 修正——宿主内部类 b 的
     *   监听本体 d() 把段评容器 bottom padding 垫到导航条
     *   高度，after 里把这段垫距压回 0，内容真铺到屏幕底边；
     * - path=probe：段评窗口状态回读（见 probeParagraphWindow）；
     * - path=dialog：宿主 Dialog.show() 后对对话框窗口同做
     *   颜色/衬底处理（owner 不是 Activity 的不碰）。
     * 本层只在书旗进程内安装，系统级窗口天然不在作用域内；
     * 判定拿不准一律 fail-open。阅读页四路覆盖（12 节）保留。
     */
    private fun hookGlobalNavBar(cl: ClassLoader) {
        val readActivityClass = try {
            XposedHelpers.findClass("com.shuqi.y4.activity.BaseReadActivity", cl)
        } catch (t: Throwable) {
            log("global_nav_bar reader class unresolved (treat all as global): ${t.message}")
            null
        }
        fun isReaderActivity(activity: Activity): Boolean =
            readActivityClass?.isInstance(activity) == true

        val paragraphClass = try {
            XposedHelpers.findClass(
                "com.shuqi.platform.comment.comment.container.CommentContainerDialog", cl,
            )
        } catch (t: Throwable) {
            log("global_nav_bar paragraph class unresolved: ${t.message}")
            null
        }
        fun isParagraph(activity: Activity): Boolean =
            paragraphClass?.isInstance(activity) == true

        // path=global：生命周期登记与补设（阅读页跳过、段评走专治）
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onCreate", Bundle::class.java,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (isReaderActivity(activity)) return
                    activity.window?.let { registerGlobalWindow(it) }
                }
            },
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onResume",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (isReaderActivity(activity)) return
                    val window = activity.window ?: return
                    if (isParagraph(activity)) {
                        applyGlobalNavToWindow(window, "paragraph-resume", paragraph = true)
                        scheduleGlobalDelayedApply(window, "paragraph-resume-delayed", true)
                    } else {
                        scheduleGlobalNavApply(activity, "resume")
                    }
                }
            },
        )
        XposedHelpers.findAndHookMethod(
            Activity::class.java, "onWindowFocusChanged",
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args.getOrNull(0) != true) return
                    val activity = param.thisObject as? Activity ?: return
                    if (isReaderActivity(activity)) return
                    val window = activity.window ?: return
                    if (isParagraph(activity)) {
                        applyGlobalNavToWindow(window, "paragraph-focus", paragraph = true)
                    } else {
                        scheduleGlobalNavApply(activity, "focus")
                    }
                }
            },
        )

        // path=global-flags：已登记的非阅读窗口内 flags 持久化（只补铺底位）
        XposedHelpers.findAndHookMethod(
            View::class.java, "setSystemUiVisibility",
            Int::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        val old = param.args.getOrNull(0) as? Int ?: return
                        if (old and View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION != 0) return
                        val view = param.thisObject as? View ?: return
                        val root = view.rootView ?: return
                        if (!globalDecorViews.contains(root)) return
                        if (readerDecorViews.contains(root)) return
                        if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                        val rewritten = old or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        param.args[0] = rewritten
                        logGlobal(
                            "flags-${view.javaClass.name}",
                            "path=global-flags carrier=${view.javaClass.simpleName}" +
                                " $old -> $rewritten",
                        )
                    } catch (t: Throwable) {
                        log("global_nav_bar flags decision failed: ${t.message}")
                    }
                }
            },
        )

        // path=paragraph：段评 onCreate 后立即应用（赶在首帧前）+ 延迟复应用 + 状态回读
        if (paragraphClass != null) {
            XposedHelpers.findAndHookMethod(
                paragraphClass, "onCreate", Bundle::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        val window = activity.window ?: return
                        applyGlobalNavToWindow(window, "paragraph", paragraph = true)
                        scheduleGlobalDelayedApply(window, "paragraph-delayed", true)
                        window.decorView?.post { probeParagraphWindow(activity, "create") }
                        window.decorView?.postDelayed(
                            { probeParagraphWindow(activity, "delayed") }, 450L,
                        )
                    }
                },
            )

            // path=paragraph-insets：宿主 insets 监听给段评容器垫的 bottom padding 压回 0
            try {
                val listenerClass = XposedHelpers.findClass(
                    "com.shuqi.platform.comment.comment.container.CommentContainerDialog\$b",
                    cl,
                )
                XposedHelpers.findAndHookMethod(
                    listenerClass, "d",
                    View::class.java, View::class.java,
                    "androidx.core.view.WindowInsetsCompat",
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            try {
                                if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                                val container = param.args.getOrNull(0) as? View ?: return
                                if (container.paddingBottom != 0) {
                                    container.setPadding(
                                        container.paddingLeft, container.paddingTop,
                                        container.paddingRight, 0,
                                    )
                                    logGlobal(
                                        "paragraph-insets",
                                        "path=paragraph-insets container bottom padding -> 0",
                                    )
                                }
                            } catch (t: Throwable) {
                                log("global_nav_bar paragraph insets fix failed: ${t.message}")
                            }
                        }
                    },
                )
            } catch (t: Throwable) {
                log("global_nav_bar paragraph insets hook unavailable: ${t.message}")
            }
        }

        // path=dialog：宿主 Dialog 显示后处理其窗口
        XposedHelpers.findAndHookMethod(
            Dialog::class.java, "show",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        if (!cfg(ShuqiConfig.KEY_CLEAN_READER_NAV_BAR)) return
                        val dialog = param.thisObject as? Dialog ?: return
                        val window = dialog.window ?: return
                        val owner = contextActivity(window.context)
                            ?: contextActivity(dialog.context) ?: return
                        if (readActivityClass?.isInstance(owner) == true) return
                        applyGlobalNavToWindow(window, "dialog")
                    } catch (t: Throwable) {
                        log("global_nav_bar dialog apply failed: ${t.message}")
                    }
                }
            },
        )
    }

    // ---------- 13. 底栏页签自定义隐藏（v1.0.1） ----------

    /**
     * 主界面底栏由 TabHostView 按 tag 管理页签：条目视图在
     * B() 里以 setTag(tag) 标记、点击经 Indicator 内的 tag
     * 字符串分发（TabHostView$b），页面状态也按 tag 存取——
     * 宿主全程不按位置索引绑页面。因此隐藏落法只把条目视图
     * 置 GONE（LinearLayout 权重自动把宽度分给剩余条目），
     * 不删数据、不动条目顺序，剩余页签点击与页面对应零错位；
     * 关掉隐藏开关后在下个装配/恢复时机自动恢复 VISIBLE。
     * 装配点：TabHostView#Y（列表装配/重装配）、#K（构造期
     * 初始装配）、HomeTabHostView#onAttachedToWindow 与 #r
     * （宿主恢复点，顺带让改开关切回首页即生效）。
     * 书架（tag_bookshelf）是主页，不提供隐藏开关。
     */
    private fun hookTabHide(cl: ClassLoader) {
        val tabHostViewClass = XposedHelpers.findClass(
            "com.shuqi.android.ui.tabhost.TabHostView", cl,
        )
        val applyHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                applyTabVisibility(param.thisObject)
            }
        }
        XposedHelpers.findAndHookMethod(
            tabHostViewClass, "Y",
            List::class.java, Boolean::class.javaPrimitiveType, applyHook,
        )
        XposedHelpers.findAndHookMethod(tabHostViewClass, "K", applyHook)
        val homeTabHostClass = XposedHelpers.findClass(
            "com.shuqi.home.HomeTabHostView", cl,
        )
        XposedHelpers.findAndHookMethod(
            homeTabHostClass, "onAttachedToWindow", applyHook,
        )
        XposedHelpers.findAndHookMethod(homeTabHostClass, "r", applyHook)
        XposedHelpers.findAndHookMethod(
            homeTabHostClass, "onAttachedToWindow",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        val host = param.thisObject as? View ?: return
                        // 初始装配可能晚于 attach 一个布局周期，补一次延迟应用
                        host.post { applyTabVisibility(host) }
                    } catch (t: Throwable) {
                        log("tab_hide post apply failed: ${t.message}")
                    }
                }
            },
        )
    }

    private fun hiddenTabTags(): Set<String> {
        val out = HashSet<String>(4)
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_BOOKSTORE)) out.add("tag_bookstore")
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_WELFARE)) out.add("tag_welfare")
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_CATEGORY)) out.add("tag_category")
        if (cfg(ShuqiConfig.KEY_HIDE_TAB_PERSONAL)) out.add("tag_personal")
        return out
    }

    private fun applyTabVisibility(host: Any?) {
        try {
            val tabHost = host as? TabHost ?: return
            val widget = try {
                tabHost.tabWidget
            } catch (t: Throwable) {
                null
            } ?: return
            val hidden = hiddenTabTags()
            for (i in 0 until widget.childCount) {
                val child = widget.getChildAt(i) ?: continue
                val tag = child.tag as? String ?: continue
                if (tag !in MANAGED_TAB_TAGS) continue
                val target = if (tag in hidden) View.GONE else View.VISIBLE
                if (child.visibility != target) {
                    child.visibility = target
                    log("tab $tag visibility -> ${if (target == View.GONE) "GONE" else "VISIBLE"}")
                }
            }
        } catch (t: Throwable) {
            log("tab_hide apply failed: ${t.message}")
        }
    }


    // ---------- 15. 启动页自定义（v1.0.3） ----------

    /** 进程冷启首次主界面装配闸：置位后本进程内不再抢页（热启/切后台回来不覆盖用户当前页）。 */
    private val startupTabApplied = AtomicBoolean(false)

    /**
     * 冷启落点（证据见 docs/analysis.md 第 18 节）：宿主
     * HomeTabHostView.getDefaultTagName() 读配置键 tabName、
     * 缺省值写死 "bookstore"，装配末尾当前页不在列表时就
     * setCurrentTabByTag(缺省页)——冷启落书城是本地缺省值，
     * 不是服务端下发。落法：TabHostView#Y（装配/重装配，
     * 13 节 tab_hide 已验的钩点）after 里、仅进程冷启首次，
     * 在宿主恢复逻辑之后 post 立即 + 400ms 延迟各应用一次，
     * 经宿主自己的选页入口 R(String)（内部即
     * setCurrentTabByTag + 状态监听链）切页，不硬改索引
     * 字段；R 不可用时回退框架 setCurrentTabByTag。
     * 所选页若被底栏隐藏（13 节 hiddenTabTags）或不在当前
     * 装配出的页签集合里，回退书架。独立 fail-open。
     */
    private fun hookStartupTab(cl: ClassLoader) {
        val tabHostViewClass = XposedHelpers.findClass(
            "com.shuqi.android.ui.tabhost.TabHostView", cl,
        )
        XposedHelpers.findAndHookMethod(
            tabHostViewClass, "Y",
            List::class.java, Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!startupTabApplied.compareAndSet(false, true)) return
                    val host = param.thisObject as? View ?: return
                    host.post { applyStartupTab(host, "post") }
                    host.postDelayed({ applyStartupTab(host, "delayed") }, 400L)
                }
            },
        )
    }

    private fun applyStartupTab(host: View, source: String) {
        try {
            val ctx = appCtx() ?: return
            var target = ShuqiConfig.fetchStartupTab(ctx)
            if (target in hiddenTabTags()) target = ShuqiConfig.DEFAULT_STARTUP_TAB
            val tabHost = host as? TabHost ?: return
            val widget = try {
                tabHost.tabWidget
            } catch (t: Throwable) {
                null
            } ?: return
            val tags = ArrayList<String>()
            for (i in 0 until widget.childCount) {
                (widget.getChildAt(i)?.tag as? String)?.let { tags.add(it) }
            }
            if (target !in tags) target = ShuqiConfig.DEFAULT_STARTUP_TAB
            if (target !in tags) {
                log("startup tab: no valid target in assembled tags=$tags")
                return
            }
            if (tabHost.currentTabTag == target) {
                log("startup tab already at $target (source=$source)")
                return
            }
            val ok = try {
                XposedHelpers.callMethod(host, "R", target)
                true
            } catch (t: Throwable) {
                try {
                    tabHost.setCurrentTabByTag(target)
                    true
                } catch (t2: Throwable) {
                    false
                }
            }
            log("startup tab applied=$target source=$source ok=$ok")
        } catch (t: Throwable) {
            log("startup tab apply failed: ${t.message}")
        }
    }

    // ---------- 16. 屏蔽章末推广（v1.0.3，v1.0.4 扩荐书链，v1.0.6 加频次/计时打点） ----------

    /**
     * 章末推广共两条链（证据见 docs/analysis.md 第 19、23 节），
     * 同一开关 ad_chapter_end_promo（默认开，独立 fail-open）：
     * ① 短剧（variant=drama）：短剧推荐 Presenter
     * com.shuqi.reader.recommend.l 的判定入口 S 过完疲劳度等
     * 检查后，把「看这本书的人都在追」推广卡作为 type 9 页面
     * 插进章节页流。落法：S 与另一外部入口 d0(II) 在 before
     * 直接吞掉，type 9 插入永不发生，数据请求也不再发。
     * ② 荐书（variant=book，v1.0.4 增）：章末插荐书 Presenter
     * com.shuqi.reader.recommend.InsertRecommendBookPresenter
     * 经章节回调把「超 95% 用户都喜欢读」单书卡作为 type 8
     * 页面插入。落法：其唯一的插入执行入口 X(readsdk 章节
     * 对象) 在 before 吞掉。作者说/评论是别的 Presenter 与
     * 别的页面类型，不经此两链，不受影响；章末广告页 type 2
     * 由去广告侧既有覆盖负责，不在此列。
     *
     * v1.0.6（章末切章卡顿法医，证据见第 25 节）：静态审计
     * 结论是两入口均为章级事件触发、无重试放大——短剧链更
     * 是已被 d0 的落账字段从源头断掉（d0 本体先把目标章
     * f67014p 落账才调 S，S 第一道闸就是 f67014p<0 早退；
     * d0 被吞后该字段永不落账，S 即使不被吞也恒早退）。
     * 本版只加实证打点与一处防御性微优化，不改拦截行为：
     * - 三入口（S/d0/X）加进入计数 + hook 自身耗时统计，
     *   10 秒窗口汇总一行、单入口单窗口 ≥30 次立即打
     *   burst 行，异常高频一眼可见；
     * - 两个 Presenter 的章节回调 onLoadChapter 加章切换
     *   锚点日志（每章一行，附三入口自上个锚点以来的增量
     *   与距上个锚点的毫秒数），章切换频次当场可读；
     * - 三入口的开关判定换成本节本地 3 秒布尔缓存
     *   （chapterPromoCfg，口径与全局 cfg 一致），章末
     *   瞬间这条链不再走 currentApplication + 全局 fetch，
     *   与 Provider 刷新彻底解耦（防御性微优化，非定案
     *   的卡顿源）。
     *
     * v1.0.7（证据见第 28 节）：真机日志实测三入口开销
     * 排除后，再往上游堵一层——两条链的数据请求分发
     * 入口（短剧 ax.g.k / 荐书 ax.j.l）同开关拦截，宿主
     * 根本不为章末推广发请求；gate 统计扩到五入口，
     * 锚点行同步带 reqDrama/reqBook 增量。
     */
    private fun hookChapterEndPromo(cl: ClassLoader) {
        val presenterClass = XposedHelpers.findClass(
            "com.shuqi.reader.recommend.l", cl,
        )
        val block = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val t0 = System.nanoTime()
                try {
                    val name = param.method.name
                    countGate(name)
                    if (!chapterPromoCfg()) return
                    param.setResult(null)
                    logOnce(
                        "chapter-end-promo-$name",
                        "chapter end promo: blocked at $name variant=drama",
                    )
                } catch (t: Throwable) {
                    log("chapter_end_promo decision failed: ${t.message}")
                } finally {
                    recordGateCost(param.method.name, System.nanoTime() - t0)
                }
            }
        }
        try {
            XposedHelpers.findAndHookMethod(
                presenterClass, "S", "com.aliwx.android.readsdk.bean.m", block,
            )
        } catch (t: Throwable) {
            log("chapter_end_promo S hook unavailable: ${t.message}")
        }
        try {
            XposedHelpers.findAndHookMethod(
                presenterClass, "d0",
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, block,
            )
        } catch (t: Throwable) {
            log("chapter_end_promo d0 hook unavailable: ${t.message}")
        }

        // ② 荐书链：InsertRecommendBookPresenter 的唯一插入入口 X
        try {
            val bookPresenterClass = XposedHelpers.findClass(
                "com.shuqi.reader.recommend.InsertRecommendBookPresenter", cl,
            )
            XposedHelpers.findAndHookMethod(
                bookPresenterClass, "X", "com.aliwx.android.readsdk.bean.m",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val t0 = System.nanoTime()
                        try {
                            countGate("X")
                            if (!chapterPromoCfg()) return
                            param.setResult(null)
                            logOnce(
                                "chapter-end-promo-book-X",
                                "chapter end promo: blocked at X variant=book",
                            )
                        } catch (t: Throwable) {
                            log("chapter_end_promo book decision failed: ${t.message}")
                        } finally {
                            recordGateCost("X", System.nanoTime() - t0)
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("chapter_end_promo book X hook unavailable: ${t.message}")
        }

        // ③ 请求分发层拦截（v1.0.7，证据见第 28 节）：小乐日志
        // 实测三入口每章个位数次、hook 自身耗时微秒级，模块
        // 本体开销已排除；剩下的是宿主为这两条链发的数据请求
        // 本身。两条链的请求都经各自 Repository 的唯一分发
        // 入口投递到 TaskRunner 后同步执行：
        // - 短剧：ax.g.k(params) → j → recommend.m#a（同步
        //   网络请求）；ax.g 全仓仅 l 在 p() 里实例化一次，
        //   按 ChapterEndDramaRecommend 类型专用于短剧链；
        // - 荐书：ax.j.l(params) → k → dx.b.c（同步网络
        //   请求）；ax.j 全仓仅 InsertRecommendBookPresenter
        //   实例化一次（tag "page_read"）。h0 的落账
        //   （f66971q）在 h0 本体内、位于调 l() 之前，在
        //   分发层拦不伤落账语义（任务口径：发起点与落账点
        //   同一方法时改在执行器层拦）。
        // 开关开时在 before 吞掉分发：请求永不发出、无回调、
        // 缓存恒空，读取侧（ax.g.h / ax.j.g/h 的同步咨询）
        // 拿到的是宿主原生的「无数据」结果，与请求失败时
        // 的表现一致。独立 fail-open。
        try {
            val dramaRepoClass = XposedHelpers.findClass("ax.g", cl)
            XposedHelpers.findAndHookMethod(
                dramaRepoClass, "k",
                "com.shuqi.platform.reader.business.recommend.domain.LoadRecommendDataParams",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val t0 = System.nanoTime()
                        try {
                            countGate("reqDrama")
                            if (!chapterPromoCfg()) return
                            param.setResult(null)
                            logOnce(
                                "chapter-end-promo-req-drama",
                                "chapter end promo: request dispatch" +
                                    " blocked at ax.g.k variant=drama",
                            )
                        } catch (t: Throwable) {
                            log("chapter_end_promo req drama failed: ${t.message}")
                        } finally {
                            recordGateCost("reqDrama", System.nanoTime() - t0)
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("chapter_end_promo req drama hook unavailable: ${t.message}")
        }
        try {
            val bookRepoClass = XposedHelpers.findClass("ax.j", cl)
            XposedHelpers.findAndHookMethod(
                bookRepoClass, "l",
                "com.shuqi.platform.reader.business.recommend.domain.LoadRecommendDataParams",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val t0 = System.nanoTime()
                        try {
                            countGate("reqBook")
                            if (!chapterPromoCfg()) return
                            param.setResult(null)
                            logOnce(
                                "chapter-end-promo-req-book",
                                "chapter end promo: request dispatch" +
                                    " blocked at ax.j.l variant=book",
                            )
                        } catch (t: Throwable) {
                            log("chapter_end_promo req book failed: ${t.message}")
                        } finally {
                            recordGateCost("reqBook", System.nanoTime() - t0)
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("chapter_end_promo req book hook unavailable: ${t.message}")
        }

        installChapterSwitchAnchors(cl)
    }

    // ---------- 16b. 章末链频次/计时打点（v1.0.6） ----------

    /** 章末链开关的本地 3 秒布尔缓存（与全局 cfg 同口径，章末链专用，防热瞬间叠加判定）。 */
    @Volatile
    private var chapterPromoCfgCache = true

    @Volatile
    private var chapterPromoCfgCacheAtMs = 0L

    private fun chapterPromoCfg(): Boolean {
        val now = System.currentTimeMillis()
        if (chapterPromoCfgCacheAtMs != 0L &&
            now - chapterPromoCfgCacheAtMs < 3000L
        ) {
            return chapterPromoCfgCache
        }
        val value = cfg(ShuqiConfig.KEY_AD_CHAPTER_END_PROMO)
        chapterPromoCfgCache = value
        chapterPromoCfgCacheAtMs = now
        return value
    }

    /** 入口进入计数（窗口统计用）：[S, d0, X, reqDrama, reqBook]（后两项 v1.0.7 增）。 */
    private val gateCounts = Array(5) { java.util.concurrent.atomic.AtomicLong(0) }

    /** 入口 hook 自身耗时窗口内最大值（微秒）：[S, d0, X, reqDrama, reqBook]。 */
    private val gateMaxCostUs = Array(5) { java.util.concurrent.atomic.AtomicLong(0) }

    @Volatile
    private var gateWindowStartMs = 0L

    /** 自上个章切换锚点以来的入口计数快照（锚点行算增量用）。 */
    private val gateCountsAtLastAnchor = LongArray(5)

    private fun gateIndex(name: String): Int = when (name) {
        "S" -> 0
        "d0" -> 1
        "reqDrama" -> 3
        "reqBook" -> 4
        else -> 2
    }

    private fun countGate(name: String) {
        val idx = gateIndex(name)
        val n = gateCounts[idx].incrementAndGet()
        val now = System.currentTimeMillis()
        if (gateWindowStartMs == 0L) gateWindowStartMs = now
        if (n >= GATE_BURST_THRESHOLD) {
            log(
                "chapter-end gate burst: $name entered $n times" +
                    " in current window (possible re-entry loop)",
            )
            resetGateWindow(now)
        } else if (now - gateWindowStartMs >= GATE_WINDOW_MS) {
            flushGateWindow(now)
        }
    }

    private fun recordGateCost(name: String, costNs: Long) {
        val idx = gateIndex(name)
        val us = costNs / 1000
        gateMaxCostUs[idx].accumulateAndGet(us) { a, b -> maxOf(a, b) }
    }

    private fun flushGateWindow(now: Long) {
        val s = gateCounts[0].get()
        val d = gateCounts[1].get()
        val x = gateCounts[2].get()
        val rd = gateCounts[3].get()
        val rb = gateCounts[4].get()
        if (s + d + x + rd + rb > 0) {
            log(
                "chapter-end gate stats: window=${now - gateWindowStartMs}ms" +
                    " S=$s(max ${gateMaxCostUs[0].get()}us)" +
                    " d0=$d(max ${gateMaxCostUs[1].get()}us)" +
                    " X=$x(max ${gateMaxCostUs[2].get()}us)" +
                    " reqDrama=$rd(max ${gateMaxCostUs[3].get()}us)" +
                    " reqBook=$rb(max ${gateMaxCostUs[4].get()}us)",
            )
        }
        resetGateWindow(now)
    }

    private fun resetGateWindow(now: Long) {
        for (i in 0..4) {
            gateCounts[i].set(0)
            gateMaxCostUs[i].set(0)
        }
        gateWindowStartMs = now
    }

    @Volatile
    private var lastAnchorChapter = Int.MIN_VALUE

    @Volatile
    private var lastAnchorAtMs = 0L

    /**
     * 章切换锚点：两个 Presenter 各自的章节回调类
     * （l$a / InsertRecommendBookPresenter$a，dex 真名已核）
     * 的 onLoadChapter after 各挂一份，500ms 内同章只打一行
     * （两 Presenter 收到同一章回调时去重）。行内含自上个
     * 锚点以来的三入口增量——每章个位数即正常，若某章增量
     * 异常大即为重入实证。独立 fail-open，挂不上只废自己。
     */
    private fun installChapterSwitchAnchors(cl: ClassLoader) {
        val anchor = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    val mVar = param.args.getOrNull(0) ?: return
                    val chapter = try {
                        XposedHelpers.callMethod(mVar, "h") as? Int
                    } catch (t: Throwable) {
                        null
                    } ?: -1
                    val now = System.currentTimeMillis()
                    if (chapter == lastAnchorChapter &&
                        now - lastAnchorAtMs < 500L
                    ) {
                        return
                    }
                    val sinceMs =
                        if (lastAnchorAtMs == 0L) -1 else now - lastAnchorAtMs
                    lastAnchorChapter = chapter
                    lastAnchorAtMs = now
                    val s = gateCounts[0].get()
                    val d = gateCounts[1].get()
                    val x = gateCounts[2].get()
                    val rd = gateCounts[3].get()
                    val rb = gateCounts[4].get()
                    val ds = s - gateCountsAtLastAnchor[0]
                    val dd = d - gateCountsAtLastAnchor[1]
                    val dx = x - gateCountsAtLastAnchor[2]
                    val drd = rd - gateCountsAtLastAnchor[3]
                    val drb = rb - gateCountsAtLastAnchor[4]
                    gateCountsAtLastAnchor[0] = s
                    gateCountsAtLastAnchor[1] = d
                    gateCountsAtLastAnchor[2] = x
                    gateCountsAtLastAnchor[3] = rd
                    gateCountsAtLastAnchor[4] = rb
                    log(
                        "chapter-switch anchor: chapter=$chapter" +
                            " sinceLastAnchor=${sinceMs}ms" +
                            " gates S=+$ds d0=+$dd X=+$dx" +
                            " reqDrama=+$drd reqBook=+$drb",
                    )
                } catch (t: Throwable) {
                    // 锚点只是打点，失败静默
                }
            }
        }
        for (clsName in listOf(
            "com.shuqi.reader.recommend.l\$a",
            "com.shuqi.reader.recommend.InsertRecommendBookPresenter\$a",
        )) {
            try {
                val cls = XposedHelpers.findClass(clsName, cl)
                XposedHelpers.findAndHookMethod(
                    cls, "onLoadChapter",
                    "com.aliwx.android.readsdk.bean.m", anchor,
                )
            } catch (t: Throwable) {
                log("chapter_switch anchor unavailable for $clsName: ${t.message}")
            }
        }
    }

    // ---------- 17. 夜间模式可自定义颜色（v1.0.3，v1.0.4 收窄重做） ----------

    /**
     * 夜间时用户选定的页色皮肤（进程内记录；离开夜间即
     * 清空）。另有落盘副本（ShuqiConfig 的 night_custom_skin
     * 键，v1.0.5），供退出阅读/进程重启后按记录恢复。
     */
    @Volatile
    private var nightCustomSkin: String? = null

    /**
     * 记录时一次性算好的快表：基础资源 id → 目标色值。
     * getColor 热路径只查这张表——不做资源名解析、不做
     * 反射、不做二次取值（v1.0.3 是 per-call 全套解析，
     * 面板重绘时成百上千次调用直接卡顿）。
     */
    @Volatile
    private var nightColorTable: Map<Int, Int>? = null

    /** 快表 id → 资源名（仅供日志）。 */
    @Volatile
    private var nightColorTableNames: Map<Int, String>? = null

    /** 夜间颜色开关的热路径缓存（getColor 高频，3 秒刷新一次即可）。 */
    @Volatile
    private var nightColorCfgCache = false

    @Volatile
    private var nightColorCfgCacheAtMs = 0L

    private fun nightColorCfg(): Boolean {
        val now = System.currentTimeMillis()
        if (now - nightColorCfgCacheAtMs < 3000L) return nightColorCfgCache
        val value = cfg(ShuqiConfig.KEY_CLEAN_NIGHT_CUSTOM_COLOR)
        nightColorCfgCache = value
        nightColorCfgCacheAtMs = now
        return value
    }

    /** 未换肤的原始 Resources（经 PackageManager 取，绕开皮肤包装，防递归）。 */
    @Volatile
    private var rawResources: Resources? = null

    private fun rawResources(): Resources? {
        rawResources?.let { return it }
        val app = appCtx() ?: return null
        val created = try {
            app.packageManager.getResourcesForApplication(app.applicationInfo)
        } catch (t: Throwable) {
            null
        }
        rawResources = created
        return created
    }

    /**
     * 按宿主自己的换算规则（oy.c / DefaultIdConvertor）把
     * 资源名换算成目标皮肤下的资源 id：项目前缀
     * SkinHelper.S() 非空时依次试「前缀_皮肤_名」「前缀_名」
     * 「皮肤_名」，为空时只试「皮肤_名」；都找不到返回 0
     * （调用方 fail-open）。只在记录时调用，不进热路径。
     */
    private fun resolveSkinColorId(
        raw: Resources, entryName: String, skin: String, skinHelperClass: Class<*>,
    ): Int {
        val prefix = try {
            XposedHelpers.callStaticMethod(skinHelperClass, "S") as? String
        } catch (t: Throwable) {
            null
        }
        val candidates = ArrayList<String>(3)
        if (!prefix.isNullOrEmpty()) {
            candidates.add("${prefix}_${skin}_$entryName")
            candidates.add("${prefix}_$entryName")
        }
        candidates.add("${skin}_$entryName")
        for (candidate in candidates) {
            val id = raw.getIdentifier(candidate, "color", TARGET_PACKAGE)
            if (id > 0) return id
        }
        return 0
    }

    private fun clearNightCustom(reason: String) {
        if (nightCustomSkin != null || nightColorTable != null) {
            log("night custom color: cleared ($reason)")
        }
        nightCustomSkin = null
        nightColorTable = null
        nightColorTableNames = null
    }

    /** 漏斗以 night 为目标的程序性重申，调用栈只留档一次（v1.0.7）。 */
    @Volatile
    private var nightFunnelStackLogged = false

    private fun logNightFunnelStackOnce() {
        if (nightFunnelStackLogged) return
        nightFunnelStackLogged = true
        val trace = Throwable().stackTrace
            .take(14)
            .joinToString(" <- ") { "${it.className}.${it.methodName}" }
        log("night funnel reassert(night) stack: $trace")
    }

    /**
     * 落盘记录恢复（v1.0.5）：皮肤落定为 night（启动恢复、
     * 日夜切换回夜间、进阅读重应用都经 SkinHelper.f 这个
     * 唯一应用点，第 22 节 (5) 实证）且进程内快表不在时，
     * 按落盘的皮肤名重建快表并激活——退出阅读、进程冷启
     * 后第一次落定 night 即恢复到位，不必等他再开面板。
     * 开关关、记录为空、快表已在均直接返回；日间落定不
     * 走这里（记录保留不应用）。重建复用记录时的同一份
     * [buildNightColorTable]。
     */
    private fun restoreNightCustom(skinHelperClass: Class<*>) {
        // v1.0.6：每个出口都打 restore check 行（record 与
        // tableSize 同行），真机再失败凭这一行定案断在哪环。
        val tableSize = nightColorTable?.size ?: 0
        if (nightColorTable != null) {
            log(
                "night skin restore check: record=skip" +
                    " tableSize=$tableSize result=already-active",
            )
            return
        }
        if (!cfg(ShuqiConfig.KEY_CLEAN_NIGHT_CUSTOM_COLOR)) {
            log(
                "night skin restore check: record=skip" +
                    " tableSize=0 result=switch-off",
            )
            return
        }
        val ctx = appCtx()
        if (ctx == null) {
            log("night skin restore check: record=skip tableSize=0 result=no-context")
            return
        }
        val skin = ShuqiConfig.fetchNightCustomSkin(ctx)
        if (skin == null) {
            log("night skin restore check: record=empty tableSize=0 result=no-record")
            return
        }
        if (skin == "night") {
            log(
                "night skin restore check: record=night" +
                    " tableSize=0 result=record-is-night",
            )
            return
        }
        nightCustomSkin = skin
        if (!buildNightColorTable(skin, skinHelperClass)) {
            nightCustomSkin = null
            log(
                "night skin restore check: record=$skin" +
                    " tableSize=0 result=build-failed",
            )
            return
        }
        log(
            "night skin restore check: record=$skin" +
                " tableSize=${nightColorTable?.size ?: 0} result=restored",
        )
        log("night custom color restored: skin=$skin")
    }

    /**
     * 落盘并校验（v1.0.6）：经 ShuqiConfig 双通道落盘后把
     * 写入值与两路读回同行打日志——wrote 与任一 readback
     * 不一致即写/读断链，日志一眼可见。不抛异常。
     */
    private fun persistNightSkinLogged(skin: String?) {
        val ctx = appCtx() ?: run {
            log("night skin persist: wrote=${skin ?: "empty"} readback=skipped(no-context)")
            return
        }
        try {
            val (providerBack, fileBack) = ShuqiConfig.persistNightCustomSkin(ctx, skin)
            log(
                "night skin persist: wrote=${skin ?: "empty"}" +
                    " readback(provider)=${providerBack ?: "failed"}" +
                    " readback(file)=${fileBack ?: "failed"}",
            )
        } catch (t: Throwable) {
            log("night skin persist: wrote=${skin ?: "empty"} readback=error(${t.message})")
        }
    }

    /**
     * 记录所选皮肤时一次性把最小集的目标色值算进快表。
     * 最小集（证据见 docs/analysis.md 第 22 节）：
     * - read_page_c5：正文页背景——ReaderRender / ReadView
     *   的 canvas.drawColor(x90.a.b()) 直证，b() 即取此色；
     * - read_page_c1 / read_page_c2：正文字色——x90.a 的
     *   d() / g() 取色，画布正文画笔与页内标题文字用；
     *   两名在全部预置皮肤下同值，成对替换保持一致。
     * 其余条目一概不换、保持夜间原值（排除清单见
     * buildNightColorTable 里的日志），其中 read_c7 是
     * v1.0.3 图一顶部/底部发白的元凶（菜单 overlay 根
     * 背景 tint 用它），read_page_c3 是页眉页脚信息行色。
     */
    private fun buildNightColorTable(skin: String, skinHelperClass: Class<*>): Boolean {
        val raw = rawResources() ?: return false
        val table = LinkedHashMap<Int, Int>()
        val names = LinkedHashMap<Int, String>()
        for (entry in NIGHT_PAGE_COLOR_ENTRIES) {
            val baseId = raw.getIdentifier(entry, "color", TARGET_PACKAGE)
            if (baseId <= 0) continue
            val skinId = resolveSkinColorId(raw, entry, skin, skinHelperClass)
            if (skinId <= 0) continue
            @Suppress("DEPRECATION")
            val value = raw.getColor(skinId)
            table[baseId] = value
            names[baseId] = entry
            log(
                "night custom color prepared: $entry -> skin=$skin" +
                    " value=0x${Integer.toHexString(value)}",
            )
        }
        if (table.isEmpty()) return false
        nightColorTable = table
        nightColorTableNames = names
        log(
            "night custom color: excluded (kept night values): read_c* family" +
                " incl. read_c7 (reader menu overlay background)," +
                " read_page_c3 (page header/footer info), read_page_c4 (highlight)," +
                " read_page_c5_mask / read_page_corner* (page furniture)",
        )
        return true
    }

    /**
     * 夜间改色翻转的定点（证据见 docs/analysis.md 第 20、22 节）：
     * 阅读设置里选背景/字体颜色（主题皮肤）走通用换肤漏斗
     * g60.h.m——它无条件把当前皮肤换成所选皮肤；夜间时
     * 当前皮肤是 "night"，一选颜色就被换成日间皮肤，整机
     * 翻回日间。日夜切换按钮走另一条路（g60.h.q 直调
     * SkinHelper.f），不在漏斗上。
     *
     * v1.0.4 修法三段：
     * (a) 拦翻转 + 补回调：夜间经漏斗选到日间皮肤时吞掉
     *     这次换肤（皮肤保持 night），先一次性建好最小集
     *     快表再记录；宿主回调 t7.a 因被吞永不触发、面板
     *     的 onSuccess（刷新列表与转场收尾）不会跑——按
     *     宿主时序手动补 onStart + 主线程 onSuccess，
     *     面板点击恢复跟手。目标 == "night" 只放行、永不
     *     清记录（v1.0.7：漏斗上的 night 多为宿主程序性
     *     重申，见漏斗分支注释与第 27 节）。
     * (a2) 状态同步：SkinHelper.f(String) 是全 App 唯一
     *     的皮肤应用点（漏斗 s、日夜切换 q、启动恢复都经
     *     它）；其 after 里一旦发现落到的皮肤不是 night，
     *     清掉记录与快表，避免日间误换夜间色。
     * (b) 查表改写：皮肤资源 ty.j 的 getColor 只做一次
     *     开关布尔判断 + 一次快表查表，命中才改返回值；
     *     非夜间/无记录/未命中零额外开销纯放行。
     * (a3) 持久化（v1.0.5）：记录成功时同步经 Provider
     *     把皮肤名落盘（KEY_NIGHT_CUSTOM_SKIN）；皮肤落定
     *     night 且快表不在时按落盘记录重建恢复，退出阅读
     *     /进程重启后不再丢。落盘记录的清除只认面板真实
     *     点击「夜间」条目（v1.0.7，见 (a5)）；切到日间
     *     皮肤只清进程内记录（见 (a2)），落盘保留、回
     *     夜间继续恢复。
     * 开关 clean_night_custom_color 默认开，独立 fail-open。
     * 已知代价：面板选中高亮由当前皮肤名驱动、仍停在
     * 「夜间」一项（皮肤名没变）。
     */
    private fun hookNightCustomColor(cl: ClassLoader) {
        val skinHelperClass = XposedHelpers.findClass(
            "com.shuqi.platform.skin.SkinHelper", cl,
        )
        fun currentSkin(): String? = try {
            XposedHelpers.callStaticMethod(skinHelperClass, "F") as? String
        } catch (t: Throwable) {
            null
        }

        // (a) 换肤漏斗拦翻转
        val skinUtilClass = XposedHelpers.findClass("g60.h", cl)
        XposedHelpers.findAndHookMethod(
            skinUtilClass, "m",
            Context::class.java, "f60.a",
            Boolean::class.javaPrimitiveType, "t7.a",
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (!cfg(ShuqiConfig.KEY_CLEAN_NIGHT_CUSTOM_COLOR)) return
                        val aVar = param.args.getOrNull(1) ?: return
                        val target = try {
                            XposedHelpers.callMethod(aVar, "h") as? String
                        } catch (t: Throwable) {
                            null
                        } ?: return
                        if (currentSkin() != "night") return
                        if (target == "night") {
                            // v1.0.7：目标 == night 在漏斗上绝大多数
                            // 是宿主的程序性重申，不是用户重选——
                            // ShuqiReaderActivity 进/回阅读时以当前
                            // 皮肤调漏斗 l(this, o(), true, null)
                            // （jadx+dexdump 实证），皮肤根本没变。
                            // v1.0.4–v1.0.6 把它误判成「选回夜间
                            // 本尊」清记录，小乐导出的日志实锤：每次
                            // 选完颜色几秒后就被 cleared（全量
                            // cleared ×20），记录活不过几秒，退出
                            // 重进自然没得恢复。这里只放行、不清
                            // 任何记录（进程内快表保持，颜色靠快表
                            // 继续生效正是期望行为）；清记录改挂
                            // 面板真实点击（hookNightPanelClickClear）。
                            logNightFunnelStackOnce()
                            return
                        }
                        nightCustomSkin = target
                        if (!buildNightColorTable(target, skinHelperClass)) {
                            nightCustomSkin = null
                            log(
                                "night custom color: table build failed for" +
                                    " skin=$target, funnel left untouched",
                            )
                            return
                        }
                        param.setResult(null)
                        // 落盘（v1.0.5，v1.0.6 改双通道+写后校验）
                        persistNightSkinLogged(target)
                        log("night custom color: flip blocked, page colors -> $target (stay night)")
                        compensateSkinCallback(param.args.getOrNull(3))
                    } catch (t: Throwable) {
                        log("night_custom_color funnel decision failed: ${t.message}")
                    }
                }
            },
        )

        // (a2) 离开夜间即清记录（状态同步）
        try {
            XposedHelpers.findAndHookMethod(
                skinHelperClass, "f", String::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val applied = param.args.getOrNull(0) as? String ?: return
                            // v1.0.6：落定序打点（换肤是低频事件，
                            // 全量打）：启动序列里 night/日间落定的
                            // 先后与当时快表状态一行可见。
                            log(
                                "night skin landed: skin=$applied" +
                                    " table=${nightColorTable?.size ?: "none"}",
                            )
                            if (applied != "night") {
                                // 只清进程内记录防日间误换；落盘记录
                                // 保留，下次回到夜间按记录恢复（v1.0.5）
                                clearNightCustom("skin changed to $applied")
                            } else {
                                restoreNightCustom(skinHelperClass)
                            }
                        } catch (t: Throwable) {
                            // 同步失败不影响宿主换肤本身
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("night_custom_color SkinHelper.f sync hook unavailable: ${t.message}")
        }

        // (b) 皮肤资源层查表改写
        val skinResClass = XposedHelpers.findClass("ty.j", cl)
        val after = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                applyNightCustomColor(param)
            }
        }
        XposedHelpers.findAndHookMethod(
            skinResClass, "getColor", Int::class.javaPrimitiveType, after,
        )
        try {
            XposedHelpers.findAndHookMethod(
                skinResClass, "getColor",
                Int::class.javaPrimitiveType, Resources.Theme::class.java, after,
            )
        } catch (t: Throwable) {
            log("night_custom_color getColor(theme) hook unavailable: ${t.message}")
        }

        // (a4) 第二恢复点（v1.0.6）：恢复不只押在 SkinHelper.f
        // 落定 night 这一个时点——阅读页 onResume 时若当前已是
        // night 且快表不在，幂等补一次恢复（restoreNightCustom
        // 内已在/无记录/开关关都直接返回并打 check 行）。
        // 覆盖「退出再进阅读、期间皮肤从未变过、f() 根本不再
        // 被调用」的路径。独立 fail-open。
        try {
            val baseReadActivityClass = XposedHelpers.findClass(
                "com.shuqi.y4.activity.BaseReadActivity", cl,
            )
            XposedHelpers.findAndHookMethod(
                baseReadActivityClass, "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            if (currentSkin() == "night") {
                                restoreNightCustom(skinHelperClass)
                            }
                        } catch (t: Throwable) {
                            // 补恢复失败不影响阅读页本身
                        }
                    }
                },
            )
        } catch (t: Throwable) {
            log("night_custom_color reader onResume restore unavailable: ${t.message}")
        }

        // (a5) 清记录改挂面板真实点击（v1.0.7）：漏斗侧已改
        // 为永不清（防程序性重申误清），「恢复纯夜间」的
        // 清除只由 hookNightPanelClickClear 在用户点中面板
        // 「夜间」条目时执行。独立 fail-open。
        try {
            hookNightPanelClickClear(cl)
        } catch (t: Throwable) {
            log("night_custom_color panel click clear unavailable: ${t.message}")
        }
    }

    /**
     * 「恢复纯夜间」的清除只认用户真实点击（v1.0.7）。
     * 两座主题面板的条目点击落点（jadx + dexdump 实证，
     * 证据见 docs/analysis.md 第 27 节）：
     * - ShuqiSettingThemeView.setTheme(int)：阅读菜单内嵌
     *   主题条，adapter 条目点击经 g1.a(int) 直达，是它
     *   的唯一业务入口；入参 position 经字段 b（adapter
     *   $f）的 h(int) 取条目 $h，$h.d() 即所选皮肤名
     *   （字段 a 兜底）；
     * - ShuqiSettingSelectThemeView.setTheme($h)：全屏
     *   选主题面板，唯一调用方是其内部类 $a 的 g1.a
     *   点击回调，入参条目 d() 即皮肤名。
     * 仅当所选确为 "night" 本尊时清记录（进程内 + 快表
     * + 落盘）；点其他条目、程序性调用一律零动作。清完
     * 后宿主自身的漏斗流程照常把皮肤换回纯 night，快表
     * 已先撤、不会残留改色。独立 fail-open，挂不上时
     * 漏斗侧仍永不清（宁可不清、不能再误清），代价仅是
     * 点「夜间」恢复不了纯夜间，日志可见。
     */
    private fun hookNightPanelClickClear(cl: ClassLoader) {
        val itemClass = XposedHelpers.findClass(
            "com.shuqi.y4.view.ShuqiSettingThemeView\$h", cl,
        )
        fun clickedSkin(item: Any?): String? {
            if (item == null) return null
            return try {
                XposedHelpers.callMethod(item, "d") as? String
            } catch (t: Throwable) {
                try {
                    XposedHelpers.getObjectField(item, "a") as? String
                } catch (t2: Throwable) {
                    null
                }
            }
        }
        fun onItemClicked(item: Any?, source: String) {
            try {
                if (!cfg(ShuqiConfig.KEY_CLEAN_NIGHT_CUSTOM_COLOR)) return
                if (clickedSkin(item) != "night") return
                clearNightCustom("user clicked night item in $source")
                persistNightSkinLogged(null)
            } catch (t: Throwable) {
                log("night panel click clear failed ($source): ${t.message}")
            }
        }
        // 内嵌主题条面板：setTheme(int)
        try {
            val themeViewClass = XposedHelpers.findClass(
                "com.shuqi.y4.view.ShuqiSettingThemeView", cl,
            )
            XposedHelpers.findAndHookMethod(
                themeViewClass, "setTheme", Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val pos = param.args.getOrNull(0) as? Int ?: return
                            val adapter =
                                XposedHelpers.getObjectField(param.thisObject, "b")
                            val item = XposedHelpers.callMethod(adapter, "h", pos)
                            onItemClicked(item, "ShuqiSettingThemeView")
                        } catch (t: Throwable) {
                            log(
                                "night panel click resolve failed" +
                                    " (theme view): ${t.message}",
                            )
                        }
                    }
                },
            )
            log("hook night_panel_click_clear installed (theme view)")
        } catch (t: Throwable) {
            log("night panel click hook unavailable (theme view): ${t.message}")
        }
        // 全屏选主题面板：setTheme($h)
        try {
            val selectViewClass = XposedHelpers.findClass(
                "com.shuqi.y4.view.ShuqiSettingSelectThemeView", cl,
            )
            XposedHelpers.findAndHookMethod(
                selectViewClass, "setTheme", itemClass,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        onItemClicked(
                            param.args.getOrNull(0), "ShuqiSettingSelectThemeView",
                        )
                    }
                },
            )
            log("hook night_panel_click_clear installed (select view)")
        } catch (t: Throwable) {
            log("night panel click hook unavailable (select view): ${t.message}")
        }
    }

    /**
     * 漏斗被吞后补宿主回调：宿主时序是 onStart（t() 内）
     * → 异步应用 → A(true) 调 onSuccess；面板的两个回调
     * 实现（ShuqiSettingThemeView.b / c、SelectThemeView
     * 同构）的 onSuccess 都调面板 g() 刷新列表并收尾转场。
     * 这里 onStart 立即调、onSuccess 投主线程调，语义对齐。
     * 回调为空或调用异常只记日志，不影响颜色记录本身。
     */
    private fun compensateSkinCallback(cb: Any?) {
        if (cb == null) return
        try {
            XposedHelpers.callMethod(cb, "onStart")
        } catch (t: Throwable) {
            log("night custom color: callback onStart failed: ${t.message}")
        }
        Handler(Looper.getMainLooper()).post {
            try {
                XposedHelpers.callMethod(cb, "onSuccess")
                log("night custom color: callback compensated (onSuccess delivered)")
            } catch (t: Throwable) {
                log("night custom color: callback onSuccess failed: ${t.message}")
            }
        }
    }

    private fun applyNightCustomColor(param: XC_MethodHook.MethodHookParam) {
        try {
            if (!nightColorCfg()) return
            val table = nightColorTable ?: return
            val id = param.args.getOrNull(0) as? Int ?: return
            val value = table[id] ?: return
            if ((param.result as? Int) != value) {
                param.setResult(value)
                logOnce(
                    "night-color-applied-$id",
                    "night custom color applied: " +
                        "${nightColorTableNames?.get(id) ?: "id=$id"}" +
                        " -> 0x${Integer.toHexString(value)}",
                )
            }
        } catch (t: Throwable) {
            // 热路径 fail-open 静默：异常绝不冒泡进宿主渲染
        }
    }

    // 独立版里这组常量在 companion object 中；合入后本类已是
    // object，常量直接平铺（值一字未动，同 SearchAlias 合入先例）。
    private const val TARGET_PACKAGE = "com.shuqi.controller"

    /** 章末链频次统计窗口（v1.0.6）：10 秒汇总一行、单入口单窗口 ≥30 次打 burst。 */
    private const val GATE_WINDOW_MS = 10_000L
    private const val GATE_BURST_THRESHOLD = 30L
    private const val EXTRA_SKIN_NIGHT_BEFORE = "shuqipure.skinNightBefore"

    /** 底栏可隐藏页签的 tag 全集（书架 tag_bookshelf 不在此列）。 */
    private val MANAGED_TAB_TAGS = setOf(
        "tag_bookstore", "tag_welfare", "tag_category", "tag_personal",
    )

    /**
     * 夜间自定义的最小集（第 17 节）：只换正文页背景
     * read_page_c5 与正文字色 read_page_c1 / read_page_c2
     * （证据见 docs/analysis.md 第 22 节）。
     */
    private val NIGHT_PAGE_COLOR_ENTRIES = arrayOf(
        "read_page_c5", "read_page_c1", "read_page_c2",
    )
}
